export interface Env {
  ROOM_DO: DurableObjectNamespace;
  PAIR_DO: DurableObjectNamespace;
}

export interface Track {
  id: string;
  title: string;
  artist: string;
  thumbnail?: string | null;
  duration_ms?: number;
  queued_by?: string;
}

export interface User {
  user_id: string;
  username: string;
  is_host: boolean;
  is_connected: boolean;
  avatar?: string | null;
}

export interface RoomState {
  room_code: string;
  room_name?: string | null;
  room_avatar?: string | null;
  host_id: string;
  users: User[];
  current_track: Track | null;
  is_playing: boolean;
  position_ms: number;
  last_update_ms: number;
  volume: number;
  queue: Track[];
  require_approval: boolean;
}

export interface Suggestion {
  id: string;
  from_user_id: string;
  from_username: string;
  track: Track;
}

type PlaybackKind = "play" | "pause" | "seek" | "change_track" | "sync_queue" | "set_volume";

interface Playback {
  kind: PlaybackKind;
  position_ms?: number;
  server_time_ms?: number;
  track?: Track;
  queue?: Track[];
  playing?: boolean;
  volume?: number;
}

interface PendingJoin {
  user_id: string;
  username: string;
  avatar?: string | null;
  session_token: string;
}

interface SessionMeta {
  user_id: string;
  username: string;
  avatar?: string | null;
  session_token: string;
  pending?: boolean;
}

interface StoredRoom {
  mode: "lt" | "link";
  secret?: string;
  state: RoomState;
  sessions: Record<string, SessionMeta>;
  pendingJoins: Record<string, PendingJoin>;
  suggestions: Record<string, Suggestion>;
  linkStatus?: unknown;
  hostDisconnectDeadline?: number;
}

const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I
const PAIR_TTL_MS = 120_000;
const HOST_GRACE_MS = 20_000;

export function randomCode(len = 6): string {
  const bytes = new Uint8Array(len);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < len; i++) {
    out += CODE_ALPHABET[bytes[i] % CODE_ALPHABET.length];
  }
  return out;
}

export function randomSecret(byteLen = 32): string {
  const bytes = new Uint8Array(byteLen);
  crypto.getRandomValues(bytes);
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function makeRoomState(roomCode = ""): RoomState {
  return {
    room_code: roomCode,
    host_id: "",
    users: [],
    current_track: null,
    is_playing: false,
    position_ms: 0,
    last_update_ms: 0,
    volume: 1.0,
    queue: [],
    require_approval: false,
  };
}

function sanitizeAvatar(raw: unknown): string | null {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;
  // Allow unified server-backed avatar paths served by AvatarDO.
  if (/^\/avatar\/[A-Za-z0-9._-]{2,64}(\?v=\d+)?$/.test(trimmed)) {
    return trimmed;
  }
  // Allow compact inline image data URIs from local file pickers (JPG/PNG/WebP/GIF, max ~64 KB).
  if (/^data:image\/(jpeg|jpg|png|webp|gif);base64,[A-Za-z0-9+/=]+$/.test(trimmed)) {
    return trimmed.length <= 65_536 ? trimmed : null;
  }
  if (trimmed.length <= 512 && (trimmed.startsWith("https://") || trimmed.startsWith("http://"))) {
    return trimmed;
  }
  return null;
}

function sanitizeName(raw: unknown, fallback = "Listener"): string {
  if (typeof raw !== "string") return fallback;
  const trimmed = raw.trim().slice(0, 48);
  return trimmed || fallback;
}

function sendJson(ws: WebSocket, payload: unknown): void {
  try {
    ws.send(JSON.stringify(payload));
  } catch {
    // Socket already closed.
  }
}

export class PairDO implements DurableObject {
  private readonly state: DurableObjectState;

  constructor(state: DurableObjectState) {
    this.state = state;
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "PUT" && url.pathname === "/code") {
      const body = (await request.json()) as { secret?: string };
      if (!body.secret || body.secret.length < 16) {
        return new Response("invalid secret", { status: 400 });
      }
      await this.state.storage.put("entry", {
        secret: body.secret,
        expiresAt: Date.now() + PAIR_TTL_MS,
      });
      await this.state.storage.setAlarm(Date.now() + PAIR_TTL_MS + 1000);
      return Response.json({ ok: true, expires_in_s: PAIR_TTL_MS / 1000 });
    }

    if (request.method === "POST" && url.pathname === "/claim") {
      const entry = await this.state.storage.get<{ secret: string; expiresAt: number }>("entry");
      await this.state.storage.delete("entry");
      if (!entry || entry.expiresAt < Date.now()) {
        return Response.json({ error: "Pairing code expired or invalid" }, { status: 404 });
      }
      return Response.json({ secret: entry.secret });
    }

    return new Response("not found", { status: 404 });
  }

  async alarm(): Promise<void> {
    await this.state.storage.deleteAll();
  }
}

export class RoomDO implements DurableObject {
  private readonly state: DurableObjectState;
  private readonly env: Env;
  private room: StoredRoom | null = null;
  private readonly sockets = new Map<WebSocket, string>(); // ws -> user_id
  private readonly pendingSockets = new Map<string, WebSocket>(); // user_id -> ws

  constructor(state: DurableObjectState, env: Env) {
    this.state = state;
    this.env = env;
  }

  private async ensureLoaded(): Promise<StoredRoom | null> {
    if (!this.room) {
      this.room = (await this.state.storage.get<StoredRoom>("room")) ?? null;
    }
    return this.room;
  }

  private async save(): Promise<void> {
    if (this.room) {
      await this.state.storage.put("room", this.room);
    }
  }

  private broadcast(payload: unknown, excludeUserId?: string): void {
    const raw = JSON.stringify(payload);
    for (const [ws, uid] of this.sockets.entries()) {
      if (excludeUserId && uid === excludeUserId) continue;
      try {
        ws.send(raw);
      } catch {
        // Ignore closed sockets.
      }
    }
  }

  private sendTo(userId: string, payload: unknown): boolean {
    let sent = false;
    const raw = JSON.stringify(payload);
    for (const [ws, uid] of this.sockets.entries()) {
      if (uid === userId) {
        try {
          ws.send(raw);
          sent = true;
        } catch {
          // Ignore closed sockets.
        }
      }
    }
    const pending = this.pendingSockets.get(userId);
    if (pending) {
      try {
        pending.send(raw);
        sent = true;
      } catch {
        // Ignore closed sockets.
      }
    }
    return sent;
  }

  private publicRoomState(r: StoredRoom): RoomState {
    if (r.mode === "link") {
      return {
        ...r.state,
        room_code: "",
      };
    }
    return r.state;
  }

  private syncHostFlags(r: StoredRoom): void {
    for (const u of r.state.users) {
      u.is_host = u.user_id === r.state.host_id;
    }
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/info") {
      const r = await this.ensureLoaded();
      if (!r || r.mode !== "lt") {
        return Response.json({ active: false });
      }
      const connected = r.state.users.filter((u) => u.is_connected);
      if (connected.length === 0) {
        return Response.json({ active: false });
      }
      return Response.json({
        active: true,
        room_code: r.state.room_code,
        room_name: r.state.room_name ?? null,
        room_avatar: r.state.room_avatar ?? null,
        member_count: connected.length,
        members: connected.slice(0, 6).map((u) => ({
          username: u.username,
          avatar: u.avatar ?? null,
          is_host: u.is_host,
        })),
      });
    }
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("expected websocket", { status: 426 });
    }
    const roomCodeHint = url.searchParams.get("room") ?? "";

    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    server.accept();

    server.addEventListener("message", (evt) => {
      if (typeof evt.data !== "string") return;
      void this.onMessage(server, evt.data, roomCodeHint);
    });

    const closeHandler = () => {
      void this.onDisconnect(server);
    };
    server.addEventListener("close", closeHandler);
    server.addEventListener("error", closeHandler);

    return new Response(null, { status: 101, webSocket: client });
  }

  async alarm(): Promise<void> {
    const r = await this.ensureLoaded();
    if (!r || r.mode !== "lt") return;
    if (!r.hostDisconnectDeadline || Date.now() < r.hostDisconnectDeadline) return;

    r.hostDisconnectDeadline = undefined;
    const host = r.state.users.find((u) => u.user_id === r.state.host_id);
    if (host && !host.is_connected) {
      const next = r.state.users.find((u) => u.is_connected && u.user_id !== host.user_id);
      if (next) {
        r.state.host_id = next.user_id;
        this.syncHostFlags(r);
        await this.save();
        this.broadcast({ type: "host_changed", host_id: next.user_id });
      }
    }
  }

  private async onDisconnect(ws: WebSocket): Promise<void> {
    const uid = this.sockets.get(ws);
    this.sockets.delete(ws);
    if (!uid) {
      for (const [puid, pws] of this.pendingSockets.entries()) {
        if (pws === ws) this.pendingSockets.delete(puid);
      }
      return;
    }

    const r = await this.ensureLoaded();
    if (!r) return;

    const user = r.state.users.find((u) => u.user_id === uid);
    if (!user) return;

    // Only mark disconnected if no other socket holds this user id.
    for (const otherUid of this.sockets.values()) {
      if (otherUid === uid) return;
    }

    user.is_connected = false;
    if (r.mode === "lt" && r.state.host_id === uid) {
      r.hostDisconnectDeadline = Date.now() + HOST_GRACE_MS;
      await this.state.storage.setAlarm(r.hostDisconnectDeadline);
    }
    await this.save();
    this.broadcast({ type: "user_disconnected", user_id: uid });
  }

  private async onMessage(ws: WebSocket, raw: string, roomCodeHint: string): Promise<void> {
    let msg: Record<string, unknown>;
    try {
      msg = JSON.parse(raw) as Record<string, unknown>;
    } catch {
      sendJson(ws, { type: "error", code: "bad_json", message: "Invalid JSON" });
      return;
    }

    const type = msg.type;
    if (type === "ping") {
      sendJson(ws, { type: "pong" });
      return;
    }

    if (type === "create_room") {
      const code = (roomCodeHint || randomCode(6)).toUpperCase();
      const userId = crypto.randomUUID();
      const token = `${code}.${randomSecret(24)}`;
      const username = sanitizeName(msg.username, "Host");
      const avatar = sanitizeAvatar(msg.avatar);
      const roomName = typeof msg.room_name === "string" && msg.room_name.trim().length > 0
        ? msg.room_name.trim().slice(0, 32)
        : null;
      const roomAvatar = sanitizeAvatar(msg.room_avatar);
      const requireApproval = typeof msg.require_approval === "boolean" ? msg.require_approval : false;

      const roomState = makeRoomState(code);
      roomState.host_id = userId;
      roomState.room_name = roomName;
      roomState.room_avatar = roomAvatar;
      roomState.require_approval = requireApproval;
      roomState.users = [{ user_id: userId, username, is_host: true, is_connected: true, avatar }];

      this.room = {
        mode: "lt",
        state: roomState,
        sessions: {
          [token]: { user_id: userId, username, avatar, session_token: token },
        },
        pendingJoins: {},
        suggestions: {},
      };
      this.sockets.set(ws, userId);
      await this.save();

      sendJson(ws, {
        type: "room_created",
        room_code: code,
        user_id: userId,
        session_token: token,
        state: this.publicRoomState(this.room),
      });
      return;
    }

    if (type === "join_room") {
      const r = await this.ensureLoaded();
      if (!r || r.mode !== "lt") {
        sendJson(ws, { type: "join_rejected", reason: "Room not found" });
        return;
      }
      const userId = crypto.randomUUID();
      const token = `${r.state.room_code}.${randomSecret(24)}`;
      const username = sanitizeName(msg.username, "Listener");
      const avatar = sanitizeAvatar(msg.avatar);

      if (!r.state.require_approval) {
        const user: User = { user_id: userId, username, is_host: false, is_connected: true, avatar };
        r.state.users.push(user);
        r.sessions[token] = { user_id: userId, username, avatar, session_token: token };
        this.sockets.set(ws, userId);
        await this.save();

        sendJson(ws, {
          type: "join_approved",
          user_id: userId,
          session_token: token,
          state: this.publicRoomState(r),
        });
        this.broadcast({ type: "user_joined", user }, userId);
        return;
      }

      r.pendingJoins[userId] = { user_id: userId, username, avatar, session_token: token };
      this.pendingSockets.set(userId, ws);
      await this.save();
      this.sendTo(r.state.host_id, {
        type: "join_request",
        user_id: userId,
        username,
        avatar,
      });
      return;
    }

    if (type === "reconnect") {
      const r = await this.ensureLoaded();
      const token = typeof msg.session_token === "string" ? msg.session_token : "";
      if (!r || !token || !r.sessions[token]) {
        sendJson(ws, { type: "error", code: "invalid_session", message: "Session expired" });
        return;
      }
      const sess = r.sessions[token];
      const user = r.state.users.find((u) => u.user_id === sess.user_id);
      if (!user) {
        sendJson(ws, { type: "error", code: "invalid_session", message: "User no longer in room" });
        return;
      }
      user.is_connected = true;
      if (r.state.host_id === user.user_id) {
        r.hostDisconnectDeadline = undefined;
      }
      this.sockets.set(ws, user.user_id);
      await this.save();

      sendJson(ws, {
        type: "reconnected",
        user_id: user.user_id,
        is_host: r.state.host_id === user.user_id,
        state: this.publicRoomState(r),
      });
      this.broadcast({ type: "user_reconnected", user_id: user.user_id }, user.user_id);
      return;
    }

    if (type === "join_link") {
      const secret = typeof msg.secret === "string" ? msg.secret : "";
      const deviceId = typeof msg.device_id === "string" ? msg.device_id : crypto.randomUUID();
      const name = sanitizeName(msg.name, "Device");
      if (secret.length < 16) {
        sendJson(ws, { type: "error", code: "invalid_secret", message: "Invalid link secret" });
        return;
      }
      let r = await this.ensureLoaded();
      if (!r) {
        r = {
          mode: "link",
          secret,
          state: makeRoomState(""),
          sessions: {},
          pendingJoins: {},
          suggestions: {},
        };
        this.room = r;
      } else if (r.mode !== "link" || r.secret !== secret) {
        sendJson(ws, { type: "error", code: "unauthorized", message: "Secret mismatch" });
        return;
      }

      let user = r.state.users.find((u) => u.user_id === deviceId);
      const isNew = !user;
      if (!user) {
        user = { user_id: deviceId, username: name, is_host: false, is_connected: true };
        r.state.users.push(user);
      } else {
        user.username = name;
        user.is_connected = true;
      }
      if (!r.state.host_id) {
        r.state.host_id = deviceId;
      }
      this.syncHostFlags(r);
      this.sockets.set(ws, deviceId);
      await this.save();

      sendJson(ws, {
        type: "link_joined",
        state: this.publicRoomState(r),
        ...(r.linkStatus !== undefined ? { status: r.linkStatus } : {}),
      });
      if (isNew) {
        this.broadcast({ type: "user_joined", user }, deviceId);
      } else {
        this.broadcast({ type: "user_reconnected", user_id: deviceId }, deviceId);
      }
      return;
    }

    const r = await this.ensureLoaded();
    const senderId = this.sockets.get(ws);
    if (!r || !senderId) {
      sendJson(ws, { type: "error", code: "not_joined", message: "Join a room first" });
      return;
    }

    if (type === "pair_start") {
      if (r.mode !== "link" || !r.secret) {
        sendJson(ws, { type: "error", code: "not_link", message: "Not a device link room" });
        return;
      }
      const code = randomCode(6);
      const id = this.env.PAIR_DO.idFromName(code);
      const stub = this.env.PAIR_DO.get(id);
      const res = await stub.fetch("https://pair/code", {
        method: "PUT",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ secret: r.secret }),
      });
      if (!res.ok) {
        sendJson(ws, { type: "error", code: "pair_failed", message: "Failed to allocate code" });
        return;
      }
      sendJson(ws, { type: "pair_code", code, expires_in_s: PAIR_TTL_MS / 1000 });
      return;
    }

    if (type === "request_sync") {
      sendJson(ws, { type: "sync_state", state: this.publicRoomState(r) });
      return;
    }

    if (type === "leave_room") {
      this.sockets.delete(ws);
      r.state.users = r.state.users.filter((u) => u.user_id !== senderId);
      for (const [tok, sess] of Object.entries(r.sessions)) {
        if (sess.user_id === senderId) delete r.sessions[tok];
      }
      if (r.state.host_id === senderId) {
        const next = r.state.users.find((u) => u.is_connected) ?? r.state.users[0];
        r.state.host_id = next?.user_id ?? "";
        this.syncHostFlags(r);
        if (next) this.broadcast({ type: "host_changed", host_id: next.user_id });
      }
      await this.save();
      this.broadcast({ type: "user_left", user_id: senderId });
      return;
    }

    if (type === "remote") {
      if (r.mode !== "link") return;
      const target = typeof msg.to === "string" && msg.to ? msg.to : r.state.host_id;
      if (!target || target === senderId) return;
      this.sendTo(target, {
        type: "remote",
        from: senderId,
        action: msg.action,
      });
      return;
    }

    if (type === "link_status") {
      if (r.mode !== "link") return;
      if (r.state.host_id !== senderId) return;
      r.linkStatus = msg.status;
      await this.save();
      this.broadcast({ type: "link_status", status: msg.status }, senderId);
      return;
    }

    if (type === "playback") {
      const p = msg as unknown as Playback & { type: string };
      // In Device Link mode, starting a track while playing triggers a takeover.
      if (r.mode === "link" && r.state.host_id !== senderId) {
        if (p.kind === "change_track" && p.playing) {
          r.state.host_id = senderId;
          this.syncHostFlags(r);
          this.broadcast({ type: "host_changed", host_id: senderId });
        } else {
          return;
        }
      } else if (r.mode === "lt" && r.state.host_id !== senderId) {
        sendJson(ws, { type: "error", code: "not_host", message: "Only the host can control playback" });
        return;
      }

      const now = Date.now();
      p.server_time_ms = now;
      if (p.kind === "change_track") {
        r.state.current_track = p.track ?? null;
        r.state.position_ms = p.position_ms ?? 0;
        r.state.is_playing = Boolean(p.playing);
        r.state.last_update_ms = now;
        if (Array.isArray(p.queue)) r.state.queue = p.queue;
      } else if (p.kind === "play") {
        r.state.is_playing = true;
        if (typeof p.position_ms === "number") r.state.position_ms = p.position_ms;
        r.state.last_update_ms = now;
      } else if (p.kind === "pause") {
        r.state.is_playing = false;
        if (typeof p.position_ms === "number") r.state.position_ms = p.position_ms;
        r.state.last_update_ms = now;
      } else if (p.kind === "seek") {
        if (typeof p.position_ms === "number") r.state.position_ms = p.position_ms;
        r.state.last_update_ms = now;
      } else if (p.kind === "sync_queue") {
        if (Array.isArray(p.queue)) r.state.queue = p.queue;
      } else if (p.kind === "set_volume") {
        if (typeof p.volume === "number") r.state.volume = Math.max(0, Math.min(1, p.volume));
      }

      await this.save();
      this.broadcast({
        type: "sync_playback",
        kind: p.kind,
        position_ms: p.position_ms ?? 0,
        server_time_ms: now,
        ...(p.track !== undefined ? { track: p.track } : {}),
        ...(p.queue !== undefined ? { queue: p.queue } : {}),
        playing: Boolean(p.playing),
        volume: p.volume ?? 0,
      });
      return;
    }

    if (type === "suggest") {
      if (r.mode !== "lt") return;
      const user = r.state.users.find((u) => u.user_id === senderId);
      const track = msg.track as Track | undefined;
      if (!user || !track?.id) return;
      const suggestion: Suggestion = {
        id: crypto.randomUUID(),
        from_user_id: senderId,
        from_username: user.username,
        track,
      };
      r.suggestions[suggestion.id] = suggestion;
      await this.save();
      this.sendTo(r.state.host_id, { type: "suggestion_received", suggestion });
      return;
    }

    // All connected Listen Together participants (host and guests) can update their avatar and chat.
    if (r.mode === "lt") {
      if (type === "update_avatar") {
        const nextAvatar = sanitizeAvatar(msg.avatar);
        const sender = r.state.users.find((u) => u.user_id === senderId);
        if (!sender) return;
        sender.avatar = nextAvatar;
        for (const sess of Object.values(r.sessions)) {
          if (sess.user_id === senderId) sess.avatar = nextAvatar;
        }
        await this.save();
        this.broadcast({
          type: "user_updated",
          user_id: senderId,
          avatar: nextAvatar,
        });
        return;
      }

      if (type === "chat") {
        const rawText = typeof msg.text === "string" ? msg.text.trim() : "";
        const isRtcSignal = rawText.startsWith("__RTC__:");
        // WebRTC SDP offers/answers are ~1.5-3 KB, so allow larger payloads only for __RTC__: signals.
        const maxLen = isRtcSignal ? 8192 : 500;
        const text = rawText.slice(0, maxLen);
        if (!text) return;
        const sender = r.state.users.find((u) => u.user_id === senderId);
        const replyTo =
          msg.reply_to && typeof msg.reply_to === "object"
            ? {
                id: typeof (msg.reply_to as Record<string, unknown>).id === "string" ? String((msg.reply_to as Record<string, unknown>).id) : "",
                username: typeof (msg.reply_to as Record<string, unknown>).username === "string" ? String((msg.reply_to as Record<string, unknown>).username).slice(0, 48) : "Listener",
                text: typeof (msg.reply_to as Record<string, unknown>).text === "string" ? String((msg.reply_to as Record<string, unknown>).text).slice(0, 140) : "",
              }
            : null;
        this.broadcast({
          type: "chat_message",
          id: crypto.randomUUID(),
          user_id: senderId,
          username: sender?.username ?? "Listener",
          avatar: sender?.avatar ?? null,
          text,
          reply_to: replyTo,
          sent_at_ms: Date.now(),
        });
        return;
      }

      if (type === "typing") {
        const sender = r.state.users.find((u) => u.user_id === senderId);
        this.broadcast({
          type: "user_typing",
          user_id: senderId,
          username: sender?.username ?? "Listener",
          is_typing: Boolean(msg.is_typing),
        });
        return;
      }

      if (type === "chat_react") {
        const messageId = typeof msg.message_id === "string" ? msg.message_id.trim().slice(0, 64) : "";
        const emoji = typeof msg.emoji === "string" ? msg.emoji.trim().slice(0, 8) : "";
        if (!messageId || !emoji) return;
        this.broadcast({
          type: "chat_reaction",
          message_id: messageId,
          user_id: senderId,
          emoji,
        });
        return;
      }
    }

    // Host-only Listen Together commands
    if (r.mode === "lt" && r.state.host_id === senderId) {
      if (type === "set_require_approval") {
        r.state.require_approval = Boolean(msg.require_approval);
        await this.save();
        this.broadcast({ type: "sync_state", state: this.publicRoomState(r) });
        return;
      }

      if (type === "approve_join") {
        const targetId = typeof msg.user_id === "string" ? msg.user_id : "";
        const pending = r.pendingJoins[targetId];
        if (!pending) return;
        delete r.pendingJoins[targetId];

        const user: User = {
          user_id: pending.user_id,
          username: pending.username,
          is_host: false,
          is_connected: true,
          avatar: pending.avatar ?? null,
        };
        r.state.users.push(user);
        r.sessions[pending.session_token] = {
          user_id: pending.user_id,
          username: pending.username,
          avatar: pending.avatar ?? null,
          session_token: pending.session_token,
        };
        const pws = this.pendingSockets.get(targetId);
        if (pws) {
          this.pendingSockets.delete(targetId);
          this.sockets.set(pws, pending.user_id);
          sendJson(pws, {
            type: "join_approved",
            user_id: pending.user_id,
            session_token: pending.session_token,
            state: this.publicRoomState(r),
          });
        }
        await this.save();
        this.broadcast({ type: "user_joined", user }, pending.user_id);
        return;
      }

      if (type === "reject_join") {
        const targetId = typeof msg.user_id === "string" ? msg.user_id : "";
        delete r.pendingJoins[targetId];
        const pws = this.pendingSockets.get(targetId);
        if (pws) {
          this.pendingSockets.delete(targetId);
          sendJson(pws, { type: "join_rejected", reason: "Declined by host" });
        }
        await this.save();
        return;
      }

      if (type === "kick_user") {
        const targetId = typeof msg.user_id === "string" ? msg.user_id : "";
        if (!targetId || targetId === senderId) return;
        this.sendTo(targetId, { type: "kicked", reason: "Removed by host" });
        for (const [kWs, kUid] of this.sockets.entries()) {
          if (kUid === targetId) {
            this.sockets.delete(kWs);
            try {
              kWs.close(1000, "kicked");
            } catch {
              // ignore
            }
          }
        }
        r.state.users = r.state.users.filter((u) => u.user_id !== targetId);
        for (const [tok, sess] of Object.entries(r.sessions)) {
          if (sess.user_id === targetId) delete r.sessions[tok];
        }
        await this.save();
        this.broadcast({ type: "user_left", user_id: targetId });
        return;
      }

      if (type === "transfer_host") {
        const targetId = typeof msg.user_id === "string" ? msg.user_id : "";
        const target = r.state.users.find((u) => u.user_id === targetId);
        if (!target) return;
        r.state.host_id = targetId;
        this.syncHostFlags(r);
        await this.save();
        this.broadcast({ type: "host_changed", host_id: targetId });
        return;
      }

      if (type === "approve_suggestion") {
        const id = typeof msg.id === "string" ? msg.id : "";
        const s = r.suggestions[id];
        if (!s) return;
        delete r.suggestions[id];
        await this.save();
        this.broadcast({ type: "suggestion_approved", id });
        return;
      }

      if (type === "reject_suggestion") {
        const id = typeof msg.id === "string" ? msg.id : "";
        delete r.suggestions[id];
        await this.save();
        this.broadcast({ type: "suggestion_rejected", id, reason: "Declined by host" });
        return;
      }
    }
  }
}
