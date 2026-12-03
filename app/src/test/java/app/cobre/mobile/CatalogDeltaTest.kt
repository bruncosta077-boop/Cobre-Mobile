package app.cobre.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class CatalogDeltaTest {
    private data class Track(val id: Int, val title: String)

    @Test fun mergesChangesAndPreservesTheDesktopOrder() {
        val previous = listOf(Track(1, "Old"), Track(2, "Removed"), Track(3, "Kept"))
        val delta = JSONObject("""{"base":"r1","tracks":[{"id":1,"title":"Edited"},{"id":4,"title":"New"}],
            "removedTrackIds":[2],"trackOrder":[4,3,1]}""")
        val merged = applyCatalogDelta(delta, "r1", previous, Track::id, ::parse)
        assertEquals(listOf(Track(4, "New"), Track(3, "Kept"), Track(1, "Edited")), merged)
        assertSame(previous[2], merged[1])
        assertEquals(3, previous.size)
    }

    @Test fun playlistOnlyKeepsTheTrackListAndCanClearPlaylists() {
        val previous = listOf(Track(1, "Kept"))
        val original = CatalogPlaylistRows(JSONObject("""{"playlists":[{}],"playlistsLimited":true}"""))
        val delta = JSONObject("""{"base":"r1","tracks":[],"removedTrackIds":[],"playlists":[],"playlistsLimited":false}""")
        assertSame(previous, applyCatalogDelta(delta, "r1", previous, Track::id, ::parse))
        assertEquals(0, original.updatedBy(delta).rows!!.length())
        assertEquals(false, original.updatedBy(delta).limited)
    }

    @Test fun rejectsWrongBaseAndInvalidOrderWithoutMutatingTheCache() {
        val previous = listOf(Track(1, "One"), Track(2, "Two"))
        val delta = JSONObject("""{"base":"r1","tracks":[],"removedTrackIds":[],"trackOrder":[1,1]}""")
        assertThrows(IllegalArgumentException::class.java) { applyCatalogDelta(delta, "wrong", previous, Track::id, ::parse) }
        assertThrows(IllegalArgumentException::class.java) { applyCatalogDelta(delta, "r1", previous, Track::id, ::parse) }
        assertEquals(listOf(1, 2), previous.map(Track::id))
    }

    private fun parse(row: JSONObject) = Track(row.getInt("id"), row.getString("title"))
}
