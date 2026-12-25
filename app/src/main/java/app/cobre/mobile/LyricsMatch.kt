package app.cobre.mobile

import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.abs

/** Escolha da letra no LRCLIB. A mesma lógica existe em track-ids.js no Desktop; mude os três apps juntos. */
internal object LyricsMatch {
    private const val EDITION = "(?:\\d{4}\\s+)?(?:digital(?:ly)?\\s+)?(?:re-?master(?:ed|izad[oa])?(?:\\s+(?:version|edition|\\d{4}))?|radio edit|" +
        "single version|album version|deluxe(?: edition| version)?|bonus track|faixa b[oô]nus|mono|stereo|explicit|clean)(?:\\s+\\d{4})?"
    private val bracketed = Regex("\\s*[(\\[][^\\])]*\\b(?:$EDITION)\\b[^\\])]*[\\])]", RegexOption.IGNORE_CASE)
    private val trailing = Regex("\\s+[-–—]\\s+(?:$EDITION)\\s*$", RegexOption.IGNORE_CASE)
    private val featured = Regex("\\s*[(\\[]\\s*(?:feat(?:uring)?|ft|part(?:icipação)?)\\b\\.?[^\\])]*[\\])]|\\s+(?:feat(?:uring)?|ft)\\b\\.?\\s+.*$", RegexOption.IGNORE_CASE)
    private val artistBreak = Regex("\\s*(?:;|/|,|&|\\+|\\bfeat(?:uring)?\\b\\.?|\\bft\\b\\.?|\\bvs\\b\\.?|\\s[xe]\\s|\\band\\b)\\s*", RegexOption.IGNORE_CASE)
    private val primaryBreak = Regex("\\s*(?:;|\\s/\\s|\\bfeat(?:uring)?\\b\\.?|\\bft\\b\\.?)\\s*", RegexOption.IGNORE_CASE)
    // Gravações diferentes: a letra pode ser outra e o tempo com certeza é.
    private val versions = listOf("live|ao vivo|en vivo|unplugged", "acoustic|acustic[oa]", "remix|rmx|club mix|extended", "demo",
        "karaoke|instrumental|playback", "sped up|slowed|nightcore").map { Regex("\\b(?:$it)\\b") }
    private val marks = Regex("\\p{Mn}+")
    private val symbols = Regex("[^\\p{L}\\p{N}]+")
    private val times = Regex("\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]|<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>")
    private val stamp = Regex("\\[(\\d{1,3}):([0-5]\\d)(?:[.:](\\d{1,3}))?]")
    private val offsetTag = Regex("^\\s*\\[offset:\\s*([+-]?\\d{1,6})\\s*]", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val headerTag = Regex("^\\s*\\[[a-z#]+:.*", RegexOption.IGNORE_CASE)
    private const val SYNC_TOLERANCE = 6.0
    private const val MAX_LINES = 2_000

    fun cleanTitle(value: String): String = value.replace(featured, "").replace(bracketed, "").replace(trailing, "")
        .replace(Regex("\\s+"), " ").trim().ifEmpty { value.trim() }

    fun primaryArtist(value: String): String = value.split(primaryBreak, 2).first().trim().ifEmpty { value.trim() }

    fun plain(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD).replace(marks, "").lowercase()
        .replace(symbols, " ").trim()

    private fun overlap(left: String, right: String): Double {
        val a = left.split(' ').filter(String::isNotEmpty).toSet()
        val b = right.split(' ').filter(String::isNotEmpty).toSet()
        return if (a.isEmpty() || b.isEmpty()) 0.0 else 2.0 * a.intersect(b).size / (a.size + b.size)
    }

    fun titleSimilarity(left: String, right: String) = overlap(plain(cleanTitle(left)), plain(cleanTitle(right)))

    fun artistSimilarity(left: String, right: String): Double {
        val direct = overlap(plain(left), plain(right))
        if (direct >= .9) return direct
        val a = left.split(artistBreak).map(::plain).filter(String::isNotEmpty)
        val b = right.split(artistBreak).map(::plain).filter(String::isNotEmpty)
        val shared = a.isNotEmpty() && b.isNotEmpty() && (a[0] == b[0] || plain(right) in a || plain(left) in b)
        return if (shared) maxOf(direct, .9) else direct
    }

    private fun versionOf(value: String) = plain(value).let { text -> versions.map { it.containsMatchIn(text) } }

    /** optString devolve o texto "null" para campos nulos do LRCLIB. */
    private fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name)

    private fun gap(record: JSONObject, seconds: Double): Double? {
        val found = record.optDouble("duration", -1.0)
        return if (seconds > 0 && found > 0) abs(found - seconds) else null
    }

    fun usableSync(record: JSONObject, seconds: Double) =
        record.text("syncedLyrics").isNotBlank() && (gap(record, seconds) ?: 0.0) <= SYNC_TOLERANCE

    fun score(record: JSONObject, artist: String, title: String, album: String, seconds: Double): Double {
        val foundTitle = record.text("trackName")
        val foundAlbum = record.text("albumName")
        val titleScore = titleSimilarity(title, foundTitle)
        val artistScore = artistSimilarity(artist, record.text("artistName"))
        if (titleScore < .55 || artistScore < .40) return 0.0
        var score = titleScore * .58 + artistScore * .34
        if (plain(album).isNotEmpty()) score += if (plain(foundAlbum).isNotEmpty()) titleSimilarity(album, foundAlbum) * .05 else .025
        gap(record, seconds)?.let { score += when { it <= 2 -> .06; it <= SYNC_TOLERANCE -> .04; it <= 15 -> 0.0; it <= 45 -> -.06; else -> -.16 } }
        if (versionOf("$title $album") != versionOf("$foundTitle $foundAlbum") && versionOf(title) != versionOf(foundTitle)) score -= .12
        if (usableSync(record, seconds)) score += .06
        return maxOf(0.0, score)
    }

    fun select(records: List<JSONObject>, artist: String, title: String, album: String, seconds: Double): JSONObject? =
        records.take(60).filter { it.optBoolean("instrumental") || it.text("syncedLyrics").isNotBlank() || it.text("plainLyrics").isNotBlank() }
            .map { it to score(it, artist, title, album, seconds) }.filter { it.second >= .72 }.maxByOrNull { it.second }?.first

    /** Letra de um registro, sem os tempos quando eles são de outra gravação. */
    fun textOf(record: JSONObject, seconds: Double): String? = when {
        record.optBoolean("instrumental") -> null
        usableSync(record, seconds) -> record.text("syncedLyrics")
        else -> record.text("plainLyrics").ifBlank { withoutTimes(record.text("syncedLyrics")) }.takeIf(String::isNotBlank)
    }

    fun isSynced(text: String) = stamp.findAll(text).take(2).count() == 2

    private fun withoutTimes(text: String) = text.replace(times, "").lines().joinToString("\n") { it.trim() }.trim()

    /** As duas letras são da mesma música? Evita trocar o texto do usuário pelo de outra. */
    fun sameText(left: String, right: String): Boolean {
        fun words(text: String) = plain(withoutTimes(text)).split(' ').filter { it.length > 2 }.toSet()
        val a = words(left)
        val b = words(right)
        return a.isNotEmpty() && b.isNotEmpty() && a.intersect(b).size.toDouble() / minOf(a.size, b.size) >= .6
    }

    /** Linhas com o tempo em milissegundos, ou sem tempo quando o texto não é sincronizado. */
    fun parse(text: String): List<Pair<Long?, String>> {
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val timed = mutableListOf<Pair<Long?, String>>()
        val untimed = mutableListOf<Pair<Long?, String>>()
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val content = raw.replace(times, "").replace(Regex("\\s+"), " ").trim()
            val found = stamp.findAll(raw).toList()
            if (content.isEmpty() || timed.size + untimed.size >= MAX_LINES) continue
            if (found.isEmpty()) {
                if (!headerTag.matches(raw)) untimed += null to content
                continue
            }
            for (match in found) {
                val (minutes, seconds, fraction) = match.destructured
                val millis = fraction.padEnd(3, '0').toLong()
                timed += maxOf(0L, (minutes.toLong() * 60 + seconds.toLong()) * 1_000 + millis - offset) to content
            }
        }
        return when {
            timed.size >= 2 -> timed.sortedBy { it.first }.take(MAX_LINES)
            untimed.isNotEmpty() -> untimed
            else -> timed.map { null to it.second }
        }
    }
}
