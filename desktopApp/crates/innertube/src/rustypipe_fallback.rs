use std::panic::AssertUnwindSafe;
use std::sync::OnceLock;

use futures_util::FutureExt;
use rustypipe::client::RustyPipe;
use rustypipe::error::{Error as RpError, ExtractionError, UnavailabilityReason};
use rustypipe::model::AudioStream;

#[derive(Debug, Clone)]
pub struct StreamCandidate {
    pub url: String,
    pub itag: u32,
    pub mime: String,
    pub size: u64,
    pub bitrate: u32,
    pub expires_in_seconds: u32,
    pub loudness_db: Option<f32>,
    pub title: Option<String>,
    pub duration_secs: Option<u32>,
}

#[derive(Debug, thiserror::Error)]
pub enum FallbackError {
    #[error("age-restricted (rustypipe)")]
    AgeRestricted,
    #[error("unavailable: {0}")]
    Unavailable(String),
    #[error("no audio stream in rustypipe result")]
    NoAudio,
    #[error("rustypipe: {0}")]
    RustyPipe(String),
}

impl FallbackError {
    pub fn answered(&self) -> bool {
        match self {
            Self::AgeRestricted | Self::Unavailable(_) | Self::NoAudio => true,
            Self::RustyPipe(_) => false,
        }
    }
}

static RUSTYPIPE: OnceLock<Result<RustyPipe, String>> = OnceLock::new();

fn shared_rustypipe() -> Result<&'static RustyPipe, FallbackError> {
    RUSTYPIPE
        .get_or_init(|| {
            let storage = std::env::temp_dir().join("chorus-rustypipe");
            std::fs::create_dir_all(&storage).ok();
            RustyPipe::builder().storage_dir(storage).build().map_err(|e| e.to_string())
        })
        .as_ref()
        .map_err(|e| FallbackError::RustyPipe(e.clone()))
}

pub async fn resolve(video_id: &str, prefer_high: bool) -> Result<StreamCandidate, FallbackError> {
    let mut all = resolve_candidates(video_id, prefer_high).await?;
    all.pop().ok_or(FallbackError::NoAudio)
}

pub async fn resolve_candidates(video_id: &str, prefer_high: bool) -> Result<Vec<StreamCandidate>, FallbackError> {
    let rp = shared_rustypipe()?;
    let clients = [
        rustypipe::client::ClientType::Desktop,
        rustypipe::client::ClientType::Tv,
        rustypipe::client::ClientType::Mobile,
        rustypipe::client::ClientType::Ios,
    ];
    let mut out = Vec::new();
    let mut last_err = FallbackError::NoAudio;
    for client in clients {
        let res = AssertUnwindSafe(rp.query().player_from_clients(video_id, &[client]))
            .catch_unwind()
            .await
            .map_err(|p| {
                let msg = p.downcast_ref::<String>().map(String::as_str);
                let msg = msg.or_else(|| p.downcast_ref::<&str>().copied()).unwrap_or("");
                FallbackError::RustyPipe(format!("panicked: {msg}"))
            });
        match res {
            Ok(Ok(player)) => {
                if let Some(best) = pick_audio(&player.audio_streams, prefer_high) {
                    if !out.iter().any(|c: &StreamCandidate| c.url == best.url) {
                        out.push(StreamCandidate {
                            url: best.url.clone(),
                            itag: best.itag,
                            mime: best.mime.clone(),
                            size: best.size,
                            bitrate: best.bitrate,
                            expires_in_seconds: player.expires_in_seconds,
                            loudness_db: best.loudness_db,
                            title: player.details.name.clone(),
                            duration_secs: Some(player.details.duration),
                        });
                    }
                }
            }
            Ok(Err(err)) => {
                last_err = map_err(err);
            }
            Err(err) => {
                last_err = err;
            }
        }
    }
    if out.is_empty() {
        Err(last_err)
    } else {
        Ok(out)
    }
}

fn pick_audio(streams: &[AudioStream], prefer_high: bool) -> Option<&AudioStream> {
    fn codec_score(mime: &str) -> u8 {
        if mime.contains("opus") {
            2
        } else if mime.contains("mp4a") {
            1
        } else {
            0
        }
    }
    let original: Vec<&AudioStream> =
        streams.iter().filter(|s| s.track.as_ref().is_none_or(|t| t.is_default)).collect();
    let streams = if original.is_empty() { streams.iter().collect() } else { original };
    if prefer_high {
        streams.into_iter().max_by(|a, b| {
            codec_score(&a.mime).cmp(&codec_score(&b.mime)).then(a.bitrate.cmp(&b.bitrate))
        })
    } else {
        let capped: Vec<&AudioStream> =
            streams.iter().copied().filter(|s| s.bitrate <= 128_000).collect();
        if capped.is_empty() {
            streams.into_iter().min_by_key(|s| s.bitrate)
        } else {
            capped.into_iter().max_by_key(|s| s.bitrate)
        }
    }
}

fn map_err(e: RpError) -> FallbackError {
    match e {
        RpError::Extraction(ExtractionError::Unavailable { reason, msg }) => match reason {
            UnavailabilityReason::AgeRestricted => FallbackError::AgeRestricted,
            _ => FallbackError::Unavailable(msg),
        },
        other => FallbackError::RustyPipe(other.to_string()),
    }
}

#[cfg(test)]
mod tests {
    use super::FallbackError;

    #[test]
    fn only_a_verdict_counts_as_an_answer() {
        assert!(FallbackError::AgeRestricted.answered());
        assert!(FallbackError::Unavailable("gone".into()).answered());
        assert!(FallbackError::NoAudio.answered());
        assert!(
            !FallbackError::RustyPipe("connection refused".into()).answered(),
            "a transport failure must still read as an outage"
        );
    }
}
