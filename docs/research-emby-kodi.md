# Research: Emby, Kodi and other players

Date: 9 December 2026. A follow-up to [research-0.24.md](research-0.24.md), which covered Plex, Jellyfin, Infuse and companion projects. This pass looks at Emby, Kodi and its skins, Stremio, Apple TV, Channels, VLC and Infuse release notes.

Nothing in this report is built yet. Section 4 gives a proposed 0.25 scope.

## 1. Method and its limits

Two research passes ran in parallel.

**Emby.** Pages were downloaded from emby.media and parsed locally: the Feature Requests forum sorted by reactions, Android TV threads from 2025 and 2026, Emby's support articles and the Android TV 2.5 release thread.

**Kodi and others.** Read from GitHub and vendor pages.

Limits:

- **Kodi's own sites were blocked.** kodi.wiki, forum.kodi.tv and kodi.tv returned HTTP 403 on every attempt. Kodi findings come from Kodi's English label file and from skin and add-on repositories: READMEs, changelogs and label files. There are no Kodi forum quotes or reply counts here.
- **Reddit was not readable**, as before.
- **Long Emby threads were read in part**: the opening post, the most-reacted posts, developer replies and the last few posts.
- Emby "Like" and "Agree" counts are reactions on the opening post, read on the day.
- Not covered: Emby Theater, Emby Live TV, CoreELEC, Max, MUBI, Criterion Channel. YouTube TV and Disney+ are search snippets only.
- Tags: **[F]** read in full, **[P]** read in part, **[S]** snippet only.
- Kodi skins and add-ons are GPL. Ideas only.

Emby forum links below start with `https://emby.media/community/topic/`.

## 2. Check against what Ethan Aura has

The top requests in the Emby forum, set against the app as of 0.24. "Has" was checked in the code.

| Request | Demand | Ethan Aura |
| --- | --- | --- |
| Watchlist row per profile | Like 62, 79 replies, 2017 to 2026 [P] `47457-watchlist/` | Has: My List, per profile, with a Home row. |
| "Not interested" per profile | Like 11, Agree 10, 47 replies [P] `121105-not-interested-flag-for-all-media-at-the-user-level/` | Has (0.5), and Hidden titles (0.17). |
| Spoiler protection for unwatched episodes | Like 12, 40 replies. Emby shipped it in 4.9 [P] `42928-hide-thumbnails-for-unwatched-episodes/` | Has (0.11): blurred stills and hidden synopses. Kodi also hides film plots. See idea 8. |
| "Still watching?" | [F] `148420-request-are-you-still-watching/` | Has, with a quiet-hours threshold. Episode count is fixed at two. See idea 5. |
| Subtitles on rewind | Emby developer: "yes I really like this idea and want to add this" [F] `148498-subtitles-on-rewind/` | Has in 0.24. His two caveats are worth taking. See idea 6. |
| Report a problem on a title | Like 14, Agree 8, 35 replies [P] `74030-report-an-issue-button/` | Has (0.8), from the player and the title page. |
| Top 10 on this server | Plugin thread with 1,600 replies [P] `113130-top-picks-support-thread/` | Has: Silo's trending and most-watched rows as numbered cards. |
| Colour from artwork | Shipped in Emby Android TV 2.5 [F] `150157-emby-for-android-tv-25-rolling-out-now/` | Has (0.23). |
| Episodes left | Third-party Emby client built for this [P] `150320-arloes-a-true-modern-android-tv-client-for-emby/` | Has (0.11) as a poster mark. No sort by it. |
| Next film of a started collection | Like 27, Agree 13, 55 replies [P] `76286-include-playlists-and-collections-in-next-up/` | Partly: Sagas show the next stop. Not in Continue Watching. See idea 1. |
| Version choice | Like 58, 216 replies [P] `55013-default-multiple-version-selection/` | Has a picker (0.12). No standing rule. See idea 9. |
| Recent searches | Like 20, 137 replies [P] `96375-search-each-library-individually/` | Has recent searches. No scope to one library. |

The complaint list from Emby's Android TV and Fire TV users, for the same check:

| Complaint | Source | Ethan Aura |
| --- | --- | --- |
| A phone app on a TV: pauses and glitches | [P] `142724-...`, 119 replies | Built for the TV from the start. Baseline profile and row prefetch since 0.9. |
| Seek hangs. Users want hold to accelerate | [P] `107623-cant-fast-forward-rewind-a-video/`, 174 replies | Has hold to accelerate with thumbnails. |
| Judder and the wrong frame rate | [P] `139651-...` | Has frame rate matching (0.3). Off by default. |
| Resume starts from the beginning on Fire TV | [P] `146160-movies-dont-resume-they-start-from-beginning/`, 78 replies | Resume comes from Silo, with a rewind. Covered by tests. |
| Soft artwork | [P] `149838-...` | Worth a check on a 4K Fire TV. Not verified in this pass. |
| Continue Watching capped at 24 | [F] `150745-...` | Not capped in the app. |
| Asked to sign in every time | [F] `150939-...` | Session kept, with token refresh (0.6). |
| Accidental "mark unwatched" on a whole series | [F] `148860-...` | **Gap.** No confirm step. See idea 4. |
| Long rows have no visible end | [F] `150486-...` | **Gap.** See idea 2. |

## 3. Ideas the app lacks, ranked

Ranked by evidence of demand, weighted by fit to a Fire TV client with no server change. Sizes are estimates.

### Small

**1. "Your next film" in Continue Watching.** For each collection or saga you started, offer the next unwatched film. A "drop" action hides it until you watch from that set again.
- Emby: Like 27, Agree 13, 55 replies. Also "Sagas to continue" (2026-07-15) [F] `148663-continue-watching-collections/`.
- Kodi: TMDb Helper: "watching only The Empire Strikes Back still recommends Return of the Jedi rather than A New Hope" [P] [wiki](https://github.com/jurialmunkey/plugin.video.themoviedb.helper/wiki/Lists-Sync-Next-Movies).
- Fit: the saga roads already hold this. One Home row.

**2. A clear end to long rows.** Cap a row, then a distinct "See all" tile opening a grid.
- "with a remote that means pressing right 100+ times... she assumes what she sees at the start is all there is" (2026-10-30) [F] `150486-emby-for-android-on-tv-optional-see-all-tile-at-the-end-of-long-home-rows/`.
- Emby's own tile was missed: "it definitely looks at first glance like it's just another entry". The tile must look different from a poster.

**3. Hold OK for 2x, and speed kept per series.**
- Infuse tvOS 8.3.2: "Hold select button to temporarily enable 2x playback speed" [F] [Firecore releases](https://firecore.com/releases).
- Emby: Like 30, 128 replies. "I find 1.15x to be ideal"; "Preserving playback speed from one item to the next" [P] `47559-ability-to-adjust-playback-speed/`.
- Emby developer caveat: speed "cannot be changed when bitstreaming". The app must say so plainly when a surround bitstream blocks a speed change.

**4. Confirm before marking a whole series or season.**
- [F] `148860-add-a-are-you-sure-pop-up-when-marking-a-series-or-season-as-watched-or-unwatched/`.

**5. "Still watching?" by episode count, and once at bedtime.**
- "Maybe an option to check after 2 or 3 episodes" (2026-08-17) [F] `149207-request-custom-settings-for-are-you-still-watching/`.
- Kodi Up Next: "Ask once a night, at an episode change between bedtime and 6:00 in the morning" [F] [Up Next](https://github.com/im85288/service.upnext).
- Ghost streams: "firetv users leaving ghost streams going when they turn off their tv" (2026-07-01). The app already stops the stream when it leaves the foreground.

**6. Subtitle peek, refined.** Two rules from Emby's developer: skip the peek when it would restart the stream, and with forced subtitles on, switch from forced to full for the stretch.
- [F] `148498-subtitles-on-rewind/`. The first rule is in 0.24. The second is not.

**7. Subtitles by context.** On when the audio language differs from yours. A picker limited to your languages.
- Apple tvOS 18 [F] [Apple](https://www.apple.com/newsroom/2024/06/updates-to-the-home-experience-elevate-entertainment-and-bring-more-convenience/). Stremio 6.2.0: "Show only preferred languages for subtitles" [F] [Stremio](https://blog.stremio.com/stremio-tech-update-92-subtitle-auto-sync-and-many-other-features/). Stremio "Auto select forced subtitles": 26 thumbs-up.
- Subtitles on mute is unreliable on Fire TV, where the television often owns the volume. Inferred, not tested.

**8. Spoiler shield for film plots, and expandable synopsis.**
- Kodi hides "Movie plot", "Episode plot" and "Episode thumb" separately [P] [Kodi strings](https://github.com/xbmc/xbmc/blob/master/addons/resource.language.en_gb/resources/strings.po).
- Stremio: "It's too short on Android TV... you can't really understand what a title is about", 56 thumbs-up, 22 comments [F] [issue 1556](https://github.com/Stremio/stremio-features/issues/1556).

**9. A standing version rule.** "Prefer 1080p" or "prefer Dolby Vision" per Fire TV.
- "I would like to set 1080 to default so users have to select 4k" (Like 5) [P] `55013-default-multiple-version-selection/`.

**10. Sort value under posters, and a sort by episodes left.**
- Shipped in Emby Android TV 2.5 (Like 20, 2026-10-09) [F] `150157-...`.

**11. Remote shortcuts.** Back on Home jumps to the top. Double OK in the player returns to the last title or channel. Lists open on the first unwatched episode.
- Netflix: "Press the back button on your remote to quickly get back to the menu at the top" [F] [Netflix help](https://help.netflix.com/en/node/321880164349028). Channels 4.8.0: "Double-click center button in the player to jump to last channel" [F] [Channels](https://getchannels.com/fire-tv/). Emby: Like 29, 129 replies [P] `71891-programmable-remote-keymapping/`.

**12. Incognito playback.** Play without writing history or progress.
- VLC 3.6.4 beta: "Add the incognito mode on TV" [P] [VLC NEWS](https://github.com/videolan/vlc-android/blob/master/NEWS).
- Fit: the channel streams in 0.24 already ask Silo to keep no progress. The same switch works for any title.

**13. Timeline polish.** Chapter names on the bar. A thin progress line when idle.
- uosc: "When timeline is unused, it can minimize itself into a small discrete progress bar" [P] [uosc](https://github.com/tomasklaen/uosc).

**14. Dim controls on HDR displays.** Shipped by Emby [F] `150157-...`. Infuse 8.2: "HDR subtitles brightness setting" [F].

**15. Zoom memory per series.** "having to do this every time a new episode starts" (2026-10-01) [F] `149979-remember-zoom-setting/`. The app has no zoom control yet, so this is two steps.

### Medium

**16. Simple mode.** A locked profile mode: large cards, a thick focus border, OK plays at once, back to Home when playback ends, no settings, PIN to leave.
- Kids Mode: Like 17, Agree 4, 29 replies, 2017 to 2026-11-17 [P] `45632-kids-mode-feature-request/`.
- "Both of my parents are over 80, and one of them suffers from dementia. They have difficulty operating the app" (2026-11-15) [F] `150727-elderly-optimized-uiux/`.
- Kodi: Aeon Nox SiLVO "Kiosk mode".

**17. Rule-based Home rows.** Each row a saved query: type, library, genre, tag, play state and sort, with its own card shape.
- The most-reacted request in Emby's forum: Like 155, Agree 19, 175 replies, 2016 to 2026-11-30 [P] `36916-smart-playlistsviews/`.
- Fit: the Categories engine already runs such queries. The Home rows editor lacks a "make my own row" step.

**18. Row switcher.** One Home row with a left and right selector to swap its content.
- Arctic Fuse 3: "One row with a selector to switch widgets". Nimbus: "stacked widgets are like having 20 widgets in 1" [F] [Arctic Fuse 3](https://github.com/jurialmunkey/skin.arctic.fuse.3), [P] [Nimbus](https://github.com/ivarbrandt/skin.nimbus).

**19. Bookmarks with thumbnails.** Your own marks in a film, beside the chapters.
- Kodi "Create bookmark". VLC 3.6.4: "New bookmark navigation".
- Stored on the Fire TV. Sync across devices needs the server.

**20. Filmography with "on your server" marks, reachable from the player's cast.**
- Headline of Emby Android TV 2.5. "How many of their movies are marked as in my collection?!" [F] `149763-filmography-add-in-collection-indicator/`.
- The person page shows titles on your server. Titles you lack need an outside credits source.

**21. Seasonal themes beyond December.** Arctic Fuse 3: Christmas from 7 December to 7 January, Halloween from 1 October to 1 November, with falling props [F].

**22. First-run presets and searchable settings.** Arctic Fuse 3 wizard: "My library", "Discover", "Minimal" [F].

**23. Continue Watching on the Fire TV home screen.** Emby feeds Android's "Play Next" row. Whether Fire OS offers an equal row to sideloaded apps was not checked.

### Large or blocked

| Idea | Evidence | Blocker |
| --- | --- | --- |
| Video keeps playing behind the browse pages | Arctic Fuse 3, Aeon Nox SiLVO, Channels PiP | One player surface shared across every page. A deep change to navigation. |
| Ambient glow in the letterbox bars | Infuse 8.3.3. Reactions split: "awesome" and "I really hate ambient mode" | Media3 gives no cheap frame access on a SurfaceView. |
| Recommend a title to another user | Emby: Like 92, Agree 9 [P] `24045-...` | Needs shared storage on the server. |
| "Recap so far", who is on screen | Prime Video X-Ray Recaps, Apple InSight | Needs time-coded data or a generative service. |
| Ratings row you compose, critics consensus, awards | Nimbus, Arctic Fuse 3, Infuse 8.5.7 | Outside data and API keys. |
| Extras shelf: deleted scenes, featurettes | Infuse 8.4. Emby request with 110 replies | Silo would need to expose extras. |
| Home automation hooks on pause and credits | CinemaVision, PreShow Experience | Possible in the client as plain HTTP calls. Niche, and a security surface. |

## 4. Proposed 0.25

Ten items, picked for demand, low risk and no server change:

1. "Your next film" row in Continue Watching (idea 1).
2. "See all" end tile on long rows (idea 2).
3. Hold OK for 2x, speed kept per series, and a plain note when a bitstream blocks speed (idea 3).
4. Confirm before marking a series or season (idea 4).
5. "Still watching?" after a chosen number of episodes (idea 5).
6. Forced to full subtitles on a jump back (idea 6), and subtitles on when the audio language differs (idea 7).
7. Incognito playback (idea 12).
8. Expandable synopsis, and film plots in the spoiler shield (idea 8).
9. Simple mode for kids and older viewers (idea 16).
10. Make your own Home row from a saved query (idea 17).

Simple mode and custom rows are the two that change how a household uses the app. The other eight are polish.

### What shipped

Version 0.25.0 was taken by Networks, so the list shipped as 0.26.0. All ten items are in. Limits to know:

- Item 1 reads the saga roads only. Server collections and box sets have no list-all call the app uses, so they do not feed the row yet. The roads cost one server question per saga, four at a time, and the answer is kept for ten minutes.
- Item 2 caps a row at 20 cards. Rows built on the Fire TV hold at most 30 titles, so their grid shows 30. Server rows ask Silo for up to 200.
- Item 3 detects a locked speed from the audio track's format (anything other than PCM). No receiver was on hand to test against.
- Item 5 adds a count and a bedtime. The bedtime rule asks once a night, after twenty minutes without a button press.
- Item 6 fills in only when no subtitle is chosen. Silo's own "Subtitles: Automatic" profile setting still decides first.
- Item 9 has a four-digit PIN kept as a hash on the Fire TV. Clearing the app's data resets it.
- Item 10 has type, library, genre, play state, decade, IMDb floor, order and card shape. No tag rule: the app knows no tag field in Silo's query. Rows are per profile and per Fire TV, not synced.

## 5. Kodi skin ideas worth a look

Design notes, not features. From label files and READMEs.

- **Arctic Fuse 3**: hubs, each with its own spotlight and rows. Up on the first row moves to the next hub. The focused card "opens out into a wide card". A line above the plot you choose: tagline, genre or director. Episode tags such as "Season Premiere" and "Mid-Season Finale". Generated fallback art for genres and studios in named styles.
- **Arctic Zephyr Reloaded**: "Only display widgets when pressing up". "Show detailed info when video starts". An IMDb Top 250 position badge.
- **Aeon Nox SiLVO**: "Press LEFT to show Plot, Press RIGHT to show Cast". Physical-media cases over posters. Library statistics on Home. A "Best picture winners" row.
- **Titan Bingie**: a rotating spotlight with "Press UP to Play Trailer". Spotlight content from recommendations. A "New Episodes" mark.
- **Nimbus**: colour-adaptive backgrounds and a vertical ratings panel.
- **Embuary**: the person page shows a "local media count".
- **TMDb Helper**: a colour pair from the poster, "main colour of image and a complimentary triadic colour using a 120 degree hue shift". Watch counts per day and month for bar charts.
