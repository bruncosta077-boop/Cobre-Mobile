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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.key
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.em
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

// Mini player, player completo, vinil, letras e capas.
@Composable private fun Modifier.swipePlayer(down: Boolean, action: () -> Unit): Modifier {
    val onComplete by rememberUpdatedState(action)
    return pointerInput(down) {
        val threshold = 28.dp.toPx()
        var offset = 0f
        detectVerticalDragGestures(
            onDragStart = { offset = 0f },
            onDragEnd = { if ((if (down) offset else -offset) > threshold) onComplete() },
            onVerticalDrag = { change, amount -> change.consume(); offset += amount },
        )
    }
}

@Composable internal fun MiniPlayer(s:NowPlaying,player:PlayerController,compact:Boolean=false,onOpen:()->Unit){
    // Barra flutuante como a do Desktop: capa redonda com anel de cobre enquanto toca e play em disco de cobre.
    val accent=MaterialTheme.colorScheme.primary
    val shape=RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().padding(start=10.dp,end=10.dp,bottom=if(compact)4.dp else 8.dp).swipePlayer(down = false, action = onOpen).shadow(10.dp,shape).clip(shape).background(CobreColors.Elevado.copy(alpha=.94f)).border(1.dp,CobreColors.Linha,shape)){
        Row(Modifier.fillMaxWidth().height(if(compact)48.dp else 62.dp).padding(start=8.dp,end=10.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(if(compact)37.dp else 48.dp).then(if(s.playing)Modifier.border(1.5.dp,accent,CircleShape).padding(3.5.dp) else Modifier.padding(2.dp)),contentAlignment=Alignment.Center){
                Cover(s.queue.getOrNull(s.currentIndex),Modifier.fillMaxSize().clip(CircleShape).clickable(onClick=onOpen),thumbnail=true)
            }
            Column(Modifier.weight(1f).heightIn(min=48.dp).clickable(onClickLabel="Abrir player",onClick=onOpen).padding(horizontal=11.dp),verticalArrangement=Arrangement.Center){
                Text(s.title.ifBlank{"Reproduzindo"},color=CobreColors.Creme,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                Text(s.artist,color=CobreColors.Pedra,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel=if(s.playing)"Pausar" else "Reproduzir",onClick=player::toggle),contentAlignment=Alignment.Center){
                Box(Modifier.size(if(compact)34.dp else 40.dp).clip(CircleShape).background(accent).sheen(),contentAlignment=Alignment.Center){
                    Icon(if(s.playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(s.playing)"Pausar" else "Reproduzir",tint=Color(onAccentInk(accent.toArgb())),modifier=Modifier.size(20.dp))
                }
            }
        }
        val progress=if(s.durationMs>0)(s.positionMs.toFloat()/s.durationMs).coerceIn(0f,1f)else 0f
        Box(Modifier.align(Alignment.BottomCenter).padding(horizontal=14.dp).fillMaxWidth().height(2.dp).background(CobreColors.Linha)){Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(accent))}
    }
}

/** Slider fino do volume: trilho de 3 dp, parte cheia no destaque e botão de 10 dp. */
@Composable internal fun MinimalPlayerSlider(
    value:Float,
    valueRange:ClosedFloatingPointRange<Float>,
    color:Color,
    modifier:Modifier=Modifier,
    onValueChange:(Float)->Unit,
    onValueChangeFinished:(()->Unit)?=null,
    enabled:Boolean=true,
){
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    Canvas(
        modifier.fillMaxWidth().height(28.dp)
            .semantics {
                progressBarRangeInfo=ProgressBarRangeInfo(value,valueRange)
                if (enabled) setProgress { requested ->
                    change(requested.coerceIn(valueRange.start,valueRange.endInclusive))
                    finished?.invoke()
                    true
                }
            }
            .pointerInput(enabled,valueRange.start,valueRange.endInclusive){
                if (!enabled) return@pointerInput
                val inset=6.dp.toPx()
                detectTapGestures(onTap={change(positionAt(it.x,size.width.toFloat(),inset,valueRange.start,valueRange.endInclusive));finished?.invoke()})
            }
            .pointerInput(enabled,valueRange.start,valueRange.endInclusive){
                if (!enabled) return@pointerInput
                val inset=6.dp.toPx()
                fun at(x:Float)=positionAt(x,size.width.toFloat(),inset,valueRange.start,valueRange.endInclusive)
                detectHorizontalDragGestures(
                    onDragStart={change(at(it.x))},
                    onDragEnd={finished?.invoke()},
                    onDragCancel={finished?.invoke()},
                    onHorizontalDrag={pointer,_->pointer.consume();change(at(pointer.position.x))},
                )
            },
    ){
        val inset=6.dp.toPx()
        val start=inset
        val end=(size.width-inset).coerceAtLeast(start+1f)
        val y=size.height/2
        val fraction=((value-valueRange.start)/(valueRange.endInclusive-valueRange.start).coerceAtLeast(.0001f)).coerceIn(0f,1f)
        val current=start+(end-start)*fraction
        drawLine(CobreColors.Trilho,Offset(start,y),Offset(end,y),strokeWidth=3.dp.toPx(),cap=StrokeCap.Round)
        if(current>start)drawLine(color.copy(alpha=if(enabled)1f else .4f),Offset(start,y),Offset(current,y),strokeWidth=3.dp.toPx(),cap=StrokeCap.Round)
        drawCircle(CobreColors.Brilho.copy(alpha=if(enabled)1f else .4f),radius=5.dp.toPx(),center=Offset(current,y))
    }
}

/** Item da barra inferior do player: ícone de 20 dp e rótulo mono em caixa alta. */
@Composable private fun PlayerTrayItem(icon:ImageVector,label:String,description:String,active:Boolean,accent:Color,onClick:()->Unit){
    Column(
        Modifier.widthIn(min=56.dp).heightIn(min=48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel=description,onClick=onClick).padding(horizontal=6.dp,vertical=4.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center,
    ){
        Icon(icon,null,tint=if(active)accent else CobreColors.Pedra,modifier=Modifier.size(20.dp))
        Text(label.uppercase(),color=if(active)CobreColors.Creme else CobreColors.Pedra,fontFamily=CobreMono,fontWeight=FontWeight.Medium,fontSize=10.sp,letterSpacing=.06.em,modifier=Modifier.padding(top=4.dp))
    }
}

@Composable
private fun PlayerAction(icon: ImageVector, label: String, description: String, active: Boolean, accent: Color,
                         compact: Boolean, onClick: () -> Unit) {
    if (compact) {
        IconButton(onClick = onClick) {
            Icon(icon, description, tint = if (active) accent else CobreColors.Pedra, modifier = Modifier.size(21.dp))
        }
    } else PlayerTrayItem(icon, label, description, active, accent, onClick)
}

/** Aleatório/repetir: ativo fica no destaque com um ponto embaixo, como no Desktop. */
@Composable private fun ModeToggle(icon:ImageVector,description:String,active:Boolean,accent:Color,onClick:()->Unit){
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel=description,onClick=onClick),contentAlignment=Alignment.Center){
        Icon(icon,description,tint=if(active)accent else CobreColors.Pedra,modifier=Modifier.size(20.dp))
        if(active)Box(Modifier.align(Alignment.BottomCenter).padding(bottom=7.dp).size(4.dp).clip(CircleShape).background(accent))
    }
}

@Composable internal fun PlayerPage(s:NowPlaying,player:PlayerController,desktopAccount:CobreIdRepository,desktopOrigin:String,hasDesktopGrant:Boolean,vinylEnabled:Boolean,dynamicAlbumColors:Boolean,artworkRepository:CoverArtworkRepository,grantToken:String?,onVinylToggle:(Boolean)->Unit,onClose:()->Unit,onQueue:()->Unit,onTrackSentToDesktop:()->Unit,onChangeCover:(Track)->Unit,collections:LibraryCollections,onAlbumInfo:(Album)->Unit,progressStyle:ProgressStyle=ProgressStyle.Line,onProgressStyle:(ProgressStyle)->Unit={}){
    val context=LocalContext.current
    val audio=context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
    val maxVolume=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    var volume by remember{mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()/maxVolume)}
    val current=s.queue.getOrNull(s.currentIndex)
    val currentAlbum=current?.let{Album(it.albumArtist.ifBlank{it.artist},it.album,it.year,listOf(it))}
    var moreActionsExpanded by remember(current?.uri){mutableStateOf(false)}
    var showSpectrum by remember(current?.uri){mutableStateOf(false)}
    var showAudioPath by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember(current?.uri){mutableStateOf(false)}
    var newPlaylistName by remember(current?.uri){mutableStateOf("")}
    val coverSourceRepository=remember{DesktopLibraryRepository()}
    val remoteCover=current?.let(coverSourceRepository::coverUri)
    val artworkRevision by CoverArtworkEvents.revision.collectAsState()
    val defaultAccent=MaterialTheme.colorScheme.primary
    val coverAccent by produceState(defaultAccent,current?.uri,dynamicAlbumColors,remoteCover,grantToken,artworkRevision){
        value=if(dynamicAlbumColors&&current!=null) artworkRepository.dominantColor(current,remoteCover,grantToken)?.let(::Color)?:defaultAccent else defaultAccent
    }
    val albumAccent = remember(coverAccent) { legiblePlayerAccent(coverAccent) }
    val ink=Color(onAccentInk(albumAccent.toArgb()))
    var showLyrics by remember { mutableStateOf(false) }
    var landscapeLyrics by remember { mutableStateOf(true) }
    var scrubMs by remember(current?.uri) { mutableStateOf<Long?>(null) }
    var loadedLyrics by remember(current?.uri) { mutableStateOf(false) }
    var lyrics by remember(current?.uri) { mutableStateOf<TrackLyrics?>(null) }
    val lyricsRepo = remember { LyricsRepository(context) }
    val lyricScope = rememberCoroutineScope()
    val desktopRepository=remember{DesktopLibraryRepository()}
    val desktopTrackId=current?.let{desktopRepository.desktopTrackIdForRemotePlayback(it,desktopOrigin)}
    val showDesktopButton = hasDesktopGrant && desktopOrigin.isNotBlank()
    val preparation by AudioPreparationStatus.state.collectAsState()
    val source=if(current?.uri?.path?.startsWith("/v1/tracks/")==true||current?.uri?.path?.startsWith("/stream/")==true)"COMPUTADOR · REDE LOCAL" else "BIBLIOTECA DO CELULAR"
    val glowCenter=if(dynamicAlbumColors)coverAccent.copy(alpha=.24f).compositeOver(CobreColors.Carvao) else Color(0xFF3A1D0E)
    val playPress=remember{MutableInteractionSource()}
    val pressed by playPress.collectIsPressedAsState()
    val playScale by animateFloatAsState(if(pressed).96f else 1f,tween(T_FAST),label="play")
    val isFavorite=current?.let(collections::isFavorite)==true
    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            drawRect(CobreColors.Carvao)
            val wide = size.width > size.height
            drawRect(Brush.radialGradient(
                0f to glowCenter, .55f to Color(0xFF1A1512), 1f to CobreColors.Carvao,
                center = Offset(size.width * if (wide) .28f else .5f, size.height * .3f),
                radius = size.width * if (wide) .70f else .9f,
            ))
        }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
    ) {
        val landscape = maxWidth > maxHeight && maxWidth >= 490.dp
        val wantsLyrics = if (landscape) landscapeLyrics else showLyrics
        LaunchedEffect(current?.uri, wantsLyrics) {
            if (current != null && wantsLyrics && !loadedLyrics) {
                lyrics = lyricsRepo.load(current)
                loadedLyrics = true
            }
        }
        val toggleLyrics = {
            if (landscape) landscapeLyrics = !landscapeLyrics else showLyrics = true
        }
        val actionButtons: @Composable (Boolean) -> Unit = { compact ->
            PlayerAction(Icons.Default.MusicNote, "Letra", if (compact && wantsLyrics) "Ocultar letra" else "Abrir letra",
                compact && wantsLyrics, albumAccent, compact, toggleLyrics)
            PlayerAction(Icons.Default.Album,"Vinil",if(vinylEnabled)"Mostrar capa do álbum" else "Mostrar vinil",vinylEnabled,albumAccent,compact){onVinylToggle(!vinylEnabled)}
            Box{
                PlayerAction(Icons.Default.MoreHoriz,"Mais","Mais ações da faixa",false,albumAccent,compact){moreActionsExpanded=true}
                DropdownMenu(expanded=moreActionsExpanded,onDismissRequest={moreActionsExpanded=false}){
                    current?.let{track->
                        DropdownMenuItem(text={Text("Caminho do áudio")},leadingIcon={Icon(Icons.Default.Equalizer,null)},
                            onClick={moreActionsExpanded=false;showAudioPath=true})
                        DropdownMenuItem(text={Text("Adicionar à playlist")},leadingIcon={Icon(Icons.Default.PlaylistAdd,null)},onClick={moreActionsExpanded=false;showPlaylistDialog=true})
                        DropdownMenuItem(text={Text("Buscar ou trocar capa")},leadingIcon={Icon(Icons.Default.Edit,null)},onClick={moreActionsExpanded=false;onChangeCover(track)})
                    }
                    currentAlbum?.let{item->DropdownMenuItem(text={Text("Créditos e encarte")},leadingIcon={Icon(Icons.Default.Info,null)},onClick={moreActionsExpanded=false;onAlbumInfo(item)})}
                    DropdownMenuItem(text={Text(if(showSpectrum)"Ocultar espectro de áudio" else "Mostrar espectro de áudio")},leadingIcon={Icon(Icons.Default.Equalizer,null)},onClick={moreActionsExpanded=false;showSpectrum=!showSpectrum})
                    DropdownMenuItem(text={Text(if(progressStyle==ProgressStyle.Line)"Barra: onda do áudio" else "Barra: linha")},leadingIcon={Icon(Icons.Default.GraphicEq,null)},onClick={moreActionsExpanded=false;onProgressStyle(if(progressStyle==ProgressStyle.Line)ProgressStyle.Audio else ProgressStyle.Line)})
                    if(current?.uri?.scheme=="content")DropdownMenuItem(text={Text("Compartilhar arquivo de áudio")},leadingIcon={Icon(Icons.Default.Share,null)},onClick={
                        moreActionsExpanded=false
                        runCatching{Intent(Intent.ACTION_SEND).apply{type="audio/*";putExtra(Intent.EXTRA_STREAM,current.uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}.let{context.startActivity(Intent.createChooser(it,"Compartilhar faixa"))}}
                            .onFailure{Toast.makeText(context,"Não foi possível compartilhar este arquivo.",Toast.LENGTH_SHORT).show()}
                    })
                }
            }
        }
        val titleBar: @Composable (Boolean) -> Unit = { compact ->
            Row(Modifier.fillMaxWidth().height(if (compact) 48.dp else 58.dp).swipePlayer(down = true, action = onClose).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
                IconButton(onClick=onClose){Icon(Icons.Default.KeyboardArrowDown,"Minimizar player",tint=CobreColors.Creme)}
                if (!compact && showDesktopButton) Spacer(Modifier.width(48.dp))
                Column(Modifier.weight(1f),horizontalAlignment=if (compact) Alignment.Start else Alignment.CenterHorizontally){
                    Text("TOCANDO AGORA",color=CobreColors.Brilho,fontFamily=CobreMono,fontWeight=FontWeight.Medium,fontSize=10.sp,lineHeight=1.3.em,letterSpacing=.16.em)
                    Text(source,color=CobreColors.Pedra,fontFamily=CobreMono,fontWeight=FontWeight.Medium,fontSize=10.sp,lineHeight=1.3.em,letterSpacing=.06.em,
                        maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=2.dp))
                }
                if (showDesktopButton) DesktopRemoteEntry(
                    desktopAccount, desktopOrigin, Modifier.size(48.dp), accent = albumAccent,
                    trackId = desktopTrackId, onTrackSent = onTrackSentToDesktop, iconOnly = true,
                )
                if (compact) actionButtons(true)
                IconButton(onClick=onQueue){Icon(Icons.Default.QueueMusic,"Abrir fila",tint=albumAccent)}
            }
        }
        val trackInfo: @Composable (Boolean) -> Unit = { compact ->
            Row(Modifier.fillMaxWidth().then(if (compact) Modifier else Modifier.padding(start=26.dp,end=16.dp,top=22.dp)),verticalAlignment=Alignment.Bottom){
                Column(Modifier.weight(1f)){
                    Text(s.title.ifBlank{"Reproduzindo"},color=CobreColors.Creme,fontFamily=CobreDisplay,fontWeight=FontWeight.ExtraBold,fontSize=if (compact) 27.sp else 23.sp,lineHeight=1.08.em,letterSpacing=(-0.03).em,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(buildString{append(s.artist.ifBlank{"Artista desconhecido"});current?.album?.takeIf{it.isNotBlank()}?.let{append(" · ").append(it)};if((current?.year?:0)>0)append(" · ${current?.year}")},color=CobreColors.Pedra,fontSize=if (compact) 13.sp else 15.sp,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=3.dp))
                    if(s.formatLabel.isNotBlank()){
                        val codec=s.formatLabel.substringBefore(" · ")
                        val details=s.formatLabel.substringAfter(" · ","")
                        Row(Modifier.padding(top=if (compact) 4.dp else 8.dp).clip(RoundedCornerShape(5.dp))
                            .clickable(enabled=current!=null,onClickLabel="Caminho do áudio"){showAudioPath=true},
                            verticalAlignment=Alignment.CenterVertically){
                            Text(codec,color=CobreColors.Creme,fontFamily=CobreMono,fontWeight=FontWeight.Medium,fontSize=10.sp,modifier=Modifier.border(1.dp,CobreColors.Trilho,RoundedCornerShape(5.dp)).padding(horizontal=6.dp,vertical=2.dp))
                            if(details.isNotBlank())Text(details,color=CobreColors.Pedra,fontFamily=CobreMono,fontWeight=FontWeight.Medium,fontSize=10.5.sp,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(start=8.dp))
                        }
                    }
                }
                if(current!=null)IconButton(onClick={lyricScope.launch{collections.toggleFavorite(current)}},modifier=Modifier.size(48.dp)){
                    Icon(if(isFavorite)Icons.Default.Favorite else Icons.Default.FavoriteBorder,if(isFavorite)"Remover dos favoritos" else "Adicionar aos favoritos",tint=albumAccent,modifier=Modifier.size(22.dp))
                }
            }

        }
        val timeline: @Composable (Boolean) -> Unit = { compact ->
            Column(Modifier.fillMaxWidth().padding(horizontal = if (compact) 3.dp else 18.dp, vertical = if (compact) 0.dp else 2.dp)) {
                ProgressBar(progressStyle, current, s.positionMs, s.durationMs, s.playing, albumAccent,
                    compact = compact, modifier = Modifier.padding(top = if (compact) 0.dp else 14.dp),
                    onScrub = { scrubMs = it }, onSeek = player::seekTo)
                val shownMs = scrubMs ?: s.positionMs
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(time(shownMs), color = CobreColors.Pedra, fontFamily = CobreMono, fontSize = 11.sp)
                    Text("-" + time((s.durationMs - shownMs).coerceAtLeast(0)), color = CobreColors.Pedra,
                        fontFamily = CobreMono, fontSize = 11.sp)
                }
            }
        }
        val transport: @Composable (Boolean) -> Unit = { compact ->
            Row(if (compact) Modifier else Modifier.fillMaxWidth().padding(top=10.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                ModeToggle(Icons.Default.Shuffle,if(s.shuffleEnabled)"Desativar aleatório" else "Ativar aleatório",s.shuffleEnabled,albumAccent,player::toggleShuffle)
                Spacer(Modifier.width(if (compact) 0.dp else 6.dp))
                IconButton(onClick=player::previous,modifier=Modifier.size(if (compact) 48.dp else 52.dp)){Icon(Icons.Default.SkipPrevious,"Anterior",tint=CobreColors.Creme,modifier=Modifier.size(if (compact) 25.dp else 30.dp))}
                Spacer(Modifier.width(if (compact) 1.dp else 10.dp))
                Box(
                    Modifier.size(if (compact) 50.dp else 72.dp).graphicsLayer{scaleX=playScale;scaleY=playScale}
                        .shadow(if (compact) 6.dp else 14.dp,CircleShape,ambientColor=albumAccent,spotColor=albumAccent)
                        .clip(CircleShape).background(albumAccent).sheen().border(1.dp,Color.White.copy(alpha=.15f),CircleShape)
                        .clickable(interactionSource=playPress,indication=null,onClick=player::toggle),
                    contentAlignment=Alignment.Center,
                ){Icon(if(s.playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(s.playing)"Pausar" else "Reproduzir",tint=ink,modifier=Modifier.size(if (compact) 25.dp else 30.dp))}
                Spacer(Modifier.width(if (compact) 1.dp else 10.dp))
                IconButton(onClick=player::next,modifier=Modifier.size(if (compact) 48.dp else 52.dp)){Icon(Icons.Default.SkipNext,"Próxima",tint=CobreColors.Creme,modifier=Modifier.size(if (compact) 25.dp else 30.dp))}
                Spacer(Modifier.width(if (compact) 0.dp else 6.dp))
                val repeatOne=s.repeatMode==androidx.media3.common.Player.REPEAT_MODE_ONE
                ModeToggle(if(repeatOne)Icons.Default.RepeatOne else Icons.Default.Repeat,when(s.repeatMode){androidx.media3.common.Player.REPEAT_MODE_ONE->"Repetir faixa";androidx.media3.common.Player.REPEAT_MODE_ALL->"Repetir fila";else->"Repetir desligado"},s.repeatMode!=androidx.media3.common.Player.REPEAT_MODE_OFF,albumAccent,player::cycleRepeat)
            }
        }
        val volumeControl: @Composable (Boolean) -> Unit = { compact ->
            Row(Modifier.fillMaxWidth().padding(start=if (compact) 0.dp else 28.dp,end=if (compact) 0.dp else 28.dp,top=if (compact) 0.dp else 12.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(Icons.Default.VolumeDown,"Volume",tint=CobreColors.Pedra,modifier=Modifier.size(18.dp))
                MinimalPlayerSlider(value=volume,valueRange=0f..1f,color=albumAccent,modifier=Modifier.weight(1f).padding(horizontal=if (compact) 7.dp else 10.dp),onValueChange={volume=it;audio.setStreamVolume(AudioManager.STREAM_MUSIC,(it*maxVolume).toInt().coerceIn(0,maxVolume),0)})
                Text("${(volume*100).toInt()}%",color=CobreColors.Pedra,fontFamily=CobreMono,fontSize=11.sp,modifier=Modifier.width(if (compact) 33.dp else 38.dp),textAlign=TextAlign.End)
            }
        }
        val playbackStatus: @Composable () -> Unit = {
            if (s.buffering && preparation != null) {
                val processed = preparation?.processedMs ?: 0L
                val progress = if (s.durationMs > 0 && processed > 0) (processed.toFloat() / s.durationMs).coerceIn(0f, .99f) else null
                Row(Modifier.fillMaxWidth().padding(horizontal = 25.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(when {
                            progress != null -> "Preparando áudio · ${(progress * 100).toInt()}%"
                            processed > 0 -> "Preparando áudio · ${processed / 1000} s convertidos"
                            else -> "Preparando áudio…"
                        }, color = CobreColors.Pedra, style = MaterialTheme.typography.labelSmall)
                        if (progress != null) androidx.compose.material3.LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        else androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    TextButton(onClick = player::cancelPreparation) { Text("Cancelar") }
                }
            } else if (s.playbackError != null) {
                Text(s.playbackError, color = CobreColors.Pedra, style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = player::toggle) { Text("Tentar reproduzir novamente") }
            }

        }

        when {
            landscape -> {
                val next = remember(s.queue, s.currentIndex, s.repeatMode, s.shuffleEnabled) {
                    if (s.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) current
                    else if (s.shuffleEnabled) null
                    else s.queue.getOrNull(s.currentIndex + 1)
                        ?: s.queue.firstOrNull().takeIf { s.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ALL }
                }
                LandscapePlayer(
                    titleBar = { titleBar(true) },
                    artwork = { modifier -> ArtStage(current, s.playing, vinylEnabled, albumAccent, modifier) },
                    trackInfo = { trackInfo(true) },
                    sidePanel = {
                        val currentLyrics = lyrics?.takeIf { it.lines.isNotEmpty() && !it.instrumental }
                        when {
                            s.playbackError != null || s.buffering && preparation != null ->
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { playbackStatus() }
                            showSpectrum ->
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { AudioSpectrumVisualizer(s.playing) }
                            wantsLyrics && currentLyrics != null ->
                                LandscapeLyrics(current?.uri?.toString(), currentLyrics, s.positionMs, albumAccent, player::seekTo)
                            else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                LandscapeNextTrack(next)
                                if (wantsLyrics && loadedLyrics && next == null) {
                                    Text(if (lyrics?.instrumental == true) "Faixa instrumental" else "Letra indisponível",
                                        color = CobreColors.Pedra, fontSize = 12.sp)
                                }
                            }
                        }
                    },
                    timeline = { timeline(true) },
                    transport = { transport(true) },
                    volume = { volumeControl(true) },
                )
            }
            showLyrics -> LyricsScreen(current, lyrics, !loadedLyrics, s.positionMs, s.durationMs,
                s.playing, albumAccent, player::seekTo, player::previous, player::toggle,
                player::next, progressStyle, { showLyrics = false })
            else -> Column(Modifier.fillMaxSize()) {
                titleBar(false)
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(14.dp))
                    ArtStage(current, s.playing, vinylEnabled, albumAccent, Modifier.fillMaxWidth(.84f).widthIn(max = 300.dp))
                    trackInfo(false)
                    timeline(false)
                    transport(false)
                    volumeControl(false)
                    playbackStatus()
                    if (showSpectrum) AudioSpectrumVisualizer(s.playing)
                    Spacer(Modifier.height(8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
                    actionButtons(false)
                }
            }
        }
    }
    if(showAudioPath&&current!=null)MobileAudioPathDialog(current){showAudioPath=false}
    if(showPlaylistDialog&&current!=null)AlertDialog(
        onDismissRequest={showPlaylistDialog=false},
        title={Text("Adicionar à playlist")},
        text={
            Column(Modifier.fillMaxWidth().heightIn(max=380.dp).verticalScroll(rememberScrollState())){
                if(collections.playlists.isEmpty())Text("Crie uma playlist para guardar esta faixa.",color=Mu)
                collections.playlists.forEach{playlist->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable{
                        val alreadyThere=playlist.tracks.any{it.uri==current.uri}
                        lyricScope.launch{
                            val added=collections.addTrackToPlaylist(playlist.name,current)
                            showPlaylistDialog=false
                            Toast.makeText(context,when{added->"Faixa adicionada a ${playlist.name}.";alreadyThere->"A faixa já está nesta playlist.";else->"Não consegui atualizar a playlist."},Toast.LENGTH_SHORT).show()
                        }
                    }.padding(horizontal=10.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(Icons.Default.QueueMusic,null,tint=MaterialTheme.colorScheme.primary)
                        Text(playlist.name,color=Tx,modifier=Modifier.padding(start=10.dp))
                    }
                }
                OutlinedTextField(value=newPlaylistName,onValueChange={newPlaylistName=it.take(60)},label={Text("Criar nova playlist")},singleLine=true,modifier=Modifier.fillMaxWidth().padding(top=10.dp))
            }
        },
        confirmButton={TextButton(onClick={
            val name=newPlaylistName.trim()
            if(name.isBlank()){showPlaylistDialog=false;return@TextButton}
            lyricScope.launch{
                val created=collections.savePlaylist(name,listOf(current))
                if(created){newPlaylistName="";showPlaylistDialog=false;Toast.makeText(context,"Playlist criada com esta faixa.",Toast.LENGTH_SHORT).show()}
                else Toast.makeText(context,"Nome já usado ou não foi possível criar a playlist.",Toast.LENGTH_SHORT).show()
            }
        }){Text("Criar",color=MaterialTheme.colorScheme.primary)}},
        dismissButton={TextButton(onClick={showPlaylistDialog=false}){Text("Cancelar",color=Mu)}}
    )
}

@Composable internal fun Cover(track:Track?,modifier:Modifier=Modifier,thumbnail:Boolean=false){
    val context=LocalContext.current;val desktop=remember{DesktopLibraryRepository()};val artwork=remember{CoverArtworkRepository(context)};val revision by CoverArtworkEvents.revision.collectAsState();val customFile=remember(track,revision){track?.let(artwork::coverFile)};val coverUri=track?.let(desktop::coverUri)
    val grantToken=CobreIdRepository(context).currentDesktopGrantToken()
    val pixels = if (thumbnail) 320 else 720
    val cacheKey = (customFile?.let { "custom:${it.absolutePath}:$revision" } ?: coverUri?.let { "desktop:$it" } ?: "local:${track?.uri}") + ":$pixels"
    key(cacheKey) {
    val cached = remember { CoverBitmapCache.get(cacheKey) }
    val bitmap by produceState(cached, grantToken) {
        val item=track
        if (value != null || item == null) return@produceState
        value=withContext(Dispatchers.IO){
            CoverBitmapCache.gate.withPermit {
            CoverBitmapCache.get(cacheKey)?:runCatching{
                val loaded=when{
                    customFile!=null->decodeSampledBitmap(customFile.absolutePath,pixels)
                    coverUri==null->context.contentResolver.loadThumbnail(item.uri,Size(pixels.coerceAtMost(520),pixels.coerceAtMost(520)),null)
                    else->{
                        val connection=URL(coverUri.toString()).openConnection() as HttpURLConnection
                        try{
                            connection.instanceFollowRedirects=false;connection.connectTimeout=4_000;connection.readTimeout=6_000
                            if(coverUri.path?.startsWith("/v1/")==true&&!grantToken.isNullOrBlank())connection.setRequestProperty("Authorization","Bearer $grantToken")
                            if(connection.responseCode==HttpURLConnection.HTTP_OK)connection.inputStream.use { decodeSampledBitmap(it, pixels) } else null
                        }finally{connection.disconnect()}
                    }
                }
                loaded?.also{CoverBitmapCache.put(cacheKey,it)}
            }.getOrNull()
            }
        }
    }
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    Box(modifier.background(CardBg),contentAlignment=Alignment.Center){if(image!=null)Image(image,track?.album,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)else Icon(Icons.Default.MusicNote,null,tint=MaterialTheme.colorScheme.primary.copy(alpha=.75f),modifier=Modifier.size(36.dp))}
    }
}

internal object CoverBitmapCache {
    val gate = Semaphore(3)
    private val cache=object:android.util.LruCache<String,Bitmap>(12*1024){override fun sizeOf(key:String,value:Bitmap)=value.byteCount/1024}
    fun get(key:String)=cache.get(key)
    fun put(key:String,bitmap:Bitmap){cache.put(key,bitmap)}
}

internal fun decodeSampledBitmap(path:String,maxPixels:Int=720):Bitmap?{
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeFile(path,bounds)
    bounds.inSampleSize=sampleSize(bounds.outWidth,bounds.outHeight,maxPixels)
    bounds.inJustDecodeBounds=false
    return BitmapFactory.decodeFile(path,bounds)
}

internal fun decodeSampledBitmap(stream:java.io.InputStream,maxPixels:Int=720):Bitmap?{
    val buffered=java.io.BufferedInputStream(stream)
    buffered.mark(16*1024*1024)
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeStream(buffered,null,bounds)
    buffered.reset()
    bounds.inSampleSize=sampleSize(bounds.outWidth,bounds.outHeight,maxPixels)
    bounds.inJustDecodeBounds=false
    return BitmapFactory.decodeStream(buffered,null,bounds)
}

internal fun sampleSize(width:Int,height:Int,maxPixels:Int=720):Int{
    var sample=1
    while(width/sample>maxPixels||height/sample>maxPixels)sample*=2
    return sample
}
