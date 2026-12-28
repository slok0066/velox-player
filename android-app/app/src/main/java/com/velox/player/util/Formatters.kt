package com.velox.player.util

import java.util.Locale

object Formatters {
    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = ms / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (idx == 0) {
            "${bytes} B"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[idx])
        }
    }

    fun formatBitrate(bps: Int): String {
        if (bps <= 0) return "—"
        return when {
            bps >= 1_000_000 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
            bps >= 1_000 -> String.format(Locale.US, "%d kbps", bps / 1_000)
            else -> "$bps bps"
        }
    }

    fun formatSpeed(speed: Float): String {
        val clean = if (speed % 1f == 0f) {
            String.format(Locale.US, "%.1fx", speed)
        } else if ((speed * 10f) % 1f == 0f) {
            String.format(Locale.US, "%.1fx", speed)
        } else {
            String.format(Locale.US, "%.2fx", speed)
        }
        return clean
    }

    fun formatDelayMs(delayMs: Long): String {
        val secs = delayMs / 1000.0
        val sign = if (delayMs > 0) "+" else ""
        return String.format(Locale.US, "%s%.1fs", sign, secs)
    }
}
