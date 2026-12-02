package app.cobre.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun DesktopControlsDialog(repository: CobreIdRepository, origin: String, trackId: Int?,
    onSend: (Int) -> Unit, onClose: () -> Unit) {
    var title by remember { mutableStateOf("Consultando o computador…") }
    var playing by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(50f) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(0f) }
    var movingVolume by remember { mutableStateOf(false) }
    var movingPosition by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    suspend fun refresh() {
        try {
            val info = repository.readDesktopNowPlaying(origin)
            connected = true
            title = listOf(info.optString("title"), info.optString("artist")).filter(String::isNotBlank)
                .joinToString(" · ").ifBlank { "Nada tocando no computador" }
            playing = info.optBoolean("playing")
            if (!movingVolume) volume = info.optDouble("volume", 50.0).toFloat().coerceIn(0f, 100f)
            duration = info.optDouble("durationSeconds", 0.0).toFloat().coerceAtLeast(0f)
            if (!movingPosition) position = info.optDouble("positionSeconds", 0.0).toFloat().coerceIn(0f, duration)
            error = ""
        } catch (canceled: CancellationException) { throw canceled }
        catch (failure: Exception) {
            connected = false
            error = failure.message ?: "Computador indisponível."
        }
    }
    fun command(action: String, value: Double? = null) {
        if (busy) return
        busy = true
        scope.launch {
            try { repository.sendDesktopCommand(origin, action, value); delay(220); refresh() }
            catch (canceled: CancellationException) { throw canceled }
            catch (failure: Exception) { error = failure.message ?: "O computador não aceitou o comando." }
            finally { busy = false }
        }
    }
    LaunchedEffect(origin) {
        while (true) { if (!busy) refresh(); delay(4500) }
    }
    AlertDialog(onDismissRequest = onClose, title = { Text("Computador") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    IconButton(onClick = { command("previous") }, enabled = connected && !busy) { Icon(Icons.Default.SkipPrevious, "Anterior no computador") }
                    IconButton(onClick = { command("toggle") }, enabled = connected && !busy) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pausar no computador" else "Tocar no computador")
                    }
                    IconButton(onClick = { command("next") }, enabled = connected && !busy) { Icon(Icons.Default.SkipNext, "Próxima no computador") }
                }
                if (duration > 0f) {
                    Text("Posição", style = MaterialTheme.typography.labelSmall)
                    Slider(value = position.coerceIn(0f, duration), valueRange = 0f..duration, enabled = connected && !busy,
                        onValueChange = { movingPosition = true; position = it },
                        onValueChangeFinished = { movingPosition = false; command("seek", position.toDouble()) })
                }
                Text("Volume do computador · ${volume.toInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(value = volume, valueRange = 0f..100f, enabled = connected && !busy,
                    onValueChange = { movingVolume = true; volume = it },
                    onValueChangeFinished = { movingVolume = false; command("volume", volume.toDouble()) })
                if (error.isNotBlank()) Text(error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { if (trackId != null) TextButton(enabled = connected && !busy, onClick = { onSend(trackId) }) { Text("Enviar faixa…") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Fechar") } },
    )
}
