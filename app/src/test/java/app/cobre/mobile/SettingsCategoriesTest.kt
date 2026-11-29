package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsCategoriesTest {
    @Test fun sixCategoriesInDesktopOrder() {
        assertEquals(listOf("Biblioteca", "Aparência", "Som", "Conexões", "Backup", "Aplicativo"), SettingsCategory.entries.map { it.title })
        assertEquals(listOf(0, 0, 0, 1, 1, 1), SettingsCategory.entries.map { it.group })
    }
}
