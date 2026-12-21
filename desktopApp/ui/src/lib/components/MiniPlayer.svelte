<script lang="ts">
	// The whole UI of the mini-player window (Rust `mini.rs`). It is the same SPA as the main
	// window — the root layout picks this instead of the app chrome when the window label is
	// `mini` — so it reads the same `playback` store and calls the same commands. Nothing here is
	// mini-specific state.
	//
	// The window is undecorated and transparent, so this component *is* the window: it paints the
	// rounded card, and `data-tauri-drag-region="deep"` makes every part of it a drag handle
	// except the controls (Tauri's drag script stops at buttons and inputs on its own).
	//
	// Two layouts, full (560x180) and compact (320x88, #301). Which one is the window's width:
	// Rust sizes the window and remembers the choice, so the mode has exactly one copy.
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		PreviousIcon,
		NextIcon,
		PlayIcon,
		PauseIcon,
		ShuffleIcon,
		RepeatIcon,
		RepeatOne01Icon,
		FavouriteIcon,
		MaximizeScreenIcon,
		Mic01Icon,
		VolumeHighIcon,
		VolumeMute02Icon,
		MinimizeIcon,
		ArrowExpand01Icon,
		GoBackward15SecIcon,
		GoForward15SecIcon
	} from '@hugeicons/core-free-icons';
	import LogoMark from './LogoMark.svelte';
	import CookiePlayButton from './CookiePlayButton.svelte';
	import PlayerSeekbar from './PlayerSeekbar.svelte';
	import PlayerBackdrop from './PlayerBackdrop.svelte';
	import { appearance } from '$lib/theme.svelte';
	import { fade } from 'svelte/transition';
	import { cubicOut } from 'svelte/easing';
	import * as api from '$lib/api';
	import {
		playback,
		commitVolume,
		cycleRepeat,
		dragVolume,
		SKIP_SECS,
		skipBy,
		toggleMute,
		toggleNowPlayingLike,
		wheelVolume
	} from '$lib/player.svelte';
	import { thumb } from '$lib/thumb';
	import SyncedLyricsView from './SyncedLyricsView.svelte';
	import Marquee from './Marquee.svelte';
	import { t } from '$lib/i18n.svelte';
	import LiveBadge from './LiveBadge.svelte';

	// Which of the two the right column is showing. Local, and reset when the widget is destroyed:
	// nothing here is worth persisting. The queue is the default because it is the cheaper view —
	// lyrics only fetch (and run the karaoke clock) while this is 'lyrics'.
	let tab = $state<'queue' | 'lyrics'>('queue');

	const now = $derived(playback.now);
	const shuffleOn = $derived(playback.queue.shuffle ?? false);
	const repeat = $derived(playback.queue.repeat ?? 'off');
	// A podcast episode (#500): the full layout's shuffle and repeat become the 15-second skips.
	// No speed here, there is no room for its menu; the main window has it.
	const episode = $derived(!!playback.now?.isEpisode);
	// A local file has no service identity, so there is nothing to like (see api.isLocalId).
	const likeable = $derived(!!now && !api.isLocalId(now.videoId));

	// Zoom never applies to this window, so CSS pixels are the logical size Rust set: 560 or 320.
	let width = $state(window.innerWidth);
	let hasResized = $state(false);
	const compact = $derived(width < 440);
	// A failed resize leaves the window, and so the layout, as it was: nothing to roll back.
	const setCompact = (on: boolean) => {
		hasResized = true;
		api.setMiniCompact(on).catch(() => {});
	};
	// The compact widget's position line. Clamped: a position tick can land past a stale duration.
	const progress = $derived(
		playback.duration ? Math.min(1, playback.position / playback.duration) : 0
	);

	// Three fit; the fourth is rendered on purpose and clipped by the list's mask, so the queue
	// reads as continuing rather than ending at whatever happens to fit. Real queue indices so a
	// click can jump to them.
	const upcoming = $derived.by(() => {
		const { items, currentIndex } = playback.queue;
		return items
			.slice(currentIndex + 1, currentIndex + 5)
			.map((item, k) => ({ item, index: currentIndex + 1 + k }));
	});

	// Every plain icon button. Fixed circular pills with subtle surface + border, matching the rest of the UI.
	const artBtn =
		'flex size-7 shrink-0 cursor-pointer items-center justify-center rounded-full border border-transparent bg-black/35 text-white/85 backdrop-blur-md hover:bg-white/20 hover:text-white';
	const panelBtn =
		'flex size-7 shrink-0 cursor-pointer items-center justify-center rounded-full border border-transparent bg-foreground/6 hover:border-transparent hover:bg-foreground/12';

	// Volume: the slider is revealed by hovering the control, and stays out for as long as it is
	// being dragged. Hover alone can't say the second part — the strip is 24px tall, so a pointer
	// that wanders off it mid-drag would collapse the slider under its own thumb.
	let volHover = $state(false);
	let volDragging = $state(false);
	const volOpen = $derived(volHover || volDragging);

	// Pop the thumb once when liking (not when clearing it), same as the player bar.
	let justLiked = $state(false);
	function toggleLike() {
		if (!playback.liked) justLiked = true;
		toggleNowPlayingLike();
	}

	// Seek: hold the dragged value locally so incoming position ticks can't yank the thumb out
	// from under the pointer; only invoke the seek on release.
	let seekDrag = $state<number | null>(null);
	// Match the main player's tempo-adjusted timeline; retain track seconds for mpv seeks.
	const shownPosition = $derived((seekDrag ?? playback.position) / playback.speed);
	const shownDuration = $derived(playback.duration / playback.speed);

	function onSeekInput(e: Event) {
		seekDrag = Number((e.target as HTMLInputElement).value) * playback.speed;
	}
	function onSeekCommit(e: Event) {
		const v = Number((e.target as HTMLInputElement).value) * playback.speed;
		playback.position = v;
		seekDrag = null;
		api.seek(v);
	}
</script>

<!-- On the window, not the slider: a range drag that ends with the pointer somewhere else never
     delivers pointerup to the input, and the slider would stay out for good. -->
<svelte:window bind:innerWidth={width} onpointerup={() => (volDragging = false)} />

<!-- h-screen/w-screen: the window has no chrome, so this fills it exactly and rounds its corners
     (the compositor can't round an undecorated window for us — same trick as the main window). -->
<div
	data-tauri-drag-region="deep"
	data-mini-player
	class="group relative flex h-screen w-screen select-none overflow-hidden rounded-2xl text-foreground transition-[background-color,border-color] duration-200"
	style="border-radius: calc(var(--radius) * 2.33);"
>
	<!-- MiniPlayer background layer (`appearance.miniPlayerStyle`) -->
	{#if appearance.miniPlayerStyle === 'live_mesh' || appearance.miniPlayerStyle === 'glow_animated'}
		<PlayerBackdrop
			coverUrl={thumb(now?.thumbnail, 120)}
			motion={appearance.miniPlayerStyle === 'glow_animated' || appearance.ambientMotion}
		/>
	{:else if appearance.miniPlayerStyle === 'blur' && now?.thumbnail}
		{#key now.videoId}
			<img
				src={thumb(now.thumbnail, 120)}
				alt=""
				in:fade={{ duration: appearance.reduceBackdropMotion ? 0 : Math.min(400, appearance.backdropCrossfadeMs) }}
				class="pointer-events-none absolute inset-0 h-full w-full scale-125 object-cover opacity-35 blur-2xl"
			/>
		{/key}
	{:else if appearance.miniPlayerStyle === 'gradient'}
		<div
			class="pointer-events-none absolute inset-0 opacity-35"
			style="background: linear-gradient(135deg, var(--primary) 0%, transparent 75%);"
			aria-hidden="true"
		></div>
	{:else}
		<div
			class="pointer-events-none absolute -left-10 -top-10 h-44 w-44 rounded-full opacity-20 blur-3xl"
			style="background-color: var(--primary);"
			aria-hidden="true"
		></div>
	{/if}
	{#if compact}
		<!-- Compact: clean framed artwork with soft ambient wash, modern pill controls, and inset rounded progress track. -->
		{#if appearance.miniPlayerStyle === 'default' && now?.thumbnail}
			{#key now.videoId}
				<img
					src={thumb(now.thumbnail, 480)}
					alt=""
					in:fade={{ duration: appearance.reduceBackdropMotion ? 0 : 300 }}
					class="pointer-events-none absolute inset-0 h-full w-full scale-125 object-cover opacity-18 blur-2xl"
				/>
			{/key}
		{/if}

		<button
			data-circle
			class="absolute right-2 top-2 z-10 flex size-6 cursor-pointer items-center justify-center rounded-full border border-transparent bg-foreground/6 text-muted-foreground hover:bg-foreground/12 hover:text-foreground"
			onpointerdown={(e) => {
				if (e.button === 0) {
					e.preventDefault();
					setCompact(false);
				}
			}}
			onclick={(e) => {
				if (e.detail === 0) setCompact(false);
			}}
			title={t('player.mini_expand')}
			aria-label={t('player.mini_expand')}
		>
			<HugeiconsIcon icon={ArrowExpand01Icon} class="h-3.5 w-3.5" />
		</button>

		<div
			in:fade={{ duration: hasResized ? 140 : 0, easing: cubicOut }}
			class="relative flex min-w-0 flex-1 items-center gap-3 px-3 pb-2.5 pt-2"
		>
			<!-- Framed album artwork -->
			<div class="relative size-14 shrink-0 overflow-hidden rounded-xl border border-transparent bg-muted shadow-md">
				{#key now?.videoId}
					{#if now?.thumbnail}
						<img
							src={thumb(now.thumbnail, 240)}
							alt=""
							in:fade={{ duration: 250 }}
							class="h-full w-full object-cover"
						/>
					{:else}
						<div class="flex h-full w-full items-center justify-center text-muted-foreground/30">
							<LogoMark class="size-7" />
						</div>
					{/if}
				{/key}
			</div>

			<div class="flex min-w-0 flex-1 flex-col justify-center">
				<!-- mr-7 keeps the title clear of the expand button. -->
				<Marquee
					text={now?.title ?? t('player.not_playing')}
					class="mr-7 font-heading text-sm font-bold leading-tight tracking-tight"
				/>
				<Marquee text={now?.artists ?? ''} class="text-xs leading-snug text-muted-foreground" />
				<div class="mt-1 flex items-center gap-1.5">
					<button data-circle class={panelBtn} onclick={() => api.prevTrack()} aria-label={t('a11y.previous')}>
						<HugeiconsIcon icon={PreviousIcon} class="h-4 w-4" />
					</button>
					<CookiePlayButton
						size="sm"
						playing={!playback.paused}
						onclick={() => {
							playback.paused = !playback.paused;
							api.togglePause().catch(() => {});
						}}
						label={playback.paused ? t('player.play') : t('player.pause')}
					/>
					<button data-circle class={panelBtn} onclick={() => api.nextTrack()} aria-label={t('a11y.next')}>
						<HugeiconsIcon icon={NextIcon} class="h-4 w-4" />
					</button>
					{#if likeable}
						<button
							data-circle
							class="{panelBtn} ml-auto text-muted-foreground"
							onclick={toggleLike}
							aria-label={playback.liked ? t('player.remove_from_liked') : t('player.save_to_liked')}
						>
							<span
								class="flex"
								class:animate-heart-pop={justLiked}
								onanimationend={() => (justLiked = false)}
							>
								<HugeiconsIcon
									icon={FavouriteIcon}
									class="h-4 w-4 {playback.liked ? 'fill-current text-primary' : ''}"
								/>
							</span>
						</button>
					{/if}
				</div>
			</div>
		</div>

		<!-- Inset rounded progress track so it never clips against the rounded card corners. -->
		{#if !now?.live}
			<div class="pointer-events-none absolute inset-x-3 bottom-1.5 h-[3px] overflow-hidden rounded-full bg-foreground/10">
				<div
					class="h-full w-full origin-left rounded-full bg-primary"
					style="transform:scaleX({progress})"
				></div>
			</div>
		{/if}
	{:else}
		<!-- Cover art under the left half, masked so it dissolves into the card instead of ending on a
		     seam. Keyed so a track change cross-fades. -->
		{#if appearance.miniPlayerStyle === 'default'}
			{#key now?.videoId}
				{#if now?.thumbnail}
					<img
						src={thumb(now.thumbnail, 480)}
						alt=""
						in:fade={{ duration: appearance.reduceBackdropMotion ? 0 : 300 }}
						class="pointer-events-none absolute inset-y-0 left-0 h-full w-[56%] object-cover"
						style="mask-image:linear-gradient(to right,#000 0,#000 70%,transparent 100%);-webkit-mask-image:linear-gradient(to right,#000 0,#000 70%,transparent 100%)"
					/>
				{/if}
			{/key}
		{/if}
		<!-- Enough shade to keep white text readable over a bright cover, following the same fade so it
		     never draws an edge of its own. The art stays plainly visible under it. -->
		<div
			class="pointer-events-none absolute inset-y-0 left-0 w-[56%]"
			style="background:linear-gradient(to right,rgb(0 0 0/0.72) 0%,rgb(0 0 0/0.58) 70%,rgb(0 0 0/0) 100%)"
		></div>

		<!-- Back to the app. Hidden until the pointer is over the widget: it is not part of the design,
		     it is the way out of it. The tray icon does the same thing. The command destroys this very
		     window, so its reply lands nowhere — the rejection is swallowed rather than left dangling.
		     Compact has no shade over its cover, so the button brings its own. -->
		<button
			class="absolute left-2.5 top-2.5 z-10 flex size-7 cursor-pointer items-center justify-center rounded-full border border-transparent bg-black/35 text-white/75 opacity-0 backdrop-blur-md hover:bg-white/20 hover:text-white focus-visible:shown group-hover:shown"
			onpointerdown={(e) => {
				if (e.button === 0) {
					e.preventDefault();
					api.closeMini().catch(() => {});
				}
			}}
			onclick={(e) => {
				if (e.detail === 0) api.closeMini().catch(() => {});
			}}
			title={t('common.back')}
			aria-label={t('common.back')}
		>
			<HugeiconsIcon icon={MaximizeScreenIcon} class="h-3.5 w-3.5" />
		</button>

		<!-- Left: what's playing, over the art. -->
		<div
			in:fade={{ duration: hasResized ? 140 : 0, easing: cubicOut }}
			class="relative flex min-w-0 flex-1 flex-col justify-between p-3.5 pl-4"
		>
			<div class="flex items-center justify-end gap-0.5">
				<!-- Volume. The slider sits *in flow* to the left of its icon and grows from zero width:
				     the row is right-aligned, so it expands into the empty space on its left and the
				     like button never moves. In flow, and with no gap, so the wrapper's own box covers both —
				     absolute-positioned with a margin, the pointer left the hover target on its way to
				     the slider and the slider collapsed before it got there. -->
				<div
					class="flex items-center"
					role="group"
					aria-label={t('a11y.volume')}
					onpointerenter={() => (volHover = true)}
					onpointerleave={() => (volHover = false)}
				>
					<!-- min-w-0: a flex item defaults to min-width:auto, and a range input's intrinsic
					     width is not zero, so without it the slider never actually collapses. -->
					<input
						type="range"
						class="range on-art min-w-0 transition-[width,opacity] duration-150 {volOpen
							? 'w-20 opacity-100'
							: 'w-0 opacity-0'}"
						style="--pct:{playback.volume}%"
						min="0"
						max="100"
						value={playback.volume}
						onpointerdown={() => (volDragging = true)}
						oninput={(e) => dragVolume(Number(e.currentTarget.value))}
						onchange={(e) => commitVolume(Number(e.currentTarget.value))}
						onwheel={wheelVolume}
						aria-label={t('a11y.volume')}
					/>
					<button
						class={artBtn}
						onclick={toggleMute}
						aria-label={playback.volume === 0 ? t('player.unmute') : t('player.mute')}
					>
						<!-- icon swap via altIcon/showAlt — `icon` is frozen at mount -->
						<HugeiconsIcon
							icon={VolumeHighIcon}
							altIcon={VolumeMute02Icon}
							showAlt={playback.volume === 0}
							class="h-4 w-4"
						/>
					</button>
				</div>
				<!-- Between volume and the like button, never left of volume: the slider grows leftwards out
				     of the volume icon, so everything to its right holds still while it is out. -->
				<button
					class={artBtn}
					onpointerdown={(e) => {
						if (e.button === 0) {
							e.preventDefault();
							setCompact(true);
						}
					}}
					onclick={(e) => {
						if (e.detail === 0) setCompact(true);
					}}
					title={t('player.mini_shrink')}
					aria-label={t('player.mini_shrink')}
				>
					<HugeiconsIcon icon={MinimizeIcon} class="h-4 w-4" />
				</button>
				{#if likeable}
					<button
						class={artBtn}
						onclick={toggleLike}
						aria-label={playback.liked ? t('player.remove_from_liked') : t('player.save_to_liked')}
					>
						<span
							class="flex"
							class:animate-heart-pop={justLiked}
							onanimationend={() => (justLiked = false)}
						>
							<!-- fill-current + text-primary is the same "liked" treatment the player bar uses. -->
							<HugeiconsIcon
								icon={FavouriteIcon}
								class="h-4 w-4 {playback.liked ? 'fill-current text-primary' : ''}"
							/>
						</span>
					</button>
				{/if}
			</div>

			<div class="min-w-0 [text-shadow:0_1px_4px_rgb(0_0_0/0.7)]">
				<Marquee
					text={now?.title ?? t('player.not_playing')}
					class="font-heading text-[0.95rem] font-semibold leading-tight text-white"
				/>
				<div class="flex min-w-0 items-center gap-1.5">
					<Marquee text={now?.artists ?? ''} class="min-w-0 flex-1 text-xs leading-snug text-white/75" />
					{#if appearance.showCodecOnPlayer && now?.codec}
						<span class="shrink-0 rounded border border-transparent bg-white/10 px-1 py-px font-mono text-[9px] font-bold uppercase text-white/80">
							{now.codec}
						</span>
					{/if}
				</div>
			</div>

			<div class="flex items-center gap-2">
				<button data-circle class={artBtn} onclick={() => api.prevTrack()} aria-label={t('a11y.previous')}>
					<HugeiconsIcon icon={PreviousIcon} class="h-4 w-4" />
				</button>
				{#if now?.live}
					<div class="flex h-4 min-w-0 flex-1 items-center justify-center">
						<LiveBadge onArt />
					</div>
				{:else}
					<div class="relative flex min-w-0 flex-1 items-center">
						<PlayerSeekbar
							compact
							value={shownPosition}
							max={shownDuration || 0}
							oninput={(val) => {
								const target = val * playback.speed;
								seekDrag = target;
								if (now?.live) playback.position = target;
							}}
							onchange={(val) => {
								const v = val * playback.speed;
								playback.position = v;
								seekDrag = null;
								api.seek(v);
							}}
							ariaLabel={t('a11y.seek')}
						/>
					</div>
				{/if}
				<button data-circle class={artBtn} onclick={() => api.nextTrack()} aria-label={t('a11y.next')}>
					<HugeiconsIcon icon={NextIcon} class="h-4 w-4" />
				</button>
			</div>
		</div>

		<!-- Right: what's next, and the transport. -->
		<div class="relative flex w-64 shrink-0 flex-col gap-2 py-3 pl-1 pr-3">
			<!-- Takes whatever height is left above the controls, and the fourth row runs past that edge
			     and dissolves into it: the queue should look like it continues, not like it ends at
			     whatever happened to fit. Tuned by eye at 560x180. -->
			{#if tab === 'lyrics'}
				<!-- Faded top and bottom, unlike the queue: the active line is centred, so the lines
				     running off both edges should dissolve the same way. -->
				<div
					class="flex min-h-0 flex-1 flex-col overflow-hidden pl-2"
					style="mask-image:linear-gradient(to bottom,transparent 0,#000 20%,#000 80%,transparent 100%);-webkit-mask-image:linear-gradient(to bottom,transparent 0,#000 20%,#000 80%,transparent 100%)"
				>
					<SyncedLyricsView compact />
				</div>
			{:else}
			<div
				class="flex min-h-0 flex-1 flex-col gap-1.5 overflow-hidden"
				style="mask-image:linear-gradient(to bottom,#000 0,#000 78%,transparent 100%);-webkit-mask-image:linear-gradient(to bottom,#000 0,#000 78%,transparent 100%)"
			>
				{#each upcoming as { item, index } (item.video_id + index)}
					<button
						class="flex shrink-0 cursor-pointer items-center gap-2 rounded-xl border border-transparent bg-foreground/[0.04] px-2 py-1 text-left hover:border-transparent hover:bg-foreground/[0.09]"
						onclick={() => api.playIndex(index)}
						title={item.title}
					>
						{#if item.thumbnail}
							<img
								src={thumb(item.thumbnail, 64)}
								alt=""
								style="max-width:none"
								class="h-6 w-6 shrink-0 rounded-lg object-cover shadow-2xs"
							/>
						{:else}
							<div
								class="flex h-6 w-6 shrink-0 items-center justify-center rounded-lg bg-muted text-muted-foreground/20"
							>
								<LogoMark class="size-3/4" />
							</div>
						{/if}
						<span class="truncate text-xs font-medium">{item.title}</span>
					</button>
				{:else}
					<p class="px-1.5 py-0.5 text-xs text-muted-foreground">{t('player.empty_queue')}</p>
				{/each}
			</div>
			{/if}

			<!-- The lyrics toggle rides the transport row absolutely rather than in a header of its
			     own: at 180px tall, a row for it would cost the queue a track and a half. -->
			<div class="relative flex shrink-0 items-center justify-center gap-2.5">
				{#if episode}
					<button
						data-circle
						class={panelBtn}
						onclick={() => skipBy(-SKIP_SECS)}
						aria-label={t('player.skip_back', { seconds: SKIP_SECS })}
						title={t('player.skip_back', { seconds: SKIP_SECS })}
					>
						<HugeiconsIcon icon={GoBackward15SecIcon} class="h-4 w-4" />
					</button>
				{:else}
					<button
						data-circle
						class="{panelBtn} {shuffleOn ? 'border-transparent bg-primary/15 text-primary ' : 'text-muted-foreground'}"
						onclick={() => {
							playback.queue.shuffle = !shuffleOn;
							api.toggleShuffle().catch(() => {});
						}}
						aria-label={t('player.shuffle')}
						aria-pressed={shuffleOn}
					>
						<HugeiconsIcon icon={ShuffleIcon} class="h-4 w-4" />
					</button>
				{/if}
				<CookiePlayButton
					size="sm"
					playing={!playback.paused}
					onclick={() => {
						playback.paused = !playback.paused;
						api.togglePause().catch(() => {});
					}}
					label={playback.paused ? t('player.play') : t('player.pause')}
				/>
				{#if episode}
					<button
						data-circle
						class={panelBtn}
						onclick={() => skipBy(SKIP_SECS)}
						aria-label={t('player.skip_forward', { seconds: SKIP_SECS })}
						title={t('player.skip_forward', { seconds: SKIP_SECS })}
					>
						<HugeiconsIcon icon={GoForward15SecIcon} class="h-4 w-4" />
					</button>
				{:else}
					<button
						data-circle
						class="{panelBtn} {repeat !== 'off' ? 'border-transparent bg-primary/15 text-primary ' : 'text-muted-foreground'}"
						onclick={cycleRepeat}
						aria-label={t('player.repeat_state', {
							state: repeat === 'off' ? t('player.repeat_off') : repeat === 'one' ? t('player.repeat_one') : t('player.repeat_all')
						})}
						aria-pressed={repeat !== 'off'}
					>
						<HugeiconsIcon
							icon={RepeatIcon}
							altIcon={RepeatOne01Icon}
							showAlt={repeat === 'one'}
							class="h-4 w-4"
						/>
					</button>
				{/if}
				<button
					data-circle
					class="{panelBtn} absolute right-0 {tab === 'lyrics'
						? 'border-transparent bg-primary/15 text-primary '
						: 'text-muted-foreground'}"
					onclick={() => (tab = tab === 'lyrics' ? 'queue' : 'lyrics')}
					aria-label={tab === 'lyrics' ? t('player.queue') : t('player.lyrics')}
					aria-pressed={tab === 'lyrics'}
				>
					<HugeiconsIcon icon={Mic01Icon} class="h-4 w-4" />
				</button>
			</div>
		</div>
	{/if}
</div>
