package app.cobre.mobile

import java.text.Normalizer

/**
 * Chave de comparação de artistas e álbuns. Nomes latinos mantêm a chave de sempre (só a-z e 0-9), para não perder as
 * notas e capas já salvas. Em outros alfabetos ela ficava vazia, e todos esses álbuns dividiam a mesma nota e capa.
 */
internal fun catalogNameKey(value: String): String {
    val text = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD).replace(marks, "")
    val latin = text.none {
        it.isSurrogate() || (it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN)
    }
    return text.replace(if (latin) notAscii else notText, "").ifEmpty { text }
}

private val marks = Regex("\\p{Mn}+")
private val notAscii = Regex("[^a-z0-9]+")
private val notText = Regex("[^\\p{L}\\p{N}]+")
