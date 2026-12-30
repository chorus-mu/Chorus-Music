import { DurableObject } from "cloudflare:workers";

export const MAX_AUTH_BODY_BYTES = 4_096;
export const SESSION_TTL_MS = 30 * 24 * 60 * 60 * 1000; // 30 days
export const MAX_FAILED_ATTEMPTS = 5;
export const LOCKOUT_WINDOW_MS = 15 * 60 * 1000; // 15 minutes
const PBKDF2_ITERATIONS = 100_000;
const USERNAME_RE = /^[a-z0-9._]{3,24}$/;
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
export const SESSION_TOKEN_RE = /^[a-f0-9]{64}$/;
const RESET_OTP_TTL_MS = 15 * 60 * 1000; // 15 minutes
const DEVICE_OTP_TTL_MS = 5 * 60 * 1000; // 5 minutes
const RESET_RESEND_COOLDOWN_MS = 60 * 1000; // 60 seconds
const DAILY_OTP_WINDOW_MS = 24 * 60 * 60 * 1000; // 24 hours
const MAX_DAILY_OTP_SENDS = 5;
const MAX_OTP_ATTEMPTS = 5;

const UNSAFE_NAME_CHARS_RE = /[\u0000-\u001F\u007F-\u009F\u202A-\u202E\u2066-\u2069]/g;

export interface PublicUser {
  userId: string;
  username: string;
  displayName: string;
  avatarUrl: string;
  emailMasked?: string;
  hasEmail: boolean;
  emailVerified: boolean;
  updatedAt: number;
}

export interface StoredAccount {
  userId: string;
  username: string;
  displayName: string;
  avatarUrl: string;
  email?: string;
  emailVerified?: boolean;
  pendingEmail?: string;
  pendingEmailOtpSalt?: string;
  pendingEmailOtpHash?: string;
  pendingEmailLinkHash?: string;
  pendingEmailOtpExpiresAt?: number;
  pendingEmailOtpAttempts?: number;
  lastPendingEmailSentAt?: number;
  dailyOtpCount?: number;
  dailyOtpWindowStart?: number;
  dailyEmailVerifyCount?: number;
  dailyEmailVerifyWindowStart?: number;
  passwordSalt: string; // hex
  passwordHash: string; // hex
  resetOtpSalt?: string;
  resetOtpHash?: string;
  resetOtpExpiresAt?: number;
  resetOtpAttempts?: number;
  lastResetSentAt?: number;
  deviceOtpSalt?: string;
  deviceOtpHash?: string;
  deviceOtpCode?: string;
  deviceOtpPurpose?: "password_reset" | "login_verify";
  deviceOtpRequester?: string;
  deviceOtpId?: string;
  deviceOtpExpiresAt?: number;
  deviceOtpAttempts?: number;
  lastDeviceOtpSentAt?: number;
  recoveryCodeHashes?: string[];
  backupSecret?: string;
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

export function normalizeEmail(raw: unknown): string {
  if (typeof raw !== "string") return "";
  return raw.trim().toLowerCase();
}

export function isValidEmail(email: string): boolean {
  return email.length > 0 && email.length <= 254 && EMAIL_RE.test(email);
}

export function maskEmail(email?: string): string | undefined {
  if (!email) return undefined;
  const at = email.indexOf("@");
  if (at <= 0) return undefined;
  const local = email.slice(0, at);
  const domain = email.slice(at + 1);
  const head = local.length <= 2 ? local[0] : local.slice(0, 2);
  return `${head}***@${domain}`;
}

export function generateOtpCode(): string {
  const arr = new Uint32Array(1);
  crypto.getRandomValues(arr);
  return String(arr[0] % 1_000_000).padStart(6, "0");
}

export function toPublicUser(acct: StoredAccount): PublicUser {
  return {
    userId: acct.userId,
    username: acct.username,
    displayName: acct.displayName,
    avatarUrl: acct.avatarUrl,
    emailMasked: maskEmail(acct.email),
    hasEmail: Boolean(acct.email),
    emailVerified: Boolean(acct.emailVerified),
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

async function hmacSha256Hex(secretHex: string, message: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw",
    hexToBytes(secretHex),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(message));
  return bytesToHex(new Uint8Array(sig));
}

export class AccountDO extends DurableObject {
  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const action = url.searchParams.get("action") ?? "";

    if (request.method === "GET" && action === "get_email_index") {
      const idx = await this.ctx.storage.get<{ username: string }>("email_index");
      if (!idx?.username) return authJson({ error: "not_found" }, 404);
      return authJson({ username: idx.username });
    }

    if (request.method === "POST" && action === "set_email_index") {
      const body = (await request.json().catch(() => ({}))) as { username?: string };
      const u = typeof body.username === "string" ? body.username.trim().toLowerCase() : "";
      if (!u) return authJson({ error: "invalid_username" }, 400);
      await this.ctx.storage.put("email_index", { username: u, updatedAt: Date.now() });
      return authJson({ ok: true });
    }

    if (request.method === "POST" && action === "delete_email_index") {
      await this.ctx.storage.delete("email_index");
      return authJson({ ok: true });
    }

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
      const rawEmail = body.email !== undefined ? normalizeEmail(body.email) : "";
      if (!isValidEmail(rawEmail)) {
        return authJson({ error: "invalid_email", message: "Please enter a valid email address." }, 400);
      }
      const salt = bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
      const passwordHash = await hashPassword(body.password, salt);
      const acct: StoredAccount = {
        userId: generateUserId(),
        username,
        displayName: sanitizeDisplayName(body.displayName, username),
        avatarUrl: "",
        email: rawEmail,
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
      let previousEmail: string | undefined;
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
      if (body.email !== undefined) {
        return authJson(
          { error: "verification_required", message: "Use email verification to add or change your recovery email." },
          400,
        );
      }
      if (changed) {
        acct.updatedAt = Math.min(Math.max(incomingUpdatedAt, acct.updatedAt), Date.now() + 60_000);
        await this.ctx.storage.put("account", acct);
      }
      return authJson({ user: toPublicUser(acct), previousEmail });
    }

    if (request.method === "GET" && action === "get_security_challenge") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpochParam = url.searchParams.get("epoch");
      if (expectedEpochParam !== null) {
        const expectedEpoch = Number(expectedEpochParam);
        if (!Number.isFinite(expectedEpoch) || expectedEpoch !== acct.sessionEpoch) {
          return authJson({ error: "session_revoked" }, 401);
        }
      }
      const now = Date.now();
      if (
        !acct.deviceOtpId ||
        !acct.deviceOtpCode ||
        !acct.deviceOtpExpiresAt ||
        acct.deviceOtpExpiresAt <= now
      ) {
        if (acct.deviceOtpExpiresAt && acct.deviceOtpExpiresAt <= now) {
          acct.deviceOtpSalt = undefined;
          acct.deviceOtpHash = undefined;
          acct.deviceOtpCode = undefined;
          acct.deviceOtpPurpose = undefined;
          acct.deviceOtpRequester = undefined;
          acct.deviceOtpId = undefined;
          acct.deviceOtpExpiresAt = undefined;
          acct.deviceOtpAttempts = 0;
          await this.ctx.storage.put("account", acct);
        }
        return authJson({ pending: null });
      }
      return authJson({
        pending: {
          id: acct.deviceOtpId,
          code: acct.deviceOtpCode,
          purpose: acct.deviceOtpPurpose ?? "password_reset",
          requesterDevice: acct.deviceOtpRequester ?? "Another Chorus device",
          expiresAt: acct.deviceOtpExpiresAt,
        },
      });
    }

    if (action === "deny_security_challenge") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      const challengeId = typeof body.id === "string" ? body.id.trim() : "";
      if (!challengeId || acct.deviceOtpId === challengeId) {
        acct.deviceOtpSalt = undefined;
        acct.deviceOtpHash = undefined;
        acct.deviceOtpCode = undefined;
        acct.deviceOtpPurpose = undefined;
        acct.deviceOtpRequester = undefined;
        acct.deviceOtpId = undefined;
        acct.deviceOtpExpiresAt = undefined;
        acct.deviceOtpAttempts = 0;
        await this.ctx.storage.put("account", acct);
      }
      return authJson({ ok: true });
    }

    if (action === "prepare_reset") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) {
        return authJson({ send: false });
      }
      const rawChannel = typeof body.channel === "string" ? body.channel.trim().toLowerCase() : "both";
      const channel = rawChannel === "email" || rawChannel === "device" ? rawChannel : "both";
      const wantEmail = (channel === "email" || channel === "both") && Boolean(acct.email);
      const wantDevice = channel === "device" || channel === "both";
      if (!wantEmail && !wantDevice) {
        return authJson({ send: false });
      }
      const now = Date.now();
      if (acct.dailyOtpWindowStart && now - acct.dailyOtpWindowStart < DAILY_OTP_WINDOW_MS) {
        if ((acct.dailyOtpCount ?? 0) >= MAX_DAILY_OTP_SENDS) {
          return authJson({ send: false, dailyLimit: true });
        }
      } else {
        acct.dailyOtpWindowStart = now;
        acct.dailyOtpCount = 0;
      }
      const emailCooling = wantEmail && acct.lastResetSentAt && now - acct.lastResetSentAt < RESET_RESEND_COOLDOWN_MS;
      const deviceCooling = wantDevice && acct.lastDeviceOtpSentAt && now - acct.lastDeviceOtpSentAt < RESET_RESEND_COOLDOWN_MS;
      if ((wantEmail && !wantDevice && emailCooling) || (!wantEmail && wantDevice && deviceCooling) || (emailCooling && deviceCooling)) {
        return authJson({ send: false, cooldown: true });
      }
      acct.dailyOtpCount = (acct.dailyOtpCount ?? 0) + 1;
      const requesterDevice = (typeof body.requesterDevice === "string" ? body.requesterDevice : "")
        .replace(UNSAFE_NAME_CHARS_RE, "")
        .trim()
        .slice(0, 64) || "Another Chorus device";

      const otp = generateOtpCode();
      const salt = bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
      const otpHash = await hashPassword(otp, salt);

      let sendEmail = false;
      if (wantEmail && !emailCooling) {
        acct.resetOtpSalt = salt;
        acct.resetOtpHash = otpHash;
        acct.resetOtpExpiresAt = now + RESET_OTP_TTL_MS;
        acct.resetOtpAttempts = 0;
        acct.lastResetSentAt = now;
        sendEmail = true;
      }
      if (wantDevice && !deviceCooling) {
        acct.deviceOtpSalt = salt;
        acct.deviceOtpHash = otpHash;
        acct.deviceOtpCode = otp;
        acct.deviceOtpPurpose = "password_reset";
        acct.deviceOtpRequester = requesterDevice;
        acct.deviceOtpId = bytesToHex(crypto.getRandomValues(new Uint8Array(8)));
        acct.deviceOtpExpiresAt = now + DEVICE_OTP_TTL_MS;
        acct.deviceOtpAttempts = 0;
        acct.lastDeviceOtpSentAt = now;
      }
      await this.ctx.storage.put("account", acct);
      return authJson({ send: sendEmail, email: sendEmail ? acct.email : undefined, displayName: acct.displayName, otp: sendEmail ? otp : undefined });
    }

    if (action === "reset_password") {
      const otp = typeof body.otp === "string" ? body.otp.trim() : "";
      const normalizedBackup = otp.toUpperCase().replace(/[^A-Z0-9]/g, "");
      const isSixDigitOtp = /^\d{6}$/.test(otp);
      const isBackupCode = /^[A-Z0-9]{8}$/.test(normalizedBackup);
      const newPassword = body.newPassword;
      if (!isSixDigitOtp && !isBackupCode) {
        return authJson({ error: "invalid_otp", message: "Enter a 6-digit code or 8-character backup recovery code." }, 400);
      }
      if (!isValidPasswordLength(newPassword)) {
        return authJson({ error: "invalid_password", message: "Password must be 8–128 characters." }, 400);
      }
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      const now = Date.now();

      // Backup recovery code path (works even without email or other signed-in device).
      if (isBackupCode) {
        if (acct?.lockedUntil && acct.lockedUntil > now) {
          return authJson({ error: "locked", message: "Too many failed attempts. Please try again later." }, 429);
        }
        if (!acct?.recoveryCodeHashes?.length) {
          return authJson({ error: "invalid_otp", message: "Invalid or already-used recovery code." }, 401);
        }
        const candidateHash = await sha256Hex(`${acct.userId}:${normalizedBackup}`);
        const candidateBytes = hexToBytes(candidateHash);
        let matchedIdx = -1;
        for (let i = 0; i < acct.recoveryCodeHashes.length; i++) {
          if (timingSafeEqual(candidateBytes, hexToBytes(acct.recoveryCodeHashes[i]))) {
            matchedIdx = i;
          }
        }
        if (matchedIdx < 0) {
          acct.failedAttempts = (acct.failedAttempts ?? 0) + 1;
          acct.lastFailedAt = now;
          if (acct.failedAttempts >= MAX_FAILED_ATTEMPTS) {
            acct.lockedUntil = now + LOCKOUT_WINDOW_MS;
            acct.failedAttempts = 0;
          }
          await this.ctx.storage.put("account", acct);
          return authJson({ error: "invalid_otp", message: "Invalid or already-used recovery code." }, 401);
        }
        acct.recoveryCodeHashes.splice(matchedIdx, 1);
        const newSalt = bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
        acct.passwordSalt = newSalt;
        acct.passwordHash = await hashPassword(newPassword, newSalt);
        acct.resetOtpSalt = undefined;
        acct.resetOtpHash = undefined;
        acct.resetOtpExpiresAt = undefined;
        acct.resetOtpAttempts = 0;
        acct.deviceOtpSalt = undefined;
        acct.deviceOtpHash = undefined;
        acct.deviceOtpCode = undefined;
        acct.deviceOtpPurpose = undefined;
        acct.deviceOtpRequester = undefined;
        acct.deviceOtpId = undefined;
        acct.deviceOtpExpiresAt = undefined;
        acct.deviceOtpAttempts = 0;
        acct.failedAttempts = 0;
        acct.lockedUntil = 0;
        acct.sessionEpoch += 1;
        acct.updatedAt = now;
        await this.ctx.storage.put("account", acct);
        return authJson({ ok: true, user: toPublicUser(acct), sessionEpoch: acct.sessionEpoch, backupCodesRemaining: acct.recoveryCodeHashes.length });
      }
      const hasEmailOtp = Boolean(
        acct?.resetOtpHash && acct?.resetOtpSalt && acct?.resetOtpExpiresAt && acct.resetOtpExpiresAt >= now,
      );
      const hasDeviceOtp = Boolean(
        acct?.deviceOtpHash && acct?.deviceOtpSalt && acct?.deviceOtpExpiresAt && acct.deviceOtpExpiresAt >= now,
      );
      if (!acct || (!hasEmailOtp && !hasDeviceOtp)) {
        if (acct) {
          let dirty = false;
          if (acct.resetOtpExpiresAt && acct.resetOtpExpiresAt < now) {
            acct.resetOtpHash = undefined;
            acct.resetOtpSalt = undefined;
            acct.resetOtpExpiresAt = undefined;
            acct.resetOtpAttempts = 0;
            dirty = true;
          }
          if (acct.deviceOtpExpiresAt && acct.deviceOtpExpiresAt < now) {
            acct.deviceOtpHash = undefined;
            acct.deviceOtpSalt = undefined;
            acct.deviceOtpCode = undefined;
            acct.deviceOtpPurpose = undefined;
            acct.deviceOtpRequester = undefined;
            acct.deviceOtpId = undefined;
            acct.deviceOtpExpiresAt = undefined;
            acct.deviceOtpAttempts = 0;
            dirty = true;
          }
          if (dirty) await this.ctx.storage.put("account", acct);
        }
        return authJson({ error: "invalid_or_expired_otp", message: "That code is invalid or has expired." }, 400);
      }
      const emailLocked = hasEmailOtp && (acct.resetOtpAttempts ?? 0) >= MAX_OTP_ATTEMPTS;
      const deviceLocked = hasDeviceOtp && (acct.deviceOtpAttempts ?? 0) >= MAX_OTP_ATTEMPTS;
      if ((!hasEmailOtp || emailLocked) && (!hasDeviceOtp || deviceLocked)) {
        acct.resetOtpHash = undefined;
        acct.resetOtpSalt = undefined;
        acct.resetOtpExpiresAt = undefined;
        acct.resetOtpAttempts = 0;
        acct.deviceOtpHash = undefined;
        acct.deviceOtpSalt = undefined;
        acct.deviceOtpCode = undefined;
        acct.deviceOtpPurpose = undefined;
        acct.deviceOtpRequester = undefined;
        acct.deviceOtpId = undefined;
        acct.deviceOtpExpiresAt = undefined;
        acct.deviceOtpAttempts = 0;
        await this.ctx.storage.put("account", acct);
        return authJson({ error: "too_many_attempts", message: "Too many wrong codes. Please request a new one." }, 429);
      }
      let ok = false;
      if (hasEmailOtp && !emailLocked && acct.resetOtpSalt && acct.resetOtpHash) {
        const candidateHex = await hashPassword(otp, acct.resetOtpSalt);
        if (timingSafeEqual(hexToBytes(candidateHex), hexToBytes(acct.resetOtpHash))) {
          ok = true;
        }
      }
      if (!ok && hasDeviceOtp && !deviceLocked && acct.deviceOtpSalt && acct.deviceOtpHash) {
        const candidateHex = await hashPassword(otp, acct.deviceOtpSalt);
        if (timingSafeEqual(hexToBytes(candidateHex), hexToBytes(acct.deviceOtpHash))) {
          ok = true;
        }
      }
      if (!ok) {
        if (hasEmailOtp) acct.resetOtpAttempts = (acct.resetOtpAttempts ?? 0) + 1;
        if (hasDeviceOtp) acct.deviceOtpAttempts = (acct.deviceOtpAttempts ?? 0) + 1;
        await this.ctx.storage.put("account", acct);
        return authJson({ error: "invalid_otp", message: "Incorrect code. Please try again." }, 401);
      }
      const newSalt = bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
      acct.passwordSalt = newSalt;
      acct.passwordHash = await hashPassword(newPassword, newSalt);
      acct.resetOtpSalt = undefined;
      acct.resetOtpHash = undefined;
      acct.resetOtpExpiresAt = undefined;
      acct.resetOtpAttempts = 0;
      acct.deviceOtpSalt = undefined;
      acct.deviceOtpHash = undefined;
      acct.deviceOtpCode = undefined;
      acct.deviceOtpPurpose = undefined;
      acct.deviceOtpRequester = undefined;
      acct.deviceOtpId = undefined;
      acct.deviceOtpExpiresAt = undefined;
      acct.deviceOtpAttempts = 0;
      acct.failedAttempts = 0;
      acct.lockedUntil = 0;
      acct.sessionEpoch += 1;
      acct.updatedAt = now;
      await this.ctx.storage.put("account", acct);
      return authJson({ ok: true, user: toPublicUser(acct), sessionEpoch: acct.sessionEpoch });
    }

    if (action === "clear_account_data") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      // Keep login/profile/email/recovery codes intact, but clear pending security codes
      // and rotate backupSecret so all previously exported signed backups are invalidated.
      acct.resetOtpSalt = undefined;
      acct.resetOtpHash = undefined;
      acct.resetOtpExpiresAt = undefined;
      acct.resetOtpAttempts = 0;
      acct.deviceOtpSalt = undefined;
      acct.deviceOtpHash = undefined;
      acct.deviceOtpCode = undefined;
      acct.deviceOtpPurpose = undefined;
      acct.deviceOtpRequester = undefined;
      acct.deviceOtpId = undefined;
      acct.deviceOtpExpiresAt = undefined;
      acct.deviceOtpAttempts = 0;
      acct.backupSecret = bytesToHex(crypto.getRandomValues(new Uint8Array(32)));
      acct.updatedAt = Date.now();
      await this.ctx.storage.put("account", acct);
      return authJson({ ok: true, user: toPublicUser(acct) });
    }

    if (action === "delete_account") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      await this.ctx.storage.deleteAll();
      return authJson({ ok: true, userId: acct.userId, email: acct.email });
    }

    if (action === "sign_backup_manifest") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      const sha256 = typeof body.sha256 === "string" ? body.sha256.trim().toLowerCase() : "";
      if (!/^[a-f0-9]{64}$/.test(sha256)) {
        return authJson({ error: "invalid_hash", message: "Invalid backup hash." }, 400);
      }
      if (!acct.backupSecret) {
        acct.backupSecret = bytesToHex(crypto.getRandomValues(new Uint8Array(32)));
        await this.ctx.storage.put("account", acct);
      }
      const signedAt = Date.now();
      const message = `${acct.userId}:${sha256}:${signedAt}`;
      const signature = await hmacSha256Hex(acct.backupSecret, message);
      return authJson({
        ownerUserId: acct.userId,
        ownerUsername: acct.username,
        sha256,
        signature,
        signedAt,
      });
    }

    if (action === "verify_backup_manifest") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      const ownerUserId = typeof body.ownerUserId === "string" ? body.ownerUserId.trim() : "";
      const sha256 = typeof body.sha256 === "string" ? body.sha256.trim().toLowerCase() : "";
      const signature = typeof body.signature === "string" ? body.signature.trim().toLowerCase() : "";
      const signedAt = Number(body.signedAt);
      if (
        ownerUserId !== acct.userId ||
        !acct.backupSecret ||
        !/^[a-f0-9]{64}$/.test(sha256) ||
        !/^[a-f0-9]{64}$/.test(signature) ||
        !Number.isFinite(signedAt)
      ) {
        return authJson({ valid: false });
      }
      const expected = await hmacSha256Hex(acct.backupSecret, `${ownerUserId}:${sha256}:${signedAt}`);
      const valid = timingSafeEqual(hexToBytes(signature), hexToBytes(expected));
      return authJson({ valid });
    }

    if (action === "request_email_verification") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      const nextEmail = normalizeEmail(body.email);
      if (!isValidEmail(nextEmail)) {
        return authJson({ error: "invalid_email", message: "Please enter a valid email address." }, 400);
      }
      const now = Date.now();
      if (acct.dailyEmailVerifyWindowStart && now - acct.dailyEmailVerifyWindowStart < DAILY_OTP_WINDOW_MS) {
        if ((acct.dailyEmailVerifyCount ?? 0) >= MAX_DAILY_OTP_SENDS) {
          return authJson({ error: "daily_limit", message: "Daily limit reached (5 codes/day). Please try again tomorrow." }, 429);
        }
      } else {
        acct.dailyEmailVerifyWindowStart = now;
        acct.dailyEmailVerifyCount = 0;
      }
      if (acct.lastPendingEmailSentAt && now - acct.lastPendingEmailSentAt < RESET_RESEND_COOLDOWN_MS) {
        return authJson({ error: "cooldown", message: "Please wait 60 seconds before requesting another code." }, 429);
      }
      const otp = generateOtpCode();
      const linkToken = bytesToHex(crypto.getRandomValues(new Uint8Array(24)));
      const salt = bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
      acct.pendingEmail = nextEmail;
      acct.pendingEmailOtpSalt = salt;
      acct.pendingEmailOtpHash = await hashPassword(otp, salt);
      acct.pendingEmailLinkHash = await sha256Hex(`${acct.userId}:${linkToken}`);
      acct.pendingEmailOtpExpiresAt = now + RESET_OTP_TTL_MS;
      acct.pendingEmailOtpAttempts = 0;
      acct.lastPendingEmailSentAt = now;
      acct.dailyEmailVerifyCount = (acct.dailyEmailVerifyCount ?? 0) + 1;
      await this.ctx.storage.put("account", acct);
      return authJson({ send: true, email: nextEmail, displayName: acct.displayName, otp, linkToken });
    }

    if (action === "confirm_email_verification") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      const otp = typeof body.otp === "string" ? body.otp.trim() : "";
      if (!/^\d{6}$/.test(otp)) {
        return authJson({ error: "invalid_otp", message: "Enter the 6-digit verification code." }, 400);
      }
      const now = Date.now();
      if (
        !acct.pendingEmail ||
        !acct.pendingEmailOtpSalt ||
        !acct.pendingEmailOtpHash ||
        !acct.pendingEmailOtpExpiresAt ||
        acct.pendingEmailOtpExpiresAt < now
      ) {
        return authJson({ error: "invalid_or_expired_otp", message: "That verification code is invalid or expired." }, 400);
      }
      if ((acct.pendingEmailOtpAttempts ?? 0) >= MAX_OTP_ATTEMPTS) {
        acct.pendingEmail = undefined;
        acct.pendingEmailOtpSalt = undefined;
        acct.pendingEmailOtpHash = undefined;
        acct.pendingEmailOtpExpiresAt = undefined;
        acct.pendingEmailOtpAttempts = 0;
        await this.ctx.storage.put("account", acct);
        return authJson({ error: "too_many_attempts", message: "Too many wrong codes. Request a new code." }, 429);
      }
      const candidateHex = await hashPassword(otp, acct.pendingEmailOtpSalt);
      const ok = timingSafeEqual(hexToBytes(candidateHex), hexToBytes(acct.pendingEmailOtpHash));
      if (!ok) {
        acct.pendingEmailOtpAttempts = (acct.pendingEmailOtpAttempts ?? 0) + 1;
        await this.ctx.storage.put("account", acct);
        return authJson({ error: "invalid_otp", message: "Incorrect verification code." }, 401);
      }
      const previousEmail = acct.email && acct.email !== acct.pendingEmail ? acct.email : undefined;
      acct.email = acct.pendingEmail;
      acct.emailVerified = true;
      acct.pendingEmail = undefined;
      acct.pendingEmailOtpSalt = undefined;
      acct.pendingEmailOtpHash = undefined;
      acct.pendingEmailLinkHash = undefined;
      acct.pendingEmailOtpExpiresAt = undefined;
      acct.pendingEmailOtpAttempts = 0;
      acct.updatedAt = now;
      await this.ctx.storage.put("account", acct);
      return authJson({ ok: true, user: toPublicUser(acct), previousEmail, verifiedEmail: acct.email });
    }

    if (action === "confirm_email_verification_link") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const token = typeof body.token === "string" ? body.token.trim().toLowerCase() : "";
      const now = Date.now();
      if (
        !acct.pendingEmail ||
        !acct.pendingEmailLinkHash ||
        !acct.pendingEmailOtpExpiresAt ||
        acct.pendingEmailOtpExpiresAt < now ||
        !/^[a-f0-9]{48}$/.test(token)
      ) {
        return authJson({ error: "invalid_or_expired_link", message: "Verification link is invalid or has expired." }, 400);
      }
      const candidateHash = await sha256Hex(`${acct.userId}:${token}`);
      const ok = timingSafeEqual(hexToBytes(candidateHash), hexToBytes(acct.pendingEmailLinkHash));
      if (!ok) {
        return authJson({ error: "invalid_link", message: "Verification link is invalid." }, 401);
      }
      const previousEmail = acct.email && acct.email !== acct.pendingEmail ? acct.email : undefined;
      acct.email = acct.pendingEmail;
      acct.emailVerified = true;
      acct.pendingEmail = undefined;
      acct.pendingEmailOtpSalt = undefined;
      acct.pendingEmailOtpHash = undefined;
      acct.pendingEmailLinkHash = undefined;
      acct.pendingEmailOtpExpiresAt = undefined;
      acct.pendingEmailOtpAttempts = 0;
      acct.updatedAt = now;
      await this.ctx.storage.put("account", acct);
      return authJson({ ok: true, user: toPublicUser(acct), previousEmail, verifiedEmail: acct.email });
    }

    if (action === "generate_recovery_codes") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // unambiguous chars
      const codes: string[] = [];
      const hashes: string[] = [];
      for (let i = 0; i < 8; i++) {
        const bytes = crypto.getRandomValues(new Uint8Array(8));
        let raw = "";
        for (let j = 0; j < 8; j++) raw += alphabet[bytes[j] % alphabet.length];
        const formatted = `${raw.slice(0, 4)}-${raw.slice(4, 8)}`;
        codes.push(formatted);
        hashes.push(await sha256Hex(`${acct.userId}:${raw}`));
      }
      acct.recoveryCodeHashes = hashes;
      acct.updatedAt = Date.now();
      await this.ctx.storage.put("account", acct);
      return authJson({ codes, remaining: hashes.length });
    }

    if (action === "revoke_all") {
      const acct = await this.ctx.storage.get<StoredAccount>("account");
      if (!acct) return authJson({ error: "not_found" }, 404);
      const expectedEpoch = Number(body.expectedEpoch);
      if (Number.isFinite(expectedEpoch) && expectedEpoch !== acct.sessionEpoch) {
        return authJson({ error: "session_revoked" }, 401);
      }
      // Clear any pending device recovery code so a revoked device cannot read it.
      acct.deviceOtpSalt = undefined;
      acct.deviceOtpHash = undefined;
      acct.deviceOtpCode = undefined;
      acct.deviceOtpPurpose = undefined;
      acct.deviceOtpRequester = undefined;
      acct.deviceOtpId = undefined;
      acct.deviceOtpExpiresAt = undefined;
      acct.deviceOtpAttempts = 0;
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
