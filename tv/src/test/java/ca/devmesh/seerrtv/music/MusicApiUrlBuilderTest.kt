package ca.devmesh.seerrtv.music

import ca.devmesh.seerrtv.data.MusicApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MusicApiUrlBuilderTest {

    @Test
    fun buildApiUrl_appendsApiV1() {
        assertEquals("http://lidarr.local:8686/api/v1", MusicApi.buildApiUrl("http://lidarr.local:8686"))
    }

    @Test
    fun buildApiUrl_addsHttpSchemeWhenMissing() {
        assertEquals("http://lidarr.local:8686/api/v1", MusicApi.buildApiUrl("lidarr.local:8686"))
    }

    @Test
    fun buildApiUrl_keepsHttps() {
        assertEquals("https://music.example.com/api/v1", MusicApi.buildApiUrl("https://music.example.com"))
    }

    @Test
    fun buildApiUrl_stripsTrailingSlashes() {
        assertEquals("http://lidarr.local/api/v1", MusicApi.buildApiUrl("http://lidarr.local///"))
    }

    @Test
    fun buildApiUrl_doesNotDuplicateApiV1Suffix() {
        assertEquals("http://lidarr.local/api/v1", MusicApi.buildApiUrl("http://lidarr.local/api/v1"))
        assertEquals("http://lidarr.local/api/v1", MusicApi.buildApiUrl("http://lidarr.local/api/v1/"))
    }

    @Test
    fun buildApiUrl_keepsUrlBasePath() {
        assertEquals("http://host/lidarr/api/v1", MusicApi.buildApiUrl("http://host/lidarr"))
    }

    @Test
    fun buildApiUrl_collapsesWhitespace() {
        assertEquals("http://lidarr.local:8686/api/v1", MusicApi.buildApiUrl("  http://lidarr. local:8686 "))
    }

    @Test
    fun buildApiUrl_emptyInputGivesEmptyResult() {
        assertEquals("", MusicApi.buildApiUrl(""))
        assertEquals("", MusicApi.buildApiUrl("   "))
    }

    @Test
    fun validateBaseUrl_acceptsValidUrls() {
        assertNull(MusicApi.validateBaseUrl("http://lidarr.local:8686"))
        assertNull(MusicApi.validateBaseUrl("lidarr.local:8686"))
        assertNull(MusicApi.validateBaseUrl("https://music.example.com/lidarr"))
    }

    @Test
    fun validateBaseUrl_rejectsBlankAndInvalid() {
        assertNotNull(MusicApi.validateBaseUrl(""))
        assertNotNull(MusicApi.validateBaseUrl("   "))
        assertNotNull(MusicApi.validateBaseUrl("http://"))
    }

    @Test
    fun authHeaderName_matchesLidarrAndSeerrConvention() {
        assertEquals("X-Api-Key", MusicApi.API_KEY_HEADER)
    }

    @Test
    fun encodeQuery_encodesSpacesAndSpecials() {
        assertEquals("Daft+Punk", MusicApi.encodeQuery("Daft Punk"))
        assertEquals("AC%2FDC", MusicApi.encodeQuery("AC/DC"))
    }
}
