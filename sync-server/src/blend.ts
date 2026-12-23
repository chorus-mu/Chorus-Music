import { DurableObject } from "cloudflare:workers";

export interface TasteTrack {
  id: string;
  title: string;
  artist: string;
  artistId?: string;
  thumbnail?: string;
  durationMs?: number;
  weight: number;
  playCount7d?: number;
  playCount30d?: number;
  isLiked?: boolean;
  lastPlayedAt?: number;
  skipPenalty?: number;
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

export interface BlendMemberRecord {
  userId: string;
  displayName: string;
  avatar?: string;
  memberTokenHash?: string;
  joinedAt: number;
  lastSyncedAt: number;
  snapshot: TasteSnapshot;
}

export interface BlendMeta {
  token: string;
  customTitle?: string;
  inviteNonce: string;
  inviteExpiresAt: number;
  createdAt: number;
  lastRefreshedAt: number;
  refreshCount: number;
  streakDays: number;
  previousMatchScore: number | null;
  previousTrackIds: string[];
  paletteId: number;
}

export interface BlendTrack extends TasteTrack {
  source: "both" | "bridge" | "member";
  fromUserIds: string[];
  fromNames: string[];
  isNewToday: boolean;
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
  aUserId: string;
  bUserId: string;
  aName: string;
  bName: string;
  score: number;
}

export interface BlendMatchHighlight {
  userId: string;
  displayName: string;
  avatar?: string;
  score: number;
}

export interface BlendGroupVibe {
  headline: string;
  subtitle: string;
}

export interface BlendStaleMember {
  userId: string;
  displayName: string;
  daysSinceSync: number;
}

export interface BlendEvolution {
  scoreDelta: number;
  newTracksCount: number;
  streakDays: number;
  lastRefreshedAt: number;
  refreshCount: number;
  staleMembers: BlendStaleMember[];
}

export interface BlendStoryCue {
  slideKey: "intro" | "match" | "uniting" | "artists" | "discovery" | "evolution" | "outro";
  trackId: string;
  startOffsetMs: number;
  reason: string;
}

export interface BlendStoryData {
  matchScore: number;
  scoreDelta: number;
  tierLabel: string;
  overlapRatio: number;
  breakdown: BlendBreakdown;
  pairwiseScores: BlendPairScore[];
  highestMatch: BlendMatchHighlight | null;
  lowestMatch: BlendMatchHighlight | null;
  groupVibe: BlendGroupVibe;
  signatureSharedTrack: BlendTrack | null;
  sharedArtists: BlendSharedArtist[];
  wildCards: BlendWildCard[];
  evolution: BlendEvolution;
  storySoundtrack: BlendStoryCue[];
  energySummary: string;
  lastUpdatedAt: number;
}

export interface BlendMemberSummary {
  userId: string;
  displayName: string;
  avatar?: string;
  updatedAt: number;
  joinedAt: number;
  matchToViewerPct: number | null;
}

export interface BlendResponse {
  token: string;
  inviteCode: string;
  inviteExpiresAt: number;
  inviteLink: string;
  deepLink: string;
  isFull: boolean;
  isReady: boolean;
  maxMembers: number;
  paletteId: number;
  refreshCount: number;
  customTitle?: string;
  playlistTitle: string;
  memberToken?: string;
  members: BlendMemberSummary[];
  tracks: BlendTrack[];
  story: BlendStoryData;
  updatedAt: number;
}

const MAX_MEMBERS = 10;
const INVITE_TTL_MS = 72 * 60 * 60 * 1000;
const REFRESH_WINDOW_MS = 24 * 60 * 60 * 1000;
const STALE_MEMBER_DAYS = 5;
const MAX_TRACKS_PER_MEMBER = 60;
const MAX_ARTISTS_PER_MEMBER = 35;
const MAX_AVATAR_LEN = 65_536;
const BLEND_PLAYLIST_SIZE = 50;
const ARTIST_SPACING = 2;
const PALETTE_COUNT = 10;
const DAY_MS = 24 * 60 * 60 * 1000;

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

function randomMemberToken(): string {
  const bytes = new Uint8Array(24);
  crypto.getRandomValues(bytes);
  return [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function sha256Hex(input: string): Promise<string> {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function paletteFromToken(token: string): number {
  let hash = 0;
  for (let i = 0; i < token.length; i++) {
    hash = ((hash << 5) - hash + token.charCodeAt(i)) | 0;
  }
  return Math.abs(hash) % PALETTE_COUNT;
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
        ? "Ask a member of this Blend to invite you with a fresh link."
        : status === "full"
          ? `This Blend already has ${memberCount}/${MAX_MEMBERS} members.`
          : inviterNames.length >= 2
            ? `${leadInviter} and ${inviterNames.length - 1} other${inviterNames.length > 2 ? "s" : ""} invited you to a shared Chorus Blend (${memberCount}/${MAX_MEMBERS} members).`
            : `${leadInviter} invited you to combine your listening into a daily-updating Chorus Blend.`;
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
    .btn { display:block; width:100%; text-decoration:none; font-weight:600; font-size:14px; padding:13px 16px; border-radius:999px; cursor:pointer; border:1px solid transparent; }
    .btn-primary { background:var(--btn); color:var(--btnfg); margin-bottom:10px; }
    .btn-secondary { background:transparent; color:var(--fg); border-color:var(--border); }
    .hint { margin-top:14px; font-size:12px; color:var(--muted); }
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
    <div class="hint">Install Chorus Music to join this Blend automatically.</div>
  </main>
  <script>
    (function(){
      var b = document.getElementById('copyBtn');
      if (!b) return;
      var text = ${JSON.stringify(shareUrl)};
      b.addEventListener('click', function(){
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(text).then(function(){ b.textContent = 'Copied!'; });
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
  const normTitle = t.title.trim().toLowerCase().replace(/\s*\([^)]*\)\s*/g, " ").replace(/\s+/g, " ").trim();
  const normArtist = t.artist.split(",")[0].trim().toLowerCase();
  return `${normTitle || t.id.toLowerCase()}::${normArtist}`;
}

function computeAffinity(t: TasteTrack, now: number): number {
  const hasRichSignals =
    typeof t.playCount7d === "number" ||
    typeof t.playCount30d === "number" ||
    typeof t.isLiked === "boolean" ||
    typeof t.lastPlayedAt === "number";

  if (!hasRichSignals) {
    return Math.min(1, Math.max(0.05, t.weight));
  }

  const lastPlayed = typeof t.lastPlayedAt === "number" && t.lastPlayedAt > 0 ? t.lastPlayedAt : now - 14 * DAY_MS;
  const daysAgo = Math.max(0, (now - lastPlayed) / DAY_MS);
  const recency = Math.exp(-daysAgo / 14); // 14-day half-scale decay

  const count30 = Math.max(0, t.playCount30d ?? 0);
  const count7 = Math.max(0, t.playCount7d ?? 0);
  const freq = Math.min(1, Math.log1p(count30 + count7 * 1.5) / Math.log1p(25));

  const likedBonus = t.isLiked ? 1 : 0;
  const skip = Math.min(0.4, Math.max(0, t.skipPenalty ?? 0));
  const raw = 0.45 * recency + 0.35 * freq + 0.20 * likedBonus - skip;
  return Math.min(1, Math.max(0.08, raw));
}

function sanitizeSnapshot(raw: unknown): TasteSnapshot | null {
  if (!raw || typeof raw !== "object") return null;
  const obj = raw as Record<string, unknown>;
  const userId = typeof obj.userId === "string" ? obj.userId.trim().slice(0, 64) : "";
  const displayName = typeof obj.displayName === "string" ? obj.displayName.trim().slice(0, 48) : "";
  if (!userId || !displayName) return null;

  const now = Date.now();
  const rawTracks = Array.isArray(obj.topTracks) ? obj.topTracks.slice(0, MAX_TRACKS_PER_MEMBER) : [];
  const topTracks: TasteTrack[] = [];
  for (const item of rawTracks) {
    if (!item || typeof item !== "object") continue;
    const t = item as Record<string, unknown>;
    const id = typeof t.id === "string" ? t.id.trim().slice(0, 64) : "";
    const title = typeof t.title === "string" ? t.title.trim().slice(0, 140) : "";
    const artist = typeof t.artist === "string" ? t.artist.trim().slice(0, 140) : "";
    if (!id || !title) continue;
    const track: TasteTrack = {
      id,
      title,
      artist,
      artistId: typeof t.artistId === "string" ? t.artistId.slice(0, 64) : undefined,
      thumbnail: typeof t.thumbnail === "string" && /^https?:\/\//i.test(t.thumbnail) ? t.thumbnail : undefined,
      durationMs: typeof t.durationMs === "number" && Number.isFinite(t.durationMs) ? t.durationMs : undefined,
      weight: typeof t.weight === "number" && Number.isFinite(t.weight) ? Math.min(1, Math.max(0.05, t.weight)) : 0.5,
      playCount7d: typeof t.playCount7d === "number" && Number.isFinite(t.playCount7d) ? Math.max(0, t.playCount7d) : undefined,
      playCount30d: typeof t.playCount30d === "number" && Number.isFinite(t.playCount30d) ? Math.max(0, t.playCount30d) : undefined,
      isLiked: typeof t.isLiked === "boolean" ? t.isLiked : undefined,
      lastPlayedAt: typeof t.lastPlayedAt === "number" && Number.isFinite(t.lastPlayedAt) ? t.lastPlayedAt : undefined,
      skipPenalty: typeof t.skipPenalty === "number" && Number.isFinite(t.skipPenalty) ? Math.min(0.4, Math.max(0, t.skipPenalty)) : undefined,
    };
    track.weight = computeAffinity(track, now);
    topTracks.push(track);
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
    updatedAt: now,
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
  if (score >= 75) return "Something to brag about";
  if (score >= 55) return "Great Chemistry";
  if (score >= 38) return "Fun Contrast";
  return "Opposites Attract";
}

function groupVibeFor(memberCount: number, score: number): BlendGroupVibe {
  if (memberCount <= 2) {
    if (score >= 85) return { headline: "Practically the same brain", subtitle: "Your rotations finish each other's sentences." };
    if (score >= 65) return { headline: "Built for late-night drives", subtitle: "Just enough overlap, just enough surprise." };
    return { headline: "Two worlds colliding", subtitle: "Expect unexpected favorites every day." };
  }
  if (score >= 85) return { headline: "The perfect road trip crew", subtitle: "Zero skips, whoever grabs the aux." };
  if (score >= 65) return { headline: "Who's got the aux?", subtitle: "Shared anthems with everyone's signature twist." };
  return { headline: "A chaotic masterpiece", subtitle: "Every queue turn takes you somewhere new." };
}

function snapshotOverlapChangedSignificantly(prev: TasteSnapshot | undefined, next: TasteSnapshot): boolean {
  if (!prev) return true;
  const prevIds = new Set(prev.topTracks.slice(0, 20).map((t) => normalizeTrackKey(t)));
  const nextIds = next.topTracks.slice(0, 20).map((t) => normalizeTrackKey(t));
  if (nextIds.length === 0) return false;
  let changed = 0;
  for (const id of nextIds) {
    if (!prevIds.has(id)) changed++;
  }
  return changed / nextIds.length > 0.2;
}

function buildStorySoundtrack(params: {
  tracks: BlendTrack[];
  signatureSharedTrack: BlendTrack | null;
  sharedArtists: BlendSharedArtist[];
  wildCards: BlendWildCard[];
  highestMatch: BlendMatchHighlight | null;
  viewerId: string | null;
}): BlendStoryCue[] {
  const { tracks, signatureSharedTrack, sharedArtists, wildCards, highestMatch, viewerId } = params;
  const used = new Set<string>();
  const pick = (candidates: Array<{ id: string } | undefined | null>): string | null => {
    for (const c of candidates) {
      if (c && c.id && !used.has(c.id)) {
        used.add(c.id);
        return c.id;
      }
    }
    return candidates.find((c) => c && c.id)?.id ?? tracks[0]?.id ?? null;
  };

  const shared = tracks.filter((t) => t.source === "both");
  const bridge = tracks.filter((t) => t.source === "bridge");
  const newToday = tracks.filter((t) => t.isNewToday);
  const pairTracks = highestMatch && viewerId
    ? tracks.filter((t) => t.fromUserIds.includes(highestMatch.userId) && t.fromUserIds.includes(viewerId))
    : [];
  const topArtistName = sharedArtists[0]?.name.toLowerCase();
  const topArtistTracks = topArtistName
    ? tracks.filter((t) => t.artist.toLowerCase().includes(topArtistName))
    : [];

  const cues: BlendStoryCue[] = [];
  const addCue = (slideKey: BlendStoryCue["slideKey"], trackId: string | null, startOffsetMs: number, reason: string) => {
    if (!trackId) return;
    cues.push({ slideKey, trackId, startOffsetMs, reason });
  };

  addCue("intro", pick([...shared.slice(1), ...tracks]), 22_000, "anchor");
  addCue("match", pick([...pairTracks, ...shared, ...bridge, ...tracks]), 30_000, "pair_highest");
  // Uniting song slide ALWAYS locks directly onto signatureSharedTrack
  if (signatureSharedTrack?.id) {
    used.add(signatureSharedTrack.id);
    addCue("uniting", signatureSharedTrack.id, 25_000, "signature_shared");
  } else {
    addCue("uniting", pick(tracks), 25_000, "fallback");
  }
  addCue("artists", pick([...topArtistTracks, ...bridge, ...tracks]), 20_000, "shared_artist_top");
  addCue("discovery", pick([...wildCards.map((w) => w.track), ...bridge, ...tracks]), 28_000, "member_pick");
  addCue("evolution", pick([...newToday, ...bridge, ...tracks]), 18_000, "new_today");
  addCue("outro", pick([...shared.slice(0, 3), ...tracks.slice(-5)]), 24_000, "handoff");

  return cues;
}

function computeBlend(
  meta: BlendMeta,
  records: BlendMemberRecord[],
  opts?: {
    publicBaseUrl?: string;
    viewerId?: string | null;
    memberToken?: string;
  },
): BlendResponse {
  const now = Date.now();
  const snapshots = records.map((r) => r.snapshot);
  const viewerId = opts?.viewerId?.trim() || null;

  // 1. Pairwise taste match matrix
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
          Math.min(100, Math.max(15, (pairArtist * 0.45 + pairTrack * 0.35 + pairSynergy * 0.2) * 100)),
        );
        pairwiseScores.push({
          aUserId: snapshots[i].userId,
          bUserId: snapshots[j].userId,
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
    Math.min(100, Math.max(15, (artistJaccard * 0.45 + trackJaccard * 0.35 + synergy * 0.2) * 100)),
  );
  const scoreDelta = meta.previousMatchScore !== null ? matchScore - meta.previousMatchScore : 0;

  // Viewer-relative highest / lowest match highlights
  const matchToViewer = new Map<string, number>();
  let highestMatch: BlendMatchHighlight | null = null;
  let lowestMatch: BlendMatchHighlight | null = null;
  if (snapshots.length >= 2) {
    const candidates: BlendMatchHighlight[] = [];
    if (viewerId && records.some((r) => r.userId === viewerId)) {
      for (const p of pairwiseScores) {
        if (p.aUserId === viewerId) {
          const rec = records.find((r) => r.userId === p.bUserId);
          if (rec) {
            matchToViewer.set(rec.userId, p.score);
            candidates.push({ userId: rec.userId, displayName: rec.displayName, avatar: rec.avatar, score: p.score });
          }
        } else if (p.bUserId === viewerId) {
          const rec = records.find((r) => r.userId === p.aUserId);
          if (rec) {
            matchToViewer.set(rec.userId, p.score);
            candidates.push({ userId: rec.userId, displayName: rec.displayName, avatar: rec.avatar, score: p.score });
          }
        }
      }
    }
    if (candidates.length === 0) {
      // Fallback: pick highest/lowest across all pairs
      const sorted = [...pairwiseScores].sort((a, b) => b.score - a.score);
      if (sorted[0]) {
        highestMatch = { userId: sorted[0].bUserId, displayName: sorted[0].bName, score: sorted[0].score };
        lowestMatch = { userId: sorted[sorted.length - 1].bUserId, displayName: sorted[sorted.length - 1].bName, score: sorted[sorted.length - 1].score };
      }
    } else {
      const sorted = [...candidates].sort((a, b) => b.score - a.score);
      highestMatch = sorted[0];
      lowestMatch = sorted[sorted.length - 1];
    }
  }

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
  const sharedArtistNameSet = new Set(sharedArtists.map((a) => a.name.toLowerCase()));

  // 3. Merge tracks (shared anchors + bridge tracks + fair member queues)
  const prevTrackSet = new Set(meta.previousTrackIds);
  const trackMap = new Map<string, { track: TasteTrack; fromUserIds: string[]; fromNames: string[]; totalWeight: number }>();
  for (const s of snapshots) {
    for (const t of s.topTracks) {
      const k = normalizeTrackKey(t);
      const prev = trackMap.get(k);
      if (prev) {
        if (!prev.fromUserIds.includes(s.userId)) {
          prev.fromUserIds.push(s.userId);
          prev.fromNames.push(s.displayName);
        }
        prev.totalWeight += t.weight;
      } else {
        trackMap.set(k, { track: t, fromUserIds: [s.userId], fromNames: [s.displayName], totalWeight: t.weight });
      }
    }
  }

  const sharedTracks: BlendTrack[] = [...trackMap.values()]
    .filter((v) => v.fromUserIds.length >= 2)
    .sort((a, b) => b.fromUserIds.length - a.fromUserIds.length || b.totalWeight - a.totalWeight)
    .map((v) => ({
      ...v.track,
      source: "both" as const,
      fromUserIds: v.fromUserIds,
      fromNames: v.fromNames,
      isNewToday: prevTrackSet.size > 0 && !prevTrackSet.has(v.track.id),
    }));

  // Bridge tracks: played by 1 member, but by an artist loved by multiple members
  const bridgeTracks: BlendTrack[] = [...trackMap.values()]
    .filter(
      (v) =>
        v.fromUserIds.length === 1 &&
        sharedArtistNameSet.has(v.track.artist.split(",")[0].trim().toLowerCase()),
    )
    .sort((a, b) => b.totalWeight - a.totalWeight)
    .map((v) => ({
      ...v.track,
      source: "bridge" as const,
      fromUserIds: v.fromUserIds,
      fromNames: v.fromNames,
      isNewToday: prevTrackSet.size > 0 && !prevTrackSet.has(v.track.id),
    }));
  const bridgeKeys = new Set(bridgeTracks.map((t) => normalizeTrackKey(t)));

  const perMember: BlendTrack[][] = snapshots.map((s) =>
    s.topTracks
      .filter((t) => {
        const k = normalizeTrackKey(t);
        return (trackMap.get(k)?.fromUserIds.length ?? 0) === 1 && !bridgeKeys.has(k);
      })
      .sort((a, b) => b.weight - a.weight)
      .map((t) => ({
        ...t,
        source: "member" as const,
        fromUserIds: [s.userId],
        fromNames: [s.displayName],
        isNewToday: prevTrackSet.size > 0 && !prevTrackSet.has(t.id),
      })),
  );

  // Interleave with greedy artist spacing
  const out: BlendTrack[] = [];
  const usedKeys = new Set<string>();
  const recentArtists: string[] = [];

  const pushIfAllowed = (candidate: BlendTrack, force = false): boolean => {
    const k = normalizeTrackKey(candidate);
    if (usedKeys.has(k)) return false;
    const ak = (candidate.artistId || candidate.artist.split(",")[0]).trim().toLowerCase();
    if (!force && recentArtists.includes(ak)) return false;
    out.push(candidate);
    usedKeys.add(k);
    recentArtists.push(ak);
    while (recentArtists.length > ARTIST_SPACING) recentArtists.shift();
    return true;
  };

  let sIdx = 0;
  let bIdx = 0;
  const cursors = perMember.map(() => 0);
  let safety = 0;
  while (out.length < BLEND_PLAYLIST_SIZE && safety++ < 450) {
    let added = false;
    if (out.length % 4 === 0 && sIdx < sharedTracks.length) {
      added = pushIfAllowed(sharedTracks[sIdx++], false);
    } else if (out.length % 5 === 2 && bIdx < bridgeTracks.length) {
      added = pushIfAllowed(bridgeTracks[bIdx++], false);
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
      for (const s of sharedTracks) if (out.length < BLEND_PLAYLIST_SIZE && pushIfAllowed(s, true)) added = true;
      for (const b of bridgeTracks) if (out.length < BLEND_PLAYLIST_SIZE && pushIfAllowed(b, true)) added = true;
      for (const list of perMember) {
        for (const t of list) if (out.length < BLEND_PLAYLIST_SIZE && pushIfAllowed(t, true)) added = true;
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

  const staleMembers: BlendStaleMember[] = records
    .map((r) => ({
      userId: r.userId,
      displayName: r.displayName,
      daysSinceSync: Math.floor((now - r.lastSyncedAt) / DAY_MS),
    }))
    .filter((s) => s.daysSinceSync >= STALE_MEMBER_DAYS);

  const signatureSharedTrack = sharedTracks[0] ?? bridgeTracks[0] ?? out[0] ?? null;
  const newTracksCount = out.filter((t) => t.isNewToday).length;
  const groupVibe = groupVibeFor(snapshots.length, matchScore);
  const tierLabel = tierForScore(matchScore);
  const storySoundtrack = buildStorySoundtrack({
    tracks: out,
    signatureSharedTrack,
    sharedArtists,
    wildCards,
    highestMatch,
    viewerId,
  });

  const members: BlendMemberSummary[] = records.map((r) => ({
    userId: r.userId,
    displayName: r.displayName,
    avatar: r.avatar,
    updatedAt: r.lastSyncedAt,
    joinedAt: r.joinedAt,
    matchToViewerPct: r.userId === viewerId ? null : (matchToViewer.get(r.userId) ?? null),
  }));

  const base = (opts?.publicBaseUrl || "").replace(/\/+$/, "");
  const inviteCode = meta.inviteNonce ? `${meta.token}-${meta.inviteNonce}` : meta.token;
  const inviteLink = base ? `${base}/b/${inviteCode}` : `chorus://blend/${inviteCode}`;
  const deepLink = `chorus://blend/${inviteCode}`;
  const customTitle = meta.customTitle?.trim() || undefined;

  return {
    token: meta.token,
    inviteCode,
    inviteExpiresAt: meta.inviteExpiresAt,
    inviteLink,
    deepLink,
    isFull: members.length >= MAX_MEMBERS,
    isReady: members.length >= 2,
    maxMembers: MAX_MEMBERS,
    paletteId: meta.paletteId,
    refreshCount: meta.refreshCount,
    customTitle,
    playlistTitle: customTitle || formatBlendTitle(members.map((m) => m.displayName)),
    memberToken: opts?.memberToken,
    members,
    tracks: out,
    story: {
      matchScore,
      scoreDelta,
      tierLabel,
      overlapRatio,
      breakdown: {
        artistPct: Math.round(artistJaccard * 100),
        trackPct: Math.round(trackJaccard * 100),
        synergyPct: Math.round(synergy * 100),
      },
      pairwiseScores,
      highestMatch,
      lowestMatch,
      groupVibe,
      signatureSharedTrack,
      sharedArtists,
      wildCards,
      evolution: {
        scoreDelta,
        newTracksCount,
        streakDays: meta.streakDays,
        lastRefreshedAt: meta.lastRefreshedAt,
        refreshCount: meta.refreshCount,
        staleMembers,
      },
      storySoundtrack,
      energySummary: groupVibe.subtitle,
      lastUpdatedAt: meta.lastRefreshedAt,
    },
    updatedAt: meta.lastRefreshedAt,
  };
}

export class BlendDO extends DurableObject {
  private meta: BlendMeta | null = null;
  private members = new Map<string, BlendMemberRecord>();
  private loaded = false;

  private async ensureLoaded(): Promise<void> {
    if (this.loaded) return;
    const savedMeta = await this.ctx.storage.get<BlendMeta>("meta");
    if (savedMeta) {
      this.meta = savedMeta;
      const entries = await this.ctx.storage.list<BlendMemberRecord>({ prefix: "member:" });
      for (const [, record] of entries) {
        if (record?.userId) this.members.set(record.userId, record);
      }
      this.loaded = true;
      return;
    }

    // One-time migration from legacy flat BlendDO keys
    const legacyToken = (await this.ctx.storage.get<string>("token")) ?? "";
    const legacySnapshots = (await this.ctx.storage.get<TasteSnapshot[]>("snapshots")) ?? [];
    if (legacyToken && legacySnapshots.length > 0) {
      const now = Date.now();
      this.meta = {
        token: legacyToken,
        customTitle: (await this.ctx.storage.get<string>("customTitle")) || undefined,
        inviteNonce: (await this.ctx.storage.get<string>("inviteNonce")) || randomInviteNonce(),
        inviteExpiresAt: (await this.ctx.storage.get<number>("inviteExpiresAt")) || now + INVITE_TTL_MS,
        createdAt: now,
        lastRefreshedAt: now,
        refreshCount: 1,
        streakDays: 1,
        previousMatchScore: (await this.ctx.storage.get<number>("previousScore")) ?? null,
        previousTrackIds: [],
        paletteId: paletteFromToken(legacyToken),
      };
      for (const s of legacySnapshots) {
        const rec: BlendMemberRecord = {
          userId: s.userId,
          displayName: s.displayName,
          avatar: s.avatar,
          joinedAt: s.updatedAt || now,
          lastSyncedAt: s.updatedAt || now,
          snapshot: s,
        };
        this.members.set(rec.userId, rec);
        await this.ctx.storage.put(`member:${rec.userId}`, rec);
      }
      await this.ctx.storage.put("meta", this.meta);
    }
    this.loaded = true;
  }

  private async saveMeta(): Promise<void> {
    if (this.meta) await this.ctx.storage.put("meta", this.meta);
  }

  private async saveMember(record: BlendMemberRecord): Promise<void> {
    this.members.set(record.userId, record);
    await this.ctx.storage.put(`member:${record.userId}`, record);
  }

  private async deleteMember(userId: string): Promise<void> {
    this.members.delete(userId);
    await this.ctx.storage.delete(`member:${userId}`);
  }

  private async extractBearerToken(request: Request): Promise<string | null> {
    const auth = request.headers.get("Authorization") || "";
    const m = auth.match(/^Bearer\s+(.+)$/i);
    return m ? m[1].trim() : null;
  }

  private async verifyAnyMember(request: Request): Promise<{ ok: boolean; record?: BlendMemberRecord }> {
    const bearer = await this.extractBearerToken(request);
    // Allow legacy records that have no token hash yet
    const hasAnyHashed = [...this.members.values()].some((m) => !!m.memberTokenHash);
    if (!hasAnyHashed) return { ok: true };
    if (!bearer) return { ok: false };
    const hash = await sha256Hex(bearer);
    for (const m of this.members.values()) {
      if (m.memberTokenHash && m.memberTokenHash === hash) {
        return { ok: true, record: m };
      }
    }
    return { ok: false };
  }

  async fetch(request: Request): Promise<Response> {
    await this.ensureLoaded();
    const url = new URL(request.url);
    const publicBaseUrl = request.headers.get("X-Public-Base-Url") || url.origin;
    const action = url.searchParams.get("action") || "";
    const reqNonce = url.searchParams.get("nonce");
    const viewerId = url.searchParams.get("viewerId");
    const forceRefresh = url.searchParams.get("force") === "1";

    if (request.method === "GET") {
      if (!this.meta || this.members.size === 0) {
        return Response.json({ error: "not_found" }, { status: 404 });
      }
      const resp = computeBlend(this.meta, [...this.members.values()], { publicBaseUrl, viewerId });
      const expired =
        (reqNonce && this.meta.inviteNonce && reqNonce !== this.meta.inviteNonce) ||
        (this.meta.inviteExpiresAt > 0 && Date.now() > this.meta.inviteExpiresAt);
      if (action === "landing") {
        return Response.json({
          blend: resp,
          status: expired ? "expired" : resp.isFull ? "full" : "ok",
        });
      }
      return Response.json(resp);
    }

    if (request.method === "DELETE") {
      if (!this.meta) return Response.json({ ok: true, remaining: 0 });
      const authCheck = await this.verifyAnyMember(request);
      if (!authCheck.ok) {
        return Response.json({ error: "unauthorized" }, { status: 401 });
      }
      const targetUserId = authCheck.record?.userId || url.searchParams.get("userId") || "";
      if (targetUserId) {
        await this.deleteMember(targetUserId);
      }
      if (this.members.size === 0) {
        await this.ctx.storage.deleteAll();
        this.meta = null;
        return Response.json({ ok: true, remaining: 0, dissolved: true });
      }
      const next = computeBlend(this.meta, [...this.members.values()], { publicBaseUrl });
      this.meta.previousMatchScore = next.story.matchScore;
      this.meta.previousTrackIds = next.tracks.map((t) => t.id);
      this.meta.lastRefreshedAt = Date.now();
      this.meta.refreshCount++;
      await this.saveMeta();
      return Response.json({ ok: true, remaining: this.members.size, dissolved: this.members.size < 2 });
    }

    if (request.method === "POST") {
      const body = (await request.json().catch(() => null)) as Record<string, unknown> | null;

      if (action === "rotate") {
        if (!this.meta || this.members.size === 0) return Response.json({ error: "not_found" }, { status: 404 });
        const authCheck = await this.verifyAnyMember(request);
        if (!authCheck.ok) return Response.json({ error: "unauthorized" }, { status: 401 });
        this.meta.inviteNonce = randomInviteNonce();
        this.meta.inviteExpiresAt = Date.now() + INVITE_TTL_MS;
        await this.saveMeta();
        return Response.json(computeBlend(this.meta, [...this.members.values()], { publicBaseUrl, viewerId }));
      }

      if (action === "rename") {
        if (!this.meta || this.members.size === 0) return Response.json({ error: "not_found" }, { status: 404 });
        const authCheck = await this.verifyAnyMember(request);
        if (!authCheck.ok) return Response.json({ error: "unauthorized" }, { status: 401 });
        const nextTitle = typeof body?.title === "string" ? body.title.trim().slice(0, 60) : "";
        this.meta.customTitle = nextTitle || undefined;
        await this.saveMeta();
        return Response.json(computeBlend(this.meta, [...this.members.values()], { publicBaseUrl, viewerId }));
      }

      const snap = sanitizeSnapshot(body?.snapshot);
      if (!snap) {
        return Response.json({ error: "invalid_snapshot" }, { status: 400 });
      }

      const now = Date.now();
      if (!this.meta) {
        const token = typeof body?.token === "string" ? body.token : randomBlendToken();
        this.meta = {
          token,
          inviteNonce: randomInviteNonce(),
          inviteExpiresAt: now + INVITE_TTL_MS,
          createdAt: now,
          lastRefreshedAt: now,
          refreshCount: 1,
          streakDays: 1,
          previousMatchScore: null,
          previousTrackIds: [],
          paletteId: paletteFromToken(token),
        };
      }

      if (action === "join") {
        if (this.members.size === 0) return Response.json({ error: "not_found" }, { status: 404 });
        if (reqNonce && this.meta.inviteNonce && reqNonce !== this.meta.inviteNonce) {
          return Response.json({ error: "invite_expired" }, { status: 410 });
        }
        if (this.meta.inviteExpiresAt > 0 && now > this.meta.inviteExpiresAt) {
          return Response.json({ error: "invite_expired" }, { status: 410 });
        }
      }

      const existing = this.members.get(snap.userId);
      if (!existing && this.members.size >= MAX_MEMBERS) {
        return Response.json({ error: "blend_full" }, { status: 409 });
      }

      // Sync requests for existing members verify memberToken if one is set
      let issuedMemberToken: string | undefined;
      let memberTokenHash = existing?.memberTokenHash;
      if (existing && existing.memberTokenHash && action !== "join") {
        const bearer = await this.extractBearerToken(request);
        if (!bearer || (await sha256Hex(bearer)) !== existing.memberTokenHash) {
          return Response.json({ error: "unauthorized" }, { status: 401 });
        }
      } else if (!existing || !existing.memberTokenHash) {
        issuedMemberToken = randomMemberToken();
        memberTokenHash = await sha256Hex(issuedMemberToken);
      }

      const isNewMember = !existing;
      const shouldRecompute =
        isNewMember ||
        forceRefresh ||
        now - this.meta.lastRefreshedAt >= REFRESH_WINDOW_MS ||
        snapshotOverlapChangedSignificantly(existing?.snapshot, snap);

      const prevResp = shouldRecompute && this.members.size >= 1
        ? computeBlend(this.meta, [...this.members.values()], { publicBaseUrl })
        : null;

      await this.saveMember({
        userId: snap.userId,
        displayName: snap.displayName,
        avatar: snap.avatar,
        memberTokenHash,
        joinedAt: existing?.joinedAt ?? now,
        lastSyncedAt: now,
        snapshot: snap,
      });

      if (shouldRecompute) {
        if (prevResp && this.members.size >= 2) {
          this.meta.previousMatchScore = prevResp.story.matchScore;
          this.meta.previousTrackIds = prevResp.tracks.map((t) => t.id);
        }
        this.meta.streakDays = Math.max(1, Math.floor((now - this.meta.createdAt) / DAY_MS) + 1);
        this.meta.lastRefreshedAt = now;
        this.meta.refreshCount++;
      }
      await this.saveMeta();

      const resp = computeBlend(this.meta, [...this.members.values()], {
        publicBaseUrl,
        viewerId: viewerId ?? snap.userId,
        memberToken: issuedMemberToken,
      });
      return Response.json(resp);
    }

    return new Response("method not allowed", { status: 405 });
  }
}
