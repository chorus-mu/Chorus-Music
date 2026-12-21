<script lang="ts">
  // Edit Song dialog matching Android's `edit_song` sheet: saves a local title/artist override.
  import * as Dialog from "$lib/components/ui/dialog";
  import { Button } from "$lib/components/ui/button";
  import { Input } from "$lib/components/ui/input";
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

  let title = $state("");
  let artists = $state("");
  let saving = $state(false);

  $effect(() => {
    if (open && song) {
      title = song.title ?? "";
      artists = song.artists ?? "";
    }
  });

  async function saveEdit() {
    if (saving || !title.trim()) return;
    saving = true;
    try {
      await invoke("song_edit_override", {
        videoId: song.video_id,
        title: title.trim(),
        artists: artists.trim(),
      });
      toast.success("Song info saved");
      open = false;
    } catch (e) {
      toast.error(String(e));
    } finally {
      saving = false;
    }
  }
</script>

<Dialog.Root bind:open>
  <Dialog.Content class="sm:max-w-md flex flex-col gap-3">
    <div>
      <Dialog.Title class="font-heading text-base font-semibold">Edit song</Dialog.Title>
      <Dialog.Description class="text-xs text-muted-foreground mt-0.5">
        Save a custom title and artist override locally on this device.
      </Dialog.Description>
    </div>

    <div class="flex flex-col gap-2.5">
      <div class="flex flex-col gap-1">
        <label class="text-xs font-medium text-muted-foreground" for="edit-song-title">Title</label>
        <Input id="edit-song-title" bind:value={title} placeholder="Song title" />
      </div>
      <div class="flex flex-col gap-1">
        <label class="text-xs font-medium text-muted-foreground" for="edit-song-artist">Artist</label>
        <Input id="edit-song-artist" bind:value={artists} placeholder="Artist name" />
      </div>
    </div>

    <div class="flex justify-end gap-2">
      <Button variant="outline" size="sm" onclick={() => (open = false)}>Cancel</Button>
      <Button size="sm" disabled={saving || !title.trim()} onclick={saveEdit}>Save</Button>
    </div>
  </Dialog.Content>
</Dialog.Root>
