<script lang="ts">
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import { PlayIcon, PauseIcon, ShuffleIcon } from "@hugeicons/core-free-icons";
  import { playback, library, savedIn } from "$lib/player.svelte";
  import * as api from "$lib/api";
  import { thumb } from "$lib/thumb";
  import { artworkPalette, toAccent, type CoverPalette } from "$lib/artcolor";
  import { isLight } from "$lib/color";
  import { mode } from "mode-watcher";
  import { appearance } from "$lib/theme.svelte";

  const isPlaying = $derived(!playback.paused && !!playback.now);
  const title = $derived(playback.now?.title ?? "Milk Foam Clouds");
  const artists = $derived(
    playback.now?.artists ?? "Juniper Hollow · Steam & Static",
  );
  const art = $derived(
    playback.now?.thumbnail
      ? thumb(playback.now.thumbnail, 300)
      : "/latte-art.png",
  );

  // Dynamic artwork color extraction (Sonora dual-hue model)
  let rawPalette = $state<CoverPalette | null>(null);

  $effect(() => {
    const thumbUrl = playback.now?.thumbnail
      ? thumb(playback.now.thumbnail, 120)
      : null;
    if (!thumbUrl) {
      rawPalette = null;
      return;
    }
    let alive = true;
    artworkPalette(thumbUrl).then((pal) => {
      if (alive) rawPalette = pal;
    });
    return () => {
      alive = false;
    };
  });

  const isDark = $derived(mode.current === "dark");
  const isPureBlack = $derived(isDark && appearance.pureBlack);

  const heroAccent = $derived.by(() => {
    // If artwork accent is enabled in Appearance settings, adapt from playing song's artwork
    if (appearance.artworkAccent && rawPalette) {
      const primaryHex = rawPalette.primary ?? (rawPalette.lightness < 0.5 ? '#e0e0e0' : '#282828');
      return toAccent(primaryHex, isDark);
    }
    // When artwork accent is off or unavailable, return null to fall back to the active palette / theme var(--primary)
    return null;
  });

  const heroSecondary = $derived.by(() => {
    if (appearance.artworkAccent && rawPalette?.secondary) {
      return toAccent(rawPalette.secondary, isDark);
    }
    return heroAccent;
  });

  const heroFg = $derived.by(() => {
    if (!heroAccent) return null;
    return isLight(heroAccent) ? "#000000" : "#ffffff";
  });

  // Date header: e.g. "Tuesday 17 November"
  const todayDateStr = $derived.by(() => {
    const now = new Date();
    const weekday = now.toLocaleDateString("en-GB", { weekday: "long" });
    const day = now.getDate();
    const month = now.toLocaleDateString("en-GB", { month: "long" });
    return `${weekday} ${day} ${month}`;
  });

  // Stats: count of loved songs & playlists
  const lovedCount = $derived.by(() => {
    const count = Object.values(savedIn.map).filter((ids) =>
      ids.includes(api.LIKED_MUSIC_ID),
    ).length;
    return count > 0 ? count : 21;
  });

  const playlistCount = $derived.by(() => {
    const count = library.items.filter((it) => it.kind === "playlist").length;
    return count > 0 ? count : 4;
  });

  function onPlayAction() {
    api.togglePause();
  }

  function onShuffle() {
    api.toggleShuffle();
  }
</script>

<div class="flex flex-col items-start justify-start w-full">
  <!-- Personal Date & Library Subhead (Matching Reference Screenshot) -->
  <div
    class="mb-3 px-1 text-xs sm:text-sm font-medium tracking-normal text-muted-foreground"
  >
    <span>{todayDateStr}</span>
    <span class="mx-1.5 opacity-60">·</span>
    <span>{lovedCount} loved songs, {playlistCount} {playlistCount === 1 ? 'playlist' : 'playlists'}</span>
  </div>

  <!-- Compact Hero Bento Card (Matching Reference Proportions, Responsive Desktop) -->
  <div
    data-vinyl-hero
    class="relative w-full overflow-hidden border border-transparent p-6 shadow-sm transition-[border-color,background-color,box-shadow] duration-300 sm:p-7"
    style="{heroAccent ? `--primary: ${heroAccent}; --primary-foreground: ${heroFg};` : ''} color: var(--card-foreground); border-radius: calc(var(--radius) * 2.67);"
  >
    <!-- Ambient decorative organic curves in bottom-right (hidden in pure black AMOLED mode) -->
    {#if !isPureBlack}
      <div
        class="pointer-events-none absolute -bottom-12 -right-8 h-48 w-64 rounded-tl-[100px] blur-lg"
        style="background-color: color-mix(in srgb, var(--primary) 12%, transparent);"
        aria-hidden="true"
      ></div>
      <div
        class="pointer-events-none absolute -bottom-6 right-0 h-32 w-48 rounded-tl-[80px] blur-md"
        style="background-color: color-mix(in srgb, var(--primary) 16%, transparent);"
        aria-hidden="true"
      ></div>
    {/if}

    <div
      class="relative z-10 flex flex-col justify-between gap-6 sm:flex-row sm:items-center"
    >
      <!-- Left Column: Status Capsule, Title, Subtitle, & Pill Action Buttons -->
      <div
        class="flex flex-1 flex-col items-start justify-between min-w-0 pr-2"
      >
        <!-- Status Capsule: Animated Live Deck Indicator -->
        <div class="mb-3.5">
          <div
            class="relative inline-flex items-center gap-2.5 overflow-hidden rounded-full border px-3.5 py-1.5 text-[11px] font-bold uppercase tracking-[0.14em] backdrop-blur-md transition-all duration-500 ease-out {isPlaying
              ? 'border-transparent bg-primary/12 text-foreground shadow-[0_0_20px_-6px_var(--primary)]'
              : 'border-transparent bg-foreground/6 text-muted-foreground shadow-none'}"
          >
            <span
              class="badge-sheen pointer-events-none absolute inset-0 transition-opacity duration-500 {isPlaying ? 'opacity-100' : 'opacity-0'}"
              aria-hidden="true"
            ></span>

            <!-- Live / Resting Indicator Dot -->
            <span class="relative flex h-2 w-2 shrink-0 items-center justify-center" aria-hidden="true">
              <span
                class="live-ring absolute inline-flex h-full w-full rounded-full transition-opacity duration-300 {isPlaying ? 'opacity-100' : 'opacity-0'}"
                style="background-color: var(--primary);"
              ></span>
              <span
                class="relative inline-flex h-2 w-2 rounded-full transition-all duration-300"
                style="background-color: {isPlaying ? 'var(--primary)' : 'currentColor'}; opacity: {isPlaying ? 1 : 0.45}; transform: scale({isPlaying ? 1 : 0.85});"
              ></span>
            </span>

            <span class="relative z-10 inline-grid overflow-hidden">
              <span
                class="col-start-1 row-start-1 transition-all duration-300 ease-out {isPlaying
                  ? 'translate-y-0 opacity-100'
                  : '-translate-y-2 opacity-0'}"
                aria-hidden={!isPlaying}
              >
                Now Playing
              </span>
              <span
                class="col-start-1 row-start-1 transition-all duration-300 ease-out {!isPlaying
                  ? 'translate-y-0 opacity-100'
                  : 'translate-y-2 opacity-0'}"
                aria-hidden={isPlaying}
              >
                Paused
              </span>
            </span>

            <!-- Animated 4-Bar Equalizer (scoped CSS keyframes so it always animates) -->
            <span class="relative z-10 flex h-3 items-end gap-[2.5px]" aria-hidden="true">
              <span class="eq-bar eq-1" class:eq-paused={!isPlaying} style="background-color: {isPlaying ? 'var(--primary)' : 'currentColor'};"></span>
              <span class="eq-bar eq-2" class:eq-paused={!isPlaying} style="background-color: {isPlaying ? 'var(--primary)' : 'currentColor'};"></span>
              <span class="eq-bar eq-3" class:eq-paused={!isPlaying} style="background-color: {isPlaying ? 'var(--primary)' : 'currentColor'};"></span>
              <span class="eq-bar eq-4" class:eq-paused={!isPlaying} style="background-color: {isPlaying ? 'var(--primary)' : 'currentColor'};"></span>
            </span>
          </div>
        </div>

        <!-- Track Title -->
        <h2
          class="mb-1 font-heading text-xl sm:text-2xl md:text-3xl font-extrabold tracking-tight text-inherit w-full line-clamp-3 [overflow-wrap:anywhere] break-words"
          title={title}
        >
          {title}
        </h2>

        <!-- Subtitle / Artist -->
        <p
          class="mb-5 text-xs sm:text-sm font-medium opacity-80 w-full line-clamp-2 [overflow-wrap:anywhere] break-words"
          title={artists}
        >
          {artists}
        </p>

        <!-- Pill Action Buttons -->
        <div class="flex flex-wrap items-center gap-2.5 w-full sm:w-auto">
          <!-- Primary Brand/Palette Pill: Play / Pause -->
          <button
            type="button"
            onclick={onPlayAction}
            class="cursor-pointer inline-flex items-center justify-center gap-2 rounded-full px-6 py-2.5 text-xs sm:text-sm font-bold transition-all duration-300 ease-out hover:scale-[1.03] active:scale-[0.96] hover:brightness-105 {isPlaying
              ? 'shadow-[0_4px_20px_-4px_var(--primary)]'
              : 'shadow-xs'}"
            style="background-color: var(--primary); color: var(--primary-foreground);"
          >
            <span class="relative inline-grid h-4 w-4 place-items-center">
              <span
                class="col-start-1 row-start-1 transition-all duration-250 ease-out {isPlaying
                  ? 'scale-100 rotate-0 opacity-100'
                  : 'scale-50 -rotate-45 opacity-0'}"
              >
                <HugeiconsIcon icon={PauseIcon} class="h-4 w-4" />
              </span>
              <span
                class="col-start-1 row-start-1 transition-all duration-250 ease-out {!isPlaying
                  ? 'scale-100 rotate-0 opacity-100'
                  : 'scale-50 rotate-45 opacity-0'}"
              >
                <HugeiconsIcon icon={PlayIcon} class="h-4 w-4" />
              </span>
            </span>
            <span class="inline-grid overflow-hidden text-left">
              <span
                class="col-start-1 row-start-1 transition-all duration-250 ease-out {isPlaying
                  ? 'translate-y-0 opacity-100'
                  : '-translate-y-2 opacity-0'}"
                aria-hidden={!isPlaying}
              >
                Pause
              </span>
              <span
                class="col-start-1 row-start-1 transition-all duration-250 ease-out {!isPlaying
                  ? 'translate-y-0 opacity-100'
                  : 'translate-y-2 opacity-0'}"
                aria-hidden={isPlaying}
              >
                Play
              </span>
            </span>
          </button>

          <!-- Secondary Pill: Shuffle -->
          <button
            type="button"
            onclick={onShuffle}
            class="cursor-pointer inline-flex items-center justify-center gap-2 rounded-full bg-foreground/10 px-6 py-2.5 text-xs sm:text-sm font-bold text-foreground shadow-xs transition-all duration-200 ease-out hover:scale-[1.03] active:scale-[0.96] hover:bg-foreground/15"
          >
            <HugeiconsIcon icon={ShuffleIcon} class="h-4 w-4" />
            <span>Shuffle</span>
          </button>
        </div>
      </div>

      <!-- Right Column: Turntable Assembly (High-Fidelity Colored Vinyl Disc + Slender Ceramic Tonearm) -->
      <div
        class="relative flex shrink-0 items-center justify-center self-center sm:self-auto select-none pr-3"
      >
        <!-- Dynamic Ambient Disc Aura (Soft diffuse illumination matching album art) -->
        <div
          class="pointer-events-none absolute -inset-6 rounded-full blur-3xl transition-all duration-700 ease-out {isPlaying
            ? 'aura-active opacity-70 scale-105'
            : 'opacity-30 scale-95'}"
          style="background: radial-gradient(circle, color-mix(in srgb, var(--primary) 70%, transparent) 0%, color-mix(in srgb, {heroSecondary ?? 'var(--art-secondary, var(--primary))'} 35%, transparent) 50%, transparent 75%);"
          aria-hidden="true"
        ></div>

        <!-- The Vinyl Record Disc (Collector's colored vinyl edition) -->
        <button
          type="button"
          data-circle
          onclick={onPlayAction}
          class="vinyl-disc group relative flex h-48 w-48 sm:h-52 sm:w-52 cursor-pointer items-center justify-center overflow-hidden rounded-full transition-all duration-500 ease-out hover:scale-[1.03] active:scale-[0.97] {isPlaying
            ? 'scale-100 brightness-100'
            : 'scale-[0.97] brightness-90'}"
          style="border-radius: 50% !important; background: radial-gradient(circle at 50% 50%, color-mix(in srgb, var(--primary) 65%, #1c1d24) 0%, color-mix(in srgb, {heroSecondary ?? 'var(--art-secondary, var(--primary))'} 46%, #111218) 42%, color-mix(in srgb, var(--primary) 32%, #090a0f) 72%, color-mix(in srgb, var(--primary) 22%, #030406) 100%); box-shadow: {isPlaying
            ? '0 22px 52px -6px rgba(0,0,0,0.6), 0 0 42px -4px color-mix(in srgb, var(--primary) 55%, transparent), inset 0 0 0 1px color-mix(in srgb, var(--primary) 40%, rgba(255,255,255,0.22))'
            : '0 16px 36px -8px rgba(0,0,0,0.5), 0 0 20px -8px color-mix(in srgb, var(--primary) 25%, transparent), inset 0 0 0 1px color-mix(in srgb, var(--primary) 25%, rgba(255,255,255,0.12))'};"
          title={isPlaying ? "Pause playback" : "Play playback"}
        >
          <!-- Rotating Turntable Rotor (separated from button so scale/hover transitions never fight spin transform) -->
          <div
            data-circle
            class="pointer-events-none absolute inset-0 flex items-center justify-center"
            class:spinning={isPlaying}
            class:paused={!isPlaying}
            style="border-radius: 50% !important;"
          >
          <!-- Outer Raised Glossy Rim (Lead-in groove bevel) -->
          <div
            data-circle
            class="pointer-events-none absolute inset-0 border-[3px] border-transparent shadow-[inset_0_1px_3px_rgba(255,255,255,0.25)]"
            style="border-radius: 50% !important;"
          ></div>

          <!-- Ultra-fine Lathe Micro-grooves with dynamic color highlights -->
          <div
            data-circle
            class="pointer-events-none absolute inset-0"
            style="border-radius: 50% !important; background: repeating-radial-gradient(circle at 50% 50%, transparent 0px, transparent 1.25px, color-mix(in srgb, var(--primary) 40%, rgba(255,255,255,0.12)) 1.6px, color-mix(in srgb, var(--primary) 15%, rgba(0,0,0,0.6)) 2.2px, transparent 2.6px);"
          ></div>

          <!-- LP Track Separation Rings (Concentric song gap demarcations) -->
          <div
            data-circle
            class="pointer-events-none absolute inset-0 opacity-60"
            style="border-radius: 50% !important; background: radial-gradient(circle at 50% 50%, transparent 0%, transparent 33%, rgba(0,0,0,0.3) 34%, transparent 35%, transparent 54%, rgba(0,0,0,0.3) 55%, transparent 56%, transparent 74%, rgba(0,0,0,0.3) 75%, transparent 76%);"
          ></div>

          <!-- Smooth Dead Wax / Run-out Groove Zone (Near the label) -->
          <div
            data-circle
            class="pointer-events-none absolute inset-[24%] border border-transparent"
            style="border-radius: 50% !important; background: radial-gradient(circle at 50% 50%, color-mix(in srgb, var(--primary) 55%, #181920) 0%, color-mix(in srgb, var(--primary) 38%, #0d0e14) 100%); box-shadow: inset 0 0 10px rgba(0,0,0,0.7);"
          >
            <!-- Lead-out spiral runout line -->
            <div data-circle class="absolute inset-[14%] border border-transparent opacity-70" style="border-radius: 50% !important;"></div>
          </div>

          <!-- Dual Butterfly Anisotropic Specular Highlights (Photorealistic light sheen) -->
          <div
            data-circle
            class="pointer-events-none absolute inset-0 mix-blend-screen opacity-75"
            style="border-radius: 50% !important; background: conic-gradient(from 38deg, transparent 0deg, rgba(255,255,255,0.06) 32deg, color-mix(in srgb, var(--primary) 55%, rgba(255,255,255,0.32)) 48deg, rgba(255,255,255,0.06) 64deg, transparent 82deg, transparent 180deg, rgba(255,255,255,0.06) 212deg, color-mix(in srgb, var(--primary) 55%, rgba(255,255,255,0.32)) 228deg, rgba(255,255,255,0.06) 244deg, transparent 262deg, transparent 360deg);"
          ></div>
          <div
            data-circle
            class="pointer-events-none absolute inset-0 mix-blend-screen opacity-40"
            style="border-radius: 50% !important; background: conic-gradient(from 128deg, transparent 0deg, color-mix(in srgb, var(--primary) 40%, rgba(255,255,255,0.18)) 45deg, transparent 90deg, transparent 180deg, color-mix(in srgb, var(--primary) 40%, rgba(255,255,255,0.18)) 225deg, transparent 270deg, transparent 360deg);"
          ></div>

          <!-- Center Album Art Label (Beveled circular label with authentic metallic spindle) -->
          <div
            data-circle
            class="relative z-10 flex h-20 w-20 sm:h-24 sm:w-24 items-center justify-center overflow-hidden ring-2 shadow-[0_2px_16px_rgba(0,0,0,0.65),inset_0_2px_6px_rgba(255,255,255,0.3)]"
            style="border-radius: 50% !important; ring-color: color-mix(in srgb, var(--primary) 60%, rgba(255,255,255,0.4));"
          >
            <img
              data-circle
              src={art}
              alt=""
              class="h-full w-full object-cover"
              style="border-radius: 50% !important;"
            />

            <!-- Subtle radial paper shadow over the album art label -->
            <div
              data-circle
              class="pointer-events-none absolute inset-0 shadow-[inset_0_0_10px_rgba(0,0,0,0.5)]"
              style="border-radius: 50% !important;"
            ></div>

            <!-- Center Metallic Spindle Bushing & Spindle Hole -->
            <div
              data-circle
              class="pointer-events-none absolute h-5 w-5 border border-black/50 shadow-md flex items-center justify-center"
              style="border-radius: 50% !important; background: radial-gradient(circle, #f0f0f4 0%, #b8b9c2 55%, #60626a 100%); box-shadow: 0 1px 3px rgba(0,0,0,0.6), inset 0 1px 1px rgba(255,255,255,0.8);"
            >
              <!-- Authentic Center Spindle Hole -->
              <div data-circle class="h-2 w-2 bg-[#08080a] shadow-[inset_0_1px_2px_rgba(0,0,0,0.9)] border border-black/80" style="border-radius: 50% !important;"></div>
            </div>
          </div>
          </div>
        </button>

        <!-- Precision Tonearm SVG Overlay: Scaled Down Refined Proportions -->
        <svg
          viewBox="0 0 240 240"
          class="pointer-events-none absolute -inset-4 h-[calc(100%+32px)] w-[calc(100%+32px)] select-none overflow-visible"
        >
          <defs>
            <!-- Soft warm 3D radial gradient for the matte porcelain pearl knob -->
            <radialGradient id="pearlSphere" cx="35%" cy="32%" r="65%">
              <stop offset="0%" stop-color="#FCF8F2" />
              <stop offset="25%" stop-color="#F9F0E1" />
              <stop offset="55%" stop-color="#E9DDC8" />
              <stop offset="80%" stop-color="#D8C4AD" />
              <stop offset="100%" stop-color="#B89F88" />
            </radialGradient>

            <!-- Cylindrical ceramic shading for the slender rod -->
            <linearGradient id="ceramicRod" x1="0%" y1="0%" x2="100%" y2="0%">
              <stop offset="0%" stop-color="#FFFFFF" />
              <stop offset="50%" stop-color="#F4ECE4" />
              <stop offset="100%" stop-color="#D6C8BB" />
            </linearGradient>

            <!-- Dynamic brand/palette gradient for the cartridge capsule -->
            <linearGradient id="cartridgeGrad" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stop-color="var(--primary)" stop-opacity="0.9" />
              <stop offset="50%" stop-color="var(--primary)" />
              <stop offset="100%" stop-color="var(--primary)" stop-opacity="0.8" />
            </linearGradient>

            <!-- Soft diffuse drop shadow under the sphere -->
            <filter id="sphereDropShadow" x="-50%" y="-50%" width="200%" height="200%">
              <feDropShadow dx="0.5" dy="2.5" stdDeviation="2" flood-color="#3B251A" flood-opacity="0.20" />
            </filter>

            <!-- Faint drop shadow under the moving arm -->
            <filter id="rodDropShadow" x="-50%" y="-50%" width="200%" height="200%">
              <feDropShadow dx="-0.5" dy="1.5" stdDeviation="1.5" flood-color="#000000" flood-opacity="0.15" />
            </filter>
          </defs>

          <!-- Moving Arm Group (Pivots seamlessly from the sphere's center at 212, 28) -->
          <g
            class="tonearm-svg-arm"
            class:needle-on-record={isPlaying}
            class:needle-resting={!isPlaying}
            style="transform-origin: 212px 28px;"
          >
            <!-- Slender Cylindrical Rod (2.2px width, extends 138px to cartridge) -->
            <rect
              x="210.9"
              y="26"
              width="2.2"
              height="136"
              rx="1.1"
              fill="url(#ceramicRod)"
              filter="url(#rodDropShadow)"
            />

            <!-- Headshell / Cartridge Capsule (Scaled to 11x16px) -->
            <rect
              x="206.5"
              y="158"
              width="11"
              height="16"
              rx="4.5"
              fill="url(#cartridgeGrad)"
              filter="url(#rodDropShadow)"
            />
          </g>

          <!-- Refined 3D White Pearl Spherical Knob (Reduced radius r=9.5, diameter 19px) -->
          <circle
            cx="212"
            cy="28"
            r="9.5"
            fill="url(#pearlSphere)"
            filter="url(#sphereDropShadow)"
          />
        </svg>
      </div>
    </div>
  </div>
</div>

<style>
  @keyframes spinVinyl {
    from {
      transform: rotate(0deg);
    }
    to {
      transform: rotate(360deg);
    }
  }

  @keyframes eqDance {
    0%,
    100% {
      transform: scaleY(0.28);
    }
    50% {
      transform: scaleY(1);
    }
  }

  @keyframes livePing {
    0% {
      transform: scale(1);
      opacity: 0.75;
    }
    75%,
    100% {
      transform: scale(2.4);
      opacity: 0;
    }
  }

  @keyframes badgeSheen {
    0% {
      transform: translateX(-120%) skewX(-18deg);
    }
    45%,
    100% {
      transform: translateX(220%) skewX(-18deg);
    }
  }

  .eq-bar {
    width: 2.5px;
    height: 12px;
    border-radius: 9999px;
    transform-origin: bottom;
    transition: transform 0.3s ease, opacity 0.3s ease;
  }

  .eq-1 {
    animation: eqDance 0.78s ease-in-out infinite;
  }

  .eq-2 {
    animation: eqDance 0.56s ease-in-out infinite 0.16s;
  }

  .eq-3 {
    animation: eqDance 0.68s ease-in-out infinite 0.32s;
  }

  .eq-4 {
    animation: eqDance 0.62s ease-in-out infinite 0.1s;
  }

  .eq-bar.eq-paused {
    animation: none;
    transform: scaleY(0.28);
    opacity: 0.45;
  }

  .live-ring {
    animation: livePing 1.8s cubic-bezier(0, 0, 0.2, 1) infinite;
  }

  .badge-sheen {
    width: 45%;
    background: linear-gradient(
      90deg,
      transparent,
      color-mix(in srgb, var(--primary) 24%, white 18%),
      transparent
    );
    animation: badgeSheen 4.2s ease-in-out infinite;
  }

  @media (prefers-reduced-motion: reduce) {
    .eq-bar,
    .live-ring,
    .badge-sheen,
    .aura-active {
      animation: none !important;
    }
  }

  @keyframes auraPulse {
    0%,
    100% {
      opacity: 0.62;
      transform: scale(1.03);
    }
    50% {
      opacity: 0.85;
      transform: scale(1.09);
    }
  }

  .aura-active {
    animation: auraPulse 3.6s ease-in-out infinite;
  }

  .spinning {
    animation: spinVinyl 6s linear infinite;
  }

  .paused {
    animation: spinVinyl 6s linear infinite;
    animation-play-state: paused;
  }

  .tonearm-svg-arm {
    transition: transform 0.75s cubic-bezier(0.22, 1, 0.36, 1);
  }

  /* Paused state: hangs straight down vertically (0°) alongside the right rim of the disc */
  .tonearm-svg-arm.needle-resting {
    transform: rotate(0deg);
  }

  /* Playing state: swings clockwise (34°) onto the inner groove / label edge */
  .tonearm-svg-arm.needle-on-record {
    transform: rotate(34deg);
  }
</style>