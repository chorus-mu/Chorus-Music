import { DurableObject } from "cloudflare:workers";

export interface TasteTrack {
  id: string;
  title: string;
  artist: string;
  artistId?: string;
  thumbnail?: string;
  durationMs?: number;
  weight: number;
}

export interface TasteArtist {
  id: string;
  name: string;
  thumbnail?: string;
  weight: number;
}

export interface TasteSnapshot {
  userId: string;
  displayName: string;
  avatar?: string;
  topTracks: TasteTrack[];
  topArtists: TasteArtist[];
  updatedAt: number;
}

export interface BlendTrack extends TasteTrack {
  source: "both" | "member";
  fromUserIds: string[];
  fromNames: string[];
}

export interface BlendSharedArtist {
  id: string;
  name: string;
  thumbnail?: string;
  score: number;
}

export interface BlendWildCard {
  userId: string;
  displayName: string;
  avatar?: string;
  track: TasteTrack;
}

export interface BlendBreakdown {
  artistPct: number;
  trackPct: number;
  synergyPct: number;
}

export interface BlendPairScore {
  aName: string;
  bName: string;
  score: number;
}

export interface BlendStoryData {
  matchScore: number;
  scoreDelta: number;
  tierLabel: string;
  overlapRatio: number;
  breakdown: BlendBreakdown;
  pairwiseScores: BlendPairScore[];
  signatureSharedTrack: BlendTrack | null;
  sharedArtists: BlendSharedArtist[];
  wildCards: BlendWildCard[];
  energySummary: string;
  lastUpdatedAt: number;
}

export interface BlendResponse {
  token: string;
  inviteCode: string;
  inviteExpiresAt: number;
  inviteLink: string;
  deepLink: string;
  isFull: boolean;
  maxMembers: number;
  customTitle?: string;
  playlistTitle: string;
  members: Array<{ userId: string; displayName: string; avatar?: string; updatedAt: number }>;
  tracks: BlendTrack[];
  story: BlendStoryData;
  updatedAt: number;
}

const MAX_MEMBERS = 10;
const INVITE_TTL_MS = 72 * 60 * 60 * 1000;
const MAX_TRACKS_PER_MEMBER = 50;
const MAX_ARTISTS_PER_MEMBER = 30;
const MAX_AVATAR_LEN = 65_536;
const BLEND_PLAYLIST_SIZE = 50;
const ARTIST_SPACING = 2;

export function randomBlendToken(): string {
  const bytes = new Uint8Array(12);
  crypto.getRandomValues(bytes);
  return [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export function randomInviteNonce(): string {
  const bytes = new Uint8Array(4);
  crypto.getRandomValues(bytes);
  return [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export function parseInviteCode(raw: string): { token: string; nonce: string | null } | null {
  const clean = raw.trim().toLowerCase();
  const withNonce = clean.match(/^([a-f0-9]{16,32})-([a-f0-9]{8})$/);
  if (withNonce) {
    return { token: withNonce[1], nonce: withNonce[2] };
  }
  const tokenOnly = clean.match(/^([a-f0-9]{16,32})$/);
  if (tokenOnly) {
    return { token: tokenOnly[1], nonce: null };
  }
  return null;
}

function escapeHtml(input: string): string {
  return input
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

export function renderBlendInviteHtml(params: {
  status: "ok" | "full" | "expired" | "not_found";
  inviteCode?: string;
  blend?: BlendResponse;
  publicBaseUrl: string;
}): string {
  const { status, inviteCode, blend, publicBaseUrl } = params;
  const base = publicBaseUrl.replace(/\/+$/, "");
  const shareUrl = inviteCode ? `${base}/b/${inviteCode}` : base;
  const deepLink = inviteCode ? `chorus://blend/${inviteCode}` : "chorus://blend";
  const title = blend?.playlistTitle || "Chorus Blend";
  const memberCount = blend?.members.length ?? 0;
  const inviterNames = blend?.members.map((m) => m.displayName).filter(Boolean) ?? [];
  const leadInviter = inviterNames[0] || "A friend";
  const heading =
    status === "not_found"
      ? "Blend invite not found"
      : status === "expired"
        ? "This invite link expired"
        : status === "full"
          ? `${title} is full`
          : `Join ${title}`;
  const description =
    status === "not_found"
      ? "This Chorus Blend link doesn't exist or was removed."
      : status === "expired"
        ? "Ask a member of this Blend to tap Invite More for a fresh link."
        : status === "full"
          ? `This Blend already has ${memberCount}/${MAX_MEMBERS} members.`
          : inviterNames.length >= 2
            ? `${leadInviter} and ${inviterNames.length - 1} other${inviterNames.length > 2 ? "s" : ""} invited you to a shared Chorus Blend (${memberCount}/${MAX_MEMBERS} members).`
            : `${leadInviter} invited you to combine your listening history into a daily-updating Chorus Blend (${memberCount}/${MAX_MEMBERS} members).`;
  const expiresText =
    status === "ok" && blend?.inviteExpiresAt
      ? `Link expires ${new Date(blend.inviteExpiresAt).toUTCString().replace(" GMT", " UTC")}`
      : "";
  const canOpen = status === "ok";
  const ogTitle = escapeHtml(heading);
  const ogDesc = escapeHtml(description);
  const ogUrl = escapeHtml(shareUrl);
  const safeDeepLink = escapeHtml(deepLink);
  const safeCode = escapeHtml(inviteCode || "");
  const avatarInitials = (blend?.members ?? [])
    .slice(0, 4)
    .map((m) => escapeHtml((m.displayName.trim()[0] || "?").toUpperCase()));

  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${ogTitle} — Chorus Blend</title>
  <meta property="og:type" content="website" />
  <meta property="og:title" content="${ogTitle}" />
  <meta property="og:description" content="${ogDesc}" />
  <meta property="og:url" content="${ogUrl}" />
  <meta name="twitter:card" content="summary" />
  <meta name="twitter:title" content="${ogTitle}" />
  <meta name="twitter:description" content="${ogDesc}" />
  <meta name="theme-color" content="#0a0a0c" />
  <style>
    :root { color-scheme: dark light; --bg:#0a0a0c; --card:#141418; --border:#27272c; --fg:#f4f4f6; --muted:#9a9aa4; --accent:#d71921; --btn:#f4f4f6; --btnfg:#0a0a0c; }
    @media (prefers-color-scheme: light) {
      :root { --bg:#f4f4f6; --card:#ffffff; --border:#d4d4d8; --fg:#0a0a0c; --muted:#636366; --btn:#0a0a0c; --btnfg:#ffffff; }
    }
    * { box-sizing:border-box; margin:0; padding:0; }
    body { font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; background:var(--bg); color:var(--fg); min-height:100vh; display:flex; align-items:center; justify-content:center; padding:24px; }
    .card { width:100%; max-width:420px; background:var(--card); border:1px solid var(--border); border-radius:24px; padding:28px 24px; text-align:center; }
    .badge { display:inline-flex; align-items:center; gap:6px; font-size:11px; font-weight:700; letter-spacing:.08em; text-transform:uppercase; color:var(--muted); border:1px solid var(--border); border-radius:999px; padding:5px 12px; margin-bottom:18px; }
    .dot { width:6px; height:6px; border-radius:999px; background:var(--accent); }
    .avatars { display:flex; justify-content:center; margin-bottom:18px; }
    .av { width:44px; height:44px; border-radius:999px; border:2px solid var(--card); background:var(--border); color:var(--fg); display:flex; align-items:center; justify-content:center; font-weight:700; font-size:16px; margin-left:-10px; }
    .av:first-child { margin-left:0; }
    h1 { font-size:22px; line-height:1.25; margin-bottom:10px; }
    p { font-size:14px; line-height:1.5; color:var(--muted); margin-bottom:20px; }
    .btn { display:block; width:100%; text-decoration:none; font-weight:600; font-size:14px; padding:13px 16px; border-radius:999px; cursor:pointer; border:1px solid transparent; transition:opacity .15s; }
    .btn-primary { background:var(--btn); color:var(--btnfg); margin-bottom:10px; }
    .btn-secondary { background:transparent; color:var(--fg); border-color:var(--border); }
    .btn:active { opacity:.82; }
    .meta { margin-top:16px; font-size:12px; color:var(--muted); }
    .code { margin-top:10px; font-family:ui-monospace,SFMono-Regular,Menlo,monospace; font-size:12px; color:var(--muted); word-break:break-all; }
  </style>
</head>
<body>
  <main class="card">
    <div class="badge"><span class="dot"></span>Chorus Blend</div>
    ${avatarInitials.length ? `<div class="avatars">${avatarInitials.map((i) => `<div class="av">${i}</div>`).join("")}</div>` : ""}
    <h1>${ogTitle}</h1>
    <p>${ogDesc}</p>
    ${canOpen ? `<a class="btn btn-primary" href="${safeDeepLink}">Open in Chorus</a>` : ""}
    ${safeCode ? `<button class="btn btn-secondary" id="copyBtn" type="button">Copy Invite Link</button>` : ""}
    ${expiresText ? `<div class="meta">${escapeHtml(expiresText)}</div>` : ""}
    ${safeCode ? `<div class="code">${safeCode}</div>` : ""}
  </main>
  <script>
    (function(){
      var b = document.getElementById('copyBtn');
      if (!b) return;
      var text = ${JSON.stringify(shareUrl)};
      b.addEventListener('click', function(){
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(text).then(function(){ b.textContent = 'Copied!'; });
        } else {
          var t = document.createElement('textarea');
          t.value = text;
          document.body.appendChild(t);
          t.select();
          document.execCommand('copy');
          document.body.removeChild(t);
          b.textContent = 'Copied!';
        }
      });
    })();
  </script>
</body>
</html>`;
}

function sanitizeAvatar(raw?: string): string | undefined {
  if (!raw || typeof raw !== "string") return undefined;
  const trimmed = raw.trim();
  if (trimmed.length > MAX_AVATAR_LEN) return undefined;
  if (/^\/avatar\/[A-Za-z0-9._-]{2,64}(\?v=\d+)?$/.test(trimmed)) return trimmed;
  if (/^data:image\/(jpeg|jpg|png|webp|gif);base64,[A-Za-z0-9+/=]+$/i.test(trimmed)) return trimmed;
  if (/^https?:\/\//i.test(trimmed)) return trimmed;
  return undefined;
}

function normalizeTrackKey(t: { id: string; title: string; artist: string }): string {
  return `${t.title.trim().toLowerCase()}::${t.artist.trim().toLowerCase()}`;
}

function sanitizeSnapshot(raw: unknown): TasteSnapshot | null {
  if (!raw || typeof raw !== "object") return null;
  const obj = raw as Record<string, unknown>;
  const userId = typeof obj.userId === "string" ? obj.userId.trim().slice(0, 64) : "";
  const displayName = typeof obj.displayName === "string" ? obj.displayName.trim().slice(0, 48) : "";
  if (!userId || !displayName) return null;

  const rawTracks = Array.isArray(obj.topTracks) ? obj.topTracks.slice(0, MAX_TRACKS_PER_MEMBER) : [];
  const topTracks: TasteTrack[] = [];
  for (const item of rawTracks) {
    if (!item || typeof item !== "object") continue;
    const t = item as Record<string, unknown>;
    const id = typeof t.id === "string" ? t.id.trim().slice(0, 64) : "";
    const title = typeof t.title === "string" ? t.title.trim().slice(0, 140) : "";
    const artist = typeof t.artist === "string" ? t.artist.trim().slice(0, 140) : "";
    if (!id || !title) continue;
    const weight = typeof t.weight === "number" && Number.isFinite(t.weight) ? Math.min(1, Math.max(0.05, t.weight)) : 0.5;
    topTracks.push({
      id,
      title,
      artist,
      artistId: typeof t.artistId === "string" ? t.artistId.slice(0, 64) : undefined,
      thumbnail: typeof t.thumbnail === "string" && /^https?:\/\//i.test(t.thumbnail) ? t.thumbnail : undefined,
      durationMs: typeof t.durationMs === "number" && Number.isFinite(t.durationMs) ? t.durationMs : undefined,
      weight,
    });
  }

  const rawArtists = Array.isArray(obj.topArtists) ? obj.topArtists.slice(0, MAX_ARTISTS_PER_MEMBER) : [];
  const topArtists: TasteArtist[] = [];
  for (const item of rawArtists) {
    if (!item || typeof item !== "object") continue;
    const a = item as Record<string, unknown>;
    const name = typeof a.name === "string" ? a.name.trim().slice(0, 100) : "";
    const id = typeof a.id === "string" && a.id.trim() ? a.id.trim().slice(0, 64) : name.toLowerCase();
    if (!name) continue;
    const weight = typeof a.weight === "number" && Number.isFinite(a.weight) ? Math.min(1, Math.max(0.05, a.weight)) : 0.5;
    topArtists.push({
      id,
      name,
      thumbnail: typeof a.thumbnail === "string" && /^https?:\/\//i.test(a.thumbnail) ? a.thumbnail : undefined,
      weight,
    });
  }

  return {
    userId,
    displayName,
    avatar: sanitizeAvatar(typeof obj.avatar === "string" ? obj.avatar : undefined),
    topTracks,
    topArtists,
    updatedAt: Date.now(),
  };
}

function formatBlendTitle(names: string[]): string {
  const clean = names.map((n) => n.trim()).filter(Boolean);
  if (clean.length === 0) return "Chorus Blend";
  if (clean.length === 1) return `${clean[0]}'s Blend`;
  if (clean.length <= 4) return clean.join(" + ");
  return `${clean.slice(0, 3).join(" + ")} + ${clean.length - 3} others`;
}

function tierForScore(score: number): string {
  if (score >= 90) return "Soulmates";
  if (score >= 70) return "In Sync";
  if (score >= 45) return "Great Chemistry";
  return "Opposites Attract";
}

function computeBlend(
  token: string,
  snapshots: TasteSnapshot[],
  previousScore: number | null = null,
  opts?: {
    publicBaseUrl?: string;
    inviteNonce?: string;
    inviteExpiresAt?: number;
    customTitle?: string;
  },
): BlendResponse {
  const members = snapshots.map((s) => ({
    userId: s.userId,
    displayName: s.displayName,
    avatar: s.avatar,
    updatedAt: s.updatedAt,
  }));

  // 1. Pairwise Taste Match Score (artists 45%, tracks 35%, synergy 20%)
  let artistJaccard = 0;
  let trackJaccard = 0;
  const pairwiseScores: BlendPairScore[] = [];
  if (snapshots.length >= 2) {
    let pairs = 0;
    let aSum = 0;
    let tSum = 0;
    for (let i = 0; i < snapshots.length; i++) {
      for (let j = i + 1; j < snapshots.length; j++) {
        pairs++;
        const mapAi = new Map(snapshots[i].topArtists.map((a) => [a.name.toLowerCase(), a.weight]));
        const mapAj = new Map(snapshots[j].topArtists.map((a) => [a.name.toLowerCase(), a.weight]));
        const keysA = new Set([...mapAi.keys(), ...mapAj.keys()]);
        let minA = 0;
        let maxA = 0;
        for (const k of keysA) {
          const wi = mapAi.get(k) ?? 0;
          const wj = mapAj.get(k) ?? 0;
          minA += Math.min(wi, wj);
          maxA += Math.max(wi, wj);
        }
        const pairArtist = maxA > 0 ? minA / maxA : 0;
        aSum += pairArtist;

        const mapTi = new Map(snapshots[i].topTracks.map((t) => [normalizeTrackKey(t), t.weight]));
        const mapTj = new Map(snapshots[j].topTracks.map((t) => [normalizeTrackKey(t), t.weight]));
        const keysT = new Set([...mapTi.keys(), ...mapTj.keys()]);
        let minT = 0;
        let maxT = 0;
        for (const k of keysT) {
          const wi = mapTi.get(k) ?? 0;
          const wj = mapTj.get(k) ?? 0;
          minT += Math.min(wi, wj);
          maxT += Math.max(wi, wj);
        }
        const pairTrack = maxT > 0 ? minT / maxT : 0;
        tSum += pairTrack;

        const pairOverlap = Math.min(1, Math.max(0.08, pairArtist * 0.6 + pairTrack * 0.4));
        const pairSynergy = 0.55 + 0.45 * (1 - Math.abs(0.35 - pairOverlap));
        const pairScore = Math.round(
          Math.min(100, Math.max(15, (pairArtist * 0.45 + pairTrack * 0.35 + pairSynergy * 0.2) * 100))
        );
        pairwiseScores.push({
          aName: snapshots[i].displayName,
          bName: snapshots[j].displayName,
          score: pairScore,
        });
      }
    }
    artistJaccard = pairs > 0 ? aSum / pairs : 0;
    trackJaccard = pairs > 0 ? tSum / pairs : 0;
  } else if (snapshots.length === 1) {
    artistJaccard = 1;
    trackJaccard = 1;
  }

  const overlapRatio = Math.min(1, Math.max(0.08, artistJaccard * 0.6 + trackJaccard * 0.4));
  const synergy = snapshots.length >= 2 ? 0.55 + 0.45 * (1 - Math.abs(0.35 - overlapRatio)) : 1;
  const matchScore = Math.round(
    Math.min(100, Math.max(15, (artistJaccard * 0.45 + trackJaccard * 0.35 + synergy * 0.2) * 100))
  );
  const scoreDelta = previousScore !== null ? matchScore - previousScore : 0;
  const breakdown: BlendBreakdown = {
    artistPct: Math.round(artistJaccard * 100),
    trackPct: Math.round(trackJaccard * 100),
    synergyPct: Math.round(synergy * 100),
  };

  // 2. Shared artists
  const artistScores = new Map<string, { artist: TasteArtist; count: number; totalWeight: number }>();
  for (const s of snapshots) {
    for (const a of s.topArtists) {
      const k = a.name.toLowerCase();
      const prev = artistScores.get(k);
      if (prev) {
        prev.count++;
        prev.totalWeight += a.weight;
        if (!prev.artist.thumbnail && a.thumbnail) prev.artist.thumbnail = a.thumbnail;
      } else {
        artistScores.set(k, { artist: { ...a }, count: 1, totalWeight: a.weight });
      }
    }
  }
  const sharedArtists: BlendSharedArtist[] = [...artistScores.values()]
    .filter((v) => snapshots.length < 2 || v.count >= 2)
    .sort((a, b) => b.totalWeight - a.totalWeight)
    .slice(0, 5)
    .map((v) => ({
      id: v.artist.id,
      name: v.artist.name,
      thumbnail: v.artist.thumbnail,
      score: Math.min(1, v.totalWeight / Math.max(1, snapshots.length)),
    }));

  // 3. Merge tracks (shared anchors + member queues)
  const trackMap = new Map<string, { track: TasteTrack; fromUserIds: string[]; fromNames: string[]; weight: number }>();
  for (const s of snapshots) {
    for (const t of s.topTracks) {
      const k = normalizeTrackKey(t);
      const prev = trackMap.get(k);
      if (prev) {
        if (!prev.fromUserIds.includes(s.userId)) {
          prev.fromUserIds.push(s.userId);
          prev.fromNames.push(s.displayName);
        }
        prev.weight += t.weight;
      } else {
        trackMap.set(k, { track: t, fromUserIds: [s.userId], fromNames: [s.displayName], weight: t.weight });
      }
    }
  }

  const sharedTracks: BlendTrack[] = [...trackMap.values()]
    .filter((v) => v.fromUserIds.length >= 2)
    .sort((a, b) => b.weight - a.weight)
    .map((v) => ({
      ...v.track,
      source: "both",
      fromUserIds: v.fromUserIds,
      fromNames: v.fromNames,
    }));

  const perMember: BlendTrack[][] = snapshots.map((s) =>
    s.topTracks
      .filter((t) => (trackMap.get(normalizeTrackKey(t))?.fromUserIds.length ?? 0) === 1)
      .sort((a, b) => b.weight - a.weight)
      .map((t) => ({
        ...t,
        source: "member" as const,
        fromUserIds: [s.userId],
        fromNames: [s.displayName],
      }))
  );

  // Interleave with greedy artist spacing
  const out: BlendTrack[] = [];
  const usedKeys = new Set<string>();
  const recentArtists: string[] = [];

  const pushIfAllowed = (candidate: BlendTrack, force = false): boolean => {
    const k = normalizeTrackKey(candidate);
    if (usedKeys.has(k)) return false;
    const ak = (candidate.artistId || candidate.artist).toLowerCase();
    if (!force && recentArtists.includes(ak)) return false;
    out.push(candidate);
    usedKeys.add(k);
    recentArtists.push(ak);
    while (recentArtists.length > ARTIST_SPACING) recentArtists.shift();
    return true;
  };

  let sIdx = 0;
  const cursors = perMember.map(() => 0);
  let safety = 0;
  while (out.length < BLEND_PLAYLIST_SIZE && safety++ < 400) {
    let added = false;
    if (out.length % 5 === 0 && sIdx < sharedTracks.length) {
      added = pushIfAllowed(sharedTracks[sIdx++], false);
    }
    if (!added) {
      for (let m = 0; m < perMember.length && out.length < BLEND_PLAYLIST_SIZE; m++) {
        const list = perMember[m];
        while (cursors[m] < list.length) {
          const picked = list[cursors[m]++];
          if (pushIfAllowed(picked, false)) {
            added = true;
            break;
          }
        }
      }
    }
    if (!added) {
      // Relax spacing when pool is small
      for (const s of sharedTracks) if (pushIfAllowed(s, true)) added = true;
      for (const list of perMember) {
        for (const t of list) if (pushIfAllowed(t, true)) added = true;
      }
      if (!added) break;
    }
  }

  const wildCards: BlendWildCard[] = [];
  for (const s of snapshots) {
    const unique = s.topTracks.find((t) => (trackMap.get(normalizeTrackKey(t))?.fromUserIds.length ?? 0) === 1);
    const chosen = unique ?? s.topTracks[0];
    if (chosen) {
      wildCards.push({ userId: s.userId, displayName: s.displayName, avatar: s.avatar, track: chosen });
    }
  }

  const tierLabel = tierForScore(matchScore);
  const energySummary =
    snapshots.length < 2
      ? "Your personal soundprint — invite a friend to unlock your Taste Match %."
      : matchScore >= 80
        ? "Your rotations line up effortlessly with shared hooks and familiar moods."
        : matchScore >= 55
          ? "Strong common ground with fresh tracks for both of you to discover."
          : "Different worlds colliding — built for surprise favorites.";

  const now = Date.now();
  const base = (opts?.publicBaseUrl || "").replace(/\/+$/, "");
  const inviteCode = opts?.inviteNonce ? `${token}-${opts.inviteNonce}` : token;
  const inviteExpiresAt = opts?.inviteExpiresAt ?? now + INVITE_TTL_MS;
  const inviteLink = base ? `${base}/b/${inviteCode}` : `chorus://blend/${inviteCode}`;
  const deepLink = `chorus://blend/${inviteCode}`;
  const customTitle = opts?.customTitle?.trim() || undefined;
  return {
    token,
    inviteCode,
    inviteExpiresAt,
    inviteLink,
    deepLink,
    isFull: members.length >= MAX_MEMBERS,
    maxMembers: MAX_MEMBERS,
    customTitle,
    playlistTitle: customTitle || formatBlendTitle(members.map((m) => m.displayName)),
    members,
    tracks: out,
    story: {
      matchScore,
      scoreDelta,
      tierLabel,
      overlapRatio,
      breakdown,
      pairwiseScores,
      signatureSharedTrack: sharedTracks[0] ?? out[0] ?? null,
      sharedArtists,
      wildCards,
      energySummary,
      lastUpdatedAt: now,
    },
    updatedAt: now,
  };
}

export class BlendDO extends DurableObject {
  private token = "";
  private inviteNonce = "";
  private inviteExpiresAt = 0;
  private customTitle: string | undefined = undefined;
  private previousScore: number | null = null;
  private snapshots = new Map<string, TasteSnapshot>();
  private loaded = false;

  private async ensureLoaded(): Promise<void> {
    if (this.loaded) return;
    this.token = (await this.ctx.storage.get<string>("token")) ?? "";
    this.inviteNonce = (await this.ctx.storage.get<string>("inviteNonce")) ?? "";
    this.inviteExpiresAt = (await this.ctx.storage.get<number>("inviteExpiresAt")) ?? 0;
    this.customTitle = (await this.ctx.storage.get<string>("customTitle")) || undefined;
    this.previousScore = (await this.ctx.storage.get<number>("previousScore")) ?? null;
    const saved = (await this.ctx.storage.get<TasteSnapshot[]>("snapshots")) ?? [];
    for (const s of saved) this.snapshots.set(s.userId, s);
    this.loaded = true;
  }

  private async persist(): Promise<void> {
    await this.ctx.storage.put("token", this.token);
    await this.ctx.storage.put("inviteNonce", this.inviteNonce);
    await this.ctx.storage.put("inviteExpiresAt", this.inviteExpiresAt);
    if (this.customTitle) {
      await this.ctx.storage.put("customTitle", this.customTitle);
    } else {
      await this.ctx.storage.delete("customTitle");
    }
    if (this.previousScore !== null) {
      await this.ctx.storage.put("previousScore", this.previousScore);
    }
    await this.ctx.storage.put("snapshots", [...this.snapshots.values()]);
  }

  private ensureInviteActive(): void {
    if (!this.inviteNonce || !this.inviteExpiresAt) {
      this.inviteNonce = randomInviteNonce();
      this.inviteExpiresAt = Date.now() + INVITE_TTL_MS;
    }
  }

  async fetch(request: Request): Promise<Response> {
    await this.ensureLoaded();
    const url = new URL(request.url);
    const publicBaseUrl = request.headers.get("X-Public-Base-Url") || url.origin;
    const action = url.searchParams.get("action") || "";
    const reqNonce = url.searchParams.get("nonce");

    const buildResponse = (prevScore: number | null) =>
      computeBlend(this.token, [...this.snapshots.values()], prevScore, {
        publicBaseUrl,
        inviteNonce: this.inviteNonce,
        inviteExpiresAt: this.inviteExpiresAt,
        customTitle: this.customTitle,
      });

    if (request.method === "GET") {
      if (this.snapshots.size === 0) {
        return Response.json({ error: "not_found" }, { status: 404 });
      }
      this.ensureInviteActive();
      const resp = buildResponse(this.previousScore);
      const expired =
        (reqNonce && this.inviteNonce && reqNonce !== this.inviteNonce) ||
        (this.inviteExpiresAt > 0 && Date.now() > this.inviteExpiresAt);
      if (action === "landing") {
        return Response.json({
          blend: resp,
          status: expired ? "expired" : resp.isFull ? "full" : "ok",
        });
      }
      return Response.json(resp);
    }

    if (request.method === "DELETE") {
      const userId = url.searchParams.get("userId") ?? "";
      if (userId) {
        this.snapshots.delete(userId);
        await this.persist();
      }
      return Response.json({ ok: true, remaining: this.snapshots.size });
    }

    if (request.method === "POST") {
      const body = (await request.json().catch(() => null)) as Record<string, unknown> | null;

      if (action === "rotate") {
        if (this.snapshots.size === 0) {
          return Response.json({ error: "not_found" }, { status: 404 });
        }
        this.inviteNonce = randomInviteNonce();
        this.inviteExpiresAt = Date.now() + INVITE_TTL_MS;
        await this.persist();
        return Response.json(buildResponse(this.previousScore));
      }

      if (action === "rename") {
        if (this.snapshots.size === 0) {
          return Response.json({ error: "not_found" }, { status: 404 });
        }
        const nextTitle = typeof body?.title === "string" ? body.title.trim().slice(0, 60) : "";
        this.customTitle = nextTitle || undefined;
        await this.persist();
        return Response.json(buildResponse(this.previousScore));
      }

      const snap = sanitizeSnapshot(body?.snapshot);
      if (!snap) {
        return Response.json({ error: "invalid_snapshot" }, { status: 400 });
      }
      if (!this.token && typeof body?.token === "string") {
        this.token = body.token;
      }
      if (action === "join") {
        if (this.snapshots.size === 0) {
          return Response.json({ error: "not_found" }, { status: 404 });
        }
        this.ensureInviteActive();
        if (reqNonce && this.inviteNonce && reqNonce !== this.inviteNonce) {
          return Response.json({ error: "invite_expired" }, { status: 410 });
        }
        if (this.inviteExpiresAt > 0 && Date.now() > this.inviteExpiresAt) {
          return Response.json({ error: "invite_expired" }, { status: 410 });
        }
      } else {
        this.ensureInviteActive();
      }
      if (!this.snapshots.has(snap.userId) && this.snapshots.size >= MAX_MEMBERS) {
        return Response.json({ error: "blend_full" }, { status: 409 });
      }
      const prevResult = this.snapshots.size > 0 ? buildResponse(this.previousScore) : null;
      this.snapshots.set(snap.userId, snap);
      const next = buildResponse(prevResult?.story.matchScore ?? null);
      this.previousScore = prevResult?.story.matchScore ?? next.story.matchScore;
      await this.persist();
      return Response.json(next);
    }

    return new Response("method not allowed", { status: 405 });
  }
}
