<script lang="ts">
  // Listen Together dialog: create/join a synced room with friends (no login required).
  // Matches Android's ListenTogetherSheet.kt and shares the same Cloudflare sync server.
  import * as Dialog from "$lib/components/ui/dialog";
  import { Button } from "$lib/components/ui/button";
  import { Input } from "$lib/components/ui/input";
  import { Switch } from "$lib/components/ui/switch";
  import * as api from "$lib/api";
  import { lt } from "$lib/lt.svelte";
  import { toast } from "$lib/player.svelte";
  import { makeInvite } from "$lib/invite";

  let { open = $bindable(false) }: { open?: boolean } = $props();

  let displayName = $state("");
  let avatarUrl = $state("");
  let roomCodeInput = $state("");
  let requireApproval = $state(true);

  const AVATAR_COLORS = [
    "#6366f1", "#ec4899", "#14b8a6", "#f59e0b",
    "#8b5cf6", "#0ea5e9", "#10b981", "#ef4444",
  ];

  function initials(name: string): string {
    const parts = name.trim().split(/\s+/).filter(Boolean);
    if (!parts.length) return "?";
    if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
    return (parts[0][0] + parts[1][0]).toUpperCase();
  }

  function avatarColor(seed: string): string {
    let h = 0;
    for (let i = 0; i < seed.length; i++) h = (h * 31 + seed.charCodeAt(i)) | 0;
    return AVATAR_COLORS[Math.abs(h) % AVATAR_COLORS.length];
  }

  function run(p: Promise<void>) {
    p.catch((e) => toast.error(String(e)));
  }

  function createRoom() {
    run(api.ltCreateRoom(displayName.trim() || "Host", avatarUrl.trim() || null, requireApproval));
  }

  function joinRoom() {
    const code = roomCodeInput.trim();
    if (!code) return;
    run(api.ltJoinRoom(code, displayName.trim() || "Listener", avatarUrl.trim() || null));
  }

  async function copyInvite() {
    if (!lt.roomCode) return;
    const invite = makeInvite(lt.serverUrl === lt.defaultServerUrl ? "" : lt.serverUrl, lt.roomCode);
    try {
      await navigator.clipboard.writeText(invite);
      toast.success(`Copied ${invite}`);
    } catch {
      toast.error("Could not copy room code");
    }
  }
</script>

<Dialog.Root bind:open>
  <Dialog.Content class="sm:max-w-md flex flex-col gap-4">
    <div>
      <Dialog.Title class="font-heading text-base font-semibold">Listen Together</Dialog.Title>
      <Dialog.Description class="text-xs text-muted-foreground mt-0.5">
        Listen in sync with friends — no login required.
      </Dialog.Description>
    </div>

    {#if lt.error}
      <p class="rounded-md bg-destructive/10 px-3 py-2 text-xs text-destructive">{lt.error}</p>
    {/if}

    {#if lt.role === "none"}
      <div class="flex flex-col gap-2.5">
        <Input bind:value={displayName} placeholder="Display name (optional)" />
        <Input bind:value={avatarUrl} placeholder="Avatar URL (optional)" />
        <div class="flex items-center justify-between rounded-lg border px-3 py-2">
          <span class="text-xs font-medium">Require host approval</span>
          <Switch bind:checked={requireApproval} />
        </div>
        <Button onclick={createRoom}>Create Room</Button>
      </div>

      <div class="flex items-center gap-2 text-[11px] uppercase tracking-wider text-muted-foreground">
        <span class="h-px flex-1 bg-border"></span>
        <span>or join</span>
        <span class="h-px flex-1 bg-border"></span>
      </div>

      <div class="flex gap-2">
        <Input
          bind:value={roomCodeInput}
          placeholder="Room code (or CODE@host)"
          class="flex-1 uppercase"
        />
        <Button variant="outline" disabled={!roomCodeInput.trim()} onclick={joinRoom}>
          Join
        </Button>
      </div>
    {:else}
      <div class="flex items-center justify-between rounded-lg border bg-card px-3.5 py-2.5">
        <div>
          <p class="font-mono text-base font-bold tracking-widest">{lt.roomCode ?? "..."}</p>
          <p class="text-[11px] text-muted-foreground capitalize">{lt.status} · {lt.role}</p>
        </div>
        <div class="flex gap-1.5">
          <Button size="sm" variant="outline" onclick={copyInvite}>Copy</Button>
          <Button size="sm" variant="destructive" onclick={() => run(api.ltLeave())}>Leave</Button>
        </div>
      </div>

      {#if lt.role === "host"}
        <div class="flex items-center justify-between rounded-lg border px-3 py-2">
          <span class="text-xs font-medium">Require approval for new joiners</span>
          <Switch
            checked={lt.requireApproval}
            onCheckedChange={(v) => run(api.ltSetRequireApproval(!!v))}
          />
        </div>
      {/if}

      {#if lt.pendingJoins.length > 0}
        <div class="flex flex-col gap-1.5">
          <p class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
            Pending requests
          </p>
          {#each lt.pendingJoins as p (p.userId)}
            <div class="flex items-center justify-between rounded-lg border px-3 py-2">
              <span class="text-sm font-medium">{p.username}</span>
              <div class="flex gap-1.5">
                <Button size="sm" variant="ghost" onclick={() => run(api.ltRejectJoin(p.userId))}>
                  Decline
                </Button>
                <Button size="sm" onclick={() => run(api.ltApproveJoin(p.userId))}>Approve</Button>
              </div>
            </div>
          {/each}
        </div>
      {/if}

      <div class="flex flex-col gap-1.5">
        <p class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
          Listeners ({lt.users.length})
        </p>
        <div class="flex max-h-52 flex-col gap-1.5 overflow-y-auto">
          {#each lt.users as u (u.user_id)}
            <div class="flex items-center gap-2.5 rounded-lg border px-3 py-2">
              {#if u.avatar}
                <img src={u.avatar} alt={u.username} class="size-8 rounded-full object-cover" />
              {:else}
                <span
                  class="flex size-8 shrink-0 items-center justify-center rounded-full text-xs font-bold text-white"
                  style="background: {avatarColor(u.user_id)}"
                >
                  {initials(u.username)}
                </span>
              {/if}
              <div class="min-w-0 flex-1">
                <p class="truncate text-sm font-medium">
                  {u.username}{u.is_host ? " (Host)" : ""}
                </p>
                <p class="text-[11px] text-muted-foreground">
                  {u.is_connected ? "Online" : "Reconnecting..."}
                </p>
              </div>
              {#if lt.role === "host" && u.user_id !== lt.myId}
                <Button size="sm" variant="ghost" onclick={() => run(api.ltTransferHost(u.user_id))}>
                  Host
                </Button>
                <Button size="sm" variant="ghost" onclick={() => run(api.ltKick(u.user_id))}>
                  Kick
                </Button>
              {/if}
            </div>
          {/each}
        </div>
      </div>
    {/if}
  </Dialog.Content>
</Dialog.Root>
