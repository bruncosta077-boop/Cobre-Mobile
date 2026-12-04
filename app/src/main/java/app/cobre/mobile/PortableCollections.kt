package app.cobre.mobile

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

internal data class PortableCollections(
    val favorites: List<Track>,
    val history: List<Track>,
    val playlists: List<SavedPlaylist>,
)

internal const val PORTABLE_TRACK_AUTHORITY = "app.cobre.mobile.backup"

private fun String.shortHash(): String = MessageDigest.getInstance("SHA-256").digest(toByteArray())
    .take(16).joinToString("") { "%02x".format(it) }

internal fun Track.portableLocalKey() = listOf(title, artist, albumArtist, album,
    discNumber.coerceAtLeast(1).toString(), trackNumber.toString()).joinToString("\u0000") {
    it.trim().lowercase(Locale.ROOT)
}

internal fun PortableCollections.json(): JSONObject {
    fun tracks(values: List<Track>) = JSONArray(values.mapNotNull { track ->
        val source = track.sourceUri ?: track.uri
        val host = track.desktopHostId
        val remote = source.desktopStreamId()?.takeIf { !host.isNullOrBlank() }
        if (remote == null && source.scheme != "content") return@mapNotNull null
        JSONObject().put("title", track.title.take(512)).put("artist", track.artist.take(512))
            .put("albumArtist", track.albumArtist.take(512)).put("album", track.album.take(512))
            .put("track", track.trackNumber).put("disc", track.discNumber)
            .put("durationMs", track.durationMs).put("year", track.year).apply {
                if (remote != null) {
                    put("source", source.trackAddress())
                    put("host", host)
                    put("edition", track.albumEditionId)
                }
            }
    })
    return JSONObject().put("favorites", tracks(favorites)).put("history", tracks(history))
        .put("playlists", JSONArray(playlists.map { JSONObject().put("name", it.name).put("tracks", tracks(it.tracks)) }))
}

internal fun readPortableCollections(value: JSONObject): PortableCollections {
    fun tracks(items: JSONArray, max: Int): List<Track> {
        require(items.length() <= max) { "O backup contém faixas demais." }
        return List(items.length()) { index ->
            val row = items.getJSONObject(index)
            val source = row.optString("source").takeIf(String::isNotBlank)?.let(Uri::parse)
            val host = row.optString("host").takeIf(String::isNotBlank)
            val remoteId = source?.desktopStreamId()
            require(source == null || (remoteId != null && host != null &&
                host.length <= 128 && host.none(Char::isISOControl))) { "A origem de uma faixa do backup é inválida." }
            val track = Track(
                id = remoteId?.let { -it.toLong() - 1 } ?: -1L,
                uri = source ?: Uri.EMPTY,
                title = row.getString("title").take(512), artist = row.getString("artist").take(512),
                albumArtist = row.getString("albumArtist").take(512), album = row.getString("album").take(512),
                trackNumber = row.optInt("track").coerceIn(0, 99999), discNumber = row.optInt("disc").coerceIn(0, 9999),
                durationMs = row.optLong("durationMs").coerceAtLeast(0), year = row.optInt("year").coerceIn(0, 9999),
                desktopHostId = host, albumEditionId = row.optString("edition").takeIf(catalogEditionId::matches),
            )
            if (source != null) track else track.copy(uri = Uri.Builder().scheme("content").authority(PORTABLE_TRACK_AUTHORITY)
                .appendPath((track.portableLocalKey() + "\u0000" + track.durationMs).shortHash()).build())
        }
    }
    val playlists = value.getJSONArray("playlists")
    require(playlists.length() <= 1000) { "O backup contém playlists demais." }
    return PortableCollections(
        tracks(value.getJSONArray("favorites"), 20_000), tracks(value.getJSONArray("history"), 200),
        List(playlists.length()) { index ->
            val row = playlists.getJSONObject(index)
            val name = row.getString("name").trim()
            require(name.isNotBlank() && name.length <= 60 && name.none(Char::isISOControl)) { "Nome de playlist inválido no backup." }
            SavedPlaylist(name, tracks(row.getJSONArray("tracks"), 20_000))
        },
    )
}
