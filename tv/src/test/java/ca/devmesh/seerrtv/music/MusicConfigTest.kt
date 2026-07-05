package ca.devmesh.seerrtv.music

import ca.devmesh.seerrtv.data.MusicApi
import ca.devmesh.seerrtv.model.LidarrMonitorOption
import ca.devmesh.seerrtv.model.MusicBackendMode
import ca.devmesh.seerrtv.model.MusicConfig
import ca.devmesh.seerrtv.model.MusicRequestStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Migration-safety tests: the default music config must leave the app in the
 * existing Seerr movie/TV mode with music disabled, and unknown stored values
 * must never crash config loading.
 */
class MusicConfigTest {

    @Test
    fun defaultConfig_isSeerrModeWithMusicDisabled() {
        val config = MusicConfig()
        assertEquals(MusicBackendMode.SEERR, config.getMode())
        assertFalse(config.isMusicEnabled())
        assertEquals("", config.activeBaseUrl())
        assertEquals("", config.activeApiKey())
    }

    @Test
    fun backendMode_unknownKeysFallBackToSeerr() {
        assertEquals(MusicBackendMode.SEERR, MusicBackendMode.fromKey(null))
        assertEquals(MusicBackendMode.SEERR, MusicBackendMode.fromKey(""))
        assertEquals(MusicBackendMode.SEERR, MusicBackendMode.fromKey("bogus"))
        assertEquals(MusicBackendMode.LIDARR, MusicBackendMode.fromKey("LIDARR"))
        assertEquals(MusicBackendMode.MUSICSEERR, MusicBackendMode.fromKey("musicseerr"))
    }

    @Test
    fun monitorOption_unknownKeysFallBackToNone() {
        assertEquals(LidarrMonitorOption.NONE, LidarrMonitorOption.fromKey(null))
        assertEquals(LidarrMonitorOption.NONE, LidarrMonitorOption.fromKey("weird"))
        assertEquals(LidarrMonitorOption.ALL, LidarrMonitorOption.fromKey("all"))
        assertEquals(LidarrMonitorOption.FUTURE, LidarrMonitorOption.fromKey("Future"))
    }

    @Test
    fun config_decodesFromMinimalAndUnknownFieldJson() {
        // Empty object -> all defaults (as if a future version added fields).
        val empty = MusicApi.json.decodeFromString<MusicConfig>("{}")
        assertEquals(MusicBackendMode.SEERR, empty.getMode())

        // Unknown extra fields must be ignored.
        val withExtras = MusicApi.json.decodeFromString<MusicConfig>(
            """{"mode":"lidarr","lidarr_base_url":"http://lidarr:8686","future_field":123}"""
        )
        assertEquals(MusicBackendMode.LIDARR, withExtras.getMode())
        assertEquals("http://lidarr:8686", withExtras.activeBaseUrl())
    }

    @Test
    fun config_roundTripsThroughJson() {
        val original = MusicConfig(
            mode = MusicBackendMode.LIDARR.key,
            lidarrBaseUrl = "http://lidarr:8686",
            lidarrApiKey = "key",
            lidarrRootFolderPath = "/music",
            lidarrQualityProfileId = 3,
            lidarrMetadataProfileId = 2,
            lidarrMonitorOption = LidarrMonitorOption.MISSING.key,
            lidarrSearchOnAdd = false,
            lidarrDirectAdd = false
        )
        val decoded = MusicApi.json.decodeFromString<MusicConfig>(
            MusicApi.json.encodeToString(MusicConfig.serializer(), original)
        )
        assertEquals(original, decoded)
        assertTrue(decoded.isMusicEnabled())
        assertEquals(LidarrMonitorOption.MISSING, decoded.getMonitorOption())
    }

    @Test
    fun activeBaseUrlAndKey_followMode() {
        val config = MusicConfig(
            mode = MusicBackendMode.MUSICSEERR.key,
            musicSeerrBaseUrl = "https://musicseerr.example.com",
            musicSeerrApiKey = "ms-key",
            lidarrBaseUrl = "http://lidarr:8686",
            lidarrApiKey = "lidarr-key"
        )
        assertEquals("https://musicseerr.example.com", config.activeBaseUrl())
        assertEquals("ms-key", config.activeApiKey())

        val lidarr = config.copy(mode = MusicBackendMode.LIDARR.key)
        assertEquals("http://lidarr:8686", lidarr.activeBaseUrl())
        assertEquals("lidarr-key", lidarr.activeApiKey())
    }

    @Test
    fun requestStatus_mappingFromSeerrIntegers() {
        assertEquals(MusicRequestStatus.PENDING, MusicRequestStatus.fromRequestStatusInt(1))
        assertEquals(MusicRequestStatus.APPROVED, MusicRequestStatus.fromRequestStatusInt(2))
        assertEquals(MusicRequestStatus.DECLINED, MusicRequestStatus.fromRequestStatusInt(3))
        assertEquals(MusicRequestStatus.NONE, MusicRequestStatus.fromRequestStatusInt(null))
        assertEquals(MusicRequestStatus.NONE, MusicRequestStatus.fromRequestStatusInt(99))

        assertEquals(MusicRequestStatus.PENDING, MusicRequestStatus.fromMediaStatusInt(2))
        assertEquals(MusicRequestStatus.PROCESSING, MusicRequestStatus.fromMediaStatusInt(3))
        assertEquals(MusicRequestStatus.PARTIALLY_AVAILABLE, MusicRequestStatus.fromMediaStatusInt(4))
        assertEquals(MusicRequestStatus.AVAILABLE, MusicRequestStatus.fromMediaStatusInt(5))
        assertEquals(MusicRequestStatus.NONE, MusicRequestStatus.fromMediaStatusInt(null))
    }
}
