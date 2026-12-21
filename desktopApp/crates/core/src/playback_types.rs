//! Shared playback resolution types and codec label formatting.

use std::collections::HashMap;
use std::path::Path;

use serde::Serialize;

#[derive(Debug, Clone, Serialize)]
pub struct PlaybackPing {
    pub url: String,
    pub client: String,
}

#[derive(Debug, Clone, Serialize)]
pub struct PlaybackData {
    pub video_id: String,
    pub stream_url: String,
    pub itag: i64,
    #[serde(skip)]
    pub headers: HashMap<String, String>,
    pub expires_in_seconds: i64,
    pub loudness_db: Option<f64>,
    pub playback_ping: Option<PlaybackPing>,
    pub title: Option<String>,
    pub artists: Option<String>,
    pub duration: Option<String>,
    pub thumbnail: Option<String>,
    pub is_video: Option<bool>,
    pub is_episode: Option<bool>,
    pub live: bool,
    pub stream_client: String,
    #[serde(default)]
    pub from_cache: bool,
    pub codec: Option<String>,
}

pub fn format_codec_label(
    itag: i64,
    mime_type: Option<&str>,
    bitrate: Option<i64>,
    path: Option<&str>,
) -> Option<String> {
    if let Some(m) = mime_type {
        let lower = m.to_ascii_lowercase();
        let name = if lower.contains("opus") {
            "Opus"
        } else if lower.contains("mp4a") || lower.contains("aac") {
            "AAC"
        } else if lower.contains("flac") {
            "FLAC"
        } else if lower.contains("mp3") || lower.contains("mpeg") {
            "MP3"
        } else if lower.contains("vorbis") {
            "Vorbis"
        } else {
            ""
        };
        if !name.is_empty() {
            if let Some(bps) = bitrate.filter(|&b| b > 0) {
                return Some(format!("{name} {}k", (bps + 500) / 1000));
            }
            return Some(name.to_owned());
        }
    }
    match itag {
        774 => return Some("Opus 256k".to_owned()),
        251 => return Some("Opus 160k".to_owned()),
        250 => return Some("Opus 70k".to_owned()),
        249 => return Some("Opus 50k".to_owned()),
        141 => return Some("AAC 256k".to_owned()),
        140 => return Some("AAC 128k".to_owned()),
        139 => return Some("AAC 48k".to_owned()),
        171 => return Some("Vorbis 128k".to_owned()),
        _ => {}
    }
    if let Some(p) = path {
        if let Some(ext) = Path::new(p).extension().and_then(|e| e.to_str()) {
            let ext_up = ext.to_ascii_uppercase();
            if let Some(bps) = bitrate.filter(|&b| b > 0) {
                return Some(format!("{ext_up} {bps}k"));
            }
            return Some(ext_up);
        }
    }
    None
}
