<script lang="ts">
  import { page } from "$app/state";
  import { goto } from "$app/navigation";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    PlayIcon,
    MoreVerticalIcon,
    ShuffleIcon,
    PlayListAddIcon,
    Radio02Icon,
    ArrowUpNarrowWideIcon,
    ArrowDownWideNarrowIcon,
    DashboardSquare02Icon,
    Share08Icon,
    BookmarkAdd02Icon,
    BookmarkCheck02Icon,
  } from "@hugeicons/core-free-icons";
  import TrackRow from "$lib/components/TrackRow.svelte";
  import TrackSelectionBar from "$lib/components/TrackSelectionBar.svelte";
  import TrackSelectButton from "$lib/components/TrackSelectButton.svelte";
  import { trackSelection } from "$lib/selection.svelte";
  import TrackFilter, {
    filterTracks,
  } from "$lib/components/TrackFilter.svelte";
  import ChorusDeckLoader from "$lib/components/ChorusDeckLoader.svelte";
  import Shelf from "$lib/components/Shelf.svelte";
  import ErrorState from "$lib/components/ErrorState.svelte";
  import ArtistLine from "$lib/components/ArtistLine.svelte";
  import ExplicitIcon from "$lib/components/ExplicitIcon.svelte";
  import * as api from "$lib/api";
  import type { AlbumPage, BrowseItem } from "$lib/api";
  import {
    addPick,
    personal,
    removePick,
    openShare,
    enqueue,
    isSaved,
    playback,
    openAddManyToPlaylist,
    playFrom,
    startRadio,
    toast,
    noteLibrary,
    toggleSaved,
  } from "$lib/player.svelte";
  import { getCached, putCached, onCacheUpdated } from "$lib/pagecache";
  import { thumb } from "$lib/thumb";
  import { appearance } from "$lib/theme.svelte";
  import { anchorMenu, fitMenu, NO_ANCHOR, toBody } from "$lib/menu";
  import { t } from "$lib/i18n.svelte";

  let album = $state<AlbumPage | null>(null);
  let loading = $state(true);
  let error = $state<string | null>(null);
  let expanded = $state(false);
  // ⋯ options menu, `fixed` and anchored under the button so the header can't clip it.
  let menuOpen = $state(false);
  let anchor = $state(NO_ANCHOR);

  function openMenu(e: MouseEvent) {
    anchor = anchorMenu(e);
    menuOpen = true;
  }
  // Header filter box: matches title / artist / album.
  let query = $state("");

  const id = $derived(page.params.id ?? "");
  // The rows actually on screen. Identical to `album.items` with no query typed.
  const shown = $derived(filterTracks(album?.items ?? [], query));
  const selection = trackSelection(
    () => album?.items ?? [],
    () => shown,
    () => id,
  );
  // A local album has no service playlist behind it: nothing to save or add to a playlist.
  // Playing, shuffling and Shortcuts all work exactly the same.
  const isLocal = $derived(api.isLocalId(id));
  const nowId = $derived(playback.now?.videoId);

  async function load(aid: string) {
    const key = `album:${aid}`;
    const hit = getCached<AlbumPage>(key);
    if (hit) {
      album = hit;
      loading = false;
    } else {
      loading = true;
      album = null;
    }
    error = null;
    expanded = false;
    query = "";
    try {
      const fresh = await api.getAlbum(aid);
      if (aid !== id) return; // superseded by navigation — drop the stale response
      album = fresh;
      putCached(key, fresh);
    } catch (e) {
      if (aid !== id) return;
      if (!hit) error = String(e);
    } finally {
      if (aid === id) loading = false;
    }
  }

  $effect(() => {
    if (!id) return;
    load(id);
    return onCacheUpdated((key) => {
      if (key === `album:${id}`) load(id);
    });
  });

  // A local track deleted off disk vanishes from the open page too, header count included: the
  // page is rebuilt from SQLite (already pruned) rather than patched, so nothing can go stale.
  // An album whose last file is gone has no page left to show — step back to the library.
  $effect(() => {
    const un = api.onLocalChanged(async (removed) => {
      const a = album;
      if (!isLocal || !a) return;
      const gone = new Set(removed);
      const items = a.items.filter((i) => !gone.has(i.video_id));
      if (items.length === a.items.length) return; // not this album
      a.items = items; // the row goes now; the refetch below repairs the header counts
      await load(id);
      if (!album?.items.length) goto("/library?tab=local");
    });
    return () => un.then((f) => f());
  });

  // This album as a card, for the sidebar's last-played sort and the Shortcuts grid.
  const asItem = (): BrowseItem => ({
    // A local artist opens this route too — it stays an artist on the Shortcuts grid, so the
    // tile keeps its circle (see browse.ts `hrefFor`).
    kind: id.startsWith(api.LOCAL_ARTIST_PREFIX) ? "artist" : "album",
    id,
    title: album?.title ?? "Album",
    subtitle: album?.artist,
    thumbnail: album?.thumbnail,
    // Recently played keeps this object as the card it draws, so without the flag an album
    // played from its own page would lose the mark it has everywhere else.
    explicit: album?.explicit,
  });

  // `start` indexes the rows on screen, which a filter narrows. The queue is always the whole
  // album: the search box finds a track, it doesn't decide what plays after it, so playing a
  // match has to leave the same queue behind as scrolling to that row would.
  function playAll(start: number | null) {
    if (!album) return;
    const at = start === null ? null : album.items.indexOf(shown[start]);
    playFrom(asItem(), album.items, at === -1 ? null : at, album.playlistId);
  }
  function radio() {
    if (!album?.playlistId) return;
    menuOpen = false;
    startRadio("playlist", album.playlistId, album.title);
  }
  function shuffle() {
    if (!album?.items.length) return;
    menuOpen = false;
    // Real order + shuffle flag — the backend shuffles (fresh each time, restorable).
    playFrom(asItem(), album.items, null, album.playlistId, true);
  }
  // Saved on service (connected) or on this machine (disconnected, and anything saved before the
  // user ever connected). The button reads both, so a local save can't show as "Save to library"
  // while its tile sits in the library.
  const savedHere = $derived(isSaved(id));
  const inLibrary = $derived((album?.inLibrary ?? false) || savedHere);

  // connected, saving an album is a "like" on its audio playlist: optimistic, the button flips now
  // and reverts if service rejects it (mutating `album` updates the page cache, which holds this
  // same object). disconnected there is nobody to tell, so it goes in the local library instead.
  let savingLibrary = $state(false);
  async function toggleLibrary() {
    const a = album;
    if (!a || savingLibrary) return;
    const next = !inLibrary;
    toggleSaved(asItem());
    toast.success(
      next ? t("library.saved_to_library") : t("toasts.removed_from_library"),
    );
  }

  function queue(next: boolean) {
    if (!album?.items.length) return;
    menuOpen = false;
    enqueue(album.items, next, album.title, album.continuation);
  }

  function saveToPlaylist() {
    if (!album?.items.length) return;
    menuOpen = false;
    openAddManyToPlaylist(album.items);
  }

  // A shelf's "See all" opens the same grid route the artist page uses.
  function showMore(s: {
    title: string;
    moreBrowseId?: string;
    moreParams?: string;
  }) {
    const q = new URLSearchParams({ id: s.moreBrowseId!, title: s.title });
    if (s.moreParams) q.set("params", s.moreParams);
    goto(`/list?${q.toString()}`);
  }
</script>

{#if loading}
  <div class="flex h-full items-center justify-center">
    <ChorusDeckLoader screen={true} />
  </div>
{:else if error}
  <div class="p-6"><ErrorState message={error} onRetry={() => load(id)} /></div>
{:else if album}
  <!-- Header with the album cover as a hero backdrop in a modern card -->
  <div
    class="content-in relative mx-6 my-4 flex min-h-[34vh] shrink-0 items-end gap-6 overflow-hidden rounded-3xl border border-transparent bg-card/40 p-6 shadow-sm backdrop-blur-md"
    style="border-radius: calc(var(--radius) * 2.33);"
  >
    <!-- The wash and its fade share one layer (`art-wash` on the wrapper) -->
    <div class="art-wash pointer-events-none absolute inset-0 overflow-hidden">
      {#if album.thumbnail}
        <img
          src={album.thumbnail}
          alt=""
          class="absolute inset-0 h-full w-full object-cover object-center"
          class:scale-110={appearance.blurPlaylistHeader}
          style:filter={appearance.blurPlaylistHeader
            ? "blur(28px)"
            : undefined}
          style="mask-image: radial-gradient(ellipse 65% 55% at 55% 35%, black 15%, transparent 85%); -webkit-mask-image: radial-gradient(ellipse 65% 55% at 55% 35%, black 15%, transparent 85%);"
        />
      {/if}
      <div
        class="absolute inset-0 bg-gradient-to-t from-background via-background/60 to-transparent"
      ></div>
    </div>

    <!-- Search / Filter in top right corner -->
    <div class="absolute right-6 top-6 z-10">
      <TrackFilter
        bind:value={query}
        placeholder={t("common.search_this_album")}
      />
    </div>

    <!-- Cover artwork -->
    {#if album.thumbnail}
      <img
        src={thumb(album.thumbnail, 400)}
        alt=""
        class="relative h-40 w-40 sm:h-44 sm:w-44 shrink-0 rounded-2xl object-cover shadow-2xl ring-1 ring-white/10"
      />
    {:else}
      <div
        class="relative flex h-40 w-40 sm:h-44 sm:w-44 shrink-0 items-center justify-center rounded-2xl bg-muted/60 text-muted-foreground shadow-lg ring-1 ring-white/10"
      >
        <HugeiconsIcon icon={PlayIcon} class="h-12 w-12 opacity-40" />
      </div>
    {/if}

    <!-- Metadata and Actions -->
    <div class="relative min-w-0 flex-1">
      <div
        class="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-muted-foreground"
      >
        <span>{album.subtitle ?? "Album"}</span>
        {#if album.explicit}
          <ExplicitIcon class="h-3.5 w-3.5 shrink-0" />
        {/if}
      </div>

      <h1
        class="mt-1 font-heading text-3xl font-bold tracking-tight text-foreground drop-shadow-md sm:text-4xl lg:text-5xl"
      >
        {album.title ?? "Album"}
      </h1>

      <div
        class="mt-2 flex flex-wrap items-center gap-x-2.5 gap-y-1 text-sm text-muted-foreground"
      >
        {#if album.artist}
          <span class="flex items-center gap-2 font-medium text-foreground">
            {#if album.artistThumbnail}
              <img
                src={album.artistThumbnail}
                alt=""
                class="h-5 w-5 rounded-full object-cover ring-1 ring-border/50"
              />
            {/if}
            <ArtistLine runs={album.artistRuns} text={album.artist} />
          </span>
        {/if}
        {#if album.secondSubtitle}
          <span class="text-muted-foreground/50">•</span>
          <span>{album.secondSubtitle}</span>
        {/if}
      </div>

      {#if album.description}
        <div class="mt-2.5 max-w-2xl">
          <p
            class="text-sm leading-relaxed text-foreground/80 {expanded
              ? ''
              : 'line-clamp-2'}"
          >
            {album.description}
          </p>
          <button
            class="mt-1 cursor-pointer text-xs font-semibold uppercase text-muted-foreground transition-colors hover:text-foreground"
            onclick={() => (expanded = !expanded)}
          >
            {expanded ? t("common.less") : t("common.more")}
          </button>
        </div>
      {/if}

      <!-- Controls -->
      <div class="mt-4 flex flex-wrap items-center gap-3">
        <button
          class="flex cursor-pointer items-center gap-2 rounded-full bg-primary px-6 py-2.5 text-sm font-semibold text-primary-foreground shadow-xs transition-all duration-150 hover:opacity-95 hover:scale-[1.02] active:scale-[0.98] disabled:opacity-50"
          onclick={() => playAll(null)}
          disabled={!album.items.length}
        >
          <HugeiconsIcon icon={PlayIcon} class="h-4 w-4" />
          {t("player.play")}
        </button>
        <button
          class="flex cursor-pointer items-center gap-2 rounded-full border border-transparent bg-card/60 px-5 py-2.5 text-sm font-semibold text-foreground shadow-xs backdrop-blur-md transition-all duration-150 hover:bg-card/90 hover:scale-[1.02] active:scale-[0.98] disabled:opacity-50"
          onclick={shuffle}
          disabled={!album.items.length}
        >
          <HugeiconsIcon icon={ShuffleIcon} class="h-4 w-4" />
          {t("common.shuffle")}
        </button>
        {#if !isLocal}
          <button
            class="flex cursor-pointer items-center gap-2 rounded-full border px-5 py-2.5 text-sm font-semibold transition-all duration-150 hover:scale-[1.02] active:scale-[0.98] disabled:opacity-50 {inLibrary
              ? 'border-transparent bg-primary/14 text-primary shadow-xs'
              : 'border-transparent bg-card/60 text-foreground shadow-xs backdrop-blur-md hover:bg-card/90'}"
            onclick={toggleLibrary}
            disabled={savingLibrary}
          >
            <HugeiconsIcon
              icon={BookmarkAdd02Icon}
              altIcon={BookmarkCheck02Icon}
              showAlt={inLibrary}
              class="h-4 w-4"
            />
            {inLibrary ? t("library.in_library") : t("library.save_to_library")}
          </button>
        {/if}
        <TrackSelectButton
          {selection}
          class="flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border border-transparent bg-card/60 text-muted-foreground shadow-xs backdrop-blur-md transition-all duration-150 hover:bg-card/90 hover:text-foreground active:scale-95"
        />
        <button
          class="flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border border-transparent bg-card/60 text-muted-foreground shadow-xs backdrop-blur-md transition-all duration-150 hover:bg-card/90 hover:text-foreground active:scale-95"
          onclick={openMenu}
          aria-label={t("a11y.more_options")}
        >
          <HugeiconsIcon icon={MoreVerticalIcon} class="h-5 w-5" />
        </button>

        {#if menuOpen}
          <button
            class="fixed inset-0 z-40 cursor-default"
            onclick={() => (menuOpen = false)}
            oncontextmenu={(e) => {
              e.preventDefault();
              menuOpen = false;
            }}
            aria-label={t("a11y.close_menu")}
            {@attach toBody}
          ></button>
          <div
            class="fixed z-50 min-w-48 animate-in rounded-2xl border border-transparent bg-popover/95 p-1.5 text-popover-foreground shadow-2xl backdrop-blur-xl duration-150 fade-in-0 zoom-in-95"
            style="border-radius: calc(var(--radius) * 1.4); {anchor.style}"
            {@attach toBody}
            {@attach fitMenu(anchor)}
          >
            <button
              class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15"
              onclick={() => queue(true)}
            >
              <HugeiconsIcon
                icon={ArrowUpNarrowWideIcon}
                class="h-4 w-4 text-muted-foreground"
              />
              {t("player.play_next")}
            </button>
            <button
              class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15"
              onclick={() => queue(false)}
            >
              <HugeiconsIcon
                icon={ArrowDownWideNarrowIcon}
                class="h-4 w-4 text-muted-foreground"
              />
              {t("player.add_to_queue")}
            </button>
            {#if !isLocal && album.playlistId}
              <button
                class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15"
                onclick={radio}
              >
                <HugeiconsIcon
                  icon={Radio02Icon}
                  class="h-4 w-4 text-muted-foreground"
                />
                {t("player.start_radio")}
              </button>
            {/if}
            <button
              class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15"
              onclick={saveToPlaylist}
            >
              <HugeiconsIcon
                icon={PlayListAddIcon}
                class="h-4 w-4 text-muted-foreground"
              />
              {t("player.save_to_playlist")}
            </button>
            <button
              class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15"
              onclick={() => {
                menuOpen = false;
                const it = asItem();
                personal.picks.some((p) => p.id === it.id) ? removePick(it.id) : addPick(it);
              }}
            >
              <HugeiconsIcon
                icon={DashboardSquare02Icon}
                class="h-4 w-4 text-muted-foreground"
              />
              {personal.picks.some((p) => p.id === asItem().id) ? "Unpin from Speed dial" : "Pin to Speed dial"}
            </button>
            {#if !isLocal}
              <button
                class="flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm font-medium transition-colors hover:bg-accent/15"
                onclick={() => {
                  menuOpen = false;
                  openShare(asItem());
                }}
              >
                <HugeiconsIcon
                  icon={Share08Icon}
                  class="h-4 w-4 text-muted-foreground"
                />
                {t("player.share")}
              </button>
            {/if}
          </div>
        {/if}
      </div>
    </div>
  </div>

  <!-- Numbered track list -->
  <div class="content-in px-6 mb-8">
    <TrackSelectionBar {selection} from={album.title} />
    {#if shown.length}
      <div class="flex flex-col gap-1.5">
        {#each shown as item, i (JSON.stringify([item.video_id, i]))}
          <TrackRow
            song={item}
            {selection}
            selectionKey={selection.visibleKeys[i]}
            index={i}
            hideThumb
            active={item.video_id === nowId}
            onplay={() => playAll(i)}
            onAdd={() => openAddManyToPlaylist([item])}
          />
        {/each}
      </div>
    {:else}
      <p class="py-8 text-center text-sm text-muted-foreground">
        {query.trim()
          ? t("library.no_matching_tracks", { query: query.trim() })
          : t("library.empty_album")}
      </p>
    {/if}
  </div>

  <!-- Other versions of this release, and what sits near it. Seamless spacing, no harsh dividing line -->
  {#if album.sections?.length}
    <div class="content-in mt-6 flex flex-col gap-8 px-6 pb-12">
      {#each album.sections as section, i (i + ":" + section.title)}
        <Shelf
          title={section.title}
          items={section.items}
          onMore={section.moreBrowseId ? () => showMore(section) : undefined}
        />
      {/each}
    </div>
  {/if}
{/if}
