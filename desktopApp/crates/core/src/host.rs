//! Host abstraction implemented by both the legacy Tauri shell and the native desktop app.
//!
//! Replacing `tauri::AppHandle` with [`CoreHost`] lets every backend module in `chorus-core`
//! resolve platform directories and emit typed events without depending on Tauri.

use std::path::Path;

use crate::CoreEvent;

/// Platform shell boundary provided to `chorus-core` services.
pub trait CoreHost: Send + Sync + 'static {
    /// Persistent per-user application data directory (SQLite DB, caches, models).
    fn app_data_dir(&self) -> &Path;

    /// Per-user configuration directory (e.g. Matugen CSS path).
    fn config_dir(&self) -> &Path;

    /// Emits a typed backend event to the attached UI host.
    fn emit(&self, event: CoreEvent);
}
