import { MediaQuery } from 'svelte/reactivity';
import { cubicIn, cubicOut } from 'svelte/easing';

/** Reactive reduced-motion preference for Svelte transitions and WAAPI animations. */
export const reducedMotion = new MediaQuery('(prefers-reduced-motion: reduce)');

/** Unified duration scale (ms) matching CSS `--dur-*` tokens in layout.css. */
export const DURATION = {
	instant: 100,
	fast: 150,
	normal: 200,
	moderate: 260,
	slow: 400,
	ambient: 650
} as const;

/** Unified easing curves matching CSS `--ease-*` tokens in layout.css. */
export const EASE = {
	cozy: 'cubic-bezier(0.2, 0.8, 0.2, 1)',
	out: 'cubic-bezier(0.22, 1, 0.36, 1)',
	in: 'cubic-bezier(0.4, 0, 1, 1)',
	standard: 'cubic-bezier(0.4, 0, 0.2, 1)'
} as const;

/** Returns 0 when prefers-reduced-motion is active, otherwise `d`. */
export const ms = (d: number): number => (reducedMotion.current ? 0 : d);

export { cubicIn, cubicOut };
