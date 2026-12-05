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
import android.os.SystemClock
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
import kotlinx.coroutines.ensureActive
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
internal data class SharedPhonePlayback(val library: HandoffLibrary, val email: String, val tracks: Map<String, Track>)

internal class MobileLibraryService : Service() {
    companion object {
        const val STOP = "app.cobre.mobile.STOP_LIBRARY_SHARE"
        private const val CHANNEL = "cobre_library_share"
        private const val NOTIFICATION_ID = 820
        private const val KEY_ALIAS = "cobre_mobile_library_tls_ec"
        private const val HEARTBEAT_MS = 15_000L
        private const val RECOVERY_MS = 120_000L
        private val current = MutableStateFlow(SharingState())
        @Volatile private var activeInstance: String? = null
        @Volatile var sharedPlayback: SharedPhonePlayback? = null
            private set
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
        val target = if (intent.getStringExtra("type") == "tv") "targetId" else "desktopId"
        startForeground(NOTIFICATION_ID, notification(name), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        activeInstance = instance
        current.value = SharingState(true, "Preparando a biblioteca…")
        job = CoroutineScope(Dispatchers.IO).launch { share(Uri.parse(folder), desktop, name, target) }
        return START_NOT_STICKY
    }

    private suspend fun share(folder: Uri, targetId: String, name: String, targetField: String) {
        val repo = CobreIdRepository(this)
        val origin = repo.serverUrl
        val email = repo.savedEmail
        var attemptedPublish = false
        var message = ""
        try {
            val tracks = LocalLibrary(this).load(folder)
            require(tracks.isNotEmpty()) { "Nenhuma música encontrada na pasta escolhida." }
            val (tls, cert) = tlsIdentity()
            val total = if (tracks.size == 1) "1 faixa disponível" else "${tracks.size} faixas disponíveis"
            val random = SecureRandom()
            var token = ByteArray(32).also(random::nextBytes).toHex()
            var renewTokenAt = SystemClock.elapsedRealtime() + 450_000
            var nextBeat = 0L
            var deadline = SystemClock.elapsedRealtime() + RECOVERY_MS
            var bound: Inet4Address? = null
            while (kotlin.coroutines.coroutineContext.isActive) {
                check(repo.serverUrl == origin && repo.savedEmail.equals(email, true)) { "A conta Cobre ID ativa mudou." }
                val address = wifiAddress()
                if (address != bound) {
                    peer?.close()
                    peer = null
                    bound = address
                    nextBeat = 0
                }
                val now = SystemClock.elapsedRealtime()
                if (now >= deadline) error("O compartilhamento expirou. Verifique o Wi-Fi e tente novamente.")
                if (address == null) {
                    show("Reconectando ao Wi-Fi…")
                } else if (now >= nextBeat) {
                    try {
                        val connection = peer ?: MobileLibraryPeer(contentResolver, tls, address, tracks).also { peer = it }
                        if (now >= renewTokenAt) {
                            token = ByteArray(32).also(random::nextBytes).toHex()
                            renewTokenAt = now + 450_000
                        }
                        val announce = JSONObject().put("instance", instance).put(targetField, targetId)
                            .put("host", address.hostAddress).put("port", connection.port).put("cert", cert).put("token", token)
                        attemptedPublish = true
                        val publication = repo.advertiseMobileLibrary(origin, email, announce)
                        kotlin.coroutines.coroutineContext.ensureActive()
                        connection.authorize(token)
                        val owner = publication.optString("id")
                        if (activeInstance == instance && targetField == "targetId" && owner.isNotBlank()) {
                            sharedPlayback = SharedPhonePlayback(HandoffLibrary(owner, instance, origin, phone = true), email, connection.library)
                        }
                        deadline = SystemClock.elapsedRealtime() + RECOVERY_MS
                        nextBeat = SystemClock.elapsedRealtime() + HEARTBEAT_MS
                        show("$total para $name.")
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: CobreIdException) {
                        if (failure.statusCode in listOf(401, 403, 404) || !repo.hasSavedSession) throw failure
                        show("Reconectando ao Cobre Server…")
                        nextBeat = SystemClock.elapsedRealtime() + 3_000
                    } catch (_: java.net.SocketException) {
                        show("Reconectando ao Wi-Fi…")
                        nextBeat = SystemClock.elapsedRealtime() + 3_000
                    }
                }
                delay(2_000)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            message = failure.message ?: "Não foi possível compartilhar esta biblioteca."
        } finally {
            peer?.close()
            peer = null
            withContext(NonCancellable) {
                withContext(Dispatchers.Main) {
                    if (activeInstance == instance) {
                        sharedPlayback = null
                        current.value = SharingState(message = message)
                    }
                    stopSelf()
                }
                if (attemptedPublish) runCatching { repo.withdrawMobileLibrary(origin, email, instance) }
            }
        }
    }

    private fun show(message: String) {
        if (activeInstance == instance) current.value = SharingState(true, message)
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
            sharedPlayback = null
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
