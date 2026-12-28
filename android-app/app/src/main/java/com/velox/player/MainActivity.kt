package com.velox.player

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stream
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.velox.player.data.MediaScanner
import com.velox.player.data.ThumbnailLoader
import com.velox.player.data.VeloxStoreSnapshot
import com.velox.player.data.VideoItem
import com.velox.player.nativebridge.VeloxCore
import com.velox.player.playback.PlaybackService
import com.velox.player.playback.VeloxPlaybackManager
import com.velox.player.ui.screens.LibraryScreen
import com.velox.player.ui.screens.PlayerScreen
import com.velox.player.ui.screens.PlaylistsScreen
import com.velox.player.ui.screens.SettingsScreen
import com.velox.player.ui.theme.VeloxBg
import com.velox.player.ui.theme.VeloxOrange
import com.velox.player.ui.theme.VeloxSurface
import com.velox.player.ui.theme.VeloxSurfaceHigh
import com.velox.player.ui.theme.VeloxTextPrimary
import com.velox.player.ui.theme.VeloxTextSecondary
import com.velox.player.ui.theme.VeloxTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var isInPlayerState = mutableStateOf(false)
    private var isInPipModeState = mutableStateOf(false)
    private var hasMediaPermissionState = mutableStateOf(false)
    private var allVideosState = mutableStateOf<List<VideoItem>>(emptyList())
    private var storeState = mutableStateOf(VeloxStoreSnapshot())
    private var pendingDeleteUri: Uri? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it } || hasMediaPermission()
        hasMediaPermissionState.value = granted
        if (granted) rescanLibrary()
    }

    private val deleteLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                pendingDeleteUri?.let { uri ->
                    runCatching { contentResolver.delete(uri, null, null) }
                }
            }
            Toast.makeText(this, "Video deleted", Toast.LENGTH_SHORT).show()
            rescanLibrary()
        }
        pendingDeleteUri = null
    }

    private val openVideoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            playExternalUri(uri)
        }
    }

    private val openSubtitleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            loadSubtitleFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        storeState.value = VeloxCore.getStore()
        hasMediaPermissionState.value = hasMediaPermission()
        if (hasMediaPermissionState.value) {
            rescanLibrary()
        }
        handleIncomingIntent(intent)

        VeloxPlaybackManager.setStoreChangeListener {
            runOnUiThread {
                storeState.value = VeloxCore.getStore()
            }
        }

        setContent {
            VeloxTheme {
                VeloxRootApp(
                    allVideos = allVideosState.value,
                    store = storeState.value,
                    hasPermission = hasMediaPermissionState.value,
                    isInPlayer = isInPlayerState.value,
                    isInPipMode = isInPipModeState.value,
                    onRequestPermission = { requestMediaPermissions() },
                    onRefresh = { rescanLibrary() },
                    onPickVideoFile = { openVideoLauncher.launch(arrayOf("video/*", "audio/*")) },
                    onPickSubtitleFile = { openSubtitleLauncher.launch(arrayOf("*/*")) },
                    onPlayQueue = { list, idx -> startPlayback(list, idx) },
                    onShareVideo = { video -> shareVideo(video) },
                    onResetProgress = { video ->
                        val dur = video.durationMs.coerceAtLeast(1000L)
                        VeloxCore.nativeUpdateResume(video.uri, dur, dur)
                        storeState.value = VeloxCore.getStore()
                        Toast.makeText(this, "Progress reset", Toast.LENGTH_SHORT).show()
                    },
                    onDeleteVideo = { video -> deleteVideo(video) },
                    onOpenPlayer = { isInPlayerState.value = true },
                    onClosePlayer = {
                        VeloxPlaybackManager.saveCurrentResume()
                        if (!storeState.value.settings.backgroundAudio) {
                            VeloxPlaybackManager.pause()
                        }
                        isInPlayerState.value = false
                    },
                    onEnterPip = { enterPipIfSupported() },
                    onStoreUpdated = { storeState.value = it }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isInPlayerState.value && VeloxPlaybackManager.isPlaying.value) {
            enterPipIfSupported()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onStop() {
        super.onStop()
        VeloxPlaybackManager.saveCurrentResume()
    }

    override fun onDestroy() {
        VeloxPlaybackManager.setStoreChangeListener(null)
        if (!isChangingConfigurations && !storeState.value.settings.backgroundAudio) {
            VeloxPlaybackManager.releasePlayer()
        }
        super.onDestroy()
    }

    private fun shareVideo(video: VideoItem) {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = video.mimeType.ifBlank { "video/*" }
                putExtra(Intent.EXTRA_STREAM, Uri.parse(video.uri))
                putExtra(Intent.EXTRA_SUBJECT, video.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share ${video.title}"))
        }.onFailure {
            Toast.makeText(this, "Unable to share this video", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteVideo(video: VideoItem) {
        val uri = Uri.parse(video.uri)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri.scheme == "content") {
                if (android.os.Environment.isExternalStorageManager()) {
                    val deleted = contentResolver.delete(uri, null, null) > 0
                    if (deleted) {
                        Toast.makeText(this, "Video deleted", Toast.LENGTH_SHORT).show()
                        rescanLibrary()
                        return
                    }
                }
                val pi = MediaStore.createDeleteRequest(contentResolver, listOf(uri))
                pendingDeleteUri = uri
                deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                return
            }
            val deleted = contentResolver.delete(uri, null, null) > 0
            if (deleted) {
                Toast.makeText(this, "Video deleted", Toast.LENGTH_SHORT).show()
                rescanLibrary()
            } else {
                Toast.makeText(this, "Could not delete video", Toast.LENGTH_SHORT).show()
            }
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                pendingDeleteUri = uri
                deleteLauncher.launch(
                    IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build()
                )
            } else {
                Toast.makeText(this, "Permission required to delete this video", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Throwable) {
            Toast.makeText(this, "Failed to delete video", Toast.LENGTH_SHORT).show()
        }
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val ratioVal = VeloxPlaybackManager.videoAspectRatio.value.coerceIn(0.45f, 2.35f)
            val rational = Rational((ratioVal * 1000).toInt(), 1000)
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(rational)
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri -> playExternalUri(uri) }
        }
    }

    private fun playExternalUri(uri: Uri) {
        val name = queryDisplayName(uri) ?: uri.lastPathSegment ?: "Video"
        val isStream = uri.scheme in listOf("http", "https", "rtsp", "rtsps", "rtmp")
        val item = VideoItem(
            uri = uri.toString(),
            title = name.substringBeforeLast('.').ifBlank { name },
            folder = if (isStream) "Stream" else "External",
            durationMs = 0L,
            sizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            isStream = isStream
        )
        startPlayback(listOf(item), 0)
    }

    private fun loadSubtitleFromUri(uri: Uri) {
        runCatching {
            val name = queryDisplayName(uri) ?: "subtitle.srt"
            val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return
            val summary = VeloxPlaybackManager.loadExternalSubtitle(name, content)
            Toast.makeText(
                this,
                "Loaded ${summary.name} (${summary.cueCount} cues, ${summary.format.uppercase()})",
                Toast.LENGTH_SHORT
            ).show()
        }.onFailure {
            Toast.makeText(this, "Failed to read subtitle file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme != "content") return uri.lastPathSegment
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun startPlayback(list: List<VideoItem>, index: Int) {
        if (storeState.value.settings.backgroundAudio) {
            runCatching {
                startService(Intent(this, PlaybackService::class.java))
            }
        }
        VeloxPlaybackManager.playQueue(this, list, index)
        isInPlayerState.value = true
    }

    private fun hasMediaPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestMediaPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(perms)
    }

    private fun rescanLibrary() {
        val ctx = this
        kotlinx.coroutines.MainScope().launch {
            allVideosState.value = MediaScanner.scanVideos(ctx)
            storeState.value = VeloxCore.getStore()
        }
    }
}

@Composable
private fun VeloxRootApp(
    allVideos: List<VideoItem>,
    store: VeloxStoreSnapshot,
    hasPermission: Boolean,
    isInPlayer: Boolean,
    isInPipMode: Boolean,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onPickVideoFile: () -> Unit,
    onPickSubtitleFile: () -> Unit,
    onPlayQueue: (List<VideoItem>, Int) -> Unit,
    onShareVideo: (VideoItem) -> Unit,
    onResetProgress: (VideoItem) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit,
    onOpenPlayer: () -> Unit,
    onClosePlayer: () -> Unit,
    onEnterPip: () -> Unit,
    onStoreUpdated: (VeloxStoreSnapshot) -> Unit
) {
    var navIndex by remember { mutableIntStateOf(0) }
    var playlistPickerVideo by remember { mutableStateOf<VideoItem?>(null) }
    val scope = rememberCoroutineScope()
    val currentVideo by VeloxPlaybackManager.currentVideo.collectAsState()
    val isPlaying by VeloxPlaybackManager.isPlaying.collectAsState()

    if (isInPlayer) {
        BackHandler(onBack = onClosePlayer)
        PlayerScreen(
            store = store,
            isInPipMode = isInPipMode,
            onBack = onClosePlayer,
            onEnterPip = onEnterPip,
            onToggleFavorite = { uri ->
                VeloxCore.nativeToggleFavorite(uri)
                onStoreUpdated(VeloxCore.getStore())
            },
            onAddBookmark = { uri, pos, label ->
                onStoreUpdated(VeloxCore.addBookmark(uri, pos, label))
            },
            onDeleteBookmark = { uri, bmId ->
                onStoreUpdated(VeloxCore.deleteBookmark(uri, bmId))
            },
            onPickSubtitleFile = onPickSubtitleFile
        )
        return
    }

    DisposableEffect(Unit) {
        onDispose { }
    }

    Scaffold(
        containerColor = VeloxBg,
        bottomBar = {
            Column {
                val activeVid = currentVideo
                if (activeVid != null) {
                    Surface(
                        color = VeloxSurfaceHigh,
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlayer() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(Color(0xFF331D13), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = VeloxOrange, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    activeVid.title,
                                    color = VeloxTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (isPlaying) "Playing • Tap to resume video" else "Paused",
                                    color = VeloxTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = { VeloxPlaybackManager.togglePlayPause() }) {
                                Icon(
                                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = VeloxOrange
                                )
                            }
                            IconButton(onClick = { VeloxPlaybackManager.releasePlayer() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = VeloxTextSecondary)
                            }
                        }
                    }
                }

                NavigationBar(containerColor = VeloxSurface) {
                    val items = listOf(
                        Triple("Videos", Icons.Rounded.VideoLibrary, 0),
                        Triple("Playlists", Icons.AutoMirrored.Rounded.PlaylistPlay, 1),
                        Triple("Settings", Icons.Rounded.Settings, 2)
                    )
                    items.forEach { (label, icon, idx) ->
                        NavigationBarItem(
                            selected = navIndex == idx,
                            onClick = { navIndex = idx },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = VeloxOrange,
                                selectedTextColor = VeloxOrange,
                                indicatorColor = Color(0xFF2D1B12),
                                unselectedIconColor = VeloxTextSecondary,
                                unselectedTextColor = VeloxTextSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (navIndex) {
                0 -> LibraryScreen(
                    allVideos = allVideos,
                    store = store,
                    hasPermission = hasPermission,
                    onRequestPermission = onRequestPermission,
                    onRefresh = onRefresh,
                    onPlayQueue = onPlayQueue,
                    onToggleFavorite = { uri ->
                        VeloxCore.nativeToggleFavorite(uri)
                        onStoreUpdated(VeloxCore.getStore())
                    },
                    onAddToPlaylistRequest = { playlistPickerVideo = it },
                    onShareVideo = onShareVideo,
                    onResetProgress = onResetProgress,
                    onDeleteVideo = onDeleteVideo,
                    onUpdateSettings = { updated ->
                        scope.launch {
                            VeloxCore.saveSettings(updated)
                            onStoreUpdated(VeloxCore.getStore())
                        }
                    },
                    onPickFile = onPickVideoFile
                )

                1 -> PlaylistsScreen(
                    allVideos = allVideos,
                    store = store,
                    onPlayQueue = onPlayQueue,
                    onCreatePlaylist = { name -> onStoreUpdated(VeloxCore.createPlaylist(name)) },
                    onDeletePlaylist = { id -> onStoreUpdated(VeloxCore.deletePlaylist(id)) },
                    onToggleFavorite = { uri ->
                        VeloxCore.nativeToggleFavorite(uri)
                        onStoreUpdated(VeloxCore.getStore())
                    }
                )

                2 -> SettingsScreen(
                    settings = store.settings,
                    onUpdateSettings = { updated ->
                        scope.launch {
                            VeloxCore.saveSettings(updated)
                            onStoreUpdated(VeloxCore.getStore())
                        }
                    },
                    onClearThumbnails = { ThumbnailLoader.clear() },
                    onResetAllData = { onStoreUpdated(VeloxCore.resetAll()) }
                )
            }
        }
    }

    playlistPickerVideo?.let { targetVideo ->
        AlertDialog(
            onDismissRequest = { playlistPickerVideo = null },
            containerColor = VeloxSurfaceHigh,
            title = { Text("Add to Playlist", color = VeloxTextPrimary) },
            text = {
                if (store.playlists.isEmpty()) {
                    Text("No playlists created yet. Open the Playlists tab to create one.", color = VeloxTextSecondary)
                } else {
                    Column {
                        store.playlists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onStoreUpdated(VeloxCore.addToPlaylist(pl.id, targetVideo.uri))
                                        playlistPickerVideo = null
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = VeloxOrange)
                                Spacer(Modifier.width(10.dp))
                                Text(pl.name, color = VeloxTextPrimary, fontSize = 15.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { playlistPickerVideo = null }) {
                    Text("Close", color = VeloxOrange)
                }
            }
        )
    }
}
