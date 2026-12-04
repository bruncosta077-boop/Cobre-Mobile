package app.cobre.mobile

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.system.Os
import android.system.OsConstants
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class OfflineStorageSummary(val trackCount:Int,val usedBytes:Long,val limitBytes:Long)

internal fun actualRangeSize(header: String?, start: Long): Long {
    val range = Regex("bytes (\\d+)-(\\d+)/(\\d+)").matchEntire(header.orEmpty()) ?: return -1
    val (from, to, total) = range.groupValues.drop(1).map { it.toLongOrNull() ?: return -1 }
    return total.takeIf { from == start && from <= to && total > 0 && to == total - 1 } ?: -1
}

/** Private, app-managed offline copies of tracks streamed directly from a paired Desktop. */
internal class OfflineDownloadHttpException(val status: Int, message: String) : IllegalStateException(message)

class OfflineTrackStore private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val db = OfflineDatabase(appContext)
    private val operations = Mutex()
    var tracks by androidx.compose.runtime.mutableStateOf(emptyList<Track>())
        private set

    suspend fun load(): OfflineStorageSummary = operations.withLock { withContext(Dispatchers.IO) {
        tracks = readAll()
        storageSummaryOnIo()
    }}

    internal suspend fun cleanAbandonedDownloads() = operations.withLock {
        withContext(Dispatchers.IO) { cleanupOrphanFiles() }
    }

    suspend fun contains(track: Track): Boolean = withContext(Dispatchers.IO) { findCopy(track) != null }

    suspend fun bindExistingCopies(catalog: List<Track>) = operations.withLock {
        withContext(Dispatchers.IO) {
            val pairedTracks = catalog.filter { it.desktopHostId != null }
            if (pairedTracks.isEmpty()) return@withContext
            val byAddress = pairedTracks.associateBy { it.uri.trackAddress() }
            val byIdentity = pairedTracks.associateBy(Track::libraryIdentity)
            val db = db.writableDatabase
            var changed = false
            db.query("offline_tracks", OFFLINE_COLUMNS, null, null, null, null, null).use { rows ->
                while (rows.moveToNext()) {
                    val stored = offlineTrack(rows) ?: continue
                    val current = if (stored.desktopHostId == null) {
                        byAddress[stored.sourceUri?.trackAddress()]?.takeIf { legacyTrackMatches(stored, it) }
                    } else byIdentity[stored.libraryIdentity()]
                    if (current == null || (stored.desktopHostId == current.desktopHostId &&
                        stored.albumEditionId == current.albumEditionId && stored.albumArtist == current.albumArtist &&
                        stored.discNumber == current.discNumber)) continue
                    changed = db.updateWithOnConflict("offline_tracks", ContentValues().apply {
                        put("desktop_host_id", current.desktopHostId); put("source_key", current.libraryIdentity())
                        put("album_edition_id", current.albumEditionId); put("album_artist", current.albumArtist)
                        put("disc_number", current.discNumber)
                    }, "source_key=?", arrayOf(rows.getString(12)), SQLiteDatabase.CONFLICT_IGNORE) > 0 || changed
                }
            }
            if (changed) tracks = readAll()
        }
    }

    suspend fun storageSummary(): OfflineStorageSummary = withContext(Dispatchers.IO) { storageSummaryOnIo() }

    private fun storageSummaryOnIo(): OfflineStorageSummary = db.readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(byte_size),0) FROM offline_tracks",null).use{cursor->
        if(cursor.moveToFirst())OfflineStorageSummary(cursor.getInt(0),cursor.getLong(1),MAX_LIBRARY_BYTES)else OfflineStorageSummary(0,0,MAX_LIBRARY_BYTES)
    }

    suspend fun clearAll():Int=operations.withLock { withContext(Dispatchers.IO){
        val paths=db.readableDatabase.query("offline_tracks",arrayOf("file_path"),null,null,null,null,null).use{cursor->buildList(cursor.count){while(cursor.moveToNext())add(cursor.getString(0))}}
        db.writableDatabase.delete("offline_tracks",null,null)
        paths.forEach{path->ownedAudioFile(path)?.delete()}
        val directory=offlineDirectory()
        directory.listFiles()?.filter{it.isFile&&it.name.matches(PART_STATE_NAME)&&runCatching{it.canonicalFile.parentFile==directory}.getOrDefault(false)}?.forEach{it.delete()}
        tracks=readAll()
        paths.size
    }}

    suspend fun download(track: Track, grantToken: String, expectedDesktopUrl: String,
                         network: android.net.Network? = null, onProgress: (Int) -> Unit = {}): Track = operations.withLock {
        withContext(Dispatchers.IO) {
            val uri = validateStreamUri(track.sourceUri ?: track.uri, expectedDesktopUrl)
            require(grantToken.isNotBlank()) { "A autorização do computador expirou. Reconecte pelo QR." }
            val existing = findCopy(track)
            if (existing != null) {
                val (storedKey, stored) = existing
                db.writableDatabase.update("offline_tracks", ContentValues().apply {
                    put("source_key", track.libraryIdentity())
                    put("source_uri", uri.trackAddress()); put("desktop_host_id", track.desktopHostId)
                    put("album_edition_id", track.albumEditionId); put("album_artist", track.albumArtist)
                    put("disc_number", track.discNumber)
                }, "source_key=?", arrayOf(storedKey))
                tracks = readAll()
                onProgress(100)
                return@withContext track.copy(uri = stored.uri, sourceUri = uri, id = stored.id)
            }

            val directory = offlineDirectory().apply { if (!isDirectory && !mkdirs()) error("Não foi possível criar a pasta offline.") }
            val sourceKey = track.libraryIdentity()
            val key = sha256(sourceKey)
            val part = File(directory, "$key.part")
            val descriptor = File(directory, "$key.resume")
            check(part.canonicalFile.parentFile == directory && descriptor.canonicalFile.parentFile == directory) { "Cache offline inválido." }
            val completeBytes = storageSummaryOnIo().usedBytes
            val otherBytes = directory.listFiles().orEmpty().filter { it != part && it.name.matches(PART_FILE_NAME) }.sumOf { it.length() }
            require(completeBytes + otherBytes < MAX_LIBRARY_BYTES && directory.usableSpace >= MIN_FREE_BYTES) {
                "Libere espaço nos downloads do Cobre para continuar."
            }

            val suspension = currentCoroutineContext()
            val saved = readPartial(descriptor)
            var verified = false
            var total = 0L
            var extension = ""
            val resumeAt = part.length()
            val resumable = saved != null && saved.origin == uri.trackAddress() && resumeAt in 1L until saved.length &&
                resumeAt < MAX_TRACK_BYTES && completeBytes + otherBytes + saved.length <= MAX_LIBRARY_BYTES
            for (useRange in if (resumable) listOf(true, false) else listOf(false)) {
                val overlap = if (useRange) minOf(resumeAt, 65536L).toInt() else 0
                val start = if (useRange) resumeAt - overlap else 0L
                val url = URL(uri.toString())
                val connection = ((network?.openConnection(url) ?: url.openConnection()) as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 8_000
                    readTimeout = 25_000
                    setRequestProperty("Accept-Encoding", "identity")
                    setRequestProperty("X-Cobre-Audio", "android")
                    setRequestProperty("Authorization", "Bearer $grantToken")
                    if (useRange) {
                        setRequestProperty("Range", "bytes=$start-")
                        saved?.etag?.takeIf(String::isNotEmpty)?.let { setRequestProperty("If-Range", it) }
                    }
                }
                try {
                    val status = connection.responseCode
                    val type = connection.contentType.orEmpty().substringBefore(';').trim().lowercase()
                    val tag = connection.getHeaderField("ETag").orEmpty().takeIf { it.startsWith('"') }.orEmpty()
                    val length = if (status == 206 && useRange) actualRangeSize(connection.getHeaderField("Content-Range"), start) else connection.contentLengthLong
                    if (useRange && status == 416) continue
                    if (status != 200 && !(status == 206 && useRange)) throw OfflineDownloadHttpException(status, when (status) {
                        401 -> "A autorização do computador expirou. Atualize a conexão e tente de novo."
                        403 -> "A permissão atual não inclui o download desta faixa."
                        503 -> "O computador não conseguiu confirmar a autorização. Confira o Cobre Server."
                        else -> "O computador respondeu HTTP $status."
                    })
                    require(type.isEmpty() || type.startsWith("audio/") || type == "application/octet-stream") {
                        "O computador retornou um arquivo que não parece ser áudio."
                    }
                    require(length <= MAX_TRACK_BYTES && (length <= 0 || completeBytes + otherBytes + length <= MAX_LIBRARY_BYTES)) {
                        "Este download excede o limite de armazenamento offline."
                    }
                    val appending = status == 206
                    if (appending && (length <= 0 || saved == null || saved.length != length || saved.type != type ||
                            (saved.etag.isNotEmpty() && saved.etag != tag))) continue
                    connection.inputStream.use { raw ->
                        val input = raw.buffered()
                        if (appending && !prefixMatches(part, start, input, overlap)) return@use
                        if (!appending) part.outputStream().close()
                        descriptor.writeText(org.json.JSONObject().put("length", length).put("type", type)
                            .put("etag", tag).put("origin", uri.trackAddress()).toString())
                        total = if (appending) resumeAt else 0L
                        var lastPercent = -1
                        java.io.FileOutputStream(part, true).buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                suspension.ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= MAX_TRACK_BYTES && completeBytes + otherBytes + total <= MAX_LIBRARY_BYTES) {
                                    "O limite de espaço para músicas offline foi atingido."
                                }
                                output.write(buffer, 0, count)
                                if (length > 0) {
                                    val percent = (total * 100 / length).toInt().coerceIn(0, 99)
                                    if (percent != lastPercent) { lastPercent = percent; onProgress(percent) }
                                }
                            }
                        }
                        check(total > 0 && (length <= 0 || total == length)) { "O download foi interrompido. Tente novamente para continuar." }
                        extension = offlineExtension(type)
                        verified = true
                    }
                    if (verified) break
                } finally { connection.disconnect() }
            }
            suspension.ensureActive()
            check(verified) { "Não foi possível confirmar a cópia do computador." }
            val destination = File(directory, "$key.$extension")
            check(destination.canonicalFile.parentFile == directory && part.renameTo(destination)) { "Não foi possível salvar o download." }
            try {
                val values = ContentValues().apply {
                    put("source_key", sourceKey); put("source_uri", uri.trackAddress()); put("desktop_host_id", track.desktopHostId)
                    put("file_path", destination.absolutePath); put("byte_size", total); put("media_id", track.id)
                    put("title", track.title); put("artist", track.artist); put("album_artist", track.albumArtist); put("album", track.album)
                    put("track_number", track.trackNumber); put("disc_number", track.discNumber); put("duration_ms", track.durationMs)
                    put("year", track.year); put("saved_at", System.currentTimeMillis()); put("album_edition_id", track.albumEditionId)
                }
                check(db.writableDatabase.insertOrThrow("offline_tracks", null, values) != -1L)
            } catch (error: Exception) {
                destination.delete()
                throw error
            }
            descriptor.delete()
            tracks = readAll()
            onProgress(100)
            track.copy(id = offlineId(destination), uri = Uri.fromFile(destination), sourceUri = uri)
        }
    }

    private data class Partial(val length: Long, val type: String, val etag: String, val origin: String)

    private fun readPartial(file: File): Partial? = runCatching {
        if (!file.isFile || file.length() > 8192) return null
        val json = org.json.JSONObject(file.readText())
        Partial(json.getLong("length"), json.getString("type"), json.getString("etag"), json.getString("origin"))
    }.getOrNull()

    private fun prefixMatches(part: File, start: Long, remote: java.io.InputStream, size: Int): Boolean {
        val local = ByteArray(size)
        java.io.RandomAccessFile(part, "r").use { it.seek(start); it.readFully(local) }
        val check = ByteArray(size)
        var read = 0
        while (read < size) {
            val count = remote.read(check, read, size - read)
            if (count < 0) return false
            read += count
        }
        return local.contentEquals(check)
    }

    private fun offlineExtension(type: String): String = when (type) {
        "audio/mpeg" -> "mp3"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/wav", "audio/wave", "audio/x-wav" -> "wav"
        "audio/ogg", "audio/opus" -> "ogg"
        "audio/mp4", "audio/x-m4a" -> "m4a"
        "audio/aac" -> "aac"
        else -> "audio"
    }

    internal fun localCopy(uri: Uri, hostId: String?): Uri? {
        val id = uri.desktopStreamId() ?: return null
        val identity = hostId?.let { desktopTrackKey(it, id) } ?: uri.trackAddress()
        return db.readableDatabase.query("offline_tracks", arrayOf("file_path"), "source_key=?", arrayOf(identity), null, null, null)
            .use { if (it.moveToFirst()) ownedAudioFile(it.getString(0))?.takeIf { file -> file.isFile && file.length() > 0 }?.let(Uri::fromFile) else null }
    }

    private fun findCopy(track: Track): Pair<String, Track>? {
        val source = (track.sourceUri ?: track.uri).trackAddress()
        val selection = "source_key=? OR (desktop_host_id IS NULL AND source_uri=?) OR file_path=?"
        return db.readableDatabase.query("offline_tracks", OFFLINE_COLUMNS, selection,
            arrayOf(track.libraryIdentity(), source, track.uri.path.orEmpty()), null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val stored = offlineTrack(cursor) ?: continue
                val key = cursor.getString(cursor.getColumnIndexOrThrow("source_key"))
                if (key == track.libraryIdentity() || stored.uri == track.uri || legacyTrackMatches(stored, track)) return@use key to stored
            }
            null
        }
    }

    suspend fun remove(track: Track) = operations.withLock { withContext(Dispatchers.IO) {
        findCopy(track)?.let { (key, copy) ->
            db.writableDatabase.delete("offline_tracks", "source_key=?", arrayOf(key))
            copy.uri.path?.let(::ownedAudioFile)?.delete()
        }
        tracks = readAll()
    }}

    private fun readAll(): List<Track> {
        val missingFiles = mutableListOf<String>()
        val directory = offlineDirectory()
        val result = db.readableDatabase.query("offline_tracks", OFFLINE_COLUMNS, null, null, null, null, "saved_at DESC").use { cursor ->
            buildList(cursor.count) {
                while (cursor.moveToNext()) {
                    val storedPath=cursor.getString(1)
                    val track = offlineTrack(cursor, directory)
                    if (track == null) {
                        missingFiles += storedPath
                        continue
                    }
                    add(track)
                }
            }
        }
        missingFiles.forEach { db.writableDatabase.delete("offline_tracks", "file_path=?", arrayOf(it)) }
        return result
    }

    private fun offlineId(file: File): Long = -file.name.take(15).toLong(16).coerceAtLeast(1)

    private fun offlineTrack(cursor: android.database.Cursor, directory: File = offlineDirectory()): Track? {
        val file = readableAudioFile(cursor.getString(1), directory) ?: return null
        return Track(offlineId(file), Uri.fromFile(file), cursor.getString(3), cursor.getString(4), cursor.getString(5),
            cursor.getString(6), cursor.getInt(7), cursor.getInt(8), cursor.getLong(9), cursor.getInt(10), Uri.parse(cursor.getString(0)),
            desktopHostId = cursor.getString(11), albumEditionId = cursor.getString(13))
    }

    /** Reclaim interrupted downloads and audio files left behind by a process crash. */
    private fun cleanupOrphanFiles() {
        val directory = offlineDirectory()
        if (!directory.isDirectory) return
        val referenced = db.readableDatabase.query("offline_tracks", arrayOf("file_path"), null, null, null, null, null)
            .use { cursor -> buildSet {
                while (cursor.moveToNext()) ownedAudioFile(cursor.getString(0), directory)?.let { add(it.path) }
            } }
        directory.listFiles().orEmpty().forEach { candidate ->
            val file = runCatching { candidate.canonicalFile }.getOrNull() ?: return@forEach
            if (file.parentFile != directory) return@forEach
            when {
                file.isFile && file.name.matches(PART_STATE_NAME) &&
                    (System.currentTimeMillis() - file.lastModified() > 48L * 3600 * 1000 ||
                        !File(directory, file.nameWithoutExtension + if (file.extension == "part") ".resume" else ".part").isFile) -> file.delete()
                file.isFile && file.name.matches(AUDIO_FILE_NAME) && file.path !in referenced -> file.delete()
            }
        }
    }

    private fun offlineDirectory()=File(appContext.filesDir,"offline-audio").canonicalFile

    private fun readableAudioFile(path: String, directory: File): File? {
        val file = File(path)
        if (file.parentFile == directory && file.name.matches(AUDIO_FILE_NAME)) {
            val stat = runCatching { Os.lstat(file.path) }.getOrNull() ?: return null
            if (OsConstants.S_ISREG(stat.st_mode)) return file.takeIf { stat.st_size > 0 }
        }
        return ownedAudioFile(path, directory)?.takeIf { it.isFile && it.length() > 0 }
    }

    private fun ownedAudioFile(path:String, directory: File = offlineDirectory()):File?=runCatching{
        val file=File(path).canonicalFile
        file.takeIf{it.parentFile==directory&&it.name.matches(AUDIO_FILE_NAME)}
    }.getOrNull()

    private fun validateStreamUri(uri: Uri, expectedDesktopUrl: String): Uri {
        val private = DesktopEndpoint.isAllowedHost(uri.host.orEmpty())
        val expected = runCatching { Uri.parse(expectedDesktopUrl.trim()) }.getOrNull() ?: return invalidStream()
        val expectedHost = expected.host.orEmpty().lowercase()
        val port = if (uri.port == -1) 80 else uri.port
        val expectedPort = if (expected.port == -1) 80 else expected.port
        if (uri.scheme != "http" || !private || uri.userInfo != null || uri.query != null || uri.fragment != null ||
            !uri.path.orEmpty().matches(Regex("/v1/tracks/\\d+/stream")) || expected.scheme != "http" || expected.userInfo != null ||
            expectedHost != uri.host.orEmpty().lowercase() || expectedPort != port) return invalidStream()
        return uri
    }

    private fun invalidStream(): Nothing = throw IllegalArgumentException("Só é possível baixar faixas pela conexão Cobre ID segura com o Desktop.")
    private fun sha256(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    private class OfflineDatabase(context: Context) : SQLiteOpenHelper(context, "cobre-offline-tracks.db", null, 3) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE offline_tracks (
                source_key TEXT NOT NULL PRIMARY KEY, source_uri TEXT NOT NULL, file_path TEXT NOT NULL UNIQUE, byte_size INTEGER NOT NULL,
                media_id INTEGER NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album_artist TEXT NOT NULL,
                album TEXT NOT NULL, track_number INTEGER NOT NULL, disc_number INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL, year INTEGER NOT NULL, saved_at INTEGER NOT NULL, desktop_host_id TEXT, album_edition_id TEXT)""")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) db.execSQL("ALTER TABLE offline_tracks ADD COLUMN desktop_host_id TEXT")
            if (oldVersion < 3) db.execSQL("ALTER TABLE offline_tracks ADD COLUMN album_edition_id TEXT")
        }
    }

    companion object {
        val AUDIO_FILE_NAME=Regex("[a-f0-9]{64}\\.(mp3|flac|wav|ogg|m4a|aac|audio)")
        val PART_FILE_NAME=Regex("[a-f0-9]{64}\\.part")
        val PART_STATE_NAME=Regex("[a-f0-9]{64}\\.(part|resume)")
        val OFFLINE_COLUMNS = arrayOf("source_uri", "file_path", "media_id", "title", "artist", "album_artist", "album",
            "track_number", "disc_number", "duration_ms", "year", "desktop_host_id", "source_key", "album_edition_id")
        private var instance: OfflineTrackStore? = null

        @Synchronized
        fun get(context: Context): OfflineTrackStore = instance ?: OfflineTrackStore(context.applicationContext).also { instance = it }

        private const val MAX_TRACK_BYTES = 512L * 1024 * 1024
        private const val MAX_LIBRARY_BYTES = 2L * 1024 * 1024 * 1024
        private const val MIN_FREE_BYTES = 64L * 1024 * 1024
    }
}
