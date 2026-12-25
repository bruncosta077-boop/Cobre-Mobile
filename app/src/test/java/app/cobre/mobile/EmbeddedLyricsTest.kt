package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmbeddedLyricsTest {
    private fun frame(encoding: Int, description: ByteArray, end: Int, text: ByteArray) =
        byteArrayOf(encoding.toByte()) + "por".toByteArray() + description + ByteArray(end) + text

    @Test fun readsEveryId3Encoding() {
        assertEquals("Início\nfim", EmbeddedLyrics.decodeUslt(frame(0, ByteArray(0), 1, "Início\nfim".toByteArray(Charsets.ISO_8859_1))))
        assertEquals("Início", EmbeddedLyrics.decodeUslt(frame(1, "x".toByteArray(Charsets.UTF_16), 2, "Início".toByteArray(Charsets.UTF_16))))
        assertEquals("Início", EmbeddedLyrics.decodeUslt(frame(2, "x".toByteArray(Charsets.UTF_16BE), 2, "Início".toByteArray(Charsets.UTF_16BE))))
        assertEquals("Início", EmbeddedLyrics.decodeUslt(frame(3, "letra".toByteArray(), 1, "Início\u0000".toByteArray())))
    }

    @Test fun ignoresBrokenFrames() {
        assertNull(EmbeddedLyrics.decodeUslt(ByteArray(3)))
        assertNull(EmbeddedLyrics.decodeUslt(frame(3, "sem fim".toByteArray(), 0, ByteArray(0))))
        assertNull(EmbeddedLyrics.decodeUslt(frame(9, ByteArray(0), 1, "x".toByteArray())))
    }
}
