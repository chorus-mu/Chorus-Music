<script lang="ts">
	import { onMount } from 'svelte';
	import { goto } from '$app/navigation';
	import { SmileIcon, GuitarIcon, SparklesIcon } from '@hugeicons/core-free-icons';
	import SectionHeading from '$lib/components/SectionHeading.svelte';
	import { Skeleton } from '$lib/components/ui/skeleton';
	import * as api from '$lib/api';
	import type { BrowseItem, Mood, MoodSection, SongItem } from '$lib/api';
	import { getCached, putCached } from '$lib/pagecache';
	import { currentLocale } from '$lib/i18n.svelte';
	import { thumb } from '$lib/thumb';
	import { openItem } from '$lib/browse';

	type Tab = 'explore' | 'chart' | 'albums';
	let activeTab = $state<Tab>('explore');

	const TABS: { id: Tab; label: string }[] = [
		{ id: 'explore', label: 'Explore' },
		{ id: 'chart', label: 'Chorus Chart' },
		{ id: 'albums', label: 'Albums' }
	];

	const moodsKey = () => `moods:${currentLocale.id}`;
	let moods = $state<MoodSection[] | null>(getCached<MoodSection[]>(moodsKey()));
	let art = $state<Record<string, string>>({});

	async function loadArt(sections: MoodSection[]) {
		for (const sec of sections) {
			const due = sec.items.map((m) => m.params).filter((p) => !art[p]);
			if (!due.length) continue;
			try {
				const got = await api.getMoodArt(due);
				art = { ...art, ...got };
			} catch {
				// ignore individual section art failures
			}
		}
	}

	const chartKey = () => `explore:chart:${currentLocale.id}`;
	let chartSongs = $state<SongItem[] | null>(getCached<SongItem[]>(chartKey()));
	let chartLoading = $state(false);

	const albumsKey = () => `explore:albums:${currentLocale.id}`;
	let newAlbums = $state<BrowseItem[] | null>(getCached<BrowseItem[]>(albumsKey()));
	let albumsLoading = $state(false);

	function loadChart() {
		if (chartSongs || chartLoading) return;
		chartLoading = true;
		api
			.search('Top Charts hits', false)
			.then((songs) => {
				chartSongs = songs;
				putCached(chartKey(), songs);
			})
			.catch(() => {
				chartSongs = [];
			})
			.finally(() => {
				chartLoading = false;
			});
	}

	function loadAlbums() {
		if (newAlbums || albumsLoading) return;
		albumsLoading = true;
		api
			.searchCards('New Release Albums', 'albums')
			.then((items) => {
				newAlbums = items;
				putCached(albumsKey(), items);
			})
			.catch(() => {
				newAlbums = [];
			})
			.finally(() => {
				albumsLoading = false;
			});
	}

	function selectTab(tab: Tab) {
		activeTab = tab;
		if (tab === 'chart') loadChart();
		if (tab === 'albums') loadAlbums();
	}

	type MoodKind = 'for-you' | 'moods' | 'genres';
	const moodKind = (i: number, n: number): MoodKind =>
		i === n - 1 ? 'genres' : i === n - 2 ? 'moods' : 'for-you';

	const MOOD_ICON = {
		'for-you': SparklesIcon,
		moods: SmileIcon,
		genres: GuitarIcon
	};

	function openMood(m: Mood) {
		goto(`/list?params=${encodeURIComponent(m.params)}&title=${encodeURIComponent(m.title)}`);
	}

	onMount(() => {
		if (!moods) {
			api
				.getMoods()
				.then((m) => {
					moods = m;
					putCached(moodsKey(), m);
					loadArt(m);
				})
				.catch(() => {
					moods = [];
				});
		} else {
			loadArt(moods);
		}
	});
</script>

<div class="min-w-0 w-full px-6 pb-20 pt-5">
	<!-- Android-matched 3-tab Explore switcher -->
	<div class="mb-6 flex items-center justify-center">
		<div
			class="flex items-center gap-1 rounded-full bg-card p-1 shadow-xs"
			style="border-radius: var(--radius-pill);"
		>
			{#each TABS as tab (tab.id)}
				<button
					type="button"
					onclick={() => selectTab(tab.id)}
					class="cursor-pointer rounded-full px-4 py-1.5 text-xs font-semibold transition-colors {activeTab === tab.id
						? 'bg-primary text-primary-foreground shadow-2xs'
						: 'text-muted-foreground hover:bg-foreground/5 hover:text-foreground'}"
				>
					{tab.label}
				</button>
			{/each}
		</div>
	</div>

	{#if activeTab === 'explore'}
		{#if !moods}
			<div class="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
				{#each Array.from({ length: 12 }) as _, i (i)}
					<Skeleton class="h-24 rounded-2xl bg-muted/70" />
				{/each}
			</div>
		{:else if moods.length === 0}
			<div class="flex flex-col items-center justify-center py-20 text-center">
				<p class="text-sm text-muted-foreground">No moods or genres available right now.</p>
			</div>
		{:else}
			<div class="space-y-8">
				{#each moods as sec, i (sec.title)}
					{@const kind = moodKind(i, moods.length)}
					<section class="space-y-3">
						<SectionHeading title={sec.title} icon={MOOD_ICON[kind]} />
						<div class="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
							{#each sec.items as m (m.params)}
								<button
									type="button"
									class="group relative aspect-[1.5/1] w-full cursor-pointer overflow-hidden rounded-lg text-left transition-transform duration-150 active:scale-[0.98]"
									style="background: linear-gradient(135deg, {m.color || 'var(--primary)'}, color-mix(in srgb, {m.color || 'var(--primary)'} 50%, transparent));"
									onclick={() => openMood(m)}
								>
									<span class="absolute left-4 top-4 right-12 line-clamp-2 text-base font-bold leading-tight text-white">
										{m.title}
									</span>
									<div
										class="pointer-events-none absolute -bottom-3 -right-3 size-16 rotate-[25deg] overflow-hidden rounded-lg bg-black/30 shadow-md transition-transform duration-200 group-hover:scale-105"
									>
										{#if art[m.params]}
											<img
												src={thumb(art[m.params], 160)}
												alt=""
												class="size-full object-cover"
												loading="lazy"
											/>
										{/if}
									</div>
								</button>
							{/each}
						</div>
					</section>
				{/each}
			</div>
		{/if}
	{:else if activeTab === 'chart'}
		{#if !chartSongs}
			<div class="space-y-2">
				{#each Array.from({ length: 10 }) as _, i (i)}
					<Skeleton class="h-14 w-full rounded-xl bg-muted/70" />
				{/each}
			</div>
		{:else if chartSongs.length === 0}
			<div class="flex flex-col items-center justify-center rounded-2xl bg-card px-6 py-16 text-center shadow-xs">
				<h2 class="font-heading text-lg font-bold">Chorus Chart</h2>
				<p class="mt-1.5 text-sm text-muted-foreground">No chart tracks available right now.</p>
			</div>
		{:else}
			<div class="space-y-1.5">
				{#each chartSongs as song, idx (song.video_id)}
					<button
						type="button"
						onclick={() => api.play(song)}
						class="flex w-full cursor-pointer items-center gap-3.5 rounded-xl bg-card/60 px-3 py-2.5 text-left transition-colors hover:bg-card"
					>
						<span class="w-6 shrink-0 text-center text-sm font-bold text-muted-foreground tabular-nums">
							{idx + 1}
						</span>
						<img
							src={thumb(song.thumbnail, 120)}
							alt=""
							class="size-11 shrink-0 rounded-lg object-cover bg-muted"
							loading="lazy"
						/>
						<div class="min-w-0 flex-1">
							<p class="truncate text-sm font-semibold text-foreground">{song.title}</p>
							{#if song.artists}
								<p class="truncate text-xs text-muted-foreground">{song.artists}</p>
							{/if}
						</div>
					</button>
				{/each}
			</div>
		{/if}
	{:else}
		{#if !newAlbums}
			<div class="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
				{#each Array.from({ length: 10 }) as _, i (i)}
					<Skeleton class="aspect-square w-full rounded-xl bg-muted/70" />
				{/each}
			</div>
		{:else if newAlbums.length === 0}
			<div class="flex flex-col items-center justify-center rounded-2xl bg-card px-6 py-16 text-center shadow-xs">
				<h2 class="font-heading text-lg font-bold">New Release Albums</h2>
				<p class="mt-1.5 text-sm text-muted-foreground">No albums available right now.</p>
			</div>
		{:else}
			<div class="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
				{#each newAlbums as album (album.id)}
					<button
						type="button"
						onclick={() => openItem(album)}
						class="group flex cursor-pointer flex-col gap-2 rounded-xl bg-card/60 p-2.5 text-left transition-colors hover:bg-card"
					>
						<img
							src={thumb(album.thumbnail, 320)}
							alt=""
							class="aspect-square w-full rounded-lg object-cover bg-muted transition-transform duration-200 group-hover:scale-[1.02]"
							loading="lazy"
						/>
						<div class="min-w-0 px-0.5">
							<p class="truncate text-sm font-semibold text-foreground">{album.title}</p>
							{#if album.subtitle}
								<p class="truncate text-xs text-muted-foreground">{album.subtitle}</p>
							{/if}
						</div>
					</button>
				{/each}
			</div>
		{/if}
	{/if}
</div>
