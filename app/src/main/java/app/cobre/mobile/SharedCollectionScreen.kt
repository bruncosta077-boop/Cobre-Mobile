package app.cobre.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun CollectionButton(label: String, enabled: Boolean = true, action: () -> Unit) {
    TextButton(onClick = action, enabled = enabled) { Text(label) }
}

@Composable
internal fun SharedCollectionScreen(
    collection: SharedCollection,
    catalog: List<CollectionTrack>,
    albums: List<CollectionAlbum>,
    copies: List<CollectionPlaylist>,
    onPlay: (List<Int>, Int, Long) -> Unit,
    onClose: () -> Unit,
    allowDownloads: Boolean = false,
    offlineIds: Set<String> = emptySet(),
    onOffline: (CollectionPlaylist) -> Unit = {},
) {
    var tab by remember { mutableStateOf("Biblioteca") }
    var editor by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<CollectionPlaylist?>(null) }
    var name by remember { mutableStateOf("") }
    var orderedIds by remember { mutableStateOf(emptyList<Int>()) }
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val tracksById = remember(catalog) { catalog.associateBy(CollectionTrack::id) }
    val entries = collection.entries
    val favoriteTracks = entries.filter { it.optString("kind") == "track" }.mapNotNull { tracksById[it.optString("id").toIntOrNull()] }
    val favoriteAlbums = entries.filter { it.optString("kind") == "album" }.map { it.getString("id") }.toHashSet()
    val favoriteTrackIds = favoriteTracks.mapTo(hashSetOf(), CollectionTrack::id)
    val titleColor = MaterialTheme.colorScheme.onSurface
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    val visibleTracks by produceState(emptyList<CollectionTrack>(), catalog, query) {
        value = withContext(Dispatchers.Default) {
            catalog.asSequence().filter { query.isBlank() || it.title.contains(query.trim(), true) || it.artist.contains(query.trim(), true) }
                .take(60).toList()
        }
    }
    val visibleAlbums by produceState(emptyList<CollectionAlbum>(), albums, query) {
        value = withContext(Dispatchers.Default) {
            albums.asSequence().filter { query.isNotBlank() && (it.title.contains(query.trim(), true) || it.artist.contains(query.trim(), true)) }
                .take(20).toList()
        }
    }
    fun edit(playlist: CollectionPlaylist?, draft: CollectionPlaylist? = playlist) {
        selected = playlist
        name = draft?.name.orEmpty()
        orderedIds = draft?.trackIds.orEmpty()
        query = ""
        error = ""
        adding = false
        editor = true
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (editor) "Editar playlist" else "Coleção Cobre ID", color = titleColor,
                style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            CollectionButton(if (editor) "Cancelar" else "Voltar") { if (editor) editor = false else onClose() }
        }
        if (collection.status.isNotBlank()) Text(collection.status, color = secondaryColor, style = MaterialTheme.typography.bodySmall)
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (editor) {
            OutlinedTextField(name, { name = it.take(120) }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("Nome da playlist") })
            Row(verticalAlignment = Alignment.CenterVertically) {
                CollectionButton(if (adding) "Ver ordem" else "Adicionar faixas") { adding = !adding; query = "" }
                CollectionButton("Salvar", name.isNotBlank()) {
                    if (collection.savePlaylist(selected, name, orderedIds)) editor = false
                    else error = "Confira o nome, o limite de 1.000 faixas e as alterações pendentes."
                }
                if (selected != null) CollectionButton("Excluir") {
                    val playlist = selected ?: return@CollectionButton
                    if (collection.deletePlaylist(playlist)) editor = false
                }
            }
            if (adding) OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("Buscar faixa ou artista") })
            LazyColumn(Modifier.weight(1f)) {
                if (adding) items(visibleTracks, key = { it.id }) { track ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${track.title} · ${track.artist}", modifier = Modifier.weight(1f),
                            color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CollectionButton("Adicionar", orderedIds.size < 1000) { orderedIds = orderedIds + track.id }
                    }
                } else itemsIndexed(orderedIds) { index, id ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}. ${tracksById[id]?.title ?: "Faixa indisponível"}", modifier = Modifier.weight(1f),
                            color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CollectionButton("Subir", index > 0) { orderedIds = orderedIds.toMutableList().apply { add(index - 1, removeAt(index)) } }
                        CollectionButton("Descer", index < orderedIds.lastIndex) { orderedIds = orderedIds.toMutableList().apply { add(index + 1, removeAt(index)) } }
                        CollectionButton("Remover") { orderedIds = orderedIds.toMutableList().apply { removeAt(index) } }
                    }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (section in listOf("Biblioteca", "Favoritos", "Playlists")) {
                    CollectionButton(section, tab != section) { tab = section; query = ""; error = "" }
                }
            }
            if (tab == "Favoritos") OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("Buscar álbum ou faixa para favoritar") })
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (tab) {
                    "Biblioteca" -> {
                        collection.playback?.let { saved ->
                            item {
                                val title = tracksById[saved.trackIds[saved.index]]?.title
                                CollectionButton("Continuar ouvindo", title != null) {
                                    onPlay(saved.trackIds, saved.index, saved.positionMs)
                                }
                                title?.let { Text(it, color = secondaryColor) }
                            }
                        }
                        item { Text("Ouvidos recentemente", color = titleColor, style = MaterialTheme.typography.titleMedium) }
                        val recent = collection.recent.distinct().mapNotNull(tracksById::get)
                        if (recent.isEmpty()) item { Text("As faixas compartilhadas que você ouvir aparecem aqui.", color = secondaryColor) }
                        items(recent, key = { it.id }) { track ->
                            CollectionButton("${track.title} · ${track.artist}") { onPlay(listOf(track.id), 0, 0L) }
                        }
                    }
                    "Favoritos" -> {
                        val displayedAlbums = if (query.isBlank()) albums.filter { it.id in favoriteAlbums } else visibleAlbums
                        val displayedTracks = if (query.isBlank()) favoriteTracks else visibleTracks
                        if (displayedAlbums.isEmpty() && displayedTracks.isEmpty()) item {
                            Text("Use a busca para encontrar um álbum ou faixa.", color = secondaryColor)
                        }
                        items(displayedAlbums, key = { "a:${it.id}" }) { album ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${album.title} · ${album.artist}", modifier = Modifier.weight(1f),
                                    color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                CollectionButton(if (album.id in favoriteAlbums) "★ Remover" else "☆ Favoritar",
                                    !collection.isPending("album", album.id)) {
                                    collection.setFavorite("album", album.id, album.id !in favoriteAlbums)
                                }
                                CollectionButton("Tocar", album.trackIds.isNotEmpty()) { onPlay(album.trackIds, 0, 0L) }
                            }
                        }
                        items(displayedTracks, key = { "t:${it.id}" }) { track ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${track.title} · ${track.artist}", modifier = Modifier.weight(1f),
                                    color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                CollectionButton(if (track.id in favoriteTrackIds) "★ Remover" else "☆ Favoritar",
                                    !collection.isPending("track", track.id.toString())) {
                                    collection.setFavorite("track", track.id.toString(), track.id !in favoriteTrackIds)
                                }
                                CollectionButton("Tocar") { onPlay(listOf(track.id), 0, 0L) }
                            }
                        }
                    }
                    "Playlists" -> {
                        item { CollectionButton("Nova playlist") { edit(null) } }
                        items(collection.playlists, key = { it.id }) { playlist ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(playlist.name, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${playlist.trackIds.size} faixas", color = secondaryColor, style = MaterialTheme.typography.bodySmall)
                                }
                                CollectionButton("Tocar", playlist.trackIds.isNotEmpty()) { onPlay(playlist.trackIds, 0, 0L) }
                                CollectionButton("Editar", !collection.isPending("playlist", playlist.id)) { edit(playlist) }
                                if (allowDownloads) CollectionButton(if (playlist.id in offlineIds) "Parar sincronização offline" else "Manter offline") {
                                    onOffline(playlist)
                                }
                            }
                        }
                        if (copies.isNotEmpty()) item { Text("Copiar playlists do computador", color = titleColor) }
                        items(copies, key = { "copy:${it.id}" }) { playlist ->
                            CollectionButton(playlist.name) { edit(null, playlist) }
                        }
                    }
                }
            }
        }
    }
}
