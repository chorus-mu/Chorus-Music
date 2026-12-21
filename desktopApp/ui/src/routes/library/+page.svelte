<script module lang="ts">
	// Module scope, so returning to the library (back from an album you opened, or via the sidebar)
	// keeps the tab you were on instead of snapping to All.
	let lastTab: string | null = null;
</script>

<script lang="ts">
	import { onMount, untrack } from 'svelte';
	import { page } from '$app/state';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		Add01Icon,
		CloudSyncIcon,
		CloudUploadIcon,
		DriveIcon,
		MusicNote01Icon,
		MusicNoteSquare02Icon,
		Playlist02Icon,
		SpotifyIcon,
		SquareStackIcon,
		UserSharingIcon
	} from '@hugeicons/core-free-icons';
	import { Button } from '$lib/components/ui/button';
	import * as Tabs from '$lib/components/ui/tabs';
	import * as Tooltip from '$lib/components/ui/tooltip';
	import LibrarySongs from '$lib/components/LibrarySongs.svelte';
	import LibraryHeroBanner from '$lib/components/LibraryHeroBanner.svelte';
	import LibraryQuickCards from '$lib/components/LibraryQuickCards.svelte';
	import LocalMusic from '$lib/components/LocalMusic.svelte';
	import MediaCard from '$lib/components/MediaCard.svelte';
	import MediaCardSkeleton from '$lib/components/MediaCardSkeleton.svelte';
	import ErrorState from '$lib/components/ErrorState.svelte';
	import type { BrowseItem } from '$lib/api';
	import {
		personal,
		toast,
		library,
		loadLibrary,
		loadLibraryExtras,
		loadUploadAlbums,
		openNewPlaylist
	} from '$lib/player.svelte';
	import { mergeSaved } from '$lib/personal';
	import { reveal } from '$lib/reveal.svelte';
	import { t } from '$lib/i18n.svelte';
	import { openImport } from '$lib/import.svelte';
	import { appearance } from '$lib/theme.svelte';

	// `?tab=local` so anything that sends you back here (an album whose files were deleted) lands
	// on the tab you came from instead of a connect prompt.
	let tab = $state(page.url.searchParams.get('tab') ?? lastTab ?? appearance.defaultLibraryTab);
	$effect(() => {
		lastTab = tab;
	});
	// Uploads splits three ways (all / songs / albums): uploaded albums are a card grid rather than rows.
	let uploadTab = $state('all');

	// Everything here lives in the shared `library` store, so a revisit renders the cached grid
	// immediately and the forced refresh below swaps in fresh data behind it.
	const playlists = $derived(mergeSaved(personal, library.items, 'playlist'));
	const albums = $derived(mergeSaved(personal, library.albums, 'album'));
	const artists = $derived(mergeSaved(personal, library.artists, 'artist'));
	const all = $derived([...playlists, ...albums, ...artists]);
	const rvAll = reveal();
	const rvPlaylists = reveal();
	const rvAlbums = reveal();
	const rvArtists = reveal();
	const rvUploadsAll = reveal();
	const rvUploadAlbums = reveal();
	const loading = $derived((library.loading || library.extrasLoading) && !all.length);
	const error = $derived(library.error ?? library.extrasError);

	onMount(load);

	// Only when the tab is opened: most accounts have no uploads at all, so this stays off the
	// Library's own load. `untrack` because the loader writes the very state it reads to decide
	// whether to run, which would otherwise re-trigger this effect forever.
	$effect(() => {
		if (tab === 'uploads') untrack(() => loadUploadAlbums());
	});

	function load() {
		loadLibrary(true);
		loadLibraryExtras(true);
	}
</script>

{#snippet grid(items: BrowseItem[], empty: string, rv: ReturnType<typeof reveal>, nudge = false)}
	{#if items.length}
		<div class="card-grid content-in">
			{#each items.slice(0, rv.count(items.length)) as item (item.kind + item.id)}
				<MediaCard {item} />
			{/each}
		</div>
		<!-- Outside the grid, or it would be laid out as a cell. -->
		{#if rv.more(items.length)}<div {@attach rv.sentinel}></div>{/if}
	{:else}
		<p class="text-sm text-muted-foreground">{empty}</p>
		<!-- An empty library is most likely a new one, and a new one is often someone coming from
		     Spotify (#375). Gone as soon as there is anything here, so it never needs dismissing. -->
		{#if nudge}
		<button
			class="mt-4 flex max-w-md cursor-pointer items-center gap-4 rounded-2xl border p-4 text-left transition-colors hover:bg-accent/10"
			onclick={() => openImport()}
		>
			<HugeiconsIcon icon={SpotifyIcon} class="h-8 w-8 shrink-0 text-primary" />
			<span>
				<span class="flex items-center gap-2 text-sm font-medium">
					{t('import.nudge_title')}
				</span>
				<span class="block text-xs text-muted-foreground">{t('import.nudge_desc')}</span>
			</span>
		</button>
		{/if}
	{/if}
{/snippet}

<div class="p-6">
	<div class="mb-6 flex flex-wrap items-center justify-between gap-3">
		<div class="flex items-center gap-3">
			<div
				class="flex size-9 shrink-0 items-center justify-center bg-primary/14 text-primary shadow-xs "
				style="border-radius: calc(var(--radius) * 1.3);"
			>
				<HugeiconsIcon icon={SquareStackIcon} class="size-5" />
			</div>
			<h1 class="font-heading text-3xl font-bold tracking-tight text-foreground">{t('library.title')}</h1>
		</div>
		<div class="flex items-center gap-2">
			<Button
				variant="outline"
				size="sm"
				class="gap-2"
				title={t('import.button_tooltip')}
				onclick={() => openImport()}
			>
				<HugeiconsIcon icon={SpotifyIcon} class="h-4 w-4" /> {t('import.button')}
			</Button>
			<!-- disconnected too: a playlist can live on this machine with no account (#251). -->
			<Button variant="outline" size="sm" class="gap-2" onclick={() => openNewPlaylist()}>
				<HugeiconsIcon icon={Add01Icon} class="h-4 w-4" /> {t('nav.new_playlist')}
			</Button>
		</div>
	</div>


	<!-- The tabs always render: Local music needs neither an account nor a connection. -->
	<Tabs.Root bind:value={tab}>
		<Tabs.List class="mb-5 rounded-2xl border border-transparent bg-card/60 p-1 shadow-xs" style="border-radius: calc(var(--radius) * 1.6);">
			<Tabs.Trigger value="all">
				<HugeiconsIcon icon={SquareStackIcon} class="h-4 w-4" /> {t('common.all')}
			</Tabs.Trigger>
			<Tabs.Trigger value="playlists">
				<HugeiconsIcon icon={Playlist02Icon} class="h-4 w-4" /> {t('library.playlists_tab')}
			</Tabs.Trigger>
			<Tabs.Trigger value="albums">
				<HugeiconsIcon icon={MusicNoteSquare02Icon} class="h-4 w-4" /> {t('library.albums_tab')}
			</Tabs.Trigger>
			<Tabs.Trigger value="artists">
				<HugeiconsIcon icon={UserSharingIcon} class="h-4 w-4" /> {t('library.artists_tab')}
			</Tabs.Trigger>
			<Tabs.Trigger value="songs">
				<HugeiconsIcon icon={MusicNote01Icon} class="h-4 w-4" /> {t('library.songs_tab')}
			</Tabs.Trigger>
			<Tabs.Trigger value="local">
				<HugeiconsIcon icon={DriveIcon} class="h-4 w-4" /> {t('library.local_tab')}
			</Tabs.Trigger>
		</Tabs.List>
		<!-- Every branch below is gated on `tab`, because bits-ui never unmounts an inactive panel: it
		     renders every one and hides the inactive ones. Left alone, opening Library builds each card twice
		     (once for All, once for its own tab) and mounts the whole Local tab, disk scan included,
		     for a panel you cannot see. -->
		<!-- Songs and Local stand apart: one is a track list rather than a card grid, the
		     other needs neither an account nor a connection, and the states below fit neither of them. -->
		<Tabs.Content value="songs">
			{#if tab === 'songs'}
				<LibrarySongs />
			{/if}
		</Tabs.Content>
		<Tabs.Content value="local">{#if tab === 'local'}<LocalMusic />{/if}</Tabs.Content>
		{#if tab === 'local' || tab === 'songs'}
			<!-- nothing else: the grid states below have no bearing on these three -->
		{:else if loading}
			<div class="card-grid">
				{#each Array(12) as _, i (i)}
					<MediaCardSkeleton />
				{/each}
			</div>
		{:else if error && !all.length}
			<!-- Only when there is nothing to fall back on. Now that the grid is cached across visits, a
			     refresh that fails should leave the library you were looking at on screen. -->
			<ErrorState message={error} onRetry={load} />
		{:else}
			<Tabs.Content value="all">
				{#if tab === 'all'}
					<LibraryQuickCards onSelectTab={(next) => (tab = next)} />
					{@render grid(
						all,
						t('library.empty'),
						rvAll,
						true
					)}
				{/if}
			</Tabs.Content>
			<Tabs.Content value="playlists">
				{#if tab === 'playlists'}
					{@render grid(
						playlists,
						t('library.no_saved_playlists'),
						rvPlaylists,
						true
					)}
				{/if}
			</Tabs.Content>
			<Tabs.Content value="albums">
				{#if tab === 'albums'}
					<LibraryHeroBanner
						title={t('library.albums_tab')}
						subtitle="{albums.length} saved albums"
						gradientStart="#3949AB"
						gradientEnd="#7E57C2"
						icon={MusicNote01Icon}
					/>
					{@render grid(
						albums,
						t('library.no_saved_albums'),
						rvAlbums
					)}
				{/if}
			</Tabs.Content>
			<Tabs.Content value="artists">
				{#if tab === 'artists'}
					<LibraryHeroBanner
						title="Followed Artists"
						subtitle="{artists.length} subscribed"
						gradientStart="#880E4F"
						gradientEnd="#EC407A"
						icon={UserSharingIcon}
					/>
					{@render grid(artists, t('library.no_saved_artists'), rvArtists)}
				{/if}
			</Tabs.Content>
		{/if}
	</Tabs.Root>
</div>
