use std::path::PathBuf;

use serde::Serialize;
use tao::event_loop::EventLoopProxy;

#[derive(Debug)]
pub enum UserEvent {
    Emit { event: String, payload: String },
    WindowMinimize,
    WindowMaximize,
    WindowUnmaximize,
    WindowToggleMaximize,
    WindowClose,
    WindowHide,
    WindowShow,
    FocusMain,
    WindowSetTitle(String),
    WindowSetFullscreen(bool),
    WindowStartDragging,
    WindowStartResizeDragging(String),
    WebViewSetZoom(f64),
    OpenMini,
    CloseMini,
    SetMiniCompact(bool),
    #[allow(dead_code)]
    Shutdown,
}

/// Lightweight replacement for `tauri::AppHandle` backed by `tao::event_loop::EventLoopProxy`.
#[derive(Clone)]
pub struct ShellHandle {
    proxy: EventLoopProxy<UserEvent>,
}

impl ShellHandle {
    pub fn new(proxy: EventLoopProxy<UserEvent>) -> Self {
        Self { proxy }
    }

    pub fn emit<T: Serialize>(&self, event: &str, payload: &T) {
        if let Ok(json) = serde_json::to_string(payload) {
            let _ = self.proxy.send_event(UserEvent::Emit {
                event: event.to_owned(),
                payload: json,
            });
        }
    }

    pub fn send(&self, event: UserEvent) {
        let _ = self.proxy.send_event(event);
    }

    #[allow(dead_code)]
    pub fn focus_main(&self) {
        let _ = self.proxy.send_event(UserEvent::FocusMain);
    }

    #[allow(dead_code)]
    pub fn shutdown(&self) {
        let _ = self.proxy.send_event(UserEvent::Shutdown);
    }

    pub fn data_dir(&self) -> PathBuf {
        #[cfg(target_os = "windows")]
        {
            if let Ok(dir) = std::env::var("APPDATA") {
                return PathBuf::from(dir).join("Chorus");
            }
        }
        #[cfg(target_os = "macos")]
        {
            if let Ok(home) = std::env::var("HOME") {
                return PathBuf::from(home)
                    .join("Library")
                    .join("Application Support")
                    .join("Chorus");
            }
        }
        #[cfg(all(unix, not(target_os = "macos")))]
        {
            if let Ok(xdg) = std::env::var("XDG_DATA_HOME") {
                return PathBuf::from(xdg).join("chorus");
            }
            if let Ok(home) = std::env::var("HOME") {
                return PathBuf::from(home).join(".local/share/chorus");
            }
        }
        std::env::current_dir()
            .unwrap_or_else(|_| PathBuf::from("."))
            .join("chorus-data")
    }

    pub fn cache_dir(&self) -> PathBuf {
        #[cfg(target_os = "windows")]
        {
            if let Ok(dir) = std::env::var("LOCALAPPDATA") {
                return PathBuf::from(dir).join("Chorus").join("cache");
            }
        }
        #[cfg(target_os = "macos")]
        {
            if let Ok(home) = std::env::var("HOME") {
                return PathBuf::from(home)
                    .join("Library")
                    .join("Caches")
                    .join("Chorus");
            }
        }
        #[cfg(all(unix, not(target_os = "macos")))]
        {
            if let Ok(xdg) = std::env::var("XDG_CACHE_HOME") {
                return PathBuf::from(xdg).join("chorus");
            }
            if let Ok(home) = std::env::var("HOME") {
                return PathBuf::from(home).join(".cache/chorus");
            }
        }
        self.data_dir().join("cache")
    }
}
