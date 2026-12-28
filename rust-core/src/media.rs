pub fn detect_container_label(name_or_url: &str) -> &'static str {
    let lower = name_or_url.to_ascii_lowercase();
    let path = lower.split('?').next().unwrap_or(&lower);
    if path.ends_with(".mp4") || path.ends_with(".m4v") {
        "MP4"
    } else if path.ends_with(".mkv") {
        "MKV"
    } else if path.ends_with(".webm") {
        "WebM"
    } else if path.ends_with(".avi") {
        "AVI"
    } else if path.ends_with(".mov") {
        "MOV"
    } else if path.ends_with(".flv") {
        "FLV"
    } else if path.ends_with(".ts") || path.ends_with(".m2ts") {
        "MPEG-TS"
    } else if path.ends_with(".3gp") {
        "3GP"
    } else if path.ends_with(".mp3") {
        "MP3"
    } else if path.ends_with(".flac") {
        "FLAC"
    } else if path.ends_with(".aac") || path.ends_with(".m4a") {
        "AAC"
    } else if path.ends_with(".opus") || path.ends_with(".ogg") {
        "Ogg/Opus"
    } else {
        "MEDIA"
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_local_container_labels() {
        assert_eq!(detect_container_label("movie.mkv"), "MKV");
        assert_eq!(detect_container_label("clip.MP4"), "MP4");
        assert_eq!(detect_container_label("track.flac"), "FLAC");
        assert_eq!(detect_container_label("unknown"), "MEDIA");
    }
}
