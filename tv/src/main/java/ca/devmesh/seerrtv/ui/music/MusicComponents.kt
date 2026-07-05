package ca.devmesh.seerrtv.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.MusicAlbum
import ca.devmesh.seerrtv.model.MusicArtist
import ca.devmesh.seerrtv.model.MusicRequestStatus
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

/**
 * Music UI building blocks. Deliberately separate from the movie/TV MediaCard:
 * music cards show cover art, title/subtitle/year and request status only —
 * no seasons, episodes, TMDB ratings, trailers, studios, or networks.
 */

@Composable
fun MusicStatusBadge(status: MusicRequestStatus, modifier: Modifier = Modifier) {
    val (label, color) = when (status) {
        MusicRequestStatus.PENDING -> stringResource(R.string.music_status_pending) to Color(0xFF6366F1)
        MusicRequestStatus.APPROVED -> stringResource(R.string.music_status_approved) to Color(0xFF8B5CF6)
        MusicRequestStatus.DECLINED -> stringResource(R.string.music_status_declined) to Color(0xFFEF4444)
        MusicRequestStatus.PROCESSING -> stringResource(R.string.music_status_processing) to Color(0xFF8B5CF6)
        MusicRequestStatus.PARTIALLY_AVAILABLE -> stringResource(R.string.music_status_partial) to Color(0xFF10B981)
        MusicRequestStatus.AVAILABLE -> stringResource(R.string.music_status_available) to Color(0xFF10B981)
        MusicRequestStatus.NONE -> return
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * D-pad focusable card for an artist or album. Standard Compose focus traversal:
 * the card is focusable/clickable and shows a highlight border when focused.
 */
@Composable
fun MusicCard(
    title: String,
    subtitle: String?,
    year: String?,
    imageUrl: String?,
    status: MusicRequestStatus,
    isArtist: Boolean,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(
        modifier = modifier
            .width(140.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(width = 140.dp, height = 140.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(
                    width = if (isFocused) 3.dp else 0.dp,
                    color = if (isFocused) Color.White else Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                )
                .background(Color(0xFF374151))
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageUrl)
                        .build(),
                    contentDescription = title,
                    imageLoader = imageLoader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (isArtist) Icons.Filled.Person else Icons.Filled.Album,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier
                        .size(56.dp)
                        .align(Alignment.Center)
                )
            }
            MusicStatusBadge(
                status = status,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val secondLine = listOfNotNull(subtitle, year).joinToString(" • ")
        if (secondLine.isNotBlank()) {
            Text(
                text = secondLine,
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MusicArtistCard(
    artist: MusicArtist,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MusicCard(
        title = artist.name,
        subtitle = artist.artistType ?: artist.disambiguation,
        year = null,
        imageUrl = artist.posterUrl,
        status = artist.status,
        isArtist = true,
        imageLoader = imageLoader,
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
fun MusicAlbumCard(
    album: MusicAlbum,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MusicCard(
        title = album.title,
        subtitle = album.artistName,
        year = album.year,
        imageUrl = album.coverUrl,
        status = album.status,
        isArtist = false,
        imageLoader = imageLoader,
        onClick = onClick,
        modifier = modifier
    )
}

/** Focusable text button with the app's purple styling; tracks its own focus highlight. */
@Composable
fun MusicButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var isFocused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(
                width = 2.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .background(
                when {
                    !enabled -> Color(0xFF4B5563)
                    isFocused -> Color(0xFFBB86FC)
                    else -> Color(0xFF6200EE)
                }
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            color = if (isFocused) Color.Black else Color.White,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/**
 * Focusable row that cycles through a list of options on click.
 * TV-friendly alternative to a dropdown: press select to advance to the next value.
 */
@Composable
fun MusicCyclerRow(
    label: String,
    value: String,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isFocused) Color(0xFF374151) else Color(0xFF1F2937))
            .border(
                width = 1.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onNext() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = value,
            color = Color(0xFFBB86FC),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Focusable on/off toggle row. */
@Composable
fun MusicToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    MusicCyclerRow(
        label = label,
        value = if (checked) stringResource(R.string.musicSettings_on) else stringResource(R.string.musicSettings_off),
        onNext = onToggle,
        modifier = modifier
    )
}
