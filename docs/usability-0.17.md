# Ethan Aura 0.17.0: report on the overnight pass

Date: 9 December 2026. Scope: a second full read of Silo's server docs, the gaps it found, and the four releases built from it overnight (0.14 to 0.17). Method: the rubric from the [0.8 report](usability-0.8.md), Robolectric screenshot tests driven by key presses, unit tests against a mock Silo server, and a read of each Silo contract the new code follows. The research behind the rubric is in the 0.8 report, section 3.

## 1. Verdict

0.9.0 scored 8.4. 0.17.0 scores 8.6, and 0.19.0 holds at 8.6 (section 8).

The big change tonight is in playback, where the family feels Silo most. Before 0.15 a file the Fire TV could not decode ended in an error, a stream that kept buffering stayed at full size, and an admin who stopped a stream saw it start again. Each now follows Silo's own contract: failed plans ask Silo for another route, buffering lowers Auto and teaches Silo the link, and an ended session closes the player.

The score stops below 9 for the reason it did at 0.9: none of this ran on a Fire TV. The buffering controller in particular reads timings off ExoPlayer that Robolectric cannot produce. Its rules are unit-tested against Silo's thresholds, but the first real 4K remux over slow Wi-Fi is the test that counts.

## 2. Rubric and scores

| Area | Weight | 0.9.0 | 0.17.0 | What moved it |
|---|---|---|---|---|
| Focus integrity | 15% | 8.5 | 8.5 | New panels (report, who can watch, quality) open with focus on their first row. No device check. |
| Back behaviour | 5% (was 10%) | 8.5 | 8.5 | Unchanged. |
| Large-library browsing | 15% | 9.0 | 9.0 | Row gallery, collection rows and Silo's For You rows add ways in. The A–Z rail and filters were already strong. |
| Search | 5% | 8.0 | 8.5 | Box sets and people from Silo. Titles not on the server can go on My List. |
| Details and episodes | 10% | 8.5 | 9.0 | Versions, collections that hold the title, report a problem, who can watch. |
| Player controls | 15% | 9.0 | 9.0 | Quality menu, subtitle timing, per-series track memory. |
| Playback resilience | 10% (new) | n/a | 8.0 | Failure recovery, buffering lowering, ended sessions, speed test feeding Auto. Capped until a device run. |
| Honest settings and sorts | 5% | 8.5 | 9.0 | Alerts, buffering mode, age advice and skip modes live on Silo, so they follow the profile to every screen. |
| 10-foot legibility | 5% | 8.0 | 8.0 | Unchanged. |
| Speed on a 1 GB stick | 5% (was 10%) | 7.5 | 7.5 | Not measured. |
| Profiles and family | 5% | 8.0 | 9.0 | Who can watch, hidden titles, a taste picker for new profiles, requests that reach Silo. |
| Accessibility | 5% | 7.0 | 7.0 | New buttons carry spoken labels. No VoiceView pass. |
| Weighted total | 100% | 8.4 | 8.6 | |

Playback resilience is new because tonight's work made it something the app does, where before only the server did it. Its weight comes from Back and speed: Back has held at 8.5 since 0.9, and no release since 0.9 changed speed.

## 3. What shipped overnight

Merged: PR #12 (0.13), #13 (0.14), #14 (0.15). Open: #15 (0.16), and 0.17 behind it.

### 0.14.0

- Connection speed test on the path media takes (`GET /playback/bandwidth-probe`, Silo's `playback-api.md`). Auto sends the reading with each start as `bandwidth_estimate_kbps`.
- Home row gallery from Silo's row recipes (`/profile/sections`).
- My List keeps titles the server lacks (`/watchlist/titles`).

### 0.15.0

- Requests carry a title. Silo answered 422 without one, so requests from the TV had never reached it.
- `410 playback_session_ended` closes the player with a note. Before, it restarted a stream Silo had ended on purpose.
- Failure recovery (`POST /playback/{sid}/replan`, `operation: failure_recovery`). A decoder, container, audio or HTTP failure asks Silo for another route from the same second. Silo's loop guard gets every tried plan key, and the count stops at 8.
- Route events `plan_failed` and `first_frame`, so the server owner sees start times and failures per device.
- Audio and subtitle picks saved per series (`/audio-prefs`, `/subtitle-prefs`).
- Report a problem (`/issues`): two presses, no typing. From the player it carries the version, the moment and the session. When the server shares reports with an outside tracker, the panel says so, as `issues-api.md` asks.
- Alerts (`/notifications/preferences`).

### 0.16.0

Silo's buffering-quality design (`docs/design/2026-10-17-buffering-quality.md`) opens with an Android TV that buffered through a 63 Mbps 4K remux on Auto, because the client never lowered. 0.16 implements the client half for the Fire TV:

- A stall detector with the contract's constants: 1 s minimum stall, two in 120 s or one of 6 s, 10 s grace, renderer waits judged on Media3's 5 s resume amount, outages after 4 s of silence (15 s on HLS).
- A lowering asks for 70% of the delivered bitrate in exact integer arithmetic, as the contract requires. When the link measurably ran below the bitrate, the request carries that evidence and Silo remembers the limit for this device and network for 24 hours.
- Restore quality for 15 seconds, ask-first and never modes from Silo's `playback.buffering_quality_mode`, and a quality menu with every rung Silo offers.

### 0.17.0

- My List, Hidden: titles marked Not interested, with the way back (`/not-interested`).
- Who can watch: the household's primary profile allows a title above a child's limit (`/profiles/{id}/allowed-titles`).

## 4. Coverage of Silo's client-facing API

From the 41 documents in `silo-server/docs`. "Partly" means the app uses the feature's core and leaves named parts out.

| Silo area | Status | Left out |
|---|---|---|
| Catalog, browse, letters, search | Yes | |
| Home sections, row recipes, per-profile overrides | Yes | |
| Playback v3: start, progress, stop | Yes | |
| Playback v3: failure recovery, route events | Yes | `plan_summary` telemetry |
| Playback v3: buffering quality, quality menu | Partly | Lowering a quality the viewer picked; lowering on a missed start deadline |
| Playback v3: seek reanchor, track change replans | No | The app opens a new session instead. Slower by a second or two, same result. |
| Bandwidth probe and results | Yes | |
| Markers, chapters, trickplay | Yes | |
| Subtitles: styles, search online, sync | Yes | AI translation and transcription, which deliver into a playing session |
| Progress, history, watched | Yes | |
| Collections, MDBList import | Yes | Allowing a whole collection for a child |
| Requests | Yes (0.19) | Comments on a request |
| Notifications inbox, preferences, series mute | Yes | Push, which needs Amazon's push service |
| Issues | Yes (0.18) | Writing comments, which needs typing. Silo's web page has them. |
| Not interested, title allowances | Yes | |
| Realtime events | Yes | Playback control socket and paused timeout notice |
| Direct connections, local route | No | Needs TLS pinning to a LAN address; see section 6 |
| Watch Together | No | |
| Downloads, ebooks | No | A TV has no use for them |
| Admin APIs | No | By design: the web app covers them |

## 5. Tests

- 0.15: 179 tests, 0 failures. 0.16: 192 tests, 0 failures. Lint 0 errors on both.
- New tonight: `StallWatchTest` (10 cases), Silo client tests for failure recovery, route events, series prefs, alerts, reports, lowering with and without evidence, restore, menu picks, hidden titles and allowances. Screenshots 67 to 74.
- CI ran green on #12, #13 and #14 before each merge.

## 6. Roadmap

1. Device pass, as in the 0.9 report, plus three playback checks:
   - Play a 4K remux on Auto with the Fire TV on 2.4 GHz Wi-Fi far from the router. Expect "Quality lowered to stop buffering" within a minute of stalls, and a smaller stream after it.
   - Play a file with an audio codec the stick lacks. Expect a note that the stream changed, not an error.
   - Pause for over Silo's paused timeout. Expect a note and a return to the title page.
2. Local route. When the server sits on the same network as a TV, Silo offers its LAN address with a pinned TLS key (`network-access-api.md`, `server-discovery.md`). Moving the app's requests there needs certificate pinning and a base URL that can change under live sessions. It is the largest speed gain left for a TV at home, and the riskiest change to make without a device.
3. Seek reanchor and track change replans, so a seek far into a transcode or an audio switch keeps the session.
4. Lowering a picked quality after asking, and `plan_summary` telemetry, to finish the buffering contract.
5. AI subtitles: start a translation from the player and pick up the result when it lands (`/subtitles/ai/translate`, job polling, quota).
6. Watch Together: rooms, a shared picker and synced playback over a socket. The largest feature left, and one that needs two devices to test.

## 7. Limits of this report

- No step ran on a Fire TV. Robolectric follows Compose focus rules but not every hardware quirk ([android/tv-samples #220](https://github.com/android/tv-samples/issues/220)).
- The buffering controller's inputs (buffered duration, waiting state, transfer timing) come from Media3 APIs whose behaviour on Fire OS was read from documentation, not observed.
- Silo-side behaviour was read from Silo's docs and source. I did not run the server.
- The scores are mine. Overrule them with what you see on the TV.

## 8. After 0.17: 0.18 and 0.19

Built later the same night, each with a full local suite and CI before merge.

0.18.0
- Your reports. Settings lists each problem the profile reported, its status and the owner's newest reply. One press says it's fixed, reopens it, goes to the title or withdraws it. Issue notifications open the list.
- Season picks. A series request lists its seasons with the missing ones chosen. Leaving one out sends only the rest.
- Tell me when it's here. A profile can follow a request someone else made.
- A bug fix that matters more than the features. Silo's request search answers each result with its request state under `request`. The app read that field as a full request, which needs an id, so on a live server the whole search failed to decode. Every release before 0.18 had it. The demo library hid it, because its search builds results in code. A test now feeds the live shape.

0.19.0
- Not on your server yet. Search with nothing typed ends with Silo's request discovery rows: trending, popular, upcoming and any rows the owner added, minus titles the server has.
- Get missing seasons. A series page offers this when Silo can fetch seasons the server lacks.

Score effect: Search moves from 8.5 to 9.0, a 5% row, so the weighted total goes from 8.55 to 8.58. It still rounds to 8.6. The request search fix matters more than the score shows: before it, requesting from Search did not work on a real server. The device pass in section 6 stays the first job.
