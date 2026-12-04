package app.cobre.mobile

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest

internal data class OfflineLibrary(val server: String, val email: String, val host: String) {
    val key = MessageDigest.getInstance("SHA-256").digest("$server\u0000$email\u0000$host".toByteArray())
        .joinToString("") { "%02x".format(it) }
}

internal fun CobreIdRepository.offlineLibrary(): OfflineLibrary? {
    val host = desktopHostId() ?: return null
    if (serverUrl.isBlank() || savedEmail.isBlank() || desktopGrantId() == null) return null
    return OfflineLibrary(serverUrl, savedEmail, host)
}

internal data class OfflineGroupAction(val label: String, val toggle: () -> Unit)

internal fun offlineLabel(group: OfflineGroup?, copies: Map<Int, Track>): String {
    val ids = group?.trackIds ?: return "Manter offline"
    if (ids.isEmpty()) return "Parar download automático"
    val available = ids.count(copies::containsKey)
    return "Parar download automático · $available/${ids.size}"
}

internal enum class OfflineGroupKind { Album, DesktopPlaylist, SharedPlaylist }

internal data class OfflineGroup(
    val kind: OfflineGroupKind,
    val id: String,
    val title: String,
    val trackIds: List<Int>,
    val smart: Boolean = false,
) {
    val key get() = "$kind:$id"
}

internal fun Track.offlineRemoteId(): Int? = (sourceUri ?: uri).desktopStreamId()

internal fun Track.offlineAlbumId() = albumEditionId ?: albumGroupKey()

internal fun Album.offlineGroup(host: String): OfflineGroup? {
    val first = tracks.firstOrNull()?.takeIf { it.desktopHostId == host && it.offlineRemoteId() != null } ?: return null
    return OfflineGroup(OfflineGroupKind.Album, first.offlineAlbumId(), title, tracks.mapNotNull(Track::offlineRemoteId))
}

internal fun DesktopPlaylist.offlineGroup() =
    OfflineGroup(OfflineGroupKind.DesktopPlaylist, id, name, tracks.mapNotNull(Track::offlineRemoteId), smart)

internal class OfflinePins private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("cobre-offline-pins", Context.MODE_PRIVATE)
    var libraries by mutableStateOf(prefs.all.mapNotNull { (key, value) ->
        runCatching { key to readOfflineGroups(JSONArray(value as String)) }.getOrNull()
    }.toMap())
        private set

    fun groups(library: OfflineLibrary) = libraries[library.key].orEmpty()

    @Synchronized
    fun toggle(library: OfflineLibrary, group: OfflineGroup): Boolean {
        val current = groups(library)
        val existing = current.any { it.key == group.key }
        if (!existing && current.size >= MAX_GROUPS) return false
        save(library.key, if (existing) current.filterNot { it.key == group.key } else current + group)
        return true
    }

    @Synchronized
    fun merge(key: String, incoming: List<OfflineGroup>): Boolean {
        require(key.matches(catalogEditionId)) { "Biblioteca offline inválida no backup." }
        val current = libraries[key].orEmpty()
        val next = (current + incoming).distinctBy(OfflineGroup::key)
        require(next.size <= MAX_GROUPS) { "O limite de coleções offline seria excedido." }
        save(key, next)
        return next.size > current.size
    }

    @Synchronized
    fun validateMerge(key: String, incoming: List<OfflineGroup>) {
        val count = (libraries[key].orEmpty() + incoming).distinctBy(OfflineGroup::key).size
        require(count <= MAX_GROUPS) { "O limite de coleções offline seria excedido." }
    }

    @Synchronized
    fun refresh(library: OfflineLibrary, previous: List<OfflineGroup>, updated: Map<String, OfflineGroup>) {
        val before = previous.associateBy(OfflineGroup::key)
        save(library.key, groups(library).map { if (before[it.key] == it) updated[it.key] ?: it else it })
    }

    @Synchronized
    fun clear() {
        check(prefs.edit().clear().commit()) { "Não foi possível limpar as coleções offline." }
        libraries = emptyMap()
    }

    private fun save(key: String, groups: List<OfflineGroup>) {
        val current = groups.map { it.copy(trackIds = it.trackIds.take(MAX_OFFLINE_GROUP_TRACKS)) }
        if (current == libraries[key].orEmpty()) return
        if (current.isEmpty()) {
            check(prefs.edit().remove(key).commit()) { "Não foi possível salvar as coleções offline." }
            libraries = libraries - key
        } else {
            check(prefs.edit().putString(key, current.toBackupRows().toString()).commit()) {
                "Não foi possível salvar as coleções offline."
            }
            libraries = libraries + (key to current)
        }
    }

    companion object {

        private var instance: OfflinePins? = null

        @Synchronized
        fun get(context: Context): OfflinePins = instance ?: OfflinePins(context.applicationContext).also { instance = it }
    }
}

private const val MAX_GROUPS = 100
private const val MAX_OFFLINE_GROUP_TRACKS = 4000

internal fun List<OfflineGroup>.toBackupRows() = JSONArray(map { group ->
    JSONObject().put("kind", group.kind.name).put("id", group.id).put("title", group.title)
        .put("tracks", JSONArray(group.trackIds)).put("smart", group.smart)
})

internal fun readOfflineGroups(rows: JSONArray): List<OfflineGroup> {
    require(rows.length() <= MAX_GROUPS) { "O backup contém coleções offline demais." }
    return List(rows.length()) { index ->
        val row = rows.getJSONObject(index)
        val ids = row.getJSONArray("tracks")
        val id = row.getString("id")
        require(id.isNotBlank() && id.length <= 2048 && ids.length() <= MAX_OFFLINE_GROUP_TRACKS) {
            "Coleção offline inválida no backup."
        }
        OfflineGroup(
            OfflineGroupKind.valueOf(row.getString("kind")), id,
            row.getString("title").take(512), ids.trackIds(), row.optBoolean("smart"),
        )
    }.distinctBy(OfflineGroup::key)
}

private fun JSONArray.trackIds() = List(length()) { optInt(it, -1) }.filter { it >= 0 }

internal object OfflineJobs {
    const val REFRESH = 6801
    private const val PERIODIC = 6802

    fun schedule(context: Context, immediate: Boolean) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val firstSchedule = scheduler.getPendingJob(PERIODIC) == null
        if (firstSchedule) scheduler.schedule(job(context, PERIODIC))
        if (immediate || firstSchedule) scheduler.schedule(job(context, REFRESH))
    }

    fun cancel(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        scheduler.cancel(REFRESH)
        scheduler.cancel(PERIODIC)
    }

    private fun job(context: Context, id: Int): JobInfo {
        val wifi = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED).build()
        val builder = JobInfo.Builder(id, ComponentName(context, OfflineSyncService::class.java))
            .setRequiredNetwork(wifi).setRequiresStorageNotLow(true).setPersisted(true)
        if (id == PERIODIC) builder.setPeriodic(15L * 60_000)
        return builder.build()
    }
}

class OfflineSyncService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val running = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        running[params.jobId] = scope.launch {
            val retry = withContext(Dispatchers.IO) {
                syncGate.withLock {
                    try {
                        withTimeoutOrNull(7L * 60_000) { syncOffline(applicationContext, params.network) } ?: true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: CobreIdException) {
                        error.statusCode !in listOf(401, 403, 404)
                    } catch (error: DesktopLibraryException) {
                        error.statusCode !in listOf(401, 403, 404)
                    } catch (_: Exception) {
                        true
                    }
                }
            }
            running.remove(params.jobId)
            jobFinished(params, retry && params.jobId == OfflineJobs.REFRESH)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return params.jobId == OfflineJobs.REFRESH
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        val syncGate = Mutex()
    }
}

private suspend fun syncOffline(context: Context, network: Network?): Boolean {
    val connection = context.getSystemService(ConnectivityManager::class.java)
    val wifi = connection.getNetworkCapabilities(network)
    if (wifi?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true ||
        !wifi.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) return true

    val account = CobreIdRepository(context)
    val library = account.offlineLibrary()?.takeIf { account.hasSavedSession } ?: return false
    val grant = account.desktopGrantId() ?: return false
    val address = MobileSettings.savedDesktopUrl(context) ?: return false
    val downloadNetwork = if (DesktopEndpoint.isTailscaleOrigin(address)) {
        val active = connection.activeNetwork ?: return true
        val routes = connection.getNetworkCapabilities(active) ?: return true
        if (!routes.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            !routes.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) return true
        active
    } else network
    val pins = OfflinePins.get(context)
    val pinned = pins.groups(library)
    if (pinned.isEmpty()) return false

    val syncContext = currentCoroutineContext()
    fun sameConnection(): Boolean = account.desktopHostId() == library.host && account.savedEmail == library.email &&
        account.serverUrl == library.server && account.desktopGrantId() == grant &&
        MobileSettings.savedDesktopUrl(context) == address
    val repository = OfflineCatalog.repository
    var token = account.ensureDesktopGrantToken()
    val snapshot = try {
        repository.loadAuthorized(address, token, library.host, grant, downloadNetwork)
    } catch (error: DesktopLibraryException) {
        if (error.statusCode != 401 || !sameConnection()) throw error
        token = account.refreshDesktopGrant().token
        repository.loadAuthorized(address, token, library.host, grant, downloadNetwork)
    }
    syncContext.ensureActive()
    if (!sameConnection()) return false

    val tracks = snapshot.tracks.mapNotNull { track -> track.offlineRemoteId()?.let { it to track } }.toMap()
    val albums = if (pinned.any { it.kind == OfflineGroupKind.Album })
        snapshot.tracks.groupBy(Track::offlineAlbumId) else emptyMap()
    val desktopPlaylists = snapshot.playlists.associateBy(DesktopPlaylist::id)
    var retry = false
    val sharedPlaylists: Map<String, OfflineGroup> = if (pinned.any { it.kind == OfflineGroupKind.SharedPlaylist }) try {
        val reply = account.exchangeCollection(library.host, grant, JSONObject().put("revision", -1))
        val entries = reply.optJSONArray("entries") ?: JSONArray()
        buildMap {
            for (i in 0 until entries.length()) {
                val entry = entries.optJSONObject(i) ?: continue
                if (entry.optString("kind") != "playlist") continue
                val value = entry.optJSONObject("value") ?: continue
                val id = entry.getString("id")
                put(id, OfflineGroup(OfflineGroupKind.SharedPlaylist, id, value.getString("name"),
                    value.optJSONArray("trackIds")?.trackIds().orEmpty()))
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        retry = true
        emptyMap()
    } else emptyMap()

    val updated = pinned.mapNotNull { group ->
        val resolved = when (group.kind) {
            OfflineGroupKind.Album -> albums[group.id]?.let { members ->
                group.copy(title = members.first().album, trackIds = members
                    .sortedWith(compareBy({ it.discNumber.coerceAtLeast(1) }, { it.trackNumber }, { it.title }))
                    .mapNotNull(Track::offlineRemoteId))
            }
            OfflineGroupKind.DesktopPlaylist -> desktopPlaylists[group.id]?.offlineGroup()
            OfflineGroupKind.SharedPlaylist -> sharedPlaylists[group.id]
        }
        resolved?.let { group.key to it }
    }.toMap()
    syncContext.ensureActive()
    if (!sameConnection()) return false
    pins.refresh(library, pinned, updated)
    val offline = OfflineTrackStore.get(context)
    fun plannedIds(groups: List<OfflineGroup>) = groups.asSequence().filter { it.key in updated }
        .flatMap { it.trackIds.asSequence() }.toCollection(LinkedHashSet())
    var current = pins.groups(library)
    var allowed = plannedIds(current)
    for (id in allowed) {
        syncContext.ensureActive()
        if (!sameConnection()) return false
        val latest = pins.groups(library)
        if (latest !== current) {
            current = latest
            allowed = plannedIds(current)
        }
        if (id !in allowed) continue
        val track = tracks[id] ?: continue
        if (offline.contains(track)) continue
        try {
            token = account.ensureDesktopGrantToken()
            if (!sameConnection()) return false
            offline.download(track, token, address, network = downloadNetwork)
        } catch (error: OfflineDownloadHttpException) {
            retry = retry || error.status == 401 || error.status >= 500
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IllegalArgumentException) {
            // Unsupported files and storage limits remain visible as an incomplete group.
        } catch (_: IOException) {
            return true
        } catch (_: IllegalStateException) {
            retry = true
        }
    }
    return retry
}

private object OfflineCatalog {
    val repository = DesktopLibraryRepository()
}
