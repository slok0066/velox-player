# Velox Player

A lightweight, fast, **Rust-powered Android video player** inspired by VLC.

## Architecture

Velox keeps the binary tiny and runtime snappy by pairing a **zero-dependency pure Rust core engine** (`libvelox_core.so`) with Android hardware-accelerated decoding (`MediaCodec` via lean `Media3 ExoPlayer`) and a sleek Jetpack Compose UI:

- **`rust-core/` (`libvelox_core.so`, 365–586 KB stripped per ABI, 0 external crates)**
  - `engine.rs` — Playback state machine: queue & shuffle (splitmix64), repeat modes (`off`/`all`/`one`), speed clamping (`0.25x`–`4.0x`), A-B loop repeat, sleep timer, and smart auto-resume thresholds (`>3s` and `<95%`).
  - `subtitle.rs` — Fast native **SRT**, **WebVTT**, and **ASS/SSA** subtitle parser with tag stripping, delay offset sync, and `O(log n)` binary-search active cue lookup.
  - `media.rs` — Stream URL validator/classifier (`http`, `https`, `hls`/`.m3u8`, `dash`/`.mpd`, `rtsp`, `rtmp`, `udp`), container hint detector, and **M3U / M3U8 playlist parser** (`#EXTINF`, `group-title`, `tvg-logo`).
  - `library.rs` — Multi-token search, folder grouping, and sorting (`Name`, `Date`, `Duration`, `Size`, `Recently Played`).
  - `equalizer.rs` — 5-band Equalizer presets (`Flat`, `Bass Boost`, `Treble Boost`, `Vocal`, `Movie`, `Night Mode`, `Rock`, `Pop`, `Electronic`, `Custom`) + audio boost gain clamping.
  - `storage.rs` — Atomic write-and-rename JSON persistence (`velox_state.json`) for resume positions, history, favorites, custom playlists, saved streams, bookmarks, and settings.
  - `json_codec.rs` — Zero-dependency RFC 8259 JSON parser & serializer.
  - `jni_sys.rs` & `jni_bridge.rs` — Panic-guarded UTF-16 JNI bindings verified against Android NDK r28c `jni.h` (safe for emojis and international subtitle scripts).

- **`android-app/` (Kotlin + Jetpack Compose + Material 3 + Media3)**
  - Local video library (`Videos` & `Folders` tabs, live search, multi-sort, Continue Watching strip, watched progress bars)
  - Zero-dependency `LruCache` video frame thumbnail loader
  - Fullscreen hardware-accelerated player with gestures:
    - Left vertical drag: Brightness HUD
    - Right vertical drag: Volume HUD
    - Horizontal drag: Smooth seek preview HUD
    - Double-tap left/right: configurable jump (`-10s` / `+10s`)
    - Pinch-to-zoom (`1x`–`3x`) & aspect modes (`Fit`, `Fill`, `Crop`, `16:9`, `4:3`)
  - Full VLC-style controls: Lock mode, Speed (`0.25x`–`4.0x`), Audio/Subtitle track switcher + external `.srt`/`.vtt`/`.ass` loader & delay sync, 5-band Equalizer + LoudnessEnhancer Boost, A-B loop repeat, Repeat/Shuffle, Sleep Timer, Screen Rotation toggle, Bookmarks, Picture-in-Picture (PiP), Background Audio (`MediaSessionService`), and live Codec/Stats overlay.
  - Network Streams screen (URL classifier, saved streams, M3U/M3U8 parser)
  - Playlists screen (Custom playlists, Favorites, Playback History)
  - Handles `ACTION_VIEW` intents so you can open videos straight from file managers/browsers.

## Build Instructions

### 1. Run Rust Core Unit Tests
```bash
cd rust-core
cargo test --release
```

### 2. Cross-Compile Rust Core for Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`)
```bash
./scripts/build_rust_android.sh
```
This installs stripped `libvelox_core.so` binaries into `android-app/app/src/main/jniLibs/`.

### 3. Build Android APK
```bash
cd android-app
gradle assembleDebug    # Debug APK
gradle assembleRelease  # R8-shrunk lightweight Release APK
```

### 4. Install on Device
```bash
adb install -r android-app/app/build/outputs/apk/release/app-release.apk
```
