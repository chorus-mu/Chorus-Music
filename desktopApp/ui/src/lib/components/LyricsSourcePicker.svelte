<script lang="ts">
  // The lyrics footer's source switch (#23): every provider's answer for this song side by side,
  // one click to keep one, a timing nudge, and a search for when service's title is what went
  // wrong. A pick lands on the lyrics behind the popover straight away, so they're the preview.
  import { tick, untrack } from "svelte";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    ArrowRight01Icon,
    ArrowTurnBackwardIcon,
    ArrowUp01Icon,
    LinkSquare02Icon,
    MagicWand01Icon,
    MinusSignIcon,
    PinIcon,
    PlusSignIcon,
    Search01Icon,
    Settings02Icon,
    TextFontIcon,
    Tick02Icon,
    Timer01Icon,
    TranslateIcon,
  } from "@hugeicons/core-free-icons";
  import ChorusDeckLoader from "./ChorusDeckLoader.svelte";
  import * as Popover from "$lib/components/ui/popover";
  import { Button } from "$lib/components/ui/button";
  import { Input } from "$lib/components/ui/input";
  import * as api from "$lib/api";
  import { t, currentLocale } from "$lib/i18n.svelte";
  import { KIND_CLASS, KIND_LABEL, lyricsKind } from "$lib/lyricsSources";
  import { goto } from "$app/navigation";

  let {
    lyrics,
    track,
    open = $bindable(false),
    onchange,
    anchor,
  }: {
    lyrics: api.Lyrics | null;
    track: api.LyricsTrack;
    open?: boolean;
    /** New lyrics for `videoId`; the view drops them if the song has moved on. */
    onchange: (lyrics: api.Lyrics | null, videoId: string) => void;
    anchor?: HTMLElement | null;
  } = $props();

  /** One step of the timing nudge. A quarter second is under what anyone hears as early. */
  const STEP_MS = 250;
  const MAX_OFFSET_MS = 15_000;

  type Result =
    | { status: "idle" | "loading" | "error" }
    | { status: "done"; lyrics: api.Lyrics | null };

  let providers = $state<api.LyricsProvider[]>([]);
  let results = $state<Record<string, Result>>({});
  /** Which song and query `results` belong to. A late answer for another one is dropped. */
  let resultsFor = "";
  /** A title and artist typed by hand, in place of the song's own. */
  let query = $state<{ title: string; artists: string } | null>(null);
  let searchOpen = $state(false);
  let draftTitle = $state("");
  let draftArtists = $state("");
  let titleInput = $state<HTMLInputElement | null>(null);
  /** The row being kept ('auto' for Automatic) while Rust stores the choice. */
  let busy = $state<string | null>(null);

  const pinned = $derived(!!lyrics?.pinned);
  const offset = $derived(lyrics?.offset_ms ?? 0);
  // A typed title is a different song as far as the providers know, so the album goes; the length
  // stays, it's still the recording that's playing.
  const request = $derived(
    query ? { ...track, ...query, album: undefined, searched: true } : track,
  );
  const creditNames = (authors: string[], locale: string) =>
    new Intl.ListFormat(locale, { style: "long", type: "conjunction" }).format(
      authors,
    );

  /** A community lyric is credited to the people who synced it; anything else to its source. */
  const attribution = $derived(
    !lyrics
      ? t("lyrics.find")
      : lyrics.authors?.length
        ? t("lyrics.synced_by", {
            names: creditNames(lyrics.authors, currentLocale.id),
          })
        : lyrics.source.startsWith("Source:")
          ? lyrics.source
          : t("lyrics.source", { source: lyrics.source }),
  );
  const offsetLabel = $derived(
    t("lyrics.timing_value", {
      value: new Intl.NumberFormat(currentLocale.id, {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2,
        signDisplay: "exceptZero",
      }).format(offset / 1000),
    }),
  );

  // A new song closes the picker and forgets the last one's answers and search.
  let shownFor = "";
  $effect(() => {
    const id = track.videoId;
    if (id === shownFor) return;
    shownFor = id;
    open = false;
    query = null;
    searchOpen = false;
    resultsFor = "";
  });

  // Opened on a song nothing was found for, every provider has already said no: the title
  // search is the useful part, so it opens with it.
  $effect(() => {
    if (!open) return;
    untrack(() => {
      refresh();
      if (!lyrics && !query) openSearch();
    });
  });

  /** Ask every provider that's on, once per song and query. The one on screen already answered. */
  async function refresh() {
    providers = await api.lyricsProviders();
    const key = `${request.videoId}\n${query?.title ?? ""}\n${query?.artists ?? ""}`;
    if (key === resultsFor) return;
    resultsFor = key;
    results = {};
    for (const p of providers) {
      if (!query && lyrics?.provider === p.id)
        results[p.id] = { status: "done", lyrics };
      else results[p.id] = { status: "idle" };
      if (p.on && results[p.id].status === "idle") check(p.id);
    }
  }

  function check(id: string) {
    const key = resultsFor;
    results[id] = { status: "loading" };
    api
      .getLyrics({ ...request, source: id })
      .then((l) => {
        if (resultsFor === key) results[id] = { status: "done", lyrics: l };
      })
      .catch(() => {
        if (resultsFor === key) results[id] = { status: "error" };
      });
  }

  /** Keep a provider's lyrics for this song (`null`: back to Automatic). Shown before Rust has
   *  stored it: the preview already is those lyrics. */
  async function choose(id: string | null) {
    const videoId = track.videoId;
    const r = id ? results[id] : undefined;
    if (id && (r?.status !== "done" || !r.lyrics)) return;
    // A nudge still waiting to be saved belongs to the lyrics being replaced.
    clearTimeout(offsetTimer);
    if (r?.status === "done" && r.lyrics) {
      onchange({ ...r.lyrics, pinned: true, offset_ms: 0 }, videoId);
    }
    busy = id ?? "auto";
    try {
      // Automatic is the song's own details; a pick is refetched with what found it.
      const l = await api.chooseLyricsSource({
        ...(id ? request : track),
        source: id,
      });
      if (l || !id) onchange(l, videoId);
    } finally {
      busy = null;
    }
  }

  let offsetTimer: ReturnType<typeof setTimeout> | undefined;
  /** Nudge the timing (`by = 0` resets it). Saved once the clicking stops. Not while a pick is
   *  being stored: that write would land after this one and put the timing back. */
  function nudge(by: number) {
    if (!lyrics || busy) return;
    const ms =
      by === 0
        ? 0
        : Math.max(-MAX_OFFSET_MS, Math.min(MAX_OFFSET_MS, offset + by));
    const videoId = track.videoId;
    onchange({ ...lyrics, offset_ms: ms, pinned: true }, videoId);
    clearTimeout(offsetTimer);
    offsetTimer = setTimeout(() => api.setLyricsOffset(videoId, ms), 400);
  }

  async function openSearch() {
    draftTitle = query?.title ?? track.title;
    draftArtists = query?.artists ?? track.artists;
    searchOpen = true;
    await tick();
    titleInput?.select();
  }

  function search(e: SubmitEvent) {
    e.preventDefault();
    const title = draftTitle.trim();
    if (!title) return;
    query = { title, artists: draftArtists.trim() };
    searchOpen = false;
    refresh();
  }

  function clearSearch() {
    query = null;
    searchOpen = false;
    refresh();
  }

  function openSettings() {
    open = false;
    goto("/settings?tab=playback#settings-lyrics");
  }
</script>

<Popover.Root bind:open>
  <Popover.Trigger
    class="group flex min-w-0 max-w-full cursor-pointer items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium transition-all duration-150 hover:bg-foreground/8 hover:text-foreground active:scale-[0.98] data-[state=open]:bg-foreground/10 data-[state=open]:text-foreground"
    style="border-radius: calc(var(--radius) * 1.5);"
    title={lyrics?.pinned
      ? t("lyrics.chosen")
      : lyrics?.authors?.length
        ? attribution
        : undefined}
  >
    {#if !lyrics}
      <HugeiconsIcon icon={Search01Icon} class="h-3.5 w-3.5 shrink-0" />
    {/if}
    <span class="truncate block min-w-0 flex-1">{attribution}</span>
    {#if lyrics?.pinned}
      <HugeiconsIcon icon={PinIcon} class="h-3 w-3 shrink-0 text-primary" />
    {/if}
    {#if offset}
      <span class="shrink-0 font-medium tabular-nums text-primary"
        >{offsetLabel}</span
      >
    {/if}
    <HugeiconsIcon
      icon={ArrowUp01Icon}
      class="h-3 w-3 shrink-0 opacity-60 transition-transform group-data-[state=open]:rotate-180"
    />
  </Popover.Trigger>
  <Popover.Content
    data-lyrics-source-popover
    data-slot="popover-content"
    side="top"
    align="center"
    customAnchor={anchor}
    sideOffset={8}
    class="flex max-h-[min(34rem,var(--bits-popover-content-available-height,32rem))] w-[312px] max-w-[calc(100vw-1rem)] flex-col gap-1.5 p-2 overflow-hidden border shadow-2xl"
    style="border-radius: calc(var(--radius) * 1.8);"
  >
    <!-- 1. Header (Clean, borderless, unboxed) -->
    <div class="flex items-center justify-between gap-2 px-2.5 py-1.5 shrink-0">
      <div class="flex items-center gap-2 min-w-0">
        <div
          class="flex size-6.5 shrink-0 items-center justify-center bg-primary/14 text-primary shadow-xs ring-1 ring-primary/20"
          style="border-radius: calc(var(--radius) * 1.1);"
        >
          <HugeiconsIcon icon={TextFontIcon} class="size-3.5" />
        </div>
        <div class="min-w-0">
          <h3
            class="font-heading text-xs font-semibold tracking-tight text-foreground"
          >
            {t("lyrics.sources_title")}
          </h3>
          <p class="text-[10px] leading-tight text-muted-foreground truncate">
            {t("lyrics.sources_hint")}
          </p>
        </div>
      </div>
      <button
        type="button"
        class="flex size-6 shrink-0 cursor-pointer items-center justify-center rounded-full border border-border/40 bg-foreground/6 text-muted-foreground transition-all duration-150 hover:bg-foreground/12 hover:text-foreground active:scale-95 shadow-xs"
        aria-label={t("lyrics.open_settings")}
        title={t("lyrics.open_settings")}
        onclick={openSettings}
      >
        <HugeiconsIcon icon={Settings02Icon} class="size-3" />
      </button>
    </div>

    <!-- 2. Middle: Scrollable Providers List -->
    <div
      class="min-h-0 flex-1 overflow-y-auto px-0.5 space-y-1.5"
      role="radiogroup"
      aria-label={t("lyrics.sources_title")}
    >
      <!-- Query Active Banner (if user searched by title) -->
      {#if query}
        <div
          data-settings-card
          class="flex items-center gap-2 rounded-xl border border-primary/25 bg-primary/10 p-2 text-xs shadow-xs"
        >
          <div
            class="flex size-5.5 shrink-0 items-center justify-center rounded-md bg-primary/20 text-primary"
          >
            <HugeiconsIcon icon={Search01Icon} class="size-3" />
          </div>
          <span
            class="min-w-0 flex-1 truncate text-[11.5px] font-medium text-foreground"
          >
            {t("lyrics.search_results", {
              query: query.artists
                ? `${query.title} · ${query.artists}`
                : query.title,
            })}
          </span>
          <button
            type="button"
            class="shrink-0 cursor-pointer rounded-full bg-primary/15 px-2 py-0.5 text-[10.5px] font-semibold text-primary transition-all duration-150 hover:bg-primary/25 active:scale-95"
            onclick={clearSearch}
          >
            {t("lyrics.search_reset")}
          </button>
        </div>
      {:else}
        <!-- Automatic Hero Bento Card -->
        <button
          type="button"
          role="radio"
          aria-checked={!pinned}
          onclick={() => pinned && choose(null)}
          class="group flex w-full cursor-pointer items-center gap-2 rounded-xl border px-2.5 py-1.5 text-left transition-all duration-150 hover:scale-[1.01] active:scale-[0.99] {!pinned
            ? 'border-primary/30 bg-primary/12 ring-1 ring-primary/25 shadow-xs'
            : 'border-border/50 bg-foreground/5 hover:bg-foreground/8 hover:border-border/80'}"
          style="border-radius: calc(var(--radius) * 1.4);"
        >
          <span
            class="flex size-6 shrink-0 items-center justify-center rounded-lg transition-all duration-150 {!pinned
              ? 'bg-primary text-primary-foreground shadow-xs'
              : 'bg-foreground/8 text-muted-foreground group-hover:text-foreground'}"
          >
            <HugeiconsIcon icon={MagicWand01Icon} class="size-3.5" />
          </span>
          <span class="min-w-0 flex-1">
            <span
              class="block text-xs font-semibold text-foreground tracking-tight"
              >{t("lyrics.automatic")}</span
            >
            <span
              class="block truncate text-[10px] text-muted-foreground"
            >
              {!pinned && lyrics
                ? t("lyrics.automatic_showing", { source: lyrics.source })
                : t("lyrics.automatic_hint")}
            </span>
          </span>
          {#if busy === "auto"}
            <ChorusDeckLoader class="size-3.5 shrink-0" />
          {:else if !pinned}
            <span
              class="flex size-4.5 shrink-0 items-center justify-center rounded-full bg-primary text-primary-foreground shadow-xs"
            >
              <HugeiconsIcon icon={Tick02Icon} class="size-2.5" />
            </span>
          {/if}
        </button>
      {/if}

      <!-- Providers Bento Section -->
      <div
        data-settings-card
        class="rounded-xl border p-1 space-y-0.5 shadow-xs"
      >
        {#each providers as p (p.id)}
          {@const r = results[p.id] ?? { status: "idle" }}
          {@const hit = r.status === "done" ? r.lyrics : null}
          {@const showing = lyrics?.provider === p.id}
          {@const chosen = showing && pinned}
          {@const dead = r.status === "done" && !hit}
          {@const via = hit?.via ?? (showing ? lyrics?.via : undefined)}
          <button
            type="button"
            role="radio"
            aria-checked={chosen}
            aria-disabled={dead || r.status === "loading"}
            title={!p.on && r.status === "idle"
              ? t("lyrics.off_hint")
              : undefined}
            onclick={() => {
              if (r.status === "idle" || r.status === "error") check(p.id);
              else if (hit && !chosen) choose(p.id);
            }}
            class="group flex w-full items-center gap-2.5 rounded-lg px-2 py-1.5 text-left transition-all duration-150 {dead
              ? 'cursor-default opacity-50'
              : 'cursor-pointer hover:bg-foreground/8 active:scale-[0.99]'} {chosen
              ? 'bg-primary/12 border border-primary/25 text-foreground ring-1 ring-primary/20 shadow-xs'
              : showing
                ? 'bg-foreground/6'
                : ''}"
          >
            <!-- Tactile squircle radio indicator -->
            <span
              class="flex size-4 shrink-0 items-center justify-center rounded-full border-2 transition-all duration-150 {showing
                ? 'border-primary bg-primary/20 text-primary'
                : dead
                  ? 'border-border/40 text-transparent'
                  : 'border-muted-foreground/35 group-hover:border-foreground/60'}"
            >
              {#if showing}
                <span class="size-1.5 rounded-full bg-primary shadow-xs"></span>
              {/if}
            </span>

            <span
              class="min-w-0 flex-1 truncate text-xs font-medium tracking-tight {dead ||
              !p.on
                ? 'text-muted-foreground'
                : 'text-foreground'}"
            >
              {p.name}{#if via}<span
                  class="ml-1 text-[10.5px] font-normal text-muted-foreground"
                  >· {t("lyrics.via", { source: via })}</span
                >{/if}
            </span>

            {#if busy === p.id}
              <ChorusDeckLoader class="size-3.5 shrink-0" />
            {/if}

            {#if r.status === "loading"}
              <span class="flex shrink-0 items-center gap-1.5">
                <span
                  class="h-3.5 w-10 animate-pulse rounded-full bg-foreground/10"
                ></span>
              </span>
            {:else if r.status === "idle"}
              <span
                class="shrink-0 text-[10px] text-muted-foreground font-medium"
              >
                {t("lyrics.off")} ·
                <span class="text-primary font-semibold group-hover:underline"
                  >{t("lyrics.check")}</span
                >
              </span>
            {:else if r.status === "error"}
              <span
                class="shrink-0 text-[10px] text-muted-foreground font-medium"
              >
                {t("lyrics.unreachable")} ·
                <span class="text-primary font-semibold group-hover:underline"
                  >{t("lyrics.retry")}</span
                >
              </span>
            {:else if hit}
              {@const kind = lyricsKind(hit)}
              <div class="flex items-center gap-1 shrink-0">
                {#if hit.lines.some((l) => l.translation)}
                  <span
                    title={t("lyrics.translated")}
                    class="flex size-4.5 items-center justify-center rounded-full bg-foreground/8 text-muted-foreground"
                  >
                    <HugeiconsIcon icon={TranslateIcon} class="size-2.5" />
                  </span>
                {/if}
                <span
                  class="shrink-0 rounded-full border border-primary/25 px-2 py-0.5 text-[9.5px] font-semibold tracking-wide {KIND_CLASS[
                    kind
                  ]} shadow-2xs"
                >
                  {t(KIND_LABEL[kind])}
                </span>
              </div>
            {:else}
              <span
                class="shrink-0 text-[10.5px] text-muted-foreground/60 font-medium"
                >{t("lyrics.not_found")}</span
              >
            {/if}
          </button>
        {/each}
      </div>
    </div>

    <!-- 3. Footer Box Card (Timing + Feedback + Editor + Search) -->
    <div
      data-settings-card
      class="shrink-0 p-1.5 space-y-1.5 border shadow-xs"
      style="border-radius: calc(max(0px, var(--radius) * 1.6));"
    >
      <!-- Timing Bento Card -->
      {#if lyrics?.synced}
        <div
          class="rounded-lg border border-border/40 bg-foreground/3 px-2 py-1.5 flex items-center justify-between gap-2 shadow-2xs"
        >
          <div class="flex items-center gap-1.5 min-w-0">
            <div
              class="flex size-5.5 shrink-0 items-center justify-center rounded-md bg-primary/12 text-primary ring-1 ring-primary/20 shadow-2xs"
            >
              <HugeiconsIcon icon={Timer01Icon} class="size-2.5" />
            </div>
            <span
              class="text-[11.5px] font-semibold text-foreground tracking-tight"
            >
              {t("lyrics.timing")}
            </span>
          </div>
          <div class="flex shrink-0 items-center gap-1">
            <div
              class="flex items-center rounded-full border border-border/40 bg-foreground/6 p-0.5 shadow-2xs"
            >
              <button
                type="button"
                class="flex size-5 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-all duration-150 hover:bg-foreground/12 hover:text-foreground active:scale-95 disabled:pointer-events-none disabled:opacity-40"
                disabled={busy !== null}
                aria-label={t("lyrics.timing_earlier")}
                title={t("lyrics.timing_earlier")}
                onclick={() => nudge(-STEP_MS)}
              >
                <HugeiconsIcon icon={MinusSignIcon} class="size-2.5" />
              </button>
              <span
                class="w-11 text-center text-[10.5px] font-semibold tabular-nums {offset
                  ? 'text-primary'
                  : 'text-foreground/85'}"
                aria-live="polite"
              >
                {offsetLabel}
              </span>
              <button
                type="button"
                class="flex size-5 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-all duration-150 hover:bg-foreground/12 hover:text-foreground active:scale-95 disabled:pointer-events-none disabled:opacity-40"
                disabled={busy !== null}
                aria-label={t("lyrics.timing_later")}
                title={t("lyrics.timing_later")}
                onclick={() => nudge(STEP_MS)}
              >
                <HugeiconsIcon icon={PlusSignIcon} class="size-2.5" />
              </button>
            </div>
            <!-- Held in place when there's nothing to reset, so the stepper doesn't jump. -->
            <button
              type="button"
              class="flex size-5 shrink-0 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-all duration-150 hover:bg-foreground/10 hover:text-foreground active:scale-95 {offset
                ? ''
                : 'invisible'}"
              aria-label={t("lyrics.timing_reset")}
              title={t("lyrics.timing_reset")}
              onclick={() => nudge(0)}
            >
              <HugeiconsIcon icon={ArrowTurnBackwardIcon} class="size-2.5" />
            </button>
          </div>
        </div>
      {/if}

      {#if lyrics?.provider === "unison"}
        <!-- Unison votes are signed with a Better Lyrics key, so they happen on its site (#342). -->
        <button
          type="button"
          class="flex w-full cursor-pointer items-center gap-1.5 rounded-lg border border-border/40 bg-foreground/3 px-2 py-1.5 text-[11px] font-medium text-muted-foreground transition-all duration-150 hover:bg-foreground/8 hover:text-foreground shadow-2xs"
          onclick={() =>
            api.openExternal(
              `https://unison.betterlyrics.org/song/${encodeURIComponent(track.videoId)}`,
            )}
        >
          <HugeiconsIcon icon={LinkSquare02Icon} class="size-2.5" />
          {t("lyrics.unison_feedback")}
        </button>
      {/if}

      {#if searchOpen}
        <form
          class="space-y-1.5 rounded-lg border border-border/40 bg-foreground/3 p-2 shadow-2xs"
          onsubmit={search}
        >
          <div
            class="flex items-center gap-1.5 text-xs font-semibold text-foreground"
          >
            <HugeiconsIcon icon={Search01Icon} class="size-3 text-primary" />
            <span>{t("lyrics.search_open")}</span>
          </div>
          <Input
            bind:ref={titleInput}
            bind:value={draftTitle}
            placeholder={t("lyrics.search_title")}
            aria-label={t("lyrics.search_title")}
            class="h-7 rounded-lg border-border/50 bg-foreground/5 text-xs"
          />
          <div class="flex gap-1.5">
            <Input
              bind:value={draftArtists}
              placeholder={t("lyrics.search_artist")}
              aria-label={t("lyrics.search_artist")}
              class="h-7 flex-1 rounded-lg border-border/50 bg-foreground/5 text-xs"
            />
            <Button
              type="submit"
              size="xs"
              class="h-7 rounded-full px-2.5 text-xs gap-1"
              disabled={!draftTitle.trim()}
            >
              <HugeiconsIcon icon={Search01Icon} class="size-2.5" />
              {t("lyrics.search_go")}
            </Button>
          </div>
        </form>
      {:else}
        <button
          type="button"
          class="group flex w-full cursor-pointer items-center justify-between rounded-lg border border-border/40 bg-foreground/3 px-2 py-1.5 text-xs font-medium text-muted-foreground transition-all duration-150 hover:bg-foreground/8 hover:text-foreground hover:border-border/60 active:scale-[0.99] shadow-2xs"
          onclick={openSearch}
        >
          <div class="flex items-center gap-1.5">
            <div
              class="flex size-5.5 shrink-0 items-center justify-center rounded-md bg-foreground/6 text-muted-foreground group-hover:text-foreground group-hover:bg-foreground/10 transition-colors"
            >
              <HugeiconsIcon icon={Search01Icon} class="size-2.5" />
            </div>
            <span class="text-[11px] font-medium"
              >{t("lyrics.search_open")}</span
            >
          </div>
          <HugeiconsIcon
            icon={ArrowRight01Icon}
            class="size-3 opacity-60 group-hover:opacity-100 group-hover:translate-x-0.5 transition-all"
          />
        </button>
      {/if}
    </div>
  </Popover.Content>
</Popover.Root>
