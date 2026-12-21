<script lang="ts">
	import { onMount } from 'svelte';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		ArrowLeft01Icon,
		ArrowRight01Icon,
		MusicNote01Icon,
		SparklesIcon
	} from '@hugeicons/core-free-icons';
	import SectionHeading from './SectionHeading.svelte';
	import ItemMenu from './ItemMenu.svelte';
	import { Skeleton } from '$lib/components/ui/skeleton';
	import { thumb } from '$lib/thumb';
	import { playSong } from '$lib/player.svelte';
	import { attachWarmTrack } from '$lib/ahead';
	import { t } from '$lib/i18n.svelte';
	import { fetchDailyDiscover, type DailyDiscoverItem } from '$lib/recommendations';
	import type { BrowseItem } from '$lib/api';

	let { initialItems }: { initialItems?: DailyDiscoverItem[] } = $props();

	let loadedItems = $state<DailyDiscoverItem[]>([]);
	const items = $derived(initialItems && initialItems.length > 0 ? initialItems : loadedItems);
	let loading = $state(false);
	let rail = $state<HTMLElement | null>(null);
	let canLeft = $state(false);
	let canRight = $state(false);

	function update() {
		if (!rail) return;
		canLeft = rail.scrollLeft > 4;
		canRight = rail.scrollLeft + rail.clientWidth < rail.scrollWidth - 4;
	}

	function page(dir: 1 | -1) {
		rail?.scrollBy({ left: dir * Math.round(rail.clientWidth * 0.9), behavior: 'smooth' });
	}

	onMount(async () => {
		if (!initialItems || initialItems.length === 0) {
			loading = true;
			try {
				loadedItems = await fetchDailyDiscover();
			} finally {
				loading = false;
				setTimeout(update, 50);
			}
		} else {
			update();
		}
	});

	function toBrowseItem(item: DailyDiscoverItem): BrowseItem {
		return {
			id: item.song.video_id,
			title: item.song.title,
			subtitle: item.song.artists,
			kind: 'song',
			thumbnail: item.song.thumbnail,
			duration: item.song.duration,
			artistRuns: item.song.artist_runs,
			albumId: item.song.album_id
		};
	}
</script>

{#if loading && items.length === 0}
	<section class="flex flex-col gap-3">
		<SectionHeading title={t('home.daily_discover')} icon={SparklesIcon} />
		<div class="flex gap-3 overflow-hidden pb-2">
			{#each Array(4) as _, i (i)}
				<Skeleton class="h-72 w-56 shrink-0 rounded-[28px]" />
			{/each}
		</div>
	</section>
{:else if items.length > 0}
	<section class="flex flex-col gap-3">
		<SectionHeading title={t('home.daily_discover')} icon={SparklesIcon} />

		<div class="group/shelf relative">
			<div
				class="rail flex snap-x gap-3 overflow-x-auto pb-2"
				bind:this={rail}
				onscroll={update}
			>
				{#each items as item, index (item.song.video_id + ':' + index)}
					{@const browseItem = toBrowseItem(item)}
					<div
						class="group relative h-72 w-56 shrink-0 snap-start cursor-pointer overflow-hidden rounded-[28px] bg-muted transition-transform active:scale-[0.98] sm:w-64"
						data-ctx
						role="button"
						tabindex="0"
						use:attachWarmTrack={item.song.video_id}
						onclick={() => playSong(item.song)}
						onkeydown={(e) => {
							if (e.target !== e.currentTarget) return;
							if (e.key === 'Enter' || e.key === ' ') {
								e.preventDefault();
								playSong(item.song);
							}
						}}
						title={`${item.song.title} — ${item.song.artists}`}
					>
						{#if item.song.thumbnail}
							<img
								src={thumb(item.song.thumbnail, 800)}
								alt=""
								class="h-full w-full object-cover"
								loading="lazy"
								draggable="false"
							/>
						{:else}
							<div class="flex h-full w-full items-center justify-center text-muted-foreground/30">
								<HugeiconsIcon icon={MusicNote01Icon} class="h-12 w-12" />
							</div>
						{/if}

						<!-- Android DailyDiscoverCard vertical gradient -->
						<div
							class="pointer-events-none absolute inset-0 bg-gradient-to-b from-black/30 via-transparent to-black/90"
						></div>

						<!-- Top-left title + artist, bottom-left reason (matching DailyDiscoverCard.kt) -->
						<div class="pointer-events-none absolute inset-0 flex flex-col justify-between p-5">
							<div class="pr-6">
								<div class="line-clamp-2 text-base font-semibold leading-snug text-white">
									{item.song.title}
								</div>
								<div class="mt-0.5 truncate text-sm text-white/70">
									{item.song.artists}
								</div>
							</div>

							{#if item.seed?.title}
								<div class="truncate text-xs font-medium text-white/60">
									Similar to {item.seed.title}{item.seed.artists ? ` • ${item.seed.artists}` : ''}
								</div>
							{/if}
						</div>

						<ItemMenu
							item={browseItem}
							triggerClass="absolute right-3 top-3 z-10 flex h-7 w-7 cursor-pointer items-center justify-center rounded-full bg-black/50 text-white opacity-0 transition hover:bg-black/70 focus-visible:opacity-100 group-hover:opacity-100"
						/>
					</div>
				{/each}
			</div>

			{#if canLeft}
				<button
					type="button"
					onclick={() => page(-1)}
					aria-label={t('a11y.previous')}
					class="absolute left-1 top-1/2 z-10 hidden h-9 w-9 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full bg-background/85 text-foreground shadow-md backdrop-blur-sm transition hover:bg-background group-hover/shelf:flex"
				>
					<HugeiconsIcon icon={ArrowLeft01Icon} class="h-4 w-4" />
				</button>
			{/if}
			{#if canRight}
				<button
					type="button"
					onclick={() => page(1)}
					aria-label={t('a11y.next')}
					class="absolute right-1 top-1/2 z-10 hidden h-9 w-9 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full bg-background/85 text-foreground shadow-md backdrop-blur-sm transition hover:bg-background group-hover/shelf:flex"
				>
					<HugeiconsIcon icon={ArrowRight01Icon} class="h-4 w-4" />
				</button>
			{/if}
		</div>
	</section>
{/if}
