package app.cobre.mobile

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import java.security.MessageDigest
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal data class CollectionTrack(val id: Int, val title: String, val artist: String)
internal data class CollectionAlbum(val id: String, val title: String, val artist: String, val trackIds: List<Int>)
internal data class CollectionPlaylist(val id: String, val name: String, val trackIds: List<Int>, val version: Long = 0)
internal data class CollectionPlayback(val trackIds: List<Int>, val index: Int, val positionMs: Long) {
    fun json(): JSONObject = JSONObject().put("trackIds", JSONArray(trackIds)).put("index", index).put("positionMs", positionMs)
}

private fun JSONArray?.ids(): List<Int> = if (this == null) emptyList()
    else (0 until length()).mapNotNull { optInt(it, -1).takeIf { id -> id >= 0 } }

/** Local outbox and cached collection belong to one account, library and authorization. */
internal class SharedCollection(context: Context, identity: String) {
    private val key = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())
        .joinToString("") { "%02x".format(it) }
    private val prefs = context.getSharedPreferences("cobre-shared-collection", Context.MODE_PRIVATE)
    private val saved = runCatching { JSONObject(prefs.getString(key, "{}") ?: "{}") }.getOrElse { JSONObject() }
    private var serverState by mutableStateOf(saved.optJSONObject("state") ?: JSONObject())
    private var outgoing by mutableStateOf(saved.optJSONArray("outbox").let { rows ->
        if (rows == null) emptyList() else (0 until rows.length()).mapNotNull(rows::optJSONObject)
    })
    var pinned by mutableStateOf(saved.optJSONArray("pinned").let { rows ->
        if (rows == null) emptySet() else (0 until rows.length()).map(rows::getString).toSet()
    })
        private set
    private val syncGate = Mutex()
    var requested by mutableIntStateOf(0)
        private set
    var status by mutableStateOf("")
        private set

    private fun save() {
        prefs.edit().putString(key, JSONObject().put("state", serverState)
            .put("outbox", JSONArray(outgoing)).put("pinned", JSONArray(pinned)).toString()).apply()
    }

    val entries: List<JSONObject>
        get() {
            val rows = serverState.optJSONArray("entries")
            val view = LinkedHashMap<Pair<String, String>, JSONObject>()
            if (rows != null) for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                view[row.getString("kind") to row.getString("id")] = row
            }
            for (change in outgoing) {
                val at = change.getString("kind") to change.getString("id")
                val value = change.opt("value")
                if (value == JSONObject.NULL || value == false) view.remove(at)
                else view[at] = JSONObject().put("kind", at.first).put("id", at.second)
                    .put("value", value).put("version", change.optLong("base"))
            }
            return view.values.toList()
        }
    val playlists: List<CollectionPlaylist> get() = entries.filter { it.optString("kind") == "playlist" }.map {
        val value = it.getJSONObject("value")
        CollectionPlaylist(it.getString("id"), value.getString("name"), value.optJSONArray("trackIds").ids(), it.optLong("version"))
    }.let { rows ->
        val alphabetical = libraryCollator()
        rows.sortedWith(Comparator<CollectionPlaylist> { a, b -> alphabetical.compare(a.name, b.name) })
    }
    val recent: List<Int> get() = serverState.optJSONArray("recent").let { rows ->
        if (rows == null) emptyList() else (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.optInt("trackId") }
    }
    val playback: CollectionPlayback? get() = serverState.optJSONObject("playback")?.let {
        val ids = it.optJSONArray("trackIds").ids()
        val index = it.optInt("index", -1)
        if (index in ids.indices) CollectionPlayback(ids, index, it.optLong("positionMs")) else null
    }
    fun isPending(kind: String, id: String) = outgoing.any { it.optString("kind") == kind && it.optString("id") == id }
    fun favorite(kind: String, id: String) = entries.any { it.optString("kind") == kind && it.optString("id") == id }

    fun setFavorite(kind: String, id: String, enabled: Boolean) = enqueue(kind, id, 0, enabled)
    fun savePlaylist(existing: CollectionPlaylist?, name: String, ids: List<Int>): Boolean {
        if (name.isBlank() || name.length > 120 || ids.size > 1000) return false
        return enqueue("playlist", existing?.id ?: UUID.randomUUID().toString(), existing?.version ?: 0,
            JSONObject().put("name", name.trim()).put("trackIds", JSONArray(ids)))
    }
    fun deletePlaylist(playlist: CollectionPlaylist) = enqueue("playlist", playlist.id, playlist.version, JSONObject.NULL)
    fun clearOfflinePins() {
        pinned = emptySet()
        save()
    }

    private fun enqueue(kind: String, id: String, base: Long, value: Any): Boolean {
        if (isPending(kind, id) || outgoing.size >= 100) {
            status = "Aguarde a sincronização das alterações pendentes."
            return false
        }
        outgoing = outgoing + JSONObject().put("kind", kind).put("id", id).put("base", base)
            .put("op", UUID.randomUUID().toString()).put("value", value)
        status = "Alteração salva neste aparelho."
        save()
        requested++
        return true
    }

    suspend fun sync(send: suspend (JSONObject) -> JSONObject, report: CollectionPlayback? = null) {
        if (!syncGate.tryLock()) return
        try {
            var playback = report
            var note = ""
            do {
                val change = outgoing.firstOrNull()
                val request = JSONObject().put("revision", serverState.optLong("revision", -1))
                if (change != null) request.put("change", change)
                playback?.let { request.put("playback", it.json()) }
                val response = send(request)
                playback = null
                if (!response.has("revision")) error("O Server não retornou a coleção.")
                if (!response.has("entries")) response.put("entries", serverState.optJSONArray("entries") ?: JSONArray())
                serverState = response
                if (change != null) {
                    note = when (response.optString("result")) {
                        "applied" -> note
                        "conflict" -> "A playlist já foi alterada em outro aparelho. Abra a versão atual e reveja sua alteração."
                        "limit" -> "A coleção atingiu o limite. Remova um item antes de adicionar outro."
                        else -> error("O Server não confirmou a alteração.")
                    }
                    outgoing = outgoing.drop(1)
                }
                save()
            } while (outgoing.isNotEmpty())
            status = note
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            status = if (outgoing.isNotEmpty()) "Alterações pendentes · o Cobre tentará sincronizar ao reconectar."
                else error.message ?: "Coleção indisponível."
        } finally {
            syncGate.unlock()
        }
    }
}
