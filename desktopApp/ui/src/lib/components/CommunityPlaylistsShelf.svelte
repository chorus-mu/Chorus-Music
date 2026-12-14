<script lang="ts">
	import { onMount } from 'svelte';
	import Shelf from './Shelf.svelte';
	import { t } from '$lib/i18n.svelte';
	import * as api from '$lib/api';
	import { fetchCommunityPlaylistItems } from '$lib/recommendations';
	import { UserMultiple02Icon } from '@hugeicons/core-free-icons';
	import type { BrowseItem } from '$lib/api';

	let items = $state<BrowseItem[]>([]);

	onMount(async () => {
		try {
			const artistsRaw = await api.topArtists(3).catch(() => []);
			const artists = artistsRaw.flatMap((a) => (a.id ? [{ id: a.id, name: a.name }] : []));
			items = await fetchCommunityPlaylistItems(artists);
		} catch {}
	});
</script>

{#if items.length > 0}
	<Shelf
		title={t('home.community_playlists')}
		{items}
		community={true}
		queueAll={false}
		icon={UserMultiple02Icon}
	/>
{/if}
