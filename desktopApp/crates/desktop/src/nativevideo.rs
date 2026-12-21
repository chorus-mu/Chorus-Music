use std::collections::HashMap;
use serde::{Deserialize, Serialize};
use tokio::sync::Mutex;

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct VideoRect {
    pub x: f64,
    pub y: f64,
    pub width: f64,
    pub height: f64,
    pub visible: bool,
}

#[derive(Default)]
pub struct NativeVideoState {
    rect: Mutex<VideoRect>,
    streams: Mutex<HashMap<String, String>>,
}

impl NativeVideoState {
    pub fn new() -> Self {
        Self::default()
    }

    pub async fn set_rect(&self, rect: VideoRect) {
        *self.rect.lock().await = rect;
    }

    #[allow(dead_code)]
    pub async fn rect(&self) -> VideoRect {
        self.rect.lock().await.clone()
    }

    pub async fn put_stream(&self, video_id: String, url: String) {
        self.streams.lock().await.insert(video_id, url);
    }

    pub async fn get_stream(&self, video_id: &str) -> Option<String> {
        self.streams.lock().await.get(video_id).cloned()
    }

    pub async fn forget_stream(&self, video_id: &str) {
        self.streams.lock().await.remove(video_id);
    }
}
