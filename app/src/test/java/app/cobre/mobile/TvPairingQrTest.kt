package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TvPairingQrTest {
    private val now = 1_000_000L

    private fun qr(
        server: String = "http%3A%2F%2F100.90.80.70%3A8080",
        code: String = "ABCD-2345",
        expires: Long = now + 5 * 60_000,
        version: String = "1",
    ) = "cobre://tv-pair?v=$version&server=$server&code=$code&expires=$expires"

    @Test fun acceptsTailscaleServerAndCode() {
        val parsed = parseTvPairingQr(qr(), "http://100.90.80.70:8080", now)
        assertEquals("http://100.90.80.70:8080", parsed.serverUrl)
        assertEquals("ABCD-2345", parsed.userCode)
        assertEquals(now + 5 * 60_000, parsed.expiresAt)
    }

    @Test fun acceptsMatchingPrivateLanServer() {
        assertEquals(
            "http://192.168.15.3:8080",
            parseTvPairingQr(qr(server = "http%3A%2F%2F192.168.15.3%3A8080"), "http://192.168.15.3:8080", now).serverUrl,
        )
    }

    @Test fun rejectsWrongServerExpiredCodeInvalidVersionAndPublicHttp() {
        assertThrows(CobreIdException::class.java) { parseTvPairingQr(qr(), "http://192.168.15.3:8080", now) }
        assertThrows(CobreIdException::class.java) { parseTvPairingQr(qr(expires = now), "http://100.90.80.70:8080", now) }
        assertThrows(CobreIdException::class.java) { parseTvPairingQr(qr(version = "2"), "http://100.90.80.70:8080", now) }
        assertThrows(CobreIdException::class.java) { parseTvPairingQr(qr(server = "http%3A%2F%2F8.8.8.8%3A8080"), "http://8.8.8.8:8080", now) }
    }

    @Test fun rejectsDuplicateParameters() {
        val raw = qr() + "&code=ZXCV-2345"
        assertThrows(CobreIdException::class.java) { parseTvPairingQr(raw, "http://100.90.80.70:8080", now) }
    }
}
