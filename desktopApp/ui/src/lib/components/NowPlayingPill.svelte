<script lang="ts">
	// "Now playing ↑/↓": the way back to the playing row once a list has scrolled it off screen.
	// The queue and the playlist page both float it over their scroller. Place it after the
	// scroller in the DOM, inside a positioned box: a transition painted before a scroller can
	// blank its scrollbar on WebKitGTK (docs/UI-PERFORMANCE.md). Opacity only.
	import { fade } from 'svelte/transition';
	import { MediaQuery } from 'svelte/reactivity';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import { ArrowDown01Icon, ArrowUp01Icon } from '@hugeicons/core-free-icons';
	import { t } from '$lib/i18n.svelte';

	let { above, onclick }: { above: boolean; onclick: () => void } = $props();

	const reducedMotion = new MediaQuery('(prefers-reduced-motion: reduce)');
</script>

<!-- Centred by a flex row, not -translate-x-1/2: a half-pixel offset blurs the text on WebKitGTK (#75). -->
<div
	class="pointer-events-none absolute inset-x-0 bottom-3 z-10 flex justify-center"
	transition:fade={{ duration: reducedMotion.current ? 0 : 150 }}
>
	<button
		class="pointer-events-auto flex cursor-pointer items-center gap-2 rounded-full border border-transparent bg-card/90 px-3.5 py-1.5 text-xs font-semibold text-foreground shadow-2xl backdrop-blur-md transition-all duration-180 hover:scale-[1.04] active:scale-[0.96] hover:border-transparent hover:bg-card"
		{onclick}
	>
		<!-- altIcon/showAlt: `icon` is frozen at mount. -->
		<HugeiconsIcon icon={ArrowDown01Icon} altIcon={ArrowUp01Icon} showAlt={above} class="size-3.5" />
		{t('player.now_playing')}
	</button>
</div>
