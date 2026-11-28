package app.cobre.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopEndpointTest {
    @Test fun acceptsLocalDesktopAddresses() {
        assertTrue(DesktopEndpoint.isAllowedHost("192.168.1.20"))
        assertTrue(DesktopEndpoint.isAllowedHost("10.0.0.8"))
    }

    @Test fun acceptsTailscaleCgnatRangeOnly() {
        assertTrue(DesktopEndpoint.isAllowedHost("100.64.0.1"))
        assertTrue(DesktopEndpoint.isAllowedHost("100.127.255.254"))
        assertFalse(DesktopEndpoint.isAllowedHost("100.63.255.254"))
        assertFalse(DesktopEndpoint.isAllowedHost("100.128.0.1"))
    }

    @Test fun acceptsFullyQualifiedMagicDnsButNotArbitraryPublicDomains() {
        assertTrue(DesktopEndpoint.isAllowedHost("pc.home-tailnet.ts.net"))
        assertFalse(DesktopEndpoint.isAllowedHost("example.com"))
        assertFalse(DesktopEndpoint.isAllowedHost("ts.net"))
        assertFalse(DesktopEndpoint.isAllowedHost("pc.tailnet.ts.net.attacker.example"))
    }
}
