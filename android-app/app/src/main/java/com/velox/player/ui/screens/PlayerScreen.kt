package com.velox.player.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.OrientationEventListener
import android.view.Surface
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.velox.player.data.AspectMode
import com.velox.player.data.VeloxStoreSnapshot
import com.velox.player.playback.VeloxPlaybackManager
import com.velox.player.ui.components.BookmarksSheet
import com.velox.player.ui.components.EqualizerSheet
import com.velox.player.ui.components.MoreOptionsSheet
import com.velox.player.ui.components.SleepTimerSheet
import com.velox.player.ui.components.SpeedSheet
import com.velox.player.ui.components.StatsOverlay
import com.velox.player.ui.components.TracksSheet
import com.velox.player.ui.theme.VeloxOrange
import com.velox.player.ui.theme.VeloxRed
import com.velox.player.ui.theme.VeloxTextPrimary
import com.velox.player.util.Formatters
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    store: VeloxStoreSnapshot,
    isInPipMode: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddBookmark: (String, Long, String) -> Unit,
    onDeleteBookmark: (String, String) -> Unit,
    onPickSubtitleFile: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val player = remember { VeloxPlaybackManager.getOrCreatePlayer(context) }
    val gestureScope = rememberCoroutineScope()

    val currentVideo by VeloxPlaybackManager.currentVideo.collectAsState()
    val isPlaying by VeloxPlaybackManager.isPlaying.collectAsState()
    val isBuffering by VeloxPlaybackManager.isBuffering.collectAsState()
    val positionMs by VeloxPlaybackManager.positionMs.collectAsState()
    val durationMs by VeloxPlaybackManager.durationMs.collectAsState()
    val engineState by VeloxPlaybackManager.engineState.collectAsState()
    val externalSubText by VeloxPlaybackManager.externalSubtitleText.collectAsState()
    val externalSubSummary by VeloxPlaybackManager.externalSubtitleSummary.collectAsState()
    val audioTracks by VeloxPlaybackManager.audioTracks.collectAsState()
    val subtitleTracks by VeloxPlaybackManager.subtitleTracks.collectAsState()
    val stats by VeloxPlaybackManager.playbackStats.collectAsState()
    val errorMsg by VeloxPlaybackManager.playbackError.collectAsState()
    val eqState by VeloxPlaybackManager.equalizerState.collectAsState()
    val autoRotateEnabled by VeloxPlaybackManager.autoRotateEnabled.collectAsState()
    val lockedOrientation by VeloxPlaybackManager.lockedOrientation.collectAsState()
    val audioOnlyMode by VeloxPlaybackManager.audioOnlyMode.collectAsState()

    val settings = store.settings
    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var aspectMode by remember { mutableStateOf(AspectMode.fromId(settings.defaultAspect)) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var boxWidth by remember { mutableFloatStateOf(1f) }
    var boxHeight by remember { mutableFloatStateOf(1f) }
    var controlInteractionToken by remember { mutableLongStateOf(0L) }

    // Swipe-down to collapse into PiP / mini-player
    var swipeDownOffsetY by remember { mutableFloatStateOf(0f) }

    // Hold-to-boost speed state (e.g. YouTube/VLC press-and-hold)
    var holdSpeedActive by remember { mutableStateOf<Float?>(null) }

    // Side double-tap seek pill state (separate from center HUD so Play/Pause never flickers)
    var doubleTapSide by remember { mutableIntStateOf(0) } // -1 left, +1 right, 0 hidden
    var leftSeekAccumSecs by remember { mutableIntStateOf(0) }
    var rightSeekAccumSecs by remember { mutableIntStateOf(0) }
    var doubleTapToken by remember { mutableLongStateOf(0L) }

    // Gesture HUD state
    var hudText by remember { mutableStateOf<String?>(null) }
    var hudFraction by remember { mutableFloatStateOf(-1f) }
    var hudIcon by remember { mutableStateOf<ImageVector?>(null) }
    var hudToken by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    var scrubThumbBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val scrubThumbCache = remember(currentVideo?.uri) { mutableMapOf<Long, Bitmap?>() }

    // Modal sheets
    var showMoreSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTracksSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }

    val latestLocked by rememberUpdatedState(isLocked)
    val latestAutoRotate by rememberUpdatedState(autoRotateEnabled)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestSettings by rememberUpdatedState(settings)
    val latestEngineSpeed by rememberUpdatedState(engineState.speed)
    val latestBoxWidth by rememberUpdatedState(boxWidth)
    val latestBoxHeight by rememberUpdatedState(boxHeight)

    // Load seekbar thumbnail preview frame off-thread while scrubbing (local videos only)
    LaunchedEffect(isScrubbing, scrubValue, currentVideo?.uri) {
        val vid = currentVideo
        if (!isScrubbing || vid == null || vid.isStream || durationMs <= 0L) {
            if (!isScrubbing) scrubThumbBitmap = null
            return@LaunchedEffect
        }
        val targetMs = (scrubValue * durationMs).toLong().coerceIn(0L, durationMs)
        val bucketKey = targetMs / 2000L
        if (scrubThumbCache.containsKey(bucketKey)) {
            scrubThumbBitmap = scrubThumbCache[bucketKey]
            return@LaunchedEffect
        }
        delay(65L) // throttle fast scrubs for silky frame rate
        val bmp = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(vid.uri))
                val frame = retriever.getFrameAtTime(targetMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    Bitmap.createScaledBitmap(frame, 180, 102, true)
                } else null
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
        if (scrubThumbCache.size > 40) scrubThumbCache.clear()
        scrubThumbCache[bucketKey] = bmp
        if (isScrubbing) scrubThumbBitmap = bmp
    }

    // Smooth Gyro/Accelerometer Auto-Rotation with dead-zone hysteresis & debounce
    val rotationHandler = remember { Handler(Looper.getMainLooper()) }
    val rotationState = remember(activity) {
        val listenerContext = context.applicationContext
        object {
            var pendingOrientation: Int? = null
            var lastAppliedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val applyRunnable = Runnable {
                val target = pendingOrientation ?: return@Runnable
                if (latestAutoRotate && !latestLocked && activity != null && lastAppliedOrientation != target) {
                    lastAppliedOrientation = target
                    activity.requestedOrientation = target
                }
            }
            val listener = object : OrientationEventListener(listenerContext, SensorManager.SENSOR_DELAY_NORMAL) {
                override fun onOrientationChanged(orientation: Int) {
                    if (orientation == ORIENTATION_UNKNOWN || !latestAutoRotate || latestLocked) return

                    val target = when {
                        orientation <= 28 || orientation >= 332 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        orientation in 242..298 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        orientation in 62..118 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                        else -> return // dead zone to avoid jitter when tilted diagonally
                    }

                    if (target != lastAppliedOrientation && target != pendingOrientation) {
                        pendingOrientation = target
                        rotationHandler.removeCallbacks(applyRunnable)
                        rotationHandler.postDelayed(applyRunnable, 320L)
                    }
                }
            }
        }
    }

    // Apply/release orientation lock and enable/disable OrientationEventListener immediately
    LaunchedEffect(activity, autoRotateEnabled, lockedOrientation) {
        rotationHandler.removeCallbacks(rotationState.applyRunnable)
        rotationState.pendingOrientation = null
        if (!autoRotateEnabled) {
            rotationState.listener.disable()
            if (activity != null) {
                val target = lockedOrientation ?: resolveCurrentActivityOrientation(activity)
                if (lockedOrientation == null) {
                    VeloxPlaybackManager.setRotationLocked(locked = true, orientation = target)
                }
                rotationState.lastAppliedOrientation = target
                activity.requestedOrientation = target
            }
        } else {
            if (activity != null) {
                rotationState.lastAppliedOrientation = resolveCurrentActivityOrientation(activity)
            }
            if (rotationState.listener.canDetectOrientation()) {
                rotationState.listener.enable()
            } else {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val toggleRotationLock: () -> Unit = {
        if (autoRotateEnabled) {
            val targetOrientation = activity?.let { resolveCurrentActivityOrientation(it) }
                ?: ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            rotationHandler.removeCallbacks(rotationState.applyRunnable)
            rotationState.pendingOrientation = null
            rotationState.listener.disable()
            rotationState.lastAppliedOrientation = targetOrientation
            VeloxPlaybackManager.setRotationLocked(locked = true, orientation = targetOrientation)
            activity?.requestedOrientation = targetOrientation
            hudIcon = Icons.Rounded.ScreenLockRotation
            hudFraction = -1f
            hudText = "Rotation locked"
            hudToken++
        } else {
            rotationHandler.removeCallbacks(rotationState.applyRunnable)
            rotationState.pendingOrientation = null
            rotationState.lastAppliedOrientation = activity?.let { resolveCurrentActivityOrientation(it) }
                ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            VeloxPlaybackManager.setRotationLocked(locked = false)
            if (rotationState.listener.canDetectOrientation()) {
                rotationState.listener.enable()
            } else {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            hudIcon = Icons.Rounded.ScreenRotation
            hudFraction = -1f
            hudText = "Rotation unlocked — Auto"
            hudToken++
        }
        controlInteractionToken++
    }

    DisposableEffect(activity) {
        onDispose {
            rotationHandler.removeCallbacks(rotationState.applyRunnable)
            rotationState.listener.disable()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Fullscreen immersive system bars & keep screen awake
    DisposableEffect(Unit) {
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            VeloxPlaybackManager.restoreEngineSpeed()
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
            VeloxPlaybackManager.saveCurrentResume()
        }
    }

    // Auto-hide controls while playing
    LaunchedEffect(
        showControls,
        isPlaying,
        isLocked,
        controlInteractionToken,
        showMoreSheet,
        showSpeedSheet,
        showTracksSheet,
        showEqSheet,
        showSleepSheet,
        showBookmarksSheet
    ) {
        val anySheet = showMoreSheet || showSpeedSheet || showTracksSheet || showEqSheet || showSleepSheet || showBookmarksSheet
        if (showControls && isPlaying && !isLocked && !anySheet && !isScrubbing) {
            delay(3800L)
            showControls = false
        }
    }

    // Auto-clear gesture HUD
    LaunchedEffect(hudToken) {
        if (hudText != null) {
            delay(950L)
            hudText = null
            hudFraction = -1f
        }
    }

    // Auto-hide double-tap side seek pill
    LaunchedEffect(doubleTapToken) {
        if (doubleTapToken > 0L) {
            delay(750L)
            doubleTapSide = 0
        }
    }

    val resizeMode = when (aspectMode) {
        AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        AspectMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
        AspectMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
    }

    val effectiveControlsVisible = showControls && !isInPipMode

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                boxWidth = it.width.toFloat().coerceAtLeast(1f)
                boxHeight = it.height.toFloat().coerceAtLeast(1f)
            }
            // Unified gesture recognizer:
            // - Single tap: toggle controls overlay
            // - Double tap left/right: seek -10s/+10s (NEVER pauses or flickers controls!)
            // - Long press hold: temporarily boost playback speed (2x / 3x), restores on release
            // - Vertical drag left/right: brightness / volume
            // - Horizontal drag: smooth seek preview
            // - Pinch: zoom 1x..3x
            .pointerInput(Unit) {
                var lastTapDownMs = 0L
                var lastTapReleaseMs = 0L
                var lastTapX = 0f
                var singleTapJob: Job? = null
                var activeDoubleTapSide = 0 // -1 left, +1 right, 0 none
                var activeDoubleTapUntilMs = 0L
                var activeDoubleTapAccumSecs = 0
                val touchSlop = viewConfiguration.touchSlop
                val doubleTapTimeoutMs = 400L
                val rapidChainTimeoutMs = 750L
                val longPressDelayMs = 420L

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTimeMs = System.currentTimeMillis()
                    val startX = down.position.x
                    val width = latestBoxWidth
                    val locked = latestLocked
                    val s = latestSettings
                    val side = if (startX < width * 0.5f) -1 else 1

                    // Cancel any pending single-tap toggle IMMEDIATELY on pointer-down
                    // so the controls overlay (center Play/Pause button) cannot turn off/on
                    // or flicker during a double-tap or rapid seek chain.
                    val isDoubleTapCandidate = !locked &&
                        !down.isConsumed &&
                        lastTapDownMs > 0L &&
                        (downTimeMs - lastTapDownMs <= doubleTapTimeoutMs ||
                            downTimeMs - lastTapReleaseMs <= doubleTapTimeoutMs) &&
                        abs(startX - lastTapX) < width * 0.45f
                    val isRapidChainTap = !locked &&
                        !down.isConsumed &&
                        activeDoubleTapSide == side &&
                        downTimeMs <= activeDoubleTapUntilMs

                    var pendingDoubleTap = isDoubleTapCandidate || isRapidChainTap
                    if (pendingDoubleTap) {
                        singleTapJob?.cancel()
                        singleTapJob = null
                    }

                    var isDragging = false
                    var isHorizontal = false
                    var isPinching = false
                    var speedHoldActivated = false
                    var consumedByChild = down.isConsumed
                    var accumX = 0f
                    var accumY = 0f
                    var seekStartPos = VeloxPlaybackManager.positionMs.value
                    var previewSeekTarget = -1L

                    var brightness = activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                    var volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

                    // Start hold-for-speed timer only when unlocked and not in a double-tap / scrubbing
                    val holdJob = if (!locked && !down.isConsumed && !pendingDoubleTap && !isScrubbing) {
                        gestureScope.launch {
                            delay(longPressDelayMs)
                            if (!isDragging && !isPinching && !latestLocked && !isScrubbing) {
                                singleTapJob?.cancel()
                                singleTapJob = null
                                speedHoldActivated = true
                                pendingDoubleTap = false
                                val configuredHold = latestSettings.holdSpeed.coerceIn(1.25f, 4.0f)
                                val boostSpeed = if (latestEngineSpeed < configuredHold - 0.05f) configuredHold else (configuredHold + 0.5f).coerceAtMost(4.0f)
                                VeloxPlaybackManager.applyTemporarySpeed(boostSpeed)
                                holdSpeedActive = boostSpeed
                            }
                        }
                    } else null

                    var isPipSwiping = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedChanges = event.changes.filter { it.pressed }
                            if (pressedChanges.isEmpty()) {
                                if (event.changes.any { it.isConsumed }) {
                                    consumedByChild = true
                                }
                                break
                            }

                            // Multi-touch pinch-to-zoom
                            if (pressedChanges.size >= 2) {
                                if (!locked) {
                                    holdJob?.cancel()
                                    pendingDoubleTap = false
                                    isPipSwiping = false
                                    swipeDownOffsetY = 0f
                                    if (speedHoldActivated) {
                                        speedHoldActivated = false
                                        holdSpeedActive = null
                                        VeloxPlaybackManager.restoreEngineSpeed()
                                    }
                                    val zoomChange = event.calculateZoom()
                                    if (abs(zoomChange - 1f) > 0.005f) {
                                        isPinching = true
                                        zoomScale = (zoomScale * zoomChange).coerceIn(1f, 3f)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                                continue
                            }

                            val change = pressedChanges.first()
                            if (change.isConsumed) {
                                consumedByChild = true
                            }
                            val delta = change.positionChange()
                            if (delta.x != 0f || delta.y != 0f) {
                                accumX += delta.x
                                accumY += delta.y

                                if (!isDragging && !isPinching) {
                                    val distSq = accumX * accumX + accumY * accumY
                                    if (distSq > touchSlop * touchSlop) {
                                        isDragging = true
                                        pendingDoubleTap = false
                                        holdJob?.cancel()
                                        if (speedHoldActivated) {
                                            speedHoldActivated = false
                                            holdSpeedActive = null
                                            VeloxPlaybackManager.restoreEngineSpeed()
                                        }
                                        isHorizontal = abs(accumX) > abs(accumY)
                                        if (isHorizontal) {
                                            seekStartPos = VeloxPlaybackManager.positionMs.value
                                        } else {
                                            val inCenterZone = startX in (width * 0.30f)..(width * 0.70f)
                                            if (inCenterZone && accumY > 0f && !isInPipMode) {
                                                isPipSwiping = true
                                            } else {
                                                brightness = activity?.window?.attributes?.screenBrightness
                                                    ?.takeIf { it >= 0f } ?: 0.5f
                                                volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                                            }
                                        }
                                    }
                                }

                                if (isDragging && !locked && !speedHoldActivated && !consumedByChild) {
                                    if (isPipSwiping) {
                                        change.consume()
                                        swipeDownOffsetY = accumY.coerceAtLeast(0f)
                                        if (swipeDownOffsetY > latestBoxHeight * 0.20f) {
                                            hudIcon = Icons.Rounded.PictureInPictureAlt
                                            hudFraction = -1f
                                            hudText = "Release for PiP"
                                            hudToken++
                                        }
                                    } else if (isHorizontal && s.gestureSeek && latestDurationMs > 0L) {
                                        change.consume()
                                        val deltaMs = ((accumX / width) * 120_000f).toLong()
                                        val target = (seekStartPos + deltaMs).coerceIn(0L, latestDurationMs)
                                        previewSeekTarget = target
                                        val deltaSec = (target - seekStartPos) / 1000L
                                        val sign = if (deltaSec >= 0) "+" else ""
                                        hudIcon = null
                                        hudFraction = -1f
                                        hudText = "${Formatters.formatDuration(target)}  (${sign}${deltaSec}s)"
                                        hudToken++
                                    } else if (!isHorizontal) {
                                        val normDelta = -delta.y / 480f
                                        if (startX < width / 2f && s.gestureBrightness) {
                                            change.consume()
                                            brightness = (brightness + normDelta).coerceIn(0.01f, 1.0f)
                                            activity?.window?.let { win ->
                                                val lp = win.attributes
                                                lp.screenBrightness = brightness
                                                win.attributes = lp
                                            }
                                            hudIcon = Icons.Rounded.BrightnessHigh
                                            hudFraction = brightness
                                            hudText = "${(brightness * 100).toInt()}%"
                                            hudToken++
                                        } else if (startX >= width / 2f && s.gestureVolume) {
                                            change.consume()
                                            volume = (volume + normDelta * maxVol).coerceIn(0f, maxVol.toFloat())
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume.toInt(), 0)
                                            hudIcon = Icons.AutoMirrored.Rounded.VolumeUp
                                            hudFraction = volume / maxVol
                                            hudText = "${((volume / maxVol) * 100).toInt()}%"
                                            hudToken++
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        holdJob?.cancel()
                        if (speedHoldActivated) {
                            holdSpeedActive = null
                            VeloxPlaybackManager.restoreEngineSpeed()
                        }
                    }

                    // Complete swipe-down to PiP / mini-player
                    if (isPipSwiping) {
                        val triggerPip = swipeDownOffsetY > latestBoxHeight * 0.20f
                        swipeDownOffsetY = 0f
                        if (triggerPip) {
                            onEnterPip()
                        }
                        return@awaitEachGesture
                    }

                    // Apply horizontal seek on release
                    if (previewSeekTarget >= 0L) {
                        VeloxPlaybackManager.seekTo(previewSeekTarget)
                        return@awaitEachGesture
                    }

                    // Ignore tap if consumed by a child control, drag, pinch, or speed-hold
                    if (consumedByChild || isDragging || isPinching || speedHoldActivated) {
                        return@awaitEachGesture
                    }

                    // Handle single-tap vs double-tap (double-tap NEVER pauses or toggles controls!)
                    val releaseTimeMs = System.currentTimeMillis()
                    if (!locked && pendingDoubleTap) {
                        singleTapJob?.cancel()
                        singleTapJob = null
                        lastTapDownMs = 0L
                        lastTapReleaseMs = 0L

                        val stepSecs = s.doubleTapSeekSecs.coerceAtLeast(1)
                        val stepMs = stepSecs * 1000L
                        val continuingChain = activeDoubleTapSide == side && downTimeMs <= activeDoubleTapUntilMs
                        activeDoubleTapSide = side
                        activeDoubleTapAccumSecs = if (continuingChain) activeDoubleTapAccumSecs + stepSecs else stepSecs
                        activeDoubleTapUntilMs = releaseTimeMs + rapidChainTimeoutMs

                        if (side < 0) {
                            VeloxPlaybackManager.seekBy(-stepMs)
                            leftSeekAccumSecs = activeDoubleTapAccumSecs
                        } else {
                            VeloxPlaybackManager.seekBy(stepMs)
                            rightSeekAccumSecs = activeDoubleTapAccumSecs
                        }
                        doubleTapSide = side
                        doubleTapToken++
                        controlInteractionToken++
                    } else {
                        lastTapDownMs = downTimeMs
                        lastTapReleaseMs = releaseTimeMs
                        lastTapX = startX
                        singleTapJob?.cancel()
                        singleTapJob = gestureScope.launch {
                            delay(doubleTapTimeoutMs)
                            showControls = !showControls
                        }
                    }
                }
            }
    ) {
        // Hardware-accelerated Video Surface
        val pipDragProgress = (swipeDownOffsetY / boxHeight.coerceAtLeast(1f)).coerceIn(0f, 0.5f)
        val pipScale = 1f - (pipDragProgress * 0.45f)
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
                view.resizeMode = resizeMode
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = zoomScale * pipScale,
                    scaleY = zoomScale * pipScale,
                    translationY = swipeDownOffsetY * 0.85f
                )
        )

        // Audio-Only / Background Playback Overlay
        if (audioOnlyMode && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF50B0B10)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .background(Color(0xFF2D1B12), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Headset,
                            contentDescription = null,
                            tint = VeloxOrange,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Text(
                        text = currentVideo?.title ?: "Audio-Only Playback",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Audio-Only Mode • Safe to turn off screen",
                        color = VeloxOrange,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = { VeloxPlaybackManager.setAudioOnlyMode(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = VeloxOrange)
                    ) {
                        Text("Show Video", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Rust-parsed External Subtitle Overlay
        if (externalSubText.isNotBlank() && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (effectiveControlsVisible) 124.dp else 32.dp, start = 20.dp, end = 20.dp)
            ) {
                Text(
                    text = externalSubText,
                    color = Color.White,
                    fontSize = settings.subtitleSizeSp.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .background(
                            Color.Black.copy(alpha = settings.subtitleBgOpacity),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        // Technical Stats Overlay
        if (showStats && !isInPipMode) {
            StatsOverlay(
                stats = stats,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 62.dp)
            )
        }

        // Lock-only button when screen is locked
        if (isLocked && effectiveControlsVisible) {
            Surface(
                color = Color(0xBB14141A),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 24.dp)
            ) {
                IconButton(onClick = { isLocked = false }) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = "Unlock", tint = VeloxOrange)
                }
            }
        }

        // Full Overlay Controls (placed BELOW feedback pills/HUDs so nothing overlaps them!)
        AnimatedVisibility(
            visible = effectiveControlsVisible && !isLocked,
            enter = fadeIn(animationSpec = tween(150)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient & bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp)
                    ) {
                        Text(
                            text = currentVideo?.title ?: "Velox Player",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(stats.containerFormat, stats.resolution, Formatters.formatSpeed(engineState.speed))
                                .filter { it.isNotBlank() && it != "—" }
                                .joinToString(" • "),
                            color = Color(0xCCFFFFFF),
                            fontSize = 11.sp
                        )
                    }

                    currentVideo?.let { vid ->
                        val fav = store.favorites.contains(vid.uri)
                        IconButton(
                            onClick = {
                                onToggleFavorite(vid.uri)
                                controlInteractionToken++
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (fav) VeloxOrange else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onAddBookmark(vid.uri, positionMs, "At ${Formatters.formatDuration(positionMs)}")
                                hudText = "Bookmark saved"
                                hudFraction = -1f
                                hudIcon = Icons.Rounded.BookmarkAdd
                                hudToken++
                                controlInteractionToken++
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Rounded.BookmarkAdd,
                                contentDescription = "Bookmark",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Dedicated Rotation Lock button (independent of touch Lock)
                    IconButton(
                        onClick = toggleRotationLock,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            if (autoRotateEnabled) Icons.Rounded.ScreenRotation else Icons.Rounded.ScreenLockRotation,
                            contentDescription = if (autoRotateEnabled) "Lock rotation" else "Unlock rotation",
                            tint = if (autoRotateEnabled) Color.White else VeloxOrange,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onEnterPip,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "PiP",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Center Play / Prev / Next Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(color = Color(0x77000000), shape = CircleShape) {
                        IconButton(
                            onClick = {
                                VeloxPlaybackManager.playPrevious()
                                controlInteractionToken++
                            },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }

                    Surface(color = VeloxOrange, shape = CircleShape) {
                        IconButton(
                            onClick = {
                                VeloxPlaybackManager.togglePlayPause()
                                controlInteractionToken++
                            },
                            modifier = Modifier.size(68.dp)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.Black,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    Surface(color = Color(0x77000000), shape = CircleShape) {
                        IconButton(
                            onClick = {
                                VeloxPlaybackManager.playNext(manual = true)
                                controlInteractionToken++
                            },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                }

                // Bottom gradient, Seekbar, and CLEAN non-scrolling Action Bar + 3-dot More menu
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000)))
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    val sliderVal = if (isScrubbing) {
                        scrubValue
                    } else if (durationMs > 0L) {
                        positionMs.toFloat() / durationMs.toFloat()
                    } else 0f

                    if (isScrubbing && durationMs > 0L) {
                        val previewMs = (scrubValue * durationMs).toLong().coerceIn(0L, durationMs)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 46.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = Color(0xEE121218),
                                shape = RoundedCornerShape(10.dp),
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .border(1.5.dp, VeloxOrange, RoundedCornerShape(10.dp))
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    val thumb = scrubThumbBitmap
                                    if (thumb != null) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .width(128.dp)
                                                .height(72.dp)
                                                .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp))
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatDuration(previewMs),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            Formatters.formatDuration(
                                if (isScrubbing) (scrubValue * durationMs).toLong() else positionMs
                            ),
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.width(54.dp)
                        )
                        Slider(
                            value = sliderVal.coerceIn(0f, 1f),
                            onValueChange = {
                                isScrubbing = true
                                scrubValue = it
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    VeloxPlaybackManager.seekTo((scrubValue * durationMs).toLong())
                                }
                                isScrubbing = false
                                controlInteractionToken++
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = VeloxOrange,
                                activeTrackColor = VeloxOrange,
                                inactiveTrackColor = Color(0x55FFFFFF)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            Formatters.formatDuration(durationMs),
                            color = Color(0xCCFFFFFF),
                            fontSize = 12.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(54.dp)
                        )
                    }

                    // Active A-B loop indicator badge (only when active)
                    if (engineState.abStartMs != null) {
                        val aTxt = Formatters.formatDuration(engineState.abStartMs ?: 0L)
                        val bTxt = engineState.abEndMs?.let { Formatters.formatDuration(it) } ?: "…"
                        Text(
                            text = "A-B Loop: $aTxt → $bTxt",
                            color = VeloxOrange,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clickable { VeloxPlaybackManager.clearAbLoop() }
                                .padding(start = 8.dp, bottom = 4.dp)
                        )
                    }

                    // Clean 5-item bottom control bar — ZERO scrolling needed in portrait or landscape!
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerActionButton(Icons.Rounded.Lock, "Lock", false) {
                            isLocked = true
                        }
                        PlayerActionButton(
                            Icons.Rounded.Speed,
                            Formatters.formatSpeed(engineState.speed),
                            engineState.speed != 1.0f
                        ) {
                            showSpeedSheet = true
                        }
                        PlayerActionButton(
                            Icons.Rounded.Subtitles,
                            if (externalSubSummary != null) "Sub*" else "Tracks",
                            externalSubSummary != null
                        ) {
                            showTracksSheet = true
                        }
                        PlayerActionButton(
                            Icons.Rounded.AspectRatio,
                            aspectMode.label,
                            aspectMode != AspectMode.FIT
                        ) {
                            aspectMode = aspectMode.next()
                            zoomScale = 1f
                            controlInteractionToken++
                        }
                        val anyMoreActive = eqState.enabled ||
                            eqState.audioBoostMb > 0 ||
                            engineState.abStartMs != null ||
                            engineState.repeatMode != "off" ||
                            engineState.shuffle ||
                            engineState.sleepRemainingSecs != null ||
                            showStats ||
                            audioOnlyMode
                        PlayerActionButton(Icons.Rounded.MoreVert, "More", anyMoreActive) {
                            showMoreSheet = true
                        }
                    }
                }
            }
        }

        // === TOP Z-LAYER FEEDBACK OVERLAYS (ALWAYS ABOVE PLAY/PAUSE & TOP BAR) ===

        // Hold-for-speed pill indicator (sits cleanly below top bar when controls are visible)
        AnimatedVisibility(
            visible = holdSpeedActive != null && !isInPipMode,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = if (effectiveControlsVisible && !isLocked) 68.dp else 18.dp)
        ) {
            Surface(
                color = Color(0xEC14141C),
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = VeloxOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${Formatters.formatSpeed(holdSpeedActive ?: 2.0f)} Speed",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Double-tap seek side pills (always on top, shifted above center button row when UI is visible!)
        AnimatedVisibility(
            visible = doubleTapSide == -1 && !isInPipMode,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(
                    start = 24.dp,
                    bottom = if (effectiveControlsVisible && !isLocked) 128.dp else 0.dp
                )
        ) {
            DoubleTapSeekPill(
                isForward = false,
                accumSecs = leftSeekAccumSecs
            )
        }

        AnimatedVisibility(
            visible = doubleTapSide == 1 && !isInPipMode,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(
                    end = 24.dp,
                    bottom = if (effectiveControlsVisible && !isLocked) 128.dp else 0.dp
                )
        ) {
            DoubleTapSeekPill(
                isForward = true,
                accumSecs = rightSeekAccumSecs
            )
        }

        // Gesture HUD indicator (brightness / volume / seek / bookmark — always above center Play/Pause!)
        if (hudText != null && !isInPipMode) {
            Surface(
                color = Color(0xE00D0D14),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = if (effectiveControlsVisible && !isLocked) 136.dp else 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (hudIcon != null) {
                        Icon(hudIcon!!, null, tint = VeloxOrange, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(hudText ?: "", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    if (hudFraction >= 0f) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .width(110.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0x55FFFFFF))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(hudFraction.coerceIn(0f, 1f))
                                    .height(5.dp)
                                    .background(VeloxOrange)
                            )
                        }
                    }
                }
            }
        }

        // Buffering spinner (top z-layer)
        if (isBuffering && !isInPipMode) {
            CircularProgressIndicator(
                color = VeloxOrange,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(46.dp)
            )
        }

        // Playback error card with Retry button (top z-layer)
        if (errorMsg != null && !isInPipMode) {
            Surface(
                color = Color(0xEE1A1012),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Playback Error", color = VeloxRed, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(errorMsg ?: "", color = VeloxTextPrimary, fontSize = 12.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { VeloxPlaybackManager.retryCurrent() },
                        colors = ButtonDefaults.buttonColors(containerColor = VeloxOrange)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        MoreOptionsSheet(
            eqPresetName = eqState.presetName,
            eqActive = eqState.enabled || eqState.audioBoostMb > 0,
            abStartMs = engineState.abStartMs,
            abEndMs = engineState.abEndMs,
            repeatMode = engineState.repeatMode,
            shuffleEnabled = engineState.shuffle,
            sleepRemainingSecs = engineState.sleepRemainingSecs,
            showStats = showStats,
            autoRotateEnabled = autoRotateEnabled,
            audioOnlyMode = audioOnlyMode,
            onOpenEqualizer = { showEqSheet = true },
            onStepAbLoop = { VeloxPlaybackManager.stepAbLoop() },
            onClearAbLoop = { VeloxPlaybackManager.clearAbLoop() },
            onCycleRepeat = { VeloxPlaybackManager.cycleRepeat() },
            onToggleShuffle = { VeloxPlaybackManager.toggleShuffle() },
            onOpenSleepTimer = { showSleepSheet = true },
            onOpenBookmarks = { showBookmarksSheet = true },
            onToggleStats = { showStats = !showStats },
            onToggleAutoRotate = toggleRotationLock,
            onToggleAudioOnly = {
                val nowAudioOnly = VeloxPlaybackManager.toggleAudioOnlyMode()
                hudIcon = Icons.Rounded.Headset
                hudFraction = -1f
                hudText = if (nowAudioOnly) "Audio-Only Mode ON" else "Video Restored"
                hudToken++
            },
            onDismiss = { showMoreSheet = false }
        )
    }

    if (showSpeedSheet) {
        SpeedSheet(
            currentSpeed = engineState.speed,
            onSelectSpeed = { VeloxPlaybackManager.setSpeed(it) },
            onDismiss = { showSpeedSheet = false }
        )
    }

    if (showTracksSheet) {
        TracksSheet(
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            externalSubtitle = externalSubSummary,
            onSelectAudio = { VeloxPlaybackManager.selectAudioTrack(it) },
            onSelectEmbeddedSub = { VeloxPlaybackManager.selectEmbeddedSubtitle(it) },
            onPickExternalSub = {
                showTracksSheet = false
                onPickSubtitleFile()
            },
            onAdjustSubDelay = { VeloxPlaybackManager.adjustSubtitleDelay(it) },
            onClearExternalSub = { VeloxPlaybackManager.clearExternalSubtitle() },
            onDismiss = { showTracksSheet = false }
        )
    }

    if (showEqSheet) {
        EqualizerSheet(
            eqState = eqState,
            onApplyPreset = { VeloxPlaybackManager.applyEqPreset(it) },
            onUpdateEq = { VeloxPlaybackManager.updateEqualizer(it) },
            onDismiss = { showEqSheet = false }
        )
    }

    if (showSleepSheet) {
        SleepTimerSheet(
            remainingSecs = engineState.sleepRemainingSecs,
            onSelectMinutes = { VeloxPlaybackManager.setSleepTimerMinutes(it) },
            onDismiss = { showSleepSheet = false }
        )
    }

    if (showBookmarksSheet && currentVideo != null) {
        val uri = currentVideo!!.uri
        BookmarksSheet(
            bookmarks = store.bookmarks[uri].orEmpty(),
            currentPosMs = positionMs,
            onAddBookmark = { onAddBookmark(uri, positionMs, "Bookmark ${Formatters.formatDuration(positionMs)}") },
            onSeekTo = { VeloxPlaybackManager.seekTo(it) },
            onDeleteBookmark = { bmId -> onDeleteBookmark(uri, bmId) },
            onDismiss = { showBookmarksSheet = false }
        )
    }
}

@Composable
private fun DoubleTapSeekPill(
    isForward: Boolean,
    accumSecs: Int
) {
    Surface(
        color = Color(0xCC0D0D14),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                contentDescription = null,
                tint = VeloxOrange,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (isForward) "+${accumSecs}s »" else "« -${accumSecs}s",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun resolveCurrentActivityOrientation(activity: Activity): Int {
    val displayRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display?.rotation
    } else {
        @Suppress("DEPRECATION")
        activity.windowManager.defaultDisplay?.rotation
    }
    return when (displayRotation) {
        Surface.ROTATION_0 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        Surface.ROTATION_90 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Surface.ROTATION_180 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
        Surface.ROTATION_270 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        else -> {
            if (activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }
}

@Composable
private fun PlayerActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) VeloxOrange else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = if (active) VeloxOrange else Color(0xDDFFFFFF),
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
