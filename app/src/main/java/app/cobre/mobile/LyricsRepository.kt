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

data class LyricLine(val timeMs: Long?, val text: String)
data class TrackLyrics(val lines: List<LyricLine>, val source: String, val instrumental: Boolean = false) {
    val synchronized: Boolean get() = lines.any { it.timeMs != null }
    fun activeLine(positionMs: Long): Int = lines.indexOfLast { it.timeMs != null && it.timeMs <= positionMs }
}

/** Letra do arquivo, do Desktop ou do LRCLIB, nesta ordem; com tempo ganha de sem tempo. */
class LyricsRepository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("cobre-mobile-lyrics", Context.MODE_PRIVATE)

    suspend fun load(track: Track): TrackLyrics? = withContext(Dispatchers.IO) {
        var local: Pair<String, String>? = null
        suspend fun offer(source: String, read: suspend () -> String?): Boolean {
            if (local?.let { LyricsMatch.isSynced(it.first) } == true) return true
            val text = try { read() } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
            if (!text.isNullOrBlank() && (local == null || LyricsMatch.isSynced(text))) local = text to source
            return local?.let { LyricsMatch.isSynced(it.first) } == true
        }
        val ready = offer("Arquivo local") { readSiblingLyrics(track) } ||
            offer("Tags do arquivo") { EmbeddedLyrics.read(app, track) } ||
            offer("Computador") { fromDesktop(track) }
        val own = local
        if (ready && own != null) return@withContext parse(own.first, own.second)
        val online = online(track)
        if (own == null) return@withContext online?.let { parse(it, "LRCLIB") }
        if (online != null && LyricsMatch.isSynced(online) && LyricsMatch.sameText(own.first, online)) parse(online, "LRCLIB")
        else parse(own.first, own.second)
    }

    private fun online(track: Track): String? {
        val key = digest("lrclib-v3|${LyricsMatch.plain(track.artist)}|${LyricsMatch.plain(track.title)}|${LyricsMatch.plain(track.album)}|${track.durationMs / 1_000}")
        val cached = prefs.getString(key, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val saved = cached?.optString("lyrics").orEmpty()
        val age = System.currentTimeMillis() - (cached?.optLong("time") ?: 0L)
        // O LRCLIB cresce todo dia: volta a procurar o que faltava ou só tinha texto.
        val valid = when {
            cached == null -> false
            cached.optBoolean("missing") -> age < NEGATIVE_CACHE_TTL_MS
            LyricsMatch.isSynced(saved) || saved == INSTRUMENTAL -> true
            else -> age < CACHE_TTL_MS
        }
        if (valid) return saved.takeIf(String::isNotBlank)
        // Timeout, 429 e erro do servidor não viram "sem letra", nem apagam a que já estava salva.
        val result = try { fetch(track) } catch (_: Exception) { return saved.takeIf(String::isNotBlank) }
        val record = JSONObject().put("time", System.currentTimeMillis())
        val text = result ?: saved.takeIf(String::isNotBlank)
        if (text == null) record.put("missing", true) else record.put("lyrics", text)
        prefs.edit().putString(key, record.toString()).apply()
        return text
    }

    /** O computador lê o .lrc, as tags do arquivo e a letra escolhida nele. */
    private fun fromDesktop(track: Track): String? {
        val stream = track.sourceUri ?: track.uri
        val id = stream.desktopStreamId() ?: return null
        val account = CobreIdRepository(app)
        val token = account.currentDesktopGrantToken()?.takeIf(String::isNotBlank) ?: return null
        val host = stream.host ?: return null
        if (stream.scheme != "http" || stream.path?.startsWith("/v1/tracks/") != true || !DesktopEndpoint.isAllowedHost(host) ||
            track.desktopHostId == null || track.desktopHostId != account.desktopHostId()) return null
        val address = stream.buildUpon().path("/v1/tracks/$id/lyrics").clearQuery().fragment(null).build()
        val connection = (URL(address.toString()).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3_000
            readTimeout = 26_000 // o computador pode estar consultando o LRCLIB
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("Authorization", "Bearer $token")
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK || connection.contentLengthLong > MAX_RESPONSE_BYTES) null
            else JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }).optString("text")
        } finally { connection.disconnect() }
    }

    private fun readSiblingLyrics(track: Track): String? {
        if (track.uri.scheme != "file") return null
        val audio = track.uri.path?.let(::File) ?: return null
        val base = audio.name.substringBeforeLast('.', audio.name)
        val texts = listOf("lrc", "txt").mapNotNull { extension ->
            val file = File(audio.parentFile, "$base.$extension")
            if (file.isFile && file.length() in 1..MAX_LOCAL_LYRICS_BYTES) runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf(String::isNotBlank) else null
        }
        return texts.firstOrNull(LyricsMatch::isSynced) ?: texts.firstOrNull()
    }

    private fun fetch(track: Track): String? {
        if (track.title.isBlank() || track.artist.isBlank()) return null
        val deadline = System.currentTimeMillis() + LOOKUP_BUDGET_MS
        val seconds = track.durationMs / 1_000.0
        val cleanTitle = LyricsMatch.cleanTitle(track.title)
        val mainArtist = LyricsMatch.primaryArtist(track.artist)
        val exact = linkedMapOf("artist_name" to track.artist, "track_name" to track.title)
        if (track.album.isNotBlank()) exact["album_name"] = track.album
        val rounded = kotlin.math.round(seconds).toLong()
        if (rounded in 1..3_600) exact["duration"] = rounded.toString()
        val found = mutableListOf<JSONObject>()
        // A busca não prende ao álbum: a mesma gravação costuma estar cadastrada pela coletânea ou pelo single.
        for (address in listOf("get?" + query(exact), "search?" + query(mapOf("track_name" to cleanTitle, "artist_name" to mainArtist)),
            "search?" + query(mapOf("q" to "$cleanTitle $mainArtist")))) {
            // Uma consulta que falha não esconde o que as anteriores acharam.
            val answer = try { requestJson("https://lrclib.net/api/$address", deadline) } catch (error: IOException) { if (found.isEmpty()) throw error else break }
            when (answer) {
                is JSONObject -> found += answer
                is JSONArray -> for (i in 0 until answer.length()) answer.optJSONObject(i)?.let(found::add)
            }
            val best = LyricsMatch.select(found, track.artist, track.title, track.album, seconds) ?: continue
            if (best.optBoolean("instrumental") || LyricsMatch.usableSync(best, seconds)) return (if (best.optBoolean("instrumental")) INSTRUMENTAL else LyricsMatch.textOf(best, seconds))
        }
        return LyricsMatch.select(found, track.artist, track.title, track.album, seconds)?.let { best -> (if (best.optBoolean("instrumental")) INSTRUMENTAL else LyricsMatch.textOf(best, seconds)) }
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

    private fun parse(text: String, source: String): TrackLyrics? {
        if (text == INSTRUMENTAL) return TrackLyrics(emptyList(), source, instrumental = true)
        return LyricsMatch.parse(text).map { (time, line) -> LyricLine(time, line) }.takeIf { it.isNotEmpty() }?.let { TrackLyrics(it, source) }
    }

    private fun query(values: Map<String, String>) = values.entries.joinToString("&") {
        "${URLEncoder.encode(it.key, Charsets.UTF_8.name())}=${URLEncoder.encode(it.value, Charsets.UTF_8.name())}"
    }

    private fun digest(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }

    private companion object {
        const val INSTRUMENTAL = "[Instrumental]"
        const val CACHE_TTL_MS = 7 * 24 * 60 * 60 * 1_000L
        const val NEGATIVE_CACHE_TTL_MS = 30 * 60 * 1_000L
        const val MAX_RESPONSE_BYTES = 1_000_000
        const val MAX_LOCAL_LYRICS_BYTES = 512_000L
        const val LOOKUP_BUDGET_MS = 24_000L
    }
}

