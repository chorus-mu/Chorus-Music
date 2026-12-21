<script lang="ts">
  import { fade, fly, scale } from "svelte/transition";
  import { cubicIn, cubicOut } from "svelte/easing";
  import { beforeNavigate, goto } from "$app/navigation";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    ArrowDown01Icon,
    FavouriteIcon,
    Maximize01Icon,
    Minimize01Icon,
    FullScreenIcon,
    Mic01Icon,
    PlayIcon,
    PauseIcon,
    Queue01Icon,
    Video01Icon,
    VideoOffIcon,
    VolumeHighIcon,
    VolumeMute02Icon,
  } from "@hugeicons/core-free-icons";
  import LogoMark from "./LogoMark.svelte";
  import CoverArt from "./CoverArt.svelte";
  import * as Tabs from "$lib/components/ui/tabs";
  import * as api from "$lib/api";
  import {
    np,
    openAddToPlaylist,
    playback,
    prefs,
    toggleNowPlayingLike,
    ui,
    wheelVolume,
  } from "$lib/player.svelte";
  import {
    canSwitch,
    claimVideo,
    parkVideo,
    pickVersion,
    setHole,
    showVideo,
    video,
    videoSide,
  } from "$lib/video.svelte";
  import { artRoom } from "$lib/artroom.svelte";
  import { typing } from "$lib/shortcuts";
  import { appearance } from "$lib/theme.svelte";
  import { t } from "$lib/i18n.svelte";
  import { isMissingThumb, thumb } from "$lib/thumb";
  import ArtistLine from "./ArtistLine.svelte";
  import QueueList from "./QueueList.svelte";
  import SyncedLyricsView from "./SyncedLyricsView.svelte";
  import TrackMenu from "./TrackMenu.svelte";
  import VideoAmbient from "./VideoAmbient.svelte";
  import CoverLyric from "./CoverLyric.svelte";

  let {
    queueOpen,
    lyricsOpen,
    onLyrics,
  }: { queueOpen: boolean; lyricsOpen: boolean; onLyrics: () => void } =
    $props();
  // The now-playing view integrates queue and lyrics directly as tabs within its stage.
  const tabbed = $derived(true);
  // The two layouts (Settings > Appearance > Classic player layout). One component, so both
  // share every behaviour below: the video hole, the backdrop click, the wheel volume, Esc. Only
  // the markup differs. The new one is the default, the original is opt-in.
  const stage = $derived(!appearance.classicPlayer);
  // ponytail: mirrors QueuePanel / LyricsPanel's w-80, keep in sync if those change.
  const panels = $derived(Number(queueOpen) + Number(lyricsOpen));
  const inset = $derived(["", "lg:right-80", "lg:right-[40rem]"][panels]);


  beforeNavigate(() => (np.open = false));

  const keeps = (t: EventTarget | null) =>
    !!(t as Element | null)?.closest?.("[data-np-keep]");
  let pressedKeep = false;
  let releasedKeep = false;
  function onBackdropClick(e: MouseEvent) {
    if (
      !appearance.emptyClickTogglesPlayer ||
      pressedKeep ||
      releasedKeep ||
      keeps(e.target)
    )
      return;
    np.open = false;
  }

  // Enlarged lyrics take the whole view, the picture and the tab strip included. A class swap
  // rather than unmounting the tabs: LyricsView must survive it or it refetches and loses its
  // scroll position.
  let big = $state(false);
  /** The picture's box, for the ambient light to glow around. */
  let picBox = $state<HTMLElement | null>(null);
  $effect(() => {
    if (np.tab !== "lyrics") big = false; // nothing to enlarge on the queue tab
  });
  // The lyric line under the cover opens the lyrics page: tabbed, the enlarged lyrics tab (Esc
  // steps back to the cover); otherwise the lyrics panel, like the player bar's button.
  function openLyrics() {
    if (!tabbed) return onLyrics();
    np.tab = "lyrics";
    big = true;
  }

  // Esc steps back one level: out of the enlarged lyrics, then out of the view. A dialog or menu
  // over this one already took the key (bits-ui preventDefaults it), and full screen mode, which
  // covers this view, has its own Esc.
  function onKey(e: KeyboardEvent) {
    if (
      e.key !== "Escape" ||
      e.defaultPrevented ||
      ui.fullScreenOpen ||
      typing(e.target)
    )
      return;
    e.preventDefault();
    if (big) big = false;
    else np.open = false;
  }

  // Google's CDN doesn't serve every rewritten size for every image (see MediaCard), and at this
  // size a broken-image glyph *is* the page. So step down until one loads: crisp, then the size
  // proven everywhere else in the app, then the 120 the player bar is already showing for this
  // very track, and only then a music note.
  let attempt = $state(0);
  let bgFailed = $state(false);
  $effect(() => {
    playback.now?.thumbnail; // re-arm on every track change
    attempt = 0;
    bgFailed = false;
  });
  const srcs = $derived(
    [720, 400, 120].map((px) => thumb(playback.now?.thumbnail, px)),
  );
  const src = $derived(srcs[attempt]);
  const imgFailed = () => attempt++;


  const room = artRoom(() => stage);

  const ART_SIDE = "min(100cqw, 100cqh - 9rem, 32rem)";
  const VIDEO_SIDE = "min(100cqw, (100cqh - 9rem) * 16 / 9, 56rem)";

  let flash: "play" | "pause" | null = $state(null);
  let flashTimer: ReturnType<typeof setTimeout>;
  function toggle() {
    flash = playback.paused ? "play" : "pause";
    clearTimeout(flashTimer);
    flashTimer = setTimeout(() => (flash = null), 220);
    api.togglePause();
  }

  let volFlash = $state(false);
  let volTimer: ReturnType<typeof setTimeout>;
  function onWheel(e: WheelEvent) {
    wheelVolume(e);
    volFlash = true;
    clearTimeout(volTimer);
    volTimer = setTimeout(() => (volFlash = false), 1000);
  }

  const currentSong = $derived.by(() => {
    const cur = playback.queue.items[playback.queue.currentIndex];
    return cur?.video_id === playback.now?.videoId ? cur : null;
  });
  const local = $derived(!!playback.now && api.isLocalId(playback.now.videoId));
  const albumId = $derived(!local ? currentSong?.album_id : undefined);

  // Pop the heart once on a like (not an unlike); the animation's end re-arms it.
  let justLiked = $state(false);
  function toggleLike() {
    if (!playback.liked) justLiked = true;
    toggleNowPlayingLike();
  }

  let settled = $state(false);
  let view: HTMLElement;
  $effect(() => {
    // Mounted without a fly (the intro only plays when the view itself opens), so no introend
    // is coming. By the first frame Svelte has started the fly if there is one.
    const frame = requestAnimationFrame(() => {
      if (!view.getAnimations().length) settled = true;
    });
    return () => cancelAnimationFrame(frame);
  });

  /** Report the hole's box whenever it moves, and none while the window is hidden (the tray, the
   *  mini player): mpv then stops decoding the picture, and picks it up in step on the way back. */
  function holeFor(el: HTMLElement) {
    // Full screen mode paints over the whole window, so nobody would see the picture.
    if (!settled || ui.fullScreenOpen) return;
    const measure = () => {
      if (document.hidden) return setHole(null);
      const r = el.getBoundingClientRect();
      setHole({ x: r.left, y: r.top, w: r.width, h: r.height });
    };
    // The box, the window, and this view: every layout change that moves the box also resizes
    // one of them. The view is the one that only moves it: collapsing the sidebar widens the view
    // and slides the box over at the same size, which left the picture where the box had been.
    const ro = new ResizeObserver(measure);
    ro.observe(el);
    ro.observe(document.documentElement);
    const view = el.closest("[data-np-view]");
    if (view) ro.observe(view);
    // The picture and what sits under it: the lyric line opening or closing under a video
    // changes this group's height, and the group, centred, moves the box without resizing it.
    const group = el.closest("[data-np-keep]");
    if (group) ro.observe(group);
    document.addEventListener("visibilitychange", measure);
    return () => {
      ro.disconnect();
      document.removeEventListener("visibilitychange", measure);
      setHole(null);
    };
  }
</script>

<svelte:window onkeydown={onKey} />

{#snippet mode(on: boolean, label: string)}
  <button
    type="button"
    onclick={() => pickVersion(on)}
    aria-pressed={videoSide() === on}
    class="cursor-pointer rounded-full px-4 py-1 text-sm font-medium transition-colors {videoSide() ===
    on
      ? 'bg-background text-foreground shadow-sm'
      : 'text-muted-foreground hover:text-foreground'}"
  >
    {label}
  </button>
{/snippet}

<!-- Both layouts: the volume level while the wheel is live, middle left of the picture, on a plate:
     it sits over whatever the picture is, so it needs its own background to stay readable. Theme
     tokens, same primary-on-muted as the volume slider in the player bar. -->
{#snippet volPlate()}
  <div
    transition:fade={{ duration: 120 }}
    class="pointer-events-none absolute left-3 top-1/2 z-10 flex -translate-y-1/2 flex-col items-center gap-2 rounded-full border bg-popover/90 px-2 py-3 text-popover-foreground"
  >
    <HugeiconsIcon
      icon={VolumeHighIcon}
      altIcon={VolumeMute02Icon}
      showAlt={playback.volume === 0}
      class="h-4 w-4"
    />
    <div class="relative h-24 w-1 overflow-hidden rounded-full bg-muted">
      <div
        class="absolute inset-x-0 bottom-0 rounded-full bg-primary"
        style="height:{playback.volume}%"
      ></div>
    </div>
    <!-- Three digits wide at every level, or the plate grows a few px at 100 (#336). -->
    <span class="w-[3ch] text-center text-[10px] tabular-nums"
      >{playback.volume}</span
    >
  </div>
{/snippet}

<!-- Both layouts: the play/pause button over the picture, and the picture in it. -->
{#snippet picture()}
  <button
    type="button"
    onclick={toggle}
    aria-label={t("a11y.play_pause")}
    class="block w-full cursor-pointer"
    data-ctx-button
  >
    {#if flash}
      <!-- No backdrop-blur: re-blurring the plate on every frame of the scale is what made this
			     stutter on WebKitGTK. Transform and opacity only. -->
      <div
        in:scale={{ start: 0.7, duration: 150, easing: cubicOut }}
        out:scale={{ start: 1.3, duration: 320, easing: cubicOut }}
        class="pointer-events-none absolute inset-0 z-10 flex items-center justify-center"
      >
        <div class="rounded-full bg-black/55 p-3.5 text-white">
          <!-- icon is frozen at mount, so swap via showAlt, not a ternary. -->
          <HugeiconsIcon
            icon={PauseIcon}
            altIcon={PlayIcon}
            showAlt={flash === "play"}
            class="h-7 w-7"
          />
        </div>
      </div>
    {/if}
    <!-- The picture is not built here. VideoSurface owns it so it survives this view being
		     closed, and this is where it gets moved to while the view is open. `display: contents`
		     so the wrapper generates no box of its own and the video's `w-full` still resolves
		     against the button. -->
    {#if prefs.nativeVideo}
      <!-- Transparent once the picture is up (+layout paints everything around it); keeps
			     artwork visible underneath until mpv's hole is live so there is zero black flash. -->
      {#if showVideo()}
        <div
          class="relative aspect-video w-full overflow-hidden rounded-2xl"
        >
          {#if !video.hole}
            <div class="absolute inset-0 transition-opacity duration-200">
              {@render cover()}
            </div>
          {/if}
          <div
            class="relative h-full w-full"
            {@attach holeFor}
          ></div>
        </div>
      {/if}
    {:else}
      <!-- Not while full screen mode is up: it borrows the picture, and this takes it back when
			     full screen closes (the attachment re-runs on the flag). -->
      <div
        class="contents"
        {@attach (box: HTMLElement) => {
          if (ui.fullScreenOpen) return;
          claimVideo(box);
          return () => parkVideo(box);
        }}
      ></div>
    {/if}
    <!-- The artwork, when the video above isn't the picture. In the new layout a new track's cover
		     settles in from a little smaller: the one motion there, and it says the song changed. -->
    {#if !showVideo()}
      {#if stage}
        {#key playback.now?.videoId}
          <div
            in:scale={{ start: 0.96, duration: 360, easing: cubicOut }}
            class="relative"
          >
            {@render cover()}
            <!-- A hairline round the edge, so a cover that is mostly the background's colour
						     still has one. A ring, not a shadow: the glow behind it is the depth. -->
            <div
              class="pointer-events-none absolute inset-0 rounded-2xl ring-1 ring-inset ring-foreground/10"
            ></div>
          </div>
        {/key}
      {:else}
        {@render cover()}
      {/if}
    {/if}
  </button>
{/snippet}

{#snippet cover()}
  <CoverArt
    src={src && attempt < srcs.length ? src : undefined}
    imgClass={stage ? "" : "shadow-2xl"}
  />
{/snippet}

<!-- Both layouts: queue and lyrics as tabs. The new layout makes the column a full-height side of
     the view, a tint of the background rather than a card, so it reads as part of the room and the
     room's colour still comes through. No backdrop-filter: it would re-run on every lyrics frame.
     `relative z-0` there gives the scroller inside its own stacking context: without one, the
     cover's scale-in next door blanks its scrollbar on WebKitGTK while it runs
     (docs/UI-PERFORMANCE.md). -->
{#snippet tabs()}
  <div
    class="flex min-h-0 flex-col transition-[padding,margin] duration-200 ease-out {big
      ? `flex-1 py-1 px-6`
      : `w-full md:w-[24rem] lg:w-[28rem] xl:w-[32rem] shrink-0 px-3 pt-0 pb-0 ${stage ? 'overflow-hidden' : ''}`} {stage
      ? 'relative z-0'
      : ''}"
    data-np-keep
  >
    <Tabs.Root
      value={np.tab}
      onValueChange={(v) => (np.tab = v as typeof np.tab)}
      class="min-h-0 flex-1 flex flex-col {stage ? 'gap-0' : ''}"
    >
      <div
        class="flex h-10 shrink-0 items-center gap-2 mb-1 px-1 {big
          ? 'justify-end'
          : 'justify-start'}"
      >
        <!-- Same two glyphs the player bar uses for the queue and lyrics buttons. -->
        <Tabs.List
          variant="default"
          class="{big
            ? 'hidden'
            : 'flex'} h-9 bg-sidebar/85 border border-sidebar-border p-1 backdrop-blur-md shadow-xs gap-1"
          style="border-radius: calc(var(--radius) * 1.6);"
        >
          <Tabs.Trigger
            value="lyrics"
            class="h-full flex-none gap-2 px-3.5 text-xs font-semibold transition-[color] duration-200"
            style="border-radius: calc(var(--radius) * 1.2);"
          >
            <HugeiconsIcon icon={Mic01Icon} class="h-3.5 w-3.5" />
            {t("player.lyrics")}
          </Tabs.Trigger>
          <Tabs.Trigger
            value="queue"
            class="h-full flex-none gap-2 px-3.5 text-xs font-semibold transition-[color] duration-200"
            style="border-radius: calc(var(--radius) * 1.2);"
          >
            <HugeiconsIcon icon={Queue01Icon} class="h-3.5 w-3.5" />
            {t("player.queue")}
          </Tabs.Trigger>
        </Tabs.List>
        {#if np.tab === "lyrics"}
          <button
            type="button"
            onclick={() => (big = !big)}
            class="flex size-9 cursor-pointer items-center justify-center text-muted-foreground transition-[background-color,color,transform] duration-200 hover:text-foreground hover:bg-foreground/10 active:scale-95"
            style="border-radius: calc(var(--radius) * 1.4);"
            aria-label={big
              ? t("player.shrink_lyrics")
              : t("player.enlarge_lyrics")}
            data-cozy-title={big
              ? t("player.shrink_lyrics")
              : t("player.enlarge_lyrics")}
          >
            <!-- icon swap via altIcon/showAlt: `icon` is frozen at mount -->
            <HugeiconsIcon
              icon={Maximize01Icon}
              altIcon={Minimize01Icon}
              showAlt={big}
              class="h-4 w-4"
            />
          </button>
        {/if}
      </div>
      <!-- Only the open tab is mounted: bits-ui keeps inactive content in the DOM, which would
			     leave LyricsView fetching lyrics for every track you never asked to see. -->
      {#if np.tab === "queue"}
        <Tabs.Content
          value="queue"
          class="content-in flex min-h-0 flex-1 flex-col"
        >
          <QueueList />
        </Tabs.Content>
      {:else}
        <Tabs.Content
          value="lyrics"
          class="content-in flex min-h-0 flex-1 flex-col"
        >
          <SyncedLyricsView expanded={big} />
        </Tabs.Content>
      {/if}
    </Tabs.Root>
  </div>
{/snippet}

<div
  in:fly={{ y: "100%", duration: 300, easing: cubicOut }}
  out:fly={{ y: "100%", duration: 300, easing: cubicIn }}
  onoutrostart={() => ((settled = false), setHole(null))}
  onintroend={() => (settled = true)}
  bind:this={view}
  role="presentation"
  onpointerdown={(e) => (
    (pressedKeep = keeps(e.target)), (releasedKeep = false)
  )}
  onpointerup={(e) => (releasedKeep = keeps(e.target))}
  onclick={onBackdropClick}
  onkeydown={(e) => {
    if (e.key === "Escape") np.open = false;
  }}
  data-np-view
  class="absolute inset-0 z-20 flex overflow-hidden text-foreground inert:bg-background {video.hole || (stage && appearance.artworkBackground && !showVideo())
    ? 'bg-transparent'
    : 'bg-background'} {stage
    ? ''
    : 'justify-center px-4 py-4 sm:px-6 sm:py-6 lg:px-10'} {inset}"
>
  <!-- The ambient light (Settings > Video): the video's colours spilling into the view around it. Not
	     under full screen mode, which covers this view. -->
  {#if prefs.ambient && showVideo() && picBox && !ui.fullScreenOpen}
    <VideoAmbient box={picBox} />
  {/if}

  {#if stage}
    <!-- Full-height Android ArtworkMeshBackdrop is hoisted to +layout.svelte so it flows unbroken behind NowPlaying AND the compact PlayerBar dock. -->

    <div
      class="relative z-10 flex h-full w-full min-w-0 flex-1 pt-3 pb-0 {ui.sidebarCollapsed
        ? 'pl-16'
        : 'lg:pl-60 pl-16'}"
    >
      {#if !big}
        <section
          class="relative z-0 min-w-0 flex-1 flex flex-col px-6 pb-6 lg:px-10 {tabbed
            ? 'hidden md:flex'
            : 'flex'}"
        >
          <!-- The way out on the left, the Song/Video switch in the middle. -->
          <div
            class="grid h-10 shrink-0 grid-cols-[1fr_auto_1fr] items-center mb-1"
          >
            <button
              type="button"
              onclick={() => (np.open = false)}
              class="flex size-9 cursor-pointer items-center justify-center justify-self-start rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
              aria-label={t("player.minimize_player")}
              title={t("player.minimize_player")}
            >
              <HugeiconsIcon icon={ArrowDown01Icon} class="h-5 w-5" />
            </button>
            <!-- The user's choice, not what is on screen: "Video" stays picked while the
					     picture is still loading, and the artwork stands in until it arrives. -->
            {#if canSwitch()}
              <div
                class="flex rounded-full bg-foreground/[0.07] p-1"
                role="group"
                data-np-keep
              >
                {@render mode(false, t("player.song"))}
                {@render mode(true, t("player.video"))}
              </div>
            {/if}
          </div>

          <!-- A size container, so the picture can be sized against the space actually left
				     for it (cqw/cqh) instead of guessing at the window's chrome. -->
          <div
            class="flex min-h-0 flex-1 items-center justify-center [container-type:size]"
          >
            <div
              class="flex flex-col items-center justify-center mx-auto"
              style="--side:{showVideo()
                ? VIDEO_SIDE
                : ART_SIDE}; width: min(100%, max(var(--side), 28rem)); max-width: 44rem;"
              data-np-keep
              data-ctx
            >
              <!-- svelte-ignore a11y_no_static_element_interactions -- wheel is the volume gesture -->
              <div
                bind:this={picBox}
                class="relative mx-auto flex items-center justify-center"
                style="width:var(--side);max-width:100%"
                onwheel={onWheel}
              >
                {#if appearance.artworkBackground && !showVideo()}
                  <!-- The light the cover sits in: bigger than it and behind it, so it reads
								     as a spill, where a shadow this size would be re-blurred on every
								     repaint. -->
                  <div
                    class="pointer-events-none absolute -inset-[14%] -z-10 opacity-60 dark:opacity-75"
                    style="background-image:{room.glow}"
                  ></div>
                {/if}
                {#if volFlash}{@render volPlate()}{/if}
                {@render picture()}
              </div>

              <div class="w-full">
                <CoverLyric onopen={openLyrics} />
              </div>

              <!-- What's playing. Title, then artists a step smaller and dimmer, close under
						     it. The title scales with the picture, so it reads as part of it rather
						     than a caption. -->
              <div class="mt-2.5 flex w-full items-start justify-between gap-3">
                <div class="min-w-0 flex-1">
                  <h1
                    class="font-heading leading-[1.22] font-bold tracking-tight break-words"
                    style="font-size:clamp(1.1rem, var(--side) * 0.052, 1.75rem)"
                    title={playback.now?.title}
                  >
                    {#if albumId}
                      <!-- There is no page per song, so the title goes to its album. Local
										     files have none to go to. Multi-line wrapping ensures full title visibility. -->
                      <button
                        type="button"
                        onclick={() =>
                          goto(`/album/${encodeURIComponent(albumId)}`)}
                        class="group block max-w-full cursor-pointer text-left"
                      >
                        <span
                          class="line-clamp-3 decoration-2 underline-offset-4 group-hover:underline break-words"
                        >
                          {playback.now?.title}
                        </span>
                      </button>
                    {:else}
                      <span class="line-clamp-3 break-words">
                        {playback.now?.title ?? t("player.not_playing")}
                      </span>
                    {/if}
                  </h1>
                  <div class="mt-0.5 flex items-center gap-2">
                    <ArtistLine
                      runs={playback.now?.artistRuns}
                      text={playback.now?.artists ?? ""}
                      marquee={true}
                      class="block text-sm sm:text-base font-medium text-foreground/80 hover:text-foreground"
                    />
                    {#if appearance.showCodecOnPlayer && playback.now?.codec}
                      <span
                        class="shrink-0 rounded-md border border-transparent bg-foreground/8 px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wide text-foreground/75"
                      >
                        {playback.now.codec}
                      </span>
                    {/if}
                  </div>
                </div>
                <!-- Like, and the same ⋮ menu as the player bar's (save to playlist, radio,
							     go to, tempo). Right-clicking the picture or the title opens it too. -->
                <div class="flex shrink-0 items-center gap-0.5 pt-0.5">
                  {#if playback.now && !local}
                    <button
                      type="button"
                      onclick={toggleLike}
                      class="flex size-9 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
                      aria-label={t("common.like")}
                      aria-pressed={playback.liked}
                    >
                      <span
                        class="inline-flex"
                        class:animate-heart-pop={justLiked}
                        onanimationend={() => (justLiked = false)}
                      >
                        <HugeiconsIcon
                          icon={FavouriteIcon}
                          class="h-5 w-5 {playback.liked
                            ? 'fill-current text-primary'
                            : ''}"
                        />
                      </span>
                    </button>
                  {/if}
                  {#if showVideo()}
                    <!-- Opens full screen straight into cinema. data-np-keep: without it the backdrop
									     click handler treats this as a click outside and closes Now Playing, and its
									     hole teardown blanks the picture under full screen. -->
                    <button
                      type="button"
                      onclick={() => {
                        video.cinema = true;
                        ui.fullScreenOpen = true;
                      }}
                      class="flex size-9 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
                      aria-label={t("player.fullscreen_video")}
                      title="{t('player.fullscreen_video')} (F)"
                      data-np-keep
                    >
                      <HugeiconsIcon icon={FullScreenIcon} class="h-5 w-5" />
                    </button>
                  {/if}
                  {#if currentSong}
                    <TrackMenu
                      song={currentSong}
                      linksOnly
                      playlistId={playback.queue.sourceId}
                      queueIndex={playback.queue.currentIndex}
                      onAdd={() => openAddToPlaylist(currentSong!)}
                      triggerClass="flex size-9 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
                    />
                  {/if}
                </div>
              </div>
            </div>
          </div>
        </section>
      {/if}
      {#if tabbed}{@render tabs()}{/if}
    </div>
  {:else}
    {#if appearance.artworkBackground && !showVideo() && srcs[2] && !bgFailed}
      <img
        src={srcs[2]}
        alt=""
        onerror={() => (bgFailed = true)}
        style="mask-image: radial-gradient(ellipse 35% 35% at {tabbed
          ? '35%'
          : '50%'} 45%, black 0%, black 15%, transparent 70%); -webkit-mask-image: radial-gradient(ellipse 35% 35% at {tabbed
          ? '35%'
          : '50%'} 45%, black 0%, black 15%, transparent 70%);"
        class="pointer-events-none absolute inset-0 h-full w-full art-wash scale-110 object-cover opacity-30 blur-2xl dark:opacity-40"
      />
    {/if}

    <div
      class="relative flex w-full gap-6 xl:gap-10 py-4 {ui.sidebarCollapsed
        ? 'pl-16'
        : 'lg:pl-60 pl-16'} {showVideo() ? 'max-w-[100rem]' : 'max-w-[80rem]'}"
      style="--art:calc(min(100%,100vh - 11rem) * 0.75); --vid:calc((100vh - 11rem) * 0.85 * 16 / 9)"
    >
      {#if !big}
        <div
          class="min-w-0 flex-1 items-center justify-center {tabbed
            ? 'hidden md:flex'
            : 'flex'}"
        >
          <!-- A div, not a button: the video-mode toggle has to be a sibling of the play/pause
					     button rather than nested inside it (nested buttons are invalid HTML and the
					     inner one never reliably gets the click). -->
          <div
            bind:this={picBox}
            class="relative w-full {showVideo()
              ? 'max-w-[var(--vid)]'
              : 'max-w-[var(--art)]'}"
            onwheel={onWheel}
            data-np-keep
            data-ctx
          >
            {#if volFlash}{@render volPlate()}{/if}
            {@render picture()}
            {#if currentSong}
              <TrackMenu
                song={currentSong}
                linksOnly
                playlistId={playback.queue.sourceId}
                queueIndex={playback.queue.currentIndex}
                onAdd={() => openAddToPlaylist(currentSong!)}
                triggerClass="hidden"
              />
            {/if}
            <!-- On plates, since they sit over whatever frame happens to be showing. -->
            <div class="absolute right-3 top-3 z-10 flex gap-1.5">
              {#if canSwitch()}
                <!-- Both directions, or there is no way back to the video. -->
                <button
                  type="button"
                  onclick={() => pickVersion(!videoSide())}
                  aria-label={showVideo()
                    ? t("a11y.show_artwork")
                    : t("a11y.show_video")}
                  class="cursor-pointer rounded-md bg-black/40 p-1.5 text-white/70 transition-colors hover:text-white"
                >
                  <!-- icon swap via altIcon/showAlt: `icon` is frozen at mount -->
                  <HugeiconsIcon
                    icon={Video01Icon}
                    altIcon={VideoOffIcon}
                    showAlt={showVideo()}
                    class="h-4 w-4"
                  />
                </button>
              {/if}
              {#if showVideo()}
                <button
                  type="button"
                  onclick={() => (video.subtitles = !video.subtitles)}
                  aria-label="Toggle subtitles"
                  aria-pressed={video.subtitles}
                  title="Subtitles / CC (C)"
                  class="cursor-pointer rounded-md px-2 py-1 text-xs font-bold transition-colors {video.subtitles
                    ? 'bg-primary text-primary-foreground'
                    : 'bg-black/40 text-white/75 hover:text-white'}"
                >
                  CC
                </button>
                <!-- Opens full screen straight into cinema, like the new layout's button. -->
                <button
                  type="button"
                  onclick={() => {
                    video.cinema = true;
                    ui.fullScreenOpen = true;
                  }}
                  aria-label={t("player.fullscreen_video")}
                  title="{t('player.fullscreen_video')} (F)"
                  class="cursor-pointer rounded-md bg-black/40 p-1.5 text-white/70 transition-colors hover:text-white"
                >
                  <HugeiconsIcon icon={FullScreenIcon} class="h-4 w-4" />
                </button>
              {/if}
            </div>
          </div>
        </div>
      {/if}
      {#if tabbed}{@render tabs()}{/if}
    </div>
  {/if}
</div>
