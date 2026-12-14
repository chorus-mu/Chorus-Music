<script lang="ts">
	import { flip } from 'svelte/animate';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		Cancel01Icon,
		Add01Icon,
		DashboardSquare02Icon,
		PlayIcon,
		ListRestartIcon,
		ShuffleIcon
	} from '@hugeicons/core-free-icons';
	import LogoMark from './LogoMark.svelte';
	import ChorusDeckLoader from './ChorusDeckLoader.svelte';
	import SectionHeading from './SectionHeading.svelte';
	import ShortcutPicker from './ShortcutPicker.svelte';
	import ItemMenu from './ItemMenu.svelte';
	import { ON_REPEAT_ID } from '$lib/api';
	import * as api from '$lib/api';
	import type { BrowseItem } from '$lib/api';
	import { thumb } from '$lib/thumb';
	import { openItem, playItem } from '$lib/browse';
	import { library, personal, placePick, removePick, toast } from '$lib/player.svelte';
	import { freshen, MAX_PICKS } from '$lib/personal';
	import { getDragItem, isDragItem, setDragItem } from '$lib/dnd';
	import { t } from '$lib/i18n.svelte';
	import { getSurpriseItem } from '$lib/recommendations';

	const picks = $derived(personal.picks.map((p) => freshen(p, library.items)));
	let picking = $state(false);
	let before = $state<string | null | undefined>(undefined);
	let busy = $state<string | null>(null);
	let rollingSurprise = $state(false);
	let failed = $state<Record<string, boolean>>({});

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
			let candidates: BrowseItem[] = [];
			if (library.items.length) {
				candidates = library.items.filter((i) => i.kind === 'song');
			}
			if (candidates.length === 0 && picks.length) {
				candidates = picks;
			}
			if (candidates.length === 0) {
				const hist = await api.getHistory().catch(() => []);
				for (const group of hist) {
					for (const item of group.items) {
						candidates.push({
							id: item.video_id,
							title: item.title,
							subtitle: item.artists,
							kind: 'song',
							thumbnail: item.thumbnail
						});
					}
				}
			}
			const surprise = getSurpriseItem(candidates);
			if (surprise) {
				toast(t('home.surprise_me') + ': ' + surprise.title);
				await playItem(surprise);
			} else {
				toast(t('home.feed_empty'));
			}
		} finally {
			rollingSurprise = false;
		}
	}
</script>

<svelte:window ondragend={() => (before = undefined)} />

<section class="flex flex-col gap-3">
	<SectionHeading title={t('home.speed_dial')} icon={DashboardSquare02Icon}>
		{#if picks.length && picks.length < MAX_PICKS}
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
		<div data-grid class="grid grid-cols-[repeat(auto-fill,minmax(15rem,1fr))] gap-2.5">
			<!-- "Surprise Me" Claymorphic Bento Tile -->
			<button
				type="button"
				onclick={surpriseMe}
				disabled={rollingSurprise}
				class="group/surprise flex h-16 cursor-pointer items-center gap-3 overflow-hidden rounded-xl border border-primary/25 bg-gradient-to-r from-primary/15 via-primary/10 to-primary/5 p-2 text-left transition-all hover:scale-[1.01] hover:border-primary/45 hover:bg-primary/20 shadow-xs"
				title={t('home.surprise_me_desc')}
			>
				<div
					class="flex h-12 w-12 shrink-0 items-center justify-center rounded-lg bg-primary text-primary-foreground shadow-sm transition-transform duration-200 group-hover/surprise:scale-110"
				>
					{#if rollingSurprise}
						<ChorusDeckLoader class="size-6 text-primary-foreground" />
					{:else}
						<HugeiconsIcon icon={ShuffleIcon} class="h-6 w-6" />
					{/if}
				</div>
				<div class="min-w-0 flex-1">
					<div class="truncate text-sm font-bold text-primary group-hover/surprise:underline">
						{t('home.surprise_me')}
					</div>
					<div class="truncate text-xs text-muted-foreground">
						{t('home.surprise_me_desc')}
					</div>
				</div>
			</button>

			<!-- User Pinned Shortcut Tiles -->
			{#each picks as item (item.id)}
				{@const round = item.kind === 'artist'}
				{@const onRepeat = item.id === ON_REPEAT_ID}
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
						class="flex h-16 cursor-pointer items-center gap-3 overflow-hidden rounded-xl bg-foreground/5 text-left transition-colors hover:bg-foreground/10"
						data-pick-tile
						role="button"
						tabindex="0"
						draggable="true"
						ondragstart={(e) => setDragItem(e, item)}
						onclick={() => openItem(item)}
						onkeydown={(e) => {
							if (e.target !== e.currentTarget) return;
							if (e.key === 'Enter' || e.key === ' ') {
								e.preventDefault();
								openItem(item);
							}
						}}
						title={item.subtitle ? `${item.title} — ${item.subtitle}` : item.title}
					>
						<div
							class="relative shrink-0 overflow-hidden bg-muted {round
								? 'my-2 ml-2 h-12 w-12 rounded-full'
								: 'h-16 w-16'}"
						>
							{#if item.thumbnail && !failed[item.thumbnail] && !onRepeat}
								<img
									src={thumb(item.thumbnail, 400)}
									alt=""
									class="h-full w-full object-cover"
									loading="lazy"
									draggable="false"
									onerror={() => (failed = { ...failed, [item.thumbnail!]: true })}
								/>
							{:else}
								<div
									class="flex h-full w-full items-center justify-center {onRepeat
										? 'bg-primary/10 text-primary'
										: 'text-muted-foreground/20'}"
								>
									{#if onRepeat}
										<HugeiconsIcon icon={ListRestartIcon} class="h-7 w-7" />
									{:else}
										<LogoMark class="size-3/4" />
									{/if}
								</div>
							{/if}
							{#if !round}
								<button
									class="absolute inset-0 flex cursor-pointer items-center justify-center bg-black/50 text-white opacity-0 transition-opacity hover:bg-black/60 focus-visible:opacity-100 group-hover/pick:opacity-100 {busy ===
									item.id
										? 'opacity-100'
										: ''}"
									disabled={busy === item.id}
									aria-label={t('a11y.play_item', { title: item.title })}
									onclick={(e) => {
										e.stopPropagation();
										play(item);
									}}
								>
									{#if busy === item.id}
										<ChorusDeckLoader class="size-7 text-white" />
									{:else}
										<HugeiconsIcon icon={PlayIcon} class="h-5 w-5 fill-current" />
									{/if}
								</button>
							{/if}
						</div>
						<div class="min-w-0 flex-1 pr-14">
							<div class="truncate text-sm font-medium">{item.title}</div>
							{#if item.subtitle}
								<div class="truncate text-xs text-muted-foreground">{item.subtitle}</div>
							{/if}
						</div>
					</div>
					<ItemMenu
						{item}
						triggerClass="absolute right-7 top-1 z-10 flex h-6 w-6 cursor-pointer items-center justify-center rounded-full text-muted-foreground opacity-0 transition hover:bg-muted hover:text-foreground focus-visible:opacity-100 focus-visible:ring-2 focus-visible:ring-ring group-hover/pick:opacity-100"
					/>
					<button
						onclick={() => removePick(item.id)}
						title={t('home.remove_shortcut')}
						aria-label={t('home.remove_shortcut')}
						class="absolute right-1 top-1 z-10 flex h-6 w-6 cursor-pointer items-center justify-center rounded-full text-muted-foreground opacity-0 transition hover:bg-muted hover:text-foreground focus-visible:opacity-100 focus-visible:ring-2 focus-visible:ring-ring group-hover/pick:opacity-100"
					>
						<HugeiconsIcon icon={Cancel01Icon} class="h-3 w-3" />
					</button>
				</div>
			{/each}

			{#if before === null && picks.length < MAX_PICKS}
				<div
					class="flex h-16 items-center justify-center rounded-xl border border-dashed border-primary text-xs font-medium text-primary"
				>
					{t('home.add_to_end')}
				</div>
			{/if}
		</div>
	</div>
</section>

{#if picking}
	<ShortcutPicker onclose={() => (picking = false)} />
{/if}
