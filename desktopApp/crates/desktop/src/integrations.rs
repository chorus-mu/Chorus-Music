//! State managers for Spotify auth, playlist imports, device link, and Listen Together rooms.

use listen_protocol::RoomState;
use serde::{Deserialize, Serialize};
use tokio::sync::Mutex;

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct SpotifySession {
    pub connected: bool,
    pub account_name: Option<String>,
    pub sources: Vec<serde_json::Value>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct ImportJobState {
    pub id: Option<String>,
    pub status: String,
    pub total: usize,
    pub done: usize,
    pub rows: Vec<serde_json::Value>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct DeviceLinkState {
    pub paired: bool,
    pub pairing_code: Option<String>,
    pub devices: Vec<serde_json::Value>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct ListenTogetherState {
    pub in_room: bool,
    pub server_url: String,
    pub room: RoomState,
}

#[derive(Default)]
pub struct IntegrationsState {
    pub spotify: Mutex<SpotifySession>,
    pub import_job: Mutex<ImportJobState>,
    pub device_link: Mutex<DeviceLinkState>,
    pub listen_together: Mutex<ListenTogetherState>,
}

impl IntegrationsState {
    pub fn new(server_url: String) -> Self {
        Self {
            spotify: Mutex::new(SpotifySession::default()),
            import_job: Mutex::new(ImportJobState {
                id: None,
                status: "idle".to_string(),
                total: 0,
                done: 0,
                rows: Vec::new(),
            }),
            device_link: Mutex::new(DeviceLinkState::default()),
            listen_together: Mutex::new(ListenTogetherState {
                in_room: false,
                server_url,
                room: RoomState::default(),
            }),
        }
    }
}
