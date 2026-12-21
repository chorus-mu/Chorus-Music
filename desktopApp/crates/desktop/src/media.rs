//! OS media controls (Windows SMTC / MPRIS / macOS Now Playing) via `souvlaki`.

use std::sync::Arc;

use souvlaki::{MediaControlEvent, MediaControls, MediaMetadata, MediaPlayback, PlatformConfig};

use crate::state::AppState;

pub struct MediaSession {
    controls: MediaControls,
}

impl MediaSession {
    #[cfg(target_os = "windows")]
    pub fn attach(hwnd: *mut std::ffi::c_void, state: Arc<AppState>, rt: Arc<tokio::runtime::Runtime>) -> Option<Self> {
        let config = PlatformConfig {
            dbus_name: "chorus",
            display_name: "Chorus",
            hwnd: Some(hwnd),
        };
        let mut controls = MediaControls::new(config).ok()?;
        let _ = controls.attach(move |event: MediaControlEvent| {
            let st = Arc::clone(&state);
            rt.spawn(async move {
                match event {
                    MediaControlEvent::Play => {
                        if let Some(p) = &st.player {
                            if let Ok(g) = p.lock() {
                                let _ = g.play();
                            }
                        }
                        st.set_playing(true);
                    }
                    MediaControlEvent::Pause => {
                        if let Some(p) = &st.player {
                            if let Ok(g) = p.lock() {
                                let _ = g.pause();
                            }
                        }
                        st.set_playing(false);
                    }
                    MediaControlEvent::Toggle => {
                        let next = !st.is_playing();
                        if let Some(p) = &st.player {
                            if let Ok(g) = p.lock() {
                                let _ = if next { g.play() } else { g.pause() };
                            }
                        }
                        st.set_playing(next);
                    }
                    MediaControlEvent::Next => {
                        let moved = {
                            let mut q = st.queue.lock().await;
                            if q.index + 1 < q.items.len() as i64 {
                                q.index += 1;
                                q.position = 0.0;
                                true
                            } else {
                                false
                            }
                        };
                        if moved {
                            st.bump_generation();
                            st.emit_queue().await;
                            st.emit_playback().await;
                            st.start_current().await;
                        }
                    }
                    MediaControlEvent::Previous => {
                        let moved = {
                            let mut q = st.queue.lock().await;
                            if q.index > 0 {
                                q.index -= 1;
                                q.position = 0.0;
                                true
                            } else {
                                q.position = 0.0;
                                true
                            }
                        };
                        if moved {
                            st.bump_generation();
                            st.emit_queue().await;
                            st.emit_playback().await;
                            st.start_current().await;
                        }
                    }
                    _ => {}
                }
            });
        });
        Some(Self { controls })
    }

    #[allow(dead_code)]
    pub fn set_metadata(&mut self, title: &str, artist: &str, album: Option<&str>, cover_url: Option<&str>) {
        let _ = self.controls.set_metadata(MediaMetadata {
            title: Some(title),
            artist: Some(artist),
            album,
            cover_url,
            duration: None,
        });
    }

    #[allow(dead_code)]
    pub fn set_playing(&mut self, playing: bool) {
        let playback = if playing {
            MediaPlayback::Playing { progress: None }
        } else {
            MediaPlayback::Paused { progress: None }
        };
        let _ = self.controls.set_playback(playback);
    }
}
