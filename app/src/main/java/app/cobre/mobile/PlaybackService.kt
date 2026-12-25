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
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Tracks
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
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import android.os.Bundle
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ln

/** Reprodução em segundo plano, notificação, tela de bloqueio, Android Auto, widget e controles do sistema (MediaSession). */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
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
    /** Volume da faixa atual antes do temporizador; 1 é o volume original. */
    private var levelled = 1f
    private var sleepVolume = 1f
    private var sleepJob: Job? = null
    private var measuring: Track? = null
    private val loudness by lazy { LoudnessStore(this) }
    private val screens = HashSet<MediaSession.ControllerInfo>()
    private var widgetCover: Pair<Any?, android.graphics.Bitmap?>? = null
    private val signal = MobileSignalSession()
    private val audioPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "eq_enabled" || key?.startsWith("eq_band_") == true || key == "bass_enabled" || key == "bass_strength" || key == "virtualizer_enabled" || key == "virtualizer_strength") applyAudioEffectsSettings()
        if (key == "replaygain_enabled") applyReplayGain()
    }
    private val replayGainListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            finishMeasuring()
            replayGain = null
            applyReplayGain()
        }

        // As marcas de volume vêm junto com o formato da faixa, não durante a reprodução.
        override fun onTracksChanged(tracks: Tracks) {
            val metadata = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
                .flatMap { group -> (0 until group.length).filter(group::isTrackSelected).mapNotNull { group.getTrackFormat(it).metadata } }
            metadata.firstNotNullOfOrNull(::replayGainAdjustment)?.let { replayGain = it }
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

    private val catalog by lazy { CarCatalog(this, collections) }

    /** Carro, assistente, relógio e o próprio sistema podem ver a biblioteca; outros apps, só controlar a reprodução. */
    private fun mayBrowse(controller: MediaSession.ControllerInfo) =
        controller.isTrusted || controller.packageName == packageName || controller.packageName in LIBRARY_BROWSERS

    private fun <T> answer(fallback: T, work: suspend () -> T): ListenableFuture<T> = SettableFuture.create<T>().also { future ->
        serviceScope.launch {
            var result = fallback
            try { result = work() }
            catch (canceled: kotlinx.coroutines.CancellationException) { throw canceled }
            catch (_: Exception) { /* responde com o valor neutro */ }
            finally { future.set(result) }
        }
    }

    private val covers by lazy { CoverArtworkRepository(applicationContext) }
    private val desktopCovers = DesktopLibraryRepository()
    private fun queueItem(track: Track): MediaItem = mobileMediaItem(track,
        runCatching { covers.coverFile(track)?.let(Uri::fromFile) ?: desktopCovers.coverUri(track) }.getOrNull())

    private suspend fun requestedQueue(item: MediaItem): CarQueue? {
        val spoken = item.requestMetadata.searchQuery
        return if (spoken != null) catalog.queueForSearch(spoken) else catalog.queue(item.mediaId)
    }

    private fun items(queue: CarQueue, positionMs: Long = 0) =
        MediaSession.MediaItemsWithStartPosition(queue.tracks.map(::queueItem), queue.index, positionMs)

    private val sessionCallback = object : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            if (controller.connectionHints.getBoolean(HINT_SCREEN) && controller.packageName == packageName) screens.add(controller)
            val base = if (mayBrowse(controller)) MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                else MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
            val commands = base.buildUpon()
                .add(SessionCommand(CMD_FAVORITE, Bundle.EMPTY))
                .add(SessionCommand(CMD_SHUFFLE, Bundle.EMPTY))
                .apply { if (controller.packageName == packageName) add(SessionCommand(CMD_PLAY_NEXT, Bundle.EMPTY)) }
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setMediaButtonPreferences(mediaButtons())
                .build()
        }

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) { screens.remove(controller) }

        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> {
            val extras = Bundle().apply {
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            }
            return Futures.immediateFuture(LibraryResult.ofItem(catalog.root(), LibraryParams.Builder().setExtras(extras).build()))
        }

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> =
            answer(LibraryResult.ofError(SessionError.ERROR_UNKNOWN)) {
                catalog.item(mediaId)?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            }

        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int,
                                   params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            answer(LibraryResult.ofError(SessionError.ERROR_UNKNOWN)) {
                catalog.children(parentId)?.let { LibraryResult.ofItemList(it.page(page, pageSize), params) }
                    ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            }

        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?): ListenableFuture<LibraryResult<Void>> {
            serviceScope.launch {
                val found = runCatching { catalog.search(query).size }.getOrDefault(0)
                withContext(Dispatchers.Main) { session.notifySearchResultChanged(browser, query, found, params) }
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int,
                                       params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            answer(LibraryResult.ofError(SessionError.ERROR_UNKNOWN)) { LibraryResult.ofItemList(catalog.search(query).page(page, pageSize), params) }

        /** Itens da tela do Cobre já trazem o endereço da música; os do carro trazem só o identificador. */
        override fun onAddMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> {
            if (mediaItems.all { it.localConfiguration != null }) return Futures.immediateFuture(mediaItems)
            return answer(mutableListOf()) {
                mediaItems.flatMapTo(mutableListOf()) { item ->
                    if (item.localConfiguration != null) listOf(item)
                    else requestedQueue(item)?.let { queue ->
                        if (CarNode.parseTrack(item.mediaId) != null) listOf(queueItem(queue.tracks[queue.index])) else queue.tracks.map(::queueItem)
                    }.orEmpty()
                }
            }
        }

        override fun onSetMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int,
                                     startPositionMs: Long): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val single = mediaItems.singleOrNull()?.takeIf { it.localConfiguration == null }
                ?: return super.onSetMediaItems(session, controller, mediaItems, startIndex, startPositionMs)
            return answer(MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET)) {
                items(checkNotNull(requestedQueue(single)), startPositionMs)
            }
        }

        @Deprecated("A versão com três argumentos chama esta.")
        override fun onPlaybackResumption(session: MediaSession, controller: MediaSession.ControllerInfo): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            SettableFuture.create<MediaSession.MediaItemsWithStartPosition>().also { future ->
                serviceScope.launch {
                    val saved = PlaybackMemory.read(applicationContext)
                    if (saved == null) future.setException(UnsupportedOperationException("Nada para retomar"))
                    else future.set(items(CarQueue(saved.tracks, saved.currentIndex), saved.positionMs))
                }
            }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            val player = session.player
            when (customCommand.customAction) {
                CMD_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                CMD_FAVORITE -> currentTrack(player)?.let { track -> serviceScope.launch { runCatching { collections.toggleFavorite(track) } } }
                CMD_PLAY_NEXT -> serviceScope.launch(Dispatchers.Main) {
                    val size = args.getInt("size")
                    // O pedido pode chegar antes de as faixas entrarem na fila.
                    repeat(40) { if (player.mediaItemCount < size) delay(25) }
                    if (player is ExoPlayer && player.mediaItemCount == size) placeNext(player, args.getInt("index"), args.getInt("count"))
                }
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /** O aleatório espalha as faixas novas; aqui elas voltam para logo depois da atual. */
    private fun placeNext(player: ExoPlayer, index: Int, count: Int) {
        val size = player.mediaItemCount
        if (index < 0 || count < 1 || index + count > size) return
        val order = ArrayList<Int>(size)
        val timeline = player.currentTimeline
        var at = timeline.getFirstWindowIndex(true)
        while (at != C.INDEX_UNSET && order.size < size) { order += at; at = timeline.getNextWindowIndex(at, Player.REPEAT_MODE_OFF, true) }
        val next = nextInOrder(order, player.currentMediaItemIndex, index until index + count)
        if (next.size == size) player.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(next.toIntArray(), System.nanoTime()))
    }

    private fun currentTrack(player: Player): Track? = player.currentMediaItem?.takeIf { it.localConfiguration != null }?.toTrack()
        ?.let { track -> if (track.durationMs > 0) track else track.copy(durationMs = player.duration.coerceAtLeast(0)) }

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
        player.addListener(backgroundListener)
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
        session = MediaLibrarySession.Builder(this, player, sessionCallback)
            .setBitmapLoader(bitmapLoader)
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
        serviceScope.launch(Dispatchers.Main) { SleepTimer.state.collect(::followSleepTimer) }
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

    /** Com a normalização ligada: marca do arquivo, depois a medição do Cobre, depois um palpite até a faixa ser medida. */
    private fun applyReplayGain() {
        val player = session?.player ?: return
        if (!audioPrefs.getBoolean("replaygain_enabled", false)) {
            LoudnessBus.enabled = false; measuring = null
            return setLevel(1f)
        }
        replayGain?.let {
            LoudnessBus.enabled = false; measuring = null
            return setLevel(levelVolume(it.gainDb, it.peak))
        }
        val item = player.currentMediaItem ?: return setLevel(1f)
        val track = currentTrack(player) ?: return setLevel(1f)
        if (measuring?.uri == track.uri) return
        measuring = track
        serviceScope.launch(Dispatchers.Main) {
            val (known, guess) = withContext(Dispatchers.IO) {
                runCatching { loudness.read(track.libraryIdentity()) to loudness.guess(track.albumGroupKey()) }.getOrDefault(null to FIRST_LISTEN_DB)
            }
            if (measuring !== track || replayGain != null || session?.player?.currentMediaItem != item) return@launch
            setLevel(if (known != null) levelVolume(known.gainDb, known.peak) else levelVolume(guess, null))
            LoudnessBus.enabled = known == null || known.heard < .8f
        }
    }

    /** Guarda a medição quando pelo menos metade da faixa foi ouvida. */
    private fun finishMeasuring() {
        val track = measuring ?: return
        measuring = null
        val reading = LoudnessBus.take() ?: return
        val part = reading.seconds * 1000 / track.durationMs.coerceAtLeast(1)
        if (track.durationMs < 5_000 || part < .5f || reading.peak <= 0f) return
        CoroutineScope(Dispatchers.IO).launch { // termina mesmo se o serviço estiver sendo encerrado
            val lufs = reading.lufs() ?: return@launch
            runCatching {
                loudness.save(track.libraryIdentity(), track.albumGroupKey(),
                    MeasuredLoudness((REFERENCE_LUFS - lufs).toFloat(), reading.peak, part.coerceAtMost(1f)))
            }
        }
    }

    private fun setLevel(value: Float) { levelled = value; applyVolume() }
    private fun applyVolume() { session?.player?.volume = levelled * sleepVolume }

    private fun followSleepTimer(mode: SleepMode?) {
        val player = session?.player as? ExoPlayer ?: return
        sleepJob?.cancel()
        sleepVolume = 1f; applyVolume()
        player.pauseAtEndOfMediaItems = mode == SleepMode.EndOfTrack
        if (mode is SleepMode.At) sleepJob = serviceScope.launch(Dispatchers.Main) {
            while (true) {
                val left = mode.remainingMs()
                if (left <= 0) break
                if (left > SleepTimer.FADE_MS) { delay(left - SleepTimer.FADE_MS); continue }
                sleepVolume = sleepFade(left); applyVolume()
                delay(250)
            }
            player.pause()
            SleepTimer.finish(mode) // o volume volta ao normal ao receber o estado vazio
        }
    }

    /** Sem a tela do Cobre aberta (carro, fone, widget), o serviço guarda a fila e o histórico. */
    private val backgroundListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_METADATA_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) updateWidget()
            if (screens.isNotEmpty()) return
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED) && player.isPlaying || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) && player.isPlaying) {
                currentTrack(player)?.let { track -> serviceScope.launch { runCatching { collections.recordPlayed(track) } } }
            }
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_TIMELINE_CHANGED)) rememberQueue(player)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) SleepTimer.finish(SleepMode.EndOfTrack)
        }
    }

    private fun rememberQueue(player: Player) {
        if (player.mediaItemCount == 0) return
        val tracks = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toTrack() }
        val saved = SavedPlayback(tracks, player.currentMediaItemIndex.coerceAtLeast(0), player.currentPosition.coerceAtLeast(0),
            player.shuffleModeEnabled, player.repeatMode)
        serviceScope.launch { runCatching { PlaybackMemory.save(applicationContext, saved) } }
    }

    private fun widgetState(player: Player) = WidgetState(
        player.mediaMetadata.title?.toString().orEmpty().ifBlank { "Cobre" },
        player.mediaMetadata.artist?.toString().orEmpty(), player.isPlaying, player.mediaItemCount > 0)

    private fun updateWidget() {
        val current = session ?: return
        val player = current.player
        if (player.mediaItemCount == 0 || !CobreWidget.inUse(this)) return
        val cover = widgetCover?.takeIf { it.first == player.currentMediaItem?.mediaId }
        CobreWidget.show(this, widgetState(player), cover?.second)
        if (cover?.second != null) return
        val id = player.currentMediaItem?.mediaId
        val loading = runCatching { current.bitmapLoader.loadBitmapFromMetadata(player.mediaMetadata) }.getOrNull() ?: return
        loading.addListener({
            val bitmap = runCatching { loading.get() }.getOrNull()?.let(CobreWidget::shrink)
            if (session?.player?.currentMediaItem?.mediaId != id) return@addListener
            widgetCover = id to bitmap
            serviceScope.launch { CobreWidget.rememberCover(applicationContext, bitmap) }
            session?.player?.let { CobreWidget.show(this, widgetState(it), bitmap) }
        }, androidx.core.content.ContextCompat.getMainExecutor(this))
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
        finishMeasuring()
        LoudnessBus.enabled = false
        SleepTimer.cancel()
        session?.player?.let { if (it.mediaItemCount > 0 && CobreWidget.inUse(this)) CobreWidget.show(this, widgetState(it).copy(playing = false), widgetCover?.second) }
        grantSecretPrefs.unregisterOnSharedPreferenceChangeListener(grantSecretListener)
        audioPrefs.unregisterOnSharedPreferenceChangeListener(audioPrefsListener)
        grantRefreshJob?.cancel()
        serviceScope.cancel()
        session?.run { player.removeListener(replayGainListener); player.removeListener(buttonsListener); player.removeListener(backgroundListener); player.release(); release() }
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
            if (audioPrefs.getBoolean("replaygain_enabled", false)) add(if (replayGain != null) "ReplayGain" else "Volume nivelado")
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
        internal fun hasQueue(): Boolean = (activeSignalService?.session?.player?.mediaItemCount ?: 0) > 0
        internal fun refreshWidget(): Boolean {
            val service = activeSignalService ?: return false
            if ((service.session?.player?.mediaItemCount ?: 0) == 0) return false
            service.updateWidget()
            return true
        }
        internal fun skip(forward: Boolean): Boolean {
            val player = activeSignalService?.session?.player?.takeIf { it.mediaItemCount > 0 } ?: return false
            if (forward) player.seekToNext() else player.seekToPrevious()
            return true
        }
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

/** Marca a conexão da tela do Cobre, que já cuida da fila e do histórico. */
internal const val HINT_SCREEN = "app.cobre.tela"
private val LIBRARY_BROWSERS = setOf("com.google.android.projection.gearhead", "com.google.android.googlequicksearchbox",
    "com.google.android.carassistant", "com.google.android.wearable.app", "com.android.systemui", "com.android.bluetooth")

private fun List<MediaItem>.page(page: Int, size: Int): List<MediaItem> {
    if (page < 0 || size < 1) return this
    val from = page.toLong() * size
    return if (from >= this.size) emptyList() else subList(from.toInt(), minOf(from + size, this.size.toLong()).toInt())
}

internal fun nextInOrder(order: List<Int>, current: Int, added: IntRange): List<Int> {
    val rest = order.filter { it !in added }
    val at = rest.indexOf(current) + 1
    return rest.take(at) + added + rest.drop(at)
}

internal const val CMD_PLAY_NEXT = "app.cobre.EM_SEGUIDA"
internal const val CMD_FAVORITE = "app.cobre.FAVORITE"
internal const val CMD_SHUFFLE = "app.cobre.SHUFFLE"
