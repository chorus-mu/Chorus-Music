use std::collections::BTreeMap;
pub fn is_scrobble_eligible(duration_secs: f64, played_secs: f64) -> bool {
    if duration_secs < 30.0 || !duration_secs.is_finite() || !played_secs.is_finite() {
        return false;
    }
    let threshold = (duration_secs / 2.0).min(240.0);
    played_secs >= threshold
}

pub fn scrobble_params(
    artist: &str,
    track: &str,
    album: Option<&str>,
    timestamp_unix: u64,
    session_key: &str,
    api_key: &str,
) -> BTreeMap<&'static str, String> {
    let mut map = BTreeMap::new();
    map.insert("method", "track.scrobble".to_owned());
    map.insert("artist", artist.to_owned());
    map.insert("track", track.to_owned());
    if let Some(a) = album.filter(|s| !s.trim().is_empty()) {
        map.insert("album", a.to_owned());
    }
    map.insert("timestamp", timestamp_unix.to_string());
    map.insert("sk", session_key.to_owned());
    map.insert("api_key", api_key.to_owned());
    map
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn eligibility_and_params_match_lastfm_spec() {
        assert!(!is_scrobble_eligible(20.0, 20.0)); // too short
        assert!(!is_scrobble_eligible(180.0, 89.0));
        assert!(is_scrobble_eligible(180.0, 90.0));
        assert!(is_scrobble_eligible(600.0, 240.0)); // capped at 4 minutes

        let p = scrobble_params("New Order", "Blue Monday", Some("Power"), 123, "sk1", "key1");
        assert_eq!(p.get("method").map(String::as_str), Some("track.scrobble"));
        assert_eq!(p.get("album").map(String::as_str), Some("Power"));
    }
}
