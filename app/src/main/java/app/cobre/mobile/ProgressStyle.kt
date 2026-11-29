package app.cobre.mobile

/** Barra de progresso escolhida pelo usuário em Aparência ou no menu Mais do player. */
internal enum class ProgressStyle(val key: String) {
    /** Linha: trilho fino com o trecho tocado em cobre. Padrão. */
    Line("line"),
    /** Onda do áudio: energia real da faixa, como no Cobre Desktop. */
    Audio("audio");

    companion object {
        /**
         * Valor ausente ou desconhecido volta para a Linha. Inclui "live", a Onda viva da 0.49.0-rc.2,
         * que foi substituída pela Linha.
         */
        fun fromKey(key: String?): ProgressStyle = entries.firstOrNull { it.key == key } ?: Line
    }
}
