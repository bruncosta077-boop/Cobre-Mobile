package app.cobre.mobile

import org.junit.Assert.*
import org.junit.Test

class Mobile050Test {
    @Test fun sameTitleOnDifferentDiscsKeepsItsPosition() {
        val input = listOf(RepairInput(listOf("Finale"), 108_000, 2, 1), RepairInput(listOf("Finale"), 111_000, 1, 1))
        val edition = listOf(AlbumInfoTrack("1","Finale","Artist",1,1,111_000), AlbumInfoTrack("1","Finale","Artist",2,1,108_000))
        assertEquals(mapOf(0 to 1, 1 to 0), repairAssignments(input, edition))
    }

    @Test fun partialAndAmbiguousEditionsDoNotInventMatches() {
        val input = listOf(RepairInput(listOf("一番目"), 180_000, 0, 0), RepairInput(listOf("Finale"), 0, 0, 0))
        val edition = listOf(AlbumInfoTrack("1","一番目","",1,1,180_000), AlbumInfoTrack("2","Finale","",1,2),
            AlbumInfoTrack("1","Finale","",2,1))
        assertEquals(mapOf(0 to 0), repairAssignments(input, edition))
        assertEquals(1.0, titleSimilarity("Coração", "Coracao"), 0.0)
        assertTrue(titleSimilarity("東京", "大阪") < .8)
    }

    @Test fun untaggedFilesMatchByUniqueLengthButNearIdenticalLengthsNeedReview() {
        val files = listOf(RepairInput(emptyList(), 151_000, 0, 0), RepairInput(emptyList(), 227_000, 0, 0))
        val reference = listOf(
            AlbumInfoTrack("1", "First", "Band", 1, 1, 150_700),
            AlbumInfoTrack("2", "Second", "Band", 1, 2, 226_800),
            AlbumInfoTrack("3", "Bonus", "Band", 1, 3, 227_400),
        )
        assertEquals(mapOf(0 to 0), repairAssignments(files, reference))
    }

    @Test fun releaseLinkAndAlbumFolderCanSeedMissingTags() {
        val id = "35c63df8-a58f-4b97-9e2f-2b8a3085c239"
        assertEquals(id, musicBrainzReleaseId("https://musicbrainz.org/release/$id/"))
        assertEquals(id, musicBrainzReleaseId(id.uppercase()))
        assertNull(musicBrainzReleaseId("https://example.test/release/$id"))
        assertNull(musicBrainzReleaseId("https://musicbrainz.org/recording/$id"))
        assertEquals("Example Album", repairFolderAlbum("primary:Music/Band/Example Album/Disc 02"))
        assertNull(repairFolderAlbum("primary:Downloads/"))
    }

    @Test fun rangesMustStartAtTheRequestedOffsetAndEndAtTotalLength() {
        assertEquals(400L, actualRangeSize("bytes 100-399/400", 100))
        assertEquals(-1L, actualRangeSize("bytes 101-399/400", 100))
        assertEquals(-1L, actualRangeSize("bytes 100-300/400", 100))
    }

    @Test fun stableIdsScopeAZeroIndexToItsHost() {
        assertEquals("desktop:first:0", desktopTrackKey("first", 0))
        assertNotEquals(desktopTrackKey("first", 0), desktopTrackKey("second", 0))
        assertNotEquals(desktopTrackKey("first", 0), desktopTrackKey("first", 1))
    }

    @Test fun decodeProgressAcceptsFfmpegElapsedTime() {
        assertEquals(62_340L, convertedTime("size=100KiB time=00:01:02.34 speed=2x"))
        assertNull(convertedTime("time=N/A"))
    }
}
