# Ethan Aura 0.9.0: usability report

Date: 8 December 2026. Scope: the 0.8 roadmap, items 2 to 11 and 13, plus a polish pass. Method: the same rubric as the [0.8 report](usability-0.8.md), Robolectric screenshot tests that drive the app with key presses, unit tests for the new logic, and a code read of every change. The research and sources behind the rubric are in the 0.8 report, section 3.

## 1. Verdict

0.8.0 scored 7.4. 0.9.0 scores 8.4.

Every code item on the 0.8 roadmap is done. The A–Z rail and titles under posters close the two gaps against Wholphin and Infuse. The player now carries your audio and subtitle choice to the next episode and survives the Fire TV screensaver. Home no longer drops focus when a row refreshes. A second read of Silo's source showed its query rules take Tomatometer and audience score ranges, so the filter the 0.8 report called impossible now ships.

The score stops at 8.4 for one reason above the rest: nothing in 0.8 or 0.9 has run on a Fire TV yet. Four areas hold back a full point each until a device confirms them: focus on real hardware, speed and memory on the Stick Lite, a VoiceView pass, and the Fire OS screensaver path. From code and emulated tests alone, 8.5 is the honest ceiling. A 9 or above needs your hands on the remote.

## 2. Rubric and scores

| Area | Weight | 0.7.0 | 0.8.0 | 0.9.0 | What moved it |
|---|---|---|---|---|---|
| Focus integrity | 15% | 4.0 | 7.5 | 8.5 | Home hands focus to the neighbour when a card leaves a row. Rate and track panels return focus to the button that opened them. |
| Back behaviour | 10% | 4.0 | 8.0 | 8.5 | Back on a row scrolled right returns to its first card, then to the top of the page. Back after a letter jump returns to the start of the list. Back in Find subtitles steps out of the language first. |
| Large-library browsing | 15% | 6.0 | 7.0 | 9.0 | A–Z rail on every title-sorted grid, using server offsets. Titles under posters as an option. Tomatometer and audience score ranges in Filter. |
| Search | 5% | 5.0 | 7.5 | 8.0 | Voice search from the remote replaces the query on screen. The featured row reads its cache off the main thread. |
| Details and episodes | 10% | 5.0 | 8.0 | 8.5 | Back to a title page shows the last copy at once and refreshes behind it. Mark watched, Not interested and My List confirm with a toast or say when Silo failed. |
| Player controls | 15% | 5.5 | 8.0 | 9.0 | Track choice carries to the next episode. The player resumes after the screensaver. The Episodes panel has season chips, a retry row and spoiler-safe stills. |
| Honest settings and sorts | 5% | 4.0 | 8.0 | 8.5 | Every card action reports success or failure. |
| 10-foot legibility | 5% | 6.5 | 7.5 | 8.0 | Long title logos wrap to two lines. Titles under posters. |
| Speed on a 1 GB stick | 10% | 5.0 | 6.0 | 7.5 | Hardware bitmaps for the hero, a 24 px copy for its colour, gated tile art, no offscreen fades, Baseline Profile. Not measured. |
| Profiles and family | 5% | 7.0 | 7.5 | 8.0 | Profile tiles scroll and open near the current profile. Caches clear on a profile switch. |
| Accessibility | 5% | 6.0 | 6.5 | 7.0 | Letters read "Jump to H, 214 titles". Season chips and episodes in the player carry spoken labels. No VoiceView pass yet. |
| Weighted total | 100% | 5.2 | 7.4 | 8.4 | |

## 3. What changed, by roadmap item

Roadmap numbers refer to section 6 of the 0.8 report.

2. Home neighbour focus (audit #15). Rows remember the focused card by key and index. When a refresh removes that card, focus moves to the card now at the same index, or to Play if the row is gone. Each card's requester and each row's scroll state live in maps that clean up as rows leave.

3. Details on Back (#76). A memory of the last 16 title pages, keyed by title, demo mode and profile, fills the page at once. The loader then refreshes behind it. A profile switch or demo entry clears it.

4. A–Z rail. Silo already serves `POST /catalog/letters`, with each letter's count and position under the same filters, and `POST /catalog/query` accepts `seek`. The rail sits right of the grid on All Films, All Series and Browse when the sort is A to Z. Focus starts in the grid, never on the rail, and a pick moves focus back to the grid's first poster. The header reads "214 titles, from H". This avoids the two Wholphin traps named in the 0.8 report: the rail stealing first focus, and letters computed from the loaded page instead of the server.

5. Titles under posters. Settings, Titles under posters. Off by default, as the art carries the title for most libraries.

6. Track carry. When you pick an audio or subtitle track, the next episode looks for the same language and name, then the same language and channel count, then the language alone. Forced and SDH subtitles stay distinct. Subtitles Off stays off. Three unit tests cover the matching rules.

7. Hero backdrop (#71). The hero keeps hardware bitmaps for display. A separate 24 by 14 pixel request feeds the mood colour, computed off the main thread. Dwell before the hero changes is 260 ms.

8. Categories art (#73). Tiles no longer fire one full query each at once. A shared cache answers repeats, a gate lets four run at a time, each waits 150 ms so fast scrolling skips tiles you pass, and each asks for one item without a total.

9. Offscreen fades (#72). Fades now paint the page colour over the list's edges. No list renders into an offscreen buffer on scroll.

10. Screensaver (#48). When Fire OS stops the app, the player saves the position, pauses and closes the Silo session. On return it reopens at that position, paused, with the controls up.

11. Row Back (#35). Covered under Back above.

13. Baseline Profile. The release APK carries `assets/dexopt/baseline.prof` (10.5 KB), built from rules over the app and Silo client classes. Google's guidance puts the gain at around 30% faster code paths from first launch ([Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview)). The memory half of item 13 needs a device.

Rotten Tomatoes ranges. The 0.8 report said Silo's filter API took an IMDb range only. That was wrong. Silo's query vocabulary accepts `rating_rt_critic` and `rating_rt_audience` as number rules with `gte`, `lt` and `between`, the same as `rating_imdb`. Filter now offers a Tomatometer chip and an Audience chip: 90% and up, 75% and up, Fresh (60% and up) and Rotten (under 60%). Each chip shows only when most titles on your server carry that score, the same check the score sorts use. Metacritic stays out: Silo neither sorts nor filters by it.

Also fixed while testing: a new focus hand-back used a coroutine scope with no frame clock. Tests caught it before it shipped. On a device it would have crashed the app when a panel closed.

## 4. How Ethan Aura compares now

| Pattern | Plex (2026) | Jellyfin ATV | Wholphin | Infuse | Kodi + Arctic Fuse | Ethan Aura 0.9 |
|---|---|---|---|---|---|---|
| Back returns to the item | Fails on Shield | Fails, re-filed 3 times | Partly | Yes | Yes | Yes, tested |
| Panels trap and return focus | Mixed | No | Partly | Yes | Yes | Yes, tested |
| A–Z jump rail | Removed | Letter row | Yes, buggy | On fast scroll | Yes | Yes, server offsets, tested |
| Titles under posters | Yes | No (#654) | Option | Yes | Skin choice | Option |
| Track choice kept across episodes | Yes | Since 0.20 | Yes | Yes | Yes | Yes, unit tested |
| Survives the screensaver mid-film | Yes | Mixed | Yes | Yes | Yes | Yes, not tested on Fire OS |
| Rating range filter | No | No | No | No | Yes | IMDb, Tomatometer and audience ranges |
| Per-profile PIN | Yes | Requested | Yes | No | No | Yes |

On the patterns this report tracks, Ethan Aura now matches Infuse and leads the group on filters and family features. The gap that remains is proof on hardware, which every other client in this table has.

## 5. Your MDBList connection

Silo's Watch Providers page shows MDBList connected for your profile. From Silo's source:

- Scrobbling needs nothing from the app. Silo starts a scrobble when a protocol v3 playback session starts and stops it when the session ends. Ethan Aura uses v3 sessions and ends them when playback ends or Fire OS stops the app, so plays from the TV reach MDBList through Silo. I read this in the code. No play has been checked on MDBList's side.
- Ratings you give in Ethan Aura sync to MDBList. Silo merges local and remote ratings per profile.
- "Last exported 0 sent" counts the bulk history export, not live scrobbles. A play on the TV after connecting is the real test: check MDBList's history after one episode.
- The watch provider is separate from MDBList as a ratings source. Tomatometer, audience and Metacritic scores on titles come from a Silo ratings source, such as its MDBList metadata plugin, which an admin sets up with a server API key. If the Tomatometer chip never shows on your server, that plugin is the missing piece.
- Silo can import your MDBList lists as personal collections. Since 0.10.0, My List has a Collections view: your collections as tiles, and Add from MDBList, which lists the account's lists not yet synced and imports the one you pick.

## 6. Tests

- 135 tests pass in one full run with lint. Lint reports 0 errors.
- New in 0.9: A–Z rail jump and Back (screenshot 47), player Episodes panel (screenshot 48), Tomatometer range (screenshot 49), three track-carry rules, a Rotten Tomatoes filter round trip.
- Screenshots cover Home, title pages, the player and its panels, grids, Browse, Categories, Settings and profiles. They render on Robolectric at 1920 by 1080.

## 7. Roadmap to 10

1. Test 0.9 on the Fire TV Stick Lite and the 4K Max. Checklist:
   - Hold Down for 10 seconds on Home, and in All Films sorted A to Z. Press Right to the rail, pick M, press Back.
   - Open and close every panel on a title page and in the player.
   - Pick French audio and English SDH on episode 1, let it run into episode 2.
   - Leave a film paused until the screensaver starts, then wake the TV.
   - Switch profiles twice and check Home shows the right Continue Watching.
2. Measure memory on the Stick Lite with `adb shell dumpsys meminfo app.ethan.tv` after 10 minutes of browsing. The ceiling is 280 MB.
3. VoiceView pass from launch to playback with the screen covered.
4. Fix whatever 1 to 3 find. Expected score after a clean device pass: 9.0 to 9.3.
5. Done in 0.10.0: personal collections and MDBList import in My List. Done in 0.11.0: collections as Home rows.
6. Minor: the side rail's ground strip on wide grids (#68).

Not possible on Silo today: Metacritic as a sort or a filter. Silo's query vocabulary has no Metacritic field.

## 8. Limits of this report

- No step ran on a Fire TV. Robolectric follows Compose focus rules but not every hardware quirk ([android/tv-samples #220](https://github.com/android/tv-samples/issues/220)).
- Speed changes come from reading the code and Google's guidance. No profiler ran.
- The Fire OS screensaver path is inferred from the Android lifecycle. Fire OS may stop or destroy the activity in ways the test cannot reproduce.
- The scores are mine. Overrule them with what you see on the TV.
