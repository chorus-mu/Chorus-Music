// Settings search (#624): every row of the Settings dialog by its translation keys, so a query can
// list it and the dialog can take the user to it.
//
// Add a row here when you add one to the dialog. `settings-search.check.ts` (run by `pnpm test`)
// fails when a `row({ title: t('…') })` in a settings component has no entry. The global hotkeys
// are not listed: the dialog adds them from `HOTKEY_ACTIONS`, so they can't drift.
//
// Pure, so the check can run it under plain Node.
import type { TranslationKey } from './i18n.svelte';
import type { Indexed } from './localsearch.ts';

export type SettingsTab =
	| 'general'
	| 'themes'
	| 'player'
	| 'playback'
	| 'hotkeys'
	| 'discord'
	| 'devices'
	| 'data'
	| 'about';

export interface SettingEntry {
	tab: SettingsTab;
	section?: TranslationKey;
	title: TranslationKey;
	desc?: TranslationKey;
	/** The switch this row only shows under. The result says so, and lands there while it is off. */
	under?: TranslationKey;
}

type K = TranslationKey;
type Row = [title: K, desc?: K, under?: K];

// [tab, section label or null, rows], in the order the dialog shows them.
const TABLE: [SettingsTab, K | null, Row[]][] = [
	// One entry per tab, so a word from a tab's hint ("phone") finds the tab itself.
	['general', null, [['settings.tabs.general', 'settings.tabs.general_hint']]],
	['themes', null, [['settings.tabs.themes', 'settings.tabs.themes_hint']]],
	['player', null, [['settings.tabs.player', 'settings.tabs.player_hint']]],
	['playback', null, [['settings.tabs.playback', 'settings.tabs.playback_hint']]],
	['hotkeys', null, [['settings.tabs.hotkeys', 'settings.tabs.hotkeys_hint']]],
	['discord', null, [['settings.tabs.discord', 'settings.tabs.discord_hint']]],
	['devices', null, [['settings.tabs.devices', 'settings.tabs.devices_hint']]],
	['data', null, [['settings.tabs.data', 'settings.tabs.data_hint']]],
	['about', null, [['settings.tabs.about', 'settings.tabs.about_hint']]],

	['general', 'settings.sections.language', [['settings.general.language', 'settings.general.language_hint']]],
	['general', 'settings.sections.activity', [
		['player.history', 'settings.playback.play_history_hint'],
		['settings.general.clear_listen_history', 'settings.general.clear_listen_history_hint'],
		['settings.general.pause_search_history', 'settings.general.pause_search_history_hint'],
		['settings.general.clear_search_history', 'settings.general.clear_search_history_hint']
	]],
	['general', 'settings.sections.content', [
		['settings.general.content_country', 'settings.general.content_country_hint'],
		['settings.general.hide_explicit', 'settings.general.hide_explicit_hint'],
		['settings.general.sponsor_block', 'settings.general.sponsor_block_hint'],
		['settings.general.show_artist_desc'],
		['settings.general.show_artist_subs'],
		['settings.general.show_artist_monthly']
	]],
	[
		'general',
		'settings.sections.system',
		[
			['settings.general.close_to_tray', 'settings.general.close_to_tray_hint'],
			['settings.general.track_notifications', 'settings.general.track_notifications_hint'],
			[
				'settings.general.track_notifications_focused',
				'settings.general.track_notifications_focused_hint',
				'settings.general.track_notifications'
			],
			['settings.general.play_on_start', 'settings.general.play_on_start_hint'],
			['settings.general.autostart', 'settings.general.autostart_hint'],
			['settings.general.start_minimized', 'settings.general.start_minimized_hint', 'settings.general.autostart'],
			['settings.general.system_titlebar', 'settings.general.system_titlebar_hint']
		]
	],

	[
		'themes',
		'settings.sections.theme',
		[
			['settings.themes.artwork_accent', 'settings.themes.artwork_accent_hint'],
			['settings.themes.matugen', 'settings.themes.matugen_hint'],
			['settings.themes.pure_black', 'settings.themes.pure_black_hint']
		]
	],
	[
		'themes',
		'settings.sections.interface',
		[
			['settings.themes.roundness', 'settings.themes.roundness_hint'],
			['settings.themes.zoom', 'settings.themes.zoom_hint'],
			['settings.themes.app_icon', 'settings.themes.app_icon_hint'],
			['settings.themes.blur_playlist_header', 'settings.themes.blur_playlist_header_hint'],
			['settings.themes.now_playing_pill', 'settings.themes.now_playing_pill_hint'],
			['settings.themes.smooth_scroll', 'settings.themes.smooth_scroll_hint'],
			['settings.themes.default_open_tab', 'settings.themes.default_open_tab_hint'],
			['settings.themes.default_library_tab', 'settings.themes.default_library_tab_hint']
		]
	],
	[
		'themes',
		'settings.sections.library',
		[
			['settings.themes.lib_card_liked'],
			['settings.themes.lib_card_downloaded'],
			['settings.themes.lib_card_exported'],
			['settings.themes.lib_card_top'],
			['settings.themes.lib_card_cached']
		]
	],
	[
		'themes',
		'settings.sections.window',
		[
			['settings.themes.blur_window', 'settings.themes.blur_window_hint'],
			['settings.themes.blur_ui', 'settings.themes.blur_ui_hint']
		]
	],
	[
		'themes',
		'settings.sections.text',
		[
			['settings.themes.font', 'settings.themes.font_hint'],
			['settings.themes.font_size', 'settings.themes.font_size_hint'],
			['settings.themes.load_font_file', 'settings.themes.load_font_file_hint']
		]
	],
	[
		'player',
		'player.now_playing',
		[
			['settings.themes.artwork_background', 'settings.themes.artwork_background_hint'],
			['settings.themes.backdrop_style', 'settings.themes.backdrop_style_hint', 'settings.themes.artwork_background'],
			['settings.themes.mesh_intensity', 'settings.themes.mesh_intensity_hint', 'settings.themes.artwork_background'],
			['settings.themes.backdrop_crossfade', 'settings.themes.backdrop_crossfade_hint', 'settings.themes.artwork_background'],
			['settings.themes.lyrics_queue_blur', 'settings.themes.lyrics_queue_blur_hint', 'settings.themes.artwork_background'],
			['settings.themes.reduce_backdrop_motion', 'settings.themes.reduce_backdrop_motion_hint', 'settings.themes.artwork_background'],
			['settings.themes.ambient_motion', 'settings.themes.ambient_motion_hint'],
			['settings.themes.visualizer'],
			['settings.themes.visualizer_show_in'],
			['settings.themes.visualizer_ignore_volume'],
			['settings.themes.full_screen_autohide', 'settings.themes.full_screen_autohide_hint'],
			['settings.themes.use_os_fullscreen', 'settings.themes.use_os_fullscreen_hint'],
			['settings.themes.blur_lyrics', 'settings.themes.blur_lyrics_hint']
		]
	],
	[
		'player',
		'settings.sections.player_view',
		[
			['settings.themes.classic_player', 'settings.themes.classic_player_hint'],
			['settings.themes.cover_art_style', 'settings.themes.cover_art_style_hint'],
			['settings.themes.vinyl_tonearm', 'settings.themes.vinyl_tonearm_hint'],
			['settings.themes.slider_style', 'settings.themes.slider_style_hint'],
			['settings.themes.show_codec', 'settings.themes.show_codec_hint'],
			['settings.themes.mini_player_style', 'settings.themes.mini_player_style_hint'],
			['settings.themes.cover_lyric_romanized', 'settings.themes.cover_lyric_romanized_hint'],
			['settings.themes.open_player', 'settings.themes.open_player_hint'],
			['settings.themes.empty_click_player', 'settings.themes.empty_click_player_hint'],
			['settings.themes.full_screen_clock', 'settings.themes.full_screen_clock_hint'],
			['settings.themes.full_screen_clock_side', undefined, 'settings.themes.full_screen_clock'],
			['settings.themes.full_screen_clock_format', undefined, 'settings.themes.full_screen_clock']
		]
	],

	[
		'playback',
		'settings.sections.audio',
		[
			['settings.playback.audio_quality', 'settings.playback.audio_quality_hint'],
			['settings.playback.normalize_volume', 'settings.playback.normalize_volume_hint'],
			['settings.playback.autoplay', 'settings.playback.autoplay_hint'],
			['settings.playback.crossfade', 'settings.playback.crossfade_hint'],
			['settings.playback.crossfade_duration', 'settings.playback.crossfade_duration_hint', 'settings.playback.crossfade'],
			['settings.playback.prevent_duplicates', 'settings.playback.prevent_duplicates_hint'],
			['settings.playback.auto_pause_other_audio', 'settings.playback.auto_pause_other_audio_hint'],
			['settings.playback.sticky_shuffle', 'settings.playback.sticky_shuffle_hint'],
			['settings.playback.shuffle_whole_queue', 'settings.playback.shuffle_whole_queue_hint'],
			['settings.playback.data_saver', 'settings.playback.data_saver_hint'],
			['settings.playback.skip_silence', 'settings.playback.skip_silence_hint'],
			['settings.playback.skip_silence_instant', 'settings.playback.skip_silence_instant_hint', 'settings.playback.skip_silence'],
			['settings.playback.eq_enabled', 'settings.playback.eq_enabled_hint'],
			['settings.playback.preload_count', 'settings.playback.preload_count_hint'],
			['settings.playback.preload_lyrics', 'settings.playback.preload_lyrics_hint'],
			['settings.playback.auto_skip_error', 'settings.playback.auto_skip_error_hint']
		]
	],
	[
		'playback',
		'settings.sections.video',
		[
			['settings.playback.music_videos', 'settings.playback.music_videos_hint'],
			['settings.playback.videos_first', 'settings.playback.videos_first_hint', 'settings.playback.music_videos'],
			['settings.playback.ambient_light', 'settings.playback.ambient_light_hint', 'settings.playback.music_videos'],
			['settings.playback.hide_videos', 'settings.playback.hide_videos_hint']
		]
	],
	['playback', 'settings.sections.blocked', [['settings.playback.blocked_artists', 'settings.playback.blocked_artists_hint']]],
	[
		'playback',
		'settings.sections.lyrics',
		[
			['settings.themes.enhanced_lyrics', 'settings.themes.enhanced_lyrics_hint'],
			['settings.themes.lyrics_anim', 'settings.themes.lyrics_anim_hint', 'settings.themes.enhanced_lyrics'],
			['settings.themes.lyrics_style', 'settings.themes.lyrics_style_hint', 'settings.themes.enhanced_lyrics'],
			[
				'settings.themes.lyrics_anim_strength',
				'settings.themes.lyrics_anim_strength_hint',
				'settings.themes.enhanced_lyrics'
			],
			['settings.themes.lyrics_glow', 'settings.themes.lyrics_glow_hint', 'settings.themes.enhanced_lyrics'],
			['settings.themes.lyrics_text_align', 'settings.themes.lyrics_text_align_hint', 'settings.themes.enhanced_lyrics'],
			['settings.themes.lyrics_line_spacing', 'settings.themes.lyrics_line_spacing_hint', 'settings.themes.enhanced_lyrics'],
			['settings.themes.lyrics_converted_syllable', 'settings.themes.lyrics_converted_syllable_hint'],
			['settings.themes.lyrics_converted_synced', 'settings.themes.lyrics_converted_synced_hint'],
			['settings.themes.neural_vocal_alignment', 'settings.themes.neural_vocal_alignment_hint'],
			['settings.themes.romanize_as_main', 'settings.themes.romanize_as_main_hint'],
			['settings.playback.lyrics_sources', 'settings.playback.lyrics_sources_hint'],
			['settings.playback.lyrics_prefer_words', 'settings.playback.lyrics_prefer_words_hint']
		]
	],
	[
		'playback',
		'karaoke.settings.title',
		[
			['karaoke.settings.model', 'karaoke.settings.model_desc'],
			['karaoke.settings.cache_limit', 'karaoke.settings.cache_limit_desc'],
			['karaoke.settings.cache_used', 'karaoke.settings.cache_used_desc'],
			['karaoke.settings.device', 'karaoke.settings.device_desc_opt_in'],
			['karaoke.settings.status', 'karaoke.settings.status_desc'],
			['karaoke.settings.credit', 'karaoke.consent.credit']
		]
	],
	['playback', 'settings.sections.scrobbling', [
		['settings.playback.scrobble_lastfm'],
		['settings.playback.scrobble_listenbrainz'],
		['settings.playback.scrobble_enable'],
		['settings.playback.scrobble_now_playing'],
		['settings.playback.lastfm_primary_artist', 'settings.playback.lastfm_primary_artist_hint'],
		['settings.playback.lastfm_primary_strict', 'settings.playback.lastfm_primary_strict_hint']
	]],
	['playback', 'settings.sections.advanced', [
		['settings.general.stream_clients'],
		['settings.playback.cipher_refresh', 'settings.playback.cipher_refresh_hint']
	]],

	['hotkeys', null, [['settings.hotkeys.enable', 'settings.hotkeys.description']]],

	[
		'discord',
		null,
		[
			['settings.discord.enable', 'settings.discord.enable_hint'],
			['settings.discord.show_paused', 'settings.discord.show_paused_hint'],
			['settings.discord.hide_details', 'settings.discord.hide_details_hint']
		]
	],
	// Everything below is gone under "Hide details": no `under`, since the hint would have to say
	// "off". The search lands on the tab, where that switch is the third row.
	[
		'discord',
		'settings.sections.discord_status',
		[
			['settings.discord.status_line', 'settings.discord.status_line_hint'],
			['settings.discord.activity_type', 'settings.discord.activity_type_hint'],
			['settings.discord.app_name', 'settings.discord.app_name_hint']
		]
	],
	[
		'discord',
		'settings.sections.discord_card',
		[
			['settings.discord.line1', 'settings.discord.line1_hint'],
			['settings.discord.line2', 'settings.discord.line2_hint'],
			['settings.discord.cover', 'settings.discord.cover_hint'],
			['settings.discord.badge', 'settings.discord.badge_hint', 'settings.discord.cover'],
			['settings.discord.line3', 'settings.discord.line3_hint', 'settings.discord.cover'],
			['settings.discord.large_image_url', 'settings.discord.large_image_url_hint', 'settings.discord.cover'],
			['settings.discord.timestamps', 'settings.discord.timestamps_hint']
		]
	],
	[
		'discord',
		'settings.sections.discord_links',
		[
			['settings.discord.link_line1'],
			['settings.discord.link_line2'],
			['settings.discord.link_cover', undefined, 'settings.discord.cover']
		]
	],
	[
		'discord',
		'settings.sections.discord_buttons',
		[
			['settings.discord.button1'],
			['settings.discord.button1_label'],
			['settings.discord.button1_url'],
			['settings.discord.button2'],
			['settings.discord.button2_label'],
			['settings.discord.button2_url']
		]
	],

	[
		'data',
		'settings.sections.network',
		[
			['settings.general.proxy', 'settings.general.proxy_hint'],
			['settings.general.proxy_type', 'settings.general.proxy_type_hint'],
			['settings.general.ip_version', 'settings.general.ip_version_hint']
		]
	],
	[
		'data',
		'settings.sections.backup',
		[
			['settings.data.export_backup', 'settings.data.export_backup_hint'],
			['settings.data.import_backup', 'settings.data.import_backup_hint'],
			['settings.data.export_library', 'settings.data.export_library_hint'],
			['settings.data.import_library', 'settings.data.import_library_hint']
		]
	],
	[
		'data',
		'settings.sections.storage',
		[
			['settings.data.used', 'settings.data.used_hint'],
			['settings.data.library', 'settings.data.library_hint'],
			['settings.data.audio', 'settings.data.audio_hint'],
			['settings.data.karaoke', 'karaoke.settings.cache_used_desc'],
			['settings.data.models', 'settings.data.models_hint'],
			['settings.data.web', 'settings.data.web_hint'],
			['settings.data.other', 'settings.data.other_hint'],
			['settings.data.max_audio_cache', 'settings.data.max_audio_cache_hint']
		]
	],

	[
		'about',
		'settings.sections.support',
		[
			['settings.about.discord', 'settings.about.discord_hint'],
			['settings.about.kofi', 'settings.about.kofi_hint']
		]
	],
	[
		'about',
		'settings.sections.updates',
		[
			['settings.about.check_updates'],
			['settings.general.update_banner', 'settings.general.update_banner_hint'],
			['settings.about.beta', 'settings.about.beta_hint']
		]
	],
	[
		'about',
		'settings.sections.report',
		[
			['settings.about.diagnostics', 'settings.about.diagnostics_hint'],
			['settings.about.diagnostics_save', 'settings.about.diagnostics_save_hint'],
			['settings.about.report_issue', 'settings.about.report_issue_hint'],
			['settings.about.service_uptime', 'settings.about.service_uptime_hint'],
			['settings.about.developer_links', 'settings.about.developer_links_hint']
		]
	],
	['about', 'settings.sections.whats_new', [['settings.about.changelog']]]
];

export const SETTINGS: SettingEntry[] = TABLE.flatMap(([tab, section, rows]) =>
	rows.map(([title, desc, under]) => ({ tab, section: section ?? undefined, title, desc, under }))
);

/**
 * The entries ready for `match` (`localsearch.ts`): ranked on the title in the active language, matched against title,
 * description and section in it and in English, so a word from a guide or an issue works too.
 */
export function indexSettings(
	entries: SettingEntry[],
	tr: (key: K) => string,
	en: (key: K) => string
): Indexed<SettingEntry> {
	const name: string[] = [];
	const hay: string[] = [];
	for (const e of entries) {
		const keys = [e.title, e.desc, e.section].filter((k): k is K => !!k);
		const local = keys.map(tr).join(' ');
		const english = keys.map(en).join(' ');
		name.push(tr(e.title).toLowerCase());
		hay.push((local === english ? local : `${local} ${english}`).toLowerCase());
	}
	return { items: entries, name, hay };
}
