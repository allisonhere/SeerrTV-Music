package ca.devmesh.seerrtv.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.MusicBackendMode
import ca.devmesh.seerrtv.model.MusicRequestStatus
import ca.devmesh.seerrtv.viewmodel.MusicViewModel
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

/**
 * Artist details for music: portrait, name, overview, and an album row with
 * request / direct-add actions. Intentionally music-specific — no seasons,
 * episodes, TMDB ratings, trailers, studios, or networks.
 */
@Composable
fun MusicArtistScreen(
    foreignArtistId: String,
    viewModel: MusicViewModel,
    imageLoader: ImageLoader
) {
    val artist by viewModel.selectedArtist.collectAsState()
    val albums by viewModel.artistAlbums.collectAsState()
    val isLoading by viewModel.isLoadingArtist.collectAsState()
    val musicConfig by viewModel.musicConfig.collectAsState()
    val actionState by viewModel.actionState.collectAsState()
    val context = LocalContext.current

    val currentArtist = artist?.takeIf { it.foreignArtistId == foreignArtistId }
        ?: viewModel.findSelectedArtist(foreignArtistId)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111827))
            .padding(horizontal = 48.dp, vertical = 24.dp)
            .verticalScroll(rememberScrollState())
    ) {
        if (currentArtist == null) {
            Text(
                text = stringResource(R.string.musicSearch_noResults),
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.bodyLarge
            )
            return@Column
        }

        Row {
            Box(
                modifier = Modifier
                    .size(width = 180.dp, height = 180.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF374151))
            ) {
                if (!currentArtist.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(currentArtist.posterUrl)
                            .build(),
                        contentDescription = currentArtist.name,
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier
                            .size(72.dp)
                            .align(Alignment.Center)
                    )
                }
            }
            Spacer(modifier = Modifier.width(24.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = currentArtist.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    if (currentArtist.inLibrary) {
                        MusicStatusBadge(status = currentArtist.status)
                    }
                }
                val meta = listOfNotNull(
                    currentArtist.artistType,
                    currentArtist.disambiguation,
                    currentArtist.genres.take(3).joinToString(", ").takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (!currentArtist.overview.isNullOrBlank()) {
                    Text(
                        text = currentArtist.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                // "Add Artist" is a Lidarr Direct-Add action only.
                if (musicConfig.getMode() == MusicBackendMode.LIDARR &&
                    musicConfig.lidarrDirectAdd &&
                    !currentArtist.inLibrary
                ) {
                    MusicButton(
                        text = "${stringResource(R.string.music_addArtist)} (${stringResource(R.string.music_directAdd)})",
                        onClick = {
                            viewModel.clearActionState()
                            viewModel.directAddArtist(currentArtist)
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (val state = actionState) {
            is MusicViewModel.MusicActionState.InProgress -> Text(
                text = stringResource(R.string.musicSettings_testing),
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium
            )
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

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.music_albumsHeader),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (isLoading) {
            CircularProgressIndicator(color = Color(0xFFBB86FC))
        } else if (albums.isEmpty()) {
            Text(
                text = stringResource(R.string.musicSearch_noResults),
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(albums, key = { it.foreignAlbumId }) { album ->
                    Column {
                        MusicAlbumCard(
                            album = album,
                            imageLoader = imageLoader,
                            onClick = {
                                viewModel.clearActionState()
                                viewModel.requestAlbum(album)
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (album.status == MusicRequestStatus.NONE) {
                            Text(
                                text = if (musicConfig.getMode() == MusicBackendMode.LIDARR &&
                                    musicConfig.lidarrDirectAdd
                                ) {
                                    stringResource(R.string.music_directAdd)
                                } else {
                                    stringResource(R.string.music_request)
                                },
                                color = Color.White.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
