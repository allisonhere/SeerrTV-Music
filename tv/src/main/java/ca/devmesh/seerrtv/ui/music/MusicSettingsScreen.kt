package ca.devmesh.seerrtv.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.LidarrMonitorOption
import ca.devmesh.seerrtv.model.MusicBackendMode
import ca.devmesh.seerrtv.model.MusicConfig
import ca.devmesh.seerrtv.viewmodel.MusicViewModel

/**
 * TV-friendly configuration screen for the music request backend.
 *
 * All fields edit a local draft; nothing is persisted until Save. The existing
 * Seerr/Jellyseerr/Overseerr movie/TV configuration is never touched here.
 */
@Composable
fun MusicSettingsScreen(
    navController: NavController,
    viewModel: MusicViewModel
) {
    val savedConfig by viewModel.musicConfig.collectAsState()
    val testState by viewModel.connectionTestState.collectAsState()
    val rootFolders by viewModel.rootFolders.collectAsState()
    val qualityProfiles by viewModel.qualityProfiles.collectAsState()
    val metadataProfiles by viewModel.metadataProfiles.collectAsState()

    var draft by remember { mutableStateOf(savedConfig) }
    var savedMessageVisible by remember { mutableStateOf(false) }

    val mode = draft.getMode()
    val modeLabel = when (mode) {
        MusicBackendMode.SEERR -> stringResource(R.string.musicSettings_modeDisabled)
        MusicBackendMode.MUSICSEERR -> stringResource(R.string.musicSettings_modeMusicSeerr)
        MusicBackendMode.LIDARR -> stringResource(R.string.musicSettings_modeLidarr)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111827))
            .padding(horizontal = 48.dp, vertical = 24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.musicSettings_title),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White
        )

        MusicCyclerRow(
            label = stringResource(R.string.musicSettings_mode),
            value = modeLabel,
            onNext = {
                val next = when (mode) {
                    MusicBackendMode.SEERR -> MusicBackendMode.MUSICSEERR
                    MusicBackendMode.MUSICSEERR -> MusicBackendMode.LIDARR
                    MusicBackendMode.LIDARR -> MusicBackendMode.SEERR
                }
                draft = draft.copy(mode = next.key)
                savedMessageVisible = false
                viewModel.resetConnectionTestState()
            }
        )

        when (mode) {
            MusicBackendMode.SEERR -> {
                Text(
                    text = stringResource(R.string.music_notConfigured),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }

            MusicBackendMode.MUSICSEERR -> {
                Text(
                    text = stringResource(R.string.musicSettings_musicSeerrHint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
                MusicTextField(
                    value = draft.musicSeerrBaseUrl,
                    onValueChange = { draft = draft.copy(musicSeerrBaseUrl = it) },
                    label = stringResource(R.string.musicSettings_baseUrl)
                )
                MusicTextField(
                    value = draft.musicSeerrApiKey,
                    onValueChange = { draft = draft.copy(musicSeerrApiKey = it) },
                    label = stringResource(R.string.musicSettings_apiKey),
                    isPassword = false
                )
            }

            MusicBackendMode.LIDARR -> {
                Text(
                    text = stringResource(R.string.musicSettings_lidarrModeHint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
                MusicTextField(
                    value = draft.lidarrBaseUrl,
                    onValueChange = { draft = draft.copy(lidarrBaseUrl = it) },
                    label = stringResource(R.string.musicSettings_baseUrl)
                )
                MusicTextField(
                    value = draft.lidarrApiKey,
                    onValueChange = { draft = draft.copy(lidarrApiKey = it) },
                    label = stringResource(R.string.musicSettings_apiKey),
                    isPassword = false
                )

                // Defaults are picked from data loaded by a successful connection test.
                if (rootFolders.isEmpty() && qualityProfiles.isEmpty()) {
                    Text(
                        text = stringResource(R.string.musicSettings_testFirstHint),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
                if (rootFolders.isNotEmpty()) {
                    MusicCyclerRow(
                        label = stringResource(R.string.musicSettings_rootFolder),
                        value = draft.lidarrRootFolderPath.ifBlank { stringResource(R.string.musicSettings_notSet) },
                        onNext = {
                            val paths = rootFolders.map { it.path }
                            val currentIndex = paths.indexOf(draft.lidarrRootFolderPath)
                            val next = paths[(currentIndex + 1).mod(paths.size)]
                            draft = draft.copy(lidarrRootFolderPath = next)
                        }
                    )
                }
                if (qualityProfiles.isNotEmpty()) {
                    MusicCyclerRow(
                        label = stringResource(R.string.musicSettings_qualityProfile),
                        value = qualityProfiles.firstOrNull { it.id == draft.lidarrQualityProfileId }?.name
                            ?: stringResource(R.string.musicSettings_notSet),
                        onNext = {
                            val ids = qualityProfiles.map { it.id }
                            val currentIndex = ids.indexOf(draft.lidarrQualityProfileId)
                            val next = ids[(currentIndex + 1).mod(ids.size)]
                            draft = draft.copy(lidarrQualityProfileId = next)
                        }
                    )
                }
                if (metadataProfiles.isNotEmpty()) {
                    MusicCyclerRow(
                        label = stringResource(R.string.musicSettings_metadataProfile),
                        value = metadataProfiles.firstOrNull { it.id == draft.lidarrMetadataProfileId }?.name
                            ?: stringResource(R.string.musicSettings_notSet),
                        onNext = {
                            val ids = metadataProfiles.map { it.id }
                            val currentIndex = ids.indexOf(draft.lidarrMetadataProfileId)
                            val next = ids[(currentIndex + 1).mod(ids.size)]
                            draft = draft.copy(lidarrMetadataProfileId = next)
                        }
                    )
                }
                MusicCyclerRow(
                    label = stringResource(R.string.musicSettings_monitor),
                    value = draft.getMonitorOption().key,
                    onNext = {
                        val options = LidarrMonitorOption.entries
                        val next = options[(options.indexOf(draft.getMonitorOption()) + 1).mod(options.size)]
                        draft = draft.copy(lidarrMonitorOption = next.key)
                    }
                )
                MusicToggleRow(
                    label = stringResource(R.string.musicSettings_searchOnAdd),
                    checked = draft.lidarrSearchOnAdd,
                    onToggle = { draft = draft.copy(lidarrSearchOnAdd = !draft.lidarrSearchOnAdd) }
                )
                MusicToggleRow(
                    label = stringResource(R.string.musicSettings_directAdd),
                    checked = draft.lidarrDirectAdd,
                    onToggle = { draft = draft.copy(lidarrDirectAdd = !draft.lidarrDirectAdd) }
                )
            }
        }

        // Test result / status line
        when (val state = testState) {
            is MusicViewModel.ConnectionTestState.Testing -> Text(
                text = stringResource(R.string.musicSettings_testing),
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium
            )
            is MusicViewModel.ConnectionTestState.Success -> Text(
                text = stringResource(
                    R.string.musicSettings_connectionSuccess,
                    state.serverName ?: "",
                    state.version ?: ""
                ),
                color = Color(0xFF00C853),
                style = MaterialTheme.typography.bodyMedium
            )
            is MusicViewModel.ConnectionTestState.Error -> Text(
                text = state.message,
                color = Color(0xFFF44336),
                style = MaterialTheme.typography.bodyMedium
            )
            else -> {}
        }

        if (savedMessageVisible) {
            Text(
                text = stringResource(R.string.musicSettings_saved),
                color = Color(0xFF00C853),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (mode != MusicBackendMode.SEERR) {
                MusicButton(
                    text = stringResource(R.string.musicSettings_testConnection),
                    onClick = {
                        savedMessageVisible = false
                        viewModel.testConnection(draft)
                    }
                )
            }
            MusicButton(
                text = stringResource(R.string.musicSettings_save),
                onClick = {
                    viewModel.saveMusicConfig(draft)
                    savedMessageVisible = true
                }
            )
            if (savedConfig.isMusicEnabled()) {
                MusicButton(
                    text = stringResource(R.string.musicSettings_browseMusic),
                    onClick = { navController.navigate("music_search") }
                )
            }
        }
    }
}

/** OutlinedTextField styled like ConfigScreen's CommonTextField (which is private there). */
@Composable
internal fun MusicTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = Color.White) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Color(0xFFBB86FC),
            unfocusedBorderColor = Color.White.copy(alpha = 0.7f),
            focusedLabelColor = Color(0xFFBB86FC),
            unfocusedLabelColor = Color.White.copy(alpha = 0.7f)
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
    )
}
