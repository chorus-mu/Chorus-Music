<script lang="ts">
  import { t } from "$lib/i18n.svelte";
  import { cn } from "$lib/utils";
  import {
    CHORUSDECK_STEM_RIGHT,
    CHORUSDECK_WAVE_OUTER,
    CHORUSDECK_WAVE_CUTOUT,
  } from "./chorusdeck_paths";

  let {
    class: className = "",
    screen = false,
    label = "",
  }: {
    class?: string;
    screen?: boolean;
    label?: string;
  } = $props();
</script>

{#if screen}
  <!-- Full-screen / container acoustic resonance loader: no background box, no text, pure fluid music animation -->
  <div
    role="status"
    aria-label={label || t("common.loading")}
    class={cn(
      "relative flex items-center justify-center p-4 select-none overflow-visible bg-transparent",
      className,
    )}
  >
    <!-- Ambient acoustic aura (floating behind, 0 layout footprint) -->
    <div
      aria-hidden="true"
      class="pointer-events-none absolute -inset-8 rounded-full bg-primary/10 blur-3xl deck-ambient-glow"
    ></div>

    <!-- Main Acoustic Stage -->
    <div class="relative flex items-center justify-center size-36 sm:size-44">
      <svg
        viewBox="0 0 512 512"
        fill="none"
        xmlns="http://www.w3.org/2000/svg"
        class="relative z-10 size-full text-primary overflow-visible drop-shadow-[0_0_20px_currentColor]"
      >
        <defs>
          <!-- Radiant metallic soundwave gradient -->
          <linearGradient id="deckAcousticGlow" x1="15%" y1="10%" x2="85%" y2="90%">
            <stop offset="0%" stop-color="currentColor" stop-opacity="1" />
            <stop offset="50%" stop-color="currentColor" stop-opacity="0.82" />
            <stop offset="100%" stop-color="currentColor" stop-opacity="0.95" />
          </linearGradient>

          <!-- Outer vinyl ring gradient -->
          <linearGradient id="deckOrbitGrad" x1="0%" y1="0%" x2="100%" y2="100%">
            <stop offset="0%" stop-color="currentColor" stop-opacity="0.8" />
            <stop offset="50%" stop-color="currentColor" stop-opacity="0.1" />
            <stop offset="100%" stop-color="currentColor" stop-opacity="0.6" />
          </linearGradient>
        </defs>

        <!-- Dynamic Concentric Soundwave Ripples (propagating from acoustic center) -->
        <circle
          cx="256"
          cy="260"
          r="100"
          stroke="currentColor"
          stroke-width="2.5"
          class="deck-wave-pulse deck-wave-1"
        />
        <circle
          cx="256"
          cy="260"
          r="100"
          stroke="currentColor"
          stroke-width="2"
          class="deck-wave-pulse deck-wave-2"
        />
        <circle
          cx="256"
          cy="260"
          r="100"
          stroke="currentColor"
          stroke-width="1.5"
          class="deck-wave-pulse deck-wave-3"
        />

        <!-- Vinyl Grooves / Acoustic Orbit Ring (Spinning at 33 RPM aesthetic) -->
        <circle
          cx="256"
          cy="260"
          r="175"
          stroke="url(#deckOrbitGrad)"
          stroke-width="2"
          stroke-dasharray="16 12 48 12 8 8"
          stroke-linecap="round"
          class="deck-vinyl-ring"
        />
        <circle
          cx="256"
          cy="260"
          r="215"
          stroke="currentColor"
          stroke-opacity="0.18"
          stroke-width="1"
          stroke-dasharray="6 14"
          class="deck-vinyl-ring-reverse"
        />

        <!-- Orbiting Acoustic Particle Beads -->
        <g class="deck-orbit-group">
          <circle cx="431" cy="260" r="4.5" fill="currentColor" class="deck-bead deck-bead-1" />
          <circle cx="81" cy="260" r="3.5" fill="currentColor" class="deck-bead deck-bead-2" />
          <circle cx="256" cy="85" r="4" fill="currentColor" class="deck-bead deck-bead-3" />
        </g>

        <!-- Core Emblem Group with Fluid Squash & Stretch Beat -->
        <g class="deck-core-mark">
          <!-- Right Stem & Note -->
          <path
            d={CHORUSDECK_STEM_RIGHT}
            fill="url(#deckAcousticGlow)"
          />
          <!-- Acoustic Ribbon & Left Note -->
          <path
            fill-rule="evenodd"
            clip-rule="evenodd"
            d="{CHORUSDECK_WAVE_OUTER} {CHORUSDECK_WAVE_CUTOUT}"
            fill="url(#deckAcousticGlow)"
          />
        </g>
      </svg>
    </div>
  </div>
{:else}
  <!-- Inline / Compact Beat Loader for buttons, cards, and micro-slots -->
  <div
    role="status"
    aria-label={label || t("common.loading")}
    class={cn("relative inline-flex items-center justify-center shrink-0 select-none", className)}
  >
    <svg
      viewBox="0 0 512 512"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      class="size-full text-current overflow-visible"
    >
      <defs>
        <linearGradient id="deckInlineGrad" x1="10%" y1="10%" x2="90%" y2="90%">
          <stop offset="0%" stop-color="currentColor" stop-opacity="1" />
          <stop offset="100%" stop-color="currentColor" stop-opacity="0.85" />
        </linearGradient>
      </defs>

      <!-- Compact Sound Pulse Waves -->
      <circle
        cx="256"
        cy="260"
        r="130"
        stroke="currentColor"
        stroke-width="16"
        class="deck-wave-pulse-inline"
      />

      <!-- Compact Orbit Track -->
      <circle
        cx="256"
        cy="260"
        r="210"
        stroke="currentColor"
        stroke-width="18"
        stroke-dasharray="140 70"
        stroke-linecap="round"
        stroke-opacity="0.45"
        class="deck-vinyl-ring"
      />

      <!-- Core Emblem with Lively Musical Beat -->
      <g class="deck-core-mark-compact">
        <path
          d={CHORUSDECK_STEM_RIGHT}
          fill="url(#deckInlineGrad)"
        />
        <path
          fill-rule="evenodd"
          clip-rule="evenodd"
          d="{CHORUSDECK_WAVE_OUTER} {CHORUSDECK_WAVE_CUTOUT}"
          fill="url(#deckInlineGrad)"
        />
      </g>
    </svg>
  </div>
{/if}

<style>
  /* =========================================================================
     ChorusDeck Pure Acoustic Physics Engine (Euler Spring & Harmonic Waveforms)
     ========================================================================= */

  /* Musical Vital Heartbeat (128 BPM pulse with volume-preserving squash & stretch) */
  @keyframes deck-heartbeat {
    0% {
      transform: scale(0.96);
      filter: drop-shadow(0 0 6px currentColor);
    }
    14% {
      transform: scale(1.08, 1.05);
      filter: drop-shadow(0 0 16px currentColor);
    }
    28% {
      transform: scale(0.98, 0.99);
      filter: drop-shadow(0 0 8px currentColor);
    }
    42% {
      transform: scale(1.03, 1.02);
      filter: drop-shadow(0 0 12px currentColor);
    }
    70% {
      transform: scale(0.96);
      filter: drop-shadow(0 0 6px currentColor);
    }
    100% {
      transform: scale(0.96);
      filter: drop-shadow(0 0 6px currentColor);
    }
  }

  .deck-core-mark {
    transform-origin: 256px 260px;
    animation: deck-heartbeat 1.6s cubic-bezier(0.2, 0.8, 0.2, 1) infinite;
  }

  .deck-core-mark-compact {
    transform-origin: 256px 260px;
    animation: deck-heartbeat 1.4s cubic-bezier(0.2, 0.8, 0.2, 1) infinite;
  }

  /* Radial Harmonic Acoustic Waves expanding into space */
  @keyframes deck-soundwave-expand {
    0% {
      transform: scale(0.65);
      opacity: 0.85;
      stroke-width: 6px;
    }
    50% {
      opacity: 0.45;
      stroke-width: 3px;
    }
    100% {
      transform: scale(2.2);
      opacity: 0;
      stroke-width: 0.5px;
    }
  }

  .deck-wave-pulse {
    transform-origin: 256px 260px;
    animation: deck-soundwave-expand 2.4s cubic-bezier(0.12, 0.75, 0.35, 1) infinite;
  }

  .deck-wave-1 {
    animation-delay: 0s;
  }
  .deck-wave-2 {
    animation-delay: 0.8s;
  }
  .deck-wave-3 {
    animation-delay: 1.6s;
  }

  /* Compact wave for smaller icons */
  @keyframes deck-soundwave-compact {
    0% {
      transform: scale(0.7);
      opacity: 0.8;
      stroke-width: 24px;
    }
    100% {
      transform: scale(1.6);
      opacity: 0;
      stroke-width: 2px;
    }
  }

  .deck-wave-pulse-inline {
    transform-origin: 256px 260px;
    animation: deck-soundwave-compact 1.8s cubic-bezier(0.15, 0.8, 0.35, 1) infinite;
  }

  /* Vinyl Record Grooves Rotation (continuous smooth vinyl momentum) */
  @keyframes deck-spin-smooth {
    from {
      transform: rotate(0deg);
    }
    to {
      transform: rotate(360deg);
    }
  }

  .deck-vinyl-ring {
    transform-origin: 256px 260px;
    animation: deck-spin-smooth 6s linear infinite;
  }

  .deck-vinyl-ring-reverse {
    transform-origin: 256px 260px;
    animation: deck-spin-smooth 10s linear infinite reverse;
  }

  /* Orbiting Celestial Sound Beads */
  .deck-orbit-group {
    transform-origin: 256px 260px;
    animation: deck-spin-smooth 4.8s cubic-bezier(0.45, 0.05, 0.55, 0.95) infinite;
  }

  @keyframes bead-flicker {
    0%, 100% {
      opacity: 0.4;
      transform: scale(0.85);
    }
    50% {
      opacity: 1;
      transform: scale(1.2);
    }
  }

  .deck-bead-1 {
    animation: bead-flicker 1.6s ease-in-out infinite;
  }
  .deck-bead-2 {
    animation: bead-flicker 1.6s ease-in-out infinite 0.5s;
  }
  .deck-bead-3 {
    animation: bead-flicker 1.6s ease-in-out infinite 1s;
  }

  /* Ambient Breathing Glow */
  @keyframes ambient-pulse {
    0%, 100% {
      opacity: 0.3;
      transform: scale(0.85);
    }
    50% {
      opacity: 0.65;
      transform: scale(1.15);
    }
  }

  .deck-ambient-glow {
    animation: ambient-pulse 3.2s ease-in-out infinite;
  }

  /* Reduced Motion Accessibility Guard */
  @media (prefers-reduced-motion: reduce) {
    .deck-core-mark,
    .deck-core-mark-compact,
    .deck-wave-pulse,
    .deck-wave-pulse-inline,
    .deck-vinyl-ring,
    .deck-vinyl-ring-reverse,
    .deck-orbit-group,
    .deck-bead-1,
    .deck-bead-2,
    .deck-bead-3,
    .deck-ambient-glow {
      animation: none;
    }
    .deck-wave-pulse,
    .deck-wave-pulse-inline {
      display: none;
    }
  }
</style>
