use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, AtomicI64, AtomicU64, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::Duration;

use libmpv2::events::{Event, EventContext, PropertyData};
use libmpv2::mpv_node::MpvNode;
use libmpv2::{Format, Mpv};
use tokio::sync::mpsc::{unbounded_channel, UnboundedReceiver, UnboundedSender};

mod video;
pub use video::{GlDisplay, Thumbnail, VideoRenderer};

mod decode;
pub use decode::decode_to_wav;

#[derive(Debug, thiserror::Error)]
pub enum Error {
    #[error("mpv: {0}")]
    Mpv(#[from] libmpv2::Error),
    #[error("Tempo and pitch adjustment aren't available in this build")]
    NoPitchFilter,
    #[error("Reverb isn't available: {0}")]
    Reverb(String),
    #[error("Invalid playback effect values")]
    InvalidParams,
}

#[derive(Debug, Clone)]
pub enum PlayerEvent {
    Position(f64),
    Duration(f64),
    Playing(bool),
    Paused(bool),
    TrackEnded,
    Looped,
    TrackFailed(String),
    AudioDeviceLost,
    LookaheadFailed(String),
    VideoFailed(String),
    Error(String),
}

const EOF: i32 = 0;

fn friendly_error(e: &libmpv2::Error) -> String {
    use libmpv2::mpv_error;
    match e {
        libmpv2::Error::Loadfile { error } => friendly_error(error),
        libmpv2::Error::Raw(code) => match *code {
            mpv_error::LoadingFailed => {
                "Couldn't load this track. The stream link was refused.".to_owned()
            }
            mpv_error::NothingToPlay => "This stream contains no playable audio".to_owned(),
            mpv_error::UnknownFormat => "Unrecognized audio format".to_owned(),
            mpv_error::AoInitFailed => "Couldn't start audio output".to_owned(),
            other => format!("Playback failed (mpv error {other})"),
        },
        other => format!("Playback failed ({other})"),
    }
}

fn is_ao_init_failed(e: &libmpv2::Error) -> bool {
    use libmpv2::mpv_error;
    match e {
        libmpv2::Error::Loadfile { error } => is_ao_init_failed(error),
        libmpv2::Error::Raw(code) => *code == mpv_error::AoInitFailed,
        _ => false,
    }
}

pub struct Player {
    decks: Arc<Decks>,
    events: Option<UnboundedReceiver<PlayerEvent>>,
}

#[derive(Clone, Copy)]
struct AudioFilters {
    gain: [Option<f64>; 2],
    speed: f64,
    semitones: i32,
    reverb: Reverb,
    skip_silence: bool,
    eq_enabled: bool,
    eq_preamp_db: f64,
    eq_bands: [f64; 10],
}

#[derive(Debug, Clone, Copy, PartialEq, serde::Serialize, serde::Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Reverb {
    pub enabled: bool,
    pub preset: u8,
    pub dry: u8,
    pub wet: u8,
    pub decay: f64,
    pub pre_delay: u16,
    pub damping: u16,
    pub reflections: u8,
}

impl Default for Reverb {
    fn default() -> Self {
        Self {
            enabled: false,
            preset: 3,
            dry: 100,
            wet: 25,
            decay: 1.1,
            pre_delay: 0,
            damping: 8000,
            reflections: 100,
        }
    }
}

const REVERB_DECAYS: [f64; 6] = [0.4, 0.7, 1.1, 1.8, 3.2, 1.8];

const REVERB_PRESETS: [(&str, &[u8]); 6] = [
    ("small-room", include_bytes!("../assets/small-room.wav")),
    ("medium-room", include_bytes!("../assets/medium-room.wav")),
    ("large-room", include_bytes!("../assets/large-room.wav")),
    ("medium-hall", include_bytes!("../assets/medium-hall.wav")),
    ("large-hall", include_bytes!("../assets/large-hall.wav")),
    ("plate", include_bytes!("../assets/plate.wav")),
];


struct Decks {
    af: Mutex<AudioFilters>,
    speed_bits: AtomicU64,
    a: Arc<Mpv>,
    b: OnceLock<Arc<Mpv>>,
    active: AtomicUsize,
    crossfade_ms: AtomicU64,
    volume: AtomicI64,
    preloaded: AtomicBool,
    preload_gen: AtomicU64,
    preload_armed: AtomicU64,
    fading: AtomicBool,
    fade_gen: AtomicU64,
    pending: Mutex<Option<String>>,
    loop_file: AtomicBool,
    live_url: Mutex<Option<String>>,
    cache_dir: String,
    afir_normalization: OnceLock<&'static str>,
    tx: UnboundedSender<PlayerEvent>,
    videos: Mutex<video::Videos>,
    video_visible: AtomicBool,
    on_new_deck: OnceLock<Box<dyn Fn() + Send + Sync>>,
    wid: AtomicI64,
}

impl Decks {
    fn mpv(&self, deck: usize) -> Option<&Arc<Mpv>> {
        if deck == 0 {
            Some(&self.a)
        } else {
            self.b.get()
        }
    }

    fn active_mpv(&self) -> &Arc<Mpv> {
        self.mpv(self.active.load(Ordering::SeqCst)).unwrap_or(&self.a)
    }

    fn idle_deck(&self) -> usize {
        1 - self.active.load(Ordering::SeqCst)
    }

    fn crossfade_secs(&self) -> f64 {
        self.crossfade_ms.load(Ordering::Relaxed) as f64 / 1000.0
    }

    fn speed(&self) -> f64 {
        f64::from_bits(self.speed_bits.load(Ordering::Relaxed))
    }
}

fn new_mpv(cache_dir: &str) -> Result<Mpv, Error> {
    let mpv = Mpv::new()?;
    mpv.set_property("vid", "no")?;
    for (key, value) in [
        ("vo", "libmpv"),
        ("hwdec", "auto-safe"),
        ("video-timing-offset", "0"),
        ("osd-level", "0"),
        ("osd-bar", "no"),
    ] {
        if let Err(e) = mpv.set_property(key, value) {
            tracing::warn!(key, error = %e, "mpv refused a video option");
        }
    }

    mpv.set_property("ytdl", "no")?;
    mpv.set_property("audio-client-name", "Chorus")?;
    mpv.set_property("title", "Chorus")?;
    mpv.set_property("gapless-audio", "yes")?;
    mpv.set_property("demuxer", "lavf")?;
    mpv.set_property("hls-bitrate", "min")?;
    mpv.set_property("prefetch-playlist", "yes")?;
    mpv.set_property("cache", "yes")?;
    mpv.set_property("cache-on-disk", "yes")?;
    mpv.set_property("demuxer-cache-dir", cache_dir)?;
    mpv.set_property("demuxer-max-bytes", 64 * 1024 * 1024_i64)?;
    mpv.set_property("demuxer-max-back-bytes", 64 * 1024 * 1024_i64)?;
    mpv.set_property("cache-pause-wait", 0.3)?;
    mpv.set_property("stream-lavf-o", LAVF_FILE_OPTS)?;
    request_mpv_log(&mpv);
    Ok(mpv)
}

const LAVF_FILE_OPTS: &str = "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_delay_max=2,reconnect_max_retries=6,reconnect_delay_total_max=30,short_seek_size=1";
const LAVF_LIVE_OPTS: &str = "";
const LAVF_LIVE_DEMUX_OPTS: &str = "http_persistent=0";

fn spawn_deck_events(mpv: &Arc<Mpv>, deck: usize, decks: Arc<Decks>) -> Result<(), Error> {
    let ev = EventContext::new(mpv.ctx);
    ev.disable_deprecated_events().ok();
    ev.observe_property("time-pos", Format::Double, 0)?;
    ev.observe_property("duration", Format::Double, 1)?;
    ev.observe_property("pause", Format::Flag, 2)?;
    ev.observe_property("idle-active", Format::Flag, 3)?;
    ev.observe_property("path", Format::String, 4)?;
    std::thread::Builder::new()
        .name(format!("mpv-events-{deck}"))
        .spawn(move || event_loop(ev, deck, decks))
        .expect("spawn mpv event thread");
    Ok(())
}

impl Player {
    pub fn new(cache_dir: &str) -> Result<Self, Error> {
        unsafe {
            libc::setlocale(libc::LC_NUMERIC, c"C".as_ptr());
        }
        let a = Arc::new(new_mpv(cache_dir)?);
        let (tx, rx) = unbounded_channel();
        let decks = Arc::new(Decks {
            af: Mutex::new(AudioFilters {
                gain: [None; 2],
                speed: 1.0,
                semitones: 0,
                reverb: Reverb::default(),
                skip_silence: false,
                eq_enabled: false,
                eq_preamp_db: 0.0,
                eq_bands: [0.0; 10],
            }),
            speed_bits: AtomicU64::new(1.0_f64.to_bits()),
            a: a.clone(),
            b: OnceLock::new(),
            active: AtomicUsize::new(0),
            crossfade_ms: AtomicU64::new(0),
            volume: AtomicI64::new(100),
            preloaded: AtomicBool::new(false),
            preload_gen: AtomicU64::new(0),
            preload_armed: AtomicU64::new(0),
            fading: AtomicBool::new(false),
            fade_gen: AtomicU64::new(0),
            pending: Mutex::new(None),
            loop_file: AtomicBool::new(false),
            live_url: Mutex::new(None),
            cache_dir: cache_dir.to_owned(),
            afir_normalization: OnceLock::new(),
            tx,
            videos: Mutex::new(video::Videos::default()),
            video_visible: AtomicBool::new(false),
            on_new_deck: OnceLock::new(),
            wid: AtomicI64::new(0),
        });
        spawn_deck_events(&a, 0, decks.clone())?;
        Ok(Player { decks, events: Some(rx) })
    }

    fn mpv(&self) -> &Arc<Mpv> {
        self.decks.active_mpv()
    }

    fn idle_mpv(&self) -> Result<Arc<Mpv>, Error> {
        let deck = self.decks.idle_deck();
        if let Some(m) = self.decks.mpv(deck) {
            return Ok(m.clone());
        }
        let m = Arc::new(new_mpv(&self.decks.cache_dir)?);
        let wid = self.decks.wid.load(Ordering::SeqCst);
        if wid != 0 {
            if let Err(e) = video::embed(&m, wid) {
                tracing::warn!(error = %e, "video: the crossfade deck refused the video window");
            }
        }
        spawn_deck_events(&m, deck, self.decks.clone())?;
        let _ = self.decks.b.set(m);
        if let Some(wake) = self.decks.on_new_deck.get() {
            wake();
        }
        Ok(self.decks.b.get().expect("deck b just set").clone())
    }

    pub fn take_events(&mut self) -> Option<UnboundedReceiver<PlayerEvent>> {
        self.events.take()
    }

    pub fn load(
        &self,
        url: &str,
        headers: &HashMap<String, String>,
        gain_db: Option<f64>,
        start: Option<f64>,
        live: bool,
    ) -> Result<(), Error> {
        self.load_with(url, headers, gain_db, start, live, &[])
    }

    pub fn load_wav_stream(
        &self,
        url: &str,
        gain_db: Option<f64>,
        start: Option<f64>,
    ) -> Result<(), Error> {
        let opts = ["demuxer-lavf-probe-info=no", "demuxer-seekable-cache=no"];
        self.load_with(url, &HashMap::new(), gain_db, start, false, &opts)
    }

    fn load_with(
        &self,
        url: &str,
        headers: &HashMap<String, String>,
        gain_db: Option<f64>,
        start: Option<f64>,
        live: bool,
        file_opts: &[&str],
    ) -> Result<(), Error> {
        self.drop_preload(true);
        if self.mpv().get_property::<bool>("pause").unwrap_or(false) {
            self.mpv().command("stop", &[])?;
            for _ in 0..50 {
                if self.mpv().get_property::<String>("path").is_err() {
                    break;
                }
                std::thread::sleep(Duration::from_millis(1));
            }
        }
        self.apply_headers(headers)?;
        self.set_gain(gain_db)?;
        self.mpv()
            .set_property("stream-lavf-o", if live { LAVF_LIVE_OPTS } else { LAVF_FILE_OPTS })?;
        self.mpv().set_property("demuxer-lavf-o", if live { LAVF_LIVE_DEMUX_OPTS } else { "" })?;
        *self.decks.live_url.lock().unwrap() = live.then(|| url.to_owned());
        let start = start.filter(|_| !live);
        let args = loadfile_args(url, start, file_opts, loadfile_has_index(self.mpv()));
        let refs: Vec<&str> = args.iter().map(String::as_str).collect();
        self.mpv().command("loadfile", &refs)?;
        Ok(())
    }

    pub fn enqueue(&self, url: &str) -> Result<(), Error> {
        if self.decks.crossfade_ms.load(Ordering::Relaxed) == 0 {
            self.mpv().command("loadfile", &[&quoted(url), "append"])?;
            return Ok(());
        }

        {
            let mut pending = self.decks.pending.lock().unwrap();
            if self.decks.fading.load(Ordering::Acquire) {
                *pending = Some(url.to_owned());
                return Ok(());
            }
        }
        let idle = self.idle_mpv()?;
        preload(&self.decks, &idle, url)
    }

    pub fn set_crossfade(&self, secs: Option<f64>) {
        let ms = secs
            .filter(|s| s.is_finite() && *s >= 1.0)
            .map_or(0, |s| (s.min(10.0) * 1000.0) as u64);
        self.decks.crossfade_ms.store(ms, Ordering::Relaxed);
        if ms == 0 {
            self.drop_preload(false);
        }
    }
    fn drop_preload(&self, cut_fade: bool) {
        *self.decks.pending.lock().unwrap() = None;
        self.decks.preload_gen.fetch_add(1, Ordering::SeqCst);
        if cut_fade {
            self.cancel_fade();
        }
        if self.decks.preloaded.swap(false, Ordering::AcqRel) {
            if let Some(m) = self.decks.mpv(self.decks.idle_deck()) {
                let _ = m.command("stop", &[]);
            }
        }
    }

    fn cancel_fade(&self) {
        if !self.decks.fading.load(Ordering::Acquire) {
            return;
        }
        self.decks.fade_gen.fetch_add(1, Ordering::SeqCst);
        if let Some(m) = self.decks.mpv(self.decks.idle_deck()) {
            let _ = m.set_property("pause", true);
        }
    }

    pub fn clear_playlist(&self) -> Result<(), Error> {
        self.mpv().command("playlist-clear", &[])?;
        self.drop_preload(false);
        Ok(())
    }

    pub fn stop(&self) -> Result<(), Error> {
        self.drop_preload(true);
        self.mpv().command("stop", &[])?;
        let _ = self.mpv().command("playlist-clear", &[]);
        Ok(())
    }

    pub fn is_idle(&self) -> bool {
        self.mpv().get_property::<bool>("idle-active").unwrap_or(true)
    }

    pub fn is_paused(&self) -> bool {
        self.mpv().get_property::<bool>("pause").unwrap_or(false)
    }

    pub fn play(&self) -> Result<(), Error> {
        self.mpv().set_property("pause", false)?;
        Ok(())
    }

    pub fn pause(&self) -> Result<(), Error> {
        self.cancel_fade();
        self.mpv().set_property("pause", true)?;
        Ok(())
    }

    pub fn toggle(&self) -> Result<(), Error> {
        self.cancel_fade();
        self.mpv().command("cycle", &["pause"])?;
        Ok(())
    }

    pub fn set_loop_file(&self, on: bool) -> Result<(), Error> {
        self.decks.loop_file.store(on, Ordering::Relaxed);
        self.mpv().set_property("loop-file", if on { "inf" } else { "no" })?;
        Ok(())
    }

    fn on_air(&self) -> bool {
        let live = self.decks.live_url.lock().unwrap();
        live.is_some() && self.mpv().get_property::<String>("path").ok() == *live
    }

    pub fn seek(&self, position_secs: f64) -> Result<(), Error> {
        if self.on_air() {
            return Ok(());
        }

        self.cancel_fade();
        let cached_to = self.mpv().get_property::<f64>("demuxer-cache-time").ok();
        let past_cache_end = cached_to.map_or(true, |c| position_secs > c);
        tracing::info!(to = position_secs, cached_to, past_cache_end, "seek");
        self.mpv().command("seek", &[&position_secs.to_string(), "absolute"])?;
        Ok(())
    }

    pub fn set_volume(&self, volume: i64) -> Result<(), Error> {
        self.mpv().set_property("volume", perceptual_to_mpv(volume))?;
        self.decks.volume.store(volume, Ordering::Relaxed);
        Ok(())
    }

    pub fn volume(&self) -> i64 {
        self.decks.volume.load(Ordering::Relaxed)
    }

    pub fn set_http_proxy(&self, proxy: Option<&str>) -> Result<(), Error> {
        let p = proxy.unwrap_or("").trim();
        let usable = p.is_empty() || p.starts_with("http://");
        if !usable {
            let scheme = p.split_once("://").map_or("(none)", |(s, _)| s);
            tracing::warn!(scheme, "mpv only speaks http:// proxies, audio will stream direct");
            return Ok(());
        }
        self.mpv().set_property("http-proxy", p)?;
        Ok(())
    }

    fn apply_headers(&self, headers: &HashMap<String, String>) -> Result<(), Error> {
        if let Some(ua) = headers.get("User-Agent").or_else(|| headers.get("user-agent")) {
            self.mpv().set_property("user-agent", ua.as_str())?;
        }
        let fields: String = headers
            .iter()
            .filter(|(k, _)| !k.eq_ignore_ascii_case("user-agent"))
            .map(|(k, v)| format!("{k}: {v}"))
            .collect::<Vec<_>>()
            .join(",");
        self.mpv().set_property("http-header-fields", fields.as_str())?;
        Ok(())
    }

    pub fn set_gain(&self, gain_db: Option<f64>) -> Result<(), Error> {
        let mut af = self.decks.af.lock().unwrap();
        let deck = self.decks.active.load(Ordering::SeqCst);
        let previous = af.gain[deck];
        af.gain[deck] = gain_db;
        if let Err(e) = apply_filters(&self.decks, deck, &af) {
            af.gain[deck] = previous;
            return Err(e);
        }
        Ok(())
    }

    pub fn set_skip_silence(&self, on: bool) -> Result<(), Error> {
        let mut af = self.decks.af.lock().unwrap();
        let deck = self.decks.active.load(Ordering::SeqCst);
        let previous = af.skip_silence;
        af.skip_silence = on;
        if let Err(e) = apply_filters(&self.decks, deck, &af) {
            af.skip_silence = previous;
            return Err(e);
        }
        Ok(())
    }

    pub fn set_eq(&self, enabled: bool, preamp_db: f64, bands: [f64; 10]) -> Result<(), Error> {
        let mut af = self.decks.af.lock().unwrap();
        let prev = *af;
        af.eq_enabled = enabled;
        af.eq_preamp_db = preamp_db.clamp(-18.0, 12.0);
        af.eq_bands = bands;
        // Apply to both decks so gapless/preloaded tracks keep identical EQ.
        for deck in 0..2 {
            if let Err(e) = apply_filters(&self.decks, deck, &af) {
                *af = prev;
                for rollback in 0..2 {
                    let _ = apply_filters(&self.decks, rollback, &prev);
                }
                return Err(e);
            }
        }
        Ok(())
    }

    pub fn set_speed(&self, speed: f64) -> Result<(), Error> {
        let af = *self.decks.af.lock().unwrap();
        self.set_playback_params(speed, af.semitones, af.reverb)
    }

    pub fn set_pitch(&self, semitones: i32) -> Result<(), Error> {
        let af = *self.decks.af.lock().unwrap();
        self.set_playback_params(af.speed, semitones, af.reverb)
    }

    pub fn set_playback_params(
        &self,
        speed: f64,
        semitones: i32,
        reverb: Reverb,
    ) -> Result<(), Error> {
        if !speed.is_finite()
            || !(0.5..=2.0).contains(&speed)
            || !(-12..=12).contains(&semitones)
            || !(1..=6).contains(&reverb.preset)
            || reverb.dry > 100
            || reverb.wet > 100
            || reverb.reflections > 100
            || !reverb.decay.is_finite()
            || !(0.1..=10.0).contains(&reverb.decay)
            || reverb.pre_delay > 200
            || !(500..=20000).contains(&reverb.damping)
        {
            return Err(Error::InvalidParams);
        }
        let mut af = self.decks.af.lock().unwrap();
        if reverb.enabled && reverb.wet != 0 {
            ensure_reverb_asset(&self.decks, reverb.preset)?;
        }
        let previous = *af;
        let wanted = AudioFilters { speed, semitones, reverb, ..previous };
        for deck in 0..2 {
            let result = if previous.semitones == semitones
                && previous.reverb == reverb
                && (semitones != 0 || (previous.speed == 1.0) == (speed == 1.0))
                && (!reverb.enabled || reverb.wet == 0 || previous.speed == speed)
            {
                self.decks
                    .mpv(deck)
                    .map_or(Ok(()), |m| m.set_property("speed", speed).map_err(Error::from))
            } else {
                apply_filters(&self.decks, deck, &wanted)
            };
            if let Err(e) = result {
                for rollback in 0..2 {
                    let _ = apply_filters(&self.decks, rollback, &previous);
                }
                return Err(e);
            }
        }
        *af = wanted;
        self.decks.speed_bits.store(speed.to_bits(), Ordering::Relaxed);
        Ok(())
    }

    pub fn speed(&self) -> f64 {
        self.decks.speed()
    }

    pub fn clock(&self) -> Option<f64> {
        let mpv = self.mpv();
        mpv.get_property::<f64>("audio-pts").or_else(|_| mpv.get_property::<f64>("time-pos")).ok()
    }

    pub fn duration(&self) -> Option<f64> {
        self.mpv().get_property::<f64>("duration").ok().filter(|&d| d.is_finite() && d > 0.0)
    }

    pub fn playback_params(&self) -> (f64, i32, Reverb) {
        let af = self.decks.af.lock().unwrap();
        (af.speed, af.semitones, af.reverb)
    }
}

fn reverb_path(decks: &Decks, preset: u8) -> std::path::PathBuf {
    let name = REVERB_PRESETS[preset as usize - 1].0;
    std::path::Path::new(&decks.cache_dir).join("effects").join(format!("reverb-{name}-v1.wav"))
}

fn ensure_reverb_asset(decks: &Decks, preset: u8) -> Result<std::path::PathBuf, Error> {
    let path = reverb_path(decks, preset);
    let bytes = REVERB_PRESETS[preset as usize - 1].1;
    if !std::fs::metadata(&path).is_ok_and(|m| m.is_file() && m.len() >= bytes.len() as u64) {
        let error = |e: std::io::Error| Error::Reverb(e.to_string());
        std::fs::create_dir_all(path.parent().unwrap()).map_err(error)?;
        let temporary = path.with_extension("wav.tmp");
        std::fs::write(&temporary, bytes).map_err(error)?;
        std::fs::rename(&temporary, &path).map_err(error)?;
    }
    Ok(path)
}

fn apply_filters(decks: &Decks, deck: usize, af: &AudioFilters) -> Result<(), Error> {
    let Some(mpv) = decks.mpv(deck) else { return Ok(()) };
    let mut chain = af_chain(af.gain[deck], 0, 1.0);
    if af.skip_silence {
        if !chain.is_empty() {
            chain.push(',');
        }
        chain.push_str(
            "lavfi=[silenceremove=start_periods=1:stop_periods=-1:stop_threshold=-50dB:detection=peak]",
        );
    }
    if af.eq_enabled {
        const FREQS: [u32; 10] = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
        let mut parts: Vec<String> = Vec::new();
        if af.eq_preamp_db.abs() >= 0.05 {
            parts.push(format!("volume={:.1}dB", af.eq_preamp_db.clamp(-18.0, 12.0)));
        }
        for (f, g) in FREQS.iter().zip(af.eq_bands.iter()) {
            if g.abs() >= 0.05 {
                let clamped = g.clamp(-12.0, 12.0);
                parts.push(format!("equalizer=f={f}:t=q:w=1.414:g={clamped:.1}"));
            }
        }
        if !parts.is_empty() {
            // Soft safety limiter prevents harsh clipping on summed boosts.
            parts.push("alimiter=limit=0.98:level=disabled:latency=1".to_string());
            if !chain.is_empty() {
                chain.push(',');
            }
            chain.push_str(&format!("lavfi=[{}]", parts.join(",")));
        }
    }
    if af.reverb.enabled {
        if !chain.is_empty() {
            chain.push(',');
        }
        if af.reverb.wet == 0 {
            let graph = format!(
                "volume={},alimiter=limit=1:level=disabled:latency=1",
                f64::from(af.reverb.dry) / 100.0
            );
            chain.push_str(&format!("@reverb:lavfi=graph=%{}%{graph}:o=%9%threads=1", graph.len()));
        } else {
            let path = ensure_reverb_asset(decks, af.reverb.preset)?;
            let normalization = if let Some(option) = decks.afir_normalization.get() {
                *option
            } else {
                let option = choose_afir_normalization(|option| {
                    let graph = format!(
                        "[in]asplit[signal][ir];[ir]atrim=end_sample=1[impulse];\
                         [signal][impulse]afir={option}[out]"
                    );
                    validate_lavfi(&format!("lavfi=graph=%{}%{graph}", graph.len()))
                })
                .map_err(|e| Error::Reverb(e.to_string()))?;
                let _ = decks.afir_normalization.set(option);
                option
            };
            chain.push_str(&reverb_filter(&path, af.reverb, normalization, af.speed, af.semitones));
        }
    }
    let stretch = if af.reverb.enabled && af.reverb.wet != 0 {
        String::new()
    } else {
        af_chain(None, af.semitones, af.speed)
    };
    if !stretch.is_empty() {
        if !chain.is_empty() {
            chain.push(',');
        }
        chain.push_str(&stretch);
    }
    set_filter_chain(mpv, &chain).map_err(|e| {
        if af.reverb.enabled {
            Error::Reverb(e.to_string())
        } else if af.semitones != 0 || af.speed != 1.0 {
            Error::NoPitchFilter
        } else {
            Error::Mpv(e)
        }
    })?;
    mpv.set_property("speed", af.speed)?;
    Ok(())
}

fn set_filter_chain(mpv: &Mpv, chain: &str) -> Result<(), libmpv2::Error> {
    let needs_probe = chain.contains("@reverb") || chain.contains(pitch_filter());
    if needs_probe && mpv.get_property::<MpvNode>("audio-out-params").is_err() {
        validate_lavfi(chain)?;
    }
    mpv.command("af", &["set", &quoted(chain)])
}

fn choose_afir_normalization(
    mut probe: impl FnMut(&str) -> Result<(), libmpv2::Error>,
) -> Result<&'static str, libmpv2::Error> {
    if probe("irnorm=-1").is_ok() {
        return Ok("irnorm=-1");
    }
    probe("gtype=none")?;
    Ok("gtype=none")
}

fn validate_lavfi(chain: &str) -> Result<(), libmpv2::Error> {
    #[cfg(test)]
    FILTER_PROBES.set(FILTER_PROBES.get() + 1);
    let probe = Mpv::new()?;
    probe.set_property("ao", "null")?;
    probe.set_property("vid", "no")?;
    probe.set_property("pause", true)?;
    probe.command("loadfile", &["av://lavfi:anullsrc=r=48000:cl=stereo", "replace"])?;
    let deadline = std::time::Instant::now() + Duration::from_secs(2);
    while probe.get_property::<MpvNode>("audio-out-params").is_err() {
        if std::time::Instant::now() >= deadline {
            return Err(libmpv2::Error::Raw(libmpv2::mpv_error::Command));
        }
        std::thread::sleep(Duration::from_millis(1));
    }
    probe.command("af", &["set", &quoted(chain)])
}

fn reverb_filter(
    path: &std::path::Path,
    reverb: Reverb,
    normalization: &str,
    speed: f64,
    semitones: i32,
) -> String {
    let filename: String = path
        .to_string_lossy()
        .replace('\\', "/")
        .chars()
        .flat_map(|c| if "\\': ".contains(c) { vec!['\\', c] } else { vec![c] })
        .flat_map(|c| if "\\'[],;".contains(c) { vec!['\\', c] } else { vec![c] })
        .collect();

    let pitch = lavfi_stretch(speed, semitones);
    let stretch = REVERB_DECAYS[reverb.preset as usize - 1] / reverb.decay;
    let rate = (48000.0 * stretch).round() as u32;
    let dry = f64::from(reverb.dry) / 100.0;
    let wet = f64::from(reverb.wet) / 100.0;
    let reflections = f64::from(reverb.reflections) / 100.0;
    let early = 0.08;
    let pre_delay = reverb.pre_delay;
    let energy = stretch.sqrt();
    let timing = if speed != 1.0 {
        format!(",asetpts=(PTS-STARTPTS)*{speed}+STARTPTS")
    } else {
        String::new()
    };
    let graph = format!(
        "amovie=filename={filename},asetrate={rate},aresample=48000,\
         aeval=exprs='val(ch)*if(lt(t,{early}),{reflections},1)':c=same,volume={energy}[ir];\
         [in]{pitch}aformat=sample_rates=48000:channel_layouts=stereo,asplit[dry][src];\
         [src][ir]afir=dry=1:wet=1:irfmt=input:irgain=1:{normalization}:minp=1024:maxp=8192,\
         lowpass=f={},adelay={}:all=1[wet];\
         [dry][wet]amix=inputs=2:weights='{dry} {wet}':normalize=0,\
         alimiter=limit=1:level=disabled:latency=1{timing}[out]",
        reverb.damping, pre_delay
    );

    let mut filter = format!("@reverb:lavfi=graph=%{}%{graph}:o=%9%threads=1", graph.len());
    if speed != 1.0 {
        filter.push_str(&format!(",scaletempo=scale={}:overlap=0:search=0", 1.0 / speed));
    }
    filter
}

fn lavfi_stretch(speed: f64, semitones: i32) -> String {
    if speed == 1.0 && semitones == 0 {
        return String::new();
    }

    format!(
        "{}=tempo={speed}:pitch={}:window={}:formant=shifted:\
         transients=mixed:pitchq=consistency:channels=together,",
        pitch_filter(),
        2f64.powf(semitones as f64 / 12.0),
        0x20100000
    )
}

fn af_chain(gain_db: Option<f64>, semitones: i32, speed: f64) -> String {
    let mut chain = Vec::new();
    match gain_db {
        Some(g) if g > 0.0 => {
            chain.push(format!("lavfi=[volume={g}dB,alimiter=limit=1:level=disabled:latency=1]"))
        }
        Some(g) => chain.push(format!("lavfi=[volume={g}dB]")),
        None => {}
    }
    if semitones != 0 || speed != 1.0 {
        chain.push(format!(
            "{}=window=short:formant=shifted:pitch-scale={}",
            pitch_filter(),
            2f64.powf(semitones as f64 / 12.0)
        ));
    }
    chain.join(",")
}

#[cfg(test)]
std::thread_local! {
    static NO_RUBBERBAND: std::cell::Cell<bool> = const { std::cell::Cell::new(false) };
    static FILTER_PROBES: std::cell::Cell<usize> = const { std::cell::Cell::new(0) };
}

fn pitch_filter() -> &'static str {
    #[cfg(test)]
    if NO_RUBBERBAND.get() {
        return "rubberband_this_build_does_not_have";
    }
    "rubberband"
}

const MPV_LOG_ENV: &str = "CHORUS_MPV_LOG";

fn request_mpv_log(mpv: &Mpv) -> bool {
    let level = std::env::var(MPV_LOG_ENV).unwrap_or_else(|_| "warn".to_owned());
    request_mpv_log_at(mpv, &level)
}

fn request_mpv_log_at(mpv: &Mpv, level: &str) -> bool {
    let Ok(level_c) = std::ffi::CString::new(level) else { return false };
    let rc = unsafe { libmpv2_sys::mpv_request_log_messages(mpv.ctx.as_ptr(), level_c.as_ptr()) };
    if rc < 0 {
        tracing::warn!(rc, level, "mpv refused this log level ({MPV_LOG_ENV})");
    }
    rc >= 0
}

fn event_loop(mut ev: EventContext, deck: usize, decks: Arc<Decks>) {
    let tx = decks.tx.clone();
    let live = || decks.active.load(Ordering::SeqCst) == deck;
    let mut duration = 0.0f64;
    let mut last_pos = f64::NAN;
    let mut on_air = false;
    let mut paused = false;
    let mut idle = true;
    let mut playing = false;
    loop {
        match ev.wait_event(1.0) {
            Some(Ok(event)) => {
                let out = match event {
                    Event::PropertyChange {
                        name: "time-pos",
                        change: PropertyData::Double(p),
                        ..
                    } => {
                        if live() && !paused && !idle && !on_air {
                            maybe_crossfade(&decks, deck, p, duration);
                        }
                        if live()
                            && decks.loop_file.load(Ordering::Relaxed)
                            && loop_wrapped(last_pos, p, duration)
                        {
                            let _ = tx.send(PlayerEvent::Looped);
                        }
                        last_pos = p;
                        Some(PlayerEvent::Position(p))
                    }
                    Event::PropertyChange {
                        name: "duration",
                        change: PropertyData::Double(d),
                        ..
                    } if !on_air => {
                        duration = d;
                        Some(PlayerEvent::Duration(d))
                    }
                    Event::PropertyChange {
                        name: "path", change: PropertyData::Str(p), ..
                    } => {
                        on_air = decks.live_url.lock().unwrap().as_deref() == Some(p);
                        None
                    }
                    Event::PropertyChange {
                        name: "pause", change: PropertyData::Flag(p), ..
                    } => {
                        let changed = p != paused;
                        paused = p;
                        changed.then_some(PlayerEvent::Paused(p))
                    }
                    Event::PropertyChange {
                        name: "idle-active",
                        change: PropertyData::Flag(i),
                        ..
                    } => {
                        idle = i;
                        None
                    }
                    Event::LogMessage { prefix, level, text, .. } => {
                        let text = text.trim_end();
                        match level {
                            "fatal" | "error" => {
                                tracing::error!(target: "mpv", "[{prefix}] {text}")
                            }
                            "warn" => tracing::warn!(target: "mpv", "[{prefix}] {text}"),
                            _ => tracing::info!(target: "mpv", "[{prefix}] {text}"),
                        }
                        None
                    }
                    Event::FileLoaded => {
                        last_pos = f64::NAN;
                        video::file_loaded(&decks, deck);
                        if !live()
                            && decks.preload_armed.load(Ordering::SeqCst)
                                == decks.preload_gen.load(Ordering::SeqCst)
                        {
                            decks.preloaded.store(true, Ordering::Release);
                        }
                        None
                    }
                    Event::EndFile(reason) => match reason as i32 {
                        EOF => Some(PlayerEvent::TrackEnded),
                        _ => None,
                    },
                    _ => None,
                };
                if let Some(e) = out {
                    if live() && tx.send(e).is_err() {
                        break;
                    }
                }
                let now = !paused && !idle;
                if now != playing {
                    playing = now;
                    if live() && tx.send(PlayerEvent::Playing(now)).is_err() {
                        break;
                    }
                }
            }
            Some(Err(e)) => {
                if !live() {
                    if decks.fading.load(Ordering::Acquire) {
                        tracing::warn!(deck, error = %friendly_error(&e), "outgoing track died mid-fade");
                        continue;
                    }
                    tracing::warn!(deck, error = %friendly_error(&e), "crossfade preload failed");
                    decks.preloaded.store(false, Ordering::Release);
                    let _ = tx.send(PlayerEvent::LookaheadFailed(friendly_error(&e)));
                    continue;
                }
                let ev = if is_ao_init_failed(&e) {
                    PlayerEvent::AudioDeviceLost
                } else {
                    PlayerEvent::TrackFailed(friendly_error(&e))
                };
                if tx.send(ev).is_err() {
                    break;
                }
            }
            None => {}
        }
    }
}

const FADE_STEP: Duration = Duration::from_millis(50);
const INHERITED: [&str; 5] = ["user-agent", "http-header-fields", "http-proxy", "speed", "af"];

fn preload(decks: &Decks, mpv: &Arc<Mpv>, url: &str) -> Result<(), Error> {
    let mut af = decks.af.lock().unwrap();
    af.gain[decks.idle_deck()] = af.gain[decks.active.load(Ordering::SeqCst)];
    let src = decks.active_mpv();
    for key in INHERITED {
        if let Ok(v) = src.get_property::<String>(key) {
            let _ = mpv.set_property(key, v.as_str());
        }
    }
    mpv.set_property("pause", true)?;
    mpv.set_property("volume", 0.0)?;
    #[cfg(target_os = "linux")]
    mpv.set_property("ao", "null")?;
    decks.preload_armed.store(decks.preload_gen.load(Ordering::SeqCst), Ordering::SeqCst);
    mpv.command("loadfile", &[&quoted(url), "replace"])?;
    Ok(())
}

fn fade_due(setting: f64, pos: f64, duration: f64) -> Option<f64> {
    if !(setting > 0.0 && pos.is_finite() && duration.is_finite() && duration > 1.0) {
        return None;
    }
    let left = duration - pos;
    let fade = setting.min(duration / 2.0);
    (left <= fade).then(|| fade.min(left).max(0.0))
}

fn loop_wrapped(last: f64, pos: f64, duration: f64) -> bool {
    const EDGE: f64 = 1.5;
    duration > 2.0 * EDGE && last >= duration - EDGE && pos < EDGE
}

fn maybe_crossfade(decks: &Arc<Decks>, deck: usize, pos: f64, duration: f64) {
    if decks.loop_file.load(Ordering::Relaxed)
        || decks.fading.load(Ordering::Acquire)
        || !decks.preloaded.load(Ordering::Acquire)
    {
        return;
    }

    let speed = decks.speed();
    let Some(fade) = fade_due(decks.crossfade_secs(), pos / speed, duration / speed) else {
        return;
    };
    start_crossfade(decks, deck, fade);
}

fn start_crossfade(decks: &Arc<Decks>, from: usize, fade: f64) {
    let (Some(out), Some(incoming)) = (decks.mpv(from), decks.mpv(1 - from)) else { return };
    let (out, incoming) = (out.clone(), incoming.clone());
    let speed = decks.speed();
    decks.preloaded.store(false, Ordering::Release);
    let gen = decks.fade_gen.load(Ordering::SeqCst);
    decks.fading.store(true, Ordering::Release);
    decks.active.store(1 - from, Ordering::SeqCst);
    video::deck_swapped(decks);
    #[cfg(target_os = "linux")]
    {
        let ao = out.get_property::<String>("ao").unwrap_or_default();
        if let Err(e) = incoming.set_property("ao", ao.as_str()) {
            tracing::warn!(error = %e, "crossfade deck refused its audio device, it will be silent");
        }
        let _ = incoming.command("seek", &["0", "absolute"]);
    }
    let _ = incoming.set_property("pause", false);
    let _ = decks.tx.send(PlayerEvent::TrackEnded);
    let mut fade = fade;
    if let Ok(secs) = incoming.get_property::<f64>("duration") {
        if secs.is_finite() && secs > 0.0 {
            let _ = decks.tx.send(PlayerEvent::Duration(secs));
            fade = fade.min(secs / speed / 2.0);
        }
    }
    tracing::info!(from, fade, "crossfading");
    let (ramp, fade_out, fade_in) = (decks.clone(), out.clone(), incoming.clone());
    let spawned = std::thread::Builder::new().name("mpv-crossfade".into()).spawn(move || {
        let (decks, out, incoming) = (ramp, fade_out, fade_in);
        let steps = ((fade / FADE_STEP.as_secs_f64()).round() as i64).max(1);
        let mut cancelled = false;
        for step in 1..=steps {
            std::thread::sleep(FADE_STEP);
            if decks.fade_gen.load(Ordering::SeqCst) != gen {
                cancelled = true;
                break;
            }
            let turn = step as f64 / steps as f64 * std::f64::consts::FRAC_PI_2;
            let vol = decks.volume.load(Ordering::Relaxed);
            let _ = out.set_property("volume", fade_volume(vol, turn.cos()));
            let _ = incoming.set_property("volume", fade_volume(vol, turn.sin()));
        }
        if let Some(url) = finish_fade(&decks, &out, &incoming, cancelled) {
            if decks.crossfade_ms.load(Ordering::Relaxed) > 0 {
                if let Some(m) = decks.mpv(decks.idle_deck()).cloned() {
                    if let Err(e) = preload(&decks, &m, &url) {
                        tracing::warn!(error = %e, "deferred crossfade preload failed");
                    }
                }
            }
        }
    });
    if let Err(e) = spawned {
        tracing::warn!(error = %e, "couldn't spawn the crossfade thread");
        finish_fade(decks, &out, &incoming, true);
    }
}
fn finish_fade(
    decks: &Decks,
    out: &Arc<Mpv>,
    incoming: &Arc<Mpv>,
    cancelled: bool,
) -> Option<String> {
    let vol = decks.volume.load(Ordering::Relaxed);
    let _ = out.command("stop", &[]);
    let _ = out.set_property("volume", perceptual_to_mpv(vol));
    if cancelled {
        let _ = incoming.set_property("volume", perceptual_to_mpv(vol));
    }
    let mut pending = decks.pending.lock().unwrap();
    decks.fading.store(false, Ordering::Release);
    pending.take()
}

fn fade_volume(percent: i64, amp: f64) -> f64 {
    perceptual_to_mpv(percent) * amp.clamp(0.0, 1.0).cbrt()
}

fn quoted(arg: &str) -> String {
    format!("\"{}\"", arg.replace('\\', "\\\\").replace('"', "\\\""))
}

fn loadfile_args(
    url: &str,
    start: Option<f64>,
    file_opts: &[&str],
    has_index: bool,
) -> Vec<String> {
    let mut opts: Vec<String> = Vec::new();
    if let Some(pos) = start.filter(|p| p.is_finite() && *p > 0.0) {
        opts.push(format!("start={pos}"));
    }
    opts.extend(file_opts.iter().map(|o| o.to_string()));
    let mut args = vec![quoted(url), "replace".to_owned()];
    if !opts.is_empty() {
        if has_index {
            args.push("-1".to_owned());
        }
        args.push(quoted(&opts.join(",")));
    }
    args
}

fn loadfile_has_index(mpv: &Mpv) -> bool {
    static HAS: OnceLock<bool> = OnceLock::new();
    *HAS.get_or_init(|| {
        let Some(cmds) = mpv.get_property::<MpvNode>("command-list").ok().and_then(MpvNode::array)
        else {
            return true;
        };
        let is_named = |node: MpvNode, name: &str| {
            node.map().is_some_and(|mut m| m.any(|(k, v)| k == "name" && v.str() == Some(name)))
        };
        cmds.filter(|c| is_named(c.clone(), "loadfile")).any(|c| {
            let args = c.map().and_then(|mut m| m.find(|(k, _)| k == "args"));
            args.and_then(|(_, a)| a.array()).is_some_and(|mut a| a.any(|a| is_named(a, "index")))
        })
    })
}

fn perceptual_to_mpv(percent: i64) -> f64 {
    if percent <= 0 {
        return 0.0;
    }
    100.0 * 10f64.powf(-(1.0 - percent.min(100) as f64 / 100.0).powf(1.5))
}

#[cfg(test)]
mod transition_tests;

#[cfg(test)]
mod tests {
    fn reverb(preset: u8) -> super::Reverb {
        if preset == 0 {
            return super::Reverb::default();
        }
        super::Reverb {
            enabled: true,
            preset,
            decay: super::REVERB_DECAYS.get(preset as usize - 1).copied().unwrap_or(1.1),
            ..super::Reverb::default()
        }
    }
    use super::{
        af_chain, is_ao_init_failed, loadfile_args, loop_wrapped, perceptual_to_mpv, quoted,
    };

    #[test]
    fn repeat_one_wrap_is_end_to_start_only() {
        assert!(loop_wrapped(199.9, 0.02, 200.0));
        assert!(!loop_wrapped(f64::NAN, 0.0, 200.0), "the first tick of a file");
        assert!(!loop_wrapped(120.0, 0.0, 200.0), "a seek back from the middle");
        assert!(!loop_wrapped(199.9, 30.0, 200.0), "a seek back from the end, not to the top");
        assert!(!loop_wrapped(199.9, 0.0, 0.0), "no duration yet");
        assert!(!loop_wrapped(2.0, 0.0, 2.5), "too short to tell the end from the start");
    }

    #[test]
    fn afir_normalization_probes_options_in_compatibility_order() {
        use super::choose_afir_normalization;
        use libmpv2::{mpv_error, Error};
        let mut probes = Vec::new();
        assert_eq!(
            choose_afir_normalization(|option| {
                probes.push(option.to_owned());
                Ok(())
            })
            .unwrap(),
            "irnorm=-1"
        );
        assert_eq!(probes, ["irnorm=-1"]);

        probes.clear();
        assert_eq!(
            choose_afir_normalization(|option| {
                probes.push(option.to_owned());
                if option == "gtype=none" {
                    Ok(())
                } else {
                    Err(Error::Raw(mpv_error::Command))
                }
            })
            .unwrap(),
            "gtype=none"
        );
        assert_eq!(probes, ["irnorm=-1", "gtype=none"]);
        assert!(choose_afir_normalization(|_| Err(Error::Raw(mpv_error::Command))).is_err());
    }

    #[test]
    fn gain_and_pitch_share_one_chain() {
        assert_eq!(af_chain(None, 0, 1.0), "");
        assert_eq!(af_chain(Some(-3.5), 0, 1.0), "lavfi=[volume=-3.5dB]");
        assert_eq!(
            af_chain(Some(4.0), 0, 1.0),
            "lavfi=[volume=4dB,alimiter=limit=1:level=disabled:latency=1]"
        );
        assert!(af_chain(None, 12, 1.0).ends_with("pitch-scale=2"));
        let chain = af_chain(Some(-6.0), -12, 1.0);
        assert!(chain.starts_with("lavfi=[volume=-6dB],"));
        assert!(chain.ends_with("pitch-scale=0.5"));
        assert!(af_chain(None, 1, 1.0).ends_with("1.0594630943592953"));
    }

    #[test]
    fn cold_gain_updates_skip_filter_probes() {
        use super::{Player, Reverb, FILTER_PROBES};

        let dir = tempfile::tempdir().unwrap();
        let p = Player::new(dir.path().to_str().unwrap()).unwrap();
        assert!(p.mpv().get_property::<super::MpvNode>("audio-out-params").is_err());
        let before = FILTER_PROBES.get();
        for gain in [Some(-7.7), Some(6.0), None] {
            p.set_gain(gain).unwrap();
        }
        assert_eq!(FILTER_PROBES.get(), before, "gain-only updates started a temporary mpv");

        p.set_pitch(1).unwrap();
        assert_eq!(FILTER_PROBES.get(), before + 1, "Rubber Band was not probed");
        let reverb = Reverb { enabled: true, wet: 0, ..Reverb::default() };
        p.set_playback_params(1.0, 0, reverb).unwrap();
        assert_eq!(FILTER_PROBES.get(), before + 2, "reverb was not probed");
    }

    #[test]
    fn reverb_assets_are_reused_and_recreated_when_missing() {
        let dir = tempfile::tempdir().unwrap();
        let p = super::Player::new(dir.path().to_str().unwrap()).unwrap();
        p.set_playback_params(1.0, 0, reverb(3)).unwrap();
        let asset = super::reverb_path(&p.decks, 3);
        let embedded = super::REVERB_PRESETS[2].1;
        assert!(std::fs::read(&asset).unwrap() == embedded);
        p.set_playback_params(1.0, 0, reverb(0)).unwrap();

        let mut cached = embedded.to_vec();
        cached.extend_from_slice(b"JUNK\0\0\0\0");
        let size = (cached.len() as u32 - 8).to_le_bytes();
        cached[4..8].copy_from_slice(&size);
        std::fs::write(&asset, &cached).unwrap();
        p.set_playback_params(0.8, 0, reverb(3)).unwrap();
        assert!(std::fs::read(&asset).unwrap() == cached, "existing IR was rewritten");
        p.set_playback_params(1.0, 0, reverb(0)).unwrap();

        std::fs::remove_file(&asset).unwrap();
        p.set_playback_params(1.0, 0, reverb(3)).unwrap();
        assert!(std::fs::read(&asset).unwrap() == embedded, "missing IR was not restored");

        std::fs::remove_file(&asset).unwrap();
        p.set_gain(Some(-3.0)).unwrap();
        assert!(std::fs::read(&asset).unwrap() == embedded, "gain update did not restore the IR");

        std::fs::write(&asset, &embedded[..44]).unwrap();
        p.set_playback_params(0.8, 0, reverb(3)).unwrap();
        assert!(std::fs::read(&asset).unwrap() == embedded, "truncated IR was not repaired");
    }

    #[test]
    fn mpv_keeps_the_gain_through_pitch_changes_and_failures() {
        use super::{Error, Player, NO_RUBBERBAND};

        let dir = std::env::temp_dir().join("chorus-af-test");
        std::fs::create_dir_all(&dir).unwrap();
        let p = Player::new(dir.to_str().unwrap()).expect("libmpv");
        let af = || p.mpv().get_property::<String>("af").unwrap();
        assert_eq!(p.decks.speed(), 1.0);

        let lavf = p.mpv().get_property::<String>("stream-lavf-o").unwrap();
        assert!(lavf.contains("reconnect=1"), "reconnect options missing: {lavf}");
        assert!(lavf.contains("reconnect_on_network_error=1"), "{lavf}");
        assert!(lavf.contains("short_seek_size=1"), "soft-seek guard missing: {lavf}");
        assert!(lavf.contains("reconnect_max_retries"), "retry cap missing: {lavf}");
        assert!(
            !lavf.contains("reconnect_max_retries=-1"),
            "retry cap must not be unlimited: {lavf}"
        );

        p.set_http_proxy(Some("http://127.0.0.1:8080")).unwrap();
        assert_eq!(p.mpv().get_property::<String>("http-proxy").unwrap(), "http://127.0.0.1:8080");
        p.set_http_proxy(Some("socks5://127.0.0.1:1080")).unwrap();
        assert_eq!(
            p.mpv().get_property::<String>("http-proxy").unwrap(),
            "http://127.0.0.1:8080",
            "a socks proxy must not replace a usable one"
        );
        p.set_http_proxy(Some("https://127.0.0.1:8443")).unwrap();
        assert_eq!(
            p.mpv().get_property::<String>("http-proxy").unwrap(),
            "http://127.0.0.1:8080",
            "ffmpeg gates proxying on a literal http:// prefix, so https must be refused too"
        );
        p.set_http_proxy(None).unwrap();
        assert_eq!(p.mpv().get_property::<String>("http-proxy").unwrap(), "");
        assert!(
            p.mpv().get_property::<bool>("prefetch-playlist").unwrap(),
            "gapless lookahead prefetch is disabled"
        );
        assert_eq!(
            p.mpv().get_property::<String>("demuxer").unwrap(),
            "lavf",
            "native Matroska demuxing reintroduces a boundary sample"
        );

        assert_eq!(
            p.mpv().get_property::<i64>("demuxer-max-back-bytes").unwrap(),
            64 * 1024 * 1024,
            "back buffer reverted to mpv's default"
        );
        let cpw: f64 = p.mpv().get_property("cache-pause-wait").unwrap_or(-1.0);
        assert!((cpw - 0.3).abs() < 1e-6, "buffering gate reverted to mpv's default, got {cpw}");

        use super::request_mpv_log_at;
        assert!(request_mpv_log_at(p.mpv(), "v"), "mpv refused the verbose log level");
        assert!(request_mpv_log_at(p.mpv(), "warn"), "mpv refused the default log level");
        assert!(!request_mpv_log_at(p.mpv(), "louder"), "a bogus level must not report success");

        p.set_gain(Some(-7.7)).unwrap();
        assert!(af().contains("volume=-7.7dB"), "gain missing: {}", af());
        p.set_pitch(2).unwrap();
        assert!(af().contains("volume=-7.7dB"), "pitch dropped the gain: {}", af());
        assert!(af().contains("rubberband"), "pitch missing: {}", af());
        p.set_pitch(0).unwrap();
        assert!(af().contains("volume=-7.7dB"), "reset dropped the gain: {}", af());
        assert!(!af().contains("rubberband"), "pitch 0 left a filter behind: {}", af());

        p.set_pitch(-5).unwrap();
        p.set_gain(Some(-2.5)).unwrap();
        assert!(af().contains("volume=-2.5dB"), "retune missed: {}", af());
        assert!(af().contains("rubberband"), "retune dropped the pitch: {}", af());
        p.set_pitch(0).unwrap();

        let before = af();
        NO_RUBBERBAND.set(true);
        let err = p.set_pitch(3).unwrap_err();
        NO_RUBBERBAND.set(false);
        assert!(matches!(err, Error::NoPitchFilter), "rejection must surface: {err}");
        assert_eq!(err.to_string(), "Tempo and pitch adjustment aren't available in this build");
        assert_eq!(af(), before, "a rejected pitch changed the live chain");
        assert!(af().contains("volume=-2.5dB"), "normalization lost: {}", af());
        p.set_gain(Some(-4.0)).unwrap();
        assert!(after.contains("volume=-4dB"), "retune after a rejection failed: {after}");
        assert!(!after.contains("rubberband"), "stored pitch survived the rollback: {after}");

        let before = af();
        NO_RUBBERBAND.set(true);
        let err = p.set_speed(0.8).unwrap_err();
        NO_RUBBERBAND.set(false);
        assert!(matches!(err, Error::NoPitchFilter));
        assert_eq!(p.playback_params(), (1.0, 0, reverb(0)));
        assert_eq!(p.decks.speed(), 1.0, "rejected tempo changed crossfade timing");
        assert_eq!(p.mpv().get_property::<f64>("speed").unwrap(), 1.0);
        assert_eq!(af(), before, "rejected tempo changed the live chain");

        p.set_gain(Some(6.0)).unwrap();
        assert!(af().contains("alimiter"), "boost went in without its limiter: {}", af());

        p.set_playback_params(0.8, -3, reverb(3)).unwrap();
        assert_eq!(p.decks.speed(), 0.8);
        p.set_gain(Some(-3.0)).unwrap();
        assert!(
            af().contains("afir") && af().contains("rubberband") && af().contains("volume=-3dB")
        );
        let before = af();
        NO_RUBBERBAND.set(true);
        let rejected = p.set_playback_params(1.2, 4, reverb(5));
        NO_RUBBERBAND.set(false);
        assert!(rejected.is_err());
        assert_eq!(p.playback_params(), (0.8, -3, reverb(3)));
        assert_eq!(p.decks.speed(), 0.8, "rejected effects changed crossfade timing");
        assert_eq!(af(), before, "a refused effect changed the existing chain");
        assert_eq!(p.mpv().get_property::<f64>("speed").unwrap(), 0.8);
        for bad in [f64::NAN, f64::INFINITY, 0.0, 0.49, 3.0] {
            assert!(p.set_playback_params(bad, 0, reverb(0)).is_err());
        }
        p.set_playback_params(0.5, 0, reverb(0)).unwrap();
        assert_eq!(p.playback_params().0, 0.5);
        p.set_playback_params(0.8, -3, reverb(3)).unwrap();
        assert!(p.set_playback_params(1.0, 13, reverb(0)).is_err());
        assert!(p.set_playback_params(1.0, 0, reverb(7)).is_err());
        for bad in [
            super::Reverb { preset: 0, ..reverb(3) },
            super::Reverb { dry: 101, ..reverb(3) },
            super::Reverb { wet: 101, ..reverb(3) },
            super::Reverb { decay: f64::NAN, ..reverb(3) },
            super::Reverb { decay: 0.0, ..reverb(3) },
            super::Reverb { decay: 10.1, ..reverb(3) },
            super::Reverb { pre_delay: 201, ..reverb(3) },
            super::Reverb { damping: 499, ..reverb(3) },
            super::Reverb { damping: 20001, ..reverb(3) },
            super::Reverb { reflections: 101, ..reverb(3) },
        ] {
            assert!(p.set_playback_params(1.0, 0, bad).is_err());
            assert_eq!(p.playback_params(), (0.8, -3, reverb(3)));
        }
        p.set_playback_params(1.0, 0, reverb(0)).unwrap();
        assert!(!af().contains("afir") && !af().contains("rubberband"));
    }

    #[test]
    fn reverb_playback_clock_survives_seeks_and_live_controls() {
        use super::Player;
        use std::time::{Duration, Instant};

        let dir = std::env::temp_dir().join("chorus-reverb-clock-test");
        std::fs::create_dir_all(&dir).unwrap();
        let track = dir.join("tone.wav");
        let size = 60_u32 * 48000 * 4;
        let mut wav = Vec::with_capacity(size as usize + 44);
        wav.extend_from_slice(b"RIFF");
        wav.extend_from_slice(&(size + 36).to_le_bytes());
        wav.extend_from_slice(b"WAVEfmt \x10\0\0\0\x01\0\x02\0");
        wav.extend_from_slice(&48000_u32.to_le_bytes());
        wav.extend_from_slice(&192000_u32.to_le_bytes());
        wav.extend_from_slice(b"\x04\0\x10\0data");
        wav.extend_from_slice(&size.to_le_bytes());
        for i in 0..60 * 48000 {
            let sample =
                (2000.0 * (i as f64 * 440.0 * std::f64::consts::TAU / 48000.0).sin()) as i16;
            wav.extend_from_slice(&sample.to_le_bytes());
            wav.extend_from_slice(&sample.to_le_bytes());
        }
        std::fs::write(&track, wav).unwrap();
        let p = Player::new(dir.to_str().unwrap()).unwrap();
        p.mpv().set_property("ao", "null").unwrap();
        p.mpv().set_property("ao-null-untimed", false).unwrap();
        p.set_playback_params(0.8, -1, reverb(3)).unwrap();
        p.load(track.to_str().unwrap(), &Default::default(), None, None, false).unwrap();
        p.play().unwrap();
        let deadline = Instant::now() + Duration::from_secs(5);
        while p.mpv().get_property::<f64>("time-pos").unwrap_or(0.0) < 0.1 {
            assert!(Instant::now() < deadline, "playback never started");
            std::thread::sleep(Duration::from_millis(20));
        }

        for (speed, pitch, room, seek) in
            [(0.8, -1, reverb(3), Some(10.0)), (1.2, 0, reverb(3), None)]
        {
            p.set_playback_params(speed, pitch, room).unwrap();
            if let Some(position) = seek {
                p.seek(position).unwrap();
            }

            std::thread::sleep(Duration::from_secs(1));
            let start = p.mpv().get_property::<f64>("time-pos").unwrap();
            if let Some(position) = seek {
                assert!((start - position - speed).abs() < 0.3, "seek landed at {start}");
            }
            let wall = Instant::now();
            std::thread::sleep(Duration::from_secs(2));
            let end = p.mpv().get_property::<f64>("time-pos").unwrap();
            let rate = (end - start) / wall.elapsed().as_secs_f64();
            eprintln!("tempo {speed}, pitch {pitch}, room {room:?}: clock rate {rate:.4}");
            assert!((rate - speed).abs() < 0.05, "wrong playback rate {rate}, expected {speed}");
            assert_eq!(p.mpv().get_property::<f64>("speed").unwrap(), speed);
        }
        p.mpv().command("stop", &[]).unwrap();
    }

    #[test]
    fn reverb_renders_a_tail_and_updates_both_decks() {
        use super::Player;
        use std::collections::HashMap;
        use std::time::{Duration, Instant};
        use tracing_subscriber::fmt::MakeWriter;
        static LOG: std::sync::Mutex<Vec<u8>> = std::sync::Mutex::new(Vec::new());
        let subscriber = tracing_subscriber::fmt()
            .with_max_level(tracing::Level::WARN)
            .with_ansi(false)
            .with_writer(|| LOG.make_writer())
            .finish();
        tracing::subscriber::set_global_default(subscriber).unwrap();
        let dir = std::env::temp_dir().join("chorus-reverb é ' [room],; test");
        std::fs::create_dir_all(&dir).unwrap();
        let p = Player::new(dir.to_str().unwrap()).unwrap();
        p.mpv().set_property("ao", "pcm").unwrap();
        p.mpv().set_property("ao-pcm-waveheader", false).unwrap();
        p.mpv().set_property("audio-format", "s16").unwrap();
        p.mpv().set_property("audio-samplerate", 48000_i64).unwrap();
        p.mpv().set_property("audio-channels", "stereo").unwrap();
        p.mpv().set_property("gapless-audio", "no").unwrap();
        p.mpv().set_property("keep-open", true).unwrap();
        let mut render_index = 0;
        let tempo = std::cell::Cell::new(1.0);
        let padding = std::cell::Cell::new(4.0);
        let mut render = |controls: super::Reverb| {
            let output = dir.join(format!("render-{render_index}.pcm"));
            render_index += 1;
            p.mpv().set_property("ao-pcm-file", output.to_str().unwrap()).unwrap();
            p.set_playback_params(tempo.get(), 0, controls).unwrap();
            p.pause().unwrap();
            p.load(
                &format!(
                    "av://lavfi:anoisesrc=color=pink:amplitude=0.05:seed=42:d=0.4,apad=pad_dur={}",
                    padding.get()
                ),
                &HashMap::new(),
                None,
                None,
                false,
            )
            .unwrap();
            p.play().unwrap();
            let deadline = Instant::now() + Duration::from_secs(5);
            while !p.mpv().get_property::<bool>("eof-reached").unwrap_or(false) {
                assert!(
                    Instant::now() < deadline,
                    "{controls:?} never reached EOF (position={:?}, idle={:?})",
                    p.mpv().get_property::<f64>("time-pos"),
                    p.mpv().get_property::<bool>("idle-active")
                );
                std::thread::sleep(Duration::from_millis(10));
            }
            p.mpv().command("stop", &[]).unwrap();
            while p.mpv().get_property::<String>("path").is_ok() {
                assert!(Instant::now() < deadline, "render did not close");
                std::thread::sleep(Duration::from_millis(10));
            }
            let bytes = std::fs::read(&output).unwrap();
            let samples: Vec<i16> =
                bytes.chunks_exact(2).map(|s| i16::from_le_bytes([s[0], s[1]])).collect();
            assert!(
                samples.len() >= (48000.0 * 4.0 / tempo.get()) as usize,
                "render produced too little audio"
            );
            assert!(samples.iter().all(|s| s.unsigned_abs() < 32767), "render clipped");
            samples
        };
        let rms = |samples: &[i16], start: f64, end: f64| {
            let window = &samples[(start * 48000.0) as usize * 2..(end * 48000.0) as usize * 2];
            (window.iter().map(|s| f64::from(*s).powi(2)).sum::<f64>() / window.len() as f64).sqrt()
        };
        let dry = render(reverb(0));
        let mut late = Vec::new();
        for preset in 1..=6 {
            let samples = render(reverb(preset));
            let ratio = rms(&samples, 0.1, 0.4) / rms(&dry, 0.1, 0.4);
            assert!(ratio >= 0.95, "preset {preset} changed song level: {ratio}");
            let tail = rms(&samples, 0.45, 0.6);
            assert!(tail > 1.0, "preset {preset} has no tail: {tail}");
            late.push(rms(&samples, 1.0, 1.3));
            eprintln!(
                "preset {preset}: song RMS ratio={ratio:.3}, tail={tail:.1}, late={:.1}",
                late.last().unwrap()
            );
        }
        assert!(late[4] > late[0] * 10.0, "large hall must linger longer than small room");

        let half_dry = render(super::Reverb { dry: 50, wet: 0, ..reverb(3) });
        assert!((rms(&half_dry, 0.1, 0.4) / rms(&dry, 0.1, 0.4) - 0.5).abs() < 0.01);
        let muted = render(super::Reverb { dry: 0, wet: 0, ..reverb(3) });
        assert!(muted.iter().all(|s| *s == 0), "zero dry/wet must mute both paths");
        let wet_controls = super::Reverb { dry: 0, wet: 100, ..reverb(3) };
        let wet = render(wet_controls);
        assert!(rms(&wet, 0.01, 0.05) > 1.0, "wet-only output lost its reflections");
        let delayed = render(super::Reverb { pre_delay: 100, ..wet_controls });
        assert_eq!(rms(&delayed, 0.0, 0.1), 0.0, "pre-delay must delay only the wet path");
        assert!(rms(&delayed, 0.11, 0.15) > 1.0);
        let no_reflections = render(super::Reverb { reflections: 0, ..wet_controls });
        assert_eq!(
            rms(&no_reflections, 0.0, 0.07),
            0.0,
            "early reflection control did not silence the early IR"
        );
        assert!(rms(&no_reflections, 0.45, 0.6) > 1.0, "early control removed the late tail");
        let short = render(super::Reverb { decay: 0.3, ..wet_controls });
        let long = render(super::Reverb { decay: 3.0, ..wet_controls });
        assert!(
            rms(&long, 1.0, 1.3) > rms(&short, 1.0, 1.3) + 1.0,
            "decay did not extend the tail"
        );
        let dark = render(super::Reverb { damping: 500, ..wet_controls });
        let bright = render(super::Reverb { damping: 20000, ..wet_controls });
        let high_energy = |samples: &[i16]| {
            samples[9600..38400]
                .windows(3)
                .map(|s| (f64::from(s[2]) - f64::from(s[0])).powi(2))
                .sum::<f64>()
        };
        assert!(
            high_energy(&dark) < high_energy(&bright) * 0.5,
            "damping did not reduce high frequencies"
        );

        let tail_drop = |samples: &[i16], end: f64| {
            20.0 * (rms(samples, end + 0.6, end + 0.75) / rms(samples, end + 0.1, end + 0.25))
                .log10()
        };
        let reference_drop = tail_drop(&wet, 0.4);
        for speed in [0.5, 0.8, 1.2, 2.0] {
            tempo.set(speed);
            let samples = render(wet_controls);
            let duration = samples.len() as f64 / 48000.0 / 2.0;
            let error = duration * speed - 4.4;
            let max_extra = if speed == 2.0 { 0.10 } else { 0.08 };
            assert!(error > -0.08 && error < max_extra, "tempo {speed}: wrong duration {duration}");
            if speed == 2.0 {
                padding.set(8.0);
                let longer = render(wet_controls);
                padding.set(4.0);
                let added = (longer.len() as f64 - samples.len() as f64) / 48000.0 / 2.0;
                assert!(
                    (added - 4.0 / speed).abs() < 0.04,
                    "tempo {speed}: added duration {added}"
                );
            }
            let drop = tail_drop(&samples, 0.4 / speed);
            eprintln!("tempo {speed}: tail drop {drop:.2} dB, reference {reference_drop:.2} dB");
            assert!((drop - reference_drop).abs() < 5.0, "tempo {speed} changed room decay");
            let delayed = render(super::Reverb { pre_delay: 100, ..wet_controls });
            let added = (delayed.len() as f64 - samples.len() as f64) / 48000.0 / 2.0;
            assert!((added - 0.1).abs() < 0.01, "tempo {speed} changed pre-delay: {added}");
        }
        tempo.set(1.0);

        let other = p.idle_mpv().unwrap();
        other.set_property("ao", "null").unwrap();
        super::preload(&p.decks, &other, "av://lavfi:sine=f=440:d=3").unwrap();
        p.set_gain(Some(-6.0)).unwrap();
        p.decks.active.store(1, std::sync::atomic::Ordering::SeqCst);
        p.set_gain(Some(-2.5)).unwrap();
        p.set_playback_params(0.8, -1, reverb(2)).unwrap();
        for deck in 0..2 {
            let m = p.decks.mpv(deck).unwrap();
            let chain = m.get_property::<String>("af").unwrap();
            assert!(chain.contains("afir"));
            assert!(chain.contains("rubberband"));
            assert!(chain.contains(if deck == 0 { "volume=-6dB" } else { "volume=-2.5dB" }));
            assert_eq!(m.get_property::<f64>("speed").unwrap(), 0.8);
        }
        p.set_pitch(0).unwrap();
        p.set_speed(1.2).unwrap();
        for deck in 0..2 {
            let m = p.decks.mpv(deck).unwrap();
            let chain = m.get_property::<String>("af").unwrap();
            assert!(chain.contains("afir") && chain.contains("rubberband"));
            assert!(chain.contains(if deck == 0 { "volume=-6dB" } else { "volume=-2.5dB" }));
            assert_eq!(m.get_property::<f64>("speed").unwrap(), 1.2);
        }
        p.set_speed(1.0).unwrap();
        for deck in 0..2 {
            let chain = p.decks.mpv(deck).unwrap().get_property::<String>("af").unwrap();
            assert!(chain.contains("afir"));
            assert!(!chain.contains("rubberband") && !chain.contains("scaletempo"));
        }
        p.set_playback_params(1.0, 0, reverb(0)).unwrap();
        for deck in 0..2 {
            assert!(!p
                .decks
                .mpv(deck)
                .unwrap()
                .get_property::<String>("af")
                .unwrap()
                .contains("afir"));
        }

        let asset = super::reverb_path(&p.decks, 3);
        std::fs::remove_file(&asset).unwrap();
        std::fs::create_dir(&asset).unwrap();
        assert!(p.set_playback_params(0.8, 0, reverb(3)).is_err());
        assert_eq!(p.playback_params(), (1.0, 0, reverb(0)));
        std::fs::remove_dir(&asset).unwrap();
        p.set_playback_params(1.0, 0, reverb(3)).unwrap();
        let log = String::from_utf8(LOG.lock().unwrap().clone()).unwrap();
        assert!(!log.contains("speed changing filters before libavfilter"), "{log}");
        assert!(!log.contains("Channel layout is not set"), "{log}");
    }

    #[test]
    fn load_over_a_paused_track_unloads_it_first() {
        use super::Player;
        use std::collections::HashMap;
        use std::time::{Duration, Instant};

        let dir = std::env::temp_dir().join("chorus-load-test");
        std::fs::create_dir_all(&dir).unwrap();
        let p = Player::new(dir.to_str().unwrap()).expect("libmpv");
        p.mpv().set_property("ao", "null").unwrap(); // no audio device needed
        let path = || p.mpv().get_property::<String>("path").ok();
        let old = "av://lavfi:sine=f=440:d=30";

        p.load(old, &HashMap::new(), None, None, false).unwrap();
        p.play().unwrap();
        let t = Instant::now();
        while path().as_deref() != Some(old) && t.elapsed() < Duration::from_secs(5) {
            std::thread::sleep(Duration::from_millis(10));
        }
        assert_eq!(path().as_deref(), Some(old), "the first track never loaded");
        p.pause().unwrap();

        for _ in 0..10 {
            p.load("av://lavfi:sine=f=1000:d=30", &HashMap::new(), Some(-3.0), None, false)
                .unwrap();
            assert_ne!(path().as_deref(), Some(old), "load returned with the paused track loaded");
            p.load(old, &HashMap::new(), None, None, false).unwrap();
            let t = Instant::now();
            while path().as_deref() != Some(old) && t.elapsed() < Duration::from_secs(5) {
                std::thread::sleep(Duration::from_millis(10));
            }
        }
    }

    #[test]
    fn loadfile_start_is_a_file_local_option() {
        assert_eq!(loadfile_args("u", None, &[], true), vec!["\"u\"", "replace"]);
        for bad in [0.0, -1.0, f64::NAN, f64::INFINITY] {
            assert_eq!(
                loadfile_args("u", Some(bad), &[], true),
                vec!["\"u\"", "replace"],
                "start={bad}"
            );
        }

        assert_eq!(
            loadfile_args("u", Some(605.0), &[], true),
            vec!["\"u\"", "replace", "-1", "\"start=605\""]
        );
        assert_eq!(
            loadfile_args("u", Some(605.0), &[], false),
            vec!["\"u\"", "replace", "\"start=605\""]
        );
        assert_eq!(
            loadfile_args("u", Some(8.6155624669999), &[], true),
            vec!["\"u\"", "replace", "-1", "\"start=8.6155624669999\""]
        );
        assert_eq!(
            loadfile_args("u", Some(60.5), &["demuxer-lavf-probe-info=no"], true),
            vec!["\"u\"", "replace", "-1", "\"start=60.5,demuxer-lavf-probe-info=no\""]
        );
        assert_eq!(
            loadfile_args("u", None, &["demuxer-lavf-probe-info=no"], false),
            vec!["\"u\"", "replace", "\"demuxer-lavf-probe-info=no\""]
        );
    }

    #[test]
    fn paths_survive_mpvs_command_parser() {
        assert_eq!(quoted("/music/My music/a, b.mp3"), "\"/music/My music/a, b.mp3\"");
        assert_eq!(quoted(r#"/m/say "hi".mp3"#), r#""/m/say \"hi\".mp3""#);
        assert_eq!(quoted(r"C:\Music\x.mp3"), r#""C:\\Music\\x.mp3""#);
        assert_eq!(quoted("https://x/y?a=1&b=2"), "\"https://x/y?a=1&b=2\"");
    }

    #[test]
    fn crossfade_timing_and_equal_power() {
        use super::{fade_due, fade_volume};
        assert_eq!(fade_due(5.0, 174.9, 180.0), None);
        assert_eq!(fade_due(5.0, 175.0, 180.0), Some(5.0));
        assert_eq!(fade_due(5.0, 179.5, 180.0), Some(0.5));
        assert_eq!(fade_due(0.0, 179.0, 180.0), None);
        assert_eq!(fade_due(10.0, 5.0, 12.0), None);
        assert_eq!(fade_due(10.0, 6.0, 12.0), Some(6.0));
        assert_eq!(fade_due(5.0, 177.0, 180.0), Some(3.0));
        assert_eq!(fade_due(5.0, 180.0, 180.0), Some(0.0));
        assert_eq!(fade_due(5.0, 181.0, 180.0), Some(0.0));
        assert_eq!(fade_due(5.0, 10.0, 0.0), None);
        assert_eq!(fade_due(5.0, f64::NAN, 180.0), None);
        assert_eq!(fade_due(5.0, 10.0, f64::INFINITY), None);

        let power = |t: f64| {
            let turn = t * std::f64::consts::FRAC_PI_2;
            let amp = |v: f64| (v / 100.0).powi(3); // mpv's own curve: volume → amplitude
            amp(fade_volume(100, turn.cos())).powi(2) + amp(fade_volume(100, turn.sin())).powi(2)
        };
        for step in 0..=10 {
            let p = power(step as f64 / 10.0);
            assert!((p - 1.0).abs() < 1e-9, "power dipped to {p} at {step}/10");
        }

        assert_eq!(fade_volume(40, 1.0), perceptual_to_mpv(40));
        assert_eq!(fade_volume(40, 0.0), 0.0);
    }

    #[test]
    fn crossfade_does_not_wait_for_effect_updates() {
        use super::{maybe_crossfade, Ordering, Player};
        use std::sync::mpsc;

        let dir = tempfile::tempdir().unwrap();
        let p = Player::new(dir.path().to_str().unwrap()).unwrap();
        p.mpv().set_property("ao", "null").unwrap();
        let incoming = p.idle_mpv().unwrap();
        incoming.set_property("ao", "null").unwrap();
        p.set_speed(0.8).unwrap();
        p.set_crossfade(Some(1.5));
        incoming.set_property("speed", 1.2).unwrap();
        for (position, active) in [(0.0, 0), (9.0, 1)] {
            p.decks.preloaded.store(true, Ordering::Release);
            let effects = p.decks.af.lock().unwrap();
            let decks = p.decks.clone();
            let (tx, rx) = mpsc::channel();
            let worker = std::thread::spawn(move || {
                maybe_crossfade(&decks, 0, position, 10.0);
                tx.send(()).unwrap();
            });
            let finished = rx.recv_timeout(std::time::Duration::from_secs(1));
            drop(effects);
            worker.join().unwrap();
            assert!(finished.is_ok(), "crossfade blocked on effects at position {position}");
            assert_eq!(p.decks.active.load(Ordering::SeqCst), active);
            assert_eq!(incoming.get_property::<f64>("speed").unwrap(), 1.2);
        }
        p.stop().unwrap();
    }

    #[test]
    fn volume_curve() {
        let db = |s| 60.0 * (perceptual_to_mpv(s) / 100.0).log10();
        assert_eq!(perceptual_to_mpv(0), 0.0);
        assert_eq!(perceptual_to_mpv(100), 100.0);
        assert!((db(50) + 21.21).abs() < 0.01);
        assert!((db(1) + 59.10).abs() < 0.01);
        assert!((1..=100).all(|s| perceptual_to_mpv(s) > perceptual_to_mpv(s - 1)));
        assert!(db(100) - db(99) < db(2) - db(1));
    }

    #[test]
    fn audio_device_errors_are_not_dead_streams() {
        use libmpv2::{mpv_error, Error};
        assert!(is_ao_init_failed(&Error::Raw(mpv_error::AoInitFailed)));
        assert!(is_ao_init_failed(&Error::Loadfile {
            error: std::rc::Rc::new(Error::Raw(mpv_error::AoInitFailed))
        }));

        assert!(!is_ao_init_failed(&Error::Raw(mpv_error::LoadingFailed)));
        assert!(!is_ao_init_failed(&Error::Raw(mpv_error::NothingToPlay)));
    }

    #[test]
    fn running_out_is_not_a_pause() {
        use super::{Player, PlayerEvent};
        use std::time::{Duration, Instant};

        let dir = std::env::temp_dir().join("chorus-pause-test");
        std::fs::create_dir_all(&dir).unwrap();
        let mut p = Player::new(dir.to_str().unwrap()).expect("libmpv");
        p.mpv().set_property("ao", "null").unwrap();
        let mut rx = p.take_events().unwrap();
        let mut until = |done: fn(&PlayerEvent) -> bool| {
            let deadline = Instant::now() + Duration::from_secs(5);
            let mut seen = Vec::new();
            while Instant::now() < deadline {
                match rx.try_recv() {
                    Ok(e) => {
                        let stop = done(&e);
                        seen.push(e);
                        if stop {
                            return seen;
                        }
                    }
                    Err(_) => std::thread::sleep(Duration::from_millis(10)),
                }
            }
            panic!("timed out, saw {seen:?}");
        };

        p.load("av://lavfi:sine=duration=0.3", &Default::default(), None, None, false).unwrap();
        let _ = p.play();
        let seen = until(|e| matches!(e, PlayerEvent::Playing(false)));
        assert!(seen.iter().any(|e| matches!(e, PlayerEvent::TrackEnded)), "{seen:?}");
        assert!(!seen.iter().any(|e| matches!(e, PlayerEvent::Paused(_))), "{seen:?}");

        p.pause().unwrap();
        until(|e| matches!(e, PlayerEvent::Paused(true)));
    }

    #[test]
    fn start_lands_on_this_libmpv() {
        use super::Player;
        use std::time::{Duration, Instant};

        let dir = std::env::temp_dir().join("chorus-start-test");
        std::fs::create_dir_all(&dir).unwrap();
        let p = Player::new(dir.to_str().unwrap()).expect("libmpv");
        p.mpv().set_property("ao", "null").unwrap();
        p.mpv().set_property("pause", true).unwrap();
        p.load("av://lavfi:sine=duration=5", &Default::default(), None, Some(2.0), false).unwrap();
        let deadline = Instant::now() + Duration::from_secs(5);
        let pos = loop {
            if let Ok(pos) = p.mpv().get_property::<f64>("time-pos") {
                if (1.9..3.0).contains(&pos) {
                    break pos;
                }
            }
            assert!(Instant::now() < deadline, "file never loaded");
            std::thread::sleep(Duration::from_millis(10));
        };
        assert!((1.9..3.0).contains(&pos), "started at {pos}");
    }

    #[test]
    fn a_live_file_ignores_start_and_seeks_the_next_one_does_not() {
        use super::Player;
        use std::time::{Duration, Instant};

        let dir = std::env::temp_dir().join("chorus-live-seek-test");
        std::fs::create_dir_all(&dir).unwrap();
        let p = Player::new(dir.to_str().unwrap()).expect("libmpv");
        p.mpv().set_property("ao", "null").unwrap();
        p.mpv().set_property("pause", true).unwrap();
        let pos_after_seek = |url: &str, live: bool| {
            p.load(url, &Default::default(), None, Some(10.0), live).unwrap();
            let deadline = Instant::now() + Duration::from_secs(5);
            while p.mpv().get_property::<f64>("time-pos").is_err() {
                assert!(Instant::now() < deadline, "file never loaded");
                std::thread::sleep(Duration::from_millis(10));
            }
            p.seek(20.0).unwrap();
            std::thread::sleep(Duration::from_millis(300));
            p.mpv().get_property::<f64>("time-pos").unwrap()
        };
        let live = pos_after_seek("av://lavfi:sine=f=440:d=30", true);
        assert!(live < 1.0, "a live file got to {live}");
        let file = pos_after_seek("av://lavfi:sine=f=880:d=30", false);
        assert!(file > 19.0, "an ordinary file after it stayed at {file}");
    }
}
