<script lang="ts">
	// What karaoke is doing, from the player bar's and full screen mode's karaoke button: the song
	// playing and the next two, and the quality. The button itself only turns karaoke on and off,
	// so the common thing (vocals back for a verse, then off again) stays one click.
	import { RadioGroup } from 'bits-ui';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		Alert02Icon,
		ArrowRight01Icon,
		Download04Icon,
		MicVocalIcon,
		MusicNote01Icon,
		Settings02Icon,
		Tick02Icon
	} from '@hugeicons/core-free-icons';
	import { Button } from '$lib/components/ui/button';
	import { Switch } from '$lib/components/ui/switch';
	import * as api from '$lib/api';
	import {
		playback,
		karaokeStatus,
		karaokeQueue,
		karaokeAvailability,
		karaokeModels,
		karaokeSelection,
		karaokeTrack,
		toggleKaraoke,
		retryKaraoke,
		chooseKaraokeModel,
		openKaraokeSettings
	} from '$lib/player.svelte';
	import { thumb } from '$lib/thumb';
	import { t } from '$lib/i18n.svelte';
	import { KARAOKE_TIERS, tierMB } from '$lib/karaoke-tiers';

	let { onclose }: { onclose: () => void } = $props();

	const on = $derived(playback.karaoke);
	// Why karaoke couldn't start last time it was tried. Shown only while it is off: turning it on
	// clears the reason, and a failure turns it straight back off.
	const reason = $derived(on ? undefined : karaokeAvailability.reason);
	const now = $derived(playback.now);
	const phase = $derived(karaokeStatus.state);
	const pct = $derived(Math.round((karaokeStatus.progress ?? 0) * 100));
	const eta = $derived(karaokeTrack(now?.videoId)?.etaSecs);
	const selected = $derived(
		KARAOKE_TIERS.find((tier) => tier.id === karaokeSelection.model) ?? KARAOKE_TIERS[0]
	);

	const nowLine = $derived.by(() => {
		if (phase === 'ready') return t('karaoke.panel.now_ready');
		if (phase === 'too-long') return t('karaoke.panel.now_too_long');
		if (phase === 'error') return t(`karaoke.error.${karaokeStatus.code ?? 'failed'}`);
		if (karaokeStatus.progress === undefined) return t('karaoke.panel.now_starting');
		if (eta === undefined) return t('karaoke.panel.now_progress', { pct });
		if (eta < 45) return t('karaoke.panel.now_progress_soon', { pct });
		return t('karaoke.panel.now_progress_eta', { pct, min: Math.round(eta / 60) || 1 });
	});

	// The slots are the wanted tracks in order (this one first, unless it is too long to prepare);
	// the rows name them from the queue. A track that isn't in the queue any more has no row.
	const upNext = $derived(
		karaokeQueue.slots
			.filter((slot) => slot.videoId !== now?.videoId)
			.map((slot) => ({
				slot,
				item: playback.queue.items.find((i) => i.video_id === slot.videoId)
			}))
			.filter((row) => row.item)
	);

	function flip() {
		// Not set up yet: turning on opens the setup dialog, which shouldn't sit behind this.
		if (!on && !karaokeModels[karaokeSelection.model]?.installed) onclose();
		toggleKaraoke();
	}

	function pick(v: string) {
		const model = v as api.KaraokeModelId;
		if (model === karaokeSelection.model) return;
		if (!karaokeModels[model]?.installed) onclose();
		void chooseKaraokeModel(model);
	}
</script>

{#snippet art(url: string | undefined, size: string)}
	<span class="{size} shrink-0 overflow-hidden rounded-xl bg-muted/60 shadow-xs ring-1 ring-border/20">
		{#if url}
			<img src={thumb(url, 96)} alt="" class="size-full object-cover" />
		{:else}
			<span class="flex size-full items-center justify-center text-muted-foreground/40">
				<HugeiconsIcon icon={MusicNote01Icon} class="size-4" />
			</span>
		{/if}
	</span>
{/snippet}

<div data-karaoke-panel class="flex h-full max-h-[inherit] flex-col gap-1.5 p-2 overflow-hidden">
	<!-- Header (Clean, borderless, unboxed) -->
	<div class="flex items-center justify-between gap-3 px-3 py-2.5 shrink-0">
		<div class="flex items-center gap-2.5 min-w-0">
			<div
				class="flex size-8 shrink-0 items-center justify-center bg-primary/14 text-primary shadow-xs ring-1 ring-primary/20"
				style="border-radius: calc(var(--radius) * 1.2);"
			>
				<HugeiconsIcon icon={MicVocalIcon} class="size-4" />
			</div>
			<div class="min-w-0">
				<h3 class="font-heading text-xs font-semibold tracking-tight text-foreground">
					{t('karaoke.panel.title')}
				</h3>
				<p class="text-[10.5px] leading-tight text-muted-foreground truncate">
					{t('karaoke.panel.hint')}
				</p>
			</div>
		</div>
		<Switch checked={on} onCheckedChange={flip} aria-label={t('player.karaoke')} class="shrink-0" />
	</div>

	<!-- Scrollable Middle Section -->
	<div
		class="min-h-0 flex-1 overflow-y-auto px-0.5 py-1 space-y-2"
	>
		<!-- Status / Live Track Bento Card -->
		{#if reason}
			<div data-settings-card class="border border-destructive/25 p-3 rounded-2xl bg-destructive/8">
				<div class="flex items-start gap-2.5">
					<HugeiconsIcon icon={Alert02Icon} class="mt-0.5 size-4 shrink-0 text-destructive" />
					<div class="min-w-0 flex-1">
						<p class="text-xs leading-relaxed text-foreground">{t(`karaoke.unavailable.${reason}`)}</p>
						{#if reason === 'vc_runtime' || (reason !== 'proxy' && reason !== 'not_installed')}
							<div class="mt-2.5 flex flex-wrap gap-2">
								{#if reason === 'vc_runtime'}
									<Button
										variant="outline"
										size="sm"
										class="h-7 rounded-full px-3 text-xs"
										onclick={() => api.openExternal(api.VC_REDIST_URL)}
									>
										{t('karaoke.settings.get_vc_redist')}
									</Button>
								{/if}
								<Button variant="outline" size="sm" class="h-7 rounded-full px-3 text-xs" onclick={toggleKaraoke}>
									{t('karaoke.panel.try_again')}
								</Button>
							</div>
						{/if}
					</div>
				</div>
			</div>
		{:else if !on}
			<div data-settings-card class="border p-3.5 rounded-2xl flex items-center gap-3">
				<div class="flex size-8 shrink-0 items-center justify-center rounded-xl bg-foreground/6 text-muted-foreground">
					<HugeiconsIcon icon={MicVocalIcon} class="size-4 opacity-70" />
				</div>
				<p class="text-xs leading-relaxed text-muted-foreground">
					{t('karaoke.panel.off')}
				</p>
			</div>
		{/if}

		<!-- Active Track Status Card (When Karaoke is ON) -->
		{#if on && now}
			<div data-settings-card class="border p-3 rounded-2xl space-y-3">
				<div class="flex items-center gap-3">
					{@render art(now.thumbnail, 'size-11')}
					<div class="min-w-0 flex-1">
						<p class="truncate text-xs font-semibold tracking-tight text-foreground">{now.title}</p>
						<p
							class="truncate text-[11px] mt-0.5 font-medium {phase === 'ready'
								? 'text-primary'
								: phase === 'error'
									? 'text-destructive'
									: 'text-muted-foreground'}"
						>
							{nowLine}
						</p>
					</div>
					{#if phase === 'ready'}
						<span class="flex size-6 shrink-0 items-center justify-center rounded-full bg-primary/14 text-primary">
							<HugeiconsIcon icon={Tick02Icon} class="size-3.5" />
						</span>
					{/if}
				</div>

				{#if phase === 'preparing'}
					<div class="space-y-1.5">
						<div
							class="h-1.5 overflow-hidden rounded-full bg-muted/60"
							role="progressbar"
							aria-valuemin={0}
							aria-valuemax={100}
							aria-valuenow={pct}
							aria-label={t('karaoke.panel.now_starting')}
						>
							<div class="h-full rounded-full bg-primary transition-all duration-200" style="width:{pct}%"></div>
						</div>
						<p class="text-[11px] leading-relaxed text-muted-foreground">{t('karaoke.panel.now_swap')}</p>
					</div>
				{:else if phase === 'error'}
					<Button variant="outline" size="sm" class="h-7 rounded-full px-3 text-xs" onclick={() => retryKaraoke()}>
						{t('karaoke.panel.try_again')}
					</Button>
				{/if}

				<!-- Up Next Queue Items -->
				{#if upNext.length > 0}
					<div class="pt-2.5 border-t border-border/40 space-y-1.5">
						<p class="text-[10px] font-semibold uppercase tracking-[0.08em] text-muted-foreground">
							{t('karaoke.panel.up_next')}
						</p>
						<ul class="flex flex-col gap-1.5 max-h-36 overflow-y-auto">
							{#each upNext as row (row.slot.videoId)}
								<li class="flex items-center gap-2.5 rounded-xl p-1.5 hover:bg-foreground/5 transition-all duration-150">
									{@render art(row.item?.thumbnail, 'size-7.5')}
									<span class="min-w-0 flex-1 truncate text-xs text-foreground/80 font-medium">{row.item?.title}</span>
									<span class="flex shrink-0 items-center gap-1.5 text-xs">
										{#if row.slot.state === 'ready'}
											<HugeiconsIcon icon={Tick02Icon} class="size-3 text-primary" />
											<span class="text-[11px] font-medium text-primary">{t('karaoke.panel.slot_ready')}</span>
										{:else if row.slot.state === 'preparing'}
											<span class="h-1 w-8 overflow-hidden rounded-full bg-muted" aria-hidden="true">
												<span
													class="block h-full rounded-full bg-primary transition-all duration-200"
													style="width:{Math.round((row.slot.progress ?? 0) * 100)}%"
												></span>
											</span>
											<span class="w-7 text-right tabular-nums text-[10px] text-muted-foreground">
												{Math.round((row.slot.progress ?? 0) * 100)}%
											</span>
										{:else if row.slot.state === 'error'}
											<span class="text-[11px] text-destructive">{t('karaoke.panel.slot_failed')}</span>
										{:else}
											<span class="text-[11px] text-muted-foreground">{t('karaoke.panel.slot_waiting')}</span>
										{/if}
									</span>
								</li>
							{/each}
						</ul>
					</div>
				{/if}
			</div>
		{/if}

		<!-- Quality Tier Bento Card -->
		{#if !reason}
			<div data-settings-card class="border p-3 rounded-2xl space-y-2.5">
				<h4 class="text-[11px] font-semibold uppercase tracking-[0.08em] text-muted-foreground">
					{t('karaoke.panel.quality')}
				</h4>
				<RadioGroup.Root
					value={karaokeSelection.model}
					onValueChange={(v) => v && pick(v)}
					aria-label={t('karaoke.panel.quality')}
					class="grid grid-cols-3 gap-2"
				>
					{#each KARAOKE_TIERS as tier (tier.id)}
						<RadioGroup.Item
							value={tier.id}
							class="group flex cursor-pointer flex-col items-start gap-1.5 rounded-xl border border-border/60 p-2 text-left outline-none transition-all duration-180 hover:scale-[1.02] active:scale-[0.98] hover:border-foreground/25 focus-visible:ring-2 focus-visible:ring-ring data-checked:border-primary data-checked:bg-primary/14 data-checked:ring-1 data-checked:ring-primary/40 data-checked:shadow-xs"
							style="background: color-mix(in srgb, var(--sidebar) 30%, transparent); border-radius: calc(var(--radius) * 1.5);"
						>
							<!-- Signal / Quality strength bars -->
							<span class="flex h-3 items-end gap-[3px]" aria-hidden="true">
								{#each [1, 2, 3] as n (n)}
									<span
										class="w-[3px] rounded-full transition-colors {n <= tier.level
											? 'bg-muted-foreground/60 group-data-checked:bg-primary'
											: 'bg-muted-foreground/20'}"
										style="height:{3 + n * 3}px"
									></span>
								{/each}
							</span>
							<span class="text-xs font-semibold text-foreground tracking-tight">
								{t(`karaoke.settings.model_${tier.key}`)}
							</span>
							{#if !karaokeModels[tier.id].installed}
								<span class="inline-flex items-center gap-1 rounded-full bg-muted/60 px-1.5 py-0.5 text-[10px] text-muted-foreground font-medium">
									<HugeiconsIcon icon={Download04Icon} class="size-2.5" />
									{tierMB(tier.id)}
								</span>
							{/if}
						</RadioGroup.Item>
					{/each}
				</RadioGroup.Root>
				<p class="text-[11px] leading-relaxed text-muted-foreground rounded-xl bg-foreground/4 p-2.5 border border-border/20">
					{t(`karaoke.settings.model_${selected.key}_desc`)}
				</p>
			</div>
		{/if}
	</div>

	<!-- Footer Box Card -->
	<div
		data-settings-card
		class="shrink-0 p-1.5 border shadow-xs"
		style="border-radius: calc(max(0px, var(--radius) * 2 - 0.5rem));"
	>
		<button
			type="button"
			class="group flex w-full cursor-pointer items-center justify-between px-2.5 py-1.5 text-xs font-medium text-muted-foreground transition-all duration-150 hover:bg-foreground/8 hover:text-foreground active:scale-[0.99]"
			style="border-radius: calc(var(--radius) * 1.2);"
			onclick={() => {
				onclose();
				openKaraokeSettings();
			}}
		>
			<div class="flex items-center gap-2">
				<HugeiconsIcon icon={Settings02Icon} class="size-3.5 transition-transform group-hover:rotate-45" />
				<span class="text-[11.5px]">{t('karaoke.panel.settings')}</span>
			</div>
			<HugeiconsIcon icon={ArrowRight01Icon} class="size-3 opacity-60 transition-transform group-hover:translate-x-0.5" />
		</button>
	</div>
</div>
