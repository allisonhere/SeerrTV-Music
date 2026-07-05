package ca.devmesh.seerrtv.music

import ca.devmesh.seerrtv.data.MusicApi
import ca.devmesh.seerrtv.model.LidarrAlbumLookupResult
import ca.devmesh.seerrtv.model.LidarrArtistLookupResult
import ca.devmesh.seerrtv.model.LidarrMetadataProfile
import ca.devmesh.seerrtv.model.LidarrQualityProfile
import ca.devmesh.seerrtv.model.LidarrRootFolder
import ca.devmesh.seerrtv.model.MusicRequestStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parses realistic Lidarr v1 JSON samples (including unknown fields, which Lidarr
 * responses are full of) through the shared lenient Json instance.
 */
class LidarrParsingTest {

    @Test
    fun parseRootFolders() {
        val body = """
            [
              {"id":1,"path":"/music","accessible":true,"freeSpace":52428800000,
               "unmappedFolders":[{"name":"x","path":"/music/x"}],"totalSpace":100000},
              {"id":2,"path":"/music2","accessible":false}
            ]
        """.trimIndent()
        val folders = MusicApi.json.decodeFromString<List<LidarrRootFolder>>(body)
        assertEquals(2, folders.size)
        assertEquals("/music", folders[0].path)
        assertEquals(52428800000L, folders[0].freeSpace)
        assertFalse(folders[1].accessible)
        assertNull(folders[1].freeSpace)
    }

    @Test
    fun parseQualityAndMetadataProfiles() {
        val quality = """
            [{"id":1,"name":"Lossless","upgradeAllowed":true,"cutoff":1003,"items":[{"quality":{"id":1}}]}]
        """.trimIndent()
        val metadata = """
            [{"id":1,"name":"Standard","primaryAlbumTypes":[{"albumType":{"id":1},"allowed":true}]}]
        """.trimIndent()
        val q = MusicApi.json.decodeFromString<List<LidarrQualityProfile>>(quality)
        val m = MusicApi.json.decodeFromString<List<LidarrMetadataProfile>>(metadata)
        assertEquals("Lossless", q.single().name)
        assertEquals("Standard", m.single().name)
    }

    @Test
    fun parseArtistLookup_notInLibrary() {
        val body = """
            [{
              "artistName":"Daft Punk",
              "foreignArtistId":"056e4f3e-d505-4dad-8ec1-d04f521cbb56",
              "overview":"French electronic duo",
              "artistType":"Group",
              "genres":["electronic"],
              "images":[
                {"coverType":"poster","url":"/poster.jpg","remoteUrl":"https://img/poster.jpg"},
                {"coverType":"fanart","remoteUrl":"https://img/fanart.jpg"}
              ],
              "statistics":{"albumCount":4,"trackFileCount":0},
              "monitored":false,
              "cleanName":"daftpunk"
            }]
        """.trimIndent()
        val results = MusicApi.json.decodeFromString<List<LidarrArtistLookupResult>>(body)
        val artist = results.single().toMusicArtist()
        assertEquals("Daft Punk", artist.name)
        assertEquals("056e4f3e-d505-4dad-8ec1-d04f521cbb56", artist.foreignArtistId)
        assertFalse(artist.inLibrary)
        assertNull(artist.lidarrId)
        assertEquals("https://img/poster.jpg", artist.posterUrl)
        assertEquals("https://img/fanart.jpg", artist.fanartUrl)
        assertEquals(MusicRequestStatus.NONE, artist.status)
        assertEquals(4, artist.albumCount)
    }

    @Test
    fun parseArtistLookup_inLibraryWithFiles_isAvailable() {
        val body = """
            [{
              "id":12,
              "artistName":"Radiohead",
              "foreignArtistId":"a74b1b7f-71a5-4011-9441-d0b5e4122711",
              "monitored":true,
              "statistics":{"albumCount":9,"trackFileCount":90}
            }]
        """.trimIndent()
        val artist = MusicApi.json.decodeFromString<List<LidarrArtistLookupResult>>(body)
            .single().toMusicArtist()
        assertTrue(artist.inLibrary)
        assertEquals(12, artist.lidarrId)
        assertEquals(MusicRequestStatus.AVAILABLE, artist.status)
    }

    @Test
    fun parseAlbumLookup_notInLibrary() {
        val body = """
            [{
              "title":"Discovery",
              "foreignAlbumId":"47c66d33-fd52-3fd7-98df-6a1876a8e159",
              "albumType":"Album",
              "releaseDate":"2001-03-07T00:00:00Z",
              "images":[{"coverType":"cover","remoteUrl":"https://img/cover.jpg"}],
              "artist":{
                "artistName":"Daft Punk",
                "foreignArtistId":"056e4f3e-d505-4dad-8ec1-d04f521cbb56"
              },
              "monitored":false
            }]
        """.trimIndent()
        val album = MusicApi.json.decodeFromString<List<LidarrAlbumLookupResult>>(body)
            .single().toMusicAlbum()
        assertEquals("Discovery", album.title)
        assertEquals("Daft Punk", album.artistName)
        assertEquals("056e4f3e-d505-4dad-8ec1-d04f521cbb56", album.foreignArtistId)
        assertEquals("https://img/cover.jpg", album.coverUrl)
        assertEquals("2001", album.year)
        assertFalse(album.inLibrary)
        assertEquals(MusicRequestStatus.NONE, album.status)
    }

    @Test
    fun parseAlbumLookup_inLibraryStatuses() {
        val complete = """
            [{"id":7,"title":"OK Computer","foreignAlbumId":"mbid-1","monitored":true,
              "statistics":{"trackCount":12,"trackFileCount":12}}]
        """.trimIndent()
        val partial = """
            [{"id":8,"title":"Kid A","foreignAlbumId":"mbid-2","monitored":true,
              "statistics":{"trackCount":10,"trackFileCount":4}}]
        """.trimIndent()
        val monitoredOnly = """
            [{"id":9,"title":"Amnesiac","foreignAlbumId":"mbid-3","monitored":true,
              "statistics":{"trackCount":11,"trackFileCount":0}}]
        """.trimIndent()

        assertEquals(
            MusicRequestStatus.AVAILABLE,
            MusicApi.json.decodeFromString<List<LidarrAlbumLookupResult>>(complete).single().toMusicAlbum().status
        )
        assertEquals(
            MusicRequestStatus.PARTIALLY_AVAILABLE,
            MusicApi.json.decodeFromString<List<LidarrAlbumLookupResult>>(partial).single().toMusicAlbum().status
        )
        assertEquals(
            MusicRequestStatus.PROCESSING,
            MusicApi.json.decodeFromString<List<LidarrAlbumLookupResult>>(monitoredOnly).single().toMusicAlbum().status
        )
    }

    @Test
    fun parseMusicSeerrSearchResponse_mapsArtistsAndAlbums() {
        val body = """
            {
              "totalResults": 2,
              "results": [
                {"mediaType":"artist","foreignArtistId":"mb-artist-1","artistName":"Daft Punk",
                 "posterPath":"https://img/dp.jpg","mediaInfo":{"status":5}},
                {"mediaType":"album","foreignAlbumId":"mb-album-1","title":"Discovery",
                 "artistName":"Daft Punk","releaseDate":"2001-03-07","mediaInfo":{"status":2}}
              ]
            }
        """.trimIndent()
        val parsed = MusicApi.parseMusicSeerrSearchResponse(body)
        assertEquals(1, parsed.artists.size)
        assertEquals(1, parsed.albums.size)
        assertEquals(2, parsed.totalResults)
        assertEquals(MusicRequestStatus.AVAILABLE, parsed.artists[0].status)
        assertEquals(MusicRequestStatus.PENDING, parsed.albums[0].status)
    }

    @Test
    fun parseMusicSeerrSearchResponse_toleratesGarbage() {
        assertEquals(0, MusicApi.parseMusicSeerrSearchResponse("not json").totalResults)
        assertEquals(0, MusicApi.parseMusicSeerrSearchResponse("{}").totalResults)
        assertEquals(0, MusicApi.parseMusicSeerrSearchResponse("""{"results":[{"junk":true}]}""").totalResults)
    }
}
