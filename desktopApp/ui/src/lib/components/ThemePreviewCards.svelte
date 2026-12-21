<script lang="ts">
  // ThemePreviewCards: Horizontal carousel of theme preview cards inspired by Sonora (Image 3),
  // but rendering Chorus-Deck's actual Cozy UI homepage layout (Image 2):
  // - Left vertical dock with squircle navigation icons
  // - VinylHero bento card with vinyl turntable, concentric lathe grooves, tonearm, and play pill
  // - Bottom floating player bar with album squircle, progress seekbar, and play button
  // - Live reactive rendering of System, Dark, Light, Palettes, and Artwork Overlay / Adaptive accents
  import { mode } from "mode-watcher";
  import {
    PALETTES,
    DEFAULT_BRAND_COLOR_LIGHT,
    DEFAULT_BRAND_COLOR_DARK,
    type ThemeId,
  } from "$lib/theme.svelte";
  import { toAccent } from "$lib/artcolor";
  import { t } from "$lib/i18n.svelte";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    ArrowLeft01Icon,
    ArrowRight01Icon,
    Tick02Icon,
    PlusSignIcon,
    SparklesIcon,
  } from "@hugeicons/core-free-icons";

  let {
    activeThemeId,
    activeMode,
    customAccent,
    artworkAccent,
    artColor,
    pureBlack,
    coverUrl,
    trackTitle = "TACTIC",
    trackArtist = "Daoko",
    onSelectMode,
    onSelectTheme,
    onOpenCustomPicker,
  }: {
    activeThemeId: string;
    activeMode: "light" | "dark" | "system";
    customAccent: string | null;
    artworkAccent: boolean;
    artColor: string | null;
    pureBlack: boolean;
    coverUrl?: string;
    trackTitle?: string;
    trackArtist?: string;
    onSelectMode: (
      mode: "light" | "dark" | "system",
      event?: MouseEvent,
    ) => void;
    onSelectTheme: (id: ThemeId) => void;
    onOpenCustomPicker: () => void;
  } = $props();

  let scrollContainer: HTMLDivElement | undefined = $state();
  let canScrollLeft = $state(false);
  let canScrollRight = $state(true);

  function checkScroll() {
    if (!scrollContainer) return;
    canScrollLeft = scrollContainer.scrollLeft > 10;
    canScrollRight =
      scrollContainer.scrollLeft <
      scrollContainer.scrollWidth - scrollContainer.clientWidth - 10;
  }

  function scroll(dir: "left" | "right") {
    if (!scrollContainer) return;
    const offset = dir === "left" ? -340 : 340;
    scrollContainer.scrollBy({ left: offset, behavior: "smooth" });
  }

  const isCurrentDark = $derived(mode.current === "dark");

  const fallbackArt = "/latte-art.png";
  const displayCover = $derived(coverUrl || fallbackArt);

  const isSystemActive = $derived(
    activeMode === "system" &&
      (artworkAccent ||
        (!customAccent &&
          (activeThemeId === "brand" || activeThemeId === "default"))),
  );

  const isDarkActive = $derived(
    activeMode === "dark" &&
      (artworkAccent ||
        (!customAccent &&
          (activeThemeId === "brand" || activeThemeId === "default"))),
  );
  const adaptedArtDark = $derived(artColor ? toAccent(artColor, true) : null);
  const adaptedArtLight = $derived(artColor ? toAccent(artColor, false) : null);

  const darkAccent = $derived(
    artworkAccent && adaptedArtDark
      ? adaptedArtDark
      : customAccent
        ? customAccent
        : DEFAULT_BRAND_COLOR_DARK,
  );
  const darkBg = $derived(
    isCurrentDark
      ? "var(--background)"
      : pureBlack
        ? "#000000"
        : `color-mix(in srgb, ${darkAccent} 10%, #130e0c)`,
  );
  const darkCard = $derived(
    isCurrentDark
      ? "var(--card)"
      : pureBlack
        ? `color-mix(in srgb, ${darkAccent} 12%, #08080a)`
        : `color-mix(in srgb, ${darkAccent} 12%, #221a17)`,
  );
  const darkNav = $derived(
    isCurrentDark
      ? "color-mix(in srgb, var(--sidebar) 92%, transparent)"
      : pureBlack
        ? `color-mix(in srgb, color-mix(in srgb, ${darkAccent} 14%, #08080a) 92%, transparent)`
        : `color-mix(in srgb, color-mix(in srgb, ${darkAccent} 14%, #1e1715) 92%, transparent)`,
  );
  const darkBorder = $derived(
    isCurrentDark
      ? "var(--border)"
      : pureBlack
        ? `color-mix(in srgb, ${darkAccent} 18%, rgba(255, 255, 255, 0.08))`
        : `color-mix(in srgb, ${darkAccent} 18%, rgba(243, 235, 227, 0.08))`,
  );
  const darkAccentColor = $derived(
    isCurrentDark ? "var(--primary)" : darkAccent,
  );

  const isLightActive = $derived(
    activeMode === "light" &&
      (artworkAccent ||
        (!customAccent &&
          (activeThemeId === "brand" || activeThemeId === "default"))),
  );
  const lightAccent = $derived(
    artworkAccent && adaptedArtLight
      ? adaptedArtLight
      : customAccent
        ? customAccent
        : DEFAULT_BRAND_COLOR_LIGHT,
  );
  const lightNav = "#efe8dd";
  const lightCard = "#fffdf9";
  const lightBorder = "rgba(0, 0, 0, 0.06)";

  const isCustomActive = $derived(!!customAccent);
  const isCustomCardActive = $derived(!artworkAccent && isCustomActive);
  const customColor = $derived(customAccent ?? "#039be5");
  const customActiveAccent = $derived(customColor);
  const customBg = $derived(
    isCurrentDark
      ? pureBlack
        ? "#000000"
        : `color-mix(in srgb, ${customActiveAccent} 10%, #130e0c)`
      : "#fbf7ee",
  );
  const customCard = $derived(
    isCurrentDark
      ? pureBlack
        ? `color-mix(in srgb, ${customActiveAccent} 12%, #08080a)`
        : `color-mix(in srgb, ${customActiveAccent} 12%, #221a17)`
      : "#fffdf9",
  );
  const customNav = $derived(
    isCurrentDark
      ? pureBlack
        ? `color-mix(in srgb, color-mix(in srgb, ${customActiveAccent} 14%, #08080a) 92%, transparent)`
        : `color-mix(in srgb, color-mix(in srgb, ${customActiveAccent} 14%, #1e1715) 92%, transparent)`
      : "#efe8dd",
  );
  const customBorder = $derived(
    isCurrentDark
      ? pureBlack
        ? `color-mix(in srgb, ${customActiveAccent} 18%, rgba(255, 255, 255, 0.08))`
        : `color-mix(in srgb, ${customActiveAccent} 18%, rgba(243, 235, 227, 0.08))`
      : "rgba(0, 0, 0, 0.06)",
  );
</script>

{#snippet miniTurntable(accent: string, isDark: boolean)}
  <div class="relative size-10 flex items-center justify-center shrink-0">
    <!-- Vinyl Disc with dynamic colored vinyl aesthetics and locked 50% border radius -->
    <div
      data-circle
      class="vinyl-disc size-9 overflow-hidden flex items-center justify-center shadow-md relative"
      style="border-radius: 50% !important; background: radial-gradient(circle at 50% 50%, color-mix(in srgb, {accent} 65%, #1c1d24) 0%, color-mix(in srgb, {accent} 42%, #111218) 50%, color-mix(in srgb, {accent} 25%, #050608) 100%); box-shadow: 0 4px 10px rgba(0,0,0,0.5), 0 0 10px -2px color-mix(in srgb, {accent} 45%, transparent);"
    >
      <!-- Microgrooves -->
      <div
        data-circle
        class="pointer-events-none absolute inset-0"
        style="border-radius: 50% !important; background: repeating-radial-gradient(circle at 50% 50%, transparent 0px, transparent 1px, color-mix(in srgb, {accent} 35%, rgba(255,255,255,0.15)) 1.2px, transparent 1.6px);"
      ></div>
      <!-- Sheen -->
      <div
        data-circle
        class="pointer-events-none absolute inset-0 mix-blend-screen opacity-70"
        style="border-radius: 50% !important; background: conic-gradient(from 40deg, transparent 0deg, color-mix(in srgb, {accent} 45%, rgba(255,255,255,0.25)) 45deg, transparent 90deg, transparent 180deg, color-mix(in srgb, {accent} 45%, rgba(255,255,255,0.25)) 225deg, transparent 270deg, transparent 360deg);"
      ></div>
      <!-- Center Label -->
      <div
        data-circle
        class="size-4 relative z-10 border border-transparent flex items-center justify-center overflow-hidden shadow-inner"
        style="border-radius: 50% !important;"
      >
        <img
          data-circle
          src={displayCover}
          alt=""
          class="size-full object-cover"
          style="border-radius: 50% !important;"
        />
        <!-- Spindle Bushing -->
        <div
          data-circle
          class="pointer-events-none absolute size-1.5 bg-[#e0e0e4] border border-black/60 flex items-center justify-center"
          style="border-radius: 50% !important;"
        >
          <div
            data-circle
            class="size-0.5 bg-black"
            style="border-radius: 50% !important;"
          ></div>
        </div>
      </div>
    </div>
    <!-- Slender Tonearm -->
    <div
      data-circle
      class="absolute right-0 top-0 w-0.5 h-6 rotate-[18deg] origin-top {isDark
        ? 'bg-white/60'
        : 'bg-black/60'}"
      style="border-radius: 9999px !important;"
    >
      <span
        class="absolute bottom-0 -left-0.5 size-1.5 rounded-xs"
        style="background: {accent}"
      ></span>
    </div>
  </div>
{/snippet}

<div class="relative w-full">
  <!-- Scroll Left Button -->
  {#if canScrollLeft}
    <button
      type="button"
      onclick={() => scroll("left")}
      class="absolute left-1 top-1/2 z-20 flex size-8 -translate-y-1/2 items-center justify-center rounded-full border border-transparent bg-background/90 text-foreground shadow-md backdrop-blur-md transition hover:scale-105 active:scale-95"
      aria-label="Scroll left"
    >
      <HugeiconsIcon icon={ArrowLeft01Icon} size={16} strokeWidth={2.4} />
    </button>
  {/if}

  <!-- Scroll Right Button (Matching Image 3 arrow) -->
  {#if canScrollRight}
    <button
      type="button"
      onclick={() => scroll("right")}
      class="absolute right-1 top-1/2 z-20 flex size-8 -translate-y-1/2 items-center justify-center rounded-full border border-transparent bg-background/90 text-foreground shadow-md backdrop-blur-md transition hover:scale-105 active:scale-95"
      aria-label="Scroll right"
    >
      <HugeiconsIcon icon={ArrowRight01Icon} size={16} strokeWidth={2.4} />
    </button>
  {/if}

  <!-- Horizontal Scrollable Cards Strip -->
  <div
    bind:this={scrollContainer}
    onscroll={checkScroll}
    class="flex items-start gap-4 overflow-x-auto pb-4 pt-1 px-1 scrollbar-none scroll-smooth"
  >
    <!-- 1. SYSTEM CARD (Split 50% Dark, 50% Light exactly like Image 3) -->
    <div class="flex flex-col items-center gap-2 shrink-0">
      <button
        type="button"
        onclick={(e) => onSelectMode("system", e)}
        class="group relative h-[116px] w-[184px] overflow-hidden rounded-2xl border transition-[transform,border-color,box-shadow] duration-200 active:scale-[0.98] cursor-pointer {isSystemActive
          ? 'border-transparent ring-2 ring-white/90 shadow-lg scale-[1.02]'
          : 'border-transparent hover:border-transparent hover:shadow-md'}"
        aria-label="System Theme"
      >
        <!-- Split Body: Left 50% Dark, Right 50% Light -->
        <div class="absolute inset-0 flex">
          <!-- Dark Half -->
          <div
            class="relative w-1/2 h-full p-1.5 flex flex-col justify-between overflow-hidden border-r border-transparent"
            style="background: {darkBg};"
          >
            {#if !pureBlack}
              <div
                class="pointer-events-none absolute inset-0 overflow-hidden"
                aria-hidden="true"
              >
                <div
                  class="absolute -top-3 inset-x-0 h-14 opacity-75"
                  style="background: radial-gradient(ellipse 80% 65% at 50% 10%, color-mix(in srgb, {darkAccentColor} 30%, transparent), transparent 75%);"
                ></div>
              </div>
            {/if}
            <!-- Mini Dock -->
            <div
              class="absolute left-1 top-1 bottom-1 w-2.5 rounded-full flex flex-col items-center py-1 gap-1 border"
              style="background: {darkNav}; border-color: {darkBorder};"
            >
              <span class="size-1 rounded-full bg-white/40"></span>
              <span
                class="size-1 rounded-full"
                style="background: {darkAccentColor}"
              ></span>
            </div>
            <!-- Mini Content -->
            <div class="ml-3.5 flex flex-col gap-1">
              <div class="w-10 h-1.5 rounded-full bg-white/20"></div>
              <!-- Mini Hero Card -->
              <div
                class="relative rounded-lg p-1 flex items-center justify-between border overflow-hidden"
                style="background: {darkCard}; border-color: {darkBorder};"
              >
                {#if !pureBlack}
                  <div
                    class="pointer-events-none absolute -bottom-2 -right-2 w-6 h-5 rounded-tl-[8px] opacity-45 blur-xs"
                    style="background: color-mix(in srgb, {darkAccentColor} 32%, transparent);"
                    aria-hidden="true"
                  ></div>
                {/if}
                <div class="relative z-10 flex flex-col gap-0.5">
                  <div class="w-6 h-1 rounded-full bg-white/70"></div>
                  <div class="w-4 h-0.5 rounded-full bg-white/30"></div>
                  <div
                    class="mt-0.5 w-5 h-1.5 rounded-full"
                    style="background: {darkAccentColor}"
                  ></div>
                </div>
                <!-- Half turntable -->
                <div
                  data-circle
                  class="vinyl-disc size-6 overflow-hidden flex items-center justify-center shadow-xs relative"
                  style="border-radius: 50% !important; background: radial-gradient(circle at 50% 50%, color-mix(in srgb, {darkAccentColor} 65%, #1c1d24) 0%, color-mix(in srgb, {darkAccentColor} 30%, #050608) 100%);"
                >
                  <div
                    data-circle
                    class="size-2.5 overflow-hidden"
                    style="border-radius: 50% !important;"
                  >
                    <img
                      data-circle
                      src={displayCover}
                      alt=""
                      class="size-full object-cover"
                      style="border-radius: 50% !important;"
                    />
                  </div>
                </div>
              </div>
            </div>
            <!-- Mini Player Bar -->
            <div
              class="ml-3.5 h-3 rounded-md flex items-center px-1 gap-1 border"
              style="background: {darkNav}; border-color: {darkBorder};"
            >
              <div class="size-1.5 rounded-xs bg-white/20"></div>
              <div class="flex-1 h-0.5 rounded-full bg-white/20">
                <div
                  class="w-1/2 h-full"
                  style="background: {darkAccentColor}"
                ></div>
              </div>
            </div>
          </div>

          <!-- Light Half -->
          <div
            class="relative w-1/2 h-full bg-[#fbf7ee] p-1.5 flex flex-col justify-between overflow-hidden"
          >
            <!-- Mini Content -->
            <div class="flex flex-col gap-1 pr-3.5">
              <div class="w-10 h-1.5 rounded-full bg-black/20"></div>
              <!-- Mini Hero Card -->
              <div
                class="rounded-lg bg-[#fffdf9] border border-black/5 p-1 flex items-center justify-between shadow-xs"
              >
                <div class="flex flex-col gap-0.5">
                  <div class="w-6 h-1 rounded-full bg-black/70"></div>
                  <div class="w-4 h-0.5 rounded-full bg-black/30"></div>
                  <div
                    class="mt-0.5 w-5 h-1.5 rounded-full"
                    style="background: {lightAccent}"
                  ></div>
                </div>
                <!-- Half turntable -->
                <div
                  data-circle
                  class="vinyl-disc size-6 overflow-hidden flex items-center justify-center shadow-xs relative"
                  style="border-radius: 50% !important; background: radial-gradient(circle at 50% 50%, color-mix(in srgb, {lightAccent} 65%, #1c1d24) 0%, color-mix(in srgb, {lightAccent} 30%, #050608) 100%);"
                >
                  <div
                    data-circle
                    class="size-2.5 overflow-hidden"
                    style="border-radius: 50% !important;"
                  >
                    <img
                      data-circle
                      src={displayCover}
                      alt=""
                      class="size-full object-cover"
                      style="border-radius: 50% !important;"
                    />
                  </div>
                </div>
              </div>
            </div>
            <!-- Mini Player Bar -->
            <div
              class="mr-3.5 h-3 rounded-md bg-[#fffdf9] border border-black/5 flex items-center px-1 gap-1 shadow-xs"
            >
              <div class="size-1.5 rounded-xs bg-black/20"></div>
              <div class="flex-1 h-0.5 rounded-full bg-black/10">
                <div
                  class="w-1/2 h-full"
                  style="background: {lightAccent}"
                ></div>
              </div>
            </div>
            <!-- Right mini dock -->
            <div
              class="absolute right-1 top-1 bottom-1 w-2.5 rounded-full bg-[#efe8dd] border border-black/5 flex flex-col items-center py-1 gap-1"
            >
              <span class="size-1 rounded-full bg-black/40"></span>
              <span
                class="size-1 rounded-full"
                style="background: {lightAccent}"
              ></span>
            </div>
          </div>
        </div>
      </button>
      <span
        class="text-xs {isSystemActive
          ? 'font-bold text-foreground'
          : 'font-medium text-muted-foreground'}"
      >
        {t("settings.themes.mode_system")}
      </span>
    </div>

    <!-- 2. DARK CARD (Chorus Brand Dark) -->
    <div class="flex flex-col items-center gap-2 shrink-0">
      <button
        type="button"
        onclick={(e) => onSelectMode("dark", e)}
        class="group relative h-[116px] w-[184px] overflow-hidden rounded-2xl border transition-[transform,border-color,box-shadow] duration-200 active:scale-[0.98] cursor-pointer {isDarkActive
          ? 'border-transparent ring-2 ring-white/90 shadow-lg scale-[1.02]'
          : 'border-transparent hover:border-transparent hover:shadow-md'}"
        style="background: {darkBg};"
        aria-label="Dark Theme"
      >
        <!-- Miniature Chorus-Deck Home (Image 2) -->
        {#if !pureBlack}
          <div
            class="pointer-events-none absolute inset-0 overflow-hidden"
            aria-hidden="true"
          >
            <div
              class="absolute -top-3 inset-x-0 h-16 opacity-75"
              style="background: radial-gradient(ellipse 75% 65% at 50% 10%, color-mix(in srgb, {darkAccentColor} 30%, transparent), transparent 75%);"
            ></div>
          </div>
        {/if}
        <div class="absolute inset-0 p-2 flex flex-col justify-between">
          <div class="flex gap-2">
            <!-- Left Dock -->
            <div
              class="w-3 rounded-full flex flex-col items-center py-1.5 gap-1 shrink-0 border"
              style="background: {darkNav}; border-color: {darkBorder};"
            >
              <span class="size-1 rounded-full bg-white/40"></span>
              <span
                class="size-1.5 rounded-full"
                style="background: {darkAccentColor}"
              ></span>
              <span class="size-1 rounded-full bg-white/30"></span>
              <span class="size-1 rounded-full bg-white/20"></span>
            </div>

            <!-- Main Feed -->
            <div class="flex-1 flex flex-col gap-1.5 min-w-0">
              <!-- Top Greeting -->
              <div class="flex items-center justify-between">
                <span class="w-14 h-1.5 rounded-full bg-white/30"></span>
                <span class="w-6 h-1 rounded-full bg-white/15"></span>
              </div>

              <!-- VinylHero Bento Card -->
              <div
                class="relative rounded-xl p-2 flex items-center justify-between overflow-hidden shadow-sm border"
                style="background: {darkCard}; border-color: {darkBorder};"
              >
                {#if !pureBlack}
                  <div
                    class="pointer-events-none absolute -bottom-2 -right-2 w-8 h-6 rounded-tl-[12px] opacity-45 blur-xs"
                    style="background: color-mix(in srgb, {darkAccentColor} 32%, transparent);"
                    aria-hidden="true"
                  ></div>
                {/if}
                <div class="relative z-10 flex flex-col gap-0.5 min-w-0">
                  <span class="w-10 h-1.5 rounded-full bg-white/80 font-bold"
                  ></span>
                  <span class="w-7 h-1 rounded-full bg-white/40"></span>
                  <!-- Play Pill -->
                  <div
                    class="mt-1 flex items-center justify-center px-2 py-0.5 rounded-full shadow-xs"
                    style="background: {darkAccentColor}; color: #000000;"
                  >
                    <span class="text-[7px] font-black uppercase tracking-wider"
                      >Play</span
                    >
                  </div>
                </div>

                <!-- Turntable Assembly -->
                {@render miniTurntable(darkAccentColor, true)}
              </div>
            </div>
          </div>

          <!-- Bottom Floating Player Bar -->
          <div
            class="h-4 rounded-lg flex items-center justify-between px-2 gap-2 shadow-xs border"
            style="background: {darkNav}; border-color: {darkBorder};"
          >
            <div class="flex items-center gap-1.5">
              <img
                src={displayCover}
                alt=""
                class="size-2.5 rounded-xs object-cover"
              />
              <span class="w-8 h-1 rounded-full bg-white/60"></span>
            </div>
            <!-- Seekbar & Play dot -->
            <div class="flex-1 h-0.5 rounded-full bg-white/20 overflow-hidden">
              <div
                class="w-2/5 h-full"
                style="background: {darkAccentColor}"
              ></div>
            </div>
            <span
              class="size-2 rounded-full flex items-center justify-center"
              style="background: {darkAccentColor}"
            ></span>
          </div>
        </div>
      </button>
      <span
        class="text-xs {isDarkActive
          ? 'font-bold text-foreground'
          : 'font-medium text-muted-foreground'}"
      >
        {t("settings.themes.mode_dark")}
      </span>
    </div>

    <!-- 3. LIGHT CARD (Chorus Brand Light) -->
    <div class="flex flex-col items-center gap-2 shrink-0">
      <button
        type="button"
        onclick={(e) => onSelectMode("light", e)}
        class="group relative h-[116px] w-[184px] overflow-hidden rounded-2xl border transition-[transform,border-color,box-shadow] duration-200 active:scale-[0.98] cursor-pointer {isLightActive
          ? 'border-transparent ring-2 ring-foreground shadow-lg scale-[1.02]'
          : 'border-transparent hover:border-transparent hover:shadow-md'}"
        style="background: #fbf7ee;"
        aria-label="Light Theme"
      >
        <!-- Miniature Chorus-Deck Home (Image 2) in Light Mode -->
        <div class="absolute inset-0 p-2 flex flex-col justify-between">
          <div class="flex gap-2">
            <!-- Left Dock -->
            <div
              class="w-3 rounded-full bg-[#efe8dd] flex flex-col items-center py-1.5 gap-1 shrink-0"
            >
              <span class="size-1 rounded-full bg-black/40"></span>
              <span
                class="size-1.5 rounded-full"
                style="background: {lightAccent}"
              ></span>
              <span class="size-1 rounded-full bg-black/30"></span>
              <span class="size-1 rounded-full bg-black/20"></span>
            </div>

            <!-- Main Feed -->
            <div class="flex-1 flex flex-col gap-1.5 min-w-0">
              <!-- Top Greeting -->
              <div class="flex items-center justify-between">
                <span class="w-14 h-1.5 rounded-full bg-black/30"></span>
                <span class="w-6 h-1 rounded-full bg-black/15"></span>
              </div>

              <!-- VinylHero Bento Card -->
              <div
                class="relative rounded-xl p-2 flex items-center justify-between overflow-hidden shadow-xs border border-black/5"
                style="background: #fffdf9;"
              >
                <div class="relative z-10 flex flex-col gap-0.5 min-w-0">
                  <span class="w-10 h-1.5 rounded-full bg-black/80 font-bold"
                  ></span>
                  <span class="w-7 h-1 rounded-full bg-black/40"></span>
                  <!-- Play Pill -->
                  <div
                    class="mt-1 flex items-center justify-center px-2 py-0.5 rounded-full shadow-xs"
                    style="background: {lightAccent}; color: #ffffff;"
                  >
                    <span class="text-[7px] font-black uppercase tracking-wider"
                      >Play</span
                    >
                  </div>
                </div>

                <!-- Turntable Assembly -->
                {@render miniTurntable(lightAccent, false)}
              </div>
            </div>
          </div>

          <!-- Bottom Floating Player Bar -->
          <div
            class="h-4 rounded-lg flex items-center justify-between px-2 gap-2 shadow-xs border border-black/5"
            style="background: #fffdf9;"
          >
            <div class="flex items-center gap-1.5">
              <img
                src={displayCover}
                alt=""
                class="size-2.5 rounded-xs object-cover"
              />
              <span class="w-8 h-1 rounded-full bg-black/60"></span>
            </div>
            <!-- Seekbar & Play dot -->
            <div class="flex-1 h-0.5 rounded-full bg-black/10 overflow-hidden">
              <div class="w-2/5 h-full" style="background: {lightAccent}"></div>
            </div>
            <span
              class="size-2 rounded-full flex items-center justify-center"
              style="background: {lightAccent}"
            ></span>
          </div>
        </div>
      </button>
      <span
        class="text-xs {isLightActive
          ? 'font-bold text-foreground'
          : 'font-medium text-muted-foreground'}"
      >
        {t("settings.themes.mode_light")}
      </span>
    </div>

    <!-- 4. PALETTE CARDS (Crimson, Cyan, Amber, Forest, Ocean, Purple, etc.) -->
    {#each PALETTES.filter((p) => p.id !== "brand") as pal (pal.id)}
      {@const isPalActive =
        !artworkAccent && !customAccent && activeThemeId === pal.id}
      {@const palSeed = pal.seedColor}
      {@const palAccent = palSeed}
      {@const palBg = isCurrentDark
        ? pureBlack
          ? "#000000"
          : `color-mix(in srgb, ${palAccent} 10%, #130e0c)`
        : "#fbf7ee"}
      {@const palCard = isCurrentDark
        ? pureBlack
          ? `color-mix(in srgb, ${palAccent} 12%, #08080a)`
          : `color-mix(in srgb, ${palAccent} 12%, #221a17)`
        : "#fffdf9"}
      {@const palNav = isCurrentDark
        ? pureBlack
          ? `color-mix(in srgb, color-mix(in srgb, ${palAccent} 14%, #08080a) 92%, transparent)`
          : `color-mix(in srgb, color-mix(in srgb, ${palAccent} 14%, #1e1715) 92%, transparent)`
        : "#efe8dd"}
      {@const palBorder = isCurrentDark
        ? pureBlack
          ? `color-mix(in srgb, ${palAccent} 18%, rgba(255, 255, 255, 0.08))`
          : `color-mix(in srgb, ${palAccent} 18%, rgba(243, 235, 227, 0.08))`
        : "rgba(0, 0, 0, 0.06)"}
      <div
        class="flex flex-col items-center gap-2 shrink-0 transition-opacity duration-200 {artworkAccent
          ? 'opacity-40'
          : ''}"
      >
        <button
          type="button"
          disabled={artworkAccent}
          aria-disabled={artworkAccent}
          title={artworkAccent
            ? t("settings.themes.artwork_accent_hint")
            : t(pal.nameKey)}
          onclick={() => {
            if (artworkAccent) return;
            onSelectTheme(pal.id);
          }}
          class="group relative h-[116px] w-[184px] overflow-hidden rounded-2xl border transition-all duration-200 {artworkAccent
            ? 'cursor-not-allowed border-transparent'
            : isPalActive
              ? 'border-transparent ring-2 ring-primary shadow-lg scale-[1.02] cursor-pointer'
              : 'border-transparent hover:border-transparent hover:shadow-md cursor-pointer'}"
          style="background: {palBg};"
          aria-label={t(pal.nameKey)}
        >
          <!-- Miniature Chorus-Deck Home in palette colors -->
          {#if isCurrentDark && !pureBlack}
            <div
              class="pointer-events-none absolute inset-0 overflow-hidden"
              aria-hidden="true"
            >
              <div
                class="absolute -top-3 inset-x-0 h-16 opacity-75"
                style="background: radial-gradient(ellipse 75% 65% at 50% 10%, color-mix(in srgb, {palAccent} 30%, transparent), transparent 75%);"
              ></div>
            </div>
          {/if}
          <div class="absolute inset-0 p-2 flex flex-col justify-between">
            <div class="flex gap-2">
              <!-- Left Dock -->
              <div
                class="w-3 rounded-full flex flex-col items-center py-1.5 gap-1 shrink-0 border"
                style="background: {palNav}; border-color: {palBorder};"
              >
                <span
                  class="size-1 rounded-full {isCurrentDark
                    ? 'bg-white/40'
                    : 'bg-black/40'}"
                ></span>
                <span
                  class="size-1.5 rounded-full"
                  style="background: {palAccent}"
                ></span>
                <span
                  class="size-1 rounded-full {isCurrentDark
                    ? 'bg-white/30'
                    : 'bg-black/30'}"
                ></span>
                <span
                  class="size-1 rounded-full {isCurrentDark
                    ? 'bg-white/20'
                    : 'bg-black/20'}"
                ></span>
              </div>

              <!-- Main Feed -->
              <div class="flex-1 flex flex-col gap-1.5 min-w-0">
                <!-- Top Greeting -->
                <div class="flex items-center justify-between">
                  <span
                    class="w-14 h-1.5 rounded-full {isCurrentDark
                      ? 'bg-white/30'
                      : 'bg-black/30'}"
                  ></span>
                  <span
                    class="w-6 h-1 rounded-full {isCurrentDark
                      ? 'bg-white/15'
                      : 'bg-black/15'}"
                  ></span>
                </div>

                <!-- VinylHero Bento Card -->
                <div
                  class="relative rounded-xl p-2 flex items-center justify-between overflow-hidden shadow-xs border"
                  style="background: {palCard}; border-color: {palBorder};"
                >
                  {#if isCurrentDark && !pureBlack}
                    <div
                      class="pointer-events-none absolute -bottom-2 -right-2 w-8 h-6 rounded-tl-[12px] opacity-45 blur-xs"
                      style="background: color-mix(in srgb, {palAccent} 32%, transparent);"
                      aria-hidden="true"
                    ></div>
                  {/if}
                  <div class="relative z-10 flex flex-col gap-0.5 min-w-0">
                    <span
                      class="w-10 h-1.5 rounded-full font-bold {isCurrentDark
                        ? 'bg-white/80'
                        : 'bg-black/80'}"
                    ></span>
                    <span
                      class="w-7 h-1 rounded-full {isCurrentDark
                        ? 'bg-white/40'
                        : 'bg-black/40'}"
                    ></span>
                    <!-- Play Pill -->
                    <div
                      class="mt-1 flex items-center justify-center px-2 py-0.5 rounded-full shadow-xs text-white"
                      style="background: {palAccent};"
                    >
                      <span
                        class="text-[7px] font-black uppercase tracking-wider"
                        >Play</span
                      >
                    </div>
                  </div>

                  <!-- Turntable Assembly -->
                  {@render miniTurntable(palAccent, isCurrentDark)}
                </div>
              </div>
            </div>

            <!-- Bottom Floating Player Bar -->
            <div
              class="h-4 rounded-lg flex items-center justify-between px-2 gap-2 shadow-xs border"
              style="background: {palNav}; border-color: {palBorder};"
            >
              <div class="flex items-center gap-1.5">
                <img
                  src={displayCover}
                  alt=""
                  class="size-2.5 rounded-xs object-cover"
                />
                <span
                  class="w-8 h-1 rounded-full {isCurrentDark
                    ? 'bg-white/60'
                    : 'bg-black/60'}"
                ></span>
              </div>
              <!-- Seekbar & Play dot -->
              <div
                class="flex-1 h-0.5 rounded-full {isCurrentDark
                  ? 'bg-white/20'
                  : 'bg-black/10'} overflow-hidden"
              >
                <div class="w-2/5 h-full" style="background: {palAccent}"></div>
              </div>
              <span
                class="size-2 rounded-full flex items-center justify-center"
                style="background: {palAccent}"
              ></span>
            </div>
          </div>
        </button>
        <span
          class="text-xs truncate max-w-[170px] {isPalActive && !artworkAccent
            ? 'font-bold text-foreground'
            : 'font-medium text-muted-foreground'}"
        >
          {t(pal.nameKey)}
        </span>
      </div>
    {/each}

    <!-- 5. CUSTOM ACCENT CARD -->
    <div
      class="flex flex-col items-center gap-2 shrink-0 transition-opacity duration-200 {artworkAccent
        ? 'opacity-40'
        : ''}"
    >
      <button
        type="button"
        disabled={artworkAccent}
        aria-disabled={artworkAccent}
        title={artworkAccent
          ? t("settings.themes.artwork_accent_hint")
          : t("settings.themes.palette_custom")}
        onclick={() => {
          if (artworkAccent) return;
          onOpenCustomPicker();
        }}
        class="group relative h-[116px] w-[184px] overflow-hidden rounded-2xl border transition-all duration-200 {artworkAccent
          ? 'cursor-not-allowed border-transparent'
          : isCustomCardActive
            ? 'border-transparent ring-2 ring-primary shadow-lg scale-[1.02] cursor-pointer'
            : 'border-transparent hover:border-transparent hover:shadow-md cursor-pointer'}"
        style="background: {customBg};"
        aria-label={t("settings.themes.palette_custom")}
      >
        {#if isCurrentDark && !pureBlack}
          <div
            class="pointer-events-none absolute inset-0 overflow-hidden"
            aria-hidden="true"
          >
            <div
              class="absolute -top-3 inset-x-0 h-16 opacity-75"
              style="background: radial-gradient(ellipse 75% 65% at 50% 10%, color-mix(in srgb, {customActiveAccent} 30%, transparent), transparent 75%);"
            ></div>
          </div>
        {/if}
        <div class="absolute inset-0 p-2 flex flex-col justify-between">
          <div class="flex gap-2">
            <!-- Left Dock -->
            <div
              class="w-3 rounded-full flex flex-col items-center py-1.5 gap-1 shrink-0 border"
              style="background: {customNav}; border-color: {customBorder};"
            >
              <span
                class="size-1 rounded-full {isCurrentDark
                  ? 'bg-white/40'
                  : 'bg-black/40'}"
              ></span>
              <span
                class="size-1.5 rounded-full {isCustomActive
                  ? ''
                  : 'bg-[conic-gradient(#f00,#ff0,#0f0,#0ff,#00f,#f0f,#f00)]'}"
                style={isCustomActive
                  ? `background: ${customColor}`
                  : undefined}
              ></span>
              <span
                class="size-1 rounded-full {isCurrentDark
                  ? 'bg-white/30'
                  : 'bg-black/30'}"
              ></span>
            </div>

            <!-- Main Feed -->
            <div class="flex-1 flex flex-col gap-1.5 min-w-0">
              <div class="flex items-center justify-between">
                <span
                  class="w-14 h-1.5 rounded-full {isCurrentDark
                    ? 'bg-white/30'
                    : 'bg-black/30'}"
                ></span>
                <span
                  class="size-2 rounded-full {isCustomActive
                    ? 'bg-primary'
                    : 'bg-muted-foreground'} flex items-center justify-center text-white"
                >
                  {#if isCustomActive}
                    <HugeiconsIcon icon={Tick02Icon} size={8} strokeWidth={3} />
                  {:else}
                    <HugeiconsIcon
                      icon={PlusSignIcon}
                      size={8}
                      strokeWidth={3}
                    />
                  {/if}
                </span>
              </div>

              <!-- VinylHero Bento Card -->
              <div
                class="relative rounded-xl p-2 flex items-center justify-between overflow-hidden shadow-xs border"
                style="background: {customCard}; border-color: {customBorder};"
              >
                {#if isCurrentDark && !pureBlack}
                  <div
                    class="pointer-events-none absolute -bottom-2 -right-2 w-8 h-6 rounded-tl-[12px] opacity-45 blur-xs"
                    style="background: color-mix(in srgb, {customActiveAccent} 32%, transparent);"
                    aria-hidden="true"
                  ></div>
                {/if}
                <div class="relative z-10 flex flex-col gap-0.5 min-w-0">
                  <span
                    class="w-10 h-1.5 rounded-full font-bold {isCurrentDark
                      ? 'bg-white/80'
                      : 'bg-black/80'}"
                  ></span>
                  <span
                    class="w-7 h-1 rounded-full {isCurrentDark
                      ? 'bg-white/40'
                      : 'bg-black/40'}"
                  ></span>
                  <div
                    class="mt-1 flex items-center justify-center px-2 py-0.5 rounded-full shadow-xs text-white {isCustomActive
                      ? ''
                      : 'bg-[conic-gradient(#f00,#ff0,#0f0,#0ff,#00f,#f0f,#f00)]'}"
                    style={isCustomActive
                      ? `background: ${customColor}`
                      : undefined}
                  >
                    <span class="text-[7px] font-black uppercase tracking-wider"
                      >{isCustomActive ? "Custom" : "Pick"}</span
                    >
                  </div>
                </div>

                <!-- Turntable Assembly -->
                {@render miniTurntable(
                  isCustomActive && customColor ? customColor : "#ec5464",
                  isCurrentDark,
                )}
              </div>
            </div>
          </div>

          <!-- Bottom Floating Player Bar -->
          <div
            class="h-4 rounded-lg flex items-center justify-between px-2 gap-2 shadow-xs border"
            style="background: {customNav}; border-color: {customBorder};"
          >
            <div class="flex items-center gap-1.5">
              <img
                src={displayCover}
                alt=""
                class="size-2.5 rounded-xs object-cover"
              />
              <span
                class="w-8 h-1 rounded-full {isCurrentDark
                  ? 'bg-white/60'
                  : 'bg-black/60'}"
              ></span>
            </div>
            <div
              class="flex-1 h-0.5 rounded-full {isCurrentDark
                ? 'bg-white/20'
                : 'bg-black/10'} overflow-hidden"
            >
              <div
                class="w-2/5 h-full {isCustomActive
                  ? ''
                  : 'bg-[conic-gradient(#f00,#ff0,#0f0,#0ff,#00f,#f0f,#f00)]'}"
                style={isCustomActive
                  ? `background: ${customColor}`
                  : undefined}
              ></div>
            </div>
            <span
              class="size-2 rounded-full flex items-center justify-center {isCustomActive
                ? ''
                : 'bg-[conic-gradient(#f00,#ff0,#0f0,#0ff,#00f,#f0f,#f00)]'}"
              style={isCustomActive ? `background: ${customColor}` : undefined}
            ></span>
          </div>
        </div>
      </button>
      <span
        class="text-xs {isCustomCardActive && !artworkAccent
          ? 'font-bold text-foreground'
          : 'font-medium text-muted-foreground'}"
      >
        {customAccent
          ? customAccent.toUpperCase()
          : t("settings.themes.palette_custom")}
      </span>
    </div>
  </div>
</div>
