import { DurableObject } from "cloudflare:workers";

export const MAX_AUTH_BODY_BYTES = 4_096;
export const SESSION_TTL_MS = 30 * 24 * 60 * 60 * 1000; // 30 days
export const MAX_FAILED_ATTEMPTS = 5;
export const LOCKOUT_WINDOW_MS = 15 * 60 * 1000; // 15 minutes
const PBKDF2_ITERATIONS = 100_000;
const USERNAME_RE = /^[a-z0-9._]{3,24}$/;
export const SESSION_TOKEN_RE = /^[a-f0-9]{64}$/;

const UNSAFE_NAME_CHARS_RE = /[\u0000-\u001F\u007F-\u009F\u202A-\u202E\u2066-\u2069]/g;

export interface PublicUser {
  userId: string;
  username: string;
  displayName: string;
  avatarUrl: string;
  updatedAt: number;
}

export interface StoredAccount {
  userId: string;
  username: string;
  displayName: string;
  avatarUrl: string;
  passwordSalt: string; // hex
  passwordHash: string; // hex
  sessionEpoch: number;
  failedAttempts: number;
  lastFailedAt: number;
  lockedUntil: number;
  createdAt: number;
  updatedAt: number;
}

export interface StoredSession {
  userId: string;
  username: string;
  sessionEpoch: number;
  createdAt: number;
  expiresAt: number;
}

export function authJson(payload: unknown, status = 200, extraHeaders?: Record<string, string>): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      ...(extraHeaders ?? {}),
    },
  });
}

export function normalizeUsername(raw: unknown): string {
  if (typeof raw !== "string") return "";
  return raw.trim().toLowerCase().replace(/^@+/, "");
}

export function isValidUsername(username: string): boolean {
  return USERNAME_RE.test(username);
}

export function sanitizeDisplayName(raw: unknown, fallback: string): string {
  const input = typeof raw === "string" ? raw : "";
  const cleaned = input.replace(UNSAFE_NAME_CHARS_RE, "").trim().slice(0, 48);
  return cleaned || fallback;
}

export function sanitizeAvatarUrl(raw: unknown, userId: string): string | null {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim();
  if (trimmed === "") return "";
  if (trimmed.length > 512) return null;
  if (trimmed.startsWith(`/avatar/${userId}`)) return trimmed;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol === "https:") return parsed.toString();
    return null;
  } catch {
    return null;
  }
}

export function toPublicUser(acct: StoredAccount): PublicUser {
  return {
    userId: acct.userId,
    username: acct.username,
    displayName: acct.displayName,
    avatarUrl: acct.avatarUrl,
    updatedAt: acct.updatedAt,
  };
}

function bytesToHex(bytes: Uint8Array): string {
  return [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function hexToBytes(hex: string): Uint8Array {
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

function timingSafeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

export async function sha256Hex(input: string): Promise<string> {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return bytesToHex(new Uint8Array(buf));
}

export function generateSessionToken(): string {
  const bytes = new Uint8Array(32);
  crypto.getRandomValues(bytes);
  return bytesToHex(bytes);
}

function generateUserId(): string {
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  return `c_${bytesToHex(bytes)}`;
}

async function hashPassword(password: string, saltHex: string): Promise<string> {
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(password),
    "PBKDF2",
    false,
    ["deriveBits"],
  );
  const derived = await crypto.subtle.deriveBits(
    {
      name: "PBKDF2",
      hash: "SHA-256",
      salt: hexToBytes(saltHex),
      iterations: PBKDF2_ITERATIONS,
    },
    keyMaterial,
    256,
  );
  return bytesToHex(new Uint8Array(derived));
}

// Constant salt for dummy verification when username does not exist (mitigates timing enumeration).
const DUMMY_SALT_HEX = "0123456789abcdef0123456789abcdef";

function isValidPasswordLength(password: unknown): password is string {
  return typeof password === "string" && password.length >= 8 && password.length <= 128;
}

export class AccountDO extends DurableObject {
  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const action = url.searchParams.get("action") ?? "";

    if (request.method === "GET" && action === "check") {
      const existing = await this.ctx.storage.get<StoredAccount>("account");
      return authJson({ available: !existing });
    }

    if (request.method === "GET" && action === "get") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpochParam = url.searchParams.get("epoch");
      if (expectedEpochParam !== null) {
        const expectedEpoch = Number(expectedEpochParam);
        if (!Number.isFinite(expectedEpoch) || expectedEpoch !== acct.sessionEpoch) {
          return authJson({ error: "session_revoked" }, 401);
        }
      }
      return authJson({ user: toPublicUser(acct), sessionEpoch: acct.sessionEpoch });
    }

    if (request.method !== "POST") {
      return authJson({ error: "method_not_allowed" }, 405);
    }

    const body = (await request.json().catch(() => null)) as Record<string, unknown> | null;
    if (!body) return authJson({ error: "invalid_json" }, 400);

    if (action === "register") {
      const username = normalizeUsername(body.username);
      if (!isValidUsername(username)) {
        return authJson(
          { error: "invalid_username", message: "Username must be 3–24 characters (a–z, 0–9, . or _)." },
          400,
        );
      }
      if (!isValidPasswordLength(body.password)) {
        return authJson(
          { error: "invalid_password", message: "Password must be 8–128 characters." },
          400,
        );
      }

      const existing = await this.ctx.storage.get<StoredAccount>("account");
      if (existing) {
        return authJson({ error: "username_taken", message: "That username is already taken." }, 409);
      }

      const now = Date.now();
      const salt = bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
      const passwordHash = await hashPassword(body.password, salt);
      const acct: StoredAccount = {
        userId: generateUserId(),
        username,
        displayName: sanitizeDisplayName(body.displayName, username),
        avatarUrl: "",
        passwordSalt: salt,
        passwordHash,
        sessionEpoch: 1,
        failedAttempts: 0,
        lastFailedAt: 0,
        lockedUntil: 0,
        createdAt: now,
        updatedAt: now,
      };
      await this.ctx.storage.put("account", acct);
      return authJson({ user: toPublicUser(acct), sessionEpoch: acct.sessionEpoch }, 201);
    }

    if (action === "login") {
      const password = typeof body.password === "string" ? body.password : "";
      if (password.length === 0 || password.length > 128) {
        return authJson({ error: "invalid_credentials", message: "Invalid username or password." }, 401);
      }

      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) {
        // Equalize timing with a real PBKDF2 run.
        await hashPassword(password, DUMMY_SALT_HEX);
        return authJson({ error: "invalid_credentials", message: "Invalid username or password." }, 401);
      }

      const now = Date.now();
      if (acct.lockedUntil > now) {
        const retryAfterSec = Math.max(1, Math.ceil((acct.lockedUntil - now) / 1000));
        return authJson(
          { error: "too_many_attempts", message: "Too many failed attempts. Please try again later." },
          429,
          { "Retry-After": String(retryAfterSec) },
        );
      }

      const candidateHex = await hashPassword(password, acct.passwordSalt);
      const ok = timingSafeEqual(hexToBytes(candidateHex), hexToBytes(acct.passwordHash));
      if (!ok) {
        const resetWindow = now - acct.lastFailedAt > LOCKOUT_WINDOW_MS;
        const attempts = resetWindow ? 1 : acct.failedAttempts + 1;
        acct.failedAttempts = attempts;
        acct.lastFailedAt = now;
        if (attempts >= MAX_FAILED_ATTEMPTS) {
          acct.lockedUntil = now + LOCKOUT_WINDOW_MS;
          acct.failedAttempts = 0;
        }
        await this.ctx.storage.put("account", acct);
        return authJson({ error: "invalid_credentials", message: "Invalid username or password." }, 401);
      }

      if (acct.failedAttempts > 0 || acct.lockedUntil > 0) {
        acct.failedAttempts = 0;
        acct.lastFailedAt = 0;
        acct.lockedUntil = 0;
        await this.ctx.storage.put("account", acct);
      }
      return authJson({ user: toPublicUser(acct), sessionEpoch: acct.sessionEpoch });
    }

    if (action === "profile") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);

      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }

      const incomingUpdatedAt = typeof body.updatedAt === "number" && Number.isFinite(body.updatedAt)
        ? body.updatedAt
        : Date.now();
      if (incomingUpdatedAt < acct.updatedAt) {
        return authJson({ user: toPublicUser(acct), merged: true });
      }

      let changed = false;
      if (body.displayName !== undefined) {
        acct.displayName = sanitizeDisplayName(body.displayName, acct.username);
        changed = true;
      }
      if (body.avatarUrl !== undefined) {
        const safeAvatar = sanitizeAvatarUrl(body.avatarUrl, acct.userId);
        if (safeAvatar === null) {
          return authJson({ error: "invalid_avatar_url", message: "Invalid avatar URL." }, 400);
        }
        acct.avatarUrl = safeAvatar;
        changed = true;
      }
      if (changed) {
        acct.updatedAt = Math.min(Math.max(incomingUpdatedAt, acct.updatedAt), Date.now() + 60_000);
        await this.ctx.storage.put("account", acct);
      }
      return authJson({ user: toPublicUser(acct) });
    }

    if (action === "revoke_all") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      acct.sessionEpoch += 1;
      acct.updatedAt = Date.now();
      await this.ctx.storage.put("account", acct);
      return authJson({ ok: true, sessionEpoch: acct.sessionEpoch });
    }

    return authJson({ error: "unknown_action" }, 400);
  }
}

export class SessionDO extends DurableObject {
  async fetch(request: Request): Promise<Response> {
    if (request.method === "GET") {
      const session = await this.ctx.storage.get<StoredSession>("session");
      if (!session || session.expiresAt <= Date.now()) {
        if (session) await this.ctx.storage.deleteAll();
        return authJson({ error: "unauthorized" }, 401);
      }
      return authJson({ session });
    }

    if (request.method === "POST") {
      const body = (await request.json().catch(() => null)) as Partial<StoredSession> | null;
      if (!body?.userId || !body.username || !Number.isFinite(body.sessionEpoch)) {
        return authJson({ error: "invalid_session" }, 400);
      }
      const now = Date.now();
      const session: StoredSession = {
        userId: body.userId,
        username: body.username,
        sessionEpoch: body.sessionEpoch as number,
        createdAt: now,
        expiresAt: now + SESSION_TTL_MS,
      };
      await this.ctx.storage.put("session", session);
      await this.ctx.storage.setAlarm(session.expiresAt);
      return authJson({ ok: true, expiresAt: session.expiresAt });
    }

    if (request.method === "DELETE") {
      await this.ctx.storage.deleteAll();
      return authJson({ ok: true });
    }

    return authJson({ error: "method_not_allowed" }, 405);
  }

  async alarm(): Promise<void> {
    await this.ctx.storage.deleteAll();
  }
}
