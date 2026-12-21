<script lang="ts">
  // Song Details dialog matching Android's `details` sheet (video ID, artists, album,
  // duration, offline vault status, copy ID).
  import * as Dialog from "$lib/components/ui/dialog";
  import { Button } from "$lib/components/ui/button";
  import type { SongItem } from "$lib/api";
  import { invoke } from "$lib/ipc";
  import { toast } from "$lib/player.svelte";

  let {
    open = $bindable(false),
    song,
  }: {
    open?: boolean;
    song: SongItem;
  } = $props();

  let vaultCached = $state<boolean | null>(null);

  $effect(() => {
    if (!open || !song?.video_id) return;
    vaultCached = null;
    invoke<boolean>("vault_has", { videoId: song.video_id })
      .then((res) => (vaultCached = res))
      .catch(() => (vaultCached = false));
  });

  async function copyId() {
    try {
      await navigator.clipboard.writeText(song.video_id);
      toast.success("Copied video ID");
    } catch {
      toast.error("Could not copy ID");
    }
  }
</script>

<Dialog.Root bind:open>
  <Dialog.Content class="sm:max-w-md flex flex-col gap-3">
    <div>
      <Dialog.Title class="font-heading text-base font-semibold">Song details</Dialog.Title>
      <Dialog.Description class="text-xs text-muted-foreground mt-0.5 truncate">
        {song.title}
      </Dialog.Description>
    </div>

    <div class="flex flex-col gap-2 rounded-lg border bg-card p-3 text-xs">
      <div class="flex justify-between gap-4">
        <span class="text-muted-foreground">Title</span>
        <span class="text-right font-medium break-words">{song.title}</span>
      </div>
      <div class="flex justify-between gap-4">
        <span class="text-muted-foreground">Artist</span>
        <span class="text-right font-medium break-words">{song.artists || "—"}</span>
      </div>
      {#if song.album_id}
        <div class="flex justify-between gap-4">
          <span class="text-muted-foreground">Album ID</span>
          <span class="font-mono text-[11px]">{song.album_id}</span>
        </div>
      {/if}
      <div class="flex justify-between gap-4">
        <span class="text-muted-foreground">Duration</span>
        <span class="font-mono text-[11px]">
          {song.duration || "—"}
        </span>
      </div>
      <div class="flex justify-between gap-4">
        <span class="text-muted-foreground">Video ID</span>
        <span class="font-mono text-[11px]">{song.video_id}</span>
      </div>
      <div class="flex justify-between gap-4">
        <span class="text-muted-foreground">Offline vault</span>
        <span class="font-medium">
          {vaultCached === null ? "Checking..." : vaultCached ? "Downloaded" : "Stream only"}
        </span>
      </div>
    </div>

    <div class="flex justify-end gap-2">
      <Button variant="outline" size="sm" onclick={copyId}>Copy ID</Button>
      <Button size="sm" onclick={() => (open = false)}>Close</Button>
    </div>
  </Dialog.Content>
</Dialog.Root>
