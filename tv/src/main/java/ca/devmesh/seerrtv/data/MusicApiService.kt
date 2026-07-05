package ca.devmesh.seerrtv.data

import android.util.Log
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.model.LidarrAlbumLookupResult
import ca.devmesh.seerrtv.model.LidarrArtistLookupResult
import ca.devmesh.seerrtv.model.LidarrCommandResponse
import ca.devmesh.seerrtv.model.LidarrMetadataProfile
import ca.devmesh.seerrtv.model.LidarrMonitorOption
import ca.devmesh.seerrtv.model.LidarrQualityProfile
import ca.devmesh.seerrtv.model.LidarrRootFolder
import ca.devmesh.seerrtv.model.LidarrSystemStatus
import ca.devmesh.seerrtv.model.MusicAlbum
import ca.devmesh.seerrtv.model.MusicArtist
import ca.devmesh.seerrtv.model.MusicBackendMode
import ca.devmesh.seerrtv.model.MusicConfig
import ca.devmesh.seerrtv.model.MusicRequest
import ca.devmesh.seerrtv.model.MusicRequestStatus
import ca.devmesh.seerrtv.model.MusicSearchResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * Pure (Android-free) helpers for the music API layer: base URL building/validation,
 * Lidarr payload construction, and lenient parsing. Kept out of [MusicApiService] so
 * they can be covered by plain JVM unit tests.
 */
object MusicApi {

    /** Both Lidarr and MusicSeerr-compatible backends authenticate with this header. */
    const val API_KEY_HEADER = "X-Api-Key"

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /**
     * Normalizes a user-supplied base URL to "<scheme>://<host>[:port][/base]/api/v1".
     * Accepts pasted values with or without scheme, trailing slashes, or an already
     * appended /api/v1 suffix.
     */
    fun buildApiUrl(baseUrl: String): String {
        val base = baseUrl.trim().replace(Regex("\\s+"), "")
        if (base.isEmpty()) return ""
        val schemeMatch = Regex("^(https?)://", RegexOption.IGNORE_CASE).find(base)
        val scheme = schemeMatch?.groupValues?.get(1)?.lowercase() ?: "http"
        var rest = if (schemeMatch != null) base.substring(schemeMatch.value.length) else base
        rest = rest.trim('/')
        rest = rest.replace(Regex("/api/v1$", RegexOption.IGNORE_CASE), "")
        rest = rest.trimEnd('/')
        if (rest.isEmpty()) return ""
        return "$scheme://$rest/api/v1"
    }

    /**
     * Validates a base URL before saving/using it.
     * @return null when valid, otherwise a user-friendly error message.
     */
    fun validateBaseUrl(baseUrl: String): String? {
        if (baseUrl.isBlank()) {
            return "Server address cannot be empty."
        }
        val apiUrl = buildApiUrl(baseUrl)
        return if (apiUrl.toHttpUrlOrNull() == null) {
            "Server address is invalid. Please use a valid URL like http://lidarr.local:8686."
        } else {
            null
        }
    }

    fun encodeQuery(term: String): String =
        URLEncoder.encode(term, StandardCharsets.UTF_8.name())

    // -------------------------------------------------------------------------
    // Lidarr payloads. Built as JsonObjects (not typed models) so we only send
    // the fields we mean to and stay tolerant of Lidarr version differences.
    // -------------------------------------------------------------------------

    /** POST /api/v1/artist payload. */
    fun buildAddArtistPayload(
        artist: LidarrArtistLookupResult,
        rootFolderPath: String,
        qualityProfileId: Int,
        metadataProfileId: Int,
        monitorOption: LidarrMonitorOption,
        searchForMissingAlbums: Boolean
    ): JsonObject = buildJsonObject {
        put("artistName", artist.artistName)
        put("foreignArtistId", artist.foreignArtistId)
        put("qualityProfileId", qualityProfileId)
        put("metadataProfileId", metadataProfileId)
        put("rootFolderPath", rootFolderPath)
        put("monitored", monitorOption != LidarrMonitorOption.NONE)
        put("addOptions", buildJsonObject {
            put("monitor", monitorOption.key)
            put("searchForMissingAlbums", searchForMissingAlbums)
        })
    }

    /** PUT /api/v1/album/monitor payload. */
    fun buildMonitorAlbumsPayload(albumIds: List<Int>, monitored: Boolean): JsonObject =
        buildJsonObject {
            put("albumIds", buildJsonArray { albumIds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            put("monitored", monitored)
        }

    /** POST /api/v1/command payload for AlbumSearch. */
    fun buildAlbumSearchCommand(albumIds: List<Int>): JsonObject = buildJsonObject {
        put("name", "AlbumSearch")
        put("albumIds", buildJsonArray { albumIds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
    }

    /** POST /api/v1/command payload for ArtistSearch. */
    fun buildArtistSearchCommand(artistId: Int): JsonObject = buildJsonObject {
        put("name", "ArtistSearch")
        put("artistId", artistId)
    }

    /** POST /api/v1/command payload for RefreshArtist. */
    fun buildRefreshArtistCommand(artistId: Int): JsonObject = buildJsonObject {
        put("name", "RefreshArtist")
        put("artistId", artistId)
    }

    /** POST /api/v1/command payload for MissingAlbumSearch. */
    fun buildMissingAlbumSearchCommand(): JsonObject = buildJsonObject {
        put("name", "MissingAlbumSearch")
    }

    /** POST /api/v1/request payload for a MusicSeerr-compatible backend. */
    fun buildMusicSeerrAlbumRequestPayload(album: MusicAlbum): JsonObject = buildJsonObject {
        put("mediaType", "music")
        put("foreignAlbumId", album.foreignAlbumId)
        album.foreignArtistId?.let { put("foreignArtistId", it) }
        put("title", album.title)
        album.artistName?.let { put("artistName", it) }
    }

    // -------------------------------------------------------------------------
    // Lenient parsing of MusicSeerr search results. The MusicSeerr API is not a
    // fixed spec, so we dig through JSON manually instead of binding to a schema.
    // -------------------------------------------------------------------------

    fun parseMusicSeerrSearchResponse(body: String): MusicSearchResponse {
        val root = try {
            json.parseToJsonElement(body)
        } catch (_: Exception) {
            return MusicSearchResponse()
        }
        val results: JsonArray = when {
            root is JsonArray -> root
            root is JsonObject && root["results"] is JsonArray -> root["results"]!!.jsonArray
            else -> return MusicSearchResponse()
        }

        val artists = mutableListOf<MusicArtist>()
        val albums = mutableListOf<MusicAlbum>()
        for (item in results) {
            val obj = (item as? JsonObject) ?: continue
            val mediaType = obj.str("mediaType") ?: obj.str("type")
            val isAlbum = mediaType.equals("album", true) ||
                obj.containsKey("foreignAlbumId") ||
                obj.containsKey("releaseDate")
            val isArtist = mediaType.equals("artist", true) ||
                (!isAlbum && (obj.containsKey("foreignArtistId") || obj.containsKey("artistName")))
            when {
                isAlbum -> {
                    val foreignAlbumId = obj.str("foreignAlbumId") ?: obj.str("mbId") ?: continue
                    albums.add(
                        MusicAlbum(
                            foreignAlbumId = foreignAlbumId,
                            title = obj.str("title") ?: obj.str("name") ?: continue,
                            artistName = obj.str("artistName"),
                            foreignArtistId = obj.str("foreignArtistId"),
                            overview = obj.str("overview"),
                            albumType = obj.str("albumType"),
                            releaseDate = obj.str("releaseDate"),
                            coverUrl = obj.str("posterPath") ?: obj.str("coverUrl") ?: obj.str("remoteCoverUrl"),
                            status = MusicRequestStatus.fromMediaStatusInt(
                                obj["mediaInfo"]?.let { (it as? JsonObject)?.int("status") }
                            )
                        )
                    )
                }
                isArtist -> {
                    val foreignArtistId = obj.str("foreignArtistId") ?: obj.str("mbId") ?: continue
                    artists.add(
                        MusicArtist(
                            foreignArtistId = foreignArtistId,
                            name = obj.str("artistName") ?: obj.str("name") ?: continue,
                            overview = obj.str("overview"),
                            artistType = obj.str("artistType"),
                            posterUrl = obj.str("posterPath") ?: obj.str("posterUrl") ?: obj.str("remotePosterUrl"),
                            status = MusicRequestStatus.fromMediaStatusInt(
                                obj["mediaInfo"]?.let { (it as? JsonObject)?.int("status") }
                            )
                        )
                    )
                }
            }
        }
        return MusicSearchResponse(
            artists = artists,
            albums = albums,
            totalResults = (root as? JsonObject)?.int("totalResults") ?: (artists.size + albums.size)
        )
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
}

/**
 * API client for music request backends. Two modes:
 *
 * - [MusicBackendMode.MUSICSEERR]: a MusicSeerr-compatible request backend
 *   (Overseerr-style API with request/approval workflow).
 * - [MusicBackendMode.LIDARR]: Direct Lidarr Mode ("Direct Add") — talks straight
 *   to Lidarr's v1 API with an API key; no multi-user approval workflow.
 *
 * Kept separate from [SeerrApiService] on purpose: movie/TV Seerr behavior is
 * completely untouched by this service.
 */
class MusicApiService(
    @Volatile private var config: MusicConfig
) {
    private companion object {
        const val TAG = "MusicApiService"
    }

    sealed class MusicValidationResult {
        data class Success(val serverName: String?, val version: String?) : MusicValidationResult()
        data class Error(val message: String, val code: Int? = null) : MusicValidationResult()
    }

    private var apiUrl: String = MusicApi.buildApiUrl(config.activeBaseUrl())

    private val clientLock = Any()
    private var httpClient: HttpClient? = null

    private val client: HttpClient
        get() = synchronized(clientLock) {
            httpClient ?: createHttpClient().also { httpClient = it }
        }

    fun getConfig(): MusicConfig = config

    fun updateConfig(newConfig: MusicConfig) {
        config = newConfig
        apiUrl = MusicApi.buildApiUrl(newConfig.activeBaseUrl())
        synchronized(clientLock) {
            try {
                httpClient?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing old client: ${e.message}")
            }
            httpClient = null
        }
    }

    private fun createHttpClient(): HttpClient {
        val okHttpClient = OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .sslSocketFactory(TrustAllCerts.createSSLSocketFactory()!!, TrustAllCerts.trustAllCerts[0])
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(maxIdleConnections = 5, keepAliveDuration = 5, java.util.concurrent.TimeUnit.MINUTES))
            .retryOnConnectionFailure(false)
            .build()
        return HttpClient(OkHttp) {
            engine { preconfigured = okHttpClient }
            install(ContentNegotiation) { json(MusicApi.json) }
            install(io.ktor.client.plugins.HttpTimeout) {
                connectTimeoutMillis = 30000
                requestTimeoutMillis = 30000
                socketTimeoutMillis = 30000
            }
            defaultRequest {
                header("User-Agent", "SeerrTV v${BuildConfig.VERSION_NAME}")
            }
        }
    }

    private suspend inline fun <reified T> executeCall(
        endpoint: String,
        method: HttpMethod = HttpMethod.Get,
        body: JsonElement? = null
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        if (apiUrl.isBlank()) {
            return@withContext ApiResult.Error(Exception("Music backend is not configured"))
        }
        try {
            val response: HttpResponse = client.request {
                url { takeFrom("$apiUrl/$endpoint") }
                this.method = method
                if (config.activeApiKey().isNotBlank()) {
                    header(MusicApi.API_KEY_HEADER, config.activeApiKey())
                }
                if (body != null) {
                    header("Content-Type", "application/json")
                    setBody(body.toString())
                }
            }
            // Never log API keys; endpoint + status only.
            Log.d(TAG, "${method.value} $apiUrl/$endpoint - Status: ${response.status.value}")

            if (response.status.isSuccess()) {
                when (T::class) {
                    Boolean::class -> ApiResult.Success(true as T)
                    Unit::class -> ApiResult.Success(Unit as T)
                    String::class -> ApiResult.Success(response.bodyAsText() as T)
                    else -> ApiResult.Success(response.body())
                }
            } else {
                val errorBody = try {
                    response.bodyAsText()
                } catch (_: Exception) {
                    "Unable to read error response body"
                }
                Log.e(TAG, "Request failed with status ${response.status.value}: $errorBody")
                ApiResult.Error(Exception("HTTP Error: ${response.status} - $errorBody"), response.status.value)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Request to $endpoint failed: ${e.message}")
            ApiResult.Error(e)
        }
    }

    // -------------------------------------------------------------------------
    // Connection test (both modes)
    // -------------------------------------------------------------------------

    suspend fun testConnection(): MusicValidationResult {
        if (config.getMode() == MusicBackendMode.SEERR) {
            return MusicValidationResult.Error("Music mode is not enabled")
        }
        MusicApi.validateBaseUrl(config.activeBaseUrl())?.let { return MusicValidationResult.Error(it) }

        return when (config.getMode()) {
            MusicBackendMode.LIDARR -> {
                when (val result = executeCall<LidarrSystemStatus>("system/status")) {
                    is ApiResult.Success -> MusicValidationResult.Success(
                        serverName = result.data.appName ?: result.data.instanceName ?: "Lidarr",
                        version = result.data.version
                    )
                    is ApiResult.Error -> MusicValidationResult.Error(
                        connectionErrorMessage(result),
                        result.statusCode
                    )
                    else -> MusicValidationResult.Error("Unexpected loading state")
                }
            }
            MusicBackendMode.MUSICSEERR -> {
                // Overseerr-style: GET /api/v1/status returns { version, ... }
                when (val result = executeCall<String>("status")) {
                    is ApiResult.Success -> {
                        val version = try {
                            (MusicApi.json.parseToJsonElement(result.data) as? JsonObject)
                                ?.get("version")?.jsonPrimitive?.contentOrNull
                        } catch (_: Exception) {
                            null
                        }
                        MusicValidationResult.Success(serverName = "MusicSeerr", version = version)
                    }
                    is ApiResult.Error -> MusicValidationResult.Error(
                        connectionErrorMessage(result),
                        result.statusCode
                    )
                    else -> MusicValidationResult.Error("Unexpected loading state")
                }
            }
            MusicBackendMode.SEERR -> MusicValidationResult.Error("Music mode is not enabled")
        }
    }

    private fun connectionErrorMessage(error: ApiResult.Error): String = when (error.statusCode) {
        401, 403 -> "Authentication failed. Please check the API key."
        404 -> "Server responded but the API was not found. Please check the URL."
        null -> "Could not connect to the server. Please check the address and network."
        else -> "Connection failed (HTTP ${error.statusCode})."
    }

    // -------------------------------------------------------------------------
    // Lidarr: profiles and root folders
    // -------------------------------------------------------------------------

    suspend fun getRootFolders(): ApiResult<List<LidarrRootFolder>> =
        executeCall("rootfolder")

    suspend fun getQualityProfiles(): ApiResult<List<LidarrQualityProfile>> =
        executeCall("qualityprofile")

    suspend fun getMetadataProfiles(): ApiResult<List<LidarrMetadataProfile>> =
        executeCall("metadataprofile")

    // -------------------------------------------------------------------------
    // Search
    // -------------------------------------------------------------------------

    suspend fun searchArtists(term: String): ApiResult<List<MusicArtist>> {
        if (term.isBlank()) return ApiResult.Success(emptyList())
        return when (config.getMode()) {
            MusicBackendMode.LIDARR -> {
                when (val result = executeCall<List<LidarrArtistLookupResult>>(
                    "artist/lookup?term=${MusicApi.encodeQuery(term)}"
                )) {
                    is ApiResult.Success -> ApiResult.Success(result.data.map { it.toMusicArtist() })
                    is ApiResult.Error -> result
                    else -> ApiResult.Error(Exception("Unexpected loading state"))
                }
            }
            MusicBackendMode.MUSICSEERR -> {
                when (val result = searchMusicSeerr(term)) {
                    is ApiResult.Success -> ApiResult.Success(result.data.artists)
                    is ApiResult.Error -> result
                    else -> ApiResult.Error(Exception("Unexpected loading state"))
                }
            }
            MusicBackendMode.SEERR -> ApiResult.Error(Exception("Music mode is not enabled"))
        }
    }

    suspend fun searchAlbums(term: String): ApiResult<List<MusicAlbum>> {
        if (term.isBlank()) return ApiResult.Success(emptyList())
        return when (config.getMode()) {
            MusicBackendMode.LIDARR -> {
                when (val result = executeCall<List<LidarrAlbumLookupResult>>(
                    "album/lookup?term=${MusicApi.encodeQuery(term)}"
                )) {
                    is ApiResult.Success -> ApiResult.Success(result.data.map { it.toMusicAlbum() })
                    is ApiResult.Error -> result
                    else -> ApiResult.Error(Exception("Unexpected loading state"))
                }
            }
            MusicBackendMode.MUSICSEERR -> {
                when (val result = searchMusicSeerr(term)) {
                    is ApiResult.Success -> ApiResult.Success(result.data.albums)
                    is ApiResult.Error -> result
                    else -> ApiResult.Error(Exception("Unexpected loading state"))
                }
            }
            MusicBackendMode.SEERR -> ApiResult.Error(Exception("Music mode is not enabled"))
        }
    }

    /**
     * MusicSeerr-compatible search. Tries the music-specific endpoint first and falls
     * back to the generic search endpoint; parsing is lenient in both cases.
     */
    private suspend fun searchMusicSeerr(term: String): ApiResult<MusicSearchResponse> {
        val encoded = MusicApi.encodeQuery(term)
        val primary = executeCall<String>("search/music?query=$encoded")
        val body = when (primary) {
            is ApiResult.Success -> primary.data
            is ApiResult.Error -> {
                val fallback = executeCall<String>("search?query=$encoded&mediaType=music")
                when (fallback) {
                    is ApiResult.Success -> fallback.data
                    is ApiResult.Error -> return fallback
                    else -> return ApiResult.Error(Exception("Unexpected loading state"))
                }
            }
            else -> return ApiResult.Error(Exception("Unexpected loading state"))
        }
        return ApiResult.Success(MusicApi.parseMusicSeerrSearchResponse(body))
    }

    // -------------------------------------------------------------------------
    // Lidarr: library
    // -------------------------------------------------------------------------

    suspend fun getLibraryArtists(): ApiResult<List<LidarrArtistLookupResult>> =
        executeCall("artist")

    suspend fun getLibraryAlbumsForArtist(lidarrArtistId: Int): ApiResult<List<LidarrAlbumLookupResult>> =
        executeCall("album?artistId=$lidarrArtistId")

    /** Finds a library artist by MusicBrainz id, or null when not present. */
    suspend fun findLibraryArtist(foreignArtistId: String): ApiResult<LidarrArtistLookupResult?> {
        return when (val result = getLibraryArtists()) {
            is ApiResult.Success -> ApiResult.Success(
                result.data.firstOrNull { it.foreignArtistId == foreignArtistId }
            )
            is ApiResult.Error -> result
            else -> ApiResult.Error(Exception("Unexpected loading state"))
        }
    }

    /**
     * Albums to show on an artist details screen. Uses library data when the artist
     * is in Lidarr (includes availability), otherwise falls back to a lookup search.
     */
    suspend fun getAlbumsForArtist(artist: MusicArtist): ApiResult<List<MusicAlbum>> {
        if (config.getMode() != MusicBackendMode.LIDARR) {
            // MusicSeerr mode: reuse the album search with the artist name.
            return searchAlbums(artist.name)
        }
        val lidarrId = artist.lidarrId
        if (lidarrId != null && lidarrId > 0) {
            return when (val result = getLibraryAlbumsForArtist(lidarrId)) {
                is ApiResult.Success -> ApiResult.Success(
                    result.data.map { it.toMusicAlbum() }.sortedByDescending { it.releaseDate ?: "" }
                )
                is ApiResult.Error -> result
                else -> ApiResult.Error(Exception("Unexpected loading state"))
            }
        }
        // Not in library: lookup by artist name, keep only albums matching the artist when possible.
        return when (val result = executeCall<List<LidarrAlbumLookupResult>>(
            "album/lookup?term=${MusicApi.encodeQuery(artist.name)}"
        )) {
            is ApiResult.Success -> {
                val albums = result.data
                    .map { it.toMusicAlbum() }
                    .filter { it.foreignArtistId == null || it.foreignArtistId == artist.foreignArtistId }
                    .sortedByDescending { it.releaseDate ?: "" }
                ApiResult.Success(albums)
            }
            is ApiResult.Error -> result
            else -> ApiResult.Error(Exception("Unexpected loading state"))
        }
    }

    /** Checks whether an album is already in the Lidarr library. */
    suspend fun findLibraryAlbum(foreignAlbumId: String): ApiResult<LidarrAlbumLookupResult?> {
        // Newer Lidarr versions support filtering by foreignAlbumId directly.
        val direct = executeCall<List<LidarrAlbumLookupResult>>(
            "album?foreignAlbumId=${MusicApi.encodeQuery(foreignAlbumId)}"
        )
        return when (direct) {
            is ApiResult.Success -> ApiResult.Success(
                direct.data.firstOrNull { it.foreignAlbumId == foreignAlbumId }
            )
            // Endpoint filter not supported on this version — treat as "not found" rather than failing.
            is ApiResult.Error -> ApiResult.Success(null)
            else -> ApiResult.Error(Exception("Unexpected loading state"))
        }
    }

    // -------------------------------------------------------------------------
    // Lidarr: add / monitor / search commands
    // -------------------------------------------------------------------------

    suspend fun addArtist(
        artist: LidarrArtistLookupResult,
        monitorOption: LidarrMonitorOption = config.getMonitorOption(),
        searchForMissingAlbums: Boolean = config.lidarrSearchOnAdd
    ): ApiResult<LidarrArtistLookupResult> {
        if (config.lidarrRootFolderPath.isBlank() ||
            config.lidarrQualityProfileId <= 0 ||
            config.lidarrMetadataProfileId <= 0
        ) {
            return ApiResult.Error(
                Exception("Lidarr defaults are not configured. Set root folder and profiles in Music Settings.")
            )
        }
        val payload = MusicApi.buildAddArtistPayload(
            artist = artist,
            rootFolderPath = config.lidarrRootFolderPath,
            qualityProfileId = config.lidarrQualityProfileId,
            metadataProfileId = config.lidarrMetadataProfileId,
            monitorOption = monitorOption,
            searchForMissingAlbums = searchForMissingAlbums
        )
        return executeCall("artist", HttpMethod.Post, payload)
    }

    suspend fun monitorAlbums(albumIds: List<Int>, monitored: Boolean = true): ApiResult<Unit> =
        executeCall("album/monitor", HttpMethod.Put, MusicApi.buildMonitorAlbumsPayload(albumIds, monitored))

    suspend fun runAlbumSearch(albumIds: List<Int>): ApiResult<LidarrCommandResponse> =
        executeCall("command", HttpMethod.Post, MusicApi.buildAlbumSearchCommand(albumIds))

    suspend fun runArtistSearch(artistId: Int): ApiResult<LidarrCommandResponse> =
        executeCall("command", HttpMethod.Post, MusicApi.buildArtistSearchCommand(artistId))

    suspend fun runRefreshArtist(artistId: Int): ApiResult<LidarrCommandResponse> =
        executeCall("command", HttpMethod.Post, MusicApi.buildRefreshArtistCommand(artistId))

    /**
     * Direct-add an album to Lidarr. Because POST /api/v1/album behavior varies by
     * Lidarr version, the robust path used here is:
     *  1. Ensure the album's artist exists in Lidarr (adding with monitor=none if needed).
     *  2. Wait for the artist's albums to be populated and locate this album.
     *  3. Monitor the album and optionally trigger AlbumSearch.
     */
    suspend fun directAddAlbum(album: MusicAlbum): ApiResult<MusicAlbum> {
        // Already in the library: just monitor + search.
        if (album.lidarrId != null && album.lidarrId > 0) {
            return monitorAndSearchAlbum(album, album.lidarrId)
        }

        val foreignArtistId = album.foreignArtistId
            ?: return ApiResult.Error(Exception("Album has no artist identifier"))

        // Ensure artist exists in Lidarr.
        var lidarrArtistId: Int? = null
        when (val existing = findLibraryArtist(foreignArtistId)) {
            is ApiResult.Success -> lidarrArtistId = existing.data?.id?.takeIf { it > 0 }
            is ApiResult.Error -> return existing
            else -> return ApiResult.Error(Exception("Unexpected loading state"))
        }

        if (lidarrArtistId == null) {
            val lookupArtist = LidarrArtistLookupResult(
                artistName = album.artistName ?: album.title,
                foreignArtistId = foreignArtistId
            )
            // Add the artist unmonitored so only the requested album gets monitored below.
            when (val added = addArtist(
                lookupArtist,
                monitorOption = LidarrMonitorOption.NONE,
                searchForMissingAlbums = false
            )) {
                is ApiResult.Success -> lidarrArtistId = added.data.id.takeIf { it > 0 }
                is ApiResult.Error -> return added
                else -> return ApiResult.Error(Exception("Unexpected loading state"))
            }
        }

        val artistId = lidarrArtistId
            ?: return ApiResult.Error(Exception("Artist was added but Lidarr did not return its id"))

        // Lidarr populates albums asynchronously after an artist is added; poll briefly.
        var lidarrAlbumId: Int? = null
        for (attempt in 1..5) {
            when (val albumsResult = getLibraryAlbumsForArtist(artistId)) {
                is ApiResult.Success -> {
                    lidarrAlbumId = albumsResult.data
                        .firstOrNull { it.foreignAlbumId == album.foreignAlbumId }
                        ?.id?.takeIf { it > 0 }
                }
                is ApiResult.Error -> { /* transient while artist metadata refreshes; retry */ }
                else -> {}
            }
            if (lidarrAlbumId != null) break
            delay(2000L * attempt)
        }

        if (lidarrAlbumId == null) {
            return ApiResult.Error(
                Exception(
                    "Artist added to Lidarr, but the album was not found yet. " +
                        "It may appear once Lidarr finishes refreshing the artist."
                )
            )
        }
        return monitorAndSearchAlbum(album, lidarrAlbumId)
    }

    private suspend fun monitorAndSearchAlbum(album: MusicAlbum, lidarrAlbumId: Int): ApiResult<MusicAlbum> {
        when (val monitorResult = monitorAlbums(listOf(lidarrAlbumId), monitored = true)) {
            is ApiResult.Error -> return monitorResult
            else -> {}
        }
        if (config.lidarrSearchOnAdd) {
            // Search failures are non-fatal: the album is monitored either way.
            when (val searchResult = runAlbumSearch(listOf(lidarrAlbumId))) {
                is ApiResult.Error -> Log.w(TAG, "AlbumSearch command failed: ${searchResult.exception.message}")
                else -> {}
            }
        }
        return ApiResult.Success(
            album.copy(
                lidarrId = lidarrAlbumId,
                monitored = true,
                inLibrary = true,
                status = MusicRequestStatus.PROCESSING
            )
        )
    }

    /** Direct-add an artist to Lidarr using the configured defaults. */
    suspend fun directAddArtist(artist: MusicArtist): ApiResult<MusicArtist> {
        if (artist.lidarrId != null && artist.lidarrId > 0) {
            return ApiResult.Success(artist)
        }
        val lookup = LidarrArtistLookupResult(
            artistName = artist.name,
            foreignArtistId = artist.foreignArtistId
        )
        return when (val added = addArtist(lookup)) {
            is ApiResult.Success -> ApiResult.Success(
                artist.copy(
                    lidarrId = added.data.id.takeIf { it > 0 },
                    monitored = true,
                    inLibrary = true,
                    status = MusicRequestStatus.PROCESSING
                )
            )
            is ApiResult.Error -> added
            else -> ApiResult.Error(Exception("Unexpected loading state"))
        }
    }

    // -------------------------------------------------------------------------
    // MusicSeerr: requests
    // -------------------------------------------------------------------------

    suspend fun requestAlbumViaMusicSeerr(album: MusicAlbum): ApiResult<MusicRequest> {
        if (config.getMode() != MusicBackendMode.MUSICSEERR) {
            return ApiResult.Error(Exception("MusicSeerr mode is not enabled"))
        }
        val payload = MusicApi.buildMusicSeerrAlbumRequestPayload(album)
        return when (val result = executeCall<String>("request", HttpMethod.Post, payload)) {
            is ApiResult.Success -> {
                val requestId = try {
                    (MusicApi.json.parseToJsonElement(result.data) as? JsonObject)
                        ?.get("id")?.jsonPrimitive?.intOrNull
                } catch (_: Exception) {
                    null
                }
                ApiResult.Success(
                    MusicRequest(
                        id = requestId,
                        foreignAlbumId = album.foreignAlbumId,
                        foreignArtistId = album.foreignArtistId,
                        title = album.title,
                        artistName = album.artistName,
                        coverUrl = album.coverUrl,
                        status = MusicRequestStatus.PENDING
                    )
                )
            }
            is ApiResult.Error -> result
            else -> ApiResult.Error(Exception("Unexpected loading state"))
        }
    }
}
