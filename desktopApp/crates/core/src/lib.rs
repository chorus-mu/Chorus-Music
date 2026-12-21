pub mod audioproxy;
pub mod autopause;
pub mod backup;
pub mod blocked;
pub mod cache;
pub mod cipher_core;
pub mod common;
pub mod db;
pub mod diagnostics;
pub mod discord;
pub mod host;
pub mod http;
#[cfg(target_os = "linux")]
pub mod inhibit;
pub mod lastfm;
pub mod link_parsers;
pub mod listenbrainz;
pub mod local;
pub mod lrc;
pub mod lyrics_aligner;
pub mod lyrics_providers;
pub mod lyrics_types;
pub mod matugen;
pub mod playback_types;
#[cfg(feature = "botguard")]
pub mod potoken;
#[cfg(feature = "romanize")]
pub mod romanize;
pub mod spectrum;
pub mod spotify;
pub mod stats;
pub mod translate;
pub mod vault;
pub mod windowtitle;

use serde::{Deserialize, Serialize};
use tokio::sync::broadcast;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum CoreEvent {
    Ready,
}

#[derive(Clone)]
pub struct EventBus {
    tx: broadcast::Sender<CoreEvent>,
}

impl Default for EventBus {
    fn default() -> Self {
        Self::new(64)
    }
}

impl EventBus {
    pub fn new(capacity: usize) -> Self {
        let (tx, _) = broadcast::channel(capacity);
        Self { tx }
    }

    pub fn emit(&self, event: CoreEvent) {
        let _ = self.tx.send(event);
    }

    pub fn subscribe(&self) -> broadcast::Receiver<CoreEvent> {
        self.tx.subscribe()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn event_bus_delivers_ready() {
        let bus = EventBus::default();
        let mut rx = bus.subscribe();
        bus.emit(CoreEvent::Ready);
        assert_eq!(rx.try_recv().unwrap(), CoreEvent::Ready);
    }
}
