package app.cobre.mobile

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal data class StartupShelfScope(
    val audioAllowed: Boolean,
    val folder: String?,
    val desktopAddress: String?,
    val host: String?,
    val grant: String?,
    val server: String,
    val email: String,
    val order: AlbumOrder,
) {
    val paired: Boolean get() = !desktopAddress.isNullOrBlank() && !host.isNullOrBlank() &&
        !grant.isNullOrBlank() && server.isNotBlank() && email.isNotBlank()

    fun fingerprint(): ByteArray = MessageDigest.getInstance("SHA-256").digest(
        listOf(audioAllowed.toString(), folder, desktopAddress, host, grant, server, email, order.key)
            .joinToString("\u0000") { it.orEmpty() }.toByteArray(),
    )
}

internal class StartupAlbumShelf(
    val scope: StartupShelfScope,
    val albums: List<Album>,
    val pending: List<Album>,
    val counts: Map<LibrarySource, Int>,
    val includesDesktop: Boolean,
)

/** Private display index. These partial albums supply artwork and keys, never the playback queue. */
internal class StartupAlbumShelfStore(context: Context) {
    private val app = context.applicationContext
    private val file = AtomicFile(File(app.noBackupFilesDir, "startup-albums.bin"))

    suspend fun read(scope: StartupShelfScope, desktopAuthorized: () -> Boolean): StartupAlbumShelf? =
        withContext(Dispatchers.IO) {
            lock.withLock {
                try {
                    if (!canReadFolder(scope)) return@withLock null
                    DataInputStream(BufferedInputStream(file.openRead())).use { input ->
                        if (file.baseFile.length() !in 1L..MAX_BYTES || input.readInt() != FORMAT) return@use null
                        val fingerprint = ByteArray(32).also(input::readFully)
                        if (!fingerprint.contentEquals(scope.fingerprint())) return@use null
                        val includesDesktop = input.readBoolean()
                        if (includesDesktop && (!scope.paired || !desktopAuthorized())) return@use null
                        val counts = LibrarySource.entries.associateWith {
                            input.readInt().also { count -> if (count < 0) throw IOException("Invalid track count") }
                        }
                        val albums = input.readAlbums(MAX_ALBUMS)
                        val pending = input.readAlbums(MAX_ALBUMS - albums.size)
                        if (albums.isEmpty() && pending.isEmpty()) null
                        else StartupAlbumShelf(scope, albums, pending, counts, includesDesktop)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }

    suspend fun save(
        scope: StartupShelfScope,
        views: LibraryViews,
        counts: Map<LibrarySource, Int>,
        desktopAuthorized: () -> Boolean,
    ) = withContext(Dispatchers.IO) {
        lock.withLock {
            val desktopCount = counts[LibrarySource.Desktop] ?: 0
            val includesDesktop = desktopCount > 0 && scope.paired && desktopAuthorized()
            val desktop = DesktopLibraryRepository()
            fun visible(albums: List<Album>, limit: Int) = albums.asSequence().filter { album ->
                val uri = album.tracks.firstOrNull()?.uri ?: return@filter false
                when (uri.scheme) {
                    "content" -> scope.audioAllowed
                    "file" -> true
                    "http" -> includesDesktop && uri.desktopStreamId() != null &&
                        desktop.belongsToDesktop(uri, scope.desktopAddress.orEmpty())
                    else -> false
                }
            }.take(limit).toList()

            val albums = visible(views.albums(scope.order), MAX_ALBUMS)
            val pending = visible(views.pending, MAX_ALBUMS - albums.size)
            if (!canReadFolder(scope) || (albums.isEmpty() && pending.isEmpty())) {
                file.delete()
                return@withLock
            }
            val output = try { file.startWrite() } catch (_: IOException) { return@withLock }
            try {
                val data = DataOutputStream(BufferedOutputStream(output))
                data.writeInt(FORMAT)
                data.write(scope.fingerprint())
                data.writeBoolean(includesDesktop)
                for (source in LibrarySource.entries) {
                    val count = counts[source] ?: 0
                    data.writeInt(when {
                        includesDesktop -> count
                        source == LibrarySource.Desktop -> 0
                        source == LibrarySource.All && desktopCount > 0 ->
                            (albums.asSequence() + pending.asSequence()).sumOf { it.tracks.size }
                        else -> count
                    })
                }
                data.writeInt(albums.size)
                albums.forEach { album -> ensureActive(); data.writeAlbum(album) }
                data.writeInt(pending.size)
                pending.forEach { album -> ensureActive(); data.writeAlbum(album) }
                data.flush()
                if (data.size().toLong() > MAX_BYTES) throw IOException("Album index too large")
                ensureActive()
                file.finishWrite(output)
            } catch (error: Throwable) {
                file.failWrite(output)
                if (error !is IOException) throw error
            }
        }
    }

    suspend fun invalidate() = withContext(Dispatchers.IO) { lock.withLock { file.delete() } }

    private fun canReadFolder(scope: StartupShelfScope) = !scope.audioAllowed || scope.folder == null ||
        app.contentResolver.persistedUriPermissions.any { it.isReadPermission && it.uri.toString() == scope.folder }

    private fun DataOutputStream.writeAlbum(album: Album) {
        val track = album.tracks.first()
        writeUTF(album.artist)
        writeUTF(album.title)
        writeInt(album.year)
        writeUTF(album.releaseDate)
        writeLong(track.id)
        writeUTF(track.uri.trackAddress())
        writeUTF(track.title)
        writeUTF(track.artist)
        writeUTF(track.albumArtist)
        writeUTF(track.album)
        writeInt(track.trackNumber)
        writeInt(track.discNumber)
        writeLong(track.durationMs)
        writeInt(track.year)
        writeUTF(track.sourceUri?.trackAddress().orEmpty())
        writeUTF(track.desktopHostId.orEmpty())
        writeUTF(track.displayName)
        writeUTF(track.folderKey.orEmpty())
        writeUTF(track.albumEditionId.orEmpty())
        writeUTF(track.coverRevision.orEmpty())
    }

    private fun DataInputStream.readAlbums(limit: Int): List<Album> {
        val count = readInt()
        if (count !in 0..limit) throw IOException("Invalid album count")
        return List(count) {
            val artist = readUTF()
            val title = readUTF()
            val year = readInt()
            val date = readUTF()
            val thumbnail = Track(
                readLong(), Uri.parse(readUTF()), readUTF(), readUTF(), readUTF(), readUTF(),
                readInt(), readInt(), readLong(), readInt(), readUTF().ifEmpty { null }?.let(Uri::parse),
                readUTF().ifEmpty { null }, readUTF(), readUTF().ifEmpty { null },
                readUTF().ifEmpty { null }, readUTF().ifEmpty { null },
            )
            Album(artist, title, year, listOf(thumbnail), date)
        }.also { albums ->
            if (albums.distinctBy(Album::key).size != count) throw IOException("Duplicate album key")
        }
    }

    private companion object {
        val lock = Mutex()
        const val FORMAT = 1
        const val MAX_ALBUMS = 12_000
        const val MAX_BYTES = 8L * 1024 * 1024
    }
}
