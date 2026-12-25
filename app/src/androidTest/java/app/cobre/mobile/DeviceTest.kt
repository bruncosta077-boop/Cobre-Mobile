@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package app.cobre.mobile

import android.Manifest
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaBrowser
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.pow

/** Usa o Cobre num Android de verdade: biblioteca, carro, retomada, temporizador, volume, widget, playlists e telas. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    @get:Rule val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        *listOfNotNull(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE,
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null).toTypedArray())

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext
    private var browser: MediaBrowser? = null

    private fun <T> main(work: () -> T): T { var value: Result<T>? = null; instrumentation.runOnMainSync { value = runCatching(work) }; return value!!.getOrThrow() }
    private fun until(what: String, seconds: Int = 15, check: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + seconds * 1000L
        while (!main(check)) { assertTrue("Tempo esgotado: $what", SystemClock.elapsedRealtime() < end); Thread.sleep(100) }
    }
    private fun <T> wait(future: ListenableFuture<T>): T = future.get(20, TimeUnit.SECONDS)
    private fun say(text: String) { Log.i("COBRE-TESTE", text) }

    @Before fun music() {
        context.getSharedPreferences(PlaybackService.AUDIO_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        val songs = runBlocking { LocalLibrary(context).load() }.filter { it.album == "Disco Órgão" }
        if (songs.size == 3) return
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        for (name in listOf("1.mp3", "2.mp3", "3.mp3")) {
            val uri = context.contentResolver.insert(collection, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Music/Cobre/Disco"); put(MediaStore.MediaColumns.IS_PENDING, 1)
            })!!
            context.contentResolver.openOutputStream(uri)!!.use { out -> instrumentation.context.assets.open(name).use { it.copyTo(out) } }
            context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }
        until("músicas indexadas", 30) { runBlocking { LocalLibrary(context).load() }.count { it.album == "Disco Órgão" && it.durationMs > 0 } == 3 }
    }

    @After fun release() {
        main { SleepTimer.cancel(); browser?.run { stop(); clearMediaItems() } }
        closeEverything()
        PlaybackMemory.prefs(context).edit().clear().commit()
    }

    private fun closeEverything() {
        main { browser?.release() }
        browser = null
        main {
            val open = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
            androidx.test.runner.lifecycle.Stage.entries.filter { it != androidx.test.runner.lifecycle.Stage.DESTROYED }
                .flatMap(open::getActivitiesInStage).forEach { it.finish() }
        }
        Thread.sleep(500)
        // O Android se conecta por um tempo ao serviço para montar o cartão de retomar a música.
        val start = SystemClock.elapsedRealtime()
        until("serviço encerrado", 90) { context.stopService(Intent(context, PlaybackService::class.java)); !PlaybackService.isRunning() }
        (SystemClock.elapsedRealtime() - start).let { if (it > 3_000) say("serviço encerrado em $it ms") }
    }

    private fun connect(): MediaBrowser {
        val future = main { MediaBrowser.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync() }
        return wait(future).also { browser = it }
    }
    private fun MediaBrowser.children(id: String): List<MediaItem> {
        val result = wait(main { getChildren(id, 0, 500, null) })
        assertEquals("$id: código ${result.resultCode}", 0, result.resultCode)
        return result.value!!
    }
    private fun MediaBrowser.play(id: String) {
        main { setMediaItem(MediaItem.Builder().setMediaId(id).build()); prepare(); play() }
        until("tocar $id") { isPlaying }
    }
    private fun album(car: MediaBrowser) = car.children(CarNode.ALBUMS).single { it.mediaMetadata.title == "Disco Órgão" }

    @Test fun carroNavegaTocaEMostraCapas() {
        val car = connect()
        assertEquals(CarNode.ROOT, wait(main { car.getLibraryRoot(null) }).value!!.mediaId)
        assertEquals(listOf("Início", "Álbuns", "Artistas", "Playlists"), car.children(CarNode.ROOT).map { it.mediaMetadata.title.toString() })
        val album = album(car)
        val cover = context.contentResolver.openInputStream(album.mediaMetadata.artworkUri!!)!!.use(BitmapFactory::decodeStream)
        assertTrue("capa ${cover.width}", cover.width in 100..640)
        val forged = album.mediaMetadata.artworkUri!!.buildUpon().path("/celular/1/00000000000000000000000000000000").build()
        assertTrue("endereço inventado foi aceito", runCatching { context.contentResolver.openInputStream(forged) }.isFailure)
        val songs = car.children(album.mediaId)
        assertEquals(listOf("Início", "Árvore", "Fim"), songs.map { it.mediaMetadata.title.toString() })
        car.play(songs[1].mediaId)
        main { assertEquals(3, car.mediaItemCount); assertEquals(1, car.currentMediaItemIndex); assertEquals("Árvore", car.mediaMetadata.title.toString()) }
        main { car.seekToNext() }
        runCatching { until("próxima faixa") { car.mediaMetadata.title.toString() == "Fim" && car.isPlaying } }
            .onFailure { throw AssertionError(main { "próxima: ${car.mediaMetadata.title} estado ${car.playbackState} tocando ${car.isPlaying} erro ${car.playerError}" }) }
        assertEquals(1, car.children(CarNode.artist("Banda Ação")).size)
        until("fila guardada") { PlaybackMemory.read(context)?.let { it.tracks.size == 3 && it.currentIndex == 2 } == true }
        until("histórico guardado") { LibraryCollections.get(context).history.any { it.title == "Árvore" } }
    }

    @Test fun carroAntigoTambemEnxerga() {
        val seen = CountDownLatch(1); var names = emptyList<String>(); lateinit var old: android.media.browse.MediaBrowser
        main {
            old = android.media.browse.MediaBrowser(context, ComponentName(context, PlaybackService::class.java), object : android.media.browse.MediaBrowser.ConnectionCallback() {
                override fun onConnected() = old.subscribe(old.root, object : android.media.browse.MediaBrowser.SubscriptionCallback() {
                    override fun onChildrenLoaded(id: String, children: MutableList<android.media.browse.MediaBrowser.MediaItem>) {
                        names = children.map { it.description.title.toString() }; seen.countDown()
                    }
                })
            }, null).also { it.connect() }
        }
        assertTrue("sem resposta", seen.await(20, TimeUnit.SECONDS))
        main { old.disconnect() }
        assertEquals(listOf("Início", "Álbuns", "Artistas", "Playlists"), names)
    }

    @Test fun buscaFalada() {
        val car = connect()
        main {
            car.setMediaItem(MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery("arvore").build()).build())
            car.prepare(); car.play()
        }
        until("tocar pela busca") { car.isPlaying && car.mediaMetadata.title.toString() == "Árvore" }
        wait(main { car.search("banda acao", null) })
        val found = wait(main { car.getSearchResult("banda acao", 0, 50, null) }).value!!
        assertEquals("Banda Ação", found.first().mediaMetadata.title.toString())
    }

    @Test fun retomaPeloBotaoDoFone() {
        val car = connect()
        car.play(CarNode.track(album(car).mediaId, 1))
        main { car.pause() }
        until("fila guardada") { PlaybackMemory.exists(context) }
        // Com a tela já parada e bem na hora em que ela está abrindo e restaurando a fila.
        for (delay in listOf(3_000L, 0L, 400L, 900L)) {
            closeEverything()
            openApp()
            Thread.sleep(delay)
            context.sendBroadcast(playButton())
            until("serviço de volta ($delay)") { PlaybackService.isRunning() }
            val again = connect()
            until("retomar ($delay)", 20) { again.isPlaying && again.mediaMetadata.title.toString() == "Árvore" }
            main { again.pause() }
            until("fila guardada de novo") { PlaybackMemory.exists(context) }
        }
        Thread.sleep(6_000) // o Android fecha o app aqui se o serviço não cumpriu o combinado
    }

    @Test fun botaoDoFoneSemFilaNaoFechaOApp() {
        openApp()
        until("tela conectada") { PlaybackService.isRunning() }
        context.sendBroadcast(playButton())
        Thread.sleep(12_000)
        main { assertTrue(!PlaybackService.hasQueue()) }
    }

    private fun playButton() = Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(context, ResumeReceiver::class.java))
        .putExtra(Intent.EXTRA_KEY_EVENT, android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY))

    @Test fun temporizadorParaEDevolveOVolume() {
        val car = connect(); val album = album(car).mediaId
        car.play(CarNode.track(album, 0))
        main { SleepTimer.startMs(4_000) }
        until("volume baixando") { car.volume < .15f }
        until("parar") { !car.playWhenReady && SleepTimer.state.value == null }
        until("volume de volta") { car.volume > .99f }
        car.play(CarNode.track(album, 0))
        main { SleepTimer.atEndOfTrack(); car.seekTo(9_000) }
        until("parar no fim da faixa", 20) { !car.playWhenReady && SleepTimer.state.value == null }
        main { assertTrue("começou outra faixa: ${car.currentPosition}", car.currentMediaItemIndex == 0 || car.currentPosition < 500) }
    }

    @Test fun volumeUsaATagOuAMedicao() {
        context.getSharedPreferences(PlaybackService.AUDIO_PREFS, Context.MODE_PRIVATE).edit().putBoolean("replaygain_enabled", true).commit()
        context.deleteDatabase("cobre-loudness.db")
        val car = connect(); val album = album(car).mediaId
        val tagged = 10.0.pow(-8 / 20.0).toFloat()
        car.play(CarNode.track(album, 1))
        until("volume da tag") { kotlin.math.abs(car.volume - tagged) < .01f }
        car.play(CarNode.track(album, 0))
        until("palpite na primeira vez") { car.volume in .3f..(.9f) && kotlin.math.abs(car.volume - tagged) > .02f }
        until("faixa seguinte", 30) { car.currentMediaItemIndex == 1 }
        val first = runBlocking { LocalLibrary(context).load() }.single { it.title == "Início" }
        var measured: MeasuredLoudness? = null
        until("medição guardada") { LoudnessStore(context).use { it.read(first.libraryIdentity()) }.also { measured = it } != null }
        say("medido $measured")
        assertEquals(LOUD_GAIN, measured!!.gainDb, 1f)
        car.play(CarNode.track(album, 0))
        until("usa a medição") { kotlin.math.abs(car.volume - levelVolume(measured!!.gainDb, measured!!.peak)) < .01f }
    }

    @Test fun tocaEmSeguidaComAleatorio() {
        openApp()
        val tracks = runBlocking { LocalLibrary(context).load() }.filter { it.album == "Disco Órgão" }.sortedBy { it.trackNumber }
        val player = main { PlayerController(context) }
        main { player.play(tracks + tracks + tracks) }
        until("tocar") { player.state.value.playing }
        main { player.toggleShuffle() }
        until("aleatório") { player.state.value.shuffleEnabled }
        repeat(3) {
            main { player.playNext(listOf(tracks[2].copy(title = "Escolhida $it"))) }
            Thread.sleep(600)
            main { player.next() }
            until("em seguida toca a escolhida $it") { player.state.value.title == "Escolhida $it" }
        }
        main { player.clearQueue(); player.release() }
    }

    @Test fun widgetMostraEControla() {
        val state = WidgetState("Árvore", "Banda Ação", playing = true, hasQueue = true)
        val cover = instrumentation.context.assets.open("1.mp3").use { input ->
            val file = File(context.cacheDir, "t.mp3").apply { outputStream().use(input::copyTo) }
            android.media.MediaMetadataRetriever().run { setDataSource(file.path); embeddedPicture!!.also { release() } }
        }.let { CobreWidget.shrink(BitmapFactory.decodeByteArray(it, 0, it.size)) }
        assertEquals(256, cover.width)
        main {
            val view = CobreWidget.views(context, state, cover).apply(context, FrameLayout(context))
            assertEquals("Árvore", view.findViewById<TextView>(R.id.widget_title).text.toString())
            assertEquals(View.VISIBLE, view.findViewById<View>(R.id.widget_next).visibility)
            val empty = CobreWidget.views(context, WidgetState("Cobre", "", false, false), null).apply(context, FrameLayout(context))
            assertEquals(View.GONE, empty.findViewById<View>(R.id.widget_play).visibility)
        }
        val car = connect()
        car.play(CarNode.track(album(car).mediaId, 0))
        context.sendBroadcast(Intent(context, CobreWidget::class.java).setAction("app.cobre.mobile.widget.PROXIMA"))
        until("widget avança") { car.mediaMetadata.title.toString() == "Árvore" }
    }

    @Test fun playlistsVaoEVoltam() = runBlocking {
        val collections = LibraryCollections.get(context).also { it.load() }
        collections.playlists.toList().forEach { collections.deletePlaylist(it.name) }
        val library = LocalLibrary(context).load().filter { it.album == "Disco Órgão" }.sortedBy { it.trackNumber }
        assertTrue(library[0].playlistCandidate().path, library[0].playlistCandidate().path == "/storage/emulated/0/Music/Cobre/Disco/1.mp3")
        assertTrue(collections.savePlaylist("Viagem", listOf(library[2], library[0])))
        assertEquals(1, collections.addToPlaylist("Viagem", listOf(library[0], library[1])))
        assertTrue(collections.editPlaylist("Viagem", "Estrada", collections.playlists.single().tracks.reversed()))
        assertEquals(listOf("Árvore", "Início", "Fim"), collections.playlists.single().tracks.map { it.title })
        val file = File(context.cacheDir, "estrada.m3u8")
        file.writeText(PlaylistFile.format("Estrada", collections.playlists.single().tracks.map { saved -> library.first { it.uri == saved.uri }.playlistCandidate() }) + "#EXTINF:100,Ninguém - Sumiu\nC:\\x\\sumiu.mp3\n")
        val read = readPlaylistFile(context, Uri.fromFile(file), library, "x")
        assertEquals(listOf("Árvore", "Início", "Fim"), read.tracks.map { it.title })
        assertEquals(listOf("Ninguém - Sumiu"), read.missing)
        assertTrue(collections.savePlaylist("Outra", read.tracks))
        assertTrue(!collections.editPlaylist("Outra", "estrada"))
        collections.deletePlaylist("Outra")
    }

    private fun openApp(): UiDevice {
        val device = UiDevice.getInstance(instrumentation)
        context.startActivity(context.packageManager.getLaunchIntentForPackage(context.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
        for (attempt in 1..12) { // o lançador do emulador às vezes trava e põe um aviso por cima
            if (device.wait(Until.hasObject(By.pkg(context.packageName).depth(0)), 4_000)) break
            (device.findObject(By.text("Close app")) ?: device.findObject(By.text("Wait")))?.click()
        }
        if (!device.hasObject(By.pkg(context.packageName).depth(0)))
            throw AssertionError("o app não abriu; na frente: ${device.currentPackageName} " + device.findObjects(By.textContains("")).mapNotNull { runCatching { it.text }.getOrNull() }.take(8))
        return device
    }

    /** O texto nem sempre recebe o toque: sobe até quem recebe. */
    private fun tap(node: androidx.test.uiautomator.UiObject2) {
        var target: androidx.test.uiautomator.UiObject2? = node
        while (target != null && !target.isClickable) target = target.parent
        (target ?: node).click()
    }

    private fun picture(device: UiDevice, name: String) {
        Thread.sleep(1_200)
        val folder = File(context.getExternalFilesDir(null), "telas").apply { mkdirs() }
        device.takeScreenshot(File(folder, "$name.png"), .5f, 80)
        // Um resumo em texto da tela também sai no registro do teste.
        val texts = device.findObjects(By.pkg(context.packageName)).mapNotNull { node ->
            runCatching { (node.text ?: node.contentDescription)?.takeIf(String::isNotBlank)?.let { "$it@${node.visibleBounds.toShortString()}" } }.getOrNull()
        }
        texts.chunked(12).forEach { say("$name: " + it.joinToString(" | ")) }
    }

    @Test fun telasAbrem() {
        runBlocking { LibraryCollections.get(context).run { load(); if (playlists.none { it.name == "Estrada" }) savePlaylist("Estrada", LocalLibrary(context).load().filter { it.album == "Disco Órgão" }) } }
        val device = openApp()
        assertNotNull("álbum na tela", device.wait(Until.findObject(By.textContains("Disco Órgão")), 25_000))
        picture(device, "1-biblioteca")
        tap(device.findObject(By.textContains("Disco Órgão")))
        device.wait(Until.hasObject(By.text("Reproduzir")), 10_000)
        device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 30)
        val song = device.wait(Until.findObject(By.text("Árvore")), 10_000)
        picture(device, "2-album")
        assertNotNull("faixa na tela", song)
        tap(song)
        until("tocar pela tela", 20) { PlaybackService.isRunning() }
        picture(device, "3-tocando")
        val mini = device.wait(Until.findObject(By.desc("Pausar")), 5_000)
        assertNotNull("miniplayer", mini)
        device.click(device.displayWidth / 3, mini.visibleCenter.y)
        val more = device.wait(Until.findObject(By.text("MAIS")), 8_000)
        picture(device, "3b-player")
        assertNotNull("player aberto", more)
        tap(more)
        assertNotNull("temporizador no menu", device.wait(Until.findObject(By.text("Temporizador para dormir")), 5_000)?.also(::tap))
        assertNotNull("opções do temporizador", device.wait(Until.findObject(By.text("30 minutos")), 5_000))
        picture(device, "3c-temporizador")
        tap(device.findObject(By.text("30 minutos")))
        until("temporizador ligado") { SleepTimer.state.value is SleepMode.At }
        device.pressBack()
        device.wait(Until.hasObject(By.text("Reproduzir")), 5_000)
        device.pressBack()
        (device.wait(Until.findObject(By.descContains("coleção")), 3_000) ?: device.findObject(By.textContains("Coleç")))?.let(::tap)
        picture(device, "4-colecao")
        var list = device.wait(Until.findObject(By.text("Estrada")), 2_000)
        repeat(4) {
            if (list == null) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 30)
                list = device.wait(Until.findObject(By.text("Estrada")), 2_000)
            }
        }
        assertNotNull("playlist na tela", list)
        tap(list!!)
        picture(device, "5-playlist")
        val row = device.wait(Until.findObject(By.desc("Ações de Árvore")), 3_000)
        if (row == null) { // diferencia “não abriu” de “abriu fora da tela”
            device.swipe(device.displayWidth / 2, device.displayHeight * 2 / 3, device.displayWidth / 2, device.displayHeight / 3, 30)
            picture(device, "5b-playlist-rolada")
        }
        val action = row ?: device.wait(Until.findObject(By.desc("Ações de Árvore")), 3_000)
        assertNotNull("faixas da playlist", action)
        tap(action!!)
        val remove = device.wait(Until.findObject(By.text("Tirar da playlist")), 5_000)
        assertNotNull("menu da faixa", remove)
        picture(device, "6-menu-da-faixa")
        tap(remove)
        until("faixa tirada") { LibraryCollections.get(context).playlists.single { it.name == "Estrada" }.tracks.none { it.title == "Árvore" } }
        assertTrue("o app fechou", device.hasObject(By.pkg(context.packageName).depth(0)))
        assertNull("mensagem de erro", device.findObject(By.textContains("parou de funcionar")))
    }

    private companion object { const val LOUD_GAIN = -3.8f }
}
