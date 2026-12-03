@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package app.cobre.mobile

import android.content.Context
import android.media.AudioTrack
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

internal enum class MobilePreparation(val label: String?) {
    ORIGINAL(null), LOCAL_FLAC("Convertido para FLAC no celular"),
    OFFLINE("Cópia offline"), OFFLINE_FLAC("Cópia offline convertida para FLAC no celular"),
}

internal class MobileSignalSession {
    val audio = PlaybackSignalObserver()
    val streams = AudioStreamSignals()
    @Volatile private var track = WeakReference<AudioTrack>(null)
    private val preparations = LinkedHashMap<Uri, MobilePreparation>()

    fun observeTrack(value: AudioTrack) { track = WeakReference(value) }
    @Synchronized fun preparationFor(uri: Uri): MobilePreparation? = preparations[uri]
    @Synchronized fun recordPreparation(uri: Uri, chosen: Uri, resolved: Uri) {
        preparations.remove(uri)
        preparations[uri] = when {
            uri != chosen && chosen != resolved -> MobilePreparation.OFFLINE_FLAC
            uri != chosen -> MobilePreparation.OFFLINE
            chosen != resolved -> MobilePreparation.LOCAL_FLAC
            else -> MobilePreparation.ORIGINAL
        }
        if (preparations.size > 12) preparations.remove(preparations.keys.first())
    }

    fun activeDevice(): String? = runCatching {
        val output = track.get() ?: return@runCatching null
        if (output.playState != AudioTrack.PLAYSTATE_PLAYING) null else output.routedDevice?.let(::audioDeviceName)
    }.getOrNull()
}

internal data class MobileSignalView(
    val source: SignalFormat?,
    val pipeline: SignalFormat?,
    val output: SinkSignal?,
    val activeDevice: String?,
    val preparation: String?,
    val effects: List<String>,
)

private fun localAudioFormat(context: Context, uri: Uri): SignalFormat? {
    if (uri.scheme !in setOf("content", "file")) return null
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("audio/") != true) continue
            fun number(key: String) = if (format.containsKey(key)) format.getInteger(key) else 0
            return SignalFormat(signalCodec(mime), number(MediaFormat.KEY_SAMPLE_RATE),
                signalBits(number(MediaFormat.KEY_PCM_ENCODING)), number(MediaFormat.KEY_CHANNEL_COUNT))
        }
    } catch (_: Exception) {
        return null
    } finally {
        extractor.release()
    }
    return null
}

@Composable
internal fun MobileAudioPathDialog(track: Track, onClose: () -> Unit) {
    val context = LocalContext.current
    val origin by produceState<SignalFormat?>(null, track.uri) {
        value = withContext(Dispatchers.IO) { localAudioFormat(context, track.uri) }
    }
    val signal by produceState<MobileSignalView?>(null, track.uri, track.id) {
        while (isActive) {
            value = PlaybackService.audioPath(track)
            delay(750)
        }
    }
    val routes by produceState(emptyList<String>(), track.uri) {
        while (isActive) {
            value = withContext(Dispatchers.IO) { predictedAudioRoutes(context) }
            delay(1_500)
        }
    }
    val source = (signal?.source ?: origin)?.label().orEmpty()
    val output = signal?.output
    val inputRate = signal?.pipeline?.rate ?: 0
    val rate = output?.format?.rate ?: 0
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Caminho do áudio") },
        text = {
            Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SignalRow("Arquivo original", source.ifBlank {
                    track.displayName.substringAfterLast('.', "").uppercase().ifBlank { "Dados de origem indisponíveis" }
                })
                signal?.preparation?.let { SignalRow("Preparação", it) }
                SignalRow("Entrada do player", signal?.pipeline?.label().orEmpty().ifBlank { "Aguardando leitura da faixa" })
                if (inputRate > 0 && rate > 0 && inputRate != rate) {
                    SignalRow("Conversão de taxa no player", signalRateLabel(inputRate) + " → " + signalRateLabel(rate))
                }
                val effects = signal?.effects.orEmpty()
                if (effects.isNotEmpty()) SignalRow("Processamento ativo", effects.joinToString(" · "))
                val mode = output?.let { listOfNotNull(it.format.label(), "Offload".takeIf { _ -> it.offload },
                    "Túnel de áudio".takeIf { _ -> it.tunneling }).joinToString(" · ") }
                SignalRow("Formato aberto no Android", mode ?: "Aguardando saída")
                val active = signal?.activeDevice
                SignalRow(if (active != null) "Rota ativa" else "Rota prevista pelo Android",
                    active ?: routes.joinToString(" / ").ifBlank { "Rota não informada" })
                Text("O formato aberto no Android pode passar pelo mixer ou pelo equipamento conectado.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Fechar") } },
    )
}

@Composable
private fun SignalRow(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(detail, style = MaterialTheme.typography.bodyMedium)
    }
}
