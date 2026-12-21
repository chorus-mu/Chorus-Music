use std::path::{Path, PathBuf};
use std::time::Duration;

use regex::Regex;
use crate::http::WEB_UA;

const IFRAME_API: &str = "https://www.youtube.com/iframe_api";
const CACHE_TTL: Duration = Duration::from_secs(6 * 60 * 60);

#[derive(Debug)]
pub enum Error {
    Http(reqwest::Error),
    Io(std::io::Error),
    NoHash,
}

impl std::fmt::Display for Error {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Error::Http(e) => write!(f, "http: {e}"),
            Error::Io(e) => write!(f, "io: {e}"),
            Error::NoHash => write!(f, "could not find player hash in iframe_api"),
        }
    }
}

impl std::error::Error for Error {
    fn source(&self) -> Option<&(dyn std::error::Error + 'static)> {
        match self {
            Error::Http(e) => Some(e),
            Error::Io(e) => Some(e),
            Error::NoHash => None,
        }
    }
}

impl From<reqwest::Error> for Error {
    fn from(e: reqwest::Error) -> Self {
        Error::Http(e)
    }
}

impl From<std::io::Error> for Error {
    fn from(e: std::io::Error) -> Self {
        Error::Io(e)
    }
}

pub struct PlayerJs {
    pub js: String,
    pub hash: String,
}

pub struct PlayerJsFetcher {
    cache_dir: PathBuf,
}

impl PlayerJsFetcher {
    pub fn new(app_data_dir: &Path) -> Self {
        let cache_dir = app_data_dir.join("cipher_cache");
        let _ = std::fs::create_dir_all(&cache_dir);
        PlayerJsFetcher { cache_dir }
    }

    pub async fn fetch(&self) -> Result<PlayerJs, Error> {
        let hash = self.current_hash().await?;
        let cached = self.cache_dir.join(format!("player_{hash}.js"));
        if let Some(js) = read_if_fresh(&cached) {
            tracing::debug!(hash, "player.js cache hit");
            return Ok(PlayerJs { js, hash });
        }
        let url =
            format!("https://www.youtube.com/s/player/{hash}/player_ias.vflset/en_GB/base.js");
        let js = get(&url).await?.error_for_status()?.text().await?;
        std::fs::write(&cached, &js)?;
        std::fs::write(
            self.cache_dir.join("current_hash.txt"),
            format!("{hash}\n{}", crate::db::now_secs() as u64),
        )?;
        tracing::info!(hash, bytes = js.len(), "fetched fresh player.js");
        Ok(PlayerJs { js, hash })
    }

    pub fn invalidate(&self) {
        if let Ok(entries) = std::fs::read_dir(&self.cache_dir) {
            for e in entries.flatten() {
                let name = e.file_name();
                let name = name.to_string_lossy();
                if name.starts_with("player_") && name.ends_with(".js")
                    || name == "current_hash.txt"
                {
                    let _ = std::fs::remove_file(e.path());
                }
            }
        }
    }

    async fn current_hash(&self) -> Result<String, Error> {
        let body = get(IFRAME_API).await?.error_for_status()?.text().await?;
        extract_hash(&body).ok_or(Error::NoHash)
    }
}

async fn get(url: &str) -> reqwest::Result<reqwest::Response> {
    crate::http::client().get(url).header("User-Agent", WEB_UA).send().await
}

fn extract_hash(iframe_api_js: &str) -> Option<String> {
    let re = Regex::new(r"player\\?/([0-9A-Za-z_-]+)\\?/").ok()?;
    re.captures(iframe_api_js)?.get(1).map(|m| m.as_str().to_owned())
}

fn read_if_fresh(path: &Path) -> Option<String> {
    let meta = std::fs::metadata(path).ok()?;
    let age = meta.modified().ok()?.elapsed().unwrap_or(CACHE_TTL);
    if age < CACHE_TTL {
        std::fs::read_to_string(path).ok()
    } else {
        None
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn hash_from_escaped_iframe_api() {
        let body = r#"var scriptUrl='https:\/\/www.youtube.com\/s\/player\/4918c89a\/www-widgetapi.vflset\/www-widgetapi.js';"#;
        assert_eq!(extract_hash(body).as_deref(), Some("4918c89a"));
    }

    #[test]
    fn hash_from_plain_url() {
        assert_eq!(
            extract_hash("https://www.youtube.com/s/player/abcd1234/base.js").as_deref(),
            Some("abcd1234")
        );
    }
}
