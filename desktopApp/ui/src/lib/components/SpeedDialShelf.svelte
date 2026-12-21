<script lang="ts">
	import { onMount } from 'svelte';
	import { flip } from 'svelte/animate';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		Cancel01Icon,
		Add01Icon,
		ArrowRight01Icon,
		DashboardSquare02Icon,
		PinIcon
	} from '@hugeicons/core-free-icons';
	import LogoMark from './LogoMark.svelte';
	import ChorusDeckLoader from './ChorusDeckLoader.svelte';
	import SectionHeading from './SectionHeading.svelte';
	import ShortcutPicker from './ShortcutPicker.svelte';
	import ItemMenu from './ItemMenu.svelte';
	import type { BrowseItem } from '$lib/api';
	import { thumb } from '$lib/thumb';
	import { openItem, playItem } from '$lib/browse';
	import { attachPrefetch, attachWarmTrack } from '$lib/ahead';
	import { personal, placePick, removePick, toast } from '$lib/player.svelte';
	import { MAX_PICKS } from '$lib/personal';
	import { getDragItem, isDragItem, setDragItem } from '$lib/dnd';
	import { t } from '$lib/i18n.svelte';
	import {
		getCombinedSpeedDialItems,
		getRandomHomeItem,
		loadLocalHomeFeed
	} from '$lib/homeFeed.svelte';

	const entries = $derived(getCombinedSpeedDialItems());
	let picking = $state(false);
	let before = $state<string | null | undefined>(undefined);
	let busy = $state<string | null>(null);
	let rollingSurprise = $state(false);
	let failed = $state<Record<string, boolean>>({});

	onMount(() => {
		void loadLocalHomeFeed();
	});

	function targetId(e: DragEvent): string | null {
		const el = e.target as HTMLElement | null;
		const tile = el?.closest('[data-pick]');
		if (tile) return tile.getAttribute('data-pick');
		return el?.closest('[data-grid]') ? (before ?? null) : null;
	}

	function over(e: DragEvent) {
		if (!isDragItem(e)) return;
		e.preventDefault();
		if (e.dataTransfer) e.dataTransfer.dropEffect = 'move';
		before = targetId(e);
	}

	function drop(e: DragEvent) {
		const beforeId = before ?? targetId(e);
		before = undefined;
		const item = getDragItem(e);
		if (!item) return;
		e.preventDefault();
		placePick(item, beforeId);
	}

	async function play(item: BrowseItem) {
		if (busy) return;
		busy = item.id;
		try {
			await playItem(item);
		} finally {
			busy = null;
		}
	}

	async function surpriseMe() {
		if (rollingSurprise) return;
		rollingSurprise = true;
		try {
			await new Promise((r) => setTimeout(r, 700));
			const surprise = getRandomHomeItem();
			if (surprise) {
				if (surprise.kind === 'song') {
					await playItem(surprise);
				} else {
					openItem(surprise);
				}
			} else {
				toast(t('home.feed_empty'));
			}
		} finally {
			rollingSurprise = false;
		}
	}
</script>

<svelte:window ondragend={() => (before = undefined)} />

{#if entries.length >= 3}
<section class="flex flex-col gap-3">
	<SectionHeading title={t('home.speed_dial')} icon={DashboardSquare02Icon}>
		{#if personal.picks.length < MAX_PICKS}
			<button
				onclick={() => (picking = true)}
				class="flex shrink-0 cursor-pointer items-center gap-1 text-xs font-medium text-muted-foreground transition-colors hover:text-foreground"
			>
				<HugeiconsIcon icon={Add01Icon} class="h-3.5 w-3.5" />
				{t('common.add')}
			</button>
		{/if}
	</SectionHeading>

	<div
		role="group"
		aria-label={t('home.speed_dial')}
		ondragover={over}
		ondrop={drop}
		ondragleave={(e) => {
			const r = e.currentTarget.getBoundingClientRect();
			if (e.clientX < r.left || e.clientX >= r.right || e.clientY < r.top || e.clientY >= r.bottom)
				before = undefined;
		}}
	>
		<div data-grid class="grid grid-cols-[repeat(auto-fill,minmax(9.5rem,1fr))] gap-3">
			{#each entries as entry (entry.item.id)}
				{@const item = entry.item}
				{@const isPinned = entry.isPinned}
				{@const round = item.kind === 'artist'}
				<div
					class="group/pick relative"
					data-ctx
					data-pick={item.id}
					animate:flip={{ duration: 200 }}
				>
					{#if before === item.id}
						<div class="absolute -left-1 bottom-0 top-0 z-20 w-0.5 rounded-full bg-primary"></div>
					{/if}
					<div
						class="group/tile relative aspect-square w-full cursor-pointer overflow-hidden bg-muted/60 text-left transition-transform active:scale-[0.97] {round
							? 'rounded-full'
							: 'rounded-2xl'}"
						data-pick-tile
						role="button"
						tabindex="0"
						draggable="true"
						use:attachPrefetch={item.kind === 'album' || item.kind === 'artist' || item.kind === 'playlist'
							? { kind: item.kind, id: item.id }
							: null}
						use:attachWarmTrack={item.kind === 'song' ? item.id : null}
						ondragstart={(e) => setDragItem(e, item)}
						onclick={() => (item.kind === 'song' ? play(item) : openItem(item))}
						onkeydown={(e) => {
							if (e.target !== e.currentTarget) return;
							if (e.key === 'Enter' || e.key === ' ') {
								e.preventDefault();
								item.kind === 'song' ? play(item) : openItem(item);
							}
						}}
						title={item.title}
					>
						{#if item.thumbnail && !failed[item.thumbnail]}
							<img
								src={thumb(item.thumbnail, 400)}
								alt=""
								class="h-full w-full object-cover"
								loading="lazy"
								draggable="false"
								onerror={() => (failed = { ...failed, [item.thumbnail!]: true })}
							/>
						{:else}
							<div class="flex h-full w-full items-center justify-center text-muted-foreground/20">
								<LogoMark class="size-1/2" />
							</div>
						{/if}

						<div
							class="pointer-events-none absolute inset-0 bg-gradient-to-b from-black/40 via-transparent to-black/90"
						></div>

						{#if isPinned}
							<div class="pointer-events-none absolute right-2 top-2 text-white/90 group-hover/pick:opacity-0 transition-opacity">
								<HugeiconsIcon icon={PinIcon} class="size-3.5" />
							</div>
						{/if}

						<div
							class="pointer-events-none absolute inset-x-0 bottom-0 flex items-center gap-1 p-2"
						>
							<span class="min-w-0 flex-1 truncate text-xs font-bold text-white">
								{item.title}
							</span>
							{#if item.kind !== 'song'}
								<HugeiconsIcon icon={ArrowRight01Icon} class="size-4 shrink-0 text-white" />
							{/if}
						</div>
					</div>
					<ItemMenu
						{item}
						triggerClass="absolute {isPinned ? 'right-7' : 'right-1.5'} top-1.5 z-10 flex h-6 w-6 cursor-pointer items-center justify-center rounded-full bg-black/40 text-white opacity-0 transition hover:bg-black/60 focus-visible:opacity-100 focus-visible:ring-2 focus-visible:ring-ring group-hover/pick:opacity-100"
					/>
					{#if isPinned}
						<button
							onclick={() => removePick(item.id)}
							title="Unpin from Speed dial"
							aria-label="Unpin from Speed dial"
							class="absolute right-1.5 top-1.5 z-10 flex h-6 w-6 cursor-pointer items-center justify-center rounded-full bg-black/40 text-white opacity-0 transition hover:bg-black/60 focus-visible:opacity-100 focus-visible:ring-2 focus-visible:ring-ring group-hover/pick:opacity-100"
						>
							<HugeiconsIcon icon={Cancel01Icon} class="h-3 w-3" />
						</button>
					{/if}
				</div>
			{/each}

			{#if before === null && personal.picks.length < MAX_PICKS}
				<div
					class="flex aspect-square items-center justify-center rounded-2xl border border-dashed border-transparent text-xs font-medium text-primary"
				>
					{t('home.add_to_end')}
				</div>
			{/if}

			<button
				type="button"
				onclick={surpriseMe}
				disabled={rollingSurprise}
				aria-label={t('home.surprise_me')}
				title={t('home.surprise_me')}
				class="group/rand relative flex aspect-square cursor-pointer items-center justify-center overflow-hidden rounded-2xl bg-secondary text-secondary-foreground transition-transform active:scale-[0.97]"
			>
				<!-- 5-dot dice pattern matching Android RandomizeGridItem; dots converge to center when loading -->
				<span
					class="absolute h-3.5 w-3.5 rounded-full bg-current transition-transform duration-600 ease-out"
					style="transform: translate({rollingSurprise ? '0px, 0px' : '-24px, -24px'});"
				></span>
				<span
					class="absolute h-3.5 w-3.5 rounded-full bg-current transition-transform duration-600 ease-out"
					style="transform: translate({rollingSurprise ? '0px, 0px' : '24px, -24px'});"
				></span>
				<span class="absolute h-3.5 w-3.5 rounded-full bg-current"></span>
				<span
					class="absolute h-3.5 w-3.5 rounded-full bg-current transition-transform duration-600 ease-out"
					style="transform: translate({rollingSurprise ? '0px, 0px' : '-24px, 24px'});"
				></span>
				<span
					class="absolute h-3.5 w-3.5 rounded-full bg-current transition-transform duration-600 ease-out"
					style="transform: translate({rollingSurprise ? '0px, 0px' : '24px, 24px'});"
				></span>

				<div
					class="pointer-events-none flex items-center justify-center transition-opacity duration-400"
					style="opacity: {rollingSurprise ? 1 : 0};"
				>
					<ChorusDeckLoader class="size-12 text-current" />
				</div>
			</button>
		</div>
	</div>
</section>
{/if}

{#if picking}
	<ShortcutPicker onclose={() => (picking = false)} />
{/if}
