<script lang="ts">
  import { onMount } from "svelte";
  import Shelf from "./Shelf.svelte";
  import { personal } from "$lib/player.svelte";
  import { homeFeed, loadLocalHomeFeed } from "$lib/homeFeed.svelte";
  import { Clock01Icon } from "@hugeicons/core-free-icons";

  const items = $derived(homeFeed.forgottenFavorites);

  onMount(() => {
    void loadLocalHomeFeed();
  });
</script>

{#if items.length > 0}
  <Shelf
    title="Forgotten favorites"
    {items}
    size={personal.home.cards}
    queueAll={true}
    icon={Clock01Icon}
  />
{/if}
