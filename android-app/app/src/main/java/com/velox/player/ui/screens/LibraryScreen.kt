package com.velox.player.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velox.player.data.FolderGroup
import com.velox.player.data.PlayerSettings
import com.velox.player.data.SortField
import com.velox.player.data.VeloxStoreSnapshot
import com.velox.player.data.VideoItem
import com.velox.player.nativebridge.VeloxCore
import com.velox.player.ui.components.EmptyState
import com.velox.player.ui.components.FolderListRow
import com.velox.player.ui.components.PrivateVaultDialog
import com.velox.player.ui.components.VaultPinDialog
import com.velox.player.ui.components.VideoListRow
import com.velox.player.ui.components.VideoThumbnail
import com.velox.player.ui.theme.VeloxBg
import com.velox.player.ui.theme.VeloxBorder
import com.velox.player.ui.theme.VeloxOrange
import com.velox.player.ui.theme.VeloxSurface
import com.velox.player.ui.theme.VeloxSurfaceHigh
import com.velox.player.ui.theme.VeloxTextPrimary
import com.velox.player.ui.theme.VeloxTextSecondary
import com.velox.player.util.VaultSecurity

@Composable
fun LibraryScreen(
    allVideos: List<VideoItem>,
    store: VeloxStoreSnapshot,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onPlayQueue: (List<VideoItem>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylistRequest: (VideoItem) -> Unit,
    onShareVideo: (VideoItem) -> Unit,
    onResetProgress: (VideoItem) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit,
    onUpdateSettings: (PlayerSettings) -> Unit = {},
    onPickFile: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf("") }
    var viewingVaultFolder by remember { mutableStateOf(false) }
    var sortField by remember { mutableStateOf(SortField.DATE) }
    var sortAsc by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showVaultDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var isSettingPin by remember { mutableStateOf(false) }

    val hiddenSet = remember(store.settings.hiddenFolders) { store.settings.hiddenFolders.toSet() }
    val allFoldersInfo = remember(allVideos, store.resumePositions) {
        VeloxCore.queryLibrary(allVideos, "", "", SortField.TITLE.id, true).folders
    }
    val visibleSourceVideos = remember(allVideos, hiddenSet, viewingVaultFolder, selectedFolder) {
        if (viewingVaultFolder && selectedFolder.isNotEmpty()) {
            allVideos.filter { it.folder == selectedFolder }
        } else {
            allVideos.filter { !hiddenSet.contains(it.folder) }
        }
    }

    // Indexing, fuzzy token search, folder grouping, and sorting executed natively in Rust
    val queryResult = remember(visibleSourceVideos, store.resumePositions, searchQuery, selectedFolder, sortField, sortAsc) {
        VeloxCore.queryLibrary(
            videos = visibleSourceVideos,
            query = searchQuery,
            folder = selectedFolder,
            sortBy = sortField.id,
            ascending = sortAsc
        )
    }

    val continueWatching = remember(queryResult.videos, store.resumePositions) {
        queryResult.videos
            .filter { it.resumeMs > 3000L }
            .sortedByDescending { it.lastPlayedMs }
            .take(8)
    }

    val openVaultAction: () -> Unit = {
        val pinHash = store.settings.vaultPinHash
        if (pinHash.isBlank()) {
            showVaultDialog = true
        } else if (activity != null && VaultSecurity.canUseBiometric(activity)) {
            VaultSecurity.promptBiometric(
                activity = activity,
                onSuccess = { showVaultDialog = true },
                onFallbackToPin = {
                    isSettingPin = false
                    showPinDialog = true
                }
            )
        } else {
            isSettingPin = false
            showPinDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VeloxBg)
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectedFolder.isNotEmpty()) {
                IconButton(onClick = {
                    selectedFolder = ""
                    viewingVaultFolder = false
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = VeloxTextPrimary)
                }
                Text(
                    text = if (viewingVaultFolder) "Vault • $selectedFolder" else selectedFolder,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = VeloxTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(VeloxOrange, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Velox",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = VeloxTextPrimary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "RUST",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = VeloxOrange,
                        modifier = Modifier
                            .background(Color(0xFF2D1B12), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            IconButton(onClick = openVaultAction) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = "Private Vault",
                    tint = if (store.settings.hiddenFolders.isNotEmpty() || store.settings.vaultPinHash.isNotBlank()) VeloxOrange else VeloxTextPrimary
                )
            }

            IconButton(onClick = {
                showSearch = !showSearch
                if (!showSearch) searchQuery = ""
            }) {
                Icon(
                    if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = VeloxTextPrimary
                )
            }

            Box {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = VeloxTextPrimary)
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    containerColor = VeloxSurfaceHigh
                ) {
                    SortField.entries.forEach { field ->
                        val active = sortField == field
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${field.label}${if (active) (if (sortAsc) " ↑" else " ↓") else ""}",
                                    color = if (active) VeloxOrange else VeloxTextPrimary
                                )
                            },
                            onClick = {
                                if (sortField == field) sortAsc = !sortAsc else {
                                    sortField = field
                                    sortAsc = field == SortField.TITLE
                                }
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            IconButton(onClick = onPickFile) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Open file", tint = VeloxTextPrimary)
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = VeloxTextPrimary)
            }
        }

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search videos or folders…", color = VeloxTextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = VeloxSurface,
                    unfocusedContainerColor = VeloxSurface,
                    focusedBorderColor = VeloxOrange,
                    unfocusedBorderColor = VeloxBorder,
                    focusedTextColor = VeloxTextPrimary,
                    unfocusedTextColor = VeloxTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (!hasPermission) {
            EmptyState(
                icon = Icons.Rounded.VideoLibrary,
                title = "Allow Media Access",
                subtitle = "Grant video permission to browse local folders and files.",
                modifier = Modifier.weight(1f),
                action = {
                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = VeloxOrange)
                    ) {
                        Text("Grant Permission", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            )
            return@Column
        }

        if (selectedFolder.isEmpty()) {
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
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            "Videos (${queryResult.videos.size})",
                            color = if (selectedTab == 0) VeloxOrange else VeloxTextSecondary
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            "Folders (${queryResult.folders.size})",
                            color = if (selectedTab == 1) VeloxOrange else VeloxTextSecondary
                        )
                    }
                )
            }
        }

        if (selectedTab == 1 && selectedFolder.isEmpty()) {
            if (queryResult.folders.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = "No Video Folders Found",
                    subtitle = "Add videos to your device or open a file directly.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(queryResult.folders, key = { it.name }) { folder: FolderGroup ->
                        FolderListRow(
                            folder = folder,
                            onClick = {
                                viewingVaultFolder = false
                                selectedFolder = folder.name
                            },
                            onHideFolder = {
                                val updatedHidden = (store.settings.hiddenFolders + folder.name).distinct()
                                onUpdateSettings(store.settings.copy(hiddenFolders = updatedHidden))
                            }
                        )
                    }
                }
            }
        } else {
            if (queryResult.videos.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.VideoLibrary,
                    title = if (searchQuery.isNotBlank()) "No Matching Videos" else "Your Library is Empty",
                    subtitle = "Tap the folder icon above to open any local video file.",
                    modifier = Modifier.weight(1f),
                    action = {
                        Button(
                            onClick = onPickFile,
                            colors = ButtonDefaults.buttonColors(containerColor = VeloxOrange)
                        ) {
                            Text("Open Video File", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (selectedFolder.isEmpty() && searchQuery.isBlank() && continueWatching.isNotEmpty()) {
                        item {
                            Text(
                                text = "Continue Watching",
                                color = VeloxTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 8.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(continueWatching, key = { "cw_${it.uri}" }) { item ->
                                    Column(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .clickable {
                                                val idx = queryResult.videos.indexOfFirst { v -> v.uri == item.uri }
                                                onPlayQueue(queryResult.videos, idx.coerceAtLeast(0))
                                            }
                                    ) {
                                        VideoThumbnail(
                                            uri = item.uri,
                                            durationMs = item.durationMs,
                                            resolutionLabel = item.resolutionLabel,
                                            progressFraction = item.progressFraction,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        Text(
                                            text = item.title,
                                            color = VeloxTextPrimary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "All Videos",
                                color = VeloxTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }

                    itemsIndexed(queryResult.videos, key = { _, v -> v.uri }) { idx, video ->
                        VideoListRow(
                            video = video,
                            isFavorite = store.favorites.contains(video.uri),
                            onClick = { onPlayQueue(queryResult.videos, idx) },
                            onToggleFavorite = { onToggleFavorite(video.uri) },
                            onAddToPlaylist = { onAddToPlaylistRequest(video) },
                            onShare = { onShareVideo(video) },
                            onResetProgress = { onResetProgress(video) },
                            onDelete = { onDeleteVideo(video) }
                        )
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        VaultPinDialog(
            isSettingPin = isSettingPin,
            storedPinHash = store.settings.vaultPinHash,
            canUseBiometric = activity != null && VaultSecurity.canUseBiometric(activity),
            onRequestBiometric = {
                if (activity != null) {
                    showPinDialog = false
                    VaultSecurity.promptBiometric(
                        activity = activity,
                        onSuccess = { showVaultDialog = true },
                        onFallbackToPin = { showPinDialog = true }
                    )
                }
            },
            onPinSet = { hash ->
                onUpdateSettings(store.settings.copy(vaultPinHash = hash))
                showPinDialog = false
                showVaultDialog = true
            },
            onUnlocked = {
                showPinDialog = false
                showVaultDialog = true
            },
            onDismiss = { showPinDialog = false }
        )
    }

    if (showVaultDialog) {
        PrivateVaultDialog(
            hiddenFolders = allFoldersInfo.filter { hiddenSet.contains(it.name) },
            hiddenFolderNames = store.settings.hiddenFolders,
            hasPin = store.settings.vaultPinHash.isNotBlank(),
            onOpenFolder = { folderName ->
                viewingVaultFolder = true
                selectedFolder = folderName
                selectedTab = 0
            },
            onUnhideFolder = { folderName ->
                val updated = store.settings.hiddenFolders.filterNot { it == folderName }
                onUpdateSettings(store.settings.copy(hiddenFolders = updated))
                if (viewingVaultFolder && selectedFolder == folderName) {
                    viewingVaultFolder = false
                    selectedFolder = ""
                }
            },
            onSetOrChangePin = {
                showVaultDialog = false
                isSettingPin = true
                showPinDialog = true
            },
            onRemovePin = {
                onUpdateSettings(store.settings.copy(vaultPinHash = ""))
            },
            onDismiss = { showVaultDialog = false }
        )
    }
}
