//! Headless Matugen CSS theme file reader and watcher.
//!
//! Parameterized by `PathBuf` + callback so Tauri and native desktop hosts both plug in
//! their own config directory and event emitter without duplicating watcher logic.

use notify::{recommended_watcher, RecommendedWatcher, RecursiveMode, Watcher};
use std::{
    fs,
    path::{Path, PathBuf},
    sync::mpsc,
    thread,
    time::Duration,
};

pub const THEME_PATH: &str = "chorusdeck/matugen.css";

pub fn read_path(path: &Path) -> Result<Option<String>, String> {
    match fs::read_to_string(path) {
        Ok(css) => Ok(Some(css)),
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => Ok(None),
        Err(e) => Err(e.to_string()),
    }
}

pub fn watch(
    watched: PathBuf,
    on_change: impl Fn(Option<String>) + Send + 'static,
) -> Result<RecommendedWatcher, String> {
    let Some(parent) = watched.parent().map(PathBuf::from) else {
        return Err(format!(
            "Matugen config path has no parent directory: {}",
            watched.display()
        ));
    };
    fs::create_dir_all(&parent).map_err(|e| {
        format!(
            "Matugen could not create its config directory {}: {e}",
            parent.display()
        )
    })?;

    let target = match fs::symlink_metadata(&watched) {
        Ok(meta) if meta.file_type().is_symlink() => fs::canonicalize(&watched).ok(),
        _ => None,
    };

    let (tx, rx) = mpsc::channel();
    let mut watcher = recommended_watcher(move |r| {
        let _ = tx.send(r);
    })
    .map_err(|e| format!("Matugen could not create a filesystem watcher: {e}"))?;
    for dir in std::iter::once(parent.as_path()).chain(target.as_deref().and_then(Path::parent)) {
        watcher
            .watch(dir, RecursiveMode::NonRecursive)
            .map_err(|e| format!("Matugen could not watch {}: {e}", dir.display()))?;
    }

    thread::spawn(move || {
        while let Ok(event) = rx.recv() {
            let event = match event {
                Ok(event) => event,
                Err(error) => {
                    tracing::warn!(%error, "Matugen watcher reported an error");
                    continue;
                }
            };

            let ours = |p: &PathBuf| *p == watched || Some(p) == target.as_ref();
            if event.kind.is_access() || !event.paths.iter().any(ours) {
                continue;
            }
            while rx.recv_timeout(Duration::from_millis(100)).is_ok() {}
            on_change(fs::read_to_string(&watched).ok());
        }
    });

    Ok(watcher)
}
