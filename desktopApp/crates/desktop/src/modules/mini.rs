use std::sync::{
    Arc,
    atomic::{AtomicU64, Ordering},
};

use tauri::{
    AppHandle, Manager, PhysicalPosition, PhysicalSize, WebviewUrl, WebviewWindow,
    WebviewWindowBuilder,
};

use crate::state::AppState;

static RESIZE_GEN: AtomicU64 = AtomicU64::new(0);

pub const LABEL: &str = "mini";

const FULL: (f64, f64) = (560.0, 180.0);
const COMPACT: (f64, f64) = (320.0, 88.0);

const COMPACT_KEY: &str = "mini_compact";
const MARGIN: f64 = 24.0;
const POS_KEY: &str = "mini_position";

fn ensure_built(app: &AppHandle) -> Result<WebviewWindow, String> {
    if let Some(w) = app.get_webview_window(LABEL) {
        return Ok(w);
    }
    let (w, h) = size(app);
    let win = WebviewWindowBuilder::new(app, LABEL, WebviewUrl::App("index.html?window=mini".into()))
        .title("Chorus Mini Player")
        .inner_size(w, h)
        .resizable(false)
        .decorations(false)
        .transparent(true)
        .always_on_top(true)
        .skip_taskbar(true)
        .shadow(false)
        .visible(false);
    let win = crate::http::proxied(win)
        .build()
        .map_err(|e| format!("couldn't open the mini player: {e}"))?;

    #[cfg(target_os = "linux")]
    let _ = win.with_webview(|wv| {
        use gtk::prelude::WidgetExt;
        wv.inner().set_size_request(1, 1);
    });
    if let Some(p) = placement(app, &win, (w, h)) {
        let _ = win.set_position(p);
    }

    #[cfg(target_os = "linux")]
    crate::tune_webview_labelled(app, LABEL, false);
    Ok(win)
}

pub fn prewarm(app: &AppHandle) {
    let _ = ensure_built(app);
}

pub fn open(app: &AppHandle) -> Result<(), String> {
    let win = ensure_built(app)?;
    let _ = win.show();
    let _ = win.set_focus();
    if let Some(main) = app.get_webview_window("main") {
        let _ = main.hide();
        crate::tray::set_main_visible(app, false);
    }
    Ok(())
}

#[cfg(target_os = "windows")]
fn set_bounds(win: &WebviewWindow, pos: Option<PhysicalPosition<i32>>, size: PhysicalSize<u32>) {
    use windows::Win32::Foundation::HWND;
    use windows::Win32::UI::WindowsAndMessaging::{
        SWP_NOACTIVATE, SWP_NOMOVE, SWP_NOZORDER, SetWindowPos,
    };
    if let Ok(hwnd) = win.hwnd() {
        let (flags, x, y) = match pos {
            Some(p) => (SWP_NOZORDER | SWP_NOACTIVATE, p.x, p.y),
            None => (SWP_NOZORDER | SWP_NOACTIVATE | SWP_NOMOVE, 0, 0),
        };
        unsafe {
            let _ = SetWindowPos(
                HWND(hwnd.0),
                None,
                x,
                y,
                size.width as i32,
                size.height as i32,
                flags,
            );
        }
        return;
    }
    if let Some(p) = pos {
        let _ = win.set_position(p);
    }
    let _ = win.set_size(size);
}

#[cfg(not(target_os = "windows"))]
fn set_bounds(win: &WebviewWindow, pos: Option<PhysicalPosition<i32>>, size: PhysicalSize<u32>) {
    if let Some(p) = pos {
        let _ = win.set_position(p);
    }
    let _ = win.set_size(size);
}

pub fn set_compact(app: &AppHandle, compact: bool) -> Result<(), String> {
    let win = app.get_webview_window(LABEL).ok_or("the mini player isn't open")?;
    let (w, h) = if compact { COMPACT } else { FULL };
    let scale = win.scale_factor().map_err(|e| e.to_string())?;
    let target_size = PhysicalSize::new((w * scale).round() as u32, (h * scale).round() as u32);
    let start_pos = win.outer_position().ok();
    let start_size = win.outer_size().ok();
    let target_pos = match (start_pos, start_size, win.current_monitor()) {
        (Some(pos), Some(old), Ok(Some(m))) => {
            Some(anchored(pos, old, target_size, *m.position(), *m.size()))
        }
        _ => None,
    };

    if let Some(state) = app.try_state::<Arc<AppState>>() {
        state.db.set_setting(COMPACT_KEY, if compact { "true" } else { "false" });
    }

    let gen = RESIZE_GEN.fetch_add(1, Ordering::Relaxed) + 1;
    let (Some(from_size), Some(from_pos), Some(to_pos)) = (start_size, start_pos, target_pos)
    else {
        let app_h = app.clone();
        let _ = app.run_on_main_thread(move || {
            if let Some(w) = app_h.get_webview_window(LABEL) {
                set_bounds(&w, target_pos, target_size);
            }
        });
        return Ok(());
    };

    let app_h = app.clone();
    tauri::async_runtime::spawn(async move {
        let duration = std::time::Duration::from_millis(160);
        let start = std::time::Instant::now();
        loop {
            if RESIZE_GEN.load(Ordering::Relaxed) != gen {
                return;
            }
            let raw = (start.elapsed().as_secs_f64() / duration.as_secs_f64()).min(1.0);
            let t = 1.0 - (1.0 - raw).powi(3);
            let lerp_i32 = |a: i32, b: i32| (a as f64 + (b - a) as f64 * t).round() as i32;
            let lerp_u32 = |a: u32, b: u32| {
                (a as f64 + (b as f64 - a as f64) * t).round().max(1.0) as u32
            };
            let cur_pos = PhysicalPosition::new(
                lerp_i32(from_pos.x, to_pos.x),
                lerp_i32(from_pos.y, to_pos.y),
            );
            let cur_size = PhysicalSize::new(
                lerp_u32(from_size.width, target_size.width),
                lerp_u32(from_size.height, target_size.height),
            );
            let h = app_h.clone();
            let _ = app_h.run_on_main_thread(move || {
                if RESIZE_GEN.load(Ordering::Relaxed) != gen {
                    return;
                }
                if let Some(w) = h.get_webview_window(LABEL) {
                    set_bounds(&w, Some(cur_pos), cur_size);
                }
            });
            if raw >= 1.0 {
                break;
            }
            tokio::time::sleep(std::time::Duration::from_millis(12)).await;
        }
    });
    Ok(())
}

/// The size to open at: whichever the user left it at.
fn size(app: &AppHandle) -> (f64, f64) {
    let compact = app
        .try_state::<Arc<AppState>>()
        .and_then(|s| s.db.get_setting(COMPACT_KEY))
        .is_some_and(|v| v == "true");
    if compact {
        COMPACT
    } else {
        FULL
    }
}

fn anchored(
    pos: PhysicalPosition<i32>,
    old: PhysicalSize<u32>,
    new: PhysicalSize<u32>,
    origin: PhysicalPosition<i32>,
    display: PhysicalSize<u32>,
) -> PhysicalPosition<i32> {
    let axis = |p: i32, old: u32, new: u32, start: i32, len: u32| {
        let far_half = 2 * p + old as i32 > 2 * start + len as i32;
        if far_half {
            p + old as i32 - new as i32
        } else {
            p
        }
    };
    PhysicalPosition::new(
        axis(pos.x, old.width, new.width, origin.x, display.width),
        axis(pos.y, old.height, new.height, origin.y, display.height),
    )
}

pub fn save_position(app: &AppHandle) {
    let Some(w) = app.get_webview_window(LABEL) else { return };
    if let (Ok(p), Some(state)) = (w.outer_position(), app.try_state::<Arc<AppState>>()) {
        state.db.set_setting(POS_KEY, &format!("{},{}", p.x, p.y));
    }
}

pub fn close(app: &AppHandle) {
    if app.get_webview_window(LABEL).is_none() {
        return;
    }
    save_position(app);
    let handle = app.clone();
    let _ = app.run_on_main_thread(move || {
        if let Some(w) = handle.get_webview_window(LABEL) {
            let _ = w.hide();
        }
    });
}

fn placement(
    app: &AppHandle,
    win: &WebviewWindow,
    size: (f64, f64),
) -> Option<PhysicalPosition<i32>> {
    app.try_state::<Arc<AppState>>()
        .and_then(|s| s.db.get_setting(POS_KEY))
        .and_then(|v| parse_pos(&v))
        .filter(|p| on_a_display(win, *p, win.outer_size().unwrap_or_default()))
        .or_else(|| bottom_right(app, win, size))
}

fn parse_pos(s: &str) -> Option<PhysicalPosition<i32>> {
    let (x, y) = s.split_once(',')?;
    Some(PhysicalPosition::new(x.trim().parse().ok()?, y.trim().parse().ok()?))
}

pub(crate) fn on_a_display(
    win: &WebviewWindow,
    p: PhysicalPosition<i32>,
    size: PhysicalSize<u32>,
) -> bool {
    let mid = middle(p, size);
    win.available_monitors()
        .is_ok_and(|monitors| monitors.iter().any(|m| contains(*m.position(), *m.size(), mid)))
}

fn middle(p: PhysicalPosition<i32>, size: PhysicalSize<u32>) -> PhysicalPosition<i32> {
    PhysicalPosition::new(p.x + size.width as i32 / 2, p.y + size.height as i32 / 2)
}

fn bottom_right(
    app: &AppHandle,
    win: &WebviewWindow,
    (w, h): (f64, f64),
) -> Option<PhysicalPosition<i32>> {
    let anchor = app.get_webview_window("main").unwrap_or_else(|| win.clone());
    let m = anchor
        .current_monitor()
        .ok()
        .flatten()
        .or_else(|| anchor.primary_monitor().ok().flatten())?;
    let area = m.work_area();
    let px = |logical: f64| (logical * m.scale_factor()).round() as i32;
    Some(PhysicalPosition::new(
        area.position.x + area.size.width as i32 - px(w + MARGIN),
        area.position.y + area.size.height as i32 - px(h + MARGIN),
    ))
}

fn contains(
    origin: PhysicalPosition<i32>,
    size: PhysicalSize<u32>,
    p: PhysicalPosition<i32>,
) -> bool {
    (origin.x..origin.x + size.width as i32).contains(&p.x)
        && (origin.y..origin.y + size.height as i32).contains(&p.y)
}

#[cfg(test)]
mod tests {
    use super::{anchored, contains, middle, parse_pos};
    use tauri::{PhysicalPosition, PhysicalSize};

    #[test]
    fn parses_what_close_wrote() {
        assert_eq!(parse_pos("120,64"), Some(PhysicalPosition::new(120, 64)));
        // A monitor left of the primary gives negative coordinates.
        assert_eq!(parse_pos("-1800,-200"), Some(PhysicalPosition::new(-1800, -200)));
        assert_eq!(parse_pos("garbage"), None);
        assert_eq!(parse_pos("12,"), None);
    }

    #[test]
    fn point_lands_on_the_right_display() {
        let primary = (PhysicalPosition::new(0, 0), PhysicalSize::new(1920u32, 1080));
        // Second monitor to the *left* of the primary: origin is negative.
        let left = (PhysicalPosition::new(-1920, 0), PhysicalSize::new(1920u32, 1080));

        assert!(contains(primary.0, primary.1, PhysicalPosition::new(1300, 800)));
        assert!(!contains(primary.0, primary.1, PhysicalPosition::new(-500, 800)));
        assert!(contains(left.0, left.1, PhysicalPosition::new(-500, 800)));
        // Right/bottom edges are exclusive — that pixel belongs to the next display.
        assert!(!contains(primary.0, primary.1, PhysicalPosition::new(1920, 500)));
        assert!(!contains(primary.0, primary.1, PhysicalPosition::new(500, 1080)));
    }

    #[test]
    fn a_window_counts_by_its_middle() {
        // #459: the window was saved maximized on a laptop display that sat right of monitor A,
        // then restored with A as the only display at that height.
        let a = (PhysicalPosition::new(0, 0), PhysicalSize::new(1920u32, 1080));
        let (at, size) = (PhysicalPosition::new(1911, -9), PhysicalSize::new(1900u32, 1008));
        // Its bottom-left corner is inside A, which is all the window-state plugin checks...
        assert!(contains(a.0, a.1, PhysicalPosition::new(at.x, at.y + size.height as i32)));
        // ...but its middle is on nothing.
        assert!(!contains(a.0, a.1, middle(at, size)));
        // Maximized on A, the frame overhangs every edge by its border and still counts.
        let maxed = middle(PhysicalPosition::new(-9, -9), PhysicalSize::new(1938, 1098));
        assert!(contains(a.0, a.1, maxed));
    }

    #[test]
    fn resizing_keeps_the_nearest_screen_edges() {
        let full = PhysicalSize::new(560u32, 180);
        let small = PhysicalSize::new(320u32, 88);
        let at = |x, y| PhysicalPosition::new(x, y);
        let shrink = |p, origin, display| anchored(p, full, small, origin, display);
        let grow = |p, origin, display| anchored(p, small, full, origin, display);
        let fhd = PhysicalSize::new(1920u32, 1080);

        // Bottom-right (the default spot): right and bottom edges stay put.
        assert_eq!(shrink(at(1336, 876), at(0, 0), fhd), at(1576, 968));
        // Top-left: nothing moves.
        assert_eq!(shrink(at(24, 24), at(0, 0), fhd), at(24, 24));
        // Top-right: only the right edge is held.
        assert_eq!(shrink(at(1336, 24), at(0, 0), fhd), at(1576, 24));
        // Same corner on a display left of the primary, where the origin is negative.
        assert_eq!(shrink(at(-584, 876), at(-1920, 0), fhd), at(-344, 968));

        // Shrinking and growing back is a round trip, wherever it sits.
        for (p, origin) in
            [(at(1336, 876), at(0, 0)), (at(24, 24), at(0, 0)), (at(900, 300), at(0, 0))]
        {
            assert_eq!(grow(shrink(p, origin, fhd), origin, fhd), p);
        }
    }
}
