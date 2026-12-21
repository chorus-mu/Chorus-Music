use std::path::Path;
use std::process::Command;

use crate::lyrics_types::{LyricWord, Lyrics};

use super::ctc::align_ctc;
use super::mms::{tokenize_words, AlignerTier, MMS_BLANK_ID, MMS_FRAME_MS, MMS_SAMPLE_RATE};
use super::{mms_fp32_model_path, mms_model_path, silero_model_path, wav2vec2_model_path};

const SILERO_WINDOW: usize = 512; // 32 ms @ 16 kHz
const SILERO_FRAME_MS: f64 = 32.0;
const SILERO_STATE_LEN: usize = 2 * 1 * 128;
const SILERO_ACTIVE_THRESHOLD: f32 = 0.35;
const SILERO_SILENT_FLOOR: f32 = 0.04;

/// Unified tier dispatcher for Precision Word Sync:
/// - `Tiny`   : Silero VAD ONNX (~1.8 MB) CDF vocal-density alignment
/// - `Light`  : Wav2Vec2 Base 960h INT8 (~95 MB) CTC forced alignment
/// - `Medium` : MMS-FA INT8 ONNX (~315 MB) + UVR Light vocal stem (~30 MB)
/// - `Best`   : MMS-FA FP32 ONNX (~1.26 GB) + UVR HQ vocal stem (~67 MB)
pub fn align_lyrics_for_tier(
    data_dir: &Path,
    audio_path: &Path,
    lyrics: &Lyrics,
    tier: AlignerTier,
) -> Result<Lyrics, String> {
    match tier {
        AlignerTier::Tiny => align_lyrics_with_silero(data_dir, audio_path, lyrics),
        AlignerTier::Light => {
            let model = wav2vec2_model_path(data_dir);
            align_lyrics_with_ctc_model(&model, audio_path, lyrics)
        }
        AlignerTier::Medium => {
            let model = mms_model_path(data_dir);
            align_lyrics_with_ctc_model(&model, audio_path, lyrics)
        }
        AlignerTier::Best => {
            let model = mms_fp32_model_path(data_dir);
            align_lyrics_with_ctc_model(&model, audio_path, lyrics)
        }
    }
}

/// Align `lyrics` (both line-synced→word and plain→synced/word) onto actual vocal
/// activity using the standalone `silero_vad.onnx` (~1.8 MB) in `<data_dir>/models/lyrics_aligner/`.
pub fn align_lyrics_with_silero(
    data_dir: &Path,
    audio_path: &Path,
    lyrics: &Lyrics,
) -> Result<Lyrics, String> {
    let model_path = silero_model_path(data_dir);
    if !model_path.is_file() {
        return Err("Silero VAD model is not downloaded yet".to_owned());
    }
    let mono16k = decode_audio_to_16k_mono(audio_path)?;
    let num_frames = mono16k.len() / SILERO_WINDOW;
    if num_frames == 0 {
        return Err("audio too short for Silero VAD".to_owned());
    }

    let mut session = ort::session::Session::builder()
        .map_err(|e| format!("ort builder: {e}"))?
        .with_intra_threads(1)
        .map_err(|e| format!("ort threads: {e}"))?
        .commit_from_file(&model_path)
        .map_err(|e| format!("ort load Silero VAD: {e}"))?;

    let mut state = vec![0.0f32; SILERO_STATE_LEN];
    let mut probs = Vec::with_capacity(num_frames);
    for f in 0..num_frames {
        let start = f * SILERO_WINDOW;
        let frame = mono16k[start..start + SILERO_WINDOW].to_vec();
        let input_tensor = ort::value::Tensor::from_array((vec![1usize, SILERO_WINDOW], frame))
            .map_err(|e| format!("ort input: {e}"))?;
        let sr_tensor = ort::value::Tensor::from_array((vec![1usize], vec![MMS_SAMPLE_RATE as i64]))
            .map_err(|e| format!("ort sr: {e}"))?;
        let state_tensor = ort::value::Tensor::from_array((vec![2usize, 1, 128], state.clone()))
            .map_err(|e| format!("ort state: {e}"))?;
        let outputs = session
            .run(ort::inputs! {
                "input" => input_tensor,
                "sr" => sr_tensor,
                "state" => state_tensor,
            })
            .map_err(|e| format!("ort Silero run: {e}"))?;
        let (_, prob_data) = outputs[0]
            .try_extract_tensor::<f32>()
            .map_err(|e| format!("ort Silero prob: {e}"))?;
        probs.push(prob_data.first().copied().unwrap_or(0.0));
        let (_, next_state) = outputs[1]
            .try_extract_tensor::<f32>()
            .map_err(|e| format!("ort Silero next_state: {e}"))?;
        if next_state.len() == SILERO_STATE_LEN {
            state.copy_from_slice(next_state);
        }
    }

    let last_idx = probs.len() - 1;
    let total_dur_ms = (probs.len() as f64) * SILERO_FRAME_MS;
    let mut out = lyrics.clone();
    out.synced = true;

    let non_empty_count = out.lines.iter().filter(|l| !l.text.trim().is_empty()).count();
    let mut fallback_cursor = 0usize;

    for i in 0..out.lines.len() {
        let text = out.lines[i].text.trim().to_owned();
        if text.is_empty() {
            continue;
        }
        let tokens: Vec<&str> = text.split_whitespace().collect();
        if tokens.is_empty() {
            continue;
        }

        // Determine line window: use existing line timestamps when synced,
        // or distribute evenly across the track when plain text.
        let (start_ms, end_ms) = if let Some(st) = out.lines[i].time_ms {
            let next_st = out.lines[i + 1..]
                .iter()
                .find_map(|l| l.time_ms.filter(|&t| t > st));
            let en = out.lines[i]
                .end_time_ms
                .filter(|&e| e > st)
                .or(next_st)
                .unwrap_or((st + 3500).min(total_dur_ms.round() as u64));
            (st as f64, (en as f64).min(total_dur_ms).max(st as f64 + 60.0))
        } else {
            let slot = total_dur_ms / (non_empty_count.max(1) as f64);
            let st = (fallback_cursor as f64) * slot;
            fallback_cursor += 1;
            (st, (st + slot).min(total_dur_ms).max(st + 60.0))
        };

        let start_frame = ((start_ms / SILERO_FRAME_MS) as usize).min(last_idx);
        let end_frame = ((end_ms / SILERO_FRAME_MS) as usize).clamp(start_frame, last_idx);
        let frame_count = end_frame - start_frame + 1;

        let mut cdf = vec![0.0f32; frame_count + 1];
        for k in 0..frame_count {
            let p = probs[start_frame + k];
            let activity = if p >= SILERO_ACTIVE_THRESHOLD { p } else { SILERO_SILENT_FLOOR };
            cdf[k + 1] = cdf[k] + activity;
        }
        let total_act = cdf[frame_count].max(1e-5);
        let time_at_ratio = |ratio: f32| -> f64 {
            let target = ratio.clamp(0.0, 1.0) * total_act;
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
            let frame_off = (idx - 1) as f64 + frac as f64;
            (start_ms + frame_off * SILERO_FRAME_MS).clamp(start_ms, end_ms)
        };

        let total_chars: f32 = tokens.iter().map(|t| t.chars().count().max(1) as f32).sum();
        let mut cursor_w = 0.0f32;
        let words: Vec<LyricWord> = tokens
            .iter()
            .enumerate()
            .map(|(k, tok)| {
                let w = tok.chars().count().max(1) as f32;
                let sr = cursor_w / total_chars;
                cursor_w += w;
                let er = cursor_w / total_chars;
                let ws = time_at_ratio(sr);
                let we = time_at_ratio(er).max(ws + 40.0).min(end_ms);
                LyricWord {
                    text: if k + 1 == tokens.len() {
                        (*tok).to_owned()
                    } else {
                        format!("{tok} ")
                    },
                    start_ms: ws.round() as u64,
                    end_ms: we.round() as u64,
                    bg: false,
                }
            })
            .collect();

        out.lines[i].time_ms = words.first().map(|w| w.start_ms);
        out.lines[i].end_time_ms = words.last().map(|w| w.end_ms);
        out.lines[i].words = Some(words);
    }

    Ok(out)
}

pub fn decode_audio_to_16k_mono(audio_path: &Path) -> Result<Vec<f32>, String> {
    if !audio_path.is_file() {
        return Err(format!("audio file not found: {}", audio_path.display()));
    }
    let output = Command::new("ffmpeg")
        .args([
            "-v",
            "error",
            "-i",
            &audio_path.to_string_lossy(),
            "-ac",
            "1",
            "-ar",
            &MMS_SAMPLE_RATE.to_string(),
            "-f",
            "f32le",
            "pipe:1",
        ])
        .output()
        .map_err(|e| format!("ffmpeg unavailable for audio decode: {e}"))?;

    if !output.status.success() {
        let stderr = String::from_utf8_lossy(&output.stderr);
        return Err(format!("ffmpeg decode failed: {}", stderr.trim()));
    }

    let bytes = output.stdout;
    if bytes.len() < 4 {
        return Err("decoded audio buffer is empty".to_owned());
    }
    let mut samples = Vec::with_capacity(bytes.len() / 4);
    for chunk in bytes.chunks_exact(4) {
        samples.push(f32::from_le_bytes([chunk[0], chunk[1], chunk[2], chunk[3]]));
    }
    Ok(samples)
}

fn log_softmax_rows(logits: &mut [f32], num_frames: usize, vocab_size: usize) {
    for t in 0..num_frames {
        let row = &mut logits[t * vocab_size..(t + 1) * vocab_size];
        let max_val = row.iter().copied().fold(f32::NEG_INFINITY, f32::max);
        let sum_exp: f32 = row.iter().map(|&x| (x - max_val).exp()).sum();
        let log_norm = max_val + sum_exp.ln();
        for x in row.iter_mut() {
            *x -= log_norm;
        }
    }
}

pub fn infer_mms_emissions(
    model_path: &Path,
    mono16k: &[f32],
) -> Result<(Vec<f32>, usize, usize), String> {
    if !model_path.is_file() {
        return Err(format!("MMS-FA model not found: {}", model_path.display()));
    }
    if mono16k.len() < 320 {
        return Err("audio too short for MMS-FA inference".to_owned());
    }

    let mut session = ort::session::Session::builder()
        .map_err(|e| format!("ort builder: {e}"))?
        .with_intra_threads(2)
        .map_err(|e| format!("ort threads: {e}"))?
        .commit_from_file(model_path)
        .map_err(|e| format!("ort load MMS-FA: {e}"))?;

    let input = ort::value::Tensor::from_array((vec![1usize, mono16k.len()], mono16k.to_vec()))
        .map_err(|e| format!("ort input tensor: {e}"))?;

    let outputs = session
        .run(ort::inputs![input])
        .map_err(|e| format!("ort MMS-FA run: {e}"))?;

    let (shape, data) = outputs[0]
        .try_extract_tensor::<f32>()
        .map_err(|e| format!("ort extract logits: {e}"))?;

    let (num_frames, vocab_size) = match shape.len() {
        3 => (shape[1] as usize, shape[2] as usize),
        2 => (shape[0] as usize, shape[1] as usize),
        other => return Err(format!("unexpected MMS-FA output rank: {other}")),
    };
    if num_frames == 0 || vocab_size == 0 || data.len() < num_frames * vocab_size {
        return Err("MMS-FA returned empty or malformed logits".to_owned());
    }

    let mut emissions = data[..num_frames * vocab_size].to_vec();
    log_softmax_rows(&mut emissions, num_frames, vocab_size);
    Ok((emissions, num_frames, vocab_size))
}

pub fn already_word_synced(lyrics: &Lyrics) -> bool {
    let non_empty = lyrics.lines.iter().filter(|l| !l.text.trim().is_empty()).count();
    if non_empty == 0 {
        return true;
    }
    let with_words = lyrics
        .lines
        .iter()
        .filter(|l| l.words.as_ref().is_some_and(|w| !w.is_empty()))
        .count();
    with_words * 2 >= non_empty
}

pub fn align_lyrics_with_mms(
    data_dir: &Path,
    audio_path: &Path,
    lyrics: &Lyrics,
) -> Result<Lyrics, String> {
    let model_path = mms_model_path(data_dir);
    align_lyrics_with_ctc_model(&model_path, audio_path, lyrics)
}

/// Align `lyrics` directly against `audio_path` using any CTC ONNX model
/// (`wav2vec2_base_960h_int8.onnx`, `mms_fa_int8.onnx`, or `mms_fa_fp32.onnx`).
pub fn align_lyrics_with_ctc_model(
    model_path: &Path,
    audio_path: &Path,
    lyrics: &Lyrics,
) -> Result<Lyrics, String> {
    if !model_path.is_file() {
        return Err(format!("aligner model not found: {}", model_path.display()));
    }

    let mono16k = decode_audio_to_16k_mono(audio_path)?;
    let (emissions, num_frames, vocab_size) = infer_mms_emissions(&model_path, &mono16k)?;

    // Collect words across all non-empty lyric lines while remembering each word's line index.
    let mut flat_tokens: Vec<String> = Vec::new();
    let mut display_words: Vec<String> = Vec::new();
    let mut line_spans: Vec<(usize, usize, usize)> = Vec::new(); // (line_idx, start_word, end_word)

    for (line_idx, line) in lyrics.lines.iter().enumerate() {
        let orig_text = line.text.trim();
        if orig_text.is_empty() {
            continue;
        }
        // Prefer romanized text for CTC alignment on non-Latin scripts (Japanese, Hindi, Korean, etc.).
        let align_source = line
            .romanized
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty() && s.is_ascii())
            .unwrap_or(orig_text);

        let orig_ws: Vec<&str> = orig_text.split_whitespace().collect();
        let align_ws: Vec<&str> = align_source.split_whitespace().collect();
        if align_ws.is_empty() {
            continue;
        }
        let start = flat_tokens.len();
        for (i, w) in align_ws.iter().enumerate() {
            flat_tokens.push((*w).to_owned());
            let disp = orig_ws.get(i).copied().unwrap_or(w);
            display_words.push(disp.to_owned());
        }
        line_spans.push((line_idx, start, flat_tokens.len()));
    }

    if flat_tokens.is_empty() {
        return Err("no alignable lyric words found".to_owned());
    }

    let refs: Vec<&str> = flat_tokens.iter().map(String::as_str).collect();
    let tokenized = tokenize_words(&refs);
    let aligned = align_ctc(
        &emissions,
        num_frames,
        vocab_size,
        &tokenized,
        MMS_FRAME_MS,
        MMS_BLANK_ID,
    )
    .ok_or_else(|| "MMS-FA Viterbi forced alignment failed".to_owned())?;

    let mut out = lyrics.clone();
    out.synced = true;

    for (line_idx, start, end) in line_spans {
        let slice = &aligned[start..end];
        if slice.is_empty() {
            continue;
        }
        let words: Vec<LyricWord> = slice
            .iter()
            .enumerate()
            .map(|(k, aw)| {
                let is_last = k + 1 == slice.len();
                let raw_disp = &display_words[start + k];
                LyricWord {
                    text: if is_last {
                        raw_disp.clone()
                    } else {
                        format!("{raw_disp} ")
                    },
                    start_ms: aw.start_ms.round() as u64,
                    end_ms: aw.end_ms.round().max(aw.start_ms.round() + 20.0) as u64,
                    bg: false,
                }
            })
            .collect();
        let line_start = words.first().map(|w| w.start_ms);
        let line_end = words.last().map(|w| w.end_ms);
        out.lines[line_idx].time_ms = line_start;
        out.lines[line_idx].end_time_ms = line_end;
        out.lines[line_idx].words = Some(words);
    }

    Ok(out)
}
