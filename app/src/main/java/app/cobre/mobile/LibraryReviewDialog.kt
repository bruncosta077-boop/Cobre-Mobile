package app.cobre.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

private enum class ReviewSection(val label: String) { Metadata("Metadados"), Cover("Capas"), Copies("Cópias") }
private enum class ReviewWork { Covers, Preview, Apply, Undo }

@Composable
internal fun LibraryReviewDialog(
    tracks: List<Track>,
    review: LibraryReview,
    canUndo: Boolean,
    desktopOrigin: String,
    desktopHostId: String?,
    desktopToken: String?,
    syncStatus: String,
    onShare: (() -> Unit)?,
    onApply: suspend (List<AlbumReviewProposal>) -> Unit,
    onUndo: suspend () -> Unit,
    onOpen: (Album) -> Unit,
    onRepair: (Album) -> Unit,
    onCover: (Album) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val catalog by produceState<List<AlbumReviewEntry>?>(null, IdentityKey(tracks)) { value = review.scan(tracks) }
    var section by remember { mutableStateOf(ReviewSection.Metadata) }
    var checks by remember { mutableStateOf(emptyMap<String, ReviewCoverStatus>()) }
    var choice by remember { mutableStateOf(emptyMap<String, ReviewRequest>()) }
    var proposals by remember { mutableStateOf<List<AlbumReviewProposal>?>(null) }
    var selectedProposals by remember { mutableStateOf(emptySet<String>()) }
    var work by remember { mutableStateOf<ReviewWork?>(null) }
    var workJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf(0 to 0) }
    var message by remember { mutableStateOf("") }
    var confirmUndo by remember { mutableStateOf(false) }
    val busy = work != null
    val canLeave = work != ReviewWork.Apply && work != ReviewWork.Undo

    fun run(task: ReviewWork, action: suspend () -> Unit) {
        if (work != null) return
        work = task
        progress = 0 to 0
        message = ""
        workJob = scope.launch {
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { message = error.message ?: "Não foi possível concluir a revisão." }
            finally { work = null }
        }
    }

    fun dismiss() {
        if (!canLeave) return
        if (!busy && proposals != null) {
            proposals = null
            selectedProposals = emptySet()
        } else {
            workJob?.cancel()
            onClose()
        }
    }

    fun pick(key: String, checked: Boolean) {
        val prior = choice[key] ?: ReviewRequest()
        val next = if (section == ReviewSection.Cover) prior.copy(checkCover = checked)
            else prior.copy(checkMetadata = checked)
        if (checked && key !in choice && choice.size >= REVIEW_BATCH_LIMIT) {
            message = "Selecione até " + REVIEW_BATCH_LIMIT + " álbuns por lote."
            return
        }
        choice = if (next.checkCover || next.checkMetadata) choice + (key to next) else choice - key
    }

    val albums = catalog.orEmpty()
    val matching = remember(catalog, section, checks) {
        when (section) {
            ReviewSection.Metadata -> albums.filter { it.missingYear || it.hasNumberingIssue }
            ReviewSection.Cover -> albums.filter { checks[it.album.key] == ReviewCoverStatus.Missing }
            ReviewSection.Copies -> albums.filter { it.similarCopies > 0 }
        }
    }
    val shownProposals = proposals
    Dialog(onDismissRequest = ::dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler(enabled = !canLeave) {}
        Column(Modifier.fillMaxSize().background(Bg).safeDrawingPadding().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (shownProposals == null) "Revisar biblioteca" else "Prévia das correções",
                    modifier = Modifier.weight(1f), color = CobreColors.Creme, fontFamily = CobreDisplay,
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                IconButton(onClick = ::dismiss, enabled = canLeave) {
                    Icon(Icons.Default.Close, if (shownProposals == null) "Fechar revisão" else "Voltar à revisão")
                }
            }
            if (catalog != null && shownProposals == null) {
                Text(albums.size.toString() + " álbuns na biblioteca", style = MaterialTheme.typography.bodySmall, color = Mu)
                CobreSegmented(ReviewSection.entries.map { it.label }, section.ordinal, Modifier.padding(top = 12.dp, bottom = 10.dp)) {
                    if (!busy) { section = ReviewSection.entries[it]; message = "" }
                }
            }
            if (shownProposals == null && onShare != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(syncStatus.ifBlank { "Correções deste computador" }, Modifier.weight(1f), color = Mu,
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = !busy, onClick = onShare) { Text("Sincronizar") }
                }
            }
            if (busy) {
                val (done, total) = progress
                val label = when (work) {
                    ReviewWork.Covers -> "Verificando capas"
                    ReviewWork.Preview -> "Preparando a prévia"
                    ReviewWork.Apply -> "Salvando correções"
                    else -> "Desfazendo correções"
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (total > 0) "$label · $done/$total" else label, Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = Mu)
                    if (canLeave) TextButton(onClick = { workJob?.cancel() }) { Text("Cancelar") }
                }
                if (total > 0) LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (shownProposals == null && catalog == null) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text("Analisando a biblioteca…", color = Mu)
            } else if (shownProposals == null) {
                if (section == ReviewSection.Cover) {
                    val available = checks.values.count { it != ReviewCoverStatus.Unavailable }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("$available de " + albums.size + " verificadas", Modifier.weight(1f), color = Mu,
                            style = MaterialTheme.typography.bodySmall)
                        TextButton(enabled = !busy && albums.isNotEmpty(), onClick = {
                            val remaining = albums.filter { checks[it.album.key] != ReviewCoverStatus.Present && checks[it.album.key] != ReviewCoverStatus.Missing }
                            run(ReviewWork.Covers) {
                                val started = checks.toMutableMap()
                                var unavailableFromDesktop = 0
                                try {
                                    for ((i, entry) in remaining.withIndex()) {
                                        progress = i + 1 to remaining.size
                                        val first = entry.album.tracks.firstOrNull()
                                        val remote = first?.let { (it.sourceUri ?: it.uri).scheme in setOf("http", "https") } == true
                                        val result = if (remote && unavailableFromDesktop >= 3) ReviewCoverStatus.Unavailable else
                                            review.coverStatus(entry.album, desktopOrigin, desktopHostId, desktopToken)
                                        if (remote) unavailableFromDesktop = if (result == ReviewCoverStatus.Unavailable) unavailableFromDesktop + 1 else 0
                                        started[entry.album.key] = result
                                        if (i % 10 == 0) checks = started.toMap()
                                    }
                                } finally { checks = started.toMap() }
                                if (unavailableFromDesktop >= 3) message = "Algumas capas ficaram sem verificação. Confira a conexão com o computador."
                            }
                        }) { Text("Verificar capas") }
                    }
                }
                if (matching.isEmpty()) Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val empty = when (section) {
                        ReviewSection.Metadata -> "Nenhuma data ou numeração pendente."
                        ReviewSection.Cover -> if (checks.isEmpty()) "Verifique as capas para encontrar as que faltam." else "Nenhuma capa ausente entre as verificadas."
                        ReviewSection.Copies -> "Nenhuma cópia provável encontrada."
                    }
                    Text(empty, color = Mu, style = MaterialTheme.typography.bodyMedium)
                } else {
                    if (section != ReviewSection.Copies) {
                        TextButton(enabled = !busy && choice.size < REVIEW_BATCH_LIMIT, onClick = {
                            matching.asSequence().filter { it.album.key !in choice }.take(REVIEW_BATCH_LIMIT - choice.size)
                                .forEach { pick(it.album.key, true) }
                        }) { Text("Selecionar até " + REVIEW_BATCH_LIMIT) }
                    }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(matching, key = { it.album.key }) { item ->
                            val request = choice[item.album.key]
                            val selected = if (section == ReviewSection.Cover) request?.checkCover == true else request?.checkMetadata == true
                            CobreCard {
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (section != ReviewSection.Copies) Checkbox(
                                        checked = selected, onCheckedChange = { pick(item.album.key, it) }, enabled = !busy,
                                        modifier = Modifier.semantics { contentDescription = "Selecionar " + item.album.title },
                                    )
                                    Column(Modifier.weight(1f)) {
                                        ReviewAlbumTitle(item.album)
                                        val reason = when (section) {
                                            ReviewSection.Metadata -> listOfNotNull(
                                                "Ano a confirmar".takeIf { item.missingYear }, "Sequência de faixas".takeIf { item.hasNumberingIssue },
                                            ).joinToString(" · ")
                                            ReviewSection.Cover -> "Capa ausente"
                                            ReviewSection.Copies -> item.similarCopies.toString() + " possíveis cópias · " + reviewSource(item.album)
                                        }
                                        Text(reason, color = Mu, style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (section == ReviewSection.Copies) TextButton(enabled = !busy, onClick = { onOpen(item.album) }) { Text("Abrir") }
                                }
                            }
                        }
                    }
                }
            } else {
                if (shownProposals.isEmpty()) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("A seleção mudou. Volte à revisão para escolher os álbuns novamente.", color = Mu)
                } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(shownProposals, key = { it.album.key }) { proposal ->
                        val key = proposal.album.key
                        ReviewProposalCard(proposal, key in selectedProposals, !busy,
                            onCheck = { checked -> selectedProposals = if (checked) selectedProposals + key else selectedProposals - key },
                            onRepair = { onRepair(proposal.album) }, onCover = { onCover(proposal.album) })
                    }
                }
            }
            if (message.isNotBlank()) Text(message, color = CobreColors.Creme, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                if (shownProposals == null) {
                    Box(Modifier.weight(1f)) {
                        if (canUndo) TextButton(enabled = !busy, onClick = { confirmUndo = true }) { Text("Desfazer último lote") }
                        else if (choice.isNotEmpty()) TextButton(enabled = !busy, onClick = { choice = emptyMap() }) { Text("Limpar seleção") }
                    }
                    Button(enabled = !busy && choice.isNotEmpty(), onClick = {
                        val selection = choice
                        val items = albums.filter { it.album.key in selection }
                        run(ReviewWork.Preview) {
                            val results = mutableListOf<AlbumReviewProposal>()
                            for ((i, item) in items.withIndex()) {
                                progress = i + 1 to items.size
                                results += review.suggest(item, selection.getValue(item.album.key))
                            }
                            proposals = results
                            selectedProposals = results.filter(AlbumReviewProposal::actionable).map { it.album.key }.toSet()
                        }
                    }) { Text(if (choice.isEmpty()) "Gerar prévia" else "Gerar prévia (" + choice.size + ")") }
                } else {
                    TextButton(enabled = !busy, onClick = ::dismiss) { Text("Voltar") }
                    Button(enabled = !busy && selectedProposals.isNotEmpty(), onClick = {
                        val approved = shownProposals.filter { it.album.key in selectedProposals && it.actionable }
                        run(ReviewWork.Apply) {
                            onApply(approved)
                            val updatedChecks = approved.filter { it.cover != null }.associate { it.album.key to ReviewCoverStatus.Present }
                            checks = checks + updatedChecks
                            choice = emptyMap()
                            proposals = null
                            selectedProposals = emptySet()
                            message = approved.size.toString() + if (approved.size == 1) " álbum atualizado." else " álbuns atualizados."
                        }
                    }) { Text("Aplicar (" + selectedProposals.size + ")") }
                }
            }
        }
    }
    if (confirmUndo) AlertDialog(onDismissRequest = { confirmUndo = false }, title = { Text("Desfazer último lote?") },
        text = { Text("Recupera os metadados e as capas anteriores às correções do último lote.") },
        confirmButton = { TextButton(onClick = {
            confirmUndo = false
            run(ReviewWork.Undo) {
                onUndo()
                checks = emptyMap()
                message = "Último lote desfeito."
            }
        }) { Text("Desfazer") } },
        dismissButton = { TextButton(onClick = { confirmUndo = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun ReviewAlbumTitle(album: Album) {
    Text(album.title, color = CobreColors.Creme, fontWeight = FontWeight.SemiBold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(album.artist + (album.year.takeIf { it > 0 }?.let { " · $it" } ?: ""),
        color = Mu, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private fun reviewSource(album: Album): String = when (album.tracks.firstOrNull()?.uri?.scheme) {
    "http", "https" -> "Computador"
    "file" -> "Baixadas"
    else -> "Celular"
}

@Composable
private fun ReviewProposalCard(
    proposal: AlbumReviewProposal, selected: Boolean, enabled: Boolean, onCheck: (Boolean) -> Unit,
    onRepair: () -> Unit, onCover: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val sequence = remember(proposal.changes) { proposal.changes.values.filter { it.before.disc != it.after.disc || it.before.number != it.after.number } }
    CobreCard {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (proposal.actionable) Checkbox(selected, onCheck, enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = "Aplicar correções de " + proposal.album.title })
                Column(Modifier.weight(1f)) { ReviewAlbumTitle(proposal.album) }
            }
            proposal.suggestedYear?.let { Text("Ano · sem data → $it", color = Mu, style = MaterialTheme.typography.bodySmall) }
            if (sequence.isNotEmpty()) {
                TextButton(enabled = enabled, onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Recolher faixas" else "Ver " + sequence.size + " alterações de numeração")
                }
                if (expanded) sequence.forEach { change ->
                    Text(change.before.title, color = CobreColors.Creme, style = MaterialTheme.typography.bodySmall)
                    Text(reviewPosition(change.before) + " → " + reviewPosition(change.after), color = Mu,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            proposal.cover?.let { candidate ->
                val bitmap by produceState<android.graphics.Bitmap?>(null, candidate) {
                    value = withContext(Dispatchers.IO) { ByteArrayInputStream(candidate.bytes).use { decodeSampledBitmap(it, 160) } }
                }
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    bitmap?.let { Image(it.asImageBitmap(), "Capa sugerida", Modifier.size(50.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop) }
                    Text("Capa sugerida · " + candidate.source, color = Mu, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (proposal.manual) {
                Text("Alguns dados precisam de conferência manual.", color = Mu, style = MaterialTheme.typography.bodySmall)
                Row {
                    if (proposal.manualMetadata) TextButton(enabled = enabled, onClick = onRepair) { Text("Revisar álbum") }
                    if (proposal.manualCover) TextButton(enabled = enabled, onClick = onCover) { Text("Escolher capa") }
                }
            } else if (!proposal.actionable) {
                Text("Os dados já estão corretos.", color = Mu, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun reviewPosition(tags: TrackCorrection) =
    "Disco " + tags.disc.coerceAtLeast(1) + " · faixa " + (tags.number.takeIf { it > 0 }?.toString() ?: "—")
