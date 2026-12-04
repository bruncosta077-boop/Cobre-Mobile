package app.cobre.mobile

import android.content.Context
import android.net.Uri
import android.util.Size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

internal const val REVIEW_BATCH_LIMIT = 20

internal data class ReviewTrack(
    val identity: String,
    val title: String,
    val disc: Int,
    val number: Int,
    val duration: Long,
    val filePosition: Pair<Int, Int>? = null,
)

internal data class AlbumReviewEntry(
    val album: Album,
    val missingYear: Boolean,
    val hasNumberingIssue: Boolean,
    val similarCopies: Int,
)

internal data class ReviewTrackChange(val before: TrackCorrection, val after: TrackCorrection)

internal data class AlbumReviewProposal(
    val album: Album,
    val changes: Map<String, ReviewTrackChange>,
    val suggestedYear: Int?,
    val cover: CoverCandidate?,
    val manualMetadata: Boolean,
    val manualCover: Boolean,
) {
    val actionable get() = changes.isNotEmpty() || cover != null
    val manual get() = manualMetadata || manualCover
}

internal data class ReviewRequest(val checkMetadata: Boolean = false, val checkCover: Boolean = false)

internal enum class ReviewCoverStatus { Present, Missing, Unavailable }

internal fun Track.reviewTags() = TrackCorrection(title, artist, album, albumArtist, discNumber, trackNumber, year)

internal fun numberingNeedsReview(tracks: List<ReviewTrack>): Boolean {
    if (tracks.isEmpty()) return false
    val grouped = tracks.groupBy { it.disc.coerceAtLeast(1) }
    if (grouped.values.any { disc ->
            val positions = disc.map { it.number }.sorted()
            positions.indices.any { positions[it] != it + 1 }
        }) return true
    return grouped.values.any { disc ->
        val fileNumbers = disc.mapNotNull { it.filePosition?.second }
        fileNumbers.size >= 2 && fileNumbers.size == disc.size && fileNumbers.distinct().size == disc.size &&
            disc.any { track ->
                val (fileDisc, fileNumber) = track.filePosition ?: (0 to 0)
                fileNumber != track.number || (fileDisc > 0 && fileDisc != track.disc.coerceAtLeast(1))
            }
    }
}

internal fun duplicateTrackLists(first: List<ReviewTrack>, second: List<ReviewTrack>): Boolean {
    if (first.isEmpty() || first.size != second.size) return false
    val order = compareBy<ReviewTrack>({ it.disc.coerceAtLeast(1) }, { it.number }, { it.title })
    return first.sortedWith(order).zip(second.sortedWith(order)).all { (a, b) ->
        a.title.isNotBlank() && a.title == b.title && a.number > 0 && a.number == b.number &&
            a.disc.coerceAtLeast(1) == b.disc.coerceAtLeast(1) &&
            a.duration > 0 && b.duration > 0 && abs(a.duration - b.duration) <= 2_500
    }
}

internal fun confirmedReviewOrder(files: List<ReviewTrack>, reference: List<AlbumInfoTrack>): Map<String, Pair<Int, Int>>? {
    if (files.isEmpty() || files.size != reference.size) return null
    val editions = reference.groupBy { repairName(it.title) }
    val matches = files.map { file ->
        val track = editions[file.title]?.filter {
            it.disc > 0 && it.number > 0 && (it.lengthMs <= 0 || file.duration <= 0 || abs(file.duration - it.lengthMs) <= 4_000)
        }?.singleOrNull() ?: return null
        file.identity to (track.disc to track.number)
    }.toMap()
    return matches.takeIf { it.size == files.size && it.values.toSet().size == files.size }
}

private fun Album.reviewTracks() = tracks.map {
    ReviewTrack(it.libraryIdentity(), repairName(it.title), it.discNumber, it.trackNumber,
        it.durationMs, it.filenameTrackPosition())
}

internal class LibraryReview(
    context: Context,
    private val library: LocalLibrary,
    private val info: AlbumInfoRepository,
    private val artwork: CoverArtworkRepository,
    private val desktop: DesktopLibraryRepository,
) {
    private val context = context.applicationContext
    private val dates = AlbumReleaseDates(this.context, info)

    suspend fun scan(tracks: List<Track>): List<AlbumReviewEntry> = withContext(Dispatchers.IO) {
        val albums = library.albums(tracks.distinctBy(Track::libraryIdentity))
        val copies = albums.groupBy { Triple(repairName(it.artist), repairName(it.title), it.tracks.size) }
        val positions = albums.associate { it.key to it.reviewTracks() }
        albums.map { album ->
            val titleKey = Triple(repairName(album.artist), repairName(album.title), album.tracks.size)
            val order = positions.getValue(album.key)
            val similar = if (titleKey.first.isBlank() || titleKey.second.isBlank()) 0 else
                copies.getValue(titleKey).count { other ->
                    other.key != album.key && (album.year <= 0 || other.year <= 0 || album.year == other.year) &&
                        duplicateTrackLists(order, positions.getValue(other.key))
                }
            AlbumReviewEntry(album, album.year <= 0 && dates.cachedDate(album) == null, numberingNeedsReview(order), similar)
        }
    }

    suspend fun suggest(entry: AlbumReviewEntry, request: ReviewRequest): AlbumReviewProposal {
        val album = entry.album
        val meaningfulName = album.artist.isNotBlank() && album.title.isNotBlank() &&
            album.artist != "Artista desconhecido" && album.title != "Sem álbum"
        val year = if (entry.missingYear && request.checkMetadata && meaningfulName) runLookup {
            (withContext(Dispatchers.IO) { dates.cachedDate(album) } ?: info.findOriginalReleaseDate(album)?.date)
                ?.take(4)?.toIntOrNull()?.takeIf { it > 0 }
        } else null
        val resolveOrder = request.checkMetadata && entry.hasNumberingIssue
        val order = if (resolveOrder && meaningfulName && album.tracks.size <= 200) runLookup {
            suggestOrder(album, year ?: album.year)
        } else null
        val cover = if (request.checkCover && meaningfulName) runLookup {
            val searchYear = album.year.takeIf { it > 0 } ?: year
                ?: withContext(Dispatchers.IO) { dates.cachedDate(album)?.take(4)?.toIntOrNull() }
            artwork.search(album.artist, album.title, limit = 1, preferredYear = searchYear ?: 0).firstOrNull()
        } else null
        val changes = album.tracks.mapNotNull { track ->
            val key = track.libraryIdentity()
            val before = track.reviewTags()
            val position = order?.get(key)
            val after = before.copy(
                year = if (before.year <= 0) year ?: before.year else before.year,
                disc = position?.first ?: before.disc,
                number = position?.second ?: before.number,
            )
            if (before == after) null else key to ReviewTrackChange(before, after)
        }.toMap()
        return AlbumReviewProposal(album, changes, year, cover,
            request.checkMetadata && (entry.missingYear && year == null || resolveOrder && order == null),
            request.checkCover && cover == null)
    }

    private suspend fun suggestOrder(album: Album, year: Int): Map<String, Pair<Int, Int>>? {
        val editions = info.findEditions(album).filter { it.trackCount == album.tracks.size }
        val sameYear = editions.filter { year > 0 && it.date.take(4).toIntOrNull() == year }
        val candidates = sameYear.ifEmpty { editions }
        if (candidates.isEmpty()) return null
        val files = withContext(Dispatchers.Default) { album.reviewTracks() }
        val orders = mutableListOf<Map<String, Pair<Int, Int>>>()
        for (edition in candidates.take(3)) {
            val reference = info.repairTracklist(edition)
            withContext(Dispatchers.Default) { confirmedReviewOrder(files, reference) }?.let(orders::add)
        }
        return orders.distinct().singleOrNull()
    }

    suspend fun coverStatus(album: Album, desktopOrigin: String, desktopHostId: String?, token: String?): ReviewCoverStatus =
        withContext(Dispatchers.IO) {
            val track = album.tracks.firstOrNull() ?: return@withContext ReviewCoverStatus.Unavailable
            if (artwork.coverFile(track) != null) return@withContext ReviewCoverStatus.Present
            val uri = desktop.coverUri(track)
            if (uri == null) {
                try {
                    val image = context.contentResolver.loadThumbnail(track.uri, Size(64, 64), null)
                    image.recycle()
                    ReviewCoverStatus.Present
                } catch (_: IOException) {
                    runLookup {
                        context.contentResolver.openAssetFileDescriptor(track.uri, "r")?.use { ReviewCoverStatus.Missing }
                    } ?: ReviewCoverStatus.Unavailable
                } catch (_: SecurityException) {
                    ReviewCoverStatus.Unavailable
                }
            } else {
                val origin = Uri.parse(desktopOrigin)
                if (token.isNullOrBlank() || desktopHostId.isNullOrBlank() || track.desktopHostId != desktopHostId ||
                    uri.host != origin.host || uri.port != origin.port || uri.scheme != origin.scheme ||
                    (uri.queryParameterNames - "rev").isNotEmpty() || uri.userInfo != null || uri.path?.startsWith("/v1/tracks/") != true
                ) return@withContext ReviewCoverStatus.Unavailable
                runLookup {
                    val connection = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        instanceFollowRedirects = false
                        connectTimeout = 3_000
                        readTimeout = 5_000
                        setRequestProperty("Authorization", "Bearer " + token)
                    }
                    try {
                        when (connection.responseCode) {
                            200 -> ReviewCoverStatus.Present
                            404 -> ReviewCoverStatus.Missing
                            else -> ReviewCoverStatus.Unavailable
                        }
                    } finally { connection.disconnect() }
                } ?: ReviewCoverStatus.Unavailable
            }
        }
}

private suspend fun <T> runLookup(action: suspend () -> T): T? = try {
    action()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}
