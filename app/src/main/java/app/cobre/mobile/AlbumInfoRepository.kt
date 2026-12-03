package app.cobre.mobile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

data class AlbumEdition(
    val id: String,
    val title: String,
    val creditedArtist: String,
    val date: String,
    val country: String,
    val format: String,
    val trackCount: Int,
    val matchingFiles: Int = 0,
)

data class AlbumInfoTrack(val position: String, val title: String, val artists: String, val disc: Int = 1,
    val number: Int = 0, val lengthMs: Long = 0)
data class AlbumBookletImage(val url: String, val thumbnail: String, val type: String, val comment: String)
data class AlbumInfo(val edition: AlbumEdition, val labels: List<String>, val tracks: List<AlbumInfoTrack>, val images: List<AlbumBookletImage>)

/** Credits are only shown after an exact artist/title match and an explicit release edition choice. */
class AlbumInfoRepository {
    internal suspend fun findOriginalReleaseDate(album: Album): ReleaseDateLookup? = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        MusicBrainzRateLimiter.waitForSlot()
        val terms = "releasegroup:" + quoteSearch(album.title.take(160)) +
            " AND artistname:" + quoteSearch(album.artist.take(160))
        val endpoint = "https://musicbrainz.org/ws/2/release-group/?query=${encode(terms)}&limit=25&fmt=json"
        val rows = requestJson(endpoint)?.optJSONArray("release-groups") ?: return@withContext null
        ReleaseDateLookup(confirmedAlbumDate(rows, album.artist, album.title))
    }
    suspend fun findEditions(album: Album): List<AlbumEdition> = withContext(Dispatchers.IO) {
        val artist = album.tracks.firstOrNull()?.albumArtist?.takeIf(String::isNotBlank) ?: album.artist
        if (artist.isBlank() || album.title.isBlank()) return@withContext emptyList()
        MusicBrainzRateLimiter.waitForSlot()
        val query = "release:\"${album.title.replace("\"", "") }\" AND artist:\"${artist.replace("\"", "") }\""
        val result = requestJson("https://musicbrainz.org/ws/2/release/?query=${encode(query)}&limit=15&fmt=json")
        val rows = result?.optJSONArray("releases") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                if (norm(row.optString("title")) != norm(album.title)) continue
                val credit = creditedArtist(row.optJSONArray("artist-credit"))
                if (norm(credit) != norm(artist)) continue
                val media = row.optJSONArray("media")
                var count = 0
                var formats = mutableListOf<String>()
                if (media != null) for (disc in 0 until media.length()) {
                    val medium = media.optJSONObject(disc) ?: continue
                    count += medium.optInt("track-count", medium.optJSONArray("tracks")?.length() ?: 0)
                    medium.optString("format").takeIf(String::isNotBlank)?.let(formats::add)
                }
                add(AlbumEdition(row.optString("id"), row.optString("title"), credit,
                    row.optString("date"), row.optString("country"), formats.distinct().joinToString(" / "), row.optInt("track-count", count)))
            }
        }.sortedWith(compareBy<AlbumEdition>({ if (album.year > 0 && it.date.startsWith(album.year.toString())) 0 else 1 }, { kotlin.math.abs((it.trackCount.takeIf { count -> count > 0 } ?: album.tracks.size) - album.tracks.size) }, { it.date }))
            .take(8)
    }

    suspend fun load(edition: AlbumEdition): AlbumInfo = withContext(Dispatchers.IO) {
        val detail = editionDetails(edition)
        val labels = mutableListOf<String>()
        detail.optJSONArray("label-info")?.let { info -> for (i in 0 until info.length()) {
            val name = info.optJSONObject(i)?.optJSONObject("label")?.optString("name").orEmpty()
            if (name.isNotBlank()) labels += name
        } }
        val tracks = parseTracklist(detail, "Crédito específico não informado")
        val images = requestJson("https://coverartarchive.org/release/${encode(edition.id)}")?.optJSONArray("images")
        val artwork = buildList {
            if (images != null) for (i in 0 until images.length()) {
                val item = images.optJSONObject(i) ?: continue
                if (!item.optBoolean("approved", false)) continue
                val types = item.optJSONArray("types")
                val type = if (types == null) "Imagem" else (0 until types.length()).mapNotNull { types.optString(it).takeIf(String::isNotBlank) }.joinToString(" · ")
                val lower = type.lowercase()
                if (!("booklet" in lower || "back" in lower || "medium" in lower || "tray" in lower || "inside" in lower)) continue
                val thumbs = item.optJSONObject("thumbnails")
                val url = item.optString("image").takeIf(String::isNotBlank) ?: continue
                val thumbnail = thumbs?.optString("500")?.takeIf(String::isNotBlank) ?: url
                add(AlbumBookletImage(url, thumbnail, type, item.optString("comment")))
            }
        }.take(24)
        AlbumInfo(edition, labels.distinct(), tracks, artwork)
    }

    suspend fun findForRepair(album: Album, artist: String, title: String): List<AlbumEdition> = withContext(Dispatchers.IO) {
        val artistName = artist.trim().take(150)
        musicBrainzReleaseId(title)?.let { id ->
            val requested = AlbumEdition(id, "", "", "", "", "", 0)
            val row = editionDetails(requested)
            return@withContext listOfNotNull(repairEdition(row))
        }
        val folder = album.tracks.mapNotNull { repairFolderAlbum(it.folderKey) }.distinctBy(::repairName).singleOrNull()
        val releaseName = title.trim().take(150)
        val candidates = linkedMapOf<String, Pair<AlbumEdition, Int>>()
        val votes = mutableMapOf<String, MutableSet<Int>>()
        fun add(row: JSONObject, weight: Int, evidence: Int? = null) {
            val edition = repairEdition(row) ?: return
            val id = edition.id
            evidence?.let { votes.getOrPut(id) { mutableSetOf() }.add(it) }
            val rank = weight + if (repairName(edition.title) == repairName(releaseName)) 30 else 0
            val score = rank + (if (artistName.isNotBlank() && repairName(edition.creditedArtist) == repairName(artistName)) 24 else 0) +
                (if (edition.trackCount == album.tracks.size) 15 else 0)
            val current = candidates[id]
            if (current == null || current.second < score || current.first.trackCount == 0 && edition.trackCount > 0) {
                candidates[id] = edition to maxOf(score, current?.second ?: 0)
            }
        }
        suspend fun releaseSearch(query: String, weight: Int) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            MusicBrainzRateLimiter.waitForSlot()
            val rows = requestJson("https://musicbrainz.org/ws/2/release/?query=${encode(query)}&limit=18&fmt=json")
                ?.optJSONArray("releases") ?: return
            for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { add(it, weight + it.optInt("score") / 10) }
        }
        val titleClause = "release:" + quoteSearch(releaseName)
        if (releaseName.isNotBlank()) {
            if (artistName.isNotBlank()) releaseSearch("$titleClause AND artistname:${quoteSearch(artistName)}", 32)
            releaseSearch("$titleClause AND tracks:${album.tracks.size}", 25)
            if (candidates.size < 6) releaseSearch(titleClause, 16)
        }
        if (folder != null && repairName(folder) != repairName(releaseName) &&
            (candidates.isEmpty() || candidates.values.maxOf { it.second } < 85)) {
            releaseSearch("release:${quoteSearch(folder)} AND tracks:${album.tracks.size}", 28)
        }
        if (candidates.isEmpty() || candidates.values.maxOf { it.second } < 85) {
            val samples = album.tracks.mapIndexedNotNull { index, track ->
                repairHints(track).filter { it.length >= 4 }.maxByOrNull(String::length)?.let {
                    Triple(index, it, track.durationMs)
                }
            }.distinctBy { repairName(it.second) }
            val hints = listOfNotNull(samples.firstOrNull(), samples.getOrNull(samples.size / 2), samples.lastOrNull()).distinct()
            for ((index, hint, duration) in hints) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                MusicBrainzRateLimiter.waitForSlot()
                val query = "recording:${quoteSearch(hint)}" +
                    (if (duration >= 30_000) " AND dur:[${duration - 4_000} TO ${duration + 4_000}]" else "")
                val rows = requestJson("https://musicbrainz.org/ws/2/recording/?query=${encode(query)}&limit=10&fmt=json")
                    ?.optJSONArray("recordings") ?: continue
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    if (titleSimilarity(hint, row.optString("title")) < .8) continue
                    val length = row.optLong("length")
                    if (length > 0 && duration > 0 && kotlin.math.abs(length - duration) > 4_000) continue
                    val editions = row.optJSONArray("releases") ?: continue
                    for (j in 0 until minOf(editions.length(), 18)) editions.optJSONObject(j)?.let { add(it, 16, index) }
                }
            }
        }
        candidates.values.sortedByDescending { (edition, weight) -> weight + 28 * votes[edition.id].orEmpty().size }
            .take(12).map { (edition, _) -> edition.copy(matchingFiles = votes[edition.id].orEmpty().size) }
    }

    private fun repairEdition(row: JSONObject): AlbumEdition? {
        val id = row.optString("id")
        val title = row.optString("title").takeIf(String::isNotBlank) ?: return null
        if (!id.matches(mbid)) return null
        val media = row.optJSONArray("media")
        val discs = (0 until (media?.length() ?: 0)).mapNotNull { media?.optJSONObject(it) }
        return AlbumEdition(id, title, creditedArtist(row.optJSONArray("artist-credit")), row.optString("date"),
            row.optString("country"), discs.map { it.optString("format") }.filter(String::isNotBlank).distinct().joinToString(" / "),
            row.optInt("track-count", discs.sumOf { it.optInt("track-count") }))
    }

    suspend fun repairTracklist(edition: AlbumEdition): List<AlbumInfoTrack> = withContext(Dispatchers.IO) {
        parseTracklist(editionDetails(edition), edition.creditedArtist)
    }

    private fun editionDetails(edition: AlbumEdition): JSONObject {
        require(edition.id.matches(mbid)) { "Edição inválida." }
        MusicBrainzRateLimiter.waitForSlot()
        return requestJson("https://musicbrainz.org/ws/2/release/${edition.id}?inc=artist-credits+labels+recordings&fmt=json")
            ?: error("MusicBrainz não retornou esta edição.")
    }

    private fun parseTracklist(detail: JSONObject, fallbackArtist: String): List<AlbumInfoTrack> = buildList {
        val media = detail.optJSONArray("media") ?: return@buildList
        for (disc in 0 until media.length()) {
            val medium = media.optJSONObject(disc) ?: continue
            val tracks = medium.optJSONArray("tracks") ?: continue
            for (i in 0 until tracks.length()) {
                val entry = tracks.optJSONObject(i) ?: continue
                val recording = entry.optJSONObject("recording")
                val title = entry.optString("title").ifBlank { recording?.optString("title").orEmpty() }
                if (title.isBlank()) continue
                val artist = creditedArtist(entry.optJSONArray("artist-credit"))
                    .ifBlank { creditedArtist(recording?.optJSONArray("artist-credit")) }.ifBlank { fallbackArtist }
                add(AlbumInfoTrack(entry.optString("number").ifBlank { (i + 1).toString() }, title, artist,
                    medium.optInt("position", disc + 1), entry.optInt("position", i + 1),
                    entry.optLong("length").takeIf { it > 0 } ?: recording?.optLong("length") ?: 0))
            }
        }
    }

    private fun quoteSearch(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    suspend fun loadImage(url: String): Bitmap? = withContext(Dispatchers.IO) {
        val bytes = requestBytes(url, "image/*", MAX_IMAGE_BYTES) ?: return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth.toLong() * bounds.outHeight > MAX_PIXELS) return@withContext null
        val sample = (maxOf(bounds.outWidth, bounds.outHeight) / MAX_IMAGE_DIMENSION).coerceAtLeast(1)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun requestJson(address: String): JSONObject? {
        val bytes = requestBytes(address, "application/json", MAX_JSON_BYTES) ?: return null
        return runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull()
    }

    private fun requestBytes(address: String, accept: String, maxBytes: Int): ByteArray? {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7_000; readTimeout = 12_000; instanceFollowRedirects = true
            requestMethod = "GET"; setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "CobreMobile/${BuildConfig.VERSION_NAME} (https://github.com/bruncosta077-boop/Cobre-Mobile)")
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val type = connection.contentType.orEmpty().substringBefore(';').trim().lowercase()
            if (accept.startsWith("image") && type.isNotBlank() && !type.startsWith("image/")) return null
            if (connection.contentLengthLong > maxBytes) return null
            connection.inputStream.use { input ->
                val output = ByteArrayOutputStream(); val buffer = ByteArray(8_192); var total = 0
                while (true) {
                    val read = input.read(buffer); if (read < 0) break
                    total += read; if (total > maxBytes) return null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        } finally { connection.disconnect() }
    }

    private fun creditedArtist(credits: org.json.JSONArray?): String = credits?.let { rows -> buildString {
        for (i in 0 until rows.length()) {
            val credit = rows.optJSONObject(i) ?: continue
            append(credit.optString("name").ifBlank { credit.optJSONObject("artist")?.optString("name").orEmpty() })
            append(credit.optString("joinphrase"))
        }
    }.trim() }.orEmpty()

    private fun norm(value: String) = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[^a-z0-9]+"), "")
    private fun encode(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name())

    private companion object {
        val mbid = Regex("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}", RegexOption.IGNORE_CASE)
        const val MAX_JSON_BYTES = 2 * 1024 * 1024
        const val MAX_IMAGE_BYTES = 20 * 1024 * 1024
        const val MAX_IMAGE_DIMENSION = 1_600
        const val MAX_PIXELS = 36_000_000L
    }
}

internal object MusicBrainzRateLimiter {
    private val lock = Any()
    private var lastRequestAt = 0L
    fun waitForSlot() = synchronized(lock) {
        val waitMs = 1_100L - (System.currentTimeMillis() - lastRequestAt)
        if (waitMs > 0) Thread.sleep(waitMs)
        lastRequestAt = System.currentTimeMillis()
    }
}
