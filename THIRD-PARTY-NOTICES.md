# Third-party notices

Aurora itself is licensed under the GNU General Public License, version 3 (see LICENSE). It ships with the fonts and libraries below, each under its own licence.

## Fonts

All fonts are under the SIL Open Font License 1.1. The licence text is in `app/src/main/assets/licenses/` and at https://openfontlicense.org.

| Font | Copyright | Used for |
|---|---|---|
| Aurora Sans (cuts of Mona Sans at fixed widths and weights, renamed as the licence asks) | Copyright (c) 2022 The Mona Sans Project Authors (https://github.com/github/mona-sans), with Reserved Font Name "Mona" | Interface text and names |
| Fredoka | Copyright 2016 The Fredoka Project Authors (https://github.com/hafontia/Fredoka-One) | Kids mode |
| Abril Fatface | Copyright (c) 2011, TypeTogether (www.type-together.com), with Reserved Font Names "Abril" and "Abril Fatface" | Demo title logos |
| Archivo Black | Copyright 2017 The Archivo Black Project Authors (https://github.com/Omnibus-Type/ArchivoBlack) | Demo title logos |
| Bebas Neue | Copyright 2019 The Bebas Neue Project Authors (https://github.com/dharmatype/Bebas-Neue) | Demo title logos |
| Cinzel | Copyright 2020 The Cinzel Project Authors (https://github.com/NDISCOVER/Cinzel) | Demo title logos |
| DM Serif Display | Copyright 2014 - 2017 Adobe Systems Incorporated (http://www.adobe.com/), with Reserved Font Name 'Source'. Copyright 2019 Google LLC. | Demo title logos, the Picture House look |
| Fraunces | Copyright 2020 The Fraunces Project Authors (github.com/undercasetype/Fraunces) | Demo title logos |
| Oswald | Copyright 2016 The Oswald Project Authors (https://github.com/googlefonts/OswaldFont) | Demo title logos |
| Space Grotesk | Copyright 2020 The Space Grotesk Project Authors (https://github.com/floriankarsten/space-grotesk) | Demo title logos, the Neon look |
| Newsreader | Copyright 2020 The Newsreader Project Authors (http://github.com/productiontype/Newsreader) | The Picture House look |
| Syne | Copyright 2019 The Syne Project Authors (https://gitlab.com/bonjour-monde/fonderie/syne-typeface) | Demo title logos, the Noir look |

## Libraries in the app

| Library | Licence |
|---|---|
| AndroidX: Compose, Activity, Lifecycle, Media3 (ExoPlayer, HLS, Session, UI) | Apache License 2.0 |
| Kotlin standard library, kotlinx.coroutines, kotlinx.serialization | Apache License 2.0 |
| OkHttp | Apache License 2.0 |
| Coil | Apache License 2.0 |
| ZXing core | Apache License 2.0 |
| ass-media (io.github.peerless2012) | MIT License |
| libass, bundled by ass-media | ISC License |
| FreeType, bundled by ass-media | FreeType License |
| HarfBuzz, bundled by ass-media | MIT License |
| FriBidi, bundled by ass-media | GNU LGPL 2.1 or later |
| media3-ffmpeg-decoder (org.jellyfin.media3), the Media3 FFmpeg extension as built by the Jellyfin project. Sound decoders only. https://github.com/jellyfin/jellyfin-androidx-media | GNU GPL 3.0 |
| FFmpeg, bundled by media3-ffmpeg-decoder. https://ffmpeg.org | GNU GPL 3.0 in this build (LGPL 2.1 or later for most of its parts) |
| desugar_jdk_libs | GNU GPL 2 with the Classpath Exception |

## Libraries used only to build and test

JUnit (EPL 1.0), Robolectric (MIT), Roborazzi (Apache 2.0), MockWebServer (Apache 2.0), the Android Gradle Plugin and Gradle (Apache 2.0).

## Names

Silo is a trademark of Silo Media L.L.C. IMDb, Rotten Tomatoes, Metacritic, Letterboxd, Trakt, Netflix, Amazon and Fire TV are trademarks of their owners. Aurora shows scores as plain text supplied by your Silo server, with no score-site logos. The film and series titles in the demo library are invented.

## Logos and portraits

The logos on network, studio and kids' maker tiles belong to their owners. Aurora stores none of them. The app loads each one at run time from TMDB's image server, to name the brand whose titles a tile opens, and Settings turns them off. Portraits of directors come from your own Silo server. This product uses TMDB images but is not endorsed or certified by TMDB.
