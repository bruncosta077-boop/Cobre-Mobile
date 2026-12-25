package app.cobre.mobile

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

data class Track(
    val id: Long, val uri: Uri, val title: String, val artist: String,
    val albumArtist: String, val album: String, val trackNumber: Int,
    val discNumber: Int, val durationMs: Long, val year: Int,
    val sourceUri: Uri? = null,
    val desktopHostId: String? = null,
    val displayName: String = "",
    val folderKey: String? = null,
    val albumEditionId: String? = null,
    val coverRevision: String? = null,
)
private val versionedStream = Regex("/v1/tracks/(\\d+)/stream")
internal fun Uri.desktopStreamId(): Int? = if (scheme == "http" && userInfo == null && query == null && fragment == null &&
    DesktopEndpoint.isAllowedHost(host.orEmpty())) versionedStream.matchEntire(path.orEmpty())?.groupValues?.get(1)?.toIntOrNull() else null
internal fun Uri.trackAddress(): String = if (scheme in setOf("http", "https")) buildUpon().clearQuery().fragment(null).build().toString() else toString()
internal fun desktopTrackKey(host: String, trackId: Int): String = "desktop:$host:$trackId"
internal fun Track.libraryIdentity(): String {
    val stream = sourceUri ?: uri
    val trackId = stream.desktopStreamId()
    if (trackId != null && !desktopHostId.isNullOrBlank()) return desktopTrackKey(desktopHostId, trackId)
    return stream.trackAddress()
}
internal fun legacyTrackMatches(saved: Track, current: Track): Boolean =
    saved.title.equals(current.title, true) && saved.album.equals(current.album, true) &&
        saved.artist.equals(current.artist, true) && saved.trackNumber == current.trackNumber &&
        (saved.discNumber == 0 || current.discNumber == 0 || saved.discNumber == current.discNumber) &&
        (saved.durationMs <= 0 || current.durationMs <= 0 || kotlin.math.abs(saved.durationMs - current.durationMs) <= 3_000)

internal fun Track.withRemoteSource(remote: Track): Track = copy(
    uri = remote.uri,
    desktopHostId = remote.desktopHostId,
    albumEditionId = remote.albumEditionId ?: albumEditionId,
    coverRevision = remote.coverRevision,
    albumArtist = if (albumArtist.isBlank() || albumArtist == artist) remote.albumArtist else albumArtist,
    discNumber = discNumber.takeIf { it > 0 } ?: remote.discNumber,
)

private val discFolder = Regex("^(?:cd|disc|disk|disco|volume)[ _.-]*0*([0-9]{1,3})$", RegexOption.IGNORE_CASE)
private fun discNumberFromFolder(folder: String) =
    discFolder.matchEntire(folder.trimEnd('/').substringAfterLast('/').substringAfter(':'))?.groupValues?.get(1)?.toIntOrNull() ?: 0
internal val catalogEditionId = Regex("[a-f0-9]{64}")

internal fun Track.albumGroupKey(): String {
    val source = sourceUri ?: uri
    val titleKey = albumArtist.trim().lowercase() + "\u0000" + album.trim().lowercase()
    if (source.scheme == "http" || source.scheme == "https") {
        return listOf(titleKey, "desktop", desktopHostId ?: source.authority.orEmpty(), albumEditionId.orEmpty()).joinToString("\u0000")
    }
    val folder = folderKey.orEmpty().trimEnd('/')
    val editionFolder = if ('/' in folder && discNumberFromFolder(folder) > 0) folder.substringBeforeLast('/') else folder
    return titleKey + "\u0000local\u0000" + editionFolder.lowercase()
}

data class Album(
    val artist: String, val title: String, val year: Int, val tracks: List<Track>, val releaseDate: String = "",
) {
    val key: String = tracks.firstOrNull()?.albumGroupKey() ?: "${artist.lowercase()}|${title.lowercase()}"
}
data class Artist(val name: String, val albums: List<Album>, val tracks: List<Track>)

/** Ordena nomes como a TV: sem diferenciar acentos nem maiúsculas (pt-BR). Não é thread-safe, use uma instância por ordenação. */
internal fun libraryCollator(): Collator = Collator.getInstance(Locale.forLanguageTag("pt-BR")).apply {
    strength = Collator.PRIMARY
}

internal enum class AlbumOrder(val key: String, val label: String) {
    Artist("artist", "Artista · primeiro ao último"),
    Release("release", "Ano · mais antigos primeiro");

    fun arrange(albums: List<Album>): List<Album> {
        val alphabetical = libraryCollator()
        return when (this) {
            Artist -> albums.sortedWith(byArtistThenRelease(alphabetical))
            Release -> albums.sortedWith(byReleaseThenArtist(alphabetical))
        }
    }

    companion object {
        private fun byArtistThenRelease(alphabetical: Collator): Comparator<Album> =
            Comparator<Album> { a, b -> alphabetical.compare(a.artist, b.artist) }
                // "Banda" e "Bánda" empatam no collator; sem isto os álbuns dos dois se misturariam
                .thenBy { it.artist.lowercase() }
                .thenBy { it.year.takeIf { year -> year > 0 } ?: Int.MAX_VALUE }
                .thenBy { it.releaseDate }
                .thenComparator { a, b -> alphabetical.compare(a.title, b.title) }
                .thenBy { it.key }

        private fun byReleaseThenArtist(alphabetical: Collator): Comparator<Album> =
            compareBy<Album> { it.year.takeIf { year -> year > 0 } ?: Int.MAX_VALUE }
                .thenBy { it.releaseDate }
                .thenComparator { a, b -> alphabetical.compare(a.artist, b.artist) }
                .thenComparator { a, b -> alphabetical.compare(a.title, b.title) }
                .thenBy { it.key }

        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: Artist
    }
}


class LocalLibrary(private val context: Context) {
    suspend fun load(folderUri: Uri? = null): List<Track> = withContext(Dispatchers.IO) {
        val items = mutableListOf<Track>()
        val indexedPaths = HashSet<String>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.VOLUME_NAME, MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val treeId = folderUri?.let {
            require(it.authority == "com.android.externalstorage.documents") { "Selecione uma pasta do armazenamento do celular ou do cartão SD." }
            DocumentsContract.getTreeDocumentId(it).also { id -> require(':' in id) }
        }
        val volume = treeId?.substringBefore(':')?.lowercase()?.let { if (it == "primary") MediaStore.VOLUME_EXTERNAL_PRIMARY else it }
        val path = treeId?.substringAfter(':')?.trim('/').orEmpty()
        val selection = when {
            volume == null -> """(is_music != 0 OR
                (_display_name LIKE '%.m4a' AND is_ringtone = 0 AND is_notification = 0 AND is_alarm = 0))"""
            path.isEmpty() -> "volume_name = ?"
            else -> "volume_name = ? AND relative_path GLOB ?"
        }
        val selectionArgs = volume?.let {
            if (path.isEmpty()) arrayOf(it) else {
                val literal = path.replace("[", "[[]").replace("*", "[*]").replace("?", "[?]")
                arrayOf(it, "$literal/*")
            }
        }
        context.contentResolver.query(
            collection, projection, selection, selectionArgs,
            "${MediaStore.Audio.Media.ARTIST} COLLATE NOCASE ASC, ${MediaStore.Audio.Media.ALBUM} COLLATE NOCASE ASC, ${MediaStore.Audio.Media.TRACK} ASC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumArtistIndex = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
            val albumIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val trackIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val durationIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val yearIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val folderIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
            val volumeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.VOLUME_NAME)
            val modifiedIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            fun value(raw: String?, fallback: String) = if (raw.isNullOrBlank() || raw == "<unknown>") fallback else raw.trim()
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                if (folderUri != null) indexedPaths.add(cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)).orEmpty().trimEnd('/') + "/" + cursor.getString(nameIndex))
                val rawTrack = cursor.getInt(trackIndex)
                val folder = cursor.getString(folderIndex)?.trimEnd('/').orEmpty()
                val disc = (rawTrack / 1000).takeIf { it > 0 } ?: discNumberFromFolder(folder)
                val rawArtist = cursor.getString(artistIndex)
                val rawAlbumArtist = if (albumArtistIndex >= 0) cursor.getString(albumArtistIndex) else null
                items += Track(
                    id, ContentUris.withAppendedId(collection, id),
                    value(cursor.getString(titleIndex), cursor.getString(nameIndex)?.substringBeforeLast('.') ?: "Faixa sem título"),
                    value(rawArtist, "Artista desconhecido"),
                    value(rawAlbumArtist, value(rawArtist, "Artista desconhecido")),
                    value(cursor.getString(albumIndex), "Sem álbum"), rawTrack % 1000, disc,
                    cursor.getLong(durationIndex).coerceAtLeast(0), cursor.getInt(yearIndex).coerceAtLeast(0),
                    displayName = cursor.getString(nameIndex).orEmpty(),
                    coverRevision = cursor.getLong(modifiedIndex).takeIf { it > 0 }?.toString(),
                    folderKey = folder.takeIf(String::isNotBlank)?.let {
                        "${cursor.getString(volumeIndex)}:$it"
                    },
                )
            }
        } ?: error("O Android não retornou a biblioteca de áudio.")
        if (folderUri != null && treeId != null) addFolderTracks(folderUri, treeId, indexedPaths, items)
        items
    }

    // Some audio containers are visible to the folder picker but absent from MediaStore.Audio.
    private suspend fun addFolderTracks(tree: Uri, rootId: String, indexed: Set<String>, tracks: MutableList<Track>) {
        val fields = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        val pending = ArrayDeque<String>().apply { add(rootId) }
        val visited = HashSet<String>()
        val audio = setOf("m4a","m4b","alac","mp3","mp2","flac","wav","ogg","oga","opus","aac","aif","aiff","aifc",
            "ape","wv","wma","tta","mpc","mpp","dsd","dsf","dff","caf","ac3","eac3","dts","tak","oma","au","mka","amr")
        while (pending.isNotEmpty()) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val parent = pending.removeFirst()
            if (!visited.add(parent)) continue
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            context.contentResolver.query(children, fields, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    if (cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) { pending.add(id); continue }
                    val name = cursor.getString(1) ?: continue
                    val relative = id.substringAfter(':')
                    if (relative in indexed || "/$relative" in indexed || name.substringAfterLast('.').lowercase() !in audio) continue
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    val stableId = java.util.UUID.nameUUIDFromBytes(id.toByteArray()).mostSignificantBits.and(Long.MAX_VALUE).or(1L shl 62)
                    val folder = relative.substringBeforeLast('/', "").trimEnd('/')
                    val disc = discNumberFromFolder(folder)
                    val albumFolder = if (disc > 0 && '/' in folder) folder.substringBeforeLast('/') else folder
                    val artist = albumFolder.substringBeforeLast('/', "").substringAfterLast('/').ifBlank { "Artista desconhecido" }
                    tracks.add(Track(stableId, uri, name.substringBeforeLast('.'), artist, artist,
                        albumFolder.substringAfterLast('/').ifBlank { "Sem álbum" }, 0, disc, 0, 0, displayName = name,
                        folderKey = "${id.substringBefore(':').let { if (it == "primary") MediaStore.VOLUME_EXTERNAL_PRIMARY else it.lowercase() }}:$folder",
                        coverRevision = cursor.getLong(3).takeIf { it > 0 }?.toString()))
                }
            }
        }
    }

    fun albums(tracks: List<Track>): List<Album> = AlbumOrder.Artist.arrange(groupAlbums(tracks))

    internal fun groupAlbums(tracks: List<Track>): List<Album> = tracks.groupBy(Track::albumGroupKey)
        .map { (_, group) ->
            val sorted = group.sortedWith(compareBy<Track>({ it.discNumber.coerceAtLeast(1) }, { it.trackNumber.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }, { it.title.lowercase() }))
            Album(sorted.first().albumArtist, sorted.first().album, sorted.firstOrNull { it.year > 0 }?.year ?: 0, sorted)
        }

    fun artists(tracks: List<Track>): List<Artist> = artistsFromAlbums(albums(tracks))

    fun artistsFromAlbums(albums: List<Album>): List<Artist> {
        val alphabetical = libraryCollator()
        return albums.groupBy { it.artist.lowercase() }
            .map { (_, albums) -> Artist(albums.first().artist, albums, albums.flatMap(Album::tracks)) }
            .sortedWith(Comparator<Artist> { a, b -> alphabetical.compare(a.name, b.name) })
    }
}
