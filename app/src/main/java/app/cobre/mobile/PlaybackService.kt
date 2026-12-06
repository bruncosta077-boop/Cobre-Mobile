package app.cobre.mobile

import android.net.ConnectivityManager

import android.net.Uri
import android.os.SystemClock
import android.content.SharedPreferences
import android.media.audiofx.Equalizer
import android.media.audiofx.BassBoost
import android.media.audiofx.Virtualizer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import android.os.Bundle
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/** Reprodução em segundo plano, notificação, tela de bloqueio e controles do sistema (MediaSession). */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val metricsLock = Any()
    private var activeStreamStartMs = 0L
    private var firstByteMs: Long? = null
    private var windowStartMs = 0L
    private var windowBytes = 0L
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var grantRefreshJob: Job? = null
    private var retryPlaybackJob: Job? = null
    private var httpFactory: DefaultHttpDataSource.Factory? = null
    private val grantSecretPrefs by lazy { getSharedPreferences("cobre-id-secrets", MODE_PRIVATE) }
    private val audioPrefs by lazy { getSharedPreferences(AUDIO_PREFS, MODE_PRIVATE) }
    private var audioEqualizer: Equalizer? = null
    private var audioBassBoost: BassBoost? = null
    private var audioVirtualizer: Virtualizer? = null
    private var replayGain: ReplayGainAdjustment? = null
    private val signal = MobileSignalSession()
    private val audioPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "eq_enabled" || key?.startsWith("eq_band_") == true || key == "bass_enabled" || key == "bass_strength" || key == "virtualizer_enabled" || key == "virtualizer_strength") applyAudioEffectsSettings()
        if (key == "replaygain_enabled") applyReplayGain()
    }
    private val replayGainListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            replayGain = null
            applyReplayGain()
        }

        override fun onMetadata(metadata: Metadata) {
            replayGainAdjustment(metadata)?.let { replayGain = it; applyReplayGain() }
        }
    }
    private val audioSessionListener = object : AnalyticsListener {
        override fun onAudioSessionIdChanged(eventTime: AnalyticsListener.EventTime, audioSessionId: Int) {
            audioPrefs.edit().putInt("audio_session_id", audioSessionId).apply()
            configureEqualizer(audioSessionId)
        }
    }
    private val collections by lazy { LibraryCollections.get(this) }

    /** Botões extras da notificação/tela de bloqueio: favoritar e aleatório, com o estado aceso. */
    private fun mediaButtons(): List<CommandButton> {
        val player = session?.player
        val uri = player?.currentMediaItem?.localConfiguration?.uri
        val favorite = uri != null && collections.isFavoriteUri(uri)
        val shuffle = player?.shuffleModeEnabled == true
        return listOf(
            CommandButton.Builder(if (favorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
                .setDisplayName(if (favorite) "Remover dos favoritos" else "Favoritar")
                .setSessionCommand(SessionCommand(CMD_FAVORITE, Bundle.EMPTY))
                .build(),
            CommandButton.Builder(if (shuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF)
                .setDisplayName(if (shuffle) "Desativar aleatório" else "Aleatório")
                .setSessionCommand(SessionCommand(CMD_SHUFFLE, Bundle.EMPTY))
                .build(),
        )
    }

    private fun refreshMediaButtons() {
        session?.setMediaButtonPreferences(mediaButtons())
    }

    private val buttonsListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) = refreshMediaButtons()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refreshMediaButtons()
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_FAVORITE, Bundle.EMPTY))
                .add(SessionCommand(CMD_SHUFFLE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setMediaButtonPreferences(mediaButtons())
                .build()
        }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            val player = session.player
            when (customCommand.customAction) {
                CMD_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                CMD_FAVORITE -> currentTrack(player)?.let { track -> serviceScope.launch { runCatching { collections.toggleFavorite(track) } } }
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /** Reconstrói a faixa atual a partir dos metadados do item (mesmo mapeamento do PlayerController). */
    private fun currentTrack(player: Player): Track? {
        val item = player.currentMediaItem ?: return null
        val uri = item.localConfiguration?.uri ?: return null
        val m = item.mediaMetadata
        val artist = m.artist?.toString() ?: "Artista desconhecido"
        return Track(
            id = item.mediaId.toLongOrNull() ?: uri.toString().hashCode().toLong(), uri = uri,
            title = m.title?.toString() ?: "Faixa", artist = artist, albumArtist = m.albumArtist?.toString() ?: artist,
            album = m.albumTitle?.toString() ?: "Sem álbum", trackNumber = m.trackNumber ?: 0, discNumber = m.discNumber ?: 0,
            durationMs = player.duration.takeIf { it > 0 } ?: 0L, year = m.recordingYear ?: 0,
        )
    }

    private val grantSecretListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "desktop_grant_token") updateGrantHeader(httpFactory)
    }

    private val streamTransfers = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isDesktopStream(dataSpec.uri, isNetwork)) return
            signal.streams.record(dataSpec.uri, source.responseHeaders)
            synchronized(metricsLock) {
                activeStreamStartMs = SystemClock.elapsedRealtime()
                firstByteMs = null
                windowStartMs = activeStreamStartMs
                windowBytes = 0
            }
        }
        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
            if (!isDesktopStream(dataSpec.uri, isNetwork) || bytesTransferred <= 0) return
            synchronized(metricsLock) {
                val now = SystemClock.elapsedRealtime()
                if (activeStreamStartMs == 0L) activeStreamStartMs = now
                if (firstByteMs == null) {
                    firstByteMs = now
                    saveMetric("streamLatencyMs", (now - activeStreamStartMs).coerceAtLeast(0))
                }
                windowBytes += bytesTransferred
                val elapsed = now - windowStartMs
                if (elapsed >= METRIC_WINDOW_MS) {
                    saveMetric("streamBytesPerSecond", (windowBytes * 1000L / elapsed).coerceAtLeast(0))
                    windowStartMs = now
                    windowBytes = 0
                }
            }
        }
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isDesktopStream(dataSpec.uri, isNetwork)) return
            synchronized(metricsLock) {
                val elapsed = SystemClock.elapsedRealtime() - windowStartMs
                if (elapsed > 0 && windowBytes > 0) saveMetric("streamBytesPerSecond", windowBytes * 1000L / elapsed)
                activeStreamStartMs = 0
            }
        }
    }

    private fun isDesktopStream(uri: Uri, isNetwork: Boolean) = isNetwork && uri.scheme == "http" &&
        (uri.path?.startsWith("/stream/") == true || uri.path?.matches(Regex("/v1/tracks/\\d+/stream")) == true)

    private fun saveMetric(key: String, value: Long) {
        getSharedPreferences(METRICS_PREFS, MODE_PRIVATE).edit()
            .putLong(key, value.coerceIn(0, 1_000_000_000L))
            .putLong("measuredAtElapsedMs", SystemClock.elapsedRealtime())
            .apply()
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        activeSignalService = this
        val cobreHttpFactory = DefaultHttpDataSource.Factory().setReadTimeoutMs(120_000).setAllowCrossProtocolRedirects(false)
        httpFactory = cobreHttpFactory
        grantSecretPrefs.registerOnSharedPreferenceChangeListener(grantSecretListener)
        audioPrefs.registerOnSharedPreferenceChangeListener(audioPrefsListener)
        audioPrefs.edit().putInt("audio_session_id", 0).putBoolean("audio_session_ready", false).putBoolean("eq_available", false)
            .putBoolean("bass_available", false).putBoolean("virtualizer_available", false).apply()
        updateGrantHeader(cobreHttpFactory)
        val compatibleAudio = CompatibleAudio(this)
        val offline = OfflineTrackStore.get(this)
        val account = CobreIdRepository(this)
        val access = getSharedPreferences("cobre-mobile-local-access", MODE_PRIVATE)
        val desktop = DesktopLibraryRepository()
        val dataSourceFactory = DefaultDataSource.Factory(this, cobreHttpFactory).setTransferListener(streamTransfers)
        val player = ExoPlayer.Builder(this).setRenderersFactory(SpectrumRenderersFactory(this, signal)).setMediaSourceFactory(DefaultMediaSourceFactory(
                androidx.media3.datasource.ResolvingDataSource.Factory(dataSourceFactory) { spec ->
                    val origin = access.getString("desktop_library_url", "").orEmpty()
                    val uri = spec.uri
                    val pairedStream = uri.desktopStreamId() != null &&
                        desktop.belongsToDesktop(uri, origin)
                    val chosen = if (pairedStream) offline.localCopy(uri, account.desktopHostId()) ?: uri else uri
                    val resolved = compatibleAudio.resolve(chosen)
                    signal.recordPreparation(uri, chosen, resolved)
                    spec.withUri(resolved)
                },
                DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
                    .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)
            ))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pausa ao desconectar o fone
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(replayGainListener)
        player.addListener(buttonsListener)
        player.addListener(object : Player.Listener {
            private var failedUri: Uri? = null
            private var retries = 0
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) { failedUri = null; retries = 0 } }
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                retryPlaybackJob?.cancel(); failedUri = null; retries = 0
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) retryPlaybackJob?.cancel()
            }
            override fun onPlayerError(error: PlaybackException) {
                val uri = player.currentMediaItem?.localConfiguration?.uri ?: return
                val origin = access.getString("desktop_library_url", "").orEmpty()
                if (uri.desktopStreamId() == null || !desktop.belongsToDesktop(uri, origin) || !player.playWhenReady) return
                val failure = playbackFailure(error)
                if (failedUri != uri) { failedUri = uri; retries = 0 }
                retryPlaybackJob?.cancel()
                val position = player.currentPosition.coerceAtLeast(0L)
                val index = player.currentMediaItemIndex
                val host = account.desktopHostId()
                val grant = account.desktopGrantId()
                fun isCurrent() = player.playWhenReady && player.currentMediaItemIndex == index &&
                    player.currentMediaItem?.localConfiguration?.uri == uri && player.playbackState == Player.STATE_IDLE &&
                    account.desktopHostId() == host && account.desktopGrantId() == grant &&
                    access.getString("desktop_library_url", "").orEmpty() == origin
                retryPlaybackJob = serviceScope.launch(Dispatchers.Main) {
                    val connection = getSystemService(ConnectivityManager::class.java)
                    if (failure == PlaybackFailure.Network && connection?.activeNetwork == null && connection != null) {
                        val deadline = SystemClock.elapsedRealtime() + 90_000L
                        while (connection.activeNetwork == null && SystemClock.elapsedRealtime() < deadline) {
                            delay(500)
                            if (!isCurrent()) return@launch
                        }
                        if (connection.activeNetwork == null) return@launch
                    }
                    while (true) {
                        delay(recoveryDelay(failure, retries++) ?: return@launch)
                        if (!isCurrent()) return@launch
                        if (failure == PlaybackFailure.Expired) {
                            try { account.refreshDesktopGrant(); updateGrantHeader(cobreHttpFactory) }
                            catch (canceled: kotlinx.coroutines.CancellationException) { throw canceled }
                            catch (denied: CobreIdException) {
                                if (denied.statusCode in setOf(401, 403, 404)) return@launch
                                continue
                            }
                            catch (_: Exception) { continue }
                        }
                        if (!isCurrent()) return@launch
                        player.seekTo(index, position)
                        player.prepare()
                        return@launch
                    }
                }
            }
        })
        player.addAnalyticsListener(audioSessionListener)
        player.addAnalyticsListener(signal.audio)
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_cobre) })
        // Mesma fábrica HTTP do áudio: capas do Desktop recebem o Authorization atual. A sessão já guarda a última capa em cache.
        val bitmapLoader = DataSourceBitmapLoader(
            MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor()), DefaultDataSource.Factory(this, cobreHttpFactory)
        )
        session = MediaSession.Builder(this, player)
            .setBitmapLoader(bitmapLoader)
            .setCallback(sessionCallback)
            .setMediaButtonPreferences(mediaButtons())
            .build()
        serviceScope.launch(Dispatchers.Main) {
            fun phoneShare() = MobileLibraryService.sharedPlayback?.takeIf {
                it.library.origin == account.serverUrl && it.email.equals(account.savedEmail, true)
            }
            fun computerLibrary(): HandoffLibrary? {
                val host = account.desktopHostId() ?: return null
                val grant = account.desktopGrantId() ?: return null
                val origin = access.getString("desktop_library_url", "").orEmpty().takeIf(String::isNotBlank) ?: return null
                return HandoffLibrary(host, grant, origin)
            }
            receiveConnectPlayback(
                player = { player },
                account = { if (account.hasSavedSession) account.serverUrl to account.savedEmail else null },
                exchange = account::exchangeConnectPlayback,
                library = select@{
                    val share = phoneShare()
                    val localTrack = share?.let { player.connectPhoneTrack(player.currentMediaItemIndex, it.library.id) }
                    if (share != null && (player.mediaItemCount == 0 || localTrack in share.tracks)) return@select share.library
                    computerLibrary() ?: share?.library
                },
                alternateLibrary = { if (it?.phone == true) computerLibrary() else phoneShare()?.library },
                resolveQueue = resolve@{ library, queue ->
                    if (library.phone) {
                        val share = MobileLibraryService.sharedPlayback?.takeIf { it.library == library } ?: return@resolve emptyList()
                        return@resolve queue.phoneTracks.map { id ->
                            mobileMediaItem(share.tracks[id] ?: return@resolve emptyList(), null)
                        }
                    }
                    val token = account.ensureDesktopGrantToken()
                    updateGrantHeader(cobreHttpFactory)
                    val entries = desktop.loadAuthorized(library.origin, token).tracks.associateBy { it.uri.desktopStreamId() }
                    queue.trackIds.map { id ->
                        val track = entries[id]?.copy(desktopHostId = library.id) ?: return@resolve emptyList()
                        mobileMediaItem(track, desktop.coverUri(track))
                    }
                },
            )
        }
        serviceScope.launch { runCatching { collections.load() } }
        serviceScope.launch(Dispatchers.Main) { collections.favoritesVersion.collect { refreshMediaButtons() } }
        grantRefreshJob = serviceScope.launch {
            while (isActive) {
                val repository=CobreIdRepository(applicationContext)
                if(repository.desktopGrantId()==null){delay(NO_GRANT_RETRY_MS);continue}
                val remaining=repository.desktopTokenExpiresAt()-System.currentTimeMillis()
                if(remaining>GRANT_REFRESH_MARGIN_MS){delay((remaining-GRANT_REFRESH_MARGIN_MS).coerceAtMost(GRANT_MAX_SLEEP_MS));continue}
                val refreshed=runCatching { repository.refreshDesktopGrant() }.isSuccess
                if(refreshed)updateGrantHeader(cobreHttpFactory) else delay(GRANT_RETRY_MS)
            }
        }
    }

    private fun applyReplayGain() {
        val player = session?.player ?: return
        if (!audioPrefs.getBoolean("replaygain_enabled", false)) {
            player.volume = 1f
            return
        }
        val adjustment = replayGain
        if (adjustment == null) {
            player.volume = 1f
            return
        }
        val requested = 10.0.pow(adjustment.gainDb / 20.0).toFloat()
        val peakLimit = adjustment.peak?.takeIf { it > 0f }?.let { .98f / it } ?: 1f
        player.volume = requested.coerceAtMost(peakLimit).coerceIn(0f, 4f)
    }

    private fun updateGrantHeader(factory: DefaultHttpDataSource.Factory?) {
        val token = CobreIdRepository(applicationContext).currentDesktopGrantToken()
        factory?.setDefaultRequestProperties(if (token.isNullOrBlank()) emptyMap() else mapOf("X-Cobre-Audio" to "android", "Authorization" to "Bearer $token"))
    }

    private fun configureEqualizer(audioSessionId: Int) {
        releaseEqualizer()
        releaseBassBoost()
        releaseVirtualizer()
        if (audioSessionId <= 0) {
            audioPrefs.edit().putInt("audio_session_id", 0).putBoolean("audio_session_ready", false).apply()
            return
        }
        audioPrefs.edit().putBoolean("audio_session_ready", true).apply()
        runCatching {
            val effect=Equalizer(0,audioSessionId)
            audioEqualizer=effect
            check(effect.hasControl()) { "Equalizer control is owned by another audio effect." }
            val range=effect.bandLevelRange
            val targets=intArrayOf(60,250,1_000,4_000,12_000)
            for(index in 0 until effect.numberOfBands.toInt()){
                val band=index.toShort()
                val frequency=(effect.getCenterFreq(band)/1_000).coerceAtLeast(1).toDouble()
                val slot=targets.indices.minBy{abs(ln(frequency/targets[it].toDouble()))}
                val milliBel=(audioPrefs.getInt("eq_band_$slot",0)*100).coerceIn(range[0].toInt(),range[1].toInt())
                effect.setBandLevel(band,milliBel.toShort())
            }
            effect.enabled=audioPrefs.getBoolean("eq_enabled",false)
            audioPrefs.edit().putBoolean("eq_available",true).apply()
        }.onFailure {
            releaseEqualizer()
            audioPrefs.edit().putBoolean("eq_available",false).apply()
        }
        configureBassBoost(audioSessionId)
        configureVirtualizer(audioSessionId)
    }

    private fun applyAudioEffectsSettings() {
        applyEqualizerSettings()
        applyBassBoostSettings()
        applyVirtualizerSettings()
    }

    private fun applyEqualizerSettings() {
        val effect=audioEqualizer ?: return
        runCatching {
            val range=effect.bandLevelRange
            val targets=intArrayOf(60,250,1_000,4_000,12_000)
            for(index in 0 until effect.numberOfBands.toInt()){
                val band=index.toShort()
                val frequency=(effect.getCenterFreq(band)/1_000).coerceAtLeast(1).toDouble()
                val slot=targets.indices.minBy{abs(ln(frequency/targets[it].toDouble()))}
                val milliBel=(audioPrefs.getInt("eq_band_$slot",0)*100).coerceIn(range[0].toInt(),range[1].toInt())
                effect.setBandLevel(band,milliBel.toShort())
            }
            effect.enabled=audioPrefs.getBoolean("eq_enabled",false)
        }.onFailure { audioPrefs.edit().putBoolean("eq_available",false).apply() }
    }

    private fun configureBassBoost(audioSessionId: Int) {
        releaseBassBoost()
        runCatching {
            val effect = BassBoost(0, audioSessionId)
            audioBassBoost = effect
            check(effect.hasControl()) { "Bass boost control is owned by another audio effect." }
            applyBassBoostSettings()
            audioPrefs.edit().putBoolean("bass_available", true).apply()
        }.onFailure {
            releaseBassBoost()
            audioPrefs.edit().putBoolean("bass_available", false).apply()
        }
    }

    private fun applyBassBoostSettings() {
        val effect = audioBassBoost ?: return
        runCatching {
            val strength = audioPrefs.getInt("bass_strength", 25).coerceIn(0, 100) * 10
            if (effect.strengthSupported) effect.setStrength(strength.toShort())
            effect.enabled = audioPrefs.getBoolean("bass_enabled", false)
        }.onFailure { audioPrefs.edit().putBoolean("bass_available", false).apply() }
    }

    private fun configureVirtualizer(audioSessionId: Int) {
        releaseVirtualizer()
        runCatching {
            val effect = Virtualizer(0, audioSessionId)
            audioVirtualizer = effect
            check(effect.hasControl()) { "Virtualizer control is owned by another audio effect." }
            applyVirtualizerSettings()
            audioPrefs.edit().putBoolean("virtualizer_available", true).apply()
        }.onFailure {
            releaseVirtualizer()
            audioPrefs.edit().putBoolean("virtualizer_available", false).apply()
        }
    }

    private fun applyVirtualizerSettings() {
        val effect = audioVirtualizer ?: return
        runCatching {
            val strength = audioPrefs.getInt("virtualizer_strength", 20).coerceIn(0, 100) * 10
            if (effect.strengthSupported) effect.setStrength(strength.toShort())
            effect.enabled = audioPrefs.getBoolean("virtualizer_enabled", false)
        }.onFailure { audioPrefs.edit().putBoolean("virtualizer_available", false).apply() }
    }

    private fun releaseEqualizer() {
        runCatching { audioEqualizer?.release() }
        audioEqualizer=null
    }

    private fun releaseBassBoost() {
        runCatching { audioBassBoost?.release() }
        audioBassBoost = null
    }

    private fun releaseVirtualizer() {
        runCatching { audioVirtualizer?.release() }
        audioVirtualizer = null
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        if (activeSignalService === this) activeSignalService = null
        grantSecretPrefs.unregisterOnSharedPreferenceChangeListener(grantSecretListener)
        audioPrefs.unregisterOnSharedPreferenceChangeListener(audioPrefsListener)
        grantRefreshJob?.cancel()
        serviceScope.cancel()
        session?.run { player.removeListener(replayGainListener); player.removeListener(buttonsListener); player.release(); release() }
        releaseEqualizer()
        releaseBassBoost()
        releaseVirtualizer()
        audioPrefs.edit().putInt("audio_session_id", 0).putBoolean("audio_session_ready", false).apply()
        session = null
        super.onDestroy()
    }

    private fun audioPathFor(track: Track): MobileSignalView? {
        val current = session?.player ?: return null
        if (current.currentMediaItem?.localConfiguration?.uri != track.uri) return null
        val preparation = signal.preparationFor(track.uri)
        val remote = signal.streams.forUri(track.uri).takeUnless {
            preparation == MobilePreparation.OFFLINE || preparation == MobilePreparation.OFFLINE_FLAC
        }
        val effects = buildList {
            if (runCatching { audioEqualizer?.enabled == true }.getOrDefault(false)) add("Equalizador")
            if (runCatching { audioBassBoost?.enabled == true }.getOrDefault(false)) add("Reforço de graves")
            if (runCatching { audioVirtualizer?.enabled == true }.getOrDefault(false)) add("Virtualização")
            if (audioPrefs.getBoolean("replaygain_enabled", false) && replayGain != null) add("ReplayGain")
        }
        return MobileSignalView(
            source = remote?.source, pipeline = signal.audio.forItem(current.currentMediaItem?.mediaId),
            output = signal.audio.output, activeDevice = signal.activeDevice(),
            preparation = preparation?.label ?: when {
                remote?.converted == true -> "Convertido para FLAC no Desktop"
                remote?.converted == false -> "Transmitido pelo Desktop no formato original"
                track.uri.scheme == "file" && track.sourceUri != null -> "Cópia offline"
                else -> null
            },
            effects = effects,
        )
    }

    companion object {
        @Volatile private var activeSignalService: PlaybackService? = null
        internal fun isRunning(): Boolean = activeSignalService != null
        internal fun audioPath(track: Track): MobileSignalView? = activeSignalService?.audioPathFor(track)

        const val METRICS_PREFS = "cobre-stream-metrics"
        const val AUDIO_PREFS = "cobre-mobile-audio"
        const val METRIC_WINDOW_MS = 5_000L
        const val METRICS_MAX_AGE_MS = 120_000L
        const val GRANT_REFRESH_MARGIN_MS = 3 * 60_000L
        const val GRANT_MAX_SLEEP_MS = 5 * 60_000L
        const val GRANT_RETRY_MS = 30_000L
        const val NO_GRANT_RETRY_MS = 60_000L
    }
}

internal const val CMD_FAVORITE = "app.cobre.FAVORITE"
internal const val CMD_SHUFFLE = "app.cobre.SHUFFLE"
