package app.cobre.mobile

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformMathTest {
    @Test fun peaksAreNormalizedPerBucket() {
        val s = floatArrayOf(0.1f, -0.5f, 0.2f, 0.25f)
        assertArrayEquals(floatArrayOf(1f, 0.5f), peaksFromPcm(s, 2), 1e-4f)
    }

    @Test fun silentAudioGivesZeros() {
        val p = peaksFromPcm(FloatArray(1000), 120)
        assertEquals(120, p.size)
        assertTrue(p.all { it == 0f })
    }

    @Test fun fewerSamplesThanBuckets() {
        val p = peaksFromPcm(floatArrayOf(0.5f, -1f), 120)
        assertEquals(120, p.size)
        assertTrue(p.none { it.isNaN() })
        assertEquals(1f, p.max(), 1e-4f)
    }

    @Test fun emptyAudioGivesZeros() {
        val p = peaksFromPcm(FloatArray(0), 120)
        assertEquals(120, p.size)
        assertTrue(p.all { it == 0f })
    }

    @Test fun resampleKeepsLoudestPeak() {
        assertArrayEquals(floatArrayOf(0.9f, 0.4f), resamplePeaks(floatArrayOf(0.2f, 0.9f, 0.4f, 0.1f), 2), 1e-4f)
        assertEquals(52, resamplePeaks(FloatArray(120) { 0.5f }, 52).size)
    }

    @Test fun positionAtMapsAndClamps() {
        assertEquals(0f, positionAt(-10f, 200f, 10f, 0f, 1000f), 1e-3f)
        assertEquals(500f, positionAt(100f, 200f, 10f, 0f, 1000f), 1e-3f)
        assertEquals(1000f, positionAt(999f, 200f, 10f, 0f, 1000f), 1e-3f)
    }

    @Test fun positionAtWithEmptyRangeReturnsStart() {
        assertEquals(0f, positionAt(100f, 200f, 10f, 0f, 0f), 1e-3f)
        assertEquals(0f, positionAt(100f, 0f, 10f, 0f, 1000f), 1e-3f)
    }

    @Test fun onlyLocalSchemesAreAnalyzed() {
        assertTrue(isAnalyzableScheme("content"))
        assertTrue(isAnalyzableScheme("file"))
        assertFalse(isAnalyzableScheme("http"))
        assertFalse(isAnalyzableScheme(null))
    }
}
