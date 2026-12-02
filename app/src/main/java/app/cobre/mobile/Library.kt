package app.cobre.mobile

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class Track(
    val id: Long, val uri: Uri, val title: String, val artist: String,
    val albumArtist: String, val album: String, val trackNumber: Int,
    val discNumber: Int, val durationMs: Long, val year: Int,
    val sourceUri: Uri? = null,
    val desktopHostId: String? = null,
    val displayName: String = "",
    val folderKey: String? = null,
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

data class Album(val artist: String, val title: String, val year: Int, val tracks: List<Track>) {
    val key: String get() = "${artist.lowercase()}|${title.lowercase()}"
}
data class Artist(val name: String, val albums: List<Album>, val tracks: List<Track>)

class LocalLibrary(private val context: Context) {
    suspend fun load(folderUri: Uri? = null): List<Track> = withContext(Dispatchers.IO) {
        val items = mutableListOf<Track>()
        val indexedPaths = HashSet<String>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.VOLUME_NAME,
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
            fun value(raw: String?, fallback: String) = if (raw.isNullOrBlank() || raw == "<unknown>") fallback else raw.trim()
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                if (folderUri != null) indexedPaths.add(cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)).orEmpty().trimEnd('/') + "/" + cursor.getString(nameIndex))
                val rawTrack = cursor.getInt(trackIndex)
                val rawArtist = cursor.getString(artistIndex)
                val rawAlbumArtist = if (albumArtistIndex >= 0) cursor.getString(albumArtistIndex) else null
                items += Track(
                    id, ContentUris.withAppendedId(collection, id),
                    value(cursor.getString(titleIndex), cursor.getString(nameIndex)?.substringBeforeLast('.') ?: "Faixa sem título"),
                    value(rawArtist, "Artista desconhecido"),
                    value(rawAlbumArtist, value(rawArtist, "Artista desconhecido")),
                    value(cursor.getString(albumIndex), "Sem álbum"), rawTrack % 1000, rawTrack / 1000,
                    cursor.getLong(durationIndex).coerceAtLeast(0), cursor.getInt(yearIndex).coerceAtLeast(0),
                    displayName = cursor.getString(nameIndex).orEmpty(),
                    folderKey = cursor.getString(folderIndex)?.trimEnd('/')?.takeIf(String::isNotBlank)?.let {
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
            DocumentsContract.Document.COLUMN_MIME_TYPE)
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
                    val artist = folder.substringBeforeLast('/', "").substringAfterLast('/').ifBlank { "Artista desconhecido" }
                    tracks.add(Track(stableId, uri, name.substringBeforeLast('.'), artist, artist,
                        folder.substringAfterLast('/').ifBlank { "Sem álbum" }, 0, 0, 0, 0, displayName = name,
                        folderKey = "${id.substringBefore(':').let { if (it == "primary") MediaStore.VOLUME_EXTERNAL_PRIMARY else it.lowercase() }}:$folder"))
                }
            }
        }
    }

    fun albums(tracks: List<Track>): List<Album> = tracks.groupBy { it.albumArtist.trim().lowercase() to it.album.trim().lowercase() }
        .map { (_, group) ->
            val sorted = group.sortedWith(compareBy<Track>({ it.discNumber }, { it.trackNumber.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }, { it.title.lowercase() }))
            Album(sorted.first().albumArtist, sorted.first().album, sorted.map(Track::year).firstOrNull { it > 0 } ?: 0, sorted)
        }.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))

    fun artists(tracks: List<Track>): List<Artist> = artistsFromAlbums(albums(tracks))

    fun artistsFromAlbums(albums: List<Album>): List<Artist> = albums.groupBy { it.artist.lowercase() }
        .map { (_, albums) -> Artist(albums.first().artist, albums, albums.flatMap(Album::tracks)) }
        .sortedBy { it.name.lowercase() }
}
