<script lang="ts">
  import type { Snippet } from "svelte";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    FavouriteIcon,
    PlayIcon,
    PlayListAddIcon,
    VolumeHighIcon,
  } from "@hugeicons/core-free-icons";
  import LogoMark from "./LogoMark.svelte";
  import * as api from "$lib/api";
  import type { SongItem } from "$lib/api";
  import { thumb } from "$lib/thumb";
  import { lt } from "$lib/lt.svelte";
  import { goto } from "$app/navigation";
  import {
    anySaved,
    isLiked,
    openAddManyToPlaylist,
    playback,
    savedPlaylists,
    toast,
    toggleLike,
  } from "$lib/player.svelte";
  import {
    addedLabel,
    addedTitle,
    CELL,
    END,
    TITLE,
    type TrackColumn,
  } from "$lib/trackcolumns";
  import { tagOf } from "$lib/stats";
  import { myPlays } from "./TrackColumns.svelte";
  import SavedInPlaylists from "./SavedInPlaylists.svelte";
  import TrackMenu from "./TrackMenu.svelte";
  import ArtistLine from "./ArtistLine.svelte";
  import ExplicitIcon from "./ExplicitIcon.svelte";
  import { currentLocale, t } from "$lib/i18n.svelte";
  import { keyOf } from "$lib/shortcuts";
  import { formatClock } from "$lib/timecode";
  import { attachWarmTrack } from "$lib/ahead";
  import type { TrackSelection } from "$lib/selection.svelte";
  import { Checkbox } from "./ui/checkbox";

  let {
    song,
    index,
    active = false,
    hideThumb = false,
    compact = false,
    showPlayCount = false,
    columns,
    hideLike = false,
    onplay,
    onAdd,
    onRemove,
    removeLabel = t("player.remove_from_playlist"),
    playlistId,
    queueIndex,
    inLibraryList = false,
    selection,
    selectionKey,
    lazy = false,
    trailing,
  }: {
    song: SongItem;

    index?: number;
    active?: boolean;

    hideThumb?: boolean;

    compact?: boolean;

    showPlayCount?: boolean;

    columns?: TrackColumn[];

    hideLike?: boolean;
    onplay: () => void;

    inLibraryList?: boolean;

    onAdd?: () => void;

    onRemove?: () => void;
    removeLabel?: string;

    playlistId?: string | null;

    queueIndex?: number;

    selection?: TrackSelection;
    selectionKey?: string;

    lazy?: boolean;

    trailing?: Snippet;
  } = $props();
  const selectionDescriptionId = $props.id();
  const guestAdd = $derived(lt.role === "guest");
  const selectable = $derived(
    !!selection?.active && selectionKey !== undefined,
  );
  const selected = $derived(selection?.has(selectionKey) ?? false);
  const rowAdd = $derived(
    onAdd
      ? () => {
          if (!(selectable && selected && selection!.count > 1)) onAdd();
          else if (selection!.pending || selection!.selectingAll)
            toast(
              selection!.pending
                ? t("selection.pending", { count: selection!.pending })
                : t("common.loading"),
            );
          else openAddManyToPlaylist([...selection!.songs]);
        }
      : undefined,
  );

  function select(range = false) {
    if (selection && selectionKey !== undefined)
      selection.toggle(selectionKey, range);
  }

  function clickRow(e: MouseEvent) {
    // In select mode the row selects; Enter (onKey) is what still plays it.
    if (selectable) {
      e.preventDefault();
      select(e.shiftKey);
      return;
    }
    onplay();
  }

  const duration = $derived(
    song.duration && /^[\d:]+$/.test(String(song.duration))
      ? String(song.duration)
      : typeof song.duration === "number"
        ? formatClock(song.duration)
        : active && playback.duration > 0
          ? formatClock(playback.duration)
          : undefined,
  );

  const showLike = $derived(
    !compact && !hideLike && !api.isLocalId(song.video_id),
  );

  function onKey(e: KeyboardEvent) {
    if (e.target !== e.currentTarget) {
      if (e.key === " ") e.stopPropagation();
      return;
    }
    if (selection && selectable) {
      if ((e.ctrlKey || e.metaKey) && keyOf(e) === "a") {
        e.preventDefault();
        e.stopPropagation();
        selection.selectAll();
        return;
      }
      if (e.key === "Escape" || e.key === " ") {
        e.preventDefault();
        e.stopPropagation();
        if (!e.repeat) {
          if (e.key === "Escape") selection.exit();
          else select(e.shiftKey);
        }
        return;
      }
    }
    if (e.key === "Enter" || e.key === " ") {
      e.preventDefault();
      onplay();
    }
  }

  const inPlaylists = $derived(showLike ? savedPlaylists(song.video_id) : []);
</script>

<div
  role="button"
  tabindex="0"
  data-ctx
  use:attachWarmTrack={song.video_id}
  onclick={clickRow}
  onkeydown={onKey}
  data-selection-key={selectionKey}
  data-selected={selectable ? selected : undefined}
  aria-describedby={selectable ? selectionDescriptionId : undefined}
  aria-label={selectable
    ? t(guestAdd ? "selection.track_guest" : "selection.track", {
        title: song.title,
      })
    : guestAdd
      ? `Add ${song.title} to the session queue`
      : `Play ${song.title}`}
  class="group flex w-full cursor-pointer items-center gap-3 rounded-2xl p-2 {selected
    ? 'bg-primary/15'
    : active
      ? 'bg-primary/12'
      : 'bg-card/50 hover:bg-foreground/6'} {lazy && !compact
    ? '[content-visibility:auto] [contain-intrinsic-size:auto_3.5rem]'
    : ''}"
>
  {#if selectable}
    <span id={selectionDescriptionId} class="sr-only">
      {t(selected ? "selection.selected" : "selection.not_selected")}
    </span>
    <Checkbox
      checked={selected}
      aria-label={t("selection.select_track", { title: song.title })}
      class="cursor-pointer"
      onclick={(e) => {
        // The list owns checked state, including Shift ranges whose endpoint stays selected.
        e.preventDefault();
        e.stopPropagation();
        select(e.shiftKey);
      }}
      onkeydown={(e) => {
        if (e.key === " ") {
          e.preventDefault();
          e.stopPropagation();
          if (!e.repeat) select(e.shiftKey);
        }
        if (e.key === "Escape") {
          e.preventDefault();
          e.stopPropagation();
          selection!.exit();
        }
        if ((e.ctrlKey || e.metaKey) && keyOf(e) === "a") {
          e.preventDefault();
          e.stopPropagation();
          selection!.selectAll();
        }
      }}
    />
  {/if}
  <div class="flex min-w-0 items-center gap-3 {columns ? TITLE : showPlayCount ? 'flex-[4_1_0%]' : 'flex-1'}">
    <div class="flex min-w-0 shrink-0 items-center gap-3">
      {#if index !== undefined}
        <span
          class="relative w-5 shrink-0 text-center text-xs {active
            ? 'text-primary'
            : 'text-muted-foreground'}"
        >
          <span
            class={active
              ? "invisible"
              : selectable
                ? ""
                : "group-hover:invisible"}
          >
            {index + 1}
          </span>
          {#if active}
            <HugeiconsIcon
              icon={VolumeHighIcon}
              class="absolute inset-0 m-auto h-3.5 w-3.5 {selectable
                ? ''
                : 'group-hover:invisible'}"
            />
          {/if}
          <HugeiconsIcon
            icon={guestAdd ? PlayListAddIcon : PlayIcon}
            class="invisible absolute inset-0 m-auto h-3.5 w-3.5 {selectable
              ? ''
              : 'group-hover:visible'}"
          />
        </span>
      {/if}
      {#if !hideThumb}
        {#if song.thumbnail}
          <img
            src={thumb(song.thumbnail, 96)}
            alt=""
            class="h-10 w-10 shrink-0 rounded-xl object-cover shadow-xs"
            loading="lazy"
          />
        {:else}

          <div
            class="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-muted text-muted-foreground/20 ring-1 ring-border/20"
          >
            <LogoMark class="size-3/4" />
          </div>
        {/if}
      {/if}
    </div>
    <div class="min-w-0 flex-1">
      <div class="flex min-w-0 items-center gap-2">
        <span
          class="min-w-0 truncate text-sm font-medium {active
            ? 'text-primary'
            : ''}"
        >
          {song.title}
        </span>
        {#if song.queued_by}
          <span
            class="shrink-0 rounded-full bg-primary/10 px-1.5 py-0.5 text-[10px] font-medium text-primary"
          >
            {song.queued_by}
          </span>
        {/if}
      </div>
      <div
        class="flex min-w-0 items-center gap-1 text-xs text-muted-foreground"
      >
        {#if columns && song.explicit}
          <ExplicitIcon class="mr-0.5 h-3.5 w-3.5 shrink-0" />
        {/if}
        <ArtistLine runs={song.artist_runs} text={song.artists} />
        {#if compact && duration}
          <span class="shrink-0"
            >{song.artists.trim() ? "· " : ""}{duration}</span
          >
        {/if}
      </div>
    </div>
  </div>

  {#if song.play_count && showPlayCount && !compact && !columns}
    <div
      class="flex shrink-0 items-center justify-center text-xs text-muted-foreground w-28 text-center"
    >
      <span class="truncate"
        >{t("library.play_count", { count: song.play_count })}</span
      >
    </div>
  {/if}

  {#snippet avatars()}
    <div
      class="flex shrink-0 -space-x-1.5"
      title={t("library.added_by", { user: song.added_by ?? "" })}
    >
      {#each song.added_by_avatars ?? [] as src, i (i)}
        {#if i < 3}
          <img
            {src}
            alt=""
            class="h-5 w-5 shrink-0 rounded-full object-cover ring-2 ring-background"
            loading="lazy"
          />
        {/if}
      {/each}
    </div>
  {/snippet}

  {#if columns}
    {#each columns as c (c)}
      {#if c === "album"}
        <span class="truncate text-xs text-muted-foreground {CELL.album}">
          {#if song.album_id}
            <button
              class="block max-w-full cursor-pointer truncate text-left hover:text-foreground hover:underline"
              onclick={(e) => {
                e.stopPropagation();
                goto(`/album/${encodeURIComponent(song.album_id!)}`);
              }}
            >
              {song.album}
            </button>
          {:else}
            {song.album ?? ""}
          {/if}
        </span>
      {:else if c === "added"}
        <span
          class="truncate text-xs text-muted-foreground {CELL.added}"
          title={song.added_at
            ? addedTitle(song.added_at, tagOf(currentLocale.id))
            : undefined}
        >
          {song.added_at
            ? addedLabel(song.added_at, tagOf(currentLocale.id))
            : ""}
        </span>
      {:else if c === "by"}
        <span class={CELL.by}>
          {#if song.added_by_avatars?.length}{@render avatars()}{/if}
        </span>
      {:else if c === "plays"}
        <span
          class="truncate text-xs tabular-nums text-muted-foreground {CELL.plays}"
        >
          {song.play_count ?? ""}
        </span>
      {:else if c === "mine"}
        <span
          class="truncate text-xs tabular-nums text-muted-foreground {CELL.mine}"
        >
          {myPlays.counts[song.video_id] || ""}
        </span>
      {/if}
    {/each}
  {/if}

  <div
    class="flex shrink-0 items-center {compact ? 'gap-0.5' : 'gap-2'} {columns
      ? END
      : showPlayCount
        ? 'w-44 justify-end'
        : ''}"
  >

    {#if song.added_by_avatars?.length && !compact && !columns}
      {@render avatars()}
    {/if}

    {#snippet saved()}
      {#if showLike && anySaved()}
        <span class="flex h-7 w-7 shrink-0 items-center justify-center">
          {#if inPlaylists.length}
            <SavedInPlaylists playlists={inPlaylists} />
          {/if}
        </span>
      {/if}
    {/snippet}
    {#if !columns}{@render saved()}{/if}
    {#if !hideLike && !columns}
      <span class="flex h-3.5 w-3.5 shrink-0 items-center">
        {#if song.explicit}
          <ExplicitIcon class="h-3.5 w-3.5 text-muted-foreground" />
        {/if}
      </span>
    {/if}
    {#if showLike}
      <button
        class="cursor-pointer rounded-md p-1.5 text-muted-foreground hover:bg-accent/20 hover:text-foreground {!isLiked(
          song,
        )
          ? 'invisible group-focus-within:visible group-hover:visible'
          : ''}"
        aria-label={isLiked(song)
          ? t("player.remove_from_liked")
          : t("player.save_to_liked")}
        aria-pressed={isLiked(song)}
        onclick={(e) => {
          e.stopPropagation();
          toggleLike(song);
        }}
      >
        <HugeiconsIcon
          icon={FavouriteIcon}
          class="h-4 w-4 {isLiked(song) ? 'fill-current text-primary' : ''}"
        />
      </button>
    {/if}

    {#if columns}{@render saved()}{/if}
    {#if !compact && duration && (columns ? columns.includes("duration") : true)}
      <span
        class="min-w-[5ch] shrink-0 text-right text-xs tabular-nums text-muted-foreground"
        >{duration}</span
      >
    {/if}
    {#if compact}

      <button
        class="cursor-pointer rounded-md p-1.5 text-muted-foreground hover:bg-accent/20 hover:text-foreground"
        aria-label={isLiked(song)
          ? t("player.remove_from_liked")
          : t("player.save_to_liked")}
        aria-pressed={isLiked(song)}
        onclick={(e) => {
          e.stopPropagation();
          toggleLike(song);
        }}
      >
        <HugeiconsIcon
          icon={FavouriteIcon}
          class="h-4 w-4 {isLiked(song) ? 'fill-current text-primary' : ''}"
        />
      </button>
    {/if}
    <TrackMenu
      {song}
      onAdd={rowAdd}
      {onRemove}
      {removeLabel}
      {playlistId}
      {queueIndex}
      {inLibraryList}
      triggerClass="cursor-pointer rounded-md p-1.5 text-muted-foreground hover:bg-accent/20 hover:text-foreground {compact
        ? ''
        : 'invisible group-focus-within:visible group-hover:visible'}"
    />
    {@render trailing?.()}
  </div>
</div>
