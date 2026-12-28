package com.velox.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velox.player.data.BookmarkModel
import com.velox.player.data.EqualizerState
import com.velox.player.data.PlaybackStats
import com.velox.player.data.SubtitleSummary
import com.velox.player.data.TrackOption
import com.velox.player.nativebridge.VeloxCore
import com.velox.player.ui.theme.VeloxBorder
import com.velox.player.ui.theme.VeloxOrange
import com.velox.player.ui.theme.VeloxSurfaceHigh
import com.velox.player.ui.theme.VeloxTextPrimary
import com.velox.player.ui.theme.VeloxTextSecondary
import com.velox.player.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 3.0f, 4.0f)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = VeloxSurfaceHigh) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Playback Speed", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VeloxTextPrimary)
                Text(Formatters.formatSpeed(currentSpeed), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VeloxOrange)
            }
            Spacer(Modifier.height(10.dp))
            Slider(
                value = currentSpeed.coerceIn(0.25f, 4.0f),
                onValueChange = onSelectSpeed,
                valueRange = 0.25f..4.0f,
                colors = SliderDefaults.colors(thumbColor = VeloxOrange, activeTrackColor = VeloxOrange)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { p ->
                    val selected = kotlin.math.abs(currentSpeed - p) < 0.03f
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectSpeed(p) },
                        label = { Text(Formatters.formatSpeed(p)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VeloxOrange,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracksSheet(
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    externalSubtitle: SubtitleSummary?,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectEmbeddedSub: (TrackOption?) -> Unit,
    onPickExternalSub: () -> Unit,
    onAdjustSubDelay: (Long) -> Unit,
    onClearExternalSub: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = VeloxSurfaceHigh) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("Audio Tracks", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = VeloxOrange)
            Spacer(Modifier.height(6.dp))
            if (audioTracks.isEmpty()) {
                Text("Default audio track", color = VeloxTextSecondary, fontSize = 13.sp)
            } else {
                audioTracks.forEach { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAudio(t) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t.label, color = VeloxTextPrimary, modifier = Modifier.weight(1f))
                        if (t.isSelected) Icon(Icons.Rounded.Check, null, tint = VeloxOrange)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = VeloxBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Subtitles (SRT / VTT / ASS)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = VeloxOrange)
                OutlinedButton(onClick = onPickExternalSub) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = VeloxOrange)
                    Spacer(Modifier.width(4.dp))
                    Text("Load File", color = VeloxOrange, fontSize = 12.sp)
                }
            }

            if (externalSubtitle != null) {
                Spacer(Modifier.height(8.dp))
                Surface(color = Color(0xFF281D18), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(externalSubtitle.name, color = VeloxTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    "Rust parser • ${externalSubtitle.format.uppercase()} • ${externalSubtitle.cueCount} cues",
                                    color = VeloxOrange,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = onClearExternalSub) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove subtitle", tint = VeloxTextSecondary)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Timing Delay", color = VeloxTextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onAdjustSubDelay(-500L) }) {
                                Icon(Icons.Rounded.Remove, null, tint = VeloxTextPrimary)
                            }
                            Text(
                                Formatters.formatDelayMs(externalSubtitle.delayMs),
                                color = VeloxOrange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            IconButton(onClick = { onAdjustSubDelay(500L) }) {
                                Icon(Icons.Rounded.Add, null, tint = VeloxTextPrimary)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectEmbeddedSub(null) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Off", color = VeloxTextPrimary, modifier = Modifier.weight(1f))
                if (externalSubtitle == null && subtitleTracks.none { it.isSelected }) {
                    Icon(Icons.Rounded.Check, null, tint = VeloxOrange)
                }
            }
            subtitleTracks.forEach { t ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectEmbeddedSub(t) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t.label, color = VeloxTextPrimary, modifier = Modifier.weight(1f))
                    if (externalSubtitle == null && t.isSelected) {
                        Icon(Icons.Rounded.Check, null, tint = VeloxOrange)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    eqState: EqualizerState,
    onApplyPreset: (String) -> Unit,
    onUpdateEq: (EqualizerState) -> Unit,
    onDismiss: () -> Unit
) {
    val freqLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = VeloxSurfaceHigh) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Equalizer & Boost", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VeloxTextPrimary)
                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = { onUpdateEq(eqState.copy(enabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = VeloxOrange)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VeloxCore.eqPresets.forEach { preset ->
                    FilterChip(
                        selected = eqState.presetName.equals(preset.name, ignoreCase = true),
                        onClick = { onApplyPreset(preset.name) },
                        label = { Text(preset.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VeloxOrange,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            freqLabels.forEachIndexed { idx, label ->
                val bandVal = eqState.bandsMb.getOrElse(idx) { 0 }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = VeloxTextSecondary, fontSize = 12.sp, modifier = Modifier.width(56.dp))
                    Slider(
                        value = bandVal.toFloat(),
                        onValueChange = { newVal ->
                            val updated = eqState.bandsMb.toMutableList()
                            while (updated.size < 5) updated.add(0)
                            updated[idx] = newVal.toInt()
                            onUpdateEq(eqState.copy(enabled = true, presetName = "Custom", bandsMb = updated))
                        },
                        valueRange = -1500f..1500f,
                        colors = SliderDefaults.colors(thumbColor = VeloxOrange, activeTrackColor = VeloxOrange),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${if (bandVal > 0) "+" else ""}${bandVal / 100} dB",
                        color = VeloxTextPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.width(46.dp)
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = VeloxBorder)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Boost", color = VeloxOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
                Slider(
                    value = eqState.audioBoostMb.toFloat(),
                    onValueChange = { onUpdateEq(eqState.copy(audioBoostMb = it.toInt())) },
                    valueRange = 0f..1500f,
                    colors = SliderDefaults.colors(thumbColor = VeloxOrange, activeTrackColor = VeloxOrange),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "+${eqState.audioBoostMb / 100} dB",
                    color = VeloxOrange,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(46.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    remainingSecs: Long?,
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min", 90 to "90 min")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = VeloxSurfaceHigh) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Sleep Timer", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VeloxTextPrimary)
            if (remainingSecs != null && remainingSecs > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Active: ${Formatters.formatDuration(remainingSecs * 1000L)} remaining",
                    color = VeloxOrange,
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            options.forEach { (mins, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectMinutes(mins)
                            onDismiss()
                        }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = VeloxTextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksSheet(
    bookmarks: List<BookmarkModel>,
    currentPosMs: Long,
    onAddBookmark: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = VeloxSurfaceHigh) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Bookmarks", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VeloxTextPrimary)
                Button(
                    onClick = onAddBookmark,
                    colors = ButtonDefaults.buttonColors(containerColor = VeloxOrange)
                ) {
                    Icon(Icons.Rounded.Add, null, tint = Color.Black)
                    Spacer(Modifier.width(4.dp))
                    Text("At ${Formatters.formatDuration(currentPosMs)}", color = Color.Black, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (bookmarks.isEmpty()) {
                Text("No bookmarks for this video yet.", color = VeloxTextSecondary, fontSize = 13.sp)
            } else {
                bookmarks.forEach { bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSeekTo(bm.positionMs)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            Formatters.formatDuration(bm.positionMs),
                            color = VeloxOrange,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(68.dp)
                        )
                        Text(bm.label, color = VeloxTextPrimary, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = VeloxTextSecondary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun StatsOverlay(stats: PlaybackStats, modifier: Modifier = Modifier) {
    Surface(
        color = Color(0xCC0D0D12),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text("PLAYBACK INFO", color = VeloxOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            StatLine("Container", stats.containerFormat)
            StatLine("Resolution", stats.resolution)
            StatLine("Video", "${stats.videoCodec} • ${stats.frameRate}")
            StatLine("Audio", stats.audioCodec)
            StatLine("Bitrate", stats.bitrate)
            StatLine("Decoder", stats.decoderMode)
            StatLine("Dropped", stats.droppedFrames.toString())
            StatLine("Engine", stats.rustCoreVersion)
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$label:", color = VeloxTextSecondary, fontSize = 10.sp, modifier = Modifier.width(62.dp))
        Text(value, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreOptionsSheet(
    eqPresetName: String,
    eqActive: Boolean,
    abStartMs: Long?,
    abEndMs: Long?,
    repeatMode: String,
    shuffleEnabled: Boolean,
    sleepRemainingSecs: Long?,
    showStats: Boolean,
    autoRotateEnabled: Boolean,
    audioOnlyMode: Boolean = false,
    onOpenEqualizer: () -> Unit,
    onStepAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onToggleStats: () -> Unit,
    onToggleAutoRotate: () -> Unit,
    onToggleAudioOnly: () -> Unit = {},
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = VeloxSurfaceHigh) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "More Controls",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = VeloxTextPrimary,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onToggleAudioOnly()
                        onDismiss()
                    }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            if (audioOnlyMode) Color(0xFF3A1F14) else Color(0xFF252531),
                            RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Headset,
                        contentDescription = null,
                        tint = if (audioOnlyMode) VeloxOrange else VeloxTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Audio-Only Mode", color = VeloxTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        if (audioOnlyMode) "Active — plays audio with screen off" else "Turn off video to save battery",
                        color = if (audioOnlyMode) VeloxOrange else VeloxTextSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = audioOnlyMode,
                    onCheckedChange = {
                        onToggleAudioOnly()
                        onDismiss()
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = VeloxOrange)
                )
            }

            MoreOptionRow(
                icon = Icons.Rounded.Equalizer,
                title = "Equalizer & Boost",
                subtitle = if (eqActive) "Active: $eqPresetName" else "Off ($eqPresetName)",
                active = eqActive
            ) {
                onDismiss()
                onOpenEqualizer()
            }

            MoreOptionRow(
                icon = Icons.Rounded.Loop,
                title = "A-B Loop",
                subtitle = when {
                    abStartMs != null && abEndMs != null ->
                        "${Formatters.formatDuration(abStartMs)} → ${Formatters.formatDuration(abEndMs)} (tap to clear)"
                    abStartMs != null ->
                        "Start: ${Formatters.formatDuration(abStartMs)} (tap to set end)"
                    else -> "Repeat a section of the video"
                },
                active = abStartMs != null
            ) {
                if (abStartMs != null && abEndMs != null) onClearAbLoop() else onStepAbLoop()
                onDismiss()
            }

            MoreOptionRow(
                icon = if (repeatMode == "one") Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                title = "Repeat Mode",
                subtitle = when (repeatMode) {
                    "one" -> "Repeat current video"
                    "all" -> "Repeat queue"
                    else -> "Off"
                },
                active = repeatMode != "off"
            ) {
                onCycleRepeat()
            }

            MoreOptionRow(
                icon = Icons.Rounded.Shuffle,
                title = "Shuffle Queue",
                subtitle = if (shuffleEnabled) "On" else "Off",
                active = shuffleEnabled
            ) {
                onToggleShuffle()
            }

            MoreOptionRow(
                icon = Icons.Rounded.Bedtime,
                title = "Sleep Timer",
                subtitle = sleepRemainingSecs?.let { "Stops in ${Formatters.formatDuration(it * 1000L)}" } ?: "Off",
                active = sleepRemainingSecs != null
            ) {
                onDismiss()
                onOpenSleepTimer()
            }

            MoreOptionRow(
                icon = Icons.Rounded.Bookmarks,
                title = "Bookmarks",
                subtitle = "Save and jump to timestamps",
                active = false
            ) {
                onDismiss()
                onOpenBookmarks()
            }

            MoreOptionRow(
                icon = Icons.Rounded.Info,
                title = "Playback Info & Stats",
                subtitle = if (showStats) "Overlay visible" else "Codec, resolution, FPS, Rust engine",
                active = showStats
            ) {
                onToggleStats()
                onDismiss()
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = VeloxBorder)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleAutoRotate() }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            if (autoRotateEnabled) Color(0xFF3A1F14) else Color(0xFF252531),
                            RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (autoRotateEnabled) Icons.Rounded.ScreenRotation else Icons.Rounded.ScreenLockRotation,
                        contentDescription = null,
                        tint = if (autoRotateEnabled) VeloxOrange else VeloxTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Gyro Auto-Rotate", color = VeloxTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        if (autoRotateEnabled) "Follows phone tilt automatically" else "Rotation locked",
                        color = VeloxTextSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = autoRotateEnabled,
                    onCheckedChange = { onToggleAutoRotate() },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = VeloxOrange)
                )
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun MoreOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(
                    if (active) Color(0xFF3A1F14) else Color(0xFF252531),
                    RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (active) VeloxOrange else VeloxTextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = VeloxTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = if (active) VeloxOrange else VeloxTextSecondary, fontSize = 11.sp)
        }
    }
}

