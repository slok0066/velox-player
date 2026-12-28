use crate::json_codec::{obj, JsonValue};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SubtitleFormat {
    Srt,
    Vtt,
    Ass,
    Unknown,
}

impl SubtitleFormat {
    pub fn as_str(&self) -> &'static str {
        match self {
            SubtitleFormat::Srt => "srt",
            SubtitleFormat::Vtt => "vtt",
            SubtitleFormat::Ass => "ass",
            SubtitleFormat::Unknown => "unknown",
        }
    }

    pub fn from_hint(filename: &str, content: &str) -> Self {
        let lower = filename.to_ascii_lowercase();
        if lower.ends_with(".vtt") {
            return SubtitleFormat::Vtt;
        }
        if lower.ends_with(".ass") || lower.ends_with(".ssa") {
            return SubtitleFormat::Ass;
        }
        if lower.ends_with(".srt") {
            return SubtitleFormat::Srt;
        }
        let trimmed = content.trim_start_matches('\u{FEFF}').trim_start();
        if trimmed.starts_with("WEBVTT") {
            SubtitleFormat::Vtt
        } else if trimmed.contains("[Script Info]") || trimmed.contains("[Events]") {
            SubtitleFormat::Ass
        } else if trimmed.contains("-->") {
            SubtitleFormat::Srt
        } else {
            SubtitleFormat::Unknown
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct SubtitleCue {
    pub index: usize,
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
}

#[derive(Debug, Clone)]
pub struct SubtitleTrack {
    pub name: String,
    pub format: SubtitleFormat,
    pub cues: Vec<SubtitleCue>,
    pub delay_ms: i64,
}

impl SubtitleTrack {
    pub fn parse(name: &str, raw_content: &str) -> Self {
        let content = raw_content.trim_start_matches('\u{FEFF}');
        let format = SubtitleFormat::from_hint(name, content);
        let mut cues = match format {
            SubtitleFormat::Vtt => parse_vtt(content),
            SubtitleFormat::Ass => parse_ass(content),
            SubtitleFormat::Srt | SubtitleFormat::Unknown => parse_srt(content),
        };
        cues.sort_by_key(|c| (c.start_ms, c.end_ms));
        for (idx, cue) in cues.iter_mut().enumerate() {
            cue.index = idx;
        }
        Self {
            name: name.to_string(),
            format,
            cues,
            delay_ms: 0,
        }
    }

    /// O(log n) lookup for all cues active at `position_ms` adjusted by `delay_ms`.
    /// Supports overlapping cues cleanly (e.g., simultaneous dialogue in ASS/SRT).
    pub fn active_text_at(&self, position_ms: i64) -> Option<String> {
        if self.cues.is_empty() {
            return None;
        }
        let target = position_ms - self.delay_ms;
        // Find first cue whose start_ms > target
        let upper = self.cues.partition_point(|c| c.start_ms <= target);
        if upper == 0 {
            return None;
        }
        // Scan backwards within a generous overlapping window (cues rarely overlap > 32 deep)
        let mut active: Vec<&str> = Vec::new();
        let start_scan = upper.saturating_sub(32);
        for cue in &self.cues[start_scan..upper] {
            if cue.start_ms <= target && target <= cue.end_ms && !cue.text.is_empty() {
                active.push(cue.text.as_str());
            }
        }
        if active.is_empty() {
            None
        } else {
            Some(active.join("\n"))
        }
    }

    pub fn summary_json(&self) -> JsonValue {
        let mut m = obj();
        m.insert("name".into(), JsonValue::String(self.name.clone()));
        m.insert("format".into(), JsonValue::String(self.format.as_str().into()));
        m.insert("cueCount".into(), JsonValue::Number(self.cues.len() as f64));
        m.insert("delayMs".into(), JsonValue::Number(self.delay_ms as f64));
        JsonValue::Object(m)
    }
}

fn normalize_newlines(input: &str) -> String {
    input.replace("\r\n", "\n").replace('\r', "\n")
}

/// Parses timestamps like `00:01:23,456`, `00:01:23.456`, or `01:23.456`.
pub fn parse_timestamp_ms(raw: &str) -> Option<i64> {
    let token = raw.trim().split_whitespace().next()?;
    let (hms, ms_part) = if let Some((l, r)) = token.split_once(',') {
        (l, r)
    } else if let Some((l, r)) = token.split_once('.') {
        (l, r)
    } else {
        (token, "0")
    };

    let ms_digits: String = ms_part.chars().take_while(|c| c.is_ascii_digit()).collect();
    let ms = match ms_digits.len() {
        0 => 0i64,
        1 => ms_digits.parse::<i64>().ok()? * 100,
        2 => ms_digits.parse::<i64>().ok()? * 10,
        _ => ms_digits[..3].parse::<i64>().ok()?,
    };

    let parts: Vec<&str> = hms.split(':').collect();
    let (hours, minutes, seconds) = match parts.as_slice() {
        [m, s] => (0i64, m.parse::<i64>().ok()?, s.parse::<i64>().ok()?),
        [h, m, s] => (
            h.parse::<i64>().ok()?,
            m.parse::<i64>().ok()?,
            s.parse::<i64>().ok()?,
        ),
        _ => return None,
    };

    Some((hours * 3600 + minutes * 60 + seconds) * 1000 + ms)
}

/// Parses ASS timestamps like `0:01:23.45` (centiseconds).
fn parse_ass_timestamp_ms(raw: &str) -> Option<i64> {
    let token = raw.trim();
    let (hms, frac) = token.split_once('.').unwrap_or((token, "0"));
    let parts: Vec<&str> = hms.split(':').collect();
    if parts.len() != 3 {
        return None;
    }
    let h = parts[0].parse::<i64>().ok()?;
    let m = parts[1].parse::<i64>().ok()?;
    let s = parts[2].parse::<i64>().ok()?;
    let frac_digits: String = frac.chars().take_while(|c| c.is_ascii_digit()).collect();
    let ms = match frac_digits.len() {
        0 => 0,
        1 => frac_digits.parse::<i64>().ok()? * 100,
        2 => frac_digits.parse::<i64>().ok()? * 10,
        _ => frac_digits[..3].parse::<i64>().ok()?,
    };
    Some((h * 3600 + m * 60 + s) * 1000 + ms)
}

fn strip_html_tags(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut in_tag = false;
    for ch in input.chars() {
        match ch {
            '<' => in_tag = true,
            '>' => in_tag = false,
            c if !in_tag => out.push(c),
            _ => {}
        }
    }
    out.replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .trim()
        .to_string()
}

fn strip_ass_tags(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut in_brace = false;
    for ch in input.chars() {
        match ch {
            '{' => in_brace = true,
            '}' => in_brace = false,
            c if !in_brace => out.push(c),
            _ => {}
        }
    }
    out.replace("\\N", "\n")
        .replace("\\n", "\n")
        .replace("\\h", " ")
        .trim()
        .to_string()
}

fn parse_srt(content: &str) -> Vec<SubtitleCue> {
    let normalized = normalize_newlines(content);
    let mut cues = Vec::new();

    for block in normalized.split("\n\n") {
        let lines: Vec<&str> = block.lines().map(|l| l.trim()).collect();
        if lines.is_empty() {
            continue;
        }
        let timing_idx = lines.iter().position(|l| l.contains("-->"));
        let Some(t_idx) = timing_idx else { continue };
        let Some((start_s, end_s)) = lines[t_idx].split_once("-->") else {
            continue;
        };
        let (Some(start_ms), Some(end_ms)) = (parse_timestamp_ms(start_s), parse_timestamp_ms(end_s))
        else {
            continue;
        };
        if end_ms < start_ms {
            continue;
        }
        let text_raw = lines[t_idx + 1..].join("\n");
        let text = strip_html_tags(&strip_ass_tags(&text_raw));
        if !text.is_empty() {
            cues.push(SubtitleCue {
                index: cues.len(),
                start_ms,
                end_ms,
                text,
            });
        }
    }
    cues
}

fn parse_vtt(content: &str) -> Vec<SubtitleCue> {
    let normalized = normalize_newlines(content);
    let mut cues = Vec::new();

    for block in normalized.split("\n\n") {
        let trimmed = block.trim();
        if trimmed.is_empty()
            || trimmed.starts_with("WEBVTT")
            || trimmed.starts_with("NOTE")
            || trimmed.starts_with("STYLE")
            || trimmed.starts_with("REGION")
        {
            continue;
        }
        let lines: Vec<&str> = trimmed.lines().map(|l| l.trim()).collect();
        let Some(t_idx) = lines.iter().position(|l| l.contains("-->")) else {
            continue;
        };
        let Some((start_s, end_s)) = lines[t_idx].split_once("-->") else {
            continue;
        };
        let (Some(start_ms), Some(end_ms)) = (parse_timestamp_ms(start_s), parse_timestamp_ms(end_s))
        else {
            continue;
        };
        if end_ms < start_ms {
            continue;
        }
        let text_raw = lines[t_idx + 1..].join("\n");
        let text = strip_html_tags(&text_raw);
        if !text.is_empty() {
            cues.push(SubtitleCue {
                index: cues.len(),
                start_ms,
                end_ms,
                text,
            });
        }
    }
    cues
}

fn parse_ass(content: &str) -> Vec<SubtitleCue> {
    let normalized = normalize_newlines(content);
    let mut in_events = false;
    let mut start_col = 1usize;
    let mut end_col = 2usize;
    let mut text_col = 9usize;
    let mut col_count = 10usize;
    let mut cues = Vec::new();

    for line in normalized.lines() {
        let trimmed = line.trim();
        if trimmed.starts_with('[') && trimmed.ends_with(']') {
            in_events = trimmed.eq_ignore_ascii_case("[Events]");
            continue;
        }
        if !in_events {
            continue;
        }
        if let Some(fmt) = trimmed.strip_prefix("Format:") {
            let cols: Vec<String> = fmt
                .split(',')
                .map(|c| c.trim().to_ascii_lowercase())
                .collect();
            col_count = cols.len();
            if let Some(i) = cols.iter().position(|c| c == "start") {
                start_col = i;
            }
            if let Some(i) = cols.iter().position(|c| c == "end") {
                end_col = i;
            }
            if let Some(i) = cols.iter().position(|c| c == "text") {
                text_col = i;
            }
            continue;
        }
        if let Some(payload) = trimmed.strip_prefix("Dialogue:") {
            let fields: Vec<&str> = payload.splitn(col_count, ',').collect();
            if fields.len() <= text_col || fields.len() <= end_col || fields.len() <= start_col {
                continue;
            }
            let (Some(start_ms), Some(end_ms)) = (
                parse_ass_timestamp_ms(fields[start_col]),
                parse_ass_timestamp_ms(fields[end_col]),
            ) else {
                continue;
            };
            if end_ms < start_ms {
                continue;
            }
            let text = strip_html_tags(&strip_ass_tags(fields[text_col]));
            if !text.is_empty() {
                cues.push(SubtitleCue {
                    index: cues.len(),
                    start_ms,
                    end_ms,
                    text,
                });
            }
        }
    }
    cues
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_srt_and_handles_delay() {
        let srt = "\u{FEFF}1\r\n00:00:01,500 --> 00:00:04,000\r\n<i>Hello</i> <b>Velox</b>!\r\n\r\n2\r\n00:00:05,000 --> 00:00:08,250\r\nSecond line\r\nHere\r\n";
        let mut track = SubtitleTrack::parse("movie.srt", srt);
        assert_eq!(track.format, SubtitleFormat::Srt);
        assert_eq!(track.cues.len(), 2);
        assert_eq!(track.active_text_at(2000).as_deref(), Some("Hello Velox!"));
        assert_eq!(track.active_text_at(4500), None);
        assert_eq!(track.active_text_at(6000).as_deref(), Some("Second line\nHere"));

        track.delay_ms = 1000; // subtitle shifted +1s later
        assert_eq!(track.active_text_at(2000), None);
        assert_eq!(track.active_text_at(2600).as_deref(), Some("Hello Velox!"));
    }

    #[test]
    fn parses_vtt_skipping_notes() {
        let vtt = "WEBVTT\n\nNOTE ignore this\n\n00:10.000 --> 00:14.500 align:start\nWebVTT cue text\n";
        let track = SubtitleTrack::parse("clip.vtt", vtt);
        assert_eq!(track.format, SubtitleFormat::Vtt);
        assert_eq!(track.cues.len(), 1);
        assert_eq!(track.active_text_at(12000).as_deref(), Some("WebVTT cue text"));
    }

    #[test]
    fn parses_ass_stripping_override_tags() {
        let ass = "[Script Info]\nTitle: Demo\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:02.50,0:00:06.00,Default,,0,0,0,,{\\an8\\c&HFFFFFF&}Hello,\\NWorld! With, comma\n";
        let track = SubtitleTrack::parse("anime.ass", ass);
        assert_eq!(track.format, SubtitleFormat::Ass);
        assert_eq!(track.cues.len(), 1);
        assert_eq!(
            track.active_text_at(3000).as_deref(),
            Some("Hello,\nWorld! With, comma")
        );
    }
}
