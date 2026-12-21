//! Headless cipher helpers (config store, player.js fetcher, JS injection builder).
//!
//! Zero Tauri/WebView dependencies; `src-tauri/src/cipher/mod.rs` composes these
//! with its runtime JS evaluator.

pub mod config;
pub mod extractor;
pub mod fetcher;
