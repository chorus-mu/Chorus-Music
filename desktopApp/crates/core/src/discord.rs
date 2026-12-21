use std::collections::VecDeque;
use std::sync::mpsc::{channel, Receiver, RecvTimeoutError, Sender, TryRecvError};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use discord_rich_presence::{activity, DiscordIpc, DiscordIpcClient};
use innertube::SongItem;

const APP_ID: &str = "1554131750899163186";

const SONG_URL: &str = "https://music.youtube.com/watch?v=";
const ARTIST_URL: &str = "https://music.youtube.com/channel/";
const ALBUM_URL: &str = "https://music.youtube.com/browse/";
const REPO_URL: &str = "https://github.com/chorus-mu/Chorus-Music";
const BADGE_URL: &str = "chorus-espresso-ivory-1024x1024";
const CONNECT_RETRY_MIN: Duration = Duration::from_secs(1);
const CONNECT_RETRY_MAX: Duration = Duration::from_secs(15);
const IDLE_TICK: Duration = Duration::from_secs(15);
const SEEK_DRIFT_MS: i64 = 2_000;
const SEND_FLOOR: Duration = Duration::from_millis(1_500);
const REFRESH_INTERVAL: Duration = Duration::from_secs(45);
const DURATION_GRACE: Duration = Duration::from_millis(800);
const MAX_FRAMES: usize = 5;
const FRAME_WINDOW: Duration = Duration::from_secs(21);
const TRACK_SETTLE: Duration = Duration::from_millis(1000);
const MIN_WAIT: Duration = Duration::from_millis(10);
const MAX_FIELD: usize = 128;
const MAX_ASSET_URL: usize = 256;
const MAX_BUTTON_URL: usize = 512;

#[derive(Clone, PartialEq, serde::Deserialize)]
#[serde(default)]
pub struct RpcConfig {
    status_line: String,
    app_name: String,
    line1: String,
    line2: String,
    cover: bool,
    line3: String,
    link_line1: bool,
    link_line2: bool,
    link_cover: bool,
    timestamps: bool,
    badge: bool,
    show_paused: bool,
    hide_details: bool,
    button1: String,
    button2: String,
    activity_type: String,
    large_image_url: String,
    button1_label: String,
    button1_url: String,
    button2_label: String,
    button2_url: String,
}

impl Default for RpcConfig {
    fn default() -> Self {
        RpcConfig {
            status_line: "line2".into(),
            app_name: String::new(),
            line1: "title".into(),
            line2: "artist".into(),
            cover: true,
            line3: "album".into(),
            link_line1: false,
            link_line2: false,
            link_cover: false,
            timestamps: true,
            badge: true,
            show_paused: false,
            hide_details: false,
            button1: "listen".into(),
            button2: "app".into(),
            activity_type: "listening".into(),
            large_image_url: String::new(),
            button1_label: String::new(),
            button1_url: String::new(),
            button2_label: String::new(),
            button2_url: String::new(),
        }
    }
}

impl RpcConfig {
    pub fn parse(json: Option<&str>) -> Self {
        json.and_then(|s| serde_json::from_str(s).ok()).unwrap_or_default()
    }
}

enum Msg {
    Track(Box<Track>),
    Album {
        video_id: String,
        album: String,
    },
    Duration(f64),
    Position {
        pos: f64,
        at: Instant,
    },
    Playing(bool),
    Enabled(bool),
    Config(Box<RpcConfig>),
}

#[derive(Clone)]
struct Track {
    video_id: String,
    title: String,
    artists: String,
    artist_id: Option<String>,
    album: Option<String>,
    album_id: Option<String>,
    thumbnail: Option<String>,
    local: bool,
}

pub struct DiscordHandle {
    tx: Sender<Msg>,
}

impl DiscordHandle {
    pub fn set_track(&self, item: &SongItem) {
        let local = crate::common::is_local_song(&item.video_id);
        let _ = self.tx.send(Msg::Track(Box::new(Track {
            video_id: item.video_id.clone(),
            title: item.title.clone(),
            artists: item.artists.clone(),
            artist_id: item.artist_id.clone(),
            album: item.album.clone(),
            album_id: item.album_id.clone(),
            thumbnail: item.thumbnail.as_deref().filter(|_| !local).and_then(discord_thumb),
            local,
        })));
    }

    pub fn set_album(&self, video_id: &str, album: &str) {
        let _ = self.tx.send(Msg::Album { video_id: video_id.to_owned(), album: album.to_owned() });
    }

    pub fn set_duration(&self, secs: f64, speed: f64) {
        let _ = self.tx.send(Msg::Duration(secs / speed));
    }

    pub fn set_position(&self, pos: f64, speed: f64) {
        let _ = self.tx.send(Msg::Position { pos: pos / speed, at: Instant::now() });
    }

    pub fn set_playing(&self, playing: bool) {
        let _ = self.tx.send(Msg::Playing(playing));
    }

    pub fn set_enabled(&self, on: bool) {
        let _ = self.tx.send(Msg::Enabled(on));
    }
    pub fn set_config(&self, cfg: RpcConfig) {
        let _ = self.tx.send(Msg::Config(Box::new(cfg)));
    }
}

pub fn spawn(enabled: bool, cfg: RpcConfig) -> Option<DiscordHandle> {
    if APP_ID.is_empty() || !APP_ID.bytes().all(|b| b.is_ascii_digit()) {
        tracing::warn!(APP_ID, "discord rich presence disabled: APP_ID is not a Discord app id");
        return None;
    }
    let (tx, rx) = channel::<Msg>();
    match std::thread::Builder::new()
        .name("discord-rpc".into())
        .spawn(move || run(rx, Presence::new(enabled, cfg)))
    {
        Ok(_) => Some(DiscordHandle { tx }),
        Err(e) => {
            tracing::warn!(error = %e, "discord-rpc thread spawn failed");
            None
        }
    }
}

fn run(rx: Receiver<Msg>, mut p: Presence) {
    let mut wait = p.sync();
    loop {
        match rx.recv_timeout(wait) {
            Ok(msg) => {
                p.apply(msg);
                loop {
                    match rx.try_recv() {
                        Ok(msg) => p.apply(msg),
                        Err(TryRecvError::Empty) => break,
                        Err(TryRecvError::Disconnected) => {
                            p.disconnect();
                            return;
                        }
                    }
                }
            }
            Err(RecvTimeoutError::Timeout) => {}
            Err(RecvTimeoutError::Disconnected) => {
                p.disconnect();
                return;
            }
        }
        wait = p.sync();
    }
}

#[derive(Debug, PartialEq)]
enum Act {
    Idle,
    Wait(Duration),
    Push,
    Clear,
}

struct Presence {
    enabled: bool,
    cfg: RpcConfig,
    client: Option<DiscordIpcClient>,
    last_connect_try: Option<Instant>,
    connect_backoff: Duration,
    track: Option<Track>,
    track_at: Instant,
    duration: f64,
    playing: bool,
    played: bool,
    pos: f64,
    pos_at: Instant,
    sent: Option<Sent>,
    cfg_dirty: bool,
    last_send: Option<Instant>,
    sends: VecDeque<Instant>,
}

struct Sent {
    video_id: String,
    playing: bool,
    start_ms: i64,
    duration: f64,
}

impl Presence {
    fn new(enabled: bool, cfg: RpcConfig) -> Self {
        Presence {
            enabled,
            cfg,
            client: None,
            last_connect_try: None,
            connect_backoff: CONNECT_RETRY_MIN,
            track: None,
            track_at: Instant::now(),
            duration: 0.0,
            playing: false,
            played: false,
            pos: 0.0,
            pos_at: Instant::now(),
            sent: None,
            cfg_dirty: false,
            last_send: None,
            sends: VecDeque::new(),
        }
    }

    fn estimate(&self) -> f64 {
        if self.playing {
            self.pos + self.pos_at.elapsed().as_secs_f64()
        } else {
            self.pos
        }
    }

    fn apply(&mut self, msg: Msg) {
        match msg {
            Msg::Track(t) => {
                self.track = Some(*t);
                self.track_at = Instant::now();
                self.pos = 0.0;
                self.pos_at = Instant::now();
                self.duration = 0.0;
            }
            Msg::Album { video_id, album } => {
                if let Some(t) = self.track.as_mut().filter(|t| t.video_id == video_id) {
                    t.album = Some(album);
                    self.cfg_dirty = true;
                }
            }
            Msg::Duration(secs) => self.duration = secs,
            Msg::Position { pos, at } => {
                self.pos = pos;
                self.pos_at = at;
            }
            Msg::Playing(on) => {
                self.played |= on;
                if self.playing != on {
                    // Fold the accrued playtime into `pos` before flipping, so pausing freezes the
                    // estimate and resuming restarts the clock from the frozen value.
                    self.pos = self.estimate();
                    self.pos_at = Instant::now();
                    self.playing = on;
                }
            }
            Msg::Enabled(on) => {
                if self.enabled != on {
                    self.enabled = on;
                    if !on {
                        self.disconnect();
                    }
                }
            }
            // The dirty flag is what makes the change visible: `wants_push` compares the *track*,
            // not the rendered card, so an unchanged track would otherwise keep the old layout on
            // screen until the next song.
            Msg::Config(cfg) => {
                if self.cfg != *cfg {
                    self.cfg = *cfg;
                    self.cfg_dirty = true;
                }
            }
        }
    }

    /// Reconcile Discord with the desired state, returning how long to sleep before re-deciding.
    fn sync(&mut self) -> Duration {
        if !self.enabled {
            return IDLE_TICK;
        }
        // Hold the socket open for as long as presence is on, so a track change finds it already
        // there. Internally throttled by the backoff, so this is a no-op once connected.
        self.ensure_connected();

        let wait = match self.plan() {
            Act::Idle => IDLE_TICK,
            Act::Wait(d) => d,
            Act::Push => {
                if self.ensure_connected() {
                    self.push_card();
                }
                IDLE_TICK
            }
            Act::Clear => {
                self.clear_shown();
                IDLE_TICK
            }
        };
        // Still down? Wake for the next connect attempt, whichever comes first.
        match self.connect_backoff_remaining() {
            Some(rem) if self.client.is_none() => wait.min(rem.max(MIN_WAIT)),
            _ => wait,
        }
    }

    /// A card while playing, nothing otherwise — subject to the duration grace and the send floor.
    fn plan(&self) -> Act {
        if !self.enabled {
            return Act::Idle;
        }
        let want_card =
            self.track.is_some() && (self.playing || (self.cfg.show_paused && self.played));
        if want_card {
            if !self.wants_push() {
                return Act::Idle;
            }
            if self.sent.is_some() && self.is_new_card() {
                if let Some(rem) = TRACK_SETTLE.checked_sub(self.track_at.elapsed()) {
                    return Act::Wait(rem.max(MIN_WAIT));
                }
            }
            // A new track whose length mpv hasn't reported yet: hold the first push briefly. Push
            // now and we'd show a bar-less card, then need a second push the moment the length
            // lands — which Discord drops for arriving too soon, stranding the card without its bar.
            if self.duration <= 0.0 && self.is_new_card() {
                if let Some(rem) = DURATION_GRACE.checked_sub(self.track_at.elapsed()) {
                    return Act::Wait(rem.max(MIN_WAIT));
                }
            }
        } else if self.sent.is_none() {
            return Act::Idle; // nothing shown, nothing to take down
        }
        // Trailing edge: too soon to send, so come back when the floor expires — and send whatever
        // is current *then*. Never drop the update; a dropped one is invisible (the socket ACKs it).
        if let Some(rem) = self.floor_remaining() {
            return Act::Wait(rem.max(MIN_WAIT));
        }
        if want_card {
            Act::Push
        } else {
            Act::Clear
        }
    }

    /// Would Discord's card differ from what we last pushed? This is what keeps the ~1s position
    /// ticks from becoming one presence update per second.
    fn wants_push(&self) -> bool {
        let Some(track) = &self.track else { return false };
        let Some(sent) = &self.sent else { return true };
        if self.cfg_dirty {
            return true;
        }
        if sent.video_id != track.video_id {
            return true;
        }
        // Pausing or resuming changes the card itself (the timeline goes away and comes back), so
        // it has to re-push even though the track did not change.
        if sent.playing != self.playing {
            return true;
        }
        // mpv reported the length, or refined it (streams get probed, then corrected) — the bar's
        // end moves. Also the retry path when a first push went out before the length landed.
        if (self.duration - sent.duration).abs() > 1.0 {
            return true;
        }
        // A paused card has no timeline to drift against, and `now_ms()` keeps moving while the
        // frozen position does not — without this the seek check would re-push once per tick.
        if !self.playing {
            return false;
        }
        // A playing card is re-sent so Discord recovers from a silently dropped update; a paused
        // card is not, there is nothing to recover and it would send all night.
        if self.last_send.is_some_and(|t| t.elapsed() >= REFRESH_INTERVAL) {
            return true;
        }
        // Seek detection: our aged position no longer matches the timeline we pushed. Doing it
        // here, off the pushed timestamps, catches every seek — UI or media key —
        // for free, instead of hooking each caller of `player.seek`.
        let drift_ms = (self.estimate() * 1000.0) as i64 - (now_ms() - sent.start_ms);
        drift_ms.abs() > SEEK_DRIFT_MS
    }

    /// No card up, or the one up is for a different track.
    fn is_new_card(&self) -> bool {
        match (&self.sent, &self.track) {
            (Some(sent), Some(track)) => sent.video_id != track.video_id,
            _ => true,
        }
    }

    fn note_frame(&mut self) {
        let now = Instant::now();
        self.sends.push_back(now);
        while let Some(&t) = self.sends.front() {
            if now.duration_since(t) > FRAME_WINDOW {
                self.sends.pop_front();
            } else {
                break;
            }
        }
        self.last_send = Some(now);
    }

    /// Time left on the send floor, or `None` when we're clear to send.
    fn floor_remaining(&self) -> Option<Duration> {
        let floor = SEND_FLOOR.checked_sub(self.last_send?.elapsed());
        let window = if self.sends.len() >= MAX_FRAMES {
            self.sends.front().and_then(|&oldest| FRAME_WINDOW.checked_sub(oldest.elapsed()))
        } else {
            None
        };
        match (floor, window) {
            (Some(f), Some(w)) => Some(f.max(w)),
            (Some(f), None) => Some(f),
            (None, Some(w)) => Some(w),
            (None, None) => None,
        }
    }

    fn push_card(&mut self) {
        // Cloned, not borrowed, so the socket below can be taken out of `self`. Only runs on a real
        // change (`needs_push` gates it), never on a plain position tick.
        let (Some(track), Some(mut client)) = (self.track.clone(), self.client.take()) else {
            return;
        };

        // Timestamps are epoch MILLIseconds (the crate's documented contract — Discord happens to
        // normalize second-scale values, but that's their heuristic, not the API).
        let pos = self.estimate().max(0.0);
        let start_ms = now_ms() - (pos * 1000.0) as i64;
        let end_ms = (self.duration > 0.0).then(|| start_ms + (self.duration * 1000.0) as i64);

        let mut ts = activity::Timestamps::new().start(start_ms);
        if let Some(end) = end_ms {
            ts = ts.end(end);
        }
        let cfg = self.cfg.clone();
        let act_type = match cfg.activity_type.as_str() {
            "playing" => activity::ActivityType::Playing,
            "watching" => activity::ActivityType::Watching,
            "competing" => activity::ActivityType::Competing,
            _ => activity::ActivityType::Listening,
        };
        let mut act = activity::Activity::new().activity_type(act_type);
        if !cfg.app_name.is_empty() {
            act = act.name(field(&cfg.app_name));
        }

        // "Hide details": the whole point is that nothing about the track leaves this machine, so
        // it short-circuits before any of it is attached. What friends see is the bare
        // "Listening to Chorus" line, which is the only slot left to display.
        if cfg.hide_details {
            act = act.status_display_type(activity::StatusDisplayType::Name);
        } else {
            // `details` is the one line Discord will not render a card without, so a slot whose
            // content this track lacks (an album-less single) falls back to the title — and the link
            // follows that fallback, or the line renders as the title and opens nothing.
            let line1 = text_for(&cfg.line1, &track);
            let line1_slot = if line1.is_some() { cfg.line1.as_str() } else { "title" };
            act = act.details(field(&line1.unwrap_or_else(|| track.title.clone())));
            // No bar on a paused card: Discord has no paused state, so the one we sent would keep
            // running and show the track finishing while it sits still.
            if cfg.timestamps && self.playing {
                act = act.timestamps(ts);
            }
            act = act.status_display_type(match cfg.status_line.as_str() {
                "app" => activity::StatusDisplayType::Name,
                "line1" => activity::StatusDisplayType::Details,
                _ => activity::StatusDisplayType::State,
            });
            if cfg.link_line1 {
                if let Some(url) = link_for(line1_slot, &track) {
                    act = act.details_url(url);
                }
            }
            if let Some(line2) = text_for(&cfg.line2, &track) {
                act = act.state(field(&line2));
                if cfg.link_line2 {
                    if let Some(url) = link_for(&cfg.line2, &track) {
                        act = act.state_url(url);
                    }
                }
            }
            // Unlike the Gateway, the IPC client accepts a plain https URL here and proxies it itself —
            // no `external-assets` round-trip. Artwork is best-effort: no thumbnail is just a
            // text-only presence.
            let custom_cover = (!cfg.large_image_url.trim().is_empty())
                .then(|| cfg.large_image_url.trim().to_owned());
            if let Some(url) = custom_cover.or_else(|| track.thumbnail.clone()).filter(|_| cfg.cover) {
                let mut assets = activity::Assets::new().large_image(url);
                if let Some(line3) = text_for(&cfg.line3, &track) {
                    assets = assets.large_text(field(&line3));
                }
                // The artwork stands for the release, so it links the album when there is one and the
                // song otherwise.
                if cfg.link_cover {
                    if let Some(u) = link_for("album", &track).or_else(|| link_for("title", &track))
                    {
                        assets = assets.large_url(u);
                    }
                }
                // Only ever alongside the artwork: `small_image` on its own is not a badge, it becomes
                // the card's image.
                if cfg.badge {
                    let name = if cfg.app_name.is_empty() { "Chorus" } else { &cfg.app_name };
                    assets = assets.small_image(BADGE_URL).small_text(field(name));
                }
                act = act.assets(assets);
            }
            let btns: Vec<activity::Button<'_>> = [
                (cfg.button1.as_str(), cfg.button1_label.as_str(), cfg.button1_url.as_str()),
                (cfg.button2.as_str(), cfg.button2_label.as_str(), cfg.button2_url.as_str()),
            ]
            .into_iter()
            .filter_map(|(k, lbl, u)| button_for(k, lbl, u, &track))
            .collect();
            act = act.buttons(btns);
        }

        // The floor is charged for every frame we put on the wire, accepted or not.
        self.note_frame();
        self.cfg_dirty = false;
        let log_id = if track.local { "<local>" } else { track.video_id.as_str() };
        if client.set_activity(act).is_ok() && check_response(&mut client, "set_activity") {
            // Recorded even if Discord rejected the payload (warn-logged in check_response):
            // retrying an identical rejected frame in a loop helps nobody; the next real change
            // sends a fresh one.
            tracing::info!(
                video_id = %log_id,
                playing = self.playing,
                has_duration = self.duration > 0.0,
                pos_secs = pos,
                "discord presence pushed"
            );
            self.sent = Some(Sent {
                video_id: track.video_id,
                playing: self.playing,
                start_ms,
                duration: self.duration,
            });
            self.client = Some(client);
        } else {
            // Broken socket — Discord quit. Drop it; the reconnect tick picks it back up.
            tracing::warn!(video_id = %log_id, "discord presence push failed");
            self.sent = None;
        }
    }

    /// Take the card down if one is up. No card + no socket is a no-op — never connect just to
    /// clear (a fresh socket shows nothing anyway).
    fn clear_shown(&mut self) {
        if self.sent.take().is_none() {
            return;
        }
        if let Some(mut client) = self.client.take() {
            self.note_frame();
            if client.clear_activity().is_ok() && check_response(&mut client, "clear_activity") {
                tracing::info!("discord presence cleared");
                self.client = Some(client);
            } else {
                tracing::warn!("discord presence clear failed");
            }
        }
    }

    /// Time left before the next connect attempt is allowed, or `None` when we may try now.
    fn connect_backoff_remaining(&self) -> Option<Duration> {
        self.connect_backoff.checked_sub(self.last_connect_try?.elapsed())
    }

    fn ensure_connected(&mut self) -> bool {
        if self.client.is_some() {
            return true;
        }
        if self.connect_backoff_remaining().is_some() {
            return false; // too soon — the loop is already scheduled to wake for this
        }
        self.last_connect_try = Some(Instant::now());
        let mut client = DiscordIpcClient::new(APP_ID);
        match client.connect() {
            Ok(()) => {
                tracing::info!("discord rich presence connected");
                self.client = Some(client);
                self.connect_backoff = CONNECT_RETRY_MIN;
                self.sent = None; // fresh socket shows nothing — re-push everything
                true
            }
            // Not an error: Discord simply isn't running. Ease off, so a machine that never runs
            // Discord isn't probing a nonexistent socket every second forever.
            Err(e) => {
                tracing::debug!(error = %e, backoff = ?self.connect_backoff, "discord not available");
                self.connect_backoff = (self.connect_backoff * 2).min(CONNECT_RETRY_MAX);
                false
            }
        }
    }

    fn disconnect(&mut self) {
        self.clear_shown();
        if let Some(mut client) = self.client.take() {
            let _ = client.close();
        }
        self.sent = None;
        self.last_connect_try = None;
        self.connect_backoff = CONNECT_RETRY_MIN;
    }
}

/// Read the response frame Discord sends for every command. The crate's `set_activity` only
/// *writes* — without this read, rejected payloads look like success (and the dedup then pins the
/// stale card), and unread frames pile up in the socket buffer until the connection wedges.
/// Returns whether the socket is still usable. Blocking, but Discord answers commands promptly;
/// worst case a hung Discord stalls this dedicated thread, nothing else.
fn check_response(client: &mut DiscordIpcClient, what: &str) -> bool {
    match client.recv() {
        Ok((op, resp)) => {
            if op != 1 {
                tracing::warn!(what, op, "discord response opcode is not a normal frame");
            }
            if resp.get("evt").and_then(|v| v.as_str()) == Some("ERROR") {
                let msg =
                    resp.pointer("/data/message").and_then(|v| v.as_str()).unwrap_or("unknown");
                tracing::warn!(what, error = msg, "discord rejected the payload");
            }
            true
        }
        Err(e) => {
            tracing::debug!(what, error = %e, "discord response read failed — dropping socket");
            false
        }
    }
}

/// The text a configured slot (`title`, `artist`, `album`, `artist_album`, `off`) resolves to for
/// this track, or `None` when the track carries nothing for it — an album-less single with the
/// second line set to "Album" simply drops that line rather than showing a blank one.
fn text_for(slot: &str, t: &Track) -> Option<String> {
    let artist = (!t.artists.is_empty()).then(|| t.artists.clone());
    let album = t.album.clone().filter(|a| !a.is_empty());
    match slot {
        "title" => (!t.title.is_empty()).then(|| t.title.clone()),
        "artist" => artist,
        "album" => album,
        "artist_album" => match (artist, album) {
            (Some(a), Some(b)) => Some(format!("{a} — {b}")),
            (a, b) => a.or(b),
        },
        _ => None,
    }
}

/// Where a slot's text should point when the user made it clickable: the link follows the content,
/// so a line showing the album opens the album. `None` for a local file (no page to open, and its
/// id is a path on this machine) or when YouTube didn't link that entity on the row.
fn link_for(slot: &str, t: &Track) -> Option<String> {
    if t.local {
        return None;
    }
    match slot {
        "title" => (!t.video_id.is_empty()).then(|| format!("{SONG_URL}{}", t.video_id)),
        "artist" | "artist_album" => t.artist_id.as_ref().map(|id| format!("{ARTIST_URL}{id}")),
        "album" => t.album_id.as_ref().map(|id| format!("{ALBUM_URL}{id}")),
        _ => None,
    }
}

/// One configured button slot. The labels are deliberately English: they are Discord's content, not
/// the app's chrome, and the settings preview mirrors these same strings so what the user sees in
/// the preview is what their friends read.
fn button_for<'a>(
    kind: &str,
    custom_label: &'a str,
    custom_url: &str,
    t: &Track,
) -> Option<activity::Button<'a>> {
    let (default_label, url) = match kind {
        "listen" => ("Listen on YouTube Music", link_for("title", t)?),
        "album" => ("View album", link_for("album", t)?),
        "artist" => ("View artist", link_for("artist", t)?),
        "app" => ("Get ChorusDeck", REPO_URL.to_owned()),
        "custom" => {
            let u = custom_url.trim();
            if u.is_empty() {
                return None;
            }
            ("Open link", u.to_owned())
        }
        _ => return None,
    };
    let label = if custom_label.trim().is_empty() {
        default_label
    } else {
        custom_label.trim()
    };
    (url.len() <= MAX_BUTTON_URL).then(|| activity::Button::new(label, url))
}

fn now_ms() -> i64 {
    SystemTime::now().duration_since(UNIX_EPOCH).unwrap_or_default().as_millis() as i64
}

/// Clamp a text field to Discord's 2–128 char window: truncate long values on a char boundary,
/// pad sub-2-char ones with braille blanks (renders empty, survives Discord's trimming) — either
/// violation rejects the whole payload.
fn field(s: &str) -> String {
    let mut out: String = match s.char_indices().nth(MAX_FIELD) {
        Some(_) => s.chars().take(MAX_FIELD - 1).chain(['…']).collect(),
        None => s.to_owned(),
    };
    while out.chars().count() < 2 {
        out.push('\u{2800}');
    }
    out
}

/// Ready a thumbnail URL for Discord's card: request a decent resolution (see
/// [`crate::common::cover_url`]) and refuse URLs over Discord's length limit.
fn discord_thumb(url: &str) -> Option<String> {
    let sized = crate::common::cover_url(url);
    (sized.len() <= MAX_ASSET_URL).then_some(sized)
}

#[cfg(test)]
mod tests {
    use super::*;

    /// `spawn` refuses to run without one, so a bad edit here silently disables the whole feature.
    #[test]
    fn app_id_is_a_snowflake() {
        assert!(
            !APP_ID.is_empty() && APP_ID.bytes().all(|b| b.is_ascii_digit()),
            "APP_ID must be a Discord application id (digits only) — got {APP_ID:?}"
        );
    }

    fn track(id: &str) -> Box<Track> {
        Box::new(Track {
            video_id: id.into(),
            title: "t".into(),
            artists: "a".into(),
            artist_id: None,
            album: None,
            album_id: None,
            thumbnail: None,
            local: false,
        })
    }

    fn playing(id: &str, pos: f64) -> Presence {
        let mut p = Presence::new(true, RpcConfig::default());
        p.apply(Msg::Track(track(id)));
        p.apply(Msg::Playing(true));
        p.apply(Msg::Position { pos, at: Instant::now() });
        p
    }

    /// Simulate a card already on screen for the current track, pushed long enough ago that the
    /// send floor is clear.
    fn sent_now(p: &mut Presence, pos_secs: i64) {
        p.sent = Some(Sent {
            video_id: p.track.as_ref().unwrap().video_id.clone(),
            playing: p.playing,
            start_ms: now_ms() - pos_secs * 1000,
            duration: p.duration,
        });
        p.last_send = Some(Instant::now() - Duration::from_secs(5));
        p.cfg_dirty = false;
    }

    #[test]
    fn tempo_adjusted_ticks_stay_on_discords_timeline() {
        let (tx, rx) = channel();
        let discord = DiscordHandle { tx };
        for (speed, duration, position) in
            [(0.5, 480.0, 120.0), (1.0, 240.0, 60.0), (1.25, 192.0, 48.0), (2.0, 120.0, 30.0)]
        {
            let mut p = playing("abc", 0.0);
            discord.set_duration(240.0, speed);
            p.apply(rx.recv().unwrap());
            discord.set_position(60.0, speed);
            p.apply(rx.recv().unwrap());
            assert_eq!(p.duration, duration);
            assert_eq!(p.pos, position);
            sent_now(&mut p, position as i64);
            assert!(!p.wants_push(), "tempo {speed} created a false seek");

            // Advance the source and the shown card by ten listening seconds, without sleeping.
            p.sent.as_mut().unwrap().start_ms -= 10_000;
            discord.set_position(60.0 + 10.0 * speed, speed);
            p.apply(rx.recv().unwrap());
            assert!(!p.wants_push(), "tempo {speed} made Discord drift during playback");
        }
    }

    /// An album learned mid-track (#309) re-pushes the shown card, but only for that track: one
    /// arriving for a track that has since been replaced is dropped.
    #[test]
    fn a_late_album_repushes_only_its_own_track() {
        let mut p = playing("seed", 5.0);
        p.duration = 200.0;
        sent_now(&mut p, 5);
        assert_eq!(p.plan(), Act::Idle);
        p.apply(Msg::Album { video_id: "other".into(), album: "Nope".into() });
        assert_eq!(p.track.as_ref().unwrap().album, None);
        assert_eq!(p.plan(), Act::Idle);
        p.apply(Msg::Album { video_id: "seed".into(), album: "After Hours".into() });
        assert_eq!(p.track.as_ref().unwrap().album.as_deref(), Some("After Hours"));
        assert_eq!(p.plan(), Act::Push);
    }

    /// The reported bug: a gapless advance pushed a card before mpv reported the new track's
    /// length, so it rendered as a bare elapsed counter with no progress bar — and the follow-up
    /// push carrying the length landed too soon after it and was dropped by Discord.
    ///
    /// The fix is to hold the first push of a new track (briefly) until the length lands, so one
    /// push carries both. Here the length arrives a beat later, as it does on a real advance.
    #[test]
    fn a_new_track_waits_for_its_length_then_pushes_once() {
        let mut p = playing("old", 200.0);
        p.duration = 210.0;
        sent_now(&mut p, 200);

        // Gapless advance: the track lands first, its length is still unknown.
        p.apply(Msg::Track(track("new")));
        assert!(
            matches!(p.plan(), Act::Wait(_)),
            "must hold the push while the length is unknown, got {:?}",
            p.plan()
        );
        p.track_at = Instant::now() - TRACK_SETTLE - Duration::from_millis(10);

        // mpv reports the length (state.rs hands it over the moment mpv transitions).
        p.apply(Msg::Duration(185.0));
        assert_eq!(p.plan(), Act::Push, "with the length known, push immediately");

        // That single push carries the bar; nothing further is pending.
        p.sent = Some(Sent {
            video_id: "new".into(),
            playing: true,
            start_ms: now_ms(),
            duration: 185.0,
        });
        p.last_send = Some(Instant::now());
        assert_eq!(p.plan(), Act::Idle, "one push per track change, not two");
    }

    /// If mpv never reports a length, the card must still go out — just without a bar.
    #[test]
    fn the_grace_expires_rather_than_hanging() {
        let mut p = playing("abc", 0.0);
        p.track_at = Instant::now() - DURATION_GRACE - Duration::from_millis(50);
        assert_eq!(p.plan(), Act::Push, "grace expired — push a bar-less card");
    }

    /// A length arriving after a bar-less card went out must still reach Discord.
    #[test]
    fn a_late_length_repushes_the_bar() {
        let mut p = playing("abc", 1.0);
        sent_now(&mut p, 1); // pushed with duration 0
        p.apply(Msg::Duration(185.0));
        assert!(p.wants_push(), "the bar's end appeared — push it");
        assert_eq!(p.plan(), Act::Push);
    }

    /// Two frames must never go out inside the floor — but the second is deferred, never dropped.
    #[test]
    fn the_send_floor_defers_rather_than_discards() {
        let mut p = playing("abc", 1.0);
        p.duration = 185.0;
        sent_now(&mut p, 1);
        p.last_send = Some(Instant::now()); // just sent
        p.apply(Msg::Position { pos: 120.0, at: Instant::now() }); // user scrubs

        match p.plan() {
            Act::Wait(d) => assert!(d <= SEND_FLOOR, "waits out the floor, got {d:?}"),
            other => panic!("expected a deferred push, got {other:?}"),
        }
        // Once the floor clears, the *pending* scrub still goes out.
        p.last_send = Some(Instant::now() - SEND_FLOOR - Duration::from_millis(10));
        assert_eq!(p.plan(), Act::Push, "the deferred update must not be lost");
    }

    /// The headline bug from the previous round: a track change must not inherit the previous
    /// track's position.
    #[test]
    fn track_change_resets_the_timeline() {
        let mut p = playing("old", 187.0);
        sent_now(&mut p, 187);
        p.apply(Msg::Track(track("new")));
        assert!(p.estimate() < 0.5, "new track starts at 0, got {}", p.estimate());
        assert!(p.wants_push(), "track change must push");
    }

    /// The whole point of `wants_push`: 1s position ticks must not become presence updates.
    #[test]
    fn steady_playback_does_not_push() {
        let mut p = playing("abc", 30.0);
        assert!(p.wants_push(), "first track must push");
        sent_now(&mut p, 30);

        p.apply(Msg::Position { pos: 31.0, at: Instant::now() });
        assert!(!p.wants_push(), "a tick on the pushed timeline must not push");
        assert_eq!(p.plan(), Act::Idle);

        p.apply(Msg::Position { pos: 120.0, at: Instant::now() });
        assert!(p.wants_push(), "a scrub must push");
    }

    /// A position that sat in a backlogged queue is aged before use, so the drift check compares
    /// like with like instead of "correcting" the timeline backwards.
    #[test]
    fn aged_positions_are_corrected() {
        let mut p = playing("abc", 0.0);
        sent_now(&mut p, 13);
        // A tick reading 10.0 that took 3s to arrive: the song is really at ~13s now.
        p.apply(Msg::Position { pos: 10.0, at: Instant::now() - Duration::from_secs(3) });
        let est = p.estimate();
        assert!((est - 13.0).abs() < 0.2, "expected ~13, got {est}");
        assert!(!p.wants_push(), "an aged-but-on-timeline tick must not push");
    }

    /// Pause freezes the estimate (folding accrued playtime), and no card is wanted while paused.
    #[test]
    fn pause_freezes_and_hides() {
        let mut p = playing("abc", 10.0);
        p.pos_at = Instant::now() - Duration::from_secs(3); // 3s of playback accrued
        p.apply(Msg::Playing(false));
        let frozen = p.estimate();
        assert!((frozen - 13.0).abs() < 0.2, "expected ~13 frozen, got {frozen}");
        assert!(!p.playing, "paused");
        // sync() clears the card when !playing — needs_push is only consulted while playing.
    }

    /// Pausing takes the card down; the clear is what `plan` asks for, not another push.
    #[test]
    fn pausing_clears_the_card() {
        let mut p = playing("abc", 30.0);
        p.duration = 185.0;
        sent_now(&mut p, 30);
        p.apply(Msg::Playing(false));
        assert_eq!(p.plan(), Act::Clear);
        p.sent = None; // as clear_shown would leave it
        assert_eq!(p.plan(), Act::Idle, "nothing shown, nothing to take down");
    }

    /// A failed connect must not stall the next attempt for the full retry interval — Discord is
    /// often just slower to start than we are.
    #[test]
    fn a_failed_connect_retries_soon_then_backs_off() {
        let mut p = Presence::new(true, RpcConfig::default());
        assert!(p.connect_backoff_remaining().is_none(), "never tried — try now");

        p.last_connect_try = Some(Instant::now()); // as ensure_connected does on failure
        let rem = p.connect_backoff_remaining().expect("throttled straight after a failure");
        assert!(rem <= CONNECT_RETRY_MIN, "first retry within {CONNECT_RETRY_MIN:?}, got {rem:?}");

        p.connect_backoff = CONNECT_RETRY_MAX; // after repeated failures
        p.last_connect_try = Some(Instant::now() - CONNECT_RETRY_MAX);
        assert!(p.connect_backoff_remaining().is_none(), "the backoff still lets retries through");
    }

    fn full_track() -> Track {
        Track {
            video_id: "vid".into(),
            title: "Tell Ur Girlfriend".into(),
            artists: "Lay Bankz".into(),
            artist_id: Some("UCartist".into()),
            album: Some("After 7".into()),
            album_id: Some("MPREalbum".into()),
            thumbnail: None,
            local: false,
        }
    }

    /// The defaults must reproduce the card that shipped before any of this was configurable, so
    /// an existing install that never opens the Discord tab sees nothing it did not ask for. The
    /// badge is the one deliberate addition.
    #[test]
    fn the_default_config_is_the_old_card() {
        let c = RpcConfig::default();
        let t = full_track();
        assert_eq!(text_for(&c.line1, &t).as_deref(), Some("Tell Ur Girlfriend"));
        assert_eq!(text_for(&c.line2, &t).as_deref(), Some("Lay Bankz"));
        assert_eq!(text_for(&c.line3, &t).as_deref(), Some("After 7"));
        assert!(c.timestamps && c.cover);
        assert!(c.badge, "the badge is on by default, and needs the artwork it sits on");
        assert!(!c.show_paused, "paused still clears the card unless asked otherwise");
        assert!(!c.hide_details);
        assert!(!c.link_line1 && !c.link_line2 && !c.link_cover, "links are opt-in");
        assert_eq!(c.status_line, "line2", "status shows the artist, as it always did");
        assert!(button_for(&c.button1, "", "", &t).is_some() && button_for(&c.button2, "", "", &t).is_some());
    }

    /// Links follow the *content* of a slot, so a line switched to the album opens the album.
    #[test]
    fn a_links_target_follows_what_the_line_shows() {
        let t = full_track();
        assert_eq!(link_for("title", &t).unwrap(), format!("{SONG_URL}vid"));
        assert_eq!(link_for("artist", &t).unwrap(), format!("{ARTIST_URL}UCartist"));
        assert_eq!(link_for("artist_album", &t).unwrap(), format!("{ARTIST_URL}UCartist"));
        assert_eq!(link_for("album", &t).unwrap(), format!("{ALBUM_URL}MPREalbum"));
        assert_eq!(link_for("off", &t), None);
    }

    /// A local file's "video id" is a path on this machine. No configuration may put it on the
    /// user's public profile, as a link or as a button.
    #[test]
    fn a_local_file_is_never_linked() {
        let t = Track { local: true, video_id: "/home/me/Music/x.flac".into(), ..full_track() };
        for slot in ["title", "artist", "album", "artist_album"] {
            assert_eq!(link_for(slot, &t), None, "{slot} must not link a local file");
        }
        for kind in ["listen", "album", "artist"] {
            assert!(button_for(kind, "", "", &t).is_none(), "{kind} must not link a local file");
        }
        assert!(button_for("app", "", "", &t).is_some(), "the repo button is always safe");
    }

    /// A slot the track has nothing for drops out rather than rendering blank — and `details`,
    /// which Discord will not draw a card without, falls back to the title.
    #[test]
    fn missing_metadata_drops_the_slot() {
        let t = Track { album: None, album_id: None, ..full_track() };
        assert_eq!(text_for("album", &t), None);
        assert_eq!(link_for("album", &t), None);
        assert_eq!(text_for("artist_album", &t).as_deref(), Some("Lay Bankz"));
        assert!(button_for("album", "", "", &t).is_none(), "no album, no album button");
    }

    /// "Show when paused" must not resurrect the queue restored at launch: that arrives paused for
    /// a track nobody pressed play on, and a card for it is the frozen "Listening to…" the whole
    /// paused-clears rule exists to avoid.
    #[test]
    fn show_when_paused_waits_for_real_playback() {
        let cfg = RpcConfig { show_paused: true, ..Default::default() };
        let mut p = Presence::new(true, cfg);
        // Launch: the queue is restored, position ticks in, nothing has played.
        p.apply(Msg::Track(track("abc")));
        p.apply(Msg::Position { pos: 42.0, at: Instant::now() });
        assert_eq!(p.plan(), Act::Idle, "a queue nobody started must not post a card");

        // The user presses play, then pauses. (The length has to be in, or the card would be
        // waiting out the duration grace rather than deciding anything about the pause.)
        p.apply(Msg::Playing(true));
        p.apply(Msg::Duration(185.0));
        assert_eq!(p.plan(), Act::Push);
        sent_now(&mut p, 0);
        p.apply(Msg::Playing(false));
        assert_eq!(p.plan(), Act::Push, "a real pause keeps the card, re-pushed without its bar");
    }

    /// With the setting off, pausing still takes the card down — the shipped behavior.
    #[test]
    fn pausing_still_clears_by_default() {
        let mut p = playing("abc", 30.0);
        sent_now(&mut p, 30);
        p.apply(Msg::Playing(false));
        assert_eq!(p.plan(), Act::Clear);
    }

    /// A paused card carries no timeline, so the seek check has nothing to compare against —
    /// `now_ms()` keeps moving while the frozen position does not, and without the guard every
    /// idle tick would look like a seek and re-push.
    #[test]
    fn a_paused_card_does_not_drift_into_a_push() {
        let cfg = RpcConfig { show_paused: true, ..Default::default() };
        let mut p = Presence::new(true, cfg);
        p.apply(Msg::Track(track("abc")));
        p.apply(Msg::Playing(true));
        p.apply(Msg::Position { pos: 30.0, at: Instant::now() });
        p.apply(Msg::Playing(false));
        // The card as it went out while paused, pushed a good while ago.
        p.sent = Some(Sent {
            video_id: "abc".into(),
            playing: false,
            start_ms: now_ms() - 600_000,
            duration: 185.0,
        });
        p.duration = 185.0;
        p.last_send = Some(Instant::now() - Duration::from_secs(5));
        assert!(!p.wants_push(), "ten minutes paused is not ten minutes of seeking");
        assert_eq!(p.plan(), Act::Idle);

        p.apply(Msg::Playing(true));
        assert!(p.wants_push(), "resuming must re-push: the bar has to come back");
    }

    /// Changing the layout has to re-render the card that is already up; `wants_push` only ever
    /// compares the track, so the config message is what forces it.
    #[test]
    fn a_config_change_repushes_the_current_card() {
        let mut p = playing("abc", 30.0);
        p.duration = 185.0;
        sent_now(&mut p, 30);
        assert!(!p.wants_push(), "nothing pending before the change");

        let cfg = RpcConfig { line2: "album".into(), ..Default::default() };
        p.apply(Msg::Config(Box::new(cfg.clone())));
        assert_eq!(p.plan(), Act::Push, "the new layout must reach Discord now");

        sent_now(&mut p, 30); // as push_card would leave it
        p.apply(Msg::Config(Box::new(cfg)));
        assert!(!p.wants_push(), "re-saving the same config is not a change");
    }

    /// Turning "show while paused" off while a paused card is up has to take that card down.
    /// The layout change used to forget what was on screen, which left `plan()` with nothing to
    /// clear and the stale card sitting on the profile until the next song.
    #[test]
    fn dropping_show_paused_while_paused_clears_the_card() {
        let mut p = playing("abc", 30.0);
        p.duration = 185.0;
        p.apply(Msg::Config(Box::new(RpcConfig { show_paused: true, ..Default::default() })));
        p.apply(Msg::Playing(false));
        sent_now(&mut p, 30);
        assert_eq!(p.plan(), Act::Idle, "the paused card is up and current");

        p.apply(Msg::Config(Box::default()));
        assert_eq!(p.plan(), Act::Clear);
    }

    #[test]
    fn field_clamps_to_discords_window() {
        assert_eq!(field("héllo"), "héllo");
        let long = "é".repeat(200);
        assert!(field(&long).chars().count() <= MAX_FIELD);
        assert_eq!(field("V").chars().count(), 2, "1-char fields are padded, not rejected");
    }

    #[test]
    fn thumbnails_are_upscaled_and_bounded() {
        assert_eq!(
            discord_thumb("https://lh3.googleusercontent.com/x=w60-h60-l90-rj").as_deref(),
            Some("https://lh3.googleusercontent.com/x=w512-h512-l90-rj")
        );
        assert_eq!(
            discord_thumb("https://yt3.ggpht.com/y=s176").as_deref(),
            Some("https://yt3.ggpht.com/y=s512")
        );
        let ytimg = "https://i.ytimg.com/vi/abc/maxresdefault.jpg";
        assert_eq!(
            discord_thumb(ytimg).as_deref(),
            Some(ytimg),
            "path-variant thumbs pass through"
        );
        let long = format!("https://example.com/{}", "a".repeat(300));
        assert_eq!(discord_thumb(&long), None, "over-long URLs are dropped, not sent");
    }

    #[test]
    fn window_full_returns_wait() {
        let mut p = playing("abc", 10.0);
        sent_now(&mut p, 10);
        let now = Instant::now();
        p.last_send = Some(now - Duration::from_secs(2));
        p.sends.clear();
        // Discord's documented limit is 5 updates per 20s; fill exactly that many, not MAX_FRAMES,
        // so changing the constant makes this test fail.
        for _ in 0..5 {
            p.sends.push_back(now - Duration::from_secs(5));
        }
        p.apply(Msg::Position { pos: 20.0, at: now });
        let expected_wait = FRAME_WINDOW - Duration::from_secs(5);
        match p.plan() {
            Act::Wait(d) => {
                assert!(
                    d >= expected_wait - Duration::from_secs(1)
                        && d <= expected_wait + Duration::from_secs(1),
                    "expected wait within 1s of {expected_wait:?}, got {d:?}"
                );
            }
            other => panic!("expected Act::Wait, got {other:?}"),
        }
        p.sends.pop_back();
        assert_eq!(p.plan(), Act::Push, "four frames in the window leave room for one more");
    }

    #[test]
    fn quick_track_changes_with_card_up_waits() {
        let mut p = playing("old", 10.0);
        sent_now(&mut p, 10);
        for i in 0..5 {
            p.apply(Msg::Track(track(&format!("new_{i}"))));
        }
        p.apply(Msg::Duration(185.0));
        match p.plan() {
            Act::Wait(d) => {
                assert!(
                    d <= TRACK_SETTLE && d > Duration::ZERO,
                    "expected 0 < d <= {TRACK_SETTLE:?}, got {d:?}"
                );
            }
            other => panic!("expected Act::Wait, got {other:?}"),
        }
    }

    #[test]
    fn card_sent_50s_ago_triggers_push() {
        let mut p = playing("abc", 10.0);
        p.duration = 185.0;
        sent_now(&mut p, 10);
        p.last_send = Some(Instant::now() - Duration::from_secs(50));
        assert_eq!(p.plan(), Act::Push);
    }

    #[test]
    fn card_sent_5s_ago_and_on_timeline_never_pushes() {
        let mut p = playing("abc", 10.0);
        p.duration = 185.0;
        sent_now(&mut p, 10);
        p.last_send = Some(Instant::now() - Duration::from_secs(5));
        p.apply(Msg::Position { pos: 10.0, at: Instant::now() });
        assert!(!p.wants_push());
        assert_eq!(p.plan(), Act::Idle);
    }

    #[test]
    fn a_paused_card_does_not_refresh_after_50s() {
        let cfg = RpcConfig { show_paused: true, ..Default::default() };
        let mut p = Presence::new(true, cfg);
        p.apply(Msg::Track(track("abc")));
        p.apply(Msg::Playing(true));
        p.apply(Msg::Position { pos: 30.0, at: Instant::now() });
        p.apply(Msg::Playing(false));
        p.sent = Some(Sent {
            video_id: "abc".into(),
            playing: false,
            start_ms: now_ms() - 600_000,
            duration: 185.0,
        });
        p.duration = 185.0;
        p.last_send = Some(Instant::now() - Duration::from_secs(50));
        assert!(!p.wants_push());
        assert_eq!(p.plan(), Act::Idle);
    }
}
