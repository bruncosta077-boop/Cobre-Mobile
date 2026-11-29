package app.cobre.mobile

/** Categorias de Configurações, na ordem das Preferências do Cobre Desktop. */
internal enum class SettingsCategory(val title: String, val summary: String) {
    Library("Biblioteca", "Pasta de músicas · downloads offline"),
    Appearance("Aparência", "Cores, vinil, barra de progresso"),
    Sound("Som", "Volume, saídas, equalizador e efeitos"),
    Connections("Conexões", "Cobre ID, Desktop, TV e VPN"),
    Backup("Backup", "Exportar e importar ajustes"),
    App("Aplicativo", "Versão e atualizações"),
}

/** 0 = "Geral", 1 = "Conta e aparelhos". */
internal val SettingsCategory.group: Int
    get() = when (this) {
        SettingsCategory.Library, SettingsCategory.Appearance, SettingsCategory.Sound -> 0
        else -> 1
    }
