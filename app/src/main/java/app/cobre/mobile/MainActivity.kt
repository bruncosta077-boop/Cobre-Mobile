package app.cobre.mobile

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.media.AudioManager
import android.content.pm.PackageManager
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

internal val Bg=Color(0xFF10100F); internal val Panel=Color(0xFF191816); internal val CardBg=Color(0xFF211F1D)
internal val Line=Color(0xFF302C28); internal val Tx=Color(0xFFECE6DF); internal val Mu=Color(0xFF9B938B)
internal val Green=Color(0xFF7EB783)
internal enum class Page { Library, Queue, Collections, Account, Settings }
internal enum class LibraryTab { Albums, Artists, Tracks }
internal enum class LibrarySource(val label:String) { All("Tudo"), Phone("Celular"), Desktop("Computador"), Downloaded("Baixadas") }
internal class IdentityKey(vararg private val values:Any?){
    override fun equals(other:Any?)=other is IdentityKey&&values.size==other.values.size&&values.indices.all{values[it]===other.values[it]}
    override fun hashCode()=values.fold(1){hash,value->31*hash+System.identityHashCode(value)}
}
data class AccountUi(val signedIn:Boolean=false,val email:String="",val devices:List<CobreDevice> = emptyList(),val busy:Boolean=false,val message:String="",val error:Boolean=false,val serverReady:Boolean?=null,val sessionSaved:Boolean=false)

class MainActivity:ComponentActivity(){
    private lateinit var player:PlayerController
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState); player=PlayerController(applicationContext)
        if (PlaybackService.isRunning()) player.connect()
        setContent {
            val settings=remember{MobileSettings(applicationContext)}
            val accent=Color(settings.accentPrimary.toLong() and 0xFFFFFFFFL)
            // Tema com os tokens do Cobre Desktop; o destaque continua sendo a paleta escolhida pela pessoa.
            MaterialTheme(colorScheme=darkColorScheme(primary=accent,onPrimary=Color(onAccentInk(accent.toArgb())),secondary=Color(settings.accentSecondary.toLong() and 0xFFFFFFFFL),background=CobreColors.Carvao,onBackground=CobreColors.Creme,surface=CobreColors.Grafite,onSurface=CobreColors.Creme,surfaceVariant=CobreColors.Elevado,onSurfaceVariant=CobreColors.Pedra,surfaceContainer=CobreColors.Elevado,surfaceContainerHigh=CobreColors.Elevado,outline=CobreColors.Trilho,outlineVariant=CobreColors.Linha),typography=CobreTypography){
                Surface(Modifier.fillMaxSize(),color=CobreColors.Carvao){App(player,settings)}
            }
        }
    }
    override fun onDestroy(){player.release();super.onDestroy()}
}

@Composable private fun App(player:PlayerController,settings:MobileSettings){
     val context=LocalContext.current; val library=remember{LocalLibrary(context)}; val collections=remember{LibraryCollections.get(context)}; val offlineStore=remember{OfflineTrackStore.get(context)}; val offlinePins=remember{OfflinePins.get(context)}; val accountRepo=remember{CobreIdRepository(context)};val coverArtwork=remember{CoverArtworkRepository(context)}
    val permission=if(Build.VERSION.SDK_INT>=33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember{mutableStateOf(ContextCompat.checkSelfPermission(context,permission)==PackageManager.PERMISSION_GRANTED)}
    val askAudio=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted=it}
    val askNotifications=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
    var folderUri by remember{mutableStateOf(settings.folderUri)}
    val folderPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->if(uri!=null){runCatching{context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)};settings.setFolder(uri.toString());folderUri=uri.toString()}}
    var localRefreshKey by remember { mutableIntStateOf(0) }
    var localTracks by remember(folderUri, granted){mutableStateOf<List<Track>?>(if (granted) null else emptyList())}; var desktopTracks by remember{mutableStateOf<List<Track>>(emptyList())}; var desktopStatus by remember{mutableStateOf("")}; var desktopCatalogResponseMs by remember{mutableStateOf<Long?>(null)}
    var desktopRefreshKey by remember{mutableIntStateOf(0)}
    var desktopAuthorizationRevision by remember{mutableIntStateOf(0)}
    var librarySource by remember{mutableStateOf(LibrarySource.All)}
    val shelfStore = remember { StartupAlbumShelfStore(context) }
    val startupReady = remember { CompletableDeferred<Unit>() }
    val shelfScope = StartupShelfScope(granted, folderUri, settings.desktopUrl, accountRepo.desktopHostId(),
        accountRepo.desktopGrantId(), accountRepo.serverUrl, accountRepo.savedEmail, settings.albumOrder)
    var savedStartupShelf by remember { mutableStateOf<StartupAlbumShelf?>(null) }
    var desktopFirstCheck by remember(settings.desktopUrl, shelfScope.grant, desktopAuthorizationRevision) {
        mutableStateOf(settings.desktopUrl.isNullOrBlank())
    }
    var desktopShelfAllowed by remember(settings.desktopUrl, shelfScope.grant, desktopAuthorizationRevision) {
        mutableStateOf(true)
    }
    fun authorizeSavedDesktop() = desktopShelfAllowed && accountRepo.desktopGrantId() == shelfScope.grant &&
        accountRepo.desktopHostId() == shelfScope.host && accountRepo.hasSavedSession &&
        !accountRepo.currentDesktopGrantToken().isNullOrBlank()
    LaunchedEffect(shelfScope) {
        if (startupReady.isCompleted) return@LaunchedEffect
        savedStartupShelf = shelfStore.read(shelfScope, ::authorizeSavedDesktop)
        if (savedStartupShelf != null) {
            withFrameNanos { }
            withFrameNanos { }
        }
        startupReady.complete(Unit)
    }
    val offlineTracks=offlineStore.tracks
    val correctionsStore = remember(context) { AlbumCorrections(context) }
    var corrections by remember { mutableStateOf<Map<String, TrackCorrection>>(emptyMap()) }
    var correctionsReady by remember { mutableStateOf(false) }
    LaunchedEffect(correctionsStore) {
        startupReady.await()
        corrections = correctionsStore.load()
        correctionsReady = true
    }
    var offlineReady by remember{mutableStateOf(false)}
    var offlineStorage by remember{mutableStateOf(OfflineStorageSummary(0,0,2L*1024*1024*1024))}
    LaunchedEffect(offlineStore){
        startupReady.await()
        offlineStorage=offlineStore.load()
        offlineReady=true
        delay(4_000)
        offlineStore.cleanAbandonedDownloads()
    }
    LaunchedEffect(offlineTracks){if(offlineReady)offlineStorage=offlineStore.storageSummary()}
    LaunchedEffect(collections){startupReady.await();collections.load()}
    LaunchedEffect(IdentityKey(localTracks), settings.portableRestoreRevision) { collections.rebindPortableTracks(localTracks.orEmpty()) }
    val catalogIdentity=IdentityKey(localTracks,offlineTracks,desktopTracks,corrections)
    val waitingForFirstSource = localTracks.isNullOrEmpty() && offlineTracks.isEmpty() && desktopTracks.isEmpty() &&
        (!offlineReady || localTracks == null)
    val liveSnapshot by produceState<Pair<IdentityKey, LibrarySnapshot>?>(null, catalogIdentity, waitingForFirstSource, corrections) {
        if (waitingForFirstSource) {
            value = null
            return@produceState
        }
        val local = localTracks
        val remote = desktopTracks
        val edits = corrections
        value = withContext(Dispatchers.Default) {
            catalogIdentity to buildLibrarySnapshot(local.orEmpty(), offlineTracks, remote, edits)
        }
    }
    val librarySnapshot = liveSnapshot?.second
    val rawTracks = librarySnapshot?.rawTracks
    val allTracks = librarySnapshot?.correctedTracks
    LaunchedEffect(IdentityKey(desktopTracks), offlineReady) {
        if (desktopTracks.isNotEmpty()) {
            collections.rebindRemoteTracks(desktopTracks)
            if (offlineReady) offlineStore.bindExistingCopies(desktopTracks)
        }
    }
    val allTracksIdentity=IdentityKey(allTracks)
    val tracks = librarySnapshot?.tracksBySource?.get(librarySource)
    val sourceCounts = librarySnapshot?.sourceCounts.orEmpty()
    val libraryCatalog = rememberLibraryCatalog(tracks, library)
    val currentCatalog = libraryCatalog.value?.takeIf { it.tracks === tracks }
    val localSourcesReady = localTracks != null && offlineReady && correctionsReady
    val currentShelfReady = currentCatalog != null && liveSnapshot?.first == catalogIdentity && localSourcesReady
    val cachedShelf = savedStartupShelf?.takeIf {
        it.scope == shelfScope && !(currentShelfReady && (!it.includesDesktop || desktopFirstCheck))
    }
    LaunchedEffect(savedStartupShelf, cachedShelf) {
        if (savedStartupShelf != null && cachedShelf == null) savedStartupShelf = null
    }
    LaunchedEffect(librarySource, shelfScope, currentShelfReady, desktopFirstCheck, IdentityKey(currentCatalog)) {
        if (librarySource == LibrarySource.All && currentShelfReady && desktopFirstCheck) {
            shelfStore.save(shelfScope, currentCatalog.views, sourceCounts, ::authorizeSavedDesktop)
        }
    }
    LaunchedEffect(player) {
        startupReady.await()
        withTimeoutOrNull(1_250) { snapshotFlow { libraryCatalog.value != null }.first { it } }
        withFrameNanos { }
        player.connect()
    }
    val desktopLibrary=remember{DesktopLibraryRepository()}
    var reviewLibraryOpen by remember { mutableStateOf(false) }
    var reviewUndoAvailable by remember { mutableStateOf(false) }
    LaunchedEffect(reviewLibraryOpen) { if (reviewLibraryOpen) reviewUndoAvailable = correctionsStore.canUndoReview() }
    val desktopCatalogCache=remember{DesktopCatalogCache(context)}
    var search by remember{mutableStateOf(false)}; var query by remember{mutableStateOf("")}
    var page by remember{mutableStateOf(Page.Library)}; var tab by remember{mutableStateOf(LibraryTab.Albums)}
     var album by remember{mutableStateOf<Album?>(null)}; var artist by remember{mutableStateOf<Artist?>(null)}; var fullPlayer by remember{mutableStateOf(false)};var coverSearchAlbum by remember{mutableStateOf<Album?>(null)};var albumInfoAlbum by remember{mutableStateOf<Album?>(null)}
    var repairAlbum by remember { mutableStateOf<Album?>(null) }
    val pageHistory=remember{androidx.compose.runtime.mutableStateListOf<Pair<Page,Boolean>>()};var queueOpenedFromPlayer by remember{mutableStateOf(false)}
    val navigateTo:(Page,Boolean)->Unit={destination,destinationSearch->
        if(page!=destination||search!=destinationSearch){pageHistory.add(page to search);if(pageHistory.size>20)pageHistory.removeAt(0)}
        page=destination;search=destinationSearch
    }
    CobreBackHandler({ fullPlayer || page != Page.Library || album != null || artist != null || search }) {
        when{
            fullPlayer->fullPlayer=false
            page==Page.Library&&album!=null->album=null
            page==Page.Library&&artist!=null->artist=null
            search->{search=false;query=""}
            page==Page.Queue&&queueOpenedFromPlayer->{
                queueOpenedFromPlayer=false
                if(pageHistory.isNotEmpty()){val previous=pageHistory.removeAt(pageHistory.lastIndex);page=previous.first;search=previous.second}
                fullPlayer=true
            }
            pageHistory.isNotEmpty()->{val previous=pageHistory.removeAt(pageHistory.lastIndex);page=previous.first;search=previous.second}
            else->{page=Page.Library;search=false}
        }
    }
    val albumInfoRepository=remember{AlbumInfoRepository()}
    val libraryReview = remember { LibraryReview(context, library, albumInfoRepository, coverArtwork, desktopLibrary) }
    val playback by player.state.collectAsState(); var account by remember{mutableStateOf(AccountUi(email=accountRepo.savedEmail))}; val scope=rememberCoroutineScope()
    var activeDownload by remember{mutableStateOf<String?>(null)}; var downloadProgress by remember{mutableIntStateOf(0)}; var downloadMessage by remember{mutableStateOf("")}
    var activeBatchLabel by remember{mutableStateOf<String?>(null)};var batchTotal by remember{mutableIntStateOf(0)};var batchFinished by remember{mutableIntStateOf(0)};var batchSucceeded by remember{mutableIntStateOf(0)};var downloadBatchJob by remember{mutableStateOf<Job?>(null)}
    var batchResult by remember{mutableStateOf<String?>(null)}
    var offlineClearBusy by remember{mutableStateOf(false)};var offlineClearMessage by remember{mutableStateOf("")}
    var backupBusy by remember{mutableStateOf(false)};var backupStatus by remember{mutableStateOf("")}
    val exportSettingsBackup=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null){
            scope.launch {
                backupBusy = true
                backupStatus = ""
                runCatching {
                    val contents = MobileSettingsBackup.export(settings, accountRepo, context)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(contents) }
                            ?: error("Não foi possível gravar o arquivo de backup.")
                    }
                }.onSuccess { backupStatus = "Backup da coleção salvo." }
                    .onFailure { backupStatus = it.message ?: "Não foi possível salvar o backup." }
                backupBusy = false
            }
        }
    }
    val importSettingsBackup=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            backupBusy=true;backupStatus=""
            runCatching{
                val contents=withContext(Dispatchers.IO){context.contentResolver.openInputStream(uri)?.use{input->
                    val output=java.io.ByteArrayOutputStream();val buffer=ByteArray(4096)
                    while(true){val count=input.read(buffer);if(count<0)break;require(output.size()+count<=MobileSettingsBackup.MAX_BYTES){"O arquivo de backup é maior que o permitido."};output.write(buffer,0,count)}
                    output.toString(Charsets.UTF_8.name())
                }?:error("Não foi possível abrir o arquivo de backup.")}
                val previousGrant=accountRepo.desktopGrantId()
                val sessionReset=MobileSettingsBackup.import(contents,settings,accountRepo,context,localTracks.orEmpty())
                sessionReset to (previousGrant!=accountRepo.desktopGrantId())
            }.onSuccess{(sessionReset,desktopGrantReset)->
                account=if(sessionReset)AccountUi(email=accountRepo.savedEmail,message="Entre no Cobre ID para continuar.") else if(!account.signedIn)account.copy(email=accountRepo.savedEmail) else account
                if(desktopGrantReset){desktopStatus="Acesso ao Desktop precisa ser autorizado novamente.";desktopRefreshKey++;desktopAuthorizationRevision++}
                backupStatus="Backup restaurado. Selecione a pasta de música e vincule o mesmo computador se precisar recuperar faixas pendentes."
            }.onFailure{backupStatus=it.message?:"Não foi possível importar o backup."}
            backupBusy=false
        }
    }
    val mainHandler=remember{android.os.Handler(android.os.Looper.getMainLooper())}
    fun downloadTrack(track:Track){
        if(activeDownload!=null||activeBatchLabel!=null)return
        activeDownload=track.uri.toString();downloadProgress=0;downloadMessage="Preparando ${track.title}…"
        scope.launch{
            runCatching{
                check(offlineReady){"Os downloads offline ainda estão sendo carregados. Tente novamente em instantes."}
                if(track.uri.scheme=="file"||offlineStore.contains(track)){
                    offlineStore.remove(track)
                    null
                }else{
                    downloadMessage="Baixando ${track.title}…"
                    val token=accountRepo.ensureDesktopGrantToken()
                    offlineStore.download(track,token,settings.desktopUrl.orEmpty()){percent->mainHandler.post{downloadProgress=percent}}
                }
            }.onSuccess{downloadMessage=it?.let{"${it.title} disponível offline no celular."}?:"Download removido do celular."}
                .onFailure{downloadMessage=it.message?:"Não foi possível baixar a faixa."}
            activeDownload=null
        }
    }
    fun downloadTracksBatch(tracks:List<Track>,label:String){
        if(activeDownload!=null||activeBatchLabel!=null)return
        if(!offlineReady){downloadMessage="Os downloads offline ainda estão sendo carregados. Tente novamente em instantes.";return}
        val alreadyOffline=offlineStore.tracks.mapTo(hashSetOf()){it.libraryIdentity()}
        val pending=tracks.distinctBy{it.libraryIdentity()}.filter{it.uri.scheme=="http"&&it.libraryIdentity() !in alreadyOffline}
        if(pending.isEmpty()){
            downloadMessage=if(tracks.isEmpty())"Este conjunto não tem faixas para baixar." else "Todas as faixas compatíveis já estão disponíveis offline."
            return
        }
        activeBatchLabel=label;batchResult=null;batchTotal=pending.size;batchFinished=0;batchSucceeded=0;downloadMessage=""
        downloadBatchJob=scope.launch{
            var stopReason:String?=null
            try{
                for(track in pending){
                    activeDownload=track.uri.toString();downloadProgress=0
                    try{
                        val token=accountRepo.ensureDesktopGrantToken()
                        offlineStore.download(track,token,settings.desktopUrl.orEmpty()){percent->mainHandler.post{downloadProgress=percent}}
                        batchSucceeded++
                    }catch(cancelled:CancellationException){throw cancelled}
                    catch(error:Exception){stopReason=error.message?:"Falha ao baixar ${track.title}.";break}
                    batchFinished++
                }
                downloadMessage=if(stopReason==null)"$batchSucceeded faixas baixadas e disponíveis offline." else "$batchSucceeded faixas baixadas; restante interrompido. $stopReason"
                batchResult=downloadMessage
            }catch(cancelled:CancellationException){
                downloadMessage="Download interrompido · $batchSucceeded faixas ficaram disponíveis offline."
                batchResult=downloadMessage
                throw cancelled
            }catch(error:Exception){downloadMessage=error.message?:"Não foi possível iniciar os downloads.";batchResult=downloadMessage}
            finally{activeDownload=null;activeBatchLabel=null;downloadBatchJob=null}
        }
    }
    var accountSessionReady by remember{mutableStateOf(!accountRepo.hasSavedSession||accountRepo.serverUrl.isBlank())}
    val updateManager=remember{AppUpdateManager(context)}
    val updateNoticePrefs=remember(context){context.getSharedPreferences("cobre-mobile-update-notices",android.content.Context.MODE_PRIVATE)}
    var updateInfo by remember{mutableStateOf<MobileUpdate?>(null)}
    var updateFile by remember{mutableStateOf<File?>(null)}
    var updateStatus by remember{mutableStateOf(if(BuildConfig.PLAY_DISTRIBUTION)"Atualizações gerenciadas pela Play Store." else "Verificando atualizações automaticamente…")}
    var updateBusy by remember{mutableStateOf(false)}
    var updateProgress by remember{mutableIntStateOf(0)}
    var showUpdatePrompt by remember{mutableStateOf(false)}
    var installedReleaseNotes by remember{mutableStateOf(updateManager.takeNotesForCurrentVersion())}
    val installPermissionLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        val apk=updateFile
        if(updateManager.canInstallPackages()&&apk!=null)runCatching{context.startActivity(updateManager.installerIntent(apk))}.onFailure{updateStatus=it.message?:"Não foi possível abrir o instalador do Android."}
        else updateStatus="Permita instalações do Cobre nas configurações do Android e toque em Instalar novamente."
    }
    fun installUpdate(){
        if(BuildConfig.PLAY_DISTRIBUTION){updateStatus="Atualizações gerenciadas pela Play Store.";return}
        val apk=updateFile ?: return
        if(!updateManager.canInstallPackages())installPermissionLauncher.launch(updateManager.permissionSettingsIntent())
        else runCatching{context.startActivity(updateManager.installerIntent(apk))}.onFailure{
            updateStatus=if(it is ActivityNotFoundException)"Não há instalador de pacotes disponível neste aparelho." else it.message?:"Não foi possível abrir o instalador do Android."
        }
    }
    fun checkForMobileUpdate(force:Boolean){
        if(BuildConfig.PLAY_DISTRIBUTION){updateStatus="Atualizações gerenciadas pela Play Store.";return}
        if(updateBusy)return
        updateBusy=true
        scope.launch{
            updateStatus="Verificando atualizações…"
            runCatching{updateManager.checkForUpdate(force)}.onSuccess{latest->
                if(updateInfo?.version!=latest?.version)updateFile=null
                updateInfo=latest
                updateStatus=if(latest==null)"Cobre Mobile está atualizado." else "Versão ${latest.version} disponível."
                if(latest!=null&&(force||updateNoticePrefs.getString("shown_version",null)!=latest.version))showUpdatePrompt=true
            }.onFailure{updateStatus=it.message?:"Não foi possível verificar atualizações."}
            updateBusy=false
        }
    }
    fun downloadOrInstallUpdate(){
        if(BuildConfig.PLAY_DISTRIBUTION){updateStatus="Atualizações gerenciadas pela Play Store.";return}
        val latest=updateInfo?:return
        val existing=updateFile
        if(existing!=null){installUpdate();return}
        scope.launch{
            updateBusy=true;updateProgress=0;updateStatus="Baixando atualização…"
            runCatching{updateManager.downloadAndVerify(latest){updateProgress=it}}.onSuccess{apk->
                updateFile=apk
                updateManager.savePendingNotes(latest)
                updateStatus="Download verificado. Toque em Instalar para concluir."
            }.onFailure{updateStatus=it.message?:"Não foi possível baixar a atualização."}
            updateBusy=false
        }
    }
    LaunchedEffect(Unit){if(!BuildConfig.PLAY_DISTRIBUTION){startupReady.await();delay(1_250);checkForMobileUpdate(false);while(isActive){delay(60*60*1000L);checkForMobileUpdate(false)}}}
    LaunchedEffect(Unit){
        startupReady.await()
        if(!granted)askAudio.launch(permission)
        if(withContext(Dispatchers.IO) { accountRepo.hasSavedSession } && accountRepo.serverUrl.isNotBlank()){
            account=account.copy(busy=true,message="Reconectando ao Cobre ID…",sessionSaved=true)
            runCatching{accountRepo.restoreSession();sendMeasuredPresence(accountRepo,context,null);accountRepo.loadDevices()}
                .onSuccess{account=AccountUi(true,accountRepo.savedEmail,it,message="Conta conectada.",sessionSaved=true)}
                .onFailure{account=AccountUi(email=accountRepo.savedEmail,message=it.message?:"Sem conexão com o Cobre Server.",error=true,sessionSaved=accountRepo.hasSavedSession)}
        }
        accountSessionReady=true
    }
    LaunchedEffect(granted, folderUri, localRefreshKey) {
        startupReady.await()
        try {
            localTracks = if (granted) library.load(folderUri?.let(Uri::parse)) else emptyList()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (localTracks == null) localTracks = emptyList()
            Toast.makeText(context, "Não foi possível ler a biblioteca. Confira a pasta e tente atualizar.", Toast.LENGTH_LONG).show()
        }
    }
    var desktopPlaylists by remember(settings.desktopUrl, account.email, account.signedIn, desktopAuthorizationRevision) {
        mutableStateOf<List<DesktopPlaylist>>(emptyList())
    }
    var desktopPlaylistsLimited by remember(settings.desktopUrl, account.email, account.signedIn, desktopAuthorizationRevision) {
        mutableStateOf(false)
    }
    LaunchedEffect(settings.desktopUrl,desktopRefreshKey,desktopAuthorizationRevision,accountSessionReady,account.email,account.signedIn){
        if(!accountSessionReady)return@LaunchedEffect
        try {
        val address=settings.desktopUrl
        if(address.isNullOrBlank()){
            desktopPlaylists=emptyList();desktopPlaylistsLimited=false
            desktopTracks=emptyList();desktopCatalogResponseMs=null;desktopStatus=""
        }
        else{
            val grantToken=accountRepo.currentDesktopGrantToken()
            if(settings.secureDesktopAccessRequired&&grantToken.isNullOrBlank()){
                desktopPlaylists=emptyList();desktopPlaylistsLimited=false
                desktopTracks=emptyList();desktopCatalogResponseMs=null;desktopStatus="Peça acesso Cobre ID ao Desktop para reconectar esta biblioteca."
            }else{
                val origin=runCatching{desktopLibrary.cacheOrigin(address)}.getOrNull()
                val grantId=accountRepo.desktopGrantId()
                val cacheKey=if(origin!=null&&!grantId.isNullOrBlank())DesktopCatalogCache.key(origin,grantId)else null
                if (desktopCatalogResponseMs == null) desktopStatus="Conectando ao Cobre Desktop…"
                try{
                    val validToken=if(accountRepo.desktopGrantId()!=null)accountRepo.ensureDesktopGrantToken()else grantToken
                    val hostId = accountRepo.desktopHostId().takeIf { validToken != null && account.signedIn }
                    val remote=try{desktopLibrary.load(address,validToken,hostId,grantId)}catch(error:DesktopLibraryException){
                        if(error.statusCode!=401||accountRepo.desktopGrantId()==null)throw error
                        val renewed=accountRepo.refreshDesktopGrant()
                        desktopLibrary.loadAuthorized(address,renewed.token,hostId,grantId)
                    }
                    val route=if(DesktopEndpoint.isTailscaleOrigin(address))"via VPN" else "na rede local"
                    desktopShelfAllowed=true
                    desktopTracks=remote.tracks;desktopCatalogResponseMs=remote.catalogResponseMs;desktopStatus="Computador conectado $route · ${remote.tracks.size} faixas · catálogo respondeu em ${remote.catalogResponseMs} ms"
                    desktopPlaylists = remote.playlists
                    desktopPlaylistsLimited = remote.playlistsLimited
                    if(cacheKey!=null&&origin!=null&&!remote.tracksUnchanged)runCatching{desktopCatalogCache.replace(cacheKey,origin,remote.tracks)}
                }catch(cancelled:CancellationException){
                    throw cancelled
                }catch(error:Exception){
                    desktopCatalogResponseMs=null
                    val authorizationRejected=(error is DesktopLibraryException&&(error.statusCode==401||error.statusCode==403))||(error is CobreIdException&&(error.statusCode==401||error.statusCode==403))
                    if(authorizationRejected){
                        desktopShelfAllowed=false
                        savedStartupShelf=null
                        desktopPlaylists=emptyList();desktopPlaylistsLimited=false
                        desktopTracks=emptyList()
                        desktopStatus=error.message?:"A autorização do computador foi recusada. Reconecte pelo QR."
                        shelfStore.invalidate()
                        cacheKey?.let{runCatching{desktopCatalogCache.clear(it)}}
                    }
                    else{
                        val cached=cacheKey?.let{runCatching{desktopCatalogCache.read(it)}.getOrNull()}.orEmpty()
                            .map { it.copy(desktopHostId = accountRepo.desktopHostId()) }
                        if(cached.isNotEmpty()){desktopTracks=cached;desktopStatus="Computador indisponível · catálogo salvo com ${cached.size} faixas. A reprodução pela rede retorna quando ele reconectar."}
                        else{desktopTracks=emptyList();desktopStatus=error.message?:"Não foi possível conectar ao computador."}
                    }
                }
            }
        }
        } finally {
            if (isActive) desktopFirstCheck = true
        }
    }
    LaunchedEffect(page == Page.Collections, accountSessionReady, settings.desktopUrl, desktopAuthorizationRevision) {
        if (page != Page.Collections || !accountSessionReady || settings.desktopUrl.isNullOrBlank() ||
            accountRepo.desktopGrantId() == null) return@LaunchedEffect
        val lifecycle = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        if (desktopCatalogResponseMs != null) desktopRefreshKey++
        while (isActive) {
            delay(30_000)
            if (lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) != false)
                desktopRefreshKey++
        }
    }
    LaunchedEffect(account.signedIn,desktopCatalogResponseMs,playback.currentIndex,playback.playing){
        val track=playback.queue.getOrNull(playback.currentIndex)
        suspend fun beat(){sendMeasuredPresence(accountRepo,context,desktopCatalogResponseMs,track,playback.playing,player.position.value)}
        if(account.signedIn)runCatching{beat()}
        while(account.signedIn){delay(45_000);runCatching{beat();accountRepo.loadDevices()}.onSuccess{account=account.copy(devices=it,message="Conexão ativa.",error=false)}.onFailure{account=account.copy(message=it.message?:"Conexão interrompida.",error=true)}}
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(playback.playing, lifecycleOwner) {
        if (playback.playing) lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (isActive) {
                player.refreshPosition()
                delay(800)
            }
        }
    }
    val playingTrack = playback.queue.getOrNull(playback.currentIndex)
    LaunchedEffect(playingTrack?.libraryIdentity(), playback.playing) {
        if (playback.playing && playingTrack != null) collections.recordPlayed(playingTrack)
    }
    LaunchedEffect(IdentityKey(desktopTracks), playback.hasItem) { player.rebindRemoteSources(desktopTracks) }
    val desktopUnavailable = desktopStatus.startsWith("Computador indisponível") || desktopStatus.startsWith("Não foi possível conectar")
    LaunchedEffect(desktopUnavailable, settings.desktopUrl) {
        if (desktopUnavailable) { delay(12_000); desktopRefreshKey++ }
    }
    val desktopOrigin = settings.desktopUrl.orEmpty()
    val hasDesktopGrant = accountRepo.desktopGrantId() != null
    val collectionHost = accountRepo.desktopHostId()
    val collectionGrant = accountRepo.desktopGrantId()
    val collectionOrigin = accountRepo.serverUrl
    val shared = remember(collectionOrigin, account.email, collectionHost, collectionGrant) {
        if (collectionOrigin.isNotBlank() && account.email.isNotBlank() && collectionHost != null && collectionGrant != null)
            SharedCollection(context, "$collectionOrigin|${account.email}|$collectionHost|$collectionGrant")
        else null
    }
    val editSync = remember(collectionOrigin, account.email, collectionHost) {
        if (collectionOrigin.isNotBlank() && account.email.isNotBlank() && collectionHost != null)
            LibraryEditSync(context, "$collectionOrigin|${account.email}|$collectionHost") else null
    }
    val coverEditRevision by CoverArtworkEvents.revision.collectAsState()
    val editSyncAccount = account.signedIn || account.sessionSaved
    LaunchedEffect(editSync, editSync?.requested, editSync?.enabled, editSyncAccount, collectionGrant,
        corrections, coverEditRevision, IdentityKey(desktopTracks)) {
        if (editSync != null && editSync.enabled && editSyncAccount && collectionHost != null && collectionGrant != null) {
            delay(250)
            while (true) {
                editSync.sync(collectionHost, desktopTracks, corrections, correctionsStore, coverArtwork) {
                    accountRepo.exchangeLibraryEdits(collectionHost, collectionGrant, it)
                }
                delay(30_000)
            }
        }
    }
    var showSharedCollection by remember(shared) { mutableStateOf(false) }
    BackHandler(enabled = page == Page.Collections && showSharedCollection && !fullPlayer) { showSharedCollection = false }
    val canSyncCollection = account.signedIn || account.sessionSaved
    LaunchedEffect(shared, canSyncCollection, shared?.requested, showSharedCollection) {
        if (shared != null && collectionHost != null && collectionGrant != null && canSyncCollection) {
            shared.sync({ accountRepo.exchangeCollection(collectionHost, collectionGrant, it) })
        }
    }
    LaunchedEffect(shared, canSyncCollection) {
        if (shared == null || collectionHost == null || collectionGrant == null || !canSyncCollection) return@LaunchedEffect
        while (true) {
            delay(12_000)
            shared.sync({ accountRepo.exchangeCollection(collectionHost, collectionGrant, it) },
                player.collectionPlayback(collectionHost))
        }
    }
    fun sharedTrackId(track: Track): Int? = (track.sourceUri ?: track.uri).desktopStreamId()
        .takeIf { collectionHost != null && track.desktopHostId == collectionHost }
    val sharedTracks by produceState(emptyMap<Int, Track>(), collectionHost, IdentityKey(desktopTracks, offlineTracks)) {
        val remote = desktopTracks
        value = withContext(Dispatchers.Default) {
            buildMap {
                remote.forEach { track -> sharedTrackId(track)?.let { put(it, track) } }
                offlineTracks.forEach { track -> sharedTrackId(track)?.let { put(it, track) } }
            }
        }
    }
    val pinnedLibrary = remember(collectionOrigin, account.email, collectionHost, collectionGrant) {
        accountRepo.offlineLibrary()
    }
    val offlineGroups = pinnedLibrary?.let { offlinePins.groups(it) }.orEmpty()
    val groupsByKey = remember(offlineGroups) { offlineGroups.associateBy(OfflineGroup::key) }
    val copiesById = remember(collectionHost, IdentityKey(offlineTracks)) {
        offlineTracks.mapNotNull { track -> sharedTrackId(track)?.let { it to track } }.toMap()
    }
    val onlinePlaylistIds = remember(IdentityKey(desktopPlaylists)) { desktopPlaylists.mapTo(hashSetOf(), DesktopPlaylist::id) }
    val availableDesktopPlaylists = remember(IdentityKey(desktopPlaylists), offlineGroups, copiesById, desktopUnavailable) {
        val saved = offlineGroups.filter { it.kind == OfflineGroupKind.DesktopPlaylist }.map { group ->
            val tracks = group.trackIds.mapNotNull(copiesById::get)
            DesktopPlaylist(group.id, group.title, tracks, group.trackIds.size - tracks.size, group.smart)
        }
        val savedIds = saved.mapTo(hashSetOf(), DesktopPlaylist::id)
        val online = if (desktopUnavailable) desktopPlaylists.filterNot { it.id in savedIds } else desktopPlaylists
        online + saved.filter { desktopUnavailable || it.id !in onlinePlaylistIds }
    }
    val legacyPins = shared?.pinned.orEmpty()
    val legacyGroups = shared?.playlists.orEmpty().filter { it.id in legacyPins }.map {
        OfflineGroup(OfflineGroupKind.SharedPlaylist, it.id, it.name, it.trackIds)
    }
    val sharedOfflineIds = remember(offlineGroups) {
        offlineGroups.filter { it.kind == OfflineGroupKind.SharedPlaylist }.mapTo(hashSetOf(), OfflineGroup::id)
    }
    LaunchedEffect(pinnedLibrary, shared, legacyGroups) {
        val libraryScope = pinnedLibrary ?: return@LaunchedEffect
        if (shared == null || legacyGroups.isEmpty()) return@LaunchedEffect
        try {
            val added = withContext(Dispatchers.IO) { offlinePins.merge(libraryScope.key, legacyGroups) }
            if (legacyGroups.size == legacyPins.size) shared.clearOfflinePins()
            if (added) OfflineJobs.schedule(context, immediate = true)
        } catch (_: IllegalArgumentException) {
            // Preserve the previous selection when the new store has reached its limit.
        } catch (_: IllegalStateException) {
            // Leave the old preferences available for another migration attempt.
        }
    }
    LaunchedEffect(pinnedLibrary, offlineGroups.isNotEmpty()) {
        if (pinnedLibrary != null && offlineGroups.isNotEmpty()) OfflineJobs.schedule(context, immediate = false)
        else OfflineJobs.cancel(context)
    }
    fun toggleOfflineGroup(group: OfflineGroup) {
        val libraryScope = pinnedLibrary ?: return
        if (accountRepo.offlineLibrary() != libraryScope) return
        scope.launch {
            try {
                val changed = withContext(Dispatchers.IO) { offlinePins.toggle(libraryScope, group) }
                if (changed) OfflineJobs.schedule(context, immediate = true)
                else Toast.makeText(context, "Limite de coleções offline atingido.", Toast.LENGTH_SHORT).show()
            } catch (error: IllegalStateException) {
                Toast.makeText(context, error.message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    fun playAvailable(list: List<Track>, index: Int, play: (List<Track>, Int) -> Unit) {
        val selected = list.getOrNull(index) ?: return
        if (!desktopUnavailable || selected.desktopHostId != collectionHost || collectionHost == null) {
            play(list, index)
            return
        }
        fun available(track: Track): Track? = if (track.desktopHostId != collectionHost) track
            else track.offlineRemoteId()?.let(copiesById::get)
                ?: librarySnapshot?.albumCopies?.get(track.albumGroupKey())?.tracks?.firstOrNull { alternate ->
                    alternate.uri.scheme == "content" &&
                        alternate.discNumber.coerceAtLeast(1) == track.discNumber.coerceAtLeast(1) &&
                        alternate.trackNumber == track.trackNumber
                }
        if (available(selected) == null) {
            Toast.makeText(context, "Esta faixa ainda não está baixada.", Toast.LENGTH_SHORT).show()
            return
        }
        play(list.mapNotNull(::available), list.take(index).count { available(it) != null })
    }
    val albumGridState = rememberLazyGridState()
    var selectedRecord by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val motion = animationsEnabled()
    val coverLoader = remember { MobileCoverLoader(context, coverArtwork, desktopLibrary, accountRepo) }
    androidx.compose.runtime.DisposableEffect(coverLoader) {
        val callbacks = object : android.content.ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) = coverLoader.trimMemory(level)
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) = Unit
            @Deprecated("Android antigo")
            override fun onLowMemory() = coverLoader.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        }
        val app = context.applicationContext
        app.registerComponentCallbacks(callbacks)
        onDispose { app.unregisterComponentCallbacks(callbacks) }
    }
    val thumbnailAccess = remember(shelfScope.desktopAddress, shelfScope.host, shelfScope.grant,
        shelfScope.server, shelfScope.email, desktopShelfAllowed) {
        if (!desktopShelfAllowed || !shelfScope.paired) null
        else runCatching { desktopLibrary.cacheOrigin(shelfScope.desktopAddress.orEmpty()) }.getOrNull()?.let { origin ->
            DesktopThumbnailAccess(origin, shelfScope.host.orEmpty(), shelfScope.grant.orEmpty(),
                shelfScope.server, shelfScope.email)
        }
    }
    val actionScope = rememberCoroutineScope()
    var playlistTracks by remember { mutableStateOf<List<Track>?>(null) }
    playlistTracks?.let { chosen -> AddToPlaylistDialog(chosen, collections, actionScope) { playlistTracks = null } }
    val trackActions = remember(player) {
        TrackActions(playNext = {
            player.playNext(it)
            Toast.makeText(context, if (it.size == 1) "Toca em seguida." else "${it.size} faixas tocam em seguida.", Toast.LENGTH_SHORT).show()
        }, addToPlaylist = { playlistTracks = it })
    }
    CompositionLocalProvider(
        LocalMobileCoverLoader provides coverLoader,
        LocalTrackActions provides trackActions,
        LocalCoverRevision provides coverEditRevision,
        LocalCoverAuthorization provides "${collectionGrant.orEmpty()}:$desktopAuthorizationRevision",
        LocalDesktopThumbnailAccess provides thumbnailAccess,
    ) {
    AnimatedContent(
        targetState = fullPlayer && playback.hasItem,
        modifier = Modifier.fillMaxSize().background(Bg).statusBarsPadding(),
        transitionSpec = {
            val duration = if (motion) 185 else 0
            if (targetState) (slideInVertically(tween(duration, easing = WarmEasing)) { it / 7 } + fadeIn(tween(duration))) togetherWith fadeOut(tween(duration))
            else fadeIn(tween(duration)) togetherWith (slideOutVertically(tween(duration, easing = WarmEasing)) { it / 7 } + fadeOut(tween(duration)))
        },
        label = "player-expand",
    ) { opened ->
    Column(Modifier.fillMaxSize().background(Bg)){
         if(opened) PlayerPage(playback,player,accountRepo,desktopOrigin,hasDesktopGrant,settings.vinylPlayer,settings.dynamicAlbumColors,settings::saveVinylPlayer,{fullPlayer=false},{queueOpenedFromPlayer=true;fullPlayer=false;navigateTo(Page.Queue,false)},{player.pause()},{track->coverSearchAlbum=Album(track.albumArtist.ifBlank{track.artist},track.album,track.year,listOf(track))},collections,{selectedAlbum->albumInfoAlbum=selectedAlbum},settings.progressStyle,settings::saveProgressStyle)
        else {
            val navigation = listOf(
                CobreNavItem("Início",Icons.Default.Album,page==Page.Library&&!search||page==Page.Queue||page==Page.Collections){queueOpenedFromPlayer=false;navigateTo(Page.Library,false);query=""},
                CobreNavItem("Buscar",Icons.Default.Search,page==Page.Library&&search){navigateTo(Page.Library,true);query="";tab=LibraryTab.Tracks;album=null;artist=null},
                CobreNavItem("Ajustes",Icons.Default.Settings,page==Page.Settings||page==Page.Account){queueOpenedFromPlayer=false;navigateTo(Page.Settings,false)},
            )
            MobileBrowserShell(navigation) {
            Header(page,search,query,{query=it},{search=!search;query="";tab=LibraryTab.Tracks;album=null;artist=null},{queueOpenedFromPlayer=false;navigateTo(Page.Queue,false)},{navigateTo(Page.Collections,false)},{granted=ContextCompat.checkSelfPermission(context,permission)==PackageManager.PERMISSION_GRANTED;localRefreshKey++;desktopRefreshKey++}) {
                if (LocalWideMobileLayout.current && page == Page.Library && !search && !playback.hasItem &&
                    hasDesktopGrant && desktopOrigin.isNotBlank()) {
                    DesktopRemoteEntry(accountRepo, desktopOrigin, Modifier.size(48.dp), iconOnly = true)
                }
            }
            if(activeBatchLabel!=null||batchResult!=null){
                val progress=((batchFinished+downloadProgress/100f)/batchTotal.coerceAtLeast(1)).coerceIn(0f,1f)
                Card(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=4.dp),colors=CardDefaults.cardColors(containerColor=CardBg),shape=RoundedCornerShape(13.dp)){
                    Column(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=7.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){Text(activeBatchLabel?.let{"Baixando $it · ${batchFinished+1}/$batchTotal"}?:batchResult.orEmpty(),color=Tx,style=MaterialTheme.typography.bodySmall,modifier=Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis);if(activeBatchLabel!=null)TextButton(onClick={downloadBatchJob?.cancel()}){Text("Cancelar",color=Mu)}else TextButton(onClick={batchResult=null}){Text("Fechar",color=Mu)}}
                        if(activeBatchLabel!=null)LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth(),color=MaterialTheme.colorScheme.primary,trackColor=Line)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()){
                when(page){
                    Page.Library->when{
                        tracks==null&&cachedShelf==null->Loading("Organizando sua biblioteca…")
                        tracks.isNullOrEmpty()&&cachedShelf==null&&desktopStatus.startsWith("Conectando")->Loading("Conectando ao Cobre Desktop…")
                        tracks.isNullOrEmpty()&&cachedShelf==null&&!granted->EmptyState(Icons.Default.LibraryMusic,"Sua música começa aqui","Conecte ao computador ou permita acesso ao áudio para usar a biblioteca deste aparelho."){askAudio.launch(permission)}
                        else->LibraryPage(tracks.orEmpty(),library,libraryCatalog,collections,offlineTracks,downloadMessage,downloadProgress,activeDownload,::downloadTrack,{list,label->downloadTracksBatch(list,label)},tab,query,{album},artist,librarySource,sourceCounts,desktopStatus,{navigateTo(Page.Account,false)},{librarySource=it},{tab=it;album=null;artist=null},{album=it},{artist=it},{album=null;artist=null},{list,index->
                            if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            playAvailable(list,index,player::play)
                         },player::addToQueue,{selectedAlbum->coverSearchAlbum=selectedAlbum},{selectedAlbum->albumInfoAlbum=selectedAlbum},
                            { selectedAlbum -> repairAlbum = selectedAlbum },playback.queue.getOrNull(playback.currentIndex)?.uri, albumGridState,
                            settings.albumLayout, selectedRecord, { selectedRecord = it }, settings.albumOrder, { order ->
                                settings.saveAlbumOrder(order)
                                selectedRecord = null
                                albumGridState.requestScrollToItem(0)
                            }, onReviewLibrary = { reviewLibraryOpen = true }, savedShelf = cachedShelf, startupScope = shelfScope,
                            offlineAlbumAction = { item ->
                                pinnedLibrary?.host?.let(item::offlineGroup)?.let { group ->
                                    OfflineGroupAction(offlineLabel(groupsByKey[group.key], copiesById)) { toggleOfflineGroup(group) }
                                }
                            }, albumCopies = librarySnapshot?.albumCopies.orEmpty(),
                            onPlayCopy = { playAvailable(it, 0, player::play) })
                    }
                    Page.Queue->QueuePage(playback,player,collections)
                    Page.Collections -> if (showSharedCollection && shared != null) {
                        val sharedDisplay by produceState<Pair<List<CollectionTrack>, List<CollectionAlbum>>?>(null, IdentityKey(sharedTracks)) {
                            val snapshot = sharedTracks
                            value = withContext(Dispatchers.Default) {
                                val items = snapshot.map { (id, track) -> CollectionTrack(id, track.title, track.artist) }
                                val albums = snapshot.entries.filter { it.value.albumEditionId != null }.groupBy { it.value.albumEditionId.orEmpty() }
                                    .map { (id, entries) ->
                                        val track = entries.first().value
                                        CollectionAlbum(id, track.album, track.albumArtist,
                                            entries.sortedWith(compareBy({ it.value.discNumber }, { it.value.trackNumber })).map { it.key })
                                    }
                                items to albums
                            }
                        }
                        val (sharedTracksForDisplay, sharedAlbumsForDisplay) = sharedDisplay ?: (emptyList<CollectionTrack>() to emptyList())
                        SharedCollectionScreen(shared, sharedTracksForDisplay, sharedAlbumsForDisplay,
                            desktopPlaylists.filterNot(DesktopPlaylist::smart).map { playlist -> CollectionPlaylist(playlist.id, playlist.name, playlist.tracks.mapNotNull(::sharedTrackId)) },
                            onPlay = { ids, index, position ->
                                if (sharedTracks[ids.getOrNull(index)] == null) {
                                    Toast.makeText(context, "A faixa está indisponível nesta biblioteca.", Toast.LENGTH_SHORT).show()
                                } else {
                                    val queue = ids.mapNotNull(sharedTracks::get)
                                    player.resumeFromCollection(queue, ids.take(index).count(sharedTracks::containsKey), position)
                                }
                            },
                            onClose = { showSharedCollection = false }, allowDownloads = pinnedLibrary != null,
                            offlineIds = sharedOfflineIds, onOffline = { playlist ->
                                toggleOfflineGroup(OfflineGroup(OfflineGroupKind.SharedPlaylist, playlist.id, playlist.name, playlist.trackIds))
                            })
                    } else CollectionsPage(
                        collections, availableDesktopPlaylists, desktopPlaylistsLimited, player::play,
                        { list, index -> playAvailable(list, index, player::playInOrder) }, player::addToQueue,
                        player::addToQueue, ::downloadTracksBatch, library = librarySnapshot?.tracksBySource?.get(LibrarySource.All).orEmpty(),
                        offlinePlaylistAction = { playlist ->
                            pinnedLibrary?.let {
                                val group = playlist.offlineGroup()
                                OfflineGroupAction(offlineLabel(groupsByKey[group.key], copiesById)) { toggleOfflineGroup(group) }
                            }
                        },
                        onSharedCollection = { if (shared == null) navigateTo(Page.Account, false) else showSharedCollection = true },
                    )
                    Page.Account->AccountPage(accountRepo,account,settings.desktopUrl.orEmpty(),desktopStatus,desktopTracks.size,{account=it},{settings.requireSecureDesktopAccess();desktopAuthorizationRevision++},onAccountDeleted={
                        if(playback.playing&&playback.queue.getOrNull(playback.currentIndex)?.uri?.scheme=="http")player.toggle()
                    },onScanDesktop={
                        if(!account.signedIn){account=account.copy(message="Entre no Cobre ID antes de parear o Desktop.",error=true)}
                        else {
                            val options=GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                            GmsBarcodeScanning.getClient(context,options).startScan()
                                .addOnSuccessListener { barcode ->
                                    val raw=barcode.rawValue
                                    if(raw.isNullOrBlank())account=account.copy(message="O QR não contém dados de pareamento.",error=true)
                                    else scope.launch {
                                        account=account.copy(busy=true,message="Validando QR e solicitando aprovação…",error=false)
                                        runCatching {
                                            if(raw.trim().startsWith("cobre://tv-pair",ignoreCase=true)){
                                                val tv=parseTvPairingQr(raw,accountRepo.serverUrl)
                                                val device=accountRepo.authorizeTv(tv.userCode)
                                                ScannedCobrePairing(tv=device)
                                            }else{
                                                val pairing=parseDesktopPairingQr(raw)
                                                val request=accountRepo.requestDesktopAccess(pairing.hostId)
                                                accountRepo.awaitDesktopAccess(pairing.hostId, request) { reconnecting ->
                                                    val message = if (reconnecting) "Aguardando a rede para concluir o pareamento…"
                                                        else "Abra Conta Cobre no Desktop e aprove o pedido."
                                                    account = account.copy(busy = true, message = message, error = false)
                                                }
                                                ScannedCobrePairing(desktop=pairing)
                                            }
                                        }.onSuccess { pairing ->
                                            if(pairing.tv!=null){
                                                account=account.copy(busy=false,message="${pairing.tv.name} autorizada. A TV está entrando no Cobre ID.",error=false)
                                            }else{
                                                val desktop=pairing.desktop?:throw CobreIdException("QR de conexão vazio.")
                                                settings.saveDesktopUrl(desktop.origin);settings.requireSecureDesktopAccess();desktopRefreshKey++;desktopAuthorizationRevision++
                                                account=account.copy(busy=false,message="Desktop pareado e biblioteca conectando. A permissão pode ser renovada por até 30 dias.",error=false)
                                            }
                                        }.onFailure { error -> account=account.copy(busy=false,message=error.message?:"Não foi possível parear o Desktop.",error=true) }
                                    }
                                }
                                .addOnFailureListener { error -> account=account.copy(message=error.message?:"Não foi possível ler o QR.",error=true) }
                        }
                    },onDiscoveredDesktop={desktop->
                        if(!account.signedIn){account=account.copy(message="Entre no Cobre ID antes de conectar o computador.",error=true)}
                        else scope.launch {
                            account=account.copy(busy=true,message="Solicitando acesso a ${desktop.name}…",error=false)
                            runCatching {
                                val request=accountRepo.requestDesktopAccess(desktop.hostId)
                                accountRepo.awaitDesktopAccess(desktop.hostId, request) { reconnecting ->
                                    val message = if (reconnecting) "Aguardando a rede para concluir o pareamento…"
                                        else "Abra Conta Cobre no Desktop e aprove o pedido."
                                    account = account.copy(busy = true, message = message, error = false)
                                }
                            }.onSuccess {
                                settings.saveDesktopUrl(desktop.origin);settings.requireSecureDesktopAccess();desktopRefreshKey++;desktopAuthorizationRevision++
                                account=account.copy(busy=false,message="${desktop.name} pareado. A biblioteca está conectando.",error=false)
                            }.onFailure { error->account=account.copy(busy=false,message=error.message?:"Não foi possível conectar ao computador.",error=true) }
                        }
                    },onConnectRemoteDesktop={origin->settings.saveDesktopUrl(origin);settings.requireSecureDesktopAccess();desktopRefreshKey++;desktopAuthorizationRevision++})
                    Page.Settings->SettingsPage(settings,folderUri,desktopStatus,desktopTracks.size,offlineStorage,offlineClearBusy,offlineClearMessage,backupStatus,backupBusy,{exportSettingsBackup.launch("cobre-mobile-backup.json")},{importSettingsBackup.launch(arrayOf("application/json","text/json"))},updateInfo?.let{"Atualização ${it.version} disponível."}?:updateStatus,BuildConfig.PLAY_DISTRIBUTION,updateBusy,updateProgress,updateFile!=null,{folderPicker.launch(folderUri?.let{Uri.parse(it)})},{folderUri?.let{old->runCatching{context.contentResolver.releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION)}};settings.setFolder(null);folderUri=null},{
                        if(!offlineClearBusy){
                            val offlineUris=offlineTracks.mapTo(hashSetOf()){it.uri}
                            if(playback.playing&&playback.queue.getOrNull(playback.currentIndex)?.uri?.let{it in offlineUris}==true)player.toggle()
                            playback.queue.indices.reversed().filter{playback.queue[it].uri in offlineUris}.forEach(player::removeFromQueue)
                            offlineClearBusy=true;offlineClearMessage=""
                            shared?.clearOfflinePins()
                            OfflineJobs.cancel(context)
                            scope.launch{runCatching{withContext(Dispatchers.IO){offlinePins.clear()};offlineStore.clearAll()}.onSuccess{count->offlineClearMessage=if(count==0)"Nenhum download estava salvo." else "$count faixas removidas e espaço liberado."}.onFailure{offlineClearMessage=it.message?:"Não foi possível remover os downloads."};offlineClearBusy=false}
                        }
                    },{navigateTo(Page.Account,false)},{desktopRefreshKey++},{checkForMobileUpdate(true)},{downloadOrInstallUpdate()}, onReviewLibrary = { reviewLibraryOpen = true })
                }
            }
            if(playback.hasItem) MiniPlayer(playback,player,compact=LocalWideMobileLayout.current){fullPlayer=true}
            else if (!LocalWideMobileLayout.current && page == Page.Library && !search && hasDesktopGrant && desktopOrigin.isNotBlank()) {
                DesktopRemoteEntry(accountRepo, desktopOrigin, Modifier.padding(horizontal = 18.dp, vertical = 5.dp))
            }
            }
        }
    }
    }
    }

    if (reviewLibraryOpen) {
        val openAlbumFromReview: (Album) -> Unit = { selected ->
            reviewLibraryOpen = false
            navigateTo(Page.Library, false)
            query = ""
            artist = null
            album = selected
        }
        suspend fun refreshReviewMetadata(affected: Set<String>) {
            corrections = correctionsStore.load()
            reviewUndoAvailable = correctionsStore.canUndoReview()
            CoverArtworkEvents.changed()
            val replacements = withContext(Dispatchers.Default) {
                rawTracks.orEmpty().mapNotNull { track ->
                    val key = track.libraryIdentity()
                    if (key in affected) key to (corrections[key]?.apply(track) ?: track) else null
                }.toMap()
            }
            player.updateQueueMetadata(replacements)
            collections.updateTags(replacements)
        }

        LibraryReviewDialog(allTracks.orEmpty(), libraryReview, reviewUndoAvailable, desktopOrigin,
            accountRepo.desktopHostId(), accountRepo.currentDesktopGrantToken(),
            editSync?.status.orEmpty(), editSync?.takeIf { editSyncAccount && collectionGrant != null }?.let { sync -> { sync.enable() } },
            onApply = { approved ->
                val edits = approved.flatMap { it.changes.entries }.associate { it.key to it.value }
                val covers = approved.mapNotNull { proposal -> proposal.cover?.let { proposal.album.key to it } }.toMap()
                val current = withContext(Dispatchers.Default) { allTracks.orEmpty().associateBy(Track::libraryIdentity) }
                check(edits.all { (key, value) -> current[key]?.reviewTags() == value.before }) {
                    "A biblioteca mudou. Volte e gere uma nova prévia."
                }
                check(withContext(Dispatchers.IO) {
                    approved.filter { it.cover != null }.all { proposal ->
                        val anchor = proposal.album.tracks.firstOrNull()?.libraryIdentity()?.let(current::get)
                        anchor != null && anchor.albumGroupKey() == proposal.album.key && coverArtwork.coverFile(anchor) == null
                    }
                }) { "Uma das capas mudou. Volte e gere uma nova prévia." }
                withContext(kotlinx.coroutines.NonCancellable) {
                    correctionsStore.applyReview(edits.mapValues { it.value.after }, covers)
                    refreshReviewMetadata(edits.keys)
                }
            },
            onUndo = {
                withContext(kotlinx.coroutines.NonCancellable) {
                    refreshReviewMetadata(correctionsStore.undoReview())
                }
            },
            onOpen = openAlbumFromReview,
            onRepair = { selected -> openAlbumFromReview(selected); repairAlbum = selected },
            onCover = { selected -> openAlbumFromReview(selected); coverSearchAlbum = selected },
            onClose = { reviewLibraryOpen = false })
    }
    coverSearchAlbum?.let{selected->CoverSearchDialog(selected,coverArtwork,{coverSearchAlbum=null})}
    albumInfoAlbum?.let{selected->AlbumInfoDialog(selected,albumInfoRepository){albumInfoAlbum=null}}
    repairAlbum?.let { selected ->
        val selectedKeys = selected.tracks.map(Track::libraryIdentity).toSet()
        val folder = selected.tracks.map(Track::folderKey).distinct().singleOrNull()
        val neighbors = remember(folder, allTracksIdentity, selected) {
            if (folder == null) emptyList() else allTracks.orEmpty().filter {
                it.folderKey == folder && it.libraryIdentity() !in selectedKeys
            }.take(150)
        }
        AlbumRepairDialog(selected, neighbors, albumInfoRepository, selectedKeys.any(corrections::containsKey), onApply = { updates, reorder ->
            correctionsStore.save(updates)
            corrections = corrections + updates
            val raw = rawTracks.orEmpty().associateBy(Track::libraryIdentity)
            val replacements = updates.mapNotNull { (key, change) -> raw[key]?.let { key to change.apply(it) } }.toMap()
            player.updateQueueMetadata(replacements, reorder)
            collections.updateTags(replacements)
            val corrected = (selected.tracks + neighbors.filter { it.libraryIdentity() in replacements })
                .map { replacements[it.libraryIdentity()] ?: it }
            album = library.albums(corrected).maxByOrNull { item -> item.tracks.count { it.libraryIdentity() in replacements } }
        }, onReset = {
            correctionsStore.remove(selectedKeys)
            corrections = corrections - selectedKeys
            val original = rawTracks.orEmpty().filter { it.libraryIdentity() in selectedKeys }
            val replacements = original.associateBy(Track::libraryIdentity)
            player.updateQueueMetadata(replacements)
            collections.updateTags(replacements)
            album = library.albums(original).maxByOrNull { it.tracks.size }
        }, onClose = { repairAlbum = null })
    }
    if(showUpdatePrompt&&updateInfo!=null&&installedReleaseNotes==null){
        val latest=updateInfo!!
        LaunchedEffect(latest.version){updateNoticePrefs.edit().putString("shown_version",latest.version).apply()}
        AlertDialog(
            onDismissRequest={if(!updateBusy)showUpdatePrompt=false},
            title={Text("Atualização disponível · ${latest.version}")},
            text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text(latest.notes.ifBlank{"Há uma nova versão do Cobre Mobile."},color=Tx,maxLines=12,overflow=TextOverflow.Ellipsis)
                if(updateBusy&&updateFile==null){LinearProgressIndicator(progress={updateProgress/100f},modifier=Modifier.fillMaxWidth());Text("Baixando e validando o APK… $updateProgress%",color=Mu,style=MaterialTheme.typography.bodySmall)}
                Text(updateStatus,color=Mu,style=MaterialTheme.typography.bodySmall)
                Text("O Android pedirá confirmação antes de instalar. O Cobre verifica a assinatura e mantém os dados do app.",color=Mu,style=MaterialTheme.typography.bodySmall)
            }},
            confirmButton={TextButton(onClick={if(updateFile==null)downloadOrInstallUpdate()else installUpdate()},enabled=!updateBusy){Text(if(updateFile==null)"Baixar atualização" else "Instalar",color=MaterialTheme.colorScheme.primary)}},
            dismissButton={TextButton(onClick={showUpdatePrompt=false},enabled=!updateBusy){Text("Agora não",color=Mu)}},
        )
    }
    installedReleaseNotes?.let{notes->
        AlertDialog(
            onDismissRequest={installedReleaseNotes=null},
            title={Text("Cobre Mobile atualizado · ${BuildConfig.VERSION_NAME}")},
            text={Text(notes,color=Tx,maxLines=16,overflow=TextOverflow.Ellipsis)},
            confirmButton={TextButton(onClick={installedReleaseNotes=null}){Text("Entendi",color=MaterialTheme.colorScheme.primary)}},
        )
    }
}

@Composable
private fun CobreBackHandler(enabled: () -> Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled(), onBack = onBack)
}

private suspend fun sendMeasuredPresence(repository:CobreIdRepository,context:android.content.Context,catalogResponseMs:Long?,track:Track?=null,playing:Boolean=false,positionMs:Long=0L){
    val metrics=StreamMetrics.recent(context)
    repository.sendPresence(catalogResponseMs,metrics?.latencyMs,metrics?.bytesPerSecond,metrics?.ageMs,track?.title.orEmpty(),track?.artist.orEmpty(),track?.album.orEmpty(),playing,positionMs.coerceAtLeast(0L)/1000L,track?.durationMs?.coerceAtLeast(0L)?.div(1000L)?:0L)
}
