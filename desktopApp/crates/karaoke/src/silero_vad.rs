//! On-device Silero VAD ONNX vocal-activity & forced-alignment engine.
//!
//! Direct Rust port of Android's `NeuralVocalAligner.kt`:
//! - Uses the shared `karaoke::runtime::RuntimeReady` ONNX Runtime (no extra linkage).
//! - Scores 32 ms (512-sample @ 16 kHz) mono frames into neural vocal probabilities.
//! - Builds the cumulative vocal-activity density (CDF) across each lyric line
//!   (active >= 0.35 carries full weight; silent frames get a 0.04 floor) and warps
//!   word/syllable timestamps smoothly onto actual sung vocal energy.

use crate::runtime::RuntimeReady;
use serde::{Deserialize, Serialize};
use std::path::Path;

pub const SAMPLE_RATE: usize = 16_000;
pub const WINDOW_SAMPLES: usize = 512; // 32 ms @ 16 kHz
pub const FRAME_MS: f32 = 32.0;
pub const STATE_LEN: usize = 2 * 1 * 128;

const ACTIVE_THRESHOLD: f32 = 0.35;
const SILENT_FLOOR: f32 = 0.04;

pub const MODEL_DIR: &str = "models/lyrics_aligner";
pub const MODEL_FILE: &str = "silero_vad.onnx";
pub const MODEL_URL: &str =
    "https://github.com/snakers4/silero-vad/raw/master/src/silero_vad/data/silero_vad.onnx";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AlignWord {
    pub text: String,
    pub start_ms: f64,
    pub end_ms: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AlignLine {
    pub text: String,
    pub time_ms: Option<f64>,
    pub end_time_ms: Option<f64>,
    pub words: Option<Vec<AlignWord>>,
}

pub struct SileroVad {
    session: ort::session::Session,
    state: Vec<f32>,
}

impl SileroVad {
    /// Load `silero_vad.onnx` using the already-initialized ONNX Runtime.
    pub fn load(model_path: &Path, _rt: RuntimeReady) -> anyhow::Result<Self> {
        let session = ort::session::Session::builder()
            .map_err(|e| anyhow::anyhow!(e.to_string()))?
            .with_intra_threads(1)
            .map_err(|e| anyhow::anyhow!(e.to_string()))?
            .commit_from_file(model_path)
            .map_err(|e| anyhow::anyhow!(e.to_string()))?;
        Ok(Self { session, state: vec![0.0f32; STATE_LEN] })
    }

    /// Reset LSTM/hidden state between tracks or offline scoring runs.
    pub fn reset_state(&mut self) {
        self.state.fill(0.0);
    }

    /// Score a single 512-sample (32 ms @ 16 kHz) frame and advance hidden state.
    pub fn step_frame(&mut self, frame: &[f32]) -> anyhow::Result<f32> {
        let mut padded = [0.0f32; WINDOW_SAMPLES];
        let copy_len = frame.len().min(WINDOW_SAMPLES);
        padded[..copy_len].copy_from_slice(&frame[..copy_len]);

        let input_tensor = ort::value::Tensor::from_array((vec![1usize, WINDOW_SAMPLES], padded.to_vec()))
            .map_err(|e| anyhow::anyhow!(e.to_string()))?;
        let sr_tensor = ort::value::Tensor::from_array((vec![1usize], vec![SAMPLE_RATE as i64]))
            .map_err(|e| anyhow::anyhow!(e.to_string()))?;
        let state_tensor = ort::value::Tensor::from_array((vec![2usize, 1, 128], self.state.clone()))
            .map_err(|e| anyhow::anyhow!(e.to_string()))?;

        let outputs = self
            .session
            .run(ort::inputs! {
                "input" => input_tensor,
                "sr" => sr_tensor,
                "state" => state_tensor,
            })
            .map_err(|e| anyhow::anyhow!(e.to_string()))?;

        let (_, prob_data) = outputs[0]
            .try_extract_tensor::<f32>()
            .map_err(|e| anyhow::anyhow!(e.to_string()))?;
        let prob = prob_data.first().copied().unwrap_or(0.0);

        let (_, next_state) = outputs[1]
            .try_extract_tensor::<f32>()
            .map_err(|e| anyhow::anyhow!(e.to_string()))?;
        if next_state.len() == STATE_LEN {
            self.state.copy_from_slice(next_state);
        }

        Ok(prob)
    }

    /// Score a 16 kHz mono float buffer (`[-1, 1]`) into per-32ms vocal probabilities.
    pub fn score_frames_16k(&mut self, mono16k: &[f32]) -> anyhow::Result<Vec<f32>> {
        self.reset_state();
        let num_frames = mono16k.len() / WINDOW_SAMPLES;
        if num_frames == 0 {
            return Ok(Vec::new());
        }
        let mut probs = Vec::with_capacity(num_frames);
        for f in 0..num_frames {
            let start = f * WINDOW_SAMPLES;
            let prob = self.step_frame(&mono16k[start..start + WINDOW_SAMPLES])?;
            probs.push(prob);
        }
        Ok(probs)
    }
}

/// Exact Android `NeuralVocalAligner.alignFileLines` CDF density alignment.
pub fn align_lines_with_probs(lines: &[AlignLine], probs: &[f32]) -> Vec<AlignLine> {
    if probs.is_empty() || lines.is_empty() {
        return lines.to_vec();
    }
    let last_idx = probs.len() - 1;

    lines
        .iter()
        .map(|line| {
            let (Some(start_ms), Some(words)) = (line.time_ms, line.words.as_ref()) else {
                return line.clone();
            };
            if line.text.trim().is_empty() || words.is_empty() {
                return line.clone();
            }
            let end_ms = line
                .end_time_ms
                .or_else(|| words.last().map(|w| w.end_ms))
                .unwrap_or(start_ms);
            if end_ms <= start_ms {
                return line.clone();
            }

            let start_frame = ((start_ms as f32 / FRAME_MS) as usize).min(last_idx);
            let end_frame = ((end_ms as f32 / FRAME_MS) as usize).clamp(start_frame, last_idx);
            let frame_count = end_frame - start_frame + 1;
            if frame_count <= 1 {
                return line.clone();
            }

            let mut cdf = vec![0.0f32; frame_count + 1];
            for k in 0..frame_count {
                let p = probs[start_frame + k];
                let activity = if p >= ACTIVE_THRESHOLD { p } else { SILENT_FLOOR };
                cdf[k + 1] = cdf[k] + activity;
            }
            let total_activity = cdf[frame_count];
            if total_activity <= 0.0 {
                return line.clone();
            }

            let time_at_ratio = |ratio: f32| -> f64 {
                let target = ratio.clamp(0.0, 1.0) * total_activity;
                let mut lo = 0usize;
                let mut hi = frame_count;
                while lo < hi {
                    let mid = (lo + hi) / 2;
                    if cdf[mid] < target {
                        lo = mid + 1;
                    } else {
                        hi = mid;
                    }
                }
                let idx = lo.clamp(1, frame_count);
                let prev = cdf[idx - 1];
                let seg = (cdf[idx] - prev).max(1e-5);
                let frac = ((target - prev) / seg).clamp(0.0, 1.0);
                let frame_offset = (idx - 1) as f64 + frac as f64;
                (start_ms + frame_offset * FRAME_MS as f64).clamp(start_ms, end_ms)
            };

            let line_span = (end_ms - start_ms).max(1.0);
            let aligned_words: Vec<AlignWord> = words
                .iter()
                .map(|w| {
                    let sr = ((w.start_ms - start_ms) / line_span).clamp(0.0, 1.0) as f32;
                    let er = ((w.end_ms - start_ms) / line_span).clamp(sr as f64, 1.0) as f32;
                    let new_start = time_at_ratio(sr);
                    let new_end = time_at_ratio(er).max(new_start + 60.0).min(end_ms);
                    AlignWord {
                        text: w.text.clone(),
                        start_ms: new_start,
                        end_ms: new_end,
                    }
                })
                .collect();

            let new_end_ms = aligned_words.last().map(|w| w.end_ms);
            AlignLine {
                text: line.text.clone(),
                time_ms: Some(start_ms),
                end_time_ms: new_end_ms,
                words: Some(aligned_words),
            }
        })
        .collect()
}
