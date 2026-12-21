<script lang="ts">
  import { tick, untrack, onDestroy, onMount, type Snippet } from "svelte";
  import { save, open } from "$lib/ipc";
  import { HugeiconsIcon } from "@hugeicons/svelte";
  import {
    Settings02Icon,
    PaintBoardIcon,
    CdIcon,
    PlayCircleIcon,
    MusicNote01Icon,
    PencilEdit02Icon,
    SentIcon,
    Tap01Icon,
    Database02Icon,
    InformationCircleIcon,
    KeyboardIcon,
    Cancel01Icon as RemoveIcon,
    Copy01Icon,
    Coffee02Icon,
    DiscordIcon,
    Globe02Icon,
    ArrowDown01Icon,
    Alert02Icon,
    LinkSquare02Icon,
    ComputerPhoneSyncIcon,
    Search01Icon,
    ArrowRight01Icon,
  } from "@hugeicons/core-free-icons";
  import { goto } from "$app/navigation";
  import { Button } from "$lib/components/ui/button";
  import { Input } from "$lib/components/ui/input";
  import { Switch } from "$lib/components/ui/switch";
  import { Slider } from "$lib/components/ui/slider";
  import { Alert, AlertDescription } from "$lib/components/ui/alert";
  import * as Popover from "$lib/components/ui/popover";
  import * as Select from "$lib/components/ui/select";
  import { HELP_COMBO, IS_MAC } from "$lib/shortcuts";
  import { copyText } from "$lib/clipboard";
  import * as api from "$lib/api";
  import { invoke } from "$lib/ipc";
  import { clearCached } from "$lib/pagecache";
  import {
    blocked,
    karaokeAvailability,
    karaokeConsent,
    karaokeModels,
    karaokeSelection,
    cancelKaraokeModelDownload,
    deleteKaraokeModel,
    playback,
    prefs,
    refreshLanguage,
    setAutoplay,
    ui,
    toast,
    unblockArtist,
    setKaraokeDevice,
    applyKaraokeStatus,
    chooseKaraokeModel,
    refreshKaraokeModels,
    clearSearches,
  } from "$lib/player.svelte";
  import { win } from "$lib/win.svelte";
  import { lt } from "$lib/lt.svelte";
  import AppearanceSettings from "$lib/components/AppearanceSettings.svelte";
  import PlayerSettings from "$lib/components/PlayerSettings.svelte";
  import Changelog from "$lib/components/Changelog.svelte";
  import DiscordSettings from "$lib/components/DiscordSettings.svelte";
  import { KARAOKE_TIERS, tierMB } from "$lib/karaoke-tiers";
  import DevicesSettings from "$lib/components/DevicesSettings.svelte";
  import {
    updateState,
    availableMessage,
    checkForUpdatesInteractive,
    installUpdate,
    openDownloadPage,
    recheckForUpdates,
  } from "$lib/updater.svelte";
  import { getVersion } from "$lib/ipc";
  import {
    t,
    tEn,
    setLocale,
    currentLocale,
    LOCALES,
    type TranslationKey,
  } from "$lib/i18n.svelte";
  import {
    SETTINGS,
    indexSettings,
    type SettingEntry,
    type SettingsTab,
  } from "$lib/settings-search";
  import { match } from "$lib/localsearch";
  import { HOTKEY_ACTIONS } from "$lib/hotkeys.svelte";
  import GlobalHotkeysSettings from "$lib/components/GlobalHotkeysSettings.svelte";
  import LyricsSourcesSettings from "$lib/components/LyricsSourcesSettings.svelte";
  import LyricsSettings from "$lib/components/LyricsSettings.svelte";
  import LanguagePicker from "$lib/components/LanguagePicker.svelte";

  type TabId = SettingsTab;
  const TABS = $derived<
    { id: TabId; label: string; hint: string; icon: typeof Settings02Icon }[]
  >([
    {
      id: "general",
      label: t("settings.tabs.general"),
      hint: t("settings.tabs.general_hint"),
      icon: Settings02Icon,
    },
    {
      id: "themes",
      label: t("settings.tabs.themes"),
      hint: t("settings.tabs.themes_hint"),
      icon: PaintBoardIcon,
    },
    {
      id: "player",
      label: t("settings.tabs.player"),
      hint: t("settings.tabs.player_hint"),
      icon: CdIcon,
    },
    {
      id: "playback",
      label: t("settings.tabs.playback"),
      hint: t("settings.tabs.playback_hint"),
      icon: PlayCircleIcon,
    },
    {
      id: "hotkeys",
      label: t("settings.tabs.hotkeys"),
      hint: t("settings.tabs.hotkeys_hint"),
      icon: KeyboardIcon,
    },
    {
      id: "discord",
      label: t("settings.tabs.discord"),
      hint: t("settings.tabs.discord_hint"),
      icon: DiscordIcon,
    },
    {
      id: "devices",
      label: t("settings.tabs.devices"),
      hint: t("settings.tabs.devices_hint"),
      icon: ComputerPhoneSyncIcon,
    },
    {
      id: "data",
      label: t("settings.tabs.data"),
      hint: t("settings.tabs.data_hint"),
      icon: Database02Icon,
    },
    {
      id: "about",
      label: t("settings.tabs.about"),
      hint: t("settings.tabs.about_hint"),
      icon: InformationCircleIcon,
    },
  ]);

  // Shared shapes for the settings rows. Kept as strings so the markup below stays readable and
  // every group looks identical without a wrapper component per row.
  const GROUP = "mb-7 last:mb-1";
  const LABEL =
    "mb-2 px-1 text-[11px] font-semibold uppercase tracking-[0.08em] text-muted-foreground";
  const CARD =
    "divide-y divide-border/50 overflow-hidden rounded-2xl bg-card shadow-xs";

  let tab = $state<TabId>("general");
  let everGeneral = $state(true);
  let everDiscord = $state(false);
  let everDevices = $state(false);
  let everThemes = $state(false);
  let everPlayer = $state(false);
  let everPlayback = $state(false);
  let everHotkeys = $state(false);
  let everData = $state(false);
  let everAbout = $state(false);
  $effect(() => {
    if (tab === "general") everGeneral = true;
    else if (tab === "discord") everDiscord = true;
    else if (tab === "devices") everDevices = true;
    else if (tab === "themes") everThemes = true;
    else if (tab === "player") everPlayer = true;
    else if (tab === "playback") everPlayback = true;
    else if (tab === "hotkeys") everHotkeys = true;
    else if (tab === "data") everData = true;
    else if (tab === "about") everAbout = true;
  });
  const currentTab = $derived(TABS.find((tb) => tb.id === tab) ?? TABS[0]);
  const shortcutsHint = $derived(
    t("settings.general.shortcuts_hint").split("{key}"),
  );
  const currentLocaleLabel = $derived(
    LOCALES.find((l) => l.id === currentLocale.id)?.nativeLabel ??
      currentLocale.id,
  );
  let langOpen = $state(false);
  let settings = $state<Record<string, string>>({});
  let clients = $state<string[]>([]);
  let proxyInput = $state("");
  /// How many blocked artists the section shows before the "show all" toggle. The list is never
  /// truncated, only collapsed: a long one would otherwise push Lyrics and Advanced off the tab.
  const BLOCKED_PREVIEW = 5;
  let showAllBlocked = $state(false);
  /// Export: the stored value verbatim, so it can be pasted into another player or back into a
  /// fresh install. No file format for a list of a dozen names.
  async function copyBlocked() {
    try {
      await copyText(JSON.stringify(blocked.artists, null, 2));
      toast(t("toasts.blocked_copied", { count: blocked.artists.length }));
    } catch {
      toast(t("toasts.could_not_copy_link"));
    }
  }
  let loaded = $state(false);
  let clearing = $state(false);
  let version = $state("");
  getVersion().then((v) => (version = v));
  // Release candidates ship only what the updater installs, so an .rpm, .deb or AUR install has
  // nothing to take from the beta channel. Shown in dev, which is never the AppImage either.
  let betaAvailable = $state(import.meta.env.DEV);
  api
    .canSelfUpdate()
    .then((v) => (betaAvailable ||= v))
    .catch(() => {});
  // Result of the last "Check for updates" click — shown inline.
  let updateResult = $state<{ message: string; error: boolean } | null>(null);

  function selectTab(newTab: TabId) {
    tab = newTab;
    query = "";
    if (typeof window !== "undefined") {
      const url = new URL(window.location.href);
      url.searchParams.set("tab", newTab);
      url.hash = "";
      history.replaceState(null, "", url.toString());
    }
  }

  onMount(() => {
    if (typeof window !== "undefined") {
      const urlParams = new URLSearchParams(window.location.search);
      const urlTab = urlParams.get("tab") as TabId | null;
      if (urlTab && TABS.some((tb) => tb.id === urlTab)) {
        tab = urlTab;
      } else if (ui.settingsFocus === "devices") {
        tab = "devices";
        ui.settingsFocus = null;
      } else if (ui.settingsFocus) {
        tab = "playback";
      }
    }
    load();
    loadKaraoke();
    if (tab === "data") loadStorage();

    const hash =
      (typeof window !== "undefined"
        ? window.location.hash.replace("#", "")
        : "") ||
      (ui.settingsFocus ? `settings-${ui.settingsFocus}` : "");
    if (hash) {
      ui.settingsFocus = null;
      tick().then(() => {
        document
          .getElementById(hash)
          ?.scrollIntoView({ block: "start", behavior: "smooth" });
      });
    }

    // Stagger-mount remaining tabs 1 per frame so clicking any of the 9 tabs switches
    // instantaneously without first-visit mount spikes.
    let cancelled = false;
    let raf = 0;
    const steps: Array<() => void> = [
      () => (everThemes = true),
      () => (everPlayer = true),
      () => (everPlayback = true),
      () => (everHotkeys = true),
      () => (everDiscord = true),
      () => (everDevices = true),
      () => (everData = true),
      () => (everAbout = true),
    ];
    let idx = 0;
    const next = () => {
      if (cancelled || idx >= steps.length) return;
      steps[idx++]();
      raf = requestAnimationFrame(next);
    };
    const tm = setTimeout(() => {
      raf = requestAnimationFrame(next);
    }, 100);
    return () => {
      cancelled = true;
      clearTimeout(tm);
      cancelAnimationFrame(raf);
    };
  });

  async function checkUpdates() {
    updateResult = await checkForUpdatesInteractive();
  }

  // Diagnostics. Toasts render behind this modal, so the buttons report on themselves.
  let diagState = $state<"idle" | "busy" | "copied" | "saved">("idle");
  let diagError = $state("");
  let draftCrossfade = $state<number | undefined>(undefined);

  // Phase 2 & 3 state
  let clearHistoryConfirm = $state(false);
  let lastfmStatus = $state<api.ScrobbleStatus>({ connected: false });
  let lbStatus = $state<api.ScrobbleStatus>({ connected: false });
  let lbTokenInput = $state("");
  let lbUrlInput = $state("");
  let lbBusy = $state(false);
  let uptimeItems = $state<api.ServiceStatusItem[]>([]);
  let uptimeLoading = $state(false);
  let cipherInfo = $state<api.CipherStatus>({ last_updated_ms: 0, next_update_ms: 0 });
  let cipherBusy = $state(false);

  const EQ_FREQS = ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"];
  const eqEnabled = $derived(settings.eq_enabled === "true");
  const eqBands = $derived.by(() => {
    try {
      const arr = JSON.parse(settings.eq_bands || "[]");
      if (Array.isArray(arr) && arr.length === 10) return arr.map(Number);
    } catch {}
    return [0, 0, 0, 0, 0, 0, 0, 0, 0, 0];
  });
  const skipSilenceOn = $derived(settings.skip_silence === "true");
  const scrobbleCfg = $derived.by(() => {
    try {
      return { enabled: true, now_playing: true, ...JSON.parse(settings.lastfm_config || "{}") };
    } catch {
      return { enabled: true, now_playing: true };
    }
  });

  async function setBoolSetting(key: string, on: boolean) {
    const val = on ? "true" : "false";
    settings[key] = val;
    await api.setSetting(key, val);
  }

  async function setStringSetting(key: string, val: string) {
    settings[key] = val;
    await api.setSetting(key, val);
  }

  async function setEqBand(idx: number, val: number) {
    const next = [...eqBands];
    next[idx] = val;
    await setStringSetting("eq_bands", JSON.stringify(next));
  }

  async function updateScrobbleCfg(patch: Record<string, unknown>) {
    const next = { ...scrobbleCfg, ...patch };
    await setStringSetting("lastfm_config", JSON.stringify(next));
  }

  async function refreshScrobbleStatuses() {
    try {
      const [lf, lb] = await Promise.all([api.lastfmStatus(), api.listenbrainzStatus()]);
      lastfmStatus = lf;
      lbStatus = lb;
    } catch {}
  }

  async function connectListenBrainz() {
    if (!lbTokenInput.trim()) return;
    lbBusy = true;
    try {
      await api.listenbrainzConnect(lbTokenInput.trim(), lbUrlInput.trim() || undefined);
      lbTokenInput = "";
      await refreshScrobbleStatuses();
      toast.success("ListenBrainz connected");
    } catch (e) {
      toast.error(String(e));
    } finally {
      lbBusy = false;
    }
  }

  async function doClearListenHistory() {
    if (!clearHistoryConfirm) {
      clearHistoryConfirm = true;
      setTimeout(() => (clearHistoryConfirm = false), 3000);
      return;
    }
    clearHistoryConfirm = false;
    await api.clearListeningHistory();
    toast.success("Listen history cleared");
  }

  function doClearSearchHistory() {
    clearSearches();
    toast.success("Search history cleared");
  }

  async function doExportBackup() {
    try {
      const path = await save({
        defaultPath: `chorus-backup-${new Date().toISOString().slice(0, 10)}.json`,
        filters: [{ name: "JSON Backup", extensions: ["json"] }],
      });
      if (!path) return;
      const data = await api.exportBackup();
      await api.saveTextFile(path, JSON.stringify(data, null, 2));
      toast.success("Backup exported");
    } catch (e) {
      toast.error(String(e));
    }
  }

  async function doImportBackup() {
    try {
      const path = await open({
        multiple: false,
        filters: [{ name: "JSON Backup", extensions: ["json"] }],
      });
      if (!path || typeof path !== "string") return;
      const raw = await api.readTextFile(path);
      const stats = await api.importBackup(JSON.parse(raw));
      toast.success(`Restored ${stats.playlists} playlists, ${stats.songs} songs`);
    } catch (e) {
      toast.error(String(e));
    }
  }

  async function doExportLibrary() {
    try {
      const path = await save({
        defaultPath: `chorus-library-${new Date().toISOString().slice(0, 10)}.json`,
        filters: [{ name: "JSON", extensions: ["json"] }],
      });
      if (!path) return;
      const json = await api.exportLibrary();
      await api.saveTextFile(path, json);
      toast.success("Library exported");
    } catch (e) {
      toast.error(String(e));
    }
  }

  async function doImportLibrary() {
    try {
      const path = await open({
        multiple: false,
        filters: [{ name: "JSON", extensions: ["json"] }],
      });
      if (!path || typeof path !== "string") return;
      const raw = await api.readTextFile(path);
      await api.importLibrary(raw);
      toast.success("Library imported");
    } catch (e) {
      toast.error(String(e));
    }
  }

  async function checkServiceUptime() {
    uptimeLoading = true;
    try {
      uptimeItems = await api.serviceUptime();
    } catch (e) {
      toast.error(String(e));
    } finally {
      uptimeLoading = false;
    }
  }

  async function doCipherRefresh() {
    cipherBusy = true;
    try {
      cipherInfo = await api.cipherRefresh();
      toast.success("Extractor mappings updated");
    } catch (e) {
      toast.error(String(e));
    } finally {
      cipherBusy = false;
    }
  }

  onMount(() => {
    void refreshScrobbleStatuses();
    void api.cipherStatus().then((c) => (cipherInfo = c)).catch(() => {});
  });

  function flash(kind: "copied" | "saved") {
    diagState = kind;
    setTimeout(() => (diagState = "idle"), 2500);
  }

  async function copyDiagnostics() {
    diagError = "";
    diagState = "busy";
    try {
      await copyText(await api.diagnostics());
      flash("copied");
    } catch (e) {
      diagState = "idle";
      diagError = String(e);
    }
  }

  async function saveDiagnostics() {
    diagError = "";
    try {
      const path = await save({
        defaultPath: `chorusdeck-diagnostics-${new Date().toISOString().slice(0, 10)}.txt`,
        filters: [{ name: "Text", extensions: ["txt"] }],
      });
      if (!path) return;
      diagState = "busy";
      await api.saveDiagnostics(path);
      flash("saved");
    } catch (e) {
      diagState = "idle";
      diagError = String(e);
    }
  }

  async function openBugForm() {
    diagError = "";
    try {
      // GitHub's prefill only reaches `input` and `textarea` fields, so the "Which system?"
      // dropdown stays the user's one click and everything the app knows goes in `system`.
      const system = await api.diagnosticsSummary();
      const q = new URLSearchParams({
        template: "bug_report.yml",
        version,
        system,
      });
      await api.openExternal(
        `https://github.com/chorus-mu/Chorus-Music/issues/new?${q}`,
      );
    } catch (e) {
      diagError = String(e);
    }
  }

  // Microsoft's permalink for the latest x64 VC++ runtime (karaoke's ONNX Runtime needs >= 14.44).
  // Credit for the vocal-removal model, as the UVR README asks.
  const UVR_URL = "https://github.com/Anjok07/ultimatevocalremovergui";

  let karaokeCacheLimit = $state(2048);
  let karaokeCacheBytes = $state(0);
  let clearCacheConfirm = $state(false);
  let clearCacheTimeout: ReturnType<typeof setTimeout> | null = null;

  function formatCacheSize(bytes: number): string {
    if (bytes < 1024) return "0 KB";
    const kb = bytes / 1024;
    if (kb < 1024) return `${kb.toFixed(1)} KB`;
    const mb = kb / 1024;
    if (mb < 1024) return `${mb.toFixed(1)} MB`;
    const gb = mb / 1024;
    return `${gb.toFixed(1)} GB`;
  }

  // Disk use by kind (#705), measured whenever the Data & storage tab shows and after a clear.
  let usage = $state<api.StorageUsage | null>(null);
  const STORAGE = [
    {
      id: "library",
      color: "var(--storage-1)",
      hint: "settings.data.library_hint",
    },
    {
      id: "audio",
      color: "var(--storage-2)",
      hint: "settings.data.audio_hint",
    },
    {
      id: "karaoke",
      color: "var(--storage-3)",
      hint: "karaoke.settings.cache_used_desc",
    },
    {
      id: "models",
      color: "var(--storage-4)",
      hint: "settings.data.models_hint",
    },
    { id: "web", color: "var(--storage-5)", hint: "settings.data.web_hint" },
    {
      id: "other",
      color: "var(--muted-foreground)",
      hint: "settings.data.other_hint",
    },
  ] as const;
  const usageTotal = $derived(
    usage ? Object.values(usage).reduce((a, b) => a + b, 0) : 0,
  );

  let vaultStats = $state<{ count: number; bytes: number; maxBytes: number } | null>(null);

  async function loadStorage() {
    try {
      const [u, vs] = await Promise.all([
        api.storageUsage(),
        invoke<{ count: number; bytes: number; maxBytes: number }>("vault_stats").catch(() => null),
      ]);
      usage = u;
      vaultStats = vs;
    } catch (e) {
      console.warn(e);
    }
  }

  async function clearAudioVault() {
    try {
      await invoke("clear_audio_vault");
      vaultStats = await invoke<{ count: number; bytes: number; maxBytes: number }>("vault_stats").catch(() => null);
      toast.success("Audio vault cleared");
    } catch (e) {
      toast.error(String(e));
    }
  }

  async function clearPageCacheNow() {
    try {
      await invoke("clear_page_cache");
      clearCached();
      toast.success("Page cache cleared");
    } catch (e) {
      toast.error(String(e));
    }
  }

  $effect(() => {
    if (tab === "data") untrack(loadStorage);
  });

  // Models are removed one by one in Playback > Karaoke, so the storage row links there.
  function showKaraokeSettings() {
    tab = "playback";
    tick().then(() => {
      document
        .getElementById("settings-karaoke")
        ?.scrollIntoView({ block: "start", behavior: "smooth" });
    });
  }

  async function clearKaraokeCache() {
    if (!clearCacheConfirm) {
      clearCacheConfirm = true;
      if (clearCacheTimeout) clearTimeout(clearCacheTimeout);
      clearCacheTimeout = setTimeout(() => {
        clearCacheConfirm = false;
      }, 3000);
      return;
    }
    if (clearCacheTimeout) clearTimeout(clearCacheTimeout);
    clearCacheConfirm = false;
    try {
      await api.karaokeClearCache();
      if (tab === "data") loadStorage();
      const status = await api.karaokeEngineStatus();
      karaokeCacheBytes = status.cacheBytes;
      toast.success(t("karaoke.settings.cleared"));
    } catch (e) {
      toast.error(String(e));
    }
  }

  const karaokeCacheOptions = $derived.by(() => {
    const base = [
      { value: "1024", label: "1 GB" },
      { value: "2048", label: "2 GB" },
      { value: "5120", label: "5 GB" },
      { value: "10240", label: "10 GB" },
    ];
    const curStr = String(karaokeCacheLimit);
    if (!base.some((o) => o.value === curStr)) {
      return [
        ...base,
        {
          value: curStr,
          label: t("karaoke.settings.cache_custom", { n: karaokeCacheLimit }),
        },
      ];
    }
    return base;
  });

  onDestroy(() => {
    if (clearCacheTimeout) clearTimeout(clearCacheTimeout);
  });

  async function setKaraokeCacheLimit(valStr: string) {
    const val = Number(valStr);
    const prev = karaokeCacheLimit;
    karaokeCacheLimit = val;
    try {
      const res = await api.karaokeSetCacheLimitMb(val);
      karaokeCacheLimit = res;
      try {
        const status = await api.karaokeEngineStatus();
        karaokeCacheBytes = status.cacheBytes;
      } catch (e) {
        console.warn(e);
      }
    } catch (e) {
      karaokeCacheLimit = prev;
      toast.error(String(e));
    }
  }

  let deleteConfirmModel = $state<api.KaraokeModelId | null>(null);

  const karaokeModelOptions = $derived(
    KARAOKE_TIERS.map((tier) => {
      const name = t(`karaoke.settings.model_${tier.key}`);
      const size = tierMB(tier.id);
      return {
        value: tier.id,
        label: size ? `${name} (${size})` : name,
        desc: t(`karaoke.settings.model_${tier.key}_desc`),
      };
    }),
  );

  const karaokeDeviceOptions = $derived([
    ...(karaokeAvailability.autoSupported
      ? [
          {
            value: "auto" as api.KaraokeDevice,
            label: t("karaoke.settings.device_auto"),
          },
        ]
      : []),
    {
      value: "cpu" as api.KaraokeDevice,
      label: t("karaoke.settings.device_cpu"),
    },
    ...(karaokeAvailability.gpuSupported
      ? [
          {
            value: "gpu" as api.KaraokeDevice,
            label: t("karaoke.settings.device_gpu"),
          },
        ]
      : []),
  ]);

  function setKaraokeModel(val: string) {
    deleteConfirmModel = null;
    void chooseKaraokeModel(val as api.KaraokeModelId);
  }

  async function loadKaraoke() {
    try {
      const sel = await api.karaokeModelGet();
      if (sel) karaokeSelection.model = sel;
      const [, limitRes, statusRes] = await Promise.allSettled([
        refreshKaraokeModels(),
        api.karaokeCacheLimitMb(),
        api.karaokeEngineStatus(),
      ]);
      if (limitRes.status === "fulfilled") {
        karaokeCacheLimit = limitRes.value;
      }
      if (statusRes.status === "fulfilled") {
        const s = statusRes.value;
        karaokeCacheBytes = s.cacheBytes;
        applyKaraokeStatus(s);
        if (s.model) karaokeSelection.model = s.model;
      }
    } catch (e) {
      console.warn(e);
    }
  }

  async function load() {
    try {
      const [s, c] = await Promise.all([
        api.getSettings(),
        api.getStreamClients(),
      ]);
      settings = s;
      clients = c;
      proxyInput = s.proxy ?? "";
    } catch (e) {
      toast.error(String(e));
    }
    loaded = true;
  }

  const quality = $derived(settings.quality ?? "HIGH");
  const historyOn = $derived(settings.enable_history !== "false");
  // On unless turned off: loudness matching is what YTM does, and it's what most people want.
  // Off gives the untouched master, limiter included (#298, #300).
  const normalizeOn = $derived(settings.normalize_volume !== "false");
  // Off by default: experimental, and it runs a second decoder while tracks overlap.
  const crossfadeOn = $derived(settings.crossfade === "true");
  // A room carries one track and one position, so an overlap cannot be synced: the backend
  // suspends the fade for as long as we are in one (`AppState::apply_crossfade`). Say so here,
  // or it reads as crossfade quietly breaking.
  const crossfadeSuspended = $derived(lt.role !== "none");
  // Clamped like the player clamps it (`set_crossfade`), so a stored value from anywhere but this
  // slider cannot show a number the audio will not use.
  const crossfadeSecs = $derived.by(() => {
    const secs = Number(settings.crossfade_secs ?? "5");
    return Number.isFinite(secs) ? Math.min(10, Math.max(1, secs)) : 5;
  });
  const hideVideosOn = $derived(settings.hide_videos === "true");
  const preferWordsOn = $derived(settings.lyrics_prefer_words === "true");
  // On by default: video items play as video immediately unless explicitly opted out.
  // Same test in `player.svelte.ts`, which hydrates `prefs` at launch.
  const musicVideosOn = $derived(settings.music_videos !== "false");
  // Single-clock native mpv video output (drawn beneath WebView2 on Windows / GL on Linux).
  const nativeVideoOn = $derived(settings.native_video === "true");
  // On by default, and only offered with music videos on: album songs that have a video start as
  // it, with the song on the Song/Video switch (#442, #464). Rust reads it in `get_album`.
  const videosFirstOn = $derived(settings.videos_first !== "false");
  // Off by default, and only offered with music videos on: it costs real GPU time on every frame.
  const ambientOn = $derived(settings.ambient_light === "true");
  const preventDuplicatesOn = $derived(settings.prevent_duplicates === "true");
  // Off by default: pause when other apps play media.
  const autoPauseOn = $derived(settings.auto_pause_other_audio === "true");
  // Off by default: shuffle applies to the queue it was turned on for (issue #117).
  const stickyShuffleOn = $derived(settings.sticky_shuffle === "true");
  // Off by default: shuffle keeps what was added with Add to queue behind the playlist (#369).
  const shuffleWholeOn = $derived(settings.shuffle_whole_queue === "true");
  const updateBannerOn = $derived(settings.update_banner !== "false");
  const betaOn = $derived(settings.update_channel === "beta");
  const trayOn = $derived(settings.close_to_tray !== "false");
  const trackNotificationsOn = $derived(
    settings.track_notifications === "true",
  );
  const trackNotificationsFocusedOn = $derived(
    settings.track_notifications_focused === "true",
  );
  const playOnStartOn = $derived(settings.play_on_start === "true");
  const autostartOn = $derived(settings.autostart === "true");
  const startMinimizedOn = $derived(settings.start_minimized === "true");
  // `native_chrome` is read-only and platform-derived (commands.rs). `overlay` is macOS, where the
  // traffic lights are fixed at window creation and there is nothing to offer the user (#65).
  const systemTitlebarOn = $derived(settings.native_chrome !== "off");
  const systemTitlebarFixed = $derived(settings.native_chrome === "overlay");
  const disabled = $derived(
    new Set(
      (settings.disabled_stream_clients ?? "")
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean),
    ),
  );

  // Settings search (#624): a query swaps the tab's content for the rows that match it, and picking
  // one opens its tab on that row.
  let query = $state("");
  let searchInput = $state<HTMLInputElement | null>(null);
  let pane: HTMLElement | undefined;
  const searching = $derived(query.trim() !== "");
  const firstTerm = $derived(query.trim().toLowerCase().split(/\s+/)[0]);
  const HOTKEY_SECTIONS = {
    playback: "settings.hotkeys.section_playback",
    audio: "settings.hotkeys.section_audio",
    window: "settings.hotkeys.section_window",
  } as const;
  // Rows this machine never shows, the same tests as the markup below.
  const unavailable = $derived(
    new Set<string>([
      ...(IS_MAC ? ["settings.playback.auto_pause_other_audio"] : []),
      ...(systemTitlebarFixed ? ["settings.general.system_titlebar"] : []),
      ...(betaAvailable ? [] : ["settings.about.beta"]),
      ...(karaokeAvailability.gpuSupported ? [] : ["karaoke.settings.device"]),
    ]),
  );
  const searchIndex = $derived(
    indexSettings(
      [
        ...SETTINGS,
        ...HOTKEY_ACTIONS.map(
          (a): SettingEntry => ({
            tab: "hotkeys",
            section: HOTKEY_SECTIONS[a.section],
            title: a.titleKey,
            desc: a.hintKey,
            under: "settings.hotkeys.enable",
          }),
        ),
      ].filter(
        (e) => TABS.some((tb) => tb.id === e.tab) && !unavailable.has(e.title),
      ),
      t,
      tEn,
    ),
  );
  // Grouped by tab in the order of each tab's best hit, so the top row is the one Enter opens.
  const results = $derived.by(() => {
    const groups: { tab: (typeof TABS)[number]; rows: SettingEntry[] }[] = [];
    for (const e of match(searchIndex, query)) {
      let g = groups.find((x) => x.tab.id === e.tab);
      if (!g)
        groups.push(
          (g = { tab: TABS.find((tb) => tb.id === e.tab)!, rows: [] }),
        );
      g.rows.push(e);
    }
    return groups;
  });

  /** The row titled `key` in the tab on screen, found by its text: every row snippet marks itself. */
  function findRow(key: TranslationKey): HTMLElement | null {
    if (!pane) return null;
    const text = t(key);
    const walk = document.createTreeWalker(pane, NodeFilter.SHOW_TEXT);
    for (let n = walk.nextNode(); n; n = walk.nextNode()) {
      if (n.nodeValue?.trim() !== text) continue;
      const row = n.parentElement?.closest<HTMLElement>("[data-setting-row]");
      if (row) return row;
    }
    return null;
  }

  // A row behind a switch that is off lands on the switch. One colour fade on one element, so
  // nothing the scrolling-list rules object to. The accent is resolved first: a var() inside a
  // Web Animations keyframe is not something to count on in every engine here.
  async function openResult(e: SettingEntry) {
    query = "";
    tab = e.tab;
    await tick();
    const row = findRow(e.title) ?? (e.under ? findRow(e.under) : null);
    if (!row) return;
    row.scrollIntoView({ block: "center", behavior: "smooth" });
    const accent = getComputedStyle(row).getPropertyValue("--primary").trim();
    const lit = {
      backgroundColor: `color-mix(in oklab, ${accent} 16%, transparent)`,
      boxShadow: `inset 0 0 0 1px ${accent}`,
    };
    row.animate(
      [
        lit,
        { ...lit, offset: 0.55 },
        {
          backgroundColor: "transparent",
          boxShadow: "inset 0 0 0 1px transparent",
        },
      ],
      { duration: 1800, easing: "ease-out" },
    );
  }

  function onSearchKey(e: KeyboardEvent) {
    const top = results[0]?.rows[0];
    if (e.key === "Enter" && top) {
      e.preventDefault();
      openResult(top);
    }
  }

  function onWindowKey(e: KeyboardEvent) {
    if (e.key === "Escape" && query) {
      e.preventDefault();
      query = "";
      return;
    }
    if (e.key !== "/" || e.ctrlKey || e.metaKey || e.altKey) return;
    if ((e.target as HTMLElement).closest("input, textarea, [contenteditable]"))
      return;
    e.preventDefault();
    searchInput?.focus();
  }

  const QUALITIES = [
    { id: "LOW", key: "settings.playback.quality_low" },
    { id: "AUTO", key: "settings.playback.quality_auto" },
    { id: "HIGH", key: "settings.playback.quality_high" },
  ] as const;

  async function setQuality(q: string) {
    settings.quality = q;
    await api.setSetting("quality", q);
    // Cached URLs are keyed by video only, so clear them to apply the new quality everywhere.
    await api.clearCaches();
    toast.success(t("toasts.quality_updated"));
  }

  async function setHistory(on: boolean) {
    settings.enable_history = on ? "true" : "false";
    await api.setSetting("enable_history", settings.enable_history);
  }

  // Rust retunes the track that's already playing, so the difference is audible immediately.
  async function setNormalize(on: boolean) {
    settings.normalize_volume = on ? "true" : "false";
    await api.setSetting("normalize_volume", settings.normalize_volume);
  }

  async function setCrossfade(on: boolean) {
    settings.crossfade = on ? "true" : "false";
    await api.setSetting("crossfade", settings.crossfade);
  }

  async function setCrossfadeSecs(secs: number) {
    settings.crossfade_secs = String(secs);
    await api.setSetting("crossfade_secs", settings.crossfade_secs);
  }

  // Also lands in `prefs`, which is where the player view reads it: the switch has to take effect
  // on the track that's already playing, not on the next launch.
  async function setMusicVideos(on: boolean) {
    settings.music_videos = on ? "true" : "false";
    prefs.musicVideos = on;
    await api.setSetting("music_videos", settings.music_videos);
  }

  async function setVideosFirst(on: boolean) {
    settings.videos_first = on ? "true" : "false";
    await api.setSetting("videos_first", settings.videos_first);
  }

  async function setNativeVideo(on: boolean) {
    settings.native_video = on ? "true" : "false";
    prefs.nativeVideo = on;
    await api.setSetting("native_video", settings.native_video);
  }

  // `prefs` after the write: on Linux the write is also what turns WebGL on for the glow.
  async function setAmbient(on: boolean) {
    settings.ambient_light = on ? "true" : "false";
    await api.setSetting("ambient_light", settings.ambient_light);
    prefs.ambient = on;
  }

  async function setPreferWords(on: boolean) {
    settings.lyrics_prefer_words = on ? "true" : "false";
    await api.setSetting("lyrics_prefer_words", settings.lyrics_prefer_words);
  }

  async function setHideVideos(on: boolean) {
    settings.hide_videos = on ? "true" : "false";
    await api.setSetting("hide_videos", settings.hide_videos);
  }

  async function setPreventDuplicates(on: boolean) {
    settings.prevent_duplicates = on ? "true" : "false";
    await api.setSetting("prevent_duplicates", settings.prevent_duplicates);
  }

  async function setAutoPause(on: boolean) {
    settings.auto_pause_other_audio = on ? "true" : "false";
    await api.setSetting(
      "auto_pause_other_audio",
      settings.auto_pause_other_audio,
    );
  }

  async function setStickyShuffle(on: boolean) {
    settings.sticky_shuffle = on ? "true" : "false";
    await api.setSetting("sticky_shuffle", settings.sticky_shuffle);
  }

  async function setShuffleWhole(on: boolean) {
    settings.shuffle_whole_queue = on ? "true" : "false";
    await api.setSetting("shuffle_whole_queue", settings.shuffle_whole_queue);
  }

  async function setUpdateBanner(on: boolean) {
    settings.update_banner = on ? "true" : "false";
    await api.setSetting("update_banner", settings.update_banner);
  }

  async function setBeta(on: boolean) {
    settings.update_channel = on ? "beta" : "stable";
    await api.setSetting("update_channel", settings.update_channel);
    await recheckForUpdates();
  }

  async function setTray(on: boolean) {
    settings.close_to_tray = on ? "true" : "false";
    await api.setSetting("close_to_tray", settings.close_to_tray);
  }

  async function setTrackNotifications(on: boolean) {
    settings.track_notifications = on ? "true" : "false";
    await api.setSetting("track_notifications", settings.track_notifications);
  }

  async function setTrackNotificationsFocused(on: boolean) {
    settings.track_notifications_focused = on ? "true" : "false";
    await api.setSetting(
      "track_notifications_focused",
      settings.track_notifications_focused,
    );
  }

  // The backend flips the real window decorations; `win.chrome` is what the SPA keys its own
  // corner rounding, resize borders and window buttons off, so it has to move with it.
  async function setSystemTitlebar(on: boolean) {
    const prev = win.chrome;
    settings.native_chrome = on ? "on" : "off";
    win.chrome = on ? "on" : "off";
    try {
      await api.setSetting("system_titlebar", on ? "true" : "false");
    } catch (e) {
      settings.native_chrome = prev;
      win.chrome = prev;
      toast.error(String(e));
    }
  }

  async function setPlayOnStart(on: boolean) {
    settings.play_on_start = on ? "true" : "false";
    await api.setSetting("play_on_start", settings.play_on_start);
  }

  async function setAutostart(on: boolean) {
    settings.autostart = on ? "true" : "false";
    try {
      await api.setSetting("autostart", settings.autostart);
    } catch (e) {
      settings.autostart = on ? "false" : "true"; // registration failed — revert the switch
      toast.error(String(e));
    }
  }

  async function setStartMinimized(on: boolean) {
    settings.start_minimized = on ? "true" : "false";
    try {
      await api.setSetting("start_minimized", settings.start_minimized);
    } catch (e) {
      settings.start_minimized = on ? "false" : "true";
      toast.error(String(e));
    }
  }

  async function toggleClient(name: string) {
    const set = new Set(disabled);
    if (set.has(name)) set.delete(name);
    else set.add(name);
    settings.disabled_stream_clients = [...set].join(",");
    await api.setSetting(
      "disabled_stream_clients",
      settings.disabled_stream_clients,
    );
  }

  async function saveProxy() {
    settings.proxy = proxyInput.trim();
    await api.setSetting("proxy", settings.proxy);
    toast.success(t("toasts.proxy_saved"));
  }

  async function doClearCaches() {
    clearing = true;
    try {
      await api.clearCaches();
      toast.success(t("toasts.caches_cleared"));
    } finally {
      clearing = false;
      loadStorage();
    }
  }
</script>

<!-- One row shape for the whole modal: label and description on the left, the control on the right,
     and an optional block underneath for the things that expand (lists, inputs, the changelog). -->
{#snippet row(o: {
  title: string;
  desc?: string;
  /** A legend swatch before the title (the storage bar). */
  dot?: string;
  badge?: string;
  /** After the title and badge, for a small info affordance that belongs to the title. */
  extra?: Snippet;
  control?: Snippet;
  below?: Snippet;
  tall?: boolean;
})}
  <div data-setting-row class="px-4 py-3.5">
    <div
      class="flex {o.tall
        ? 'items-start'
        : 'items-center'} justify-between gap-6"
    >
      <div class="min-w-0">
        <div class="flex items-center gap-2">
          {#if o.dot}
            <span class="size-2 shrink-0 rounded-full" style:background={o.dot}
            ></span>
          {/if}
          <span class="text-sm font-medium">{o.title}</span>
          {#if o.badge}
            <span
              class="rounded-full bg-primary/12 px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-primary"
            >
              {o.badge}
            </span>
          {/if}
          {#if o.extra}{@render o.extra()}{/if}
        </div>
        {#if o.desc}
          <p
            class="mt-1 max-w-prose text-xs leading-relaxed text-muted-foreground"
          >
            {o.desc}
          </p>
        {/if}
      </div>
      {#if o.control}
        <div class="shrink-0">{@render o.control()}</div>
      {/if}
    </div>
    {#if o.below}
      <div class="mt-3">{@render o.below()}</div>
    {/if}
  </div>
{/snippet}

<!-- A result's title with the first word of the query marked. Only where lowercasing kept the
     length, or the slice would land off by a letter. -->
{#snippet marked(text: string)}
  {@const i =
    text.length === text.toLowerCase().length
      ? text.toLowerCase().indexOf(firstTerm)
      : -1}
  {#if i < 0}{text}{:else}{text.slice(0, i)}<mark
      class="rounded-[3px] bg-primary/25 text-foreground"
      >{text.slice(i, i + firstTerm.length)}</mark
    >{text.slice(i + firstTerm.length)}{/if}
{/snippet}

<svelte:window onkeydown={onWindowKey} />

<div data-settings-page class="min-w-0 w-full pb-20">
  <!-- Upper Tab Chips Row at Center of Page (Styled like Home mood chips) -->
  <div class="sticky top-0 z-20 pt-4 pb-6 px-2 sm:px-4 flex items-center justify-center">
    <div
      class="flex items-center rounded-2xl bg-card/90 p-1.5 px-2 shadow-xs transition-all duration-200 max-w-full overflow-x-auto no-scrollbar"
      style="border-radius: var(--radius-pill);"
    >
      <div class="flex items-center gap-1 sm:gap-1.5">
        {#each TABS as tb (tb.id)}
          {@const active = !searching && tab === tb.id}
          <button
            type="button"
            onpointerdown={(e) => {
              if (e.button === 0) {
                e.preventDefault();
                selectTab(tb.id);
              }
            }}
            onclick={(e) => {
              if (e.detail === 0) {
                selectTab(tb.id);
              }
            }}
            aria-current={active}
            class="shrink-0 cursor-pointer rounded-full font-medium transition-all duration-150 flex items-center px-2.5 sm:px-3 py-1.5 text-[13px] gap-1.5 {active
              ? 'bg-primary text-primary-foreground shadow-xs font-semibold'
              : 'bg-foreground/5 text-foreground/80 hover:bg-foreground/10 hover:text-foreground'}"
          >
            <HugeiconsIcon
              icon={tb.icon}
              size={14}
              strokeWidth={2}
              class={active ? "text-primary-foreground" : "text-muted-foreground"}
            />
            <span class="whitespace-nowrap">{tb.label}</span>
          </button>
        {/each}
      </div>
    </div>
  </div>

  <!-- Content pane -->
  <div
    data-settings-content
    bind:this={pane}
    class="max-w-4xl mx-auto w-full px-4 sm:px-6"
  >

    {#if searching}
      <!-- No hover transition: these rows scroll (docs/UI-PERFORMANCE.md). -->
      <div
        class="min-w-0 flex-1 overflow-x-hidden py-2"
      >
        {#each results as g (g.tab.id)}
          <section class={GROUP}>
            <h3 class={LABEL}>{g.tab.label}</h3>
            <div data-settings-card class={CARD}>
              {#each g.rows as e (e.title)}
                <button
                  type="button"
                  onclick={() => openResult(e)}
                  class="flex w-full cursor-pointer items-center gap-3 px-4 py-3 text-left outline-none hover:bg-foreground/5 focus-visible:bg-foreground/5 focus-visible:ring-2 focus-visible:ring-ring/50 focus-visible:ring-inset"
                >
                  <span class="min-w-0 flex-1">
                    <span class="block text-sm font-medium"
                      >{@render marked(t(e.title))}</span
                    >
                    {#if e.desc}
                      <span
                        class="mt-0.5 block truncate text-xs text-muted-foreground"
                        >{t(e.desc)}</span
                      >
                    {/if}
                    {#if e.under}
                      <span
                        class="mt-0.5 block text-xs text-muted-foreground"
                      >
                        {t("settings.search.shown_when", {
                          setting: t(e.under),
                        })}
                      </span>
                    {/if}
                  </span>
                  {#if e.section}
                    <span class="shrink-0 text-xs text-muted-foreground"
                      >{t(e.section)}</span
                    >
                  {/if}
                  <HugeiconsIcon
                    icon={ArrowRight01Icon}
                    size={14}
                    strokeWidth={2}
                    class="shrink-0 text-muted-foreground"
                  />
                </button>
              {/each}
            </div>
          </section>
        {:else}
          <div class="py-16 text-center">
            <p class="text-sm font-medium">
              {t("settings.search.empty", { query: query.trim() })}
            </p>
            <p class="mt-1.5 text-xs text-muted-foreground">
              {t("settings.search.empty_hint")}
            </p>
          </div>
        {/each}
      </div>
    {/if}

    <div class="relative min-w-0 flex-1 {searching ? 'hidden' : ''}">
      {#if loaded && everDiscord}
        <div class={tab === 'discord' ? 'block' : 'hidden'}>
          <DiscordSettings {settings} />
        </div>
      {/if}
      {#if everDevices}
        <div class={tab === 'devices' ? 'block' : 'hidden'}>
          <DevicesSettings />
        </div>
      {/if}
      {#if everThemes}
        <div class={tab === 'themes' ? 'block' : 'hidden'}>
          <AppearanceSettings />
        </div>
      {/if}
      <div
        class="{tab === 'discord' || tab === 'devices' || tab === 'themes'
          ? 'hidden'
          : 'block'}"
      >
        {#if everPlayer}
          <div class={tab === "player" ? "block" : "hidden"}>
            <PlayerSettings visible={tab === "player"} />
          </div>
        {/if}
        {#if everHotkeys}
          <div class={tab === "hotkeys" ? "block" : "hidden"}>
            <GlobalHotkeysSettings />
          </div>
        {/if}
        {#if tab === "player" || tab === "hotkeys"}
          <!-- kept alive above -->
        {:else if !loaded}
          <p class="text-sm text-muted-foreground">{t("common.loading")}</p>
        {:else}
          {#if everGeneral}
            <div class={tab === "general" ? "block" : "hidden"}>
              <!-- The shortcuts list button -->
              <button
                type="button"
                class="mb-5 inline-flex items-center gap-2 rounded-full border bg-muted/50 px-3 py-1 text-xs text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                onclick={() => {
                  ui.shortcutsOpen = true;
                }}
              >
                <HugeiconsIcon icon={KeyboardIcon} class="h-3.5 w-3.5" />
                <span
                  >{shortcutsHint[0]}<kbd class="font-mono font-medium"
                    >{HELP_COMBO}</kbd
                  >{shortcutsHint[1] ?? ""}</span
                >
              </button>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.language")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.general.language"),
                    desc: t("settings.general.language_hint"),
                    control: languageTrigger,
                    below: langOpen ? languageList : undefined,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.activity")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("player.history"),
                    desc: t("settings.playback.play_history_hint"),
                    control: historySwitch,
                  })}
                  {@render row({
                    title: t("settings.general.clear_listen_history"),
                    desc: t("settings.general.clear_listen_history_hint"),
                    control: clearListenHistoryBtn,
                  })}
                  {@render row({
                    title: t("settings.general.pause_search_history"),
                    desc: t("settings.general.pause_search_history_hint"),
                    control: pauseSearchHistorySwitch,
                  })}
                  {@render row({
                    title: t("settings.general.clear_search_history"),
                    desc: t("settings.general.clear_search_history_hint"),
                    control: clearSearchHistoryBtn,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.content")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.general.content_country"),
                    desc: t("settings.general.content_country_hint"),
                    control: contentCountrySelect,
                  })}
                  {@render row({
                    title: t("settings.general.hide_explicit"),
                    desc: t("settings.general.hide_explicit_hint"),
                    control: hideExplicitSwitch,
                  })}
                  {@render row({
                    title: t("settings.general.sponsor_block"),
                    desc: t("settings.general.sponsor_block_hint"),
                    control: sponsorBlockSwitch,
                  })}
                  {@render row({
                    title: t("settings.general.show_artist_desc"),
                    control: artistDescSwitch,
                  })}
                  {@render row({
                    title: t("settings.general.show_artist_subs"),
                    control: artistSubsSwitch,
                  })}
                  {@render row({
                    title: t("settings.general.show_artist_monthly"),
                    control: artistMonthlySwitch,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.system")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.general.close_to_tray"),
                    desc: t("settings.general.close_to_tray_hint"),
                    control: traySwitch,
                  })}
                  {@render row({
                    title: t("settings.general.track_notifications"),
                    desc: t("settings.general.track_notifications_hint"),
                    control: trackNotificationsSwitch,
                  })}
                  {#if trackNotificationsOn}
                    {@render row({
                      title: t("settings.general.track_notifications_focused"),
                      desc: t(
                        "settings.general.track_notifications_focused_hint",
                      ),
                      control: trackNotificationsFocusedSwitch,
                    })}
                  {/if}
                  {@render row({
                    title: t("settings.general.play_on_start"),
                    desc: t("settings.general.play_on_start_hint"),
                    control: playOnStartSwitch,
                  })}
                  {@render row({
                    title: t("settings.general.autostart"),
                    desc: t("settings.general.autostart_hint"),
                    control: autostartSwitch,
                  })}
                  {#if autostartOn}
                    {@render row({
                      title: t("settings.general.start_minimized"),
                      desc: t("settings.general.start_minimized_hint"),
                      control: startMinimizedSwitch,
                    })}
                  {/if}
                  {#if !systemTitlebarFixed}
                    {@render row({
                      title: t("settings.general.system_titlebar"),
                      desc: t("settings.general.system_titlebar_hint"),
                      control: systemTitlebarSwitch,
                    })}
                  {/if}
                </div>
              </section>
                </div>
              {/if}
              {#if everPlayback}
                <div class={tab === "playback" ? "block" : "hidden"}>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.audio")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.playback.audio_quality"),
                    desc: t("settings.playback.audio_quality_hint"),
                    control: qualityPicker,
                  })}
                  {@render row({
                    title: t("settings.playback.normalize_volume"),
                    desc: t("settings.playback.normalize_volume_hint"),
                    control: normalizeSwitch,
                    tall: true,
                  })}
                  {@render row({
                    title: t("settings.playback.autoplay"),
                    desc: t("settings.playback.autoplay_hint"),
                    control: autoplaySwitch,
                  })}
                  {@render row({
                    title: t("settings.playback.crossfade"),
                    badge: t("settings.themes.experimental"),
                    desc: crossfadeSuspended
                      ? t("settings.playback.crossfade_lt_paused")
                      : t("settings.playback.crossfade_hint"),
                    control: crossfadeSwitch,
                    tall: true,
                  })}
                  {#if crossfadeOn}
                    {@render row({
                      title: t("settings.playback.crossfade_duration"),
                      desc: t("settings.playback.crossfade_duration_hint"),
                      control: crossfadeSlider,
                      tall: true,
                    })}
                  {/if}
                  {@render row({
                    title: t("settings.playback.prevent_duplicates"),
                    desc: t("settings.playback.prevent_duplicates_hint"),
                    control: dupSwitch,
                    tall: true,
                  })}
                  <!-- there is no media watcher on macOS, so the setting isn't offered there -->
                  {#if !IS_MAC}
                    {@render row({
                      title: t("settings.playback.auto_pause_other_audio"),
                      desc: t("settings.playback.auto_pause_other_audio_hint"),
                      control: autoPauseSwitch,
                      tall: true,
                    })}
                  {/if}
                  {@render row({
                    title: t("settings.playback.sticky_shuffle"),
                    desc: t("settings.playback.sticky_shuffle_hint"),
                    control: stickyShuffleSwitch,
                    tall: true,
                  })}
                  {@render row({
                    title: t("settings.playback.shuffle_whole_queue"),
                    desc: t("settings.playback.shuffle_whole_queue_hint"),
                    control: shuffleWholeSwitch,
                    tall: true,
                  })}
                  {@render row({
                    title: t("settings.playback.data_saver"),
                    desc: t("settings.playback.data_saver_hint"),
                    control: dataSaverSwitch,
                  })}
                  {@render row({
                    title: t("settings.playback.skip_silence"),
                    desc: t("settings.playback.skip_silence_hint"),
                    control: skipSilenceSwitch,
                  })}
                  {#if skipSilenceOn}
                    {@render row({
                      title: t("settings.playback.skip_silence_instant"),
                      desc: t("settings.playback.skip_silence_instant_hint"),
                      control: skipSilenceInstantSwitch,
                    })}
                  {/if}
                  {@render row({
                    title: t("settings.playback.eq_enabled"),
                    desc: t("settings.playback.eq_enabled_hint"),
                    control: eqEnabledSwitch,
                    below: eqEnabled ? eqPanel : undefined,
                  })}
                  {@render row({
                    title: t("settings.playback.preload_count"),
                    desc: t("settings.playback.preload_count_hint"),
                    control: preloadCountSelect,
                  })}
                  {@render row({
                    title: t("settings.playback.preload_lyrics"),
                    desc: t("settings.playback.preload_lyrics_hint"),
                    control: preloadLyricsSwitch,
                  })}
                  {@render row({
                    title: t("settings.playback.auto_skip_error"),
                    desc: t("settings.playback.auto_skip_error_hint"),
                    control: autoSkipErrorSwitch,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.video")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.playback.music_videos"),
                    desc: t("settings.playback.music_videos_hint"),
                    control: musicVideoSwitch,
                    tall: true,
                  })}
                  {#if musicVideosOn}
                    {@render row({
                      title: t("settings.playback.videos_first"),
                      desc: t("settings.playback.videos_first_hint"),
                      control: videosFirstSwitch,
                      tall: true,
                    })}
                    {@render row({
                      title: "Native video engine",
                      desc: "Single-clock mpv video rendering for tight A/V sync (no separate <video> clock).",
                      control: nativeVideoSwitch,
                      tall: true,
                    })}
                    {@render row({
                      title: t("settings.playback.ambient_light"),
                      desc: t("settings.playback.ambient_light_hint"),
                      extra: ambientGpu,
                      control: ambientSwitch,
                      tall: true,
                    })}
                  {/if}
                  {@render row({
                    title: t("settings.playback.hide_videos"),
                    desc: t("settings.playback.hide_videos_hint"),
                    control: hideVideoSwitch,
                    tall: true,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.blocked")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.playback.blocked_artists"),
                    desc: t("settings.playback.blocked_artists_hint"),
                    below: blockedList,
                  })}
                </div>
              </section>
              <section class={GROUP} id="settings-lyrics">
                <h3 class={LABEL}>{t("settings.sections.lyrics")}</h3>
                <div class="space-y-3">
                  <LyricsSettings />
                  <LyricsSourcesSettings {settings} />
                </div>
                <div data-settings-card class="mt-3 {CARD}">
                  {@render row({
                    title: t("settings.playback.lyrics_prefer_words"),
                    desc: t("settings.playback.lyrics_prefer_words_hint"),
                    control: preferWordsSwitch,
                    tall: true,
                  })}
                </div>
              </section>
              <section class={GROUP} id="settings-karaoke">
                <h3 class="{LABEL} flex items-center gap-2">
                  {t("karaoke.settings.title")}
                </h3>
                <div class={CARD}>
                  {@render row({
                    title: t("karaoke.settings.model"),
                    desc: t("karaoke.settings.model_desc"),
                    control: karaokeModelControl,
                    below: karaokeModelBelow,
                    tall: true,
                  })}
                  {@render row({
                    title: t("karaoke.settings.cache_limit"),
                    desc: t("karaoke.settings.cache_limit_desc"),
                    control: karaokeCacheLimitControl,
                  })}
                  {@render row({
                    title: t("karaoke.settings.cache_used"),
                    desc: t("karaoke.settings.cache_used_desc"),
                    control: karaokeCacheUsedControl,
                  })}
                  <!-- Only where there is a graphics card path. Auto only where it can judge the card
								     (Windows); elsewhere the card is opt-in and the text says so. -->
                  {#if karaokeAvailability.gpuSupported}
                    {@render row({
                      title: t("karaoke.settings.device"),
                      desc: karaokeAvailability.autoSupported
                        ? t("karaoke.settings.device_desc")
                        : t("karaoke.settings.device_desc_opt_in"),
                      control: karaokeDeviceControl,
                    })}
                  {/if}
                  {@render row({
                    title: t("karaoke.settings.status"),
                    desc: t("karaoke.settings.status_desc"),
                    control: karaokeStatusControl,
                  })}
                  {@render row({
                    title: t("karaoke.settings.credit"),
                    desc: t("karaoke.consent.credit"),
                    control: karaokeCreditControl,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.scrobbling")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.playback.scrobble_lastfm"),
                    desc: lastfmStatus.connected && lastfmStatus.username ? `Connected as ${lastfmStatus.username}` : "Not connected",
                    control: lastfmBtn,
                  })}
                  {@render row({
                    title: t("settings.playback.scrobble_listenbrainz"),
                    desc: lbStatus.connected && lbStatus.username ? `Connected as ${lbStatus.username}` : "Not connected",
                    control: lbStatus.connected ? lbDisconnectBtn : undefined,
                    below: !lbStatus.connected ? lbConnectForm : undefined,
                  })}
                  {@render row({
                    title: t("settings.playback.scrobble_enable"),
                    control: scrobbleEnableSwitch,
                  })}
                  {@render row({
                    title: t("settings.playback.scrobble_now_playing"),
                    control: scrobbleNowPlayingSwitch,
                  })}
                  {@render row({
                    title: t("settings.playback.lastfm_primary_artist"),
                    desc: t("settings.playback.lastfm_primary_artist_hint"),
                    control: primaryArtistSwitch,
                  })}
                  {@render row({
                    title: t("settings.playback.lastfm_primary_strict"),
                    desc: t("settings.playback.lastfm_primary_strict_hint"),
                    control: primaryStrictSwitch,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.advanced")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.general.stream_clients"),
                    below: clientList,
                  })}
                  {@render row({
                    title: t("settings.playback.cipher_refresh"),
                    desc: cipherInfo.last_updated_ms
                      ? `Last updated: ${new Date(cipherInfo.last_updated_ms).toLocaleString()}`
                      : t("settings.playback.cipher_refresh_hint"),
                    control: cipherRefreshBtn,
                  })}
                </div>
              </section>
                </div>
              {/if}
              {#if everData}
                <div class={tab === "data" ? "block" : "hidden"}>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.network")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.general.proxy"),
                    desc: t("settings.general.proxy_hint"),
                    below: proxyForm,
                  })}
                  {@render row({
                    title: t("settings.general.proxy_type"),
                    desc: t("settings.general.proxy_type_hint"),
                    control: proxyTypeSelect,
                  })}
                  {@render row({
                    title: t("settings.general.ip_version"),
                    desc: t("settings.general.ip_version_hint"),
                    control: ipVersionSelect,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.storage")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.data.used"),
                    desc: t("settings.data.used_hint"),
                    control: usageTotalText,
                    below: usageBar,
                  })}
                  {#each STORAGE as s (s.id)}
                    <!-- The action rides next to the title at its height, so every size stays in one column. -->
                    {#snippet action()}
                      {#if s.id === "audio"}
                        {@render clearButton()}
                      {:else if s.id === "karaoke"}
                        {@render karaokeClearButton(true)}
                      {:else if s.id === "models"}
                        <Button
                          variant="outline"
                          size="xs"
                          class="h-5 px-2"
                          onclick={showKaraokeSettings}
                        >
                          {t("settings.data.manage")}
                        </Button>
                      {/if}
                    {/snippet}
                    {#snippet size()}
                      <span class="text-xs text-muted-foreground tabular-nums">
                        {usage ? formatCacheSize(usage[s.id]) : "…"}
                      </span>
                    {/snippet}
                    {@render row({
                      title: t(`settings.data.${s.id}`),
                      desc: t(s.hint),
                      dot: s.color,
                      extra: action,
                      control: size,
                      tall: true,
                    })}
                  {/each}
                  {@render row({
                    title: t("settings.data.max_audio_cache"),
                    desc: t("settings.data.max_audio_cache_hint"),
                    control: maxAudioCacheSelect,
                  })}
                  {#snippet vaultControl()}
                    <div class="flex items-center gap-2">
                      <span class="text-xs text-muted-foreground tabular-nums">
                        {vaultStats
                          ? `${formatCacheSize(vaultStats.bytes)} / ${formatCacheSize(vaultStats.maxBytes)} (${vaultStats.count})`
                          : "…"}
                      </span>
                      <Button variant="outline" size="xs" class="h-6 px-2.5" onclick={clearAudioVault}>
                        Clear
                      </Button>
                    </div>
                  {/snippet}
                  {@render row({
                    title: "Local audio vault",
                    desc: "Cached tracks for instant offline-speed replay (LRU)",
                    control: vaultControl,
                  })}
                  {#snippet pageCacheControl()}
                    <Button variant="outline" size="xs" class="h-6 px-2.5" onclick={clearPageCacheNow}>
                      Clear
                    </Button>
                  {/snippet}
                  {@render row({
                    title: "Page & search cache",
                    desc: "Cached Home, Album, Artist, Playlist, and Search snapshots",
                    control: pageCacheControl,
                  })}
                </div>
              </section>
              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.backup")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.data.export_backup"),
                    desc: t("settings.data.export_backup_hint"),
                    control: exportBackupBtn,
                  })}
                  {@render row({
                    title: t("settings.data.import_backup"),
                    desc: t("settings.data.import_backup_hint"),
                    control: importBackupBtn,
                  })}
                  {@render row({
                    title: t("settings.data.export_library"),
                    desc: t("settings.data.export_library_hint"),
                    control: exportLibraryBtn,
                  })}
                  {@render row({
                    title: t("settings.data.import_library"),
                    desc: t("settings.data.import_library_hint"),
                    control: importLibraryBtn,
                  })}
                </div>
              </section>
                </div>
              {/if}
              {#if everAbout}
                <div class={tab === "about" ? "block" : "hidden"}>
              <div
                class="mb-7 rounded-xl border bg-gradient-to-br from-primary/8 to-transparent px-4 py-4"
              >
                <div class="flex items-center gap-2">
                  <span class="font-heading text-lg font-bold">ChorusDeck</span>
                  {#if version}
                    <span
                      class="rounded-full bg-primary/12 px-2 py-0.5 text-[11px] font-semibold text-primary"
                    >
                      v{version}
                    </span>
                  {/if}
                </div>
                <p
                  class="mt-1.5 max-w-prose text-xs leading-relaxed text-muted-foreground"
                >
                  {t("settings.about.description")}
                </p>
              </div>

              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.support")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.about.discord"),
                    desc: t("settings.about.discord_hint"),
                    control: discordButton,
                    tall: true,
                  })}
                  {@render row({
                    title: t("settings.about.kofi"),
                    desc: t("settings.about.kofi_hint"),
                    control: kofiButton,
                    tall: true,
                  })}
                  {@render row({
                    title: t("settings.about.developer_links"),
                    desc: t("settings.about.developer_links_hint"),
                    control: devLinksControl,
                    tall: true,
                  })}
                  {@render row({
                    title: t("settings.about.service_uptime"),
                    desc: t("settings.about.service_uptime_hint"),
                    control: uptimeBtn,
                    below: uptimeItems.length ? uptimeList : undefined,
                  })}
                </div>
              </section>

              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.updates")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.about.check_updates"),
                    desc:
                      updateState.available && !updateState.canInstall
                        ? `${availableMessage(updateState.available)} ${t("settings.about.update_packaged")}`
                        : updateState.available
                          ? availableMessage(updateState.available)
                          : t("settings.about.up_to_date"),
                    control: updateButton,
                    below:
                      updateResult && !updateState.available
                        ? updateAlert
                        : undefined,
                  })}
                  {@render row({
                    title: t("settings.general.update_banner"),
                    desc: t("settings.general.update_banner_hint"),
                    control: bannerSwitch,
                    tall: true,
                  })}
                  {#if betaAvailable}
                    {@render row({
                      title: t("settings.about.beta"),
                      desc: t("settings.about.beta_hint"),
                      control: betaSwitch,
                      tall: true,
                    })}
                  {/if}
                </div>
              </section>

              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.report")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.about.diagnostics"),
                    desc: t("settings.about.diagnostics_hint"),
                    control: copyDiagButton,
                    tall: true,
                    below: diagError ? diagAlert : undefined,
                  })}
                  {@render row({
                    title: t("settings.about.diagnostics_save"),
                    desc: t("settings.about.diagnostics_save_hint"),
                    control: saveDiagButton,
                  })}
                  {@render row({
                    title: t("settings.about.report_issue"),
                    desc: t("settings.about.report_issue_hint"),
                    control: reportButton,
                  })}
                </div>
              </section>

              <section class={GROUP}>
                <h3 class={LABEL}>{t("settings.sections.whats_new")}</h3>
                <div data-settings-card class={CARD}>
                  {@render row({
                    title: t("settings.about.changelog"),
                    desc: t("settings.about.version").replace(
                      "{version}",
                      version,
                    ),
                    below: changelog,
                  })}
                </div>
              </section>
                </div>
              {/if}
            {/if}
          </div>
        </div>
      </div>
    </div>

<!-- Controls. Split out so the rows above read as a list of settings rather than a wall of markup. -->
<!-- Picking refreshes the page behind the dialog once Rust has the new language: half of what is on
     screen is service's own text (#274), and that half only changes on the next fetch. -->
{#snippet languageTrigger()}
  <button
    type="button"
    onclick={() => (langOpen = !langOpen)}
    aria-expanded={langOpen}
    aria-label="{t('settings.general.language')}: {currentLocaleLabel}"
    class="flex h-9 w-44 shrink-0 cursor-pointer items-center gap-2 rounded-4xl border border-input bg-input/30 px-3 text-sm transition-colors hover:bg-input/50"
  >
    <HugeiconsIcon
      icon={Globe02Icon}
      strokeWidth={2}
      class="size-4 shrink-0 text-muted-foreground"
    />
    <span class="flex-1 truncate text-left">{currentLocaleLabel}</span>
    <HugeiconsIcon
      icon={ArrowDown01Icon}
      strokeWidth={2}
      class="size-4 shrink-0 text-muted-foreground transition-transform {langOpen
        ? 'rotate-180'
        : ''}"
    />
  </button>
{/snippet}

{#snippet languageList()}
  <LanguagePicker
    onclose={() => (langOpen = false)}
    onpick={(id) => {
      langOpen = false;
      setLocale(id).then(refreshLanguage);
    }}
  />
{/snippet}

{#snippet historySwitch()}<Switch
    checked={historyOn}
    onCheckedChange={setHistory}
  />{/snippet}
{#snippet traySwitch()}<Switch
    checked={trayOn}
    onCheckedChange={setTray}
  />{/snippet}
{#snippet trackNotificationsSwitch()}<Switch
    checked={trackNotificationsOn}
    onCheckedChange={setTrackNotifications}
  />{/snippet}
{#snippet trackNotificationsFocusedSwitch()}<Switch
    checked={trackNotificationsFocusedOn}
    onCheckedChange={setTrackNotificationsFocused}
  />{/snippet}
{#snippet playOnStartSwitch()}<Switch
    checked={playOnStartOn}
    onCheckedChange={setPlayOnStart}
  />{/snippet}
{#snippet autostartSwitch()}<Switch
    checked={autostartOn}
    onCheckedChange={setAutostart}
  />{/snippet}
{#snippet startMinimizedSwitch()}<Switch
    checked={startMinimizedOn}
    onCheckedChange={setStartMinimized}
  />{/snippet}
{#snippet systemTitlebarSwitch()}<Switch
    checked={systemTitlebarOn}
    onCheckedChange={setSystemTitlebar}
  />{/snippet}
{#snippet autoplaySwitch()}<Switch
    checked={prefs.autoplay}
    onCheckedChange={setAutoplay}
  />{/snippet}

{#snippet crossfadeSwitch()}<Switch
    checked={crossfadeOn}
    onCheckedChange={setCrossfade}
  />{/snippet}

{#snippet crossfadeSlider()}
  <div class="flex w-44 shrink-0 items-center gap-3">
    <Slider
      type="single"
      aria-label={t("settings.playback.crossfade_duration")}
      min={1}
      max={10}
      step={1}
      value={draftCrossfade ?? crossfadeSecs}
      onValueChange={(v) => (draftCrossfade = v)}
      onValueCommit={(v) => {
        draftCrossfade = undefined;
        setCrossfadeSecs(v);
      }}
    />
    <span
      class="w-8 shrink-0 text-right font-mono text-xs text-muted-foreground"
    >
      {t("settings.playback.crossfade_seconds", {
        secs: draftCrossfade ?? crossfadeSecs,
      })}
    </span>
  </div>
{/snippet}
{#snippet dupSwitch()}<Switch
    checked={preventDuplicatesOn}
    onCheckedChange={setPreventDuplicates}
  />{/snippet}
{#snippet autoPauseSwitch()}<Switch
    checked={autoPauseOn}
    onCheckedChange={setAutoPause}
  />{/snippet}
{#snippet stickyShuffleSwitch()}<Switch
    checked={stickyShuffleOn}
    onCheckedChange={setStickyShuffle}
  />{/snippet}
{#snippet shuffleWholeSwitch()}<Switch
    checked={shuffleWholeOn}
    onCheckedChange={setShuffleWhole}
  />{/snippet}
{#snippet normalizeSwitch()}<Switch
    checked={normalizeOn}
    onCheckedChange={setNormalize}
  />{/snippet}
{#snippet musicVideoSwitch()}<Switch
    checked={musicVideosOn}
    onCheckedChange={setMusicVideos}
  />{/snippet}
{#snippet videosFirstSwitch()}<Switch
    checked={videosFirstOn}
    onCheckedChange={setVideosFirst}
  />{/snippet}
{#snippet nativeVideoSwitch()}<Switch
    checked={nativeVideoOn}
    onCheckedChange={setNativeVideo}
  />{/snippet}
{#snippet ambientSwitch()}<Switch
    checked={ambientOn}
    onCheckedChange={setAmbient}
  />{/snippet}
<!-- The GPU note, behind a warning glyph by the title: it matters to the few whose card is weak,
     and a paragraph under the switch read as a reason not to try it. A popover rather than a
     tooltip, so it opens on a click or a key and can hold the link. -->
{#snippet ambientGpu()}
  <Popover.Root>
    <Popover.Trigger
      class="-m-1 cursor-pointer rounded-md p-1 text-muted-foreground transition-colors hover:text-foreground data-[state=open]:text-foreground"
      aria-label={t("settings.playback.ambient_light_gpu_title")}
      title={t("settings.playback.ambient_light_gpu_title")}
    >
      <HugeiconsIcon icon={Alert02Icon} size={14} strokeWidth={1.8} />
    </Popover.Trigger>
    <Popover.Content side="top" align="start" class="w-80 gap-3">
      <div class="flex items-start gap-2.5">
        <HugeiconsIcon
          icon={Alert02Icon}
          size={16}
          strokeWidth={1.8}
          class="mt-0.5 shrink-0"
        />
        <div class="min-w-0">
          <p class="text-sm font-semibold">
            {t("settings.playback.ambient_light_gpu_title")}
          </p>
          <p class="mt-1 text-xs leading-relaxed text-muted-foreground">
            {t("settings.playback.ambient_light_gpu")}
          </p>
        </div>
      </div>
      <Button
        variant="secondary"
        size="sm"
        class="self-start"
        onclick={() =>
          api.openExternal("https://www.videocardbenchmark.net/gpu_list.php")}
      >
        <HugeiconsIcon icon={LinkSquare02Icon} size={15} strokeWidth={1.8} />
        {t("settings.playback.ambient_light_gpu_check")}
      </Button>
    </Popover.Content>
  </Popover.Root>
{/snippet}
{#snippet preferWordsSwitch()}<Switch
    checked={preferWordsOn}
    onCheckedChange={setPreferWords}
  />{/snippet}
{#snippet hideVideoSwitch()}<Switch
    checked={hideVideosOn}
    onCheckedChange={setHideVideos}
  />{/snippet}
{#snippet bannerSwitch()}<Switch
    checked={updateBannerOn}
    onCheckedChange={setUpdateBanner}
  />{/snippet}
{#snippet betaSwitch()}<Switch
    checked={betaOn}
    onCheckedChange={setBeta}
  />{/snippet}

<!-- Segmented, not three buttons: the options are one exclusive choice and should look like it. -->
{#snippet qualityPicker()}
  <div class="flex rounded-lg bg-muted p-0.5">
    {#each QUALITIES as q (q.id)}
      <button
        type="button"
        onclick={() => setQuality(q.id)}
        aria-pressed={quality === q.id}
        class="cursor-pointer rounded-md px-3.5 py-1.5 text-xs font-medium transition-colors {quality ===
        q.id
          ? 'bg-background text-foreground shadow-sm'
          : 'text-muted-foreground hover:text-foreground'}"
      >
        {t(q.key)}
      </button>
    {/each}
  </div>
{/snippet}

{#snippet clientList()}
  <p class="mb-3 max-w-prose text-xs leading-relaxed text-muted-foreground">
    {t("settings.general.stream_clients_hint", {
      var: "CHORUSDECK_DISABLED_CLIENTS",
    })}
  </p>
  <div class="flex flex-col gap-2">
    {#each clients as name (name)}
      <div
        class="flex items-center justify-between rounded-lg bg-muted py-1.5 pr-2 pl-3"
      >
        <span class="font-mono text-xs">{name}</span>
        <Switch
          checked={!disabled.has(name)}
          onCheckedChange={() => toggleClient(name)}
        />
      </div>
    {/each}
  </div>
{/snippet}

{#snippet blockedList()}
  {#if !blocked.artists.length}
    <p class="text-xs leading-relaxed text-muted-foreground">
      {t("settings.playback.blocked_artists_empty")}
    </p>
  {:else}
    <div class="flex flex-col gap-2">
      {#each showAllBlocked ? blocked.artists : blocked.artists.slice(0, BLOCKED_PREVIEW) as entry (entry.id ?? entry.name)}
        <div
          class="flex items-center justify-between gap-2 rounded-lg bg-muted py-1.5 pr-1.5 pl-3"
        >
          <span class="truncate text-xs">{entry.name}</span>
          <Button
            variant="ghost"
            size="icon"
            class="h-7 w-7 shrink-0"
            aria-label={t("settings.playback.blocked_artists_remove", {
              name: entry.name,
            })}
            onclick={() => unblockArtist(entry)}
          >
            <HugeiconsIcon icon={RemoveIcon} class="h-3.5 w-3.5" />
          </Button>
        </div>
      {/each}
    </div>
    <div class="mt-2 flex items-center gap-1">
      {#if blocked.artists.length > BLOCKED_PREVIEW}
        <Button
          variant="ghost"
          size="sm"
          class="h-7 px-2 text-xs"
          onclick={() => (showAllBlocked = !showAllBlocked)}
        >
          {showAllBlocked
            ? t("settings.playback.blocked_artists_show_less")
            : t("settings.playback.blocked_artists_show_all", {
                count: blocked.artists.length,
              })}
        </Button>
      {/if}
      <Button
        variant="ghost"
        size="sm"
        class="ml-auto h-7 gap-1.5 px-2 text-xs"
        onclick={copyBlocked}
      >
        <HugeiconsIcon icon={Copy01Icon} class="h-3.5 w-3.5" />
        {t("settings.playback.blocked_artists_copy")}
      </Button>
    </div>
  {/if}
{/snippet}

{#snippet proxyForm()}
  <form
    class="flex gap-2"
    onsubmit={(e) => {
      e.preventDefault();
      saveProxy();
    }}
  >
    <Input
      bind:value={proxyInput}
      placeholder={t("settings.general.proxy_placeholder")}
    />
    <Button type="submit" variant="outline">{t("common.save")}</Button>
  </form>
{/snippet}

{#snippet clearButton()}
  <Button
    variant="outline"
    size="xs"
    class="h-5 px-2"
    onclick={doClearCaches}
    disabled={clearing}
  >
    {clearing ? t("common.loading") : t("settings.data.clear_cache_button")}
  </Button>
{/snippet}

{#snippet usageTotalText()}
  <span class="text-sm font-medium tabular-nums"
    >{usage ? formatCacheSize(usageTotal) : "…"}</span
  >
{/snippet}

<!-- One segment per kind, sized by its share; the rows below are its legend. -->
{#snippet usageBar()}
  <div
    class="flex h-2 gap-0.5 overflow-hidden rounded-full {usage
      ? ''
      : 'bg-muted'}"
  >
    {#each STORAGE as s (s.id)}
      {#if usage && usageTotal > 0 && usage[s.id] > 0}
        <div
          class="min-w-1 basis-0"
          style:flex-grow={usage[s.id] / usageTotal}
          style:background={s.color}
        ></div>
      {/if}
    {/each}
  </div>
{/snippet}

{#snippet copyDiagButton()}
  <Button
    variant="secondary"
    size="sm"
    onclick={copyDiagnostics}
    disabled={diagState === "busy"}
  >
    {diagState === "copied"
      ? t("settings.about.diagnostics_copied")
      : t("settings.about.copy")}
  </Button>
{/snippet}

{#snippet saveDiagButton()}
  <Button
    variant="secondary"
    size="sm"
    onclick={saveDiagnostics}
    disabled={diagState === "busy"}
  >
    {diagState === "saved"
      ? t("settings.about.diagnostics_saved")
      : t("common.save")}
  </Button>
{/snippet}

{#snippet reportButton()}
  <Button size="sm" onclick={openBugForm}
    >{t("settings.about.report_issue_button")}</Button
  >
{/snippet}

{#snippet discordButton()}
  <Button
    variant="secondary"
    size="sm"
    onclick={() => api.openExternal(api.DISCORD_URL)}
  >
    <HugeiconsIcon icon={DiscordIcon} size={15} strokeWidth={1.8} />
    {t("settings.about.discord_button")}
  </Button>
{/snippet}

{#snippet kofiButton()}
  <Button
    variant="secondary"
    size="sm"
    onclick={() => api.openExternal("https://ko-fi.com/simohypers")}
  >
    <HugeiconsIcon icon={Coffee02Icon} size={15} strokeWidth={1.8} />
    {t("settings.about.kofi_button")}
  </Button>
{/snippet}

{#snippet diagAlert()}
  <Alert variant="destructive" class="mt-3">
    <AlertDescription>{diagError}</AlertDescription>
  </Alert>
{/snippet}

{#snippet updateButton()}
  {#if updateState.available && !updateState.canInstall}
    <Button size="sm" onclick={openDownloadPage}
      >{t("settings.about.download_page")}</Button
    >
  {:else if updateState.available}
    <Button size="sm" onclick={installUpdate} disabled={updateState.installing}>
      {updateState.installing
        ? t("common.loading")
        : t("settings.about.install_update")}
    </Button>
  {:else}
    <Button
      variant="outline"
      size="sm"
      onclick={checkUpdates}
      disabled={updateState.checking}
    >
      {updateState.checking
        ? t("settings.about.checking_updates")
        : t("settings.about.check_updates")}
    </Button>
  {/if}
{/snippet}

{#snippet updateAlert()}
  <Alert variant={updateResult?.error ? "destructive" : "default"}>
    <AlertDescription>{updateResult?.message}</AlertDescription>
  </Alert>
{/snippet}

{#snippet changelog()}
  <Changelog current={version} />
{/snippet}

{#snippet karaokeDeviceControl()}
  <Select.Root
    type="single"
    value={karaokeAvailability.device}
    onValueChange={(v) => void setKaraokeDevice(v as api.KaraokeDevice)}
  >
    <Select.Trigger
      class="w-48 shrink-0"
      aria-label={t("karaoke.settings.device")}
    >
      <span class="flex-1 truncate text-left">
        {karaokeDeviceOptions.find(
          (o) => o.value === karaokeAvailability.device,
        )?.label ?? karaokeDeviceOptions[0].label}
      </span>
    </Select.Trigger>
    <Select.Content>
      {#each karaokeDeviceOptions as opt (opt.value)}
        <Select.Item value={opt.value} label={opt.label}
          >{opt.label}</Select.Item
        >
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet karaokeModelControl()}
  <Select.Root
    type="single"
    value={karaokeSelection.model}
    onValueChange={setKaraokeModel}
  >
    <Select.Trigger
      class="w-48 shrink-0"
      aria-label={t("karaoke.settings.model")}
    >
      <span class="flex-1 truncate text-left">
        {karaokeModelOptions.find((o) => o.value === karaokeSelection.model)
          ?.label ?? karaokeSelection.model}
      </span>
    </Select.Trigger>
    <Select.Content>
      {#each karaokeModelOptions as opt (opt.value)}
        <Select.Item value={opt.value} label={opt.label}
          >{opt.label}</Select.Item
        >
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet karaokeModelBelow()}
  {@const currentModelSt =
    karaokeModels[karaokeSelection.model] ?? karaokeModels.light}
  {@const sizeStr = tierMB(karaokeSelection.model)}
  {@const downloadedStr = (currentModelSt.downloaded / 1048576).toFixed(1)}
  {@const totalStr = (currentModelSt.total / 1048576).toFixed(1)}
  {@const anyDownloading = Object.values(karaokeModels).some(
    (m) => m.downloading,
  )}
  {@const isDisabled = playback.karaoke || anyDownloading}
  {@const disableReason = playback.karaoke
    ? t("karaoke.settings.delete_in_use")
    : anyDownloading
      ? t("karaoke.settings.delete_in_use")
      : ""}
  <div class="flex items-center justify-between pt-1">
    <span class="text-xs text-muted-foreground flex items-center gap-2">
      {#if currentModelSt.installed}
        <span>{t("karaoke.settings.model_installed", { size: sizeStr })}</span>
        <Button
          variant="outline"
          size="sm"
          class="h-6 px-2 text-xs"
          disabled={isDisabled}
          title={isDisabled ? disableReason : undefined}
          onclick={() => {
            if (deleteConfirmModel === karaokeSelection.model) {
              deleteConfirmModel = null;
              deleteKaraokeModel(karaokeSelection.model);
            } else {
              deleteConfirmModel = karaokeSelection.model;
            }
          }}
        >
          {deleteConfirmModel === karaokeSelection.model
            ? t("karaoke.settings.delete_confirm")
            : t("karaoke.settings.delete")}
        </Button>
      {:else if currentModelSt.downloading}
        {downloadedStr} / {totalStr} MB
      {:else}
        {t("karaoke.settings.model_missing")}
      {/if}
    </span>
    {#if !currentModelSt.installed && !currentModelSt.downloading}
      <Button
        size="sm"
        onclick={() => {
          karaokeConsent.model = karaokeSelection.model;
          karaokeConsent.enableAfter = false;
          karaokeConsent.open = true;
        }}
      >
        {t("karaoke.download")}
      </Button>
    {:else if currentModelSt.downloading}
      <Button variant="outline" size="sm" onclick={cancelKaraokeModelDownload}>
        {t("karaoke.cancel")}
      </Button>
    {/if}
  </div>
{/snippet}

{#snippet karaokeStatusControl()}
  <div class="flex items-center gap-3">
    <span class="text-xs text-muted-foreground">
      {#if karaokeAvailability.reason}
        {t(`karaoke.unavailable.${karaokeAvailability.reason}`)}
      {:else if karaokeAvailability.processor === "gpu"}
        {t("karaoke.settings.processor_gpu")}
      {:else if karaokeAvailability.processor === "cpu"}
        {t("karaoke.settings.processor_cpu")}
      {:else}
        {t("karaoke.settings.not_started")}
      {/if}
    </span>
    {#if karaokeAvailability.reason === "vc_runtime"}
      <Button
        variant="outline"
        size="sm"
        onclick={() => api.openExternal(api.VC_REDIST_URL)}
      >
        {t("karaoke.settings.get_vc_redist")}
      </Button>
    {/if}
  </div>
{/snippet}

{#snippet karaokeCreditControl()}
  <Button variant="outline" size="sm" onclick={() => api.openExternal(UVR_URL)}>
    {t("karaoke.consent.credit_link")}
  </Button>
{/snippet}

{#snippet karaokeCacheLimitControl()}
  <Select.Root
    type="single"
    value={String(karaokeCacheLimit)}
    onValueChange={setKaraokeCacheLimit}
  >
    <Select.Trigger
      class="w-40 shrink-0"
      aria-label={t("karaoke.settings.cache_limit")}
    >
      <span class="flex-1 truncate text-left">
        {karaokeCacheOptions.find((o) => o.value === String(karaokeCacheLimit))
          ?.label ?? `${karaokeCacheLimit} MB`}
      </span>
    </Select.Trigger>
    <Select.Content>
      {#each karaokeCacheOptions as opt (opt.value)}
        <Select.Item value={opt.value} label={opt.label}
          >{opt.label}</Select.Item
        >
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}

{#snippet karaokeCacheUsedControl()}
  <div class="flex items-center gap-3">
    <span class="text-xs text-muted-foreground">
      {formatCacheSize(karaokeCacheBytes)}
    </span>
    {@render karaokeClearButton()}
  </div>
{/snippet}

{#snippet karaokeClearButton(small = false)}
  <Button
    variant={clearCacheConfirm ? "destructive" : "outline"}
    size={small ? "xs" : "sm"}
    class={small ? "h-5 px-2" : ""}
    onclick={clearKaraokeCache}
  >
    {clearCacheConfirm
      ? t("karaoke.settings.clear_confirm")
      : t("karaoke.settings.clear")}
  </Button>
{/snippet}

{#snippet clearListenHistoryBtn()}
  <Button variant={clearHistoryConfirm ? "destructive" : "outline"} size="sm" onclick={doClearListenHistory}>
    {clearHistoryConfirm ? "Confirm clear" : "Clear"}
  </Button>
{/snippet}
{#snippet pauseSearchHistorySwitch()}
  <Switch checked={settings.pause_search_history === "true"} onCheckedChange={(v) => setBoolSetting("pause_search_history", v)} />
{/snippet}
{#snippet clearSearchHistoryBtn()}
  <Button variant="outline" size="sm" onclick={doClearSearchHistory}>Clear</Button>
{/snippet}

{#snippet contentCountrySelect()}
  {@const countries = ["US", "IN", "GB", "CA", "AU", "DE", "FR", "JP", "KR", "BR"]}
  <Select.Root type="single" value={settings.content_country || "US"} onValueChange={(v) => setStringSetting("content_country", v)}>
    <Select.Trigger class="w-32 shrink-0 text-xs">{settings.content_country || "US"}</Select.Trigger>
    <Select.Content>
      {#each countries as c (c)}
        <Select.Item value={c}>{c}</Select.Item>
      {/each}
    </Select.Content>
  </Select.Root>
{/snippet}
{#snippet hideExplicitSwitch()}
  <Switch checked={settings.hide_explicit === "true"} onCheckedChange={(v) => setBoolSetting("hide_explicit", v)} />
{/snippet}
{#snippet sponsorBlockSwitch()}
  <Switch checked={settings.sponsor_block !== "false"} onCheckedChange={(v) => setBoolSetting("sponsor_block", v)} />
{/snippet}
{#snippet artistDescSwitch()}
  <Switch checked={settings.show_artist_desc !== "false"} onCheckedChange={(v) => setBoolSetting("show_artist_desc", v)} />
{/snippet}
{#snippet artistSubsSwitch()}
  <Switch checked={settings.show_artist_subs !== "false"} onCheckedChange={(v) => setBoolSetting("show_artist_subs", v)} />
{/snippet}
{#snippet artistMonthlySwitch()}
  <Switch checked={settings.show_artist_monthly !== "false"} onCheckedChange={(v) => setBoolSetting("show_artist_monthly", v)} />
{/snippet}

{#snippet dataSaverSwitch()}
  <Switch checked={settings.data_saver === "true"} onCheckedChange={(v) => setBoolSetting("data_saver", v)} />
{/snippet}
{#snippet skipSilenceSwitch()}
  <Switch checked={settings.skip_silence === "true"} onCheckedChange={(v) => setBoolSetting("skip_silence", v)} />
{/snippet}
{#snippet skipSilenceInstantSwitch()}
  <Switch checked={settings.skip_silence_instant === "true"} onCheckedChange={(v) => setBoolSetting("skip_silence_instant", v)} />
{/snippet}
{#snippet eqEnabledSwitch()}
  <Switch checked={eqEnabled} onCheckedChange={(v) => setBoolSetting("eq_enabled", v)} />
{/snippet}
{#snippet eqPanel()}
  <div class="space-y-3 rounded-xl bg-muted/30 p-3">
    <div class="grid grid-cols-5 gap-3 sm:grid-cols-10">
      {#each EQ_FREQS as freq, i (freq)}
        <div class="flex flex-col items-center gap-1.5">
          <span class="font-mono text-[10px] text-muted-foreground tabular-nums">{eqBands[i] > 0 ? `+${eqBands[i].toFixed(0)}` : eqBands[i].toFixed(0)}</span>
          <Slider type="single" orientation="vertical" min={-12} max={12} step={1} value={eqBands[i]} onValueCommit={(v: number) => setEqBand(i, v)} class="h-24" />
          <span class="text-[10px] font-medium text-muted-foreground">{freq}</span>
        </div>
      {/each}
    </div>
    <div class="flex justify-end">
      <Button variant="ghost" size="xs" onclick={() => setStringSetting("eq_bands", JSON.stringify([0,0,0,0,0,0,0,0,0,0]))}>
        {t("settings.playback.eq_reset")}
      </Button>
    </div>
  </div>
{/snippet}
{#snippet preloadCountSelect()}
  <Select.Root type="single" value={settings.preload_count || "1"} onValueChange={(v) => setStringSetting("preload_count", v)}>
    <Select.Trigger class="w-32 shrink-0 text-xs">{settings.preload_count || "1"} song(s)</Select.Trigger>
    <Select.Content>
      <Select.Item value="0">Off</Select.Item>
      <Select.Item value="1">1 song</Select.Item>
      <Select.Item value="2">2 songs</Select.Item>
      <Select.Item value="3">3 songs</Select.Item>
    </Select.Content>
  </Select.Root>
{/snippet}
{#snippet preloadLyricsSwitch()}
  <Switch checked={settings.preload_lyrics !== "false"} onCheckedChange={(v) => setBoolSetting("preload_lyrics", v)} />
{/snippet}
{#snippet autoSkipErrorSwitch()}
  <Switch checked={settings.auto_skip_error === "true"} onCheckedChange={(v) => setBoolSetting("auto_skip_error", v)} />
{/snippet}

{#snippet lastfmBtn()}
  {#if lastfmStatus.connected}
    <Button variant="outline" size="sm" onclick={async () => { await api.lastfmDisconnect(); await refreshScrobbleStatuses(); }}>Disconnect</Button>
  {:else}
    <Button variant="outline" size="sm" onclick={async () => { await api.lastfmConnect(); setTimeout(refreshScrobbleStatuses, 2000); }}>Connect</Button>
  {/if}
{/snippet}
{#snippet lbDisconnectBtn()}
  <Button variant="outline" size="sm" onclick={async () => { await api.listenbrainzDisconnect(); await refreshScrobbleStatuses(); }}>Disconnect</Button>
{/snippet}
{#snippet lbConnectForm()}
  <div class="flex flex-wrap items-center gap-2">
    <Input bind:value={lbTokenInput} placeholder="ListenBrainz user token" class="h-8 w-52 text-xs" type="password" />
    <Input bind:value={lbUrlInput} placeholder="Custom URL (optional)" class="h-8 w-44 text-xs" />
    <Button variant="outline" size="sm" disabled={lbBusy || !lbTokenInput.trim()} onclick={connectListenBrainz}>Connect</Button>
  </div>
{/snippet}
{#snippet scrobbleEnableSwitch()}
  <Switch checked={scrobbleCfg.enabled} onCheckedChange={(v) => updateScrobbleCfg({ enabled: v })} />
{/snippet}
{#snippet scrobbleNowPlayingSwitch()}
  <Switch checked={scrobbleCfg.now_playing} onCheckedChange={(v) => updateScrobbleCfg({ now_playing: v })} />
{/snippet}
{#snippet primaryArtistSwitch()}
  <Switch checked={settings.lastfm_primary_artist === "true"} onCheckedChange={(v) => setBoolSetting("lastfm_primary_artist", v)} />
{/snippet}
{#snippet primaryStrictSwitch()}
  <Switch checked={settings.lastfm_primary_strict === "true"} onCheckedChange={(v) => setBoolSetting("lastfm_primary_strict", v)} />
{/snippet}
{#snippet cipherRefreshBtn()}
  <Button variant="outline" size="sm" disabled={cipherBusy} onclick={doCipherRefresh}>Refresh</Button>
{/snippet}

{#snippet proxyTypeSelect()}
  <Select.Root type="single" value={settings.proxy_type || "http"} onValueChange={(v) => setStringSetting("proxy_type", v)}>
    <Select.Trigger class="w-32 shrink-0 text-xs uppercase">{settings.proxy_type || "http"}</Select.Trigger>
    <Select.Content>
      <Select.Item value="http">HTTP</Select.Item>
      <Select.Item value="socks">SOCKS5</Select.Item>
    </Select.Content>
  </Select.Root>
{/snippet}
{#snippet ipVersionSelect()}
  <Select.Root type="single" value={settings.ip_version || "auto"} onValueChange={(v) => setStringSetting("ip_version", v)}>
    <Select.Trigger class="w-36 shrink-0 text-xs">{settings.ip_version === "ipv4" ? "Forced IPv4" : settings.ip_version === "ipv6" ? "Forced IPv6" : "Automatic"}</Select.Trigger>
    <Select.Content>
      <Select.Item value="auto">Automatic</Select.Item>
      <Select.Item value="ipv4">Forced IPv4</Select.Item>
      <Select.Item value="ipv6">Forced IPv6</Select.Item>
    </Select.Content>
  </Select.Root>
{/snippet}
{#snippet maxAudioCacheSelect()}
  <Select.Root type="single" value={settings.max_audio_cache_mb || "1024"} onValueChange={(v) => setStringSetting("max_audio_cache_mb", v)}>
    <Select.Trigger class="w-36 shrink-0 text-xs">{settings.max_audio_cache_mb === "-1" ? "Unlimited" : settings.max_audio_cache_mb === "0" ? "Disabled" : `${settings.max_audio_cache_mb || "1024"} MB`}</Select.Trigger>
    <Select.Content>
      <Select.Item value="0">Disabled</Select.Item>
      <Select.Item value="256">256 MB</Select.Item>
      <Select.Item value="512">512 MB</Select.Item>
      <Select.Item value="1024">1 GB</Select.Item>
      <Select.Item value="2048">2 GB</Select.Item>
      <Select.Item value="4096">4 GB</Select.Item>
      <Select.Item value="-1">Unlimited</Select.Item>
    </Select.Content>
  </Select.Root>
{/snippet}
{#snippet exportBackupBtn()}
  <Button variant="outline" size="sm" onclick={doExportBackup}>Export</Button>
{/snippet}
{#snippet importBackupBtn()}
  <Button variant="outline" size="sm" onclick={doImportBackup}>Import</Button>
{/snippet}
{#snippet exportLibraryBtn()}
  <Button variant="outline" size="sm" onclick={doExportLibrary}>Export</Button>
{/snippet}
{#snippet importLibraryBtn()}
  <Button variant="outline" size="sm" onclick={doImportLibrary}>Import</Button>
{/snippet}

{#snippet devLinksControl()}
  <div class="flex flex-wrap gap-1.5">
    <Button variant="outline" size="xs" onclick={() => api.openExternal("https://github.com/pushkarverse")}>pushkar</Button>
    <Button variant="outline" size="xs" onclick={() => api.openExternal("https://github.com/gamessparky998/")}>Shubhrajit</Button>
    <Button variant="outline" size="xs" onclick={() => api.openExternal("https://github.com/chorus-mu/Chorus-Music")}>Repo</Button>
  </div>
{/snippet}
{#snippet uptimeBtn()}
  <Button variant="outline" size="sm" disabled={uptimeLoading} onclick={checkServiceUptime}>
    {uptimeLoading ? "Checking…" : "Check"}
  </Button>
{/snippet}
{#snippet uptimeList()}
  <div class="grid grid-cols-1 gap-1.5 sm:grid-cols-2">
    {#each uptimeItems as item (item.name)}
      <div class="flex items-center justify-between rounded-lg border bg-muted/20 px-3 py-1.5 text-xs">
        <span class="font-medium">{item.name}</span>
        <span class="font-mono text-[11px] {item.online ? 'text-emerald-500' : 'text-destructive'}">
          {item.online ? `Online (${item.latency_ms}ms)` : "Offline"}
        </span>
      </div>
    {/each}
  </div>
{/snippet}
