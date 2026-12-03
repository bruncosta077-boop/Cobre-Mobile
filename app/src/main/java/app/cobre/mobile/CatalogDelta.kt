package app.cobre.mobile

import org.json.JSONArray
import org.json.JSONObject

internal data class CatalogPlaylistRows(val rows: JSONArray?, val limited: Boolean) {
    constructor(payload: JSONObject) : this(payload.optJSONArray("playlists"), payload.optBoolean("playlistsLimited"))

    fun updatedBy(delta: JSONObject): CatalogPlaylistRows {
        if (!delta.has("playlists")) return this
        return CatalogPlaylistRows(delta.getJSONArray("playlists"), delta.getBoolean("playlistsLimited"))
    }
}

internal fun <T> applyCatalogDelta(
    payload: JSONObject,
    expectedBase: String,
    previous: List<T>,
    trackId: (T) -> Int,
    parseTrack: (JSONObject) -> T?,
): List<T> {
    require(payload.getString("base") == expectedBase)
    val removed = payload.getJSONArray("removedTrackIds")
    val rows = payload.getJSONArray("tracks")
    if (removed.length() == 0 && rows.length() == 0 && !payload.has("trackOrder")) return previous
    val tracks = previous.associateByTo(LinkedHashMap(), trackId)
    require(tracks.size == previous.size)
    for (i in 0 until removed.length()) {
        val id = removed.getInt(i)
        require(tracks.remove(id) != null)
    }
    val seen = HashSet<Int>()
    for (i in 0 until rows.length()) {
        val track = requireNotNull(parseTrack(rows.getJSONObject(i)))
        val id = trackId(track)
        require(seen.add(id))
        tracks[id] = track
    }
    if (!payload.has("trackOrder")) return tracks.values.toList()
    val order = payload.getJSONArray("trackOrder")
    require(order.length() == tracks.size)
    return List(order.length()) { i ->
        requireNotNull(tracks.remove(order.getInt(i)))
    }
}
