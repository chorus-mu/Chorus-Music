import { invoke } from './ipc';

export type PrefetchKind = 'album' | 'artist' | 'playlist';

const DWELL_MS = 180;
const seen = new Set<string>();

export function prefetchPage(kind: PrefetchKind, id: string): void {
	if (!id) return;
	const key = `${kind}:${id}`;
	if (seen.has(key)) return;
	seen.add(key);
	invoke('prefetch_page', { kind, id }).catch(() => {
		seen.delete(key);
	});
}

export function warmTrack(videoId: string): void {
	if (!videoId) return;
	invoke('warm_track', { videoId }).catch(() => {});
}

export function attachPrefetch(
	node: HTMLElement,
	target: { kind: PrefetchKind; id: string } | null
) {
	let current = target;
	let timer: ReturnType<typeof setTimeout> | null = null;

	const clear = () => {
		if (timer !== null) {
			clearTimeout(timer);
			timer = null;
		}
	};

	const onEnter = () => {
		if (!current?.id) return;
		clear();
		const { kind, id } = current;
		timer = setTimeout(() => {
			timer = null;
			prefetchPage(kind, id);
		}, DWELL_MS);
	};

	node.addEventListener('pointerenter', onEnter);
	node.addEventListener('pointerleave', clear);

	return {
		update(next: { kind: PrefetchKind; id: string } | null) {
			current = next;
			clear();
		},
		destroy() {
			clear();
			node.removeEventListener('pointerenter', onEnter);
			node.removeEventListener('pointerleave', clear);
		}
	};
}

export function attachWarmTrack(node: HTMLElement, videoId: string | null) {
	let current = videoId;
	let timer: ReturnType<typeof setTimeout> | null = null;

	const clear = () => {
		if (timer !== null) {
			clearTimeout(timer);
			timer = null;
		}
	};

	const onDown = () => {
		if (current) warmTrack(current);
	};

	const onEnter = () => {
		if (!current) return;
		clear();
		const id = current;
		timer = setTimeout(() => {
			timer = null;
			warmTrack(id);
		}, DWELL_MS);
	};

	node.addEventListener('pointerdown', onDown);
	node.addEventListener('pointerenter', onEnter);
	node.addEventListener('pointerleave', clear);

	return {
		update(next: string | null) {
			current = next;
			clear();
		},
		destroy() {
			clear();
			node.removeEventListener('pointerdown', onDown);
			node.removeEventListener('pointerenter', onEnter);
			node.removeEventListener('pointerleave', clear);
		}
	};
}
