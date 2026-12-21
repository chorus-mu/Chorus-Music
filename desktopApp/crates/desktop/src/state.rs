use std::collections::{HashMap, VecDeque};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::Arc;
use std::time::{Duration, Instant};

use core::cache::{CacheHit, SnapshotCache};
use core::vault::{AudioVault, DEFAULT_MAX_BYTES};
use innertube::{Clients, InnerTube, Session};
use serde::{Deserialize, Serialize};
use tokio::sync::{Mutex, Notify};

use crate::shell::ShellHandle;

const PREFETCH_BUDGET: usize = 30;
const PREFETCH_WINDOW: Duration = Duration::from_secs(60);
const STREAM_TTL_MARGIN_SECS: i64 = 60;

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct QueueSnapshot {
    pub items: Vec<serde_json::Value>,
    pub index: i64,
    pub repeat: String,
    pub shuffle: bool,
    pub autoplay: bool,
    pub continuation: Option<String>,
    pub volume: f64,
    pub position: f64,
    pub duration: f64,
    pub source_id: Option<String>,
    pub source_name: Option<String>,
}

pub struct AppState {
    pub shell: ShellHandle,
    pub it: InnerTube,
    pub clients: Clients,
    pub db: core::db::Db,
    pub cache: SnapshotCache,
    pub vault: AudioVault,
    pub player: Option<std::sync::Mutex<player::Player>>,
    pub taskbar: crate::taskbar::TaskbarState,
    pub video: crate::nativevideo::NativeVideoState,
    pub comments: crate::comments::CommentsState,
    pub integrations: crate::integrations::IntegrationsState,
    pub lt: crate::sync::LtSession,
    pub link: crate::sync::LinkSession,
    pub data_dir: PathBuf,
    pub cache_dir: PathBuf,
    pub queue: Mutex<QueueSnapshot>,
    stream_inflight: Mutex<HashMap<String, Arc<Notify>>>,
    page_inflight: Mutex<HashMap<String, Arc<Notify>>>,
    prefetch_budget: std::sync::Mutex<VecDeque<Instant>>,
    last_enqueued_next: Mutex<Option<(u64, String)>>,
    generation: AtomicU64,
    is_playing: AtomicBool,
    is_maximized: AtomicBool,
    is_fullscreen: AtomicBool,
}

impl AppState {
    pub fn new(shell: ShellHandle) -> Self {
        let data_dir = shell.data_dir();
        let cache_dir = shell.cache_dir();
        let _ = std::fs::create_dir_all(&data_dir);
        let _ = std::fs::create_dir_all(&cache_dir);
        let db = core::db::Db::open(&data_dir.join("chorus.db"))
            .expect("failed to open Chorus SQLite database");
        let cache = SnapshotCache::open(&cache_dir.join("cache.sqlite"))
            .expect("failed to open Chorus snapshot cache");
        let vault = AudioVault::open(cache_dir.join("audio"), DEFAULT_MAX_BYTES)
            .expect("failed to open Chorus audio vault");
        let lt_url = db
            .get_setting("sync_server_url")
            .or_else(|| db.get_setting("lt_server_url"))
            .unwrap_or_default();
        let device_id = db.get_setting("sync_device_id").unwrap_or_else(|| {
            let id = crate::sync::random_device_id();
            db.set_setting("sync_device_id", &id);
            id
        });
        let device_name = db
            .get_setting("sync_device_name")
            .filter(|s| !s.trim().is_empty())
            .unwrap_or_else(crate::sync::default_device_name);
        let lt = crate::sync::LtSession::new(shell.clone(), lt_url.clone());
        let link = crate::sync::LinkSession::new(shell.clone(), lt_url.clone(), device_id, device_name);
        if let Some(secret) = db.get_setting("device_link_secret").filter(|s| s.len() >= 16) {
            link.connect_with_secret(secret, &lt_url);
        }
        let taskbar = crate::taskbar::TaskbarState::new();
        let video = crate::nativevideo::NativeVideoState::new();
        let comments = crate::comments::CommentsState::new();
        let integrations = crate::integrations::IntegrationsState::new(lt_url);
        let player = match player::Player::new(&cache_dir.to_string_lossy()) {
            Ok(p) => {
                eprintln!("[player] libmpv initialized OK");
                // Restore persisted 10-band EQ with auto-preamp headroom on startup.
                let eq_on = db.get_setting("eq_enabled").map(|v| v == "true").unwrap_or(false);
                if eq_on {
                    let auto_preamp = db.get_setting("eq_auto_preamp").map(|v| v != "false").unwrap_or(true);
                    let user_preamp = db
                        .get_setting("eq_preamp_db")
                        .and_then(|v| v.parse::<f64>().ok())
                        .unwrap_or(0.0)
                        .clamp(-18.0, 12.0);
                    let mut bands = [0.0f64; 10];
                    if let Some(raw) = db.get_setting("eq_bands") {
                        if let Ok(parsed) = serde_json::from_str::<Vec<f64>>(&raw) {
                            for (i, v) in parsed.iter().take(10).enumerate() {
                                bands[i] = v.clamp(-12.0, 12.0);
                            }
                        }
                    }
                    let eff_preamp = if auto_preamp {
                        let max_boost = bands.iter().copied().fold(0.0f64, f64::max);
                        let overlap = if bands.iter().filter(|&&b| b > 1.0).count() >= 2 { 1.0 } else { 0.0 };
                        user_preamp.min((-(max_boost + overlap)).max(-18.0))
                    } else {
                        user_preamp
                    };
                    let _ = p.set_eq(true, eff_preamp, bands);
                }
                Some(std::sync::Mutex::new(p))
            }
            Err(e) => {
                eprintln!("[player] libmpv init FAILED: {e}");
                None
            }
        };
        let it = InnerTube::new(Session::default(), None)
            .expect("failed to initialize InnerTube HTTP client");
        let clients = Clients::bundled();
        let autoplay = db
            .get_setting("autoplay")
            .map(|v| v != "false")
            .unwrap_or(true);
        let queue = Mutex::new(QueueSnapshot {
            items: Vec::new(),
            index: -1,
            repeat: "off".to_string(),
            shuffle: false,
            autoplay,
            continuation: None,
            volume: 100.0,
            position: 0.0,
            duration: 0.0,
            source_id: None,
            source_name: None,
        });
        Self {
            shell,
            it,
            clients,
            db,
            cache,
            vault,
            player,
            taskbar,
            video,
            comments,
            integrations,
            lt,
            link,
            data_dir,
            cache_dir,
            queue,
            stream_inflight: Mutex::new(HashMap::new()),
            page_inflight: Mutex::new(HashMap::new()),
            prefetch_budget: std::sync::Mutex::new(VecDeque::new()),
            last_enqueued_next: Mutex::new(None),
            generation: AtomicU64::new(0),
            is_playing: AtomicBool::new(false),
            is_maximized: AtomicBool::new(false),
            is_fullscreen: AtomicBool::new(false),
        }
    }

    pub async fn emit_queue(&self) {
        let q = self.queue.lock().await;
        self.shell.emit(
            "queue-changed",
            &serde_json::json!({
                "items": q.items,
                "currentIndex": q.index.max(0),
                "shuffle": q.shuffle,
                "repeat": q.repeat,
                "autoplay": q.autoplay,
                "continuation": q.continuation,
                "sourceId": q.source_id,
                "sourceName": q.source_name,
            }),
        );
    }

    pub async fn emit_playback(&self) {
        let q = self.queue.lock().await;
        let current = if q.index >= 0 {
            q.items.get(q.index as usize).cloned()
        } else {
            None
        };
        if let Some(item) = current {
            let video_id = item
                .get("video_id")
                .or_else(|| item.get("videoId"))
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .to_string();
            let title = item
                .get("title")
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .to_string();
            let artists = item
                .get("artists")
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .to_string();
            let artist_id = item
                .get("artist_id")
                .or_else(|| item.get("artistId"))
                .and_then(|v| v.as_str())
                .map(|s| s.to_string());
            let artist_runs = item
                .get("artist_runs")
                .or_else(|| item.get("artistRuns"))
                .cloned();
            let thumbnail = item
                .get("thumbnail")
                .and_then(|v| v.as_str())
                .map(|s| s.to_string());
            let duration = item
                .get("duration")
                .and_then(|v| v.as_str())
                .map(|s| s.to_string());
            let album = item
                .get("album")
                .and_then(|v| v.as_str())
                .map(|s| s.to_string());
            self.shell.emit(
                "now-playing",
                &serde_json::json!({
                    "videoId": video_id,
                    "title": title,
                    "artists": artists,
                    "artistId": artist_id,
                    "artistRuns": artist_runs,
                    "thumbnail": thumbnail,
                    "duration": duration,
                    "album": album,
                    "streamClient": "desktop-stub",
                }),
            );
        }
        let state_str = if self.is_playing() { "playing" } else { "paused" };
        self.shell.emit("playback-state", &state_str);
        self.shell
            .emit("position", &serde_json::json!({ "position": q.position }));
        self.shell
            .emit("duration", &serde_json::json!({ "duration": q.duration }));
    }

    pub fn is_maximized(&self) -> bool {
        self.is_maximized.load(Ordering::Relaxed)
    }

    pub fn set_maximized(&self, maximized: bool) {
        self.is_maximized.store(maximized, Ordering::Relaxed);
    }

    pub fn is_fullscreen(&self) -> bool {
        self.is_fullscreen.load(Ordering::Relaxed)
    }

    pub fn set_fullscreen(&self, fullscreen: bool) {
        self.is_fullscreen.store(fullscreen, Ordering::Relaxed);
    }

    pub fn is_playing(&self) -> bool {
        self.is_playing.load(Ordering::Relaxed)
    }

    pub fn set_playing(&self, playing: bool) {
        self.is_playing.store(playing, Ordering::Relaxed);
        self.taskbar.set_playing(playing);
        let state_str = if playing { "playing" } else { "paused" };
        self.shell.emit("playback-state", &state_str);
    }

    pub fn bump_generation(&self) -> u64 {
        self.generation.fetch_add(1, Ordering::Relaxed) + 1
    }

    pub fn generation(&self) -> u64 {
        self.generation.load(Ordering::Relaxed)
    }
    fn proxy_url(url: &str, headers: &std::collections::HashMap<String, String>) -> String {
        if !(url.starts_with("http://") || url.starts_with("https://")) {
            return url.to_owned();
        }
        core::audioproxy::start();
        core::audioproxy::register(url, headers).unwrap_or_else(|| url.to_owned())
    }

    async fn validate_stream(
        url: &str,
        headers: &std::collections::HashMap<String, String>,
        content_length: Option<u64>,
    ) -> bool {
        let range = match content_length.filter(|&n| n > 0) {
            Some(len) => format!("bytes={}-{}", len.saturating_sub(256), len - 1),
            None => "bytes=0-1023".to_owned(),
        };
        let mut req = core::http::client()
            .get(url)
            .header("Range", &range)
            .header("Accept-Encoding", "identity")
            .timeout(Duration::from_secs(5));
        for (k, v) in headers {
            req = req.header(k.as_str(), v.as_str());
        }
        match req.send().await {
            Ok(r) if r.status().is_success() => true,
            Ok(r) => {
                eprintln!("[player] probe HTTP {} for range={range}", r.status());
                false
            }
            Err(e) => {
                eprintln!("[player] probe err={e} for range={range}");
                false
            }
        }
    }

    fn url_content_length(url: &str) -> Option<u64> {
        url.split('?')
            .nth(1)?
            .split('&')
            .find_map(|p| p.strip_prefix("clen="))
            .and_then(|v| v.parse::<u64>().ok())
            .filter(|&n| n > 0)
    }

    pub async fn resolve_stream(&self, video_id: &str) -> Result<(String, Option<f64>, String), String> {
        if let Some((path, loudness)) = self.vault.find(video_id) {
            return Ok((path.to_string_lossy().into_owned(), loudness, "vault".to_string()));
        }
        loop {
            let now = core::db::now_secs();
            if let Some(hit) = self.db.get_stream(video_id, now + STREAM_TTL_MARGIN_SECS) {
                let profile = innertube::PlayerClientProfile::for_stream_url(&hit.url);
                let headers = profile.media_headers();
                let len = Self::url_content_length(&hit.url);
                if Self::validate_stream(&hit.url, &headers, len).await {
                    return Ok((hit.url, hit.loudness_db, "cache".to_string()));
                }
                eprintln!("[player] cached URL refused for {video_id} (profile={}), evicting", profile.client_name);
                self.db.evict_stream(video_id);
            }

            let wait_for = {
                let mut inflight = self.stream_inflight.lock().await;
                if let Some(notify) = inflight.get(video_id) {
                    Some(Arc::clone(notify))
                } else {
                    inflight.insert(video_id.to_owned(), Arc::new(Notify::new()));
                    None
                }
            };

            if let Some(notify) = wait_for {
                notify.notified().await;
                continue;
            }

            let result = {
                let mut last_err = String::new();
                let mut found: Option<(String, Option<f64>, String)> = None;

                if self.it.visitor_data().is_none() {
                    if let Ok(Ok(vd)) = tokio::time::timeout(
                        Duration::from_secs(5),
                        self.it.fetch_visitor_data(),
                    )
                    .await
                    {
                        self.it.set_visitor_data(Some(vd));
                    }
                }

                let direct_keys = [
                    "VISIONOS",
                    "VISIONOS_1_02",
                    "ANDROID_VR_1_65_10",
                    "ANDROID_VR_1_43_32",
                    "IOS_MUSIC",
                    "TVHTML5_SIMPLY",
                    "TVHTML5",
                    "WEB",
                    "WEB_CREATOR",
                ];
                for key in direct_keys {
                    let Some(client) = self.clients.get(key) else {
                        continue;
                    };
                    match tokio::time::timeout(
                        Duration::from_secs(6),
                        self.it.player(client, video_id, None, None, None),
                    )
                    .await
                    {
                        Ok(Ok(resp)) => {
                            if !resp.playability_status.is_ok() {
                                eprintln!(
                                    "[player] direct {key} unplayable for {video_id}: {} ({:?})",
                                    resp.playability_status.status,
                                    resp.playability_status.reason
                                );
                                continue;
                            }
                            let loudness = resp
                                .player_config
                                .as_ref()
                                .and_then(|c| c.audio_config.as_ref())
                                .and_then(|a| a.loudness_db);
                            if let Some(fmt) = resp
                                .streaming_data
                                .as_ref()
                                .and_then(|sd| innertube::find_format(sd, innertube::AudioQuality::High))
                            {
                                if let Some(url) = fmt.url.clone().filter(|u| !u.is_empty()) {
                                    let profile = innertube::PlayerClientProfile::for_stream_url(&url);
                                    let headers = profile.media_headers();
                                    let len = fmt
                                        .content_length
                                        .as_deref()
                                        .and_then(|v| v.parse::<u64>().ok())
                                        .or_else(|| Self::url_content_length(&url));
                                    if Self::validate_stream(&url, &headers, len).await {
                                        eprintln!(
                                            "[player] direct {key} OK for {video_id} itag={} profile={}",
                                            fmt.itag, profile.client_name
                                        );
                                        let row = core::db::CachedStream {
                                            url: url.clone(),
                                            itag: fmt.itag as i64,
                                            expires_at: core::db::now_secs() + 3600,
                                            loudness_db: loudness,
                                            client: Some(key.to_string()),
                                            is_video: None,
                                            is_episode: None,
                                            ping_url: None,
                                            ping_client: None,
                                        };
                                        self.db.put_stream(video_id, &row, core::db::now_secs());
                                        found = Some((url, loudness, key.to_string()));
                                        break;
                                    }
                                    eprintln!(
                                        "[player] direct {key} REFUSED probe for {video_id} itag={} profile={}",
                                        fmt.itag, profile.client_name
                                    );
                                    last_err = format!("direct {key} stream refused probe");
                                } else {
                                    eprintln!(
                                        "[player] direct {key} returned no direct URL for {video_id} (itag={})",
                                        fmt.itag
                                    );
                                }
                            }
                        }
                        Ok(Err(err)) => {
                            eprintln!("[player] direct {key} error for {video_id}: {err}");
                            last_err = err.to_string();
                        }
                        Err(_) => {
                            eprintln!("[player] direct {key} timed out for {video_id}");
                            last_err = format!("direct {key} timed out");
                        }
                    }
                }

                if found.is_none() {
                    match tokio::time::timeout(
                        Duration::from_secs(16),
                        innertube::rustypipe_fallback::resolve_candidates(video_id, true),
                    )
                    .await
                    {
                        Ok(Ok(candidates)) => {
                            for cand in candidates {
                                let profile = innertube::PlayerClientProfile::for_stream_url(&cand.url);
                                let headers = profile.media_headers();
                                let len = if cand.size > 0 {
                                    Some(cand.size)
                                } else {
                                    Self::url_content_length(&cand.url)
                                };
                                let loudness = cand.loudness_db.map(|v| v as f64);
                                if Self::validate_stream(&cand.url, &headers, len).await {
                                    eprintln!(
                                        "[player] rustypipe OK for {video_id} itag={} profile={}",
                                        cand.itag, profile.client_name
                                    );
                                    let row = core::db::CachedStream {
                                        url: cand.url.clone(),
                                        itag: cand.itag as i64,
                                        expires_at: core::db::now_secs() + 3600,
                                        loudness_db: loudness,
                                        client: Some("rustypipe".to_string()),
                                        is_video: None,
                                        is_episode: None,
                                        ping_url: None,
                                        ping_client: None,
                                    };
                                    self.db.put_stream(video_id, &row, core::db::now_secs());
                                    found = Some((cand.url, loudness, "rustypipe".to_string()));
                                    break;
                                }
                                eprintln!(
                                    "[player] rustypipe REFUSED probe for {video_id} itag={} profile={}",
                                    cand.itag, profile.client_name
                                );
                                last_err = format!("Stream refused probe for {video_id}");
                            }
                        }
                        Ok(Err(err)) => {
                            eprintln!("[player] rustypipe FAILED for {video_id}: {err}");
                            last_err = err.to_string();
                        }
                        Err(_) => {
                            last_err = "rustypipe resolve timed out".to_string();
                        }
                    }
                }
                found.ok_or_else(|| {
                    if last_err.is_empty() {
                        format!("No playable stream found for {video_id}")
                    } else {
                        last_err
                    }
                })
            };

            if let Some(notify) = self.stream_inflight.lock().await.remove(video_id) {
                notify.notify_waiters();
            }
            return result;
        }
    }

    pub fn seed_radio_queue(self: &Arc<Self>, seed_video_id: String, expected_gen: u64) {
        if seed_video_id.is_empty() {
            return;
        }
        let this = Arc::clone(self);
        tokio::spawn(async move {
            let Some(client) = this.clients.get(innertube::MAIN_CLIENT) else {
                return;
            };
            let rd_playlist = format!("RDAMVM{seed_video_id}");
            let mut next_res = None;
            for attempt in 0..3 {
                let playlist = if attempt < 2 {
                    Some(rd_playlist.as_str())
                } else {
                    None
                };
                match tokio::time::timeout(
                    Duration::from_secs(10),
                    this.it.next(client, Some(&seed_video_id), playlist),
                )
                .await
                {
                    Ok(Ok(res)) if res.items.len() > 1 => {
                        next_res = Some(res);
                        break;
                    }
                    Ok(Ok(res)) => {
                        if next_res.is_none() {
                            next_res = Some(res);
                        }
                    }
                    Ok(Err(e)) => {
                        eprintln!("[queue] radio seed attempt {} failed for {seed_video_id}: {e}", attempt + 1);
                    }
                    Err(_) => {
                        eprintln!("[queue] radio seed attempt {} timed out for {seed_video_id}", attempt + 1);
                    }
                }
            }
            let Some(res) = next_res else {
                return;
            };
            if this.generation() != expected_gen {
                return;
            }
            let appended = {
                let mut q = this.queue.lock().await;
                if !q.autoplay {
                    return;
                }
                let mut existing: std::collections::HashSet<String> = q
                    .items
                    .iter()
                    .filter_map(|i| {
                        i.get("video_id")
                            .or_else(|| i.get("videoId"))
                            .and_then(|v| v.as_str())
                            .map(str::to_owned)
                    })
                    .collect();
                let mut added = 0usize;
                for song in res.items {
                    if song.video_id.is_empty() || !existing.insert(song.video_id.clone()) {
                        continue;
                    }
                    if let Ok(mut val) = serde_json::to_value(song) {
                        if let Some(obj) = val.as_object_mut() {
                            obj.insert("autoplay".to_string(), serde_json::Value::Bool(true));
                        }
                        q.items.push(val);
                        added += 1;
                    }
                }
                if res.continuation.is_some() {
                    q.continuation = res.continuation;
                }
                added
            };
            if appended > 0 {
                eprintln!("[queue] seeded {appended} autoplay tracks behind {seed_video_id}");
                this.emit_queue().await;
                this.schedule_prefetch_next(expected_gen);
            }
        });
    }

    pub fn extend_queue_if_needed(self: &Arc<Self>) {
        let this = Arc::clone(self);
        tokio::spawn(async move {
            let (seed, expected_gen) = {
                let q = this.queue.lock().await;
                if !q.autoplay || q.items.is_empty() || q.index < 0 {
                    return;
                }
                let remaining = q.items.len() as i64 - 1 - q.index;
                if remaining >= 4 {
                    return;
                }
                let last_vid = q
                    .items
                    .last()
                    .and_then(|i| i.get("video_id").or_else(|| i.get("videoId")))
                    .and_then(|v| v.as_str())
                    .map(str::to_owned);
                let Some(vid) = last_vid.filter(|s| !s.is_empty()) else {
                    return;
                };
                (vid, this.generation())
            };
            this.seed_radio_queue(seed, expected_gen);
        });
    }

    pub fn warm_stream(self: &Arc<Self>, video_id: String) {
        if video_id.is_empty() || !self.afford_prefetch() {
            return;
        }
        let this = Arc::clone(self);
        tokio::spawn(async move {
            let _ = this.resolve_stream(&video_id).await;
        });
    }

    pub fn afford_prefetch(&self) -> bool {
        let Ok(mut budget) = self.prefetch_budget.lock() else {
            return false;
        };
        let now = Instant::now();
        while budget
            .front()
            .is_some_and(|at| now.duration_since(*at) >= PREFETCH_WINDOW)
        {
            budget.pop_front();
        }
        if budget.len() >= PREFETCH_BUDGET {
            return false;
        }
        budget.push_back(now);
        true
    }

    pub fn schedule_prefetch_next(self: &Arc<Self>, expected_gen: u64) {
        let this = Arc::clone(self);
        tokio::spawn(async move {
            tokio::time::sleep(Duration::from_millis(1200)).await;
            if this.generation() != expected_gen {
                return;
            }
            let next_vid = {
                let q = this.queue.lock().await;
                if q.items.is_empty() || q.index < 0 {
                    return;
                }
                let next_idx = if q.repeat == "one" {
                    return;
                } else if q.index + 1 < q.items.len() as i64 {
                    (q.index + 1) as usize
                } else if q.repeat == "all" && q.items.len() > 1 {
                    0
                } else {
                    return;
                };
                q.items
                    .get(next_idx)
                    .and_then(|item| item.get("video_id").or_else(|| item.get("videoId")))
                    .and_then(|v| v.as_str())
                    .map(|s| s.to_owned())
            };
            let Some(next_vid) = next_vid.filter(|s| !s.is_empty()) else {
                return;
            };
            let Ok((url, _gain, _client)) = this.resolve_stream(&next_vid).await else {
                return;
            };
            if this.generation() != expected_gen {
                return;
            }
            let already = {
                let guard = this.last_enqueued_next.lock().await;
                guard.as_ref().is_some_and(|(g, id)| *g == expected_gen && id == &next_vid)
            };
            if already {
                return;
            }
            let empty_headers = std::collections::HashMap::new();
            let proxied = Self::proxy_url(&url, &empty_headers);
            let enqueued = this
                .player
                .as_ref()
                .and_then(|p| p.lock().ok())
                .is_some_and(|guard| guard.enqueue(&proxied).is_ok());
            if enqueued {
                *this.last_enqueued_next.lock().await = Some((expected_gen, next_vid));
            }
        });
    }

    pub async fn cached_or_fetch<F, Fut>(
        self: &Arc<Self>,
        key: String,
        fresh_ttl: Duration,
        max_stale: Duration,
        fetch: F,
    ) -> Result<serde_json::Value, String>
    where
        F: FnOnce() -> Fut + Send + 'static,
        Fut: std::future::Future<Output = Result<serde_json::Value, String>> + Send + 'static,
    {
        match self.cache.get(&key, fresh_ttl, max_stale) {
            CacheHit::Fresh(val) => return Ok(val),
            CacheHit::Stale(val) => {
                let this = Arc::clone(self);
                let refresh_key = key.clone();
                tokio::spawn(async move {
                    let _ = this.fetch_dedup(refresh_key, true, fetch).await;
                });
                return Ok(val);
            }
            CacheHit::Miss => {}
        }
        self.fetch_dedup(key, false, fetch).await
    }

    async fn fetch_dedup<F, Fut>(
        &self,
        key: String,
        notify_ui: bool,
        fetch: F,
    ) -> Result<serde_json::Value, String>
    where
        F: FnOnce() -> Fut + Send + 'static,
        Fut: std::future::Future<Output = Result<serde_json::Value, String>> + Send + 'static,
    {
        let wait_for = {
            let mut inflight = self.page_inflight.lock().await;
            if let Some(notify) = inflight.get(&key) {
                Some(Arc::clone(notify))
            } else {
                inflight.insert(key.clone(), Arc::new(Notify::new()));
                None
            }
        };

        if let Some(notify) = wait_for {
            notify.notified().await;
            if let CacheHit::Fresh(val) | CacheHit::Stale(val) =
                self.cache.get(&key, Duration::from_secs(3600), Duration::from_secs(86400))
            {
                return Ok(val);
            }
        }

        let started_at = SnapshotCache::now_secs();
        let res = fetch().await;
        if let Ok(ref val) = res {
            self.cache.put_newer(&key, val.clone(), started_at);
            if notify_ui {
                self.shell
                    .emit("cache-updated", &serde_json::json!({ "key": key }));
            }
        }
        if let Some(notify) = self.page_inflight.lock().await.remove(&key) {
            notify.notify_waiters();
        }
        res
    }

    pub async fn start_current(self: &std::sync::Arc<Self>) {
        let generation = self.generation();
        let (video_id, volume) = {
            let mut q = self.queue.lock().await;
            let Some(item) = (q.index >= 0)
                .then(|| q.items.get(q.index as usize))
                .flatten()
            else {
                return;
            };
            let vid = item
                .get("video_id")
                .or_else(|| item.get("videoId"))
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .to_string();
            q.position = 0.0;
            q.duration = 0.0;
            (vid, q.volume)
        };
        if video_id.is_empty() {
            return;
        }
        // Broadcast track change to Listen Together (host) and Device Link (active player / takeover).
        {
            let q = self.queue.lock().await;
            if let Some(item) = (q.index >= 0)
                .then(|| q.items.get(q.index as usize))
                .flatten()
            {
                let title = item.get("title").and_then(|v| v.as_str()).unwrap_or("").to_string();
                let artist = item
                    .get("artists")
                    .or_else(|| item.get("subtitle"))
                    .and_then(|v| v.as_str())
                    .unwrap_or("")
                    .to_string();
                let thumbnail = item
                    .get("thumbnail")
                    .and_then(|v| v.as_str())
                    .map(str::to_owned);
                let duration_ms = item
                    .get("duration")
                    .and_then(|v| v.as_f64())
                    .map(|d| (d * 1000.0) as i64)
                    .unwrap_or(0);
                let mut pb = listen_protocol::Playback::at(listen_protocol::PlaybackKind::ChangeTrack, 0);
                pb.playing = true;
                pb.track = Some(listen_protocol::Track {
                    id: video_id.clone(),
                    title,
                    artist,
                    thumbnail,
                    duration_ms,
                    queued_by: None,
                });
                self.lt.broadcast_playback(pb.clone());
                self.link.publish_playback(pb);
            }
        }
        self.shell
            .emit("position", &serde_json::json!({ "position": 0.0 }));
        self.shell
            .emit("duration", &serde_json::json!({ "duration": 0.0 }));

        let this = std::sync::Arc::clone(self);
        tokio::spawn(async move {
            let (url, gain_db, stream_client) = match this.resolve_stream(&video_id).await {
                Ok(v) => v,
                Err(err) => {
                    eprintln!("[player] resolve FAILED for {video_id}: {err}");
                    if this.generation() == generation {
                        this.set_playing(false);
                    }
                    this.shell.emit(
                        "playback-error",
                        &serde_json::json!({ "message": err }),
                    );
                    return;
                }
            };

            if this.generation() != generation {
                return;
            }

            let is_remote = url.starts_with("http://") || url.starts_with("https://");
            let headers = if is_remote {
                let profile = innertube::PlayerClientProfile::for_stream_url(&url);
                eprintln!(
                    "[player] loading {video_id} via {stream_client} (profile={} ua_len={})",
                    profile.client_name,
                    profile.user_agent.len()
                );
                profile.media_headers()
            } else {
                eprintln!("[player] loading {video_id} from local vault");
                std::collections::HashMap::new()
            };
            let proxied = if is_remote {
                Self::proxy_url(&url, &headers)
            } else {
                url.clone()
            };
            let use_proxy = proxied != url;
            let load_headers = if use_proxy {
                std::collections::HashMap::new()
            } else {
                headers.clone()
            };
            let load_err = if let Some(p) = &this.player {
                let start: Option<f64> = None;
                match p.lock() {
                    Ok(guard) => {
                        let _ = guard.set_volume(volume as i64);
                        match guard.load(&proxied, &load_headers, gain_db, start, false) {
                            Ok(()) => {
                                let _ = guard.play();
                                None
                            }
                            Err(err) if use_proxy => {
                                eprintln!("[player] proxy load failed ({err}), retrying direct URL for {video_id}");
                                match guard.load(&url, &headers, gain_db, start, false) {
                                    Ok(()) => {
                                        let _ = guard.play();
                                        None
                                    }
                                    Err(err2) => Some(err2.to_string()),
                                }
                            }
                            Err(err) => Some(err.to_string()),
                        }
                    }
                    Err(e) => Some(e.to_string()),
                }
            } else {
                Some("Audio player (libmpv) is not initialized".to_string())
            };
            if let Some(msg) = load_err {
                eprintln!("[player] mpv load FAILED for {video_id}: {msg}");
                this.set_playing(false);
                this.shell.emit(
                    "playback-error",
                    &serde_json::json!({ "message": msg }),
                );
                return;
            }

            if stream_client != "vault" && (url.starts_with("http://") || url.starts_with("https://")) {
                let vault = this.vault.clone();
                let vid = video_id.clone();
                let dl_url = url.clone();
                let gen_check = Arc::clone(&this);
                tokio::spawn(async move {
                    tokio::time::sleep(Duration::from_secs(2)).await;
                    if gen_check.generation() == generation {
                        let _ = vault.cache_from_url(&vid, &dl_url, gain_db).await;
                    }
                });
            }

            this.schedule_prefetch_next(generation);

            let q = this.queue.lock().await;
            if let Some(item) = (q.index >= 0)
                .then(|| q.items.get(q.index as usize))
                .flatten()
            {
                let title = item.get("title").and_then(|v| v.as_str()).unwrap_or("");
                let artists = item.get("artists").and_then(|v| v.as_str()).unwrap_or("");
                let artist_id = item
                    .get("artist_id")
                    .or_else(|| item.get("artistId"))
                    .and_then(|v| v.as_str());
                let artist_runs = item
                    .get("artist_runs")
                    .or_else(|| item.get("artistRuns"));
                let thumbnail = item.get("thumbnail").and_then(|v| v.as_str());
                let duration = item.get("duration").and_then(|v| v.as_str());
                let album = item.get("album").and_then(|v| v.as_str());
                this.shell.emit(
                    "now-playing",
                    &serde_json::json!({
                        "videoId": video_id,
                        "title": title,
                        "artists": artists,
                        "artistId": artist_id,
                        "artistRuns": artist_runs,
                        "thumbnail": thumbnail,
                        "duration": duration,
                        "album": album,
                        "streamClient": stream_client,
                    }),
                );
            }
        });
    }

    pub fn spawn_player_events(self: &std::sync::Arc<Self>) {
        let Some(p) = &self.player else {
            return;
        };
        let rx = p.lock().ok().and_then(|mut guard| {
            // Take events using a small helper if available
            guard.take_events()
        });
        let Some(mut rx) = rx else {
            return;
        };
        let this = std::sync::Arc::clone(self);
        let tick_this = std::sync::Arc::clone(self);
        tokio::spawn(async move {
            let mut last_dur = -1.0f64;
            let mut last_pos = -1.0f64;
            let mut interval = tokio::time::interval(Duration::from_millis(250));
            loop {
                interval.tick().await;
                if !tick_this.is_playing() {
                    continue;
                }
                let (pos, dur) = match tick_this.player.as_ref().and_then(|p| p.lock().ok()) {
                    Some(guard) => (guard.clock(), guard.duration()),
                    None => continue,
                };
                if let Some(d) = dur {
                    if (d - last_dur).abs() > 0.05 {
                        last_dur = d;
                        tick_this.queue.lock().await.duration = d;
                        tick_this
                            .shell
                            .emit("duration", &serde_json::json!({ "duration": d }));
                    }
                }
                if let Some(p) = pos.filter(|p| p.is_finite() && *p >= 0.0) {
                    if (p - last_pos).abs() > 0.05 {
                        last_pos = p;
                        let d = {
                            let mut q = tick_this.queue.lock().await;
                            q.position = p;
                            q.duration
                        };
                        tick_this.taskbar.set_progress(p, d);
                        tick_this
                            .shell
                            .emit("position", &serde_json::json!({ "position": p }));
                    }
                }
            }
        });
        tokio::spawn(async move {
            while let Some(ev) = rx.recv().await {
                match ev {
                    player::PlayerEvent::Position(pos) => {
                        let dur = {
                            let mut q = this.queue.lock().await;
                            q.position = pos;
                            q.duration
                        };
                        this.taskbar.set_progress(pos, dur);
                        this.shell
                            .emit("position", &serde_json::json!({ "position": pos }));
                    }
                    player::PlayerEvent::Duration(dur) => {
                        let mut q = this.queue.lock().await;
                        q.duration = dur;
                        drop(q);
                        this.shell
                            .emit("duration", &serde_json::json!({ "duration": dur }));
                    }
                    player::PlayerEvent::Playing(playing) => {
                        this.set_playing(playing);
                    }
                    player::PlayerEvent::TrackEnded => {
                        let advance = {
                            let mut q = this.queue.lock().await;
                            if q.repeat == "one" {
                                q.position = 0.0;
                                true
                            } else if q.index + 1 < q.items.len() as i64 {
                                q.index += 1;
                                q.position = 0.0;
                                true
                            } else if q.repeat == "all" && !q.items.is_empty() {
                                q.index = 0;
                                q.position = 0.0;
                                true
                            } else {
                                false
                            }
                        };
                        if advance {
                            this.bump_generation();
                            this.emit_queue().await;
                            this.emit_playback().await;
                            this.start_current().await;
                        } else {
                            this.set_playing(false);
                        }
                    }
                    player::PlayerEvent::TrackFailed(msg) | player::PlayerEvent::Error(msg) => {
                        eprintln!("[player] TrackFailed/Error: {msg}");
                        let failed_vid = {
                            let q = this.queue.lock().await;
                            (q.index >= 0)
                                .then(|| q.items.get(q.index as usize))
                                .flatten()
                                .and_then(|i| i.get("video_id").or_else(|| i.get("videoId")))
                                .and_then(|v| v.as_str())
                                .map(str::to_owned)
                        };
                        if let Some(vid) = failed_vid {
                            this.db.evict_stream(&vid);
                        }
                        this.set_playing(false);
                        this.shell.emit(
                            "playback-error",
                            &serde_json::json!({ "message": msg }),
                        );
                    }
                    _ => {}
                }
            }
        });
    }
}
