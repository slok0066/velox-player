use crate::engine::{PlaybackEngine, RepeatMode};
use crate::equalizer::{all_presets_json, EqualizerState};
use crate::json_codec::{obj, parse_json, JsonValue};
use crate::library::{filter_and_sort, group_by_folder, LibraryVideo};
use crate::media::detect_container_label;
use crate::storage::{PlayerSettings, VeloxStore};
use crate::subtitle::SubtitleTrack;
use std::sync::{Mutex, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

pub const ENGINE_VERSION: &str = "1.0.0-rust";

pub struct VeloxState {
    pub store: VeloxStore,
    pub engine: PlaybackEngine,
    pub subtitle: Option<SubtitleTrack>,
}

impl Default for VeloxState {
    fn default() -> Self {
        Self {
            store: VeloxStore::default(),
            engine: PlaybackEngine::default(),
            subtitle: None,
        }
    }
}

static STATE: OnceLock<Mutex<VeloxState>> = OnceLock::new();

pub fn global_state() -> &'static Mutex<VeloxState> {
    STATE.get_or_init(|| Mutex::new(VeloxState::default()))
}

pub fn now_epoch_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub fn init_storage(dir: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    let store = VeloxStore::load_from_dir(dir);
    guard.engine.speed = store.settings.default_speed;
    guard.store = store;
    let mut m = obj();
    m.insert("ok".into(), JsonValue::Bool(true));
    m.insert("engineVersion".into(), JsonValue::String(ENGINE_VERSION.into()));
    m.insert("state".into(), guard.store.to_json());
    m.insert("eqPresets".into(), all_presets_json());
    JsonValue::Object(m).to_json_string()
}

pub fn get_full_state_json() -> String {
    let guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    let mut m = obj();
    m.insert("engineVersion".into(), JsonValue::String(ENGINE_VERSION.into()));
    m.insert("store".into(), guard.store.to_json());
    m.insert("engine".into(), guard.engine.to_json(now_epoch_ms()));
    m.insert("eqPresets".into(), all_presets_json());
    if let Some(sub) = &guard.subtitle {
        m.insert("subtitle".into(), sub.summary_json());
    }
    JsonValue::Object(m).to_json_string()
}

pub fn update_resume(uri: &str, pos_ms: i64, duration_ms: i64) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.set_resume(uri, pos_ms, duration_ms, now_epoch_ms());
    let _ = guard.store.save();
    let resume = guard
        .store
        .resume_positions
        .get(uri)
        .map(|r| r.position_ms)
        .unwrap_or(0);
    format!(r#"{{"ok":true,"resumeMs":{}}}"#, resume)
}

pub fn record_history(uri: &str, title: &str, duration_ms: i64, last_pos_ms: i64, is_stream: bool) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard
        .store
        .record_history(uri, title, duration_ms, last_pos_ms, now_epoch_ms(), is_stream);
    let _ = guard.store.save();
    r#"{"ok":true}"#.into()
}

pub fn toggle_favorite(uri: &str) -> bool {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    let added = guard.store.toggle_favorite(uri);
    let _ = guard.store.save();
    added
}

pub fn save_settings_json(settings_json: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    if let Ok(val) = parse_json(settings_json) {
        guard.store.settings = PlayerSettings::from_json(&val);
        guard.engine.speed = guard.store.settings.default_speed;
        let _ = guard.store.save();
        return guard.store.settings.to_json().to_json_string();
    }
    r#"{"error":"invalid settings json"}"#.into()
}

pub fn load_subtitle(name: &str, content: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    let track = SubtitleTrack::parse(name, content);
    let summary = track.summary_json().to_json_string();
    guard.subtitle = Some(track);
    summary
}

pub fn clear_subtitle() {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.subtitle = None;
}

pub fn set_subtitle_delay(delay_ms: i64) -> i64 {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    let clamped = delay_ms.clamp(-60_000, 60_000);
    if let Some(sub) = &mut guard.subtitle {
        sub.delay_ms = clamped;
    }
    clamped
}

pub fn get_subtitle_cue(position_ms: i64) -> String {
    let guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard
        .subtitle
        .as_ref()
        .and_then(|s| s.active_text_at(position_ms))
        .unwrap_or_default()
}

pub fn set_queue_json(uris_json: &str, start_index: i32) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    if let Ok(JsonValue::Array(arr)) = parse_json(uris_json) {
        let uris: Vec<String> = arr
            .iter()
            .filter_map(|v| v.as_str().map(|s| s.to_string()))
            .collect();
        guard.engine.set_queue(uris, start_index.max(0) as usize);
    }
    guard.engine.to_json(now_epoch_ms()).to_json_string()
}

pub fn next_in_queue(manual: bool) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.next_uri(manual).unwrap_or_default()
}

pub fn prev_in_queue() -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.prev_uri().unwrap_or_default()
}

pub fn set_speed(speed: f32) -> f32 {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.set_speed(speed)
}

pub fn cycle_repeat() -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.repeat = guard.engine.repeat.cycle();
    guard.engine.repeat.as_str().to_string()
}

pub fn set_repeat(mode: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.repeat = RepeatMode::from_str(mode);
    guard.engine.repeat.as_str().to_string()
}

pub fn toggle_shuffle() -> bool {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    let seed = now_epoch_ms() as u64;
    guard.engine.toggle_shuffle(seed)
}

pub fn step_ab_loop(position_ms: i64) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.set_ab_point(position_ms);
    guard.engine.to_json(now_epoch_ms()).to_json_string()
}

pub fn clear_ab_loop() {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.clear_ab_loop();
}

pub fn check_ab_seek(position_ms: i64) -> i64 {
    let guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.ab_loop_seek_target(position_ms).unwrap_or(-1)
}

pub fn set_sleep_timer(duration_secs: i64) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.engine.set_sleep_timer(now_epoch_ms(), duration_secs);
    guard.engine.to_json(now_epoch_ms()).to_json_string()
}

pub fn poll_sleep_timer() -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    let now = now_epoch_ms();
    let expired = guard.engine.check_sleep_expired(now);
    let rem = guard.engine.sleep_remaining_secs(now).unwrap_or(-1);
    format!(r#"{{"expired":{},"remainingSecs":{}}}"#, expired, rem)
}

pub fn query_library_json(videos_json: &str, query: &str, folder: &str, sort_by: &str, asc: bool) -> String {
    let Ok(JsonValue::Array(arr)) = parse_json(videos_json) else {
        return r#"{"videos":[],"folders":[]}"#.into();
    };
    let guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    let mut videos: Vec<LibraryVideo> = arr.iter().filter_map(LibraryVideo::from_json).collect();
    for v in &mut videos {
        if let Some(res) = guard.store.resume_positions.get(&v.uri) {
            v.resume_ms = res.position_ms;
            v.last_played_ms = v.last_played_ms.max(res.updated_at_ms);
        }
    }
    let folder_opt = if folder.is_empty() { None } else { Some(folder) };
    let filtered = filter_and_sort(&videos, query, folder_opt, sort_by, asc);
    let folders = group_by_folder(&videos);
    let mut out = obj();
    out.insert(
        "videos".into(),
        JsonValue::Array(filtered.iter().map(|v| v.to_json()).collect()),
    );
    out.insert("folders".into(), folders);
    JsonValue::Object(out).to_json_string()
}

pub fn create_playlist(name: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.create_playlist(name, now_epoch_ms());
    let _ = guard.store.save();
    guard.store.to_json().to_json_string()
}

pub fn add_to_playlist(playlist_id: &str, uri: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.add_to_playlist(playlist_id, uri);
    let _ = guard.store.save();
    guard.store.to_json().to_json_string()
}

pub fn remove_from_playlist(playlist_id: &str, uri: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.remove_from_playlist(playlist_id, uri);
    let _ = guard.store.save();
    guard.store.to_json().to_json_string()
}

pub fn delete_playlist(playlist_id: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.delete_playlist(playlist_id);
    let _ = guard.store.save();
    guard.store.to_json().to_json_string()
}

pub fn add_bookmark(uri: &str, position_ms: i64, label: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.add_bookmark(uri, position_ms, label, now_epoch_ms());
    let _ = guard.store.save();
    guard.store.to_json().to_json_string()
}

pub fn delete_bookmark(uri: &str, bookmark_id: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.delete_bookmark(uri, bookmark_id);
    let _ = guard.store.save();
    guard.store.to_json().to_json_string()
}

pub fn apply_eq_preset(preset_name: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.settings.equalizer.apply_preset(preset_name);
    let _ = guard.store.save();
    guard.store.settings.equalizer.to_json().to_json_string()
}

pub fn update_eq_json(eq_json: &str) -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    if let Ok(val) = parse_json(eq_json) {
        guard.store.settings.equalizer = EqualizerState::from_json(&val);
        let _ = guard.store.save();
    }
    guard.store.settings.equalizer.to_json().to_json_string()
}

pub fn reset_all_data() -> String {
    let mut guard = global_state().lock().unwrap_or_else(|e| e.into_inner());
    guard.store.reset_data();
    guard.engine = PlaybackEngine::default();
    guard.subtitle = None;
    guard.store.to_json().to_json_string()
}

pub fn container_label(name_or_url: &str) -> &'static str {
    detect_container_label(name_or_url)
}

// =========================================================================
// JNI Entry Points for com.velox.player.nativebridge.VeloxCore
// =========================================================================

use crate::jni_sys::{jstring_to_rust, rust_to_jstring, JBoolean, JClass, JFloat, JInt, JLong, JString, JniEnv};
use std::panic::{catch_unwind, AssertUnwindSafe};

macro_rules! jni_guard_str {
    ($env:expr, $body:expr) => {{
        match catch_unwind(AssertUnwindSafe(|| $body)) {
            Ok(s) => unsafe { rust_to_jstring($env, &s) },
            Err(_) => unsafe { rust_to_jstring($env, r#"{"error":"rust_panic"}"#) },
        }
    }};
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeInit(
    env: JniEnv,
    _cls: JClass,
    storage_dir: JString,
) -> JString {
    let dir = jstring_to_rust(env, storage_dir);
    jni_guard_str!(env, init_storage(&dir))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeGetVersion(
    env: JniEnv,
    _cls: JClass,
) -> JString {
    jni_guard_str!(env, ENGINE_VERSION.to_string())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeGetState(
    env: JniEnv,
    _cls: JClass,
) -> JString {
    jni_guard_str!(env, get_full_state_json())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeUpdateResume(
    env: JniEnv,
    _cls: JClass,
    uri: JString,
    position_ms: JLong,
    duration_ms: JLong,
) -> JString {
    let u = jstring_to_rust(env, uri);
    jni_guard_str!(env, update_resume(&u, position_ms, duration_ms))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeRecordHistory(
    env: JniEnv,
    _cls: JClass,
    uri: JString,
    title: JString,
    duration_ms: JLong,
    last_pos_ms: JLong,
    is_stream: JBoolean,
) -> JString {
    let u = jstring_to_rust(env, uri);
    let t = jstring_to_rust(env, title);
    jni_guard_str!(
        env,
        record_history(&u, &t, duration_ms, last_pos_ms, is_stream != 0)
    )
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeToggleFavorite(
    env: JniEnv,
    _cls: JClass,
    uri: JString,
) -> JBoolean {
    let u = jstring_to_rust(env, uri);
    match catch_unwind(AssertUnwindSafe(|| toggle_favorite(&u))) {
        Ok(true) => 1,
        _ => 0,
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeSaveSettings(
    env: JniEnv,
    _cls: JClass,
    settings_json: JString,
) -> JString {
    let json = jstring_to_rust(env, settings_json);
    jni_guard_str!(env, save_settings_json(&json))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeLoadSubtitle(
    env: JniEnv,
    _cls: JClass,
    name: JString,
    content: JString,
) -> JString {
    let n = jstring_to_rust(env, name);
    let c = jstring_to_rust(env, content);
    jni_guard_str!(env, load_subtitle(&n, &c))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeClearSubtitle(
    _env: JniEnv,
    _cls: JClass,
) {
    let _ = catch_unwind(AssertUnwindSafe(clear_subtitle));
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeSetSubtitleDelay(
    _env: JniEnv,
    _cls: JClass,
    delay_ms: JLong,
) -> JLong {
    catch_unwind(AssertUnwindSafe(|| set_subtitle_delay(delay_ms))).unwrap_or(0)
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeGetSubtitleCue(
    env: JniEnv,
    _cls: JClass,
    position_ms: JLong,
) -> JString {
    jni_guard_str!(env, get_subtitle_cue(position_ms))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeSetQueue(
    env: JniEnv,
    _cls: JClass,
    uris_json: JString,
    start_index: JInt,
) -> JString {
    let j = jstring_to_rust(env, uris_json);
    jni_guard_str!(env, set_queue_json(&j, start_index))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeNextInQueue(
    env: JniEnv,
    _cls: JClass,
    manual: JBoolean,
) -> JString {
    jni_guard_str!(env, next_in_queue(manual != 0))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativePrevInQueue(
    env: JniEnv,
    _cls: JClass,
) -> JString {
    jni_guard_str!(env, prev_in_queue())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeSetSpeed(
    _env: JniEnv,
    _cls: JClass,
    speed: JFloat,
) -> JFloat {
    catch_unwind(AssertUnwindSafe(|| set_speed(speed))).unwrap_or(1.0)
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeCycleRepeat(
    env: JniEnv,
    _cls: JClass,
) -> JString {
    jni_guard_str!(env, cycle_repeat())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeToggleShuffle(
    _env: JniEnv,
    _cls: JClass,
) -> JBoolean {
    match catch_unwind(AssertUnwindSafe(toggle_shuffle)) {
        Ok(true) => 1,
        _ => 0,
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeStepAbLoop(
    env: JniEnv,
    _cls: JClass,
    position_ms: JLong,
) -> JString {
    jni_guard_str!(env, step_ab_loop(position_ms))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeClearAbLoop(
    _env: JniEnv,
    _cls: JClass,
) {
    let _ = catch_unwind(AssertUnwindSafe(clear_ab_loop));
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeCheckAbSeek(
    _env: JniEnv,
    _cls: JClass,
    position_ms: JLong,
) -> JLong {
    catch_unwind(AssertUnwindSafe(|| check_ab_seek(position_ms))).unwrap_or(-1)
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeSetSleepTimer(
    env: JniEnv,
    _cls: JClass,
    duration_secs: JLong,
) -> JString {
    jni_guard_str!(env, set_sleep_timer(duration_secs))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativePollSleepTimer(
    env: JniEnv,
    _cls: JClass,
) -> JString {
    jni_guard_str!(env, poll_sleep_timer())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeQueryLibrary(
    env: JniEnv,
    _cls: JClass,
    videos_json: JString,
    query: JString,
    folder: JString,
    sort_by: JString,
    ascending: JBoolean,
) -> JString {
    let v = jstring_to_rust(env, videos_json);
    let q = jstring_to_rust(env, query);
    let f = jstring_to_rust(env, folder);
    let s = jstring_to_rust(env, sort_by);
    jni_guard_str!(env, query_library_json(&v, &q, &f, &s, ascending != 0))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeCreatePlaylist(
    env: JniEnv,
    _cls: JClass,
    name: JString,
) -> JString {
    let n = jstring_to_rust(env, name);
    jni_guard_str!(env, create_playlist(&n))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeAddToPlaylist(
    env: JniEnv,
    _cls: JClass,
    playlist_id: JString,
    uri: JString,
) -> JString {
    let pid = jstring_to_rust(env, playlist_id);
    let u = jstring_to_rust(env, uri);
    jni_guard_str!(env, add_to_playlist(&pid, &u))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeRemoveFromPlaylist(
    env: JniEnv,
    _cls: JClass,
    playlist_id: JString,
    uri: JString,
) -> JString {
    let pid = jstring_to_rust(env, playlist_id);
    let u = jstring_to_rust(env, uri);
    jni_guard_str!(env, remove_from_playlist(&pid, &u))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeDeletePlaylist(
    env: JniEnv,
    _cls: JClass,
    playlist_id: JString,
) -> JString {
    let pid = jstring_to_rust(env, playlist_id);
    jni_guard_str!(env, delete_playlist(&pid))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeAddBookmark(
    env: JniEnv,
    _cls: JClass,
    uri: JString,
    position_ms: JLong,
    label: JString,
) -> JString {
    let u = jstring_to_rust(env, uri);
    let l = jstring_to_rust(env, label);
    jni_guard_str!(env, add_bookmark(&u, position_ms, &l))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeDeleteBookmark(
    env: JniEnv,
    _cls: JClass,
    uri: JString,
    bookmark_id: JString,
) -> JString {
    let u = jstring_to_rust(env, uri);
    let id = jstring_to_rust(env, bookmark_id);
    jni_guard_str!(env, delete_bookmark(&u, &id))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeApplyEqPreset(
    env: JniEnv,
    _cls: JClass,
    preset_name: JString,
) -> JString {
    let p = jstring_to_rust(env, preset_name);
    jni_guard_str!(env, apply_eq_preset(&p))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeUpdateEq(
    env: JniEnv,
    _cls: JClass,
    eq_json: JString,
) -> JString {
    let j = jstring_to_rust(env, eq_json);
    jni_guard_str!(env, update_eq_json(&j))
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeDetectFormat(
    env: JniEnv,
    _cls: JClass,
    name_or_url: JString,
) -> JString {
    let s = jstring_to_rust(env, name_or_url);
    jni_guard_str!(env, container_label(&s).to_string())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_velox_player_nativebridge_VeloxCore_nativeResetAllData(
    env: JniEnv,
    _cls: JClass,
) -> JString {
    jni_guard_str!(env, reset_all_data())
}
