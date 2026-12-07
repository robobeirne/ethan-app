# Ethan

A Fire TV app for the Silo media server. Runs on every Fire TV Stick and Fire TV Cube on Fire OS 6 or later.

![Home](docs/screenshots/03-home.png)

## What it does

- Finds Silo on your home network, or takes an address.
- Signs in with a code or QR scan on your phone. Password as a fallback.
- Profiles with PIN lock.
- Home: billboard of the focused title, rows below. Continue Watching plays straight away.
- Films, Series and My List tabs. Search with a letter grid.
- Title page: Play or Resume, Restart, My List, thumbs rating, Mark watched, Episodes, More Like This, Details.
- Player: scrubbing with preview thumbnails, Skip Intro and Skip Recap, next-episode countdown, "Are you still watching?", audio and subtitle choice, speed.
- Reads the codecs, HDR formats and surround formats of your Fire TV and TV, so Silo plays files direct and transcodes only when it must.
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

| | |
|---|---|
| ![](docs/screenshots/02-profiles.png) | ![](docs/screenshots/04-home-rows.png) |
| ![](docs/screenshots/05-details.png) | ![](docs/screenshots/06-episodes.png) |
| ![](docs/screenshots/07-search.png) | ![](docs/screenshots/10-player-scrub.png) |
| ![](docs/screenshots/11-skip-intro.png) | ![](docs/screenshots/12-next-episode.png) |
