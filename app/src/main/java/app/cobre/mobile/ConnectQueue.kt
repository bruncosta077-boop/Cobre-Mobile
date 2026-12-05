@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package app.cobre.mobile

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

internal data class HandoffLibrary(val id: String, val grantId: String, val origin: String, val phone: Boolean = false)
internal const val HANDOFF_HOST = "app.cobre.connect.host"
internal const val HANDOFF_SOURCE_ID = "app.cobre.connect.track"
internal const val HANDOFF_PHONE_TRACK = "app.cobre.connect.phoneTrack"
private val phoneKey = Regex("[a-f0-9]{64}")
private const val MAX_HANDOFF_TRACKS = 1000

internal data class ConnectQueue(
    val hostId: String,
    val trackIds: List<Int>,
    val index: Int,
    val positionMs: Long,
    val playing: Boolean,
    val shuffle: Boolean,
    val repeatMode: Int,
    val phoneTracks: List<String> = emptyList(),
) {
    val count: Int get() = if (phoneTracks.isEmpty()) trackIds.size else phoneTracks.size
    fun json(): JSONObject = JSONObject().put("hostId", hostId)
        .put("trackIds", JSONArray(if (phoneTracks.isEmpty()) trackIds else phoneTracks))
        .put("index", index).put("positionMs", positionMs).put("playing", playing)
        .put("shuffle", shuffle).put("repeatMode", repeatMode)

    companion object {
        fun parse(raw: JSONObject?, hostId: String, phone: Boolean = false): ConnectQueue? {
            if (raw == null || raw.optString("hostId") != hostId) return null
            val ids = raw.optJSONArray("trackIds") ?: return null
            val index = raw.optInt("index", -1)
            val position = raw.optLong("positionMs", -1)
            val repeat = raw.optInt("repeatMode", -1)
            if (ids.length() !in 1..MAX_HANDOFF_TRACKS || index !in 0 until ids.length() ||
                position !in 0L..86_400_000L || repeat !in 0..2) return null
            val shared = if (phone) (0 until ids.length()).map { i ->
                (ids.opt(i) as? String)?.takeIf(phoneKey::matches) ?: return null
            } else emptyList()
            val tracks = if (phone) emptyList() else (0 until ids.length()).map { i -> ids.optInt(i, -1).takeIf { it >= 0 } ?: return null }
            return ConnectQueue(hostId, tracks, index, position, raw.optBoolean("playing"), raw.optBoolean("shuffle"), repeat, shared)
        }
    }
}

internal fun Player.connectTrackId(index: Int, hostId: String): Int? {
    if (index !in 0 until mediaItemCount) return null
    val extras = getMediaItemAt(index).mediaMetadata.extras ?: return null
    if (extras.getString(HANDOFF_HOST) != hostId) return null
    return extras.getInt(HANDOFF_SOURCE_ID, -1).takeIf { it >= 0 }
}

internal fun Player.connectPhoneTrack(index: Int, hostId: String): String? {
    if (index !in 0 until mediaItemCount) return null
    val extras = getMediaItemAt(index).mediaMetadata.extras ?: return null
    val source = extras.getString(HANDOFF_HOST)
    if (source != null && source != hostId) return null
    return extras.getString(HANDOFF_PHONE_TRACK)?.takeIf(phoneKey::matches)
}

internal fun Player.connectQueue(hostId: String, phone: Boolean = false): ConnectQueue? {
    if (mediaItemCount !in 1..MAX_HANDOFF_TRACKS || currentMediaItemIndex !in 0 until mediaItemCount) return null
    val timeline = currentTimeline
    val order = if (!shuffleModeEnabled) (0 until mediaItemCount).toList() else {
        if (timeline.windowCount != mediaItemCount) return null
        generateSequence(timeline.getFirstWindowIndex(true).takeUnless { it == C.INDEX_UNSET }) { index ->
            timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true).takeUnless { it == C.INDEX_UNSET }
        }.take(mediaItemCount).toList()
    }
    val index = order.indexOf(currentMediaItemIndex)
    if (index < 0 || order.size != mediaItemCount) return null
    val ids = if (phone) emptyList() else order.map { connectTrackId(it, hostId) ?: return null }
    val phoneTracks = if (phone) order.map { connectPhoneTrack(it, hostId) ?: return null } else emptyList()
    // Send the actual listening order. A new random shuffle would change the upcoming tracks.
    return ConnectQueue(hostId, ids, index, currentPosition.coerceIn(0, 86_400_000),
        playWhenReady && playbackState != Player.STATE_ENDED, false, repeatMode, phoneTracks)
}

internal suspend fun applyIncomingQueue(
    queue: ConnectQueue,
    player: () -> Player,
    isCurrent: () -> Boolean,
    deadline: Long,
    resolve: suspend (ConnectQueue) -> List<MediaItem>,
): Boolean {
    val active = player()
    val itemBefore = active.currentMediaItem
    val items = resolve(queue)
    if (items.size != queue.count || !isCurrent() || player() !== active ||
        active.currentMediaItem != itemBefore || SystemClock.elapsedRealtime() >= deadline) return false
    val previous = (0 until active.mediaItemCount).map(active::getMediaItemAt)
    val previousIndex = active.currentMediaItemIndex
    val previousPosition = active.currentPosition.coerceAtLeast(0)
    val previousPlaying = active.playWhenReady
    val shouldPrepare = active.playbackState != Player.STATE_IDLE
    val previousShuffle = active.shuffleModeEnabled
    val previousRepeat = active.repeatMode
    val incoming = items[queue.index]
    active.pause()
    active.setMediaItems(items, queue.index, queue.positionMs)
    active.shuffleModeEnabled = queue.shuffle
    active.repeatMode = queue.repeatMode
    active.prepare()
    var confirmed = false
    try {
        while (isCurrent() && player() === active && active.currentMediaItem == incoming &&
            SystemClock.elapsedRealtime() < deadline) {
            if (active.playerError != null) break
            if (active.playbackState == Player.STATE_READY) {
                if (!queue.playing) { confirmed = true; return true }
                if (!active.playWhenReady) active.play()
                if (active.isPlaying) { confirmed = true; return true }
            }
            delay(120)
        }
        return false
    } finally {
        // Keep a newer selection made by the user while the transfer was in progress.
        if (!confirmed && player() === active && active.currentMediaItem == incoming) {
            active.pause()
            active.shuffleModeEnabled = previousShuffle
            active.repeatMode = previousRepeat
            if (previous.isEmpty() || !isCurrent()) active.clearMediaItems()
            else {
                active.setMediaItems(previous, previousIndex.coerceIn(0, previous.lastIndex), previousPosition)
                if (shouldPrepare || previousPlaying) active.prepare()
                if (previousPlaying) active.play()
            }
        }
    }
}
