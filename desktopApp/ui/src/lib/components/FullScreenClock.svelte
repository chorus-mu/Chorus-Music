<script lang="ts">
	import { onMount } from 'svelte';
	import { appearance } from '$lib/theme.svelte';
	import { currentLocale } from '$lib/i18n.svelte';
	import { tagOf } from '$lib/stats';

	let {
		height,
		calm = false,
		hasHeaderText = false,
		textWidth = 0
	}: {
		height: string;
		calm?: boolean;
		hasHeaderText?: boolean;
		textWidth?: number;
	} = $props();

	let now = $state(new Date());
	let ready = $state(false);

	onMount(() => {
		let timer: ReturnType<typeof setTimeout>;
		const tick = () => {
			now = new Date();
			timer = setTimeout(tick, 60_000 - (now.getSeconds() * 1000 + now.getMilliseconds()));
		};
		tick();
		return () => clearTimeout(timer);
	});

	$effect(() => {
		if (!hasHeaderText || textWidth > 0) {
			const id = requestAnimationFrame(() => {
				ready = true;
			});
			return () => cancelAnimationFrame(id);
		}
	});

	const hour12 = $derived(
		appearance.fullScreenClockFormat === 'auto' ? undefined : appearance.fullScreenClockFormat === '12'
	);
	// The UI's language, like every other date in the app. `[]` would be the webview's, which is
	// neither the OS clock format nor the language picked in Settings.
	const text = $derived(
		now.toLocaleTimeString(tagOf(currentLocale.id), { hour: 'numeric', minute: '2-digit', hour12 })
	);

	const positionClass = $derived.by(() => {
		if (appearance.fullScreenClockSide === 'right') {
			return !calm && !appearance.useOsFullscreen ? 'right-28' : 'right-6';
		}
		return '';
	});

	const sideStyle = $derived.by(() => {
		if (appearance.fullScreenClockSide === 'left') {
			const offset = !calm && hasHeaderText && textWidth > 0 ? textWidth + 24 : 0;
			return `left: calc(var(--pad) + ${offset}px);`;
		}
		return '';
	});
</script>

<div
	class="pointer-events-none absolute top-0 z-20 flex items-center [--pad:2rem] xl:[--pad:3.5rem] {positionClass} {ready
		? 'transition-[left,right] duration-500 ease-in-out'
		: 'transition-none'}"
	style="height:{height}; {sideStyle}"
>
	<span
		class="border border-sidebar-border bg-sidebar/85 px-3.5 py-1 text-xs font-semibold tracking-wider tabular-nums text-foreground/85 shadow-xs"
		style="border-radius: calc(var(--radius) * 1.5);"
	>
		{text}
	</span>
</div>
