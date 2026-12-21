<script lang="ts">
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import { appearance } from '$lib/theme.svelte';
	import {
		Download04Icon,
		DriveIcon,
		FavouriteIcon,
		Playlist02Icon,
		RefreshIcon,
		UserSharingIcon
	} from '@hugeicons/core-free-icons';

	interface QuickCard {
		id: string;
		title: string;
		subtitle: string;
		gradientStart: string;
		gradientEnd: string;
		icon: typeof FavouriteIcon;
		motif: 'heart' | 'rings' | 'stack' | 'waves' | 'bars';
		onclick: () => void;
	}

	let {
		onSelectTab
	}: {
		onSelectTab: (tab: string) => void;
	} = $props();

	const cards: QuickCard[] = [
		{
			id: 'liked',
			title: 'Liked Songs',
			subtitle: 'Your favorites',
			gradientStart: '#D81B60',
			gradientEnd: '#FF5252',
			icon: FavouriteIcon,
			motif: 'heart',
			onclick: () => onSelectTab('songs')
		},
		{
			id: 'downloaded',
			title: 'Offline',
			subtitle: 'Saved on device',
			gradientStart: '#00695C',
			gradientEnd: '#00ACC1',
			icon: Download04Icon,
			motif: 'rings',
			onclick: () => onSelectTab('local')
		},
		{
			id: 'exported',
			title: 'Exported',
			subtitle: 'Exported tracks',
			gradientStart: '#3949AB',
			gradientEnd: '#7E57C2',
			icon: Playlist02Icon,
			motif: 'stack',
			onclick: () => onSelectTab('local')
		},
		{
			id: 'cached',
			title: 'Cached',
			subtitle: 'Quick playback',
			gradientStart: '#E65100',
			gradientEnd: '#FFB300',
			icon: RefreshIcon,
			motif: 'bars',
			onclick: () => onSelectTab('uploads')
		},
		{
			id: 'local',
			title: 'Local Music',
			subtitle: 'Device storage',
			gradientStart: '#1B5E20',
			gradientEnd: '#26A69A',
			icon: DriveIcon,
			motif: 'waves',
			onclick: () => onSelectTab('local')
		},
		{
			id: 'artists',
			title: 'Followed Artists',
			subtitle: 'Subscribed',
			gradientStart: '#880E4F',
			gradientEnd: '#EC407A',
			icon: UserSharingIcon,
			motif: 'rings',
			onclick: () => onSelectTab('artists')
		}
	];
	const visibleCards = $derived(
		cards.filter((c) => {
			if (c.id === 'liked') return appearance.libraryQuickCards.liked;
			if (c.id === 'downloaded') return appearance.libraryQuickCards.downloaded;
			if (c.id === 'exported') return appearance.libraryQuickCards.exported;
			if (c.id === 'cached') return appearance.libraryQuickCards.cached;
			return true;
		})
	);
</script>

{#if visibleCards.length > 0}
<div class="mb-6 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
	{#each visibleCards as card (card.id)}
		<button
			type="button"
			onclick={card.onclick}
			style="background: linear-gradient(135deg, {card.gradientStart}, {card.gradientEnd});"
			class="group relative flex h-[76px] w-full cursor-pointer items-center gap-3.5 overflow-hidden rounded-2xl border border-transparent px-4 text-left text-white shadow-sm transition-transform duration-150 hover:brightness-105 active:scale-[0.98]"
		>
			<!-- Decorative trailing-edge motif -->
			<svg
				aria-hidden="true"
				viewBox="0 0 120 76"
				class="pointer-events-none absolute right-0 top-0 h-full w-28 opacity-90"
			>
				{#if card.motif === 'heart'}
					<circle cx="102" cy="26" r="46" fill="white" fill-opacity="0.14" />
					<circle
						cx="102"
						cy="26"
						r="28"
						fill="none"
						stroke="white"
						stroke-opacity="0.22"
						stroke-width="2"
					/>
				{:else if card.motif === 'rings'}
					<circle
						cx="106"
						cy="62"
						r="52"
						fill="none"
						stroke="white"
						stroke-opacity="0.14"
						stroke-width="6"
					/>
					<circle
						cx="106"
						cy="62"
						r="32"
						fill="none"
						stroke="white"
						stroke-opacity="0.22"
						stroke-width="3"
					/>
					<circle cx="106" cy="62" r="16" fill="white" fill-opacity="0.14" />
				{:else if card.motif === 'stack'}
					<rect
						x="76"
						y="18"
						width="38"
						height="46"
						rx="8"
						fill="white"
						fill-opacity="0.14"
					/>
					<rect
						x="84"
						y="8"
						width="38"
						height="46"
						rx="8"
						fill="none"
						stroke="white"
						stroke-opacity="0.22"
						stroke-width="2"
					/>
				{:else if card.motif === 'waves'}
					<circle cx="108" cy="38" r="44" fill="white" fill-opacity="0.14" />
					<circle
						cx="88"
						cy="54"
						r="26"
						fill="none"
						stroke="white"
						stroke-opacity="0.22"
						stroke-width="2.5"
					/>
				{:else if card.motif === 'bars'}
					<rect x="74" y="34" width="10" height="36" rx="4" fill="white" fill-opacity="0.16" />
					<rect x="90" y="20" width="10" height="50" rx="4" fill="white" fill-opacity="0.22" />
					<rect x="106" y="10" width="10" height="60" rx="4" fill="white" fill-opacity="0.14" />
				{/if}
			</svg>

			<div
				class="relative z-10 flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-white/20 backdrop-blur-xs transition-transform duration-150 group-hover:scale-105"
			>
				<HugeiconsIcon icon={card.icon} class="h-5 w-5 text-white" />
			</div>

			<div class="relative z-10 min-w-0 flex-1">
				<div class="truncate text-sm font-semibold leading-tight text-white">
					{card.title}
				</div>
				<div class="mt-0.5 truncate text-xs font-medium text-white/80">
					{card.subtitle}
				</div>
			</div>
		</button>
	{/each}
</div>
{/if}
