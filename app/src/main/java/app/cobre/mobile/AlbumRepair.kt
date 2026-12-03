package app.cobre.mobile

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.text.Normalizer
import kotlin.math.abs

internal data class TrackCorrection(val title: String, val artist: String, val album: String,
    val albumArtist: String, val disc: Int, val number: Int, val year: Int) {
    fun apply(track: Track) = track.copy(title = title, artist = artist.ifBlank { track.artist },
        album = album, albumArtist = albumArtist.ifBlank { track.albumArtist }, discNumber = disc,
        trackNumber = number, year = year.takeIf { it > 0 } ?: track.year)

    fun toJson() = JSONObject().put("title",title).put("artist",artist).put("album",album).put("albumArtist",albumArtist)
        .put("disc",disc).put("number",number).put("year",year).toString()
}

internal class AlbumCorrections(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("cobre-mobile-metadata", Context.MODE_PRIVATE)
    private val reviewFolder = File(context.applicationContext.filesDir, "album-art/review")

    suspend fun load(): Map<String, TrackCorrection> = withContext(Dispatchers.IO) {
        prefs.all.mapNotNull { (key, raw) ->
            if (key == journalKey || key.startsWith(artworkPrefix)) return@mapNotNull null
            runCatching {
                val j = JSONObject(raw as String)
                key to TrackCorrection(j.getString("title"),j.getString("artist"),j.getString("album"),j.getString("albumArtist"),
                    j.getInt("disc"),j.getInt("number"),j.getInt("year"))
            }.getOrNull()
        }.toMap()
    }

    suspend fun save(changes: Map<String, TrackCorrection>) = write {
        val edit = prefs.edit()
        changes.forEach { (key, tags) -> edit.putString(key, tags.toJson()) }
        check(edit.commit()) { "Não foi possível salvar as correções no celular." }
    }

    suspend fun remove(keys: Set<String>) = write {
        val edit = prefs.edit()
        keys.forEach(edit::remove)
        check(edit.commit()) { "Não foi possível remover as correções." }
    }

    fun canUndoReview(): Boolean = prefs.contains(journalKey)

    fun reviewCover(track: Track): File? = safeFile(prefs.getString(artworkKey(track.albumGroupKey()), null))
        ?.takeIf { it.isFile && it.length() > 0 }

    suspend fun resetReviewCover(track: Track) = write {
        val key = artworkKey(track.albumGroupKey())
        if (prefs.contains(key)) {
            check(prefs.edit().remove(key).commit()) { "Não foi possível restaurar a capa." }
            pruneArtwork()
        }
    }

    suspend fun applyReview(changes: Map<String, TrackCorrection>, covers: Map<String, CoverCandidate>): Int = write {
        val next = changes.mapValues { it.value.toJson() }.toMutableMap()
        try {
            if (covers.isNotEmpty()) {
                check(reviewFolder.isDirectory || reviewFolder.mkdirs()) { "Não foi possível criar o cache de capas." }
                for ((albumKey, candidate) in covers) {
                    val file = File(reviewFolder, UUID.randomUUID().toString() + ".jpg")
                    file.writeBytes(candidate.bytes)
                    next[artworkKey(albumKey)] = file.name
                }
            }
            val undo = next.mapNotNull { (key, value) ->
                val previous = prefs.getString(key, null)
                if (previous == value) null else ReviewJournalItem(key, previous, value)
            }
            if (undo.isEmpty()) return@write 0
            val serialized = encodeReviewJournal(undo)
            val edit = prefs.edit().putString(journalKey, serialized)
            undo.forEach { edit.putString(it.key, it.applied) }
            check(edit.commit()) { "Não foi possível salvar o lote." }
        } catch (failure: Exception) {
            // A failed write may already be reflected in the in-memory preference snapshot.
            pruneArtwork()
            throw failure
        }
        pruneArtwork()
        next.size
    }

    suspend fun undoReview(): Set<String> = write {
        val journal = readJournal()
        val restored = restorableReviewItems(journal) { prefs.getString(it, null) }
        val edit = prefs.edit().remove(journalKey)
        for ((key, previous) in restored) {
            if (previous == null) edit.remove(key) else edit.putString(key, previous)
        }
        check(edit.commit()) { "Não foi possível desfazer o lote." }
        pruneArtwork()
        restored.mapNotNull { it.key.takeUnless { key -> key.startsWith(artworkPrefix) } }.toSet()
    }

    private fun readJournal() = decodeReviewJournal(prefs.getString(journalKey, null))

    private fun pruneArtwork() {
        val inUse = prefs.all.mapNotNull { (key, value) ->
            (value as? String)?.takeIf { key.startsWith(artworkPrefix) }
        }.toMutableSet()
        readJournal().forEach { if (it.key.startsWith(artworkPrefix)) it.before?.let(inUse::add) }
        reviewFolder.listFiles()?.forEach { file ->
            if (imageName.matches(file.name) && file.name !in inUse) file.delete()
        }
    }

    private fun safeFile(name: String?) = name?.takeIf(imageName::matches)?.let { File(reviewFolder, it) }

    private fun artworkKey(albumKey: String) = artworkPrefix + MessageDigest.getInstance("SHA-256")
        .digest(albumKey.toByteArray()).joinToString("") { "%02x".format(it) }

    private suspend fun <T> write(action: () -> T): T =
        withContext(Dispatchers.IO) { writes.withLock { action() } }

    private companion object {
        const val journalKey = "review:last-applied-batch"
        const val artworkPrefix = "review:cover:"
        val imageName = Regex("[a-f0-9-]{36}\\.jpg")
        val writes = Mutex()
    }
}

internal data class ReviewJournalItem(val key: String, val before: String?, val applied: String)

internal fun encodeReviewJournal(entries: List<ReviewJournalItem>) = JSONArray().apply {
    entries.forEach { entry ->
        put(JSONObject().put("key", entry.key).put("before", entry.before ?: JSONObject.NULL).put("after", entry.applied))
    }
}.toString()

internal fun decodeReviewJournal(input: String?): List<ReviewJournalItem> = if (input == null) emptyList() else runCatching {
    val array = JSONArray(input)
    List(array.length()) { i ->
        val row = array.getJSONObject(i)
        ReviewJournalItem(row.getString("key"), if (row.isNull("before")) null else row.getString("before"), row.getString("after"))
    }
}.getOrDefault(emptyList())

internal fun restorableReviewItems(journal: List<ReviewJournalItem>, current: (String) -> String?) =
    journal.filter { current(it.key) == it.applied }

private val leadingNumber = Regex("^(?:(?:disc|disk|cd)\\s*\\d+[-_ .]+)?(?:\\d{1,3})(?:[ ._–-]+)", RegexOption.IGNORE_CASE)
private val genericTitle = Regex("^(?:(?:track|faixa|audio|música|untitled|sem título)[ _.-]*\\d*|\\d+)$", RegexOption.IGNORE_CASE)
private val genericFolder = Regex("^(?:música|músicas|music|downloads?|internal storage|unknown|sem álbum)(?:[ _.-]*\\d+)?$", RegexOption.IGNORE_CASE)
private val marks = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")
internal fun repairName(value: String): String = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
    .replace(marks, "").replace(separators, " ").trim()

internal fun repairHints(track: Track): List<String> = listOf(track.displayName.substringBeforeLast('.'), track.title)
    .map { it.replace(leadingNumber, "").replace('_',' ').trim().take(140) }
    .filter { it.isNotBlank() && it.any(Char::isLetter) && !it.matches(genericTitle) }.distinctBy(::repairName)

internal fun repairFolderAlbum(folderKey: String?): String? {
    val folder = folderKey?.substringAfter(':')?.trim('/').orEmpty()
    val name = folder.substringAfterLast('/')
    if (name.isBlank()) return null
    val parent = if (Regex("^(?:cd|disc|disk|disco|volume)[ _.-]*\\d+$", RegexOption.IGNORE_CASE).matches(name))
        folder.substringBeforeLast('/', "").substringAfterLast('/') else name
    return parent.trim().take(150).takeIf { it.length >= 3 && !genericFolder.matches(it) && it.any(Char::isLetter) }
}

internal fun musicBrainzReleaseId(value: String): String? {
    val pattern = Regex("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}", RegexOption.IGNORE_CASE)
    val text = value.trim()
    if (pattern.matches(text)) return text.lowercase()
    val url = runCatching { java.net.URI(text) }.getOrNull() ?: return null
    if (!url.scheme.equals("https", true) || !url.host.equals("musicbrainz.org", true) ||
        url.userInfo != null || url.port !in setOf(-1, 443)) return null
    return url.path?.removePrefix("/release/")?.trimEnd('/')?.takeIf(pattern::matches)?.lowercase()
        ?.takeIf { url.path.startsWith("/release/") }
}

internal fun titleSimilarity(left: String, right: String): Double =
    normalizedSimilarity(repairName(left).take(125), repairName(right).take(125))

private fun normalizedSimilarity(a: String, b: String): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0
    val aw = a.split(' ').toSet(); val bw = b.split(' ').toSet()
    val overlap = aw.intersect(bw).size.toDouble() / (aw + bw).size
    if (abs(a.length - b.length) > maxOf(a.length, b.length) / 3) return overlap
    var prev = IntArray(b.length + 1) { it }
    var next = IntArray(b.length + 1)
    for (i in a.indices) {
        next[0] = i + 1
        for (j in b.indices) next[j + 1] = minOf(next[j] + 1, prev[j + 1] + 1, prev[j] + if (a[i] == b[j]) 0 else 1)
        val old = prev; prev = next; next = old
    }
    return maxOf(overlap, 1.0 - prev.last().toDouble() / maxOf(a.length, b.length))
}

internal data class RepairInput(val names: List<String>, val duration: Long, val disc: Int, val number: Int)
internal fun repairAssignments(inputs: List<RepairInput>, reference: List<AlbumInfoTrack>): Map<Int, Int> {
    data class Match(val local: Int, val remote: Int, val score: Int)
    val referenceNames = reference.map { repairName(it.title).take(125) }
    val matches = inputs.flatMapIndexed { index, file ->
        val names = file.names.map { repairName(it).take(125) }
        reference.mapIndexedNotNull { position, target ->
            val delta = if (file.duration > 0 && target.lengthMs > 0) abs(file.duration - target.lengthMs) else Long.MAX_VALUE
            val close = delta <= 2500
            val samePosition = file.number > 0 && file.number == target.number && (file.disc == 0 || file.disc == target.disc)
            val lengthConflict = file.duration > 0 && target.lengthMs > 0 && delta > maxOf(14_000, target.lengthMs / 12)
            if (lengthConflict) return@mapIndexedNotNull null
            val similarity = names.maxOfOrNull { normalizedSimilarity(it, referenceNames[position]) } ?: 0.0
            val durationOnly = delta <= 1_250 && file.duration >= 30_000 && names.isEmpty()
            if (similarity < .8 && !(samePosition && close) && !durationOnly) return@mapIndexedNotNull null
            val score = (similarity * 60).toInt() + (if (close) 18 else 0) + (if (samePosition) 9 else 0)
            Match(index, position, score)
        }
    }
    val byLocal = matches.groupBy { it.local }
    val byRemote = matches.groupBy { it.remote }
    return matches.filter { match ->
        val localConflict = byLocal.getValue(match.local).any { it != match && it.score >= match.score - 5 }
        val remoteConflict = byRemote.getValue(match.remote).any { it != match && it.score >= match.score - 5 }
        !localConflict && !remoteConflict
    }.associate { it.local to it.remote }
}

internal fun Track.repairInput(): RepairInput {
    val (fileDisc, fileNumber) = filenameTrackPosition(useTitleFallback = true) ?: (0 to 0)
    return RepairInput(repairHints(this), durationMs, discNumber.takeIf { it > 0 } ?: fileDisc,
        trackNumber.takeIf { it > 0 } ?: fileNumber)
}

internal fun Track.filenameTrackPosition(useTitleFallback: Boolean = false): Pair<Int, Int>? {
    val filename = displayName.ifBlank { if (useTitleFallback) title else "" }.substringBeforeLast('.')
    val numbered = Regex("^(?:(?:cd|disc|disk|disco)\\s*(\\d{1,3})[ ._–-]+)?(?:(?:track|faixa)[ ._–-]*)?(\\d{1,3})(?:[ ._–-]+|$)", RegexOption.IGNORE_CASE)
        .find(filename) ?: return null
    val fileDisc = numbered.groupValues[1].toIntOrNull() ?: 0
    val fileNumber = numbered.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
    return fileDisc to fileNumber
}
