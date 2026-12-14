<script lang="ts">
	// One header for every section on home (and every shelf elsewhere), so the page reads as one
	// document instead of a stack of unrelated widgets.
	//
	// Type does the work a rule used to. There was a line from the title out to the trailing action,
	// on every section of every page, and with a dozen shelves that is a dozen lines boxing the feed
	// in (#319). A title set larger and bolder than anything in the row under it separates the
	// sections on its own, with the page's spacing between them.
	import { HugeiconsIcon, type IconSvgElement } from '@hugeicons/svelte';
	import { ArrowRight01Icon } from '@hugeicons/core-free-icons';
	import type { Snippet } from 'svelte';
	import { t } from '$lib/i18n.svelte';
	import { thumb } from '$lib/thumb';

	let {
		title,
		icon,
		avatar,
		strokeWidth,
		onMore,
		moreLabel,
		children
	}: {
		title: string;
		/** Says what the section holds at a glance. Optional: not every section has a kind. */
		icon?: IconSvgElement;
		/** Seed thumbnail / avatar image when available. */
		avatar?: string;
		/** The icon's line weight, where a page draws its icons heavier than the default. */
		strokeWidth?: number;
		/** Renders the trailing "See all"; the title becomes a second way to click it. */
		onMore?: () => void;
		moreLabel?: string;
		/** Controls at the far end, before "See all". */
		children?: Snippet;
	} = $props();
	const more = $derived(moreLabel ?? t('common.see_all'));
</script>

<div class="mb-4 flex items-center gap-2.5">
	{#if avatar}
		<img
			src={thumb(avatar, 64)}
			alt=""
			class="h-7 w-7 shrink-0 rounded-xl object-cover shadow-2xs"
			style="border-radius: calc(var(--radius) * 1.1);"
		/>
	{:else if icon}
		<!-- Keyed: HugeiconsIcon freezes `icon` at mount, and a shelf can settle on a different kind
		     once its items arrive. -->
		{#key icon}
			<div
				class="flex size-7 shrink-0 items-center justify-center rounded-xl bg-primary/14 text-primary shadow-xs ring-1 ring-primary/20"
				style="border-radius: calc(var(--radius) * 1.1);"
			>
				<HugeiconsIcon {icon} {strokeWidth} class="size-4" />
			</div>
		{/key}
	{/if}
	{#if onMore}
		<button class="min-w-0 cursor-pointer text-left" onclick={onMore} title="{more} {title}">
			<h2 class="truncate font-heading text-xl font-bold tracking-tight hover:underline">{title}</h2>
		</button>
	{:else}
		<h2 class="min-w-0 truncate font-heading text-xl font-bold tracking-tight">{title}</h2>
	{/if}
	<div class="min-w-6 flex-1"></div>
	{@render children?.()}
	{#if onMore}
		<button
			class="flex shrink-0 cursor-pointer items-center gap-1 rounded-full border border-border/40 bg-foreground/5 px-2.5 py-1 text-xs font-medium text-muted-foreground transition-all duration-150 hover:bg-foreground/10 hover:text-foreground active:scale-95"
			onclick={onMore}
		>
			<span>{more}</span>
			<HugeiconsIcon icon={ArrowRight01Icon} class="h-3.5 w-3.5" />
		</button>
	{/if}
</div>
