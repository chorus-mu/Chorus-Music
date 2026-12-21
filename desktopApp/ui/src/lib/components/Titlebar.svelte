<script lang="ts">
  // Custom titlebar. The window runs undecorated by default (tauri.conf `decorations: false`);
  // with a system frame (`win.chrome`, issue #65) this bar stays as a toolbar and only drops its
  // own window buttons, since everything else on it is app navigation, not window management.
  // Everything on the bar is a drag region except the buttons; double-click maximizes (Tauri's
  // drag region itself). Right cluster: Account | minimize / maximize / close.
  // Account (connect/out) sits first in that cluster, in its own component.
  import { onMount } from "svelte";
  import { afterNavigate, goto } from "$app/navigation";
  import SearchSuggest from "./SearchSuggest.svelte";
  import { getCurrentWindow } from "$lib/ipc";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    ArrowLeft01Icon,
    ArrowRight01Icon,
    Refresh03Icon,
    MinusSignIcon,
    SquareIcon,
    CopyIcon,
    Cancel01Icon,
    MinimizeScreenIcon,
    Sun01Icon,
    Moon02Icon,
    Search01Icon,
  } from "@hugeicons/core-free-icons";
  import { toggleMode } from "mode-watcher";
  import { appearance, toggleThemeWithCircularRipple } from "$lib/theme.svelte";
  import DiscordIcon from "./DiscordIcon.svelte";
  import { appIcon } from "$lib/appicon.svelte";
  import * as api from "$lib/api";
  import {
    np,
    openMiniPlayer,
    playback,
    prefs,
    refreshView,
    toast,
    ui,
  } from "$lib/player.svelte";
  import { win } from "$lib/win.svelte";
  import { t } from "$lib/i18n.svelte";

  // `w` is this window; `win` (imported) is the shared frame state.
  const w = getCurrentWindow();
  let searchQuery = $state("");

  function submitTitlebarSearch(e: SubmitEvent) {
    e.preventDefault();
    const q = searchQuery.trim();
    if (!q) return;
    goto(`/search?q=${encodeURIComponent(q)}`);
    (document.activeElement as HTMLElement | null)?.blur?.();
  }

  // Back/forward. `depth` is how many history entries deep the session is, `deepest` how far it
  // has ever been, so both buttons grey out instead of doing nothing. popstate carries a signed
  // delta (the mouse's side buttons come through here); anything else is a push, which wipes the
  // entries ahead of us.
  let depth = $state(0);
  let deepest = $state(0);
  afterNavigate((nav) => {
    if (nav.type === "enter") depth = deepest = 0;
    else if (nav.delta !== undefined) depth = Math.max(0, depth + nav.delta);
    else deepest = depth += 1;
  });

  // Discord Rich Presence — a plain on/off toggle of the `discord_rpc` setting (the backend
  // connects/clears the presence the moment it flips). Optimistic; reverted on failure. The flag
  // lives in `prefs` because the Discord settings tab toggles the same thing: a local copy here
  // went stale the moment the other one was used.
  const discordOn = $derived(prefs.discordRpc);

  async function toggleDiscord() {
    const next = !discordOn;
    prefs.discordRpc = next;
    try {
      await api.setSetting("discord_rpc", next ? "true" : "false");
      toast.success(
        next ? t("integrations.discord_on") : t("integrations.discord_off"),
      );
    } catch (e) {
      prefs.discordRpc = !next;
      toast.error(String(e));
    }
  }
</script>

<!-- `relative` makes this a stacking context, so the account/window dropdowns inside it are capped
     at this z: it must outrank the panels below (LyricsPanel/QueuePanel, z-30). Full screen is
     the exception: it sits at z-40 so dialogs (z-50) can open over it, so the bar has to duck
     under it instead of the other way round. Modal backdrops sit at z-[49], under this bar, so the
     window can still be dragged and closed with a dialog open (#427). pointer-events-auto because
     an open dialog sets `pointer-events: none` on <body>; `data-window-control` marks the buttons
     that don't dismiss it (`onWindowChrome`). -->
<header
  data-tauri-drag-region
  data-titlebar
  data-over-mesh={np.open && playback.now && appearance.artworkBackground ? "true" : undefined}
  class="pointer-events-auto relative {ui.fullScreenOpen
    ? 'z-0'
    : 'z-50'} flex h-10 shrink-0 select-none items-center justify-between border-none px-3 {np.open && playback.now && appearance.artworkBackground
    ? 'bg-transparent'
    : 'bg-background/60 backdrop-blur-xl'}"
>
  <!-- macOS overlay style floats the traffic lights over the top-left of the webview, so the row
	     starts clear of them. `trafficLightPosition` in tauri.macos.conf.json centres them in this
	     40px bar and insets them 14px (#189); they end near 68px, so 76px leaves comfortable air. -->
  <div
    class="flex h-full items-center gap-2.5 {win.chrome === 'overlay'
      ? 'pl-[76px]'
      : ''}"
  >
    <!-- Brand Mark: Tactile squircle badge matching universal app icons -->
    <div
      class="pointer-events-none flex size-6.5 shrink-0 items-center justify-center rounded-lg bg-primary/14 shadow-2xs "
      style="border-radius: calc(var(--radius) * 0.9);"
    >
      <img
        src={appIcon.src}
        alt="ChorusDeck"
        class="size-4 object-contain"
        style="image-rendering: -webkit-optimize-contrast;"
      />
    </div>

    <!-- Navigation Island: Sleek unified floating capsule -->
    <nav
      class="flex items-center gap-0.5 rounded-full bg-card p-0.5 shadow-2xs"
      style="border-radius: var(--radius-pill);"
      aria-label="Navigation"
    >
      <button
        class="flex size-6.5 cursor-pointer items-center justify-center rounded-full text-foreground/75 hover:bg-foreground/10 hover:text-foreground disabled:pointer-events-none disabled:opacity-20"
        onclick={() => history.back()}
        disabled={depth === 0}
        title={t("common.back")}
        aria-label={t("common.back")}
      >
        <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2.2} class="size-3.5" />
      </button>
      <button
        class="flex size-6.5 cursor-pointer items-center justify-center rounded-full text-foreground/75 hover:bg-foreground/10 hover:text-foreground disabled:pointer-events-none disabled:opacity-20"
        onclick={() => history.forward()}
        disabled={depth === deepest}
        title={t("common.forward")}
        aria-label={t("common.forward")}
      >
        <HugeiconsIcon
          icon={ArrowRight01Icon}
          strokeWidth={2.2}
          class="size-3.5"
        />
      </button>
      <button
        class="flex size-6.5 cursor-pointer items-center justify-center rounded-full text-foreground/75 hover:bg-foreground/10 hover:text-foreground"
        onclick={refreshView}
        title={t("common.refresh")}
        aria-label={t("common.refresh")}
      >
        <HugeiconsIcon icon={Refresh03Icon} strokeWidth={2.2} class="size-3.5" />
      </button>
    </nav>
  </div>

  <!-- Center Search Bar (with live suggestions dropdown) -->
  <div
    data-tauri-drag-region
    class="pointer-events-none absolute inset-x-0 hidden items-center justify-center min-[52rem]:flex"
  >
    <form
      onsubmit={submitTitlebarSearch}
      class="pointer-events-auto relative w-full max-w-[20rem] transition-[max-width] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] focus-within:max-w-[34rem]"
    >
      <HugeiconsIcon
        icon={Search01Icon}
        strokeWidth={2}
        class="pointer-events-none absolute left-3 top-1/2 z-10 size-3.5 -translate-y-1/2 text-muted-foreground"
      />
      <SearchSuggest
        bind:value={searchQuery}
        placeholder={t("nav.search")}
        inputClass="h-8 w-full rounded-full border-0 bg-card pl-8.5 pr-3 text-xs text-foreground shadow-none outline-none placeholder:text-muted-foreground/80 focus-visible:border-0 focus-visible:ring-0 focus-visible:outline-none"
        panelClass="left-0 right-0 mt-2 rounded-3xl"
      />
    </form>
  </div>

  <!-- Right Actions: Utility Tools Capsule + Window Controls -->
  <div class="flex h-full items-center gap-2">
    <!-- Utility Island: Theme, Discord, Fullscreen, Mini Player -->
    <div
      class="flex items-center gap-0.5 rounded-full bg-card/60 p-0.5 shadow-2xs"
      style="border-radius: var(--radius-pill);"
    >
      <button
        class="flex size-6.5 cursor-pointer items-center justify-center rounded-full text-muted-foreground hover:bg-foreground/10 hover:text-foreground"
        onpointerdown={(e) => {
          if (e.button === 0) {
            e.preventDefault();
            toggleThemeWithCircularRipple(e, toggleMode);
          }
        }}
        onclick={(e) => {
          if (e.detail === 0) toggleThemeWithCircularRipple(e, toggleMode);
        }}
        title={t("a11y.toggle_theme")}
        aria-label={t("a11y.toggle_theme")}
      >
        <HugeiconsIcon
          icon={Sun01Icon}
          strokeWidth={2}
          class="size-3.5 dark:hidden"
        />
        <HugeiconsIcon
          icon={Moon02Icon}
          strokeWidth={2}
          class="hidden size-3.5 dark:block"
        />
      </button>

      <button
        class="flex size-6.5 cursor-pointer items-center justify-center rounded-full text-muted-foreground hover:bg-foreground/10 hover:text-foreground {discordOn
          ? 'text-foreground'
          : ''}"
        onclick={toggleDiscord}
        title={discordOn
          ? t("integrations.discord_tooltip_on")
          : t("integrations.discord_tooltip_off")}
        aria-label={t("settings.general.discord_rpc")}
      >
        <span class="relative flex items-center justify-center">
          <DiscordIcon class="size-3.5" />
          <!-- Presence status dot, Discord-style: green = live, red = off. -->
          <span
            class="absolute -right-0.5 -top-0.5 size-1.5 rounded-full ring-[1.5px] ring-background {discordOn
              ? 'bg-emerald-500 shadow-[0_0_6px_rgba(16,185,129,0.7)]'
              : 'bg-red-500/80'}"
          ></span>
        </span>
      </button>

      <!-- Mini player: hides the app to the tray and hands over to the floating widget -->
      <button
        class="flex size-6.5 cursor-pointer items-center justify-center rounded-full text-muted-foreground hover:bg-foreground/10 hover:text-foreground"
        onpointerdown={(e) => {
          if (e.button === 0) {
            e.preventDefault();
            openMiniPlayer();
          }
        }}
        onclick={(e) => {
          if (e.detail === 0) openMiniPlayer();
        }}
        title={t("a11y.toggle_mini")}
        aria-label={t("a11y.toggle_mini")}
      >
        <HugeiconsIcon icon={MinimizeScreenIcon} strokeWidth={2} class="size-3.5" />
      </button>
    </div>

    <!-- Window Controls: Minimize, Maximize/Restore, Close -->
    {#if win.chrome === "off"}
      <div class="flex items-center gap-1 ml-1">
        {#if win.minimize}
          <button
            class="flex size-7 cursor-pointer items-center justify-center rounded-lg text-muted-foreground hover:bg-foreground/10 hover:text-foreground"
            data-window-control
            onclick={() => w.minimize()}
            title={t("common.minimize")}
            aria-label={t("common.minimize")}
            style="border-radius: calc(var(--radius) * 0.9);"
          >
            <svg class="size-3" viewBox="0 0 10 10" fill="none" stroke="currentColor" stroke-width="1.2" stroke-linecap="round">
              <path d="M1 5h8" />
            </svg>
          </button>
        {/if}
        {#if win.maximize}
          <button
            class="flex size-7 cursor-pointer items-center justify-center rounded-lg text-muted-foreground hover:bg-foreground/10 hover:text-foreground"
            data-window-control
            onclick={() => w.toggleMaximize()}
            title={win.maximized ? t("common.restore") : t("common.maximize")}
            aria-label={win.maximized
              ? t("common.restore")
              : t("common.maximize")}
            style="border-radius: calc(var(--radius) * 0.9);"
          >
            {#if win.maximized}
              <!-- Native Windows Restore symbol: two overlapping clean squares -->
              <svg class="size-3" viewBox="0 0 10 10" fill="none" stroke="currentColor" stroke-width="1.1">
                <path d="M3 2.5V0.8h6.2v6.2H7.5" stroke-linecap="round" stroke-linejoin="round" />
                <rect x="0.8" y="2.5" width="6.7" height="6.7" rx="0.8" />
              </svg>
            {:else}
              <!-- Native Windows Maximize symbol: clean single square -->
              <svg class="size-3" viewBox="0 0 10 10" fill="none" stroke="currentColor" stroke-width="1.2">
                <rect x="0.8" y="0.8" width="8.4" height="8.4" rx="1" />
              </svg>
            {/if}
          </button>
        {/if}
        <button
          class="flex size-7 cursor-pointer items-center justify-center rounded-lg text-muted-foreground hover:bg-destructive hover:text-destructive-foreground"
          data-window-control
          onclick={() => w.close()}
          title={t("common.close")}
          aria-label={t("common.close")}
          style="border-radius: calc(var(--radius) * 0.9);"
        >
          <svg class="size-3" viewBox="0 0 10 10" fill="none" stroke="currentColor" stroke-width="1.2" stroke-linecap="round">
            <path d="M1.5 1.5l7 7M8.5 1.5l-7 7" />
          </svg>
        </button>
      </div>
    {:else}
      <!-- The system frame owns closing; leave a little air before its own buttons. -->
      <div class="w-1"></div>
    {/if}
  </div>
</header>
