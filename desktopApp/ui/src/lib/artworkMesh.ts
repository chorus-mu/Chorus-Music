export const FALLBACK_BACKDROP_COLOR = '#121212';

const MESH_GRID = 6;
const MESH_SAMPLE = 128;
const MESH_TEX = 32;
const MESH_BLUR_PASSES = 3;
const MESH_BLUR_RADIUS = 1;
const MESH_DEFAULT_VIBRANCE = 1.12;
const MESH_FLOOR = 0.045;
const MAX_CACHE = 64;

const meshCache = new Map<string, HTMLCanvasElement>();
const meshUrlCache = new Map<string, string>();

/** Returns a cached PNG data URL for the 32x32 artwork mesh so GPU-composited <img> layers can crossfade at 60/120fps. */
export async function loadArtworkMeshUrl(
	url: string | undefined,
	vibranceMultiplier = 1.0
): Promise<string | null> {
	if (!url || typeof document === 'undefined') return null;
	const v = Math.min(1.8, Math.max(0.5, MESH_DEFAULT_VIBRANCE * vibranceMultiplier));
	const key = `${url}|${v.toFixed(2)}`;
	const hit = meshUrlCache.get(key);
	if (hit) return hit;
	const canvas = await loadArtworkMesh(url, vibranceMultiplier);
	if (!canvas) return null;
	try {
		const dataUrl = canvas.toDataURL('image/png');
		if (meshUrlCache.size >= MAX_CACHE) {
			const oldest = meshUrlCache.keys().next().value;
			if (oldest) meshUrlCache.delete(oldest);
		}
		meshUrlCache.set(key, dataUrl);
		return dataUrl;
	} catch {
		return null;
	}
}

function hashCode(str: string): number {
	let h = 0;
	for (let i = 0; i < str.length; i++) {
		h = (Math.imul(31, h) + str.charCodeAt(i)) | 0;
	}
	return h;
}

/** Deterministic PRNG matching Android's Kotlin Random(seed) usage for mirror/shift. */
function seededNext(seed: number): { mirror: boolean; shift: (cols: number) => number } {
	let s = seed | 0;
	const nextU32 = () => {
		s = (Math.imul(s ^ (s >>> 16), 0x45d9f3b) + 0x119de1f3) | 0;
		return s >>> 0;
	};
	return {
		mirror: (nextU32() & 1) === 1,
		shift: (cols: number) => nextU32() % Math.max(1, cols)
	};
}

function smoothstep(t: number): number {
	const x = Math.min(1, Math.max(0, t));
	return x * x * (3 - 2 * x);
}

function bilerp(v00: number, v10: number, v01: number, v11: number, fx: number, fy: number): number {
	const top = v00 + (v10 - v00) * fx;
	const bot = v01 + (v11 - v01) * fx;
	return Math.min(255, Math.max(0, Math.round(top + (bot - top) * fy)));
}

function rgbToHsl(rInt: number, gInt: number, bInt: number): [number, number, number] {
	const r = rInt / 255;
	const g = gInt / 255;
	const b = bInt / 255;
	const max = Math.max(r, g, b);
	const min = Math.min(r, g, b);
	const d = max - min;
	const l = (max + min) * 0.5;
	if (d === 0) return [0, 0, l];
	const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
	let h = 0;
	if (max === r) h = (g - b) / d + (g < b ? 6 : 0);
	else if (max === g) h = (b - r) / d + 2;
	else h = (r - g) / d + 4;
	return [(h / 6) * 360, s, l];
}

function hslToRgb(h: number, s: number, l: number): number {
	const c = (1 - Math.abs(2 * l - 1)) * s;
	const m = l - 0.5 * c;
	const x = c * (1 - Math.abs(((h / 60) % 2) - 1));
	const seg = Math.floor(h / 60);
	let rf = 0,
		gf = 0,
		bf = 0;
	if (seg === 0) [rf, gf, bf] = [c + m, x + m, m];
	else if (seg === 1) [rf, gf, bf] = [x + m, c + m, m];
	else if (seg === 2) [rf, gf, bf] = [m, c + m, x + m];
	else if (seg === 3) [rf, gf, bf] = [m, x + m, c + m];
	else if (seg === 4) [rf, gf, bf] = [x + m, m, c + m];
	else [rf, gf, bf] = [c + m, m, x + m];

	const r = Math.min(255, Math.max(0, Math.round(rf * 255)));
	const g = Math.min(255, Math.max(0, Math.round(gf * 255)));
	const b = Math.min(255, Math.max(0, Math.round(bf * 255)));
	return (0xff << 24) | (r << 16) | (g << 8) | b;
}

function liftColor(r: number, g: number, b: number, vibrance: number): number {
	const [h, s, l] = rgbToHsl(r, g, b);
	const ns = Math.min(1, Math.max(0, s * vibrance));
	const nl = Math.min(1, Math.max(MESH_FLOOR, l));
	return hslToRgb(h, ns, nl);
}

function rotateBelowSeam(grid: Int32Array, rows: number, cols: number, seed: number): Int32Array {
	if (rows <= 1) return grid;
	const out = grid.slice();
	const rng = seededNext(seed);
	const shift = rng.shift(cols);
	for (let r = 1; r < rows; r++) {
		const rowStart = r * cols;
		for (let c = 0; c < cols; c++) {
			const srcCol = rng.mirror ? cols - 1 - c : c;
			const shifted = (srcCol + shift) % cols;
			out[rowStart + c] = grid[rowStart + shifted];
		}
	}
	return out;
}

function resampleSmoothstep(grid: Int32Array, rows: number, cols: number, texSize: number): Int32Array {
	const out = new Int32Array(texSize * texSize);
	for (let ty = 0; ty < texSize; ty++) {
		const gy = texSize > 1 ? (ty * (rows - 1)) / (texSize - 1) : 0;
		const y0 = Math.min(rows - 1, Math.max(0, Math.floor(gy)));
		const y1 = Math.min(rows - 1, y0 + 1);
		const fy = smoothstep(gy - y0);
		for (let tx = 0; tx < texSize; tx++) {
			const gx = texSize > 1 ? (tx * (cols - 1)) / (texSize - 1) : 0;
			const x0 = Math.min(cols - 1, Math.max(0, Math.floor(gx)));
			const x1 = Math.min(cols - 1, x0 + 1);
			const fx = smoothstep(gx - x0);

			const c00 = grid[y0 * cols + x0];
			const c10 = grid[y0 * cols + x1];
			const c01 = grid[y1 * cols + x0];
			const c11 = grid[y1 * cols + x1];

			const r = bilerp((c00 >>> 16) & 0xff, (c10 >>> 16) & 0xff, (c01 >>> 16) & 0xff, (c11 >>> 16) & 0xff, fx, fy);
			const g = bilerp((c00 >>> 8) & 0xff, (c10 >>> 8) & 0xff, (c01 >>> 8) & 0xff, (c11 >>> 8) & 0xff, fx, fy);
			const b = bilerp(c00 & 0xff, c10 & 0xff, c01 & 0xff, c11 & 0xff, fx, fy);
			out[ty * texSize + tx] = (0xff << 24) | (r << 16) | (g << 8) | b;
		}
	}
	return out;
}

function boxBlurInts(pixels: Int32Array, width: number, height: number, radius: number, horizontal: boolean): void {
	const lines = horizontal ? height : width;
	const length = horizontal ? width : height;
	const line = new Int32Array(length);
	const win = radius * 2 + 1;
	for (let l = 0; l < lines; l++) {
		const idx = (i: number) => (horizontal ? l * width + i : i * width + l);
		for (let i = 0; i < length; i++) line[i] = pixels[idx(i)];
		let r = 0,
			g = 0,
			b = 0;
		for (let k = -radius; k <= radius; k++) {
			const p = line[Math.min(length - 1, Math.max(0, k))];
			r += (p >>> 16) & 0xff;
			g += (p >>> 8) & 0xff;
			b += p & 0xff;
		}
		for (let i = 0; i < length; i++) {
			pixels[idx(i)] = (0xff << 24) | (Math.floor(r / win) << 16) | (Math.floor(g / win) << 8) | Math.floor(b / win);
			const outP = line[Math.min(length - 1, Math.max(0, i - radius))];
			const inP = line[Math.min(length - 1, Math.max(0, i + radius + 1))];
			r += ((inP >>> 16) & 0xff) - ((outP >>> 16) & 0xff);
			g += ((inP >>> 8) & 0xff) - ((outP >>> 8) & 0xff);
			b += (inP & 0xff) - (outP & 0xff);
		}
	}
}

export function buildArtworkMeshCanvas(
	imgData: ImageData,
	seed: number,
	vibranceMultiplier = 1.0
): HTMLCanvasElement {
	const vibrance = Math.min(1.8, Math.max(0.5, MESH_DEFAULT_VIBRANCE * vibranceMultiplier));
	const { width, height, data } = imgData;
	const rows = Math.max(1, Math.min(MESH_GRID, height));
	const cols = Math.max(1, Math.min(MESH_GRID, width));
	const sumR = new Float64Array(rows * cols);
	const sumG = new Float64Array(rows * cols);
	const sumB = new Float64Array(rows * cols);
	const counts = new Int32Array(rows * cols);

	const stepY = Math.max(1, Math.floor(height / MESH_SAMPLE));
	const stepX = Math.max(1, Math.floor(width / MESH_SAMPLE));

	for (let y = 0; y < height; y += stepY) {
		// Flip Y so row 0 is the bottom edge of the artwork (seam row).
		const rowBase = Math.floor(((height - 1 - y) * rows) / height) * cols;
		for (let x = 0; x < width; x += stepX) {
			const off = (y * width + x) * 4;
			const idx = rowBase + Math.floor((x * cols) / width);
			sumR[idx] += data[off];
			sumG[idx] += data[off + 1];
			sumB[idx] += data[off + 2];
			counts[idx]++;
		}
	}

	const grid = new Int32Array(rows * cols);
	for (let i = 0; i < grid.length; i++) {
		const count = Math.max(1, counts[i]);
		grid[i] = liftColor(
			Math.floor(sumR[i] / count),
			Math.floor(sumG[i] / count),
			Math.floor(sumB[i] / count),
			vibrance
		);
	}

	const ordered = rotateBelowSeam(grid, rows, cols, seed);
	const resampled = resampleSmoothstep(ordered, rows, cols, MESH_TEX);
	for (let p = 0; p < MESH_BLUR_PASSES; p++) {
		boxBlurInts(resampled, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, true);
		boxBlurInts(resampled, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, false);
	}

	const out = document.createElement('canvas');
	out.width = MESH_TEX;
	out.height = MESH_TEX;
	const ctx = out.getContext('2d');
	if (ctx) {
		const outImg = ctx.createImageData(MESH_TEX, MESH_TEX);
		for (let i = 0; i < resampled.length; i++) {
			const c = resampled[i];
			const o = i * 4;
			outImg.data[o] = (c >>> 16) & 0xff;
			outImg.data[o + 1] = (c >>> 8) & 0xff;
			outImg.data[o + 2] = c & 0xff;
			outImg.data[o + 3] = 255;
		}
		ctx.putImageData(outImg, 0, 0);
	}
	return out;
}

export async function loadArtworkMesh(
	url: string | undefined,
	vibranceMultiplier = 1.0
): Promise<HTMLCanvasElement | null> {
	if (!url || typeof document === 'undefined') return null;
	const v = Math.min(1.8, Math.max(0.5, MESH_DEFAULT_VIBRANCE * vibranceMultiplier));
	const key = `${url}|${v.toFixed(2)}`;
	const hit = meshCache.get(key);
	if (hit) {
		meshCache.delete(key);
		meshCache.set(key, hit);
		return hit;
	}

	const img = await new Promise<HTMLImageElement | null>((resolve) => {
		const el = new Image();
		el.crossOrigin = 'anonymous';
		el.onload = () => resolve(el);
		el.onerror = () => resolve(null);
		el.src = url;
	});
	if (!img) return null;

	const size = 120;
	const sample = document.createElement('canvas');
	sample.width = size;
	sample.height = size;
	const sctx = sample.getContext('2d');
	if (!sctx) return null;
	try {
		sctx.drawImage(img, 0, 0, size, size);
		const imgData = sctx.getImageData(0, 0, size, size);
		const meshCanvas = buildArtworkMeshCanvas(imgData, hashCode(url), vibranceMultiplier);
		if (meshCache.size >= MAX_CACHE) {
			const oldest = meshCache.keys().next().value;
			if (oldest) meshCache.delete(oldest);
		}
		meshCache.set(key, meshCanvas);
		return meshCanvas;
	} catch {
		return null;
	}
}
