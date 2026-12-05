package app.cobre.mobile

import android.Manifest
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

@Composable
internal fun ShareLibraryCard(repository: CobreIdRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by MobileLibraryService.sharing.collectAsState()
    var folder by remember { mutableStateOf<Uri?>(null) }
    var desktops by remember { mutableStateOf<List<CobreDevice>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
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
                        runCatching { repository.loadDevices().filter { it.type == "desktop" } }.onSuccess { found ->
                            if (found.isEmpty()) error = "Entre no Cobre ID pelo computador primeiro."
                            else {
                                desktops = found
                                folder = result
                            }
                        }.onFailure { error = it.message.orEmpty().ifBlank { "Não foi possível consultar os computadores." } }
                        loading = false
                    }
                }
            }
        }
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Compartilhar biblioteca", style = MaterialTheme.typography.titleMedium)
            Text(
                if (state.active) state.message else "Toque suas músicas no Cobre Desktop pelo Wi-Fi.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!state.active && (error.isNotEmpty() || state.message.isNotEmpty())) {
                Text(error.ifEmpty { state.message }, color = MaterialTheme.colorScheme.error)
            }
            OutlinedButton(
                enabled = !loading,
                onClick = {
                    if (state.active) context.stopService(Intent(context, MobileLibraryService::class.java))
                    else { error = ""; picker.launch(null) }
                },
            ) {
                Text(if (state.active) "Parar compartilhamento" else if (loading) "Buscando computadores…" else "Escolher pasta")
            }
        }
    }
    val chosen = folder ?: return
    val folderName = DocumentsContract.getTreeDocumentId(chosen).substringAfter(':').substringAfterLast('/')
    AlertDialog(
        onDismissRequest = { folder = null },
        title = { Text("Compartilhar com qual computador?") },
        text = {
            Column {
                Text(folderName.ifBlank { "Pasta selecionada" })
                desktops.forEach { desktop ->
                    TextButton(onClick = {
                        folder = null
                        val intent = Intent(context, MobileLibraryService::class.java)
                            .putExtra("folder", chosen.toString()).putExtra("desktop", desktop.id).putExtra("name", desktop.name)
                        runCatching { ContextCompat.startForegroundService(context, intent) }
                            .onSuccess {
                                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            .onFailure { error = "Não foi possível iniciar o compartilhamento. Tente novamente nesta tela." }
                    }) { Text(desktop.name) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { folder = null }) { Text("Cancelar") } },
    )
}
