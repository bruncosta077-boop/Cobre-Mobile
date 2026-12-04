package app.cobre.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.net.Uri
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

internal data class JamInvitation(val server: String, val code: String)
internal data class JamTrack(val trackId: Int, val title: String, val artist: String, val album: String, val queueId: String, val guest: String)
internal data class JamGuestRoom(val name: String, val guests: Int, val queue: List<JamTrack>)
private data class JamGuestSession(val server: String, val token: String)
private class JamConnectionError(message: String, val expired: Boolean) : IOException(message)

private val invitePattern = Regex("[A-HJ-NP-Z2-9]{8}")

internal fun jamServerOrigin(raw: String): String {
    val trimmed = raw.trim()
    val value = if (trimmed.contains("://")) trimmed else "http://$trimmed"
    val uri = runCatching { URI(value) }.getOrNull()
    val scheme = uri?.scheme?.lowercase(Locale.ROOT)
    val host = uri?.host?.lowercase(Locale.ROOT)
    require(uri != null && scheme in setOf("http", "https") && !host.isNullOrBlank() && uri.userInfo == null &&
        uri.rawPath.orEmpty() in listOf("", "/") && uri.rawQuery == null && uri.rawFragment == null &&
        (uri.port == -1 || uri.port in 1..65535) && (scheme == "https" || DesktopEndpoint.isAllowedHost(host))) {
        "Informe o endereço do Cobre Server mostrado na TV."
    }
    val port = if (uri.port == -1 && scheme == "http") 8080 else uri.port
    return URI(scheme, null, host, port, null, null, null).toString()
}

private fun jamCode(raw: String): String = raw.uppercase(Locale.ROOT).filterNot { it == '-' || it.isWhitespace() }.also {
    require(it.matches(invitePattern)) { "Confira o código de oito caracteres mostrado na TV." }
}

internal fun parseJamQr(raw: String, now: Long = System.currentTimeMillis()): JamInvitation {
    val link = Uri.parse(raw.trim())
    require(link.scheme == "cobre" && link.authority == "jam" && link.path.isNullOrEmpty() && link.fragment == null &&
        link.queryParameterNames == setOf("v", "server", "code", "expires") &&
        link.queryParameterNames.all { link.getQueryParameters(it).size == 1 } && link.getQueryParameter("v") == "1") {
        "Leia o QR exibido em Cobre Jam na TV."
    }
    val expiry = link.getQueryParameter("expires")?.toLongOrNull()
    require(expiry != null && expiry > now && expiry <= now + 4 * 60 * 60_000L + 60_000L) { "O convite expirou. Abra outra sessão na TV." }
    return JamInvitation(jamServerOrigin(link.getQueryParameter("server").orEmpty()), jamCode(link.getQueryParameter("code").orEmpty()))
}

private suspend fun jamRequest(server: String, route: String, data: JSONObject, token: String? = null): JSONObject = withContext(Dispatchers.IO) {
    val connection = (URL("$server/v1/jam/$route").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        instanceFollowRedirects = false
        connectTimeout = 5_000
        readTimeout = 7_000
        useCaches = false
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("Accept", "application/json")
        token?.let { setRequestProperty("Authorization", "Bearer $it") }
    }
    try {
        connection.outputStream.use { it.write(data.toString().toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        val ok = status in 200..299
        val body = (if (ok) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { reader ->
            val out = StringBuilder()
            val chunk = CharArray(1024)
            while (true) {
                val count = reader.read(chunk)
                if (count < 0) break
                if (out.length + count > 128_000) throw IOException("O Server enviou uma lista grande demais.")
                out.append(chunk, 0, count)
            }
            out.toString()
        }.orEmpty()
        val json = if (ok) JSONObject(body) else runCatching { JSONObject(body) }.getOrDefault(JSONObject())
        if (!ok) throw JamConnectionError(
            if (status == 404) "Atualize o Cobre Server para usar o Jam."
            else json.optString("message").takeIf(String::isNotBlank) ?: "O Cobre Server não respondeu ao Jam.",
            status == 410 || status == 401,
        )
        json
    } finally {
        connection.disconnect()
    }
}

internal class MobileJamState {
    private var session by mutableStateOf<JamGuestSession?>(null)
    private val gate = Mutex()
    var room by mutableStateOf<JamGuestRoom?>(null)
        private set
    var results by mutableStateOf(emptyList<JamTrack>())
        private set
    var resultQuery by mutableStateOf("")
        private set
    var searching by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf("")

    suspend fun join(server: String, code: String) = operation {
        val origin = jamServerOrigin(server)
        val response = jamRequest(origin, "join", JSONObject().put("code", jamCode(code)))
        val token = response.getString("token")
        check(token.matches(Regex("[A-Za-z0-9_-]{43}"))) { "O convite retornou uma sessão inválida." }
        session = JamGuestSession(origin, token)
        applyRoom(response)
    }

    suspend fun sync(query: String) = gate.withLock {
        val active = session ?: return@withLock
        report {
            val reply = jamRequest(active.server, "guest", JSONObject().put("action", "sync").put("query", query.trim()), active.token)
            applyRoom(reply)
            resultQuery = reply.getString("query")
            results = tracks(reply, "results")
            searching = reply.optBoolean("searching")
        }
    }

    suspend fun add(track: JamTrack) = operation {
        val current = session ?: return@operation
        applyRoom(jamRequest(current.server, "guest", JSONObject().put("action", "add").put("trackId", track.trackId), current.token))
    }

    suspend fun leave() = operation {
        val current = session ?: return@operation
        try { jamRequest(current.server, "guest", JSONObject().put("action", "leave"), current.token) }
        finally { clear() }
    }

    private suspend fun operation(block: suspend () -> Unit) = gate.withLock {
        busy = true
        try { report(block) } finally { busy = false }
    }

    private suspend fun report(block: suspend () -> Unit) {
        try {
            block()
            message = ""
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (error is JamConnectionError && error.expired) clear()
            message = when (error) {
                is JamConnectionError, is IllegalArgumentException -> error.message.orEmpty()
                else -> "Falha ao conectar ao Jam. Confira a rede da TV."
            }
        }
    }

    private fun clear() {
        session = null
        room = null
        resultQuery = ""
        results = emptyList()
        searching = false
    }

    private fun applyRoom(json: JSONObject) {
        room = JamGuestRoom(json.getString("name"), json.getInt("guests"), tracks(json, "queue"))
    }

    private fun tracks(json: JSONObject, key: String): List<JamTrack> {
        val values = json.getJSONArray(key)
        return List(values.length()) {
            val row = values.getJSONObject(it)
            JamTrack(row.getInt("trackId"), row.getString("title"), row.optString("artist"), row.optString("album"),
                row.optString("id"), row.optString("by"))
        }
    }
}

@Composable
internal fun MobileJamDialog(state: MobileJamState, suggestedServer: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val room = state.room
    var code by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(suggestedServer) }
    var editServer by remember { mutableStateOf(suggestedServer.isBlank()) }
    var query by remember { mutableStateOf("") }
    var showQueue by remember { mutableStateOf(false) }
    LaunchedEffect(room != null, query) {
        if (room == null) return@LaunchedEffect
        delay(275)
        while (isActive && state.room != null) {
            state.sync(query)
            delay(1_800)
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 22.dp), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.widthIn(max = 510.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlaylistPlay, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text("Cobre Jam", style = MaterialTheme.typography.titleLarge)
                            if (room != null) Text(room.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onDismiss) { Icon(Icons.Default.Close, "Fechar Jam") }
                    }
                    if (room == null) {
                        Text("Leia o QR ou use o código mostrado na TV.", style = MaterialTheme.typography.bodyMedium)
                        Button(
                            enabled = !state.busy,
                            onClick = {
                                val config = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                                GmsBarcodeScanning.getClient(context, config).startScan()
                                    .addOnSuccessListener { result ->
                                        runCatching { parseJamQr(result.rawValue.orEmpty()) }
                                            .onSuccess { invite -> scope.launch {
                                                server = invite.server
                                                code = invite.code
                                                state.join(invite.server, invite.code)
                                            } }
                                            .onFailure { state.message = it.message ?: "Convite inválido." }
                                    }
                                    .addOnFailureListener { state.message = "Não foi possível ler o QR. Use o código da TV." }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.QrCodeScanner, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Ler QR do Jam")
                        }
                        OutlinedTextField(code, { code = it.uppercase(Locale.ROOT).take(12) }, label = { Text("Código da TV") },
                            singleLine = true, enabled = !state.busy, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            modifier = Modifier.fillMaxWidth())
                        if (editServer) OutlinedTextField(server, { server = it.take(255) }, label = { Text("Endereço do Server") },
                            singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton({ editServer = !editServer }) { Text(if (editServer) "Ocultar endereço" else "Alterar Server") }
                            TextButton({ scope.launch { state.join(server, code) } }, enabled = !state.busy && code.isNotBlank() && server.isNotBlank()) {
                                Text("Entrar com código")
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !showQueue, onClick = { showQueue = false }, label = { Text("Buscar") })
                            FilterChip(selected = showQueue, onClick = { showQueue = true }, label = { Text("Fila · ${room.queue.size}") })
                        }
                        if (showQueue) {
                            if (room.queue.isEmpty()) Text("A fila do Jam está vazia.", style = MaterialTheme.typography.bodyMedium)
                            else LazyColumn(Modifier.heightIn(max = 290.dp)) {
                                items(room.queue, key = { it.queueId }) { track ->
                                    JamTrackRow(track, track.guest, null)
                                }
                            }
                        } else {
                            OutlinedTextField(query, { query = it.take(80) }, label = { Text("Faixa, artista ou álbum") },
                                leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true,
                                modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search))
                            val queryReady = query.trim().length >= 2
                            if (queryReady && (state.searching || state.resultQuery != query.trim())) LinearProgressIndicator(Modifier.fillMaxWidth())
                            else if (queryReady && state.results.isEmpty()) Text("Nenhuma música encontrada.", style = MaterialTheme.typography.bodyMedium)
                            else if (queryReady) LazyColumn(Modifier.heightIn(max = 270.dp)) {
                                items(state.results, key = { it.trackId }) { track ->
                                    val queued = room.queue.any { it.trackId == track.trackId }
                                    val hint = if (queued) "Na fila" else track.album
                                    val add = if (queued || state.busy) null else { { scope.launch { state.add(track) }; Unit } }
                                    JamTrackRow(track, hint, add)
                                }
                            }
                        }
                        TextButton({ scope.launch { state.leave() } }, enabled = !state.busy, modifier = Modifier.align(Alignment.End)) { Text("Sair do Jam") }
                    }
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (state.message.isNotBlank()) Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun JamTrackRow(track: JamTrack, context: String, add: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 51.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
            Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(track.artist, context).filter(String::isNotBlank).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (add != null) {
            IconButton(add, modifier = Modifier.semantics { contentDescription = "Adicionar ${track.title} à fila" }) {
                Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
}
