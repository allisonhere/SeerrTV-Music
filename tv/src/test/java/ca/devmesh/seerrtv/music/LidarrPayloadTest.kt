package ca.devmesh.seerrtv.music

import ca.devmesh.seerrtv.data.MusicApi
import ca.devmesh.seerrtv.model.LidarrArtistLookupResult
import ca.devmesh.seerrtv.model.LidarrMonitorOption
import ca.devmesh.seerrtv.model.MusicAlbum
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LidarrPayloadTest {

    private val artist = LidarrArtistLookupResult(
        artistName = "Daft Punk",
        foreignArtistId = "056e4f3e-d505-4dad-8ec1-d04f521cbb56"
    )

    @Test
    fun addArtistPayload_includesDefaultsAndAddOptions() {
        val payload = MusicApi.buildAddArtistPayload(
            artist = artist,
            rootFolderPath = "/music",
            qualityProfileId = 1,
            metadataProfileId = 2,
            monitorOption = LidarrMonitorOption.ALL,
            searchForMissingAlbums = true
        )
        assertEquals("Daft Punk", payload["artistName"]!!.jsonPrimitive.content)
        assertEquals(
            "056e4f3e-d505-4dad-8ec1-d04f521cbb56",
            payload["foreignArtistId"]!!.jsonPrimitive.content
        )
        assertEquals(1, payload["qualityProfileId"]!!.jsonPrimitive.int)
        assertEquals(2, payload["metadataProfileId"]!!.jsonPrimitive.int)
        assertEquals("/music", payload["rootFolderPath"]!!.jsonPrimitive.content)
        assertTrue(payload["monitored"]!!.jsonPrimitive.boolean)

        val addOptions = payload["addOptions"]!!.jsonObject
        assertEquals("all", addOptions["monitor"]!!.jsonPrimitive.content)
        assertTrue(addOptions["searchForMissingAlbums"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun addArtistPayload_monitorNoneIsUnmonitored() {
        val payload = MusicApi.buildAddArtistPayload(
            artist = artist,
            rootFolderPath = "/music",
            qualityProfileId = 1,
            metadataProfileId = 1,
            monitorOption = LidarrMonitorOption.NONE,
            searchForMissingAlbums = false
        )
        assertFalse(payload["monitored"]!!.jsonPrimitive.boolean)
        val addOptions = payload["addOptions"]!!.jsonObject
        assertEquals("none", addOptions["monitor"]!!.jsonPrimitive.content)
        assertFalse(addOptions["searchForMissingAlbums"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun monitorAlbumsPayload() {
        val payload = MusicApi.buildMonitorAlbumsPayload(listOf(3, 5), monitored = true)
        val ids = payload["albumIds"]!!.jsonArray.map { it.jsonPrimitive.int }
        assertEquals(listOf(3, 5), ids)
        assertTrue(payload["monitored"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun commandPayloads() {
        val albumSearch = MusicApi.buildAlbumSearchCommand(listOf(9))
        assertEquals("AlbumSearch", albumSearch["name"]!!.jsonPrimitive.content)
        assertEquals(9, albumSearch["albumIds"]!!.jsonArray.single().jsonPrimitive.int)

        val artistSearch = MusicApi.buildArtistSearchCommand(4)
        assertEquals("ArtistSearch", artistSearch["name"]!!.jsonPrimitive.content)
        assertEquals(4, artistSearch["artistId"]!!.jsonPrimitive.int)

        val refresh = MusicApi.buildRefreshArtistCommand(4)
        assertEquals("RefreshArtist", refresh["name"]!!.jsonPrimitive.content)

        val missing = MusicApi.buildMissingAlbumSearchCommand()
        assertEquals("MissingAlbumSearch", missing["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun musicSeerrRequestPayload() {
        val album = MusicAlbum(
            foreignAlbumId = "mb-album-1",
            title = "Discovery",
            artistName = "Daft Punk",
            foreignArtistId = "mb-artist-1"
        )
        val payload = MusicApi.buildMusicSeerrAlbumRequestPayload(album)
        assertEquals("music", payload["mediaType"]!!.jsonPrimitive.content)
        assertEquals("mb-album-1", payload["foreignAlbumId"]!!.jsonPrimitive.content)
        assertEquals("mb-artist-1", payload["foreignArtistId"]!!.jsonPrimitive.content)
        assertEquals("Discovery", payload["title"]!!.jsonPrimitive.content)
        assertEquals("Daft Punk", payload["artistName"]!!.jsonPrimitive.content)
    }
}
