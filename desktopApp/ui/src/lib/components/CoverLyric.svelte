<script lang="ts">
	import { cubicOut } from 'svelte/easing';
	import { MediaQuery } from 'svelte/reactivity';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import { ArrowRight01Icon, MusicNote01Icon } from '@hugeicons/core-free-icons';
	import * as api from '$lib/api';
	import { playback, ui } from '$lib/player.svelte';
	import { lyricsFor, nowLyrics, setNowLyrics } from '$lib/nowlyrics.svelte';
	import { t } from '$lib/i18n.svelte';
	import { sweep } from '$lib/animations';
	import { appearance } from '$lib/theme.svelte';
	import { prefs as lyricsPrefs } from './SyncedLyricsView.svelte';
	import {
		LyricClock,
		convertLrcToWordLines,
		convertPlainTextToLines,
		projectSubLineWords,
		withInstrumentalGaps
	} from '$lib/lyrics-engine';

	let { onopen }: { onopen: () => void } = $props();

	$effect(() => {
		const now = playback.now;
		if (!now || nowLyrics.id === now.videoId) return;
		lyricsFor(now).then(
			(l) => setNowLyrics(now.videoId, l),
			() => {}
		);
	});

	$effect(() => {
		const sub = api.onLyricsUpdated((id) => {
			const now = playback.now;
			if (now?.videoId === id) {
				lyricsFor(now).then(
					(l) => setNowLyrics(id, l),
					() => {}
				);
			}
		});
		return () => void sub.then((u) => u());
	});

	const lyrics = $derived(nowLyrics.id === playback.now?.videoId ? nowLyrics.lyrics : null);
	const isLoading = $derived(!!playback.now && nowLyrics.id !== playback.now.videoId);
	const isSynced = $derived(!!lyrics && !lyrics.instrumental && lyrics.synced && lyrics.lines.length > 0);

	const lines = $derived.by(() => {
		if (!lyrics || lyrics.instrumental) return null;
		let base: api.LyricLine[] | null = null;
		if (lyrics.synced) {
			base = appearance.lyricsConvertedSyllable
				? convertLrcToWordLines(lyrics.lines, appearance.neuralVocalAlignment)
				: lyrics.lines;
		} else if (appearance.lyricsConvertedSynced || appearance.lyricsConvertedSyllable) {
			const durMs = playback.duration > 0 ? playback.duration * 1000 : 180_000;
			base = convertPlainTextToLines(
				lyrics.lines,
				durMs,
				appearance.lyricsConvertedSyllable,
				appearance.neuralVocalAlignment
			);
		}
		return base && base.length ? withInstrumentalGaps(base) : null;
	});

	const clock = new LyricClock();
	let clockDiscontinuity = 0;
	let lastSamplePos = -1;
	let lastTrackId = '';
	let pos = $state(playback.position);

	$effect(() => {
		const id = playback.now?.videoId ?? '';
		if (id !== lastTrackId) {
			lastTrackId = id;
			clock.reset();
			clockDiscontinuity++;
			lastSamplePos = -1;
		}
		const base = playback.position;
		if (lastSamplePos >= 0 && (Math.abs(base - lastSamplePos) > 1.0 || base < lastSamplePos - 0.05)) {
			clockDiscontinuity++;
		}
		lastSamplePos = base;
		clock.sample(base * 1000, performance.now(), !playback.paused, playback.speed, clockDiscontinuity);
		pos = clock.advance(performance.now()) / 1000;
		if (playback.paused || ui.fullScreenOpen || !lines) return;
		let frame = requestAnimationFrame(function tick() {
			pos = clock.advance(performance.now()) / 1000;
			frame = requestAnimationFrame(tick);
		});
		return () => cancelAnimationFrame(frame);
	});

	const ms = $derived(pos * 1000 - (lyrics?.offset_ms ?? 0));

	const at = $derived.by(() => {
		let i = -1;
		for (const [j, l] of (lines ?? []).entries()) {
			if (l.time_ms === undefined) continue;
			if (l.time_ms > ms) break;
			i = j;
		}
		return i;
	});

	const firstSung = $derived((lines ?? []).findIndex((l) => l.text.trim().replace(/^♪$/, '').length > 0));
	const line = $derived(lines?.[at]);
	const rawText = $derived(line?.text.trim().replace(/^♪$/, '') ?? '');
	const isInstrumental = $derived(!!lines && (at < 0 || rawText.length === 0));
	const isIntro = $derived(isInstrumental && firstSung >= 0 && at < firstSung);
	// Connected directly to the same Romaji toggle as SyncedLyricsView (stays single-line in preview).
	const roman = $derived(
		appearance.romanizationEnabled && lyricsPrefs.romanized
			? line?.romanized?.trim()
			: undefined
	);

	const displayText = $derived.by(() => {
		if (isLoading) return t('common.loading');
		if (!lyrics) return '';
		if (lyrics.instrumental) return t('lyrics.instrumental');
		if (!isSynced && !lines) return t('player.lyrics');
		if (isIntro) return ' ';
		if (isInstrumental) return t('lyrics.instrumental');
		return roman || rawText;
	});

	const gapStart = $derived(line?.time_ms ?? 0);
	const gapEnd = $derived(line?.end_time_ms ?? lines?.[at + 1]?.time_ms ?? gapStart + 4000);
	const gapThrough = $derived(
		Math.min(1, Math.max(0, (ms - gapStart) / Math.max(1, gapEnd - gapStart)))
	);

	const lead = (all: api.LyricWord[]) => {
		const sung = all.filter((w) => !w.bg);
		return sung.length ? sung : all;
	};
	const words = $derived.by(() => {
		if (isInstrumental || !line?.words?.length) return [];
		const sung = lead(line.words);
		if (!roman) return sung;
		if (line.romanized_words?.length) return lead(line.romanized_words);
		return projectSubLineWords(sung, roman);
	});

	const key = $derived(
		isLoading
			? 'loading'
			: !lyrics
				? 'empty'
				: lyrics.instrumental
					? 'inst'
					: !lines
						? 'open'
						: isInstrumental
							? `gap:${at}`
							: `${nowLyrics.id}:${at}`
	);

	const still = new MediaQuery('prefers-reduced-motion: reduce');
	const fadeInDur = $derived(still.current ? 0 : 260);
	const fadeOutDur = $derived(still.current ? 0 : 180);

	// Match Chorus-Music Android InlineLyricsView.kt: calm crossfade, no bouncing/splash slide.
	function stripFade(_: Element, { out }: { out: boolean }) {
		return {
			duration: out ? fadeOutDur : fadeInDur,
			css: (u: number) => `opacity:${cubicOut(u).toFixed(3)}`
		};
	}

	const canOpen = $derived(!!lyrics && !lyrics.instrumental && lyrics.lines.length > 0);
</script>

{#if displayText || isIntro}
	<div class="pt-2">
		<button
			type="button"
			onclick={onopen}
			disabled={!canOpen}
			dir="auto"
			class="group flex min-h-9 w-full cursor-pointer items-center gap-1.5 rounded-lg px-1 py-0.5 text-left transition-colors hover:bg-foreground/5 disabled:cursor-default disabled:hover:bg-transparent"
		>
			<span class="relative grid min-w-0 flex-1 overflow-hidden min-h-[30px] items-center">
				{#key key}
					<span
						in:stripFade={{ out: false }}
						out:stripFade={{ out: true }}
						class="[grid-area:1/1] truncate py-[0.2em] text-[0.95rem] font-semibold leading-[1.45] tracking-[-0.01em] text-foreground/95"
					>
						{#if isLoading}
							<span class="inline-block h-[14px] w-2/3 animate-pulse rounded-md bg-foreground/12 align-middle" style="animation-duration:1400ms;"></span>
						{:else if isIntro}
							<span class="inline-flex items-center gap-[5px] py-1" aria-label={t('lyrics.instrumental')}>
								{#each [0, 1, 2] as dot (dot)}
									{@const lit = Math.min(1, Math.max(0, gapThrough * 3 - dot))}
									{@const dotAlpha = 0.25 + 0.75 * lit}
									<span
										class="inline-block h-[7px] w-[7px] rounded-full bg-foreground"
										style="opacity:{dotAlpha.toFixed(3)}"
									></span>
								{/each}
							</span>
						{:else if words.length}
							{#each words as w, i (i)}<span
									class="inline-block whitespace-pre bg-clip-text py-[0.18em] -my-[0.18em] text-transparent [-webkit-text-fill-color:transparent]"
									style={sweep(w, ms)}>{w.text}</span
								>{/each}
						{:else}
							{displayText}
						{/if}
					</span>
				{/key}
			</span>

			{#if canOpen}
				<HugeiconsIcon
					icon={ArrowRight01Icon}
					class="h-3.5 w-3.5 shrink-0 text-foreground/45 transition-transform duration-150 group-hover:translate-x-0.5 group-hover:text-foreground/75"
				/>
			{/if}
		</button>
	</div>
{/if}
