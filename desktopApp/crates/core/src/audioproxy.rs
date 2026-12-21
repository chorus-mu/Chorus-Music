use std::collections::{HashMap, VecDeque};
use std::convert::Infallible;
use std::io;
use std::net::{Ipv4Addr, TcpListener};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::Duration;

use futures_util::StreamExt;
use http_body_util::{combinators::BoxBody, BodyExt, Empty, StreamBody};
use hyper::body::{Bytes, Frame, Incoming};
use hyper::header;
use hyper::server::conn::http1;
use hyper::service::service_fn;
use hyper::{Method, Request, Response, StatusCode};
use hyper_util::rt::{TokioIo, TokioTimer};
use tokio::sync::mpsc;

type ProxyBody = BoxBody<Bytes, io::Error>;

const CHUNK: u64 = 4 * 1024 * 1024;

const STALL: Duration = Duration::from_secs(20);

pub(crate) async fn no_stall<F: std::future::Future<Output = T>, T>(f: F) -> Result<T, io::Error> {
    tokio::time::timeout(STALL, f).await.map_err(|_| io::Error::other("upstream stalled"))
}

const MAX_REGISTRATIONS: usize = 64;

static ENDPOINT: OnceLock<(u16, String)> = OnceLock::new();

static REGISTRY: OnceLock<Mutex<Registry>> = OnceLock::new();

#[derive(Clone)]
struct Meta {
    total: u64,
    content_type: Option<String>,
}

struct Registration {
    url: String,
    headers: HashMap<String, String>,
    meta: Mutex<Option<Meta>>,
}

struct Registry {
    map: HashMap<String, Arc<Registration>>,
    order: VecDeque<String>,
}

pub fn start() {
    let listener = match TcpListener::bind((Ipv4Addr::LOCALHOST, 0)) {
        Ok(l) => l,
        Err(e) => {
            tracing::warn!(error = %e, "audio proxy: bind failed (streams go direct)");
            return;
        }
    };
    let port = match listener.local_addr() {
        Ok(a) => a.port(),
        Err(e) => {
            tracing::warn!(error = %e, "audio proxy: local_addr failed");
            return;
        }
    };
    if let Err(e) = listener.set_nonblocking(true) {
        tracing::warn!(error = %e, "audio proxy: set_nonblocking failed");
        return;
    }
    let token = format!("{:016x}{:016x}", rand::random::<u64>(), rand::random::<u64>());
    if ENDPOINT.set((port, token)).is_err() {
        return; // already started
    }
    let _ = REGISTRY.set(Mutex::new(Registry { map: HashMap::new(), order: VecDeque::new() }));
    tracing::info!(port, "audio proxy listening on loopback");

    tokio::spawn(async move {
        let Ok(listener) = tokio::net::TcpListener::from_std(listener) else { return };
        loop {
            let (stream, _) = match listener.accept().await {
                Ok(v) => v,
                Err(e) => {
                    // EMFILE/ENFILE/ENOBUFS return immediately, so `continue` alone would spin.
                    tracing::warn!(error = %e, "audio proxy: accept failed");
                    tokio::time::sleep(Duration::from_millis(100)).await;
                    continue;
                }
            };
            tokio::spawn(async move {
                let svc = service_fn(serve);
                let _ = http1::Builder::new()
                    // hyper 1.x panics when it arms a timeout without a timer installed.
                    .timer(TokioTimer::new())
                    .header_read_timeout(Duration::from_secs(15))
                    .serve_connection(TokioIo::new(stream), svc)
                    .await;
            });
        }
    });
}

pub fn register(url: &str, headers: &HashMap<String, String>) -> Option<String> {
    if !crate::common::is_youtube_stream(url)
        || std::env::var_os("CHORUS_NO_AUDIO_PROXY").is_some()
    {
        return None;
    }
    let (port, token) = ENDPOINT.get()?;
    let id = format!("{:016x}", rand::random::<u64>());
    let mut merged_headers = innertube::PlayerClientProfile::for_stream_url(url).media_headers();
    for (k, v) in headers {
        merged_headers.insert(k.clone(), v.clone());
    }
    let reg = Arc::new(Registration {
        url: url.to_owned(),
        headers: merged_headers,
        meta: Mutex::new(None),
    });
    {
        let mut r = REGISTRY.get()?.lock().ok()?;
        while r.order.len() >= MAX_REGISTRATIONS {
            if let Some(old) = r.order.pop_front() {
                r.map.remove(&old);
            }
        }
        r.map.insert(id.clone(), reg);
        r.order.push_back(id.clone());
    }
    Some(format!("http://127.0.0.1:{port}/{token}/a/{id}"))
}

fn route<'a>(path: &'a str, token: &str) -> Option<(&'a str, &'a str)> {
    let (t, rest) = path.strip_prefix('/')?.split_once('/')?;
    let (kind, id) = rest.split_once('/')?;
    (t == token && !id.is_empty()).then_some((kind, id))
}


fn id_from<'a>(path: &'a str, token: &str) -> Option<&'a str> {
    route(path, token).filter(|(kind, _)| *kind == "a").map(|(_, id)| id)
}

static GROWING: OnceLock<Mutex<HashMap<String, Arc<karaoke::stream::GrowingWav>>>> =
    OnceLock::new();

pub fn register_growing(wav: Arc<karaoke::stream::GrowingWav>) -> Option<String> {
    let (port, token) = ENDPOINT.get()?;
    let id = format!("{:016x}", rand::random::<u64>());
    GROWING.get_or_init(Default::default).lock().ok()?.insert(id.clone(), wav);
    Some(format!("http://127.0.0.1:{port}/{token}/k/{id}"))
}

pub fn unregister_growing(url: &str) {
    if let (Some(id), Some(m)) = (url.rsplit('/').next(), GROWING.get()) {
        if let Ok(mut m) = m.lock() {
            m.remove(id);
        }
    }
}

async fn serve_growing(
    req: &Request<Incoming>,
    id: &str,
) -> Result<Response<ProxyBody>, StatusCode> {
    let wav = GROWING
        .get()
        .and_then(|m| m.lock().ok().and_then(|m| m.get(id).cloned()))
        .ok_or(StatusCode::NOT_FOUND)?;
    let total = wav.len();
    let want = parse_range(req.headers().get(header::RANGE).and_then(|v| v.to_str().ok()));
    let Some((start, end)) = resolve_window(want, total) else {
        let mut r = empty(StatusCode::RANGE_NOT_SATISFIABLE);
        if let Ok(v) = format!("bytes */{total}").parse() {
            r.headers_mut().insert(header::CONTENT_RANGE, v);
        }
        return Ok(r);
    };
    let ranged = !matches!(want, Want::Full);
    tracing::debug!(target: "app_lib::karaoke", start, end, total, method = %req.method(), "karaoke stream request");
    let mut builder = Response::builder()
        .status(if ranged { StatusCode::PARTIAL_CONTENT } else { StatusCode::OK }.as_u16())
        .header(header::ACCEPT_RANGES, "bytes")
        .header(header::CONTENT_LENGTH, end - start + 1)
        .header(header::CONTENT_TYPE, "audio/wav");
    if ranged {
        builder = builder.header(header::CONTENT_RANGE, format!("bytes {start}-{end}/{total}"));
    }
    let body = if req.method() == Method::HEAD {
        Empty::<Bytes>::new().map_err(|e| match e {}).boxed()
    } else {
        let (tx, rx) = mpsc::channel::<Result<Bytes, io::Error>>(8);
        tokio::spawn(async move { pump_growing(wav, start, end, tx).await });
        let stream = futures_util::stream::unfold(rx, |mut rx| async move {
            rx.recv().await.map(|item| (item.map(Frame::data), rx))
        });
        BodyExt::boxed(StreamBody::new(stream))
    };
    builder.body(body).map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)
}

async fn pump_growing(
    wav: Arc<karaoke::stream::GrowingWav>,
    start: u64,
    end: u64,
    tx: mpsc::Sender<Result<Bytes, io::Error>>,
) {
    use tokio::io::{AsyncReadExt, AsyncSeekExt};
    let mut file = match tokio::fs::File::open(wav.path()).await {
        Ok(f) => f,
        Err(e) => {
            let _ = tx.send(Err(e)).await;
            return;
        }
    };
    let mut buf = vec![0u8; 256 * 1024];
    let mut pos = start;
    let mut waited = false;
    while pos <= end {
        let ready = wav.servable_from(pos);
        if ready == 0 {
            if wav.is_abandoned() || tx.is_closed() {
                return;
            }
            if !waited {
                waited = true;
                tracing::debug!(target: "app_lib::karaoke", at = pos, "karaoke stream: waiting for bytes");
            }

            tokio::time::sleep(Duration::from_millis(50)).await;
            continue;
        }
        let n = ready.min(buf.len() as u64).min(end - pos + 1) as usize;
        let read = async {
            file.seek(io::SeekFrom::Start(pos)).await?;
            file.read_exact(&mut buf[..n]).await
        };
        if let Err(e) = read.await {
            let _ = tx.send(Err(e)).await;
            return;
        }
        if tx.send(Ok(Bytes::copy_from_slice(&buf[..n]))).await.is_err() {
            return;
        }
        pos += n as u64;
    }
}

fn empty(status: StatusCode) -> Response<ProxyBody> {
    let mut r = Response::new(Empty::<Bytes>::new().map_err(|e| match e {}).boxed());
    *r.status_mut() = status;
    r
}

async fn serve(req: Request<Incoming>) -> Result<Response<ProxyBody>, Infallible> {
    Ok(handle(req).await.unwrap_or_else(empty))
}

async fn handle(req: Request<Incoming>) -> Result<Response<ProxyBody>, StatusCode> {
    if !matches!(*req.method(), Method::GET | Method::HEAD) {
        return Err(StatusCode::METHOD_NOT_ALLOWED);
    }
    let (_, token) = ENDPOINT.get().ok_or(StatusCode::INTERNAL_SERVER_ERROR)?;
    if let Some(("k", id)) = route(req.uri().path(), token) {
        return serve_growing(&req, id).await;
    }
    let id = id_from(req.uri().path(), token).ok_or(StatusCode::NOT_FOUND)?;
    let reg = {
        let r = REGISTRY
            .get()
            .ok_or(StatusCode::INTERNAL_SERVER_ERROR)?
            .lock()
            .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
        r.map.get(id).cloned()
    }
    .ok_or(StatusCode::NOT_FOUND)?;

    let meta = meta_for(&reg).await?;

    let want = parse_range(req.headers().get(header::RANGE).and_then(|v| v.to_str().ok()));
    let Some((start, end)) = resolve_window(want, meta.total) else {
        // The only malformed-but-well-formed case: a range that starts past the end of the file.
        let mut r = empty(StatusCode::RANGE_NOT_SATISFIABLE);
        if let Ok(v) = format!("bytes */{}", meta.total).parse() {
            r.headers_mut().insert(header::CONTENT_RANGE, v);
        }
        return Ok(r);
    };

    let ranged = !matches!(want, Want::Full);
    let status = if ranged { StatusCode::PARTIAL_CONTENT } else { StatusCode::OK };
    let len = end - start + 1;

    let mut builder = Response::builder()
        .status(status.as_u16())
        .header(header::ACCEPT_RANGES, "bytes")
        .header(header::CONTENT_LENGTH, len);
    if let Some(ct) = meta.content_type.as_deref() {
        builder = builder.header(header::CONTENT_TYPE, ct);
    }
    if ranged {
        builder =
            builder.header(header::CONTENT_RANGE, format!("bytes {start}-{end}/{}", meta.total));
    }

    let body = if req.method() == Method::HEAD {
        Empty::<Bytes>::new().map_err(|e| match e {}).boxed()
    } else {

        let (tx, rx) = mpsc::channel::<Result<Bytes, io::Error>>(16);
        let pump = reg.clone();
        tokio::spawn(async move { pump_chunks(pump, start, end, tx).await });
        let stream = futures_util::stream::unfold(rx, |mut rx| async move {
            rx.recv().await.map(|item| (item.map(Frame::data), rx))
        });
        BodyExt::boxed(StreamBody::new(stream))
    };
    builder.body(body).map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)
}

async fn meta_for(reg: &Registration) -> Result<Meta, StatusCode> {
    if let Some(m) = reg.meta.lock().ok().and_then(|g| g.clone()) {
        return Ok(m);
    }
    let m = probe(reg).await?;
    if let Ok(mut g) = reg.meta.lock() {
        *g = Some(m.clone());
    }
    Ok(m)
}

pub(crate) fn sanitize_url(raw: &str) -> String {
    if let Ok(mut u) = reqwest::Url::parse(raw) {
        let sensitive = ["pot", "sig", "s", "expire", "ip", "cbrver"];
        let pairs: Vec<(String, String)> = u
            .query_pairs()
            .map(|(k, v)| {
                if sensitive.contains(&k.as_ref()) {
                    (k.into_owned(), "[REDACTED]".into())
                } else {
                    (k.into_owned(), v.into_owned())
                }
            })
            .collect();
        u.query_pairs_mut().clear().extend_pairs(pairs);
        u.to_string()
    } else {
        "[unparseable url]".to_string()
    }
}

async fn probe(reg: &Registration) -> Result<Meta, StatusCode> {
    let mut last_status = StatusCode::BAD_GATEWAY;
    for attempt in 0..2 {
        if attempt > 0 {
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        let resp = match upstream_get(reg, 0, 0).await {
            Ok(r) => r,
            Err(s) => {
                last_status = s;
                continue;
            }
        };
        let status = resp.status();
        if status == reqwest::StatusCode::PARTIAL_CONTENT {
            let total = resp
                .headers()
                .get(header::CONTENT_RANGE)
                .and_then(|v| v.to_str().ok())
                .and_then(total_from_content_range)
                .ok_or(StatusCode::BAD_GATEWAY)?;
            return Ok(Meta { total, content_type: content_type(&resp) });
        } else if status.is_server_error() {
            let sanitized = sanitize_url(&reg.url);
            tracing::debug!(url = %sanitized, status = %status, attempt, "audio proxy: upstream 5xx, retrying probe");
            last_status = StatusCode::BAD_GATEWAY;
            continue;
        } else {

            let sanitized = sanitize_url(&reg.url);
            tracing::debug!(url = %sanitized, status = %status, "audio proxy: upstream refused");
            return Err(StatusCode::BAD_GATEWAY);
        }
    }
    Err(last_status)
}

fn upstream_request(reg: &Registration, start: u64, end: u64) -> reqwest::RequestBuilder {
    let mut req = crate::http::client()
        .get(&reg.url)
        .header(header::RANGE.as_str(), format!("bytes={start}-{end}"))
        .header(header::ACCEPT_ENCODING.as_str(), "identity");
    for (k, v) in &reg.headers {
        req = req.header(k.as_str(), v.as_str());
    }
    req
}

async fn upstream_get(
    reg: &Registration,
    start: u64,
    end: u64,
) -> Result<reqwest::Response, StatusCode> {
    let mut last_err = StatusCode::BAD_GATEWAY;
    for attempt in 0..2 {
        if attempt > 0 {
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        match no_stall(upstream_request(reg, start, end).send()).await {
            Ok(Ok(r)) => return Ok(r),
            Ok(Err(e)) => {
                let sanitized = sanitize_url(&reg.url);
                tracing::debug!(url = %sanitized, error = %e, attempt, "audio proxy: upstream send failed");
                last_err = StatusCode::BAD_GATEWAY;
            }
            Err(e) => {
                let sanitized = sanitize_url(&reg.url);
                tracing::debug!(url = %sanitized, error = %e, attempt, "audio proxy: upstream stalled");
                last_err = StatusCode::GATEWAY_TIMEOUT;
            }
        }
    }
    Err(last_err)
}

fn content_type(resp: &reqwest::Response) -> Option<String> {
    resp.headers().get(header::CONTENT_TYPE).and_then(|v| v.to_str().ok()).map(str::to_owned)
}

fn total_from_content_range(value: &str) -> Option<u64> {
    value.rsplit_once('/')?.1.trim().parse().ok()
}

fn chunk_end(pos: u64, end: u64) -> u64 {
    (pos + CHUNK - 1).min(end)
}

async fn pump_chunks(
    reg: Arc<Registration>,
    start: u64,
    end: u64,
    tx: mpsc::Sender<Result<Bytes, io::Error>>,
) {
    let mut pos = start;
    while pos <= end {
        let last = chunk_end(pos, end);
        let mut resp_opt = None;
        for attempt in 0..2 {
            if attempt > 0 {
                tokio::time::sleep(Duration::from_millis(100)).await;
            }
            match no_stall(upstream_request(&reg, pos, last).send()).await {
                Ok(Ok(r)) if r.status() == reqwest::StatusCode::PARTIAL_CONTENT => {
                    resp_opt = Some(r);
                    break;
                }
                Ok(Ok(r)) => {
                    let _ = tx
                        .send(Err(io::Error::other(format!(
                            "audio proxy: upstream status {}",
                            r.status()
                        ))))
                        .await;
                    return;
                }
                Ok(Err(e)) if attempt == 0 => {
                    let sanitized = sanitize_url(&reg.url);
                    tracing::debug!(url = %sanitized, error = %e, "audio proxy: chunk send failed, retrying once");
                    continue;
                }
                Ok(Err(e)) => {
                    let _ = tx.send(Err(io::Error::other(e))).await;
                    return;
                }
                Err(e) if attempt == 0 => {
                    let sanitized = sanitize_url(&reg.url);
                    tracing::debug!(url = %sanitized, error = %e, "audio proxy: chunk stalled, retrying once");
                    continue;
                }
                Err(e) => {
                    let _ = tx.send(Err(e)).await;
                    return;
                }
            }
        }
        let Some(resp) = resp_opt else { return };
        pos = last + 1;
        let mut body = resp.bytes_stream();
        loop {
            let item = match no_stall(body.next()).await {
                Ok(Some(item)) => item.map_err(io::Error::other),
                Ok(None) => break,
                Err(e) => Err(e),
            };
            let failed = item.is_err();
            if tx.send(item).await.is_err() {
                return;
            }
            if failed {
                return;
            }
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Want {
    Full,
    From(u64),
    Bounded(u64, u64),
    Suffix(u64),
}

fn parse_range(value: Option<&str>) -> Want {
    let Some(v) = value else { return Want::Full };
    let Some(spec) = v.strip_prefix("bytes=") else { return Want::Full };
    let spec = spec.split(',').next().unwrap_or(spec).trim();
    let Some((a, b)) = spec.split_once('-') else { return Want::Full };
    let (a, b) = (a.trim(), b.trim());
    if a.is_empty() {
        return match b.parse() {
            Ok(n) => Want::Suffix(n),
            Err(_) => Want::Full,
        };
    }
    let Ok(start) = a.parse() else { return Want::Full };
    if b.is_empty() {
        Want::From(start)
    } else {
        match b.parse::<u64>() {
            Ok(end) if end >= start => Want::Bounded(start, end),
            _ => Want::Full,
        }
    }
}

fn resolve_window(want: Want, total: u64) -> Option<(u64, u64)> {
    if total == 0 {
        return None;
    }
    match want {
        Want::Full => Some((0, total - 1)),
        Want::From(s) => (s < total).then_some((s, total - 1)),
        Want::Bounded(s, e) => (s < total).then(|| (s, e.min(total - 1))),
        Want::Suffix(n) => (n > 0).then(|| (total.saturating_sub(n), total - 1)),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_the_right_token_and_kind_route() {
        assert_eq!(id_from("/abc/a/deadbeef", "abc"), Some("deadbeef"));
        assert_eq!(id_from("/wrong/a/deadbeef", "abc"), None);
        assert_eq!(id_from("/abc/x/deadbeef", "abc"), None);
        assert_eq!(id_from("/abc/a/", "abc"), None);
        assert_eq!(id_from("/abc/a", "abc"), None);
        assert_eq!(route("/abc/k/beef", "abc"), Some(("k", "beef")));
        assert_eq!(id_from("/abc/k/beef", "abc"), None, "a stream id is not an audio one");
    }

    #[test]
    fn ranges_parse_the_ways_ffmpeg_sends_them() {
        assert_eq!(parse_range(None), Want::Full);
        assert_eq!(parse_range(Some("bytes=0-")), Want::From(0));
        assert_eq!(parse_range(Some("bytes=1234-")), Want::From(1234));
        assert_eq!(parse_range(Some("bytes=10-19")), Want::Bounded(10, 19));
        assert_eq!(parse_range(Some("bytes=0-0")), Want::Bounded(0, 0));
        assert_eq!(parse_range(Some("bytes=-500")), Want::Suffix(500));
        assert_eq!(parse_range(Some("items=0-")), Want::Full);
        assert_eq!(parse_range(Some("bytes=oops")), Want::Full);
        assert_eq!(parse_range(Some("bytes=19-10")), Want::Full);
    }

    #[test]
    fn windows_clamp_and_reject() {
        assert_eq!(resolve_window(Want::Full, 1000), Some((0, 999)));
        assert_eq!(resolve_window(Want::From(0), 1000), Some((0, 999)));
        assert_eq!(resolve_window(Want::From(500), 1000), Some((500, 999)));
        assert_eq!(resolve_window(Want::Bounded(0, 5000), 1000), Some((0, 999)));
        assert_eq!(resolve_window(Want::Suffix(100), 1000), Some((900, 999)));
        assert_eq!(resolve_window(Want::From(1000), 1000), None);
        assert_eq!(resolve_window(Want::Suffix(0), 1000), None);
        assert_eq!(resolve_window(Want::Full, 0), None);
    }

    #[test]
    fn chunks_tile_the_window() {
        assert_eq!(chunk_end(0, 10 * 1024 * 1024), CHUNK - 1);
        assert_eq!(chunk_end(CHUNK, 10 * 1024 * 1024), 2 * CHUNK - 1);
        assert_eq!(chunk_end(8 * 1024 * 1024, 10 * 1024 * 1024), 10 * 1024 * 1024);
        assert_eq!(chunk_end(0, 99), 99);

        let mut pos = 0u64;
        let end = 9 * 1024 * 1024 + 123;
        let mut seen = 0u64;
        while pos <= end {
            let last = chunk_end(pos, end);
            assert!(last <= end);
            seen += last - pos + 1;
            pos = last + 1;
        }
        assert_eq!(pos, end + 1);
        assert_eq!(seen, end + 1);
    }

    #[test]
    fn total_is_read_from_content_range() {
        assert_eq!(total_from_content_range("bytes 0-0/122414474"), Some(122414474));
        assert_eq!(total_from_content_range("bytes 0-0/*"), None);
        assert_eq!(total_from_content_range("nonsense"), None);
    }

    #[test]
    fn redacts_sensitive_url_params() {
        let raw = "https://rr3---sn-gwpa-civez.googlevideo.com/videoplayback?itag=251&mime=audio%2Fwebm&pot=SECRET_POT&sig=SECRET_SIG&expire=123456&ip=1.2.3.4";
        let sanitized = sanitize_url(raw);
        assert!(!sanitized.contains("SECRET_POT"));
        assert!(!sanitized.contains("SECRET_SIG"));
        assert!(sanitized.contains("itag=251"));
        assert!(sanitized.contains("mime=audio%2Fwebm"));
        assert!(sanitized.contains("pot=%5BREDACTED%5D") || sanitized.contains("pot=[REDACTED]"));
    }
}
