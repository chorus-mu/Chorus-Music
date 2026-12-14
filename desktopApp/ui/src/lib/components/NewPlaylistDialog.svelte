<script lang="ts">
	// "New playlist", from the sidebar, the Library page and the picker's first row.
	// Clean, local playlist creation without account/cloud/connect prompts.
	import * as Dialog from '$lib/components/ui/dialog';
	import { Button } from '$lib/components/ui/button';
	import { Input } from '$lib/components/ui/input';
	import { t } from '$lib/i18n.svelte';
	import {
		addSongsToPlaylist,
		createLibraryPlaylist,
		toast,
		ui
	} from '$lib/player.svelte';

	let title = $state('');
	let creating = $state(false);

	const songs = $derived(ui.newPlaylist?.songs ?? []);

	// A fresh name each time it opens, so a cancelled one isn't waiting in the box next time.
	$effect(() => {
		if (ui.newPlaylist) title = '';
	});

	const close = () => (ui.newPlaylist = null);

	async function create() {
		const name = title.trim();
		if (!name || creating) return;
		creating = true;
		const batch = songs;
		try {
			const item = await createLibraryPlaylist(name, true);
			close();
			if (batch.length) await addSongsToPlaylist(item, batch);
			else toast.success(t('toasts.playlist_created', { title: name }));
		} catch (e) {
			toast.error(String(e));
		} finally {
			creating = false;
		}
	}
</script>

<Dialog.Root open={!!ui.newPlaylist} onOpenChange={(v) => !v && close()}>
	<Dialog.Content class="sm:max-w-md p-5 flex flex-col gap-4" style="border-radius: calc(var(--radius) * 2);">
		<!-- Header (Clean, unboxed) -->
		<div>
			<Dialog.Title class="font-heading text-lg font-semibold">{t('dialogs.edit_playlist.new_title')}</Dialog.Title>
			<Dialog.Description class="text-xs text-muted-foreground mt-1">{t('dialogs.edit_playlist.new_desc')}</Dialog.Description>
		</div>
		<form
			class="flex flex-col gap-4"
			onsubmit={(e) => {
				e.preventDefault();
				create();
			}}
		>
			<Input
				bind:value={title}
				placeholder={t('dialogs.edit_playlist.name_placeholder')}
				aria-label={t('dialogs.edit_playlist.name_label')}
				class="h-10"
				style="border-radius: calc(var(--radius) * 1.4);"
				autofocus
			/>
			<!-- Clean Dialog Footer Buttons -->
			<div class="flex items-center justify-end gap-2 pt-1">
				<Button type="button" variant="ghost" size="sm" style="border-radius: calc(var(--radius) * 1.4);" onclick={close}>{t('common.cancel')}</Button>
				<Button type="submit" size="sm" style="border-radius: calc(var(--radius) * 1.4);" disabled={creating || !title.trim()}>
					{creating ? t('common.loading') : t('common.create')}
				</Button>
			</div>
		</form>
	</Dialog.Content>
</Dialog.Root>
