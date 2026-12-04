package app.cobre.mobile

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupShelfScopeTest {
    @Test
    fun previewScopeChangesWithPermissionsAndDesktopAccess() {
        val scope = StartupShelfScope(true, "content://test/music", "http://192.168.1.9:8787",
            "desktop-one", "grant-one", "http://192.168.1.9:8080", "listener@example.com", AlbumOrder.Artist)
        val fingerprint = scope.fingerprint()
        assertArrayEquals(fingerprint, scope.copy().fingerprint())
        listOf(
            scope.copy(audioAllowed = false),
            scope.copy(folder = "content://test/another-folder"),
            scope.copy(desktopAddress = "http://192.168.1.8:8787"),
            scope.copy(host = "desktop-two"),
            scope.copy(grant = "grant-two"),
            scope.copy(server = "http://192.168.1.8:8080"),
            scope.copy(email = "another@example.com"),
            scope.copy(order = AlbumOrder.Release),
        ).forEach { assertFalse(fingerprint.contentEquals(it.fingerprint())) }
        assertTrue(scope.paired)
        assertFalse(scope.copy(grant = null).paired)
        assertFalse(scope.copy(email = "").paired)
    }
}
