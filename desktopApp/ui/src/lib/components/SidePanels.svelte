<script lang="ts">
  import { fade, fly } from "svelte/transition";
  import { ms, cubicOut, DURATION } from "$lib/motion";
  import { beforeNavigate } from "$app/navigation";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    Maximize01Icon,
    Minimize01Icon,
    Cancel01Icon,
    MusicNote01Icon,
    TextFontIcon,
  } from "@hugeicons/core-free-icons";
  import SyncedLyricsView from "./SyncedLyricsView.svelte";
  import QueueList from "./QueueList.svelte";
  import { ui, playback } from "$lib/player.svelte";
  import { artRoom } from "$lib/artroom.svelte";
  import { appearance } from "$lib/theme.svelte";
  import { t } from "$lib/i18n.svelte";

  let {
    lyricsOpen = false,
    queueOpen = false,
    onCloseLyrics,
    onCloseQueue,
  }: {
    lyricsOpen: boolean;
    queueOpen: boolean;
    onCloseLyrics: () => void;
    onCloseQueue: () => void;
  } = $props();

  let expanded = $state(false);

  // If lyrics are closed while expanded (e.g. via PlayerBar button), exit expanded mode so
  // the fullscreen lyrics overlay never gets stuck open.
  $effect(() => {
    if (!lyricsOpen && expanded) expanded = false;
  });

  // Follow ambient album art wash and lighting for lyrics & queue
  const room = artRoom(() => (lyricsOpen || queueOpen) && appearance.lyricsQueueBlur);

  // Expanded, the panel covers the page — so navigating anywhere means the user wants to see that
  // page, not the lyrics.
  beforeNavigate(() => {
    if (expanded) onCloseLyrics();
  });

  const open = $derived(lyricsOpen || queueOpen);
  const bothOpen = $derived(lyricsOpen && queueOpen);
  const isExpanded = $derived(expanded && lyricsOpen);

  let everLyrics = $state(false);
  let everQueue = $state(false);
  $effect(() => {
    if (lyricsOpen) everLyrics = true;
    if (queueOpen) everQueue = true;
  });
</script>

<svelte:window
  onkeydown={(e) => {
    if (isExpanded && e.key === "Escape" && !e.defaultPrevented) {
      e.preventDefault();
      expanded = false;
    }
  }}
/>

<!-- Small screen backdrop scrim: dismisses on tap below lg -->
{#if open && !isExpanded}
  <button
    class="absolute inset-0 z-20 cursor-default bg-black/40 lg:hidden"
    onclick={() => {
      onCloseLyrics();
      onCloseQueue();
    }}
    aria-label={t("common.close")}
    transition:fade={{ duration: ms(DURATION.fast) }}
  ></button>
{/if}

<!-- Unified Side Drawer / Expanded Lyrics: keeps single <LyricsView> & <QueueList> instances mounted -->
<aside
  data-side-panel={open && !isExpanded ? "" : undefined}
  data-side-panel-expanded={open && isExpanded ? "" : undefined}
  inert={!open}
  aria-hidden={!open}
  class="transition-[transform,opacity] duration-[220ms] ease-[cubic-bezier(0.22,1,0.36,1)] motion-reduce:transition-none {open
    ? 'translate-x-0 opacity-100 pointer-events-auto'
    : 'translate-x-8 opacity-0 pointer-events-none'} {isExpanded
    ? 'absolute inset-0 z-20 flex h-full w-full flex-col bg-background/95 text-foreground overflow-hidden'
    : bothOpen
      ? 'absolute inset-y-0 right-0 z-30 flex h-full w-[40rem] max-w-[calc(100vw-5rem)] flex-row border-l bg-card/95 shadow-2xl overflow-hidden'
      : 'absolute inset-y-0 right-0 z-30 flex h-full w-80 max-w-[80vw] flex-col border-l bg-card/95 shadow-2xl overflow-hidden'}"
>
  <!-- Ambient album art gradient wash behind lyrics / queue -->
  {#if (lyricsOpen || queueOpen) && appearance.artworkBackground && appearance.lyricsQueueBlur}
    {#if room.wash}
      {#key room.wash}
        <div
          transition:fade={{
            duration: appearance.reduceBackdropMotion
              ? 0
              : appearance.backdropCrossfadeMs,
          }}
          style="background-image:url({room.wash});background-size:100% 100%;{room.washVars}"
          class="pointer-events-none absolute inset-0 art-wash {isExpanded
            ? 'opacity-[min(0.45,var(--wash-light))] dark:opacity-[min(0.55,var(--wash-dark))]'
            : 'opacity-[min(0.25,var(--wash-light))] dark:opacity-[min(0.3,var(--wash-dark))]'} mix-blend-screen dark:mix-blend-lighten"
        ></div>
      {/key}
    {/if}
    {#if appearance.backdropStyle !== 'simple'}
      <div
        class="pointer-events-none absolute {isExpanded ? '-inset-[15%]' : '-inset-[20%]'}"
        style="background-image:{room.mesh};opacity:{appearance.meshIntensity}"
      ></div>
    {/if}
    <!-- Contrast scrim so text, artist names, durations & controls remain legible over any mesh color -->
    <div
      class="pointer-events-none absolute inset-0"
      style="background: linear-gradient(180deg, rgba(0,0,0,0.42) 0%, rgba(0,0,0,0.56) 55%, rgba(0,0,0,0.70) 100%);"
    ></div>
    {#if isExpanded}
      <div
        class="pointer-events-none absolute inset-0"
        style="background-image:radial-gradient(110% 90% at 50% 42%, transparent 20%, color-mix(in srgb, var(--background) 75%, transparent) 100%)"
      ></div>
    {/if}
    <!-- AMOLED deep dark ambient color gradient -->
    <div
      class="pointer-events-none absolute inset-0 hidden dark:[.pure-black_&]:block"
      style="background: radial-gradient(ellipse 90% 70% at 50% 20%, color-mix(in srgb, var(--primary) 24%, transparent) 0%, color-mix(in srgb, var(--primary) 6%, color-mix(in srgb, var(--background) calc(var(--window-opacity, 1) * 100%), transparent)) 55%, color-mix(in srgb, var(--background) calc(var(--window-opacity, 1) * 100%), transparent) 90%);"
    ></div>
  {/if}

  {#if everLyrics}
    <div
      class:hidden={!lyricsOpen}
      inert={!lyricsOpen}
      aria-hidden={!lyricsOpen}
      class={isExpanded
        ? `relative z-10 flex h-full w-full min-w-0 flex-1 flex-col transition-[padding] duration-200 ${ui.sidebarCollapsed ? "pl-16" : "lg:pl-60 pl-16"}`
        : bothOpen
          ? "relative z-10 flex h-full w-80 max-w-[50%] shrink-0 flex-col border-r border-transparent"
          : "relative z-10 flex h-full w-80 max-w-full shrink-0 flex-col"}
    >
      {#if isExpanded}
        <div
          class="relative z-10 flex shrink-0 items-center justify-between px-6 py-3.5"
        >
          <button
            type="button"
            onclick={() => (expanded = false)}
            class="flex cursor-pointer items-center gap-2 rounded-full border border-transparent bg-foreground/6 px-3.5 py-1.5 text-xs font-semibold text-foreground shadow-xs transition-colors duration-150 hover:bg-foreground/12"
            aria-label={t("a11y.shrink_lyrics")}
          >
            <HugeiconsIcon icon={Minimize01Icon} class="h-3.5 w-3.5" />
            <span>{t("player.shrink_lyrics")}</span>
          </button>

          {#if playback.now}
            <div
              class="flex flex-col items-center text-center px-4 py-1 rounded-2xl border border-transparent bg-foreground/5 max-w-md min-w-0 shadow-xs"
            >
              <span
                class="font-heading font-semibold text-xs tracking-tight text-foreground truncate max-w-sm"
                >{playback.now.title}</span
              >
              <span class="text-[11px] text-muted-foreground truncate max-w-xs"
                >{playback.now.artists}</span
              >
            </div>
          {:else}
            <h2 class="font-heading text-sm font-semibold">{t("lyrics.title")}</h2>
          {/if}

          <button
            type="button"
            onclick={onCloseLyrics}
            class="flex size-8 cursor-pointer items-center justify-center rounded-full border border-transparent bg-foreground/6 text-muted-foreground transition-colors duration-150 hover:bg-foreground/12 hover:text-foreground shadow-xs"
            aria-label={t("a11y.close_lyrics")}
          >
            <HugeiconsIcon icon={Cancel01Icon} class="h-3.5 w-3.5" />
          </button>
        </div>
      {:else}
        <div
          data-side-panel-header
          class="flex shrink-0 items-center justify-between px-4 py-3"
        >
          <div class="flex items-center gap-2.5">
            <div
              class="flex size-7 items-center justify-center rounded-xl bg-primary/14 text-primary shadow-xs "
            >
              <HugeiconsIcon icon={TextFontIcon} class="size-3.5" />
            </div>
            <h2
              class="font-heading text-sm font-semibold tracking-tight text-foreground"
            >
              {t("lyrics.title")}
            </h2>
          </div>
          <div class="flex items-center gap-1.5">
            <button
              type="button"
              onclick={() => (expanded = true)}
              class="flex size-7 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors duration-150 hover:bg-foreground/10 hover:text-foreground"
              aria-label={t("a11y.expand_lyrics")}
            >
              <HugeiconsIcon icon={Maximize01Icon} class="h-3.5 w-3.5" />
            </button>
            <button
              type="button"
              onclick={onCloseLyrics}
              class="flex size-7 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors duration-150 hover:bg-foreground/10 hover:text-foreground"
              aria-label={t("a11y.close_lyrics")}
            >
              <HugeiconsIcon icon={Cancel01Icon} class="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      {/if}
      <div class="relative z-10 flex-1 min-h-0 overflow-hidden flex flex-col">
        <SyncedLyricsView expanded={isExpanded} visible={lyricsOpen && !ui.settingsOpen} />
      </div>
    </div>
  {/if}

  {#if everQueue}
    <div
      class:hidden={!queueOpen || isExpanded}
      inert={!queueOpen || isExpanded}
      aria-hidden={!queueOpen || isExpanded}
      class={bothOpen
        ? "relative z-10 flex h-full w-80 max-w-[50%] shrink-0 flex-col"
        : "relative z-10 flex h-full w-80 max-w-full shrink-0 flex-col"}
    >
      <div
        data-side-panel-header
        class="flex shrink-0 items-center justify-between px-4 py-3"
      >
        <div class="flex items-center gap-2.5">
          <div
            class="flex size-7 items-center justify-center rounded-xl bg-primary/14 text-primary shadow-xs "
          >
            <HugeiconsIcon icon={MusicNote01Icon} class="size-3.5" />
          </div>
          <h2
            class="font-heading text-sm font-semibold tracking-tight text-foreground"
          >
            {t("queue.title")}
          </h2>
        </div>
        <button
          type="button"
          onclick={onCloseQueue}
          class="flex size-7 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors duration-150 hover:bg-foreground/10 hover:text-foreground"
          aria-label={t("a11y.close_queue")}
        >
          <HugeiconsIcon icon={Cancel01Icon} class="h-3.5 w-3.5" />
        </button>
      </div>
      <QueueList visible={queueOpen && !isExpanded && !ui.settingsOpen} />
    </div>
  {/if}
</aside>
