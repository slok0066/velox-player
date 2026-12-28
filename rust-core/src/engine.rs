use crate::json_codec::{obj, JsonValue};

pub const MIN_SPEED: f32 = 0.25;
pub const MAX_SPEED: f32 = 4.0;
pub const RESUME_MIN_MS: i64 = 3_000;
pub const RESUME_COMPLETE_RATIO: f64 = 0.95;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum RepeatMode {
    Off,
    One,
    All,
}

impl RepeatMode {
    pub fn as_str(&self) -> &'static str {
        match self {
            RepeatMode::Off => "off",
            RepeatMode::One => "one",
            RepeatMode::All => "all",
        }
    }

    pub fn from_str(s: &str) -> Self {
        match s.to_ascii_lowercase().as_str() {
            "one" => RepeatMode::One,
            "all" => RepeatMode::All,
            _ => RepeatMode::Off,
        }
    }

    pub fn cycle(&self) -> Self {
        match self {
            RepeatMode::Off => RepeatMode::All,
            RepeatMode::All => RepeatMode::One,
            RepeatMode::One => RepeatMode::Off,
        }
    }
}

#[derive(Debug, Clone)]
pub struct PlaybackEngine {
    pub queue: Vec<String>,
    pub order: Vec<usize>,
    pub current_order_pos: usize,
    pub speed: f32,
    pub repeat: RepeatMode,
    pub shuffle: bool,
    pub ab_start_ms: Option<i64>,
    pub ab_end_ms: Option<i64>,
    pub sleep_deadline_epoch_ms: Option<i64>,
}

impl Default for PlaybackEngine {
    fn default() -> Self {
        Self {
            queue: Vec::new(),
            order: Vec::new(),
            current_order_pos: 0,
            speed: 1.0,
            repeat: RepeatMode::Off,
            shuffle: false,
            ab_start_ms: None,
            ab_end_ms: None,
            sleep_deadline_epoch_ms: None,
        }
    }
}

impl PlaybackEngine {
    pub fn set_queue(&mut self, items: Vec<String>, start_index: usize) {
        self.queue = items;
        self.rebuild_order(start_index);
        self.clear_ab_loop();
    }

    pub fn current_uri(&self) -> Option<&str> {
        let q_idx = *self.order.get(self.current_order_pos)?;
        self.queue.get(q_idx).map(|s| s.as_str())
    }

    pub fn set_speed(&mut self, speed: f32) -> f32 {
        let clamped = if speed.is_finite() {
            speed.clamp(MIN_SPEED, MAX_SPEED)
        } else {
            1.0
        };
        // Round to nearest 0.05 for clean UI display
        self.speed = (clamped * 20.0).round() / 20.0;
        self.speed
    }

    pub fn toggle_shuffle(&mut self, seed: u64) -> bool {
        let current_q_idx = self.order.get(self.current_order_pos).copied().unwrap_or(0);
        self.shuffle = !self.shuffle;
        if self.shuffle {
            let mut rest: Vec<usize> = (0..self.queue.len())
                .filter(|&i| i != current_q_idx)
                .collect();
            // Deterministic Fisher-Yates using splitmix64 (zero external rand dep)
            let mut state = seed.wrapping_add(0x9E37_79B9_7F4A_7C15);
            for i in (1..rest.len()).rev() {
                state = state.wrapping_add(0x9E37_79B9_7F4A_7C15);
                let mut z = state;
                z = (z ^ (z >> 30)).wrapping_mul(0xBF58_476D_1CE4_E5B9);
                z = (z ^ (z >> 27)).wrapping_mul(0x94D0_49BB_1331_11EB);
                z ^= z >> 31;
                let j = (z as usize) % (i + 1);
                rest.swap(i, j);
            }
            self.order.clear();
            if !self.queue.is_empty() {
                self.order.push(current_q_idx);
            }
            self.order.extend(rest);
            self.current_order_pos = 0;
        } else {
            self.order = (0..self.queue.len()).collect();
            self.current_order_pos = current_q_idx.min(self.order.len().saturating_sub(1));
        }
        self.shuffle
    }

    fn rebuild_order(&mut self, start_index: usize) {
        self.order = (0..self.queue.len()).collect();
        self.current_order_pos = start_index.min(self.order.len().saturating_sub(1));
        if self.shuffle && self.order.len() > 1 {
            let cur = self.current_order_pos;
            self.shuffle = false;
            self.toggle_shuffle(0x5645_4C4F_585F_4142 ^ (cur as u64));
        }
    }

    pub fn next_uri(&mut self, manual: bool) -> Option<String> {
        if self.queue.is_empty() {
            return None;
        }
        if !manual && self.repeat == RepeatMode::One {
            return self.current_uri().map(|s| s.to_string());
        }
        if self.current_order_pos + 1 < self.order.len() {
            self.current_order_pos += 1;
            self.clear_ab_loop();
            return self.current_uri().map(|s| s.to_string());
        }
        if self.repeat == RepeatMode::All || manual {
            self.current_order_pos = 0;
            self.clear_ab_loop();
            return self.current_uri().map(|s| s.to_string());
        }
        None
    }

    pub fn prev_uri(&mut self) -> Option<String> {
        if self.queue.is_empty() {
            return None;
        }
        if self.current_order_pos > 0 {
            self.current_order_pos -= 1;
        } else if self.repeat == RepeatMode::All {
            self.current_order_pos = self.order.len() - 1;
        } else {
            self.current_order_pos = 0;
        }
        self.clear_ab_loop();
        self.current_uri().map(|s| s.to_string())
    }

    pub fn set_ab_point(&mut self, position_ms: i64) -> (Option<i64>, Option<i64>) {
        let pos = position_ms.max(0);
        match (self.ab_start_ms, self.ab_end_ms) {
            (None, _) => {
                self.ab_start_ms = Some(pos);
                self.ab_end_ms = None;
            }
            (Some(a), None) => {
                if pos > a + 500 {
                    self.ab_end_ms = Some(pos);
                } else {
                    self.ab_start_ms = Some(pos);
                }
            }
            (Some(_), Some(_)) => {
                self.ab_start_ms = None;
                self.ab_end_ms = None;
            }
        }
        (self.ab_start_ms, self.ab_end_ms)
    }

    pub fn clear_ab_loop(&mut self) {
        self.ab_start_ms = None;
        self.ab_end_ms = None;
    }

    pub fn ab_loop_seek_target(&self, position_ms: i64) -> Option<i64> {
        if let (Some(a), Some(b)) = (self.ab_start_ms, self.ab_end_ms) {
            if b > a && position_ms >= b {
                return Some(a);
            }
        }
        None
    }

    pub fn set_sleep_timer(&mut self, now_epoch_ms: i64, duration_secs: i64) {
        if duration_secs <= 0 {
            self.sleep_deadline_epoch_ms = None;
        } else {
            self.sleep_deadline_epoch_ms = Some(now_epoch_ms + duration_secs * 1000);
        }
    }

    pub fn sleep_remaining_secs(&self, now_epoch_ms: i64) -> Option<i64> {
        self.sleep_deadline_epoch_ms
            .map(|d| ((d - now_epoch_ms).max(0) + 999) / 1000)
    }

    pub fn check_sleep_expired(&mut self, now_epoch_ms: i64) -> bool {
        if let Some(deadline) = self.sleep_deadline_epoch_ms {
            if now_epoch_ms >= deadline {
                self.sleep_deadline_epoch_ms = None;
                return true;
            }
        }
        false
    }

    pub fn compute_resume_position(position_ms: i64, duration_ms: i64) -> Option<i64> {
        if duration_ms <= 0 || position_ms < RESUME_MIN_MS {
            return None;
        }
        let ratio = (position_ms as f64) / (duration_ms as f64);
        if ratio >= RESUME_COMPLETE_RATIO {
            None
        } else {
            Some(position_ms)
        }
    }

    pub fn to_json(&self, now_epoch_ms: i64) -> JsonValue {
        let mut m = obj();
        m.insert("speed".into(), JsonValue::Number(self.speed as f64));
        m.insert("repeatMode".into(), JsonValue::String(self.repeat.as_str().into()));
        m.insert("shuffle".into(), JsonValue::Bool(self.shuffle));
        m.insert(
            "abStartMs".into(),
            self.ab_start_ms
                .map(|x| JsonValue::Number(x as f64))
                .unwrap_or(JsonValue::Null),
        );
        m.insert(
            "abEndMs".into(),
            self.ab_end_ms
                .map(|x| JsonValue::Number(x as f64))
                .unwrap_or(JsonValue::Null),
        );
        m.insert(
            "sleepRemainingSecs".into(),
            self.sleep_remaining_secs(now_epoch_ms)
                .map(|x| JsonValue::Number(x as f64))
                .unwrap_or(JsonValue::Null),
        );
        m.insert("queueSize".into(), JsonValue::Number(self.queue.len() as f64));
        m.insert("queueIndex".into(), JsonValue::Number(self.current_order_pos as f64));
        if let Some(uri) = self.current_uri() {
            m.insert("currentUri".into(), JsonValue::String(uri.to_string()));
        }
        JsonValue::Object(m)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn handles_ab_loop_cycle() {
        let mut e = PlaybackEngine::default();
        assert_eq!(e.set_ab_point(10_000), (Some(10_000), None));
        assert_eq!(e.set_ab_point(25_000), (Some(10_000), Some(25_000)));
        assert_eq!(e.ab_loop_seek_target(24_000), None);
        assert_eq!(e.ab_loop_seek_target(25_000), Some(10_000));
        assert_eq!(e.set_ab_point(30_000), (None, None));
    }

    #[test]
    fn handles_smart_resume_thresholds() {
        assert_eq!(PlaybackEngine::compute_resume_position(1_500, 100_000), None);
        assert_eq!(
            PlaybackEngine::compute_resume_position(45_000, 100_000),
            Some(45_000)
        );
        assert_eq!(PlaybackEngine::compute_resume_position(96_000, 100_000), None);
    }

    #[test]
    fn handles_queue_repeat_and_shuffle() {
        let mut e = PlaybackEngine::default();
        e.set_queue(vec!["a".into(), "b".into(), "c".into()], 0);
        e.repeat = RepeatMode::All;
        assert_eq!(e.next_uri(false).as_deref(), Some("b"));
        assert_eq!(e.next_uri(false).as_deref(), Some("c"));
        assert_eq!(e.next_uri(false).as_deref(), Some("a"));
        assert!(e.toggle_shuffle(12345));
        assert_eq!(e.current_uri(), Some("a"));
        assert_eq!(e.order.len(), 3);
    }
}
