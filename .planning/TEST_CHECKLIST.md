# Chorus — phone test checklist (everything the KMP migration touched)

Install the release APK over the existing app (no uninstall, no restore). Go top to bottom.
Mark each line OK / FAIL. A FAIL row names the step to look at (see `PROGRESS.md`).

## 0. Basics (whole app)
- [ ] App opens, Home loads, no crash. — all steps
- [ ] Play a song: plays, notification + lock screen controls work, seek, next, previous.
- [ ] Close the app while playing, reopen: queue, position, repeat and shuffle come back.
      — saved queue (`PersistQueue`, still in app) + player state (`PersistPlayerState`, pinned ID)

## 1. Library data (database, D3)
- [ ] Library songs / albums / artists / playlists are all still there after the update.
- [ ] Liked songs, history, play counts (Stats) still there.
- [ ] Speed Dial pins still show.
- [ ] Settings → Backup: make a backup; restore it; library comes back.

## 2. Settings (D4)
- [ ] A few settings keep their values after the update (theme, player options).
- [ ] Change a setting, force-stop the app, reopen: the change is kept.
- [ ] Hide explicit / Hide video songs / Hide YouTube Shorts: lists follow the switch.

## 3. Screens whose view models moved (D6, D7)
| Screen | What to check | Step |
|---|---|---|
| Charts | loads, "load more" at the bottom | 14 |
| Browse page (Home section "more") | title + items | 14 |
| YouTube browse (Home / Explore section header) | loads | 16 |
| Artist → "See all" items | loads, scrolls | 16 |
| Account (signed in) | playlists / albums / artists tabs | 16 |
| Search results | every tab, search the same thing twice (2nd is instant) | 21 |
| **Search suggestions while typing** | history shows when empty; suggestions + items appear while typing | 18 |
| History | loads | 18 |
| New releases | loads | 18 |
| Top playlist (most played) | opens | 18 |
| Artist → albums list | loads | 18 |
| Explore | loads | 21 |
| Online playlist | opens; open again (cached) | 21 |
| Album | in library and not; description; pull to refresh; artist picture fills in | 23 |
| Stats | every period chip, top artists / albums | 23 |
| Add to playlist (song menu) | local + online lists, sort order | 25 |
| Liked / Downloaded / Uploaded auto playlists | open; pull to refresh on Liked/Uploaded syncs | 25 |
| Library tab | songs, artists, albums, playlists, mix; every sort option, both directions; pull to refresh | 22, 26 |
| Followed artists, artist "all songs" | load, sort | 26 |
| Artist page | loads; artist video plays when available | 27 |
| Mood & genres (Explore + its screen) | loads online; airplane mode: still shows (cache) | 28 |
| Library search | results; "Cached" section; album/artist not in library fills in | 29 |
| **Search → suggestions tab** | lists load (region setting); tap track / video starts radio; tap artist / album opens page | 31 |

## 4. Features in moved shared code (D2)
- [ ] Lyrics show for a playing song (try 2–3 songs; providers: LrcLib, KuGou, BetterLyrics, SimpMusic, YouLyPlus).
- [ ] Last.fm scrobbling (if enabled), Discord status (if enabled).
- [ ] Album "about" text (Wikipedia / Apple Music) on an album page.

## Known open bugs (13 Dec)
- Suggestions tab: lists do not load.
- Search suggestions while typing: not shown.
Code review found no migration change in either path (logic identical to before the move;
Apple's RSS feeds and their new address respond). Next: compare with the v2.0 build to see
whether they ever worked in this version.
