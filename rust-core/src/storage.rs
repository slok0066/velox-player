use crate::equalizer::EqualizerState;
use crate::json_codec::{obj, parse_json, JsonValue};
use std::collections::BTreeMap;
use std::fs;
use std::path::{Path, PathBuf};

const MAX_HISTORY_ITEMS: usize = 100;

#[derive(Debug, Clone)]
pub struct ResumeEntry {
    pub position_ms: i64,
    pub duration_ms: i64,
    pub updated_at_ms: i64,
}

#[derive(Debug, Clone)]
pub struct HistoryEntry {
    pub uri: String,
    pub title: String,
    pub duration_ms: i64,
    pub last_pos_ms: i64,
    pub played_at_ms: i64,
    pub is_stream: bool,
}

#[derive(Debug, Clone)]
pub struct Playlist {
    pub id: String,
    pub name: String,
    pub items: Vec<String>,
    pub created_at_ms: i64,
}

#[derive(Debug, Clone)]
pub struct Bookmark {
    pub id: String,
    pub position_ms: i64,
    pub label: String,
    pub created_at_ms: i64,
}

#[derive(Debug, Clone)]
pub struct PlayerSettings {
    pub default_speed: f32,
    pub auto_play_next: bool,
    pub resume_playback: bool,
    pub gesture_brightness: bool,
    pub gesture_volume: bool,
    pub gesture_seek: bool,
    pub double_tap_seek_secs: i32,
    pub hold_speed: f32,
    pub hidden_folders: Vec<String>,
    pub vault_pin_hash: String,
    pub subtitle_size_sp: f32,
    pub subtitle_bg_opacity: f32,
    pub subtitle_color_hex: String,
    pub hw_acceleration: bool,
    pub background_audio: bool,
    pub default_aspect: String,
    pub equalizer: EqualizerState,
}

impl Default for PlayerSettings {
    fn default() -> Self {
        Self {
            default_speed: 1.0,
            auto_play_next: true,
            resume_playback: true,
            gesture_brightness: true,
            gesture_volume: true,
            gesture_seek: true,
            double_tap_seek_secs: 10,
            hold_speed: 2.0,
            hidden_folders: Vec::new(),
            vault_pin_hash: String::new(),
            subtitle_size_sp: 18.0,
            subtitle_bg_opacity: 0.6,
            subtitle_color_hex: "#FFFFFF".into(),
            hw_acceleration: true,
            background_audio: true,
            default_aspect: "fit".into(),
            equalizer: EqualizerState::default(),
        }
    }
}

impl PlayerSettings {
    pub fn to_json(&self) -> JsonValue {
        let mut m = obj();
        m.insert("defaultSpeed".into(), JsonValue::Number(self.default_speed as f64));
        m.insert("autoPlayNext".into(), JsonValue::Bool(self.auto_play_next));
        m.insert("resumePlayback".into(), JsonValue::Bool(self.resume_playback));
        m.insert("gestureBrightness".into(), JsonValue::Bool(self.gesture_brightness));
        m.insert("gestureVolume".into(), JsonValue::Bool(self.gesture_volume));
        m.insert("gestureSeek".into(), JsonValue::Bool(self.gesture_seek));
        m.insert(
            "doubleTapSeekSecs".into(),
            JsonValue::Number(self.double_tap_seek_secs as f64),
        );
        m.insert("holdSpeed".into(), JsonValue::Number(self.hold_speed as f64));
        m.insert(
            "hiddenFolders".into(),
            JsonValue::Array(
                self.hidden_folders
                    .iter()
                    .map(|f| JsonValue::String(f.clone()))
                    .collect(),
            ),
        );
        m.insert("vaultPinHash".into(), JsonValue::String(self.vault_pin_hash.clone()));
        m.insert("subtitleSizeSp".into(), JsonValue::Number(self.subtitle_size_sp as f64));
        m.insert(
            "subtitleBgOpacity".into(),
            JsonValue::Number(self.subtitle_bg_opacity as f64),
        );
        m.insert(
            "subtitleColorHex".into(),
            JsonValue::String(self.subtitle_color_hex.clone()),
        );
        m.insert("hwAcceleration".into(), JsonValue::Bool(self.hw_acceleration));
        m.insert("backgroundAudio".into(), JsonValue::Bool(self.background_audio));
        m.insert("defaultAspect".into(), JsonValue::String(self.default_aspect.clone()));
        m.insert("equalizer".into(), self.equalizer.to_json());
        JsonValue::Object(m)
    }

    pub fn from_json(v: &JsonValue) -> Self {
        let mut s = Self::default();
        if let Some(x) = v.get_f64("defaultSpeed") {
            s.default_speed = (x as f32).clamp(0.25, 4.0);
        }
        if let Some(x) = v.get_bool("autoPlayNext") {
            s.auto_play_next = x;
        }
        if let Some(x) = v.get_bool("resumePlayback") {
            s.resume_playback = x;
        }
        if let Some(x) = v.get_bool("gestureBrightness") {
            s.gesture_brightness = x;
        }
        if let Some(x) = v.get_bool("gestureVolume") {
            s.gesture_volume = x;
        }
        if let Some(x) = v.get_bool("gestureSeek") {
            s.gesture_seek = x;
        }
        if let Some(x) = v.get_i64("doubleTapSeekSecs") {
            s.double_tap_seek_secs = (x as i32).clamp(5, 60);
        }
        if let Some(x) = v.get_f64("holdSpeed") {
            s.hold_speed = (x as f32).clamp(1.25, 4.0);
        }
        if let Some(arr) = v.get("hiddenFolders").and_then(|x| x.as_array()) {
            s.hidden_folders = arr
                .iter()
                .filter_map(|i| i.as_str().map(|f| f.to_string()))
                .collect();
        }
        if let Some(x) = v.get_str("vaultPinHash") {
            s.vault_pin_hash = x.to_string();
        }
        if let Some(x) = v.get_f64("subtitleSizeSp") {
            s.subtitle_size_sp = (x as f32).clamp(12.0, 36.0);
        }
        if let Some(x) = v.get_f64("subtitleBgOpacity") {
            s.subtitle_bg_opacity = (x as f32).clamp(0.0, 1.0);
        }
        if let Some(x) = v.get_str("subtitleColorHex") {
            s.subtitle_color_hex = x.to_string();
        }
        if let Some(x) = v.get_bool("hwAcceleration") {
            s.hw_acceleration = x;
        }
        if let Some(x) = v.get_bool("backgroundAudio") {
            s.background_audio = x;
        }
        if let Some(x) = v.get_str("defaultAspect") {
            s.default_aspect = x.to_string();
        }
        if let Some(eq) = v.get("equalizer") {
            s.equalizer = EqualizerState::from_json(eq);
        }
        s
    }
}

#[derive(Debug, Clone, Default)]
pub struct VeloxStore {
    pub file_path: Option<PathBuf>,
    pub resume_positions: BTreeMap<String, ResumeEntry>,
    pub favorites: Vec<String>,
    pub history: Vec<HistoryEntry>,
    pub playlists: Vec<Playlist>,
    pub bookmarks: BTreeMap<String, Vec<Bookmark>>,
    pub settings: PlayerSettings,
}

impl VeloxStore {
    pub fn load_from_dir(dir: &str) -> Self {
        let path = Path::new(dir).join("velox_state.json");
        let mut store = if let Ok(text) = fs::read_to_string(&path) {
            parse_json(&text)
                .map(|v| Self::from_json(&v))
                .unwrap_or_default()
        } else {
            Self::default()
        };
        store.file_path = Some(path);
        store
    }

    pub fn save(&self) -> Result<(), String> {
        let Some(path) = &self.file_path else {
            return Ok(());
        };
        if let Some(parent) = path.parent() {
            fs::create_dir_all(parent).map_err(|e| format!("mkdir failed: {}", e))?;
        }
        let tmp_path = path.with_extension("json.tmp");
        let payload = self.to_json().to_json_string();
        fs::write(&tmp_path, payload).map_err(|e| format!("write failed: {}", e))?;
        fs::rename(&tmp_path, path).map_err(|e| format!("rename failed: {}", e))?;
        Ok(())
    }

    pub fn reset_data(&mut self) {
        self.resume_positions.clear();
        self.favorites.clear();
        self.history.clear();
        self.playlists.clear();
        self.bookmarks.clear();
        self.settings = PlayerSettings::default();
        let _ = self.save();
    }

    pub fn set_resume(&mut self, uri: &str, pos_ms: i64, duration_ms: i64, now_ms: i64) {
        if let Some(valid_pos) =
            crate::engine::PlaybackEngine::compute_resume_position(pos_ms, duration_ms)
        {
            self.resume_positions.insert(
                uri.to_string(),
                ResumeEntry {
                    position_ms: valid_pos,
                    duration_ms,
                    updated_at_ms: now_ms,
                },
            );
        } else if duration_ms > 0 && (pos_ms as f64) / (duration_ms as f64) >= 0.95 {
            self.resume_positions.remove(uri);
        }
    }

    pub fn record_history(
        &mut self,
        uri: &str,
        title: &str,
        duration_ms: i64,
        last_pos_ms: i64,
        now_ms: i64,
        is_stream: bool,
    ) {
        self.history.retain(|h| h.uri != uri);
        self.history.insert(
            0,
            HistoryEntry {
                uri: uri.to_string(),
                title: title.to_string(),
                duration_ms,
                last_pos_ms,
                played_at_ms: now_ms,
                is_stream,
            },
        );
        if self.history.len() > MAX_HISTORY_ITEMS {
            self.history.truncate(MAX_HISTORY_ITEMS);
        }
    }

    pub fn toggle_favorite(&mut self, uri: &str) -> bool {
        if let Some(pos) = self.favorites.iter().position(|u| u == uri) {
            self.favorites.remove(pos);
            false
        } else {
            self.favorites.insert(0, uri.to_string());
            true
        }
    }

    pub fn create_playlist(&mut self, name: &str, now_ms: i64) -> Playlist {
        let id = format!("pl_{}_{}", now_ms, self.playlists.len());
        let pl = Playlist {
            id,
            name: name.trim().to_string(),
            items: Vec::new(),
            created_at_ms: now_ms,
        };
        self.playlists.push(pl.clone());
        pl
    }

    pub fn add_to_playlist(&mut self, playlist_id: &str, uri: &str) -> bool {
        if let Some(pl) = self.playlists.iter_mut().find(|p| p.id == playlist_id) {
            if !pl.items.iter().any(|u| u == uri) {
                pl.items.push(uri.to_string());
            }
            true
        } else {
            false
        }
    }

    pub fn remove_from_playlist(&mut self, playlist_id: &str, uri: &str) -> bool {
        if let Some(pl) = self.playlists.iter_mut().find(|p| p.id == playlist_id) {
            pl.items.retain(|u| u != uri);
            true
        } else {
            false
        }
    }

    pub fn delete_playlist(&mut self, playlist_id: &str) {
        self.playlists.retain(|p| p.id != playlist_id);
    }

    pub fn add_bookmark(&mut self, uri: &str, position_ms: i64, label: &str, now_ms: i64) -> Bookmark {
        let list = self.bookmarks.entry(uri.to_string()).or_default();
        let bm = Bookmark {
            id: format!("bm_{}_{}", now_ms, list.len()),
            position_ms: position_ms.max(0),
            label: label.trim().to_string(),
            created_at_ms: now_ms,
        };
        list.push(bm.clone());
        list.sort_by_key(|b| b.position_ms);
        bm
    }

    pub fn delete_bookmark(&mut self, uri: &str, bookmark_id: &str) {
        if let Some(list) = self.bookmarks.get_mut(uri) {
            list.retain(|b| b.id != bookmark_id);
        }
    }

    pub fn to_json(&self) -> JsonValue {
        let mut root = obj();

        let mut resumes = obj();
        for (k, v) in &self.resume_positions {
            let mut r = obj();
            r.insert("positionMs".into(), JsonValue::Number(v.position_ms as f64));
            r.insert("durationMs".into(), JsonValue::Number(v.duration_ms as f64));
            r.insert("updatedAtMs".into(), JsonValue::Number(v.updated_at_ms as f64));
            resumes.insert(k.clone(), JsonValue::Object(r));
        }
        root.insert("resumePositions".into(), JsonValue::Object(resumes));

        root.insert(
            "favorites".into(),
            JsonValue::Array(
                self.favorites
                    .iter()
                    .map(|u| JsonValue::String(u.clone()))
                    .collect(),
            ),
        );

        root.insert(
            "history".into(),
            JsonValue::Array(
                self.history
                    .iter()
                    .map(|h| {
                        let mut m = obj();
                        m.insert("uri".into(), JsonValue::String(h.uri.clone()));
                        m.insert("title".into(), JsonValue::String(h.title.clone()));
                        m.insert("durationMs".into(), JsonValue::Number(h.duration_ms as f64));
                        m.insert("lastPosMs".into(), JsonValue::Number(h.last_pos_ms as f64));
                        m.insert("playedAtMs".into(), JsonValue::Number(h.played_at_ms as f64));
                        m.insert("isStream".into(), JsonValue::Bool(h.is_stream));
                        JsonValue::Object(m)
                    })
                    .collect(),
            ),
        );

        root.insert(
            "playlists".into(),
            JsonValue::Array(
                self.playlists
                    .iter()
                    .map(|p| {
                        let mut m = obj();
                        m.insert("id".into(), JsonValue::String(p.id.clone()));
                        m.insert("name".into(), JsonValue::String(p.name.clone()));
                        m.insert(
                            "items".into(),
                            JsonValue::Array(
                                p.items.iter().map(|u| JsonValue::String(u.clone())).collect(),
                            ),
                        );
                        m.insert("createdAtMs".into(), JsonValue::Number(p.created_at_ms as f64));
                        JsonValue::Object(m)
                    })
                    .collect(),
            ),
        );

        let mut bm_map = obj();
        for (uri, list) in &self.bookmarks {
            bm_map.insert(
                uri.clone(),
                JsonValue::Array(
                    list.iter()
                        .map(|b| {
                            let mut m = obj();
                            m.insert("id".into(), JsonValue::String(b.id.clone()));
                            m.insert("positionMs".into(), JsonValue::Number(b.position_ms as f64));
                            m.insert("label".into(), JsonValue::String(b.label.clone()));
                            m.insert("createdAtMs".into(), JsonValue::Number(b.created_at_ms as f64));
                            JsonValue::Object(m)
                        })
                        .collect(),
                ),
            );
        }
        root.insert("bookmarks".into(), JsonValue::Object(bm_map));
        root.insert("settings".into(), self.settings.to_json());
        JsonValue::Object(root)
    }

    pub fn from_json(v: &JsonValue) -> Self {
        let mut store = Self::default();
        if let Some(map) = v.get("resumePositions").and_then(|x| x.as_object()) {
            for (k, entry) in map {
                store.resume_positions.insert(
                    k.clone(),
                    ResumeEntry {
                        position_ms: entry.get_i64("positionMs").unwrap_or(0),
                        duration_ms: entry.get_i64("durationMs").unwrap_or(0),
                        updated_at_ms: entry.get_i64("updatedAtMs").unwrap_or(0),
                    },
                );
            }
        }
        if let Some(arr) = v.get("favorites").and_then(|x| x.as_array()) {
            store.favorites = arr
                .iter()
                .filter_map(|i| i.as_str().map(|s| s.to_string()))
                .collect();
        }
        if let Some(arr) = v.get("history").and_then(|x| x.as_array()) {
            store.history = arr
                .iter()
                .filter_map(|h| {
                    Some(HistoryEntry {
                        uri: h.get_str("uri")?.to_string(),
                        title: h.get_str("title").unwrap_or("Video").to_string(),
                        duration_ms: h.get_i64("durationMs").unwrap_or(0),
                        last_pos_ms: h.get_i64("lastPosMs").unwrap_or(0),
                        played_at_ms: h.get_i64("playedAtMs").unwrap_or(0),
                        is_stream: h.get_bool("isStream").unwrap_or(false),
                    })
                })
                .collect();
        }
        if let Some(arr) = v.get("playlists").and_then(|x| x.as_array()) {
            store.playlists = arr
                .iter()
                .filter_map(|p| {
                    Some(Playlist {
                        id: p.get_str("id")?.to_string(),
                        name: p.get_str("name").unwrap_or("Playlist").to_string(),
                        items: p
                            .get("items")
                            .and_then(|x| x.as_array())
                            .map(|items| {
                                items
                                    .iter()
                                    .filter_map(|s| s.as_str().map(|x| x.to_string()))
                                    .collect()
                            })
                            .unwrap_or_default(),
                        created_at_ms: p.get_i64("createdAtMs").unwrap_or(0),
                    })
                })
                .collect();
        }
        if let Some(map) = v.get("bookmarks").and_then(|x| x.as_object()) {
            for (uri, arr_val) in map {
                if let Some(arr) = arr_val.as_array() {
                    let list = arr
                        .iter()
                        .filter_map(|b| {
                            Some(Bookmark {
                                id: b.get_str("id")?.to_string(),
                                position_ms: b.get_i64("positionMs").unwrap_or(0),
                                label: b.get_str("label").unwrap_or("Bookmark").to_string(),
                                created_at_ms: b.get_i64("createdAtMs").unwrap_or(0),
                            })
                        })
                        .collect();
                    store.bookmarks.insert(uri.clone(), list);
                }
            }
        }
        if let Some(s) = v.get("settings") {
            store.settings = PlayerSettings::from_json(s);
        }
        store
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn persists_and_reloads_state() {
        let dir = std::env::temp_dir().join(format!("velox_test_{}", std::process::id()));
        let dir_str = dir.to_string_lossy().to_string();
        let _ = fs::remove_dir_all(&dir);

        let mut store = VeloxStore::load_from_dir(&dir_str);
        assert!(store.toggle_favorite("content://vid/1"));
        store.set_resume("content://vid/1", 25_000, 120_000, 999);
        let pl = store.create_playlist("Favorites Plus", 1000);
        store.add_to_playlist(&pl.id, "content://vid/1");
        store.add_bookmark("content://vid/1", 40_000, "Cool scene", 1001);
        store.save().unwrap();

        let reloaded = VeloxStore::load_from_dir(&dir_str);
        assert_eq!(reloaded.favorites, vec!["content://vid/1"]);
        assert_eq!(reloaded.resume_positions["content://vid/1"].position_ms, 25_000);
        assert_eq!(reloaded.playlists.len(), 1);
        assert_eq!(reloaded.bookmarks["content://vid/1"][0].label, "Cool scene");

        let _ = fs::remove_dir_all(&dir);
    }
}
