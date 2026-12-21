<script module lang="ts">
  import type { SpringState } from "$lib/animations";

  // GPU-composited spring flight across rapid open/close toggles.
  // Retargeting mid-flight evaluates exact position & velocity and builds a fresh
  // compositor animation on the same element (no .reverse(), no rAF main-thread jank).
  type FlightState = {
    hero: HTMLImageElement;
    anim: Animation;
    baseW: number;
    baseH: number;
    x0: SpringState;
    y0: SpringState;
    s0: SpringState;
    targetX: number;
    targetY: number;
    targetS: number;
    startTime: number;
    durationMs: number;
    direction: "in" | "out";
    token: number;
    onSettled: (direction: "in" | "out") => void;
  };

  let activeFlight: FlightState | null = null;
  let flightToken = 0;

  function clearSharedHero() {
    flightToken++;
    if (!activeFlight) return;
    activeFlight.anim.cancel();
    activeFlight.hero.remove();
    activeFlight = null;
  }
</script>

<script lang="ts">
  // Exact Fullscreen Fullscreen UI:
  // - 250ms ease-out-expo shell entrance/exit
  // - 5-blob downscaled 24-disc ambient field + 0.8s palette wash + 512x512 dither grain
  // - Springs::RESPONSIVE (360 / 38 / 1) idle spring driving cover scale, dock collapse, leave button & cursor hide
  // - 420px dock with inline TabBar (artwork-only) or floating bottom-center TabBar (panel open)
  // - Vertical hover/scroll volume popover above the volume button
  // - Dual-channel Catmull-Rom WaveVisualizer + bedded bars + bottom veil
  // - Preserves Chorus-Deck video/Cinema mode, FullScreenClock, CookiePlayButton, LyricsView & QueueList
  import { onMount, tick, untrack } from "svelte";
  import { MediaQuery } from "svelte/reactivity";
  import { beforeNavigate, goto } from "$app/navigation";
  import { scale } from "svelte/transition";
  import { getCurrentWindow } from "$lib/ipc";
  import { cubicOut, ms, reducedMotion } from "$lib/motion";
  import { win } from "$lib/win.svelte";
  import {
    ARTWORK_FLIGHT_SPRING,
    RESPONSIVE_SPRING,
    isSpringSettled,
    stepSpring,
  } from "$lib/animations";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    CdIcon,
    FavouriteIcon,
    FullScreenIcon,
    GoBackward15SecIcon,
    GoForward15SecIcon,
    Mic01Icon,
    NextIcon,
    PauseIcon,
    PlayIcon,
    PreviousIcon,
    Queue01Icon,
    RepeatIcon,
    RepeatOne01Icon,
    ShuffleIcon,
    VolumeHighIcon,
    VolumeMute02Icon,
  } from "@hugeicons/core-free-icons";
  import { Button } from "$lib/components/ui/button";
  import CookiePlayButton from "./CookiePlayButton.svelte";
  import LogoMark from "./LogoMark.svelte";
  import * as api from "$lib/api";
  import { formatClock } from "$lib/timecode";
  import {
    commitVolume,
    cycleRepeat,
    dragVolume,
    openAddToPlaylist,
    playback,
    prefs,
    SKIP_SECS,
    skipBy,
    toggleMute,
    toggleNowPlayingLike,
    ui,
    wheelVolume,
  } from "$lib/player.svelte";
  import {
    canSwitch,
    cinema as cinemaOn,
    claimVideo,
    parkVideo,
    pickVersion,
    setHole,
    showVideo,
    video,
    videoSide,
  } from "$lib/video.svelte";
  import { artworkPalette, toAccent } from "$lib/artcolor";
  import { appearance, setAppearance } from "$lib/theme.svelte";
  import { isMissingThumb, thumb } from "$lib/thumb";
  import { t } from "$lib/i18n.svelte";
  import LiveBadge from "./LiveBadge.svelte";
  import { keyOf, typing } from "$lib/shortcuts";
  import ArtistLine from "./ArtistLine.svelte";
  import SyncedLyricsView from "./SyncedLyricsView.svelte";
  import QueueList from "./QueueList.svelte";
  import SpeedPicker from "./SpeedPicker.svelte";
  import TrackMenu from "./TrackMenu.svelte";
  import VideoAmbient from "./VideoAmbient.svelte";
  import VideoSubtitleOverlay from "./VideoSubtitleOverlay.svelte";
  import PlayerBackdrop from "./PlayerBackdrop.svelte";
  import CoverArt from "./CoverArt.svelte";
  import PlayerSeekbar from "./PlayerSeekbar.svelte";
  import FullScreenClock from "./FullScreenClock.svelte";
  import WaveVisualizer from "./WaveVisualizer.svelte";

  let { open = false }: { open?: boolean } = $props();

  const close = () => (ui.fullScreenOpen = false);
  const ArrowShrinkIcon = [
    [
      "path",
      {
        d: "M8.5 3V5.5C8.5 6.91421 8.5 7.62132 8.06066 8.06066C7.62132 8.5 6.91421 8.5 5.5 8.5H3M15.5 3V5.5C15.5 6.91421 15.5 7.62132 15.9393 8.06066C16.3787 8.5 17.0858 8.5 18.5 8.5H21M8.5 21V18.5C8.5 17.0858 8.5 16.3787 8.06066 15.9393C7.62132 15.5 6.91421 15.5 5.5 15.5H3M15.5 21V18.5C15.5 17.0858 15.5 16.3787 15.9393 15.9393C16.3787 15.5 17.0858 15.5 18.5 15.5H21",
        stroke: "currentColor",
        strokeLinecap: "round",
        strokeLinejoin: "round",
        strokeWidth: "1.5",
        key: "0",
      },
    ],
  ] as unknown as typeof FullScreenIcon;
  const w = getCurrentWindow();
  const easeOutExpo = (t: number) => (t >= 1 ? 1 : 1 - Math.pow(2, -10 * t));

  beforeNavigate(close);

  const FLIGHT_MS = 280;

  function advanceSpring(
    state: SpringState,
    target: number,
    elapsedSecs: number,
  ): SpringState {
    let cur = state;
    let rem = Math.max(0, elapsedSecs);
    const step = 1 / 120;
    while (rem > 1e-5) {
      const dt = Math.min(step, rem);
      cur = stepSpring(cur, target, ARTWORK_FLIGHT_SPRING, dt);
      rem -= dt;
    }
    return cur;
  }

  function startOrRetargetFlight(
    direction: "in" | "out",
    onSettled: (direction: "in" | "out") => void,
  ) {
    const smallEl = document.querySelector<HTMLElement>("[data-player-art]");
    const smallRect = smallEl?.getBoundingClientRect();
    const largeRect = picBox?.getBoundingClientRect();
    const imgSrc = src || thumb(playback.now?.thumbnail, 400);

    if (
      !smallRect ||
      !largeRect ||
      smallRect.width <= 0 ||
      smallRect.height <= 0 ||
      largeRect.width <= 0 ||
      largeRect.height <= 0 ||
      !imgSrc
    ) {
      clearSharedHero();
      onSettled(direction);
      return;
    }

    const largeCX = largeRect.left + largeRect.width / 2;
    const largeCY = largeRect.top + largeRect.height / 2;
    const smallCX = smallRect.left + smallRect.width / 2;
    const smallCY = smallRect.top + smallRect.height / 2;
    const destX = direction === "in" ? largeCX : smallCX;
    const destY = direction === "in" ? largeCY : smallCY;

    const now = performance.now();
    let hero: HTMLImageElement;
    let baseW: number;
    let baseH: number;
    let x0: SpringState;
    let y0: SpringState;
    let s0: SpringState;
    let targetS: number;

    if (activeFlight) {
      const prev = activeFlight;
      const elapsedSecs =
        Math.min(prev.durationMs, Math.max(0, now - prev.startTime)) / 1000;
      x0 = advanceSpring(prev.x0, prev.targetX, elapsedSecs);
      y0 = advanceSpring(prev.y0, prev.targetY, elapsedSecs);
      s0 = advanceSpring(prev.s0, prev.targetS, elapsedSecs);
      hero = prev.hero;
      baseW = prev.baseW;
      baseH = prev.baseH;
      targetS =
        direction === "in"
          ? largeRect.width / baseW
          : smallRect.width / baseW;
      if (hero.src !== imgSrc) hero.src = imgSrc;
      flightToken++;
      prev.anim.cancel();
    } else {
      const artEl = picBox?.querySelector<HTMLElement>("img, div") ?? picBox;
      const fullRadius = artEl
        ? parseFloat(getComputedStyle(artEl).borderRadius) || 16
        : 16;

      const startRect = direction === "in" ? smallRect : largeRect;
      const startCX = startRect.left + startRect.width / 2;
      const startCY = startRect.top + startRect.height / 2;
      baseW = largeRect.width;
      baseH = largeRect.height;
      const startS = startRect.width / baseW;
      targetS = direction === "in" ? 1 : smallRect.width / baseW;

      x0 = { position: startCX, velocity: 0 };
      y0 = { position: startCY, velocity: 0 };
      s0 = { position: startS, velocity: 0 };

      hero = document.createElement("img");
      hero.decoding = "sync";
      hero.src = imgSrc;
      hero.alt = "";
      const lowRes = srcs[2];
      const startTx = startCX - baseW / 2;
      const startTy = startCY - baseH / 2;
      hero.style.cssText = `
        position:fixed;
        left:0;
        top:0;
        width:${baseW}px;
        height:${baseH}px;
        object-fit:cover;
        pointer-events:none;
        z-index:50;
        transform-origin:center center;
        will-change:transform;
        transform:translate3d(${startTx.toFixed(2)}px, ${startTy.toFixed(2)}px, 0) scale(${startS.toFixed(4)});
        border-radius:${fullRadius}px;
        ${lowRes ? `background-image:url(${lowRes});background-size:cover;background-position:center;` : ""}
      `;
      document.body.appendChild(hero);
    }

    const steps = 24;
    const dt = FLIGHT_MS / 1000 / steps;
    let xs = x0;
    let ys = y0;
    let ss = s0;
    const keyframes: Keyframe[] = [];
    for (let k = 0; k <= steps; k++) {
      if (k > 0) {
        xs = stepSpring(xs, destX, ARTWORK_FLIGHT_SPRING, dt);
        ys = stepSpring(ys, destY, ARTWORK_FLIGHT_SPRING, dt);
        ss = stepSpring(ss, targetS, ARTWORK_FLIGHT_SPRING, dt);
      }
      const px = k === steps ? destX : xs.position;
      const py = k === steps ? destY : ys.position;
      const ps = k === steps ? targetS : ss.position;
      const tx = px - baseW / 2;
      const ty = py - baseH / 2;
      keyframes.push({
        transform: `translate3d(${tx.toFixed(2)}px, ${ty.toFixed(2)}px, 0) scale(${ps.toFixed(4)})`,
      });
    }

    const token = ++flightToken;
    const anim = hero.animate(keyframes, {
      duration: FLIGHT_MS,
      easing: "linear",
      fill: "forwards",
    });

    activeFlight = {
      hero,
      anim,
      baseW,
      baseH,
      x0,
      y0,
      s0,
      targetX: destX,
      targetY: destY,
      targetS,
      startTime: now,
      durationMs: FLIGHT_MS,
      direction,
      token,
      onSettled,
    };

    const finish = () => {
      if (flightToken !== token) return;
      hero.remove();
      activeFlight = null;
      onSettled(direction);
    };
    anim.onfinish = finish;
    anim.oncancel = finish;
  }

  function canFlipArt(): boolean {
    return !reducedMotion.current && !showVideo() && !!picBox;
  }

  let enteredOs = false;
  let openSettled = $state(false);
  let settleTimer: ReturnType<typeof setTimeout> | undefined;
  let wasOpen = false;

  $effect(() => {
    const isOpen = open;
    if (isOpen === wasOpen) return;
    wasOpen = isOpen;
    untrack(() => {
      clearTimeout(settleTimer);
      if (isOpen) {
        openSettled = false;
        settleTimer = setTimeout(() => {
          openSettled = true;
        }, 320);
        released = false;
        stir();
        if (appearance.useOsFullscreen) {
          enteredOs = true;
          api
            .fullScreenToggle(true)
            .catch((e) => console.error("fullscreen failed", e));
        }
        if (canFlipArt() && picBox) {
          ui.coverAway = true;
          picBox.style.opacity = "0";
          startOrRetargetFlight("in", () => {
            if (picBox && open) picBox.style.opacity = "";
          });
        } else {
          clearSharedHero();
          if (picBox) picBox.style.opacity = "";
          ui.coverAway = false;
        }
      } else {
        openSettled = false;
        if (enteredOs) {
          enteredOs = false;
          api.fullScreenToggle(false).catch(() => {});
        }
        video.cinema = false;
        leave();
      }
    });
  });

  onMount(() => {
    return () => {
      clearTimeout(settleTimer);
      clearSharedHero();
      ui.coverAway = false;
      ui.fullScreenOpen = false;
      if (enteredOs) {
        api.fullScreenToggle(false).catch(() => {});
      }
      video.cinema = false;
    };
  });

  // Fullscreen idle choreography: REST = 1500ms, WAKE_DEBOUNCE = 400ms.
  // Uses GPU-composited CSS transitions driven by `awake` (zero per-frame JS relayouts).
  const REST_MS = 1500;
  const WAKE_DEBOUNCE_MS = 400;
  const SLEEP_COOLDOWN_MS = 350;
  const VOLUME_RISE_PX = 132;
  const VOLUME_ZONE_PX = 14;

  let awake = $state(true);
  let inside = $state(true);

  let overDock = $state(false);
  let overPill = $state(false);
  let overLeave = $state(false);
  let overVolBtn = $state(false);
  let overVolZone = $state(false);
  let overVolPanel = $state(false);
  let volHeld = $state(false);
  let seeking = $state(false);

  const volumeOpen = $derived(
    overVolBtn || overVolZone || overVolPanel || volHeld,
  );
  const busy = $derived(
    (inside && (overDock || overPill || overLeave || volumeOpen)) ||
      volHeld ||
      seeking,
  );

  let sleepCooldownUntil = 0;
  function flip(nextAwake: boolean) {
    if (awake === nextAwake) return;
    awake = nextAwake;
    if (!nextAwake) {
      overDock = false;
      overPill = false;
      overLeave = false;
      overVolBtn = false;
      overVolZone = false;
      overVolPanel = false;
      sleepCooldownUntil = performance.now() + SLEEP_COOLDOWN_MS;
    }
  }

  let lastMovedAt = performance.now();
  let idleTimer: ReturnType<typeof setTimeout>;
  function stir() {
    if (!awake) flip(true);
    lastMovedAt = performance.now();
    clearTimeout(idleTimer);
    idleTimer = setTimeout(() => {
      if (performance.now() - lastMovedAt < REST_MS - 10) return;
      if (busy) {
        stir();
        return;
      }
      flip(false);
    }, REST_MS);
  }

  function poke() {
    const now = performance.now();
    if (!awake && now < sleepCooldownUntil) return;
    if (awake && now - lastMovedAt < WAKE_DEBOUNCE_MS) return;
    stir();
  }

  let lastX = NaN;
  let lastY = NaN;
  function onPointerMove(e: PointerEvent) {
    if (e.movementX === 0 && e.movementY === 0) return;
    if (Number.isNaN(lastX) || Number.isNaN(lastY)) {
      lastX = e.clientX;
      lastY = e.clientY;
      return;
    }
    const dist = Math.hypot(e.clientX - lastX, e.clientY - lastY);
    if (dist < 6) return;
    lastX = e.clientX;
    lastY = e.clientY;
    poke();
  }

  onMount(() => {
    stir();
    return () => {
      clearTimeout(idleTimer);
    };
  });

  let idleSpring = { position: 0, velocity: 0 };
  let idleVal = $state(0);
  $effect(() => {
    if (!open || reducedMotion.current) {
      idleSpring = { position: awake ? 0 : 1, velocity: 0 };
      idleVal = awake ? 0 : 1;
      return;
    }
    const target = awake ? 0 : 1;
    if (isSpringSettled(idleSpring, target)) {
      idleSpring = { position: target, velocity: 0 };
      idleVal = target;
      return;
    }
    let last = performance.now();
    let raf = requestAnimationFrame(function tick(now) {
      const dt = (now - last) / 1000;
      last = now;
      idleSpring = stepSpring(idleSpring, target, RESPONSIVE_SPRING, dt);
      if (isSpringSettled(idleSpring, target)) {
        idleSpring = { position: target, velocity: 0 };
        idleVal = target;
        return;
      }
      idleVal = Math.min(1, Math.max(0, idleSpring.position));
      raf = requestAnimationFrame(tick);
    });
    return () => cancelAnimationFrame(raf);
  });

  const controlsHidden = $derived(
    appearance.fullscreenControlsAutohide === "hidden" ||
      (appearance.fullscreenControlsAutohide === "auto" && !awake),
  );
  const shown = $derived(!controlsHidden);
  const calm = $derived(!awake);
  const hide = $derived(
    appearance.fullscreenControlsAutohide === "hidden"
      ? 1
      : appearance.fullscreenControlsAutohide === "shown"
        ? 0
        : idleVal,
  );
  const idle = $derived(idleVal);

  const cinema = $derived(cinemaOn());
  const CINEMA_INK =
    "[--foreground:oklch(0.985_0_0)] [--muted-foreground:oklch(0.985_0_0/0.8)] [--background:oklch(0.145_0_0)] [--muted:oklch(1_0_0/0.3)]";
  function toggleCinema() {
    video.cinema = !video.cinema;
    stir();
  }

  function onKey(e: KeyboardEvent) {
    if (!open) return;
    poke();
    if (e.defaultPrevented) return;
    if (e.key === "Escape") {
      e.preventDefault();
      close();
    }
    if (
      keyOf(e) === "f" &&
      !e.ctrlKey &&
      !e.metaKey &&
      !e.altKey &&
      !e.repeat &&
      showVideo() &&
      !typing(e.target)
    ) {
      e.preventDefault();
      toggleCinema();
    }
    if (
      keyOf(e) === "c" &&
      !e.ctrlKey &&
      !e.metaKey &&
      !e.altKey &&
      !e.repeat &&
      showVideo() &&
      !typing(e.target)
    ) {
      e.preventDefault();
      video.subtitles = !video.subtitles;
    }
  }

  // Cover art + high-res crossfade (Fullscreen: small artwork + large artwork fading in)
  let attempt = $state(0);
  $effect(() => {
    playback.now?.thumbnail;
    attempt = 0;
  });
  const srcs = $derived(
    [720, 400, 120].map((px) => thumb(playback.now?.thumbnail, px)),
  );
  const src = $derived(srcs[attempt]);

  let coverTint = $state<string | null>(null);
  $effect(() => {
    const url = appearance.artworkBackground
      ? thumb(playback.now?.thumbnail, 120)
      : undefined;
    if (!url) {
      coverTint = null;
      return;
    }
    let alive = true;
    artworkPalette(url).then((pal) => {
      if (!alive) return;
      const isDark =
        typeof document !== "undefined" &&
        document.documentElement.classList.contains("dark");
      coverTint = pal?.primary ? toAccent(pal.primary, isDark) : null;
    });
    return () => {
      alive = false;
    };
  });

  let seekDrag = $state<number | null>(null);
  let seekHover = $state<number | null>(null);
  let livePosition = $state(playback.position);
  $effect(() => {
    const pos = playback.position;
    if (!open || playback.paused || seekDrag !== null || reducedMotion.current) {
      livePosition = pos;
      return;
    }
    const base = pos;
    const baseAt = performance.now();
    const speed = playback.speed;
    livePosition = pos;
    let raf = requestAnimationFrame(function tick() {
      livePosition = base + ((performance.now() - baseAt) / 1000) * speed;
      raf = requestAnimationFrame(tick);
    });
    return () => cancelAnimationFrame(raf);
  });
  const shownPosition = $derived((seekDrag ?? livePosition) / playback.speed);
  const shownDuration = $derived(playback.duration / playback.speed);
  const pct = $derived(
    shownDuration ? (shownPosition / shownDuration) * 100 : 0,
  );

  const shuffleOn = $derived(playback.queue.shuffle ?? false);
  const repeat = $derived(playback.queue.repeat ?? "off");
  const episode = $derived(!!playback.now?.isEpisode);
  const local = $derived(!!playback.now && api.isLocalId(playback.now.videoId));
  const currentSong = $derived.by(() => {
    const cur = playback.queue.items[playback.queue.currentIndex];
    return cur?.video_id === playback.now?.videoId ? cur : null;
  });
  const album = $derived(playback.now?.album ?? currentSong?.album);
  const albumId = $derived(!local ? currentSong?.album_id : undefined);

  const wide = new MediaQuery("(min-width: 64rem)");
  const roomy = new MediaQuery("(min-width: 90rem)");
  const short = new MediaQuery("(max-height: 50rem)");
  const headerH = $derived(short.current ? "4rem" : "5rem");

  const queueShown = $derived(appearance.fullScreenQueue);
  const lyricsShown = $derived(
    appearance.fullScreenLyrics && (!queueShown || roomy.current),
  );

  const panelOpen = $derived(lyricsShown || queueShown);
  const split = $derived(wide.current && panelOpen);
  const both = $derived(lyricsShown && queueShown);

  // Mount each heavy panel only when first opened, then keep it alive for instant crossfades.
  let everLyrics = $state(untrack(() => lyricsShown));
  let everQueue = $state(untrack(() => queueShown));
  $effect(() => {
    if (lyricsShown) everLyrics = true;
    if (queueShown) everQueue = true;
  });

  let dockWrapEl = $state<HTMLElement | null>(null);
  let metaFlipEl = $state<HTMLElement | null>(null);
  let panelEl = $state<HTMLElement | null>(null);
  let lastPanelWidth = $state(0);

  type NodeFlight = {
    anim: Animation;
    x0: SpringState;
    y0: SpringState;
    sx0: SpringState;
    sy0: SpringState;
    startTime: number;
    durationMs: number;
  };
  const nodeFlights = new WeakMap<HTMLElement, NodeFlight>();

  function flipNode(
    el: HTMLElement | null,
    before: DOMRect | undefined,
    scaleSize = false,
  ) {
    if (!el || !before || before.width <= 0 || before.height <= 0) return;
    const now = performance.now();
    const prev = nodeFlights.get(el);
    let vx = 0;
    let vy = 0;
    let vsx = 0;
    let vsy = 0;
    if (prev && prev.anim.playState === "running") {
      const elapsedSecs =
        Math.min(prev.durationMs, Math.max(0, now - prev.startTime)) / 1000;
      vx = advanceSpring(prev.x0, 0, elapsedSecs).velocity;
      vy = advanceSpring(prev.y0, 0, elapsedSecs).velocity;
      vsx = advanceSpring(prev.sx0, 1, elapsedSecs).velocity;
      vsy = advanceSpring(prev.sy0, 1, elapsedSecs).velocity;
    }
    for (const a of el.getAnimations()) a.cancel();
    const after = el.getBoundingClientRect();
    if (after.width <= 0 || after.height <= 0) return;
    const dx = before.left + before.width / 2 - (after.left + after.width / 2);
    const dy = before.top + before.height / 2 - (after.top + after.height / 2);
    const sx = scaleSize ? before.width / after.width : 1;
    const sy = scaleSize ? before.height / after.height : 1;
    if (
      Math.abs(dx) < 0.5 &&
      Math.abs(dy) < 0.5 &&
      Math.abs(sx - 1) < 0.005 &&
      Math.abs(sy - 1) < 0.005 &&
      Math.abs(vx) < 5 &&
      Math.abs(vy) < 5
    ) {
      nodeFlights.delete(el);
      return;
    }
    const durationMs = ms(280);
    if (durationMs <= 0) return;
    const x0: SpringState = { position: dx, velocity: vx };
    const y0: SpringState = { position: dy, velocity: vy };
    const sx0: SpringState = { position: sx, velocity: vsx };
    const sy0: SpringState = { position: sy, velocity: vsy };
    const steps = 24;
    const dt = durationMs / 1000 / steps;
    let xs = x0;
    let ys = y0;
    let sxs = sx0;
    let sys = sy0;
    const keyframes: Keyframe[] = [];
    for (let k = 0; k <= steps; k++) {
      if (k > 0) {
        xs = stepSpring(xs, 0, ARTWORK_FLIGHT_SPRING, dt);
        ys = stepSpring(ys, 0, ARTWORK_FLIGHT_SPRING, dt);
        sxs = stepSpring(sxs, 1, ARTWORK_FLIGHT_SPRING, dt);
        sys = stepSpring(sys, 1, ARTWORK_FLIGHT_SPRING, dt);
      }
      const px = k === steps ? 0 : xs.position;
      const py = k === steps ? 0 : ys.position;
      const psx = k === steps ? 1 : sxs.position;
      const psy = k === steps ? 1 : sys.position;
      keyframes.push({
        transform: `translate3d(${px.toFixed(2)}px, ${py.toFixed(2)}px, 0) scale(${psx.toFixed(4)}, ${psy.toFixed(4)})`,
      });
    }
    el.style.willChange = "transform";
    const anim = el.animate(keyframes, { duration: durationMs, easing: "linear" });
    nodeFlights.set(el, {
      anim,
      x0,
      y0,
      sx0,
      sy0,
      startTime: now,
      durationMs,
    });
    const clear = () => {
      if (nodeFlights.get(el)?.anim === anim) {
        nodeFlights.delete(el);
        el.style.willChange = "";
      }
    };
    anim.onfinish = clear;
    anim.oncancel = clear;
  }

  function glideStage(apply: () => void) {
    const picBefore = !reducedMotion.current
      ? picBox?.getBoundingClientRect()
      : undefined;
    const metaBefore = !reducedMotion.current
      ? metaFlipEl?.getBoundingClientRect()
      : undefined;
    const dockBefore = !reducedMotion.current
      ? dockWrapEl?.getBoundingClientRect()
      : undefined;
    if (panelOpen && panelEl) {
      const w = panelEl.getBoundingClientRect().width;
      if (w > 0) lastPanelWidth = w;
    }
    apply();
    stir();
    if (reducedMotion.current) return;
    tick().then(() => {
      flipNode(picBox, picBefore, true);
      flipNode(metaFlipEl, metaBefore, false);
      flipNode(dockWrapEl, dockBefore, false);
    });
  }

  function selectArtwork() {
    glideStage(() =>
      setAppearance({ fullScreenLyrics: false, fullScreenQueue: false }),
    );
  }
  function toggleLyrics() {
    const on = !lyricsShown;
    glideStage(() =>
      setAppearance({
        fullScreenLyrics: on,
        ...(on && !roomy.current && { fullScreenQueue: false }),
      }),
    );
  }
  function toggleQueue() {
    const on = !queueShown;
    glideStage(() =>
      setAppearance({
        fullScreenQueue: on,
        ...(on && !roomy.current && { fullScreenLyrics: false }),
      }),
    );
  }

  // Fullscreen visualizer visibility & dynamic max height (between meta bottom and window bottom, min 160px)
  const visualizerMounted = $derived(
    !cinema && !showVideo() && appearance.visualizerStyle !== "none",
  );
  const showVisualizer = $derived(
    visualizerMounted &&
      ((!panelOpen && appearance.visualizerViews.artwork) ||
        (lyricsShown && appearance.visualizerViews.lyrics) ||
        (queueShown && appearance.visualizerViews.queue)),
  );

  let rootEl = $state<HTMLElement | null>(null);
  let metaEl = $state<HTMLElement | null>(null);
  let winW = $state(typeof window !== "undefined" ? window.innerWidth : 1280);
  let winH = $state(typeof window !== "undefined" ? window.innerHeight : 800);
  let baseVisualizerGap = $state(200);

  function measureBounds() {
    if (!rootEl || !view) return;
    const r = rootEl.getBoundingClientRect();
    const vr = view.getBoundingClientRect();
    const nextW = Math.round(r.width);
    const nextH = Math.round(r.height);
    if (winW !== nextW) winW = nextW;
    if (winH !== nextH) winH = nextH;
    const nextGap = metaEl
      ? Math.round(
          vr.bottom -
            metaEl.getBoundingClientRect().bottom +
            (showVideo() ? 0 : coverMetrics.lift),
        )
      : Math.round(vr.height * 0.25);
    if (baseVisualizerGap !== nextGap) baseVisualizerGap = nextGap;
  }

  $effect(() => {
    if (!rootEl) return;
    let raf = 0;
    const scheduleMeasure = () => {
      if (raf) return;
      raf = requestAnimationFrame(() => {
        raf = 0;
        measureBounds();
      });
    };
    const ro = new ResizeObserver(scheduleMeasure);
    ro.observe(rootEl);
    if (metaEl) ro.observe(metaEl);
    scheduleMeasure();
    return () => {
      ro.disconnect();
      cancelAnimationFrame(raf);
    };
  });

  // Exact Fullscreen cover sizing math (fullscreen.rs lines 30-47, 1070-1131)
  const coverMetrics = $derived.by(() => {
    const tall = wide.current ? 0.46 : 0.6;
    const wideFrac = wide.current ? 0.34 : 0.86;
    const ceiling = wide.current ? 520 : winW;
    const tallRest = wide.current ? 0.56 : 0.72;
    const wideRest = wide.current ? 0.4 : 0.86;
    const ceilingRest = wide.current ? 560 : winW;

    const stack = 36 + 20 * 2 + 24 + 58;
    const dock = 64 * (split ? 1.15 : 1.7);

    const fit = (tFrac: number, wFrac: number, reserve: number, ceil: number) =>
      Math.max(96, Math.min(winH * tFrac, winH - reserve, winW * wFrac, ceil));

    const near = fit(tall, wideFrac, stack + dock, ceiling);
    const slack = Math.max(0, winH - stack - dock - near);
    const above = 36 + slack / 2 - 2;
    const far = Math.max(
      near,
      Math.min(fit(tallRest, wideRest, stack, ceilingRest), near + above * 2),
    );
    const presented = near + (far - near) * hide;
    const scaleRatio = near > 0 ? presented / near : 1;
    const lift = (presented - near) / 2;

    return { near, far, presented, scaleRatio, lift, dockCap: dock };
  });

  const visualizerMax = $derived(
    Math.max(
      120,
      Math.round(
        baseVisualizerGap - (showVideo() ? 0 : coverMetrics.lift) - 24,
      ),
    ),
  );

  // Header clock offset measurement
  let headerTextEl = $state<HTMLElement | null>(null);
  let headerTextWidth = $state(0);
  $effect(() => {
    if (!headerTextEl || !appearance.fullScreenClock) {
      headerTextWidth = 0;
      return;
    }
    const ro = new ResizeObserver((entries) => {
      for (const entry of entries) {
        headerTextWidth =
          entry.borderBoxSize[0]?.inlineSize ?? entry.contentRect.width;
      }
    });
    ro.observe(headerTextEl);
    return () => ro.disconnect();
  });

  let flash: "play" | "pause" | null = $state(null);
  let flashTimer: ReturnType<typeof setTimeout>;
  function toggle() {
    flash = playback.paused ? "play" : "pause";
    clearTimeout(flashTimer);
    flashTimer = setTimeout(() => (flash = null), 220);
    api.togglePause();
  }

  function onArtWheel(e: WheelEvent) {
    wheelVolume(e);
    poke();
  }

  let justLiked = $state(false);
  function toggleLike() {
    if (!playback.liked) justLiked = true;
    toggleNowPlayingLike();
  }

  // Native video hole
  let picBox = $state<HTMLElement | null>(null);
  let view: HTMLElement;
  let settled = $state(false);
  let released = false;
  let holding = false;
  $effect(() => {
    const frame = requestAnimationFrame(() => {
      if (!view.getAnimations().length) settled = true;
    });
    return () => cancelAnimationFrame(frame);
  });
  function leave() {
    released = true;
    if (holding) setHole(null);
    if (canFlipArt() && picBox) {
      ui.coverAway = true;
      picBox.style.opacity = "0";
      startOrRetargetFlight("out", () => {
        if (!open) ui.coverAway = false;
      });
    } else {
      clearSharedHero();
      ui.coverAway = false;
    }
  }
  function holeFor(el: HTMLElement) {
    if (!settled) return;
    holding = true;
    const measure = () => {
      if (released) return;
      if (document.hidden) return setHole(null);
      const r = el.getBoundingClientRect();
      setHole({ x: r.left, y: r.top, w: r.width, h: r.height });
    };
    const ro = new ResizeObserver(measure);
    ro.observe(el);
    ro.observe(document.documentElement);
    const col = el.closest("[data-fullscreen-pic]");
    if (col) ro.observe(col);
    document.addEventListener("visibilitychange", measure);
    return () => {
      ro.disconnect();
      document.removeEventListener("visibilitychange", measure);
      holding = false;
      if (!released) setHole(null);
    };
  }
</script>

<svelte:window
  onkeydown={onKey}
  onpointermove={(e) => {
    if (!open) return;
    inside = true;
    onPointerMove(e);
  }}
/>

<!-- svelte-ignore a11y_no_static_element_interactions -->
<section
  bind:this={view}
  inert={!open}
  aria-hidden={!open}
  onpointerenter={() => (inside = true)}
  onpointerleave={() => {
    inside = false;
    overDock = false;
    overPill = false;
    overLeave = false;
    overVolBtn = false;
    overVolZone = false;
    overVolPanel = false;
  }}
  onpointerdown={poke}
  onwheel={poke}
  style="will-change:opacity;"
  class="fixed inset-0 z-40 flex h-screen w-screen flex-col overflow-hidden text-foreground transition-opacity motion-reduce:transition-none {open
    ? 'duration-[260ms] ease-[cubic-bezier(0.22,1,0.36,1)] opacity-100 pointer-events-auto'
    : 'duration-[200ms] ease-out opacity-0 pointer-events-none'} inert:bg-background {video.hole
    ? ''
    : cinema
      ? 'bg-black'
      : 'bg-background'} {cinema ? CINEMA_INK : ''} {calm ? 'cursor-none' : ''}"
>
  <!-- Ambient Background -->
  {#if showVideo()}
    {#if prefs.ambient && picBox && !cinema && open}<VideoAmbient box={picBox} />{/if}
    <VideoSubtitleOverlay
      active={open && video.subtitles}
      bottomPx={cinema ? (hide < 0.5 ? 168 : 48) : 140}
    />
  {:else if appearance.artworkBackground}
    <PlayerBackdrop
      coverUrl={thumb(playback.now?.thumbnail, 120)}
      motion={openSettled && appearance.ambientMotion}
      overlayOpen={lyricsShown || queueShown}
    />
  {/if}

  <!-- Visualizer + Fullscreen Veil -->
  {#if visualizerMounted}
    <div
      class="pointer-events-none absolute inset-x-0 bottom-0 z-[5] transition-opacity duration-[260ms] ease-[cubic-bezier(0.16,1,0.3,1)] motion-reduce:transition-none"
      style="height:{visualizerMax}px;opacity:{showVisualizer ? 1 : 0};"
    >
      <WaveVisualizer
        style={appearance.visualizerStyle}
        playing={openSettled && !playback.paused && showVisualizer}
        volume={playback.volume}
        absolute={appearance.visualizerAbsolute}
        tintColor={appearance.artworkBackground ? coverTint : null}
      />
    </div>
    <div
      class="pointer-events-none absolute inset-x-0 bottom-0 z-[6]"
      style="height:34vh;opacity:{showVisualizer
        ? 1 - hide
        : 0};background:linear-gradient(to top, color-mix(in srgb, var(--background) 62%, transparent) 0%, color-mix(in srgb, var(--background) 24%, transparent) 45%, transparent 100%);"
    ></div>
  {/if}

  <!-- Draggable Top Strip + Window Controls when not in OS fullscreen -->
  {#if !appearance.useOsFullscreen}
    <div
      data-tauri-drag-region
      class="absolute inset-x-0 top-0 z-30 flex h-10 select-none items-center justify-end px-3"
    >
      {#if win.chrome === "off"}
        <div
          role="group"
          onpointerenter={() => {
            if (awake) overLeave = true;
          }}
          onpointerleave={() => (overLeave = false)}
          class="flex items-center gap-1 {idle > 0.95
            ? 'pointer-events-none'
            : 'pointer-events-auto'}"
          style="opacity:{1 - idle};transform:translate3d(0,{(
            -12 * idle
          ).toFixed(2)}px,0);{8 * idle > 0.05 && !reducedMotion.current
            ? `filter:blur(${(8 * idle).toFixed(2)}px);`
            : ''}"
        >
          {#if win.minimize}
            <button
              type="button"
              data-window-control
              onclick={() => w.minimize()}
              class="flex size-7 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors duration-150 hover:bg-foreground/10 hover:text-foreground"
              title={t("common.minimize")}
              aria-label={t("common.minimize")}
              style="border-radius: calc(var(--radius) * 0.9);"
            >
              <svg
                class="size-3"
                viewBox="0 0 10 10"
                fill="none"
                stroke="currentColor"
                stroke-width="1.2"
                stroke-linecap="round"
              >
                <path d="M1 5h8" />
              </svg>
            </button>
          {/if}
          {#if win.maximize}
            <button
              type="button"
              data-window-control
              onclick={() => w.toggleMaximize()}
              class="flex size-7 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors duration-150 hover:bg-foreground/10 hover:text-foreground"
              title={win.maximized ? t("common.restore") : t("common.maximize")}
              aria-label={win.maximized
                ? t("common.restore")
                : t("common.maximize")}
              style="border-radius: calc(var(--radius) * 0.9);"
            >
              {#if win.maximized}
                <svg
                  class="size-3"
                  viewBox="0 0 10 10"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.1"
                >
                  <path
                    d="M3 2.5V0.8h6.2v6.2H7.5"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                  />
                  <rect x="0.8" y="2.5" width="6.7" height="6.7" rx="0.8" />
                </svg>
              {:else}
                <svg
                  class="size-3"
                  viewBox="0 0 10 10"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.2"
                >
                  <rect x="0.8" y="0.8" width="8.4" height="8.4" rx="1" />
                </svg>
              {/if}
            </button>
          {/if}
          <button
            type="button"
            data-window-control
            onclick={() => w.close()}
            class="flex size-7 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors duration-150 hover:bg-destructive hover:text-destructive-foreground"
            title={t("common.close")}
            aria-label={t("common.close")}
            style="border-radius: calc(var(--radius) * 0.9);"
          >
            <svg
              class="size-3"
              viewBox="0 0 10 10"
              fill="none"
              stroke="currentColor"
              stroke-width="1.2"
              stroke-linecap="round"
            >
              <path d="M1.5 1.5l7 7M8.5 1.5l-7 7" />
            </svg>
          </button>
        </div>
      {/if}
    </div>
  {/if}

  <!-- Minimal Top Strip (Cinema / Clock) -->
  {#if cinema || appearance.fullScreenClock}
    <header
      class="{cinema
        ? 'absolute inset-x-0 top-0 z-10 bg-gradient-to-b from-black/75 via-black/35 to-transparent'
        : 'pointer-events-none absolute inset-x-0 top-0 z-10'} flex shrink-0 items-center justify-between gap-6 px-8 xl:px-14"
      style="height:{headerH};opacity:{1 - hide};"
    >
      <div
        bind:this={headerTextEl}
        class="min-w-0 {appearance.fullScreenClock ? 'w-fit max-w-[30vw]' : ''}"
      >
        {#if cinema && !queueShown}
          <div class="inline-flex flex-col py-1">
            <p
              class="text-[10px] font-semibold uppercase tracking-[0.2em] text-muted-foreground/75"
            >
              {playback.queue.sourceName
                ? t("player.playing_from")
                : t("player.now_playing")}
            </p>
            {#if playback.queue.sourceName}
              <p
                class="mt-0.5 truncate text-xs font-semibold tracking-tight text-foreground"
              >
                {playback.queue.sourceName}
              </p>
            {/if}
          </div>
        {/if}
      </div>
    </header>
  {/if}

  {#if appearance.fullScreenClock}
    <FullScreenClock
      height={cinema ? headerH : "2.5rem"}
      {calm}
      hasHeaderText={cinema && !queueShown}
      textWidth={headerTextWidth}
    />
  {/if}

  {#if !cinema}
    <!-- Fullscreen Stage -->
    <div
      bind:this={rootEl}
      class="relative z-10 flex min-h-0 w-full flex-1 flex-col gap-5 px-8 pb-6 pt-10"
    >
      <div
        class="relative flex min-h-0 w-full flex-1 items-center justify-between gap-8"
      >
        <!-- Left / Center Stage -->
        {#if wide.current || !panelOpen}
          <div
            class="flex min-w-0 flex-col items-center justify-center gap-5 {split
              ? 'h-full flex-1'
              : 'w-full'}"
            data-fullscreen-pic
          >
            <!-- Artwork (Fixed near footprint, compositor-scaled to far on idle) -->
            <!-- svelte-ignore a11y_no_static_element_interactions -->
            <div
              bind:this={picBox}
              class="relative shrink-0"
              style={showVideo()
                ? `width:${Math.min(wide.current ? 640 : winW - 64, coverMetrics.near * (16 / 9))}px;`
                : `width:${coverMetrics.near}px;height:${coverMetrics.near}px;`}
              onwheel={onArtWheel}
            >
              <div
                class="h-full w-full will-change-transform"
                style="transform:scale({showVideo()
                  ? 1
                  : coverMetrics.scaleRatio});transform-origin:center center;"
              >
                <button
                  type="button"
                  onclick={toggle}
                  aria-label={t("a11y.play_pause")}
                  class="relative block h-full w-full cursor-pointer"
                >
                  {#if flash}
                    <div
                      in:scale={{
                        start: 0.7,
                        duration: ms(150),
                        easing: cubicOut,
                      }}
                      out:scale={{
                        start: 1.3,
                        duration: ms(320),
                        easing: cubicOut,
                      }}
                      class="pointer-events-none absolute inset-0 z-10 flex items-center justify-center"
                    >
                      <div class="rounded-full bg-black/55 p-4 text-white">
                        <HugeiconsIcon
                          icon={PauseIcon}
                          altIcon={PlayIcon}
                          showAlt={flash === "play"}
                          class="h-8 w-8"
                        />
                      </div>
                    </div>
                  {/if}

                  {#if prefs.nativeVideo && showVideo()}
                    <div class="relative aspect-video w-full overflow-hidden rounded-2xl shadow-2xl">
                      <div
                        class="absolute inset-0 transition-opacity duration-200 {video.hole
                          ? 'opacity-0 pointer-events-none'
                          : 'opacity-100'}"
                      >
                        <CoverArt
                          src={src && attempt < srcs.length ? src : undefined}
                        />
                      </div>
                      <div
                        class="relative h-full w-full"
                        {@attach holeFor}
                      ></div>
                    </div>
                  {:else if showVideo()}
                    <div
                      class="aspect-video w-full overflow-hidden rounded-2xl shadow-2xl transition-opacity duration-200"
                      {@attach (box: HTMLElement) => {
                        claimVideo(box);
                        return () => parkVideo(box);
                      }}
                    ></div>
                  {:else}
                    {#key playback.now?.videoId}
                      <div
                        in:scale={{
                          start: settled ? 0.96 : 1,
                          duration: settled ? ms(320) : 0,
                          easing: cubicOut,
                        }}
                        class="relative h-full w-full"
                      >
                        <CoverArt
                          src={src && attempt < srcs.length ? src : undefined}
                        />
                      </div>
                    {/key}
                  {/if}
                </button>
              </div>
            </div>

            <!-- Centered Meta (Fullscreen symmetric 3-part row) -->
            <div bind:this={metaFlipEl} class="mt-2 w-full min-w-0 flex-none">
              <div
                bind:this={metaEl}
                class="relative flex w-full min-w-0 flex-none flex-col items-center gap-0.5"
                style="transform:translateY({showVideo()
                  ? 0
                  : coverMetrics.lift}px);"
              >
                <div class="grid w-full min-w-0 grid-cols-[1fr_auto_1fr] items-center gap-2">
                  <div aria-hidden="true"></div>
                  <h1
                    class="min-w-0 truncate text-center text-xl font-bold tracking-tight text-foreground"
                    title={playback.now?.title}
                  >
                    {#if albumId}
                      <button
                        type="button"
                        onclick={() => goto(`/album/${albumId}`)}
                        class="max-w-full cursor-pointer truncate hover:underline"
                      >
                        {playback.now?.title ?? t("player.now_playing")}
                      </button>
                    {:else}
                      {playback.now?.title ?? t("player.now_playing")}
                    {/if}
                  </h1>
                  <div
                    class="flex items-center justify-start gap-2"
                    style="opacity:{1 - hide};pointer-events:{shown
                      ? 'auto'
                      : 'none'};"
                  >
                    {#if playback.now && !local}
                      <button
                        type="button"
                        data-circle
                        onclick={toggleLike}
                        class="flex size-7 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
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
                            class="size-4 {playback.liked
                              ? 'fill-current text-primary'
                              : ''}"
                          />
                        </span>
                      </button>
                    {/if}
                  </div>
                </div>

                <div
                  class="flex w-full min-w-0 justify-center truncate text-sm text-muted-foreground"
                  style={appearance.artworkBackground
                    ? "text-shadow: 0 0 1.5px var(--background), 0 0 4px var(--background), 0 0 10px var(--background);"
                    : ""}
                >
                  <ArtistLine text={playback.now?.artists ?? ""} />
                </div>
              </div>
            </div>

            <!-- Dock inside stage when split (Fullscreen `when(split, dock)`) -->
            {#if split}
              {@render dock(coverMetrics.dockCap)}
            {/if}
          </div>
        {/if}

        <!-- Right Panel(s): Persistent Lyrics and Queue layers (crossfade without remounting) -->
        <div
          bind:this={panelEl}
          inert={!panelOpen}
          aria-hidden={!panelOpen}
          class="{panelOpen
            ? 'relative flex-1 opacity-100 pointer-events-auto'
            : 'pointer-events-none absolute inset-y-0 right-0 opacity-0'} -mb-6 flex h-[calc(100%+1.5rem)] min-h-0 min-w-0 items-stretch transition-opacity duration-[240ms] ease-[cubic-bezier(0.22,1,0.36,1)] motion-reduce:transition-none"
          style={!panelOpen
            ? `width:${lastPanelWidth > 0 ? `${lastPanelWidth}px` : "calc((100% - 2rem) / 2)"};`
            : ""}
        >
          <div
            inert={!lyricsShown}
            aria-hidden={!lyricsShown}
            class="absolute inset-y-0 left-0 flex min-h-0 min-w-0 flex-col overflow-hidden transition-opacity duration-[200ms] ease-out motion-reduce:transition-none [&_*]:[scrollbar-width:none] [&_*::-webkit-scrollbar]:hidden {both
              ? 'right-[23.5rem]'
              : 'right-0'} {lyricsShown
              ? 'z-[2] opacity-100 pointer-events-auto'
              : 'z-[1] opacity-0 pointer-events-none'}"
          >
            {#if everLyrics}
              <SyncedLyricsView
                expanded
                visible={open && lyricsShown}
                calm={hide >= 0.5}
                controlsHide={hide}
              />
            {/if}
          </div>

          <div
            inert={!queueShown}
            aria-hidden={!queueShown}
            class="absolute inset-y-0 right-0 flex min-h-0 min-w-0 flex-col overflow-hidden transition-opacity duration-[200ms] ease-out motion-reduce:transition-none {both
              ? 'w-[22rem]'
              : 'w-full'} {queueShown
              ? 'z-[2] opacity-100 pointer-events-auto'
              : 'z-[1] opacity-0 pointer-events-none'}"
            style="mask-image:linear-gradient(to bottom, transparent 0%, black 6%, black 85%, transparent 100%);-webkit-mask-image:linear-gradient(to bottom, transparent 0%, black 6%, black 85%, transparent 100%);"
          >
            {#if everQueue}
              <QueueList inFullScreen visible={open && queueShown} />
            {/if}
          </div>
        </div>
      </div>

      <!-- Compact Strip when narrow + panel open -->
      {#if !split && panelOpen}
        {@render compactStrip()}
      {/if}

      <!-- Dock at bottom when not split -->
      {#if !split}
        {@render dock(coverMetrics.dockCap)}
      {/if}

      <!-- Extreme Bottom-Right Corner: TabBar pill + Leave Fullscreen button (aligned with PlayerBar toggle) -->
      <div
        class="pointer-events-none absolute bottom-[35px] right-[29px] sm:right-[37px] z-20 flex items-center gap-2.5"
      >
        <div
          role="group"
          onpointerenter={() => {
            if (shown) overPill = true;
          }}
          onpointerleave={() => (overPill = false)}
          class={hide > 0.95 ? "pointer-events-none" : "pointer-events-auto"}
          style="opacity:{1 - hide};transform:translate3d(0,{(
            24 * hide
          ).toFixed(2)}px,0);{8 * hide > 0.05 && !reducedMotion.current
            ? `filter:blur(${(8 * hide).toFixed(2)}px);`
            : ''}"
        >
          {@render pill()}
        </div>

        <div
          role="group"
          onpointerenter={() => {
            if (awake) overLeave = true;
          }}
          onpointerleave={() => (overLeave = false)}
          class={idle > 0.95 ? "pointer-events-none" : "pointer-events-auto"}
          style="opacity:{1 - idle};transform:translate3d(0,{(
            24 * idle
          ).toFixed(2)}px,0);{8 * idle > 0.05 && !reducedMotion.current
            ? `filter:blur(${(8 * idle).toFixed(2)}px);`
            : ''}"
        >
          <Button
            variant="ghost"
            size="icon-sm"
            onclick={close}
            class="cursor-pointer rounded-[calc(var(--radius)*1.33)] text-muted-foreground hover:border-transparent hover:bg-secondary/80 hover:text-foreground dark:hover:bg-secondary/80"
            title="{t('player.exit_full_screen')} (Esc)"
            aria-label={t("player.exit_full_screen")}
          >
            <HugeiconsIcon icon={ArrowShrinkIcon} class="size-4" />
          </Button>
        </div>
      </div>
    </div>
  {:else}
    <!-- Cinema Mode Video Stage -->
    <!-- svelte-ignore a11y_no_static_element_interactions -->
    <div
      class="absolute inset-0 z-0 {video.hole ? '' : 'bg-black'}"
      onwheel={onArtWheel}
    >
      <button
        type="button"
        onclick={toggle}
        class="block h-full w-full cursor-pointer"
        aria-label={t("a11y.play_pause")}
      >
        {#if prefs.nativeVideo}
          <div
            class="h-full w-full inert:bg-black {video.hole ? '' : 'bg-black'}"
            {@attach holeFor}
          ></div>
        {:else}
          <div
            class="contents"
            {@attach (box: HTMLElement) => {
              claimVideo(box);
              return () => parkVideo(box);
            }}
          ></div>
        {/if}
      </button>
    </div>

    <div
      class="pointer-events-none absolute inset-x-0 bottom-0 z-10 h-56 bg-gradient-to-t from-black/85 via-black/50 to-transparent"
      style="opacity:{1 - hide};"
    ></div>
    <div
      role="group"
      onpointerenter={() => {
        if (shown) overDock = true;
      }}
      onpointerleave={() => (overDock = false)}
      class="absolute inset-x-0 bottom-0 z-10 mx-auto w-full max-w-[420px] px-4 pb-7 pt-3 {hide >
      0.95
        ? 'pointer-events-none'
        : 'pointer-events-auto'}"
      style="opacity:{1 - hide};transform:translate3d(0,{(24 * hide).toFixed(
        2,
      )}px,0);{8 * hide > 0.05 && !reducedMotion.current
        ? `filter:blur(${(8 * hide).toFixed(2)}px);`
        : ''}"
    >
      {@render seekRow()}
      {@render transportRow()}
    </div>

    <div
      role="group"
      onpointerenter={() => {
        if (awake) overLeave = true;
      }}
      onpointerleave={() => (overLeave = false)}
      class="absolute bottom-[35px] right-[29px] sm:right-[37px] z-20 flex items-center gap-2 {idle >
      0.95
        ? 'pointer-events-none'
        : 'pointer-events-auto'}"
      style="opacity:{1 - idle};transform:translate3d(0,{(24 * idle).toFixed(
        2,
      )}px,0);"
    >
      {#if showVideo()}
        <Button
          variant="ghost"
          size="icon-sm"
          onclick={() => (video.subtitles = !video.subtitles)}
          class="cursor-pointer rounded-[calc(var(--radius)*1.33)] text-xs font-bold {video.subtitles
            ? 'bg-primary text-primary-foreground hover:bg-primary/90'
            : 'text-foreground/85 hover:border-transparent hover:bg-secondary/80 hover:text-foreground dark:hover:bg-secondary/80'}"
          title="Subtitles / CC (C)"
          aria-label="Toggle subtitles"
          aria-pressed={video.subtitles}
        >
          CC
        </Button>
      {/if}
      <Button
        variant="ghost"
        size="icon-sm"
        onclick={close}
        class="cursor-pointer rounded-[calc(var(--radius)*1.33)] text-foreground/85 hover:border-transparent hover:bg-secondary/80 hover:text-foreground dark:hover:bg-secondary/80"
        title="{t('player.exit_full_screen')} (Esc)"
        aria-label={t("player.exit_full_screen")}
      >
        <HugeiconsIcon icon={ArrowShrinkIcon} class="size-4" />
      </Button>
    </div>
  {/if}
</section>

{#snippet dock(_cap: number)}
  <div
    bind:this={dockWrapEl}
    class="flex w-full min-h-[64px] flex-none justify-center {hide > 0.95
      ? 'pointer-events-none'
      : 'pointer-events-auto'}"
  >
    <div
      role="group"
      onpointerenter={() => {
        if (shown) overDock = true;
      }}
      onpointerleave={() => (overDock = false)}
      class="flex w-full max-w-[420px] flex-none flex-col items-center gap-3"
      style="opacity:{1 - hide};transform:translate3d(0,{(24 * hide).toFixed(
        2,
      )}px,0);{8 * hide > 0.05 && !reducedMotion.current
        ? `filter:blur(${(8 * hide).toFixed(2)}px);`
        : ''}"
    >
      {@render seekRow()}
      {@render transportRow()}
    </div>
  </div>
{/snippet}

{#snippet pill()}
  <div
    class="flex items-center gap-[2px] rounded-[calc(var(--radius)+2px)] border border-transparent bg-secondary/80 p-1 shadow-sm"
  >
    {@render tabBtn(
      CdIcon,
      t("settings.themes.artwork_view"),
      !lyricsShown && !queueShown,
      selectArtwork,
    )}
    {@render tabBtn(
      Mic01Icon,
      t("player.lyrics"),
      lyricsShown,
      toggleLyrics,
      playback.karaoke && !lyricsShown,
    )}
    {@render tabBtn(Queue01Icon, t("player.queue"), queueShown, toggleQueue)}
  </div>
{/snippet}

{#snippet tabBtn(
  icon: typeof Mic01Icon,
  label: string,
  on: boolean,
  onclick: () => void,
  karaokeDot = false,
)}
  <button
    type="button"
    {onclick}
    class="relative flex size-8 cursor-pointer items-center justify-center rounded-[var(--radius)] transition-colors {on
      ? 'bg-background/90 text-foreground shadow-xs'
      : 'text-muted-foreground hover:bg-foreground/10 hover:text-foreground'}"
    aria-label={label}
    aria-pressed={on}
    title={label}
  >
    <HugeiconsIcon {icon} class="size-4" />
    {#if karaokeDot}
      <span
        class="absolute right-1 top-1 size-1.5 rounded-full bg-primary"
        aria-hidden="true"
      ></span>
    {/if}
  </button>
{/snippet}

{#snippet seekRow()}
  {#if playback.now?.live}
    <div class="flex h-4 w-full items-center justify-center">
      <LiveBadge onArt={cinema} />
    </div>
  {:else}
    {@const bubblePct =
      seekDrag !== null
        ? shownDuration
          ? (seekDrag / playback.speed / shownDuration) * 100
          : 0
        : seekHover}
    {@const bubbleTime =
      seekDrag !== null
        ? seekDrag / playback.speed
        : seekHover !== null
          ? (seekHover / 100) * shownDuration
          : null}
    <div
      class="flex w-full items-center gap-2 text-[11px] font-medium tabular-nums text-muted-foreground"
    >
      <span class="w-[3.4em] flex-none text-right whitespace-nowrap">
        {formatClock(shownPosition)}
      </span>
      <!-- svelte-ignore a11y_no_static_element_interactions -->
      <div
        class="m3-seek m3-seek-fullscreen relative flex min-w-0 flex-1 items-center {cinema
          ? 'on-art'
          : ''}"
        style="--pct:{pct}%"
        onpointermove={(e) => {
          const r = e.currentTarget.getBoundingClientRect();
          if (r.width > 0) {
            seekHover = Math.max(
              0,
              Math.min(100, ((e.clientX - r.left) / r.width) * 100),
            );
          }
        }}
        onpointerleave={() => (seekHover = null)}
      >
        {#if bubbleTime !== null && bubblePct !== null}
          <div
            class="pointer-events-none absolute -top-7 -translate-x-1/2 rounded-md border border-transparent bg-popover px-1.5 py-0.5 text-[10px] font-medium text-popover-foreground shadow-sm"
            style="left:{bubblePct}%"
          >
            {formatClock(bubbleTime)}
          </div>
        {/if}
        <PlayerSeekbar
          value={shownPosition}
          max={shownDuration || 0}
          oninput={(val) => {
            seeking = true;
            seekDrag = val * playback.speed;
          }}
          onchange={(val) => {
            seeking = false;
            const v = val * playback.speed;
            playback.position = v;
            seekDrag = null;
            api.seek(v);
          }}
          ariaLabel={t("player.seek")}
        />
      </div>
      <span class="w-[3.4em] flex-none text-left whitespace-nowrap">
        {formatClock(shownDuration)}
      </span>
      {#if appearance.showCodecOnPlayer && playback.now?.codec}
        <span
          class="ml-1 shrink-0 rounded border border-transparent bg-white/10 px-1.5 py-0.5 font-mono text-[10px] font-bold tracking-wider text-white/80 uppercase"
        >
          {playback.now.codec}
        </span>
      {/if}
    </div>
  {/if}
{/snippet}

{#snippet transportRow()}
  <div class="relative flex w-full items-center justify-center">
    <!-- Left secondary actions (Menu + Song/Video) -->
    <div class="absolute left-0 inset-y-0 flex items-center gap-1">
      {#if currentSong}
        <TrackMenu
          song={currentSong}
          linksOnly
          playlistId={playback.queue.sourceId}
          queueIndex={playback.queue.currentIndex}
          onAdd={() => openAddToPlaylist(currentSong!)}
          triggerClass="flex size-8 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
        />
      {/if}
      {#if canSwitch()}
        <div class="flex rounded-full bg-foreground/[0.07] p-0.5" role="group">
          {@render mode(false, t("player.song"))}
          {@render mode(true, t("player.video"))}
        </div>
      {/if}
    </div>

    <!-- Centered 5-button Transport -->
    <div class="flex items-center gap-2">
      {#if episode}
        <SpeedPicker
          class="flex h-8 min-w-8 items-center justify-center rounded-full px-1 text-xs transition-colors hover:bg-foreground/10 aria-expanded:bg-foreground/10"
        />
      {:else}
        <button
          type="button"
          data-circle
          onclick={() => api.toggleShuffle()}
          class="flex size-8 cursor-pointer items-center justify-center rounded-full transition-colors hover:bg-foreground/10 {shuffleOn
            ? 'text-primary'
            : 'text-muted-foreground hover:text-foreground'}"
          aria-label={t("player.shuffle")}
          aria-pressed={shuffleOn}
        >
          <HugeiconsIcon icon={ShuffleIcon} class="size-4" />
        </button>
      {/if}
      <button
        type="button"
        onclick={() => api.prevTrack()}
        class="flex size-8 cursor-pointer items-center justify-center rounded-full text-foreground/90 transition-colors hover:bg-foreground/10 hover:text-foreground"
        aria-label={t("player.previous")}
      >
        <HugeiconsIcon icon={PreviousIcon} class="size-5" />
      </button>
      {#if episode}
        <button
          type="button"
          onclick={() => skipBy(-SKIP_SECS)}
          class="flex size-8 cursor-pointer items-center justify-center rounded-full text-foreground/90 transition-colors hover:bg-foreground/10 hover:text-foreground"
          aria-label={t("player.skip_back", { seconds: SKIP_SECS })}
        >
          <HugeiconsIcon icon={GoBackward15SecIcon} class="size-4" />
        </button>
      {/if}
      <CookiePlayButton
        size="md"
        playing={!playback.paused}
        onclick={() => api.togglePause()}
        label={playback.paused ? t("player.play") : t("player.pause")}
        class="mx-0.5 shadow-md hover:brightness-105"
      />
      {#if episode}
        <button
          type="button"
          onclick={() => skipBy(SKIP_SECS)}
          class="flex size-8 cursor-pointer items-center justify-center rounded-full text-foreground/90 transition-colors hover:bg-foreground/10 hover:text-foreground"
          aria-label={t("player.skip_forward", { seconds: SKIP_SECS })}
        >
          <HugeiconsIcon icon={GoForward15SecIcon} class="size-4" />
        </button>
      {/if}
      <button
        type="button"
        onclick={() => api.nextTrack()}
        class="flex size-8 cursor-pointer items-center justify-center rounded-full text-foreground/90 transition-colors hover:bg-foreground/10 hover:text-foreground"
        aria-label={t("player.next")}
      >
        <HugeiconsIcon icon={NextIcon} class="size-5" />
      </button>
      <button
        type="button"
        data-circle
        onclick={cycleRepeat}
        class="flex size-8 cursor-pointer items-center justify-center rounded-full transition-colors hover:bg-foreground/10 {repeat !==
        'off'
          ? 'text-primary'
          : 'text-muted-foreground hover:text-foreground'}"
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
        <HugeiconsIcon
          icon={RepeatIcon}
          altIcon={RepeatOne01Icon}
          showAlt={repeat === "one"}
          class="size-4"
        />
      </button>
    </div>

    <!-- Right Volume (Fullscreen vertical hover/scroll popover) + Cinema -->
    <div class="absolute right-0 inset-y-0 flex items-center gap-1">
      <!-- svelte-ignore a11y_no_static_element_interactions -->
      <div class="relative flex items-center" onwheel={wheelVolume}>
        <div
          onpointerenter={() => (overVolBtn = true)}
          onpointerleave={() => (overVolBtn = false)}
        >
          <button
            type="button"
            data-circle
            class="flex size-8 cursor-pointer items-center justify-center rounded-full transition-colors hover:bg-foreground/10 {volumeOpen
              ? 'text-foreground'
              : 'text-muted-foreground hover:text-foreground'}"
            onclick={toggleMute}
            aria-label={playback.volume === 0
              ? t("player.unmute")
              : t("player.mute")}
          >
            <HugeiconsIcon
              icon={VolumeHighIcon}
              altIcon={VolumeMute02Icon}
              showAlt={playback.volume === 0}
              class="size-4"
            />
          </button>
        </div>

        {#if volumeOpen}
          <div
            onpointerenter={() => (overVolZone = true)}
            onpointerleave={() => (overVolZone = false)}
            class="absolute bottom-0 left-1/2 z-30 flex -translate-x-1/2 justify-center"
            style="padding:{VOLUME_ZONE_PX}px {VOLUME_ZONE_PX}px 36px {VOLUME_ZONE_PX}px;"
          >
            <div
              onpointerenter={() => (overVolPanel = true)}
              onpointerleave={() => (overVolPanel = false)}
              class="relative flex flex-col items-center rounded-[var(--radius)] border border-transparent bg-popover/90 px-2 py-2.5 shadow-lg"
            >
              {#if overVolPanel || volHeld}
                <div
                  class="pointer-events-none absolute -top-6 rounded border border-transparent bg-popover px-1.5 py-0.5 text-[10px] font-medium tabular-nums text-popover-foreground shadow-xs"
                >
                  {Math.round(playback.volume)}%
                </div>
              {/if}
              <div
                class="flex items-center justify-center"
                style="height:{VOLUME_RISE_PX}px;width:24px;"
              >
                <input
                  type="range"
                  class="range h-1.5 cursor-pointer {cinema ? 'on-art' : ''}"
                  style="width:{VOLUME_RISE_PX}px;transform:rotate(-90deg);--pct:{playback.volume}%"
                  min="0"
                  max="100"
                  value={playback.volume}
                  onpointerdown={() => (volHeld = true)}
                  onpointerup={() => (volHeld = false)}
                  oninput={(e) => dragVolume(Number(e.currentTarget.value))}
                  onchange={(e) => {
                    volHeld = false;
                    commitVolume(Number(e.currentTarget.value));
                  }}
                  aria-label={t("player.volume")}
                  aria-valuetext="{Math.round(playback.volume)}%"
                />
              </div>
            </div>
          </div>
        {/if}
      </div>

      {#if showVideo()}
        <button
          type="button"
          data-circle
          onclick={toggleCinema}
          class="flex size-8 shrink-0 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
          aria-label={cinema
            ? t("player.exit_fullscreen_video")
            : t("player.fullscreen_video")}
          title="{cinema
            ? t('player.exit_fullscreen_video')
            : t('player.fullscreen_video')} (F)"
        >
          <HugeiconsIcon
            icon={FullScreenIcon}
            altIcon={ArrowShrinkIcon}
            showAlt={cinema}
            class="size-4"
          />
        </button>
      {/if}
    </div>
  </div>
{/snippet}

{#snippet mode(on: boolean, label: string)}
  <button
    type="button"
    onclick={() => pickVersion(on)}
    aria-pressed={videoSide() === on}
    class="cursor-pointer rounded-full px-2.5 py-0.5 text-xs font-medium transition-colors {videoSide() ===
    on
      ? 'bg-background text-foreground shadow-sm'
      : 'text-muted-foreground hover:text-foreground'}"
  >
    {label}
  </button>
{/snippet}

{#snippet compactStrip()}
  <div class="flex w-full min-w-0 items-center gap-3">
    <button
      type="button"
      onclick={toggle}
      class="shrink-0 cursor-pointer"
      aria-label={t("a11y.play_pause")}
    >
      {#if srcs[2] || src}
        <img
          src={srcs[2] || src}
          alt=""
          class="size-11 rounded-lg bg-muted object-cover ring-1 ring-border/20"
        />
      {:else}
        <div
          class="flex size-11 items-center justify-center rounded-lg bg-muted"
        >
          <LogoMark class="size-5 opacity-40" />
        </div>
      {/if}
    </button>
    <div class="flex min-w-0 flex-1 flex-col justify-center">
      <div class="flex min-w-0 items-center gap-2">
        <button
          type="button"
          onclick={() => albumId && goto(`/album/${albumId}`)}
          class="min-w-0 truncate text-sm font-semibold text-foreground {albumId
            ? 'cursor-pointer hover:underline'
            : ''}"
        >
          {playback.now?.title ?? ""}
        </button>
        {#if playback.now && !local}
          <button
            type="button"
            data-circle
            onclick={toggleLike}
            class="flex size-7 shrink-0 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
            style="opacity:{1 - hide};"
            aria-label={t("common.like")}
            aria-pressed={playback.liked}
          >
            <HugeiconsIcon
              icon={FavouriteIcon}
              class="size-3.5 {playback.liked
                ? 'fill-current text-primary'
                : ''}"
            />
          </button>
        {/if}
      </div>
      <div class="truncate text-xs text-muted-foreground">
        <ArtistLine text={playback.now?.artists ?? ""} />
      </div>
    </div>
  </div>
{/snippet}
