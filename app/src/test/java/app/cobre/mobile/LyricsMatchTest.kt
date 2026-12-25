package app.cobre.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMatchTest {
    private fun record(title: String = "Heroes", artist: String = "David Bowie", duration: Double = 220.0,
        plain: Any? = "texto", synced: Any? = "[00:01.00]um\n[00:02.00]dois") = JSONObject()
        .put("trackName", title).put("artistName", artist).put("albumName", "Heroes").put("duration", duration)
        .put("plainLyrics", plain ?: JSONObject.NULL).put("syncedLyrics", synced ?: JSONObject.NULL)

    private fun select(vararg rows: JSONObject) = LyricsMatch.select(rows.toList(), "David Bowie", "Héroes (2014 Remaster)", "Heroes", 220.0)

    @Test fun dropsEditionMarksButKeepsOtherRecordings() {
        for (title in listOf("Song - Remastered 2011", "Song - 2011 Remaster", "Song [Bonus Track]", "Song (feat. Someone)", "Song ft. Someone",
            "Song - Radio Edit", "Song (Deluxe Edition)")) assertEquals(title, "Song", LyricsMatch.cleanTitle(title))
        for (title in listOf("Song (Live)", "Song - Ao Vivo", "Song (Acoustic)", "Remastered")) assertEquals(title, LyricsMatch.cleanTitle(title))
    }

    @Test fun prefersSyncedStudioRecording() {
        val studio = record()
        assertSame(studio, select(record("Heroes (Live)"), record(synced = null), record(artist = "The Rolling Stones"), studio))
        assertNull(select(record("Life on Mars?"), record(artist = "The Rolling Stones")))
        assertTrue(LyricsMatch.artistSimilarity("David Bowie; Queen", "David Bowie") >= .9)
    }

    @Test fun neverUsesTimingFromAnotherLength() {
        assertEquals("um\ndois", LyricsMatch.textOf(record(duration = 245.0, plain = null), 220.0))
        assertEquals("texto", LyricsMatch.textOf(record(duration = 245.0), 220.0))
        assertTrue(LyricsMatch.isSynced(LyricsMatch.textOf(record(duration = 223.0), 220.0).orEmpty()))
        assertEquals("texto", LyricsMatch.textOf(record(synced = null), 220.0))
        assertNull(LyricsMatch.textOf(record(synced = null, plain = null), 220.0))
    }

    @Test fun parsesOffsetRepeatedMarksAndWordTiming() {
        assertEquals(listOf(1_000L to "one two", 10_000L to "chorus", 59_500L to "chorus"), LyricsMatch.parse(
            "\uFEFF[ar:X]\r\n[offset:+500]\r\n[00:10.50][01:00]chorus\r\n[00:01.5]<00:01.50>one <00:02.00>two\r\n[00:20.00]\r\n"))
        assertEquals(listOf(null to "[Refrão]", null to "linha"), LyricsMatch.parse("[Refrão]\nlinha"))
    }

    @Test fun recognizesTheSameLyrics() {
        val mine = "alpha bravo charlie\ndelta echo foxtrot"
        assertTrue(LyricsMatch.sameText(mine, "[00:01.00]Alpha, bravo charlie\n[00:02.00]Delta echo foxtrot"))
        assertFalse(LyricsMatch.sameText(mine, "[00:01.00]golf hotel india\n[00:02.00]juliet kilo lima"))
    }
}
