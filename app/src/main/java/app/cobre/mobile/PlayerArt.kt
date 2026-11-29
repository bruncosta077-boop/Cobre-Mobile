package app.cobre.mobile

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.max
import kotlin.math.min

// Arte do player (vinil com braço ou capa com moldura) e barra de progresso em onda.

/** Progresso em onda: toque ou arraste para buscar. Sem picos (faixa remota ou falha), as barras ficam retas. */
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
    val peaks by produceState<FloatArray?>(null, track?.uri) {
        value = null // não mostra a onda da faixa anterior enquanto decodifica a nova
        value = track?.let { WaveformRepository.get(context).load(it) }
    }
    val shaped = remember(peaks, bars) { peaks?.let { resamplePeaks(it, bars) } }
    var scrubbing by remember { mutableStateOf(false) }
    var preview by remember { mutableFloatStateOf(0f) }
    val end = durationMs.coerceAtLeast(0).toFloat()
    val value = if (scrubbing) preview else positionMs.coerceIn(0, durationMs.coerceAtLeast(0)).toFloat()
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    // Se a duração mudar no meio do arraste o gesto reinicia; não deixa a prévia presa.
    LaunchedEffect(end) { if (scrubbing) { scrubbing = false; scrub(null) } }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics {
                contentDescription = "Progresso da faixa"
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..max(end, 1f))
                setProgress { requested -> if (end <= 0f) false else { seek(requested.coerceIn(0f, end).toLong()); true } }
            }
            .pointerInput(end) {
                val inset = 6.dp.toPx()
                detectTapGestures { if (end > 0f) seek(positionAt(it.x, size.width.toFloat(), inset, 0f, end).toLong()) }
            }
            .pointerInput(end) {
                val inset = 6.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = {
                        if (end > 0f) { scrubbing = true; preview = positionAt(it.x, size.width.toFloat(), inset, 0f, end); scrub(preview.toLong()) }
                    },
                    onDragEnd = { if (scrubbing) { seek(preview.toLong()); scrubbing = false; scrub(null) } },
                    onDragCancel = { scrubbing = false; scrub(null) },
                    onHorizontalDrag = { change, _ ->
                        if (end > 0f && scrubbing) {
                            change.consume(); preview = positionAt(change.position.x, size.width.toFloat(), inset, 0f, end); scrub(preview.toLong())
                        }
                    },
                )
            },
    ) {
        if (bars <= 0) return@Canvas
        val inset = 6.dp.toPx()
        val gap = 2.dp.toPx()
        val usable = size.width - 2 * inset
        val barWidth = ((usable - gap * (bars - 1)) / bars).coerceAtLeast(1f)
        val progress = if (end > 0f) (value / end).coerceIn(0f, 1f) else 0f
        val played = Brush.verticalGradient(listOf(CobreColors.Brilho, accent), startY = 0f, endY = size.height)
        val radius = CornerRadius(min(barWidth / 2, 2.dp.toPx()))
        for (i in 0 until bars) {
            val level = max(.12f, (shaped?.getOrNull(i) ?: 0f) * .92f)
            val h = level * size.height
            val topLeft = Offset(inset + i * (barWidth + gap), (size.height - h) / 2)
            if (i.toFloat() / bars < progress) drawRoundRect(played, topLeft, Size(barWidth, h), radius)
            else drawRoundRect(CobreColors.Trilho, topLeft, Size(barWidth, h), radius)
        }
    }
}

/** Arte do player: vinil girando ou capa quadrada com a moldura de cobre do Desktop. */
@Composable internal fun ArtStage(track: Track?, playing: Boolean, vinyl: Boolean, accent: Color, modifier: Modifier = Modifier) {
    val animate = animationsEnabled()
    Crossfade(vinyl, modifier.aspectRatio(1f), animationSpec = tween(if (animate) T_BASE else 0), label = "arte") { showVinyl ->
        if (showVinyl) VinylRecord(track, playing, accent, Modifier.fillMaxSize()) else FramedCover(track, playing, accent, Modifier.fillMaxSize())
    }
}

@Composable private fun FramedCover(track: Track?, playing: Boolean, accent: Color, modifier: Modifier) {
    val animate = animationsEnabled()
    val glow by animateDpAsState(if (playing) 28.dp else 0.dp, if (animate) tween(T_SLOW, easing = WarmEasing) else snap(), label = "brilho")
    val inner = RoundedCornerShape(20.dp)
    Box(modifier.padding(2.dp)) {
        Box(Modifier.fillMaxSize().border(1.dp, accent.copy(alpha = .55f), RoundedCornerShape(28.dp)))
        Box(
            Modifier.fillMaxSize().padding(9.dp)
                .shadow(glow, inner, clip = false, ambientColor = accent.copy(alpha = .2f), spotColor = accent.copy(alpha = .2f))
                .clip(inner)
                .border(1.dp, CobreColors.Linha, inner)
        ) {
            Cover(track, Modifier.fillMaxSize().sheen(.55f))
        }
    }
}

/** Disco de vinil com a capa no selo; gira enquanto toca. O braço repousa no disco e se afasta ao pausar. */
@Composable internal fun VinylRecord(track: Track?, playing: Boolean, accent: Color, modifier: Modifier = Modifier) {
    val animate = animationsEnabled()
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(playing, animate) {
        if (playing && animate) {
            while (isActive) rotation.animateTo(rotation.value + 360f, tween(durationMillis = 9_000, easing = LinearEasing))
        } else rotation.stop()
    }
    val armAngle by animateFloatAsState(if (playing) 0f else -18f, if (animate) tween(T_SLOW, easing = WarmEasing) else snap(), label = "braço")
    BoxWithConstraints(modifier) {
        val stage = min(maxWidth.value, maxHeight.value).dp
        Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation.value % 360f }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    drawCircle(Color(0xFF0D0C0B), r)
                    val step = 3.4.dp.toPx()
                    var ring = r * .40f
                    var dark = false
                    while (ring < r - step / 2) {
                        drawCircle(if (dark) Color(0xFF0D0C0B) else Color(0xFF161413), ring, style = Stroke(step / 2))
                        ring += step / 2; dark = !dark
                    }
                    drawCircle(accent.copy(alpha = .27f), r - .5.dp.toPx(), style = Stroke(1.dp.toPx()))
                    val label = r * .38f
                    drawCircle(CobreColors.Carvao, label + 3.dp.toPx())
                    drawCircle(accent.copy(alpha = .53f), label + 4.dp.toPx(), style = Stroke(2.dp.toPx()))
                }
                Cover(track, Modifier.fillMaxSize(.38f).clip(CircleShape))
                Canvas(Modifier.size(15.dp)) {
                    drawCircle(CobreColors.Carvao, 4.5.dp.toPx())
                    drawCircle(accent, 4.5.dp.toPx(), style = Stroke(2.dp.toPx()))
                }
            }
            // Reflexo fixo: a luz não gira com o disco.
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    Brush.sweepGradient(
                        0f to Color.Transparent, .08f to Color.White.copy(alpha = .11f), .16f to Color.Transparent,
                        .5f to Color.Transparent, .58f to Color.White.copy(alpha = .07f), .66f to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                    size.minDimension / 2f,
                )
            }
        }
        Canvas(
            Modifier.align(Alignment.TopEnd)
                .offset(x = stage * .051f, y = -stage * .044f)
                .size(stage * .353f, stage * .551f)
        ) {
            val w = size.width; val h = size.height
            val pivot = Offset(w * 70f / 96f, h * 22f / 150f)
            rotate(armAngle, pivot) {
                val elbow = Offset(w * 64f / 96f, h * 108f / 150f)
                val tip = Offset(w * 48f / 96f, h * 128f / 150f)
                val arm = Path().apply { moveTo(pivot.x, pivot.y); lineTo(elbow.x, elbow.y); lineTo(tip.x, tip.y) }
                drawPath(arm, Color(0xFFB9B0A6), style = Stroke(w * 4f / 96f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                rotate(35f, tip) {
                    drawRoundRect(CobreColors.Pedra, Offset(tip.x - w * 8f / 96f, tip.y - w * 6f / 96f), Size(w * 16f / 96f, w * 12f / 96f), CornerRadius(w * 2f / 96f))
                }
            }
            drawCircle(Color(0xFF2A2522), w * 15f / 96f, pivot)
            drawCircle(Color(0xFF4A423C), w * 15f / 96f, pivot, style = Stroke(1.dp.toPx()))
            drawCircle(accent, w * 6f / 96f, pivot)
        }
    }
}
