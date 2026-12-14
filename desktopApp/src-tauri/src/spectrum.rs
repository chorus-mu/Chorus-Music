//! Real-time stereo FFT spectrum analyzer:
//! 2048-sample Hann-windowed FFT via `rustfft` with 512-sample hop (~93 Hz update rate),
//! 32 logarithmically spaced bands (100 Hz – 6 kHz), soft-knee compression, asymmetric
//! attack/decay smoothing, and lock-free atomic lanes read by the UI via `get_spectrum`.

use std::sync::atomic::{AtomicU32, AtomicU64, Ordering};
use std::sync::Arc;
use std::time::{Duration, Instant};

use rustfft::num_complex::Complex32;
use rustfft::FftPlanner;
use serde::Serialize;

pub const N_BANDS: usize = 32;
const FFT_SIZE: usize = 2048;
const HOP_SIZE: usize = 512;
const MIN_FREQ: f32 = 100.0;
const MAX_FREQ: f32 = 6_000.0;
const GAIN: f32 = 4.5;
const KNEE: f32 = 0.6;
const ATTACK: f32 = 0.9;
const DECAY: f32 = 0.12;
const ACTIVE_WINDOW_MS: u64 = 1500;

#[derive(Clone)]
struct Lane {
    bands: Arc<Vec<AtomicU32>>,
}

impl Lane {
    fn new() -> Self {
        Self {
            bands: Arc::new((0..N_BANDS).map(|_| AtomicU32::new(0)).collect()),
        }
    }

    fn read(&self) -> Vec<f32> {
        self.bands
            .iter()
            .map(|band| f32::from_bits(band.load(Ordering::Relaxed)))
            .collect()
    }

    fn set(&self, index: usize, value: f32) {
        self.bands[index].store(value.to_bits(), Ordering::Relaxed);
    }

    fn clear(&self) {
        for band in self.bands.iter() {
            band.store(0f32.to_bits(), Ordering::Relaxed);
        }
    }
}

#[derive(Clone, Serialize)]
pub struct SpectrumPayload {
    pub left: Vec<f32>,
    pub right: Vec<f32>,
}

#[derive(Clone)]
pub struct Spectrum {
    left: Lane,
    right: Lane,
    last_polled_ms: Arc<AtomicU64>,
    epoch: Instant,
}

impl Spectrum {
    pub fn new() -> Self {
        let spectrum = Self {
            left: Lane::new(),
            right: Lane::new(),
            last_polled_ms: Arc::new(AtomicU64::new(0)),
            epoch: Instant::now(),
        };
        let worker = spectrum.clone();
        if let Err(err) = std::thread::Builder::new()
            .name("spectrum".to_owned())
            .spawn(move || run_capture(worker))
        {
            tracing::warn!("spectrum: cannot spawn analyzer thread: {err}");
        }
        spectrum
    }

    pub fn read(&self) -> SpectrumPayload {
        let now_ms = self.epoch.elapsed().as_millis() as u64;
        self.last_polled_ms.store(now_ms, Ordering::Relaxed);
        SpectrumPayload {
            left: self.left.read(),
            right: self.right.read(),
        }
    }

    fn is_active(&self) -> bool {
        let last = self.last_polled_ms.load(Ordering::Relaxed);
        if last == 0 {
            return false;
        }
        let now = self.epoch.elapsed().as_millis() as u64;
        now.saturating_sub(last) <= ACTIVE_WINDOW_MS
    }
}

impl Default for Spectrum {
    fn default() -> Self {
        Self::new()
    }
}

fn soften(level: f32) -> f32 {
    if level <= KNEE {
        level.max(0.0)
    } else {
        KNEE + (1.0 - KNEE) * (1.0 - (-(level - KNEE) / (1.0 - KNEE)).exp())
    }
}

fn hann_window() -> [f32; FFT_SIZE] {
    let mut window = [0f32; FFT_SIZE];
    for (i, value) in window.iter_mut().enumerate() {
        *value = 0.5 - 0.5 * (std::f32::consts::TAU * i as f32 / (FFT_SIZE - 1) as f32).cos();
    }
    window
}

fn band_edges(rate: f32) -> Vec<usize> {
    let nyquist = rate / 2.0;
    let max_freq = MAX_FREQ.min(nyquist);
    let min_freq = MIN_FREQ.min(max_freq * 0.5).max(1.0);
    let bin_hz = rate / FFT_SIZE as f32;

    (0..=N_BANDS)
        .map(|i| {
            let t = i as f32 / N_BANDS as f32;
            let freq = min_freq * (max_freq / min_freq).powf(t);
            ((freq / bin_hz) as usize).clamp(1, FFT_SIZE / 2 - 1)
        })
        .collect()
}

struct Analyzer {
    fft: Arc<dyn rustfft::Fft<f32>>,
    window: [f32; FFT_SIZE],
    edges: Vec<usize>,
    left_samples: [f32; FFT_SIZE],
    right_samples: [f32; FFT_SIZE],
    left_smoothed: [f32; N_BANDS],
    right_smoothed: [f32; N_BANDS],
    buffer: Vec<Complex32>,
    scratch: Vec<Complex32>,
    filled: usize,
    spectrum: Spectrum,
}

impl Analyzer {
    fn new(rate: u32, spectrum: Spectrum) -> Self {
        let mut planner = FftPlanner::<f32>::new();
        let fft = planner.plan_fft_forward(FFT_SIZE);
        let scratch_len = fft.get_inplace_scratch_len();
        Self {
            fft,
            window: hann_window(),
            edges: band_edges(rate.max(1) as f32),
            left_samples: [0.0; FFT_SIZE],
            right_samples: [0.0; FFT_SIZE],
            left_smoothed: [0.0; N_BANDS],
            right_smoothed: [0.0; N_BANDS],
            buffer: vec![Complex32::default(); FFT_SIZE],
            scratch: vec![Complex32::default(); scratch_len],
            filled: 0,
            spectrum,
        }
    }

    fn set_rate(&mut self, rate: u32) {
        self.edges = band_edges(rate.max(1) as f32);
        self.filled = 0;
    }

    fn push_stereo(&mut self, left: f32, right: f32) {
        let idx = self.filled % FFT_SIZE;
        self.left_samples[idx] = left;
        self.right_samples[idx] = right;
        self.filled += 1;
        if self.filled < FFT_SIZE || self.filled % HOP_SIZE != 0 {
            return;
        }
        self.process_side(true);
        self.process_side(false);
    }

    fn process_side(&mut self, is_left: bool) {
        let (samples, smoothed, lane) = if is_left {
            (&self.left_samples, &mut self.left_smoothed, &self.spectrum.left)
        } else {
            (&self.right_samples, &mut self.right_smoothed, &self.spectrum.right)
        };

        let start = self.filled % FFT_SIZE;
        for (i, (slot, &weight)) in self.buffer.iter_mut().zip(self.window.iter()).enumerate() {
            let sample = samples[(start + i) % FFT_SIZE];
            *slot = Complex32::new(sample * weight, 0.0);
        }
        self.fft.process_with_scratch(&mut self.buffer, &mut self.scratch);

        for (band, edge) in self.edges.windows(2).enumerate() {
            let lo = edge[0];
            let hi = edge[1].max(lo + 1);
            let magnitude = self.buffer[lo..hi]
                .iter()
                .map(|bin| bin.norm())
                .fold(0f32, f32::max);
            let target = soften((magnitude * GAIN / (FFT_SIZE as f32 / 2.0)).sqrt());
            let rate = if target > smoothed[band] { ATTACK } else { DECAY };
            smoothed[band] += (target - smoothed[band]) * rate;
            lane.set(band, smoothed[band]);
        }
    }
}

#[cfg(target_os = "windows")]
fn run_capture(spectrum: Spectrum) {
    use windows::Win32::Media::Audio::{
        eConsole, eRender, IAudioCaptureClient, IAudioClient, IMMDeviceEnumerator,
        MMDeviceEnumerator, AUDCLNT_BUFFERFLAGS_SILENT, AUDCLNT_SHAREMODE_SHARED,
        AUDCLNT_STREAMFLAGS_LOOPBACK,
    };
    use windows::Win32::System::Com::{
        CoCreateInstance, CoInitializeEx, CoTaskMemFree, CoUninitialize, CLSCTX_ALL,
        COINIT_MULTITHREADED,
    };

    const WAVE_FORMAT_PCM: u16 = 1;
    const WAVE_FORMAT_IEEE_FLOAT: u16 = 3;
    const WAVE_FORMAT_EXTENSIBLE: u16 = 0xFFFE;

    unsafe {
        let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
    }

    let mut analyzer = Analyzer::new(48_000, spectrum.clone());

    loop {
        while !spectrum.is_active() {
            spectrum.left.clear();
            spectrum.right.clear();
            std::thread::sleep(Duration::from_millis(80));
        }

        let res: windows::core::Result<()> = (|| unsafe {
            let enumerator: IMMDeviceEnumerator =
                CoCreateInstance(&MMDeviceEnumerator, None, CLSCTX_ALL)?;
            let device = enumerator.GetDefaultAudioEndpoint(eRender, eConsole)?;
            let audio_client: IAudioClient = device.Activate(CLSCTX_ALL, None)?;
            let mix_ptr = audio_client.GetMixFormat()?;
            if mix_ptr.is_null() {
                std::thread::sleep(Duration::from_millis(200));
                return Ok(());
            }

            let wf = mix_ptr.read_unaligned();
            let channels = wf.nChannels.max(1) as usize;
            let rate = wf.nSamplesPerSec.max(1);
            let bits = wf.wBitsPerSample;
            let is_float = match wf.wFormatTag {
                WAVE_FORMAT_IEEE_FLOAT => true,
                WAVE_FORMAT_PCM => false,
                WAVE_FORMAT_EXTENSIBLE => {
                    // WAVEFORMATEXTENSIBLE: 18-byte WAVEFORMATEX + 2-byte Samples + 4-byte dwChannelMask = offset 24
                    let sub_format_data1 = (mix_ptr as *const u8)
                        .add(24)
                        .cast::<u32>()
                        .read_unaligned();
                    sub_format_data1 == 3
                }
                _ => bits == 32,
            };

            analyzer.set_rate(rate);

            let init_res = audio_client.Initialize(
                AUDCLNT_SHAREMODE_SHARED,
                AUDCLNT_STREAMFLAGS_LOOPBACK,
                0,
                0,
                mix_ptr,
                None,
            );
            CoTaskMemFree(Some(mix_ptr.cast()));
            init_res?;

            let capture: IAudioCaptureClient = audio_client.GetService()?;
            audio_client.Start()?;

            while spectrum.is_active() {
                std::thread::sleep(Duration::from_millis(8));
                loop {
                    let packet_size = match capture.GetNextPacketSize() {
                        Ok(s) => s,
                        Err(e) => return Err(e),
                    };
                    if packet_size == 0 {
                        break;
                    }
                    let mut data_ptr = std::ptr::null_mut();
                    let mut num_frames = 0u32;
                    let mut flags = 0u32;
                    if capture
                        .GetBuffer(&mut data_ptr, &mut num_frames, &mut flags, None, None)
                        .is_err()
                    {
                        break;
                    }
                    let silent = (flags & (AUDCLNT_BUFFERFLAGS_SILENT.0 as u32)) != 0
                        || data_ptr.is_null();
                    if silent {
                        for _ in 0..num_frames {
                            analyzer.push_stereo(0.0, 0.0);
                        }
                    } else if is_float && bits == 32 {
                        let slice = std::slice::from_raw_parts(
                            data_ptr as *const f32,
                            num_frames as usize * channels,
                        );
                        for frame in slice.chunks_exact(channels) {
                            let l = frame[0];
                            let r = if channels > 1 { frame[1] } else { l };
                            analyzer.push_stereo(l, r);
                        }
                    } else if !is_float && bits == 32 {
                        let slice = std::slice::from_raw_parts(
                            data_ptr as *const i32,
                            num_frames as usize * channels,
                        );
                        for frame in slice.chunks_exact(channels) {
                            let l = frame[0] as f32 / 2147483648.0;
                            let r = if channels > 1 {
                                frame[1] as f32 / 2147483648.0
                            } else {
                                l
                            };
                            analyzer.push_stereo(l, r);
                        }
                    } else if !is_float && bits == 16 {
                        let slice = std::slice::from_raw_parts(
                            data_ptr as *const i16,
                            num_frames as usize * channels,
                        );
                        for frame in slice.chunks_exact(channels) {
                            let l = frame[0] as f32 / 32768.0;
                            let r = if channels > 1 {
                                frame[1] as f32 / 32768.0
                            } else {
                                l
                            };
                            analyzer.push_stereo(l, r);
                        }
                    }
                    let _ = capture.ReleaseBuffer(num_frames);
                }
            }

            let _ = audio_client.Stop();
            Ok(())
        })();

        if let Err(err) = res {
            tracing::warn!("spectrum: WASAPI loopback error: {err}");
            std::thread::sleep(Duration::from_millis(250));
        }
    }

    #[allow(unreachable_code)]
    unsafe {
        CoUninitialize();
    }
}

#[cfg(not(target_os = "windows"))]
fn run_capture(spectrum: Spectrum) {
    loop {
        if !spectrum.is_active() {
            spectrum.left.clear();
            spectrum.right.clear();
        }
        std::thread::sleep(Duration::from_millis(100));
    }
}
