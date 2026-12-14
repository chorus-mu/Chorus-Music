<script lang="ts">
	import { onMount } from 'svelte';
	import { fade } from 'svelte/transition';

	let visible = $state(false);
	let text = $state('');
	let x = $state(0);
	let y = $state(0);
	let placement = $state<'top' | 'bottom'>('top');
	let tooltipEl = $state<HTMLElement | null>(null);

	let currentTarget: HTMLElement | null = null;
	let timer: number | undefined = undefined;

	function clearTimer() {
		if (timer !== undefined) {
			window.clearTimeout(timer);
			timer = undefined;
		}
	}

	function hide() {
		clearTimer();
		visible = false;
		currentTarget = null;
	}

	function stripTitle(el: Element) {
		if (el.hasAttribute('title')) {
			const val = el.getAttribute('title');
			if (val) {
				el.setAttribute('data-cozy-title', val);
				if (!el.hasAttribute('aria-label')) {
					el.setAttribute('aria-label', val);
				}
			}
			el.removeAttribute('title');
		}
	}

	function scanAllTitles(root: ParentNode = document) {
		try {
			root.querySelectorAll?.('[title]').forEach(stripTitle);
		} catch {}
	}

	function positionTooltip(anchor: HTMLElement) {
		const rect = anchor.getBoundingClientRect();
		const pad = 6;
		const centerX = rect.left + rect.width / 2;
		const spaceAbove = rect.top;
		const spaceBelow = window.innerHeight - rect.bottom;

		// Account for custom titlebar (40px) + comfortable tooltip clearance: elements in top 78px
		// place tooltip below so they never collide with or obscure titlebar icons.
		if (spaceAbove < 78 && spaceBelow > 38) {
			placement = 'bottom';
			y = rect.bottom + pad;
		} else {
			placement = 'top';
			y = rect.top - pad;
		}

		x = Math.max(50, Math.min(window.innerWidth - 50, centerX));
	}

	function onPointerMove(e: PointerEvent) {
		const raw = e.target as Element | null;
		const target = raw?.closest<HTMLElement>('[data-cozy-title], [title], [data-tooltip]');

		if (!target) {
			if (currentTarget) hide();
			return;
		}

		if (target === currentTarget) return;

		if (visible) hide();
		stripTitle(target);
		const tooltipText =
			target.getAttribute('data-cozy-title') || target.getAttribute('data-tooltip') || '';

		if (!tooltipText.trim()) {
			hide();
			return;
		}

		currentTarget = target;
		clearTimer();

		timer = window.setTimeout(() => {
			if (!currentTarget || !document.contains(currentTarget)) return;
			text = tooltipText;
			positionTooltip(currentTarget);
			visible = true;
		}, 100);
	}

	onMount(() => {
		// Strip all title attributes immediately across the whole document
		scanAllTitles();

		// Observe any newly added elements or attribute changes so native OS tooltips never appear
		const observer = new MutationObserver((mutations) => {
			for (const m of mutations) {
				if (m.type === 'attributes' && m.attributeName === 'title') {
					stripTitle(m.target as Element);
				} else if (m.type === 'childList') {
					m.addedNodes.forEach((node) => {
						if (node instanceof Element) {
							stripTitle(node);
							scanAllTitles(node);
						}
					});
				}
			}
		});

		observer.observe(document.documentElement, {
			subtree: true,
			childList: true,
			attributes: true,
			attributeFilter: ['title']
		});

		window.addEventListener('pointermove', onPointerMove, { capture: true, passive: true });
		window.addEventListener('pointerdown', hide, { passive: true });
		window.addEventListener('scroll', hide, { capture: true, passive: true });
		window.addEventListener('blur', hide, { passive: true });

		const onKeyDown = (e: KeyboardEvent) => {
			if (e.key === 'Escape') hide();
		};
		window.addEventListener('keydown', onKeyDown, { passive: true });

		return () => {
			observer.disconnect();
			window.removeEventListener('pointermove', onPointerMove, { capture: true });
			window.removeEventListener('pointerdown', hide);
			window.removeEventListener('scroll', hide, { capture: true });
			window.removeEventListener('blur', hide);
			window.removeEventListener('keydown', onKeyDown);
		};
	});
</script>

{#if visible && text}
	<div
		bind:this={tooltipEl}
		data-cozy-tooltip
		role="tooltip"
		transition:fade={{ duration: 100 }}
		class="pointer-events-none fixed z-[99999] max-w-xs whitespace-normal px-2.5 py-1 text-center text-[12px] font-medium leading-tight tracking-tight shadow-xl"
		style="left: {x}px; {placement === 'bottom'
			? `top: ${y}px;`
			: `bottom: ${window.innerHeight - y}px;`}; transform: translateX(-50%);"
	>
		{text}
	</div>
{/if}
