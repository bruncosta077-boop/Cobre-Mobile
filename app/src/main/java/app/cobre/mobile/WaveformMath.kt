package app.cobre.mobile

import kotlin.math.abs

/** Quantidade de picos guardados por faixa (o desenho reamostra para o número de barras). */
internal const val WAVE_PEAKS = 120

/** Máximo absoluto por janela, normalizado de 0 a 1. Áudio vazio ou silencioso devolve zeros. */
internal fun peaksFromPcm(samples: FloatArray, buckets: Int): FloatArray {
    val out = FloatArray(buckets.coerceAtLeast(0))
    if (samples.isEmpty() || out.isEmpty()) return out
    val size = samples.size
    for (i in out.indices) {
        val from = (i.toLong() * size / out.size).toInt()
        val to = ((i + 1).toLong() * size / out.size).toInt()
        var peak = 0f
        if (to <= from) peak = abs(samples[from.coerceAtMost(size - 1)])
        else for (j in from until to) { val a = abs(samples[j]); if (a > peak) peak = a }
        out[i] = peak
    }
    return normalized(out)
}

/** Reamostra picos para [n] barras mantendo o pico mais alto de cada trecho. */
internal fun resamplePeaks(peaks: FloatArray, n: Int): FloatArray {
    val out = FloatArray(n.coerceAtLeast(0))
    if (peaks.isEmpty() || out.isEmpty()) return out
    val size = peaks.size
    for (j in out.indices) {
        val from = (j.toLong() * size / out.size).toInt()
        val to = ((j + 1).toLong() * size / out.size).toInt()
        out[j] = if (to <= from) peaks[from.coerceAtMost(size - 1)] else (from until to).maxOf { peaks[it] }
    }
    return out
}

/** Converte a posição do toque em valor no intervalo [start, end], descontando a margem lateral. */
internal fun positionAt(x: Float, width: Float, insetPx: Float, start: Float, end: Float): Float {
    val usable = width - 2 * insetPx
    if (usable <= 0f || end <= start) return start
    val fraction = ((x - insetPx) / usable).coerceIn(0f, 1f)
    return start + (end - start) * fraction
}

/**
 * Energia média (RMS) de uma janela em dB, mapeada para 0..1 entre [floorDb] e 0 dB.
 * Dá relevo à onda: músicas masterizadas têm picos quase iguais, mas a energia varia entre trechos.
 */
internal fun rmsDb(sumSquares: Double, count: Long, floorDb: Float = -40f): Float {
    if (count <= 0L || sumSquares <= 0.0 || floorDb >= 0f) return 0f
    val rms = kotlin.math.sqrt(sumSquares / count)
    val db = 20.0 * kotlin.math.log10(rms)
    val level = ((db - floorDb) / -floorDb).toFloat()
    return if (level.isNaN()) 0f else level.coerceIn(0f, 1f)
}

/**
 * O player só informa a posição a cada ~800 ms. Entre um aviso e outro a barra anda no relógio:
 * [reportedMs] chegou há [elapsedMs]. Pausado, fica parada; nunca passa de [durationMs] (quando conhecida).
 */
internal fun extrapolatePosition(reportedMs: Long, elapsedMs: Long, playing: Boolean, durationMs: Long): Long {
    val start = reportedMs.coerceAtLeast(0)
    val moved = if (playing) start + elapsedMs.coerceAtLeast(0) else start
    return if (durationMs > 0) moved.coerceAtMost(durationMs) else moved
}

/**
 * Ponto de partida quando chega uma posição nova. Se ela está um pouco atrás do que já aparece
 * (até [toleranceMs], diferença de relógio), a barra não volta; qualquer outro caso (pulo, troca de faixa,
 * pausa) segue a posição informada.
 */
internal fun reanchorPosition(shownMs: Long, reportedMs: Long, playing: Boolean, toleranceMs: Long = 600): Long =
    if (playing && reportedMs <= shownMs && shownMs - reportedMs <= toleranceMs) shownMs else reportedMs

/** Só arquivos no aparelho são decodificados; faixas transmitidas do Desktop ficam com a onda reta. */
internal fun isAnalyzableScheme(scheme: String?): Boolean = scheme == "content" || scheme == "file"

private fun normalized(values: FloatArray): FloatArray {
    val max = values.maxOrNull() ?: 0f
    if (max <= 0f || max.isNaN()) { values.fill(0f); return values }
    for (i in values.indices) values[i] = (values[i] / max).coerceIn(0f, 1f)
    return values
}
