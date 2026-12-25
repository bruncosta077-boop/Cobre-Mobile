@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package app.cobre.mobile

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import org.json.JSONArray
import org.json.JSONObject

internal data class SavedPlayback(
    val tracks: List<Track>, val currentIndex: Int, val positionMs: Long,
    val shuffleEnabled: Boolean, val repeatMode: Int,
)

/** Fila, faixa e posição guardadas: usadas pela tela, pelo widget, pelo carro e pelo botão do fone. */
internal object PlaybackMemory {
    const val KEY_QUEUE = "saved_queue"
    const val KEY_POSITION = "saved_position"
    private const val MAX_QUEUE = 2_000

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("cobre-playback-state", Context.MODE_PRIVATE)

    fun exists(context: Context): Boolean = read(context) != null

    fun read(context: Context): SavedPlayback? = runCatching {
        val saved = prefs(context)
        val json = saved.getString(KEY_QUEUE, null)?.let(::JSONObject) ?: return null
        val items = json.optJSONArray("tracks") ?: return null
        if (items.length() > MAX_QUEUE) return null
        val tracks = buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val uri = Uri.parse(item.optString("uri"))
                if (uri.scheme !in setOf("content", "file", "http", "https")) continue
                add(Track(
                    id = item.optLong("id", uri.toString().hashCode().toLong()), uri = uri,
                    title = item.optString("title", "Faixa"), artist = item.optString("artist", "Artista desconhecido"),
                    albumArtist = item.optString("albumArtist", item.optString("artist", "Artista desconhecido")),
                    album = item.optString("album", "Sem álbum"), trackNumber = item.optInt("trackNumber"),
                    discNumber = item.optInt("discNumber"), durationMs = item.optLong("durationMs"), year = item.optInt("year"),
                    sourceUri = item.optString("sourceUri").takeIf(String::isNotBlank)?.let(Uri::parse),
                    desktopHostId = item.optString("desktopHostId").takeIf(String::isNotBlank),
                    albumEditionId = item.optString("albumEditionId").takeIf(catalogEditionId::matches),
                    folderKey = item.optString("folderKey").takeIf(String::isNotBlank),
                ))
            }
        }
        if (tracks.isEmpty()) return null
        SavedPlayback(
            tracks = tracks,
            currentIndex = json.optInt("currentIndex").coerceIn(0, tracks.lastIndex),
            positionMs = saved.getLong(KEY_POSITION, json.optLong("positionMs")).coerceAtLeast(0),
            shuffleEnabled = json.optBoolean("shuffleEnabled"),
            repeatMode = json.optInt("repeatMode").takeIf { it in Player.REPEAT_MODE_OFF..Player.REPEAT_MODE_ALL } ?: Player.REPEAT_MODE_OFF,
        )
    }.getOrNull()

    fun encode(playback: SavedPlayback): String {
        val tracks = JSONArray().apply {
            playback.tracks.take(MAX_QUEUE).forEach { track ->
                put(JSONObject().apply {
                    put("id", track.id); put("uri", track.uri.toString()); put("title", track.title)
                    put("artist", track.artist); put("albumArtist", track.albumArtist); put("album", track.album)
                    put("trackNumber", track.trackNumber); put("discNumber", track.discNumber)
                    put("durationMs", track.durationMs); put("year", track.year)
                    put("sourceUri", track.sourceUri?.trackAddress()); put("desktopHostId", track.desktopHostId)
                    put("albumEditionId", track.albumEditionId); put("folderKey", track.folderKey)
                })
            }
        }
        return JSONObject().apply {
            put("tracks", tracks); put("currentIndex", playback.currentIndex)
            put("positionMs", playback.positionMs); put("shuffleEnabled", playback.shuffleEnabled); put("repeatMode", playback.repeatMode)
        }.toString()
    }

    fun save(context: Context, playback: SavedPlayback) {
        prefs(context).edit().putString(KEY_QUEUE, encode(playback)).putLong(KEY_POSITION, playback.positionMs).apply()
    }
}

/** Reconstrói a faixa a partir do item do player. */
internal fun MediaItem.toTrack(): Track {
    val m = mediaMetadata
    val uri = localConfiguration?.uri ?: Uri.EMPTY
    return Track(mediaId.toLongOrNull() ?: uri.toString().hashCode().toLong(), uri,
        m.title?.toString() ?: "Faixa", m.artist?.toString() ?: "Artista desconhecido",
        m.albumArtist?.toString() ?: m.artist?.toString() ?: "Artista desconhecido",
        m.albumTitle?.toString() ?: "Sem álbum", m.trackNumber ?: 0, m.discNumber ?: 0,
        m.extras?.getLong("app.cobre.track.duration") ?: 0, m.recordingYear ?: 0,
        sourceUri = m.extras?.getString("app.cobre.track.origin")?.let(Uri::parse),
        desktopHostId = m.extras?.getString(HANDOFF_HOST),
        albumEditionId = m.extras?.getString("app.cobre.track.edition"),
        folderKey = m.extras?.getString("app.cobre.track.folder"))
}
