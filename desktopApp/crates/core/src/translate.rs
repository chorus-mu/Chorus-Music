use futures_util::stream::{self, StreamExt};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};

const ENDPOINT: &str = "https://translate.googleapis.com/translate_a/single";
const MAX_BATCH_CHARS: usize = 3_500;
const MAX_PARALLEL: usize = 2;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TranslationResult {
    pub lines: Vec<Option<String>>,
    pub source_lang: String,
    pub same_language: bool,
}

fn cache_key(lines: &[String], target_lang: &str) -> String {
    let mut hasher = Sha256::new();
    hasher.update(format!("translate:{target_lang}:v1").as_bytes());
    for line in lines {
        hasher.update(b"\0");
        hasher.update(line.as_bytes());
    }
    let digest = hasher.finalize();
    let mut hex = String::with_capacity(digest.len() * 2);
    for b in digest {
        use std::fmt::Write;
        let _ = write!(&mut hex, "{b:02x}");
    }
    hex
}

fn canonical_base_lang(tag: &str) -> String {
    let lower = tag.trim().to_ascii_lowercase().replace('_', "-");
    if lower.starts_with("zh-hant") || lower == "zh-tw" || lower == "zh-hk" {
        return "zh-tw".to_owned();
    }
    if lower.starts_with("zh") {
        return "zh-cn".to_owned();
    }
    let base = lower.split('-').next().unwrap_or("");
    match base {
        "iw" => "he".to_owned(),
        "in" => "id".to_owned(),
        other => other.to_owned(),
    }
}

pub fn is_same_language(source_lang: &str, target_lang: &str) -> bool {
    let src = canonical_base_lang(source_lang);
    let dst = canonical_base_lang(target_lang);
    !src.is_empty() && src == dst
}

fn map_google_target(locale: &str) -> String {
    let norm = locale.trim().replace('_', "-");
    if norm.eq_ignore_ascii_case("zh-Hans") || norm.eq_ignore_ascii_case("zh-CN") {
        "zh-CN".to_owned()
    } else if norm.eq_ignore_ascii_case("zh-Hant") || norm.eq_ignore_ascii_case("zh-TW") {
        "zh-TW".to_owned()
    } else {
        norm.split('-').next().unwrap_or("en").to_owned()
    }
}

fn marker(idx: usize) -> String {
    format!("\u{E000}{idx:04}\u{E001}")
}

fn build_batches(slots: &[(usize, &str)]) -> Vec<(Vec<usize>, String)> {
    let mut batches = Vec::new();
    let mut cur_indices = Vec::new();
    let mut cur_payload = String::new();

    for &(idx, text) in slots {
        let entry = if cur_indices.is_empty() {
            text.to_owned()
        } else {
            format!("\n{}\n{}", marker(cur_indices.len()), text)
        };
        if !cur_indices.is_empty() && cur_payload.len() + entry.len() > MAX_BATCH_CHARS {
            batches.push((std::mem::take(&mut cur_indices), std::mem::take(&mut cur_payload)));
            cur_indices.push(idx);
            cur_payload.push_str(text);
        } else {
            cur_indices.push(idx);
            cur_payload.push_str(&entry);
        }
    }
    if !cur_indices.is_empty() {
        batches.push((cur_indices, cur_payload));
    }
    batches
}

async fn request_google_batch(
    payload: String,
    target_lang: String,
    expected_len: usize,
) -> Result<(Vec<String>, String), String> {
    let client = crate::http::client();
    let resp = client
        .post(ENDPOINT)
        .header("User-Agent", "Mozilla/5.0")
        .form(&[
            ("client", "dict-chrome-ex"),
            ("sl", "auto"),
            ("tl", target_lang.as_str()),
            ("dt", "t"),
            ("q", payload.as_str()),
        ])
        .send()
        .await
        .map_err(|e| format!("translate request failed: {e}"))?;

    if !resp.status().is_success() {
        return Err(format!("translate HTTP {}", resp.status()));
    }
    let root: serde_json::Value = resp
        .json()
        .await
        .map_err(|e| format!("translate JSON decode failed: {e}"))?;

    let mut joined = String::new();
    if let Some(segs) = root.get(0).and_then(|v| v.as_array()) {
        for seg in segs {
            if let Some(piece) = seg.get(0).and_then(|v| v.as_str()) {
                joined.push_str(piece);
            }
        }
    }
    let source_lang = root
        .get(2)
        .and_then(|v| v.as_str())
        .unwrap_or("")
        .to_owned();

    // Split on `\uE000...\uE001` (or fallback `\uE000...\uE000`) markers.
    let mut parts = Vec::with_capacity(expected_len);
    let mut cur = String::new();
    let mut chars = joined.chars().peekable();
    while let Some(ch) = chars.next() {
        if ch == '\u{E000}' {
            while let Some(&next) = chars.peek() {
                chars.next();
                if next == '\u{E001}' || next == '\u{E000}' {
                    break;
                }
            }
            parts.push(cur.trim().to_owned());
            cur.clear();
        } else {
            cur.push(ch);
        }
    }
    parts.push(cur.trim().to_owned());
    while parts.len() < expected_len {
        parts.push(String::new());
    }
    parts.truncate(expected_len);
    Ok((parts, source_lang))
}

pub async fn translate_lines(
    db: &crate::db::Db,
    lines: Vec<String>,
    target_locale: String,
) -> Result<TranslationResult, String> {
    let target = map_google_target(&target_locale);
    let key = cache_key(&lines, &target);

    if let Some((source_lang, cached_lines)) = db.get_translation_cache(&key) {
        if cached_lines.len() == lines.len() {
            let same = is_same_language(&source_lang, &target);
            return Ok(TranslationResult {
                lines: cached_lines,
                source_lang,
                same_language: same,
            });
        }
    }

    let non_empty: Vec<(usize, &str)> = lines
        .iter()
        .enumerate()
        .filter_map(|(i, s)| {
            let trimmed = s.trim();
            (!trimmed.is_empty()).then_some((i, trimmed))
        })
        .collect();

    if non_empty.is_empty() {
        return Ok(TranslationResult {
            lines: vec![None; lines.len()],
            source_lang: String::new(),
            same_language: false,
        });
    }

    let batches = build_batches(&non_empty);
    type BatchResult = (Vec<usize>, usize, Result<(Vec<String>, String), String>);
    let results: Vec<BatchResult> =
        stream::iter(batches.into_iter().map(|(indices, payload)| {
            let tl = target.clone();
            let weight = payload.len();
            let count = indices.len();
            async move {
                let res = request_google_batch(payload, tl, count).await;
                (indices, weight, res)
            }
        }))
        .buffer_unordered(MAX_PARALLEL)
        .collect()
        .await;

    let mut out: Vec<Option<String>> = vec![None; lines.len()];
    let mut lang_weights: std::collections::HashMap<String, usize> =
        std::collections::HashMap::new();

    for (indices, weight, res) in results {
        let (translated, src_lang) = res?;
        if !src_lang.is_empty() {
            *lang_weights.entry(src_lang).or_default() += weight;
        }
        for (slot_idx, text) in indices.into_iter().zip(translated) {
            let orig = lines[slot_idx].trim();
            if !text.is_empty() && text != orig {
                out[slot_idx] = Some(text);
            }
        }
    }

    let source_lang = lang_weights
        .into_iter()
        .max_by_key(|(_, w)| *w)
        .map(|(l, _)| l)
        .unwrap_or_default();
    let same_language = is_same_language(&source_lang, &target);

    db.set_translation_cache(&key, &source_lang, &out);

    Ok(TranslationResult {
        lines: out,
        source_lang,
        same_language,
    })
}
