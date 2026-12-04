package app.cobre.mobile

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.CancellationSignal
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.compositionLocalOf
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
import kotlin.coroutines.resume

internal val LocalMobileCoverLoader = compositionLocalOf<MobileCoverLoader> { error("Cover loader unavailable") }
internal val LocalCoverAuthorization = compositionLocalOf<String?> { null }
internal val LocalCoverRevision = compositionLocalOf { 0 }

internal data class CoverRequest(
    val track: Track,
    val pixels: Int,
    val revision: Int,
    val authorization: String?,
    val allowRemote: Boolean,
)

internal class MobileCoverLoader(
    context: Context,
    private val artwork: CoverArtworkRepository,
    private val desktop: DesktopLibraryRepository,
    private val account: CobreIdRepository,
) {
    private val resolver = context.applicationContext.contentResolver
    private val lowRam = context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
    private val requestKeys = LruCache<CoverRequest, String>(768)
    private val bitmaps = object : LruCache<String, Bitmap>((if (lowRam) 8 else 20) * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }
    private val localReads = Semaphore(3)
    private val remoteReads = Semaphore(3)
    private val localLocks = List(16) { Mutex() }
    private val remoteLocks = List(16) { Mutex() }

    fun cached(request: CoverRequest): Bitmap? = requestKeys.get(request)?.let(bitmaps::get)

    fun preview(request: CoverRequest): Bitmap? = when (request.pixels) {
        720 -> cached(request.copy(pixels = 320)) ?: cached(request.copy(pixels = 256))
        320 -> cached(request.copy(pixels = 256))
        else -> null
    }

    suspend fun load(request: CoverRequest): Bitmap? = withContext(Dispatchers.IO) {
        cached(request)?.let { return@withContext it }
        val (track, pixels, revision, authorization, allowRemote) = request
        val custom = artwork.coverFile(track)
        val remote = if (custom == null) desktop.coverUri(track) else null
        if (remote != null && !allowRemote) return@withContext null
        val source = when {
            custom != null -> "custom:${custom.absolutePath}:$revision"
            remote != null -> "remote:$authorization:$remote"
            else -> "local:${track.uri}"
        }
        val key = "$source:$pixels"
        val gate = if (remote == null) localReads else remoteReads
        val locks = if (remote == null) localLocks else remoteLocks
        val bitmap = locks[(key.hashCode() and Int.MAX_VALUE) % locks.size].withLock {
            bitmaps.get(key) ?: gate.withPermit {
                try {
                    when {
                        custom != null -> decodeSampledBitmap(custom.absolutePath, pixels)
                        remote != null -> loadRemote(remote, pixels)
                        else -> thumbnail(track.uri, pixels.coerceAtMost(520))
                    }?.also { bitmaps.put(key, it) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }
        if (bitmap != null) requestKeys.put(request, key)
        bitmap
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
