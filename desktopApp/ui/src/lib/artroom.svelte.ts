// The playing cover as light for the room it is shown in: its own colour, and a blurred wash of it.
// Full screen mode and the player view paint both as their backdrop, and share the bakes below, so
// opening one from the other costs nothing.
//
// PERFORMANCE: the wash is baked ONCE per track into a small canvas and then upscaled by CSS. A live
// `filter: blur()` on a full-screen element is re-run for the damaged region on every repaint,
// which is what made full screen mode crawl; a bitmap upscale is something the compositor does for
// free. Depth comes from radial gradients, which are painted fills and cost nothing.
import { artworkPalette, type CoverPalette } from './artcolor';
import { hexToHsv } from './color';
import { playback } from './player.svelte';
import { thumb } from './thumb';
import { blur, saturate } from './wash';

// Same CORS story as artcolor: googleusercontent and ytimg send `access-control-allow-origin: *`,
// and a host that doesn't taints the canvas, throws on toDataURL, and lands in the same `null`.
// Bounded: insertion-order eviction, the house pattern from `pagecache.ts`. A long listening
// session is exactly the case that used to keep one base64 PNG (and the CSS image resource WebKit
// decodes from it) per cover for the life of the view.
const MAX_WASHES = 8;
type Wash = { url: string; lo: number; hi: number };
const washes = new Map<string, Wash>();

// 160px square, blurred at 28px. The size matters in both directions: too small (an earlier
// version used 48) and the upscale to a 1080p-plus screen is 40x, where bilinear interpolation
// draws its own diamond pattern over whatever the cover was; too big and the one-time blur
// starts to cost something. At 160 the source is already smooth, so the upscale has nothing to
// invent. Saturation goes up in the same pass because a heavy blur averages colour away.
// PNG, not JPEG: at this size lossless costs a few KB, and JPEG's 8x8 blocks on a 160px buffer
// arrive on screen as 8x8 *tiles* once CSS has stretched them across the window.
const WASH = 160;
const WASH_BLUR = 28;
async function bake(url: string): Promise<Wash | null> {
	try {
		const img = new Image();
		img.crossOrigin = 'anonymous';
		img.src = url;
		await img.decode();
		const canvas = document.createElement('canvas');
		canvas.width = canvas.height = WASH;
		const ctx = canvas.getContext('2d');
		if (!ctx) return null;
		ctx.imageSmoothingQuality = 'high';
		ctx.drawImage(img, 0, 0, WASH, WASH);
		const data = ctx.getImageData(0, 0, WASH, WASH);
		blur(data.data, WASH, WASH_BLUR);
		const { lo, hi } = saturate(data.data, 1.5);
		ctx.putImageData(data, 0, 0);
		return { url: canvas.toDataURL('image/png'), lo, hi };
	} catch {
		return null; // offline, 404, throttled, tainted: the mesh is the backdrop on its own
	}
}

/** Pre-bake a 400px cover wash during idle time so track switches paint on frame 0. */
export function prewarmWash(url: string | undefined): void {
	if (!url || washes.has(url)) return;
	const run = async () => {
		if (washes.has(url)) return;
		const baked = await bake(url);
		if (!baked) return;
		if (washes.size >= MAX_WASHES && !washes.has(url)) {
			const oldest = washes.keys().next().value;
			if (oldest !== undefined) washes.delete(oldest);
		}
		washes.set(url, baked);
	};
	if ('requestIdleCallback' in window) requestIdleCallback(() => void run(), { timeout: 2000 });
	else setTimeout(() => void run(), 500);
}

/** Follows the playing track for as long as the calling component lives (call it during init).
 *  While `on` is false nothing is read or baked, and the room is the theme's own hue. */
export function artRoom(on: () => boolean = () => true) {
	// The cover's palette, read here directly rather than through the "adapt colors to artwork"
	// setting: that setting repaints the whole app, this is one view lit by one album.
	let palette = $state<CoverPalette | null>(null);
	$effect(() => {
		const url = on() ? thumb(playback.now?.thumbnail, 120) : undefined;
		if (!url) {
			palette = null;
			return;
		}
		let alive = true;
		artworkPalette(url).then((pal) => {
			if (alive) palette = pal;
		});
		return () => {
			alive = false;
		};
	});

	let wash = $state<Wash | null>(null);
	$effect(() => {
		const url = on() ? thumb(playback.now?.thumbnail, 400) : undefined;
		if (!url) {
			wash = null;
			return;
		}
		const hit = washes.get(url);
		if (hit !== undefined) {
			wash = hit;
			return;
		}
		let alive = true;
		bake(url).then((baked) => {
			if (!alive || !baked) return;
			if (washes.size >= MAX_WASHES && !washes.has(url)) {
				const oldest = washes.keys().next().value;
				if (oldest !== undefined) washes.delete(oldest);
			}
			washes.set(url, baked);
			wash = baked;
		});
		return () => {
			alive = false;
		};
	});

	// Primary and secondary hues for authentic multi-point ambient room lighting
	const primaryHue = $derived(
		palette?.primary ? (hexToHsv(palette.primary)?.h ?? null) : null
	);
	const secondaryHue = $derived(
		palette?.secondary ? (hexToHsv(palette.secondary)?.h ?? null) : null
	);

	// Three blobs off the cover's actual color families: when a secondary hue exists (Sonora
	// dual-hue model), blob 2 wears the actual secondary hue rather than a synthetic +30 deg offset.
	const mesh = $derived.by(() => {
		const h1 = primaryHue ?? 265;
		const h2 = secondaryHue ?? ((h1 + 35) % 360);
		const h3 = (h1 - 32 + 360) % 360;
		return [
			`radial-gradient(75% 70% at 30% 35%, hsl(${h1} 55% 42% / 0.22), transparent 75%)`,
			`radial-gradient(65% 60% at 75% 65%, hsl(${h2} 50% 38% / 0.18), transparent 75%)`,
			`radial-gradient(60% 55% at 60% 20%, hsl(${h3} 45% 44% / 0.14), transparent 75%)`
		].join(',');
	});
	// The light the cover sits in. A radial gradient, deliberately: this is the shape a big soft
	// box-shadow would draw, at no filter cost.
	const glow = $derived(
		`radial-gradient(closest-side, hsl(${primaryHue ?? 265} 75% 52% / 0.45), transparent)`
	);

	// How strong the wash may be before text over it stops reading. On a dark theme its brightest
	// spot may lift the room to about 20% grey at most, on a light one its darkest may pull it down
	// to about 85%. A dim cover on a dark theme keeps the view's own cap, a white one drops to a
	// tint, and the other way round on a light theme. Each view takes `min(its cap, var)` per mode,
	// so the light/dark split stays in its markup.
	// ponytail: 0.2 and 0.15 hold dim lyric lines near 3:1 over the worst cover in the default
	// themes; raise them if the washes look too faint, lower them if a theme's dim lines stop reading.
	const washVars = $derived.by(() => {
		const fit = (room: number, over: number) =>
			Math.min(1, room / Math.max(over, 0.01)).toFixed(3);
		return `--wash-dark:${fit(0.2, wash?.hi ?? 0)};--wash-light:${fit(0.15, 1 - (wash?.lo ?? 1))}`;
	});

	return {
		/** The baked wash as a data URL, or null until it is ready (or if the cover can't be read). */
		get wash() {
			return wash?.url ?? null;
		},
		/** `--wash-dark` / `--wash-light`: the most opacity the wash can take on each kind of theme. */
		get washVars() {
			return washVars;
		},
		get mesh() {
			return mesh;
		},
		get glow() {
			return glow;
		}
	};
}
