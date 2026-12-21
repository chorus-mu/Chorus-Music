// Shared reactive app state (playback + session), set up ONCE by the root layout. Components import
// `playback`/`session` and read them reactively; the Rust side drives them via Tauri events.
// context/11 UI contract — this module only calls commands / subscribes to events.
import { browser } from '$app/environment';
import { goto } from '$app/navigation';
import { listen } from './ipc';
import * as api from './api';
import type {
	Account,
	AccountIdentity,
	BrowseItem,
	NowPlaying,
	QueueState,
	Rating,
	SongItem
} from './api';
import { applyLtState, lt } from './lt.svelte';
import { applyLinkState, link } from './link.svelte';
import { clearCached, invalidateCached, LIBRARY_SONGS_KEY } from './pagecache';
import * as pl from './personal';
import type { Personal } from './personal';
import { appearance } from './theme.svelte';
import { currentLocale, pushLocaleToRust, t } from './i18n.svelte';
import { friendlyNetError, isUnreachable } from './neterr';
import { whenBackOnline } from './reconnect';

export const playback = $state({
	now: null as NowPlaying | null,
	queue: { items: [], currentIndex: 0 } as QueueState,
	paused: false,
	position: 0,
	positionAt: 0,
	duration: 0,
	volume: 100,
	speed: 1,
	semitones: 0,
	karaoke: false,
	reverb: { ...api.DEFAULT_REVERB },
	liked: false,
	rating: 'indifferent' as Rating
});

export const np = $state({ open: false, tab: 'lyrics' as 'queue' | 'lyrics' });

export const karaokeStatus = $state({
	state: 'off' as 'off' | 'needs-model' | 'preparing' | 'ready' | 'error' | 'too-long',
	progress: undefined as number | undefined,
	code: undefined as api.KaraokeErrorCode | undefined
});

export const karaokeQueue = $state<{ slots: api.KaraokeQueueSlot[] }>({ slots: [] });

export type KaraokeTrackState = {
	state: 'off' | 'needs-model' | 'preparing' | 'ready' | 'error' | 'too-long';
	progress?: number;
	code?: api.KaraokeErrorCode | undefined;
	etaSecs?: number;
};

const karaokeByTrack = $state<Record<string, KaraokeTrackState>>({});
const karaokeStreaming = $state<Record<string, boolean>>({});
const karaokeEtaStart: Record<string, { at: number; progress: number; last: number }> = {};

function karaokeEta(videoId: string, progress: number | undefined): number | undefined {
	if (progress === undefined) return undefined;
	const now = Date.now();
	const start = karaokeEtaStart[videoId];

	if (!start || progress < start.progress || now - start.last > 30_000) {
		karaokeEtaStart[videoId] = { at: now, progress, last: now };
		return undefined;
	}
	start.last = now;
	const moved = progress - start.progress;
	if (moved < 0.03) return undefined;
	return (((now - start.at) / 1000) * (1 - progress)) / moved;
}

export function karaokeTrack(videoId: string | undefined): KaraokeTrackState | undefined {
	return videoId ? karaokeByTrack[videoId] : undefined;
}

function syncKaraokeStatus() {
	const id = playback.now?.videoId;
	const entry = id ? karaokeByTrack[id] : undefined;
	if (id && karaokeStreaming[id] && (!entry || entry.state === 'preparing')) {
		karaokeStatus.state = 'ready';
		karaokeStatus.progress = undefined;
		karaokeStatus.code = undefined;
	} else if (entry) {
		karaokeStatus.state = entry.state;
		karaokeStatus.progress = entry.progress;
		karaokeStatus.code = entry.code;
	} else {
		karaokeStatus.state = playback.karaoke ? 'preparing' : 'off';
		karaokeStatus.progress = undefined;
		karaokeStatus.code = undefined;
	}
}

function hasKaraokeError(): boolean {
	return karaokeStatus.state === 'error' || Object.values(karaokeByTrack).some((e) => e.state === 'error');
}

export type KaraokeModelState = {
	installed: boolean;
	downloading: boolean;
	downloaded: number;
	total: number;
	error: api.KaraokeModelErrorCode | undefined;
};

export const karaokeModels = $state<Record<api.KaraokeModelId, KaraokeModelState>>({
	light: { installed: false, downloading: false, downloaded: 0, total: 0, error: undefined },
	balanced: { installed: false, downloading: false, downloaded: 0, total: 0, error: undefined },
	best: { installed: false, downloading: false, downloaded: 0, total: 0, error: undefined }
});

export const karaokeSelection = $state<{ model: api.KaraokeModelId }>({ model: 'light' });

export async function refreshKaraokeModels(): Promise<void> {
	await Promise.all(
		(Object.keys(karaokeModels) as api.KaraokeModelId[]).map(async (id) => {
			try {
				const s = await api.karaokeModelStatus(id);
				if (!s) return;
				karaokeModels[id].installed = s.installed;
				karaokeModels[id].downloading = s.downloading;
				karaokeModels[id].total = s.sizeBytes;
			} catch {
				// Advisory.
			}
		})
	);
}

export const karaokeConsent = $state({ open: false, model: 'light' as api.KaraokeModelId, enableAfter: false });

export const karaokeAvailability = $state({
	reason: undefined as api.KaraokeUnavailableReason | undefined,
	processor: undefined as 'gpu' | 'cpu' | undefined,
	device: 'auto' as api.KaraokeDevice,
	gpuSupported: false,
	autoSupported: false
});

export function applyKaraokeStatus(s: api.KaraokeEngineStatus) {
	karaokeAvailability.reason = s.availability === 'unavailable' ? s.reason : undefined;
	karaokeAvailability.processor = s.processor;
	karaokeAvailability.device = s.device;
	karaokeAvailability.gpuSupported = s.gpuSupported;
	karaokeAvailability.autoSupported = s.autoSupported;
}

export async function refreshKaraokeAvailability(): Promise<void> {
	try {
		const s = await api.karaokeEngineStatus();
		applyKaraokeStatus(s);
	} catch {
		// Status is advisory; the toggle itself still reports errors.
	}
}

export async function setKaraokeDevice(device: api.KaraokeDevice): Promise<boolean> {
	const prev = karaokeAvailability.device;
	karaokeAvailability.device = device;
	try {
		await api.karaokeDeviceSet(device);
		const s = await api.karaokeEngineStatus();
		applyKaraokeStatus(s);
		return true;
	} catch {
		karaokeAvailability.device = prev;
		toast.error(t('karaoke.settings.device_failed'));
		return false;
	}
}

function karaokeDownloadErrorCode(e: unknown): api.KaraokeModelErrorCode {
	const s = String(e);
	return s === 'network' || s === 'verify' || s === 'disk' ? s : 'failed';
}

export function confirmKaraokeModelDownload(model?: api.KaraokeModelId) {
	const target = model ?? karaokeConsent.model ?? karaokeSelection.model;
	if (karaokeModels[target]?.installed) {
		karaokeConsent.open = false;
		if (karaokeSelection.model !== target) {
			api.karaokeModelSet(target)
				.then(() => {
					karaokeSelection.model = target;
				})
				.catch((e) => toast.error(String(e)));
		}
		return;
	}
	karaokeModels[target].error = undefined;
	api.karaokeModelDownload(target).catch((e) => {
		const s = String(e);
		if (s !== 'cancelled') {
			const code = karaokeDownloadErrorCode(e);
			karaokeModels[target].error = code;
			toast.error(t(`karaoke.download_error.${code}`));
		}
		karaokeModels[target].downloading = false;
	});
}

export function cancelKaraokeModelDownload() {
	karaokeConsent.open = false;
	api.karaokeModelCancel().catch((e) => {
		toast.error(String(e));
	});
}

export async function deleteKaraokeModel(model: api.KaraokeModelId) {
	try {
		await api.karaokeModelDelete(model);
		toast.success(t('karaoke.settings.deleted'));
	} catch (e) {
		const errStr = String(e);
		if (errStr.includes('in_use')) {
			toast.error(t('karaoke.settings.delete_in_use'));
		} else {
			toast.error(t('karaoke.settings.delete_failed'));
		}
	} finally {
		void refreshKaraokeModels();
	}
}

export function dismissKaraokeConsent() {
	karaokeConsent.open = false;
	karaokeConsent.enableAfter = false;
}

export async function chooseKaraokeModel(model: api.KaraokeModelId): Promise<void> {
	if (!karaokeModels[model]?.installed) {
		karaokeConsent.model = model;
		karaokeConsent.enableAfter = playback.karaoke;
		karaokeConsent.open = true;
		return;
	}
	const prev = karaokeSelection.model;
	karaokeSelection.model = model;
	try {
		await api.karaokeModelSet(model);
		applyKaraokeStatus(await api.karaokeEngineStatus());
	} catch {
		karaokeSelection.model = prev;
		toast.error(t('karaoke.error.failed'));
	}
}

export function openKaraokeSettings(): void {
	goto('/settings?tab=playback#settings-karaoke');
}

export const prefs = $state({
	musicVideos: true,
	discordRpc: false,
	nativeVideo: false,
	ambient: false,
	autoplay: true
});

export function setAutoplay(on: boolean): void {
	if (!link.remote) prefs.autoplay = on;
	playback.queue.autoplay = on;
	api.setSetting('autoplay', on ? 'true' : 'false').catch((e) => toast.error(String(e)));
}

export const videoReady: Record<string, true> = $state({});

const videoUrls = new Map<string, Promise<string | null>>();
export function wantedVideoHeight() {
	const px = appearance.classicPlayer
		? (window.innerHeight - 176) * 0.85
		: window.innerHeight - 368;
	return [360, 480, 720].find((h) => h >= px) ?? 720;
}

export function videoUrlFor(videoId: string): Promise<string | null> {
	let p = videoUrls.get(videoId);
	if (!p) {
		p = api.videoStream(videoId, wantedVideoHeight()).catch(() => null);
		if (videoUrls.size >= 8) videoUrls.delete(videoUrls.keys().next().value!);
		videoUrls.set(videoId, p);
	}
	return p;
}

export function forgetVideoUrl(videoId: string) {
	videoUrls.delete(videoId);
	api.forgetVideoStream(videoId).catch(() => {});
}

export const openPlayer = () => {
	if (appearance.openPlayerOnPlay) np.open = true;
};

export function playSong(song: SongItem) {
	openPlayer();
	return api.play(song);
}

export const auth = $state({
	account: null as Account | null,
	epoch: 0
});

export const library = $state({
	items: [] as BrowseItem[],
	loaded: false,
	loading: false,
	error: null as string | null,
	albums: [] as BrowseItem[],
	artists: [] as BrowseItem[],
	subscriptions: [] as BrowseItem[],
	extrasLoaded: false,
	extrasLoading: false,
	extrasError: null as string | null,
	uploadAlbums: [] as BrowseItem[],
	uploadAlbumsLoaded: false,
	uploadAlbumsLoading: false,
	uploadAlbumsError: null as string | null
});

let libraryGeneration = 0;

function resetLibraryForAccount() {
	libraryGeneration++;
	library.items = [];
	savedIn.map = {};
	savedIn.readOnly = [];
	library.loaded = false;
	library.loading = false;
	library.error = null;
	library.albums = [];
	library.artists = [];
	library.subscriptions = [];
	library.extrasLoaded = false;
	library.extrasLoading = false;
	library.extrasError = null;
	library.uploadAlbums = [];
	library.uploadAlbumsLoaded = false;
	library.uploadAlbumsLoading = false;
	library.uploadAlbumsError = null;
}

export async function loadLibrary(force = false) {
	if (library.loading || (library.loaded && !force)) return;
	const generation = libraryGeneration;
	library.loading = true;
	library.error = null;
	try {
		const items = await api.getLibrary();
		if (generation !== libraryGeneration) return;
		library.items = items;
		library.loaded = true;
	} catch (e) {
		if (generation === libraryGeneration) library.error = String(e);
		if (isUnreachable(String(e)))
			whenBackOnline(() => generation === libraryGeneration && loadLibrary());

		refreshLocalPlaylists();
	} finally {
		if (generation === libraryGeneration) library.loading = false;
	}
}

export async function loadLibraryExtras(force = false) {
	if (library.extrasLoading || (library.extrasLoaded && !force)) return;
	const generation = libraryGeneration;
	library.extrasLoading = true;
	library.extrasError = null;
	try {
		const [albums, artists, subscriptions] = await Promise.all([
			api.getLibraryAlbums(),
			api.getLibraryArtists(),
			api.getLibrarySubscriptions()
		]);
		if (generation !== libraryGeneration) return;
		library.albums = albums;
		library.artists = artists;
		library.subscriptions = subscriptions;
		library.extrasLoaded = true;
	} catch (e) {
		if (generation === libraryGeneration) library.extrasError = String(e);
		if (isUnreachable(String(e)))
			whenBackOnline(() => generation === libraryGeneration && loadLibraryExtras());
	} finally {
		if (generation === libraryGeneration) library.extrasLoading = false;
	}
}

export async function loadUploadAlbums(force = false) {
	if (library.uploadAlbumsLoading || (library.uploadAlbumsLoaded && !force)) return;
	const generation = libraryGeneration;
	library.uploadAlbumsLoading = true;
	library.uploadAlbumsError = null;
	try {
		const albums = await api.getUploadAlbums();
		if (generation !== libraryGeneration) return;
		library.uploadAlbums = albums;
		library.uploadAlbumsLoaded = true;
	} catch (e) {
		if (generation === libraryGeneration) library.uploadAlbumsError = String(e);
	} finally {
		if (generation === libraryGeneration) library.uploadAlbumsLoading = false;
	}
}

export async function createLibraryPlaylist(title: string, local: boolean): Promise<BrowseItem> {
	const id = await api.createPlaylist(title, local);
	if (local) {
		await refreshLocalPlaylists();
		return (
			library.items.find((i) => i.id === id) ?? {
				kind: 'playlist',
				id,
				title,
				subtitle: t('library.local_playlist_subtitle', { count: 0 })
			}
		);
	}

	const browseId = id.startsWith('VL') ? id : `VL${id}`;
	const subtitle = undefined;
	const item: BrowseItem = { kind: 'playlist', id: browseId, title, subtitle };
	library.items = [item, ...library.items];
	return item;
}

export async function refreshLocalPlaylists(): Promise<void> {
	let local: BrowseItem[];
	try {
		local = await api.getLocalPlaylists();
	} catch {
		return;
	}
	const rest = library.items.filter((i) => !api.isLocalPlaylist(i.id));
	const at = rest[0]?.id === api.ON_REPEAT_ID ? 1 : 0;
	library.items = [...rest.slice(0, at), ...local, ...rest.slice(at)];
}

export function patchLibraryPlaylist(playlistId: string, patch: Partial<BrowseItem>) {
	library.items = library.items.map((it) => (it.id === playlistId ? { ...it, ...patch } : it));
}

export function forgetPlaylist(playlistId: string) {
	library.items = library.items.filter((i) => i.id !== playlistId);
	for (const [videoId, ids] of Object.entries(savedIn.map)) {
		if (ids.includes(playlistId)) savedIn.map[videoId] = ids.filter((id) => id !== playlistId);
	}
	pl.forgetIds(personal, [playlistId]);
	savePersonal();
}

export function bumpLibraryTrackCount(playlistId: string, delta: number) {
	if (api.isLocalPlaylist(playlistId)) {
		refreshLocalPlaylists();
		return;
	}
	library.items = library.items.map((it) => {
		if (it.id !== playlistId || !it.subtitle) return it;
		const subtitle = it.subtitle
			.replace(/\d(?:[\d,.\s]*\d)?(?=\D*$)/, (m) =>
				Math.max(0, parseInt(m.replace(/\D/g, ''), 10) + delta).toLocaleString()
			)
			.replace(/\b([\d,]+) tracks?$/, (_, n) => `${n} track${n === '1' ? '' : 's'}`);
		return { ...it, subtitle };
	});
}

export const savedIn = $state({
	map: {} as Record<string, string[]>,
	readOnly: [] as string[]
});

export function savedPlaylists(videoId: string): BrowseItem[] {
	const ids = savedIn.map[videoId];
	if (!ids?.length) return [];
	const holding = new Set(ids.filter((id) => id !== api.LIKED_MUSIC_ID));
	return library.items.filter((it) => holding.has(it.id));
}

const indexHasAnything = $derived(Object.keys(savedIn.map).length > 0);

export const anySaved = () => indexHasAnything;

export async function loadSavedIndex() {
	const generation = libraryGeneration;
	const apply = (map: Record<string, string[]>) => {
		if (generation === libraryGeneration) savedIn.map = map;
	};

	const applyReadOnly = () =>
		api
			.readonlyPlaylists()
			.then((ids) => {
				if (generation === libraryGeneration) savedIn.readOnly = ids;
			})
			.catch(() => {});
	await applyReadOnly();
	await api
		.playlistIndex()
		.then(apply)
		.catch(() => {});
	await api
		.syncPlaylistIndex()
		.then(apply)
		.catch(() => {});
	await applyReadOnly();
}

export function noteSavedIn(playlistId: string, videoIds: string[]) {
	for (const videoId of videoIds) {
		const ids = savedIn.map[videoId] ?? [];
		if (!ids.includes(playlistId)) savedIn.map[videoId] = [...ids, playlistId];
	}
}

export function noteUnsavedFrom(playlistId: string, videoId: string) {
	const ids = savedIn.map[videoId];
	if (ids?.includes(playlistId)) savedIn.map[videoId] = ids.filter((id) => id !== playlistId);
}

export const local = $state({
	folders: [] as string[],
	albums: [] as BrowseItem[],
	artists: [] as BrowseItem[],
	songs: [] as SongItem[],
	loading: false,
	scanned: false,
	error: null as string | null
});

export function forgetLocal(removed: string[]) {
	if (!removed.length) return;
	const gone = new Set(removed);
	local.songs = local.songs.filter((s) => !gone.has(s.video_id));
	local.albums = local.albums.filter((a) => !gone.has(a.id));
	local.artists = local.artists.filter((a) => !gone.has(a.id));
	const dropped = pl.forgetIds(personal, removed);
	savePersonal();
	if (dropped)
		toast(
			dropped === 1
				? t('toasts.shortcuts_dropped_one')
				: t('toasts.shortcuts_dropped', { count: dropped })
		);
}

function applyLocal(lib: api.LocalLibrary) {
	local.folders = lib.folders;
	local.albums = lib.albums;
	local.artists = lib.artists;
	local.songs = lib.songs;
	local.scanned = true;
	local.error = null;
	forgetLocal(lib.removed);
}

async function runLocal(call: () => Promise<api.LocalLibrary>) {
	local.loading = true;
	try {
		applyLocal(await call());
	} catch (e) {
		local.error = String(e);
	} finally {
		local.loading = false;
	}
}

export const scanLocal = () =>
	local.loading ? Promise.resolve() : runLocal(api.getLocalLibrary);
export const addLocalFolder = (path: string) => runLocal(() => api.addLocalFolder(path));
export const removeLocalFolder = (path: string) => runLocal(() => api.removeLocalFolder(path));


// --- Personalization: the Shortcuts grid, sidebar pins, play recency (see personal.ts) ----------
// The Shortcuts grid holds what the user puts in it, plus the one tile the app suggests (On
// Repeat, via `seedOnRepeatPick`). See `personal.ts`.
// localStorage rather than SQLite: only the webview ever reads this, so a table + commands + a
// `UI_SETTINGS` allowlist entry would buy nothing. Loaded at module scope (guarded like the layout's
// `initTheme`) so the sidebar and home grid render sorted on the very first paint.
// ponytail: move to db.rs if it ever needs to be account-scoped or readable outside the webview.
const PERSONAL_KEY = 'chorusdeck:personal';
const LEGACY_PERSONAL_KEY = 'chorus:personal';

export const personal = $state<Personal>(pl.empty());

if (browser) {
	try {
		const raw = localStorage.getItem(PERSONAL_KEY) ?? localStorage.getItem(LEGACY_PERSONAL_KEY);
		Object.assign(personal, pl.hydrate(JSON.parse(raw ?? 'null')));
	} catch {
		// Unreadable blob — start clean rather than break startup.
	}
}

function savePersonal() {
	if (!browser) return;
	try {
		localStorage.setItem(PERSONAL_KEY, JSON.stringify(personal));
	} catch {
		// Quota or a locked store: personalization is best-effort, never fatal.
	}
}

/** Pin to Speed dial (evicting the tile gone longest unplayed when the grid is full). */
export function addPick(item: BrowseItem) {
	const added = pl.addPick(personal, item);
	savePersonal();
	toast.success(added ? 'Pinned to Speed dial' : 'Already in Speed dial');
}

/** Drop landed: move (or add) a tile so it sits before `beforeId` — null appends. No toast: the
 *  grid rearranging under the cursor is its own feedback. */
export function placePick(item: BrowseItem, beforeId: string | null) {
	pl.placePick(personal, item, beforeId);
	savePersonal();
}

export function removePick(id: string) {
	pl.removePick(personal, id);
	savePersonal();
	toast.success('Unpinned from Speed dial');
}

export async function seedOnRepeatPick() {
}

export function saveHome(patch: Partial<pl.HomeLayout>) {
	personal.home = { ...personal.home, ...patch };
	savePersonal();
}

export function resetHome() {
	pl.resetHome(personal);
	savePersonal();
}

export function adoptHomeKinds(sections: { title: string; kind?: string }[]) {
	if (pl.adoptKinds(personal, sections)) savePersonal();
}

export function touchPick(id: string) {
	if (pl.touchPick(personal, id)) savePersonal();
}

export function noteSearch(query: string) {
	if (pl.noteSearch(personal, query)) savePersonal();
}
export function forgetSearch(query: string) {
	pl.forgetSearch(personal, query);
	savePersonal();
}
export function clearSearches() {
	personal.searches = [];
	savePersonal();
}

export function toggleSaved(item: BrowseItem): boolean {
	const saved = pl.toggleSaved(personal, item);
	savePersonal();
	return saved;
}

export const isSaved = (id: string): boolean => pl.isSaved(personal, id);
export const isSynced = (id: string): boolean => pl.isSynced(personal, id);

export function inLibrary(item: BrowseItem): boolean {
	return pl.isSaved(personal, item.id);
}

export async function addToLibrary(item: BrowseItem): Promise<'saved' | 'already'> {
	if (inLibrary(item)) return 'already';
	pl.toggleSaved(personal, item);
	savePersonal();
	return 'saved';
}

export function ownedByUser(item: BrowseItem): boolean {
	if (item.id === api.LIKED_MUSIC_ID || item.id === api.ON_REPEAT_ID || api.isLocalId(item.id))
		return true;
	if (item.isUpload) return true;
	return false;
}

export async function removeFromLibrary(item: BrowseItem): Promise<void> {
	if (pl.isSaved(personal, item.id)) {
		pl.toggleSaved(personal, item);
		savePersonal();
	}
}

export function noteLibrary(item: BrowseItem, saved: boolean) {
	if (saved !== pl.isSaved(personal, item.id)) pl.toggleSaved(personal, item);
	if (saved) pl.markSynced(personal, [item.id]);
	savePersonal();
}

export function togglePin(id: string) {
	const result = pl.togglePin(personal, id);
	if (result === 'full') toast.error(t('toasts.pins_full', { max: pl.MAX_PINS }));
	else savePersonal();
	return result;
}

const ratings = $state<Record<string, Rating>>({});

const MAX_OVERRIDES = 500;
function capOverrides(map: Record<string, unknown>): void {
	if (Object.keys(map).length > MAX_OVERRIDES) for (const k in map) delete map[k];
}

export function ratingOf(song: SongItem): Rating {
	if (playback.now?.videoId === song.video_id) return playback.rating;
	return (
		ratings[song.video_id] ??
		song.rating ??
		(savedIn.map[song.video_id]?.includes(api.LIKED_MUSIC_ID) ? 'like' : 'indifferent')
	);
}

export const isLiked = (song: SongItem): boolean => ratingOf(song) === 'like';

export async function setLiked(song: SongItem, liked: boolean): Promise<void> {
	return setRating(song, liked ? 'like' : 'indifferent');
}

export function toggleNowPlayingLike(): Promise<void> {
	const n = playback.now;
	if (!n) return Promise.resolve();
	return toggleLike({
		video_id: n.videoId,
		title: n.title,
		artists: n.artists,
		artist_id: n.artistId,
		artist_runs: n.artistRuns ?? [],
		album: n.album ?? undefined,
		thumbnail: n.thumbnail,
		duration: n.duration
	});
}

export const toggleNowPlayingRating = toggleNowPlayingLike;

let volFrame: number | null = null;

export function dragVolume(v: number) {
	playback.volume = v;
	if (volFrame !== null) return;
	volFrame = requestAnimationFrame(() => {
		volFrame = null;
		api.setVolume(playback.volume);
	});
}

export function commitVolume(v: number) {
	if (volFrame !== null) {
		cancelAnimationFrame(volFrame);
		volFrame = null;
	}
	playback.volume = v;
	api.setVolume(v);
	api.setSetting('volume', String(v)).catch(() => {});
}

let volSettle: ReturnType<typeof setTimeout> | undefined;

export function nudgeVolume(delta: number) {
	dragVolume(Math.min(100, Math.max(0, playback.volume + delta)));
	clearTimeout(volSettle);
	volSettle = setTimeout(() => commitVolume(playback.volume), 400);
}

export function wheelVolume(e: WheelEvent) {
	e.preventDefault();
	nudgeVolume(e.deltaY < 0 ? 5 : -5);
}

export function setTempoPitch(speed: number, semitones: number, reverb = playback.reverb) {
	return api.setPlaybackParams(speed, semitones, reverb).catch((e) => {
		toast.error(String(e));
		playback.reverb = { ...playback.reverb };
	});
}

export const SKIP_SECS = 15;
export function skipBy(secs: number) {
	seekTo(playback.position + secs);
}

export function seekTo(secs: number) {
	const to = Math.max(0, Math.min(secs, playback.duration || Infinity));
	playback.position = to;
	playback.positionAt = performance.now();
	api.seek(to);
}

function isUnavailableReason(k: string): k is api.KaraokeUnavailableReason {
	return ['not_installed', 'corrupt', 'vc_runtime', 'load_failed', 'proxy', 'stopped'].includes(k);
}

export function toggleKaraoke() {
	const previous = playback.karaoke;
	const next = !previous;
	if (next && !karaokeModels[karaokeSelection.model]?.installed) {
		karaokeConsent.model = karaokeSelection.model;
		karaokeConsent.enableAfter = true;
		karaokeConsent.open = true;
		return;
	}
	playback.karaoke = next;
	if (!next) {
		for (const k in karaokeByTrack) delete karaokeByTrack[k];
		for (const k in karaokeStreaming) delete karaokeStreaming[k];
		karaokeQueue.slots = [];
		syncKaraokeStatus();
	}
	api.setKaraoke(next)
		.then(() => {
			if (next) karaokeAvailability.reason = undefined;
		})
		.catch((e) => {
			playback.karaoke = previous;
			const key = String(e);
			if (isUnavailableReason(key)) {
				toast.error(t(`karaoke.unavailable.${key}`));
			} else {
				toast.error(t('karaoke.error.failed'));
			}
			void refreshKaraokeAvailability();
		});
}

export async function retryKaraoke(_manual = true): Promise<void> {
	try {
		await api.karaokeRetryFailed();
	} catch {
		// Never throws
	}
}

export function playAt(videoId: string, secs: number, title?: string) {
	if (playback.now?.videoId === videoId) return seekTo(secs);
	const i = playback.queue.items.findIndex((s) => s.video_id === videoId);
	if (i >= 0) {
		api.playIndex(i, secs).catch((e) => toast.error(String(e)));
		return;
	}
	startRadio('song', videoId, title, secs);
}

let preMute = 100;

export function toggleMute() {
	const muted = playback.volume === 0;
	if (!muted) preMute = playback.volume;
	commitVolume(muted ? preMute || 100 : 0);
}

export function openMiniPlayer() {
	api.openMini().catch((e) => toast.error(String(e)));
}

export function cycleRepeat(): Promise<void> {
	const r = playback.queue.repeat ?? 'off';
	const next = r === 'off' ? 'all' : r === 'all' ? 'one' : 'off';
	playback.queue.repeat = next;
	return api.setRepeat(next);
}

const rated = (r: Rating) =>
	t(r === 'like' ? 'toasts.liked' : 'toasts.removed_from_liked');

async function rate(song: SongItem, next: Rating, msg?: string) {
	if (ratingOf(song) === next) return;
	try {
		await setRating(song, next);
		toast.success(msg ?? rated(next));
	} catch (e) {
		toast.error(String(e));
	}
}

export async function setRating(song: SongItem, next: Rating): Promise<void> {
	const prev = ratingOf(song);
	const isNow = playback.now?.videoId === song.video_id;
	ratings[song.video_id] = next;
	capOverrides(ratings);
	if (isNow) {
		playback.rating = next;
		playback.liked = next === 'like';
	}
	try {
		await api.rate(song.video_id, next, song);
	} catch (e) {
		ratings[song.video_id] = prev;
		if (isNow) {
			playback.rating = prev;
			playback.liked = prev === 'like';
		}
		throw e;
	}

	if (next === 'like') noteSavedIn(api.LIKED_MUSIC_ID, [song.video_id]);
	else noteUnsavedFrom(api.LIKED_MUSIC_ID, song.video_id);
	invalidateCached(LIBRARY_SONGS_KEY);
	if (next === 'dislike') dropDisliked(song.video_id, isNow);
}

async function dropDisliked(videoId: string, isNow: boolean) {
	const { items, currentIndex } = playback.queue;

	for (let i = items.length - 1; i > currentIndex; i--) {
		if (items[i]?.video_id === videoId) await api.removeFromQueue(i).catch(() => {});
	}
	if (isNow) api.nextTrack().catch((e) => toast.error(String(e)));
}

const songLibrary = $state<Record<string, boolean>>({});

type LibraryToggle = NonNullable<SongItem['library']>;

const lookedUp = $state<Record<string, LibraryToggle | null>>({});
const lookingUp = $state<Record<string, true>>({});
const lookupKey = (song: SongItem) => `${auth.epoch}:${song.video_id}`;

function libraryOf(song: SongItem): LibraryToggle | undefined {
	return song.library ?? lookedUp[lookupKey(song)] ?? undefined;
}

export async function lookUpSongLibrary(song: SongItem): Promise<void> {
	const k = lookupKey(song);
	if (song.library || song.is_video || song.is_upload || api.isLocalId(song.video_id)) return;
	if (!auth.account?.signedIn || k in lookedUp || lookingUp[k]) return;
	lookingUp[k] = true;
	try {
		lookedUp[k] = (await api.song(song.video_id)).library ?? null;
		capOverrides(lookedUp);
	} catch {
		// Unrecorded: see above.
	} finally {
		delete lookingUp[k];
	}
}

export function songLibraryPending(song: SongItem): boolean {
	return !!lookingUp[lookupKey(song)];
}

export function songLibraryToken(song: SongItem): string | undefined {
	const library = libraryOf(song);
	return inSongLibrary(song) ? library?.remove_token : library?.add_token;
}

export function songLibraryRemoval(song: SongItem): 'token' | 'like' | undefined {
	if (song.library?.remove_token) return 'token';
	return isLiked(song) ? 'like' : undefined;
}

export async function removeSongFromLibrary(song: SongItem): Promise<boolean> {
	const how = songLibraryRemoval(song);
	if (!how) return false;
	if (how === 'like') {
		await rate(song, 'indifferent', t('toasts.removed_from_library'));
		return ratingOf(song) !== 'like';
	}
	try {
		await api.setSongSaved(song.library!.remove_token!);
		songLibrary[song.video_id] = false;
		capOverrides(songLibrary);
		toast.success(t('toasts.removed_from_library'));
		return true;
	} catch (e) {
		toast.error(String(e));
		return false;
	}
}

export function inSongLibrary(song: SongItem): boolean {
	return songLibrary[song.video_id] ?? libraryOf(song)?.in_library ?? false;
}

export async function toggleSongLibrary(song: SongItem): Promise<void> {
	const next = !inSongLibrary(song);
	const token = songLibraryToken(song);
	if (!token) return;
	songLibrary[song.video_id] = next;
	capOverrides(songLibrary);
	try {
		await api.setSongSaved(token);
		invalidateCached(LIBRARY_SONGS_KEY);
		toast.success(next ? t('library.saved_to_library') : t('toasts.removed_from_library'));
	} catch (e) {
		delete songLibrary[song.video_id];
		toast.error(String(e));
	}
}

export function toggleLike(song: SongItem) {
	return rate(song, isLiked(song) ? 'indifferent' : 'like');
}
export const toggleRating = (song: SongItem, _want: 'like' | 'dislike' = 'like') => toggleLike(song);

let pendingRecent: { source: BrowseItem; sourceId: string } | null = null;

function landRecent(sourceId?: string | null) {
	if (!pendingRecent || sourceId !== pendingRecent.sourceId) return;
	pl.noteRecent(personal, pendingRecent.source);
	pendingRecent = null;
	savePersonal();
}

export function playFrom(
	source: BrowseItem,
	items: SongItem[],
	start: number | null,
	sourceId?: string,
	shuffle?: boolean,
	continuation?: string
) {
	if (!sourceId || playback.queue.sourceId === sourceId) {
		pendingRecent = null;
		pl.noteRecent(personal, source);
	} else pendingRecent = { source, sourceId };
	pl.touchPick(personal, source.id);
	savePersonal();
	openPlayer();
	return api.playPlaylist(items, start, sourceId, source.title, shuffle, continuation);
}

export async function enqueue(
	items: SongItem[],
	next: boolean,
	from?: string,
	continuation?: string
) {
	if (!items.length) return;
	try {
		await (next ? api.playNext(items, from) : api.addToQueue(items, from, continuation));
	} catch (e) {
		toast.error(String(e));
		return;
	}
	if (lt.role === 'guest') return;
	const n = items.length;
	if (next)
		toast.success(n === 1 ? t('toasts.playing_next_one') : t('toasts.playing_next', { count: n }));
	else
		toast.success(
			n === 1 ? t('toasts.added_to_queue_one') : t('toasts.added_to_queue', { count: n })
		);
}

export async function startRadio(
	kind: 'song' | 'artist' | 'album' | 'playlist',
	id: string,
	name?: string,
	start?: number
) {
	toast(t('toasts.starting_radio'));
	openPlayer();
	try {
		await api.startRadio(kind, id, name, start);
	} catch (e) {
		toast.error(String(e));
	}
}

// Transient UI state for write actions.
export const ui = $state({
	addSongs: null as SongItem[] | null,
	newPlaylist: null as { songs: SongItem[] } | null,
	addPending: false,
	share: null as BrowseItem | null,
	toast: null as Toast | null,
	settingsOpen: false,
	tempoPitchOpen: false,
	settingsFocus: null as 'lyrics' | 'devices' | 'karaoke' | null,
	ltOpen: false,
	linkOpen: false,
	paletteOpen: false,
	fullScreenOpen: false,
	coverAway: false,
	shortcutsOpen: false,
	channelPickerOpen: false,
	channelPickerRequired: false,
	channelIdentities: [] as AccountIdentity[],
	epoch: 0,
	sidebarCollapsed: browser && localStorage.getItem('sidebar_collapsed') === '1'
});

export function refreshView() {
	clearCached();
	ui.epoch++;
}

export function refreshLanguage() {
	refreshView();
	loadLibrary(true);
	if (library.extrasLoaded) loadLibraryExtras(true);
	if (library.uploadAlbumsLoaded) loadUploadAlbums(true);
}

export function openChannelPicker(required = false) {
	ui.channelPickerRequired = required;
	ui.channelIdentities = [];
	ui.channelPickerOpen = true;
}

export function toggleSidebar() {
	ui.sidebarCollapsed = !ui.sidebarCollapsed;
	localStorage.setItem('sidebar_collapsed', ui.sidebarCollapsed ? '1' : '0');
}

export type Toast = { msg: string; kind: 'info' | 'success' | 'error' };

let seq = 0;

function show(msg: string, kind: Toast['kind']) {
	const id = ++seq;
	ui.toast = { msg: friendlyNetError(msg, t('errors.unreachable')), kind };
	setTimeout(() => {
		if (seq === id) ui.toast = null;
	}, 2500);
}

export const toast = Object.assign((msg: string) => show(msg, 'info'), {
	info: (msg: string) => show(msg, 'info'),
	success: (msg: string) => show(msg, 'success'),
	error: (msg: string) => show(msg, 'error')
});

export function openShare(item: BrowseItem) {
	ui.share = item;
}

export function openAddToPlaylist(song: SongItem) {
	openAddManyToPlaylist([song]);
}

export function openNewPlaylist(songs: SongItem[] = []) {
	ui.newPlaylist = { songs };
}

async function addToOne(
	target: BrowseItem,
	songs: SongItem[],
	allowDuplicates: boolean
): Promise<{
	added: SongItem[];
	dupes: number;
	failure: string | null;
	refused?: boolean;
	aborted: boolean;
}> {
	const local = api.isLocalPlaylist(target.id);
	const epoch = auth.epoch;
	let added: SongItem[] = [];
	let confirmed: SongItem[] = [];
	let failure: string | null = null;
	let refused = false;
	if (local) {
		const went = await api.addToLocalPlaylist(target.id, songs);
		if (epoch !== auth.epoch) {
			return { added: [], dupes: 0, failure: null, aborted: true };
		}
		added = songs.filter((_, i) => went[i]);
		confirmed = songs;
	} else {
		for (const song of songs) {
			if (epoch !== auth.epoch) break;
			try {
				if (await api.addToPlaylist(target.id, song.video_id, allowDuplicates)) added.push(song);
				confirmed.push(song);
			} catch (e) {
				refused = e === api.PLAYLIST_NOT_EDITABLE;
				failure = refused
					? t('toasts.playlist_not_editable', { playlist: target.title })
					: String(e);
				break;
			}
		}
		if (epoch !== auth.epoch) {
			return { added: [], dupes: 0, failure: null, aborted: true };
		}
	}
	if (epoch !== auth.epoch) {
		return { added: [], dupes: 0, failure: null, aborted: true };
	}
	const dupes = confirmed.length - added.length;
	noteSavedIn(target.id, confirmed.map((s) => s.video_id));
	if (added.length) {
		bumpLibraryTrackCount(target.id, added.length);
		notePlaylistAdd(target.id, added);
	}
	return { added, dupes, failure, refused, aborted: false };
}

export async function addSongsToPlaylist(target: BrowseItem, songs: SongItem[]): Promise<void> {
	if (ui.addPending || !songs.length) return;
	const local = api.isLocalPlaylist(target.id);
	if (!local && songs.some((s) => api.isLocalId(s.video_id))) {
		toast.error(t('selection.local_playlist'));
		return;
	}
	ui.addPending = true;
	const epoch = auth.epoch;
	try {
		const res = await addToOne(target, songs, false);
		if (epoch !== auth.epoch || res.aborted) {
			return;
		}
		const playlist = target.title;
		const { added, dupes, failure } = res;
		if (res.refused && failure !== null && !added.length && !dupes) {
			toast.error(failure);
		} else if (failure !== null) {
			toast.error(
				t('selection.playlist_partial', {
					added: added.length,
					playlist,
					duplicates: dupes,
					remaining: songs.length - added.length - dupes,
					error: failure
				})
			);
		} else if (!added.length) {
			toast(
				dupes > 1
					? t('toasts.already_in_all', { count: dupes, playlist })
					: t('toasts.already_in', { playlist })
			);
		} else if (dupes) {
			toast.success(t('toasts.added_to_playlist_dupes', { count: added.length, playlist, dupes }));
		} else {
			toast.success(
				added.length > 1
					? t('toasts.added_songs', { count: added.length, playlist })
					: t('toasts.added_one', { playlist })
			);
		}
	} catch (e) {
		toast.error(String(e));
	} finally {
		ui.addPending = false;
	}
}

export async function addSongsToPlaylists(
	targets: BrowseItem[],
	songs: SongItem[],
	mode: 'skip' | 'anyway'
): Promise<void> {
	if (ui.addPending || !targets.length || !songs.length) return;
	if (targets.length === 1 && mode === 'skip') {
		await addSongsToPlaylist(targets[0], songs);
		return;
	}
	ui.addPending = true;
	const epoch = auth.epoch;
	const results: { target: BrowseItem; added: number; dupes: number }[] = [];
	try {
		for (const target of targets) {
			if (epoch !== auth.epoch) {
				return;
			}
			const local = api.isLocalPlaylist(target.id);
			if (!local && songs.some((s) => api.isLocalId(s.video_id))) {
				toast.error(t('selection.local_playlist'));
				return;
			}
			const res = await addToOne(target, songs, mode === 'anyway');
			if (epoch !== auth.epoch || res.aborted) {
				return;
			}
			if (res.failure !== null) {
				const done = results.length;
				toast.error(t('selection.playlists_partial', { done, total: targets.length, error: res.failure }));
				return;
			}
			results.push({ target, added: res.added.length, dupes: res.dupes });
		}
		const touched = results.filter((r) => r.added > 0);
		const dupesTotal = results.reduce((n, r) => n + r.dupes, 0);
		if (touched.length === 0) {
			toast(targets.length === 1 ? t('toasts.already_in', { playlist: targets[0].title }) : t('toasts.already_in_selected'));
		} else if (touched.length === 1) {
			const { target, added, dupes } = touched[0];
			const playlist = target.title;
			toast.success(
				dupes
					? t('toasts.added_to_playlist_dupes', { count: added, playlist, dupes })
					: added > 1
						? t('toasts.added_songs', { count: added, playlist })
						: t('toasts.added_one', { playlist })
			);
		} else {
			toast.success(
				dupesTotal
					? t('toasts.added_to_playlists_dupes', { count: touched.length, dupes: dupesTotal })
					: t('toasts.added_to_playlists', { count: touched.length })
			);
		}
	} catch (e) {
		toast.error(String(e));
	} finally {
		ui.addPending = false;
	}
}

export function openAddManyToPlaylist(songs: SongItem[]) {
	if (ui.addPending) return;
	ui.addSongs = songs.length ? songs : null;
}

export const lastPlaylistAdd = $state({ playlistId: '', songs: [] as SongItem[], epoch: 0 });
export const lastPlaylistRemove = $state({ playlistId: '', setVideoId: '', epoch: 0 });

export function notePlaylistRemove(playlistId: string, setVideoId: string) {
	lastPlaylistRemove.playlistId = playlistId;
	lastPlaylistRemove.setVideoId = setVideoId;
	lastPlaylistRemove.epoch++;
}

export function notePlaylistAdd(playlistId: string, songs: SongItem[]) {
	lastPlaylistAdd.playlistId = playlistId;
	lastPlaylistAdd.songs = songs.map((s) => ({
		...s,
		set_video_id: undefined,
		added_by: undefined,
		added_by_avatars: undefined,
		autoplay: undefined,
		queued: undefined,
		queued_end: undefined,
		queued_from: undefined,
		queued_by: undefined
	}));
	lastPlaylistAdd.epoch++;
}

let started = false;
let onlineListenerRegistered = false;
if (typeof window !== 'undefined' && !onlineListenerRegistered) {
	onlineListenerRegistered = true;
	window.addEventListener('online', () => {
		if (playback.karaoke && hasKaraokeError()) void retryKaraoke();
	});
}

export function initApp(mini = false): () => void {
	if (started) return () => {};
	started = true;
	let receivedEffects = false;
	const subs = [
		api.onPlaybackParams((p) => {
			receivedEffects = true;
			Object.assign(playback, p);
		}),
		api.onNowPlaying((n) => {
			playback.now = n;
			if (!n) return;
			playback.rating =
				n.rating ??
				ratings[n.videoId] ??
				(savedIn.map[n.videoId]?.includes(api.LIKED_MUSIC_ID) ? 'like' : 'indifferent');
			playback.liked = playback.rating === 'like';
			syncKaraokeStatus();
			if (pl.touchPick(personal, n.videoId)) savePersonal();
			if (!mini && prefs.musicVideos && !prefs.nativeVideo && n.isVideo) videoUrlFor(n.videoId);
		}),

		api.onVideoReady((videoId) => (videoReady[videoId] = true)),
		api.onRating((videoId, rating) => {
			ratings[videoId] = rating;
			capOverrides(ratings);
			if (playback.now?.videoId === videoId) {
				playback.rating = rating;
				playback.liked = rating === 'like';
			}
		}),
		api.onQueueChanged((q) => {
			playback.queue = q;
			landRecent(q.sourceId);
		}),

		api.onQueueIndex((q) => {
			const items = playback.queue.items;
			if (q.current && items[q.currentIndex]) items[q.currentIndex] = q.current;
			playback.queue = {
				...playback.queue,
				items,
				currentIndex: q.currentIndex,
				shuffle: q.shuffle,
				repeat: q.repeat,
				sourceName: q.sourceName,
				sourceId: q.sourceId,
				prevTrack: q.prevTrack,
				autoplay: q.autoplay
			};
			landRecent(q.sourceId);
		}),
		api.onQueueAppended((q) => {
			const items = [...playback.queue.items, ...q.items];
			if (items.length !== q.len) {
				api.getQueue()
					.then((full) => (playback.queue = full))
					.catch(() => {});
				return;
			}
			playback.queue = {
				...playback.queue,
				items,
				currentIndex: q.currentIndex
			};
		}),
		api.onPosition((p) => {
			playback.position = p;
			playback.positionAt = performance.now();
		}),
		api.onDuration((d) => (playback.duration = d)),
		api.onPlaybackState((s) => (playback.paused = s === 'paused')),
		api.onVolume((v) => {
			if (volFrame !== null) return;
			if (v === 0 && playback.volume > 0) preMute = playback.volume;
			playback.volume = v;
		}),
		api.onKaraoke((enabled) => {
			playback.karaoke = enabled;
			if (!enabled) {
				for (const k in karaokeByTrack) delete karaokeByTrack[k];
				for (const k in karaokeStreaming) delete karaokeStreaming[k];
				karaokeQueue.slots = [];
				syncKaraokeStatus();
			}
		}),
		api.onKaraokeQueue((e) => {
			karaokeQueue.slots = e.slots;
		}),
		api.onKaraokeStreaming((e) => {
			if (e.on) karaokeStreaming[e.videoId] = true;
			else delete karaokeStreaming[e.videoId];
			if (playback.now?.videoId === e.videoId) syncKaraokeStatus();
		}),
		api.onKaraokeStatus((e) => {
			const code: api.KaraokeErrorCode | undefined = e.code === 'incomplete_download' ? 'incomplete_download' : e.code ? 'failed' : undefined;
			if (e.state === 'error' && !e.videoId) void refreshKaraokeAvailability();
			if (e.state === 'needs-model') {
				const m = e.model ?? karaokeSelection.model;
				if (karaokeModels[m]?.installed) {
					api.karaokeModelGet().then((sel) => {
						if (sel) karaokeSelection.model = sel;
					}).catch(() => {});
					api.karaokeModelStatus(m).then((st) => {
						if (st) karaokeModels[m].installed = st.installed;
					}).catch(() => {});
				} else {
					karaokeConsent.model = m;
					karaokeConsent.enableAfter = true;
					karaokeConsent.open = true;
				}
				if (!e.videoId) {
					karaokeStatus.state = e.state;
					karaokeStatus.progress = e.progress;
					karaokeStatus.code = code;
					return;
				}
			}
			if (e.videoId) {
				if (!karaokeByTrack[e.videoId]) {
					const keys = Object.keys(karaokeByTrack);
					if (keys.length >= 10) {
						delete karaokeByTrack[keys[0]];
						delete karaokeEtaStart[keys[0]];
					}
				}
				karaokeByTrack[e.videoId] = {
					state: e.state,
					progress: e.progress,
					code,
					etaSecs: e.state === 'preparing' ? karaokeEta(e.videoId, e.progress) : undefined
				};
				if (e.state !== 'preparing') delete karaokeEtaStart[e.videoId];
				if (playback.now?.videoId === e.videoId) {
					syncKaraokeStatus();
				}
			}
		}),
		api.onKaraokeModel((e) => {
			const m = e.model ?? karaokeConsent.model ?? karaokeSelection.model;
			const st = karaokeModels[m];
			if (!st) return;
			if (e.state === 'downloading') {
				st.downloading = true;
				st.downloaded = e.downloaded;
				st.total = e.total;
				st.error = undefined;
			} else if (e.state === 'ready') {
				st.installed = true;
				st.downloading = false;
				st.error = undefined;
				const enable = karaokeConsent.enableAfter;
				karaokeConsent.open = false;
				void (async () => {
					try {
						await api.karaokeModelSet(m);
						karaokeSelection.model = m;
						const status = await api.karaokeEngineStatus();
						applyKaraokeStatus(status);
						if (enable) {
							playback.karaoke = true;
							await api.setKaraoke(true);
						}
					} catch (err) {
						if (enable) {
							playback.karaoke = false;
						}
						toast.error(String(err));
					}
					karaokeConsent.enableAfter = false;
				})();
			} else if (e.state === 'error') {
				st.downloading = false;
				st.error = e.code;
			} else if (e.state === 'cancelled') {
				st.downloading = false;
				st.error = undefined;
				karaokeConsent.open = false;
				karaokeConsent.enableAfter = false;
				st.installed = false;
				st.downloaded = 0;
				st.downloading = false;
				st.error = undefined;
			}
		}),
		api.onPlaybackError((msg) => toast.error(msg)),
		api.onPlaybackNotice((msg) => toast(msg)),
		api.onCoverError((msg) => toast.error(msg)),
		api.onLocalChanged(forgetLocal),
		api.onAuthChanged((a) => {
			auth.account = a;
			resetLibraryForAccount();
			if (!mini) {
				loadLibrary(true);
				if (a.signedIn) loadLibraryExtras();
				loadSavedIndex();
			}
			if (!a.signedIn) {
				ui.channelPickerOpen = false;
				ui.channelPickerRequired = false;
				ui.channelIdentities = [];
			}
			clearCached();
			auth.epoch++;
		}),
		api.onAccountSelectionRequired(() => {}),
		api.onLoginError((msg) => toast.error(msg)),
		api.onLoginDone(() => {}),
		api.onLtState(applyLtState),
		api.onLtNotice((msg) => toast(msg)),
		api.onLinkState(applyLinkState),
		listen<{ kind: string; position_ms?: number; volume?: number; track?: { id: string; title: string; artist: string; thumbnail?: string | null; duration_ms?: number } }>(
			'lt-sync-playback',
			(ev) => {
				const p = ev.payload;
				if (!p) return;
				if (p.kind === 'change_track' && p.track?.id) {
					playSong({
						video_id: p.track.id,
						title: p.track.title,
						artists: p.track.artist,
						thumbnail: p.track.thumbnail ?? undefined,
						duration: undefined
					});
				} else if (p.kind === 'seek' && typeof p.position_ms === 'number') {
					void api.seek(Math.max(0, p.position_ms / 1000));
				} else if (p.kind === 'play' && playback.paused) {
					void api.togglePause();
				} else if (p.kind === 'pause' && !playback.paused) {
					void api.togglePause();
				}
			}
		),
		listen('link-host-lost', () => {
			if (!playback.paused) void api.togglePause();
		}),
		listen<{ action?: { kind?: string; position_ms?: number; volume?: number; track?: { id: string; title: string; artist: string; thumbnail?: string | null; duration_ms?: number } } }>(
			'link-remote',
			(ev) => {
				const a = ev.payload?.action;
				if (!a?.kind) return;
				if (a.kind === 'play' && playback.paused) void api.togglePause();
				else if (a.kind === 'pause' && !playback.paused) void api.togglePause();
				else if (a.kind === 'seek' && typeof a.position_ms === 'number') void api.seek(Math.max(0, a.position_ms / 1000));
				else if (a.kind === 'set_volume' && typeof a.volume === 'number') void api.setVolume(Math.round(Math.max(0, Math.min(1, a.volume)) * 100));
				else if (a.kind === 'play_track' && a.track?.id) {
					playSong({
						video_id: a.track.id,
						title: a.track.title,
						artists: a.track.artist,
						thumbnail: a.track.thumbnail ?? undefined,
						duration: undefined
					});
				}
			}
		)
	];
	const teardown = () => subs.forEach((u) => u.then((f) => f()));
	api.getQueue()
		.then((q) => (playback.queue = q))
		.catch(() => {});
	api.karaokeModelGet()
		.then((sel) => {
			if (sel) karaokeSelection.model = sel;
		})
		.catch(() => {});
	void refreshKaraokeModels();
	api.getPlayback()
		.then((s) => {
			if (!receivedEffects) {
				if (typeof s.speed === 'number' && Number.isFinite(s.speed) && s.speed > 0) {
					playback.speed = s.speed;
				}
				if (typeof s.semitones === 'number' && Number.isFinite(s.semitones)) {
					playback.semitones = s.semitones;
				}
				if (s.reverb !== undefined && s.reverb !== null) {
					playback.reverb = s.reverb;
				}
			}
			playback.volume = s.volume;
			if (playback.now) return;
			playback.now = s.now;
			playback.rating =
				s.now?.rating ??
				(s.now?.videoId
					? ratings[s.now.videoId] ??
						(savedIn.map[s.now.videoId]?.includes(api.LIKED_MUSIC_ID) ? 'like' : 'indifferent')
					: 'indifferent');
			playback.liked = playback.rating === 'like';
			playback.paused = s.paused;
			playback.position = s.position;
			playback.positionAt = performance.now();
			playback.duration = s.duration;
		})
		.catch(() => {});
	if (mini) return teardown;
	api.getSettings()
		.then((s) => {
			prefs.musicVideos = s.music_videos !== 'false';
			prefs.nativeVideo = s.native_video === 'true';
			prefs.ambient = s.ambient_light === 'true';
			prefs.discordRpc = s.discord_rpc === 'true';
			prefs.autoplay = s.autoplay !== 'false';
			if (s.locale !== currentLocale.id) {
				pushLocaleToRust(currentLocale.id).then(refreshLanguage);
			}
		})
		.catch(() => {});
	api.getAccount()
		.then((a) => {
			auth.account = a;
			if (a.signedIn && a.selectionRequired) {
				openChannelPicker(true);
				return;
			}
			loadLibrary();
			if (a.signedIn) loadLibraryExtras();
			loadSavedIndex();
		})
		.catch(() => {});

	scanLocal();
	api.ltGetState().then(applyLtState).catch(() => {});
	api.linkState().then(applyLinkState).catch(() => {});
	return teardown;
}
