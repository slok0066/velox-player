package com.velox.player.playback

import android.content.Context
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.velox.player.data.EngineSnapshot
import com.velox.player.data.EqualizerState
import com.velox.player.data.PlaybackStats
import com.velox.player.data.SubtitleSummary
import com.velox.player.data.TrackOption
import com.velox.player.data.VideoItem
import com.velox.player.nativebridge.VeloxCore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@OptIn(UnstableApi::class)
object VeloxPlaybackManager {
    private var appContext: Context? = null
    private var exoPlayer: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var queueItems: List<VideoItem> = emptyList()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastResumeSaveMs = 0L

    private val _currentVideo = MutableStateFlow<VideoItem?>(null)
    val currentVideo: StateFlow<VideoItem?> = _currentVideo.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _bufferedMs = MutableStateFlow(0L)
    val bufferedMs: StateFlow<Long> = _bufferedMs.asStateFlow()

    private val _engineState = MutableStateFlow(EngineSnapshot())
    val engineState: StateFlow<EngineSnapshot> = _engineState.asStateFlow()

    private val _externalSubtitleText = MutableStateFlow("")
    val externalSubtitleText: StateFlow<String> = _externalSubtitleText.asStateFlow()

    private val _externalSubtitleSummary = MutableStateFlow<SubtitleSummary?>(null)
    val externalSubtitleSummary: StateFlow<SubtitleSummary?> = _externalSubtitleSummary.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val audioTracks: StateFlow<List<TrackOption>> = _audioTracks.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val subtitleTracks: StateFlow<List<TrackOption>> = _subtitleTracks.asStateFlow()

    private val _playbackStats = MutableStateFlow(PlaybackStats())
    val playbackStats: StateFlow<PlaybackStats> = _playbackStats.asStateFlow()

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

    private val _videoAspectRatio = MutableStateFlow(16f / 9f)
    val videoAspectRatio: StateFlow<Float> = _videoAspectRatio.asStateFlow()

    private val _equalizerState = MutableStateFlow(EqualizerState())
    val equalizerState: StateFlow<EqualizerState> = _equalizerState.asStateFlow()

    private val _autoRotateEnabled = MutableStateFlow(true)
    val autoRotateEnabled: StateFlow<Boolean> = _autoRotateEnabled.asStateFlow()

    private val _lockedOrientation = MutableStateFlow<Int?>(null)
    val lockedOrientation: StateFlow<Int?> = _lockedOrientation.asStateFlow()

    private val _audioOnlyMode = MutableStateFlow(false)
    val audioOnlyMode: StateFlow<Boolean> = _audioOnlyMode.asStateFlow()

    private var dataSourceFactory: DefaultDataSource.Factory? = null
    private var httpDataSourceFactory: DefaultHttpDataSource.Factory? = null

    private var onStoreChanged: (() -> Unit)? = null

    fun setStoreChangeListener(listener: (() -> Unit)?) {
        onStoreChanged = listener
    }

    fun setAudioOnlyMode(enabled: Boolean) {
        _audioOnlyMode.value = enabled
        trackSelector?.let { selector ->
            selector.parameters = selector.parameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, enabled)
                .build()
        }
    }

    fun toggleAudioOnlyMode(): Boolean {
        val next = !_audioOnlyMode.value
        setAudioOnlyMode(next)
        return next
    }

    fun setRotationLocked(locked: Boolean, orientation: Int? = null) {
        if (locked) {
            _autoRotateEnabled.value = false
            _lockedOrientation.value = orientation
        } else {
            _autoRotateEnabled.value = true
            _lockedOrientation.value = null
        }
    }

    fun toggleAutoRotate(currentOrientation: Int? = null): Boolean {
        val nextAuto = !_autoRotateEnabled.value
        setRotationLocked(
            locked = !nextAuto,
            orientation = if (!nextAuto) currentOrientation else null
        )
        return nextAuto
    }

    private fun ensureDataSourceFactory(context: Context): DefaultDataSource.Factory {
        dataSourceFactory?.let { return it }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setDefaultRequestProperties(mapOf("Accept" to "*/*"))
        val dsFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
        httpDataSourceFactory = httpFactory
        dataSourceFactory = dsFactory
        return dsFactory
    }

    private val ticker = object : Runnable {
        override fun run() {
            val player = exoPlayer
            if (player != null) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                _positionMs.value = pos
                if (dur > 0L) _durationMs.value = dur
                _bufferedMs.value = player.bufferedPosition.coerceAtLeast(0L)

                // Rust A-B loop check
                val abTarget = VeloxCore.nativeCheckAbSeek(pos)
                if (abTarget >= 0L) {
                    player.seekTo(abTarget)
                }

                // Rust O(log n) external subtitle cue lookup
                if (_externalSubtitleSummary.value != null) {
                    _externalSubtitleText.value = VeloxCore.nativeGetSubtitleCue(pos)
                }

                // Rust sleep timer check
                val (expired, remSecs) = VeloxCore.pollSleepTimer()
                if (expired) {
                    player.pause()
                    _engineState.value = VeloxCore.getEngineState()
                } else if (remSecs >= 0L && _engineState.value.sleepRemainingSecs != remSecs) {
                    _engineState.value = _engineState.value.copy(sleepRemainingSecs = remSecs)
                }

                // Persist resume position every 5 seconds while playing
                val cur = _currentVideo.value
                val now = System.currentTimeMillis()
                if (cur != null && !cur.isStream && player.isPlaying && dur > 0L && now - lastResumeSaveMs >= 5000L) {
                    lastResumeSaveMs = now
                    VeloxCore.nativeUpdateResume(cur.uri, pos, dur)
                }

                // Update dropped frames stats lazily
                val dropped = player.videoDecoderCounters?.droppedBufferCount?.toLong() ?: 0L
                if (_playbackStats.value.droppedFrames != dropped) {
                    _playbackStats.value = _playbackStats.value.copy(droppedFrames = dropped)
                }
            }
            mainHandler.postDelayed(this, 200L)
        }
    }

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        appContext = context.applicationContext
        exoPlayer?.let { return it }

        val settings = VeloxCore.getStore().settings
        _equalizerState.value = settings.equalizer

        val selector = DefaultTrackSelector(context.applicationContext)
        trackSelector = selector

        val dsFactory = ensureDataSourceFactory(context.applicationContext)

        val renderersFactory = DefaultRenderersFactory(context.applicationContext).apply {
            setExtensionRendererMode(
                if (settings.hwAcceleration) {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                } else {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                }
            )
            setEnableDecoderFallback(true)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context.applicationContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
            .setTrackSelector(selector)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                if (!isPlaying) saveCurrentResume()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _isBuffering.value = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    _playbackError.value = null
                    val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                    _durationMs.value = dur
                    attachAudioFx(player.audioSessionId)
                    refreshStats(player)
                }
                if (playbackState == Player.STATE_ENDED) {
                    saveCurrentResume()
                    val currentSettings = VeloxCore.getStore().settings
                    if (currentSettings.autoPlayNext || _engineState.value.repeatMode != "off") {
                        playNext(manual = false)
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height
                    if (ratio.isFinite() && ratio > 0f) {
                        _videoAspectRatio.value = ratio
                    }
                    _playbackStats.value = _playbackStats.value.copy(
                        resolution = "${videoSize.width}×${videoSize.height}"
                    )
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTrackLists(tracks)
                refreshStats(player)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachAudioFx(audioSessionId)
            }

            override fun onPlayerError(error: PlaybackException) {
                _playbackError.value = formatPlaybackError(error)
                _isBuffering.value = false
            }
        })

        exoPlayer = player
        mainHandler.removeCallbacks(ticker)
        mainHandler.post(ticker)
        return player
    }

    private fun formatPlaybackError(error: PlaybackException): String {
        return when {
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> {
                "Unsupported file format. Try MP4, MKV, WebM, MOV, or AVI."
            }
            else -> error.localizedMessage ?: "Playback error (${error.errorCodeName})"
        }
    }

    private fun buildMediaSource(context: Context, mediaItem: MediaItem): MediaSource {
        val dsFactory = ensureDataSourceFactory(context)
        return ProgressiveMediaSource.Factory(dsFactory).createMediaSource(mediaItem)
    }

    fun retryCurrent() {
        val ctx = appContext ?: return
        val item = _currentVideo.value ?: return
        loadAndPlay(ctx, item)
    }

    fun playQueue(context: Context, items: List<VideoItem>, startIndex: Int) {
        if (items.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, items.lastIndex)
        queueItems = items
        _engineState.value = VeloxCore.setQueue(items.map { it.uri }, safeIdx)
        loadAndPlay(context, items[safeIdx])
    }

    fun playSingle(context: Context, item: VideoItem) {
        playQueue(context, listOf(item), 0)
    }

    private fun loadAndPlay(context: Context, item: VideoItem) {
        val player = getOrCreatePlayer(context)
        val store = VeloxCore.getStore()
        val settings = store.settings

        val cleanedUri = item.uri.trim().trim('"', '\'')
        val cleanItem = if (cleanedUri != item.uri) item.copy(uri = cleanedUri) else item

        _currentVideo.value = cleanItem
        _playbackError.value = null
        _positionMs.value = 0L
        _durationMs.value = cleanItem.durationMs
        _externalSubtitleText.value = ""
        _externalSubtitleSummary.value = null
        VeloxCore.nativeClearSubtitle()

        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(cleanItem.title)
            .setArtist(cleanItem.folder)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(cleanItem.uri))
            .setMediaId(cleanItem.uri)
            .setMediaMetadata(mediaMetadata)
            .build()

        val mediaSource = buildMediaSource(context, mediaItem)
        player.setMediaSource(mediaSource)

        val speed = VeloxCore.nativeSetSpeed(settings.defaultSpeed)
        player.setPlaybackSpeed(speed)
        _engineState.value = VeloxCore.getEngineState()

        val resumePos = if (settings.resumePlayback && !cleanItem.isStream) {
            store.resumePositions[cleanItem.uri]?.positionMs ?: cleanItem.resumeMs
        } else 0L

        player.prepare()
        if (resumePos > 3000L) {
            player.seekTo(resumePos)
        }
        player.playWhenReady = true

        _playbackStats.value = PlaybackStats(
            resolution = if (cleanItem.width > 0 && cleanItem.height > 0) "${cleanItem.width}×${cleanItem.height}" else "—",
            decoderMode = if (settings.hwAcceleration) "Hardware (MediaCodec)" else "Hybrid / Software",
            containerFormat = VeloxCore.nativeDetectFormat(cleanItem.uri.ifBlank { cleanItem.title }),
            rustCoreVersion = VeloxCore.engineVersion
        )

        VeloxCore.nativeRecordHistory(
            uri = cleanItem.uri,
            title = cleanItem.title,
            durationMs = cleanItem.durationMs,
            lastPosMs = resumePos,
            isStream = cleanItem.isStream
        )
        onStoreChanged?.invoke()
    }

    fun applyTemporarySpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed.coerceIn(0.25f, 4.0f))
    }

    fun restoreEngineSpeed() {
        exoPlayer?.setPlaybackSpeed(_engineState.value.speed)
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val clamped = positionMs.coerceIn(0L, (_durationMs.value).coerceAtLeast(positionMs))
        player.seekTo(clamped)
        _positionMs.value = clamped
        if (_externalSubtitleSummary.value != null) {
            _externalSubtitleText.value = VeloxCore.nativeGetSubtitleCue(clamped)
        }
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        seekTo(player.currentPosition + deltaMs)
    }

    fun playNext(manual: Boolean) {
        val ctx = appContext ?: return
        saveCurrentResume()
        val nextUri = VeloxCore.nativeNextInQueue(manual)
        if (nextUri.isBlank()) return
        val nextItem = queueItems.firstOrNull { it.uri == nextUri } ?: return
        loadAndPlay(ctx, nextItem)
    }

    fun playPrevious() {
        val ctx = appContext ?: return
        val player = exoPlayer
        if (player != null && player.currentPosition > 5000L) {
            seekTo(0L)
            return
        }
        saveCurrentResume()
        val prevUri = VeloxCore.nativePrevInQueue()
        if (prevUri.isBlank()) return
        val prevItem = queueItems.firstOrNull { it.uri == prevUri } ?: return
        loadAndPlay(ctx, prevItem)
    }

    fun setSpeed(speed: Float) {
        val applied = VeloxCore.nativeSetSpeed(speed)
        exoPlayer?.setPlaybackSpeed(applied)
        _engineState.value = VeloxCore.getEngineState()
    }

    fun cycleRepeat() {
        VeloxCore.nativeCycleRepeat()
        _engineState.value = VeloxCore.getEngineState()
    }

    fun toggleShuffle() {
        VeloxCore.nativeToggleShuffle()
        _engineState.value = VeloxCore.getEngineState()
    }

    fun stepAbLoop() {
        val pos = exoPlayer?.currentPosition ?: 0L
        _engineState.value = VeloxCore.stepAbLoop(pos)
    }

    fun clearAbLoop() {
        VeloxCore.nativeClearAbLoop()
        _engineState.value = VeloxCore.getEngineState()
    }

    fun setSleepTimerMinutes(minutes: Int) {
        _engineState.value = VeloxCore.setSleepTimer(minutes * 60L)
    }

    fun loadExternalSubtitle(name: String, content: String): SubtitleSummary {
        val summary = VeloxCore.loadSubtitle(name, content)
        _externalSubtitleSummary.value = summary
        _externalSubtitleText.value = VeloxCore.nativeGetSubtitleCue(_positionMs.value)
        // Disable embedded captions while external Rust-parsed subtitle is active
        trackSelector?.parameters = trackSelector!!.parameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        return summary
    }

    fun clearExternalSubtitle() {
        VeloxCore.nativeClearSubtitle()
        _externalSubtitleSummary.value = null
        _externalSubtitleText.value = ""
    }

    fun adjustSubtitleDelay(deltaMs: Long) {
        val current = _externalSubtitleSummary.value ?: return
        val updated = VeloxCore.nativeSetSubtitleDelay(current.delayMs + deltaMs)
        _externalSubtitleSummary.value = current.copy(delayMs = updated)
        _externalSubtitleText.value = VeloxCore.nativeGetSubtitleCue(_positionMs.value)
    }

    fun selectAudioTrack(option: TrackOption) {
        val player = exoPlayer ?: return
        val selector = trackSelector ?: return
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        val builder = selector.parameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        selector.parameters = builder.build()
    }

    fun selectEmbeddedSubtitle(option: TrackOption?) {
        val player = exoPlayer ?: return
        val selector = trackSelector ?: return
        clearExternalSubtitle()
        val builder = selector.parameters.buildUpon()
        if (option == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        selector.parameters = builder.build()
    }

    fun applyEqPreset(presetName: String) {
        val eq = VeloxCore.applyEqPreset(presetName)
        _equalizerState.value = eq
        syncAudioFx(eq)
        onStoreChanged?.invoke()
    }

    fun updateEqualizer(eq: EqualizerState) {
        val saved = VeloxCore.updateEq(eq)
        _equalizerState.value = saved
        syncAudioFx(saved)
        onStoreChanged?.invoke()
    }

    private fun attachAudioFx(sessionId: Int) {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        if (sessionId == currentAudioSessionId && equalizer != null) {
            syncAudioFx(_equalizerState.value)
            return
        }
        releaseAudioFx()
        currentAudioSessionId = sessionId
        runCatching {
            equalizer = Equalizer(0, sessionId)
        }
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(sessionId)
        }
        syncAudioFx(_equalizerState.value)
    }

    private fun syncAudioFx(eq: EqualizerState) {
        runCatching {
            equalizer?.let { nativeEq ->
                nativeEq.enabled = eq.enabled
                val numBands = nativeEq.numberOfBands.toInt()
                val range = nativeEq.bandLevelRange
                val minLevel = range[0].toInt()
                val maxLevel = range[1].toInt()
                for (i in 0 until numBands) {
                    val srcIdx = if (numBands <= 5) i else ((i * 5) / numBands).coerceIn(0, 4)
                    val target = eq.bandsMb.getOrElse(srcIdx) { 0 }.coerceIn(minLevel, maxLevel)
                    nativeEq.setBandLevel(i.toShort(), target.toShort())
                }
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                le.enabled = eq.audioBoostMb > 0
                le.setTargetGain(eq.audioBoostMb)
            }
        }
    }

    private fun releaseAudioFx() {
        runCatching { equalizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        loudnessEnhancer = null
        currentAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun refreshTrackLists(tracks: Tracks) {
        val audios = mutableListOf<TrackOption>()
        val subs = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val fmt = group.getTrackFormat(tIdx)
                val lang = fmt.language?.uppercase() ?: "UND"
                val title = fmt.label ?: buildTrackLabel(fmt, tIdx + 1)
                val opt = TrackOption(
                    id = "${group.type}_${gIdx}_${tIdx}",
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    label = title,
                    language = lang,
                    isSelected = group.isTrackSelected(tIdx),
                    codec = fmt.sampleMimeType ?: ""
                )
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> audios += opt
                    C.TRACK_TYPE_TEXT -> subs += opt
                }
            }
        }
        _audioTracks.value = audios
        _subtitleTracks.value = subs
    }

    private fun buildTrackLabel(fmt: Format, num: Int): String {
        val langPart = fmt.language?.uppercase()?.takeIf { it.isNotBlank() } ?: "Track $num"
        val chPart = when (fmt.channelCount) {
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> ""
        }
        val codecPart = fmt.sampleMimeType?.substringAfter('/')?.uppercase() ?: ""
        return listOf(langPart, chPart, codecPart).filter { it.isNotBlank() }.joinToString(" • ")
    }

    private fun refreshStats(player: ExoPlayer) {
        val vf = player.videoFormat
        val af = player.audioFormat
        val settings = VeloxCore.getStore().settings
        val cur = _currentVideo.value
        _playbackStats.value = PlaybackStats(
            videoCodec = vf?.sampleMimeType?.substringAfter('/')?.uppercase() ?: vf?.codecs ?: "—",
            audioCodec = af?.sampleMimeType?.substringAfter('/')?.uppercase() ?: af?.codecs ?: "—",
            resolution = if (vf != null && vf.width > 0 && vf.height > 0) "${vf.width}×${vf.height}" else _playbackStats.value.resolution,
            frameRate = if (vf != null && vf.frameRate > 0f) String.format("%.2f fps", vf.frameRate) else "—",
            bitrate = com.velox.player.util.Formatters.formatBitrate(vf?.bitrate?.takeIf { it > 0 } ?: af?.bitrate ?: 0),
            decoderMode = if (settings.hwAcceleration) "Hardware (MediaCodec)" else "Hybrid / Software",
            containerFormat = cur?.let { VeloxCore.nativeDetectFormat(it.uri.ifBlank { it.title }) } ?: "MEDIA",
            droppedFrames = player.videoDecoderCounters?.droppedBufferCount?.toLong() ?: 0L,
            rustCoreVersion = VeloxCore.engineVersion
        )
    }

    fun saveCurrentResume() {
        val cur = _currentVideo.value ?: return
        val player = exoPlayer ?: return
        if (cur.isStream) return
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: _durationMs.value
        if (dur > 0L) {
            VeloxCore.nativeUpdateResume(cur.uri, player.currentPosition.coerceAtLeast(0L), dur)
            onStoreChanged?.invoke()
        }
    }

    fun releasePlayer() {
        saveCurrentResume()
        mainHandler.removeCallbacks(ticker)
        releaseAudioFx()
        exoPlayer?.release()
        exoPlayer = null
        trackSelector = null
        _isPlaying.value = false
        _audioOnlyMode.value = false
    }
}
