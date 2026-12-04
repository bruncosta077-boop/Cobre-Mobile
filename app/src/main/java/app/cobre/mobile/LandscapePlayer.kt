package app.cobre.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** A capa ocupa a altura disponível. A barra de reprodução fica visível mesmo com letras longas. */
@Composable
internal fun LandscapePlayer(
    titleBar: @Composable () -> Unit,
    artwork: @Composable (Modifier) -> Unit,
    trackInfo: @Composable () -> Unit,
    sidePanel: @Composable () -> Unit,
    timeline: @Composable () -> Unit,
    transport: @Composable () -> Unit,
    volume: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = if (maxWidth >= 760.dp) 28.dp else 18.dp
        val wide = maxWidth >= 640.dp
        val rail = RoundedCornerShape(15.dp)
        Column(Modifier.fillMaxSize()) {
            titleBar()
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = gap, vertical = 4.dp),
            ) {
                val artworkSize = minOf(maxHeight, maxWidth * .43f, 400.dp)
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    artwork(Modifier.size(artworkSize))
                    Column(
                        Modifier.weight(1f).fillMaxHeight().padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        trackInfo()
                        Box(Modifier.weight(1f).fillMaxWidth()) { sidePanel() }
                    }
                }
            }
            Column(
                Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 6.dp)
                    .fillMaxWidth().clip(rail)
                    .background(CobreColors.Grafite.copy(alpha = .94f))
                    .border(1.dp, CobreColors.Linha, rail)
                    .padding(horizontal = 12.dp, vertical = 3.dp),
            ) {
                if (!wide) timeline()
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (wide) Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        Box(Modifier.widthIn(max = 340.dp)) { timeline() }
                    }
                    transport()
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        Box(Modifier.widthIn(max = 240.dp)) { volume() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LandscapeLyrics(
    trackKey: String?,
    lyrics: TrackLyrics,
    positionMs: Long,
    accent: Color,
    onSeek: (Long) -> Unit,
) {
    val active = if (lyrics.synchronized) lyrics.activeLine(positionMs) else -1
    val listState = rememberFollowingLyrics(trackKey, lyrics, active)
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(lyrics.lines) { index, line ->
            val current = index == active
            val time = line.timeMs
            Text(
                line.text,
                modifier = Modifier.fillMaxWidth()
                    .then(if (time != null) Modifier.clickable(onClickLabel = "Avançar para este verso") { onSeek(time) } else Modifier)
                    .padding(vertical = 3.dp),
                color = when {
                    current -> accent
                    active < 0 -> CobreColors.Creme
                    else -> CobreColors.Pedra
                },
                fontFamily = CobreDisplay,
                fontWeight = if (current) FontWeight.ExtraBold else FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 1.2.em,
            )
        }
    }
}

@Composable
internal fun LandscapeNextTrack(next: Track?) {
    if (next != null) {
        Column(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .08f)))
            Text("A seguir", color = CobreColors.Pedra, fontFamily = CobreMono, fontSize = 10.sp)
            Text(
                next.title,
                color = CobreColors.Creme,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                next.artist,
                color = CobreColors.Pedra,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
