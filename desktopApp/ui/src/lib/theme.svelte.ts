// The theme presets, selected from one picker and persisted to localStorage (a pure UI preference,
// no backend round-trip). Each is a full token set (background, card, sidebar, radius, …) for light
// AND dark, defined as a `.theme-<id>` class in layout.css and applied by toggling that class on
// <html>. 'default' is the exception: its tokens are the :root/.dark block itself, so `theme-default`
// is on <html> with no rule behind it.
//
// There used to be a second kind, five accent presets that only overrode --primary/--accent. The
// Primary Accent picker below does that with every colour instead of five, so they are gone (see
// LEGACY_ACCENTS for what happens to a stored one).
//
// On top of whichever preset is selected sits the *custom* layer (accent colour, background tint,
// roundness, fonts). It's inline styles too, applied after the preset, so it wins over the class
// and survives switching presets. Anything the user hasn't touched stays null and the preset shows
// through — the customization is a set of overrides, not a rival theme to maintain.

import { tick } from 'svelte';
import { convertFileSrc, invoke } from '@tauri-apps/api/core';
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

// Picker swatches matching Chorus-Music
export const THEMES = PALETTES.map((p) => ({ id: p.id, label: p.nameKey, color: p.seedColor }));

// A removed accent preset falls back to the default palette, carrying its colour over as a custom
// accent so someone who picked Blue stays blue. Rose was the default palette's own colour, so it
// carries nothing over. Hex, because that is what the custom accent layer stores.
const LEGACY_ACCENTS: Record<string, string | null> = {
	rose: null,
	blue: '#1a4eda',
	lime: '#85cc23',
	purple: '#9336ea',
	teal: '#54e9d2'
};

/** Font stacks bundled with the app (imported in layout.css). "System" needs no download. */
export const FONTS: { label: string; value: string }[] = [
	{ label: 'Oxanium', value: "'Oxanium Variable', sans-serif" },
	{ label: 'IBM Plex Sans', value: "'IBM Plex Sans Variable', sans-serif" },
	{ label: 'Montserrat', value: "'Montserrat Variable', sans-serif" },
	{ label: 'Outfit', value: "'Outfit Variable', sans-serif" },
	{ label: 'DM Sans', value: "'DM Sans Variable', sans-serif" },
	{ label: 'Google Sans', value: "'Google Sans Variable', sans-serif" },
	{ label: 'System', value: 'ui-sans-serif, system-ui, sans-serif' }
];

/** The custom layer. `null` = untouched, so the selected preset decides. */
export type Custom = {
	accent: string | null; // hex
	radius: number | null; // rem
	fontSans: string | null; // a CSS font-family value
	fontHeading: string | null;
	fontSize: number | null; // base font size in px
	// Font files the user loaded from disk, by absolute path. Not an override — a small library that
	// both font rows can then choose from, which is why `resetCustom` leaves it alone.
	fontFiles: string[];
};

const KEY = 'primary-theme';
const CUSTOM_KEY = 'custom-theme';
const APPEARANCE_KEY = 'appearance';
/** Set on <html> while the artwork tint is live; the fill rules in layout.css hang off it. */
const TINT_CLASS = 'art-tint';
const MATUGEN_STYLE_ID = 'chorusdeck-matugen';
const ACCENT_VARS = ['--primary', '--primary-foreground', '--accent', '--accent-foreground'];
const CUSTOM_VARS = ['--radius', '--font-sans', '--font-heading'];
// Same two neutrals the preset accent themes pick between.
const ON_DARK = 'oklch(0.985 0 0)';
const ON_LIGHT = 'oklch(0.205 0 0)';

/** Reactive current selection, so the picker reflects it. */
export const theme = $state<{ id: ThemeId }>({ id: 'brand' });
export const custom = $state<Custom>({
	accent: null,
	radius: null,
	fontSans: null,
	fontHeading: null,
	fontSize: null,
	fontFiles: []
});

/** Enhanced lyrics' tuning (#591), what each reset icon in its settings card puts back. */
export const LYRICS_DEFAULTS = {
	enhancedLyricsLineSync: false,
	lyricsAnim: 'bounce' as LyricsAnim,
	lyricsStyle: 'feather' as LyricsStyle,
	lyricsAnimStrength: 100
};

/**
 * Looks the UI reads directly rather than through a CSS token. Same store and same reasoning as
 * the theme above (a pure UI preference, no backend round-trip), which also means a component can
 * read it during its first render instead of flashing the default while a command round-trips.
 */
export const appearance = $state({
	/** Pure black (AMOLED) background mode for dark theme. */
	pureBlack: true,
	/** Blur the playing track's artwork behind the now-playing view. */
	artworkBackground: true,
	/** Blur the cover behind a playlist's header. Sharp, a square cover stretched to the page's
	 *  width is often too small for it and shows its pixels (#461). */
	blurPlaylistHeader: false,
	/** The "Now playing" pill a list floats over its rows while the playing one is off screen, in
	 *  the queue and on a playlist (#366). Off for whoever finds it in the way. */
	nowPlayingPill: true,
	/** The original now-playing view, before the redesign (title and album under the picture, a
	 *  lit backdrop, a full-height queue/lyrics column) became the default. A new key rather than
	 *  `stagePlayer` flipped: that one was saved as `false` for everyone, so a new default would
	 *  never have reached them. */
	classicPlayer: false,
	/** The new layout's line under the cover reads in its romanization instead of the original
	 *  script. Apart from the lyrics tab's Romanized switch: that one adds a reading under each line,
	 *  this one swaps a line that only has room for one. */
	coverLyricRomanized: false,
	/** Starting playback opens the now-playing view. Off, it plays and leaves you where you are (#64). */
	openPlayerOnPlay: true,
	/** A click on empty player-bar space toggles the now-playing view, and one around the artwork
	 *  closes it (#302). Off, only the buttons and shortcuts do, for whoever trips it by accident. */
	emptyClickTogglesPlayer: true,
	/** Take the accent colour from the playing track's cover, crossfading on each change. */
	artworkAccent: true,
	/** Full screen mode's second and third columns (#297). Sticky, like every view toggle. */
	fullScreenLyrics: true,
	fullScreenQueue: false,
	fullScreenPanel: 'lyrics' as 'artwork' | 'lyrics' | 'queue',
	/** Full screen controls auto-hide policy ('auto' = 3.5s calm, 'shown' = always visible, 'hidden' = always hidden). */
	fullscreenControlsAutohide: 'auto' as 'auto' | 'shown' | 'hidden',
	/** Enter native OS fullscreen when opening Full Screen Mode. */
	useOsFullscreen: true,
	/** Subtle drift animation on the fullscreen ambient backdrop. */
	ambientMotion: false,
	/** Progressively blur inactive lyric lines in Full Screen Mode. */
	blurLyrics: true,
	/** Full screen bottom audio visualizer style. */
	visualizerStyle: 'wave' as 'none' | 'bars' | 'wave' | 'both',
	/** Which full screen views display the visualizer. */
	visualizerViews: { artwork: true, lyrics: true, queue: true },
	/** Keep visualizer amplitude independent of the volume slider. */
	visualizerAbsolute: false,
	/** Derive the whole palette from Matugen. Off by default. */
	matugen: false,
	/** Full screen mode: a small clock in a top corner, for a screen that hides the system clock. */
	fullScreenClock: false,
	fullScreenClockSide: 'right' as 'left' | 'right',
	fullScreenClockFormat: 'auto' as 'auto' | '12' | '24',
	enhancedLyrics: false,
	/** Native desktop blur behind translucent window (Acrylic/Blur on Windows, NSVisualEffectView on macOS). Default true like Sonora. */
	blurWindow: true,
	/** In-app frosted glass blur effects (backdrop-filter: blur). */
	blurUi: true,
	/** Smooth scrolling momentum and animations across the application. Default true. */
	smoothScroll: true,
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

export type LyricsAnim = 'bounce' | 'float' | 'wave' | 'pop' | 'slide' | 'none';
export type LyricsStyle = 'feather' | 'accent' | 'crisp' | 'word';
export const LYRICS_ANIMS: LyricsAnim[] = ['bounce', 'float', 'wave', 'pop', 'slide', 'none'];
export const LYRICS_STYLES: LyricsStyle[] = ['feather', 'accent', 'crisp', 'word'];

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

/**
 * What the tokens resolve to *after* the preset and the overrides are applied. The controls read
 * this so their starting position is wherever the current theme actually sits, instead of a
 * hardcoded default that goes stale the moment a preset moves it.
 */
export const effective = $state({
	hue: 326,
	radius: 0.45,
	accent: '#000000',
	fontSans: '',
	fontHeading: '',
	fontSize: 13
});

/**
 * oklch/oklab/rgb/anything CSS -> hex. Painted and read back rather than taken from `fillStyle`,
 * which WebKitGTK hands straight back in whatever space it was given: reading the string only ever
 * worked for the hex accents, so every palette theme's picker opened on black. It matters more now
 * that `--primary` is a registered property (layout.css) and therefore computes to `oklab()` even
 * when it was written as a hex. '#000000' if the colour won't parse, same as before.
 */
let scratch: CanvasRenderingContext2D | null | undefined;
function toHex(color: string): string {
	// One scratch canvas, reused. A fresh 2D context per call is a native allocation the JS heap
	// measurement cannot see, and this runs on most track changes (via `applyArtworkAccent`).
	if (scratch === undefined) {
		const c = document.createElement('canvas');
		c.width = c.height = 1;
		scratch = c.getContext('2d', { willReadFrequently: true });
	}
	const ctx = scratch;
	if (!ctx) return '#000000';
	ctx.fillStyle = '#000000'; // stays, if the engine can't parse what comes next
	ctx.fillStyle = color;
	ctx.fillRect(0, 0, 1, 1);
	const [r, g, b] = ctx.getImageData(0, 0, 1, 1).data;
	return rgbToHex(r, g, b);
}

/**
 * Re-read the tokens. Called after every apply, and by the settings modal on open: toggling
 * light/dark doesn't route through here, and a palette's --primary differs between the two.
 */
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
	// Reset first, so switching palettes (or clearing a custom override) never leaves the previous
	// choice's inline vars or class behind.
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

	// Active palette or custom accent
	const pal = PALETTES.find((p) => p.id === theme.id) ?? PALETTES[0];
	const isDark = darkMode;
	const defaultBrandColor = isDark ? DEFAULT_BRAND_COLOR_DARK : DEFAULT_BRAND_COLOR_LIGHT;

	// When artworkAccent is enabled, avoid flashing the custom color palette on startup before artwork resolves
	const shouldSuppressCustomOnStartup = appearance.artworkAccent && !art && (custom.accent !== null || (pal.id !== 'brand' && pal.id !== 'default'));
	const activeColor = shouldSuppressCustomOnStartup
		? defaultBrandColor
		: (custom.accent
			? custom.accent
			: pal.id === 'brand' || pal.id === 'default'
				? defaultBrandColor
				: pal.seedColor);

	// The Matugen palette brings its own accent (its stylesheet sets it), so the custom one steps aside.
	const matugenActive = appearance.matugen && document.getElementById(MATUGEN_STYLE_ID)?.textContent?.trim();
	if (!matugenActive) setAccentVars(activeColor);
	// Last, so the artwork wins while it's on and the user's own theme is back the moment it isn't.
	if (art) setArtVars(art);

	if (custom.radius !== null) root.style.setProperty('--radius', `${custom.radius}rem`);
	if (custom.fontSans) root.style.setProperty('--font-sans', custom.fontSans);
	if (custom.fontHeading) root.style.setProperty('--font-heading', custom.fontHeading);
	if (custom.fontSize !== null) root.style.fontSize = `${custom.fontSize}px`;
	else root.style.removeProperty('font-size');

	// Window transparency attribute and UI frosted blur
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

/** Drops the overrides. Loaded font *files* stay: they're assets, not a setting. */
export function resetCustom(): void {
	setCustom({ accent: null, radius: null, fontSans: null, fontHeading: null, fontSize: null });
}

/** True when nothing is overridden, so the UI can disable the reset. */
export function isDefaultCustom(): boolean {
	return (
		(theme.id === 'brand' || theme.id === 'default') &&
		appearance.pureBlack &&
		appearance.artworkAccent &&
		appearance.artworkBackground &&
		!appearance.blurPlaylistHeader &&
		appearance.nowPlayingPill &&
		!appearance.classicPlayer &&
		!appearance.coverLyricRomanized &&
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
		!appearance.enhancedLyrics &&
		appearance.blurWindow &&
		appearance.blurUi &&
		appearance.smoothScroll &&
		zoom.level === 1 &&
		!custom.accent &&
		custom.radius === null &&
		!custom.fontSans &&
		!custom.fontHeading &&
		custom.fontSize === null
	);
}

// --- Font files loaded from disk -------------------------------------------------------------
// Each file becomes an @font-face keyed on its filename, so it shows up in both font dropdowns
// like a bundled family. Only the path is stored: re-reading the file each launch keeps a 4 MB
// variable font out of localStorage, at the cost of the entry going dead if the file moves.

const FONT_STYLE_ID = 'custom-font-files';

/** Family name for a loaded file: its base name, minus extension and anything CSS-unsafe. */
export function fileFamily(path: string): string {
	const base = path.split(/[\\/]/).pop() ?? path;
	// ponytail: two files with the same name collide on one family — last one registered wins.
	return base.replace(/\.[^.]+$/, '').replace(/[^\w \-]/g, '').trim() || 'Custom font';
}

/** Loaded files as font-dropdown entries, so they sit alongside the bundled ones. */
export function fileFonts(): { label: string; value: string }[] {
	return custom.fontFiles.map((p) => ({
		label: fileFamily(p),
		value: `'${fileFamily(p)}', sans-serif`
	}));
}

/** Drop a path from the library, and clear any font row still pointing at its family. */
function forget(path: string): void {
	custom.fontFiles = custom.fontFiles.filter((p) => p !== path);
	const gone = `'${fileFamily(path)}', sans-serif`;
	if (custom.fontSans === gone) custom.fontSans = null;
	if (custom.fontHeading === gone) custom.fontHeading = null;
}

/**
 * (Re)build the `@font-face` rules, and forget any file that has since been deleted or moved —
 * the grant is what tells us, since it checks the file exists. Without the pruning, a font that is
 * no longer on disk keeps its dropdown entry and its row keeps *claiming* to use it while the app
 * silently renders the fallback. Runs at startup and whenever the settings modal opens.
 */
export async function registerFontFiles(): Promise<void> {
	const rules: string[] = [];
	const missing: string[] = [];
	for (const path of custom.fontFiles) {
		try {
			// Grant the URL before the rule exists: a font that 403s once is never retried.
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
		apply(); // a row that pointed at a missing font falls back to the preset's, visibly
	}
	let el = document.getElementById(FONT_STYLE_ID);
	if (!el) {
		el = document.createElement('style');
		el.id = FONT_STYLE_ID;
		document.head.append(el);
	}
	el.textContent = rules.join('\n');
}

/** Load a font file the user picked. Throws (for the caller to report) if it can't be granted. */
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

/** First family in a font stack, unquoted — what the UI shows and matches on. */
export function familyName(stack: string): string {
	return (stack.split(',')[0] ?? '').replace(/["']/g, '').trim();
}

/**
 * Is this font family installed? Renders a string in it and compares the width against a fallback.
 * ponytail: a custom font that happens to measure exactly like monospace reads as missing. It's a
 * hint next to the input, not a gate — the font is applied either way.
 */
export function fontAvailable(name: string): boolean {
	const ctx = document.createElement('canvas').getContext('2d');
	if (!ctx || !name.trim()) return true;
	const probe = 'mmmmmmmmmmlli';
	ctx.font = '72px monospace';
	const base = ctx.measureText(probe).width;
	ctx.font = `72px "${name}", monospace`;
	return ctx.measureText(probe).width !== base;
}

// --- Artwork colours --------------------------------------------------------------------------
// The playing cover's colour, layered on top of the preset and the custom accent, so switching it
// off puts the user's own theme straight back. Not persisted: it's derived from whatever is
// playing, and the next track overwrites it.
//
// Two things come out of one colour: the accent quartet (inline vars, as everywhere else) and
// --art-h, the hue the fill rules in layout.css are derived from.
//
// Only fills are tinted. Tinting text and borders too is what made the app unusable after a night
// of playback (#217): a root custom property invalidates every element that inherits it, and
// repainting every text run in a new colour cost ~20 MB per track change that WebKitGTK never gave
// back. Measurements are in the `--- Artwork tint ---` comment in layout.css.
//
// The accent changes in one step. It used to crossfade (first a requestAnimationFrame loop, then a
// CSS transition over @property-registered vars), and both spent whole-document restyles on a
// decoration: see the comment where those registrations used to be in layout.css.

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
// Light or dark, as mode-watcher reports it. Not read off the `.dark` class: mode-watcher flips that
// a frame after `mode.current` changes, so a re-band on the toggle read the old mode and gave light
// mode the dark accent and dark mode the light one until the next track.
let darkMode = false;

// The window can be closed to the tray with playback carrying on, and WebKitGTK does not tell the
// page (`document.visibilityState` stays "visible"), so Rust does: `ui-visible`, from tray.rs.
// Restyling the document for a window nobody can see is not just wasted work: the web process
// holds on to every one of those restyles until the window is mapped again, so a night in the tray
// grows unbounded and then hands it all back the moment the user opens the app.
let uiVisible = true;
let restyleWanted = false;

/** Skip the artwork restyle while the window is hidden; run the last one when it comes back. */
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

/**
 * Push the current artwork colour into the accent vars and the tint hue. The cover's colour is
 * stored raw and banded here, so the light/dark decision is re-made on every apply instead of being
 * frozen into the cache at decode time (#137).
 * Also exports dual-hue (--art-h, --art-h2, --art-secondary) and dynamic saturation (--art-sat).
 */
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

/**
 * Point the theme at a cover URL. `null`/undefined (setting off, nothing playing) drops the layer
 * immediately. An unreadable cover drops it too once decoded: keeping the last
 * track's colour paints this one in a cover it doesn't have (#522).
 */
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
		if (wanted !== url) return; // a faster track change already won
		if (!pal) {
			if (art) {
				art = null;
				restyle();
			}
			return;
		}
		// Sonora neutral pivot: monochrome covers (pal.primary == null) pick crisp light/dark neutrals based on lightness
		const hex = pal.primary ?? (pal.lightness < 0.5 ? '#e0e0e0' : '#282828');
		const hsv = hexToHsv(hex);
		const h2 = pal.secondary ? (hexToHsv(pal.secondary)?.h ?? null) : null;
		// Sonora wash saturation: scale relative to baseline 0.65; for greyscale albums with no primary, sat is 0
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
		restyle(); // through the normal path, so `effective` and the pickers agree
	});
}

/** Re-band the artwork accent or brand primary after a light/dark flip. */
export function refreshArtworkAccent(dark: boolean): void {
	const changed = darkMode !== dark;
	darkMode = dark;
	if (art || (changed && !custom.accent && (theme.id === 'brand' || theme.id === 'default'))) {
		restyle();
	}
}

/** Batch-clear custom accent and switch to the brand palette in a single apply pass. */
export function selectBrandTheme(): void {
	custom.accent = null;
	theme.id = 'brand';
	localStorage.setItem(KEY, theme.id);
	persist();
	apply();
}

/** Reset theme, custom overrides, and appearance patch in a single apply pass. */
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

/** Decode a cover the user is about to hear, so its colour is ready the instant the track flips. */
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

/** Start or stop following the Matugen file to match the switch. Queued, so a fast off/on can't interleave. */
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

/** Apply the stored theme + customization on startup (defaults to the default palette, no overrides). */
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
		// Only keys we know about, only the shape we expect: a hand-edited or older localStorage
		// entry must not be able to write arbitrary properties into the inline style.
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
		// unparseable — start clean
	}
	if (stored && stored in LEGACY_ACCENTS) {
		const hex = LEGACY_ACCENTS[stored];
		if (hex && !custom.accent) {
			custom.accent = hex;
			persist();
		}
		localStorage.setItem(KEY, theme.id); // migrated once, not on every launch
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
			'enhancedLyrics',
			'enhancedLyricsLineSync',
			'blurWindow',
			'blurUi',
			'smoothScroll'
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
		// Not booleans, so they are not in the list above: one value each, checked on its own.
		if (saved?.fullScreenClockSide === 'left' || saved?.fullScreenClockSide === 'right') {
			appearance.fullScreenClockSide = saved.fullScreenClockSide;
		}
		if (['auto', '12', '24'].includes(saved?.fullScreenClockFormat)) {
			appearance.fullScreenClockFormat = saved.fullScreenClockFormat;
		}
		if (LYRICS_ANIMS.includes(saved?.lyricsAnim)) appearance.lyricsAnim = saved.lyricsAnim;
		if (LYRICS_STYLES.includes(saved?.lyricsStyle)) appearance.lyricsStyle = saved.lyricsStyle;
		if (typeof saved?.lyricsAnimStrength === 'number') {
			appearance.lyricsAnimStrength = Math.min(200, Math.max(25, saved.lyricsAnimStrength));
		}
	} catch {
		// unparseable — keep the defaults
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
	// Async (each file needs its URL granted first), so the app paints in the fallback font for a
	// frame or two before a loaded font swaps in.
	if (custom.fontFiles.length) registerFontFiles();
}

let themeFadeTimer: ReturnType<typeof setTimeout> | undefined;

/** Smoothly crossfade whole-app theme surface changes (AMOLED, artwork accent, etc.) without freezing switches. */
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

/**
 * Cozy UI Section 5: Bidirectional circular reveal theme transition engine.
 * Animates an expanding circular clip-path mask from the toggle button across the entire viewport.
 */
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
