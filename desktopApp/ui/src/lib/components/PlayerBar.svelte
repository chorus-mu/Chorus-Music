<script lang="ts">
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import { ms, DURATION } from "$lib/motion";
  import {
    PreviousIcon,
    NextIcon,
    PlayIcon,
    PauseIcon,
    ShuffleIcon,
    RepeatIcon,
    RepeatOne01Icon,
    Queue01Icon,
    Mic01Icon,
    VolumeHighIcon,
    VolumeMute02Icon,
    FavouriteIcon,
    Add01Icon,
    InfinityIcon,
    ArrowUp01Icon,
    ArrowDown01Icon,
    PreferenceVerticalIcon,
    GoBackward15SecIcon,
    GoForward15SecIcon,
    FullScreenIcon,
  } from "@hugeicons/core-free-icons";
  import LogoMark from "./LogoMark.svelte";
  import CookiePlayButton from "./CookiePlayButton.svelte";
  import PlayerSeekbar from "./PlayerSeekbar.svelte";
  import { fade } from "svelte/transition";
  import { goto } from "$app/navigation";
  import { Button } from "$lib/components/ui/button";
  import * as api from "$lib/api";
  import { formatClock } from "$lib/timecode";
  import {
    np,
    playback,
    prefs,
    commitVolume,
    cycleRepeat,
    dragVolume,
    openAddToPlaylist,
    SKIP_SECS,
    skipBy,
    toggleMute,
    toggleNowPlayingLike,
    ui,
    wheelVolume,
  } from "$lib/player.svelte";
  import { thumb } from "$lib/thumb";
  import { appearance } from "$lib/theme.svelte";
  import ArtistLine from "./ArtistLine.svelte";
  import Marquee from "./Marquee.svelte";
  import SpeedPicker from "./SpeedPicker.svelte";
  import TrackMenu from "./TrackMenu.svelte";
  import DevicePicker from "./DevicePicker.svelte";
  import ListenTogetherDialog from "./ListenTogetherDialog.svelte";
  import { link } from "$lib/link.svelte";
  import { lt } from "$lib/lt.svelte";
  import { currentLocale, t } from "$lib/i18n.svelte";
  import LiveBadge from "./LiveBadge.svelte";

  let {
    onToggleQueue,
    queueOpen,
    onToggleLyrics,
    lyricsOpen,
  }: {
    onToggleQueue: () => void;
    queueOpen: boolean;
    onToggleLyrics: () => void;
    lyricsOpen: boolean;
  } = $props();

  // Pop the heart once when the user favourites (not when un-favouriting). Reset on animation end
  // so the next like can replay it.
  let justLiked = $state(false);
  let ltOpen = $state(false);

  function toggleLike() {
    if (!playback.liked) justLiked = true;
    toggleNowPlayingLike();
  }

  const shuffleOn = $derived(playback.queue.shuffle ?? false);
  // Lit like shuffle while any effect is on: a speed set last week and forgotten is the case to
  // catch, since the song then just sounds wrong.
  const effectsOn = $derived(
    playback.speed !== 1 || playback.semitones !== 0 || playback.reverb.enabled,
  );
  const repeat = $derived(playback.queue.repeat ?? "off");
  // A podcast episode trades shuffle for speed and gets the 15-second skips either side of play.
  const episode = $derived(!!playback.now?.isEpisode);

  // The current track was appended by autoplay → show the subtle ∞ badge next to the title.
  // Matched against the now-playing videoId so a transient queue/now-playing mismatch (mid
  // gapless advance) can't flash the badge on the wrong song.
  const autoplayTrack = $derived.by(() => {
    if (!(playback.queue.autoplay ?? prefs.autoplay)) return false;
    const cur = playback.queue.items[playback.queue.currentIndex];
    return !!cur?.autoplay && cur.video_id === playback.now?.videoId;
  });

  // The ⋮ menu needs the full SongItem — NowPlaying carries no album_id. Take it from the queue
  // row, matched on videoId so a mid-advance mismatch can't point the menu at the wrong song.
  const currentSong = $derived.by(() => {
    const cur = playback.queue.items[playback.queue.currentIndex];
    return cur?.video_id === playback.now?.videoId ? cur : null;
  });

  // The title links to the song's album (there is no per-song page). Local files carry no
  // album_id, so their title stays plain text.
  const albumId = $derived(
    currentSong && !api.isLocalId(currentSong.video_id)
      ? currentSong.album_id
      : undefined,
  );

  // Seek: while dragging, hold a local value so incoming mpv position ticks can't yank the thumb
  // back under the pointer; only invoke the (expensive) seek on release.
  let seekDrag = $state<number | null>(null);
  // Display playback seconds at the selected tempo; mpv seeks still take track seconds.
  const shownPosition = $derived(
    (seekDrag ?? playback.position) / playback.speed,
  );
  const shownDuration = $derived(playback.duration / playback.speed);
  const seekPct = $derived(
    shownDuration > 0
      ? Math.min(1, Math.max(0, shownPosition / shownDuration))
      : 0,
  );

  function onSeekInput(e: Event) {
    seekDrag = Number((e.target as HTMLInputElement).value) * playback.speed;
  }
  function onSeekCommit(e: Event) {
    const v = Number((e.target as HTMLInputElement).value) * playback.speed;
    playback.position = v;
    seekDrag = null;
    api.seek(v);
  }

  const onVolume = (e: Event) =>
    dragVolume(Number((e.target as HTMLInputElement).value));
  const onVolumeCommit = (e: Event) =>
    commitVolume(Number((e.target as HTMLInputElement).value));
  // "60 %": the number in the locale's digits, then a space the line can't break at (#609).
  const volumePct = $derived(
    `${new Intl.NumberFormat(currentLocale.id).format(Math.round(playback.volume))}\u00a0%`,
  );

  const isControl = (t: EventTarget | null) =>
    !!(t as HTMLElement | null)?.closest?.('button, a, input, [role="button"]');

  // Dragging a slider past its end and releasing outside it retargets the click at the bar (the
  // click lands on the common ancestor of press and release), which used to toggle the view.
  // So judge by where the press started, not where the release happened.
  let pressedControl = false;

  // Anywhere on the bar that isn't a control opens (or closes) the now-playing view: the bar is
  // what's left of it once it's minimised, so it's the way back in. Deliberately no pointer
  // cursor, because this is the whole bar, not a button, and every real button keeps its own click.
  // Settings can switch it off for whoever keeps tripping it on a missed control.
  function onBarClick(e: MouseEvent) {
    if (
      !appearance.emptyClickTogglesPlayer ||
      pressedControl ||
      isControl(e.target)
    )
      return;
    np.open = !np.open;
  }
</script>

<!-- The chevron button below is the keyboard equivalent of clicking the bar, so the bar itself
     stays a plain region rather than becoming a focusable control wrapping every other control. -->
<!-- svelte-ignore a11y_click_events_have_key_events, a11y_no_static_element_interactions, a11y_no_noninteractive_element_interactions -->
<footer
  data-player-bar
  data-playing={playback.paused ? "false" : "true"}
  onpointerdown={(e) => (pressedControl = isControl(e.target))}
  onclick={onBarClick}
  class="flex items-center gap-2 bg-card px-2 py-1.5 sm:gap-3 sm:px-3.5 sm:py-2"
>
  <!-- Now playing. data-ctx: right-clicking the cover or the title opens the ⋮ menu for the track
	     that's playing (not the buttons beside them — those keep their own meaning). -->
  <div class="flex min-w-0 flex-1 items-center gap-3" data-ctx>
    {#key playback.now?.videoId}
      {#if playback.now?.thumbnail}
        <img
          data-player-art
          src={thumb(playback.now.thumbnail, 120)}
          alt=""
          style="max-width:none"
          class="h-10 w-10 shrink-0 rounded-lg object-cover"
          class:invisible={ui.coverAway}
          in:fade={{ duration: ms(DURATION.normal) }}
        />
      {:else}
        <div
          data-player-art
          class="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-muted text-muted-foreground/20"
          class:invisible={ui.coverAway}
        >
          <LogoMark class="size-3/4" />
        </div>
      {/if}
    {/key}
    <div class="min-w-0">
      <div class="flex items-center gap-1.5">
        {#snippet title()}
          <Marquee
            text={playback.now?.title ?? t("player.not_playing")}
            class="text-sm font-medium"
          />
        {/snippet}
        <!-- The button wraps the whole marquee rather than the text inside it: mid-scroll the
				     visible half of the line is the inert trailing copy, so a button around the text
				     itself is only clickable while the original copy is on screen. The underline goes
				     on the spans, not the button: text-decoration doesn't reach the trailing copy,
				     which is absolutely positioned. -->
        {#if albumId}
          <button
            class="min-w-0 cursor-pointer text-left hover:[&_span]:underline"
            onclick={() => goto(`/album/${encodeURIComponent(albumId)}`)}
          >
            {@render title()}
          </button>
        {:else}
          {@render title()}
        {/if}
        {#if autoplayTrack}
          <span
            class="shrink-0 text-muted-foreground"
            title={t("player.autoplay_notice")}
            transition:fade={{ duration: ms(DURATION.normal) }}
          >
            <HugeiconsIcon icon={InfinityIcon} class="h-3.5 w-3.5" />
          </span>
        {/if}
      </div>
      <div class="flex min-w-0 items-center gap-1.5">
        <ArtistLine
          runs={playback.now?.artistRuns}
          text={playback.now?.artists ?? ""}
          marquee
          class="block min-w-0 flex-1 text-xs text-muted-foreground"
        />
        {#if appearance.showCodecOnPlayer && playback.now?.codec}
          <span
            class="shrink-0 rounded border border-transparent bg-foreground/6 px-1 py-px font-mono text-[9px] font-semibold uppercase tracking-wide text-muted-foreground"
          >
            {playback.now.codec}
          </span>
        {/if}
      </div>
    </div>
    {#if playback.now}
      <div class="flex items-center">
        <!-- A local file has no service identity (see api.isLocalId): nothing to like. It can
				     still go in a playlist on this machine, so + stays. Below lg both drop and the ⋮
				     menu carries them instead: on a narrow window three buttons here leave the title
				     almost no room. lg, not md: the window's minWidth is 900 (tauri.conf.json), so md
				     never fires. -->
        {#if !api.isLocalId(playback.now.videoId)}
          <Button
            variant="ghost"
            size="icon-sm"
            class="hidden lg:inline-flex"
            onclick={toggleLike}
            aria-label={t("common.like")}
          >
            <span
              class="inline-flex"
              class:animate-heart-pop={justLiked}
              onanimationend={() => (justLiked = false)}
            >
              <HugeiconsIcon
                icon={FavouriteIcon}
                class="h-4 w-4 {playback.liked
                  ? 'fill-current text-primary'
                  : 'text-muted-foreground'}"
              />
            </span>
          </Button>
        {/if}
        <Button
          variant="ghost"
          size="icon-sm"
          class="hidden lg:inline-flex"
          onclick={() => {
            // The queue's row when it is there: it carries the album and the artist links
            // that a playlist on this machine keeps, and the now-playing event does not.
            const now = playback.now!;
            openAddToPlaylist(
              currentSong ?? {
                video_id: now.videoId,
                title: now.title,
                artists: now.artists,
                artist_id: now.artistId,
                thumbnail: now.thumbnail,
                duration: now.duration,
              },
            );
          }}
          aria-label={t("player.save_to_playlist")}
        >
          <HugeiconsIcon
            icon={Add01Icon}
            class="h-4 w-4 text-muted-foreground"
          />
        </Button>
        {#if currentSong}
          <TrackMenu
            song={currentSong}
            linksOnly
            playlistId={playback.queue.sourceId}
            queueIndex={playback.queue.currentIndex}
            onAdd={() => openAddToPlaylist(currentSong!)}
            triggerClass="inline-flex size-8 cursor-pointer items-center justify-center rounded-md text-muted-foreground transition hover:bg-muted hover:text-foreground"
          />
        {/if}
      </div>
    {/if}
  </div>

  <!-- Transport -->
  <div class="flex flex-[1.5] flex-col items-center gap-1">
    <div class="flex items-center gap-1">
      {#if episode}
        <SpeedPicker
          class="inline-flex h-8 min-w-8 items-center justify-center rounded-4xl px-0.5 text-xs hover:bg-muted dark:hover:bg-muted/50 aria-expanded:bg-muted"
        />
      {:else}
        <Button
          variant="ghost"
          size="icon-sm"
          onclick={() => {
            playback.queue.shuffle = !shuffleOn;
            api.toggleShuffle().catch(() => {});
          }}
          aria-label={t("player.shuffle")}
          aria-pressed={shuffleOn}
        >
          <HugeiconsIcon
            icon={ShuffleIcon}
            class="h-4 w-4 {shuffleOn
              ? 'text-primary'
              : 'text-muted-foreground'}"
          />
        </Button>
      {/if}
      <button
        type="button"
        onclick={() => api.prevTrack()}
        aria-label={t("player.previous")}
        class="inline-flex size-8 shrink-0 cursor-pointer items-center justify-center !rounded-full text-foreground/90 hover:bg-foreground/10 hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
        style="border-radius: 9999px !important;"
      >
        <HugeiconsIcon icon={PreviousIcon} class="size-[20px] shrink-0" />
      </button>
      {#if episode}
        <button
          type="button"
          onclick={() => skipBy(-SKIP_SECS)}
          aria-label={t("player.skip_back", { seconds: SKIP_SECS })}
          class="inline-flex size-9 shrink-0 cursor-pointer items-center justify-center !rounded-full text-foreground/90 hover:bg-foreground/10 hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          style="border-radius: 9999px !important;"
        >
          <HugeiconsIcon
            icon={GoBackward15SecIcon}
            class="size-[22px] shrink-0"
          />
        </button>
      {/if}
      <CookiePlayButton
        size="sm"
        playing={!playback.paused}
        onclick={() => {
          playback.paused = !playback.paused;
          api.togglePause().catch(() => {});
        }}
        label={playback.paused ? t("player.play") : t("player.pause")}
        class="mx-1 shadow-md hover:brightness-105"
      />
      {#if episode}
        <button
          type="button"
          onclick={() => skipBy(SKIP_SECS)}
          aria-label={t("player.skip_forward", { seconds: SKIP_SECS })}
          class="inline-flex size-9 shrink-0 cursor-pointer items-center justify-center !rounded-full text-foreground/90 hover:bg-foreground/10 hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          style="border-radius: 9999px !important;"
        >
          <HugeiconsIcon
            icon={GoForward15SecIcon}
            class="size-[22px] shrink-0"
          />
        </button>
      {/if}
      <button
        type="button"
        onclick={() => api.nextTrack()}
        aria-label={t("player.next")}
        class="inline-flex size-8 shrink-0 cursor-pointer items-center justify-center !rounded-full text-foreground/90 hover:bg-foreground/10 hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
        style="border-radius: 9999px !important;"
      >
        <HugeiconsIcon icon={NextIcon} class="size-[20px] shrink-0" />
      </button>
      <Button
        variant="ghost"
        size="icon-sm"
        onclick={cycleRepeat}
        aria-label={t("player.repeat_state", {
          state:
            repeat === "off"
              ? t("player.repeat_off")
              : repeat === "one"
                ? t("player.repeat_one")
                : t("player.repeat_all"),
        })}
        aria-pressed={repeat !== "off"}
      >
        <!-- icon swap via altIcon/showAlt — `icon` is frozen at mount (see play/pause above) -->
        <HugeiconsIcon
          icon={RepeatIcon}
          altIcon={RepeatOne01Icon}
          showAlt={repeat === "one"}
          class="h-4 w-4 {repeat !== 'off'
            ? 'text-primary'
            : 'text-muted-foreground'}"
        />
      </Button>
    </div>
    {#if playback.now?.live}
      <!-- Same height as the seek row below, so the transport doesn't move when a broadcast
			     starts or ends. -->
      <div class="flex h-4 w-full max-w-md items-center justify-center">
        <LiveBadge />
      </div>
    {:else}
      <div
        class="flex w-full max-w-md items-center gap-2 text-xs text-muted-foreground"
      >
        <!-- Fixed slots, or the seek bar twitches as the position ticks: DM Sans has no tabular
				     figures, so `tabular-nums` does nothing there (#463). -->
        <span class="min-w-[5ch] text-right tabular-nums"
          >{formatClock(shownPosition)}</span
        >
        <div class="relative flex flex-1 items-center">
          <PlayerSeekbar
            value={shownPosition}
            max={shownDuration || 0}
            oninput={(val) => {
              const target = val * playback.speed;
              seekDrag = target;
              if (playback.now?.live) playback.position = target;
            }}
            onchange={(val) => {
              const v = val * playback.speed;
              playback.position = v;
              seekDrag = null;
              api.seek(v);
            }}
            ariaLabel={t("player.seek")}
          />
        </div>
        <span class="min-w-[5ch] tabular-nums">{formatClock(shownDuration)}</span>
      </div>
    {/if}
  </div>

  <!-- Volume + queue -->
  <div class="flex flex-1 items-center justify-end gap-2">
    <!-- Volume is the first control to drop on a narrow window (OS volume still works). It is
		     this desktop's, so it goes while the bar controls a linked device. -->
    <div
      class="group/vol relative hidden items-center gap-1 {link.remote
        ? ''
        : 'md:flex'}"
    >
      <Button
        variant="ghost"
        size="icon-sm"
        class="text-muted-foreground"
        onclick={toggleMute}
        aria-label={playback.volume === 0
          ? t("player.unmute")
          : t("player.mute")}
      >
        <!-- icon swap via altIcon/showAlt — `icon` is frozen at mount (see play/pause above) -->
        <HugeiconsIcon
          icon={VolumeHighIcon}
          altIcon={VolumeMute02Icon}
          showAlt={playback.volume === 0}
          class="h-4 w-4"
        />
      </Button>
      <input
        type="range"
        class="range w-24"
        style="--pct:{playback.volume}%"
        min="0"
        max="100"
        value={playback.volume}
        oninput={onVolume}
        onchange={onVolumeCommit}
        onwheel={wheelVolume}
        aria-label={t("player.volume")}
        aria-valuetext={volumePct}
      />
      <!-- The level as a number while the slider is in use (#609), hidden the rest of the time so
			     the bar stays quiet. Out of the flow, left of the speaker where the bar is empty: a
			     reserved width left a gap before the buttons, and one that opens on hover would slide
			     the slider out from under the pointer. -->
      <span
        class="pointer-events-none absolute end-full me-1 whitespace-nowrap text-xs text-muted-foreground tabular-nums opacity-0 transition-opacity duration-150 group-hover/vol:opacity-100 group-focus-within/vol:opacity-100"
        aria-hidden="true">{volumePct}</span
      >
    </div>
    <!-- One cluster, so they sit tighter to each other than to the volume slider. -->
    <div class="flex items-center gap-0.5">
      <Button
        variant={lt.role !== "none" ? "secondary" : "ghost"}
        size="icon-sm"
        onclick={() => (ltOpen = true)}
        aria-label="Listen Together"
        title="Listen Together"
      >
        <span class="text-xs font-bold {lt.role !== 'none' ? 'text-primary' : 'text-muted-foreground'}">LT</span>
      </Button>
      <DevicePicker />
      <!-- Speed, pitch and reverb are this desktop's player's; hidden while it controls a linked device. -->
      {#if !link.remote}
        <Button
          variant={ui.tempoPitchOpen ? "secondary" : "ghost"}
          size="icon-sm"
          onclick={() => (ui.tempoPitchOpen = !ui.tempoPitchOpen)}
          aria-label={t("dialogs.tempo_pitch.title")}
          aria-expanded={ui.tempoPitchOpen}
        >
          <HugeiconsIcon
            icon={PreferenceVerticalIcon}
            class="h-5 w-5 {effectsOn ? 'text-primary' : ''}"
          />
        </Button>
      {/if}
      <Button
        variant={lyricsOpen ? "secondary" : "ghost"}
        size="icon-sm"
        class="relative"
        onclick={onToggleLyrics}
        aria-label={t("player.lyrics")}
        title={playback.karaoke ? t("karaoke.lyrics_hint") : undefined}
      >
        <HugeiconsIcon icon={Mic01Icon} class="h-5 w-5" />
        <!-- Karaoke's switch is in the lyrics footer; the dot says it's on, and where. -->
        {#if playback.karaoke}
          <span
            class="absolute right-1 top-1 size-1.5 rounded-full bg-primary"
            aria-hidden="true"
          ></span>
        {/if}
      </Button>
      <Button
        variant={queueOpen ? "secondary" : "ghost"}
        size="icon-sm"
        onclick={onToggleQueue}
        aria-label={t("player.queue")}
      >
        <HugeiconsIcon icon={Queue01Icon} class="h-5 w-5" />
      </Button>
      <!-- The keyboard (and discoverable) way in and out of the now-playing view; clicking the
			     bar's empty space does the same thing. -->
      <Button
        variant="ghost"
        size="icon-sm"
        onclick={() => (np.open = !np.open)}
        aria-label={np.open
          ? t("player.minimize_player")
          : t("player.open_player")}
        aria-expanded={np.open}
      >
        <!-- icon swap via altIcon/showAlt — `icon` is frozen at mount (see play/pause above) -->
        <HugeiconsIcon
          icon={ArrowUp01Icon}
          altIcon={ArrowDown01Icon}
          showAlt={np.open}
          class="h-5 w-5"
        />
      </Button>
      <Button
        variant="ghost"
        size="icon-sm"
        onclick={() => {
          ui.coverAway = true;
          ui.fullScreenOpen = true;
        }}
        disabled={!playback.now}
        title={t("player.full_screen")}
        aria-label={t("player.full_screen")}
      >
        <HugeiconsIcon icon={FullScreenIcon} class="h-4 w-4" />
      </Button>
    </div>
  </div>
</footer>

<ListenTogetherDialog bind:open={ltOpen} />
