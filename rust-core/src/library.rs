use crate::json_codec::{obj, JsonValue};
use std::collections::BTreeMap;

#[derive(Debug, Clone)]
pub struct LibraryVideo {
    pub uri: String,
    pub title: String,
    pub folder: String,
    pub duration_ms: i64,
    pub size_bytes: i64,
    pub date_added_sec: i64,
    pub width: i32,
    pub height: i32,
    pub last_played_ms: i64,
    pub resume_ms: i64,
}

impl LibraryVideo {
    pub fn from_json(v: &JsonValue) -> Option<Self> {
        Some(Self {
            uri: v.get_str("uri")?.to_string(),
            title: v.get_str("title").unwrap_or("Untitled").to_string(),
            folder: v.get_str("folder").unwrap_or("Internal").to_string(),
            duration_ms: v.get_i64("durationMs").unwrap_or(0),
            size_bytes: v.get_i64("sizeBytes").unwrap_or(0),
            date_added_sec: v.get_i64("dateAddedSec").unwrap_or(0),
            width: v.get_i64("width").unwrap_or(0) as i32,
            height: v.get_i64("height").unwrap_or(0) as i32,
            last_played_ms: v.get_i64("lastPlayedMs").unwrap_or(0),
            resume_ms: v.get_i64("resumeMs").unwrap_or(0),
        })
    }

    pub fn to_json(&self) -> JsonValue {
        let mut m = obj();
        m.insert("uri".into(), JsonValue::String(self.uri.clone()));
        m.insert("title".into(), JsonValue::String(self.title.clone()));
        m.insert("folder".into(), JsonValue::String(self.folder.clone()));
        m.insert("durationMs".into(), JsonValue::Number(self.duration_ms as f64));
        m.insert("sizeBytes".into(), JsonValue::Number(self.size_bytes as f64));
        m.insert("dateAddedSec".into(), JsonValue::Number(self.date_added_sec as f64));
        m.insert("width".into(), JsonValue::Number(self.width as f64));
        m.insert("height".into(), JsonValue::Number(self.height as f64));
        m.insert("lastPlayedMs".into(), JsonValue::Number(self.last_played_ms as f64));
        m.insert("resumeMs".into(), JsonValue::Number(self.resume_ms as f64));
        JsonValue::Object(m)
    }
}

pub fn filter_and_sort(
    videos: &[LibraryVideo],
    query: &str,
    folder_filter: Option<&str>,
    sort_by: &str,
    ascending: bool,
) -> Vec<LibraryVideo> {
    let tokens: Vec<String> = query
        .split_whitespace()
        .map(|t| t.to_ascii_lowercase())
        .collect();

    let mut out: Vec<LibraryVideo> = videos
        .iter()
        .filter(|v| {
            if let Some(f) = folder_filter {
                if !f.is_empty() && !v.folder.eq_ignore_ascii_case(f) {
                    return false;
                }
            }
            if tokens.is_empty() {
                return true;
            }
            let hay = format!("{} {}", v.title.to_ascii_lowercase(), v.folder.to_ascii_lowercase());
            tokens.iter().all(|tok| hay.contains(tok.as_str()))
        })
        .cloned()
        .collect();

    out.sort_by(|a, b| {
        let ord = match sort_by.to_ascii_lowercase().as_str() {
            "date" | "date_added" => a.date_added_sec.cmp(&b.date_added_sec),
            "duration" => a.duration_ms.cmp(&b.duration_ms),
            "size" => a.size_bytes.cmp(&b.size_bytes),
            "last_played" | "recent" => a.last_played_ms.cmp(&b.last_played_ms),
            _ => a.title.to_ascii_lowercase().cmp(&b.title.to_ascii_lowercase()),
        };
        if ascending { ord } else { ord.reverse() }
    });

    out
}

pub fn group_by_folder(videos: &[LibraryVideo]) -> JsonValue {
    let mut groups: BTreeMap<String, (usize, i64, i64)> = BTreeMap::new();
    for v in videos {
        let entry = groups.entry(v.folder.clone()).or_insert((0, 0, 0));
        entry.0 += 1;
        entry.1 += v.duration_ms;
        entry.2 += v.size_bytes;
    }
    let items = groups
        .into_iter()
        .map(|(name, (count, total_dur, total_size))| {
            let mut m = obj();
            m.insert("name".into(), JsonValue::String(name));
            m.insert("videoCount".into(), JsonValue::Number(count as f64));
            m.insert("totalDurationMs".into(), JsonValue::Number(total_dur as f64));
            m.insert("totalSizeBytes".into(), JsonValue::Number(total_size as f64));
            JsonValue::Object(m)
        })
        .collect();
    JsonValue::Array(items)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_videos() -> Vec<LibraryVideo> {
        vec![
            LibraryVideo {
                uri: "content://1".into(),
                title: "Nature 4K".into(),
                folder: "Movies".into(),
                duration_ms: 600_000,
                size_bytes: 500,
                date_added_sec: 20,
                width: 3840,
                height: 2160,
                last_played_ms: 100,
                resume_ms: 0,
            },
            LibraryVideo {
                uri: "content://2".into(),
                title: "Alpha Clip".into(),
                folder: "Camera".into(),
                duration_ms: 120_000,
                size_bytes: 200,
                date_added_sec: 50,
                width: 1920,
                height: 1080,
                last_played_ms: 300,
                resume_ms: 0,
            },
        ]
    }

    #[test]
    fn filters_and_sorts_videos() {
        let vids = sample_videos();
        let by_title = filter_and_sort(&vids, "", None, "title", true);
        assert_eq!(by_title[0].title, "Alpha Clip");

        let search = filter_and_sort(&vids, "4k movies", None, "title", true);
        assert_eq!(search.len(), 1);
        assert_eq!(search[0].title, "Nature 4K");

        let folders = group_by_folder(&vids);
        assert_eq!(folders.as_array().unwrap().len(), 2);
    }
}
