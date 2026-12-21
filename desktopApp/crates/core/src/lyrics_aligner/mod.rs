//! Standalone lyrics forced-alignment engine (3 tiers, isolated from Karaoke):
//! - `light`    : Silero VAD ONNX (~1.8 MB) — fast vocal-activity CDF alignment
//! - `balanced` : MMS-FA INT8 ONNX (~315 MB) — direct multilingual CTC forced alignment
//! - `best`     : UVR vocal stem (~29.7 MB) + MMS-FA INT8 (~315 MB) — highest precision
//!
//! All models live in `<data_dir>/models/lyrics_aligner/`, independent from Karaoke.

pub mod ctc;
pub mod mms;
pub mod runner;

use std::path::{Path, PathBuf};

use futures_util::StreamExt;
use serde::{Deserialize, Serialize};
use tokio::io::AsyncWriteExt;

pub use ctc::{align_ctc, AlignedWord, TokenizedWord};
pub use mms::{
    AlignerTier, ALIGNER_DIR, MMS_BLANK_ID, MMS_FA_ASSET, MMS_FA_FP32_ASSET, MMS_FRAME_MS,
    MMS_SAMPLE_RATE, SILERO_VAD_ASSET, VOCAL_STEM_ASSET, VOCAL_STEM_HQ_ASSET, WAV2VEC2_BASE_ASSET,
};
pub use runner::{
    align_lyrics_for_tier, align_lyrics_with_mms, align_lyrics_with_silero, already_word_synced,
    decode_audio_to_16k_mono,
};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AlignerStatus {
    pub tier: String,
    pub model_ready: bool,
    pub ready: bool,
    pub installed: bool,
    pub downloading: bool,
    pub silero_ready: bool,
    pub vocal_stem_ready: bool,
    pub mms_ready: bool,
    pub installed_tiers: Vec<String>,
    pub model_dir: String,
    pub total_bytes: u64,
}

pub fn aligner_dir(data_dir: &Path) -> PathBuf {
    data_dir.join(ALIGNER_DIR)
}

pub fn silero_model_path(data_dir: &Path) -> PathBuf {
    aligner_dir(data_dir).join(SILERO_VAD_ASSET.file_name)
}

pub fn vocal_stem_path(data_dir: &Path) -> PathBuf {
    aligner_dir(data_dir).join(VOCAL_STEM_ASSET.file_name)
}

pub fn wav2vec2_model_path(data_dir: &Path) -> PathBuf {
    aligner_dir(data_dir).join(WAV2VEC2_BASE_ASSET.file_name)
}

pub fn mms_fp32_model_path(data_dir: &Path) -> PathBuf {
    aligner_dir(data_dir).join(MMS_FA_FP32_ASSET.file_name)
}

pub fn mms_model_path(data_dir: &Path) -> PathBuf {
    aligner_dir(data_dir).join(MMS_FA_ASSET.file_name)
}

fn file_present(path: &Path) -> bool {
    std::fs::metadata(path).map(|m| m.is_file() && m.len() > 1024).unwrap_or(false)
}

pub fn tier_ready(data_dir: &Path, tier: AlignerTier) -> bool {
    let dir = aligner_dir(data_dir);
    tier.assets().iter().all(|a| file_present(&dir.join(a.file_name)))
}

pub fn status(data_dir: &Path, downloading: bool, tier: AlignerTier) -> AlignerStatus {
    let silero = file_present(&silero_model_path(data_dir));
    let vs = file_present(&vocal_stem_path(data_dir));
    let mms = file_present(&mms_model_path(data_dir));
    let ready = tier_ready(data_dir, tier);
    let installed_tiers: Vec<String> = AlignerTier::ALL
        .iter()
        .copied()
        .filter(|&t| tier_ready(data_dir, t))
        .map(|t| t.key().to_owned())
        .collect();
    let total_bytes = [
        silero_model_path(data_dir),
        wav2vec2_model_path(data_dir),
        vocal_stem_path(data_dir),
        aligner_dir(data_dir).join(VOCAL_STEM_HQ_ASSET.file_name),
        mms_model_path(data_dir),
        mms_fp32_model_path(data_dir),
    ]
    .iter()
    .filter_map(|p| std::fs::metadata(p).ok().map(|m| m.len()))
    .sum();
    AlignerStatus {
        tier: tier.key().to_owned(),
        model_ready: ready,
        ready,
        installed: ready,
        downloading,
        silero_ready: silero,
        vocal_stem_ready: vs,
        mms_ready: mms,
        installed_tiers,
        model_dir: aligner_dir(data_dir).to_string_lossy().into_owned(),
        total_bytes,
    }
}

pub fn delete_models(data_dir: &Path) -> Result<(), String> {
    let dir = aligner_dir(data_dir);
    if dir.exists() {
        std::fs::remove_dir_all(&dir).map_err(|e| e.to_string())?;
    }
    Ok(())
}

/// Download the assets required for `tier`, reporting overall progress in `0.0..=1.0`.
pub async fn download_models<F>(
    data_dir: &Path,
    tier: AlignerTier,
    mut on_progress: F,
) -> Result<bool, String>
where
    F: FnMut(f64) + Send,
{
    let dir = aligner_dir(data_dir);
    tokio::fs::create_dir_all(&dir)
        .await
        .map_err(|e| e.to_string())?;

    let assets = tier.assets();
    let total_expected: u64 = tier.approx_bytes().max(1);
    let mut done_before: u64 = 0;

    let client = reqwest::Client::builder()
        .user_agent("ChorusDesktop/0.1 (lyrics-aligner)")
        .build()
        .map_err(|e| e.to_string())?;

    for asset in assets {
        let dest = dir.join(asset.file_name);
        if file_present(&dest) {
            done_before += std::fs::metadata(&dest).map(|m| m.len()).unwrap_or(asset.approx_bytes);
            on_progress((done_before as f64 / total_expected as f64).min(1.0));
            continue;
        }
        let tmp = dir.join(format!("{}.part", asset.file_name));
        let resp = client
            .get(asset.url)
            .send()
            .await
            .map_err(|e| format!("{}: {e}", asset.id))?;
        if !resp.status().is_success() {
            return Err(format!("{} download HTTP {}", asset.id, resp.status()));
        }
        let content_len = resp.content_length().unwrap_or(asset.approx_bytes);
        let mut file = tokio::fs::File::create(&tmp)
            .await
            .map_err(|e| e.to_string())?;
        let mut stream = resp.bytes_stream();
        let mut received: u64 = 0;
        while let Some(chunk) = stream.next().await {
            let bytes = chunk.map_err(|e| e.to_string())?;
            file.write_all(&bytes).await.map_err(|e| e.to_string())?;
            received += bytes.len() as u64;
            let denom = total_expected.max(done_before + content_len).max(1);
            on_progress(((done_before + received) as f64 / denom as f64).min(0.99));
        }
        file.flush().await.map_err(|e| e.to_string())?;
        drop(file);
        tokio::fs::rename(&tmp, &dest)
            .await
            .map_err(|e| e.to_string())?;
        done_before += received;
    }

    on_progress(1.0);
    Ok(true)
}
