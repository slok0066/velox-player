package com.velox.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.velox.player.data.PlayerSettings
import com.velox.player.nativebridge.VeloxCore
import com.velox.player.ui.theme.VeloxBg
import com.velox.player.ui.theme.VeloxBorder
import com.velox.player.ui.theme.VeloxOrange
import com.velox.player.ui.theme.VeloxRed
import com.velox.player.ui.theme.VeloxSurface
import com.velox.player.ui.theme.VeloxTextPrimary
import com.velox.player.ui.theme.VeloxTextSecondary
import com.velox.player.util.Formatters
import com.velox.player.util.VaultSecurity

@Composable
fun SettingsScreen(
    settings: PlayerSettings,
    onUpdateSettings: (PlayerSettings) -> Unit,
    onClearThumbnails: () -> Unit,
    onResetAllData: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var allFilesGranted by remember { mutableStateOf(VaultSecurity.hasAllFilesAccess()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allFilesGranted = VaultSecurity.hasAllFilesAccess()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VeloxBg)
    ) {
        Text(
            text = "Settings",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = VeloxTextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        )

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SettingsGroupCard(title = "Playback") {
                    ToggleRow("Auto-play next video", "Advance through queue automatically", settings.autoPlayNext) {
                        onUpdateSettings(settings.copy(autoPlayNext = it))
                    }
                    HorizontalDivider(color = VeloxBorder)
                    ToggleRow("Smart auto-resume", "Continue from where you left off", settings.resumePlayback) {
                        onUpdateSettings(settings.copy(resumePlayback = it))
                    }
                    HorizontalDivider(color = VeloxBorder)
                    ToggleRow("Hardware decoding", "Use device MediaCodec for efficiency", settings.hwAcceleration) {
                        onUpdateSettings(settings.copy(hwAcceleration = it))
                    }
                    HorizontalDivider(color = VeloxBorder)
                    ToggleRow("Background audio", "Keep playing audio when minimized", settings.backgroundAudio) {
                        onUpdateSettings(settings.copy(backgroundAudio = it))
                    }
                    HorizontalDivider(color = VeloxBorder)
                    SliderSettingRow(
                        label = "Default playback speed",
                        valueText = Formatters.formatSpeed(settings.defaultSpeed),
                        value = settings.defaultSpeed,
                        valueRange = 0.5f..2.5f
                    ) {
                        onUpdateSettings(settings.copy(defaultSpeed = (it * 20f).toInt() / 20f))
                    }
                }
            }

            item {
                SettingsGroupCard(title = "Gestures") {
                    ToggleRow("Brightness gesture", "Swipe vertically on left side", settings.gestureBrightness) {
                        onUpdateSettings(settings.copy(gestureBrightness = it))
                    }
                    HorizontalDivider(color = VeloxBorder)
                    ToggleRow("Volume gesture", "Swipe vertically on right side", settings.gestureVolume) {
                        onUpdateSettings(settings.copy(gestureVolume = it))
                    }
                    HorizontalDivider(color = VeloxBorder)
                    ToggleRow("Horizontal seek", "Drag left/right to scrub video", settings.gestureSeek) {
                        onUpdateSettings(settings.copy(gestureSeek = it))
                    }
                    HorizontalDivider(color = VeloxBorder)
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Text("Double-tap skip duration", color = VeloxTextPrimary, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(5, 10, 15, 30).forEach { secs ->
                                val selected = settings.doubleTapSeekSecs == secs
                                FilterChip(
                                    selected = selected,
                                    onClick = { onUpdateSettings(settings.copy(doubleTapSeekSecs = secs)) },
                                    label = { Text("${secs}s") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = VeloxOrange,
                                        selectedLabelColor = Color.Black
                                    )
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = VeloxBorder)
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Text("Hold-to-boost speed", color = VeloxTextPrimary, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1.5f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                                val selected = kotlin.math.abs(settings.holdSpeed - spd) < 0.05f
                                FilterChip(
                                    selected = selected,
                                    onClick = { onUpdateSettings(settings.copy(holdSpeed = spd)) },
                                    label = { Text(Formatters.formatSpeed(spd)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = VeloxOrange,
                                        selectedLabelColor = Color.Black
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = "Permissions & Privacy") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("All Files Access (Direct Delete)", color = VeloxTextPrimary, fontSize = 14.sp)
                            Text(
                                if (allFilesGranted) "Granted — delete videos instantly with no popups"
                                else "Turn on once so Android never asks Allow/Deny on delete",
                                color = if (allFilesGranted) VeloxOrange else VeloxTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        OutlinedButton(onClick = { VaultSecurity.openAllFilesAccessSettings(context) }) {
                            Text(if (allFilesGranted) "Manage" else "Allow", color = VeloxOrange, fontSize = 12.sp)
                        }
                    }
                    HorizontalDivider(color = VeloxBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Private Vault", color = VeloxTextPrimary, fontSize = 14.sp)
                            Text(
                                "${settings.hiddenFolders.size} hidden folder${if (settings.hiddenFolders.size == 1) "" else "s"} • " +
                                    if (settings.vaultPinHash.isNotBlank()) "PIN enabled" else "Tap the lock icon in Videos to set PIN",
                                color = VeloxTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = "Subtitles") {
                    SliderSettingRow(
                        label = "Font size",
                        valueText = "${settings.subtitleSizeSp.toInt()} sp",
                        value = settings.subtitleSizeSp,
                        valueRange = 12f..32f
                    ) {
                        onUpdateSettings(settings.copy(subtitleSizeSp = it))
                    }
                    HorizontalDivider(color = VeloxBorder)
                    SliderSettingRow(
                        label = "Background opacity",
                        valueText = "${(settings.subtitleBgOpacity * 100).toInt()}%",
                        value = settings.subtitleBgOpacity,
                        valueRange = 0f..1f
                    ) {
                        onUpdateSettings(settings.copy(subtitleBgOpacity = it))
                    }
                }
            }

            item {
                SettingsGroupCard(title = "Engine & Storage") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Rust Core Engine", color = VeloxTextPrimary, fontSize = 14.sp)
                        Text(VeloxCore.engineVersion, color = VeloxOrange, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Native Deps", color = VeloxTextSecondary, fontSize = 13.sp)
                        Text("Zero external crates", color = VeloxTextSecondary, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onClearThumbnails, modifier = Modifier.weight(1f)) {
                            Text("Clear Thumb Cache", color = VeloxTextPrimary, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onResetAllData,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VeloxRed),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reset All Data", color = VeloxRed, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = VeloxSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title.uppercase(),
                color = VeloxOrange,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = VeloxTextPrimary, fontSize = 14.sp)
            Text(subtitle, color = VeloxTextSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = VeloxOrange
            )
        )
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = VeloxTextPrimary, fontSize = 14.sp)
            Text(valueText, color = VeloxOrange, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(thumbColor = VeloxOrange, activeTrackColor = VeloxOrange)
        )
    }
}
