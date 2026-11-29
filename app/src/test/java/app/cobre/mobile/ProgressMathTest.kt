package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressMathTest {
    @Test fun silenceIsZero() {
        assertEquals(0f, rmsDb(0.0, 1000), 0f)
        assertEquals(0f, rmsDb(5.0, 0), 0f)
    }

    @Test fun fullScaleIsOne() {
        assertEquals(1f, rmsDb(1000.0, 1000), 1e-4f) // rms 1.0 = 0 dB
    }

    @Test fun minus20DbIsHalf() {
        assertEquals(.5f, rmsDb(0.01 * 1000, 1000), 1e-3f) // rms 0.1 = -20 dB
    }

    @Test fun belowFloorClampsToZero() {
        assertEquals(0f, rmsDb(1e-6 * 1000, 1000), 0f) // -60 dB
    }

    @Test fun flatWaveWhenNoAmplitude() {
        assertEquals(0f, wavyOffset(13f, 2f, 40f, 0f), 0f)
    }

    @Test fun waveRepeatsEveryWavelength() {
        assertEquals(wavyOffset(5f, 1f, 40f, 4f), wavyOffset(45f, 1f, 40f, 4f), 1e-4f)
    }

    @Test fun missingKeyFallsBackToLive() {
        assertEquals(ProgressStyle.Live, ProgressStyle.fromKey(null))
        assertEquals(ProgressStyle.Live, ProgressStyle.fromKey("disco"))
        assertEquals(ProgressStyle.Audio, ProgressStyle.fromKey("audio"))
    }
}
