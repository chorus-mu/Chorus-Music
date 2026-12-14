<script lang="ts">
	import type { SVGAttributes } from 'svelte/elements';
	import type { IconDefinition } from './definitions';

	interface Props extends SVGAttributes<SVGSVGElement> {
		icon: IconDefinition | any;
		altIcon?: IconDefinition | any;
		showAlt?: boolean;
		size?: number | string;
		color?: string;
		strokeWidth?: number;
		absoluteStrokeWidth?: boolean;
		class?: string;
		className?: string;
	}

	let {
		icon,
		altIcon,
		showAlt = false,
		size = 24,
		color = 'currentColor',
		strokeWidth,
		absoluteStrokeWidth = false,
		class: className = '',
		className: legacyClassName = '',
		...restProps
	}: Props = $props();

	const activeIcon = $derived(showAlt && altIcon ? altIcon : icon);
	const finalClassName = $derived(className || legacyClassName);

	const viewBox = $derived.by(() => {
		if (activeIcon && typeof activeIcon === 'object' && 'viewBox' in activeIcon && activeIcon.viewBox) {
			return activeIcon.viewBox;
		}
		return '0 0 24 24';
	});

	const elements = $derived.by(() => {
		if (!activeIcon) return [];
		if (Array.isArray(activeIcon)) return activeIcon;
		if (typeof activeIcon === 'object' && 'elements' in activeIcon && Array.isArray(activeIcon.elements)) {
			return activeIcon.elements;
		}
		return [];
	});
</script>

<svg
	xmlns="http://www.w3.org/2000/svg"
	width={size}
	height={size}
	{viewBox}
	fill="none"
	class={finalClassName}
	aria-hidden="true"
	{...restProps}
>
	{#each elements as [tag, attrs], idx (idx)}
		{#if tag === 'path'}
			<path
				d={attrs.d}
				fill={attrs.fill ?? (attrs.stroke ? 'none' : color)}
				stroke={attrs.stroke ? color : undefined}
				stroke-width={strokeWidth ?? attrs['stroke-width'] ?? attrs.strokeWidth}
				stroke-linecap={attrs['stroke-linecap'] ?? attrs.strokeLinecap}
				stroke-linejoin={attrs['stroke-linejoin'] ?? attrs.strokeLinejoin}
			/>
		{:else if tag === 'circle'}
			<circle
				cx={attrs.cx}
				cy={attrs.cy}
				r={attrs.r}
				fill={attrs.fill ?? (attrs.stroke ? 'none' : color)}
				stroke={attrs.stroke ? color : undefined}
				stroke-width={strokeWidth ?? attrs['stroke-width'] ?? attrs.strokeWidth}
			/>
		{:else if tag === 'rect'}
			<rect
				x={attrs.x}
				y={attrs.y}
				width={attrs.width}
				height={attrs.height}
				rx={attrs.rx}
				fill={attrs.fill ?? (attrs.stroke ? 'none' : color)}
				stroke={attrs.stroke ? color : undefined}
				stroke-width={strokeWidth ?? attrs['stroke-width'] ?? attrs.strokeWidth}
			/>
		{/if}
	{/each}
</svg>
