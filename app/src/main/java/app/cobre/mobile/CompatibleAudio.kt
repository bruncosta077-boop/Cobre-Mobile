package app.cobre.mobile

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Called on Media3's loader thread. Remote streams negotiate compatibility with Desktop. */
internal class CompatibleAudio(private val context: Context) {
    private val extensions = setOf("alac","aif","aiff","aifc","ape","wv","wma","tta","mpc","mpp","dsf","dff","caf","ac3","eac3","dts","tak","oma","au","mka","mp2")
    private val cache = File(context.cacheDir, "compatible-audio")
    private var lastSource: Uri? = null
    private var lastResult: Uri? = null

    @Synchronized fun resolve(uri: Uri): Uri {
        if (uri.scheme != "content" && uri.scheme != "file") return uri
        val file = uri.path?.takeIf { uri.scheme == "file" }?.let(::File)
        val name = file?.name ?: context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: return uri
        val ext = name.substringAfterLast('.').lowercase()
        val mp4 = ext in setOf("m4a","m4b","mp4")
        if (!mp4 && ext !in extensions) return uri
        if (mp4 && isAac(uri)) return uri
        if (!cache.isDirectory && !cache.mkdirs()) throw IOException("Cache de áudio indisponível")
        if (lastSource == uri && lastResult?.path?.let { File(it).isFile } == true) return lastResult!!
        val exe = File(context.applicationInfo.nativeLibraryDir, "libcobrecodec.so")
        if (!exe.canExecute()) return uri
        val input = file ?: File.createTempFile("source-", ".$ext", cache)
        var output: File? = null
        try {
            if (file == null) {
                val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("Não consegui abrir a faixa")
                stream.use { src -> input.outputStream().use { dst -> src.copyTo(dst) } }
            }
            val digest = MessageDigest.getInstance("SHA-256")
            input.inputStream().buffered().use { src ->
                val buf = ByteArray(65536)
                while (true) { val n = src.read(buf); if (n < 0) break; digest.update(buf, 0, n) }
            }
            val key = digest.digest().joinToString("") { "%02x".format(it) }
            val ready = File(cache, "$key.flac")
            if (!ready.isFile) {
                val tmp = File.createTempFile("decoded-", ".part", cache)
                output = tmp
                val proc = ProcessBuilder(exe.path, "-nostdin", "-v", "error", "-xerror", "-protocol_whitelist", "file", "-i", input.path,
                    "-map", "0:a:0", "-vn", "-sn", "-dn", "-map_metadata", "-1", "-threads", "2", "-c:a", "flac", "-compression_level", "0", "-f", "flac", "-y", tmp.path)
                    .redirectErrorStream(true).redirectOutput(File("/dev/null")).start()
                try {
                    if (!proc.waitFor(5, java.util.concurrent.TimeUnit.MINUTES) || proc.exitValue() != 0 || tmp.length() == 0L || !tmp.renameTo(ready))
                        throw IOException("Não consegui preparar o áudio de $name")
                } finally { proc.destroyForcibly() }
            }
            ready.setLastModified(System.currentTimeMillis())
            var used = ready.length()
            cache.listFiles()?.filter { it != ready && it.extension == "flac" }?.sortedByDescending { it.lastModified() }?.forEach {
                used += it.length()
                if (used > 512L * 1024 * 1024) it.delete()
            }
            return Uri.fromFile(ready).also { lastSource = uri; lastResult = it }
        } finally { if (file == null) input.delete(); output?.delete() }
    }

    private fun isAac(uri: Uri): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            (0 until extractor.trackCount).mapNotNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) }
                .firstOrNull { it.startsWith("audio/") } == "audio/mp4a-latm"
        } catch (_: Exception) { false } finally { extractor.release() }
    }
}
