use std::collections::HashMap;

use serde::Deserialize;

/// A bag of identity strings + feature flags. context/02.
#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct YouTubeClient {
    /// Goes in `context.client.clientName` and is the string name.
    pub client_name: String,
    pub client_version: String,
    /// The NUMERIC id → `X-YouTube-Client-Name` header (as a string).
    pub client_id: String,
    pub user_agent: String,

    #[serde(default)]
    pub os_name: Option<String>,
    #[serde(default)]
    pub os_version: Option<String>,
    #[serde(default)]
    pub device_make: Option<String>,
    #[serde(default)]
    pub device_model: Option<String>,
    #[serde(default)]
    pub android_sdk_version: Option<String>,
    #[serde(default)]
    pub build_id: Option<String>,
    #[serde(default)]
    pub cronet_version: Option<String>,
    #[serde(default)]
    pub package_name: Option<String>,
    #[serde(default)]
    pub friendly_name: Option<String>,

    #[serde(default)]
    pub login_supported: bool,
    #[serde(default)]
    pub login_required: bool,
    #[serde(default)]
    pub use_signature_timestamp: bool,
    #[serde(default)]
    pub is_embedded: bool,
    /// Web client: needs PoToken + n-transform (deferred to Phase 2).
    #[serde(default)]
    pub use_web_po_tokens: bool,
}

impl YouTubeClient {
    /// True if this client identity targets YouTube Music (music.youtube.com).
    pub fn is_music(&self) -> bool {
        self.client_name == "WEB_REMIX"
            || self.client_name == "IOS_MUSIC"
            || self.client_name == "ANDROID_MUSIC"
    }

    /// Origin header for this client.
    pub fn origin(&self) -> &'static str {
        if self.is_music() {
            crate::transport::ORIGIN
        } else {
            crate::transport::YOUTUBE_ORIGIN
        }
    }

    /// Referer header for this client.
    pub fn referer(&self) -> &'static str {
        if self.is_music() {
            crate::transport::REFERER
        } else {
            crate::transport::YOUTUBE_REFERER
        }
    }

    /// InnerTube API base URL for this client.
    pub fn base_url(&self) -> &'static str {
        if self.is_music() {
            crate::transport::BASE_URL
        } else {
            crate::transport::YOUTUBE_BASE_URL
        }
    }
}

const BUNDLED: &str = include_str!("../clients.json");

/// The client registry, loaded once at startup. Phase 1 ships four:
/// `WEB_REMIX` (metadata endpoints only — search/next), and the three direct-URL stream
/// clients `VISIONOS`, `ANDROID_VR_1_43_32`, `IOS`.
#[derive(Debug, Clone)]
pub struct Clients(HashMap<String, YouTubeClient>);

impl Clients {
    /// Parse the bundled `clients.json`. Panics only on a corrupt bundled asset (a build bug).
    pub fn bundled() -> Self {
        Clients(serde_json::from_str(BUNDLED).expect("bundled clients.json is valid"))
    }

    /// Parse a caller-supplied override (app data dir). Falls back to bundled on error.
    pub fn from_json(json: &str) -> Result<Self, serde_json::Error> {
        Ok(Clients(serde_json::from_str(json)?))
    }

    /// Look up a client by its registry key (e.g. `"VISIONOS"`, `"ANDROID_VR_1_43_32"`).
    pub fn get(&self, key: &str) -> Option<&YouTubeClient> {
        self.0.get(key)
    }
}

pub const MAIN_CLIENT: &str = "WEB_REMIX";
pub const STREAM_FALLBACK_ORDER: [&str; 3] = ["WEB", "VISIONOS", "TVHTML5_SIMPLY"];
pub const UPLOAD_FALLBACK_ORDER: [&str; 2] = ["TVHTML5", "WEB_CREATOR"];
pub const METADATA_CLIENT: &str = "WEB_REMIX";

pub const LYRICS_TIMED_CLIENT: &str = "IOS_MUSIC";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlayerClientProfile {
    pub client_name: &'static str,
    pub client_version: &'static str,
    pub user_agent: &'static str,
    pub origin: Option<&'static str>,
}

impl PlayerClientProfile {
    const MUSIC_ORIGIN: &'static str = "https://music.youtube.com";
    const YOUTUBE_ORIGIN: &'static str = "https://www.youtube.com";
    const WEB_USER_AGENT: &'static str =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 \
         (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36";

    pub const IOS: Self = Self {
        client_name: "IOS",
        client_version: "21.26.4",
        user_agent: "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
        origin: None,
    };

    pub const IOS_RECENT: Self = Self {
        client_name: "IOS",
        client_version: "21.29.1",
        user_agent: "com.google.ios.youtube/21.29.1 (iPhone16,2; U; CPU iOS 18_5 like Mac OS X;)",
        origin: None,
    };

    pub const ANDROID: Self = Self {
        client_name: "ANDROID",
        client_version: "21.26.364",
        user_agent: "com.google.android.youtube/21.26.364 \
            (Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002; Cronet/132.0.6834.79) gzip",
        origin: None,
    };

    pub const ANDROID_MUSIC: Self = Self {
        client_name: "ANDROID_MUSIC",
        client_version: "8.39.42",
        user_agent: "com.google.android.apps.youtube.music/8.39.42 \
            (Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002) gzip",
        origin: None,
    };

    pub const ANDROID_VR: Self = Self {
        client_name: "ANDROID_VR",
        client_version: "1.65.10",
        user_agent: "com.google.android.apps.youtube.vr.oculus/1.65.10 \
            (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        origin: None,
    };

    pub const ANDROID_VR_LEGACY: Self = Self {
        client_name: "ANDROID_VR",
        client_version: "1.43.32",
        user_agent: "com.google.android.apps.youtube.vr.oculus/1.43.32 \
            (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)",
        origin: None,
    };

    pub const WEB_REMIX: Self = Self {
        client_name: "WEB_REMIX",
        client_version: "1.20260707.12.00",
        user_agent: Self::WEB_USER_AGENT,
        origin: Some(Self::MUSIC_ORIGIN),
    };

    pub const WEB: Self = Self {
        client_name: "WEB",
        client_version: "2.20260708.00.00",
        user_agent: Self::WEB_USER_AGENT,
        origin: Some(Self::YOUTUBE_ORIGIN),
    };

    pub const TVHTML5: Self = Self {
        client_name: "TVHTML5",
        client_version: "7.20260707.07.00",
        user_agent: "Mozilla/5.0(SMART-TV; Linux; Tizen 4.0.0.2) AppleWebkit/605.1.15 \
            (KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15",
        origin: Some(Self::YOUTUBE_ORIGIN),
    };

    pub const VISIONOS: Self = Self {
        client_name: "VISIONOS",
        client_version: "1.02",
        user_agent: "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_0) AppleWebKit/605.1.15 \
            (KHTML, like Gecko) Version/18.0 Safari/605.1.15",
        origin: None,
    };

    /// Parse `c=` and `cver=` from a `googlevideo.com` URL and return the matching client profile.
    pub fn for_stream_url(url: &str) -> Self {
        let query = url.split('?').nth(1).unwrap_or("");
        let mut c: Option<&str> = None;
        let mut cver: Option<&str> = None;
        for pair in query.split('&') {
            if let Some(v) = pair.strip_prefix("c=") {
                c = Some(v);
            } else if let Some(v) = pair.strip_prefix("cver=") {
                cver = Some(v);
            }
        }
        let name = c.unwrap_or("").to_ascii_uppercase();
        match name.as_str() {
            n if n.starts_with("IOS") => {
                if cver == Some(Self::IOS_RECENT.client_version) {
                    Self::IOS_RECENT
                } else {
                    Self::IOS
                }
            }
            "ANDROID_VR" => {
                if cver == Some(Self::ANDROID_VR_LEGACY.client_version) {
                    Self::ANDROID_VR_LEGACY
                } else {
                    Self::ANDROID_VR
                }
            }
            "ANDROID_MUSIC" => Self::ANDROID_MUSIC,
            n if n.starts_with("ANDROID") => Self::ANDROID,
            n if n.starts_with("TVHTML5") => Self::TVHTML5,
            "WEB_REMIX" => Self::WEB_REMIX,
            n if n.starts_with("WEB") || n == "MWEB" => Self::WEB,
            "VISIONOS" => Self::VISIONOS,
            _ => Self::IOS,
        }
    }

    /// Headers the media request must carry for a URL minted by this client.
    pub fn media_headers(&self) -> HashMap<String, String> {
        let mut map = HashMap::new();
        map.insert("User-Agent".to_owned(), self.user_agent.to_owned());
        if let Some(origin) = self.origin {
            map.insert("Origin".to_owned(), origin.to_owned());
            map.insert("Referer".to_owned(), format!("{origin}/"));
        }
        map
    }

    pub fn range_bytes_for(url: &str) -> u64 {
        const RANGE_BYTES: u64 = 1024 * 1024;
        const NARROW_RANGE_BYTES: u64 = 512 * 1024;
        let query = url.split('?').nth(1).unwrap_or("");
        let is_narrow = query.split('&').any(|pair| {
            if let Some(v) = pair.strip_prefix("c=") {
                let up = v.to_ascii_uppercase();
                up == "ANDROID_VR" || up.starts_with("TVHTML5_SIMPLY")
            } else {
                false
            }
        });
        if is_narrow {
            NARROW_RANGE_BYTES
        } else {
            RANGE_BYTES
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn bundled_clients_parse() {
        let clients = Clients::bundled();
        for key in STREAM_FALLBACK_ORDER {
            assert!(clients.get(key).is_some(), "missing stream client {key}");
        }
        for key in UPLOAD_FALLBACK_ORDER {
            assert!(clients.get(key).is_some(), "missing upload client {key}");
            assert!(clients.get(key).unwrap().login_supported, "upload client {key} is anonymous");
        }
        assert!(clients.get(METADATA_CLIENT).is_some());
        assert!(clients.get(LYRICS_TIMED_CLIENT).is_some());
    }

    #[test]
    fn client_numeric_ids_are_strings() {
        let c = Clients::bundled();
        assert_eq!(c.get("WEB_REMIX").unwrap().client_id, "67");
        assert_eq!(c.get("VISIONOS").unwrap().client_id, "101");
        assert_eq!(c.get("ANDROID_VR_1_43_32").unwrap().client_id, "28");
        assert_eq!(c.get("ANDROID_VR_1_65_10").unwrap().client_id, "28");
    }

    #[test]
    fn tvhtml5_simply_asks_for_what_it_needs() {
        let c = Clients::bundled().0.remove("TVHTML5_SIMPLY").expect("TVHTML5_SIMPLY");
        assert_eq!(c.client_id, "75");
        assert!(c.use_signature_timestamp, "no STS means UNPLAYABLE on every video");
        assert!(c.use_web_po_tokens, "no PoToken means UNPLAYABLE on every video");
        assert!(!c.login_supported, "it is the anonymous leg: sending the cookie is not its job");
    }

    /// IOS only serves bounded-Range requests, which mpv never makes — it must never be a
    /// stream client (see STREAM_FALLBACK_ORDER).
    #[test]
    fn ios_is_not_a_stream_client() {
        assert!(!STREAM_FALLBACK_ORDER.contains(&"IOS"));
    }

    #[test]
    fn player_client_profile_matches_query_and_headers() {
        let web_url = "https://rr1.googlevideo.com/videoplayback?c=WEB_REMIX&cver=1.20260707.12.00";
        let web = PlayerClientProfile::for_stream_url(web_url);
        assert_eq!(web.client_name, "WEB_REMIX");
        let wh = web.media_headers();
        assert_eq!(wh.get("Origin").map(String::as_str), Some("https://music.youtube.com"));
        assert_eq!(wh.get("Referer").map(String::as_str), Some("https://music.youtube.com/"));

        let ios_url = "https://rr1.googlevideo.com/videoplayback?c=IOS&cver=21.29.1";
        let ios = PlayerClientProfile::for_stream_url(ios_url);
        assert_eq!(ios.client_name, "IOS");
        assert_eq!(ios.client_version, "21.29.1");
        let ih = ios.media_headers();
        assert!(!ih.contains_key("Origin"));
        assert!(!ih.contains_key("Referer"));
    }

    #[test]
    fn player_client_profile_range_bytes() {
        assert_eq!(
            PlayerClientProfile::range_bytes_for("https://rr1.googlevideo.com/videoplayback?c=ANDROID_VR"),
            512 * 1024
        );
        assert_eq!(
            PlayerClientProfile::range_bytes_for("https://rr1.googlevideo.com/videoplayback?c=TVHTML5_SIMPLY"),
            512 * 1024
        );
        assert_eq!(
            PlayerClientProfile::range_bytes_for("https://rr1.googlevideo.com/videoplayback?c=WEB_REMIX"),
            1024 * 1024
        );
    }
}
