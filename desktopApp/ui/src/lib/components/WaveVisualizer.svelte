<script lang="ts">
	import { onMount } from 'svelte';
	import { getSpectrum } from '$lib/api';
	import { reducedMotion } from '$lib/motion';

	let {
		style = 'both',
		playing = false,
		volume = 100,
		absolute = false,
		preview = false,
		active = true,
		tintColor = null,
		class: className = ''
	}: {
		style?: 'none' | 'bars' | 'wave' | 'both';
		playing?: boolean;
		volume?: number;
		absolute?: boolean;
		preview?: boolean;
		active?: boolean;
		tintColor?: string | null;
		class?: string;
	} = $props();

	let canvas = $state<HTMLCanvasElement | null>(null);

	const BANDS = 32;
	const GAP = 3;
	const OPACITY = 0.32;
	const FLOOR = 0.03;
	const STROKE = 2;
	const CHANNELS = [0.62, 1.0] as const;
	const GLOW = 10;
	const GLOW_STROKE = 2.4;
	const GLOW_OPACITY = 0.9;
	const BEDDED = 0.55;
	const RIDE = 0.4;
	const FILL = 0.22;
	const FILL_BASE = 0.05;
	const LINE_BLUR = 0.7;
	const CONTRAST = 0.34;
	const SETTLE_SEC = 0.04;
	const PAUSE_DECAY_SEC = 0.16;
	const KNEE = 0.6;

	const left = new Float32Array(BANDS);
	const right = new Float32Array(BANDS);
	const targetLeft = new Float32Array(BANDS);
	const targetRight = new Float32Array(BANDS);

	function soften(level: number): number {
		if (level <= KNEE) return Math.max(0, level);
		return KNEE + (1 - KNEE) * (1 - Math.exp(-(level - KNEE) / (1 - KNEE)));
	}

	function parseCssColorToRgb(css: string): [number, number, number] {
		if (typeof document === 'undefined') return [255, 255, 255];
		const probe = document.createElement('canvas');
		probe.width = probe.height = 1;
		const pctx = probe.getContext('2d');
		if (!pctx) return [255, 255, 255];
		pctx.fillStyle = css;
		pctx.fillRect(0, 0, 1, 1);
		const d = pctx.getImageData(0, 0, 1, 1).data;
		return [d[0] / 255, d[1] / 255, d[2] / 255];
	}

	function rgbToHsl(r: number, g: number, b: number): [number, number, number] {
		const max = Math.max(r, g, b);
		const min = Math.min(r, g, b);
		const l = (max + min) / 2;
		const d = max - min;
		if (d < 1e-5) return [0, 0, l];
		const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
		let h = 0;
		if (max === r) h = ((g - b) / d) % 6;
		else if (max === g) h = (b - r) / d + 2;
		else h = (r - g) / d + 4;
		h = ((h * 60) + 360) % 360;
		return [h, s, l];
	}

	function resolveLegibleColor(overrideTint: string | null): { h: number; s: number; l: number } {
		if (typeof document === 'undefined') return { h: 0, s: 0, l: 1 };
		const cs = getComputedStyle(document.documentElement);
		const rawTint = overrideTint || cs.getPropertyValue('--primary').trim() || '#ffffff';
		const rawBg = cs.getPropertyValue('--background').trim() || '#0d0d0d';
		const [tr, tg, tb] = parseCssColorToRgb(rawTint);
		const [br, bg, bb] = parseCssColorToRgb(rawBg);
		const [h, s, l] = rgbToHsl(tr, tg, tb);
		const [, , bl] = rgbToHsl(br, bg, bb);

		if (Math.abs(l - bl) >= CONTRAST) return { h, s, l };
		const lighter = bl + CONTRAST;
		const darker = bl - CONTRAST;
		return {
			h,
			s,
			l: lighter <= 1 ? lighter : Math.max(0, darker)
		};
	}

	function hsla(c: { h: number; s: number; l: number }, a: number): string {
		return `hsla(${c.h.toFixed(1)}, ${(c.s * 100).toFixed(1)}%, ${(c.l * 100).toFixed(1)}%, ${a.toFixed(4)})`;
	}

	function traceCatmullRom(ctx: CanvasRenderingContext2D, pts: { x: number; y: number }[]) {
		if (pts.length < 2) return;
		ctx.moveTo(pts[0].x, pts[0].y);
		for (let i = 0; i < pts.length - 1; i++) {
			const before = pts[Math.max(0, i - 1)];
			const from = pts[i];
			const to = pts[i + 1];
			const after = pts[Math.min(pts.length - 1, i + 2)];
			const cp1x = from.x + (to.x - before.x) / 6;
			const cp1y = from.y + (to.y - before.y) / 6;
			const cp2x = to.x - (after.x - from.x) / 6;
			const cp2y = to.y - (after.y - from.y) / 6;
			ctx.bezierCurveTo(cp1x, cp1y, cp2x, cp2y, to.x, to.y);
		}
	}

	/** Organic multi-band preview profile (bass swell + vocal mid peaks + treble shimmer), strictly continuous. */
	function samplePreviewSpectrum(tSec: number, outL: Float32Array, outR: Float32Array) {
		for (let i = 0; i < BANDS; i++) {
			const x = i / (BANDS - 1);
			// Bass-heavy left, expressive mid peaks, gentle treble taper
			const shape = 0.45 * Math.exp(-x * 2.2) + 0.55 * Math.sin(x * Math.PI) + 0.15;
			const l =
				(0.14 +
					0.30 * (0.5 + 0.5 * Math.sin(tSec * 1.45 + i * 0.48)) +
					0.24 * (0.5 + 0.5 * Math.cos(tSec * 2.35 - i * 0.85)) +
					0.14 * (0.5 + 0.5 * Math.sin(tSec * 3.70 + i * 1.32))) *
				shape;
			const r =
				(0.12 +
					0.28 * (0.5 + 0.5 * Math.cos(tSec * 1.35 + i * 0.54)) +
					0.24 * (0.5 + 0.5 * Math.sin(tSec * 2.15 - i * 0.91)) +
					0.14 * (0.5 + 0.5 * Math.cos(tSec * 3.40 + i * 1.21))) *
				shape;
			outL[i] = Math.max(FLOOR, soften(l));
			outR[i] = Math.max(FLOOR, soften(r));
		}
	}

	let kick = $state<(() => void) | null>(null);

	onMount(() => {
		if (!canvas) return;
		const el = canvas;
		const ctx = el.getContext('2d');
		if (!ctx) return;

		let alive = true;
		let raf = 0;
		let last = performance.now();
		let color = resolveLegibleColor(tintColor);
		let lastTint = tintColor;
		let lastRootClass = document.documentElement.className;
		let inFlight = false;

		if (preview) {
			samplePreviewSpectrum(last * 0.001, targetLeft, targetRight);
			left.set(targetLeft);
			right.set(targetRight);
		}

		const pollSpectrum = () => {
			if (inFlight || !alive || preview || !playing || style === 'none') return;
			inFlight = true;
			getSpectrum()
				.then((data) => {
					if (!alive) return;
					const volScale = absolute ? 1 / Math.max(0.05, volume / 100) : 1;
					const nL = Math.min(BANDS, data.left.length);
					const nR = Math.min(BANDS, data.right.length);
					for (let i = 0; i < nL; i++) {
						targetLeft[i] = Math.min(1, Math.max(FLOOR, data.left[i] * volScale));
					}
					for (let i = 0; i < nR; i++) {
						targetRight[i] = Math.min(1, Math.max(FLOOR, data.right[i] * volScale));
					}
				})
				.catch(() => {})
				.finally(() => {
					inFlight = false;
				});
		};

		const renderFrame = (now: number) => {
			raf = 0;
			if (!alive) return;
			if (style === 'none') {
				ctx.clearRect(0, 0, el.width, el.height);
				if (preview && active && !reducedMotion.current) {
					raf = requestAnimationFrame(renderFrame);
				}
				return;
			}

			const rawDt = Math.max(0.001, (now - last) / 1000);
			const dt = Math.min(0.05, rawDt);
			last = now;

			const dpr = Math.min(2, window.devicePixelRatio || 1);
			const w = el.clientWidth;
			const h = el.clientHeight;
			if (w > 0 && h > 0) {
				const pw = Math.round(w * dpr);
				const ph = Math.round(h * dpr);
				if (el.width !== pw || el.height !== ph) {
					el.width = pw;
					el.height = ph;
				}
			}
			if (el.width === 0 || el.height === 0) {
				if ((playing || preview) && !reducedMotion.current) {
					raf = requestAnimationFrame(renderFrame);
				}
				return;
			}

			const rootClass = document.documentElement.className;
			if (tintColor !== lastTint || rootClass !== lastRootClass) {
				lastTint = tintColor;
				lastRootClass = rootClass;
				color = resolveLegibleColor(tintColor);
			}

			const tau = playing || preview ? SETTLE_SEC : PAUSE_DECAY_SEC;
			const rate = !preview && rawDt >= 0.25 ? 1 : 1 - Math.exp(-dt / tau);

			if (preview) {
				samplePreviewSpectrum(now * 0.001, targetLeft, targetRight);
			} else if (playing && !reducedMotion.current) {
				pollSpectrum();
			} else {
				targetLeft.fill(FLOOR);
				targetRight.fill(FLOOR);
			}

			for (let i = 0; i < BANDS; i++) {
				left[i] += (targetLeft[i] - left[i]) * rate;
				right[i] += (targetRight[i] - right[i]) * rate;
			}

			ctx.save();
			ctx.scale(dpr, dpr);
			ctx.clearRect(0, 0, w, h);

			const drawBars = style === 'bars' || style === 'both';
			const drawWave = style === 'wave' || style === 'both';

			if (drawBars) {
				const ride = style === 'both' ? RIDE : 0;
				const barAlpha = style === 'both' ? OPACITY * BEDDED : OPACITY;
				const barCount = w < 140 ? 12 : BANDS;
				const barGap = w < 140 ? 2 : GAP;
				const barW = (w - barGap * (barCount - 1)) / barCount;
				if (barW > 0) {
					ctx.fillStyle = hsla(color, barAlpha);
					for (let i = 0; i < barCount; i++) {
						const bandIdx = Math.min(
							BANDS - 1,
							Math.round((i / Math.max(1, barCount - 1)) * (BANDS - 1))
						);
						const level = Math.min(1, Math.max(FLOOR, Math.max(left[bandIdx], right[bandIdx])));
						const bh = (h * level) / (1 + ride);
						const x = i * (barW + barGap);
						const y = h - bh;
						ctx.fillRect(x, y, barW, bh);
					}
				}
			}

			if (drawWave) {
				const channels = [
					{ arr: left, weight: CHANNELS[0] },
					{ arr: right, weight: CHANNELS[1] }
				];

				const buildPoints = (arr: Float32Array, strokeW: number) => {
					const inset = strokeW / 2;
					const span = Math.max(0, h - inset * 2);
					const step = w / arr.length;
					const crest = (b: number) => h - inset - span * Math.min(1, Math.max(FLOOR, b));
					const pts: { x: number; y: number }[] = [{ x: 0, y: crest(arr[0]) }];
					for (let i = 0; i < arr.length; i++) {
						pts.push({ x: step * (i + 0.5), y: crest(arr[i]) });
					}
					pts.push({ x: w, y: crest(arr[arr.length - 1]) });
					return pts;
				};

				// Glow pass
				for (const ch of channels) {
					const glowW = STROKE * GLOW_STROKE;
					const pts = buildPoints(ch.arr, glowW);
					ctx.save();
					if (preview) {
						ctx.shadowColor = hsla(color, OPACITY * 2 * ch.weight * GLOW_OPACITY);
						ctx.shadowBlur = w < 140 ? 5 : GLOW;
						ctx.strokeStyle = hsla(color, OPACITY * ch.weight * 0.55);
						ctx.lineWidth = STROKE * 1.4;
					} else {
						ctx.filter = `blur(${(GLOW / dpr).toFixed(2)}px)`;
						ctx.strokeStyle = hsla(color, OPACITY * 2 * ch.weight * GLOW_OPACITY);
						ctx.lineWidth = glowW;
					}
					ctx.beginPath();
					traceCatmullRom(ctx, pts);
					ctx.lineCap = 'round';
					ctx.lineJoin = 'round';
					ctx.stroke();
					ctx.restore();
				}

				// Fill + crisp line pass
				for (const ch of channels) {
					const pts = buildPoints(ch.arr, STROKE);

					ctx.save();
					if (!preview) ctx.filter = `blur(${(LINE_BLUR / dpr).toFixed(2)}px)`;
					ctx.beginPath();
					traceCatmullRom(ctx, pts);
					ctx.lineTo(w, h);
					ctx.lineTo(0, h);
					ctx.closePath();
					const grad = ctx.createLinearGradient(0, 0, 0, h);
					grad.addColorStop(0, hsla(color, FILL * ch.weight));
					grad.addColorStop(1, hsla(color, FILL * FILL_BASE * ch.weight));
					ctx.fillStyle = grad;
					ctx.fill();

					ctx.beginPath();
					traceCatmullRom(ctx, pts);
					ctx.strokeStyle = hsla(color, OPACITY * 2 * ch.weight);
					ctx.lineWidth = STROKE;
					ctx.lineCap = 'round';
					ctx.lineJoin = 'round';
					ctx.stroke();
					ctx.restore();
				}
			}

			ctx.restore();
			const settling =
				!playing &&
				!(preview && active) &&
				(left.some((v) => v > FLOOR + 0.005) || right.some((v) => v > FLOOR + 0.005));
			if (((playing || (preview && active)) && !reducedMotion.current) || settling) {
				raf = requestAnimationFrame(renderFrame);
			}
		};

		kick = () => {
			if (alive && !raf) raf = requestAnimationFrame(renderFrame);
		};

		const ro = new ResizeObserver(() => {
			kick?.();
		});
		ro.observe(el);
		kick();

		return () => {
			alive = false;
			kick = null;
			ro.disconnect();
			cancelAnimationFrame(raf);
		};
	});

	$effect(() => {
		playing;
		preview;
		active;
		style;
		tintColor;
		reducedMotion.current;
		kick?.();
	});
</script>

<canvas
	bind:this={canvas}
	aria-hidden="true"
	class="pointer-events-none block h-full w-full {style === 'none' ? 'invisible' : ''} {className}"
></canvas>
