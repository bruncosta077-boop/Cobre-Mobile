package app.cobre.mobile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import org.json.JSONObject

private data class ShareSelection(val folder: Uri, val desktopId: String, val desktopName: String, val type: String)

private fun savedSelection(context: Context, repository: CobreIdRepository): ShareSelection? = runCatching {
    val prefs = context.getSharedPreferences("cobre-mobile-library-share", Context.MODE_PRIVATE)
    val saved = JSONObject(prefs.getString("selection", "").orEmpty())
    if (saved.getString("server") != repository.serverUrl || !saved.getString("email").equals(repository.savedEmail, true)) return null
    val folder = Uri.parse(saved.getString("folder"))
    if (context.contentResolver.persistedUriPermissions.none { it.uri == folder && it.isReadPermission }) return null
    ShareSelection(folder, saved.getString("desktopId"), saved.getString("desktopName"), saved.optString("type", "desktop"))
}.getOrNull()

@Composable
internal fun ShareLibraryCard(repository: CobreIdRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by MobileLibraryService.sharing.collectAsState()
    var selection by remember(repository.serverUrl, repository.savedEmail) { mutableStateOf(savedSelection(context, repository)) }
    var folder by remember { mutableStateOf<Uri?>(null) }
    var receivers by remember { mutableStateOf<List<CobreDevice>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun startSharing(target: ShareSelection) {
        error = ""
        val intent = Intent(context, MobileLibraryService::class.java)
            .putExtra("folder", target.folder.toString()).putExtra("desktop", target.desktopId).putExtra("name", target.desktopName)
            .putExtra("type", target.type)
        runCatching { ContextCompat.startForegroundService(context, intent) }
            .onSuccess {
                val saved = JSONObject().put("server", repository.serverUrl).put("email", repository.savedEmail)
                    .put("folder", target.folder.toString()).put("desktopId", target.desktopId).put("desktopName", target.desktopName)
                    .put("type", target.type)
                context.getSharedPreferences("cobre-mobile-library-share", Context.MODE_PRIVATE)
                    .edit().putString("selection", saved.toString()).apply()
                selection = target
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                ) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            .onFailure { error = "Não foi possível iniciar o compartilhamento. Tente novamente nesta tela." }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { result ->
        if (result != null) {
            if (result.authority != "com.android.externalstorage.documents") {
                error = "Escolha uma pasta do celular ou do cartão SD."
            } else {
                val selection = runCatching {
                    context.contentResolver.takePersistableUriPermission(result, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (selection.isFailure) error = "Não foi possível ler a pasta escolhida."
                else {
                    loading = true
                    scope.launch {
                        runCatching { repository.loadDevices().filter { it.type == "desktop" || it.type == "tv" } }.onSuccess { found ->
                            if (found.isEmpty()) error = "Vincule um computador ou uma TV à sua conta Cobre ID."
                            else {
                                receivers = found
                                folder = result
                            }
                        }.onFailure { error = it.message.orEmpty().ifBlank { "Não foi possível consultar os aparelhos." } }
                        loading = false
                    }
                }
            }
        }
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val saved = selection
            Text("Compartilhar biblioteca", style = MaterialTheme.typography.titleMedium)
            Text(
                if (state.active) state.message else if (saved != null) "${folderName(saved.folder)} · ${saved.desktopName}"
                else "Toque suas músicas no computador ou na TV pelo Wi-Fi.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!state.active && (error.isNotEmpty() || state.message.isNotEmpty())) {
                Text(error.ifEmpty { state.message }, color = MaterialTheme.colorScheme.error)
            }
            OutlinedButton(
                enabled = !loading,
                onClick = {
                    if (state.active) context.stopService(Intent(context, MobileLibraryService::class.java))
                    else if (saved != null) startSharing(saved)
                    else { error = ""; picker.launch(null) }
                },
            ) {
                Text(when {
                    state.active -> "Parar compartilhamento"
                    loading -> "Buscando aparelhos…"
                    saved != null -> "Compartilhar novamente"
                    else -> "Escolher pasta"
                })
            }
            if (!state.active && saved != null) {
                TextButton(enabled = !loading, onClick = { error = ""; picker.launch(saved.folder) }) {
                    Text("Alterar pasta ou aparelho")
                }
            }
        }
    }
    val chosen = folder ?: return
    AlertDialog(
        onDismissRequest = { folder = null },
        title = { Text("Compartilhar com qual aparelho?") },
        text = {
            Column {
                Text(folderName(chosen))
                receivers.forEach { device ->
                    TextButton(onClick = {
                        folder = null
                        startSharing(ShareSelection(chosen, device.id, device.name, device.type))
                    }) { Text("${device.name} · ${if (device.type == "tv") "TV" else "Computador"}") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { folder = null }) { Text("Cancelar") } },
    )
}

private fun folderName(folder: Uri) = DocumentsContract.getTreeDocumentId(folder).substringAfter(':')
    .substringAfterLast('/').ifBlank { "Pasta selecionada" }
