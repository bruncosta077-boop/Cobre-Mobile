package app.cobre.mobile

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoudnessMeterTest {
    private fun LoudnessMeter.tone(rate: Int, seconds: Int, level: Double) {
        for (i in 0 until rate * seconds) { val x = (level * sin(2 * PI * 997 * i / rate)).toFloat(); add(x, x) }
    }

    @Test fun `segue a referencia da BS 1770 em varias taxas`() {
        for (rate in listOf(44100, 48000, 96000, 192000)) {
            val reading = LoudnessMeter(rate).apply { tone(rate, 5, 10.0.pow(-23 / 20.0)) }.reading()
            assertTrue("$rate ${reading.lufs()}", abs(reading.lufs()!! + 23) < 0.1)
            assertEquals(5f, reading.seconds, .11f)
            assertEquals(10.0.pow(-23 / 20.0).toFloat(), reading.peak, .001f)
        }
    }

    @Test fun `silencio nao conta`() {
        val quiet = LoudnessMeter(48000).apply { tone(48000, 5, .1); repeat(48000 * 20) { add(0f, 0f) } }.reading()
        val loud = LoudnessMeter(48000).apply { tone(48000, 5, .1) }.reading()
        assertEquals(loud.lufs()!!, quiet.lufs()!!, .3)
        assertNull(LoudnessMeter(48000).apply { repeat(48000) { add(0f, 0f) } }.reading().lufs())
    }

    @Test fun `volume nunca passa do original`() {
        assertEquals(10.0.pow(-6 / 20.0).toFloat(), levelVolume(-6f, 1f), .001f)
        assertEquals(1f, levelVolume(6f, .5f), 0f)
        assertEquals(.98f, levelVolume(0f, 1f), .001f)
    }
}
