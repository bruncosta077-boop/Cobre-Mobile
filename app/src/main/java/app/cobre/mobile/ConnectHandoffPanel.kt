package app.cobre.mobile

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

internal data class ConnectDevice(
    val id: String,
    val name: String,
    val current: Boolean,
    val libraryId: String,
    val canSend: Boolean,
    val title: String?,
    val handoffId: String?,
    val status: String?,
    val canPlay: Boolean = false,
    val canNext: Boolean = false,
    val canPrevious: Boolean = false,
    val playing: Boolean = false,
    val extraLibraryId: String = "",
) {
    fun accepts(id: String?) = !id.isNullOrBlank() && (id == libraryId || id == extraLibraryId)
}

internal fun parseConnectDevices(root: JSONObject): List<ConnectDevice> {
    val list = root.optJSONArray("devices") ?: return emptyList()
    return (0 until list.length()).mapNotNull { index ->
        val row = list.optJSONObject(index) ?: return@mapNotNull null
        val state = row.optJSONObject("connect")
        val transfer = row.optJSONObject("handoff")
        val tv = row.optString("type") == "tv" && state?.optBoolean("mobileControl") == true
        ConnectDevice(row.getString("id"), row.optString("name", "Aparelho Cobre"), row.optBoolean("current"),
            state?.optString("libraryId").orEmpty(), state?.optBoolean("canSendQueue") == true,
            row.optJSONObject("meta")?.optJSONObject("nowPlaying")?.optString("title")?.takeIf(String::isNotBlank),
            transfer?.optString("id"), transfer?.optString("status"),
            tv && state?.optBoolean("canPlay") == true, tv && state?.optBoolean("canNext") == true,
            tv && state?.optBoolean("canPrevious") == true, state?.optBoolean("playRequested") == true,
            state?.optString("extraLibraryId").orEmpty())
    }
}

@Composable
internal fun ConnectHandoffPanel(
    listDevices: suspend () -> List<ConnectDevice>,
    send: suspend (from: String, to: String) -> String,
    control: suspend (device: String, action: String) -> Unit,
    button: @Composable (label: String, enabled: Boolean, action: () -> Unit) -> Unit,
) {
    var devices by remember { mutableStateOf(emptyList<ConnectDevice>()) }
    var transferId by remember { mutableStateOf<String?>(null) }
    var transferUntil by remember { mutableStateOf(0L) }
    var submitting by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf(true) }
    var feedback by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (true) {
            try {
                devices = listDevices()
                online = true
                val own = devices.firstOrNull(ConnectDevice::current)
                val id = transferId
                if (id != null && own?.handoffId == id) {
                    val outcome = when (own.status) {
                        "applied" -> "Reprodução transferida."
                        "source_not_paused" -> "Destino pronto. A origem não confirmou a pausa."
                        "unavailable", "expired" -> "Transferência interrompida. Confira a conexão dos aparelhos."
                        else -> null
                    }
                    if (outcome != null) { feedback = outcome; transferId = null }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                online = false
            }
            if (transferId != null && SystemClock.elapsedRealtime() >= transferUntil) {
                feedback = "A transferência não foi confirmada."
                transferId = null
            }
            delay(if (online) 1_800L else 3_000L)
        }
    }

    fun request(from: String, to: String) {
        if (submitting || transferId != null) return
        submitting = true
        feedback = "Transferindo reprodução…"
        scope.launch {
            try {
                transferId = send(from, to)
                transferUntil = SystemClock.elapsedRealtime() + 49_000
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                feedback = error.message ?: "Não foi possível transferir a reprodução."
            } finally {
                submitting = false
            }
        }
    }

    val own = devices.firstOrNull(ConnectDevice::current)
    fun command(device: String, action: String) {
        if (submitting) return
        submitting = true
        feedback = ""
        scope.launch {
            try {
                control(device, action)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                feedback = failure.message ?: "A TV não respondeu."
            } finally { submitting = false }
        }
    }

    val targets = devices.filter { !it.current && (it.canPlay || it.canNext || it.canPrevious ||
        it.accepts(own?.libraryId) || own?.accepts(it.libraryId) == true) }
    val ready = online && transferId == null && !submitting
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (targets.isEmpty()) Text(
            if (!online) "Reconectando ao Cobre Server…"
            else "Abra o Cobre em outro aparelho conectado à mesma biblioteca.",
        )
        for (target in targets) {
            Column(Modifier.fillMaxWidth()) {
                Text(target.name)
                target.title?.let { Text(it, maxLines = 1) }
                if (target.accepts(own?.libraryId) || own?.accepts(target.libraryId) == true) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    button("Enviar fila", ready && own?.canSend == true && target.accepts(own.libraryId)) { own?.let { request(it.id, target.id) } }
                    button("Trazer fila", ready && target.canSend && own?.accepts(target.libraryId) == true) { own?.let { request(target.id, it.id) } }
                }
                if (target.canPlay || target.canNext || target.canPrevious) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    button("Anterior", ready && target.canPrevious) { command(target.id, "previous") }
                    button(if (target.playing) "Pausar" else "Tocar", ready && target.canPlay) {
                        command(target.id, if (target.playing) "pause" else "play")
                    }
                    button("Próxima", ready && target.canNext) { command(target.id, "next") }
                }
            }
        }
        if (feedback.isNotBlank()) Text(feedback)
    }
}
