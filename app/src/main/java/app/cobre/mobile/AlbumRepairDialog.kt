package app.cobre.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AlbumRepairDialog(album: Album, neighbors: List<Track>, repository: AlbumInfoRepository, hasCorrections: Boolean,
    onApply: suspend (Map<String, TrackCorrection>, Boolean) -> Unit, onReset: suspend () -> Unit, onClose: () -> Unit) {
    var artist by remember { mutableStateOf(album.artist.takeUnless { it == "Artista desconhecido" }.orEmpty()) }
    var title by remember { mutableStateOf(album.title.takeUnless { it == "Sem álbum" }.orEmpty()) }
    var candidates by remember { mutableStateOf(emptyList<AlbumEdition>()) }
    var edition by remember { mutableStateOf<AlbumEdition?>(null) }
    var reference by remember { mutableStateOf(emptyList<AlbumInfoTrack>()) }
    var assignments by remember { mutableStateOf(emptyMap<Int, Int>()) }
    var assigning by remember { mutableIntStateOf(-1) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var reorder by remember { mutableStateOf(true) }
    var confirmReset by remember { mutableStateOf(false) }
    var includeNeighbors by remember { mutableStateOf(false) }
    val files = if (includeNeighbors) (album.tracks + neighbors).distinctBy(Track::libraryIdentity) else album.tracks
    val scope = rememberCoroutineScope()
    var operation by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun run(action: suspend () -> Unit) {
        operation?.cancel()
        operation = scope.launch {
            busy = true; message = ""
            try { action() }
            catch (canceled: CancellationException) { throw canceled }
            catch (error: Exception) { message = error.message ?: "Não foi possível concluir a consulta." }
            finally { busy = false }
        }
    }
    fun search() = run {
        edition = null; reference = emptyList(); assignments = emptyMap()
        candidates = repository.findForRepair(album.copy(tracks = files), artist, title)
        if (candidates.isEmpty()) message = "Nenhuma edição encontrada. Tente corrigir parte do nome do álbum ou do artista."
    }
    LaunchedEffect(album) { search() }

    AlertDialog(onDismissRequest = { operation?.cancel(); onClose() },
        title = { Text("Corrigir metadados") },
        text = {
            LazyColumn(Modifier.heightIn(max = 470.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (edition == null) {
                    item {
                        OutlinedTextField(title, { title = it.take(150) }, label = { Text("Álbum ou link do MusicBrainz") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        OutlinedTextField(artist, { artist = it.take(150) }, label = { Text("Artista") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    if (neighbors.isNotEmpty()) item {
                        Row {
                            Checkbox(includeNeighbors, { includeNeighbors = it; candidates = emptyList() }, enabled = !busy)
                            Text("Incluir " + neighbors.size + " arquivos da mesma pasta", modifier = Modifier.weight(1f))
                        }
                    }
                    item { TextButton(enabled = !busy, onClick = ::search) { Text("Buscar edições") } }
                    itemsIndexed(candidates, key = { _, e -> e.id }) { _, item ->
                        TextButton(enabled = !busy, onClick = {
                            run {
                                val list = repository.repairTracklist(item)
                                check(list.isNotEmpty()) { "Esta edição não tem uma lista de faixas." }
                                val matched = withContext(Dispatchers.Default) {
                                    repairAssignments(files.map(Track::repairInput), list)
                                }
                                reference = list; assignments = matched; edition = item
                            }
                        }) {
                            Column {
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                                Text(listOf(item.creditedArtist, item.date, item.country, item.format,
                                    item.trackCount.takeIf { it > 0 }?.let { "$it faixas" }.orEmpty(),
                                    item.matchingFiles.takeIf { it > 0 }?.let { "$it correspondências" }.orEmpty()).filter(String::isNotBlank).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                } else {
                    item {
                        Text(edition?.title.orEmpty(), style = MaterialTheme.typography.titleMedium)
                        Text("${assignments.size} de ${files.size} arquivos associados. Confira os pares; selecione a faixa da edição quando precisar ajustar.",
                            style = MaterialTheme.typography.bodySmall)
                        TextButton(enabled = !busy, onClick = { edition = null; reference = emptyList(); assignments = emptyMap() }) { Text("Outra edição") }
                    }
                    itemsIndexed(files) { index, file ->
                        val match = assignments[index]?.let(reference::getOrNull)
                        Column {
                            Text(file.displayName.ifBlank { file.title }, style = MaterialTheme.typography.bodySmall)
                            TextButton(enabled = !busy, onClick = { assigning = index }) {
                                Text(match?.let { "Disco ${it.disc} · ${it.number}. ${it.title}" } ?: "Associar faixa…")
                            }
                            if (match != null && match.artists.isNotBlank() && match.artists != file.artist) {
                                Text(match.artists, style = MaterialTheme.typography.bodySmall)
                            }
                            DropdownMenu(expanded = assigning == index, onDismissRequest = { assigning = -1 }, modifier = Modifier.heightIn(max = 300.dp)) {
                                DropdownMenuItem(text = { Text("Deixar sem correção") }, onClick = { assignments = assignments - index; assigning = -1 })
                                for ((target, track) in reference.withIndex()) {
                                    val owner = assignments.entries.firstOrNull { it.value == target }?.key
                                    DropdownMenuItem(enabled = owner == null || owner == index,
                                        text = { Text("${track.disc} · ${track.number}. ${track.title}") },
                                        onClick = { assignments = assignments + (index to target); assigning = -1 })
                                }
                            }
                        }
                    }
                    item {
                        Row {
                            Checkbox(reorder, { reorder = it }, enabled = !busy)
                            Text("Ordenar as faixas corrigidas na fila atual", modifier = Modifier.weight(1f))
                        }
                        Text("As correções são salvas na biblioteca do Cobre no celular.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (busy) item { Text("Consultando metadados…", style = MaterialTheme.typography.bodySmall) }
                if (message.isNotBlank()) item { Text(message, style = MaterialTheme.typography.bodySmall) }
                if (hasCorrections && !busy) item { TextButton(onClick = { confirmReset = true }) { Text("Restaurar metadados originais") } }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && edition != null && assignments.isNotEmpty(), onClick = {
                val selected = edition ?: return@TextButton
                val changes = assignments.map { (index, remote) ->
                    val track = reference[remote]
                    files[index].libraryIdentity() to TrackCorrection(track.title, track.artists, selected.title,
                        selected.creditedArtist, track.disc, track.number, selected.date.take(4).toIntOrNull() ?: 0)
                }.toMap()
                run { onApply(changes, reorder); onClose() }
            }) { Text("Aplicar correções") }
        },
        dismissButton = { TextButton(onClick = { operation?.cancel(); onClose() }) { Text("Fechar") } },
    )
    if (confirmReset) AlertDialog(onDismissRequest = { confirmReset = false }, title = { Text("Restaurar tags originais?") },
        text = { Text("Remove as correções feitas no Cobre para este álbum.") },
        confirmButton = { TextButton(onClick = { confirmReset = false; run { onReset(); onClose() } }) { Text("Restaurar") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancelar") } })
}
