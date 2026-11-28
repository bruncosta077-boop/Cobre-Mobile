package app.cobre.mobile

import java.net.URI
import java.net.URLDecoder

data class TvPairingPayload(val serverUrl: String, val userCode: String, val expiresAt: Long)
data class ScannedCobrePairing(val desktop: DesktopPairingQr? = null, val tv: CobreDevice? = null)

/** The QR contains only the Server origin and a short-lived one-time code, never account tokens. */
fun parseTvPairingQr(
    raw: String,
    expectedServerUrl: String,
    now: Long = System.currentTimeMillis(),
): TvPairingPayload {
    val uri = runCatching { URI(raw.trim()) }.getOrElse { throw CobreIdException("QR de conexão da TV inválido.") }
    if (uri.scheme != "cobre" || uri.host != "tv-pair" || uri.path.orEmpty().isNotEmpty()) {
        throw CobreIdException("Este QR não é de pareamento da TV.")
    }
    val values = linkedMapOf<String, String>()
    uri.rawQuery.orEmpty().split('&').forEach { part ->
        val split = part.split('=', limit = 2)
        if (split.size != 2) throw CobreIdException("Dados incompletos no QR da TV.")
        val key = split[0]
        val value = runCatching { URLDecoder.decode(split[1], "UTF-8") }
            .getOrElse { throw CobreIdException("Dados inválidos no QR da TV.") }
        if (values.put(key, value) != null) throw CobreIdException("Dados repetidos no QR da TV.")
    }
    if (values["v"] != "1") throw CobreIdException("A versão deste QR da TV não é compatível.")
    val code = values["code"].orEmpty()
    if (!code.matches(Regex("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}"))) throw CobreIdException("Código inválido no QR da TV.")
    val serverUri = runCatching { URI(values["server"].orEmpty()) }.getOrElse { throw CobreIdException("Servidor inválido no QR da TV.") }
    val scheme = serverUri.scheme?.lowercase()
    val host = serverUri.host?.lowercase()?.trimEnd('.').orEmpty()
    if (scheme !in setOf("http", "https") || host.isBlank() || serverUri.userInfo != null ||
        serverUri.rawPath.orEmpty() !in listOf("", "/") || serverUri.query != null || serverUri.fragment != null ||
        (serverUri.port != -1 && serverUri.port !in 1..65535) ||
        (scheme == "http" && !DesktopEndpoint.isAllowedHost(host))
    ) throw CobreIdException("O QR precisa apontar para o Server local ou Tailscale configurado na TV.")
    val server = "$scheme://${if (host.contains(':')) "[$host]" else host}${if (serverUri.port != -1) ":${serverUri.port}" else ""}"
    val expected = canonicalServer(expectedServerUrl)
    if (expected.isBlank() || server != expected) throw CobreIdException("Configure o Mobile no mesmo Cobre Server mostrado na TV e leia o QR novamente.")
    val expires = values["expires"]?.toLongOrNull() ?: throw CobreIdException("Validade ausente no QR da TV.")
    if (expires <= now || expires > now + 11 * 60_000L) throw CobreIdException("O QR da TV expirou. Gere outro na tela Conexões da TV.")
    return TvPairingPayload(server, code, expires)
}

private fun canonicalServer(raw: String): String = runCatching {
    val uri = URI(raw.trim().trimEnd('/'))
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return ""
    val scheme = uri.scheme?.lowercase() ?: return ""
    if (scheme !in setOf("http", "https") || uri.userInfo != null || uri.query != null || uri.fragment != null || uri.rawPath.orEmpty() !in listOf("", "/")) return ""
    if (scheme == "http" && !DesktopEndpoint.isAllowedHost(host)) return ""
    "$scheme://${if (host.contains(':')) "[$host]" else host}${if (uri.port != -1) ":${uri.port}" else ""}"
}.getOrDefault("")
