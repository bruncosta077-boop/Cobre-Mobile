package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistFileTest {
    private fun song(path: String, title: String, artist: String = "Banda", seconds: Int = 200, phone: Boolean = true, song: String = "$artist|$title") =
        PlaylistCandidate(path, title, artist, seconds, if (phone) 0 else 2, song)

    @Test fun `exporta e importa sem perder a ordem nem as repetidas`() {
        val library = listOf(song("/storage/emulated/0/Music/A/Disco/01 Ação.flac", "Ação"), song("/storage/emulated/0/Music/A/Disco/02 Órgão.mp3", "Órgão"))
        val text = PlaylistFile.format("Minha lista", listOf(library[1], library[0], library[1]))
        val parsed = PlaylistFile.parse(text)
        assertEquals("Minha lista", parsed.name)
        assertEquals(listOf(1, 0, 1), PlaylistFile.match(parsed.entries, library).map { it.index })
    }

    @Test fun `playlist do Windows acha as musicas no celular`() {
        val text = "\uFEFF#EXTM3U\r\n#PLAYLIST:PC\r\n#EXTINF:200,Banda - Um\r\nD:\\Musicas\\Banda\\Disco\\01 Um.flac\r\n#EXTINF:181,Outra - Dois\r\n..\\x\\dois.mp3\r\n"
        val library = listOf(song("/storage/emulated/0/Music/Disco/01 Um.flac", "Um"), song("/s/Z/z.mp3", "Dois", "Outra", 180))
        assertEquals(listOf(0, 1), PlaylistFile.match(PlaylistFile.parse(text).entries, library).map { it.index })
    }

    @Test fun `na duvida nao escolhe`() {
        val library = listOf(song("/a/Ao vivo/um.mp3", "Um", song = "x"), song("/a/Estudio/um.mp3", "Um", song = "y"))
        val entries = PlaylistFile.parse("#EXTINF:200,Banda - Um\n/outro/um.mp3\n#EXTINF:10,Banda - Um\nzzz.mp3\n").entries
        assertEquals(listOf(PlaylistMatch.Ambiguous, PlaylistMatch.Missing), PlaylistFile.match(entries, library).map { it.result })
        val precise = PlaylistFile.parse("#EXTINF:200,Banda - Um\nD:\\m\\Estudio\\um.mp3\n").entries
        assertEquals(1, PlaylistFile.match(precise, library).single().index)
    }

    @Test fun `mesma musica no celular e no computador usa a do celular`() {
        val library = listOf(song("Banda/Disco/Um", "Um", phone = false), song("/a/Disco/um.mp3", "Um"))
        assertEquals(1, PlaylistFile.match(PlaylistFile.parse("#EXTINF:200,Banda - Um\nX:\\q\\w.mp3").entries, library).single().index)
    }

    @Test fun `mesmo nome de arquivo com outra musica nao vale`() {
        val library = listOf(song("/a/Outro/01.mp3", "Nada a ver"))
        assertNull(PlaylistFile.match(PlaylistFile.parse("#EXTINF:200,Banda - Um\nC:\\Disco\\01.mp3").entries, library).single().index)
    }

    @Test fun `le arquivos antigos, enderecos e linhas estranhas`() {
        assertEquals("Canção.mp3", PlaylistFile.parse(PlaylistFile.decode("Canção.mp3".toByteArray(charset("windows-1252")))).entries.single().path)
        assertEquals("C:/Minha pasta/a+b.mp3", PlaylistFile.parse("file:///C:/Minha%20pasta/a+b.mp3").entries.single().path)
        assertEquals("/sdcard/a b.mp3", PlaylistFile.parse("file:///sdcard/a%20b.mp3").entries.single().path)
        assertTrue(PlaylistFile.parse("#EXTM3U\n\n#EXTINF:abc\n#comentario").entries.isEmpty())
        val hash = song("#1/faixa.mp3", "F")
        assertEquals(0, PlaylistFile.match(PlaylistFile.parse(PlaylistFile.format("x", listOf(hash))).entries, listOf(hash)).single().index)
    }

    @Test fun `nome livre respeita o limite`() {
        assertEquals("Viagem", PlaylistFile.freeName(" Viagem ", emptyList()))
        assertEquals("Viagem (3)", PlaylistFile.freeName("Viagem", listOf("viagem", "VIAGEM (2)")))
        val long = "a".repeat(80)
        assertEquals(60, PlaylistFile.freeName(long, listOf("a".repeat(60))).length)
        assertEquals("Playlist importada", PlaylistFile.freeName("\n", emptyList()))
    }
}
