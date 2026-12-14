<script lang="ts" module>
  import type { Range } from "$lib/stats";
  // Kept for the session: whoever checks the month comes back to the month.
  let lastRange: Range = "month";
</script>

<script lang="ts">
  // Listening stats (#396): how much, what and when, from the plays this device has counted. One
  // local query per visit, range switch or new song (`listening_stats` in Rust); the only network
  // is the top artists' photos, through the same cache as the artist pages.
  import { untrack } from "svelte";
  import { goto } from "$app/navigation";
  import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/svelte";
  import {
    ArrowDownRight01Icon,
    ArrowUpRight01Icon,
    Chart02Icon,
    Clock01Icon,
    Delete02Icon,
    FireIcon,
    MusicNote01Icon,
    PlayCircleIcon,
    UserIcon,
    UserMultipleIcon,
    UserStar01Icon,
    Vynil03Icon,
  } from "@hugeicons/core-free-icons";
  import * as AlertDialog from "$lib/components/ui/alert-dialog";
  import * as Tabs from "$lib/components/ui/tabs";
  import { Button } from "$lib/components/ui/button";
  import { Skeleton } from "$lib/components/ui/skeleton";
  import SectionHeading from "$lib/components/SectionHeading.svelte";
  import TrackRow from "$lib/components/TrackRow.svelte";
  import MediaCard from "$lib/components/MediaCard.svelte";
  import ErrorState from "$lib/components/ErrorState.svelte";
  import ListeningChart from "$lib/components/ListeningChart.svelte";
  import ListeningHours from "$lib/components/ListeningHours.svelte";
  import ListeningDayparts from "$lib/components/ListeningDayparts.svelte";
  import * as api from "$lib/api";
  import type { ListeningStats, TopArtist } from "$lib/api";
  import { artistPage, hrefFor } from "$lib/browse";
  import { thumb } from "$lib/thumb";
  import {
    openAddToPlaylist,
    openPlayer,
    playback,
    toast,
  } from "$lib/player.svelte";
  import {
    RANGES,
    bars as toBars,
    bigDuration,
    busiest,
    change,
    listened,
    rangeStart,
    tagOf,
    type Bar,
  } from "$lib/stats";
  import { formatClock } from "$lib/timecode";
  import { currentLocale, t } from "$lib/i18n.svelte";

  // A touch heavier than HugeIcons' 1.5 on every icon on this page: the thin default read faint
  // next to the big numbers and the charts.
  const STROKE = 2;

  let range = $state<Range>(lastRange);
  let stats = $state.raw<ListeningStats | null>(null);
  // The range `stats` answers. The tabs move on the click, the numbers when the answer lands, and
  // everything drawn from `stats` reads this one so the two never mix.
  let shown = $state<Range>(lastRange);
  let error = $state<string | null>(null);

  let seq = 0;
  async function load(r: Range) {
    const mine = ++seq;
    try {
      const s = await api.listeningStats(rangeStart(r));
      if (mine !== seq) return; // a newer range or song asked since
      stats = s;
      shown = r;
      error = null;
    } catch (e) {
      if (mine === seq) error = String(e);
    }
  }

  // A song's time heard is settled when the next one starts, so each new song refreshes the page
  // as well as each range switch. The old numbers stay up meanwhile: a local query is quicker than
  // a skeleton would be.
  $effect(() => {
    playback.now?.videoId;
    const r = range;
    lastRange = r;
    untrack(() => load(r));
  });

  const tag = $derived(tagOf(currentLocale.id));
  const num = $derived(new Intl.NumberFormat(tag));
  const percent = $derived(new Intl.NumberFormat(tag, { style: "percent" }));
  const signed = $derived(
    new Intl.NumberFormat(tag, { style: "percent", signDisplay: "exceptZero" }),
  );
  const fmt = (opts: Intl.DateTimeFormatOptions) =>
    new Intl.DateTimeFormat(tag, opts);

  const chart = $derived(stats ? toBars(stats.days, shown) : []);
  const monthly = $derived(chart[0]?.key.length === 7);
  const average = $derived(
    chart.length ? (stats?.secs ?? 0) / chart.length : 0,
  );
  const peak = $derived(
    chart.reduce<Bar | undefined>(
      (top, b) => (b.secs > (top?.secs ?? 0) ? b : top),
      undefined,
    ),
  );
  const delta = $derived(stats ? change(stats.secs, stats.prevSecs) : null);
  const when = $derived(stats ? busiest(stats.hours) : null);
  const total = $derived(bigDuration(stats?.secs ?? 0, tag));
  // The rows carry our play count where an album page's carry service's.
  const songs = $derived(
    stats?.topSongs.map((s) => {
      let dur = s.song.duration;
      if (!dur || !/^[\d:]+$/.test(dur)) {
        if (s.secs && s.plays) {
          const avg = Math.round(s.secs / s.plays);
          if (avg > 0) dur = formatClock(avg);
        }
      }
      return {
        ...s.song,
        duration: dur,
        play_count: num.format(s.plays),
      };
    }) ?? [],
  );
  const nowId = $derived(playback.now?.videoId);
  const cover = $derived(
    stats?.topSongs[0]?.song.thumbnail ?? stats?.topArtists[0]?.thumbnail,
  );

  const summary = $derived(
    shown === "all"
      ? t("stats.listened.all", {
          date: fmt({ dateStyle: "long" }).format(
            new Date((stats?.firstAt ?? 0) * 1000),
          ),
        })
      : t(`stats.listened.${shown}`),
  );

  // A decorative backdrop degrades to nothing rather than a broken-image glyph (HomeHero).
  let artFailed = $state(false);
  $effect(() => {
    cover; // re-arm when the artwork changes
    artFailed = false;
  });

  // Artist photos only live on their pages. Eight at most, asked once each per visit.
  let photos = $state<Record<string, string>>({});
  let failed = $state<Record<string, boolean>>({});
  const asked = new Set<string>();
  $effect(() => {
    for (const { id } of stats?.topArtists ?? []) {
      if (!id?.startsWith("UC") || asked.has(id)) continue;
      asked.add(id);
      artistPage(id).then((p) => {
        const src = p?.avatar ?? p?.thumbnail;
        if (src) photos = { ...photos, [id]: src };
      });
    }
  });

  function play(i: number) {
    openPlayer();
    api.playPlaylist(songs, i, undefined, t("stats.top_songs"));
  }

  const openArtist = (a: TopArtist) =>
    a.id && goto(hrefFor({ kind: "artist", id: a.id, title: a.name }));

  let confirming = $state(false);
  let clearing = $state(false);
  async function clearHistory() {
    clearing = true;
    try {
      await api.clearListeningHistory();
      confirming = false;
      toast.success(t("stats.cleared"));
      await load(range);
    } catch (e) {
      toast.error(String(e));
    } finally {
      clearing = false;
    }
  }
</script>

{#snippet tile(
  icon: IconSvgElement,
  label: string,
  value: string,
  hint?: string,
)}
  <div
    data-settings-card
    class="group flex flex-col justify-between rounded-2xl border p-4 shadow-xs transition-all duration-200 hover:scale-[1.01] active:scale-[0.99]"
    style="border-radius: calc(var(--radius) * 1.6);"
  >
    <div class="flex items-center justify-between gap-2">
      <span class="truncate text-xs font-semibold text-muted-foreground tracking-tight">{label}</span>
      <div class="flex size-7.5 shrink-0 items-center justify-center rounded-xl bg-primary/12 text-primary ring-1 ring-primary/20 shadow-2xs transition-transform duration-200 group-hover:scale-105">
        <HugeiconsIcon strokeWidth={STROKE} {icon} class="size-4" />
      </div>
    </div>
    <div class="mt-3 flex min-w-0 flex-col gap-0.5">
      <span class="font-heading text-2xl sm:text-3xl font-bold tabular-nums text-foreground tracking-tight">{value}</span>
      {#if hint}
        <span class="truncate text-[11px] font-medium text-muted-foreground">{hint}</span>
      {/if}
    </div>
  </div>
{/snippet}

{#snippet fact(label: string, value: string, detail?: string)}
  <div class="flex flex-col gap-0.5">
    <span class="text-[11px] font-medium text-muted-foreground">{label}</span>
    <span class="text-xs sm:text-sm font-semibold text-foreground">
      {value}{#if detail}<span class="font-normal text-muted-foreground">
          · {detail}</span
        >{/if}
    </span>
  </div>
{/snippet}

{#snippet avatar(a: TopArtist)}
  <!-- Their photo, else the cover of their most-heard song, else a silhouette. -->
  {@const src = [a.id ? photos[a.id] : undefined, a.thumbnail].find(
    (s) => s && !failed[s],
  )}
  {#if src}
    <img
      src={thumb(src, 400)}
      alt=""
      class="h-full w-full object-cover object-[center_22%]"
      loading="lazy"
      draggable="false"
      onerror={() => (failed = { ...failed, [src]: true })}
    />
  {:else}
    <div
      class="flex h-full w-full items-center justify-center text-muted-foreground/50"
    >
      <HugeiconsIcon strokeWidth={STROKE} icon={UserIcon} class="h-1/3 w-1/3" />
    </div>
  {/if}
{/snippet}

<!-- isolate: the header's artwork sits at -z-10 and must stay inside this page (see HomeHero). -->
<div class="relative isolate">
  <header class="relative">
    {#if cover && !artFailed}
      <div
        class="art-wash pointer-events-none absolute inset-x-0 top-0 -z-10 h-[28rem] overflow-hidden"
        style="mask-image: radial-gradient(ellipse 42% 38% at 48% 35%, black 0%, black 15%, transparent 70%); -webkit-mask-image: radial-gradient(ellipse 42% 38% at 48% 35%, black 0%, black 15%, transparent 70%);"
        aria-hidden="true"
      >
        <img
          src={thumb(cover, 96)}
          alt=""
          class="absolute inset-0 h-full w-full scale-110 object-cover opacity-60 blur-2xl"
          onerror={() => (artFailed = true)}
        />
        <div
          class="absolute inset-0 bg-gradient-to-b from-transparent via-background/40 to-background"
        ></div>
      </div>
    {/if}

    <div class="flex flex-wrap items-center justify-between gap-4 px-6 pt-10">
      <div class="flex items-center gap-3">
        <div
          class="flex size-10 shrink-0 items-center justify-center bg-primary/14 text-primary shadow-xs ring-1 ring-primary/20"
          style="border-radius: calc(var(--radius) * 1.3);"
        >
          <HugeiconsIcon strokeWidth={STROKE} icon={Chart02Icon} class="size-5" />
        </div>
        <div>
          <h1 class="font-heading text-2xl font-bold tracking-tight text-foreground">
            {t("stats.title")}
          </h1>
          <p class="text-xs text-muted-foreground mt-0.5">
            {t("stats.on_device")}
          </p>
        </div>
      </div>
      {#if stats?.firstAt}
        <Tabs.Root value={range} onValueChange={(v) => (range = v as Range)}>
          <Tabs.List class="rounded-full bg-card/80 border border-border/60 p-1 shadow-2xs">
            {#each RANGES as r (r)}
              <Tabs.Trigger
                value={r}
                class="rounded-full px-3.5 py-1 text-xs font-medium transition-all duration-150 data-[state=active]:bg-primary data-[state=active]:text-primary-foreground data-[state=active]:shadow-xs"
              >
                {t(`stats.ranges.${r}`)}
              </Tabs.Trigger>
            {/each}
          </Tabs.List>
        </Tabs.Root>
      {/if}
    </div>

    {#if stats?.firstAt}
      <div class="content-in px-6 pt-6">
        <!-- Hero Overview Bento Card -->
        <div
          data-settings-card
          class="relative overflow-hidden border p-6 sm:p-8 shadow-xs"
          style="border-radius: calc(var(--radius) * 2);"
        >
          <div
            class="pointer-events-none absolute -right-16 -top-16 size-80 rounded-full bg-primary/10 blur-3xl"
            aria-hidden="true"
          ></div>
          <div class="relative z-10 flex flex-col gap-3">
            <div class="flex items-center gap-2">
              <span class="inline-flex items-center gap-1.5 rounded-full border border-primary/25 bg-primary/10 px-2.5 py-0.5 text-[11px] font-semibold text-primary shadow-2xs">
                <HugeiconsIcon icon={Clock01Icon} class="size-3" />
                {t("stats.title")}
              </span>
              {#if delta !== null && shown !== "all"}
                <span
                  class="inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-semibold tabular-nums {delta >= 0
                    ? 'border border-primary/30 bg-primary/14 text-primary shadow-2xs'
                    : 'border border-border/40 bg-foreground/6 text-foreground/75'}"
                >
                  <HugeiconsIcon
                    icon={ArrowUpRight01Icon}
                    strokeWidth={STROKE}
                    altIcon={ArrowDownRight01Icon}
                    showAlt={delta < 0}
                    class="size-3"
                  />
                  {signed.format(delta / 100)} {t(`stats.compared.${shown}`)}
                </span>
              {/if}
            </div>
            <p
              class="font-heading text-5xl font-bold leading-none tracking-tight tabular-nums sm:text-7xl text-foreground"
            >
              {#each total as part, i (i)}
                <span>{part.n}</span><span
                  class="ml-1 mr-4 text-2xl font-semibold text-muted-foreground last:mr-0 sm:text-4xl"
                  >{part.unit}</span
                >
              {/each}
            </p>
            <p class="text-xs sm:text-sm text-muted-foreground mt-1">
              {summary}
            </p>
          </div>
        </div>
      </div>
      <div class="content-in grid grid-cols-2 gap-3 px-6 pt-5 lg:grid-cols-4">
        {@render tile(
          PlayCircleIcon,
          t("stats.plays"),
          num.format(stats.plays),
        )}
        {@render tile(
          MusicNote01Icon,
          t("common.songs"),
          num.format(stats.songs),
          shown !== "all" && stats.newSongs
            ? t("stats.new_songs", { count: num.format(stats.newSongs) })
            : undefined,
        )}
        {@render tile(
          UserMultipleIcon,
          t("common.artists"),
          num.format(stats.artists),
        )}
        {@render tile(
          FireIcon,
          t("stats.streak"),
          num.format(stats.streak),
          stats.bestStreak > stats.streak
            ? t("stats.best_streak", { count: num.format(stats.bestStreak) })
            : undefined,
        )}
      </div>
    {:else if !stats && !error}
      <div class="px-6 pt-6" aria-hidden="true">
        <Skeleton class="h-32 w-full rounded-2xl" />
        <div class="mt-5 grid grid-cols-2 gap-3 lg:grid-cols-4">
          {#each Array(4) as _, i (i)}<Skeleton
              class="h-[5.5rem] rounded-2xl"
            />{/each}
        </div>
        <Skeleton class="mt-8 h-64 w-full rounded-2xl" />
      </div>
    {/if}
  </header>

  {#if error && !stats}
    <div class="px-6 pt-6">
      <ErrorState message={error} onRetry={() => load(range)} />
    </div>
  {:else if stats && !stats.firstAt}
    <!-- Nothing counted yet: say what this page becomes, rather than a wall of zeros. -->
    <div
      class="content-in flex flex-col items-center gap-3 px-6 py-24 text-center"
    >
      <div
        data-settings-card
        class="flex size-18 items-center justify-center rounded-2xl border bg-primary/10 text-primary shadow-xs"
        style="border-radius: calc(var(--radius) * 1.8);"
      >
        <HugeiconsIcon
          strokeWidth={STROKE}
          icon={Chart02Icon}
          class="size-9"
        />
      </div>
      <h2 class="font-heading text-xl font-bold tracking-tight text-foreground mt-2">
        {t("stats.empty_title")}
      </h2>
      <p class="max-w-sm text-sm text-muted-foreground">{t("stats.empty")}</p>
      <p class="max-w-sm text-xs text-muted-foreground/70">
        {t("stats.on_device")}
      </p>
    </div>
  {:else if stats}
    <div class="content-in flex flex-col gap-8 px-6 pb-12 pt-8">
      <!-- 1. Activity Bento Section -->
      <section
        data-settings-card
        class="flex flex-col gap-4 p-5 sm:p-6 border shadow-xs"
        style="border-radius: calc(var(--radius) * 1.8);"
      >
        <div class="flex flex-wrap items-center justify-between gap-3 border-b border-border/40 pb-4">
          <div class="flex items-center gap-2.5 min-w-0">
            <div class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/12 text-primary ring-1 ring-primary/20 shadow-2xs">
              <HugeiconsIcon strokeWidth={STROKE} icon={Chart02Icon} class="size-3.5" />
            </div>
            <h2 class="font-heading text-sm font-semibold text-foreground tracking-tight">
              {t("stats.activity")}
            </h2>
          </div>
          <div class="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-muted-foreground">
            {@render fact(
              t(monthly ? "stats.monthly_average" : "stats.daily_average"),
              listened(average, tag),
            )}
            {#if peak}
              <span class="hidden sm:inline text-border">·</span>
              {@render fact(
                t(monthly ? "stats.busiest_month" : "stats.busiest_day"),
                fmt(
                  monthly
                    ? { month: "long", year: "numeric" }
                    : { weekday: "short", month: "short", day: "numeric" },
                ).format(peak.date),
                listened(peak.secs, tag),
              )}
            {/if}
          </div>
        </div>
        <ListeningChart bars={chart} {monthly} peak={peak?.key} />
        {#if !stats.plays}
          <p class="text-center text-xs text-muted-foreground py-4">
            {t("stats.nothing_in_range")}
          </p>
        {/if}
      </section>

      {#if stats.plays}
        <!-- 2. Split 2-Column Bento: Top Artists & Top Songs -->
        <div class="grid gap-6 xl:grid-cols-2">
          {#if stats.topArtists.length}
            {@const top = stats.topArtists[0]}
            <section
              data-settings-card
              class="flex flex-col gap-4 p-5 border shadow-xs"
              style="border-radius: calc(var(--radius) * 1.8);"
            >
              <div class="flex items-center gap-2.5 border-b border-border/40 pb-3">
                <div class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/12 text-primary ring-1 ring-primary/20 shadow-2xs">
                  <HugeiconsIcon strokeWidth={STROKE} icon={UserStar01Icon} class="size-3.5" />
                </div>
                <h2 class="font-heading text-sm font-semibold text-foreground tracking-tight">
                  {t("stats.top_artists")}
                </h2>
              </div>
              <!-- #1 Top Artist Banner -->
              <button
                class="group flex w-full items-center gap-4 rounded-xl border border-primary/20 bg-primary/6 p-3.5 text-left shadow-2xs transition-all duration-150 hover:bg-primary/10 active:scale-[0.99] enabled:cursor-pointer"
                style="border-radius: calc(var(--radius) * 1.4);"
                disabled={!top.id}
                onclick={() => openArtist(top)}
              >
                <div class="relative size-20 shrink-0 overflow-hidden rounded-full ring-2 ring-primary/30 shadow-md">
                  {@render avatar(top)}
                </div>
                <div class="min-w-0 flex-1">
                  <div class="inline-flex items-center rounded-full bg-primary/20 px-2 py-0.5 text-[10px] font-bold tabular-nums text-primary">
                    #1
                  </div>
                  <div class="truncate font-heading text-lg font-bold tracking-tight text-foreground mt-0.5">
                    {top.name}
                  </div>
                  <div class="text-xs text-muted-foreground mt-0.5">
                    {listened(top.secs, tag)} · {t("library.play_count", { count: num.format(top.plays) })}
                  </div>
                  {#if stats.secs}
                    <div class="text-[11px] font-medium text-primary mt-0.5">
                      {t("stats.share", { percent: percent.format(top.secs / stats.secs) })}
                    </div>
                  {/if}
                </div>
              </button>
              <!-- Runners-up #2 to #5 -->
              <ol class="space-y-1">
                {#each stats.topArtists.slice(1) as a, i (a.name)}
                  <li>
                    <button
                      class="flex w-full items-center gap-2.5 rounded-lg px-2.5 py-1.5 text-left transition-colors duration-150 hover:bg-foreground/5 enabled:cursor-pointer active:scale-[0.99]"
                      disabled={!a.id}
                      onclick={() => openArtist(a)}
                    >
                      <span class="w-4 shrink-0 text-center text-xs font-semibold tabular-nums text-muted-foreground">
                        {i + 2}
                      </span>
                      <div class="size-8 shrink-0 overflow-hidden rounded-full bg-muted shadow-2xs">
                        {@render avatar(a)}
                      </div>
                      <div class="min-w-0 flex-1">
                        <div class="truncate text-xs font-medium text-foreground">{a.name}</div>
                        <div class="mt-1 h-1 overflow-hidden rounded-full bg-foreground/10">
                          <div
                            class="h-full rounded-full bg-primary/70 transition-all duration-300"
                            style="width:{top.secs ? (a.secs / top.secs) * 100 : 0}%"
                          ></div>
                        </div>
                      </div>
                      <span class="w-16 shrink-0 text-right text-xs tabular-nums text-muted-foreground font-medium">
                        {listened(a.secs, tag)}
                      </span>
                    </button>
                  </li>
                {/each}
              </ol>
            </section>
          {/if}

          <!-- Right Column: Top Songs -->
          <section
            data-settings-card
            class="flex flex-col gap-2 p-5 border shadow-xs"
            style="border-radius: calc(var(--radius) * 1.8);"
          >
            <div class="flex items-center gap-2.5 border-b border-border/40 pb-3 mb-1">
              <div class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/12 text-primary ring-1 ring-primary/20 shadow-2xs">
                <HugeiconsIcon strokeWidth={STROKE} icon={MusicNote01Icon} class="size-3.5" />
              </div>
              <h2 class="font-heading text-sm font-semibold text-foreground tracking-tight">
                {t("stats.top_songs")}
              </h2>
            </div>
            <div class="flex flex-col gap-1.5">
              {#each songs as song, i (song.video_id)}
                <TrackRow
                  {song}
                  index={i}
                  showPlayCount
                  active={song.video_id === nowId}
                  onplay={() => play(i)}
                  onAdd={() => openAddToPlaylist(song)}
                />
              {/each}
            </div>
          </section>
        </div>

        <!-- 3. Top Albums Bento -->
        {#if stats.topAlbums.length}
          <section
            data-settings-card
            class="flex flex-col gap-4 p-5 sm:p-6 border shadow-xs"
            style="border-radius: calc(var(--radius) * 1.8);"
          >
            <div class="flex items-center gap-2.5 border-b border-border/40 pb-3">
              <div class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/12 text-primary ring-1 ring-primary/20 shadow-2xs">
                <HugeiconsIcon strokeWidth={STROKE} icon={Vynil03Icon} class="size-3.5" />
              </div>
              <h2 class="font-heading text-sm font-semibold text-foreground tracking-tight">
                {t("stats.top_albums")}
              </h2>
            </div>
            <div class="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-6">
              {#each stats.topAlbums as al (al.id)}
                <MediaCard
                  item={{
                    kind: "album",
                    id: al.id,
                    title: al.title,
                    subtitle: [al.artist, listened(al.secs, tag)]
                      .filter(Boolean)
                      .join(" · "),
                    thumbnail: al.thumbnail ?? undefined,
                  }}
                />
              {/each}
            </div>
          </section>
        {/if}

        <!-- 4. When You Listen Bento -->
        <section
          data-settings-card
          class="flex flex-col gap-4 p-5 sm:p-6 border shadow-xs"
          style="border-radius: calc(var(--radius) * 1.8);"
        >
          <div class="flex flex-wrap items-center justify-between gap-3 border-b border-border/40 pb-3">
            <div class="flex items-center gap-2.5 min-w-0">
              <div class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/12 text-primary ring-1 ring-primary/20 shadow-2xs">
                <HugeiconsIcon strokeWidth={STROKE} icon={Clock01Icon} class="size-3.5" />
              </div>
              <h2 class="font-heading text-sm font-semibold text-foreground tracking-tight">
                {t("stats.when")}
              </h2>
            </div>
            {#if when}
              <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
                {@render fact(
                  t("stats.busiest_weekday"),
                  fmt({ weekday: "long" }).format(
                    new Date(2026, 0, 4 + when.day),
                  ),
                )}
                <span class="hidden sm:inline text-border">·</span>
                {@render fact(
                  t("stats.busiest_hour"),
                  fmt({ hour: "numeric" }).format(
                    new Date(2026, 0, 4, when.hour),
                  ),
                )}
              </div>
            {/if}
          </div>
          <div class="grid gap-6 lg:grid-cols-[16rem_minmax(0,1fr)] items-center">
            <ListeningDayparts hours={stats.hours} />
            <div class="min-w-0">
              <ListeningHours hours={stats.hours} />
            </div>
          </div>
        </section>
      {/if}

      <!-- 5. Footer Bento Box -->
      <footer
        data-settings-card
        class="flex flex-wrap items-center justify-between gap-3 p-4 border shadow-xs"
        style="border-radius: calc(var(--radius) * 1.5);"
      >
        <div class="flex items-center gap-2 text-xs text-muted-foreground">
          <span class="size-2 rounded-full bg-primary/60"></span>
          <span>{t("stats.on_device")}</span>
        </div>
        <Button
          variant="ghost"
          size="sm"
          class="gap-1.5 rounded-full text-xs text-muted-foreground hover:text-destructive hover:bg-destructive/10 transition-colors"
          onclick={() => (confirming = true)}
        >
          <HugeiconsIcon
            strokeWidth={STROKE}
            icon={Delete02Icon}
            class="size-3.5"
          />
          {t("stats.clear")}
        </Button>
      </footer>
    </div>
  {/if}
</div>

<AlertDialog.Root
  bind:open={() => confirming, (v) => !clearing && (confirming = v)}
>
  <AlertDialog.Content>
    <AlertDialog.Header>
      <AlertDialog.Media class="bg-destructive/10 text-destructive">
        <HugeiconsIcon strokeWidth={STROKE} icon={Delete02Icon} />
      </AlertDialog.Media>
      <AlertDialog.Title>{t("stats.clear_title")}</AlertDialog.Title>
      <AlertDialog.Description>{t("stats.clear_desc")}</AlertDialog.Description>
    </AlertDialog.Header>
    <AlertDialog.Footer>
      <AlertDialog.Cancel disabled={clearing}
        >{t("common.cancel")}</AlertDialog.Cancel
      >
      <AlertDialog.Action
        variant="destructive"
        onclick={clearHistory}
        disabled={clearing}
      >
        {clearing ? t("common.loading") : t("stats.clear_confirm")}
      </AlertDialog.Action>
    </AlertDialog.Footer>
  </AlertDialog.Content>
</AlertDialog.Root>
