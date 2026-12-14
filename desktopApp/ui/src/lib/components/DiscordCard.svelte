<script lang="ts">
	// A faithful mock of Discord's "Listening to…" activity card, driven by the same config object
	// `src-tauri/src/discord.rs` builds the real payload from. It is the whole point of the Discord
	// settings tab: the options below it are abstract ("line 2 shows the album") until you can see
	// what your friends will read.
	//
	// The colors are Discord's, hardcoded rather than taken from the theme tokens. This is a picture
	// of another application, so following the user's Limusic theme would make it *less* accurate,
	// not more. Same reasoning for the English strings marked below: Discord renders "Listening to"
	// in the *viewer's* language, and the button labels are ours, sent over the wire in English.
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import { MoreHorizontalIcon, MusicNote01Icon } from '@hugeicons/core-free-icons';
	import DiscordIcon from '$lib/components/DiscordIcon.svelte';
	import { t } from '$lib/i18n.svelte';
	import { thumb } from '$lib/thumb';
	import { formatClock } from '$lib/timecode';
	// The bundled logo, not `appIcon.src`: the badge Rust sends is a fixed URL to the repo's own
	// icon, so a user who replaced their app icon (#173) must not see that reflected here.
	import chorusdeckLogo from '$lib/assets/favicon.svg';
	import type { DiscordConfig, PreviewTrack } from '$lib/discord';
	import { cardText, cardLink, BUTTON_LABELS } from '$lib/discord';

	let {
		cfg,
		track,
		enabled,
		paused = false,
		position = 0,
		duration = 0
	}: {
		cfg: DiscordConfig;
		track: PreviewTrack;
		enabled: boolean;
		paused?: boolean;
		position?: number;
		duration?: number;
	} = $props();

	/** Discord's own wording, deliberately untranslated — see the note at the top. */
	const LISTENING_TO = 'Listening to';

	const appName = $derived(cfg.app_name.trim() || 'ChorusDeck');
	// The profile card's header is *always* the application name. `status_display_type` only moves
	// the one-line status Discord writes under your name in the member list, which is why that gets
	// its own mock below rather than being folded into this header.
	const line1 = $derived(cardText(cfg.line1, track) ?? track.title);
	const line2 = $derived(cardText(cfg.line2, track));
	// Under "hide details" there is nothing left but the app name, in both places.
	const statusText = $derived(
		cfg.hide_details
			? appName
			: cfg.status_line === 'line1'
				? line1
				: cfg.status_line === 'line2'
					? (line2 ?? appName)
					: appName
	);
	// Is this card actually on the profile right now? When it is not, the preview still draws it —
	// you are editing a layout, and taking it away mid-edit loses the thing you are working on — but
	// dimmed, with a line underneath saying why.
	const offAir = $derived(!enabled || (paused && !cfg.show_paused));
	// Discord has no paused state, so the backend drops the timeline rather than leaving a bar that
	// keeps advancing. That only applies to a card that is up: an off-air one is showing what it
	// *would* look like, and it would look like playback.
	const showBar = $derived(cfg.timestamps && !(paused && cfg.show_paused));
	// `large_text` is a third *line* on the card, not only the artwork's tooltip — which is exactly
	// what the first cut of this preview got wrong.
	const line3 = $derived(cfg.cover ? cardText(cfg.line3, track) : null);
	// A part is only drawn as a link when the switch is on *and* this track actually has something
	// to point at: an autoplayed track with no linked artist can't have a clickable artist line, and
	// showing one here would promise a link Discord never receives.
	// Line 1 falls back to the title when its slot is empty, so the link follows the fallback —
	// the same rule as `push_card` in discord.rs.
	const line1Slot = $derived(cardText(cfg.line1, track) === null ? 'title' : cfg.line1);
	const link1 = $derived(cfg.link_line1 && !!cardLink(line1Slot, track));
	const link2 = $derived(cfg.link_line2 && !!cardLink(cfg.line2, track));
	const linkCover = $derived(
		cfg.link_cover && !!(cardLink('album', track) ?? cardLink('title', track))
	);
	const buttons = $derived(
		[cfg.button1, cfg.button2].filter(
			(k) => k !== 'off' && (k === 'app' || !!cardLink(k === 'listen' ? 'title' : k, track))
		)
	);

	const art = $derived(thumb(track.thumbnail, 128));
	const badge = $derived(cfg.cover && cfg.badge);
	const pct = $derived(duration > 0 ? Math.min(100, (position / duration) * 100) : 0);
</script>

<!-- Unified Profile Popout Mock (themed to match ChorusDeck's active palette) -->
<div
	class="relative w-full max-w-[22rem] overflow-hidden rounded-2xl border border-border/60 bg-background/70 text-left text-foreground shadow-sm backdrop-blur-md select-none transition-opacity duration-300 {offAir
		? 'opacity-80'
		: 'opacity-100'}"
>
	<!-- Profile Banner (subtle primary accent & blurred album art wash) -->
	<div
		class="relative h-14 w-full overflow-hidden"
		style="background: linear-gradient(135deg, color-mix(in srgb, var(--primary) 30%, transparent) 0%, color-mix(in srgb, var(--primary) 10%, transparent) 60%, transparent 100%);"
	>
		{#if art && !cfg.hide_details && cfg.cover}
			<img
				src={art}
				alt=""
				class="h-full w-full scale-125 object-cover opacity-35 blur-xl"
				draggable="false"
			/>
			<div class="absolute inset-0 bg-gradient-to-b from-transparent to-background/80"></div>
		{/if}
		<div class="absolute top-2.5 right-3 flex items-center gap-1.5 rounded-full border border-border/50 bg-card/75 px-2.5 py-0.5 text-[10px] font-semibold text-foreground/85 backdrop-blur-md">
			<DiscordIcon class="size-3 text-primary" />
			<span>Discord</span>
		</div>
	</div>

	<!-- Avatar & User Identity + Live Member-List Status -->
	<div class="relative px-3.5 pb-3.5">
		<div class="-mt-6 mb-2 flex items-end justify-between">
			<div class="relative size-12 shrink-0">
				<div
					data-circle
					class="flex size-12 items-center justify-center rounded-full border border-primary/35 bg-card text-primary ring-4 ring-background shadow-sm"
					style="background: radial-gradient(circle at 30% 30%, color-mix(in srgb, var(--primary) 26%, var(--card)), var(--card));"
				>
					<DiscordIcon class="size-6 text-primary" />
				</div>
				<span
					data-circle
					class="absolute right-0 bottom-0 size-3.5 rounded-full ring-[3px] ring-background {offAir
						? 'bg-muted-foreground/50'
						: 'bg-primary'}"
				></span>
			</div>
		</div>

		<div class="mb-3">
			<div class="font-heading text-[15px] leading-tight font-bold text-foreground">
				{t('settings.discord.preview_you')}
			</div>
			<div class="mt-0.5 flex items-center gap-1.5 text-[12px] leading-4 text-muted-foreground">
				<HugeiconsIcon icon={MusicNote01Icon} size={12} class="shrink-0 text-primary" />
				<span class="truncate">{statusText}</span>
			</div>
		</div>

		<!-- Listening Activity Card -->
		<div class="rounded-xl border border-border/50 bg-card/85 p-3 shadow-2xs">
			<div class="mb-2.5 flex items-center justify-between gap-2">
				<div class="flex min-w-0 items-center gap-1.5">
					<span class="truncate text-[11px] font-bold tracking-[0.06em] text-muted-foreground uppercase">
						{LISTENING_TO}
						{appName}
					</span>
				</div>
				{#if !offAir && !paused}
					<span class="flex h-2.5 items-end gap-[2px]" aria-hidden="true">
						<span class="dc-eq dc-eq-1"></span>
						<span class="dc-eq dc-eq-2"></span>
						<span class="dc-eq dc-eq-3"></span>
					</span>
				{:else}
					<HugeiconsIcon icon={MoreHorizontalIcon} size={15} class="shrink-0 text-muted-foreground" />
				{/if}
			</div>

			{#if !cfg.hide_details}
				<div class="flex gap-3">
					{#if cfg.cover}
						<div
							class="relative size-[60px] shrink-0 rounded-lg bg-muted shadow-sm {linkCover
								? 'cursor-pointer ring-1 ring-primary/40'
								: 'ring-1 ring-border/50'}"
							title={line3 ?? undefined}
						>
							{#if art}
								<img src={art} alt="" class="size-full rounded-lg object-cover" draggable="false" />
							{:else}
								<div
									class="flex size-full items-center justify-center rounded-lg bg-primary/15 text-primary"
								>
									<HugeiconsIcon icon={MusicNote01Icon} size={22} />
								</div>
							{/if}
							{#if badge}
								<img
									data-circle
									src={chorusdeckLogo}
									alt=""
									class="absolute -right-1.5 -bottom-1.5 size-5 rounded-full ring-2 ring-card"
									draggable="false"
								/>
							{/if}
						</div>
					{/if}

					<div class="flex min-w-0 flex-1 flex-col justify-center gap-[2px]">
						<div
							class="truncate text-[14px] leading-[18px] font-semibold text-foreground {link1
								? 'cursor-pointer underline decoration-primary/70 decoration-dotted underline-offset-[3px] hover:decoration-solid'
								: ''}"
						>
							{line1}
						</div>
						{#if line2}
							<div
								class="truncate text-[12.5px] leading-[17px] text-foreground/80 {link2
									? 'cursor-pointer underline decoration-primary/70 decoration-dotted underline-offset-[3px] hover:decoration-solid'
									: ''}"
							>
								{line2}
							</div>
						{/if}
						{#if line3}
							<div class="truncate text-[12px] leading-[16px] text-muted-foreground">{line3}</div>
						{/if}
						{#if showBar}
							<div class="mt-1.5 flex items-center gap-2">
								<span class="shrink-0 font-mono text-[10.5px] leading-none text-muted-foreground">
									{formatClock(position)}
								</span>
								<div class="h-1 flex-1 overflow-hidden rounded-full bg-foreground/12">
									<div
										class="h-full rounded-full bg-primary"
										style:width="{pct}%"
									></div>
								</div>
								<span class="shrink-0 font-mono text-[10.5px] leading-none text-muted-foreground">
									{formatClock(duration)}
								</span>
							</div>
						{/if}
					</div>
				</div>
			{/if}

			{#if buttons.length && !cfg.hide_details}
				<div class="mt-3 flex flex-col gap-1.5">
					<!-- Unkeyed: both slots can hold the same choice, and two identical keys throw. -->
					{#each buttons as kind}
						<div
							class="cursor-pointer rounded-xl border border-border/50 bg-foreground/[0.06] px-3 py-1.5 text-center text-[12.5px] leading-4 font-medium text-foreground transition-colors hover:bg-foreground/[0.12]"
						>
							{BUTTON_LABELS[kind]}
						</div>
					{/each}
				</div>
			{/if}
		</div>
	</div>
</div>

{#if offAir}
	<div class="mt-3 flex items-start gap-2 rounded-xl border border-border/50 bg-foreground/[0.04] px-3 py-2.5 text-xs leading-relaxed text-muted-foreground">
		<span class="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-muted-foreground/60"></span>
		<p>{enabled ? t('settings.discord.preview_paused') : t('settings.discord.off_notice')}</p>
	</div>
{/if}

<style>
	@keyframes dcEq {
		0%,
		100% {
			transform: scaleY(0.35);
		}
		50% {
			transform: scaleY(1);
		}
	}

	.dc-eq {
		width: 2px;
		height: 10px;
		border-radius: 9999px;
		background-color: var(--primary);
		transform-origin: bottom;
	}

	.dc-eq-1 {
		animation: dcEq 0.75s ease-in-out infinite;
	}

	.dc-eq-2 {
		animation: dcEq 0.55s ease-in-out infinite 0.15s;
	}

	.dc-eq-3 {
		animation: dcEq 0.68s ease-in-out infinite 0.3s;
	}

	@media (prefers-reduced-motion: reduce) {
		.dc-eq {
			animation: none !important;
		}
	}
</style>
