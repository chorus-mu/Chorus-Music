<script lang="ts">
  import { page } from "$app/state";
  import { goto, preloadCode } from "$app/navigation";
  import { onMount } from "svelte";
  import { fade } from "svelte/transition";
  import { flip } from "svelte/animate";
  import { ms, cubicOut, DURATION } from "$lib/motion";
  import { HugeiconsIcon, Home01Icon, ExploreIcon, LibraryIcon, Settings01Icon } from "$lib/icons";
  import {
    Search01Icon,
    Add01Icon,
    PinIcon,
    ListRestartIcon,
    ComputerIcon,
    SquareArrowLeft01Icon,
    SquareArrowRight01Icon,
    SpotifyIcon,
    Chart02Icon,
    VolumeHighIcon,
    PlayIcon,
    PauseIcon,
  } from "@hugeicons/core-free-icons";
  import LogoMark from "./LogoMark.svelte";
  import ChorusDeckLoader from "./ChorusDeckLoader.svelte";
  import { playItem } from "$lib/browse";
  import { Button } from "$lib/components/ui/button";
  import {
    ON_REPEAT_ID,
    isLocalPlaylist,
    openExternal,
    togglePause,
    type BrowseItem,
  } from "$lib/api";
  import { thumb } from "$lib/thumb";
  import PlaylistMenu from "./PlaylistMenu.svelte";
  import {
    library,
    personal,
    playback,
    ui,
    openNewPlaylist,
    toggleSidebar,
    toast,
  } from "$lib/player.svelte";
  import { mergeSaved, orderLibrary } from "$lib/personal";
  import { t } from "$lib/i18n.svelte";
  import { imp } from "$lib/import.svelte";

  const nav = $derived([
    { href: "/", label: t("nav.home"), icon: Home01Icon },
    { href: "/explore", label: "Explore", icon: ExploreIcon },
    { href: "/library", label: t("nav.library"), icon: LibraryIcon },
    { href: "/stats", label: t("nav.stats"), icon: Chart02Icon },
    { href: "/settings", label: t("nav.settings"), icon: Settings01Icon },
  ]);
  const currentPath = $derived(page.url.pathname);
  onMount(() => {
    const warm = () => {
      void preloadCode("/", "/explore", "/library", "/stats", "/settings");
    };
    if (typeof requestIdleCallback === "function") {
      const id = requestIdleCallback(warm, { timeout: 1200 });
      return () => cancelIdleCallback(id);
    }
    const timer = setTimeout(warm, 300);
    return () => clearTimeout(timer);
  });
  const isActive = (href: string) =>
    href === "/"
      ? currentPath === "/"
      : currentPath === href || currentPath.startsWith(href + "/");

  // Pinned first (in pin order), then everything else by last played. Derived here rather than in
  // the shared `library` store so the Library page keeps service's own ordering. Playlists saved
  // on this machine sit in the same list: disconnected they are the only ones there.
  const playlists = $derived(
    orderLibrary(mergeSaved(personal, library.items, "playlist"), personal),
  );
  // The playlist the queue is playing from (#646), like Spotify's library: its title in the accent
  // colour, and a speaker while it plays. Not once autoplay has moved on to a radio past its end.
  const playingFrom = $derived.by(() => {
    const q = playback.queue;
    const current = q.items[q.currentIndex];
    return current && !current.autoplay ? q.sourceId : null;
  });
  // The cover plays the playlist, like Spotify's library, or pauses and resumes it once it is the
  // one playing. `starting`: the playlist being fetched before it can play.
  let starting = $state<string | null>(null);
  async function playRow(item: BrowseItem) {
    if (starting) return;
    if (playingFrom === item.id) return togglePause();
    starting = item.id;
    try {
      await playItem(item);
    } finally {
      starting = null;
    }
  }
  // A playlist that starts playing moves to the top (rows go by last played): slid there, not
  // cut. The same 200 ms as the queue's and Shortcuts' reorders.
  const slide = $derived(ms(DURATION.normal));
  // How many of the leading rows are pinned — a rule under the last one explains the split.
  const pinnedCount = $derived(
    playlists.filter((p) => personal.pins.includes(p.id)).length,
  );

  // YTM's library subtitle is "Owner • 20 tracks" and the rail is too narrow for both, so keep the
  // count and drop the rest. Subtitles without a number (albums: "Album • Artist") stay whole.
  const rowSubtitle = (s?: string) =>
    s
      ?.split("•")
      .map((p) => p.trim())
      .filter((p) => /\d/.test(p))
      .at(-1) ?? s;

  const playlistHref = (item: BrowseItem) =>
    item.kind === "album"
      ? `/album/${encodeURIComponent(item.id)}`
      : item.kind === "artist"
        ? `/artist/${encodeURIComponent(item.id)}`
        : `/playlist/${encodeURIComponent(item.id)}`;

  // Account lives in the titlebar now — see AccountMenu.svelte.

  // Manual collapse is a large-screen preference: below lg the rail is already collapsed by the
  // breakpoint, so the button is hidden there and `wide()` has nothing to drop. Every expanded
  // style is an `lg:` class, so collapsing is just not emitting them. The flag lives in `ui`
  // because the overlays that offset by the sidebar's width read it too.
  const collapsed = $derived(ui.sidebarCollapsed);
  let railTimer: ReturnType<typeof setTimeout> | undefined;
  function onToggleSidebar() {
    if (typeof document !== "undefined") {
      document.documentElement.classList.add("rail-animating");
      clearTimeout(railTimer);
      railTimer = setTimeout(() => {
        document.documentElement.classList.remove("rail-animating");
      }, 240);
    }
    toggleSidebar();
  }

  // A Spotify import working in the background (#375): what it is doing, and how far along.
  const importing = $derived.by(() => {
    const s = imp.snapshot;
    if (!s) return null;
    const of = (done: number, total: number) => (total ? done / total : 0);
    if (s.update) return { label: t("import.pill_updating"), progress: null };
    switch (s.phase) {
      case "matching":
        return {
          label: t("import.pill_matching", {
            percent: Math.round(of(s.done, s.total) * 100),
          }),
          progress: of(s.done, s.total),
        };
      case "review":
        return { label: t("import.pill_review"), progress: null };
      case "creating":
        return {
          label: t("import.pill_creating"),
          progress: of(s.step[0], s.step[1]),
        };
      case "done":
        return { label: t("import.pill_done"), progress: null };
      default:
        return { label: t("import.pill_failed"), progress: null };
    }
  });
  // An update has no dialog to go back to, so its pill goes to the playlist instead.
  function openImporting() {
    const id = imp.snapshot?.update;
    if (id) goto(`/playlist/${encodeURIComponent(id)}`);
    else imp.open = true;
  }
  const wide = (cls: string) => (collapsed ? "" : cls);
</script>

<aside
  data-nav-rail
  class="relative z-30 flex h-full w-16 shrink-0 flex-col overflow-hidden bg-sidebar p-3 text-sidebar-foreground {wide(
    'lg:w-60',
  )}"
>
  <div class="relative flex h-9 shrink-0 items-center px-1.5">
    <span
      aria-hidden={collapsed}
      class="pointer-events-none absolute left-3 hidden whitespace-nowrap font-heading text-lg font-bold tracking-tight transition-opacity duration-150 lg:block {collapsed
        ? 'opacity-0'
        : 'opacity-100'}">ChorusDeck</span
    >
    <!-- Column when collapsed: the two buttons don't fit side by side in the 64px rail. -->
    <div class="ml-auto flex shrink-0 items-center gap-1 {collapsed ? 'flex-col' : ''}">
      <Button
        variant="ghost"
        size="icon-sm"
        class="hidden hover:text-primary lg:inline-flex"
        onpointerdown={(e) => {
          if (e.button === 0) {
            e.preventDefault();
            onToggleSidebar();
          }
        }}
        onclick={(e) => {
          if (e.detail === 0) onToggleSidebar();
        }}
        aria-label={collapsed
          ? t("a11y.expand_sidebar")
          : t("a11y.collapse_sidebar")}
      >
        <!-- altIcon/showAlt, not a ternary: `icon` is read once at mount. -->
        <HugeiconsIcon
          icon={SquareArrowLeft01Icon}
          altIcon={SquareArrowRight01Icon}
          showAlt={collapsed}
          strokeWidth={2}
          class="h-4 w-4"
        />
      </Button>
    </div>
  </div>

  <nav class="mt-2 flex flex-col gap-1">
    {#each nav as n (n.href)}
      <a
        href={n.href}
        onpointerdown={async (e) => {
          if (
            e.button !== 0 ||
            e.ctrlKey ||
            e.metaKey ||
            e.shiftKey ||
            e.altKey
          )
            return;
          e.preventDefault();
          if (n.href === "/search" && isActive("/search")) {
            await goto(page.url, { keepFocus: true, replaceState: true });
            const input =
              document.querySelector<HTMLInputElement>("#search-form input");
            input?.focus();
            input?.select();
            return;
          }
          if (!isActive(n.href)) {
            goto(n.href);
          }
        }}
        onclick={async (e) => {
          if (e.detail !== 0 && e.button === 0 && !e.ctrlKey && !e.metaKey && !e.shiftKey && !e.altKey) {
            e.preventDefault();
            return;
          }
          if (n.href === "/search" && isActive("/search")) {
            e.preventDefault();
            await goto(page.url, { keepFocus: true, replaceState: true });
            const input =
              document.querySelector<HTMLInputElement>("#search-form input");
            input?.focus();
            input?.select();
          }
        }}
        title={n.label}
        data-nav-item
        data-nav-active={isActive(n.href) ? "" : undefined}
        class="group relative flex items-center justify-center gap-3 rounded-full px-4 py-2.5 text-sm font-medium lg:justify-start lg:px-2.5 {isActive(n.href)
          ? 'bg-primary text-primary-foreground shadow-xs'
          : 'text-sidebar-foreground/70 hover:bg-sidebar-accent/50 hover:text-sidebar-foreground'}"
      >
        <HugeiconsIcon
          icon={n.icon}
          class="h-5 w-5 shrink-0 {isActive(n.href)
            ? 'text-primary-foreground'
            : ''}"
        />
        <span
          class="hidden whitespace-nowrap transition-opacity duration-150 lg:inline {collapsed
            ? 'pointer-events-none opacity-0'
            : 'opacity-100'}"
          >{n.label}</span
        >
      </a>
    {/each}
  </nav>

  {#if importing}
    <button
      transition:fade={{ duration: ms(DURATION.fast) }}
      onclick={openImporting}
      title={importing.label}
      class="mt-2 flex flex-col gap-1.5 rounded-lg bg-primary/10 px-3 py-2 text-left text-xs font-medium text-primary transition-colors hover:bg-primary/15"
    >
      <span
        class="flex items-center justify-center gap-3 {wide(
          'lg:justify-start',
        )}"
      >
        <HugeiconsIcon icon={SpotifyIcon} class="h-5 w-5 shrink-0" />
        <span class="hidden truncate {wide('lg:inline')}"
          >{importing.label}</span
        >
      </span>
      {#if importing.progress !== null}
        <span
          class="block h-1 w-full overflow-hidden rounded-full bg-primary/15"
        >
          <span
            class="block h-full rounded-full bg-primary transition-[width] duration-300"
            style="width: {Math.round(importing.progress * 100)}%"
          ></span>
        </span>
      {/if}
    </button>
  {/if}

  <!-- Playlists. Stays visible when collapsed so "+ New Playlist" and "On Repeat" / playlists
	     remain directly accessible on the icon rail too (#251). -->
  <div
    data-nav-playlists
    class="mt-3 flex min-h-0 w-full flex-1 flex-col border-t pt-3"
  >
    <div class="mb-2 w-full">
      <Button
        variant="outline"
        size="sm"
        class="w-full justify-center gap-3 overflow-hidden px-2.5 lg:justify-start"
        onpointerdown={(e) => {
          if (e.button === 0) {
            e.preventDefault();
            openNewPlaylist();
          }
        }}
        onclick={(e) => {
          if (e.detail === 0) openNewPlaylist();
        }}
        title={t("nav.new_playlist")}
        aria-label={t("nav.new_playlist")}
      >
        <HugeiconsIcon icon={Add01Icon} class="h-5 w-5 shrink-0" />
        <span
          class="hidden whitespace-nowrap transition-opacity duration-150 lg:inline {collapsed
            ? 'pointer-events-none opacity-0'
            : 'opacity-100'}"
        >
          {t("nav.new_playlist")}
        </span>
      </Button>
    </div>
    <!-- `relative z-0` gives the list its own stacking context, which keeps its scrollbar on
		     screen. Without it, the ⋯ button fading in on a hovered row blanks the thumb on WebKitGTK
		     for as long as the fade runs (#420, same bug as #343). -->
    <div class="relative z-0 min-h-0 flex-1 overflow-x-hidden overflow-y-auto">
      {#each playlists as pl, i (pl.id)}
        {@const current = playingFrom === pl.id}
        {@const rowHref = playlistHref(pl)}
        {@const rowActive = currentPath === rowHref}
        <!-- One element per row: `animate:flip` takes the only child of a keyed each. -->
        <div animate:flip={{ duration: slide, easing: cubicOut }}>
          <!-- The ⋯ and the cover's play button are siblings of the link, not children: a
					     <button> inside an <a> is invalid HTML. pr-9 keeps the title clear of the ⋯ that
					     overlays the row on hover. The link takes its hover from the row so the highlight
					     stays while the pointer is on either button. -->
          <div class="group/row relative" data-ctx>
            <a
              href={rowHref}
              onpointerdown={(e) => {
                if (
                  e.button === 0 &&
                  !e.ctrlKey &&
                  !e.metaKey &&
                  !e.shiftKey &&
                  !e.altKey
                ) {
                  e.preventDefault();
                  goto(rowHref);
                }
              }}
              onclick={(e) => {
                if (
                  e.detail !== 0 &&
                  e.button === 0 &&
                  !e.ctrlKey &&
                  !e.metaKey &&
                  !e.shiftKey &&
                  !e.altKey
                ) {
                  e.preventDefault();
                }
              }}
              title={pl.title}
              data-nav-item
              data-nav-active={rowActive ? "" : undefined}
              class="flex items-center justify-center gap-2.5 rounded-lg px-0 py-1.5 group-hover/row:bg-sidebar-accent/50 lg:justify-start lg:pl-0.5 lg:pr-9 {rowActive
                ? 'bg-sidebar-accent/70 text-sidebar-foreground'
                : ''}"
            >
              <div
                class="relative h-9 w-9 shrink-0 overflow-hidden bg-muted {pl.kind ===
                'artist'
                  ? 'rounded-full'
                  : 'rounded-md'}"
              >
                {#if pl.thumbnail && pl.id !== ON_REPEAT_ID}
                  <img
                    src={thumb(pl.thumbnail, 96)}
                    alt=""
                    class="h-full w-full object-cover"
                    loading="lazy"
                  />
                {:else}
                  <!-- On Repeat has no artwork by nature: icon tile, same as its card. -->
                  <div
                    class="flex h-full w-full items-center justify-center {pl.id ===
                    ON_REPEAT_ID
                      ? 'bg-primary/10 text-primary'
                      : 'text-muted-foreground/20'}"
                  >
                    {#if pl.id === ON_REPEAT_ID}
                      <HugeiconsIcon icon={ListRestartIcon} class="h-5 w-5" />
                    {:else}
                      <LogoMark class="size-3/4" />
                    {/if}
                  </div>
                {/if}
              </div>
              {#if personal.pins.includes(pl.id)}
                <span
                  class="absolute left-7 top-0.5 z-10 flex h-4 w-4 items-center justify-center rounded-full bg-primary text-primary-foreground shadow transition-opacity duration-150 {collapsed
                    ? 'pointer-events-none opacity-0'
                    : 'opacity-100'}"
                >
                  <HugeiconsIcon icon={PinIcon} class="h-2.5 w-2.5" />
                </span>
              {/if}
              <div
                class="hidden min-w-0 flex-1 transition-opacity duration-150 lg:block {collapsed
                  ? 'pointer-events-none opacity-0'
                  : 'opacity-100'}"
              >
                <div
                  class="truncate text-[13px] font-medium {current
                    ? 'text-primary'
                    : ''}"
                >
                  {pl.title}
                </div>
                {#if current}
                  <span class="sr-only">{t("player.now_playing")}</span>
                {/if}
                {#if pl.subtitle}
                  <!-- The rail keeps only the count, so a playlist on this machine says
									     where it lives with an icon instead of the words. -->
                  <div
                    class="flex items-center gap-1 text-xs text-muted-foreground"
                  >
                    {#if isLocalPlaylist(pl.id)}
                      <HugeiconsIcon
                        icon={ComputerIcon}
                        class="h-3 w-3 shrink-0"
                      />
                    {/if}
                    <span class="truncate">{rowSubtitle(pl.subtitle)}</span>
                  </div>
                {/if}
              </div>
            </a>
            {#if pl.kind !== "artist"}
              <!-- Over the cover, the same dark wash and white mark as a Shortcuts tile (a wash
							     over artwork, not a theme surface). Shown with visibility, no fade: rows in a
							     scrolling list carry no transition (docs/UI-PERFORMANCE.md). -->
              <button
                class="absolute inset-y-0 left-2 my-auto hidden h-10 w-10 cursor-pointer items-center justify-center rounded-md bg-black/50 text-white hover:bg-black/60 {wide('lg:flex')} {starting ===
                pl.id
                  ? 'visible'
                  : 'invisible group-hover/row:visible group-focus-within/row:visible'}"
                disabled={starting === pl.id}
                aria-label={current && !playback.paused
                  ? t("player.pause")
                  : t("a11y.play_item", { title: pl.title })}
                onclick={() => playRow(pl)}
              >
                {#if starting === pl.id}
                  <ChorusDeckLoader class="size-6 text-white" />
                {:else}
                  <!-- altIcon/showAlt, not a ternary: `icon` is read once at mount. -->
                  <HugeiconsIcon
                    icon={PlayIcon}
                    altIcon={PauseIcon}
                    showAlt={current && !playback.paused}
                    class="h-5 w-5"
                  />
                {/if}
              </button>
            {/if}
            {#if current && !playback.paused && !collapsed}
              <!-- Where the ⋯ appears on hover, and gives way to it. Still, like the playing
							     row's mark in a track list: a looping animation keeps the compositor busy. -->
              <span
                class="pointer-events-none absolute inset-y-0 right-1 hidden w-7 items-center justify-center text-primary group-hover/row:invisible lg:flex"
              >
                <HugeiconsIcon icon={VolumeHighIcon} class="h-4 w-4" />
              </span>
            {/if}
            {#if !collapsed}
              <div class="hidden lg:block">
                <PlaylistMenu item={pl} />
              </div>
            {/if}
          </div>
          {#if pinnedCount && i === pinnedCount - 1}
            <div class="mx-3 my-1.5 h-px bg-border"></div>
          {/if}
        </div>
      {:else}
        {#if library.loading}
          <p class="px-3 py-1.5 text-xs text-muted-foreground">
            {t("common.loading")}
          </p>
        {/if}
      {/each}
    </div>
  </div>
</aside>
