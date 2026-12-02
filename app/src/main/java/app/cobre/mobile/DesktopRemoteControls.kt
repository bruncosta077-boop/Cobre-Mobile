package app.cobre.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private data class DesktopPlayback(
    val title: String,
    val artist: String,
    val playing: Boolean,
    val position: Float,
    val duration: Float,
    val volume: Float?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DesktopRemoteEntry(
    repository: CobreIdRepository,
    origin: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    trackId: Int? = null,
    onTrackSent: () -> Unit = {},
    iconOnly: Boolean = false,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val refreshRequests = remember(origin) { Channel<Unit>(Channel.CONFLATED) }
    val network = remember(origin) { Mutex() }
    var playback by remember(origin) { mutableStateOf<DesktopPlayback?>(null) }
    var unavailable by remember(origin) { mutableStateOf(false) }
    var expanded by remember(origin) { mutableStateOf(false) }
    var busy by remember(origin) { mutableStateOf(false) }
    var commandError by remember(origin) { mutableStateOf<String?>(null) }
    var confirmSend by remember(origin, trackId) { mutableStateOf(false) }

    suspend fun refresh() {
        try {
            val info = repository.readDesktopNowPlaying(origin)
            val duration = info.optDouble("durationSeconds").toFloat().takeIf { it.isFinite() && it > 0f } ?: 0f
            val position = info.optDouble("positionSeconds").toFloat().takeIf(Float::isFinite) ?: 0f
            playback = DesktopPlayback(
                title = info.optString("title", ""),
                artist = info.optString("artist", ""),
                playing = info.optBoolean("playing"),
                position = position.coerceIn(0f, duration),
                duration = duration,
                volume = info.optDouble("volume").toFloat().takeIf(Float::isFinite)?.coerceIn(0f, 100f),
            )
            unavailable = false
        } catch (canceled: CancellationException) {
            throw canceled
        } catch (_: Exception) {
            playback = null
            unavailable = true
        }
    }

    LaunchedEffect(repository, origin, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                network.withLock { refresh() }
                val intervalMs = when {
                    unavailable -> 12_000L
                    expanded -> 2_000L
                    else -> 8_000L
                }
                withTimeoutOrNull(intervalMs) { refreshRequests.receive() }
            }
        }
    }

    fun command(action: String, value: Double? = null) {
        if (busy || playback == null) return
        busy = true
        commandError = null
        scope.launch {
            try {
                network.withLock {
                    repository.sendDesktopCommand(origin, action, value)
                    if (action == "play") onTrackSent()
                    delay(350)
                    refresh()
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: Exception) {
                commandError = if (failure is CobreIdException) failure.message
                    else "O computador não respondeu ao comando."
                refreshRequests.trySend(Unit)
            } finally {
                busy = false
            }
        }
    }

    val current = playback
    val title = current?.title.orEmpty()
    val playing = current?.playing == true && title.isNotBlank()
    val status = when {
        unavailable -> "Indisponível"
        current == null -> "Verificando conexão…"
        playing -> "Tocando · $title"
        title.isNotBlank() -> "Pausado · $title"
        else -> "Disponível"
    }
    val statusColor = if (playing) CobreColors.Patina else CobreColors.Pedra
    val shape = RoundedCornerShape(12.dp)

    val openControls: () -> Unit = {
        expanded = true
        commandError = null
        refreshRequests.trySend(Unit)
    }
    if (iconOnly) {
        IconButton(onClick = openControls, modifier = modifier) {
            Box {
                Icon(Icons.Outlined.Computer, "Controle do computador. $status", Modifier.size(23.dp), tint = accent)
                if (playing) Box(Modifier.align(Alignment.TopEnd).offset(x = 1.dp, y = (-1).dp)
                    .size(6.dp).background(statusColor, CircleShape))
            }
        }
    } else Row(
        modifier.fillMaxWidth().heightIn(min = 50.dp).clip(shape)
            .background(CobreColors.Elevado.copy(alpha = .66f)).border(1.dp, CobreColors.Linha, shape)
            .clickable(onClickLabel = "Controlar reprodução no computador", onClick = openControls)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Computer, null, Modifier.size(20.dp), tint = accent)
        Column(Modifier.weight(1f)) {
            Text("Computador", color = CobreColors.Creme, style = MaterialTheme.typography.labelLarge,
                fontFamily = CobreDisplay, fontWeight = FontWeight.SemiBold)
            Text(status, color = statusColor, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (playing) Box(Modifier.size(6.dp).background(statusColor, CircleShape))
        Icon(Icons.Default.KeyboardArrowRight, null, Modifier.size(18.dp), tint = CobreColors.Pedra)
    }

    if (expanded) {
        ModalBottomSheet(
            onDismissRequest = { expanded = false; confirmSend = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = CobreColors.Carvao,
            contentColor = CobreColors.Creme,
        ) {
            var seek by remember(title, current?.artist) { mutableStateOf<Float?>(null) }
            var volume by remember { mutableStateOf<Float?>(null) }
            val controlsEnabled = current != null && !busy
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Computer, null, Modifier.size(23.dp), tint = accent)
                    Text("Controle do computador", style = MaterialTheme.typography.titleMedium, fontFamily = CobreDisplay)
                }
                if (title.isBlank()) {
                    Text(if (current != null) "Nada tocando no computador" else status,
                        color = statusColor, style = MaterialTheme.typography.bodyMedium)
                    if (unavailable) TextButton(onClick = { refreshRequests.trySend(Unit) }) { Text("Tentar novamente") }
                } else {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontFamily = CobreDisplay,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(if (playing) "Tocando" else "Pausado", current?.artist.orEmpty())
                        .filter(String::isNotBlank).joinToString(" · "), color = statusColor,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (current != null) {
                    if (current.duration > 0f) {
                        val position = (seek ?: current.position).coerceIn(0f, current.duration)
                        MinimalPlayerSlider(value = position, valueRange = 0f..current.duration, enabled = controlsEnabled,
                            modifier = Modifier.semantics { contentDescription = "Posição no computador" }, color = accent,
                            onValueChange = { seek = it }, onValueChangeFinished = {
                                seek?.let { command("seek", it.toDouble()) }
                                seek = null
                            })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(time((position * 1000).toLong()), color = CobreColors.Pedra, style = MaterialTheme.typography.labelSmall)
                            Text(time((current.duration * 1000).toLong()), color = CobreColors.Pedra, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { command("previous") }, enabled = controlsEnabled) {
                            Icon(Icons.Default.SkipPrevious, "Faixa anterior no computador")
                        }
                        FilledIconButton(onClick = { command("toggle") }, enabled = controlsEnabled,
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent, contentColor = CobreColors.Carvao),
                            modifier = Modifier.padding(horizontal = 12.dp).size(52.dp)) {
                            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                if (playing) "Pausar no computador" else "Reproduzir no computador")
                        }
                        IconButton(onClick = { command("next") }, enabled = controlsEnabled) {
                            Icon(Icons.Default.SkipNext, "Próxima faixa no computador")
                        }
                    }
                    current.volume?.let { deviceVolume ->
                        val shownVolume = volume ?: deviceVolume
                        Text("Volume do computador · ${shownVolume.toInt()}%", color = CobreColors.Pedra,
                            style = MaterialTheme.typography.labelMedium)
                        MinimalPlayerSlider(value = shownVolume, valueRange = 0f..100f, enabled = controlsEnabled,
                            modifier = Modifier.semantics { contentDescription = "Volume do computador" }, color = accent,
                            onValueChange = { volume = it }, onValueChangeFinished = {
                                volume?.let { command("volume", it.toDouble()) }
                                volume = null
                            })
                    }
                }
                commandError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (trackId != null) {
                    if (confirmSend) {
                        Text("Esta faixa substitui a fila do computador. A reprodução no celular será pausada.",
                            color = CobreColors.Pedra, style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { confirmSend = false }) { Text("Cancelar") }
                            TextButton(enabled = controlsEnabled, onClick = {
                                confirmSend = false
                                command("play", trackId.toDouble())
                            }) { Text("Tocar no computador") }
                        }
                    } else {
                        CobreSecondaryButton("Tocar esta faixa no computador", Icons.Outlined.Computer,
                            enabled = controlsEnabled, modifier = Modifier.fillMaxWidth()) { confirmSend = true }
                    }
                }
            }
        }
    }
}
