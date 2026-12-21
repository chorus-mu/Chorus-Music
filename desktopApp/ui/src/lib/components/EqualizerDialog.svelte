<script lang="ts">
  // 10-band Equalizer dialog matching Android's AxionEqScreen & shared EqPresets:
  // real dB (-12..+12), Auto-Preamp anti-clipping headroom, manual Preamp slider, and curve.
  import * as Dialog from "$lib/components/ui/dialog";
  import { Button } from "$lib/components/ui/button";
  import { Switch } from "$lib/components/ui/switch";
  import { Slider } from "$lib/components/ui/slider";
  import { invoke } from "$lib/ipc";
  import { toast } from "$lib/player.svelte";

  let { open = $bindable(false) }: { open?: boolean } = $props();

  const FREQS = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
  const PRESETS: { id: string; name: string; bands: number[] }[] = [
    { id: "flat", name: "Flat", bands: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0] },
    { id: "chorus_signature", name: "Chorus Signature", bands: [2.5, 2, 1, 0, -0.5, 0, 1.5, 2.5, 3, 2.5] },
    { id: "bass_boost", name: "Bass Boost", bands: [6, 5.5, 4, 1.5, 0, -0.5, 0, 1, 2, 2.5] },
    { id: "soft_bass", name: "Soft Bass", bands: [4, 3.5, 2.5, 1, 0, 0, 0.5, 1, 1.5, 2] },
    { id: "vocal_clarity", name: "Vocal Clarity", bands: [-2.5, -1.5, -0.5, 1, 3, 4, 3.5, 2, 0.5, -0.5] },
    { id: "acoustic", name: "Acoustic", bands: [2.5, 2, 1, 1.5, 2, 1.5, 2.5, 3, 2.5, 1.5] },
    { id: "electronic", name: "Electronic", bands: [5, 4, 2, -1, -2, 1, 2.5, 4, 5, 5.5] },
    { id: "rock", name: "Rock", bands: [4.5, 3.5, 2, 0.5, -1.5, 1.5, 3, 3.5, 4.5, 5] },
    { id: "pop", name: "Pop", bands: [-1.5, 0, 1.5, 2.5, 3.5, 3, 2, 1, -0.5, -1.5] },
    { id: "jazz", name: "Jazz", bands: [2.5, 1.5, 1, 2, 2.5, 2.5, 1.5, 2.5, 3, 2.5] },
    { id: "treble_boost", name: "Treble Boost", bands: [0, 0, 0, 0, 0, 1, 2.5, 4, 5.5, 6] },
    { id: "late_night", name: "Late Night", bands: [3, 2.5, 1.5, 0.5, -1, -1, -0.5, -1.5, -2.5, -3] },
  ];

  let enabled = $state(false);
  let autoPreamp = $state(true);
  let preampDb = $state(0);
  let bands = $state<number[]>([0, 0, 0, 0, 0, 0, 0, 0, 0, 0]);
  let selectedPreset = $state("flat");

  const effectivePreamp = $derived.by(() => {
    if (!autoPreamp) return preampDb;
    const maxBoost = Math.max(0, ...bands);
    const overlap = bands.filter((b) => b > 1).length >= 2 ? 1 : 0;
    return Math.min(preampDb, Math.max(-18, -(maxBoost + overlap)));
  });

  const curvePath = $derived.by(() => {
    const w = 360;
    const h = 72;
    const mid = h / 2;
    const step = w / 9;
    return bands
      .map((db, i) => {
        const x = i * step;
        const y = mid - (Math.max(-12, Math.min(12, db)) / 12) * (h * 0.42);
        if (i === 0) return `M ${x} ${y}`;
        const px = (i - 1) * step;
        const py = mid - (Math.max(-12, Math.min(12, bands[i - 1])) / 12) * (h * 0.42);
        const cx = (px + x) / 2;
        return `C ${cx} ${py}, ${cx} ${y}, ${x} ${y}`;
      })
      .join(" ");
  });

  $effect(() => {
    if (!open) return;
    invoke<{ enabled: boolean; autoPreamp: boolean; preampDb: number; bands: number[] }>("get_eq")
      .then((res) => {
        if (!res) return;
        enabled = !!res.enabled;
        autoPreamp = res.autoPreamp !== false;
        preampDb = typeof res.preampDb === "number" ? res.preampDb : 0;
        if (Array.isArray(res.bands) && res.bands.length === 10) {
          bands = res.bands.slice();
        }
      })
      .catch(() => {});
  });

  function pushEq() {
    invoke("set_eq", { enabled, autoPreamp, preampDb, bands: bands.slice() }).catch((e) =>
      toast.error(String(e))
    );
  }

  function applyPreset(p: { id: string; bands: number[] }) {
    selectedPreset = p.id;
    bands = p.bands.slice();
    pushEq();
  }

  function fmtFreq(hz: number) {
    return hz >= 1000 ? `${hz / 1000}k` : `${hz}`;
  }
</script>

<Dialog.Root bind:open>
  <Dialog.Content class="sm:max-w-lg flex flex-col gap-4 max-h-[85vh] overflow-y-auto">
    <div class="flex items-center justify-between gap-4">
      <div>
        <Dialog.Title class="font-heading text-base font-semibold">Equalizer</Dialog.Title>
        <Dialog.Description class="text-xs text-muted-foreground mt-0.5">
          10-band EQ with automatic headroom & soft limiter (zero clipping).
        </Dialog.Description>
      </div>
      <Switch
        bind:checked={enabled}
        onCheckedChange={() => pushEq()}
        aria-label="Enable Equalizer"
      />
    </div>

    <div class="rounded-lg border bg-card p-3">
      <div class="mb-2 flex items-center justify-between text-[11px] text-muted-foreground">
        <span class="font-semibold uppercase tracking-wider">Response curve</span>
        <span class="font-mono text-primary">
          Headroom {effectivePreamp >= 0 ? `+${effectivePreamp.toFixed(1)}` : effectivePreamp.toFixed(1)} dB
        </span>
      </div>
      <svg viewBox="0 0 360 72" class="h-[72px] w-full">
        <line x1="0" y1="36" x2="360" y2="36" stroke="currentColor" stroke-opacity="0.2" stroke-width="1" />
        <path
          d={curvePath}
          fill="none"
          stroke={enabled ? "hsl(var(--primary))" : "currentColor"}
          stroke-opacity={enabled ? 1 : 0.35}
          stroke-width="2.5"
          stroke-linecap="round"
        />
      </svg>
    </div>

    <div class="flex flex-col gap-2 rounded-lg border bg-card p-3">
      <div class="flex items-center justify-between">
        <div>
          <p class="text-xs font-medium">Auto-Preamp (Anti-Clipping)</p>
          <p class="text-[11px] text-muted-foreground">Reduces input gain automatically when boosting bands.</p>
        </div>
        <Switch bind:checked={autoPreamp} onCheckedChange={() => pushEq()} />
      </div>
      <div class="flex items-center gap-3 pt-1">
        <span class="w-20 text-[11px] text-muted-foreground">Preamp</span>
        <Slider
          type="single"
          min={-18}
          max={12}
          step={0.5}
          value={preampDb}
          disabled={!enabled}
          onValueChange={(v: number) => {
            preampDb = v;
            pushEq();
          }}
          class="flex-1"
        />
        <span class="w-12 text-right font-mono text-[11px]">
          {preampDb >= 0 ? `+${preampDb.toFixed(1)}` : preampDb.toFixed(1)}
        </span>
      </div>
    </div>

    <div class="flex flex-wrap gap-1.5">
      {#each PRESETS as p (p.id)}
        <Button
          size="xs"
          variant={selectedPreset === p.id ? "default" : "outline"}
          disabled={!enabled}
          onclick={() => applyPreset(p)}
        >
          {p.name}
        </Button>
      {/each}
    </div>

    <div class="flex flex-col gap-2 rounded-lg border bg-card p-3">
      <div class="mb-1 flex items-center justify-between">
        <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
          Bands (-12 to +12 dB)
        </span>
        <Button
          variant="ghost"
          size="xs"
          disabled={!enabled}
          onclick={() => {
            preampDb = 0;
            applyPreset(PRESETS[0]);
          }}
        >
          Reset
        </Button>
      </div>
      {#each FREQS as freq, i (freq)}
        <div class="flex items-center gap-3">
          <span class="w-9 text-[11px] text-muted-foreground">{fmtFreq(freq)}</span>
          <Slider
            type="single"
            min={-12}
            max={12}
            step={0.5}
            value={bands[i]}
            disabled={!enabled}
            onValueChange={(v: number) => {
              const next = bands.slice();
              next[i] = v;
              bands = next;
              selectedPreset = "custom";
              pushEq();
            }}
            class="flex-1"
          />
          <span class="w-10 text-right font-mono text-[11px]">
            {bands[i] >= 0 ? `+${bands[i].toFixed(1)}` : bands[i].toFixed(1)}
          </span>
        </div>
      {/each}
    </div>
  </Dialog.Content>
</Dialog.Root>
