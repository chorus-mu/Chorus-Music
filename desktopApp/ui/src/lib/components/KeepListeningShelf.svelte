<script lang="ts">
  import { onMount } from "svelte";
  import Shelf from "./Shelf.svelte";
  import MediaCard from "./MediaCard.svelte";
  import SectionHeading from "./SectionHeading.svelte";
  import { t } from "$lib/i18n.svelte";
  import { personal } from "$lib/player.svelte";
  import { homeFeed, loadLocalHomeFeed } from "$lib/homeFeed.svelte";
  import { HistoryIcon } from "@hugeicons/core-free-icons";

  const items = $derived(homeFeed.keepListening);

  onMount(() => {
    void loadLocalHomeFeed();
  });
</script>

{#if items.length > 0}
  {#if items.length > 6}
    <section class="flex flex-col gap-3">
      <SectionHeading title={t("home.keep_listening")} icon={HistoryIcon} />
      <div class="rail grid grid-flow-col grid-rows-2 auto-cols-[152px] gap-2 overflow-x-auto pb-2">
        {#each items as item (item.id)}
          <MediaCard {item} compact />
        {/each}
      </div>
    </section>
  {:else}
    <Shelf
      title={t("home.keep_listening")}
      {items}
      rich={false}
      size={personal.home.cards}
      queueAll={false}
      icon={HistoryIcon}
    />
  {/if}
{/if}
