use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct AlignedWord {
    pub text: String,
    pub start_ms: f64,
    pub end_ms: f64,
    pub score: f32,
}

#[derive(Debug, Clone)]
pub struct TokenizedWord {
    pub text: String,
    pub tokens: Vec<usize>,
}

pub fn align_ctc(
    emissions: &[f32],
    num_frames: usize,
    vocab_size: usize,
    words: &[TokenizedWord],
    frame_ms: f64,
    blank_id: usize,
) -> Option<Vec<AlignedWord>> {
    if num_frames == 0 || vocab_size == 0 || words.is_empty() {
        return None;
    }
    if emissions.len() < num_frames * vocab_size {
        return None;
    }

    let mut flat_tokens: Vec<usize> = Vec::new();
    let mut token_word_idx: Vec<usize> = Vec::new();
    for (w_idx, w) in words.iter().enumerate() {
        for &tok in &w.tokens {
            if tok < vocab_size && tok != blank_id {
                flat_tokens.push(tok);
                token_word_idx.push(w_idx);
            }
        }
    }
    if flat_tokens.is_empty() {
        return None;
    }

    let n = flat_tokens.len();
    let s_len = 2 * n + 1;
    let mut states = Vec::with_capacity(s_len);
    states.push(blank_id);
    for &t in &flat_tokens {
        states.push(t);
        states.push(blank_id);
    }

    let neg_inf = f32::NEG_INFINITY;
    let mut dp_prev = vec![neg_inf; s_len];
    let mut dp_curr = vec![neg_inf; s_len];
    let mut back = vec![0u8; num_frames * s_len];

    dp_prev[0] = emissions[states[0]];
    if s_len > 1 {
        dp_prev[1] = emissions[states[1]];
    }

    for t in 1..num_frames {
        let row = &emissions[t * vocab_size..(t + 1) * vocab_size];
        let back_row = &mut back[t * s_len..(t + 1) * s_len];
        for s in 0..s_len {
            let emit = row[states[s]];
            let mut best = dp_prev[s];
            let mut choice = 0u8;

            if s >= 1 && dp_prev[s - 1] > best {
                best = dp_prev[s - 1];
                choice = 1;
            }

            if s >= 2 && states[s] != blank_id && states[s] != states[s - 2] && dp_prev[s - 2] > best
            {
                best = dp_prev[s - 2];
                choice = 2;
            }

            dp_curr[s] = if best.is_finite() { best + emit } else { neg_inf };
            back_row[s] = choice;
        }
        std::mem::swap(&mut dp_prev, &mut dp_curr);
    }

    let mut cur_s = if s_len >= 2 && dp_prev[s_len - 2] > dp_prev[s_len - 1] {
        s_len - 2
    } else {
        s_len - 1
    };
    if !dp_prev[cur_s].is_finite() {
        return None;
    }

    // Backtrack optimal state per frame.
    let mut path = vec![0usize; num_frames];
    for t in (0..num_frames).rev() {
        path[t] = cur_s;
        if t > 0 {
            let choice = back[t * s_len + cur_s];
            cur_s -= choice as usize;
        }
    }

    let mut word_start: Vec<Option<usize>> = vec![None; words.len()];
    let mut word_end: Vec<usize> = vec![0; words.len()];
    let mut word_score_sum: Vec<f32> = vec![0.0; words.len()];
    let mut word_frame_cnt: Vec<usize> = vec![0; words.len()];

    for (t, &s) in path.iter().enumerate() {
        if s % 2 == 1 {
            let tok_idx = s / 2;
            let w_idx = token_word_idx[tok_idx];
            if word_start[w_idx].is_none() {
                word_start[w_idx] = Some(t);
            }
            word_end[w_idx] = t + 1;
            let emit = emissions[t * vocab_size + states[s]];
            word_score_sum[w_idx] += emit;
            word_frame_cnt[w_idx] += 1;
        }
    }

    let mut out = Vec::with_capacity(words.len());
    let mut last_end_ms = 0.0f64;
    for (i, w) in words.iter().enumerate() {
        if let Some(st) = word_start[i] {
            let start_ms = (st as f64) * frame_ms;
            let end_ms = ((word_end[i] as f64) * frame_ms).max(start_ms + frame_ms);
            let score = if word_frame_cnt[i] > 0 {
                word_score_sum[i] / word_frame_cnt[i] as f32
            } else {
                -10.0
            };
            last_end_ms = end_ms;
            out.push(AlignedWord {
                text: w.text.clone(),
                start_ms,
                end_ms,
                score,
            });
        } else {

            out.push(AlignedWord {
                text: w.text.clone(),
                start_ms: last_end_ms,
                end_ms: last_end_ms + frame_ms,
                score: 0.0,
            });
        }
    }
    Some(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn viterbi_aligns_known_token_peaks() {
        let t_len = 10;
        let v = 4;
        let mut em = vec![-5.0f32; t_len * v];
        for t in 0..t_len {
            let target = match t {
                1..=2 => 1,
                4..=5 => 2,
                7..=8 => 3,
                _ => 0,
            };
            em[t * v + target] = 0.0;
        }
        let words = vec![
            TokenizedWord { text: "a".into(), tokens: vec![1] },
            TokenizedWord { text: "b".into(), tokens: vec![2] },
            TokenizedWord { text: "c".into(), tokens: vec![3] },
        ];
        let aligned = align_ctc(&em, t_len, v, &words, 20.0, 0).expect("alignment must succeed");
        assert_eq!(aligned.len(), 3);
        assert_eq!(aligned[0].start_ms, 20.0);
        assert_eq!(aligned[0].end_ms, 60.0);
        assert_eq!(aligned[1].start_ms, 80.0);
        assert_eq!(aligned[1].end_ms, 120.0);
        assert_eq!(aligned[2].start_ms, 140.0);
        assert_eq!(aligned[2].end_ms, 180.0);
    }

    #[test]
    fn viterbi_handles_adjacent_non_blank_skips() {
        let t_len = 2;
        let v = 3;
        let mut em = vec![-5.0f32; t_len * v];
        em[0 * v + 1] = 0.0;
        em[1 * v + 2] = 0.0;
        let words = vec![
            TokenizedWord { text: "x".into(), tokens: vec![1] },
            TokenizedWord { text: "y".into(), tokens: vec![2] },
        ];
        let aligned = align_ctc(&em, t_len, v, &words, 20.0, 0).expect("skip alignment");
        assert_eq!(aligned[0].start_ms, 0.0);
        assert_eq!(aligned[0].end_ms, 20.0);
        assert_eq!(aligned[1].start_ms, 20.0);
        assert_eq!(aligned[1].end_ms, 40.0);
    }
}
