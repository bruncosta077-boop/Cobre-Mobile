package app.cobre.mobile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Barras de progresso do player: Onda viva (padrão) e Onda do áudio, à escolha do usuário.

private val SEEK_INSET = 6.dp
private const val TWO_PI = (2 * PI).toFloat()

/**
 * Toque para pular e arraste para escolher a posição. Durante o arraste chama [onPreview] com a posição
 * em ms e, ao soltar, [onSeek]; ao terminar ou cancelar, [onPreview] recebe null.
 * Os callbacks devem ler estado atualizado (rememberUpdatedState), porque o gesto só reinicia quando a duração muda.
 */
internal fun Modifier.seekGestures(durationMs: Long, onPreview: (Float?) -> Unit, onSeek: (Long) -> Unit): Modifier {
    val end = durationMs.coerceAtLeast(0).toFloat()
    return this
        .pointerInput(end) {
            val inset = SEEK_INSET.toPx()
            detectTapGestures { if (end > 0f) onSeek(positionAt(it.x, size.width.toFloat(), inset, 0f, end).toLong()) }
        }
        .pointerInput(end) {
            val inset = SEEK_INSET.toPx()
            var dragging = false
            var last = 0f
            detectHorizontalDragGestures(
                onDragStart = {
                    if (end > 0f) { dragging = true; last = positionAt(it.x, size.width.toFloat(), inset, 0f, end); onPreview(last) }
                },
                onDragEnd = { if (dragging) { dragging = false; onSeek(last.toLong()); onPreview(null) } },
                onDragCancel = { dragging = false; onPreview(null) },
                onHorizontalDrag = { change, _ ->
                    if (dragging) { change.consume(); last = positionAt(change.position.x, size.width.toFloat(), inset, 0f, end); onPreview(last) }
                },
            )
        }
}

/** Semântica comum às barras: leitor de tela anuncia e ajusta o progresso. */
private fun Modifier.seekSemantics(value: Float, end: Float, onSeek: (Long) -> Unit): Modifier = semantics {
    contentDescription = "Progresso da faixa"
    progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..max(end, 1f))
    setProgress { requested -> if (end <= 0f) false else { onSeek(requested.coerceIn(0f, end).toLong()); true } }
}

/** Escolhe a barra conforme a preferência. [compact] é a versão menor da tela da letra. */
@Composable internal fun ProgressBar(
    style: ProgressStyle,
    track: Track?,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    accent: Color,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onScrub: (Long?) -> Unit = {},
    onSeek: (Long) -> Unit,
) {
    val height = if (compact) 26.dp else 34.dp
    when (style) {
        ProgressStyle.Live -> LiveWaveSeekBar(positionMs, durationMs, playing, accent, height, modifier, onScrub, onSeek)
        ProgressStyle.Audio -> WaveSeekBar(track, positionMs, durationMs, accent, if (compact) 48 else 52, height, modifier, onScrub, onSeek)
    }
}

/**
 * Onda viva: a parte tocada é uma senoide que corre (um comprimento de onda por segundo) enquanto toca
 * e se achata ao pausar ou arrastar; depois do marcador, o trilho é reto. Aparece na hora.
 */
@Composable internal fun LiveWaveSeekBar(
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    accent: Color,
    height: Dp = 34.dp,
    modifier: Modifier = Modifier,
    onScrub: (Long?) -> Unit = {},
    onSeek: (Long) -> Unit,
) {
    val animate = animationsEnabled()
    var preview by remember { mutableStateOf<Float?>(null) }
    val end = durationMs.coerceAtLeast(0).toFloat()
    val value = preview ?: positionMs.coerceIn(0, durationMs.coerceAtLeast(0)).toFloat()
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    LaunchedEffect(end) { if (preview != null) { preview = null; scrub(null) } }
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, animate) {
        if (!playing || !animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now ->
                phase = (phase + (now - last) / 1_000_000_000f * TWO_PI) % TWO_PI
                last = now
            }
        }
    }
    val amplitude by animateFloatAsState(
        if (playing && preview == null) 1f else 0f,
        if (animate) tween(T_BASE, easing = WarmEasing) else snap(),
        label = "amplitude",
    )
    Canvas(
        modifier.fillMaxWidth().height(height)
            .seekSemantics(value, end) { seek(it) }
            .seekGestures(durationMs, { p -> preview = p; scrub(p?.toLong()) }, { seek(it) })
    ) {
        val inset = SEEK_INSET.toPx()
        val x0 = inset
        val x1 = (size.width - inset).coerceAtLeast(x0 + 1f)
        val cy = size.height / 2f
        val fraction = if (end > 0f) (value / end).coerceIn(0f, 1f) else 0f
        val px = x0 + (x1 - x0) * fraction
        val stroke = 4.dp.toPx()
        val gap = 6.dp.toPx()
        val trackStart = min(x1, px + gap)
        if (trackStart < x1) drawLine(CobreColors.Trilho, Offset(trackStart, cy), Offset(x1, cy), stroke, StrokeCap.Round)
        val waveEnd = px - gap
        if (waveEnd > x0) {
            val wavelength = 40.dp.toPx()
            val amp = 4.dp.toPx() * amplitude
            val path = Path().apply {
                moveTo(x0, cy + wavyOffset(0f, phase, wavelength, amp))
                var x = x0
                while (x < waveEnd) {
                    x = min(waveEnd, x + 2f)
                    lineTo(x, cy + wavyOffset(x - x0, phase, wavelength, amp))
                }
            }
            drawPath(path, accent, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawRoundRect(
            CobreColors.Creme,
            Offset(px - 2.5.dp.toPx(), cy - 12.dp.toPx()),
            Size(5.dp.toPx(), 24.dp.toPx()),
            CornerRadius(3.dp.toPx()),
        )
    }
}

/**
 * Onda do áudio: energia real da faixa (RMS em dB). Enquanto lê o áudio mostra a linha mínima;
 * quando os picos chegam as barras crescem do centro, da esquerda para a direita. Uma agulha marca a posição.
 */
@Composable internal fun WaveSeekBar(
    track: Track?,
    positionMs: Long,
    durationMs: Long,
    accent: Color,
    bars: Int = 52,
    height: Dp = 34.dp,
    modifier: Modifier = Modifier,
    onScrub: (Long?) -> Unit = {},
    onSeek: (Long) -> Unit,
) {
    val context = LocalContext.current
    val animate = animationsEnabled()
    val peaks by produceState<FloatArray?>(null, track?.uri) {
        value = null // não mostra a onda da faixa anterior enquanto decodifica a nova
        value = track?.let { WaveformRepository.get(context).load(it) }
    }
    val shaped = remember(peaks, bars) { peaks?.let { resamplePeaks(it, bars) } }
    val grow = remember(track?.uri) { Animatable(0f) }
    LaunchedEffect(shaped) {
        if (shaped == null) grow.snapTo(0f)
        else if (animate) grow.animateTo(1f, tween(600, easing = WarmEasing)) else grow.snapTo(1f)
    }
    var preview by remember { mutableStateOf<Float?>(null) }
    val end = durationMs.coerceAtLeast(0).toFloat()
    val value = preview ?: positionMs.coerceIn(0, durationMs.coerceAtLeast(0)).toFloat()
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    LaunchedEffect(end) { if (preview != null) { preview = null; scrub(null) } }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .seekSemantics(value, end) { seek(it) }
            .seekGestures(durationMs, { p -> preview = p; scrub(p?.toLong()) }, { seek(it) })
    ) {
        if (bars <= 0) return@Canvas
        val inset = SEEK_INSET.toPx()
        val gap = 2.dp.toPx()
        val usable = size.width - 2 * inset
        val barWidth = ((usable - gap * (bars - 1)) / bars).coerceAtLeast(1f)
        val progress = if (end > 0f) (value / end).coerceIn(0f, 1f) else 0f
        val played = Brush.verticalGradient(listOf(CobreColors.Brilho, accent), startY = 0f, endY = size.height)
        val radius = CornerRadius(min(barWidth / 2, 2.dp.toPx()))
        val growth = grow.value
        for (i in 0 until bars) {
            val k = ((growth - i.toFloat() / bars * .35f) / .65f).coerceIn(0f, 1f)
            val eased = 1f - (1f - k).pow(3)
            val level = max(.12f, (shaped?.getOrNull(i) ?: 0f) * .92f * eased)
            val h = level * size.height
            val topLeft = Offset(inset + i * (barWidth + gap), (size.height - h) / 2)
            if (i.toFloat() / bars < progress) drawRoundRect(played, topLeft, Size(barWidth, h), radius)
            else drawRoundRect(CobreColors.Trilho, topLeft, Size(barWidth, h), radius)
        }
        val px = inset + usable * progress
        drawRect(CobreColors.Creme, Offset(px - 1.dp.toPx(), 3.dp.toPx()), Size(2.dp.toPx(), size.height - 6.dp.toPx()))
        drawCircle(CobreColors.Creme, 3.dp.toPx(), Offset(px, 3.dp.toPx()))
    }
}
