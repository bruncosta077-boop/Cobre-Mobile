package app.cobre.mobile

import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Reads the Desktop's existing LAN library endpoint and produces streamable Media3 items. */
data class DesktopPlaylist(val id: String, val name: String, val tracks: List<Track>, val missing: Int, val smart: Boolean = false)
data class DesktopLibrarySnapshot(
    val tracks: List<Track>,
    val catalogResponseMs: Long,
    val playlists: List<DesktopPlaylist> = emptyList(),
    val playlistsLimited: Boolean = false,
    val tracksUnchanged: Boolean = false,
)
class DesktopLibraryException(message: String, val statusCode: Int) : IllegalStateException(message)

class DesktopLibraryRepository {
    private data class CatalogKey(val origin: String, val hostId: String, val grantId: String)
    private data class CachedCatalog(
        val key: CatalogKey, val etag: String, val snapshot: DesktopLibrarySnapshot, val playlists: CatalogPlaylistRows,
    )
    @Volatile private var recentCatalog: CachedCatalog? = null

    fun cacheOrigin(address:String):String=runCatching{parseOrigin(address)}.getOrElse{throw IllegalArgumentException("O endereço salvo do Desktop não é válido.")}

    /** Returns the Desktop catalog ID only when this track belongs to the configured paired host. */
    fun desktopTrackIdForRemotePlayback(track: Track, expectedOrigin: String): Int? {
        val stream = track.sourceUri ?: track.uri
        return stream.desktopStreamId()?.takeIf { belongsToDesktop(stream, expectedOrigin) }
    }

    internal fun belongsToDesktop(stream: Uri, expectedOrigin: String): Boolean {
        val expected = runCatching { Uri.parse(expectedOrigin.trim()) }.getOrNull() ?: return false
        val host = stream.host?.lowercase().orEmpty()
        val expectedHost = expected.host?.lowercase().orEmpty()
        val streamPort = if (stream.port == -1) 80 else stream.port
        val expectedPort = if (expected.port == -1) 80 else expected.port
        if (stream.scheme != "http" || expected.scheme != "http" || host != expectedHost || streamPort != expectedPort ||
            !DesktopEndpoint.isAllowedHost(host) || stream.userInfo != null || stream.query != null || stream.fragment != null ||
            expected.userInfo != null || expected.fragment != null ||
            expected.query?.let { !it.matches(Regex("k=[A-Fa-f0-9]{18,128}")) } == true) return false
        return true
    }

    suspend fun load(address: String, grantToken: String? = null, hostId: String? = null, grantId: String? = null): DesktopLibrarySnapshot = withContext(Dispatchers.IO) {
        if (!grantToken.isNullOrBlank()) return@withContext loadAuthorized(address, grantToken, hostId, grantId)
        loadLegacy(address)
    }

    suspend fun loadAuthorized(origin: String, grantToken: String, hostId: String? = null, grantId: String? = null,
                               network: android.net.Network? = null): DesktopLibrarySnapshot =
        withContext(Dispatchers.IO) { requestCatalog(origin, grantToken, hostId, grantId, network = network) }

    private fun requestCatalog(origin: String, grantToken: String, hostId: String?, grantId: String?,
                               useRevision: Boolean = true, network: android.net.Network? = null): DesktopLibrarySnapshot {
        val base = parseOrigin(origin)
        val key = if (hostId != null && grantId != null) CatalogKey(base, hostId, grantId) else null
        val cached = recentCatalog?.takeIf { useRevision && it.key == key }
        val startedAt = SystemClock.elapsedRealtime()
        val endpoint = Uri.parse(base).buildUpon().appendPath("v1").appendPath("library").apply {
            if (hostId != null) appendQueryParameter("include", "playlists")
        }.build()
        val url = URL(endpoint.toString())
        val connection = ((network?.openConnection(url) ?: url.openConnection()) as HttpURLConnection).apply {
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 6_000
            readTimeout = 15_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            setRequestProperty("Authorization", "Bearer $grantToken")
            if (cached != null) {
                setRequestProperty("If-None-Match", cached.etag)
                setRequestProperty("X-Cobre-Catalog-Delta", "1")
            }
        }
        var incremental = false
        val (payload, etag) = try {
            val status = connection.responseCode
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED && cached != null) {
                return cached.snapshot.copy(
                    catalogResponseMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0),
                    tracksUnchanged = true,
                )
            }
            if (status != HttpURLConnection.HTTP_OK) {
                if (status == HttpURLConnection.HTTP_UNAUTHORIZED || status == HttpURLConnection.HTTP_FORBIDDEN) {
                    if (recentCatalog?.key == key) recentCatalog = null
                }
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw DesktopLibraryException(when(status) {
                    HttpURLConnection.HTTP_UNAUTHORIZED -> if (detail.contains("invalid_host_grant") || detail.contains("host_grant_revoked")) "A autorização do computador expirou ou foi removida. Reconecte pelo QR e aprove o novo pedido no Desktop." else "A permissão do computador expirou. Reconecte pelo QR e aprove o novo pedido no Desktop."
                    HttpURLConnection.HTTP_FORBIDDEN -> "Esta permissão não inclui a biblioteca. Reconecte pelo QR e aprove o novo pedido no Desktop."
                    HttpURLConnection.HTTP_UNAVAILABLE -> when {
                        detail.contains("cobre_id_unreachable") -> "O Desktop não alcança o Cobre Server. Confira se o Server está aberto e se o Desktop está conectado à mesma Conta Cobre ID."
                        detail.contains("cobre_id_unavailable") || detail.contains("authorization_unavailable") -> "O Desktop não conseguiu validar o acesso no Cobre Server. Abra Conta Cobre no Desktop e confirme que aparece conectado; depois reconecte pelo QR."
                        else -> "O serviço de autorização do Desktop está indisponível. Confira o Cobre Server e tente novamente."
                    }
                    else -> "Desktop respondeu HTTP $status ${detail.take(100)}".trim()
                }, status)
            }
            incremental = connection.getHeaderField("X-Cobre-Catalog-Delta") == "1"
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() }) to connection.getHeaderField("ETag")
        } catch (error: JSONException) {
            if (!incremental) throw error
            null to null
        } finally { connection.disconnect() }
        val revision = etag?.takeIf(catalogTag::matches)
        val (items, playlistRows) = if (incremental) {
            val merged = runCatching {
                requireNotNull(payload)
                requireNotNull(cached)
                requireNotNull(revision)
                applyCatalogDelta(payload, cached.etag, cached.snapshot.tracks, { (-it.id - 1).toInt() },
                    { parseTrack(it, base, hostId) }) to cached.playlists.updatedBy(payload)
            }.getOrNull()
            merged ?: if (useRevision) return requestCatalog(origin, grantToken, hostId, grantId, useRevision = false, network = network)
                else throw IllegalStateException("O Desktop retornou um catálogo incremental inválido.")
        } else {
            checkNotNull(payload)
            val tracks = payload.optJSONArray("tracks") ?: error("O Desktop retornou um catálogo inválido.")
            val parsed = buildList(tracks.length()) {
                for (i in 0 until tracks.length()) tracks.optJSONObject(i)?.let { parseTrack(it, base, hostId) }?.let(::add)
            }
            parsed to CatalogPlaylistRows(payload)
        }
        val playlists = if (hostId == null) emptyList() else readPlaylists(playlistRows.rows, items)
        val snapshot = DesktopLibrarySnapshot(items, (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0),
            playlists, playlistRows.limited, tracksUnchanged = items === cached?.snapshot?.tracks)
        if (key != null) {
            recentCatalog = revision?.let { CachedCatalog(key, it, snapshot, playlistRows) }
        }
        return snapshot
    }

    private val catalogTag = Regex("\"[0-9a-f]{64}\"")

    private fun parseTrack(row: JSONObject, base: String, hostId: String?): Track? {
        val id = row.optInt("id", -1)
        if (id < 0) return null
        val stream = Uri.parse(base).buildUpon().appendPath("v1").appendPath("tracks")
            .appendPath(id.toString()).appendPath("stream").build()
        val artist = row.optString("artist").takeIf(String::isNotBlank) ?: "Artista desconhecido"
        return Track(-id.toLong() - 1, stream,
            row.optString("title").takeIf(String::isNotBlank) ?: "Faixa sem título", artist,
            row.optString("albumArtist", "").takeUnless { it.isBlank() || it == "null" } ?: artist,
            row.optString("album").takeIf(String::isNotBlank) ?: "Sem álbum",
            row.optInt("trackNumber").coerceAtLeast(0), row.optInt("discNumber").coerceIn(0, 9999),
            row.optLong("durationSeconds").coerceAtLeast(0) * 1_000L, row.optInt("year").coerceAtLeast(0),
            desktopHostId = hostId, albumEditionId = row.optString("albumEditionId", "").takeIf(catalogEditionId::matches),
            coverRevision = row.optString("coverRevision").takeIf(catalogEditionId::matches))
    }

    private fun readPlaylists(rows: JSONArray?, tracks: List<Track>): List<DesktopPlaylist> {
        if (rows == null) return emptyList()
        val byId = tracks.associateBy { (-it.id - 1).toInt() }
        val seen = HashSet<String>()
        return buildList {
            for (index in 0 until minOf(rows.length(), 100)) {
                val row = rows.optJSONObject(index) ?: continue
                val id = row.optString("id", "")
                val name = row.optString("name", "").trim().take(120)
                val ids = row.optJSONArray("trackIds") ?: continue
                if (id.isBlank() || name.isBlank() || !seen.add(id)) continue
                val members = (0 until minOf(ids.length(), 2_000)).mapNotNull { byId[ids.optInt(it, -1)] }
                val missing = row.optInt("missing").coerceIn(0, Int.MAX_VALUE - 2_000)
                add(DesktopPlaylist(id, name, members, missing, smart = row.optBoolean("smart")))
            }
        }
    }

    private suspend fun loadLegacy(address: String): DesktopLibrarySnapshot = withContext(Dispatchers.IO) {
        val connectionInfo = parseAddress(address)
        val startedAt = SystemClock.elapsedRealtime()
        val endpoint = Uri.parse(connectionInfo.origin).buildUpon()
            .appendPath("api").appendPath("lib").appendQueryParameter("k", connectionInfo.token).build()
        val connection = (URL(endpoint.toString()).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false // A chave LAN nunca deve seguir um redirecionamento para outro servidor.
            connectTimeout = 5_000
            readTimeout = 12_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
        }
        val items = try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException(if (status == HttpURLConnection.HTTP_UNAUTHORIZED) "Chave de acesso recusada pelo Cobre Desktop." else "Desktop respondeu HTTP $status ${detail.take(100)}".trim())
            }
            val catalog = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            buildList(catalog.length()) {
                for (index in 0 until catalog.length()) {
                    val row = catalog.optJSONArray(index) ?: continue
                    val desktopId = row.optInt(0, -1)
                    if (desktopId < 0) continue
                    val title = row.optString(1).takeIf(String::isNotBlank) ?: "Faixa sem título"
                    val artist = row.optString(2).takeIf(String::isNotBlank) ?: "Artista desconhecido"
                    val album = row.optString(3).takeIf(String::isNotBlank) ?: "Sem álbum"
                    val stream = Uri.parse(connectionInfo.origin).buildUpon()
                        .appendPath("stream").appendPath(desktopId.toString())
                        .appendQueryParameter("k", connectionInfo.token).build()
                    add(Track(
                        id = -desktopId.toLong() - 1,
                        uri = stream,
                        title = title,
                        artist = artist,
                        albumArtist = artist,
                        album = album,
                        trackNumber = row.optInt(7).coerceAtLeast(0),
                        discNumber = 0,
                        durationMs = (row.optLong(6).coerceAtLeast(0) * 1_000L),
                        year = row.optInt(4).coerceAtLeast(0),
                    ))
                }
            }
        } finally {
            connection.disconnect()
        }
        DesktopLibrarySnapshot(items, (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0))
    }

    fun coverUri(track: Track): Uri? {
        if (!track.isDesktopTrack()) return null
        val stream = track.sourceUri ?: track.uri
        val path = stream.path.orEmpty().let {
            if (it.startsWith("/v1/tracks/") && it.endsWith("/stream")) it.removeSuffix("/stream") + "/cover"
            else it.replaceFirst("/stream/", "/cover/")
        }
        return stream.buildUpon().encodedPath(path).apply {
            track.coverRevision?.takeIf(catalogEditionId::matches)?.let { appendQueryParameter("rev", it) }
        }.build()
    }

    private data class Address(val origin: String, val token: String)

    private fun parseAddress(raw: String): Address {
        val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull()
            ?: throw IllegalArgumentException("Cole o endereço exibido em Acesso remoto no Cobre Desktop.")
        val host = uri.host?.lowercase().orEmpty()
        val token = uri.getQueryParameter("k").orEmpty()
        if (uri.scheme != "http" || !DesktopEndpoint.isAllowedHost(host) || uri.userInfo != null || uri.fragment != null || !token.matches(Regex("[A-Fa-f0-9]{18,128}"))) {
            throw IllegalArgumentException("Use o endereço HTTP local completo mostrado pelo Cobre Desktop (normalmente termina em /?k=...).")
        }
        val authority = buildString { append(host); if (uri.port >= 0) append(":${uri.port}") }
        return Address("http://$authority", token)
    }

    private fun parseOrigin(raw: String): String {
        val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull()
            ?: throw IllegalArgumentException("Informe o endereço local do Cobre Desktop.")
        val host = uri.host?.lowercase().orEmpty()
        val legacyKeyOnly=uri.query?.let{query->query.startsWith("k=")&&query.substringAfter("k=").matches(Regex("[A-Fa-f0-9]{18,128}"))}?:true
        if (uri.scheme != "http" || !DesktopEndpoint.isAllowedHost(host) || uri.userInfo != null || !legacyKeyOnly || uri.fragment != null ||
            uri.path.orEmpty().isNotBlank() && uri.path != "/") {
            throw IllegalArgumentException("Use o endereço HTTP local ou Tailscale do Desktop, sem chave (ex.: http://100.90.80.70:8787).")
        }
        val authority = buildString { append(host); if (uri.port >= 0) append(":${uri.port}") }
        return "http://$authority"
    }

}

internal fun Track.isDesktopTrack(): Boolean {
    val stream = sourceUri ?: uri
    return stream.scheme == "http" && (stream.path?.startsWith("/stream/") == true || stream.path?.startsWith("/v1/tracks/") == true)
}
