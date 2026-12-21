<script lang="ts">
  // The Appearance tab. A miniature of the app beside the controls shows the result before the app
  // takes it.
  //
  // Performance is the reason for the shape. Every theme token lives on <html>, and a custom
  // property written there restyles the whole document: 160-200 ms on WebKitGTK (#217). The old
  // tint and roundness sliders and the colour picker wrote on every pointer move, so a drag queued
  // dozens of those and the slider itself stuttered. Now a drag only writes `draft`, which the
  // miniatures pick up as inline vars on themselves, and the app gets one write when the pointer
  // lets go (`onValueCommit`, ColorPicker's `onchange`). A click on a swatch or a palette is one
  // write too.
  import { untrack, type Snippet } from "svelte";
  import { open } from "$lib/ipc";
  import { mode, setMode, userPrefersMode } from "mode-watcher";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    Cancel01Icon,
    Tick02Icon,
    PlusSignIcon,
    MinusSignIcon,
    ArrowTurnBackwardIcon,
    SidebarLeftIcon,
  } from "@hugeicons/core-free-icons";
  import { Button } from "$lib/components/ui/button";
  import { Input } from "$lib/components/ui/input";
  import { Switch } from "$lib/components/ui/switch";
  import { Slider } from "$lib/components/ui/slider";
  import * as Select from "$lib/components/ui/select";
  import * as Popover from "$lib/components/ui/popover";
  import ColorPicker from "$lib/components/ColorPicker.svelte";
  import ThemePreviewCards from "$lib/components/ThemePreviewCards.svelte";
  import { LEVELS as ZOOM_LEVELS, setZoom, zoom } from "$lib/zoom.svelte";
  import { playback, toast } from "$lib/player.svelte";
  import { appIcon, chooseAppIcon } from "$lib/appicon.svelte";
  import { t, type TranslationKey } from "$lib/i18n.svelte";
  import {
    PALETTES,
    DEFAULT_BRAND_COLOR_LIGHT,
    DEFAULT_BRAND_COLOR_DARK,
    THEMES,
    FONTS,
    theme,
    appearance,
    setAppearance,
    custom,
    effective,
    applyTheme,
    setCustom,
    syncWindowEffects,
    syncMatugen,
    resetCustom,
    type DefaultOpenTab,
    type DefaultLibraryTab,
    selectBrandTheme,
    resetAllAppearance,
    toggleThemeWithCircularRipple,
    smoothThemeTransition,
    isDefaultCustom,
    readBack,
    familyName,
    fontAvailable,
    fileFonts,
    fileFamily,
    addFontFile,
    removeFontFile,
    registerFontFiles,
    onAccent,
    getArtHex,
    type Custom,
  } from "$lib/theme.svelte";

  const GROUP = "mb-7 last:mb-1";
  const LABEL =
    "mb-2 px-1 text-[11px] font-semibold uppercase tracking-[0.08em] text-muted-foreground";
  const CARD =
    "divide-y divide-border/50 overflow-hidden rounded-2xl border bg-card shadow-xs";

  const isDark = $derived(mode.current === "dark");

  // --- Live preview -----------------------------------------------------------------------------
  // What a drag in progress would set. Empty between drags; the miniatures read it over `custom`.
  let draft = $state<{
    accent?: string;
    radius?: number;
  }>({});
  const live = $derived({
    accent: draft.accent ?? custom.accent,
    radius: draft.radius ?? custom.radius,
    fontSans: custom.fontSans,
    fontHeading: custom.fontHeading,
  });

  function commit(patch: Partial<Custom>) {
    clearTimeout(commitTimer); // a click (reset, a swatch) must not be undone by a pending slider commit
    setCustom(patch);
    for (const k of Object.keys(patch)) delete draft[k as keyof typeof draft];
  }

  // Sliders commit through a short debounce. A pointer drag commits once anyway, but bits-ui
  // commits on every arrow key, and a held key repeats at ~30 Hz.
  let commitTimer: ReturnType<typeof setTimeout> | undefined;
  let dragRadius = $state<number | undefined>(undefined);
  function commitSoon(patch: Partial<Custom>) {
    clearTimeout(commitTimer);
    commitTimer = setTimeout(() => commit(patch), 150);
  }

  // --- Colours ----------------------------------------------------------------------------------
  const accentNow = $derived(live.accent?.toLowerCase() ?? null);
  const customAccent = $derived(accentNow);
  let pickerOpen = $state(false);

  // --- Scale ------------------------------------------------------------------------------------
  const zoomIndex = $derived(Math.max(0, ZOOM_LEVELS.indexOf(zoom.level)));
  const pct = (level: number) => `${Math.round(level * 100)}%`;

  // --- Font & Text -------------------------------------------------------------------------------
  /** Which entry in the font dropdown a resolved stack corresponds to. */
  const fontOptions = $derived([...FONTS, ...fileFonts()]);
  const matchFont = (stack: string) =>
    fontOptions.find((f) => familyName(f.value) === familyName(stack))?.value ??
    "custom";

  let isCustomFont = $state(false);
  let fontName = $state("");

  // Stepper settings matching Sonora
  const MIN_FONT = 10;
  const MAX_FONT = 24;
  const currentFontSize = $derived(custom.fontSize ?? 13);

  function stepFontSize(delta: number) {
    const next = Math.min(
      Math.max(currentFontSize + delta, MIN_FONT),
      MAX_FONT,
    );
    setCustom({ fontSize: next });
  }

  // Once per mount, which is once per visit to the tab: the dialog unmounts its content on close.
  untrack(() => {
    readBack();
    // Catches a font deleted while the app was running, not just between launches.
    registerFontFiles();
    const currentFont = effective.fontSans || effective.fontHeading;
    isCustomFont = matchFont(currentFont) === "custom";
    fontName = isCustomFont ? familyName(currentFont) : "";
  });

  function chooseFont(value: string) {
    isCustomFont = value === "custom";
    if (value === "custom") {
      fontName = familyName(effective.fontSans || effective.fontHeading);
    } else {
      setCustom({ fontSans: value, fontHeading: value });
    }
  }

  let fontTimer: ReturnType<typeof setTimeout> | undefined;

  function typeFont(name: string) {
    fontName = name;
    clearTimeout(fontTimer);
    fontTimer = setTimeout(() => {
      const val = name.trim() ? `'${name.trim()}', sans-serif` : null;
      setCustom({ fontSans: val, fontHeading: val });
    }, 300);
  }

  async function pickFontFiles() {
    const picked = await open({
      multiple: true,
      title: t("settings.themes.load_font_dialog"),
      filters: [
        {
          name: t("settings.themes.font_filter"),
          extensions: ["ttf", "otf", "woff", "woff2"],
        },
      ],
    });
    for (const path of picked ?? []) {
      try {
        toast.success(
          t("toasts.font_loaded", { name: await addFontFile(path) }),
        );
      } catch (e) {
        toast.error(String(e));
      }
    }
  }

  // --- App icon ---------------------------------------------------------------------------------
  async function pickAppIcon() {
    try {
      const picked = await open({
        title: t("settings.themes.app_icon_dialog"),
        filters: [
          { name: t("settings.themes.app_icon_filter"), extensions: ["png"] },
        ],
      });
      if (typeof picked !== "string") return;
      await chooseAppIcon(picked);
      toast.success(t("toasts.app_icon_set"));
    } catch (e) {
      toast.error(String(e));
    }
  }

  async function resetAppIcon() {
    try {
      await chooseAppIcon(null);
    } catch (e) {
      toast.error(String(e));
    }
  }

  function resetAll() {
    clearTimeout(commitTimer);
    resetAllAppearance({
      pureBlack: true,
      artworkAccent: true,
      artworkBackground: true,
      matugen: false,
      blurPlaylistHeader: false,
      nowPlayingPill: true,
      classicPlayer: false,
      coverLyricRomanized: false,
      openPlayerOnPlay: true,
      emptyClickTogglesPlayer: true,
      fullScreenLyrics: true,
      fullScreenQueue: false,
      fullScreenPanel: "lyrics",
      fullscreenControlsAutohide: "auto",
      useOsFullscreen: true,
      ambientMotion: false,
      blurLyrics: true,
      visualizerStyle: "wave",
      visualizerViews: { artwork: true, lyrics: true, queue: true },
      visualizerAbsolute: false,
      fullScreenClock: false,
      fullScreenClockSide: "right",
      fullScreenClockFormat: "auto",
      blurWindow: true,
      blurUi: true,
      smoothScroll: true,
      backdropStyle: "mesh",
      meshIntensity: 1.0,
      backdropCrossfadeMs: 900,
      lyricsQueueBlur: true,
      reduceBackdropMotion: false,
      coverArtStyle: "card",
      vinylTonearm: true,
      sliderStyle: "default",
      showCodecOnPlayer: false,
      miniPlayerStyle: "default",
      lyricsConvertedSyllable: false,
      lyricsConvertedSynced: false,
      neuralVocalAlignment: true,
      romanizationEnabled: true,
      romanizeAsMain: false,
      defaultOpenTab: "/",
      defaultLibraryTab: "all",
      libraryQuickCards: {
        liked: true,
        downloaded: true,
        exported: true,
        top: true,
        cached: true,
      },
    });
    setZoom(1);
    setMode("system");
    draft = {};
    isCustomFont = false;
    fontName = "";
  }
</script>

<!-- Same row as the Discord tab: the description runs the full width under the title and control,
     because this column shares the dialog with the preview. -->
{#snippet row(o: {
  title: string;
  desc?: string;
  badge?: string;
  control?: Snippet;
  below?: Snippet;
})}
  <div data-setting-row class="px-4 py-3.5">
    <div class="flex min-h-8 items-center justify-between gap-4">
      <div class="flex min-w-0 items-center gap-2">
        <span class="text-sm font-medium">{o.title}</span>
        {#if o.badge}
          <span
            class="rounded-full bg-primary/12 px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-primary"
          >
            {o.badge}
          </span>
        {/if}
      </div>
      {#if o.control}
        <div class="shrink-0">{@render o.control()}</div>
      {/if}
    </div>
    {#if o.desc}
      <p class="mt-1 max-w-prose text-xs leading-relaxed text-muted-foreground">
        {o.desc}
      </p>
    {/if}
    {#if o.below}
      <div class="mt-3">{@render o.below()}</div>
    {/if}
  </div>
{/snippet}

<!-- A small reset beside a control that has been moved off the theme's value. Kept in the layout
     (invisible) when there is nothing to reset, so the row does not shift when it appears. -->
{#snippet resetIcon(on: boolean, onclick: () => void)}
  <Button
    variant="ghost"
    size="icon-sm"
    class="text-muted-foreground {on ? '' : 'invisible'}"
    aria-label={t("common.reset")}
    title={t("common.reset")}
    {onclick}
  >
    <HugeiconsIcon icon={ArrowTurnBackwardIcon} size={15} strokeWidth={2} />
  </Button>
{/snippet}

<!-- relative: see the content pane in SettingsDialog (#406). -->
<div
  class="relative min-w-0 flex-1 overflow-y-auto overflow-x-hidden px-6 py-4"
>
  <section class={GROUP}>
    <h3 class={LABEL}>{t("settings.sections.theme")}</h3>
    <div data-settings-card class={CARD}>
      <div class="p-4 pb-2">
        <div class="mb-3 flex items-center justify-between">
          <div>
            <span class="text-sm font-semibold"
              >{t("settings.sections.theme")}</span
            >
            <p class="text-xs text-muted-foreground">
              {t("settings.themes.accent_hint")}
            </p>
          </div>
        </div>
        <ThemePreviewCards
          activeThemeId={theme.id}
          activeMode={userPrefersMode.current}
          {customAccent}
          artworkAccent={appearance.artworkAccent}
          artColor={getArtHex()}
          pureBlack={appearance.pureBlack}
          coverUrl={playback.now?.thumbnail}
          trackTitle={playback.now?.title || "TACTIC"}
          trackArtist={playback.now?.artists || "Daoko"}
          onSelectMode={(m, e) => {
            toggleThemeWithCircularRipple(e, () => {
              selectBrandTheme();
              setMode(m);
            });
          }}
          onSelectTheme={(id) => {
            commit({ accent: null });
            applyTheme(id);
          }}
          onOpenCustomPicker={() => {
            pickerOpen = true;
          }}
        />
      </div>

      <!-- Custom Color Popover Anchor -->
      <Popover.Root
        bind:open={pickerOpen}
        onOpenChange={(o) => {
          if (o) readBack();
          else draft.accent = undefined;
        }}
      >
        <Popover.Trigger class="hidden" />
        <Popover.Content side="top" align="center" class="w-auto p-4 z-50">
          <ColorPicker
            value={live.accent ?? effective.accent}
            oninput={(hex) => (draft.accent = hex)}
            onchange={(hex) => commit({ accent: hex })}
          />
        </Popover.Content>
      </Popover.Root>

      {@render row({
        title: t("settings.themes.artwork_accent"),
        desc: t("settings.themes.artwork_accent_hint"),
        control: artworkAccentSwitch,
      })}
      {@render row({
        title: t("settings.themes.matugen"),
        desc: t("settings.themes.matugen_hint"),
        control: matugenSwitch,
      })}
      {@render row({
        title: t("settings.themes.pure_black"),
        desc: t("settings.themes.pure_black_hint"),
        control: pureBlackSwitch,
      })}
    </div>
  </section>

  <section class={GROUP}>
    <h3 class={LABEL}>{t("settings.sections.interface")}</h3>
    <div data-settings-card class={CARD}>
      {@render row({
        title: t("settings.themes.zoom"),
        desc: t("settings.themes.zoom_hint"),
        control: zoomStepper,
      })}
      {@render row({
        title: t("settings.themes.app_icon"),
        desc: t("settings.themes.app_icon_hint"),
        control: appIconButtons,
      })}
      {@render row({
        title: t("settings.themes.blur_playlist_header"),
        desc: t("settings.themes.blur_playlist_header_hint"),
        control: blurHeaderSwitch,
      })}
      {@render row({
        title: t("settings.themes.now_playing_pill"),
        desc: t("settings.themes.now_playing_pill_hint"),
        control: nowPlayingPillSwitch,
      })}
      {@render row({
        title: t("settings.themes.smooth_scroll"),
        desc: t("settings.themes.smooth_scroll_hint"),
        control: smoothScrollSwitch,
      })}
      {@render row({
        title: t("settings.themes.default_open_tab"),
        desc: t("settings.themes.default_open_tab_hint"),
        control: defaultOpenTabSelect,
      })}
      {@render row({
        title: t("settings.themes.default_library_tab"),
        desc: t("settings.themes.default_library_tab_hint"),
        control: defaultLibraryTabSelect,
      })}
    </div>
  </section>

  <section class={GROUP}>
    <h3 class={LABEL}>{t("settings.sections.library")}</h3>
    <div data-settings-card class={CARD}>
      {@render row({
        title: t("settings.themes.lib_card_liked"),
        control: libCardLikedSwitch,
      })}
      {@render row({
        title: t("settings.themes.lib_card_downloaded"),
        control: libCardDownloadedSwitch,
      })}
      {@render row({
        title: t("settings.themes.lib_card_exported"),
        control: libCardExportedSwitch,
      })}
      {@render row({
        title: t("settings.themes.lib_card_top"),
        control: libCardTopSwitch,
      })}
      {@render row({
        title: t("settings.themes.lib_card_cached"),
        control: libCardCachedSwitch,
      })}
    </div>
  </section>

  <section class={GROUP}>
    <h3 class={LABEL}>
      <span class="inline-flex items-center gap-1.5">
        <HugeiconsIcon icon={SidebarLeftIcon} size={14} />
        {t("settings.sections.window")}
      </span>
    </h3>
    <div data-settings-card class={CARD}>
      {@render row({
        title: t("settings.themes.blur_window"),
        desc: t("settings.themes.blur_window_hint"),
        control: blurWindowSwitch,
      })}
      {@render row({
        title: t("settings.themes.blur_ui"),
        desc: t("settings.themes.blur_ui_hint"),
        control: blurUiSwitch,
      })}
    </div>
  </section>

  <section class={GROUP}>
    <h3 class={LABEL}>{t("settings.sections.text")}</h3>
    <div data-settings-card class={CARD}>
      {@render row({
        title: t("settings.themes.font_size"),
        control: fontSizeStepper,
      })}
      {@render row({
        title: t("settings.themes.load_font_file"),
        desc: t("settings.themes.load_font_file_hint"),
        control: addFontButton,
        below: custom.fontFiles.length ? fontFileList : undefined,
      })}
    </div>
  </section>

  <section class={GROUP}>
    <div
      data-settings-card
      class="{CARD} flex items-center justify-between gap-4 p-4"
    >
      <div>
        <span class="text-sm font-medium">{t("common.reset")}</span>
        <p class="text-xs text-muted-foreground">
          {t("settings.themes.reset_theme_hint")}
        </p>
      </div>
      <Button
        variant="outline"
        size="sm"
        disabled={isDefaultCustom()}
        onclick={resetAll}
      >
        <HugeiconsIcon icon={ArrowTurnBackwardIcon} size={15} strokeWidth={2} />
        {t("common.reset")}
      </Button>
    </div>
  </section>
</div>

{#snippet pureBlackSwitch()}
  <Switch
    checked={appearance.pureBlack}
    onCheckedChange={(checked) =>
      smoothThemeTransition(() => setAppearance({ pureBlack: checked }))}
  />
{/snippet}

{#snippet blurWindowSwitch()}
  <Switch
    checked={appearance.blurWindow}
    onCheckedChange={(checked) => {
      setAppearance({ blurWindow: checked });
      syncWindowEffects(checked);
    }}
  />
{/snippet}

{#snippet matugenSwitch()}
  <Switch
    checked={appearance.matugen}
    onCheckedChange={(checked) => {
      smoothThemeTransition(() => setAppearance({ matugen: checked }));
      syncMatugen();
    }}
  />
{/snippet}

{#snippet defaultOpenTabSelect()}
  <Select.Root
    type="single"
    value={appearance.defaultOpenTab}
    onValueChange={(v) => setAppearance({ defaultOpenTab: v as DefaultOpenTab })}
  >
    <Select.Trigger class="h-8 w-40 text-xs">
      {appearance.defaultOpenTab === "/search"
        ? t("settings.themes.default_open_tab_search")
        : appearance.defaultOpenTab === "/library"
          ? t("settings.themes.default_open_tab_library")
          : t("settings.themes.default_open_tab_home")}
    </Select.Trigger>
    <Select.Content>
      <Select.Item value="/">{t("settings.themes.default_open_tab_home")}</Select.Item>
      <Select.Item value="/search">{t("settings.themes.default_open_tab_search")}</Select.Item>
      <Select.Item value="/library">{t("settings.themes.default_open_tab_library")}</Select.Item>
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet defaultLibraryTabSelect()}
  {@const labels: Record<DefaultLibraryTab, string> = {
    all: "All",
    playlists: "Playlists",
    albums: "Albums",
    artists: "Artists",
    songs: "Songs",
    local: "Local",
    uploads: "Uploads",
  }}
  <Select.Root
    type="single"
    value={appearance.defaultLibraryTab}
    onValueChange={(v) => setAppearance({ defaultLibraryTab: v as DefaultLibraryTab })}
  >
    <Select.Trigger class="h-8 w-40 text-xs">
      {labels[appearance.defaultLibraryTab] ?? "All"}
    </Select.Trigger>
    <Select.Content>
      {#each Object.entries(labels) as [val, label] (val)}
        <Select.Item value={val}>{label}</Select.Item>
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet libCardLikedSwitch()}
  <Switch
    checked={appearance.libraryQuickCards.liked}
    onCheckedChange={(checked) =>
      setAppearance({
        libraryQuickCards: { ...appearance.libraryQuickCards, liked: checked },
      })}
  />
{/snippet}
{#snippet libCardDownloadedSwitch()}
  <Switch
    checked={appearance.libraryQuickCards.downloaded}
    onCheckedChange={(checked) =>
      setAppearance({
        libraryQuickCards: { ...appearance.libraryQuickCards, downloaded: checked },
      })}
  />
{/snippet}
{#snippet libCardExportedSwitch()}
  <Switch
    checked={appearance.libraryQuickCards.exported}
    onCheckedChange={(checked) =>
      setAppearance({
        libraryQuickCards: { ...appearance.libraryQuickCards, exported: checked },
      })}
  />
{/snippet}
{#snippet libCardTopSwitch()}
  <Switch
    checked={appearance.libraryQuickCards.top}
    onCheckedChange={(checked) =>
      setAppearance({
        libraryQuickCards: { ...appearance.libraryQuickCards, top: checked },
      })}
  />
{/snippet}
{#snippet libCardCachedSwitch()}
  <Switch
    checked={appearance.libraryQuickCards.cached}
    onCheckedChange={(checked) =>
      setAppearance({
        libraryQuickCards: { ...appearance.libraryQuickCards, cached: checked },
      })}
  />
{/snippet}

{#snippet blurUiSwitch()}
  <Switch
    checked={appearance.blurUi}
    onCheckedChange={(checked) =>
      smoothThemeTransition(() => setAppearance({ blurUi: checked }))}
  />
{/snippet}

{#snippet radiusValue()}
  <div class="flex items-center gap-1">
    <span class="font-mono text-xs text-muted-foreground tabular-nums">
      {Math.round((dragRadius ?? effective.radius) * 16)}px
    </span>
    {@render resetIcon(custom.radius !== null, () => {
      if (typeof document !== "undefined") {
        document.documentElement.style.removeProperty("--radius");
      }
      commit({ radius: null });
    })}
  </div>
{/snippet}

{#snippet radiusSlider()}
  <Slider
    type="single"
    aria-label={t("a11y.roundness")}
    max={1.5}
    step={0.01}
    value={dragRadius ?? effective.radius}
    onValueChange={(radius) => {
      if (radius !== undefined) dragRadius = radius;
    }}
    onValueCommit={(radius) => {
      dragRadius = undefined;
      commit({ radius });
    }}
  />
{/snippet}

<!-- A stepper rather than a dropdown: the next size up or down is the usual change, and the middle
     shows where you are. Clicking the number goes back to 100%. -->
{#snippet zoomStepper()}
  <div class="flex items-center rounded-lg bg-muted p-0.5">
    <button
      type="button"
      onclick={() => setZoom(ZOOM_LEVELS[zoomIndex - 1])}
      disabled={zoomIndex === 0}
      aria-label={t("dialogs.shortcuts.zoom_out")}
      class="flex size-7 cursor-pointer items-center justify-center rounded-md text-muted-foreground transition-colors hover:bg-background hover:text-foreground disabled:pointer-events-none disabled:opacity-40"
    >
      <HugeiconsIcon icon={MinusSignIcon} size={14} strokeWidth={2.2} />
    </button>
    <button
      type="button"
      onclick={() => setZoom(1)}
      aria-label="{t('a11y.zoom')}: {pct(zoom.level)}"
      title={t("dialogs.shortcuts.reset_zoom")}
      class="h-7 w-14 cursor-pointer rounded-md text-xs font-medium tabular-nums transition-colors hover:bg-background"
    >
      {pct(zoom.level)}
    </button>
    <button
      type="button"
      onclick={() => setZoom(ZOOM_LEVELS[zoomIndex + 1])}
      disabled={zoomIndex === ZOOM_LEVELS.length - 1}
      aria-label={t("dialogs.shortcuts.zoom_in")}
      class="flex size-7 cursor-pointer items-center justify-center rounded-md text-muted-foreground transition-colors hover:bg-background hover:text-foreground disabled:pointer-events-none disabled:opacity-40"
    >
      <HugeiconsIcon icon={PlusSignIcon} size={14} strokeWidth={2.2} />
    </button>
  </div>
{/snippet}

{#snippet artworkAccentSwitch()}<Switch
    checked={appearance.artworkAccent}
    disabled={appearance.matugen}
    onCheckedChange={(on) =>
      smoothThemeTransition(() => setAppearance({ artworkAccent: on }))}
  />{/snippet}
{#snippet blurHeaderSwitch()}<Switch
    checked={appearance.blurPlaylistHeader}
    onCheckedChange={(on) => setAppearance({ blurPlaylistHeader: on })}
  />{/snippet}
{#snippet nowPlayingPillSwitch()}<Switch
    checked={appearance.nowPlayingPill}
    onCheckedChange={(on) => setAppearance({ nowPlayingPill: on })}
  />{/snippet}
{#snippet smoothScrollSwitch()}<Switch
    checked={appearance.smoothScroll}
    onCheckedChange={(on) => setAppearance({ smoothScroll: on })}
  />{/snippet}

{#snippet fontSelect()}
  <Select.Root
    type="single"
    value={isCustomFont
      ? "custom"
      : matchFont(effective.fontSans || effective.fontHeading)}
    onValueChange={(v) => chooseFont(v)}
  >
    <Select.Trigger
      class="w-44 shrink-0 rounded-full"
      aria-label={t("settings.themes.font")}
    >
      <span
        class="min-w-0 flex-1 truncate text-left"
        style="font-family:{effective.fontSans || effective.fontHeading}"
      >
        {isCustomFont
          ? t("common.custom")
          : familyName(effective.fontSans || effective.fontHeading) ||
            t("settings.themes.font_default")}
      </span>
    </Select.Trigger>
    <!-- max-w: a loaded font's name is whatever the file was called, and the dropdown grows to
		     its widest item. -->
    <Select.Content class="max-w-64">
      {#each FONTS as f (f.value)}
        <Select.Item value={f.value} label={f.label}>
          <span class="block truncate" style="font-family:{f.value}"
            >{f.label}</span
          >
        </Select.Item>
      {/each}
      {#if custom.fontFiles.length}
        <Select.Group>
          <Select.GroupHeading
            >{t("settings.themes.your_fonts")}</Select.GroupHeading
          >
          {#each fileFonts() as f (f.value)}
            <Select.Item value={f.value} label={f.label}>
              <span class="block truncate" style="font-family:{f.value}"
                >{f.label}</span
              >
            </Select.Item>
          {/each}
        </Select.Group>
      {/if}
      <Select.Item value="custom" label={t("common.custom")}
        >{t("settings.themes.custom_font")}</Select.Item
      >
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet fontInput()}
  <Input
    value={fontName}
    oninput={(e) => typeFont(e.currentTarget.value)}
    placeholder={t("settings.themes.font_placeholder")}
    aria-label={t("settings.themes.font")}
    spellcheck={false}
    style="font-family:{effective.fontSans || effective.fontHeading}"
  />
  <!-- Probes the *applied* family, not the half-typed one: measuring a font on every keystroke is
	     the other half of #97, and a name mid-typing is never installed anyway. -->
  {#if fontName.trim() && !fontAvailable(familyName(effective.fontSans || effective.fontHeading))}
    <p class="mt-1.5 text-xs text-muted-foreground">
      {t("settings.themes.font_not_installed")}
    </p>
  {/if}
{/snippet}

{#snippet fontSizeStepper()}
  <div class="flex items-center gap-2">
    <Button
      variant="outline"
      size="icon-sm"
      disabled={currentFontSize <= MIN_FONT}
      onclick={() => stepFontSize(-1)}
      aria-label={t("settings.themes.font_size_smaller")}
      class="size-8 rounded-full"
    >
      <HugeiconsIcon icon={MinusSignIcon} size={14} strokeWidth={2.2} />
    </Button>
    <span class="w-12 text-center text-sm font-medium tabular-nums">
      {currentFontSize} px
    </span>
    <Button
      variant="outline"
      size="icon-sm"
      disabled={currentFontSize >= MAX_FONT}
      onclick={() => stepFontSize(1)}
      aria-label={t("settings.themes.font_size_larger")}
      class="size-8 rounded-full"
    >
      <HugeiconsIcon icon={PlusSignIcon} size={14} strokeWidth={2.2} />
    </Button>
  </div>
{/snippet}

{#snippet addFontButton()}
  <Button variant="outline" size="sm" class="shrink-0" onclick={pickFontFiles}
    >{t("settings.themes.add_font")}</Button
  >
{/snippet}

{#snippet fontFileList()}
  <div class="flex flex-col gap-1.5">
    {#each custom.fontFiles as path (path)}
      <div
        class="flex items-center gap-3 rounded-lg bg-secondary/60 py-1.5 pr-1.5 pl-3 text-sm"
      >
        <!-- The name is the identity; the path only earns a tooltip. A font called
				     BigBlueTerm437NerdFontMono-Regular is wider than the modal. -->
        <span
          class="min-w-0 flex-1 truncate"
          style="font-family:'{fileFamily(path)}'"
          title={path}
        >
          {fileFamily(path)}
        </span>
        <button
          type="button"
          onclick={() => removeFontFile(path)}
          aria-label={t("a11y.remove_font", { name: fileFamily(path) })}
          class="flex size-6 shrink-0 cursor-pointer items-center justify-center rounded text-muted-foreground transition-colors hover:bg-accent hover:text-accent-foreground"
        >
          <HugeiconsIcon icon={Cancel01Icon} size={14} />
        </button>
      </div>
    {/each}
  </div>
{/snippet}

{#snippet appIconButtons()}
  <div class="flex shrink-0 items-center gap-2">
    <img src={appIcon.src} alt="" class="size-7 rounded" />
    <Button variant="outline" size="sm" onclick={pickAppIcon}
      >{t("settings.themes.app_icon_pick")}</Button
    >
    <Button variant="ghost" size="sm" onclick={resetAppIcon}
      >{t("common.reset")}</Button
    >
  </div>
{/snippet}
