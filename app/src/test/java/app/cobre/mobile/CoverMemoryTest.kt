package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverMemoryTest {
    @Test fun `solta capas conforme o aviso do Android`() {
        val max = 20 * 1024 * 1024
        assertNull(coverBytesToKeep(5, max)) // RUNNING_MODERATE
        assertEquals(max / 2, coverBytesToKeep(10, max)) // RUNNING_LOW
        assertEquals(max / 4, coverBytesToKeep(20, max)) // UI_HIDDEN
        assertEquals(0, coverBytesToKeep(40, max)) // BACKGROUND
        assertEquals(0, coverBytesToKeep(80, max)) // COMPLETE
    }
}
