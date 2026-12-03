package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryReviewTest {
    private fun track(title: String, number: Int, disc: Int = 1, duration: Long = 120_000, filename: Pair<Int, Int>? = null) =
        ReviewTrack(title, title.lowercase(), disc, number, duration, filename)

    @Test fun treatsNumberingOnEachDiscSeparatelyAndFlagsGapsOrConflictingFilenames() {
        assertFalse(numberingNeedsReview(listOf(track("One", 1), track("Two", 1, disc = 2))))
        assertTrue(numberingNeedsReview(listOf(track("One", 0), track("Two", 1))))
        assertTrue(numberingNeedsReview(listOf(track("One", 1), track("Two", 3))))
        assertTrue(numberingNeedsReview(listOf(track("One", 1, filename = 0 to 2), track("Two", 2, filename = 0 to 1))))
    }

    @Test fun copiesRequireTheSameSequenceAndComparableDurations() {
        val first = listOf(track("One", 1), track("Two", 2))
        assertTrue(duplicateTrackLists(first, listOf(track("One", 1, duration = 119_000), track("Two", 2))))
        assertFalse(duplicateTrackLists(first, listOf(track("One", 1), track("Two", 2, duration = 100_000))))
        assertFalse(duplicateTrackLists(first, listOf(track("One", 1), track("Bonus", 2))))
    }

    @Test fun suggestionsOnlyMapCompleteUnambiguousTracklists() {
        val files = listOf(track("Two", 0), track("One", 0))
        val reference = listOf(AlbumInfoTrack("1", "One", "Artista", 1, 1, 120_300),
            AlbumInfoTrack("1", "Two", "Artista", 2, 1, 120_000))
        assertEquals(mapOf("One" to (1 to 1), "Two" to (2 to 1)), confirmedReviewOrder(files, reference))
        assertNull(confirmedReviewOrder(files.take(1), reference))
        assertNull(confirmedReviewOrder(files, reference.map { it.copy(title = "One") }))
    }

    @Test fun undoRestoresMissingValuesWithoutRevertingNewerEdits() {
        val journal = listOf(
            ReviewJournalItem("a", "before", "batch"),
            ReviewJournalItem("b", null, "batch"),
            ReviewJournalItem("c", "before", "batch"),
        )
        assertEquals(journal, decodeReviewJournal(encodeReviewJournal(journal)))
        val after = mapOf("a" to "batch", "b" to "batch", "c" to "later")
        assertEquals(journal.take(2), restorableReviewItems(journal, after::get))
    }
}
