# Aurora

A Silo client for Fire TV. Open source, free, no account beyond your own Silo server.

Download the newest build: https://github.com/robobeirne/aurora/releases/latest/download/aurora.apk

On a Fire TV: open the Downloader app and enter the code 4033282.

Aurora runs on every Fire TV Stick and Fire TV Cube with Fire OS 6 or later. It does not run on Vega OS: the Fire TV Stick 4K Select (2025) and the 2026 Fire TV Stick 4K and HD cannot install Android apps.

Aurora is an independent project. It is not made or endorsed by Silo Media.

![Screens](docs/screens-overview.png)

## Start in three steps

1. Install Aurora on your Fire TV. See [Install](#install-on-a-fire-tv).
2. Open Aurora. It looks for Silo on your home network. Pick your server, or choose "Enter address manually" and type the address you use for Silo in a browser.
3. Sign in with a code, a QR scan or your Silo username and password. Pick a profile.

No server yet? Choose "Explore the demo library" on the first page. Aurora then shows sample titles and needs nothing else.

Outside your home network Aurora only connects over https.

## Get the most from your server

Aurora shows what your Silo server knows. A few server settings fill in the rest: Rotten Tomatoes and Metacritic scores, award collections, requests, subtitles, skip markers. Each takes a few minutes in Silo's admin pages.

The guide: [docs/server-setup.md](docs/server-setup.md)

## What it does

Looks
- Six looks for grown-ups. Aurora: northern light over a night sky. Daylight: ink on warm paper. Picture House: red velvet and brass. Noir: black and white. Neon: violet and pink. Classic: a black ground, larger pictures and one red line. Pick one in Settings, Look.
- Five places for children: Bedtime, Deep Sea, Outer Space, Jungle and Sweet Shop. A child picks one in Kids mode.
- The film in focus lights the page.
- One type scale of six sizes. Nothing you read is under 28 pixels at 1080p.
- The picture you press grows into the page, and the page into the film. Back plays the move in reverse. One switch turns the move into a fade.
- How the design was judged, round by round, with every score: [docs/design-scores.md](docs/design-scores.md).

Getting around
- Seven places in the side menu: Search, Home, Films, Series, My List, Kids, International. Settings sits below.
- Your profile's row at the top opens a page of your own: Switch profile, Notifications, Coming Up, the Lounge. The row shows your unread count.
- Back returns focus to the card, chip or door you came from.
- Menu opens a menu on every page. After a mark or a removal, Undo is its first line.

Home
- Opens on the title you are part-way through, with Resume in focus, the time left and the time the title would end. One press continues.
- One picture, one title, one line of facts and one main button. Further scores, cast and sound formats stand on the title's own page.
- Tonight: a strip of things to do this evening. The film on air on your first channel, one film pick with its end time, the advent door in December, your saga road, the next date on your calendar, a blind ticket, a film-night bracket, a quiz about your own library, and the door to the Lounge.
- Continue watching, films and series in rows of their own once both fill one. All films, All series and Categories stand at the top of the page.
- New on your server stands as a shelf of posters between the rows of wide cards.
- Top picks and Because you watched rows from a recommendation engine that runs on the Fire TV. Nothing leaves your server.
- Hide rows, reorder them, or build your own row from genre, score and year rules.
- Hold OK on any card for a menu: play, start over, My List, mark as watched, not interested.

Films and Series
- Rows to browse, or every title in one grid with an A to Z rail.
- Continue Watching, Recently Added and Newest Releases first. Then strips of Networks, Decades, Studios, Directors and Sagas.
- A Genres strip and an All button at the top: one press opens Comedy, Thriller or every title as a grid.
- A studio or network opens a page of its own: recently added, newest, best rated, and all its titles.
- Sort by date added, release, title, IMDb, Tomatometer or length.
- Best-of lists ranked by score, the critics' best of each year from 2020, and roads of Best Picture and Emmy winners.
- Tabs at the top: Featured, All, Continue, For you, Best of, then Sagas on Films and Networks on Series. Categories, Actors and Best Picture sit in More ways in.

International
- Films and Series tiles: every title not in English, newest added first.

Kids
- One section for every animated, family and children's film and series on your server, in two halves: Films and Series.
- Animated and Live action chips cut either half to one kind.
- A tile for each maker your server holds titles from: Disney, Pixar, DreamWorks, Illumination, Nickelodeon, Cartoon Network, Studio Ghibli, Aardman, CBeebies and more. A tile opens everything the maker made.
- Genres and Decades strips under the makers: Animation, Adventure, Comedy, the 2010s, the 1990s and so on, each a grid of its own.
- Further down the page: Characters and Worlds (sagas a child knows, each opening its road), Ages in three bands, and Languages.
- Rows for new arrivals, cartoons, live action, the youngest viewers, adventures, comedies and classics.
- Nothing rated above 12 or PG-13, no horror, no late-night cartoon channels.

Categories
- Opens from More ways in on Films or Series.
- More than 100 lists built from your own library: genres, themes, countries, decades, awards, picture quality.
- Networks, studios, directors and film sagas each have a page. More than 250 networks, studios and kids' makers show their official logo in white, loaded from TMDB. Directors show a portrait from your server.

Title page
- Title, one line of facts, two lines of story, then Play. More holds the rest.
- Episodes with spoiler protection: stills blurred and descriptions hidden until watched.
- Cast and crew, Collections and Details one press down.
- Cast and crew pages, collections in release order, trailers played inside the app.
- All scores your server holds, on Details. Plain text marks, no score-site logos.
- With a free MDBList key of your own: eleven scores on title pages, from IMDb and Letterboxd to MyAnimeList and AniList. You choose which ones show, sort by any of them, and filter by ranges joined with "and" and "or".
- Cast ages ("34 here, 61 now"), one verdict chip from written rules, and Academy Award wins and nominations from a table which comes with the app.
- Series: a grid of every episode's score with season averages and the five best, the time left with the date you would finish by, a "Previously on" card after three weeks away, and missing episodes named.
- Ribbons on series posters: "New episode", "Returns 12 Jan", "Ended", "Cancelled".
- Film barcode on the pause card and the title page, made on the device from the seek pictures.
- Content warnings from Does the Dog Die with your own key, for the topics you pick.
- Providers on Home: pick Netflix, Disney+, HBO or another service and the app takes on its colours and logo, with that service's films and series from your server together on one page.

Player
- Direct play wherever the Fire TV and TV allow. Aurora reports codecs, HDR and surround formats to Silo, so the server transcodes only when it must.
- Preview thumbnails while scrubbing, chapters (press Up over the film for a strip of them while the film goes on), Skip Intro and Skip Recap, next-episode countdown.
- Sound and subtitles in one place beside the film: tracks, size, style, timing, and online subtitle search through your server.
- Styled ASS and SSA subtitles. Frame rate matching for 24p films. Hold OK for 2x speed.
- Text and Blu-ray picture subtitles are fetched and drawn by Aurora, outside the film stream. A slow subtitle file costs the subtitles, not the film.
- One stream per television at a time. A jump through the server closes the old stream before it opens the next, so quick jumps stay inside your account's stream limit.
- A stream which stalls is opened again at the same second, up to three times. After that the film stops with a choice: Try again, Lower quality, Back.
- One Playback panel with its parts listed and what each stands at: speed, quality, picture, version, sleep timer, sound, stream.
- Moments: save a place in a film and return to it. After a long jump, one press takes you back. Find a line: search the subtitles of what plays and jump there.
- "You saw them in" for the people on screen.
- Intro and credits skip from TheIntroDB where the server has no markers. Off until you turn it on.
- House lights: a Home Assistant webhook or a Philips Hue bridge dims the room for a film. Off until you set it up.
- Listen mode on Android phones and tablets: the sound plays on with the screen locked.

For the household
- Profiles with PIN lock. Kids mode, with the grown-ups' PIN or a sum on every way out. Simple mode with large tiles.
- Requests: search finds titles not on your server, and Silo's request service fetches them.
- Type a search on your phone: a QR code opens a typing page, on the same Wi-Fi.
- Movie Night bracket, Watch Tonight, an Advent calendar in December, a year in review, badges.
- The Lounge also holds Cinema Passport (a world map of the countries your films come from), Seen it? (mark the films you know, one card at a time), Poster Duels (rank what you watched, "Your top 50" after twenty duels), weekly quests with a stamp for three of three, On this day (also a Home row), and Six Degrees: the shortest chain of titles between two actors on your server.

Outside services
- Aurora talks to your Silo server. Four additions talk to a service of their own, and each is off until you turn it on.
- TVmaze, with "Check seasons against TVmaze" on: a series' IMDb number goes to api.tvmaze.com. No key, no account. Episode lists from TVmaze, CC BY-SA 4.0.
- TheIntroDB, with its skip markers on: the title's TMDB number, season, episode and length go to theintrodb.org.
- Does the Dog Die, once you enter your key: the title's IMDb number goes to doesthedogdie.com with your key, its TMDB number where Silo has no IMDb number, its name where Silo has neither.
- House lights talks only to the Home Assistant address and the Hue bridge you enter. "Find my bridge" asks discovery.meethue.com once per press. The title of what you watch goes to Home Assistant only with "Send the title" on, and never for Incognito viewing.
- For Home Assistant: make an automation with a Webhook trigger and copy its webhook ID into Settings, House lights. The app posts `{"event":"play|pause|resume|credits|stop","title":"","kind":"film|episode"}`.
- Moments, the duel ranking, the passport, the quest stamps and the pace book stay on the device, for each profile.

Proof
- Settings, Speed on this Fire TV: Aurora times its own start, its answer to a key press, its frames, the frames of its page turns, its memory and the start of playback, and sets each beside the bar Amazon publishes. Nothing leaves the device.
- Every page tells a screen reader its name as the page opens. The player's time bar says the position, the length and the keys which move it.

Updates
- A new release brings up a prompt with the Downloader code, checked every 4 hours.
- Settings > Check for updates installs the newest release from this repository. Aurora checks the download's checksum, package, version and signing key before the Fire TV installer opens.

The full history is in [CHANGELOG.md](CHANGELOG.md).

## Install on a Fire TV

1. On the Fire TV open Settings > My Fire TV > Developer options. No Developer options? Open Settings > My Fire TV > About and press OK seven times on the device name.
2. Install the Downloader app from the Amazon Appstore.
3. In Developer options, turn on "Install unknown apps" for Downloader.
4. In Downloader, enter this code and install the file:

```
4033282
```

The code is a short form of this address. Either one works:

```
https://github.com/robobeirne/aurora/releases/latest/download/aurora.apk
```

From a computer instead: turn on ADB debugging in Developer options, then

```
adb connect <fire-tv-ip>:5555
adb install aurora.apk
```

Each release also carries `aurora.apk.sha256`. Compare it with `sha256sum aurora.apk` if you want proof of an untouched download.

## Install on an Android phone or tablet

The phone and tablet app is in early testing. One file serves both: phones get a bottom bar, tablets a side rail. It needs Android 8 or later and installs beside the Fire TV app.

1. On the phone or tablet, open this address in the browser:

```
https://github.com/robobeirne/aurora/releases/latest/download/aurora_phone.apk
```

2. Open the downloaded file. Android asks once to allow installs from the browser: allow it, go back and tap Install.
3. Sign in with your Silo server address, or try the demo library.

Downloads: the button beside My List on a film, or on an episode's line, keeps the title on the device for watching with no connection. The button shows once the person who runs your Silo server has switched downloads on for your account.

The app has no updater yet. For a new version, download the same address again and install over the old one: your sign-in stays. Each release carries `aurora_phone.apk.sha256` too.

## Screens

Rendered by the test suite against the demo library at 1920x1080. `./gradlew :app:recordRoborazziAuroraDebug` writes every screen, about 200 of them, to `app/build/outputs/roborazzi`.

| | |
|---|---|
| ![](docs/screenshots/214-home-aurora.png) | ![](docs/screenshots/216-profiles-aurora.png) |
| ![](docs/screenshots/215-home-tonight.png) | ![](docs/screenshots/14-top-ten.png) |
| ![](docs/screenshots/05-details.png) | ![](docs/screenshots/06-episodes.png) |
| ![](docs/screenshots/33-all-series.png) | ![](docs/screenshots/35-categories-films.png) |
| ![](docs/screenshots/07-search.png) | ![](docs/screenshots/230-chapters-over-film.png) |
| ![](docs/screenshots/220-speed-on-this-fire-tv.png) | ![](docs/screenshots/15-card-menu.png) |
| ![](docs/screenshots/221-rail-six.png) | ![](docs/screenshots/222-you.png) |
| ![](docs/screenshots/224-home-poster-shelf.png) | ![](docs/screenshots/27-player-chapters.png) |
| ![](docs/screenshots/240-looks.png) | ![](docs/screenshots/241-places.png) |
| ![](docs/screenshots/198-kids-big-names.png) | ![](docs/screenshots/199-kids-maker-grid.png) |

## Build it yourself

Needs JDK 21 and the Android SDK (platform 37.2).

```
./gradlew :app:assembleAuroraDebug            # a debug APK, no signing key needed
./gradlew :silo:jvmTest :app:testAuroraDebugUnitTest   # unit and screen tests
./gradlew :app:lintAuroraDebug                # Android lint
./gradlew :app:recordRoborazziAuroraDebug     # screenshots of every screen
./gradlew :phone:assembleAuroraDebug          # the phone and tablet app, a debug APK
./gradlew :touch:testAndroidHostTest :phone:testAuroraDebugUnitTest   # its tests
./gradlew :ios:compileKotlinIosArm64            # the iPhone and iPad app's Kotlin half, on any machine
```

- `silo/`: the shared core. The Silo API client, the playback protocol, the list and recommendation rules and the demo library. Kotlin Multiplatform: it builds for Android and the JVM and compiles for iOS. Tested on the JVM.
- `app/`: the Fire TV app. Jetpack Compose, Media3 ExoPlayer, Coil.
- `touch/`: the phone and tablet screens, in Compose Multiplatform: sign-in, profiles, Home, Films, Series, Search and the title page. The same screens build for iPhone and iPad.
- `phone/`: the Android phone and tablet app around those screens, with the player (Media3 and the FFmpeg sound decoder, as on the Fire TV). In early testing.
- `ios/`: the iPhone and iPad app around the same screens, with Apple's own player. The Kotlin half builds the TouchKit framework; `ios/app/` holds the SwiftUI shell and an XcodeGen spec. On a Mac: `brew install xcodegen`, `cd ios/app && xcodegen generate`, then open `Aurora.xcodeproj` and run. In early testing.
- `brands/`: the name, app id and update source of each build. See [docs/brands.md](docs/brands.md) to ship the app under your own name with your server address built in.

Signed releases are described in [docs/releasing.md](docs/releasing.md).

## Contributing

Bug reports and ideas are welcome in the issue list. Say which Fire TV model and which Silo version you use. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Licence

Aurora is free software under the GNU General Public License, version 3. See [LICENSE](LICENSE). Bundled fonts and libraries keep their own licences: see [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

Silo is a trademark of Silo Media L.L.C. IMDb, Rotten Tomatoes, Metacritic, Letterboxd, RogerEbert.com, Trakt, TMDB, MyAnimeList, AniList, MDBList, Netflix, Fire TV and the names and logos of the other services, channels and studios shown in the app are trademarks of their owners. Aurora is not affiliated with any of them. Scores come from your Silo server's metadata.
