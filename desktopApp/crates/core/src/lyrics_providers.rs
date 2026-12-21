use std::time::Duration;

use serde::{Deserialize, Serialize};
use serde_json::Value;

use crate::lrc::parse_lrc;
use crate::lyrics_types::{LyricLine, LyricWord, Lyrics};

const TIMEOUT: Duration = Duration::from_secs(5);

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct ProviderMeta {
    pub id: &'static str,
    pub name: &'static str,
    pub on: bool,
    pub kind: &'static str,
    pub synced: bool,
}

pub fn registry() -> Vec<ProviderMeta> {
    vec![
        ProviderMeta { id: "lrcred", name: "lrc.red", on: true, kind: "words", synced: true },
        ProviderMeta { id: "binilyrics", name: "BiniLyrics", on: true, kind: "words", synced: true },
        ProviderMeta { id: "betterlyrics", name: "Better Lyrics", on: true, kind: "words", synced: true },
        ProviderMeta { id: "betterlyricsportato", name: "BetterLyrics Portato", on: true, kind: "words", synced: true },
        ProviderMeta { id: "youlyplus", name: "YouLyPlus", on: true, kind: "words", synced: true },
        ProviderMeta { id: "paxsenix", name: "PaxSenix", on: true, kind: "words", synced: true },
        ProviderMeta { id: "unison", name: "Unison", on: true, kind: "words", synced: true },
        ProviderMeta { id: "simpmusic", name: "SimpMusic", on: true, kind: "words", synced: true },
        ProviderMeta { id: "petitlyrics", name: "PetitLyrics", on: true, kind: "words", synced: true },
        ProviderMeta { id: "lrclib", name: "LRCLIB", on: true, kind: "synced", synced: true },
        ProviderMeta { id: "kugou", name: "KuGou", on: true, kind: "synced", synced: true },
        ProviderMeta { id: "musixmatch", name: "Musixmatch", on: true, kind: "synced", synced: true },
        ProviderMeta { id: "netease", name: "NetEase", on: true, kind: "synced", synced: true },
        ProviderMeta { id: "ytsubtitle", name: "YouTube Subtitle", on: true, kind: "synced", synced: true },
        ProviderMeta { id: "ytm", name: "YouTube Music", on: true, kind: "synced", synced: true },
        ProviderMeta { id: "megalobiz", name: "Megalobiz", on: false, kind: "synced", synced: true },
        ProviderMeta { id: "jiosaavn", name: "JioSaavn", on: false, kind: "plain", synced: false },
        ProviderMeta { id: "genius", name: "Genius", on: false, kind: "plain", synced: false },
    ]
}

pub fn resolve_order(setting: Option<&str>) -> Vec<ProviderMeta> {
    let base = registry();
    let Some(raw) = setting.map(str::trim).filter(|s| !s.is_empty()) else {
        return base;
    };
    let mut out = Vec::with_capacity(base.len());
    let mut seen = Vec::with_capacity(base.len());
    for token in raw.split(',').map(str::trim).filter(|s| !s.is_empty()) {
        let (on, id) = match token.strip_prefix('-') {
            Some(rest) => (false, rest),
            None => (true, token),
        };
        if let Some(mut meta) = base.iter().find(|p| p.id == id).cloned() {
            if !seen.contains(&meta.id) {
                meta.on = on;
                seen.push(meta.id);
                out.push(meta);
            }
        }
    }
    for meta in base {
        if !seen.contains(&meta.id) {
            out.push(meta);
        }
    }
    out
}

pub fn word_timed(l: &Lyrics) -> bool {
    l.lines
        .iter()
        .any(|line| line.words.as_ref().is_some_and(|w| !w.is_empty()))
}

pub fn settles(l: &Lyrics, prefer_words: bool) -> bool {
    l.instrumental || (l.synced && (word_timed(l) || !prefer_words))
}

fn http_client() -> reqwest::Client {
    static CLIENT: std::sync::OnceLock<reqwest::Client> = std::sync::OnceLock::new();
    CLIENT
        .get_or_init(|| {
            reqwest::Client::builder()
                .timeout(TIMEOUT)
                .user_agent("ChorusDesktop/0.1 (lyrics)")
                .build()
                .unwrap_or_default()
        })
        .clone()
}

pub fn lyrics_from_content(provider: &str, source: &str, raw: &str) -> Option<Lyrics> {
    let lines = parse_lrc_or_ttml(raw);
    if lines.is_empty() {
        return None;
    }
    let synced = lines
        .iter()
        .any(|l| l.time_ms.is_some() || l.words.as_ref().is_some_and(|w| !w.is_empty()));
    Some(Lyrics {
        source: source.to_owned(),
        provider: provider.to_owned(),
        synced,
        instrumental: false,
        lines,
        ..Default::default()
    })
}

fn lyrics_from_plain(provider: &str, source: &str, plain: &str) -> Option<Lyrics> {
    let lines: Vec<LyricLine> = plain
        .lines()
        .map(|l| LyricLine::simple(None, l.trim().to_owned()))
        .collect();
    if lines.iter().all(|l| l.text.is_empty()) {
        return None;
    }
    Some(Lyrics {
        source: source.to_owned(),
        provider: provider.to_owned(),
        synced: false,
        instrumental: false,
        lines,
        ..Default::default()
    })
}

pub async fn fetch_from(
    provider: &str,
    video_id: &str,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    let client = http_client();
    fetch_with_client(&client, provider, video_id, title, artist, duration_secs).await
}

pub async fn fetch_best(
    video_id: &str,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
    preferred: Option<&str>,
) -> Option<Lyrics> {
    fetch_best_with_order(video_id, title, artist, duration_secs, preferred, None).await
}

pub async fn fetch_best_with_order(
    video_id: &str,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
    preferred: Option<&str>,
    order_setting: Option<&str>,
) -> Option<Lyrics> {
    use futures_util::stream::{FuturesUnordered, StreamExt};

    let client = http_client();
    if let Some(pref) = preferred.filter(|s| !s.is_empty() && *s != "ytm") {
        if let Some(found) = fetch_with_client(&client, pref, video_id, title, artist, duration_secs).await {
            return Some(found);
        }
    }

    let providers: Vec<(usize, &'static str)> = resolve_order(order_setting)
        .into_iter()
        .enumerate()
        .filter(|(_, m)| m.on && m.id != "ytm" && Some(m.id) != preferred)
        .map(|(i, m)| (i, m.id))
        .collect();

    if providers.is_empty() {
        return None;
    }

    let mut futs = FuturesUnordered::new();
    for (rank, id) in providers {
        let c = client.clone();
        let vid = video_id.to_owned();
        let t = title.to_owned();
        let a = artist.to_owned();
        futs.push(async move {
            let res = fetch_with_client(&c, id, &vid, &t, &a, duration_secs).await;
            (rank, res)
        });
    }

    let mut synced_fallback: Option<(usize, Lyrics)> = None;
    let mut plain_fallback: Option<(usize, Lyrics)> = None;

    while let Some((rank, maybe_lyrics)) = futs.next().await {
        let Some(found) = maybe_lyrics else {
            continue;
        };
        if settles(&found, true) {
            return Some(found);
        }
        if found.synced {
            if synced_fallback.as_ref().is_none_or(|(r, _)| rank < *r) {
                synced_fallback = Some((rank, found));
            }
        } else if plain_fallback.as_ref().is_none_or(|(r, _)| rank < *r) {
            plain_fallback = Some((rank, found));
        }
    }

    synced_fallback.or(plain_fallback).map(|(_, l)| l)
}

async fn fetch_with_client(
    client: &reqwest::Client,
    id: &str,
    video_id: &str,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    match id {
        "lrcred" => fetch_lrcred(client, title, artist, duration_secs).await,
        "binilyrics" | "binimum" => fetch_binilyrics(client, title, artist, duration_secs).await,
        "betterlyrics" | "boidu" => fetch_betterlyrics(client, title, artist, duration_secs).await,
        "betterlyricsportato" | "qq" => fetch_betterlyrics_portato(client, title, artist, duration_secs).await,
        "youlyplus" | "lyricsplus" => fetch_youlyplus(client, title, artist, duration_secs).await,
        "paxsenix" => fetch_paxsenix(client, title, artist, duration_secs).await,
        "unison" => fetch_unison(client, video_id, title, artist, duration_secs).await,
        "simpmusic" => fetch_simpmusic(client, video_id).await,
        "petitlyrics" => fetch_petitlyrics(client, title, artist).await,
        "lrclib" => fetch_lrclib(client, title, artist, duration_secs).await,
        "kugou" => fetch_kugou(client, title, artist, duration_secs).await,
        "musixmatch" => fetch_musixmatch(client, title, artist, duration_secs).await,
        "netease" => fetch_netease(client, title, artist).await,
        "ytsubtitle" => fetch_yt_subtitle(client, video_id).await,
        "megalobiz" => fetch_megalobiz(client, title, artist).await,
        "jiosaavn" => fetch_jiosaavn(client, title, artist).await,
        "genius" => fetch_genius(client, title, artist).await,
        _ => None,
    }
}

async fn fetch_lrclib(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let mut url = format!(
        "https://lrclib.net/api/get?track_name={}&artist_name={}",
        urlencoding::encode(title),
        urlencoding::encode(artist)
    );
    if let Some(d) = duration_secs.filter(|d| *d > 0.0) {
        url.push_str(&format!("&duration={}", d.round() as u64));
    }
    let val: Value = client.get(&url).send().await.ok()?.json().await.ok()?;
    if val.get("instrumental").and_then(Value::as_bool) == Some(true) {
        return Some(Lyrics {
            source: "LRCLIB".to_owned(),
            provider: "lrclib".to_owned(),
            synced: true,
            instrumental: true,
            lines: Vec::new(),
            ..Default::default()
        });
    }
    if let Some(synced) = val.get("syncedLyrics").and_then(Value::as_str) {
        if let Some(l) = lyrics_from_content("lrclib", "LRCLIB", synced) {
            return Some(l);
        }
    }
    val.get("plainLyrics")
        .and_then(Value::as_str)
        .and_then(|p| lyrics_from_plain("lrclib", "LRCLIB", p))
}

async fn fetch_simpmusic(client: &reqwest::Client, video_id: &str) -> Option<Lyrics> {
    if video_id.trim().is_empty() {
        return None;
    }
    let url = format!("https://api-lyrics.simpmusic.org/v1/{video_id}");
    let val: Value = client.get(&url).send().await.ok()?.json().await.ok()?;
    let data = val.get("data").and_then(Value::as_array)?.first()?;
    for key in ["richSyncedLyrics", "ttml", "syncedLyrics", "lrc"] {
        if let Some(raw) = data.get(key).and_then(Value::as_str) {
            if let Some(l) = lyrics_from_content("simpmusic", "SimpMusic", raw) {
                return Some(l);
            }
        }
    }
    data.get("plainLyrics")
        .and_then(Value::as_str)
        .and_then(|p| lyrics_from_plain("simpmusic", "SimpMusic", p))
}

async fn fetch_betterlyrics(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let mut url = format!(
        "https://lyrics-api.boidu.dev/getLyrics?s={}&a={}",
        urlencoding::encode(title),
        urlencoding::encode(artist)
    );
    if let Some(d) = duration_secs.filter(|d| *d > 0.0) {
        url.push_str(&format!("&d={}", d.round() as u64));
    }
    let resp = client.get(&url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let body = resp.text().await.ok()?;
    if let Ok(val) = serde_json::from_str::<Value>(&body) {
        for key in ["ttml", "lyrics", "lrc", "syncedLyrics"] {
            if let Some(raw) = val.get(key).and_then(Value::as_str) {
                if let Some(l) = lyrics_from_content("betterlyrics", "Better Lyrics", raw) {
                    return Some(l);
                }
            }
        }
    }
    lyrics_from_content("betterlyrics", "Better Lyrics", &body)
}

async fn fetch_lrcred(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let mut url = format!(
        "https://lrc.red/api/lyrics?title={}&artist={}",
        urlencoding::encode(title),
        urlencoding::encode(artist)
    );
    if let Some(d) = duration_secs.filter(|d| *d > 0.0) {
        url.push_str(&format!("&duration={}", d.round() as u64));
    }
    let resp = client.get(&url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let body = resp.text().await.ok()?;
    if let Ok(val) = serde_json::from_str::<Value>(&body) {
        for key in ["ttml", "elrc", "lrc", "syncedLyrics", "lyrics"] {
            if let Some(raw) = val.get(key).and_then(Value::as_str) {
                if let Some(l) = lyrics_from_content("lrcred", "lrc.red", raw) {
                    return Some(l);
                }
                if let Some(p) = lyrics_from_plain("lrcred", "lrc.red", raw) {
                    return Some(p);
                }
            }
        }
    }
    lyrics_from_content("lrcred", "lrc.red", &body)
}

async fn fetch_youlyplus(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let mut url = format!(
        "https://lyricsplus.prjktla.workers.dev/v2/lyrics/get?title={}&artist={}",
        urlencoding::encode(title),
        urlencoding::encode(artist)
    );
    if let Some(d) = duration_secs.filter(|d| *d > 0.0) {
        url.push_str(&format!("&duration={}", d.round() as u64));
    }
    let resp = client.get(&url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let body = resp.text().await.ok()?;
    lyrics_from_content("youlyplus", "YouLyPlus", &body)
}

async fn fetch_netease(client: &reqwest::Client, title: &str, artist: &str) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let q = format!("{title} {artist}").trim().to_owned();
    let search_url = format!(
        "https://music.163.com/api/search/get?s={}&type=1&limit=3",
        urlencoding::encode(&q)
    );
    let search: Value = client
        .get(&search_url)
        .header("Referer", "https://music.163.com")
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;
    let song_id = search
        .get("result")
        .and_then(|r| r.get("songs"))
        .and_then(Value::as_array)?
        .first()?
        .get("id")?
        .as_u64()?;
    let lyric_url = format!("https://music.163.com/api/song/lyric?id={song_id}&lv=1&tv=-1&yv=1");
    let lyric: Value = client
        .get(&lyric_url)
        .header("Referer", "https://music.163.com")
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;
    let lrc = lyric.get("lrc").and_then(|l| l.get("lyric")).and_then(Value::as_str)?;
    lyrics_from_content("netease", "NetEase", lrc)
}

async fn fetch_betterlyrics_portato(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let mut url = format!(
        "https://lyrics-api.boidu.dev/qq/getLyrics?s={}&a={}",
        urlencoding::encode(title),
        urlencoding::encode(artist)
    );
    if let Some(d) = duration_secs.filter(|d| *d > 0.0) {
        url.push_str(&format!("&d={}", d.round() as u64));
    }
    let resp = client.get(&url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let body = resp.text().await.ok()?;
    if let Ok(val) = serde_json::from_str::<Value>(&body) {
        for key in ["ttml", "lyrics", "lrc", "syncedLyrics"] {
            if let Some(raw) = val.get(key).and_then(Value::as_str) {
                if let Some(l) = lyrics_from_content("betterlyricsportato", "BetterLyrics Portato", raw) {
                    return Some(l);
                }
            }
        }
    }
    lyrics_from_content("betterlyricsportato", "BetterLyrics Portato", &body)
}

async fn fetch_binilyrics(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let mut url = format!(
        "https://lyrics-api.binimum.org/?track={}&artist={}",
        urlencoding::encode(title),
        urlencoding::encode(artist)
    );
    if let Some(d) = duration_secs.filter(|d| *d > 0.0) {
        url.push_str(&format!("&duration={}", d.round() as u64));
    }
    let val: Value = client.get(&url).send().await.ok()?.json().await.ok()?;
    let lyrics_url = val
        .get("results")
        .and_then(Value::as_array)?
        .first()?
        .get("lyricsUrl")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())?;
    let resp = client.get(lyrics_url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let body = resp.text().await.ok()?;
    lyrics_from_content("binilyrics", "BiniLyrics", &body)
}

async fn fetch_unison(
    client: &reqwest::Client,
    video_id: &str,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    let urls: Vec<String> = {
        let mut out = Vec::new();
        if !video_id.trim().is_empty() {
            out.push(format!(
                "https://unison.boidu.dev/lyrics?v={}",
                urlencoding::encode(video_id)
            ));
        }
        if !title.trim().is_empty() && !artist.trim().is_empty() {
            let mut u = format!(
                "https://unison.boidu.dev/lyrics?song={}&artist={}",
                urlencoding::encode(title.trim()),
                urlencoding::encode(artist.trim())
            );
            if let Some(d) = duration_secs.filter(|d| *d > 0.0) {
                u.push_str(&format!("&duration={}", d.round() as u64));
            }
            out.push(u);
        }
        out
    };
    for url in urls {
        let Ok(resp) = client.get(&url).send().await else { continue };
        if !resp.status().is_success() {
            continue;
        }
        let Ok(val) = resp.json::<Value>().await else { continue };
        if val.get("success").and_then(Value::as_bool) != Some(true) {
            continue;
        }
        if let Some(raw) = val
            .get("data")
            .and_then(|d| d.get("lyrics"))
            .and_then(Value::as_str)
            .filter(|s| !s.trim().is_empty())
        {
            if let Some(l) = lyrics_from_content("unison", "Unison", raw) {
                return Some(l);
            }
        }
    }
    None
}

async fn fetch_paxsenix(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let query = format!("{title} {artist}").trim().to_owned();
    let search_url = format!(
        "https://lyrics.paxsenix.org/apple-music/search?q={}",
        urlencoding::encode(&query)
    );
    let results: Value = client
        .get(&search_url)
        .header("User-Agent", "chorusmusic/1.0")
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;
    let target_ms = duration_secs.filter(|d| *d > 0.0).map(|d| (d * 1000.0) as i64);
    let arr = results.as_array()?;
    let mut ranked: Vec<(i64, String)> = arr
        .iter()
        .filter_map(|item| {
            let id = item
                .get("id")
                .and_then(|v| v.as_str().map(str::to_owned).or_else(|| v.as_i64().map(|n| n.to_string())))?;
            let score = match (target_ms, item.get("duration").and_then(Value::as_i64)) {
                (Some(t), Some(d)) => -(t - d).abs(),
                _ => -10_000,
            };
            Some((score, id))
        })
        .collect();
    ranked.sort_by(|a, b| b.0.cmp(&a.0));
    let mut fallback: Option<Lyrics> = None;
    for (_, id) in ranked.into_iter().take(3) {
        let lyrics_url = format!(
            "https://lyrics.paxsenix.org/apple-music/lyrics?id={}",
            urlencoding::encode(&id)
        );
        let Ok(resp) = client
            .get(&lyrics_url)
            .header("User-Agent", "chorusmusic/1.0")
            .send()
            .await
        else {
            continue;
        };
        if !resp.status().is_success() {
            continue;
        }
        let Ok(val) = resp.json::<Value>().await else { continue };
        for key in ["ttmlContent", "elrcMultiPerson", "elrc", "lrc"] {
            if let Some(raw) = val.get(key).and_then(Value::as_str).filter(|s| !s.trim().is_empty()) {
                if let Some(l) = lyrics_from_content("paxsenix", "PaxSenix", raw) {
                    if word_timed(&l) {
                        return Some(l);
                    }
                    if fallback.is_none() {
                        fallback = Some(l);
                    }
                }
            }
        }
        if fallback.is_none() {
            if let Some(plain) = val.get("plain").and_then(Value::as_str) {
                fallback = lyrics_from_plain("paxsenix", "PaxSenix", plain);
            }
        }
    }
    fallback
}

async fn fetch_petitlyrics(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    use base64::Engine as _;
    for lyrics_type in ["3", "1"] {
        let form = [
            ("key_title", title),
            ("key_artist", artist),
            ("lyricsType", lyrics_type),
            ("terminalType", "10"),
            ("clientAppId", "p1110417"),
        ];
        let Ok(resp) = client
            .post("https://p1.petitlyrics.com/api/GetPetitLyricsData.php")
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 14)")
            .form(&form)
            .send()
            .await
        else {
            continue;
        };
        if !resp.status().is_success() {
            continue;
        }
        let Ok(xml) = resp.text().await else { continue };
        let Some(b64) = extract_tag_text(&xml, "lyricsData") else { continue };
        let Ok(bytes) = base64::engine::general_purpose::STANDARD.decode(b64.trim()) else {
            continue;
        };
        let Ok(decoded) = String::from_utf8(bytes) else { continue };
        if lyrics_type == "3" {
            let lines = parse_petit_wsy(&decoded);
            if !lines.is_empty() {
                return Some(Lyrics {
                    source: "PetitLyrics".to_owned(),
                    provider: "petitlyrics".to_owned(),
                    synced: true,
                    instrumental: false,
                    lines,
                    ..Default::default()
                });
            }
        } else if let Some(l) = lyrics_from_plain("petitlyrics", "PetitLyrics", &decoded) {
            return Some(l);
        }
    }
    None
}

fn extract_tag_text(xml: &str, tag: &str) -> Option<String> {
    let open = format!("<{tag}>");
    let close = format!("</{tag}>");
    let start = xml.find(&open)? + open.len();
    let end = xml[start..].find(&close)?;
    Some(xml[start..start + end].to_owned())
}

fn parse_petit_wsy(wsy: &str) -> Vec<LyricLine> {
    let mut lines = Vec::new();
    let mut pos = 0;
    while let Some(rel_start) = wsy[pos..].find("<line>") {
        let start = pos + rel_start + 6;
        let Some(rel_end) = wsy[start..].find("</line>") else { break };
        let block = &wsy[start..start + rel_end];
        pos = start + rel_end + 7;

        let line_text = extract_tag_text(block, "linestring")
            .map(|s| decode_xml_entities(&s))
            .unwrap_or_default();
        if line_text.trim().is_empty() {
            continue;
        }
        let mut chars: Vec<(i64, i64, String)> = Vec::new();
        let mut wpos = 0;
        while let Some(w_start) = block[wpos..].find("<word>") {
            let ws = wpos + w_start + 6;
            let Some(w_end) = block[ws..].find("</word>") else { break };
            let wblock = &block[ws..ws + w_end];
            wpos = ws + w_end + 7;
            let s = extract_tag_text(wblock, "starttime")
                .and_then(|v| v.trim().parse::<i64>().ok())
                .unwrap_or(-1);
            let e = extract_tag_text(wblock, "endtime")
                .and_then(|v| v.trim().parse::<i64>().ok())
                .unwrap_or(-1);
            let ch = extract_tag_text(wblock, "wordstring")
                .map(|v| decode_xml_entities(&v))
                .unwrap_or_default();
            if s >= 0 && e > s && !ch.is_empty() {
                chars.push((s, e, ch));
            }
        }
        let mut words = Vec::new();
        let mut acc = String::new();
        let mut acc_start = -1i64;
        let mut acc_end = -1i64;
        let flush = |acc: &mut String, acc_start: &mut i64, acc_end: &mut i64, words: &mut Vec<LyricWord>| {
            if !acc.is_empty() && *acc_start >= 0 && *acc_end > *acc_start {
                words.push(LyricWord {
                    text: std::mem::take(acc),
                    start_ms: *acc_start as u64,
                    end_ms: *acc_end as u64,
                    bg: false,
                });
            } else {
                acc.clear();
            }
            *acc_start = -1;
            *acc_end = -1;
        };
        for (s, e, ch) in chars {
            if ch.trim().is_empty() {
                flush(&mut acc, &mut acc_start, &mut acc_end, &mut words);
            } else {
                if acc_start < 0 {
                    acc_start = s;
                }
                acc_end = acc_end.max(e);
                acc.push_str(&ch);
            }
        }
        flush(&mut acc, &mut acc_start, &mut acc_end, &mut words);
        if !words.is_empty() {
            let time_ms = Some(words[0].start_ms);
            lines.push(LyricLine {
                time_ms,
                text: line_text.trim().to_owned(),
                words: Some(words),
                ..Default::default()
            });
        }
    }
    lines
}

async fn fetch_kugou(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    use base64::Engine as _;
    let keyword = format!("{title} - {artist}");
    let mut url = format!(
        "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword={}",
        urlencoding::encode(&keyword)
    );
    if let Some(d) = duration_secs.filter(|d| *d > 0.0) {
        url.push_str(&format!("&duration={}", (d * 1000.0).round() as u64));
    }
    let val: Value = client.get(&url).send().await.ok()?.json().await.ok()?;
    let candidate = val.get("candidates").and_then(Value::as_array)?.first()?;
    let id = candidate.get("id")?.as_i64()?;
    let accesskey = candidate.get("accesskey").and_then(Value::as_str)?;
    let dl_url = format!(
        "https://lyrics.kugou.com/download?fmt=lrc&charset=utf8&client=pc&ver=1&id={id}&accesskey={}",
        urlencoding::encode(accesskey)
    );
    let dl: Value = client.get(&dl_url).send().await.ok()?.json().await.ok()?;
    let b64 = dl.get("content").and_then(Value::as_str)?;
    let bytes = base64::engine::general_purpose::STANDARD.decode(b64.trim()).ok()?;
    let lrc = String::from_utf8(bytes).ok()?;
    lyrics_from_content("kugou", "KuGou", &lrc)
}

fn hmac_sha256(key: &[u8], data: &[u8]) -> [u8; 32] {
    use sha2::{Digest, Sha256};
    let mut k = [0u8; 64];
    if key.len() > 64 {
        let h = Sha256::digest(key);
        k[..32].copy_from_slice(&h);
    } else {
        k[..key.len()].copy_from_slice(key);
    }
    let mut ipad = [0x36u8; 64];
    let mut opad = [0x5cu8; 64];
    for i in 0..64 {
        ipad[i] ^= k[i];
        opad[i] ^= k[i];
    }
    let mut inner = Sha256::new();
    inner.update(ipad);
    inner.update(data);
    let inner_hash = inner.finalize();
    let mut outer = Sha256::new();
    outer.update(opad);
    outer.update(inner_hash);
    let out = outer.finalize();
    let mut arr = [0u8; 32];
    arr.copy_from_slice(&out);
    arr
}

fn mxm_sign(url_with_params: &str) -> String {
    use base64::Engine as _;
    let now = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs() as i64;
    let (y, m, d) = unix_days_to_ymd(now.div_euclid(86_400));
    let date_str = format!("{y:04}{m:02}{d:02}");
    let msg = format!("{url_with_params}{date_str}");
    let sig_bytes = hmac_sha256(b"RJDefUswhwjkZDeM", msg.as_bytes());
    let sig = base64::engine::general_purpose::STANDARD.encode(sig_bytes);
    format!(
        "{url_with_params}&signature={}&signature_protocol=sha256",
        urlencoding::encode(&sig)
    )
}

fn unix_days_to_ymd(days: i64) -> (i64, i64, i64) {
    let z = days + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = doy - (153 * mp + 2) / 5 + 1;
    let m = if mp < 10 { mp + 3 } else { mp - 9 };
    let y = if m <= 2 { y + 1 } else { y };
    (y, m, d)
}

async fn fetch_musixmatch(
    client: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<f64>,
) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    const BASE: &str = "https://apic.musixmatch.com/ws/1.1";
    let ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36";
    let token_url = mxm_sign(&format!("{BASE}/token.get?app_id=web-desktop-app-v1.0"));
    let token_val: Value = client
        .get(&token_url)
        .header("User-Agent", ua)
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;
    let token = token_val
        .get("message")
        .and_then(|m| m.get("body"))
        .and_then(|b| b.get("user_token"))
        .and_then(Value::as_str)?;
    let search_url = mxm_sign(&format!(
        "{BASE}/track.search?app_id=web-desktop-app-v1.0&q_track={}&q_artist={}&f_has_lyrics=1&s_track_rating=desc&quorum_factor=1&page_size=5&page=1&usertoken={}",
        urlencoding::encode(title),
        urlencoding::encode(artist),
        urlencoding::encode(token)
    ));
    let search_val: Value = client
        .get(&search_url)
        .header("User-Agent", ua)
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;
    let list = search_val
        .get("message")
        .and_then(|m| m.get("body"))
        .and_then(|b| b.get("track_list"))
        .and_then(Value::as_array)?;
    let target_s = duration_secs.filter(|d| *d > 0.0).map(|d| d.round() as i64);
    let best = list.iter().filter_map(|it| it.get("track")).max_by_key(|tr| {
        match (target_s, tr.get("track_length").and_then(Value::as_i64)) {
            (Some(t), Some(d)) => -(t - d).abs(),
            _ => -10_000,
        }
    })?;
    let track_id = best.get("track_id")?.as_i64()?;
    if best.get("has_subtitles").and_then(Value::as_i64) == Some(1) {
        let sub_url = mxm_sign(&format!(
            "{BASE}/track.subtitle.get?app_id=web-desktop-app-v1.0&track_id={track_id}&subtitle_format=mxm&usertoken={}",
            urlencoding::encode(token)
        ));
        if let Ok(resp) = client.get(&sub_url).header("User-Agent", ua).send().await {
            if let Ok(sub_val) = resp.json::<Value>().await {
                if let Some(body) = sub_val
                    .get("message")
                    .and_then(|m| m.get("body"))
                    .and_then(|b| b.get("subtitle"))
                    .and_then(|s| s.get("subtitle_body"))
                    .and_then(Value::as_str)
                {
                    if let Ok(arr) = serde_json::from_str::<Vec<Value>>(body) {
                        let lines: Vec<LyricLine> = arr
                            .iter()
                            .filter_map(|l| {
                                let text = l.get("text").and_then(Value::as_str)?.trim();
                                if text.is_empty() {
                                    return None;
                                }
                                let sec = l.get("time")?.get("total")?.as_f64()?;
                                Some(LyricLine::simple(Some((sec * 1000.0).round() as u64), text.to_owned()))
                            })
                            .collect();
                        if !lines.is_empty() {
                            return Some(Lyrics {
                                source: "Musixmatch".to_owned(),
                                provider: "musixmatch".to_owned(),
                                synced: true,
                                instrumental: false,
                                lines,
                                ..Default::default()
                            });
                        }
                    }
                }
            }
        }
    }
    let plain_url = mxm_sign(&format!(
        "{BASE}/track.lyrics.get?app_id=web-desktop-app-v1.0&track_id={track_id}&usertoken={}",
        urlencoding::encode(token)
    ));
    let plain_val: Value = client
        .get(&plain_url)
        .header("User-Agent", ua)
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;
    let body = plain_val
        .get("message")
        .and_then(|m| m.get("body"))
        .and_then(|b| b.get("lyrics"))
        .and_then(|l| l.get("lyrics_body"))
        .and_then(Value::as_str)?;
    lyrics_from_plain("musixmatch", "Musixmatch", body)
}

async fn fetch_megalobiz(client: &reqwest::Client, title: &str, artist: &str) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let q = format!("{artist} {title}").trim().to_owned();
    let search_url = format!(
        "https://www.megalobiz.com/searchall?qry={}",
        urlencoding::encode(&q)
    );
    let results = client.get(&search_url).send().await.ok()?.text().await.ok()?;
    let link_re = regex::Regex::new(r#"(?i)href=["'](/lrc/maker/download/[^"']+)["']"#).ok()?;
    let path = link_re.captures(&results)?.get(1)?.as_str().replace("&amp;", "&");
    let page = client
        .get(format!("https://www.megalobiz.com{path}"))
        .send()
        .await
        .ok()?
        .text()
        .await
        .ok()?;
    let body_re = regex::Regex::new(r#"(?is)id=["']lrc_[^"']*_details["'][^>]*>(.*?)</span>"#).ok()?;
    let raw = body_re.captures(&page)?.get(1)?.as_str();
    let br_re = regex::Regex::new(r#"(?i)<br\s*/?>"#).ok()?;
    let with_nl = br_re.replace_all(raw, "\n");
    let lrc = strip_xml_tags(&with_nl);
    lyrics_from_content("megalobiz", "Megalobiz", &lrc)
}

async fn fetch_jiosaavn(client: &reqwest::Client, title: &str, artist: &str) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let q = format!("{title} {artist}").trim().to_owned();
    let search_url = format!(
        "https://www.jiosaavn.com/api.php?__call=search.getResults&q={}&_format=json&_marker=0&n=5",
        urlencoding::encode(&q)
    );
    let search_val: Value = client.get(&search_url).send().await.ok()?.json().await.ok()?;
    let lyrics_id = search_val
        .get("results")
        .and_then(Value::as_array)?
        .iter()
        .find(|e| e.get("has_lyrics").and_then(Value::as_str) == Some("true"))?
        .get("id")
        .and_then(Value::as_str)?;
    let lyrics_url = format!(
        "https://www.jiosaavn.com/api.php?__call=lyrics.getLyrics&lyrics_id={}&_format=json&_marker=0",
        urlencoding::encode(lyrics_id)
    );
    let lyrics_val: Value = client.get(&lyrics_url).send().await.ok()?.json().await.ok()?;
    let raw = lyrics_val.get("lyrics").and_then(Value::as_str)?;
    let br_re = regex::Regex::new(r#"(?i)<br\s*/?>"#).ok()?;
    let text = strip_xml_tags(&br_re.replace_all(raw, "\n"));
    lyrics_from_plain("jiosaavn", "JioSaavn", &text)
}

async fn fetch_genius(client: &reqwest::Client, title: &str, artist: &str) -> Option<Lyrics> {
    if title.trim().is_empty() {
        return None;
    }
    let q = format!("{artist} {title}").trim().to_owned();
    let search_url = format!(
        "https://genius.com/api/search/multi?q={}",
        urlencoding::encode(&q)
    );
    let val: Value = client
        .get(&search_url)
        .header("User-Agent", "SyncedLyrics")
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;
    let sections = val
        .get("response")
        .and_then(|r| r.get("sections"))
        .and_then(Value::as_array)?;
    let song_url = sections
        .iter()
        .find(|s| s.get("type").and_then(Value::as_str) == Some("song"))?
        .get("hits")
        .and_then(Value::as_array)?
        .first()?
        .get("result")?
        .get("url")
        .and_then(Value::as_str)?;
    let html = client
        .get(song_url)
        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
        .send()
        .await
        .ok()?
        .text()
        .await
        .ok()?;
    let cont_re = regex::Regex::new(r#"(?is)data-lyrics-container=["']true["'][^>]*>(.*?)</div>"#).ok()?;
    let br_re = regex::Regex::new(r#"(?i)<br\s*/?>"#).ok()?;
    let mut parts = Vec::new();
    for cap in cont_re.captures_iter(&html) {
        if let Some(m) = cap.get(1) {
            parts.push(strip_xml_tags(&br_re.replace_all(m.as_str(), "\n")));
        }
    }
    let combined = parts.join("\n");
    lyrics_from_plain("genius", "Genius", &combined)
}

async fn fetch_yt_subtitle(client: &reqwest::Client, video_id: &str) -> Option<Lyrics> {
    let vid = video_id.trim();
    if vid.is_empty() {
        return None;
    }
    use base64::Engine as _;
    let mut raw_params = Vec::with_capacity(2 + vid.len());
    raw_params.push(0x0a);
    raw_params.push(vid.len() as u8);
    raw_params.extend_from_slice(vid.as_bytes());
    let params = base64::engine::general_purpose::STANDARD.encode(&raw_params);

    let body = serde_json::json!({
        "context": {
            "client": {
                "clientName": "WEB",
                "clientVersion": "2.20261101.01.00",
                "hl": "en",
                "gl": "US"
            }
        },
        "params": params
    });

    let url = "https://music.youtube.com/youtubei/v1/get_transcript?key=AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX3";
    let resp = client
        .post(url)
        .header("Content-Type", "application/json")
        .body(body.to_string())
        .send()
        .await
        .ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let val: Value = resp.json().await.ok()?;
    let cue_groups = val
        .get("actions")?
        .as_array()?
        .first()?
        .get("updateEngagementPanelAction")?
        .get("content")?
        .get("transcriptRenderer")?
        .get("body")?
        .get("transcriptBodyRenderer")?
        .get("cueGroups")?
        .as_array()?;

    let mut lines = Vec::new();
    for group in cue_groups {
        let Some(cue) = group
            .get("transcriptCueGroupRenderer")
            .and_then(|g| g.get("cues"))
            .and_then(Value::as_array)
            .and_then(|arr| arr.first())
            .and_then(|c| c.get("transcriptCueRenderer"))
        else {
            continue;
        };
        let time_ms = cue
            .get("startOffsetMs")
            .and_then(|v| {
                v.as_u64()
                    .or_else(|| v.as_str().and_then(|s| s.parse::<u64>().ok()))
            })?;
        let text = cue
            .get("cue")
            .and_then(|c| c.get("simpleText"))
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim_matches(|c: char| c == '♪' || c.is_whitespace());
        if !text.is_empty() {
            lines.push(LyricLine::simple(Some(time_ms), text.to_owned()));
        }
    }
    if lines.is_empty() {
        return None;
    }
    Some(Lyrics {
        source: "YouTube Subtitle".to_owned(),
        provider: "ytsubtitle".to_owned(),
        synced: true,
        instrumental: false,
        lines,
        ..Default::default()
    })
}

// ---------------------------------------------------------------------------
// Multi-format parser: JSON/KPOE -> TTML/AAML -> Enhanced LRC -> plain LRC
// ---------------------------------------------------------------------------

pub fn parse_lrc_or_ttml(text: &str) -> Vec<LyricLine> {
    let trimmed = text.trim();
    if trimmed.is_empty() {
        return Vec::new();
    }

    if (trimmed.starts_with('[') || trimmed.starts_with('{'))
        && (trimmed.contains("\"text\"")
            || trimmed.contains("\"time\"")
            || trimmed.contains("\"words\"")
            || trimmed.contains("\"syllabus\"")
            || trimmed.contains("\"start\"")
            || trimmed.contains("\"startTime\""))
    {
        if let Ok(val) = serde_json::from_str::<Value>(trimmed) {
            let lines = parse_json_lyrics(&val);
            if !lines.is_empty() {
                return lines;
            }
        }
    }

    // 2. TTML / Apple Music AAML XML
    if trimmed.starts_with('<') || trimmed.contains("<p ") || trimmed.contains("<tt") {
        let ttml_lines = parse_ttml_aaml(trimmed);
        if !ttml_lines.is_empty() {
            return ttml_lines;
        }
    }

    // 3. Enhanced LRC / standard LRC
    parse_elrc(text)
}

fn parse_json_lyrics(val: &Value) -> Vec<LyricLine> {
    let arr_opt = val
        .as_array()
        .or_else(|| val.get("lyrics").and_then(Value::as_array))
        .or_else(|| val.get("lines").and_then(Value::as_array))
        .or_else(|| val.get("element").and_then(Value::as_array));
    let Some(arr) = arr_opt else {
        return Vec::new();
    };

    let mut out = Vec::with_capacity(arr.len());
    for item in arr {
        let line_time = item
            .get("time")
            .or_else(|| item.get("startTime"))
            .or_else(|| item.get("start"))
            .or_else(|| item.get("t"))
            .and_then(parse_time_val);
        let line_dur = item.get("duration").and_then(parse_time_val);
        let line_end = item
            .get("endTime")
            .or_else(|| item.get("end"))
            .and_then(parse_time_val)
            .or_else(|| match (line_time, line_dur) {
                (Some(t), Some(d)) => Some(t.saturating_add(d)),
                _ => None,
            });
        let bg_line = item
            .get("element")
            .and_then(|e| e.get("isBackground"))
            .and_then(Value::as_bool)
            .unwrap_or(false);

        let mut words = Vec::new();
        let word_arr = item
            .get("syllabus")
            .and_then(Value::as_array)
            .or_else(|| item.get("words").and_then(Value::as_array));
        if let Some(w_arr) = word_arr {
            for w in w_arr {
                let w_text = w
                    .get("text")
                    .or_else(|| w.get("word"))
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .to_owned();
                if w_text.is_empty() {
                    continue;
                }
                let w_start = w
                    .get("time")
                    .or_else(|| w.get("startTime"))
                    .or_else(|| w.get("start"))
                    .and_then(parse_time_val)
                    .or(line_time);
                let w_dur = w.get("duration").and_then(parse_time_val);
                let w_end = w
                    .get("endTime")
                    .or_else(|| w.get("end"))
                    .and_then(parse_time_val)
                    .or_else(|| match (w_start, w_dur) {
                        (Some(s), Some(d)) => Some(s.saturating_add(d)),
                        _ => w_start.map(|s| s + 500),
                    });
                let bg = bg_line
                    || w.get("isBackground")
                        .and_then(Value::as_bool)
                        .unwrap_or(false);
                if let (Some(start_ms), Some(end_ms)) = (w_start, w_end) {
                    words.push(LyricWord {
                        text: w_text,
                        start_ms,
                        end_ms: end_ms.max(start_ms),
                        bg,
                    });
                }
            }
        }

        let mut line_text = item
            .get("text")
            .or_else(|| item.get("line"))
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_owned();
        if line_text.is_empty() && !words.is_empty() {
            line_text = words
                .iter()
                .map(|w| w.text.as_str())
                .collect::<String>()
                .trim()
                .to_owned();
        }
        let translation = item
            .get("translation")
            .and_then(Value::as_str)
            .map(|s| s.trim().to_owned())
            .filter(|s| !s.is_empty());
        let romanized = item
            .get("romanization")
            .or_else(|| item.get("transliteration"))
            .and_then(Value::as_str)
            .map(|s| s.trim().to_owned())
            .filter(|s| !s.is_empty());

        if !line_text.is_empty() || line_time.is_some() {
            out.push(LyricLine {
                time_ms: line_time,
                end_time_ms: line_end,
                text: line_text,
                words: (!words.is_empty()).then_some(words),
                translation,
                romanized,
                ..Default::default()
            });
        }
    }

    out.sort_by_key(|l| l.time_ms);
    out
}

fn parse_ttml_aaml(xml: &str) -> Vec<LyricLine> {
    let readings = ttml_transliterations(xml);
    let mut lines = Vec::new();
    let mut pos = 0;
    while let Some(p_start) = xml[pos..].find("<p") {
        let abs_p_start = pos + p_start;
        let next_ch = xml[abs_p_start + 2..].chars().next();
        if !matches!(next_ch, Some('>') | Some(' ') | Some('\t') | Some('\n') | Some('\r')) {
            pos = abs_p_start + 2;
            continue;
        }
        let Some(p_tag_end) = xml[abs_p_start..].find('>') else {
            break;
        };
        let abs_p_tag_end = abs_p_start + p_tag_end;
        let p_tag_str = &xml[abs_p_start..abs_p_tag_end + 1];

        let Some(p_close) = xml[abs_p_tag_end..].find("</p>") else {
            break;
        };
        let abs_p_close = abs_p_tag_end + p_close;
        let inner_str = &xml[abs_p_tag_end + 1..abs_p_close];
        pos = abs_p_close + 4;

        let line_begin = parse_xml_attr(p_tag_str, "begin").and_then(|s| parse_ttml_time(&s));
        let line_end = parse_xml_attr(p_tag_str, "end").and_then(|s| parse_ttml_time(&s));
        let agent = parse_xml_attr(p_tag_str, "agent");
        let (full_text, words) = parse_ttml_spans(inner_str, line_begin, line_end);

        if !full_text.is_empty() || line_begin.is_some() {
            let reading = parse_xml_attr(p_tag_str, "itunes:key")
                .and_then(|k| readings.iter().find(|(key, ..)| *key == k))
                .filter(|(_, text, _)| *text != full_text);
            lines.push(LyricLine {
                time_ms: line_begin,
                end_time_ms: line_end,
                text: full_text,
                words,
                romanized: reading.map(|(_, text, _)| text.clone()),
                romanized_words: reading.and_then(|(.., w)| w.clone()),
                agent,
                ..Default::default()
            });
        }
    }
    lines.sort_by_key(|l| l.time_ms);
    lines
}

fn parse_ttml_spans(
    inner_str: &str,
    line_begin: Option<u64>,
    line_end: Option<u64>,
) -> (String, Option<Vec<LyricWord>>) {
    let mut words: Vec<LyricWord> = Vec::new();
    let mut span_pos = 0;
    let mut plain_text_buf = String::new();
    let mut in_bg = false;
    let mut prefix = String::new();

    while let Some(s_start) = inner_str[span_pos..].find("<span") {
        let abs_s_start = span_pos + s_start;
        let Some(s_tag_end) = inner_str[abs_s_start..].find('>') else {
            break;
        };
        let abs_s_tag_end = abs_s_start + s_tag_end;
        let s_tag_str = &inner_str[abs_s_start..abs_s_tag_end + 1];

        let between = &inner_str[span_pos..abs_s_start];
        if between.contains("</span>") {
            in_bg = false;
        }
        let before = strip_xml_tags(between);
        if !before.is_empty() {
            plain_text_buf.push_str(&before);
            match words.last_mut() {
                Some(last_w) if !in_bg || last_w.bg => last_w.text.push_str(&before),
                _ => prefix.push_str(&before),
            }
        }

        let Some(s_close) = inner_str[abs_s_tag_end..].find("</span>") else {
            break;
        };
        let abs_s_close = abs_s_tag_end + s_close;
        let content = &inner_str[abs_s_tag_end + 1..abs_s_close];
        let bg = in_bg || parse_xml_attr(s_tag_str, "role").as_deref() == Some("x-bg");
        if bg && !in_bg && content.contains("<span") {
            in_bg = true;
            span_pos = abs_s_tag_end + 1;
            continue;
        }
        let w_text = strip_xml_tags(content);
        let w_begin = parse_xml_attr(s_tag_str, "begin")
            .and_then(|s| parse_ttml_time(&s))
            .or(line_begin);
        let w_end = parse_xml_attr(s_tag_str, "end")
            .and_then(|s| parse_ttml_time(&s))
            .or(line_end);

        if let (Some(b), Some(e)) = (w_begin, w_end) {
            if !w_text.is_empty() {
                let text = std::mem::take(&mut prefix).trim_start().to_owned() + &w_text;
                words.push(LyricWord {
                    text,
                    start_ms: b,
                    end_ms: e.max(b),
                    bg,
                });
            }
        }
        plain_text_buf.push_str(&w_text);
        span_pos = abs_s_close + 7;
    }

    if span_pos < inner_str.len() {
        let rest = strip_xml_tags(&inner_str[span_pos..]);
        plain_text_buf.push_str(&rest);
        if let Some(last_w) = words.last_mut() {
            last_w.text.push_str(rest.trim_end());
        }
    }

    (plain_text_buf.trim().to_owned(), (!words.is_empty()).then_some(words))
}

fn ttml_transliterations(xml: &str) -> Vec<(String, String, Option<Vec<LyricWord>>)> {
    let Some(start) = xml
        .find("<transliteration ")
        .or_else(|| xml.find("<transliteration>"))
    else {
        return Vec::new();
    };
    let block = &xml[start..];
    let block = &block[..block.find("</transliteration>").unwrap_or(block.len())];
    let mut out = Vec::new();
    let mut pos = 0;
    while let Some(t) = block[pos..].find("<text ") {
        let tag_start = pos + t;
        let Some(tag_len) = block[tag_start..].find('>') else {
            break;
        };
        let tag_end = tag_start + tag_len;
        let Some(close) = block[tag_end..].find("</text>") else {
            break;
        };
        let inner = &block[tag_end + 1..tag_end + close];
        pos = tag_end + close;
        if let Some(key) = parse_xml_attr(&block[tag_start..=tag_end], "for") {
            let (text, words) = parse_ttml_spans(inner, None, None);
            if !text.is_empty() {
                out.push((key, text, words));
            }
        }
    }
    out
}

fn parse_elrc(lrc: &str) -> Vec<LyricLine> {
    const LAST_WORD_MAX_MS: u64 = 3000;
    let mut lines: Vec<LyricLine> = parse_lrc(lrc)
        .into_iter()
        .map(|l| LyricLine::simple(Some(l.time_ms), l.text))
        .collect();

    for line in &mut lines {
        let Some(start) = line.time_ms.filter(|_| line.text.contains('<')) else {
            continue;
        };
        let mut runs: Vec<(u64, String)> = vec![(start, String::new())];
        let mut rest = line.text.as_str();
        while let Some(open) = rest.find('<') {
            if let Some(last) = runs.last_mut() {
                last.1.push_str(&rest[..open]);
            }
            let after = &rest[open + 1..];
            let tag = after
                .find('>')
                .and_then(|end| Some((end, parse_lrc_time(&after[..end])?)));
            match tag {
                Some((end, ms)) => {
                    runs.push((ms, String::new()));
                    rest = &after[end + 1..];
                }
                None => {
                    if let Some(last) = runs.last_mut() {
                        last.1.push('<');
                    }
                    rest = after;
                }
            }
        }
        if let Some(last) = runs.last_mut() {
            last.1.push_str(rest);
        }
        if runs.len() == 1 {
            continue;
        }
        let words: Vec<LyricWord> = runs
            .iter()
            .enumerate()
            .filter(|(_, (_, text))| !text.is_empty())
            .map(|(i, (ms, text))| LyricWord {
                text: text.clone(),
                start_ms: *ms,
                end_ms: runs.get(i + 1).map_or(u64::MAX, |r| r.0),
                bg: false,
            })
            .collect();
        line.text = words
            .iter()
            .map(|w| w.text.as_str())
            .collect::<String>()
            .trim()
            .to_owned();
        line.words = (!words.is_empty()).then_some(words);
    }

    for i in 0..lines.len() {
        let next = lines.get(i + 1).and_then(|l| l.time_ms).unwrap_or(u64::MAX);
        if let Some(last_word) = lines[i].words.as_mut().and_then(|w| w.last_mut()) {
            if last_word.end_ms == u64::MAX {
                last_word.end_ms = next
                    .min(last_word.start_ms + LAST_WORD_MAX_MS)
                    .max(last_word.start_ms);
            }
        }
    }
    lines
}

fn parse_time_val(v: &Value) -> Option<u64> {
    match v {
        Value::Number(n) => n.as_u64().or_else(|| n.as_f64().map(|f| f.max(0.0).round() as u64)),
        Value::String(s) => s
            .trim()
            .parse::<u64>()
            .ok()
            .or_else(|| parse_ttml_time(s))
            .or_else(|| parse_lrc_time(s)),
        _ => None,
    }
}

fn parse_lrc_time(s: &str) -> Option<u64> {
    let (mins_str, sec_part) = s.trim().split_once(':')?;
    let mins: u64 = mins_str.trim().parse().ok()?;
    let (secs_str, frac_str) = match sec_part.split_once('.') {
        Some((sec, frac)) => (sec, frac),
        None => (sec_part, "0"),
    };
    let secs: u64 = secs_str.trim().parse().ok()?;
    let frac = frac_str.trim();
    let ms: u64 = match frac.len() {
        0 => 0,
        1 => frac.parse::<u64>().ok()? * 100,
        2 => frac.parse::<u64>().ok()? * 10,
        _ => frac[..3].parse::<u64>().ok()?,
    };
    Some(mins * 60_000 + secs * 1_000 + ms)
}

fn parse_ttml_time(s: &str) -> Option<u64> {
    let s = s.trim();
    if let Some(rest) = s.strip_suffix("ms") {
        return rest.trim().parse::<f64>().ok().map(|v| v.max(0.0).round() as u64);
    }
    if let Some(rest) = s.strip_suffix('s') {
        return rest.trim().parse::<f64>().ok().map(|v| (v * 1000.0).max(0.0).round() as u64);
    }
    let parts: Vec<&str> = s.split(':').collect();
    match parts.as_slice() {
        [secs] => secs.parse::<f64>().ok().map(|v| (v * 1000.0).max(0.0).round() as u64),
        [mins, secs] => {
            let m = mins.parse::<f64>().ok()?;
            let sc = secs.parse::<f64>().ok()?;
            Some(((m * 60.0 + sc) * 1000.0).max(0.0).round() as u64)
        }
        [hrs, mins, secs] => {
            let h = hrs.parse::<f64>().ok()?;
            let m = mins.parse::<f64>().ok()?;
            let sc = secs.parse::<f64>().ok()?;
            Some(((h * 3600.0 + m * 60.0 + sc) * 1000.0).max(0.0).round() as u64)
        }
        _ => None,
    }
}

fn parse_xml_attr(tag: &str, name: &str) -> Option<String> {
    let needle = format!("{name}=\"");
    let start = tag.find(&needle)? + needle.len();
    let end = tag[start..].find('"')?;
    Some(decode_xml_entities(&tag[start..start + end]))
}

fn strip_xml_tags(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut in_tag = false;
    for ch in input.chars() {
        match ch {
            '<' => in_tag = true,
            '>' => in_tag = false,
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    decode_xml_entities(&out)
}

fn decode_xml_entities(input: &str) -> String {
    input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_ttml_with_words_bg_and_transliteration() {
        let xml = r#"
<tt>
  <head>
    <transliteration>
      <text for="L1"><span begin="00:01.000" end="00:01.500">Yume</span> <span begin="00:01.500" end="00:02.000">no</span></text>
    </transliteration>
  </head>
  <body>
    <p begin="00:01.000" end="00:03.000" itunes:key="L1">
      <span begin="00:01.000" end="00:01.500">夢</span> <span begin="00:01.500" end="00:02.000">の</span>
      <span ttm:role="x-bg">(<span begin="00:02.100" end="00:02.800">oh</span>)</span>
    </p>
  </body>
</tt>"#;
        let lyrics = lyrics_from_content("betterlyrics", "Better Lyrics", xml).unwrap();
        assert!(lyrics.synced);
        assert!(word_timed(&lyrics));
        assert!(settles(&lyrics, true));
        assert_eq!(lyrics.lines.len(), 1);
        let words = lyrics.lines[0].words.as_ref().unwrap();
        assert_eq!(words.len(), 3);
        assert_eq!(words[0].start_ms, 1000);
        assert_eq!(words[2].bg, true);
        assert_eq!(lyrics.lines[0].romanized.as_deref(), Some("Yume no"));
    }

    #[test]
    fn parses_elrc_word_timings() {
        let elrc = "[00:10.00]<00:10.00>Hello <00:10.50>world\n[00:12.00]Next line\n";
        let lyrics = lyrics_from_content("simpmusic", "SimpMusic", elrc).unwrap();
        assert!(lyrics.synced);
        assert!(word_timed(&lyrics));
        let words = lyrics.lines[0].words.as_ref().unwrap();
        assert_eq!(words.len(), 2);
        assert_eq!(words[0].start_ms, 10_000);
        assert_eq!(words[0].end_ms, 10_500);
        assert_eq!(words[1].start_ms, 10_500);
        assert_eq!(words[1].end_ms, 12_000);
        assert!(lyrics.lines[1].words.is_none());
    }

    #[test]
    fn parses_kpoe_syllabus_json() {
        let json = r#"{
            "lyrics": [
                {
                    "time": 1000,
                    "duration": 1500,
                    "text": "Hold on",
                    "syllabus": [
                        { "text": "Hold ", "time": 1000, "duration": 600 },
                        { "text": "on", "time": 1600, "duration": 900 }
                    ]
                }
            ]
        }"#;
        let lyrics = lyrics_from_content("youlyplus", "YouLyPlus", json).unwrap();
        assert!(lyrics.synced);
        assert!(word_timed(&lyrics));
        let words = lyrics.lines[0].words.as_ref().unwrap();
        assert_eq!(words.len(), 2);
        assert_eq!(words[0].end_ms, 1600);
        assert_eq!(words[1].end_ms, 2500);
    }

    #[test]
    fn settles_prefers_words_over_synced() {
        let synced_only = lyrics_from_content("lrclib", "LRCLIB", "[00:01.00] Line").unwrap();
        assert!(synced_only.synced);
        assert!(!word_timed(&synced_only));
        assert!(!settles(&synced_only, true));
        assert!(settles(&synced_only, false));
    }

    #[test]
    fn resolve_order_respects_user_setting() {
        let ordered = resolve_order(Some("lrclib,-netease,simpmusic"));
        assert_eq!(ordered[0].id, "lrclib");
        assert!(ordered[0].on);
        assert_eq!(ordered[1].id, "netease");
        assert!(!ordered[1].on);
        assert_eq!(ordered[2].id, "simpmusic");
        assert!(ordered[2].on);
    }
}