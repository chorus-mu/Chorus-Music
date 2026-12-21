<script lang="ts">
	import { appearance } from '$lib/theme.svelte';
	import { playback } from '$lib/player.svelte';

	let {
		value = 0,
		max = 100,
		disabled = false,
		compact = false,
		oninput,
		onchange,
		ariaLabel = 'Seek'
	}: {
		value: number;
		max: number;
		disabled?: boolean;
		compact?: boolean;
		oninput?: (v: number) => void;
		onchange?: (v: number) => void;
		ariaLabel?: string;
	} = $props();

	const style = $derived(appearance.sliderStyle);
	const pct = $derived(max > 0 ? Math.min(1, Math.max(0, value / max)) : 0);
	let trackEl = $state<HTMLElement | null>(null);
	let dragging = $state(false);
	let hovered = $state(false);
	let phase = $state(0);
	let trackWidth = $state(300);

	const wavelength = $derived(style === 'squiggly' ? 24 : 28);
	const waveStroke = $derived(style === 'squiggly' ? 3.5 : 3.2);
	const inactiveStroke = 3.2;

	const WAVEFORM_BARS = Array.from({ length: 38 }, (_, i) => {
		const raw = 0.35 + 0.35 * Math.abs(Math.sin(0.72 * i)) + 0.3 * Math.abs(Math.sin(1.45 * i + 1.1));
		return Math.min(1, Math.max(0.24, raw));
	});

	$effect(() => {
		if ((style !== 'wavy' && style !== 'squiggly') || playback.paused || dragging || pct <= 0) {
			return;
		}
		const wl = wavelength;
		let raf = 0;
		let last = performance.now();
		raf = requestAnimationFrame(function tick(now) {
			const dt = Math.min(0.1, (now - last) / 1000);
			last = now;
			phase = (phase + dt * 18) % wl;
			raf = requestAnimationFrame(tick);
		});
		return () => cancelAnimationFrame(raf);
	});

	function valueAtClientX(clientX: number): number {
		if (!trackEl || max <= 0) return value;
		const rect = trackEl.getBoundingClientRect();
		const ratio = Math.min(1, Math.max(0, (clientX - rect.left) / Math.max(1, rect.width)));
		return ratio * max;
	}

	function onPointerDown(e: PointerEvent) {
		if (disabled || e.button !== 0) return;
		e.preventDefault();
		trackEl?.setPointerCapture(e.pointerId);
		dragging = true;
		oninput?.(valueAtClientX(e.clientX));
	}

	function onPointerMove(e: PointerEvent) {
		if (!dragging) return;
		oninput?.(valueAtClientX(e.clientX));
	}

	function onPointerUp(e: PointerEvent) {
		if (!dragging) return;
		dragging = false;
		const finalVal = valueAtClientX(e.clientX);
		onchange?.(finalVal);
	}

	function onKeyDown(e: KeyboardEvent) {
		if (disabled || max <= 0) return;
		const step = Math.max(1, max * 0.02);
		if (e.key === 'ArrowRight' || e.key === 'ArrowUp') {
			e.preventDefault();
			onchange?.(Math.min(max, value + step));
		} else if (e.key === 'ArrowLeft' || e.key === 'ArrowDown') {
			e.preventDefault();
			onchange?.(Math.max(0, value - step));
		}
	}

	function wavyPath(width: number, progress: number, amp: number, ph: number, wl: number, pad: number): string {
		const usable = Math.max(0, width - pad * 2);
		const endX = pad + usable * progress;
		if (endX <= pad + 0.5) return '';
		const yAt = (x: number) => 12 + Math.sin(((x + ph) / wl) * Math.PI * 2) * amp;
		const pts: string[] = [`M ${pad.toFixed(1)} ${yAt(pad).toFixed(2)}`];
		const step = 1.5;
		for (let x = pad + step; x < endX; x += step) {
			pts.push(`L ${x.toFixed(1)} ${yAt(x).toFixed(2)}`);
		}
		pts.push(`L ${endX.toFixed(1)} ${yAt(endX).toFixed(2)}`);
		return pts.join(' ');
	}
</script>

<!-- svelte-ignore a11y_no_noninteractive_tabindex -->
<div
	bind:this={trackEl}
	role="slider"
	tabindex={disabled ? -1 : 0}
	aria-label={ariaLabel}
	aria-valuemin={0}
	aria-valuemax={max}
	aria-valuenow={Math.round(value)}
	aria-disabled={disabled}
	onpointerdown={onPointerDown}
	onpointermove={onPointerMove}
	onpointerup={onPointerUp}
	onpointercancel={() => (dragging = false)}
	onpointerenter={() => (hovered = true)}
	onpointerleave={() => (hovered = false)}
	onkeydown={onKeyDown}
	class="relative flex w-full touch-none select-none items-center {disabled
		? 'cursor-default opacity-50'
		: 'cursor-pointer'} {compact ? 'h-4' : 'h-7'}"
>
	{#if style === 'slim'}
		<div
			class="relative w-full overflow-hidden rounded-full bg-foreground/20 transition-[height] duration-150"
			style="height:{dragging || hovered ? '9px' : '5px'}"
		>
			<div class="h-full rounded-full bg-primary" style="width:{pct * 100}%"></div>
		</div>
	{:else if style === 'capsule'}
		<div
			class="relative w-full overflow-hidden rounded-full border border-transparent bg-foreground/15 transition-[height] duration-150"
			style="height:{dragging ? '16px' : '12px'}"
		>
			<div class="h-full rounded-full bg-primary" style="width:{pct * 100}%"></div>
		</div>
	{:else if style === 'minimal'}
		<div
			class="relative w-full rounded-full bg-foreground/20 transition-[height] duration-150"
			style="height:{dragging || hovered ? '5px' : '3px'}"
		>
			<div class="h-full rounded-full bg-primary" style="width:{pct * 100}%"></div>
			<div
				class="absolute top-1/2 size-3 -translate-x-1/2 -translate-y-1/2 rounded-full bg-primary shadow transition-transform duration-150"
				style="left:{pct * 100}%;transform:translate(-50%,-50%) scale({dragging || hovered ? 1 : 0})"
			></div>
		</div>
	{:else if style === 'dot_matrix'}
		<div class="relative flex w-full items-center justify-between px-1">
			{#each Array.from({ length: 24 }, (_, i) => i / 23) as pos, i (i)}
				<span
					class="size-[4.5px] rounded-full transition-colors duration-100 {pos <= pct
						? 'bg-primary'
						: 'bg-foreground/25'}"
				></span>
			{/each}
			<div
				class="pointer-events-none absolute top-1/2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-primary shadow transition-[width,height] duration-150"
				style="left:{pct * 100}%;width:{dragging ? '16px' : '12px'};height:{dragging ? '16px' : '12px'}"
			></div>
		</div>
	{:else if style === 'waveform'}
		<div class="relative flex h-6 w-full items-center justify-between gap-[2px]">
			{#each WAVEFORM_BARS as h, i (i)}
				{@const pos = i / (WAVEFORM_BARS.length - 1)}
				{@const near = dragging && Math.abs(pos - pct) <= 0.03}
				<span
					class="flex-1 rounded-full transition-all duration-100 {pos <= pct
						? 'bg-primary'
						: 'bg-foreground/25'}"
					style="height:{Math.min(100, h * (near ? 100 : 85))}%"
				></span>
			{/each}
		</div>
	{:else if style === 'wavy' || style === 'squiggly'}
		{@const amp = playback.paused || dragging || pct <= 0 ? 0 : style === 'squiggly' ? 4.0 : 3.0}
		{@const w = Math.max(24, trackWidth)}
		{@const pad = waveStroke / 2}
		{@const thumbX = pad + (w - pad * 2) * pct}
		{@const activeD = wavyPath(w, pct, amp, phase, wavelength, pad)}
		<div bind:clientWidth={trackWidth} class="relative flex w-full items-center">
			<svg viewBox="0 0 {w} 24" class="h-6 w-full overflow-visible">
				{#if thumbX < w - pad}
					<line
						x1={thumbX.toFixed(1)}
						y1="12"
						x2={(w - pad).toFixed(1)}
						y2="12"
						stroke="currentColor"
						stroke-opacity="0.22"
						stroke-width={inactiveStroke}
						stroke-linecap="round"
					/>
				{/if}
				{#if activeD}
					<path
						d={activeD}
						fill="none"
						stroke="var(--primary)"
						stroke-width={waveStroke}
						stroke-linecap="round"
						stroke-linejoin="round"
					/>
				{/if}
			</svg>
			<div
				class="pointer-events-none absolute top-1/2 size-3.5 -translate-x-1/2 -translate-y-1/2 rounded-full bg-primary shadow transition-transform duration-150 {hovered || dragging ? 'scale-110' : 'scale-100'}"
				style="left:{pct * 100}%"
			></div>
		</div>
	{:else}
		<!-- Default Material 3 Expressive Pill Track + Vertical Pill Thumb -->
		<div class="relative flex w-full items-center">
			<div
				class="relative w-full overflow-hidden rounded-full bg-foreground/20 transition-[height] duration-150"
				style="height:{dragging || hovered ? '8px' : '6px'}"
			>
				<div class="h-full rounded-full bg-primary" style="width:{pct * 100}%"></div>
			</div>
			<div
				class="pointer-events-none absolute top-1/2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-primary shadow-sm transition-[width,height] duration-150"
				style="left:{pct * 100}%;width:{dragging ? '6px' : '4px'};height:{dragging ? '18px' : hovered ? '16px' : '14px'}"
			></div>
		</div>
	{/if}
</div>
