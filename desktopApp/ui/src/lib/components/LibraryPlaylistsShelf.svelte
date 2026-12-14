<script lang="ts">
	import Shelf from './Shelf.svelte';
	import { t } from '$lib/i18n.svelte';
	import { library, personal } from '$lib/player.svelte';
	import { PlayListIcon } from '@hugeicons/core-free-icons';

	const playlists = $derived(
		library.items.filter((it) => it.kind === 'playlist')
	);
</script>

{#if playlists.length > 0}
	<Shelf
		title={t('home.library_playlists')}
		items={playlists}
		size={personal.home.cards}
		queueAll={false}
		icon={PlayListIcon}
	/>
{/if}
