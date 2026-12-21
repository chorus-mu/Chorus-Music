import type { Lyrics } from './api';
import type { TranslationKey } from './i18n.svelte';

export type LyricsKind = 'words' | 'synced' | 'plain' | 'instrumental';

export const SOURCE_KIND: Record<string, LyricsKind> = {
	youlyplus: 'words',
	betterlyrics: 'words',
	betterlyricsportato: 'words',
	simpmusic: 'words',
	lrcred: 'words',
	unison: 'words',
	petitlyrics: 'words',
	binilyrics: 'words',
	binimum: 'words',
	paxsenix: 'words',
	boidu: 'words',
	lyricsplus: 'words',
	kugou: 'synced',
	musixmatch: 'synced',
	lrclib: 'synced',
	netease: 'synced',
	ytsubtitle: 'synced',
	ytm: 'synced',
	youtube: 'synced',
	qq: 'words',
	megalobiz: 'synced',
	jiosaavn: 'plain',
	genius: 'plain'
};

export const aboutKey = (id: string) => `lyrics.about.${id}` as TranslationKey;

export const KIND_LABEL: Record<LyricsKind, TranslationKey> = {
	words: 'lyrics.kind_words',
	synced: 'lyrics.kind_synced',
	plain: 'lyrics.kind_plain',
	instrumental: 'lyrics.instrumental'
};

export function lyricsKind(l: Lyrics): LyricsKind {
	if (l.instrumental) return 'instrumental';
	if (!l.synced) return 'plain';
	return l.lines.some((line) => line.words?.length) ? 'words' : 'synced';
}

/** One badge style per kind, so Settings and the picker read the same. */
export const KIND_CLASS: Record<LyricsKind, string> = {
	words: 'bg-primary/12 text-primary',
	synced: 'bg-foreground/8 text-foreground/80',
	plain: 'bg-muted text-muted-foreground',
	instrumental: 'bg-muted text-muted-foreground'
};
