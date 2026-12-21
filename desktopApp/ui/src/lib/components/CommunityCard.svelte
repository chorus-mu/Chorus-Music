<script lang="ts">
  // A "From the community" playlist card: cover, title, a peek at the first three tracks, and
  // play / add-to-playlist. Wider than a MediaCard, so the shelf stretches these instead of
  // packing more of them per row (see Shelf's `community` prop).
  import { goto } from "$app/navigation";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    PauseIcon,
    PlayIcon,
    PlayListAddIcon,
  } from "@hugeicons/core-free-icons";
  import LogoMark from "./LogoMark.svelte";
  import ChorusDeckLoader from "./ChorusDeckLoader.svelte";
  import { Skeleton } from "$lib/components/ui/skeleton";
  import * as api from "$lib/api";
  import type { BrowseItem, PlaylistPage } from "$lib/api";
  import { thumb } from "$lib/thumb";
  import { getCached, putCached } from "$lib/pagecache";
  import {
    openAddManyToPlaylist,
    playback,
    playFrom,
    toast,
    touchPick,
  } from "$lib/player.svelte";
  import ItemMenu from "./ItemMenu.svelte";
  import { t } from "$lib/i18n.svelte";
  import { artworkPalette, toAccent, type CoverPalette } from "$lib/artcolor";
  import { isLight } from "$lib/color";
  import { appearance } from "$lib/theme.svelte";
  import { mode } from "mode-watcher";

  let { item }: { item: BrowseItem } = $props();

  // A community playlist's "cover" is usually just the creator's channel avatar — often the
  // generated first-letter tile. Those are served from yt3.*; a real playlist cover is an
  // i.ytimg video thumb or lh3 playlist art. When it's an avatar, build the cover from the
  // tracks' own artwork instead (2×2, like every other multi-track cover in the app).
  const avatar = $derived(/\/\/yt3\./.test(item.thumbnail ?? ""));

  let pl = $state<PlaylistPage | null>(null);
  let root = $state<HTMLElement | null>(null);
  let busy = $state(false); // in-flight guard for the fetch-then-act buttons

  // Same key the playlist page uses — a card that loaded makes opening it instant, and vice versa.
  const key = $derived(`playlist:${item.id}`);

  async function load(): Promise<PlaylistPage> {
    if (pl) return pl;
    const hit = getCached<PlaylistPage>(key);
    if (hit) return (pl = hit);
    const fresh = await api.getPlaylist(item.id);
    putCached(key, fresh);
    return (pl = fresh);
  }

  // Every card is one browse call, and a shelf holds 20 — only spend it once the card is on screen
  // long enough to settle. A fast swipe used to fire dozens of fetches while the shelf was still
  // moving, which is what made the community row feel sticky. Defer the request a little so the
  // scroll stays smooth while the user is still moving, and cancel it when the card leaves again.
  // `loading` also gates the placeholder pulse below: a card that has never been scrolled to is
  // not loading anything, and an infinite animation on it runs for the whole session.
  let loading = $state(false);
  let loadedOnce = $state(false);
  let pendingTimer: number | undefined = undefined;
  $effect(() => {
    if (!root || loadedOnce || loading) return;
    const io = new IntersectionObserver((entries) => {
      if (!entries.some((e) => e.isIntersecting)) {
        if (pendingTimer !== undefined) {
          window.clearTimeout(pendingTimer);
          pendingTimer = undefined;
        }
        return;
      }
      if (pendingTimer !== undefined) return;
      pendingTimer = window.setTimeout(() => {
        pendingTimer = undefined;
        if (loadedOnce || loading || !root) return;
        loading = true;
        load()
          .catch(() => {}) // best-effort: a card without its tracks still opens and plays
          .finally(() => {
            loading = false;
            loadedOnce = true;
          });
      }, 120);
    });
    io.observe(root);
    return () => {
      if (pendingTimer !== undefined) {
        window.clearTimeout(pendingTimer);
        pendingTimer = undefined;
      }
      io.disconnect();
    };
  });

  const tracks = $derived(pl?.items.slice(0, 3) ?? []);
  // Distinct covers only: playlists of art tracks repeat one album's artwork, and a mosaic of four
  // identical tiles looks broken. Under four, a single track cover still beats a letter avatar.
  const covers = $derived([
    ...new Set(
      (pl?.items ?? []).map((s) => s.thumbnail).filter((t): t is string => !!t),
    ),
  ]);
  const mosaic = $derived(
    avatar && covers.length >= 4 ? covers.slice(0, 4) : [],
  );
  const cover = $derived(
    avatar ? (covers[0] ?? item.thumbnail) : item.thumbnail,
  );
  // The playlist header's own subtitle is "31K views • 46 tracks • 3 hours, 11 minutes"; the card's
  // subtitle already says "Creator • 31K views", so drop the duplicated views run.
  const stats = $derived(
    pl?.subtitle?.replace(/^[^•]*views\s*•\s*/i, "") ?? "",
  );

  // Dynamic artwork color extraction (Sonora dual-hue / ARA model)
  let cardPalette = $state<CoverPalette | null>(null);

  const targetCoverUrl = $derived.by(() => {
    const raw = cover || item.thumbnail;
    return raw ? thumb(raw, 120) : null;
  });

  $effect(() => {
    const url = targetCoverUrl;
    if (!url || !appearance.artworkAccent) {
      cardPalette = null;
      return;
    }
    let alive = true;
    artworkPalette(url).then((pal) => {
      if (alive) cardPalette = pal;
    });
    return () => {
      alive = false;
    };
  });

  const isDark = $derived(mode.current === "dark");
  const isPureBlack = $derived(isDark && appearance.pureBlack);

  const isThisPlaying = $derived(
    !!playback.now &&
      !!pl?.items.some((s) => s.video_id === playback.now?.videoId)
  );
  const isPlaying = $derived(isThisPlaying && !playback.paused);

  const cardAccent = $derived.by(() => {
    if (appearance.artworkAccent && cardPalette) {
      const primaryHex =
        cardPalette.primary ??
        (cardPalette.lightness < 0.5 ? "#e0e0e0" : "#282828");
      return toAccent(primaryHex, isDark);
    }
    return null;
  });

  const cardFg = $derived.by(() => {
    if (!cardAccent) return null;
    return isLight(cardAccent) ? "#000000" : "#ffffff";
  });

  const cardStyle = $derived.by(() => {
    if (cardAccent) {
      const bg = isPureBlack
        ? `color-mix(in srgb, ${cardAccent} 6%, #050505)`
        : isDark
          ? `color-mix(in srgb, ${cardAccent} 8%, var(--card))`
          : `color-mix(in srgb, ${cardAccent} 5%, #ffffff)`;
      const border = `color-mix(in srgb, ${cardAccent} 24%, var(--border))`;
      return `background-color: ${bg}; border-color: ${border}; --card-accent: ${cardAccent}; --card-fg: ${cardFg};`;
    }
    return "";
  });

  function open() {
    touchPick(item.id);
    goto(`/playlist/${encodeURIComponent(item.id)}`);
  }

  async function act(run: (p: PlaylistPage) => void) {
    if (busy) return;
    busy = true;
    try {
      run(await load());
    } catch {
      toast.error(t("toasts.could_not_load_playlist"));
    } finally {
      busy = false;
    }
  }
</script>

<div
  bind:this={root}
  data-ctx
  data-community-card
  style={cardStyle}
  class="group relative flex h-full min-w-0 flex-col gap-2 rounded-2xl p-3 border transition-all duration-300 hover:scale-[1.01] hover:shadow-xl"
>
  <ItemMenu
    {item}
    triggerClass="absolute right-3.5 top-3.5 z-10 flex h-7 w-7 items-center justify-center rounded-full bg-background/90 text-foreground opacity-0 shadow-md transition hover:bg-background focus-visible:shown group-hover:shown cursor-pointer"
  />
  <!-- A div, not a button: `ctxHost` treats a nested <button> as its own thing and would leave the
	     card's whole cover-and-title block without a right-click menu. -->
  <div
    class="block w-full min-w-0 cursor-pointer"
    role="button"
    tabindex="0"
    onclick={open}
    onkeydown={(e) => {
      if (e.target !== e.currentTarget) return;
      if (e.key === "Enter" || e.key === " ") {
        e.preventDefault();
        open();
      }
    }}
    title={item.title}
  >
    <!-- Nested Squircle Cover with Subtle Border and Hover Accent -->
    <div
      class="relative mx-auto aspect-square w-full max-w-44 overflow-hidden rounded-2xl bg-muted/40 shadow-xs border border-transparent dark:border-transparent transition-transform duration-300 group-hover:scale-[1.02]"
    >
      {#if mosaic.length === 4}
        <div
          class="grid h-full w-full grid-cols-2 grid-rows-2 gap-0.5 bg-black/20"
        >
          {#each mosaic as m (m)}
            <img
              src={thumb(m, 200)}
              alt=""
              class="h-full w-full object-cover"
              loading="lazy"
            />
          {/each}
        </div>
      {:else if cover}
        <img
          src={thumb(cover, 400)}
          alt=""
          class="h-full w-full object-cover"
          loading="lazy"
        />
      {:else}
        <div
          class="flex h-full w-full items-center justify-center text-muted-foreground/20"
        >
          <LogoMark class="size-3/4" />
        </div>
      {/if}
    </div>
    <div
      class="mt-2.5 truncate text-center text-sm font-semibold tracking-tight text-foreground"
    >
      {item.title}
    </div>
    {#if item.subtitle}
      <div
        class="truncate text-center text-xs text-muted-foreground/90 font-medium"
      >
        {item.subtitle}
      </div>
    {/if}
    {#if stats}
      <div class="truncate text-center text-[11px] text-muted-foreground/60">
        {stats}
      </div>
    {/if}
  </div>

  <!-- Peek Track Rows (Tactile Hover Capsule & Micro Cover Artwork) -->
  <div class="flex min-w-0 flex-col gap-1 my-1">
    {#if tracks.length}
      {#each tracks as t, i (t.video_id + ":" + i)}
        <button
          class="flex w-full min-w-0 cursor-pointer items-center gap-2.5 rounded-xl p-1.5 text-left transition-all duration-180 hover:bg-[var(--row-hover)]"
          style="--row-hover: {cardAccent
            ? `color-mix(in srgb, ${cardAccent} 12%, transparent)`
            : 'var(--accent)'};"
          onclick={() =>
            playFrom(item, pl!.items, i, item.id, undefined, pl!.continuation)}
          title={t.artists ? `${t.title} — ${t.artists}` : t.title}
        >
          {#if t.thumbnail}
            <img
              src={thumb(t.thumbnail, 100)}
              alt=""
              class="h-8 w-8 shrink-0 rounded-lg bg-muted object-cover shadow-2xs border border-transparent dark:border-transparent"
              loading="lazy"
            />
          {:else}
            <div class="h-8 w-8 shrink-0 rounded-lg bg-muted"></div>
          {/if}
          <span class="min-w-0 flex-1">
            <span
              class="block truncate text-xs font-semibold tracking-tight text-foreground"
              >{t.title}</span
            >
            <span class="block truncate text-[11px] text-muted-foreground/80"
              >{t.artists}</span
            >
          </span>
        </button>
      {/each}
    {:else}
      {@const still = loading ? "" : "animate-none"}
      {#each Array(3) as _, i (i)}
        <div class="flex items-center gap-2.5 p-1.5">
          <Skeleton class="h-8 w-8 shrink-0 rounded-lg {still}" />
          <div class="min-w-0 flex-1">
            <Skeleton class="mb-1 h-3 w-3/5 rounded-md {still}" />
            <Skeleton class="h-2.5 w-2/5 rounded-md {still}" />
          </div>
        </div>
      {/each}
    {/if}
  </div>

  <!-- Action Footer: Adaptive Tactile Play & Add Buttons -->
  <div class="mt-auto flex items-center justify-center gap-3 pt-2">
    <button
      aria-label={isPlaying ? t("player.pause") : t("a11y.play")}
      disabled={busy}
      style={cardAccent
        ? `background-color: ${cardAccent}; color: ${cardFg};`
        : ""}
      class="flex h-9 w-9 cursor-pointer items-center justify-center rounded-full bg-primary text-primary-foreground shadow-md transition-all duration-200 hover:scale-108 hover:brightness-110 active:scale-95 disabled:opacity-50"
      onclick={() => {
        if (isThisPlaying) {
          api.togglePause();
        } else {
          act((p) =>
            playFrom(item, p.items, null, item.id, undefined, p.continuation),
          );
        }
      }}
    >
      {#if busy}
        <ChorusDeckLoader class="size-5 text-current" />
      {:else if isPlaying}
        <HugeiconsIcon icon={PauseIcon} class="h-4 w-4" />
      {:else}
        <HugeiconsIcon icon={PlayIcon} class="h-4 w-4" />
      {/if}
    </button>
    <button
      aria-label={t("player.add_to_playlist")}
      disabled={busy}
      style="--btn-hover-bg: {cardAccent
        ? `color-mix(in srgb, ${cardAccent} 16%, transparent)`
        : 'var(--accent)'}; --btn-hover-border: {cardAccent
        ? `color-mix(in srgb, ${cardAccent} 35%, transparent)`
        : 'var(--border)'};"
      class="flex h-9 w-9 cursor-pointer items-center justify-center rounded-full border border-transparent bg-foreground/5 text-foreground transition-all duration-200 hover:scale-108 hover:bg-[var(--btn-hover-bg)] hover:border-[var(--btn-hover-border)] active:scale-95 shadow-xs disabled:opacity-50"
      onclick={() => act((p) => openAddManyToPlaylist(p.items))}
    >
      <HugeiconsIcon icon={PlayListAddIcon} class="h-4 w-4" />
    </button>
  </div>
</div>
