//! Shared domain constants and pure helpers used across `chorus-core`.

pub const LOCAL_PLAYLIST_PREFIX: &str = "LOCALPLAYLIST:";
pub const LOCAL_SONG_PREFIX: &str = "LOCAL:";
pub const LOCAL_ALBUM_PREFIX: &str = "LOCALALBUM:";
pub const LOCAL_ARTIST_PREFIX: &str = "LOCALARTIST:";

pub fn is_local_playlist(id: &str) -> bool {
    id.starts_with(LOCAL_PLAYLIST_PREFIX)
}

pub fn is_local_song(video_id: &str) -> bool {
    video_id.starts_with(LOCAL_SONG_PREFIX)
}

pub fn local_song_path(video_id: &str) -> Option<&str> {
    video_id.strip_prefix(LOCAL_SONG_PREFIX)
}

/// Rewrites a Google artwork URL to `512x512` for OS media controls and Discord Rich Presence.
pub fn cover_url(url: &str) -> String {
    use std::sync::OnceLock;
    static WH: OnceLock<regex::Regex> = OnceLock::new();
    static S: OnceLock<regex::Regex> = OnceLock::new();
    let wh = WH.get_or_init(|| regex::Regex::new(r"=w\d+-h\d+").expect("static regex"));
    let s = S.get_or_init(|| regex::Regex::new(r"=s\d+").expect("static regex"));
    if wh.is_match(url) {
        wh.replace(url, "=w512-h512").into_owned()
    } else if s.is_match(url) {
        s.replace(url, "=s512").into_owned()
    } else {
        url.to_owned()
    }
}

pub fn is_youtube_stream(url: &str) -> bool {
    reqwest::Url::parse(url)
        .ok()
        .and_then(|u| {
            u.host_str()
                .map(|h| h.ends_with(".googlevideo.com") || h.ends_with(".c.youtube.com"))
        })
        .unwrap_or(false)
}

pub fn parse_duration_ms(s: Option<&str>) -> i64 {
    let Some(s) = s else { return 0 };
    let parts: Vec<i64> = s.split(':').filter_map(|p| p.trim().parse().ok()).collect();
    let secs = match parts.as_slice() {
        [s] => *s,
        [m, s] => m * 60 + s,
        [h, m, s] => h * 3600 + m * 60 + s,
        _ => 0,
    };
    secs * 1000
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_durations() {
        assert_eq!(parse_duration_ms(None), 0);
        assert_eq!(parse_duration_ms(Some("45")), 45_000);
        assert_eq!(parse_duration_ms(Some("3:15")), 195_000);
        assert_eq!(parse_duration_ms(Some("1:02:03")), 3_723_000);
    }

    #[test]
    fn detects_local_playlist_prefix() {
        assert!(is_local_playlist("LOCALPLAYLIST:abc"));
        assert!(!is_local_playlist("PL123"));
    }
}
