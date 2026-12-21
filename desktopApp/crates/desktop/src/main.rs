mod commands;
mod comments;
mod integrations;
mod media;
mod nativevideo;
mod notify;
mod shell;
mod state;
mod sync;
mod taskbar;

use std::fs;
use std::path::{Path, PathBuf};
use std::sync::Arc;

use tao::dpi::{LogicalPosition, LogicalSize};
use tao::event::{Event, StartCause, WindowEvent};
use tao::event_loop::{ControlFlow, EventLoopBuilder};
use tao::window::{Fullscreen, Icon, WindowBuilder};
use wry::http::{header::CONTENT_TYPE, Response};
use wry::WebViewBuilder;

use crate::shell::{ShellHandle, UserEvent};
use crate::state::AppState;

const FIRST_W: f64 = 1040.0;
const FIRST_H: f64 = 680.0;
const LEAST_W: f64 = 560.0;
const LEAST_H: f64 = 420.0;

#[derive(Debug, Clone, Copy)]
struct WorkArea {
    x: f64,
    y: f64,
    w: f64,
    h: f64,
}

fn primary_work_area(event_loop: &tao::event_loop::EventLoop<UserEvent>) -> Option<WorkArea> {
    #[cfg(target_os = "windows")]
    {
        use windows::Win32::Foundation::RECT;
        use windows::Win32::UI::WindowsAndMessaging::{
            SystemParametersInfoW, SPI_GETWORKAREA, SYSTEM_PARAMETERS_INFO_UPDATE_FLAGS,
        };
        let scale = event_loop
            .primary_monitor()
            .map(|m| m.scale_factor())
            .unwrap_or(1.0);
        let mut rc = RECT::default();
        let ok = unsafe {
            SystemParametersInfoW(
                SPI_GETWORKAREA,
                0,
                Some(&mut rc as *mut _ as *mut std::ffi::c_void),
                SYSTEM_PARAMETERS_INFO_UPDATE_FLAGS(0),
            )
            .is_ok()
        };
        if ok && rc.right > rc.left && rc.bottom > rc.top {
            return Some(WorkArea {
                x: rc.left as f64 / scale,
                y: rc.top as f64 / scale,
                w: (rc.right - rc.left) as f64 / scale,
                h: (rc.bottom - rc.top) as f64 / scale,
            });
        }
    }
    event_loop.primary_monitor().map(|m| {
        let scale = m.scale_factor();
        let size = m.size().to_logical::<f64>(scale);
        let pos = m.position().to_logical::<f64>(scale);
        WorkArea {
            x: pos.x,
            y: pos.y,
            w: size.width,
            h: size.height,
        }
    })
}

fn clamp_initial_placement(
    state: &AppState,
    event_loop: &tao::event_loop::EventLoop<UserEvent>,
) -> (LogicalSize<f64>, Option<LogicalPosition<f64>>, bool) {
    let saved_w = state.db.get_setting("win_w").and_then(|s| s.parse::<f64>().ok());
    let saved_h = state.db.get_setting("win_h").and_then(|s| s.parse::<f64>().ok());
    let saved_x = state.db.get_setting("win_x").and_then(|s| s.parse::<f64>().ok());
    let saved_y = state.db.get_setting("win_y").and_then(|s| s.parse::<f64>().ok());
    let saved_max = state
        .db
        .get_setting("win_max")
        .map(|s| s == "true")
        .unwrap_or(false);

    let mut w = saved_w.unwrap_or(FIRST_W).max(LEAST_W);
    let mut h = saved_h.unwrap_or(FIRST_H).max(LEAST_H);

    if let Some(area) = primary_work_area(event_loop) {
        let max_w = (area.w - 16.0).max(LEAST_W.min(area.w));
        let max_h = (area.h - 16.0).max(LEAST_H.min(area.h));
        w = w.min(max_w);
        h = h.min(max_h);

        let pos = match (saved_x, saved_y) {
            (Some(x), Some(y))
                if x + w > area.x + 60.0
                    && x < area.x + area.w - 60.0
                    && y >= area.y - 20.0
                    && y < area.y + area.h - 60.0 =>
            {
                let cx = x.clamp(area.x, (area.x + area.w - w).max(area.x));
                let cy = y.clamp(area.y, (area.y + area.h - h).max(area.y));
                LogicalPosition::new(cx, cy)
            }
            _ => LogicalPosition::new(
                area.x + ((area.w - w) * 0.5).max(0.0),
                area.y + ((area.h - h) * 0.5).max(0.0),
            ),
        };
        return (LogicalSize::new(w, h), Some(pos), saved_max);
    }

    (LogicalSize::new(w, h), None, saved_max)
}

fn save_window_placement(state: &AppState, window: &tao::window::Window) {
    let is_max = window.is_maximized();
    state
        .db
        .set_setting("win_max", if is_max { "true" } else { "false" });
    if !is_max && !window.is_minimized() {
        let scale = window.scale_factor();
        let size = window.inner_size().to_logical::<f64>(scale);
        if size.width >= LEAST_W && size.height >= LEAST_H {
            state.db.set_setting("win_w", &format!("{:.0}", size.width));
            state.db.set_setting("win_h", &format!("{:.0}", size.height));
        }
        if let Ok(pos) = window.outer_position() {
            let lpos = pos.to_logical::<f64>(scale);
            state.db.set_setting("win_x", &format!("{:.0}", lpos.x));
            state.db.set_setting("win_y", &format!("{:.0}", lpos.y));
        }
    }
}

#[cfg(target_os = "windows")]
const MAXIMIZE_SUBCLASS_ID: usize = 0x4348_5253;

#[cfg(target_os = "windows")]
static INITIAL_BG_COLORREF: std::sync::atomic::AtomicU32 =
    std::sync::atomic::AtomicU32::new(0x0000_0000);

#[cfg(target_os = "windows")]
fn windows_prefers_dark() -> bool {
    use windows::Win32::System::Registry::{RegGetValueW, HKEY_CURRENT_USER, RRF_RT_REG_DWORD};
    let subkey: Vec<u16> = "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize\0"
        .encode_utf16()
        .collect();
    let value: Vec<u16> = "AppsUseLightTheme\0".encode_utf16().collect();
    let mut data: u32 = 1;
    let mut size: u32 = std::mem::size_of::<u32>() as u32;
    let status = unsafe {
        RegGetValueW(
            HKEY_CURRENT_USER,
            windows::core::PCWSTR(subkey.as_ptr()),
            windows::core::PCWSTR(value.as_ptr()),
            RRF_RT_REG_DWORD,
            None,
            Some(&mut data as *mut _ as *mut std::ffi::c_void),
            Some(&mut size),
        )
    };
    status.is_ok() && data == 0
}

#[cfg(target_os = "windows")]
fn resolve_initial_bg_colorref(state: &AppState) -> u32 {
    use windows::Win32::Graphics::Gdi::{GetSysColor, COLOR_WINDOW};
    let theme = state.db.get_setting("theme").unwrap_or_default();
    let pure_black = state
        .db
        .get_setting("pure_black")
        .map(|v| v == "true")
        .unwrap_or(false);
    let is_dark = match theme.as_str() {
        "dark" => true,
        "light" => false,
        _ => windows_prefers_dark(),
    };
    if is_dark {
        if pure_black { 0x0000_0000 } else { 0x000D_0D0D }
    } else {
        unsafe { GetSysColor(COLOR_WINDOW) }
    }
}

#[cfg(target_os = "windows")]
fn install_work_area_clamp(hwnd_raw: *mut std::ffi::c_void, bg_colorref: u32) {
    use std::sync::atomic::Ordering;
    use windows::Win32::Foundation::{COLORREF, HWND};
    use windows::Win32::Graphics::Gdi::CreateSolidBrush;
    use windows::Win32::UI::Shell::SetWindowSubclass;
    use windows::Win32::UI::WindowsAndMessaging::{SetClassLongPtrW, GCLP_HBRBACKGROUND};
    INITIAL_BG_COLORREF.store(bg_colorref, Ordering::Relaxed);
    unsafe {
        let hwnd = HWND(hwnd_raw);
        let brush = CreateSolidBrush(COLORREF(bg_colorref));
        let _ = SetClassLongPtrW(hwnd, GCLP_HBRBACKGROUND, brush.0 as isize);
        let _ = SetWindowSubclass(hwnd, Some(work_area_subclass_proc), MAXIMIZE_SUBCLASS_ID, 0);
    }
}

#[cfg(target_os = "windows")]
unsafe extern "system" fn work_area_subclass_proc(
    hwnd: windows::Win32::Foundation::HWND,
    msg: u32,
    wparam: windows::Win32::Foundation::WPARAM,
    lparam: windows::Win32::Foundation::LPARAM,
    _subclass_id: usize,
    _ref_data: usize,
) -> windows::Win32::Foundation::LRESULT {
    use std::sync::atomic::Ordering;
    use windows::Win32::Foundation::{COLORREF, RECT};
    use windows::Win32::Graphics::Gdi::{
        CreateSolidBrush, DeleteObject, FillRect, GetMonitorInfoW, MonitorFromRect, HDC,
        MONITORINFO, MONITOR_DEFAULTTONEAREST,
    };
    use windows::Win32::UI::Shell::DefSubclassProc;
    use windows::Win32::UI::WindowsAndMessaging::{
        GetClientRect, GetWindowLongPtrW, IsZoomed, GWL_STYLE, SWP_NOMOVE, SWP_NOSIZE, WINDOWPOS,
        WM_ERASEBKGND, WM_WINDOWPOSCHANGING, WS_CAPTION,
    };

    if msg == WM_ERASEBKGND {
        let mut rc = RECT::default();
        if GetClientRect(hwnd, &mut rc).is_ok() {
            let color = COLORREF(INITIAL_BG_COLORREF.load(Ordering::Relaxed));
            let brush = CreateSolidBrush(color);
            let _ = FillRect(HDC(wparam.0 as *mut std::ffi::c_void), &rc, brush);
            let _ = DeleteObject(brush.into());
            return windows::Win32::Foundation::LRESULT(1);
        }
    }

    if msg == WM_WINDOWPOSCHANGING
        && IsZoomed(hwnd).as_bool()
        && (GetWindowLongPtrW(hwnd, GWL_STYLE) & WS_CAPTION.0 as isize) == WS_CAPTION.0 as isize
    {
        let pos = &mut *(lparam.0 as *mut WINDOWPOS);
        if (pos.flags.0 & (SWP_NOMOVE.0 | SWP_NOSIZE.0)) == 0 {
            let rect = RECT {
                left: pos.x,
                top: pos.y,
                right: pos.x + pos.cx,
                bottom: pos.y + pos.cy,
            };
            let monitor = MonitorFromRect(&rect, MONITOR_DEFAULTTONEAREST);
            let mut info = MONITORINFO {
                cbSize: std::mem::size_of::<MONITORINFO>() as u32,
                ..Default::default()
            };
            if GetMonitorInfoW(monitor, &mut info).as_bool() {
                let screen = info.rcMonitor;
                let work = info.rcWork;
                let covers = rect.left <= screen.left
                    && rect.top <= screen.top
                    && rect.right >= screen.right
                    && rect.bottom >= screen.bottom;
                if covers {
                    pos.x += work.left - screen.left;
                    pos.y += work.top - screen.top;
                    pos.cx -= (screen.right - screen.left) - (work.right - work.left);
                    pos.cy -= (screen.bottom - screen.top) - (work.bottom - work.top);
                }
            }
        }
    }
    DefSubclassProc(hwnd, msg, wparam, lparam)
}

const IPC_EVENT_SCRIPT: &str = r#"
(() => {
  if (window.__CHORUS_EVENTS__) return;
  const listeners = new Map();
  window.__CHORUS_EVENTS__ = {
    on(event, cb) {
      if (!listeners.has(event)) listeners.set(event, new Set());
      listeners.get(event).add(cb);
      return () => listeners.get(event)?.delete(cb);
    },
    _emit(event, payload) {
      const set = listeners.get(event);
      if (!set) return;
      for (const cb of set) cb(payload);
    }
  };
})();
"#;

fn ui_build_dir() -> PathBuf {
    let manifest_dir = PathBuf::from(env!("CARGO_MANIFEST_DIR"));
    manifest_dir.join("../../ui/build")
}

fn mime_type(path: &Path) -> &'static str {
    match path.extension().and_then(|e| e.to_str()).unwrap_or("") {
        "html" => "text/html; charset=utf-8",
        "js" | "mjs" => "text/javascript; charset=utf-8",
        "css" => "text/css; charset=utf-8",
        "json" => "application/json; charset=utf-8",
        "svg" => "image/svg+xml",
        "png" => "image/png",
        "jpg" | "jpeg" => "image/jpeg",
        "webp" => "image/webp",
        "ico" => "image/x-icon",
        "woff2" => "font/woff2",
        "woff" => "font/woff",
        "wasm" => "application/wasm",
        _ => "application/octet-stream",
    }
}

fn load_window_icon() -> Option<Icon> {
    let bytes = include_bytes!("../icons/128x128.png");
    let img = image::load_from_memory(bytes).ok()?.into_rgba8();
    let (width, height) = img.dimensions();
    Icon::from_rgba(img.into_raw(), width, height).ok()
}

fn main() -> anyhow::Result<()> {
    let runtime = Arc::new(tokio::runtime::Runtime::new()?);
    let build_dir = ui_build_dir();
    let event_loop = EventLoopBuilder::<UserEvent>::with_user_event().build();
    let shell = ShellHandle::new(event_loop.create_proxy());
    let state = Arc::new(AppState::new(shell.clone()));
    {
        let _guard = runtime.enter();
        core::audioproxy::start();
        state.spawn_player_events();
    }

    let (init_size, init_pos, init_max) = clamp_initial_placement(&state, &event_loop);
    let mut window_builder = WindowBuilder::new()
        .with_title("Chorus")
        .with_decorations(false)
        .with_visible(false)
        .with_inner_size(init_size)
        .with_min_inner_size(LogicalSize::new(LEAST_W, LEAST_H));
    if let Some(pos) = init_pos {
        window_builder = window_builder.with_position(pos);
    }
    if init_max {
        window_builder = window_builder.with_maximized(true);
    }
    if let Some(icon) = load_window_icon() {
        window_builder = window_builder.with_window_icon(Some(icon));
    }
    let window = window_builder.build(&event_loop)?;
    #[cfg(target_os = "windows")]
    let initial_bg_rgba = {
        use tao::platform::windows::WindowExtWindows;
        let bg = resolve_initial_bg_colorref(&state);
        install_work_area_clamp(window.hwnd() as *mut std::ffi::c_void, bg);
        (
            (bg & 0xFF) as u8,
            ((bg >> 8) & 0xFF) as u8,
            ((bg >> 16) & 0xFF) as u8,
            255u8,
        )
    };
    #[cfg(not(target_os = "windows"))]
    let initial_bg_rgba = (13u8, 13u8, 13u8, 255u8);

    {
        let reveal_shell = shell.clone();
        runtime.spawn(async move {
            tokio::time::sleep(std::time::Duration::from_millis(4500)).await;
            reveal_shell.send(UserEvent::WindowShow);
        });
    }

    let _tray_icon = {
        let icon_bytes = include_bytes!("../icons/128x128.png");
        image::load_from_memory(icon_bytes).ok().and_then(|img| {
            let rgba = img.into_rgba8();
            let (w, h) = rgba.dimensions();
            let icon = tray_icon::Icon::from_rgba(rgba.into_raw(), w, h).ok()?;
            let menu = tray_icon::menu::Menu::new();
            let show = tray_icon::menu::MenuItem::with_id("show", "Show Chorus", true, None);
            let quit = tray_icon::menu::MenuItem::with_id("quit", "Quit", true, None);
            let _ = menu.append(&show);
            let _ = menu.append(&quit);
            tray_icon::TrayIconBuilder::new()
                .with_menu(Box::new(menu))
                .with_tooltip("Chorus")
                .with_icon(icon)
                .build()
                .ok()
        })
    };
    let tray_shell = shell.clone();
    tray_icon::menu::MenuEvent::set_event_handler(Some(move |ev: tray_icon::menu::MenuEvent| {
        match ev.id.0.as_str() {
            "show" => {
                tray_shell.send(UserEvent::WindowShow);
                tray_shell.send(UserEvent::FocusMain);
            }
            "quit" => {
                tray_shell.shutdown();
            }
            _ => {}
        }
    }));

    let _hotkey_manager = global_hotkey::GlobalHotKeyManager::new().ok();

    #[cfg(target_os = "windows")]
    let _media_session = {
        use tao::platform::windows::WindowExtWindows;
        media::MediaSession::attach(
            window.hwnd() as *mut std::ffi::c_void,
            Arc::clone(&state),
            Arc::clone(&runtime),
        )
    };

    let ipc_rt = Arc::clone(&runtime);
    let ipc_state = Arc::clone(&state);

    let webview = WebViewBuilder::new()
        .with_background_color(initial_bg_rgba)
        .with_initialization_script(IPC_EVENT_SCRIPT)
        .with_asynchronous_custom_protocol("chorus".into(), move |_id, request, responder| {
            let raw_path = request.uri().path().to_string();
            if let Some(cmd) = raw_path.strip_prefix("/__ipc/") {
                if request.method() == "OPTIONS" {
                    let response: Response<std::borrow::Cow<'static, [u8]>> = Response::builder()
                        .status(204)
                        .header("access-control-allow-origin", "*")
                        .header("access-control-allow-methods", "POST, OPTIONS")
                        .header("access-control-allow-headers", "content-type")
                        .body(Vec::new().into())
                        .unwrap();
                    responder.respond(response);
                    return;
                }
                let cmd = cmd.to_string();
                let args: serde_json::Value = serde_json::from_slice(request.body())
                    .unwrap_or_else(|_| serde_json::json!({}));
                let rt_state = Arc::clone(&ipc_state);
                ipc_rt.spawn(async move {
                    let response: Response<std::borrow::Cow<'static, [u8]>> =
                        match commands::dispatch(rt_state, &cmd, args).await {
                            Ok(data) => {
                                let body =
                                    serde_json::to_vec(&data).unwrap_or_else(|_| b"null".to_vec());
                                Response::builder()
                                    .status(200)
                                    .header(CONTENT_TYPE, "application/json; charset=utf-8")
                                    .header("access-control-allow-origin", "*")
                                    .body(body.into())
                                    .unwrap()
                            }
                            Err(err) => Response::builder()
                                .status(500)
                                .header(CONTENT_TYPE, "text/plain; charset=utf-8")
                                .header("access-control-allow-origin", "*")
                                .body(err.into_bytes().into())
                                .unwrap(),
                        };
                    responder.respond(response);
                });
                return;
            }

            let rel = raw_path.trim_start_matches('/');
            let mut file_path = if rel.is_empty() {
                build_dir.join("index.html")
            } else {
                build_dir.join(rel)
            };

            if !file_path.exists() || file_path.is_dir() {
                file_path = build_dir.join("index.html");
            }

            let response: Response<std::borrow::Cow<'static, [u8]>> = match fs::read(&file_path) {
                Ok(bytes) => Response::builder()
                    .status(200)
                    .header(CONTENT_TYPE, mime_type(&file_path))
                    .body(bytes.into())
                    .unwrap(),
                Err(_) => Response::builder()
                    .status(404)
                    .body(Vec::new().into())
                    .unwrap(),
            };
            responder.respond(response);
        })
        .with_url(
            std::env::var("CHORUS_DEV_URL")
                .unwrap_or_else(|_| "chorus://localhost/".to_string()),
        )
        .build(&window)?;

    window.set_visible(true);

    let mut mini_window: Option<(tao::window::Window, wry::WebView)> = None;
    let base_url = std::env::var("CHORUS_DEV_URL")
        .unwrap_or_else(|_| "chorus://localhost/".to_string());

    event_loop.run(move |event, event_loop_target, control_flow| {
        *control_flow = ControlFlow::Wait;

        match event {
            Event::NewEvents(StartCause::Init) => {}
            Event::UserEvent(UserEvent::Emit { event, payload }) => {
                let event_json = serde_json::to_string(&event).unwrap_or_else(|_| "\"\"".into());
                let js = format!("window.__CHORUS_EVENTS__._emit({event_json}, {payload});");
                let _ = webview.evaluate_script(&js);
            }
            Event::UserEvent(UserEvent::WindowMinimize) => {
                window.set_minimized(true);
            }
            Event::UserEvent(UserEvent::WindowMaximize) => {
                window.set_maximized(true);
            }
            Event::UserEvent(UserEvent::WindowUnmaximize) => {
                window.set_maximized(false);
            }
            Event::UserEvent(UserEvent::WindowToggleMaximize) => {
                window.set_maximized(!window.is_maximized());
            }
            Event::UserEvent(UserEvent::WindowClose) => {
                save_window_placement(&state, &window);
                *control_flow = ControlFlow::Exit;
            }
            Event::UserEvent(UserEvent::WindowHide) => {
                window.set_visible(false);
            }
            Event::UserEvent(UserEvent::WindowShow) => {
                window.set_visible(true);
            }
            Event::UserEvent(UserEvent::FocusMain) => {
                window.set_focus();
            }
            Event::UserEvent(UserEvent::WindowSetTitle(title)) => {
                window.set_title(&title);
            }
            Event::UserEvent(UserEvent::WindowSetFullscreen(fs)) => {
                window.set_fullscreen(if fs {
                    Some(Fullscreen::Borderless(None))
                } else {
                    None
                });
            }
            Event::UserEvent(UserEvent::WindowStartDragging) => {
                let _ = window.drag_window();
            }
            Event::UserEvent(UserEvent::WindowStartResizeDragging(dir)) => {
                use tao::window::ResizeDirection;
                let rd = match dir.as_str() {
                    "North" | "n" => Some(ResizeDirection::North),
                    "South" | "s" => Some(ResizeDirection::South),
                    "East" | "e" => Some(ResizeDirection::East),
                    "West" | "w" => Some(ResizeDirection::West),
                    "NorthEast" | "ne" => Some(ResizeDirection::NorthEast),
                    "NorthWest" | "nw" => Some(ResizeDirection::NorthWest),
                    "SouthEast" | "se" => Some(ResizeDirection::SouthEast),
                    "SouthWest" | "sw" => Some(ResizeDirection::SouthWest),
                    _ => None,
                };
                if let Some(d) = rd {
                    let _ = window.drag_resize_window(d);
                }
            }
            Event::UserEvent(UserEvent::WebViewSetZoom(factor)) => {
                let _ = webview.zoom(factor);
            }
            Event::UserEvent(UserEvent::OpenMini) => {
                if let Some((w, _)) = &mini_window {
                    w.set_focus();
                } else if let Ok(w) = WindowBuilder::new()
                    .with_title("Chorus Mini")
                    .with_decorations(false)
                    .with_always_on_top(true)
                    .with_inner_size(LogicalSize::new(360.0, 128.0))
                    .with_min_inner_size(LogicalSize::new(280.0, 96.0))
                    .build(event_loop_target)
                {
                    let mini_url = if base_url.contains('?') {
                        format!("{base_url}&mini=1")
                    } else {
                        format!("{base_url}?mini=1")
                    };
                    if let Ok(wv) = WebViewBuilder::new()
                        .with_background_color((10, 10, 10, 255))
                        .with_initialization_script(IPC_EVENT_SCRIPT)
                        .with_url(mini_url)
                        .build(&w)
                    {
                        mini_window = Some((w, wv));
                    }
                }
            }
            Event::UserEvent(UserEvent::CloseMini) => {
                mini_window = None;
            }
            Event::UserEvent(UserEvent::SetMiniCompact(compact)) => {
                if let Some((w, _)) = &mini_window {
                    let h = if compact { 96.0 } else { 180.0 };
                    w.set_inner_size(LogicalSize::new(360.0, h));
                }
            }
            Event::UserEvent(UserEvent::Shutdown) => {
                save_window_placement(&state, &window);
                mini_window = None;
                *control_flow = ControlFlow::Exit;
            }
            Event::WindowEvent {
                window_id,
                event: WindowEvent::Resized(_) | WindowEvent::Moved(_),
                ..
            } if window_id == window.id() => {
                let is_max = window.is_maximized();
                state.set_maximized(is_max);
                shell.emit("window:resized", &serde_json::json!({ "maximized": is_max }));
                save_window_placement(&state, &window);
            }
            Event::WindowEvent {
                window_id,
                event: WindowEvent::CloseRequested,
                ..
            } => {
                if mini_window.as_ref().map(|(w, _)| w.id()) == Some(window_id) {
                    mini_window = None;
                } else {
                    save_window_placement(&state, &window);
                    mini_window = None;
                    *control_flow = ControlFlow::Exit;
                }
            }
            _ => {}
        }
    });
}
