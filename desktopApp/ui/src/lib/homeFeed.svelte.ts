import * as api from "$lib/api";
import type { BrowseItem, SongItem } from "$lib/api";
import { library, personal } from "$lib/player.svelte";
import { freshen } from "$lib/personal";

/** Deterministic PRNG (Mulberry32) so daily home order & seeds stay stable per day. */
export function mulberry32(seed: number): () => number {
  let a = seed | 0;
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export function getDayEpoch(): number {
  return Math.floor(Date.now() / 86_400_000);
}

export function seededShuffle<T>(items: T[], seed: number): T[] {
  const rng = mulberry32(seed);
  const arr = items.slice();
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(rng() * (i + 1));
    [arr[i], arr[j]] = [arr[j], arr[i]];
  }
  return arr;
}

function hashString(str: string): number {
  let h = 0;
  for (let i = 0; i < str.length; i++) {
    h = (Math.imul(31, h) + str.charCodeAt(i)) | 0;
  }
  return h;
}

export const homeFeed = $state({
  loading: false,
  loaded: false,
  daySeed: getDayEpoch(),
  autoSpeedDialSongs: [] as BrowseItem[],
  quickPicks: [] as SongItem[],
  forgottenFavorites: [] as BrowseItem[],
  keepListening: [] as BrowseItem[],
  ytItems: [] as BrowseItem[],
});

let loadPromise: Promise<void> | null = null;

export function reseedHomeOrder() {
  homeFeed.daySeed = Date.now();
}

export function setHomeYtItems(items: BrowseItem[]) {
  homeFeed.ytItems = items;
}

/**
 * Sequential local pipeline modeled after Android's HomeViewModel.loadLocalDataPhase():
 * SpeedDial (14d top songs, up to 10) -> QuickPicks (28d + all-time, 20) ->
 * ForgottenFavorites (older plays, 20) -> KeepListening (14d songs + albums + artists, 20),
 * sharing `usedIds` so songs never repeat across local shelves.
 */
export async function loadLocalHomeFeed(force = false): Promise<void> {
  if (homeFeed.loaded && !force) return;
  if (loadPromise && !force) return loadPromise;

  loadPromise = (async () => {
    homeFeed.loading = true;
    try {
      const nowSec = Math.floor(Date.now() / 1000);
      const twoWeeksAgo = nowSec - 86400 * 14;
      const fourWeeksAgo = nowSec - 86400 * 28;

      const [stats2w, stats4w, statsAll, hist, settings] = await Promise.all([
        api.listeningStats(twoWeeksAgo).catch(() => null),
        api.listeningStats(fourWeeksAgo).catch(() => null),
        api.listeningStats(0).catch(() => null),
        api.getHistory().catch(() => []),
        api.getSettings().catch(() => ({} as Record<string, string>)),
      ]);

      const hideVideoSongs = settings.hide_video_songs === "true";
      const hideExplicit = settings.hide_explicit === "true";
      const passesFilters = (s: { title?: string; explicit?: boolean; isVideo?: boolean } | null | undefined) => {
        if (!s) return false;
        if (hideExplicit && s.explicit) return false;
        if (hideVideoSongs && s.isVideo) return false;
        return true;
      };

      const usedIds = new Set<string>();

      // 1. Speed Dial: user-pinned picks first, plus auto-populated 14d top songs (up to 10)
      for (const p of personal.picks) {
        if (p.id !== api.ON_REPEAT_ID) usedIds.add(p.id);
      }
      const autoSpeedDial: BrowseItem[] = [];
      for (const entry of stats2w?.topSongs ?? []) {
        const s = entry.song;
        if (!s?.video_id || !passesFilters(s)) continue;
        if (autoSpeedDial.length >= 10) break;
        if (!usedIds.has(s.video_id)) {
          usedIds.add(s.video_id);
          autoSpeedDial.push({
            id: s.video_id,
            title: s.title,
            subtitle: s.artists,
            kind: "song",
            thumbnail: s.thumbnail,
            duration: s.duration,
            artistRuns: s.artist_runs,
            albumId: s.album_id,
          });
        }
      }
      homeFeed.autoSpeedDialSongs = autoSpeedDial;

      // 2. Quick Picks: all-time + 4w top songs, excluding usedIds, shuffled, capped at 20
      const qpCandidates: SongItem[] = [];
      const qpSeen = new Set<string>();
      for (const entry of [...(statsAll?.topSongs ?? []), ...(stats4w?.topSongs ?? [])]) {
        const s = entry.song;
        if (!s?.video_id || !passesFilters(s)) continue;
        if (!usedIds.has(s.video_id) && !qpSeen.has(s.video_id)) {
          qpSeen.add(s.video_id);
          qpCandidates.push(s);
        }
      }
      if (qpCandidates.length < 20) {
        for (const group of hist) {
          for (const s of group.items) {
            if (!usedIds.has(s.video_id) && !qpSeen.has(s.video_id)) {
              qpSeen.add(s.video_id);
              qpCandidates.push(s);
            }
            if (qpCandidates.length >= 30) break;
          }
          if (qpCandidates.length >= 30) break;
        }
      }
      if (qpCandidates.length < 20) {
        for (const it of library.items) {
          if (it.kind === "song" && !usedIds.has(it.id) && !qpSeen.has(it.id)) {
            qpSeen.add(it.id);
            qpCandidates.push({
              video_id: it.id,
              title: it.title,
              artists: it.subtitle ?? "",
              thumbnail: it.thumbnail,
              duration: it.duration ?? undefined,
              artist_runs: it.artistRuns ?? [],
              album_id: it.albumId ?? undefined,
            });
          }
          if (qpCandidates.length >= 30) break;
        }
      }
      const finalQp = seededShuffle(qpCandidates, homeFeed.daySeed + 1).slice(0, 20);
      for (const s of finalQp) usedIds.add(s.video_id);
      homeFeed.quickPicks = finalQp;

      // 3. Forgotten Favorites: played across history but absent from the last 14 days (matching Android)
      const recent14dIds = new Set<string>(
        (stats2w?.topSongs ?? []).map((e) => e.song?.video_id).filter(Boolean) as string[]
      );
      const ffCandidates: BrowseItem[] = [];
      for (const entry of statsAll?.topSongs ?? []) {
        const s = entry.song;
        if (!s?.video_id || !passesFilters(s)) continue;
        if (!usedIds.has(s.video_id) && !recent14dIds.has(s.video_id)) {
          usedIds.add(s.video_id);
          ffCandidates.push({
            id: s.video_id,
            title: s.title,
            subtitle: s.artists,
            kind: "song",
            thumbnail: s.thumbnail,
            duration: s.duration,
            artistRuns: s.artist_runs,
            albumId: s.album_id,
          });
        }
        if (ffCandidates.length >= 20) break;
      }
      if (ffCandidates.length < 12) {
        const olderGroups = hist.length > 1 ? hist.slice(1) : hist;
        for (const group of olderGroups) {
          for (const s of group.items) {
            if (!usedIds.has(s.video_id)) {
              usedIds.add(s.video_id);
              ffCandidates.push({
                id: s.video_id,
                title: s.title,
                subtitle: s.artists,
                kind: "song",
                thumbnail: s.thumbnail,
                duration: s.duration,
                artistRuns: s.artist_runs,
                albumId: s.album_id,
              });
            }
            if (ffCandidates.length >= 20) break;
          }
          if (ffCandidates.length >= 20) break;
        }
      }
      if (ffCandidates.length < 12) {
        for (const it of library.items.filter((i) => i.kind === "song").slice().reverse()) {
          if (!usedIds.has(it.id)) {
            usedIds.add(it.id);
            ffCandidates.push(it);
          }
          if (ffCandidates.length >= 20) break;
        }
      }
      homeFeed.forgottenFavorites = seededShuffle(ffCandidates, homeFeed.daySeed + 2).slice(0, 20);

      // 4. Keep Listening: 14d songs (10) + albums (5) + artists (5), excluding usedIds, shuffled
      const klItems: BrowseItem[] = [];
      let klSongCount = 0;
      for (const entry of stats2w?.topSongs ?? []) {
        const s = entry.song;
        if (!s?.video_id) continue;
        if (klSongCount >= 10) break;
        if (!usedIds.has(s.video_id)) {
          usedIds.add(s.video_id);
          klSongCount++;
          klItems.push({
            id: s.video_id,
            title: s.title,
            subtitle: s.artists,
            kind: "song",
            thumbnail: s.thumbnail,
            duration: s.duration,
            artistRuns: s.artist_runs,
            albumId: s.album_id,
          });
        }
      }
      if (klSongCount < 10) {
        for (const group of hist) {
          for (const s of group.items) {
            if (klSongCount >= 10) break;
            if (!usedIds.has(s.video_id)) {
              usedIds.add(s.video_id);
              klSongCount++;
              klItems.push({
                id: s.video_id,
                title: s.title,
                subtitle: s.artists,
                kind: "song",
                thumbnail: s.thumbnail,
                duration: s.duration,
                artistRuns: s.artist_runs,
                albumId: s.album_id,
              });
            }
          }
          if (klSongCount >= 10) break;
        }
      }
      let klAlbumCount = 0;
      for (const a of stats2w?.topAlbums ?? []) {
        if (klAlbumCount >= 5) break;
        if (a.id && a.thumbnail && !usedIds.has(a.id)) {
          usedIds.add(a.id);
          klAlbumCount++;
          klItems.push({
            id: a.id,
            title: a.title,
            subtitle: a.artist,
            kind: "album",
            thumbnail: a.thumbnail,
          });
        }
      }
      let klArtistCount = 0;
      for (const ar of stats2w?.topArtists ?? []) {
        if (klArtistCount >= 5) break;
        if (ar.id && ar.thumbnail && !usedIds.has(ar.id)) {
          usedIds.add(ar.id);
          klArtistCount++;
          klItems.push({
            id: ar.id,
            title: ar.name,
            subtitle: undefined,
            kind: "artist",
            thumbnail: ar.thumbnail,
          });
        }
      }
      homeFeed.keepListening = seededShuffle(klItems, homeFeed.daySeed + 3);
      homeFeed.loaded = true;
    } finally {
      homeFeed.loading = false;
      loadPromise = null;
    }
  })();

  return loadPromise;
}

/** Combined Speed Dial items: user-pinned picks first, then auto-populated 14d top songs (deduped). */
export function getCombinedSpeedDialItems(): { item: BrowseItem; isPinned: boolean }[] {
  const seen = new Set<string>();
  const out: { item: BrowseItem; isPinned: boolean }[] = [];

  for (const p of personal.picks) {
    if (p.id === api.ON_REPEAT_ID || seen.has(p.id)) continue;
    seen.add(p.id);
    out.push({ item: freshen(p, library.items), isPinned: true });
  }
  for (const s of homeFeed.autoSpeedDialSongs) {
    if (seen.has(s.id)) continue;
    seen.add(s.id);
    out.push({ item: s, isPinned: false });
  }
  return out;
}

/** Android HomeViewModel.getRandomItem(): 80% bias to userSongs (QuickPicks + KeepListening songs), 20% otherSources. */
export function getRandomHomeItem(): BrowseItem | null {
  const userSongs: BrowseItem[] = [
    ...homeFeed.quickPicks.map((s) => ({
      id: s.video_id,
      title: s.title,
      subtitle: s.artists,
      kind: "song" as const,
      thumbnail: s.thumbnail,
      duration: s.duration,
      artistRuns: s.artist_runs,
      albumId: s.album_id,
    })),
    ...homeFeed.keepListening.filter((it) => it.kind === "song"),
  ];

  const otherSources: BrowseItem[] = [
    ...homeFeed.keepListening.filter((it) => it.kind === "album"),
    ...homeFeed.ytItems,
  ];

  const pickRandom = (list: BrowseItem[]) =>
    list.length ? list[Math.floor(Math.random() * list.length)] : null;

  if (userSongs.length > 0 && (otherSources.length === 0 || Math.random() < 0.8)) {
    return pickRandom(userSongs);
  }
  return pickRandom(otherSources) ?? pickRandom(userSongs);
}

/** Android HomeScreen.kt 4-tier daily randomized section ordering. */
export function sortHomeSectionsAndroid<T extends { key: string }>(
  sections: T[],
  daySeed: number
): T[] {
  const score = (key: string): number => {
    const rng = mulberry32(daySeed + hashString(key));
    const randRange = (min: number, max: number) => min + Math.floor(rng() * (max - min));
    switch (key) {
      case "@quick_picks":
        return 10000;
      case "@speed_dial":
      case "@shortcuts":
      case "@daily_discover":
        return 500 + randRange(-200, 400);
      case "@keep_listening":
      case "@library_playlists":
      case "@forgotten_favorites":
      case "@community":
        return 300 + randRange(-100, 400);
      default:
        return 100 + randRange(-50, 50);
    }
  };
  return sections.slice().sort((a, b) => score(b.key) - score(a.key));
}
