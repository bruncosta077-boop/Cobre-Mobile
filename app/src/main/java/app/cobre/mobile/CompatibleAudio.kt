package app.cobre.mobile

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal data class AudioPreparation(val uri: Uri, val processedMs: Long = 0L, val canceled: Boolean = false)
internal object AudioPreparationStatus {
    private val mutable = MutableStateFlow<AudioPreparation?>(null)
    val state = mutable.asStateFlow()
    private var active: Job? = null
    class Job(val uri: Uri) {
        @Volatile var canceled = false
        @Volatile var process: Process? = null
        fun check() { if (canceled || Thread.currentThread().isInterrupted) throw IOException("Preparação cancelada.") }
    }
    @Synchronized fun begin(uri: Uri): Job = Job(uri).also { active = it; mutable.value = AudioPreparation(uri) }
    @Synchronized fun progress(job: Job, ms: Long) {
        if (active === job && !job.canceled) mutable.value = AudioPreparation(job.uri, ms)
    }
    @Synchronized fun cancel() {
        val job = active ?: return
        job.canceled = true
        job.process?.destroyForcibly()
        mutable.value = mutable.value?.copy(canceled = true)
    }
    @Synchronized fun finish(job: Job) {
        if (active === job) { active = null; mutable.value = null }
    }
}

internal class CompatibleAudio(private val context: Context) {
    private val cache = File(context.cacheDir, "prepared-audio")
    private val extensions = setOf("alac","aif","aiff","aifc","ape","wv","wma","tta","mpc","mpp","dsd","dsf","dff","caf",
        "ac3","eac3","dts","tak","oma","au","mka","amr")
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
        val exe = File(context.applicationInfo.nativeLibraryDir, "libcobrecodec.so")
        if (!exe.canExecute()) throw IOException("Decodificador de áudio indisponível.")
        if (!cache.isDirectory && !cache.mkdirs()) throw IOException("Cache de áudio indisponível.")
        if (lastSource == uri && lastResult?.path?.let { File(it).isFile } == true) return lastResult!!

        val job = AudioPreparationStatus.begin(uri)
        var copied: File? = null
        var output: File? = null
        try {
            val input = file ?: File.createTempFile("source-", ".$ext", cache).also { copied = it }
            val digest = MessageDigest.getInstance("SHA-256")
            if (file == null) {
                val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("Não consegui abrir a faixa.")
                stream.use { src -> input.outputStream().buffered().use { dst ->
                    copyChecked(src, digest, job) { bytes, count -> dst.write(bytes, 0, count) }
                } }
            } else {
                input.inputStream().buffered().use { source -> copyChecked(source, digest, job) { _, _ -> } }
            }
            val dsd = ext in setOf("dsd", "dsf", "dff") || (ext == "wv" && wavPackDsd(input))
            if (dsd) digest.update("dsd-pcm24-176400".toByteArray())
            val key = digest.digest().joinToString("") { "%02x".format(it) }
            val ready = File(cache, "$key.flac")
            if (!ready.isFile || ready.length() == 0L) {
                val tmp = File.createTempFile("decoded-", ".part", cache)
                output = tmp
                val flags = if (dsd) listOf("-ar","176400","-sample_fmt","s32","-bits_per_raw_sample","24") else emptyList()
                job.check()
                val command = listOf(exe.path, "-nostdin", "-v", "error", "-xerror", "-stats", "-stats_period", "0.25",
                    "-protocol_whitelist", "file", "-i", input.path, "-map", "0:a:0", "-vn", "-sn", "-dn",
                    "-map_metadata", "-1", "-threads", "2", "-c:a", "flac") + flags +
                    listOf("-compression_level","0","-f","flac","-y",tmp.path)
                val process = ProcessBuilder(command).redirectErrorStream(true).start()
                job.process = process
                try {
                    job.check()
                    val reader = Thread {
                        runCatching {
                            process.inputStream.bufferedReader().useLines { lines ->
                                lines.forEach { line ->
                                    convertedTime(line)?.let { AudioPreparationStatus.progress(job, it) }
                                }
                            }
                        }
                    }.apply { isDaemon = true; start() }
                    val deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(5)
                    while (!process.waitFor(200, TimeUnit.MILLISECONDS)) {
                        job.check()
                        if (System.nanoTime() >= deadline) throw IOException("A preparação excedeu o tempo disponível.")
                    }
                    job.check()
                    if (process.exitValue() != 0 || tmp.length() == 0L || !tmp.renameTo(ready)) throw IOException("Não consegui preparar o áudio de $name")
                    reader.join(100)
                } finally { process.destroyForcibly(); job.process = null }
            }
            job.check()
            ready.setLastModified(System.currentTimeMillis())
            var used = ready.length()
            cache.listFiles()?.filter { it != ready && it.extension == "flac" }?.sortedByDescending { it.lastModified() }?.forEach {
                used += it.length()
                if (used > 512L * 1024 * 1024) it.delete()
            }
            return Uri.fromFile(ready).also { lastSource = uri; lastResult = it }
        } finally { copied?.delete(); output?.delete(); AudioPreparationStatus.finish(job) }
    }

    private inline fun copyChecked(source: java.io.InputStream, digest: MessageDigest, job: AudioPreparationStatus.Job, chunk: (ByteArray, Int) -> Unit) {
        val bytes = ByteArray(65536)
        while (true) {
            job.check()
            val count = source.read(bytes)
            if (count < 0) return
            digest.update(bytes, 0, count)
            chunk(bytes, count)
        }
    }
    private fun wavPackDsd(file: File): Boolean = file.inputStream().use { input ->
        val header = ByteArray(32)
        input.read(header) == 32 && String(header, 0, 4, Charsets.US_ASCII) == "wvpk" && (header[27].toInt() and 0x80) != 0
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

private val ffmpegTime = Regex("time=(\\d+):(\\d+):(\\d+(?:\\.\\d+)?)")
internal fun convertedTime(line: String): Long? {
    val match = ffmpegTime.find(line) ?: return null
    val (hour, min, sec) = match.destructured
    return ((hour.toLong() * 3600 + min.toLong() * 60 + sec.toDouble()) * 1000).toLong()
}
