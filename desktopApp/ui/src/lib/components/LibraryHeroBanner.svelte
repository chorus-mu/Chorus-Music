<script lang="ts">
	import type { Snippet } from 'svelte';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import type { FavouriteIcon } from '@hugeicons/core-free-icons';

	let {
		title,
		subtitle,
		gradientStart,
		gradientEnd,
		icon,
		actions,
		trailing
	}: {
		title: string;
		subtitle?: string;
		gradientStart: string;
		gradientEnd: string;
		icon: typeof FavouriteIcon;
		actions?: Snippet;
		trailing?: Snippet;
	} = $props();
</script>

<div class="relative mb-5 overflow-hidden rounded-2xl border">
	<div
		class="pointer-events-none absolute inset-0 opacity-45 blur-2xl"
		style="background: linear-gradient(135deg, {gradientStart}, {gradientEnd});"
	></div>
	<div
		class="pointer-events-none absolute inset-0 bg-gradient-to-r from-background/85 via-background/75 to-background/60"
	></div>
	<div class="relative flex flex-wrap items-center gap-5 p-5">
		<div
			style="background: linear-gradient(135deg, {gradientStart}, {gradientEnd});"
			class="relative flex h-28 w-28 shrink-0 items-center justify-center overflow-hidden rounded-3xl border border-transparent shadow-lg"
		>
			<svg
				aria-hidden="true"
				viewBox="0 0 120 120"
				class="pointer-events-none absolute inset-0 h-full w-full"
			>
				<circle cx="104" cy="36" r="52" fill="white" fill-opacity="0.14" />
				<circle
					cx="104"
					cy="36"
					r="32"
					fill="none"
					stroke="white"
					stroke-opacity="0.22"
					stroke-width="2"
				/>
			</svg>
			<div
				class="relative z-10 flex h-14 w-14 items-center justify-center rounded-2xl border border-transparent bg-white/24 backdrop-blur-xs"
			>
				<HugeiconsIcon {icon} class="h-7 w-7 text-white" />
			</div>
		</div>

		<div class="min-w-0 flex-1">
			<h2 class="font-heading text-2xl font-bold tracking-tight">
				{title}
			</h2>
			{#if subtitle}
				<p class="mt-0.5 text-sm text-muted-foreground">
					{subtitle}
				</p>
			{/if}
			{#if actions}
				<div class="mt-3 flex flex-wrap items-center gap-2">
					{@render actions()}
				</div>
			{/if}
		</div>

		{#if trailing}
			{@render trailing()}
		{/if}
	</div>
</div>
