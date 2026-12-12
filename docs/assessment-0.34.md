# Aurora 0.34.0: full assessment, scores and plan

12 December 2026. Covers the app as it stands at 0.34.0, then the plan to close the gaps. Section 8 re-scores the app after the work.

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
