package app.cobre.mobile

/** Papel visual de uma linha de letra em relação à linha ativa. */
internal enum class LyricRole { Past, Active, Upcoming }

/** Sem linha ativa (active < 0) todas as linhas ficam como próximas. */
internal fun lyricRole(index: Int, active: Int): LyricRole = when {
    active < 0 || index > active -> LyricRole.Upcoming
    index == active -> LyricRole.Active
    else -> LyricRole.Past
}
