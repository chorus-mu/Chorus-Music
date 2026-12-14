<script module lang="ts">
	import {
		CHORUSDECK_STEM_RIGHT,
		CHORUSDECK_WAVE_OUTER,
		CHORUSDECK_WAVE_CUTOUT,
		CHORUSDECK_NOTE_FULL
	} from './chorusdeck_paths';

	export {
		CHORUSDECK_STEM_RIGHT,
		CHORUSDECK_WAVE_OUTER,
		CHORUSDECK_WAVE_CUTOUT,
		CHORUSDECK_NOTE_FULL,
		CHORUSDECK_NOTE_FULL as NOTE
	};
</script>

<script lang="ts">
	// Vector Deck Mark for ChorusDeck with acoustic double notes & wave dynamics
	let {
		class: className = '',
		squircle = false
	}: { class?: string; squircle?: boolean } = $props();
</script>

<svg
	viewBox="0 0 512 512"
	fill="none"
	xmlns="http://www.w3.org/2000/svg"
	aria-hidden="true"
	class={className}
>
	{#if squircle}
		<rect width="512" height="512" rx="128" fill="currentColor" class="text-background" />
	{/if}
	<g fill="currentColor">
		<!-- Right Note & Stem -->
		<path d={CHORUSDECK_STEM_RIGHT} />
		<!-- Dual Wave Ribbon & Left Note -->
		<path fill-rule="evenodd" clip-rule="evenodd" d="{CHORUSDECK_WAVE_OUTER} {CHORUSDECK_WAVE_CUTOUT}" />
	</g>
</svg>
