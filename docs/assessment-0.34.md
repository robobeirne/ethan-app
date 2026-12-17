# Aurora 0.34.0: full assessment, scores and plan

12 December 2026. Covers the app as it stands at 0.34.0, then the plan to close the gaps. Section 8 re-scores the app after the work. Section 9 re-scores 0.37.0.

## 1. Verdict

Aurora 0.34.0 is a deep, careful Fire TV client. On features it leads every media-server client in this study. On design it is competent and anonymous: hide the logo and the Home screen reads as Netflix from 2022. The app's best ideas (the Lounge) sit behind the tenth icon of an eleven-icon rail. Nothing has run on a real television, and the newest Fire TV sticks cannot install it.

| Area | Score at 0.34.0 | One line |
|---|---|---|
| Design craft (14 criteria) | 6.9 | Strong focus, density and player. Weak identity, long rail, promo-first Home. |
| Product and position (6 criteria) | 5.3 | Best feature depth in class. No store, no Vega OS, no hardware proof. |
| Overall (20 criteria, equal weight) | 6.4 | Good enough for friends. Not yet the boldest app on the shelf. |

## 2. Method

| Track | What was done | Where |
|---|---|---|
| Click-through | All 215 screens the test suite renders, viewed on 14 contact sheets, key screens at full size (1920 x 1080, demo library). | Section 4 |
| Code read | Theme, rail, Home, Lounge, onboarding, title page, player chrome. | Cited per criterion |
| Design research | Netflix, Prime Video, Apple tvOS 26, Google TV, Fire TV, Roku, Disney+, Max, Plex, MUBI, Criterion, Tubi, 2024 to 2026. Android TV, Fire TV and tvOS guidance. Survey data. | [research/design-2026-12.md](research/design-2026-12.md) |
| Client research | Plex, Jellyfin Android TV 0.20, Wholphin 1.1, Moonfin 3.1, Emby 2.5, Infuse 8.5, Kodi, Stremio, Silo's own clients. | [research/clients-2026-12.md](research/clients-2026-12.md) |

Limits. No screen was viewed on a television. No latency, memory or frame time was measured on a Fire TV. Motion was judged from code, not from sight. Scores for motion, performance and accessibility stay capped until a hardware run.

## 3. Rubric and scores

The 14 design criteria come from the design research (section 7 of that file), each with a stated 10 out of 10. The six product criteria come from the client research. A score moves only on evidence in the code, a test or a screenshot.

### 3.1 Design craft

| # | Criterion | 10 out of 10 looks like | Bar-setter | 0.34.0 | Evidence | Gap |
|---|---|---|---|---|---|---|
| 1 | Time to content | The title in progress is focused at launch. Resume in two presses or fewer. | Roku 2026 home, tvOS 26 | 6 | Home focuses Play on the server's promoted pick. Continue Watching is the first row, one press down. | Launch lands on a promotion. Roku's Harris Poll figure: 82% want their show first. |
| 2 | Navigation | Left rail, five to six labelled destinations, Back to rail then exit. | Android TV guidance, Netflix November 2026 test | 6 | Left rail. Back opens the rail, then Home, then exit. | Eleven destinations. Icons carry no labels until the rail opens. Four icons need a guess. |
| 3 | Focus | One unmistakable focus, same treatment everywhere, positions remembered. | tvOS | 8 | One `Focusable`: white ring, 1.06 scale, artwork halo. Back returns to the poster, with tests. | Not checked at three metres. |
| 4 | Density and cards | Five to six items per row with a peek. A true library grid. | tvOS 26, Netflix test | 8 | 5.5 cards per row, six posters per grid row, A to Z rail. | Home uses landscape cards only. |
| 5 | Hero and preview | One stage follows focus. Still first, video late and muted, tiles static. | Netflix test, Android immersive list | 8 | Billboard follows focus. Preview waits 3 s. One setting turns previews off. | Billboard has no time awareness. |
| 6 | Typography | Nothing under 28 px. Five to six sizes. A display face with character for titles. | tvOS, MUBI, Tubi | 7 | Smallest text 28 px. Bebas Neue for page names and the Lounge. | Nine sizes. The display face stops at the Lounge door. |
| 7 | Colour and ambience | Dark base that takes its mood from the focused art. No banding. | Plex Artwork Colors | 7 | Home and title pages wash in the artwork's colour. Focus halo follows the art. | Grids, lists, Settings and first-run screens are flat near-black. The accent is Netflix red. |
| 8 | Motion | Motion explains where you went. Never delays input. Fades under reduced motion. | tvOS, Prime Video | 6 | Three duration tokens. Reduced motion follows Fire OS. | No transition ties a poster to its page. Unseen on hardware. |
| 9 | Title page | Full-bleed art. Decision facts above the fold. Play focused on arrival. | Netflix, JetStream | 7 | Full-bleed art, four score sources, named Play, inline episodes. | Seven text lines at one weight. No end time. Cast as text. |
| 10 | Player chrome | Small controls. Seek on first press. Audio and subtitles one press away. | tvOS 26, YouTube | 8 | Clean transport, chapter thumbnails, end time, skip intro with undo, intermission, sleep timer. | Settings panel is a long list. |
| 11 | Performance | Key press under 100 ms. Focus under 200 ms. First frame under 1.5 s. | Amazon Vega KPIs | 5 | Baseline profile, off-thread art, warmed Home. | No number measured on any stick. |
| 12 | Accessibility | Every element labelled. System text scale and caption preferences honoured. | HBO Max, VoiceView guidance | 6 | Every target is a button with a spoken name. Reduced motion. | Never run with VoiceView. No orientation text per screen. |
| 13 | Identity and voice | Recognisable from one screenshot with the logo hidden. An editorial voice. | MUBI, Criterion, Tubi | 5 | The Lounge has a voice: sagas as roads, a blind ticket, an advent calendar. Copy is plain and exact. | The name is Aurora and nothing shows an aurora. The brand mark is a red square. The Lounge never reaches Home. |
| 14 | Respect and control | No ads. No autoplay sound. A choice of look. No forced change. | Plex 2021 look options | 9 | No ads, no tracking, a switch for nearly every behaviour. | No stated promise to keep a classic look across redesigns. |

Design average: 6.9.

### 3.2 Product and position

| # | Criterion | 10 out of 10 looks like | 0.34.0 | Evidence | Gap |
|---|---|---|---|---|---|
| 15 | Feature depth | The whole household loop in the TV app: discover, request, calendar, kids, PIN. | 9 | Requests, Coming Up, Kids mode with its own face, PINs, collections, 100+ lists, networks, studios. All native, no plugin. | No watch together. No dual subtitles. No phone sign-in. |
| 16 | Differentiation | Things no rival has, placed where every user meets them. | 7 | Sagas, Directors, Channels, Movie Night, Quiz, Blind Ticket, Time Machine, Advent, Year review, Badges. No client in the study has this set. | Hidden behind one rail icon. |
| 17 | Playback trust | Adapts to the device and says what it does. | 7 | Direct-play evidence, Dolby Vision handling, frame-rate match, stream info with transcode reason. | Proven by tests only. |
| 18 | Platform reach | Every current device in the family. | 3 | Fire OS APK. | Vega OS sticks cannot install it. Android TV untested. |
| 19 | Distribution | One click in the store. | 4 | GitHub releases, verified in-app updater. | No Amazon Appstore listing. Rivals are all in the store. |
| 20 | Proof on hardware | Measured on the slowest supported stick. | 2 | 558 unit and screenshot tests. | Zero device runs. |

Product average: 5.3.

## 4. Click-through findings

First run. The connect screen is a small panel on a flat ground. The profile picker is four flat squares under "Who's watching?". Neither says whose app this is. The taste picker is the strongest first-run screen.

Home. The billboard is rich and legible: title art, facts, four scores, synopsis. The ambient colour works. The layout is the 2018 to 2024 Netflix pattern. Nothing on Home knows the time, the day or the season. The Lounge's inventions do not appear.

Rail. Eleven icons at 20 dp with no labels until focus enters. The smiley (Kids), four squares (Categories), calendar (Coming Up) and ticket (Lounge) need a guess.

Films and Series. Chips, Genres and Decades strips, rows. Clear. The first poster row now sits below the fold.

Kids. Kids mode has its own face: round type, blue-violet ground, a greeting. The best-branded part of the app after the Lounge.

Grids and lists. Six posters per row, honest sorts, A to Z rail. Flat ground. My List with few titles leaves two thirds of the screen empty.

Categories. More than 100 lists. Lists the server cannot fill still show as tiles reading "None on your server yet". Networks and Studios pages are strong.

Title page. Complete. Flat hierarchy. No "ends at".

Player. The best screen in the app. Intermission, post-credits note, second feature, sleep timer, per-series speed, subtitle timing: no rival has the set.

Lounge. The most original and best designed part. Marquee type, colour, tickets, roads, a bracket, a year review.

Settings. Exact copy. Sub-pages use the left 40% of the screen.

Across the app. Two visual languages: a plain library and a bold Lounge. They do not meet.

## 5. Positioning

| | Aurora 0.34.0 | Closest rival | Read |
|---|---|---|---|
| Features | Requests, calendar, kids mode, PIN, lists, networks, Lounge | Moonfin 3.1 (broadest, many extras need a server plugin) | Aurora leads for a Silo household. Everything is native. |
| Player | Direct-play evidence, DV handling, frame-rate match, intermission | Moonfin, Wholphin (MPV option), Infuse | Level on paper. Rivals are proven on devices. |
| Home | Billboard and rows, user rows, row gallery | Emby 2.5, Plex | Level. Plex's forced redesign and backlash is the lesson: keep density, keep the rail, keep an opt-out. |
| Identity | None | Plex (artwork colours), Infuse (polish) | No media-server client owns a look. This is open ground. |
| Reach | Fire OS sideload | All rivals are in the Amazon Appstore | Aurora trails. |
| Silo itself | Fire TV client | Silo's own Android TV app (work in progress), no official Fire TV client | Aurora fills a real hole. |

Where Aurora wins today: feature depth, the Lounge, Kids mode, respect for the user.
Where Aurora loses today: reach, proof, first impression, identity.

The open position: the client with a face. Every rival looks like a streaming service from memory. A client recognisable from one screenshot, fast, with a household's rituals on its front page, has no competitor in this set.

## 6. Gaps, ranked

Ranked by rubric points gained per unit of risk. Items 1 to 8 need no hardware.

| Rank | Gap | Criteria | Move |
|---|---|---|---|
| 1 | No identity | 13, 7, 6 | Give the name a body: an aurora of light on every ground, in the brand's colours at rest and in the artwork's colours in focus. Retire Netflix red. |
| 2 | Launch lands on a promotion | 1 | Home opens on the title in progress, with Resume focused. |
| 3 | The Lounge is hidden | 16, 13 | A "Tonight" programme on Home: live tiles from the Lounge with times. |
| 4 | Bland first run | 13 | Connect, sign-in and profile screens under the aurora, with a greeting by time of day. |
| 5 | No time awareness | 5, 9 | "Ends 22:47" on the billboard and the title page. |
| 6 | Long, mute rail | 2 | Fewer destinations. Labels a viewer does not have to hunt for. |
| 7 | Dead tiles | 4 | Hide lists the server cannot fill. |
| 8 | No opt-out promise | 14 | A Classic look switch, kept across redesigns. |
| 9 | No hardware proof | 11, 12, 17, 20 | Run the device test plan. Owner's hands needed. |
| 10 | No store, no Vega | 18, 19 | Appstore listing. A stated Vega position. Owner's decision. |

## 7. Plan

0.35.0 builds ranks 1 to 5, 7 and 8. 0.36.0 takes the title page and builds the instruments for rank 9: a speed page and page names for a screen reader. Rank 6, the rail, stays open: see 8.4. Ranks 9 and 10 need the owner.

## 8. Re-score after 0.35.0 and 0.36.0

Same rubric, same rule: a score moves only on evidence in the code, a test or a screenshot. Nothing here ran on a television, so the caps from section 2 still hold for motion, performance and accessibility.

### 8.1 Design craft

| # | Criterion | 0.34.0 | 0.36.0 | What moved the score | Still open |
|---|---|---|---|---|---|
| 1 | Time to content | 6 | 9 | Home opens on the title in progress with Resume in focus (`resumeLead`, test `homeOpensOnWhatYouAreWatching`). A setting restores the server's pick. | Not timed on a stick. |
| 2 | Navigation | 6 | 6 | Nothing. | Eleven destinations. See 8.4. |
| 3 | Focus | 8 | 8 | Back from a title lands on the poster even after a background refresh or a long sit (three new tests). A fix, not a new strength. | Not checked at three metres. |
| 4 | Density and cards | 8 | 8 | Category tiles the server cannot fill no longer show. | Home still uses landscape cards only. |
| 5 | Hero and preview | 8 | 9 | The billboard says when the title ends ("Ends 22:47") and marks a title in progress with CARRY ON. | Preview video unseen on hardware. |
| 6 | Typography | 7 | 8 | The display face now carries the greeting, the first-run screens and the Tonight strip, so the voice no longer stops at page names. | Nine sizes remain. |
| 7 | Colour and ambience | 7 | 9 | An aurora of light on every ground: brand colours at rest, the artwork's colour in the near curtain when a card takes focus. Screens 214 to 218. | Banding unchecked on a real panel. |
| 8 | Motion | 6 | 6 | Nothing. | No transition ties a poster to its page. |
| 9 | Title page | 7 | 8 | Cast and director as round portraits above the buttons. End time in the facts line. | Long synopsis block unchanged. |
| 10 | Player chrome | 8 | 8 | Nothing. | Settings panel depth. |
| 11 | Performance | 5 | 6 | The app measures itself: Settings, Speed on this Fire TV prints five numbers beside Amazon's bars, plus play-to-picture. The window opens on the mark, not on black. | One point only. The instrument exists. No number from a stick exists. |
| 12 | Accessibility | 6 | 7 | Every page names itself to a screen reader (`paneName`, tests on Home, Series and a title page). | Never run with VoiceView. |
| 13 | Identity and voice | 5 | 8 | Aurora green replaces Netflix red. A sky, a mark, two banners, a greeting by time of day, a Tonight programme. Hide the logo on screen 214 and the app is still recognisable. | The Lounge pages themselves keep their old dress. |
| 14 | Respect and control | 9 | 10 | Settings, Interface, Look: Classic brings back the dark ground and the red accent, with a written promise to keep the switch. | None. |

Design craft: 96 of 140 before, 110 of 140 after. Average 6.9 to 7.9.

### 8.2 Product and position

| # | Criterion | 0.34.0 | 0.36.0 | What moved the score | Still open |
|---|---|---|---|---|---|
| 15 | Feature depth | 9 | 9 | Brand logos for 236 of 283 networks, studios and kids makers. Genre and decade strips on Films, Series and Kids. Depth was already the lead. | None of weight. |
| 16 | Differentiation | 7 | 9 | The Tonight strip puts the Lounge on Home with times: tonight's channel programme, the advent door, Movie Night. The best ideas no longer sit behind the tenth icon. | The strip is new and unseen by a household. |
| 17 | Playback trust | 7 | 7 | Nothing. | Proven by tests only. |
| 18 | Platform reach | 3 | 3 | Nothing. | Vega OS sticks cannot install an APK. Owner's decision. |
| 19 | Distribution | 4 | 5 | A store listing kit: texts, three icon sizes, a screenshot list (docs/store). | No submission. A store build without the updater exists (`-Pstore=true`). Amazon's review has not seen it. |
| 20 | Proof on hardware | 2 | 3 | The speed page turns any household stick into a test bench. | Zero device runs. |

Product and position: 32 of 60 before, 36 of 60 after. Average 5.3 to 6.0.

### 8.3 Overall

| Area | 0.34.0 | 0.36.0 |
|---|---|---|
| Design craft | 6.9 | 7.9 |
| Product and position | 5.3 | 6.0 |
| Overall, 20 criteria at equal weight | 6.4 | 7.3 |

Twelve of twenty criteria moved. Of the eight at rest, three wait for a television and a hand on the remote (8, 10, 17), one waits for the owner (18), one waits for a decision on the rail (2), and three held a level already at 8 or 9 (3, 4, 15). The scores for 11, 12 and 20 moved one point each and stay capped until a hardware run.

### 8.4 What stays open, in order

1. Run the speed page on the slowest stick in the family. Five minutes. Those numbers decide criteria 11 and 20, worth up to six points together.
2. Turn VoiceView on and walk Home, a title page and the player. Criterion 12.
3. The rail. Eleven destinations against a benchmark of five or six. The honest fix folds Categories into Films and Series, Coming Up into Home and Notifications into the profile row. A household steers by habit, so this change wants the owner's yes before the family's remotes meet it. Not built.
4. A poster-to-page transition. Needs eyes on hardware to judge. Not built.
5. Amazon Appstore submission and a stated position on Vega OS. The listing kit and a store build (`-Pstore=true`, no updater, no install permission) are ready. The account and the press of Submit are the owner's.

## 9. Re-score after 0.37.0

Same rubric and the same rule as section 8. 0.37.0 is the build of section 8.4, items 3 and 4, plus the five smaller items the 0.36 table left open. Nothing here ran on a television. The caps for motion, performance and accessibility hold.

### 9.1 Design craft

| # | Criterion | 0.36.0 | 0.37.0 | What moved the score | Still open |
|---|---|---|---|---|---|
| 1 | Time to content | 9 | 9 | Nothing. | Not timed on a stick. |
| 2 | Navigation | 6 | 8 | The side menu lists seven rows where eleven stood: six places and Settings (`Tab.rail`, test `theRailHoldsSixDestinations`, screen 221). Notifications, Coming Up and the Lounge open from the profile's row (screen 222). Categories opens from a chip on Films and Series, and Back returns to the chip. | A household steers by habit. Nobody has used the new menu yet. The profile's row and Settings make eight stops, not six. |
| 3 | Focus | 8 | 8 | Back from Categories, Networks, Studios and Directors lands on the chip pressed, not on Play. A fix. | Not checked at three metres. |
| 4 | Density and cards | 8 | 9 | Home stands New on Your Server as posters between rows of wide cards (`shelfRow`, screen 224). A switch brings wide cards back. | Unseen on a television. |
| 5 | Hero and preview | 9 | 9 | Nothing. | Preview video unseen on hardware. |
| 6 | Typography | 8 | 9 | One scale: six sizes for reading, six for display. Twelve sizes where thirty-five stood. Text at 12 and 13 is 14 now, so nothing read is under 28 pixels. `TypeScaleTest` reads the source and fails on a size off the scale. | Three counts inside badges stay at 7 and 9. |
| 7 | Colour and ambience | 9 | 9 | Nothing. | Banding unchecked on a real panel. |
| 8 | Motion | 6 | 7 | A page opens out of the card pressed and folds back into the card on Back (`Lift`, tested in `TrackBTest`). A switch and Reduce motion turn the move into a fade. The speed page counts the frames of every page turn. | Capped. Motion judged from code and tests, not from sight. The move scales whole pages, the side menu included. |
| 9 | Title page | 8 | 9 | The tagline leads. The first sentence of the synopsis is bright, the rest dim (`leadOf`, `taglineOf`, screen 05). | A title without a tagline and with one long sentence still shows a block. |
| 10 | Player chrome | 8 | 9 | The Playback panel lists its parts with what each stands at and opens one at a time. Nothing scrolls (screens 177 and 226, test `thePanelListsItsPartsAndOpensOneAtATime`). The test found an old fault: a panel opened with the Info key left the arrows to the film behind. Fixed. | Speed now takes the same presses as before. Sleep timer takes fewer. Not timed with a remote. |
| 11 | Performance | 6 | 6 | A seventh line on the speed page. An instrument, not a result. | No number from a stick exists. The new move adds work per page turn. Unknown cost. |
| 12 | Accessibility | 7 | 7 | Nothing. The profile's row says its unread count to a screen reader. | Never run with VoiceView. |
| 13 | Identity and voice | 8 | 9 | Advent, Movie Night, Channels, Blind Ticket, Your Year and Can't Decide stand under the sky. The profile has a page that greets by the hour. | The Sagas road and the quiz keep their own grounds by design. |
| 14 | Respect and control | 10 | 10 | Each change of 0.37 that alters a habit has a switch: the page move, the poster shelf. The rail has none. | The rail change has no way back. |

Design craft: 110 of 140 before, 118 of 140 after. Average 7.9 to 8.4.

### 9.2 Product and position

No criterion moved. 0.37.0 is a design release. Feature depth 9, differentiation 9, playback trust 7, platform reach 3, distribution 5, proof on hardware 3. 36 of 60. Average 6.0.

### 9.3 Overall

| Area | 0.34.0 | 0.36.0 | 0.37.0 |
|---|---|---|---|
| Design craft | 6.9 | 7.9 | 8.4 |
| Product and position | 5.3 | 6.0 | 6.0 |
| Overall, 20 criteria at equal weight | 6.4 | 7.3 | 7.7 |

Seven criteria moved, eight points in all. The estimate given before the work was up to ten points. Two points did not arrive: motion stays capped at 7 until someone watches the move on a stick, and performance gained an instrument and no result.

### 9.4 What stays open, in order

1. Run Settings, Speed on this Fire TV on the slowest stick in the family after opening ten titles. Read Page turns, Frames on time and Key press to screen. Those lines decide criteria 8, 11 and 20, worth up to seven points together. If Page turns misses, switch Pages open from the card off and read the lines again.
2. Turn VoiceView on and walk Home, the profile's page, a title page and the player. Criterion 12.
3. Watch the family use the new side menu for a week. If Notifications or the Lounge go unfound, the profile's row needs a clearer name. Criterion 2.
4. Owner's decisions, unchanged from 8.4: a family GitHub release, an Appstore submission, a position on Vega OS. Criteria 18 and 19.

Design craft at 8.4 leaves 22 points on the table. Eleven of those sit behind a television: criteria 1, 3, 5, 7, 8, 11 and 12 each name a hardware check as the open item. The rest are single points on criteria already at 9.

## 10. First numbers from a television, and 0.37.1

13 December 2026. 0.37.0 ran on a Fire TV stick against a real Silo server. Section 9 asked for this run. It changed three scores down and two up, and it found two faults no test here had.

### 10.1 What the stick showed

| Line on the speed page | Read | Bar | Verdict |
|---|---|---|---|
| Start to first picture | 0.7 s | under 1.5 s | Meets |
| Start to Home | 2.9 s | under 8 s | Meets |
| Key press to screen | 20 ms | under 100 ms | Meets |
| Frames on time | 89.2% | over 99% | Misses |
| Page turns | 65.4% | over 99% | Misses |
| Memory | 83 MiB | under 400 MiB | Meets |
| Play to picture | not read | none published | Play failed |

Two faults:

1. Play failed on a title, with "can't reach your Silo server. Check your network." The server had answered. Its watch page spells a skip marker's ends `start_seconds` and `end_seconds`. The app read `start` and `end`, as on a title's page, and could not read the watch page of any title with a marker. Confirmed in Silo's source (`WatchMarker`, internal/apiv2/watch.go) and in the app's model (`TimeRange`). The app's own test fed the wrong spelling. What is not confirmed: the title in the photo is not known to carry a marker. The fault is certain. Its being the fault in the photo is the most likely reading, and 0.37.1 names the answer and the place on screen if another cause remains.
2. Kids mode, Series: "Silo refused this request (400). The cursor is malformed, tampered with, or belongs to a different query." Silo signs a cursor over the page size (`CursorScope`, internal/apiv2/cursor.go and catalog_items.go). Kids mode drops titles from each page, the library read then asked its last page for a smaller size, and Silo refused the cursor. Confirmed in both sources and reproduced in tests with a server that signs cursors the same way.

### 10.2 Scores, restated

| # | Criterion | Section 9 | 0.37.0 as measured | 0.37.1 | Why |
|---|---|---|---|---|---|
| 1 | Time to content | 9 | 9 | 9 | Timed now: 0.7 s and 2.9 s. The open item of section 9 is closed. |
| 8 | Motion | 7 | 6 | 6 | A third of the frames of the page move came late. 0.37.1 blends one page at a time for a tenth of a second. Not measured again, so no point is claimed. |
| 11 | Performance | 6 | 5 | 5 | Four bars met with room. Two frame bars missed by a wide margin. 0.37.1 cuts three costs found by reading the code: two blended pages per frame, six fills of the screen, every card composed again on a change of focus colour. Not measured again. |
| 17 | Playback trust | 7 | 3 | 6 | On 0.37.0 a title with a marker did not start on a real server, and the message sent the viewer to check a network that worked. 0.37.1 reads both spellings, tests the watch page as Silo writes it, and words an unreadable answer as what it is. Held at 6 until a film is seen to start on the stick. |
| 20 | Proof on hardware | 3 | 5 | 5 | Six lines read on a stick. Hardware found two faults in a day that 600 tests had not. Play to picture and VoiceView are still unread. |

Design craft: 118 of 140 in section 9, 116 as measured and after 0.37.1. Average 8.3.

Product and position: 36 of 60 in section 9, 34 as measured, 37 after 0.37.1. Average 5.7, then 6.2.

Overall, 20 criteria at equal weight: 7.7 in section 9, 7.5 as measured, 7.65 after 0.37.1.

The lesson for the rubric: section 9 scored playback trust at 7 without a film having started on real hardware. A cap applies from here on. Playback trust stays at 6 or under until Play to picture has a number from a stick.

### 10.3 What stays open, in order

1. Install 0.37.1 on the same stick. Press Play on an episode of a series with intro detection. Read what the screen says if playback fails: the message now names the answer the app could not read.
2. Open Kids mode, Films and Series. Scroll a grid past 300 titles.
3. Use the app for five minutes, open ten titles, then read Frames on time and Page turns. If Page turns stays under 90% the app switches to a short fade by itself after twelve moves and says so on that page.
4. Read Play to picture after the first film starts.
5. Items 2 to 4 of section 9.4, unchanged.

## 11. A full product assessment on two Fire TV Cubes, and 0.38.0

13 and 14 December 2026. A second assistant, wired to two Fire TV Cubes, ran 0.37.4 for three and a half hours against the household's own Silo server. It worked from a written brief: 15 tasks counted in remote presses, 12 titles played for five minutes each, a 30 minute untouched run, five cold starts, two frame walks, and a check of every claim made for 0.37.1 to 0.37.4. It changed no code. This section folds its report into this one, states what 0.38.0 does about each finding, and holds every score at what the device showed.

The raw logs and screenshots of that run name the server and the household's titles. They stay off this repository. Titles are left out below.

### 11.1 Device and conditions

| Item | Value |
|---|---|
| Devices | Two Fire TV Cubes, model AFTR, Fire OS 7.7.1.3 (Android 9), 1989 MB memory |
| Network | Wi-Fi, 5 GHz, link 702 Mbps |
| Display | 3840x2160 at 59.94 Hz, HDR10 and HLG |
| App | 0.37.4, build 49, release signing |
| Limit | The television was off for most of the run. Frame figures are "no TV" figures. Nobody saw the screen, so drawn subtitles, sound format at the receiver and VoiceView are untested. |

### 11.2 Bars used, with sources

| Area | Bar | Source |
|---|---|---|
| Launch to first frame | under 1.5 s | Amazon Vega KPI guide, https://developer.amazon.com/docs/vega/2.0/measure-app-kpis.html |
| Launch to fully drawn | under 8.0 s | same |
| Key press to response | under 100 ms | same |
| Frames on time | over 99% | same |
| Time to first video frame | under 2.5 s | same |
| Memory in foreground | under 400 MiB | same |
| Loading shown, Back behaviour | Loading over 15 s must be shown. Back closes dialogs. | Fire TV test criteria, https://developer.amazon.com/docs/app-testing/test-criteria.html |
| Text size, safe zone | Body text 14sp or more. Content inside the inner 90%. | Fire TV design guide, https://developer.amazon.com/docs/fire-tv/design-and-user-experience-guidelines.html |
| Back with a side menu | Back returns to the previous place | Android TV navigation guide, https://developer.android.com/design/ui/tv/guides/foundations/navigation-on-tv |
| Slow and frozen frames | Slow is over 16 ms. Frozen is over 700 ms. | Android vitals, https://developer.android.com/google/play/vitals/render.md.txt |
| Video start | under 2 s acceptable, over 4 s people leave | Mux, https://www.mux.com/articles/video-analytics-for-developers-guide |
| Re-buffer share | under 1% target, over 3% serious | Mux, https://www.mux.com/articles/live-streaming-analytics-the-metrics-that-actually-matter |
| Buffer defaults | 50 s, 1 s to start, 2 s after a re-buffer | Media3 `DefaultLoadControl` source |
| Janky frame share | No official bar found. The brief's cap of 10% is used. | none |

### 11.3 What the Cubes measured

| Measure | Read | Bar | Verdict |
|---|---|---|---|
| Launch to first screen, median of five | 847 ms | under 1.5 s | Meets |
| Launch to Home usable | 2.6 s by the app's page, 7.3 s as an upper bound over adb | under 8 s | Meets |
| Key press to screen | 22 to 25 ms | under 100 ms | Meets |
| Frames on time, two walks of 8,300 to 8,700 frames | 84.6% and 85.9% | over 99% | Misses. Was 77.7% on 0.37.2. |
| Janky frames | 15.7% and 14.3% | 10% cap | Misses. Was 22.8%. |
| Frozen frames | 0 | 0 | Meets |
| Memory | 124 to 262 MB | under 400 MiB | Meets |
| Play to picture, 12 titles | median 5.1 s, range 1.9 to 42.1 s | under 2.5 s | 3 of 12 meet. 4 took over 12 s. |
| Re-buffer share, 30 minute run | 0.5% | under 1% | Meets, on a stream that arrived steadily |
| Crashes in 3.5 hours | 0 | 0 | Meets |

Playback, 12 titles:

| Check | Result |
|---|---|
| Started | 12 of 12 |
| Resumed at the saved place | 8 of 10. Both misses carry a watched tick. |
| Five minutes untouched | 7 of 12 clean. Four froze or stuttered for minutes. One froze after a rewind. |
| Recovered alone from a stall | 0. A long jump forward got three going again. |
| Jumps landed where asked | Yes, on every title read. Rapid presses are lost while a server-made stream reopens. |
| Subtitles turned on | 2 of 3 ended in a freeze. |
| Passed all checks | 4 of 12 |

Every freeze looked the same in the log: the player buffering, under one second held ahead, 0 to 1 MB of a 281 MB budget in use. In two cases the server sent nothing for up to 43 s. The slow titles were slow to start as well. Two causes overlap: some files leave the server or its storage slowly, and the app never asked again.

Tasks, 15 in all: 8 passed, 6 failed, 1 was not run.

| Task | Presses | Result | The big apps, estimated |
|---|---|---|---|
| Resume the show in progress | 1 | Pass | 2 to 4 |
| A film for tonight, well rated | 18 | Pass | 8 to 15 |
| Everything from one studio, network, director | 9 to 10 | Pass | Not offered as browsing |
| A kids film for a six-year-old | 17 | Pass | 6 to 10 |
| Find a title by name | 27 to 29 | Fail on presses. Three letters listed people and no title. | 10 to 20 typed |
| Subtitles on, size, audio track | about 40 | Fail. Six presses into the player, size in Settings, and the freeze. | 3 to 5 |
| Jump to the middle of a film | about 90 single presses | Fail on presses. A held key could not be sent. | hold to scrub |
| Coming Up | 7 | Fail. 422 on every chip. | 3 to 5 |
| Reach a request screen | none found | Fail | Not offered |
| Check for an update | 27 | Fail on presses, 2 over | Not offered |

Against Netflix and Prime Video the app wins on resume (one press) and on browsing by studio, network and director, which neither offers. It is level on browsing. It loses on search by name, on reaching subtitles, and on playback that keeps going.

### 11.4 Scores

A score moved only on what the Cubes showed. Nothing was added for 0.38.0: its fixes have not run on a device.

| # | Criterion | Section 10 | 0.37.4 on the Cubes | Why | What 0.38.0 does. No point claimed. |
|---|---|---|---|---|---|
| 1 | Time to content | 9 | 9 | 847 ms to first screen. One press to resume. | Nothing. |
| 2 | Navigation | 8 | 7 | Series pages took two Backs. Back on the side menu jumped to the hero. The update check sat 27 presses away. | All three answered. |
| 3 | Focus | 8 | 7 | Lost in the player panel after Back. Never reached the buffering offer. Forgotten in the Lounge and Categories. | All four answered. |
| 4 | Density and cards | 9 | 9 | Six posters a row, a grid of 28,299 films with filter and sort. | Nothing. |
| 5 | Hero and preview | 9 | 8 | The hero followed the title left, 3 of 4. Its "min left" line lagged the card once. | Nothing direct. |
| 6 | Typography | 9 | 9 | Body type about 29 px. Settings captions about 24 px. | Nothing. |
| 7 | Colour and ambience | 9 | 8 | Unfocused hero buttons over bright art read 3.3:1. | Nothing. |
| 8 | Motion | 6 | 6 | The app's own Page turns line read 14% to 67% on time. | Nothing. |
| 9 | Title page | 9 | 8 | For 3 series of 10 the page named another episode than Home's card. | The page follows Home's card. |
| 10 | Player chrome | 9 | 6 | Audio and subtitles six presses in. The buffering offer could not be pressed. The panel lost focus after Back. | The offer and the panel are answered. Reach is not. |
| 11 | Performance | 5 | 6 | Frames on time 85%, was 77.7%. Capped at 6. No TV attached. | Nothing. |
| 12 | Accessibility | 7 | 7 | 223 of 224 focus stops labelled. No VoiceView walk. Capped. | Nothing. |
| 13 | Identity and voice | 9 | 9 | Any capture is recognisable. Two strings were not plain: the 422 text and audio track names. | Both strings rewritten. |
| 14 | Respect and control | 10 | 10 | No ads, no sound without a press, updates asked for. | Nothing. |
| 15 | Feature depth | 9 | 7 | Coming Up failed every time. No request screen was reached. | Coming Up fixed. Search says why no request is offered. |
| 16 | Differentiation | 9 | 9 | Studios, networks, directors and the Lounge, all inside 10 presses. | Nothing. |
| 17 | Playback trust | 6 | 4 | 4 of 12 titles passed. No stall recovered alone. Two ticked episodes restarted at 0:00. Gain: the 29 Mbps film of 0.37.2 ran clean. | Reopen on a stall, the subtitle switch and resume are answered. |
| 18 | Platform reach | 3 | 3 | Not tested. | Nothing. |
| 19 | Distribution | 5 | 5 | The in-app update check works. | Nothing. |
| 20 | Proof on hardware | 5 | 7 | Two Cubes, 3.5 hours, 12 titles, frame and memory figures. | Nothing. A retest brief goes out with the APK. |

| Average | Section 10 | 0.37.4 on the Cubes |
|---|---|---|
| Design craft, criteria 1 to 14 | 8.3 | 7.8 |
| Product and position, criteria 15 to 20 | 6.2 | 5.8 |
| Overall | 7.65 | 7.2 |

Usefulness, a second scale the brief added:

| | Score | Evidence |
|---|---|---|
| Task success | 5 | 8 of 15 tasks inside the limit |
| Effort | 6 | Resume beats the big apps. Search, subtitles and a mid-film jump cost far more. |
| Playback reliability | 4 | 12 of 12 start. 7 of 12 run five minutes clean. |
| Recovery | 3 | No stall reopened. The one offer of help could not be focused. Back always got out in one press. |
| Household fit | 6 | Kids works. Requests unreachable. No gate on leaving Kids. |

The design score fell half a point on a device that had never seen the player, the menu or the Lounge. Six of the seven drops are faults of behaviour, not of look: Back, focus and one mismatch between two pages. The look held: density, type, identity and respect kept 9 and 10.

### 11.5 Claims that did not hold

The run checked sixteen lines from 0.37.1 to 0.37.4. Nine fixes held outright and one held three times of four. Three did not hold. One fault reported on 0.37.2 was still there. Two figures were measured again: frames on time rose and stay under the bar, and Back from a Continue Watching card was mixed.

| Claim | What the Cube showed | Why the fix failed | 0.38.0 |
|---|---|---|---|
| 0.37.3: a starved stream is opened again | No reopen in 20 minutes of stalls | The rule asked for a full buffer first. Every stall on the device had an empty one. The rule was written for the one freeze seen before, a full buffer with one track starved. | Reopen on time without movement, whatever the buffer holds. Three tries, 15, 25 and 45 s. |
| 0.37.3: Back on the side menu returns to the card | Back jumped to the hero, 2 of 2. Right returned to the card. | Back moved focus one step right by geometry. From the menu the nearest thing to the right is the hero's button. Right hands focus to the page, which remembers its card. | Back does what Right does. |
| 0.37.4: a ticked title resumes at its place | Two ticked episodes started at 0:00 | The app stopped naming a start and left it to Silo. Silo's source: a progress row keeps `completed` for good, and its resume returns nothing for a completed row. Reading that source before the fix would have shown it. | The app names the saved place when a played title has one above zero. |
| 0.37.4: Home shows the title left within 4 s | 3 of 4 | One film appeared in Continue Watching later. Not explained. | Open. |
| 0.37.2 report: Home and the title page name different episodes | Still there, 3 series of 10 | 0.37.4 made Home read again after playback. The two pages still take their episode from two Silo rules. | The page follows Home's card. |

Two of the three failed fixes were written from one symptom and never run. The third rested on a guess about the server that its source contradicts. The lesson is the one section 10 drew for scores, applied to fixes: a fix is a claim until a device confirms it, and release notes now say so in a closing section.

### 11.6 Findings, in the report's order of harm

| # | Finding | Layer | 0.38.0 |
|---|---|---|---|
| F1 | Direct-play titles freeze for minutes and never recover | Player. Server or storage for the slow files. | Answered in the app: reopen at the same second. The slow files stay slow. |
| F2 | Subtitles on stops the stream, 2 of 3 | Player | Answered for server-made streams: the server opens a new stream with the subtitle. The direct-play case looks like F1 and gets the reopen. |
| F3 | The buffering offer cannot be pressed | Player UI | Answered. |
| F4 | Ticked episodes restart at 0:00 | App and Silo's resume rule | Answered. |
| F5 | Coming Up fails with 422 | App request | Answered. The app sent artwork sizes the calendar does not take. Every request was checked against Silo's contract. The box set search had the same fault. |
| F6 | Slow, uneven starts: 1.9 to 42.1 s | Server or storage | Open. The app waits and says so. |
| F7 | Back in the Audio and Subtitles panel leaves it drawn with no focus | Player UI | Answered. |
| F8 | No request screen reached. One "Not on your server" label wrong. | App data | In part. The label fault came from punctuation in a name and is fixed. Search offers a request when the server takes them, and now says why when it does not. Whether this server has requests on is the owner's to check. |
| F9 | Back does not return to the item left, five cases | Navigation | Answered: series page, Continue Watching card, side menu, Lounge, Categories. |
| F10 | A search link is ignored while the app is open | App | Answered. |
| F11 | Home and the series page name different episodes, 3 of 10 | App over two Silo rules | Answered: the page follows Home's card. |
| F12 | Three letters of a name find people and no title | Search | Answered: titles that start with the text are asked for and listed first. |
| F13 | Rapid seek presses are lost while a server-made stream reopens. Back 30 s moved 44 s. | Player | Open. |
| F14 | Frames on time 85% | Rendering | Open. |
| F15 | A 1080p version chosen for a 4K title with the TV off, unsaid. A film's audio choice not kept. | Player | Open. |
| F16 | A jump past the end ends in a source error | Player | Answered: a jump stops 10 s short of the end. |
| F17 | Update check 27 presses away. Settings does not wrap. Subtitle size not in the player. | Settings, player | In part: the list wraps. |
| F18 | Hero button contrast, caption size, cut cast names, codec names for audio tracks, the 422 text | Polish | In part: the two strings. |
| F19 | "Sign out" one press under the only avatar. No grown-up step on leaving Kids. | Profile page | Open. |

Fourteen of nineteen are answered, three of those in part. Five stay open.

### 11.7 What stays open, in order

1. Install 0.38.0 on a Cube and run the retest brief. It names one check per fix. Until then no score moves.
2. Read the server's own log for the slow files. Starts of 13 to 42 s and silences of 43 s point at storage. No app change mends that. Criterion 17 cannot pass 6 while a third of the files start that slowly.
3. Player reach: Audio and Subtitles one press from the time bar, subtitle size in that panel, seek presses that add up, jumps by a tenth of the film. Criterion 10 and the effort score.
4. Frames: the walk reads 85% on time against a bar of 99%. Then the same walk with a television on and on a slower stick. Criteria 8 and 11.
5. A VoiceView walk. Needs the owner's yes and someone listening. Criterion 12.
6. A grown-up step on leaving Kids, and "Sign out" moved away from the avatar. Household fit.
7. Owner's decisions, unchanged: a family GitHub release, an Appstore submission, a position on Vega OS. Criteria 18 and 19.

Where the score goes if 0.38.0 holds on the device: playback trust to 6, its cap. Player chrome to 7. Navigation, focus and title page back to 8, 8 and 9. Feature depth to 8. That is nine points over 20 criteria, an overall of about 7.65, the figure this report held before a Cube ever ran the app. The gain from there sits in items 2 to 5.


## 12. The re-test of 0.39.0 with a television on, and 0.40.0

14 December 2026. The same second assistant ran 0.39.0 on the same two Cubes, this time with a television on for every counted test and the owner in front of it for two of them. It re-tested the 19 findings of section 11, played a fresh sample of 12 titles for five minutes each, walked the frames twice, and added three tests section 11 could not run: My List, a screen reader walk, and subtitles as seen on the screen. It changed no code.

Titles and the server stay out of this section, as in section 11.

### 12.1 What the re-test showed

| | 0.37.4 | 0.39.0 |
|---|---|---|
| Findings of 19 | | 8 fixed, 8 improved or fixed in part, 3 not re-tested, none worse |
| Titles clean for five minutes | 7 of 12 | 11 of 12. The twelfth stopped when the Cube lost its network for two minutes. The app said so and "Try again" resumed at the right place. |
| Play to picture, median | 1.9 to 42.1 s | 4.7 s in the sample, about 3 s in the morning runs. None under Amazon's 2.5 s. |
| Resume at the saved place | 2 ticked episodes restarted | Every start carried a stored place |
| Frames within 16 ms | 84.6% and 85.9%, no TV | 88.9% and 89.7%, TV on. The bar is 90%. |
| Janky frames | 15.65% and 14.28% | 11.27% and 10.52%. The bar is under 10%. |
| Cold start, median of five | 847 ms | 819 ms |
| Tasks inside the press limit | 8 of 15 | 12 of 15 |
| Crashes | 0 | 0 in 1 h 50 min |

The three fixes of section 11.5 which had failed on the device were run again. The reopen fired (15, 25 and 45 s, as written). Ticked episodes resumed, 2 of 2. Back on the side menu still jumped to the hero.

### 12.2 Scores

Moved on what the Cubes showed. Nothing is added for 0.40.0.

| # | Criterion | 0.37.4 | 0.39.0 | Evidence |
|---|---|---|---|---|
| 2 | Navigation | 7 | 8 | Series pages take one Back. Settings wraps. The update check is 11 presses from Home. |
| 3 | Focus | 7 | 8 | The Lounge, Categories and the grid remember the item left. |
| 9 | Title page | 8 | 9 | 10 of 10 cards agree with the page. |
| 10 | Player chrome | 6 | 8 | Audio and Subtitles three presses from the time bar. Buttons named in focus. |
| 11 | Performance | 6 | 6 | One point under the bar on both walks. Capped. |
| 15 | Feature depth | 7 | 8 | Coming Up works. The app says requests are off at the server. |
| 17 | Playback trust | 4 | 7 | 11 of 12 clean. Held at 7 by three faults below. |

The other thirteen stand as in section 11.4.

| Average | Section 10 | 0.37.4 | 0.39.0 |
|---|---|---|---|
| Design craft, criteria 1 to 14 | 8.3 | 7.8 | 8.1 |
| Product and position, criteria 15 to 20 | 6.2 | 5.8 | 6.5 |
| Overall | 7.65 | 7.2 | 7.6 |

Section 11.7 forecast "about 7.65" if 0.38.0 held on the device. The device gave 7.6.

### 12.3 What the television showed which the logs had not

Section 11 ran with no one looking. Three of its results read differently with a screen in view.

- **Text subtitles were never drawn.** The owner saw none. The log held one "skipping" line for every line of the subtitle file. Section 11 had scored a subtitle test as "2 minutes clean": the film did not stall, and the text was not there. A log shows what the player did, not what the viewer saw.
- **The hero's "+" gave no sign of an add.** The title was added. The button kept its plus.
- **A screen reader speaks in the app.** The owner heard it on six Home items. 28 of 29 items walked carry a text. The player's time bar carried none. The exact words were not noted, so criterion 12 stays at 7.

### 12.4 One cause behind three playback faults

Three faults held playback trust at 7: a direct-play film frozen for five minutes through three reopen tries, a freeze after a rewind with data still arriving, and a 4K film which stopped when picture subtitles were turned on.

The log lines of the frozen films agree: the player held 1 MB of a 281 MB film, 166 ms ahead of the picture, state "buffering", with bytes arriving at the device. A slow server does not produce those figures. A slow server shows an empty pipe.

Media3's code gives the reading. A subtitle file handed to the player as a part of the film is loaded with the film. While one part has not arrived, the loader holds the others once they pass their first megabyte. A subtitle file the server is slow to cut out of a large film stops the film. A rewind asks for the subtitle file again. A picture subtitle file was fetched whole and read as text, and never drew.

This is read from code and from the device's figures. It has not been reproduced. 0.40.0 is built on it, and a device will say whether it holds.

### 12.5 What 0.40.0 does

| # | The re-test's list | 0.40.0 | Verified by |
|---|---|---|---|
| 0 | Text subtitles not drawn | The reader follows the file, not the codec name. A file which does not read is said on screen. | Tests on Media3's own readers with a file in Silo's form. Not on a device. |
| 1 | Nothing visible after the third reopen | A choice after 20 s: Try again, Lower quality, Back. The wait line names what arrives from the server. With a fast local link, the screen says the slow side is the server. | Tests and a screenshot. |
| 2 | Picture subtitles stop a 4K film | Blu-ray picture subtitles are fetched from Silo 15 minutes at a time and drawn by the app. The film stays in direct play. Other picture subtitles carry a warning. | Tests on built files. Not against a server. |
| 3 | Freeze after a rewind | Subtitle files no longer load as part of the film (12.4). | Reading only. |
| 4 | Back from a card's title page, Back on the side menu | Side menu: cause found (the page's Back handler outranked the menu's) and fixed. Title page: not reproduced on the bench. The return to the card now persists for 2.5 s. | Side menu: a test which failed before. Title page: needs the device. |
| 5 | Page turns 71% on time | Nothing. | |
| 6 | Quick presses lost on server-made streams | Presses during an opening add up. One request, 0.6 s after the last press. | Test of the rule. |
| 7 | Time bar unlabelled, buttons not marked | The time bar says position, length and keys. The open page's menu row says "selected". Buttons already carry the role. Compose reports it on a child node, which is what the dump showed. | Tests. Not by ear. |
| 8 | The hero's "+" does not change | A list change is known to every page at once. | Test. |
| 9 | Requests, the server's log | The owner's. | |

Also answered: an error in a title page's Episodes section no longer takes focus from Resume (seen once).

### 12.6 What stays open, in order

1. Install 0.40.0 and re-test on a Cube with the television on. Subtitles first: text, then Blu-ray picture subtitles on a 4K film, then a rewind with subtitles on. Section 12.4 stands or falls on those three.
2. Frames. Page turns read 71.3% on the app's own speed page and the fixed walk sits one point under the bar. Criteria 8 and 11 are the two lowest scores in design craft. This is the next version's work.
3. Play to picture: a median of 4.7 s against a bar of 2.5 s. The four server-made streams took 4.7 to 7.6 s. Part is the server. The app's share has not been measured apart.
4. A screen reader walk by ear with the words noted: 20 items, the title page and the player. Criterion 12.
5. Subtitle size inside the player. A grown-up step on leaving Kids. "Sign out" away from the avatar.
6. A 4K film went out at 4:2:0, 8 bit on a television which reports HDR10. Whether that film carries HDR was not checked.
7. The owner's decisions, unchanged: requests on the server, the server's log for the slow minutes, a family GitHub release, an Appstore submission, a position on Vega OS. Criteria 18 and 19 hold the product average at 6.5 whatever the app does.

Where the score goes if 0.40.0 holds: playback trust to 8, focus to 9, player chrome stays at 8 until subtitle size moves. An overall of about 7.7. The larger gains are items 2 and 7.

## 13. The retest of 0.40.0, and 0.41.0

14 December 2026, 17:21 to 19:52. The same second assistant ran 0.40.0 on the same two Cubes with a television on. Nobody sat in front of either: "seen" means its screenshots, which show the app's own drawing and not the film's picture. It ran eight tests written for 0.40.0, a sample of 12 titles, two frame walks and the speed page.

Titles and the server stay out of this section, as before. The retest's own caution applies to every playback figure: for the last 105 minutes the server was working on picture-subtitle requests, and for the last 70 both Cubes streamed at once.

### 13.1 What the retest showed

| Test | Result | |
|---|---|---|
| Text subtitles drawn | Pass | Five titles of five. "Sent as WebVTT, read as WebVTT". No dropped line on either Cube. One file took 189 s to arrive from the server. |
| Picture subtitles on a 4K film | Fail | The film played on and no new stream opened. No picture: the server answered once after 118 s with nothing, and twice not within 45 s. |
| Freeze after a jump and a rewind | Fail on one film, pass on another | About 100 s with a subtitle on, about 20 s with none. |
| Ten minutes untouched | Pass, twice | |
| Quick presses on a film the server makes | Fail | An error on four films of five. New in 0.40.0. |
| Back and focus | Pass | The card 11 times of 11. The side menu 5 of 5. |
| My List | Pass | |
| Screen reader text | Pass on the two parts run | |

| | 0.39.0 | 0.40.0 |
|---|---|---|
| Sample clean while untouched, once started | 11 of 12 | 10 of 12 |
| Sample clean with the jumps counted | | 5 of 12 |
| Play to picture, median | 4.7 s | 6.4 s |
| Frames on time, two walks | 88.9% and 89.7% | 74.3% and 86.1% |
| Page turns on time, the app's own page | 71.3% | 30.0% |
| Cold start, median of five | 819 ms | 807 ms |
| Crashes | 0 | 0 |

### 13.2 Scores

| # | Criterion | 0.39.0 | 0.40.0 | Evidence |
|---|---|---|---|---|
| 3 | Focus | 8 | 9 | Back returns to the card left, from a title page and from the side menu. |
| 10 | Player chrome | 8 | 8 | Subtitles drawn and the time bar labelled. Text under the controls, a line across the header, "film" on an episode. |
| 11 | Performance | 6 | 6 | Both walks lower, on one run each. Left where it was. |
| 12 | Accessibility | 7 | 7 | No walk by ear yet. |
| 17 | Playback trust | 7 | 6 | Quick jumps end in an error. One film froze. Picture subtitles did not appear. Two first starts failed. |

One point up and one down: design craft 8.2, product and position 6.3, overall 7.6, as before. Section 12.6 forecast "about 7.7 if 0.40.0 holds". It held in part.

### 13.3 Which claims of section 12 held

- **Text subtitles: held.** The reader follows the file, and the lines are on screen.
- **Picture subtitles without a new stream: held.** The film stayed in direct play. The pictures did not come, for a reason on the other side of the request (13.4).
- **One cause behind three faults: held in part.** Section 12.4 said a subtitle file loaded with the film stopped the film at its first megabyte. That path is gone, and no log line of 0.40.0 shows the 1 MB figure. A film still froze, with nothing in hand at all and the server silent. So 12.4 named one cause of freezes and not the only one. It was written with more confidence than a reading without a device supports.
- **Presses during an opening add up: held by hand, failed by script.** Twenty presses by hand moved a film 600 s with one new stream. Presses a second apart broke it (13.4).
- **Back to the card: held.** 11 of 11, where section 12.5 could only say "needs the device".

### 13.4 What the logs and Silo's code say

**The stream limit.** Silo counts every open stream of an account, paused and half open ones too, and refuses a start beyond the limit. 0.40.0 opened a stream 0.6 s after the last press. The retest's script pressed once a second. Each press asked for a new stream while the one before was still opening, and closed streams in the background with nobody waiting for the close. The fault is 0.40.0's own.

**Picture subtitles.** Asked for a stretch, Silo reads the subtitle packets through the file's index and gives that ten seconds. When the index does not serve, it reads the film itself from the start of the stretch to its end. The app asked for 15 minutes, which on a 4K film is several gigabytes, and asked again every 10 s when no answer came. That is the server load the retest warned about, and the app caused it. Why the one answer which came was empty is not known without the server's log.

**The peek.** With subtitles off, a jump back shows the missed line for a moment. The retest read this twice as a fault: "a subtitle fetched before I chose one", and "Off did not apply". On a picture track the peek started the server's read of the film.

**The freeze.** The film stopped at 17:42:03 with no byte from the server for 34 s. The first reopen came 15 s later. The jump landed 15 s after that. The stall came before the jump, and the first reopen was at the place the film stood. The server sent nothing for about two minutes on two connections. A subtitle had been chosen on that run, and Silo's own notes say that cutting subtitles out of a film competes with playing it. This is a reading of four log lines.

### 13.5 What 0.41.0 does

| # | The retest's list | 0.41.0 | Verified by |
|---|---|---|---|
| 1 | Quick presses end in the stream limit | One stream from the app at a time: an opening waits for the one before it and for every close. Presses a second apart are one jump. One quiet second try on a refusal Silo marks as passing. | Tests of the gate and of the refusal against a mock server. |
| 2 | Picture subtitles: nothing, and no message | Stretches of 4 minutes. A request ends after 40 s. Six spaced tries, then "did not load" and no more asking. A quiet stretch says so. | Tests on built files. Not against a server. |
| 3 | Freeze after a jump, first reopen at the old place | The place was right (13.4). A stream which delivers again is not reopened. No reopen while a place is picked. Jumps are logged. | Test of the rule. The freeze itself is not answered. |
| 4 | "Failed to resolve remux seek position." | The quiet second try covers it. Worded for a viewer. | Test. |
| 5 | A text file which took 189 s | The server's. | |
| 6 | Text under the control bar, the line across the header | Picture subtitles and placed lines move up with the rest. The line sits below the header. | Test of the placing. No screenshot. |
| 7 | "film" on episodes | The subtitle line names neither. The card says "episode". | Test. |
| 8 | The choice screen's heading and "1048 Mbps" | Series, number and name. The stand-in figure is not quoted. | Tests. |

Also answered: a title page which opened on the synopsis (once in eleven) takes focus back for 1.5 s unless a key is pressed. The peek no longer touches picture subtitles.

### 13.6 What stays open, in order

1. Install 0.41.0 and retest. Quick presses first, by script at one a second, on three films the server makes. Then picture subtitles on the 4K film, with ten minutes of patience and the server's log beside it.
2. The freeze on direct play. It needs the server's log for the silent two minutes. If the log shows the subtitle work, the fix is the server's, or the app must stop asking for subtitles from the film file while the film plays.
3. Frames. One run each read lower, after forced restarts and with two streams running. Two walks on a quiet Cube will say whether 0.40.0 cost frames. Page turns were the weak line before that.
4. Play to picture: a median of 6.4 s in a loaded sample, 2.7 and 3.3 s on a quiet start.
5. A screen reader walk by ear. Subtitle size inside the player.
6. The owner's decisions, unchanged: the account's stream limit, requests on the server, a family GitHub release, an Appstore submission, a position on Vega OS.

Where the score goes if 0.41.0 holds: playback trust back to 7, and to 8 only once picture subtitles show on the 4K film and the freeze has a named cause.

## 14. The server seen from its own web app, and 0.42.0

Date: 14 December 2026. A browser assistant walked the server's web app with the account's main profile and reported what the server holds and how its own player behaves. The server's code was read beside the report. No device run stands behind this section.

### 14.1 What the walk showed

- The account is on a hosted plan with **2 streams at once per user**. Eight sessions were signed in, six of them from two Cubes, all under one model name.
- Both "4K" films of the 0.40.0 retest had run on a **1080p file**. Each film has a 4K file beside it. One of the 4K files has Dolby sound and text subtitles: the file a Cube plays as it is. The 1080p files carry lossless sound first and only picture subtitles.
- The profile asks for Auto quality, no bitrate limit, no subtitle language.
- The web player took 12.6 s to a first picture on a 9 Mbps episode, played direct. It reports progress every 10 s.

### 14.2 What the code says

| Question | The server's rule | What the app did |
|---|---|---|
| When is a file with lossless sound first sent as it is? | Only to a client which declares that it selects the sound track itself. Else a made stream with a Dolby track in front. | Did not declare it. Every such film was a made stream. |
| What counts against the stream limit? | A stream with an open request. A stream in its first 90 s. A playing one heard from in 45 s. A paused one heard from in 2 min. | Held its connection open while paused. Opened streams in quick succession (fixed in 0.41.0). |
| Which file is the default? | The cut last watched, else standard, else theatrical. Of the cut: resolution, then HDR, then size. | The file last watched, else the first of the list across cuts. |

The first row explains the chain behind the last two retests: made stream, so no index, so a new stream per jump, so the limit, so the slow picture subtitles which go through the server.

### 14.3 What 0.42.0 does

| # | Finding | 0.42.0 | Verified by |
|---|---|---|---|
| 1 | Films with lossless sound first are remade | Declares the sound track claim and selects the track the plan names. | 3 tests of the rule. |
| 2 | The smaller file plays for good | The cut last watched in its best file. Sound decides between files of one size. | 9 tests. |
| 3 | The viewer has no way to tell two files apart | The Version list names the sound. The stream panel says when surround became stereo. | 2 tests. |
| 4 | A paused television holds a stream | Five quiet minutes on pause give it back. The page keeps the place. | 4 tests, 1 screenshot. |
| 5 | A refusal at the limit names nothing | It lists what plays and where, for the main profile. | 2 tests. |
| 6 | Two televisions look alike on the server | The device's own name, with the app's name. | 2 tests. |

### 14.4 What stays open

1. A retest of 0.41.0 and 0.42.0 on a Cube. First line of the log on each film: direct play or not.
2. The freeze and the stutter. Both films now start on another file, so both need a fresh look before the server's log is asked for.
3. The account. Two Cubes and a phone on one user meet a limit of 2. A second user for the second Cube ends this. The decision is the owner's.
4. The server's player settings per device (HDR, Dolby Vision fallback, sound delay) are read by its own apps and not by this one.
5. Frames, play to picture, a screen reader walk: unchanged from 13.6.

Score: unchanged until a device run. If the first rows hold on a Cube, playback trust goes to 7 on the strength of direct play alone.


## 15. 0.42.0 on a Cube, and 0.43.0

Date: 15 December 2026. One Cube, 0.42.0, tests 0 to 5 of the brief. Nobody sat at the televisions: what was seen came from screenshots and the app's log. Two tests were not run. The server's planner was read beside the report.

### 15.1 What held and what did not

| Claim of 0.41.0 and 0.42.0 | Result |
|---|---|
| Frames | Held: 88% and 93% of frames in time on two rows of posters. |
| Quick presses do not meet the stream limit | Held in 5 runs. |
| First focus and wording | Held. |
| The line just missed, on a file | Held. |
| A pause of some minutes | Held. |
| Films play as the files they are | **Failed.** Each film with 5.1 sound was still a stream the server made. |
| The best file of a film plays | **Failed.** The 1080p file played whatever was ticked. |

Three faults were new: the Audio & Subtitles panel took no focus on a swapped film, films sent as files stopped starting after an hour in one run of the app, and two rows of the Version list read alike.

### 15.2 Causes

| Fault | Cause | Whose |
|---|---|---|
| 5.1 films remade | The app sent "2 channels at most" on the file route whenever no receiver showed. The server's contract: a client which mixes down itself leaves the field out. | The app. Present since the first version. |
| The 4K file never plays | The file is Dolby Vision, the televisions show none, and the app declared no way to play it. The server refused it, cannot convert 4K on this plan, and swapped in the next file. Its plan names both files. The app read neither field. | The app, both parts. |
| A woken television stays unknown | The television's abilities were read once a run of the app. | The app. |
| Panel without focus | The list came from the file asked for, the mark from the file which played. | The app, new in 0.42.0. |
| Files stop starting | Not proven. Data arrives, no frame is decoded, each close runs out of time, a restart cures. This fits a player thread which stands still, and does not fit a starved stream. | Open. |

The first two rows are the lesson of this round. 0.42.0 answered the server's web report with one declaration and tested it against a double of the server built from the same reading. Two further gates on the same route went unread. This time the planner's whole decision for a file sent as it is was read, gate by gate: container, picture codec, picture range, sound codec, sound channels, subtitles, bitrate.

### 15.3 What 0.43.0 does

| # | Finding | 0.43.0 | Verified by |
|---|---|---|---|
| 1 | 5.1 films remade | No channel ceiling on a file sent as it is. | 2 tests. |
| 2 | Dolby Vision file swapped | Declares the single-layer fallback. Plays profile 8 through the HEVC decoder as HDR10. | 2 tests. Not seen on a device. |
| 3 | A pick changes nothing and nothing says so | A pick is asked for as that file only. A refusal is shown with its reason and the file played in its place. | 3 tests. |
| 4 | Abilities read once | Read at each start. | 1 test. |
| 5 | Panel without focus | Tracks of the file which plays. Some row always takes the focus. | 4 tests, 1 screenshot. |
| 6 | Files stop starting | A sign of life from the player's thread, its place in the log when none comes, wording which names the player, a restart button, one leak closed. | 4 tests, 1 screenshot. The restart was not run on a device. |
| 7 | Twin rows | Size, else bitrate, on rows which read alike. | 1 test. |
| 8 | One choice of file for every television of a profile | "Default version" per Fire TV: best (default), 1080p at most, smallest file. No prompt before a film. | 4 tests, 1 screenshot. |

### 15.4 What stays open

1. Whether the 4K file is of the kind row 2 covers. The first `start:` and `version:` lines of the next log say.
2. The cause of row 6. The next log carries the thread's place.
3. Tests 6 and 7 of the 0.42.0 brief: the pause which gives a stream back, and the second Cube.
4. A file with lossless sound only, and Dolby Vision of profile 7 or 5 on a television without it: the server converts or swaps, by its rules.
5. The account, the server's log, a screen reader walk: unchanged from 14.4.

Score: playback trust stays at 6. Two retests in a row found the main claim of a version false on the device. The version's tests were right about the code and wrong about the server. A 7 needs the first row seen on a Cube.

## 16. 0.44.0: lossless sound decoded by the app

Date: 15 December 2026. Built before the retest of 0.43.0 came back, on one finding of 15.4: a file with lossless sound only is converted by the server. Silo's own Android TV app was read for comparison. It carries a sound decoder. This app carried none.

### 16.1 What 0.44.0 does

| # | Finding | 0.44.0 | Verified by |
|---|---|---|---|
| 1 | No decoder for Dolby TrueHD and DTS-HD on a Fire TV | FFmpeg, sound only, as a library. Last in line after the device's decoders and the receiver's bitstream. | The library's references resolve against the player library in use. Not heard on a device. |
| 2 | Silo converts what the app does not declare | The decoder's kinds are declared on the file and on a copy of it, each kind only when the decoder itself reports it. | 3 tests, 1 against a server double. |
| 3 | PCM is stereo on a television, and Silo names the lossless track once it is declared | A Dolby twin in the same language plays where it reaches the output with more channels. A receiver which takes surround PCM keeps the lossless track. | 5 tests, 20 cases. |
| 4 | A decoder which fails | Reported to Silo. The device is declared without the decoder until the viewer leaves the player. | 2 tests. |
| 5 | No way back | A setting, on by default. | 2 tests, 1 screenshot. |

### 16.2 What stays open

1. Sound heard on a Fire TV. Everything in 16.1 rests on a library which was linked and never run here.
2. The PCM channel figure a Fire TV reports for a television with a sound bar. Rule 3 depends on it. With a wrong figure the worst case is the Dolby track where the lossless one would have reached the output in full, which is what 0.43.0 played.
3. The items of 15.4, unchanged.

Score: format coverage and direct play would move from 7 to 8 with row 1 heard on a Cube. Until then it stays.

## 17. 0.44.1: the retest of 0.44.0

Date: 15 December 2026. A Fire TV Cube ran 0.44.0 for two hours on the evening of its release, with nobody at the set. Screenshots on that device show the app's drawing only, so neither picture nor sound was judged.

### 17.1 What held

| Test | Result |
|---|---|
| Films arrive as the files they are | Pass on four starts. A film with DTS-HD as its only main sound is `original_http`. |
| The Audio & Subtitles panel takes the focus | Pass |
| Direct play after 60 server-made starts | Pass, no fault line |
| The pause which gives a stream back | Pass |
| Default version | Pass, a hand pick wins |

### 17.2 What failed, and why

| # | Finding | Cause | 0.44.1 | Verified by |
|---|---|---|---|---|
| 1 | On the DTS film the Fire TV's Dolby Digital decoder ran, in stereo | The app picked a place in the player's list of sound tracks as if it were the file's order. With two sound renderers the player lists tracks renderer by renderer. The commentary was selected. | The list is put back in the file's order. | 2 tests on the rule. Not run on a device. |
| 2 | TrueHD picked by hand changed nothing | The same count: the pick selected the Dolby Digital track. | The same fix. | The same tests. |
| 3 | A hand-picked version is forgotten on leaving the page | The pick was page state. | Kept while the app runs. | Read in code. |
| 4 | 27 stops in 4.5 minutes, no offer to lower | Preferred quality was fixed, and a fixed quality is not lowered. Nothing said so. | Said once per title. | 1 test on the wording. |
| 5 | "kept for the jump back" with no line after | No line for the case where the new stream does not show the subtitle. | A line. | Read in code. |

The lesson of finding 1: 0.44.0's tests covered the rule which chooses a track and never the player which carries the choice out. The new log line `sound: playing …` reads the result from the player, so the next report settles the question without a listener.

### 17.3 Open

- No one has listened. The app's decoder has not yet sent sound to an output on a device.
- 9 to 23 seconds to the first picture on files of 29 to 38 Mbps. No cause proven.
- One direct-play start which stopped receiving data and did not recover. Seen once.
- The server swaps 4K files whose HDR format the television lacks. Server side.

### 17.4 Scores

The report's own scores, provisional: player chrome 8, performance 7, playback trust 7, with trust at 5 if the commentary played. The cause found says it did. Trust stays at 6 until a retest of 0.44.1 shows the right track in the log.

## 18. 0.45.0: side by side with Silo's own app

Date: 15 December 2026. One Fire TV Cube, one account, five starts in each app: this app at 0.44.0 and Silo's Android TV app at 1.2.0. The owner listened at the end.

### 18.1 Findings and causes

| # | Finding | Cause | 0.45.0 | Verified by |
|---|---|---|---|---|
| 1 | Silo's app plays a 4K Dolby Vision file. This app is refused it. | The app named HEVC's 10-bit profile "main10". Silo compares with the file's "Main 10" letter for letter. No 10-bit HEVC file ever passed the decoder check. | "main 10". | Read in the server's code. 1 test. Not run on a device. |
| 2 | The commentary plays on a film with DTS-HD | Section 17, finding 1. The owner's ears confirm it, and confirm that the app's decoder gives the film's sound on 8 channels. | Fixed in 0.44.1. | By ear, on 0.44.0, with the rows swapped by hand. |
| 3 | 10 to 20 s before the first log line of a start | Unknown. | Each step timed in the log. | Read in code. |
| 4 | A server-made stream for TrueHD on a set which passes Dolby Digital | Silo's rule: a bitstream the receiver takes beats PCM a television may mix down. | The file's Dolby surround track is asked for, and the file arrives as a file. | 3 tests, 2 against a server double. |

### 18.2 What finding 1 means for the earlier sections

Sections 15 to 17 treat "4K files swapped for 1080p" as the server's choice or as a limit of the television. It was neither. Since exact decoder facts were first sent, this app has not played one 10-bit HEVC file as a file. The Dolby Vision claim of 0.43.0 was correct and unreachable.

The lesson is the one of section 17 again, one layer down: the tests check what the app sends against a double which accepts anything. A wrong spelling passes. A check of the request against the server's own rules, as text, is the missing test.

### 18.3 Where Silo's app is ahead, and behind

Ahead: time to first picture (8 to 12 s against 12 to 26 s), jumps on files, a size on every version row, a Stats tab. Behind: no start which leaves the history alone, transport errors of 1 to 11 s on three of five starts, a 27 s jump on a server-made stream.

### 18.4 Scores

Playback trust stays at 6. Two faults which decided what played, the wrong track and the refused 4K file, were found by comparison and not by this app's own tests or log. It moves when a retest shows the 4K file and the right track.

## 19. 0.45.1: the second Cube

Date: 16 December 2026. 0.45.0 on a second Fire TV Cube, a set with no Dolby Vision which takes Dolby Digital+ as a bitstream. Nobody watched or listened. The Cube's own HDMI report stands in.

What held
- All three 4K HDR versions of one film played as files, decision reason `client_dv8_base_layer`. The set showed them as HDR10.
- Nine timed starts: 2.3 to 6.5 seconds from OK to picture. Plan in about 80 ms, each request answered in about 0.3 seconds. The 29-second start of the run before did not come back.
- Track picks, the picked version and the Audio row label all passed.

The fault
- A jump forward in a 1080p film with DTS sound, decoded by the app: picture frozen with film in hand, `ERROR_CODE_TIMEOUT` after ten seconds, then a server-made stream. Twice of twice. The same presses on a 4K file with Dolby Digital+ worked.
- 0.45.1 restarts the player in place after 3 seconds and opens decoders and sound output anew on later jumps of that stream. The cause is open. See docs/release-notes/v0.45.1.md.

For a person at the set
- The Cube sent HDR at 8 bit, 4:2:0, and stayed in HDR mode for SDR films. Both are Fire OS display settings.

## 20. 0.45.2: the cause of the freeze

Date: 16 December 2026. 0.45.1 on both Cubes. The recovery worked where the freeze came back. The sound output lines showed a new output opening before the old one had closed on quick jumps, and only there did a jump freeze. 0.45.2 makes the new output wait. See docs/release-notes/v0.45.2.md.

## 21. 0.45.3: the fix which broke Dolby

Date: 16 December 2026. 0.45.2 on the Cube which froze: twelve jumps, no freeze. The same run showed Dolby Digital 5.1 decoded to two channels, new in 0.45.2. The wrapper round the sound output dropped nine of twelve listener calls. 0.45.3 hands all on and tests each. A lesson for this code base: a wrapper round a Java interface is written out call by call, never with `by`. See docs/release-notes/v0.45.3.md.


## 22. 0.45.4: a cause named too early

Date: 16 December 2026. 0.45.3 on both Cubes: Dolby Digital and Dolby Digital+ still decoded to two channels. The freeze fix holds.

The repair in 0.45.3 was correct work on a real defect, and the report in section 21 called it the cause without a device run. It was not. On Android 9 Media3 decides bitstream or decode from the Fire TV's HDMI notice and the surround setting, and the 0.45.2 wrapper passes that question through. The three runs differ by time of day as much as by version.

0.45.4 changes no playback. It logs what the set reports at each start, logs a start which fails before a stream opens, and makes Back leave the "Can't play" screen.

Lesson: a cause is named when a run shows it. Until then the report says "fits" and the next build carries the log line which would prove or refute it.

## 23. 0.46.0: tabs on Films and Series

Date: 17 December 2026. A request from the household, with two pictures of another client's library page: a strip of tabs, and posters with a green count of unwatched episodes.

Films and Series get a strip of tabs in place of the chips: Home, Continue, Upcoming, For you, Best of, Unwatched, My List, All, then Genres and the pages. Seven tabs open in place. Series posters show the unwatched count on every series not finished. A series page has a Mark watched button. Foreign-language titles with no language on record now stay out of the English lists unless they come from an English-speaking country.

Checked against the Silo source before building: "in progress" never matches a series, since progress is kept per episode. Continue for series asks for a last-watched date and not finished instead.

The same day, 0.45.4 on one Cube settled section 22. With the TV asleep, `dumpsys audio` lists no HDMI device for any stream and Dolby decodes to two channels; with the TV on, the same track goes out as a 6 channel bitstream. The three stereo runs were taken with the TV asleep. The report line of 0.45.4 never printed, because it read the player before the player was built: a fault of the kind section 22 warned of, in the measuring code itself. 0.46.0 fixes it and logs a failed report.

