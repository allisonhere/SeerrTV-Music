package ca.devmesh.seerrtv.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Which backend serves music requests.
 *
 * SEERR is the default and means "no music backend configured" — the app behaves
 * exactly as before (movie/TV via Seerr/Jellyseerr/Overseerr). Music modes are
 * additive: the existing Seerr config is never touched by music configuration.
 */
enum class MusicBackendMode(val key: String) {
    /** Movie/TV only (existing Seerr/Jellyseerr/Overseerr behavior). Music disabled. */
    SEERR("seerr"),

    /** A MusicSeerr-compatible request backend (multi-user request/approval workflow). */
    MUSICSEERR("musicseerr"),

    /**
     * Direct Lidarr Mode ("Direct Add"): the app talks straight to a Lidarr server.
     * There is no approval backend — adds go directly into Lidarr, or are stored as
     * local pending requests for non-admin use.
     */
    LIDARR("lidarr");

    companion object {
        /** Safe parse: unknown/missing values fall back to SEERR so legacy configs never break. */
        fun fromKey(key: String?): MusicBackendMode =
            entries.find { it.key.equals(key, ignoreCase = true) } ?: SEERR
    }
}

/** How Lidarr should monitor a newly added artist/album. Mirrors Lidarr addOptions.monitor. */
enum class LidarrMonitorOption(val key: String) {
    ALL("all"),
    FUTURE("future"),
    MISSING("missing"),
    EXISTING("existing"),
    FIRST("first"),
    LATEST("latest"),
    NONE("none");

    companion object {
        fun fromKey(key: String?): LidarrMonitorOption =
            entries.find { it.key.equals(key, ignoreCase = true) } ?: NONE
    }
}

/**
 * Music backend configuration, persisted as one JSON blob in SharedPreferences
 * (separate key from the Seerr config so existing installs are unaffected).
 */
@Serializable
data class MusicConfig(
    val mode: String = MusicBackendMode.SEERR.key,
    // MusicSeerr-compatible backend
    @SerialName("musicseerr_base_url") val musicSeerrBaseUrl: String = "",
    @SerialName("musicseerr_api_key") val musicSeerrApiKey: String = "",
    // Direct Lidarr
    @SerialName("lidarr_base_url") val lidarrBaseUrl: String = "",
    @SerialName("lidarr_api_key") val lidarrApiKey: String = "",
    @SerialName("lidarr_root_folder") val lidarrRootFolderPath: String = "",
    @SerialName("lidarr_quality_profile_id") val lidarrQualityProfileId: Int = 0,
    @SerialName("lidarr_metadata_profile_id") val lidarrMetadataProfileId: Int = 0,
    @SerialName("lidarr_monitor_option") val lidarrMonitorOption: String = LidarrMonitorOption.ALL.key,
    @SerialName("lidarr_search_on_add") val lidarrSearchOnAdd: Boolean = true,
    /** When false, non-admin flow: "requests" are stored locally instead of added to Lidarr. */
    @SerialName("lidarr_direct_add") val lidarrDirectAdd: Boolean = true
) {
    fun getMode(): MusicBackendMode = MusicBackendMode.fromKey(mode)
    fun getMonitorOption(): LidarrMonitorOption = LidarrMonitorOption.fromKey(lidarrMonitorOption)
    fun isMusicEnabled(): Boolean = getMode() != MusicBackendMode.SEERR

    /** Base URL of whichever backend is active for the current mode. */
    fun activeBaseUrl(): String = when (getMode()) {
        MusicBackendMode.MUSICSEERR -> musicSeerrBaseUrl
        MusicBackendMode.LIDARR -> lidarrBaseUrl
        MusicBackendMode.SEERR -> ""
    }

    fun activeApiKey(): String = when (getMode()) {
        MusicBackendMode.MUSICSEERR -> musicSeerrApiKey
        MusicBackendMode.LIDARR -> lidarrApiKey
        MusicBackendMode.SEERR -> ""
    }
}

/**
 * Request/availability state for a music item, unified across backends:
 * MusicSeerr request states and Lidarr library/monitor states both map here.
 */
enum class MusicRequestStatus {
    NONE,
    PENDING,
    APPROVED,
    DECLINED,
    PROCESSING,
    PARTIALLY_AVAILABLE,
    AVAILABLE;

    companion object {
        /** Seerr-style request status int (1 pending, 2 approved, 3 declined). */
        fun fromRequestStatusInt(value: Int?): MusicRequestStatus = when (value) {
            1 -> PENDING
            2 -> APPROVED
            3 -> DECLINED
            else -> NONE
        }

        /** Seerr-style media status int (2 pending, 3 processing, 4 partial, 5 available). */
        fun fromMediaStatusInt(value: Int?): MusicRequestStatus = when (value) {
            2 -> PENDING
            3 -> PROCESSING
            4 -> PARTIALLY_AVAILABLE
            5 -> AVAILABLE
            else -> NONE
        }
    }
}

// -----------------------------------------------------------------------------
// App-facing music models (backend-agnostic; built from Lidarr or MusicSeerr data)
// -----------------------------------------------------------------------------

@Serializable
data class MusicArtist(
    /** MusicBrainz artist id — the stable cross-backend identifier. */
    val foreignArtistId: String,
    val name: String,
    val overview: String? = null,
    val disambiguation: String? = null,
    val artistType: String? = null,
    val genres: List<String> = emptyList(),
    val posterUrl: String? = null,
    val fanartUrl: String? = null,
    /** Lidarr database id when the artist exists in the library (null/0 otherwise). */
    val lidarrId: Int? = null,
    val monitored: Boolean = false,
    val inLibrary: Boolean = false,
    val albumCount: Int? = null,
    val status: MusicRequestStatus = MusicRequestStatus.NONE
)

@Serializable
data class MusicAlbum(
    /** MusicBrainz release-group id. */
    val foreignAlbumId: String,
    val title: String,
    val artistName: String? = null,
    /** MusicBrainz artist id of the album artist, when known. */
    val foreignArtistId: String? = null,
    val overview: String? = null,
    val albumType: String? = null,
    val releaseDate: String? = null,
    val coverUrl: String? = null,
    val trackCount: Int? = null,
    /** Lidarr database id when the album exists in the library. */
    val lidarrId: Int? = null,
    val lidarrArtistId: Int? = null,
    val monitored: Boolean = false,
    val inLibrary: Boolean = false,
    /** Percent of tracks on disk (Lidarr statistics), when known. */
    val percentOfTracks: Double? = null,
    val status: MusicRequestStatus = MusicRequestStatus.NONE
) {
    val year: String?
        get() = releaseDate?.take(4)?.takeIf { it.length == 4 }
}

@Serializable
data class MusicTrack(
    val title: String,
    val trackNumber: Int? = null,
    val durationMs: Int? = null,
    val hasFile: Boolean = false
)

/** A music request as seen by the app (MusicSeerr request or a local Direct-Lidarr pending entry). */
@Serializable
data class MusicRequest(
    val id: Int? = null,
    val foreignAlbumId: String? = null,
    val foreignArtistId: String? = null,
    val title: String,
    val artistName: String? = null,
    val coverUrl: String? = null,
    val status: MusicRequestStatus = MusicRequestStatus.PENDING,
    val requestedBy: String? = null,
    val createdAt: String? = null,
    /** True when this request only exists on this device (Direct Lidarr mode, no backend). */
    val isLocal: Boolean = false
)

@Serializable
data class MusicSearchResponse(
    val artists: List<MusicArtist> = emptyList(),
    val albums: List<MusicAlbum> = emptyList(),
    val totalResults: Int = 0
)

// -----------------------------------------------------------------------------
// Lidarr API v1 wire models. Fields are deliberately minimal + defaulted because
// Lidarr response shapes vary across versions; the shared Json ignores unknown keys.
// -----------------------------------------------------------------------------

@Serializable
data class LidarrSystemStatus(
    val appName: String? = null,
    val version: String? = null,
    val instanceName: String? = null
)

@Serializable
data class LidarrRootFolder(
    val id: Int,
    val path: String,
    val accessible: Boolean = true,
    val freeSpace: Long? = null
)

@Serializable
data class LidarrQualityProfile(
    val id: Int,
    val name: String
)

@Serializable
data class LidarrMetadataProfile(
    val id: Int,
    val name: String
)

@Serializable
data class LidarrImage(
    val coverType: String? = null,
    val url: String? = null,
    val remoteUrl: String? = null
)

@Serializable
data class LidarrArtistStatistics(
    val albumCount: Int? = null,
    val trackCount: Int? = null,
    val trackFileCount: Int? = null,
    val sizeOnDisk: Long? = null,
    val percentOfTracks: Double? = null
)

/** Result of GET /api/v1/artist/lookup (also the shape of library artists from GET /api/v1/artist). */
@Serializable
data class LidarrArtistLookupResult(
    val artistName: String = "",
    val foreignArtistId: String = "",
    val overview: String? = null,
    val disambiguation: String? = null,
    val artistType: String? = null,
    val status: String? = null,
    val ended: Boolean? = null,
    val images: List<LidarrImage> = emptyList(),
    val genres: List<String> = emptyList(),
    val statistics: LidarrArtistStatistics? = null,
    /** > 0 when the artist is already in the Lidarr library. */
    val id: Int = 0,
    val monitored: Boolean = false,
    val qualityProfileId: Int? = null,
    val metadataProfileId: Int? = null,
    val rootFolderPath: String? = null
) {
    fun isInLibrary(): Boolean = id > 0

    fun posterUrl(): String? =
        images.firstOrNull { it.coverType.equals("poster", ignoreCase = true) }
            ?.let { it.remoteUrl ?: it.url }
            ?: images.firstOrNull()?.let { it.remoteUrl ?: it.url }

    fun toMusicArtist(): MusicArtist = MusicArtist(
        foreignArtistId = foreignArtistId,
        name = artistName,
        overview = overview,
        disambiguation = disambiguation,
        artistType = artistType,
        genres = genres,
        posterUrl = posterUrl(),
        fanartUrl = images.firstOrNull { it.coverType.equals("fanart", ignoreCase = true) }
            ?.let { it.remoteUrl ?: it.url },
        lidarrId = id.takeIf { it > 0 },
        monitored = monitored,
        inLibrary = isInLibrary(),
        albumCount = statistics?.albumCount,
        status = when {
            isInLibrary() && (statistics?.trackFileCount ?: 0) > 0 -> MusicRequestStatus.AVAILABLE
            isInLibrary() && monitored -> MusicRequestStatus.PROCESSING
            isInLibrary() -> MusicRequestStatus.PENDING
            else -> MusicRequestStatus.NONE
        }
    )
}

@Serializable
data class LidarrAlbumStatistics(
    val trackCount: Int? = null,
    val trackFileCount: Int? = null,
    val totalTrackCount: Int? = null,
    val sizeOnDisk: Long? = null,
    val percentOfTracks: Double? = null
)

/** Nested artist object inside album lookup results. */
@Serializable
data class LidarrAlbumArtist(
    val id: Int = 0,
    val artistName: String = "",
    val foreignArtistId: String = "",
    val monitored: Boolean = false
)

/** Result of GET /api/v1/album/lookup (also the shape of library albums from GET /api/v1/album). */
@Serializable
data class LidarrAlbumLookupResult(
    val title: String = "",
    val foreignAlbumId: String = "",
    val overview: String? = null,
    val albumType: String? = null,
    val releaseDate: String? = null,
    val images: List<LidarrImage> = emptyList(),
    val statistics: LidarrAlbumStatistics? = null,
    val artist: LidarrAlbumArtist? = null,
    val artistId: Int? = null,
    /** > 0 when the album is already in the Lidarr library. */
    val id: Int = 0,
    val monitored: Boolean = false
) {
    fun isInLibrary(): Boolean = id > 0

    fun coverUrl(): String? =
        images.firstOrNull { it.coverType.equals("cover", ignoreCase = true) }
            ?.let { it.remoteUrl ?: it.url }
            ?: images.firstOrNull()?.let { it.remoteUrl ?: it.url }

    fun toMusicAlbum(): MusicAlbum {
        val filesOnDisk = statistics?.trackFileCount ?: 0
        val totalTracks = statistics?.trackCount ?: statistics?.totalTrackCount ?: 0
        return MusicAlbum(
            foreignAlbumId = foreignAlbumId,
            title = title,
            artistName = artist?.artistName?.takeIf { it.isNotBlank() },
            foreignArtistId = artist?.foreignArtistId?.takeIf { it.isNotBlank() },
            overview = overview,
            albumType = albumType,
            releaseDate = releaseDate,
            coverUrl = coverUrl(),
            trackCount = totalTracks.takeIf { it > 0 },
            lidarrId = id.takeIf { it > 0 },
            lidarrArtistId = (artistId ?: artist?.id)?.takeIf { it > 0 },
            monitored = monitored,
            inLibrary = isInLibrary(),
            percentOfTracks = statistics?.percentOfTracks,
            status = when {
                isInLibrary() && totalTracks > 0 && filesOnDisk >= totalTracks -> MusicRequestStatus.AVAILABLE
                isInLibrary() && filesOnDisk > 0 -> MusicRequestStatus.PARTIALLY_AVAILABLE
                isInLibrary() && monitored -> MusicRequestStatus.PROCESSING
                isInLibrary() -> MusicRequestStatus.PENDING
                else -> MusicRequestStatus.NONE
            }
        )
    }
}

/** Response of POST /api/v1/command. */
@Serializable
data class LidarrCommandResponse(
    val id: Int = 0,
    val name: String = "",
    val status: String? = null
)
