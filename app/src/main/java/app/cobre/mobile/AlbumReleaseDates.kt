package app.cobre.mobile

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

internal data class ReleaseDateLookup(val date: String?)

internal fun albumIdentity(value: String): String =
    Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").filter(Char::isLetterOrDigit)

internal fun validAlbumDate(date: String): String? = when (date.length) {
    4 -> date.takeIf { it.toIntOrNull() in 1..9999 && it.all(Char::isDigit) }
    7 -> runCatching { YearMonth.parse(date).toString() }.getOrNull()
    10 -> runCatching { LocalDate.parse(date).toString() }.getOrNull()
    else -> null
}

internal fun confirmedAlbumDate(rows: JSONArray, artist: String, title: String): String? {
    val artistKey = albumIdentity(artist)
    val titleKey = albumIdentity(title)
    if (artistKey.isBlank() || titleKey.isBlank()) return null
    val dates = buildList {
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            if (albumIdentity(row.optString("title")) != titleKey) continue
            val credit = row.optJSONArray("artist-credit") ?: continue
            if (albumIdentity(creditedReleaseArtist(credit)) != artistKey) continue
            add(validAlbumDate(row.optString("first-release-date")) ?: return null)
        }
    }.distinct()
    val year = dates.map { it.take(4) }.distinct().singleOrNull() ?: return null
    return dates.singleOrNull() ?: year
}

private fun creditedReleaseArtist(rows: JSONArray): String = buildString {
    for (i in 0 until rows.length()) {
        val credit = rows.optJSONObject(i) ?: continue
        append(credit.optString("name").ifBlank { credit.optJSONObject("artist")?.optString("name").orEmpty() })
        append(credit.optString("joinphrase"))
    }
}

internal class AlbumReleaseDates(context: Context, private val source: AlbumInfoRepository = AlbumInfoRepository()) {
    private val prefs = context.applicationContext.getSharedPreferences("cobre-release-dates", Context.MODE_PRIVATE)

    suspend fun resolve(albums: List<Album>, publish: suspend (List<Album>) -> Unit) {
        val candidates = withContext(Dispatchers.Default) {
            albums.filter { it.year <= 0 && albumIdentity(it.artist).isNotBlank() && albumIdentity(it.title).isNotBlank() }
                .distinctBy(::key)
        }
        if (candidates.isEmpty()) { publish(albums); return }
        val dates = withContext(Dispatchers.IO) {
            candidates.mapNotNull { album ->
                val id = key(album)
                prefs.getString(id, null)?.let(::validAlbumDate)?.let { id to it }
            }.toMap(mutableMapOf())
        }
        suspend fun send() {
            val updated = withContext(Dispatchers.Default) {
                albums.map { album ->
                    if (album.year > 0) album else dates[key(album)]?.let {
                        album.copy(year = it.take(4).toInt(), releaseDate = it)
                    } ?: album
                }
            }
            publish(updated)
        }
        send()
        val now = System.currentTimeMillis()
        val unknown = withContext(Dispatchers.IO) {
            candidates.filter {
                val id = key(it)
                id !in dates && now - prefs.getLong("checked:$id", 0L) >= TimeUnit.DAYS.toMillis(7)
            }
        }
        var unsent = 0
        var unwritten = 0
        var updates = prefs.edit()
        try {
            for (album in unknown) {
                coroutineContext.ensureActive()
                val result = try { source.findOriginalReleaseDate(album) } catch (_: IOException) { null }
                    ?: break
                val id = key(album)
                if (result.date != null) {
                    dates[id] = result.date
                    updates.putString(id, result.date)
                    unsent++
                } else updates.putLong("checked:$id", now)
                if (++unwritten == 8) {
                    updates.apply()
                    updates = prefs.edit()
                    unwritten = 0
                }
                if (unsent >= 4 || unsent == 1 && dates.size == 1) {
                    send()
                    unsent = 0
                }
            }
            if (unsent > 0) send()
        } finally {
            if (unwritten > 0) updates.apply()
        }
    }

    internal fun cachedDate(album: Album) = prefs.getString(key(album), null)?.let(::validAlbumDate)

    private fun key(album: Album): String = albumIdentity(album.artist) + ":" + albumIdentity(album.title)
}
