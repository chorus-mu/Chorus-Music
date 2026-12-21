<script lang="ts" module>
	import { tv, type VariantProps } from "tailwind-variants";

	export const tabsListVariants = tv({
		base: "relative rounded-4xl p-[3px] group-data-horizontal/tabs:h-9 group-data-vertical/tabs:rounded-2xl data-[variant=line]:rounded-none group/tabs-list text-muted-foreground inline-flex w-fit items-center justify-center group-data-[orientation=vertical]/tabs:h-fit group-data-[orientation=vertical]/tabs:flex-col",
		variants: {
			variant: {
				default: "cn-tabs-list-variant-default bg-muted",
				line: "cn-tabs-list-variant-line gap-1 bg-transparent",
			},
		},
		defaultVariants: {
			variant: "default",
		},
	});

	export type TabsListVariant = VariantProps<typeof tabsListVariants>["variant"];
</script>

<script lang="ts">
	import { Tabs as TabsPrimitive } from "bits-ui";
	import { cn } from "$lib/utils.js";

	let {
		ref = $bindable(null),
		variant = "default",
		class: className,
		children,
		...restProps
	}: TabsPrimitive.ListProps & {
		variant?: TabsListVariant;
	} = $props();

	let pillStyle = $state("opacity:0;");
	let pillReady = $state(false);

	function measureActive() {
		const list = ref;
		if (!list || variant !== "default") {
			pillStyle = "opacity:0;";
			return;
		}
		const active = list.querySelector<HTMLElement>(
			'[data-slot="tabs-trigger"][data-active], [data-slot="tabs-trigger"][data-state="active"]'
		);
		if (!active) {
			pillStyle = "opacity:0;";
			return;
		}
		const listRect = list.getBoundingClientRect();
		const activeRect = active.getBoundingClientRect();
		const x = activeRect.left - listRect.left;
		const y = activeRect.top - listRect.top;
		const w = activeRect.width;
		const h = activeRect.height;
		const radius = getComputedStyle(active).borderRadius || "9999px";
		const reduce =
			typeof window !== "undefined" &&
			window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
		const transition =
			!pillReady || reduce
				? "none"
				: "transform 280ms cubic-bezier(0.22, 1, 0.36, 1), width 280ms cubic-bezier(0.22, 1, 0.36, 1), height 280ms cubic-bezier(0.22, 1, 0.36, 1), opacity 160ms ease";
		pillStyle = `opacity:1;transform:translate3d(${x.toFixed(1)}px,${y.toFixed(1)}px,0);width:${w.toFixed(1)}px;height:${h.toFixed(1)}px;border-radius:${radius};transition:${transition};`;
		if (!pillReady) {
			requestAnimationFrame(() => {
				pillReady = true;
			});
		}
	}

	$effect(() => {
		const list = ref;
		variant;
		if (!list) return;
		measureActive();
		const mo = new MutationObserver(() => {
			measureActive();
		});
		mo.observe(list, {
			subtree: true,
			attributes: true,
			attributeFilter: ["data-state", "data-active", "aria-selected"],
			childList: true,
		});
		const ro = new ResizeObserver(() => {
			measureActive();
		});
		ro.observe(list);
		return () => {
			mo.disconnect();
			ro.disconnect();
		};
	});
</script>

<TabsPrimitive.List
	bind:ref
	data-slot="tabs-list"
	data-variant={variant}
	class={cn(tabsListVariants({ variant }), className)}
	{...restProps}
>
	{#if variant === "default"}
		<span
			aria-hidden="true"
			class="pointer-events-none absolute left-0 top-0 z-0 bg-primary shadow-xs"
			style={pillStyle}
		></span>
	{/if}
	{@render children?.()}
</TabsPrimitive.List>
