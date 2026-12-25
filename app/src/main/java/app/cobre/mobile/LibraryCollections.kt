package app.cobre.mobile

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SavedPlaylist(val name: String, val tracks: List<Track>)

/** Coleções locais guardadas em SQLite, sem depender da conta ou do servidor. */
class LibraryCollections private constructor(context: Context) {
    private val database = CollectionsDatabase(context.applicationContext)
    private val initialization = Mutex()
    private val mutations = Mutex()
    private var initialized = false
    private var favoritesState by mutableStateOf(emptyList<Track>())
    private val favoritesVersionFlow = MutableStateFlow(0)
    /** Muda a cada alteração dos favoritos; o serviço de mídia observa para atualizar o botão da notificação. */
    val favoritesVersion: StateFlow<Int> = favoritesVersionFlow.asStateFlow()
    var favorites: List<Track>
        get() = favoritesState
        private set(value) { favoritesState = value; favoritesVersionFlow.update { it + 1 } }
    var history by mutableStateOf(emptyList<Track>())
        private set
    var playlists by mutableStateOf(emptyList<SavedPlaylist>())
        private set
    private var albumRatings by mutableStateOf(emptyMap<String, Int>())
    fun rating(album: Album): Int = albumRatings[albumIdentity(album)] ?: 0

    suspend fun load() = ensureLoaded()

    private suspend fun ensureLoaded() {
        if (initialized) return
        initialization.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                favorites = readTracks("favorites", "saved_at DESC")
                history = readTracks("history", "played_at DESC", 200)
                playlists = readPlaylists()
                albumRatings = readAlbumRatings()
                initialized = true
            }
        }
    }

    suspend fun rebindRemoteTracks(available: List<Track>) = withContext(Dispatchers.Default) {
        val current = available.filter { it.uri.scheme == "http" }
        if (current.isEmpty()) return@withContext
        val currentByIdentity = current.associateBy(Track::libraryIdentity)
        val currentByAddress = current.associateBy { it.uri.trackAddress() }
        rebindTracks { stored ->
            if (stored.uri.scheme != "http") return@rebindTracks null
            val remote = if (stored.desktopHostId != null) currentByIdentity[stored.libraryIdentity()]
                else currentByAddress[stored.uri.trackAddress()]?.takeIf { legacyTrackMatches(stored, it) }
            remote?.let(stored::withRemoteSource)
        }
    }

    suspend fun rebindPortableTracks(available: List<Track>) = withContext(Dispatchers.Default) {
        if (available.isEmpty()) return@withContext
        rebindTracks(portableMatcher(available))
    }

    private fun portableMatcher(available: List<Track>): (Track) -> Track? {
        val index = available.filter { it.uri.scheme == "content" }.groupBy(Track::portableLocalKey)
        return match@{ stored ->
            if (stored.uri.authority != PORTABLE_TRACK_AUTHORITY) return@match null
            index[stored.portableLocalKey()].orEmpty().filter {
                stored.durationMs <= 0 || it.durationMs <= 0 || kotlin.math.abs(stored.durationMs - it.durationMs) <= 3_000
            }.singleOrNull()
        }
    }

    private suspend fun rebindTracks(resolve: (Track) -> Track?) {
        ensureLoaded()
        mutations.withLock { withContext(Dispatchers.IO) {
            val db=database.writableDatabase
            db.beginTransaction()
            try{
                listOf("favorites" to "saved_at","history" to "played_at").forEach{(table,timeColumn)->
                    val rows=db.query(table,TRACK_COLUMNS+timeColumn,null,null,null,null,"$timeColumn DESC").use{cursor->buildList(cursor.count){while(cursor.moveToNext())add(cursor.toTrack() to cursor.getLong(cursor.getColumnIndexOrThrow(timeColumn)))}}
                    rows.forEach rowLoop@{(stored,timestamp)->
                        val replacement = resolve(stored) ?: return@rowLoop
                        if(stored==replacement)return@rowLoop
                        val replacementUri=safeStoredTrackUri(replacement.uri)
                        val existingTime=db.query(table,arrayOf(timeColumn),"uri = ?",arrayOf(replacementUri),null,null,null).use{if(it.moveToFirst())it.getLong(0)else 0L}
                        db.delete(table,"uri = ?",arrayOf(stored.uri.toString()))
                        db.insertWithOnConflict(table,null,trackValues(replacement).apply{put(timeColumn,maxOf(timestamp,existingTime))},SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
                val playlistRows=db.query("playlist_tracks",arrayOf("playlist_id","position")+TRACK_COLUMNS,null,null,null,null,null).use{cursor->buildList(cursor.count){while(cursor.moveToNext())add(Triple(cursor.getLong(0),cursor.getInt(1),cursor.toTrack()))}}
                playlistRows.forEach playlistLoop@{(playlistId,position,stored)->
                    val replacement = resolve(stored) ?: return@playlistLoop
                    if(stored==replacement)return@playlistLoop
                    db.update("playlist_tracks",trackValues(replacement),"playlist_id = ? AND position = ?",arrayOf(playlistId.toString(),position.toString()))
                }
                db.setTransactionSuccessful()
            }finally{db.endTransaction()}
            refreshCollection()
        }}
    }

    internal suspend fun exportPortable(): PortableCollections {
        ensureLoaded()
        return mutations.withLock { PortableCollections(favorites, history, playlists) }
    }

    internal suspend fun restorePortable(data: PortableCollections, localTracks: List<Track>) {
        ensureLoaded()
        mutations.withLock { withContext(Dispatchers.IO) {
            val match = portableMatcher(localTracks)
            fun resolved(track: Track) = match(track) ?: track
            val db = database.writableDatabase
            db.beginTransaction()
            try {
                fun mergeTracks(table: String, timestamp: String, rows: List<Track>, existing: List<Track>) {
                    val known = existing.mapTo(hashSetOf(), Track::libraryIdentity)
                    rows.forEachIndexed { index, track ->
                        val item = resolved(track)
                        if (known.add(item.libraryIdentity())) {
                            db.insertWithOnConflict(table, null, trackValues(item).apply {
                                put(timestamp, -index.toLong())
                            }, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
                mergeTracks("favorites", "saved_at", data.favorites, favorites)
                mergeTracks("history", "played_at", data.history, history)
                db.execSQL("DELETE FROM history WHERE uri NOT IN (SELECT uri FROM history ORDER BY played_at DESC LIMIT 200)")

                val existing = readPlaylists().associateByTo(mutableMapOf()) { it.name.lowercase(java.util.Locale.ROOT) }
                for (playlist in data.playlists) {
                    val tracks = playlist.tracks.map(::resolved)
                    val members = tracks.map(Track::libraryIdentity)
                    var suffix = 1
                    var name = playlist.name
                    while (true) {
                        val key = name.lowercase(java.util.Locale.ROOT)
                        val matchByName = existing[key]
                        if (matchByName == null) {
                            val id = db.insertOrThrow("playlists", null, ContentValues().apply {
                                put("name", name)
                                put("created_at", System.currentTimeMillis())
                            })
                            tracks.forEachIndexed { index, track ->
                                db.insertOrThrow("playlist_tracks", null, trackValues(track).apply {
                                    put("playlist_id", id)
                                    put("position", index)
                                })
                            }
                            existing[key] = SavedPlaylist(name, tracks)
                            break
                        }
                        if (matchByName.tracks.map(Track::libraryIdentity) == members) break
                        val ending = if (suffix == 1) " (backup)" else " (backup $suffix)"
                        name = playlist.name.take(60 - ending.length) + ending
                        suffix++
                    }
                }
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
            refreshCollection()
        }}
    }

    private fun refreshCollection() {
        favorites = readTracks("favorites", "saved_at DESC")
        history = readTracks("history", "played_at DESC", 200)
        playlists = readPlaylists()
    }

    suspend fun setRating(album: Album, rating: Int) {
        ensureLoaded()
        mutations.withLock { withContext(Dispatchers.IO) {
        val key = albumIdentity(album)
        val db = database.writableDatabase
        if (rating <= 0) db.delete("album_ratings", "album_key = ?", arrayOf(key))
        else db.insertWithOnConflict("album_ratings", null, ContentValues().apply {
            put("album_key", key); put("rating", rating.coerceIn(1, 5)); put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
        albumRatings = readAlbumRatings()
        }}
    }

    suspend fun updateTags(replacements: Map<String, Track>) {
        if (replacements.isEmpty()) return
        ensureLoaded()
        mutations.withLock {
            withContext(Dispatchers.IO) {
                val db = database.writableDatabase
                db.beginTransaction()
                try {
                    for (table in listOf("favorites", "history", "playlist_tracks")) {
                        val changed = db.query(table, TRACK_COLUMNS, null, null, null, null, null).use { rows ->
                            buildMap<String, Track> {
                                while (rows.moveToNext()) {
                                    val stored = rows.toTrack()
                                    replacements[stored.libraryIdentity()]?.let { put(stored.uri.toString(), it) }
                                }
                            }
                        }
                        changed.forEach { (uri, tags) ->
                            val values = ContentValues().apply {
                                put("title",tags.title); put("artist",tags.artist); put("album",tags.album)
                                put("album_artist",tags.albumArtist); put("track_number",tags.trackNumber)
                                put("disc_number",tags.discNumber); put("year",tags.year)
                            }
                            db.update(table, values, "uri=?", arrayOf(uri))
                        }
                    }
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
                favorites = readTracks("favorites", "saved_at DESC")
                history = readTracks("history", "played_at DESC", 200)
                playlists = readPlaylists()
            }
        }
    }

    private fun readAlbumRatings(): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        database.readableDatabase.query("album_ratings", arrayOf("album_key", "rating"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) result[c.getString(0)] = c.getInt(1)
        }
        return result
    }

    private fun albumIdentity(album: Album): String {
        return "${catalogNameKey(album.artist)}|${catalogNameKey(album.title)}"
    }

    fun isFavorite(track: Track) = isFavoriteUri(track.uri)

    fun isFavoriteUri(uri: Uri): Boolean {
        val stored = safeStoredTrackUri(uri)
        return favorites.any { safeStoredTrackUri(it.uri) == stored }
    }

    companion object {
        private val TRACK_COLUMNS = arrayOf("uri", "media_id", "title", "artist", "album_artist", "album", "track_number", "disc_number", "duration_ms", "year", "desktop_host_id", "source_uri", "album_edition_id", "folder_key")
        @Volatile private var instance: LibraryCollections? = null

        /** Instância única do processo, compartilhada entre a interface e o PlaybackService. */
        fun get(context: Context): LibraryCollections =
            instance ?: synchronized(this) { instance ?: LibraryCollections(context.applicationContext).also { instance = it } }
    }

    suspend fun toggleFavorite(track: Track) {
        ensureLoaded()
        mutations.withLock { withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        val storedUri = safeStoredTrackUri(track.uri)
        if (isFavorite(track)) db.delete("favorites", "uri = ?", arrayOf(storedUri))
        else db.insertWithOnConflict("favorites", null, trackValues(track).apply { put("saved_at", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
        favorites = readTracks("favorites", "saved_at DESC")
        }}
    }

    suspend fun savePlaylist(name: String, tracks: List<Track>): Boolean {
        ensureLoaded()
        return mutations.withLock { withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(60)
        if (cleanName.isBlank() || tracks.isEmpty() || playlists.any { it.name.equals(cleanName, ignoreCase = true) }) return@withContext false
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val id = db.insertOrThrow("playlists", null, ContentValues().apply {
                put("name", cleanName); put("created_at", System.currentTimeMillis())
            })
            tracks.forEachIndexed { index, track ->
                db.insertOrThrow("playlist_tracks", null, trackValues(track).apply { put("playlist_id", id); put("position", index) })
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
            return@withContext false
        } finally {
            db.endTransaction()
        }}
        playlists = readPlaylists()
        true
        }
    }

    suspend fun addTrackToPlaylist(name: String, track: Track): Boolean {
        ensureLoaded()
        return mutations.withLock { withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        val playlistId = db.query("playlists", arrayOf("_id"), "name = ? COLLATE NOCASE", arrayOf(name), null, null, null)
            .use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else return@withContext false }
        val alreadyAdded = db.query("playlist_tracks", arrayOf("position"), "playlist_id = ? AND uri = ?", arrayOf(playlistId.toString(), safeStoredTrackUri(track.uri)), null, null, null)
            .use { it.moveToFirst() }
        if (alreadyAdded) return@withContext false
        val nextPosition = db.query("playlist_tracks", arrayOf("COALESCE(MAX(position), -1) + 1"), "playlist_id = ?", arrayOf(playlistId.toString()), null, null, null)
            .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
        val inserted = db.insert("playlist_tracks", null, trackValues(track).apply {
            put("playlist_id", playlistId); put("position", nextPosition)
        }) != -1L
        if (inserted) playlists = readPlaylists()
        inserted
        }}
    }

    /** Acrescenta no fim as faixas que ainda não estão na playlist. Devolve quantas entraram. */
    suspend fun addToPlaylist(name: String, tracks: List<Track>): Int {
        ensureLoaded()
        val current = playlists.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return 0
        val known = current.tracks.mapTo(HashSet()) { safeStoredTrackUri(it.uri) }
        val added = tracks.filter { known.add(safeStoredTrackUri(it.uri)) }
        return if (added.isNotEmpty() && editPlaylist(current.name, tracks = current.tracks + added)) added.size else 0
    }

    /** Troca o nome, as faixas ou a ordem de uma playlist, tudo ou nada. */
    suspend fun editPlaylist(name: String, newName: String = name, tracks: List<Track>? = null): Boolean {
        ensureLoaded()
        return mutations.withLock { withContext(Dispatchers.IO) {
            val cleanName = newName.trim().take(60)
            if (cleanName.isBlank() || playlists.any { it.name.equals(cleanName, true) && !it.name.equals(name, true) }) return@withContext false
            val db = database.writableDatabase
            db.beginTransaction()
            try {
                val id = db.query("playlists", arrayOf("_id"), "name = ? COLLATE NOCASE", arrayOf(name), null, null, null)
                    .use { if (it.moveToFirst()) it.getLong(0) else return@withContext false }
                if (cleanName != name) db.update("playlists", ContentValues().apply { put("name", cleanName) }, "_id = ?", arrayOf(id.toString()))
                if (tracks != null) {
                    db.delete("playlist_tracks", "playlist_id = ?", arrayOf(id.toString()))
                    tracks.forEachIndexed { index, track ->
                        db.insertOrThrow("playlist_tracks", null, trackValues(track).apply { put("playlist_id", id); put("position", index) })
                    }
                }
                db.setTransactionSuccessful()
            } catch (_: android.database.SQLException) {
                return@withContext false
            } finally { db.endTransaction() }
            playlists = readPlaylists()
            true
        }}
    }

    suspend fun deletePlaylist(name: String) {
        ensureLoaded()
        mutations.withLock { withContext(Dispatchers.IO) {
            database.writableDatabase.delete("playlists", "name = ?", arrayOf(name))
            playlists = readPlaylists()
        }}
    }

    suspend fun recordPlayed(track: Track) {
        ensureLoaded()
        mutations.withLock { withContext(Dispatchers.IO) {
            val db = database.writableDatabase
            db.insertWithOnConflict("history", null, trackValues(track).apply { put("played_at", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
            db.execSQL("DELETE FROM history WHERE uri NOT IN (SELECT uri FROM history ORDER BY played_at DESC LIMIT 200)")
            history = readTracks("history", "played_at DESC", 200)
        }}
    }

    private fun readTracks(table: String, order: String, limit: Int? = null): List<Track> {
        val cursor = database.readableDatabase.query(table, TRACK_COLUMNS, null, null, null, null, order, limit?.toString())
        return cursor.use { c -> buildList(c.count) { while (c.moveToNext()) add(c.toTrack()) } }
    }

    private fun readPlaylists(): List<SavedPlaylist> {
        val db = database.readableDatabase
        val columns = TRACK_COLUMNS.joinToString(", ") { "pt.$it" }
        val names = linkedMapOf<Long, String>()
        val tracksByPlaylist = linkedMapOf<Long, MutableList<Track>>()
        db.rawQuery(
            "SELECT p._id AS playlist_id, p.name AS playlist_name, $columns, pt.position " +
                "FROM playlists p LEFT JOIN playlist_tracks pt ON pt.playlist_id = p._id " +
                "ORDER BY p.created_at ASC, pt.position ASC",
            null,
        ).use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow("playlist_id")
            val nameIndex = cursor.getColumnIndexOrThrow("playlist_name")
            val uriIndex = cursor.getColumnIndexOrThrow("uri")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                names[id] = cursor.getString(nameIndex)
                val playlistTracks = tracksByPlaylist.getOrPut(id) { mutableListOf() }
                if (!cursor.isNull(uriIndex)) playlistTracks += cursor.toTrack()
            }
        }
        return names.map { (id, name) -> SavedPlaylist(name, tracksByPlaylist[id].orEmpty()) }
    }

    private fun trackValues(track: Track) = ContentValues().apply {
        put("uri", safeStoredTrackUri(track.uri)); put("media_id", track.id); put("title", track.title)
        put("artist", track.artist); put("album_artist", track.albumArtist); put("album", track.album)
        put("track_number", track.trackNumber); put("disc_number", track.discNumber)
        put("duration_ms", track.durationMs); put("year", track.year)
        put("desktop_host_id", track.desktopHostId); put("source_uri", track.sourceUri?.trackAddress())
        put("album_edition_id", track.albumEditionId); put("folder_key", track.folderKey)
    }

    private fun android.database.Cursor.toTrack() = Track(
        id = getLong(getColumnIndexOrThrow("media_id")), uri = Uri.parse(getString(getColumnIndexOrThrow("uri"))),
        title = getString(getColumnIndexOrThrow("title")), artist = getString(getColumnIndexOrThrow("artist")),
        albumArtist = getString(getColumnIndexOrThrow("album_artist")), album = getString(getColumnIndexOrThrow("album")),
        trackNumber = getInt(getColumnIndexOrThrow("track_number")), discNumber = getInt(getColumnIndexOrThrow("disc_number")),
        durationMs = getLong(getColumnIndexOrThrow("duration_ms")), year = getInt(getColumnIndexOrThrow("year")),
        sourceUri = getString(getColumnIndexOrThrow("source_uri"))?.let(Uri::parse),
        desktopHostId = getString(getColumnIndexOrThrow("desktop_host_id")),
        albumEditionId = getString(getColumnIndexOrThrow("album_edition_id")),
        folderKey = getString(getColumnIndexOrThrow("folder_key")),
    )

    private class CollectionsDatabase(context: Context) : SQLiteOpenHelper(context, "cobre-mobile-library.db", null, 6) {
        override fun onCreate(db: SQLiteDatabase) {
            val trackFields = "uri TEXT NOT NULL, media_id INTEGER NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album_artist TEXT NOT NULL, album TEXT NOT NULL, track_number INTEGER NOT NULL, disc_number INTEGER NOT NULL, duration_ms INTEGER NOT NULL, year INTEGER NOT NULL, desktop_host_id TEXT, source_uri TEXT, album_edition_id TEXT, folder_key TEXT"
            db.execSQL("CREATE TABLE favorites ($trackFields, saved_at INTEGER NOT NULL, PRIMARY KEY(uri))")
            db.execSQL("CREATE TABLE history ($trackFields, played_at INTEGER NOT NULL, PRIMARY KEY(uri))")
            db.execSQL("CREATE TABLE playlists (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL COLLATE NOCASE UNIQUE, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE playlist_tracks (playlist_id INTEGER NOT NULL REFERENCES playlists(_id) ON DELETE CASCADE, position INTEGER NOT NULL, $trackFields, PRIMARY KEY(playlist_id, position))")
            db.execSQL("CREATE INDEX ix_playlist_order ON playlist_tracks(playlist_id, position)")
            db.execSQL("CREATE TABLE album_ratings (album_key TEXT PRIMARY KEY NOT NULL, rating INTEGER NOT NULL CHECK(rating BETWEEN 1 AND 5), updated_at INTEGER NOT NULL)")
            createCollectionIndexes(db)
        }

        override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) db.execSQL("CREATE TABLE album_ratings (album_key TEXT PRIMARY KEY NOT NULL, rating INTEGER NOT NULL CHECK(rating BETWEEN 1 AND 5), updated_at INTEGER NOT NULL)")
            if (oldVersion < 3) scrubLegacyDesktopUris(db)
            if (oldVersion < 4) createCollectionIndexes(db)
            if (oldVersion < 5) for (table in listOf("favorites", "history", "playlist_tracks")) {
                db.execSQL("ALTER TABLE $table ADD COLUMN desktop_host_id TEXT")
                db.execSQL("ALTER TABLE $table ADD COLUMN source_uri TEXT")
            }
            if (oldVersion < 6) for (table in listOf("favorites", "history", "playlist_tracks")) {
                db.execSQL("ALTER TABLE $table ADD COLUMN album_edition_id TEXT")
                db.execSQL("ALTER TABLE $table ADD COLUMN folder_key TEXT")
            }
        }

        private fun createCollectionIndexes(db: SQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS ix_favorites_saved_at ON favorites(saved_at DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS ix_history_played_at ON history(played_at DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS ix_playlists_created_at ON playlists(created_at ASC)")
        }

        private fun scrubLegacyDesktopUris(db:SQLiteDatabase){
            val remoteWithQuery="(uri LIKE 'http://%' OR uri LIKE 'https://%') AND (instr(uri,'?')>0 OR instr(uri,'#')>0)"
            val cleanUri="CASE WHEN instr(uri,'?')>0 THEN substr(uri,1,instr(uri,'?')-1) ELSE substr(uri,1,instr(uri,'#')-1) END"
            listOf("favorites","history").forEach { table ->
                db.execSQL("UPDATE OR IGNORE $table SET uri=$cleanUri WHERE $remoteWithQuery")
                db.execSQL("DELETE FROM $table WHERE $remoteWithQuery")
            }
            db.execSQL("UPDATE playlist_tracks SET uri=$cleanUri WHERE $remoteWithQuery")
        }
    }
}

private fun safeStoredTrackUri(uri:Uri):String = if(uri.scheme=="http"||uri.scheme=="https")
    uri.buildUpon().clearQuery().fragment(null).build().toString() else uri.toString()
