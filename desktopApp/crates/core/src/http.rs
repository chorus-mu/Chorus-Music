//! The app's one outbound HTTP client.
//!
//! Everything that used to be client-level (User-Agent, timeout) is per-request
//! state so all callers inside `chorus-core` (and the legacy `src-tauri` shell)
//! share a single rustls config and connection pool.

use std::sync::OnceLock;

/// Desktop Chrome. YouTube serves the web `player.js` and the BotGuard endpoints against this, so
/// the cipher fetcher and the PoToken minter both send it.
pub const WEB_UA: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

static PROXY: OnceLock<String> = OnceLock::new();

/// Point this client at the user's proxy. Called once during setup, before anything fetches.
pub fn set_proxy(proxy: Option<&str>) {
    if let Some(p) = proxy.map(str::trim).filter(|p| !p.is_empty()) {
        let _ = PROXY.set(p.to_owned());
    }
}

/// Raw proxy URL string, if configured (used by Tauri's webview proxy adapter).
pub fn proxy_setting() -> Option<&'static str> {
    PROXY.get().map(String::as_str)
}

/// Whether [`client`] was pointed at a user proxy.
pub fn has_proxy() -> bool {
    PROXY.get().is_some()
}

pub fn client() -> &'static reqwest::Client {
    static HTTP: OnceLock<reqwest::Client> = OnceLock::new();
    HTTP.get_or_init(|| {
        let mut b = reqwest::Client::builder()
            .tcp_keepalive(std::time::Duration::from_secs(30))
            .pool_idle_timeout(std::time::Duration::from_secs(15))
            .pool_max_idle_per_host(10);
        if let Some(p) = PROXY.get() {
            match reqwest::Proxy::all(p.as_str()) {
                Ok(proxy) => b = b.proxy(proxy),
                // Scheme only: the URI can carry credentials in its userinfo.
                Err(e) => {
                    let scheme = p.split_once("://").map_or("(none)", |(s, _)| s);
                    tracing::warn!(scheme, "unusable proxy setting, going direct: {e}")
                }
            }
        }
        b.build().unwrap_or_default()
    })
}

/// Whether YouTube Music answers at all. Any status counts, only getting no reply means the
/// network is down.
pub async fn network_reachable() -> bool {
    client()
        .head("https://music.youtube.com/")
        .timeout(std::time::Duration::from_secs(5))
        .send()
        .await
        .is_ok()
}

/// Waits about a minute for [`network_reachable`], probing again on a backoff. Returns false if
/// the network never came up.
pub async fn wait_for_network() -> bool {
    for delay in [0, 2, 4, 8, 15, 30] {
        tokio::time::sleep(std::time::Duration::from_secs(delay)).await;
        if network_reachable().await {
            return true;
        }
    }
    false
}
