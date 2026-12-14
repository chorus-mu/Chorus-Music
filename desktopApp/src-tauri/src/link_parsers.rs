//! Universal playlist/track link detection (mirrors Android's 6 link parsers).

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum UniversalLinkKind {
    Spotify,
    YouTube,
    AppleMusic,
    AmazonMusic,
    SoundCloud,
    JioSaavn,
}

pub fn detect_link_kind(url: &str) -> Option<UniversalLinkKind> {
    let lower = url.trim().to_ascii_lowercase();
    if lower.contains("open.spotify.com/") || lower.contains("play.spotify.com/") || lower.starts_with("spotify:") {
        Some(UniversalLinkKind::Spotify)
    } else if lower.contains("youtube.com/") || lower.contains("music.youtube.com/") || lower.contains("youtu.be/") {
        Some(UniversalLinkKind::YouTube)
    } else if lower.contains("music.apple.com/") {
        Some(UniversalLinkKind::AppleMusic)
    } else if lower.contains("music.amazon.") {
        Some(UniversalLinkKind::AmazonMusic)
    } else if lower.contains("soundcloud.com/") {
        Some(UniversalLinkKind::SoundCloud)
    } else if lower.contains("jiosaavn.com/") {
        Some(UniversalLinkKind::JioSaavn)
    } else {
        None
    }
}

#[tauri::command]
pub fn detect_universal_link(url: String) -> Option<String> {
    detect_link_kind(&url).map(|kind| match kind {
        UniversalLinkKind::Spotify => "spotify".to_string(),
        UniversalLinkKind::YouTube => "youtube".to_string(),
        UniversalLinkKind::AppleMusic => "apple_music".to_string(),
        UniversalLinkKind::AmazonMusic => "amazon_music".to_string(),
        UniversalLinkKind::SoundCloud => "soundcloud".to_string(),
        UniversalLinkKind::JioSaavn => "jiosaavn".to_string(),
    })
}
