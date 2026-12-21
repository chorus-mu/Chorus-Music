<script lang="ts">
	import { fade, fly } from 'svelte/transition';
	import { cubicOut } from 'svelte/easing';
	import { playback } from '$lib/player.svelte';
	import { lyricsFor, nowLyrics, setNowLyrics } from '$lib/nowlyrics.svelte';

	interface Props {
		active: boolean;
		bottomPx?: number;
	}

	let { active, bottomPx = 120 }: Props = $props();

	const GAP_HIDE_MS = 5000;
	const DEFAULT_LINE_MS = 4000;
	const END_GRACE_MS = 2000;

	let dragX = $state(0);
	let dragY = $state(0);
	let dragging = false;
	let startPointerX = 0;
	let startPointerY = 0;
	let startDragX = 0;
	let startDragY = 0;

	// Auto-fetch lyrics when CC is turned on and current song doesn't have them yet.
	$effect(() => {
		const now = playback.now;
		if (!active || !now) return;
		if (nowLyrics.id === now.videoId && nowLyrics.lyrics) return;
		let cancelled = false;
		lyricsFor(now)
			.then((res) => {
				if (!cancelled && playback.now?.videoId === now.videoId) {
					setNowLyrics(now.videoId, res);
				}
			})
			.catch(() => {});
		return () => {
			cancelled = true;
		};
	});

	// Reset drag position when track changes.
	$effect(() => {
		playback.now?.videoId;
		dragX = 0;
		dragY = 0;
	});

	const lines = $derived.by(() => {
		const l = nowLyrics.id === playback.now?.videoId ? nowLyrics.lyrics : null;
		if (!l || !l.synced || !l.lines?.length) return [];
		return l.lines.filter((line) => typeof line.time_ms === 'number' && line.text.trim().length > 0);
	});

	const offsetMs = $derived(
		nowLyrics.id === playback.now?.videoId ? (nowLyrics.lyrics?.offset_ms ?? 0) : 0
	);

	const posMs = $derived(Math.max(0, playback.position * 1000 + offsetMs));

	const current = $derived.by(() => {
		if (!lines.length) return null;
		let idx = -1;
		for (let i = 0; i < lines.length; i++) {
			if ((lines[i].time_ms ?? 0) <= posMs) idx = i;
			else break;
		}
		const line = idx >= 0 ? lines[idx] : null;
		const next = idx + 1 < lines.length ? lines[idx + 1] : null;
		if (!line) {
			const firstMs = lines[0].time_ms ?? 0;
			if (firstMs > GAP_HIDE_MS && posMs < firstMs) return null;
			return null;
		}
		const lineStart = line.time_ms ?? 0;
		const lineEnd =
			line.end_time_ms && line.end_time_ms > lineStart
				? line.end_time_ms
				: next?.time_ms ?? lineStart + DEFAULT_LINE_MS;
		if (next && posMs > lineEnd && (next.time_ms ?? 0) - lineEnd > GAP_HIDE_MS) return null;
		if (!next && posMs > lineEnd + END_GRACE_MS) return null;
		return { text: line.text, key: `${idx}-${lineStart}` };
	});

	function onPointerDown(e: PointerEvent) {
		dragging = true;
		startPointerX = e.clientX;
		startPointerY = e.clientY;
		startDragX = dragX;
		startDragY = dragY;
		(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
	}

	function onPointerMove(e: PointerEvent) {
		if (!dragging) return;
		dragX = startDragX + (e.clientX - startPointerX);
		dragY = startDragY + (e.clientY - startPointerY);
	}

	function onPointerUp(e: PointerEvent) {
		dragging = false;
		try {
			(e.currentTarget as HTMLElement).releasePointerCapture(e.pointerId);
		} catch {}
	}
</script>

{#if active && current}
	<div
		class="pointer-events-none fixed inset-x-0 bottom-0 z-40 flex justify-center px-8 transition-[padding-bottom] duration-200 ease-out"
		style="padding-bottom: {Math.max(0, bottomPx)}px;"
	>
		<div
			role="presentation"
			transition:fade={{ duration: 160 }}
			onpointerdown={onPointerDown}
			onpointermove={onPointerMove}
			onpointerup={onPointerUp}
			onpointercancel={onPointerUp}
			class="pointer-events-auto max-w-[min(800px,85vw)] cursor-grab select-none rounded-2xl bg-black/78 px-6 py-2.5 text-center shadow-lg backdrop-blur-sm active:cursor-grabbing"
			style="transform: translate3d({dragX}px, {dragY}px, 0);"
		>
			{#key current.key}
				<p
					in:fly={{ y: 6, duration: 180, easing: cubicOut }}
					out:fade={{ duration: 120 }}
					class="text-lg font-bold leading-snug text-white drop-shadow-sm"
				>
					{current.text}
				</p>
			{/key}
		</div>
	</div>
{/if}
