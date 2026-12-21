use std::sync::Arc;
use std::time::Duration;

use core::cache::SnapshotCache;
use innertube::MAIN_CLIENT;
use serde_json::{json, Value};

use crate::shell::UserEvent;
use crate::state::AppState;

const HOME_FRESH: Duration = Duration::from_secs(15 * 60);
const HOME_STALE: Duration = Duration::from_secs(24 * 60 * 60);
const CATALOG_FRESH: Duration = Duration::from_secs(30 * 60);
const CATALOG_STALE: Duration = Duration::from_secs(7 * 24 * 60 * 60);
const PLAYLIST_FRESH: Duration = Duration::from_secs(5 * 60);
const PLAYLIST_STALE: Duration = Duration::from_secs(24 * 60 * 60);
const SEARCH_FRESH: Duration = Duration::from_secs(5 * 60);
const SUGGEST_FRESH: Duration = Duration::from_secs(10 * 60);

pub async fn dispatch(state: Arc<AppState>, cmd: &str, args: Value) -> Result<Value, String> {
    match cmd {
        "ping" => Ok(json!("pong")),
        "app_info" => Ok(json!({
            "name": "Chorus",
            "shell": "wry+tao",
            "version": env!("CARGO_PKG_VERSION"),
            "data_dir": state.data_dir,
            "cache_dir": state.cache_dir,
        })),
        "warm_track" => {
            if let Some(id) = args
                .get("videoId")
                .or_else(|| args.get("video_id"))
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
            {
                state.warm_stream(id.to_owned());
            }
            Ok(Value::Null)
        }
        "prefetch_page" => {
            let kind = args.get("kind").and_then(Value::as_str).unwrap_or("");
            let id = args.get("id").and_then(Value::as_str).unwrap_or("");
            if !id.is_empty() && state.afford_prefetch() {
                let st = Arc::clone(&state);
                let kind = kind.to_owned();
                let id = id.to_owned();
                tokio::spawn(async move {
                    match kind.as_str() {
                        "album" => {
                            let key = format!("album:{id}");
                            let st_inner = Arc::clone(&st);
                            let _ = st
                                .cached_or_fetch(key, CATALOG_FRESH, CATALOG_STALE, move || async move {
                                    let client = st_inner
                                        .clients
                                        .get(MAIN_CLIENT)
                                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                                    let p = st_inner
                                        .it
                                        .album(client, &id)
                                        .await
                                        .map_err(|e| e.to_string())?;
                                    serde_json::to_value(p).map_err(|e| e.to_string())
                                })
                                .await;
                        }
                        "artist" => {
                            let key = format!("artist:{id}");
                            let st_inner = Arc::clone(&st);
                            let _ = st
                                .cached_or_fetch(key, CATALOG_FRESH, CATALOG_STALE, move || async move {
                                    let client = st_inner
                                        .clients
                                        .get(MAIN_CLIENT)
                                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                                    let p = st_inner
                                        .it
                                        .artist(client, &id)
                                        .await
                                        .map_err(|e| e.to_string())?;
                                    serde_json::to_value(p).map_err(|e| e.to_string())
                                })
                                .await;
                        }
                        "playlist" => {
                            let key = format!("playlist:{id}");
                            let st_inner = Arc::clone(&st);
                            let _ = st
                                .cached_or_fetch(key, PLAYLIST_FRESH, PLAYLIST_STALE, move || async move {
                                    let client = st_inner
                                        .clients
                                        .get(MAIN_CLIENT)
                                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                                    let p = st_inner
                                        .it
                                        .playlist(client, &id, None)
                                        .await
                                        .map_err(|e| e.to_string())?;
                                    serde_json::to_value(p).map_err(|e| e.to_string())
                                })
                                .await;
                        }
                        _ => {}
                    }
                });
            }
            Ok(Value::Null)
        }
        "clear_page_cache" => {
            state.cache.clear();
            Ok(Value::Null)
        }
        "vault_stats" => {
            let (count, bytes, max_bytes) = state.vault.stats();
            Ok(json!({
                "count": count,
                "bytes": bytes,
                "maxBytes": max_bytes,
            }))
        }
        "clear_audio_vault" => {
            state.vault.clear();
            Ok(Value::Null)
        }
        "get_home" => {
            let params = args.get("params").and_then(Value::as_str).map(str::to_owned);
            let key = format!("home:{}", params.as_deref().unwrap_or("default"));
            let st = Arc::clone(&state);
            state
                .cached_or_fetch(key, HOME_FRESH, HOME_STALE, move || async move {
                    let client = st
                        .clients
                        .get(MAIN_CLIENT)
                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                    let page = st
                        .it
                        .home(client, params.as_deref())
                        .await
                        .map_err(|e| e.to_string())?;
                    serde_json::to_value(page).map_err(|e| e.to_string())
                })
                .await
        }
        "get_home_continuation" | "get_home_more" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let token = args
                .get("token")
                .or_else(|| args.get("continuation"))
                .and_then(Value::as_str)
                .ok_or_else(|| "missing continuation token".to_string())?;
            let page = state
                .it
                .home_continuation(client, token)
                .await
                .map_err(|e| e.to_string())?;
            serde_json::to_value(page).map_err(|e| e.to_string())
        }
        "get_moods" => {
            let st = Arc::clone(&state);
            state
                .cached_or_fetch("moods:all".to_string(), HOME_FRESH, HOME_STALE, move || async move {
                    let client = st
                        .clients
                        .get(MAIN_CLIENT)
                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                    let sections = st.it.moods(client).await.map_err(|e| e.to_string())?;
                    serde_json::to_value(sections).map_err(|e| e.to_string())
                })
                .await
        }
        "get_browse_grid" => {
            let browse_id = args
                .get("id")
                .or_else(|| args.get("browseId"))
                .or_else(|| args.get("browse_id"))
                .and_then(Value::as_str)
                .ok_or_else(|| "missing browseId".to_string())?
                .to_owned();
            let params = args.get("params").and_then(Value::as_str).map(str::to_owned);
            let key = format!("grid:{browse_id}:{}", params.as_deref().unwrap_or(""));
            let st = Arc::clone(&state);
            state
                .cached_or_fetch(key, HOME_FRESH, HOME_STALE, move || async move {
                    let client = st
                        .clients
                        .get(MAIN_CLIENT)
                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                    let page = st
                        .it
                        .browse_grid(client, &browse_id, params.as_deref())
                        .await
                        .map_err(|e| e.to_string())?;
                    serde_json::to_value(page).map_err(|e| e.to_string())
                })
                .await
        }
        "get_album" => {
            let browse_id = args
                .get("browseId")
                .or_else(|| args.get("browse_id"))
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .ok_or_else(|| "missing album id".to_string())?
                .to_owned();
            let key = format!("album:{browse_id}");
            let st = Arc::clone(&state);
            state
                .cached_or_fetch(key, CATALOG_FRESH, CATALOG_STALE, move || async move {
                    let client = st
                        .clients
                        .get(MAIN_CLIENT)
                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                    let page = st
                        .it
                        .album(client, &browse_id)
                        .await
                        .map_err(|e| e.to_string())?;
                    serde_json::to_value(page).map_err(|e| e.to_string())
                })
                .await
        }
        "get_artist" => {
            let browse_id = args
                .get("browseId")
                .or_else(|| args.get("browse_id"))
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .ok_or_else(|| "missing artist id".to_string())?
                .to_owned();
            let key = format!("artist:{browse_id}");
            let st = Arc::clone(&state);
            state
                .cached_or_fetch(key, CATALOG_FRESH, CATALOG_STALE, move || async move {
                    let client = st
                        .clients
                        .get(MAIN_CLIENT)
                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                    let page = st
                        .it
                        .artist(client, &browse_id)
                        .await
                        .map_err(|e| e.to_string())?;
                    serde_json::to_value(page).map_err(|e| e.to_string())
                })
                .await
        }
        "get_artist_appears_on" => {
            let browse_id = args
                .get("id")
                .or_else(|| args.get("browseId"))
                .or_else(|| args.get("browse_id"))
                .and_then(Value::as_str)
                .ok_or_else(|| "missing browseId".to_string())?
                .to_owned();
            let songs_id = args
                .get("songsId")
                .or_else(|| args.get("params"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_owned();
            let key = format!("artist_appears:{browse_id}:{songs_id}");
            let st = Arc::clone(&state);
            state
                .cached_or_fetch(key, CATALOG_FRESH, CATALOG_STALE, move || async move {
                    let client = st
                        .clients
                        .get(MAIN_CLIENT)
                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                    let page = st
                        .it
                        .artist_appears_on(client, &browse_id, &songs_id)
                        .await
                        .map_err(|e| e.to_string())?;
                    serde_json::to_value(page).map_err(|e| e.to_string())
                })
                .await
        }
        "get_playlist" => {
            let browse_id = args
                .get("browseId")
                .or_else(|| args.get("browse_id"))
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .ok_or_else(|| "missing playlist id".to_string())?
                .to_owned();
            let key = format!("playlist:{browse_id}");
            let st = Arc::clone(&state);
            state
                .cached_or_fetch(key, PLAYLIST_FRESH, PLAYLIST_STALE, move || async move {
                    let client = st
                        .clients
                        .get(MAIN_CLIENT)
                        .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
                    let page = st
                        .it
                        .playlist(client, &browse_id, None)
                        .await
                        .map_err(|e| e.to_string())?;
                    serde_json::to_value(page).map_err(|e| e.to_string())
                })
                .await
        }
        "get_playlist_more" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let token = args
                .get("token")
                .or_else(|| args.get("continuation"))
                .and_then(Value::as_str)
                .ok_or_else(|| "missing continuation token".to_string())?;
            let page = state
                .it
                .playlist_continuation(client, token)
                .await
                .map_err(|e| e.to_string())?;
            serde_json::to_value(page).map_err(|e| e.to_string())
        }
        "get_playlist_suggestions" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let playlist_id = args
                .get("playlistId")
                .or_else(|| args.get("playlist_id"))
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .ok_or_else(|| "missing playlistId".to_string())?;
            let token = args.get("token").and_then(Value::as_str);
            let page = state
                .it
                .playlist_suggestions(client, playlist_id, token)
                .await
                .map_err(|e| e.to_string())?;
            serde_json::to_value(page).map_err(|e| e.to_string())
        }
        "get_history" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let groups = state
                .it
                .history(client)
                .await
                .map_err(|e| e.to_string())?;
            serde_json::to_value(groups).map_err(|e| e.to_string())
        }
        "get_account" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let info = state
                .it
                .account_menu(client)
                .await
                .map_err(|e| e.to_string())?;
            serde_json::to_value(info).map_err(|e| e.to_string())
        }
        "get_live_now" => {
            let Some(client) = state.clients.get(MAIN_CLIENT) else {
                return Ok(json!([]));
            };
            let query = args.get("query").and_then(Value::as_str).unwrap_or("music live");
            match state.it.live_now(client, query).await {
                Ok(items) => {
                    let out: Vec<Value> = items
                        .into_iter()
                        .map(|lv| {
                            json!({
                                "item": lv.item,
                                "watching": lv.watching,
                                "official": lv.official,
                            })
                        })
                        .collect();
                    Ok(Value::Array(out))
                }
                Err(_) => Ok(json!([])),
            }
        }
        "get_playback" => {
            let q = state.queue.lock().await;
            let current = if q.index >= 0 {
                q.items.get(q.index as usize).cloned()
            } else {
                None
            };
            let (speed, semitones, reverb) = state
                .player
                .as_ref()
                .and_then(|p| p.lock().ok())
                .map(|g| g.playback_params())
                .unwrap_or((1.0, 0, player::Reverb::default()));
            let playing = state.is_playing();
            Ok(json!({
                "playing": playing,
                "paused": !playing,
                "position": q.position,
                "duration": q.duration,
                "volume": q.volume,
                "repeat": q.repeat,
                "shuffle": q.shuffle,
                "speed": speed,
                "semitones": semitones,
                "reverb": reverb,
                "current": current,
                "index": q.index,
            }))
        }
        "get_queue" => {
            let q = state.queue.lock().await;
            Ok(json!({
                "items": q.items,
                "currentIndex": q.index.max(0),
                "repeat": q.repeat,
                "shuffle": q.shuffle,
                "sourceId": q.source_id,
                "sourceName": q.source_name,
            }))
        }
        "play" => {
            let (seed_vid, autoplay_on) = if let Some(item) = args.get("item").cloned() {
                let vid = item
                    .get("video_id")
                    .or_else(|| item.get("videoId"))
                    .and_then(Value::as_str)
                    .map(str::to_owned);
                let mut q = state.queue.lock().await;
                q.items.clear();
                q.items.push(item);
                q.index = 0;
                q.position = 0.0;
                q.duration = 0.0;
                q.continuation = None;
                q.source_id = None;
                q.source_name = None;
                (vid, q.autoplay)
            } else {
                (None, false)
            };
            let gen = state.bump_generation();
            state.set_playing(true);
            state.emit_queue().await;
            state.emit_playback().await;
            state.start_current().await;
            if autoplay_on {
                if let Some(vid) = seed_vid.filter(|s| !s.is_empty()) {
                    state.seed_radio_queue(vid, gen);
                }
            }
            Ok(Value::Null)
        }
        "play_index" => {
            let idx = args.get("index").and_then(Value::as_i64).unwrap_or(0);
            {
                let mut q = state.queue.lock().await;
                if idx >= 0 && (idx as usize) < q.items.len() {
                    q.index = idx;
                    q.position = 0.0;
                    q.duration = 0.0;
                }
            }
            state.bump_generation();
            state.set_playing(true);
            state.emit_queue().await;
            state.emit_playback().await;
            state.start_current().await;
            state.extend_queue_if_needed();
            Ok(Value::Null)
        }
        "set_autoplay" => {
            let enabled = args
                .get("enabled")
                .or_else(|| args.get("autoplay"))
                .and_then(Value::as_bool)
                .unwrap_or(true);
            state
                .db
                .set_setting("autoplay", if enabled { "true" } else { "false" });
            let seed = {
                let mut q = state.queue.lock().await;
                q.autoplay = enabled;
                if enabled && q.items.len() == 1 && q.index == 0 {
                    q.items[0]
                        .get("video_id")
                        .or_else(|| q.items[0].get("videoId"))
                        .and_then(Value::as_str)
                        .map(str::to_owned)
                } else {
                    None
                }
            };
            state.emit_queue().await;
            if let Some(vid) = seed.filter(|s| !s.is_empty()) {
                state.seed_radio_queue(vid, state.generation());
            }
            Ok(Value::Null)
        }
        "move_in_queue" => {
            let from = args.get("from").and_then(Value::as_u64).map(|i| i as usize);
            let to = args.get("to").and_then(Value::as_u64).map(|i| i as usize);
            if let (Some(from), Some(to)) = (from, to) {
                let mut q = state.queue.lock().await;
                let min_idx = if q.index >= 0 { (q.index + 1) as usize } else { 0 };
                if from >= min_idx && from < q.items.len() && to >= min_idx && to < q.items.len() && from != to {
                    let item = q.items.remove(from);
                    q.items.insert(to, item);
                }
            }
            state.emit_queue().await;
            Ok(Value::Null)
        }
        "clear_queue" => {
            {
                let mut q = state.queue.lock().await;
                if q.index >= 0 && (q.index as usize) < q.items.len() {
                    let idx = q.index as usize;
                    let keep = q.items.remove(idx);
                    q.items.clear();
                    q.items.push(keep);
                    q.index = 0;
                } else {
                    q.items.clear();
                    q.index = -1;
                }
                q.continuation = None;
            }
            state.emit_queue().await;
            Ok(Value::Null)
        }
        "set_repeat" => {
            let mode = args
                .get("mode")
                .or_else(|| args.get("repeat"))
                .and_then(Value::as_str)
                .unwrap_or("off");
            let normalized = match mode {
                "all" | "one" | "off" => mode,
                _ => "off",
            };
            {
                let mut q = state.queue.lock().await;
                q.repeat = normalized.to_string();
            }
            state.emit_queue().await;
            Ok(Value::Null)
        }
        "set_shuffle" => {
            let enabled = args
                .get("enabled")
                .or_else(|| args.get("shuffle"))
                .and_then(Value::as_bool)
                .unwrap_or(false);
            {
                let mut q = state.queue.lock().await;
                q.shuffle = enabled;
                if enabled && q.index >= 0 && (q.index as usize + 1) < q.items.len() {
                    let start = (q.index + 1) as usize;
                    let len = q.items.len() - start;
                    for i in (1..len).rev() {
                        let j = (rand::random::<u64>() as usize) % (i + 1);
                        q.items.swap(start + i, start + j);
                    }
                }
            }
            state.emit_queue().await;
            Ok(Value::Null)
        }
        "play_next" => {
            if let Some(item) = args.get("item").cloned() {
                let mut q = state.queue.lock().await;
                let insert_at = if q.index >= 0 {
                    (q.index as usize + 1).min(q.items.len())
                } else {
                    0
                };
                q.items.insert(insert_at, item);
            }
            state.emit_queue().await;
            Ok(Value::Null)
        }
        "add_to_queue" => {
            if let Some(item) = args.get("item").cloned() {
                let mut q = state.queue.lock().await;
                q.items.push(item);
            }
            state.emit_queue().await;
            Ok(Value::Null)
        }
        "remove_from_queue" => {
            if let Some(idx) = args.get("index").and_then(Value::as_u64).map(|i| i as usize) {
                let mut q = state.queue.lock().await;
                if idx < q.items.len() {
                    q.items.remove(idx);
                    if q.items.is_empty() {
                        q.index = -1;
                    } else if q.index as usize >= q.items.len() {
                        q.index = q.items.len() as i64 - 1;
                    }
                }
            }
            state.emit_queue().await;
            Ok(Value::Null)
        }
        "clear_queued" => {
            {
                let mut q = state.queue.lock().await;
                q.items.clear();
                q.index = -1;
                q.position = 0.0;
            }
            state.set_playing(false);
            state.emit_queue().await;
            state.emit_playback().await;
            Ok(Value::Null)
        }
        "next_track" => {
            {
                let mut q = state.queue.lock().await;
                if !q.items.is_empty() {
                    let next = q.index + 1;
                    if (next as usize) < q.items.len() {
                        q.index = next;
                        q.position = 0.0;
                        q.duration = 0.0;
                    } else if q.repeat == "all" {
                        q.index = 0;
                        q.position = 0.0;
                        q.duration = 0.0;
                    }
                }
            }
            state.bump_generation();
            state.emit_queue().await;
            state.emit_playback().await;
            state.start_current().await;
            Ok(Value::Null)
        }
        "prev_track" | "back_to_previous" => {
            {
                let mut q = state.queue.lock().await;
                if q.index > 0 {
                    q.index -= 1;
                    q.position = 0.0;
                    q.duration = 0.0;
                } else if !q.items.is_empty() {
                    q.position = 0.0;
                    q.duration = 0.0;
                }
            }
            state.bump_generation();
            state.emit_queue().await;
            state.emit_playback().await;
            state.start_current().await;
            Ok(Value::Null)
        }
        "get_eq" => {
            let enabled = state
                .db
                .get_setting("eq_enabled")
                .map(|v| v == "true")
                .unwrap_or(false);
            let auto_preamp = state
                .db
                .get_setting("eq_auto_preamp")
                .map(|v| v != "false")
                .unwrap_or(true);
            let preamp_db = state
                .db
                .get_setting("eq_preamp_db")
                .and_then(|v| v.parse::<f64>().ok())
                .unwrap_or(0.0);
            let bands: Vec<f64> = state
                .db
                .get_setting("eq_bands")
                .and_then(|raw| serde_json::from_str::<Vec<f64>>(&raw).ok())
                .filter(|v| v.len() == 10)
                .unwrap_or_else(|| vec![0.0; 10]);
            Ok(json!({
                "enabled": enabled,
                "autoPreamp": auto_preamp,
                "preampDb": preamp_db,
                "bands": bands,
            }))
        }
        "set_eq" => {
            let enabled = args.get("enabled").and_then(Value::as_bool).unwrap_or(false);
            let auto_preamp = args.get("autoPreamp").and_then(Value::as_bool).unwrap_or(true);
            let user_preamp = args.get("preampDb").and_then(Value::as_f64).unwrap_or(0.0).clamp(-18.0, 12.0);
            let mut bands = [0.0f64; 10];
            if let Some(arr) = args.get("bands").and_then(Value::as_array) {
                for (i, v) in arr.iter().take(10).enumerate() {
                    bands[i] = v.as_f64().unwrap_or(0.0).clamp(-12.0, 12.0);
                }
            }
            let effective_preamp = if auto_preamp {
                let max_boost = bands.iter().copied().fold(0.0f64, f64::max);
                let overlap_margin = if bands.iter().filter(|&&b| b > 1.0).count() >= 2 { 1.0 } else { 0.0 };
                user_preamp.min((-(max_boost + overlap_margin)).max(-18.0))
            } else {
                user_preamp
            };
            state.db.set_setting("eq_enabled", if enabled { "true" } else { "false" });
            state.db.set_setting("eq_auto_preamp", if auto_preamp { "true" } else { "false" });
            state.db.set_setting("eq_preamp_db", &format!("{user_preamp:.1}"));
            if let Ok(raw) = serde_json::to_string(&bands.to_vec()) {
                state.db.set_setting("eq_bands", &raw);
            }
            if let Some(p) = &state.player {
                if let Ok(guard) = p.lock() {
                    let _ = guard.set_eq(enabled, effective_preamp, bands);
                }
            }
            Ok(json!({
                "enabled": enabled,
                "autoPreamp": auto_preamp,
                "preampDb": user_preamp,
                "effectivePreampDb": effective_preamp,
                "bands": bands,
            }))
        }
        "set_volume" => {
            if let Some(v) = args.get("volume").and_then(Value::as_f64) {
                let clamped = v.clamp(0.0, 100.0);
                let mut q = state.queue.lock().await;
                q.volume = clamped;
                if let Some(p) = &state.player {
                    if let Ok(guard) = p.lock() {
                        let _ = guard.set_volume(clamped as i64);
                    }
                }
                let mut pb = listen_protocol::Playback::new(listen_protocol::PlaybackKind::SetVolume);
                pb.volume = (clamped / 100.0).clamp(0.0, 1.0);
                state.lt.broadcast_playback(pb.clone());
                state.link.publish_playback(pb);
            }
            state.emit_playback().await;
            Ok(Value::Null)
        }
        "seek" => {
            if let Some(pos) = args
                .get("position")
                .or_else(|| args.get("secs"))
                .and_then(Value::as_f64)
            {
                let clamped = pos.max(0.0);
                let mut q = state.queue.lock().await;
                q.position = clamped;
                if let Some(p) = &state.player {
                    if let Ok(guard) = p.lock() {
                        let _ = guard.seek(clamped);
                    }
                }
                let pb = listen_protocol::Playback::at(
                    listen_protocol::PlaybackKind::Seek,
                    (clamped * 1000.0) as i64,
                );
                state.lt.broadcast_playback(pb.clone());
                state.link.publish_playback(pb);
            }
            state.emit_playback().await;
            Ok(Value::Null)
        }
        "toggle_shuffle" => {
            let shuffle = {
                let mut q = state.queue.lock().await;
                q.shuffle = !q.shuffle;
                q.shuffle
            };
            state.emit_queue().await;
            state.emit_playback().await;
            Ok(json!(shuffle))
        }
        "get_global_hotkeys" => {
            let saved = state
                .db
                .get_setting("global_hotkeys")
                .and_then(|s| serde_json::from_str::<Value>(&s).ok())
                .unwrap_or_else(|| json!({}));
            Ok(saved)
        }
        "can_self_update" => Ok(json!(false)),
        "fullscreen_toggle" => {
            let next = !state.is_fullscreen();
            state.set_fullscreen(next);
            state.shell.send(UserEvent::WindowSetFullscreen(next));
            Ok(json!(next))
        }
        "search" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let query = args
                .get("query")
                .and_then(Value::as_str)
                .ok_or_else(|| "missing query".to_string())?
                .to_owned();
            let key = format!("search:songs:{}", query.trim().to_lowercase());
            if let Some(hit) = state.cache.get_mem(&key, SEARCH_FRESH) {
                return Ok(hit);
            }
            let started = SnapshotCache::now_secs();
            let songs = state
                .it
                .search_songs(client, &query, false)
                .await
                .map_err(|e| e.to_string())?;
            let val = serde_json::to_value(songs).map_err(|e| e.to_string())?;
            state.cache.put_mem(&key, val.clone(), started);
            Ok(val)
        }
        "search_all" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let query = args
                .get("query")
                .and_then(Value::as_str)
                .ok_or_else(|| "missing query".to_string())?
                .to_owned();
            let include_videos = args
                .get("include_videos")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let key = format!("search:all:{}:{include_videos}", query.trim().to_lowercase());
            if let Some(hit) = state.cache.get_mem(&key, SEARCH_FRESH) {
                return Ok(hit);
            }
            let started = SnapshotCache::now_secs();
            let results = state
                .it
                .search_all(client, &query, include_videos)
                .await
                .map_err(|e| e.to_string())?;
            let val = serde_json::to_value(results).map_err(|e| e.to_string())?;
            state.cache.put_mem(&key, val.clone(), started);
            Ok(val)
        }
        "search_suggestions" | "get_search_suggestions" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let query = args.get("query").and_then(Value::as_str).unwrap_or("").to_owned();
            let key = format!("search:suggest:{}", query.trim().to_lowercase());
            if let Some(hit) = state.cache.get_mem(&key, SUGGEST_FRESH) {
                return Ok(hit);
            }
            let started = SnapshotCache::now_secs();
            let suggestions = state
                .it
                .search_suggestions(client, &query)
                .await
                .map_err(|e| e.to_string())?;
            let val = serde_json::to_value(suggestions).map_err(|e| e.to_string())?;
            state.cache.put_mem(&key, val.clone(), started);
            Ok(val)
        }
        "search_cards" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let query = args.get("query").and_then(Value::as_str).unwrap_or("").to_owned();
            let category = args
                .get("category")
                .or_else(|| args.get("params"))
                .and_then(Value::as_str)
                .unwrap_or("albums")
                .to_owned();
            let key = format!("search:cards:{category}:{}", query.trim().to_lowercase());
            if let Some(hit) = state.cache.get_mem(&key, SEARCH_FRESH) {
                return Ok(hit);
            }
            let started = SnapshotCache::now_secs();
            let items = state
                .it
                .search_cards(client, &query, &category)
                .await
                .map_err(|e| e.to_string())?;
            let val = serde_json::to_value(items).map_err(|e| e.to_string())?;
            state.cache.put_mem(&key, val.clone(), started);
            Ok(val)
        }
        "search_videos" => {
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let query = args.get("query").and_then(Value::as_str).unwrap_or("").to_owned();
            let key = format!("search:videos:{}", query.trim().to_lowercase());
            if let Some(hit) = state.cache.get_mem(&key, SEARCH_FRESH) {
                return Ok(hit);
            }
            let started = SnapshotCache::now_secs();
            let items = state
                .it
                .search_videos(client, &query)
                .await
                .map_err(|e| e.to_string())?;
            let val = serde_json::to_value(items).map_err(|e| e.to_string())?;
            state.cache.put_mem(&key, val.clone(), started);
            Ok(val)
        }

        "quit_app" => {
            state.shell.shutdown();
            Ok(Value::Null)
        }
        "show_main" => {
            state.shell.send(UserEvent::WindowShow);
            state.shell.send(UserEvent::FocusMain);
            Ok(json!(true))
        }
        "log_ui" => {
            if let Some(msg) = args.get("message").or_else(|| args.get("msg")).and_then(Value::as_str) {
                eprintln!("[ui] {msg}");
            }
            Ok(Value::Null)
        }
        "network_reachable" => Ok(json!(true)),
        "service_uptime" => Ok(json!(0)),
        "release_notes" => Ok(json!("")),
        "take_launch_args" => {
            let a: Vec<String> = std::env::args().skip(1).collect();
            Ok(json!(a))
        }
        "open_external" => {
            if let Some(url) = args.get("url").and_then(Value::as_str) {
                #[cfg(target_os = "windows")]
                let _ = std::process::Command::new("cmd")
                    .args(["/C", "start", "", url])
                    .spawn();
            }
            Ok(Value::Null)
        }
        "global_hotkeys_on_wayland" => Ok(json!(false)),
        "set_setting" => {
            if let (Some(key), Some(value)) = (
                args.get("key").and_then(Value::as_str),
                args.get("value"),
            ) {
                let val_str = match value {
                    Value::String(s) => s.clone(),
                    other => other.to_string(),
                };
                state.db.set_setting(key, &val_str);
            }
            Ok(Value::Null)
        }
        "set_lyrics_offset" => {
            if let (Some(vid), Some(offset)) = (
                args.get("videoId").and_then(Value::as_str),
                args.get("offsetMs").and_then(Value::as_i64),
            ) {
                state
                    .db
                    .set_setting(&format!("lyrics_offset:{vid}"), &offset.to_string());
            }
            Ok(Value::Null)
        }
        "set_window_blur" => {
            if let Some(v) = args.get("enabled").or_else(|| args.get("blur")).and_then(Value::as_bool) {
                state.db.set_setting("window_blur", if v { "true" } else { "false" });
            }
            Ok(Value::Null)
        }
        "set_webview_opaque" => {
            if let Some(v) = args.get("opaque").and_then(Value::as_bool) {
                state.db.set_setting("webview_opaque", if v { "true" } else { "false" });
            }
            Ok(Value::Null)
        }
        "get_settings" => {
            let mut map = serde_json::Map::new();
            for (k, v) in state.db.all_settings() {
                map.insert(k, Value::String(v));
            }
            Ok(Value::Object(map))
        }
        "playlist_index" => {
            let map = state.db.playlist_memberships();
            serde_json::to_value(map).map_err(|e| e.to_string())
        }
        "sync_playlist_index" => {
            let map = state.db.playlist_memberships();
            serde_json::to_value(map).map_err(|e| e.to_string())
        }
        "get_mood_art" => {
            use futures_util::StreamExt;
            let params: Vec<String> = args
                .get("params")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(|v| v.as_str().map(str::to_owned))
                        .collect()
                })
                .unwrap_or_default();
            if params.is_empty() {
                if let Some(id) = args.get("id").or_else(|| args.get("mood")).and_then(Value::as_str) {
                    let art = state.db.get_setting(&format!("mood_art:{id}"));
                    return Ok(art.map(Value::String).unwrap_or(Value::Null));
                }
                return Ok(json!({}));
            }
            let client = state
                .clients
                .get(MAIN_CLIENT)
                .ok_or_else(|| "missing MAIN_CLIENT profile".to_string())?;
            let it = &state.it;
            let cache = &state.cache;
            let map: std::collections::HashMap<String, String> = futures_util::stream::iter(params)
                .map(|p| async move {
                    let key = format!("mood_art:{p}");
                    if let core::cache::CacheHit::Fresh(Value::String(url))
                    | core::cache::CacheHit::Stale(Value::String(url)) =
                        cache.get(&key, Duration::from_secs(24 * 60 * 60), Duration::from_secs(7 * 24 * 60 * 60))
                    {
                        return Some((p, url));
                    }
                    let items = it
                        .browse_grid(client, "FEmusic_moods_and_genres_category", Some(&p))
                        .await
                        .ok()?;
                    let url = items.into_iter().find_map(|i| i.thumbnail)?;
                    cache.put_newer(&key, Value::String(url.clone()), SnapshotCache::now_secs());
                    Some((p, url))
                })
                .buffer_unordered(6)
                .filter_map(|entry| async move { entry })
                .collect()
                .await;
            serde_json::to_value(map).map_err(|e| e.to_string())
        }
        "local_playlists" => {
            let list: Vec<Value> = state
                .db
                .local_playlists()
                .into_iter()
                .map(|p| {
                    json!({
                        "id": format!("local_pl_{}", p.id),
                        "title": p.title,
                        "description": p.description,
                        "count": p.count,
                        "kind": "playlist",
                        "isLocal": true,
                    })
                })
                .collect();
            Ok(Value::Array(list))
        }
        "get_library" => {
            let Some(client) = state.clients.get(MAIN_CLIENT) else {
                return Ok(json!([]));
            };
            match state.it.library_playlists(client).await {
                Ok(items) => serde_json::to_value(items).map_err(|e| e.to_string()),
                Err(_) => Ok(json!([])),
            }
        }
        "get_library_albums" => {
            let Some(client) = state.clients.get(MAIN_CLIENT) else {
                return Ok(json!([]));
            };
            match state.it.library_albums(client).await {
                Ok(items) => serde_json::to_value(items).map_err(|e| e.to_string()),
                Err(_) => Ok(json!([])),
            }
        }
        "get_library_artists" => {
            let Some(client) = state.clients.get(MAIN_CLIENT) else {
                return Ok(json!([]));
            };
            match state.it.library_artists(client).await {
                Ok(items) => serde_json::to_value(items).map_err(|e| e.to_string()),
                Err(_) => Ok(json!([])),
            }
        }
        "get_library_subscriptions" => {
            let Some(client) = state.clients.get(MAIN_CLIENT) else {
                return Ok(json!([]));
            };
            match state.it.library_subscriptions(client).await {
                Ok(items) => serde_json::to_value(items).map_err(|e| e.to_string()),
                Err(_) => Ok(json!([])),
            }
        }
        "get_upload_albums" => {
            let Some(client) = state.clients.get(MAIN_CLIENT) else {
                return Ok(json!([]));
            };
            match state.it.upload_albums(client).await {
                Ok(items) => serde_json::to_value(items).map_err(|e| e.to_string()),
                Err(_) => Ok(json!([])),
            }
        }
        "get_stream_clients" => Ok(json!(["rustypipe", MAIN_CLIENT, innertube::LYRICS_TIMED_CLIENT])),
        "spotify_list_sources" => {
            let sp = state.integrations.spotify.lock().await;
            Ok(Value::Array(sp.sources.clone()))
        }
        "readonly_playlists" => {
            let list = state
                .db
                .get_setting("readonly_playlists")
                .and_then(|s| serde_json::from_str::<Value>(&s).ok())
                .unwrap_or_else(|| json!([]));
            Ok(list)
        }
        "get_local_library" => {
            let folders: Vec<String> = state
                .db
                .get_setting("local_folders")
                .and_then(|s| serde_json::from_str(&s).ok())
                .unwrap_or_default();
            let tracks: Vec<Value> = state
                .db
                .local_tracks(None)
                .into_iter()
                .map(|t| {
                    json!({
                        "path": t.path,
                        "title": t.title,
                        "artist": t.artist,
                        "album": t.album,
                        "album_key": t.album_key,
                        "duration_secs": t.duration_secs,
                        "track_no": t.track_no,
                        "disc_no": t.disc_no,
                    })
                })
                .collect();
            Ok(json!({ "folders": folders, "tracks": tracks }))
        }
        "get_comments" => {
            let video_id = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            let epoch = if !video_id.is_empty() {
                state.comments.start(video_id).await
            } else {
                state.comments.clear().await;
                state.comments.epoch().await
            };
            Ok(json!({ "threads": [], "continuation": null, "epoch": epoch }))
        }
        "cipher_status" => Ok(json!({ "ready": false })),
        "diagnostics_summary" | "diagnostics" => {
            let q = state.queue.lock().await;
            Ok(json!({
                "shell": "wry+tao",
                "player_ready": state.player.is_some(),
                "stream_resolver": "rustypipe",
                "data_dir": state.data_dir.to_string_lossy(),
                "cache_dir": state.cache_dir.to_string_lossy(),
                "queue_len": q.items.len(),
                "playing": state.is_playing(),
                "tray": true,
                "smtc": cfg!(target_os = "windows"),
            }))
        }
        "lastfm_status" => {
            let connected = state.db.get_setting("lastfm_session").is_some();
            let user = state.db.get_setting("lastfm_user");
            Ok(json!({ "connected": connected, "username": user }))
        }
        "listenbrainz_status" => {
            let token = state.db.get_setting("listenbrainz_token");
            let connected = token
                .as_deref()
                .map(core::listenbrainz::is_valid_token)
                .unwrap_or(false);
            let user = state.db.get_setting("listenbrainz_user");
            Ok(json!({ "connected": connected, "username": user }))
        }
        "link_state" => {
            serde_json::to_value(state.link.snapshot()).map_err(|e| e.to_string())
        }
        "lt_get_state" => {
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "karaoke_engine_status" | "karaoke_model_status" => {
            Ok(json!({ "ready": false, "installed": false }))
        }
        "neural_aligner_status" => {
            let tier = state
                .db
                .get_setting("neural_aligner_tier")
                .map(|k| core::lyrics_aligner::AlignerTier::from_key(&k))
                .unwrap_or(core::lyrics_aligner::AlignerTier::Medium);
            let st = core::lyrics_aligner::status(&state.data_dir, false, tier);
            serde_json::to_value(st).map_err(|e| e.to_string())
        }
        "karaoke_device_get" => {
            let dev = state
                .db
                .get_setting("karaoke_device")
                .unwrap_or_else(|| "cpu".to_string());
            Ok(json!(dev))
        }
        "karaoke_cache_limit_mb" => {
            let mb = state
                .db
                .get_setting("karaoke_cache_limit_mb")
                .and_then(|s| s.parse::<u64>().ok())
                .unwrap_or(1024);
            Ok(json!(mb))
        }
        // Basic playback toggles backed by AppState
        "toggle_pause" => {
            let next = !state.is_playing();
            if let Some(p) = &state.player {
                if let Ok(guard) = p.lock() {
                    let _ = if next { guard.play() } else { guard.pause() };
                }
            }
            state.set_playing(next);
            let pos_ms = (state.queue.lock().await.position.max(0.0) * 1000.0) as i64;
            let mut pb = listen_protocol::Playback::at(
                if next {
                    listen_protocol::PlaybackKind::Play
                } else {
                    listen_protocol::PlaybackKind::Pause
                },
                pos_ms,
            );
            pb.playing = next;
            state.lt.broadcast_playback(pb.clone());
            state.link.publish_playback(pb);
            Ok(json!({ "playing": next }))
        }
        "playback_clock" => {
            let q = state.queue.lock().await;
            Ok(json!({
                "playing": state.is_playing(),
                "position": q.position,
                "duration": q.duration,
            }))
        }
        "play_playlist" => {
            if let Some(items) = args.get("items").and_then(Value::as_array).cloned() {
                let start = args.get("start").and_then(Value::as_i64).unwrap_or(0);
                let shuffle = args
                    .get("shuffle")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let source_id = args
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .map(|s| s.to_string());
                let source_name = args
                    .get("sourceName")
                    .and_then(Value::as_str)
                    .map(|s| s.to_string());
                let mut q = state.queue.lock().await;
                q.items = items;
                q.index = if q.items.is_empty() {
                    -1
                } else {
                    start.clamp(0, (q.items.len() - 1) as i64)
                };
                q.shuffle = shuffle;
                q.source_id = source_id;
                q.source_name = source_name;
                q.position = 0.0;
            }
            state.bump_generation();
            state.set_playing(true);
            state.emit_queue().await;
            state.emit_playback().await;
            state.start_current().await;
            Ok(Value::Null)
        }

        "set_playback_params" => {
            if let Some(p) = &state.player {
                let speed = args.get("speed").and_then(Value::as_f64).unwrap_or(1.0);
                let semitones = args.get("semitones").and_then(Value::as_i64).unwrap_or(0) as i32;
                let reverb = args
                    .get("reverb")
                    .and_then(|v| serde_json::from_value(v.clone()).ok())
                    .unwrap_or_default();
                if let Ok(guard) = p.lock() {
                    let _ = guard.set_playback_params(speed, semitones, reverb);
                }
            }
            Ok(Value::Null)
        }
        "start_radio" => {
            let id = args.get("id").and_then(Value::as_str).unwrap_or("");
            let kind = args.get("kind").and_then(Value::as_str).unwrap_or("song");
            let name = args.get("name").and_then(Value::as_str);
            if !id.is_empty() {
                if let Some(client) = state.clients.get(MAIN_CLIENT) {
                    let (vid, pid) = if kind == "song" {
                        (Some(id), None)
                    } else {
                        (None, Some(id))
                    };
                    if let Ok(next) = state.it.next(client, vid, pid).await {
                        let items: Vec<Value> = next
                            .items
                            .into_iter()
                            .filter_map(|i| serde_json::to_value(i).ok())
                            .collect();
                        if !items.is_empty() {
                            let mut q = state.queue.lock().await;
                            q.items = items;
                            q.index = 0;
                            q.position = 0.0;
                            q.duration = 0.0;
                            q.source_id = Some(id.to_string());
                            q.source_name = name.map(|n| format!("{n} Radio"));
                        }
                        state.bump_generation();
                        state.set_playing(true);
                        state.emit_queue().await;
                        state.emit_playback().await;
                        state.start_current().await;
                    }
                }
            }
            Ok(Value::Null)
        }
        "song" => {
            let q = state.queue.lock().await;
            if let Some(vid) = args.get("videoId").and_then(Value::as_str) {
                let found = q.items.iter().find(|i| {
                    i.get("video_id").or_else(|| i.get("videoId")).and_then(Value::as_str) == Some(vid)
                });
                Ok(found.cloned().unwrap_or(Value::Null))
            } else if q.index >= 0 {
                Ok(q.items.get(q.index as usize).cloned().unwrap_or(Value::Null))
            } else {
                Ok(Value::Null)
            }
        }
        "switch_version" => {
            if let Some(vid) = args.get("videoId").or_else(|| args.get("id")).and_then(Value::as_str) {
                let mut q = state.queue.lock().await;
                let idx = q.index;
                if idx >= 0 {
                    if let Some(item) = q.items.get_mut(idx as usize).and_then(Value::as_object_mut) {
                        item.insert("video_id".to_string(), json!(vid));
                        item.insert("videoId".to_string(), json!(vid));
                    }
                    q.position = 0.0;
                }
                drop(q);
                state.bump_generation();
                state.emit_queue().await;
                state.emit_playback().await;
                state.start_current().await;
            }
            Ok(Value::Null)
        }
        "get_spectrum" => Ok(json!(vec![0.0_f32; 32])),
        "create_playlist" => {
            let title = args
                .get("title")
                .and_then(Value::as_str)
                .unwrap_or("New Playlist");
            let local_only = args.get("local").and_then(Value::as_bool).unwrap_or(false);
            if local_only {
                let id = state
                    .db
                    .create_local_playlist(title, core::db::now_secs())
                    .map_err(|e| e.to_string())?;
                return Ok(json!(format!("local_pl_{id}")));
            }
            if let Some(client) = state.clients.get(MAIN_CLIENT) {
                if let Ok(id) = state.it.create_playlist(client, title).await {
                    return Ok(json!(id));
                }
            }
            let id = state
                .db
                .create_local_playlist(title, core::db::now_secs())
                .map_err(|e| e.to_string())?;
            Ok(json!(format!("local_pl_{id}")))
        }
        "delete_playlist" => {
            let id = args
                .get("id")
                .or_else(|| args.get("playlistId"))
                .and_then(Value::as_str)
                .unwrap_or("");
            if let Some(raw) = id.strip_prefix("local_pl_") {
                if let Ok(num) = raw.parse::<i64>() {
                    let _ = state.db.delete_local_playlist(num);
                }
            } else if let Some(client) = state.clients.get(MAIN_CLIENT) {
                let _ = state.it.delete_playlist(client, id).await;
            }
            state.db.forget_playlist(id);
            Ok(Value::Null)
        }
        "like" | "rate" => {
            let video_id = args
                .get("videoId")
                .or_else(|| args.get("video_id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let rating_str = args
                .get("rating")
                .and_then(Value::as_str)
                .unwrap_or(if args.get("liked").and_then(Value::as_bool).unwrap_or(true) {
                    "LIKE"
                } else {
                    "INDIFFERENT"
                });
            let rating = match rating_str.to_ascii_uppercase().as_str() {
                "LIKE" => innertube::Rating::Like,
                "DISLIKE" => innertube::Rating::Dislike,
                _ => innertube::Rating::Indifferent,
            };
            if !video_id.is_empty() {
                let _ = state.db.set_local_like(
                    video_id,
                    matches!(rating, innertube::Rating::Like),
                    None,
                    core::db::now_secs(),
                );
                if let Some(client) = state.clients.get(MAIN_CLIENT) {
                    let _ = state.it.rate(client, video_id, rating).await;
                }
            }
            Ok(Value::Null)
        }
        "subscribe" => {
            let channel_id = args
                .get("channelId")
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let on = args
                .get("on")
                .or_else(|| args.get("subscribe"))
                .and_then(Value::as_bool)
                .unwrap_or(true);
            if !channel_id.is_empty() {
                if let Some(client) = state.clients.get(MAIN_CLIENT) {
                    let _ = state.it.subscribe(client, channel_id, on).await;
                }
            }
            Ok(Value::Null)
        }
        "edit_playlist_details" => {
            let pid = args
                .get("playlistId")
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let name = args.get("title").or_else(|| args.get("name")).and_then(Value::as_str);
            let description = args.get("description").and_then(Value::as_str);
            let privacy = args.get("privacy").and_then(Value::as_str);
            if let Some(raw) = pid.strip_prefix("local_pl_") {
                if let Ok(num) = raw.parse::<i64>() {
                    let _ = state
                        .db
                        .edit_local_playlist(num, name, description, core::db::now_secs());
                }
            } else if let Some(client) = state.clients.get(MAIN_CLIENT) {
                state
                    .it
                    .playlist_edit_details(client, pid, name, description, privacy)
                    .await
                    .map_err(|e| e.to_string())?;
            }
            Ok(Value::Null)
        }
        "add_to_playlist" => {
            let pid = args
                .get("playlistId")
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let vid = args
                .get("videoId")
                .or_else(|| args.get("video_id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let allow_dups = args
                .get("allowDuplicates")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            if let Some(raw) = pid.strip_prefix("local_pl_") {
                if let (Ok(num), false) = (raw.parse::<i64>(), vid.is_empty()) {
                    let item_json = args
                        .get("item")
                        .map(|v| v.to_string())
                        .unwrap_or_else(|| json!({ "video_id": vid }).to_string());
                    let _ = state.db.add_local_playlist_tracks(
                        num,
                        &[(vid.to_string(), item_json)],
                        core::db::now_secs(),
                    );
                }
            } else if !pid.is_empty() && !vid.is_empty() {
                if let Some(client) = state.clients.get(MAIN_CLIENT) {
                    let added = state
                        .it
                        .playlist_add(client, pid, vid, allow_dups)
                        .await
                        .map_err(|e| e.to_string())?;
                    if added {
                        state.db.add_playlist_track(pid, vid);
                    }
                    return Ok(json!(added));
                }
            }
            Ok(Value::Null)
        }
        "remove_from_playlist" => {
            let pid = args
                .get("playlistId")
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let vid = args
                .get("videoId")
                .or_else(|| args.get("video_id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let svid = args
                .get("setVideoId")
                .or_else(|| args.get("set_video_id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            if !pid.is_empty() && !vid.is_empty() {
                if let Some(client) = state.clients.get(MAIN_CLIENT) {
                    state
                        .it
                        .playlist_remove(client, pid, vid, svid)
                        .await
                        .map_err(|e| e.to_string())?;
                    state.db.remove_playlist_track(pid, vid);
                }
            }
            Ok(Value::Null)
        }
        "remove_many_from_playlist" => {
            let pid = args
                .get("playlistId")
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let tracks: Vec<(String, String)> = args
                .get("tracks")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(|t| {
                            let v = t.get("videoId").or_else(|| t.get("video_id"))?.as_str()?;
                            let s = t
                                .get("setVideoId")
                                .or_else(|| t.get("set_video_id"))
                                .and_then(Value::as_str)
                                .unwrap_or("");
                            Some((v.to_string(), s.to_string()))
                        })
                        .collect()
                })
                .unwrap_or_default();
            if !pid.is_empty() && !tracks.is_empty() {
                if let Some(client) = state.clients.get(MAIN_CLIENT) {
                    state
                        .it
                        .playlist_remove_many(client, pid, &tracks)
                        .await
                        .map_err(|e| e.to_string())?;
                    for (v, _) in &tracks {
                        state.db.remove_playlist_track(pid, v);
                    }
                }
            }
            Ok(Value::Null)
        }
        "move_in_playlist" => {
            let pid = args
                .get("playlistId")
                .or_else(|| args.get("id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let svid = args
                .get("setVideoId")
                .or_else(|| args.get("set_video_id"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let before = args
                .get("beforeSetVideoId")
                .or_else(|| args.get("before_set_video_id"))
                .and_then(Value::as_str);
            if !pid.is_empty() && !svid.is_empty() {
                if let Some(client) = state.clients.get(MAIN_CLIENT) {
                    state
                        .it
                        .playlist_move(client, pid, svid, before)
                        .await
                        .map_err(|e| e.to_string())?;
                }
            }
            Ok(Value::Null)
        }
        "set_album_saved" => {
            if let Some(id) = args.get("id").or_else(|| args.get("albumId")).and_then(Value::as_str) {
                let saved = args.get("saved").and_then(Value::as_bool).unwrap_or(true);
                state.db.set_setting(&format!("saved_album:{id}"), if saved { "1" } else { "0" });
            }
            Ok(Value::Null)
        }
        "set_song_saved" => {
            if let Some(id) = args.get("id").or_else(|| args.get("videoId")).and_then(Value::as_str) {
                let saved = args.get("saved").and_then(Value::as_bool).unwrap_or(true);
                let _ = state.db.set_local_like(id, saved, None, core::db::now_secs());
            }
            Ok(Value::Null)
        }
        "set_playlist_cover" | "set_playlist_sort" => Ok(Value::Null),
        "comment_action"
        | "comment_create"
        | "comment_delete"
        | "comment_edit"
        | "comment_reply" => {
            let epoch = state.comments.epoch().await;
            Ok(json!({ "ok": false, "reason": "sign_in_required", "epoch": epoch }))
        }
        "get_comment_replies" | "get_comments_more" => {
            Ok(json!({ "threads": [], "replies": [], "continuation": null }))
        }
        // Lyrics
        "lyrics_parse" => {
            let raw = args
                .get("text")
                .or_else(|| args.get("lrc"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let lines: Vec<Value> = core::lrc::parse_lrc(raw)
                .into_iter()
                .map(|l| json!({ "time_ms": l.time_ms, "text": l.text }))
                .collect();
            Ok(Value::Array(lines))
        }
        "lyrics_providers" => {
            let order = state.db.get_setting("lyrics_providers");
            serde_json::to_value(core::lyrics_providers::resolve_order(order.as_deref()))
                .map_err(|e| e.to_string())
        }
        "translate_lyrics" => {
            let lines: Vec<String> = args
                .get("lines")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(Value::as_str)
                        .map(|s| s.to_string())
                        .collect()
                })
                .unwrap_or_default();
            let target = args
                .get("target")
                .or_else(|| args.get("targetLang"))
                .and_then(Value::as_str)
                .unwrap_or("en")
                .to_string();
            if lines.is_empty() {
                return Ok(Value::Null);
            }
            let res = core::translate::translate_lines(&state.db, lines, target).await?;
            serde_json::to_value(res).map_err(|e| e.to_string())
        }
        "get_lyrics" => {
            let video_id = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            if video_id.is_empty() {
                return Ok(Value::Null);
            }
            let title = args.get("title").and_then(Value::as_str).unwrap_or("");
            let artists = args
                .get("artists")
                .or_else(|| args.get("artist"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let duration = args.get("duration").and_then(Value::as_f64);
            let requested_source = args.get("source").and_then(Value::as_str);
            let order = state.db.get_setting("lyrics_providers");
            let preferred = requested_source
                .map(str::to_owned)
                .or_else(|| state.db.get_setting(&format!("lyrics_source:{video_id}")));
            let now = core::db::now_secs();
            if requested_source.is_none() {
                if let Some(Some(cached_json)) = state.db.get_lyrics(video_id, now, 3600) {
                    #[cfg(feature = "romanize")]
                    if let Ok(mut cached_lyrics) = serde_json::from_str::<core::lyrics_types::Lyrics>(&cached_json) {
                        core::romanize::fill(&mut cached_lyrics);
                        if let Ok(val) = serde_json::to_value(&cached_lyrics) {
                            return Ok(val);
                        }
                    }
                    if let Ok(val) = serde_json::from_str::<Value>(&cached_json) {
                        return Ok(val);
                    }
                }
            }
            // Explicit per-provider request (used by the source picker): never fall through.
            if let Some(src) = requested_source.filter(|s| !s.is_empty()) {
                if src != "ytm" {
                    if let Some(mut found) = core::lyrics_providers::fetch_from(
                        src, video_id, title, artists, duration,
                    )
                    .await
                    {
                        #[cfg(feature = "romanize")]
                        core::romanize::fill(&mut found);
                        if let Ok(payload) = serde_json::to_value(&found) {
                            return Ok(payload);
                        }
                    }
                    return Ok(Value::Null);
                }
            } else {
                // Automatic multi-provider fetch: ranks word-by-word > line-synced > plain.
                if let Some(mut found) = core::lyrics_providers::fetch_best_with_order(
                    video_id,
                    title,
                    artists,
                    duration,
                    preferred.as_deref(),
                    order.as_deref(),
                )
                .await
                {
                    #[cfg(feature = "romanize")]
                    core::romanize::fill(&mut found);
                    if let Ok(payload) = serde_json::to_value(&found) {
                        if found.synced {
                            state
                                .db
                                .put_lyrics(video_id, Some(&payload.to_string()), now);
                            let want_converted = state
                                .db
                                .get_setting("lyrics_converted_syllable")
                                .map(|v| v != "false")
                                .unwrap_or(true)
                                || state
                                    .db
                                    .get_setting("lyrics_converted_synced")
                                    .map(|v| v != "false")
                                    .unwrap_or(true);
                            let align_enabled = want_converted
                                && state
                                    .db
                                    .get_setting("neural_vocal_alignment")
                                    .map(|v| v != "false")
                                    .unwrap_or(true);
                            let align_tier = state
                                .db
                                .get_setting("neural_aligner_tier")
                                .map(|k| core::lyrics_aligner::AlignerTier::from_key(&k))
                                .unwrap_or(core::lyrics_aligner::AlignerTier::Medium);
                            if align_enabled
                                && !core::lyrics_aligner::already_word_synced(&found)
                                && core::lyrics_aligner::tier_ready(&state.data_dir, align_tier)
                            {
                                if let Some((audio_path, _)) = state.vault.find(video_id) {
                                    let st = Arc::clone(&state);
                                    let vid = video_id.to_owned();
                                    let raw_lyrics = found.clone();
                                    tokio::task::spawn_blocking(move || {
                                        if let Ok(aligned) =
                                            core::lyrics_aligner::align_lyrics_for_tier(
                                                &st.data_dir,
                                                &audio_path,
                                                &raw_lyrics,
                                                align_tier,
                                            )
                                        {
                                            if let Ok(json_val) = serde_json::to_value(&aligned) {
                                                st.db.put_lyrics(
                                                    &vid,
                                                    Some(&json_val.to_string()),
                                                    core::db::now_secs(),
                                                );
                                                st.shell.emit("lyrics-updated", &vid);
                                            }
                                        }
                                    });
                                }
                            }
                            return Ok(payload);
                        }
                        // Plain-only external match: remember it, still allow YTM timed check.
                        if preferred.is_some() {
                            state
                                .db
                                .put_lyrics(video_id, Some(&payload.to_string()), now);
                            return Ok(payload);
                        }
                    }
                }
            }
            // 2) Fallback: YouTube Music (timed first, then plain)
            let Some(main_client) = state.clients.get(MAIN_CLIENT) else {
                return Ok(Value::Null);
            };
            let next = match state.it.next(main_client, Some(video_id), None).await {
                Ok(n) => n,
                Err(_) => return Ok(Value::Null),
            };
            let Some(browse_id) = next.lyrics_browse_id else {
                state.db.put_lyrics(video_id, None, now);
                return Ok(Value::Null);
            };
            if let Some(timed_client) = state.clients.get(innertube::LYRICS_TIMED_CLIENT) {
                if let Ok(timed) = state.it.lyrics_timed(timed_client, &browse_id).await {
                    if !timed.is_empty() {
                        let lines: Vec<Value> = timed
                            .into_iter()
                            .map(|l| json!({ "time_ms": l.time_ms, "text": l.text }))
                            .collect();
                        let payload = json!({
                            "source": "YouTube Music",
                            "provider": "ytm",
                            "synced": true,
                            "instrumental": false,
                            "lines": lines,
                            "pinned": false,
                            "offset_ms": 0,
                        });
                        state
                            .db
                            .put_lyrics(video_id, Some(&payload.to_string()), now);
                        return Ok(payload);
                    }
                }
            }
            if let Ok(Some(plain)) = state.it.lyrics_plain(main_client, &browse_id).await {
                let lines: Vec<Value> = plain
                    .text
                    .lines()
                    .map(|l| json!({ "time_ms": Value::Null, "text": l }))
                    .collect();
                let payload = json!({
                    "source": plain.footer.unwrap_or_else(|| "YouTube Music".to_string()),
                    "provider": "ytm",
                    "synced": false,
                    "instrumental": false,
                    "lines": lines,
                    "pinned": false,
                    "offset_ms": 0,
                });
                state
                    .db
                    .put_lyrics(video_id, Some(&payload.to_string()), now);
                return Ok(payload);
            }
            state.db.put_lyrics(video_id, None, now);
            Ok(Value::Null)
        }
        "choose_lyrics_source" => {
            if let Some(vid) = args.get("videoId").and_then(Value::as_str) {
                match args.get("source").and_then(Value::as_str) {
                    Some(src) => state.db.set_setting(&format!("lyrics_source:{vid}"), src),
                    None => state.db.delete_setting(&format!("lyrics_source:{vid}")),
                }
                let title = args.get("title").and_then(Value::as_str).unwrap_or("");
                let artists = args
                    .get("artists")
                    .or_else(|| args.get("artist"))
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let duration = args.get("duration").and_then(Value::as_f64);
                let order = state.db.get_setting("lyrics_providers");
                let src = args.get("source").and_then(Value::as_str);
                let found = match src.filter(|s| !s.is_empty() && *s != "ytm") {
                    Some(explicit) => {
                        core::lyrics_providers::fetch_from(explicit, vid, title, artists, duration).await
                    }
                    None => {
                        core::lyrics_providers::fetch_best_with_order(
                            vid,
                            title,
                            artists,
                            duration,
                            None,
                            order.as_deref(),
                        )
                        .await
                    }
                };
                if let Some(mut found) = found {
                    #[cfg(feature = "romanize")]
                    core::romanize::fill(&mut found);
                    if let Ok(payload) = serde_json::to_value(&found) {
                        state
                            .db
                            .put_lyrics(vid, Some(&payload.to_string()), core::db::now_secs());
                        return Ok(payload);
                    }
                }
            }
            Ok(Value::Null)
        }
        "lyrics_editor_source" | "lyrics_editor_start" => {
            let vid = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            let now = core::db::now_secs();
            let lyrics = if !vid.is_empty() {
                state
                    .db
                    .get_lyrics(vid, now, 3600)
                    .flatten()
                    .and_then(|s| serde_json::from_str::<Value>(&s).ok())
            } else {
                None
            };
            Ok(json!({ "lyrics": lyrics, "base_revision": Value::Null }))
        }
        "lyrics_romanize" => {
            #[cfg(feature = "romanize")]
            {
                if let Some(lyrics_val) = args.get("lyrics").cloned() {
                    if let Ok(mut lyrics) = serde_json::from_value::<core::lyrics_types::Lyrics>(lyrics_val) {
                        core::romanize::fill(&mut lyrics);
                        return serde_json::to_value(lyrics).map_err(|e| e.to_string());
                    }
                }
            }
            Ok(args.get("lyrics").cloned().unwrap_or(Value::Null))
        }
        "lyrics_word_readings" => {
            #[cfg(feature = "romanize")]
            {
                let lines: Vec<Vec<String>> = args
                    .get("lines")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_array)
                            .map(|row| {
                                row.iter()
                                    .filter_map(Value::as_str)
                                    .map(|s| s.to_string())
                                    .collect()
                            })
                            .collect()
                    })
                    .unwrap_or_default();
                let readings = core::romanize::word_readings(&lines);
                return serde_json::to_value(readings).map_err(|e| e.to_string());
            }
            #[cfg(not(feature = "romanize"))]
            Ok(json!([]))
        }
        // Local library, DB, stats & diagnostics
        "add_local_folder" => {
            if let Some(path) = args.get("path").and_then(Value::as_str) {
                let mut folders: Vec<String> = state
                    .db
                    .get_setting("local_folders")
                    .and_then(|s| serde_json::from_str(&s).ok())
                    .unwrap_or_default();
                if !folders.iter().any(|f| f == path) {
                    folders.push(path.to_string());
                    state.db.set_setting(
                        "local_folders",
                        &serde_json::to_string(&folders).unwrap_or_else(|_| "[]".into()),
                    );
                }
            }
            Ok(Value::Null)
        }
        "remove_local_folder" => {
            if let Some(path) = args.get("path").and_then(Value::as_str) {
                let mut folders: Vec<String> = state
                    .db
                    .get_setting("local_folders")
                    .and_then(|s| serde_json::from_str(&s).ok())
                    .unwrap_or_default();
                folders.retain(|f| f != path);
                state.db.set_setting(
                    "local_folders",
                    &serde_json::to_string(&folders).unwrap_or_else(|_| "[]".into()),
                );
            }
            Ok(Value::Null)
        }
        "add_to_local_playlist" => {
            let pid = args
                .get("id")
                .or_else(|| args.get("playlistId"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let raw_id = pid.strip_prefix("local_pl_").unwrap_or(pid);
            let vids: Vec<(String, String)> = args
                .get("videoIds")
                .or_else(|| args.get("items"))
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(|v| {
                            let id = v
                                .as_str()
                                .or_else(|| v.get("video_id").and_then(Value::as_str))
                                .or_else(|| v.get("videoId").and_then(Value::as_str))?;
                            let payload = if v.is_object() {
                                v.to_string()
                            } else {
                                json!({ "video_id": id }).to_string()
                            };
                            Some((id.to_string(), payload))
                        })
                        .collect()
                })
                .unwrap_or_default();
            if let Ok(num) = raw_id.parse::<i64>() {
                if !vids.is_empty() {
                    let _ = state
                        .db
                        .add_local_playlist_tracks(num, &vids, core::db::now_secs());
                }
            }
            Ok(Value::Null)
        }
        "clear_caches" => {
            state.db.clear_stream_cache();
            state.db.clear_lyrics_cache();
            Ok(Value::Null)
        }
        "clear_listening_history" => {
            state.db.clear_listens();
            Ok(Value::Null)
        }
        "export_library" => {
            let json = state
                .db
                .export_library_json()
                .map_err(|e| e.to_string())?;
            Ok(Value::String(json))
        }
        "save_diagnostics" => {
            if let Some(path) = args.get("path").and_then(Value::as_str) {
                let q = state.queue.lock().await;
                let report = json!({
                    "shell": "wry+tao",
                    "player_ready": state.player.is_some(),
                    "data_dir": state.data_dir.to_string_lossy(),
                    "cache_dir": state.cache_dir.to_string_lossy(),
                    "queue_len": q.items.len(),
                    "playing": state.is_playing(),
                });
                let _ = std::fs::write(path, serde_json::to_string_pretty(&report).unwrap_or_default());
            }
            Ok(Value::Null)
        }
        "cipher_refresh" => {
            state.db.clear_stream_cache();
            Ok(json!({ "ready": false, "cache_cleared": true }))
        }
        "listening_stats" => {
            let now = core::db::now_secs();
            let since = args.get("since").and_then(Value::as_i64).unwrap_or(0).clamp(0, now);
            let raw = state.db.listening(since, now);
            let all_time = !matches!(raw.first_at, Some(first) if since > first);
            let stats = core::stats::shape(raw, all_time);
            serde_json::to_value(stats).map_err(|e| e.to_string())
        }
        "top_artists" => {
            let since = args.get("since").and_then(Value::as_i64).unwrap_or(0);
            let limit = args.get("limit").and_then(Value::as_u64).unwrap_or(20) as usize;
            let rows: Vec<Value> = state
                .db
                .top_plays(since, limit)
                .into_iter()
                .map(|(id, count)| json!({ "id": id, "plays": count }))
                .collect();
            Ok(Value::Array(rows))
        }
        "storage_usage" => {
            fn dir_size(path: &std::path::Path) -> u64 {
                let Ok(rd) = std::fs::read_dir(path) else {
                    return 0;
                };
                rd.flatten()
                    .map(|e| {
                        let p = e.path();
                        if p.is_dir() {
                            dir_size(&p)
                        } else {
                            e.metadata().map(|m| m.len()).unwrap_or(0)
                        }
                    })
                    .sum()
            }
            let bytes = dir_size(&state.data_dir);
            let cache_bytes = dir_size(&state.cache_dir);
            Ok(json!({ "bytes": bytes, "cache_bytes": cache_bytes }))
        }
        // Karaoke & neural aligner
        "karaoke_device_set" => {
            if let Some(dev) = args.get("device").and_then(Value::as_str) {
                state.db.set_setting("karaoke_device", dev);
            }
            Ok(Value::Null)
        }
        "karaoke_set_cache_limit_mb" => {
            if let Some(mb) = args
                .get("limitMb")
                .or_else(|| args.get("mb"))
                .and_then(Value::as_u64)
            {
                state
                    .db
                    .set_setting("karaoke_cache_limit_mb", &mb.to_string());
            }
            Ok(Value::Null)
        }
        "set_karaoke" => {
            let on = args.get("enabled").or_else(|| args.get("on")).and_then(Value::as_bool).unwrap_or(false);
            state.db.set_setting("karaoke_enabled", if on { "true" } else { "false" });
            state.shell.emit("karaoke", &on);
            Ok(json!(on))
        }
        "karaoke_clear_cache" => {
            let dir = state.cache_dir.join("karaoke");
            let _ = std::fs::remove_dir_all(&dir);
            let _ = std::fs::create_dir_all(&dir);
            Ok(Value::Null)
        }
        "karaoke_model_set" => {
            if let Some(m) = args.get("model").or_else(|| args.get("id")).and_then(Value::as_str) {
                state.db.set_setting("karaoke_model", m);
            }
            Ok(Value::Null)
        }
        "karaoke_model_cancel"
        | "karaoke_model_delete"
        | "karaoke_model_download"
        | "karaoke_retry_failed" => {
            let status = json!({ "state": "idle", "ready": false, "installed": false });
            state.shell.emit("karaoke-model", &status);
            Ok(status)
        }
        "neural_aligner_delete" => {
            core::lyrics_aligner::delete_models(&state.data_dir)?;
            let tier = state
                .db
                .get_setting("neural_aligner_tier")
                .map(|k| core::lyrics_aligner::AlignerTier::from_key(&k))
                .unwrap_or(core::lyrics_aligner::AlignerTier::Medium);
            let st = core::lyrics_aligner::status(&state.data_dir, false, tier);
            serde_json::to_value(st).map_err(|e| e.to_string())
        }
        "neural_aligner_download" => {
            let tier = args
                .get("tier")
                .and_then(Value::as_str)
                .map(core::lyrics_aligner::AlignerTier::from_key)
                .or_else(|| {
                    state
                        .db
                        .get_setting("neural_aligner_tier")
                        .map(|k| core::lyrics_aligner::AlignerTier::from_key(&k))
                })
                .unwrap_or(core::lyrics_aligner::AlignerTier::Medium);
            state.db.set_setting("neural_aligner_tier", tier.key());
            let shell = state.shell.clone();
            let ok = core::lyrics_aligner::download_models(&state.data_dir, tier, move |p| {
                shell.emit("neural-aligner-progress", &p);
            })
            .await?;
            Ok(json!(ok))
        }
        "karaoke_model_get" => {
            let model = state.db.get_setting("karaoke_model");
            Ok(model.map(Value::String).unwrap_or(Value::Null))
        }
        // Import, Spotify, scrobbling, device link & Listen Together
        "export_backup" => {
            let mut backup = state.db.export_portable_backup()?;
            backup.settings = Some(core::backup::PortableSettings {
                autoplay: state.db.get_setting("autoplay").map(|v| v != "false").unwrap_or(true),
                hide_explicit: state.db.get_setting("hide_explicit").map(|v| v == "true").unwrap_or(false),
                hide_video_songs: state.db.get_setting("hide_video_songs").map(|v| v == "true").unwrap_or(false),
                hide_youtube_shorts: state.db.get_setting("hide_youtube_shorts").map(|v| v == "true").unwrap_or(false),
                sync_display_name: state.db.get_setting("sync_device_name"),
                sync_server_url: state.db.get_setting("sync_server_url"),
            });
            serde_json::to_value(&backup).map_err(|e| e.to_string())
        }
        "vault_has" => {
            let vid = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            let has = !vid.is_empty() && state.vault.find(vid).is_some();
            Ok(json!(has))
        }
        "vault_remove" => {
            let vid = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            if !vid.is_empty() {
                if let Some((path, _)) = state.vault.find(vid) {
                    let _ = std::fs::remove_file(path);
                }
            }
            Ok(Value::Null)
        }
        "song_edit_override" => {
            let vid = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            let title = args.get("title").and_then(Value::as_str).unwrap_or("");
            let artists = args.get("artists").and_then(Value::as_str).unwrap_or("");
            if !vid.is_empty() {
                let payload = json!({ "title": title, "artists": artists }).to_string();
                state.db.set_setting(&format!("song_override_{vid}"), &payload);
            }
            Ok(Value::Null)
        }
        "remove_from_history" => {
            let vid = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            if !vid.is_empty() {
                state.db.remove_listen(vid);
            }
            Ok(Value::Null)
        }
        "export_track" => {
            let vid = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            let title = args.get("title").and_then(Value::as_str).unwrap_or("track");
            if vid.is_empty() {
                return Err("Missing videoId".to_string());
            }
            let Some((src_path, _)) = state.vault.find(vid) else {
                return Err("Track is not downloaded in the offline vault yet.".to_string());
            };
            let ext = src_path.extension().and_then(|e| e.to_str()).unwrap_or("m4a");
            let safe_name: String = title
                .chars()
                .map(|c| if c.is_alphanumeric() || c == ' ' || c == '-' || c == '_' { c } else { '_' })
                .collect();
            let picked = rfd::AsyncFileDialog::new()
                .set_file_name(format!("{}.{}", safe_name.trim(), ext))
                .save_file()
                .await;
            if let Some(dest) = picked {
                std::fs::copy(&src_path, dest.path()).map_err(|e| e.to_string())?;
                return Ok(json!({ "exported": true, "path": dest.path().to_string_lossy() }));
            }
            Ok(json!({ "exported": false }))
        }
        "import_backup" => {
            let parsed: core::backup::PortableBackup = if let Some(obj) = args.get("backup") {
                serde_json::from_value(obj.clone()).map_err(|e| format!("Invalid backup format: {e}"))?
            } else if let Some(content) = args
                .get("json")
                .or_else(|| args.get("data"))
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
            {
                serde_json::from_str(content).map_err(|e| format!("Invalid backup JSON: {e}"))?
            } else {
                return Err("No backup data provided".to_string());
            };
            if let Some(ref s) = parsed.settings {
                state.db.set_setting("autoplay", if s.autoplay { "true" } else { "false" });
                state.db.set_setting("hide_explicit", if s.hide_explicit { "true" } else { "false" });
                state.db.set_setting("hide_video_songs", if s.hide_video_songs { "true" } else { "false" });
                state.db.set_setting("hide_youtube_shorts", if s.hide_youtube_shorts { "true" } else { "false" });
                if let Some(ref name) = s.sync_display_name {
                    state.db.set_setting("sync_device_name", name);
                    state.link.set_self_name(name);
                }
                if let Some(ref url) = s.sync_server_url {
                    state.db.set_setting("sync_server_url", url);
                    state.lt.set_server_url(url);
                    state.link.set_server_url(url);
                }
            }
            let stats = state.db.import_portable_backup(parsed)?;
            serde_json::to_value(&stats).map_err(|e| e.to_string())
        }
        "import_cancel" => {
            let mut job = state.integrations.import_job.lock().await;
            job.status = "cancelled".to_string();
            serde_json::to_value(&*job).map_err(|e| e.to_string())
        }
        "import_create" => {
            let mut job = state.integrations.import_job.lock().await;
            job.id = Some(format!("imp_{}", core::db::now_secs()));
            job.status = "created".to_string();
            serde_json::to_value(&*job).map_err(|e| e.to_string())
        }
        "import_pick" => {
            let pick = rfd::AsyncFileDialog::new().pick_file().await;
            Ok(pick
                .map(|h| json!(h.path().to_string_lossy().to_string()))
                .unwrap_or(Value::Null))
        }
        "import_library" => {
            let job = state.integrations.import_job.lock().await;
            serde_json::to_value(&*job).map_err(|e| e.to_string())
        }
        "import_read_file" => {
            let path = args.get("path").and_then(Value::as_str).unwrap_or("");
            let content = std::fs::read_to_string(path).map_err(|e| e.to_string())?;
            Ok(Value::String(content))
        }
        "import_read_many" => {
            let paths: Vec<String> = args
                .get("paths")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(Value::as_str)
                        .map(|s| s.to_string())
                        .collect()
                })
                .unwrap_or_default();
            let contents: Vec<Value> = paths
                .into_iter()
                .map(|p| match std::fs::read_to_string(&p) {
                    Ok(c) => json!({ "path": p, "content": c }),
                    Err(e) => json!({ "path": p, "error": e.to_string() }),
                })
                .collect();
            Ok(Value::Array(contents))
        }
        "import_read" => {
            let path = args.get("path").and_then(Value::as_str).unwrap_or("");
            if path.is_empty() {
                return Ok(Value::Null);
            }
            let content = std::fs::read_to_string(path).map_err(|e| e.to_string())?;
            Ok(Value::String(content))
        }
        "import_rows" => {
            let job = state.integrations.import_job.lock().await;
            Ok(Value::Array(job.rows.clone()))
        }
        "import_start" => {
            let mut job = state.integrations.import_job.lock().await;
            job.status = "running".to_string();
            serde_json::to_value(&*job).map_err(|e| e.to_string())
        }
        "import_resolve" | "import_set_auto" | "import_source" => {
            let job = state.integrations.import_job.lock().await;
            serde_json::to_value(&*job).map_err(|e| e.to_string())
        }
        "import_status" => {
            let job = state.integrations.import_job.lock().await;
            serde_json::to_value(&*job).map_err(|e| e.to_string())
        }
        "import_update" => {
            let mut job = state.integrations.import_job.lock().await;
            if let Some(status) = args.get("status").and_then(Value::as_str) {
                job.status = status.to_string();
            }
            serde_json::to_value(&*job).map_err(|e| e.to_string())
        }
        "spotify_connect" => {
            let mut sp = state.integrations.spotify.lock().await;
            sp.connected = true;
            sp.account_name = args
                .get("accountName")
                .and_then(Value::as_str)
                .map(|s| s.to_string());
            serde_json::to_value(&*sp).map_err(|e| e.to_string())
        }
        "spotify_logout" => {
            let mut sp = state.integrations.spotify.lock().await;
            *sp = crate::integrations::SpotifySession::default();
            serde_json::to_value(&*sp).map_err(|e| e.to_string())
        }
        "spotify_restore_session" => {
            let sp = state.integrations.spotify.lock().await;
            serde_json::to_value(&*sp).map_err(|e| e.to_string())
        }
        "lastfm_connect" => {
            if let Some(session) = args.get("session").and_then(Value::as_str) {
                state.db.set_setting("lastfm_session", session);
            }
            if let Some(user) = args.get("username").and_then(Value::as_str) {
                state.db.set_setting("lastfm_user", user);
            }
            Ok(json!({ "connected": true }))
        }
        "lastfm_disconnect" => {
            state.db.delete_setting("lastfm_session");
            state.db.delete_setting("lastfm_user");
            Ok(json!({ "connected": false }))
        }
        "lastfm_profile" => {
            let user = state.db.get_setting("lastfm_user");
            Ok(json!({ "username": user }))
        }
        "listenbrainz_connect" => {
            let token = args.get("token").and_then(Value::as_str).unwrap_or("");
            if !core::listenbrainz::is_valid_token(token) {
                return Err("Invalid ListenBrainz token".to_string());
            }
            state.db.set_setting("listenbrainz_token", token);
            if let Some(user) = args.get("username").and_then(Value::as_str) {
                state.db.set_setting("listenbrainz_user", user);
            }
            Ok(json!({ "connected": true }))
        }
        "listenbrainz_disconnect" => {
            state.db.delete_setting("listenbrainz_token");
            state.db.delete_setting("listenbrainz_user");
            Ok(json!({ "connected": false }))
        }
        "listenbrainz_profile" => {
            let user = state.db.get_setting("listenbrainz_user");
            Ok(json!({ "username": user }))
        }
        "link_start_pairing" => {
            if let Some(secret) = state.link.start_pairing() {
                state.db.set_setting("device_link_secret", &secret);
            }
            serde_json::to_value(state.link.snapshot()).map_err(|e| e.to_string())
        }
        "link_claim_pairing" => {
            let code = args.get("code").and_then(Value::as_str).unwrap_or("").to_string();
            let state_ref = state.clone();
            state.link.claim_pairing(&code, move |secret, url| {
                state_ref.db.set_setting("device_link_secret", &secret);
                state_ref.db.set_setting("sync_server_url", &url);
            });
            serde_json::to_value(state.link.snapshot()).map_err(|e| e.to_string())
        }
        "link_cancel_pairing" => {
            state.link.cancel_pairing();
            serde_json::to_value(state.link.snapshot()).map_err(|e| e.to_string())
        }
        "link_unlink" | "link_forget" => {
            state.db.set_setting("device_link_secret", "");
            state.link.forget();
            serde_json::to_value(state.link.snapshot()).map_err(|e| e.to_string())
        }
        "link_set_name" | "sync_set_device_name" => {
            if let Some(name) = args.get("name").and_then(Value::as_str) {
                state.db.set_setting("sync_device_name", name);
                state.link.set_self_name(name);
            }
            serde_json::to_value(state.link.snapshot()).map_err(|e| e.to_string())
        }
        "lt_create_room" => {
            let username = args
                .get("username")
                .and_then(Value::as_str)
                .unwrap_or("Host")
                .to_string();
            let avatar = args
                .get("avatar")
                .and_then(Value::as_str)
                .map(ToString::to_string);
            let require_approval = args
                .get("requireApproval")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            state.lt.create_room(username, avatar, require_approval);
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_join_room" => {
            let code = args
                .get("code")
                .or_else(|| args.get("roomCode"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let username = args
                .get("username")
                .and_then(Value::as_str)
                .unwrap_or("Listener")
                .to_string();
            let avatar = args
                .get("avatar")
                .and_then(Value::as_str)
                .map(ToString::to_string);
            state.lt.join_room(code, username, avatar);
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_leave" => {
            state.lt.leave();
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_set_require_approval" => {
            let on = args.get("requireApproval").and_then(Value::as_bool).unwrap_or(true);
            state.lt.set_require_approval(on);
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "link_continue_here" => {
            serde_json::to_value(state.link.snapshot()).map_err(|e| e.to_string())
        }
        "link_play_on" => {
            let device_id = args.get("deviceId").and_then(Value::as_str).unwrap_or("");
            state.link.play_on(device_id);
            serde_json::to_value(state.link.snapshot()).map_err(|e| e.to_string())
        }
        "lt_approve_join" => {
            if let Some(uid) = args.get("userId").and_then(Value::as_str) {
                state.lt.approve_join(uid);
            }
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_reject_join" => {
            if let Some(uid) = args.get("userId").and_then(Value::as_str) {
                state.lt.reject_join(uid);
            }
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_kick" => {
            if let Some(uid) = args.get("userId").and_then(Value::as_str) {
                state.lt.kick(uid);
            }
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_approve_suggestion" => {
            if let Some(id) = args.get("id").and_then(Value::as_str) {
                state.lt.approve_suggestion(id);
            }
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_reject_suggestion" => {
            if let Some(id) = args.get("id").and_then(Value::as_str) {
                state.lt.reject_suggestion(id);
            }
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_request_sync" => {
            state.lt.request_sync();
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        "lt_set_server_url" | "sync_set_server_url" => {
            if let Some(url) = args.get("url").and_then(Value::as_str) {
                state.db.set_setting("sync_server_url", url);
                state.db.set_setting("lt_server_url", url);
                state.lt.set_server_url(url);
                state.link.set_server_url(url);
            }
            Ok(Value::Null)
        }
        "lt_transfer_host" => {
            if let Some(uid) = args.get("userId").or_else(|| args.get("hostId")).and_then(Value::as_str) {
                state.lt.transfer_host(uid);
            }
            serde_json::to_value(state.lt.snapshot()).map_err(|e| e.to_string())
        }
        // Shell / OS helpers
        "app_relaunch" => {
            if let Ok(exe) = std::env::current_exe() {
                let _ = std::process::Command::new(exe).spawn();
            }
            state.shell.shutdown();
            Ok(Value::Null)
        }
        "read_text_file" => {
            let path = args.get("path").and_then(Value::as_str).unwrap_or("");
            let content = std::fs::read_to_string(path).map_err(|e| e.to_string())?;
            Ok(Value::String(content))
        }
        "save_text_file" => {
            let path = args.get("path").and_then(Value::as_str).unwrap_or("");
            let content = args
                .get("contents")
                .or_else(|| args.get("text"))
                .and_then(Value::as_str)
                .unwrap_or("");
            std::fs::write(path, content).map_err(|e| e.to_string())?;
            Ok(Value::Null)
        }
        "dialog_open" => {
            let mut dlg = rfd::AsyncFileDialog::new();
            if let Some(title) = args.get("title").and_then(Value::as_str) {
                dlg = dlg.set_title(title);
            }
            if let Some(dir) = args.get("defaultPath").and_then(Value::as_str) {
                dlg = dlg.set_directory(dir);
            }
            let directory = args.get("directory").and_then(Value::as_bool).unwrap_or(false);
            let multiple = args.get("multiple").and_then(Value::as_bool).unwrap_or(false);
            if directory {
                if multiple {
                    let picks = dlg.pick_folders().await;
                    let paths: Option<Vec<String>> = picks.map(|v| {
                        v.into_iter()
                            .map(|h| h.path().to_string_lossy().to_string())
                            .collect()
                    });
                    return Ok(paths.map(|p| json!(p)).unwrap_or(Value::Null));
                }
                let pick = dlg.pick_folder().await;
                return Ok(pick
                    .map(|h| json!(h.path().to_string_lossy().to_string()))
                    .unwrap_or(Value::Null));
            }
            if multiple {
                let picks = dlg.pick_files().await;
                let paths: Option<Vec<String>> = picks.map(|v| {
                    v.into_iter()
                        .map(|h| h.path().to_string_lossy().to_string())
                        .collect()
                });
                return Ok(paths.map(|p| json!(p)).unwrap_or(Value::Null));
            }
            let pick = dlg.pick_file().await;
            Ok(pick
                .map(|h| json!(h.path().to_string_lossy().to_string()))
                .unwrap_or(Value::Null))
        }
        "dialog_save" => {
            let mut dlg = rfd::AsyncFileDialog::new();
            if let Some(title) = args.get("title").and_then(Value::as_str) {
                dlg = dlg.set_title(title);
            }
            if let Some(path) = args.get("defaultPath").and_then(Value::as_str) {
                dlg = dlg.set_file_name(path);
            }
            let pick = dlg.save_file().await;
            Ok(pick
                .map(|h| json!(h.path().to_string_lossy().to_string()))
                .unwrap_or(Value::Null))
        }
        "open_mini" => {
            state.shell.send(UserEvent::OpenMini);
            Ok(Value::Null)
        }
        "close_mini" => {
            state.shell.send(UserEvent::CloseMini);
            Ok(Value::Null)
        }
        "set_mini_compact" => {
            let compact = args.get("compact").and_then(Value::as_bool).unwrap_or(false);
            state.shell.send(UserEvent::SetMiniCompact(compact));
            Ok(Value::Null)
        }
        "set_global_hotkeys" => {
            if let Some(bindings) = args.get("bindings").or(Some(&args)) {
                state
                    .db
                    .set_setting("global_hotkeys", &bindings.to_string());
            }
            Ok(Value::Null)
        }
        "reset_global_hotkeys" => {
            state.db.delete_setting("global_hotkeys");
            Ok(Value::Null)
        }
        "clipboard_write" => {
            if let Some(text) = args.get("text").and_then(Value::as_str) {
                #[cfg(target_os = "windows")]
                {
                    use std::io::Write;
                    use std::process::{Command, Stdio};
                    if let Ok(mut child) = Command::new("clip").stdin(Stdio::piped()).spawn() {
                        if let Some(mut stdin) = child.stdin.take() {
                            let _ = stdin.write_all(text.as_bytes());
                        }
                        let _ = child.wait();
                    }
                }
            }
            Ok(Value::Null)
        }
        "app_icon_path" => {
            let icon = state.db.get_setting("app_icon");
            Ok(icon.map(Value::String).unwrap_or(Value::Null))
        }
        "set_app_icon" => {
            if let Some(icon) = args.get("icon").or_else(|| args.get("name")).and_then(Value::as_str) {
                state.db.set_setting("app_icon", icon);
            }
            Ok(Value::Null)
        }
        "window_start_resize_dragging" => {
            let dir = args
                .get("direction")
                .and_then(Value::as_str)
                .unwrap_or("SouthEast")
                .to_string();
            state.shell.send(UserEvent::WindowStartResizeDragging(dir));
            Ok(Value::Null)
        }
        "allow_font_file" => {
            let path = args.get("path").and_then(Value::as_str).unwrap_or("");
            if std::path::Path::new(path).exists() {
                Ok(json!(path))
            } else {
                Err(format!("font file not found: {path}"))
            }
        }
        "native_video_rect" => {
            if let Ok(rect) = serde_json::from_value::<crate::nativevideo::VideoRect>(args.clone()) {
                state.video.set_rect(rect).await;
            }
            Ok(Value::Null)
        }
        "video_stream" => {
            let vid = args.get("videoId").and_then(Value::as_str).unwrap_or("");
            if vid.is_empty() {
                return Ok(Value::Null);
            }
            if let Some(cached) = state.video.get_stream(vid).await {
                return Ok(json!(cached));
            }
            match innertube::rustypipe_fallback::resolve(vid, true).await {
                Ok(cand) => {
                    state.video.put_stream(vid.to_string(), cand.url.clone()).await;
                    Ok(json!(cand.url))
                }
                Err(_) => Ok(Value::Null),
            }
        }
        "forget_video_stream" => {
            if let Some(vid) = args.get("videoId").and_then(Value::as_str) {
                state.video.forget_stream(vid).await;
            }
            Ok(Value::Null)
        }
        "ambient_frame" => Ok(json!({ "ready": false })),
        "get_matugen_theme" => {
            let theme = state.db.get_setting("matugen_theme");
            Ok(theme.map(Value::String).unwrap_or(Value::Null))
        }
        "start_matugen_watcher" => {
            state.db.set_setting("matugen_watcher", "true");
            let theme = state.db.get_setting("matugen_theme");
            state.shell.emit("matugen-theme-changed", &theme);
            Ok(Value::Null)
        }
        "stop_matugen_watcher" => {
            state.db.set_setting("matugen_watcher", "false");
            Ok(Value::Null)
        }
        "playback_state" => Ok(json!({
            "playing": state.is_playing(),
        })),
        "set_playing" => {
            let playing = args
                .get("playing")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            state.bump_generation();
            state.set_playing(playing);
            Ok(json!({ "playing": playing }))
        }
        // Window controls backing `$lib/ipc` `getCurrentWindow()`
        "window_minimize" => {
            state.shell.send(UserEvent::WindowMinimize);
            Ok(Value::Null)
        }
        "window_maximize" => {
            state.set_maximized(true);
            state.shell.send(UserEvent::WindowMaximize);
            Ok(Value::Null)
        }
        "window_unmaximize" => {
            state.set_maximized(false);
            state.shell.send(UserEvent::WindowUnmaximize);
            Ok(Value::Null)
        }
        "window_toggle_maximize" => {
            state.set_maximized(!state.is_maximized());
            state.shell.send(UserEvent::WindowToggleMaximize);
            Ok(Value::Null)
        }
        "window_is_maximized" => Ok(json!(state.is_maximized())),
        "window_is_fullscreen" => Ok(json!(state.is_fullscreen())),
        "window_close" => {
            state.shell.send(UserEvent::WindowClose);
            Ok(Value::Null)
        }
        "window_hide" => {
            state.shell.send(UserEvent::WindowHide);
            Ok(Value::Null)
        }
        "window_show" => {
            state.shell.send(UserEvent::WindowShow);
            Ok(Value::Null)
        }
        "window_focus" => {
            state.shell.send(UserEvent::FocusMain);
            Ok(Value::Null)
        }
        "window_set_title" => {
            let title = args
                .get("title")
                .and_then(Value::as_str)
                .unwrap_or("Chorus")
                .to_owned();
            state.shell.send(UserEvent::WindowSetTitle(title));
            Ok(Value::Null)
        }
        "window_set_fullscreen" => {
            let fullscreen = args
                .get("fullscreen")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            state.set_fullscreen(fullscreen);
            state.shell.send(UserEvent::WindowSetFullscreen(fullscreen));
            Ok(Value::Null)
        }
        "window_start_dragging" => {
            state.shell.send(UserEvent::WindowStartDragging);
            Ok(Value::Null)
        }
        "webview_set_zoom" => {
            let factor = args
                .get("factor")
                .and_then(Value::as_f64)
                .unwrap_or(1.0)
                .clamp(0.5, 3.0);
            state.shell.send(UserEvent::WebViewSetZoom(factor));
            Ok(Value::Null)
        }
        other => Err(format!("command not yet ported from modules/: {other}")),
    }
}
