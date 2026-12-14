<script lang="ts">
	import { Tabs as TabsPrimitive } from "bits-ui";
	import { cn } from "$lib/utils.js";

	let {
		ref = $bindable(null),
		class: className,
		...restProps
	}: TabsPrimitive.TriggerProps = $props();
</script>

<TabsPrimitive.Trigger
	bind:ref
	data-slot="tabs-trigger"
	class={cn(
		"gap-1.5 rounded-full border border-transparent px-3.5 py-1 text-sm font-medium focus-visible:border-ring focus-visible:ring-ring/50 text-foreground/70 hover:text-foreground relative inline-flex items-center justify-center whitespace-nowrap transition-[background-color,color,box-shadow] duration-200 disabled:pointer-events-none disabled:opacity-50",
		"data-active:bg-primary data-active:text-primary-foreground data-active:shadow-xs",
		className
	)}
	{...restProps}
/>
