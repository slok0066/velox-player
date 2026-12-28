package com.velox.player.data

data class VideoItem(
    val uri: String,
    val title: String,
    val folder: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = "video/*",
    val lastPlayedMs: Long = 0L,
    val resumeMs: Long = 0L,
    val isStream: Boolean = false
) {
    val progressFraction: Float
        get() = if (durationMs > 0 && resumeMs > 0) {
            (resumeMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val resolutionLabel: String
        get() = when {
            height >= 2160 -> "4K"
            height >= 1440 -> "2K"
            height >= 1080 -> "1080p"
            height >= 720 -> "720p"
            height >= 480 -> "480p"
            height > 0 -> "${height}p"
            else -> ""
        }
}

data class FolderGroup(
    val name: String,
    val videoCount: Int,
    val totalDurationMs: Long,
    val totalSizeBytes: Long
)

data class ResumeEntry(
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long
)

data class HistoryEntry(
    val uri: String,
    val title: String,
    val durationMs: Long,
    val lastPosMs: Long,
    val playedAtMs: Long,
    val isStream: Boolean
)

data class PlaylistModel(
    val id: String,
    val name: String,
    val items: List<String>,
    val createdAtMs: Long
)

data class BookmarkModel(
    val id: String,
    val positionMs: Long,
    val label: String,
    val createdAtMs: Long
)

data class EqPreset(
    val name: String,
    val bandsMb: List<Int>
)

data class EqualizerState(
    val enabled: Boolean = false,
    val presetName: String = "Flat",
    val bandsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val audioBoostMb: Int = 0
)

data class PlayerSettings(
    val defaultSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val resumePlayback: Boolean = true,
    val gestureBrightness: Boolean = true,
    val gestureVolume: Boolean = true,
    val gestureSeek: Boolean = true,
    val doubleTapSeekSecs: Int = 10,
    val holdSpeed: Float = 2.0f,
    val hiddenFolders: List<String> = emptyList(),
    val vaultPinHash: String = "",
    val subtitleSizeSp: Float = 18f,
    val subtitleBgOpacity: Float = 0.6f,
    val subtitleColorHex: String = "#FFFFFF",
    val hwAcceleration: Boolean = true,
    val backgroundAudio: Boolean = true,
    val defaultAspect: String = "fit",
    val equalizer: EqualizerState = EqualizerState()
)

data class VeloxStoreSnapshot(
    val resumePositions: Map<String, ResumeEntry> = emptyMap(),
    val favorites: List<String> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val playlists: List<PlaylistModel> = emptyList(),
    val bookmarks: Map<String, List<BookmarkModel>> = emptyMap(),
    val settings: PlayerSettings = PlayerSettings()
)

data class EngineSnapshot(
    val speed: Float = 1.0f,
    val repeatMode: String = "off",
    val shuffle: Boolean = false,
    val abStartMs: Long? = null,
    val abEndMs: Long? = null,
    val sleepRemainingSecs: Long? = null,
    val queueSize: Int = 0,
    val queueIndex: Int = 0
)

data class SubtitleSummary(
    val name: String,
    val format: String,
    val cueCount: Int,
    val delayMs: Long
)

data class LibraryQueryResult(
    val videos: List<VideoItem>,
    val folders: List<FolderGroup>
)

data class TrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val isSelected: Boolean,
    val codec: String = ""
)

data class PlaybackStats(
    val videoCodec: String = "—",
    val audioCodec: String = "—",
    val resolution: String = "—",
    val frameRate: String = "—",
    val bitrate: String = "—",
    val decoderMode: String = "Hardware",
    val containerFormat: String = "MEDIA",
    val droppedFrames: Long = 0L,
    val rustCoreVersion: String = "1.0.0-rust"
)

enum class AspectMode(val id: String, val label: String) {
    FIT("fit", "Fit"),
    FILL("fill", "Fill"),
    ZOOM("zoom", "Crop"),
    RATIO_16_9("16:9", "16:9"),
    RATIO_4_3("4:3", "4:3");

    fun next(): AspectMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromId(id: String): AspectMode = entries.firstOrNull { it.id == id } ?: FIT
    }
}

enum class SortField(val id: String, val label: String) {
    TITLE("title", "Name"),
    DATE("date", "Date Added"),
    DURATION("duration", "Duration"),
    SIZE("size", "File Size"),
    RECENT("last_played", "Recently Played")
}
