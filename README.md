# Ethan

A Fire TV app for the Silo media server. Runs on every Fire TV Stick and Fire TV Cube on Fire OS 6 or later.

![Screens](docs/screens-overview.png)

## What it does

Ethan follows the Netflix TV layout and fixes the things people complain about in it. Each line below names the complaint and the fix.

Navigation and Home
- Left rail with icons, opens to labels on focus. Netflix moved nav to the top in 2025 and is now testing a rail again. Plex had to restore its sidebar after removing it.
- Billboard describes the focused card: logo, Top 10 rank, year, age rating, length, 4K, HDR, Dolby Vision, Atmos, scores, synopsis, genres and moods.
- Five to six cards per row instead of three or four. The 2025 Netflix tiles were the top complaint about that redesign.
- Top 10 on your server today, with the large numerals, from Silo's own watch data.
- Callouts on cards: New Series, New Season, New Episode, Finale, Recently Added.
- Hold OK or press Menu on any card: Play, Start from the beginning, More info, My List, Remove from Continue Watching, Mark watched, Not interested. Netflix hides most of these or has none.
- Play key on a card plays at once. OK opens the title page, or plays, per profile.
- Rows from real data: Critically Acclaimed, Hidden Gems, genre rows, mood rows from keywords, International, Under 100 Minutes, by decade, Unwatched, A to Z.

Scores and genres
- IMDb, Rotten Tomatoes Tomatometer and Popcornmeter, and Metacritic on the billboard and title page, coloured by the bands each site uses. Letterboxd and Trakt show when a Silo plugin supplies them. Plain text marks, no third-party logos.
- Browse grid with filters Netflix never offered: type, genre, decade, language or country, minimum IMDb score, watched state. Sort by date added, release, IMDb, Tomatometer, Popcornmeter, runtime, title or random. Remembered per profile.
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
./gradlew :silo:test                # Silo API client tests
./gradlew :app:recordRoborazziDebug # screenshots of every screen at 1920x1080
```

## Layout

- `silo/`: the Silo v2 API client, playback protocol v3, demo library. Plain Kotlin, tested on the JVM.
- `app/`: the Fire TV app. Jetpack Compose, Media3 ExoPlayer, Coil.

## Screens

Rendered by `ScreensTest` against the demo library at 1920x1080. All 21 are in `docs/screenshots`.

| | |
|---|---|
| ![](docs/screenshots/03-home.png) | ![](docs/screenshots/14-top-ten.png) |
| ![](docs/screenshots/15-card-menu.png) | ![](docs/screenshots/13-rail.png) |
| ![](docs/screenshots/05-details.png) | ![](docs/screenshots/06-episodes.png) |
| ![](docs/screenshots/17-browse.png) | ![](docs/screenshots/19-person.png) |
| ![](docs/screenshots/07-search.png) | ![](docs/screenshots/20-settings.png) |
| ![](docs/screenshots/21-collection.png) | ![](docs/screenshots/12-next-episode.png) |

## Credits

The demo title logos use fonts from Google Fonts under the SIL Open Font License 1.1: Abril Fatface, Archivo Black, Bebas Neue, Cinzel, DM Serif Display, Fraunces, Oswald, Space Grotesk and Syne. Inter is the interface font, also OFL.

Scores come from Silo's metadata. IMDb, Rotten Tomatoes, Metacritic, Letterboxd and Trakt are trademarks of their owners. Ethan is not affiliated with them, or with Netflix.
