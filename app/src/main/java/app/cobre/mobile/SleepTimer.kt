package app.cobre.mobile

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Para a música depois de um tempo ou no fim da faixa. Vale só para esta sessão: não fica salvo. */
internal sealed interface SleepMode {
    data class At(val elapsedMs: Long) : SleepMode {
        fun remainingMs(now: Long = SystemClock.elapsedRealtime()) = (elapsedMs - now).coerceAtLeast(0)
    }
    data object EndOfTrack : SleepMode
}

internal object SleepTimer {
    const val FADE_MS = 20_000L
    val OPTIONS = listOf(15, 30, 45, 60, 90)
    private val mutable = MutableStateFlow<SleepMode?>(null)
    val state: StateFlow<SleepMode?> = mutable.asStateFlow()

    fun start(minutes: Int) = startMs(minutes * 60_000L)
    fun startMs(duration: Long) { mutable.value = SleepMode.At(SystemClock.elapsedRealtime() + duration) }
    fun atEndOfTrack() { mutable.value = SleepMode.EndOfTrack }
    fun cancel() { mutable.value = null }
    /** Só encerra se ainda for o mesmo pedido: a pessoa pode ter prorrogado durante o fim. */
    fun finish(mode: SleepMode) { mutable.compareAndSet(mode, null) }
}

/** Volume nos últimos segundos, até o silêncio. */
internal fun sleepFade(remainingMs: Long): Float = (remainingMs.toFloat() / SleepTimer.FADE_MS).coerceIn(0f, 1f)

internal fun sleepLabel(mode: SleepMode?, now: Long): String = when (mode) {
    null -> "Temporizador para dormir"
    SleepMode.EndOfTrack -> "Temporizador · fim da faixa"
    is SleepMode.At -> mode.remainingMs(now).let { left ->
        if (left > 60_000) "Temporizador · ${(left + 59_999) / 60_000} min" else "Temporizador · menos de 1 min"
    }
}
