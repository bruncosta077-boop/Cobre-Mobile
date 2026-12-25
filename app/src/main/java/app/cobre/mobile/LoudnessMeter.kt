package app.cobre.mobile

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/** O que foi ouvido de uma faixa: energia de cada 100 ms e o maior pico. */
internal class LoudnessReading(val energies: FloatArray, val peak: Float) {
    val seconds: Float get() = energies.size / 10f

    /** Volume integrado em LUFS (ITU-R BS.1770), com os dois cortes de silêncio; nulo quando não há som. */
    fun lufs(): Double? {
        if (energies.size < 4) return null
        val blocks = DoubleArray(energies.size - 3) { (energies[it].toDouble() + energies[it + 1] + energies[it + 2] + energies[it + 3]) / 4 }
        fun loudness(energy: Double) = -0.691 + 10 * log10(energy)
        val audible = blocks.filter { it > 0 && loudness(it) > -70 }
        if (audible.isEmpty()) return null
        val limit = loudness(audible.average()) - 10
        return loudness(audible.filter { loudness(it) > limit }.average())
    }
}

/**
 * Mede o volume enquanto a faixa toca, sem ler o arquivo de novo e sem guardar áudio.
 * É o mesmo cálculo do Cobre Desktop.
 */
internal class LoudnessMeter(sampleRate: Int) {
    private val shelf: DoubleArray
    private val pass: DoubleArray
    private val state = Array(2) { DoubleArray(4) }
    private val size = (sampleRate / 10).coerceAtLeast(1)
    private var count = 0
    private var sum = 0.0
    private var peak = 0f
    private var energies = FloatArray(600)
    private var filled = 0

    init {
        val k1 = tan(PI * 1681.974450955533 / sampleRate)
        val q1 = 0.7071752369554196
        val vh = 10.0.pow(3.999843853973347 / 20)
        val vb = vh.pow(0.4996667741545416)
        val a1 = 1 + k1 / q1 + k1 * k1
        shelf = doubleArrayOf((vh + vb * k1 / q1 + k1 * k1) / a1, 2 * (k1 * k1 - vh) / a1, (vh - vb * k1 / q1 + k1 * k1) / a1,
            2 * (k1 * k1 - 1) / a1, (1 - k1 / q1 + k1 * k1) / a1)
        val k2 = tan(PI * 38.13547087602444 / sampleRate)
        val q2 = 0.5003270373238773
        val a2 = 1 + k2 / q2 + k2 * k2
        pass = doubleArrayOf(2 * (k2 * k2 - 1) / a2, (1 - k2 / q2 + k2 * k2) / a2)
    }

    fun add(left: Float, right: Float) {
        channel(0, left); channel(1, right)
        if (++count < size) return
        if (sum > 1e-12 && filled < MAX_BLOCKS) {
            if (filled == energies.size) energies = energies.copyOf(energies.size * 2)
            energies[filled++] = (sum / size).toFloat()
        }
        count = 0; sum = 0.0
    }

    private fun channel(index: Int, sample: Float) {
        val s = state[index]
        val level = abs(sample)
        if (level > peak) peak = level
        val x = sample.toDouble()
        val y = shelf[0] * x + s[0]
        s[0] = shelf[1] * x - shelf[3] * y + s[1]
        s[1] = shelf[2] * x - shelf[4] * y
        val z = y + s[2]
        s[2] = -2 * y - pass[0] * z + s[3]
        s[3] = y - pass[1] * z
        sum += z * z
    }

    fun reading() = LoudnessReading(energies.copyOf(filled), peak)

    private companion object { const val MAX_BLOCKS = 6 * 60 * 60 * 10 }
}

/** Multiplicador de volume da faixa. O Android só permite baixar, então o ganho para em 1. */
internal fun levelVolume(gainDb: Float, peak: Float?): Float {
    val requested = 10.0.pow(gainDb / 20.0).toFloat()
    val limit = peak?.takeIf { it > 0f }?.let { .98f / it } ?: 1f
    return minOf(requested, limit, 1f).coerceAtLeast(0f)
}

internal const val REFERENCE_LUFS = -18.0
/** Primeira vez de uma faixa sem marca nem medição: perto do que gravações atuais costumam pedir. */
internal const val FIRST_LISTEN_DB = -6f
