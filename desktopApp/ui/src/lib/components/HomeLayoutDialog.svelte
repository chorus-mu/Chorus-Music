<script lang="ts">
	// Edit home: a panel beside the page rather than a modal over it. Every change lands on home as
	// it's made, so the page behind is the preview and Done only closes. That is also why there's no
	// Cancel any more: nothing is pending to throw away, and Reset puts home back the way it ships.
	//
	// It reads top to bottom the way it gets used: how home looks (three quick settings), then the
	// sections themselves, which is the long part.
	import { tick, untrack } from 'svelte';
	import { Dialog as DialogPrimitive, RadioGroup } from 'bits-ui';
	import { HugeiconsIcon, type IconSvgElement } from '@hugeicons/svelte';
	import {
		SparklesIcon,
		ArrowTurnBackwardIcon,
		Cancel01Icon,
		Clock01Icon,
		DashboardSquare02Icon,
		DashboardSquareEditIcon,
		DragDropVerticalIcon,
		Globe02Icon,
		Radio02Icon,
		RefreshIcon,
		Tick02Icon,
		UserStar01Icon,
		HistoryIcon,
		PlayListIcon,
		UserMultiple02Icon
	} from '@hugeicons/core-free-icons';
	import { Button } from '$lib/components/ui/button';
	import { Switch } from '$lib/components/ui/switch';
	import * as Dialog from '$lib/components/ui/dialog';
	import { dragScroll, SECTION_ROW_MIME } from '$lib/dnd';
	import { personal, resetHome, saveHome } from '$lib/player.svelte';
	import { CARD_SIZES, hiddenSections, homeIsDefault, type CardSize } from '$lib/personal';
	import { t, type TranslationKey } from '$lib/i18n.svelte';
	import { onWindowChrome } from '$lib/utils';

	let {
		open = $bindable(false),
		sections
	}: { open: boolean; sections: { key: string; title: string }[] } = $props();

	type Row = { key: string; title: string; shown: boolean };
	let rows = $state<Row[]>([]);
	// Index of the row being dragged. It follows the row as the list rearranges under it, so the
	// pointer keeps hold of the same section rather than of whatever slid into that slot.
	let dragging = $state<number | null>(null);
	let list = $state<HTMLElement | null>(null);
	/** Read out by screen readers after a keyboard move. */
	let announce = $state('');

	const shownCount = $derived(rows.filter((r) => r.shown).length);
	const customized = $derived(!homeIsDefault(personal));

	// The sections the app builds get their own glyph; everything else is a service shelf.
	const OURS: Record<string, IconSvgElement> = {
		'@quick_picks': SparklesIcon,
		'@speed_dial': DashboardSquare02Icon,
		'@shortcuts': DashboardSquare02Icon,
		'@keep_listening': HistoryIcon,
		'@daily_discover': SparklesIcon,
		'@community': UserMultiple02Icon,
		'@similar': UserStar01Icon,
		'@live': Radio02Icon,
		'@library_playlists': PlayListIcon,
		'@moods_genres': Globe02Icon
	};

	const SIZE_LABEL: Record<CardSize, TranslationKey> = {
		small: 'home.card_small',
		medium: 'home.card_medium',
		large: 'home.card_large'
	};
	// The picture on each size option: the same row width holding fewer, bigger cards.
	const PREVIEW: Record<CardSize, { n: number; px: number }> = {
		small: { n: 4, px: 11 },
		medium: { n: 3, px: 15 },
		large: { n: 2, px: 24 }
	};

	/**
	 * Snapshotted from `sections`, not derived: a rebuild in the middle of a drag would reshuffle the
	 * list under the cursor.
	 */
	function build() {
		const hidden = hiddenSections(personal);
		rows = sections.map((s) => ({ key: s.key, title: s.title, shown: !hidden.has(s.key) }));
		dragging = null;
	}

	// `open` is the only thing that may re-run this, hence `untrack`: a rebuild landing in the middle
	// of an edit would throw the edit away.
	$effect(() => {
		if (open) untrack(build);
	});

	/** The list as it stands. */
	const arrangement = () => ({
		order: rows.map((r) => r.key),
		hidden: rows.filter((r) => !r.shown).map((r) => r.key)
	});
	const commit = () => saveHome(arrangement());

	/**
	 * Live reorder while dragging: the row moves as you pass over its neighbours, no drop marker.
	 * Written to home on dragend rather than per swap, so the page behind reflows once per drag.
	 *
	 * Only once the pointer is past the *middle* of the row it is over, not the moment it touches its
	 * edge. Swapping on contact leaves the pointer sitting on the boundary it just crossed, so a
	 * pixel of jitter (or the row heights differing by one) bounces the list between two orders for
	 * as long as you hold still. Half a row of hysteresis is what stops that.
	 */
	function moveTo(to: number) {
		if (dragging === null || dragging === to) return;
		const next = rows.slice();
		next.splice(to, 0, ...next.splice(dragging, 1));
		rows = next;
		dragging = to;
	}

	/** Arrow keys on a row's handle. Focus follows the row, so holding the key walks it along. */
	async function nudge(i: number, by: number) {
		const to = i + by;
		if (to < 0 || to >= rows.length) return;
		const next = rows.slice();
		next.splice(to, 0, ...next.splice(i, 1));
		rows = next;
		commit();
		const row = rows[to];
		announce = t('home.moved_section', { title: row.title, position: to + 1, total: rows.length });
		await tick();
		list?.querySelector<HTMLElement>(`[data-grip="${CSS.escape(row.key)}"]`)?.focus();
	}

	function show(row: Row, on: boolean) {
		row.shown = on;
		commit();
	}

	/** Clear the page in one go, then switch on only the few you want. Flips to "on" once all are off. */
	function showAll(on: boolean) {
		for (const r of rows) r.shown = on;
		commit();
	}

	function reset() {
		resetHome();
		// `sections` re-derives from the reset arrangement on read, so this lays out service's order.
		build();
	}
</script>

{#snippet toggleRow(title: string, desc: string, checked: boolean, set: (on: boolean) => void)}
	<div class="flex items-center justify-between gap-6 px-4 py-3.5">
		<div class="min-w-0">
			<div class="text-xs font-semibold tracking-tight text-foreground">{title}</div>
			<p class="mt-0.5 text-[11px] leading-relaxed text-muted-foreground">{desc}</p>
		</div>
		<Switch {checked} onCheckedChange={set} aria-label={title} class="shrink-0" />
	</div>
{/snippet}

<Dialog.Root bind:open>
	<Dialog.Portal>
		<!-- The page is the preview, so the overlay only shades the side the panel is on and leaves the
		     rest readable. No blur: a full-window backdrop-filter is what WebKitGTK chokes on. -->
		<Dialog.Overlay
			class="bg-transparent bg-gradient-to-l from-black/50 via-black/15 to-transparent"
		/>
		<!-- Floats clear of the titlebar and the window's rounded corner: flush to the edge, its square
		     corner would poke out past the window's round one. -->
		<DialogPrimitive.Content
			data-home-layout-dialog
			data-slot="dialog-content"
			onInteractOutside={(e) => onWindowChrome(e) && e.preventDefault()}
			class="fixed bottom-3 right-3 top-12 z-50 flex w-[26rem] max-w-[calc(100%-1.5rem)] flex-col gap-2.5 p-2.5 sm:p-3 overflow-hidden border text-popover-foreground shadow-2xl outline-none duration-200 data-open:animate-in data-open:fade-in-0 data-open:slide-in-from-right-8 data-closed:animate-out data-closed:fade-out-0 data-closed:slide-out-to-right-8"
			style="border-radius: calc(var(--radius) * 2.33);"
		>
			<!-- Header (Clean, unboxed) -->
			<div class="w-full flex items-start gap-3 px-3 pt-2 pb-1 shrink-0">
				<span
					class="flex size-9 shrink-0 items-center justify-center bg-primary/14 text-primary shadow-xs ring-1 ring-primary/20"
					style="border-radius: calc(var(--radius) * 1.3);"
				>
					<HugeiconsIcon icon={DashboardSquareEditIcon} class="size-4.5" />
				</span>
				<div class="min-w-0 flex-1">
					<Dialog.Title class="font-heading text-sm font-semibold text-foreground">{t('home.edit_home')}</Dialog.Title>
					<Dialog.Description class="text-xs leading-relaxed text-muted-foreground mt-0.5">
						{t('home.edit_home_desc')}
					</Dialog.Description>
				</div>
				<Button
					variant="ghost"
					size="icon-sm"
					class="-mr-1 size-7 rounded-full text-muted-foreground hover:text-foreground hover:bg-foreground/10 shrink-0 cursor-pointer"
					aria-label={t('common.close')}
					onclick={() => (open = false)}
				>
					<HugeiconsIcon icon={Cancel01Icon} class="size-4" />
				</Button>
			</div>

			<!-- dragScroll: the section list is taller than the panel, and without an edge pull you can
			     only drop one somewhere already on screen. -->
			<div
				class="min-h-0 flex-1 w-full overflow-y-auto overflow-x-hidden px-0 py-2.5 space-y-3"
				{@attach (node) => dragScroll(node, SECTION_ROW_MIME)}
			>
				<h3 class="px-1 text-[11px] font-semibold uppercase tracking-[0.08em] text-muted-foreground">
					{t('home.look')}
				</h3>
				<div data-settings-card class="w-full divide-y divide-border/40 overflow-hidden border shadow-xs" style="border-radius: calc(max(0px, var(--radius) * 2.33 - 0.75rem));">
					<div class="px-4 py-3.5">
						<div class="text-xs font-semibold tracking-tight text-foreground">{t('home.card_size')}</div>
						<p class="mt-0.5 text-[11px] leading-relaxed text-muted-foreground">{t('home.card_size_desc')}</p>
						<!-- A radio group, not three buttons: arrow keys move between the sizes. -->
						<RadioGroup.Root
							value={personal.home.cards}
							onValueChange={(v) => saveHome({ cards: v as CardSize })}
							aria-label={t('home.card_size')}
							class="mt-3 grid grid-cols-3 gap-2"
						>
							{#each CARD_SIZES as size (size)}
								<RadioGroup.Item
									value={size}
									class="group flex cursor-pointer flex-col items-center gap-2 border border-border/60 px-2 pb-2.5 pt-3 text-xs font-semibold text-muted-foreground outline-none transition-all duration-180 hover:scale-[1.02] active:scale-[0.98] hover:border-foreground/25 hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring data-checked:border-primary data-checked:bg-primary/14 data-checked:text-primary data-checked:ring-1 data-checked:ring-primary/40 data-checked:shadow-xs"
									style="border-radius: calc(var(--radius) * 1.4); background: color-mix(in srgb, var(--sidebar) 30%, transparent);"
								>
									<span class="flex h-6 items-end gap-[3px]" aria-hidden="true">
										{#each Array(PREVIEW[size].n) as _, i (i)}
											<span
												class="rounded-[3px] bg-muted-foreground/30 transition-colors group-data-checked:bg-primary"
												style="width:{PREVIEW[size].px}px;height:{PREVIEW[size].px}px"
											></span>
										{/each}
									</span>
									{t(SIZE_LABEL[size])}
								</RadioGroup.Item>
							{/each}
						</RadioGroup.Root>
					</div>
					{@render toggleRow(t('home.mood_chips'), t('home.mood_chips_desc'), personal.home.chips, (on) =>
						saveHome({ chips: on })
					)}
					{@render toggleRow(
						t('home.artwork_backdrop'),
						t('home.artwork_backdrop_desc'),
						personal.home.backdrop,
						(on) => saveHome({ backdrop: on })
					)}
				</div>

				<div class="flex items-baseline justify-between gap-3 px-1 pt-1">
					<h3 class="text-[11px] font-semibold uppercase tracking-[0.08em] text-muted-foreground">
						{t('home.sections')}
					</h3>
					<div class="flex items-baseline gap-3">
						<span class="text-xs tabular-nums text-muted-foreground">
							{t('home.sections_shown', { shown: shownCount, total: rows.length })}
						</span>
						<button
							onclick={() => showAll(shownCount === 0)}
							disabled={!rows.length}
							class="cursor-pointer text-xs font-medium text-primary transition-all duration-150 hover:underline disabled:pointer-events-none disabled:opacity-50"
						>
							{shownCount === 0 ? t('home.turn_all_on') : t('home.turn_all_off')}
						</button>
					</div>
				</div>
				<div
					bind:this={list}
					role="list"
					data-settings-card
					class="w-full divide-y divide-border/40 overflow-hidden border shadow-xs"
					style="border-radius: calc(max(0px, var(--radius) * 2.33 - 0.75rem));"
				>
					{#each rows as row, i (row.key)}
						<div
							role="listitem"
							draggable="true"
							ondragstart={(e) => {
								dragging = i;
								if (!e.dataTransfer) return;
								e.dataTransfer.setData(SECTION_ROW_MIME, row.key);
								e.dataTransfer.effectAllowed = 'move';
							}}
							ondragover={(e) => {
								if (dragging === null || !e.dataTransfer?.types.includes(SECTION_ROW_MIME)) return;
								e.preventDefault();
								e.dataTransfer.dropEffect = 'move';
								const r = (e.currentTarget as HTMLElement).getBoundingClientRect();
								const past = e.clientY > r.top + r.height / 2;
								if (i > dragging ? past : !past) moveTo(i);
							}}
							ondragend={() => {
								dragging = null;
								commit();
							}}
							class="flex cursor-grab items-center gap-2.5 py-2.5 pl-2 pr-3.5 transition-colors {dragging ===
							i
								? 'bg-primary/10 opacity-70'
								: 'hover:bg-foreground/5'}"
						>
							<button
								data-grip={row.key}
								aria-label={t('home.move_section', { title: row.title })}
								onkeydown={(e) => {
									if (e.key !== 'ArrowUp' && e.key !== 'ArrowDown') return;
									e.preventDefault();
									nudge(i, e.key === 'ArrowUp' ? -1 : 1);
								}}
								class="flex size-7 shrink-0 cursor-grab items-center justify-center text-muted-foreground/50 outline-none transition-colors hover:text-foreground hover:bg-foreground/8 focus-visible:text-foreground focus-visible:ring-2 focus-visible:ring-ring"
								style="border-radius: calc(var(--radius) * 1.2);"
							>
								<HugeiconsIcon icon={DragDropVerticalIcon} class="size-4" />
							</button>
							<div class="flex size-7 shrink-0 items-center justify-center bg-foreground/6 text-foreground/70" style="border-radius: calc(var(--radius) * 1.2);">
								<HugeiconsIcon
									icon={OURS[row.key] ?? PlayListIcon}
									class="size-3.5 transition-colors {row.shown
										? 'text-primary'
										: 'text-muted-foreground/40'}"
								/>
							</div>
							<span
								class="min-w-0 flex-1 truncate text-xs font-medium transition-colors {row.shown
									? 'text-foreground'
									: 'text-muted-foreground/60'}"
								title={row.title}
							>
								{row.title}
							</span>
							<Switch
								size="sm"
								checked={row.shown}
								onCheckedChange={(on) => show(row, on)}
								aria-label={t('home.show_section', { title: row.title })}
								class="shrink-0"
							/>
						</div>
					{/each}
				</div>
				<p class="mt-2.5 px-1 text-[11px] leading-relaxed text-muted-foreground">{t('home.sections_hint')}</p>
			</div>

			<!-- Footer Box Card -->
			<div
				data-settings-card
				class="w-full flex items-center gap-2 border px-4 py-2.5 shrink-0 backdrop-blur-md shadow-xs"
				style="border-radius: calc(max(0px, var(--radius) * 2.33 - 0.75rem));"
			>
				<Button
					variant="ghost"
					size="sm"
					class="mr-auto text-muted-foreground hover:text-foreground hover:bg-foreground/8 h-8 px-3 text-xs gap-1.5 cursor-pointer rounded-full"
					style="border-radius: calc(var(--radius) * 1.4);"
					disabled={!customized}
					onclick={reset}
				>
					<HugeiconsIcon icon={RefreshIcon} class="size-3.5" />
					<span>{t('common.reset')}</span>
				</Button>
				<Button size="sm" class="h-8 px-4 text-xs font-semibold gap-1.5 shadow-xs cursor-pointer rounded-full" style="border-radius: calc(var(--radius) * 1.4);" onclick={() => (open = false)}>
					<HugeiconsIcon icon={Tick02Icon} class="size-3.5" />
					<span>{t('common.done')}</span>
				</Button>
			</div>

			<div class="sr-only" aria-live="polite">{announce}</div>
		</DialogPrimitive.Content>
	</Dialog.Portal>
</Dialog.Root>
