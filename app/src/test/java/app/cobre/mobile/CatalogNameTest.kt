package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogNameTest {
    @Test fun otherAlphabetsKeepDistinctKeys() {
        val names = listOf("Кино", "宇多田ヒカル", "米津玄師", "فيروز", "!!!", "아이유")
        val keys = names.map(::catalogNameKey)
        assertEquals(names.size, keys.toSet().size)
        assertTrue(keys.none(String::isEmpty))
        assertEquals(catalogNameKey("Кино"), catalogNameKey(" КИНО "))
    }

    @Test fun latinNamesKeepTheKeysAlreadySaved() {
        assertEquals("sigurros", catalogNameKey("Sigur Rós"))
        assertEquals("acdc", catalogNameKey("AC/DC"))
        assertEquals("", catalogNameKey(" "))
    }
}
