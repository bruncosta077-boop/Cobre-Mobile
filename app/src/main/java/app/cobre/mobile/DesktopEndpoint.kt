package app.cobre.mobile

/** Host allow-list for direct LAN or Tailscale endpoints (Desktop and Cobre ID Server). */
internal object DesktopEndpoint {
    fun isAllowedHost(rawHost: String): Boolean {
        val host = rawHost.lowercase().trimEnd('.')
        return isLocalHost(host) || isTailscaleHost(host)
    }

    fun isTailscaleHost(rawHost: String): Boolean {
        val host = rawHost.lowercase().trimEnd('.')
        val octets = host.split('.').map { it.toIntOrNull() ?: -1 }
        if (octets.size == 4 && octets.all { it in 0..255 }) {
            return octets[0] == 100 && octets[1] in 64..127
        }
        if (!host.endsWith(".ts.net")) return false
        val labels = host.split('.')
        return labels.size >= 4 && labels.all { label ->
            label.length in 1..63 && label.first().isLetterOrDigit() && label.last().isLetterOrDigit() &&
                label.all { it.isLetterOrDigit() || it == '-' }
        }
    }

    fun isTailscaleOrigin(raw: String?): Boolean {
        val host = runCatching { android.net.Uri.parse(raw?.trim().orEmpty()).host }.getOrNull() ?: return false
        return isTailscaleHost(host)
    }

    private fun isLocalHost(host: String): Boolean {
        if (host == "localhost" || host == "::1") return true
        val octets = host.split('.').map { it.toIntOrNull() ?: return false }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return false
        val (a, b) = octets
        return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || (a == 169 && b == 254)
    }
}
