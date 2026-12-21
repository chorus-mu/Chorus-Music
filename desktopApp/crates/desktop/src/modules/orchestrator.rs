use std::collections::{HashMap, HashSet};
use std::sync::Arc;
use std::time::{Duration, Instant};

use innertube::{
    find_format, find_video_format, pick_hls_variant, rustypipe_fallback, AudioQuality, Clients,
    Format, InnerTube, Live, PlayerResponse, StreamingData, YouTubeClient, MAIN_CLIENT,
    STREAM_FALLBACK_ORDER, UPLOAD_FALLBACK_ORDER,
};
use tokio::sync::Mutex;

use crate::cipher::CipherDeobfuscator;
use crate::potoken::PoTokenGenerator;

#[derive(Debug, Clone, serde::Serialize)]
pub struct PlaybackData {
    pub video_id: String,
    pub stream_url: String,
    pub itag: i64,

    #[serde(skip)]
    pub headers: std::collections::HashMap<String, String>,
    pub expires_in_seconds: i64,
    pub loudness_db: Option<f64>,
    pub playback_ping: Option<PlaybackPing>,
    pub title: Option<String>,
    pub artists: Option<String>,
    pub duration: Option<String>,
    pub thumbnail: Option<String>,
    pub is_video: Option<bool>,
    pub is_episode: Option<bool>,
    pub live: bool,
    pub stream_client: String,
    #[serde(default)]
    pub from_cache: bool,
}

#[derive(Debug, Clone, serde::Serialize)]
pub struct PlaybackPing {
    pub url: String,
    pub client: String,
}

#[derive(Debug, thiserror::Error)]
pub enum ResolveError {
    #[error("no client could resolve a playable stream for {0}")]
    AllClientsFailed(String),
    #[error("this upload could not be played. Try signing in to YouTube Music again ({0})")]
    UploadUnavailable(String),

    #[error("YouTube would not serve {0} without an account. Sign in from the account menu.")]
    SignInRequired(String),

    #[error("this file is no longer on your disk: {0}")]
    LocalMissing(String),

    #[error("could not reach YouTube. Check your connection and try again ({0})")]
    Unreachable(String),
}

impl ResolveError {
    pub fn affects_every_track(&self) -> bool {
        matches!(self, ResolveError::Unreachable(_) | ResolveError::SignInRequired(_))
    }
}

const NEEDS_N_TRANSFORM: [&str; 4] = ["WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5"];

struct Candidate {
    format: Format,
    url: String,
    expires: i64,
    client: String,
    ping: Option<PlaybackPing>,
}

pub struct Orchestrator {
    it: InnerTube,
    clients: Clients,
    cipher: Arc<CipherDeobfuscator>,
    potoken: Arc<PoTokenGenerator>,
    web_remix_failed: Arc<Mutex<HashMap<String, Instant>>>,
    video_replies: std::sync::Mutex<HashMap<String, (Instant, StreamingData)>>,
    video_failed: std::sync::Mutex<HashMap<String, Instant>>,
}

const WEB_REMIX_BLACKLIST_TTL: Duration = Duration::from_secs(30 * 60);
const HEAL_COOLDOWN: Duration = Duration::from_secs(5 * 60);

fn claim_heal() -> bool {
    static LAST: std::sync::Mutex<Option<Instant>> = std::sync::Mutex::new(None);
    let Ok(mut last) = LAST.lock() else { return false };
    if last.is_some_and(|t| t.elapsed() < HEAL_COOLDOWN) {
        return false;
    }
    *last = Some(Instant::now());
    true
}

fn blacklist_insert(map: &mut HashMap<String, Instant>, video_id: &str, now: Instant) {
    map.retain(|_, at| now.duration_since(*at) < WEB_REMIX_BLACKLIST_TTL);
    map.insert(video_id.to_owned(), now);
}

fn blacklist_blocks(map: &HashMap<String, Instant>, video_id: &str, now: Instant) -> bool {
    map.get(video_id).is_some_and(|at| now.duration_since(*at) < WEB_REMIX_BLACKLIST_TTL)
}

impl Orchestrator {
    pub fn new(
        it: InnerTube,
        clients: Clients,
        cipher: Arc<CipherDeobfuscator>,
        potoken: Arc<PoTokenGenerator>,
    ) -> Self {
        Orchestrator {
            it,
            clients,
            cipher,
            potoken,
            web_remix_failed: Arc::new(Mutex::new(HashMap::new())),
            video_replies: Default::default(),
            video_failed: Default::default(),
        }
    }

    pub fn mark_video_failed(&self, video_id: &str) -> bool {
        if let Ok(mut kept) = self.video_replies.lock() {
            kept.remove(video_id);
        }
        let Ok(mut failed) = self.video_failed.lock() else { return false };
        let now = Instant::now();
        let first = !blacklist_blocks(&failed, video_id, now);
        blacklist_insert(&mut failed, video_id, now);
        first
    }

    pub async fn mark_web_remix_failed(&self, video_id: &str) {
        blacklist_insert(&mut *self.web_remix_failed.lock().await, video_id, Instant::now());
    }

    pub async fn resolve(
        &self,
        video_id: &str,
        is_upload: bool,
        quality: AudioQuality,
        disabled: &HashSet<String>,
    ) -> Result<PlaybackData, ResolveError> {
        let prefer_high = matches!(quality, AudioQuality::High | AudioQuality::Auto);
        let logged_in = self.it.is_logged_in();
        let visitor = self.it.visitor_data();

        let order: &[&str] =
            if is_upload { &UPLOAD_FALLBACK_ORDER } else { &STREAM_FALLBACK_ORDER };
        let playlist_id = is_upload.then_some("MLPT");
        let sts = self.cipher.signature_timestamp().await;
        let main_client = self.clients.get(MAIN_CLIENT);
        let wants_pot = std::iter::once(MAIN_CLIENT)
            .chain(order.iter().copied())
            .filter(|k| !disabled.contains(*k))
            .any(|k| self.clients.get(k).is_some_and(|c| c.use_web_po_tokens));
        let session_pot_owned = match &visitor {
            Some(vd) if wants_pot => self.potoken.get_session_po_token(vd).await,
            _ => None,
        };
        let session_pot = session_pot_owned.as_deref();

        let mut main_resp = match main_client {
            Some(c) if !disabled.contains(MAIN_CLIENT) => {
                self.it.player(c, video_id, playlist_id, sts, session_pot).await.ok()
            }
            _ => None,
        };

        let mut main_key = MAIN_CLIENT;

        if logged_in && main_resp.as_ref().is_some_and(|r| r.playability_status.is_age_gated()) {
            if let Some(cc) = self.clients.get("WEB_CREATOR") {
                let cc_pot = if cc.use_web_po_tokens { session_pot } else { None };
                let cc_sts = if cc.use_signature_timestamp { sts } else { None };
                tracing::info!(video_id, "WEB_REMIX age/login-gated → retrying WEB_CREATOR");
                if let Ok(r) = self.it.player(cc, video_id, playlist_id, cc_sts, cc_pot).await {
                    main_resp = Some(r);
                    main_key = "WEB_CREATOR";
                }
            }
        }

        let main_ok = main_resp.as_ref().is_some_and(|r| r.playability_status.is_ok());
        if main_ok && main_key == MAIN_CLIENT {
            self.keep_video_reply(video_id, main_resp.as_ref().unwrap());
        }

        let mut login_wanted = false;
        if let Some(r) = main_resp.as_ref().filter(|_| !main_ok) {
            login_wanted = is_upload && r.playability_status.status == "LOGIN_REQUIRED";
            crate::import::note_playability(r.playability_status.reason.as_deref());
            tracing::debug!(
                client = main_key,
                status = %r.playability_status.status,
                reason = r.playability_status.reason.as_deref().unwrap_or(""),
                "not OK"
            );
        }
        let has_high = main_resp
            .as_ref()
            .and_then(|r| r.streaming_data.as_ref())
            .is_some_and(|s| s.adaptive_formats.iter().any(is_high));
        let mut audio_config_loudness = main_resp.as_ref().and_then(main_loudness);
        let main_ping = main_resp.as_ref().and_then(|r| playback_ping(r, main_key));

        let mut best: Option<Candidate> = None;

        let mut reached = main_resp.is_some();
        let mut upload_fallback: Option<Candidate> = None;
        let last_idx = order.len() as isize - 1;

        for idx in -1..=last_idx {
            let (key, resp): (String, PlayerResponse) = if idx == -1 {
                if !main_ok
                    || disabled.contains(MAIN_CLIENT)
                    || blacklist_blocks(
                        &*self.web_remix_failed.lock().await,
                        video_id,
                        Instant::now(),
                    )
                {
                    continue;
                }
                (MAIN_CLIENT.to_owned(), main_resp.clone().unwrap())
            } else {
                let key = order[idx as usize];
                if disabled.contains(key) {
                    continue;
                }
                let Some(client) = self.clients.get(key) else { continue };
                if client.login_required && !logged_in {
                    continue;
                }
                let client_pot = if client.use_web_po_tokens { session_pot } else { None };
                if client.use_web_po_tokens && client_pot.is_none() {
                    tracing::debug!(client = key, "no PoToken, skipping");
                    continue;
                }
                let client_sts = if client.use_signature_timestamp { sts } else { None };
                let answered =
                    self.it.player(client, video_id, playlist_id, client_sts, client_pot).await;
                reached |= answered.is_ok();
                match answered {
                    Ok(r) if r.playability_status.is_ok() => (key.to_owned(), r),
                    Ok(r) => {
                        if is_upload {
                            login_wanted |= r.playability_status.status == "LOGIN_REQUIRED";
                        }
                        crate::import::note_playability(r.playability_status.reason.as_deref());
                        tracing::debug!(
                            client = key,
                            status = %r.playability_status.status,
                            reason = r.playability_status.reason.as_deref().unwrap_or(""),
                            "not OK"
                        );
                        continue;
                    }
                    Err(e) => {
                        tracing::warn!(client = key, error = %e, "player call failed");
                        continue;
                    }
                }
            };

            let Some(streaming) = resp.streaming_data.as_ref() else { continue };
            let Some(expires) = streaming.expires_in_seconds else { continue };

            match resp.live() {
                Live::No => {}
                Live::NoManifest => {
                    tracing::debug!(client = %key, "live, but no HLS playlist from this client");
                    continue;
                }
                Live::Hls(manifest) => {
                    let client = self.clients.get(&key);
                    let mut url = manifest.to_owned();
                    if client.is_some_and(|c| c.use_web_po_tokens)
                        || NEEDS_N_TRANSFORM.contains(&key.as_str())
                    {
                        url = self.sign(url, client, video_id, visitor.as_deref()).await;
                        fn n(u: &str) -> Option<&str> {
                            crate::cipher::n_param_span(u).map(|(a, b)| &u[a..b])
                        }
                        if n(&url).is_some() && n(&url) == n(manifest) {
                            tracing::debug!(client = %key, "live: n challenge unsolved, next");
                            continue;
                        }
                    }
                    let headers = stream_headers(
                        client.map(|c| c.user_agent.clone()),
                        self.it.cookie(),
                        is_upload,
                    );
                    let Some(master) = self.fetch_manifest(&url, &headers).await else {
                        tracing::warn!(video_id, client = %key, "HLS playlist refused");
                        continue;
                    };
                    if let Some(variant) = pick_hls_variant(&master, quality) {
                        url = variant.to_owned();
                    }
                    let ping = main_ping.clone().or_else(|| playback_ping(&resp, &key));
                    return Ok(self.build(
                        video_id,
                        None,
                        url,
                        expires,
                        &key,
                        audio_config_loudness.or_else(|| main_loudness(&resp)),
                        &main_resp,
                        ping,
                        headers,
                    ));
                }
            }
            let Some(format) = find_format(streaming, quality) else { continue };
            if audio_config_loudness.is_none() {
                audio_config_loudness = main_loudness(&resp);
            }

            let Some(mut url) = self.find_url(format, video_id).await else {
                tracing::warn!(video_id, client = %key, itag = format.itag, "no stream URL (deciphering unavailable?)");
                continue;
            };

            let client = self.clients.get(&key);
            let needs_n = is_youtube_stream(&url)
                && (client.is_some_and(|c| c.use_web_po_tokens)
                    || NEEDS_N_TRANSFORM.contains(&key.as_str()));
            if needs_n {
                url = self.sign(url, client, video_id, visitor.as_deref()).await;
            }

            if prefer_high && !is_high(format) && has_high {
                if better(format, best.as_ref().map(|c| &c.format)) {
                    let ping = main_ping.clone().or_else(|| playback_ping(&resp, &key));
                    best =
                        Some(Candidate { format: format.clone(), url, expires, client: key, ping });
                }
                continue;
            }

            let headers =
                stream_headers(client.map(|c| c.user_agent.clone()), self.it.cookie(), is_upload);
            if self.validate_stream(&url, &headers, content_length(format)).await {
                let ping = main_ping.clone().or_else(|| playback_ping(&resp, &key));
                return Ok(self.build(
                    video_id,
                    Some(format),
                    url,
                    expires,
                    &key,
                    audio_config_loudness,
                    &main_resp,
                    ping,
                    headers,
                ));
            }

            if is_upload {
                if upload_fallback.is_none() {
                    tracing::info!(video_id, client = %key, "upload stream failed validation, trying the next login client");
                    let ping = main_ping.clone().or_else(|| playback_ping(&resp, &key));
                    upload_fallback =
                        Some(Candidate { format: format.clone(), url, expires, client: key, ping });
                }
                continue;
            }

            if needs_n {
                self.self_heal();
            }
        }

        if let Some(c) = best {
            let headers = self.headers_for(&c.client, is_upload);
            return Ok(self.build(
                video_id,
                Some(&c.format),
                c.url,
                c.expires,
                &c.client,
                audio_config_loudness,
                &main_resp,
                c.ping,
                headers,
            ));
        }

        if let Some(c) = upload_fallback {
            tracing::warn!(video_id, client = %c.client, "no upload stream passed validation, using the first anyway");
            self.self_heal();
            let headers = self.headers_for(&c.client, is_upload);
            return Ok(self.build(
                video_id,
                Some(&c.format),
                c.url,
                c.expires,
                &c.client,
                audio_config_loudness,
                &main_resp,
                c.ping,
                headers,
            ));
        }

        if is_upload {
            tracing::warn!(video_id, "no authenticated client could stream this upload");
            return Err(ResolveError::UploadUnavailable(video_id.to_owned()));
        }
        tracing::info!(video_id, "all InnerTube clients exhausted → rustypipe fallback");
        match rustypipe_fallback::resolve(video_id, prefer_high).await {
            Ok(c) if !self.validate_stream(&c.url, &HashMap::new(), Some(c.size)).await => {
                tracing::warn!(video_id, "rustypipe URL serves only its first MiB, not playable");
                Err(nothing_played(video_id, logged_in, login_wanted, true, is_upload))
            }
            Ok(c) => Ok(PlaybackData {
                video_id: video_id.to_owned(),
                stream_url: c.url,
                itag: c.itag as i64,
                headers: std::collections::HashMap::new(),
                expires_in_seconds: c.expires_in_seconds as i64,
                loudness_db: c.loudness_db.map(|f| f as f64),
                playback_ping: None,
                title: c.title,
                artists: None,
                duration: c.duration_secs.map(|s| s.to_string()),
                thumbnail: None,
                is_video: None,
                is_episode: None,
                live: false,
                stream_client: "rustypipe".to_owned(),
                from_cache: false,
            }),
            Err(e) => {
                tracing::error!(video_id, error = %e, "rustypipe fallback failed");

                let reached = reached || e.answered();
                Err(nothing_played(video_id, logged_in, login_wanted, reached, is_upload))
            }
        }
    }

    pub async fn resolve_video(
        &self,
        video_id: &str,
        max_height: i32,
        disabled: &HashSet<String>,
    ) -> Option<String> {
        let failed =
            self.video_failed.lock().is_ok_and(|m| blacklist_blocks(&m, video_id, Instant::now()));
        let order = if failed { ["VISIONOS", MAIN_CLIENT] } else { [MAIN_CLIENT, "VISIONOS"] };
        for key in order {
            if disabled.contains(key) {
                continue;
            }
            let url = if key == MAIN_CLIENT {
                self.web_remix_video(video_id, max_height).await
            } else {
                self.direct_video(key, video_id, max_height).await
            };
            if let Some(url) = url {
                tracing::debug!(video_id, client = key, "video: resolved");
                return Some(url);
            }
        }
        tracing::debug!(video_id, "video: no usable format");
        None
    }

    fn keep_video_reply(&self, video_id: &str, resp: &PlayerResponse) {
        let is_video = resp.video_details.as_ref().and_then(|v| v.is_music_video());
        let Some(sd) = resp.streaming_data.as_ref().filter(|_| is_video == Some(true)) else {
            return;
        };
        let Some(secs) = sd.expires_in_seconds.and_then(|s| u64::try_from(s).ok()) else { return };
        let Ok(mut kept) = self.video_replies.lock() else { return };
        if kept.len() >= 8 {
            kept.clear();
        }
        kept.insert(video_id.to_owned(), (Instant::now() + Duration::from_secs(secs), sd.clone()));
    }

    async fn web_remix_video(&self, video_id: &str, max_height: i32) -> Option<String> {
        let client = self.clients.get(MAIN_CLIENT)?;
        let visitor = self.it.visitor_data();
        let kept = self.video_replies.lock().ok().and_then(|mut m| m.remove(video_id));
        let sd = match kept.filter(|(until, _)| *until > Instant::now()) {
            Some((_, sd)) => sd,
            None => {
                let sts = self.cipher.signature_timestamp().await;
                let pot = match &visitor {
                    Some(vd) => self.potoken.get_session_po_token(vd).await,
                    None => None,
                };
                let resp =
                    self.it.player(client, video_id, None, sts, pot.as_deref()).await.ok()?;
                if !resp.playability_status.is_ok() {
                    crate::import::note_playability(resp.playability_status.reason.as_deref());
                    tracing::debug!(video_id, status = %resp.playability_status.status, "video: WEB_REMIX not OK");
                    return None;
                }
                resp.streaming_data?
            }
        };
        let format = find_video_format(&sd, max_height)?;
        let url = self.find_url(format, video_id).await?;
        let url = self.sign(url, Some(client), video_id, visitor.as_deref()).await;
        if !self.validate_stream(&url, &HashMap::new(), content_length(format)).await {
            tracing::debug!(video_id, itag = format.itag, "video: WEB_REMIX URL refused");
            return None;
        }
        Some(url)
    }

    async fn direct_video(&self, key: &str, video_id: &str, max_height: i32) -> Option<String> {
        let client = self.clients.get(key)?;
        let resp = match self.it.player(client, video_id, None, None, None).await {
            Ok(r) => r,
            Err(e) => {
                tracing::debug!(video_id, client = key, error = %e, "video: /player failed");
                return None;
            }
        };
        if !resp.playability_status.is_ok() {
            crate::import::note_playability(resp.playability_status.reason.as_deref());
            tracing::debug!(
                video_id,
                client = key,
                reason = resp.playability_status.reason.as_deref().unwrap_or(""),
                "video: not OK"
            );
            return None;
        }
        let sd = resp.streaming_data.as_ref()?;
        find_video_format(sd, max_height).and_then(|f| f.direct_url()).map(str::to_owned)
    }

    async fn sign(
        &self,
        url: String,
        client: Option<&YouTubeClient>,
        video_id: &str,
        visitor: Option<&str>,
    ) -> String {
        let mut url = self.cipher.transform_n_param_in_url(&url).await;
        if client.is_some_and(|c| c.use_web_po_tokens) {
            if let Some(vd) = visitor {
                if let Some(pot) = self.potoken.get_streaming_po_token(video_id, vd).await {
                    url = with_pot(&url, &pot);
                }
            }
        }
        url
    }

    async fn find_url(&self, format: &Format, video_id: &str) -> Option<String> {
        if let Some(u) = format.direct_url() {
            return Some(u.to_owned());
        }
        let cipher = format.cipher_string()?;
        self.cipher.deobfuscate_stream_url(cipher, video_id).await
    }

    async fn validate_stream(
        &self,
        url: &str,
        headers: &HashMap<String, String>,
        content_length: Option<u64>,
    ) -> bool {
        let req = match content_length.filter(|n| *n > 0).filter(|_| is_youtube_stream(url)) {
            Some(len) => crate::http::client()
                .get(url)
                .header("Range", format!("bytes={}-{}", len.saturating_sub(256), len - 1))
                .header("Accept-Encoding", "identity"),
            None => crate::http::client().head(url),
        };

        let mut req = req.timeout(Duration::from_secs(10));
        for (k, v) in headers {
            req = req.header(k, v);
        }
        matches!(req.send().await, Ok(r) if r.status().is_success())
    }

    async fn fetch_manifest(&self, url: &str, headers: &HashMap<String, String>) -> Option<String> {
        let mut req = crate::http::client().get(url).timeout(Duration::from_secs(10));
        for (k, v) in headers {
            req = req.header(k, v);
        }
        let r = req.send().await.ok().filter(|r| r.status().is_success())?;
        r.text().await.ok()
    }

    fn self_heal(&self) {
        if !claim_heal() {
            tracing::debug!("self-heal ran recently, not repeating it");
            return;
        }
        let cipher = self.cipher.clone();
        let potoken = self.potoken.clone();
        let failed = self.web_remix_failed.clone();
        tauri::async_runtime::spawn(async move {
            potoken.invalidate_session_token().await;
            if cipher.on_stream_rejected().await {
                failed.lock().await.clear();
            }
        });
    }

    pub(crate) fn headers_for(&self, client: &str, is_upload: bool) -> HashMap<String, String> {
        stream_headers(
            self.clients.get(client).map(|c| c.user_agent.clone()),
            self.it.cookie(),
            is_upload,
        )
    }

    #[allow(clippy::too_many_arguments)]
    fn build(
        &self,
        video_id: &str,
        format: Option<&Format>,
        url: String,
        expires: i64,
        client: &str,
        loudness: Option<f64>,
        main_resp: &Option<PlayerResponse>,
        ping: Option<PlaybackPing>,
        headers: HashMap<String, String>,
    ) -> PlaybackData {
        let vd = main_resp.as_ref().and_then(|r| r.video_details.as_ref());
        let video_type = vd.and_then(|v| v.music_video_type.as_deref());
        let live = format.is_none();
        let itag = format.map_or(0, |f| f.itag as i64);
        tracing::info!(video_id, client, itag, live, video_type, "resolved stream");
        PlaybackData {
            video_id: video_id.to_owned(),
            stream_url: url,
            itag,
            headers,
            expires_in_seconds: expires,
            loudness_db: format.and_then(|f| f.loudness_db).or(loudness),
            playback_ping: ping,
            title: vd.and_then(|v| v.title.clone()),
            artists: vd.and_then(|v| v.author.clone()),
            duration: if live { None } else { vd.and_then(|v| v.length_seconds.clone()) },
            thumbnail: main_resp.as_ref().and_then(best_thumbnail),
            is_video: vd.and_then(|v| v.is_music_video()),
            is_episode: vd.and_then(|v| v.is_podcast_episode()),
            live,
            stream_client: client.to_owned(),
            from_cache: false,
        }
    }
}

fn content_length(f: &Format) -> Option<u64> {
    f.content_length.as_deref()?.parse::<u64>().ok().filter(|n| *n > 0)
}

pub(crate) fn is_youtube_stream(url: &str) -> bool {
    reqwest::Url::parse(url)
        .ok()
        .and_then(|u| {
            u.host_str().map(|h| h.ends_with(".googlevideo.com") || h.ends_with(".c.youtube.com"))
        })
        .unwrap_or(false)
}

fn with_pot(url: &str, pot: &str) -> String {
    if url.contains("/api/manifest/") {
        let at = ["/playlist/index.m3u8", "/file/index.m3u8", "?"]
            .iter()
            .find_map(|tail| url.find(tail))
            .unwrap_or(url.len());
        return format!("{}/pot/{pot}{}", url[..at].trim_end_matches('/'), &url[at..]);
    }
    let sep = if url.contains('?') { '&' } else { '?' };
    format!("{url}{sep}pot={}", urlencoding::encode(pot))
}

fn stream_headers(
    ua: Option<String>,
    cookie: Option<String>,
    is_upload: bool,
) -> HashMap<String, String> {
    let mut headers = HashMap::new();
    if let Some(ua) = ua {
        headers.insert("User-Agent".to_owned(), ua);
    }
    if is_upload {
        if let Some(cookie) = cookie {
            headers.insert("Cookie".to_owned(), cookie);
        }
    }
    headers
}

fn nothing_played(
    video_id: &str,
    logged_in: bool,
    login_wanted: bool,
    reached: bool,
    is_upload: bool,
) -> ResolveError {
    if !reached {
        return ResolveError::Unreachable(video_id.to_owned());
    }
    if is_upload && login_wanted && !logged_in {
        ResolveError::SignInRequired(video_id.to_owned())
    } else {
        ResolveError::AllClientsFailed(video_id.to_owned())
    }
}

fn is_high(f: &Format) -> bool {
    f.audio_quality.as_deref() == Some("AUDIO_QUALITY_HIGH")
}

fn better(a: &Format, b: Option<&Format>) -> bool {
    let Some(b) = b else { return true };
    let rank = |f: &Format| match f.audio_quality.as_deref() {
        Some("AUDIO_QUALITY_HIGH") => 3,
        Some("AUDIO_QUALITY_MEDIUM") => 2,
        Some("AUDIO_QUALITY_LOW") => 1,
        _ => 0u8,
    };
    let codec = |f: &Format| {
        if f.mime_type.contains("opus") {
            2
        } else if f.mime_type.contains("mp4a") {
            1
        } else {
            0u8
        }
    };
    (rank(a), a.audio_channels.unwrap_or(2), codec(a), a.bitrate)
        > (rank(b), b.audio_channels.unwrap_or(2), codec(b), b.bitrate)
}

fn main_loudness(resp: &PlayerResponse) -> Option<f64> {
    resp.player_config.as_ref().and_then(|c| c.audio_config.as_ref()).and_then(|a| a.loudness_db)
}

fn playback_ping(resp: &PlayerResponse, client: &str) -> Option<PlaybackPing> {
    let url = resp
        .playback_tracking
        .as_ref()
        .and_then(|t| t.videostats_playback_url.as_ref())
        .and_then(|b| b.base_url.clone())?;
    Some(PlaybackPing { url, client: client.to_owned() })
}

fn best_thumbnail(resp: &PlayerResponse) -> Option<String> {
    resp.video_details
        .as_ref()
        .and_then(|v| v.thumbnail.as_ref())
        .and_then(|t| t.thumbnails.last())
        .map(|t| t.url.clone())
}

#[cfg(test)]
mod tests {
    use super::{
        blacklist_blocks, blacklist_insert, claim_heal, content_length, is_youtube_stream,
        nothing_played, stream_headers, with_pot, ResolveError, WEB_REMIX_BLACKLIST_TTL,
    };
    use std::collections::HashMap;
    use std::time::{Duration, Instant};


    #[test]
    fn both_of_youtubes_stream_hosts_count_and_nothing_else_does() {
        assert!(is_youtube_stream("https://rr5---sn-abc.googlevideo.com/videoplayback?n=x"));
        assert!(is_youtube_stream("https://rr2---sn-2onja5-5i.c.youtube.com/videoplayback?n=x"));
        assert!(!is_youtube_stream("https://www.podtrac.com/pts/redirect.mp3/x.mp3"));
        assert!(!is_youtube_stream("https://evil.com/googlevideo.com/videoplayback"));
        assert!(!is_youtube_stream("https://evil.com/rr2---sn-x.c.youtube.com/videoplayback"));
        assert!(!is_youtube_stream("https://www.youtube.com/watch?v=x"));
        assert!(!is_youtube_stream("/home/me/song.flac"));
    }

    #[test]
    fn the_web_remix_bar_expires_and_stays_bounded() {
        let now = Instant::now();
        let mut map = HashMap::new();

        blacklist_insert(&mut map, "fresh", now);
        assert!(blacklist_blocks(&map, "fresh", now), "a fresh failure bars WEB_REMIX");
        assert!(!blacklist_blocks(&map, "never-failed", now));

        let later = now + WEB_REMIX_BLACKLIST_TTL + Duration::from_secs(1);
        assert!(!blacklist_blocks(&map, "fresh", later));

        blacklist_insert(&mut map, "other", later);
        assert_eq!(map.len(), 1);
        assert!(map.contains_key("other"));
    }

    #[test]
    fn the_pot_goes_in_a_playlist_path_and_a_file_query() {
        let m = "https://manifest.googlevideo.com/api/manifest/hls_variant/ei/E/n/X/playlist/index.m3u8";
        assert_eq!(
            with_pot(m, "T-k_n"),
            "https://manifest.googlevideo.com/api/manifest/hls_variant/ei/E/n/X/pot/T-k_n/playlist/index.m3u8"
        );
        assert_eq!(
            with_pot("https://manifest.googlevideo.com/api/manifest/hls_variant/ei/E/", "T"),
            "https://manifest.googlevideo.com/api/manifest/hls_variant/ei/E/pot/T"
        );
        assert_eq!(
            with_pot("https://r1.googlevideo.com/videoplayback?a=1", "T="),
            "https://r1.googlevideo.com/videoplayback?a=1&pot=T%3D"
        );
    }

    #[test]
    fn only_an_upload_carries_the_cookie() {
        let ua = || Some("UA/1".to_owned());
        let cookie = || Some("SAPISID=secret".to_owned());

        let up = stream_headers(ua(), cookie(), true);
        assert_eq!(up.get("User-Agent").map(String::as_str), Some("UA/1"));
        assert_eq!(up.get("Cookie").map(String::as_str), Some("SAPISID=secret"));

        let ordinary = stream_headers(ua(), cookie(), false);
        assert_eq!(ordinary.get("User-Agent").map(String::as_str), Some("UA/1"));
        assert!(!ordinary.contains_key("Cookie"), "an ordinary stream must not send the cookie");
        assert!(!stream_headers(ua(), None, true).contains_key("Cookie"));
    }

    #[test]
    fn nothing_played_prefers_unreachable_over_a_verdict() {
        for (logged_in, login_wanted) in
            [(false, true), (false, false), (true, true), (true, false)]
        {
            assert!(
                matches!(
                    nothing_played("v", logged_in, login_wanted, false, false),
                    ResolveError::Unreachable(_)
                ),
                "an outage must never read as a verdict on the track"
            );
        }
    }

    #[test]
    fn nothing_played_keeps_its_old_answers_when_youtube_answered() {
        assert!(matches!(nothing_played("v", false, true, true, true), ResolveError::SignInRequired(_)));
        for (logged_in, login_wanted) in [(false, false), (true, true), (true, false)] {
            assert!(matches!(
                nothing_played("v", logged_in, login_wanted, true, false),
                ResolveError::AllClientsFailed(_)
            ));
        }
    }

    #[test]
    fn only_the_systemic_errors_affect_every_track() {
        let v = || "v".to_owned();
        assert!(
            ResolveError::Unreachable(v()).affects_every_track(),
            "an outage would walk the queue and delete rows"
        );
        assert!(
            ResolveError::SignInRequired(v()).affects_every_track(),
            "every anonymous track fails the same way until the user signs in"
        );
        assert!(
            !ResolveError::AllClientsFailed(v()).affects_every_track(),
            "an unavailable video must still be skipped, or the queue stalls on it"
        );
        assert!(
            !ResolveError::UploadUnavailable(v()).affects_every_track(),
            "a mixed queue must skip past a failed upload to the ordinary tracks"
        );
        assert!(
            !ResolveError::LocalMissing(v()).affects_every_track(),
            "a deleted local file must keep leaving the queue"
        );
    }

    #[test]
    fn content_length_reads_only_a_real_length() {
        let fmt = |len: &str| -> super::Format {
            let mut v = serde_json::json!({ "itag": 251, "mimeType": "audio/webm" });
            if !len.is_empty() {
                v["contentLength"] = len.into();
            }
            serde_json::from_value(v).unwrap()
        };
        assert_eq!(content_length(&fmt("4194304")), Some(4194304));
        assert_eq!(
            content_length(&fmt("0")),
            None,
            "a zero-length enclosure has no tail to probe, so it must fall back to the HEAD"
        );
        assert_eq!(content_length(&fmt("")), None);
        assert_eq!(content_length(&fmt("not a number")), None);
    }

    #[test]
    fn claim_heal_allows_one_and_then_holds_the_door() {
        assert!(claim_heal());
        assert!(
            !claim_heal(),
            "a burst of identical probe failures must cost one heal, not one heal per track"
        );
    }
}
