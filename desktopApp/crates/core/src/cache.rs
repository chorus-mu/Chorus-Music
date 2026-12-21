use std::collections::{HashMap, VecDeque};
use std::path::Path;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use rusqlite::{params, Connection, OptionalExtension};
use serde_json::Value;

const MAX_MEM_ENTRIES: usize = 256;

const SCHEMA: &str = "
    CREATE TABLE IF NOT EXISTS snapshots (
        key TEXT PRIMARY KEY,
        value TEXT NOT NULL,
        saved_at INTEGER NOT NULL
    );
";

#[derive(Debug, Clone)]
pub enum CacheHit {
    Fresh(Value),
    Stale(Value),
    Miss,
}

struct MemCache {
    map: HashMap<String, (i64, Value)>,
    order: VecDeque<String>,
}

impl MemCache {
    fn new() -> Self {
        Self {
            map: HashMap::with_capacity(MAX_MEM_ENTRIES),
            order: VecDeque::with_capacity(MAX_MEM_ENTRIES),
        }
    }

    fn get(&self, key: &str) -> Option<(i64, Value)> {
        self.map.get(key).cloned()
    }

    fn insert(&mut self, key: String, saved_at: i64, value: Value) {
        if let Some((existing_ts, _)) = self.map.get(&key) {
            if saved_at < *existing_ts {
                return;
            }
            self.order.retain(|k| k != &key);
        }
        while self.order.len() >= MAX_MEM_ENTRIES {
            if let Some(old) = self.order.pop_front() {
                self.map.remove(&old);
            }
        }
        self.order.push_back(key.clone());
        self.map.insert(key, (saved_at, value));
    }

    fn clear_prefix(&mut self, prefix: &str) {
        self.map.retain(|k, _| !k.starts_with(prefix));
        self.order.retain(|k| !k.starts_with(prefix));
    }

    fn clear(&mut self) {
        self.map.clear();
        self.order.clear();
    }
}

/// Two-tier persistent snapshot cache: bounded in-memory front layer backed by SQLite WAL.
/// Supports stale-while-revalidate (SWR) and monotonic `put_newer` writes so slow stale
/// responses never overwrite newer data.
#[derive(Clone)]
pub struct SnapshotCache {
    db: Arc<Mutex<Connection>>,
    mem: Arc<Mutex<MemCache>>,
}

impl SnapshotCache {
    pub fn open(path: &Path) -> rusqlite::Result<Self> {
        if let Some(parent) = path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let conn = Connection::open(path)?;
        let _ = conn.query_row("PRAGMA journal_mode=WAL", [], |r| r.get::<_, String>(0));
        let _ = conn.execute_batch("PRAGMA synchronous=NORMAL; PRAGMA busy_timeout=3000;");
        conn.execute_batch(SCHEMA)?;
        Ok(Self {
            db: Arc::new(Mutex::new(conn)),
            mem: Arc::new(Mutex::new(MemCache::new())),
        })
    }

    pub fn now_secs() -> i64 {
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_secs() as i64)
            .unwrap_or(0)
    }

    pub fn get(&self, key: &str, fresh_ttl: Duration, max_stale: Duration) -> CacheHit {
        let now = Self::now_secs();
        let entry = self
            .mem
            .lock()
            .ok()
            .and_then(|m| m.get(key))
            .or_else(|| self.read_db(key));

        let Some((saved_at, value)) = entry else {
            return CacheHit::Miss;
        };
        let age = (now - saved_at).max(0) as u64;
        if age <= fresh_ttl.as_secs() {
            CacheHit::Fresh(value)
        } else if age <= max_stale.as_secs() {
            CacheHit::Stale(value)
        } else {
            CacheHit::Miss
        }
    }

    pub fn get_mem(&self, key: &str, fresh_ttl: Duration) -> Option<Value> {
        let now = Self::now_secs();
        let (saved_at, value) = self.mem.lock().ok()?.get(key)?;
        let age = (now - saved_at).max(0) as u64;
        (age <= fresh_ttl.as_secs()).then_some(value)
    }

    pub fn put_newer(&self, key: &str, value: Value, started_at: i64) {
        if let Ok(json) = serde_json::to_string(&value) {
            if let Ok(conn) = self.db.lock() {
                let _ = conn.execute(
                    "INSERT INTO snapshots (key, value, saved_at) VALUES (?1, ?2, ?3)
                     ON CONFLICT(key) DO UPDATE SET value = excluded.value, saved_at = excluded.saved_at
                     WHERE excluded.saved_at >= snapshots.saved_at",
                    params![key, json, started_at],
                );
            }
        }
        if let Ok(mut m) = self.mem.lock() {
            m.insert(key.to_owned(), started_at, value);
        }
    }

    pub fn put_mem(&self, key: &str, value: Value, started_at: i64) {
        if let Ok(mut m) = self.mem.lock() {
            m.insert(key.to_owned(), started_at, value);
        }
    }

    pub fn forget_prefix(&self, prefix: &str) {
        if let Ok(mut m) = self.mem.lock() {
            m.clear_prefix(prefix);
        }
        if let Ok(conn) = self.db.lock() {
            let _ = conn.execute("DELETE FROM snapshots WHERE key LIKE ?1 || '%'", params![prefix]);
        }
    }

    pub fn clear(&self) {
        if let Ok(mut m) = self.mem.lock() {
            m.clear();
        }
        if let Ok(conn) = self.db.lock() {
            let _ = conn.execute("DELETE FROM snapshots", []);
        }
    }

    fn read_db(&self, key: &str) -> Option<(i64, Value)> {
        let (raw, saved_at): (String, i64) = {
            let conn = self.db.lock().ok()?;
            let mut stmt = conn
                .prepare_cached("SELECT value, saved_at FROM snapshots WHERE key = ?1")
                .ok()?;
            let row = stmt
                .query_row(params![key], |row| Ok((row.get(0)?, row.get(1)?)))
                .optional()
                .ok()??;
            row
        };
        let value: Value = serde_json::from_str(&raw).ok()?;
        if let Ok(mut m) = self.mem.lock() {
            m.insert(key.to_owned(), saved_at, value.clone());
        }
        Some((saved_at, value))
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn put_newer_respects_monotonic_timestamps() {
        let dir = std::env::temp_dir().join(format!("chorus_cache_test_{}", rand::random::<u64>()));
        let cache = SnapshotCache::open(&dir.join("cache.sqlite")).unwrap();
        let now = SnapshotCache::now_secs();

        cache.put_newer("album:1", json!({"v": 2}), now);
        cache.put_newer("album:1", json!({"v": 1}), now - 10);

        match cache.get("album:1", Duration::from_secs(60), Duration::from_secs(300)) {
            CacheHit::Fresh(v) => assert_eq!(v, json!({"v": 2})),
            other => panic!("expected Fresh hit, got {other:?}"),
        }
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn stale_hit_returned_when_within_max_stale() {
        let dir = std::env::temp_dir().join(format!("chorus_cache_stale_{}", rand::random::<u64>()));
        let cache = SnapshotCache::open(&dir.join("cache.sqlite")).unwrap();
        let old = SnapshotCache::now_secs() - 120;
        cache.put_newer("home:default", json!({"ok": true}), old);

        match cache.get("home:default", Duration::from_secs(60), Duration::from_secs(600)) {
            CacheHit::Stale(v) => assert_eq!(v, json!({"ok": true})),
            other => panic!("expected Stale hit, got {other:?}"),
        }
        let _ = std::fs::remove_dir_all(&dir);
    }
}
