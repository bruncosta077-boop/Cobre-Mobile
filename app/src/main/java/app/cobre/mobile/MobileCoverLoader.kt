package app.cobre.mobile

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.CancellationSignal
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.compositionLocalOf
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import kotlin.coroutines.resume

internal val LocalMobileCoverLoader = compositionLocalOf<MobileCoverLoader> { error("Cover loader unavailable") }
internal val LocalCoverAuthorization = compositionLocalOf<String?> { null }
internal val LocalCoverRevision = compositionLocalOf { 0 }
internal val LocalDesktopThumbnailAccess = compositionLocalOf<DesktopThumbnailAccess?> { null }

internal data class DesktopThumbnailAccess(
    val origin: String,
    val host: String,
    val grant: String,
    val server: String,
    val email: String,
)

internal data class CoverRequest(
    val track: Track,
    val pixels: Int,
    val revision: Int,
    val authorization: String?,
    val allowRemote: Boolean,
    val desktopAccess: DesktopThumbnailAccess?,
)

/** Quanto do cache de capas manter para cada aviso de memória do Android; nulo quando não há nada a soltar. */
@Suppress("DEPRECATION") // os níveis antigos ainda chegam do Android 10 ao 13
internal fun coverBytesToKeep(level: Int, maxBytes: Int): Int? = when {
    level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> 0
    level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> maxBytes / 4
    level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> maxBytes / 2
    else -> null
}

internal class MobileCoverLoader(
    context: Context,
    private val artwork: CoverArtworkRepository,
    private val desktop: DesktopLibraryRepository,
    private val account: CobreIdRepository,
) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver
    private val disk by lazy { AlbumThumbnailDiskCache.get(app) }
    private val lowRam = context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
    private val requestKeys = LruCache<CoverRequest, String>(768)
    private val bitmaps = object : LruCache<String, Bitmap>((if (lowRam) 8 else 20) * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }
    private val localReads = Semaphore(3)
    private val remoteReads = Semaphore(3)
    private val localLocks = List(16) { Mutex() }
    private val remoteLocks = List(16) { Mutex() }

    /** Fora da tela, as capas voltam do disco: o Android recupera a memória e a reprodução continua com folga. */
    fun trimMemory(level: Int) {
        val keep = coverBytesToKeep(level, bitmaps.maxSize()) ?: return
        if (keep == 0) bitmaps.evictAll() else bitmaps.trimToSize(keep)
    }

    fun cached(request: CoverRequest): Bitmap? = requestKeys.get(request)?.let(bitmaps::get)

    fun preview(request: CoverRequest): Bitmap? = cached(request.copy(allowRemote = false)) ?: when (request.pixels) {
        720 -> cached(request.copy(pixels = 320)) ?: cached(request.copy(pixels = 256))
        320 -> cached(request.copy(pixels = 256))
        else -> null
    }

    suspend fun load(request: CoverRequest): Bitmap? = withContext(Dispatchers.IO) {
        cached(request)?.let { return@withContext it }
        val (track, pixels, revision, authorization, allowRemote) = request
        val custom = artwork.coverFile(track)
        val remote = if (custom == null) desktop.coverUri(track) else null
        val source = when {
            custom != null -> "custom:${custom.absolutePath}:$revision"
            remote != null -> "remote:$authorization:$remote"
            else -> "local:${track.uri}:${track.coverRevision.orEmpty()}"
        }
        val unversioned = custom == null && track.coverRevision.isNullOrBlank()
        val key = if (!allowRemote && unversioned) "$source:$pixels:startup" else "$source:$pixels"
        val diskName = thumbnailName(request, custom, remote)
        val locks = if (remote != null && allowRemote) remoteLocks else localLocks
        val bitmap = locks[(key.hashCode() and Int.MAX_VALUE) % locks.size].withLock {
            bitmaps.get(key) ?: run {
                val maxAge = if (allowRemote && unversioned) THUMBNAIL_MAX_AGE_MS else null
                val saved = diskName?.let { localReads.withPermit { disk.read(it, maxAge) } }
                val loaded = saved ?: try {
                    val target = if (diskName != null) AlbumThumbnailDiskCache.EDGE else pixels
                    when {
                        custom != null -> localReads.withPermit { decodeSampledBitmap(custom.absolutePath, target) }
                        remote != null -> if (allowRemote) remoteReads.withPermit { loadRemote(remote, target) } else null
                        else -> localReads.withPermit { thumbnail(track.uri, target.coerceAtMost(520)) }
                    }?.also { if (diskName != null) disk.saveLater(diskName, it) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                loaded?.also { bitmaps.put(key, it) }
            }
        }
        if (bitmap != null) requestKeys.put(request, key)
        bitmap
    }

    private fun thumbnailName(request: CoverRequest, custom: File?, remote: Uri?): String? {
        if (request.pixels !in 256..AlbumThumbnailDiskCache.EDGE) return null
        val track = request.track
        val identity = when {
            custom != null -> "custom:${custom.absolutePath}:${custom.lastModified()}:${custom.length()}"
            remote != null -> {
                val access = request.desktopAccess ?: return null
                if (track.desktopHostId != access.host || account.desktopHostId() != access.host ||
                    account.desktopGrantId() != access.grant ||
                    desktop.desktopTrackIdForRemotePlayback(track, access.origin) == null) return null
                listOf("desktop", access.origin, access.host, access.grant, access.server, access.email, remote.toString())
                    .joinToString("\u0000")
            }
            track.uri.scheme == "content" && hasAudioPermission() ->
                "local:${track.uri}:${track.coverRevision.orEmpty()}"
            else -> return null
        }
        return AlbumThumbnailDiskCache.name(identity)
    }

    private fun hasAudioPermission(): Boolean {
        val permission = if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO
            else android.Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(app, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun loadRemote(uri: Uri, pixels: Int): Bitmap? {
        val connection = URL(uri.toString()).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 4_000
            connection.readTimeout = 6_000
            if (uri.path?.startsWith("/v1/") == true) {
                account.currentDesktopGrantToken()?.takeIf(String::isNotBlank)?.let {
                    connection.setRequestProperty("Authorization", "Bearer $it")
                }
            }
            return if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.use { decodeSampledBitmap(it, pixels) }
            } else null
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun thumbnail(uri: Uri, pixels: Int): Bitmap? = suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        val bitmap = try {
            resolver.loadThumbnail(uri, Size(pixels, pixels), signal)
        } catch (_: Exception) {
            null
        }
        continuation.resume(bitmap)
    }

    private companion object {
        const val THUMBNAIL_MAX_AGE_MS = 24L * 60 * 60 * 1000
    }
}

internal fun coverBitmapColor(bitmap: Bitmap): Int? {
    val width = minOf(bitmap.width, 48); val height = minOf(bitmap.height, 48)
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    var red = 0.0; var green = 0.0; var blue = 0.0; var weight = 0.0
    pixels.forEach { pixel ->
        val r = android.graphics.Color.red(pixel); val g = android.graphics.Color.green(pixel); val b = android.graphics.Color.blue(pixel)
        val max = maxOf(r, g, b); val min = minOf(r, g, b)
        val saturation = (max - min).toDouble() / maxOf(1, max)
        val w = .25 + saturation * 1.5 + max / 1_000.0
        red += r * w; green += g * w; blue += b * w; weight += w
    }
    return if (weight <= 0) null else android.graphics.Color.rgb((red / weight).toInt(), (green / weight).toInt(), (blue / weight).toInt())
}
