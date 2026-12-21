<script lang="ts">
	import './layout.css';
	import favicon from '$lib/assets/favicon.svg';
	import { ModeWatcher, mode } from 'mode-watcher';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import {
		CheckmarkCircle02Icon,
		AlertCircleIcon,
		InformationCircleIcon,
		Cancel01Icon
	} from '@hugeicons/core-free-icons';
	import { browser } from '$app/environment';
	import { afterNavigate } from '$app/navigation';
	import { cancelRestore, restoreTo } from '$lib/scrollrestore';
	import { onMount, tick } from 'svelte';
	if (browser) {
		window.addEventListener('error', (e) => {
			if (e.message?.includes('ResizeObserver loop')) {
				e.stopImmediatePropagation();
				e.preventDefault();
			}
		});
	}
	import { getCurrentWindow } from '$lib/ipc';
	import { fade, fly } from 'svelte/transition';
	import { ms, cubicOut, DURATION } from '$lib/motion';
	import {
		appearance,
		applyArtworkAccent,
		prewarmArtworkAccent,
		refreshArtworkAccent,
		initTheme
	} from '$lib/theme.svelte';
	import { loadAppIcon } from '$lib/appicon.svelte';
	import { thumb } from '$lib/thumb';
	import { t } from '$lib/i18n.svelte';
	import { blockForeignDrag, dragScroll } from '$lib/dnd';
	import { notePress, skipSelectClick, suppressNative } from '$lib/menu';
	import Sidebar from '$lib/components/Sidebar.svelte';
	import Titlebar from '$lib/components/Titlebar.svelte';
	import ResizeBorders from '$lib/components/ResizeBorders.svelte';
	import PlayerBar from '$lib/components/PlayerBar.svelte';
	import SidePanels from '$lib/components/SidePanels.svelte';
	import AddToPlaylist from '$lib/components/AddToPlaylist.svelte';
	import NewPlaylistDialog from '$lib/components/NewPlaylistDialog.svelte';
	import TempoPitchDialog from '$lib/components/TempoPitchDialog.svelte';
	import ShareDialog from '$lib/components/ShareDialog.svelte';
	import LinkDialog from '$lib/components/LinkDialog.svelte';
	import ImportDialog from '$lib/components/ImportDialog.svelte';
	import KaraokeSetupDialog from '$lib/components/KaraokeSetupDialog.svelte';
	import { handleImportDrop, initImport } from '$lib/import.svelte';
	import MiniPlayer from '$lib/components/MiniPlayer.svelte';
	import NowPlaying from '$lib/components/NowPlaying.svelte';
	import FullScreen from '$lib/components/FullScreen.svelte';
	import PlayerBackdrop from '$lib/components/PlayerBackdrop.svelte';
	import VideoSurface from '$lib/components/VideoSurface.svelte';
	import { artRoom, prewarmWash } from '$lib/artroom.svelte';
	import CommandPalette from '$lib/components/CommandPalette.svelte';
	import CozyTooltipProvider from '$lib/components/CozyTooltipProvider.svelte';
	import KeyboardShortcuts from '$lib/components/KeyboardShortcuts.svelte';
	import { Button } from '$lib/components/ui/button';
	import { initApp, np, playback, prefs, ui } from '$lib/player.svelte';
	import { isLocalId, setWebviewOpaque } from '$lib/api';
	import { video } from '$lib/video.svelte';
	import { initWin, windowCorners } from '$lib/win.svelte';
	import { initZoom } from '$lib/zoom.svelte';
	import { initShortcuts } from '$lib/shortcuts';
	import { initErrorLog } from '$lib/errlog';
	import { initCacheSync } from '$lib/pagecache';
	import {
		updateState,
		availableMessage,
		installUpdate,
		openDownloadPage,
		checkForUpdatesQuiet,
		QUIET_INTERVAL_MS
	} from '$lib/updater.svelte';

	// SvelteKit's `snapshot` keys a saved scroll to the *history entry*: two visits to the same URL
	// each restore the position they left at, where a URL→scroll Map would collapse both onto the
	// last save. Kit 2.69 reads `.snapshot` off the bound component *instance* (the generated
	// root.svelte does `bind:this`), so it must be exported from this script, not the module. This
	// covers every route that scrolls `<main>` (`$lib/scrollrestore`); /playlist/[id] scrolls its
	// own container and exports a snapshot of its own.
	let scroller = $state<HTMLElement | null>(null);
	export const snapshot = {
		capture: () => (scroller ? scroller.scrollTop : null),
		restore: (y: unknown) => {
			if (!scroller || typeof y !== 'number') return;
			restoreTo(scroller, y);
		}
	};
	afterNavigate((nav) => {
		if (!scroller || !nav.to) return;
		// Kit invokes snapshot.restore after afterNavigate on its own, so back/forward needs
		// nothing here. Direct navigation (a link, the sidebar, a fresh history entry) starts at
		// the top instead.
		if (nav.type === 'popstate') return;
		// A direct navigation mid-restore must kill the settle loop — a link clicked while the
		// previous page's restore was still re-applying would otherwise keep writing y beneath it.
		cancelRestore();
		scroller.scrollTo({ top: 0, behavior: 'instant' });
	});

	let { children } = $props();
	// Queue and lyrics toggle independently and both float over the page rather than docking into
	// it — two docked columns squeezed the content down to an unusable strip. At lg+ they sit side
	// by side over the content; narrower, they stack (see QueuePanel / LyricsPanel).
	// Comments take the lyrics' slot rather than a third column, so the two are exclusive with each
	// other (opening one closes the other) and everything that offsets for "the lyrics panel" counts
	// either as that one slot.
	let queueOpen = $state(false);
	let lyricsOpen = $state(false);
	// When the now-playing view is open, it carries queue and lyrics itself on the view (#62).
	// When closed, queue and lyrics open in the floating side panels drawer over the current page.
	const tabbed = $derived(np.open);
	// Stepping aside hides the panels without closing them, so closing the view brings back
	// whatever was open before it (#365).
	const showQueue = $derived(queueOpen && !tabbed);
	const showLyrics = $derived(lyricsOpen && !tabbed);

	// "Adapt colors to artwork": re-run on every track change and on the toggle itself. The 120px
	// cover is the one the player bar has already loaded, so this costs no extra request. A Matugen
	// palette owns every colour while it's on, so the artwork stands down.
	const artworkTint = $derived(appearance.artworkAccent && !appearance.matugen);
	$effect(() => {
		applyArtworkAccent(artworkTint ? thumb(playback.now?.thumbnail, 120) : null);
	});
	// The accent is banded against the active theme (a cover's colour that reads on a light page is
	// mud on a dark one, #137), so flipping light/dark has to re-derive it from the same cover.
	$effect(() => {
		refreshArtworkAccent(mode.current === 'dark');
	});
	// Same colour, one track early. Reading it off the queue instead of the track change means the
	// palette starts moving on the frame the artwork swaps, not after a fetch and a decode.
	$effect(() => {
		if (!artworkTint && !appearance.artworkBackground) return;
		const q = playback.queue;
		const nextIdx =
			q.currentIndex + 1 < q.items.length
				? q.currentIndex + 1
				: q.repeat === 'all' && q.items.length > 1
					? 0
					: -1;
		const nextThumb = nextIdx >= 0 ? q.items[nextIdx]?.thumbnail : undefined;
		if (artworkTint) prewarmArtworkAccent(thumb(nextThumb, 120));
		if (appearance.artworkBackground && !isMini) prewarmWash(thumb(nextThumb, 400));
	});

	// The mini player runs this same SPA in a second window (Rust `mini.rs`), so the window label is
	// what tells the two apart: `mini` gets the widget instead of the app chrome, and none of the
	// routes below it are ever rendered. Constant for the window's lifetime.
	const isMini = browser && getCurrentWindow().label === 'mini';

	// Pre-warm the room wash and palette for Now Playing as soon as a track is playing.
	// This ensures that even on the very first time Now Playing is opened, all blur washes
	// and room gradients are already baked in cache and GPU-ready, eliminating first-time hitching.
	artRoom(() => !isMini && !!playback.now);

	// Linux: the webview keeps an alpha channel so the desktop shows where the page paints nothing,
	// and GTK pays for that channel on every frame (lib.rs `set_webview_opaque`, 3.2 ms a frame
	// against 1.1). The page only leaves pixels empty at the corners it rounds and in the box mpv
	// draws a music video under, so the channel goes while neither is up: maximized, full screen mode,
	// a system frame. Going back is not awaited: when the window un-maximizes, its corners are
	// black for the frame or two the call takes to land.
	$effect(() => {
		if (isMini) return;
		setWebviewOpaque(windowCorners() === '' && !video.hole).catch(() => {});
	});

	// If playback stops or queue runs out while full screen is open, reset state so window borders and titlebar aren't stuck
	$effect(() => {
		if (!playback.now && ui.fullScreenOpen) {
			ui.fullScreenOpen = false;
		}
	});

	// Apply the saved accent color before the first paint (ssr=false → nothing renders until now).
	if (browser) initTheme();
	// The custom app icon (#173) is a file on disk, so the titlebar has to ask Rust for it.
	if (browser) loadAppIcon();

	// Wire the Tauri event bridge once for the whole app; teardown on destroy. Check for an update
	// on every app open (silent unless one exists).
	onMount(() => {
		// Before the mini-window bail-out: both windows run this SPA and both can throw.
		initErrorLog();
		if (isMini) {
			// The widget gets the transport keys too. No zoom: it is a fixed-size card.
			const teardownMiniApp = initApp(true);
			const teardownMiniKeys = initShortcuts(true);
			return () => {
				teardownMiniApp();
				teardownMiniKeys();
			};
		}
		// First: it reveals the window (see initWin).
		const teardownWin = initWin();
		checkForUpdatesQuiet();
		// Repeat while the app stays open: ✕ hides to tray by default, so this component can stay
		// mounted for days and a mount-only check would never see a release published in between.
		const updateTimer = setInterval(checkForUpdatesQuiet, QUIET_INTERVAL_MS);
		const teardownApp = initApp();
		const teardownZoom = initZoom();
		const teardownShortcuts = initShortcuts();
		const teardownCacheSync = initCacheSync();
		initImport();
		tick().then(() => {
			requestAnimationFrame(() => {
				(window as unknown as { __dismissChorusSplash?: () => void }).__dismissChorusSplash?.();
			});
		});
		return () => {
			clearInterval(updateTimer);
			teardownCacheSync();
			teardownApp();
			teardownWin();
			teardownZoom();
			teardownShortcuts();
		};
	});
</script>

<!-- oncontextmenu: the app's own menus handle their right-click and stop the event, so anything
     that reaches the window is a place where WebKit would have offered back / reload / inspect.
     Text fields and selections keep the native menu (see `suppressNative`). A click that ends a
     drag-select reaches nothing (`skipSelectClick`, #262). -->
<!-- A Spotify export, CSV or link dropped anywhere opens the import (#375); anything else foreign is
     refused as before. -->
<svelte:window
	ondragover={blockForeignDrag}
	ondrop={(e) => handleImportDrop(e) || blockForeignDrag(e)}
	oncontextmenu={suppressNative}
	onpointerdowncapture={notePress}
	onclickcapture={skipSelectClick}
/>

<svelte:head><link rel="icon" type="image/svg+xml" href={favicon} /><link rel="icon" type="image/png" sizes="32x32" href="/favicon.png" /></svelte:head>
<ModeWatcher disableTransitions={false} />
<CozyTooltipProvider />

<!-- The mini player is the whole window when it is the window: no titlebar, no sidebar, no routes,
     and no toasts (a banner would cover most of a 560x180 widget). -->
{#if isMini}
	<MiniPlayer />
{:else}
	<!-- The window itself is transparent; this root paints the background and, when not maximized,
	     rounds the corners (the compositor can't round an undecorated window for us on Linux).
	     Full screen mode counts as maximized here: it is fullscreen, and rounding it clips the corners
	     of a view that is meant to reach every edge (#139). With a system frame (win.chrome), or on
	     Windows 11, the compositor rounds for us, so ours would only fight it (#504).
	     Invisible while full screen mode shows mpv's picture: full screen is transparent over the hole, and
	     the titlebar, sidebar or player bar under it would paint over the video. -->
	<div
		data-app-shell
		data-video-hole={video.hole ? '' : undefined}
		class="relative flex h-[100dvh] max-h-[100dvh] w-full flex-col overflow-hidden text-foreground {video.hole
			? ''
			: 'bg-background'} {windowCorners()} {ui.fullScreenOpen && video.hole ? 'invisible' : ''}"
	>
		{#if video.hole}
			<!-- Linux: mpv draws the music video underneath the page (nativevideo.rs), so the page
			     paints its background everywhere except the picture's box: a spread shadow, not a
			     blur, so it costs one static paint. At -z-10 it sits under everything else, and the
			     root's own background and <main> step aside while it is up (both paint the box). -->
			<div
				aria-hidden="true"
				class="pointer-events-none visible absolute -z-10 rounded-2xl"
				style="left:{video.hole.x}px;top:{video.hole.y}px;width:{video.hole.w}px;height:{video.hole
					.h}px;box-shadow:0 0 0 100vmax var(--background)"
			></div>
		{/if}
		<ResizeBorders />
		{#if np.open && playback.now && appearance.artworkBackground && !video.hole}
			<div class="pointer-events-none absolute inset-0 z-[15]" aria-hidden="true">
				<PlayerBackdrop
					coverUrl={thumb(playback.now?.thumbnail, 120)}
					motion={appearance.ambientMotion}
					overlayOpen={false}
				/>
			</div>
		{/if}
		<Titlebar />
		<!-- relative: the queue and lyrics panels are absolute overlays inside it (see QueuePanel). -->
		<div class="relative flex min-h-0 flex-1 overflow-hidden">
			<Sidebar />
			<!-- dragScroll: dragging a card up to home's Shortcuts grid has to be possible from anywhere in
			     the feed, so aiming at the top edge scrolls this container while the drag is in flight. -->
			<main
				data-app-main
				class="min-w-0 flex-1 overflow-y-auto {video.hole ? 'invisible pointer-events-none' : ''}"
				bind:this={scroller}
				{@attach dragScroll}
			>
				<!-- Remount the current page on a refresh (titlebar button / F5), which drops the browse cache first. -->
				{#key ui.epoch}
					{@render children()}
				{/key}
			</main>
			<!-- Always mounted, unlike the player view below it: it owns the one <video> element, which
			     has to keep playing while the view is closed. It renders nothing but a zero-sized
			     parking container until the view borrows the picture. Not on Linux, where mpv draws the
			     picture itself (prefs.nativeVideo). -->
			{#if !prefs.nativeVideo}<VideoSurface />{/if}
			<!-- Unified Side Panels (persistent so Lyrics & Queue open/close instantaneously) -->
			<SidePanels
				lyricsOpen={showLyrics}
				queueOpen={showQueue}
				onCloseLyrics={() => (lyricsOpen = false)}
				onCloseQueue={() => (queueOpen = false)}
			/>
			{#if np.open && playback.now}
				<NowPlaying
					queueOpen={showQueue}
					lyricsOpen={showLyrics}
					onLyrics={() => (lyricsOpen = true)}
				/>
			{/if}
		</div>
		{#if playback.now}
			<!-- Smooth fade without transform offset so the dock never freezes clipped or off-screen. -->
			<div class="relative z-30 shrink-0" transition:fade={{ duration: ms(DURATION.fast) }}>
				<PlayerBar
					onToggleQueue={() => (tabbed ? (np.tab = 'queue') : (queueOpen = !queueOpen))}
					queueOpen={tabbed ? np.tab === 'queue' : queueOpen}
					onToggleLyrics={() => {
						if (tabbed) np.tab = 'lyrics';
						else {
							lyricsOpen = !lyricsOpen;
						}
					}}
					lyricsOpen={tabbed ? np.tab === 'lyrics' : lyricsOpen}
				/>
			</div>
		{/if}
	</div>

	<!-- Full screen mode covers everything, titlebar included, and puts the window in fullscreen for as
	     long as it is mounted. Nothing playing means nothing to show, and that guard is also what
	     closes it (and leaves fullscreen) when the queue runs out. -->
	{#if playback.now}<FullScreen open={ui.fullScreenOpen} />{/if}

	<CommandPalette />
	<KeyboardShortcuts />
	<AddToPlaylist />
	<NewPlaylistDialog />
	<ShareDialog />
	<TempoPitchDialog bind:open={ui.tempoPitchOpen} />
	<LinkDialog />
	<ImportDialog />
	<KaraokeSetupDialog />

	<!-- The two notification banners below run at z-[100]. Dialogs and menus sit at z-50 and portal to
	     <body>, so a z-50 banner loses the tie on DOM order and hides behind an open modal. The update
	     banner also needs pointer-events-auto: an open dialog sets `pointer-events: none` on <body>,
	     so without it the banner shows above the modal but its buttons can't be clicked.
	     Both are centred by a full-width flex row, never left-1/2 + -translate-x-1/2: an odd width
	     makes that a half-pixel offset and WebKitGTK resamples the layer, so the text goes soft
	     (the dialog fix in #75). -->
	{#if updateState.available}
		<div
			transition:fly={{ y: 12, duration: ms(DURATION.normal), easing: cubicOut }}
			class="pointer-events-none fixed inset-x-0 bottom-24 z-[100] flex justify-center px-4"
		>
			<div
				class="pointer-events-auto flex items-center gap-3 rounded-lg border bg-card px-4 py-2 text-sm shadow-lg"
			>
				<span>{availableMessage(updateState.available)}</span>
				{#if updateState.canInstall}
					<Button size="sm" onclick={installUpdate} disabled={updateState.installing}>
						{updateState.installing ? t('common.loading') : t('settings.about.install_update')}
					</Button>
				{:else}
					<!-- Packaged build (.rpm, AUR): the updater can only rewrite an AppImage, so send them
					     to the releases page and let their package manager do it. -->
					<Button size="sm" onclick={openDownloadPage}>{t('settings.about.download_page')}</Button>
				{/if}
				{#if !updateState.installing}
					<Button
						variant="ghost"
						size="icon-sm"
						class="-mr-2 text-muted-foreground hover:text-foreground"
						aria-label={t('common.close')}
						onclick={() => (updateState.available = null)}
					>
						<HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} />
					</Button>
				{/if}
			</div>
		</div>
	{/if}

	{#if ui.toast}
		{@const t = ui.toast}
		{#key t.msg + ':' + t.kind}
			<div
				transition:fly={{ y: 12, duration: ms(DURATION.normal), easing: cubicOut }}
				class="pointer-events-none fixed inset-x-0 bottom-40 z-[100] flex justify-center px-4"
			>
				<div
					class="pointer-events-auto flex items-center gap-2 rounded-lg border bg-card px-4 py-2 text-sm shadow-lg"
				>
					<!-- Three branches instead of a ternary on `icon`: HugeiconsIcon freezes `icon` at mount, so a
					     new toast replacing a visible one would keep the old glyph. -->
					{#if t.kind === 'success'}
						<HugeiconsIcon icon={CheckmarkCircle02Icon} class="h-4 w-4 shrink-0 text-primary" />
					{:else if t.kind === 'error'}
						<HugeiconsIcon icon={AlertCircleIcon} class="h-4 w-4 shrink-0 text-destructive" />
					{:else}
						<HugeiconsIcon
							icon={InformationCircleIcon}
							class="h-4 w-4 shrink-0 text-muted-foreground"
						/>
					{/if}
					{t.msg}
				</div>
			</div>
		{/key}
	{/if}
{/if}
