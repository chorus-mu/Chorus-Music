import { PairDO, RoomDO, randomCode, type Env } from "./room";
import { BlendDO, parseInviteCode, randomBlendToken } from "./blend";
import { AvatarDO } from "./avatar";
import { handleSoundprintTitle } from "./soundprintTitle";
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
  BREVO_API_KEY?: string;
  RESET_EMAIL_FROM?: string;
  GROQ_API_KEY?: string;
  TURNSTILE_SITE_KEY?: string;
  TURNSTILE_SECRET_KEY?: string;
};

async function verifyTurnstileToken(
  env: AuthEnv,
  token: string,
  remoteIp: string | null,
): Promise<boolean> {
  if (!env.TURNSTILE_SECRET_KEY) return true; // Fail-open until operator sets secret
  if (!token || token.trim().length < 10) return false;
  const form = new URLSearchParams();
  form.set("secret", env.TURNSTILE_SECRET_KEY);
  form.set("response", token.trim());
  if (remoteIp) form.set("remoteip", remoteIp);
  const res = await fetch("https://challenges.cloudflare.com/turnstile/v0/siteverify", {
    method: "POST",
    body: form,
  }).catch(() => null);
  if (!res || !res.ok) return false;
  const data = (await res.json().catch(() => ({}))) as { success?: boolean };
  return data.success === true;
}

async function sendResetEmailViaBrevo(
  env: AuthEnv,
  toEmail: string,
  displayName: string,
  otp: string,
): Promise<boolean> {
  if (!env.BREVO_API_KEY || !env.RESET_EMAIL_FROM) {
    console.warn("BREVO_API_KEY or RESET_EMAIL_FROM secret is not configured.");
    return false;
  }
  const safeName = displayName.replace(/[<>&"']/g, "");
  const formattedOtp = `${otp.slice(0, 3)} ${otp.slice(3)}`;
  const textContent = [
    `Hi ${safeName},`,
    "",
    `Your Chorus Music verification code is: ${otp}`,
    "",
    "This code expires in 15 minutes.",
    "If you didn't request this, you can safely ignore this email.",
    "",
    "— Chorus Music (chorusmusic.fun)",
  ].join("\n");

  const htmlContent = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Your Chorus verification code</title>
</head>
<body style="margin:0;padding:0;background-color:#0f0f12;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#f5f5f7;">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background-color:#0f0f12;padding:32px 16px;">
    <tr>
      <td align="center">
        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:460px;background-color:#18181c;border:1px solid #2a2a32;border-radius:20px;overflow:hidden;">
          <tr>
            <td style="padding:28px 28px 8px 28px;">
              <table role="presentation" cellpadding="0" cellspacing="0">
                <tr>
                  <td style="vertical-align:middle;padding-right:10px;">
                    <img src="https://raw.githubusercontent.com/chorus-mu/Chorus-Music/main/androidApp/src/main/res/drawable/ic_launcher_nobg.png" width="36" height="36" alt="Chorus Music" style="display:block;border-radius:10px;border:0;" />
                  </td>
                  <td style="vertical-align:middle;">
                    <span style="font-size:15px;font-weight:700;letter-spacing:0.2px;color:#f5f5f7;">Chorus Music</span>
                  </td>
                </tr>
              </table>
              <h1 style="margin:18px 0 8px 0;font-size:22px;line-height:1.3;font-weight:700;color:#ffffff;">
                Your verification code
              </h1>
              <p style="margin:0;font-size:14px;line-height:1.6;color:#a1a1aa;">
                Hi ${safeName}, use the code below to change or reset your Chorus account password.
              </p>
            </td>
          </tr>
          <tr>
            <td style="padding:20px 28px;">
              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background-color:#111115;border:1px solid #2e2e36;border-radius:16px;">
                <tr>
                  <td align="center" style="padding:22px 16px;">
                    <span style="font-family:ui-monospace,SFMono-Regular,Menlo,Monaco,Consolas,monospace;font-size:34px;font-weight:700;letter-spacing:8px;color:#ffffff;">
                      ${formattedOtp}
                    </span>
                  </td>
                </tr>
              </table>
              <p style="margin:16px 0 0 0;font-size:13px;line-height:1.5;color:#a1a1aa;text-align:center;">
                This code expires in <strong style="color:#e4e4e7;">15 minutes</strong>.
              </p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 28px 28px 28px;">
              <p style="margin:0;padding-top:16px;border-top:1px solid #26262e;font-size:12px;line-height:1.6;color:#71717a;">
                If you didn't request this code, you can safely ignore this email — your password won't change.
              </p>
              <p style="margin:10px 0 0 0;font-size:12px;color:#52525b;">
                Sent by Chorus Music &middot; chorusmusic.fun
              </p>
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>`;

  const res = await fetch("https://api.brevo.com/v3/smtp/email", {
    method: "POST",
    headers: {
      "api-key": env.BREVO_API_KEY,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify({
      sender: { name: "Chorus Music", email: env.RESET_EMAIL_FROM },
      to: [{ email: toEmail, name: safeName }],
      subject: "Your Chorus verification code",
      textContent,
      htmlContent,
    }),
  });
  if (!res.ok) {
    const errBody = await res.text().catch(() => "");
    console.error("Brevo reset email failed:", res.status, errBody.slice(0, 300));
  }
  return res.ok;
}

async function sendEmailVerifyLinkAndCodeViaBrevo(
  env: Env,
  toEmail: string,
  displayName: string,
  otp: string,
  verifyUrl: string,
): Promise<boolean> {
  if (!env.BREVO_API_KEY || !env.RESET_EMAIL_FROM) {
    console.warn("BREVO_API_KEY or RESET_EMAIL_FROM secret is not configured.");
    return false;
  }
  const safeName = displayName.replace(/[<>&"]/g, "");
  const textContent = [
    `Hi ${safeName},`,
    "",
    "Verify your Chorus recovery email using the link below (expires in 15 minutes):",
    verifyUrl,
    "",
    `Or enter this 6-digit code in the app: ${otp}`,
  ].join("\n");
  const htmlContent = `<!doctype html>
<html><body style="background:#0B0B0D;color:#FFFFFF;font-family:system-ui,-apple-system,sans-serif;padding:32px;">
  <div style="max-width:440px;margin:0 auto;background:#151519;border-radius:18px;padding:28px;border:1px solid #26262C;">
    <h2 style="margin:0 0 12px;">Verify your Chorus email</h2>
    <p style="color:#B4B4BE;font-size:14px;line-height:1.5;">Hi ${safeName}, tap the button below to confirm this email address for account recovery.</p>
    <p style="margin:24px 0;"><a href="${verifyUrl}" style="display:inline-block;background:#FFFFFF;color:#0B0B0D;text-decoration:none;font-weight:700;padding:12px 24px;border-radius:999px;">Verify Email</a></p>
    <p style="color:#8A8A94;font-size:12px;margin:0 0 6px;">Or enter this 6-digit code in Chorus:</p>
    <div style="font-size:26px;font-weight:800;letter-spacing:6px;">${otp}</div>
    <p style="color:#6E6E78;font-size:11px;margin-top:20px;">This link and code expire in 15 minutes.</p>
  </div>
</body></html>`;
  const res = await fetch("https://api.brevo.com/v3/smtp/email", {
    method: "POST",
    headers: {
      "api-key": env.BREVO_API_KEY,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify({
      sender: { name: "Chorus Music", email: env.RESET_EMAIL_FROM },
      to: [{ email: toEmail, name: safeName }],
      subject: "Verify your Chorus recovery email",
      textContent,
      htmlContent,
    }),
  });
  if (!res.ok) {
    const errBody = await res.text().catch(() => "");
    console.error("Brevo reset email failed:", res.status, errBody.slice(0, 300));
  }
  return res.ok;
}

async function hashEmailIndexKey(email: string): Promise<string> {
  const bytes = new TextEncoder().encode(email.trim().toLowerCase());
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

async function sendAccountRecoveryEmailViaBrevo(
  env: AuthEnv,
  toEmail: string,
  username: string,
  displayName: string,
): Promise<boolean> {
  if (!env.BREVO_API_KEY || !env.RESET_EMAIL_FROM) return false;
  const safeName = (displayName || username).replace(/[<>&"']/g, "");
  const safeUser = username.replace(/[<>&"']/g, "");
  const textContent = [
    `Hi ${safeName},`,
    "",
    `Your Chorus Music username is: @${safeUser}`,
    "",
    "You can now sign in with this username. If you also forgot your password, tap \"Forgot password?\" in Chorus Music and enter your username to receive a 6-digit reset code.",
  ].join("\n");
  const htmlContent = `<!doctype html><html><body style="background:#0B0B0D;color:#F5F5F7;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;padding:24px;">
  <div style="max-width:440px;margin:0 auto;background:#141418;border:1px solid #26262C;border-radius:18px;padding:24px;">
    ${emailLogoHeaderHtml()}
    <h2 style="margin:0 0 8px;">Your Chorus username</h2>
    <p style="color:#A1A1AA;font-size:14px;line-height:1.5;">Hi ${safeName}, here is the Chorus Music account linked to this recovery email:</p>
    <div style="margin:18px 0;padding:14px 16px;background:#1C1C22;border:1px solid #2E2E36;border-radius:12px;font-size:18px;font-weight:700;text-align:center;">@${safeUser}</div>
    <p style="color:#A1A1AA;font-size:13px;line-height:1.5;">Sign in with <strong>@${safeUser}</strong>. If you also forgot your password, tap <strong>Forgot password?</strong> in Chorus to reset it using a 6-digit code.</p>
  </div>
</body></html>`;
  const res = await fetch("https://api.brevo.com/v3/smtp/email", {
    method: "POST",
    headers: {
      "api-key": env.BREVO_API_KEY,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify({
      sender: { name: "Chorus Music", email: env.RESET_EMAIL_FROM },
      to: [{ email: toEmail, name: safeName }],
      subject: "Recover your Chorus Music username",
      textContent,
      htmlContent,
    }),
  });
  if (!res.ok) {
    const errBody = await res.text().catch(() => "");
    console.error("Brevo reset email failed:", res.status, errBody.slice(0, 300));
  }
  return res.ok;
}

const EMAIL_LOGO_URL =
  "https://raw.githubusercontent.com/chorus-mu/Chorus-Music/main/androidApp/src/main/res/drawable/ic_launcher_nobg.png";

function emailLogoHeaderHtml(): string {
  return `<div style="display:flex;align-items:center;gap:10px;margin-bottom:16px;">
      <img src="${EMAIL_LOGO_URL}" width="32" height="32" alt="Chorus Music" style="display:block;border-radius:9px;border:0;" />
      <span style="font-size:15px;font-weight:700;color:#F5F5F7;">Chorus Music</span>
    </div>`;
}

async function sendEmailChangedNotice(
  env: AuthEnv,
  oldEmail: string,
  displayName: string,
): Promise<void> {
  if (!env.BREVO_API_KEY || !env.RESET_EMAIL_FROM) return;
  const safeName = displayName.replace(/[<>&"']/g, "");
  const htmlContent = `<!doctype html><html><body style="background:#0B0B0D;color:#F5F5F7;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;padding:24px;">
  <div style="max-width:440px;margin:0 auto;background:#141418;border:1px solid #26262C;border-radius:18px;padding:24px;">
    ${emailLogoHeaderHtml()}
    <h2 style="margin:0 0 8px;">Recovery email changed</h2>
    <p style="color:#A1A1AA;font-size:14px;line-height:1.5;">Hi ${safeName}, the recovery email for your Chorus Music account was just changed. If this wasn't you, reset your password or contact support immediately.</p>
  </div>
</body></html>`;
  await fetch("https://api.brevo.com/v3/smtp/email", {
    method: "POST",
    headers: {
      "api-key": env.BREVO_API_KEY,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify({
      sender: { name: "Chorus Music", email: env.RESET_EMAIL_FROM },
      to: [{ email: oldEmail, name: safeName }],
      subject: "Your Chorus recovery email was changed",
      textContent: `Hi ${safeName},\n\nThe recovery email for your Chorus Music account was just changed. If this wasn't you, reset your password or contact support immediately.\n\n— Chorus Music (chorusmusic.fun)`,
      htmlContent,
    }),
  }).catch(() => {});
}

async function sendWelcomeEmail(
  env: AuthEnv,
  toEmail: string,
  displayName: string,
  username: string,
): Promise<void> {
  if (!env.BREVO_API_KEY || !env.RESET_EMAIL_FROM) return;
  const safeName = displayName.replace(/[<>&"']/g, "");
  const safeUser = username.replace(/[<>&"']/g, "");
  const textContent = `Hi ${safeName},\n\nWelcome to Chorus Music! Your account (@${safeUser}) has been created and is ready to use.\n\n— Chorus Music (chorusmusic.fun)`;
  const htmlContent = `<!doctype html><html><body style="background:#0B0B0D;color:#F5F5F7;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;padding:24px;">
  <div style="max-width:440px;margin:0 auto;background:#141418;border:1px solid #26262C;border-radius:18px;padding:24px;">
    ${emailLogoHeaderHtml()}
    <h2 style="margin:0 0 8px;">Welcome to Chorus Music</h2>
    <p style="color:#A1A1AA;font-size:14px;line-height:1.5;">Hi ${safeName}, your Chorus account (<strong>@${safeUser}</strong>) has been created successfully.</p>
    <p style="color:#6E6E78;font-size:12px;margin-top:18px;">If you didn't create this account, please ignore this message or contact support.</p>
  </div>
</body></html>`;
  await fetch("https://api.brevo.com/v3/smtp/email", {
    method: "POST",
    headers: {
      "api-key": env.BREVO_API_KEY,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify({
      sender: { name: "Chorus Music", email: env.RESET_EMAIL_FROM },
      to: [{ email: toEmail, name: safeName }],
      subject: "Welcome to Chorus Music — your account is ready",
      textContent,
      htmlContent,
    }),
  }).catch(() => {});
}

async function sendNewLoginEmail(
  env: AuthEnv,
  toEmail: string,
  displayName: string,
  username: string,
  whenIso: string,
): Promise<void> {
  if (!env.BREVO_API_KEY || !env.RESET_EMAIL_FROM) return;
  const safeName = displayName.replace(/[<>&"']/g, "");
  const safeUser = username.replace(/[<>&"']/g, "");
  const textContent = `Hi ${safeName},\n\nA new sign-in to your Chorus Music account (@${safeUser}) just occurred at ${whenIso}.\n\nIf this wasn't you, reset your password right away and revoke active devices.\n\n— Chorus Music (chorusmusic.fun)`;
  const htmlContent = `<!doctype html><html><body style="background:#0B0B0D;color:#F5F5F7;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;padding:24px;">
  <div style="max-width:440px;margin:0 auto;background:#141418;border:1px solid #26262C;border-radius:18px;padding:24px;">
    ${emailLogoHeaderHtml()}
    <h2 style="margin:0 0 8px;">New sign-in to your Chorus account</h2>
    <p style="color:#A1A1AA;font-size:14px;line-height:1.5;">Hi ${safeName}, we noticed a new login to <strong>@${safeUser}</strong> on <strong>${whenIso}</strong>.</p>
    <p style="color:#6E6E78;font-size:12px;margin-top:18px;">If this was you, no action is needed. If not, reset your password immediately and sign out all devices.</p>
  </div>
</body></html>`;
  await fetch("https://api.brevo.com/v3/smtp/email", {
    method: "POST",
    headers: {
      "api-key": env.BREVO_API_KEY,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify({
      sender: { name: "Chorus Music", email: env.RESET_EMAIL_FROM },
      to: [{ email: toEmail, name: safeName }],
      subject: "New sign-in to your Chorus account",
      textContent,
      htmlContent,
    }),
  }).catch(() => {});
}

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
    if (url.pathname === "/api/soundprint-title" && request.method === "POST") {
      return handleSoundprintTitle(request, env as AuthEnv);
    }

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
        if (user.email) {
          ctx.waitUntil(sendWelcomeEmail(authEnv, user.email, user.displayName || user.username, user.username));
        }
        return authJson({ user, sessionToken }, 201);
      }

      if (url.pathname === "/auth/turnstile/config" && request.method === "GET") {
        const enabled = Boolean(authEnv.TURNSTILE_SITE_KEY && authEnv.TURNSTILE_SECRET_KEY);
        return authJson({ enabled });
      }

      if (url.pathname === "/auth/turnstile" && request.method === "GET") {
        const siteKey = authEnv.TURNSTILE_SITE_KEY ?? "";
        const theme = url.searchParams.get("theme") === "light" ? "light" : "dark";
        const bg = "transparent";
        if (!siteKey) {
          return new Response(
            `<!doctype html><html><body style="margin:0;background:${bg};"></body></html>`,
            { status: 200, headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } },
          );
        }
        const safeKey = siteKey.replace(/[^a-zA-Z0-9_-]/g, "");
        const html = `<!doctype html><html><head>
<meta name="viewport" content="width=device-width,initial-scale=1">
<script src="https://challenges.cloudflare.com/turnstile/v0/api.js" async defer></script>
<style>html,body{margin:0;padding:0;background:${bg};width:100%;display:flex;align-items:center;justify-content:center;min-height:72px;overflow:hidden;}.cf-turnstile{width:100%;}</style>
</head><body>
<div class="cf-turnstile" data-sitekey="${safeKey}" data-theme="${theme}" data-size="flexible" data-callback="onTurnstileOk" data-expired-callback="onTurnstileClear" data-error-callback="onTurnstileClear"></div>
<script>
function onTurnstileOk(t){ if(window.ChorusTurnstile) window.ChorusTurnstile.onToken(t); }
function onTurnstileClear(){ if(window.ChorusTurnstile) window.ChorusTurnstile.onToken(""); }
</script>
</body></html>`;
        return new Response(html, {
          status: 200,
          headers: {
            "Content-Type": "text/html; charset=utf-8",
            "Cache-Control": "no-store",
            "X-Content-Type-Options": "nosniff",
          },
        });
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
        const turnstileToken = typeof body.turnstileToken === "string" ? body.turnstileToken : "";
        const okHuman = await verifyTurnstileToken(
          authEnv,
          turnstileToken,
          request.headers.get("CF-Connecting-IP"),
        );
        if (!okHuman) {
          return authJson({ error: "verification_failed", message: "Please complete the human verification check." }, 403);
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
        if (user.email) {
          const whenIso = new Date().toISOString().replace("T", " ").slice(0, 19) + " UTC";
          ctx.waitUntil(sendNewLoginEmail(authEnv, user.email, user.displayName || user.username, user.username, whenIso));
        }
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
        const res = await stub.fetch("https://account/?action=profile", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ...body, expectedEpoch: resolved.session.sessionEpoch }),
        });
        if (!res.ok) return res;
        const data = (await res.json()) as { user: PublicUser; previousEmail?: string; merged?: boolean };
        if (data.previousEmail) {
          await sendEmailChangedNotice(authEnv, data.previousEmail, data.user.displayName);
        }
        return authJson({ user: data.user, ...(data.merged ? { merged: true } : {}) });
      }

      if (url.pathname === "/auth/security-challenges" && request.method === "GET") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        return stub.fetch(`https://account/?action=get_security_challenge&epoch=${resolved.session.sessionEpoch}`, {
          method: "GET",
        });
      }

      if (url.pathname === "/auth/security-challenges/deny" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown> = {};
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        return stub.fetch("https://account/?action=deny_security_challenge", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            id: typeof body.id === "string" ? body.id : "",
            expectedEpoch: resolved.session.sessionEpoch,
          }),
        });
      }

      if (url.pathname === "/auth/backup/sign" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown> = {};
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        return stub.fetch("https://account/?action=sign_backup_manifest", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            sha256: typeof body.sha256 === "string" ? body.sha256 : "",
            expectedEpoch: resolved.session.sessionEpoch,
          }),
        });
      }

      if (url.pathname === "/auth/backup/verify" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown> = {};
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        return stub.fetch("https://account/?action=verify_backup_manifest", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            ownerUserId: typeof body.ownerUserId === "string" ? body.ownerUserId : "",
            sha256: typeof body.sha256 === "string" ? body.sha256 : "",
            signature: typeof body.signature === "string" ? body.signature : "",
            signedAt: Number(body.signedAt),
            expectedEpoch: resolved.session.sessionEpoch,
          }),
        });
      }

      if (url.pathname === "/auth/email/verify/link" && request.method === "GET") {
        const htmlHeaders = {
          "Content-Type": "text/html; charset=utf-8",
          "Cache-Control": "no-store",
          "Referrer-Policy": "no-referrer",
          "X-Content-Type-Options": "nosniff",
        };
        const username = normalizeUsername(url.searchParams.get("u") ?? "");
        const token = (url.searchParams.get("t") ?? "").trim().toLowerCase();
        if (!isValidUsername(username) || !/^[a-f0-9]{48}$/.test(token)) {
          return new Response(
            `<!doctype html><html><body style="background:#0B0B0D;color:#fff;font-family:system-ui;padding:40px;text-align:center;"><h2>Invalid verification link</h2><p style="color:#9a9aa6;">Please request a new link from the Chorus app.</p></body></html>`,
            { status: 400, headers: htmlHeaders },
          );
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${username}`));
        const res = await stub.fetch("https://account/?action=confirm_email_verification_link", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ token }),
        });
        if (!res.ok) {
          return new Response(
            `<!doctype html><html><body style="background:#0B0B0D;color:#fff;font-family:system-ui;padding:40px;text-align:center;"><h2>Link expired or invalid</h2><p style="color:#9a9aa6;">Please request a new verification email in Chorus.</p></body></html>`,
            { status: 400, headers: htmlHeaders },
          );
        }
        const data = (await res.json()) as { user: PublicUser; previousEmail?: string; verifiedEmail?: string };
        if (data.verifiedEmail) {
          const newHash = await hashEmailIndexKey(data.verifiedEmail);
          const idxStub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`email:${newHash}`));
          await idxStub.fetch("https://account/?action=set_email_index", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ username }),
          }).catch(() => undefined);
        }
        if (data.previousEmail) {
          const oldHash = await hashEmailIndexKey(data.previousEmail);
          const oldStub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`email:${oldHash}`));
          await oldStub.fetch("https://account/?action=delete_email_index", { method: "POST" }).catch(() => undefined);
          await sendEmailChangedNotice(
            authEnv,
            data.previousEmail,
            data.user.displayName || username,
          ).catch(() => undefined);
        }
        return new Response(
          `<!doctype html><html><body style="background:#0B0B0D;color:#fff;font-family:system-ui;padding:40px;text-align:center;"><h2>Email verified!</h2><p style="color:#b4b4be;">Your recovery email for <strong>@${username}</strong> is now confirmed.</p><p style="margin-top:24px;"><a href="chorusmusic://email-verified" style="display:inline-block;background:#fff;color:#0B0B0D;text-decoration:none;font-weight:700;padding:12px 24px;border-radius:999px;">Return to Chorus</a></p></body></html>`,
          { status: 200, headers: htmlHeaders },
        );
      }

      if (url.pathname === "/auth/email/verify/request" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown> = {};
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        const res = await stub.fetch("https://account/?action=request_email_verification", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            email: typeof body.email === "string" ? body.email : "",
            expectedEpoch: resolved.session.sessionEpoch,
          }),
        });
        if (!res.ok) return res;
        const data = (await res.json()) as {
          send?: boolean;
          email?: string;
          displayName?: string;
          otp?: string;
          linkToken?: string;
        };
        if (data.send && data.email && data.otp && data.linkToken) {
          const verifyUrl = `${url.origin}/auth/email/verify/link?u=${encodeURIComponent(resolved.user.username)}&t=${encodeURIComponent(data.linkToken)}`;
          const sent = await sendEmailVerifyLinkAndCodeViaBrevo(
            authEnv,
            data.email,
            data.displayName || resolved.user.username,
            data.otp,
            verifyUrl,
          ).catch(() => false);
          if (!sent) {
            return authJson({
              error: "email_send_failed",
              message: "Could not send verification email right now. Check server email configuration.",
            }, 502);
          }
        }
        return authJson({ ok: true, message: "Verification link & code sent to your email." });
      }

      if (url.pathname === "/auth/email/verify/confirm" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown> = {};
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        const res = await stub.fetch("https://account/?action=confirm_email_verification", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            otp: typeof body.otp === "string" ? body.otp : "",
            expectedEpoch: resolved.session.sessionEpoch,
          }),
        });
        if (!res.ok) return res;
        const data = (await res.json()) as { user: PublicUser; previousEmail?: string; verifiedEmail?: string };
        if (data.verifiedEmail) {
          const newHash = await hashEmailIndexKey(data.verifiedEmail);
          const idxStub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`email:${newHash}`));
          await idxStub.fetch("https://account/?action=set_email_index", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ username: resolved.user.username }),
          }).catch(() => undefined);
        }
        if (data.previousEmail) {
          const oldHash = await hashEmailIndexKey(data.previousEmail);
          const oldStub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`email:${oldHash}`));
          await oldStub.fetch("https://account/?action=delete_email_index", { method: "POST" }).catch(() => undefined);
          await sendEmailChangedNotice(
            authEnv,
            data.previousEmail,
            data.user.displayName || resolved.user.username,
          ).catch(() => undefined);
        }
        return authJson({ ok: true, user: data.user });
      }

      if (url.pathname === "/auth/account/recover" && request.method === "POST") {
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown> = {};
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const turnstileToken = typeof body.turnstileToken === "string" ? body.turnstileToken : "";
        const okHuman = await verifyTurnstileToken(
          authEnv,
          turnstileToken,
          request.headers.get("CF-Connecting-IP"),
        );
        if (!okHuman) {
          return authJson({ error: "verification_failed", message: "Please complete the human verification check." }, 403);
        }
        const email = typeof body.email === "string" ? body.email.trim().toLowerCase() : "";
        if (email.length >= 5 && email.includes("@") && email.length <= 254) {
          const hash = await hashEmailIndexKey(email);
          const idxStub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`email:${hash}`));
          const idxRes = await idxStub.fetch("https://account/?action=get_email_index", { method: "GET" });
          if (idxRes.ok) {
            const idxData = (await idxRes.json()) as { username?: string };
            if (idxData.username && isValidUsername(idxData.username)) {
              const acctStub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${idxData.username}`));
              const acctRes = await acctStub.fetch("https://account/?action=get", { method: "GET" });
              const displayName = acctRes.ok
                ? (((await acctRes.json()) as { user?: PublicUser }).user?.displayName || idxData.username)
                : idxData.username;
              await sendAccountRecoveryEmailViaBrevo(
                authEnv,
                email,
                idxData.username,
                displayName,
              ).catch(() => false);
            }
          }
        }
        // Always return generic success to prevent email/account enumeration.
        return authJson({
          ok: true,
          message: "If an account is linked to this email, we've sent your username to it. You can then sign in or reset your password.",
        });
      }

      if (url.pathname === "/auth/recovery-codes/generate" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        return stub.fetch("https://account/?action=generate_recovery_codes", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ expectedEpoch: resolved.session.sessionEpoch }),
        });
      }

      if (url.pathname === "/auth/password/forgot" && request.method === "POST") {
        const raw = await request.text();
        if (raw.length > MAX_AUTH_BODY_BYTES) return authJson({ error: "payload_too_large" }, 413);
        let body: Record<string, unknown>;
        try {
          body = JSON.parse(raw || "{}") as Record<string, unknown>;
        } catch {
          return authJson({ error: "invalid_json" }, 400);
        }
        const username = normalizeUsername(body.username);
        const rawChannel = typeof body.channel === "string" ? body.channel.trim().toLowerCase() : "both";
        const channel = rawChannel === "email" || rawChannel === "device" ? rawChannel : "both";
        const requesterDevice = typeof body.requesterDevice === "string" ? body.requesterDevice : "";
        if (isValidUsername(username)) {
          const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${username}`));
          const res = await stub.fetch("https://account/?action=prepare_reset", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ channel, requesterDevice }),
          });
          if (res.ok) {
            const data = (await res.json()) as {
              send?: boolean;
              email?: string;
              displayName?: string;
              otp?: string;
            };
            if (data.send && data.email && data.otp) {
              await sendResetEmailViaBrevo(
                authEnv,
                data.email,
                data.displayName || username,
                data.otp,
              ).catch(() => false);
            }
          }
        }
        // Always return generic success to prevent account/email enumeration.
        return authJson({
          ok: true,
          message:
            channel === "device"
              ? "If your account has a signed-in Chorus device, a 6-digit code has been sent there."
              : channel === "email"
                ? "If an email is linked to this account, a 6-digit reset code has been sent."
                : "If your account has a linked email or signed-in Chorus device, a 6-digit code has been sent.",
        });
      }

      if (url.pathname === "/auth/password/reset" && request.method === "POST") {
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
          return authJson({ error: "invalid_username", message: "Enter a valid username." }, 400);
        }
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${username}`));
        const res = await stub.fetch("https://account/?action=reset_password", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(body),
        });
        if (!res.ok) return res;
        const { user, sessionEpoch } = (await res.json()) as { user: PublicUser; sessionEpoch: number };
        const sessionToken = await createSession(authEnv, user, sessionEpoch);
        if (user.email) {
          const whenIso = new Date().toISOString().replace("T", " ").slice(0, 19) + " UTC";
          ctx.waitUntil(sendNewLoginEmail(authEnv, user.email, user.displayName || user.username, user.username, whenIso));
        }
        return authJson({ user, sessionToken });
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

      if (url.pathname === "/auth/clear-data" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        return stub.fetch("https://account/?action=clear_account_data", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ expectedEpoch: resolved.session.sessionEpoch }),
        });
      }

      if (url.pathname === "/auth/delete" && request.method === "POST") {
        const resolved = await resolveSession(authEnv, request);
        if (!resolved) return authJson({ error: "unauthorized" }, 401);
        const stub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`handle:${resolved.user.username}`));
        const res = await stub.fetch("https://account/?action=delete_account", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ expectedEpoch: resolved.session.sessionEpoch }),
        });
        if (!res.ok) return res;
        const deleted = (await res.json().catch(() => ({}))) as { userId?: string; email?: string };
        if (deleted.email) {
          const emailHash = await hashEmailIndexKey(deleted.email);
          const idxStub = authEnv.ACCOUNT_DO.get(authEnv.ACCOUNT_DO.idFromName(`email:${emailHash}`));
          await idxStub.fetch("https://account/?action=delete_email_index", { method: "POST" }).catch(() => undefined);
        }
        // Also remove uploaded avatar and active session.
        const avatarStub = authEnv.AVATAR_DO.get(authEnv.AVATAR_DO.idFromName(`avatar:${resolved.user.userId}`));
        await avatarStub.fetch(`https://avatar/?userId=${encodeURIComponent(resolved.user.userId)}`, {
          method: "DELETE",
        }).catch(() => {});
        const sessStub = authEnv.SESSION_DO.get(authEnv.SESSION_DO.idFromName(`session:${resolved.tokenHash}`));
        await sessStub.fetch("https://session/", { method: "DELETE" });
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

    // Chorus Blend REST endpoints (backed by BlendDO SQLite Durable Object)
    if (url.pathname === "/blend/create" && request.method === "POST") {
      const contentLen = Number(request.headers.get("Content-Length") ?? "0");
      if (contentLen > MAX_BLEND_BODY_BYTES) {
        return withBlendCors(Response.json({ error: "payload_too_large" }, { status: 413 }));
      }
      const session = await resolveSession(env as AuthEnv, request);
      if (!session) {
        return withBlendCors(Response.json({ error: "unauthorized" }, { status: 401 }));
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
      if (suffix === "/join" && request.method === "POST") {
        const session = await resolveSession(env as AuthEnv, request);
        if (!session) {
          return withBlendCors(Response.json({ error: "unauthorized" }, { status: 401 }));
        }
      }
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

    // Public lightweight room status check for the Jamming Re-Enter card & Room Name/Avatar preview.
    const roomInfoMatch = url.pathname.match(/^\/room\/info\/([A-Za-z0-9]{4,10})$/);
    if (request.method === "GET" && roomInfoMatch) {
      const code = roomInfoMatch[1].toUpperCase();
      const stub = env.ROOM_DO.get(env.ROOM_DO.idFromName(`lt:${code}`));
      const res = await stub.fetch("https://room/info");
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
