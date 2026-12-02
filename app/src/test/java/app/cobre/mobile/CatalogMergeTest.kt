package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogMergeTest {
    private data class Entry(val source: String, val title: Int, val id: Int)

    @Test fun completeEditionMatchesOnlyWhenDiscsAndAllSongsAgree() {
        val first = CatalogSong("Various", "The album", 1991, "Guest", "First", 1, 1, 213)
        val second = first.copy(artist = "Another Band", title = "Second", disc = 2)
        val edition = catalogAlbumSignature(listOf(first, second).map(CatalogSong::normalized))
        assertEquals(edition, catalogAlbumSignature(listOf(second, first.copy(title = " FIRST ")).map(CatalogSong::normalized)))
        assertTrue(edition != catalogAlbumSignature(listOf(first.normalized())))
        assertTrue(edition != catalogAlbumSignature(listOf(first, second.copy(seconds = 220)).map(CatalogSong::normalized)))
        assertNull(catalogAlbumSignature(listOf(first, second.copy(disc = 1))))
        assertNull(catalogAlbumSignature(listOf(first.copy(year = 0))))
    }

    @Test fun sevenFilesWithFourTitlesSurviveRefresh() {
        val phone = (0 until 7).map { Entry("phone", it % 4, it) }
        assertEquals(phone, mergeCatalogSources(phone, Entry::source, Entry::title))
        val desktopCopy = phone[3].copy(source = "desktop")
        assertEquals(phone, mergeCatalogSources(phone + desktopCopy, Entry::source, Entry::title))
    }
}
