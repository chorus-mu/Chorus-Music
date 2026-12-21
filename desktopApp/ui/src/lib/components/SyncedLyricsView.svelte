<script module lang="ts">
  const KEYS = {
    romanized: "lyrics_romanized_v2",
    translated: "lyrics_translated",
  } as const;
  type Pref = keyof typeof KEYS;
  const DEFAULTS: Record<Pref, boolean> = { romanized: true, translated: true };
  const SIZE_KEY = "lyrics_size";
  const SIZES = [0.85, 1, 1.15, 1.3, 1.5];

  function loadSize(): number {
    try {
      const v = Number(localStorage.getItem(SIZE_KEY));
      return SIZES.includes(v) ? v : 1;
    } catch {
      return 1;
    }
  }

  const size = $state({ value: loadSize() });

  function nudgeSize(delta: number) {
    const next = SIZES[SIZES.indexOf(size.value) + delta];
    if (next === undefined) return;
    size.value = next;
    try {
      localStorage.setItem(SIZE_KEY, String(next));
    } catch {
      // Private storage: still applies for this session.
    }
  }

  function load(pref: Pref): boolean {
    try {
      const v = localStorage.getItem(KEYS[pref]);
      return v === null ? DEFAULTS[pref] : v === "1";
    } catch {
      return DEFAULTS[pref];
    }
  }

  export const prefs = $state({
    romanized: load("romanized"),
    translated: load("translated"),
  });
  window.addEventListener("storage", (e) => {
    for (const pref of Object.keys(KEYS) as Pref[])
      if (e.key === KEYS[pref]) prefs[pref] = load(pref);
    if (e.key === SIZE_KEY) size.value = loadSize();
  });

  export function toggle(pref: Pref) {
    prefs[pref] = !prefs[pref];
    try {
      localStorage.setItem(KEYS[pref], prefs[pref] ? "1" : "0");
    } catch {
      // Private storage: still works for this session.
    }
  }
</script>

<script lang="ts">
  // Exact port of Android's SyncedLyricsView.kt + LyricLine.kt:
  // - Deterministic CubicBezierEasing(0.41, 0, 0.12, 0.99) staggered scroll tween
  // - Calm wordLift (LIFT_FLOOR=0.25 on short words, smooth 2px peak only on held >=900ms words)
  // - Per-character GrowingWord wave (scale, horizontal shift, rise, bloom halo) ONLY on held vocals
  // - Exact alpha/blur falloff arrays, duet lanes, backing vocals, 3-dot gap swell
  // - Preserves desktop bottom dock (LyricsSourcePicker, Translate, Romanize, KaraokeButton, Text Size)
  import { untrack } from "svelte";
  import { MediaQuery } from "svelte/reactivity";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    Globe02Icon,
    MinusSignIcon,
    PlusSignIcon,
    Search01Icon,
    TextFontIcon,
    TranslateIcon,
  } from "@hugeicons/core-free-icons";
  import * as api from "$lib/api";
  import { playback, toast } from "$lib/player.svelte";
  import { currentLocale, t } from "$lib/i18n.svelte";
  import { appearance } from "$lib/theme.svelte";
  import * as Popover from "$lib/components/ui/popover";
  import LyricsSourcePicker from "./LyricsSourcePicker.svelte";
  import KaraokeButton from "./KaraokeButton.svelte";
  import { link } from "$lib/link.svelte";
  import { voices } from "$lib/lyricvoices";
  import { durationSecs, lyricsFor, setNowLyrics } from "$lib/nowlyrics.svelte";
  import { fade, slide } from "svelte/transition";
  import {
    GrowingWord,
    LyricClock,
    canWordGrow,
    convertLrcToWordLines,
    convertPlainTextToLines,
    projectSubLineWords,
    withInstrumentalGaps,
    wordFall,
    wordLift,
  } from "$lib/lyrics-engine";
  import { lyricsFrameScale } from "$lib/animations";

  const UNSUNG_ALPHA = 0.45;
  const GLOW_ALPHA = 0.62;
  const GLOW_RADIUS_PX = 6;
  const GLOW_ROOM_PX = 10;
  const WORD_RISE_PX = 2;
  const DUET_LANE_PX = 44;

  const BACKING_OPEN_MS = 320;
  const BACKING_CLOSE_MS = 450;
  const BACKING_LEAD_MS = 340;
  const BACKING_ALPHA = 0.72;

  const GAP_DOTS = 3;
  const GAP_DOT_SIZE_PX = 13;
  const GAP_DOT_GAP_PX = 5;
  const GAP_DOT_REST = 0.25;

  const LINE_FALLOFF_ALPHA = [1, 0.74, 0.6, 0.48, 0.4, 0.34];
  const LINE_FALLOFF_BLUR_PX = [0, 1, 1, 1.7, 2.4];
  const BROWSING_ALPHA = 0.8;
  const INACTIVE_SCALE = 0.98;

  const SCROLL_LEAD_MIN_MS = 350;
  const SCROLL_LEAD_MAX_MS = 500;
  const LYRIC_EASING_CSS = "cubic-bezier(0.41, 0, 0.12, 0.99)";
  const LYRIC_SETTLE_MS = 400;
  const STAGGER_STEPS = 3;
  const STAGGER_FRACTION = 0.06;

  const SUB_LYRIC_OPEN_MS = 460;
  const SUB_LYRIC_CLOSE_MS = 260;

  function revealBelow(node: Element, { duration }: { duration: number }) {
    const h = (node as HTMLElement).offsetHeight;
    return {
      duration,
      css: (u: number) => {
        const p = lyricEase(u);
        const y = -h * (1 - p) * 0.6;
        const opacity = p * p;
        return `height:${(h * p).toFixed(2)}px;overflow:hidden;transform:translate3d(0,${y.toFixed(2)}px,0);opacity:${opacity.toFixed(3)};`;
      },
    };
  }

  // BitChord gapSwell: height 0->full + scale 0.76->1.0 anchored left center.
  function gapSwell(node: Element, { duration }: { duration: number }) {
    const h = (node as HTMLElement).offsetHeight;
    return {
      duration,
      css: (u: number) => {
        const p = lyricEase(u);
        const scale = 0.76 + 0.24 * p;
        return `height:${(h * p).toFixed(2)}px;overflow:hidden;opacity:${p.toFixed(3)};transform:scale(${scale.toFixed(3)});transform-origin:left center;`;
      },
    };
  }

  function cubicBezier(p1x: number, p1y: number, p2x: number, p2y: number, x: number): number {
    if (x <= 0) return 0;
    if (x >= 1) return 1;
    let t = x;
    for (let i = 0; i < 6; i++) {
      const inv = 1 - t;
      const bx = 3 * inv * inv * t * p1x + 3 * inv * t * t * p2x + t * t * t;
      const dx = 3 * inv * inv * p1x + 6 * inv * t * (p2x - p1x) + 3 * t * t * (1 - p2x);
      if (Math.abs(dx) < 1e-6) break;
      t = Math.min(1, Math.max(0, t - (bx - x) / dx));
    }
    const inv = 1 - t;
    return 3 * inv * inv * t * p1y + 3 * inv * t * t * p2y + t * t * t;
  }
  const lyricEase = (x: number) => cubicBezier(0.41, 0.0, 0.12, 0.99, x);

  let {
    expanded = false,
    compact = false,
    calm = false,
    controlsHide = 0,
    visible = true,
    missing = $bindable(false),
    preview,
  }: {
    expanded?: boolean;
    compact?: boolean;
    calm?: boolean;
    controlsHide?: number;
    visible?: boolean;
    missing?: boolean;
    preview?: api.Lyrics;
  } = $props();

  let lyrics = $state<api.Lyrics | null>(null);
  let loading = $state(true);
  let scroller: HTMLElement | undefined = $state();
  let dockEl = $state<HTMLElement | null>(null);

  let liveTranslations = $state<(string | null)[] | null>(null);
  let liveTranslationKey = $state("");
  let translating = $state(false);
  let translationSameLang = $state(false);

  let particlePulse = $state(0);
  let lastSubModeKey = "";

  const canRomanize = $derived(
    appearance.romanizationEnabled && !!lyrics?.lines.some((l) => l.romanized),
  );
  const showRomanized = $derived(canRomanize && prefs.romanized);
  const canTranslate = $derived(
    !!lyrics &&
      !lyrics.instrumental &&
      lyrics.lines.some((l) => l.text.trim().length > 0),
  );
  const hasNativeTranslation = $derived(
    !!lyrics?.lines.some((l) => l.translation),
  );
  const showTranslation = $derived(
    canTranslate && prefs.translated && !translationSameLang,
  );

  $effect(() => {
    const modeKey = `${showTranslation ? "t" : ""}${showRomanized ? "r" : ""}`;
    if (lastSubModeKey && modeKey !== lastSubModeKey) {
      particlePulse++;
    }
    lastSubModeKey = modeKey;
  });

  $effect(() => {
    if (!lyrics || lyrics.instrumental || !prefs.translated || hasNativeTranslation) {
      return;
    }
    const reqKey = `${requested}:${lyrics.provider}:${currentLocale.id}`;
    if (liveTranslationKey === reqKey) return;
    const rawTexts = lyrics.lines.map((l) => l.text);
    if (!rawTexts.some((t) => t.trim())) return;
    liveTranslationKey = reqKey;
    translating = true;
    translationSameLang = false;
    api
      .translateLyrics(rawTexts, currentLocale.id)
      .then((res) => {
        if (liveTranslationKey !== reqKey) return;
        if (res.same_language) {
          translationSameLang = true;
          liveTranslations = null;
        } else {
          liveTranslations = res.lines;
        }
      })
      .catch(() => {})
      .finally(() => {
        if (liveTranslationKey === reqKey) translating = false;
      });
  });

  const convertedPlain = $derived.by((): api.LyricLine[] | null => {
    if (!lyrics || lyrics.synced || lyrics.instrumental || !lyrics.lines.length)
      return null;
    if (!appearance.lyricsConvertedSynced && !appearance.lyricsConvertedSyllable)
      return null;
    const durMs = (playback.duration > 0 ? playback.duration : 180) * 1000;
    return convertPlainTextToLines(
      lyrics.lines,
      durMs,
      appearance.lyricsConvertedSyllable,
      appearance.neuralVocalAlignment,
    );
  });
  const isSynced = $derived(!!lyrics?.synced || !!convertedPlain);
  const viewLines = $derived.by((): api.LyricLine[] => {
    const raw = lyrics?.lines ?? [];
    const mergedRaw = raw.map((l, idx) => ({
      ...l,
      translation: l.translation ?? liveTranslations?.[idx] ?? undefined,
    }));
    const base = convertedPlain
      ? convertedPlain.map((l, idx) => ({
          ...l,
          translation: l.translation ?? liveTranslations?.[idx] ?? undefined,
        }))
      : lyrics?.synced && appearance.lyricsConvertedSyllable
        ? convertLrcToWordLines(mergedRaw, appearance.neuralVocalAlignment)
        : mergedRaw;
    return isSynced && !preview ? withInstrumentalGaps(base) : base;
  });
  const voice = $derived(isSynced ? voices(viewLines) : null);
  const duet = $derived(!!voice?.some((v) => v.far));
  const reducedMotion = new MediaQuery("prefers-reduced-motion: reduce");
  const canResize = $derived(!!lyrics && !lyrics.instrumental);
  const sizeLabel = $derived(
    new Intl.NumberFormat(currentLocale.id, { style: "percent" }).format(
      size.value,
    ),
  );
  const sizeChanged = $derived(size.value !== 1);
  const offsetMs = $derived(lyrics?.offset_ms ?? 0);
  let pickerOpen = $state(false);

  const track = $derived.by((): api.LyricsTrack | null => {
    const now = playback.now;
    if (!now) return null;
    return {
      videoId: now.videoId,
      title: now.title,
      artists: now.artists,
      album: now.album ?? undefined,
      duration:
        durationSecs(now.duration) ??
        (playback.duration > 0 ? playback.duration : undefined),
    };
  });

  function onPicked(l: api.Lyrics | null, videoId: string) {
    if (requested !== videoId) return;
    lyrics = l;
    missing = !l || l.instrumental;
    hasScrolled = false;
    lastScrolledIndex = -1;
    setNowLyrics(videoId, l);
  }

  let requested = "";
  const ask = (now: NonNullable<typeof playback.now>) =>
    lyricsFor(now).then((l) => (setNowLyrics(now.videoId, l), l));

  let sheetEl: HTMLElement | undefined = $state();
  let frameScale = $state(1);

  $effect(() => {
    if (!expanded) {
      frameScale = 1;
      return;
    }
    const update = () => {
      frameScale = lyricsFrameScale(window.innerWidth, window.innerHeight);
    };
    update();
    window.addEventListener("resize", update);
    return () => window.removeEventListener("resize", update);
  });

  function playResolveAnim() {
    if (!sheetEl || reducedMotion.current) return;
    sheetEl.animate(
      [
        { opacity: 0.5, filter: "blur(0.2em)" },
        { opacity: 1, filter: "blur(0px)" },
      ],
      { duration: 200, easing: "cubic-bezier(0.4, 0, 0.2, 1)" },
    );
  }

  $effect(() => {
    if (preview) return;
    const sub = api.onLyricsUpdated((id) => {
      const now = playback.now;
      if (!now || now.videoId !== id || requested !== id) return;
      const hadSheet = !!lyrics;
      ask(now)
        .then((l) => {
          if (requested !== id) return;
          lyrics = l;
          missing = !l || l.instrumental;
          if (hadSheet && l?.synced) {
            requestAnimationFrame(playResolveAnim);
          }
        })
        .catch(() => {});
    });
    return () => void sub.then((u) => u());
  });

  $effect(() => {
    if (preview) {
      requested = "";
      lyrics = preview;
      loading = false;
      return;
    }
    const now = playback.now;
    if (!now) {
      requested = "";
      lyrics = null;
      loading = false;
      return;
    }
    if (now.videoId === requested) return;
    const id = (requested = now.videoId);
    loading = true;
    lyrics = null;
    liveTranslations = null;
    liveTranslationKey = "";
    translationSameLang = false;
    ask(now)
      .then((l) => {
        if (requested !== id) return;
        lyrics = l;
        missing = !l || l.instrumental;
        loading = false;
        hasScrolled = false;
        lastScrolledIndex = -1;
      })
      .catch(() => {
        if (requested !== id) return;
        missing = true;
        loading = false;
      });
  });

  function lineAt(ms: number): number {
    if (!isSynced) return -1;
    let i = -1;
    for (let j = 0; j < viewLines.length; j++) {
      const t = viewLines[j].time_ms;
      if (t === undefined) continue;
      if (t > ms) break;
      i = j;
    }
    return i;
  }

  function computeScrollLead(lines: api.LyricLine[], ms: number): number {
    const current = lineAt(ms);
    if (current < 0) return SCROLL_LEAD_MIN_MS;
    const next = lines[current + 1];
    if (!next || next.time_ms === undefined) return SCROLL_LEAD_MIN_MS;
    const curEnd = lines[current].end_time_ms ?? lines[current].time_ms ?? ms;
    const gap = next.time_ms - curEnd;
    return Math.min(SCROLL_LEAD_MAX_MS, Math.max(SCROLL_LEAD_MIN_MS, gap));
  }

  const activeIndex = $derived.by(() => lineAt(posMs));
  const lingering = $derived.by(() => {
    if (!voice) return -1;
    for (let j = activeIndex - 1; j >= Math.max(0, activeIndex - 3); j--) {
      if (posMs < voice[j].until) return j;
    }
    return -1;
  });
  const scrollIndex = $derived.by(() => {
    if (!isSynced) return -1;
    return lineAt(posMs + computeScrollLead(viewLines, posMs));
  });

  let userScrollUntil = 0;
  let hasScrolled = false;
  let browsing = $state(false);
  let scrollHoldTimer: ReturnType<typeof setTimeout> | undefined;
  let scrollRaf = 0;

  function stopScrollTween() {
    if (scrollRaf) {
      cancelAnimationFrame(scrollRaf);
      scrollRaf = 0;
    }
    if (scroller) {
      scroller.querySelectorAll<HTMLElement>("[data-line]").forEach((row) => {
        row.style.transform = "";
      });
    }
  }

  function onUserScroll() {
    stopScrollTween();
    userScrollUntil = Date.now() + 1800;
    browsing = true;
    clearTimeout(scrollHoldTimer);
    scrollHoldTimer = setTimeout(() => (browsing = false), 1800);
  }

  let wasLayout: string | undefined;
  let lastScrolledIndex = -1;

  $effect(() => {
    const i = scrollIndex;
    const layout = `${visible} ${expanded} ${showRomanized} ${showTranslation} ${size.value}`;
    if (layout !== wasLayout) {
      wasLayout = layout;
      hasScrolled = false;
      lastScrolledIndex = -1;
      userScrollUntil = 0;
    }
    if (!visible || i < 0 || !scroller || Date.now() < userScrollUntil) return;
    if (hasScrolled && i === lastScrolledIndex) return;
    lastScrolledIndex = i;
    const box = scroller;
    const smooth = hasScrolled;
    hasScrolled = true;
    untrack(() => glideAndroid(box, i, smooth));
  });

  // Exact Android SyncedLyricsView.kt staggered scroll tween (visible-only rows, compositor-safe)
  function glideAndroid(box: HTMLElement, focusIdx: number, smooth: boolean) {
    const rows = Array.from(box.querySelectorAll<HTMLElement>("[data-line]"));
    const targetRow = box.querySelector<HTMLElement>(`[data-line="${focusIdx}"]`);
    if (!targetRow) return;
    const maxScroll = Math.max(0, box.scrollHeight - box.clientHeight);
    const focusTopPad = expanded ? 48 : 24;
    const to = Math.max(0, Math.min(maxScroll, targetRow.offsetTop - focusTopPad));
    const from = box.scrollTop;
    const delta = to - from;
    if (Math.abs(delta) < 1) return;

    if (!smooth || reducedMotion.current) {
      stopScrollTween();
      box.scrollTo({ top: to, behavior: "instant" });
      return;
    }

    stopScrollTween();
    const durationMs = Math.min(
      SCROLL_LEAD_MAX_MS,
      Math.max(LYRIC_SETTLE_MS, computeScrollLead(viewLines, posMs)),
    );
    const spanMs = durationMs * (1 + STAGGER_FRACTION * STAGGER_STEPS);
    const startTime = performance.now();
    const vh = box.clientHeight;
    const minTop = Math.min(from, to) - 120;
    const maxBottom = Math.max(from, to) + vh + 120;
    const activeRows = rows.filter((r) => {
      const top = r.offsetTop;
      return top + r.offsetHeight >= minTop && top <= maxBottom;
    });

    scrollRaf = requestAnimationFrame(function tick(now) {
      const elapsed = now - startTime;
      const tMain = Math.min(1, Math.max(0, elapsed / durationMs));
      const mainEase = lyricEase(tMain);
      box.scrollTop = from + delta * mainEase;

      for (const row of activeRows) {
        const idx = Number(row.dataset.line);
        const behind = delta >= 0 ? idx - focusIdx : focusIdx - idx;
        const clampedBehind = Math.min(STAGGER_STEPS, Math.max(0, behind));
        if (clampedBehind === 0) {
          if (row.style.transform) row.style.transform = "";
          continue;
        }
        const staggerDelay = clampedBehind * STAGGER_FRACTION * durationMs;
        const tLag = Math.min(1, Math.max(0, (elapsed - staggerDelay) / durationMs));
        const shift = delta * (mainEase - lyricEase(tLag));
        row.style.transform = Math.abs(shift) > 0.25 ? `translate3d(0,${shift.toFixed(2)}px,0)` : "";
      }

      if (elapsed >= spanMs) {
        box.scrollTop = to;
        stopScrollTween();
        return;
      }
      scrollRaf = requestAnimationFrame(tick);
    });
  }

  const lyricClock = new LyricClock();
  let clockDiscontinuity = 0;
  let lastClockTrack = "";
  let lastSamplePos = -1;
  let pendingSeekTargetMs: number | null = null;
  let pendingSeekUntil = 0;

  function seekTo(line: api.LyricLine) {
    if (line.time_ms === undefined) return;
    const secs = Math.max(0, (line.time_ms + offsetMs) / 1000);
    pendingSeekTargetMs = line.time_ms;
    pendingSeekUntil = performance.now() + 450;
    clockDiscontinuity++;
    playback.position = secs;
    userScrollUntil = 0;
    browsing = false;
    api.seek(secs);
  }

  let interpolatedPosSecs = $state(playback.position);

  const needsFrameClock = $derived(
    visible &&
      isSynced &&
      (viewLines.some(
        (l) =>
          (l.words?.length ?? 0) > 0 ||
          (showRomanized && (l.romanized_words?.length ?? 0) > 0),
      ) ||
        appearance.lyricsConvertedSyllable ||
        (activeIndex >= 0 && !viewLines[activeIndex]?.text.trim())),
  );

  $effect(() => {
    const trackId = playback.now?.videoId ?? "";
    if (trackId !== lastClockTrack) {
      lastClockTrack = trackId;
      lyricClock.reset();
      clockDiscontinuity++;
      lastSamplePos = -1;
      pendingSeekTargetMs = null;
    }
    const pos = playback.position;
    const nowMs = performance.now();
    if (pendingSeekTargetMs !== null) {
      const rawMs = pos * 1000 - offsetMs;
      if (rawMs >= pendingSeekTargetMs - 40 || nowMs >= pendingSeekUntil) {
        pendingSeekTargetMs = null;
      } else {
        interpolatedPosSecs = (pendingSeekTargetMs + offsetMs) / 1000;
        return;
      }
    }
    if (lastSamplePos >= 0 && (Math.abs(pos - lastSamplePos) > 1.0 || pos < lastSamplePos - 0.05)) {
      clockDiscontinuity++;
    }
    lastSamplePos = pos;
    lyricClock.sample(pos * 1000, nowMs, !playback.paused, playback.speed, clockDiscontinuity);
    interpolatedPosSecs = lyricClock.advance(nowMs) / 1000;
    if (playback.paused || !needsFrameClock) {
      return;
    }
    let frameId = requestAnimationFrame(function tick() {
      interpolatedPosSecs = lyricClock.advance(performance.now()) / 1000;
      frameId = requestAnimationFrame(tick);
    });
    return () => cancelAnimationFrame(frameId);
  });

  const posMs = $derived(interpolatedPosSecs * 1000 - offsetMs);

  function getWordProgress(word: api.LyricWord, currentMs: number): number {
    if (currentMs <= word.start_ms) return 0;
    if (currentMs >= word.end_ms) return 1;
    const dur = word.end_ms - word.start_ms;
    return dur <= 0 ? 1 : (currentMs - word.start_ms) / dur;
  }

  // Held-note glow (Android GrowingWord): richer bloom on held vocals, ultra-minimal lift (~1.2px)
  // that settles and STAYS in place (GROW_REST = 1f) with zero bouncing.
  // Only applied to native word-by-word lines, never line-synced/converted lines.
  const HELD_GLOW_ALPHA = 0.82;
  const MINIMAL_RISE_PX = 1.2;

  function getHeldGlowStyle(
    word: api.LyricWord,
    currentMs: number,
    isPastLine: boolean,
    nativeWordLine: boolean,
  ): string {
    const dim = `color-mix(in oklab, var(--foreground) ${Math.round(UNSUNG_ALPHA * 100)}%, transparent)`;
    const lit = "var(--foreground)";
    if (isPastLine) {
      return `background-image:linear-gradient(90deg,${lit},${lit});`;
    }
    const p = getWordProgress(word, currentMs);
    const bg =
      p <= 0
        ? `linear-gradient(90deg,${dim},${dim})`
        : p >= 1
          ? `linear-gradient(90deg,${lit},${lit})`
          : `linear-gradient(90deg,${lit} ${Math.max(0, p * 100 - 16).toFixed(1)}%,${dim} ${Math.min(100, p * 100 + 16).toFixed(1)}%)`;

    if (!nativeWordLine || reducedMotion.current) {
      return `background-image:${bg};`;
    }

    const span = Math.max(1, word.end_ms - word.start_ms);
    const isHeld = span >= 550;
    const gw = isHeld ? getGrowingWord(word) : null;

    if (!gw || currentMs < gw.startMs) {
      return `background-image:${bg};`;
    }

    // Minimal lift that glides up gently and stays at rest (no bounce back down).
    const riseProgress = Math.min(1, Math.max(0, (currentMs - gw.startMs) / Math.min(420, span)));
    const smoothRise = riseProgress * riseProgress * (3 - 2 * riseProgress);
    const dy = -MINIMAL_RISE_PX * smoothRise;

    // Bloom peaks smoothly while the note is held, then gently fades.
    let bloom = 0;
    if (appearance.blurLyrics && currentMs <= gw.restsAtMs) {
      const elapsed = currentMs - gw.startMs;
      const phase = Math.min(1, Math.max(0, elapsed / (span * 1.45)));
      if (phase < 0.25) {
        const t = phase / 0.25;
        bloom = t * t * (3 - 2 * t);
      } else if (phase < 0.45) {
        bloom = 1;
      } else {
        const t = (phase - 0.45) / 0.55;
        bloom = 1 - t * t * (3 - 2 * t);
      }
      const strength = Math.min(1, (span - 450) / 900);
      bloom *= Math.max(0.45, strength) * HELD_GLOW_ALPHA;
    }

    const glowFilter =
      bloom > 0.03
        ? `filter:drop-shadow(0 0 ${(GLOW_RADIUS_PX * 1.9).toFixed(1)}px color-mix(in oklab, var(--foreground) ${Math.round(bloom * 100)}%, transparent)) drop-shadow(0 0 ${(GLOW_RADIUS_PX * 3.2).toFixed(1)}px color-mix(in oklab, var(--foreground) ${Math.round(bloom * 52)}%, transparent));`
        : "";
    return `background-image:${bg};transform:translate3d(0,${dy.toFixed(2)}px,0);${glowFilter}`;
  }

  // Exact Android GrowingWord per-character style (compositor-safe transform + opacity halo, no per-frame drop-shadow!).
  function getGrowingCharParts(
    gw: GrowingWord,
    charIndex: number,
    word: api.LyricWord,
    currentMs: number,
    isPastLine: boolean,
  ): { style: string; bloomOpacity: number } {
    const g = gw.sample(charIndex, currentMs);
    const fall = wordFall(word, currentMs);
    const dxEm = reducedMotion.current ? 0 : g.shiftEm;
    const dyPx = reducedMotion.current ? 0 : -g.rise * WORD_RISE_PX * fall;
    const scale = reducedMotion.current ? 1 : g.scale;
    const lit = "var(--foreground)";
    const dim = `color-mix(in oklab, var(--foreground) ${Math.round(UNSUNG_ALPHA * 100)}%, transparent)`;

    const charStart = gw.startMs + ((gw.endMs - gw.startMs) * charIndex) / Math.max(1, gw.chars);
    const charEnd = gw.startMs + ((gw.endMs - gw.startMs) * (charIndex + 1)) / Math.max(1, gw.chars);
    const p = isPastLine ? 1 : Math.min(1, Math.max(0, (currentMs - charStart) / Math.max(1, charEnd - charStart)));
    const bg =
      p >= 1
        ? `linear-gradient(90deg,${lit},${lit})`
        : p <= 0
          ? `linear-gradient(90deg,${dim},${dim})`
          : `linear-gradient(90deg,${lit} ${Math.max(0, p * 100 - 18).toFixed(1)}%,${dim} ${Math.min(100, p * 100 + 18).toFixed(1)}%)`;

    const bloomOpacity = appearance.blurLyrics ? Math.min(1, g.bloom) * GLOW_ALPHA : 0;
    return {
      style: `background-image:${bg};transform:translate3d(${dxEm.toFixed(4)}em,${dyPx.toFixed(2)}px,0) scale(${scale.toFixed(4)});`,
      bloomOpacity,
    };
  }

  // Pre-build GrowingWord instances per word (weak map keyed by word object)
  const growingCache = new WeakMap<api.LyricWord, GrowingWord | null>();
  function getGrowingWord(word: api.LyricWord): GrowingWord | null {
    if (growingCache.has(word)) return growingCache.get(word) ?? null;
    const gw = canWordGrow(word) ? new GrowingWord(word) : null;
    growingCache.set(word, gw);
    return gw;
  }

  function getLineWords(
    line: api.LyricLine,
    index: number,
    text?: string,
  ): api.LyricWord[] {
    if (!text && line.words && line.words.length > 0) return line.words;
    if (text && line.romanized_words && line.romanized_words.length > 0)
      return line.romanized_words;
    if (!appearance.lyricsConvertedSyllable || !lyrics || line.time_ms === undefined) return [];
    const raw = (text ?? line.text).trim();
    if (!raw || raw === "♪") return [];
    const tokens = raw.split(/\s+/).filter(Boolean);
    if (!tokens.length) return [];
    const startMs = line.time_ms;
    let nextMs: number | undefined;
    for (let j = index + 1; j < viewLines.length; j++) {
      const t = viewLines[j].time_ms;
      if (t !== undefined && t > startMs) {
        nextMs = t;
        break;
      }
    }
    const endMs = line.end_time_ms;
    const cueEndMs =
      endMs !== undefined && endMs > startMs
        ? nextMs !== undefined && nextMs > startMs
          ? Math.min(endMs, nextMs)
          : endMs
        : nextMs !== undefined && nextMs > startMs
          ? nextMs
          : startMs + 3500;
    const rawSpan = Math.max(100, cueEndMs - startMs);
    const vocalLead = appearance.neuralVocalAlignment ? Math.min(90, rawSpan * 0.04) : 0;
    const vocalRatio = appearance.neuralVocalAlignment ? 0.84 : 0.88;
    const vocalSpan = Math.min(
      rawSpan - vocalLead,
      Math.min(rawSpan * vocalRatio, Math.max(1000, tokens.length * 400)),
    );
    const weights = tokens.map((w) => {
      const syllables = (w.match(/[aeiouy\u3040-\u30ff\u4e00-\u9fff\uac00-\ud7af]+/gi) ?? []).length;
      const pause = /[,;:.!?]$/.test(w) ? 1.8 : 0;
      return Math.max(2, w.length * 0.75 + syllables * 1.4 + pause);
    });
    const totalWeight = weights.reduce((a, b) => a + b, 0);
    let cursor = startMs + vocalLead;
    return tokens.map((token, idx) => {
      const slice = (weights[idx] / totalWeight) * vocalSpan;
      const wordStart = cursor;
      cursor += slice;
      return {
        text: idx < tokens.length - 1 ? `${token} ` : token,
        start_ms: wordStart,
        end_ms: cursor,
      };
    });
  }

  const lineWordCache = $derived.by(() => {
    if (!isSynced)
      return { main: [] as api.LyricWord[][], rom: [] as api.LyricWord[][] };
    const main = viewLines.map((line, i) => getLineWords(line, i));
    const rom = showRomanized
      ? viewLines.map((line, i) => {
          if (!line.romanized) return [];
          if (line.romanized_words && line.romanized_words.length > 0) {
            return line.romanized_words;
          }
          // Project onto line 1's exact timestamps so Romaji sweeps in lockstep (never faster).
          return main[i].length > 0
            ? projectSubLineWords(main[i], line.romanized)
            : getLineWords(line, i, line.romanized);
        })
      : [];
    return { main, rom };
  });
</script>

<!-- svelte-ignore a11y_no_static_element_interactions -- handlers only detect scroll intent -->
<div
  bind:this={scroller}
  data-lyrics-scroller
  style="font-size:{size.value * frameScale}rem;mask-image:linear-gradient(to bottom, transparent 0px, black 28px, black calc(100% - 28px), transparent 100%);-webkit-mask-image:linear-gradient(to bottom, transparent 0px, black 28px, black calc(100% - 28px), transparent 100%);"
  onwheel={onUserScroll}
  ontouchmove={onUserScroll}
  class="relative min-h-0 flex-1 overflow-y-auto {compact
    ? 'px-2 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden'
    : expanded
      ? 'px-8 pt-4 pb-4'
      : 'px-4 pt-3 pb-2'}"
>
  {#if loading}
    {@const blocks = [
      [0.97, 0.54],
      [0.92, 0.99, 0.41],
      [0.68],
      [0.95, 0.73],
      [0.89, 0.96, 0.37],
    ]}
    <div
      class={expanded ? "mx-auto max-w-3xl pt-4" : "pt-3"}
      style="display:flex;flex-direction:column;gap:{expanded ? 34 : 24}px;padding-left:{GLOW_ROOM_PX}px;padding-right:{GLOW_ROOM_PX}px;"
      aria-label={t("common.loading")}
      aria-busy="true"
    >
      {#each blocks as rows, bIdx (bIdx)}
        <div style="display:flex;flex-direction:column;gap:{expanded ? 14 : 10}px;">
          {#each rows as width, rIdx (rIdx)}
            <div
              class="animate-pulse rounded-lg bg-foreground/12"
              style="width:{Math.round(width * 100)}%;height:{expanded ? 26 : compact ? 14 : 20}px;animation-duration:1400ms;animation-delay:{(bIdx * 120 + rIdx * 60)}ms;"
            ></div>
          {/each}
        </div>
      {/each}
    </div>
  {:else if lyrics?.instrumental}
    <p class="py-8 text-center text-lg text-muted-foreground">
      {t("lyrics.instrumental")} ♪
    </p>
  {:else if lyrics && isSynced}
    <div
      bind:this={sheetEl}
      class={expanded ? "pb-[80vh] mx-auto max-w-3xl" : "pb-[45vh]"}
      style="display:flex;flex-direction:column;gap:{expanded ? 4 : 2}px;"
    >
      {#each viewLines as line, i (i)}
        {@const isActive = i === activeIndex || i === lingering}
        {@const isPast = i < activeIndex}
        {@const words = lineWordCache.main[i] ?? []}
        {@const romWords = lineWordCache.rom[i] ?? []}
        {@const v = voice?.[i]}
        {@const dist = activeIndex >= 0 ? Math.abs(i - activeIndex) : 0}
        {@const falloffAlpha = LINE_FALLOFF_ALPHA[Math.min(LINE_FALLOFF_ALPHA.length - 1, dist)]}
        {@const lineAlpha = !isSynced
          ? 0.95
          : isActive
            ? 1
            : browsing
              ? BROWSING_ALPHA
              : falloffAlpha}
        {@const blurPx =
          !isSynced || !appearance.blurLyrics || browsing || isActive
            ? 0
            : LINE_FALLOFF_BLUR_PX[Math.min(LINE_FALLOFF_BLUR_PX.length - 1, dist)]}
        {@const isGap = !line.text.trim()}
        {@const isNativeWords = !!(lyrics.lines[i]?.words?.length || (line.words?.length && !appearance.lyricsConvertedSyllable))}
        {@const alignEnd = duet && !!v?.far}

        {@const lineScale = !isSynced || isActive || browsing ? 1 : INACTIVE_SCALE}
        {#if isGap}
          {#if isActive}
            {@const gapStart = line.time_ms ?? 0}
            {@const gapEnd = line.end_time_ms ?? viewLines[i + 1]?.time_ms ?? gapStart + 4000}
            {@const gapSpan = Math.max(1, gapEnd - gapStart)}
            {@const through = Math.min(1, Math.max(0, (posMs - gapStart) / gapSpan))}
            <div
              data-line={i}
              in:gapSwell={{ duration: reducedMotion.current ? 0 : 400 }}
              out:gapSwell={{ duration: reducedMotion.current ? 0 : 320 }}
              class="flex items-center py-3"
              aria-label={t("lyrics.instrumental")}
            >
              <span
                class="inline-flex items-center"
                style="gap:{GAP_DOT_GAP_PX}px;padding-left:{GLOW_ROOM_PX}px;"
              >
                {#each Array.from({ length: GAP_DOTS }, (_, dot) => dot) as dot (dot)}
                  {@const lit = Math.min(1, Math.max(0, through * GAP_DOTS - dot))}
                  {@const dotAlpha = GAP_DOT_REST + (1 - GAP_DOT_REST) * lit}
                  {@const dotScale = 0.88 + 0.12 * lit}
                  <span
                    class="inline-block rounded-full bg-foreground transition-[opacity,transform] duration-150"
                    style="width:{GAP_DOT_SIZE_PX}px;height:{GAP_DOT_SIZE_PX}px;opacity:{dotAlpha.toFixed(3)};transform:scale({dotScale.toFixed(3)});"
                  ></span>
                {/each}
              </span>
            </div>
          {/if}
        {:else}
          <button
            data-line={i}
            onclick={() => seekTo(line)}
            style="opacity:{lineAlpha};filter:{blurPx > 0.4 ? `blur(${blurPx}px)` : 'none'};transform-origin:{alignEnd ? 'right' : 'left'} center;scale:{lineScale};will-change:transform,opacity,filter;{duet ? (alignEnd ? `padding:4px 0 4px ${DUET_LANE_PX}px;` : `padding:4px ${DUET_LANE_PX}px 4px 0;`) : 'padding:4px 0;'}font-family:'SF Pro Display',var(--font-heading),sans-serif;letter-spacing:-0.012em;transition:opacity {LYRIC_SETTLE_MS}ms {LYRIC_EASING_CSS}, scale {LYRIC_SETTLE_MS}ms {LYRIC_EASING_CSS}, filter {LYRIC_SETTLE_MS}ms {LYRIC_EASING_CSS};"
            class="block w-full cursor-pointer font-extrabold text-foreground hover:!opacity-100 hover:[filter:none] active:scale-[0.96]
              {alignEnd ? 'text-right' : 'text-left'}
              {expanded
                ? 'text-[2.125em] leading-[1.35]'
                : compact
                  ? 'text-[0.875em] leading-[1.38]'
                  : 'text-[1.45em] leading-[1.36]'}"
          >
            <div style="padding:{GLOW_ROOM_PX}px;">
              {#if v?.runs && words === line.words}
                {#each v.runs as run, r (r)}
                  {#if run.bg}
                    {@const bgStart = (run.words[0]?.start_ms ?? line.time_ms ?? 0) - BACKING_LEAD_MS}
                    {@const bgEnd = run.words[run.words.length - 1]?.end_ms ?? line.end_time_ms ?? bgStart + 2000}
                    {@const bgOpen = posMs >= bgStart && posMs <= bgEnd + BACKING_CLOSE_MS}
                    {#if bgOpen || isActive}
                      <span
                        transition:slide={{ duration: reducedMotion.current ? 0 : BACKING_OPEN_MS }}
                        class="block font-semibold"
                        style="font-size:0.676em;line-height:1.26;opacity:{bgOpen ? BACKING_ALPHA : 0};transform:scale({bgOpen ? 1 : 0.94});transform-origin:{alignEnd ? 'right' : 'left'} top;transition:opacity {bgOpen ? BACKING_OPEN_MS : BACKING_CLOSE_MS}ms {LYRIC_EASING_CSS}, transform {bgOpen ? BACKING_OPEN_MS : BACKING_CLOSE_MS}ms {LYRIC_EASING_CSS};padding-top:2px;"
                      >
                        {@render sweep(run.words, isActive || bgOpen, isPast, alignEnd, false)}
                      </span>
                    {/if}
                  {:else}
                    {@render sweep(run.words, isActive, isPast, alignEnd, isNativeWords)}
                  {/if}
                {/each}
              {:else if words.length > 0}
                {@render sweep(words, isActive, isPast, alignEnd, isNativeWords)}
              {:else}
                <span style="opacity:{isActive ? 1 : UNSUNG_ALPHA};">{line.text}</span>
              {/if}

              {#if showRomanized && line.romanized}
                <span
                  in:revealBelow={{ duration: reducedMotion.current ? 0 : SUB_LYRIC_OPEN_MS }}
                  out:revealBelow={{ duration: reducedMotion.current ? 0 : SUB_LYRIC_CLOSE_MS }}
                  class="block font-bold"
                  style="font-size:0.588em;line-height:1.35;margin-top:2px;opacity:0.85;"
                >
                  {#if romWords.length > 0}
                    {@render sweep(romWords, isActive, isPast, alignEnd, false)}
                  {:else}
                    {line.romanized}
                  {/if}
                </span>
              {/if}

              {#if showTranslation && line.translation}
                {@const transWords = words.length > 0 ? projectSubLineWords(words, line.translation) : []}
                <span
                  in:revealBelow={{ duration: reducedMotion.current ? 0 : SUB_LYRIC_OPEN_MS }}
                  out:revealBelow={{ duration: reducedMotion.current ? 0 : SUB_LYRIC_CLOSE_MS }}
                  class="block font-bold"
                  style="font-size:0.588em;line-height:1.35;margin-top:2px;opacity:0.85;"
                >
                  {#if transWords.length > 0}
                    {@render sweep(transWords, isActive, isPast, alignEnd, false)}
                  {:else}
                    {line.translation}
                  {/if}
                </span>
              {/if}
            </div>
          </button>
        {/if}
      {/each}
    </div>
  {:else if lyrics}
    <div
      class="space-y-2 leading-relaxed text-foreground opacity-90 {expanded
        ? 'mx-auto max-w-3xl text-[1.25em]'
        : compact
          ? 'text-[0.75em]'
          : 'text-[0.9375em]'}"
    >
      {#each lyrics.lines as line, i (i)}
        {#if line.text}
          <div>
            <p>{line.text}</p>
            {#if showRomanized && line.romanized}
              <p class="mt-0.5 text-[0.8em] font-medium text-muted-foreground opacity-80">
                {line.romanized}
              </p>
            {/if}
            {#if showTranslation && line.translation}
              <p class="text-xs italic text-muted-foreground" style="font-size:{0.75 * size.value}rem">
                {line.translation}
              </p>
            {/if}
          </div>
        {:else}
          <div class="h-4"></div>
        {/if}
      {/each}
    </div>
  {:else}
    <div class="flex flex-col items-center gap-1.5 py-8 text-center">
      <p class="text-sm text-muted-foreground">{t("lyrics.none_found")}</p>
      {#if !compact && track}
        <p class="max-w-64 text-xs text-muted-foreground/80">
          {t("lyrics.none_found_hint")}
        </p>
        <button
          onclick={() => (pickerOpen = true)}
          class="mt-2 flex cursor-pointer items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-medium transition-colors hover:bg-foreground/5"
        >
          <HugeiconsIcon icon={Search01Icon} class="h-3.5 w-3.5" />
          {t("lyrics.find")}
        </button>
      {/if}
    </div>
  {/if}
</div>

<!-- PRESERVED BOTTOM DOCK: LyricsSourcePicker, Translate, Romanize, KaraokeButton, Text Size -->
{#if track && !loading && !compact && !preview}
  {@const dockHide = expanded ? (pickerOpen ? 0 : controlsHide || (calm ? 1 : 0)) : 0}
  <div
    bind:this={dockEl}
    class="{expanded
      ? 'absolute left-10 right-52 bottom-[35px] z-20 px-3.5 py-1.5 bg-card/90 backdrop-blur-md shadow-lg'
      : 'mx-4 mb-2.5 px-3 py-1.5 bg-card/85 backdrop-blur-xl shadow-xs'} {expanded &&
    dockHide > 0.95
      ? 'pointer-events-none'
      : ''} flex items-center gap-2 border border-transparent text-xs text-muted-foreground"
    style="border-radius: calc(var(--radius) * 1.8);{expanded
      ? `opacity:${1 - dockHide};transform:translate3d(0,${(24 * dockHide).toFixed(2)}px,0);`
      : ''}"
  >
    <div class="flex min-w-0 flex-1 overflow-hidden">
      <LyricsSourcePicker
        {lyrics}
        {track}
        bind:open={pickerOpen}
        onchange={onPicked}
        anchor={dockEl}
      />
    </div>
    {#if canTranslate}
      <button
        type="button"
        onclick={() => {
          if (translationSameLang) {
            toast.info("Already in app language");
            return;
          }
          toggle("translated");
        }}
        class="flex size-7 shrink-0 cursor-pointer items-center justify-center rounded-full transition-all duration-150 hover:bg-foreground/10 hover:text-foreground active:scale-95 {showTranslation
          ? 'bg-foreground/15 text-primary'
          : translationSameLang
            ? 'opacity-40'
            : ''} {translating ? 'animate-pulse' : ''}"
        title={t("lyrics.translation_hint")}
        aria-label={t("lyrics.translation")}
        aria-pressed={showTranslation}
      >
        <HugeiconsIcon icon={TranslateIcon} class="h-3.5 w-3.5" />
      </button>
    {/if}
    {#if canRomanize}
      <button
        type="button"
        onclick={() => toggle("romanized")}
        class="flex size-7 shrink-0 cursor-pointer items-center justify-center rounded-full transition-all duration-150 hover:bg-foreground/10 hover:text-foreground active:scale-95 {showRomanized
          ? 'bg-foreground/15 text-primary'
          : ''}"
        title={t("lyrics.romanize_hint")}
        aria-label={t("lyrics.romanize")}
        aria-pressed={showRomanized}
      >
        <HugeiconsIcon icon={Globe02Icon} class="h-3.5 w-3.5" />
      </button>
    {/if}
    {#if !link.remote}<KaraokeButton />{/if}
    {#if canResize}
      <Popover.Root>
        <Popover.Trigger
          class="flex size-7 shrink-0 cursor-pointer items-center justify-center rounded-full transition-all duration-150 hover:bg-foreground/10 hover:text-foreground active:scale-95 data-[state=open]:bg-foreground/10 data-[state=open]:text-foreground {sizeChanged
            ? 'text-primary'
            : ''}"
          title={t("lyrics.text_size_hint")}
          aria-label={t("lyrics.text_size")}
        >
          <HugeiconsIcon icon={TextFontIcon} class="h-3.5 w-3.5" />
        </Popover.Trigger>
        <Popover.Content
          side="top"
          align="end"
          sideOffset={8}
          class="w-auto gap-0 p-0 rounded-2xl border border-transparent shadow-2xl"
        >
          <div class="flex items-center gap-3 px-4 py-3">
            <HugeiconsIcon
              icon={TextFontIcon}
              class="h-4 w-4 shrink-0 text-muted-foreground"
            />
            <div class="min-w-0 flex-1">
              <p class="text-sm font-medium">{t("lyrics.text_size")}</p>
              <p class="text-xs leading-snug text-muted-foreground">
                {t("lyrics.text_size_hint")}
              </p>
            </div>
            <div
              class="flex shrink-0 items-center rounded-full border border-transparent bg-muted/40 p-0.5"
            >
              <button
                class="flex h-7 w-7 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-all duration-150 hover:bg-foreground/10 hover:text-foreground active:scale-95 disabled:pointer-events-none disabled:opacity-40"
                disabled={size.value === SIZES[0]}
                aria-label={t("lyrics.text_size_smaller")}
                title={t("lyrics.text_size_smaller")}
                onclick={() => nudgeSize(-1)}
              >
                <HugeiconsIcon icon={MinusSignIcon} class="h-3.5 w-3.5" />
              </button>
              <span
                class="w-14 text-center text-xs font-semibold tabular-nums {sizeChanged
                  ? 'text-primary'
                  : ''}"
                aria-live="polite"
              >
                {sizeLabel}
              </span>
              <button
                class="flex h-7 w-7 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-all duration-150 hover:bg-foreground/10 hover:text-foreground active:scale-95 disabled:pointer-events-none disabled:opacity-40"
                disabled={size.value === SIZES[SIZES.length - 1]}
                aria-label={t("lyrics.text_size_larger")}
                title={t("lyrics.text_size_larger")}
                onclick={() => nudgeSize(1)}
              >
                <HugeiconsIcon icon={PlusSignIcon} class="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        </Popover.Content>
      </Popover.Root>
    {/if}
  </div>
{/if}

<!-- Calm word sweep with stronger held-note glow & ultra-minimal settle-in-place lift
     (strictly for native word-by-word lines; line-synced lines sweep flat). -->
{#snippet sweep(
  words: api.LyricWord[],
  active: boolean,
  past: boolean,
  far = false,
  nativeWordLine = false,
)}
  <span class="inline-flex flex-wrap items-baseline {far ? 'justify-end' : ''}">
    {#each words as word, wIdx (wIdx)}
      {@const gap =
        word.text.endsWith(" ") && wIdx < words.length - 1 ? "mr-[0.26em]" : ""}
      <span
        class="inline-block py-[0.2em] -my-[0.2em] {gap} {active
          ? 'bg-clip-text text-transparent [-webkit-text-fill-color:transparent]'
          : ''}"
        style={!active
          ? `opacity:${past ? 1 : UNSUNG_ALPHA};`
          : getHeldGlowStyle(word, posMs, past, nativeWordLine)}>{word.text.trimEnd()}</span
      >
    {/each}
  </span>
{/snippet}
