# Ethan Aura 0.8.0: usability report

Date: 8 December 2026. Scope: every screen a remote reaches, from Connect to the player. Method: a line-by-line D-pad audit of the code (76 findings), three research passes over public sources, the Mobbin screen library for Netflix, Max, Disney+, Hulu and Prime, and Robolectric screenshot tests that drive the app with key presses.

## 1. Verdict

0.7.0 scored 5.2 on the rubric below. You put it at 5.5 after your own sessions on the Fire TV, and the audit agrees with you, not with my earlier 10. The earlier score judged features. It did not judge what happens to focus after a panel closes, after Back, or after a list reloads. Those are the moments a TV app lives or dies on, and 0.7.0 failed most of them.

0.8.0 scores 7.4. Every P0 and all but two P1 findings are fixed, and four new tests guard the worst regressions. The score stays below 8 for three reasons:

- Nothing in 0.8 has run on a Fire TV Stick Lite yet. Focus behaviour on real hardware differs from Robolectric (android/tv-samples #220).
- Two P1 items remain: Home can still lose focus when the card you left drops out of a row, and Details re-fetches on every Back.
- Large-library tools that the best clients have are still missing: an A–Z jump rail and titles under posters.

## 2. Rubric and scores

Each area is scored 0 to 10. Weights reflect how often a family member hits the area in a normal evening.

| Area | Weight | 0.7.0 | 0.8.0 | What moved it |
|---|---|---|---|---|
| Focus integrity: never lost, panels trap and return | 15% | 4.0 | 7.5 | Panels trap focus and hand it back to the opener. Home row refresh still open. |
| Back behaviour | 10% | 4.0 | 8.0 | Back returns to the poster in grids and search. Player Back no longer needs two presses. |
| Large-library browsing | 15% | 6.0 | 7.0 | Grids and rows cached, sorts honest. No A–Z rail, no titles under posters. |
| Search | 5% | 5.0 | 7.5 | Focus starts on "a", Clear key, results survive Back, Menu and Play work on results. |
| Details and episodes | 10% | 5.0 | 8.0 | Inline season chips and episode shelf, page scrolls, seasons and collections no longer overflow. |
| Player controls | 15% | 5.5 | 8.0 | Track panel scrolls, FF and Back fixed, countdown honours settings, OK on the bar pauses. |
| Honest settings and sorts | 5% | 4.0 | 8.0 | Score sorts need 75% coverage, "Play key always plays" now true everywhere. |
| 10-foot legibility | 5% | 6.5 | 7.5 | Ratings and callouts up to 13–14sp, labels no longer clipped. |
| Speed on a 1 GB Fire TV Stick | 10% | 5.0 | 6.0 | Row and grid caches, cheaper fades. Hero bitmaps and per-tile art queries remain. Not measured. |
| Profiles and family | 5% | 7.0 | 7.5 | Profile switch clears the previous profile's tab, search and focus. |
| Accessibility | 5% | 6.0 | 6.5 | Every card and episode now has a spoken label. No VoiceView pass yet. |
| **Weighted total** | 100% | **5.2** | **7.4** | |

## 3. What the research says matters most

The same complaints repeat across Plex, Jellyfin, Wholphin, Moonfin, Emby and Infuse. Ranked by how often they appear:

1. **Back must return focus to the item you opened.** The most repeated focus bug in every client surveyed. Jellyfin re-filed it three times ([#2414](https://github.com/jellyfin/jellyfin-androidtv/issues/2414), [#2713](https://github.com/jellyfin/jellyfin-androidtv/issues/2713)); Wholphin has it in Continue Watching and seasons ([#632](https://github.com/damontecres/Wholphin/issues/632), [#2043](https://github.com/damontecres/Wholphin/issues/2043)); Plex on Shield jumps to the library root ([forum](https://forums.plex.tv/t/android-tv-back-button-should-not-skip-multiple-levels-back-to-the-library-collection/937257)). Google's guide asks for the same ([focus restoration](https://developer.android.com/develop/ui/compose/touch-input/focus/focus-restoration)).
2. **Focus must never fall into the nav drawer or onto a profile tile.** Wholphin [#1508](https://github.com/damontecres/Wholphin/issues/1508), [#1663](https://github.com/damontecres/Wholphin/issues/1663); Moonfin [#131](https://github.com/Moonfin-Client/Moonfin-Core/issues/131).
3. **Back in the player: one press hides the controls, the next leaves.** Double-firing Back exits films by accident in Moonfin ([#160](https://github.com/Moonfin-Client/Moonfin-Core/issues/160), [#1657](https://github.com/Moonfin-Client/Moonfin-Core/issues/1657)).
4. **Combined filters for big libraries.** Infuse users have asked since 2020 for "unwatched action films from the 1980s" and the request is still marked planned ([Firecore](https://community.firecore.com/t/multiple-filters-at-the-same-time-from-library/19001?page=2)). Kodi is the only client with AND/OR rules and rating ranges ([Kodi wiki](https://kodi.wiki/view/Smart_playlists/Rules_and_groupings)).
5. **A–Z jump.** Plex users called its removal "a massive downgrade" ([forum](https://forums.plex.tv/t/new-ui-is-an-awful-experience/931048?page=5)). Infuse shows a letter bar on fast scroll ([Infuse 8.1](https://firecore.com/blog/infuse-81-new-foundations)).
6. **Titles under posters.** Jellyfin's most-voted UI request after playback, 32 reactions and five duplicates ([#654](https://github.com/jellyfin/jellyfin-androidtv/issues/654)).
7. **Season switching without Back, episode picked for you.** Jellyfin [#4658](https://github.com/jellyfin/jellyfin-androidtv/issues/4658); Infuse 7.4 focuses the next unwatched episode ([Firecore](https://firecore.com/blog/25046)); Netflix, Max, Disney+, Hulu and Prime all put season chips above an episode shelf (Mobbin).
8. **Play from a card in one press.** Moonfin and Wholphin both added it after user pressure ([Moonfin #1754](https://github.com/Moonfin-Client/Moonfin-Core/issues/1754), [Wholphin #1007](https://github.com/damontecres/Wholphin/discussions/1007)).
9. **Next Up at the credits, with a countdown you can stop.** Jellyfin [#3588](https://github.com/jellyfin/jellyfin-androidtv/issues/3588), Wholphin [#460](https://github.com/damontecres/Wholphin/issues/460).
10. **A left rail, kept.** Plex removed its sidebar, users revolted, and Plex restored it in August 2026 ([forum](https://forums.plex.tv/t/941751), [PiunikaWeb](https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/)).

Platform rules that shaped the fixes:

- No exit confirmation dialog ([Google TV navigation](https://developer.android.com/training/tv/start/navigation)). Amazon only suggests one and says its guidelines are optional. Ethan Aura keeps none.
- Body text at least 14sp ([Amazon design guidelines](https://developer.amazon.com/docs/fire-tv/design-and-user-experience-guidelines.html)).
- 280 MB foreground memory on 1 GB devices such as the Fire TV Stick Lite ([Google TV quality](https://developer.android.com/docs/quality-guidelines/tv-app-quality), [device specs](https://developer.amazon.com/docs/device-specs/device-specifications-fire-tv-streaming-media-player.html)).
- Avoid offscreen compositing; tv-material removed it after jitter on older devices ([releases](https://developer.android.com/jetpack/androidx/releases/tv)).
- Closing a modal returns focus to what opened it ([Amazon accessibility blueprint](https://developer.amazon.com/apps-and-games/blogs/2026/07/blueprint-series-pt5-accessibility)).

## 4. How Ethan Aura compares now

| Pattern | Plex (2026) | Jellyfin ATV | Wholphin | Infuse | Kodi + Arctic Fuse | Ethan Aura 0.8 |
|---|---|---|---|---|---|---|
| Back returns to the item | Fails on Shield | Fails, re-filed 3× | Partly | Yes | Yes | Yes, tested |
| Panels trap and return focus | Mixed | No | Partly | Yes | Yes | Yes, tested |
| Left rail | Restored Aug 2026 | Top bar | Yes | Tabs | Skin choice | Yes |
| Combined filters, AND across, OR within | No | Sort only | Partly | No | Smart playlists | Genre, year, language, IMDb range, watched |
| Rating range filter | No | No | No | No | Yes | IMDb ranges |
| A–Z jump rail | Removed | Letter row | Yes, buggy | On fast scroll | Yes | **No** |
| Titles under posters | Yes | No (#654) | Option | Yes | Skin choice | **No** |
| Inline season chips and episodes | One long row | Separate page | Separate page | Yes | Skin choice | Yes |
| Play key on any card | No | No | Yes | Yes | Yes | Yes |
| Next Up at credits, honours "off" | Yes | Requested | Yes | Yes | Add-on | Yes |
| Track choice kept across episodes | Yes | Since 0.20 | Yes | Yes | Yes | **Not verified**: Silo language defaults only |
| Per-profile PIN | Yes | Requested (R58) | Yes | No | No | Yes |
| Requests from the couch | No | No | Seerr | No | Add-on | Silo requests |

Ethan Aura now leads this group on filters and family features. It trails Wholphin and Infuse on the A–Z rail, poster titles and carrying track choices between episodes, and nothing here is proven on hardware.

## 5. Fixed in 0.8.0

P0, each blocked a task:

- Audio and subtitle panel overflowed with 12 or more tracks. Now two scrolling columns that open on the current track, with two-line labels.
- Season list ran off screen past 11 seasons. Now a scrolling list.
- Collection panel squeezed films 5 to 8 to zero width. Now a scrolling row. Extras show all, not five.

Focus and Back:

- Every panel (card menu, options, request, update, PIN pad, diagnostics) traps focus and hands it back to the item that opened it. Page Back handlers stand aside while a panel is open, so Back closes the panel first.
- Back from a title returns to the poster in All Films, All Series, Browse, lists and search. Grid pages and Films and Series rows come from a short cache, so Back no longer reloads from scratch.
- The update offer no longer steals focus five seconds after launch. A toast says it is ready and Settings shows an "Update ready" row.
- Discovered servers no longer pull focus away from "Enter address manually".
- Request, Cancel request and Clear keep focus in place when the button under it changes.
- Categories "Jump to" lands on the first tile of that row.
- A long press no longer swallows the next OK.
- Switching profile clears the previous profile's tab, search text, cached rows and focus.

Details:

- Series pages show season chips and an episode shelf under the buttons, opening on the next episode, with spoiler-safe stills. The whole shelf scrolls into view, labels included.
- The page scrolls. Back scrolls up to Play first.
- Episode cards take Menu for mark watched and other actions, and the Play key.

Player:

- Back works once on the loading, error and "Still watching?" screens, and dismisses the next-episode card before leaving.
- Fast-forward and rewind do nothing while loading, with a panel open, or before the length is known. No more jumps to 0:00.
- Play/Pause does nothing behind a curtain.
- "Next episode countdown: Off" and "Autoplay next: off" are honoured at the end of the file. The countdown pauses when you pause.
- OK on the progress bar pauses and resumes.
- After a track pick the controls come back with focus.
- Bar buttons show their label on focus, so the bar fits with Episodes, Chapters and Next.
- Captions rise above the controls while they show. Top captions stay on screen at the largest sizes.

Honest sorts and settings:

- Tomatometer, Metacritic and other score sorts appear only when 75% of the top 40 titles carry that score. The probe result is cached per session.
- A saved sort the server cannot honour falls back to "Added to server", and only after the probe finishes.
- "The Play key always plays" is now true on posters, Top 10, search, More Like This and episodes.
- "OK on a title: Play at once" works in grids and search, not only rows.
- My List hides "IMDb score" when no item has one, and says so when "Not watched" is empty.

Search:

- Focus starts on "a", not on Space. A Clear key, and holding Delete clears.
- Cards fit three across. Menu and the Play key work on results.

Smaller:

- Ratings and callouts at 13–14sp. Setting help shows three lines.
- Diagnostics scrolls with Up and Down.
- Empty micro-genre tiles show a note instead of an empty grid.
- A person with no titles shows a note. Browse heading follows the type chip.
- The screensaver no longer starts on Details right after a film ends.
- Categories fade uses a plain gradient, no offscreen layer.

New tests: Back from the card menu returns to the card; Back from Details returns to the grid poster; Back from a result returns to it in search; Down from a series lands on an episode and Back returns to Play. 128 tests pass and lint is clean.

## 6. Roadmap

Ordered by value per hour of work.

**Next (0.8.x)**

1. Test 0.8 on the Fire TV Stick Lite and the 4K Max with your library. Hold Down for 10 seconds on Home and in a 5,000-title grid; open and close every panel; play an episode to the end. This settles whether 7.4 holds.
2. Home: when the focused card leaves a row after a refresh, focus its neighbour (audit #15).
3. Details: show the last copy at once on Back and refresh behind it (#76).
4. A–Z jump rail on title-sorted grids, using server offsets with the same filters, starting focus on the grid, not the rail (Wholphin #968 and #135 show the traps).
5. Option for titles under posters in grids.
6. Carry the audio and subtitle choice to the next episode when the language and track title match, as Jellyfin 0.20 does ([release notes](https://jellyfin.org/posts/androidtv-v0.20.0)).

**Then (0.9)**

7. Hero backdrop: hardware bitmaps for display, a 24 px request for the mood colour, 300 ms dwell (#71).
8. One art query per Categories row instead of per tile (#73).
9. Replace the remaining offscreen fade on the episode list (#72).
10. Keep the player when Fire OS shows its screensaver, instead of returning to Details (#48).
11. Back on a row scrolled far right returns it to the first card before opening the rail (#35).
12. VoiceView pass from launch to playback with the screen covered.
13. Measure memory on the Stick Lite against the 280 MB ceiling and add a Baseline Profile.

**Not possible on Silo today**

- Tomatometer and Metacritic ranges as filters. Silo stores these scores only with its extra ratings plugin, and its filter API takes an IMDb range only. Sorting by them works where the scores exist.

## 7. Limits of this report

- No step ran on a Fire TV. The tests use Robolectric, which follows Compose focus rules but not every hardware quirk.
- Speed findings come from reading the code, not from a profiler.
- Reddit was unreachable for all three research passes; Reddit quotes appear only through articles that cite them.
- The scores are mine. Treat them as a structured opinion backed by the findings above, and overrule them with what you see on the TV.
