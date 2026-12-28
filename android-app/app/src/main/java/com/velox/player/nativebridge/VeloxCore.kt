package com.velox.player.nativebridge

import com.velox.player.data.BookmarkModel
import com.velox.player.data.EngineSnapshot
import com.velox.player.data.EqPreset
import com.velox.player.data.EqualizerState
import com.velox.player.data.FolderGroup
import com.velox.player.data.HistoryEntry
import com.velox.player.data.LibraryQueryResult
import com.velox.player.data.PlayerSettings
import com.velox.player.data.PlaylistModel
import com.velox.player.data.ResumeEntry
import com.velox.player.data.SubtitleSummary
import com.velox.player.data.VeloxStoreSnapshot
import com.velox.player.data.VideoItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Kotlin JNI bridge to the zero-dependency Rust core engine (`libvelox_core.so`).
 * All state mutations, subtitle parsing/sync, library indexing/sorting,
 * A-B loop, shuffle/repeat queues, and atomic persistence execute natively in Rust.
 */
object VeloxCore {
    init {
        System.loadLibrary("velox_core")
    }

    @JvmStatic external fun nativeInit(storageDir: String): String
    @JvmStatic external fun nativeGetVersion(): String
    @JvmStatic external fun nativeGetState(): String
    @JvmStatic external fun nativeUpdateResume(uri: String, positionMs: Long, durationMs: Long): String
    @JvmStatic external fun nativeRecordHistory(uri: String, title: String, durationMs: Long, lastPosMs: Long, isStream: Boolean): String
    @JvmStatic external fun nativeToggleFavorite(uri: String): Boolean
    @JvmStatic external fun nativeSaveSettings(settingsJson: String): String
    @JvmStatic external fun nativeLoadSubtitle(name: String, content: String): String
    @JvmStatic external fun nativeClearSubtitle()
    @JvmStatic external fun nativeSetSubtitleDelay(delayMs: Long): Long
    @JvmStatic external fun nativeGetSubtitleCue(positionMs: Long): String
    @JvmStatic external fun nativeSetQueue(urisJson: String, startIndex: Int): String
    @JvmStatic external fun nativeNextInQueue(manual: Boolean): String
    @JvmStatic external fun nativePrevInQueue(): String
    @JvmStatic external fun nativeSetSpeed(speed: Float): Float
    @JvmStatic external fun nativeCycleRepeat(): String
    @JvmStatic external fun nativeToggleShuffle(): Boolean
    @JvmStatic external fun nativeStepAbLoop(positionMs: Long): String
    @JvmStatic external fun nativeClearAbLoop()
    @JvmStatic external fun nativeCheckAbSeek(positionMs: Long): Long
    @JvmStatic external fun nativeSetSleepTimer(durationSecs: Long): String
    @JvmStatic external fun nativePollSleepTimer(): String
    @JvmStatic external fun nativeQueryLibrary(videosJson: String, query: String, folder: String, sortBy: String, ascending: Boolean): String
    @JvmStatic external fun nativeCreatePlaylist(name: String): String
    @JvmStatic external fun nativeAddToPlaylist(playlistId: String, uri: String): String
    @JvmStatic external fun nativeRemoveFromPlaylist(playlistId: String, uri: String): String
    @JvmStatic external fun nativeDeletePlaylist(playlistId: String): String
    @JvmStatic external fun nativeAddBookmark(uri: String, positionMs: Long, label: String): String
    @JvmStatic external fun nativeDeleteBookmark(uri: String, bookmarkId: String): String
    @JvmStatic external fun nativeApplyEqPreset(presetName: String): String
    @JvmStatic external fun nativeUpdateEq(eqJson: String): String
    @JvmStatic external fun nativeDetectFormat(nameOrUrl: String): String
    @JvmStatic external fun nativeResetAllData(): String

    var engineVersion: String = "1.0.0-rust"
        private set

    var eqPresets: List<EqPreset> = emptyList()
        private set

    fun initialize(storageDir: String): VeloxStoreSnapshot {
        val root = JSONObject(nativeInit(storageDir))
        engineVersion = root.optString("engineVersion", "1.0.0-rust")
        eqPresets = parseEqPresets(root.optJSONArray("eqPresets"))
        return parseStore(root.optJSONObject("state") ?: JSONObject())
    }

    fun getStore(): VeloxStoreSnapshot {
        val root = JSONObject(nativeGetState())
        return parseStore(root.optJSONObject("store") ?: JSONObject())
    }

    fun getEngineState(): EngineSnapshot {
        val root = JSONObject(nativeGetState())
        return parseEngine(root.optJSONObject("engine") ?: JSONObject())
    }

    fun queryLibrary(
        videos: List<VideoItem>,
        query: String,
        folder: String,
        sortBy: String,
        ascending: Boolean
    ): LibraryQueryResult {
        val arr = JSONArray()
        for (v in videos) {
            arr.put(JSONObject().apply {
                put("uri", v.uri)
                put("title", v.title)
                put("folder", v.folder)
                put("durationMs", v.durationMs)
                put("sizeBytes", v.sizeBytes)
                put("dateAddedSec", v.dateAddedSec)
                put("width", v.width)
                put("height", v.height)
                put("lastPlayedMs", v.lastPlayedMs)
                put("resumeMs", v.resumeMs)
            })
        }
        val res = JSONObject(nativeQueryLibrary(arr.toString(), query, folder, sortBy, ascending))
        val outVideos = mutableListOf<VideoItem>()
        val vArr = res.optJSONArray("videos") ?: JSONArray()
        val mimeLookup = videos.associateBy { it.uri }
        for (i in 0 until vArr.length()) {
            val o = vArr.getJSONObject(i)
            val uri = o.getString("uri")
            outVideos += VideoItem(
                uri = uri,
                title = o.optString("title", "Video"),
                folder = o.optString("folder", "Internal"),
                durationMs = o.optLong("durationMs", 0L),
                sizeBytes = o.optLong("sizeBytes", 0L),
                dateAddedSec = o.optLong("dateAddedSec", 0L),
                width = o.optInt("width", 0),
                height = o.optInt("height", 0),
                mimeType = mimeLookup[uri]?.mimeType ?: "video/*",
                lastPlayedMs = o.optLong("lastPlayedMs", 0L),
                resumeMs = o.optLong("resumeMs", 0L)
            )
        }
        val outFolders = mutableListOf<FolderGroup>()
        val fArr = res.optJSONArray("folders") ?: JSONArray()
        for (i in 0 until fArr.length()) {
            val o = fArr.getJSONObject(i)
            outFolders += FolderGroup(
                name = o.optString("name", "Internal"),
                videoCount = o.optInt("videoCount", 0),
                totalDurationMs = o.optLong("totalDurationMs", 0L),
                totalSizeBytes = o.optLong("totalSizeBytes", 0L)
            )
        }
        return LibraryQueryResult(outVideos, outFolders)
    }

    fun setQueue(uris: List<String>, startIndex: Int): EngineSnapshot {
        val arr = JSONArray()
        uris.forEach { arr.put(it) }
        return parseEngine(JSONObject(nativeSetQueue(arr.toString(), startIndex)))
    }

    fun stepAbLoop(positionMs: Long): EngineSnapshot =
        parseEngine(JSONObject(nativeStepAbLoop(positionMs)))

    fun setSleepTimer(durationSecs: Long): EngineSnapshot =
        parseEngine(JSONObject(nativeSetSleepTimer(durationSecs)))

    fun pollSleepTimer(): Pair<Boolean, Long> {
        val o = JSONObject(nativePollSleepTimer())
        return o.optBoolean("expired", false) to o.optLong("remainingSecs", -1L)
    }

    fun loadSubtitle(name: String, content: String): SubtitleSummary {
        val o = JSONObject(nativeLoadSubtitle(name, content))
        return SubtitleSummary(
            name = o.optString("name", name),
            format = o.optString("format", "srt"),
            cueCount = o.optInt("cueCount", 0),
            delayMs = o.optLong("delayMs", 0L)
        )
    }

    fun saveSettings(settings: PlayerSettings): PlayerSettings {
        val json = serializeSettings(settings).toString()
        val res = JSONObject(nativeSaveSettings(json))
        return parseSettings(res)
    }

    fun applyEqPreset(name: String): EqualizerState =
        parseEq(JSONObject(nativeApplyEqPreset(name)))

    fun updateEq(eq: EqualizerState): EqualizerState =
        parseEq(JSONObject(nativeUpdateEq(serializeEq(eq).toString())))

    fun createPlaylist(name: String): VeloxStoreSnapshot =
        parseStore(JSONObject(nativeCreatePlaylist(name)))

    fun addToPlaylist(playlistId: String, uri: String): VeloxStoreSnapshot =
        parseStore(JSONObject(nativeAddToPlaylist(playlistId, uri)))

    fun removeFromPlaylist(playlistId: String, uri: String): VeloxStoreSnapshot =
        parseStore(JSONObject(nativeRemoveFromPlaylist(playlistId, uri)))

    fun deletePlaylist(playlistId: String): VeloxStoreSnapshot =
        parseStore(JSONObject(nativeDeletePlaylist(playlistId)))

    fun addBookmark(uri: String, positionMs: Long, label: String): VeloxStoreSnapshot =
        parseStore(JSONObject(nativeAddBookmark(uri, positionMs, label)))

    fun deleteBookmark(uri: String, bookmarkId: String): VeloxStoreSnapshot =
        parseStore(JSONObject(nativeDeleteBookmark(uri, bookmarkId)))

    fun resetAll(): VeloxStoreSnapshot =
        parseStore(JSONObject(nativeResetAllData()))

    private fun parseStore(o: JSONObject): VeloxStoreSnapshot {
        val resumes = mutableMapOf<String, ResumeEntry>()
        o.optJSONObject("resumePositions")?.let { rObj ->
            val keys = rObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val e = rObj.getJSONObject(k)
                resumes[k] = ResumeEntry(
                    positionMs = e.optLong("positionMs", 0L),
                    durationMs = e.optLong("durationMs", 0L),
                    updatedAtMs = e.optLong("updatedAtMs", 0L)
                )
            }
        }

        val favs = mutableListOf<String>()
        o.optJSONArray("favorites")?.let { arr ->
            for (i in 0 until arr.length()) favs += arr.getString(i)
        }

        val hist = mutableListOf<HistoryEntry>()
        o.optJSONArray("history")?.let { arr ->
            for (i in 0 until arr.length()) {
                val h = arr.getJSONObject(i)
                hist += HistoryEntry(
                    uri = h.optString("uri"),
                    title = h.optString("title", "Video"),
                    durationMs = h.optLong("durationMs", 0L),
                    lastPosMs = h.optLong("lastPosMs", 0L),
                    playedAtMs = h.optLong("playedAtMs", 0L),
                    isStream = h.optBoolean("isStream", false)
                )
            }
        }

        val playlists = mutableListOf<PlaylistModel>()
        o.optJSONArray("playlists")?.let { arr ->
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                val items = mutableListOf<String>()
                p.optJSONArray("items")?.let { itArr ->
                    for (j in 0 until itArr.length()) items += itArr.getString(j)
                }
                playlists += PlaylistModel(
                    id = p.optString("id"),
                    name = p.optString("name", "Playlist"),
                    items = items,
                    createdAtMs = p.optLong("createdAtMs", 0L)
                )
            }
        }

        val bookmarks = mutableMapOf<String, List<BookmarkModel>>()
        o.optJSONObject("bookmarks")?.let { bmObj ->
            val keys = bmObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = bmObj.optJSONArray(k) ?: JSONArray()
                val list = mutableListOf<BookmarkModel>()
                for (i in 0 until arr.length()) {
                    val b = arr.getJSONObject(i)
                    list += BookmarkModel(
                        id = b.optString("id"),
                        positionMs = b.optLong("positionMs", 0L),
                        label = b.optString("label", "Bookmark"),
                        createdAtMs = b.optLong("createdAtMs", 0L)
                    )
                }
                bookmarks[k] = list
            }
        }

        val settings = parseSettings(o.optJSONObject("settings") ?: JSONObject())
        return VeloxStoreSnapshot(resumes, favs, hist, playlists, bookmarks, settings)
    }

    private fun parseEngine(o: JSONObject): EngineSnapshot = EngineSnapshot(
        speed = o.optDouble("speed", 1.0).toFloat(),
        repeatMode = o.optString("repeatMode", "off"),
        shuffle = o.optBoolean("shuffle", false),
        abStartMs = if (o.isNull("abStartMs") || !o.has("abStartMs")) null else o.optLong("abStartMs"),
        abEndMs = if (o.isNull("abEndMs") || !o.has("abEndMs")) null else o.optLong("abEndMs"),
        sleepRemainingSecs = if (o.isNull("sleepRemainingSecs") || !o.has("sleepRemainingSecs")) null else o.optLong("sleepRemainingSecs"),
        queueSize = o.optInt("queueSize", 0),
        queueIndex = o.optInt("queueIndex", 0)
    )

    private fun parseEqPresets(arr: JSONArray?): List<EqPreset> {
        if (arr == null) return emptyList()
        val list = mutableListOf<EqPreset>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val bands = mutableListOf<Int>()
            o.optJSONArray("bandsMb")?.let { bArr ->
                for (j in 0 until bArr.length()) bands += bArr.getInt(j)
            }
            list += EqPreset(o.optString("name"), bands)
        }
        return list
    }

    private fun parseEq(o: JSONObject): EqualizerState {
        val bands = mutableListOf<Int>()
        o.optJSONArray("bandsMb")?.let { bArr ->
            for (i in 0 until bArr.length()) bands += bArr.getInt(i)
        }
        while (bands.size < 5) bands += 0
        return EqualizerState(
            enabled = o.optBoolean("enabled", false),
            presetName = o.optString("presetName", "Flat"),
            bandsMb = bands.take(5),
            audioBoostMb = o.optInt("audioBoostMb", 0)
        )
    }

    private fun serializeEq(eq: EqualizerState): JSONObject = JSONObject().apply {
        put("enabled", eq.enabled)
        put("presetName", eq.presetName)
        put("bandsMb", JSONArray().apply { eq.bandsMb.forEach { put(it) } })
        put("audioBoostMb", eq.audioBoostMb)
    }

    private fun parseSettings(o: JSONObject): PlayerSettings {
        val hidden = mutableListOf<String>()
        o.optJSONArray("hiddenFolders")?.let { arr ->
            for (i in 0 until arr.length()) {
                val f = arr.optString(i)
                if (f.isNotBlank()) hidden += f
            }
        }
        return PlayerSettings(
            defaultSpeed = o.optDouble("defaultSpeed", 1.0).toFloat(),
            autoPlayNext = o.optBoolean("autoPlayNext", true),
            resumePlayback = o.optBoolean("resumePlayback", true),
            gestureBrightness = o.optBoolean("gestureBrightness", true),
            gestureVolume = o.optBoolean("gestureVolume", true),
            gestureSeek = o.optBoolean("gestureSeek", true),
            doubleTapSeekSecs = o.optInt("doubleTapSeekSecs", 10),
            holdSpeed = o.optDouble("holdSpeed", 2.0).toFloat().coerceIn(1.25f, 4.0f),
            hiddenFolders = hidden,
            vaultPinHash = o.optString("vaultPinHash", ""),
            subtitleSizeSp = o.optDouble("subtitleSizeSp", 18.0).toFloat(),
            subtitleBgOpacity = o.optDouble("subtitleBgOpacity", 0.6).toFloat(),
            subtitleColorHex = o.optString("subtitleColorHex", "#FFFFFF"),
            hwAcceleration = o.optBoolean("hwAcceleration", true),
            backgroundAudio = o.optBoolean("backgroundAudio", true),
            defaultAspect = o.optString("defaultAspect", "fit"),
            equalizer = parseEq(o.optJSONObject("equalizer") ?: JSONObject())
        )
    }

    private fun serializeSettings(s: PlayerSettings): JSONObject = JSONObject().apply {
        put("defaultSpeed", s.defaultSpeed.toDouble())
        put("autoPlayNext", s.autoPlayNext)
        put("resumePlayback", s.resumePlayback)
        put("gestureBrightness", s.gestureBrightness)
        put("gestureVolume", s.gestureVolume)
        put("gestureSeek", s.gestureSeek)
        put("doubleTapSeekSecs", s.doubleTapSeekSecs)
        put("holdSpeed", s.holdSpeed.toDouble())
        put("hiddenFolders", JSONArray().apply { s.hiddenFolders.forEach { put(it) } })
        put("vaultPinHash", s.vaultPinHash)
        put("subtitleSizeSp", s.subtitleSizeSp.toDouble())
        put("subtitleBgOpacity", s.subtitleBgOpacity.toDouble())
        put("subtitleColorHex", s.subtitleColorHex)
        put("hwAcceleration", s.hwAcceleration)
        put("backgroundAudio", s.backgroundAudio)
        put("defaultAspect", s.defaultAspect)
        put("equalizer", serializeEq(s.equalizer))
    }
}
