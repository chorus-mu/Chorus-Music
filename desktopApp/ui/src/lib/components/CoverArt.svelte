<script lang="ts">
	/**
	 * Android `PlayerCoverStyle` (`card` | `immersive` | `vinyl` | `vinyl_sleeve` | `clover`)
	 * + `VinylTonearm` (for `vinyl`).
	 */
	import LogoMark from '$lib/components/LogoMark.svelte';
	import { appearance } from '$lib/theme.svelte';
	import { playback } from '$lib/player.svelte';

	let {
		src,
		alt = '',
		class: className = '',
		imgClass = '',
		paused = playback.paused
	}: {
		src?: string | null;
		alt?: string;
		class?: string;
		imgClass?: string;
		paused?: boolean;
	} = $props();

	const style = $derived(appearance.coverArtStyle);
	const spinning = $derived(
		style === 'vinyl' || style === 'vinyl_sleeve' || style === 'clover'
	);
	const spinState = $derived(paused ? 'paused' : 'running');
</script>

{#if style === 'vinyl'}
	<!-- Circular Vinyl Picture-Disc + optional Ceramic Tonearm -->
	<div class="relative aspect-square w-full select-none {className}">
		<div
			class="relative h-full w-full overflow-hidden rounded-full shadow-2xl ring-1 ring-white/15"
			style="animation: cover-spin 20s linear infinite; animation-play-state: {spinState};"
		>
			{#if src}
				<img {src} {alt} class="h-full w-full object-cover {imgClass}" />
			{:else}
				<div class="flex h-full w-full items-center justify-center bg-muted text-muted-foreground/30">
					<LogoMark class="h-2/5 w-2/5" />
				</div>
			{/if}
			<!-- Translucent picture-disc radial ring & grooves -->
			<div
				class="pointer-events-none absolute inset-0 rounded-full"
				style="background: radial-gradient(circle, transparent 0%, transparent 33.5%, rgba(10,8,10,0.72) 34%, rgba(10,8,10,0.68) 65%, rgba(10,8,10,0.80) 100%);"
			></div>
			<svg viewBox="0 0 200 200" class="pointer-events-none absolute inset-0 h-full w-full">
				<circle cx="100" cy="100" r="34" fill="none" stroke="rgba(255,255,255,0.16)" stroke-width="1" />
				{#each Array.from({ length: 14 }, (_, i) => 39 + i * 4.1) as r (r)}
					<circle cx="100" cy="100" r={r} fill="none" stroke="rgba(255,255,255,0.08)" stroke-width="0.65" />
				{/each}
				<circle cx="100" cy="100" r="5.5" fill="#060608" stroke="rgba(255,255,255,0.16)" stroke-width="0.8" />
			</svg>
		</div>
		<!-- Stationary conical sheen -->
		<div
			class="pointer-events-none absolute inset-0 rounded-full"
			style="background: conic-gradient(from -35deg, transparent 0deg, rgba(255,255,255,0.11) 35deg, transparent 80deg, transparent 180deg, rgba(255,255,255,0.12) 215deg, transparent 260deg); mask-image: radial-gradient(circle, transparent 33.5%, black 34%); -webkit-mask-image: radial-gradient(circle, transparent 33.5%, black 34%);"
		></div>
		{#if appearance.vinylTonearm}
			<!-- Ceramic Tonearm + Pearl Pivot Knob (0deg parked <-> +34deg playing) -->
			<svg
				viewBox="0 0 200 200"
				class="pointer-events-none absolute inset-0 h-full w-full overflow-visible"
			>
				<g
					style="transform-origin: 176px 24px; transform: rotate({paused ? 0 : 34}deg); transition: transform 750ms cubic-bezier(0.22, 1, 0.36, 1);"
				>
					<line
						x1="176"
						y1="24"
						x2="176"
						y2="136"
						stroke="rgba(0,0,0,0.28)"
						stroke-width="3.5"
						stroke-linecap="round"
						transform="translate(-1, 2)"
					/>
					<line
						x1="176"
						y1="24"
						x2="176"
						y2="136"
						stroke="#F4ECE4"
						stroke-width="2.6"
						stroke-linecap="round"
					/>
					<rect x="170.5" y="132" width="11" height="16" rx="4" fill="var(--primary)" />
				</g>
				<circle cx="176" cy="24" r="9.5" fill="#F9F0E1" stroke="#B89F88" stroke-width="1.5" />
				<circle cx="174.5" cy="22.5" r="3" fill="#FFFFFF" opacity="0.8" />
			</svg>
		{/if}
	</div>
{:else if style === 'vinyl_sleeve'}
	<!-- Album Sleeve + Peeking Vinyl Disc -->
	<div class="relative flex aspect-square w-full items-center justify-center select-none {className}">
		<!-- Peeking Vinyl Disc -->
		<div
			class="absolute aspect-square w-[68.6%] rounded-full shadow-xl transition-transform duration-500 ease-[cubic-bezier(0.22,1,0.36,1)]"
			style="transform: translateX({paused ? '14%' : '23%'});"
		>
			<div
				class="h-full w-full rounded-full border border-transparent"
				style="background: radial-gradient(circle, #27272E 0%, #101014 35%, #070709 70%, #1A1A20 100%); animation: cover-spin 20s linear infinite; animation-play-state: {spinState};"
			>
				<svg viewBox="0 0 200 200" class="h-full w-full">
					{#each Array.from({ length: 16 }, (_, i) => 36 + i * 3.8) as r (r)}
						<circle cx="100" cy="100" r={r} fill="none" stroke="rgba(255,255,255,0.09)" stroke-width="0.6" />
					{/each}
					<circle cx="100" cy="100" r="24" fill="var(--primary)" opacity="0.85" />
					<circle cx="100" cy="100" r="5" fill="#070709" />
				</svg>
			</div>
		</div>
		<!-- Front Album Sleeve -->
		<div
			class="relative z-10 aspect-square w-[78%] overflow-hidden rounded-xl shadow-2xl ring-1 ring-white/20 transition-transform duration-500 ease-[cubic-bezier(0.22,1,0.36,1)]"
			style="transform: translateX({paused ? '-5%' : '-9%'});"
		>
			{#if src}
				<img {src} {alt} class="h-full w-full object-cover {imgClass}" />
			{:else}
				<div class="flex h-full w-full items-center justify-center bg-muted text-muted-foreground/30">
					<LogoMark class="h-2/5 w-2/5" />
				</div>
			{/if}
		</div>
	</div>
{:else if style === 'clover'}
	<!-- Rotating 8-Leaf Clover Mask with Counter-Rotating Upright Artwork -->
	<div class="relative aspect-square w-full select-none {className}">
		<svg class="absolute h-0 w-0" aria-hidden="true">
			<defs>
				<clipPath id="chorus-clover-mask" clipPathUnits="objectBoundingBox">
					<path
						d="M0.5,0.03 C0.58,0.03 0.62,0.11 0.68,0.14 C0.74,0.11 0.83,0.11 0.87,0.17 C0.92,0.22 0.90,0.31 0.87,0.37 C0.90,0.43 0.97,0.47 0.97,0.55 C0.97,0.62 0.90,0.66 0.87,0.72 C0.90,0.78 0.92,0.87 0.86,0.91 C0.81,0.96 0.72,0.94 0.66,0.91 C0.60,0.94 0.56,0.99 0.49,0.99 C0.42,0.99 0.38,0.94 0.32,0.91 C0.26,0.94 0.17,0.96 0.12,0.90 C0.07,0.85 0.09,0.76 0.12,0.70 C0.09,0.64 0.02,0.60 0.02,0.52 C0.02,0.45 0.09,0.41 0.12,0.35 C0.09,0.29 0.07,0.20 0.13,0.16 C0.18,0.11 0.27,0.13 0.33,0.16 C0.39,0.13 0.43,0.03 0.5,0.03 Z"
					/>
				</clipPath>
			</defs>
		</svg>
		<div
			class="h-full w-full overflow-hidden shadow-2xl"
			style="clip-path: url(#chorus-clover-mask); animation: cover-spin 20s linear infinite; animation-play-state: {spinState};"
		>
			<div
				class="h-full w-full"
				style="animation: cover-spin-reverse 20s linear infinite; animation-play-state: {spinState};"
			>
				{#if src}
					<img {src} {alt} class="h-full w-full scale-110 object-cover {imgClass}" />
				{:else}
					<div class="flex h-full w-full items-center justify-center bg-muted text-muted-foreground/30">
						<LogoMark class="h-2/5 w-2/5" />
					</div>
				{/if}
			</div>
		</div>
	</div>
{:else if style === 'immersive'}
	<!-- Immersive / Full-Bleed edge-softened artwork -->
	<div
		class="relative aspect-square w-full overflow-hidden rounded-lg shadow-2xl {className}"
		style="mask-image: linear-gradient(to bottom, black 62%, rgba(0,0,0,0.45) 100%); -webkit-mask-image: linear-gradient(to bottom, black 62%, rgba(0,0,0,0.45) 100%);"
	>
		{#if src}
			<img {src} {alt} class="h-full w-full object-cover {imgClass}" />
		{:else}
			<div class="flex h-full w-full items-center justify-center bg-muted text-muted-foreground/30">
				<LogoMark class="h-2/5 w-2/5" />
			</div>
		{/if}
	</div>
{:else}
	<!-- Classic Rounded Card -->
	<div class="relative aspect-square w-full overflow-hidden rounded-2xl shadow-2xl ring-1 ring-white/10 {className}">
		{#if src}
			<img {src} {alt} class="h-full w-full object-cover {imgClass}" />
		{:else}
			<div class="flex h-full w-full items-center justify-center bg-muted text-muted-foreground/30">
				<LogoMark class="h-2/5 w-2/5" />
			</div>
		{/if}
	</div>
{/if}

<style>
	@keyframes cover-spin {
		from { transform: rotate(0deg); }
		to { transform: rotate(360deg); }
	}
	@keyframes cover-spin-reverse {
		from { transform: rotate(0deg); }
		to { transform: rotate(-360deg); }
	}
</style>
