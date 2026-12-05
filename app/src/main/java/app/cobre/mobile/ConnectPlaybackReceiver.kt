package app.cobre.mobile

import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.common.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.isActive

/** Runs on the player thread. Only account requests go to IO. */
internal suspend fun receiveConnectPlayback(
    player: () -> Player,
    account: () -> Pair<String, String>?,
    exchange: suspend (JSONObject) -> JSONObject,
    library: () -> HandoffLibrary?,
    alternateLibrary: (HandoffLibrary?) -> HandoffLibrary? = { null },
    resolveQueue: suspend (HandoffLibrary, ConnectQueue) -> List<MediaItem>,
) {
    var commandEpoch = UUID.randomUUID().toString()
    var lastAccount: Pair<String, String>? = null
    var acknowledgement: Pair<String, String>? = null
    var handoffAck: JSONObject? = null
    var lastHandoffAction: String? = null
    var retryMs = 1_500L
    var lastCommandResult: Pair<String, String>? = null
    while (coroutineContext.isActive) {
        val identity = runCatching(account).getOrNull()
        if (identity != lastAccount) {
            lastAccount = identity
            acknowledgement = null
            handoffAck = null
            lastHandoffAction = null
            lastCommandResult = null
            commandEpoch = UUID.randomUUID().toString()
        }
        val current = player()
        val approved = library()
        val alternate = alternateLibrary(approved)?.takeUnless { it.id == approved?.id }
        if (identity == null) {
            delay(1_500)
            continue
        }
        val body = current.connectSnapshot()
            .put("commandVersion", 1).put("commandEpoch", commandEpoch)
            .put("handoffVersion", if (approved?.phone == true) 2 else 1)
            .put("phoneHandoffVersion", 2)
            .put("libraryId", approved?.id).put("grantId", approved?.grantId)
            .put("extraLibraryId", alternate?.id).put("extraGrantId", alternate?.grantId)
            .put("canSendQueue", approved != null && current.mediaItemCount in 1..1000 &&
                (if (approved.phone) current.connectPhoneTrack(current.currentMediaItemIndex, approved.id) != null
                else current.connectTrackId(current.currentMediaItemIndex, approved.id) != null))
            .put("handoffAck", handoffAck)
        acknowledgement?.let { (id, result) -> body.put("completedId", id).put("result", result) }
        val requestStarted = SystemClock.elapsedRealtime()
        val response = try {
            exchange(body)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            delay(retryMs)
            retryMs = (retryMs * 2).coerceAtMost(8_000)
            continue
        }
        retryMs = 1_500
        acknowledgement = null
        handoffAck = null
        val command = response.optJSONObject("command")
        val id = command?.optString("id").orEmpty()
        if (command != null && id.isNotBlank() && account() == identity) {
            acknowledgement = lastCommandResult?.takeIf { it.first == id } ?: run {
                val withinDeadline = SystemClock.elapsedRealtime() - requestStarted < command.optLong("remainingMs")
                val applied = withinDeadline && player().applyConnectAction(command.optString("action"))
                (id to if (applied) "applied" else "unavailable").also { lastCommandResult = it }
            }
        }
        val order = response.optJSONObject("handoff")
        val action = order?.optString("phase")
        val key = order?.optString("id")?.let { "$it:$action" }
        val orderHost = order?.optString("hostId").orEmpty()
        val chosen = if (orderHost.isBlank() || approved?.id == orderHost) approved else alternate?.takeIf { it.id == orderHost }
        fun accessValid(): Boolean {
            val currentLibrary = library()
            return account() == identity && (currentLibrary == chosen || alternateLibrary(currentLibrary) == chosen)
        }
        if (order != null && chosen != null && key != lastHandoffAction && accessValid()) {
            lastHandoffAction = key
            val active = player()
            val withinDeadline = requestStarted + order.optLong("remainingMs") - 1_500
            handoffAck = JSONObject().put("id", order.optString("id")).put("phase", action)
            if (action == "offer") {
                handoffAck.put("queue", active.connectQueue(chosen.id, chosen.phone)?.json())
            } else {
                val queue = ConnectQueue.parse(order.optJSONObject("queue"), chosen.id, chosen.phone)
                val applied = if (queue == null || SystemClock.elapsedRealtime() >= withinDeadline) false else try {
                    when (action) {
                        "load" -> applyIncomingQueue(queue, player, ::accessValid,
                            minOf(withinDeadline, SystemClock.elapsedRealtime() + 30_000)) { resolveQueue(chosen, it) }
                        "pause" -> {
                            val actual = active.connectQueue(chosen.id, chosen.phone)
                            if (actual == null || actual.trackIds != queue.trackIds || actual.phoneTracks != queue.phoneTracks || actual.index != queue.index) false
                            else { active.pause(); true }
                        }
                        else -> false
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) { false }
                handoffAck.put("result", if (applied) "applied" else "unavailable")
            }
        }
        if (acknowledgement == null && handoffAck == null) delay(if (current.mediaItemCount > 0) 1_500 else 2_500)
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
        .put("playbackIssue", playerError?.let(::playbackFailure)?.wireCode)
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
