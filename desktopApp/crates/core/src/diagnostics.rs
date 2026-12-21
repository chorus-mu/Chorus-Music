//! Redacted diagnostics report generator (zero Tauri dependencies).

use std::fmt::Write as _;
use std::path::Path;
use std::sync::LazyLock;

use regex::Regex;

use crate::db::Db;

const MAX_CHARS: usize = 60_000;
const FRESH_LOG_BYTES: u64 = 4096;

const ENV_KEYS: &[&str] = &[
    "RUST_LOG",
    "CHORUS_MPV_LOG",
    "CHORUS_PROXY",
    "CHORUS_DISABLED_CLIENTS",
    "WEBKIT_DISABLE_DMABUF_RENDERER",
    "WEBKIT_DMABUF_RENDERER_FORCE_SHM",
    "WEBKIT_USE_SKIA_FOR_COMPOSITION",
    "WEBKIT_FORCE_DMABUF_RENDERER",
    "WEBKIT_SKIA_ENABLE_CPU_RENDERING",
    "__NV_DISABLE_EXPLICIT_SYNC",
    "GDK_BACKEND",
    "CHORUS_GDK_BACKEND",
    "APPIMAGE",
];

const SECRET_ENV_KEYS: &[&str] =
    &["CHORUS_PROXY", "CHORUS_COOKIE", "CHORUS_VISITOR_DATA", "APPIMAGE"];

/// Build a redacted diagnostics report reading logs from `dir`.
pub fn report(dir: &Path, install_kind: &str, crossfade_secs: Option<f64>, db: &Db) -> String {
    let mut out = String::new();
    out.push_str(
        "# Chorus diagnostics. Paste this into your bug report.\n\
         # Cookies, tokens, signed URLs, file paths and IP addresses have been removed.\n\n",
    );
    out.push_str(&redact(&header(install_kind, crossfade_secs, db)));

    let budget = MAX_CHARS.saturating_sub(out.chars().count() + 64);
    let log = redact(&log_text(dir, budget));
    out.push_str("\n--- log ---\n");
    push_tail_chars(&mut out, &log, budget);
    out
}

/// Build the redacted summary header only.
pub fn summary(install_kind: &str, crossfade_secs: Option<f64>, db: &Db) -> String {
    redact(&header(install_kind, crossfade_secs, db))
}

fn header(install_kind: &str, crossfade_secs: Option<f64>, db: &Db) -> String {
    let mut out = String::new();
    let _ = writeln!(
        out,
        "Chorus {} ({} {}, {})",
        env!("CARGO_PKG_VERSION"),
        std::env::consts::OS,
        std::env::consts::ARCH,
        install_kind,
    );

    #[cfg(target_os = "linux")]
    {
        let distro = std::fs::read_to_string("/etc/os-release")
            .ok()
            .and_then(|s| {
                s.lines().find_map(|l| {
                    l.strip_prefix("PRETTY_NAME=").map(|v| v.trim_matches('"').to_string())
                })
            })
            .unwrap_or_else(|| "unknown distro".into());
        let kernel = std::fs::read_to_string("/proc/sys/kernel/osrelease").unwrap_or_default();
        let _ = writeln!(
            out,
            "System: {distro}, kernel {}, {} session on {}",
            kernel.trim(),
            std::env::var("XDG_SESSION_TYPE").unwrap_or_else(|_| "?".into()),
            std::env::var("XDG_CURRENT_DESKTOP").unwrap_or_else(|_| "?".into()),
        );
    }

    let disabled = db.get_setting("disabled_stream_clients").unwrap_or_default();
    let _ = writeln!(
        out,
        "Signed in: {} | Proxy: {} | Quality: {} | Normalize: {} | Crossfade: {} | Music videos: {} | Hide videos: {} | Disabled clients: {}",
        yes_no(db.get_setting("session_cookie").is_some_and(|c| !c.is_empty())),
        yes_no(db.get_setting("proxy").is_some_and(|p| !p.is_empty())),
        db.get_setting("quality").unwrap_or_else(|| "HIGH".into()),
        yes_no(db.get_setting("normalize_volume").as_deref() != Some("false")),
        crossfade_secs.map_or_else(|| "off".into(), |s| format!("{s}s")),
        yes_no(db.get_setting("music_videos").as_deref() == Some("true")),
        yes_no(db.get_setting("hide_videos").as_deref() == Some("true")),
        if disabled.is_empty() { "none".into() } else { disabled },
    );

    let env: Vec<String> = ENV_KEYS
        .iter()
        .filter_map(|k| {
            let raw = std::env::var(k).ok()?;
            Some(if SECRET_ENV_KEYS.contains(k) {
                format!("{k}=set")
            } else {
                format!("{k}={raw}")
            })
        })
        .collect();
    if !env.is_empty() {
        let _ = writeln!(out, "Env: {}", env.join(", "));
    }
    out
}

fn yes_no(b: bool) -> &'static str {
    if b { "yes" } else { "no" }
}

fn log_text(dir: &Path, budget: usize) -> String {
    let current = dir.join("chorus.log");
    let previous = dir.join("chorus.log.1");
    let mut text = String::new();
    if std::fs::metadata(&current).map(|m| m.len()).unwrap_or(0) < FRESH_LOG_BYTES {
        if let Some(t) = tail(&previous, budget / 2) {
            text.push_str("=== previous run (chorus.log.1) ===\n");
            text.push_str(&t);
            text.push_str("\n=== this run (chorus.log) ===\n");
        }
    }
    let left = budget.saturating_sub(text.len());
    text.push_str(&tail(&current, left).unwrap_or_else(|| "(no log file)".into()));
    text
}

fn tail(path: &Path, budget: usize) -> Option<String> {
    let bytes = std::fs::read(path).ok()?;
    let cut = bytes.len().saturating_sub(budget);
    let start = if cut == 0 {
        0
    } else {
        bytes[cut..].iter().position(|b| *b == b'\n').map_or(bytes.len(), |i| cut + i + 1)
    };
    Some(String::from_utf8_lossy(&bytes[start..]).into_owned())
}

fn push_tail_chars(out: &mut String, text: &str, budget: usize) {
    let total = text.chars().count();
    if total <= budget {
        out.push_str(text);
        return;
    }
    out.push_str("(older lines trimmed)\n");
    out.extend(text.chars().skip(total - budget));
}

pub fn redact(text: &str) -> String {
    static SECRET_KV: LazyLock<Regex> = LazyLock::new(|| {
        Regex::new(
            r#"(?im)(^|[^\w:])(cookie|authorization|sapisidhash|sapisid|hsid|ssid|apisid|psid|sid|__secure[a-z0-9_-]*|potoken|po_token|pot|signature|sig|api_sig|session_key|session_token|sk|token|visitor_?data|data_?sync_?id|api_?key)\s*[:=]\s*"?([^\s",;&)]+)"#,
        )
        .unwrap()
    });
    static URL_QUERY: LazyLock<Regex> =
        LazyLock::new(|| Regex::new(r#"(https?://[^\s"'<>]+?)\?[^\s"'<>]*"#).unwrap());
    static LONG_TOKEN: LazyLock<Regex> =
        LazyLock::new(|| Regex::new(r"[A-Za-z0-9_\-]{40,}").unwrap());
    static IPV4: LazyLock<Regex> =
        LazyLock::new(|| Regex::new(r"\b(?:\d{1,3}\.){3}\d{1,3}\b").unwrap());

    let mut text = text.to_string();
    for var in ["HOME", "USERPROFILE"] {
        if let Ok(home) = std::env::var(var) {
            if home.len() > 1 {
                text = text.replace(&home, "~");
            }
        }
    }
    let text = SECRET_KV.replace_all(&text, "${1}${2}=<redacted>");
    let text = URL_QUERY.replace_all(&text, "${1}?<redacted>");
    let text = IPV4.replace_all(&text, |c: &regex::Captures| {
        let ip = &c[0];
        if ip.starts_with("127.") || ip.starts_with("0.") {
            ip.to_string()
        } else {
            "<ip>".to_string()
        }
    });
    LONG_TOKEN.replace_all(&text, "<redacted>").into_owned()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn redaction_strips_what_a_public_issue_must_not_carry() {
        let log = concat!(
            "cookie: SAPISID=aB3dEfGhIjKlMnOpQr; __Secure-3PAPISID=zZ9\n",
            "GET https://rr5---sn-abc.googlevideo.com/videoplayback?pot=AbCdEf&ip=203.0.113.9&sig=xyz\n",
            "visitorData=CgtabcdefghijklmnopqrstuvwxyzABCDEFGHIJ0123456789\n",
            "video_id=dQw4w9WgXcQ proxy at 127.0.0.1:8080\n",
            "INFO app_lib::potoken: session token still valid, skipping the bootstrap\n",
            "INFO mpv: [cplayer] Playing: https://rr5---sn-abc.googlevideo.com/videoplayback?expire=1789575360&sig=AE0s2JYwRgIhAIzeTLdUmzZHPIYZUZW7LL1NlnqZ50b1nk\n",
        );
        let out = redact(log);
        for leaked in [
            "aB3dEfGhIjKlMnOpQr",
            "AbCdEf",
            "203.0.113.9",
            "zZ9",
            "0123456789",
            "AE0s2JYwRgIhAIzeTLdUmzZHPIYZUZW7LL1NlnqZ50b1nk",
        ] {
            assert!(!out.contains(leaked), "{leaked} survived redaction:\n{out}");
        }

        assert!(out.contains("mpv: [cplayer] Playing:"), "{out}");
        assert!(out.contains("dQw4w9WgXcQ"), "{out}");
        assert!(out.contains("127.0.0.1"), "{out}");
        assert!(out.contains("googlevideo.com/videoplayback"), "{out}");
        assert!(out.contains("app_lib::potoken: session token still valid"), "{out}");
    }

    #[test]
    fn redaction_takes_the_username_out_of_an_appimage_path() {
        let saved = std::env::var("HOME").ok();
        std::env::set_var("HOME", "/home/diag-user-7q");
        let out =
            redact("Env: RUST_LOG=info, APPIMAGE=/home/diag-user-7q/Downloads/chorus.AppImage\n");
        match saved {
            Some(home) => std::env::set_var("HOME", home),
            None => std::env::remove_var("HOME"),
        }
        assert!(!out.contains("diag-user-7q"), "username survived redaction:\n{out}");
        assert!(out.contains("Env: RUST_LOG=info, APPIMAGE=~/Downloads/chorus.AppImage"), "{out}");
    }

    #[test]
    fn redaction_leaves_the_header_readable() {
        let header = concat!(
            "Chorus 0.7.3 (linux x86_64, AppImage)\n",
            "System: Fedora Linux 44 (KDE Plasma), kernel 7.1.8-200.fc44.x86_64, wayland session on KDE\n",
            "WebKitGTK: 2.50.6, NVIDIA: yes\n",
            "Signed in: yes | Proxy: no | Quality: HIGH | Normalize: yes | Crossfade: 5s | Music videos: yes | Disabled clients: none\n",
        );
        let out = redact(header);
        for kept in [
            "Chorus 0.7.3",
            "Fedora Linux 44",
            "7.1.8-200.fc44.x86_64",
            "WebKitGTK: 2.50.6",
            "Quality: HIGH",
            "Normalize: yes",
            "Crossfade: 5s",
            "Disabled clients: none",
        ] {
            assert!(out.contains(kept), "{kept} lost to redaction:\n{out}");
        }
    }

    #[test]
    fn appimage_is_never_printed_by_value() {
        assert!(SECRET_ENV_KEYS.contains(&"APPIMAGE"));
    }

    #[test]
    fn tail_keeps_the_end_and_never_splits_a_line() {
        let dir = std::env::temp_dir().join("chorus-diag-test");
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("t.log");
        std::fs::write(&path, "first line\nsecond line\nthird line\n").unwrap();
        let out = tail(&path, 20).unwrap();
        assert!(out.starts_with("second line") || out.starts_with("third line"), "{out}");
        assert!(out.ends_with("third line\n"), "{out}");
        assert_eq!(tail(&path, 10_000).unwrap(), "first line\nsecond line\nthird line\n");
        std::fs::remove_dir_all(&dir).ok();
    }

    #[test]
    fn push_tail_chars_respects_the_budget() {
        let mut out = String::new();
        push_tail_chars(&mut out, "abcdefghij", 4);
        assert!(out.ends_with("ghij"), "{out}");
        let mut out = String::new();
        push_tail_chars(&mut out, "abc", 40);
        assert_eq!(out, "abc");
    }
}
