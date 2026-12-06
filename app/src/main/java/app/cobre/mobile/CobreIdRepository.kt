package app.cobre.mobile

import android.content.Context
import android.content.Intent
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URI
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Client for the currently implemented Cobre Server account, presence and device endpoints. */
data class DesktopAccessRequest(val requestId: String, val expiresInSeconds: Int)

class CobreIdRepository(context: Context) {
    private val appContext = context.applicationContext
    private val legacyPrefs = appContext.getSharedPreferences("cobre-id", Context.MODE_PRIVATE)
    private val prefs = appContext.getSharedPreferences("cobre-id-settings", Context.MODE_PRIVATE)
    private val secretPrefs = appContext.getSharedPreferences("cobre-id-secrets", Context.MODE_PRIVATE)
    private var accessToken: String? = null

    init {
        // Migrate the old mixed file, then keep settings and the encrypted token in separate files.
        val legacyEmail = legacyPrefs.getString("email", null)
        val legacyServer = legacyPrefs.getString("server_url", null)
        val legacyToken = legacyPrefs.getString("refresh_token", null)
        if (legacyEmail != null || legacyServer != null || !legacyToken.isNullOrBlank()) {
            val settingsEditor = prefs.edit()
            if (!prefs.contains("email") && legacyEmail != null) settingsEditor.putString("email", legacyEmail)
            if (!prefs.contains("server_url") && legacyServer != null) settingsEditor.putString("server_url", legacyServer)
            val settingsMoved = settingsEditor.commit()
            val tokenMoved = legacyToken.isNullOrBlank() || !secretPrefs.getString("refresh_token", null).isNullOrBlank() ||
                runCatching { saveRefreshToken(legacyToken); true }.getOrDefault(false)
            if (settingsMoved && tokenMoved) legacyPrefs.edit().clear().commit()
        }
    }

    val serverUrl: String get() = prefs.getString("server_url", "").orEmpty()
    val savedEmail: String get() = prefs.getString("email", "").orEmpty()
    val hasSavedSession: Boolean get() = !readRefreshToken().isNullOrBlank()

    internal suspend fun exchangeCollection(host: String, grant: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        check(hasSavedSession && desktopHostId() == host && desktopGrantId() == grant) { "Conecte a biblioteca à Conta Cobre." }
        requestBlocking("/v1/collection", "POST", body.put("hostId", host).put("grantId", grant))
    }

    internal suspend fun exchangeLibraryEdits(host: String, grant: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        check(hasSavedSession && desktopHostId() == host && desktopGrantId() == grant) { "Conecte a biblioteca à Conta Cobre." }
        try {
            requestBlocking("/v1/library-edits", "POST", body.put("hostId", host).put("grantId", grant))
        } catch (error: CobreIdException) {
            if (error.statusCode == 404) throw CobreIdException("Atualize o Cobre Server para compartilhar correções.")
            throw error
        }
    }

    fun saveServerUrl(value: String) {
        prefs.edit().putString("server_url", normalizeUrl(value)).apply()
    }

    fun validateServerUrl(value: String): String = normalizeUrl(value)

    fun restoreNonSecretSettings(server: String, email: String): Boolean {
        val normalizedServer = normalizeUrl(server)
        val normalizedEmail = email.trim()
        require(normalizedEmail.isEmpty() || (normalizedEmail.length <= 254 && normalizedEmail.contains('@') && normalizedEmail.none(Char::isISOControl))) {
            "O e-mail do backup não é válido."
        }
        val identityChanged = runCatching { normalizeUrl(serverUrl) }.getOrDefault("") != normalizedServer ||
            savedEmail.trim().lowercase() != normalizedEmail.lowercase()
        if (identityChanged) {
            appContext.stopService(Intent(appContext, MobileLibraryService::class.java))
            accessToken = null
            check(secretPrefs.edit().clear().commit()) { "Não foi possível encerrar a sessão anterior com segurança." }
        }
        check(prefs.edit().putString("server_url", normalizedServer).putString("email", normalizedEmail).commit()) {
            "Não foi possível restaurar as preferências de conta."
        }
        return identityChanged
    }

    suspend fun checkServer(): Boolean = withContext(Dispatchers.IO) {
        requestBlocking("/health", "GET", null, authorize = false).optBoolean("ok")
    }

    suspend fun login(server: String, email: String, password: String, createAccount: Boolean, rememberPassword: Boolean): Boolean = withContext(Dispatchers.IO) {
        val endpoint = normalizeUrl(server)
        val device = JSONObject().put("name", android.os.Build.MODEL ?: "Android").put("type", "mobile")
        val body = JSONObject().put("email", email.trim()).put("password", password).put("device", device)
        val response = requestBlocking(if (createAccount) "/v1/register" else "/v1/login", "POST", body,
            authorize = false, requestOrigin = endpoint)
        synchronized(SESSION_REFRESH_LOCK) {
            if (normalizeUrl(serverUrl) != endpoint || !savedEmail.equals(email.trim(), ignoreCase = true)) clearDesktopGrant()
            acceptSession(response)
            prefs.edit().putString("server_url", endpoint).putString("email", email.trim()).apply()
        }
        runCatching {
            if (rememberPassword) {
                val saved = JSONObject().put("server", endpoint.lowercase()).put("email", email.trim().lowercase())
                    .put("password", password)
                saveSecret("remembered_login", saved.toString())
            } else removeRememberedLogin()
        }.isSuccess
    }

    internal suspend fun savedLoginEmail(server: String): String? = withContext(Dispatchers.IO) {
        rememberedLogin(server)?.optString("email")?.takeIf(String::isNotBlank)
    }

    internal suspend fun savedLoginPassword(server: String, email: String): String? = withContext(Dispatchers.IO) {
        rememberedLogin(server)?.takeIf { it.optString("email") == email.trim().lowercase() }
            ?.optString("password")?.takeIf(String::isNotBlank)
    }

    internal suspend fun forgetSavedLogin() = withContext(Dispatchers.IO) { removeRememberedLogin() }

    private fun rememberedLogin(server: String): JSONObject? = runCatching {
        val origin = normalizeUrl(server).lowercase()
        if (origin.isBlank()) return null
        val json = readSecret("remembered_login")?.let(::JSONObject) ?: return null
        json.takeIf { it.optString("server") == origin }
    }.getOrNull()

    private fun removeRememberedLogin() {
        check(secretPrefs.edit().remove("remembered_login").commit()) { "Não foi possível esquecer a senha salva." }
    }

    suspend fun restoreSession() = withContext(Dispatchers.IO) { refreshBlocking() }

    internal suspend fun advertiseMobileLibrary(origin: String, email: String, data: JSONObject) = withContext(Dispatchers.IO) {
        check(origin == serverUrl && email.equals(savedEmail, true) && hasSavedSession) { "A conta Cobre ID ativa mudou." }
        try {
            requestBlocking("/v1/mobile-library", "PUT", data, requestOrigin = origin)
        } catch (error: CobreIdException) {
            if (data.has("targetId") && error.statusCode in listOf(403, 404)) {
                throw CobreIdException("Confira se a TV está vinculada e use o Cobre Server 1.15.0 ou superior.", error.statusCode)
            }
            if (error.statusCode == 404) throw CobreIdException("Atualize o Cobre Server para usar a biblioteca do celular.", 404)
            throw error
        }
    }

    internal suspend fun withdrawMobileLibrary(origin: String, email: String, instance: String) = withContext(Dispatchers.IO) {
        if (origin == serverUrl && email.equals(savedEmail, true) && hasSavedSession) {
            requestBlocking("/v1/mobile-library/stop", "POST", JSONObject().put("instance", instance), requestOrigin = origin)
        }
    }

    suspend fun loadDevices(): List<CobreDevice> = withContext(Dispatchers.IO) {
        val result = requestBlocking("/v1/devices", "GET", null)
        val list: JSONArray = result.optJSONArray("devices") ?: JSONArray()
        (0 until list.length()).mapNotNull { i ->
            val item = list.optJSONObject(i) ?: return@mapNotNull null
            CobreDevice(
                id = item.optString("id"),
                name = item.optString("name", "Dispositivo"),
                type = item.optString("type", ""),
                online = item.optBoolean("online"),
                current = item.optBoolean("current"),
                lastSeen = if (item.isNull("lastSeen")) 0L else item.optLong("lastSeen"),
                nowPlaying = item.optJSONObject("meta")?.optJSONObject("nowPlaying")?.let { track ->
                    if (!item.optBoolean("online") || track.optString("title").isBlank()) null
                    else listOf(track.optString("title"), track.optString("artist")).filter(String::isNotBlank).joinToString(" · ") +
                        if (track.optBoolean("playing")) " · Tocando" else " · Pausado"
                },
            )
        }
    }

    suspend fun requestDesktopAccess(hostDeviceId: String): DesktopAccessRequest = withContext(Dispatchers.IO) {
        val result = requestBlocking(
            "/v1/hosts/${hostDeviceId}/access-requests", "POST",
            JSONObject().put("scopes", JSONArray(listOf("library.read", "playback.read", "playback.control", "stream"))),
        )
        DesktopAccessRequest(result.getString("requestId"), result.optInt("expiresIn", 90).coerceIn(15, 600))
    }

    /** Polls a request once; the host must approve it in Desktop before a grant is issued. */
    suspend fun pollDesktopAccess(hostDeviceId: String, requestId: String): DesktopAccessStatus = withContext(Dispatchers.IO) {
        val result = requestBlocking("/v1/hosts/$hostDeviceId/access-requests/$requestId", "GET", null)
        if (result.optString("status") == "pending") return@withContext DesktopAccessStatus.Pending
        if (result.optString("status") != "redeemed") throw CobreIdException("O Desktop retornou um estado de autorização desconhecido.")
        val grantId = result.getString("grantId")
        val token = result.getString("grantToken")
        val tokenExpiresAt = result.optLong("expiresAt")
        val consentExpiresAt = result.optLong("consentExpiresAt")
        storeDesktopGrant(hostDeviceId, grantId, token, tokenExpiresAt, consentExpiresAt)
        DesktopAccessStatus.Approved(grantId, token, tokenExpiresAt, consentExpiresAt)
    }

    internal suspend fun awaitDesktopAccess(hostId: String, request: DesktopAccessRequest, onWaiting: (Boolean) -> Unit) {
        val deadline = android.os.SystemClock.elapsedRealtime() + request.expiresInSeconds * 1_000L
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            kotlinx.coroutines.delay(2_000L)
            try {
                when (pollDesktopAccess(hostId, request.requestId)) {
                    is DesktopAccessStatus.Approved -> return
                    DesktopAccessStatus.Pending -> onWaiting(false)
                }
            } catch (failure: CobreIdException) {
                if (failure.statusCode != 0 && (failure.statusCode ?: -1) !in 500..599) throw failure
                onWaiting(true)
            }
        }
        throw CobreIdException("O pedido expirou. Gere um novo pedido de acesso.")
    }

    suspend fun refreshDesktopGrant(): DesktopAccessStatus.Approved = withContext(Dispatchers.IO) {
        val host = secretPrefs.getString("desktop_host_id", null) ?: throw CobreIdException("Solicite novamente o acesso ao computador.")
        val grant = secretPrefs.getString("desktop_grant_id", null) ?: throw CobreIdException("Solicite novamente o acesso ao computador.")
        val result = requestBlocking("/v1/hosts/$host/access-grants/$grant/refresh", "POST", JSONObject())
        val token = result.getString("grantToken")
        val tokenExpiresAt = result.optLong("expiresAt")
        val consentExpiresAt = result.optLong("consentExpiresAt")
        if (desktopHostId() != host || desktopGrantId() != grant) {
            throw CobreIdException("O computador vinculado mudou durante a renovação.")
        }
        storeDesktopGrant(host, grant, token, tokenExpiresAt, consentExpiresAt)
        DesktopAccessStatus.Approved(grant, token, tokenExpiresAt, consentExpiresAt)
    }

    suspend fun revokeDesktopGrant() = withContext(Dispatchers.IO) {
        val host = secretPrefs.getString("desktop_host_id", null)
        val grant = secretPrefs.getString("desktop_grant_id", null)
        if (!host.isNullOrBlank() && !grant.isNullOrBlank()) {
            requestBlocking("/v1/hosts/$host/access-grants/$grant", "DELETE", null)
        }
        clearDesktopGrant()
    }

    fun currentDesktopGrantToken(): String? = readSecret("desktop_grant_token")
    fun desktopGrantId(): String? = secretPrefs.getString("desktop_grant_id", null)
    fun desktopHostId(): String? = secretPrefs.getString("desktop_host_id", null)
    fun desktopConsentExpiresAt(): Long = secretPrefs.getLong("desktop_grant_expires_at", 0L)
    fun desktopTokenExpiresAt(): Long = secretPrefs.getLong("desktop_token_expires_at", 0L)

    suspend fun ensureDesktopGrantToken(): String = withContext(Dispatchers.IO) {
        if (desktopGrantId() == null) throw CobreIdException("Peça acesso ao computador pelo QR e aprove o pedido no Desktop.")
        val token = currentDesktopGrantToken()
        if (token.isNullOrBlank() || desktopTokenExpiresAt() <= System.currentTimeMillis() + 60_000L) {
            refreshDesktopGrant().token
        } else token
    }

    suspend fun sendDesktopCommand(origin: String, action: String, value: Double? = null) = withContext(Dispatchers.IO) {
        if (desktopGrantId() == null) throw CobreIdException("Autorize primeiro este celular na aba Cobre ID.")
        val body = JSONObject().put("action", action)
        if (value != null) {
            if (!value.isFinite()) throw CobreIdException("Valor de controle inválido.")
            if (action == "volume") body.put("value", value.coerceIn(0.0, 100.0))
            if (action == "seek") body.put("positionSeconds", value.coerceAtLeast(0.0))
            if (action == "play") body.put("trackId", value.toInt())
        }
        desktopHttpWithGrantRefresh(origin, "/v1/commands", "POST", body)
    }

    internal suspend fun exchangeConnectPlayback(body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        requestBlocking("/v1/connect/receiver", "POST", body)
    }

    internal suspend fun connectDevices(): List<ConnectDevice> = withContext(Dispatchers.IO) {
        parseConnectDevices(requestBlocking("/v1/devices", "GET", null))
    }

    internal suspend fun controlTv(device: String, action: String) = withContext(Dispatchers.IO) {
        requestBlocking("/v1/connect/command", "POST", JSONObject().put("deviceId", device).put("action", action))
        Unit
    }

    internal suspend fun sendHandoff(from: String, to: String): String = withContext(Dispatchers.IO) {
        requestBlocking("/v1/connect/handoff", "POST", JSONObject().put("from", from).put("to", to)).getString("id")
    }

    suspend fun readDesktopNowPlaying(origin: String): JSONObject = withContext(Dispatchers.IO) {
        if (desktopGrantId() == null) throw CobreIdException("Autorize primeiro este celular na aba Cobre ID.")
        desktopHttpWithGrantRefresh(origin, "/v1/now-playing", "GET", null)
    }

    private suspend fun desktopHttpWithGrantRefresh(origin: String, path: String, method: String, body: JSONObject?): JSONObject {
        ensureDesktopGrantToken()
        return try {
            desktopHttpBlocking(origin, path, method, body)
        } catch (error: CobreIdException) {
            if (error.statusCode != 401) throw error
            refreshDesktopGrant()
            desktopHttpBlocking(origin, path, method, body)
        }
    }

    private fun desktopHttpBlocking(origin: String, path: String, method: String, body: JSONObject?): JSONObject {
        val base = normalizeDesktopOrigin(origin)
        val token = currentDesktopGrantToken() ?: throw CobreIdException("A permissão do Desktop expirou. Peça acesso novamente.")
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = method
            connectTimeout = 5_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            setRequestProperty("Authorization", "Bearer $token")
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json; charset=utf-8") }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status=connection.responseCode
            val stream=if(status in 200..299)connection.inputStream else connection.errorStream
            val raw=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}.orEmpty()
            val result=if(raw.isBlank())JSONObject()else JSONObject(raw)
            if(status !in 200..299)throw CobreIdException(when(status){401->"Token do Desktop expirado. Tente novamente.";403->"Esta autorização não permite esse controle.";else->result.optString("message").ifBlank{"Desktop respondeu HTTP $status."}},status)
            return result
        } finally { connection.disconnect() }
    }

    private fun normalizeDesktopOrigin(raw: String): String {
        val uri=runCatching{URI(raw.trim())}.getOrElse{throw CobreIdException("Endereço do Desktop inválido.")}
        val host=uri.host?.lowercase().orEmpty()
        val legacyKeyOnly=uri.rawQuery?.let{it.startsWith("k=")&&it.substringAfter("k=").matches(Regex("[A-Fa-f0-9]{18,128}"))}?:true
        if(uri.scheme!="http"||uri.userInfo!=null||!legacyKeyOnly||uri.fragment!=null||uri.path.orEmpty().isNotBlank()&&uri.path!="/"||!DesktopEndpoint.isAllowedHost(host))
            throw CobreIdException("Informe o endereço HTTP local ou Tailscale do Desktop, sem chave ou caminho.")
        return "http://$host${if(uri.port>=0)":${uri.port}" else ""}"
    }

    fun clearDesktopGrant() {
        secretPrefs.edit().remove("desktop_host_id").remove("desktop_grant_id").remove("desktop_grant_expires_at")
            .remove("desktop_token_expires_at").remove("desktop_grant_token").apply()
    }

    suspend fun authorizeTv(userCode: String): CobreDevice = withContext(Dispatchers.IO) {
        val normalized = userCode.trim().uppercase()
        if (!normalized.matches(Regex("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}"))) {
            throw CobreIdException("Digite o código de 8 caracteres mostrado na TV.")
        }
        val response = requestBlocking(
            "/v1/device/authorize", "POST",
            JSONObject().put("userCode", normalized).put("approve", true),
        )
        val device = response.optJSONObject("device") ?: throw CobreIdException("O servidor não confirmou o dispositivo autorizado.")
        CobreDevice(
            id = device.optString("id"), name = device.optString("name", "Cobre TV"),
            type = device.optString("type", "tv"), online = false, current = false, lastSeen = 0L,
        )
    }

    suspend fun sendPresence(
        catalogResponseMs: Long? = null,
        streamLatencyMs: Long? = null,
        streamBytesPerSecond: Long? = null,
        streamAgeMs: Long? = null,
        title: String = "",
        artist: String = "",
        album: String = "",
        playing: Boolean = false,
        positionSeconds: Long = 0L,
        durationSeconds: Long = 0L,
    ) = withContext(Dispatchers.IO) {
        val meta = JSONObject().put("platform", "Android").put("appVersion", BuildConfig.VERSION_NAME)
        if (title.isNotBlank() && artist.isNotBlank()) {
            meta.put("nowPlaying", JSONObject()
                .put("title", title.take(160)).put("artist", artist.take(160)).put("album", album.take(160))
                .put("playing", playing).put("positionSeconds", positionSeconds.coerceIn(0L, 86_400L))
                .put("durationSeconds", durationSeconds.coerceIn(0L, 86_400L)))
        }
        catalogResponseMs?.takeIf { it in 0..120_000 }?.let { meta.put("catalogResponseMs", it) }
        streamLatencyMs?.takeIf { it in 0..120_000 }?.let { meta.put("streamLatencyMs", it) }
        streamBytesPerSecond?.takeIf { it in 0..1_000_000_000 }?.let { meta.put("streamBytesPerSecond", it) }
        streamAgeMs?.takeIf { it in 0..120_000 }?.let { meta.put("streamAgeMs", it) }
        requestBlocking(
            "/v1/presence", "POST",
            JSONObject().put("meta", meta),
        )
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        appContext.stopService(Intent(appContext, MobileLibraryService::class.java))
        try { requestBlocking("/v1/logout", "POST", JSONObject()) } finally {
            accessToken = null
            secretPrefs.edit().remove("refresh_token").apply()
            prefs.edit().remove("email").apply()
            clearDesktopGrant()
        }
    }

    suspend fun deleteAccount(password: String) = withContext(Dispatchers.IO) {
        require(password.isNotBlank()) { "Digite sua senha para confirmar a exclusão." }
        requestBlocking("/v1/account/deletion", "POST", JSONObject().put("password", password))
        appContext.stopService(Intent(appContext, MobileLibraryService::class.java))
        accessToken = null
        clearDesktopGrant() // Notifies PlaybackService to remove its in-memory Authorization header.
        secretPrefs.edit().clear().commit()
        prefs.edit().remove("email").commit()
    }

    private fun acceptSession(json: JSONObject) {
        accessToken = json.getString("accessToken")
        saveRefreshToken(json.getString("refreshToken"))
    }

    private fun refreshBlocking() {
        synchronized(SESSION_REFRESH_LOCK) {
            // MainActivity and PlaybackService have separate repositories but share this rotating token.
            // Read it only after taking the process-wide lock so concurrent refreshes never replay a used token.
            val refresh = readRefreshToken() ?: throw CobreIdException("Entre na sua conta Cobre ID para conectar este aparelho.")
            try {
                val result = requestBlocking("/v1/refresh", "POST", JSONObject().put("refreshToken", refresh), authorize = false, allowRefresh = false)
                acceptSession(result)
            } catch (error: Exception) {
                accessToken = null
                if (error is CobreIdException && error.statusCode == 401) {
                    secretPrefs.edit().remove("refresh_token").apply()
                    prefs.edit().remove("email").apply()
                }
                throw error
            }
        }
    }

    private fun requestBlocking(
        path: String,
        method: String,
        body: JSONObject?,
        authorize: Boolean = true,
        allowRefresh: Boolean = true,
        requestOrigin: String? = null,
    ): JSONObject {
        val base = normalizeUrl(requestOrigin ?: serverUrl)
        if (base.isBlank()) throw CobreIdException("Informe o endereço do Cobre Server.")
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false // Nunca encaminha senha ou token para outro host por redirecionamento.
            requestMethod = method
            connectTimeout = 6_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            if (authorize) accessToken?.let { setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = if (responseText.isBlank()) JSONObject() else JSONObject(responseText)
            if (status == 401 && authorize && allowRefresh && path != "/v1/refresh" && hasSavedSession) {
                refreshBlocking()
                return requestBlocking(path, method, body, authorize, allowRefresh = false, requestOrigin = requestOrigin)
            }
            if (status !in 200..299) throw CobreIdException(response.optString("message", "Falha de conexão com o servidor."), status)
            return response
        } catch (error: CobreIdException) {
            throw error
        } catch (error: Exception) {
            val message = when (error) {
                is SocketTimeoutException -> "O celular não recebeu resposta de $base. Deixe o Cobre Server aberto ou na área de notificação, confirme que os dois aparelhos estão na mesma rede Wi-Fi e confira a permissão do Firewall do Windows para a rede particular."
                is ConnectException -> "Não foi possível conectar ao Cobre Server em $base. Abra o Cobre Server no computador e confirme se o serviço está ativo."
                is UnknownHostException -> "Não encontrei o endereço do Cobre Server em $base. Confira o endereço nas configurações de conexão."
                else -> error.message?.takeIf(String::isNotBlank) ?: "Não foi possível alcançar o Cobre Server."
            }
            val interrupted = error is java.io.IOException && error !is javax.net.ssl.SSLException
            throw CobreIdException(message, if (interrupted) 0 else null)
        } finally {
            connection.disconnect()
        }
    }

    private fun saveRefreshToken(token: String) = saveSecret("refresh_token", token)

    private fun storeDesktopGrant(host: String, grant: String, token: String, expiresAt: Long, consentExpiresAt: Long) {
        if (grant.isBlank() || token.isBlank() || expiresAt <= System.currentTimeMillis()) {
            throw CobreIdException("O Cobre Server retornou uma autorização do computador inválida.")
        }
        check(secretPrefs.edit().putString("desktop_host_id", host).putString("desktop_grant_id", grant)
            .putLong("desktop_grant_expires_at", consentExpiresAt).putLong("desktop_token_expires_at", expiresAt)
            .putString("desktop_grant_token", encryptedSecret(token)).commit()) {
            "Não foi possível guardar a autorização do computador."
        }
    }

    private fun saveSecret(name: String, token: String) {
        check(secretPrefs.edit().putString(name, encryptedSecret(token)).commit()) {
            "Não foi possível guardar a sessão Cobre ID."
        }
    }

    private fun encryptedSecret(token: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun readRefreshToken(): String? = readSecret("refresh_token")

    private fun readSecret(name: String): String? = runCatching {
        val stored = secretPrefs.getString(name, null) ?: return null
        val packed = Base64.decode(stored, Base64.NO_WRAP)
        val iv = packed.copyOfRange(0, 12)
        val payload = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(payload), Charsets.UTF_8)
    }.getOrNull()

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "cobre_id_refresh_v1"
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        private val SESSION_REFRESH_LOCK = Any()
    }

    private fun normalizeUrl(raw: String): String {
        val value = raw.trim().trimEnd('/')
        if (value.isBlank()) return ""
        val uri = runCatching { URI(value) }.getOrElse { throw CobreIdException("Endereço do servidor inválido.") }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (scheme !in setOf("https", "http") || host.isNullOrBlank() || uri.userInfo != null || uri.query != null || uri.fragment != null) {
            throw CobreIdException("Use o endereço HTTPS ou o endereço local/VPN do Cobre Server.")
        }
        if (scheme == "http" && !DesktopEndpoint.isAllowedHost(host)) {
            throw CobreIdException("Por segurança, HTTP só é aceito na rede local ou em uma VPN Tailscale. Não use um endereço público.")
        }
        return value
    }

}

data class CobreDevice(
    val id: String,
    val name: String,
    val type: String,
    val online: Boolean,
    val current: Boolean,
    val lastSeen: Long,
    val nowPlaying: String? = null,
)

class CobreIdException(message: String, val statusCode: Int? = null) : Exception(message)

sealed interface DesktopAccessStatus {
    data object Pending : DesktopAccessStatus
    data class Approved(val grantId: String, val token: String, val tokenExpiresAt: Long, val consentExpiresAt: Long) : DesktopAccessStatus
}
