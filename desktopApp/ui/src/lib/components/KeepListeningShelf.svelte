<script lang="ts">
  import { onMount } from "svelte";
  import Shelf from "./Shelf.svelte";
  import { t } from "$lib/i18n.svelte";
  import * as api from "$lib/api";
  import { library, personal } from "$lib/player.svelte";
  import type { BrowseItem } from "$lib/api";
  import { HistoryIcon } from "@hugeicons/core-free-icons";

  let items = $state<BrowseItem[]>([]);
  let loading = $state(true);

  onMount(async () => {
    try {
      const songs: BrowseItem[] = [];
      const seen = new Set<string>();

      // 1. Collect songs from recent listening history
      const hist = await api.getHistory().catch(() => []);
      for (const group of hist) {
        for (const s of group.items) {
          if (!seen.has(s.video_id)) {
            seen.add(s.video_id);
            songs.push({
              id: s.video_id,
              title: s.title,
              subtitle: s.artists,
              kind: "song",
              thumbnail: s.thumbnail,
              duration: s.duration,
              artistRuns: s.artist_runs,
              albumId: s.album_id,
            });
          }
          if (songs.length >= 25) break;
        }
        if (songs.length >= 25) break;
      }

      // 2. If history had fewer than 25 songs, supplement with saved songs from library
      if (songs.length < 25) {
        const librarySongs = library.items.filter((it) => it.kind === "song");
        for (const s of librarySongs) {
          if (!seen.has(s.id)) {
            seen.add(s.id);
            songs.push(s);
          }
          if (songs.length >= 25) break;
        }
      }

      items = songs;
    } finally {
      loading = false;
    }
  });
</script>

{#if items.length > 0}
  <Shelf
    title={t("home.keep_listening")}
    {items}
    rich={false}
    size={personal.home.cards}
    queueAll={false}
    icon={HistoryIcon}
  />
{/if}
