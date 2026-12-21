import { tick } from 'svelte';
import { convertFileSrc, invoke } from '$lib/ipc';
import { logUi } from './errlog';
import { zoom } from './zoom.svelte';
import { hexToHsv, hexToOklch, isLight, rgbToHex } from './color';
import { artworkAccent, artworkPalette, toAccent, warmAccent, type CoverPalette } from './artcolor';
import {
	allowFontFile,
	getMatugenTheme,
	onMatugenThemeChanged,
	startMatugenWatcher,
	stopMatugenWatcher
} from './api';
import type { TranslationKey } from './i18n.svelte';

export interface ThemePalette {
	id: string;
	nameKey: TranslationKey;
	seedColor: string; // hex
}

export const PALETTES: ThemePalette[] = [
	{ id: 'brand', nameKey: 'settings.themes.palette_brand', seedColor: '#221a17' },
	{ id: 'crimson', nameKey: 'settings.themes.palette_crimson', seedColor: '#EC5464' },
	{ id: 'rose', nameKey: 'settings.themes.palette_rose', seedColor: '#D81B60' },
	{ id: 'purple', nameKey: 'settings.themes.palette_purple', seedColor: '#8E24AA' },
	{ id: 'deep_purple', nameKey: 'settings.themes.palette_deep_purple', seedColor: '#5E35B1' },
	{ id: 'indigo', nameKey: 'settings.themes.palette_indigo', seedColor: '#3949AB' },
	{ id: 'blue', nameKey: 'settings.themes.palette_blue', seedColor: '#1E88E5' },
	{ id: 'sky_blue', nameKey: 'settings.themes.palette_sky_blue', seedColor: '#039BE5' },
	{ id: 'cyan', nameKey: 'settings.themes.palette_cyan', seedColor: '#00ACC1' },
	{ id: 'teal', nameKey: 'settings.themes.palette_teal', seedColor: '#00897B' },
	{ id: 'green', nameKey: 'settings.themes.palette_green', seedColor: '#43A047' },
	{ id: 'light_green', nameKey: 'settings.themes.palette_light_green', seedColor: '#7CB342' },
	{ id: 'lime', nameKey: 'settings.themes.palette_lime', seedColor: '#C0CA33' },
	{ id: 'yellow', nameKey: 'settings.themes.palette_yellow', seedColor: '#FDD835' },
	{ id: 'amber', nameKey: 'settings.themes.palette_amber', seedColor: '#FFB300' },
	{ id: 'orange', nameKey: 'settings.themes.palette_orange', seedColor: '#FB8C00' },
	{ id: 'deep_orange', nameKey: 'settings.themes.palette_deep_orange', seedColor: '#F4511E' },
	{ id: 'brown', nameKey: 'settings.themes.palette_brown', seedColor: '#6D4C41' },
	{ id: 'grey', nameKey: 'settings.themes.palette_grey', seedColor: '#757575' },
	{ id: 'blue_grey', nameKey: 'settings.themes.palette_blue_grey', seedColor: '#546E7A' }
];

export const DEFAULT_BRAND_COLOR_LIGHT = '#221a17';
export const DEFAULT_BRAND_COLOR_DARK = '#faf6f0';

export type ThemeId = string;

export const THEMES = PALETTES.map((p) => ({ id: p.id, label: p.nameKey, color: p.seedColor }));

const LEGACY_ACCENTS: Record<string, string | null> = {
	rose: null,
	blue: '#1a4eda',
	lime: '#85cc23',
	purple: '#9336ea',
	teal: '#54e9d2'
};

export const FONTS: { label: string; value: string }[] = [
	{ label: 'SF Pro Display', value: "'SF Pro Display', -apple-system, BlinkMacSystemFont, sans-serif" },
	{ label: 'System', value: 'ui-sans-serif, system-ui, sans-serif' }
];

export type Custom = {
	accent: string | null;
	radius: number | null;
	fontSans: string | null;
	fontHeading: string | null;
	fontSize: number | null;
	fontFiles: string[];
};

const KEY = 'primary-theme';
const CUSTOM_KEY = 'custom-theme';
const APPEARANCE_KEY = 'appearance';
const TINT_CLASS = 'art-tint';
const MATUGEN_STYLE_ID = 'chorusdeck-matugen';
const ACCENT_VARS = ['--primary', '--primary-foreground', '--accent', '--accent-foreground'];
const CUSTOM_VARS = ['--radius', '--font-sans', '--font-heading'];
const ON_DARK = 'oklch(0.985 0 0)';
const ON_LIGHT = 'oklch(0.205 0 0)';

export const theme = $state<{ id: ThemeId }>({ id: 'brand' });
export const custom = $state<Custom>({
	accent: null,
	radius: null,
	fontSans: null,
	fontHeading: null,
	fontSize: null,
	fontFiles: []
});

export const ROMANIZATION_LANG_KEYS = [
	'japanese',
	'korean',
	'chinese',
	'hindi',
	'punjabi',
	'russian',
	'ukrainian',
	'serbian',
	'bulgarian',
	'belarusian',
	'kyrgyz',
	'macedonian'
] as const;
export type RomanizationLang = (typeof ROMANIZATION_LANG_KEYS)[number];

export const DEFAULT_ROMANIZATION_LANGUAGES: Record<RomanizationLang, boolean> = {
	japanese: true,
	korean: true,
	chinese: true,
	hindi: true,
	punjabi: true,
	russian: true,
	ukrainian: true,
	serbian: true,
	bulgarian: true,
	belarusian: true,
	kyrgyz: true,
	macedonian: true
};

export const LYRICS_DEFAULTS = {
	lyricsConvertedSyllable: false,
	lyricsConvertedSynced: false,
	neuralVocalAlignment: true,
	romanizationEnabled: true,
	romanizeAsMain: false,
	romanizationLanguages: { ...DEFAULT_ROMANIZATION_LANGUAGES }
};

export type BackdropStyle = 'mesh' | 'legacy' | 'simple';
export type CoverArtStyle = 'card' | 'immersive' | 'vinyl' | 'vinyl_sleeve' | 'clover';
export type SliderStyle =
	| 'default'
	| 'wavy'
	| 'squiggly'
	| 'slim'
	| 'capsule'
	| 'waveform'
	| 'dot_matrix'
	| 'minimal';
export type MiniPlayerStyle = 'default' | 'gradient' | 'blur' | 'glow_animated' | 'live_mesh';
export type DefaultOpenTab = '/' | '/search' | '/library';
export type DefaultLibraryTab =
	| 'all'
	| 'playlists'
	| 'albums'
	| 'artists'
	| 'songs'
	| 'local'
	| 'uploads';

export const BACKDROP_STYLES: BackdropStyle[] = ['mesh', 'legacy', 'simple'];
export const COVER_ART_STYLES: CoverArtStyle[] = [
	'card',
	'immersive',
	'vinyl',
	'vinyl_sleeve',
	'clover'
];
export const SLIDER_STYLES: SliderStyle[] = [
	'default',
	'wavy',
	'squiggly',
	'slim',
	'capsule',
	'waveform',
	'dot_matrix',
	'minimal'
];
export const MINI_PLAYER_STYLES: MiniPlayerStyle[] = [
	'default',
	'gradient',
	'blur',
	'glow_animated',
	'live_mesh'
];

export const appearance = $state({
	pureBlack: true,
	artworkBackground: true,
	blurPlaylistHeader: false,
	nowPlayingPill: true,
	classicPlayer: false,
	coverLyricRomanized: true,
	openPlayerOnPlay: false,
	emptyClickTogglesPlayer: true,
	artworkAccent: true,
	fullScreenLyrics: true,
	fullScreenQueue: false,
	fullScreenPanel: 'lyrics' as 'artwork' | 'lyrics' | 'queue',
	fullscreenControlsAutohide: 'auto' as 'auto' | 'shown' | 'hidden',
	useOsFullscreen: true,
	ambientMotion: false,
	blurLyrics: true,
	visualizerStyle: 'wave' as 'none' | 'bars' | 'wave' | 'both',
	visualizerViews: { artwork: true, lyrics: true, queue: true },
	visualizerAbsolute: false,
	matugen: false,
	fullScreenClock: false,
	fullScreenClockSide: 'right' as 'left' | 'right',
	fullScreenClockFormat: 'auto' as 'auto' | '12' | '24',
	blurWindow: true,
	blurUi: true,
	smoothScroll: true,
	backdropStyle: 'mesh' as BackdropStyle,
	meshIntensity: 1.0,
	backdropCrossfadeMs: 900,
	lyricsQueueBlur: true,
	reduceBackdropMotion: false,
	coverArtStyle: 'card' as CoverArtStyle,
	vinylTonearm: true,
	sliderStyle: 'default' as SliderStyle,
	showCodecOnPlayer: false,
	miniPlayerStyle: 'default' as MiniPlayerStyle,
	defaultOpenTab: '/' as DefaultOpenTab,
	defaultLibraryTab: 'all' as DefaultLibraryTab,
	libraryQuickCards: {
		liked: true,
		downloaded: true,
		exported: true,
		top: true,
		cached: true
	},
	...LYRICS_DEFAULTS
});

let lastBlur: boolean | undefined;
let lastTransparent: boolean | undefined;

export async function syncWindowEffects(blur?: boolean, transparent?: boolean): Promise<void> {
	if (typeof window === 'undefined') return;
	const isBlur = blur !== undefined ? blur : Boolean(appearance.blurWindow);
	const isTrans = transparent !== undefined ? transparent : false;
	if (isBlur === lastBlur && isTrans === lastTransparent) return;
	lastBlur = isBlur;
	lastTransparent = isTrans;
	try {
		await invoke('set_window_blur', {
			blur: isBlur,
			transparent: isTrans
		});
	} catch {}
}

function withoutStaggeredTransitions(fn: () => void): void {
	if (typeof document === 'undefined') {
		fn();
		return;
	}
	const root = document.documentElement;
	const already = root.classList.contains('theme-switching');
	if (!already) root.classList.add('theme-switching');
	try {
		fn();
	} finally {
		if (!already) {
			requestAnimationFrame(() => root.classList.remove('theme-switching'));
		}
	}
}

export function setAppearance(patch: Partial<typeof appearance>): void {
	Object.assign(appearance, patch);
	localStorage.setItem(APPEARANCE_KEY, JSON.stringify(appearance));
	withoutStaggeredTransitions(apply);
}

export const effective = $state({
	hue: 326,
	radius: 0.45,
	accent: '#000000',
	fontSans: '',
	fontHeading: '',
	fontSize: 13
});

let scratch: CanvasRenderingContext2D | null | undefined;
function toHex(color: string): string {
	if (scratch === undefined) {
		const c = document.createElement('canvas');
		c.width = c.height = 1;
		scratch = c.getContext('2d', { willReadFrequently: true });
	}
	const ctx = scratch;
	if (!ctx) return '#000000';
	ctx.fillStyle = '#000000';
	ctx.fillStyle = color;
	ctx.fillRect(0, 0, 1, 1);
	const [r, g, b] = ctx.getImageData(0, 0, 1, 1).data;
	return rgbToHex(r, g, b);
}

export function readBack(): void {
	const cs = getComputedStyle(document.documentElement);
	const g = (n: string) => cs.getPropertyValue(n).trim();
	effective.hue = parseFloat(g('--hue')) || 0;
	effective.radius = parseFloat(g('--radius')) || 0;
	effective.accent = toHex(g('--primary'));
	effective.fontSans = g('--font-sans');
	effective.fontHeading = g('--font-heading');
	effective.fontSize = custom.fontSize ?? 13;
}

/** Text colour for an accent fill. Also used by theme previews to mirror contrast on a leaf. */
export const onAccent = (color: string) => (isLight(color) ? ON_LIGHT : ON_DARK);

/** Write the accent quartet as inline vars on <html>, foreground picked for legibility on it. */
function setAccentVars(color: string): void {
	const root = document.documentElement;
	const fg = onAccent(color);
	root.style.setProperty('--primary', color);
	root.style.setProperty('--primary-foreground', fg);
	root.style.setProperty('--accent', color);
	root.style.setProperty('--accent-foreground', fg);
	root.style.setProperty('--ring', color);
}

function apply(): void {
	const root = document.documentElement;
	[...ACCENT_VARS, ...CUSTOM_VARS, '--art-h', '--art-h2', '--art-sat', '--art-secondary', '--ring'].forEach((v) =>
		root.style.removeProperty(v)
	);
	root.classList.remove(TINT_CLASS);

	// Pure Black Mode for Dark Theme
	if (appearance.pureBlack) {
		root.classList.add('pure-black');
	} else {
		root.classList.remove('pure-black');
	}

	const pal = PALETTES.find((p) => p.id === theme.id) ?? PALETTES[0];
	const isDark = darkMode;
	const defaultBrandColor = isDark ? DEFAULT_BRAND_COLOR_DARK : DEFAULT_BRAND_COLOR_LIGHT;

	const shouldSuppressCustomOnStartup = appearance.artworkAccent && !art && (custom.accent !== null || (pal.id !== 'brand' && pal.id !== 'default'));
	const activeColor = shouldSuppressCustomOnStartup
		? defaultBrandColor
		: (custom.accent
			? custom.accent
			: pal.id === 'brand' || pal.id === 'default'
				? defaultBrandColor
				: pal.seedColor);

	const matugenActive = appearance.matugen && document.getElementById(MATUGEN_STYLE_ID)?.textContent?.trim();
	if (!matugenActive) setAccentVars(activeColor);
	if (art) setArtVars(art);

	root.style.removeProperty('--radius');
	if (custom.fontSans) root.style.setProperty('--font-sans', custom.fontSans);
	if (custom.fontHeading) root.style.setProperty('--font-heading', custom.fontHeading);
	if (custom.fontSize !== null) root.style.fontSize = `${custom.fontSize}px`;
	else root.style.removeProperty('font-size');

	root.style.removeProperty('--window-opacity');
	root.removeAttribute('data-transparent');

	if (!appearance.blurUi) {
		root.classList.add('no-blur-ui');
	} else {
		root.classList.remove('no-blur-ui');
	}

	if (appearance.smoothScroll) {
		root.classList.add('smooth-scroll');
		root.classList.remove('no-smooth-scroll');
	} else {
		root.classList.add('no-smooth-scroll');
		root.classList.remove('smooth-scroll');
	}

	syncWindowEffects();

	readBack();
}

export function applyTheme(id: ThemeId): void {
	theme.id = THEMES.some((t) => t.id === id) ? id : THEMES[0].id;
	withoutStaggeredTransitions(apply);
	localStorage.setItem(KEY, theme.id);
}

const persist = () => localStorage.setItem(CUSTOM_KEY, JSON.stringify(custom));

export function setCustom(patch: Partial<Custom>): void {
	Object.assign(custom, patch);
	withoutStaggeredTransitions(apply);
	persist();
}

export function resetCustom(): void {
	setCustom({ accent: null, radius: null, fontSans: null, fontHeading: null, fontSize: null });
}


export function isDefaultCustom(): boolean {
	return (
		(theme.id === 'brand' || theme.id === 'default') &&
		appearance.pureBlack &&
		appearance.artworkAccent &&
		appearance.artworkBackground &&
		!appearance.blurPlaylistHeader &&
		appearance.nowPlayingPill &&
		!appearance.classicPlayer &&
		appearance.coverLyricRomanized &&
		appearance.openPlayerOnPlay &&
		appearance.emptyClickTogglesPlayer &&
		!appearance.fullScreenClock &&
		appearance.fullscreenControlsAutohide === 'auto' &&
		appearance.useOsFullscreen &&
		!appearance.ambientMotion &&
		appearance.blurLyrics &&
		appearance.visualizerStyle === 'wave' &&
		appearance.visualizerViews.artwork &&
		appearance.visualizerViews.lyrics &&
		appearance.visualizerViews.queue &&
		!appearance.visualizerAbsolute &&
		!appearance.matugen &&
		appearance.blurWindow &&
		appearance.blurUi &&
		appearance.smoothScroll &&
		appearance.backdropStyle === 'mesh' &&
		appearance.meshIntensity === 1.0 &&
		appearance.backdropCrossfadeMs === 900 &&
		appearance.lyricsQueueBlur &&
		!appearance.reduceBackdropMotion &&
		appearance.coverArtStyle === 'card' &&
		appearance.vinylTonearm &&
		appearance.sliderStyle === 'default' &&
		!appearance.showCodecOnPlayer &&
		appearance.miniPlayerStyle === 'default' &&
		!appearance.lyricsConvertedSyllable &&
		!appearance.lyricsConvertedSynced &&
		appearance.neuralVocalAlignment &&
		appearance.romanizationEnabled &&
		!appearance.romanizeAsMain &&
		appearance.defaultOpenTab === '/' &&
		appearance.defaultLibraryTab === 'all' &&
		appearance.libraryQuickCards.liked &&
		appearance.libraryQuickCards.downloaded &&
		appearance.libraryQuickCards.exported &&
		appearance.libraryQuickCards.top &&
		appearance.libraryQuickCards.cached &&
		zoom.level === 1 &&
		!custom.accent &&
		custom.radius === null &&
		!custom.fontSans &&
		!custom.fontHeading &&
		custom.fontSize === null
	);
}

const FONT_STYLE_ID = 'custom-font-files';

export function fileFamily(path: string): string {
	const base = path.split(/[\\/]/).pop() ?? path;
	return base.replace(/\.[^.]+$/, '').replace(/[^\w \-]/g, '').trim() || 'Custom font';
}

export function fileFonts(): { label: string; value: string }[] {
	return custom.fontFiles.map((p) => ({
		label: fileFamily(p),
		value: `'${fileFamily(p)}', sans-serif`
	}));
}

function forget(path: string): void {
	custom.fontFiles = custom.fontFiles.filter((p) => p !== path);
	const gone = `'${fileFamily(path)}', sans-serif`;
	if (custom.fontSans === gone) custom.fontSans = null;
	if (custom.fontHeading === gone) custom.fontHeading = null;
}

export async function registerFontFiles(): Promise<void> {
	const rules: string[] = [];
	const missing: string[] = [];
	for (const path of custom.fontFiles) {
		try {
			await allowFontFile(path);
		} catch {
			missing.push(path);
			continue;
		}
		rules.push(
			`@font-face { font-family: '${fileFamily(path)}'; src: url('${convertFileSrc(path)}'); }`
		);
	}
	if (missing.length) {
		missing.forEach(forget);
		persist();
		apply();
	}
	let el = document.getElementById(FONT_STYLE_ID);
	if (!el) {
		el = document.createElement('style');
		el.id = FONT_STYLE_ID;
		document.head.append(el);
	}
	el.textContent = rules.join('\n');
}

export async function addFontFile(path: string): Promise<string> {
	await allowFontFile(path);
	if (!custom.fontFiles.includes(path)) custom.fontFiles.push(path);
	persist();
	await registerFontFiles();
	return fileFamily(path);
}

export function removeFontFile(path: string): void {
	forget(path);
	persist();
	apply();
	registerFontFiles();
}

export function familyName(stack: string): string {
	return (stack.split(',')[0] ?? '').replace(/["']/g, '').trim();
}

export function fontAvailable(name: string): boolean {
	const ctx = document.createElement('canvas').getContext('2d');
	if (!ctx || !name.trim()) return true;
	const probe = 'mmmmmmmmmmlli';
	ctx.font = '72px monospace';
	const base = ctx.measureText(probe).width;
	ctx.font = `72px "${name}", monospace`;
	return ctx.measureText(probe).width !== base;
}

export interface ArtPaletteInfo {
	h: number;
	hex: string;
	h2?: number | null;
	secondaryHex?: string | null;
	sat?: number;
	lightness?: number;
}

let art: ArtPaletteInfo | null = null;
let wanted = '';
let darkMode = false;
let uiVisible = true;
let restyleWanted = false;

function restyle(): void {
	if (!uiVisible) {
		restyleWanted = true;
		return;
	}
	apply();
}

export function setUiVisible(visible: boolean): void {
	uiVisible = visible;
	if (visible && restyleWanted) {
		restyleWanted = false;
		apply();
	}
}

function setArtVars(c: ArtPaletteInfo): void {
	setAccentVars(toAccent(c.hex, darkMode));
	document.documentElement.style.setProperty('--art-h', c.h.toFixed(1));
	if (c.h2 !== null && c.h2 !== undefined) {
		document.documentElement.style.setProperty('--art-h2', c.h2.toFixed(1));
	} else {
		document.documentElement.style.setProperty('--art-h2', c.h.toFixed(1));
	}
	if (c.sat !== undefined) {
		document.documentElement.style.setProperty('--art-sat', c.sat.toFixed(3));
	}
	if (c.secondaryHex) {
		document.documentElement.style.setProperty('--art-secondary', toAccent(c.secondaryHex, darkMode));
	} else {
		document.documentElement.style.setProperty('--art-secondary', toAccent(c.hex, darkMode));
	}
	document.documentElement.classList.add(TINT_CLASS);
}

export function getArtHex(): string | null {
	if (art?.hex) return art.hex;
	try {
		const cached = localStorage.getItem('chorus-last-art-accent');
		if (cached) return cached;
	} catch {}
	return null;
}

export function getArtSecondaryHex(): string | null {
	return art?.secondaryHex ?? null;
}

export function getArtPalette(): ArtPaletteInfo | null {
	return art;
}

export function applyArtworkAccent(url: string | undefined | null): void {
	wanted = url ?? '';
	if (!url) {
		if (art) {
			art = null;
			restyle();
		}
		return;
	}
	artworkPalette(url).then((pal) => {
		if (wanted !== url) return;
		if (!pal) {
			if (art) {
				art = null;
				restyle();
			}
			return;
		}
		const hex = pal.primary ?? (pal.lightness < 0.5 ? '#e0e0e0' : '#282828');
		const hsv = hexToHsv(hex);
		const h2 = pal.secondary ? (hexToHsv(pal.secondary)?.h ?? null) : null;
		const satFactor = pal.primary && hsv ? Math.min(1.3, Math.max(0.4, hsv.s / 0.65)) : 0;
		const next: ArtPaletteInfo = {
			h: hsv?.h ?? 0,
			hex,
			h2,
			secondaryHex: pal.secondary,
			sat: satFactor,
			lightness: pal.lightness
		};
		if (art?.hex === next.hex && art?.secondaryHex === next.secondaryHex && art?.sat === next.sat) return;
		art = next;
		if (next.hex) {
			try {
				localStorage.setItem('chorus-last-art-accent', next.hex);
			} catch {}
		}
		restyle();
	});
}

export function refreshArtworkAccent(dark: boolean): void {
	const changed = darkMode !== dark;
	darkMode = dark;
	if (art || (changed && !custom.accent && (theme.id === 'brand' || theme.id === 'default'))) {
		restyle();
	}
}

export function selectBrandTheme(): void {
	custom.accent = null;
	theme.id = 'brand';
	localStorage.setItem(KEY, theme.id);
	persist();
	apply();
}

export function resetAllAppearance(patch: Partial<typeof appearance>): void {
	custom.radius = null;
	custom.accent = null;
	custom.fontSans = null;
	custom.fontHeading = null;
	custom.fontSize = null;
	persist();
	theme.id = 'brand';
	localStorage.setItem(KEY, theme.id);
	Object.assign(appearance, patch);
	localStorage.setItem(APPEARANCE_KEY, JSON.stringify(appearance));
	apply();
}

export function prewarmArtworkAccent(url: string | undefined | null): void {
	if (url) warmAccent(url);
}

function applyMatugenTheme(css: string | null): void {
	let style = document.getElementById(MATUGEN_STYLE_ID) as HTMLStyleElement | null;
	if (!css) {
		style?.remove();
		document.documentElement.classList.remove('matugen-theme');
		apply();
		return;
	}
	if (!style) {
		style = document.createElement('style');
		style.id = MATUGEN_STYLE_ID;
		document.head.prepend(style);
	}
	style.textContent = css;
	document.documentElement.classList.add('matugen-theme');
	apply();
}

let matugenUnlisten: (() => void) | null = null;
let matugenQueue = Promise.resolve();

export function syncMatugen(): Promise<void> {
	matugenQueue = matugenQueue
		.then(async () => {
			if (appearance.matugen && !matugenUnlisten) {
				matugenUnlisten = await onMatugenThemeChanged(applyMatugenTheme);
				await startMatugenWatcher();
				applyMatugenTheme(await getMatugenTheme());
			} else if (!appearance.matugen && matugenUnlisten) {
				matugenUnlisten();
				matugenUnlisten = null;
				await stopMatugenWatcher();
				applyMatugenTheme(null);
			}
		})
		.catch((e) => logUi('error', `Matugen: ${String(e)}`));
	return matugenQueue;
}

export function initTheme(): void {
	const stored = localStorage.getItem(KEY);
	if (stored === 'amoled') {
		appearance.pureBlack = true;
		theme.id = 'brand';
		localStorage.setItem(KEY, 'brand');
	} else if (stored === 'default') {
		theme.id = 'brand';
		localStorage.setItem(KEY, 'brand');
	} else if (stored && PALETTES.some((t) => t.id === stored)) {
		theme.id = stored;
	} else {
		theme.id = 'brand';
	}
	try {
		const saved = JSON.parse(localStorage.getItem(CUSTOM_KEY) ?? '{}');
		for (const k of ['accent', 'fontSans', 'fontHeading'] as const) {
			if (typeof saved?.[k] === 'string') custom[k] = saved[k];
		}
		for (const k of ['radius', 'fontSize'] as const) {
			if (typeof saved?.[k] === 'number') custom[k] = saved[k];
		}
		if (Array.isArray(saved?.fontFiles)) {
			custom.fontFiles = saved.fontFiles.filter((p: unknown) => typeof p === 'string');
		}
	} catch {

	}
	if (stored && stored in LEGACY_ACCENTS) {
		const hex = LEGACY_ACCENTS[stored];
		if (hex && !custom.accent) {
			custom.accent = hex;
			persist();
		}
		localStorage.setItem(KEY, theme.id);
	}
	try {
		const saved = JSON.parse(localStorage.getItem(APPEARANCE_KEY) ?? '{}');
		for (const k of [
			'pureBlack',
			'artworkBackground',
			'blurPlaylistHeader',
			'nowPlayingPill',
			'classicPlayer',
			'coverLyricRomanized',
			'openPlayerOnPlay',
			'emptyClickTogglesPlayer',
			'artworkAccent',
			'fullScreenLyrics',
			'fullScreenQueue',
			'useOsFullscreen',
			'ambientMotion',
			'blurLyrics',
			'visualizerAbsolute',
			'matugen',
			'fullScreenClock',
			'blurWindow',
			'blurUi',
			'smoothScroll',
			'lyricsQueueBlur',
			'reduceBackdropMotion',
			'vinylTonearm',
			'showCodecOnPlayer',
			'lyricsConvertedSyllable',
			'lyricsConvertedSynced',
			'neuralVocalAlignment',
			'romanizationEnabled',
			'romanizeAsMain'
		] as const) {
			if (typeof saved?.[k] === 'boolean') appearance[k] = saved[k];
		}
		if (typeof saved?.blurWindow === 'boolean') {
			appearance.blurWindow = saved.blurWindow;
		} else {
			appearance.blurWindow = true;
		}
		if (
			saved?.fullscreenControlsAutohide === 'auto' ||
			saved?.fullscreenControlsAutohide === 'shown' ||
			saved?.fullscreenControlsAutohide === 'hidden'
		) {
			appearance.fullscreenControlsAutohide = saved.fullscreenControlsAutohide;
		} else if (saved?.fullscreenControlsAutohide === 'never') {
			appearance.fullscreenControlsAutohide = 'shown';
		}
		if (
			saved?.fullScreenPanel === 'artwork' ||
			saved?.fullScreenPanel === 'lyrics' ||
			saved?.fullScreenPanel === 'queue'
		) {
			appearance.fullScreenPanel = saved.fullScreenPanel;
		}
		if (
			saved?.visualizerStyle === 'none' ||
			saved?.visualizerStyle === 'bars' ||
			saved?.visualizerStyle === 'wave' ||
			saved?.visualizerStyle === 'both'
		) {
			appearance.visualizerStyle = saved.visualizerStyle;
		}
		if (saved?.visualizerViews && typeof saved.visualizerViews === 'object') {
			appearance.visualizerViews = {
				artwork: saved.visualizerViews.artwork !== false,
				lyrics: saved.visualizerViews.lyrics !== false,
				queue: saved.visualizerViews.queue !== false
			};
		}

		if (saved?.fullScreenClockSide === 'left' || saved?.fullScreenClockSide === 'right') {
			appearance.fullScreenClockSide = saved.fullScreenClockSide;
		}
		if (['auto', '12', '24'].includes(saved?.fullScreenClockFormat)) {
			appearance.fullScreenClockFormat = saved.fullScreenClockFormat;
		}
		if (saved?.romanizationLanguages && typeof saved.romanizationLanguages === 'object') {
			for (const lang of ROMANIZATION_LANG_KEYS) {
				if (typeof saved.romanizationLanguages[lang] === 'boolean') {
					appearance.romanizationLanguages[lang] = saved.romanizationLanguages[lang];
				}
			}
		}
		if (BACKDROP_STYLES.includes(saved?.backdropStyle)) {
			appearance.backdropStyle = saved.backdropStyle;
		}
		if (typeof saved?.meshIntensity === 'number') {
			appearance.meshIntensity = Math.min(1.6, Math.max(0.6, saved.meshIntensity));
		}
		if (typeof saved?.backdropCrossfadeMs === 'number') {
			appearance.backdropCrossfadeMs = Math.min(1500, Math.max(300, saved.backdropCrossfadeMs));
		}
		if (COVER_ART_STYLES.includes(saved?.coverArtStyle)) {
			appearance.coverArtStyle = saved.coverArtStyle;
		}
		if (SLIDER_STYLES.includes(saved?.sliderStyle)) {
			appearance.sliderStyle = saved.sliderStyle;
		}
		if (MINI_PLAYER_STYLES.includes(saved?.miniPlayerStyle)) {
			appearance.miniPlayerStyle = saved.miniPlayerStyle;
		}
		if (['/', '/search', '/library'].includes(saved?.defaultOpenTab)) {
			appearance.defaultOpenTab = saved.defaultOpenTab;
		}
		if (
			['all', 'playlists', 'albums', 'artists', 'songs', 'local', 'uploads'].includes(
				saved?.defaultLibraryTab
			)
		) {
			appearance.defaultLibraryTab = saved.defaultLibraryTab;
		}
		if (saved?.libraryQuickCards && typeof saved.libraryQuickCards === 'object') {
			appearance.libraryQuickCards = {
				liked: saved.libraryQuickCards.liked !== false,
				downloaded: saved.libraryQuickCards.downloaded !== false,
				exported: saved.libraryQuickCards.exported !== false,
				top: saved.libraryQuickCards.top !== false,
				cached: saved.libraryQuickCards.cached !== false
			};
		}
	} catch {
		
	}
	if (appearance.artworkAccent) {
		try {
			const savedArtHex = localStorage.getItem('chorus-last-art-accent');
			if (savedArtHex) {
				const hsv = hexToHsv(savedArtHex);
				if (hsv) {
					art = { h: hsv.h, hex: savedArtHex };
				}
			}
		} catch {}
	}
	apply();
	if (appearance.matugen) syncMatugen();
	if (custom.fontFiles.length) registerFontFiles();
}

let themeFadeTimer: ReturnType<typeof setTimeout> | undefined;

export function smoothThemeTransition(update: () => void, durationMs = 190): void {
	if (typeof document === 'undefined') {
		update();
		return;
	}
	const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
	if (reduce) {
		update();
		return;
	}
	const root = document.documentElement;
	root.classList.add('theme-fade');
	clearTimeout(themeFadeTimer);
	update();
	themeFadeTimer = setTimeout(() => {
		root.classList.remove('theme-fade');
	}, durationMs);
}

export function toggleThemeWithCircularRipple(
	event: MouseEvent | undefined,
	updateTheme: () => void,
	durationMs = 580
): void {
	const doc = document as any;
	const reduce =
		typeof window !== 'undefined' &&
		window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
	if (!doc.startViewTransition || !event || reduce) {
		updateTheme();
		return;
	}
	const target = event.currentTarget as HTMLElement | null;
	if (!target) {
		updateTheme();
		return;
	}
	const rect = target.getBoundingClientRect();
	const x = rect.left + rect.width / 2;
	const y = rect.top + rect.height / 2;
	const endRadius = Math.hypot(
		Math.max(x, window.innerWidth - x),
		Math.max(y, window.innerHeight - y)
	);

	const root = document.documentElement;
	root.classList.add('theme-switching');

	const transition = doc.startViewTransition(() => {
		updateTheme();
	});

	transition.ready
		.then(() => {
			root.animate(
				{
					clipPath: [
						`circle(0px at ${x}px ${y}px)`,
						`circle(${endRadius}px at ${x}px ${y}px)`
					]
				},
				{
					duration: durationMs,
					easing: 'cubic-bezier(0.32, 0.08, 0.24, 1)',
					pseudoElement: '::view-transition-new(root)'
				}
			);
		})
		.catch(() => {});

	Promise.resolve(transition.finished)
		.catch(() => {})
		.finally(() => {
			root.classList.remove('theme-switching');
		});
}
