# ChorusDeck Database Architecture & Schema (`docs/DATABASE.md`)

## 1. Overview & Local-First Philosophy

ChorusDeck is built on a **local-first, account-free** architecture (see [ADR-001](file:///c:/Users/pushk/OneDrive/Desktop/limusic/docs/TECHNICAL_DECISIONS.md#adr-001) and [ADR-002](file:///c:/Users/pushk/OneDrive/Desktop/limusic/docs/TECHNICAL_DECISIONS.md#adr-002)). All user-generated artifacts — including custom playlists, track additions, playback listening history, audio preferences, and volume levels — persist locally on the user's workstation inside an embedded SQLite database:

- **Path:** `<app_data_dir>/chorusdeck.sqlite`
- **Engine:** `rusqlite` (bundled, compiled into the binary)
- **Concurrency & Locking:** Single-process access managed behind a thread-safe Rust `Mutex<Connection>`.
- **Journal Mode:** `WAL` (Write-Ahead Logging) via `PRAGMA journal_mode=WAL;` to eliminate locking contention between readers and writers.
- **Synchronous Mode:** `PRAGMA synchronous = NORMAL;`, ensuring high throughput on interactive events (volume sliding, queue modifications, track ticks) while maintaining complete database consistency across unexpected application exits.

---

## 2. Automatic Legacy Migration

To ensure existing users transitioning from Limusic do not lose their playlists, playlists tracks, or listening statistics:

1. On cold launch, `src-tauri/src/lib.rs` checks for `<data_dir>/chorusdeck.sqlite`.
2. If `chorusdeck.sqlite` does not exist but `<data_dir>/limusic.sqlite` is present, ChorusDeck copies `limusic.sqlite` to `chorusdeck.sqlite`.
3. If `<data_dir>/limusic.sqlite-wal` and `<data_dir>/limusic.sqlite-shm` exist, they are also safely copied alongside.
4. ChorusDeck then connects to `chorusdeck.sqlite`, cleans up all deprecated upstream tables (`accounts`, session cookies, authentication markers), and proceeds seamlessly.

---

## 3. Database Schema

### 3.1 `settings` (Key-Value Store)
Persists client-side preferences, UI configuration, device linkages, and hardware flags.

```sql
CREATE TABLE IF NOT EXISTS settings (
    key   TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
```

**Common Keys:**
- `volume`: Floating-point scalar (`0.0` - `1.0`).
- `repeat_mode`: Active repeat state (`"off"`, `"all"`, `"one"`).
- `shuffle`: Boolean indicator (`"true"` / `"false"`).
- `quality`: Preferred playback bitrate (`"Low"`, `"Medium"`, `"High"`).
- `lyrics_providers`: Comma-separated prioritized list of lyric sources (e.g. `lrclib,kugou,netease`).
- `local_folder_<hash>`: Registered local music library roots.

---

### 3.2 `local_playlists` & `local_playlist_tracks`
Stores user-curated local playlists independent of any streaming service accounts.

```sql
CREATE TABLE IF NOT EXISTS local_playlists (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    title       TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS local_playlist_tracks (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    playlist_id INTEGER NOT NULL,
    video_id    TEXT NOT NULL,
    song_json   TEXT NOT NULL,
    added_at    INTEGER NOT NULL,
    pos         INTEGER,
    UNIQUE (playlist_id, video_id)
);

CREATE INDEX IF NOT EXISTS local_playlist_tracks_video
    ON local_playlist_tracks(video_id);
```

- `song_json` holds the serialized `SongItem` struct (title, artists, album, duration, thumbnails) so playlists can be fully rendered offline without network round-trips.
- `pos` preserves user ordering across drag-and-drop operations.

---

### 3.3 `listens` & `listen_songs` (Play History & Stats)
Tracks user listening history for On Repeat generation, listening analytics, and temporal playback statistics.

```sql
CREATE TABLE IF NOT EXISTS listens (
    id        INTEGER PRIMARY KEY,
    video_id  TEXT NOT NULL,
    played_at INTEGER NOT NULL,
    secs      INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS listens_played_at ON listens(played_at);

CREATE TABLE IF NOT EXISTS listen_songs (
    video_id  TEXT PRIMARY KEY,
    song_json TEXT NOT NULL
);
```

- Each playback session accumulates listening seconds in `secs` (excluding pause and scrubbing durations).
- Metadata is normalized into `listen_songs` to prevent duplication while recording thousands of playback events.

---

### 3.4 `local_tracks` (Local Audio Scanner Index)
Indexes local offline audio files scanned from disk (MP3, FLAC, WAV, AAC, M4A, OGG, OPUS).

```sql
CREATE TABLE IF NOT EXISTS local_tracks (
    path          TEXT PRIMARY KEY,
    title         TEXT NOT NULL,
    artist        TEXT NOT NULL,
    album         TEXT NOT NULL,
    album_key     TEXT NOT NULL,
    album_artist  TEXT,
    track_no      INTEGER NOT NULL,
    duration_secs INTEGER NOT NULL,
    cover         TEXT,
    mtime         INTEGER NOT NULL,
    disc_no       INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS local_tracks_album ON local_tracks(album_key);
```

---

### 3.5 Disposable Caches (`stream_url_cache` & `lyrics_cache`)
Transient caches designed to accelerate playback response and eliminate redundant network queries.

```sql
CREATE TABLE IF NOT EXISTS stream_url_cache (
    video_id    TEXT PRIMARY KEY,
    url         TEXT NOT NULL,
    itag        INTEGER NOT NULL,
    expires_at  INTEGER NOT NULL,
    loudness_db REAL,
    is_video    INTEGER,
    ping_url    TEXT,
    ping_client TEXT,
    client      TEXT,
    is_episode  INTEGER
);

CREATE TABLE IF NOT EXISTS lyrics_cache (
    video_id   TEXT PRIMARY KEY,
    lyrics     TEXT,
    fetched_at INTEGER NOT NULL
);
```

---

### 3.6 `import_matches` (Third-Party Playlist Import Cache)
Caches entity mappings for external playlists (e.g. Spotify imports).

```sql
CREATE TABLE IF NOT EXISTS import_matches (
    key             TEXT PRIMARY KEY,
    video_id        TEXT,
    song_json       TEXT,
    tier            TEXT NOT NULL,
    candidates_json TEXT,
    manual          INTEGER NOT NULL DEFAULT 0,
    updated_at      INTEGER NOT NULL
);
```

---

## 4. Library Backup, Export & Import

ChorusDeck provides complete local data sovereignty through structured JSON library backups via the Rust backend:

- `export_library_json(&self) -> rusqlite::Result<String>`
- `import_library_json(&self, json_str: &str) -> Result<(), String>`

### Export JSON Format
```json
{
  "version": 1,
  "application": "ChorusDeck",
  "exported_at": 1700000000,
  "playlists": [
    {
      "title": "Acoustic Favorites",
      "description": "Chill acoustic deck tracks",
      "created_at": 1699900000,
      "updated_at": 1700000000,
      "tracks": [
        {
          "video_id": "kJQP7kiw5Fk",
          "song_json": "{\"title\":\"Despacito\",\"artists\":[{\"name\":\"Luis Fonsi\"}]}",
          "added_at": 1699900050,
          "pos": 0
        }
      ]
    }
  ],
  "listens": [
    {
      "video_id": "kJQP7kiw5Fk",
      "played_at": 1699950000,
      "secs": 220
    }
  ],
  "listen_songs": [
    {
      "video_id": "kJQP7kiw5Fk",
      "song_json": "{\"title\":\"Despacito\",\"artists\":[{\"name\":\"Luis Fonsi\"}]}"
    }
  ]
}
```

Imports are atomic and wrapped in SQLite transactions. Conflicting IDs are safely preserved or migrated to maintain foreign-key integrity without duplicating entries.
