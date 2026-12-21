<script lang="ts">
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		NoInternetIcon,
		PlayIcon,
		Search01Icon
	} from '@hugeicons/core-free-icons';
	import SectionHeading from './SectionHeading.svelte';
	import { library, playSong } from '$lib/player.svelte';
	import { asSong } from '$lib/browse';
	import { thumb } from '$lib/thumb';
	import { t } from '$lib/i18n.svelte';

	let query = $state('');

	const offlineTracks = $derived(
		library.items
			.filter((i) => i.kind === 'song')
			.filter(
				(i) =>
					!query.trim() ||
					i.title.toLowerCase().includes(query.toLowerCase()) ||
					(i.subtitle && i.subtitle.toLowerCase().includes(query.toLowerCase()))
			)
	);
</script>

<section class="flex flex-col gap-3 rounded-3xl border border-transparent bg-foreground/5 p-6">
	<div class="flex items-center justify-between">
		<div class="flex items-center gap-3">
			<div class="flex h-10 w-10 items-center justify-center rounded-2xl bg-primary/10 text-primary">
				<HugeiconsIcon icon={NoInternetIcon} class="h-5 w-5" />
			</div>
			<div>
				<h2 class="text-base font-bold text-foreground">Offline Sanctuary</h2>
				<p class="text-xs text-muted-foreground">Playing from cached and saved library</p>
			</div>
		</div>

		{#if library.items.length > 5}
			<div class="relative w-48">
				<HugeiconsIcon
					icon={Search01Icon}
					class="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-muted-foreground"
				/>
				<input
					type="search"
					bind:value={query}
					placeholder="Search cached..."
					class="h-8 w-full rounded-full border border-transparent bg-background/50 pl-8 pr-3 text-xs text-foreground focus:border-transparent focus:outline-hidden"
				/>
			</div>
		{/if}
	</div>

	{#if offlineTracks.length === 0}
		<p class="py-4 text-center text-xs text-muted-foreground">
			No offline tracks available yet. Tracks you play and save to library will appear here.
		</p>
	{:else}
		<div class="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
			{#each offlineTracks.slice(0, 9) as item (item.id)}
				<div
					class="group flex cursor-pointer items-center gap-3 rounded-xl bg-background/40 p-2 transition-colors hover:bg-background/80"
					role="button"
					tabindex="0"
					onclick={() => playSong(asSong(item))}
					onkeydown={(e) => {
						if (e.key === 'Enter' || e.key === ' ') {
							e.preventDefault();
							playSong(asSong(item));
						}
					}}
				>
					<div class="relative h-11 w-11 shrink-0 overflow-hidden rounded-lg bg-muted">
						{#if item.thumbnail}
							<img src={thumb(item.thumbnail, 100)} alt="" class="h-full w-full object-cover" />
						{/if}
						<div
							class="absolute inset-0 flex items-center justify-center bg-black/40 opacity-0 transition-opacity group-hover:opacity-100"
						>
							<HugeiconsIcon icon={PlayIcon} class="h-4 w-4 fill-current text-white" />
						</div>
					</div>
					<div class="min-w-0 flex-1">
						<div class="truncate text-xs font-semibold text-foreground">{item.title}</div>
						{#if item.subtitle}
							<div class="truncate text-[0.6875rem] text-muted-foreground">{item.subtitle}</div>
						{/if}
					</div>
				</div>
			{/each}
		</div>
	{/if}
</section>
