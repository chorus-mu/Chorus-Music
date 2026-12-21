//! Universal music link detection shared by Tauri and native desktop hosts.

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum UniversalLinkKind {
    Spotify,
    YouTube,
    AppleMusic,
    AmazonMusic,
    SoundCloud,
    JioSaavn,
}

impl UniversalLinkKind {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Spotify => "spotify",
            Self::YouTube => "youtube",
            Self::AppleMusic => "apple_music",
            Self::AmazonMusic => "amazon_music",
            Self::SoundCloud => "soundcloud",
            Self::JioSaavn => "jiosaavn",
        }
    }
}

pub fn detect_link_kind(url: &str) -> Option<UniversalLinkKind> {
    let lower = url.trim().to_ascii_lowercase();
    if lower.contains("open.spotify.com/")
        || lower.contains("play.spotify.com/")
        || lower.starts_with("spotify:")
    {
        Some(UniversalLinkKind::Spotify)
    } else if lower.contains("youtube.com/")
        || lower.contains("music.youtube.com/")
        || lower.contains("youtu.be/")
    {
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

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_supported_services() {
        assert_eq!(detect_link_kind("https://open.spotify.com/track/123"), Some(UniversalLinkKind::Spotify));
        assert_eq!(detect_link_kind("spotify:track:abc"), Some(UniversalLinkKind::Spotify));
        assert_eq!(detect_link_kind("https://music.youtube.com/watch?v=abc"), Some(UniversalLinkKind::YouTube));
        assert_eq!(detect_link_kind("https://youtu.be/abc"), Some(UniversalLinkKind::YouTube));
        assert_eq!(detect_link_kind("https://music.apple.com/us/album/x"), Some(UniversalLinkKind::AppleMusic));
        assert_eq!(detect_link_kind("https://music.amazon.in/albums/x"), Some(UniversalLinkKind::AmazonMusic));
        assert_eq!(detect_link_kind("https://soundcloud.com/a/b"), Some(UniversalLinkKind::SoundCloud));
        assert_eq!(detect_link_kind("https://www.jiosaavn.com/song/x"), Some(UniversalLinkKind::JioSaavn));
        assert_eq!(detect_link_kind("https://example.com"), None);
    }
}
