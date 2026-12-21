<script lang="ts">
	// Exact Android Lyrics & Romanization settings parity (PlayerAppearanceSettings.kt + RomanizationSettings.kt).
	import { onMount } from 'svelte';
	import type { Snippet } from 'svelte';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import { ArrowDown01Icon } from '@hugeicons/core-free-icons';
	import { Switch } from '$lib/components/ui/switch';
	import { slide } from 'svelte/transition';
	import * as api from '$lib/api';
	import { toast } from '$lib/player.svelte';
	import {
		ROMANIZATION_LANG_KEYS,
		appearance,
		setAppearance,
		type RomanizationLang
	} from '$lib/theme.svelte';

	import { invoke } from '$lib/ipc';

	type AlignerTierKey = 'tiny' | 'light' | 'medium' | 'best';
	const ALIGNER_TIERS: {
		key: AlignerTierKey;
		label: string;
		size: string;
		bytes: number;
		hint: string;
	}[] = [
		{
			key: 'tiny',
			label: 'Tiny',
			size: '1.8 MB',
			bytes: 1_800_000,
			hint: 'Silero VAD — fast vocal-activity timing'
		},
		{
			key: 'light',
			label: 'Light',
			size: '95 MB',
			bytes: 95_300_000,
			hint: 'Wav2Vec2 Base INT8 — compact CTC word alignment'
		},
		{
			key: 'medium',
			label: 'Medium',
			size: '345 MB',
			bytes: 344_704_436,
			hint: 'UVR Light vocal stem + MMS-FA INT8 (1,100+ languages)'
		},
		{
			key: 'best',
			label: 'Best',
			size: '1.3 GB',
			bytes: 1_326_759_214,
			hint: 'UVR HQ vocal stem + MMS-FA FP32 (full precision)'
		}
	];

	function fmtBytes(bytes: number): string {
		if (!bytes || bytes <= 0) return '0 MB';
		if (bytes >= 1_000_000_000) return `${(bytes / 1_000_000_000).toFixed(2)} GB`;
		return `${Math.round(bytes / 1_000_000)} MB`;
	}

	let languagesOpen = $state(false);
	let neuralModelReady = $state(false);
	let neuralDownloading = $state(false);
	let neuralProgress = $state(0);
	let alignerTier = $state<AlignerTierKey>('medium');
	let installedTiers = $state<string[]>([]);
	let totalBytes = $state(0);

	const activeTierMeta = $derived(
		ALIGNER_TIERS.find((t) => t.key === alignerTier) ?? ALIGNER_TIERS[2]
	);

	async function refreshAlignerStatus() {
		try {
			const s = (await api.neuralAlignerStatus()) as {
				model_ready: boolean;
				downloading: boolean;
				tier?: AlignerTierKey;
				installed_tiers?: string[];
				total_bytes?: number;
			};
			neuralModelReady = s.model_ready;
			neuralDownloading = s.downloading;
			if (s.tier) alignerTier = s.tier;
			installedTiers = s.installed_tiers ?? [];
			totalBytes = s.total_bytes ?? 0;
		} catch {
			// Ignore status errors
		}
	}

	onMount(() => {
		void refreshAlignerStatus();
		const sub = api.onNeuralAlignerProgress((p) => {
			neuralProgress = p;
		});
		return () => void sub.then((u) => u());
	});

	async function selectAlignerTier(tier: AlignerTierKey) {
		if (neuralDownloading) return;
		alignerTier = tier;
		void api.setSetting('neural_aligner_tier', tier);
		if (installedTiers.includes(tier)) {
			await refreshAlignerStatus();
			return;
		}
		neuralDownloading = true;
		neuralProgress = 0;
		try {
			const ok = await invoke<boolean>('neural_aligner_download', { tier });
			await refreshAlignerStatus();
			if (ok && neuralModelReady) {
				setAppearance({ neuralVocalAlignment: true });
				void api.setSetting('neural_vocal_alignment', 'true');
				toast.success(`Precision Word Sync (${tier}) ready`);
			}
		} catch (err) {
			toast.error(`Download failed: ${err}`);
		} finally {
			neuralDownloading = false;
		}
	}

	async function deleteAlignerModels() {
		if (neuralDownloading) return;
		try {
			await invoke('neural_aligner_delete');
			setAppearance({ neuralVocalAlignment: false });
			void api.setSetting('neural_vocal_alignment', 'false');
			await refreshAlignerStatus();
			toast.info('Precision Word Sync models deleted');
		} catch (err) {
			toast.error(`Delete failed: ${err}`);
		}
	}

	async function onNeuralToggle(enable: boolean) {
		if (neuralDownloading) return;
		if (enable && !neuralModelReady) {
			await selectAlignerTier(alignerTier);
			return;
		}
		setAppearance({ neuralVocalAlignment: enable });
		void api.setSetting('neural_vocal_alignment', enable ? 'true' : 'false');
	}

	const neuralDesc = $derived(
		neuralDownloading
			? `Downloading ${activeTierMeta.label} (${fmtBytes(Math.round(activeTierMeta.bytes * neuralProgress))} / ${activeTierMeta.size}) — ${Math.round(neuralProgress * 100)}%`
			: neuralModelReady
				? `${activeTierMeta.hint} — ready (${fmtBytes(totalBytes)} on disk)`
				: 'Choose a tier below to download for exact word-by-word timing'
	);

	const LANG_LABELS: Record<RomanizationLang, string> = {
		japanese: 'Japanese',
		korean: 'Korean',
		chinese: 'Chinese',
		hindi: 'Hindi',
		punjabi: 'Punjabi',
		russian: 'Russian',
		ukrainian: 'Ukrainian',
		serbian: 'Serbian',
		bulgarian: 'Bulgarian',
		belarusian: 'Belarusian',
		kyrgyz: 'Kyrgyz',
		macedonian: 'Macedonian'
	};

	const GENERAL_LANGS: RomanizationLang[] = ['japanese', 'korean', 'chinese', 'hindi', 'punjabi'];
	const CYRILLIC_LANGS: RomanizationLang[] = [
		'russian',
		'ukrainian',
		'serbian',
		'bulgarian',
		'belarusian',
		'kyrgyz',
		'macedonian'
	];

	function toggleLang(lang: RomanizationLang, on: boolean) {
		setAppearance({
			romanizationLanguages: {
				...appearance.romanizationLanguages,
				[lang]: on
			}
		});
	}

	const enabledLangCount = $derived(
		ROMANIZATION_LANG_KEYS.filter((l) => appearance.romanizationLanguages[l]).length
	);
</script>

{#snippet row(o: { title: string; desc: string; control?: Snippet })}
	<div data-setting-row class="flex items-center justify-between gap-6 px-4 py-3.5">
		<div class="min-w-0">
			<span class="text-sm font-medium">{o.title}</span>
			<p class="mt-0.5 max-w-prose text-xs leading-relaxed text-muted-foreground">{o.desc}</p>
		</div>
		{#if o.control}
			<div class="flex shrink-0 items-center">{@render o.control()}</div>
		{/if}
	</div>
{/snippet}

{#snippet standardBlurSwitch()}<Switch
		aria-label="Standard lyrics blur"
		checked={appearance.blurLyrics}
		onCheckedChange={(on) => setAppearance({ blurLyrics: on })}
	/>{/snippet}

{#snippet convertedSyllableSwitch()}<Switch
		aria-label="Converted syllable"
		checked={appearance.lyricsConvertedSyllable}
		onCheckedChange={(on) => {
			setAppearance({ lyricsConvertedSyllable: on });
			void api.setSetting('lyrics_converted_syllable', on ? 'true' : 'false');
		}}
	/>{/snippet}

{#snippet convertedSyncedSwitch()}<Switch
		aria-label="Converted synced"
		checked={appearance.lyricsConvertedSynced}
		onCheckedChange={(on) => {
			setAppearance({ lyricsConvertedSynced: on });
			void api.setSetting('lyrics_converted_synced', on ? 'true' : 'false');
		}}
	/>{/snippet}

{#snippet neuralAlignmentSwitch()}<Switch
		aria-label="Precision Word Sync"
		disabled={neuralDownloading}
		checked={appearance.neuralVocalAlignment && neuralModelReady}
		onCheckedChange={onNeuralToggle}
	/>{/snippet}

{#snippet fullScreenLyricsSwitch()}<Switch
		aria-label="Full-screen lyrics"
		checked={appearance.fullScreenLyrics}
		onCheckedChange={(on) => setAppearance({ fullScreenLyrics: on })}
	/>{/snippet}

{#snippet romanizeEnabledSwitch()}<Switch
		aria-label="Romanize lyrics"
		checked={appearance.romanizationEnabled}
		onCheckedChange={(on) => setAppearance({ romanizationEnabled: on })}
	/>{/snippet}

{#snippet romanizeAsMainSwitch()}<Switch
		aria-label="Romanize as main"
		checked={appearance.romanizeAsMain}
		onCheckedChange={(on) => setAppearance({ romanizeAsMain: on })}
	/>{/snippet}

<!-- Android PlayerAppearanceSettings.kt: Lyrics group -->
<div data-settings-card class="divide-y divide-border/60 overflow-hidden rounded-xl border bg-card">
	{@render row({
		title: 'Standard lyrics blur',
		desc: 'Blur inactive lyric lines and bloom held vocals with Android-style glow',
		control: standardBlurSwitch
	})}
	{@render row({
		title: 'Converted syllable',
		desc: 'Convert line-synced and plain-text lyrics into word-by-word syllables (native TTML is always word-by-word)',
		control: convertedSyllableSwitch
	})}
	{#if !appearance.lyricsConvertedSyllable}
		{@render row({
			title: 'Converted synced',
			desc: 'Convert plain-text lyrics into line-synced lyrics (YouTube-style)',
			control: convertedSyncedSwitch
		})}
	{/if}
	{@render row({
		title: 'Precision Word Sync',
		desc: neuralDesc,
		control: neuralAlignmentSwitch
	})}
	<div class="space-y-3 px-4 pb-3.5 pt-2">
		<div class="grid grid-cols-2 gap-2 sm:grid-cols-4">
			{#each ALIGNER_TIERS as tier (tier.key)}
				{@const selected = alignerTier === tier.key}
				{@const ready = installedTiers.includes(tier.key)}
				<button
					type="button"
					disabled={neuralDownloading}
					onclick={() => selectAlignerTier(tier.key)}
					title={tier.hint}
					class="flex cursor-pointer flex-col items-start gap-0.5 rounded-xl border px-3 py-2 text-left transition-all duration-150 disabled:opacity-60 {selected
						? 'border-primary/50 bg-primary/12 text-foreground'
						: 'border-border/60 bg-muted/25 text-muted-foreground hover:bg-muted/50 hover:text-foreground'}"
				>
					<div class="flex w-full items-center justify-between gap-1">
						<span class="text-xs font-semibold {selected ? 'text-primary' : ''}">{tier.label}</span>
						{#if ready}
							<span class="size-2 rounded-full bg-primary" title="Installed"></span>
						{/if}
					</div>
					<span class="text-[11px] opacity-80">{tier.size}</span>
					<span class="text-[10px] opacity-65">{ready ? 'Ready' : selected && neuralDownloading ? 'Downloading…' : 'Download'}</span>
				</button>
			{/each}
		</div>

		{#if neuralDownloading}
			<div class="space-y-1.5">
				<div class="h-1.5 w-full overflow-hidden rounded-full bg-muted">
					<div
						class="h-full rounded-full bg-primary transition-[width] duration-150"
						style="width:{Math.max(2, Math.round(neuralProgress * 100))}%"
					></div>
				</div>
				<div class="flex items-center justify-between text-[11px] text-muted-foreground tabular-nums">
					<span>Downloading {activeTierMeta.label}…</span>
					<span>{fmtBytes(Math.round(activeTierMeta.bytes * neuralProgress))} / {activeTierMeta.size} ({Math.round(neuralProgress * 100)}%)</span>
				</div>
			</div>
		{:else if totalBytes > 0}
			<div class="flex items-center justify-between text-[11px] text-muted-foreground">
				<span>{activeTierMeta.hint} · {fmtBytes(totalBytes)} used</span>
				<button
					type="button"
					onclick={deleteAlignerModels}
					class="cursor-pointer font-medium text-destructive/85 hover:text-destructive hover:underline"
				>
					Delete models
				</button>
			</div>
		{/if}
	</div>
	{@render row({
		title: 'Full-screen lyrics',
		desc: 'Auto-hide player controls while reading lyrics',
		control: fullScreenLyricsSwitch
	})}
</div>

<!-- Android RomanizationSettings.kt group -->
<div data-settings-card class="divide-y divide-border/60 overflow-hidden rounded-xl border bg-card">
	{@render row({
		title: 'Romanize lyrics',
		desc: 'Show phonetic Latin readings beneath non-Latin lyrics',
		control: romanizeEnabledSwitch
	})}
	{#if appearance.romanizationEnabled}
		{@render row({
			title: 'Romanize as main',
			desc: 'Display romanized lyrics as the main line with the original script underneath',
			control: romanizeAsMainSwitch
		})}
		<div>
			<button
				type="button"
				onclick={() => (languagesOpen = !languagesOpen)}
				class="flex w-full cursor-pointer items-center justify-between gap-4 px-4 py-3 text-left transition-colors hover:bg-muted/40"
				aria-expanded={languagesOpen}
			>
				<div class="min-w-0">
					<span class="text-sm font-medium">Romanization languages</span>
					<p class="mt-0.5 text-xs text-muted-foreground">
						{enabledLangCount} of {ROMANIZATION_LANG_KEYS.length} languages enabled
					</p>
				</div>
				<HugeiconsIcon
					icon={ArrowDown01Icon}
					class="size-4 shrink-0 text-muted-foreground transition-transform duration-200 {languagesOpen
						? 'rotate-180'
						: ''}"
				/>
			</button>
			{#if languagesOpen}
				<div transition:slide={{ duration: 200 }} class="border-t border-border/60 bg-muted/20">
					<div class="px-4 pt-3 pb-1 text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
						General
					</div>
					<div class="divide-y divide-border/40">
						{#each GENERAL_LANGS as lang (lang)}
							<div class="flex items-center justify-between gap-4 px-4 py-2.5">
								<span class="text-sm">{LANG_LABELS[lang]}</span>
								<Switch
									size="sm"
									aria-label="Romanize {LANG_LABELS[lang]}"
									checked={appearance.romanizationLanguages[lang]}
									onCheckedChange={(on) => toggleLang(lang, on)}
								/>
							</div>
						{/each}
					</div>
					<div class="border-t border-border/60 px-4 pt-3 pb-1 text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
						Cyrillic
					</div>
					<div class="divide-y divide-border/40 pb-1">
						{#each CYRILLIC_LANGS as lang (lang)}
							<div class="flex items-center justify-between gap-4 px-4 py-2.5">
								<span class="text-sm">{LANG_LABELS[lang]}</span>
								<Switch
									size="sm"
									aria-label="Romanize {LANG_LABELS[lang]}"
									checked={appearance.romanizationLanguages[lang]}
									onCheckedChange={(on) => toggleLang(lang, on)}
								/>
							</div>
						{/each}
					</div>
				</div>
			{/if}
		</div>
	{/if}
</div>
