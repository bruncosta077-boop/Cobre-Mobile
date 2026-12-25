package app.cobre.mobile

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlbumReleaseDateTest {
    private fun release(artist: String, title: String, date: String) = JSONObject()
        .put("title", title)
        .put("first-release-date", date)
        .put("artist-credit", JSONArray().put(JSONObject().put("name", artist)))

    @Test fun matchesExactAlbumAndArtistWithoutUsingReissueYears() {
        val rows = JSONArray()
            .put(release("Banda Diferente", "Mesmo título", "1990"))
            .put(release("Bánda", "Outro título", "1971"))
            .put(release("Bánda", "Mesmo título", "1984-03-20"))
        assertEquals("1984-03-20", confirmedAlbumDate(rows, "Banda", "Mesmo título"))
        assertNull(confirmedAlbumDate(rows, "Outro artista", "Mesmo título"))
    }

    @Test fun ambiguousDatesStayUnconfirmed() {
        val rows = JSONArray().put(release("Banda", "Disco", "1981")).put(release("Banda", "Disco", "1999"))
        assertNull(confirmedAlbumDate(rows, "Banda", "Disco"))
        assertNull(validAlbumDate("1999-02-31"))
    }

    @Test fun discographiesUseReleaseYearsBeforeAlbumNames() {
        val a1 = Album("Artista A", "Z primeiro", 1984, emptyList())
        val a2 = Album("Artista A", "A segundo", 1990, emptyList())
        val b1 = Album("Artista B", "Outro", 1950, emptyList())
        assertEquals(listOf(a1, a2, b1), AlbumOrder.Artist.arrange(listOf(b1, a2, a1)))
        assertEquals(listOf(b1, a1, a2), AlbumOrder.Release.arrange(listOf(a2, a1, b1)))
    }

    @Test fun accentedArtistsSortAlphabeticallyLikeTheTv() {
        val names = listOf("Zeca Pagodinho", "Émerson", "caetano veloso", "Ângela Maria", "Órgão Elétrico", "Milton Nascimento")
        val albums = names.map { Album(it, "Disco", 2000, emptyList()) }
        assertEquals(
            listOf("Ângela Maria", "caetano veloso", "Émerson", "Milton Nascimento", "Órgão Elétrico", "Zeca Pagodinho"),
            AlbumOrder.Artist.arrange(albums).map { it.artist },
        )
    }

    @Test fun artistsThatDifferOnlyByAccentKeepTheirAlbumsTogether() {
        val plain = listOf(Album("Banda", "Um", 1980, emptyList()), Album("Banda", "Dois", 1990, emptyList()))
        val accented = listOf(Album("Bánda", "Três", 1985, emptyList()), Album("Bánda", "Quatro", 1995, emptyList()))
        assertEquals(plain + accented, AlbumOrder.Artist.arrange(listOf(accented[1], plain[1], accented[0], plain[0])))
    }
}
