use rusqlite::params;
use serde::{Deserialize, Serialize};

use crate::db::{now_secs, Db};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PortableTrack {
    pub id: String,
    pub title: String,
    #[serde(default)]
    pub artists: Vec<String>,
    #[serde(default)]
    pub duration: i64,
    #[serde(default)]
    pub thumbnail_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PortablePlaylist {
    pub id: String,
    pub name: String,
    #[serde(default)]
    pub description: String,
    #[serde(default)]
    pub created_at: i64,
    #[serde(default)]
    pub tracks: Vec<PortableTrack>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PortableHistoryEntry {
    pub video_id: String,
    #[serde(default)]
    pub title: String,
    pub played_at: i64,
    #[serde(default)]
    pub duration: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct PortableSettings {
    #[serde(default)]
    pub autoplay: bool,
    #[serde(default)]
    pub hide_explicit: bool,
    #[serde(default)]
    pub hide_video_songs: bool,
    #[serde(default)]
    pub hide_youtube_shorts: bool,
    #[serde(default)]
    pub sync_display_name: Option<String>,
    #[serde(default)]
    pub sync_server_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PortableSpeedDialItem {
    pub id: String,
    #[serde(default)]
    pub kind: String,
    #[serde(default)]
    pub title: String,
    #[serde(default)]
    pub subtitle: Option<String>,
    #[serde(default)]
    pub thumbnail_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PortableBackup {
    #[serde(default = "default_backup_format")]
    pub format: String,
    pub version: u32,
    pub exported_at: i64,
    pub source: String,
    #[serde(default)]
    pub settings: Option<PortableSettings>,
    #[serde(default)]
    pub liked_songs: Vec<PortableTrack>,
    #[serde(default)]
    pub speed_dial: Vec<PortableSpeedDialItem>,
    #[serde(default)]
    pub playlists: Vec<PortablePlaylist>,
    #[serde(default)]
    pub history: Vec<PortableHistoryEntry>,
}

fn default_backup_format() -> String {
    "chorus-backup".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ImportBackupStats {
    pub liked_songs_added: usize,
    pub playlists_added: usize,
    pub tracks_added: usize,
    pub history_added: usize,
    // Compatibility aliases for existing Desktop UI toast
    pub songs: usize,
    pub playlists: usize,
    pub listens: usize,
}

fn track_from_song_json(video_id: &str, song_json: Option<&str>) -> PortableTrack {
    if let Some(raw) = song_json {
        if let Ok(v) = serde_json::from_str::<serde_json::Value>(raw) {
            let title = v.get("title").and_then(|t| t.as_str()).unwrap_or("").to_string();
            let artists = v
                .get("artists")
                .and_then(|a| a.as_array())
                .map(|arr| {
                    arr.iter()
                        .filter_map(|x| x.get("name").and_then(|n| n.as_str()).map(String::from))
                        .collect()
                })
                .unwrap_or_default();
            let duration = v.get("duration").and_then(|d| d.as_i64()).unwrap_or(0);
            let thumbnail_url = v
                .get("thumbnails")
                .and_then(|t| t.as_array())
                .and_then(|arr| arr.last())
                .and_then(|t| t.get("url"))
                .and_then(|u| u.as_str())
                .map(String::from);
            return PortableTrack {
                id: video_id.to_string(),
                title,
                artists,
                duration,
                thumbnail_url,
            };
        }
    }
    PortableTrack {
        id: video_id.to_string(),
        title: String::new(),
        artists: Vec::new(),
        duration: 0,
        thumbnail_url: None,
    }
}

fn track_to_song_json(track: &PortableTrack) -> String {
    let artists: Vec<serde_json::Value> = track
        .artists
        .iter()
        .map(|name| serde_json::json!({ "name": name }))
        .collect();
    let thumbnails: Vec<serde_json::Value> = track
        .thumbnail_url
        .as_ref()
        .map(|url| vec![serde_json::json!({ "url": url })])
        .unwrap_or_default();
    serde_json::json!({
        "videoId": track.id,
        "title": track.title,
        "artists": artists,
        "duration": track.duration,
        "thumbnails": thumbnails,
    })
    .to_string()
}

impl Db {
    pub fn export_portable_backup(&self) -> Result<PortableBackup, String> {
        let conn = self.0.lock().map_err(|e| e.to_string())?;

        // Liked songs
        let mut liked_songs = Vec::new();
        {
            let mut stmt = conn
                .prepare("SELECT video_id, song_json FROM local_likes ORDER BY updated_at DESC")
                .map_err(|e| e.to_string())?;
            let rows = stmt
                .query_map([], |row| {
                    let vid: String = row.get(0)?;
                    let json: Option<String> = row.get(1)?;
                    Ok((vid, json))
                })
                .map_err(|e| e.to_string())?;
            for r in rows {
                let (vid, json) = r.map_err(|e| e.to_string())?;
                liked_songs.push(track_from_song_json(&vid, json.as_deref()));
            }
        }

        // Playlists
        let mut playlists = Vec::new();
        {
            let mut stmt = conn
                .prepare("SELECT id, title, description, created_at FROM local_playlists ORDER BY id ASC")
                .map_err(|e| e.to_string())?;
            let pl_rows = stmt
                .query_map([], |row| {
                    Ok((
                        row.get::<_, i64>(0)?,
                        row.get::<_, String>(1)?,
                        row.get::<_, String>(2)?,
                        row.get::<_, i64>(3)?,
                    ))
                })
                .map_err(|e| e.to_string())?;
            for pl in pl_rows {
                let (pl_id, name, description, created_at) = pl.map_err(|e| e.to_string())?;
                let mut tracks = Vec::new();
                let mut t_stmt = conn
                    .prepare(
                        "SELECT video_id, song_json FROM local_playlist_tracks WHERE playlist_id = ?1 ORDER BY id ASC",
                    )
                    .map_err(|e| e.to_string())?;
                let t_rows = t_stmt
                    .query_map(params![pl_id], |row| {
                        Ok((row.get::<_, String>(0)?, row.get::<_, String>(1)?))
                    })
                    .map_err(|e| e.to_string())?;
                for t in t_rows {
                    let (vid, json) = t.map_err(|e| e.to_string())?;
                    tracks.push(track_from_song_json(&vid, Some(&json)));
                }
                playlists.push(PortablePlaylist {
                    id: pl_id.to_string(),
                    name,
                    description,
                    created_at,
                    tracks,
                });
            }
        }

        // History
        let mut history = Vec::new();
        {
            let mut stmt = conn
                .prepare(
                    "SELECT l.video_id, l.played_at, l.secs, s.song_json
                     FROM listens l
                     LEFT JOIN listen_songs s ON s.video_id = l.video_id
                     ORDER BY l.played_at DESC",
                )
                .map_err(|e| e.to_string())?;
            let rows = stmt
                .query_map([], |row| {
                    Ok((
                        row.get::<_, String>(0)?,
                        row.get::<_, i64>(1)?,
                        row.get::<_, i64>(2)?,
                        row.get::<_, Option<String>>(3)?,
                    ))
                })
                .map_err(|e| e.to_string())?;
            for r in rows {
                let (vid, played_at, secs, json) = r.map_err(|e| e.to_string())?;
                let track = track_from_song_json(&vid, json.as_deref());
                history.push(PortableHistoryEntry {
                    video_id: vid,
                    title: track.title,
                    played_at,
                    duration: secs,
                });
            }
        }

        Ok(PortableBackup {
            format: default_backup_format(),
            version: 2,
            exported_at: now_secs(),
            source: "desktop".to_string(),
            settings: None,
            liked_songs,
            speed_dial: Vec::new(),
            playlists,
            history,
        })
    }

    pub fn import_portable_backup(&self, backup: PortableBackup) -> Result<ImportBackupStats, String> {
        let mut conn = self.0.lock().map_err(|e| e.to_string())?;
        let tx = conn.transaction().map_err(|e| e.to_string())?;
        let now = now_secs();

        let mut liked_songs_added = 0usize;
        for track in &backup.liked_songs {
            let json = track_to_song_json(track);
            let changed = tx
                .execute(
                    "INSERT OR IGNORE INTO local_likes (video_id, song_json, updated_at) VALUES (?1, ?2, ?3)",
                    params![track.id, json, now],
                )
                .map_err(|e| e.to_string())?;
            liked_songs_added += changed;
        }

        let mut playlists_added = 0usize;
        let mut tracks_added = 0usize;
        for pl in &backup.playlists {
            let existing_id: Option<i64> = tx
                .query_row(
                    "SELECT id FROM local_playlists WHERE title = ?1 LIMIT 1",
                    params![pl.name],
                    |r| r.get(0),
                )
                .ok();
            let pl_id = match existing_id {
                Some(id) => id,
                None => {
                    let created = if pl.created_at > 0 { pl.created_at } else { now };
                    tx.execute(
                        "INSERT INTO local_playlists (title, description, created_at, updated_at) VALUES (?1, ?2, ?3, ?4)",
                        params![pl.name, pl.description, created, now],
                    )
                    .map_err(|e| e.to_string())?;
                    playlists_added += 1;
                    tx.last_insert_rowid()
                }
            };
            for track in &pl.tracks {
                let json = track_to_song_json(track);
                let changed = tx
                    .execute(
                        "INSERT OR IGNORE INTO local_playlist_tracks (playlist_id, video_id, song_json, added_at) VALUES (?1, ?2, ?3, ?4)",
                        params![pl_id, track.id, json, now],
                    )
                    .map_err(|e| e.to_string())?;
                tracks_added += changed;
            }
        }

        let mut history_added = 0usize;
        for entry in &backup.history {
            let exists: bool = tx
                .query_row(
                    "SELECT 1 FROM listens WHERE video_id = ?1 AND played_at = ?2 LIMIT 1",
                    params![entry.video_id, entry.played_at],
                    |_| Ok(true),
                )
                .unwrap_or(false);
            if !exists {
                tx.execute(
                    "INSERT INTO listens (video_id, played_at, secs) VALUES (?1, ?2, ?3)",
                    params![entry.video_id, entry.played_at, entry.duration],
                )
                .map_err(|e| e.to_string())?;
                history_added += 1;
            }
        }

        tx.commit().map_err(|e| e.to_string())?;
        Ok(ImportBackupStats {
            liked_songs_added,
            playlists_added,
            tracks_added,
            history_added,
            songs: liked_songs_added + tracks_added,
            playlists: playlists_added,
            listens: history_added,
        })
    }
}
