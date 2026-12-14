// One job: turn the playing track's cover into an accent colour the rest of the theme can use.
// Used only when "Adapt colors to artwork" is on (theme.svelte.ts).
//
// Grounded in Sonora's circular hue vector accumulation (crates/ui/src/palette.rs):
// 24 circular trigonometric bins (cos, sin) eliminate the 0/360 red-boundary split.
// Lightness-biased scoring w = s * (0.3 + 0.7 * l) ensures illuminated subjects on dark
// covers defeat murky dark backgrounds. Also extracts dual-hue (primary + runner-up) and
// mean whole-image lightness for a true Sonora neutral pivot on monochrome covers.

import { brightness, hexToHsv, hsvToHex, rgbToHex } from './color.ts';

const SIZE = 32;
const TAU = Math.PI * 2;
const BINS = 24;
const MIN_ALPHA = 128;
const MIN_SATURATION = 0.14;
const MIN_LIGHTNESS = 0.10;
const MAX_LIGHTNESS = 0.94;
const MIN_SHARE = 0.01;
const MIN_WEIGHT = 25;
const SECONDARY_SHARE = 0.02;
const SECONDARY_WEIGHT = 10;
const SECONDARY_GAP = 3;
const SECONDARY_HUE = 0.05; // 5% circular hue distance (18 degrees)

export type CoverPalette = {
	primary: string | null;
	secondary: string | null;
	lightness: number;
};

/** Cover URL -> extracted palette */
const paletteCache = new Map<string, CoverPalette | null>();

// How bright an accent has to be, per theme mode, as perceived brightness (`color.ts`).
const TARGET_DARK = 0.65;
const TARGET_LIGHT = 0.39;
const S_MIN = 0.45;
const S_MAX = 0.85;

function rgbToHsl(r: number, g: number, b: number): { h: number; s: number; l: number } {
	const max = Math.max(r, g, b);
	const min = Math.min(r, g, b);
	const l = (max + min) / 2;
	const d = max - min;
	if (d < 1e-5) return { h: 0, s: 0, l };
	const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
	let h = 0;
	if (max === r) h = ((g - b) / d) % 6;
	else if (max === g) h = (b - r) / d + 2;
	else h = (r - g) / d + 4;
	h = ((h * 60) + 360) % 360;
	return { h, s, l };
}

export function hslToHex({ h, s, l }: { h: number; s: number; l: number }): string {
	s = Math.min(1, Math.max(0, s));
	l = Math.min(1, Math.max(0, l));
	const a = s * Math.min(l, 1 - l);
	const f = (n: number) => {
		const k = (n + h / 30) % 12;
		const color = l - a * Math.max(Math.min(k - 3, 9 - k, 1), -1);
		return Math.round(255 * color);
	};
	return rgbToHex(f(0), f(8), f(4));
}

interface Bin {
	weight: number;
	x: number;
	y: number;
	saturation: number;
	lightness: number;
}

function createBin(): Bin {
	return { weight: 0, x: 0, y: 0, saturation: 0, lightness: 0 };
}

function mergeBins(a: Bin, b: Bin): Bin {
	return {
		weight: a.weight + b.weight,
		x: a.x + b.x,
		y: a.y + b.y,
		saturation: a.saturation + b.saturation,
		lightness: a.lightness + b.lightness,
	};
}

function clusterColor(c: Bin): { h: number; s: number; l: number } | null {
	if (c.weight <= 0) return null;
	let angle = Math.atan2(c.y, c.x);
	if (angle < 0) angle += TAU;
	const h = (angle / TAU) * 360;
	const s = Math.min(1, Math.max(0, c.saturation / c.weight));
	const l = Math.min(1, Math.max(0, c.lightness / c.weight));
	return { h, s, l };
}

function score(bins: Bin[], i: number): number {
	const prev = (i + BINS - 1) % BINS;
	const next = (i + 1) % BINS;
	return bins[i].weight + (bins[prev].weight + bins[next].weight) * 0.5;
}

/**
 * Sonora circular hue vector algorithm:
 * Aggregates pixels into 24 circular trigonometric bins and extracts both dominant and runner-up hues.
 */
export function pickPalette(data: Uint8ClampedArray): CoverPalette {
	if (!data || data.length === 0) {
		return { primary: null, secondary: null, lightness: 0 };
	}

	const bins = Array.from({ length: BINS }, createBin);
	let sampled = 0;
	let lightnessSum = 0;

	for (let i = 0; i < data.length; i += 4) {
		const a = data[i + 3];
		if (a < MIN_ALPHA) continue;
		sampled += 1;

		const r = data[i] / 255;
		const g = data[i + 1] / 255;
		const b = data[i + 2] / 255;
		const { h, s, l } = rgbToHsl(r, g, b);
		lightnessSum += l;

		if (s < MIN_SATURATION || l < MIN_LIGHTNESS || l > MAX_LIGHTNESS) {
			continue;
		}

		const index = Math.min(BINS - 1, Math.floor((h / 360) * BINS));
		// On a dark cover the little light colour is the accent, not the
		// black around it: weight lifts with lightness so highlights win.
		const weight = s * (0.3 + 0.7 * l);
		const angle = (h / 360) * TAU;

		bins[index].weight += weight;
		bins[index].x += Math.cos(angle) * weight;
		bins[index].y += Math.sin(angle) * weight;
		bins[index].saturation += s * weight;
		bins[index].lightness += l * weight;
	}

	const meanLightness = sampled > 0 ? lightnessSum / sampled : 0;

	// Peak dominant bin
	let peak = -1;
	let peakScore = -1;
	for (let i = 0; i < BINS; i++) {
		const sc = score(bins, i);
		if (sc > peakScore) {
			peakScore = sc;
			peak = i;
		}
	}

	if (peak === -1 || peakScore < Math.max(sampled * MIN_SHARE, MIN_WEIGHT)) {
		return { primary: null, secondary: null, lightness: meanLightness };
	}

	// 3-bin cluster smoothing
	let cluster = { ...bins[peak] };
	cluster = mergeBins(cluster, bins[(peak + BINS - 1) % BINS]);
	cluster = mergeBins(cluster, bins[(peak + 1) % BINS]);
	const primaryHsl = clusterColor(cluster);
	const primaryHex = primaryHsl ? hslToHex(primaryHsl) : null;

	// Runner-up secondary hue
	let runner = -1;
	let runnerScore = -1;
	for (let i = 0; i < BINS; i++) {
		const diff = Math.abs(i - peak);
		const gap = Math.min(diff, BINS - diff);
		const sc = score(bins, i);
		if (gap >= SECONDARY_GAP && sc >= Math.max(sampled * SECONDARY_SHARE, SECONDARY_WEIGHT)) {
			if (sc > runnerScore) {
				runnerScore = sc;
				runner = i;
			}
		}
	}

	let secondaryHex: string | null = null;
	if (runner !== -1 && primaryHsl) {
		let runnerCluster = { ...bins[runner] };
		runnerCluster = mergeBins(runnerCluster, bins[(runner + BINS - 1) % BINS]);
		runnerCluster = mergeBins(runnerCluster, bins[(runner + 1) % BINS]);
		const secondaryHsl = clusterColor(runnerCluster);
		if (secondaryHsl) {
			const hueDiff = Math.abs(secondaryHsl.h - primaryHsl.h) / 360;
			const circularHueDiff = Math.min(hueDiff, 1 - hueDiff);
			if (circularHueDiff >= SECONDARY_HUE) {
				secondaryHex = hslToHex(secondaryHsl);
			}
		}
	}

	return {
		primary: primaryHex,
		secondary: secondaryHex,
		lightness: meanLightness,
	};
}

/**
 * Pulls the cover's raw color to the target brightness needed by the active theme mode.
 * On monochrome/greyscale artwork (s < 0.08), uses Sonora's NEUTRAL_PIVOT = 0.5.
 */
export function toAccent(hex: string, dark: boolean): string {
	const hsv = hexToHsv(hex);
	if (!hsv) return hex;
	const target = dark ? TARGET_DARK : TARGET_LIGHT;
	if (hsv.s < 0.08) {
		// Monochrome / greyscale cover: Sonora NEUTRAL_PIVOT = 0.5
		const isDarkCover = hsv.v < 0.5;
		const v = isDarkCover ? (dark ? 0.88 : 0.20) : (dark ? 0.80 : 0.16);
		return hsvToHex({ h: 0, s: 0, v });
	}
	const at = (s: number, v: number) => brightness(hsvToHex({ h: hsv.h, s, v }));
	let s = Math.min(S_MAX, Math.max(S_MIN, hsv.s));
	if (at(s, 1) < target) {
		let lo = 0;
		let hi = s;
		for (let i = 0; i < 12; i++) {
			const mid = (lo + hi) / 2;
			if (at(mid, 1) < target) hi = mid;
			else lo = mid;
		}
		s = lo;
	}
	const full = at(s, 1);
	return hsvToHex({ h: hsv.h, s, v: full ? Math.min(1, target / full) : 1 });
}

/**
 * Winning primary accent of an RGBA buffer, or neutral pivot for greyscale art.
 * Returns `null` only when buffer is empty or unreadable.
 */
export function pickAccent(data: Uint8ClampedArray): string | null {
	if (!data || data.length === 0) return null;
	const pal = pickPalette(data);
	if (pal.primary) return pal.primary;
	// Sonora neutral pivot for greyscale artwork:
	const val = Math.round((pal.lightness < 0.5 ? 0.88 : 0.22) * 255);
	return rgbToHex(val, val, val);
}

/**
 * Full palette (primary + secondary + lightness) for a cover URL.
 */
export async function artworkPalette(url: string): Promise<CoverPalette | null> {
	const hit = paletteCache.get(url);
	if (hit !== undefined) {
		// Refresh LRU order.
		paletteCache.delete(url);
		paletteCache.set(url, hit);
		return hit;
	}
	const palette = await readPalette(url);
	if (paletteCache.size >= 500) {
		const oldest = paletteCache.keys().next().value;
		if (oldest !== undefined) paletteCache.delete(oldest);
	}
	paletteCache.set(url, palette);
	return palette;
}

/**
 * Primary accent for a cover URL, or `null` if it cannot be read.
 */
export async function artworkAccent(url: string): Promise<string | null> {
	const pal = await artworkPalette(url);
	if (!pal) return null;
	if (pal.primary) return pal.primary;
	const val = Math.round((pal.lightness < 0.5 ? 0.88 : 0.22) * 255);
	return rgbToHex(val, val, val);
}

/**
 * Decode a cover before anything needs its colour, so the track change itself pays for nothing.
 */
export function warmAccent(url: string): void {
	if (paletteCache.has(url)) return;
	const run = () => artworkPalette(url);
	if ('requestIdleCallback' in window) requestIdleCallback(run, { timeout: 2000 });
	else setTimeout(run, 500);
}

let scratch: CanvasRenderingContext2D | null | undefined;
function scratchCtx(): CanvasRenderingContext2D | null {
	if (scratch === undefined) {
		const c = document.createElement('canvas');
		c.width = c.height = SIZE;
		scratch = c.getContext('2d', { willReadFrequently: true });
	}
	return scratch;
}

async function readPalette(url: string): Promise<CoverPalette | null> {
	try {
		const img = new Image();
		img.crossOrigin = 'anonymous';
		img.src = url;
		await img.decode();
		const ctx = scratchCtx();
		if (!ctx) return null;
		ctx.drawImage(img, 0, 0, SIZE, SIZE);
		return pickPalette(ctx.getImageData(0, 0, SIZE, SIZE).data);
	} catch {
		return null;
	}
}
