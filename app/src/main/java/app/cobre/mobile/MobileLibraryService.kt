package app.cobre.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.net.Inet4Address
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import javax.net.ssl.SSLContext

internal data class SharingState(val active: Boolean = false, val message: String = "")

internal class MobileLibraryService : Service() {
    companion object {
        const val STOP = "app.cobre.mobile.STOP_LIBRARY_SHARE"
        private const val CHANNEL = "cobre_library_share"
        private const val NOTIFICATION_ID = 820
        private const val KEY_ALIAS = "cobre_mobile_library_tls_ec"
        private val current = MutableStateFlow(SharingState())
        @Volatile private var activeInstance: String? = null
        val sharing = current.asStateFlow()
    }

    private var job: Job? = null
    private val instance = UUID.randomUUID().toString()
    @Volatile private var peer: MobileLibraryPeer? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            peer?.close()
            stopSelf()
            return START_NOT_STICKY
        }
        if (job != null) return START_NOT_STICKY
        val folder = intent?.getStringExtra("folder")
        val desktop = intent?.getStringExtra("desktop")
        if (folder.isNullOrBlank() || desktop.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val name = intent.getStringExtra("name").orEmpty()
        startForeground(NOTIFICATION_ID, notification(name), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        activeInstance = instance
        current.value = SharingState(true, "Preparando a biblioteca…")
        job = CoroutineScope(Dispatchers.IO).launch { share(Uri.parse(folder), desktop, name) }
        return START_NOT_STICKY
    }

    private suspend fun share(folder: Uri, desktop: String, name: String) {
        val repo = CobreIdRepository(this)
        val origin = repo.serverUrl
        val email = repo.savedEmail
        var attemptedPublish = false
        var message = ""
        try {
            val address = wifiAddress() ?: error("Conecte este celular ao Wi-Fi para compartilhar a biblioteca.")
            val tracks = LocalLibrary(this).load(folder)
            require(tracks.isNotEmpty()) { "Nenhuma música encontrada na pasta escolhida." }
            val (tls, cert) = tlsIdentity()
            val connection = MobileLibraryPeer(contentResolver, tls, address, tracks)
            connection.use {
                peer = connection
                val announce = JSONObject().put("instance", instance).put("desktopId", desktop)
                    .put("host", address.hostAddress).put("port", connection.port).put("cert", cert)
                val random = SecureRandom()
                var token = ByteArray(32).also(random::nextBytes).toHex()
                var beats = 0
                while (kotlin.coroutines.coroutineContext.isActive) {
                    check(wifiAddress() == address) { "A rede Wi-Fi mudou. Ative o compartilhamento novamente." }
                    if (beats % 30 == 0 && beats != 0) token = ByteArray(32).also(random::nextBytes).toHex()
                    attemptedPublish = true
                    repo.advertiseMobileLibrary(origin, email, announce.put("token", token))
                    if (!kotlin.coroutines.coroutineContext.isActive) break
                    connection.authorize(token)
                    val total = if (tracks.size == 1) "1 faixa disponível" else "${tracks.size} faixas disponíveis"
                    if (activeInstance == instance) current.value = SharingState(true, "$total para $name.")
                    beats++
                    delay(15_000)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            message = failure.message ?: "Não foi possível compartilhar esta biblioteca."
        } finally {
            peer = null
            withContext(NonCancellable) {
                withContext(Dispatchers.Main) {
                    if (activeInstance == instance) current.value = SharingState(message = message)
                    stopSelf()
                }
                if (attemptedPublish) runCatching { repo.withdrawMobileLibrary(origin, email, instance) }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun wifiAddress(): Inet4Address? {
        val manager = getSystemService(ConnectivityManager::class.java)
        return manager.allNetworks.asSequence()
            .filter { manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
            .flatMap { manager.getLinkProperties(it)?.linkAddresses.orEmpty().asSequence() }
            .mapNotNull { it.address as? Inet4Address }
            .firstOrNull { it.isSiteLocalAddress }
    }

    private fun tlsIdentity(): Pair<SSLContext, String> {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(KEY_ALIAS)) {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                initialize(KeyGenParameterSpec.Builder(
                    KEY_ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
                ).setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256)
                    .setCertificateSubject(javax.security.auth.x500.X500Principal("CN=Cobre Mobile"))
                    .build())
                generateKeyPair()
            }
        }
        val key = store.getKey(KEY_ALIAS, null) as java.security.PrivateKey
        val cert = store.getCertificate(KEY_ALIAS) as java.security.cert.X509Certificate
        val tls = SSLContext.getInstance("TLS").apply { init(arrayOf(MobileLibraryKey(key, cert)), null, null) }
        return tls to Base64.encodeToString(cert.encoded, Base64.NO_WRAP)
    }

    private fun notification(name: String): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Biblioteca compartilhada", NotificationManager.IMPORTANCE_LOW))
        val launch = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 0, Intent(this, MobileLibraryService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_cobre)
            .setContentTitle("Compartilhando biblioteca").setContentText(name)
            .setContentIntent(launch).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Parar", stop).build()).build()
    }

    override fun onDestroy() {
        peer?.close()
        job?.cancel()
        if (activeInstance == instance) {
            activeInstance = null
            if (current.value.active) current.value = SharingState()
        }
        super.onDestroy()
    }
}

private class MobileLibraryKey(
    private val key: java.security.PrivateKey,
    private val cert: java.security.cert.X509Certificate,
) : javax.net.ssl.X509ExtendedKeyManager() {
    override fun getPrivateKey(alias: String?) = if (alias == "library") key else null
    override fun getCertificateChain(alias: String?) = if (alias == "library") arrayOf(cert) else null
    override fun getServerAliases(keyType: String?, issuers: Array<out java.security.Principal>?) =
        if (keyType == "EC") arrayOf("library") else null
    override fun chooseServerAlias(keyType: String?, issuers: Array<out java.security.Principal>?, socket: java.net.Socket?) =
        getServerAliases(keyType, issuers)?.first()
    override fun chooseEngineServerAlias(keyType: String?, issuers: Array<out java.security.Principal>?, engine: javax.net.ssl.SSLEngine?) =
        getServerAliases(keyType, issuers)?.first()
    override fun getClientAliases(keyType: String?, issuers: Array<out java.security.Principal>?): Array<String>? = null
    override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out java.security.Principal>?, socket: java.net.Socket?): String? = null
}
