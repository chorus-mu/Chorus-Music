<script lang="ts">
  import type { Snippet } from "svelte";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    ArrowDown01Icon,
    Cancel01Icon,
    Tick02Icon,
  } from "@hugeicons/core-free-icons";
  import { Button } from "$lib/components/ui/button";
  import { Switch } from "$lib/components/ui/switch";
  import { Slider } from "$lib/components/ui/slider";
  import * as Select from "$lib/components/ui/select";
  import * as Popover from "$lib/components/ui/popover";
  import PlayerBackdrop from "$lib/components/PlayerBackdrop.svelte";
  import WaveVisualizer from "$lib/components/WaveVisualizer.svelte";
  import LogoMark from "$lib/components/LogoMark.svelte";
  import { playback } from "$lib/player.svelte";
  import { thumb } from "$lib/thumb";
  import {
    appearance,
    setAppearance,
    BACKDROP_STYLES,
    COVER_ART_STYLES,
    SLIDER_STYLES,
    MINI_PLAYER_STYLES,
    type BackdropStyle,
    type CoverArtStyle,
    type SliderStyle,
    type MiniPlayerStyle,
  } from "$lib/theme.svelte";
  import { t, type TranslationKey } from "$lib/i18n.svelte";

  let { visible = true }: { visible?: boolean } = $props();

  const GROUP = "mb-7 last:mb-1";
  const LABEL =
    "mb-2 px-1 text-[11px] font-semibold uppercase tracking-[0.08em] text-muted-foreground";
  const CARD =
    "divide-y divide-border/50 overflow-hidden rounded-2xl border bg-card shadow-xs";

  const previewArt = $derived(thumb(playback.now?.thumbnail, 120));
  let showInOpen = $state(false);
  let draftMesh = $state<number | undefined>(undefined);
  let draftFade = $state<number | undefined>(undefined);
</script>

{#snippet row(o: {
  title: string;
  desc?: string;
  control?: Snippet;
  below?: Snippet;
})}
  <div data-setting-row class="px-4 py-3.5">
    <div class="flex items-center justify-between gap-4">
      <span class="min-w-0 text-sm font-medium">{o.title}</span>
      {#if o.control}
        <div class="flex shrink-0 items-center gap-1.5">{@render o.control()}</div>
      {/if}
    </div>
    {#if o.below}
      <div class="mt-3">{@render o.below()}</div>
    {/if}
    {#if o.desc}
      <p class="mt-2 text-xs leading-relaxed text-muted-foreground">{o.desc}</p>
    {/if}
  </div>
{/snippet}

<!-- Now playing (Full Screen Stage, Ambient, Visualizer & Controls) -->
<section class={GROUP}>
  <h3 class={LABEL}>{t("player.now_playing")}</h3>

  <!-- Live Now Playing Preview Card -->
  <div
    class="relative mb-4 flex h-44 flex-col items-center justify-center overflow-hidden rounded-2xl border border-transparent bg-background p-4 shadow-xs"
  >
    {#if appearance.artworkBackground}
      <PlayerBackdrop coverUrl={previewArt} motion={appearance.ambientMotion} />
    {/if}
    <div class="relative z-10 flex flex-col items-center text-center">
      {#if previewArt}
        <img
          src={previewArt}
          alt=""
          class="size-20 rounded-xl object-cover shadow-lg ring-1 ring-white/10"
        />
      {:else}
        <div
          class="flex size-20 items-center justify-center rounded-xl bg-muted text-muted-foreground/30"
        >
          <LogoMark class="size-10" />
        </div>
      {/if}
      <p class="mt-2.5 max-w-56 truncate text-xs font-semibold text-foreground">
        {playback.now?.title ?? t("player.now_playing")}
      </p>
      {#if playback.now?.artists}
        <p class="max-w-56 truncate text-[11px] text-muted-foreground">
          {playback.now.artists}
        </p>
      {/if}
    </div>
    <div class="pointer-events-none absolute inset-x-0 bottom-0 h-14">
      <WaveVisualizer style={appearance.visualizerStyle} preview active={visible} />
    </div>
  </div>

  <div data-settings-card class={CARD}>
    {@render row({
      title: t("settings.themes.artwork_background"),
      desc: t("settings.themes.artwork_background_hint"),
      control: artworkBgSwitch,
    })}
    {#if appearance.artworkBackground}
      {@render row({
        title: t("settings.themes.backdrop_style"),
        desc: t("settings.themes.backdrop_style_hint"),
        control: backdropStyleSelect,
      })}
      {#if appearance.backdropStyle === "mesh"}
        {@render row({
          title: t("settings.themes.mesh_intensity"),
          desc: t("settings.themes.mesh_intensity_hint"),
          control: meshIntensityReadout,
          below: meshIntensitySlider,
        })}
        {@render row({
          title: t("settings.themes.backdrop_crossfade"),
          desc: t("settings.themes.backdrop_crossfade_hint"),
          control: backdropCrossfadeReadout,
          below: backdropCrossfadeSlider,
        })}
      {/if}
      {@render row({
        title: t("settings.themes.lyrics_queue_blur"),
        desc: t("settings.themes.lyrics_queue_blur_hint"),
        control: lyricsQueueBlurSwitch,
      })}
      {@render row({
        title: t("settings.themes.reduce_backdrop_motion"),
        desc: t("settings.themes.reduce_backdrop_motion_hint"),
        control: reduceBackdropMotionSwitch,
      })}
      {@render row({
        title: t("settings.themes.ambient_motion"),
        desc: t("settings.themes.ambient_motion_hint"),
        control: ambientMotionSwitch,
      })}
    {/if}
    {@render row({
      title: t("settings.themes.visualizer"),
      below: visualizerCards,
    })}
    {#if appearance.visualizerStyle !== "none"}
      {@render row({
        title: t("settings.themes.visualizer_show_in"),
        control: visualizerShowInControl,
      })}
      {@render row({
        title: t("settings.themes.visualizer_ignore_volume"),
        control: visualizerAbsoluteSwitch,
      })}
    {/if}
    {@render row({
      title: t("settings.themes.full_screen_autohide"),
      desc: t("settings.themes.full_screen_autohide_hint"),
      control: fullscreenAutohideSegmented,
    })}
    {@render row({
      title: t("settings.themes.use_os_fullscreen"),
      desc: t("settings.themes.use_os_fullscreen_hint"),
      control: useOsFullscreenSwitch,
    })}
    {@render row({
      title: t("settings.themes.blur_lyrics"),
      desc: t("settings.themes.blur_lyrics_hint"),
      control: blurLyricsSwitch,
    })}
  </div>
</section>

<!-- Player View -->
<section class={GROUP}>
  <h3 class={LABEL}>{t("settings.sections.player_view")}</h3>
  <div data-settings-card class={CARD}>
    {@render row({
      title: t("settings.themes.classic_player"),
      desc: t("settings.themes.classic_player_hint"),
      control: classicPlayerSwitch,
    })}
    {@render row({
      title: t("settings.themes.cover_art_style"),
      desc: t("settings.themes.cover_art_style_hint"),
      control: coverArtStyleSelect,
    })}
    {#if appearance.coverArtStyle === "vinyl"}
      {@render row({
        title: t("settings.themes.vinyl_tonearm"),
        desc: t("settings.themes.vinyl_tonearm_hint"),
        control: vinylTonearmSwitch,
      })}
    {/if}
    {@render row({
      title: t("settings.themes.slider_style"),
      desc: t("settings.themes.slider_style_hint"),
      control: sliderStyleSelect,
    })}
    {@render row({
      title: t("settings.themes.show_codec"),
      desc: t("settings.themes.show_codec_hint"),
      control: showCodecSwitch,
    })}
    {@render row({
      title: t("settings.themes.mini_player_style"),
      desc: t("settings.themes.mini_player_style_hint"),
      control: miniPlayerStyleSelect,
    })}
    {@render row({
      title: t("settings.themes.cover_lyric_romanized"),
      desc: t("settings.themes.cover_lyric_romanized_hint"),
      control: coverLyricRomanizedSwitch,
    })}
    {@render row({
      title: t("settings.themes.open_player"),
      desc: t("settings.themes.open_player_hint"),
      control: openPlayerSwitch,
    })}
    {@render row({
      title: t("settings.themes.empty_click_player"),
      desc: t("settings.themes.empty_click_player_hint"),
      control: emptyClickSwitch,
    })}
    {@render row({
      title: t("settings.themes.full_screen_clock"),
      desc: t("settings.themes.full_screen_clock_hint"),
      control: fullScreenClockSwitch,
    })}
    {#if appearance.fullScreenClock}
      {@render row({
        title: t("settings.themes.full_screen_clock_side"),
        control: fullScreenClockSideSelect,
      })}
      {@render row({
        title: t("settings.themes.full_screen_clock_format"),
        control: fullScreenClockFormatSelect,
      })}
    {/if}
  </div>
</section>

{#snippet artworkBgSwitch()}<Switch
    checked={appearance.artworkBackground}
    onCheckedChange={(on) => setAppearance({ artworkBackground: on })}
  />{/snippet}
{#snippet ambientMotionSwitch()}<Switch
    checked={appearance.ambientMotion}
    onCheckedChange={(on) => setAppearance({ ambientMotion: on })}
  />{/snippet}
{#snippet visualizerAbsoluteSwitch()}<Switch
    checked={appearance.visualizerAbsolute}
    onCheckedChange={(on) => setAppearance({ visualizerAbsolute: on })}
  />{/snippet}
{#snippet useOsFullscreenSwitch()}<Switch
    checked={appearance.useOsFullscreen}
    onCheckedChange={(on) => setAppearance({ useOsFullscreen: on })}
  />{/snippet}
{#snippet blurLyricsSwitch()}<Switch
    checked={appearance.blurLyrics}
    onCheckedChange={(on) => setAppearance({ blurLyrics: on })}
  />{/snippet}
{#snippet classicPlayerSwitch()}<Switch
    checked={appearance.classicPlayer}
    onCheckedChange={(on) => setAppearance({ classicPlayer: on })}
  />{/snippet}
{#snippet coverLyricRomanizedSwitch()}<Switch
    checked={appearance.coverLyricRomanized}
    disabled={appearance.classicPlayer}
    onCheckedChange={(on) => setAppearance({ coverLyricRomanized: on })}
  />{/snippet}
{#snippet openPlayerSwitch()}<Switch
    checked={appearance.openPlayerOnPlay}
    onCheckedChange={(on) => setAppearance({ openPlayerOnPlay: on })}
  />{/snippet}
{#snippet emptyClickSwitch()}<Switch
    checked={appearance.emptyClickTogglesPlayer}
    onCheckedChange={(on) => setAppearance({ emptyClickTogglesPlayer: on })}
  />{/snippet}
{#snippet fullScreenClockSwitch()}<Switch
    checked={appearance.fullScreenClock}
    onCheckedChange={(on) => setAppearance({ fullScreenClock: on })}
  />{/snippet}

{#snippet fullscreenAutohideSegmented()}
  <div class="inline-flex rounded-full border border-transparent bg-muted/60 p-0.5">
    {#each [
      { id: "auto", label: t("settings.themes.full_screen_autohide_auto") },
      { id: "shown", label: t("settings.themes.full_screen_autohide_shown") },
      { id: "hidden", label: t("settings.themes.full_screen_autohide_hidden") },
    ] as opt (opt.id)}
      <button
        type="button"
        onclick={() =>
          setAppearance({
            fullscreenControlsAutohide: opt.id as "auto" | "shown" | "hidden",
          })}
        class="cursor-pointer rounded-full px-2.5 py-1 text-xs font-medium transition-colors {appearance.fullscreenControlsAutohide ===
        opt.id
          ? 'bg-background text-foreground shadow-xs'
          : 'text-muted-foreground hover:text-foreground'}"
      >
        {opt.label}
      </button>
    {/each}
  </div>
{/snippet}

{#snippet visualizerCards()}
  <div class="grid grid-cols-4 gap-2.5">
    {#each [
      { id: "none", label: t("settings.themes.visualizer_off") },
      { id: "bars", label: t("settings.themes.visualizer_bars") },
      { id: "wave", label: t("settings.themes.visualizer_wave") },
      { id: "both", label: t("settings.themes.visualizer_both") },
    ] as opt (opt.id)}
      {@const active = appearance.visualizerStyle === opt.id}
      <button
        type="button"
        onpointerdown={(e) => {
          if (e.button === 0) {
            e.preventDefault();
            setAppearance({
              visualizerStyle: opt.id as "none" | "bars" | "wave" | "both",
            });
          }
        }}
        onclick={(e) => {
          if (e.detail === 0) {
            setAppearance({
              visualizerStyle: opt.id as "none" | "bars" | "wave" | "both",
            });
          }
        }}
        class="group flex flex-col items-center gap-1.5 text-center"
      >
        <div
          class="relative flex h-14 w-full items-center justify-center overflow-hidden rounded-xl border {active
            ? 'border-transparent bg-foreground/[0.06] ring-1 ring-foreground/40'
            : 'border-transparent bg-muted/30 hover:border-transparent'}"
        >
          {#if opt.id === "none"}
            <HugeiconsIcon
              icon={Cancel01Icon}
              class="size-4 text-muted-foreground"
            />
          {:else}
            <WaveVisualizer
              style={opt.id as "bars" | "wave" | "both"}
              preview
              active={visible}
            />
          {/if}
        </div>
        <span
          class="text-[11px] font-medium {active
            ? 'text-foreground'
            : 'text-muted-foreground'}"
        >
          {opt.label}
        </span>
      </button>
    {/each}
  </div>
{/snippet}

{#snippet visualizerShowInControl()}
  <Popover.Root bind:open={showInOpen}>
    <Popover.Trigger>
      {#snippet child({ props })}
        <Button {...props} variant="outline" size="sm" class="h-8 gap-1.5 rounded-full px-3 text-xs">
          {t("settings.themes.visualizer_choose_views")}
          <HugeiconsIcon icon={ArrowDown01Icon} class="size-3.5 text-muted-foreground" />
        </Button>
      {/snippet}
    </Popover.Trigger>
    <Popover.Content align="end" class="w-44 p-1.5">
      {#each [
        { key: "artwork", label: t("settings.themes.artwork_view") },
        { key: "lyrics", label: t("player.lyrics") },
        { key: "queue", label: t("player.queue") },
      ] as item (item.key)}
        {@const k = item.key as "artwork" | "lyrics" | "queue"}
        <button
          type="button"
          onclick={() =>
            setAppearance({
              visualizerViews: {
                ...appearance.visualizerViews,
                [k]: !appearance.visualizerViews[k],
              },
            })}
          class="flex w-full cursor-pointer items-center justify-between rounded-lg px-2.5 py-1.5 text-xs font-medium text-foreground transition-colors hover:bg-muted"
        >
          <span>{item.label}</span>
          {#if appearance.visualizerViews[k]}
            <HugeiconsIcon icon={Tick02Icon} class="size-3.5 text-primary" />
          {/if}
        </button>
      {/each}
    </Popover.Content>
  </Popover.Root>
{/snippet}

{#snippet fullScreenClockSideSelect()}
  <Select.Root
    type="single"
    value={appearance.fullScreenClockSide}
    onValueChange={(v) =>
      setAppearance({ fullScreenClockSide: v as "left" | "right" })}
  >
    <Select.Trigger
      class="w-44 shrink-0"
      aria-label={t("settings.themes.full_screen_clock_side")}
    >
      <span class="min-w-0 flex-1 truncate text-left">
        {appearance.fullScreenClockSide === "left"
          ? t("settings.themes.full_screen_clock_left")
          : t("settings.themes.full_screen_clock_right")}
      </span>
    </Select.Trigger>
    <Select.Content>
      <Select.Item
        value="left"
        label={t("settings.themes.full_screen_clock_left")}
      >
        {t("settings.themes.full_screen_clock_left")}
      </Select.Item>
      <Select.Item
        value="right"
        label={t("settings.themes.full_screen_clock_right")}
      >
        {t("settings.themes.full_screen_clock_right")}
      </Select.Item>
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet fullScreenClockFormatSelect()}
  <Select.Root
    type="single"
    value={appearance.fullScreenClockFormat}
    onValueChange={(v) =>
      setAppearance({ fullScreenClockFormat: v as "auto" | "12" | "24" })}
  >
    <Select.Trigger
      class="w-44 shrink-0"
      aria-label={t("settings.themes.full_screen_clock_format")}
    >
      <span class="min-w-0 flex-1 truncate text-left">
        {t(
          `settings.themes.full_screen_clock_format_${appearance.fullScreenClockFormat}`,
        )}
      </span>
    </Select.Trigger>
    <Select.Content>
      {#each ["auto", "12", "24"] as const as f (f)}
        <Select.Item
          value={f}
          label={t(`settings.themes.full_screen_clock_format_${f}`)}
        >
          {t(`settings.themes.full_screen_clock_format_${f}`)}
        </Select.Item>
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet lyricsQueueBlurSwitch()}<Switch
    checked={appearance.lyricsQueueBlur}
    onCheckedChange={(on) => setAppearance({ lyricsQueueBlur: on })}
  />{/snippet}
{#snippet reduceBackdropMotionSwitch()}<Switch
    checked={appearance.reduceBackdropMotion}
    onCheckedChange={(on) => setAppearance({ reduceBackdropMotion: on })}
  />{/snippet}
{#snippet vinylTonearmSwitch()}<Switch
    checked={appearance.vinylTonearm}
    onCheckedChange={(on) => setAppearance({ vinylTonearm: on })}
  />{/snippet}
{#snippet showCodecSwitch()}<Switch
    checked={appearance.showCodecOnPlayer}
    onCheckedChange={(on) => setAppearance({ showCodecOnPlayer: on })}
  />{/snippet}

{#snippet backdropStyleSelect()}
  <Select.Root
    type="single"
    value={appearance.backdropStyle}
    onValueChange={(v) => setAppearance({ backdropStyle: v as BackdropStyle })}
  >
    <Select.Trigger class="w-44 shrink-0" aria-label={t("settings.themes.backdrop_style")}>
      <span class="min-w-0 flex-1 truncate text-left">
        {t(`settings.themes.backdrop_style_${appearance.backdropStyle}` as TranslationKey)}
      </span>
    </Select.Trigger>
    <Select.Content>
      {#each BACKDROP_STYLES as s (s)}
        <Select.Item value={s} label={t(`settings.themes.backdrop_style_${s}` as TranslationKey)}>
          {t(`settings.themes.backdrop_style_${s}` as TranslationKey)}
        </Select.Item>
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet meshIntensityReadout()}
  <span class="w-10 text-right font-mono text-xs text-muted-foreground tabular-nums">
    {Math.round((draftMesh ?? appearance.meshIntensity) * 100)}%
  </span>
{/snippet}
{#snippet meshIntensitySlider()}
  <Slider
    type="single"
    min={0.6}
    max={1.6}
    step={0.05}
    value={draftMesh ?? appearance.meshIntensity}
    onValueChange={(v: number) => (draftMesh = v)}
    onValueCommit={(v: number) => {
      draftMesh = undefined;
      setAppearance({ meshIntensity: v });
    }}
  />
{/snippet}

{#snippet backdropCrossfadeReadout()}
  <span class="w-14 text-right font-mono text-xs text-muted-foreground tabular-nums">
    {draftFade ?? appearance.backdropCrossfadeMs} ms
  </span>
{/snippet}
{#snippet backdropCrossfadeSlider()}
  <Slider
    type="single"
    min={300}
    max={1500}
    step={50}
    value={draftFade ?? appearance.backdropCrossfadeMs}
    onValueChange={(v: number) => (draftFade = v)}
    onValueCommit={(v: number) => {
      draftFade = undefined;
      setAppearance({ backdropCrossfadeMs: v });
    }}
  />
{/snippet}

{#snippet coverArtStyleSelect()}
  {@const keyMap: Record<CoverArtStyle, TranslationKey> = {
    card: "settings.themes.cover_art_card",
    immersive: "settings.themes.cover_art_immersive",
    vinyl: "settings.themes.cover_art_vinyl",
    vinyl_sleeve: "settings.themes.cover_art_vinyl_sleeve",
    clover: "settings.themes.cover_art_clover",
  }}
  <Select.Root
    type="single"
    value={appearance.coverArtStyle}
    onValueChange={(v) => setAppearance({ coverArtStyle: v as CoverArtStyle })}
  >
    <Select.Trigger class="w-44 shrink-0" aria-label={t("settings.themes.cover_art_style")}>
      <span class="min-w-0 flex-1 truncate text-left">
        {t(keyMap[appearance.coverArtStyle])}
      </span>
    </Select.Trigger>
    <Select.Content>
      {#each COVER_ART_STYLES as s (s)}
        <Select.Item value={s} label={t(keyMap[s])}>{t(keyMap[s])}</Select.Item>
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet sliderStyleSelect()}
  <Select.Root
    type="single"
    value={appearance.sliderStyle}
    onValueChange={(v) => setAppearance({ sliderStyle: v as SliderStyle })}
  >
    <Select.Trigger class="w-44 shrink-0" aria-label={t("settings.themes.slider_style")}>
      <span class="min-w-0 flex-1 truncate text-left">
        {t(`settings.themes.slider_style_${appearance.sliderStyle}` as TranslationKey)}
      </span>
    </Select.Trigger>
    <Select.Content>
      {#each SLIDER_STYLES as s (s)}
        <Select.Item value={s} label={t(`settings.themes.slider_style_${s}` as TranslationKey)}>
          {t(`settings.themes.slider_style_${s}` as TranslationKey)}
        </Select.Item>
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet miniPlayerStyleSelect()}
  {@const keyMap: Record<MiniPlayerStyle, TranslationKey> = {
    default: "settings.themes.mini_player_default",
    gradient: "settings.themes.mini_player_gradient",
    blur: "settings.themes.mini_player_blur",
    glow_animated: "settings.themes.mini_player_glow_animated",
    live_mesh: "settings.themes.mini_player_live_mesh",
  }}
  <Select.Root
    type="single"
    value={appearance.miniPlayerStyle}
    onValueChange={(v) => setAppearance({ miniPlayerStyle: v as MiniPlayerStyle })}
  >
    <Select.Trigger class="w-44 shrink-0" aria-label={t("settings.themes.mini_player_style")}>
      <span class="min-w-0 flex-1 truncate text-left">
        {t(keyMap[appearance.miniPlayerStyle])}
      </span>
    </Select.Trigger>
    <Select.Content>
      {#each MINI_PLAYER_STYLES as s (s)}
        <Select.Item value={s} label={t(keyMap[s])}>{t(keyMap[s])}</Select.Item>
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}
