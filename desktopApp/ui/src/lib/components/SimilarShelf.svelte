<script lang="ts">
	import { onMount } from 'svelte';
	import Shelf from './Shelf.svelte';
	import { personal } from '$lib/player.svelte';
	import { fetchSimilarShelves, type SimilarShelfData } from '$lib/recommendations';
	import { MusicNote01Icon, UserMultiple02Icon, CdIcon } from '@hugeicons/core-free-icons';

	let { initialShelves }: { initialShelves?: SimilarShelfData[] } = $props();

	let loadedShelves = $state<SimilarShelfData[]>([]);
	const shelves = $derived(
		initialShelves && initialShelves.length > 0 ? initialShelves : loadedShelves
	);
	let loading = $state(false);

	onMount(async () => {
		if (!initialShelves || initialShelves.length === 0) {
			loading = true;
			try {
				loadedShelves = await fetchSimilarShelves();
			} finally {
				loading = false;
			}
		}
	});
</script>

{#if shelves.length > 0}
	{#each shelves as shelf (shelf.id)}
		<Shelf
			title={shelf.title}
			items={shelf.items}
			size={personal.home.cards}
			queueAll={false}
			rich={shelf.kind === 'song' ? false : true}
			avatar={shelf.avatar}
			icon={shelf.kind === 'song'
				? MusicNote01Icon
				: shelf.kind === 'album'
					? CdIcon
					: UserMultiple02Icon}
		/>
	{/each}
{/if}
