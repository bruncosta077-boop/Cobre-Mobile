package app.cobre.mobile

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

internal class LibraryEditSync(context: Context, identity: String) {
    private val prefs = context.applicationContext.getSharedPreferences("cobre-mobile-library-edits", Context.MODE_PRIVATE)
    private val key = digest(identity.toByteArray())
    private val gate = Mutex()
    var enabled by mutableStateOf(prefs.getBoolean("$key:enabled", false))
        private set
    var requested by mutableIntStateOf(0)
        private set
    var status by mutableStateOf(if (enabled) "Sincronização habilitada." else "")
        private set

    fun enable() {
        prefs.edit().putBoolean("$key:enabled", true).apply()
        enabled = true
        requested++
    }

    suspend fun sync(
        host: String, catalog: List<Track>, corrections: Map<String, TrackCorrection>,
        store: AlbumCorrections, artwork: CoverArtworkRepository,
        exchange: suspend (JSONObject) -> JSONObject,
    ) = gate.withLock {
        if (catalog.isEmpty()) return@withLock
        try {
            val (previous, changes) = withContext(Dispatchers.IO) {
                val priorData = runCatching { JSONObject(prefs.getString(key, "{}").orEmpty()) }.getOrDefault(JSONObject())
                val previous = priorData.keys().asSequence().associateWith(priorData::getString).toMutableMap()
                val changes = pendingChanges(host, catalog, corrections, store, artwork, previous)
                previous to changes
            }
            if (changes.isEmpty()) {
                status = "Correções compartilhadas em dia."
                return@withLock
            }
            status = "Compartilhando correções…"
            var revision = exchange(JSONObject().put("action", "revision")).getLong("revision")
            for (group in changes.groupBy { it.jpeg != null }.flatMap { (image, rows) -> rows.chunked(if (image) 1 else 120) }) {
                val chunk = withContext(Dispatchers.IO) {
                    group.mapNotNull { item ->
                        val imageFile = item.jpeg
                        if (imageFile == null) item else prepareCover(imageFile)?.let { image ->
                            item.copy(value = JSONObject().put("jpeg", Base64.encodeToString(image, Base64.NO_WRAP)))
                        }
                    }
                }
                if (chunk.isEmpty()) continue
                val body = JSONObject().put("action", "write").put("base", revision)
                    .put("changes", JSONArray(chunk.map { JSONObject().put("key", it.key).put("value", it.value ?: JSONObject.NULL) }))
                revision = exchange(body).getLong("revision")
                chunk.forEach { item ->
                    val hash = item.digest
                    if (hash == null) previous.remove(item.key) else previous[item.key] = hash
                }
                withContext(Dispatchers.IO) { check(prefs.edit().putString(key, JSONObject(previous).toString()).commit()) }
            }
            status = "Correções compartilhadas com o Desktop."
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            status = failure.message?.let { "Aguardando sincronização. $it" } ?: "Aguardando sincronização com o Server."
        }
    }

    private data class Pending(val key: String, val value: JSONObject?, val digest: String?, val jpeg: File? = null)

    private fun pendingChanges(
        host: String, catalog: List<Track>, corrections: Map<String, TrackCorrection>,
        store: AlbumCorrections, artwork: CoverArtworkRepository, previous: Map<String, String>,
    ): List<Pending> {
        val selected = catalog.mapNotNull { track ->
            val id = (track.sourceUri ?: track.uri).desktopStreamId()
            if (track.desktopHostId != host || id == null || track.albumEditionId?.matches(catalogEditionId) != true) null
            else id to track
        }.distinctBy { it.first }
        val pending = mutableListOf<Pending>()
        for ((id, track) in selected) {
            val idKey = "track:$id"
            val patch = corrections[track.libraryIdentity()]
            val value = patch?.let {
                JSONObject().put("edition", track.albumEditionId).put("disc", it.disc.coerceIn(0, 9999))
                    .put("number", it.number.coerceIn(0, 9999)).apply { if (it.year > 0) put("year", it.year.coerceAtMost(9999)) }
            }
            val hash = value?.toString()?.toByteArray()?.let(::digest)
            if (hash != previous[idKey]) pending.add(Pending(idKey, value, hash))
        }
        val byEdition = selected.map { it.second }.groupBy { it.albumEditionId.orEmpty() }
        val nameCounts = byEdition.values.flatten().groupBy { albumIdentity(it.albumArtist) to albumIdentity(it.album) }
            .mapValues { (_, tracks) -> tracks.map(Track::albumEditionId).distinct().size }
        for ((edition, tracks) in byEdition) {
            val names = tracks.groupBy { albumIdentity(it.albumArtist) to albumIdentity(it.album) }
            if (names.size != 1) continue
            val anchor = tracks.first()
            val file = store.reviewCover(anchor) ?: artwork.coverFile(anchor)?.takeIf { nameCounts[names.keys.first()] == 1 }
            val idKey = "cover:$edition"
            if (file == null) {
                if (idKey in previous) pending.add(Pending(idKey, null, null))
                continue
            }
            val fileStamp = digest((file.absolutePath + "|" + file.lastModified() + "|" + file.length()).toByteArray())
            if (fileStamp == previous[idKey]) continue
            pending.add(Pending(idKey, null, fileStamp, file))
        }
        return pending
    }

    private fun prepareCover(file: File): ByteArray? {
        val decoded = decodeSampledBitmap(file.absolutePath, 480) ?: return null
        try {
            val longest = maxOf(decoded.width, decoded.height)
            val factor = (480f / longest).coerceAtMost(1f)
            val scaled = if (factor < 1f) Bitmap.createScaledBitmap(decoded,
                (decoded.width * factor).toInt().coerceAtLeast(1), (decoded.height * factor).toInt().coerceAtLeast(1), true) else decoded
            try {
                for (quality in listOf(82, 72, 60, 48)) {
                    val output = ByteArrayOutputStream()
                    if (scaled.compress(Bitmap.CompressFormat.JPEG, quality, output) && output.size() <= 128 * 1024)
                        return output.toByteArray()
                }
                return null
            } finally { if (scaled !== decoded) scaled.recycle() }
        } finally { decoded.recycle() }
    }

    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
