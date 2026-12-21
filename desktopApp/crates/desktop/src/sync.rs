//! Cross-platform (Windows, macOS, Linux) Chorus Sync client: Listen Together & Device Link.
//!
//! Speaks `listen-protocol` JSON over WebSocket to the Chorus Cloudflare sync server
//! (`sync-server/`), with zero login required. Never connects to any third-party/Limusic server:
//! if `DEFAULT_SERVER` is empty, users supply their own `wss://...` URL in Settings.

use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use base64::Engine as _;
use futures_util::{SinkExt, StreamExt};
use listen_protocol::{
    ClientMessage, Playback, PlaybackKind, RemoteAction, RoomState, ServerMessage, Suggestion,
    Track, User,
};
use rand::RngCore;
use serde::{Deserialize, Serialize};
use tokio::sync::mpsc;
use tokio_tungstenite::tungstenite::Message;

use crate::shell::ShellHandle;

/// Deployed Chorus Sync Cloudflare Worker URL (Windows, macOS, Linux, Android, future iOS).
pub const DEFAULT_SERVER: &str = "wss://chorus-sync.chorus-music.workers.dev/ws";

pub fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub fn normalize_ws_url(raw: &str) -> String {
    let mut url = raw.trim().to_string();
    if url.is_empty() {
        return String::new();
    }
    if !url.starts_with("wss://") && !url.starts_with("ws://") {
        url = format!("wss://{url}");
    }
    let after_scheme = url
        .strip_prefix("wss://")
        .or_else(|| url.strip_prefix("ws://"))
        .unwrap_or(&url);
    if !after_scheme.contains('/') {
        url.push_str("/ws");
    }
    url
}

pub fn parse_invite(raw: &str) -> (String, String) {
    let s = raw.trim();
    if let Some(at) = s.rfind('@') {
        let code = s[..at].trim().to_uppercase();
        let server = normalize_ws_url(&s[at + 1..]);
        (server, code)
    } else {
        (String::new(), s.to_uppercase())
    }
}

pub fn random_secret() -> String {
    let mut bytes = [0u8; 32];
    rand::thread_rng().fill_bytes(&mut bytes);
    base64::engine::general_purpose::URL_SAFE_NO_PAD.encode(bytes)
}

pub fn random_device_id() -> String {
    let mut bytes = [0u8; 16];
    rand::thread_rng().fill_bytes(&mut bytes);
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    format!(
        "{:02x}{:02x}{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}{:02x}{:02x}{:02x}{:02x}",
        bytes[0], bytes[1], bytes[2], bytes[3],
        bytes[4], bytes[5], bytes[6], bytes[7],
        bytes[8], bytes[9], bytes[10], bytes[11],
        bytes[12], bytes[13], bytes[14], bytes[15]
    )
}

pub fn default_device_name() -> String {
    if let Ok(h) = std::env::var("COMPUTERNAME").or_else(|_| std::env::var("HOSTNAME")) {
        let trimmed = h.trim();
        if !trimmed.is_empty() {
            return trimmed.to_string();
        }
    }
    #[cfg(target_os = "macos")]
    return "Mac Desktop".to_string();
    #[cfg(target_os = "windows")]
    return "Windows Desktop".to_string();
    #[cfg(target_os = "linux")]
    return "Linux Desktop".to_string();
    #[cfg(not(any(target_os = "macos", target_os = "windows", target_os = "linux")))]
    return "Chorus Desktop".to_string();
}

fn ensure_rustls_provider() {
    let _ = rustls::crypto::ring::default_provider().install_default();
}

// ---------------------------------------------------------------------------
// UI snapshot shapes matching `desktopApp/ui/src/lib/api.ts`
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LtPendingJoin {
    pub user_id: String,
    pub username: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub avatar: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LtUserSnapshot {
    pub user_id: String,
    pub username: String,
    pub is_host: bool,
    pub is_connected: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub avatar: Option<String>,
}

impl From<&User> for LtUserSnapshot {
    fn from(u: &User) -> Self {
        Self {
            user_id: u.user_id.clone(),
            username: u.username.clone(),
            is_host: u.is_host,
            is_connected: u.is_connected,
            avatar: u.avatar.clone(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LtSnapshot {
    pub status: String, // "disconnected" | "connecting" | "connected"
    pub role: String,   // "none" | "host" | "guest"
    pub requesting: bool,
    pub error: Option<String>,
    pub room_code: Option<String>,
    pub my_id: Option<String>,
    pub server_url: String,
    pub default_server_url: String,
    pub require_approval: bool,
    pub users: Vec<LtUserSnapshot>,
    pub current_track: Option<Track>,
    pub queue: Vec<Track>,
    pub pending_joins: Vec<LtPendingJoin>,
    pub suggestions: Vec<Suggestion>,
}

impl Default for LtSnapshot {
    fn default() -> Self {
        Self {
            status: "disconnected".into(),
            role: "none".into(),
            requesting: false,
            error: None,
            room_code: None,
            my_id: None,
            server_url: String::new(),
            default_server_url: DEFAULT_SERVER.to_string(),
            require_approval: true,
            users: Vec::new(),
            current_track: None,
            queue: Vec::new(),
            pending_joins: Vec::new(),
            suggestions: Vec::new(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LinkDeviceSnapshot {
    pub id: String,
    pub name: String,
    pub online: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LinkPairingSnapshot {
    pub code: String,
    pub expires_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LinkPlayerSnapshot {
    pub id: String,
    pub name: String,
    pub online: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LinkSnapshot {
    pub status: String, // "off" | "connecting" | "connected" | "unsupported"
    pub error: Option<String>,
    pub server: String,
    pub self_name: String,
    pub pairing: Option<LinkPairingSnapshot>,
    pub devices: Vec<LinkDeviceSnapshot>,
    pub player: Option<LinkPlayerSnapshot>,
    pub track: Option<Track>,
    pub is_playing: bool,
    pub remote: bool,
}

impl Default for LinkSnapshot {
    fn default() -> Self {
        Self {
            status: "off".into(),
            error: None,
            server: String::new(),
            self_name: default_device_name(),
            pairing: None,
            devices: Vec::new(),
            player: None,
            track: None,
            is_playing: false,
            remote: false,
        }
    }
}

// ---------------------------------------------------------------------------
// Listen Together session
// ---------------------------------------------------------------------------

#[derive(Default)]
struct LtInner {
    snap: LtSnapshot,
    room: RoomState,
    session_token: Option<String>,
    tx: Option<mpsc::UnboundedSender<ClientMessage>>,
    generation: u64,
}

pub struct LtSession {
    inner: Arc<Mutex<LtInner>>,
    shell: ShellHandle,
}

impl LtSession {
    pub fn new(shell: ShellHandle, server_url: String) -> Self {
        let mut inner = LtInner::default();
        inner.snap.server_url = normalize_ws_url(&server_url);
        Self {
            inner: Arc::new(Mutex::new(inner)),
            shell,
        }
    }

    pub fn snapshot(&self) -> LtSnapshot {
        self.inner.lock().unwrap().snap.clone()
    }

    pub fn set_server_url(&self, url: &str) {
        let norm = normalize_ws_url(url);
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.snap.server_url = norm;
            inner.snap.clone()
        };
        self.shell.emit("lt-state", &snap);
    }

    fn effective_url(&self, override_url: &str) -> String {
        let u = normalize_ws_url(override_url);
        if !u.is_empty() {
            return u;
        }
        let saved = self.inner.lock().unwrap().snap.server_url.clone();
        if !saved.is_empty() {
            return saved;
        }
        DEFAULT_SERVER.to_string()
    }

    pub fn create_room(&self, username: String, avatar: Option<String>, require_approval: bool) {
        let url = self.effective_url("");
        if url.is_empty() {
            self.set_error("Set a Chorus Sync server URL in Settings first.");
            return;
        }
        let gen = self.reset_for_connect("host", false, &url, require_approval);
        let hello = ClientMessage::CreateRoom {
            username: if username.trim().is_empty() {
                "Host".into()
            } else {
                username.trim().to_string()
            },
            avatar: avatar.filter(|a| !a.trim().is_empty()),
            require_approval,
        };
        self.spawn_socket(url, hello, gen);
    }

    pub fn join_room(&self, raw_code: String, username: String, avatar: Option<String>) {
        let (invite_server, code) = parse_invite(&raw_code);
        let url = self.effective_url(&invite_server);
        if url.is_empty() {
            self.set_error("Set a Chorus Sync server URL in Settings first.");
            return;
        }
        if code.is_empty() {
            self.set_error("Enter a room code.");
            return;
        }
        let gen = self.reset_for_connect("guest", true, &url, true);
        let hello = ClientMessage::JoinRoom {
            room_code: code,
            username: if username.trim().is_empty() {
                "Listener".into()
            } else {
                username.trim().to_string()
            },
            avatar: avatar.filter(|a| !a.trim().is_empty()),
        };
        self.spawn_socket(url, hello, gen);
    }

    pub fn leave(&self) {
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.generation += 1;
            if let Some(tx) = inner.tx.take() {
                let _ = tx.send(ClientMessage::LeaveRoom);
            }
            inner.session_token = None;
            inner.room = RoomState::default();
            let server_url = inner.snap.server_url.clone();
            inner.snap = LtSnapshot {
                server_url,
                ..LtSnapshot::default()
            };
            inner.snap.clone()
        };
        self.shell.emit("lt-state", &snap);
    }

    pub fn send(&self, msg: ClientMessage) {
        if let Some(tx) = self.inner.lock().unwrap().tx.clone() {
            let _ = tx.send(msg);
        }
    }

    pub fn approve_join(&self, user_id: &str) {
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.snap.pending_joins.retain(|p| p.user_id != user_id);
            inner.snap.clone()
        };
        self.shell.emit("lt-state", &snap);
        self.send(ClientMessage::ApproveJoin { user_id: user_id.into() });
    }

    pub fn reject_join(&self, user_id: &str) {
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.snap.pending_joins.retain(|p| p.user_id != user_id);
            inner.snap.clone()
        };
        self.shell.emit("lt-state", &snap);
        self.send(ClientMessage::RejectJoin { user_id: user_id.into() });
    }

    pub fn approve_suggestion(&self, id: &str) {
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.snap.suggestions.retain(|s| s.id != id);
            inner.snap.clone()
        };
        self.shell.emit("lt-state", &snap);
        self.send(ClientMessage::ApproveSuggestion { id: id.into() });
    }

    pub fn reject_suggestion(&self, id: &str) {
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.snap.suggestions.retain(|s| s.id != id);
            inner.snap.clone()
        };
        self.shell.emit("lt-state", &snap);
        self.send(ClientMessage::RejectSuggestion { id: id.into() });
    }

    pub fn set_require_approval(&self, on: bool) {
        self.send(ClientMessage::SetRequireApproval { require_approval: on });
    }

    pub fn kick(&self, user_id: &str) {
        self.send(ClientMessage::KickUser { user_id: user_id.into() });
    }

    pub fn transfer_host(&self, user_id: &str) {
        self.send(ClientMessage::TransferHost { user_id: user_id.into() });
    }

    pub fn request_sync(&self) {
        self.send(ClientMessage::RequestSync);
    }

    pub fn broadcast_playback(&self, p: Playback) {
        let is_host = self.inner.lock().unwrap().snap.role == "host";
        if is_host {
            self.send(ClientMessage::Playback(p));
        }
    }

    fn set_error(&self, msg: &str) {
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.snap.error = Some(msg.to_string());
            inner.snap.status = "disconnected".into();
            inner.snap.clone()
        };
        self.shell.emit("lt-state", &snap);
    }

    fn reset_for_connect(&self, role: &str, requesting: bool, url: &str, require_approval: bool) -> u64 {
        let (gen, snap) = {
            let mut inner = self.inner.lock().unwrap();
            inner.generation += 1;
            inner.tx = None;
            inner.session_token = None;
            inner.snap.status = "connecting".into();
            inner.snap.role = role.into();
            inner.snap.requesting = requesting;
            inner.snap.error = None;
            inner.snap.server_url = url.to_string();
            inner.snap.require_approval = require_approval;
            inner.snap.pending_joins.clear();
            inner.snap.suggestions.clear();
            (inner.generation, inner.snap.clone())
        };
        self.shell.emit("lt-state", &snap);
        gen
    }

    fn spawn_socket(&self, url: String, hello: ClientMessage, gen: u64) {
        ensure_rustls_provider();
        let inner = self.inner.clone();
        let shell = self.shell.clone();

        tokio::spawn(async move {
            let mut attempt = 0u32;
            loop {
                if inner.lock().unwrap().generation != gen {
                    break;
                }
                let connect = tokio_tungstenite::connect_async(&url).await;
                let Ok((ws, _)) = connect else {
                    let err_msg = connect.err().map(|e| e.to_string()).unwrap_or_default();
                    let snap = {
                        let mut st = inner.lock().unwrap();
                        if st.generation != gen {
                            break;
                        }
                        st.snap.status = "disconnected".into();
                        st.snap.error = Some(err_msg);
                        st.snap.clone()
                    };
                    shell.emit("lt-state", &snap);
                    attempt = (attempt + 1).min(4);
                    tokio::time::sleep(Duration::from_secs(1 << attempt)).await;
                    continue;
                };

                let (mut sink, mut stream) = ws.split();
                let (tx, mut rx) = mpsc::unbounded_channel::<ClientMessage>();
                let first = {
                    let mut st = inner.lock().unwrap();
                    if st.generation != gen {
                        break;
                    }
                    st.tx = Some(tx.clone());
                    st.session_token
                        .clone()
                        .map(|t| ClientMessage::Reconnect { session_token: t })
                        .unwrap_or_else(|| hello.clone())
                };
                if sink.send(Message::Text(first.to_json())).await.is_err() {
                    continue;
                }
                attempt = 0;

                let mut ping = tokio::time::interval(Duration::from_secs(25));
                loop {
                    tokio::select! {
                        _ = ping.tick() => {
                            if sink.send(Message::Text(ClientMessage::Ping.to_json())).await.is_err() {
                                break;
                            }
                        }
                        Some(out) = rx.recv() => {
                            if sink.send(Message::Text(out.to_json())).await.is_err() {
                                break;
                            }
                        }
                        msg = stream.next() => {
                            match msg {
                                Some(Ok(Message::Text(text))) => {
                                    if let Ok(parsed) = serde_json::from_str::<ServerMessage>(&text) {
                                        let stop = apply_lt_server_msg(&inner, &shell, gen, parsed);
                                        if stop {
                                            return;
                                        }
                                    }
                                }
                                Some(Ok(Message::Close(_))) | Some(Err(_)) | None => break,
                                _ => {}
                            }
                        }
                    }
                }
                if inner.lock().unwrap().generation != gen {
                    break;
                }
                tokio::time::sleep(Duration::from_secs(2)).await;
            }
        });
    }
}

fn apply_lt_server_msg(
    inner: &Arc<Mutex<LtInner>>,
    shell: &ShellHandle,
    gen: u64,
    msg: ServerMessage,
) -> bool {
    let mut stop = false;
    let snap = {
        let mut st = inner.lock().unwrap();
        if st.generation != gen {
            return true;
        }
        match msg {
            ServerMessage::RoomCreated { user_id, session_token, state, .. }
            | ServerMessage::JoinApproved { user_id, session_token, state } => {
                st.session_token = Some(session_token);
                st.snap.my_id = Some(user_id);
                st.snap.status = "connected".into();
                st.snap.requesting = false;
                st.snap.error = None;
                sync_room_into_lt(&mut st, state);
            }
            ServerMessage::JoinRejected { reason } => {
                st.snap.status = "disconnected".into();
                st.snap.role = "none".into();
                st.snap.requesting = false;
                st.snap.error = Some(reason);
                stop = true;
            }
            ServerMessage::Reconnected { user_id, state, .. } => {
                st.snap.my_id = Some(user_id);
                st.snap.status = "connected".into();
                st.snap.requesting = false;
                st.snap.error = None;
                sync_room_into_lt(&mut st, state);
            }
            ServerMessage::JoinRequest { user_id, username, avatar } => {
                st.snap.pending_joins.retain(|p| p.user_id != user_id);
                st.snap.pending_joins.push(LtPendingJoin { user_id, username, avatar });
            }
            ServerMessage::UserJoined { user } => {
                st.room.users.retain(|u| u.user_id != user.user_id);
                st.room.users.push(user);
                st.snap.users = st.room.users.iter().map(LtUserSnapshot::from).collect();
            }
            ServerMessage::UserLeft { user_id } => {
                st.room.users.retain(|u| u.user_id != user_id);
                st.snap.users = st.room.users.iter().map(LtUserSnapshot::from).collect();
            }
            ServerMessage::UserDisconnected { user_id } => {
                for u in &mut st.room.users {
                    if u.user_id == user_id {
                        u.is_connected = false;
                    }
                }
                st.snap.users = st.room.users.iter().map(LtUserSnapshot::from).collect();
            }
            ServerMessage::UserReconnected { user_id } => {
                for u in &mut st.room.users {
                    if u.user_id == user_id {
                        u.is_connected = true;
                    }
                }
                st.snap.users = st.room.users.iter().map(LtUserSnapshot::from).collect();
            }
            ServerMessage::HostChanged { host_id } => {
                st.room.host_id = host_id.clone();
                for u in &mut st.room.users {
                    u.is_host = u.user_id == host_id;
                }
                st.snap.users = st.room.users.iter().map(LtUserSnapshot::from).collect();
                st.snap.role = if st.snap.my_id.as_deref() == Some(host_id.as_str()) {
                    "host".into()
                } else {
                    "guest".into()
                };
            }
            ServerMessage::SyncState { state } => sync_room_into_lt(&mut st, state),
            ServerMessage::SyncPlayback(p) => {
                match p.kind {
                    PlaybackKind::ChangeTrack => {
                        st.room.current_track = p.track.clone();
                        st.snap.current_track = p.track.clone();
                        if let Some(q) = p.queue.clone() {
                            st.room.queue = q.clone();
                            st.snap.queue = q;
                        }
                    }
                    PlaybackKind::SyncQueue => {
                        if let Some(q) = p.queue.clone() {
                            st.room.queue = q.clone();
                            st.snap.queue = q;
                        }
                    }
                    _ => {}
                }
                if st.snap.role == "guest" {
                    shell.emit("lt-sync-playback", &p);
                }
            }
            ServerMessage::SuggestionReceived { suggestion } => {
                st.snap.suggestions.retain(|s| s.id != suggestion.id);
                st.snap.suggestions.push(suggestion);
            }
            ServerMessage::SuggestionApproved { id }
            | ServerMessage::SuggestionRejected { id, .. } => {
                st.snap.suggestions.retain(|s| s.id != id);
            }
            ServerMessage::Kicked { reason } => {
                st.session_token = None;
                st.snap.status = "disconnected".into();
                st.snap.role = "none".into();
                st.snap.error = Some(reason);
                stop = true;
            }
            ServerMessage::Error { message, .. } => {
                st.snap.error = Some(message);
            }
            _ => return false,
        }
        st.snap.clone()
    };
    shell.emit("lt-state", &snap);
    stop
}

fn sync_room_into_lt(st: &mut LtInner, room: RoomState) {
    st.snap.room_code = if room.room_code.is_empty() {
        None
    } else {
        Some(room.room_code.clone())
    };
    st.snap.require_approval = room.require_approval;
    st.snap.users = room.users.iter().map(LtUserSnapshot::from).collect();
    st.snap.current_track = room.current_track.clone();
    st.snap.queue = room.queue.clone();
    if let Some(my_id) = st.snap.my_id.as_deref() {
        st.snap.role = if room.host_id == my_id {
            "host".into()
        } else {
            "guest".into()
        };
    }
    st.room = room;
}

// ---------------------------------------------------------------------------
// Device Link session
// ---------------------------------------------------------------------------

#[derive(Default)]
struct LinkInner {
    snap: LinkSnapshot,
    secret: Option<String>,
    device_id: String,
    want_pair: bool,
    tx: Option<mpsc::UnboundedSender<ClientMessage>>,
    generation: u64,
}

pub struct LinkSession {
    inner: Arc<Mutex<LinkInner>>,
    shell: ShellHandle,
}

impl LinkSession {
    pub fn new(shell: ShellHandle, server_url: String, device_id: String, device_name: String) -> Self {
        let mut inner = LinkInner::default();
        inner.device_id = device_id;
        inner.snap.server = normalize_ws_url(&server_url);
        inner.snap.self_name = device_name;
        Self {
            inner: Arc::new(Mutex::new(inner)),
            shell,
        }
    }

    pub fn snapshot(&self) -> LinkSnapshot {
        self.inner.lock().unwrap().snap.clone()
    }

    pub fn set_server_url(&self, url: &str) {
        let norm = normalize_ws_url(url);
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.snap.server = norm;
            inner.snap.clone()
        };
        self.shell.emit("link-state", &snap);
    }

    pub fn set_self_name(&self, name: &str) {
        let clean = name.trim();
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.snap.self_name = if clean.is_empty() {
                default_device_name()
            } else {
                clean.to_string()
            };
            inner.snap.clone()
        };
        self.shell.emit("link-state", &snap);
    }

    fn effective_url(&self, override_url: &str) -> String {
        let u = normalize_ws_url(override_url);
        if !u.is_empty() {
            return u;
        }
        let saved = self.inner.lock().unwrap().snap.server.clone();
        if !saved.is_empty() {
            return saved;
        }
        DEFAULT_SERVER.to_string()
    }

    pub fn connect_with_secret(&self, secret: String, server_url: &str) {
        let url = self.effective_url(server_url);
        if url.is_empty() || secret.len() < 16 {
            return;
        }
        let (gen, device_id, name, snap) = {
            let mut inner = self.inner.lock().unwrap();
            inner.generation += 1;
            inner.secret = Some(secret.clone());
            inner.snap.server = url.clone();
            inner.snap.status = "connecting".into();
            inner.snap.error = None;
            (inner.generation, inner.device_id.clone(), inner.snap.self_name.clone(), inner.snap.clone())
        };
        self.shell.emit("link-state", &snap);
        self.spawn_socket(url, secret, device_id, name, gen);
    }

    pub fn start_pairing(&self) -> Option<String> {
        let url = self.effective_url("");
        if url.is_empty() {
            let snap = {
                let mut inner = self.inner.lock().unwrap();
                inner.snap.error = Some("Set a Chorus Sync server URL in Settings first.".into());
                inner.snap.clone()
            };
            self.shell.emit("link-state", &snap);
            return None;
        }
        let (existing_tx, existing_secret) = {
            let mut inner = self.inner.lock().unwrap();
            inner.want_pair = true;
            inner.snap.error = None;
            (inner.tx.clone(), inner.secret.clone())
        };
        if let (Some(tx), Some(_)) = (existing_tx, existing_secret) {
            let _ = tx.send(ClientMessage::PairStart);
            self.inner.lock().unwrap().want_pair = false;
            return None;
        }
        let secret = random_secret();
        self.connect_with_secret(secret.clone(), &url);
        Some(secret)
    }

    pub fn claim_pairing(&self, raw_code: &str, on_secret: impl Fn(String, String) + Send + 'static) {
        let (invite_server, code) = parse_invite(raw_code);
        let url = self.effective_url(&invite_server);
        if url.is_empty() {
            let snap = {
                let mut inner = self.inner.lock().unwrap();
                inner.snap.error = Some("Set a Chorus Sync server URL in Settings first.".into());
                inner.snap.clone()
            };
            self.shell.emit("link-state", &snap);
            return;
        }
        if code.is_empty() {
            return;
        }
        ensure_rustls_provider();
        let inner = self.inner.clone();
        let shell = self.shell.clone();

        tokio::spawn(async move {
            let Ok((ws, _)) = tokio_tungstenite::connect_async(&url).await else {
                let snap = {
                    let mut st = inner.lock().unwrap();
                    st.snap.error = Some("Could not reach Chorus Sync server.".into());
                    st.snap.clone()
                };
                shell.emit("link-state", &snap);
                return;
            };
            let (mut sink, mut stream) = ws.split();
            let _ = sink
                .send(Message::Text(ClientMessage::PairClaim { code }.to_json()))
                .await;
            while let Some(Ok(Message::Text(text))) = stream.next().await {
                if let Ok(msg) = serde_json::from_str::<ServerMessage>(&text) {
                    match msg {
                        ServerMessage::Paired { secret } => {
                            on_secret(secret.clone(), url.clone());
                            let (gen, device_id, name, snap) = {
                                let mut st = inner.lock().unwrap();
                                st.generation += 1;
                                st.secret = Some(secret.clone());
                                st.snap.server = url.clone();
                                st.snap.status = "connecting".into();
                                st.snap.error = None;
                                (st.generation, st.device_id.clone(), st.snap.self_name.clone(), st.snap.clone())
                            };
                            shell.emit("link-state", &snap);
                            spawn_link_socket(inner, shell, url, secret, device_id, name, gen);
                            return;
                        }
                        ServerMessage::Error { message, .. } => {
                            let snap = {
                                let mut st = inner.lock().unwrap();
                                st.snap.error = Some(message);
                                st.snap.clone()
                            };
                            shell.emit("link-state", &snap);
                            return;
                        }
                        _ => {}
                    }
                }
            }
        });
    }

    pub fn cancel_pairing(&self) {
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.want_pair = false;
            inner.snap.pairing = None;
            inner.snap.clone()
        };
        self.shell.emit("link-state", &snap);
    }

    pub fn forget(&self) {
        let snap = {
            let mut inner = self.inner.lock().unwrap();
            inner.generation += 1;
            inner.secret = None;
            inner.want_pair = false;
            inner.tx = None;
            let server = inner.snap.server.clone();
            let self_name = inner.snap.self_name.clone();
            inner.snap = LinkSnapshot {
                server,
                self_name,
                ..LinkSnapshot::default()
            };
            inner.snap.clone()
        };
        self.shell.emit("link-state", &snap);
    }

    pub fn send_remote(&self, action: RemoteAction, to: Option<String>) {
        if let Some(tx) = self.inner.lock().unwrap().tx.clone() {
            if let Ok(val) = serde_json::to_value(action) {
                let _ = tx.send(ClientMessage::Remote { action: val, to });
            }
        }
    }

    pub fn play_on(&self, device_id: &str) {
        if !device_id.is_empty() {
            self.send_remote(RemoteAction::TakeOver, Some(device_id.to_string()));
        }
    }

    pub fn publish_playback(&self, p: Playback) {
        let (tx, is_connected, is_player) = {
            let inner = self.inner.lock().unwrap();
            let is_connected = inner.snap.status == "connected";
            let is_player = inner
                .snap
                .player
                .as_ref()
                .map(|pl| pl.id == inner.device_id)
                .unwrap_or(false);
            (inner.tx.clone(), is_connected, is_player)
        };
        if !is_connected {
            return;
        }
        let allow_takeover = p.kind == PlaybackKind::ChangeTrack && p.playing;
        if !is_player && !allow_takeover {
            return;
        }
        if let Some(tx) = tx {
            let _ = tx.send(ClientMessage::Playback(p));
        }
    }

    fn spawn_socket(&self, url: String, secret: String, device_id: String, name: String, gen: u64) {
        spawn_link_socket(self.inner.clone(), self.shell.clone(), url, secret, device_id, name, gen);
    }
}

fn spawn_link_socket(
    inner: Arc<Mutex<LinkInner>>,
    shell: ShellHandle,
    url: String,
    secret: String,
    device_id: String,
    name: String,
    gen: u64,
) {
    ensure_rustls_provider();
    tokio::spawn(async move {
        let mut attempt = 0u32;
        loop {
            if inner.lock().unwrap().generation != gen {
                break;
            }
            let Ok((ws, _)) = tokio_tungstenite::connect_async(&url).await else {
                let snap = {
                    let mut st = inner.lock().unwrap();
                    if st.generation != gen {
                        break;
                    }
                    st.snap.status = "connecting".into();
                    st.snap.clone()
                };
                shell.emit("link-state", &snap);
                attempt = (attempt + 1).min(4);
                tokio::time::sleep(Duration::from_secs(1 << attempt)).await;
                continue;
            };

            let (mut sink, mut stream) = ws.split();
            let (tx, mut rx) = mpsc::unbounded_channel::<ClientMessage>();
            inner.lock().unwrap().tx = Some(tx);

            let hello = ClientMessage::JoinLink {
                secret: secret.clone(),
                device_id: device_id.clone(),
                name: name.clone(),
            };
            if sink.send(Message::Text(hello.to_json())).await.is_err() {
                continue;
            }
            attempt = 0;

            let mut ping = tokio::time::interval(Duration::from_secs(25));
            loop {
                tokio::select! {
                    _ = ping.tick() => {
                        if sink.send(Message::Text(ClientMessage::Ping.to_json())).await.is_err() {
                            break;
                        }
                    }
                    Some(out) = rx.recv() => {
                        if sink.send(Message::Text(out.to_json())).await.is_err() {
                            break;
                        }
                    }
                    msg = stream.next() => {
                        match msg {
                            Some(Ok(Message::Text(text))) => {
                                if let Ok(parsed) = serde_json::from_str::<ServerMessage>(&text) {
                                    apply_link_server_msg(&inner, &shell, gen, parsed);
                                }
                            }
                            Some(Ok(Message::Close(_))) | Some(Err(_)) | None => break,
                            _ => {}
                        }
                    }
                }
            }
            if inner.lock().unwrap().generation != gen {
                break;
            }
            tokio::time::sleep(Duration::from_secs(2)).await;
        }
    });
}

fn apply_link_server_msg(
    inner: &Arc<Mutex<LinkInner>>,
    shell: &ShellHandle,
    gen: u64,
    msg: ServerMessage,
) {
    let mut send_pair_start = false;
    let snap = {
        let mut st = inner.lock().unwrap();
        if st.generation != gen {
            return;
        }
        let self_id = st.device_id.clone();
        match msg {
            ServerMessage::LinkJoined { state, .. } => {
                st.snap.status = "connected".into();
                st.snap.error = None;
                st.snap.devices = state
                    .users
                    .iter()
                    .filter(|u| u.user_id != self_id)
                    .map(|u| LinkDeviceSnapshot {
                        id: u.user_id.clone(),
                        name: u.username.clone(),
                        online: u.is_connected,
                    })
                    .collect();
                let player = state.users.iter().find(|u| u.user_id == state.host_id);
                st.snap.player = player.map(|p| LinkPlayerSnapshot {
                    id: p.user_id.clone(),
                    name: p.username.clone(),
                    online: p.is_connected,
                });
                st.snap.track = state.current_track;
                st.snap.is_playing = state.is_playing;
                st.snap.remote = !state.host_id.is_empty() && state.host_id != self_id;
                if st.want_pair {
                    st.want_pair = false;
                    send_pair_start = true;
                }
            }
            ServerMessage::PairCode { code, expires_in_s } => {
                st.snap.pairing = Some(LinkPairingSnapshot {
                    code,
                    expires_at: now_ms() + (expires_in_s as i64) * 1000,
                });
            }
            ServerMessage::UserJoined { user } => {
                if user.user_id != self_id {
                    st.snap.devices.retain(|d| d.id != user.user_id);
                    st.snap.devices.push(LinkDeviceSnapshot {
                        id: user.user_id,
                        name: user.username,
                        online: user.is_connected,
                    });
                }
            }
            ServerMessage::UserDisconnected { user_id } => {
                for d in &mut st.snap.devices {
                    if d.id == user_id {
                        d.online = false;
                    }
                }
                if let Some(p) = &mut st.snap.player {
                    if p.id == user_id {
                        p.online = false;
                    }
                }
            }
            ServerMessage::UserReconnected { user_id } => {
                for d in &mut st.snap.devices {
                    if d.id == user_id {
                        d.online = true;
                    }
                }
                if let Some(p) = &mut st.snap.player {
                    if p.id == user_id {
                        p.online = true;
                    }
                }
            }
            ServerMessage::HostChanged { host_id } => {
                let was_player = st
                    .snap
                    .player
                    .as_ref()
                    .map(|p| p.id == self_id)
                    .unwrap_or(false);
                let name = if host_id == self_id {
                    st.snap.self_name.clone()
                } else {
                    st.snap
                        .devices
                        .iter()
                        .find(|d| d.id == host_id)
                        .map(|d| d.name.clone())
                        .unwrap_or_else(|| "Device".into())
                };
                st.snap.player = Some(LinkPlayerSnapshot {
                    id: host_id.clone(),
                    name,
                    online: true,
                });
                st.snap.remote = host_id != self_id;
                if was_player && host_id != self_id {
                    shell.emit("link-host-lost", &serde_json::json!({ "hostId": host_id }));
                }
            }
            ServerMessage::Remote { from, action } => {
                let is_player = st
                    .snap
                    .player
                    .as_ref()
                    .map(|p| p.id == self_id)
                    .unwrap_or(false);
                if is_player {
                    shell.emit(
                        "link-remote",
                        &serde_json::json!({ "from": from, "action": action }),
                    );
                }
            }
            ServerMessage::SyncPlayback(p) => match p.kind {
                PlaybackKind::ChangeTrack => {
                    st.snap.track = p.track;
                    st.snap.is_playing = p.playing;
                }
                PlaybackKind::Play => st.snap.is_playing = true,
                PlaybackKind::Pause => st.snap.is_playing = false,
                _ => {}
            },
            ServerMessage::Error { message, .. } => {
                st.snap.error = Some(message);
            }
            _ => return,
        }
        st.snap.clone()
    };
    if send_pair_start {
        if let Some(tx) = inner.lock().unwrap().tx.clone() {
            let _ = tx.send(ClientMessage::PairStart);
        }
    }
    shell.emit("link-state", &snap);
}
