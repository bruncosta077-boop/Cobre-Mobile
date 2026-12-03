package app.cobre.mobile

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackRecoveryTest {
    @Test fun temporaryFailuresKeepTheTrackAndRetryWithBackoff() {
        for (status in listOf(408, 429, 500, 502, 503, 504)) {
            val failure = playbackFailure(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, status)
            assertEquals(PlaybackFailure.Service, failure)
            assertEquals(listOf(1000L, 3000L, 7000L, 15000L), (0..3).map { recoveryDelay(failure, it) })
            assertNull(recoveryDelay(failure, 4))
        }
        assertEquals(PlaybackFailure.Network, playbackFailure(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT, null))
    }

    @Test fun distinguishesRenewalFromPermissionAndTrackFailures() {
        val code = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        assertEquals(PlaybackFailure.Expired, playbackFailure(code, 401))
        assertEquals(400L, recoveryDelay(PlaybackFailure.Expired, 0))
        assertNull(recoveryDelay(PlaybackFailure.Expired, 3))
        assertEquals(PlaybackFailure.Denied, playbackFailure(code, 403))
        assertNull(recoveryDelay(PlaybackFailure.Denied, 0))
        assertEquals(PlaybackFailure.Track, playbackFailure(code, 404))
        assertNull(recoveryDelay(PlaybackFailure.Track, 0))
    }
}
