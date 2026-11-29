package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsRoleTest {
    @Test fun rolesAroundActiveLine() {
        assertEquals(LyricRole.Past, lyricRole(1, 2))
        assertEquals(LyricRole.Active, lyricRole(2, 2))
        assertEquals(LyricRole.Upcoming, lyricRole(3, 2))
    }

    @Test fun noActiveLineMeansAllUpcoming() {
        assertEquals(LyricRole.Upcoming, lyricRole(0, -1))
        assertEquals(LyricRole.Upcoming, lyricRole(5, -1))
    }
}
