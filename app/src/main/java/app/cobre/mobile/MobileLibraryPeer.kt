package app.cobre.mobile

import android.content.ContentResolver
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.LruCache
import android.util.Size
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import kotlin.concurrent.thread

internal fun ByteArray.toHex() = buildString(size * 2) {
    val digits = "0123456789abcdef"
    for (byte in this@toHex) {
        append(digits[(byte.toInt() and 0xff) ushr 4])
        append(digits[byte.toInt() and 0xf])
    }
}
internal fun Track.shareTrackKey(): String =
    MessageDigest.getInstance("SHA-256").digest(libraryIdentity().toByteArray(Charsets.UTF_8)).toHex()
private val trackRoute = Regex("/v1/tracks/([0-9a-f]{64})/(stream|cover)")
private val catalogRoute = Regex("/v1/library(?:\\?offset=([0-9]{1,8}))?")
private val rangePattern = Regex("bytes=([0-9]{0,19})-([0-9]{0,19})")
private val phoneAudio = mapOf(
    "mp3" to "audio/mpeg", "flac" to "audio/flac", "wav" to "audio/wav", "m4a" to "audio/mp4",
    "aac" to "audio/aac", "ogg" to "audio/ogg", "oga" to "audio/ogg", "opus" to "audio/ogg",
    "aif" to "audio/aiff", "aiff" to "audio/aiff", "alac" to "audio/mp4", "wma" to "audio/x-ms-wma",
    "dsf" to "audio/x-dsf", "dff" to "audio/x-dff", "ape" to "audio/x-ape", "wv" to "audio/wavpack",
)

internal data class MobileByteRange(val start: Long, val end: Long, val partial: Boolean) {
    val length get() = end - start + 1
}

internal fun mobileByteRange(header: String?, size: Long): MobileByteRange? {
    if (header == null) return MobileByteRange(0, size - 1, false)
    val bounds = rangePattern.matchEntire(header)?.groupValues ?: return null
    if (size <= 0) return null
    if (bounds[1].isEmpty()) {
        val suffix = bounds[2].toLongOrNull()?.takeIf { it > 0 } ?: return null
        return MobileByteRange((size - suffix).coerceAtLeast(0), size - 1, true)
    }
    val start = bounds[1].toLongOrNull()?.takeIf { it < size } ?: return null
    val end = if (bounds[2].isEmpty()) size - 1 else bounds[2].toLongOrNull()?.coerceAtMost(size - 1) ?: return null
    return if (end >= start) MobileByteRange(start, end, true) else null
}

internal class MobileLibraryPeer(
    private val resolver: ContentResolver,
    tls: SSLContext,
    address: Inet4Address,
    tracks: List<Track>,
) : Closeable {
    private fun id(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).toHex()
    internal val library = tracks.filter { (it.sourceUri ?: it.uri).scheme == "content" }.associateBy(Track::shareTrackKey)
    private val coverByAlbum = library.values.distinctBy(Track::albumGroupKey).associateBy(Track::albumGroupKey)
    private val albumIds = coverByAlbum.keys.associateWith(::id)
    private val covers = object : LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size.coerceAtLeast(128)
    }
    private val catalog = library.entries.map { (id, track) ->
        val format = track.displayName.substringAfterLast('.', "").lowercase().take(10)
        JSONObject().put("id", id).put("albumId", albumIds.getValue(track.albumGroupKey()))
            .put("title", track.title.take(512)).put("artist", track.artist.take(256))
            .put("album", track.album.take(512)).put("albumArtist", track.albumArtist.take(256))
            .put("no", track.trackNumber).put("disc", track.discNumber)
            .put("year", track.year).put("dur", track.durationMs / 1000.0).put("fmt", format.uppercase())
    }
    private val listener = (tls.serverSocketFactory.createServerSocket() as SSLServerSocket).apply {
        enabledProtocols = supportedProtocols.filter { it == "TLSv1.2" || it == "TLSv1.3" }.toTypedArray()
        bind(InetSocketAddress(address, 0), 12)
    }
    val port: Int get() = listener.localPort
    private val workers = ThreadPoolExecutor(0, 12, 30, TimeUnit.SECONDS, SynchronousQueue())
    private val clients = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()

    private data class Permission(val token: String, val deadline: Long, val previous: String?, val grace: Long)
    @Volatile private var permission: Permission? = null

    // Keep in-flight transfers alive during token rotation, then remove the previous credential.
    fun authorize(token: String) {
        val now = SystemClock.elapsedRealtime()
        val before = permission
        permission = if (before?.token == token) before.copy(deadline = now + 50_000)
            else Permission(token, now + 50_000, before?.token, now + 25_000)
    }

    private fun active() = !listener.isClosed && SystemClock.elapsedRealtime() < (permission?.deadline ?: 0)

    private val accept = thread(name = "Cobre Library") {
        while (!listener.isClosed) {
            val socket = runCatching { listener.accept() }.getOrNull() ?: break
            clients.add(socket)
            try {
                workers.execute {
                    try { socket.use(::serve) } catch (error: javax.net.ssl.SSLHandshakeException) {
                        if (BuildConfig.DEBUG) android.util.Log.d("CobreLibrary", "A negociação HTTPS não foi concluída.", error)
                    } catch (_: java.io.IOException) {
                        // A seek or a skipped track closes the current stream.
                    } finally { clients.remove(socket) }
                }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                clients.remove(socket)
                runCatching { socket.close() }
            }
        }
    }

    override fun close() {
        runCatching { listener.close() }
        clients.forEach { runCatching { it.close() } }
        workers.shutdownNow()
    }

    private fun serve(socket: Socket) {
        socket.soTimeout = 4_000
        val inStream = BufferedInputStream(socket.getInputStream())
        val out = socket.getOutputStream()
        val first = inStream.line()?.split(' ') ?: return
        if (first.size != 3 || first[2] !in listOf("HTTP/1.1", "HTTP/1.0")) return
        val (method, target) = first
        if (method !in listOf("GET", "HEAD")) return out.status(405, 0)
        var token = ""
        var range: String? = null
        var headerLimit = 8192
        while (true) {
            val line = inStream.line() ?: return
            if (line.isEmpty()) break
            headerLimit -= line.length + 2
            if (headerLimit < 0 || ':' !in line) return out.status(400, 0)
            val value = line.substringAfter(':').trim()
            when (line.substringBefore(':').lowercase()) {
                "authorization" -> {
                    if (token.isNotEmpty()) return out.status(400, 0)
                    token = value.removePrefix("Bearer ")
                    if (value == token || token.length != 64) return out.status(401, 0)
                }
                "range" -> { if (range != null) return out.status(400, 0); range = value }
            }
        }
        val access = permission
        val currentTime = SystemClock.elapsedRealtime()
        fun same(secret: String?) = secret != null && MessageDigest.isEqual(secret.toByteArray(), token.toByteArray())
        if (!active() || access == null || !(same(access.token) || (currentTime < access.grace && same(access.previous)))) {
            return out.status(401, 0)
        }
        val head = method == "HEAD"
        val page = catalogRoute.matchEntire(target)
        if (page != null) {
            val offset = page.groupValues[1].toIntOrNull() ?: 0
            if (offset > catalog.size) return out.status(400, 0)
            val end = minOf(offset + 250, catalog.size)
            val payload = JSONObject().put("tracks", JSONArray(catalog.subList(offset, end)))
                .put("next", if (end < catalog.size) end else JSONObject.NULL).toString().toByteArray()
            return out.send(payload, "application/json", head)
        }
        val match = trackRoute.matchEntire(target) ?: return out.status(404, 0)
        val track = library[match.groupValues[1]] ?: return out.status(404, 0)
        when (match.groupValues[2]) {
            "cover" -> sendCover(out, track, head)
            "stream" -> stream(out, track, range, head)
        }
    }

    private fun sendCover(out: OutputStream, track: Track, head: Boolean) {
        val key = track.albumGroupKey()
        val bytes = covers.get(key) ?: run {
            val source = coverByAlbum.getValue(key)
            val thumbnail = runCatching { resolver.loadThumbnail(source.sourceUri ?: source.uri, Size(320, 320), null) }.getOrNull()
            val data = if (thumbnail == null) ByteArray(0) else try {
                ByteArrayOutputStream().use { thumbnail.compress(Bitmap.CompressFormat.JPEG, 83, it); it.toByteArray() }
            } finally { thumbnail.recycle() }
            covers.put(key, data)
            data
        }
        if (bytes.isEmpty()) out.status(404, 0) else out.send(bytes, "image/jpeg", head)
    }

    private fun stream(out: OutputStream, track: Track, rangeHeader: String?, head: Boolean) {
        val uri = track.sourceUri ?: track.uri
        val descriptor = runCatching { resolver.openAssetFileDescriptor(uri, "r") }.getOrNull() ?: return out.status(404, 0)
        descriptor.use { asset ->
            val size = asset.length
            if (size < 0) return out.status(415, 0)
            val bounds = mobileByteRange(rangeHeader, size) ?: return out.status(416, 0, "Content-Range: bytes */$size\r\n")
            val mime = phoneAudio[track.displayName.substringAfterLast('.', "").lowercase()] ?: "application/octet-stream"
            val headers = "Content-Type: $mime\r\nAccept-Ranges: bytes\r\n" +
                if (bounds.partial) "Content-Range: bytes ${bounds.start}-${bounds.end}/$size\r\n" else ""
            asset.createInputStream().use { input ->
                if (!head && bounds.start > 0) input.channel.position(asset.startOffset + bounds.start)
                out.status(if (bounds.partial) 206 else 200, bounds.length, headers)
                if (head) return
                var remaining = bounds.length
                val buffer = ByteArray(64 * 1024)
                while (remaining > 0 && active()) {
                    val count = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                    if (count <= 0) break
                    out.write(buffer, 0, count)
                    remaining -= count
                }
            }
        }
    }
}

private fun BufferedInputStream.line(): String? {
    val bytes = ByteArrayOutputStream()
    while (bytes.size() <= 2048) {
        val next = read()
        if (next == -1) return null
        if (next == '\n'.code) return bytes.toString("US-ASCII").removeSuffix("\r")
        bytes.write(next)
    }
    return null
}

private fun OutputStream.send(payload: ByteArray, contentType: String, head: Boolean) {
    status(200, payload.size.toLong(), "Content-Type: $contentType\r\n")
    if (!head) write(payload)
}

private fun OutputStream.status(code: Int, length: Long, headers: String = "") {
    write(("HTTP/1.1 $code Cobre\r\nConnection: close\r\nCache-Control: no-store\r\n" +
        "X-Content-Type-Options: nosniff\r\nContent-Length: $length\r\n$headers\r\n").toByteArray(Charsets.US_ASCII))
}
