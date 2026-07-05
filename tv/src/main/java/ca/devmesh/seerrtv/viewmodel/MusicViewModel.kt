package ca.devmesh.seerrtv.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.data.MusicApiService
import ca.devmesh.seerrtv.model.LidarrMetadataProfile
import ca.devmesh.seerrtv.model.LidarrQualityProfile
import ca.devmesh.seerrtv.model.LidarrRootFolder
import ca.devmesh.seerrtv.model.MusicAlbum
import ca.devmesh.seerrtv.model.MusicArtist
import ca.devmesh.seerrtv.model.MusicBackendMode
import ca.devmesh.seerrtv.model.MusicConfig
import ca.devmesh.seerrtv.model.MusicRequest
import ca.devmesh.seerrtv.model.MusicRequestStatus
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class MusicViewModel @Inject constructor(
    private val musicApiService: MusicApiService,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    private companion object {
        const val TAG = "MusicViewModel"
        const val SEARCH_DEBOUNCE_MS = 400L
    }

    // ------------------------------------------------------------------ config

    private val _musicConfig = MutableStateFlow(SharedPreferencesUtil.getMusicConfig(appContext))
    val musicConfig: StateFlow<MusicConfig> = _musicConfig.asStateFlow()

    sealed class ConnectionTestState {
        data object Idle : ConnectionTestState()
        data object Testing : ConnectionTestState()
        data class Success(val serverName: String?, val version: String?) : ConnectionTestState()
        data class Error(val message: String) : ConnectionTestState()
    }

    private val _connectionTestState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val connectionTestState: StateFlow<ConnectionTestState> = _connectionTestState.asStateFlow()

    private val _rootFolders = MutableStateFlow<List<LidarrRootFolder>>(emptyList())
    val rootFolders: StateFlow<List<LidarrRootFolder>> = _rootFolders.asStateFlow()

    private val _qualityProfiles = MutableStateFlow<List<LidarrQualityProfile>>(emptyList())
    val qualityProfiles: StateFlow<List<LidarrQualityProfile>> = _qualityProfiles.asStateFlow()

    private val _metadataProfiles = MutableStateFlow<List<LidarrMetadataProfile>>(emptyList())
    val metadataProfiles: StateFlow<List<LidarrMetadataProfile>> = _metadataProfiles.asStateFlow()

    fun isMusicEnabled(): Boolean = _musicConfig.value.isMusicEnabled()

    /**
     * Persist a new music config and point the API service at it.
     * The Seerr movie/TV config is deliberately untouched.
     */
    fun saveMusicConfig(config: MusicConfig) {
        SharedPreferencesUtil.saveMusicConfig(appContext, config)
        musicApiService.updateConfig(config)
        _musicConfig.value = config
    }

    /**
     * Tests connectivity with [candidate] (without persisting it) and, on success in
     * Lidarr mode, loads root folders and profiles so the user can pick defaults.
     */
    fun testConnection(candidate: MusicConfig) {
        _connectionTestState.value = ConnectionTestState.Testing
        musicApiService.updateConfig(candidate)
        viewModelScope.launch {
            when (val result = musicApiService.testConnection()) {
                is MusicApiService.MusicValidationResult.Success -> {
                    _connectionTestState.value =
                        ConnectionTestState.Success(result.serverName, result.version)
                    if (candidate.getMode() == MusicBackendMode.LIDARR) {
                        loadLidarrDefaults()
                    }
                }
                is MusicApiService.MusicValidationResult.Error -> {
                    _connectionTestState.value = ConnectionTestState.Error(result.message)
                }
            }
        }
    }

    fun resetConnectionTestState() {
        _connectionTestState.value = ConnectionTestState.Idle
        // Restore the service to the persisted config in case a test left an unsaved one active.
        musicApiService.updateConfig(_musicConfig.value)
    }

    private suspend fun loadLidarrDefaults() {
        when (val result = musicApiService.getRootFolders()) {
            is ApiResult.Success -> _rootFolders.value = result.data
            is ApiResult.Error -> Log.e(TAG, "Failed to load root folders: ${result.exception.message}")
            else -> {}
        }
        when (val result = musicApiService.getQualityProfiles()) {
            is ApiResult.Success -> _qualityProfiles.value = result.data
            is ApiResult.Error -> Log.e(TAG, "Failed to load quality profiles: ${result.exception.message}")
            else -> {}
        }
        when (val result = musicApiService.getMetadataProfiles()) {
            is ApiResult.Success -> _metadataProfiles.value = result.data
            is ApiResult.Error -> Log.e(TAG, "Failed to load metadata profiles: ${result.exception.message}")
            else -> {}
        }
    }

    // ------------------------------------------------------------------ search

    enum class MusicSearchTab { ARTISTS, ALBUMS }

    private val _searchTab = MutableStateFlow(MusicSearchTab.ARTISTS)
    val searchTab: StateFlow<MusicSearchTab> = _searchTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _artistResults = MutableStateFlow<List<MusicArtist>>(emptyList())
    val artistResults: StateFlow<List<MusicArtist>> = _artistResults.asStateFlow()

    private val _albumResults = MutableStateFlow<List<MusicAlbum>>(emptyList())
    val albumResults: StateFlow<List<MusicAlbum>> = _albumResults.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private var searchJob: Job? = null

    fun setSearchTab(tab: MusicSearchTab) {
        if (_searchTab.value == tab) return
        _searchTab.value = tab
        if (_searchQuery.value.isNotBlank()) {
            performSearch(debounce = false)
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        performSearch(debounce = true)
    }

    private fun performSearch(debounce: Boolean) {
        searchJob?.cancel()
        val query = _searchQuery.value.trim()
        if (query.isBlank()) {
            _artistResults.value = emptyList()
            _albumResults.value = emptyList()
            _searchError.value = null
            _isSearching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            _isSearching.value = true
            _searchError.value = null
            when (_searchTab.value) {
                MusicSearchTab.ARTISTS -> {
                    when (val result = musicApiService.searchArtists(query)) {
                        is ApiResult.Success -> _artistResults.value = result.data
                        is ApiResult.Error -> _searchError.value = result.exception.message
                        else -> {}
                    }
                }
                MusicSearchTab.ALBUMS -> {
                    when (val result = musicApiService.searchAlbums(query)) {
                        is ApiResult.Success -> _albumResults.value = applyLocalRequestStatus(result.data)
                        is ApiResult.Error -> _searchError.value = result.exception.message
                        else -> {}
                    }
                }
            }
            _isSearching.value = false
        }
    }

    // ------------------------------------------------------------------ artist details

    private val _selectedArtist = MutableStateFlow<MusicArtist?>(null)
    val selectedArtist: StateFlow<MusicArtist?> = _selectedArtist.asStateFlow()

    private val _artistAlbums = MutableStateFlow<List<MusicAlbum>>(emptyList())
    val artistAlbums: StateFlow<List<MusicAlbum>> = _artistAlbums.asStateFlow()

    private val _isLoadingArtist = MutableStateFlow(false)
    val isLoadingArtist: StateFlow<Boolean> = _isLoadingArtist.asStateFlow()

    fun openArtist(artist: MusicArtist) {
        _selectedArtist.value = artist
        _artistAlbums.value = emptyList()
        _isLoadingArtist.value = true
        viewModelScope.launch {
            when (val result = musicApiService.getAlbumsForArtist(artist)) {
                is ApiResult.Success -> _artistAlbums.value = applyLocalRequestStatus(result.data)
                is ApiResult.Error -> Log.e(TAG, "Failed to load artist albums: ${result.exception.message}")
                else -> {}
            }
            _isLoadingArtist.value = false
        }
    }

    /** Look up the currently selected artist by MusicBrainz id (used on cold navigation). */
    fun findSelectedArtist(foreignArtistId: String): MusicArtist? =
        _selectedArtist.value?.takeIf { it.foreignArtistId == foreignArtistId }
            ?: _artistResults.value.firstOrNull { it.foreignArtistId == foreignArtistId }

    // ------------------------------------------------------------------ request / direct add

    sealed class MusicActionState {
        data object Idle : MusicActionState()
        data class InProgress(val foreignId: String) : MusicActionState()
        data class Done(val foreignId: String, val message: String) : MusicActionState()
        data class Failed(val foreignId: String, val message: String) : MusicActionState()
    }

    private val _actionState = MutableStateFlow<MusicActionState>(MusicActionState.Idle)
    val actionState: StateFlow<MusicActionState> = _actionState.asStateFlow()

    fun clearActionState() {
        _actionState.value = MusicActionState.Idle
    }

    /**
     * Primary album action:
     * - MusicSeerr mode: submit a request to the backend (pending approval).
     * - Direct Lidarr mode with direct add: add/monitor in Lidarr immediately ("Direct Add").
     * - Direct Lidarr mode without direct add: store a local pending request on this device.
     */
    fun requestAlbum(album: MusicAlbum) {
        val config = _musicConfig.value
        _actionState.value = MusicActionState.InProgress(album.foreignAlbumId)
        viewModelScope.launch {
            when (config.getMode()) {
                MusicBackendMode.MUSICSEERR -> {
                    when (val result = musicApiService.requestAlbumViaMusicSeerr(album)) {
                        is ApiResult.Success -> {
                            updateAlbumStatus(album.foreignAlbumId, MusicRequestStatus.PENDING)
                            _actionState.value = MusicActionState.Done(album.foreignAlbumId, "Request submitted")
                        }
                        is ApiResult.Error -> _actionState.value = MusicActionState.Failed(
                            album.foreignAlbumId,
                            result.exception.message ?: "Request failed"
                        )
                        else -> {}
                    }
                }
                MusicBackendMode.LIDARR -> {
                    if (config.lidarrDirectAdd) {
                        when (val result = musicApiService.directAddAlbum(album)) {
                            is ApiResult.Success -> {
                                updateAlbumStatus(album.foreignAlbumId, result.data.status)
                                _actionState.value = MusicActionState.Done(album.foreignAlbumId, "Added to Lidarr")
                            }
                            is ApiResult.Error -> _actionState.value = MusicActionState.Failed(
                                album.foreignAlbumId,
                                result.exception.message ?: "Direct add failed"
                            )
                            else -> {}
                        }
                    } else {
                        SharedPreferencesUtil.addLocalMusicRequest(
                            appContext,
                            MusicRequest(
                                foreignAlbumId = album.foreignAlbumId,
                                foreignArtistId = album.foreignArtistId,
                                title = album.title,
                                artistName = album.artistName,
                                coverUrl = album.coverUrl,
                                status = MusicRequestStatus.PENDING,
                                createdAt = System.currentTimeMillis().toString(),
                                isLocal = true
                            )
                        )
                        updateAlbumStatus(album.foreignAlbumId, MusicRequestStatus.PENDING)
                        _actionState.value = MusicActionState.Done(
                            album.foreignAlbumId,
                            "Saved as local request (no request backend in Direct Lidarr Mode)"
                        )
                    }
                }
                MusicBackendMode.SEERR -> {
                    _actionState.value = MusicActionState.Failed(album.foreignAlbumId, "Music mode is not enabled")
                }
            }
        }
    }

    /** Direct-add an entire artist to Lidarr (Direct Lidarr Mode only). */
    fun directAddArtist(artist: MusicArtist) {
        val config = _musicConfig.value
        if (config.getMode() != MusicBackendMode.LIDARR || !config.lidarrDirectAdd) {
            _actionState.value = MusicActionState.Failed(
                artist.foreignArtistId,
                "Direct add is only available in Direct Lidarr Mode"
            )
            return
        }
        _actionState.value = MusicActionState.InProgress(artist.foreignArtistId)
        viewModelScope.launch {
            when (val result = musicApiService.directAddArtist(artist)) {
                is ApiResult.Success -> {
                    val updated = result.data
                    if (_selectedArtist.value?.foreignArtistId == artist.foreignArtistId) {
                        _selectedArtist.value = updated
                    }
                    _artistResults.value = _artistResults.value.map {
                        if (it.foreignArtistId == artist.foreignArtistId) updated else it
                    }
                    _actionState.value = MusicActionState.Done(artist.foreignArtistId, "Artist added to Lidarr")
                }
                is ApiResult.Error -> _actionState.value = MusicActionState.Failed(
                    artist.foreignArtistId,
                    result.exception.message ?: "Direct add failed"
                )
                else -> {}
            }
        }
    }

    // ------------------------------------------------------------------ local requests

    fun getLocalRequests(): List<MusicRequest> =
        SharedPreferencesUtil.getLocalMusicRequests(appContext)

    private fun applyLocalRequestStatus(albums: List<MusicAlbum>): List<MusicAlbum> {
        val local = getLocalRequests()
        if (local.isEmpty()) return albums
        val pendingIds = local.mapNotNull { it.foreignAlbumId }.toSet()
        return albums.map { album ->
            if (album.status == MusicRequestStatus.NONE && album.foreignAlbumId in pendingIds) {
                album.copy(status = MusicRequestStatus.PENDING)
            } else {
                album
            }
        }
    }

    private fun updateAlbumStatus(foreignAlbumId: String, status: MusicRequestStatus) {
        _albumResults.value = _albumResults.value.map {
            if (it.foreignAlbumId == foreignAlbumId) it.copy(status = status) else it
        }
        _artistAlbums.value = _artistAlbums.value.map {
            if (it.foreignAlbumId == foreignAlbumId) it.copy(status = status) else it
        }
    }
}
