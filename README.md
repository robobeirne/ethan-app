# Ethan Aura

Download the newest build: https://github.com/robobeirne/ethan-app/releases/latest/download/ethan-aura.apk

A Fire TV app for the Silo media server. Runs on every Fire TV Stick and Fire TV Cube on Fire OS 6 or later.

Not on Vega OS. The Fire TV Stick 4K Select (2025) and the 2026 Fire TV Stick 4K and HD run Amazon's Vega OS, which cannot install Android apps. A Vega version needs a separate React Native app.

![Screens](docs/screens-overview.png)

## What it does

Ethan Aura follows the Netflix TV layout and fixes the things people complain about in it. Each line below names the complaint and the fix.

Navigation and Home
- Left rail with icons, opens to labels on focus. Netflix moved nav to the top in 2025 and is now testing a rail again. Plex had to restore its sidebar after removing it.
- Billboard describes the focused card: logo, Top 10 rank, year, age rating, length, 4K, HDR, Dolby Vision, Atmos, scores, synopsis, genres and moods.
- Five to six cards per row instead of three or four. The 2025 Netflix tiles were the top complaint about that redesign.
- Top 10 on your server today, with the large numerals, from Silo's own watch data.
- Callouts on cards: New Series, New Season, New Episode, Finale, Recently Added.
- Hold OK or press Menu on any card: Play, Start from the beginning, More info, My List, Remove from Continue Watching, Mark as watched, Not interested. Netflix hides most of these or has none.
- Play key on a card plays at once. OK opens the title page, or plays, per profile.
- Rows from real data: Critically Acclaimed, Hidden Gems, genre rows, mood rows from keywords, International, Under 100 Minutes, by decade, Unwatched, A to Z.

Films and Series pages (new in 0.4.0)
- Two views on each page. Rows to browse, as on Home, and All Films or All Series: every title in one grid.
- All Series sorts by Latest episode, New episodes on server, Recently added, First aired, A to Z or IMDb score. All Films sorts by Recently added, Release date, A to Z, IMDb, Tomatometer or length. The date or score you sort by shows under each poster. Your sort is remembered per profile.
- Rows by network and studio, from Silo's own metadata: New on HBO (series with an episode in the last 90 days, newest first), HBO Series, New from A24, From A24. HBO, HBO Max and Max count as one. Brands with fewer than three titles get no row.
- New Episodes and New Releases rows. Settings > What counts as new sets the window: 30 days, 90 days, 6 months or a year.
- Collections from Silo as rows, such as Oscar Winners, Golden Globe Winners or IMDb Top 250. Silo builds these from its collection templates: in Silo's admin, apply the "Awards & Yearly Picks" bundle, or any single template. The award lists come from MDBList, so Silo needs a free MDBList API key in its settings first.

Scores and genres
- IMDb, Rotten Tomatoes Tomatometer and Popcornmeter, and Metacritic on the billboard and title page, coloured by the bands each site uses. Letterboxd and Trakt show when a Silo plugin supplies them. Plain text marks, no third-party logos.
- Browse grid with filters Netflix never offered: type, genre, decade, language or country, IMDb, Tomatometer and audience score ranges, watched state. Sort by date added, release, IMDb, Tomatometer, Popcornmeter, runtime, title or random. Remembered per profile.
- Search returns titles, people and genres in groups, and says plainly when a title is not on your server.

Title page
- Episodes with spoiler protection: stills of unwatched episodes blurred, descriptions hidden, on by default.
- Collections in release order, numbered.
- Cast and crew open a person page with every title of theirs on your server.
- About: country, original language, original title, show status, studios, all scores.
- Not interested removes a title from every row.

Player
- Scrubbing with preview thumbnails, Skip Intro and Skip Recap, audio and subtitle choice, speed.
- Next-episode countdown of 5, 10 or 20 seconds, or off.
- Keep credits full screen, for post-credit scenes.
- "Still watching?" after 2, 4 or 8 hours, or never.
- Reads the codecs, HDR and surround formats of your Fire TV and TV, so Silo plays direct and transcodes only when it must.

Ideas taken from Wholphin (new in 0.3.0)

Wholphin is a well-liked Android TV client for Jellyfin, and Silo also serves Jellyfin apps. Ethan Aura takes the features people praise in it and builds them on Silo's own API. No Wholphin code is used: Wholphin is GPL-2.0, Ethan Aura is written from scratch.
- Requests: search shows titles not on your server, with Request. Silo's built-in request service fetches them. My List > Requests shows progress, and you cancel from there.
- Home rows: hide rows and reorder them in Settings > Home rows. Saved to your Silo profile, so every screen matches.
- One row for Continue Watching and Next Up, sorted by when you last watched. Optional.
- Theme music on title pages, soft, when Silo has a theme song. Off by default.
- Subtitle style: size, font, colour, background, opacity and position, with a live preview. Stored on Silo per device.
- Find subtitles online from the player, through the providers set up on Silo, such as OpenSubtitles.
- Chapters in the player, with thumbnails, and chapter marks on the scrub bar.
- Go back a few seconds on resume, so you catch the line you stopped on.
- Match frame rate, and optionally resolution, so 24p films play without judder.
- Screensaver with artwork from your library and a clock, after 2 to 10 minutes idle.
- Links and voice: ethan://search?query=, ethan://item/<id> and ethan://play/<id>, plus the system search intent.
- In-app updates from GitHub releases: Settings > Check for updates. Sign-in and settings stay.

Not taken: the MPV player (too large for a Fire TV Stick, and GPL), Live TV and music (Silo has no routes for them yet).

![New in 0.3.0](docs/screens-0.3.png)

Setup
- Finds Silo on your network, or takes an address. Sign in with a code, a QR scan, or a password.
- Profiles with PIN lock. Every setting above is per profile.
- Demo mode with sample titles, no server needed.

## Install on a Fire TV

1. On the Fire TV: Settings > My Fire TV > Developer options. Turn on "Install unknown apps" for Downloader (or "Apps from Unknown Sources" on older models).
2. Install Downloader from the Amazon Appstore.
3. In Downloader, enter the APK's download link and install.

From a computer instead: turn on ADB debugging in Developer options, then

```
adb connect <fire-tv-ip>:5555
adb install app-release.apk
```

## Build

Needs JDK 21 and the Android SDK (platform 37.2).

```
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew :silo:test :app:testDebugUnitTest  # unit tests
./gradlew :app:lintDebug            # Android lint
./gradlew :app:recordRoborazziDebug # screenshots of every screen at 1920x1080
```

## Layout

- `silo/`: the Silo v2 API client, playback protocol v3, demo library. Plain Kotlin, tested on the JVM.
- `app/`: the Fire TV app. Jetpack Compose, Media3 ExoPlayer, Coil.

## Screens

Rendered by `ScreensTest` against the demo library at 1920x1080. All 40 are in `docs/screenshots`.

| | |
|---|---|
| ![](docs/screenshots/03-home.png) | ![](docs/screenshots/14-top-ten.png) |
| ![](docs/screenshots/15-card-menu.png) | ![](docs/screenshots/13-rail.png) |
| ![](docs/screenshots/05-details.png) | ![](docs/screenshots/06-episodes.png) |
| ![](docs/screenshots/17-browse.png) | ![](docs/screenshots/19-person.png) |
| ![](docs/screenshots/07-search.png) | ![](docs/screenshots/20-settings.png) |
| ![](docs/screenshots/21-collection.png) | ![](docs/screenshots/12-next-episode.png) |
| ![](docs/screenshots/22-search-requests.png) | ![](docs/screenshots/23-request-panel.png) |
| ![](docs/screenshots/25-home-rows-editor.png) | ![](docs/screenshots/26-subtitle-style.png) |
| ![](docs/screenshots/27-player-chapters.png) | ![](docs/screenshots/30-screensaver.png) |
| ![](docs/screenshots/32-series-new-on.png) | ![](docs/screenshots/33-all-series.png) |
| ![](docs/screenshots/34-films-collections.png) | ![](docs/screenshots/31-update.png) |
| ![](docs/screenshots/35-categories-films.png) | ![](docs/screenshots/37-list-thrillers.png) |
| ![](docs/screenshots/38-films-for-you.png) | ![](docs/screenshots/39-details-match.png) |

## Categories and recommendations

The Categories tab holds every list your library supports, for films and for series, about 100 in all. A list appears only when at least a few of your titles fit it.

- Your library: not watched yet, started, watched, favourites, My List.
- Channels and streaming services: Netflix, HBO, BBC, Sky, ITV, Channel 4, Apple TV+, Disney+, Prime Video and any other network or studio Silo knows. Built from your files, so new services show up by themselves.
- Genres: around 24, split for TV where Silo combines them, such as Sci-Fi and Fantasy.
- Stories and themes: heists, time travel, true crime, revenge, road trips and about 45 more, from keywords and plots.
- Around the world: British crime, comedy and drama, Nordic noir, K-dramas, anime, plus one list per spoken language.
- Acclaim and awards: IMDb 8+, certified fresh, audience favourites, cult classics, hidden gems, and Silo award collections.
- Eras, length and picture: decades, classics, under 100 minutes, epics, miniseries, long runners, complete series, 4K, Dolby Vision, HDR, Atmos.
- Family: kids and family night.

Open a list to sort it by best for you, newest, recently added, A to Z, IMDb or Tomatometer.

Award lists such as Oscar Winners come from Silo collections. Apply the "Awards & Yearly Picks" bundle in Silo admin and add an MDBList key to fill them.

The recommendation engine runs on the Fire TV. Nothing leaves your server. It reads your watch history, thumbs, favourites, My List and Not interested, then builds a taste profile from genres, keywords, networks, countries, language and decade. Rare traits count more than common ones, and recent viewing counts more than old. Each unwatched title gets a score: 65% fit with your taste, 25% critic and audience quality, 10% freshness. You see it as a match percentage with a reason, such as "Because you loved Meridian. Science Fiction, Franchise".

It powers Top Picks for You, three Because You Watched rows, More of your favourite lists, Something Different, and the order of every list. Top Picks mixes in variety, so one franchise does not fill the row. A thumbs up or Not interested updates it straight away. Turn the match line or the Home rows off in Settings.

## New in 0.31.0

One chip for the order, and a film page that says a thing once.

- One Sort chip on All Films, All Series and My List. It names the order and opens the list of orders in a side panel. A chip beside it turns the order round.
- My List leads with its lists: Saved, Collections, Watched, Hidden, Requests, Not on server. The Sort chip shows only for Saved and keeps your order.
- The chip rows fit the screen. Before, the sorts ran off the right edge.
- A film's page says More Like This once: the row at its foot. The tab of the same name is gone from film pages. Past fourteen films the row ends on See all.
- Tests run two classes at a time. A full run on GitHub takes 28 minutes, down from 40.

## New in 0.30.0

A calmer screen: a design pass over Home, Films, Series, the title page and the player. Nothing was removed.

- Title page. Six buttons at most: Play, From the start, Trailer, My List, a thumb and More. More lists the rest by name. A tick and "Watched" beside the year.
- A film's page ends on a More Like This row. A series shows its Episodes heading on the first screen.
- Hero. Match, two scores and the kind of story on one line. Two full lines of synopsis.
- Films and Series name themselves. A top bar holds All Films, Genres, Studios and Directors, or All Series, Genres and Networks. Up from Play reaches it.
- A focused row keeps its heading, with "3 of 12" on long rows.
- One mark per card. What is new beats Top 10. The watched tick is white on a dark disc.
- Focus and choice look different. White fill or ring means focus. A tick and a brighter fill mean chosen.
- Filter and Shuffle lead the chip row on All Films and All Series. A rule separates sorts from other lists in My List.
- Player. Time gone on the left of the line, time left on the right. "Dolby Vision" and "Dolby Digital+" spelled out. Night mode says On or Off.
- Right from the last button of a line stays there.
- Solid rail edge, fainter Off values in Settings, no text under 12 sp, one 8 dp radius for cards and buttons.
- Not in this release: a shorter side rail, and a single Sort chip for the long chip rows.

## New in 0.29.0

The player, after a side-by-side read of Silo's own. The comparison is in `docs/silo-assessment-0.28.md`.

- Picture. Fit, Fill or Stretch, from the Playback panel. Fill trims the edges so a wide film covers a 16:9 TV. The choice holds for every title on the profile.
- Version. A film with two cuts or two files lists them in the Playback panel. Playback carries on from the same minute.
- Subtitle delay. Steps of 0.1 s and 1 s, up to ten seconds each way, shown as a draft. Apply saves once. Before, each half-second press saved and reopened the stream.
- Subtitle search in every language. Your TV's language, English and the film's own first, then More languages: 41 in all, with up to 30 releases each.
- Tracks say what they are. "Dolby Digital+ · 5.1 · Default" under an audio track. SRT, ASS or PGS (picture) under a subtitle.
- A way back after an automatic skip. "Intro skipped", with "Watch the intro", for seven seconds.
- Skip intervals from Silo on the on-screen buttons, as on the rewind and fast-forward keys. Each button draws its own number.
- Next Up opens when Silo says. Settings, Playback, Next Up opens: at the end, or 10 seconds to 2 minutes before. A credits marker still wins.
- Pick another, on the Next Up card during a shuffle.
- Previous means previous. Once for the start. Again within five seconds for the episode before.
- All caught up. The last episode on the server ends on a page with up to four titles from Continue Watching and Next Up. It shows only when Silo confirms nothing follows.
- Live stream figures in a corner, on request: delivery, video, audio, network speed, buffer, dropped frames.
- Speeds to 3×.
- The chosen pill of a set keeps an outline when focus is elsewhere: speed, picture, sleep timer, sorts.
- Not in this release: an instant subtitle delay with no reopen, track changes through Silo's replan call, the admin control socket and AI subtitles. Fill and Stretch are untested on a real Fire TV in this build.

## New in 0.28.0

Directors, studios, a Kids mode and a taste picker.

- Directors. A road for each of 58 film-makers, from Scorsese and Tarantino to Miyazaki and Bong Joon-ho: their films oldest first, drawn like a saga, with what you own, what you watched and what the server lacks. A director's own road also asks Silo for every film it credits to them, so films outside the table join at their year. Open it from Films, from the Lounge, or from the pill on a director's page.
- Studios. Films by studio, the way Series has networks. About 90 studios, each under one tile whatever spellings the server holds: Warner Bros. and Warner Bros. Pictures are one tile. Shelves for the majors, independent and arthouse, animation, labels such as Marvel Studios and Lucasfilm, Britain and Ireland, and the rest of the world. Open it from Films or from Categories. No logos.
- Kids mode. A Home made for a child: bright, large posters, rows a child would name. Every list in the app goes through one check: Home, search, Films, Series, My List, a person's films, collections, suggestions, a title opened from a link. Three age bands: Little ones (U), Kids (to PG), Older kids (to 12). Horror never shows. Thrillers, crime and war show only for older kids. A title with no rating shows only when filed as Family or Kids. Scores, reports and requests are off. The side bar is short, and Settings sit behind a times-table sum. On by default for a profile Silo marks as a child. Settings, Interface, Kids mode.
- Kids mode is a filter in the app, not a lock. For a hard limit, set a rating ceiling on the profile in Silo. The server then holds titles back itself.
- Taste picker. A new profile is shown a wall of well-known posters once. OK ticks the ones you love. Three ticks start rows of your own on Home, ten put them first. Favourites you already have arrive ticked, and a tick you remove is a favourite removed. More posters load as you move down. Done shows what Silo learned: "You lean towards Drama, Mystery and Crime." Home then refreshes three times over the next minute as the server works the picks in. "Not now" is remembered. Settings, Personalize holds the picker and Your taste.
- The demo library gains a family shelf, shown in Kids mode only.

## New in 0.27.0

Scores: filters which follow what your server holds, and one score on every card.

- Score filters by what the server holds. The filter page counts how many films or series carry each score, once per visit to the app. A score chip shows only where the server has that score. Where IMDb scores cover fewer than nine titles in ten, a TMDB score filter joins the row, since TMDB's score comes with every title Silo matches.
- The page says what a filter leaves out. A score filter drops every title without that score. On a server with thin scores the page now says so in figures: "IMDb scores: 312 of 4,100 films. The rest have no IMDb score and are left out. TMDB scores cover them all." The filter's panel carries the same count.
- Results show the score. With a score filter or a score sort on, each poster carries its score underneath: "IMDb 8.1", "TMDB 7.3", "Tomatometer 91%". Before, an "IMDb 8 and up" grid gave no way to check a single title.
- Score on cards. Settings, Interface, Score on cards: Off, IMDb, Rotten Tomatoes or Best available. Best available takes IMDb, then the Tomatometer, then TMDB. Posters carry the score top left, wide cards bottom right. With Titles under posters on, the score follows the name instead: "Heat · 8.3". Off by default. Children's profiles never show scores.
- More score rules for your own Home rows. The row maker's Score rule offers IMDb floors, TMDB floors where IMDb is thin, and Tomatometer floors where the server holds them. One floor per row. A "Top rated on TMDB" order joins where IMDb is thin.
- Limits. Silo filters and sorts on four scores: IMDb, TMDB, Tomatometer and Rotten Tomatoes audience. Metacritic, Letterboxd and Trakt scores reach title pages only. Silo has no rule for vote counts, so a "minimum votes" rule is not offered. The coverage count is for the whole kind, before the foreign-language split.
- More scores on the server. Scores come from Silo, not from this app. An MDBList metadata provider on the server fills IMDb and Rotten Tomatoes scores for every matched title. Rotten Tomatoes scores then show only after an administrator lists them in the server setting `catalog.extra_rating_sources`.

## New in 0.26.0

Ten changes drawn from what Emby and Kodi users ask for most. None needs a server change.

- Your next film. A Home row under Continue Watching offers the next film of each saga you started. Watch only the second film and the third is offered, not the first. Hold OK on a card to open the saga's road, or to drop the saga from the row until you watch another of its films. The row draws on the saga roads. Collections and box sets on your server are not read for it yet. An on/off switch sits in Settings, Home screen.
- See all. A row longer than 20 cards stops at a tile with a dashed outline and an arrow, no artwork, so no one takes the tile for one more title. The tile opens the whole row as a grid. The row heading shows the full count.
- Hold OK for 2×. Hold OK during a film and playback runs at double speed until you let go. A short press still pauses.
- Speed kept per series. Choose 1.25× for a talk show and every episode of the series plays at 1.25×. The speed list gains 1.15×.
- A plain reason when speed is fixed. When your Fire TV passes surround sound to a receiver untouched, the sound cannot be sped up. The player says so and names the fix: choose a stereo audio track. The check reads the audio track's format. A test on real receivers is still owed.
- Confirm before a big mark. Marking a whole series watched or unwatched asks first, and Cancel has focus. Hold OK on a season in All episodes to mark the season in one go.
- Still watching, your way. Ask after 2, 3, 4 or 5 episodes in a row, and once a night after a bedtime you choose. The hours rule stays.
- Subtitles when you need them. A jump back with forced subtitles on shows the full track for the stretch you missed. A film or series whose sound is in another language than yours starts with subtitles on, when the stream carries a track in your language and you chose none. Turn subtitles off by hand and the title keeps them off.
- Play incognito. A button on every title page and an entry in every card menu. No resume point, no watched mark, nothing in your history. The film's end page stays away too.
- The full synopsis. A plot too long for the page opens in a side panel on OK. A new setting hides the plot of a film you have not watched, on title pages, the billboard, channels and Movie Night. OK on the hidden plot shows it.
- Simple mode. For a young child or for someone who finds the full app too much. One page: large cards three across, a thick white border on the card in focus, OK plays at once. No side bar, no search, no menus, no settings. Back never leaves the app. When playback ends the screen comes back to Home. A four-digit PIN leaves the mode. Set it up in Settings, Interface, Simple mode. The mode applies to one profile on one Fire TV.
- Make your own Home row. Settings, Home screen, Home rows, Make your own row. Pick films or series, a library, a genre, watched or not, a decade, an IMDb floor, an order and a card shape. The preview counts matches as you choose. Up to eight rows sit under Continue Watching, each named after its rules: "Top rated unwatched comedy films from the 1990s". Rows live on the Fire TV with the profile's settings. No tag rule yet: Silo's query has no tag field the app knows of.

## New in 0.25.0

Networks: a section for every channel and streaming service your server holds series from.

- A Networks page with five shelves: streaming services, British and Irish channels, American channels, channels around the world, and the rest. Each tile shows how many series the network has on your server and opens them all.
- One tile per broadcaster. BBC One, BBC Two and BBC iPlayer are the BBC. HBO, HBO Max and Max are HBO. ITV1 and ITVX are ITV. The table knows 155 channels and services and every name TMDB files them under. A channel the table does not know still gets a tile, on the last shelf.
- Whole server, not a sample. Silo names every network it holds and counts the series under each, so a library too big to load in full still shows them all.
- A channel's grid keeps its series in any language, so a Danish drama sits under DR whatever the foreign-language setting says.
- Where to find them: a Networks button on the Series tab, and a Channels and streaming services row at the top of Categories for series. The row ends with a tile that opens the full page.
- Tiles carry a colour and the network's name in the display face. No logos: those belong to their owners.

## New in 0.24.0

Built from a survey of what users of other TV clients ask for and what companion projects do well. Sources and what was left out: [docs/research-0.24.md](docs/research-0.24.md).

In the Lounge:

- Channels. Television from your film library: up to 12 channels by genre, score, age and length. The clock decides what is on, so every Fire TV in the house shows the same film at the same second. OK joins the film where it has got to. Channel up and down, or Next channel in the controls, surf. Watching a channel leaves your resume points and watched marks alone.
- Quiz Night. Ten questions written from your own films: which film is this picture from, whose tagline, which came first, who directed, which runs longest. 20 seconds each, more points for speed. The first round of the day is the same for the whole house.
- Blind Ticket. One unwatched film in your taste, its name kept back. The ticket gives the rating, length, decade, genres and up to three theme words. Start the film, draw another, or Reveal.
- Time Machine. Turn a dial to any year. See that year's films, the five years before, and the series then on air.
- The Lounge page now holds nine tiles, ten in December, four to a row.

In the player:

- Film end page. When a film ends, or on Back during its credits: three thumbs to rate it, and a second feature picked to follow by director, genre and themes, with the time that one would end.
- Intermission. Films of two and a half hours or more offer a 10 minute break near the middle, at a chapter where there is one. A curtain counts down. OK ends the break early.
- Credit scene note. A film with a scene during or after its credits says so when the credits start, and its credits are never skipped for you.
- Sleep timer. In Playback: 15, 30, 45, 60 or 90 minutes, or the end of this film or episode. The picture dims over the last 45 seconds. Any button gives 15 more minutes. Your place is saved.
- Subtitles after a jump back. With subtitles off, a jump back of up to 90 seconds shows them until you reach the point you left.
- Clock, end time and stream badges. The controls show the time, when this ends at the current speed, and what the stream carries: 4K, DV, DD+, Direct play.
- Recap, intro and credits ranges show in amber on the timeline.
- Cinema name. The screen before a film reads "ALEX'S CINEMA presents" with the title and its certificate. Seven choices, or Off.
- Remote keys. Captions opens Audio & Subtitles. Info opens the stream details. Next, Previous and Stop work.
- Intermission, the credit scene note, the film end page, subtitles after a jump back and the cinema name each have a switch in Settings, Playback.

## New in 0.23.0

- The Lounge. A new page in the side bar, under Coming Up. Six things to do with your library beyond browsing.
- Sagas. A road map for every film and TV franchise on your server: 36 of them, from Middle-earth to Mission: Impossible. Each road shows what you watched, what comes next and what your server lacks. Play picks up where you stopped. Release order or story order, your choice per saga. A missing title opens Search with its name filled in. Sagas with a new film on the way count the days to its release.
- Advent Calendar. In December, 24 doors with a festive film or series from your server behind each. One door opens per day. Doors you opened stay open for the year. With few festive titles, well-scored family picks fill the rest.
- Movie Night. Eight films from your recommendations, drawn across genres. Pick between two, three rounds, one winner. Undo a pick or draw again. The draw stays the same all evening, so two people play the same bracket.
- Your Year. Your watch history as eight cards: titles, films and series, hours of film, your genre of the year, busiest month and weekday, favourite era, three titles to remember, your habits and a poster wall. Left and Right turn the cards, Up and Down change the year.
- Badges. 17 to earn from your history, ratings, sagas, movie nights and advent doors. Each shows how far you are.
- Colour from artwork. The focus ring and the side bar marker take a glow from the poster you are on. Turn it off in Settings, Navigation & Cards.
- Seasonal touches. In December the Lounge and the calendar get snow, and the side bar shows a gift. Turn them off in Settings, Navigation & Cards.
- A display typeface for page headings and the new pages.
- Bracket, year and badges read your own profile's history. Other profiles in your household are not counted, since Silo keeps history per profile.

## New in 0.22.1

- Left opens the side bar everywhere. On a list, a category, a collection, a person or a title page, Left with nothing further left to reach opens the side bar over the page. Right or Back returns to the page. OK on a tab goes there. On the main pages, Left at the edge always opens the side bar, also in corners where the TV found nothing to its left.

## New in 0.22.0

- Settings in two panes. The left lists Silo's sections and their pages, one short line each. The right shows the page you are on, and follows as you move down the list. Right or OK moves into the page, Left or Back returns to its name. Help text shows only on the setting you are on, so pages read as a clean list.
- Updates, Switch profile and About this Fire TV sit together under Ethan Aura, Updates & Profile.
- Trailers play inside Ethan Aura. YouTube trailers open in a full-screen player in the app: OK pauses, Left and Right jump ten seconds, Back returns to the title. A trailer whose owner blocks other players opens in the YouTube app instead.
- TMDB score sort. Films, Series, Categories lists, the All grids, Browse and My List sort by TMDB score. Silo holds a TMDB score for every title it matches, so this sort works on servers without an IMDb ratings source. IMDb score shows when the server holds IMDb scores for most titles.

## New in 0.21.0

- Settings in Silo's sections. Settings now lists Playback, Appearance, Home & Discovery, Connections and Account, with the same pages as Silo's web Settings: Playback, Language & Subtitles, Your Devices, Navigation & Cards, Title Pages, Accessibility, Home Screen, Libraries, Personalize, Connect Apps, Watch Providers, Webhook Sync, History Import, Notifications, Your Data, Profiles, Account and Signed-in sessions. Every setting the TV had is still there, on the page where Silo keeps it.
- Silo's own settings, changed from the sofa and shared with the web app: preferred quality, maximum bitrate, skip intros, recaps and credits, rewind and fast-forward intervals, play the next episode, audio, subtitle and description languages, forced subtitles, title art, new episodes first, hidden libraries and request on save. A change clears this Fire TV's own copy, so it applies here at once.
- The player follows them. A title starts at the preferred quality, Auto stays under the maximum bitrate, the rewind and fast-forward keys move by Silo's intervals, and Play the next episode off waits for OK. Title art off sets names in type. Hidden libraries leave Films, Series, Categories and Home.
- Your Devices lists where the profile plays. Put a device back on the profile's settings, or forget one.
- Signed-in sessions lists every sign-in. Sign out a lost phone without leaving the sofa.
- Watch Providers connects Trakt and other services with a code: type it at the service's site and the page shows connected. Sync now and Disconnect sit on the same line.
- Email alerts: off, each new episode, a daily digest or both.
- The link to your server: when buffering taught Silo a lower limit, Playback shows it, and OK forgets it so Auto aims for full quality again.
- Pages for things that need typing or a file (passwords, imports, webhooks, data downloads) show what is set and name the web page that does the rest.

## New in 0.20.0

- Foreign-language titles in their own category. Films, Series, every genre and list, the All Films and All Series grids, filters and Home's discovery rows now hold English titles only. Foreign-language films and series wait in a Foreign language section in Categories (every foreign-language title, then Korean, Japanese, French, Nordic, anime and every other language with three titles or more) and in a row of their own on Films and Series. Titles with no language on record count as English. Continue Watching, Next Up, My List and Search are unchanged. Settings, Foreign-language titles, mixes them back in.
- Back from a title always lands on the page. When the poster you opened has left its row (finished, hidden as watched, or the row refreshed while you were away), focus goes to the same title in another row, or to the poster now in its place, or to Play. It used to land nowhere, so the next key press went into the side menu.
- Subtitle names show the language. A track Silo labels only with its format ("subrip") now reads English, French and so on. Labels that add something, such as SDH or Commentary, stay.

## New in 0.19.0

- Not on your server yet. Search, with nothing typed, ends with Silo's request rows: trending films, popular series, what's coming soon, and any rows your server owner added. Titles the server already has are left out. Press one to request it, with season picks for a series.
- Get missing seasons. A series page shows this button when your server lacks some of its seasons and Silo can fetch them. It opens the season picks with the missing ones chosen.

## New in 0.18.0

- Your reports. Settings, Your reports lists every problem you reported, with its status and what your server owner said. Press OK on one to say it's fixed now, reopen it if it's still wrong, go to the title, or withdraw the report. A notification about a report opens this list.
- Season picks. Requesting a series lists its seasons, all the missing ones picked. Press OK on a season to leave it out, then Request 2 seasons asks Silo for just those. A series partly on the server offers its missing seasons under Open.
- Tell me when it's here. When someone else in the house already asked for a title, its panel offers to tell you too when it arrives.
- Fixed: request search on a live Silo server. Silo answers each result with its request state, which the app read as a full request and refused. Results and their Requested or Getting 40% labels now show.

## New in 0.17.0

- Hidden titles. My List, Hidden lists every title you marked Not interested. Hold OK on one and choose Show in recommendations again to let it back into your rows.
- Who can watch. On the household's main profile, a lock button on a title page lists the other profiles. A child profile above its age or rating limit can be allowed one film or series with a press, and the allowance taken back the same way. Profiles that can watch already, or can't see that library, say so.

## New in 0.16.0

- Less buffering. When a film keeps stopping to load on Auto, the app asks Silo for a smaller stream, about half the size, and carries on from the same second. A note offers Restore quality for 15 seconds. Silo remembers the slow link for this Fire TV for a day, so the next film starts at a size that plays. It follows Silo's own buffering rules: waits after a seek or a pause, the first 10 seconds, a slow decoder and a dropped connection never count.
- Settings, Lower quality when buffering: Automatically, Ask first or Never. Saved on Silo for this profile. A quality you pick yourself is never lowered.
- A quality menu. The player's Playback panel lists Auto and every size Silo offers for the title, such as 4K, 1080p or 720p. A pick lasts for that film or episode.

## New in 0.15.0

- Playback that heals itself. When a file fails on this Fire TV, the app tells Silo what broke and asks for another route, such as a converted stream, and carries on from the same second. A note says what changed. Silo also learns how long each start took and which decoder played it, so the server owner can see slow or failing titles.
- Ended streams. When Silo ends a stream, because it sat paused too long or the server owner stopped it, the player says so and closes instead of starting again.
- Audio and subtitle picks stay with a series. Choose Japanese audio and English subtitles in one episode, and every episode of that series starts with them, on every screen the profile uses.
- Report a problem. A flag on a title page, and Report a problem in the player's Playback panel. Two presses: what's wrong (picture, sound, subtitles, title or artwork, wrong file), then a one-line description. From the player the report carries the moment and how this Fire TV played it.
- Alerts. Settings, Alerts chooses between new episodes and requests, requests only, or off. Saved on Silo for this profile.
- Requests reach Silo. Silo refused a request that left out the title; the app now sends it.

## New in 0.14.0

- Connection speed. Settings, Test connection speed measures the link to your Silo server on the path films take, and says what it is enough for: "96 Mbps. Enough for 4K remuxes as they are." Home runs a quick 3-second test when it opens. Auto quality sends the reading with each start, so Silo sends a 4K file as it is when the link can carry it, and converts it when not.
- Add a row to Home. Settings, Home rows, Add a row lists the rows your server offers: Hidden Gems, Short and Sweet, Best in 4K, a genre spotlight and more. A row you add can be moved, hidden or removed like any other, and shows on every screen the profile uses.
- My List for titles you don't have yet. A film or series from Search's Not on your server row has Add to My List next to Request. My List's Not on server chip shows them. When one arrives on the server, Silo moves it into My List with the date you saved it.

## New in 0.13.0

- Coming Up. A calendar on the rail: the next 30 days of new episodes for shows you're watching, a row per day, with premieres and finales marked. My List shows dates for titles you saved. Everything adds the whole library, and films on the day they reach digital or disc release.
- Box sets in search. Type "meridian" and the Meridian Box Set sits ahead of its films. Its page lists the films in release order, says how many you've seen, and plays the next one.
- People from Silo. Search asks Silo for people too, so an actor shows up even when none of the matching titles stars them.
- Collections on a title page. A Collections tab lists the collections that hold the title, Silo's and the family's. With one, a few of its other titles follow. Add to a collection ticks the title into any of your own collections and out again.
- Stop alerts. In Notifications, Stop alerts ends new-episode notifications for one series.
- Subtitle timing. When subtitles run early or late, Audio & Subtitles offers Match to the audio: Silo listens and lines them up. Half-second nudges and Back to original timing are there too. Silo keeps the fix for everyone who plays the file.
- A taste picker for new profiles. When Silo knows nothing of a profile's taste yet, Home offers Tell us what you like. Pick a few titles; they become favourites and the picks follow them.
- Daily shows by date. Series Silo labels by air date show "8 Dec 2026" in place of S2026:E41.

## New in 0.12.0

- Watched. My List has a Watched view: everything this profile played, newest first, with the day under each poster. The card menu takes a film, or a whole series, out of history.
- Notifications. When Silo's in-app notifications are on, a bell on the rail shows how many are unread. The inbox says in plain words what happened: a new episode, a request ready to watch. OK opens it. Mark all as read leaves anything that arrives meanwhile unread.
- Live updates. The app listens to Silo while it's on screen. Stop a film on the phone and Continue Watching on the TV catches up within seconds. A new notification shows at once. Settings changed in Silo's web app apply without a restart.
- Versions. A film with two cuts or two files shows a version button: Extended Edition, Theatrical Cut, 4K HDR or 1080p, with its length. Play uses the one you pick.
- Age advice. A Settings switch shows Common Sense Media's or MDBList's age next to the rating, with the source named. It's advice, not a certificate. The switch is saved on Silo for this profile.

## New in 0.11.0

Features from a full read of Silo's API docs, wired to the server's own endpoints.

- Can't decide? A button on Home opens Silo's Watch Tonight picks, one big title at a time, with why it's here. For you mixes taste picks; Pick up again shows what you started. Next pick moves on, and a passed title doesn't come back.
- Shuffle. Series pages, collections and All Films or All Series offer Shuffle. Silo picks each item and nothing repeats until the whole series, collection or library has played. Each pick starts from the beginning.
- Rows of collections on Home. Rows an admin builds from collections in Silo, such as Pixar or Christmas, now show. Before, the app dropped them.
- For You rows from Silo. Silo's per-profile rows, such as "Because You Enjoy Crime", sit under the first row on Home when recommendations on Home are on.
- Clear progress. The card menu on a part-watched film or episode clears the resume point without marking it unwatched.
- Episodes left. A series you started shows "3 left" in the corner.
- Smarter skipping. The player reads every marked range in a file: a cold-open recap, two intros, a mid-credits scene. Intro skip follows the profile's Silo setting: never, ask or always. Auto-skip recap and credits from Silo apply too.
- Spoiler hiding follows the profile's Silo setting for unwatched episode images and synopses, as well as the app's own.

## New in 0.10.0

- Collections in My List. Your own Silo collections show as tiles, lists synced from MDBList included. Open one for its titles in the list's order.
- Add from MDBList. With MDBList connected in Silo's Watch Providers, pick any list on your account, private or liked, and Silo adds it as a collection and keeps it in sync. Lists already added are not offered again.

## New in 0.9.0

The rest of the 0.8 roadmap. Scores and the path to 10 are in [docs/usability-0.9.md](docs/usability-0.9.md).

- A to Z rail. Sort any grid A to Z and press Right to jump by letter. Back returns to the start of the list.
- Titles under posters, in Settings.
- Tomatometer and audience score ranges in Filter: 90% and up, 75% and up, Fresh, Rotten. They show when your server holds those scores.
- Your audio and subtitle choice carries to the next episode when the language matches. Subtitles Off stays off.
- A film paused under the Fire TV screensaver picks up where you left it.
- Home keeps focus when a row refreshes. Back on a row scrolled right returns to its first card.
- Title pages open at once on Back. Mark watched, Not interested and My List confirm or say when Silo failed.
- Episodes panel in the player with season chips. Voice search fills the search box.
- Faster on a Fire TV Stick: lighter hero art, fewer art queries on Categories, cheaper fades, a Baseline Profile.

## New in 0.8.0

A usability pass from a full D-pad audit and research across Plex, Jellyfin, Wholphin, Moonfin, Emby, Infuse and Kodi. The report, with sources, scores and the roadmap, is in [docs/usability-0.8.md](docs/usability-0.8.md).

- Back returns to the poster you opened, in grids, lists and search. Panels keep focus inside and hand it back to what opened them when they close.
- Series pages show season chips and an episode shelf under the buttons, opening on the next episode.
- The audio and subtitle panel scrolls, so long track lists no longer run off screen. Long season lists and collections scroll too.
- The Play key plays from any card. "OK on a title: Play at once" works in grids and search.
- Player: one Back leaves the loading and error screens, FF can't jump a resumed film to 0:00, "countdown Off" is honoured, OK on the bar pauses, captions rise above the controls.
- Score sorts show only when most titles carry the score. Search starts on "a" and has a Clear key.
- The update offer waits in Settings instead of taking focus.

## New in 0.7.0

- Sorts turn round. Press the chosen sort chip again to flip it: newest first or oldest first, highest score or lowest, A to Z or Z to A. This works on All Films, All Series, every filter grid and every list.
- IMDb score ranges in Filter: 8 and up, 7 and up, 7 to 8, 6 to 7, under 6, or Choose a range with your own from and to. Combine a range with genre, year, language and watched state.
- Score sorts only show when Silo holds the scores. Tomatometer and Metacritic need the Silo admin setting for extra rating sources and a ratings plugin. Without them the chip stays hidden instead of sorting A to Z.
- Trailer button on every title page. A trailer file on the server plays in the app. A YouTube trailer opens in the YouTube app. With neither, Ethan Aura asks Silo to look for one.
- Down from the buttons on a series page opens its episodes.
- Clearer names. Films: Added to server, Release date. Series: Episode aired, Episode added to server, Series added to server, Premiere date. Rows: Just Aired on TV, New Episodes on Your Server, New Series on Your Server.
- Settings and every page take focus when you pick them from the side menu, so Right and OK work at once.
- Polish from a full screen walk: "1 title", shorter request labels on posters, clearer library tiles, rows fade under the Categories chips, title-page buttons no longer run off screen, episode dates read "Aired 14 May 2024".

## New in 0.6.6

- Right on the side menu always returns to the page, to the card you left. On Categories the open menu covers the first column of tiles, and Right did nothing.

## New in 0.6.5

- Emby-style loading: the TV no longer downloads your library. It keeps your newest 400 films and newest 400 series, plus the 200 best-rated titles in each of your three favourite film and series genres, read in pages of 200. The first load takes seconds on any server size, and recommendations reach back years.
- Films and Series open with rows straight from Silo: Recently Added and New Releases for films, Latest Episodes, New Episodes on Your Server and Recently Added for series. These cover the whole server.
- Every grid (All Films, All Series, categories, filters) shows Silo's first 100 titles at once, fetches the next 100 straight away and stays a page ahead as you scroll.
- Lists on Categories marked Whole server (genres, countries, decades, languages, studios and channels, 4K, HDR, your library) sort across everything Silo holds. Lists built on story keywords or critics' scores sort the titles on the TV.
- Search still covers everything.

## New in 0.6.4

- Servers of any size: the TV keeps at most 12,000 titles for lists and recommendations, sampled evenly across every library. A 59,000 title server no longer stalls Categories, Films or Series. Lists build off the main thread, and the saved copy writes in the background.
- 138 Netflix-style categories on Categories, from Action comedies and Anime dramas to Film noir, Korean TV and Christmas family films. Each is a live Silo query, so it covers the whole server. Categories whose genre Silo never uses stay hidden; empty ones say so.
- Genres, Decades and Languages rows on Categories, also straight from Silo.
- "Jump to" reaches every row on Categories.

## New in 0.6.3

- When Silo refuses to play a title, the screen shows Silo's own reason and code instead of "can't reach your server".
- Turning subtitles off during a film no longer breaks playback. Ethan Aura sent Silo a track number of -1, which Silo refuses.

## New in 0.6.2

- Films, Series and Categories open on libraries of 5,000 titles and more. The first load shows a running count, later launches open at once from a copy saved on the TV and refresh in the background.
- Keyword lists build about four times faster. Titles shared by several libraries (Movies, Movies - 4K, Remux) download once.
- Categories starts with a Libraries row: every Silo library, all films, all series, kids and family, and animation. Each opens a server-paged grid straight away.
- Release builds can carry the family server address (family.properties, never committed), so a new TV asks only for a username and password.
- Settings > Change server signs out and lets you type a new address. No reinstall needed.
- The app checks GitHub once a day and offers new versions. Nothing installs without OK.

## New in 0.6.1

- New name: Ethan Aura. Updates install over 0.6.0, sign-in and settings stay.
- A temporary password from Silo no longer leaves the TV stuck. Ethan Aura explains how to set a new one on a phone first.
- Releases publish ethan-aura.apk under a fixed name, so the download link above never changes.
- tools/emby-to-silo copies Emby users to Silo accounts. See its README.

## New in 0.6.0

Security
- Releases are signed with a private key. The old public debug key is gone. Uninstall 0.5.x once before installing 0.6.0: Fire OS refuses an update signed with a different key. Sign in again afterwards.
- The updater installs only an APK whose SHA-256 matches the checksum published with the release, whose package and signer match the installed app, and whose version is newer.
- User-installed certificates are no longer trusted. Stream addresses no longer carry your account token.

Playback
- Styled ASS and SSA subtitles drawn by libass on the Fire TV.
- Dolby Vision profile 7, and Dolby Vision files that also carry HDR10+ on the Stick 4K, 4K Max and 4K Plus, play as HDR10 instead of freezing or turning purple.
- Frame-rate matching switches the TV before the picture starts, and tells 23.976 from 24.
- Subtitles and audio pick the exact track. On a direct stream, audio changes without restarting.
- A paused film keeps its session. If Silo drops it, playback reopens where you were.
- Alexa can play, pause and seek. Night mode softens loud scenes. Playback > Stream shows direct play or transcode, and why.

Everywhere
- Larger text, Reduce motion, screen reader labels, My List confirmations, row positions, genre and category jumps, recent searches, calibrated match scores, and Settings > About this Fire TV.
- Films, Series and Browse page through any size of library.
- Fixed a crash on Fire OS 6 (Fire TV Stick 4K, 2018).

## Updates

Settings > Check for updates reads the releases of github.com/robobeirne/ethan-app. It downloads the newest APK, checks it against the release's .sha256 file, its package name, version and signing key, then opens the Fire TV installer. The first time, Fire OS asks you to allow Ethan Aura to install apps.

To publish an update, either press a button or push a tag.

The button: on GitHub open Actions, Release, Run workflow. Type the version, such as 0.26.0, and press Run. The run takes the newest commit on main with that version, creates the tag and publishes the release. The GitHub phone app has the same button.

The tag:

```
git tag v0.6.1 && git push origin v0.6.1
```

Either way the Release workflow runs the tests, builds and signs the APK, and publishes it with its .sha256. The release text comes from docs/release-notes/<tag>.md when that file exists. Without the file, GitHub writes the notes from the merged pull requests.

The workflow needs four repository secrets (Settings > Secrets and variables > Actions). Without them the run stops at the signing step and publishes nothing:

| Secret | Value |
|---|---|
| ETHAN_KEYSTORE_BASE64 | `base64 -w0 ethan-release.jks` |
| ETHAN_KEYSTORE_PASSWORD | from keystore.properties |
| ETHAN_KEY_ALIAS | ethan |
| ETHAN_KEY_PASSWORD | from keystore.properties |
| ETHAN_DEFAULT_SERVER | optional: your server address, built into the APK |

To build a signed APK locally, put keystore.properties in the project root (git ignores it):

```
storeFile=/path/to/ethan-release.jks
storePassword=...
keyAlias=ethan
keyPassword=...
```

Keep the keystore and its passwords safe and private. Lose them and no later version installs over Ethan Aura. Publish them and anyone can ship an update that Ethan Aura accepts.

To build in your family's server address, put family.properties in the project root (git ignores it), or set ETHAN_DEFAULT_SERVER in CI:

```
server=https://silo.example.com
```

A fresh install then opens on the username and password form for that server. Anyone with the APK can read the address, so the server's own logins still guard it.

Signing certificate SHA-256: `7B:57:90:B8:5A:7C:BF:84:51:E1:41:49:EF:E6:45:6C:B7:67:47:30:6E:39:EF:1B:3C:A1:11:66:32:77:F0:41`

## Credits

The demo title logos use fonts from Google Fonts under the SIL Open Font License 1.1: Abril Fatface, Archivo Black, Bebas Neue, Cinzel, DM Serif Display, Fraunces, Oswald, Space Grotesk and Syne. Inter is the interface font, also OFL.

Scores come from Silo's metadata. IMDb, Rotten Tomatoes, Metacritic, Letterboxd and Trakt are trademarks of their owners. Ethan Aura is not affiliated with them, or with Netflix.
