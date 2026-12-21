use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, RwLock};
use std::time::Duration;

use reqwest::header::{HeaderMap, HeaderName, HeaderValue, SET_COOKIE};
use serde::Serialize;
use sha1::{Digest, Sha1};
use tokio::sync::{watch, Notify};

use crate::blocklist::BlockList;
use crate::clients::YouTubeClient;
use crate::models::context::Locale;

pub const BASE_URL: &str = "https://music.youtube.com/youtubei/v1/";
pub const ORIGIN: &str = "https://music.youtube.com";
pub const REFERER: &str = "https://music.youtube.com/";
pub const SW_JS_DATA_URL: &str = "https://music.youtube.com/sw.js_data";

pub const YOUTUBE_BASE_URL: &str = "https://www.youtube.com/youtubei/v1/";
pub const YOUTUBE_ORIGIN: &str = "https://www.youtube.com";
pub const YOUTUBE_REFERER: &str = "https://www.youtube.com/";
pub const HEAL_TIMEOUT: Duration = Duration::from_secs(90);

tokio::task_local! {
    static NO_HEALING: ();
}

pub async fn without_healing<F: std::future::Future>(f: F) -> F::Output {
    NO_HEALING.scope((), f).await
}

#[derive(Debug, thiserror::Error)]
pub enum Error {
    #[error("http: {0}")]
    Http(#[from] reqwest::Error),
    #[error("json: {0}")]
    Json(#[from] serde_json::Error),
    #[error("visitorData not found in sw.js_data")]
    VisitorDataNotFound,
    #[error("Your YouTube Music session expired — open the account menu and sign in again.")]
    SessionExpired,
    #[error("This track is already in the playlist.")]
    AlreadyInPlaylist,
    #[error("Only the playlist's owner can add songs to it.")]
    PlaylistNotEditable,
    #[error("The request may have reached YouTube.")]
    WriteUncertain,
    #[error("The signed-in account changed.")]
    AccountChanged,
    #[error("YouTube did not accept that action.")]
    ActionRejected,
    #[error(
        "YouTube Music only allows custom playlist art on accounts with a verified phone number."
    )]
    CoverRefused,
    #[error("{0}")]
    Other(String),
}

impl Error {
    pub fn is_not_found(&self) -> bool {
        matches!(self, Error::Http(e) if e.status().is_some_and(|s| s.as_u16() == 404))
    }
}

#[allow(dead_code)]
pub(crate) fn enum_like(s: &str) -> Option<&str> {
    (s.len() <= 64 && s.bytes().all(|b| b.is_ascii_uppercase() || b.is_ascii_digit() || b == b'_'))
        .then_some(s)
}

#[derive(Debug, Clone, Default)]
pub struct Session {
    pub locale: Locale,
    pub visitor_data: Option<String>,
    pub data_sync_id: Option<String>,
    pub cookie: Option<String>,
}

impl Session {
    fn sapisid(&self) -> Option<String> {
        self.cookie.as_deref().and_then(cookie_sapisid).map(str::to_owned)
    }
}

pub fn cookie_sapisid(cookie: &str) -> Option<&str> {
    cookie.split(';').find_map(|kv| {
        let (k, v) = kv.split_once('=')?;
        matches!(k.trim(), "SAPISID" | "__Secure-3PAPISID").then(|| v.trim())
    })
}

pub(crate) fn merge_set_cookie(cookie: &str, set_cookie: &[&str]) -> Option<String> {
    let mut jar: Vec<(String, String)> = cookie
        .split(';')
        .filter_map(|kv| kv.split_once('='))
        .map(|(k, v)| (k.trim().to_owned(), v.trim().to_owned()))
        .collect();
    let mut changed = false;
    for line in set_cookie {
        let pair = line.split(';').next().unwrap_or_default();
        let Some((name, value)) = pair.split_once('=') else { continue };
        let (name, value) = (name.trim(), value.trim());
        if name.is_empty() || value.is_empty() {
            continue;
        }
        match jar.iter_mut().find(|(n, _)| n == name) {
            Some(entry) if entry.1 == value => {}
            Some(entry) => {
                entry.1 = value.to_owned();
                changed = true;
            }
            None => {
                jar.push((name.to_owned(), value.to_owned()));
                changed = true;
            }
        }
    }
    changed.then(|| jar.iter().map(|(k, v)| format!("{k}={v}")).collect::<Vec<_>>().join("; "))
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
struct HealState {
    active: usize,
    completed: u64,
}

#[derive(Clone)]
pub struct InnerTube {
    http: reqwest::Client,
    session: Arc<RwLock<Session>>,
    hide_videos: Arc<AtomicBool>,
    blocked: Arc<RwLock<BlockList>>,
    session_rejected: Arc<Notify>,
    heal: Arc<watch::Sender<HealState>>,
    cookie_changed: Arc<Notify>,
    base_url: String,
}

impl InnerTube {
    pub fn new(session: Session, proxy: Option<&str>) -> Result<Self, Error> {
        let mut builder = reqwest::Client::builder()
            .connect_timeout(Duration::from_secs(30))
            .timeout(Duration::from_secs(60))
            .pool_idle_timeout(Duration::from_secs(300))
            .pool_max_idle_per_host(10);
        if let Some(p) = proxy {
            builder = builder.proxy(reqwest::Proxy::all(p)?);
        }

        #[cfg(test)]
        {
            builder = builder.no_proxy();
        }
        Ok(InnerTube {
            http: builder.build()?,
            session: Arc::new(RwLock::new(session)),
            hide_videos: Arc::new(AtomicBool::new(false)),
            blocked: Arc::new(RwLock::new(BlockList::default())),
            session_rejected: Arc::new(Notify::new()),
            heal: Arc::new(watch::Sender::new(HealState::default())),
            cookie_changed: Arc::new(Notify::new()),
            base_url: BASE_URL.to_owned(),
        })
    }

    #[cfg(test)]
    pub(crate) fn set_base_url(&mut self, url: &str) {
        self.base_url = url.to_owned();
    }

    pub fn session_rejected(&self) -> Arc<Notify> {
        self.session_rejected.clone()
    }

    pub fn cookie_changed(&self) -> Arc<Notify> {
        self.cookie_changed.clone()
    }

    pub(crate) fn reject_session(&self) -> Error {
        self.session_rejected.notify_one();
        Error::SessionExpired
    }

    fn absorb_cookies(&self, headers: &HeaderMap) {
        if headers.get(SET_COOKIE).is_none() {
            return;
        }
        let set_cookie: Vec<&str> =
            headers.get_all(SET_COOKIE).iter().filter_map(|v| v.to_str().ok()).collect();
        {
            let mut s = self.session.write().unwrap();
            let Some(merged) = s.cookie.as_deref().and_then(|c| merge_set_cookie(c, &set_cookie))
            else {
                return;
            };
            s.cookie = Some(merged);
        }

        let names: Vec<&str> = set_cookie
            .iter()
            .filter_map(|line| line.split(';').next()?.split_once('='))
            .map(|(name, _)| name.trim())
            .collect();
        tracing::debug!(cookies = ?names, "kept rotated cookies");
        self.cookie_changed.notify_one();
    }

    pub fn set_hide_videos(&self, on: bool) {
        self.hide_videos.store(on, Ordering::Relaxed);
    }

    pub(crate) fn hide_videos(&self) -> bool {
        self.hide_videos.load(Ordering::Relaxed)
    }

    pub fn set_blocked(&self, list: BlockList) {
        *self.blocked.write().unwrap() = list;
    }

    pub(crate) fn blocked(&self) -> std::sync::RwLockReadGuard<'_, BlockList> {
        self.blocked.read().unwrap()
    }

    pub fn is_logged_in(&self) -> bool {
        self.session.read().unwrap().cookie.is_some()
    }

    pub fn visitor_data(&self) -> Option<String> {
        self.session.read().unwrap().visitor_data.clone()
    }

    pub fn cookie(&self) -> Option<String> {
        self.session.read().unwrap().cookie.clone()
    }

    pub fn set_cookie(&self, cookie: Option<String>) {
        self.session.write().unwrap().cookie = cookie;
    }

    pub fn set_data_sync_id(&self, id: Option<String>) {
        self.session.write().unwrap().data_sync_id = id;
    }

    pub fn data_sync_id(&self) -> Option<String> {
        self.session.read().unwrap().data_sync_id.clone()
    }

    pub fn set_visitor_data(&self, vd: Option<String>) {
        self.session.write().unwrap().visitor_data = vd;
    }

    pub fn set_locale(&self, hl: &str) {
        if hl.is_empty() || !hl.chars().all(|c| c.is_ascii_alphanumeric() || c == '-') {
            tracing::warn!(hl, "ignoring an unusable locale");
            return;
        }
        self.session.write().unwrap().locale.hl = hl.to_owned();
    }

    pub(crate) fn context_for(&self, client: &YouTubeClient) -> crate::models::context::Context {
        let s = self.session.read().unwrap();
        let dsid = s.cookie.as_ref().and(s.data_sync_id.as_deref());
        client.to_context(&s.locale, s.visitor_data.as_deref(), dsid)
    }

    pub(crate) fn context_anonymous(
        &self,
        client: &YouTubeClient,
    ) -> crate::models::context::Context {
        let s = self.session.read().unwrap();
        client.to_context(&s.locale, s.visitor_data.as_deref(), None)
    }

    pub(crate) fn context_for_identity(
        &self,
        client: &YouTubeClient,
        data_sync_id: &str,
    ) -> crate::models::context::Context {
        let s = self.session.read().unwrap();
        let dsid = s.cookie.as_ref().map(|_| data_sync_id);
        client.to_context(&s.locale, s.visitor_data.as_deref(), dsid)
    }

    pub async fn post<B: Serialize>(
        &self,
        path: &str,
        client: &YouTubeClient,
        body: &B,
        set_login: bool,
    ) -> Result<serde_json::Value, Error> {
        self.post_inner(path, client, body, set_login, true, true).await
    }

    pub(crate) async fn post_no_heal<B: Serialize>(
        &self,
        path: &str,
        client: &YouTubeClient,
        body: &B,
        set_login: bool,
    ) -> Result<serde_json::Value, Error> {
        self.post_inner(path, client, body, set_login, false, true).await
    }

    #[allow(dead_code)]
    pub(crate) async fn post_write<B: Serialize>(
        &self,
        path: &str,
        client: &YouTubeClient,
        body: &B,
        set_login: bool,
    ) -> Result<serde_json::Value, Error> {
        match self.post_inner(path, client, body, set_login, true, false).await {
            Err(Error::Http(e)) if e.status().is_none() && !e.is_connect() && !e.is_builder() => {
                tracing::debug!(
                    timeout = e.is_timeout(),
                    decode = e.is_decode(),
                    "comment write outcome unknown"
                );
                Err(Error::WriteUncertain)
            }
            other => other,
        }
    }

    async fn post_inner<B: Serialize>(
        &self,
        path: &str,
        client: &YouTubeClient,
        body: &B,
        set_login: bool,
        heal: bool,
        retry: bool,
    ) -> Result<serde_json::Value, Error> {
        let sep = if path.contains('?') { '&' } else { '?' };
        let base = if self.base_url == BASE_URL {
            client.base_url()
        } else {
            &self.base_url
        };
        let url = format!("{base}{path}{sep}prettyPrint=false");
        let body = serde_json::to_vec(body)?;

        let mut delay = Duration::from_millis(500);
        let mut attempt = 0;
        let mut healed = false;

        loop {
            attempt += 1;

            let headers = self.headers(client, set_login);

            let res = self
                .http
                .post(&url)
                .headers(headers)
                .body(body.clone())
                .send()
                .await
                .and_then(|r| r.error_for_status());

            match res {
                Ok(resp) => {
                    self.absorb_cookies(resp.headers());
                    return Ok(resp.json().await?);
                }

                Err(e)
                    if retry
                        && attempt < 3
                        && (e.is_timeout() || e.is_connect() || e.is_request()) =>
                {
                    tracing::warn!(attempt, error = %e, "retrying InnerTube POST {path}");
                    tokio::time::sleep(delay).await;
                    delay *= 2;
                }

                Err(e)
                    if heal
                        && set_login
                        && client.login_supported
                        && self.is_logged_in()
                        && !healed
                        && !self.healing_suspended()
                        && e.status().is_some_and(|s| s == 401 || s == 403) =>
                {
                    healed = true;
                    tracing::warn!(status = ?e.status(), "InnerTube {path} rejected the session, healing");
                    self.wait_for_session_heal().await?;
                    tracing::info!("heal finished, retrying {path}");
                    continue;
                }

                Err(e)
                    if heal
                        && set_login
                        && client.login_supported
                        && self.is_logged_in()
                        && e.status().is_some_and(|s| s == 401 || s == 403) =>
                {
                    tracing::warn!(status = ?e.status(), "InnerTube {path} rejected the session");
                    return Err(self.reject_session());
                }
                Err(e) => return Err(e.into()),
            }
        }
    }

    pub(crate) async fn post_upload(
        &self,
        path: &str,
        client: &YouTubeClient,
        extra: &[(&'static str, String)],
        body: Vec<u8>,
    ) -> Result<(HeaderMap, Vec<u8>), Error> {
        let mut headers = self.headers(client, true);
        for (name, value) in extra {
            if let Ok(v) = HeaderValue::from_str(value) {
                headers.insert(HeaderName::from_static(name), v);
            }
        }

        if let Ok(v) = HeaderValue::from_str(&body.len().to_string()) {
            headers.insert(reqwest::header::CONTENT_LENGTH, v);
        }
        let origin = client.origin();
        let resp = self
            .http
            .post(format!("{origin}/{path}"))
            .headers(headers)
            .body(body)
            .send()
            .await?
            .error_for_status()?;
        let headers = resp.headers().clone();
        self.absorb_cookies(&headers);
        Ok((headers, resp.bytes().await?.to_vec()))
    }

    fn headers(&self, client: &YouTubeClient, set_login: bool) -> HeaderMap {
        let mut h = HeaderMap::new();
        let set = |h: &mut HeaderMap, k: &'static str, v: &str| {
            if let Ok(val) = HeaderValue::from_str(v) {
                h.insert(HeaderName::from_static(k), val);
            }
        };
        let origin = client.origin();
        let referer = client.referer();
        set(&mut h, "content-type", "application/json");
        set(&mut h, "accept", "application/json");
        set(&mut h, "x-goog-api-format-version", "1");
        set(&mut h, "x-youtube-client-name", &client.client_id);
        set(&mut h, "x-youtube-client-version", &client.client_version);
        set(&mut h, "x-origin", origin);
        set(&mut h, "referer", referer);
        set(&mut h, "user-agent", &client.user_agent);

        let s = self.session.read().unwrap();
        set(&mut h, "accept-language", &s.locale.accept_language());
        if let Some(vd) = &s.visitor_data {
            set(&mut h, "x-goog-visitor-id", vd);
        }

        if set_login && client.login_supported {
            if let Some(cookie) = &s.cookie {
                set(&mut h, "cookie", cookie);
                if let Some(sapisid) = s.sapisid() {
                    if let Ok(val) = HeaderValue::from_str(&sapisid_hash(&sapisid, origin)) {
                        h.insert(HeaderName::from_static("authorization"), val);
                    }
                }
            }
        }
        h
    }

    pub async fn fetch_visitor_data(&self) -> Result<String, Error> {
        let text = self.http.get(SW_JS_DATA_URL).send().await?.error_for_status()?.text().await?;
        parse_visitor_data(&text)
    }

    pub async fn register_playback(
        &self,
        client: &YouTubeClient,
        base_url: &str,
        cpn: &str,
        playlist_id: Option<&str>,
    ) -> Result<(), Error> {
        let url = build_playback_url(base_url, &client.client_name, cpn, playlist_id);
        let headers = self.headers(client, true);
        let resp = self.http.get(&url).headers(headers).send().await?.error_for_status()?;
        self.absorb_cookies(resp.headers());
        Ok(())
    }

    /// Fetch raw image/media bytes over the pooled `rustls-tls` HTTP client.
    pub async fn fetch_bytes(&self, url: &str) -> Result<Vec<u8>, Error> {
        let resp = self.http.get(url).send().await?.error_for_status()?;
        Ok(resp.bytes().await?.to_vec())
    }

    #[cfg(any(test, feature = "integration-tests"))]
    pub fn http(&self) -> &reqwest::Client {
        &self.http
    }

    pub(crate) async fn wait_for_session_heal(&self) -> Result<(), Error> {
        let mut heals = self.heal.subscribe();
        let start = *heals.borrow_and_update();

        self.session_rejected.notify_one();

        loop {
            let waited = tokio::time::timeout(HEAL_TIMEOUT, heals.changed()).await;
            if matches!(waited, Ok(Err(_))) {
                return Err(Error::SessionExpired);
            }
            let now = *heals.borrow_and_update();

            if now.active == 0 && now.completed > start.completed {
                return Ok(());
            }
            if waited.is_err() && now.active == 0 {
                tracing::warn!("no answer from the session healer within {HEAL_TIMEOUT:?}");
                return Err(Error::SessionExpired);
            }
            if waited.is_err() {
                tracing::debug!("heal still running past {HEAL_TIMEOUT:?}, keeping the wait");
            }
        }
    }

    pub fn begin_heal(&self) -> Healing {
        self.heal.send_modify(|s| s.active += 1);
        Healing(self.heal.clone())
    }

    pub(crate) fn healing_suspended(&self) -> bool {
        NO_HEALING.try_with(|()| ()).is_ok()
    }
}

pub struct Healing(Arc<watch::Sender<HealState>>);

impl Drop for Healing {
    fn drop(&mut self) {
        self.0.send_modify(|s| {
            s.active -= 1;
            s.completed += 1;
        });
    }
}

fn build_playback_url(
    base_url: &str,
    client_name: &str,
    cpn: &str,
    playlist_id: Option<&str>,
) -> String {
    let sep = if base_url.contains('?') { '&' } else { '?' };
    let mut url = format!(
        "{base_url}{sep}c={}&cpn={}&ver=2",
        urlencoding::encode(client_name),
        urlencoding::encode(cpn),
    );
    if let Some(list) = playlist_id {
        let enc = urlencoding::encode(list);
        url.push_str(&format!("&list={enc}&referrer={enc}"));
    }
    url
}

const CPN_CHARS: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
pub fn generate_cpn() -> String {
    use std::sync::atomic::{AtomicU64, Ordering};
    static COUNTER: AtomicU64 = AtomicU64::new(0);
    let nanos = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_nanos() as u64)
        .unwrap_or(0);
    let bump = COUNTER.fetch_add(1, Ordering::Relaxed).wrapping_mul(0x9E37_79B9_7F4A_7C15);
    let mut state = (nanos ^ bump).wrapping_add(0x1234_567);
    if state == 0 {
        state = 0xDEAD_BEEF;
    }
    let mut out = String::with_capacity(16);
    for _ in 0..16 {
        state ^= state << 13;
        state ^= state >> 7;
        state ^= state << 17;
        out.push(CPN_CHARS[(state & 63) as usize] as char);
    }
    out
}

pub fn sapisid_hash(sapisid: &str, origin: &str) -> String {
    let epoch = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    format!("SAPISIDHASH {epoch}_{}", sha1_hex(&format!("{epoch} {sapisid} {origin}")))
}

fn sha1_hex(input: &str) -> String {
    let mut hasher = Sha1::new();
    hasher.update(input.as_bytes());
    hex::encode(hasher.finalize())
}

fn parse_visitor_data(body: &str) -> Result<String, Error> {
    let json_start = body.find('[').ok_or(Error::VisitorDataNotFound)?;
    let value: serde_json::Value = serde_json::from_str(&body[json_start..])?;
    let arr = value
        .get(0)
        .and_then(|v| v.get(2))
        .and_then(|v| v.as_array())
        .ok_or(Error::VisitorDataNotFound)?;
    arr.iter()
        .filter_map(|v| v.as_str())
        .find(|s| s.starts_with("Cgt") || s.starts_with("Cgs"))
        .map(str::to_owned)
        .ok_or(Error::VisitorDataNotFound)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sha1_known_vector() {
        assert_eq!(sha1_hex("abc"), "a9993e364706816aba3e25717850c26c9cd0d89d");
    }

    #[test]
    fn sapisid_hash_shape() {
        let h = sapisid_hash("MYSAPISID", ORIGIN);
        assert!(h.starts_with("SAPISIDHASH "));
        let rest = &h["SAPISIDHASH ".len()..];
        let (epoch, hash) = rest.split_once('_').unwrap();
        assert!(epoch.parse::<u64>().is_ok());
        assert_eq!(hash.len(), 40); // sha1 hex
    }

    #[test]
    fn parse_visitor_data_from_blob() {
        let blob = r#")]}'
[["wrs","x",["junk","CgtABCDEFG1234567%3D%3D","more"]],null]"#;
        assert_eq!(parse_visitor_data(blob).unwrap(), "CgtABCDEFG1234567%3D%3D");
    }

    #[test]
    fn playback_url_appends_params() {
        let u = build_playback_url(
            "https://s.youtube.com/api/stats/playback?cl=1&docid=abc",
            "WEB_REMIX",
            "CPN1234567890AB",
            Some("RDAMVMxyz"),
        );
        assert!(u.contains("?cl=1&docid=abc&c=WEB_REMIX&cpn=CPN1234567890AB&ver=2"));
        assert!(u.contains("&list=RDAMVMxyz&referrer=RDAMVMxyz"));
        let u2 = build_playback_url("https://s.youtube.com/x", "IOS", "abc", None);
        assert_eq!(u2, "https://s.youtube.com/x?c=IOS&cpn=abc&ver=2");
    }

    #[test]
    fn cpn_is_16_url_safe_chars() {
        let cpn = generate_cpn();
        assert_eq!(cpn.len(), 16);
        assert!(cpn.bytes().all(|b| CPN_CHARS.contains(&b)));
        assert_ne!(generate_cpn(), generate_cpn());
    }

    #[test]
    fn on_behalf_of_user_needs_a_cookie() {
        let clients = crate::clients::Clients::bundled();
        let web = clients.get(crate::clients::METADATA_CLIENT).unwrap();
        let session = Session { data_sync_id: Some("abc123".into()), ..Default::default() };

        let it = InnerTube::new(session, None).unwrap();
        assert_eq!(it.context_for(web).user.on_behalf_of_user, None, "no cookie ⇒ no obo (401)");

        it.set_cookie(Some("SAPISID=secret".into()));
        assert_eq!(it.context_for(web).user.on_behalf_of_user.as_deref(), Some("abc123"));
    }

    #[test]
    fn anonymous_context_carries_no_account() {
        let clients = crate::clients::Clients::bundled();
        let web = clients.get(crate::clients::METADATA_CLIENT).unwrap();
        let session = Session {
            cookie: Some("SAPISID=secret".into()),
            data_sync_id: Some("abc123".into()),
            visitor_data: Some("visitor".into()),
            ..Default::default()
        };
        let it = InnerTube::new(session, None).unwrap();
        let ctx = it.context_anonymous(web);
        assert_eq!(ctx.user.on_behalf_of_user, None);
        assert_eq!(ctx.client.visitor_data.as_deref(), Some("visitor"), "still a session, no user");
    }

    #[test]
    fn identity_validation_context_does_not_mutate_the_committed_session() {
        let clients = crate::clients::Clients::bundled();
        let web = clients.get(crate::clients::METADATA_CLIENT).unwrap();
        let session = Session {
            cookie: Some("SAPISID=secret".into()),
            data_sync_id: Some("committed-id".into()),
            ..Default::default()
        };
        let it = InnerTube::new(session, None).unwrap();

        assert_eq!(
            it.context_for_identity(web, "candidate-id").user.on_behalf_of_user.as_deref(),
            Some("candidate-id")
        );
        assert_eq!(it.context_for(web).user.on_behalf_of_user.as_deref(), Some("committed-id"));
    }

    #[tokio::test]
    async fn a_write_is_sent_once_and_a_lost_answer_is_uncertain() {
        let server = crate::test_server::MockServer::start(|_| (0, String::new())); // hang up
        let it = signed_in_against(&server);
        let clients = crate::clients::Clients::bundled();
        let web = clients.get(crate::clients::METADATA_CLIENT).unwrap();

        let got = it.post_write("comment/x", web, &serde_json::json!({}), true).await;
        assert!(matches!(got, Err(Error::WriteUncertain)), "{got:?}");
        assert_eq!(server.requests().len(), 1, "exactly one request, no retry");

        let before = server.requests().len();
        let _ = it.post("comment/x", web, &serde_json::json!({}), true).await;
        assert!(server.requests().len() - before > 1, "post() was expected to retry");
    }

    #[tokio::test]
    async fn only_an_unknown_outcome_is_uncertain() {
        let clients = crate::clients::Clients::bundled();
        let web = clients.get(crate::clients::METADATA_CLIENT).unwrap();

        let refused = crate::test_server::MockServer::start(|_| (500, "{}".into()));
        let it = signed_in_against(&refused);
        let got = it.post_write("comment/x", web, &serde_json::json!({}), true).await;
        assert!(matches!(got, Err(Error::Http(_))), "a 500 is a plain failure: {got:?}");
        assert_eq!(refused.requests().len(), 1);

        let garbled = crate::test_server::MockServer::start(|_| (200, "not json".into()));
        let it = signed_in_against(&garbled);
        let got = it.post_write("comment/x", web, &serde_json::json!({}), true).await;
        assert!(matches!(got, Err(Error::WriteUncertain)), "accepted but unreadable: {got:?}");

        let ok = crate::test_server::MockServer::start(|_| (200, r#"{"ok":1}"#.into()));
        let it = signed_in_against(&ok);
        assert!(it.post_write("comment/x", web, &serde_json::json!({}), true).await.is_ok());

        let dead = {
            let l = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
            format!("http://{}/youtubei/v1/", l.local_addr().unwrap())
        };
        let mut it = signed_in_against(&ok);
        it.set_base_url(&dead);
        let got = it.post_write("comment/x", web, &serde_json::json!({}), true).await;
        assert!(matches!(got, Err(Error::Http(_))), "a connect failure sent nothing: {got:?}");
    }

    #[tokio::test]
    async fn a_404_is_not_found_and_other_failures_are_not() {
        let clients = crate::clients::Clients::bundled();
        let web = clients.get(crate::clients::METADATA_CLIENT).unwrap();
        for (status, gone) in [(404, true), (400, false), (403, false), (500, false)] {
            let server = crate::test_server::MockServer::start(move |_| (status, "{}".into()));
            let it = signed_in_against(&server);
            let got = it.post_write("comment/x", web, &serde_json::json!({}), false).await;
            let err = got.expect_err("a non-2xx is an error");
            assert_eq!(err.is_not_found(), gone, "{status}: {err:?}");
        }
        assert!(!Error::ActionRejected.is_not_found() && !Error::WriteUncertain.is_not_found());
    }

    #[test]
    fn sapisid_extracted_from_cookie() {
        let s = Session {
            cookie: Some("FOO=bar; SAPISID=secret123; OTHER=x".into()),
            ..Default::default()
        };
        assert_eq!(s.sapisid().as_deref(), Some("secret123"));
    }

    #[tokio::test]
    async fn only_the_end_of_a_heal_releases_a_waiter_not_a_cookie_write() {
        tokio::time::pause();
        let it = InnerTube::new(Session::default(), None).unwrap();
        let healer = it.clone();
        let waiter = it.clone();

        let waiting = tokio::spawn(async move { waiter.wait_for_session_heal().await });
        it.session_rejected.notified().await;

        let heal = healer.begin_heal();
        healer.set_cookie(Some("SAPISID=healed".into()));
        tokio::task::yield_now().await;
        assert!(!waiting.is_finished(), "a cookie write is not the end of a heal");

        drop(heal);
        waiting.await.unwrap().expect("the heal ended, so the waiter must be released");
        assert_eq!(it.cookie().as_deref(), Some("SAPISID=healed"));
    }

    #[tokio::test]
    async fn overlapping_heals_release_the_waiter_only_once_the_last_one_ends() {
        tokio::time::pause();
        let it = InnerTube::new(Session::default(), None).unwrap();
        let healer = it.clone();
        let waiter = it.clone();

        let waiting = tokio::spawn(async move { waiter.wait_for_session_heal().await });
        it.session_rejected.notified().await;

        let first = healer.begin_heal();
        let second = healer.begin_heal();
        drop(first);
        tokio::task::yield_now().await;
        assert!(!waiting.is_finished(), "the second heal is still running");

        drop(second);
        assert!(waiting.await.unwrap().is_ok());
    }

    #[tokio::test]
    async fn a_heal_that_re_minted_nothing_still_releases_the_waiter() {
        tokio::time::pause();
        let it = InnerTube::new(Session::default(), None).unwrap();
        let healer = it.clone();
        tokio::spawn(async move {
            healer.session_rejected.notified().await;
            drop(healer.begin_heal());
        });

        let start = tokio::time::Instant::now();
        assert!(it.wait_for_session_heal().await.is_ok());
        assert!(start.elapsed() < HEAL_TIMEOUT, "released by the healer, not by the timeout");
    }

    #[tokio::test]
    async fn a_heal_running_past_the_timeout_is_waited_out() {
        tokio::time::pause();
        let it = InnerTube::new(Session::default(), None).unwrap();
        let healer = it.clone();
        let waiter = it.clone();

        let waiting = tokio::spawn(async move { waiter.wait_for_session_heal().await });
        it.session_rejected.notified().await;

        let heal = healer.begin_heal();
        tokio::time::advance(HEAL_TIMEOUT * 3).await;
        tokio::task::yield_now().await;
        assert!(!waiting.is_finished(), "a heal in flight outranks our own deadline");

        drop(heal);
        assert!(waiting.await.unwrap().is_ok());
    }

    #[tokio::test]
    async fn a_heal_that_starts_and_ends_between_polls_still_releases_the_waiter() {
        tokio::time::pause();
        let it = InnerTube::new(Session::default(), None).unwrap();
        let healer = it.clone();
        let waiter = it.clone();

        let waiting = tokio::spawn(async move { waiter.wait_for_session_heal().await });
        it.session_rejected.notified().await;

        drop(healer.begin_heal());
        assert!(waiting.await.unwrap().is_ok());
    }

    #[tokio::test]
    async fn wait_for_session_heal_times_out_when_no_heal_ever_starts() {
        tokio::time::pause();
        let it = InnerTube::new(Session::default(), None).unwrap();
        let waiter = it.clone();

        let handle = tokio::spawn(async move { waiter.wait_for_session_heal().await });
        tokio::task::yield_now().await;
        tokio::time::advance(HEAL_TIMEOUT + Duration::from_secs(1)).await;

        assert!(matches!(handle.await.unwrap(), Err(Error::SessionExpired)));
    }

    #[tokio::test]
    async fn suspending_healing_covers_the_task_and_nothing_else() {
        let it = InnerTube::new(Session::default(), None).unwrap();
        assert!(!it.healing_suspended());

        let inside = it.clone();
        without_healing(async move {
            assert!(inside.healing_suspended());
            let spawned = inside.clone();
            tokio::spawn(async move { assert!(!spawned.healing_suspended()) }).await.unwrap();
        })
        .await;

        assert!(!it.healing_suspended(), "and it is gone once the scope ends");
    }

    #[test]
    fn a_rotated_cookie_replaces_the_stored_one() {
        let merged = merge_set_cookie(
            "SAPISID=keep; __Secure-3PSIDTS=old; PREF=x",
            &["__Secure-3PSIDTS=new; Path=/; Secure; HttpOnly", "YSC=fresh; Path=/"],
        );
        assert_eq!(
            merged.as_deref(),
            Some("SAPISID=keep; __Secure-3PSIDTS=new; PREF=x; YSC=fresh")
        );
    }

    fn signed_in_against(server: &crate::test_server::MockServer) -> InnerTube {
        let session = Session {
            cookie: Some("SAPISID=fixture-sapisid; PREF=x".into()),
            data_sync_id: Some("fixture-dsid".into()),
            ..Default::default()
        };
        let mut it = InnerTube::new(session, None).unwrap();
        it.set_base_url(&server.base_url);
        it
    }

    #[tokio::test]
    async fn a_refusal_through_post_no_heal_never_wakes_the_healer() {
        let server = crate::test_server::MockServer::start(|_| (401, "{}".into()));
        let it = signed_in_against(&server);
        let clients = crate::clients::Clients::bundled();
        let web = clients.get(crate::clients::METADATA_CLIENT).unwrap();
        let rejected = it.session_rejected();

        let got = it.post_no_heal("next", web, &serde_json::json!({}), true).await;
        assert!(
            matches!(&got, Err(Error::Http(e)) if e.status() == Some(reqwest::StatusCode::UNAUTHORIZED)),
            "the refusal is handed back as it is: {got:?}"
        );
        assert!(
            tokio::time::timeout(Duration::from_millis(150), rejected.notified()).await.is_err(),
            "session_rejected was raised"
        );
        assert_eq!(*it.heal.borrow(), HealState::default(), "no heal was started or awaited");
        assert!(it.is_logged_in(), "and nothing touched the session");

        let sent = server.requests();
        assert_eq!(sent.len(), 1, "no retry on a refusal");
        assert!(sent[0].header("cookie").is_some_and(|c| c.contains("SAPISID=")));
        assert!(sent[0].header("authorization").is_some_and(|a| a.starts_with("SAPISIDHASH ")));

        let ordinary = it.clone();
        let web = web.clone();
        let parked =
            tokio::spawn(
                async move { ordinary.post("next", &web, &serde_json::json!({}), true).await },
            );
        tokio::time::timeout(Duration::from_secs(5), rejected.notified())
            .await
            .expect("post() raises session_rejected on a 401");
        parked.abort();
    }

    #[test]
    fn nothing_new_means_no_rewrite_and_no_deletions_applied() {
        assert_eq!(
            merge_set_cookie("SAPISID=keep; PREF=x", &["PREF=x; Path=/", "SAPISID=; Max-Age=0"]),
            None
        );
    }
}
