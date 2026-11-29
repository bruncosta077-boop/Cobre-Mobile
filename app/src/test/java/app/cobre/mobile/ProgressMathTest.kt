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

    @Test fun missingOrOldKeyFallsBackToLine() {
        assertEquals(ProgressStyle.Line, ProgressStyle.fromKey(null))
        assertEquals(ProgressStyle.Line, ProgressStyle.fromKey("disco"))
        assertEquals(ProgressStyle.Line, ProgressStyle.fromKey("live")) // Onda viva da rc.2
        assertEquals(ProgressStyle.Line, ProgressStyle.fromKey("line"))
        assertEquals(ProgressStyle.Audio, ProgressStyle.fromKey("audio"))
    }

    @Test fun playingPositionMovesWithTheClock() {
        assertEquals(10_400L, extrapolatePosition(10_000, 400, playing = true, durationMs = 200_000))
    }

    @Test fun pausedPositionStaysPut() {
        assertEquals(10_000L, extrapolatePosition(10_000, 400, playing = false, durationMs = 200_000))
    }

    @Test fun positionNeverPassesTheEnd() {
        assertEquals(200_000L, extrapolatePosition(199_900, 800, playing = true, durationMs = 200_000))
        assertEquals(5_800L, extrapolatePosition(5_000, 800, playing = true, durationMs = 0)) // duração desconhecida
    }

    @Test fun smallLagDoesNotPullTheBarBack() {
        assertEquals(10_850L, reanchorPosition(shownMs = 10_850, reportedMs = 10_800, playing = true))
    }

    @Test fun seekOrPauseFollowsTheReportedPosition() {
        assertEquals(60_000L, reanchorPosition(shownMs = 10_850, reportedMs = 60_000, playing = true)) // pulo para frente
        assertEquals(2_000L, reanchorPosition(shownMs = 10_850, reportedMs = 2_000, playing = true)) // pulo para trás
        assertEquals(10_800L, reanchorPosition(shownMs = 10_850, reportedMs = 10_800, playing = false)) // pausado
        assertEquals(10_900L, reanchorPosition(shownMs = 10_850, reportedMs = 10_900, playing = true)) // um pouco à frente
    }
}
