package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioSignalTest {
    @Test fun readsDesktopPreparationAndPreservesOriginalDsdFormat() {
        val signal = readStreamAudioSignal(mapOf(
            "x-cobre-audio-preparation" to listOf("flac"),
            "X-Cobre-Source-Codec" to listOf("DSD"),
            "X-Cobre-Source-Rate" to listOf("5644800"),
            "X-Cobre-Source-Bits" to listOf("1"),
            "X-Cobre-Source-Channels" to listOf("2"),
        ))!!

        assertEquals(true, signal.converted)
        assertEquals("DSD · 5,6448 MHz · 1 bit · 2 canais", signal.source.label())
    }

    @Test fun unknownHeadersNeverImplyAudioWasSentUnconverted() {
        assertNull(readStreamAudioSignal(emptyMap()))
        val signal = readStreamAudioSignal(mapOf(
            "X-Cobre-Audio-Preparation" to listOf("unknown"),
            "X-Cobre-Source-Codec" to listOf("FLAC"),
            "X-Cobre-Source-Rate" to listOf("-1"),
        ))!!

        assertNull(signal.converted)
        assertEquals("FLAC", signal.source.label())
    }
}
