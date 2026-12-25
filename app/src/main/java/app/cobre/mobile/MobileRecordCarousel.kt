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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
    preview: Boolean = false,
) {
    if (albums.isEmpty()) return
    val initialPage = remember(albums) { albums.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = initialPage) { albums.size }
    val onSelection by rememberUpdatedState(onSelected)
    val motion = animationsEnabled()
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val fling = PagerDefaults.flingBehavior(pager, pagerSnapDistance = PagerSnapDistance.atMost(if (motion) 4 else 1))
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

    val wide = LocalWideMobileLayout.current
    val titleStyle = if (wide) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium
    val captionStyle = MaterialTheme.typography.bodySmall
    val titleGap = if (wide) 6.dp else 12.dp
    val captionGap = if (wide) 2.dp else 4.dp
    val pagerClearance = 8.dp
    val footerHeight = with(LocalDensity.current) {
        titleStyle.lineHeight.toDp() + captionStyle.lineHeight.toDp() + titleGap + captionGap + 6.dp
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val artworkHeight = (maxHeight - footerHeight - pagerClearance).coerceAtLeast(1.dp)
        val width = minOf(294.dp, maxWidth * .80f, artworkHeight / .83f)
        val height = width * .83f
        val padding = PaddingValues(horizontal = ((maxWidth - width) / 2).coerceAtLeast(0.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                state = pager, pageSize = PageSize.Fixed(width), contentPadding = padding,
                pageSpacing = 10.dp, beyondViewportPageCount = 1, flingBehavior = fling,
                modifier = Modifier.fillMaxWidth().height(height + pagerClearance).recordEdgeScroll(pager, direction),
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
                        onLongClick = if (preview) null else ({ menu = true }),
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
                        pixels = 320, allowRemote = !preview)
                    if (!preview) AlbumLayoutMenu(menu, { menu = false }, album, { onSelection(it.key); onOpen(it) }, onPlay, onQueue, onRepair)
                }
            }
            Text(selected.title, color = CobreColors.Creme, style = titleStyle, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = titleGap))
            val caption = listOfNotNull(selected.artist.takeIf(String::isNotBlank), selected.year.takeIf { it > 0 }?.toString(), "${index + 1} de ${albums.size}")
            Text(caption.joinToString(" · "), color = CobreColors.Pedra, style = captionStyle,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = captionGap, bottom = 4.dp))
        }
    }
}


@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.recordEdgeScroll(pager: PagerState, direction: Float): Modifier =
    pointerInput(pager, direction) {
        coroutineScope {
            val frames = this
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val zone = size.width * .20f
                if (zone <= 0f) return@awaitEachGesture
                val step = { (pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing).toFloat() }
                var edge = 0f
                var assist: Job? = null
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val pointer = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                        if (event.changes.count { it.pressed } != 1) break
                        val drag = pointer.position - down.position
                        val isHorizontal = abs(drag.x) > viewConfiguration.touchSlop && abs(drag.x) > abs(drag.y)
                        val x = pointer.position.x
                        val strength = when {
                            !isHorizontal || !pointer.isConsumed -> 0f
                            drag.x < 0f && x < zone -> (zone - x) / zone
                            drag.x > 0f && x > size.width - zone -> -(x - (size.width - zone)) / zone
                            else -> 0f
                        }.coerceIn(-1f, 1f)
                        val nextEdge = direction * strength * abs(strength)
                        if (nextEdge == 0f || edge * nextEdge < 0f) {
                            assist?.cancel()
                            assist = null
                        }
                        edge = nextEdge
                        if (edge == 0f || assist?.isActive == true) continue
                        assist = frames.launch {
                            delay(145)
                            var previous = withFrameNanos { it }
                            val start = previous
                            while (edge != 0f && pager.isScrollInProgress) {
                                val now = withFrameNanos { it }
                                val seconds = ((now - previous) / 1_000_000_000f).coerceAtMost(.035f)
                                val ramp = ((now - start) / 320_000_000f).coerceIn(0f, 1f)
                                previous = now
                                if (edge > 0f && !pager.canScrollForward || edge < 0f && !pager.canScrollBackward) break
                                // Feed the ongoing native drag. The Pager still handles settling and release velocity.
                                pager.dispatchRawDelta(edge * ramp * step() * 6f * seconds)
                            }
                        }
                    }
                } finally {
                    assist?.cancel()
                }
            }
        }
    }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun RecordAlbumTransition(
    selectedAlbum: () -> Album?,
    browse: @Composable (Boolean, @Composable (Album) -> Modifier) -> Unit,
    detail: @Composable (Album, Modifier) -> Unit,
) {
    val album = selectedAlbum()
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
        TrackActionItems(album.tracks, close)
        DropdownMenuItem(text = { Text("Adicionar à fila") }, onClick = { close(); queue(album.tracks) })
        AlbumRepairMenuItem { close(); repair(album) }
        DropdownMenuItem(text = { Text("Abrir álbum") }, onClick = { close(); open(album) })
    }
}
