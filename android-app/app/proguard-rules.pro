# Keep JNI bridge class and native methods for Rust core libvelox_core.so
-keep class com.velox.player.nativebridge.VeloxCore {
    *;
}
-keepclassmembers class com.velox.player.nativebridge.VeloxCore {
    native <methods>;
}

# Keep Media3 ExoPlayer reflection-loaded Progressive MediaSource factory
-keep class androidx.media3.exoplayer.source.ProgressiveMediaSource$Factory {
    public <init>(...);
}
-keep class androidx.media3.datasource.** { *; }
-dontwarn androidx.media3.**
