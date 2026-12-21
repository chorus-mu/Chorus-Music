<script lang="ts">
	import { page } from '$app/state';
	import { goto } from '$app/navigation';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		ShuffleIcon,
		Radio02Icon,
		MoreVerticalIcon,
		DashboardSquare02Icon,
		Share08Icon,
		UserBlock01Icon,
		BookmarkAdd02Icon,
		BookmarkCheck02Icon,
		ArrowRight01Icon,
		MusicNote01Icon
	} from '@hugeicons/core-free-icons';
	import ChorusDeckLoader from '$lib/components/ChorusDeckLoader.svelte';
	import TrackRow from '$lib/components/TrackRow.svelte';
	import ErrorState from '$lib/components/ErrorState.svelte';
	import Shelf from '$lib/components/Shelf.svelte';
	import * as api from '$lib/api';
	import type { ArtistPage, BrowseItem, PlaylistPage } from '$lib/api';
	import {
		addPick,
		personal,
		removePick,
		blockArtist,
		openShare,
		isSaved,
		playback,
		openAddToPlaylist,
		playFrom,
		startRadio,
		toast,
		noteLibrary,
		toggleSaved
	} from '$lib/player.svelte';
	import { getCached, putCached, onCacheUpdated } from '$lib/pagecache';
	import { anchorMenu, fitMenu, NO_ANCHOR } from '$lib/menu';
	import { t } from '$lib/i18n.svelte';
	import { appearance } from '$lib/theme.svelte';

	let artist = $state<ArtistPage | null>(null);
	let loading = $state(true);
	let error = $state<string | null>(null);
	let expanded = $state(false);
	let shuffleBusy = $state(false);
	let appearsOn = $state<BrowseItem[]>([]);

	const id = $derived(page.params.id ?? '');
	const nowId = $derived(playback.now?.videoId);
	// Saved to the library on this machine (the disconnected counterpart of subscribing).
	const savedHere = $derived(isSaved(id));

	async function load(cid: string) {
		const key = `artist:${cid}`;
		const hit = getCached<ArtistPage>(key);
		if (hit) {
			artist = hit;
			loading = false;
		} else {
			loading = true;
			artist = null;
		}
		error = null;
		expanded = false;
		appearsOn = getCached<BrowseItem[]>(`appears:${cid}`) ?? [];
		try {
			const fresh = await api.getArtist(cid);
			if (cid !== id) return; // superseded by navigation — drop the stale response
			artist = fresh;
			putCached(key, fresh);
			if (!appearsOn.length) loadAppearsOn(cid, fresh);
		} catch (e) {
			if (cid !== id) return;
			if (!hit) error = String(e);
		} finally {
			if (cid === id) loading = false;
		}
	}

	// Fetched after the page paints: it costs a second browse. Releases already on the artist's own
	// shelves (a single they co-lead) are dropped. A failure just leaves the shelf off.
	async function loadAppearsOn(cid: string, a: ArtistPage) {
		if (!a.topSongsId) return;
		try {
			const own = new Set(a.sections.flatMap((s) => s.items.map((i) => i.id)));
			const items = await api.getArtistAppearsOn(cid, a.topSongsId);
			if (cid !== id) return;
			appearsOn = items.filter((i) => !own.has(i.id));
			putCached(`appears:${cid}`, appearsOn);
		} catch {}
	}

	$effect(() => {
		if (!id) return;
		load(id);
		return onCacheUpdated((key) => {
			if (key === `artist:${id}`) load(id);
		});
	});

	// ⋯ options menu, positioned `fixed` at the button so it isn't clipped (matches the album page).
	let menuOpen = $state(false);
	let anchor = $state(NO_ANCHOR);

	function openMenu(e: MouseEvent) {
		anchor = anchorMenu(e);
		menuOpen = true;
	}

	// This artist as a card, for the sidebar's last-played sort and the Shortcuts grid.
	const asItem = (): BrowseItem => ({
		kind: 'artist',
		id,
		title: artist?.name ?? t('common.artist_singular'),
		subtitle: artist?.monthlyListeners,
		// Cards elsewhere carry the round avatar; the banner is only the fallback.
		thumbnail: artist?.avatar ?? artist?.thumbnail
	});

	// Shuffles the whole top-songs playlist (what "See all" opens), not just the 5 rows on this
	// page. The backend walks the continuation in the background, so playback starts immediately
	// on the first ~100. Artists without that playlist fall back to the visible rows.
	async function shuffle() {
		if (!artist || shuffleBusy) return;
		const pid = artist.topSongsId;
		if (pid) {
			const cid = id;
			shuffleBusy = true;
			try {
				const key = `playlist:${pid}`;
				const pl = getCached<PlaylistPage>(key) ?? (await api.getPlaylist(pid));
				if (cid !== id) return; // navigated away mid-fetch
				putCached(key, pl);
				if (pl.items.length) {
					playFrom(asItem(), pl.items, null, pid, true, pl.continuation);
					return;
				}
			} catch (e) {
				toast.error(String(e));
				return;
			} finally {
				shuffleBusy = false;
			}
		}
		if (artist.topSongs.length) playFrom(asItem(), artist.topSongs, null, undefined, true);
	}

	function showMore(section: { title: string; moreBrowseId?: string; moreParams?: string }) {
		const q = new URLSearchParams({ id: section.moreBrowseId!, title: section.title });
		if (section.moreParams) q.set('params', section.moreParams);
		goto(`/list?${q.toString()}`);
	}
</script>

{#if loading}
	<div class="flex h-full items-center justify-center"><ChorusDeckLoader screen={true} /></div>
{:else if error}
	<div class="p-6"><ErrorState message={error} onRetry={() => load(id)} /></div>
{:else if artist}
	<!-- Hero in a boxed card -->
	<div
		class="content-in relative mx-6 my-4 flex min-h-[40vh] flex-col justify-end overflow-hidden rounded-3xl border border-transparent bg-card/40 shadow-sm backdrop-blur-md"
		style="border-radius: calc(var(--radius) * 2.33);"
	>
		{#if artist.thumbnail || artist.avatar}
			<img
				src={artist.thumbnail || artist.avatar}
				alt=""
				class="absolute inset-0 h-full w-full object-cover"
				class:scale-110={appearance.blurPlaylistHeader}
				style:filter={appearance.blurPlaylistHeader ? 'blur(24px)' : undefined}
				style="mask-image: radial-gradient(ellipse 65% 55% at 55% 40%, black 15%, transparent 85%); -webkit-mask-image: radial-gradient(ellipse 65% 55% at 55% 40%, black 15%, transparent 85%);"
			/>
		{/if}
		<div
			class="absolute inset-0 bg-gradient-to-t from-background via-background/60 to-transparent"
		></div>
		<div class="relative max-w-3xl p-8">
			<h1 class="font-heading text-5xl font-bold tracking-tight drop-shadow-lg">{artist.name}</h1>
			{#if artist.monthlyListeners}
				<p class="mt-2 text-sm text-muted-foreground">
					{artist.monthlyListeners}
				</p>
			{/if}
			{#if artist.description}
				<p class="mt-3 max-w-2xl text-sm text-foreground/80 {expanded ? '' : 'line-clamp-2'}">
					{artist.description}
				</p>
				<button
					class="mt-1 text-xs font-semibold uppercase text-muted-foreground hover:text-foreground"
					onclick={() => (expanded = !expanded)}
				>
					{expanded ? t('common.less') : t('common.more')}
				</button>
			{/if}
			<div class="mt-5 flex items-center gap-3">
				<button
					class="flex items-center gap-2 rounded-full bg-primary px-5 py-2.5 text-sm font-semibold text-primary-foreground shadow-xs transition-all duration-150 hover:opacity-95 hover:scale-[1.02] active:scale-[0.98] disabled:opacity-50"
					onclick={shuffle}
					disabled={!artist.topSongs.length || shuffleBusy}
				>
					<HugeiconsIcon icon={ShuffleIcon} class="h-4 w-4" /> {t('common.shuffle')}
				</button>
				<!-- The deep counterpart to Shuffle above: that one is the finite top-songs playlist,
				     this one asks service for the artist's own endless mix. -->
				<button
					class="flex cursor-pointer items-center gap-2 rounded-full border border-transparent bg-card/60 px-5 py-2.5 text-sm font-semibold text-foreground shadow-xs backdrop-blur-md transition-all duration-150 hover:bg-card/90 hover:scale-[1.02] active:scale-[0.98]"
					onclick={() => startRadio('artist', id, artist?.name)}
				>
					<HugeiconsIcon icon={Radio02Icon} class="h-4 w-4" /> {t('common.radio')}
				</button>
				<button
					class="flex cursor-pointer items-center gap-2 rounded-full border px-5 py-2.5 text-sm font-semibold transition-all duration-150 hover:scale-[1.02] active:scale-[0.98] {savedHere
						? 'border-transparent bg-primary/14 text-primary shadow-xs'
						: 'border-transparent bg-card/60 text-foreground shadow-xs backdrop-blur-md hover:bg-card/90'}"
					onclick={() =>
						toast.success(
							toggleSaved(asItem()) ? t('library.in_library') : t('common.remove')
						)}
				>
					<HugeiconsIcon
						icon={BookmarkAdd02Icon}
						altIcon={BookmarkCheck02Icon}
						showAlt={savedHere}
						class="h-4 w-4"
					/>
					{savedHere ? t('library.in_library') : t('library.save_to_library')}
				</button>
				<button
					class="flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border border-transparent bg-card/60 text-muted-foreground shadow-xs backdrop-blur-md transition-all duration-150 hover:bg-card/90 hover:text-foreground active:scale-95"
					onclick={openMenu}
					aria-label={t('common.more')}
				>
					<HugeiconsIcon icon={MoreVerticalIcon} class="h-5 w-5" />
				</button>
			</div>
		</div>
	</div>

	<div class="content-in flex flex-col gap-8 p-6 pt-2">
		{#if artist.topSongs.length}
			<section>
				<div class="mb-3 flex items-center justify-between gap-3">
					<div class="flex items-center gap-2.5 min-w-0">
						<div
							class="flex size-7 shrink-0 items-center justify-center rounded-xl bg-primary/14 text-primary shadow-xs "
						>
							<HugeiconsIcon icon={MusicNote01Icon} class="size-4" />
						</div>
						{#if artist.topSongsId}
							<button
								class="min-w-0 cursor-pointer text-left hover:underline"
								onclick={() => goto(`/playlist/${artist!.topSongsId}`)}
								title={t('common.see_all')}
							>
								<h2 class="truncate font-heading text-lg font-bold tracking-tight text-foreground">{t('artist.top_songs')}</h2>
							</button>
						{:else}
							<h2 class="truncate font-heading text-lg font-bold tracking-tight text-foreground">{t('artist.top_songs')}</h2>
						{/if}
					</div>
					{#if artist.topSongsId}
						<button
							class="flex shrink-0 cursor-pointer items-center gap-1 rounded-full border border-transparent bg-foreground/5 px-3 py-1 text-xs font-medium text-muted-foreground transition-all duration-150 hover:bg-foreground/10 hover:text-foreground active:scale-95"
							onclick={() => goto(`/playlist/${artist!.topSongsId}`)}
						>
							<span>{t('common.see_all')}</span>
							<HugeiconsIcon icon={ArrowRight01Icon} class="h-3.5 w-3.5" />
						</button>
					{/if}
				</div>
				<div class="flex flex-col gap-1.5">
					{#each artist.topSongs as song, i (song.video_id + i)}
						<TrackRow
							{song}
							showPlayCount
							active={song.video_id === nowId}
							onplay={() => playFrom(asItem(), artist!.topSongs, i)}
							onAdd={() => openAddToPlaylist(song)}
						/>
					{/each}
				</div>
			</section>
		{/if}

		{#each artist.sections as section, i (i + ':' + section.title)}
			<Shelf
				title={section.title}
				items={section.items}
				onMore={section.moreBrowseId ? () => showMore(section) : undefined}
			/>
		{/each}

		{#if appearsOn.length}
			<Shelf title={t('artist.appears_on')} items={appearsOn} />
		{/if}
	</div>
{/if}

{#if menuOpen}
	<button
		class="fixed inset-0 z-40 cursor-default"
		onclick={() => (menuOpen = false)}
		oncontextmenu={(e) => {
			e.preventDefault();
			menuOpen = false;
		}}
		aria-label={t('common.close')}
	></button>
	<div
		class="fixed z-50 min-w-52 animate-in rounded-2xl border border-transparent bg-popover/95 p-1.5 text-popover-foreground shadow-2xl backdrop-blur-xl duration-150 fade-in-0 zoom-in-95"
		style="border-radius: calc(var(--radius) * 1.4); {anchor.style}"
		{@attach fitMenu(anchor)}
	>
		<button
			class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15"
			onclick={() => {
				menuOpen = false;
				const it = asItem();
				personal.picks.some((p) => p.id === it.id) ? removePick(it.id) : addPick(it);
			}}
		>
			<HugeiconsIcon icon={DashboardSquare02Icon} class="h-4 w-4 text-muted-foreground" /> {personal.picks.some((p) => p.id === asItem().id) ? 'Unpin from Speed dial' : 'Pin to Speed dial'}
		</button>
		<button
			class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15"
			onclick={() => {
				menuOpen = false;
				openShare(asItem());
			}}
		>
			<HugeiconsIcon icon={Share08Icon} class="h-4 w-4 text-muted-foreground" /> {t('player.share')}
		</button>
		{#if artist?.name}
			<button
				class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15 text-destructive"
				onclick={() => {
					menuOpen = false;
					blockArtist(id, artist!.name!);
				}}
			>
				<HugeiconsIcon icon={UserBlock01Icon} class="h-4 w-4" /> {t('player.block_artist')}
			</button>
		{/if}
	</div>
{/if}
