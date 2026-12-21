//! App state: transport, player, db, and the queue/playback manager. context/11.

use std::collections::hash_map::DefaultHasher;
use std::collections::HashSet;
use std::hash::{Hash, Hasher};
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::time::Duration;

use std::sync::Arc;

use innertube::{
    AudioQuality, BlockList, Clients, InnerTube, SongItem,
    MAIN_CLIENT,
};
use karaoke::cache::PinSlot;
use listen_protocol::{Playback, PlaybackKind, RemoteAction, Track};
use player::Player;
use tauri::{AppHandle, Emitter, Manager};
use tokio::sync::Mutex;

use crate::db::{now_secs, Db};
use crate::devicelink::{LinkCommand, LinkSession, Publish, RemoteView};
use crate::discord::DiscordHandle;
use crate::listentogether::{LtSession, SyncCommand};
use crate::media::MediaHandle;
use crate::orchestrator::{Orchestrator, PlaybackData, PlaybackPing, ResolveError};

pub const ON_REPEAT_ID: &str = "LIMUSIC_ON_REPEAT";
pub const ON_REPEAT_WINDOW_SECS: i64 = 30 * 24 * 60 * 60;
/// How many songs it holds.
pub const ON_REPEAT_LIMIT: usize = 20;

pub const LOCAL_PLAYLIST_PREFIX: &str = "LOCALPLAYLIST:";

pub fn is_local_playlist(id: &str) -> bool {
    id.starts_with(LOCAL_PLAYLIST_PREFIX)
}

/// One play as it is being heard. See `AppState::hear`.
#[derive(Default)]
struct Listen {
    /// Its `listens` row, from the moment it counts as a play (the latch in `on_position`).
    row: Option<i64>,
    /// Seconds actually heard, and how many of them the row has.
    heard: f64,
    saved: f64,
    /// The previous position tick, which the next one is measured against.
    last_pos: Option<f64>,
}


const AUTO_PAUSE_DELAY: Duration = Duration::from_secs(1);
const AUTO_RESUME_DELAY: Duration = Duration::from_secs(10);

pub struct AppState {
    pub it: InnerTube,
    pub clients: Clients,
    pub player: Player,
    pub db: Arc<Db>,
    pub app: AppHandle,
    pub orchestrator: Arc<Orchestrator>,
    /// Listen Together session (context/19). Drives host broadcasts + guest gating.
    pub lt: Arc<LtSession>,
    // Serialize effect commands with the room's tempo reset, including requests already pending.
    playback_effects: Mutex<()>,
    /// Device link: the phone as a remote, and Continue here (`crate::devicelink`).
    pub link: Arc<LinkSession>,
    /// mpv's on-disk audio cache dir (context/14) — wiped by the settings "Clear caches" action.
    cache_dir: std::path::PathBuf,
    /// OS media integration (MPRIS/SMTC/NowPlaying). `None` if it failed to init. context/16.
    media: Option<MediaHandle>,
    discord: Option<DiscordHandle>,
    pub lastfm: crate::lastfm::LastfmHandle,
    queue: Mutex<QueueState>,
    generation: AtomicU64,
    pub rate_epoch: AtomicU64,
    pub comments: std::sync::Mutex<innertube::CommentsSession>,
    pending_seek: std::sync::Mutex<Option<(String, f64)>>,
    history_pinged: AtomicBool,
    /// The play being heard right now, for the listening stats (#396). See [`Self::hear`].
    listen: std::sync::Mutex<Listen>,
    is_playing: AtomicBool,
    /// The `auto_pause_other_audio` setting, mirrored so the watcher callback needn't read the db.
    auto_pause_enabled: AtomicBool,
    /// The watcher's last report: is another app playing media right now.
    external_audio: AtomicBool,
    auto_paused: AtomicBool,
    /// Bumped on every state change and settings change; a delayed action runs only if it is
    /// still the latest.
    auto_pause_gen: AtomicU64,
    remote_on: AtomicBool,
    /// Bumped when `remote_on` turns on, so only the latest position ticker runs.
    remote_gen: AtomicU64,
    remote_sent: std::sync::Mutex<(String, String)>,
    /// A seek sent to the other device: its old position isn't ticked over the new one until then.
    remote_hold: std::sync::Mutex<Option<std::time::Instant>>,
    latest_position: AtomicU64,
    last_pos_persist: AtomicU64,
    /// Wall-clock secs of the last position push to the OS media controls (throttled ~1s).
    last_media_push: AtomicU64,
    last_media_state: std::sync::Mutex<Option<(bool, f64)>>,
    video_urls: std::sync::Mutex<std::collections::HashMap<String, (String, i64)>>,
    last_queue_fingerprint: AtomicU64,
    last_persisted_fingerprint: AtomicU64,
    /// Serializes concurrent source reloads and lookahead priming.
    reload_mutex: tokio::sync::Mutex<()>,
    /// Live stereo FFT spectrum analyzer.
    pub spectrum: crate::spectrum::Spectrum,
}

/// Repeat mode for the queue. Serialized lowercase for the UI + `queue_json`.
#[derive(Clone, Copy, Debug, Default, PartialEq, serde::Serialize, serde::Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum RepeatMode {
    #[default]
    Off,
    All,
    One,
}

/// Which queue a background playlist walk ([`AppState::fill_playlist`]) is filling: the one that's
/// playing, or an "Add to queue" block (whose pages keep their order and carry the block's label).
enum Fill {
    Playing,
    Queued(Option<String>),
}

/// Startup compatibility: ChorusDeck is account-free.
pub(crate) fn persisted_data_sync_id(_db: &Db) -> Option<String> {
    None
}

#[derive(Default)]
struct QueueState {
    items: Vec<SongItem>,
    current: usize,
    /// Pre-shuffle order snapshot. `Some(..)` ⇔ shuffle is ON; restored on shuffle-off.
    shuffle_orig: Option<Vec<SongItem>>,
    repeat: RepeatMode,
    radio_seed: Option<String>,
    source_name: Option<String>,
    source_id: Option<String>,
    radio: bool,
    hydrating: Option<u64>,
    /// The queue index we've already appended to mpv for gapless lookahead (if any).
    lookahead_loaded: Option<usize>,
    karaoke_cur: Option<crate::karaoke::PrepareRequest>,
    karaoke_next: Option<crate::karaoke::PrepareRequest>,
    karaoke_next2: Option<crate::karaoke::PrepareRequest>,
    lookahead_is_karaoke: bool,
    lookahead_karaoke_model: Option<karaoke::models::ModelId>,
    current_is_karaoke: bool,
    current_karaoke_model: Option<karaoke::models::ModelId>,
    /// Which client served the currently-loaded track (for the WEB_REMIX-403 feedback). context/06.
    current_client: Option<String>,
    current_from_cache: bool,
    /// The client that served the primed lookahead track — promoted to `current_client` on a
    /// gapless advance so the failure feedback still knows the client.
    lookahead_client: Option<String>,
    lookahead_from_cache: bool,

    current_loudness_db: Option<f64>,
    lookahead_loudness_db: Option<Option<f64>>,
    /// Watch-history ping for the current track + the primed lookahead's (promoted on a gapless
    /// advance, mirroring current/lookahead_client). context/01 §registerPlayback.
    playback_ping: Option<PlaybackPing>,
    lookahead_playback_ping: Option<PlaybackPing>,
    /// Content Playback Nonce for the current play. context/01. (The "already pinged" latch that
    /// used to live beside it is `AppState::history_pinged`.)
    cpn: String,
    /// Latest mpv-reported track duration (secs), for the history-ping threshold.
    duration: f64,
    live: bool,
    /// Last videoId we re-resolved after a playback failure — guards the one-shot retry in
    /// `on_track_failed` against a retry loop when the retried stream dies too.
    retried: Option<String>,
    /// The queue this one replaced, for Previous at the head of a fresh queue.
    prev_context: Option<PrevContext>,
    epoch: u64,

    paired: (u64, HashSet<String>),
}

struct PrevContext {
    items: Vec<SongItem>,
    current: usize,
    shuffle_orig: Option<Vec<SongItem>>,
    radio_seed: Option<String>,
    source_name: Option<String>,
    source_id: Option<String>,
    radio: bool,
    position: f64,
}

impl QueueState {
    fn remove_row(&mut self, index: usize) -> SongItem {
        let item = self.items.remove(index);
        if let Some(orig) = self.shuffle_orig.as_mut() {
            if let Some(at) = orig.iter().position(|s| *s == item) {
                orig.remove(at);
            }
        }
        item
    }

    /// Move the play pointer within the same queue.
    fn seek_to(&mut self, index: usize) {
        self.current = index;
        self.retried = None;
        if index > 0 {
            self.prev_context = None;
        }
    }

    fn keep_context(&mut self, position: f64) {
        if self.items.is_empty() {
            return;
        }

        let current = self.current.min(self.items.len() - 1);
        self.prev_context = Some(PrevContext {
            items: std::mem::take(&mut self.items),
            current,
            shuffle_orig: self.shuffle_orig.take(),
            radio_seed: self.radio_seed.take(),
            source_name: self.source_name.take(),
            source_id: self.source_id.take(),
            radio: self.radio,
            position,
        });
    }

    /// Put a kept queue back. Returns the track to start and where to resume it.
    fn restore_context(&mut self, prev: PrevContext) -> (String, f64) {
        let video_id = prev.items[prev.current].video_id.clone();
        self.items = prev.items;
        self.epoch += 1;
        self.current = prev.current;
        self.shuffle_orig = prev.shuffle_orig;
        self.radio_seed = prev.radio_seed;
        self.source_name = prev.source_name;
        self.source_id = prev.source_id;
        self.radio = prev.radio;
        self.lookahead_loaded = None; // mpv's primed next belongs to the queue we just dropped
        self.hydrating = None; // as does any radio still being fetched for it
        self.retried = None;
        (video_id, prev.position)
    }
}


const VIDEO_URL_TTL_SECS: i64 = 4 * 60 * 60;

/// How many resolved URLs are kept. Small on purpose: the map exists so a reopen and a replay are
/// free, not to be a download cache.
const VIDEO_URL_CAP: usize = 8;

/// How far into a track Previous stops meaning "go back" and starts meaning "start this one over".
const PREV_REWIND_SECS: f64 = 3.0;

type VideoUrls = std::collections::HashMap<String, (String, i64)>;

fn put_url(map: &mut VideoUrls, id: &str, url: String, now: i64) {
    if map.len() >= VIDEO_URL_CAP {
        map.clear();
    }
    map.insert(id.to_owned(), (url, now + VIDEO_URL_TTL_SECS));
}

fn get_url(map: &VideoUrls, id: &str, now: i64) -> Option<String> {
    let (url, expires_at) = map.get(id)?;
    (*expires_at > now).then(|| url.clone())
}

impl AppState {
    #[allow(clippy::too_many_arguments)]
    pub fn new(
        it: InnerTube,
        clients: Clients,
        player: Player,
        db: Arc<Db>,
        app: AppHandle,
        orchestrator: Arc<Orchestrator>,
        lt: Arc<LtSession>,
        link: Arc<LinkSession>,
        cache_dir: std::path::PathBuf,
        media: Option<MediaHandle>,
        discord: Option<DiscordHandle>,
        lastfm: crate::lastfm::LastfmHandle,
    ) -> Self {
        AppState {
            it,
            clients,
            player,
            db,
            app,
            orchestrator,
            lt,
            link,
            cache_dir,
            media,
            discord,
            lastfm,
            queue: Mutex::new(QueueState::default()),
            playback_effects: Mutex::new(()),
            reload_mutex: tokio::sync::Mutex::default(),
            history_pinged: AtomicBool::new(false),
            listen: std::sync::Mutex::default(),
            is_playing: AtomicBool::new(false),
            auto_pause_enabled: AtomicBool::new(false),
            external_audio: AtomicBool::new(false),
            auto_paused: AtomicBool::new(false),
            auto_pause_gen: AtomicU64::new(0),
            remote_on: AtomicBool::new(false),
            remote_gen: AtomicU64::new(0),
            remote_sent: std::sync::Mutex::default(),
            remote_hold: std::sync::Mutex::default(),
            generation: AtomicU64::new(0),
            rate_epoch: AtomicU64::new(0),
            comments: std::sync::Mutex::new(innertube::CommentsSession::default()),
            pending_seek: std::sync::Mutex::new(None),
            video_urls: std::sync::Mutex::new(std::collections::HashMap::new()),
            latest_position: AtomicU64::new(0),
            last_pos_persist: AtomicU64::new(0),
            last_media_push: AtomicU64::new(0),
            last_media_state: std::sync::Mutex::new(None),
            last_queue_fingerprint: AtomicU64::new(0),
            last_persisted_fingerprint: AtomicU64::new(0),
            spectrum: crate::spectrum::Spectrum::new(),
        }
    }

    /// Remember where the loopback video proxy should fetch `id` from.
    pub fn put_video_url(&self, id: &str, url: String) {
        let Ok(mut map) = self.video_urls.lock() else { return };
        put_url(&mut map, id, url, crate::db::now_secs());
    }

    pub fn video_url(&self, id: &str) -> Option<String> {
        let map = self.video_urls.lock().ok()?;
        get_url(&map, id, crate::db::now_secs())
    }

    pub fn forget_video_url(&self, id: &str) {
        if let Ok(mut map) = self.video_urls.lock() {
            map.remove(id);
        }
    }

    fn attach_video(self: &Arc<Self>, video_id: &str, is_video: bool, audio_url: &str) {
        if !is_video
            || !native_video()
            || crate::local::is_local_song(video_id)
            || self.db.get_setting("music_videos").as_deref() == Some("false")
        {
            return;
        }
        let (st, id, audio) = (self.clone(), video_id.to_owned(), audio_url.to_owned());
        tauri::async_runtime::spawn(async move {
            let url = match st.video_url(&id) {
                Some(u) => u,
                None => {
                    // ponytail: 720p, the ceiling the <video> path settled on for the player view.
                    // mpv scales whatever it gets; raise it if full screen mode ever shows the video.
                    let disabled = st.disabled_clients();
                    let Some(u) = st.orchestrator.resolve_video(&id, 720, &disabled).await else {
                        return;
                    };
                    st.put_video_url(&id, u.clone());
                    u
                }
            };

            let proxied = if crate::http::has_proxy() {
                None
            } else {
                crate::audioproxy::register(&url, &std::collections::HashMap::new())
            };
            st.player.set_video_for(&audio, proxied.as_deref().unwrap_or(&url));
            let _ = st.app.emit("video-ready", &id);
        });
    }

    pub async fn on_video_failed(self: &Arc<Self>, audio: &str) {
        if self.player.current_path().as_deref() != Some(audio) {
            tracing::debug!("video: a failed picture for a track no longer playing, ignored");
            return;
        }
        let Some(item) = self.current_item().await else { return };
        self.forget_video_url(&item.video_id);
        if self.orchestrator.mark_video_failed(&item.video_id) {
            self.attach_current_video().await;
        }
    }

    /// [`Self::attach_video`] for the track already playing, when music videos were just turned on.
    pub async fn attach_current_video(self: &Arc<Self>) {
        if let (Some(item), Some(path)) = (self.current_item().await, self.player.current_path()) {
            self.attach_video(&item.video_id, item.is_video, &path);
        }
    }

    fn quality(&self) -> AudioQuality {
        match self.db.get_setting("quality").as_deref() {
            Some("LOW") => AudioQuality::Low,
            Some("AUTO") => AudioQuality::Auto,
            _ => AudioQuality::High,
        }
    }

    pub(crate) fn disabled_clients(&self) -> HashSet<String> {
        let raw = std::env::var("LIMUSIC_DISABLED_CLIENTS")
            .ok()
            .or_else(|| self.db.get_setting("disabled_stream_clients"))
            .unwrap_or_default();
        raw.split(',').map(|s| s.trim().to_string()).filter(|s| !s.is_empty()).collect()
    }

    async fn resolve(
        &self,
        video_id: &str,
        is_upload: bool,
        duration_secs: i64,
    ) -> Result<PlaybackData, ResolveError> {
        // A local file is its own "stream": no network, no cache, no extraction (local.rs).
        if let Some(path) = crate::local::song_path(video_id) {
            return crate::local::playback_data(video_id, path).map_err(|_| {
                let removed = crate::local::forget_missing(&self.db, path);
                let _ = self.app.emit("local-changed", serde_json::json!({ "removed": removed }));
                ResolveError::LocalMissing(path.to_owned())
            });
        }
        let now = now_secs();
        if let Some(c) = self.db.get_stream(video_id, cache_horizon(now, duration_secs)) {
            tracing::debug!(video_id, "stream url cache hit");
            let headers = match c.client.as_deref() {
                Some(k) => self.orchestrator.headers_for(k, false),
                None => Default::default(),
            };
            return Ok(PlaybackData {
                video_id: video_id.to_owned(),
                stream_url: c.url,
                itag: c.itag,
                headers,
                expires_in_seconds: c.expires_at - now,
                loudness_db: c.loudness_db,
                playback_ping: c
                    .ping_url
                    .zip(c.ping_client)
                    .map(|(url, client)| PlaybackPing { url, client }),
                title: None,
                artists: None,
                duration: None,
                thumbnail: None,
                is_video: c.is_video,
                is_episode: c.is_episode,
                live: false,
                stream_client: c.client.unwrap_or_else(|| "cache".to_owned()),
                from_cache: true,
            });
        }
        let data = self
            .orchestrator
            .resolve(video_id, is_upload, self.quality(), &self.disabled_clients())
            .await?;
        if data.stream_client != "rustypipe" && !is_upload && !data.live {
            self.db.put_stream(
                video_id,
                &crate::db::CachedStream {
                    url: data.stream_url.clone(),
                    itag: data.itag,
                    expires_at: now + data.expires_in_seconds.max(0),
                    loudness_db: data.loudness_db,
                    is_video: data.is_video,
                    is_episode: data.is_episode,
                    ping_url: data.playback_ping.as_ref().map(|p| p.url.clone()),
                    ping_client: data.playback_ping.as_ref().map(|p| p.client.clone()),
                    client: Some(data.stream_client.clone()),
                },
                now,
            );
        }
        Ok(data)
    }

    pub async fn play_song(self: &std::sync::Arc<Self>, seed: SongItem) {
        if self.link_route(|_| {
            let track = song_to_track(&seed);
            crate::listentogether::shareable(&track).then_some(RemoteAction::PlayTrack { track })
        }) {
            return;
        }
        if self.lt.is_guest().await {
            self.lt.suggest(song_to_track(&seed)).await;
            return;
        }
        let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
        let video_id = seed.video_id.clone();
        let sticky = self.sticky_shuffle();
        let no_radio = crate::local::is_local_song(&video_id) || !self.autoplay_enabled();
        let position = self.current_position();

        {
            let mut q = self.queue.lock().await;
            let mut carried = upcoming_queued(&q.items, q.current);
            let shuffled = q.shuffle_orig.is_some();
            q.keep_context(position);
            q.source_name = (!no_radio).then(|| format!("{} Radio", seed.title));
            q.items = vec![seed];
            q.items.append(&mut carried);
            q.epoch += 1;
            q.current = 0;
            q.lookahead_loaded = None;
            q.radio_seed = None; // single-song queue → autoplay re-seeds from the last track
            q.source_id = None;
            q.radio = false;
            q.hydrating = (!no_radio).then_some(gen);
            q.shuffle_orig = (sticky && shuffled).then(|| q.items.clone());
        }

        if !self.start_current(gen).await {
            self.end_hydration(gen).await;
            return;
        }

        if no_radio {
            self.prime_lookahead(gen).await;
            return;
        }

        let radio_id = format!("RDAMVM{video_id}");
        let hydrated = self
            .it
            .next(
                self.clients.get(innertube::METADATA_CLIENT).unwrap(),
                Some(&video_id),
                Some(&radio_id),
            )
            .await;
        self.end_hydration(gen).await;
        match hydrated {
            Ok(mut next) => {
                self.freshen_radio(&mut next.items);
                let mut q = self.queue.lock().await;
                if self.generation.load(Ordering::SeqCst) != gen {
                    return;
                }

                let mut seen: HashSet<String> =
                    q.items.iter().map(|i| i.video_id.clone()).collect();
                let had_album = q.items.get(q.current).is_some_and(|i| i.album.is_some());
                for item in next.items {
                    if seen.insert(item.video_id.clone()) {
                        q.items.push(item);
                    } else if let Some(have) =
                        q.items.iter_mut().find(|i| i.video_id == item.video_id)
                    {

                        adopt_twin(have, &item);
                        have.album = have.album.take().or(item.album);
                        have.library = have.library.take().or(item.library);
                    }
                }
 
                if let Some(album) = q
                    .items
                    .get(q.current)
                    .filter(|i| !had_album && i.video_id == video_id)
                    .and_then(|i| i.album.as_deref())
                {
                    if let Some(m) = &self.media {
                        m.set_album(album);
                    }
                    if let Some(d) = &self.discord {
                        d.set_album(&video_id, album);
                    }
                    self.lastfm.set_album(&video_id, album);
                }

                if q.shuffle_orig.is_some() {
                    q.shuffle_orig = Some(q.items.clone());
                    let cur = q.current;
                    shuffle_upcoming(&mut q.items, cur, self.shuffle_whole_queue());
                }
                drop(q);
                self.emit_queue().await;
            }
            Err(e) => tracing::warn!(error = %e, "next() radio hydration failed"),
        }

        self.prime_lookahead(gen).await;
    }

    #[allow(clippy::too_many_arguments)]
    pub async fn play_tracks(
        self: &std::sync::Arc<Self>,
        items: Vec<SongItem>,
        start: Option<usize>,
        source_id: Option<String>,
        source_name: Option<String>,
        shuffle: bool,
        continuation: Option<String>,
    ) {
        if items.is_empty() {
            return;
        }
        if self.link_route(|_| {
            let (tracks, start) = remote_list(&items, start);
            (!tracks.is_empty()).then(|| RemoteAction::PlayTracks {
                tracks,
                start,
                source_id: source_id.clone(),
                source_name: source_name.clone(),
                shuffle,
            })
        }) {
            return;
        }
        if self.lt.is_guest().await {
            self.emit_guest_hint();
            return;
        }
        // A mix has no "rest of the playlist" worth walking (see `is_mix`) — drop the token.
        let continuation = continuation.filter(|_| !is_mix(source_id.as_deref()));
        let sticky = self.sticky_shuffle();
        let position = self.current_position();
        let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
        let epoch = {
            let mut q = self.queue.lock().await;
            let keep_shuffled = shuffle || (sticky && q.shuffle_orig.is_some());
            let start = match start {
                Some(i) => i.min(items.len() - 1),
                None if keep_shuffled => {
                    rand::Rng::gen_range(&mut rand::thread_rng(), 0..items.len())
                }
                None => 0,
            };
            let carried = upcoming_queued(&q.items, q.current);
            // After `keep_shuffled` and `carried`, both of which read what this takes.
            q.keep_context(position);
            q.items = items;
            q.epoch += 1;
            q.current = start;
            q.lookahead_loaded = None;
            q.source_id = source_id.clone();
            q.radio_seed = radio_seed_for(source_id);
            q.source_name = source_name;
            q.radio = false; // a chosen playlist/album; `start_radio` sets it back on for its own
            q.hydrating = None; // a `play_song` radio still in flight is for a queue that's gone
            if keep_shuffled {
                q.shuffle_orig = Some(q.items.clone());
                let start = q.current;
                q.current = shuffle_new_queue(&mut q.items, start);
            } else {
                q.shuffle_orig = None; // non-sticky shuffle ends with the queue it was turned on for
            }

            let (next, added): (Vec<_>, Vec<_>) = carried.into_iter().partition(|i| i.queued);
            let at = q.current + 1;
            q.items.splice(at..at, next);
            let mix = keep_shuffled && !added.is_empty() && self.shuffle_whole_queue();
            q.items.extend(added);
            if mix {
                let cur = q.current;
                shuffle_upcoming(&mut q.items, cur, true);
            }
            q.epoch
        };
        // start_current emits now-playing + queue + persists; prime the gapless lookahead after.
        if self.start_current(gen).await {
            self.prime_lookahead(gen).await;
        }
        if let Some(token) = continuation {
            let me = self.clone();
            tokio::spawn(async move { me.fill_playlist(epoch, gen, token, Fill::Playing).await });
        }
    }

    pub async fn start_radio(
        self: &std::sync::Arc<Self>,
        kind: &str,
        id: &str,
        name: Option<String>,
        start: Option<f64>,
    ) -> Result<(), String> {
        if self.lt.is_guest().await {
            self.emit_guest_hint();
            return Ok(());
        }

        if crate::local::is_local_song(id)
            || id.starts_with(crate::local::ALBUM_PREFIX)
            || id.starts_with(crate::local::ARTIST_PREFIX)
            || id == ON_REPEAT_ID
            || is_local_playlist(id)
        {
            return Err("This has no radio behind it.".into());
        }
        let client = self.clients.get(innertube::METADATA_CLIENT).ok_or("no metadata client")?;
        let (video_id, playlist_id) = match kind {
            "song" => (Some(id.to_owned()), format!("RDAMVM{id}")),
            "playlist" => (None, radio_seed_for(Some(id.to_owned())).unwrap()),
            "album" => {
                let page = self.it.album(client, id).await.map_err(|e| e.to_string())?;
                let pl = page.playlist_id.ok_or("This album has no radio.")?;
                (None, radio_seed_for(Some(pl)).unwrap())
            }
            "artist" => {
                let page = self.it.artist(client, id).await.map_err(|e| e.to_string())?;
                match page.radio_playlist_id {
                    Some(pl) => (None, pl),
                    None => {
                        let top = page.top_songs.first().ok_or("This artist has no radio.")?;
                        (Some(top.video_id.clone()), format!("RDAMVM{}", top.video_id))
                    }
                }
            }
            other => return Err(format!("unknown radio kind: {other}")),
        };

        let (mut items, seed) = self.fetch_radio(video_id.as_deref(), &playlist_id).await?;
        let seed_at = video_id.as_ref().and_then(|v| items.iter().position(|i| &i.video_id == v));
        self.freshen_radio(&mut items[seed_at.map_or(0, |i| i + 1)..]);
        let title = name.map(|n| format!("{n} Radio"));

        let playing_seed = {
            let q = self.queue.lock().await;
            video_id.is_some() && q.items.get(q.current).map(|i| &i.video_id) == video_id.as_ref()
        };

        let start = start.filter(|s| kind == "song" && s.is_finite() && *s > 0.0);
        if playing_seed && !self.player.is_idle() {
            self.splice_radio(items, seed, title).await;
            if let Some(pos) = start {
                self.user_seek(pos).await?;
            }
            return Ok(());
        }

        if let (Some(pos), Some(vid), Some(_)) = (start, video_id.as_ref(), seed_at) {
            *self.pending_seek.lock().unwrap() = Some((vid.clone(), pos));
        }
        self.play_tracks(items, Some(seed_at.unwrap_or(0)), Some(seed), title, false, None).await;
        self.queue.lock().await.radio = true;
        Ok(())
    }

    async fn fetch_radio(
        &self,
        video_id: Option<&str>,
        playlist_id: &str,
    ) -> Result<(Vec<SongItem>, String), String> {
        const NO_RADIO: &str = "YouTube has no radio for this.";
        let client = self.clients.get(innertube::METADATA_CLIENT).ok_or("no metadata client")?;
        let first =
            self.it.next(client, video_id, Some(playlist_id)).await.map_err(|e| e.to_string())?;
        if first.items.len() > 1 {
            return Ok((first.items, playlist_id.to_owned()));
        }
        let Some(video_id) = video_id else { return Err(NO_RADIO.into()) };
        let bare = self.it.next(client, Some(video_id), None).await.map_err(|e| e.to_string())?;
        if let Some(mix) = bare.automix_playlist_id {
            let page = self
                .it
                .next(client, Some(video_id), Some(&mix))
                .await
                .map_err(|e| e.to_string())?;
            if page.items.len() > 1 {
                return Ok((page.items, mix));
            }
        }
        if bare.items.len() > 1 {
            return Ok((bare.items, format!("RDAMVM{video_id}")));
        }
        Err(NO_RADIO.into())
    }

    async fn splice_radio(
        self: &std::sync::Arc<Self>,
        items: Vec<SongItem>,
        seed: String,
        title: Option<String>,
    ) {
        {
            let mut q = self.queue.lock().await;
            if !self.sticky_shuffle() {
                q.shuffle_orig = None;
            }
            splice_radio_into(&mut q, items, seed, title);
            if q.lookahead_loaded.take().is_some() {
                let _ = self.player.clear_playlist();
            }
        }
        self.emit_queue().await;
        self.persist_queue().await;
        self.prime_lookahead(self.generation.load(Ordering::SeqCst)).await;
        self.lt_broadcast_queue().await;
    }

    async fn fill_playlist(
        self: &std::sync::Arc<Self>,
        epoch: u64,
        gen: u64,
        mut token: String,
        fill: Fill,
    ) {
        const MAX_PAGES: usize = 50;
        let Some(client) = self.clients.get(innertube::METADATA_CLIENT) else { return };
        let mut pages = 0;
        let mut last_emit: Option<std::time::Instant> = None;
        for _ in 0..MAX_PAGES {
            let page = match self.it.playlist_continuation(client, &token).await {
                Ok(page) => page,
                Err(e) => {
                    tracing::warn!(error = %e, "playlist fill stopped early");
                    break;
                }
            };
            if page.items.is_empty() {
                break;
            }
            let mut items = page.items;
            if let Fill::Queued(from) = &fill {
                for item in &mut items {
                    item.queued_end = true;
                    item.queued_from = from.clone();
                }
            }
            {
                let mut q = self.queue.lock().await;
                if q.epoch != epoch {
                    return;
                }
                let before = q.items.get(q.current + 1).map(|i| i.video_id.clone());
                let whole = self.shuffle_whole_queue();
                append_page(&mut q, items, matches!(fill, Fill::Playing), whole);
                let expected = next_index(q.items.len(), q.current, q.repeat);
                let after = q.items.get(q.current + 1).map(|i| i.video_id.clone());
                if q.lookahead_loaded.is_some()
                    && (q.lookahead_loaded != expected || before != after)
                {
                    q.lookahead_loaded = None;
                    let _ = self.player.clear_playlist();
                }
            }
            pages += 1;
            if last_emit.is_none_or(|t| t.elapsed() >= std::time::Duration::from_secs(1)) {
                last_emit = Some(std::time::Instant::now());
                self.emit_queue().await;
            }

            if self.generation.load(Ordering::SeqCst) == gen {
                self.prime_lookahead(gen).await;
            }
            match page.continuation {
                Some(next) => token = next,
                None => break,
            }
        }

        if pages > 0 {
            tracing::info!(pages, "playlist fill appended pages");
            self.emit_queue().await; // whatever the throttle above held back
            self.persist_queue().await;
            self.lt_broadcast_queue().await;
        }
    }

    pub async fn resume_or_toggle(self: &std::sync::Arc<Self>) {
        let mut playing = false;
        if self.link_route(|v| {
            playing = !v.playing;
            Some(if v.playing { RemoteAction::Pause } else { RemoteAction::Play })
        }) {
            let _ = self.app.emit("playback-state", if playing { "playing" } else { "paused" });
            return;
        }
        if self.lt.is_guest().await {
            return;
        }
        if self.player.is_idle() {
            let (idx, has_items) = {
                let q = self.queue.lock().await;
                (q.current, !q.items.is_empty())
            };
            if has_items {
                self.play_index(idx).await;
                return;
            }
        }
        let _ = self.player.toggle();
    }

    /// Jump to a specific queue index.
    pub async fn play_index(self: &std::sync::Arc<Self>, index: usize) {
        self.play_index_at(index, None).await;
    }

    pub async fn play_index_at(self: &std::sync::Arc<Self>, index: usize, start: Option<f64>) {
        if self.link_route(|v| {
            remote_row(v, index).map(|(index, id)| RemoteAction::PlayIndex { index, id })
        }) {
            return;
        }
        if self.lt.is_guest().await {
            self.emit_guest_hint();
            return;
        }
        let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
        let video_id = {
            let mut q = self.queue.lock().await;
            if index >= q.items.len() {
                return;
            }
            q.seek_to(index);
            q.lookahead_loaded = None;
            q.items[index].video_id.clone()
        };
        if let Some(pos) = start.filter(|s| s.is_finite() && *s > 0.0) {
            *self.pending_seek.lock().unwrap() = Some((video_id.clone(), pos));
        }

        let resume = self
            .pending_seek
            .lock()
            .unwrap()
            .as_ref()
            .filter(|(pending_id, _)| pending_id == &video_id)
            .map_or(0.0, |(_, position)| *position);
        self.latest_position.store(resume.to_bits(), Ordering::SeqCst);
        if self.start_current(gen).await {
            self.prime_lookahead(gen).await;
        }
    }

    pub async fn switch_version(self: &std::sync::Arc<Self>) {
        if self.lt.is_guest().await {
            self.emit_guest_hint();
            return;
        }
        {
            let mut q = self.queue.lock().await;
            let cur = q.current;
            let pos = self.current_position();
            let resume = q.duration > 0.0 && pos > 1.0 && pos < q.duration;
            let Some(item) = q.items.get_mut(cur) else { return };
            let old = item.video_id.clone();
            let pos = twin_position(pos, &item.counterpart_segments);
            if !swap_version(item) {
                return;
            }

            item.duration = None;
            if resume {
                *self.pending_seek.lock().unwrap() = Some((item.video_id.clone(), pos));
            }
            if let Some(orig) = q.shuffle_orig.as_mut() {
                if let Some(o) = orig.iter_mut().find(|i| i.video_id == old) {
                    swap_version(o);
                }
            }
            q.lookahead_loaded = None;
        }
        let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
        if self.start_current(gen).await {
            self.prime_lookahead(gen).await;
        }
    }

    pub async fn apply_version_preference(self: &std::sync::Arc<Self>) -> bool {
        if self.lt.is_guest().await {
            return false;
        }
        let video = wants_video(&self.db);
        let stale_lookahead = {
            let mut q = self.queue.lock().await;
            let q = &mut *q;
            let cur = q.current;
            let primed_id = |q: &QueueState| {
                q.lookahead_loaded.and_then(|i| q.items.get(i)).map(|i| i.video_id.clone())
            };
            let primed = primed_id(q);
            let playing = q.items.get(cur).map(|i| i.video_id.clone());
            let mut changed = false;
            for (i, item) in q.items.iter_mut().enumerate() {
                changed |= i != cur && prefer_version(item, video);
            }
            for item in q.shuffle_orig.iter_mut().flatten() {
                changed |= Some(&item.video_id) != playing.as_ref() && prefer_version(item, video);
            }
            if !changed {
                return false;
            }

            let stale = primed.is_some() && primed != primed_id(q);
            if stale {
                q.lookahead_loaded = None;
                let _ = self.player.clear_playlist();
            }
            stale
        };
        self.emit_queue().await;
        self.persist_queue().await;
        if stale_lookahead {
            self.prime_lookahead(self.generation.load(Ordering::SeqCst)).await;
        }
        self.lt_broadcast_queue().await;
        true
    }

    pub async fn on_track_ended(self: &std::sync::Arc<Self>) {
        if self.lt.is_guest().await {
            return;
        }
        let (has_next, primed) = {
            let mut q = self.queue.lock().await;
            match next_index(q.items.len(), q.current, q.repeat) {
                Some(next) => {
                    let primed = q.lookahead_loaded == Some(next);
                    q.seek_to(next);
                    (true, primed)
                }
                None => (false, false),
            }
        };
        if !has_next {
            let me = self.clone();
            tauri::async_runtime::spawn(async move {
                let gen = me.generation.fetch_add(1, Ordering::SeqCst) + 1;
                if me.extend_queue_radio(gen).await > 0 {
                    {
                        let mut q = me.queue.lock().await;
                        let next = q.current + 1;
                        q.seek_to(next);
                        q.lookahead_loaded = None;
                    }
                    if me.start_current(gen).await {
                        me.prime_lookahead(gen).await;
                    }
                } else {
                    tracing::info!("queue exhausted");
                    me.emit_own("playback-state", "paused");
                    me.media_set_playing(false);
                    me.lt_on_play_state(false).await;
                }
            });
            return;
        }
        if !primed || self.player.is_idle() {
            let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
            tracing::info!("no primed lookahead at track end — loading next explicitly");
            self.queue.lock().await.lookahead_loaded = None;
            if self.start_current(gen).await {
                self.prime_lookahead(gen).await;
            }
            return;
        }
        let gen = self.generation.load(Ordering::SeqCst);
        {
            let mut q = self.queue.lock().await;
            if let Some(loudness) = q.lookahead_loudness_db.take() {
                q.current_loudness_db = loudness;
                if let Err(e) = self.player.set_gain(self.track_gain(loudness)) {
                    tracing::warn!(error = %e, "applying lookahead loudness gain failed");
                }
            }

            q.lookahead_loaded = None;
            q.karaoke_cur = q.karaoke_next.take();
            q.karaoke_next = q.karaoke_next2.take();
            q.karaoke_next2 = None;
            q.current_is_karaoke = q.lookahead_is_karaoke;
            q.current_karaoke_model = q.lookahead_karaoke_model.take();
            if let Some(engine) = self.karaoke_engine() {
                engine.promote_next_pin();
            }
            q.lookahead_is_karaoke = false;
            q.lookahead_karaoke_model = None;
            self.karaoke_push_wants(&q);
            q.current_client = q.lookahead_client.take();
            q.current_from_cache = q.lookahead_from_cache;
            q.lookahead_from_cache = false;
            q.playback_ping = q.lookahead_playback_ping.take();
            q.cpn = innertube::generate_cpn();
            self.history_pinged.store(false, Ordering::Relaxed);
            self.end_listen();
            q.duration = 0.0;
            q.live = false;
        }
        if let Some(item) = self.current_item().await {
            self.emit_now_playing(&item, "gapless", false);
            self.refresh_from_next(&item.video_id, gen);
        }
        self.emit_queue().await;
        self.persist_queue().await;
        self.lt_broadcast_current_track(0, true).await;
        tracing::info!("advanced to next track (gapless)");
        let me = self.clone();
        tauri::async_runtime::spawn(async move { me.karaoke_check_current_stream().await });
        let me = self.clone();
        tauri::async_runtime::spawn(async move {
            me.prime_lookahead(gen).await;
            me.extend_queue_radio(gen).await;
        });
    }

    pub async fn current_stream_client(&self) -> Option<String> {
        self.queue.lock().await.current_client.clone()
    }

    pub async fn on_track_failed(self: &std::sync::Arc<Self>) -> bool {
        let (video_id, client, from_cache, already_retried) = {
            let q = self.queue.lock().await;
            let vid = q.items.get(q.current).map(|i| i.video_id.clone());
            let retried = vid.is_some() && vid == q.retried;
            let from_cache = q.current_from_cache;
            (vid, q.current_client.clone(), from_cache, retried)
        };

        let _ = self.player.stop();
        {
            let mut q = self.queue.lock().await;
            q.lookahead_loaded = None;
        }

        if let (Some(vid), Some(c)) = (video_id, client) {
            // Whatever served it, the URL is dead — evict so the retry can't replay it from cache.
            self.db.evict_stream(&vid);
            if c == MAIN_CLIENT && !from_cache {
                tracing::warn!(video_id = %vid, "fresh WEB_REMIX stream failed on GET — marking + evicting");
                self.orchestrator.mark_web_remix_failed(&vid).await;
            } else if from_cache {
                tracing::info!(video_id = %vid, client = %c, "cached stream failed on GET — evicted from cache without penalty");
            }

            if !already_retried && self.lt.is_guest().await {
                self.queue.lock().await.retried = Some(vid.clone());
                tracing::info!(video_id = %vid, "guest track failed, reloading from the room");
                self.lt.request_sync().await;
                return true;
            }
            if !already_retried {
                {
                    let mut q = self.queue.lock().await;
                    q.retried = Some(vid.clone());
                    q.lookahead_loaded = None;
                    let pos = self.current_position();
                    if q.duration > 0.0 && pos > 1.0 && pos < q.duration {
                        *self.pending_seek.lock().unwrap() = Some((vid.clone(), pos));
                    }
                }
                tracing::info!(video_id = %vid, "retrying failed track via fallback clients");
                let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
                if self.start_current(gen).await {
                    self.prime_lookahead(gen).await;
                }
                return true;
            }
        }
        let next = {
            let q = self.queue.lock().await;
            next_index(q.items.len(), q.current, q.repeat)
        };
        if let Some(next_idx) = next {
            let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
            {
                let mut q = self.queue.lock().await;
                q.seek_to(next_idx);
            }
            let me = self.clone();
            tauri::async_runtime::spawn(async move {
                if me.start_current(gen).await {
                    me.prime_lookahead(gen).await;
                }
            });
        } else {
            tracing::info!("queue exhausted after track failure");
            self.emit_own("playback-state", "paused");
            self.media_set_playing(false);
            self.lt_on_play_state(false).await;
        }
        false
    }
    pub async fn on_audio_device_lost(&self) {
        let pos = self.current_position();
        let _ = self.player.stop();
        let mut q = self.queue.lock().await;
        q.lookahead_loaded = None;
        if let Some(item) = q.items.get(q.current) {
            if q.duration > 0.0 && pos > 1.0 && pos < q.duration {
                *self.pending_seek.lock().unwrap() = Some((item.video_id.clone(), pos));
            }
        }
    }

    pub async fn on_lookahead_failed(&self) {
        let video_id = {
            let mut q = self.queue.lock().await;
            let idx = q.lookahead_loaded.take();
            idx.and_then(|i| q.items.get(i)).map(|item| item.video_id.clone())
        };
        let Some(video_id) = video_id else { return };
        tracing::warn!(video_id = %video_id, "lookahead stream died, evicting its cached URL");
        self.db.evict_stream(&video_id);
    }

    async fn start_current(self: &std::sync::Arc<Self>, gen: u64) -> bool {
        let (mut item, data) = loop {
            if self.generation.load(Ordering::SeqCst) != gen {
                return false; // user moved on
            }
            let Some(item) = self.current_item().await else { return false };
            let resolved = self
                .resolve(
                    &item.video_id,
                    item.is_upload,
                    parse_duration_ms(item.duration.as_deref()) / 1000,
                )
                .await;

            if self.generation.load(Ordering::SeqCst) != gen {
                return false;
            }
            match resolved {
                Ok(d) => break (item, d),
                Err(ResolveError::LocalMissing(_)) => {
                    let exhausted = {
                        let mut q = self.queue.lock().await;
                        let cur = q.current;
                        if cur < q.items.len() {
                            q.remove_row(cur);
                        }
                        q.lookahead_loaded = None;
                        let exhausted = q.current >= q.items.len();
                        if exhausted {
                            let last = q.items.len().saturating_sub(1);
                            q.seek_to(last);
                        }
                        exhausted
                    };
                    self.emit_queue().await;
                    self.persist_queue().await;
                    self.lt_broadcast_queue().await;
                    self.emit_notice(&format!("{} is no longer on your disk", item.title));
                    if exhausted {
                        return false;
                    }
                }
                Err(e) if e.affects_every_track() => {
                    self.emit_error(&item.video_id, &e.to_string());
                    return false;
                }
                Err(e) => {
                    let mut q = self.queue.lock().await;
                    if q.current + 1 >= q.items.len() {
                        drop(q);
                        self.emit_error(&item.video_id, &e.to_string());
                        return false;
                    }
                    let next = q.current + 1;
                    q.seek_to(next);
                    q.lookahead_loaded = None;
                    drop(q);
                    self.emit_skip(&item.title, skip_reason(&e));
                    self.emit_queue().await;
                }
            }
        };
        if self.generation.load(Ordering::SeqCst) != gen {
            return false;
        }

        let seek = self
            .pending_seek
            .lock()
            .unwrap()
            .take()
            .filter(|(vid, _)| *vid == item.video_id)
            .map(|(_, pos)| pos);
        let stream_url = mpv_stream_url(&data);
        let dur_secs = parse_duration_ms(item.duration.as_deref()) / 1000;
        let req = karaoke_prepare_request(
            &item.video_id,
            stream_url.clone(),
            &data.stream_url,
            &data.headers,
            dur_secs,
        );
        let play_u = self.play_url(PinSlot::Current, &item.video_id, &stream_url);
        let is_karaoke = play_u != stream_url;
        self.unpin_karaoke(PinSlot::Next);
        if let Some(engine) = self.karaoke_engine() {
            engine.set_playing_stream(None);
        }
        if let Err(e) = self.player.load(
            &play_u,
            &data.headers,
            self.track_gain(data.loudness_db),
            seek,
            data.live,
        ) {
            self.emit_error(&item.video_id, &e.to_string());
            return false;
        }

        self.latest_position.store(seek.unwrap_or(0.0).to_bits(), Ordering::SeqCst);
        self.lt_broadcast_current_track((seek.unwrap_or(0.0) * 1000.0) as i64, true).await;
        let _ = self.player.play();

        backfill_metadata(
            &mut item,
            data.duration.as_deref(),
            data.artists.as_deref(),
            data.is_video,
            data.is_episode,
        );

        self.attach_video(&item.video_id, item.is_video && !data.live, &play_u);
        {
            let mut q = self.queue.lock().await;
            q.current_client = Some(data.stream_client.clone());
            q.current_from_cache = data.from_cache;
            q.current_loudness_db = data.loudness_db;
            q.karaoke_cur = Some(req);
            q.karaoke_next = None;
            q.karaoke_next2 = None;
            let engine_model = self.karaoke_engine().map(|e| e.model());
            q.current_is_karaoke = is_karaoke;
            q.current_karaoke_model = if is_karaoke { engine_model } else { None };
            self.karaoke_push_wants(&q);
            if !is_karaoke && self.karaoke_active() {
                let me = self.clone();
                tauri::async_runtime::spawn(async move { me.karaoke_check_current_stream().await });
            }

            q.playback_ping = data.playback_ping.clone();
            q.cpn = innertube::generate_cpn();
            self.history_pinged.store(false, Ordering::Relaxed);
            self.end_listen();
            q.duration = 0.0;
            if q.live || data.live {
                let id = if data.live { item.video_id.as_str() } else { "" };
                self.db.set_setting("live_video", id);
            }
            q.live = data.live;
            let cur = q.current;
            if let Some(qi) = q.items.get_mut(cur) {
                if qi.video_id == item.video_id {
                    backfill_metadata(
                        qi,
                        data.duration.as_deref(),
                        data.artists.as_deref(),
                        data.is_video,
                        data.is_episode,
                    );
                }
            }
        }
        if data.live {
            if let Err(error) = self.reset_tempo(true).await {
                tracing::warn!(%error, "live: tempo stays as it was");
            }
        }
        self.emit_now_playing(&item, &data.stream_client, data.live);
        self.refresh_from_next(&item.video_id, gen);
        self.media_set_playing(true);
        self.emit_queue().await;
        self.persist_queue().await;
        let me = self.clone();
        tauri::async_runtime::spawn(async move { me.extend_queue_radio(gen).await });
        true
    }

    async fn prime_lookahead(self: &std::sync::Arc<Self>, gen: u64) {
        if self.lt.is_guest().await {
            return;
        }
        for _ in 0..3 {
            let next_idx = {
                let q = self.queue.lock().await;
                let Some(next) = next_index(q.items.len(), q.current, q.repeat) else { return };
                if q.lookahead_loaded == Some(next) {
                    return; // already primed
                }
                if q.live {
                    return;
                }
                next
            };
            let (next_video, next_title, next_upload, next_secs) = {
                let q = self.queue.lock().await;
                match q.items.get(next_idx) {
                    Some(item) => (
                        item.video_id.clone(),
                        item.title.clone(),
                        item.is_upload,
                        parse_duration_ms(item.duration.as_deref()) / 1000,
                    ),
                    None => return,
                }
            };
            match self.resolve(&next_video, next_upload, next_secs).await {
                Ok(d) => {
                    self.enqueue_lookahead(gen, next_idx, &next_video, d).await;
                    return;
                }
                Err(e) => {
                    if e.affects_every_track() {
                        tracing::warn!(video_id = %next_video, error = %e, "lookahead resolve failed, leaving the queue alone");
                        return;
                    }
                    tracing::warn!(video_id = %next_video, error = %e, "lookahead resolve failed, dropping from queue");
                    if self.generation.load(Ordering::SeqCst) != gen {
                        return;
                    }

                    let same = {
                        let q = self.queue.lock().await;
                        q.items.get(next_idx).map(|i| i.video_id == next_video).unwrap_or(false)
                    };
                    if !same {
                        return;
                    }

                    Box::pin(self.remove_from_queue_local(next_idx)).await;
                    self.emit_skip(&next_title, skip_reason(&e));
                }
            }
        }
    }

    async fn enqueue_lookahead(
        self: &std::sync::Arc<Self>,
        gen: u64,
        next_idx: usize,
        next_video: &str,
        data: PlaybackData,
    ) {
        if self.generation.load(Ordering::SeqCst) != gen {
            return;
        }

        let stream_url = mpv_stream_url(&data);
        let karaoke_on = self.karaoke_active();
        let dur_secs = {
            let q = self.queue.lock().await;
            q.items
                .get(next_idx)
                .map(|item| parse_duration_ms(item.duration.as_deref()) / 1000)
                .unwrap_or(0)
        };
        let req = karaoke_prepare_request(
            next_video,
            stream_url.clone(),
            &data.stream_url,
            &data.headers,
            dur_secs,
        );

        let mut req2 = None;
        if karaoke_on {
            let next2_info = {
                let q = self.queue.lock().await;
                next_index(q.items.len(), next_idx, q.repeat).and_then(|idx| {
                    q.items.get(idx).map(|item| {
                        (
                            idx,
                            item.video_id.clone(),
                            item.is_upload,
                            parse_duration_ms(item.duration.as_deref()) / 1000,
                        )
                    })
                })
            };
            if let Some((next2_idx, next2_video, next2_upload, next2_secs)) = next2_info {
                match self.resolve(&next2_video, next2_upload, next2_secs).await {
                    Ok(d2) => {
                        tracing::debug!(target: "app_lib::state", video_id = %next2_video, "karaoke: next2 resolved");
                        if self.generation.load(Ordering::SeqCst) == gen {
                            let stream_url2 = mpv_stream_url(&d2);
                            let same2 = {
                                let q = self.queue.lock().await;
                                q.items
                                    .get(next2_idx)
                                    .map(|i| i.video_id == next2_video)
                                    .unwrap_or(false)
                            };
                            if same2 {
                                req2 = Some(karaoke_prepare_request(
                                    &next2_video,
                                    stream_url2,
                                    &d2.stream_url,
                                    &d2.headers,
                                    next2_secs,
                                ));
                            }
                        }
                    }
                    Err(e) => {
                        tracing::debug!(target: "app_lib::state", video_id = %next2_video, error = %e, "karaoke: next2 unavailable");
                    }
                }
            }
        }

        let _guard = self.reload_mutex.lock().await;
        if self.generation.load(Ordering::SeqCst) != gen {
            return;
        }
        let mut q = self.queue.lock().await;
        if q.items.get(next_idx).map(|i| i.video_id != next_video).unwrap_or(true) {
            tracing::debug!(index = next_idx, "queue changed during lookahead resolve — dropped");
            return;
        }

        if q.lookahead_loaded == Some(next_idx) {
            tracing::debug!(
                index = next_idx,
                "lookahead already primed by a concurrent resolve — dropped"
            );
            return;
        }

        if data.live {
            tracing::debug!(index = next_idx, "next track is live, not primed");
            self.unpin_karaoke(PinSlot::Next);
            return;
        }
        let url = self.play_url(PinSlot::Next, next_video, &stream_url);
        let is_karaoke = url != stream_url;
        if self.player.current_path().as_deref() == Some(&url) {
            return;
        }
        if let Err(e) = self.player.enqueue(&url) {
            tracing::warn!(error = %e, "enqueue lookahead failed");
            return;
        }
        q.lookahead_loaded = Some(next_idx);
        q.lookahead_client = Some(data.stream_client.clone());
        q.lookahead_from_cache = data.from_cache;
        q.lookahead_loudness_db = Some(data.loudness_db);
        q.lookahead_playback_ping = data.playback_ping.clone();
        q.karaoke_next = Some(req);
        q.karaoke_next2 = req2;
        let engine_model = self.karaoke_engine().map(|e| e.model());
        q.lookahead_is_karaoke = is_karaoke;
        q.lookahead_karaoke_model = if is_karaoke { engine_model } else { None };
        self.karaoke_push_wants(&q);
        if let Some(qi) = q.items.get_mut(next_idx) {
            backfill_metadata(
                qi,
                data.duration.as_deref(),
                data.artists.as_deref(),
                data.is_video,
                data.is_episode,
            );

            self.attach_video(&qi.video_id, qi.is_video, &url);
        }
        tracing::debug!(index = next_idx, "gapless lookahead primed");
    }

    async fn current_item(&self) -> Option<SongItem> {
        let q = self.queue.lock().await;
        q.items.get(q.current).cloned()
    }

    fn track_gain(&self, loudness_db: Option<f64>) -> Option<f64> {
        (self.db.get_setting("normalize_volume").as_deref() != Some("false"))
            .then(|| loudness_gain(loudness_db))
            .flatten()
    }

    pub(crate) async fn reapply_gain(&self) {
        let loudness = self.queue.lock().await.current_loudness_db;
        if let Err(e) = self.player.set_gain(self.track_gain(loudness)) {
            tracing::warn!(error = %e, "reapplying loudness gain failed");
        }
    }

    fn karaoke_engine(&self) -> Option<Arc<crate::karaoke::KaraokeEngine>> {
        self.app.try_state::<Arc<crate::karaoke::KaraokeEngine>>().map(|s| s.inner().clone())
    }

    fn karaoke_active(&self) -> bool {
        self.karaoke_engine().map_or(false, |e| e.is_enabled()) && !crate::http::has_proxy()
    }

    fn play_url(&self, slot: PinSlot, video_id: &str, stream_url: &str) -> String {
        if self.karaoke_active() {
            if let Some(engine) = self.karaoke_engine() {
                if let Some(p) = engine.pin(slot, video_id) {
                    return p.to_string_lossy().into_owned();
                }
            }
        }
        self.unpin_karaoke(slot);
        stream_url.to_owned()
    }

    fn unpin_karaoke(&self, slot: PinSlot) {
        if let Some(engine) = self.karaoke_engine() {
            engine.unpin(slot);
        }
    }

    fn karaoke_push_wants(&self, q: &QueueState) {
        if self.karaoke_active() {
            if let Some(engine) = self.karaoke_engine() {
                let mut reqs = Vec::new();
                if let Some(ref cur) = q.karaoke_cur {
                    reqs.push(cur.clone());
                }
                if let Some(ref next) = q.karaoke_next {
                    reqs.push(next.clone());
                }
                if let Some(ref next2) = q.karaoke_next2 {
                    reqs.push(next2.clone());
                }
                engine.want(reqs, q.karaoke_cur.as_ref().map(|r| r.video_id.clone()));
            }
        }
    }

    pub(crate) async fn karaoke_repush_wants(self: &std::sync::Arc<Self>) {
        let q = self.queue.lock().await;
        self.karaoke_push_wants(&q);
    }

    pub async fn reload_current_source(self: &std::sync::Arc<Self>) {
        let gen = self.generation.load(Ordering::SeqCst);
        let Some(item) = self.current_item().await else { return };
        let resolved = self
            .resolve(
                &item.video_id,
                item.is_upload,
                parse_duration_ms(item.duration.as_deref()) / 1000,
            )
            .await;
        if self.generation.load(Ordering::SeqCst) != gen {
            return;
        }
        let data = match resolved {
            Ok(d) => d,
            Err(e) => {
                tracing::warn!(error = %e, "reload_current_source resolve failed");
                return;
            }
        };
        let was_paused = self.player.is_paused();
        let was_playing = !was_paused && !self.player.is_idle();
        let pos = self.current_position();
        let stream_url = mpv_stream_url(&data);
        let dur_secs = parse_duration_ms(item.duration.as_deref()) / 1000;
        let req = karaoke_prepare_request(
            &item.video_id,
            stream_url.clone(),
            &data.stream_url,
            &data.headers,
            dur_secs,
        );
        let engine_model = self.karaoke_engine().map(|e| e.model());
        let play_u = self.play_url(PinSlot::Current, &item.video_id, &stream_url);
        let is_karaoke = play_u != stream_url;

        let _guard = self.reload_mutex.lock().await;
        if self.generation.load(Ordering::SeqCst) != gen {
            return;
        }
        let already_loaded = {
            let q = self.queue.lock().await;
            self.player.current_path().as_deref() == Some(&play_u)
                || (q.current_is_karaoke
                    && q.current_karaoke_model == engine_model
                    && q.items.get(q.current).map_or(false, |i| i.video_id == item.video_id))
        };
        if already_loaded {
            let mut q = self.queue.lock().await;
            q.lookahead_loaded = None;
            q.karaoke_cur = Some(req);
            q.current_is_karaoke = is_karaoke;
            q.current_karaoke_model = if is_karaoke { engine_model } else { None };
            self.karaoke_push_wants(&q);
            drop(_guard);
            return;
        }
        if self.player.current_path().as_deref() == Some(&play_u) {
            let mut q = self.queue.lock().await;
            q.lookahead_loaded = None;
            q.lookahead_is_karaoke = false;
            q.lookahead_karaoke_model = None;
            q.karaoke_cur = Some(req);
            q.current_is_karaoke = is_karaoke;
            q.current_karaoke_model = if is_karaoke { engine_model } else { None };
            self.karaoke_push_wants(&q);
            drop(_guard);
            return;
        }
        // `load` replaces mpv's playlist; `prime_lookahead` below queues (and pins) the next again.
        self.unpin_karaoke(PinSlot::Next);
        if let Err(e) = self.player.load(
            &play_u,
            &data.headers,
            self.track_gain(data.loudness_db),
            Some(pos),
            data.live,
        ) {
            self.emit_error(&item.video_id, &e.to_string());
            return;
        }
        // The picture is keyed by the file mpv plays, and that just changed.
        self.attach_video(&item.video_id, item.is_video && !data.live, &play_u);
        // A cached instrumental or the original: not a stream any more.
        if let Some(engine) = self.karaoke_engine() {
            engine.set_playing_stream(None);
        }
        if was_paused {
            let _ = self.player.pause();
        } else if was_playing {
            let _ = self.player.play();
        }
        {
            let mut q = self.queue.lock().await;
            q.lookahead_loaded = None;
            q.lookahead_is_karaoke = false;
            q.lookahead_karaoke_model = None;
            q.karaoke_cur = Some(req);
            q.current_is_karaoke = is_karaoke;
            q.current_karaoke_model = if is_karaoke { engine_model } else { None };
            self.karaoke_push_wants(&q);
        }
        tracing::debug!(target: "app_lib::state", video_id = %item.video_id, karaoke = is_karaoke, position_s = pos, paused = was_paused, "karaoke: current source swapped");
        drop(_guard);
        self.prime_lookahead(gen).await;
    }

    pub async fn set_karaoke_active(self: &std::sync::Arc<Self>, on: bool) -> Result<(), String> {
        let prev = self.karaoke_engine().map_or(false, |e| e.is_enabled());
        let requested = on;
        tracing::trace!(target: "app_lib::karaoke", requested, prev, "karaoke active set");
        if on && crate::http::has_proxy() {
            return Err("proxy".to_string());
        }
        let Some(engine) = self.karaoke_engine() else {
            return Err("load_failed".to_string());
        };
        if on {
            // The first enable loads (and on Windows hashes) the runtime: off the async runtime.
            let preparing = engine.clone();
            tauri::async_runtime::spawn_blocking(move || preparing.prepare())
                .await
                .map_err(|e| e.to_string())??;
            engine.set_enabled(true)?;
            self.karaoke_refresh_slots(true).await;
            let should_reload = {
                let q = self.queue.lock().await;
                self.karaoke_push_wants(&q);
                q.items.get(q.current).map_or(false, |item| {
                    (!q.current_is_karaoke || q.current_karaoke_model != Some(engine.model()))
                        && engine.ready_path(&item.video_id).is_some()
                })
            };
            if should_reload {
                self.reload_current_source().await;
            }
        } else {
            engine.set_enabled(false)?;
            let (current_was, next_was) = {
                let mut q = self.queue.lock().await;
                q.karaoke_cur = None;
                q.karaoke_next = None;
                q.karaoke_next2 = None;
                let next_was = q.lookahead_is_karaoke;
                q.lookahead_is_karaoke = false;
                q.lookahead_karaoke_model = None;
                let current_was = q.current_is_karaoke;
                q.current_is_karaoke = false;
                q.current_karaoke_model = None;
                (current_was, next_was)
            };
            if current_was {
                self.reload_current_source().await;
            } else if next_was {

                let gen = self.generation.load(Ordering::SeqCst);
                {
                    let mut q = self.queue.lock().await;
                    q.lookahead_loaded = None;
                    let _ = self.player.clear_playlist();
                }
                self.unpin_karaoke(PinSlot::Next);
                self.prime_lookahead(gen).await;
            }
        }
        Ok(())
    }

    pub async fn karaoke_retry_failed(self: &std::sync::Arc<Self>) {
        if !self.karaoke_active() {
            return;
        }
        let Some(engine) = self.karaoke_engine() else {
            return;
        };
        if !engine.is_enabled() {
            return;
        }
        let count = engine.clear_failed();
        tracing::debug!(target: "app_lib::karaoke", count, "karaoke retry requested");

        self.karaoke_refresh_slots(false).await;

        let q = self.queue.lock().await;
        self.karaoke_push_wants(&q);
    }

    async fn karaoke_refresh_slots(self: &std::sync::Arc<Self>, only_missing: bool) {
        let (cur_info, next_info, next2_info, next_idx) = {
            let q = self.queue.lock().await;
            let cur = if only_missing && q.karaoke_cur.is_some() {
                None
            } else {
                karaoke_slot_info(&q, q.current)
            };
            let next_idx = next_index(q.items.len(), q.current, q.repeat);
            let next = if only_missing && q.karaoke_next.is_some() {
                None
            } else {
                next_idx.and_then(|n_idx| karaoke_slot_info(&q, n_idx))
            };
            let next2 = if only_missing && q.karaoke_next2.is_some() {
                None
            } else {
                next_idx
                    .and_then(|n_idx| next_index(q.items.len(), n_idx, q.repeat))
                    .and_then(|n2_idx| karaoke_slot_info(&q, n2_idx))
            };
            (cur, next, next2, next_idx)
        };

        if let Some(info) = cur_info {
            if let Some(req) = self.karaoke_request_for(info).await {
                let mut q = self.queue.lock().await;
                if !only_missing || q.karaoke_cur.is_none() {
                    q.karaoke_cur = Some(req);
                }
            }
        }

        if let Some(info) = next_info {
            let vid = info.0.clone();
            if let Some(req) = self.karaoke_request_for(info).await {
                let mut q = self.queue.lock().await;
                if !only_missing || q.karaoke_next.is_none() {
                    if let Some(n_idx) = next_idx {
                        if q.items.get(n_idx).map_or(false, |i| i.video_id == vid) {
                            q.karaoke_next = Some(req);
                        }
                    }
                }
            }
        }

        if let Some(info) = next2_info {
            if let Some(req) = self.karaoke_request_for(info).await {
                let mut q = self.queue.lock().await;
                if !only_missing || q.karaoke_next2.is_none() {
                    q.karaoke_next2 = Some(req);
                }
            }
        }
    }

    async fn karaoke_request_for(
        self: &std::sync::Arc<Self>,
        info: (String, bool, u64),
    ) -> Option<crate::karaoke::PrepareRequest> {
        let (vid, upload, secs) = info;
        if let Ok(data) = self.resolve(&vid, upload, secs as i64).await {
            let stream_url = mpv_stream_url(&data);
            Some(karaoke_prepare_request(
                &vid,
                stream_url,
                &data.stream_url,
                &data.headers,
                secs as i64,
            ))
        } else {
            None
        }
    }

    /// Called right after the engine is managed (lib.rs). Without one there is nothing to listen
    /// to: karaoke is simply unavailable, so log it and return instead of polling for it.
    pub fn spawn_karaoke_listener(self: &std::sync::Arc<Self>) {
        let Some(engine) = self.karaoke_engine() else {
            tracing::warn!(target: "app_lib::karaoke", "karaoke engine missing; ready events off");
            return;
        };
        let me = self.clone();
        let mut streams = engine.subscribe_stream();
        tauri::async_runtime::spawn(async move {
            loop {
                match streams.recv().await {
                    Ok(crate::karaoke::StreamEvent::Progress { video_id, url, rate }) => {
                        me.karaoke_stream_progress(&video_id, &url, rate).await;
                    }
                    Ok(crate::karaoke::StreamEvent::Abandoned { video_id }) => {
                        if me.karaoke_engine().is_some_and(|e| e.take_playing_stream(&video_id)) {
                            me.karaoke_stream_fallback(&video_id).await;
                        }
                    }
                    Err(tokio::sync::broadcast::error::RecvError::Lagged(_)) => continue,
                    Err(tokio::sync::broadcast::error::RecvError::Closed) => break,
                }
            }
        });
        let me = self.clone();
        tauri::async_runtime::spawn(async move {
            let mut rx = engine.subscribe_ready();
            loop {
                match rx.recv().await {
                    Ok(video_id) => {
                        me.on_karaoke_ready(&video_id).await;
                    }
                    Err(tokio::sync::broadcast::error::RecvError::Lagged(_)) => {
                        continue;
                    }
                    Err(tokio::sync::broadcast::error::RecvError::Closed) => {
                        break;
                    }
                }
            }
        });
    }

    async fn karaoke_stream_progress(
        self: &std::sync::Arc<Self>,
        video_id: &str,
        url: &str,
        rate: f64,
    ) {

        const LEAD: f64 = 5.0;
        const MIN_RATE: f64 = 1.2;
        if rate < MIN_RATE || !self.karaoke_active() {
            return;
        }
        let Some(engine) = self.karaoke_engine() else { return };
        if engine.stream_ready_secs(video_id, self.current_position()) < LEAD {
            return;
        }
        let gen = self.generation.load(Ordering::SeqCst);
        let _guard = self.reload_mutex.lock().await;
        if self.generation.load(Ordering::SeqCst) != gen {
            return;
        }
        let (is_video, loudness) = {
            let q = self.queue.lock().await;
            let Some(item) = q.items.get(q.current) else { return };
            if item.video_id != video_id || q.current_is_karaoke {
                return;
            }
            (item.is_video, q.current_loudness_db)
        };
        let pos = self.current_position();
        if engine.stream_ready_secs(video_id, pos) < LEAD {
            return;
        }
        let was_paused = self.player.is_paused();
        self.unpin_karaoke(PinSlot::Next);
        if let Err(e) = self.player.load_wav_stream(url, self.track_gain(loudness), Some(pos)) {
            tracing::warn!(target: "app_lib::karaoke", error = %e, "karaoke stream load failed");
            return;
        }
        self.attach_video(video_id, is_video, url);
        if was_paused {
            let _ = self.player.pause();
        }
        engine.set_playing_stream(Some(video_id.to_string()));
        {
            let mut q = self.queue.lock().await;
            q.lookahead_loaded = None;
            q.lookahead_is_karaoke = false;
            q.lookahead_karaoke_model = None;
            q.current_is_karaoke = true;
            q.current_karaoke_model = Some(engine.model());
        }
        let _ = self
            .app
            .emit("karaoke-streaming", serde_json::json!({ "videoId": video_id, "on": true }));
        tracing::debug!(target: "app_lib::karaoke", video_id, position_s = pos, rate, "karaoke: playing the stream");
        drop(_guard);
        self.prime_lookahead(gen).await;
    }

    async fn karaoke_check_current_stream(self: &std::sync::Arc<Self>) {
        let Some(engine) = self.karaoke_engine() else { return };
        let Some(item) = self.current_item().await else { return };
        if let Some((url, rate)) = engine.stream_for(&item.video_id) {
            self.karaoke_stream_progress(&item.video_id, &url, rate).await;
        }
    }

    async fn karaoke_stream_fallback(self: &std::sync::Arc<Self>, video_id: &str) {
        let was_current = {
            let mut q = self.queue.lock().await;
            let current = q.items.get(q.current).is_some_and(|i| i.video_id == video_id);
            if current && q.current_is_karaoke {
                q.current_is_karaoke = false;
                q.current_karaoke_model = None;
            }
            current
        };
        let _ = self
            .app
            .emit("karaoke-streaming", serde_json::json!({ "videoId": video_id, "on": false }));
        if was_current {
            tracing::debug!(target: "app_lib::karaoke", video_id, "karaoke: off the stream");
            self.reload_current_source().await;
        }
    }

    async fn on_karaoke_ready(self: &std::sync::Arc<Self>, video_id: &str) {
        if !self.karaoke_active() {
            return;
        }
        let engine_model = self.karaoke_engine().map(|e| e.model());
        let already_loaded =
            self.karaoke_engine().and_then(|e| e.ready_path(video_id)).map_or(false, |p| {
                self.player.current_path().as_deref() == Some(p.to_str().unwrap_or(""))
            });
        if already_loaded {
            return;
        }
        let (is_current, is_next, primed, lookahead_karaoke, lookahead_model_matches) = {
            let q = self.queue.lock().await;
            let current_id = q.items.get(q.current).map(|i| i.video_id.as_str());
            let next_id =
                q.lookahead_loaded.and_then(|idx| q.items.get(idx)).map(|i| i.video_id.as_str());
            let primed = q.lookahead_loaded.is_some();
            let current_matches = current_id == Some(video_id)
                && (!q.current_is_karaoke || q.current_karaoke_model != engine_model);
            let _next_matches = next_id == Some(video_id)
                && primed
                && (!q.lookahead_is_karaoke || q.lookahead_karaoke_model != engine_model);
            (
                current_matches,
                next_id == Some(video_id),
                primed,
                q.lookahead_is_karaoke,
                q.lookahead_karaoke_model == engine_model,
            )
        };
        if is_current {
            self.reload_current_source().await;
        } else if is_next && primed && (!lookahead_karaoke || !lookahead_model_matches) {
            let gen = self.generation.load(Ordering::SeqCst);
            {
                let mut q = self.queue.lock().await;
                q.lookahead_loaded = None;
                q.lookahead_is_karaoke = false;
                q.lookahead_karaoke_model = None;
                let _ = self.player.clear_playlist();
            }
            self.prime_lookahead(gen).await;
        }
    }

    pub(crate) async fn karaoke_on_model_switch(self: &std::sync::Arc<Self>) {
        if !self.karaoke_active() {
            return;
        }
        let Some(engine) = self.karaoke_engine() else {
            return;
        };
        let cur_id = {
            let q = self.queue.lock().await;
            q.items.get(q.current).map(|i| i.video_id.clone())
        };
        if let Some(vid) = cur_id {
            if engine.ready_path(&vid).is_some() {
                self.reload_current_source().await;
            }
        }
        let next_info = {
            let q = self.queue.lock().await;
            q.lookahead_loaded.and_then(|idx| q.items.get(idx).map(|i| (idx, i.video_id.clone())))
        };
        if let Some((_idx, next_vid)) = next_info {
            if engine.ready_path(&next_vid).is_some() {
                let gen = self.generation.load(Ordering::SeqCst);
                {
                    let mut q = self.queue.lock().await;
                    q.lookahead_loaded = None;
                    q.lookahead_is_karaoke = false;
                    q.lookahead_karaoke_model = None;
                    let _ = self.player.clear_playlist();
                }
                self.prime_lookahead(gen).await;
            }
        }
    }

    fn now_playing_json(&self, item: &SongItem, stream_client: &str, live: bool) -> serde_json::Value {
        let rating = item.rating.or_else(|| {
            if self.db.is_local_liked(&item.video_id) {
                Some(innertube::Rating::Like)
            } else {
                None
            }
        });
        serde_json::json!({
            "videoId": item.video_id,
            "title": item.title,
            "artists": item.artists,
            "artistId": item.artist_id,
            "artistRuns": item.artist_runs,
            "thumbnail": item.thumbnail,
            "duration": item.duration,
            "album": item.album,
            "streamClient": stream_client,
            "rating": rating,
            "isVideo": item.is_video,
            "isEpisode": item.is_episode,
            "live": live,
        })
    }

    pub async fn playback_snapshot(&self) -> serde_json::Value {
        let (speed, semitones, reverb) = self.player.playback_params();
        if let Some(v) = self.link.remote_view().filter(|_| self.showing_remote()) {
            return serde_json::json!({
                "now": self.now_playing_json(&track_to_song(&v.track), "remote", false),
                "paused": !v.playing,
                "position": v.position_ms as f64 / 1000.0,
                "duration": remote_duration_ms(&v) as f64 / 1000.0,
                "volume": saved_volume(&self.db),
                "speed": speed,
                "semitones": semitones,
                "reverb": reverb,
                "live": false,
            });
        }
        let (duration, item, live) = {
            let q = self.queue.lock().await;
            (q.duration, q.items.get(q.current).cloned(), q.live)
        };
        serde_json::json!({
            "now": item.as_ref().map(|i| self.now_playing_json(i, "current", live)),
            "paused": !self.is_playing.load(Ordering::Relaxed),
            "position": self.current_position(),
            "duration": if duration > 0.0 { duration } else { item.as_ref().map_or(0.0, row_secs) },
            "volume": saved_volume(&self.db),
            "speed": speed,
            "semitones": semitones,
            "reverb": reverb,
        })
    }

    fn refresh_from_next(self: &std::sync::Arc<Self>, video_id: &str, gen: u64) {
        if !self.it.is_logged_in() || crate::local::is_local_song(video_id) {
            return;
        }
        self.refresh_playlist_twins(video_id);
        let me = self.clone();
        let video_id = video_id.to_owned();
        tauri::async_runtime::spawn(async move {
            let Some(client) = me.clients.get(innertube::METADATA_CLIENT) else { return };
            let epoch = me.rate_epoch.load(Ordering::SeqCst);
            let next = match me.it.next(client, Some(&video_id), None).await {
                Ok(next) => next,
                Err(e) => {
                    tracing::debug!(error = %e, "next refresh failed; keeping the snapshot");
                    return;
                }
            };

            if let Some(seed) = next.items.iter().find(|i| i.video_id == video_id) {
                let learned = {
                    let mut q = me.queue.lock().await;
                    let q = &mut *q;
                    let mut learned = false;
                    let rows = q.items.iter_mut().chain(q.shuffle_orig.iter_mut().flatten());
                    for item in rows.filter(|i| i.video_id == video_id) {
                        learned |= adopt_twin(item, seed);
                    }
                    learned
                };
                if learned {
                    me.emit_queue().await;
                }
            }
            let Some(rating) = next.rating else { return };
            if me.generation.load(Ordering::SeqCst) != gen
                || me.rate_epoch.load(Ordering::SeqCst) != epoch
            {
                return;
            }

            let changed = {
                let mut q = me.queue.lock().await;
                let mut changed = false;
                for item in q.items.iter_mut().filter(|i| i.video_id == video_id) {
                    changed |= item.rating != Some(rating);
                    item.rating = Some(rating);
                }
                changed
            };
            if !changed {
                return;
            }

            let _ =
                me.app.emit("rating", serde_json::json!({ "videoId": video_id, "rating": rating }));
        });
    }

    pub async fn update_queue_like(&self, video_id: &str, liked: bool) {
        let rating = if liked { innertube::Rating::Like } else { innertube::Rating::Indifferent };
        self.update_queue_rating(video_id, rating).await;
    }

    pub async fn update_queue_rating(&self, video_id: &str, rating: innertube::Rating) {
        let mut q = self.queue.lock().await;
        for item in q.items.iter_mut().filter(|i| i.video_id == video_id) {
            item.rating = Some(rating);
        }
    }

    fn refresh_playlist_twins(self: &std::sync::Arc<Self>, video_id: &str) {
        let me = self.clone();
        let video_id = video_id.to_owned();
        tauri::async_runtime::spawn(async move {
            let (playlist, epoch) = {
                let mut q = me.queue.lock().await;
                let q = &mut *q;
                let Some(playlist) = playlist_context(q.source_id.as_deref()) else { return };
                let from_playlist = q.items.get(q.current).is_some_and(|i| {
                    i.video_id == video_id && !i.queued && !i.queued_end && !i.autoplay
                });
                if !from_playlist {
                    return;
                }
                if q.paired.0 != q.epoch {
                    q.paired = (q.epoch, HashSet::new());
                }

                if !q.paired.1.insert(video_id.clone()) {
                    return;
                }
                (playlist, q.epoch)
            };
            let Some(client) = me.clients.get(innertube::METADATA_CLIENT) else { return };
            let next = match me.it.next(client, Some(&video_id), Some(&playlist)).await {
                Ok(next) => next,
                Err(e) => {
                    tracing::debug!(error = %e, "playlist next failed; keeping the twins we have");
                    return;
                }
            };
            let learned = {
                let mut q = me.queue.lock().await;
                let q = &mut *q;
                if q.epoch != epoch {
                    return;
                }
                for item in &next.items {
                    q.paired.1.insert(item.video_id.clone());
                    q.paired.1.extend(item.counterpart.clone());
                }
                let rows = q.items.iter_mut().chain(q.shuffle_orig.iter_mut().flatten());
                adopt_playlist_twins(rows, &next.items)
            };
            if !learned {
                return;
            }

            let moved = me.db.get_setting("music_videos").as_deref() != Some("false")
                && me.apply_version_preference().await;
            if !moved {
                me.emit_queue().await;
            }
        });
    }

    fn emit_now_playing(&self, item: &SongItem, stream_client: &str, live: bool) {
        self.emit_own("now-playing", self.now_playing_json(item, stream_client, live));
        self.emit_own("playback-state", "playing");
        if !self.showing_remote() {
            self.media_show(item);
            crate::windowtitle::apply(&self.app, Some(item));
        }
        if let Some(d) = &self.discord {
            d.set_track(item);
        }

        if stream_client != "restored"
            && self.db.get_setting("track_notifications").as_deref() == Some("true")
        {
            let even_focused = matches!(stream_client, "gapless" | "listen-together")
                && self.db.get_setting("track_notifications_focused").as_deref() == Some("true");
            crate::notify::track_changed(&self.app, &item.title, &item.artists, even_focused);
        }
        self.lastfm.set_track(item);
        self.last_media_push.store(0, Ordering::Relaxed);
    }

    fn media_show(&self, item: &SongItem) {
        if let Some(m) = &self.media {
            let cover = item.thumbnail.as_ref().map(|t| {
                if t.contains("://") {
                    crate::media::cover_url(t)
                } else {
                    format!("file://{t}")
                }
            });
            m.set_metadata(&item.title, &item.artists, item.album.as_deref(), cover.as_deref());
        }
    }

    pub fn media_set_volume(&self, volume: i64) {
        if let Some(m) = &self.media {
            m.set_volume(volume);
        }
        let mut v = Playback::new(PlaybackKind::SetVolume);
        v.volume = volume as f64 / 100.0;
        self.link.publish(v);
    }

    pub async fn set_playback_params(
        &self,
        speed: f64,
        semitones: i32,
        reverb: player::Reverb,
    ) -> Result<(), String> {
        let _effects = self.playback_effects.lock().await;
        if self.lt.in_room().await && speed != 1.0 {
            return Err("Tempo cannot be changed during shared listening".into());
        }
        self.apply_playback_params(speed, semitones, reverb).await
    }

    async fn apply_playback_params(
        &self,
        speed: f64,
        semitones: i32,
        reverb: player::Reverb,
    ) -> Result<(), String> {
        self.player.set_playback_params(speed, semitones, reverb).map_err(|e| e.to_string())?;
        self.media_refresh_timing().await;
        let _ = self.app.emit(
            "playback-params",
            serde_json::json!({ "speed": speed, "semitones": semitones, "reverb": reverb }),
        );
        Ok(())
    }

    async fn reset_tempo(&self, live: bool) -> Result<(), String> {
        let _effects = self.playback_effects.lock().await;
        let (speed, semitones, reverb) = self.player.playback_params();
        if speed != 1.0 && (live || self.lt.in_room().await) {
            self.apply_playback_params(1.0, semitones, reverb).await?;
        }
        Ok(())
    }

    pub async fn media_refresh_timing(&self) {
        let secs = self.queue.lock().await.duration;
        let speed = self.player.speed();
        if let Some(m) = &self.media {
            if secs > 0.0 {
                m.set_duration(secs, speed);
            }
            self.media_set_playing(self.is_playing.load(Ordering::Relaxed));
        }
        if let Some(d) = &self.discord {
            if secs > 0.0 {
                d.set_duration(secs, speed);
            }
            d.set_position(self.current_position(), speed);
        }
    }

    pub fn media_set_playing(&self, playing: bool) {
        if playing {
            self.auto_paused.store(false, Ordering::Relaxed);
        }
        self.is_playing.store(playing, Ordering::Relaxed);
        if let Some(m) = &self.media {
            let pos = self.current_position();
            *self.last_media_state.lock().unwrap() = Some((playing, pos));
            m.set_playback(playing, pos, self.player.speed());
        }
        #[cfg(target_os = "windows")]
        crate::taskbar::set_playing(&self.app, playing);
        #[cfg(target_os = "linux")]
        crate::inhibit::set_playing(playing);
        if let Some(d) = &self.discord {
            d.set_playing(playing);
        }
    }

    pub fn set_discord_enabled(&self, on: bool) {
        if let Some(d) = &self.discord {
            d.set_enabled(on);
        }
    }

    pub fn set_auto_pause_enabled(self: &Arc<Self>, on: bool) {
        self.auto_pause_enabled.store(on, Ordering::Relaxed);
        self.auto_pause_gen.fetch_add(1, Ordering::SeqCst); // cancels anything pending
        if on {
            if self.external_audio.load(Ordering::Relaxed) {
                self.schedule_auto_pause(true);
            }
        } else {
            self.auto_paused.store(false, Ordering::Relaxed);
            self.external_audio.store(false, Ordering::Relaxed);
        }
    }

    #[cfg_attr(not(any(windows, target_os = "linux")), allow(dead_code))]
    pub fn auto_pause_enabled(&self) -> bool {
        self.auto_pause_enabled.load(Ordering::Relaxed)
    }

    #[cfg_attr(not(any(windows, target_os = "linux")), allow(dead_code))]
    pub fn on_external_audio(self: &Arc<Self>, active: bool) {
        if self.external_audio.swap(active, Ordering::Relaxed) == active {
            return;
        }
        self.schedule_auto_pause(active);
    }

    fn schedule_auto_pause(self: &Arc<Self>, active: bool) {
        let generation = self.auto_pause_gen.fetch_add(1, Ordering::SeqCst) + 1;
        if !self.auto_pause_enabled.load(Ordering::Relaxed) {
            return;
        }
        let me = self.clone();
        tauri::async_runtime::spawn(async move {
            tokio::time::sleep(if active { AUTO_PAUSE_DELAY } else { AUTO_RESUME_DELAY }).await;
            if me.auto_pause_gen.load(Ordering::SeqCst) != generation
                || !me.auto_pause_enabled.load(Ordering::Relaxed)
            {
                return;
            }
            me.apply_external_audio(active).await;
        });
    }

    async fn apply_external_audio(self: &Arc<Self>, active: bool) {
        if self.lt.in_room().await || self.showing_remote() {
            return;
        }
        if active {
            if self.player.is_idle() || self.player.is_paused() {
                return;
            }
            self.auto_paused.store(true, Ordering::Relaxed);
            let _ = self.player.pause();
        } else if self.auto_paused.swap(false, Ordering::Relaxed) && self.player.is_paused() {
            let _ = self.player.play();
        }
    }

    pub fn set_discord_config(&self, json: &str) {
        if let Some(d) = &self.discord {
            d.set_config(crate::discord::RpcConfig::parse(Some(json)));
        }
    }

    pub fn playback_clock(&self) -> Option<serde_json::Value> {
        if self.showing_remote() {
            return None;
        }
        let before = std::time::SystemTime::now();
        let position = self.player.clock()?;
        let at = before + before.elapsed().unwrap_or_default() / 2;
        let at_ms = at.duration_since(std::time::UNIX_EPOCH).ok()?.as_secs_f64() * 1000.0;
        Some(serde_json::json!({
            "position": position,
            "atMs": at_ms,
            "speed": self.player.speed(),
            "paused": !self.is_playing.load(Ordering::Relaxed),
        }))
    }

    pub fn current_position(&self) -> f64 {
        f64::from_bits(self.latest_position.load(Ordering::SeqCst))
    }

    pub async fn next_in_queue(self: &std::sync::Arc<Self>) {
        if self.link_route(|_| Some(RemoteAction::Next)) {
            return;
        }
        self.next_in_queue_local().await;
    }

    async fn next_in_queue_local(self: &std::sync::Arc<Self>) {
        let i = {
            let q = self.queue.lock().await;
            let repeat = if q.repeat == RepeatMode::One { RepeatMode::All } else { q.repeat };
            next_index(q.items.len(), q.current, repeat)
        };
        match i {
            Some(i) => self.play_index(i).await,
            None => {
                let gen = self.generation.load(Ordering::SeqCst);
                if self.extend_queue_radio(gen).await > 0 {
                    let next = self.queue.lock().await.current + 1;
                    self.play_index(next).await;
                }
            }
        }
    }

    pub async fn prev_in_queue(self: &std::sync::Arc<Self>) {
        if self.link_route(|_| Some(RemoteAction::Previous)) {
            return;
        }
        if self.current_position() > PREV_REWIND_SECS && !self.lt.is_guest().await {
            let _ = self.user_seek(0.0).await;
            return;
        }

        if self.restore_prev_context().await {
            return;
        }
        let i = self.queue.lock().await.current.saturating_sub(1);
        self.play_index(i).await;
    }

    pub async fn restore_prev_context(self: &std::sync::Arc<Self>) -> bool {
        if self.lt.is_guest().await {
            return false;
        }
        let prev = {
            let mut q = self.queue.lock().await;
            if q.current != 0 {
                return false;
            }
            match q.prev_context.take() {
                Some(prev) => prev,
                None => return false,
            }
        };
        let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
        let (video_id, position) = self.queue.lock().await.restore_context(prev);
        if position > 1.0 {
            *self.pending_seek.lock().unwrap() = Some((video_id, position));
        }
        self.latest_position.store(0f64.to_bits(), Ordering::SeqCst);
        if self.start_current(gen).await {
            self.prime_lookahead(gen).await;
        }
        true
    }

    async fn emit_queue(&self) {
        let q = self.queue.lock().await;
        let fingerprint = queue_fingerprint(&q.items);
        let unchanged =
            self.last_queue_fingerprint.swap(fingerprint, Ordering::Relaxed) == fingerprint;
        let payload = if unchanged {
            serde_json::json!({
                "currentIndex": q.current,
                "shuffle": q.shuffle_orig.is_some(),
                "repeat": q.repeat,
                "sourceName": &q.source_name,
                "sourceId": &q.source_id,
                "prevTrack": prev_track_title(&q),
                "current": q.items.get(q.current),
                "autoplay": self.autoplay_enabled(),
            })
        } else {
            serde_json::json!({
                "items": &q.items,
                "currentIndex": q.current,
                "shuffle": q.shuffle_orig.is_some(),
                "repeat": q.repeat,
                "sourceName": &q.source_name,
                "sourceId": &q.source_id,
                "prevTrack": prev_track_title(&q),
                "autoplay": self.autoplay_enabled(),
            })
        };
        self.emit_own(if unchanged { "queue-index" } else { "queue-changed" }, payload);
        if self.link.linked() {
            self.link.publish_status(link_status(&q, self.autoplay_enabled()));
        }
    }

    async fn emit_queue_appended(&self, added: usize) {
        let q = self.queue.lock().await;
        let start = q.items.len().saturating_sub(added);
        let payload = serde_json::json!({
            "items": &q.items[start..],
            "len": q.items.len(),
            "currentIndex": q.current,
        });

        self.last_queue_fingerprint.store(queue_fingerprint(&q.items), Ordering::Relaxed);
        self.emit_own("queue-appended", payload);
        if self.link.linked() {
            self.link.publish_status(link_status(&q, self.autoplay_enabled()));
        }
    }

    fn emit_error(&self, video_id: &str, message: &str) {
        tracing::error!(video_id, message, "playback error");
        let _ = self
            .app
            .emit("playback-error", serde_json::json!({ "videoId": video_id, "message": message }));
    }

    fn emit_guest_hint(&self) {
        let _ = self.app.emit(
            "playback-notice",
            serde_json::json!({ "message": "The host controls playback — click a song to add it to the session queue" }),
        );
    }

    fn emit_notice(&self, message: &str) {
        tracing::info!(message, "playback notice");
        let _ = self.app.emit("playback-notice", serde_json::json!({ "message": message }));
    }

    fn emit_skip(&self, title: &str, reason: &str) {
        tracing::warn!(title, reason, "skipping unplayable track");
        let _ = self.app.emit(
            "playback-notice",
            serde_json::json!({ "message": format!("Skipped ({reason}): {title}") }),
        );
    }

    pub async fn queue_snapshot(&self) -> serde_json::Value {
        if let Some(v) = self.link.remote_view().filter(|_| self.showing_remote()) {
            return remote_queue_json(&v);
        }
        let q = self.queue.lock().await;
        serde_json::json!({
            "items": &q.items,
            "currentIndex": q.current,
            "shuffle": q.shuffle_orig.is_some(),
            "repeat": q.repeat,
            "sourceName": &q.source_name,
            "sourceId": &q.source_id,
            "prevTrack": prev_track_title(&q),
            "autoplay": self.autoplay_enabled(),
        })
    }

    pub async fn on_position(&self, pos: f64) {
        self.record_position(pos);
        self.hear(pos);
        if let Some(engine) = self.karaoke_engine() {
            if let Some(vid) = engine.playing_stream() {
                if !engine.stream_complete(&vid)
                    && engine.stream_ready_secs(&vid, pos) < 0.5
                    && engine.take_playing_stream(&vid)
                {
                    if let Some(me) = self.app.try_state::<std::sync::Arc<AppState>>() {
                        let me = me.inner().clone();
                        tauri::async_runtime::spawn(async move {
                            me.karaoke_stream_fallback(&vid).await;
                        });
                    }
                }
            }
        }

        if self.history_pinged.load(Ordering::Relaxed) {
            return;
        }
        let crossed = {
            let q = self.queue.lock().await;
            if pos >= history_threshold(q.duration)
                && !self.history_pinged.swap(true, Ordering::Relaxed)
            {
                Some((q.playback_ping.clone(), q.cpn.clone(), q.items.get(q.current).cloned()))
            } else {
                None
            }
        };
        let Some((ping, cpn, played)) = crossed else { return };

        if let Some(item) = played {
            if let Ok(json) = serde_json::to_string(&item) {
                let mut l = self.listen.lock().unwrap();
                l.row = self.db.record_listen(&item.video_id, &json, now_secs(), l.heard as i64);
                l.saved = l.heard;
            }
        }

        if !self.history_enabled() || !self.it.is_logged_in() {
            return;
        }
        let Some(ping) = ping else {
            tracing::info!(
                "no watch-history ping for this play (no client returned a tracking URL)"
            );
            return;
        };

        let Some(client) = self.clients.get(&ping.client).cloned() else {
            tracing::warn!(client = %ping.client, "watch-history ping: unknown client");
            return;
        };
        let it = self.it.clone();
        tauri::async_runtime::spawn(async move {
            match it.register_playback(&client, &ping.url, &cpn, None).await {
                Ok(()) => tracing::debug!(client = %ping.client, "watch-history ping sent"),
                Err(e) => tracing::warn!(error = %e, "watch-history ping failed"),
            }
        });
    }

    pub async fn on_duration(&self, secs: f64) {
        if secs.is_finite() && secs > 0.0 {
            self.queue.lock().await.duration = secs;
            let speed = self.player.speed();
            if let Some(m) = &self.media {
                m.set_duration(secs, speed);
            }
            if let Some(d) = &self.discord {
                d.set_duration(secs, speed);
            }
            self.lastfm.set_duration(secs);
        }
    }

    fn history_enabled(&self) -> bool {
        self.db.get_setting("enable_history").map(|v| v != "false").unwrap_or(true)
    }

    fn sticky_shuffle(&self) -> bool {
        self.db.get_setting("sticky_shuffle").as_deref() == Some("true")
    }

    fn shuffle_whole_queue(&self) -> bool {
        self.db.get_setting("shuffle_whole_queue").as_deref() == Some("true")
    }

    fn autoplay_enabled(&self) -> bool {
        self.db.get_setting("autoplay").map(|v| v != "false").unwrap_or(true)
    }

    fn freshen_radio(&self, items: &mut [SongItem]) {
        const RECENT: i64 = 30 * 24 * 3600;
        let heard = self.db.last_played(now_secs() - RECENT).into_iter().collect();
        freshen(items, &heard);
    }

    async fn end_hydration(&self, gen: u64) {
        let mut q = self.queue.lock().await;
        if q.hydrating == Some(gen) {
            q.hydrating = None;
        }
    }

    async fn extend_queue_radio(self: &std::sync::Arc<Self>, gen: u64) -> usize {
        const AUTOPLAY_BATCH: usize = 20;
        if !self.autoplay_enabled() || self.lt.is_guest().await {
            return 0;
        }
        let (last_video, seed) = {
            let q = self.queue.lock().await;
            if q.hydrating == Some(gen) {
                return 0;
            }
            if q.repeat != RepeatMode::Off {
                return 0;
            }
            if q.items.len().saturating_sub(q.current) > 2 {
                return 0; // tail not near yet
            }
            let Some(last) = q.items.last() else { return 0 };
            if q.radio_seed.is_none() && crate::local::is_local_song(&last.video_id) {
                return 0;
            }
            let seed = q.radio_seed.clone().unwrap_or_else(|| format!("RDAMVM{}", last.video_id));
            (last.video_id.clone(), seed)
        };
        let Some(client) = self.clients.get(innertube::METADATA_CLIENT) else { return 0 };
        let fresh = match self.it.next(client, Some(&last_video), Some(&seed)).await {
            Ok(next) => next.items,
            Err(e) => {
                tracing::warn!(error = %e, "autoplay radio fetch failed");
                return 0;
            }
        };
        let added = self.absorb_radio(fresh, gen, &seed, AUTOPLAY_BATCH).await;
        if added > 0 {
            return added;
        }
        if self.generation.load(Ordering::SeqCst) != gen {
            return 0;
        }
        if crate::blocked::list(&self.db).is_empty() {
            return 0;
        }
        let song_seed = format!("RDAMVM{last_video}");
        let Ok((fresh, seed)) = self.fetch_radio(Some(&last_video), &song_seed).await else {
            return 0;
        };
        self.absorb_radio(fresh, gen, &seed, AUTOPLAY_BATCH).await
    }

    async fn absorb_radio(
        self: &std::sync::Arc<Self>,
        mut fresh: Vec<SongItem>,
        gen: u64,
        seed: &str,
        cap: usize,
    ) -> usize {
        if self.generation.load(Ordering::SeqCst) != gen {
            return 0;
        }

        if !self.autoplay_enabled() {
            return 0;
        }

        self.freshen_radio(&mut fresh);
        let (added, trimmed) = {
            let mut q = self.queue.lock().await;
            let existing: HashSet<String> = q.items.iter().map(|i| i.video_id.clone()).collect();
            let added = merge_radio(&mut q.items, fresh, existing, cap);
            let trimmed = if added > 0 && q.shuffle_orig.is_none() {
                let cur = q.current;
                let dropped = trim_played(&mut q.items, cur, KEEP_PLAYED);
                if dropped > 0 {
                    q.current -= dropped;
                    q.lookahead_loaded = q.lookahead_loaded.map(|i| i.saturating_sub(dropped));
                }
                dropped
            } else {
                0
            };
            (added, trimmed)
        };
        if added > 0 {
            tracing::info!(added, trimmed, seed = %seed, "autoplay extended the queue");
            if trimmed == 0 {
                self.emit_queue_appended(added).await;
            } else {
                self.emit_queue().await;
            }
            self.persist_queue().await;
            self.lt_broadcast_queue().await;
            self.prime_lookahead(gen).await;
        }
        added
    }

    async fn persist_queue(&self) {
        let (index_json, blob) = {
            let q = self.queue.lock().await;
            let fingerprint = queue_fingerprint(&q.items);
            let index_json = serde_json::json!({
                "current": q.current,
                "repeat": q.repeat,
                "fp": fingerprint.to_string(),
            })
            .to_string();
            let persist_fp = persist_fingerprint(&q);
            let changed =
                self.last_persisted_fingerprint.swap(persist_fp, Ordering::Relaxed) != persist_fp;
            let blob = changed.then(|| {
                serde_json::json!({
                    "items": &q.items,
                    "current": q.current,
                    "repeat": q.repeat,
                    "shuffleOrig": &q.shuffle_orig,
                    "radioSeed": &q.radio_seed,
                    "sourceName": &q.source_name,
                    "sourceId": &q.source_id,
                    "radio": q.radio,
                })
                .to_string()
            });
            (index_json, blob)
        };
        if let Some(blob) = blob {
            self.db.set_setting("queue_json", &blob);
        }
        self.db.set_setting("queue_index", &index_json);
    }

    pub async fn restore_queue(self: &std::sync::Arc<Self>) {
        let Some(json) = self.db.get_setting("queue_json") else { return };
        let Ok(saved) = serde_json::from_str::<serde_json::Value>(&json) else { return };
        let items: Vec<SongItem> = saved
            .get("items")
            .and_then(|v| serde_json::from_value(v.clone()).ok())
            .unwrap_or_default();
        if items.is_empty() {
            return;
        }
        let mut current = (saved.get("current").and_then(|v| v.as_u64()).unwrap_or(0) as usize)
            .min(items.len() - 1);
        let mut repeat: RepeatMode = saved
            .get("repeat")
            .and_then(|v| serde_json::from_value(v.clone()).ok())
            .unwrap_or_default();
        let shuffle_orig: Option<Vec<SongItem>> =
            saved.get("shuffleOrig").and_then(|v| serde_json::from_value(v.clone()).ok()).flatten();
        let radio_seed: Option<String> =
            saved.get("radioSeed").and_then(|v| v.as_str()).map(str::to_owned);
        let source_name: Option<String> =
            saved.get("sourceName").and_then(|v| v.as_str()).map(str::to_owned);
        let source_id: Option<String> =
            saved.get("sourceId").and_then(|v| v.as_str()).map(str::to_owned);
        let radio = saved.get("radio").and_then(|v| v.as_bool()).unwrap_or(false);
        let items_fp = queue_fingerprint(&items).to_string();
        if let Some(idx) = self
            .db
            .get_setting("queue_index")
            .and_then(|s| serde_json::from_str::<serde_json::Value>(&s).ok())
            .filter(|idx| idx.get("fp").and_then(|v| v.as_str()) == Some(items_fp.as_str()))
        {
            if let Some(c) = idx.get("current").and_then(|v| v.as_u64()) {
                current = (c as usize).min(items.len() - 1);
            }
            if let Some(r) = idx.get("repeat").and_then(|v| serde_json::from_value(v.clone()).ok())
            {
                repeat = r;
            }
        }
        let live = self.db.get_setting("live_video").as_deref() == Some(&items[current].video_id);
        let pos = self.db.get_setting("queue_position").and_then(|s| s.parse::<f64>().ok());
        if let Some(p) = pos.filter(|p| *p > 0.0 && !live) {
            *self.pending_seek.lock().unwrap() = Some((items[current].video_id.clone(), p));
            self.latest_position.store(p.to_bits(), Ordering::SeqCst);
        }
        {
            let mut q = self.queue.lock().await;
            q.current = current;
            q.items = items;
            q.repeat = repeat;
            q.shuffle_orig = shuffle_orig;
            q.radio_seed = radio_seed;
            q.source_name = source_name;
            q.source_id = source_id;
            q.radio = radio;
            q.live = live;
        }
        if repeat == RepeatMode::One {
            let _ = self.player.set_loop_file(true);
        }
        if let Some(item) = self.current_item().await {
            self.media_set_playing(false);
            self.emit_now_playing(&item, "restored", live);
            self.refresh_from_next(&item.video_id, self.generation.load(Ordering::SeqCst));
            self.emit_own("playback-state", "paused");
            self.emit_own("position", serde_json::json!({ "position": self.current_position() }));
            self.emit_own("duration", serde_json::json!({ "duration": row_secs(&item) }));
        }
        self.emit_queue().await;
    }

    pub async fn play_on_start(self: &std::sync::Arc<Self>) {
        let enabled = || self.db.get_setting("play_on_start").as_deref() == Some("true");
        if !enabled() {
            return;
        }
        let Some(item) = self.current_item().await else { return };
        crate::UI_MOUNTED.notified().await;
        if !crate::local::is_local_song(&item.video_id) && !crate::http::wait_for_network().await {
            return;
        }

        if !enabled() || !self.player.is_idle() || self.showing_remote() || self.lt.is_guest().await
        {
            return;
        }
        let current = self.queue.lock().await.current;
        self.play_index(current).await;
    }

    fn record_position(&self, pos: f64) {
        self.latest_position.store(pos.to_bits(), Ordering::SeqCst);
        let now = now_secs() as u64;
        if now.saturating_sub(self.last_pos_persist.load(Ordering::Relaxed)) >= 5 {
            self.last_pos_persist.store(now, Ordering::Relaxed);
            self.db.set_setting("queue_position", &pos.to_string());
        }
        if now.saturating_sub(self.last_media_push.load(Ordering::Relaxed)) >= 1 {
            self.last_media_push.store(now, Ordering::Relaxed);
            let playing = self.is_playing.load(Ordering::Relaxed);
            let speed = self.player.speed();
            if let Some(m) = &self.media {
                let mut last = self.last_media_state.lock().unwrap();
                let send = match *last {
                    None => true,
                    Some((p, at)) => p != playing || (pos - at).abs() > 2.0,
                };
                if send {
                    *last = Some((playing, pos));
                    drop(last);
                    m.set_playback(playing, pos, speed);
                }
            }
            if let Some(d) = &self.discord {
                d.set_position(pos, speed);
            }
            self.lastfm.set_position(pos);
        }
    }
    pub async fn on_looped(&self) {
        let duration = {
            let mut q = self.queue.lock().await;
            q.cpn = innertube::generate_cpn();
            self.history_pinged.store(false, Ordering::Relaxed);
            self.end_listen();
            q.duration
        };
        if let Some(item) = self.current_item().await {
            self.lastfm.set_track(&item);
            self.lastfm.set_duration(duration);
        }
    }

    pub fn flush_position(&self) {
        let pos = f64::from_bits(self.latest_position.load(Ordering::SeqCst));
        self.db.set_setting("queue_position", &pos.to_string());
        self.save_listen(&mut self.listen.lock().unwrap());
    }

    fn hear(&self, pos: f64) {
        let mut l = self.listen.lock().unwrap();
        if let Some(last) = l.last_pos {
            let step = pos - last;
            if step > 0.0 && step < 2.0 && self.is_playing.load(Ordering::Relaxed) {
                l.heard += step;
            }
        }
        l.last_pos = Some(pos);
        if l.heard - l.saved >= 30.0 {
            self.save_listen(&mut l);
        }
    }

    fn save_listen(&self, l: &mut Listen) {
        if let Some(row) = l.row.filter(|_| l.heard > l.saved) {
            self.db.set_listen_secs(row, l.heard as i64);
            l.saved = l.heard;
        }
    }

    /// A new track starts: settle the play before it and count this one from zero.
    fn end_listen(&self) {
        let mut l = self.listen.lock().unwrap();
        self.save_listen(&mut l);
        *l = Listen::default();
    }

    pub fn clear_caches(&self) {
        self.db.clear_stream_cache();
        self.db.delete_setting("potoken_session");
        if let Ok(entries) = std::fs::read_dir(&self.cache_dir) {
            for e in entries.flatten() {
                let _ = std::fs::remove_file(e.path());
            }
        }
    }

    pub async fn apply_sync(self: &std::sync::Arc<Self>, cmd: SyncCommand) {
        if let Err(error) = self.reset_tempo(false).await {
            let _ = self.player.pause();
            self.emit_error("", &format!("Could not restore shared playback tempo: {error}"));
            return;
        }
        match cmd {
            SyncCommand::HostSeed => {
                self.apply_crossfade().await;
                self.lt_host_seed().await
            }

            SyncCommand::Release => {
                self.apply_crossfade().await;
                self.prime_lookahead(self.generation.load(Ordering::SeqCst)).await;
            }
            SyncCommand::ApplyState(state) => {
                self.apply_crossfade().await;
                self.lt_apply_state(state).await
            }
            SyncCommand::ChangeTrack { track: Some(track), position_ms, playing, queue } => {
                self.lt_apply_change_track(track, position_ms, playing, queue).await
            }

            SyncCommand::ChangeTrack { track: None, queue, .. } => {
                let _ = self.player.pause();
                self.lt_mirror_queue(queue).await;
            }
            SyncCommand::Play { position_ms } => self.lt_apply_play(position_ms).await,
            SyncCommand::Pause { position_ms } => self.lt_apply_pause(position_ms).await,
            SyncCommand::Seek { position_ms } => {
                let _ = self.player.seek(position_ms as f64 / 1000.0);
            }
            SyncCommand::SyncQueue { queue } => self.lt_mirror_queue(queue).await,
            SyncCommand::GuestAdd { track } => self.lt_enqueue_track(track).await,
        }
    }

    async fn lt_apply_state(&self, state: listen_protocol::RoomState) {
        let Some(track) = state.current_track else {
            let _ = self.player.pause();
            return;
        };
        let already_loaded = {
            let q = self.queue.lock().await;
            q.items.get(q.current).map(|i| i.video_id == track.id).unwrap_or(false)
        };
        if already_loaded && !self.player.is_idle() {
            let target = state.position_ms as f64 / 1000.0;
            if state.is_playing {
                if (self.current_position() - target).abs() > 0.35 {
                    let _ = self.player.seek(target);
                }
                let _ = self.player.play();
            } else {
                if target > 0.5 {
                    let _ = self.player.seek(target);
                }
                let _ = self.player.pause();
            }

            self.lt_mirror_queue(state.queue).await;
        } else {
            self.lt_apply_change_track(track, state.position_ms, state.is_playing, state.queue)
                .await;
        }
    }

    async fn lt_apply_change_track(
        &self,
        track: Track,
        position_ms: i64,
        playing: bool,
        upcoming: Vec<Track>,
    ) {

        let t0 = std::time::Instant::now();
        let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
        {
            let mut q = self.queue.lock().await;
            let mut items = vec![track_to_song(&track)];
            items.extend(upcoming.iter().map(track_to_song));
            q.items = items;
            q.epoch += 1;
            q.current = 0;
            q.prev_context = None;
            q.lookahead_loaded = None;
            q.shuffle_orig = None;
            q.radio_seed = None;
            q.source_name = None;
            q.source_id = None;
            if q.retried.as_deref() != Some(track.id.as_str()) {
                q.retried = None;
            }
        }

        let data = match self.resolve(&track.id, false, track.duration_ms / 1000).await {
            Ok(d) => d,
            Err(e) => {
                self.emit_error(&track.id, &e.to_string());
                return;
            }
        };
        if self.generation.load(Ordering::SeqCst) != gen {
            return;
        }

        let target_ms =
            if playing { position_ms + t0.elapsed().as_millis() as i64 } else { position_ms };
        let pos = target_ms as f64 / 1000.0;
        let stream_url = mpv_stream_url(&data);
        if let Err(e) = self.player.load(
            &stream_url,
            &data.headers,
            self.track_gain(data.loudness_db),
            (pos > 0.5).then_some(pos),
            data.live,
        ) {
            self.emit_error(&track.id, &e.to_string());
            return;
        }
        let _ = if playing { self.player.play() } else { self.player.pause() };
        {
            let mut q = self.queue.lock().await;
            q.current_loudness_db = data.loudness_db;
            q.current_client = Some(data.stream_client.clone());
            q.current_from_cache = data.from_cache;
            q.playback_ping = data.playback_ping.clone();
            q.cpn = innertube::generate_cpn();
            self.history_pinged.store(false, Ordering::Relaxed);
            self.end_listen();
            q.duration = 0.0;
            q.live = data.live;
            let cur = q.current;
            if let Some(qi) = q.items.get_mut(cur).filter(|qi| qi.video_id == track.id) {
                backfill_metadata(
                    qi,
                    data.duration.as_deref(),
                    data.artists.as_deref(),
                    data.is_video,
                    data.is_episode,
                );
            }
        }
        if let Some(item) = self.current_item().await {
            self.emit_now_playing(&item, "listen-together", data.live);
            let st = tauri::Manager::state::<Arc<AppState>>(&self.app).inner().clone();
            st.attach_video(&item.video_id, item.is_video, &stream_url);
        }
        if !playing {
            self.emit_own("playback-state", "paused");
        }
        self.emit_queue().await;
        if playing {
            let lt = self.lt.clone();
            tauri::async_runtime::spawn(async move {
                tokio::time::sleep(std::time::Duration::from_millis(1200)).await;
                lt.request_sync().await;
            });
        }

        self.lt_broadcast_current_track(target_ms, playing).await;
        if let Some(next) = upcoming.first() {
            let st = tauri::Manager::state::<Arc<AppState>>(&self.app).inner().clone();
            let (id, secs) = (next.id.clone(), next.duration_ms / 1000);
            tauri::async_runtime::spawn(async move {
                if st.generation.load(Ordering::SeqCst) == gen {
                    let _ = st.resolve(&id, false, secs).await;
                }
            });
        }
    }

    async fn lt_apply_play(&self, position_ms: i64) {
        let cur_ms = (self.current_position() * 1000.0) as i64;
        if (cur_ms - position_ms).abs() > 2000 {
            let _ = self.player.seek(position_ms as f64 / 1000.0);
        }
        let _ = self.player.play();
    }

    async fn lt_apply_pause(&self, position_ms: i64) {
        let cur_ms = (self.current_position() * 1000.0) as i64;
        if (cur_ms - position_ms).abs() > 2000 {
            let _ = self.player.seek(position_ms as f64 / 1000.0);
        }
        let _ = self.player.pause();
    }

    async fn lt_broadcast_current_track(&self, position_ms: i64, playing: bool) {
        let lt_host = self.lt.is_host().await;
        if !lt_host && !self.link.linked() {
            return;
        }
        let Some(p) = self.current_change_track(position_ms, playing).await else { return };
        if self.link.publish(p.clone()) == Publish::Sent {
            self.link_publish_volume();
            self.link_publish_status().await;
        }
        if lt_host {
            self.lt.broadcast_playback(p).await;
        }
    }

    async fn current_change_track(&self, position_ms: i64, playing: bool) -> Option<Playback> {
        let q = self.queue.lock().await;
        let cur = q.items.get(q.current)?;
        let mut p = Playback::at(PlaybackKind::ChangeTrack, position_ms);
        let mut track = song_to_track(cur);
        if track.duration_ms == 0 && q.duration > 0.0 {
            track.duration_ms = (q.duration * 1000.0) as i64;
        }
        p.track = Some(track);
        p.queue = Some(q.items.iter().skip(q.current + 1).take(50).map(song_to_track).collect());
        p.playing = playing;
        Some(p)
    }

    async fn link_publish(&self, p: Playback) {
        if self.link.publish(p.clone()) == Publish::Takeover {
            if let Some(ct) = self.current_change_track(p.position_ms, true).await {
                self.link.publish(ct);
                self.link_publish_volume();
                self.link_publish_status().await;
            }
        }
    }

    async fn link_publish_status(&self) {
        if self.link.linked() {
            self.link
                .publish_status(link_status(&*self.queue.lock().await, self.autoplay_enabled()));
        }
    }

    async fn link_row(&self, index: usize, id: &str) -> Option<usize> {
        let q = self.queue.lock().await;
        let at = |i: usize| q.items.get(i).map(|s| s.video_id.as_str());
        if at(index).is_some_and(|v| v == id || (id.is_empty() && crate::local::is_local_song(v))) {
            return Some(index);
        }
        (!id.is_empty()).then(|| q.items.iter().position(|s| s.video_id == id)).flatten()
    }

    fn link_publish_volume(&self) {
        let mut v = Playback::new(PlaybackKind::SetVolume);
        v.volume = self.player.volume() as f64 / 100.0;
        self.link.publish(v);
    }

    pub async fn apply_crossfade(&self) {
        let secs = if self.lt.in_room().await { None } else { saved_crossfade(&self.db) };
        self.player.set_crossfade(secs);
    }

    async fn lt_host_seed(&self) {
        let position_ms = (self.current_position() * 1000.0) as i64;
        let playing = self.is_playing.load(Ordering::Relaxed);
        self.lt_broadcast_current_track(position_ms, playing).await;
    }

    pub async fn lt_on_play_state(&self, playing: bool) {
        let lt_host = self.lt.is_host().await;
        if !lt_host && !self.link.linked() {
            return;
        }
        let pos_ms = (self.current_position() * 1000.0) as i64;
        let p = if playing {
            let mut p = Playback::at(PlaybackKind::Play, pos_ms);
            p.playing = true;
            p
        } else {
            Playback::at(PlaybackKind::Pause, pos_ms)
        };
        self.link_publish(p.clone()).await;
        if lt_host {
            self.lt.broadcast_playback(p).await;
        }
    }

    pub async fn user_seek(&self, position: f64) -> Result<(), String> {
        let position_ms = (position.max(0.0) * 1000.0) as i64;
        if self.link_route(|_| Some(RemoteAction::Seek { position_ms })) {
            *self.remote_hold.lock().unwrap() =
                Some(std::time::Instant::now() + std::time::Duration::from_millis(1500));
            let _ = self.app.emit("position", serde_json::json!({ "position": position.max(0.0) }));
            return Ok(());
        }
        if self.lt.is_guest().await {
            return Ok(());
        }
        if self.player.is_idle() {
            if let Some(item) = self.current_item().await {
                *self.pending_seek.lock().unwrap() = Some((item.video_id, position));
                self.latest_position.store(position.to_bits(), Ordering::SeqCst);
            }
            return Ok(());
        }
        self.player.seek(position).map_err(|e| e.to_string())?;
        let p = Playback::at(PlaybackKind::Seek, (position * 1000.0) as i64);
        self.link.publish(p.clone());
        if self.lt.is_host().await {
            self.lt.broadcast_playback(p).await;
        }
        Ok(())
    }

    pub async fn toggle_shuffle(self: &std::sync::Arc<Self>) {
        if self.link_route(|v| {
            Some(RemoteAction::SetShuffle { on: !v.status.as_ref().is_some_and(|s| s.shuffle) })
        }) {
            return;
        }
        if self.lt.is_guest().await {
            self.emit_guest_hint();
            return;
        }
        {
            let mut q = self.queue.lock().await;
            if q.items.is_empty() {
                return;
            }
            if let Some(orig) = q.shuffle_orig.take() {
                let playing = q.items[q.current].video_id.clone();
                let fallback = q.current;
                let heard: HashSet<String> =
                    q.items[..=q.current].iter().map(|i| i.video_id.clone()).collect();
                let (items, idx) = unshuffled(orig, &heard, &playing, fallback);
                q.items = items;
                q.current = idx;
            } else {
                q.shuffle_orig = Some(q.items.clone());
                let current = q.current;
                shuffle_upcoming(&mut q.items, current, self.shuffle_whole_queue());
            }

            if q.lookahead_loaded.take().is_some() {
                let _ = self.player.clear_playlist();
            }
        }
        self.emit_queue().await;
        self.persist_queue().await;
        let gen = self.generation.load(Ordering::SeqCst);
        self.prime_lookahead(gen).await;
        self.extend_queue_radio(gen).await;
        self.lt_broadcast_queue().await;
    }

    pub async fn set_repeat(self: &std::sync::Arc<Self>, mode: RepeatMode) {
        if self.link_route(|_| {
            let mode = serde_json::to_value(mode).ok()?.as_str()?.to_string();
            Some(RemoteAction::SetRepeat { mode })
        }) {
            return;
        }
        self.update_repeat(|_| mode).await;
    }

    pub async fn cycle_repeat(self: &std::sync::Arc<Self>) {
        self.update_repeat(|mode| match mode {
            RepeatMode::Off => RepeatMode::All,
            RepeatMode::All => RepeatMode::One,
            RepeatMode::One => RepeatMode::Off,
        })
        .await;
    }

    async fn update_repeat(
        self: &std::sync::Arc<Self>,
        next: impl FnOnce(RepeatMode) -> RepeatMode,
    ) {
        if self.lt.is_guest().await {
            self.emit_guest_hint();
            return;
        }
        {
            let mut q = self.queue.lock().await;
            q.repeat = next(q.repeat);
            let _ = self.player.set_loop_file(q.repeat == RepeatMode::One);
        }
        self.emit_queue().await;
        self.persist_queue().await;
        self.prime_lookahead(self.generation.load(Ordering::SeqCst)).await;
    }

    pub async fn play_next(
        self: &std::sync::Arc<Self>,
        items: Vec<SongItem>,
        from: Option<String>,
    ) {
        self.enqueue(items, true, from, None).await;
    }

    pub async fn add_to_queue(
        self: &std::sync::Arc<Self>,
        items: Vec<SongItem>,
        from: Option<String>,
        continuation: Option<String>,
    ) {
        self.enqueue(items, false, from, continuation).await;
    }

    async fn enqueue(
        self: &std::sync::Arc<Self>,
        items: Vec<SongItem>,
        next: bool,
        from: Option<String>,
        continuation: Option<String>,
    ) {
        if items.is_empty() {
            return;
        }
        if self.link_route(|_| {
            let (tracks, _) = remote_list(&items, None);
            let from = from.clone();
            (!tracks.is_empty()).then(|| {
                if next {
                    RemoteAction::PlayNext { tracks, from }
                } else {
                    RemoteAction::AddToQueue { tracks, from }
                }
            })
        }) {
            return;
        }
        if self.lt.is_guest().await {
            for item in items {
                self.lt.suggest(song_to_track(&item)).await;
            }
            return;
        }
        let items = match self.lt.is_host().await {
            false => items,
            true => {
                let by = self.lt.my_username().await.unwrap_or_else(|| "Host".into());
                items
                    .into_iter()
                    .map(|mut i| {
                        i.queued_by = Some(by.clone());
                        i
                    })
                    .collect()
            }
        };
        self.insert_queued(items, next, from.clone()).await;
        if let Some(token) = continuation {
            let gen = self.generation.load(Ordering::SeqCst);
            let epoch = self.queue.lock().await.epoch;
            let me = self.clone();
            tokio::spawn(
                async move { me.fill_playlist(epoch, gen, token, Fill::Queued(from)).await },
            );
        }
    }

    pub async fn lt_enqueue_track(self: &std::sync::Arc<Self>, track: Track) {
        self.insert_queued(vec![track_to_song(&track)], true, None).await;
    }
    async fn insert_queued(
        self: &std::sync::Arc<Self>,
        mut items: Vec<SongItem>,
        next: bool,
        from: Option<String>,
    ) {
        if items.is_empty() {
            return;
        }
        for item in &mut items {
            item.queued = next;
            item.queued_end = !next;
            item.queued_from = from.clone();
            item.autoplay = false;
        }
        let dedupe = self.db.get_setting("prevent_duplicates").as_deref() == Some("true");
        let was_empty = {
            let mut q = self.queue.lock().await;
            let was_empty = q.items.is_empty();
            let before = q.items.get(q.current + 1).map(|i| i.video_id.clone());
            let ids: HashSet<&str> = items.iter().map(|i| i.video_id.as_str()).collect();
            let qm = &mut *q;
            let mut removed = dedupe && drop_duplicates(&mut qm.items, &mut qm.current, &ids);
            let cur = qm.current;
            let n = qm.items.len();
            let mut i = 0;
            qm.items.retain(|it| {
                let keep = i <= cur
                    || !((it.queued || it.queued_end) && ids.contains(it.video_id.as_str()));
                i += 1;
                keep
            });
            removed |= qm.items.len() != n;
            if removed {
                if let Some(orig) = qm.shuffle_orig.as_mut() {
                    let kept: HashSet<String> =
                        qm.items.iter().map(|i| i.video_id.clone()).collect();
                    orig.retain(|i| kept.contains(&i.video_id));
                }
            }
            let at = if next { guest_insert_index(&q.items, q.current) } else { enqueue_at(&q) };
            if let Some(orig) = q.shuffle_orig.as_mut() {
                orig.extend(items.iter().cloned());
                if from.is_some() {
                    use rand::seq::SliceRandom;
                    items.shuffle(&mut rand::thread_rng());
                }
            }
            if !next && q.shuffle_orig.is_some() && self.shuffle_whole_queue() {
                use rand::Rng;
                let lo = guest_insert_index(&q.items, q.current);
                for item in items {
                    let hi = enqueue_at(&q).max(lo);
                    let to = rand::thread_rng().gen_range(lo..=hi);
                    q.items.insert(to, item);
                }
            } else {
                q.items.splice(at..at, items);
            }

            let expected = next_index(q.items.len(), q.current, q.repeat);
            let after = q.items.get(q.current + 1).map(|i| i.video_id.clone());
            if q.lookahead_loaded.is_some()
                && (removed || q.lookahead_loaded != expected || before != after)
            {
                q.lookahead_loaded = None;
                let _ = self.player.clear_playlist();
            }
            was_empty
        };
        if was_empty {
            self.play_index(0).await;
            self.lt_broadcast_queue().await;
            return;
        }
        self.emit_queue().await;
        self.persist_queue().await;
        self.prime_lookahead(self.generation.load(Ordering::SeqCst)).await;
        self.lt_broadcast_queue().await;
    }

    pub async fn remove_from_queue(self: &std::sync::Arc<Self>, index: usize) {
        if self.link_route(|v| {
            remote_row(v, index).map(|(index, id)| RemoteAction::Remove { index, id })
        }) {
            return;
        }
        self.remove_from_queue_local(index).await;
    }

    async fn remove_from_queue_local(self: &std::sync::Arc<Self>, index: usize) {
        if self.lt.is_guest().await {
            return;
        }
        let stale_lookahead = {
            let mut q = self.queue.lock().await;
            if index >= q.items.len() || index == q.current {
                return;
            }
            q.remove_row(index);
            if index < q.current {
                q.current -= 1;
            }
            match q.lookahead_loaded {
                Some(i) if i == index => {
                    q.lookahead_loaded = None;
                    let _ = self.player.clear_playlist();
                    true
                }

                Some(i) if i > index => {
                    q.lookahead_loaded = Some(i - 1);
                    false
                }
                _ => false,
            }
        };
        self.emit_queue().await;
        self.persist_queue().await;
        if stale_lookahead {
            self.prime_lookahead(self.generation.load(Ordering::SeqCst)).await;
        }
        self.lt_broadcast_queue().await;
    }

    pub async fn purge_blocked(self: &std::sync::Arc<Self>, bl: &BlockList) -> usize {
        if bl.is_empty() {
            return 0;
        }
        let (upcoming, playing_blocked) = {
            let q = self.queue.lock().await;
            let upcoming: Vec<usize> = q.items[q.current.min(q.items.len())..]
                .iter()
                .enumerate()
                .filter(|(off, item)| *off > 0 && bl.blocks_song(item))
                .map(|(off, _)| q.current + off)
                .collect();
            (upcoming, q.items.get(q.current).is_some_and(|i| bl.blocks_song(i)))
        };

        for i in upcoming.iter().rev() {
            self.remove_from_queue_local(*i).await;
        }

        if playing_blocked && !self.player.is_idle() {
            self.next_in_queue_local().await;
            let stuck = {
                let q = self.queue.lock().await;
                q.items.get(q.current).is_some_and(|i| bl.blocks_song(i))
            };
            if stuck {
                let _ = self.player.pause();
            }
        }
        if !upcoming.is_empty() || playing_blocked {
            tracing::info!(
                removed = upcoming.len(),
                skipped = playing_blocked,
                "purged a blocked artist from the queue"
            );
        }
        upcoming.len()
    }

    pub async fn move_in_queue(self: &std::sync::Arc<Self>, from: usize, to: usize) {
        if self.link_route(|v| {
            let offset = v.status.as_ref()?.offset;
            Some(RemoteAction::Move { from: offset + from, to: offset + to })
        }) {
            return;
        }
        if self.lt.is_guest().await {
            return;
        }
        let stale_lookahead = {
            let mut q = self.queue.lock().await;
            let first = q.current + 1;
            if from < first || from >= q.items.len() || to < first || to >= q.items.len() {
                return;
            }
            if from == to {
                return;
            }
            let before = q.items.get(first).map(|i| i.video_id.clone());
            let mut item = q.items.remove(from);
            item.autoplay = false;
            q.items.insert(to, item);
            let expected = next_index(q.items.len(), q.current, q.repeat);
            let stale = q.lookahead_loaded.is_some()
                && (q.lookahead_loaded != expected
                    || before != q.items.get(first).map(|i| i.video_id.clone()));
            if stale {
                q.lookahead_loaded = None;
                let _ = self.player.clear_playlist();
            }
            stale
        };
        self.emit_queue().await;
        self.persist_queue().await;
        if stale_lookahead {
            self.prime_lookahead(self.generation.load(Ordering::SeqCst)).await;
        }
        self.lt_broadcast_queue().await;
    }

    pub async fn clear_queued(self: &std::sync::Arc<Self>) {
        if self.link_route(|_| Some(RemoteAction::ClearQueued)) {
            return;
        }
        self.drop_upcoming(|item| item.queued || item.queued_end).await;
    }

    pub async fn autoplay_changed(self: &std::sync::Arc<Self>, on: bool) {
        if on {
            let gen = self.generation.load(Ordering::SeqCst);
            self.extend_queue_radio(gen).await;
        } else {
            self.drop_upcoming(|item| item.autoplay).await;
        }

        self.emit_queue().await;
    }

    async fn drop_upcoming(self: &std::sync::Arc<Self>, pick: impl Fn(&SongItem) -> bool) {
        if self.lt.is_guest().await {
            return;
        }
        {
            let mut q = self.queue.lock().await;
            if !retain_upcoming(&mut q, |item| !pick(item)) {
                return;
            }

            if q.lookahead_loaded.take().is_some() {
                let _ = self.player.clear_playlist();
            }
        }
        self.emit_queue().await;
        self.persist_queue().await;
        self.prime_lookahead(self.generation.load(Ordering::SeqCst)).await;
        self.lt_broadcast_queue().await;
    }

    async fn lt_broadcast_queue(&self) {
        let lt_host = self.lt.is_host().await;
        if !lt_host && !self.link.linked() {
            return;
        }
        let queue: Vec<Track> = {
            let q = self.queue.lock().await;
            q.items.iter().skip(q.current + 1).take(50).map(song_to_track).collect()
        };
        let mut p = Playback::new(PlaybackKind::SyncQueue);
        p.queue = Some(queue);
        self.link.publish(p.clone());
        if lt_host {
            self.lt.broadcast_playback(p).await;
        }
    }

    pub async fn apply_link(self: &std::sync::Arc<Self>, cmd: LinkCommand) {
        match cmd {
            LinkCommand::Remote(action) => match action {
                RemoteAction::Play => {
                    if !self.is_playing.load(Ordering::Relaxed) {
                        self.resume_or_toggle().await;
                    }
                }
                RemoteAction::Pause => {
                    let _ = self.player.pause();
                }
                RemoteAction::Next => self.next_in_queue_local().await,
                RemoteAction::Previous => self.prev_in_queue().await,
                RemoteAction::Seek { position_ms } => {
                    let _ = self.user_seek(position_ms.max(0) as f64 / 1000.0).await;
                }
                RemoteAction::SetVolume { volume } => {
                    let v = (volume.clamp(0.0, 1.0) * 100.0).round() as i64;
                    crate::hotkeys::change_volume(self, &self.app, |_| v);
                }
                RemoteAction::PlayTrack { track } => {
                    if crate::listentogether::shareable(&track) {
                        self.play_song(track_to_song(&track)).await;
                    }
                }
                RemoteAction::PlayTracks { tracks, start, source_id, source_name, shuffle } => {
                    let (items, start) = linkable_songs(&tracks, start);
                    self.play_tracks(items, start, source_id, source_name, shuffle, None).await;
                }
                RemoteAction::PlayIndex { index, id } => {
                    if let Some(i) = self.link_row(index, &id).await {
                        self.play_index(i).await;
                    }
                }
                RemoteAction::Remove { index, id } => {
                    if let Some(i) = self.link_row(index, &id).await {
                        self.remove_from_queue_local(i).await;
                    }
                }
                RemoteAction::Move { from, to } => self.move_in_queue(from, to).await,
                RemoteAction::PlayNext { tracks, from } => {
                    self.play_next(linkable_songs(&tracks, None).0, from).await
                }
                RemoteAction::AddToQueue { tracks, from } => {
                    self.add_to_queue(linkable_songs(&tracks, None).0, from, None).await
                }
                RemoteAction::ClearQueued => self.clear_queued().await,
                RemoteAction::SetShuffle { on } => {
                    let shuffled = self.queue.lock().await.shuffle_orig.is_some();
                    if shuffled != on {
                        self.toggle_shuffle().await;
                    }
                }
                RemoteAction::SetRepeat { mode } => {
                    if let Ok(mode) = serde_json::from_value(serde_json::Value::String(mode)) {
                        self.set_repeat(mode).await;
                    }
                }
                RemoteAction::SetAutoplay { on } => {
                    self.db.set_setting("autoplay", if on { "true" } else { "false" });
                    self.autoplay_changed(on).await;
                }
                // The session only hands this over when we aren't the player.
                RemoteAction::TakeOver => {}
            },
            LinkCommand::TakeOver => self.link_continue_here().await,
            LinkCommand::Changed => self.link_remote_refresh().await,
            LinkCommand::HostLost => {
                if self.is_playing.load(Ordering::Relaxed) {
                    let _ = self.player.pause();
                }
            }
            LinkCommand::Republish => {
                if self.is_playing.load(Ordering::Relaxed) {
                    let pos_ms = (self.current_position() * 1000.0) as i64;
                    if let Some(p) = self.current_change_track(pos_ms, true).await {
                        self.link.publish(p);
                        self.link_publish_volume();
                        self.link_publish_status().await;
                    }
                }
            }
        }
    }

    pub async fn link_remote_refresh(self: &std::sync::Arc<Self>) {
        let view =
            if self.is_playing.load(Ordering::Relaxed) { None } else { self.link.remote_view() };
        match view {
            Some(v) => {
                let first = !self.remote_on.swap(true, Ordering::SeqCst);
                if first {
                    self.link.set_showing_remote(true);
                    self.spawn_remote_ticker();
                }
                self.emit_remote(&v, first);
            }
            None => {
                if self.remote_on.swap(false, Ordering::SeqCst) {
                    self.link.set_showing_remote(false);
                    self.emit_own_playback().await;
                }
            }
        }
    }

    pub(crate) fn showing_remote(&self) -> bool {
        self.remote_on.load(Ordering::SeqCst)
    }

    fn emit_own<S: serde::Serialize + Clone>(&self, event: &str, payload: S) {
        if !self.showing_remote() {
            let _ = self.app.emit(event, payload);
        }
    }
    fn spawn_remote_ticker(self: &std::sync::Arc<Self>) {
        let gen = self.remote_gen.fetch_add(1, Ordering::SeqCst) + 1;
        let me = self.clone();
        tauri::async_runtime::spawn(async move {
            while me.showing_remote() && me.remote_gen.load(Ordering::SeqCst) == gen {
                let now = std::time::Instant::now();
                let held = me.remote_hold.lock().unwrap().is_some_and(|t| t > now);
                if let Some(v) = me.link.remote_view().filter(|v| v.playing && !held) {
                    let position = v.position_ms as f64 / 1000.0;
                    let _ = me.app.emit("position", serde_json::json!({ "position": position }));
                }
                tokio::time::sleep(std::time::Duration::from_millis(250)).await;
            }
        });
    }

    fn emit_remote(&self, v: &RemoteView, all: bool) {
        let queue = remote_queue_json(v);
        let sig = queue.to_string();
        let duration_ms = remote_duration_ms(v);
        let key = format!("{}:{duration_ms}", v.track.id);
        let mut sent = self.remote_sent.lock().unwrap();
        if all || sent.0 != key {
            let mut song = track_to_song(&v.track);
            if duration_ms > 0 {
                song.duration = Some(format_duration(duration_ms));
            }
            let now = self.now_playing_json(&song, "remote", false);
            let _ = self.app.emit("now-playing", now);
            crate::windowtitle::apply(&self.app, Some(&song));
            let duration = duration_ms as f64 / 1000.0;
            let _ = self.app.emit("duration", serde_json::json!({ "duration": duration }));
            self.media_show(&song);
            if let Some(m) = &self.media {
                m.set_duration(duration, 1.0);
            }
            sent.0 = key;
        }
        if all || sent.1 != sig {
            let _ = self.app.emit("queue-changed", queue);
            sent.1 = sig;
        }
        let _ = self.app.emit("playback-state", if v.playing { "playing" } else { "paused" });
        let position = v.position_ms as f64 / 1000.0;
        let _ = self.app.emit("position", serde_json::json!({ "position": position }));
        if let Some(m) = &self.media {
            m.set_playback(v.playing, position, 1.0);
        }
    }

    async fn emit_own_playback(&self) {
        *self.remote_sent.lock().unwrap() = Default::default();
        let snap = self.playback_snapshot().await;
        let paused = snap["paused"].as_bool().unwrap_or(true);
        let _ = self.app.emit("now-playing", &snap["now"]);
        let _ = self.app.emit("playback-state", if paused { "paused" } else { "playing" });
        let _ = self.app.emit("position", serde_json::json!({ "position": snap["position"] }));
        let _ = self.app.emit("duration", serde_json::json!({ "duration": snap["duration"] }));
        self.last_queue_fingerprint.store(0, Ordering::Relaxed);
        self.emit_queue().await;
        let current = self.current_item().await;
        crate::windowtitle::apply(&self.app, current.as_ref());
        if let Some(item) = &current {
            self.media_show(item);
        }
        if let Some(m) = &self.media {
            let speed = self.player.speed();
            m.set_duration(snap["duration"].as_f64().unwrap_or(0.0), speed);
            m.set_playback(!paused, self.current_position(), speed);
        }
    }

    fn link_route(&self, action: impl FnOnce(&RemoteView) -> Option<RemoteAction>) -> bool {
        if !self.showing_remote() {
            return false;
        }
        let Some(v) = self.link.remote_view() else { return false };
        if let Some(a) = action(&v) {
            self.link.remote(a, None);
        }
        true
    }

    pub async fn link_play_on(self: &std::sync::Arc<Self>, device_id: String) {
        if device_id.is_empty() {
            self.link_continue_here().await;
        } else if self.link.player_id().as_deref() == Some(device_id.as_str()) {
            self.link.remote(RemoteAction::Play, None);
        } else {
            self.link.remote(RemoteAction::TakeOver, Some(device_id));
        }
    }

    pub async fn link_continue_here(self: &std::sync::Arc<Self>) {
        if self.lt.is_guest().await {
            self.emit_guest_hint();
            return;
        }
        let Some((track, _, _)) = self.link.handoff() else { return };
        if let Err(e) = self.resolve(&track.id, false, track.duration_ms / 1000).await {
            self.emit_error(&track.id, &e.to_string());
            return;
        }
        let Some((track, upcoming, position_ms)) = self.link.handoff() else { return };
        let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
        let position = self.current_position();
        {
            let mut q = self.queue.lock().await;
            q.keep_context(position);
            q.items = std::iter::once(&track).chain(&upcoming).map(track_to_song).collect();
            q.epoch += 1;
            q.current = 0;
            q.lookahead_loaded = None;
            q.radio_seed = None;
            q.source_id = None;
            q.source_name = None;
            q.radio = false;
            q.hydrating = None;
            q.shuffle_orig = None;
        }
        *self.pending_seek.lock().unwrap() = Some((track.id.clone(), position_ms as f64 / 1000.0));
        if self.start_current(gen).await {
            self.prime_lookahead(gen).await;
        }
    }

    async fn lt_mirror_queue(&self, upcoming: Vec<Track>) {
        {
            let mut q = self.queue.lock().await;
            let keep = q.current + 1;
            q.items.truncate(keep);
            q.items.extend(upcoming.iter().map(track_to_song));
        }
        self.emit_queue().await;
    }
}

pub(crate) fn song_to_track(s: &SongItem) -> Track {
    Track {
        id: s.video_id.clone(),
        title: s.title.clone(),
        artist: s.artists.clone(),
        thumbnail: s.thumbnail.clone(),
        duration_ms: parse_duration_ms(s.duration.as_deref()),
        queued_by: s.queued_by.clone(),
    }
}

const LINK_HISTORY: usize = 20;
const LINK_UPCOMING: usize = 100;

fn link_status(q: &QueueState, autoplay: bool) -> listen_protocol::LinkStatus {
    let start = q.current.saturating_sub(LINK_HISTORY).min(q.items.len());
    let end = (q.current + 1 + LINK_UPCOMING).min(q.items.len());
    listen_protocol::LinkStatus {
        items: q.items[start..end]
            .iter()
            .map(|s| listen_protocol::LinkItem {
                track: song_to_track(s),
                queued: s.queued,
                queued_end: s.queued_end,
                queued_from: s.queued_from.clone(),
                autoplay: s.autoplay,
            })
            .collect(),
        offset: start,
        current: q.current.saturating_sub(start),
        shuffle: q.shuffle_orig.is_some(),
        repeat: serde_json::to_value(q.repeat)
            .ok()
            .and_then(|v| v.as_str().map(String::from))
            .unwrap_or_default(),
        source: q.source_name.clone(),
        autoplay: Some(autoplay),
    }
}

fn remote_queue_json(v: &RemoteView) -> serde_json::Value {
    let (items, current, shuffle, repeat, source): (
        Vec<SongItem>,
        usize,
        bool,
        &str,
        Option<&str>,
    ) = match &v.status {
        Some(s) if !s.items.is_empty() => (
            s.items
                .iter()
                .map(|i| SongItem {
                    queued: i.queued,
                    queued_end: i.queued_end,
                    queued_from: i.queued_from.clone(),
                    autoplay: i.autoplay,
                    ..track_to_song(&i.track)
                })
                .collect(),
            s.current.min(s.items.len() - 1),
            s.shuffle,
            s.repeat.as_str(),
            s.source.as_deref(),
        ),
        _ => (
            std::iter::once(&v.track).chain(&v.upcoming).map(track_to_song).collect(),
            0,
            false,
            "off",
            None,
        ),
    };
    serde_json::json!({
        "items": items,
        "currentIndex": current,
        "shuffle": shuffle,
        "repeat": repeat,
        "sourceName": source,
        "sourceId": null,
        "prevTrack": null,
        "autoplay": v.status.as_ref().and_then(|s| s.autoplay),
    })
}

fn remote_duration_ms(v: &RemoteView) -> i64 {
    if v.track.duration_ms > 0 {
        return v.track.duration_ms;
    }
    v.status
        .as_ref()
        .and_then(|s| s.items.get(s.current))
        .filter(|i| i.track.id == v.track.id)
        .map_or(0, |i| i.track.duration_ms)
}

fn remote_row(v: &RemoteView, index: usize) -> Option<(usize, String)> {
    let s = v.status.as_ref()?;
    Some((s.offset + index, s.items.get(index)?.track.id.clone()))
}

fn remote_list(items: &[SongItem], start: Option<usize>) -> (Vec<Track>, Option<usize>) {
    const REMOTE_LIST: usize = 500;
    let mut tracks = Vec::new();
    let mut at = None;
    for (i, s) in items.iter().enumerate() {
        let t = song_to_track(s);
        if !crate::listentogether::shareable(&t) {
            continue;
        }
        if start == Some(i) {
            at = Some(tracks.len());
        }
        tracks.push(t);
    }
    let from = at
        .unwrap_or(0)
        .saturating_sub(REMOTE_LIST / 2)
        .min(tracks.len().saturating_sub(REMOTE_LIST));
    let end = (from + REMOTE_LIST).min(tracks.len());
    (tracks[from..end].to_vec(), at.map(|a| a - from))
}

fn linkable_songs(tracks: &[Track], start: Option<usize>) -> (Vec<SongItem>, Option<usize>) {
    let mut out = Vec::with_capacity(tracks.len());
    let mut at = None;
    for (i, t) in tracks.iter().enumerate() {
        if !crate::listentogether::shareable(t) {
            continue;
        }
        if start == Some(i) {
            at = Some(out.len());
        }
        out.push(track_to_song(t));
    }
    (out, at)
}

fn track_to_song(t: &Track) -> SongItem {
    SongItem {
        video_id: t.id.clone(),
        title: t.title.clone(),
        artists: t.artist.clone(),
        artist_id: None,
        artist_runs: Vec::new(),
        album: None,
        album_id: None,
        duration: if t.duration_ms > 0 { Some(format_duration(t.duration_ms)) } else { None },
        play_count: None,
        thumbnail: t.thumbnail.clone(),
        set_video_id: None,
        added_by: None,
        added_by_avatars: Vec::new(),
        added_at: None,
        rating: None,
        queued_by: t.queued_by.clone(),
        queued: false,
        queued_end: false,
        queued_from: None,
        autoplay: false,
        is_video: false,
        is_episode: false,
        counterpart: None,
        counterpart_thumbnail: None,
        counterpart_segments: Vec::new(),
        is_upload: false,
        explicit: false,
        library: None,
    }
}

fn enqueue_at(q: &QueueState) -> usize {
    let start = (q.current + 1).min(q.items.len());
    if q.radio {
        let mut at = start;
        while q.items.get(at).is_some_and(|i| i.queued || i.queued_end) {
            at += 1;
        }
        return at;
    }
    q.items[start..].iter().position(|i| i.autoplay).map_or(q.items.len(), |p| start + p)
}

fn context_end(q: &QueueState) -> usize {
    let mut at = (q.current + 1).min(q.items.len());
    while q.items.get(at).is_some_and(|i| i.queued) {
        at += 1;
    }
    q.items[at..].iter().position(|i| i.queued_end || i.autoplay).map_or(q.items.len(), |p| at + p)
}

fn drop_duplicates(items: &mut Vec<SongItem>, current: &mut usize, ids: &HashSet<&str>) -> bool {
    let mut removed = false;
    for i in (0..items.len()).rev() {
        if i != *current && ids.contains(items[i].video_id.as_str()) {
            items.remove(i);
            if i < *current {
                *current -= 1;
            }
            removed = true;
        }
    }
    removed
}

fn retain_upcoming(q: &mut QueueState, keep: impl Fn(&SongItem) -> bool) -> bool {
    let cur = q.current;
    let before = q.items.len();
    let mut i = 0;
    q.items.retain(|item| {
        let k = i <= cur || keep(item);
        i += 1;
        k
    });
    if q.items.len() == before {
        return false;
    }
    if let Some(orig) = q.shuffle_orig.as_mut() {
        let left: HashSet<&str> = q.items.iter().map(|i| i.video_id.as_str()).collect();
        orig.retain(|item| keep(item) || left.contains(item.video_id.as_str()));
    }
    true
}

fn guest_insert_index(items: &[SongItem], current: usize) -> usize {
    let mut at = (current + 1).min(items.len());
    while items.get(at).map(|i| i.queued).unwrap_or(false) {
        at += 1;
    }
    at
}

fn radio_seed_for(source_id: Option<String>) -> Option<String> {
    source_id.filter(|id| !is_local_playlist(id)).map(|id| {
        let id = id.strip_prefix("VL").unwrap_or(&id);
        if id.starts_with("RD") {
            id.to_owned()
        } else {
            format!("RDAMPL{id}")
        }
    })
}

fn splice_radio_into(
    q: &mut QueueState,
    items: Vec<SongItem>,
    seed: String,
    title: Option<String>,
) {
    let carried = upcoming_queued(&q.items, q.current);
    q.items.truncate(q.current + 1);
    q.items.extend(carried);
    let mut seen: HashSet<String> = q.items.iter().map(|i| i.video_id.clone()).collect();
    for item in items {
        if seen.insert(item.video_id.clone()) {
            q.items.push(item);
        }
    }
    q.radio_seed = Some(seed);
    q.source_name = title;
    q.source_id = None;
    q.radio = true;
    if q.shuffle_orig.is_some() {
        q.shuffle_orig = Some(q.items.clone());
        let cur = q.current;
        shuffle_upcoming(&mut q.items, cur, false);
    }
}

const KEEP_PLAYED: usize = 200;

fn prev_track_title(q: &QueueState) -> Option<&str> {
    if q.current != 0 {
        return None;
    }
    let prev = q.prev_context.as_ref()?;
    Some(prev.items[prev.current].title.as_str())
}

fn trim_played(items: &mut Vec<innertube::SongItem>, current: usize, keep: usize) -> usize {
    let drop = current.saturating_sub(keep);
    if drop == 0 {
        return 0;
    }
    items.drain(..drop);
    drop
}

fn freshen(items: &mut [SongItem], heard: &std::collections::HashMap<String, i64>) {
    items.sort_by_key(|i| heard.get(&i.video_id).copied());
}

fn merge_radio(
    items: &mut Vec<SongItem>,
    fresh: Vec<SongItem>,
    mut existing: HashSet<String>,
    cap: usize,
) -> usize {
    let mut added = 0;
    for mut item in fresh {
        if added >= cap {
            break;
        }
        if !existing.insert(item.video_id.clone()) {
            continue;
        }
        item.autoplay = true;
        items.push(item);
        added += 1;
    }
    added
}

fn skip_reason(e: &ResolveError) -> &'static str {
    match e {
        ResolveError::UploadUnavailable(_) | ResolveError::SignInRequired(_) => "sign-in needed",
        _ => "unavailable",
    }
}

fn next_index(len: usize, current: usize, repeat: RepeatMode) -> Option<usize> {
    if len == 0 {
        return None;
    }
    let next = current + 1;
    if next < len {
        Some(next)
    } else if repeat == RepeatMode::All {
        Some(0)
    } else {
        None
    }
}

fn unshuffled(
    orig: Vec<SongItem>,
    heard: &HashSet<String>,
    playing_id: &str,
    fallback: usize,
) -> (Vec<SongItem>, usize) {
    let idx = orig
        .iter()
        .position(|i| i.video_id == playing_id)
        .unwrap_or_else(|| fallback.min(orig.len().saturating_sub(1)));
    let mut items = orig;
    let mut i = 0;
    items.retain(|it| {
        let keep = i <= idx || !heard.contains(&it.video_id);
        i += 1;
        keep
    });

    let tail = items.split_off((idx + 1).min(items.len()));
    let (next, rest): (Vec<_>, Vec<_>) = tail.into_iter().partition(|it| it.queued);
    let (added, rest): (Vec<_>, Vec<_>) = rest.into_iter().partition(|it| it.queued_end);
    items.extend(next);
    items.extend(rest);
    items.extend(added);
    (items, idx)
}

fn upcoming_queued(items: &[SongItem], current: usize) -> Vec<SongItem> {
    items.iter().skip(current + 1).filter(|i| i.queued || i.queued_end).cloned().collect()
}

fn shuffle_upcoming(items: &mut [SongItem], current: usize, whole: bool) {
    use rand::seq::SliceRandom;
    let first = (current + 1).min(items.len());
    let mut start = first;
    while items.get(start).is_some_and(|i| i.queued || (!whole && i.queued_end)) {
        start += 1;
    }
    shuffle_added_runs(&mut items[first..start]);
    if whole && start < items.len() {
        items[start..].shuffle(&mut rand::thread_rng());
        items[start..].sort_by_key(|i| i.autoplay);
    } else if start < items.len() {
        let rest = &mut items[start..];
        rest.sort_by_key(|i| (i.autoplay, i.queued_end));
        let playlist = rest.iter().take_while(|i| !i.autoplay && !i.queued_end).count();
        let added = playlist + rest[playlist..].iter().take_while(|i| !i.autoplay).count();
        rest[..playlist].shuffle(&mut rand::thread_rng());
        shuffle_added_runs(&mut rest[playlist..added]);
        rest[added..].shuffle(&mut rand::thread_rng());
    }
}

fn shuffle_added_runs(items: &mut [SongItem]) {
    use rand::seq::SliceRandom;
    let mut i = 0;
    while i < items.len() {
        let Some(from) = items[i].queued_from.clone() else {
            i += 1;
            continue;
        };
        let mut end = i + 1;
        while end < items.len() && items[end].queued_from.as_deref() == Some(from.as_str()) {
            end += 1;
        }
        items[i..end].shuffle(&mut rand::thread_rng());
        i = end;
    }
}

fn append_page(q: &mut QueueState, page: Vec<SongItem>, playing: bool, whole: bool) {
    if let Some(orig) = q.shuffle_orig.as_mut() {
        orig.extend(page.iter().cloned());
    }
    if playing {
        let at = context_end(q);
        q.items.splice(at..at, page);
        if q.shuffle_orig.is_some() {
            let pivot = q.lookahead_loaded.filter(|&i| i > q.current).unwrap_or(q.current);
            shuffle_upcoming(&mut q.items, pivot, whole);
        }
    } else {
        let from = page.first().and_then(|i| i.queued_from.clone());
        let cur = q.current;
        let at = q
            .items
            .iter()
            .rposition(|i| i.queued_end && i.queued_from == from)
            .filter(|&p| p > cur)
            .map_or_else(|| enqueue_at(q), |p| p + 1);
        q.items.splice(at..at, page);
    }
}

fn is_mix(source_id: Option<&str>) -> bool {
    source_id.is_some_and(|id| id.strip_prefix("VL").unwrap_or(id).starts_with("RD"))
}

fn playlist_context(source_id: Option<&str>) -> Option<String> {
    let id = source_id.filter(|id| !is_local_playlist(id))?;
    let id = id.strip_prefix("VL").unwrap_or(id);
    (!id.starts_with("RD") && !id.starts_with("OLAK5uy_")).then(|| id.to_owned())
}

fn shuffle_new_queue(items: &mut [SongItem], start: usize) -> usize {
    if !items.is_empty() {
        items.swap(0, start.min(items.len() - 1));
        shuffle_upcoming(items, 0, false); // a fresh queue holds no adds yet
    }
    0
}

fn cache_horizon(now: i64, duration_secs: i64) -> i64 {
    now + 60 + duration_secs.max(0)
}

pub(crate) fn parse_duration_ms(s: Option<&str>) -> i64 {
    let Some(s) = s else { return 0 };
    let parts: Vec<i64> = s.split(':').filter_map(|p| p.trim().parse().ok()).collect();
    let secs = match parts.as_slice() {
        [s] => *s,
        [m, s] => m * 60 + s,
        [h, m, s] => h * 3600 + m * 60 + s,
        _ => 0,
    };
    secs * 1000
}

fn row_secs(item: &SongItem) -> f64 {
    parse_duration_ms(item.duration.as_deref()) as f64 / 1000.0
}

fn format_duration(ms: i64) -> String {
    let total = ms / 1000;
    match total / 3600 {
        0 => format!("{}:{:02}", total / 60, total % 60),
        h => format!("{}:{:02}:{:02}", h, (total % 3600) / 60, total % 60),
    }
}

pub(crate) fn swap_version(item: &mut SongItem) -> bool {
    let Some(other) = item.counterpart.take() else { return false };
    item.counterpart = Some(std::mem::replace(&mut item.video_id, other));
    item.is_video = !item.is_video;
    if let (Some(a), Some(b)) = (item.thumbnail.as_mut(), item.counterpart_thumbnail.as_mut()) {
        std::mem::swap(a, b);
    }
    for seg in &mut item.counterpart_segments {
        std::mem::swap(&mut seg.start_ms, &mut seg.twin_start_ms);
    }

    item.counterpart_segments.sort_by_key(|s| s.start_ms);
    true
}

fn adopt_playlist_twins<'a>(
    rows: impl Iterator<Item = &'a mut SongItem>,
    pairs: &[SongItem],
) -> bool {
    let mut twins = std::collections::HashMap::new();
    for pair in pairs {
        let Some(other) = &pair.counterpart else { continue };
        let mut flipped = pair.clone();
        swap_version(&mut flipped);
        twins.insert(other.as_str(), flipped);
        twins.insert(pair.video_id.as_str(), pair.clone());
    }
    let mut changed = false;
    for row in rows {
        let Some(twin) = twins.get(row.video_id.as_str()) else { continue };
        if row.counterpart != twin.counterpart {
            row.counterpart = None;
        }
        changed |= adopt_twin(row, twin);
    }
    changed
}

fn adopt_twin(into: &mut SongItem, from: &SongItem) -> bool {
    let Some(twin) = &from.counterpart else { return false };
    match &into.counterpart {
        None => {
            into.counterpart = Some(twin.clone());
            into.counterpart_thumbnail = from.counterpart_thumbnail.clone();
            into.counterpart_segments = from.counterpart_segments.clone();
            true
        }
        Some(have) if have == twin => {
            let mut learned = false;
            if into.counterpart_thumbnail.is_none() && from.counterpart_thumbnail.is_some() {
                into.counterpart_thumbnail = from.counterpart_thumbnail.clone();
                learned = true;
            }
            if into.counterpart_segments.is_empty() && !from.counterpart_segments.is_empty() {
                into.counterpart_segments = from.counterpart_segments.clone();
                learned = true;
            }
            learned
        }
        Some(_) => false,
    }
}

fn twin_position(pos: f64, segments: &[innertube::Segment]) -> f64 {
    let ms = (pos * 1000.0).round() as i64;
    let twin_ms = match segments.iter().find(|s| ms < s.start_ms + s.duration_ms) {
        Some(s) => s.twin_start_ms + (ms - s.start_ms).max(0),
        None => match segments.last() {
            Some(s) => s.twin_start_ms + s.duration_ms,
            None => return pos,
        },
    };
    twin_ms as f64 / 1000.0
}

pub(crate) fn wants_video(db: &Db) -> bool {
    db.get_setting("music_videos").as_deref() != Some("false")
        && db.get_setting("videos_first").as_deref() != Some("false")
}

pub(crate) fn prefer_version(item: &mut SongItem, video: bool) -> bool {
    item.is_video != video && swap_version(item)
}

fn backfill_metadata(
    item: &mut SongItem,
    length_seconds: Option<&str>,
    author: Option<&str>,
    is_video: Option<bool>,
    is_episode: Option<bool>,
) {
    if item.duration.is_none() {
        if let Some(secs) = length_seconds.and_then(|s| s.trim().parse::<i64>().ok()) {
            item.duration = Some(format_duration(secs * 1000));
        }
    }

    if let Some(is_video) = is_video {
        item.is_video = is_video;
    }
    if let Some(is_episode) = is_episode {
        item.is_episode = is_episode;
    }
    if let Some(author) = author.map(str::trim).filter(|a| !a.is_empty()) {
        if item.artists.trim().is_empty() || item.artists.contains('•') {
            item.artists = author.to_owned();
            item.artist_runs.clear();
        }
    }
}

pub fn saved_volume(db: &Db) -> i64 {
    let v = db.get_setting("volume").and_then(|s| s.parse().ok());
    v.filter(|v| (0..=100).contains(v)).unwrap_or(100)
}

pub fn saved_crossfade(db: &Db) -> Option<f64> {
    if db.get_setting("crossfade").as_deref() != Some("true") {
        return None;
    }
    let secs = db.get_setting("crossfade_secs").and_then(|s| s.parse::<f64>().ok());
    Some(secs.filter(|s| s.is_finite()).unwrap_or(5.0).clamp(1.0, 10.0))
}

pub fn saved_karaoke_cache_limit_mb(db: &Db) -> u64 {
    let mb = db
        .get_setting("karaoke_cache_limit_mb")
        .and_then(|s| s.parse::<u64>().ok())
        .unwrap_or(2048);
    mb.clamp(512, 20480)
}

pub fn set_saved_karaoke_cache_limit_mb(db: &Db, mb: u64) -> u64 {
    let clamped = mb.clamp(512, 20480);
    db.set_setting("karaoke_cache_limit_mb", &clamped.to_string());
    clamped
}

pub fn saved_karaoke_model(db: &Db) -> karaoke::models::ModelId {
    db.get_setting("karaoke_model")
        .as_deref()
        .and_then(karaoke::models::ModelId::from_key)
        .unwrap_or(karaoke::models::ModelId::DEFAULT)
}

pub fn set_saved_karaoke_model(db: &Db, id: karaoke::models::ModelId) -> karaoke::models::ModelId {
    db.set_setting("karaoke_model", id.key());
    id
}

pub fn saved_karaoke_device(db: &Db) -> karaoke::device::DevicePref {
    db.get_setting("karaoke_device")
        .as_deref()
        .and_then(karaoke::device::DevicePref::from_key)
        .filter(|p| p.supported())
        .unwrap_or_else(karaoke::device::DevicePref::platform_default)
}

pub fn set_saved_karaoke_device(
    db: &Db,
    pref: karaoke::device::DevicePref,
) -> karaoke::device::DevicePref {
    db.set_setting("karaoke_device", pref.key());
    pref
}

fn history_threshold(duration: f64) -> f64 {
    if duration > 1.0 {
        (duration / 2.0).min(30.0)
    } else {
        30.0
    }
}

fn loudness_gain(loudness_db: Option<f64>) -> Option<f64> {
    let gain = (TARGET_LUFS - (loudness_db? - 14.0)).clamp(-24.0, MAX_BOOST_DB);
    (gain.abs() >= 0.05).then_some(gain)
}

pub fn native_video() -> bool {
    #[cfg(any(target_os = "linux", windows))]
    return crate::nativevideo::available();
    #[cfg(not(any(target_os = "linux", windows)))]
    false
}

fn mpv_stream_url(data: &PlaybackData) -> String {
    if crate::http::has_proxy() || data.live {
        return data.stream_url.clone();
    }
    let http = data.stream_url.starts_with("http://") || data.stream_url.starts_with("https://");
    if http {
        if let Some(url) = crate::audioproxy::register(&data.stream_url, &data.headers) {
            return url;
        }
    }
    data.stream_url.clone()
}

fn karaoke_slot_info(q: &QueueState, idx: usize) -> Option<(String, bool, u64)> {
    q.items.get(idx).map(|item| {
        (
            item.video_id.clone(),
            item.is_upload,
            (parse_duration_ms(item.duration.as_deref()) / 1000) as u64,
        )
    })
}

fn karaoke_prepare_request(
    video_id: &str,
    stream_url: String,
    upstream_url: &str,
    headers: &std::collections::HashMap<String, String>,
    dur_secs: i64,
) -> crate::karaoke::PrepareRequest {
    crate::karaoke::PrepareRequest {
        video_id: video_id.to_string(),
        url: stream_url,
        upstream_url: upstream_url.to_string(),
        headers: headers.clone(),
        expected_secs: if dur_secs > 0 { Some(dur_secs as f64) } else { None },
    }
}

const TARGET_LUFS: f64 = -7.0;
const MAX_BOOST_DB: f64 = 3.0;

fn queue_fingerprint(items: &[SongItem]) -> u64 {
    let mut hasher = DefaultHasher::new();
    items.len().hash(&mut hasher);
    for item in items {
        item.video_id.hash(&mut hasher);
        item.set_video_id.hash(&mut hasher);
        item.queued.hash(&mut hasher);
        item.queued_end.hash(&mut hasher);
        item.queued_from.hash(&mut hasher);
        item.queued_by.hash(&mut hasher);
        item.autoplay.hash(&mut hasher);
    }
    hasher.finish()
}

fn persist_fingerprint(q: &QueueState) -> u64 {
    let mut hasher = DefaultHasher::new();
    queue_fingerprint(&q.items).hash(&mut hasher);
    q.shuffle_orig.is_some().hash(&mut hasher);
    q.radio_seed.hash(&mut hasher);
    q.source_name.hash(&mut hasher);
    q.source_id.hash(&mut hasher);
    q.radio.hash(&mut hasher);
    hasher.finish()
}

#[cfg(test)]
mod tests {
    use super::{
        adopt_playlist_twins, adopt_twin, append_page, backfill_metadata, cache_horizon,
        drop_duplicates, enqueue_at, format_duration, freshen, get_url, guest_insert_index,
        history_threshold, is_mix, loudness_gain, merge_radio, next_index, parse_duration_ms,
        persist_fingerprint, playlist_context, prefer_version, prev_track_title, put_url,
        queue_fingerprint, radio_seed_for, remote_list, retain_upcoming, shuffle_new_queue,
        shuffle_upcoming, splice_radio_into, swap_version, trim_played, twin_position, unshuffled,
        upcoming_queued, QueueState, RepeatMode, VideoUrls, KEEP_PLAYED, LOCAL_PLAYLIST_PREFIX,
        MAX_BOOST_DB,
    };

    #[test]
    fn swap_version_goes_both_ways() {
        let mut it = innertube::SongItem {
            video_id: "audio".into(),
            counterpart: Some("video".into()),
            thumbnail: Some("cover".into()),
            counterpart_thumbnail: Some("frame".into()),
            counterpart_segments: vec![seg(0, 5477, 484451)],
            ..Default::default()
        };
        assert!(swap_version(&mut it));
        assert_eq!((it.video_id.as_str(), it.counterpart.as_deref()), ("video", Some("audio")));
        assert!(it.is_video);
        assert_eq!(it.thumbnail.as_deref(), Some("frame"));
        assert_eq!(it.counterpart_segments, [seg(5477, 0, 484451)]);
        assert!(swap_version(&mut it));
        assert_eq!((it.video_id.as_str(), it.counterpart.as_deref()), ("audio", Some("video")));
        assert!(!it.is_video);
        assert_eq!(it.thumbnail.as_deref(), Some("cover"));
        assert_eq!(it.counterpart_segments, [seg(0, 5477, 484451)]);
        let mut album = innertube::SongItem {
            video_id: "audio".into(),
            counterpart: Some("video".into()),
            thumbnail: Some("cover".into()),
            ..Default::default()
        };
        assert!(swap_version(&mut album));
        assert_eq!(album.thumbnail.as_deref(), Some("cover"));
        let mut lone = innertube::SongItem { video_id: "a".into(), ..Default::default() };
        assert!(!swap_version(&mut lone));
        assert_eq!(lone.video_id, "a");
    }

    fn seg(start_ms: i64, twin_start_ms: i64, duration_ms: i64) -> innertube::Segment {
        innertube::Segment { start_ms, twin_start_ms, duration_ms }
    }


    #[test]
    fn a_switch_lands_on_the_same_moment_of_the_other_version() {
        let video = [seg(5477, 0, 484451)];
        let song = [seg(0, 5477, 484451)];
        assert_eq!(twin_position(100.0, &video), 94.523);
        assert_eq!(twin_position(94.523, &song), 100.0);
        assert_eq!(twin_position(3.0, &video), 0.0);
        assert_eq!(twin_position(42.0, &[]), 42.0);
    }

    #[test]
    fn a_switch_maps_through_every_segment() {
        let song = [seg(0, 22698, 86438), seg(86439, 123644, 141061)];
        let video = [seg(22698, 0, 86438), seg(123644, 86439, 141061)];
        assert_eq!(twin_position(60.0, &song), 82.698);
        assert_eq!(twin_position(150.0, &song), 187.205);
        assert_eq!(twin_position(187.205, &video), 150.0);
        assert_eq!(twin_position(10.0, &video), 0.0);
        assert_eq!(twin_position(115.0, &video), 86.439);
        assert_eq!(twin_position(265.5, &video), 227.5);
    }

    #[test]
    fn a_twin_is_adopted_only_by_a_row_without_one() {
        let twin = innertube::SongItem {
            video_id: "v".into(),
            counterpart: Some("s".into()),
            counterpart_thumbnail: Some("cover".into()),
            counterpart_segments: vec![seg(5477, 0, 484451)],
            ..Default::default()
        };
        let mut row = innertube::SongItem { video_id: "v".into(), ..Default::default() };
        assert!(adopt_twin(&mut row, &twin));
        assert_eq!(row.counterpart_thumbnail.as_deref(), Some("cover"));
        assert_eq!(row.counterpart_segments, [seg(5477, 0, 484451)]);
        assert!(!adopt_twin(&mut row, &innertube::SongItem::default()));
        let other = innertube::SongItem { counterpart: Some("x".into()), ..Default::default() };
        assert!(!adopt_twin(&mut row, &other));
        assert_eq!(row.counterpart.as_deref(), Some("s"));
        let mut album = innertube::SongItem {
            video_id: "v".into(),
            counterpart: Some("s".into()),
            ..Default::default()
        };
        assert!(adopt_twin(&mut album, &twin));
        assert_eq!(album.counterpart_thumbnail.as_deref(), Some("cover"));
        assert_eq!(album.counterpart_segments, [seg(5477, 0, 484451)]);
        assert!(!adopt_twin(&mut album, &twin));
    }

    #[test]
    fn a_playlist_twin_replaces_the_bare_one_from_either_side() {
        let pair = |song: &str, video: &str| innertube::SongItem {
            video_id: song.into(),
            thumbnail: Some(format!("{song}-cover")),
            counterpart: Some(video.into()),
            counterpart_thumbnail: Some(format!("{video}-frame")),
            ..Default::default()
        };
        let pairs = [pair("zoo", "zoo-playlist-video"), pair("fox", "fox-video")];
        let mut rows = [
            innertube::SongItem {
                counterpart: Some("zoo-main-video".into()),
                counterpart_thumbnail: Some("main-frame".into()),
                counterpart_segments: vec![seg(0, 5000, 1000)],
                ..pair("zoo", "zoo-main-video")
            },
            innertube::SongItem {
                video_id: "fox-video".into(),
                is_video: true,
                ..Default::default()
            },
            innertube::SongItem { video_id: "elsewhere".into(), ..Default::default() },
        ];
        assert!(adopt_playlist_twins(rows.iter_mut(), &pairs));
        assert_eq!(rows[0].counterpart.as_deref(), Some("zoo-playlist-video"));
        assert_eq!(rows[0].counterpart_thumbnail.as_deref(), Some("zoo-playlist-video-frame"));
        assert!(rows[0].counterpart_segments.is_empty(), "the old video's segments went with it");
        assert_eq!(rows[1].counterpart.as_deref(), Some("fox"));
        assert_eq!(rows[1].counterpart_thumbnail.as_deref(), Some("fox-cover"));
        assert_eq!(rows[2].counterpart, None);
        assert!(!adopt_playlist_twins(rows.iter_mut(), &pairs));
    }

    #[test]
    fn only_a_youtube_playlist_is_asked_for_its_twins() {
        assert_eq!(playlist_context(Some("VLPLCruHskPLraU")).as_deref(), Some("PLCruHskPLraU"));
        assert_eq!(playlist_context(Some("LM")).as_deref(), Some("LM"));
        assert_eq!(playlist_context(Some("VLRDCLAK5uy_x")), None);
        assert_eq!(playlist_context(Some("OLAK5uy_album")), None);
        assert_eq!(playlist_context(Some(&format!("{LOCAL_PLAYLIST_PREFIX}1"))), None);
        assert_eq!(playlist_context(None), None);
    }

    #[test]
    fn swapped_segments_stay_in_order() {
        let mut it = innertube::SongItem {
            video_id: "v".into(),
            counterpart: Some("s".into()),
            counterpart_segments: vec![seg(0, 50000, 10000), seg(20000, 0, 10000)],
            ..Default::default()
        };
        assert!(swap_version(&mut it));
        assert_eq!(it.counterpart_segments, [seg(0, 20000, 10000), seg(50000, 0, 10000)]);
    }

    #[test]
    fn prefer_version_only_moves_rows_off_the_wanted_side() {
        let mut it = innertube::SongItem {
            video_id: "audio".into(),
            counterpart: Some("video".into()),
            ..Default::default()
        };
        assert!(!prefer_version(&mut it, false));
        assert!(prefer_version(&mut it, true));
        assert_eq!(it.video_id, "video");
        assert!(!prefer_version(&mut it, true));
        assert!(prefer_version(&mut it, false));
        assert_eq!(it.video_id, "audio");
        // A music video with nothing to switch to stays a video.
        let mut lone =
            innertube::SongItem { video_id: "v".into(), is_video: true, ..Default::default() };
        assert!(!prefer_version(&mut lone, false));
    }

    #[test]
    fn a_cached_video_url_lives_then_expires() {
        let mut map = VideoUrls::new();
        let t0 = 1_700_000_000;
        put_url(&mut map, "abc", "https://example.invalid/v".into(), t0);
        assert_eq!(get_url(&map, "abc", t0 + 60).as_deref(), Some("https://example.invalid/v"));
        assert_eq!(get_url(&map, "abc", t0 + 5 * 60 * 60), None, "past the TTL, must miss");
        assert_eq!(get_url(&map, "nope", t0).as_deref(), None);
    }

    #[test]
    fn a_play_counts_halfway_in_or_at_thirty_seconds() {
        assert_eq!(history_threshold(0.0), 30.0, "unknown duration falls back to the full 30s");
        assert_eq!(history_threshold(40.0), 20.0, "short track: halfway");
        assert_eq!(history_threshold(600.0), 30.0, "long track: capped, not five minutes");
    }

    #[test]
    fn the_video_url_map_clears_at_its_cap() {
        let mut map = VideoUrls::new();
        for i in 0..9 {
            put_url(&mut map, &format!("id{i}"), "u".into(), 0);
        }
        assert_eq!(map.len(), 1);
        assert!(get_url(&map, "id8", 0).is_some(), "the newest insert survives the clear");
    }

    #[test]
    fn remote_list_keeps_the_tapped_row_and_drops_local_files() {
        let row = |id: &str| innertube::SongItem { video_id: id.into(), ..Default::default() };
        let items = vec![row("aaaaaaaaaaa"), row("/music/x.flac"), row("bbbbbbbbbbb")];
        let (tracks, start) = remote_list(&items, Some(2));
        let ids: Vec<_> = tracks.iter().map(|t| t.id.as_str()).collect();
        assert_eq!(ids, ["aaaaaaaaaaa", "bbbbbbbbbbb"]);
        assert_eq!(start, Some(1));
        let many: Vec<_> = (0..1200).map(|i| row(&format!("{i:011}"))).collect();
        let (tracks, start) = remote_list(&many, Some(1000));
        assert_eq!(tracks.len(), 500);
        assert_eq!(tracks[start.unwrap()].id, format!("{:011}", 1000));
        let (tracks, start) = remote_list(&many, None);
        assert_eq!((tracks[0].id.as_str(), start), ("00000000000", None));
    }

    #[test]
    fn queue_fingerprint_tracks_the_rows_not_their_metadata() {
        let row = |id: &str| innertube::SongItem { video_id: id.into(), ..Default::default() };
        let a = vec![row("a"), row("b"), row("c")];
        assert_eq!(queue_fingerprint(&a), queue_fingerprint(&[row("a"), row("b"), row("c")]));
        assert_ne!(queue_fingerprint(&a), queue_fingerprint(&[row("a"), row("c"), row("b")]));
        assert_ne!(queue_fingerprint(&a), queue_fingerprint(&[row("a"), row("b")]));
        assert_ne!(
            queue_fingerprint(&a),
            queue_fingerprint(&[row("a"), row("b"), row("c"), row("d")])
        );

        let mut patched = a.clone();
        patched[0].duration = Some("3:11".into());
        assert_eq!(queue_fingerprint(&a), queue_fingerprint(&patched));
        assert_ne!(
            queue_fingerprint(&a).to_string(),
            queue_fingerprint(&[row("a"), row("b")]).to_string()
        );
    }

    #[test]
    fn queue_fingerprint_distinguishes_same_video_id_rows_by_queue_metadata() {
        let row = |queued_from: Option<&str>| innertube::SongItem {
            video_id: "x".into(),
            queued_from: queued_from.map(Into::into),
            ..Default::default()
        };
        let a = vec![row(Some("Chill Mix")), row(None)];
        let b = vec![row(None), row(Some("Chill Mix"))];
        assert_ne!(queue_fingerprint(&a), queue_fingerprint(&b));

        let row2 = |set_video_id: Option<&str>| innertube::SongItem {
            video_id: "x".into(),
            set_video_id: set_video_id.map(Into::into),
            ..Default::default()
        };
        let c = vec![row2(Some("1")), row2(Some("2"))];
        let d = vec![row2(Some("2")), row2(Some("1"))];
        assert_ne!(queue_fingerprint(&c), queue_fingerprint(&d));
    }

    #[test]
    fn persist_fingerprint_changes_when_shuffle_toggles_with_identical_items() {
        let mut q = QueueState {
            items: vec![innertube::SongItem { video_id: "a".into(), ..Default::default() }],
            ..QueueState::default()
        };
        let off = persist_fingerprint(&q);
        q.shuffle_orig = Some(q.items.clone());
        let on = persist_fingerprint(&q);
        assert_ne!(off, on);
    }

    #[test]
    fn durations_round_trip_past_an_hour() {
        assert_eq!(format_duration(191_000), "3:11");
        assert_eq!(format_duration(5_468_000), "1:31:08");
        assert_eq!(parse_duration_ms(Some("1:31:08")), 5_468_000);
        assert_eq!(parse_duration_ms(Some("3:11")), 191_000);
    }
    use std::collections::HashSet;
    fn song(id: &str, by: Option<&str>) -> innertube::SongItem {
        innertube::SongItem {
            video_id: id.into(),
            title: id.into(),
            queued: by.is_some(),
            queued_by: by.map(Into::into),
            ..Default::default()
        }
    }

    #[test]
    fn player_response_repairs_a_missing_or_bogus_artist() {
        let with = |artists: &str, runs: Vec<&str>| innertube::SongItem {
            artists: artists.into(),
            artist_runs: runs
                .into_iter()
                .map(|t| innertube::models::metadata::ArtistRun {
                    text: t.into(),
                    id: Some("UCstale".into()),
                })
                .collect(),
            ..song("v", None)
        };

        let mut it = with("", vec![]);
        backfill_metadata(&mut it, None, Some("Delara"), None, None);
        assert_eq!(it.artists, "Delara");

        for bogus in [
            "Miley Cyrus • Plastic Hearts • 2020",
            "late night slow • 29M views",
            "Song • Dua Lipa",
        ] {
            let mut it = with(bogus, vec![bogus]);
            backfill_metadata(&mut it, None, Some("Dua Lipa"), None, None);
            assert_eq!(it.artists, "Dua Lipa", "{bogus} should have been replaced");
            assert!(it.artist_runs.is_empty(), "{bogus}: stale links must not survive the swap");
        }

        let mut it = with("Nicki Minaj, Ice Spice & Aqua", vec!["Nicki Minaj", " & ", "Aqua"]);
        backfill_metadata(&mut it, None, Some("Nicki Minaj"), None, None);
        assert_eq!(it.artists, "Nicki Minaj, Ice Spice & Aqua");
        assert_eq!(it.artist_runs.len(), 3);

        for author in [None, Some(""), Some("   ")] {
            let mut it = with("", vec![]);
            backfill_metadata(&mut it, None, author, None, None);
            assert_eq!(it.artists, "");
        }
    }

    #[test]
    fn player_response_fills_only_a_missing_duration() {
        let mut it = song("v", None);
        backfill_metadata(&mut it, Some("191"), None, None, None);
        assert_eq!(it.duration.as_deref(), Some("3:11"));

        let mut it = innertube::SongItem { duration: Some("3:02".into()), ..song("v", None) };
        backfill_metadata(&mut it, Some("191"), None, None, None);
        assert_eq!(it.duration.as_deref(), Some("3:02"));

        let mut it = song("v", None);
        backfill_metadata(&mut it, Some("not-a-number"), None, None, None);
        assert_eq!(it.duration, None);
    }

    #[test]
    fn player_response_settles_whether_the_track_is_a_video() {
        let mut it = song("v", None);
        backfill_metadata(&mut it, None, None, Some(true), None);
        assert!(it.is_video);
        backfill_metadata(&mut it, None, None, Some(false), None);
        assert!(!it.is_video);
        it.is_video = true;
        backfill_metadata(&mut it, None, None, None, None);
        assert!(it.is_video);
        it.is_episode = true;
        backfill_metadata(&mut it, None, None, None, None);
        assert!(it.is_episode);
        backfill_metadata(&mut it, None, None, None, Some(false));
        assert!(!it.is_episode);
    }

    #[test]
    fn trim_played_keeps_the_history_bounded() {
        let mut items: Vec<_> = (0..300).map(|i| song(&format!("s{i}"), None)).collect();
        let mut short = items[..150].to_vec();
        assert_eq!(trim_played(&mut short, 150, KEEP_PLAYED), 0);
        assert_eq!(short.len(), 150);
        assert_eq!(trim_played(&mut Vec::new(), 0, KEEP_PLAYED), 0);

        let current = 250;
        let playing = items[current].video_id.clone();
        let dropped = trim_played(&mut items, current, KEEP_PLAYED);
        assert_eq!(dropped, 50);
        assert_eq!(items.len(), 250);
        assert_eq!(items[current - dropped].video_id, playing);

        let mut items = vec![song("seed", None)];
        let mut current = 0;
        for hop in 0..30 {
            items.extend((0..20).map(|i| song(&format!("h{hop}-{i}"), None)));
            current += 20;
            let playing = items[current].video_id.clone();
            current -= trim_played(&mut items, current, KEEP_PLAYED);
            assert_eq!(items[current].video_id, playing);
            assert!(items.len() <= KEEP_PLAYED + 21, "grew to {}", items.len());
        }
    }

    #[test]
    fn dropping_upcoming_keeps_history_and_the_shuffle_snapshot_in_step() {
        let auto = |id: &str| innertube::SongItem { autoplay: true, ..song(id, None) };
        let ids = |v: &[innertube::SongItem]| {
            v.iter().map(|i| i.video_id.as_str()).collect::<Vec<_>>().join(",")
        };
        let mut q = QueueState {
            items: vec![
                auto("played"),
                song("now", None),
                auto("r1"),
                song("a1", None),
                auto("r2"),
            ],
            current: 1,
            shuffle_orig: Some(vec![
                auto("played"),
                song("now", None),
                song("a1", None),
                auto("r1"),
                auto("r2"),
            ]),
            ..Default::default()
        };
        assert!(retain_upcoming(&mut q, |i| !i.autoplay));
        assert_eq!(ids(&q.items), "played,now,a1");
        assert_eq!(ids(q.shuffle_orig.as_deref().unwrap()), "played,now,a1");
        assert_eq!(q.current, 1);
        assert!(!retain_upcoming(&mut q, |i| !i.autoplay), "nothing left to drop");
    }

    #[test]
    fn guest_adds_stack_fifo_after_current() {
        let solo = |id: &str| innertube::SongItem { queued: true, ..song(id, None) };
        let items = vec![song("a", None), song("b", None), song("c", None)];
        assert_eq!(guest_insert_index(&items, 0), 1);
        let items = vec![song("a", None), song("g1", Some("kim")), song("b", None)];
        assert_eq!(guest_insert_index(&items, 0), 2);
        let items = vec![song("a", None), solo("s1"), song("b", None)];
        assert_eq!(guest_insert_index(&items, 0), 2);
        let items = vec![song("a", None)];
        assert_eq!(guest_insert_index(&items, 0), 1);
        assert_eq!(guest_insert_index(&[], 0), 0);
    }

    #[test]
    fn radio_replaces_the_tail_but_keeps_history_and_manual_adds() {
        let ids = |items: &[innertube::SongItem]| {
            items.iter().map(|i| i.video_id.clone()).collect::<Vec<_>>()
        };
        let mut q = QueueState {
            items: vec![
                song("done", None),
                song("now", None),
                song("mine", Some("me")),
                song("old1", None),
                song("old2", None),
            ],
            current: 1,
            ..QueueState::default()
        };

        let page = vec![
            song("now", None),
            song("r1", None),
            song("done", None),
            song("mine", None),
            song("old1", None),
        ];
        splice_radio_into(&mut q, page, "RDAMVMnow".into(), Some("Now Radio".into()));

        assert_eq!(ids(&q.items), ["done", "now", "mine", "r1", "old1"]);
        assert_eq!(q.current, 1);
        assert_eq!(q.radio_seed.as_deref(), Some("RDAMVMnow"));
        assert_eq!(q.source_name.as_deref(), Some("Now Radio"));
        assert!(q.items.iter().all(|i| !i.autoplay));
    }

    #[test]
    fn radio_started_under_shuffle_stays_shuffled_and_restorable() {
        let mut items = vec![song("now", None)];
        let mut q = QueueState {
            shuffle_orig: Some(items.clone()),
            items: std::mem::take(&mut items),
            current: 0,
            ..QueueState::default()
        };
        let page: Vec<_> = (0..50).map(|i| song(&format!("r{i}"), None)).collect();
        splice_radio_into(&mut q, page, "RDAMVMnow".into(), None);

        assert_eq!(q.items[0].video_id, "now");
        let orig = q.shuffle_orig.as_ref().unwrap();
        assert_eq!(orig.len(), 51);
        let mut a: Vec<_> = orig.iter().map(|i| i.video_id.clone()).collect();
        let mut b: Vec<_> = q.items.iter().map(|i| i.video_id.clone()).collect();
        a.sort();
        b.sort();
        assert_eq!(a, b);
    }

    #[test]
    fn next_index_wraps_only_on_repeat_all() {
        assert_eq!(next_index(3, 2, RepeatMode::Off), None);
        assert_eq!(next_index(3, 2, RepeatMode::All), Some(0));
        assert_eq!(next_index(3, 2, RepeatMode::One), None);
        assert_eq!(next_index(3, 0, RepeatMode::Off), Some(1));
        assert_eq!(next_index(0, 0, RepeatMode::All), None);
        assert_eq!(next_index(1, 0, RepeatMode::All), Some(0));
    }


    #[test]
    fn appended_page_mixes_into_the_tail_but_leaves_the_primed_slot() {
        let ids = |items: &[innertube::SongItem]| {
            items.iter().map(|i| i.video_id.clone()).collect::<Vec<_>>()
        };
        let page = || (0..100).map(|i| song(&format!("p{i}"), None)).collect::<Vec<_>>();
        let mut tail_positions = Vec::new();

        for _ in 0..20 {
            let items = vec![song("a", None), song("b", None), song("c", None)];
            let mut q = QueueState {
                shuffle_orig: Some(items.clone()),
                items,
                current: 0,
                lookahead_loaded: Some(1),
                ..QueueState::default()
            };
            append_page(&mut q, page(), true, false);

            assert_eq!(q.items.len(), 103);
            assert_eq!(q.items[0].video_id, "a");
            assert_eq!(q.items[1].video_id, "b");
            assert_eq!(ids(q.shuffle_orig.as_ref().unwrap()).len(), 103);
            assert_eq!(ids(q.shuffle_orig.as_ref().unwrap())[..3], ["a", "b", "c"]);
            let mut sorted = ids(&q.items);
            sorted.sort();
            let mut expected = ids(q.shuffle_orig.as_ref().unwrap());
            expected.sort();
            assert_eq!(sorted, expected);

            tail_positions.push(q.items.iter().position(|i| i.video_id == "c").unwrap());
        }

        assert!(tail_positions.iter().any(|&p| p != 2), "page was appended, not mixed in");
    }

    #[test]
    fn appended_page_keeps_order_when_shuffle_is_off() {
        let mut q = QueueState {
            items: vec![song("a", None), song("b", None)],
            current: 0,
            ..QueueState::default()
        };
        append_page(&mut q, vec![song("c", None), song("d", None)], true, false);
        let ids: Vec<_> = q.items.iter().map(|i| i.video_id.as_str()).collect();
        assert_eq!(ids, ["a", "b", "c", "d"]);
        assert!(q.shuffle_orig.is_none());
    }

    #[test]
    fn appended_page_joins_the_add_to_queue_block_it_belongs_to() {
        let from = |id: &str, pl: &str| innertube::SongItem {
            queued_end: true,
            queued_from: Some(pl.into()),
            ..song(id, None)
        };
        let items = vec![song("a", None), song("b", None), from("x1", "X"), from("y1", "Y")];
        let mut q = QueueState {
            shuffle_orig: Some(items.clone()),
            items,
            current: 0,
            ..QueueState::default()
        };
        append_page(&mut q, vec![from("x2", "X"), from("x3", "X")], false, false);
        let ids: Vec<_> = q.items.iter().map(|i| i.video_id.as_str()).collect();
        assert_eq!(ids, ["a", "b", "x1", "x2", "x3", "y1"]);
        assert_eq!(q.shuffle_orig.as_ref().unwrap().len(), 6);
    }

    #[test]
    fn moving_the_pointer_clears_the_one_retry_marker() {
        let mut q = QueueState {
            items: vec![song("a", None), song("b", None)],
            current: 0,
            retried: Some("a".into()),
            ..QueueState::default()
        };
        q.seek_to(1);
        assert_eq!(q.retried, None);
    }

    #[test]
    fn a_cached_url_must_outlive_the_track_it_is_replayed_for() {
        let now = 1_000;
        let three_minutes = 180;
        let an_hour = 3_847;
        let ten_minutes_left = now + 600;
        assert!(ten_minutes_left > cache_horizon(now, three_minutes));
        assert!(ten_minutes_left < cache_horizon(now, an_hour));
        assert_eq!(cache_horizon(now, 0), now + 60);
    }

    #[test]
    fn dropping_a_duplicate_before_the_current_track_moves_the_current_index() {
        let mut items =
            vec![song("dup", None), song("a", None), song("b", None), song("dup", None)];
        let mut current = 1;
        let ids = HashSet::from(["dup"]);
        assert!(drop_duplicates(&mut items, &mut current, &ids));

        let left: Vec<_> = items.iter().map(|i| i.video_id.as_str()).collect();
        assert_eq!(left, ["a", "b"]);
        assert_eq!(current, 0);
        assert_eq!(guest_insert_index(&items, current), 1);

        let mut items = vec![song("a", None), song("b", None)];
        let mut current = 0;
        assert!(!drop_duplicates(&mut items, &mut current, &HashSet::from(["a"])));
        assert_eq!(items.len(), 2);
    }

    #[test]
    fn add_to_queue_goes_to_the_tail_ahead_of_autoplay() {
        let queued = |id: &str| innertube::SongItem { queued: true, ..song(id, None) };
        let added = |id: &str| innertube::SongItem { queued_end: true, ..song(id, None) };
        let auto = |id: &str| innertube::SongItem { autoplay: true, ..song(id, None) };
        let q = QueueState {
            items: vec![song("a", None), song("b", None), song("c", None)],
            current: 0,
            ..QueueState::default()
        };
        assert_eq!(enqueue_at(&q), 3);

        let q = QueueState {
            items: vec![song("a", None), queued("mine"), song("b", None), added("x1"), auto("r1")],
            current: 0,
            ..QueueState::default()
        };
        assert_eq!(enqueue_at(&q), 4);

        let q = QueueState {
            items: vec![song("r1", None), added("x1"), song("r2", None), song("r3", None)],
            current: 0,
            radio: true,
            ..QueueState::default()
        };
        assert_eq!(enqueue_at(&q), 2);

        let q = QueueState { items: vec![song("a", None)], current: 0, ..QueueState::default() };
        assert_eq!(enqueue_at(&q), 1);
    }

    #[test]
    fn the_playing_playlists_next_page_goes_in_front_of_the_adds() {
        let queued = |id: &str| innertube::SongItem { queued: true, ..song(id, None) };
        let added = |id: &str| innertube::SongItem { queued_end: true, ..song(id, None) };
        let auto = |id: &str| innertube::SongItem { autoplay: true, ..song(id, None) };
        let ids = |q: &QueueState| q.items.iter().map(|i| i.video_id.clone()).collect::<Vec<_>>();

        let mut q = QueueState {
            items: vec![song("a1", None), queued("p"), song("a2", None), added("x1"), auto("r1")],
            current: 0,
            ..QueueState::default()
        };
        append_page(&mut q, vec![song("a3", None), song("a4", None)], true, false);
        assert_eq!(ids(&q), ["a1", "p", "a2", "a3", "a4", "x1", "r1"]);

        let mut q = QueueState {
            items: vec![song("a1", None), added("x1")],
            current: 0,
            ..QueueState::default()
        };
        append_page(&mut q, vec![song("a2", None)], true, false);
        assert_eq!(ids(&q), ["a1", "a2", "x1"]);
    }

    #[test]
    fn mixes_are_not_walked() {
        assert!(is_mix(Some("VLRDCLAK5uy_abc")));
        assert!(is_mix(Some("RDAMVMxyz")));
        assert!(!is_mix(Some("VLPL123")));
        assert!(!is_mix(Some("VLOLAK5uy_abc")));
        assert!(!is_mix(None));
    }


    #[test]
    fn removed_row_stays_out_after_unshuffle() {
        let row = |id: &str, set: &str| innertube::SongItem {
            set_video_id: Some(set.into()),
            ..song(id, None)
        };
        let orig = vec![row("a", "1"), row("b", "2"), row("c", "3"), row("b", "4")];
        let mut q = QueueState {
            items: vec![row("a", "1"), row("b", "4"), row("c", "3"), row("b", "2")],
            shuffle_orig: Some(orig),
            ..Default::default()
        };
        assert_eq!(q.remove_row(3).set_video_id.as_deref(), Some("2"));
        let orig = q.shuffle_orig.take().unwrap();
        let sets = orig.iter().map(|s| s.set_video_id.clone().unwrap()).collect::<Vec<_>>();
        assert_eq!(sets, ["1", "3", "4"]);
        let (items, _) = unshuffled(orig, &HashSet::from(["a".to_owned()]), "a", 0);
        assert_eq!(items.iter().filter(|s| s.video_id == "b").count(), 1);
        let mut q = QueueState {
            items: vec![row("a", "1"), song("c", Some("me")), row("c", "3")],
            shuffle_orig: Some(vec![row("a", "1"), row("c", "3")]),
            ..Default::default()
        };
        q.remove_row(1);
        assert_eq!(q.shuffle_orig.unwrap().len(), 2, "the playlist's own copy stays");
    }

    #[test]
    fn unshuffle_restores_order_and_current() {
        let orig = vec![song("a", None), song("b", None), song("c", None), song("d", None)];
        let heard = |ids: &[&str]| ids.iter().map(|s| (*s).to_owned()).collect::<HashSet<String>>();
        let ids = |items: &[innertube::SongItem]| {
            items.iter().map(|i| i.video_id.clone()).collect::<Vec<_>>()
        };

        let (items, idx) = unshuffled(orig.clone(), &heard(&["c"]), "c", 9);
        assert_eq!(ids(&items), ["a", "b", "c", "d"]);
        assert_eq!(idx, 2);
        let (items, idx) = unshuffled(orig.clone(), &heard(&["a", "b", "c", "d"]), "c", 9);
        assert_eq!(ids(&items), ["a", "b", "c"]);
        assert_eq!(idx, 2);
        let (items, idx) = unshuffled(orig.clone(), &heard(&["a", "c"]), "a", 9);
        assert_eq!(ids(&items), ["a", "b", "d"]);
        assert_eq!(idx, 0);
        let (_, idx) = unshuffled(orig, &HashSet::new(), "zz", 9);
        assert_eq!(idx, 3);
        let with_adds = vec![
            song("a", None),
            song("b", None),
            song("c", None),
            innertube::SongItem { queued: true, ..song("mine1", None) },
            innertube::SongItem { queued: true, ..song("mine2", None) },
        ];
        let (items, idx) = unshuffled(with_adds, &heard(&["a"]), "a", 9);
        assert_eq!(ids(&items), ["a", "mine1", "mine2", "b", "c"]);
        assert_eq!(idx, 0);

        let with_adds = vec![
            song("a", None),
            song("b", None),
            innertube::SongItem { queued_end: true, ..song("tail", None) },
            song("c", None),
            innertube::SongItem { queued: true, ..song("mine", None) },
        ];
        let (items, _) = unshuffled(with_adds, &heard(&["a"]), "a", 9);
        assert_eq!(ids(&items), ["a", "mine", "b", "c", "tail"]);
    }

    #[test]
    fn shuffle_preserves_prefix_and_multiset() {
        let ids: Vec<String> = (0..10).map(|i| format!("t{i}")).collect();
        let mut items: Vec<_> = ids.iter().map(|id| song(id, None)).collect();
        shuffle_upcoming(&mut items, 2, false);

        for (i, id) in ids.iter().take(3).enumerate() {
            assert_eq!(&items[i].video_id, id);
        }

        let mut got: Vec<_> = items.iter().map(|i| i.video_id.clone()).collect();
        got.sort();
        let mut want = ids.clone();
        want.sort();
        assert_eq!(got, want);
    }

    #[test]
    fn new_queue_shuffle_plays_clicked_track_first() {
        let ids: Vec<String> = (0..10).map(|i| format!("t{i}")).collect();
        let mut items: Vec<_> = ids.iter().map(|id| song(id, None)).collect();
        let cur = shuffle_new_queue(&mut items, 7);
        assert_eq!(cur, 0);
        assert_eq!(items[0].video_id, "t7"); // the clicked track plays first…
        let mut got: Vec<_> = items.iter().map(|i| i.video_id.clone()).collect();
        got.sort();
        let mut want = ids.clone();
        want.sort();
        assert_eq!(got, want);
        let mut empty: Vec<innertube::SongItem> = vec![];
        assert_eq!(shuffle_new_queue(&mut empty, 3), 0);
        let mut one = vec![song("only", None)];
        assert_eq!(shuffle_new_queue(&mut one, 5), 0);
        assert_eq!(one[0].video_id, "only");
    }

    #[test]
    fn manual_adds_survive_context_switch() {
        let solo = |id: &str| innertube::SongItem { queued: true, ..song(id, None) };
        let items = vec![solo("q0"), song("b", None), solo("q1"), song("c", None), solo("q2")];
        let carried = upcoming_queued(&items, 1);
        let ids: Vec<_> = carried.iter().map(|i| i.video_id.as_str()).collect();
        assert_eq!(ids, ["q1", "q2"]);
        assert!(upcoming_queued(&[song("a", None)], 0).is_empty());
    }

    #[test]
    fn shuffle_leaves_manual_queue_block_in_place() {
        let solo = |id: &str| innertube::SongItem { queued: true, ..song(id, None) };
        let mut items = vec![song("now", None), solo("q1"), solo("q2")];
        items.extend((0..8).map(|i| song(&format!("t{i}"), None)));
        shuffle_upcoming(&mut items, 0, false);
        assert_eq!(items[1].video_id, "q1");
        assert_eq!(items[2].video_id, "q2");
        assert_eq!(items.len(), 11);
    }

    #[test]
    fn shuffle_randomizes_a_play_next_album_but_not_loose_adds() {
        let solo = |id: &str| innertube::SongItem { queued: true, ..song(id, None) };
        let from = |id: &str, name: &str| innertube::SongItem {
            queued: true,
            queued_from: Some(name.into()),
            ..song(id, None)
        };
        let mut moved = false;
        for _ in 0..20 {
            let mut items = vec![song("now", None), solo("q1"), solo("q2")];
            items.extend((0..12).map(|i| from(&format!("a{i}"), "Album")));
            items.extend((0..4).map(|i| song(&format!("t{i}"), None)));
            shuffle_upcoming(&mut items, 0, false);
            assert_eq!(items[1].video_id, "q1");
            assert_eq!(items[2].video_id, "q2");
            let block: Vec<_> = items[3..15].iter().map(|i| i.video_id.clone()).collect();
            assert!(block.iter().all(|id| id.starts_with('a')), "the block kept its place");
            moved |= block != (0..12).map(|i| format!("a{i}")).collect::<Vec<_>>();
            let mut sorted = block.clone();
            sorted.sort();
            sorted.dedup();
            assert_eq!(sorted.len(), 12, "nothing lost or duplicated");
        }
        assert!(moved, "the album block was never shuffled");
    }

    #[test]
    fn shuffle_keeps_autoplay_after_queue_tracks() {
        let auto = |id: &str| innertube::SongItem { autoplay: true, ..song(id, None) };
        let mut items = vec![song("now", None)];
        items.extend((0..4).map(|i| song(&format!("p{i}"), None)));
        items.extend((0..4).map(|i| auto(&format!("a{i}"))));
        shuffle_upcoming(&mut items, 0, false);
        let flags: Vec<bool> = items[1..].iter().map(|i| i.autoplay).collect();
        assert_eq!(flags, [false, false, false, false, true, true, true, true]);
        assert_eq!(items.len(), 9);
    }


    #[test]
    fn shuffle_keeps_tail_adds_behind_the_playlist_in_their_order() {
        let added = |id: &str| innertube::SongItem { queued_end: true, ..song(id, None) };
        let auto = |id: &str| innertube::SongItem { autoplay: true, ..song(id, None) };
        let mut items = vec![song("now", None)];
        items.extend((0..6).map(|i| song(&format!("p{i}"), None)));
        items.extend((0..4).map(|i| added(&format!("x{i}"))));
        items.extend((0..2).map(|i| auto(&format!("a{i}"))));
        shuffle_upcoming(&mut items, 0, false);
        let ids: Vec<_> = items.iter().map(|i| i.video_id.as_str()).collect();
        let mut playlist = ids[1..7].to_vec();
        playlist.sort_unstable();
        assert_eq!(playlist, ["p0", "p1", "p2", "p3", "p4", "p5"]);
        assert_eq!(ids[7..11], ["x0", "x1", "x2", "x3"]);
        assert!(items[11..].iter().all(|i| i.autoplay));
    }

    #[test]
    fn shuffling_the_whole_queue_mixes_the_adds_in() {
        let queued = |id: &str| innertube::SongItem { queued: true, ..song(id, None) };
        let added = |id: &str| innertube::SongItem { queued_end: true, ..song(id, None) };
        let auto = |id: &str| innertube::SongItem { autoplay: true, ..song(id, None) };
        let mut items = vec![song("now", None), queued("next")];
        items.extend((0..20).map(|i| song(&format!("p{i}"), None)));
        items.extend((0..20).map(|i| added(&format!("x{i}"))));
        items.extend((0..2).map(|i| auto(&format!("a{i}"))));
        let before: HashSet<String> = items.iter().map(|i| i.video_id.clone()).collect();
        shuffle_upcoming(&mut items, 0, true);
        assert_eq!(items[1].video_id, "next");
        assert!(items[42..].iter().all(|i| i.autoplay));
        assert_eq!(items.iter().map(|i| i.video_id.clone()).collect::<HashSet<_>>(), before);
        assert!(items[2..22].iter().any(|i| i.queued_end), "adds are mixed into the playlist");
    }

    #[test]
    fn radio_seed_from_source() {
        // Playlist browseIds are VL-prefixed — stripped before building the radio id.
        // A mix is already a radio playlist — it seeds autoplay as itself, not wrapped again.
        assert_eq!(radio_seed_for(Some("VLRDCLAK5uy_x".into())).as_deref(), Some("RDCLAK5uy_x"));
        assert_eq!(radio_seed_for(Some("VLPL123".into())).as_deref(), Some("RDAMPLPL123"));
        // Album audio playlist ids come bare.
        assert_eq!(radio_seed_for(Some("OLAK5uy_x".into())).as_deref(), Some("RDAMPLOLAK5uy_x"));
        // No source (single song / artist top-songs) → no pinned seed.
        assert_eq!(radio_seed_for(None), None);
        // A playlist on this machine has no YouTube radio: autoplay seeds off the last track.
        assert_eq!(radio_seed_for(Some(format!("{LOCAL_PLAYLIST_PREFIX}7"))), None);
    }

    #[test]
    fn autoplay_merge_dedupes_and_caps() {
        let mut items = vec![song("a", None), song("b", None)];
        let existing: std::collections::HashSet<String> =
            items.iter().map(|i| i.video_id.clone()).collect();
        // "a" is already queued, "c" appears twice in the radio result — one copy survives.
        let fresh = vec![
            song("a", None),
            song("c", None),
            song("c", None),
            song("d", None),
            song("e", None),
        ];
        let added = merge_radio(&mut items, fresh, existing.clone(), 2);
        assert_eq!(added, 2); // cap honored: c + d, e cut off
        let ids: Vec<_> = items.iter().map(|i| i.video_id.as_str()).collect();
        assert_eq!(ids, ["a", "b", "c", "d"]);
        // Appended tracks are marked autoplay (the UI's divider/badge key); originals aren't.
        assert!(items[2].autoplay && items[3].autoplay);
        assert!(!items[0].autoplay && !items[1].autoplay);
        // Nothing new in the radio result → 0, queue untouched (playback then stops as before).
        assert_eq!(merge_radio(&mut items.clone(), vec![song("a", None)], existing, 20), 0);
    }

    #[test]
    fn radio_puts_unheard_songs_first() {
        let mut items: Vec<_> = ["a", "b", "c", "d", "e"].map(|id| song(id, None)).into();
        let heard = [("a".to_owned(), 300), ("c".to_owned(), 100)].into();
        freshen(&mut items, &heard);
        let ids: Vec<_> = items.iter().map(|i| i.video_id.as_str()).collect();
        // Unheard keep YouTube's order; heard follow, the one heard longest ago first.
        assert_eq!(ids, ["b", "d", "e", "c", "a"]);
    }

    #[test]
    fn loudness_gain_moves_toward_the_target() {
        // "As It Was" measures loudnessDb 7.77 ⇒ -6.23 LUFS, 0.77 dB over the -7 target.
        assert_eq!(loudness_gain(Some(7.77)).map(|g| (g * 100.0).round()), Some(-77.0));
        // Exactly on target gets no filter at all.
        assert_eq!(loudness_gain(Some(7.0)), None);
        // Quieter masters are lifted: "Shape of You" 6.35 ⇒ +0.65 dB.
        assert_eq!(loudness_gain(Some(6.35)).map(|g| (g * 100.0).round()), Some(65.0));
        // ...but by no more than the cap ("bad guy" 0.11 would want +6.89).
        assert_eq!(loudness_gain(Some(0.11)), Some(MAX_BOOST_DB));
        assert_eq!(loudness_gain(Some(-5.0)), Some(MAX_BOOST_DB));
        // Extreme loudness clamps at −24 dB.
        assert_eq!(loudness_gain(Some(40.0)), Some(-24.0));
        // No metadata → no filter.
        assert_eq!(loudness_gain(None), None);
    }

    /// Clicking a song outside the queue replaces it, and Previous then has to reach the track
    /// that was playing, where it was left, with its own order and shuffle behind it.
    #[test]
    fn a_replaced_queue_comes_back_where_it_was_left() {
        let mut q = QueueState {
            items: vec![song("a", None), song("b", None), song("c", None)],
            current: 1,
            shuffle_orig: Some(vec![song("c", None), song("b", None), song("a", None)]),
            source_name: Some("Deep cuts".into()),
            source_id: Some("PL1".into()),
            radio_seed: Some("RDAMPLPL1".into()),
            ..QueueState::default()
        };

        q.keep_context(42.5);
        q.items = vec![song("clicked", None)]; // what `play_song` does next
        q.current = 0;
        assert!(q.shuffle_orig.is_none(), "the new queue starts on its own terms");

        let prev = q.prev_context.take().expect("the replaced queue is kept");
        assert_eq!(q.restore_context(prev), ("b".into(), 42.5));
        assert_eq!(
            q.items.iter().map(|i| i.video_id.as_str()).collect::<Vec<_>>(),
            ["a", "b", "c"]
        );
        assert_eq!(q.current, 1);
        assert_eq!(q.source_id.as_deref(), Some("PL1"));
        assert_eq!(q.radio_seed.as_deref(), Some("RDAMPLPL1"));
        assert!(q.shuffle_orig.is_some(), "shuffle came back with it");
        assert!(q.prev_context.is_none(), "one level deep: the restore is the end of it");
    }

    /// The panel's "Back to …" line is drawn from this, so it has to name the track Previous would
    /// actually start, and it has to disappear once the restore is out of reach.
    #[test]
    fn the_back_line_lasts_as_long_as_the_restore_does() {
        let mut q = QueueState {
            items: vec![song("a", None), song("b", None)],
            current: 1,
            ..QueueState::default()
        };
        assert_eq!(prev_track_title(&q), None, "nothing was replaced");

        q.keep_context(12.0);
        q.items = vec![song("clicked", None)];
        q.current = 0;
        assert_eq!(prev_track_title(&q), Some("b"));

        // The radio hydrated behind the clicked song and it played on: Previous has a track of its
        // own to reach now, so the kept queue and the line go.
        q.items.push(song("radio", None));
        q.seek_to(1);
        assert_eq!(prev_track_title(&q), None);
        // And back at the head (repeat-all wrapped, or the first row was clicked) it stays gone.
        q.seek_to(0);
        assert_eq!(prev_track_title(&q), None);
    }

    /// An empty queue is not a context worth coming back to — Previous would land on nothing.
    #[test]
    fn nothing_is_kept_from_an_empty_queue() {
        let mut q = QueueState::default();
        q.keep_context(0.0);
        assert!(q.prev_context.is_none());
    }
}
