@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package app.cobre.mobile

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlaying(
    val title: String = "", val artist: String = "", val playing: Boolean = false,
    val hasItem: Boolean = false, val queue: List<Track> = emptyList(), val currentIndex: Int = 0,
    val durationMs: Long = 0,
    val shuffleEnabled: Boolean = false, val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val formatLabel: String = "",
    val buffering: Boolean = false,
    val playbackError: String? = null,
)

class PlayerController(context: Context) {
    private val appContext = context.applicationContext
    private val mutableState = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = mutableState.asStateFlow()
    private val mutablePosition = MutableStateFlow(0L)
    val position: StateFlow<Long> = mutablePosition.asStateFlow()
    private var controller: MediaController? = null
    private var connecting = false
    private var queue: List<Track> = emptyList()
    private data class PendingPlay(val tracks: List<Track>, val index: Int, val inOrder: Boolean, val positionMs: Long)
    private var pendingPlay: PendingPlay? = null
    private var pendingAdditions: List<Track> = emptyList()
    private val restoreScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var restoreJob: Job? = null
    private val playbackPrefs = appContext.getSharedPreferences("cobre-playback-state", Context.MODE_PRIVATE)
    private var restoring = false
    private var lastSavedPositionMs = -SAVE_POSITION_INTERVAL_MS
    private var lastSavedTracks: List<Track>? = null
    private var lastSavedOptions: QueueOptions? = null
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) =
            sync(player, forceSave = events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) && !player.playWhenReady,
                checkTimeline = events.contains(Player.EVENT_TIMELINE_CHANGED))
    }

    internal fun connect() {
        if (controller != null || connecting || !restoreScope.isActive) return
        connecting = true
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            connecting = false
            runCatching { future.get() }.onSuccess { mediaController ->
                if (!restoreScope.isActive) {
                    mediaController.release()
                    return@onSuccess
                }
                controller = mediaController
                mediaController.addListener(listener)
                pendingPlay?.let { (tracks, index, inOrder, positionMs) -> startPlayback(tracks, index, inOrder, positionMs) }
                pendingPlay = null
                if (mediaController.mediaItemCount == 0) restoreQueue(mediaController)
                else {
                    sync(mediaController)
                    appendPendingTracks()
                }
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private val coverArtwork by lazy { CoverArtworkRepository(appContext) }
    private val desktopCovers = DesktopLibraryRepository()

    /** Capa para a notificação e a tela de bloqueio: escolhida pelo usuário, senão a do Desktop; faixas locais usam a embutida. */
    private fun artworkUri(track: Track): Uri? =
        runCatching { coverArtwork.coverFile(track)?.let(Uri::fromFile) ?: desktopCovers.coverUri(track) }.getOrNull()

    private fun mediaItem(track: Track) = mobileMediaItem(track, artworkUri(track))

    private fun applyQueue(tracks: List<Track>, index: Int, positionMs: Long = 0) {
        if (tracks.isEmpty()) return
        val player = controller ?: return
        restoreJob?.cancel()
        queue = tracks.toList()
        restoring = true
        player.setMediaItems(queue.map(::mediaItem), index.coerceIn(0, queue.lastIndex), positionMs.coerceAtLeast(0))
        player.prepare(); player.play()
        restoring = false
        sync(player, forceSave = true)
    }

    private fun sync(player: Player, forceSave: Boolean = false, checkTimeline: Boolean = false) {
        if (queue.size != player.mediaItemCount || checkTimeline && queue.indices.any { index ->
                player.getMediaItemAt(index).mediaId != queue[index].id.toString() ||
                    player.getMediaItemAt(index).localConfiguration?.uri?.let { it != queue[index].uri } == true
            }) {
            queue = (0 until player.mediaItemCount).map { i ->
                val item = player.getMediaItemAt(i); val m = item.mediaMetadata; val uri = item.localConfiguration?.uri ?: Uri.EMPTY
                Track(item.mediaId.toLongOrNull() ?: uri.toString().hashCode().toLong(), uri,
                    m.title?.toString() ?: "Faixa", m.artist?.toString() ?: "Artista desconhecido",
                    m.albumArtist?.toString() ?: m.artist?.toString() ?: "Artista desconhecido",
                    m.albumTitle?.toString() ?: "Sem álbum", m.trackNumber ?: 0, m.discNumber ?: 0,
                    m.extras?.getLong("app.cobre.track.duration") ?: 0, m.recordingYear ?: 0,
                    sourceUri = m.extras?.getString("app.cobre.track.origin")?.let(Uri::parse),
                    desktopHostId = m.extras?.getString(HANDOFF_HOST),
                    albumEditionId = m.extras?.getString("app.cobre.track.edition"),
                    folderKey = m.extras?.getString("app.cobre.track.folder"))
            }
        }
        val index = player.currentMediaItemIndex.takeIf { it >= 0 } ?: 0
        val current = queue.getOrNull(index); val metadata = player.mediaMetadata
        val duration = player.duration.takeIf { it > 0 } ?: current?.durationMs?.coerceAtLeast(0L) ?: 0L
        val audioFormat = player.currentTracks.groups.asSequence()
            .filter { it.type == C.TRACK_TYPE_AUDIO }
            .flatMap { group -> (0 until group.length).asSequence().filter(group::isTrackSelected).map(group::getTrackFormat) }
            .firstOrNull()
            ?.let { format ->
                val codec = when {
                    format.sampleMimeType == "audio/raw" -> when (format.pcmEncoding) {
                        C.ENCODING_PCM_16BIT -> "PCM 16-bit"
                        C.ENCODING_PCM_FLOAT -> "PCM 32-bit"
                        else -> "PCM"
                    }
                    format.sampleMimeType?.contains("flac", true) == true || format.codecs?.contains("flac", true) == true -> "FLAC"
                    format.sampleMimeType?.contains("mpeg", true) == true -> "MP3"
                    else -> format.codecs?.substringBefore('.')?.uppercase()
                        ?: format.sampleMimeType?.substringAfter('/')?.uppercase()
                        ?: "ÁUDIO"
                }
                buildList {
                    add(codec)
                    if (format.sampleRate > 0) {
                        val whole = format.sampleRate / 1_000
                        val decimal = (format.sampleRate % 1_000) / 100
                        add(if (decimal == 0) "$whole kHz" else "$whole.$decimal kHz")
                    }
                    val bits = when (format.pcmEncoding) {
                        C.ENCODING_PCM_16BIT -> 16
                        C.ENCODING_PCM_24BIT -> 24
                        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
                        else -> 0
                    }
                    if (bits > 0) add("$bits-bit")
                    if (format.bitrate > 0) add("${format.bitrate / 1_000} kb/s")
                }.joinToString(" · ")
            }.orEmpty()
        mutablePosition.value = player.currentPosition.coerceAtLeast(0)
        mutableState.value = NowPlaying(
            title = current?.title ?: metadata.title?.toString().orEmpty(), artist = current?.artist ?: metadata.artist?.toString().orEmpty(),
            playing = player.isPlaying, hasItem = player.currentMediaItem != null, queue = queue, currentIndex = index,
            durationMs = duration,
            shuffleEnabled = player.shuffleModeEnabled, repeatMode = player.repeatMode, formatLabel = audioFormat,
            buffering = player.playbackState == Player.STATE_BUFFERING && player.playWhenReady,
            playbackError = player.playerError?.let { playbackFailure(it).message },
        )
        persistQueue(player, forceSave)
    }

    private fun restoreQueue(player: MediaController) {
        restoreJob = restoreScope.launch {
            val restored = withContext(Dispatchers.IO) {
                val snapshot = readSavedQueue() ?: return@withContext null
                snapshot to snapshot.tracks.map(::mediaItem)
            }
            if (controller !== player) return@launch
            if (restored != null && player.mediaItemCount == 0) {
                val (saved, items) = restored
                restoring = true
                try {
                    queue = saved.tracks
                    player.shuffleModeEnabled = saved.shuffleEnabled
                    player.repeatMode = saved.repeatMode
                    player.setMediaItems(items, saved.currentIndex, saved.positionMs)
                    player.pause()
                    lastSavedOptions = QueueOptions(saved.currentIndex, saved.shuffleEnabled, saved.repeatMode)
                    lastSavedTracks = queue
                    lastSavedPositionMs = saved.positionMs
                } finally {
                    restoring = false
                }
                sync(player)
            }
            restoreJob = null
            appendPendingTracks()
        }
    }

    private fun readSavedQueue(): SavedPlayback? = runCatching {
        val json = playbackPrefs.getString(KEY_QUEUE, null)?.let(::JSONObject) ?: return null
        val items = json.optJSONArray("tracks") ?: return null
        if (items.length() > MAX_PERSISTED_QUEUE) return null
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
            positionMs = playbackPrefs.getLong(KEY_POSITION, json.optLong("positionMs")).coerceAtLeast(0),
            shuffleEnabled = json.optBoolean("shuffleEnabled"),
            repeatMode = json.optInt("repeatMode").takeIf { it in Player.REPEAT_MODE_OFF..Player.REPEAT_MODE_ALL } ?: Player.REPEAT_MODE_OFF,
        )
    }.getOrNull()

    private fun persistQueue(player: Player, force: Boolean) {
        if (restoring) return
        val position = player.currentPosition.coerceAtLeast(0)
        val options = QueueOptions(player.currentMediaItemIndex.coerceAtLeast(0), player.shuffleModeEnabled, player.repeatMode)
        val queueChanged = lastSavedTracks !== queue || options != lastSavedOptions
        if (!force && !queueChanged && kotlin.math.abs(position - lastSavedPositionMs) < SAVE_POSITION_INTERVAL_MS) return
        val edit = playbackPrefs.edit().putLong(KEY_POSITION, position)
        if (queueChanged) edit.putString(KEY_QUEUE, encodeQueue(options, position))
        edit.apply()
        lastSavedTracks = queue
        lastSavedOptions = options
        lastSavedPositionMs = position
    }

    private fun encodeQueue(options: QueueOptions, position: Long): String {
        val tracks = JSONArray().apply {
            queue.take(MAX_PERSISTED_QUEUE).forEach { track ->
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
        val json = JSONObject().apply {
            put("tracks", tracks); put("currentIndex", options.index)
            put("positionMs", position); put("shuffleEnabled", options.shuffle); put("repeatMode", options.repeat)
        }
        return json.toString()
    }

    fun play(tracks: List<Track>, index: Int = 0) = startPlayback(tracks, index, inOrder = false)

    fun playInOrder(tracks: List<Track>, index: Int) = startPlayback(tracks, index, inOrder = true)
    internal fun resumeFromCollection(tracks: List<Track>, index: Int, positionMs: Long) =
        startPlayback(tracks, index, inOrder = true, positionMs)

    private fun startPlayback(tracks: List<Track>, index: Int, inOrder: Boolean, positionMs: Long = 0L) {
        if (tracks.isEmpty()) return
        pendingAdditions = emptyList()
        val player = controller
        if (player == null) {
            pendingPlay = PendingPlay(tracks.toList(), index, inOrder, positionMs)
            connect()
            return
        }
        if (inOrder) player.shuffleModeEnabled = false
        applyQueue(tracks, index, positionMs)
    }

    internal fun collectionPlayback(host: String): CollectionPlayback? {
        val player = controller ?: return null
        if (!player.isPlaying) return null
        fun id(track: Track): Int? = (track.sourceUri ?: track.uri).desktopStreamId().takeIf { track.desktopHostId == host }
        val index = player.currentMediaItemIndex
        val current = queue.getOrNull(index)?.let(::id) ?: return null
        val ids = if (queue.size <= 1000) queue.mapNotNull(::id) else emptyList()
        return CollectionPlayback(
            if (ids.size == queue.size) ids else listOf(current),
            if (ids.size == queue.size) index else 0,
            player.currentPosition.coerceIn(0L, 604_800_000L),
        )
    }
    fun playAt(index: Int) { controller?.let { if (index in queue.indices) { it.seekToDefaultPosition(index); it.play() } } }
    fun addToQueue(track: Track) = addToQueue(listOf(track))

    fun addToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val p = controller
        if (p == null) {
            val pending = pendingPlay
            if (pending != null) pendingPlay = pending.copy(tracks = pending.tracks + tracks)
            else pendingAdditions = pendingAdditions + tracks
            connect()
            return
        }
        if (p.mediaItemCount == 0 && restoreJob?.isActive == true) {
            pendingAdditions = pendingAdditions + tracks
            return
        }
        if (p.mediaItemCount == 0) applyQueue(tracks, 0)
        else {
            queue = queue + tracks
            p.addMediaItems(tracks.map(::mediaItem))
            sync(p, forceSave = true)
        }
    }
    private fun appendPendingTracks() {
        val tracks = pendingAdditions
        pendingAdditions = emptyList()
        addToQueue(tracks)
    }
    fun removeFromQueue(index: Int) {
        val p = controller ?: return
        if (index in queue.indices) { queue = queue.toMutableList().also { it.removeAt(index) }; p.removeMediaItem(index); sync(p, forceSave = true) }
    }
    fun moveInQueue(from: Int, to: Int) {
        val p = controller ?: return
        if (from !in queue.indices || to !in queue.indices || from == to) return
        queue = queue.toMutableList().also { it.add(to, it.removeAt(from)) }; p.moveMediaItem(from, to); sync(p, forceSave = true)
    }
    fun clearQueue() {
        restoreJob?.cancel()
        pendingPlay = null
        pendingAdditions = emptyList()
        queue = emptyList()
        controller?.let { it.clearMediaItems(); sync(it, forceSave = true) }
    }
    fun pause() { controller?.pause() }

    fun toggle() { controller?.let {
        if (it.playWhenReady && it.playbackState != Player.STATE_IDLE && it.playbackState != Player.STATE_ENDED) it.pause()
        else { if (it.playbackState == Player.STATE_IDLE && it.mediaItemCount > 0) it.prepare(); it.play() }
    } }
    fun cancelPreparation() {
        controller?.let { it.pause(); it.stop() }
        AudioPreparationStatus.cancel()
    }

    fun updateQueueMetadata(replacements: Map<String, Track>, reorder: Boolean = false) {
        val active = controller ?: return
        if (queue.isEmpty() || replacements.isEmpty()) return
        val changed = queue.map { existing ->
            replacements[existing.libraryIdentity()]?.let {
                existing.copy(title = it.title, artist = it.artist, albumArtist = it.albumArtist, album = it.album,
                    trackNumber = it.trackNumber, discNumber = it.discNumber, year = it.year)
            } ?: existing
        }
        if (queue == changed && !reorder) return
        val selectedIndices = changed.indices.filter { changed[it].libraryIdentity() in replacements }
        val updated = if (!reorder || selectedIndices.size < 2 || active.shuffleModeEnabled) changed else {
            val sorted = selectedIndices.sortedWith(compareBy({ changed[it].discNumber }, { changed[it].trackNumber }))
            changed.toMutableList().apply { selectedIndices.zip(sorted).forEach { (to, from) -> this[to] = changed[from] } }
        }
        replaceQueue(active, updated)
    }

    fun rebindRemoteSources(catalog: List<Track>) {
        val active = controller ?: return
        if (queue.isEmpty() || catalog.isEmpty()) return
        val byIdentity = catalog.associateBy(Track::libraryIdentity)
        val byAddress = catalog.associateBy { it.uri.trackAddress() }
        val updated = queue.map { track ->
            if (track.uri.scheme != "http") return@map track
            val remote = byIdentity[track.libraryIdentity()] ?: byAddress[track.uri.trackAddress()]
                ?.takeIf { track.desktopHostId == null && legacyTrackMatches(track, it) }
            if (remote?.desktopHostId == null || (track.desktopHostId != null && track.desktopHostId != remote.desktopHostId)) track
            else track.withRemoteSource(remote)
        }
        if (updated != queue) replaceQueue(active, updated)
    }

    private fun replaceQueue(active: MediaController, updated: List<Track>) {
        val index = active.currentMediaItemIndex.coerceIn(0, queue.lastIndex)
        val current = queue[index].libraryIdentity()
        queue = updated
        val nextIndex = index.takeIf { queue[it].libraryIdentity() == current }
            ?: queue.indexOfFirst { it.libraryIdentity() == current }.takeIf { it >= 0 } ?: index
        val position = active.currentPosition.coerceAtLeast(0)
        val shouldPrepare = active.playbackState != Player.STATE_IDLE || active.playWhenReady
        restoring = true
        try {
            active.setMediaItems(queue.map(::mediaItem), nextIndex, position)
            if (shouldPrepare) active.prepare()
        } finally { restoring = false }
        sync(active, forceSave = true)
    }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.let { if (it.currentPosition > 3_000L) it.seekTo(0) else it.seekToPreviousMediaItem() } }
    fun seekTo(positionMs: Long) {
        val player = controller ?: return
        if (!player.isCurrentMediaItemSeekable) return
        val duration = player.duration.takeIf { it > 0 } ?: mutableState.value.durationMs
        if (duration <= 0) return
        player.seekTo(positionMs.coerceIn(0L, duration))
        sync(player, forceSave = true)
    }
    fun refreshPosition() {
        val player = controller ?: return
        mutablePosition.value = player.currentPosition.coerceAtLeast(0)
        persistQueue(player, force = false)
    }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled; sync(it, forceSave = true) } }
    fun cycleRepeat() { controller?.let { it.repeatMode = when (it.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }; sync(it, forceSave = true) } }
    fun release() {
        restoreScope.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    private data class SavedPlayback(
        val tracks: List<Track>, val currentIndex: Int, val positionMs: Long,
        val shuffleEnabled: Boolean, val repeatMode: Int,
    )
    private data class QueueOptions(val index: Int, val shuffle: Boolean, val repeat: Int)

    private companion object {
        const val KEY_QUEUE = "saved_queue"
        const val KEY_POSITION = "saved_position"
        const val MAX_PERSISTED_QUEUE = 2_000
        const val SAVE_POSITION_INTERVAL_MS = 10_000L
    }
}

internal fun mobileMediaItem(track: Track, artwork: Uri?) = MediaItem.Builder().setMediaId(track.id.toString()).setUri(track.uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.album)
            .setAlbumArtist(track.albumArtist).setArtworkUri(artwork)
            .setExtras(android.os.Bundle().apply {
                val sourceId = (track.sourceUri ?: track.uri).desktopStreamId()
                if (track.desktopHostId != null && sourceId != null) {
                    putString(HANDOFF_HOST, track.desktopHostId)
                    putInt(HANDOFF_SOURCE_ID, sourceId)
                } else if ((track.sourceUri ?: track.uri).scheme == "content") {
                    putString(HANDOFF_PHONE_TRACK, track.shareTrackKey())
                }
                putLong("app.cobre.track.duration", track.durationMs)
                putString("app.cobre.track.edition", track.albumEditionId)
                putString("app.cobre.track.folder", track.folderKey)
                putString("app.cobre.track.origin", track.sourceUri?.trackAddress())
            })
            .apply {
                if (track.trackNumber > 0) setTrackNumber(track.trackNumber)
                if (track.discNumber > 0) setDiscNumber(track.discNumber)
                if (track.year > 0) setRecordingYear(track.year)
            }.build()).build()
