import { PairDO, RoomDO, randomCode, type Env } from "./room";
import { BlendDO, parseInviteCode, randomBlendToken } from "./blend";
import { AvatarDO } from "./avatar";
import {
  AccountDO,
  SessionDO,
  MAX_AUTH_BODY_BYTES,
  SESSION_TOKEN_RE,
  authJson,
  generateSessionToken,
  isValidUsername,
  normalizeUsername,
  sha256Hex,
  type PublicUser,
  type StoredSession,
} from "./account";

export { AccountDO, AvatarDO, BlendDO, PairDO, RoomDO, SessionDO };

type AuthEnv = Env & {
  AVATAR_DO: DurableObjectNamespace;
  ACCOUNT_DO: DurableObjectNamespace;
  SESSION_DO: DurableObjectNamespace;
};

function extractBearerToken(request: Request): string | null {
  const header = request.headers.get("Authorization") ?? "";
  if (!header.startsWith("Bearer ")) return null;
  const token = header.slice(7).trim();
  return SESSION_TOKEN_RE.test(token) ? token : null;
}

async function resolveSession(env: AuthEnv, request: Request): Promise<{
  tokenHash: string;
  session: StoredSession;
  user: PublicUser;
} | null> {
  const token = extractBearerToken(request);
  if (!token) return null;
  const tokenHash = await sha256Hex(token);
  const sessStub = env.SESSION_DO.get(env.SESSION_DO.idFromName(`session:${tokenHash}`));
  const sessRes = await sessStub.fetch("https://session/", { method: "GET" });
  if (!sessRes.ok) return null;
  const { session } = (await sessRes.json()) as { session: StoredSession };
  const acctStub = env.ACCOUNT_DO.get(env.ACCOUNT_DO.idFromName(`handle:${session.username}`));
  const acctRes = await acctStub.fetch(
    `https://account/?action=get&epoch=${encodeURIComponent(String(session.sessionEpoch))}`,
    { method: "GET" },
  );
  if (!acctRes.ok) return null;
  const { user } = (await acctRes.json()) as { user: PublicUser };
  return { tokenHash, session, user };
}

async function createSession(env: AuthEnv, user: PublicUser, sessionEpoch: number): Promise<string> {
  const token = generateSessionToken();
  const tokenHash = await sha256Hex(token);
  const sessStub = env.SESSION_DO.get(env.SESSION_DO.idFromName(`session:${tokenHash}`));
  await sessStub.fetch("https://session/", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      userId: user.userId,
      username: user.username,
      sessionEpoch,
    }),
  });
  return token;
}

function sendJson(ws: WebSocket, payload: unknown): void {
  try {
    ws.send(JSON.stringify(payload));
  } catch {
    // Socket already closed.
  }
}

function bridgeWebSocket(client: WebSocket, upstream: WebSocket, firstRaw?: string): void {
  upstream.accept();
  if (firstRaw) {
    try {
      upstream.send(firstRaw);
    } catch {
      client.close(1011, "upstream error");
      return;
    }
  }

  client.addEventListener("message", (evt) => {
    try {
      upstream.send(evt.data);
    } catch {
      // ignore
    }
  });
  upstream.addEventListener("message", (evt) => {
    try {
      client.send(evt.data);
    } catch {
      // ignore
    }
  });

  const closeBoth = (code?: number, reason?: string) => {
    try {
      client.close(code ?? 1000, reason);
    } catch {
      // ignore
    }
    try {
      upstream.close(code ?? 1000, reason);
    } catch {
      // ignore
    }
  };
  client.addEventListener("close", (e) => closeBoth(e.code, e.reason));
  upstream.addEventListener("close", (e) => closeBoth(e.code, e.reason));
  client.addEventListener("error", () => closeBoth(1011, "client error"));
  upstream.addEventListener("error", () => closeBoth(1011, "upstream error"));
}

async function openRoomSocket(env: Env, key: string, roomCodeHint = ""): Promise<WebSocket | null> {
  const id = env.ROOM_DO.idFromName(key);
  const stub = env.ROOM_DO.get(id);
  const url = roomCodeHint
    ? `https://room/ws?room=${encodeURIComponent(roomCodeHint)}`
    : "https://room/ws";
  const res = await stub.fetch(url, { headers: { Upgrade: "websocket" } });
  return res.webSocket ?? null;
}

const MAX_BLEND_BODY_BYTES = 262_144; // 256 KB

const BLEND_CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

function withBlendCors(res: Response): Response {
  const headers = new Headers(res.headers);
  for (const [k, v] of Object.entries(BLEND_CORS_HEADERS)) {
    headers.set(k, v);
  }
  return new Response(res.body, {
    status: res.status,
    statusText: res.statusText,
    headers,
  });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (url.pathname === "/health" || url.pathname === "/") {
      return Response.json({
        ok: true,
        service: "chorus-sync",
        ws: "/ws",
      });
    }

    // First-party Chorus Account auth routes (no wildcard CORS; no-store cache headers).
    if (url.pathname.startsWith("/auth/")) {
      const authEnv = env as AuthEnv;
      const contentLen = Number(request.headers.get("Content-Length") ?? "0");
      if (contentLen > MAX_AUTH_BODY_BYTES) {
        return authJson({ error: "payload_too_large" }, 413);
      }

      if (url.pathname === "/auth/check-username" && request.method === "GET") {
        const username = normalizeUsername(url.searchParams.get("u"));
        if (!isValidUsername(username)) {
          return authJson({ available: false, reason: "3–24 characters (a–z, 0–9, . or _)." });
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${username}`));
        return stub.fetch("https://account/?action=check", { method: "GET" });
      }

      if (url.pathname === "/auth/register" && request.method === "POST") {
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown>;
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const username = normalizeUsername(body.username);
        if (!isValidUsername(username)) {
          return authJson(
            { error: "invalid_username", message: "Username must be 3–24 characters (a–z, 0–9, . or _)." },
            400,
          );
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${username}`));
        const res = await stub.fetch("https://account/?action=register", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(body),
        });
        if (!res.ok) return res;
        const { user, sessionEpoch } = (await res.json()) as { user: PublicUser; sessionEpoch: number };
        const sessionToken = await createSession(authEnv, user, sessionEpoch);
        return authJson({ user, sessionToken }, 201);
      }

      if (url.pathname === "/auth/login" && request.method === "POST") {
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown>;
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const username = normalizeUsername(body.username);
        if (!isValidUsername(username)) {
          return authJson({ error: "invalid_credentials", message: "Invalid username or password." }, 401);
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${username}`));
        const res = await stub.fetch("https://account/?action=login", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(body),
        });
        if (!res.ok) return res;
        const { user, sessionEpoch } = (await res.json()) as { user: PublicUser; sessionEpoch: number };
        const sessionToken = await createSession(authEnv, user, sessionEpoch);
        return authJson({ user, sessionToken });
      }

      if (url.pathname === "/auth/me" && request.method === "GET") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        return authJson({ user: resolved.user });
      }

      if (url.pathname === "/auth/profile" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown>;
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        return stub.fetch("https://account/?action=profile", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ...body, expectedEpoch: resolved.session.sessionEpoch }),
        });
      }

      if (url.pathname === "/auth/logout" && request.method === "POST") {
        const token = extractBearerToken(request);
        if (token) {
          const tokenHash = await sha256Hex(token);
          const sessStub = authEnv.SESSION_DO.get(authEnv.SESSION_DO.idFromName(`session:${tokenHash}`));
          await sessStub.fetch("https://session/", { method: "DELETE" });
        }
        return authJson({ ok: true });
      }

      if (url.pathname === "/auth/logout-all" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        const res = await stub.fetch("https://account/?action=revoke_all", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ expectedEpoch: resolved.session.sessionEpoch }),
        });
        const sessStub = authEnv.SESSION_DO.get(authEnv.SESSION_DO.idFromName(`session:${resolved.tokenHash}`));
        await sessStub.fetch("https://session/", { method: "DELETE" });
        return res;
      }

      return authJson({ error: "not_found" }, 404);
    }

    // Chorus Blend & Avatar CORS preflight
    if (request.method === "OPTIONS" && (url.pathname.startsWith("/blend") || url.pathname.startsWith("/avatar"))) {
      return new Response(null, { status: 204, headers: BLEND_CORS_HEADERS });
    }

    // Unified server-backed avatar endpoints (shared across Blend, Jamming, and Chorus Connect)
    const avatarMatch = url.pathname.match(/^\/avatar\/([A-Za-z0-9._-]{2,64})$/);
    if (avatarMatch) {
      const userId = avatarMatch[1];
      const avatarEnv = env as AuthEnv;
      // Enforce ownership check for authenticated Chorus Account avatars (c_* IDs) on write/delete.
      if ((request.method === "POST" || request.method === "DELETE") && userId.startsWith("c_")) {
        const resolved = await resolveSession(avatarEnv, request);
        if (!resolved) {
          return withBlendCors(authJson({ error: "unauthorized" }, 401));
        }
        if (resolved.user.userId !== userId) {
          return withBlendCors(authJson({ error: "forbidden" }, 403));
        }
      }
      const id = avatarEnv.AVATAR_DO.idFromName(`avatar:${userId}`);
      const res = await avatarEnv.AVATAR_DO.get(id).fetch(
        `https://avatar/?userId=${encodeURIComponent(userId)}`,
        {
          method: request.method,
          headers: request.headers,
          body: request.method === "POST" ? request.body : undefined,
        },
      );
      return withBlendCors(res);
    }

    // Android App Links verification endpoint (supports both release & debug packages)
    if (url.pathname === "/.well-known/assetlinks.json" && request.method === "GET") {
      const wEnv = env as Env & {
        ANDROID_APP_PACKAGE?: string;
        ANDROID_CERT_SHA256?: string;
        ANDROID_APP_PACKAGE_RELEASE?: string;
        ANDROID_CERT_SHA256_RELEASE?: string;
        ANDROID_APP_PACKAGE_DEBUG?: string;
        ANDROID_CERT_SHA256_DEBUG?: string;
      };
      const parseCerts = (raw?: string) =>
        (raw || "").split(",").map((c) => c.trim()).filter(Boolean);

      const targets: Array<{ pkg: string; certs: string[] }> = [];
      const relCerts = parseCerts(wEnv.ANDROID_CERT_SHA256_RELEASE || wEnv.ANDROID_CERT_SHA256);
      if (relCerts.length > 0) {
        targets.push({ pkg: wEnv.ANDROID_APP_PACKAGE_RELEASE || wEnv.ANDROID_APP_PACKAGE || "pushkar.chorus.music", certs: relCerts });
      }
      const dbgCerts = parseCerts(wEnv.ANDROID_CERT_SHA256_DEBUG);
      if (dbgCerts.length > 0) {
        targets.push({ pkg: wEnv.ANDROID_APP_PACKAGE_DEBUG || "pushkar.chorus.music.debug", certs: dbgCerts });
      }

      const payload = targets.map((t) => ({
        relation: ["delegate_permission/common.handle_all_urls"],
        target: {
          namespace: "android_app",
          package_name: t.pkg,
          sha256_cert_fingerprints: t.certs,
        },
      }));
      return new Response(JSON.stringify(payload, null, 2), {
        status: 200,
        headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "public, max-age=3600" },
      });
    }

    const wEnv = env as Env & { BLEND_DO: DurableObjectNamespace; PUBLIC_INVITE_BASE_URL?: string };
    const publicBaseUrl = (wEnv.PUBLIC_INVITE_BASE_URL || url.origin).replace(/\/+$/, "");

    const landingMatch = url.pathname.match(/^\/(?:b|blend\/invite)\/([^/]+)$/i);
    if (landingMatch && request.method === "GET") {
      const rawCode = decodeURIComponent(landingMatch[1]);
      const parsed = parseInviteCode(rawCode);
      if (!parsed) {
        return withBlendCors(Response.json({ error: "not_found" }, { status: 404 }));
      }
      const id = wEnv.BLEND_DO.idFromName(`blend:${parsed.token}`);
      const qs = new URLSearchParams({ action: "landing" });
      if (parsed.nonce) qs.set("nonce", parsed.nonce);
      const res = await wEnv.BLEND_DO.get(id).fetch(`https://blend/?${qs.toString()}`, {
        method: "GET",
        headers: { "X-Public-Base-Url": publicBaseUrl },
      });
      if (!res.ok) {
        return withBlendCors(Response.json({ error: "not_found" }, { status: 404 }));
      }
      const data = (await res.json()) as { blend?: { inviteCode?: string } };
      const inviteCode = data.blend?.inviteCode || rawCode;
      return new Response(null, {
        status: 302,
        headers: {
          Location: `chorus://blend/${encodeURIComponent(inviteCode)}`,
          "Cache-Control": "no-store",
        },
      });
    }

    // Chorus Blend REST endpoints (backed by BlendDO SQLite Durable Object)
    if (url.pathname === "/blend/create" && request.method === "POST") {
      const contentLen = Number(request.headers.get("Content-Length") ?? "0");
      if (contentLen > MAX_BLEND_BODY_BYTES) {
        return withBlendCors(Response.json({ error: "payload_too_large" }, { status: 413 }));
      }
      const token = randomBlendToken();
      const body = (await request.json().catch(() => ({}))) as Record<string, unknown>;
      const id = wEnv.BLEND_DO.idFromName(`blend:${token}`);
      const res = await wEnv.BLEND_DO.get(id).fetch("https://blend/", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-Public-Base-Url": publicBaseUrl,
        },
        body: JSON.stringify({ ...body, token }),
      });
      return withBlendCors(res);
    }
    const blendMatch = url.pathname.match(/^\/blend\/([a-f0-9]{16,32}(?:-[a-f0-9]{8})?)(\/(?:join|sync|leave|invite\/rotate|rename))?$/i);
    if (blendMatch) {
      const parsed = parseInviteCode(blendMatch[1]);
      if (!parsed) {
        return withBlendCors(Response.json({ error: "not_found" }, { status: 404 }));
      }
      const suffix = blendMatch[2] || "";
      const id = wEnv.BLEND_DO.idFromName(`blend:${parsed.token}`);
      const method = suffix === "/leave" ? "DELETE" : request.method;
      const qs = new URLSearchParams(url.search);
      if (parsed.nonce) qs.set("nonce", parsed.nonce);
      if (suffix === "/join") qs.set("action", "join");
      if (suffix === "/invite/rotate") qs.set("action", "rotate");
      if (suffix === "/rename") qs.set("action", "rename");
      const headers = new Headers(request.headers);
      headers.set("X-Public-Base-Url", publicBaseUrl);
      const res = await wEnv.BLEND_DO.get(id).fetch(
        `https://blend/?${qs.toString()}`,
        {
          method,
          headers,
          body: method === "POST" ? request.body : undefined,
        },
      );
      return withBlendCors(res);
    }

    if (url.pathname !== "/ws") {
      return new Response("not found", { status: 404 });
    }
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("expected websocket", { status: 426 });
    }

    // Fast path: direct DO routing when client passes ?room= or ?link=.
    const directRoom = url.searchParams.get("room");
    if (directRoom) {
      const code = directRoom.toUpperCase();
      const id = env.ROOM_DO.idFromName(`lt:${code}`);
      return env.ROOM_DO.get(id).fetch(request);
    }
    const directLink = url.searchParams.get("link");
    if (directLink) {
      const id = env.ROOM_DO.idFromName(`link:${directLink}`);
      return env.ROOM_DO.get(id).fetch(request);
    }

    // Standard single-URL /ws mode (exact listen-protocol compatibility).
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    server.accept();

    let attached = false;
    const onFirstMessage = async (evt: MessageEvent) => {
      if (typeof evt.data !== "string") return;
      let msg: Record<string, unknown>;
      try {
        msg = JSON.parse(evt.data) as Record<string, unknown>;
      } catch {
        sendJson(server, { type: "error", code: "bad_json", message: "Invalid JSON" });
        return;
      }

      if (msg.type === "ping") {
        sendJson(server, { type: "pong" });
        return;
      }

      if (msg.type === "pair_claim") {
        const code = typeof msg.code === "string" ? msg.code.trim().toUpperCase() : "";
        if (!code) {
          sendJson(server, { type: "error", code: "invalid_code", message: "Pairing code required" });
          return;
        }
        const id = env.PAIR_DO.idFromName(code);
        const res = await env.PAIR_DO.get(id).fetch("https://pair/claim", { method: "POST" });
        if (!res.ok) {
          sendJson(server, { type: "error", code: "invalid_code", message: "Pairing code expired or invalid" });
          return;
        }
        const body = (await res.json()) as { secret: string };
        sendJson(server, { type: "paired", secret: body.secret });
        return;
      }

      if (attached) return;

      let roomKey = "";
      let roomCodeHint = "";
      if (msg.type === "create_room") {
        roomCodeHint = randomCode(6);
        roomKey = `lt:${roomCodeHint}`;
      } else if (msg.type === "join_room") {
        const code = typeof msg.room_code === "string" ? msg.room_code.trim().toUpperCase() : "";
        if (!code) {
          sendJson(server, { type: "join_rejected", reason: "Room code required" });
          return;
        }
        roomKey = `lt:${code}`;
      } else if (msg.type === "reconnect") {
        const token = typeof msg.session_token === "string" ? msg.session_token : "";
        const dot = token.indexOf(".");
        if (dot <= 0) {
          sendJson(server, { type: "error", code: "invalid_session", message: "Invalid session token" });
          return;
        }
        roomKey = `lt:${token.slice(0, dot).toUpperCase()}`;
      } else if (msg.type === "join_link") {
        const secret = typeof msg.secret === "string" ? msg.secret : "";
        if (secret.length < 16) {
          sendJson(server, { type: "error", code: "invalid_secret", message: "Invalid link secret" });
          return;
        }
        roomKey = `link:${await sha256Hex(secret)}`;
      } else {
        sendJson(server, { type: "error", code: "not_joined", message: "Expected room or link handshake" });
        return;
      }

      attached = true;
      server.removeEventListener("message", onFirstMessage);
      const upstream = await openRoomSocket(env, roomKey, roomCodeHint);
      if (!upstream) {
        sendJson(server, { type: "error", code: "internal", message: "Unable to open room" });
        server.close(1011, "room unavailable");
        return;
      }
      bridgeWebSocket(server, upstream, evt.data);
    };

    server.addEventListener("message", onFirstMessage);
    return new Response(null, { status: 101, webSocket: client });
  },
};
