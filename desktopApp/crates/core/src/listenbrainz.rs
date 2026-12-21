use serde_json::{Value, json};
pub fn is_valid_token(token: &str) -> bool {
    let t = token.trim();
    t.len() >= 16 && t.chars().all(|c| c.is_ascii_alphanumeric() || c == '-')
}

pub fn build_listen_payload(
    artist: &str,
    track: &str,
    album: Option<&str>,
    duration_ms: Option<u64>,
    listened_at_unix: Option<u64>,
) -> Value {
    let mut track_meta = json!({
        "artist_name": artist,
        "track_name": track,
    });
    if let Some(a) = album.filter(|s| !s.trim().is_empty()) {
        track_meta["release_name"] = json!(a);
    }
    if let Some(ms) = duration_ms {
        track_meta["additional_info"] = json!({ "duration_ms": ms });
    }

    if let Some(ts) = listened_at_unix {
        json!({
            "listen_type": "single",
            "payload": [{
                "listened_at": ts,
                "track_metadata": track_meta,
            }]
        })
    } else {
        json!({
            "listen_type": "playing_now",
            "payload": [{
                "track_metadata": track_meta,
            }]
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn builds_playing_now_and_single_listens() {
        assert!(!is_valid_token("short"));
        assert!(is_valid_token("12345678-1234-1234-1234-1234567890ab"));

        let now = build_listen_payload("HOME", "Resonance", None, Some(212_000), None);
        assert_eq!(now["listen_type"], "playing_now");
        assert_eq!(now["payload"][0]["track_metadata"]["track_name"], "Resonance");

        let single =
            build_listen_payload("HOME", "Resonance", Some("Odyssey"), Some(212_000), Some(999));
        assert_eq!(single["listen_type"], "single");
        assert_eq!(single["payload"][0]["listened_at"], 999);
    }
}
