package app.cobre.mobile

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer

data class LyricLine(val timeMs: Long?, val text: String)
data class TrackLyrics(val lines: List<LyricLine>, val source: String, val instrumental: Boolean = false) {
    val synchronized: Boolean get() = lines.any { it.timeMs != null }
    fun activeLine(positionMs: Long): Int = lines.indexOfLast { it.timeMs != null && it.timeMs <= positionMs }
}

class LyricsRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("cobre-mobile-lyrics", Context.MODE_PRIVATE)

    suspend fun load(track: Track): TrackLyrics? = withContext(Dispatchers.IO) {
        readSiblingLyrics(track)?.let { return@withContext parse(it, "Arquivo local") }
        val key = digest("lrclib-v2|${norm(track.artist)}|${norm(track.title)}|${norm(track.album)}|${track.durationMs / 1_000}")
        val cached = prefs.getString(key, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val cacheTtl = if (cached?.optBoolean("missing") == true) NEGATIVE_CACHE_TTL_MS else CACHE_TTL_MS
        if (cached != null && System.currentTimeMillis() - cached.optLong("time") < cacheTtl) {
            if (cached.optBoolean("missing")) return@withContext null
            return@withContext parse(cached.optString("lyrics"), cached.optString("source", "LRCLIB"))
        }

        // Do not turn a timeout, 429, or server error into a cached "no lyrics".
        val result = try {
            fetch(track)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return@withContext null
        }
        val record = JSONObject().put("time", System.currentTimeMillis())
        if (result == null) {
            record.put("missing", true)
            prefs.edit().putString(key, record.toString()).apply()
            return@withContext null
        }
        record.put("lyrics", result.first).put("source", "LRCLIB")
        prefs.edit().putString(key, record.toString()).apply()
        parse(result.first, "LRCLIB")
    }

    private fun readSiblingLyrics(track: Track): String? {
        if (track.uri.scheme != "file") return null
        val audio = track.uri.path?.let(::File) ?: return null
        val base = audio.name.substringBeforeLast('.', audio.name)
        for (extension in listOf("lrc", "txt")) {
            val file = File(audio.parentFile, "$base.$extension")
            if (file.isFile && file.length() in 1..MAX_LOCAL_LYRICS_BYTES) {
                return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf(String::isNotBlank)
            }
        }
        return null
    }

    private fun fetch(track: Track): Pair<String, Boolean>? {
        if (track.title.isBlank() || track.artist.isBlank()) return null
        val deadline = System.currentTimeMillis() + LOOKUP_BUDGET_MS
        val params = linkedMapOf("artist_name" to track.artist, "track_name" to track.title)
        if (track.album.isNotBlank()) params["album_name"] = track.album
        if (track.durationMs > 0) params["duration"] = ((track.durationMs + 500) / 1_000).toString()
        val direct = requestJson("https://lrclib.net/api/get?${query(params)}", deadline) as? JSONObject
        selectLyricsRecord(listOfNotNull(direct), track)?.let { return bestLyrics(it) }

        val structured = requestJson("https://lrclib.net/api/search?${query(mapOf(
            "artist_name" to track.artist, "track_name" to track.title, "album_name" to track.album
        ))}", deadline) as? JSONArray
        structured?.let { selectLyricsRecord((0 until it.length()).mapNotNull(it::optJSONObject), track)?.let { chosen -> return bestLyrics(chosen) } }

        val broad = requestJson("https://lrclib.net/api/search?${query(mapOf(
            "q" to listOf(track.title, track.artist, track.album).filter(String::isNotBlank).joinToString(" ")
        ))}", deadline) as? JSONArray ?: return null
        val chosen = selectLyricsRecord((0 until broad.length()).mapNotNull(broad::optJSONObject), track) ?: return null
        return bestLyrics(chosen)
    }

    private fun bestLyrics(json: JSONObject): Pair<String, Boolean>? {
        if (json.optBoolean("instrumental")) return "[Instrumental]" to true
        val text = json.optString("syncedLyrics").takeIf(String::isNotBlank)
            ?: json.optString("plainLyrics").takeIf(String::isNotBlank)
        return text?.let { it to false }
    }

    private fun requestJson(address: String, deadline: Long): Any? {
        repeat(2) { attempt ->
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) throw IOException("Busca LRCLIB excedeu o tempo limite")
            val connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = minOf(6_000L, remaining).toInt()
                readTimeout = minOf(10_000L, remaining).toInt()
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "CobreMobile/${BuildConfig.VERSION_NAME} (https://github.com/bruncosta077-boop/Cobre-Mobile)")
            }
            try {
                val code = connection.responseCode
                if (code == 429 && attempt == 0) {
                    val retrySeconds = connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 3) ?: 1L
                    Thread.sleep(minOf(retrySeconds * 1_000, (deadline - System.currentTimeMillis()).coerceAtLeast(0)))
                    return@repeat
                }
                if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
                if (code != HttpURLConnection.HTTP_OK) throw IOException("LRCLIB HTTP $code")
                val body = connection.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8_192)
                    var total = 0
                    while (true) {
                        val remaining = deadline - System.currentTimeMillis()
                        if (remaining <= 0) throw IOException("Busca LRCLIB excedeu o tempo limite")
                        connection.readTimeout = minOf(10_000L, remaining).toInt()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_RESPONSE_BYTES) throw IOException("Resposta LRCLIB excede o limite")
                        out.write(buffer, 0, count)
                    }
                    out.toString(Charsets.UTF_8.name())
                }
                return if (body.trimStart().startsWith("[")) JSONArray(body) else JSONObject(body)
            } finally { connection.disconnect() }
        }
        throw IOException("LRCLIB continua limitando a busca")
    }

    private fun selectLyricsRecord(records: List<JSONObject>, track: Track): JSONObject? {
        val expectedDuration = track.durationMs / 1_000.0
        return records.asSequence().take(20).mapNotNull { record ->
            if (!record.optBoolean("instrumental") && record.optString("syncedLyrics").isBlank() && record.optString("plainLyrics").isBlank()) return@mapNotNull null
            val title = tokenSimilarity(track.title, record.optString("trackName"))
            val artist = tokenSimilarity(track.artist, record.optString("artistName"))
            if (title < .55 || artist < .40) return@mapNotNull null
            var score = title * .58 + artist * .34
            if (track.album.isNotBlank() && record.optString("albumName").isNotBlank()) score += tokenSimilarity(track.album, record.optString("albumName")) * .08
            else if (track.album.isNotBlank()) score += .04
            val duration = record.optDouble("duration", -1.0)
            if (expectedDuration > 0 && duration > 0) {
                val difference = kotlin.math.abs(duration - expectedDuration)
                score += when { difference <= 3 -> .04; difference <= 12 -> .02; difference > 45 -> -.08; else -> 0.0 }
            }
            if (record.optString("syncedLyrics").isNotBlank()) score += .005
            record to score.coerceIn(0.0, 1.0)
        }.filter { it.second >= .72 }.maxByOrNull { it.second }?.first
    }

    private fun parse(text: String, source: String): TrackLyrics? {
        if (text == "[Instrumental]") return TrackLyrics(emptyList(), source, instrumental = true)
        val timed = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
        val lines = buildList {
            for (raw in text.lineSequence()) {
                val timestamps = timed.findAll(raw).toList()
                val content = raw.replace(timed, "").replace(Regex("\\[[a-z]{2,3}:[^]]*]", RegexOption.IGNORE_CASE), "").trim()
                if (content.isBlank()) continue
                if (timestamps.isEmpty()) {
                    add(LyricLine(null, content))
                    continue
                }
                for (match in timestamps) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: continue
                    val seconds = match.groupValues[2].toLongOrNull() ?: continue
                    if (seconds > 59) continue
                    val fraction = match.groupValues[3]
                    val millis = when (fraction.length) { 1 -> (fraction.toLongOrNull() ?: 0) * 100; 2 -> (fraction.toLongOrNull() ?: 0) * 10; else -> fraction.toLongOrNull() ?: 0 }
                    add(LyricLine((minutes * 60 + seconds) * 1_000 + millis.coerceIn(0, 999), content))
                }
            }
        }.sortedWith(compareBy({ it.timeMs ?: Long.MAX_VALUE }))
        return lines.takeIf { it.isNotEmpty() }?.let { TrackLyrics(it, source) }
    }

    private fun query(values: Map<String, String>) = values.entries.joinToString("&") {
        "${URLEncoder.encode(it.key, Charsets.UTF_8.name())}=${URLEncoder.encode(it.value, Charsets.UTF_8.name())}"
    }

    private fun normalizedTokens(value: String): List<String> = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFKD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("\\s*[\\[(][^\\])]*(?:remaster(?:ed)?|radio edit|single version|album version|deluxe edition)[^\\])]*[\\])]", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\b(feat(?:uring)?|ft)\\.?\\s+.*$", RegexOption.IGNORE_CASE), " ")
        .split(Regex("[^\\p{L}\\p{N}]+")).filter(String::isNotBlank)

    private fun norm(value: String) = normalizedTokens(value).joinToString(" ")

    private fun tokenSimilarity(left: String, right: String): Double {
        val a = normalizedTokens(left).toSet()
        val b = normalizedTokens(right).toSet()
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return 2.0 * a.intersect(b).size / (a.size + b.size)
    }

    private fun digest(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }

    private companion object {
        const val CACHE_TTL_MS = 12 * 60 * 60 * 1_000L
        const val NEGATIVE_CACHE_TTL_MS = 30 * 60 * 1_000L
        const val MAX_RESPONSE_BYTES = 1_000_000
        const val MAX_LOCAL_LYRICS_BYTES = 512_000L
        const val LOOKUP_BUDGET_MS = 24_000L
    }
}

