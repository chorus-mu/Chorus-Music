use innertube::CommentsSession;
use tokio::sync::Mutex;

pub struct CommentsState {
    session: Mutex<CommentsSession>,
}

impl Default for CommentsState {
    fn default() -> Self {
        Self::new()
    }
}

impl CommentsState {
    pub fn new() -> Self {
        Self {
            session: Mutex::new(CommentsSession::default()),
        }
    }

    pub async fn start(&self, video_id: &str) -> u64 {
        let mut s = self.session.lock().await;
        s.start(video_id);
        s.epoch()
    }

    pub async fn clear(&self) {
        self.session.lock().await.clear();
    }

    pub async fn epoch(&self) -> u64 {
        self.session.lock().await.epoch()
    }
}
