# Silo's own apps against Ethan Aura: what to take

Assessment date: 10 December 2026. Ethan Aura 0.27.0 (main at c8e0412) against the Silo server and web client at commit c710991 (7 December 2026).

## Verdict

Ethan Aura already matches or beats Silo's web player on the controls a person touches most: trickplay, chapters, skip markers, next episode, speed, quality, subtitle search and style, track memory, a sleep timer and an ends-at clock. Silo's player has no sleep timer at all.

Silo's player is ahead in four places, and each one rests on a server capability Ethan Aura never calls:

1. Changes mid-film without a restart. Silo replans the running session for a new audio track, a new subtitle or a far seek. Ethan Aura opens a new session, which costs two to five seconds of black screen each time.
2. Subtitle timing. Silo shifts subtitles locally in 100 ms steps, at once. Ethan Aura asks the server in 500 ms steps and reopens the stream.
3. A live control channel. Silo's player listens on a socket for "subtitle ready", admin messages and "server restarting". Ethan Aura hears none of them.
4. The end of things. Silo has a full page at the end of an episode and of a series, with what to watch next. Ethan Aura shows a corner card and leaves the player when a series ends.

Outside the player, Silo's apps had four things Ethan Aura lacked or did poorly. All four ship in 0.28.0: a full taste picker, directors, studios and a Kids mode.

Overall score, weighted (method below): Silo web player 3.9 of 5. Ethan Aura 0.27.0 3.7. Ethan Aura with the 0.28 and 0.29 work 4.5.

## Method

- Read the web player source under `web/src/player` (components, hooks, realtime protocol), the playback protocol notes in `docs/architecture/playback-protocol-v3.md`, the recommendation notes in `docs/architecture/recommendations.md`, and the API handlers under `internal/apiv2` and `internal/api/handlers`.
- Read Ethan Aura's player (`app/src/main/kotlin/app/ethan/tv/ui/player/PlayerScreen.kt`, `Engine.kt`) and client (`silo/src/main/kotlin/app/ethan/silo`).
- Compared feature by feature. A feature counts as "has" only when the code path exists end to end.
- Limit: the Silo server was read, not run. Claims about Silo are claims about its source at the commit above. Timing figures for Ethan Aura's session restarts are estimates from the code path, not measurements on a Fire TV.
- Silo is AGPL-3.0-or-later. Ideas and API shapes only. No code was copied.

## Rubric and scores

Each area scores 0 to 5. 5 means nothing a mainstream streaming app does is missing. 3 means the feature exists with a clear gap. Weights reflect how often a person meets the area on a television.

| Area | Weight | Silo web | Ethan 0.27 | Ethan after 0.29 | Why |
|---|---|---|---|---|---|
| Core transport: seek, trickplay, chapters, speed | 20% | 4.5 | 4.0 | 4.5 | Silo: speeds to 3x, skip intervals from the profile. Ethan: speeds to 2x, fixed 10 s on screen. |
| Subtitles | 15% | 4.5 | 3.5 | 4.5 | Silo: instant local delay, any-language search, AI translation, formats shown. Ethan: slower delay, three languages. |
| Audio and versions | 10% | 4.0 | 3.0 | 4.5 | Silo: codec and default marks, version list in the player, replans on change. Ethan: names only, version on the title page only, restart on change. |
| Skip and autoplay | 15% | 4.5 | 4.0 | 4.5 | Silo: undo after an automatic skip, a full next-up page, series-end page. Ethan: no undo, corner card. |
| Picture: quality, fill, stats | 10% | 4.0 | 3.0 | 4.5 | Silo: fill and zoom, a live stats overlay. Ethan: fit only, a static stats panel. |
| Resilience: stalls, recovery, server events | 10% | 4.0 | 4.0 | 4.5 | Level on stall recovery. Silo adds the control socket. |
| Household: sleep timer, still watching, incognito, plot shield | 10% | 2.5 | 5.0 | 5.0 | Ethan leads: sleep timer, hold for 2x, per-series speed, incognito, spoiler shield. |
| Discovery around the player: taste, directors, studios, kids | 10% | 4.0 | 2.5 | 4.5 | All four built in 0.28. |
| Weighted total | 100% | 3.9 | 3.7 | 4.5 | |

## The player, feature by feature

### Level today

Trickplay thumbnails, chapters, skip markers with ask, always and never, next-episode countdown, still watching, speed, quality menu, automatic quality drop on buffering, failure-recovery replan, subtitle search, sync to audio, subtitle style, per-series track memory, report a problem, ends-at time, shuffle advance, speed test.

### Silo ahead, Ethan Aura partial

| Feature | Silo | Ethan Aura 0.27 | Where |
|---|---|---|---|
| Subtitle delay | ±100 ms to ±10 s, local, instant | 0.5 s steps through the server, stream reopens | Silo `web/src/player/components/SubtitleMenu.tsx`, `hooks/useSubtitleDelay.ts`. Ethan `PlayerScreen.kt` 1880 to 1920 |
| New subtitle without a restart | Socket event `subtitle_ready` | Session reopens | Silo `web/src/player/realtime-protocol.ts`. Ethan `PlayerScreen.kt` 1040 |
| Audio, subtitle and far-seek changes | Replan with `track_change`, `seek_reanchor` | New session. Replans only for failure and quality | Silo `docs/architecture/playback-protocol-v3.md` §6. Ethan `PlaybackSession.kt` 162, 224 |
| Version switch | "Source file" list inside the player | Title page only. `plan.effective_media_file_id` is never read | Silo `components/QualityMenu.tsx`. Ethan `Playback.kt` 238 |
| Playback info | Live overlay, refreshed each second, film keeps playing | Static rows in a modal panel | Silo `components/PlaybackInfoOverlay.tsx` |
| Skip intervals | On-screen buttons follow the profile's intervals | Only the remote's FF and RW keys do. On-screen and D-pad fixed at 10 s | Silo `PlayerControls.tsx` 343. Ethan `PlayerScreen.kt` 844, 851 |
| Next-up timing | `playback.next_up_prompt_seconds` | Setting is read but the player uses the credits marker or the last 30 s | Silo `web/src/playback/nextUpPrompt.ts`. Ethan `PlayerScreen.kt` 652 |
| Up Next page | Autoplay toggle, "You've finished X" with On Deck, shuffle "Pick another" | Corner card. A finished series leaves the player. `skipShuffle` exists and is unused | Silo `components/PlayingNextScreen.tsx` |
| Undo after an automatic skip | "Intro skipped. Undo" | Silent | Silo `hooks/useIntroSkipPrompt.ts` |
| Subtitle search scope | Any language | Three languages, top eight results | Ethan `PlayerScreen.kt` 1933 |
| Track lists | Codec and Default mark on audio. Format and source on subtitles | Names only | Ethan `PlayerScreen.kt` 1526 |
| Speeds | 0.5x to 3x | To 2x | |

### Silo has, Ethan Aura lacks

| Feature | Worth building for a family TV app? |
|---|---|
| Fill screen and zoom, saved to `player.video_gravity` | Yes. Old 4:3 series and 2.39:1 films on a 16:9 set are daily cases. |
| AI subtitles: translate or transcribe (`POST /api/v2/subtitles/ai/translate`) | Yes, if the server has it enabled. One menu row. |
| Admin messages and remote control over the socket (`display_message`, `server_restarting`, pause, stop) | Messages yes: "the server restarts in 2 minutes" explains a stall. Remote control no: low value at home. |
| Previous-episode button | Yes. The Previous key restarts the episode today. A second press should go back one. |
| Live marker and chapter thumbnail updates | Low. Rare event. |
| Marker editing | No. An admin job, better on a laptop. |
| Marker source and confidence line | No. Jargon on a TV. |
| Multi-part files | Low. Rare in a tidy library. |
| Watch Together | Not now. Large build, needs two households on the app, and the family watches in one room. |

### Ethan Aura ahead

Sleep timer. Hold OK for 2x. Speed remembered per series. Incognito playback. Plot shield for unwatched episodes. Subtitle rules ("subtitles on when the audio is not English"). Confirm before marking watched. "Still watching" with a count. Frame-rate matching and Dolby Vision handling for Fire TV. None of these exist in Silo's web player.

## Server capabilities Ethan Aura never calls

- Control socket: `POST /api/v2/playback/sessions/{id}/control/ws-ticket`, `GET .../control/ws`, `GET /api/v2/playback/sessions/control/capabilities`.
- Replan reasons beyond failure and quality: `track_change`, `seek_reanchor`, `seek_failure_recovery`, `output_change` on `POST /api/v2/playback/{id}/replan`.
- AI subtitles: `POST /api/v2/subtitles/ai/translate`, `GET /ai/status`, `/ai/quota`, `/ai/jobs/{id}`.
- Shuffle skip: `POST /api/v2/shuffles/{id}/skip`.
- Session start fields: `allow_alternate_versions`, `paused_timeout_v1`, `marker_thumbnails_v1`. Plan fields: `effective_media_file_id`, `degradation_warnings`.
- Route event `plan_summary` with `throughput_kbps`: the server tunes its choices with it. Ethan Aura never sends it.
- Device settings: `player.video_gravity`, `player.audio_sync_ms`, `player.subtitle_sync_ms`, `player.playback_speed`.
- Taste: `GET /api/v2/recommendations/taste-profile`, the picker's `cursor` (used from 0.28).
- Profiles: create, edit, limits and avatars (`POST/PATCH/DELETE /api/v2/profiles`).

## Beyond the player: four features, built in 0.28.0

### Taste picker (Silo calls it "taste seed")

Silo's flow: a new profile lands on a poster wall, ticks three or more titles, and the server rebuilds its rows within seconds. Picks are ordinary favourites. Levels: no picks gives global rows only, 1 to 2 gives one personal row, 3 to 9 interleaves personal rows, 10 or more puts them first (`docs/architecture/recommendations.md`).

Ethan Aura 0.27 had a one-page picker with 30 titles, no minimum, no pre-ticks and no summary. 0.28 closes each gap:

- More posters load as you move down (the server's cursor).
- Favourites you already have arrive ticked. Removing a tick removes the favourite.
- Three picks minimum. A meter shows the first three. The line under the title says what the next picks earn.
- Opens once by itself for a new profile. "Not now" is remembered. The button on Home and the row in Settings stay.
- After Done, a taste page: a sentence ("You lean towards Drama, Mystery and Crime"), the genres, what fed the taste, and your picks. Home refetches three times over the next minute as the server finishes.
- Settings, Personalize, Your taste shows the same page at any time.

### Directors

Silo has no director page. It has a query rule: `{"field":"director","op":"is","value":"<name>"}`. Ethan Aura 0.28 adds a table of 58 directors, each a road of their films oldest first, drawn like a saga. The page for one director also asks the server for every film it credits to them, so films outside the table join the road at their year. Entry points: Films, the Lounge, and a pill on a director's own page.

### Studios

Silo exposes `studios[]` on every title and counts per studio (`GET /api/v2/catalog/filters/search?facet=studio`, capped at 50). Ethan Aura 0.28 groups about 90 studio brands under one tile each (Warner Bros. Pictures and Warner Bros. are one tile), on shelves: the majors, independent and arthouse, animation, labels such as Marvel Studios and Lucasfilm, Britain and Ireland, the rest of the world. Counts for multi-name brands are exact. No logos, by design.

### Kids mode

Silo enforces limits on the server: `max_content_rating`, `max_advisory_age`, allowed libraries. `is_child` alone filters nothing. Its web app has a Kids preset (PG ceiling) and no separate kids Home.

Ethan Aura 0.28 adds a client-side Kids mode on top:

- A Home of its own: bright, rounded type, large posters, rows a child would name.
- One check on every list in the app, through one wrapper around the catalogue: Home, search, a person's films, collections, suggestions, a title opened by its id.
- Three bands: Little ones (U), Kids (to PG), Older kids (to 12). Horror never shows. Thrillers, crime and war show only for older kids. A title with no rating shows only when filed as Family or Kids.
- A short side bar. Settings sit behind a times-table sum.
- On by default for a profile Silo marks as a child.
- Honest limit, stated in the app: this is a filter, not a lock. For a hard limit, set a rating ceiling on the profile in Silo.

## Recommendations, ranked

Value is for a family on Fire TV. Effort is my estimate from the code paths.

| # | Change | Value | Effort | Status |
|---|---|---|---|---|
| 1 | Subtitle delay in 100 ms steps | High | Small | Partly shipped in 0.29. The delay moves in 0.1 s and 1 s steps as a draft and saves once. It still saves to Silo and reopens the stream. An instant local delay needs work inside Media3's subtitle pipeline and a real device |
| 2 | Fill and zoom | High | Small | Shipped in 0.29: Fit, Fill, Stretch. Kept on the Fire TV. Not yet written to `player.video_gravity` |
| 3 | Undo after an automatic skip. On-screen skip buttons follow the profile's intervals. Honour `next_up_prompt_seconds` | High | Small | Shipped in 0.29, with a Settings row for the prompt time |
| 4 | Series-end page, what is on deck, and for shuffle "Pick another" | High | Medium | Shipped in 0.29 |
| 5 | Previous episode on a second press. Speeds to 3x. Codec and Default marks in track lists | Medium | Small | Shipped in 0.29 |
| 6 | Replan for audio and subtitle changes in place of a new session | High | Medium | Open. Needs a real server to verify |
| 7 | Live stats overlay | Medium | Small | Shipped in 0.29 |
| 8 | Version list inside the player. Read `effective_media_file_id` | Medium | Medium | Shipped in 0.29 |
| 9 | Control socket: `subtitle_ready`, server messages | Medium | Medium | Open. Needs a real server to verify |
| 10 | AI subtitle translation | Medium where enabled | Medium | Open. Needs a real server to verify |
| 11 | Send `plan_summary` throughput | Low for the viewer, helps the server choose | Small | Open |
| 12 | Subtitle search in any language | Medium | Small | Shipped in 0.29: 41 languages, 30 releases |

Not recommended: marker editing, marker confidence lines, admin remote control, Watch Together.

Risk to flag: items 6, 9 and 10 depend on server behaviour this assessment read and did not run. They need a test against the real server before release.

## Sources

Silo server, commit c710991, https://github.com/Silo-Server/silo-server

- `web/src/player/components/SubtitleMenu.tsx`, `QualityMenu.tsx`, `PlaybackInfoOverlay.tsx`, `PlayingNextScreen.tsx`, `PlayerControls.tsx`, `SubtitleTranslateModal.tsx`
- `web/src/player/hooks/useSubtitleDelay.ts`, `useIntroSkipPrompt.ts`, `usePlaybackRealtime.ts`
- `web/src/player/realtime-protocol.ts`, `web/src/playback/nextUpPrompt.ts`
- `web/src/pages/TasteSeed.tsx`, `web/src/components/TasteSeedGate.tsx`, `web/src/lib/profile-management.ts`
- `docs/architecture/playback-protocol-v3.md`, `docs/architecture/recommendations.md`
- `internal/apiv2/recommendations.go`, `internal/apiv2/profiles.go`, `internal/catalog/access_filter.go`, `internal/catalog/query_definition.go`, `internal/api/handlers/settings.go`

Ethan Aura, main at c8e0412

- `app/src/main/kotlin/app/ethan/tv/ui/player/PlayerScreen.kt`, `Engine.kt`
- `silo/src/main/kotlin/app/ethan/silo/Playback.kt`, `PlaybackSession.kt`, `SiloClient.kt`, `AccountSettings.kt`
