package app.cobre.mobile

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.roundToInt

/** Stores only thumbnails. A single bounded writer keeps compression and disk writes off the rendering path. */
internal class AlbumThumbnailDiskCache private constructor(context: Context) {
    private val directory = File(context.cacheDir, "album-thumbs-v1")
    private val lowRam = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
    private val byteLimit = if (lowRam) 12_000_000L else 24_000_000L
    private val entryLimit = if (lowRam) 512 else 1024
    private val writes = Channel<Pending>(if (lowRam) 6 else 12, BufferOverflow.DROP_LATEST)

    private data class Pending(val name: String, val bitmap: Bitmap)
    private val sizes = mutableMapOf<String, Long>()
    private var bytesUsed = 0L
    private var indexed = false

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (item in writes) {
                try { store(item) } catch (_: IOException) { } catch (_: IllegalArgumentException) { }
            }
        }
    }

    fun read(name: String, maxAgeMs: Long?): Bitmap? {
        val file = File(directory, name)
        if (file.length() !in 9L..MAX_ITEM_BYTES) return null
        return try {
            DataInputStream(BufferedInputStream(file.inputStream())).use { input ->
                val saved = input.readLong()
                val now = System.currentTimeMillis()
                if (maxAgeMs != null && now - saved !in 0L..maxAgeMs) return null
                BitmapFactory.decodeStream(input)?.also {
                    if (now - file.lastModified() > TOUCH_INTERVAL_MS) file.setLastModified(now)
                }
            }
        } catch (_: IOException) {
            null
        }
    }

    fun saveLater(name: String, bitmap: Bitmap) {
        writes.trySend(Pending(name, bitmap))
    }

    private fun store(item: Pending) {
        if (!directory.isDirectory && !directory.mkdirs()) return
        if (!indexed) {
            directory.listFiles().orEmpty().forEach { file ->
                if (file.name.endsWith(".jpg") && file.isFile) sizes[file.name] = file.length()
                if (file.name.endsWith(".jpg.new")) file.delete()
            }
            bytesUsed = sizes.values.sum()
            indexed = true
        }

        val bitmap = item.bitmap
        val ratio = EDGE.toFloat() / maxOf(bitmap.width, bitmap.height)
        val scaled = if (ratio < 1f) Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * ratio).roundToInt().coerceAtLeast(1),
            (bitmap.height * ratio).roundToInt().coerceAtLeast(1), true,
        ) else bitmap
        val encoded = try {
            ByteArrayOutputStream(16 * 1024).use { buffer ->
                DataOutputStream(buffer).writeLong(System.currentTimeMillis())
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 82, buffer) || buffer.size() > MAX_ITEM_BYTES) return
                buffer.toByteArray()
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }

        val previous = sizes[item.name] ?: 0L
        val extraEntry = if (item.name in sizes) 0 else 1
        if (bytesUsed - previous + encoded.size > byteLimit || sizes.size + extraEntry > entryLimit) {
            // Reclaim a small batch so a large scroll doesn't sort the whole directory per cover.
            for (victim in sizes.keys.filter { it != item.name }.map { File(directory, it) }.sortedBy(File::lastModified)) {
                if (victim.delete() || !victim.exists()) bytesUsed -= sizes.remove(victim.name) ?: 0L
                if (bytesUsed <= byteLimit * 9 / 10 && sizes.size <= entryLimit * 9 / 10) break
            }
            if (bytesUsed - previous + encoded.size > byteLimit || sizes.size + extraEntry > entryLimit) return
        }

        val atomic = AtomicFile(File(directory, item.name))
        val write = atomic.startWrite()
        try {
            write.write(encoded)
            atomic.finishWrite(write)
            val size = atomic.baseFile.length()
            sizes[item.name] = size
            bytesUsed += size - previous
        } catch (error: IOException) {
            atomic.failWrite(write)
            throw error
        }
    }

    companion object {
        const val EDGE = 320
        private const val MAX_ITEM_BYTES = 96L * 1024
        private const val TOUCH_INTERVAL_MS = 30L * 60 * 1000
        private const val HEX = "0123456789abcdef"
        @Volatile private var instance: AlbumThumbnailDiskCache? = null

        fun get(context: Context): AlbumThumbnailDiskCache = instance ?: synchronized(this) {
            instance ?: AlbumThumbnailDiskCache(context.applicationContext).also { instance = it }
        }

        fun name(identity: String): String {
            val hash = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())
            return buildString(68) {
                hash.forEach { byte ->
                    val value = byte.toInt() and 255
                    append(HEX[value shr 4]).append(HEX[value and 15])
                }
                append(".jpg")
            }
        }
    }
}
