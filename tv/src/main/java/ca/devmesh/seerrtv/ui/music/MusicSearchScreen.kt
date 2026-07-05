package ca.devmesh.seerrtv.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.viewmodel.MusicViewModel
import coil3.ImageLoader

/**
 * Music search screen: artist/album tabs, a search field, and a D-pad friendly
 * result grid. Music-only fields — no seasons, ratings, or trailers.
 */
@Composable
fun MusicSearchScreen(
    navController: NavController,
    viewModel: MusicViewModel,
    imageLoader: ImageLoader
) {
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchTab by viewModel.searchTab.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val artistResults by viewModel.artistResults.collectAsState()
    val albumResults by viewModel.albumResults.collectAsState()
    val searchError by viewModel.searchError.collectAsState()
    val musicConfig by viewModel.musicConfig.collectAsState()
    val actionState by viewModel.actionState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111827))
            .padding(horizontal = 48.dp, vertical = 24.dp)
    ) {
        Text(
            text = stringResource(R.string.musicSearch_title),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (!musicConfig.isMusicEnabled()) {
            Text(
                text = stringResource(R.string.music_notConfigured),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.7f)
            )
            return@Column
        }

        MusicTextField(
            value = searchQuery,
            onValueChange = { viewModel.onSearchQueryChanged(it) },
            label = stringResource(R.string.musicSearch_placeholder)
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MusicTabButton(
                text = stringResource(R.string.musicSearch_artists),
                isActive = searchTab == MusicViewModel.MusicSearchTab.ARTISTS,
                onClick = { viewModel.setSearchTab(MusicViewModel.MusicSearchTab.ARTISTS) }
            )
            MusicTabButton(
                text = stringResource(R.string.musicSearch_albums),
                isActive = searchTab == MusicViewModel.MusicSearchTab.ALBUMS,
                onClick = { viewModel.setSearchTab(MusicViewModel.MusicSearchTab.ALBUMS) }
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Action feedback (request submitted / direct add / errors)
        when (val state = actionState) {
            is MusicViewModel.MusicActionState.Done -> Text(
                text = state.message,
                color = Color(0xFF00C853),
                style = MaterialTheme.typography.bodyMedium
            )
            is MusicViewModel.MusicActionState.Failed -> Text(
                text = state.message,
                color = Color(0xFFF44336),
                style = MaterialTheme.typography.bodyMedium
            )
            else -> {}
        }

        when {
            isSearching -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFFBB86FC))
            }

            searchError != null -> Text(
                text = searchError ?: "",
                color = Color(0xFFF44336),
                style = MaterialTheme.typography.bodyMedium
            )

            searchTab == MusicViewModel.MusicSearchTab.ARTISTS -> {
                if (artistResults.isEmpty() && searchQuery.isNotBlank()) {
                    EmptyResultsText()
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(artistResults, key = { it.foreignArtistId }) { artist ->
                            MusicArtistCard(
                                artist = artist,
                                imageLoader = imageLoader,
                                onClick = {
                                    viewModel.clearActionState()
                                    viewModel.openArtist(artist)
                                    navController.navigate("music_artist/${artist.foreignArtistId}")
                                }
                            )
                        }
                    }
                }
            }

            else -> {
                if (albumResults.isEmpty() && searchQuery.isNotBlank()) {
                    EmptyResultsText()
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(albumResults, key = { it.foreignAlbumId }) { album ->
                            MusicAlbumCard(
                                album = album,
                                imageLoader = imageLoader,
                                onClick = {
                                    viewModel.clearActionState()
                                    viewModel.requestAlbum(album)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyResultsText() {
    Text(
        text = stringResource(R.string.musicSearch_noResults),
        color = Color.White.copy(alpha = 0.6f),
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
private fun MusicTabButton(text: String, isActive: Boolean, onClick: () -> Unit) {
    // Reuse MusicButton visuals; active tab keeps the accent background.
    if (isActive) {
        MusicButton(text = "• $text", onClick = onClick)
    } else {
        MusicButton(text = text, onClick = onClick)
    }
}
