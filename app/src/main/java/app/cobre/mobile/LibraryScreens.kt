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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

// Telas da biblioteca: cabeçalho, álbuns, artistas, faixas, fila e coleções.
@Composable internal fun Header(page:Page,search:Boolean,query:String,onQuery:(String)->Unit,onSearch:()->Unit,onQueue:()->Unit,onCollection:()->Unit,onRefresh:()->Unit, auxiliaryAction: @Composable () -> Unit = {}){
    val title = when (page) {
        Page.Library -> if (search) "Buscar" else "Biblioteca"
        Page.Queue -> "A seguir"
        Page.Collections -> "Minha coleção"
        Page.Account -> "Conexões"
        Page.Settings -> "Configurações"
    }
    val field: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedTextField(query, onQuery, modifier,
            placeholder = { Text("Buscar faixa, álbum ou artista", color = CobreColors.Pedra) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary) },
            singleLine = true, shape = RoundedCornerShape(99.dp), colors = fieldColors())
    }
    val actions: @Composable () -> Unit = {
        if (page == Page.Library && search) IconButton(onClick = onSearch) {
            Icon(Icons.Default.Close, "Fechar busca", tint = CobreColors.Creme)
        }
        if (page == Page.Library && !search) {
            IconButton(onClick = onCollection) { Icon(Icons.Default.FavoriteBorder, "Minha coleção", tint = CobreColors.Pedra) }
            IconButton(onClick = onQueue) { Icon(Icons.Default.QueueMusic, "Fila", tint = CobreColors.Pedra) }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Atualizar biblioteca", tint = MaterialTheme.colorScheme.primary) }
        }
        if (page == Page.Collections) IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, "Atualizar coleção", tint = MaterialTheme.colorScheme.primary)
        }
        auxiliaryAction()
    }
    if (LocalWideMobileLayout.current) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (page == Page.Library && search) {
                Box(Modifier.weight(1f).padding(end = 6.dp)) {
                    field(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(vertical = 2.dp))
                }
            } else {
                Text(title, modifier = Modifier.weight(1f), color = CobreColors.Creme, fontFamily = CobreDisplay,
                    fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
        return
    }
    // Como o Desktop: marca à esquerda, ações à direita e o título da página grande logo abaixo.
    Column(Modifier.fillMaxWidth().padding(bottom=6.dp)){
        Row(Modifier.fillMaxWidth().height(52.dp).padding(start=16.dp,end=6.dp),verticalAlignment=Alignment.CenterVertically){
            CobreBrandRing(24.dp)
            Text("Cobre",color=CobreColors.Creme,fontFamily=CobreDisplay,fontWeight=FontWeight.ExtraBold,fontSize=17.sp,letterSpacing=(-0.025).em,modifier=Modifier.padding(start=10.dp).weight(1f))
            actions()
        }
        CobrePageTitle(title, Modifier.padding(start = 18.dp, end = 18.dp, top = 2.dp))
        if (page == Page.Library && search) field(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp))
    }
}

@Composable internal fun LibraryPage(tracks:List<Track>,library:LocalLibrary,catalog:State<LibraryCatalog?>,collections:LibraryCollections,offlineTracks:List<Track>,downloadMessage:String,downloadProgress:Int,activeDownload:String?,onDownload:(Track)->Unit,onDownloadBatch:(List<Track>,String)->Unit,tab:LibraryTab,query:String,selectedAlbum:()->Album?,artist:Artist?,source:LibrarySource,sourceCounts:Map<LibrarySource,Int>,desktopStatus:String,onOpenConnections:()->Unit,onSource:(LibrarySource)->Unit,onTab:(LibraryTab)->Unit,onAlbum:(Album)->Unit,onArtist:(Artist)->Unit,onBack:()->Unit,onPlay:(List<Track>,Int)->Unit,onQueue:(Track)->Unit,onSearchCovers:(Album)->Unit,onAlbumInfo:(Album)->Unit,onRepair:(Album)->Unit,currentUri:Uri?=null,albumGridState:LazyGridState=rememberLazyGridState(),albumLayout:MobileAlbumLayout=MobileAlbumLayout.Square,
    selectedRecord:String?=null,onRecordSelected:(String)->Unit={},albumOrder:AlbumOrder=AlbumOrder.Artist,
    onAlbumOrder:(AlbumOrder)->Unit={}, onReviewLibrary:()->Unit={},
    savedShelf: StartupAlbumShelf? = null,
    startupScope: StartupShelfScope,
    offlineAlbumAction:(Album)->OfflineGroupAction?={null},
    albumCopies: Map<String, AlbumCopy> = emptyMap(), onPlayCopy: (List<Track>) -> Unit = {}) {
    val wide = LocalWideMobileLayout.current
    var pendingDates by androidx.compose.runtime.saveable.rememberSaveable(artist?.name) { mutableStateOf(false) }
    val recordMotion = artist == null && tab == LibraryTab.Albums &&
        albumLayout == MobileAlbumLayout.Records && animationsEnabled()
    val detail: @Composable (Album, Modifier) -> Unit = { item, artwork ->
        AlbumPage(item, collections, onBack, onPlay, onQueue, onDownloadBatch,
            { onSearchCovers(item) }, { onAlbumInfo(item) }, { onRepair(item) }, artwork, offlineAlbumAction(item),
            albumCopies[item.key], onPlayCopy)
    }
    val q=query.trim().lowercase()
    val preview = savedShelf?.takeIf { source == LibrarySource.All && artist == null && tab == LibraryTab.Albums && q.isBlank() }
    var pendingAlbumKey by remember(source, tab, q, startupScope) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val trackSnapshotIdentity=IdentityKey(tracks)
    val filtered = if (q.isBlank()) tracks else produceState(tracks, trackSnapshotIdentity, q) {
        delay(100)
        value = withContext(Dispatchers.Default) {
            tracks.filter {
                it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true) ||
                    it.albumArtist.contains(q, ignoreCase = true) || it.album.contains(q, ignoreCase = true)
            }
        }
    }.value
    val currentCatalog = catalog.value?.takeIf { it.tracks === tracks }
    LaunchedEffect(pendingAlbumKey, IdentityKey(currentCatalog), preview) {
        val key = pendingAlbumKey ?: return@LaunchedEffect
        val album = currentCatalog?.albums?.firstOrNull { it.key == key }
        if (album != null) {
            pendingAlbumKey = null
            onAlbum(album)
        } else if (preview == null && currentCatalog != null) {
            pendingAlbumKey = null
            Toast.makeText(context, "Este álbum saiu da biblioteca.", Toast.LENGTH_SHORT).show()
        }
    }
    val libraryViews = if (filtered === tracks) currentCatalog?.views
    else produceState<LibraryViews?>(null, IdentityKey(currentCatalog, filtered)) {
        value = withContext(Dispatchers.Default) {
            val albums = currentCatalog?.albums ?: return@withContext null
            val matches = filtered.mapTo(hashSetOf()) { it.uri }
            buildLibraryViews(library, albums.filter { album -> album.tracks.any { it.uri in matches } })
        }
    }.value
    if (artist != null) {
        val current = libraryViews?.artists?.firstOrNull { it.name == artist.name } ?: artist
        val pending = current.albums.count { it.year <= 0 }
        val available = current.albums.filter { (it.year <= 0) == pendingDates }
        RetainedLibraryView(selectedAlbum, detail) { Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (wide) 0.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar", tint = MaterialTheme.colorScheme.primary) }
                Column(Modifier.weight(1f)) {
                    Text(current.name, color = Tx, style = MaterialTheme.typography.titleLarge)
                    Text(if (pendingDates) "Datas a confirmar" else "${current.albums.size} álbuns · ${current.tracks.size} faixas",
                        color = Mu, style = MaterialTheme.typography.labelSmall)
                }
                if (pending > 0 || pendingDates) AlbumOrderMenu(
                    AlbumOrder.Artist, onAlbumOrder, pending, pendingDates, { pendingDates = it }, allowOrdering = false,
                )
            }
            if (available.isEmpty()) AlbumDateEmpty(pendingDates, pending) { pendingDates = !pendingDates }
            else AlbumGrid(available, onAlbum, { onPlay(it, 0) }, { it.forEach(onQueue) }, currentUri, onRepair,
                layout = if (albumLayout == MobileAlbumLayout.Round) albumLayout else MobileAlbumLayout.Square)
        } }
        return
    }
    val browse: @Composable (Boolean, @Composable (Album) -> Modifier) -> Unit = { opening, artwork ->
        Column(Modifier.fillMaxSize()){
            val counts = preview?.counts ?: sourceCounts
            val openAlbum: (Album) -> Unit = { entry ->
                if (preview == null) onAlbum(entry)
                else {
                    val live = currentCatalog?.albums?.firstOrNull { it.key == entry.key }
                    if (live != null) onAlbum(live) else {
                        pendingAlbumKey = entry.key
                        Toast.makeText(context, "Abrindo álbum assim que a biblioteca atualizar.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            if(downloadMessage.isNotBlank()) CobreCard(Modifier.padding(start=16.dp,end=16.dp,top=if(wide)3.dp else 10.dp)){
                Column(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(downloadMessage,color=CobreColors.Creme,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                    if(activeDownload!=null) LinearProgressIndicator(progress={downloadProgress/100f},modifier=Modifier.fillMaxWidth(),color=MaterialTheme.colorScheme.primary,trackColor=CobreColors.Trilho)
                }
            }
            val pendingCount = preview?.pending?.size ?: libraryViews?.pending?.size ?: 0
            val orderAction: (@Composable () -> Unit)? = if (tab == LibraryTab.Albums && (preview != null || filtered.isNotEmpty())) {
                { AlbumOrderMenu(albumOrder, onAlbumOrder, pendingCount, pendingDates, { pendingDates = it }, onReview = onReviewLibrary) }
            } else null
            CobreTabs(
                listOf("Álbuns", "Artistas", "Faixas"), tab.ordinal,
                if (!wide && orderAction == null) "${filtered.size} faixas" else null,
                Modifier.padding(top = if (wide) 0.dp else 4.dp), compact = wide,
                trailingAction = { LibraryActions(source, counts, desktopStatus, onSource, onOpenConnections, orderAction) },
            ) { onTab(LibraryTab.entries[it]) }
            when{preview == null && filtered.isEmpty() && savedShelf != null->Loading("Atualizando sua biblioteca…")
                preview == null && filtered.isEmpty()->EmptyState(Icons.Default.LibraryMusic,if(source==LibrarySource.Downloaded)"Nenhuma faixa baixada" else if(q.isBlank())"Sua biblioteca está vazia" else "Nada encontrado",if(source==LibrarySource.Downloaded)"Na aba Computador, abra Faixas e toque no ícone de download para ouvir sem conexão." else if(q.isBlank()&&desktopStatus.isNotBlank()&&!desktopStatus.startsWith("Computador conectado"))desktopStatus else if(q.isBlank())"Conecte o computador para acessar sua coleção, ou escolha uma pasta local nas configurações." else "Tente outro nome de faixa, álbum ou artista.",actionLabel=if(source==LibrarySource.Downloaded)"" else "Conectar computador",action=if(source==LibrarySource.Downloaded)null else onOpenConnections)
                tab == LibraryTab.Albums -> {
                    val catalog = libraryViews
                    val available = if (pendingDates) preview?.pending ?: catalog?.pending else preview?.albums ?: catalog?.albums(albumOrder)
                    when {
                        available == null -> Loading("Organizando álbuns…")
                        available.isEmpty() -> AlbumDateEmpty(pendingDates, pendingCount) { pendingDates = !pendingDates }
                        albumLayout == MobileAlbumLayout.Records -> MobileRecordCarousel(
                            available, selectedRecord, onRecordSelected, openAlbum,
                            { onPlay(it, 0) }, { it.forEach(onQueue) }, onRepair, opening, artwork, preview != null,
                        )
                        else -> AlbumGrid(available, openAlbum, { onPlay(it, 0) }, { it.forEach(onQueue) },
                            currentUri, onRepair, albumGridState, albumLayout, preview != null)
                    }
                }
                tab==LibraryTab.Artists->if(libraryViews==null)Loading("Organizando artistas…")else ArtistList(libraryViews.artists,onArtist)
                else->TrackList(filtered,{i->onPlay(filtered,i)},onQueue,collections,offlineTracks,activeDownload,onDownload,currentUri)}
        }
    }
    if (recordMotion) RecordAlbumTransition(selectedAlbum, browse, detail)
    else RetainedLibraryView(selectedAlbum, detail) { browse(false) { Modifier } }
}

/** Keep the existing lazy cells and scroll state. Only the visible screen is measured or placed. */
@Composable
private fun RetainedLibraryView(
    selectedAlbum: () -> Album?,
    detail: @Composable (Album, Modifier) -> Unit,
    browse: @Composable () -> Unit,
) {
    val active = selectedAlbum()
    var lastOpened by remember { mutableStateOf<Album?>(null) }
    val recent = active ?: lastOpened
    SideEffect { if (active != null) lastOpened = active }
    Layout(modifier = Modifier.fillMaxSize(), content = {
        Box(Modifier.fillMaxSize()) { browse() }
        recent?.let { album ->
            key(album.key) { Box(Modifier.fillMaxSize()) { detail(album, Modifier) } }
        }
    }) { screens, constraints ->
        val visible = screens[if (active == null) 0 else 1].measure(constraints)
        layout(visible.width, visible.height) { visible.placeRelative(0, 0) }
    }
}

private fun librarySourceIcon(source: LibrarySource) = when (source) {
    LibrarySource.All -> Icons.Default.LibraryMusic
    LibrarySource.Phone -> Icons.Default.PhoneAndroid
    LibrarySource.Desktop -> Icons.Default.Computer
    LibrarySource.Downloaded -> Icons.Default.Download
}

@Composable
private fun LibraryActions(
    source: LibrarySource, counts: Map<LibrarySource, Int>, desktopStatus: String,
    onSource: (LibrarySource) -> Unit, onOpenConnections: () -> Unit, orderAction: (@Composable () -> Unit)?,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            IconButton(onClick = { expanded = true }, modifier = Modifier.size(44.dp)) {
                Icon(librarySourceIcon(source), "Fontes da biblioteca · ${source.label}", modifier = Modifier.size(19.dp),
                    tint = if (source == LibrarySource.All) Mu else MaterialTheme.colorScheme.primary)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                LibrarySource.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text("${option.label} · ${counts[option] ?: 0}") },
                        leadingIcon = { Icon(librarySourceIcon(option), null) },
                        trailingIcon = { if (option == source) Icon(Icons.Default.Check, "Selecionada") },
                        onClick = { onSource(option); expanded = false },
                    )
                }
                DropdownMenuItem(
                    text = { Text(if (desktopStatus.startsWith("Computador conectado")) "Conexões · PC conectado" else "Conexões") },
                    leadingIcon = { Icon(Icons.Default.Devices, null) },
                    onClick = { expanded = false; onOpenConnections() },
                )
            }
        }
        orderAction?.invoke()
    }
}

@Composable
private fun AlbumOrderMenu(
    order: AlbumOrder, onOrder: (AlbumOrder) -> Unit, pending: Int, showPending: Boolean,
    onPending: (Boolean) -> Unit, allowOrdering: Boolean = true, onReview: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Default.Sort, "Ordenar álbuns", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (allowOrdering) AlbumOrder.entries.forEach { option ->
                DropdownMenuItem(text = { Text(option.label) },
                    trailingIcon = { if (option == order) Icon(Icons.Default.Check, "Selecionado") },
                    onClick = { expanded = false; onPending(false); if (option != order) onOrder(option) })
            }
            if (pending > 0 || showPending) {
                DropdownMenuItem(
                    text = { Text(if (showPending) "Ver discografia" else "Datas a confirmar ($pending)") },
                    leadingIcon = { Icon(Icons.Default.Event, null) },
                    onClick = { expanded = false; onPending(!showPending) },
                )
            }
            if (onReview != null) {
                DropdownMenuItem(
                    text = { Text("Revisar biblioteca") },
                    leadingIcon = { Icon(Icons.Default.FactCheck, null) },
                    onClick = { expanded = false; onReview() },
                )
            }
        }
    }
}

@Composable
private fun AlbumDateEmpty(showPending: Boolean, pending: Int, onToggle: () -> Unit) {
    if (showPending) EmptyState(Icons.Default.Event, "Nenhuma data pendente", "Os álbuns já estão disponíveis na discografia.",
        actionLabel = "Ver discografia", action = onToggle)
    else EmptyState(Icons.Default.Event, "Datas a confirmar",
        "O Cobre procura as datas dos lançamentos. Você também pode abrir um álbum e corrigir os metadados.",
        actionLabel = if (pending > 0) "Ver álbuns" else "", action = if (pending > 0) onToggle else null)
}

internal class LibrarySnapshot(
    val rawTracks: List<Track>,
    val correctedTracks: List<Track>,
    val tracksBySource: Map<LibrarySource, List<Track>>,
    val albumCopies: Map<String, AlbumCopy>,
) {
    val sourceCounts = tracksBySource.mapValues { it.value.size }
}

internal data class AlbumCopy(val label: String, val tracks: List<Track>)

private fun Track.catalogSong() = CatalogSong(albumArtist.ifBlank { artist }, album, year, artist, title,
    discNumber.coerceAtLeast(1), trackNumber, (durationMs + 500L) / 1000L).normalized()

private fun completeEditions(tracks: List<Track>): Map<List<CatalogSong>, List<Track>> =
    tracks.groupBy(Track::albumGroupKey).values.mapNotNull { album ->
        catalogAlbumSignature(album.map(Track::catalogSong))?.let { it to album }
    }.groupBy({ it.first }, { it.second }).mapNotNull { (signature, albums) ->
        albums.singleOrNull()?.let { signature to it }
    }.toMap()

internal fun buildLibrarySnapshot(
    local: List<Track>, offline: List<Track>, remote: List<Track>, corrections: Map<String, TrackCorrection>,
): LibrarySnapshot {
    val raw = buildList(local.size + offline.size + remote.size) {
        addAll(local)
        addAll(offline)
        addAll(remote)
    }
    val corrected = if (corrections.isEmpty()) raw else raw.map {
        corrections[it.libraryIdentity()]?.apply(it) ?: it
    }
    val bySource = LibrarySource.entries.associateWith { selectLibrarySource(corrected, it) }
    val onPhone = bySource.getValue(LibrarySource.Phone)
    val onDesktop = bySource.getValue(LibrarySource.Desktop)
    val copies = if (onPhone.isEmpty() || onDesktop.isEmpty()) emptyMap() else buildMap {
        val desktop = completeEditions(onDesktop)
        completeEditions(onPhone).forEach { (signature, phone) ->
            val computer = desktop[signature] ?: return@forEach
            val order = compareBy<Track>({ it.discNumber.coerceAtLeast(1) }, { it.trackNumber })
            put(phone.first().albumGroupKey(), AlbumCopy("Tocar pelo computador", computer.sortedWith(order)))
            put(computer.first().albumGroupKey(), AlbumCopy("Tocar pelo celular", phone.sortedWith(order)))
        }
    }
    return LibrarySnapshot(raw, corrected, bySource, copies)
}

internal class LibraryViews(
    private val artistOrder: List<Album>,
    private val releaseOrder: List<Album>,
    val pending: List<Album>,
    val artists: List<Artist>,
) {
    fun albums(order: AlbumOrder) = if (order == AlbumOrder.Artist) artistOrder else releaseOrder
}

internal class LibraryCatalog(val tracks: List<Track>, val albums: List<Album>, val views: LibraryViews)

@Composable
internal fun rememberLibraryCatalog(tracks: List<Track>?, library: LocalLibrary): State<LibraryCatalog?> {
    val context = LocalContext.current.applicationContext
    val dates = remember(context) { AlbumReleaseDates(context) }
    val identity = IdentityKey(tracks)
    return produceState<LibraryCatalog?>(null, identity) {
        val items = tracks ?: return@produceState
        val albums = withContext(Dispatchers.Default) { library.groupAlbums(items) }
        dates.resolve(albums) { updated ->
            value = withContext(Dispatchers.Default) { LibraryCatalog(items, updated, buildLibraryViews(library, updated)) }
        }
    }
}

private fun buildLibraryViews(library: LocalLibrary, albums: List<Album>): LibraryViews {
    val artistOrder = AlbumOrder.Artist.arrange(albums)
    val (dated, pending) = artistOrder.partition { it.year > 0 }
    return LibraryViews(
        dated,
        AlbumOrder.Release.arrange(dated),
        pending,
        library.artistsFromAlbums(artistOrder),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun AlbumGrid(albums:List<Album>,onClick:(Album)->Unit,onPlayAlbum:(List<Track>)->Unit={},onQueueAlbum:(List<Track>)->Unit={},playingUri:Uri?=null,onRepair:(Album)->Unit,state:LazyGridState=rememberLazyGridState(),layout:MobileAlbumLayout=MobileAlbumLayout.Square, preview:Boolean=false){
    val accent=MaterialTheme.colorScheme.primary
    val shape = if (layout == MobileAlbumLayout.Round) CircleShape else RoundedCornerShape(14.dp)
    val wide = LocalWideMobileLayout.current
    val coverPixels = if (wide && LocalDensity.current.density < 2f) 256 else 320
    LazyVerticalGrid(
        columns = if (wide) GridCells.Adaptive(104.dp) else GridCells.Fixed(2), state = state,
        contentPadding = if (wide) PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            else PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 22.dp),
    ) {
        items(albums,key=Album::key){a->
            var menu by remember{mutableStateOf(false)}
            val playing=playingUri!=null&&a.tracks.any{it.uri==playingUri}
            Box {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(onClick={onClick(a)},onLongClickLabel="Opções do álbum",onLongClick=if(preview)null else ({menu=true})),horizontalAlignment=Alignment.CenterHorizontally) {
                    // Moldura de destaque no álbum que está tocando.
                    Box((if (wide) Modifier.widthIn(max = 126.dp) else Modifier).fillMaxWidth().aspectRatio(1f).then(if(playing)Modifier.border(1.5.dp,accent,shape).padding(3.dp) else Modifier)){
                        Cover(a.tracks.first(),Modifier.fillMaxSize().clip(shape).border(1.dp,CobreColors.Linha,shape),
                            pixels = coverPixels, allowRemote = !preview)
                    }
                    Text(a.title,color=CobreColors.Creme,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold,fontSize=if(wide)13.sp else 14.sp,textAlign=TextAlign.Center,modifier=Modifier.padding(top=if(wide)4.dp else 10.dp))
                    Text(buildString{append(a.artist);if(a.year>0)append(" · ${a.year}")}.uppercase(),color=CobreColors.Pedra,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall,fontSize=10.5.sp,textAlign=TextAlign.Center,modifier=Modifier.padding(top=2.dp))
                }
                if (!preview) AlbumLayoutMenu(menu, { menu = false }, a, onClick, onPlayAlbum, onQueueAlbum, onRepair)
            }
        }
    }
}

internal fun selectLibrarySource(tracks:List<Track>,source:LibrarySource):List<Track>{
    val selected=when(source){LibrarySource.All->tracks;LibrarySource.Phone->tracks.filter{it.uri.scheme!="http"&&it.uri.scheme!="file"};LibrarySource.Desktop->tracks.filter{it.uri.scheme=="http"};LibrarySource.Downloaded->tracks.filter{it.uri.scheme=="file"}}
    if(source!=LibrarySource.All)return selected
    val candidates = selected.distinctBy(Track::libraryIdentity)
    val firstSource = candidates.firstOrNull()?.let { (it.sourceUri ?: it.uri).scheme }
    if (candidates.none { (it.sourceUri ?: it.uri).scheme != firstSource }) return candidates
    val groupByTrack = candidates.associateWith(Track::albumGroupKey)
    val songs = candidates.associateWith(Track::catalogSong)
    val editionIds = HashMap<List<CatalogSong>, Int>()
    val counterparts = candidates.groupBy { groupByTrack.getValue(it) }.mapValues { (_, albumTracks) ->
        catalogAlbumSignature(albumTracks.map(songs::getValue))?.let { edition ->
            editionIds.getOrPut(edition) { editionIds.size }
        }
    }
    return mergeCatalogSources(candidates, { (it.sourceUri ?: it.uri).scheme.orEmpty() }) { track ->
        val group = groupByTrack.getValue(track)
        val counterpart = counterparts[group]
        Triple(counterpart, if (counterpart == null) group else "", songs.getValue(track))
    }
}

@Composable internal fun ArtistList(artists: List<Artist>, onClick: (Artist) -> Unit) {
    val wide = LocalWideMobileLayout.current
    val artistRow: @Composable (Artist) -> Unit = { artist ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (wide) 50.dp else 64.dp)
                .clickable { onClick(artist) }.padding(vertical = if (wide) 3.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(if (wide) 34.dp else 52.dp).clip(CircleShape).background(CobreColors.Elevado)
                    .border(1.dp, CobreColors.Linha, CircleShape), contentAlignment = Alignment.Center,
            ) {
                Text(artist.name.take(1).uppercase(), color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold, fontSize = if (wide) 15.sp else 20.sp)
            }
            Column(Modifier.weight(1f).padding(start = if (wide) 9.dp else 14.dp)) {
                Text(artist.name, color = CobreColors.Creme, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold)
                Text("${artist.albums.size} álbuns · ${artist.tracks.size} faixas".uppercase(), color = CobreColors.Pedra,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.KeyboardArrowRight, null, tint = CobreColors.Apagado, modifier = Modifier.size(18.dp))
        }
        CobreDivider()
    }
    if (wide) LazyVerticalGrid(
        columns = GridCells.Adaptive(206.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(artists, key = { it.name.lowercase() }) { artistRow(it) }
    } else LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
        items(artists, key = { it.name.lowercase() }) { artistRow(it) }
    }
}

@Composable internal fun TrackList(tracks:List<Track>,onPlay:(Int)->Unit,onQueue:(Track)->Unit,collections:LibraryCollections?=null,offlineTracks:List<Track> = emptyList(),activeDownload:String?=null,onDownload:(Track)->Unit={},currentUri:Uri?=null){
    val wide = LocalWideMobileLayout.current
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val favoriteIdentity=IdentityKey(collections?.favorites)
    val favoriteUris=remember(favoriteIdentity){collections?.favorites?.mapTo(hashSetOf()){it.uri.toString()}.orEmpty()}
    val offlineIdentity=IdentityKey(offlineTracks)
    val offlineIdentities=remember(offlineIdentity){offlineTracks.mapTo(hashSetOf()){it.libraryIdentity()}}
    LazyColumn(contentPadding=PaddingValues(start=16.dp,end=10.dp,bottom=16.dp)){
        itemsIndexed(tracks,key={_,track->"${track.id}-${track.uri}"}){index,t->
            var menu by remember(t.uri){mutableStateOf(false)}
            val canDownload=t.uri.scheme=="file"||(t.uri.scheme=="http"&&t.uri.path.orEmpty().matches(Regex("/v1/tracks/\\d+/stream")))
            val saved=t.uri.scheme=="file"||t.libraryIdentity() in offlineIdentities
            val isCurrent=currentUri!=null&&t.uri==currentUri
            // Como as linhas do Desktop: número em mono, faixa tocando em pátina com as barrinhas do símbolo.
            Row(Modifier.fillMaxWidth().heightIn(min=if(wide)48.dp else 60.dp).clip(RoundedCornerShape(10.dp)).background(if(isCurrent)CobreColors.Patina.copy(alpha=.09f)else Color.Transparent),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.width(34.dp),contentAlignment=Alignment.Center){
                    if(isCurrent)NowPlayingBars(CobreColors.Patina)
                    else Text((index+1).toString(),color=CobreColors.Apagado,style=MaterialTheme.typography.labelSmall,fontSize=11.sp)
                }
                Column(Modifier.weight(1f).clickable{onPlay(index)}.padding(horizontal=10.dp,vertical=if(wide)3.dp else 10.dp)){
                    Text(t.title,color=if(isCurrent)CobreColors.Patina else CobreColors.Creme,fontWeight=if(isCurrent)FontWeight.SemiBold else FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text("${t.artist} · ${t.album}",color=CobreColors.Pedra,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                Text(time(t.durationMs),color=CobreColors.Pedra,style=MaterialTheme.typography.labelSmall,fontSize=11.sp)
                Box{
                    if(activeDownload==t.uri.toString())CircularProgressIndicator(Modifier.padding(10.dp).size(20.dp),strokeWidth=2.dp,color=MaterialTheme.colorScheme.primary)
                    else IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,"Ações da faixa",tint=Mu)}
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                        TrackActionItems(listOf(t)){menu=false}
                        DropdownMenuItem(text={Text("Adicionar à fila")},leadingIcon={Icon(Icons.Default.QueueMusic,null)},onClick={menu=false;onQueue(t)})
                        if(collections!=null)DropdownMenuItem(text={Text(if(t.uri.toString() in favoriteUris)"Remover dos favoritos" else "Adicionar aos favoritos")},leadingIcon={Icon(if(t.uri.toString() in favoriteUris)Icons.Default.Favorite else Icons.Default.FavoriteBorder,null)},onClick={menu=false;scope.launch{collections.toggleFavorite(t)}})
                        if(canDownload)DropdownMenuItem(text={Text(if(saved)"Remover download offline" else "Baixar para ouvir offline")},leadingIcon={Icon(if(saved)Icons.Default.DeleteOutline else Icons.Default.Download,null)},onClick={menu=false;onDownload(t)})
                        if(t.uri.scheme=="content")DropdownMenuItem(text={Text("Compartilhar")},leadingIcon={Icon(Icons.Default.Share,null)},onClick={menu=false;runCatching{Intent(Intent.ACTION_SEND).apply{type="audio/*";putExtra(Intent.EXTRA_STREAM,t.uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}.let{context.startActivity(Intent.createChooser(it,"Compartilhar faixa"))}}})
                    }
                }
            }
            CobreDivider()
        }
    }
}
@Composable
internal fun AlbumRepairMenuItem(onRepair: () -> Unit) {
    DropdownMenuItem(
        text = { Text("Corrigir metadados") },
        onClick = onRepair,
    )
}

@Composable
private fun AlbumCoverWithRepairMenu(album: Album, onRepair: () -> Unit, artwork: Modifier) {
    var expanded by remember(album.key) { mutableStateOf(false) }
    val openMenu = { expanded = true }
    Box {
        Cover(
            album.tracks.first(),
            artwork.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(14.dp))
                .pointerInput(album.key) { detectTapGestures(onLongPress = { openMenu() }) }
                .semantics { onLongClick(label = "Opções do álbum") { openMenu(); true } },
            pixels = if (LocalWideMobileLayout.current) 320 else 720,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AlbumRepairMenuItem {
                expanded = false
                onRepair()
            }
        }
    }
}

@Composable internal fun AlbumPage(album:Album,collections:LibraryCollections,onBack:()->Unit,onPlay:(List<Track>,Int)->Unit,onQueue:(Track)->Unit,onDownloadBatch:(List<Track>,String)->Unit,onSearchCovers:()->Unit,onAlbumInfo:()->Unit,onRepair:()->Unit,artwork:Modifier=Modifier,offlineAction:OfflineGroupAction?=null,
    albumCopy: AlbumCopy? = null, onPlayCopy: (List<Track>) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val rating = collections.rating(album)
    val wide = LocalWideMobileLayout.current
    val albumInfo: @Composable () -> Unit = {
        Text(album.title, color = Tx, style = if (wide) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (wide) 5.dp else 14.dp))
        Text(album.artist, color = MaterialTheme.colorScheme.primary,
            style = if (wide) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
            maxLines = if (wide) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(album.year.takeIf { it > 0 }?.toString(), "${album.tracks.size} faixas").joinToString(" · "),
            color = Mu, style = MaterialTheme.typography.bodySmall)
    }
    val stars: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = if (wide) 2.dp else 6.dp)) {
            if (!wide) {
                Text("Sua avaliação", color = Mu, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(7.dp))
            }
            (1..5).forEach { star ->
                IconButton(
                    onClick = { scope.launch { collections.setRating(album, if (rating == star) 0 else star) } },
                    modifier = Modifier.size(if (wide) 27.dp else 30.dp),
                ) {
                    Icon(if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder, if (star == 1) "1 estrela" else "$star estrelas",
                        tint = if (star <= rating) MaterialTheme.colorScheme.primary else Mu, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    val playAlbum = { onPlay(album.tracks, 0) }
    val offline = offlineAction ?: if (album.tracks.any { it.uri.scheme == "http" }) {
        OfflineGroupAction("Offline") { onDownloadBatch(album.tracks, "álbum ${album.title}") }
    } else null
    val copyItem: @Composable (() -> Unit) -> Unit = { close ->
        albumCopy?.let { copy ->
            DropdownMenuItem(text = { Text(copy.label) },
                leadingIcon = { Icon(Icons.Default.Devices, null) },
                onClick = { close(); onPlayCopy(copy.tracks) })
        }
    }

    if (wide) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            val detailWidth = (maxWidth * .32f).coerceIn(138.dp, 230.dp)
            val coverSize = (maxHeight * .50f).coerceIn(72.dp, 138.dp)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(
                    Modifier.width(detailWidth).fillMaxHeight().verticalScroll(rememberScrollState())
                        .padding(start = 2.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    AlbumCoverWithRepairMenu(album, onRepair, Modifier.widthIn(max = coverSize).then(artwork))
                    albumInfo()
                    stars()
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, "Voltar à biblioteca", tint = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(onClick = playAlbum) {
                            Icon(Icons.Default.PlayArrow, null)
                            Text("Reproduzir", maxLines = 1)
                        }
                        Spacer(Modifier.weight(1f))
                        var expanded by remember(album.key) { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { expanded = true }) {
                                Icon(Icons.Default.MoreHoriz, "Opções do álbum", tint = Mu)
                            }
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                copyItem { expanded = false }
                                offline?.let {
                                    DropdownMenuItem(text = { Text(it.label) },
                                        leadingIcon = { Icon(Icons.Default.Download, null) },
                                        onClick = { expanded = false; it.toggle() })
                                }
                                TrackActionItems(album.tracks) { expanded = false }
                                DropdownMenuItem(text = { Text("Adicionar à fila") },
                                    leadingIcon = { Icon(Icons.Default.QueueMusic, null) },
                                    onClick = { expanded = false; album.tracks.forEach(onQueue) })
                                DropdownMenuItem(text = { Text("Buscar capa") },
                                    leadingIcon = { Icon(Icons.Default.Image, null) },
                                    onClick = { expanded = false; onSearchCovers() })
                                DropdownMenuItem(text = { Text("Créditos e encarte") },
                                    leadingIcon = { Icon(Icons.Default.AutoStories, null) },
                                    onClick = { expanded = false; onAlbumInfo() })
                                AlbumRepairMenuItem { expanded = false; onRepair() }
                            }
                        }
                    }
                    CobreDivider()
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                        albumTrackRows(album, collections, onPlay, onQueue, scope, compact = true)
                    }
                }
            }
        }
    } else {
        LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
            item {
                Column(Modifier.padding(horizontal = 18.dp)) {
                    TextButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Biblioteca", color = MaterialTheme.colorScheme.primary)
                    }
                    AlbumCoverWithRepairMenu(album, onRepair, artwork)
                    albumInfo()
                    stars()
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = playAlbum, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(24.dp)) {
                            Icon(Icons.Default.PlayArrow, null)
                            Text("Reproduzir")
                        }
                        offline?.let {
                            TextButton(onClick = it.toggle) {
                                Icon(Icons.Default.Download, null, tint = MaterialTheme.colorScheme.primary)
                                Text(it.label, color = Tx)
                            }
                        }
                        TextButton(onClick = { album.tracks.forEach(onQueue) }) {
                            Icon(Icons.Default.QueueMusic, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Fila", color = Tx)
                        }
                        TextButton(onClick = onSearchCovers) {
                            Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Capa", color = Tx)
                        }
                        TextButton(onClick = onAlbumInfo) {
                            Icon(Icons.Default.AutoStories, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Encarte", color = Tx)
                        }
                        if (albumCopy != null) {
                            var expanded by remember(album.key) { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { expanded = true }) { Icon(Icons.Default.MoreHoriz, "Opções do álbum", tint = Mu) }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { copyItem { expanded = false } }
                            }
                        }
                    }
                }
            }
            albumTrackRows(album, collections, onPlay, onQueue, scope, compact = false)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.albumTrackRows(
    album: Album,
    collections: LibraryCollections,
    onPlay: (List<Track>, Int) -> Unit,
    onQueue: (Track) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    compact: Boolean,
) {
    itemsIndexed(album.tracks,key={_,track->track.uri.toString()}){index,t->
        var menu by remember(t.uri){mutableStateOf(false)}
        Row(Modifier.fillMaxWidth().clickable{onPlay(album.tracks,index)}.padding(start=if(compact)8.dp else 22.dp,end=if(compact)2.dp else 12.dp,top=if(compact)0.dp else 7.dp,bottom=if(compact)0.dp else 7.dp),verticalAlignment=Alignment.CenterVertically){
            Text(if(t.trackNumber>0)t.trackNumber.toString() else "•",color=Mu,modifier=Modifier.width(30.dp))
            Column(Modifier.weight(1f)){Text(t.title,color=Tx,maxLines=1,overflow=TextOverflow.Ellipsis);if(t.artist!=album.artist)Text(t.artist,color=Mu,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)}
            Text(time(t.durationMs),color=Mu,style=MaterialTheme.typography.labelSmall)
            Box{
                IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,"Ações da faixa",tint=Mu)}
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                    TrackActionItems(listOf(t)){menu=false}
                        DropdownMenuItem(text={Text("Adicionar à fila")},leadingIcon={Icon(Icons.Default.QueueMusic,null)},onClick={menu=false;onQueue(t)})
                    DropdownMenuItem(text={Text(if(collections.isFavorite(t))"Remover dos favoritos" else "Adicionar aos favoritos")},leadingIcon={Icon(if(collections.isFavorite(t))Icons.Default.Favorite else Icons.Default.FavoriteBorder,null)},onClick={menu=false;scope.launch{collections.toggleFavorite(t)}})
                }
            }
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(Line))
    }
}

@Composable internal fun QueuePage(playback:NowPlaying,player:PlayerController,collections:LibraryCollections){
    val scope=rememberCoroutineScope()
    var askSave by remember{mutableStateOf(false)};var playlistName by remember{mutableStateOf("")};var message by remember{mutableStateOf("")}
    if(askSave)AlertDialog(onDismissRequest={askSave=false},title={Text("Salvar como playlist")},text={OutlinedTextField(playlistName,{playlistName=it},singleLine=true,label={Text("Nome da playlist")},colors=fieldColors())},confirmButton={TextButton(onClick={scope.launch{if(collections.savePlaylist(playlistName,playback.queue)){message="Playlist salva.";askSave=false;playlistName=""}else message="Escolha um nome novo e uma fila com faixas."}}){Text("Salvar")}},dismissButton={TextButton(onClick={askSave=false}){Text("Cancelar")}})
    val wide = LocalWideMobileLayout.current
    Column(Modifier.fillMaxSize()){Row(Modifier.fillMaxWidth().padding(start=20.dp,end=12.dp,top=if(wide)0.dp else 16.dp,bottom=if(wide)0.dp else 10.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){if(!wide)Text("A seguir",color=Tx,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold);Text("${playback.queue.size} faixas na fila",color=Mu,style=MaterialTheme.typography.bodySmall)};TextButton(onClick={askSave},enabled=playback.queue.isNotEmpty()){Icon(Icons.Default.PlaylistAdd,null,tint=MaterialTheme.colorScheme.primary);Text("Salvar",color=Tx)};TextButton(onClick=player::clearQueue,enabled=playback.queue.isNotEmpty()){Icon(Icons.Default.DeleteOutline,null,tint=MaterialTheme.colorScheme.primary);Text("Limpar",color=Tx)}}
        if(message.isNotBlank())Text(message,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(horizontal=20.dp,vertical=4.dp))
        if(playback.queue.isEmpty())EmptyState(Icons.Default.QueueMusic,"Sua fila está vazia","Escolha um álbum ou faixa e adicione à fila.")else LazyColumn(contentPadding=PaddingValues(bottom=12.dp)){items(playback.queue.size,key={i->"${playback.queue[i].id}-$i"}){i->val t=playback.queue[i];val current=i==playback.currentIndex;Row(Modifier.fillMaxWidth().background(if(current)CardBg else Color.Transparent).padding(start=16.dp,end=4.dp,top=3.dp,bottom=3.dp),verticalAlignment=Alignment.CenterVertically){Cover(t,Modifier.size(if(wide)34.dp else 46.dp).clip(RoundedCornerShape(7.dp)),pixels=144);Column(Modifier.weight(1f).clickable{player.playAt(i)}.padding(horizontal=10.dp,vertical=8.dp)){Text(t.title,color=if(current)MaterialTheme.colorScheme.primary else Tx,maxLines=1,overflow=TextOverflow.Ellipsis);Text(t.artist,color=Mu,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)};IconButton(onClick={player.moveInQueue(i,i-1)},enabled=i>0){Icon(Icons.Default.KeyboardArrowUp,"Mover para cima",tint=Mu)};IconButton(onClick={player.moveInQueue(i,i+1)},enabled=i<playback.queue.lastIndex){Icon(Icons.Default.KeyboardArrowDown,"Mover para baixo",tint=Mu)};IconButton(onClick={player.removeFromQueue(i)}){Icon(Icons.Default.Close,"Remover",tint=Mu)}}}}
    }
}

@Composable internal fun CollectionsPage(
    collections: LibraryCollections,
    desktopPlaylists: List<DesktopPlaylist>,
    desktopPlaylistsLimited: Boolean,
    onPlay: (List<Track>, Int) -> Unit,
    onPlayDesktopPlaylist: (List<Track>, Int) -> Unit,
    onQueue: (Track) -> Unit,
    onQueuePlaylist: (List<Track>) -> Unit,
    onDownloadBatch: (List<Track>, String) -> Unit,
    onSharedCollection: () -> Unit,
    library: List<Track> = emptyList(),
    offlinePlaylistAction: (DesktopPlaylist) -> OfflineGroupAction? = { null },
) {
    val scope=rememberCoroutineScope()
    val (importPlaylist, exportPlaylist) = rememberPlaylistFiles(collections, library, scope)
    var openPlaylist by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    renaming?.let { name -> RenamePlaylistDialog(name, collections, scope) { renaming = null } }
    deleting?.let { name ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Excluir “$name”?") }, text = { Text("As músicas continuam na biblioteca.") },
            confirmButton = { TextButton(onClick = { deleting = null; scope.launch { collections.deletePlaylist(name) } }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar", color = Mu) } })
    }
    var expandedPlaylistId by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=16.dp,end=12.dp,bottom=20.dp)){
        item { TextButton(onClick = onSharedCollection) { Text("Coleção Cobre ID") } }
        if (desktopPlaylists.isNotEmpty()) {
            item {
                Text("Playlists do computador", color = Tx, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                if (desktopPlaylistsLimited) Text("Algumas playlists ou faixas excedem o limite de compartilhamento.", color = Mu,
                    style = MaterialTheme.typography.bodySmall)
            }
            for (playlist in desktopPlaylists) {
                item(key = "desktop-playlist:${playlist.id}") {
                    val trackCount = (if (playlist.smart) "Inteligente · " else "") + "${playlist.tracks.size} faixas" +
                        if (playlist.missing > 0) " · ${playlist.missing} indisponíveis" else ""
                    CollectionPlaylistRow(playlist.name, trackCount, playlist.tracks, { onPlayDesktopPlaylist(playlist.tracks, 0) },
                        onQueuePlaylist, onDownloadBatch, onOpen = {
                            expandedPlaylistId = if (expandedPlaylistId == playlist.id) null else playlist.id
                        }, offlineAction = offlinePlaylistAction(playlist))
                }
                if (expandedPlaylistId == playlist.id) itemsIndexed(playlist.tracks, key = { index, _ -> "desktop:${playlist.id}:$index" }) { index, track ->
                    ListItem(
                        headlineContent = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Text((index + 1).toString(), color = Mu) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onPlayDesktopPlaylist(playlist.tracks, index) },
                    )
                }
            }
        }
        item{Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){Text("Favoritas",color=Tx,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));Text("${collections.favorites.size}",color=Mu);TextButton(onClick={onPlay(collections.favorites,0)},enabled=collections.favorites.isNotEmpty()){Icon(Icons.Default.PlayArrow,null);Text("Tocar")}}}
        if(collections.favorites.isEmpty())item{Text("Suas músicas favoritas ficam guardadas aqui.",color=Mu,modifier=Modifier.padding(bottom=12.dp))}
        items(collections.favorites,key={"favorite:${it.uri}"}){track->CollectionTrackRow(track,collections,onQueue)}
        item{Spacer(Modifier.height(10.dp));Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){Text("Tocadas recentemente",color=Tx,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));Text("${collections.history.size}",color=Mu)}}
        if(collections.history.isEmpty())item{Text("As faixas reproduzidas aparecerão aqui.",color=Mu,modifier=Modifier.padding(bottom=12.dp))}
        items(collections.history,key={"history:${it.uri}"}){track->CollectionTrackRow(track,collections,onQueue)}
        item {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Playlists do celular", color = Tx, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = importPlaylist) { Text("Importar M3U") }
            }
        }
        if (collections.playlists.isEmpty()) item { Text("Salve a fila como playlist, use “Adicionar à playlist” em qualquer música ou importe um arquivo M3U.", color = Mu) }
        for (playlist in collections.playlists) {
            item(key = "playlist:${playlist.name}") {
                CollectionPlaylistRow(playlist.name, "${playlist.tracks.size} faixas", playlist.tracks, { onPlay(playlist.tracks, 0) },
                    onQueuePlaylist, onDownloadBatch, onOpen = { openPlaylist = if (openPlaylist == playlist.name) null else playlist.name },
                    onDelete = { deleting = playlist.name }, onRename = { renaming = playlist.name }, onExport = { exportPlaylist(playlist) })
            }
            if (openPlaylist == playlist.name) items(playlist.tracks.size, key = { index -> "playlist:${playlist.name}:$index" }) { index ->
                PlaylistTrackRow(playlist, index, { onPlay(playlist.tracks, index) }) { changed ->
                    scope.launch { collections.editPlaylist(playlist.name, tracks = changed) }
                }
            }
        }
    }
}

@Composable
private fun CollectionPlaylistRow(
    name: String,
    subtitle: String,
    tracks: List<Track>,
    onPlay: () -> Unit,
    onQueue: (List<Track>) -> Unit,
    onDownload: (List<Track>, String) -> Unit,
    onOpen: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    offlineAction: OfflineGroupAction? = null,
    onRename: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(Panel)
        .padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.QueueMusic, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(name, color = Tx, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Mu, style = MaterialTheme.typography.bodySmall)
        }
        Box {
            IconButton(onClick = { menu = true }, enabled = tracks.isNotEmpty() || onDelete != null || offlineAction != null) {
                Icon(Icons.Default.MoreVert, "Ações de $name", tint = Mu)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                TrackActionItems(tracks) { menu = false }
                DropdownMenuItem(text = { Text("Adicionar à fila") }, leadingIcon = { Icon(Icons.Default.Add, null) },
                    enabled = tracks.isNotEmpty(), onClick = { menu = false; onQueue(tracks) })
                if (offlineAction != null) DropdownMenuItem(
                    text = { Text(offlineAction.label) },
                    leadingIcon = { Icon(Icons.Default.Download, null) },
                    onClick = { menu = false; offlineAction.toggle() },
                )
                if (offlineAction == null) DropdownMenuItem(text = { Text("Baixar para ouvir offline") }, leadingIcon = { Icon(Icons.Default.Download, null) },
                    enabled = tracks.any { it.uri.scheme == "http" }, onClick = { menu = false; onDownload(tracks, "playlist $name") })
                if (onRename != null) DropdownMenuItem(text = { Text("Renomear") },
                    leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; onRename() })
                if (onExport != null) DropdownMenuItem(text = { Text("Exportar M3U8") }, enabled = tracks.isNotEmpty(),
                    leadingIcon = { Icon(Icons.Default.Share, null) }, onClick = { menu = false; onExport() })
                if (onDelete != null) DropdownMenuItem(text = { Text("Excluir playlist") },
                    leadingIcon = { Icon(Icons.Default.DeleteOutline, null) }, onClick = { menu = false; onDelete() })
            }
        }
        IconButton(onClick = onPlay, enabled = tracks.isNotEmpty()) {
            Icon(Icons.Default.PlayArrow, "Reproduzir $name", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable internal fun CollectionTrackRow(track:Track,collections:LibraryCollections,onQueue:(Track)->Unit){
    val scope=rememberCoroutineScope()
    var menu by remember(track.uri){mutableStateOf(false)}
    Row(Modifier.fillMaxWidth().heightIn(min=60.dp),verticalAlignment=Alignment.CenterVertically){
        Cover(track,Modifier.size(42.dp).clip(RoundedCornerShape(7.dp)),pixels=144)
        Column(Modifier.weight(1f).padding(horizontal=10.dp)){Text(track.title,color=Tx,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Medium);Text("${track.artist} · ${track.album}",color=Mu,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)}
        Box{
            IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,"Ações da faixa",tint=Mu)}
            DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                TrackActionItems(listOf(track)){menu=false}
                DropdownMenuItem(text={Text("Adicionar à fila")},leadingIcon={Icon(Icons.Default.QueueMusic,null)},onClick={menu=false;onQueue(track)})
                DropdownMenuItem(text={Text(if(collections.isFavorite(track))"Remover dos favoritos" else "Adicionar aos favoritos")},leadingIcon={Icon(if(collections.isFavorite(track))Icons.Default.Favorite else Icons.Default.FavoriteBorder,null)},onClick={menu=false;scope.launch{collections.toggleFavorite(track)}})
            }
        }
    }
}
