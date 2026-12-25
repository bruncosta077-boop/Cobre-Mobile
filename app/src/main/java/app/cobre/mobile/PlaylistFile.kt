package app.cobre.mobile

import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** Uma linha da playlist: o caminho gravado e, quando existe, o que o #EXTINF diz sobre a faixa. */
internal data class PlaylistEntry(val path: String, val label: String, val artist: String, val title: String, val seconds: Int)

/** O que importa de uma faixa da biblioteca para achar a correspondente. */
internal data class PlaylistCandidate(
    val path: String, val title: String, val artist: String, val seconds: Int,
    /** 0 no celular, 1 baixada, 2 no computador: entre cópias da mesma música, a menor vence. */
    val rank: Int, val song: String,
)

internal enum class PlaylistMatch { Found, Missing, Ambiguous }
internal data class PlaylistLink(val entry: PlaylistEntry, val index: Int?, val result: PlaylistMatch)

/** Playlists em M3U8, no mesmo formato do Cobre Desktop. Só lógica: nada aqui depende do Android. */
internal object PlaylistFile {
    const val MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_ENTRIES = 20_000

    fun decode(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        String(bytes, charset("windows-1252")) // .m3u antigos
    }

    data class Parsed(val name: String, val entries: List<PlaylistEntry>)

    fun parse(text: String): Parsed {
        var name = ""
        var info: String? = null
        val entries = ArrayList<PlaylistEntry>()
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#PLAYLIST:", true) -> name = line.substringAfter(':').trim()
                line.startsWith("#EXTINF:", true) -> info = line.substringAfter(':')
                line.startsWith("#") -> Unit
                else -> {
                    require(entries.size < MAX_ENTRIES) { "A playlist tem faixas demais." }
                    entries += entry(line, info)
                    info = null
                }
            }
        }
        return Parsed(name, entries)
    }

    private fun entry(line: String, info: String?): PlaylistEntry {
        val label = info?.substringAfter(',', "")?.trim().orEmpty()
        val seconds = info?.let { Regex("^\\s*(-?\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: -1
        val path = if (line.startsWith("file:", true)) runCatching {
            URLDecoder.decode(line.replace("+", "%2B").replaceFirst(Regex("^file:/*(?=[A-Za-z]:)|^file://", RegexOption.IGNORE_CASE), ""), "UTF-8")
        }.getOrDefault(line) else line
        val fallback = segments(path).lastOrNull().orEmpty().substringBeforeLast('.')
        val text = label.ifBlank { fallback }
        val split = text.indexOf(" - ")
        return PlaylistEntry(path, text, if (split > 0) text.take(split).trim() else "",
            if (split > 0) text.drop(split + 3).trim() else text, seconds)
    }

    fun format(name: String, tracks: List<PlaylistCandidate>): String = buildString {
        append("#EXTM3U\n#PLAYLIST:").append(oneLine(name)).append('\n')
        for (track in tracks) {
            append("#EXTINF:").append(if (track.seconds > 0) track.seconds else -1).append(',')
                .append(oneLine(listOf(track.artist, track.title).filter(String::isNotBlank).joinToString(" - "))).append('\n')
            // Uma faixa que começa com # viraria comentário.
            append(oneLine(track.path).let { if (it.startsWith("#")) "./$it" else it }).append('\n')
        }
    }

    /** Procura pelo caminho; se a pasta mudou, por artista, título e duração. Na dúvida, não escolhe. */
    fun match(entries: List<PlaylistEntry>, library: List<PlaylistCandidate>): List<PlaylistLink> {
        val byFile = library.indices.groupBy { fold(segments(library[it].path).lastOrNull().orEmpty()) }
        val bySong = library.indices.groupBy { catalogNameKey(library[it].title) }
        return entries.map { entry ->
            val wanted = segments(entry.path).map(::fold)
            val sameFile = wanted.lastOrNull()?.takeIf(String::isNotEmpty)?.let(byFile::get).orEmpty()
            val depth = sameFile.associateWith { index -> commonTail(wanted, segments(library[index].path).map(::fold)) }
            val best = depth.values.maxOrNull() ?: 0
            // Pasta e arquivo iguais bastam; só o nome do arquivo precisa ser confirmado pela faixa.
            val byPath = if (best >= 2) depth.filterValues { it == best }.keys.toList() else sameFile.filter { agrees(entry, library[it]) }
            pick(byPath, library)?.let { return@map PlaylistLink(entry, it, PlaylistMatch.Found) }
            val songs = if (entry.artist.isBlank()) emptyList() else bySong[catalogNameKey(entry.title)].orEmpty().filter { agrees(entry, library[it]) }
            pick(songs, library)?.let { return@map PlaylistLink(entry, it, PlaylistMatch.Found) }
            PlaylistLink(entry, null, if (byPath.size > 1 || songs.size > 1) PlaylistMatch.Ambiguous else PlaylistMatch.Missing)
        }
    }

    /** Cópias da mesma música contam como uma só. */
    private fun pick(found: List<Int>, library: List<PlaylistCandidate>): Int? = when {
        found.size <= 1 -> found.firstOrNull()
        found.map { library[it].song }.distinct().size == 1 -> found.minByOrNull { library[it].rank }
        else -> null
    }

    private fun agrees(entry: PlaylistEntry, track: PlaylistCandidate): Boolean {
        if (entry.seconds > 0 && track.seconds > 0 && kotlin.math.abs(entry.seconds - track.seconds) > 3) return false
        if (catalogNameKey(entry.title) != catalogNameKey(track.title)) return false
        return entry.artist.isBlank() || catalogNameKey(entry.artist) == catalogNameKey(track.artist)
    }

    private fun commonTail(a: List<String>, b: List<String>): Int {
        var size = 0
        while (size < minOf(a.size, b.size) && a[a.lastIndex - size] == b[b.lastIndex - size]) size++
        return size
    }

    private fun segments(path: String) = path.split('/', '\\').filter { it.isNotEmpty() && it != "." }
    private fun fold(value: String) = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFC).lowercase()
    private fun oneLine(value: String) = value.replace(Regex("[\\r\\n]+"), " ").trim()

    /** Nome livre para salvar: "Viagem", "Viagem (2)"... sempre com no máximo 60 caracteres. */
    fun freeName(wanted: String, taken: Collection<String>): String {
        val base = oneLine(wanted).filterNot(Char::isISOControl).ifBlank { "Playlist importada" }.take(60).trim()
        val used = taken.mapTo(HashSet()) { it.lowercase() }
        if (base.lowercase() !in used) return base
        return generateSequence(2) { it + 1 }.map { " ($it)" }.map { base.take(60 - it.length).trim() + it }.first { it.lowercase() !in used }
    }
}
