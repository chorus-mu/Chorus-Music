<script lang="ts">
	import { goto } from '$app/navigation';
	import { HugeiconsIcon } from '@hugeicons/svelte';
	import { Globe02Icon } from '@hugeicons/core-free-icons';
	import SectionHeading from './SectionHeading.svelte';
	import { t } from '$lib/i18n.svelte';
	import type { HomeChip } from '$lib/api';

	let {
		chips = [],
		onSelect
	}: {
		chips?: HomeChip[];
		onSelect?: (params: string) => void;
	} = $props();

	const DEFAULT_CATEGORIES = [
		{ title: 'Chill', color: 'from-blue-500/15 to-indigo-500/10' },
		{ title: 'Focus', color: 'from-amber-500/15 to-orange-500/10' },
		{ title: 'Party', color: 'from-purple-500/15 to-pink-500/10' },
		{ title: 'Workout', color: 'from-red-500/15 to-rose-500/10' },
		{ title: 'Romance', color: 'from-rose-500/15 to-pink-500/10' },
		{ title: 'Sleep', color: 'from-indigo-500/15 to-purple-500/10' },
		{ title: 'Energize', color: 'from-emerald-500/15 to-teal-500/10' },
		{ title: 'Feel good', color: 'from-yellow-500/15 to-amber-500/10' }
	];

	function handleClick(title: string, params?: string) {
		if (params && onSelect) {
			onSelect(params);
			return;
		}
		// Match to an existing chip if present
		const match = chips.find((c) => c.title.toLowerCase() === title.toLowerCase());
		if (match && onSelect) {
			onSelect(match.params);
		} else {
			goto(`/search?q=${encodeURIComponent(title)}`);
		}
	}
</script>

<section class="flex flex-col gap-3">
	<SectionHeading title={t('home.moods_genres')} icon={Globe02Icon}>
		<span class="text-xs text-muted-foreground hidden sm:inline">
			{t('home.moods_genres_desc')}
		</span>
	</SectionHeading>

	<div class="grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-8">
		{#each DEFAULT_CATEGORIES as cat (cat.title)}
			{@const chipMatch = chips.find((c) => c.title.toLowerCase() === cat.title.toLowerCase())}
			<button
				type="button"
				onclick={() => handleClick(cat.title, chipMatch?.params)}
				class="group flex flex-col items-center justify-center rounded-2xl border border-border/40 bg-gradient-to-br {cat.color} p-4 text-center transition-all hover:scale-[1.03] hover:border-border hover:shadow-xs cursor-pointer"
			>
				<span class="text-sm font-semibold tracking-wide text-foreground group-hover:text-primary transition-colors">
					{cat.title}
				</span>
			</button>
		{/each}
	</div>
</section>
