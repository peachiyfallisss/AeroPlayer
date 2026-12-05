package com.peach.aeroplayer.presentation.online

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.peach.aeroplayer.presentation.components.SmartImage

/**
 * Unified Expressive Material 3 Online Search & Synced Library Screen
 * for YouTube Music and Bilibili.
 */
@Composable
fun OnlineSearchAndLibraryScreen(
    selectedSource: OnlineSource,
    selectedFilter: OnlineSearchFilter,
    query: String,
    isLoading: Boolean,
    isSignedIn: Boolean,
    tracks: List<OnlineSearchTrackUi>,
    playlists: List<OnlinePlaylistUi>,
    onSourceChange: (OnlineSource) -> Unit,
    onFilterChange: (OnlineSearchFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSyncAccountLibrary: () -> Unit,
    onOpenAccountLogin: (OnlineSource) -> Unit,
    onPlayTrack: (OnlineSearchTrackUi, MediaPlaybackMode) -> Unit,
    onDownloadTrack: (OnlineSearchTrackUi, downloadVideo: Boolean) -> Unit,
    onOpenAliasPicker: (OnlineSearchTrackUi) -> Unit,
    onOpenSegmentClipper: (OnlineSearchTrackUi) -> Unit,
    onOpenPlaylist: (OnlinePlaylistUi) -> Unit,
    onDownloadAllPlaylist: (OnlinePlaylistUi) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))

        // Top Header + Source Switcher Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Online Music",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            SourceSwitcherPill(
                selected = selectedSource,
                onSelect = onSourceChange
            )
        }

        Spacer(Modifier.height(12.dp))

        // Search Bar
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            singleLine = true,
            placeholder = {
                Text(
                    if (selectedSource == OnlineSource.YOUTUBE_MUSIC) {
                        "Search YouTube Music songs, concerts…"
                    } else {
                        "Search Bilibili or paste BV / link…"
                    }
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent
            )
        )

        Spacer(Modifier.height(10.dp))

        // Filter Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(OnlineSearchFilter.entries) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label, fontWeight = FontWeight.SemiBold) },
                    shape = CircleShape
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (selectedFilter == OnlineSearchFilter.LIBRARY && !isSignedIn) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Sign in to ${selectedSource.label}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (selectedSource == OnlineSource.YOUTUBE_MUSIC) {
                            "Pull your Liked Music & playlists for one-tap offline downloads and enable YouTube Music badge sync."
                        } else {
                            "Sync your Bilibili Favorite folders and unlock 192k / Hi-Res FLAC audio streams."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { onOpenAccountLogin(selectedSource) },
                        shape = CircleShape
                    ) {
                        Text("Connect ${selectedSource.label}", fontWeight = FontWeight.Bold)
                    }
                }
            }
            return@Column
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 3.dp)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedFilter == OnlineSearchFilter.LIBRARY || selectedFilter == OnlineSearchFilter.PLAYLISTS) {
                if (selectedFilter == OnlineSearchFilter.LIBRARY) {
                    item(key = "sync_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Synced Playlists",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            FilledTonalButton(
                                onClick = onSyncAccountLibrary,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                items(playlists, key = { it.playlistId }) { playlist ->
                    OnlinePlaylistCard(
                        playlist = playlist,
                        onOpen = { onOpenPlaylist(playlist) },
                        onDownloadAll = { onDownloadAllPlaylist(playlist) }
                    )
                }
            } else {
                items(tracks, key = { it.sourceUri }) { track ->
                    OnlineTrackRow(
                        track = track,
                        onPlayAudio = { onPlayTrack(track, MediaPlaybackMode.SONG) },
                        onPlayVideo = { onPlayTrack(track, MediaPlaybackMode.VIDEO) },
                        onDownloadAudio = { onDownloadTrack(track, false) },
                        onDownloadVideo = { onDownloadTrack(track, true) },
                        onLinkAlias = { onOpenAliasPicker(track) },
                        onOpenClipper = { onOpenSegmentClipper(track) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceSwitcherPill(
    selected: OnlineSource,
    onSelect: (OnlineSource) -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            OnlineSource.entries.forEach { source ->
                val isSelected = source == selected
                Surface(
                    onClick = { onSelect(source) },
                    shape = CircleShape,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                ) {
                    Text(
                        text = source.shortTag,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlineTrackRow(
    track: OnlineSearchTrackUi,
    onPlayAudio: () -> Unit,
    onPlayVideo: () -> Unit,
    onDownloadAudio: () -> Unit,
    onDownloadVideo: () -> Unit,
    onLinkAlias: () -> Unit,
    onOpenClipper: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isWideThumb = track.source == OnlineSource.BILIBILI

    Surface(
        onClick = onPlayAudio,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = if (isWideThumb) {
                    Modifier.width(88.dp).aspectRatio(16f / 10f)
                } else {
                    Modifier.size(56.dp)
                }
            ) {
                SmartImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(14.dp),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = formatTimecodeMs(track.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.partCount > 1) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "${track.partCount} parts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (track.linkedAliasTitle != null) {
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Counts as ${track.linkedAliasTitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Offline indicator
            when (track.offlineState) {
                OfflineBadgeState.DOWNLOADED -> Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Downloaded",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp).size(18.dp)
                )
                OfflineBadgeState.DOWNLOADING, OfflineBadgeState.QUEUED -> CircularProgressIndicator(
                    progress = { track.downloadProgress ?: 0.25f },
                    modifier = Modifier.padding(horizontal = 4.dp).size(18.dp),
                    strokeWidth = 2.dp
                )
                else -> Unit
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = RoundedCornerShape(18.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text("Play Audio") },
                        leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null) },
                        onClick = { menuExpanded = false; onPlayAudio() }
                    )
                    if (track.hasVideo) {
                        DropdownMenuItem(
                            text = { Text("Watch Video") },
                            leadingIcon = { Icon(Icons.Rounded.SmartDisplay, contentDescription = null) },
                            onClick = { menuExpanded = false; onPlayVideo() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Timestamp / Clip Songs") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) },
                        onClick = { menuExpanded = false; onOpenClipper() }
                    )
                    DropdownMenuItem(
                        text = { Text("Link Official YTM Alias") },
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                        onClick = { menuExpanded = false; onLinkAlias() }
                    )
                    DropdownMenuItem(
                        text = { Text("Download Audio Offline") },
                        leadingIcon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null) },
                        onClick = { menuExpanded = false; onDownloadAudio() }
                    )
                    if (track.hasVideo) {
                        DropdownMenuItem(
                            text = { Text("Download Video Offline") },
                            leadingIcon = { Icon(Icons.Rounded.SmartDisplay, contentDescription = null) },
                            onClick = { menuExpanded = false; onDownloadVideo() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlinePlaylistCard(
    playlist: OnlinePlaylistUi,
    onOpen: () -> Unit,
    onDownloadAll: () -> Unit
) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmartImage(
                model = playlist.artworkUrl,
                contentDescription = playlist.title,
                modifier = Modifier.size(62.dp),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${playlist.source.label} • ${playlist.trackCount} tracks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onDownloadAll,
                enabled = !playlist.isDownloadingAll,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                if (playlist.isDownloadingAll) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Offline", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BilibiliPartPickerSheet(
    videoTitle: String,
    parts: List<BilibiliPartUi>,
    onSelectPart: (BilibiliPartUi) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Select Part",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = videoTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(14.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(parts, key = { it.cid }) { part ->
                    Surface(
                        onClick = {
                            onSelectPart(part)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "P${part.pageIndex}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = part.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatTimecodeMs(part.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
