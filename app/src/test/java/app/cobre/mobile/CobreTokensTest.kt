package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class CobreTokensTest {
    @Test fun onAccentPicksReadableInk() {
        assertEquals(0xFF121110.toInt(), onAccentInk(0xFFC9773F.toInt())) // cobre → carvão (regra do Desktop)
        assertEquals(0xFF121110.toInt(), onAccentInk(0xFF7EB783.toInt())) // verde claro → carvão
        assertEquals(0xFF121110.toInt(), onAccentInk(0xFFE6C14A.toInt())) // amarelo → carvão
        assertEquals(0xFFECE6DF.toInt(), onAccentInk(0xFF3B2A8C.toInt())) // roxo escuro → creme
        assertEquals(0xFFECE6DF.toInt(), onAccentInk(0xFF1E3A5F.toInt())) // azul escuro → creme
    }
}
