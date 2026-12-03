package app.cobre.mobile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

internal enum class MobileAlbumLayout(val key: String, val label: String) {
    Square("square", "Quadradas"),
    Round("round", "Redondas"),
    Records("records", "Discos");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: Square
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MobileRecordCarousel(
    albums: List<Album>,
    selectedKey: String?,
    onSelected: (String) -> Unit,
    onOpen: (Album) -> Unit,
    onPlay: (List<Track>) -> Unit,
    onQueue: (List<Track>) -> Unit,
    onRepair: (Album) -> Unit,
    opening: Boolean,
    artwork: @Composable (Album) -> Modifier,
) {
    if (albums.isEmpty()) return
    val initialPage = remember(albums) { albums.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = initialPage) { albums.size }
    val onSelection by rememberUpdatedState(onSelected)
    val motion = animationsEnabled()
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary
    val index = pager.currentPage.coerceIn(albums.indices)
    val selected = albums[index]
    LaunchedEffect(albums, pager) {
        if (pager.currentPage != initialPage) pager.scrollToPage(initialPage)
        snapshotFlow { pager.settledPage }.collect { page ->
            albums.getOrNull(page)?.let { onSelection(it.key) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val width = minOf(294.dp, maxWidth * .80f, ((maxHeight - 63.dp) / .83f).coerceAtLeast(1.dp))
        val height = width * .83f
        val padding = PaddingValues(horizontal = ((maxWidth - width) / 2).coerceAtLeast(0.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                state = pager, pageSize = PageSize.Fixed(width), contentPadding = padding,
                pageSpacing = 10.dp, modifier = Modifier.fillMaxWidth().height(height + 8.dp),
                key = { albums[it].key },
            ) { page ->
                val album = albums[page]
                val shape = RoundedCornerShape(15.dp)
                var menu by remember(album.key) { mutableStateOf(false) }
                Box(
                    Modifier.size(width, height).graphicsLayer {
                        if (motion) {
                            val offset = (pager.currentPage + pager.currentPageOffsetFraction - page).coerceIn(-1f, 1f)
                            scaleX = 1f - abs(offset) * .11f
                            scaleY = scaleX
                            alpha = 1f - abs(offset) * .25f
                            rotationY = offset * 10f
                            cameraDistance = width.toPx() * 4f
                        }
                    }.clip(shape).semantics { contentDescription = album.title }.combinedClickable(
                        onClickLabel = "Abrir álbum",
                        onClick = {
                            if (page == pager.currentPage) {
                                onSelection(album.key)
                                onOpen(album)
                            } else scope.launch {
                                if (motion) pager.animateScrollToPage(page) else pager.scrollToPage(page)
                            }
                        },
                        onLongClickLabel = "Opções do álbum",
                        onLongClick = { menu = true },
                    ),
                ) {
                    val retract by animateFloatAsState(
                        if (opening && page == index) 1f else 0f, tween(145, easing = WarmEasing),
                        label = "disc-retract",
                    )
                    Canvas(Modifier.align(Alignment.CenterEnd).padding(end = 3.dp).size(height * .91f)
                        .graphicsLayer { translationX = -width.toPx() * .16f * retract; alpha = 1f - retract }) {
                        val radius = size.minDimension / 2f
                        drawCircle(Color(0xFF181513), radius)
                        for (ring in 1..9) {
                            drawCircle(Color(0xFF3F332C), radius * (.42f + ring * .06f), style = Stroke(.7.dp.toPx()))
                        }
                        drawCircle(accent.copy(alpha = .7f), radius * .24f)
                        drawCircle(Color(0xFF181513), radius * .035f)
                    }
                    Cover(album.tracks.firstOrNull(), Modifier.align(Alignment.CenterStart).then(artwork(album)).size(height)
                        .clip(shape).border(if (page == index) 1.5.dp else 1.dp, if (page == index) accent else CobreColors.Linha, shape),
                        thumbnail = true)
                    AlbumLayoutMenu(menu, { menu = false }, album, { onSelection(it.key); onOpen(it) }, onPlay, onQueue, onRepair)
                }
            }
            Text(selected.title, color = CobreColors.Creme, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp))
            val caption = listOfNotNull(selected.artist.takeIf(String::isNotBlank), selected.year.takeIf { it > 0 }?.toString(), "${index + 1} de ${albums.size}")
            Text(caption.joinToString(" · "), color = CobreColors.Pedra, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        }
    }
}


@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun RecordAlbumTransition(
    album: Album?,
    browse: @Composable (Boolean, @Composable (Album) -> Modifier) -> Unit,
    detail: @Composable (Album, Modifier) -> Unit,
) {
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = album,
            contentKey = { it?.key },
            transitionSpec = {
                fadeIn(tween(durationMillis = 185, delayMillis = 45)) togetherWith fadeOut(tween(175))
            },
            label = "record-album",
        ) { shown ->
            val visibility = this
            val cover: @Composable (Album) -> Modifier = { record ->
                Modifier.sharedElement(
                    rememberSharedContentState(record.key),
                    animatedVisibilityScope = visibility,
                    boundsTransform = { _, _ -> tween(285, easing = WarmEasing) },
                )
            }
            if (shown == null) browse(album != null, cover)
            else detail(shown, cover(shown))
        }
    }
}

@Composable
internal fun AlbumLayoutMenu(
    expanded: Boolean, close: () -> Unit, album: Album, open: (Album) -> Unit,
    play: (List<Track>) -> Unit, queue: (List<Track>) -> Unit, repair: (Album) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = close) {
        DropdownMenuItem(text = { Text("Reproduzir álbum") }, onClick = { close(); play(album.tracks) })
        DropdownMenuItem(text = { Text("Adicionar à fila") }, onClick = { close(); queue(album.tracks) })
        AlbumRepairMenuItem { close(); repair(album) }
        DropdownMenuItem(text = { Text("Abrir álbum") }, onClick = { close(); open(album) })
    }
}
