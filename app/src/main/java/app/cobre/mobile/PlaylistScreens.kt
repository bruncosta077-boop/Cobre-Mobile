package app.cobre.mobile

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ações que valem em qualquer lista de músicas, sem repassar parâmetros por todas as telas. */
internal class TrackActions(val playNext: (List<Track>) -> Unit = {}, val addToPlaylist: (List<Track>) -> Unit = {})
internal val LocalTrackActions = staticCompositionLocalOf { TrackActions() }

@Composable
internal fun TrackActionItems(tracks: List<Track>, onDone: () -> Unit) {
    val actions = LocalTrackActions.current
    DropdownMenuItem(text = { Text("Tocar em seguida") }, leadingIcon = { Icon(Icons.Default.PlaylistPlay, null) },
        enabled = tracks.isNotEmpty(), onClick = { onDone(); actions.playNext(tracks) })
    DropdownMenuItem(text = { Text("Adicionar à playlist") }, leadingIcon = { Icon(Icons.Default.PlaylistAdd, null) },
        enabled = tracks.isNotEmpty(), onClick = { onDone(); actions.addToPlaylist(tracks) })
}

@Composable
internal fun AddToPlaylistDialog(tracks: List<Track>, collections: LibraryCollections, scope: CoroutineScope, onClose: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (tracks.size == 1) "Adicionar à playlist" else "Adicionar ${tracks.size} faixas") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                collections.playlists.forEach { playlist ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                        onClose()
                        scope.launch {
                            val added = collections.addToPlaylist(playlist.name, tracks)
                            say(when (added) { 0 -> "Já está em ${playlist.name}."; 1 -> "1 faixa adicionada a ${playlist.name}."; else -> "$added faixas adicionadas a ${playlist.name}." })
                        }
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.QueueMusic, null, tint = MaterialTheme.colorScheme.primary)
                        Text(playlist.name, color = Tx, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
                    }
                }
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Nova playlist") }, singleLine = true, colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                scope.launch {
                    if (collections.savePlaylist(name, tracks)) { onClose(); say("Playlist criada.") } else say("Já existe uma playlist com esse nome.")
                }
            }) { Text("Criar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar", color = Mu) } },
    )
}

@Composable
internal fun RenamePlaylistDialog(name: String, collections: LibraryCollections, scope: CoroutineScope, onClose: () -> Unit) {
    var text by remember { mutableStateOf(name) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("Renomear playlist") },
        text = {
            OutlinedTextField(text, { text = it.take(60); error = false }, singleLine = true, isError = error, colors = fieldColors(),
                supportingText = if (error) ({ Text("Já existe uma playlist com esse nome.") }) else null)
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { scope.launch { if (collections.editPlaylist(name, text)) onClose() else error = true } }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar", color = Mu) } },
    )
}

/** Uma faixa dentro de uma playlist do celular: tocar daqui, mudar de lugar ou tirar. */
@Composable
internal fun PlaylistTrackRow(playlist: SavedPlaylist, index: Int, onPlay: () -> Unit, onChange: (List<Track>) -> Unit) {
    val track = playlist.tracks[index]
    var menu by remember(playlist.name, index) { mutableStateOf(false) }
    fun move(to: Int) = onChange(playlist.tracks.toMutableList().apply { add(to, removeAt(index)) })
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(onClick = onPlay).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${index + 1}", color = Mu, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(30.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(track.title, color = Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = Mu, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Ações de ${track.title}", tint = Mu) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                TrackActionItems(listOf(track)) { menu = false }
                DropdownMenuItem(text = { Text("Mover para cima") }, leadingIcon = { Icon(Icons.Default.KeyboardArrowUp, null) },
                    enabled = index > 0, onClick = { menu = false; move(index - 1) })
                DropdownMenuItem(text = { Text("Mover para baixo") }, leadingIcon = { Icon(Icons.Default.KeyboardArrowDown, null) },
                    enabled = index < playlist.tracks.lastIndex, onClick = { menu = false; move(index + 1) })
                DropdownMenuItem(text = { Text("Tirar da playlist") }, leadingIcon = { Icon(Icons.Default.RemoveCircleOutline, null) },
                    onClick = { menu = false; onChange(playlist.tracks.filterIndexed { at, _ -> at != index }) })
            }
        }
    }
}

// ---------- M3U8

internal fun Track.playlistCandidate(): PlaylistCandidate {
    val folder = folderKey.orEmpty()
    val path = if (uri.scheme == "content" && displayName.isNotBlank() && ':' in folder) {
        val volume = folder.substringBefore(':')
        val root = if (volume == "external_primary") "/storage/emulated/0" else "/storage/${volume.uppercase()}"
        "$root/${folder.substringAfter(':').trim('/')}/$displayName"
    } else listOf(albumArtist, album, (if (trackNumber > 0) "%02d ".format(trackNumber) else "") + title)
        .joinToString("/") { it.replace('/', '-').replace('\\', '-') }
    return PlaylistCandidate(path, title, artist, (durationMs / 1000).toInt(),
        when (uri.scheme) { "content" -> 0; "file" -> 1; else -> 2 },
        listOf(title, artist, album).joinToString("|", transform = ::catalogNameKey))
}

internal data class ImportedPlaylist(val name: String, val tracks: List<Track>, val missing: List<String>, val ambiguous: List<String>)

internal suspend fun readPlaylistFile(context: Context, uri: Uri, library: List<Track>, fallbackName: String): ImportedPlaylist = withContext(Dispatchers.IO) {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            require(out.size() <= PlaylistFile.MAX_BYTES) { "O arquivo é grande demais para uma playlist." }
        }
        out.toByteArray()
    } ?: error("Não foi possível abrir o arquivo.")
    val parsed = PlaylistFile.parse(PlaylistFile.decode(bytes))
    require(parsed.entries.isNotEmpty()) { "Não encontrei faixas neste arquivo." }
    val links = PlaylistFile.match(parsed.entries, library.map(Track::playlistCandidate))
    ImportedPlaylist(parsed.name.ifBlank { fallbackName }, links.mapNotNull { it.index?.let(library::get) },
        links.filter { it.result == PlaylistMatch.Missing }.map { it.entry.label }, links.filter { it.result == PlaylistMatch.Ambiguous }.map { it.entry.label })
}

/** Botões e janelas de importar e exportar. Devolve as duas ações. */
@Composable
internal fun rememberPlaylistFiles(collections: LibraryCollections, library: List<Track>, scope: CoroutineScope): Pair<() -> Unit, (SavedPlaylist) -> Unit> {
    val context = LocalContext.current
    val pool by rememberUpdatedState(library)
    var imported by remember { mutableStateOf<ImportedPlaylist?>(null) }
    var reading by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<SavedPlaylist?>(null) }
    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            val name = runCatching { context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull().orEmpty().substringBeforeLast('.')
            runCatching { readPlaylistFile(context, uri, pool, name) }.onSuccess { imported = it }
                .onFailure { say(it.message?.takeIf { text -> it is IllegalArgumentException && text.isNotBlank() } ?: "Não foi possível ler a playlist.") }
            reading = false
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        val playlist = exporting
        exporting = null
        if (uri != null && playlist != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    // A playlist guarda poucos dados; o nome do arquivo vem da biblioteca atual.
                    val known = pool.associateBy(Track::libraryIdentity)
                    val text = PlaylistFile.format(playlist.name, playlist.tracks.map { (known[it.libraryIdentity()] ?: it).playlistCandidate() })
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(text.toByteArray()) }
                }
            }.onSuccess { say("Playlist exportada.") }.onFailure { say("Não foi possível salvar o arquivo.") }
        }
    }
    if (reading) AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text("Lendo a playlist…") },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) })
    imported?.let { found -> ImportResultDialog(found, collections, scope, ::say) { imported = null } }
    return Pair({ open.launch(arrayOf("*/*")) }, { playlist ->
        exporting = playlist
        save.launch(playlist.name.replace(Regex("[\\\\/:*?\"<>|]"), "-") + ".m3u8")
    })
}

@Composable
private fun ImportResultDialog(found: ImportedPlaylist, collections: LibraryCollections, scope: CoroutineScope, say: (String) -> Unit, onClose: () -> Unit) {
    val total = found.tracks.size + found.missing.size + found.ambiguous.size
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(found.name.ifBlank { "Playlist importada" }) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(if (found.tracks.size == total) "Todas as $total faixas foram encontradas." else "${found.tracks.size} de $total faixas encontradas.", color = Tx)
                NameList("Não estão na sua biblioteca", found.missing)
                NameList("Têm mais de uma versão possível", found.ambiguous)
            }
        },
        confirmButton = {
            TextButton(enabled = found.tracks.isNotEmpty(), onClick = {
                scope.launch {
                    val name = PlaylistFile.freeName(found.name, collections.playlists.map(SavedPlaylist::name))
                    say(if (collections.savePlaylist(name, found.tracks)) "Playlist “$name” criada." else "Não foi possível salvar a playlist.")
                    onClose()
                }
            }) { Text("Salvar playlist") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar", color = Mu) } },
    )
}

@Composable
private fun NameList(title: String, names: List<String>) {
    if (names.isEmpty()) return
    Text(title, color = Tx, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
    names.take(50).forEach { Text(it, color = Mu, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    if (names.size > 50) Text("e mais ${names.size - 50}", color = Mu, style = MaterialTheme.typography.bodySmall)
}

// ---------- temporizador

@Composable
internal fun rememberSleepLabel(): String {
    val mode by SleepTimer.state.collectAsState()
    return produceState(sleepLabel(mode, android.os.SystemClock.elapsedRealtime()), mode) {
        while (true) { value = sleepLabel(mode, android.os.SystemClock.elapsedRealtime()); if (mode !is SleepMode.At) break; delay(5_000) }
    }.value
}

@Composable
internal fun SleepTimerDialog(onClose: () -> Unit) {
    val mode by SleepTimer.state.collectAsState()
    val context = LocalContext.current
    fun choose(text: String, action: () -> Unit) { action(); Toast.makeText(context, text, Toast.LENGTH_SHORT).show(); onClose() }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("Temporizador para dormir") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(if (mode == null) "A música para sozinha. O volume baixa aos poucos no final." else rememberSleepLabel(), color = Mu,
                    modifier = Modifier.padding(bottom = 6.dp))
                SleepTimer.OPTIONS.forEach { minutes ->
                    SleepOption("$minutes minutos") { choose("A música para em $minutes minutos.") { SleepTimer.start(minutes) } }
                }
                SleepOption("No fim desta faixa") { choose("A música para no fim desta faixa.") { SleepTimer.atEndOfTrack() } }
            }
        },
        confirmButton = { if (mode != null) TextButton(onClick = { choose("Temporizador desligado.") { SleepTimer.cancel() } }) { Text("Desligar") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Fechar", color = Mu) } },
    )
}

@Composable
private fun SleepOption(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Bedtime, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, color = Tx, modifier = Modifier.padding(start = 12.dp))
    }
}
