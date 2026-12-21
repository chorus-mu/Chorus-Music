use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};

#[derive(Default)]
pub struct TaskbarState {
    playing: AtomicBool,
    progress_permille: AtomicU64,
}

impl TaskbarState {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn set_playing(&self, playing: bool) {
        self.playing.store(playing, Ordering::Relaxed);
    }

    pub fn set_progress(&self, position: f64, duration: f64) {
        if duration > 0.0 {
            let permille = ((position / duration).clamp(0.0, 1.0) * 1000.0) as u64;
            self.progress_permille.store(permille, Ordering::Relaxed);
        } else {
            self.progress_permille.store(0, Ordering::Relaxed);
        }
    }

    #[allow(dead_code)]
    pub fn snapshot(&self) -> (bool, f64) {
        (
            self.playing.load(Ordering::Relaxed),
            self.progress_permille.load(Ordering::Relaxed) as f64 / 1000.0,
        )
    }
}
