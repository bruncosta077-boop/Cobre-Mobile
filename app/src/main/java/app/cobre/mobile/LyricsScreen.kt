package app.cobre.mobile

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Papel visual de uma linha de letra em relação à linha ativa. */
internal enum class LyricRole { Past, Active, Upcoming }

/** Sem linha ativa (active < 0) todas as linhas ficam como próximas. */
internal fun lyricRole(index: Int, active: Int): LyricRole = when {
    active < 0 || index > active -> LyricRole.Upcoming
    index == active -> LyricRole.Active
    else -> LyricRole.Past
}

private const val USER_SCROLL_PAUSE_MS = 4_000L

@Composable
internal fun rememberFollowingLyrics(trackKey: String?, lyrics: TrackLyrics?, active: Int): androidx.compose.foundation.lazy.LazyListState {
    val listState = rememberLazyListState()
    val animate = animationsEnabled()
    var userScrollAt by remember(trackKey) { mutableLongStateOf(0L) }
    var autoScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(listState, trackKey) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !autoScrolling) userScrollAt = SystemClock.elapsedRealtime()
        }
    }
    LaunchedEffect(trackKey, lyrics, active) {
        if (lyrics == null || lyrics.lines.isEmpty()) return@LaunchedEffect
        if (SystemClock.elapsedRealtime() - userScrollAt < USER_SCROLL_PAUSE_MS && userScrollAt > 0) return@LaunchedEffect
        autoScrolling = true
        try {
            val index = active.coerceAtLeast(0)
            if (animate && index > 0) listState.animateScrollToItem(index) else listState.scrollToItem(index)
        } finally {
            autoScrolling = false
        }
    }
    return listState
}

/** Tela cheia da letra: acompanha a música, toque numa linha sincronizada para pular até ela. */
@Composable internal fun LyricsScreen(
    track: Track?,
    lyrics: TrackLyrics?,
    loading: Boolean,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    accent: Color,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    progressStyle: ProgressStyle,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val animate = animationsEnabled()
    val synced = lyrics?.synchronized == true
    val active = if (synced) lyrics!!.activeLine(positionMs) else -1
    val listState = rememberFollowingLyrics(track?.uri?.toString(), lyrics, active)
    Box(
        Modifier.fillMaxSize()
            .drawBehind {
                drawRect(CobreColors.Carvao)
                drawRect(Brush.radialGradient(0f to Color(0xFF3A1D0E), .5f to Color(0xFF1A1512), 1f to CobreColors.Carvao, center = Offset(size.width / 2f, 0f), radius = size.width * 1.1f))
            }
            .pointerInput(Unit) { detectTapGestures { } } // não deixa o toque atravessar para o player
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, "Fechar letra", tint = CobreColors.Creme) }
                Cover(track, Modifier.size(40.dp).clip(CircleShape).border(1.dp, accent.copy(alpha = .53f), CircleShape), pixels = 144)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(track?.title.orEmpty(), color = CobreColors.Creme, fontFamily = CobreDisplay, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, letterSpacing = (-0.015).em, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track?.artist.orEmpty(), color = CobreColors.Pedra, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (synced) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(CobreColors.Patina))
                    Spacer(Modifier.width(6.dp))
                    Text("SINCRONIZADA", color = CobreColors.Patina, fontFamily = CobreMono, fontWeight = FontWeight.Medium, fontSize = 9.5.sp, letterSpacing = .12.em)
                }
            }
            val fade = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, .14f to Color.Black, .78f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val centerPad = maxHeight * .42f // a linha ativa para perto do meio da área da letra
                when {
                    loading -> CircularProgressIndicator(color = accent)
                    lyrics == null -> Text("Não encontramos a letra desta faixa. Conecte-se à internet e tente novamente.", color = CobreColors.Pedra, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
                    lyrics.instrumental -> Text("Faixa instrumental", color = CobreColors.Pedra, fontFamily = CobreDisplay, fontSize = 18.sp)
                    synced -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().then(fade),
                        contentPadding = PaddingValues(start = 26.dp, end = 26.dp, top = centerPad, bottom = centerPad),
                    ) {
                        itemsIndexed(lyrics.lines) { index, line ->
                            val role = lyricRole(index, active)
                            val color by animateColorAsState(
                                when (role) {
                                    LyricRole.Active -> CobreColors.Creme
                                    LyricRole.Upcoming -> CobreColors.Pedra.copy(alpha = .55f)
                                    LyricRole.Past -> CobreColors.Pedra.copy(alpha = .35f)
                                },
                                tween(if (animate) T_BASE else 0), label = "linha",
                            )
                            val time = line.timeMs
                            Text(
                                line.text,
                                color = color,
                                fontFamily = CobreDisplay,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (role == LyricRole.Active) 27.sp else 23.sp,
                                lineHeight = 1.18.em,
                                letterSpacing = (-0.025).em,
                                modifier = Modifier.fillMaxWidth()
                                    .then(if (time != null) Modifier.clickable { onSeek(time) } else Modifier)
                                    .padding(vertical = 9.dp),
                            )
                        }
                    }
                    else -> Column(Modifier.fillMaxSize().then(fade).verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        lyrics.lines.forEach { Text(it.text, color = CobreColors.Creme, fontSize = 18.sp, lineHeight = 27.sp) }
                    }
                }
            }
            val panel = RoundedCornerShape(20.dp)
            Column(
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth().clip(panel)
                    .background(Color(0x0DECE6DF)).border(1.dp, Color.White.copy(alpha = .07f), panel)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                var scrubMs by remember { mutableStateOf<Long?>(null) }
                ProgressBar(progressStyle, track, positionMs, durationMs, playing, accent, compact = true, onScrub = { scrubMs = it }, onSeek = onSeek)
                val shownMs = scrubMs ?: positionMs
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(time(shownMs), color = CobreColors.Pedra, fontFamily = CobreMono, fontSize = 11.sp)
                    Text("-${time((durationMs - shownMs).coerceAtLeast(0))}", color = CobreColors.Pedra, fontFamily = CobreMono, fontSize = 11.sp)
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.SkipPrevious, "Anterior", tint = CobreColors.Creme, modifier = Modifier.size(26.dp)) }
                    Spacer(Modifier.width(18.dp))
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(accent).sheen().clickable(onClick = onToggle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pausar" else "Reproduzir", tint = Color(onAccentInk(accent.toArgb())), modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.SkipNext, "Próxima", tint = CobreColors.Creme, modifier = Modifier.size(26.dp)) }
                }
            }
        }
    }
}
