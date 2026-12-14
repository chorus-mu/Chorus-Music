//! Spotify WebView authentication & source listing (mirrors Android's `SpotifyImportRepository`).

use serde::{Deserialize, Serialize};
use std::sync::Mutex;
use tauri::{AppHandle, Manager, WebviewUrl, WebviewWindowBuilder};

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct SpotifySession {
    pub is_authenticated: bool,
    pub account_name: String,
    pub account_avatar_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SpotifySource {
    pub id: String,
    pub kind: String, // "liked" | "playlist"
    pub name: String,
    pub track_count: usize,
    pub image_url: Option<String>,
}

#[derive(Default)]
struct StoredSpotifyAuth {
    access_token: String,
    session: SpotifySession,
}

static AUTH_STATE: std::sync::LazyLock<Mutex<StoredSpotifyAuth>> =
    std::sync::LazyLock::new(|| Mutex::new(StoredSpotifyAuth::default()));

#[tauri::command]
pub async fn spotify_restore_session() -> Result<SpotifySession, String> {
    let guard = AUTH_STATE.lock().map_err(|e| e.to_string())?;
    Ok(guard.session.clone())
}

#[tauri::command]
pub async fn spotify_logout(app: AppHandle) -> Result<(), String> {
    {
        let mut guard = AUTH_STATE.lock().map_err(|e| e.to_string())?;
        *guard = StoredSpotifyAuth::default();
    }
    if let Ok(url) = "https://open.spotify.com/".parse::<tauri::Url>() {
        if let Ok(win) = WebviewWindowBuilder::new(&app, "spotify-logout", WebviewUrl::External(url))
            .visible(false)
            .build()
        {
            let _ = win.clear_all_browsing_data();
            let _ = win.close();
        }
    }
    Ok(())
}

#[tauri::command]
pub async fn spotify_connect(app: AppHandle) -> Result<SpotifySession, String> {
    if let Some(win) = app.get_webview_window("spotify-login") {
        let _ = win.set_focus();
        return spotify_restore_session().await;
    }

    let url = WebviewUrl::External(
        "https://accounts.spotify.com/en/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
            .parse::<tauri::Url>()
            .map_err(|e| e.to_string())?,
    );

    let win = WebviewWindowBuilder::new(&app, "spotify-login", url)
        .title("Connect Spotify")
        .inner_size(480.0, 680.0)
        .initialization_script(
            r#"
            (() => {
                const origFetch = window.fetch;
                window.fetch = async function(...args) {
                    try {
                        const req = args[0];
                        const urlStr = typeof req === 'string' ? req : (req && req.url) || '';
                        if (!urlStr.includes('api.spotify.com') && !urlStr.includes('api-partner.spotify.com')) {
                            return origFetch.apply(this, args);
                        }
                        const init = args[1] || {};
                        const headers = init.headers || (req && req.headers);
                        let auth = null;
                        if (headers) {
                            if (typeof headers.get === 'function') auth = headers.get('Authorization') || headers.get('authorization');
                            else auth = headers.Authorization || headers.authorization;
                        }
                        if (auth && auth.startsWith('Bearer ') && !window.__chorusTokenSent) {
                            const tok = auth.slice(7).trim();
                            if (tok.length > 20) {
                                window.__chorusTokenSent = true;
                                history.replaceState(null, '', '/?chorus_token=' + encodeURIComponent(tok));
                            }
                        }
                    } catch {}
                    return origFetch.apply(this, args);
                };
            })();
            "#,
        )
        .build()
        .map_err(|e| e.to_string())?;

    // Poll until `open.spotify.com` loads, then read the session token directly from the WebView.
    let mut access_token_val = None;
    for _ in 0..240 {
        if app.get_webview_window("spotify-login").is_none() {
            break;
        }
        if let Ok(current_url) = win.url() {
            if let Some(q) = current_url.query() {
                for pair in q.split('&') {
                    if let Some(tok) = pair.strip_prefix("chorus_token=") {
                        if !tok.is_empty() {
                            access_token_val = Some(tok.to_string());
                            break;
                        }
                    }
                }
                if access_token_val.is_some() {
                    break;
                }
            }
            if current_url.host_str() == Some("open.spotify.com") {
                let _ = win.eval(
                    r#"
                    (async () => {
                        try {
                            if (window.__chorusTokenSent) return;
                            let tok = null;
                            const el = document.getElementById('session');
                            if (el && el.textContent) {
                                const data = JSON.parse(el.textContent);
                                if (data.accessToken && !data.isAnonymous) tok = data.accessToken;
                            }
                            if (!tok) {
                                const res = await fetch('/api/token?reason=transport&productType=web-player');
                                if (res.ok) {
                                    const data = await res.json();
                                    if (data.accessToken && !data.isAnonymous) tok = data.accessToken;
                                }
                            }
                            if (tok) {
                                window.__chorusTokenSent = true;
                                history.replaceState(null, '', '/?chorus_token=' + encodeURIComponent(tok));
                            }
                        } catch {}
                    })();
                    "#,
                );
            }
        }
        tokio::time::sleep(std::time::Duration::from_millis(500)).await;
    }

    let _ = win.close();

    let access_token =
        access_token_val.ok_or_else(|| "Spotify login cancelled or timed out".to_string())?;
    let client = reqwest::Client::builder()
        .user_agent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
        .build()
        .map_err(|e| e.to_string())?;

    let profile_body = serde_json::json!({
        "operationName": "profileAttributes",
        "variables": {},
        "extensions": {
            "persistedQuery": {
                "version": 1,
                "sha256Hash": "53bcb064f6cd18c23f752bc324a791194d20df612d8e1239c735144ab0399ced"
            }
        }
    });

    let me_resp = client
        .post("https://api-partner.spotify.com/pathfinder/v2/query")
        .bearer_auth(&access_token)
        .header("Origin", "https://open.spotify.com")
        .header("Referer", "https://open.spotify.com/")
        .header("Accept", "application/json")
        .json(&profile_body)
        .send()
        .await
        .map_err(|e| e.to_string())?;
    let me: serde_json::Value = me_resp.json().await.map_err(|e| e.to_string())?;

    let profile = &me["data"]["me"]["profile"];
    let account_name = profile["name"]
        .as_str()
        .or_else(|| profile["username"].as_str())
        .unwrap_or("Spotify User")
        .to_string();
    let account_avatar_url = profile["avatar"]["sources"]
        .as_array()
        .and_then(|imgs| imgs.first())
        .and_then(|img| img["url"].as_str())
        .map(|s| s.to_string());

    let session = SpotifySession {
        is_authenticated: true,
        account_name,
        account_avatar_url,
    };

    let mut guard = AUTH_STATE.lock().map_err(|e| e.to_string())?;
    guard.access_token = access_token;
    guard.session = session.clone();

    Ok(session)
}

#[tauri::command]
pub async fn spotify_list_sources() -> Result<Vec<SpotifySource>, String> {
    let token = {
        let guard = AUTH_STATE.lock().map_err(|e| e.to_string())?;
        if !guard.session.is_authenticated || guard.access_token.is_empty() {
            return Err("Not connected to Spotify".to_string());
        }
        guard.access_token.clone()
    };

    let client = reqwest::Client::builder()
        .user_agent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
        .build()
        .map_err(|e| e.to_string())?;
    let lib_body = serde_json::json!({
        "operationName": "libraryV3",
        "variables": {
            "filters": ["Playlists"],
            "order": null,
            "textFilter": "",
            "features": ["LIKED_SONGS", "YOUR_EPISODES_V2", "PRERELEASES", "EVENTS"],
            "limit": 50,
            "offset": 0,
            "flatten": false,
            "expandedFolders": [],
            "folderUri": null,
            "includeFoldersWhenFlattening": true
        },
        "extensions": {
            "persistedQuery": {
                "version": 1,
                "sha256Hash": "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3"
            }
        }
    });

    let pl_http = client
        .post("https://api-partner.spotify.com/pathfinder/v2/query")
        .bearer_auth(&token)
        .header("Origin", "https://open.spotify.com")
        .header("Referer", "https://open.spotify.com/")
        .header("Accept", "application/json")
        .json(&lib_body)
        .send()
        .await
        .map_err(|e| e.to_string())?;
    let pl_resp: serde_json::Value = pl_http.json().await.map_err(|e| e.to_string())?;

    let mut sources = Vec::new();
    if let Some(items) = pl_resp["data"]["me"]["libraryV3"]["items"].as_array() {
        for entry in items {
            let item = &entry["item"];
            let data = &item["data"];
            let typename = data["__typename"].as_str().unwrap_or("");
            if typename == "PseudoPlaylist" {
                let total = data["count"].as_u64().unwrap_or(0) as usize;
                sources.push(SpotifySource {
                    id: "liked".to_string(),
                    kind: "liked".to_string(),
                    name: data["name"].as_str().unwrap_or("Liked Songs").to_string(),
                    track_count: total,
                    image_url: None,
                });
            } else if typename == "Playlist" {
                let uri = item["_uri"].as_str().or_else(|| data["uri"].as_str()).unwrap_or("");
                let id = uri.rsplit(':').next().unwrap_or("").to_string();
                if id.is_empty() {
                    continue;
                }
                let name = data["name"].as_str().unwrap_or("Playlist").to_string();
                let image_url = data["images"]["items"]
                    .as_array()
                    .and_then(|imgs| imgs.first())
                    .and_then(|img| img["sources"].as_array())
                    .and_then(|s| s.first())
                    .and_then(|s| s["url"].as_str())
                    .map(|s| s.to_string());
                let track_count = data["content"]["totalCount"]
                    .as_u64()
                    .or_else(|| data["tracks"]["totalCount"].as_u64())
                    .unwrap_or(0) as usize;
                sources.push(SpotifySource {
                    id,
                    kind: "playlist".to_string(),
                    name,
                    track_count,
                    image_url,
                });
            }
        }
    }

    let mut join_set = tokio::task::JoinSet::new();
    for (idx, src) in sources.iter().enumerate() {
        if src.kind != "playlist" {
            continue;
        }
        let client = client.clone();
        let token = token.clone();
        let uri = format!("spotify:playlist:{}", src.id);
        join_set.spawn(async move {
            let body = serde_json::json!({
                "operationName": "fetchPlaylist",
                "variables": {
                    "uri": uri,
                    "offset": 0,
                    "limit": 1,
                    "enableWatchFeedEntrypoint": false
                },
                "extensions": {
                    "persistedQuery": {
                        "version": 1,
                        "sha256Hash": "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763"
                    }
                }
            });
            let count = match client
                .post("https://api-partner.spotify.com/pathfinder/v2/query")
                .bearer_auth(&token)
                .header("Origin", "https://open.spotify.com")
                .header("Referer", "https://open.spotify.com/")
                .header("Accept", "application/json")
                .json(&body)
                .send()
                .await
            {
                Ok(resp) => resp
                    .json::<serde_json::Value>()
                    .await
                    .ok()
                    .and_then(|j| j["data"]["playlistV2"]["content"]["totalCount"].as_u64())
                    .unwrap_or(0) as usize,
                Err(_) => 0,
            };
            (idx, count)
        });
    }

    while let Some(res) = join_set.join_next().await {
        if let Ok((idx, count)) = res {
            if let Some(src) = sources.get_mut(idx) {
                src.track_count = count;
            }
        }
    }

    Ok(sources)
}

pub async fn fetch_liked_songs_list() -> Result<crate::spotify::SourceList, String> {
    let token = {
        let guard = AUTH_STATE.lock().map_err(|e| e.to_string())?;
        if !guard.session.is_authenticated || guard.access_token.is_empty() {
            return Err("Not connected to Spotify".to_string());
        }
        guard.access_token.clone()
    };

    let client = reqwest::Client::builder()
        .user_agent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
        .build()
        .map_err(|e| e.to_string())?;

    let mut tracks = Vec::new();
    let mut offset = 0usize;
    let limit = 100usize;

    loop {
        let body = serde_json::json!({
            "operationName": "fetchLibraryTracks",
            "variables": {
                "offset": offset,
                "limit": limit
            },
            "extensions": {
                "persistedQuery": {
                    "version": 1,
                    "sha256Hash": "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240"
                }
            }
        });

        let resp: serde_json::Value = client
            .post("https://api-partner.spotify.com/pathfinder/v2/query")
            .bearer_auth(&token)
            .header("Origin", "https://open.spotify.com")
            .header("Referer", "https://open.spotify.com/")
            .header("Accept", "application/json")
            .json(&body)
            .send()
            .await
            .map_err(|e| e.to_string())?
            .json()
            .await
            .map_err(|e| e.to_string())?;

        let items = resp["data"]["me"]["library"]["tracks"]["items"]
            .as_array()
            .cloned()
            .unwrap_or_default();

        if items.is_empty() {
            break;
        }

        for entry in &items {
            let data = &entry["track"]["data"];
            let title = match data["name"].as_str() {
                Some(t) if !t.is_empty() => t.to_string(),
                _ => continue,
            };
            let artists: Vec<String> = data["artists"]["items"]
                .as_array()
                .map(|arr| {
                    arr.iter()
                        .filter_map(|a| a["profile"]["name"].as_str().map(|s| s.to_string()))
                        .collect()
                })
                .unwrap_or_default();
            let album = data["albumOfTrack"]["name"].as_str().map(|s| s.to_string());
            let duration_ms = data["duration"]["totalMilliseconds"].as_u64();

            tracks.push(crate::spotify::SourceTrack {
                id: None,
                title,
                artists,
                album,
                duration_ms,
                explicit: None,
            });
        }

        let total = resp["data"]["me"]["library"]["tracks"]["totalCount"]
            .as_u64()
            .unwrap_or(0) as usize;
        offset += items.len();
        if offset >= total || items.len() < limit {
            break;
        }
    }

    Ok(crate::spotify::SourceList {
        kind: crate::spotify::ListKind::Liked,
        name: "Liked Songs".to_string(),
        owner: None,
        cover: None,
        url: None,
        skipped: 0,
        truncated: false,
        tracks,
    })
}
