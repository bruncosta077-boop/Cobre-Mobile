package app.cobre.mobile

import android.os.SystemClock
import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.isActive

/** Runs on the player thread. Only account requests go to IO. */
internal suspend fun receiveConnectPlayback(
    player: () -> Player,
    account: () -> Pair<String, String>?,
    exchange: suspend (JSONObject) -> JSONObject,
) {
    var lastAccount: Pair<String, String>? = null
    var acknowledgement: Pair<String, String>? = null
    var reportedTrack = false
    var lastCommandId: String? = null
    while (coroutineContext.isActive) {
        val identity = account()
        if (identity != lastAccount) {
            lastAccount = identity
            acknowledgement = null
            reportedTrack = false
            lastCommandId = null
        }
        val current = player()
        val hasTrack = current.currentMediaItem != null
        if (identity == null || (!hasTrack && !reportedTrack && acknowledgement == null)) {
            delay(1_500)
            continue
        }
        val body = current.connectSnapshot()
        acknowledgement?.let { (id, result) -> body.put("completedId", id).put("result", result) }
        val requestStarted = SystemClock.elapsedRealtime()
        val response = try {
            exchange(body)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            delay(12_000)
            continue
        }
        acknowledgement = null
        reportedTrack = hasTrack
        val command = response.optJSONObject("command")
        val id = command?.optString("id").orEmpty()
        if (command != null && id.isNotBlank() && id != lastCommandId && account() == identity) {
            lastCommandId = id
            val withinDeadline = SystemClock.elapsedRealtime() - requestStarted < command.optLong("remainingMs")
            val applied = withinDeadline && player().applyConnectAction(command.optString("action"))
            acknowledgement = id to if (applied) "applied" else "unavailable"
        } else {
            delay(1_800)
        }
    }
}

private fun Player.connectSnapshot(): JSONObject {
    val out = JSONObject()
    val item = currentMediaItem ?: return out
    val metadata = item.mediaMetadata
    val durationSeconds = (duration.coerceAtLeast(0) / 1_000).coerceAtMost(86_400)
    return out.put("canPlay", isCommandAvailable(Player.COMMAND_PLAY_PAUSE))
        .put("canPrevious", hasPreviousMediaItem() && isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM))
        .put("canNext", hasNextMediaItem() && isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))
        .put("playRequested", playWhenReady && playbackState != Player.STATE_ENDED)
        .put("nowPlaying", JSONObject()
            .put("title", metadata.title?.toString().orEmpty().ifBlank { "Faixa" }.take(160))
            .put("artist", metadata.artist?.toString().orEmpty().ifBlank { "Artista desconhecido" }.take(160))
            .put("album", metadata.albumTitle?.toString().orEmpty().take(160))
            .put("playing", isPlaying)
            .put("positionSeconds", (currentPosition.coerceAtLeast(0) / 1_000).coerceAtMost(durationSeconds.takeIf { it > 0 } ?: 86_400))
            .put("durationSeconds", durationSeconds))
}

private fun Player.applyConnectAction(action: String): Boolean {
    if (currentMediaItem == null) return false
    when (action) {
        "pause", "play" -> {
            if (!isCommandAvailable(Player.COMMAND_PLAY_PAUSE)) return false
            if (action == "pause") pause()
            else {
                if (playbackState == Player.STATE_ENDED) seekToDefaultPosition()
                if (playbackState == Player.STATE_IDLE) prepare()
                play()
            }
        }
        "next" -> {
            if (!hasNextMediaItem() || !isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)) return false
            seekToNextMediaItem()
        }
        "previous" -> {
            if (!hasPreviousMediaItem() || !isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) return false
            seekToPreviousMediaItem()
        }
        else -> return false
    }
    return true
}
