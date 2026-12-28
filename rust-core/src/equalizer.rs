use crate::json_codec::{obj, JsonValue};

pub const MIN_BAND_MB: i32 = -1500;
pub const MAX_BAND_MB: i32 = 1500;
pub const MAX_BOOST_MB: i32 = 1500;

/// 5-band Equalizer presets in millibels (-1500..+1500).
/// Bands correspond roughly to: 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EqualizerState {
    pub enabled: bool,
    pub preset_name: String,
    pub bands_mb: [i32; 5],
    pub audio_boost_mb: i32,
}

impl Default for EqualizerState {
    fn default() -> Self {
        Self {
            enabled: false,
            preset_name: "Flat".into(),
            bands_mb: [0, 0, 0, 0, 0],
            audio_boost_mb: 0,
        }
    }
}

pub fn preset_bands(name: &str) -> Option<(&'static str, [i32; 5])> {
    match name.trim().to_ascii_lowercase().as_str() {
        "flat" => Some(("Flat", [0, 0, 0, 0, 0])),
        "bass boost" | "bass" => Some(("Bass Boost", [750, 500, 100, 0, 0])),
        "treble boost" | "treble" => Some(("Treble Boost", [0, 0, 100, 500, 750])),
        "vocal" | "voice" => Some(("Vocal", [-200, 100, 550, 450, 100])),
        "movie" | "cinema" => Some(("Movie", [450, 200, -100, 250, 400])),
        "night mode" | "night" => Some(("Night Mode", [-300, 100, 400, 300, -250])),
        "rock" => Some(("Rock", [500, 250, -150, 350, 550])),
        "pop" => Some(("Pop", [-150, 300, 450, 200, -100])),
        "electronic" | "edm" => Some(("Electronic", [600, 300, 0, 250, 550])),
        _ => None,
    }
}

pub fn all_presets_json() -> JsonValue {
    let names = [
        "Flat",
        "Bass Boost",
        "Treble Boost",
        "Vocal",
        "Movie",
        "Night Mode",
        "Rock",
        "Pop",
        "Electronic",
    ];
    let items = names
        .iter()
        .filter_map(|n| preset_bands(n))
        .map(|(label, bands)| {
            let mut m = obj();
            m.insert("name".into(), JsonValue::String(label.into()));
            m.insert(
                "bandsMb".into(),
                JsonValue::Array(bands.iter().map(|b| JsonValue::Number(*b as f64)).collect()),
            );
            JsonValue::Object(m)
        })
        .collect();
    JsonValue::Array(items)
}

impl EqualizerState {
    pub fn apply_preset(&mut self, name: &str) -> bool {
        if let Some((canonical, bands)) = preset_bands(name) {
            self.preset_name = canonical.into();
            self.bands_mb = bands;
            self.enabled = canonical != "Flat" || self.audio_boost_mb > 0;
            true
        } else {
            false
        }
    }

    pub fn set_band(&mut self, index: usize, gain_mb: i32) {
        if index < 5 {
            self.bands_mb[index] = gain_mb.clamp(MIN_BAND_MB, MAX_BAND_MB);
            self.preset_name = "Custom".into();
            self.enabled = true;
        }
    }

    pub fn set_boost_mb(&mut self, boost_mb: i32) {
        self.audio_boost_mb = boost_mb.clamp(0, MAX_BOOST_MB);
    }

    pub fn to_json(&self) -> JsonValue {
        let mut m = obj();
        m.insert("enabled".into(), JsonValue::Bool(self.enabled));
        m.insert("presetName".into(), JsonValue::String(self.preset_name.clone()));
        m.insert(
            "bandsMb".into(),
            JsonValue::Array(self.bands_mb.iter().map(|b| JsonValue::Number(*b as f64)).collect()),
        );
        m.insert("audioBoostMb".into(), JsonValue::Number(self.audio_boost_mb as f64));
        JsonValue::Object(m)
    }

    pub fn from_json(v: &JsonValue) -> Self {
        let mut eq = Self::default();
        if let Some(en) = v.get_bool("enabled") {
            eq.enabled = en;
        }
        if let Some(p) = v.get_str("presetName") {
            eq.preset_name = p.to_string();
        }
        if let Some(arr) = v.get("bandsMb").and_then(|x| x.as_array()) {
            for (i, item) in arr.iter().take(5).enumerate() {
                if let Some(val) = item.as_i64() {
                    eq.bands_mb[i] = (val as i32).clamp(MIN_BAND_MB, MAX_BAND_MB);
                }
            }
        }
        if let Some(b) = v.get_i64("audioBoostMb") {
            eq.audio_boost_mb = (b as i32).clamp(0, MAX_BOOST_MB);
        }
        eq
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn clamps_band_and_boost_values() {
        let mut eq = EqualizerState::default();
        assert!(eq.apply_preset("Movie"));
        assert_eq!(eq.preset_name, "Movie");
        eq.set_band(0, 9999);
        assert_eq!(eq.bands_mb[0], MAX_BAND_MB);
        assert_eq!(eq.preset_name, "Custom");
        eq.set_boost_mb(5000);
        assert_eq!(eq.audio_boost_mb, MAX_BOOST_MB);
    }
}
