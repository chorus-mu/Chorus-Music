<script lang="ts">
  import { onMount, untrack } from "svelte";
  import { fade } from "svelte/transition";
  import { goto } from "$app/navigation";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    ArrowUpBigIcon,
    DashboardSquareEditIcon,
    IterationCcwIcon,
    MusicNote01Icon,
    ViewOffSlashIcon,
  } from "@hugeicons/core-free-icons";
  import { Skeleton } from "$lib/components/ui/skeleton";
  import ChorusDeckLoader from "$lib/components/ChorusDeckLoader.svelte";
  import { Button } from "$lib/components/ui/button";
  import MediaCardSkeleton from "$lib/components/MediaCardSkeleton.svelte";
  import ErrorState from "$lib/components/ErrorState.svelte";
  import QuickPicksShelf from "$lib/components/QuickPicksShelf.svelte";
  import SpeedDialShelf from "$lib/components/SpeedDialShelf.svelte";
  import KeepListeningShelf from "$lib/components/KeepListeningShelf.svelte";
  import ForgottenFavoritesShelf from "$lib/components/ForgottenFavoritesShelf.svelte";
  import DailyDiscoverShelf from "$lib/components/DailyDiscoverShelf.svelte";
  import CommunityPlaylistsShelf from "$lib/components/CommunityPlaylistsShelf.svelte";
  import SimilarShelf from "$lib/components/SimilarShelf.svelte";
  import LibraryPlaylistsShelf from "$lib/components/LibraryPlaylistsShelf.svelte";
  import OfflineSanctuary from "$lib/components/OfflineSanctuary.svelte";
  import Shelf from "$lib/components/Shelf.svelte";
  import LiveNow from "$lib/components/LiveNow.svelte";
  import HomeLayoutDialog from "$lib/components/HomeLayoutDialog.svelte";
  import * as api from "$lib/api";
  import type { BrowseItem, HomeChip, HomePage, HomeSection } from "$lib/api";
  import {
    library,
    adoptHomeKinds,
    personal,
    playback,
    seedOnRepeatPick,
    toast,
  } from "$lib/player.svelte";
  import { t } from "$lib/i18n.svelte";
  import { theme } from "$lib/theme.svelte";
  import {
    HOME_KINDS,
    arrangeSections,
    hiddenSections,
    interleave,
  } from "$lib/personal";
  import { getCached, putCached, onCacheUpdated } from "$lib/pagecache";
  import {
    homeFeed,
    loadLocalHomeFeed,
    reseedHomeOrder,
    setHomeYtItems,
    sortHomeSectionsAndroid,
  } from "$lib/homeFeed.svelte";

  const cachedHome = getCached<HomePage>("home");
  let home = $state<HomePage | null>(cachedHome ?? null);
  let loading = $state(!cachedHome);
  let error = $state<string | null>(null);
  // The mood chips + which one is active. Kept out of `home` so the row survives a filter switch's
  // loading state (every home response carries the same chips anyway).
  let chips = $state<HomeChip[]>(cachedHome?.chips ?? []);
  let selected = $state<string | null>(null);
  let loadingMore = $state(false);
  let moreError = $state(false);

  // A faint tint at rest, the accent when on, so the one active filter is the only saturated thing
  // above the feed.
  const chipClass = (active: boolean) =>
    `shrink-0 cursor-pointer rounded-full px-4 py-1.5 text-sm font-medium transition-all duration-150 ${
      active
        ? "bg-primary text-primary-foreground shadow-xs font-semibold scale-[1.02]"
        : "bg-foreground/5 text-foreground/80 hover:bg-foreground/10 hover:text-foreground"
    }`;

  // The chips stay while a filter is on even when Edit home switched them off: "All" is the way out.
  const showChips = $derived(
    chips.length > 0 && (personal.home.chips || !!selected),
  );
  /** Anything in the chip row besides Edit Home: the chips, or their skeletons on a cold load. */
  const chipRow = $derived(showChips || (loading && personal.home.chips));
  let stuck = $state(false);
  function stickWatch(node: HTMLElement) {
    const io = new IntersectionObserver(
      ([e]) =>
        (stuck =
          !e.isIntersecting &&
          e.boundingClientRect.top < (e.rootBounds?.top ?? 0)),
      { root: node.closest("main") },
    );
    io.observe(node);
    return () => io.disconnect();
  }

  function isExcludedSection(s: HomeSection): boolean {
    if (s.kind === "quick_picks" || s.kind === "trending") return true;
    const lowerTitle = s.title?.toLowerCase() ?? "";
    if (lowerTitle.includes("trending")) return true;
    if (lowerTitle.includes("quick picks")) return true;
    return false;
  }

  // Home kinds without legacy quick picks
  const homeKinds = new Set<string>(
    HOME_KINDS.filter((k) => k !== "quick_picks"),
  );
  const everything = true;
  const feed = $derived(
    home?.sections.filter(
      (s) => !isExcludedSection(s) && (everything || homeKinds.has(s.kind!)),
    ) ?? [],
  );

  // --- the arrangement the user set in Edit home (personal.ts) --------------------------------
  const QUICK_PICKS = "@quick_picks";
  const SPEED_DIAL = "@speed_dial";
  const KEEP_LISTENING = "@keep_listening";
  const FORGOTTEN_FAVORITES = "@forgotten_favorites";
  const DAILY_DISCOVER = "@daily_discover";
  const COMMUNITY = "@community";
  const SIMILAR = "@similar";
  const LIVE = "@live";
  const LIBRARY_PLAYLISTS = "@library_playlists";
  const MOODS_GENRES = "@moods_genres";
  type Block =
    | { id: string; key: string; title: string; shelf?: undefined }
    | { id: string; key: string; title: string; shelf: HomeSection };
  let editing = $state(false);
  const hidden = $derived(hiddenSections(personal));
  /** Ours, in the order they sit on a home nobody has arranged. */
  const local = $derived<Block[]>([
    { id: QUICK_PICKS, key: QUICK_PICKS, title: t("home.quick_picks") },
    { id: SPEED_DIAL, key: SPEED_DIAL, title: t("home.speed_dial") },
    { id: KEEP_LISTENING, key: KEEP_LISTENING, title: t("home.keep_listening") },
    { id: FORGOTTEN_FAVORITES, key: FORGOTTEN_FAVORITES, title: "Forgotten favorites" },
    { id: DAILY_DISCOVER, key: DAILY_DISCOVER, title: t("home.daily_discover") },
    { id: COMMUNITY, key: COMMUNITY, title: t("home.community_playlists") },
    { id: SIMILAR, key: SIMILAR, title: t("home.similar_shelves") },
    { id: LIBRARY_PLAYLISTS, key: LIBRARY_PLAYLISTS, title: t("home.library_playlists") },
  ]);

  const blocks = $derived.by(() => {
    const shelves: Block[] = feed.map((s, i) => ({
      id: `${i}:${s.title}`,
      key: s.kind ?? s.title,
      title: s.title,
      shelf: s,
    }));
    if (selected) return shelves;
    return personal.home.order.length > 0
      ? arrangeSections([...local, ...shelves], personal)
      : sortHomeSectionsAndroid([...local, ...shelves], homeFeed.daySeed);
  });
  const visible = $derived(
    selected ? blocks : blocks.filter((b) => !hidden.has(b.key)),
  );

  const known = $derived.by(() => {
    const rows = new Map<string, { key: string; title: string }>();
    for (const b of local) rows.set(b.key, b);
    for (const k of HOME_KINDS)
      if (k !== "quick_picks") rows.set(k, { key: k, title: t(`home.kinds.${k}`) });
    if (!selected)
      for (const b of blocks) if (!rows.has(b.key)) rows.set(b.key, b);
    return arrangeSections([...rows.values()], personal);
  });

  $effect(() => {
    const sections = !selected && home?.sections;
    if (sections && sections.length) untrack(() => adoptHomeKinds(sections));
  });

  function missingRanked() {
    const order = personal.home.order;
    if (!order.length) return false;
    const rank = new Map(order.map((k, i) => [k, i]));
    const here = new Set([
      QUICK_PICKS,
      SPEED_DIAL,
      KEEP_LISTENING,
      DAILY_DISCOVER,
      COMMUNITY,
      SIMILAR,
      LIVE,
      LIBRARY_PLAYLISTS,
      MOODS_GENRES,
      ...feed.map((s) => s.kind),
    ]);
    let deepest = -1;
    for (const [k, r] of rank) if (here.has(k) && r > deepest) deepest = r;
    for (const [k, r] of rank)
      if (r < deepest && homeKinds.has(k) && !here.has(k) && !hidden.has(k))
        return true;
    return false;
  }

  function showMore(section: {
    title: string;
    moreBrowseId?: string;
    moreParams?: string;
  }) {
    const q = new URLSearchParams({
      id: section.moreBrowseId!,
      title: section.title,
    });
    if (section.moreParams) q.set("params", section.moreParams);
    goto(`/list?${q.toString()}`);
  }

  // One key per view of the feed — the base feed, or this mood chip's filter of it.
  const homeKey = () => (selected ? `home:${selected}` : "home");

  async function load(params: string | null = selected) {
    selected = params;
    const key = homeKey();
    const hit = getCached<HomePage>(key);
    if (hit) {
      home = hit;
      loading = false;
      cater(hit, params);
      return;
    }
    loading = true;
    error = null;
    try {
      const fresh = await api.getHome(params ?? undefined);
      if (selected !== params) return;
      home = fresh;
      putCached(key, fresh);
      cater(fresh, params);
    } catch (e) {
      if (!hit) error = String(e);
    } finally {
      loading = false;
    }
  }

  async function loadMore() {
    const token = home?.continuation;
    if (!token || loadingMore) return;
    loadingMore = true;
    moreError = false;
    const params = selected; // guard against chip switches mid-flight
    try {
      const more = await api.getHomeMore(token);
      if (selected !== params || home?.continuation !== token) return; // stale
      home = {
        ...home!,
        sections: [...home!.sections, ...more.sections],
        // An empty page would leave the sentinel in view with nothing to show — treat it as the end.
        continuation: more.sections.length ? more.continuation : undefined,
      };
      // The appended pages live only in the response otherwise — cache the whole feed, or a
      // back-navigation off the first page shows a stub of home and the restore clamps early.
      putCached(homeKey(), home);
    } catch (e) {
      // Stop auto-loading and offer a retry — auto-retrying a visible sentinel would spin.
      moreError = true;
      toast.error(t("toasts.could_not_load_more"));
    } finally {
      loadingMore = false;
    }
  }

  // Home doesn't scroll itself — <main> in the layout is the scroller, so the back-to-top button
  // has to watch the ancestor rather than the window.
  let scroller = $state<HTMLElement | null>(null);
  let scrolled = $state(false);
  // On a strip covering the page's first 400px: out of view means scrolled past it. An observer
  // rather than a scroll listener reading scrollTop, which forced a layout on every scroll event
  // that found one pending (perf/framecost.py: `jsElement_scrollTop -> updateLayout` in a fifth of
  // the main thread's samples while Home scrolled on WebKitGTK).
  function watchScroll(node: HTMLElement) {
    const el = node.closest("main");
    if (!el) return;
    scroller = el;
    const io = new IntersectionObserver(
      ([e]) => (scrolled = !e.isIntersecting),
      { root: el },
    );
    io.observe(node);
    return () => io.disconnect();
  }

  // One page per approach to the bottom: the observer only fires when the sentinel *enters* view, so
  // an appended page that pushes it back out is required before the next fetch. rootMargin starts
  // the fetch early enough that the content is usually there by the time you scroll to it.
  function sentinel(node: HTMLElement) {
    const io = new IntersectionObserver(
      ([e]) => e.isIntersecting && loadMore(),
      {
        rootMargin: "400px 0px",
      },
    );
    io.observe(node);
    return () => io.disconnect();
  }

  /**
   * service's "From the community" shelf is already account-personalized, but it isn't tied to what
   * the user actually plays *in Chorus*. Swap its items for community playlists searched from
   * their top artists, keeping the shelf's title and position. With no listening signal yet — or if
   * the searches fail — service's own items are left exactly as they came. Best-effort: this can
   * never fail the page.
   */
  async function cater(page: HomePage, params: string | null) {
    if (params) return; // a mood-filtered feed is the chip's, not the user's
    if (!page.sections.some((s) => s.kind === "community")) return;
    const artists = (await api.topArtists(3).catch(() => [])).map(
      (a) => a.name,
    );
    if (!artists.length) return;
    const key = `community:${artists.join("|")}`;
    let items = getCached<BrowseItem[]>(key);
    if (!items) {
      const lists = await Promise.all(
        artists.map((a) =>
          api.searchCards(a, "playlists").catch(() => [] as BrowseItem[]),
        ),
      );
      items = interleave(lists, 20);
      if (!items.length) return;
      putCached(key, items);
    }
    if (selected !== params) return; // the user clicked away to a mood feed
    // Re-locate the shelf instead of patching the page we were handed: `home` has very likely moved
    // on while the searches ran (a revalidation, or the Forgotten favourites crawl appending pages).
    const idx = home?.sections.findIndex((s) => s.kind === "community") ?? -1;
    if (idx < 0) return;
    home = {
      ...home!,
      sections: home!.sections.map((s, i) => (i === idx ? { ...s, items } : s)),
    };
  }

  // Chips only refresh when a response actually carries them (never blank the row mid-switch).
  $effect(() => {
    if (home?.chips?.length) chips = home.chips;
  });

  onMount(() => {
    load(null);
    return onCacheUpdated((key) => {
      if (key.startsWith("home:")) load(activeChip);
    });
  });

  // On Repeat crosses its threshold while you listen, so re-check on every track change rather
  // than once per visit: sitting on home through your fifth song should be enough to see the tile.
  // The check is a local SQLite read, and `seedPick` is what actually decides.
  $effect(() => {
    setHomeYtItems(feed.flatMap((s) => s.items));
  });

  $effect(() => {
    playback.now?.videoId;
    seedOnRepeatPick();
  });
</script>

<!-- isolate: the header's artwork canvas sits at -z-10 and must stay inside this page, above the
     window's background rather than behind it. -->
<div class="relative isolate">
  <div
    class="pointer-events-none absolute inset-x-0 top-0 h-[400px]"
    {@attach watchScroll}
  ></div>
  <!-- The feed's control row: Edit Home, then the mood chips. Sticky, so both
	     stay reachable while the feed scrolls under them instead of leaving with the header.
	     Always rendered, even with the chips switched off in Edit home: the button that switches them
	     back on lives here, so this row is the one part of the page that can't be hidden.
	     Opaque when pinned rather than blurred: a backdrop-filter repainting on every scroll frame
	     is the one thing WebKitGTK reliably chokes on. Under it, a short fade instead of a rule. -->
  <div class="h-px" {@attach stickWatch}></div>
  <div class="sticky top-0 z-20 px-6 py-2">
    <div
      data-sticky-chips={stuck ? "" : undefined}
      class="flex items-center gap-2.5 rounded-2xl border border-transparent bg-card/90 p-2 px-3 shadow-xs transition-[background-color,border-color,box-shadow] duration-150"
      style="border-radius: calc(var(--radius) * 1.8);"
    >
      <!-- Leads the row, ahead of the chips, and never scrolls away with them: the only way into
		     arranging home. An icon beside the chips (the tooltip names it); labelled once the chips
		     are switched off, when it is alone in the row and a bare glyph would say nothing. -->
      <button
        onclick={() => (editing = true)}
        title={chipRow ? t("home.edit_home") : undefined}
        aria-label={chipRow ? t("home.edit_home") : undefined}
        class="flex shrink-0 cursor-pointer items-center justify-center gap-1.5 rounded-full border border-transparent bg-foreground/5 py-1.5 text-muted-foreground transition-all hover:bg-foreground/10 hover:text-foreground active:scale-95 {chipRow
          ? 'px-2'
          : 'pl-3 pr-3.5 text-xs font-semibold'}"
        style="border-radius: calc(var(--radius) * 1.6);"
      >
        <HugeiconsIcon icon={DashboardSquareEditIcon} class="size-4" />
        {#if !chipRow}{t("home.edit_home")}{/if}
      </button>
      <button
        onclick={() => {
          reseedHomeOrder();
          void loadLocalHomeFeed(true);
          void load(selected);
        }}
        title={t("common.refresh") || "Refresh"}
        aria-label={t("common.refresh") || "Refresh"}
        class="flex shrink-0 cursor-pointer items-center justify-center rounded-full border border-transparent bg-foreground/5 p-1.5 text-muted-foreground transition-all hover:bg-foreground/10 hover:text-foreground active:scale-95"
        style="border-radius: calc(var(--radius) * 1.6);"
      >
        <HugeiconsIcon icon={IterationCcwIcon} class="size-4 {loading ? 'animate-spin' : ''}" />
      </button>
      <div class="min-w-0 flex-1">
        {#if showChips}
          <div class="rail flex gap-2 overflow-x-auto py-0.5">
            <!-- An explicit "All" is the way out of a filter. Clicking the active chip again also
					     clears it, but nobody discovers that, and nothing else on screen says you're filtered. -->
            <button onclick={() => load(null)} class={chipClass(!selected)}
              >{t("common.all")}</button
            >
            {#each chips.filter((c) => !/^(podcasts|uploaded)$/i.test(c.title)) as chip (chip.params)}
              <button
                onclick={() =>
                  load(selected === chip.params ? null : chip.params)}
                class={chipClass(selected === chip.params)}
              >
                {chip.title}
              </button>
            {/each}
          </div>
        {:else if loading && personal.home.chips}
          <!-- Hold the chips' place on a cold load: they arrive with the feed. -->
          <div class="flex gap-2 overflow-hidden py-0.5" aria-hidden="true">
            {#each ["w-10", "w-16", "w-20", "w-14", "w-24", "w-16"] as w, i (i)}
              <Skeleton class="h-8 shrink-0 rounded-full {w}" />
            {/each}
          </div>
        {/if}
      </div>
    </div>
  </div>
  <div class="px-6 pb-8 pt-4">
    {#snippet shelfSkeletons(n: number)}
      <section aria-hidden="true" class="flex flex-col gap-6">
        <div>
          <Skeleton class="mb-4 h-6 w-40 rounded" />
          <div class="grid grid-cols-3 gap-3">
            {#each Array(3) as _, i (i)}
              <MediaCardSkeleton />
            {/each}
          </div>
        </div>
        <div>
          <Skeleton class="mb-4 h-6 w-44 rounded" />
          <div class="flex flex-col gap-2">
            {#each Array(4) as _, i (i)}
              <Skeleton class="h-14 w-full rounded-xl" />
            {/each}
          </div>
        </div>
        <div>
          <Skeleton class="mb-4 h-6 w-36 rounded" />
          <div class="flex gap-3 overflow-hidden pb-2">
            {#each Array(3) as _, i (i)}
              <Skeleton class="h-44 w-56 shrink-0 rounded-2xl" />
            {/each}
          </div>
        </div>
      </section>
    {/snippet}
    <!-- One ordered column, so the sections the app builds itself sit among service's shelves
		     instead of above them, and a drag in Edit home can put any of them anywhere.
		     Space is the only thing between sections, no rules (#319), so it has to be generous:
		     any closer than gap-12 and a heading reads as the caption of the row above it. -->
    <div class="content-in flex flex-col gap-12">
      {#each visible as block (block.id)}
        {#if block.shelf}
          <Shelf
            title={block.title}
            items={block.shelf.items}
            queueAll={false}
            size={personal.home.cards}
            community={block.shelf.kind === "community"}
            icon={block.shelf.kind === "listen_again"
              ? IterationCcwIcon
              : undefined}
            onMore={block.shelf.moreBrowseId
              ? () => showMore(block.shelf!)
              : undefined}
          />
        {:else if block.key === QUICK_PICKS}
          <QuickPicksShelf />
        {:else if block.key === SPEED_DIAL || block.key === "@shortcuts"}
          <SpeedDialShelf />
        {:else if block.key === KEEP_LISTENING}
          <KeepListeningShelf />
        {:else if block.key === FORGOTTEN_FAVORITES}
          <ForgottenFavoritesShelf />
        {:else if block.key === DAILY_DISCOVER}
          <DailyDiscoverShelf />
        {:else if block.key === COMMUNITY}
          <CommunityPlaylistsShelf />
        {:else if block.key === SIMILAR}
          <SimilarShelf />
        {:else if block.key === LIBRARY_PLAYLISTS}
          <LibraryPlaylistsShelf />
        {/if}
      {/each}
      {#if !selected && !visible.length && home?.sections.length && !loading && !loadingMore}
        <!-- Everything switched off. Say so, and hand back the way in, rather than a blank page
				     under the chips that looks like a feed that failed to load. -->
        <div class="flex flex-col items-center gap-3 py-20 text-center">
          <HugeiconsIcon
            icon={ViewOffSlashIcon}
            class="h-8 w-8 text-muted-foreground/40"
          />
          <p class="max-w-sm text-sm text-muted-foreground">
            {t("home.all_hidden")}
          </p>
          <Button variant="outline" size="sm" onclick={() => (editing = true)}>
            {t("home.edit_home")}
          </Button>
        </div>
      {/if}
      {#if loading}
        {@render shelfSkeletons(3)}
      {:else if error}
        <div class="flex flex-col gap-8">
          <OfflineSanctuary />
          <ErrorState message={error} onRetry={() => load(selected)} />
        </div>
      {:else if !home?.sections.length}
        <!-- A dead end needs a way out, not a sentence. disconnected, that's the connect that fills
				     this page; connected, an empty feed is a bad response and retrying usually fixes it. -->
        <div class="flex flex-col items-center gap-3 py-20 text-center">
          <HugeiconsIcon
            icon={MusicNote01Icon}
            class="h-8 w-8 text-muted-foreground/40"
          />
          <p class="max-w-sm text-sm text-muted-foreground">
            {t("home.feed_empty")}
          </p>
          <Button variant="outline" size="sm" onclick={() => load(selected)}>
            {t("common.try_again")}
          </Button>
        </div>
      {:else if home.continuation}
        {#if moreError}
          <div class="p-3 text-center">
            <Button
              variant="outline"
              size="sm"
              onclick={loadMore}
              disabled={loadingMore}
            >
              {loadingMore ? t("common.loading") : t("common.try_again")}
            </Button>
          </div>
        {:else}
          <!-- The loader only while a page is actually in flight; the sentinel above it is what
					     triggers the fetch when it scrolls into range. -->
          <div class="flex flex-col gap-12" aria-busy={loadingMore}>
            <!-- Remounted per page: a page whose shelves home doesn't show leaves the sentinel
						     in view, and the observer only fires on entering it. -->
            {#key home.sections.length}<div {@attach sentinel}></div>{/key}
            {#if loadingMore}<div class="flex justify-center py-10">
                <ChorusDeckLoader />
              </div>{/if}
          </div>
        {/if}
      {/if}
    </div>
  </div>
</div>

{#if scrolled}
  <!-- Clears the player bar when there is one. z-10 keeps it under the queue/lyrics overlays. -->
  <button
    transition:fade={{ duration: 150 }}
    onclick={() => scroller?.scrollTo({ top: 0, behavior: "smooth" })}
    aria-label={t("a11y.back_to_top")}
    class="fixed right-6 z-10 flex h-11 w-11 cursor-pointer items-center justify-center rounded-full bg-primary text-primary-foreground shadow-lg transition-transform hover:scale-110 {playback.now
      ? 'bottom-28'
      : 'bottom-6'}"
  >
    <HugeiconsIcon icon={ArrowUpBigIcon} class="h-5 w-5" />
  </button>
{/if}

<HomeLayoutDialog bind:open={editing} sections={known} />
