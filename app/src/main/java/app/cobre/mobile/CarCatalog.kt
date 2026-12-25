@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package app.cobre.mobile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.lang.ref.SoftReference
import java.security.MessageDigest

/** Endereços da biblioteca vista pelo carro e por outros navegadores de mídia do Android. */
internal object CarNode {
    const val ROOT = "cobre"
    const val HOME = "cobre/inicio"
    const val ALBUMS = "cobre/albuns"
    const val ARTISTS = "cobre/artistas"
    const val PLAYLISTS = "cobre/playlists"
    const val FAVORITES = "cobre/favoritas"
    const val HISTORY = "cobre/recentes"
    const val DOWNLOADS = "cobre/baixadas"
    const val SHUFFLE = "cobre/tocar-tudo"
    private const val TRACK = "faixa/"

    fun album(key: String) = "album/" + hash(key)
    fun artist(name: String) = "artista/" + hash(name.lowercase())
    fun playlist(name: String) = "lista/" + hash(name.lowercase())
    fun track(parent: String, index: Int) = "$TRACK$index/$parent"
    fun parseTrack(id: String): Pair<String, Int>? {
        if (!id.startsWith(TRACK)) return null
        val index = id.removePrefix(TRACK).substringBefore('/').toIntOrNull()?.takeIf { it >= 0 } ?: return null
        return id.removePrefix(TRACK).substringAfter('/', "").takeIf(String::isNotEmpty)?.let { it to index }
    }
    fun isOurs(id: String) = id == ROOT || listOf("cobre/", "album/", "artista/", "lista/", TRACK).any(id::startsWith)

    private fun hash(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        .take(12).joinToString("") { "%02x".format(it) }
}

/** Nota de uma busca falada ou digitada; zero quando não serve. */
internal fun searchScore(query: String, name: String, detail: String = ""): Int {
    val wanted = catalogNameKey(query)
    if (wanted.isEmpty()) return 0
    val main = catalogNameKey(name)
    return when {
        main == wanted -> 4
        main.startsWith(wanted) -> 3
        wanted in main -> 2
        // "Órgão Banda" ou "Banda Órgão": cada palavra precisa aparecer no nome ou no artista.
        query.trim().split(Regex("\\s+")).map(::catalogNameKey).filter(String::isNotEmpty).let { words ->
            words.isNotEmpty() && words.all { it in main || it in catalogNameKey(detail) }
        } -> 1
        else -> 0
    }
}

internal data class CarQueue(val tracks: List<Track>, val index: Int)

/**
 * Biblioteca para o Android Auto: músicas do celular e baixadas, que tocam sem internet, mais favoritas e playlists.
 * O catálogo fica em memória só enquanto alguém o usa; o Android pode descartá-lo.
 */
internal class CarCatalog(context: Context, private val collections: LibraryCollections) {
    private val app = context.applicationContext
    private val lock = Mutex()
    private var loadedAt = 0L
    private var cache = SoftReference<Shelf>(null)

    private class Shelf(val albums: List<Album>, val artists: List<Artist>, val downloads: List<Album>) {
        val albumById = albums.associateBy { CarNode.album(it.key) }
        val artistById = artists.associateBy { CarNode.artist(it.name) }
        val tracks by lazy { albums.flatMap(Album::tracks) }
    }

    private suspend fun shelf(): Shelf = lock.withLock {
        cache.get()?.takeIf { SystemClock.elapsedRealtime() - loadedAt < REFRESH_MS }?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            collections.load()
            val library = LocalLibrary(app)
            val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
            val folder = app.getSharedPreferences("cobre-mobile-local-access", Context.MODE_PRIVATE).getString("library_folder", null)?.let(Uri::parse)
            val local = if (ContextCompat.checkSelfPermission(app, permission) != PackageManager.PERMISSION_GRANTED) emptyList()
                else runCatching { library.load(folder) }.getOrDefault(emptyList())
            val store = OfflineTrackStore.get(app)
            runCatching { store.load() }
            val edits = runCatching { AlbumCorrections(app).load() }.getOrDefault(emptyMap())
            val snapshot = buildLibrarySnapshot(local, store.tracks, emptyList(), edits)
            val albums = library.albums(snapshot.tracksBySource[LibrarySource.All].orEmpty())
            Shelf(albums, library.artistsFromAlbums(albums), library.albums(snapshot.tracksBySource[LibrarySource.Downloaded].orEmpty()))
                .also { cache = SoftReference(it); loadedAt = SystemClock.elapsedRealtime() }
        }
    }

    fun root(): MediaItem = folder(CarNode.ROOT, "Cobre", null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    suspend fun children(id: String): List<MediaItem>? = when (id) {
        CarNode.ROOT -> listOf(
            folder(CarNode.HOME, "Início", null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            folder(CarNode.ALBUMS, "Álbuns", null, MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
            folder(CarNode.ARTISTS, "Artistas", null, MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
            folder(CarNode.PLAYLISTS, "Playlists", null, MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
        )
        CarNode.HOME -> shelf().let { shelf ->
            buildList {
                if (shelf.tracks.isNotEmpty()) add(playable(CarNode.SHUFFLE, "Tocar tudo no aleatório", "${shelf.tracks.size} faixas", null))
                if (collections.favorites.isNotEmpty()) add(folder(CarNode.FAVORITES, "Favoritas", "${collections.favorites.size} faixas", MediaMetadata.MEDIA_TYPE_PLAYLIST, collections.favorites.first()))
                if (collections.history.isNotEmpty()) add(folder(CarNode.HISTORY, "Tocadas recentemente", null, MediaMetadata.MEDIA_TYPE_PLAYLIST, collections.history.first()))
                if (shelf.downloads.isNotEmpty()) add(folder(CarNode.DOWNLOADS, "Baixadas", "Tocam sem internet", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, shelf.downloads.first().tracks.first()))
            }
        }
        CarNode.ALBUMS -> shelf().albums.map(::albumItem)
        CarNode.DOWNLOADS -> shelf().downloads.map(::albumItem)
        CarNode.ARTISTS -> shelf().artists.map { artist ->
            folder(CarNode.artist(artist.name), artist.name, if (artist.albums.size == 1) "1 álbum" else "${artist.albums.size} álbuns",
                MediaMetadata.MEDIA_TYPE_ARTIST, artist.tracks.firstOrNull())
        }
        CarNode.PLAYLISTS -> {
            collections.load()
            collections.playlists.filter { it.tracks.isNotEmpty() }.map {
                folder(CarNode.playlist(it.name), it.name, "${it.tracks.size} faixas", MediaMetadata.MEDIA_TYPE_PLAYLIST, it.tracks.first())
            }
        }
        else -> shelf().artistById[id]?.albums?.map(::albumItem)
            ?: tracksOf(id)?.mapIndexed { index, track -> trackItem(id, index, track) }
    }

    suspend fun item(id: String): MediaItem? {
        if (id == CarNode.ROOT) return root()
        CarNode.parseTrack(id)?.let { (parent, index) -> return tracksOf(parent)?.getOrNull(index)?.let { trackItem(parent, index, it) } }
        val parents = listOf(CarNode.ROOT, CarNode.HOME, CarNode.PLAYLISTS, CarNode.ARTISTS)
        shelf().albumById[id]?.let { return albumItem(it) }
        for (parent in parents) children(parent)?.firstOrNull { it.mediaId == id }?.let { return it }
        return null
    }

    private suspend fun tracksOf(id: String): List<Track>? = when {
        id == CarNode.FAVORITES -> { collections.load(); collections.favorites }
        id == CarNode.HISTORY -> { collections.load(); collections.history }
        id.startsWith("lista/") -> { collections.load(); collections.playlists.firstOrNull { CarNode.playlist(it.name) == id }?.tracks }
        id.startsWith("artista/") -> shelf().artistById[id]?.tracks
        else -> shelf().albumById[id]?.tracks
    }

    /** O que tocar quando alguém escolhe um item: a faixa abre com o disco ou a playlist inteira na fila. */
    suspend fun queue(id: String): CarQueue? {
        if (id == CarNode.SHUFFLE) return shuffled()
        CarNode.parseTrack(id)?.let { (parent, index) ->
            return tracksOf(parent)?.takeIf { index in it.indices }?.let { CarQueue(it, index) }
        }
        return tracksOf(id)?.takeIf { it.isNotEmpty() }?.let { CarQueue(it, 0) }
    }

    private suspend fun shuffled() = shelf().tracks.shuffled().take(MAX_QUEUE).takeIf { it.isNotEmpty() }?.let { CarQueue(it, 0) }

    suspend fun search(query: String): List<MediaItem> {
        val shelf = shelf()
        val albums = shelf.albums.mapNotNull { album -> searchScore(query, album.title, album.artist).takeIf { it > 0 }?.let { it to albumItem(album) } }
        val artists = shelf.artists.mapNotNull { artist ->
            searchScore(query, artist.name).takeIf { it > 0 }?.let {
                it + 1 to folder(CarNode.artist(artist.name), artist.name, "Artista", MediaMetadata.MEDIA_TYPE_ARTIST, artist.tracks.firstOrNull())
            }
        }
        val tracks = shelf.albums.flatMap { album ->
            album.tracks.mapIndexedNotNull { index, track ->
                searchScore(query, track.title, track.artist).takeIf { it > 0 }?.let { it to trackItem(CarNode.album(album.key), index, track) }
            }
        }
        return (artists + albums + tracks).sortedByDescending { it.first }.take(MAX_RESULTS).map { it.second }
    }

    /** "Toque Órgão no Cobre". Sem nome, toca tudo no aleatório. */
    suspend fun queueForSearch(query: String): CarQueue? {
        if (query.isBlank()) return shuffled()
        val best = search(query).firstOrNull()?.mediaId
        if (best != null) return queue(best)
        collections.load()
        return collections.playlists.maxByOrNull { searchScore(query, it.name) }
            ?.takeIf { searchScore(query, it.name) > 0 && it.tracks.isNotEmpty() }?.let { CarQueue(it.tracks, 0) }
    }

    private fun albumItem(album: Album) = folder(CarNode.album(album.key), album.title, album.artist, MediaMetadata.MEDIA_TYPE_ALBUM, album.tracks.firstOrNull())

    private fun trackItem(parent: String, index: Int, track: Track) =
        playable(CarNode.track(parent, index), track.title, track.artist, track)

    private fun folder(id: String, title: String, subtitle: String?, type: Int, cover: Track? = null) = MediaItem.Builder().setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setMediaType(type)
            .setIsBrowsable(true).setIsPlayable(false).setArtworkUri(cover?.let { CoverProvider.uri(app, it) }).build()).build()

    private fun playable(id: String, title: String, subtitle: String?, cover: Track?) = MediaItem.Builder().setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(subtitle).setSubtitle(subtitle).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setIsBrowsable(false).setIsPlayable(true).setArtworkUri(cover?.let { CoverProvider.uri(app, it) }).build()).build()

    private companion object {
        const val REFRESH_MS = 5 * 60_000L
        const val MAX_QUEUE = 500
        const val MAX_RESULTS = 60
    }
}
