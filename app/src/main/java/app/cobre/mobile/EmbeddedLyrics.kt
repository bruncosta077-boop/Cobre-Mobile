@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package app.cobre.mobile

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.inspector.MetadataRetriever
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

/** Letra gravada nas tags dos arquivos do celular (ID3, FLAC/Ogg e M4A). */
internal object EmbeddedLyrics {
    private val names = setOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS", "UNSYNCED LYRICS")

    fun read(context: Context, track: Track): String? {
        if (track.uri.scheme != "content" && track.uri.scheme != "file") return null
        val groups = MetadataRetriever.Builder(context, MediaItem.fromUri(track.uri)).build()
            .use { it.retrieveTrackGroups().get(4, TimeUnit.SECONDS) }
        val texts = buildList {
            for (group in 0 until groups.length) for (index in 0 until groups[group].length) {
                val metadata = groups[group].getFormat(index).metadata ?: continue
                for (entry in 0 until metadata.length()) text(metadata[entry])?.takeIf(String::isNotBlank)?.let(::add)
            }
        }
        return texts.firstOrNull(LyricsMatch::isSynced) ?: texts.firstOrNull()
    }

    private fun text(entry: Metadata.Entry): String? = when (entry) {
        is VorbisComment -> entry.value.takeIf { entry.key.uppercase() in names }
        is TextInformationFrame -> entry.values.joinToString("\n").takeIf {
            entry.id == "USLT" || entry.id == "TXXX" && entry.description.orEmpty().uppercase() in names
        }
        is BinaryFrame -> if (entry.id == "USLT") decodeUslt(entry.data) else null
        else -> null
    }

    /** Quadro USLT do ID3: codificação, idioma (3 bytes), descrição terminada em zero e o texto. */
    internal fun decodeUslt(data: ByteArray): String? {
        if (data.size < 5) return null
        val wide = data[0].toInt() == 1 || data[0].toInt() == 2
        val charset: Charset = when (data[0].toInt()) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> return null
        }
        val step = if (wide) 2 else 1
        var end = 4
        while (end + step <= data.size && (0 until step).any { data[end + it].toInt() != 0 }) end += step
        val start = end + step
        if (start >= data.size) return null
        return String(data, start, data.size - start, charset).trimEnd('\u0000').trim().takeIf(String::isNotEmpty)
    }
}
