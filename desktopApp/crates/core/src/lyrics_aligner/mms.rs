use super::ctc::TokenizedWord;

pub const MMS_FRAME_MS: f64 = 20.0;
pub const MMS_SAMPLE_RATE: usize = 16_000;
pub const MMS_BLANK_ID: usize = 0;

pub const ALIGNER_DIR: &str = "models/lyrics_aligner";

#[derive(Debug, Clone, Copy)]
pub struct AlignerAsset {
    pub id: &'static str,
    pub file_name: &'static str,
    pub url: &'static str,
    pub approx_bytes: u64,
}

/// Quality / download-size tier for standalone Precision Word Sync:
/// - `Tiny`   : Silero VAD ONNX (~1.8 MB) — fast vocal-activity timing
/// - `Light`  : Wav2Vec2 Base 960h INT8 (~95 MB) — compact CTC forced alignment
/// - `Medium` : UVR Light vocal stem (~30 MB) + MMS-FA INT8 (~315 MB) — 1,100+ languages
/// - `Best`   : UVR HQ vocal stem (~67 MB) + MMS-FA FP32 (~1.26 GB) — full precision
#[derive(Debug, Clone, Copy, PartialEq, Eq, serde::Serialize, serde::Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum AlignerTier {
    Tiny,
    Light,
    Medium,
    Best,
}

impl AlignerTier {
    pub const ALL: [AlignerTier; 4] = [
        AlignerTier::Tiny,
        AlignerTier::Light,
        AlignerTier::Medium,
        AlignerTier::Best,
    ];

    pub fn from_key(key: &str) -> Self {
        match key.trim().to_ascii_lowercase().as_str() {
            "tiny" | "onnx" | "saver" => Self::Tiny,
            "light" => Self::Light,
            "best" | "extreme" => Self::Best,
            _ => Self::Medium,
        }
    }

    pub fn key(self) -> &'static str {
        match self {
            Self::Tiny => "tiny",
            Self::Light => "light",
            Self::Medium => "medium",
            Self::Best => "best",
        }
    }

    pub fn assets(self) -> &'static [AlignerAsset] {
        match self {
            Self::Tiny => &[SILERO_VAD_ASSET],
            Self::Light => &[WAV2VEC2_BASE_ASSET],
            Self::Medium => &[VOCAL_STEM_ASSET, MMS_FA_ASSET],
            Self::Best => &[VOCAL_STEM_HQ_ASSET, MMS_FA_FP32_ASSET],
        }
    }

    pub fn approx_bytes(self) -> u64 {
        self.assets().iter().map(|a| a.approx_bytes).sum()
    }
}

/// Silero VAD ONNX (~1.8 MB): ultra-light vocal-activity detector for the `Tiny` tier.
pub const SILERO_VAD_ASSET: AlignerAsset = AlignerAsset {
    id: "silero_vad",
    file_name: "silero_vad.onnx",
    url: "https://github.com/snakers4/silero-vad/raw/master/src/silero_vad/data/silero_vad.onnx",
    approx_bytes: 1_800_000,
};

/// Wav2Vec2 Base 960h INT8 ONNX (~95 MB): compact CTC forced aligner for the `Light` tier.
pub const WAV2VEC2_BASE_ASSET: AlignerAsset = AlignerAsset {
    id: "wav2vec2_base",
    file_name: "wav2vec2_base_960h_int8.onnx",
    url: "https://huggingface.co/Xenova/wav2vec2-base-960h/resolve/main/onnx/model_quantized.onnx",
    approx_bytes: 95_300_000,
};

/// HQ vocal-stem separator (~66.8 MB) for the `Best` tier (separate copy from Karaoke).
pub const VOCAL_STEM_HQ_ASSET: AlignerAsset = AlignerAsset {
    id: "vocal_stem_hq",
    file_name: "UVR-MDX-NET-Inst_HQ_3.onnx",
    url: concat!(
        "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/",
        "UVR-MDX-NET-Inst_HQ_3.onnx"
    ),
    approx_bytes: 66_759_214,
};

/// MMS-FA FP32 full-precision ONNX (~1.26 GB) for the `Best` tier.
pub const MMS_FA_FP32_ASSET: AlignerAsset = AlignerAsset {
    id: "mms_fa_fp32",
    file_name: "mms_fa_fp32.onnx",
    url: "https://huggingface.co/onnx-community/mms-fa-ONNX/resolve/main/onnx/model.onnx",
    approx_bytes: 1_260_000_000,
};

pub const VOCAL_STEM_ASSET: AlignerAsset = AlignerAsset {
    id: "vocal_stem",
    file_name: "UVR_MDXNET_3_9662.onnx",
    url: concat!(
        "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/",
        "UVR_MDXNET_3_9662.onnx"
    ),
    approx_bytes: 29_704_436,
};

pub const MMS_FA_ASSET: AlignerAsset = AlignerAsset {
    id: "mms_fa",
    file_name: "mms_fa_int8.onnx",
    url: "https://huggingface.co/onnx-community/mms-fa-ONNX/resolve/main/onnx/model_quantized.onnx",
    approx_bytes: 315_000_000,
};

pub const MMS_VOCAB: &[char] = &[
    '-', // 0: blank (mapped via MMS_BLANK_ID)
    'a', 'i', 'e', 'n', 'o', 'u', 't', 's', 'r', 'm', 'k', 'l', 'd', 'g', 'h', 'y', 'b', 'p', 'w',
    'c', 'v', 'j', 'z', 'f', '\'', 'q', 'x', '*',
];

pub fn char_to_id(ch: char) -> Option<usize> {
    let lower = ch.to_ascii_lowercase();
    MMS_VOCAB
        .iter()
        .enumerate()
        .skip(1)
        .find(|(_, &c)| c == lower)
        .map(|(idx, _)| idx)
}

pub fn tokenize_words(words: &[&str]) -> Vec<TokenizedWord> {
    words
        .iter()
        .map(|raw| {
            let mut tokens = Vec::new();
            for ch in raw.chars() {
                if let Some(id) = char_to_id(ch) {
                    tokens.push(id);
                }
            }
            TokenizedWord {
                text: (*raw).to_owned(),
                tokens,
            }
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tokenizes_english_and_strips_punctuation() {
        let words = tokenize_words(&["Hello,", "world!"]);
        assert_eq!(words.len(), 2);
        assert_eq!(words[0].text, "Hello,");
        assert!(!words[0].tokens.is_empty());
        assert!(!words[1].tokens.is_empty());
        assert!(!words[0].tokens.contains(&MMS_BLANK_ID));
    }
}
