<script lang="ts">
	import { onMount } from 'svelte';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		ArrowLeft01Icon,
		ArrowRight01Icon,
		DashboardSquare02Icon,
		PlayIcon,
		PlayListIcon,
		SparklesIcon,
		VolumeHighIcon
	} from '@hugeicons/core-free-icons';
	import SectionHeading from './SectionHeading.svelte';
	import ItemMenu from './ItemMenu.svelte';
	import TrackRow from './TrackRow.svelte';
	import { Button } from '$lib/components/ui/button';
	import { thumb } from '$lib/thumb';
	import { playback, library, personal, openPlayer, openAddToPlaylist } from '$lib/player.svelte';
	import { t } from '$lib/i18n.svelte';
	import * as api from '$lib/api';
	import type { BrowseItem, SongItem } from '$lib/api';
	import type { CardSize } from '$lib/personal';

	let songs = $state<SongItem[]>([]);
	let loading = $state(true);
	let rail = $state<HTMLElement | null>(null);
	let canLeft = $state(false);
	let canRight = $state(false);
	let viewMode = $state<'cards' | 'grid'>('cards');

	const ROWS = 4;
	const columns = $derived(
		Array.from({ length: Math.ceil(songs.length / ROWS) }, (_, c) =>
			songs.slice(c * ROWS, c * ROWS + ROWS)
		)
	);

	// Desktop-adapted landscape squircle card dimensions
	const WIDTH: Record<CardSize, string> = {
		small: 'w-56 h-36',
		medium: 'w-64 sm:w-72 h-44',
		large: 'w-80 h-48'
	};
	const cardClass = $derived(WIDTH[personal.home.cards] ?? 'w-64 sm:w-72 h-44');

	function update() {
		if (!rail) return;
		canLeft = rail.scrollLeft > 4;
		canRight = rail.scrollLeft + rail.clientWidth < rail.scrollWidth - 4;
	}

	function toggleView() {
		viewMode = viewMode === 'cards' ? 'grid' : 'cards';
		try {
			localStorage.setItem('chorus_quick_picks_view', viewMode);
		} catch {}
		setTimeout(update, 50);
	}

	function page(dir: 1 | -1) {
		rail?.scrollBy({ left: dir * Math.round(rail.clientWidth * 0.8), behavior: 'smooth' });
	}

	function toSongItem(b: BrowseItem): SongItem {
		return {
			video_id: b.id,
			title: b.title,
			artists: b.subtitle ?? '',
			thumbnail: b.thumbnail,
			duration: b.duration ?? undefined,
			artist_runs: b.artistRuns ?? [],
			album_id: b.albumId ?? undefined
		};
	}

	function toBrowseItem(s: SongItem): BrowseItem {
		return {
			id: s.video_id,
			title: s.title,
			subtitle: s.artists,
			kind: 'song',
			thumbnail: s.thumbnail,
			duration: s.duration,
			artistRuns: s.artist_runs,
			albumId: s.album_id ?? undefined
		};
	}

	onMount(async () => {
		try {
			const saved = localStorage.getItem('chorus_quick_picks_view');
			if (saved === 'cards' || saved === 'grid') viewMode = saved;
		} catch {}

		try {
			const fourWeeksAgo = Math.floor(Date.now() / 1000) - 86400 * 28;

			// Algorithm modeled after Chorus-Music:
			// Fetch all-time top songs + last 4 weeks top songs from listeningStats
			const [allTimeStats, recentStats] = await Promise.all([
				api.listeningStats(0).catch(() => null),
				api.listeningStats(fourWeeksAgo).catch(() => null)
			]);

			const candidates: SongItem[] = [];
			const seen = new Set<string>();

			function addSong(s: SongItem | null | undefined) {
				if (!s || !s.video_id) return;
				if (!seen.has(s.video_id)) {
					seen.add(s.video_id);
					candidates.push(s);
				}
			}

			// 1. Add top songs from last 4 weeks
			if (recentStats?.topSongs) {
				for (const item of recentStats.topSongs) {
					addSong(item.song);
				}
			}

			// 2. Add top songs of all time
			if (allTimeStats?.topSongs) {
				for (const item of allTimeStats.topSongs) {
					addSong(item.song);
				}
			}

			// 3. Supplement with listening history if pool is small
			if (candidates.length < 25) {
				const hist = await api.getHistory().catch(() => []);
				for (const group of hist) {
					for (const s of group.items) {
						addSong(s);
						if (candidates.length >= 35) break;
					}
					if (candidates.length >= 35) break;
				}
			}

			// 4. Supplement with saved library songs if still small
			if (candidates.length < 25) {
				const librarySongs = library.items.filter((it) => it.kind === 'song');
				for (const s of librarySongs) {
					addSong(toSongItem(s));
					if (candidates.length >= 35) break;
				}
			}

			// Shuffle and take up to 20 songs (matches Chorus-Music distinctBy + shuffled + take(20))
			const shuffled = candidates.slice().sort(() => Math.random() - 0.5);
			songs = shuffled.slice(0, 20);
		} finally {
			loading = false;
			setTimeout(update, 50);
		}
	});

	async function handleClick(index: number) {
		const target = songs[index];
		if (!target) return;
		if (playback.now?.videoId === target.video_id) {
			api.togglePause();
		} else {
			openPlayer();
			await api.playPlaylist(songs, index, undefined, t('home.quick_picks'));
		}
	}

	async function playAll() {
		if (songs.length === 0) return;
		openPlayer();
		await api.playPlaylist(songs, 0, undefined, t('home.quick_picks'));
	}
</script>

{#if loading && songs.length === 0}
	<section class="flex flex-col gap-3">
		<SectionHeading title={t('home.quick_picks')} icon={SparklesIcon} />
		<div class="flex gap-3 overflow-hidden pb-2">
			{#each Array(4) as _, i (i)}
				<div class="shrink-0 {cardClass} rounded-2xl bg-muted/40 animate-pulse"></div>
			{/each}
		</div>
	</section>
{:else if songs.length > 0}
	<section class="flex flex-col gap-3">
		<SectionHeading title={t('home.quick_picks')} icon={SparklesIcon}>
			<div class="flex items-center gap-2">
				<span class="text-xs text-muted-foreground hidden sm:inline mr-1">
					{t('home.quick_picks_desc')}
				</span>
				<button
					type="button"
					onclick={toggleView}
					class="flex h-8 w-8 items-center justify-center rounded-full border border-border/40 bg-background/80 text-foreground transition-all duration-200 hover:bg-accent active:scale-95 cursor-pointer shadow-xs"
					aria-label={viewMode === 'cards' ? t('home.quick_picks_grid_view') : t('home.quick_picks_cards_view')}
					title={viewMode === 'cards' ? t('home.quick_picks_grid_view') : t('home.quick_picks_cards_view')}
				>
					<HugeiconsIcon icon={viewMode === 'cards' ? DashboardSquare02Icon : PlayListIcon} class="h-4 w-4" />
				</button>
				<Button
					variant="outline"
					size="sm"
					onclick={playAll}
					class="h-8 gap-1.5 rounded-full px-3 text-xs font-medium cursor-pointer"
				>
					<HugeiconsIcon icon={PlayIcon} class="h-3.5 w-3.5" />
					<span>{t('common.play_all')}</span>
				</Button>

				<div class="flex items-center gap-1">
					<button
						onclick={() => page(-1)}
						disabled={!canLeft}
						aria-label={t('a11y.scroll_left')}
						class="flex h-8 w-8 items-center justify-center rounded-full border border-border/40 bg-background/80 text-foreground transition-all duration-200 hover:bg-accent disabled:opacity-30 disabled:pointer-events-none cursor-pointer"
					>
						<HugeiconsIcon icon={ArrowLeft01Icon} class="h-4 w-4" />
					</button>
					<button
						onclick={() => page(1)}
						disabled={!canRight}
						aria-label={t('a11y.scroll_right')}
						class="flex h-8 w-8 items-center justify-center rounded-full border border-border/40 bg-background/80 text-foreground transition-all duration-200 hover:bg-accent disabled:opacity-30 disabled:pointer-events-none cursor-pointer"
					>
						<HugeiconsIcon icon={ArrowRight01Icon} class="h-4 w-4" />
					</button>
				</div>
			</div>
		</SectionHeading>

		<div class="group/shelf relative">
			{#if viewMode === 'grid'}
				<!-- 4-row Column Grid Mode (Like previous Quick Picks / streaming service) -->
				<div
					class="rail flex snap-x overflow-x-auto pb-2 gap-0 focus:outline-none"
					bind:this={rail}
					onscroll={update}
					tabindex="-1"
				>
					{#each columns as col, c (c)}
						<div class="min-w-0 shrink-0 snap-start basis-full sm:basis-1/2 xl:basis-1/3 pr-4 sm:pr-6 space-y-1.5">
							{#each col as song, r (song.video_id + ':' + r)}
								{@const idx = c * ROWS + r}
								<TrackRow
									{song}
									compact
									index={idx}
									active={playback.now?.videoId === song.video_id}
									onplay={() => handleClick(idx)}
									onAdd={() => openAddToPlaylist(song)}
								/>
							{/each}
						</div>
					{/each}
				</div>
			{:else}
				<!-- Single Song Landscape Card Scroller Mode -->
				<div
					class="rail flex snap-x overflow-x-auto pb-3 gap-3.5 focus:outline-none"
					bind:this={rail}
					onscroll={update}
					tabindex="-1"
				>
					{#each songs as song, index (song.video_id + ':' + index)}
						{@const isActive = playback.now?.videoId === song.video_id}
						{@const isPlaying = isActive && !playback.paused}
						{@const browseItem = toBrowseItem(song)}

						<div
							class="group relative shrink-0 snap-start {cardClass} select-none cursor-pointer overflow-hidden rounded-2xl border border-white/10 dark:border-white/5 bg-muted/20 shadow-sm transition-all duration-300 hover:scale-[1.02] hover:shadow-xl active:scale-[0.98]"
							role="button"
							tabindex="0"
							onclick={() => handleClick(index)}
							onkeydown={(e) => {
								if (e.target !== e.currentTarget) return;
								if (e.key === 'Enter' || e.key === ' ') {
									e.preventDefault();
									handleClick(index);
								}
							}}
							title={`${song.title} — ${song.artists}`}
						>
							<!-- Artwork background -->
							{#if song.thumbnail}
								<img
									src={thumb(song.thumbnail, 544)}
									alt={song.title}
									loading="lazy"
									class="absolute inset-0 h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
								/>
							{:else}
								<div class="absolute inset-0 flex items-center justify-center bg-muted">
									<HugeiconsIcon icon={SparklesIcon} class="h-10 w-10 text-muted-foreground/30" />
								</div>
							{/if}

							<!-- Cinematic Dark Scrim Gradient -->
							<div
								class="absolute inset-0 bg-gradient-to-t from-black/90 via-black/35 to-transparent transition-opacity duration-300"
							></div>

							<!-- Rank pill badge on top-left -->
							<div class="absolute top-3 left-3 flex items-center">
								<span
									class="rounded-full bg-black/50 px-2 py-0.5 text-[10px] font-semibold text-white/80 backdrop-blur-md border border-white/10"
								>
									#{index + 1}
								</span>
							</div>

							<!-- Playing status or menu on top-right -->
							<div class="absolute top-3 right-3 flex items-center gap-1.5" onclick={(e) => e.stopPropagation()} role="none">
								{#if isPlaying}
									<div
										class="flex h-7 w-7 items-center justify-center rounded-full bg-primary text-primary-foreground shadow-md animate-pulse"
									>
										<HugeiconsIcon icon={VolumeHighIcon} class="h-4 w-4 fill-current" />
									</div>
								{/if}
								<div class="opacity-0 group-hover:opacity-100 transition-opacity duration-200">
									<ItemMenu
										item={browseItem}
										triggerClass="flex h-7 w-7 items-center justify-center rounded-full bg-background/90 text-foreground shadow-md hover:bg-background cursor-pointer"
									/>
								</div>
							</div>

							<!-- Bottom track information -->
							<div class="absolute inset-x-0 bottom-0 flex flex-col p-3.5 pr-12">
								<span class="truncate font-semibold text-sm sm:text-base text-white drop-shadow-sm">
									{song.title}
								</span>
								<span class="truncate text-xs text-white/70">
									{song.artists}
								</span>
							</div>

							<!-- Hover Play/Pause button in bottom right -->
							<div
								class="pointer-events-none absolute bottom-3 right-3 flex h-9 w-9 items-center justify-center rounded-full bg-primary text-primary-foreground shadow-lg transition-all duration-200 {isActive ? 'opacity-100 scale-100' : 'opacity-0 scale-90 group-hover:scale-100 group-hover:opacity-100'}"
							>
								{#if isPlaying}
									<div class="flex items-center gap-0.5 h-3">
										<div class="w-0.5 h-full bg-current rounded-full animate-bounce"></div>
										<div class="w-0.5 h-2/3 bg-current rounded-full animate-bounce [animation-delay:0.15s]"></div>
										<div class="w-0.5 h-full bg-current rounded-full animate-bounce [animation-delay:0.3s]"></div>
									</div>
								{:else}
									<HugeiconsIcon icon={PlayIcon} class="h-4 w-4" />
								{/if}
							</div>
						</div>
					{/each}
				</div>
			{/if}
		</div>
	</section>
{/if}
