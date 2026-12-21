//! Formats the main window title from the current track.
//!
//! Shared between the legacy Tauri adapter and the native desktop shell so both
//! report identical window titles to OS taskbars and Alt-Tab switchers.

use innertube::SongItem;

/// `None` means nothing is current, so the title is the app's own name.
pub fn format_window_title(item: Option<&SongItem>) -> String {
    let Some(item) = item else {
        return "Chorus".to_owned();
    };
    let artists = item.artists.trim();
    if artists.is_empty() {
        item.title.clone()
    } else {
        format!("{} — {artists}", item.title)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn song(title: &str, artists: &str) -> SongItem {
        SongItem {
            title: title.into(),
            artists: artists.into(),
            ..Default::default()
        }
    }

    #[test]
    fn names_the_track_and_its_artists() {
        assert_eq!(
            format_window_title(Some(&song("Blue Monday", "New Order"))),
            "Blue Monday — New Order"
        );
    }

    #[test]
    fn no_artists_leaves_the_track_alone() {
        assert_eq!(format_window_title(Some(&song("Blue Monday", ""))), "Blue Monday");
    }

    #[test]
    fn blank_artists_count_as_none() {
        assert_eq!(format_window_title(Some(&song("Blue Monday", "   "))), "Blue Monday");
    }

    #[test]
    fn nothing_current_is_the_app_name() {
        assert_eq!(format_window_title(None), "Chorus");
    }
}
