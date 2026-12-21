<script lang="ts">
	import { FALLBACK_BACKDROP_COLOR, loadArtworkMeshUrl } from '$lib/artworkMesh';
	import { artworkPalette, type CoverPalette } from '$lib/artcolor';
	import { appearance } from '$lib/theme.svelte';
	import { reducedMotion } from '$lib/motion';

	let {
		coverUrl,
		motion = false,
		overlayOpen = false
	}: {
		coverUrl?: string;
		motion?: boolean;
		overlayOpen?: boolean;
	} = $props();

	// Two persistent GPU-composited mesh layers so track changes crossfade via CSS opacity
	// without per-frame CPU canvas resampling or snap/jitter on automatic advances.
	let layerA = $state<string | null>(null);
	let layerB = $state<string | null>(null);
	let activeSlot = $state<'a' | 'b'>('a');
	let lastMeshUrl = '';

	const shouldSnap = $derived(reducedMotion.current || appearance.reduceBackdropMotion);
	const fadeMs = $derived(shouldSnap ? 0 : Math.max(0, appearance.backdropCrossfadeMs || 650));
	const shouldAnimate = $derived(
		appearance.backdropStyle === 'mesh' && motion && !shouldSnap
	);

	$effect(() => {
		const url = coverUrl;
		const vibrance = appearance.meshIntensity;
		if (appearance.backdropStyle !== 'mesh') return;
		if (!url) {
			layerA = null;
			layerB = null;
			lastMeshUrl = '';
			return;
		}
		let cancelled = false;
		loadArtworkMeshUrl(url, vibrance).then((dataUrl) => {
			if (cancelled || !dataUrl || dataUrl === lastMeshUrl) return;
			lastMeshUrl = dataUrl;
			if (!layerA && !layerB) {
				layerA = dataUrl;
				activeSlot = 'a';
			} else if (activeSlot === 'a') {
				layerB = dataUrl;
				activeSlot = 'b';
			} else {
				layerA = dataUrl;
				activeSlot = 'a';
			}
		});
		return () => {
			cancelled = true;
		};
	});

	// Legacy palette blobs
	let palette = $state<CoverPalette | null>(null);
	$effect(() => {
		const url = coverUrl;
		if (appearance.backdropStyle !== 'legacy' || !url) {
			palette = null;
			return;
		}
		let cancelled = false;
		artworkPalette(url).then((p) => {
			if (!cancelled) palette = p;
		});
		return () => {
			cancelled = true;
		};
	});
	const legacyColors = $derived([
		palette?.primary ?? '#3A1C71',
		palette?.secondary ?? '#D76D77',
		palette?.primary ?? '#2B5876',
		palette?.secondary ?? '#FFAF7B'
	]);

	const showBlurOverlay = $derived(
		appearance.backdropStyle === 'simple' ||
			(overlayOpen && appearance.lyricsQueueBlur && appearance.backdropStyle !== 'legacy')
	);
</script>

{#if appearance.artworkBackground}
	<div
		class="pointer-events-none absolute inset-0 overflow-hidden"
		style="background:{FALLBACK_BACKDROP_COLOR};"
	>
		{#if appearance.backdropStyle === 'mesh'}
			<div
				class="absolute -inset-[4%] will-change-transform {shouldAnimate ? 'mesh-drift' : 'scale-[1.03]'}"
			>
				{#if layerA}
					<img
						src={layerA}
						alt=""
						aria-hidden="true"
						class="absolute inset-0 h-full w-full object-cover will-change-[opacity]"
						style="opacity:{activeSlot === 'a' ? 1 : 0};transition:opacity {fadeMs}ms cubic-bezier(0.4, 0, 0.2, 1);image-rendering:auto;"
					/>
				{/if}
				{#if layerB}
					<img
						src={layerB}
						alt=""
						aria-hidden="true"
						class="absolute inset-0 h-full w-full object-cover will-change-[opacity]"
						style="opacity:{activeSlot === 'b' ? 1 : 0};transition:opacity {fadeMs}ms cubic-bezier(0.4, 0, 0.2, 1);image-rendering:auto;"
					/>
				{/if}
			</div>
			<div
				class="absolute inset-0"
				style="background: linear-gradient(180deg, rgba(0,0,0,0.40) 0%, rgba(0,0,0,0.54) 55%, rgba(0,0,0,0.70) 100%);"
			></div>
		{:else if appearance.backdropStyle === 'legacy'}
			<div class="absolute inset-0 scale-125 blur-[64px]">
				<div
					class="absolute left-[8%] top-[10%] size-[62%] rounded-full opacity-75 transition-colors"
					style="background:radial-gradient(circle, {legacyColors[0]} 0%, transparent 72%);transition-duration:{fadeMs}ms"
				></div>
				<div
					class="absolute right-[5%] top-[8%] size-[62%] rounded-full opacity-75 transition-colors"
					style="background:radial-gradient(circle, {legacyColors[1]} 0%, transparent 72%);transition-duration:{fadeMs}ms"
				></div>
				<div
					class="absolute bottom-[8%] right-[10%] size-[62%] rounded-full opacity-70 transition-colors"
					style="background:radial-gradient(circle, {legacyColors[2]} 0%, transparent 72%);transition-duration:{fadeMs}ms"
				></div>
				<div
					class="absolute bottom-[10%] left-[8%] size-[62%] rounded-full opacity-60 transition-colors"
					style="background:radial-gradient(circle, {legacyColors[3]} 0%, transparent 72%);transition-duration:{fadeMs}ms"
				></div>
			</div>
			<div
				class="absolute inset-0"
				style="background: linear-gradient(180deg, rgba(0,0,0,0.10) 0%, rgba(0,0,0,0.38) 100%);"
			></div>
		{/if}

		<!-- Kept mounted so toggling Lyrics/Queue in FullScreen only fades opacity (no blur-3xl mount stall). -->
		{#if appearance.backdropStyle !== 'legacy' && coverUrl}
			<div
				class="absolute inset-0 will-change-[opacity]"
				style="opacity:{showBlurOverlay ? 1 : 0};transition:opacity {shouldSnap ? 0 : 220}ms cubic-bezier(0.22, 1, 0.36, 1);"
			>
				<img
					src={coverUrl}
					alt=""
					aria-hidden="true"
					class="absolute inset-0 h-full w-full scale-110 object-cover blur-3xl"
				/>
				<div
					class="absolute inset-0"
					style="background: linear-gradient(180deg, rgba(0,0,0,0.34) 0%, rgba(0,0,0,0.48) 55%, rgba(0,0,0,0.64) 100%);"
				></div>
			</div>
		{/if}
	</div>
{/if}

<style>
	@keyframes mesh-drift {
		0% {
			transform: translate3d(0%, 0%, 0) scale(1.08);
		}
		33% {
			transform: translate3d(2.5%, 1.8%, 0) scale(1.1);
		}
		66% {
			transform: translate3d(-2.2%, 1.4%, 0) scale(1.09);
		}
		100% {
			transform: translate3d(0%, 0%, 0) scale(1.08);
		}
	}

	.mesh-drift {
		animation: mesh-drift 18s ease-in-out infinite;
	}
</style>
