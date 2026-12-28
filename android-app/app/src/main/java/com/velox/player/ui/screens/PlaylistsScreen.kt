package com.velox.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velox.player.data.PlaylistModel
import com.velox.player.data.VeloxStoreSnapshot
import com.velox.player.data.VideoItem
import com.velox.player.ui.components.EmptyState
import com.velox.player.ui.theme.VeloxBg
import com.velox.player.ui.theme.VeloxOrange
import com.velox.player.ui.theme.VeloxSurface
import com.velox.player.ui.theme.VeloxSurfaceHigh
import com.velox.player.ui.theme.VeloxTextPrimary
import com.velox.player.ui.theme.VeloxTextSecondary
import com.velox.player.util.Formatters

@Composable
fun PlaylistsScreen(
    allVideos: List<VideoItem>,
    store: VeloxStoreSnapshot,
    onPlayQueue: (List<VideoItem>, Int) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val videoMap = remember(allVideos) { allVideos.associateBy { it.uri } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VeloxBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Playlists",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = VeloxTextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Create playlist", tint = VeloxOrange)
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = VeloxBg,
            contentColor = VeloxOrange,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = VeloxOrange
                )
            },
            divider = {}
        ) {
            listOf("Playlists", "Favorites", "History").forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            label,
                            color = if (selectedTab == idx) VeloxOrange else VeloxTextSecondary
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            0 -> {
                if (store.playlists.isEmpty()) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        title = "No Playlists Yet",
                        subtitle = "Create a playlist to organize your movies, shows, or lectures.",
                        modifier = Modifier.weight(1f),
                        action = {
                            Button(
                                onClick = { showCreateDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = VeloxOrange)
                            ) {
                                Text("New Playlist", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(store.playlists, key = { it.id }) { pl: PlaylistModel ->
                            val resolved = pl.items.mapNotNull { uri ->
                                videoMap[uri] ?: VideoItem(
                                    uri = uri,
                                    title = uri.substringAfterLast('/').substringBefore('?'),
                                    folder = "Playlist",
                                    durationMs = 0L,
                                    sizeBytes = 0L,
                                    dateAddedSec = 0L,
                                    isStream = uri.startsWith("http") || uri.startsWith("rtsp")
                                )
                            }
                            Surface(
                                color = VeloxSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = resolved.isNotEmpty()) {
                                        onPlayQueue(resolved, 0)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .background(Color(0xFF2B1C14), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = VeloxOrange)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            pl.name,
                                            color = VeloxTextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${pl.items.size} item${if (pl.items.size == 1) "" else "s"}",
                                            color = VeloxTextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (resolved.isNotEmpty()) {
                                        IconButton(onClick = { onPlayQueue(resolved, 0) }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = VeloxOrange)
                                        }
                                    }
                                    IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = VeloxTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                val favItems = store.favorites.mapNotNull { uri ->
                    videoMap[uri] ?: if (uri.startsWith("http") || uri.startsWith("rtsp")) {
                        VideoItem(uri, uri.substringAfterLast('/'), "Stream", 0L, 0L, 0L, isStream = true)
                    } else null
                }
                if (favItems.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.Favorite,
                        title = "No Favorites Yet",
                        subtitle = "Mark any video as a favorite for quick access.",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(favItems, key = { it.uri }) { item ->
                            Surface(
                                color = VeloxSurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val idx = favItems.indexOf(item)
                                        onPlayQueue(favItems, idx.coerceAtLeast(0))
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Favorite, null, tint = VeloxOrange, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, color = VeloxTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${item.folder} • ${Formatters.formatDuration(item.durationMs)}",
                                            color = VeloxTextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(onClick = { onToggleFavorite(item.uri) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = VeloxTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                if (store.history.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.History,
                        title = "No Playback History",
                        subtitle = "Videos you watch will appear here.",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(store.history, key = { "${it.uri}_${it.playedAtMs}" }) { h ->
                            val item = videoMap[h.uri] ?: VideoItem(
                                uri = h.uri,
                                title = h.title,
                                folder = if (h.isStream) "Network Stream" else "Local",
                                durationMs = h.durationMs,
                                sizeBytes = 0L,
                                dateAddedSec = 0L,
                                resumeMs = h.lastPosMs,
                                isStream = h.isStream
                            )
                            Surface(
                                color = VeloxSurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlayQueue(listOf(item), 0) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.History, null, tint = VeloxOrange, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(h.title, color = VeloxTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            buildString {
                                                append(if (h.isStream) "Stream" else "Video")
                                                if (h.durationMs > 0L) {
                                                    append(" • ${Formatters.formatDuration(h.lastPosMs)} / ${Formatters.formatDuration(h.durationMs)}")
                                                }
                                            },
                                            color = VeloxTextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Icon(Icons.Rounded.PlayArrow, null, tint = VeloxOrange)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = VeloxSurfaceHigh,
            title = { Text("Create Playlist", color = VeloxTextPrimary) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("e.g. Watch Later") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = newPlaylistName.trim()
                    if (trimmed.isNotEmpty()) {
                        onCreatePlaylist(trimmed)
                        newPlaylistName = ""
                        showCreateDialog = false
                    }
                }) {
                    Text("Create", color = VeloxOrange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = VeloxTextSecondary)
                }
            }
        )
    }
}
