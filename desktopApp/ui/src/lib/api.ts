import { invoke } from '$lib/ipc';
import { listen, type UnlistenFn } from '$lib/ipc';
import { t } from './i18n.svelte';

export type Rating = 'like' | 'dislike' | 'indifferent';

export interface ArtistRun {
	text: string;
	id?: string;
}

export interface SongItem {
	video_id: string;
	title: string;
	artists: string;
	artist_id?: string;
	artist_runs?: ArtistRun[];
	album?: string;
	album_id?: string;
	duration?: string;
	play_count?: string;
	thumbnail?: string;
	set_video_id?: string;
	added_by?: string;
	added_by_avatars?: string[];
	added_at?: number;
	rating?: Rating;
	library?: { in_library: boolean; add_token?: string; remove_token?: string };
	queued_by?: string;
	queued?: boolean;
	queued_end?: boolean;
	queued_from?: string;
	autoplay?: boolean;
	explicit?: boolean;
	is_video?: boolean;
	counterpart?: string;
	is_upload?: boolean;
}

export interface NowPlaying {
	videoId: string;
	title: string;
	artists: string;
	artistId?: string;
	artistRuns?: ArtistRun[];
	thumbnail?: string;
	duration?: string;
	album?: string | null;
	streamClient: string;
	codec?: string | null;
	rating?: Rating | null;
	isVideo?: boolean;
	isEpisode?: boolean;
	live?: boolean;
}

export type RepeatMode = 'off' | 'all' | 'one';

export interface QueueState {
	items: SongItem[];
	currentIndex: number;
	shuffle?: boolean;
	repeat?: RepeatMode;
	sourceName?: string | null;
	sourceId?: string | null;
	prevTrack?: string | null;
	autoplay?: boolean | null;
}

export interface Account {
	signedIn: boolean;
	name?: string | null;
	handle?: string | null;
	email?: string | null;
	thumbnail?: string | null;
	channelId?: string | null;
	canSwitch?: boolean;
	selectionRequired?: boolean;
}

export interface AccountIdentity {
	selectionKey: string;
	name: string;
	handle?: string | null;
	email?: string | null;
	thumbnail?: string | null;
	channelId?: string | null;
	selected: boolean;
}

export interface BrowseItem {
	kind: 'song' | 'playlist' | 'album' | 'artist';
	id: string;
	title: string;
	subtitle?: string;
	thumbnail?: string;
	duration?: string;
	albumId?: string;
	artistRuns?: ArtistRun[];
	playCount?: string;
	explicit?: boolean;
	isUpload?: boolean;
	live?: boolean;
}

export interface HomeSection {
	title: string;
	kind?: string;
	items: BrowseItem[];
	moreBrowseId?: string;
	moreParams?: string;
}

export interface HomeChip {
	title: string;
	params: string;
}
export interface HomePage {
	chips: HomeChip[];
	sections: HomeSection[];
	continuation?: string;
}

export const ON_REPEAT_ID = 'CHORUS_ON_REPEAT';
export const LIKED_MUSIC_ID = 'VLLM';

export const LIBRARY_SONGS_ID = 'FEmusic_liked_videos';

export const LIBRARY_UPLOADS_ID = 'FEmusic_library_privately_owned_tracks';

export const LOCAL_SONG_PREFIX = 'LOCAL:';
export const LOCAL_ALBUM_PREFIX = 'LOCALALBUM:';
export const LOCAL_ARTIST_PREFIX = 'LOCALARTIST:';
export const LOCAL_PLAYLIST_PREFIX = 'LOCALPLAYLIST:';
export const isLocalPlaylist = (id: string | undefined | null): boolean =>
	!!id && id.startsWith(LOCAL_PLAYLIST_PREFIX);

export const isLocalId = (id: string | undefined | null): boolean =>
	!!id &&
	(id.startsWith(LOCAL_SONG_PREFIX) ||
		id.startsWith(LOCAL_ALBUM_PREFIX) ||
		id.startsWith(LOCAL_ARTIST_PREFIX) ||
		id.startsWith(LOCAL_PLAYLIST_PREFIX));

export interface LocalLibrary {
	folders: string[];
	albums: BrowseItem[];
	artists: BrowseItem[];
	songs: SongItem[];
	removed: string[];
}

export type ServerSort = 'default' | 'newest' | 'oldest' | 'title' | 'artist' | 'album' | 'top';

export interface SortMenu {
	selected?: ServerSort;
	editable: boolean;
}

export interface HistoryGroup {
	title: string;
	items: SongItem[];
}

export interface PlaylistPage {
	title?: string;
	subtitle?: string;
	thumbnail?: string;
	description?: string;
	privacy?: string;
	cover?: string;
	items: SongItem[];
	continuation?: string;
	owned: boolean;
	collaborative: boolean;
	sortMenu?: SortMenu;
	suggestions?: string;
}
export interface PlaylistContinuation {
	items: SongItem[];
	continuation?: string;
}
export interface PlaylistSuggestions {
	items: SongItem[];
	refresh?: string;
}

export interface ArtistCarousel {
	title: string;
	items: BrowseItem[];
	moreBrowseId?: string;
	moreParams?: string;
}
export interface SearchResults {
	top: BrowseItem[];
	songs: BrowseItem[];
	albums: BrowseItem[];
	artists: BrowseItem[];
	playlists: BrowseItem[];
}

export interface SearchSuggestions {
	queries: { text: string;
	history: boolean }[];
	items: BrowseItem[];
}

export interface AlbumPage {
	title?: string;
	artist?: string;
	artistId?: string;
	artistRuns?: ArtistRun[];
	artistThumbnail?: string;
	subtitle?: string;
	secondSubtitle?: string;
	description?: string;
	thumbnail?: string;
	items: SongItem[];
	continuation?: string;
	explicit?: boolean;
	playlistId?: string;
	inLibrary: boolean;
	sections?: ArtistCarousel[];
}

export interface ArtistPage {
	name?: string;
	thumbnail?: string;
	avatar?: string;
	description?: string;
	subscribers?: string;
	monthlyListeners?: string;
	channelId: string;
	subscribed: boolean;
	topSongs: SongItem[];
	topSongsId?: string;
	sections: ArtistCarousel[];
}

export const search = (query: string, recordHistory = false) =>
	invoke<SongItem[]>('search', { query, recordHistory });
export const searchVideos = (query: string) => invoke<SongItem[]>('search_videos', { query });
export const song = (videoId: string) => invoke<SongItem>('song', { videoId });
export const searchAll = (query: string, recordHistory = false) =>
	invoke<SearchResults>('search_all', { query, recordHistory });
export const searchSuggestions = (query: string) =>
	invoke<SearchSuggestions>('search_suggestions', { query });
export const searchCards = (query: string, category: 'albums' | 'artists' | 'playlists') =>
	invoke<BrowseItem[]>('search_cards', { query, category });
export const play = (item: SongItem) => invoke<void>('play', { item });
export const playIndex = (index: number, start?: number) =>
	invoke<void>('play_index', { index, start });
export const switchVersion = () => invoke<void>('switch_version');
export const removeFromQueue = (index: number) => invoke<void>('remove_from_queue', { index });
export const moveInQueue = (from: number, to: number) =>
	invoke<void>('move_in_queue', { from, to });
export const playNext = (items: SongItem[], from?: string) =>
	invoke<void>('play_next', { items, from });
export const addToQueue = (items: SongItem[], from?: string, continuation?: string) =>
	invoke<void>('add_to_queue', { items, from, continuation });
export const clearQueued = () => invoke<void>('clear_queued');
export const nextTrack = () => invoke<void>('next_track');
export const prevTrack = () => invoke<void>('prev_track');
export const backToPrevious = () => invoke<void>('back_to_previous');
export const toggleShuffle = () => invoke<void>('toggle_shuffle');
export const setRepeat = (mode: RepeatMode) => invoke<void>('set_repeat', { mode });
export const togglePause = () => invoke<void>('toggle_pause');
export const seek = (position: number) => invoke<void>('seek', { position });
export const setVolume = (volume: number) => invoke<void>('set_volume', { volume });
export const setKaraoke = (enabled: boolean) => invoke<void>('set_karaoke', { enabled });
export const VC_REDIST_URL = 'https://aka.ms/vc14/vc_redist.x64.exe';
export const DISCORD_URL = 'https://discord.gg/jWWydPV3FF';
export type KaraokeDevice = 'auto' | 'cpu' | 'gpu';
export type KaraokeModelId = 'light' | 'balanced' | 'best';

export interface ModelStatus {
	installed: boolean;
	downloading: boolean;
	sizeBytes: number;
	path?: string;
	model?: KaraokeModelId;
}
export type KaraokeUnavailableReason =
	| 'not_installed'
	| 'corrupt'
	| 'vc_runtime'
	| 'load_failed'
	| 'proxy'
	| 'stopped';
export type KaraokeErrorCode = 'incomplete_download' | 'failed';
export interface KaraokeEngineStatus {
	enabled: boolean;
	modelInstalled: boolean;
	cacheBytes: number;
	availability: 'ready' | 'needs-model' | 'unavailable';
	reason?: KaraokeUnavailableReason;
	processor?: 'gpu' | 'cpu';
	device: KaraokeDevice;
	gpuSupported: boolean;
	autoSupported: boolean;
	model?: KaraokeModelId;
}
export interface KaraokeStatusEvent {
	videoId: string;
	state: 'off' | 'needs-model' | 'preparing' | 'ready' | 'error' | 'too-long';
	progress?: number;
	code?: KaraokeErrorCode;
	message?: string;
	model?: KaraokeModelId;
}
export interface KaraokeQueueSlot {
	videoId: string;
	state: 'ready' | 'preparing' | 'queued' | 'error';
	progress?: number;
}
export interface KaraokeQueueEvent {
	slots: KaraokeQueueSlot[];
}
export type KaraokeModelErrorCode = 'network' | 'verify' | 'disk' | 'failed';

export type KaraokeModelEvent =
	| { model: KaraokeModelId; state: 'downloading'; downloaded: number; total: number }
	| { model: KaraokeModelId; state: 'ready' }
	| { model: KaraokeModelId; state: 'cancelled' }
	| { model: KaraokeModelId; state: 'error'; code: KaraokeModelErrorCode }
	| { model: KaraokeModelId; state: 'deleted' };

export const karaokeModelStatus = (model?: KaraokeModelId) => invoke<ModelStatus>('karaoke_model_status', model ? { model } : {});
export const karaokeModelDownload = (model: KaraokeModelId) => invoke<void>('karaoke_model_download', { model });
export const karaokeModelCancel = () => invoke<void>('karaoke_model_cancel');
export const karaokeModelDelete = (model: KaraokeModelId) => invoke<void>('karaoke_model_delete', { model });
export const karaokeModelGet = () => invoke<KaraokeModelId>('karaoke_model_get');
export const karaokeModelSet = (model: KaraokeModelId) => invoke<KaraokeModelId>('karaoke_model_set', { model });
export const karaokeDeviceGet = () => invoke<KaraokeDevice>('karaoke_device_get');
export const karaokeDeviceSet = (device: KaraokeDevice) => invoke<KaraokeDevice>('karaoke_device_set', { device });
export const karaokeEngineStatus = () => invoke<KaraokeEngineStatus>('karaoke_engine_status');
export const karaokeClearCache = () => invoke<void>('karaoke_clear_cache');
export const karaokeCacheLimitMb = () => invoke<number>('karaoke_cache_limit_mb');
export const karaokeSetCacheLimitMb = (mb: number) => invoke<number>('karaoke_set_cache_limit_mb', { mb });
export const karaokeRetryFailed = (): Promise<void> => invoke<void>('karaoke_retry_failed');
export interface Reverb {
	enabled: boolean;
	preset: number;
	dry: number;
	wet: number;
	decay: number;
	preDelay: number;
	damping: number;
	reflections: number;
}
export { DEFAULT_REVERB } from './effect-presets';
export const setPlaybackParams = (speed: number, semitones: number, reverb: Reverb) =>
	invoke<void>('set_playback_params', { speed, semitones, reverb });
export const onPlaybackParams = (cb: (p: { speed: number; semitones: number; reverb: Reverb }) => void) =>
	listen<{ speed: number; semitones: number; reverb: Reverb }>('playback-params', (e) => cb(e.payload));
export const getQueue = () => invoke<QueueState>('get_queue');
export const videoStream = (videoId: string, maxHeight: number) =>
	invoke<string | null>('video_stream', { videoId, maxHeight });
export const forgetVideoStream = (videoId: string) =>
	invoke<void>('forget_video_stream', { videoId });
export const nativeVideoRect = (rect: [number, number, number, number] | null) =>
	invoke<boolean>('native_video_rect', { rect, dpr: devicePixelRatio, vw: innerWidth });
export const ambientFrame = (after: number) =>
	invoke<ArrayBuffer | number[]>('ambient_frame', { after });

export interface PlaybackSnapshot {
	speed: number;
	semitones: number;
	reverb: Reverb;
	now: NowPlaying | null;
	paused: boolean;
	position: number;
	duration: number;
	volume: number;
}
export const getPlayback = () => invoke<PlaybackSnapshot>('get_playback');
export const setWebviewOpaque = (opaque: boolean) =>
	invoke<void>('set_webview_opaque', { opaque });

export const getSettings = () => invoke<Record<string, string>>('get_settings');
export const setSetting = (key: string, value: string) =>
	invoke<void>('set_setting', { key, value });

export const getStreamClients = () => invoke<string[]>('get_stream_clients');

export const clearCaches = () => invoke<void>('clear_caches');

export type StorageUsage = Record<'library' | 'audio' | 'karaoke' | 'models' | 'web' | 'other', number>;
export const storageUsage = () => invoke<StorageUsage>('storage_usage');
export const setAppIcon = (path: string | null) => invoke<void>('set_app_icon', { path });
export const appIconPath = () => invoke<string | null>('app_icon_path');
export const allowFontFile = (path: string) => invoke<void>('allow_font_file', { path });

export interface HotkeysConfig {
	enabled: boolean;
	bindings: Record<string, string>;
}

export interface HotkeyRegisterResult {
	success: boolean;
	config: HotkeysConfig;
	errors: Record<string, string>;
}

export const getGlobalHotkeys = () => invoke<HotkeysConfig>('get_global_hotkeys');
export const globalHotkeysOnWayland = () => invoke<boolean>('global_hotkeys_on_wayland');
export const setGlobalHotkeys = (config: HotkeysConfig) =>
	invoke<HotkeyRegisterResult>('set_global_hotkeys', { config });
export const resetGlobalHotkeys = () => invoke<HotkeyRegisterResult>('reset_global_hotkeys');

export interface ReleaseNote {
	version: string;
	date: string;
	body: string;
}
export const releaseNotes = () => invoke<ReleaseNote[]>('release_notes');
export const canSelfUpdate = () => invoke<boolean>('can_self_update');
export const checkBetaUpdate = () =>
	invoke<ConstructorParameters<typeof import('$lib/ipc').Update>[0] | null>(
		'check_beta_update'
	);

export const openExternal = (url: string) => invoke<void>('open_external', { url });
export const quitApp = () => invoke<void>('quit_app');
export const diagnostics = () => invoke<string>('diagnostics');
export const diagnosticsSummary = () => invoke<string>('diagnostics_summary');
export const saveDiagnostics = (path: string) => invoke<void>('save_diagnostics', { path });

export const getAccount = () => invoke<Account>('get_account');

export const openMini = () => invoke<void>('open_mini');
export const closeMini = () => invoke<void>('close_mini');
export const setMiniCompact = (compact: boolean) => invoke<void>('set_mini_compact', { compact });
export const getHome = (params?: string) => invoke<HomePage>('get_home', { params });
export const getLiveNow = () => invoke<BrowseItem[]>('get_live_now');
export const getHomeMore = (token: string) => invoke<HomePage>('get_home_more', { token });

export interface CommentAuthor {
	name: string;
	channel_id?: string;
	avatar?: string;
	verified: boolean;
	is_creator: boolean;
	is_artist: boolean;
}

export interface Comment {
	id: string;
	text: string;
	author: CommentAuthor;
	published?: string;
	like_count?: string;
	like_count_notliked?: string;
	like_count_liked?: string;
	vote?: CommentVote;
	actions: CommentAction[];
	reply_count?: string;
	hearted: boolean;
	pinned: boolean;
	own: boolean;
	edit_text?: string;
	writes: CommentWrite[];
	reply_placeholder?: string;
}

export type CommentWrite = 'reply' | 'edit' | 'delete';

export type CommentVote = 'neutral' | 'liked' | 'disliked';
export type CommentAction = 'like' | 'unlike' | 'dislike' | 'undislike';

export interface CommentThread {
	comment: Comment;
	replies_token?: string;
	replies: Comment[];
}

export interface CommentSort {
	key: 'top' | 'newest';
	selected: boolean;
	token: string;
}

export interface CommentsHeader {
	count_text?: string;
	sorts: CommentSort[];
	composer?: { placeholder?: string };
}

export type CommentsState = 'ok' | 'empty' | 'disabled';

export interface CommentsPage {
	header?: CommentsHeader;
	threads: CommentThread[];
	continuation?: string;
	state: CommentsState;
}

export interface CommentReplies {
	replies: Comment[];
	continuation?: string;
}

export interface CommentActionOutcome {
	vote: CommentVote;
	actions: CommentAction[];
}

const COMMENTS_ERROR_KINDS = ['account_changed', 'busy', 'rejected', 'gone', 'uncertain', 'failed'] as const;
export type CommentsErrorKind = (typeof COMMENTS_ERROR_KINDS)[number];

export const commentsErrorKind = (e: unknown): CommentsErrorKind =>
	typeof e === 'string' && (COMMENTS_ERROR_KINDS as readonly string[]).includes(e)
		? (e as CommentsErrorKind)
		: 'failed';

export const getComments = (videoId: string) => invoke<CommentsPage>('get_comments', { videoId });
export const getCommentsMore = (token: string) =>
	invoke<CommentsPage>('get_comments_more', { token });
export const getCommentReplies = (token: string) =>
	invoke<CommentReplies>('get_comment_replies', { token });
export const commentAction = (commentId: string, action: CommentAction) =>
	invoke<CommentActionOutcome>('comment_action', { commentId, action });
export const commentCreate = (videoId: string, text: string) =>
	invoke<CommentThread | null>('comment_create', { videoId, text });
export const commentReply = (commentId: string, text: string) =>
	invoke<Comment | null>('comment_reply', { commentId, text });
export const commentEdit = (commentId: string, text: string) =>
	invoke<void>('comment_edit', { commentId, text });
export const commentDelete = (commentId: string) => invoke<void>('comment_delete', { commentId });
const relabelOnRepeat = (item: BrowseItem): BrowseItem =>
	item.id !== ON_REPEAT_ID
		? item
		: {
				...item,
				title: t('library.on_repeat'),
				subtitle: Number.isNaN(parseInt(item.subtitle ?? '', 10))
					? item.subtitle
					: t('library.songs_count', { count: parseInt(item.subtitle!, 10) })
			};

const relabelLocal = (item: BrowseItem): BrowseItem => {
	if (!isLocalPlaylist(item.id)) return relabelOnRepeat(item);
	const count = parseInt(item.subtitle ?? '', 10);
	if (Number.isNaN(count)) return item;
	return {
		...item,
		subtitle:
			count === 1
				? t('library.local_playlist_subtitle_one')
				: t('library.local_playlist_subtitle', { count })
	};
};

export const getLibrary = () =>
	invoke<BrowseItem[]>('get_library').then((items) => items.map(relabelLocal));
export const getLocalPlaylists = () =>
	invoke<BrowseItem[]>('local_playlists').then((items) => items.map(relabelLocal));
export const getLibraryAlbums = () => invoke<BrowseItem[]>('get_library_albums');
export const getLibraryArtists = () => invoke<BrowseItem[]>('get_library_artists');
export const getLibrarySubscriptions = () => invoke<BrowseItem[]>('get_library_subscriptions');
export const getUploadAlbums = () => invoke<BrowseItem[]>('get_upload_albums');
export const getHistory = () => invoke<HistoryGroup[]>('get_history');
export const getPlaylist = (id: string, sort?: ServerSort, desc?: boolean) =>
	invoke<PlaylistPage>('get_playlist', { id, sort, desc }).then((page) =>
		id !== ON_REPEAT_ID
			? page
			: {
					...page,
					title: t('library.on_repeat'),
					subtitle: t('library.on_repeat_subtitle', { count: page.items.length })
				}
	);

export const setPlaylistSort = (playlistId: string, sort: ServerSort) =>
	invoke<void>('set_playlist_sort', { playlistId, sort });
export const getPlaylistMore = (token: string, total?: number) =>
	invoke<PlaylistContinuation>('get_playlist_more', { token, total });
export const getPlaylistSuggestions = (playlistId: string, token?: string) =>
	invoke<PlaylistSuggestions>('get_playlist_suggestions', { playlistId, token });
export const playlistIndex = () => invoke<Record<string, string[]>>('playlist_index');
export const syncPlaylistIndex = () => invoke<Record<string, string[]>>('sync_playlist_index');
export const readonlyPlaylists = () => invoke<string[]>('readonly_playlists');
export const getPlayCounts = () => invoke<Record<string, number>>('play_counts');
export interface TopSong {
	song: SongItem;
	plays: number;
	secs: number;
}
export interface TopArtist {
	name: string;
	id: string | null;
	thumbnail: string | null;
	plays: number;
	secs: number;
}
export interface TopAlbum {
	id: string;
	title: string;
	artist: string;
	thumbnail: string | null;
	plays: number;
	secs: number;
}

export interface ListeningStats {
	secs: number;
	prevSecs: number | null;
	plays: number;
	songs: number;
	newSongs: number;
	artists: number;
	days: [string, number][];
	hours: number[];
	topSongs: TopSong[];
	topArtists: TopArtist[];
	topAlbums: TopAlbum[];
	firstAt: number | null;
	streak: number;
	bestStreak: number;
}

export const listeningStats = (since: number) =>
	invoke<ListeningStats>('listening_stats', { since });
export const topArtists = (limit: number) => invoke<TopArtist[]>('top_artists', { limit });
export const clearListeningHistory = () => invoke<void>('clear_listening_history');
export const playPlaylist = (
	items: SongItem[],
	start: number | null,
	sourceId?: string,
	sourceName?: string,
	shuffle?: boolean,
	continuation?: string
) => invoke<void>('play_playlist', { items, start, sourceId, sourceName, shuffle, continuation });

export const startRadio = (
	kind: 'song' | 'artist' | 'album' | 'playlist',
	id: string,
	name?: string,
	start?: number
) => invoke<void>('start_radio', { kind, id, name, start });
export const getAlbum = (id: string) => invoke<AlbumPage>('get_album', { id });
export const getArtist = (id: string) => invoke<ArtistPage>('get_artist', { id });
export const getArtistAppearsOn = (id: string, songsId: string) =>
	invoke<BrowseItem[]>('get_artist_appears_on', { id, songsId });
export interface Mood {
	title: string;
	params: string;
	color: string;
}
export interface MoodSection {
	title: string;
	items: Mood[];
}
export const MOODS_CATEGORY_ID = 'FEmusic_moods_and_genres_category';
export const getMoods = () => invoke<MoodSection[]>('get_moods');
export const getMoodArt = (params: string[]) =>
	invoke<Record<string, string>>('get_mood_art', { params });
export const getBrowseGrid = (id: string, params?: string) =>
	invoke<BrowseItem[]>('get_browse_grid', { id, params });
export const getLocalLibrary = () => invoke<LocalLibrary>('get_local_library');
export const addLocalFolder = (path: string) => invoke<LocalLibrary>('add_local_folder', { path });
export const removeLocalFolder = (path: string) =>
	invoke<LocalLibrary>('remove_local_folder', { path });

export interface BlockedArtist {
	id?: string;
	name: string;
}
export const getBlockedArtists = () => invoke<BlockedArtist[]>('get_blocked_artists');
export const blockArtist = (id: string | undefined, name: string) =>
	invoke<BlockedArtist[]>('block_artist', { id, name });
export const unblockArtist = (key: string) => invoke<BlockedArtist[]>('unblock_artist', { key });
export const like = (videoId: string, liked: boolean, song?: SongItem) =>
	invoke<void>('like', { videoId, liked, song });
export const rate = (videoId: string, rating: Rating, song?: SongItem) =>
	invoke<void>('rate', { videoId, rating, song });
export const PLAYLIST_NOT_EDITABLE = 'not_editable';
export const addToPlaylist = (playlistId: string, videoId: string, allowDuplicates = false) =>
	invoke<boolean>('add_to_playlist', { playlistId, videoId, allowDuplicates });
export const removeFromPlaylist = (playlistId: string, videoId: string, setVideoId: string) =>
	invoke<void>('remove_from_playlist', { playlistId, videoId, setVideoId });
export const removeManyFromPlaylist = (playlistId: string, tracks: [string, string][]) =>
	invoke<void>('remove_many_from_playlist', { playlistId, tracks });
export const moveInPlaylist = (playlistId: string, setVideoId: string, beforeSetVideoId: string | null) =>
	invoke<void>('move_in_playlist', { playlistId, setVideoId, beforeSetVideoId });
export const createPlaylist = (title: string, local = false) =>
	invoke<string>('create_playlist', { title, local });
export const addToLocalPlaylist = (playlistId: string, items: SongItem[]) =>
	invoke<boolean[]>('add_to_local_playlist', { playlistId, items });
export const editPlaylistDetails = (
	playlistId: string,
	changes: { name?: string; description?: string; public?: boolean }
) => invoke<void>('edit_playlist_details', { playlistId, ...changes });

export const setPlaylistCover = (playlistId: string, path: string | null) =>
	invoke<{ cover?: string; thumbnail?: string }>('set_playlist_cover', { playlistId, path });
export const deletePlaylist = (playlistId: string) =>
	invoke<void>('delete_playlist', { playlistId });
export const subscribe = (channelId: string, subscribed: boolean) =>
	invoke<void>('subscribe', { channelId, subscribed });
export const setSongSaved = (token: string) => invoke<void>('set_song_saved', { token });
export const setAlbumSaved = (playlistId: string, saved: boolean) =>
	invoke<void>('set_album_saved', { playlistId, saved });

export type ImportTier = 'pending' | 'matched' | 'check' | 'missing';
export type ImportPhase = 'matching' | 'review' | 'creating' | 'done' | 'failed' | 'cancelled';
export type ImportListKind = 'playlist' | 'album' | 'liked';

export interface ImportListPreview {
	kind: ImportListKind;
	name: string;
	owner?: string | null;
	cover?: string | null;
	count: number;
	skipped: number;
	truncated: boolean;
}
export interface ImportPreview {
	lists: ImportListPreview[];
}
export interface ImportResult {
	kind: ImportListKind;
	name: string;
	id: string;
	local: boolean;
	added: number;
	missing: number;
	removed: number;
}
export interface ImportSnapshot {
	gen: number;
	phase: ImportPhase;
	total: number;
	done: number;
	matched: number;
	check: number;
	missing: number;
	lists: {
		kind: ImportListKind;
		name: string;
		count: number;
		cover?: string | null;
		linked: boolean;
	}[];
	recent: { title: string; artists: string; tier: ImportTier; thumbnail?: string | null }[];
	step: [number, number];
	waitingUntil?: number | null;
	message?: string | null;
	results: ImportResult[];
	update?: string | null;
	auto: boolean;
}
export interface ImportRow {
	key: string;
	title: string;
	artists: string;
	album?: string | null;
	durationMs?: number | null;
	tier: ImportTier;
	pick?: SongItem | null;
	/** Empty for matched rows. */
	candidates: SongItem[];
}
export type ImportResolved =
	| { kind: 'song'; song: SongItem }
	| { kind: 'album'; id: string }
	| { kind: 'artist'; id: string }
	| { kind: 'playlist' };

export const importReadLink = (link: string) => invoke<ImportPreview>('import_read', { link });
export const importReadPath = (path: string) => invoke<ImportPreview>('import_read', { path });
export const importReadFile = async (file: File) =>
	invoke<ImportPreview>('import_read_file', {
		name: file.name,
		bytes: Array.from(new Uint8Array(await file.arrayBuffer()))
	});

export const importStart = (lists: number[]) => invoke<ImportSnapshot>('import_start', { lists });
export const importStatus = () => invoke<ImportSnapshot | null>('import_status');
export const importRows = (tier: ImportTier) => invoke<ImportRow[]>('import_rows', { tier });
export const importPick = (key: string, song: SongItem | null) =>
	invoke<ImportSnapshot>('import_pick', { key, song });
export const importCreate = (options: {
	names?: Record<number, string>;
	local?: boolean;
	auto?: boolean;
}) => invoke<void>('import_create', { options });

export const importCancel = () => invoke<void>('import_cancel');
export const importSource = (playlistId: string) =>
	invoke<{ url: string; auto: boolean } | null>('import_source', { playlistId });
export const importSetAuto = (playlistId: string, on: boolean) =>
	invoke<void>('import_set_auto', { playlistId, on });
export const importUpdate = (playlistId: string) =>
	invoke<ImportSnapshot>('import_update', { playlistId });
export const importResolve = (link: string) => invoke<ImportResolved>('import_resolve', { link });
export const onNowPlaying = (cb: (n: NowPlaying) => void): Promise<UnlistenFn> =>
	listen<NowPlaying>('now-playing', (e) => cb(e.payload));

export const onRating = (cb: (videoId: string, rating: Rating) => void): Promise<UnlistenFn> =>
	listen<{ videoId: string; rating: Rating }>('rating', (e) =>
		cb(e.payload.videoId, e.payload.rating)
	);

export const onVideoReady = (cb: (videoId: string) => void): Promise<UnlistenFn> =>
	listen<string>('video-ready', (e) => cb(e.payload));
export const onQueueChanged = (cb: (q: QueueState) => void): Promise<UnlistenFn> =>
	listen<QueueState>('queue-changed', (e) => cb(e.payload));

export interface QueueIndex {
	currentIndex: number;
	shuffle?: boolean;
	repeat?: RepeatMode;
	sourceName?: string | null;
	sourceId?: string | null;
	prevTrack?: string | null;
	current: SongItem | null;
	autoplay?: boolean | null;
}

export const onQueueIndex = (cb: (q: QueueIndex) => void): Promise<UnlistenFn> =>
	listen<QueueIndex>('queue-index', (e) => cb(e.payload));

export interface QueueAppended {
	items: SongItem[];
	len: number;
	currentIndex: number;
}

export const onQueueAppended = (cb: (q: QueueAppended) => void): Promise<UnlistenFn> =>
	listen<QueueAppended>('queue-appended', (e) => cb(e.payload));
export const onUiVisible = (cb: (v: boolean) => void): Promise<UnlistenFn> =>
	listen<boolean>('ui-visible', (e) => cb(e.payload));
export const takeLaunchArgs = () => invoke<string[]>('take_launch_args');
export const onOpenLink = (cb: (args: string[]) => void): Promise<UnlistenFn> =>
	listen<string[]>('open-link', (e) => cb(e.payload));
export const onPosition = (cb: (p: number) => void): Promise<UnlistenFn> =>
	listen<{ position: number }>('position', (e) => cb(e.payload.position));
export const onDuration = (cb: (d: number) => void): Promise<UnlistenFn> =>
	listen<{ duration: number }>('duration', (e) => cb(e.payload.duration));
export const onVolume = (cb: (v: number) => void): Promise<UnlistenFn> =>
	listen<number>('volume', (e) => cb(e.payload));
export const onKaraoke = (cb: (v: boolean) => void): Promise<UnlistenFn> =>
	listen<boolean>('karaoke', (e) => cb(e.payload));
export const onKaraokeStatus = (cb: (s: KaraokeStatusEvent) => void): Promise<UnlistenFn> =>
	listen<KaraokeStatusEvent>('karaoke-status', (e) => cb(e.payload));
export const onKaraokeQueue = (cb: (e: KaraokeQueueEvent) => void): Promise<UnlistenFn> =>
	listen<KaraokeQueueEvent>('karaoke-queue', (e) => cb(e.payload));
export const onKaraokeStreaming = (
	cb: (e: { videoId: string; on: boolean }) => void
): Promise<UnlistenFn> =>
	listen<{ videoId: string; on: boolean }>('karaoke-streaming', (e) => cb(e.payload));
export const onKaraokeModel = (cb: (m: KaraokeModelEvent) => void): Promise<UnlistenFn> =>
	listen<KaraokeModelEvent>('karaoke-model', (e) => cb(e.payload));
export const onPlaybackState = (cb: (s: 'playing' | 'paused') => void): Promise<UnlistenFn> =>
	listen<'playing' | 'paused'>('playback-state', (e) => cb(e.payload));
export const onPlaybackError = (cb: (msg: string) => void): Promise<UnlistenFn> =>
	listen<{ message: string }>('playback-error', (e) => cb(e.payload.message));
export const onPlaybackNotice = (cb: (msg: string) => void): Promise<UnlistenFn> =>
	listen<{ message: string }>('playback-notice', (e) => cb(e.payload.message));
export const onCoverError = (cb: (msg: string) => void): Promise<UnlistenFn> =>
	listen<{ message: string }>('cover-error', (e) => cb(e.payload.message));
export const onImportProgress = (cb: (s: ImportSnapshot) => void): Promise<UnlistenFn> =>
	listen<ImportSnapshot>('import-progress', (e) => cb(e.payload));
export const onAuthChanged = (cb: (a: Account) => void): Promise<UnlistenFn> =>
	listen<Account>('auth-changed', (e) => cb(e.payload));
export const onAccountSelectionRequired = (cb: () => void): Promise<UnlistenFn> =>
	listen('account-selection-required', () => cb());
export const onLocalChanged = (cb: (removed: string[]) => void): Promise<UnlistenFn> =>
	listen<{ removed: string[] }>('local-changed', (e) => cb(e.payload.removed));
export const onLoginError = (cb: (msg: string) => void): Promise<UnlistenFn> =>
	listen<string>('login-error', (e) => cb(e.payload));
export const onLoginDone = (cb: () => void): Promise<UnlistenFn> =>
	listen('login-done', () => cb());

export interface LyricWord {
	text: string;
	start_ms: number;
	end_ms: number;
	bg?: boolean;
}
export interface LyricLine {
	time_ms?: number;
	end_time_ms?: number;
	text: string;
	words?: LyricWord[];
	translation?: string;
	romanized?: string;
	romanized_words?: LyricWord[];
	agent?: string;
}
export interface Lyrics {
	source: string;
	provider: string;
	synced: boolean;
	instrumental: boolean;
	lines: LyricLine[];
	pinned: boolean;
	offset_ms: number;
	revision?: number;
	authors?: string[];
	via?: string;
}

export type LyricsTrack = {
	videoId: string;
	title: string;
	artists: string;
	album?: string;
	duration?: number;
	searched?: boolean;
};

export const getLyrics = (args: LyricsTrack & { source?: string }) =>
	invoke<Lyrics | null>('get_lyrics', args);
export const chooseLyricsSource = (args: LyricsTrack & { source: string | null }) =>
	invoke<Lyrics | null>('choose_lyrics_source', args);
export const setLyricsOffset = (videoId: string, offsetMs: number) =>
	invoke<void>('set_lyrics_offset', { videoId, offsetMs });
export interface LyricsEditorStart {
	lyrics: Lyrics | null;
	base_revision: number | null;
}
export const lyricsEditorStart = (t: LyricsTrack) =>
	invoke<LyricsEditorStart>('lyrics_editor_start', {
		videoId: t.videoId,
		title: t.title,
		artists: t.artists,
		album: t.album,
		duration: t.duration
	});

export const lyricsEditorSource = (t: LyricsTrack, source: string) =>
	invoke<Lyrics | null>('lyrics_editor_source', {
		videoId: t.videoId,
		title: t.title,
		artists: t.artists,
		album: t.album,
		duration: t.duration,
		source
	});

export const lyricsWordReadings = (lines: string[][]) =>
	invoke<(string | null)[][]>('lyrics_word_readings', { lines });
export const lyricsRomanize = (lyrics: Lyrics) => invoke<Lyrics>('lyrics_romanize', { lyrics });
export const onLyricsUpdated = (cb: (videoId: string) => void): Promise<UnlistenFn> =>
	listen<string>('lyrics-updated', (e) => cb(e.payload));
export const lyricsParse = (text: string) => invoke<LyricLine[]>('lyrics_parse', { text });

export interface PlaybackClock {
	position: number;
	atMs: number;
	speed: number;
	paused: boolean;
}
export const playbackClock = () => invoke<PlaybackClock | null>('playback_clock');
export interface LyricsProvider {
	id: string;
	name: string;
	on: boolean;
	kind?: 'words' | 'synced' | 'plain';
	synced?: boolean;
}

export const lyricsProviders = () => invoke<LyricsProvider[]>('lyrics_providers');
export const fullScreenToggle = (on: boolean) =>
	invoke<void>('fullscreen_toggle', { on });

export interface LtUser {
	user_id: string;
	username: string;
	is_host: boolean;
	is_connected: boolean;
	avatar?: string | null;
}
export interface LtTrack {
	id: string;
	title: string;
	artist: string;
	thumbnail?: string | null;
	duration_ms: number;
	queued_by?: string | null;
}
export interface LtPendingJoin {
	userId: string;
	username: string;
	avatar?: string | null;
}
export interface LtSuggestion {
	id: string;
	from_user_id: string;
	from_username: string;
	track: LtTrack;
}
export interface LtState {
	status: 'disconnected' | 'connecting' | 'connected';
	role: 'none' | 'host' | 'guest';
	requesting: boolean;
	error?: string | null;
	roomCode: string | null;
	myId: string | null;
	serverUrl: string;
	defaultServerUrl: string;
	requireApproval: boolean;
	users: LtUser[];
	currentTrack: LtTrack | null;
	queue: LtTrack[];
	pendingJoins: LtPendingJoin[];
	suggestions: LtSuggestion[];
}

export const ltGetState = () => invoke<LtState>('lt_get_state');
export const ltSetServerUrl = (url: string) => invoke<void>('lt_set_server_url', { url });
export const syncSetServerUrl = (url: string) => invoke<void>('sync_set_server_url', { url });
export const ltCreateRoom = (username: string, avatar?: string | null, requireApproval = true) =>
	invoke<void>('lt_create_room', { username, avatar, requireApproval });
export const ltJoinRoom = (code: string, username: string, avatar?: string | null) =>
	invoke<void>('lt_join_room', { code, username, avatar });
export const ltSetRequireApproval = (requireApproval: boolean) =>
	invoke<void>('lt_set_require_approval', { requireApproval });
export const ltLeave = () => invoke<void>('lt_leave');
export const ltApproveJoin = (userId: string) => invoke<void>('lt_approve_join', { userId });
export const ltRejectJoin = (userId: string) => invoke<void>('lt_reject_join', { userId });
export const ltKick = (userId: string) => invoke<void>('lt_kick', { userId });
export const ltTransferHost = (userId: string) => invoke<void>('lt_transfer_host', { userId });
export const ltApproveSuggestion = (id: string) => invoke<void>('lt_approve_suggestion', { id });
export const ltRejectSuggestion = (id: string) => invoke<void>('lt_reject_suggestion', { id });
export const ltRequestSync = () => invoke<void>('lt_request_sync');

export const onLtState = (cb: (s: LtState) => void): Promise<UnlistenFn> =>
	listen<LtState>('lt-state', (e) => cb(e.payload));
export const onLtNotice = (cb: (msg: string) => void): Promise<UnlistenFn> =>
	listen<string>('lt-notice', (e) => cb(e.payload));

export interface LinkDevice {
	id: string;
	name: string;
	online: boolean;
	playing: boolean;
}
export interface LinkState {
	status: 'off' | 'connecting' | 'connected' | 'unsupported';
	error: string | null;
	server: string;
	selfName: string;
	pairing: { code: string; expiresAt: number } | null;
	devices: LinkDevice[];
	player: { id: string; name: string; online: boolean } | null;
	track: LtTrack | null;
	isPlaying: boolean;
	remote: boolean;
}

export const linkState = () => invoke<LinkState>('link_state');
export const linkStartPairing = () => invoke<void>('link_start_pairing');
export const linkClaimPairing = (code: string) => invoke<void>('link_claim_pairing', { code });
export const linkSetName = (name: string) => invoke<void>('link_set_name', { name });
export const linkCancelPairing = () => invoke<void>('link_cancel_pairing');
export const linkUnlink = (deviceId: string) => invoke<void>('link_unlink', { deviceId });
export const linkForget = () => invoke<void>('link_forget');
export const linkContinueHere = () => invoke<void>('link_continue_here');
export const linkPlayOn = (deviceId: string) => invoke<void>('link_play_on', { deviceId });
export const onLinkState = (cb: (s: LinkState) => void): Promise<UnlistenFn> =>
	listen<LinkState>('link-state', (e) => cb(e.payload));

export const getMatugenTheme = () => invoke<string | null>('get_matugen_theme');
export const onMatugenThemeChanged = (cb: (css: string | null) => void): Promise<UnlistenFn> =>
	listen<string | null>('matugen-theme-changed', (event) => cb(event.payload));
export const startMatugenWatcher = () => invoke<void>('start_matugen_watcher');
export const stopMatugenWatcher = () => invoke<void>('stop_matugen_watcher');

export interface SpectrumData {
	left: number[];
	right: number[];
}

export const getSpectrum = () => invoke<SpectrumData>('get_spectrum');

export interface SpotifySession {
	isAuthenticated: boolean;
	accountName: string;
	accountAvatarUrl?: string | null;
}

export interface SpotifySource {
	id: string;
	kind: 'liked' | 'playlist';
	name: string;
	trackCount: number;
	imageUrl?: string | null;
}

export const spotifyConnect = () => invoke<SpotifySession>('spotify_connect');
export const spotifyRestoreSession = () => invoke<SpotifySession>('spotify_restore_session');
export const spotifyLogout = () => invoke<void>('spotify_logout');
export const spotifyListSources = () => invoke<SpotifySource[]>('spotify_list_sources');

export interface ScrobbleStatus {
	connected: boolean;
	username?: string | null;
}

export interface ScrobbleProfile {
	username: string;
	playcount?: number;
	avatar?: string | null;
}

export const lastfmConnect = () => invoke<void>('lastfm_connect');
export const lastfmDisconnect = () => invoke<void>('lastfm_disconnect');
export const lastfmStatus = () => invoke<ScrobbleStatus>('lastfm_status');
export const lastfmProfile = () => invoke<ScrobbleProfile | null>('lastfm_profile');
export const onLastfmState = (
	cb: (s: { connected?: boolean; username?: string; error?: string }) => void
): Promise<UnlistenFn> => listen('lastfm-state', (e) => cb(e.payload as any));

export const listenbrainzConnect = (token: string, url?: string) =>
	invoke<void>('listenbrainz_connect', { token, url: url || null });
export const listenbrainzDisconnect = () => invoke<void>('listenbrainz_disconnect');
export const listenbrainzStatus = () => invoke<ScrobbleStatus>('listenbrainz_status');
export const listenbrainzProfile = () => invoke<ScrobbleProfile | null>('listenbrainz_profile');

export interface ImportBackupStats {
	songs: number;
	playlists: number;
	listens: number;
	settings: number;
}

export const exportBackup = () => invoke<Record<string, unknown>>('export_backup');
export const importBackup = (backup: Record<string, unknown>) =>
	invoke<ImportBackupStats>('import_backup', { backup });
export const exportLibrary = () => invoke<string>('export_library');
export const importLibrary = (jsonContent: string) =>
	invoke<void>('import_library', { jsonContent });
export const saveTextFile = (path: string, content: string) =>
	invoke<void>('save_text_file', { path, content });
export const readTextFile = (path: string) => invoke<string>('read_text_file', { path });

export interface ServiceStatusItem {
	name: string;
	category: string;
	url: string;
	online: boolean;
	latency_ms?: number | null;
}

export interface CipherStatus {
	last_updated_ms: number;
	next_update_ms: number;
}

export const serviceUptime = () => invoke<ServiceStatusItem[]>('service_uptime');
export const cipherStatus = () => invoke<CipherStatus>('cipher_status');
export const cipherRefresh = () => invoke<CipherStatus>('cipher_refresh');

export interface TranslationResult {
	lines: (string | null)[];
	source_lang: string;
	same_language: boolean;
}

export const translateLyrics = (lines: string[], targetLang: string) =>
	invoke<TranslationResult>('translate_lyrics', { lines, targetLang });
export const importReadMany = (links: string[]) =>
	invoke<ImportPreview>('import_read_many', { links });

export interface NeuralAlignerStatus {
	model_ready: boolean;
	model_size_bytes: number;
	downloading: boolean;
}

export const neuralAlignerStatus = () => invoke<NeuralAlignerStatus>('neural_aligner_status');
export const neuralAlignerDownload = () => invoke<boolean>('neural_aligner_download');
export const neuralAlignerDelete = () => invoke<void>('neural_aligner_delete');
export const onNeuralAlignerProgress = (cb: (progress: number) => void) =>
	listen<{ progress: number }>('neural-aligner-progress', (e) => cb(e.payload.progress));
