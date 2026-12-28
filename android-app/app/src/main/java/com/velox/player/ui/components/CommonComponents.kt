package com.velox.player.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velox.player.data.FolderGroup
import com.velox.player.data.ThumbnailLoader
import com.velox.player.data.VideoItem
import com.velox.player.ui.theme.VeloxOrange
import com.velox.player.ui.theme.VeloxSurface
import com.velox.player.ui.theme.VeloxSurfaceHigh
import com.velox.player.ui.theme.VeloxTextPrimary
import com.velox.player.ui.theme.VeloxTextSecondary
import com.velox.player.util.Formatters

@Composable
fun VideoThumbnail(
    uri: String,
    durationMs: Long,
    resolutionLabel: String,
    progressFraction: Float,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uri) {
        bitmap = ThumbnailLoader.load(context, uri)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(VeloxSurfaceHigh)
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1F1F2B), Color(0xFF13131A))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = Color(0xFF555568),
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        if (resolutionLabel.isNotBlank()) {
            Text(
                text = resolutionLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }

        if (durationMs > 0L) {
            Text(
                text = Formatters.formatDuration(durationMs),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }

        if (progressFraction > 0.02f) {
            LinearProgressIndicator(
                progress = { progressFraction },
                color = VeloxOrange,
                trackColor = Color(0x66FFFFFF),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }
    }
}

@Composable
fun VideoListRow(
    video: VideoItem,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit = {},
    onResetProgress: () -> Unit = {},
    onDelete: () -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VideoThumbnail(
            uri = video.uri,
            durationMs = video.durationMs,
            resolutionLabel = video.resolutionLabel,
            progressFraction = video.progressFraction,
            modifier = Modifier
                .width(116.dp)
                .aspectRatio(16f / 9f)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = VeloxTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    append(video.folder)
                    if (video.sizeBytes > 0) {
                        append(" • ")
                        append(Formatters.formatSize(video.sizeBytes))
                    }
                    if (video.resumeMs > 3000L && video.durationMs > 0L) {
                        append(" • ")
                        append(Formatters.formatDuration(video.resumeMs))
                    }
                },
                color = VeloxTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options",
                    tint = VeloxTextSecondary
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = VeloxSurfaceHigh
            ) {
                DropdownMenuItem(
                    text = { Text("Play", color = VeloxTextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = VeloxOrange) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text(if (isFavorite) "Remove from Favorites" else "Add to Favorites", color = VeloxTextPrimary) },
                    leadingIcon = {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            null,
                            tint = if (isFavorite) VeloxOrange else VeloxTextSecondary
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleFavorite()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Playlist", color = VeloxTextPrimary) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = VeloxTextSecondary) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Share", color = VeloxTextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Share, null, tint = VeloxTextSecondary) },
                    onClick = {
                        menuExpanded = false
                        onShare()
                    }
                )
                if (video.resumeMs > 3000L) {
                    DropdownMenuItem(
                        text = { Text("Start Over", color = VeloxTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Replay, null, tint = VeloxTextSecondary) },
                        onClick = {
                            menuExpanded = false
                            onResetProgress()
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Details", color = VeloxTextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Info, null, tint = VeloxTextSecondary) },
                    onClick = {
                        menuExpanded = false
                        showInfoDialog = true
                    }
                )
                HorizontalDivider(color = Color(0xFF2B2B38))
                DropdownMenuItem(
                    text = { Text("Delete", color = Color(0xFFEF4444)) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Color(0xFFEF4444)) },
                    onClick = {
                        menuExpanded = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            onDelete()
                        } else {
                            showDeleteDialog = true
                        }
                    }
                )
            }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            containerColor = VeloxSurfaceHigh,
            title = {
                Text(
                    video.title,
                    color = VeloxTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoLine("Folder", video.folder)
                    InfoLine("Duration", Formatters.formatDuration(video.durationMs))
                    InfoLine("Resolution", if (video.width > 0 && video.height > 0) "${video.width} × ${video.height}" else "Unknown")
                    InfoLine("Size", Formatters.formatSize(video.sizeBytes))
                    InfoLine("Type", video.mimeType)
                    if (video.resumeMs > 3000L) {
                        InfoLine("Resume At", Formatters.formatDuration(video.resumeMs))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text("Close", color = VeloxOrange, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = VeloxSurfaceHigh,
            title = { Text("Delete Video?", color = VeloxTextPrimary) },
            text = {
                Text(
                    "Permanently delete \"${video.title}\" from your device?",
                    color = VeloxTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    onDelete()
                }) {
                    Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = VeloxTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            "$label:",
            color = VeloxTextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(84.dp)
        )
        Text(
            value,
            color = VeloxTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun FolderListRow(
    folder: FolderGroup,
    onClick: () -> Unit,
    onHideFolder: (() -> Unit)? = null
) {
    Surface(
        color = VeloxSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = if (onHideFolder != null) 4.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(Color(0xFF2B1C14), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = VeloxOrange,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    color = VeloxTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${folder.videoCount} video${if (folder.videoCount == 1) "" else "s"} • ${Formatters.formatSize(folder.totalSizeBytes)}",
                    color = VeloxTextSecondary,
                    fontSize = 12.sp
                )
            }
            Text(
                text = Formatters.formatDuration(folder.totalDurationMs),
                color = VeloxTextSecondary,
                fontSize = 12.sp
            )
            if (onHideFolder != null) {
                IconButton(onClick = onHideFolder) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = "Hide folder in Vault",
                        tint = VeloxTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(VeloxSurfaceHigh, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = VeloxOrange,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, color = VeloxTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = VeloxTextSecondary, fontSize = 13.sp)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}
