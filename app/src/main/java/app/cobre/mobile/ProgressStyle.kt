package app.cobre.mobile

/** Barra de progresso escolhida pelo usuário em Aparência ou no menu Mais do player. */
internal enum class ProgressStyle(val key: String) {
    /** Onda viva: senoide que corre enquanto toca, no estilo do Material 3 Expressive. Padrão. */
    Live("live"),
    /** Onda do áudio: energia real da faixa, como no Cobre Desktop. */
    Audio("audio");

    companion object {
        /** Valor ausente ou desconhecido (backup antigo, por exemplo) volta para a Onda viva. */
        fun fromKey(key: String?): ProgressStyle = entries.firstOrNull { it.key == key } ?: Live
    }
}
