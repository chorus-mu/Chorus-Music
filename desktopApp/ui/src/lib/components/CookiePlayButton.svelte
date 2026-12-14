<script lang="ts">
	import { reducedMotion } from '$lib/motion';

	let {
		playing = false,
		onclick,
		size = 'md',
		class: className = '',
		label = '',
		disabled = false
	}: {
		playing: boolean;
		onclick?: (e: MouseEvent) => void;
		size?: 'sm' | 'md' | 'lg' | 'hero';
		class?: string;
		label?: string;
		disabled?: boolean;
	} = $props();

	// Smooth reactive morphing for cookie indent: 0 (perfect circle) <-> 0.095 (9-lobed wavy cookie)
	let indent = $state(0);
	let initialized = false;

	$effect(() => {
		const target = playing ? 0.095 : 0;
		if (!initialized) {
			indent = target;
			initialized = true;
			return;
		}
		const start = indent;
		if (Math.abs(start - target) < 0.0001) return;
		if (reducedMotion.current) {
			indent = target;
			return;
		}

		let rafId: number;
		const startTime = performance.now();
		const duration = 320; // 320ms smooth fluid transition matching Chorus-Music

		function step(now: number) {
			const elapsed = now - startTime;
			const progress = Math.min(elapsed / duration, 1);
			// Smooth ease-out cubic: 1 - (1 - progress)^3
			const ease = 1 - Math.pow(1 - progress, 3);
			indent = start + (target - start) * ease;
			if (progress < 1) {
				rafId = requestAnimationFrame(step);
			}
		}

		rafId = requestAnimationFrame(step);
		return () => cancelAnimationFrame(rafId);
	});

	// Exact WavyShape formula from Chorus-Music Player.kt line 259 & MiniPlayer.kt line 152
	// sides = 9, indent = 0..0.095
	function computeWavyPath(ind: number, radius = 46.5, sides = 9, steps = 120): string {
		const cx = 50;
		const cy = 50;
		let d = '';
		for (let i = 0; i <= steps; i++) {
			// -Math.PI / 2 ensures a lobe peak starts at 12 o'clock, with bottom valley at 6 o'clock
			const angle = (i * Math.PI * 2) / steps - Math.PI / 2;
			const r = radius * (1 - ind + ind * Math.cos(sides * angle));
			const x = cx + r * Math.cos(angle);
			const y = cy + r * Math.sin(angle);
			d += (i === 0 ? 'M ' : ' L ') + x.toFixed(2) + ' ' + y.toFixed(2);
		}
		return d + ' Z';
	}

	const currentPath = $derived(computeWavyPath(indent));

	const sizeClasses = {
		sm: 'size-8',
		md: 'size-11',
		lg: 'size-14',
		hero: 'size-20'
	};
</script>

<button
	type="button"
	data-play-button
	{onclick}
	{disabled}
	aria-label={label || (playing ? 'Pause' : 'Play')}
	class="group relative inline-flex shrink-0 cursor-pointer items-center justify-center p-0 select-none focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 {sizeClasses[size] || sizeClasses.md} {className}"
	style="background: transparent !important; border: none; box-shadow: none;"
>
	<!-- Kinetic Rotating Cookie Background Layer -->
	<div
		class="absolute inset-0 size-full pointer-events-none {playing ? 'cookie-rotating' : 'cookie-paused'}"
		style="transform-origin: center center;"
	>
		<svg
			viewBox="0 0 100 100"
			class="size-full overflow-visible drop-shadow-sm"
			aria-hidden="true"
		>
			<path
				d={currentPath}
				class="fill-primary"
			/>
		</svg>
	</div>

	<!-- Fixed Centered Play/Pause Icon Layer (Upright, never rotates, geometrically & optically centered) -->
	<div class="pointer-events-none absolute inset-0 flex items-center justify-center">
		<div class="relative grid size-[48%] place-items-center transition-transform duration-150 group-hover:scale-105">
			<!-- Chorus-Music authentic outlined pause pills (pause.xml) centered at (480, 480) -->
			<svg
				viewBox="0 0 960 960"
				class="col-start-1 row-start-1 size-full overflow-visible fill-primary-foreground transition-all duration-250 ease-out {playing
					? 'scale-100 rotate-0 opacity-100'
					: 'scale-50 -rotate-45 opacity-0'}"
				aria-hidden="true"
			>
				<path
					d="M520,760v-560h240v560L520,760ZM200,760v-560h240v560L200,760ZM600,680h80v-400h-80v400ZM280,680h80v-400h-80v400ZM280,280v400,-400ZM600,280v400,-400Z"
				/>
			</svg>
			<!-- Chorus-Music authentic outlined play triangle (play.xml) optically centered at (480, 480) -->
			<svg
				viewBox="0 0 960 960"
				class="col-start-1 row-start-1 size-full overflow-visible fill-primary-foreground transition-all duration-250 ease-out {!playing
					? 'scale-100 rotate-0 opacity-100'
					: 'scale-50 rotate-45 opacity-0'}"
				aria-hidden="true"
			>
				<path
					d="M320,760v-560l440,280 -440,280ZM400,480ZM400,614 L610,480 400,346v268Z"
				/>
			</svg>
		</div>
	</div>
</button>

<style>
	@keyframes cookie-spin {
		from {
			transform: rotate(0deg);
		}
		to {
			transform: rotate(360deg);
		}
	}

	.cookie-rotating {
		animation: cookie-spin 8s linear infinite;
	}

	.cookie-paused {
		animation: cookie-spin 8s linear infinite;
		animation-play-state: paused;
	}

	@media (prefers-reduced-motion: reduce) {
		.cookie-rotating,
		.cookie-paused {
			animation: none;
		}
	}
</style>
