package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogMergeTest {
    private data class Entry(val source: String, val title: Int, val id: Int)

    @Test fun sevenFilesWithFourTitlesSurviveRefresh() {
        val phone = (0 until 7).map { Entry("phone", it % 4, it) }
        assertEquals(phone, mergeCatalogSources(phone, Entry::source, Entry::title))
        val desktopCopy = phone[3].copy(source = "desktop")
        assertEquals(phone, mergeCatalogSources(phone + desktopCopy, Entry::source, Entry::title))
    }
}
