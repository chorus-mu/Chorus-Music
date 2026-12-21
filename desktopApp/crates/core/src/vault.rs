use std::collections::HashSet;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use futures_util::StreamExt;
use rusqlite::{params, Connection, OptionalExtension};
use sha2::{Digest, Sha256};

pub const DEFAULT_MAX_BYTES: u64 = 512 * 1024 * 1024;

const MAX_SINGLE_FILE_BYTES: u64 = 80 * 1024 * 1024;

const SCHEMA: &str = "
    CREATE TABLE IF NOT EXISTS entries (
        video_id TEXT PRIMARY KEY,
        filename TEXT NOT NULL,
        size_bytes INTEGER NOT NULL,
        loudness_db REAL,
        last_used INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS entries_lru ON entries (last_used ASC);
";

#[derive(Clone)]
pub struct AudioVault {
    dir: PathBuf,
    max_bytes: u64,
    db: Arc<Mutex<Connection>>,
    inflight: Arc<Mutex<HashSet<String>>>,
    client: reqwest::Client,
}

impl AudioVault {
    pub fn open(dir: PathBuf, max_bytes: u64) -> rusqlite::Result<Self> {
        let _ = std::fs::create_dir_all(&dir);
        let conn = Connection::open(dir.join("vault.sqlite"))?;
        let _ = conn.query_row("PRAGMA journal_mode=WAL", [], |r| r.get::<_, String>(0));
        let _ = conn.execute_batch("PRAGMA synchronous=NORMAL; PRAGMA busy_timeout=3000;");
        conn.execute_batch(SCHEMA)?;
        let client = reqwest::Client::builder()
            .connect_timeout(Duration::from_secs(10))
            .build()
            .unwrap_or_default();
        Ok(Self {
            dir,
            max_bytes,
            db: Arc::new(Mutex::new(conn)),
            inflight: Arc::new(Mutex::new(HashSet::new())),
            client,
        })
    }

    fn now_secs() -> i64 {
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_secs() as i64)
            .unwrap_or(0)
    }

    fn filename_for(video_id: &str) -> String {
        let mut hasher = Sha256::new();
        hasher.update(video_id.as_bytes());
        let digest = hasher.finalize();
        let mut hex = String::with_capacity(32);
        for b in &digest[..16] {
            hex.push_str(&format!("{b:02x}"));
        }
        format!("{hex}.audio")
    }

    pub fn find(&self, video_id: &str) -> Option<(PathBuf, Option<f64>)> {
        let (filename, loudness_db): (String, Option<f64>) = {
            let conn = self.db.lock().ok()?;
            let mut stmt = conn
                .prepare_cached("SELECT filename, loudness_db FROM entries WHERE video_id = ?1")
                .ok()?;
            let row = stmt
                .query_row(params![video_id], |r| Ok((r.get(0)?, r.get(1)?)))
                .optional()
                .ok()??;
            row
        };
        let path = self.dir.join(&filename);
        if !path.is_file() {
            if let Ok(conn) = self.db.lock() {
                let _ = conn.execute("DELETE FROM entries WHERE video_id = ?1", params![video_id]);
            }
            return None;
        }
        if let Ok(conn) = self.db.lock() {
            let _ = conn.execute(
                "UPDATE entries SET last_used = ?1 WHERE video_id = ?2",
                params![Self::now_secs(), video_id],
            );
        }
        Some((path, loudness_db))
    }

    pub fn insert_bytes(
        &self,
        video_id: &str,
        bytes: &[u8],
        loudness_db: Option<f64>,
    ) -> std::io::Result<PathBuf> {
        let size = bytes.len() as u64;
        if size == 0 || size > MAX_SINGLE_FILE_BYTES {
            return Err(std::io::Error::new(
                std::io::ErrorKind::InvalidInput,
                "track size outside vault limits",
            ));
        }
        let filename = Self::filename_for(video_id);
        let tmp = self.dir.join(format!("{filename}.part"));
        let final_path = self.dir.join(&filename);
        std::fs::write(&tmp, bytes)?;
        std::fs::rename(&tmp, &final_path)?;
        self.record_entry(video_id, &filename, size, loudness_db);
        self.evict_lru();
        Ok(final_path)
    }

    pub async fn cache_from_url(
        &self,
        video_id: &str,
        url: &str,
        loudness_db: Option<f64>,
    ) -> Result<PathBuf, String> {
        if let Some((path, _)) = self.find(video_id) {
            return Ok(path);
        }
        {
            let mut guard = self.inflight.lock().map_err(|_| "vault lock poisoned")?;
            if !guard.insert(video_id.to_owned()) {
                return Err("already caching".to_string());
            }
        }
        let result = self.download_to_vault(video_id, url, loudness_db).await;
        if let Ok(mut guard) = self.inflight.lock() {
            guard.remove(video_id);
        }
        result
    }

    async fn download_to_vault(
        &self,
        video_id: &str,
        url: &str,
        loudness_db: Option<f64>,
    ) -> Result<PathBuf, String> {
        let resp = self
            .client
            .get(url)
            .send()
            .await
            .map_err(|e| e.to_string())?;
        if !resp.status().is_success() {
            return Err(format!("vault HTTP {}", resp.status()));
        }
        if let Some(len) = resp.content_length() {
            if len == 0 || len > MAX_SINGLE_FILE_BYTES {
                return Err("content length outside vault limits".to_string());
            }
        }
        let filename = Self::filename_for(video_id);
        let tmp = self.dir.join(format!("{filename}.part"));
        let final_path = self.dir.join(&filename);
        let mut file =
            std::fs::File::create(&tmp).map_err(|e| format!("vault temp create: {e}"))?;
        let mut stream = resp.bytes_stream();
        let mut written: u64 = 0;

        while let Some(chunk) = stream.next().await {
            let data = chunk.map_err(|e| {
                let _ = std::fs::remove_file(&tmp);
                e.to_string()
            })?;
            written += data.len() as u64;
            if written > MAX_SINGLE_FILE_BYTES {
                drop(file);
                let _ = std::fs::remove_file(&tmp);
                return Err("stream exceeded vault single-file cap".to_string());
            }
            use std::io::Write;
            if let Err(e) = file.write_all(&data) {
                drop(file);
                let _ = std::fs::remove_file(&tmp);
                return Err(e.to_string());
            }
        }
        drop(file);
        if written == 0 {
            let _ = std::fs::remove_file(&tmp);
            return Err("empty audio response".to_string());
        }
        std::fs::rename(&tmp, &final_path).map_err(|e| {
            let _ = std::fs::remove_file(&tmp);
            e.to_string()
        })?;
        self.record_entry(video_id, &filename, written, loudness_db);
        self.evict_lru();
        Ok(final_path)
    }

    fn record_entry(&self, video_id: &str, filename: &str, size_bytes: u64, loudness_db: Option<f64>) {
        if let Ok(conn) = self.db.lock() {
            let _ = conn.execute(
                "INSERT INTO entries (video_id, filename, size_bytes, loudness_db, last_used)
                 VALUES (?1, ?2, ?3, ?4, ?5)
                 ON CONFLICT(video_id) DO UPDATE SET
                   filename = excluded.filename,
                   size_bytes = excluded.size_bytes,
                   loudness_db = excluded.loudness_db,
                   last_used = excluded.last_used",
                params![video_id, filename, size_bytes as i64, loudness_db, Self::now_secs()],
            );
        }
    }

    fn evict_lru(&self) {
        let mut total: u64 = {
            let Ok(conn) = self.db.lock() else { return };
            conn.query_row("SELECT COALESCE(SUM(size_bytes), 0) FROM entries", [], |r| {
                r.get::<_, i64>(0)
            })
            .unwrap_or(0)
            .max(0) as u64
        };
        if total <= self.max_bytes {
            return;
        }
        let victims: Vec<(String, String, u64)> = {
            let Ok(conn) = self.db.lock() else { return };
            let Ok(mut stmt) = conn.prepare(
                "SELECT video_id, filename, size_bytes FROM entries ORDER BY last_used ASC",
            ) else {
                return;
            };
            let rows = stmt
                .query_map([], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, i64>(2)?.max(0) as u64,
                    ))
                })
                .ok();
            let mut out = Vec::new();
            if let Some(rows) = rows {
                for row in rows.flatten() {
                    if total <= self.max_bytes {
                        break;
                    }
                    total = total.saturating_sub(row.2);
                    out.push(row);
                }
            }
            out
        };
        for (vid, fname, _) in victims {
            let _ = std::fs::remove_file(self.dir.join(&fname));
            if let Ok(conn) = self.db.lock() {
                let _ = conn.execute("DELETE FROM entries WHERE video_id = ?1", params![vid]);
            }
        }
    }

    pub fn dir(&self) -> &Path {
        &self.dir
    }

    /// Returns `(entry_count, total_bytes, max_bytes)` for UI storage readouts.
    pub fn stats(&self) -> (u64, u64, u64) {
        let Ok(conn) = self.db.lock() else {
            return (0, 0, self.max_bytes);
        };
        let (count, bytes): (i64, i64) = conn
            .query_row(
                "SELECT COUNT(*), COALESCE(SUM(size_bytes), 0) FROM entries",
                [],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .unwrap_or((0, 0));
        (count.max(0) as u64, bytes.max(0) as u64, self.max_bytes)
    }

    pub fn clear(&self) {
        let files: Vec<String> = {
            let Ok(conn) = self.db.lock() else { return };
            let Ok(mut stmt) = conn.prepare("SELECT filename FROM entries") else { return };
            let mapped = stmt
                .query_map([], |r| r.get::<_, String>(0))
                .ok()
                .map(|rows| rows.flatten().collect())
                .unwrap_or_default();
            let _ = conn.execute("DELETE FROM entries", []);
            mapped
        };
        for f in files {
            let _ = std::fs::remove_file(self.dir.join(f));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn vault_stores_finds_and_evicts_lru() {
        let dir = std::env::temp_dir().join(format!("chorus_vault_test_{}", rand::random::<u64>()));
        let vault = AudioVault::open(dir.clone(), 2048).unwrap();

        let a = vec![1u8; 1024];
        let b = vec![2u8; 1024];
        let c = vec![3u8; 1024];

        let p_a = vault.insert_bytes("vid_a", &a, Some(-2.5)).unwrap();
        assert!(p_a.is_file());
        let (found_path, loud) = vault.find("vid_a").expect("vid_a should hit");
        assert_eq!(found_path, p_a);
        assert_eq!(loud, Some(-2.5));

        vault.insert_bytes("vid_b", &b, None).unwrap();
        {
            let conn = vault.db.lock().unwrap();
            conn.execute("UPDATE entries SET last_used = 100 WHERE video_id = 'vid_a'", [])
                .unwrap();
            conn.execute("UPDATE entries SET last_used = 200 WHERE video_id = 'vid_b'", [])
                .unwrap();
        }
        vault.insert_bytes("vid_c", &c, None).unwrap();

        assert!(vault.find("vid_a").is_none(), "oldest entry should be evicted");
        assert!(vault.find("vid_b").is_some(), "vid_b should stay");
        assert!(vault.find("vid_c").is_some(), "vid_c should stay");

        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn vault_cleans_up_missing_file_on_find() {
        let dir = std::env::temp_dir().join(format!("chorus_vault_gone_{}", rand::random::<u64>()));
        let vault = AudioVault::open(dir.clone(), DEFAULT_MAX_BYTES).unwrap();
        let path = vault.insert_bytes("vid_x", b"audio-data", None).unwrap();
        std::fs::remove_file(&path).unwrap();
        assert!(vault.find("vid_x").is_none());
        let _ = std::fs::remove_dir_all(&dir);
    }
}
