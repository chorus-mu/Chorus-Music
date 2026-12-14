<script lang="ts">
  import { Switch as SwitchPrimitive } from "bits-ui";
  import { cn, type WithoutChildrenOrChild } from "$lib/utils.js";

  let {
    ref = $bindable(null),
    class: className,
    checked = $bindable(false),
    size = "default",
    onCheckedChange,
    disabled,
    ...restProps
  }: WithoutChildrenOrChild<SwitchPrimitive.RootProps> & {
    size?: "sm" | "default";
  } = $props();

  let suppressClick = false;
</script>

<!-- svelte-ignore a11y_no_static_element_interactions -->
<span
  class="contents"
  onpointerdown={(e) => {
    if (e.button === 0 && !disabled) {
      suppressClick = true;
      const next = !checked;
      checked = next;
      requestAnimationFrame(() => onCheckedChange?.(next));
      onCheckedChange?.(next);
    }
  }}
  onclickcapture={(e) => {
    if (suppressClick) {
      suppressClick = false;
      e.preventDefault();
      e.stopPropagation();
    }
  }}
>
  <SwitchPrimitive.Root
    bind:ref
    bind:checked
    {disabled}
    {onCheckedChange}
    data-slot="switch"
    data-size={size}
    class={cn(
      "data-checked:bg-primary data-unchecked:bg-input focus-visible:border-ring focus-visible:ring-ring/50 aria-invalid:ring-destructive/20 dark:aria-invalid:ring-destructive/40 aria-invalid:border-destructive dark:aria-invalid:border-destructive/50 dark:data-unchecked:bg-input/80 shrink-0 rounded-full p-0.5 focus-visible:ring-[3px] aria-invalid:ring-[3px] data-[size=default]:h-5 data-[size=default]:w-9 data-[size=sm]:h-4 data-[size=sm]:w-7 peer group/switch relative inline-flex items-center transition-[background-color,box-shadow] duration-100 ease-out outline-none after:absolute after:-inset-x-3 after:-inset-y-2 data-disabled:cursor-not-allowed data-disabled:opacity-50",
      className,
    )}
    {...restProps}
  >
    <SwitchPrimitive.Thumb
      data-slot="switch-thumb"
      style="border-radius: max(0px, calc(var(--radius) * 2.67 - 2px)); will-change: transform;"
      class="bg-background dark:data-unchecked:bg-foreground dark:data-checked:bg-primary-foreground shadow-xs group-data-[size=default]/switch:size-4 group-data-[size=sm]/switch:size-3 group-data-[size=default]/switch:data-checked:translate-x-4 group-data-[size=sm]/switch:data-checked:translate-x-3 group-data-[size=default]/switch:data-unchecked:translate-x-0 group-data-[size=sm]/switch:data-unchecked:translate-x-0 pointer-events-none block ring-0 transition-transform duration-100 ease-out rtl:data-checked:-translate-x-4"
    />
  </SwitchPrimitive.Root>
</span>
