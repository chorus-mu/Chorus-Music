//! State managers for Spotify auth and playlist imports.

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

#[derive(Default)]
pub struct IntegrationsState {
    pub spotify: Mutex<SpotifySession>,
    pub import_job: Mutex<ImportJobState>,
}

impl IntegrationsState {
    pub fn new(_server_url: String) -> Self {
        Self {
            spotify: Mutex::new(SpotifySession::default()),
            import_job: Mutex::new(ImportJobState {
                id: None,
                status: "idle".to_string(),
                total: 0,
                done: 0,
                rows: Vec::new(),
            }),
        }
    }
}
