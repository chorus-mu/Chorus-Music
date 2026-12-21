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
	import { playback, openPlayer, openAddToPlaylist } from '$lib/player.svelte';
	import { homeFeed, loadLocalHomeFeed } from '$lib/homeFeed.svelte';
	import { t } from '$lib/i18n.svelte';
	import * as api from '$lib/api';

	const songs = $derived(homeFeed.quickPicks);
	const loading = $derived(homeFeed.loading && !homeFeed.loaded);
	let rail = $state<HTMLElement | null>(null);
	let canLeft = $state(false);
	let canRight = $state(false);

	const ROWS = 4;
	const columns = $derived(
		Array.from({ length: Math.ceil(songs.length / ROWS) }, (_, c) =>
			songs.slice(c * ROWS, c * ROWS + ROWS)
		)
	);

	function update() {
		if (!rail) return;
		canLeft = rail.scrollLeft > 4;
		canRight = rail.scrollLeft + rail.clientWidth < rail.scrollWidth - 4;
	}

	function page(dir: 1 | -1) {
		rail?.scrollBy({ left: dir * Math.round(rail.clientWidth * 0.8), behavior: 'smooth' });
	}

	onMount(async () => {
		await loadLocalHomeFeed();
		setTimeout(update, 50);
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
		<div class="grid grid-cols-1 gap-2 sm:grid-cols-2 xl:grid-cols-3">
			{#each Array(12) as _, i (i)}
				<div class="h-14 rounded-xl bg-muted/40 animate-pulse"></div>
			{/each}
		</div>
	</section>
{:else if songs.length >= 3}
	<section class="flex flex-col gap-3">
		<SectionHeading title={t('home.quick_picks')} icon={SparklesIcon}>
			<div class="flex items-center gap-2">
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
						class="flex h-8 w-8 items-center justify-center rounded-full border border-transparent bg-background/80 text-foreground transition-all duration-200 hover:bg-accent disabled:opacity-30 disabled:pointer-events-none cursor-pointer"
					>
						<HugeiconsIcon icon={ArrowLeft01Icon} class="h-4 w-4" />
					</button>
					<button
						onclick={() => page(1)}
						disabled={!canRight}
						aria-label={t('a11y.scroll_right')}
						class="flex h-8 w-8 items-center justify-center rounded-full border border-transparent bg-background/80 text-foreground transition-all duration-200 hover:bg-accent disabled:opacity-30 disabled:pointer-events-none cursor-pointer"
					>
						<HugeiconsIcon icon={ArrowRight01Icon} class="h-4 w-4" />
					</button>
				</div>
			</div>
		</SectionHeading>

		<div class="group/shelf relative">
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
		</div>
	</section>
{/if}
