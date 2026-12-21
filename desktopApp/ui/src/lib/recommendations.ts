// Algorithmic discovery & recommendation engine for Chorus-Deck.

import * as api from './api';
import type { BrowseItem, SongItem, ArtistPage, PlaylistPage } from './api';
import { getCached, putCached } from './pagecache';
import { getDayEpoch, seededShuffle } from './homeFeed.svelte';

export interface SeedTrack {
	id: string;
	title: string;
	artists: string;
	thumbnail?: string;
	artist_id?: string;
}

export interface DailyDiscoverItem {
	seed: {
		id: string;
		title: string;
		artists: string;
		thumbnail?: string;
	};
	song: SongItem;
}

export interface DesktopCommunityPlaylist {
	id: string;
	title: string;
	author: string;
	songCountText?: string;
	collages: string[];
	previewSongs: SongItem[];
}

export interface SimilarShelfData {
	id: string;
	kind: 'artist' | 'album' | 'song';
	title: string;
	subtitle?: string;
	avatar?: string;
	targetId: string;
	items: BrowseItem[];
}

const CACHE_COMMUNITY = 'rec:community_playlists';
const CACHE_DAILY = 'rec:daily_discover';
const CACHE_SIMILAR = 'rec:similar_shelves';

/**
 * Daily Discover: Seeded by the user's liked or recently played tracks.
 * Each recommendation retains its causal attribution ("Because you liked [Song]").
 */
export async function fetchDailyDiscover(
	seedPool: Array<{ id?: string; video_id?: string; title: string; artists?: string; subtitle?: string; thumbnail?: string; artist_id?: string }> = []
): Promise<DailyDiscoverItem[]> {
	const cached = getCached<DailyDiscoverItem[]>(CACHE_DAILY);
	if (cached && cached.length >= 15) return cached;

	try {
		let seeds: SeedTrack[] = [];
		for (const s of seedPool) {
			const id = s.video_id || s.id;
			if (id && !id.startsWith(api.LOCAL_SONG_PREFIX)) {
				seeds.push({
					id,
					title: s.title,
					artists: s.artists ?? s.subtitle ?? '',
					thumbnail: s.thumbnail,
					artist_id: s.artist_id
				});
			}
		}

		if (seeds.length === 0) {
			const history = await api.getHistory().catch(() => []);
			for (const group of history) {
				for (const item of group.items) {
					if (item.video_id && !item.video_id.startsWith(api.LOCAL_SONG_PREFIX)) {
						seeds.push({
							id: item.video_id,
							title: item.title,
							artists: item.artists,
							thumbnail: item.thumbnail,
							artist_id: item.artist_id
						});
					}
				}
			}
		}

		if (seeds.length === 0) return [];

		// Daily deterministic seed selection (matching shared HomeAlgorithm.DAILY_DISCOVER_SEEDS = 5)
		const dayEpoch = getDayEpoch();
		const uniqueSeeds = seeds.filter((v, i, a) => a.findIndex((t) => t.id === v.id) === i);
		const selectedSeeds = seededShuffle(uniqueSeeds, dayEpoch).slice(0, 5);

		const results: DailyDiscoverItem[] = [];
		const seenResultIds = new Set<string>();

		await Promise.all(
			selectedSeeds.map(async (seed) => {
				try {
					const addedForSeed: string[] = [];
					// Primary: song radio playlist (YouTube.next().relatedEndpoint)
					const radio = await api
						.getPlaylist('VL' + 'RDAMVM' + seed.id)
						.catch(() => api.getPlaylist('RDAMVM' + seed.id))
						.catch(() => null);
					if (radio?.items?.length) {
						const candidates = radio.items.filter(
							(s) => s.video_id !== seed.id && !seenResultIds.has(s.video_id)
						);
						for (const rec of candidates.slice(0, 2)) {
							seenResultIds.add(rec.video_id);
							addedForSeed.push(rec.video_id);
							results.push({
								seed: {
									id: seed.id,
									title: seed.title,
									artists: seed.artists,
									thumbnail: seed.thumbnail
								},
								song: rec
							});
						}
					}
					// Fallback 1: artist top songs
					if (addedForSeed.length < 2 && seed.artist_id) {
						const artistPage = await api.getArtist(seed.artist_id).catch(() => null);
						if (artistPage && artistPage.topSongs.length > 0) {
							const candidates = artistPage.topSongs.filter(
								(s) => s.video_id !== seed.id && !seenResultIds.has(s.video_id)
							);
							for (const rec of candidates.slice(0, 2 - addedForSeed.length)) {
								seenResultIds.add(rec.video_id);
								addedForSeed.push(rec.video_id);
								results.push({
									seed: {
										id: seed.id,
										title: seed.title,
										artists: seed.artists,
										thumbnail: seed.thumbnail
									},
									song: rec
								});
							}
						}
					}
					// Fallback 2: artist search
					if (addedForSeed.length < 2 && seed.artists) {
						const searchRes = await api.searchVideos(seed.artists).catch(() => []);
						const candidates = searchRes.filter(
							(s) => s.video_id !== seed.id && !seenResultIds.has(s.video_id)
						);
						for (const rec of candidates.slice(0, 2 - addedForSeed.length)) {
							seenResultIds.add(rec.video_id);
							results.push({
								seed: {
									id: seed.id,
									title: seed.title,
									artists: seed.artists,
									thumbnail: seed.thumbnail
								},
								song: rec
							});
						}
					}
				} catch {}
			})
		);

		const ordered = seededShuffle(results, dayEpoch);
		if (ordered.length > 0) {
			putCached(CACHE_DAILY, ordered);
		}
		return ordered;
	} catch {
		return [];
	}
}

/**
 * Discovers human-curated community playlists as BrowseItem[] for Shelf.svelte (community=true).
 */
export async function fetchCommunityPlaylistItems(
	topArtists: { id: string; name: string }[] = []
): Promise<BrowseItem[]> {
	try {
		const candidatePlaylists: BrowseItem[] = [];
		const seeds = topArtists.slice(0, 3);
		await Promise.all(
			seeds.map(async (artist) => {
				try {
					const page = await api.getArtist(artist.id).catch(() => null);
					if (page?.sections) {
						for (const section of page.sections) {
							for (const item of section.items) {
								if (
									item.kind === 'playlist' &&
									!item.id.startsWith('RD') &&
									!item.id.startsWith('OLAK') &&
									item.subtitle !== 'YouTube Music' &&
									item.subtitle !== 'YouTube'
								) {
									candidatePlaylists.push(item);
								}
							}
						}
					}
				} catch {}
			})
		);

		if (candidatePlaylists.length === 0) {
			const home = await api.getHome().catch(() => null);
			if (home?.sections) {
				for (const section of home.sections) {
					for (const item of section.items) {
						if (
							item.kind === 'playlist' &&
							!item.id.startsWith('RD') &&
							!item.id.startsWith('OLAK') &&
							item.subtitle !== 'YouTube Music'
						) {
							candidatePlaylists.push(item);
						}
					}
				}
			}
		}

		return candidatePlaylists
			.filter((v, i, a) => a.findIndex((t) => t.id === v.id) === i)
			.slice(0, 10);
	} catch {
		return [];
	}
}

/**
 * From The Community: Discovers human-curated community playlists from top artists/genres.
 * Builds 4-album artwork collages and extracts the top 3 songs for inline desktop preview playback.
 */
export async function fetchCommunityPlaylists(
	topArtists: { id: string; name: string }[] = []
): Promise<DesktopCommunityPlaylist[]> {
	const cached = getCached<DesktopCommunityPlaylist[]>(CACHE_COMMUNITY);
	if (cached && cached.length > 0) return cached;

	try {
		const candidatePlaylists: BrowseItem[] = [];

		// Take up to 3 artist seeds (matching HomeAlgorithm.COMMUNITY_ARTIST_SEEDS = 3)
		const seeds = topArtists.slice(0, 3);
		await Promise.all(
			seeds.map(async (artist) => {
				try {
					const page = await api.getArtist(artist.id).catch(() => null);
					if (page?.sections) {
						for (const section of page.sections) {
							for (const item of section.items) {
								if (
									item.kind === 'playlist' &&
									!item.id.startsWith('RD') &&
									!item.id.startsWith('OLAK') &&
									item.subtitle !== 'YouTube Music' &&
									item.subtitle !== 'YouTube' &&
									item.subtitle !== 'Playlist' &&
									item.subtitle !== artist.name
								) {
									candidatePlaylists.push(item);
								}
							}
						}
					}
				} catch {}
			})
		);

		// Also pull playlists from 2 top song seeds (matching HomeAlgorithm.COMMUNITY_SONG_SEEDS = 2)
		const fourWeeksAgo = Math.floor(Date.now() / 1000) - 86400 * 28;
		const songStats = await api.listeningStats(fourWeeksAgo).catch(() => null);
		const songSeeds = seededShuffle(songStats?.topSongs ?? [], getDayEpoch() + 4).slice(0, 2);
		await Promise.all(
			songSeeds.map(async (entry) => {
				const s = entry.song;
				if (!s?.artists) return;
				try {
					const found = await api.searchCards(`${s.artists} playlist`, 'playlists').catch(() => []);
					for (const item of found) {
						if (
							item.kind === 'playlist' &&
							!item.id.startsWith('RD') &&
							!item.id.startsWith('OLAK') &&
							item.subtitle !== 'YouTube Music' &&
							item.subtitle !== 'YouTube' &&
							item.subtitle !== 'Playlist'
						) {
							candidatePlaylists.push(item);
						}
					}
				} catch {}
			})
		);

		// If no artist/song candidate playlists were found, fall back to exploring playlists
		if (candidatePlaylists.length === 0) {
			const home = await api.getHome().catch(() => null);
			if (home?.sections) {
				for (const section of home.sections) {
					for (const item of section.items) {
						if (
							item.kind === 'playlist' &&
							!item.id.startsWith('RD') &&
							!item.id.startsWith('OLAK') &&
							item.subtitle !== 'YouTube Music'
						) {
							candidatePlaylists.push(item);
						}
					}
				}
			}
		}

		// Deduplicate and pick up to 5 unique playlists (matching HomeAlgorithm.COMMUNITY_MAX_PLAYLISTS = 5)
		const uniquePlaylists = seededShuffle(
			candidatePlaylists.filter((v, i, a) => a.findIndex((t) => t.id === v.id) === i),
			getDayEpoch() + 4
		).slice(0, 5);

		const desktopPlaylists: DesktopCommunityPlaylist[] = [];

		await Promise.all(
			uniquePlaylists.map(async (playlist) => {
				try {
					const page = await api.getPlaylist(playlist.id).catch(() => null);
					if (page && page.items.length >= 3) {
						const songs = page.items.slice(0, 10);
						// Extract up to 4 distinct thumbnails for the 2x2 collage
						const collages = songs
							.map((s) => s.thumbnail)
							.filter((t): t is string => !!t)
							.slice(0, 4);

						// If fewer than 4 distinct thumbnails, pad with the playlist thumbnail
						while (collages.length < 4 && playlist.thumbnail) {
							collages.push(playlist.thumbnail);
						}

						desktopPlaylists.push({
							id: playlist.id,
							title: playlist.title,
							author: playlist.subtitle ?? 'Community Curator',
							songCountText: `${page.items.length} songs`,
							collages,
							previewSongs: songs.slice(0, 3)
						});
					}
				} catch {}
			})
		);

		if (desktopPlaylists.length > 0) {
			putCached(CACHE_COMMUNITY, desktopPlaylists);
		}
		return desktopPlaylists;
	} catch {
		return [];
	}
}

export interface SimilarSeedOptions {
	recentSongs?: Array<{
		id: string;
		title: string;
		artists?: string;
		thumbnail?: string | null;
		albumId?: string | null;
		artistId?: string | null;
	}>;
	recentArtists?: Array<{
		id: string;
		name: string;
		thumbnail?: string | null;
	}>;
	recentAlbums?: Array<{
		id: string;
		title: string;
		artists?: string;
		thumbnail?: string | null;
	}>;
}

/**
 * Dynamic "Similar To..." Shelves (Modeled after Chorus-Music's loadSimilarRecommendations):
 * Inspects most played / recent songs, artists, and albums to generate contextual shelves:
 * - "Similar to [Song Title]" (song radio / related recommendations)
 * - "Similar to [Artist Name]" (related artists / releases)
 * - "Similar to [Album Title]" (related albums / more from artist)
 */
export async function fetchSimilarShelves(
	options?: SimilarSeedOptions | Array<{ id: string; name: string; thumbnail?: string | null }>
): Promise<SimilarShelfData[]> {
	const cached = getCached<SimilarShelfData[]>(CACHE_SIMILAR);
	if (cached && cached.length > 0) return cached;

	try {
		const songShelves: SimilarShelfData[] = [];
		const artistShelves: SimilarShelfData[] = [];
		const albumShelves: SimilarShelfData[] = [];

		let seedSongs: Array<{
			id: string;
			title: string;
			artists?: string;
			thumbnail?: string | null;
			artistId?: string | null;
		}> = [];
		let seedArtists: Array<{ id: string; name: string; thumbnail?: string | null }> = [];
		let seedAlbums: Array<{ id: string; title: string; artists?: string; thumbnail?: string | null }> = [];

		if (Array.isArray(options)) {
			seedArtists = options;
		} else if (options) {
			if (options.recentSongs) seedSongs = options.recentSongs;
			if (options.recentArtists) seedArtists = options.recentArtists;
			if (options.recentAlbums) seedAlbums = options.recentAlbums;
		}

		// If seeds were not provided, gather them from listeningStats and history
		if (seedSongs.length === 0 || seedArtists.length === 0) {
			const twoWeeksAgo = Math.floor(Date.now() / 1000) - 86400 * 14;
			const [recentStats, allStats, history] = await Promise.all([
				api.listeningStats(twoWeeksAgo).catch(() => null),
				api.listeningStats(0).catch(() => null),
				api.getHistory().catch(() => [])
			]);

			// Extract song seeds
			if (seedSongs.length === 0) {
				const candidateSongs: typeof seedSongs = [];
				const seenSongs = new Set<string>();

				if (recentStats?.topSongs) {
					for (const item of recentStats.topSongs) {
						if (
							item.song?.video_id &&
							!item.song.video_id.startsWith(api.LOCAL_SONG_PREFIX) &&
							!seenSongs.has(item.song.video_id)
						) {
							seenSongs.add(item.song.video_id);
							candidateSongs.push({
								id: item.song.video_id,
								title: item.song.title,
								artists: item.song.artists,
								thumbnail: item.song.thumbnail,
								artistId: item.song.artist_id
							});
						}
					}
				}

				if (candidateSongs.length < 5 && allStats?.topSongs) {
					for (const item of allStats.topSongs) {
						if (
							item.song?.video_id &&
							!item.song.video_id.startsWith(api.LOCAL_SONG_PREFIX) &&
							!seenSongs.has(item.song.video_id)
						) {
							seenSongs.add(item.song.video_id);
							candidateSongs.push({
								id: item.song.video_id,
								title: item.song.title,
								artists: item.song.artists,
								thumbnail: item.song.thumbnail,
								artistId: item.song.artist_id
							});
						}
					}
				}

				if (candidateSongs.length < 5 && history) {
					for (const group of history) {
						for (const s of group.items) {
							if (
								s.video_id &&
								!s.video_id.startsWith(api.LOCAL_SONG_PREFIX) &&
								!seenSongs.has(s.video_id)
							) {
								seenSongs.add(s.video_id);
								candidateSongs.push({
									id: s.video_id,
									title: s.title,
									artists: s.artists,
									thumbnail: s.thumbnail,
									artistId: s.artist_id
								});
							}
							if (candidateSongs.length >= 10) break;
						}
						if (candidateSongs.length >= 10) break;
					}
				}

				seedSongs = candidateSongs.slice(0, 3);
			}

			// Extract artist seeds
			if (seedArtists.length === 0) {
				const candidateArtists: typeof seedArtists = [];
				const seenArtists = new Set<string>();

				if (recentStats?.topArtists) {
					for (const a of recentStats.topArtists) {
						if (a.id && !seenArtists.has(a.id)) {
							seenArtists.add(a.id);
							candidateArtists.push({ id: a.id, name: a.name, thumbnail: a.thumbnail });
						}
					}
				}

				if (candidateArtists.length < 4) {
					const topArtists = await api.topArtists(6).catch(() => []);
					for (const a of topArtists) {
						if (a.id && !seenArtists.has(a.id)) {
							seenArtists.add(a.id);
							candidateArtists.push({ id: a.id, name: a.name, thumbnail: a.thumbnail });
						}
					}
				}

				seedArtists = candidateArtists.slice(0, 3);
			}

			// Extract album seeds
			if (seedAlbums.length === 0 && recentStats?.topAlbums) {
				seedAlbums = recentStats.topAlbums
					.filter((al) => al.id)
					.map((al) => ({ id: al.id!, title: al.title, artists: al.artist, thumbnail: al.thumbnail }))
					.slice(0, 2);
			}
		}

		// 1. Process Song Seeds -> "Similar to [Song Title]" (matching HomeAlgorithm.SIMILAR_SONG_SEEDS = 3)
		await Promise.all(
			seedSongs.slice(0, 3).map(async (song) => {
				try {
					let items: BrowseItem[] = [];

					// Try song radio playlist: RDAMVM<videoId>
					const radioPlaylist = await api
						.getPlaylist('VL' + 'RDAMVM' + song.id)
						.catch(() => api.getPlaylist('RDAMVM' + song.id))
						.catch(() => null);

					if (radioPlaylist?.items && radioPlaylist.items.length >= 3) {
						items = radioPlaylist.items
							.filter((s) => s.video_id !== song.id)
							.slice(0, 12)
							.map((s) => ({
								id: s.video_id,
								title: s.title,
								subtitle: s.artists,
								kind: 'song' as const,
								thumbnail: s.thumbnail,
								duration: s.duration,
								artistRuns: s.artist_runs,
								albumId: s.album_id
							}));
					}

					// Fallback: artist top songs or search
					if (items.length < 3 && song.artistId) {
						const artistPage = await api.getArtist(song.artistId).catch(() => null);
						if (artistPage?.topSongs && artistPage.topSongs.length > 0) {
							items = artistPage.topSongs
								.filter((s) => s.video_id !== song.id)
								.slice(0, 12)
								.map((s) => ({
									id: s.video_id,
									title: s.title,
									subtitle: s.artists,
									kind: 'song' as const,
									thumbnail: s.thumbnail,
									duration: s.duration,
									artistRuns: s.artist_runs,
									albumId: s.album_id
								}));
						}
					}

					if (items.length >= 3) {
						songShelves.push({
							id: `similar_song_${song.id}`,
							kind: 'song',
							title: `Similar to ${song.title}`,
							subtitle: song.artists ? `Because you listened to ${song.title}` : undefined,
							avatar: song.thumbnail ?? undefined,
							targetId: song.id,
							items
						});
					}
				} catch {}
			})
		);

		// 2. Process Artist Seeds -> "Similar to [Artist Name]" (matching HomeAlgorithm.SIMILAR_ARTIST_SEEDS = 4)
		await Promise.all(
			seedArtists.slice(0, 4).map(async (artist) => {
				try {
					const page = await api.getArtist(artist.id).catch(() => null);
					if (page?.sections && page.sections.length > 0) {
						const similarCarousel =
							page.sections.find((s) =>
								/similar|fans|like|related|artists/i.test(s.title)
							) ?? page.sections[page.sections.length - 1];

						if (similarCarousel && similarCarousel.items.length >= 3) {
							artistShelves.push({
								id: `similar_artist_${artist.id}`,
								kind: 'artist',
								title: `Similar to ${artist.name}`,
								subtitle: 'Artists and releases you may enjoy',
								avatar: artist.thumbnail ?? page.avatar ?? page.thumbnail,
								targetId: artist.id,
								items: similarCarousel.items.slice(0, 12)
							});
						}
					}
				} catch {}
			})
		);

		// 3. Process Album Seeds -> "Similar to [Album Title]"
		await Promise.all(
			seedAlbums.slice(0, 2).map(async (album) => {
				try {
					const page = await api.getAlbum(album.id).catch(() => null);
					if (page?.sections && page.sections.length > 0) {
						const relatedCarousel = page.sections.find((s) =>
							/more|related|similar|like/i.test(s.title)
						);
						if (relatedCarousel && relatedCarousel.items.length >= 3) {
							albumShelves.push({
								id: `similar_album_${album.id}`,
								kind: 'album',
								title: `Similar to ${album.title}`,
								subtitle: album.artists,
								avatar: album.thumbnail ?? undefined,
								targetId: album.id,
								items: relatedCarousel.items.slice(0, 12)
							});
						}
					}
				} catch {}
			})
		);

		// Combine: ensure song-based shelves are prioritized and interleaved with artists
		const combined: SimilarShelfData[] = [];
		const maxLen = Math.max(songShelves.length, artistShelves.length, albumShelves.length);
		for (let i = 0; i < maxLen; i++) {
			if (i < songShelves.length) combined.push(songShelves[i]);
			if (i < artistShelves.length) combined.push(artistShelves[i]);
			if (i < albumShelves.length) combined.push(albumShelves[i]);
		}

		const finalShelves = seededShuffle(combined, getDayEpoch()).slice(0, 9);
		if (finalShelves.length > 0) {
			putCached(CACHE_SIMILAR, finalShelves);
		}
		return finalShelves;
	} catch {
		return [];
	}
}

/**
 * Surprise Me: Selects an unexpected recommendation from a pool of tracks/playlists.
 */
export function getSurpriseItem<T extends { id: string }>(pool: T[]): T | null {
	if (!pool || pool.length === 0) return null;
	const index = Math.floor(Math.random() * pool.length);
	return pool[index];
}
