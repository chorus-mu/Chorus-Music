<script lang="ts">
	// 5 drifting blobs drawn at 1/4 resolution with 24 concentric discs per blob,
	// exponential 0.8s RGB palette wash on track changes, 0.55 darkening baked into channels,
	// and a 512x512 dither tile to prevent 8-bit gradient banding.
	import { onMount } from 'svelte';
	import { artworkPalette, type CoverPalette } from '$lib/artcolor';
	import { hexToHsv } from '$lib/color';
	import { reducedMotion } from '$lib/motion';

	let {
		coverUrl,
		motion = false
	}: {
		coverUrl?: string;
		motion?: boolean;
	} = $props();

	const BLOBS = 5;
	const DOWNSCALE = 4;
	const SHADE = 0.55;
	const DISCS = 24;
	const DISC_FAINT = 0.027;
	const DISC_STRONG = 0.079;
	const WASH = 0.8;
	const TAU = Math.PI * 2;

	// (baseX, baseY, size, period, phase, ampX, ampY)
	const SPECS: readonly [number, number, number, number, number, number, number][] = [
		[0.22, 0.3, 1.1, 34, 0.0, 0.13, 0.1],
		[0.8, 0.24, 1.0, 27, 1.7, 0.11, 0.13],
		[0.52, 0.68, 1.2, 41, 3.4, 0.14, 0.09],
		[0.12, 0.78, 0.9, 24, 5.1, 0.1, 0.12],
		[0.85, 0.72, 0.72, 31, 2.5, 0.12, 0.11]
	];

	type Rgb = [number, number, number];

	function hslToRgb(h: number, s: number, l: number): Rgb {
		// h in [0, 1], s in [0, 1], l in [0, 1]
		h = ((h % 1) + 1) % 1;
		s = Math.max(0, Math.min(1, s));
		l = Math.max(0, Math.min(1, l));
		if (s === 0) return [l, l, l];
		const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
		const p = 2 * l - q;
		const hue2rgb = (t: number) => {
			let tt = ((t % 1) + 1) % 1;
			if (tt < 1 / 6) return p + (q - p) * 6 * tt;
			if (tt < 1 / 2) return q;
			if (tt < 2 / 3) return p + (q - p) * (2 / 3 - tt) * 6;
			return p;
		};
		return [hue2rgb(h + 1 / 3), hue2rgb(h), hue2rgb(h - 1 / 3)];
	}

	function hsvToHsl(hDeg: number, sPct: number, vPct: number): { h: number; s: number; l: number } {
		const h = ((hDeg % 360) + 360) % 360 / 360;
		const s = sPct / 100;
		const v = vPct / 100;
		const l = v * (1 - s / 2);
		const sl = l === 0 || l === 1 ? 0 : (v - l) / Math.min(l, 1 - l);
		return { h, s: sl, l };
	}

	function clamp(v: number, min: number, max: number): number {
		return Math.max(min, Math.min(max, v));
	}

	function deriveBlobColors(palette: CoverPalette | null, bgLightness: number): Rgb[] {
		const floor = clamp(0.13 + bgLightness * 0.8, 0.13, 0.3);
		const neutral = (light: number) => hslToRgb(0.06, 0.12, light);

		if (!palette?.primary) {
			return [
				neutral(floor),
				neutral(floor + 0.025),
				neutral(floor + 0.05),
				neutral(floor + 0.015),
				neutral(floor + 0.04)
			];
		}

		const hsv1 = hexToHsv(palette.primary);
		if (!hsv1) return [neutral(floor), neutral(floor + 0.025), neutral(floor + 0.05), neutral(floor + 0.015), neutral(floor + 0.04)];
		const accent = hsvToHsl(hsv1.h, hsv1.s, hsv1.v);

		const baseH = accent.h;
		const baseS = clamp(accent.s * 0.9 + 0.04, 0.45, 0.75);
		const baseL = clamp(0.4 + (accent.l - 0.45) * 0.5, 0.28, 0.52);

		let secondRgb: Rgb;
		if (palette.secondary) {
			const hsv2 = hexToHsv(palette.secondary);
			if (hsv2) {
				const s2 = hsvToHsl(hsv2.h, hsv2.s, hsv2.v);
				secondRgb = hslToRgb(
					s2.h,
					clamp(s2.s * 0.9, 0.4, 0.72),
					clamp(0.38 + (s2.l - 0.45) * 0.5, 0.28, 0.5)
				);
			} else {
				secondRgb = neutral(floor + 0.03);
			}
		} else {
			secondRgb = neutral(floor + 0.03);
		}

		return [
			hslToRgb(baseH, baseS, baseL),
			hslToRgb(baseH, clamp(baseS - 0.08, 0.4, 0.75), clamp(baseL + 0.14, 0.3, 0.62)),
			secondRgb,
			hslToRgb(baseH, clamp(baseS + 0.04, 0.45, 0.8), clamp(baseL - 0.13, 0.18, 0.45)),
			hslToRgb((baseH + 0.97) % 1, clamp(baseS - 0.02, 0.4, 0.78), clamp(baseL - 0.16, 0.16, 0.4))
		];
	}

	function shadedRgba(rgb: Rgb, alpha: number): string {
		const kept = 1 - SHADE;
		const r = Math.round(rgb[0] * kept * 255);
		const g = Math.round(rgb[1] * kept * 255);
		const b = Math.round(rgb[2] * kept * 255);
		return `rgba(${r},${g},${b},${alpha.toFixed(4)})`;
	}

	// Build 512x512 dither tile once per module
	let grainUrl = $state<string | null>(null);
	function ensureGrainTile(): string | null {
		if (grainUrl || typeof document === 'undefined') return grainUrl;
		const TILE = 512;
		const PUSH = 2;
		const c = document.createElement('canvas');
		c.width = c.height = TILE;
		const ctx = c.getContext('2d');
		if (!ctx) return null;
		const img = ctx.createImageData(TILE, TILE);
		const d = img.data;
		let seed = 0x2545f4914f6cdd1dn;
		const mask = 0xffffffffffffffffn;
		for (let i = 0; i < d.length; i += 4) {
			seed ^= (seed << 13n) & mask;
			seed ^= seed >> 7n;
			seed ^= (seed << 17n) & mask;
			const draw = Number(seed & 0xffffn);
			const level = (draw & 1) === 0 ? 0 : 255;
			const alpha = (draw >> 8) % (PUSH + 1);
			d[i] = level;
			d[i + 1] = level;
			d[i + 2] = level;
			d[i + 3] = alpha;
		}
		ctx.putImageData(img, 0, 0);
		grainUrl = c.toDataURL('image/png');
		return grainUrl;
	}

	let canvas = $state<HTMLCanvasElement | null>(null);
	let palette = $state<CoverPalette | null>(null);

	$effect(() => {
		const url = coverUrl;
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

	let painted: Rgb[] | null = null;
	let targetColors: Rgb[] = deriveBlobColors(null, 0.05);
	let washingUntil = 0;
	let kickDraw: (() => void) | null = null;

	$effect(() => {
		const isDark =
			typeof document !== 'undefined' && document.documentElement.classList.contains('dark');
		targetColors = deriveBlobColors(palette, isDark ? 0.05 : 0.96);
		if (painted && !reducedMotion.current) {
			washingUntil = performance.now() + WASH * 3200;
		} else {
			painted = targetColors.map((c) => [...c] as Rgb);
		}
		kickDraw?.();
	});

	$effect(() => {
		motion;
		reducedMotion.current;
		kickDraw?.();
	});

	onMount(() => {
		ensureGrainTile();
		if (!canvas) return;
		const el = canvas;
		const ctx = el.getContext('2d');
		if (!ctx) return;

		const started = performance.now();
		let stepped = started;
		let raf = 0;

		const draw = (now: number) => {
			raf = 0;
			const animates = motion && !reducedMotion.current;
			const step = Math.min(0.25, Math.max(0.001, (now - stepped) / 1000));
			stepped = now;

			if (!painted || (now - stepped > 1.0 && !animates)) {
				painted = targetColors.map((c) => [...c] as Rgb);
			} else if (!reducedMotion.current) {
				const delta = 1 - Math.exp(-step / WASH);
				for (let i = 0; i < BLOBS; i++) {
					painted[i] = [
						painted[i][0] + (targetColors[i][0] - painted[i][0]) * delta,
						painted[i][1] + (targetColors[i][1] - painted[i][1]) * delta,
						painted[i][2] + (targetColors[i][2] - painted[i][2]) * delta
					];
				}
			} else {
				painted = targetColors.map((c) => [...c] as Rgb);
			}

			const w = Math.max(1, Math.round(el.clientWidth / DOWNSCALE));
			const h = Math.max(1, Math.round(el.clientHeight / DOWNSCALE));
			if (el.width !== w || el.height !== h) {
				el.width = w;
				el.height = h;
			}

			const elapsed = animates ? (now - started) / 1000 : 0;
			const isDark = document.documentElement.classList.contains('dark');
			const bgRgb: Rgb = isDark ? [0.05, 0.05, 0.05] : [0.96, 0.96, 0.97];

			ctx.clearRect(0, 0, w, h);
			ctx.fillStyle = shadedRgba(bgRgb, 1);
			ctx.fillRect(0, 0, w, h);

			const minSide = Math.min(w, h);
			for (let idx = 0; idx < BLOBS; idx++) {
				const [baseX, baseY, size, period, phase, ampX, ampY] = SPECS[idx];
				const spin = (TAU * elapsed) / period;
				const x = baseX + ampX * Math.sin(spin + phase);
				const y = baseY + ampY * Math.cos(spin * 0.83 + phase * 1.7);
				const grown = minSide * size * (1 + 0.12 * Math.sin(spin * 0.6 + phase * 2.3));
				const cx = x * w;
				const cy = y * h;
				const rgb = painted[idx];

				for (let s = 0; s < DISCS; s++) {
					const fraction = 1 - (s / DISCS) * (1 - 1 / DISCS);
					const opacity = DISC_FAINT + (s / (DISCS - 1)) * (DISC_STRONG - DISC_FAINT);
					const r = (grown * fraction) / 2;
					ctx.fillStyle = shadedRgba(rgb, opacity);
					ctx.beginPath();
					ctx.arc(cx, cy, r, 0, TAU);
					ctx.fill();
				}
			}

			if (animates || now < washingUntil) {
				raf = requestAnimationFrame(draw);
			}
		};

		kickDraw = () => {
			if (!raf) raf = requestAnimationFrame(draw);
		};

		const ro = new ResizeObserver(() => kickDraw?.());
		ro.observe(el);
		kickDraw();

		return () => {
			kickDraw = null;
			ro.disconnect();
			cancelAnimationFrame(raf);
		};
	});
</script>

<div class="pointer-events-none absolute inset-0 overflow-hidden" aria-hidden="true">
	<canvas bind:this={canvas} class="block h-full w-full"></canvas>
	{#if grainUrl}
		<div
			class="pointer-events-none absolute inset-0"
			style="background-image:url({grainUrl});background-repeat:repeat;background-size:512px 512px;"
		></div>
	{/if}
</div>
