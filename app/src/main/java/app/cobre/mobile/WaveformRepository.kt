package app.cobre.mobile

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/**
 * Picos de amplitude de faixas do aparelho, como o Desktop faz com decodeAudioData.
 * Resultado em memória (LRU) e em cacheDir/waveforms; faixas remotas devolvem null.
 */
internal class WaveformRepository private constructor(context: Context) {
    private val app = context.applicationContext
    private val memory = LruCache<String, FloatArray>(64)
    private val decoding = Mutex()
    private val dir by lazy { File(app.cacheDir, "waveforms").apply { mkdirs() } }

    suspend fun load(track: Track): FloatArray? {
        val uri = track.uri
        if (!isAnalyzableScheme(uri.scheme)) return null
        return runCatching {
            val key = withContext(Dispatchers.IO) { cacheKey(uri) } ?: return null
            memory.get(key)?.let { return it }
            withContext(Dispatchers.IO) { readDisk(key) }?.let { memory.put(key, it); return it }
            val peaks = decoding.withLock {
                memory.get(key) ?: withContext(Dispatchers.Default) { decode(uri) }
            } ?: return null
            memory.put(key, peaks)
            withContext(Dispatchers.IO) { runCatching { writeDisk(key, peaks) } }
            peaks
        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else null }
    }

    private fun cacheKey(uri: Uri): String? {
        var size = -1L
        var modified = 0L
        if (uri.scheme == "file") {
            val file = File(uri.path ?: return null)
            if (!file.isFile) return null
            size = file.length(); modified = file.lastModified()
        } else {
            runCatching {
                app.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                        listOf("last_modified", "date_modified").firstNotNullOfOrNull { name ->
                            c.getColumnIndex(name).takeIf { it >= 0 && !c.isNull(it) }
                        }?.let { modified = c.getLong(it) }
                    }
                }
            }
            if (size < 0) size = runCatching { app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: -1L
        }
        val digest = MessageDigest.getInstance("SHA-1").digest("v2|$uri|$size|$modified".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun readDisk(key: String): FloatArray? {
        val file = File(dir, "$key.bin")
        if (!file.isFile) return null
        val bytes = file.readBytes()
        if (bytes.size != WAVE_PEAKS) return null
        return FloatArray(WAVE_PEAKS) { (bytes[it].toInt() and 0xFF) / 255f }
    }

    private fun writeDisk(key: String, peaks: FloatArray) {
        val bytes = ByteArray(WAVE_PEAKS) { (peaks.getOrElse(it) { 0f }.coerceIn(0f, 1f) * 255f).toInt().toByte() }
        val tmp = File(dir, "$key.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(File(dir, "$key.bin"))) tmp.delete()
    }

    /** Decodifica para PCM e guarda o maior valor absoluto de cada uma das WAVE_PEAKS janelas de tempo. */
    private suspend fun decode(uri: Uri): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(app, uri, null)
            val trackIndex = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val format = extractor.getTrackFormat(trackIndex)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            if (durationUs <= 0L) return null
            extractor.selectTrack(trackIndex)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            val buckets = EnergyBuckets(WAVE_PEAKS)
            if (durationUs > LONG_TRACK_US) decodeSparse(extractor, decoder, durationUs, buckets)
            else decodeFull(extractor, decoder, durationUs, buckets)
            return buckets.levels()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun decodeFull(extractor: MediaExtractor, codec: MediaCodec, durationUs: Long, buckets: EnergyBuckets) {
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var idleAfterInput = 0
        while (true) {
            coroutineContext.ensureActive()
            if (!inputDone) inputDone = feed(extractor, codec)
            val out = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (out >= 0) {
                idleAfterInput = 0
                accumulate(codec, out, info, durationUs, buckets)
                codec.releaseOutputBuffer(out, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
            } else if (inputDone && ++idleAfterInput > MAX_IDLE_POLLS) return
        }
    }

    /** Faixas longas: um buffer em cada um de SPARSE_POINTS pontos espalhados, em vez da faixa inteira. */
    private suspend fun decodeSparse(extractor: MediaExtractor, codec: MediaCodec, durationUs: Long, buckets: EnergyBuckets) {
        val info = MediaCodec.BufferInfo()
        for (point in 0 until SPARSE_POINTS) {
            coroutineContext.ensureActive()
            extractor.seekTo(durationUs * point / SPARSE_POINTS, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            // No primeiro ponto o codec acabou de iniciar: flush aqui descartaria os dados de configuração em alguns decodificadores.
            if (point > 0) codec.flush()
            var attempts = 0
            var inputDone = false
            while (attempts++ < 64) {
                if (!inputDone) inputDone = feed(extractor, codec)
                val out = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                if (out >= 0) {
                    val hadData = info.size > 0
                    accumulate(codec, out, info, durationUs, buckets)
                    codec.releaseOutputBuffer(out, false)
                    if (hadData || (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    /** Envia uma amostra do extractor ao codec; devolve true quando chegou ao fim. */
    private fun feed(extractor: MediaExtractor, codec: MediaCodec): Boolean {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return false
        val buffer = codec.getInputBuffer(index) ?: return false
        val read = extractor.readSampleData(buffer, 0)
        return if (read < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            true
        } else {
            codec.queueInputBuffer(index, 0, read, extractor.sampleTime.coerceAtLeast(0), 0)
            extractor.advance()
            false
        }
    }

    /** Energia acumulada por janela de tempo: soma dos quadrados das amostras (−1..1) e quantidade. */
    private class EnergyBuckets(size: Int) {
        val sumSquares = DoubleArray(size)
        val counts = LongArray(size)
        val size get() = counts.size
        fun levels(): FloatArray = FloatArray(size) { rmsDb(sumSquares[it], counts[it]) }
    }

    private fun accumulate(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo, durationUs: Long, buckets: EnergyBuckets) {
        if (info.size <= 0) return
        val buffer = codec.getOutputBuffer(index) ?: return
        buffer.position(info.offset); buffer.limit(info.offset + info.size)
        val bucket = ((info.presentationTimeUs.coerceAtLeast(0) * buckets.size) / durationUs).toInt().coerceIn(0, buckets.size - 1)
        val outFormat = codec.outputFormat
        val isFloat = outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
            outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
        var sum = 0.0
        var count = 0L
        val ordered = buffer.order(ByteOrder.nativeOrder())
        if (isFloat) {
            val floats = ordered.asFloatBuffer()
            while (floats.hasRemaining()) { val s = floats.get().toDouble(); if (!s.isNaN()) { sum += s * s; count++ } }
        } else {
            val shorts = ordered.asShortBuffer()
            while (shorts.hasRemaining()) { val s = shorts.get() / 32768.0; sum += s * s; count++ }
        }
        buckets.sumSquares[bucket] += sum
        buckets.counts[bucket] += count
    }

    companion object {
        private const val TIMEOUT_US = 10_000L
        private const val LONG_TRACK_US = 10L * 60 * 1_000_000
        private const val SPARSE_POINTS = 600
        private const val MAX_IDLE_POLLS = 300
        @Volatile private var instance: WaveformRepository? = null
        fun get(context: Context): WaveformRepository =
            instance ?: synchronized(this) { instance ?: WaveformRepository(context).also { instance = it } }
    }
}
