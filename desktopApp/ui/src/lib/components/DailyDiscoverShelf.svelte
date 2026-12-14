<script lang="ts">
	import { onMount } from 'svelte';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		ArrowLeft01Icon,
		ArrowRight01Icon,
		PlayIcon,
		MusicNote01Icon,
		SparklesIcon
	} from '@hugeicons/core-free-icons';
	import SectionHeading from './SectionHeading.svelte';
	import ItemMenu from './ItemMenu.svelte';
	import MediaCardSkeleton from './MediaCardSkeleton.svelte';
	import { thumb } from '$lib/thumb';
	import { playSong, personal } from '$lib/player.svelte';
	import { t } from '$lib/i18n.svelte';
	import { fetchDailyDiscover, type DailyDiscoverItem } from '$lib/recommendations';
	import type { BrowseItem } from '$lib/api';
	import type { CardSize } from '$lib/personal';

	let { initialItems }: { initialItems?: DailyDiscoverItem[] } = $props();

	let loadedItems = $state<DailyDiscoverItem[]>([]);
	const items = $derived(initialItems && initialItems.length > 0 ? initialItems : loadedItems);
	let loading = $state(false);
	let rail = $state<HTMLElement | null>(null);
	let canLeft = $state(false);
	let canRight = $state(false);

	const WIDTH: Record<CardSize, number> = {
		small: 9,
		medium: 11,
		large: 13
	};
	const cardWidth = $derived(`width:${WIDTH[personal.home.cards]}rem`);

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
		<div class="flex gap-2 overflow-hidden pb-2">
			{#each Array(6) as _, i (i)}
				<div class="shrink-0" style={cardWidth}><MediaCardSkeleton /></div>
			{/each}
		</div>
	</section>
{:else if items.length > 0}
	<section class="flex flex-col gap-3">
		<SectionHeading title={t('home.daily_discover')} icon={SparklesIcon}>
			<span class="text-xs text-muted-foreground hidden sm:inline">
				{t('home.daily_discover_desc')}
			</span>
		</SectionHeading>

		<div class="group/shelf relative">
			<div
				class="rail flex snap-x overflow-x-auto pb-2 gap-2"
				bind:this={rail}
				onscroll={update}
			>
				{#each items as item, index (item.song.video_id + ':' + index)}
					{@const browseItem = toBrowseItem(item)}
					<div class="min-w-0 shrink-0 snap-start" style={cardWidth}>
						<div class="group relative flex w-full flex-col gap-2" data-ctx>
							<!-- Clickable card body matching MediaCard -->
							<div
								class="flex flex-col text-left transition-colors hover:bg-accent/10 gap-2 rounded-xl p-2 cursor-pointer"
								role="button"
								tabindex="0"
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
								<!-- Artwork with hover shadow and play button -->
								<div class="relative">
									<div
										class="pointer-events-none absolute inset-0 opacity-0 shadow-xl transition-opacity duration-300 group-hover:shown rounded-lg"
									></div>
									<div
										class="relative aspect-square w-full overflow-hidden bg-muted rounded-lg shadow-xs"
									>
										{#if item.song.thumbnail}
											<img
												src={thumb(item.song.thumbnail, 400)}
												alt=""
												class="h-full w-full object-cover transition duration-300 group-hover:scale-105"
												loading="lazy"
											/>
										{:else}
											<div class="flex h-full w-full items-center justify-center text-muted-foreground/30">
												<HugeiconsIcon icon={MusicNote01Icon} class="h-10 w-10" />
											</div>
										{/if}

										<!-- Hover Play Pill in bottom-right matching MediaCard -->
										<div
											class="pointer-events-none absolute bottom-2 right-2 flex h-10 w-10 items-center justify-center rounded-full bg-primary text-primary-foreground opacity-0 shadow-lg transition duration-200 group-hover:scale-100 group-hover:opacity-100 scale-90"
										>
											<HugeiconsIcon icon={PlayIcon} class="h-5 w-5 fill-current" />
										</div>
									</div>
								</div>

								<!-- Title, Artists, and Causal Attribution -->
								<div class="flex flex-col min-w-0">
									<span class="truncate text-sm font-medium leading-tight text-foreground group-hover:text-primary transition-colors">
										{item.song.title}
									</span>
									<span class="truncate text-xs text-muted-foreground mt-0.5">
										{item.song.artists}
									</span>
									<!-- Causal attribution pill -->
									<div class="mt-1 flex items-center gap-1.5 text-xs text-muted-foreground/80 truncate">
										{#if item.seed.thumbnail}
											<img
												src={thumb(item.seed.thumbnail, 40)}
												alt=""
												class="h-3.5 w-3.5 shrink-0 rounded-full object-cover shadow-2xs"
											/>
										{/if}
										<span class="truncate">
											{t('home.because_you_liked')} <span class="font-medium text-foreground/80">{item.seed.title}</span>
										</span>
									</div>
								</div>
							</div>

							<!-- ⋯ Menu in top-right matching MediaCard -->
							<ItemMenu
								item={browseItem}
								triggerClass="absolute right-3 top-3 flex h-8 w-8 items-center justify-center rounded-full bg-background/90 text-foreground opacity-0 shadow-md transition hover:bg-background focus-visible:shown group-hover:shown cursor-pointer"
							/>
						</div>
					</div>
				{/each}
			</div>

			<!-- Edge fade overlays matching Shelf -->
			<div
				class="pointer-events-none absolute inset-y-0 left-0 w-16 bg-gradient-to-r from-background to-transparent {canLeft
					? ''
					: 'invisible'}"
			></div>
			<button
				aria-label={t('a11y.scroll_left')}
				onclick={() => page(-1)}
				class="absolute left-1 top-1/2 flex h-9 w-9 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full border bg-background text-foreground opacity-0 shadow-lg transition hover:scale-105 focus-visible:shown group-hover/shelf:shown {canLeft
					? ''
					: 'invisible'}"
			>
				<HugeiconsIcon icon={ArrowLeft01Icon} class="h-4 w-4" />
			</button>
			<div
				class="pointer-events-none absolute inset-y-0 right-0 w-16 bg-gradient-to-l from-background to-transparent {canRight
					? ''
					: 'invisible'}"
			></div>
			<button
				aria-label={t('a11y.scroll_right')}
				onclick={() => page(1)}
				class="absolute right-1 top-1/2 flex h-9 w-9 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full border bg-background text-foreground opacity-0 shadow-lg transition hover:scale-105 focus-visible:shown group-hover/shelf:shown {canRight
					? ''
					: 'invisible'}"
			>
				<HugeiconsIcon icon={ArrowRight01Icon} class="h-4 w-4" />
			</button>
		</div>
	</section>
{/if}
