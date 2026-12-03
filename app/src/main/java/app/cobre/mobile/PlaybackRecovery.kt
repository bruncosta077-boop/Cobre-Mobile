package app.cobre.mobile

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource

internal enum class PlaybackFailure(val wireCode: String, val message: String) {
    Network("network", "Conexão com o computador interrompida."),
    Expired("authorization", "O acesso ao computador precisa ser renovado."),
    Denied("authorization", "Verifique a autorização deste aparelho no Desktop."),
    Service("desktop_service", "O serviço de áudio do computador está indisponível."),
    Track("track", "Não foi possível reproduzir esta faixa."),
}

internal fun playbackFailure(error: PlaybackException): PlaybackFailure = playbackFailure(
    error.errorCode,
    generateSequence(error.cause) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
        .firstOrNull()?.responseCode,
)

internal fun playbackFailure(code: Int, status: Int?): PlaybackFailure = when {
    status == 401 -> PlaybackFailure.Expired
    status == 403 -> PlaybackFailure.Denied
    status == 408 || status == 429 || status != null && status in 500..599 -> PlaybackFailure.Service
    status != null -> PlaybackFailure.Track
    code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
        code == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
        code == PlaybackException.ERROR_CODE_TIMEOUT -> PlaybackFailure.Network
    else -> PlaybackFailure.Track
}

internal fun recoveryDelay(failure: PlaybackFailure, attempts: Int): Long? = when (failure) {
    PlaybackFailure.Network, PlaybackFailure.Service -> listOf(1_000L, 3_000L, 7_000L, 15_000L).getOrNull(attempts)
    PlaybackFailure.Expired -> listOf(400L, 2_000L, 5_000L).getOrNull(attempts)
    PlaybackFailure.Denied, PlaybackFailure.Track -> null
}
