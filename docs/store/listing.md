# Amazon Appstore listing kit

Everything the Appstore submission form asks for, ready to paste. The developer account, the tax and bank details and the final press of Submit are the owner's.

Check each limit against the form on the day. Amazon changes field lengths and image sizes without notice.

## Before you submit

| Item | State |
|---|---|
| Signed APK | A store build of the newest version. See "The APK to submit". Not `aurora.apk` from GitHub: the GitHub build carries the updater. |
| Package name | `io.github.robobeirne.aurora` |
| Licence | GPL-3.0. The Appstore accepts GPL apps. Give the source link in the description. |
| Devices | Fire OS 6, 7 and 8 Fire TV devices. Untick tablets and phones. Vega OS devices take no APK. |
| A way for the reviewer to test | "Explore the demo library" on the first page. No server, no account. |
| Trademark | Aurora is the app's own name. Silo is named only as the server the app connects to. |
| In-app purchases, ads, accounts | None. |
| Data collected | None. The app talks to the user's own server and to TMDB's image server for brand logos. |

## Text

Title

    Aurora for Silo

Short description

    A Fire TV client for your own Silo media server. Open source. No ads, no tracking, no account beyond your server.

Long description

    Aurora plays the films and series on your own Silo media server, on any Fire TV with Fire OS 6 or later.

    Home opens on the title you are part-way through. One press continues. A line tells you how long is left and when the title ends.

    Tonight, a strip on Home, shows what your library offers this evening: a film on air on your own channel, one pick with its end time, the next film on a saga you started, a quiz about your own collection.

    Films, Series and Kids each have their own section, with genres, decades, networks, studios, directors and sagas one press away. More than 100 lists build themselves from your library.

    The player shows what your server sends and why: direct play or transcode, resolution, HDR, Dolby Vision, sound format. Skip intro, chapters with pictures, an intermission on long films, a sleep timer, subtitle timing.

    Requests, a calendar of coming episodes, profiles with a PIN, a Kids mode with an age band and a Simple mode with large cards are all built in.

    A sky of northern light sits behind every page and takes its colour from the artwork in focus. Prefer the plain look? Settings, Interface, Look, Classic.

    No Silo server yet? Choose "Explore the demo library" on the first page.

    Aurora is free and open source (GPL-3.0): https://github.com/robobeirne/aurora
    Aurora is an independent project. Silo Media did not make or endorse the app.

Feature bullets

    - Home opens on your title, with Resume in focus and the end time on screen
    - Tonight: live picks from your own library, with times
    - Kids section, Kids mode and profile PINs
    - Direct play first, with the reason shown when a file transcodes
    - No ads, no tracking, no account beyond your own server

Keywords

    silo, media server, self-hosted, home media, films, series, player, open source, kids mode

Category

    Movies & TV

What's new: paste the newest file from `docs/release-notes/`.

## Images

| Asset | File | Size |
|---|---|---|
| Small icon | `docs/store/icon-114.png` | 114 x 114 |
| Large icon | `docs/store/icon-512.png` | 512 x 512 |
| Fire TV app icon | `docs/store/firetv-icon-1280x720.png` | 1280 x 720 |
| Screenshot 1 | `docs/screenshots/214-home-aurora.png` | 1920 x 1080 |
| Screenshot 2 | `docs/screenshots/215-home-tonight.png` | 1920 x 1080 |
| Screenshot 3 | `docs/screenshots/05-details.png` | 1920 x 1080 |
| Screenshot 4 | `docs/screenshots/27-player-chapters.png` | 1920 x 1080 |
| Screenshot 5 | `docs/screenshots/198-kids-big-names.png` | 1920 x 1080 |
| Screenshot 6 | `docs/screenshots/216-profiles-aurora.png` | 1920 x 1080 |

Every screenshot comes from the demo library. The titles and artwork are made up for the app, so no studio's artwork appears in the listing.

Brand logos on the Networks, Studios and Kids pages load from TMDB at run time. Keep those pages out of the listing's screenshots: a store image with a studio's logo invites a trademark question.

## Content rating answers

- Violence, sex, drugs, gambling, profanity in the app itself: none. The app shows the user's own library.
- User-generated content: none.
- Account creation: none in the app.
- Web browsing: none.
- Location: not used.
- Advertising: none.

## The APK to submit

Build the store APK with the store flag:

    ./gradlew :app:assembleAuroraRelease -Pstore=true

- The flag leaves the update source empty. Settings shows no "Check for updates" line and the app never looks for a release on GitHub.
- The flag removes the REQUEST_INSTALL_PACKAGES permission from the manifest. Amazon's policy asks a store app to leave updates to the store.
- Sign the store APK with the same key as the GitHub releases. Whether a store install then replaces a GitHub install depends on Amazon: if the Appstore applies a signature of its own, the two builds do not replace each other and one has to be uninstalled first. Unverified here. Check the signing choice on the submission page.
- Check before upload: `aapt2 dump permissions app/build/outputs/apk/aurora/release/*.apk` lists no REQUEST_INSTALL_PACKAGES.

## Test instructions for the reviewer

    1. Open the app.
    2. On the first page choose "Explore the demo library".
    3. Pick the profile Alex.
    4. Home opens with a title in progress. Press OK to resume. Playback in the demo uses a short sample clip.
    5. Left opens the side menu: Search, Home, Films, Series, Kids, My List, Settings. The profile's row at the top opens Notifications, Coming Up and the Lounge.
    No server or sign-in is needed for the demo.

## After approval

- Add the Appstore link to the README beside the Downloader code.
- Add the Appstore link to the release notes of the next GitHub release.
