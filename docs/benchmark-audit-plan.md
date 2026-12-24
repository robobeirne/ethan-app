# Benchmark audit: the plan

24 December 2026. This is the plan, not the audit. No score in here is new.

The question: how does Aurora hold up against Netflix, Apple TV and Prime Video, on the measures those services are run by, with numbers and scores?

## 1. The plan in short

- 58 checks in 11 areas, 100 points. Each check has a published bar or a rival's own figure to beat.
- All four apps are measured on the same Fire TV, on the same network, on the same day, with the same tasks. Rivals get scored too. A bar nobody meets is worth knowing.
- Five stages. The first two need nothing from you. The next two need a Fire TV, a computer beside it and a phone camera. One needs three to five people for 20 minutes each.
- You get three scorecards (television, Android phone and tablet, iPhone and iPad), a gap list ranked by points per effort, and the raw figures. The three are never averaged into one number.

What will decide the result, judging by the figures on record: time from OK to picture, frames on time, search by name, and accessibility. See section 7.

## 2. What stands on record

The last full assessment ([assessment-0.34.md](assessment-0.34.md)) ran from 12 to 17 December, on versions 0.34 to 0.46. It scored 7.6 of 10 over 20 criteria. It has four holes this audit fills.

| Hole | Why it matters |
|---|---|
| No rival was measured. Their press counts are marked "estimated". | "Against Netflix" was an opinion. |
| Scores came from one judge, who also wrote the app's code. | Bias. |
| The phone, tablet, iPhone and iPad apps did not exist. | Half the product is unscored. |
| Downloads, the player redesign and the Fire TV updater came later. | Unscored too. |

Last figures measured on a Fire TV:

| Measure | Last read | Version | Bar | State |
|---|---|---|---|---|
| Launch to first picture | 0.85 s, median of five | 0.37.4 | under 2.0 s (Fire OS), 1.5 s (Vega) | Meets |
| OK to film picture | 2.3 to 6.5 s, nine starts | 0.45.0 | under 2.5 s | Mostly misses |
| Same, on a loaded sample | 6.4 s median | 0.40.0 | under 2.5 s | Misses |
| Same, side by side | 12 to 26 s, against 8 to 12 s in Silo's own app | 0.44.0 | under 2.5 s | Misses |
| Frames on time, two walks | 74% and 86%, 89% and 90% before | 0.40.0, 0.39.0 | over 99% | Misses |
| Page turns on time | 30%, 71% before | 0.40.0, 0.39.0 | over 99% | Misses |
| Key press to screen | 22 to 25 ms | 0.37.4 | under 100 ms | Meets |
| Memory in use | 124 to 262 MB | 0.37.4 | under 300 MB at 1080p, 400 MB at 4K | Meets |
| Share of time spent buffering | 0.5%, one 30 minute run | 0.37.4 | under 1% | Meets |
| Search a film by name | 27 to 29 presses | 0.37.4 | none published | To compare |
| Walk with the screen reader on a television | never done | | | Unknown |

These are old. The audit reads each again on the current version.

## 3. What is compared, and what is not

| | |
|---|---|
| Our side | Aurora at one fixed version, noted with its build number. Nothing ships during the audit. |
| Rivals | Netflix, Apple TV and Prime Video, installed on the same Fire TV. Versions noted. |
| Control | Silo's own Android TV app, same server, same film. It separates what the app costs from what the server costs. |
| Out | Catalogue size, exclusives, sport, price, billing, advertising sales. Aurora has no catalogue. Those rows stay blank and never count against or for it. |

Two unfair spots, stated in the report beside each score they touch:

- Rivals stream from machines near you, built for this. Aurora streams from one hosted server. For playback the report prints two figures: what you live with, and the app's own share of it (OK to picture, less the server's answer time in the app's log).
- Netflix and Prime Video protect their picture. The computer cannot capture it. A phone camera films all four apps from the same spot, so all four are timed the same way.

## 4. How a check is scored

Each check runs from 0 to 10. The rule is fixed before the first measurement. The same rule scores the rivals.

| Score | Meaning |
|---|---|
| 10 | Meets the bar and beats all three rivals by over 10% |
| 9 | Meets the bar, within 10% of the best rival |
| 7 | Meets the bar, behind the best rival |
| 5 | Misses the bar by up to 10% |
| 3 | Misses by 10 to 50% |
| 1 | Misses by more |
| 0 | Fails, or the feature is absent |

Where no bar is published, the best of the four apps is the bar, and the report says so. A judged check (design, wording) uses written anchors for 3, 5, 7 and 9, and two judges.

Four caps keep the score honest:

1. No device, no more than 6. A check proven only by tests or an emulator stops there.
2. One wrong film, wrong sound track, lost place or crash holds its whole area at 5 or under.
3. The slow stick decides speed. If only a Cube is measured, area B stops at 7. Amazon tests on a 2018 Stick 4K and a 2020 Stick.
4. Under 20 runs, the report prints the range and never calls the result better or worse on a gap under 10%.

Every score carries a mark for its evidence: A measured on a device, B on an emulator or one device only, C from a published source, D judged.

## 5. The checks

Points in brackets. Playback weighs most: Krishnan and Sitaraman's study of Akamai viewers found people start to leave after 2 seconds, 5.8% more for each further second, and watch 5% less of a film when buffering reaches 1% of its length [1].

### A. Playback you can rely on (20)

| # | Check | Bar | How |
|---|---|---|---|
| A1 | OK to picture, middle and slowest tenth, 20 starts | under 2.5 s [2] | Camera at 240 frames a second, all four apps |
| A2 | Resume to picture, right place | under 2.5 s, within 10 s of the place | Same |
| A3 | Share of time buffering, 30 minutes untouched | under 1%, 3% is serious [3] | Player log, camera for rivals |
| A4 | Interruptions per hour | best of the four | Same run |
| A5 | Starts which fail | 0 of 40 | Count. 0 of 40 still allows a true rate up to 7%. The report says so. |
| A6 | Jump of 10 minutes to picture | best of the four | Camera, 10 jumps |
| A7 | Network off for 10 s, then 60 s | picture returns with no press | Router or fake server |
| A8 | End of one episode to picture of the next | best of the four | Camera, 5 times |

### B. Speed and smoothness (12)

| # | Check | Bar | How |
|---|---|---|---|
| B1 | Cold launch to first frame | under 2.0 s on Fire OS [4], 1.5 s on Vega [2] | 50 launches by script, as Amazon asks |
| B2 | Warm launch to first frame | under 1.0 s [4] | Same |
| B3 | Launch to a Home you can use | under 10 s [4], 8 s on Vega [2] | 10 launches, camera |
| B4 | Key press to change on screen | under 100 ms [2] | Camera, 30 presses |
| B5 | Frames on time while scrolling and opening pages | over 99% [2] | Frame statistics, fixed walk. Camera for apps which hide them. |
| B6 | Memory in use, and 60 s after leaving | 300 MB at 1080p, 400 MB at 4K, 100 MB behind [4] | System figures after 10 minutes of film |
| B7 | Writes to storage | under 50 MB an hour in use, 2 MB behind [4] | System figures |

### C. Reliability (10)

| # | Check | Bar | How |
|---|---|---|---|
| C1 | Crashes and hangs | Google flags 1.09% and 0.47% of daily users [5]. Here: 0 in 8 hours. | Scripted run on emulators overnight, crash records on the Fire TV |
| C2 | Wrong film, version, sound track or subtitle | 0 of 40 | Log against the pick |
| C3 | Faults a server throws: slow, silent, full, signed out, unreadable | each ends in a clear message and a way on | Every scenario of the fake server, plus new ones |
| C4 | Memory after 8 hours | no steady climb | Same overnight run |
| C5 | Update installs with no help | 5 of 5 | Real Fire TV, two versions running |
| C6 | Would we know of a fault in someone's home? | a crash leaves a record the owner reads | Code read. Known gap: the app keeps none today. |

### D. Finding something to watch (12)

| # | Check | Bar | How |
|---|---|---|---|
| D1 | Presses for the 14 shared tasks in section 6 | best of the four | Counted on all four |
| D2 | Time to a film people are happy with | best of the four | 3 to 5 people, one try per app |
| D3 | Search by name, 30 titles, 10 of them misspelt | title shown within 4 letters, best of the four | Script here, by hand on rivals for 10 |
| D4 | Search by meaning: "something funny and short" | Netflix announced this in May 2025 [6] | 10 phrases |
| D5 | Are the suggestions good? | best of the four | Same people mark the first 20: would watch, would not, seen it |
| D6 | Same title twice in the first ten rows | best of the four | Count |
| D7 | Does the title page answer: what, how long, how good, where was I | all seven facts with no scroll | Checklist |

### E. The household (8)

| # | Check | Bar | How |
|---|---|---|---|
| E1 | Continue Watching: newest first, right episode, first on Home | 20 of 20 right | Against the watch history |
| E2 | Switch person | best of the four | Presses and seconds |
| E3 | A child cannot get out, nor see what is not for them | 0 of 20 tries | Written list of tries |
| E4 | Stop on one device, go on at another | within 10 s of the place, best of the four in delay | Fire TV and phone |
| E5 | Clear a title, hide a title, undo | all three, best of the four in presses | Counted |

### F. Player controls (8)

| # | Check | Bar | How |
|---|---|---|---|
| F1 | Presses to subtitles, sound track, a given minute, a given chapter | best of the four | Counted |
| F2 | Scrubbing: pictures, stops where you let go | within 5 s | 10 tries |
| F3 | Feature table: skip intro, recap, credits, next, chapters, speed, sleep, size, delay | every feature two of three rivals have | Table |
| F4 | How much film the controls hide, and for how long | best of the four | Measured on frames |
| F5 | Google's TV rules for the player: OK pauses, left and right seek, play key, Back [7] | all pass | Fixed list |

### G. Picture and sound (8)

| # | Check | Bar | How |
|---|---|---|---|
| G1 | Dolby Vision, HDR10, Atmos and 5.1 arrive as what they are | 12 of 12 test titles | Television's info panel and the system's audio report |
| G2 | Seconds until full sharpness | best of the four | Player log, camera for rivals |
| G3 | Screen matches the film's frame rate [7] | every 24 and 25 frame title | Television's info panel |
| G4 | Lip sync | sound no more than 45 ms early or 125 ms late [8] | Clip with flash and beep, camera |
| G5 | Subtitles: legible at three metres, right time, own style | all, over dark and bright scenes | Household and camera |

### H. Accessibility (7)

| # | Check | Bar | How |
|---|---|---|---|
| H1 | Find and play a title by ear, screen reader on | done with eyes shut, on each platform | VoiceView, TalkBack, VoiceOver |
| H2 | Contrast of text and of focus | 4.5 to 1, 3 to 1 for large text [9] | Measured by script over every test screen, worst case artwork |
| H3 | Largest system text and least motion | nothing cut, no movement | Script and device |
| H4 | Audio description and hard of hearing subtitles: marked and easy to pick | marked on the title page, as Netflix does [10] | Titles which carry them |
| H5 | Touch size and labels on phones | 48 dp on Android, 44 pt on iPhone | Automatic checks and by hand |

### I. Design (6)

| # | Check | Bar | How |
|---|---|---|---|
| I1 | The 14 design criteria of the last assessment, all four apps | written anchors | Two judges apart, logos covered |
| I2 | One system: type sizes, spacing, colours, button shapes on all platforms | no stray value | Script over the code and screens |
| I3 | Wording: errors and empty pages say what happened and what to do | all of them | Every text read once |

### J. Phones, tablets and downloads (5)

| # | Check | Bar | How |
|---|---|---|---|
| J1 | Download, then play with no connection, screen locked, app closed | 10 of 10 | Android phone and iPhone |
| J2 | What phones expect: picture in picture, lock screen controls, turn the phone, headphones out pauses, cast | every one two of three rivals have | Table |
| J3 | Mobile data and battery for one hour of film | best of the four | System figures |

### K. Trust (4)

| # | Check | Bar | How |
|---|---|---|---|
| K1 | Security against the OWASP mobile standard, 8 groups [11] | no high finding | Code read, second reviewer |
| K2 | What leaves the device, to whom | the server and named picture sources, nothing else | Network record |
| K3 | From link to first film for a new person | under 10 minutes, no phone call for help | One person who never saw the app |
| K4 | Adverts, nags and unasked sound in ten minutes | 0, best of the four | Count |

## 6. The 14 shared tasks

Each one works in all four apps, so the count is fair. Start from the app's Home each time. Count presses and seconds.

1. Open the app and go on with last night's episode.
2. Find a named film.
3. Find a comedy under two hours.
4. Find a film for a six year old.
5. Read how long a film is and what others thought of it.
6. Save a film for later, then find the saved list.
7. Turn subtitles on in the middle of a film.
8. Make the subtitles larger.
9. Change the spoken language.
10. Go to minute 45.
11. Skip the opening titles.
12. Go to the next episode before this one ends.
13. Remove a title from the row of started titles.
14. Change to another person's profile.

Where a rival lacks one of these, the cell says so and counts as 0 for that rival.

## 7. What I expect, so you hold me to it

Written down before measuring. A forecast is no evidence.

| Area | Forecast | Why |
|---|---|---|
| A. Playback | Behind all three | 2.3 to 6.5 s to picture at best. Part is the server. |
| B. Speed | Launch and keys level. Smoothness behind. | Frames at 74 to 90% on record. |
| C. Reliability | Unknown | No crash record exists. The updater failed on a real Fire TV this week. |
| D. Finding | Browsing ahead, search behind | Studios, networks and directors are lists of their own. No search by meaning. |
| E. Household | Level or ahead | One press to resume. |
| F. Player | Ahead on features | Skips, chapters, sleep timer, speed, delay. |
| G. Picture and sound | Level | Holds on two Cubes. Never timed for sharpness or lip sync. |
| H. Accessibility | Behind Netflix | Never walked by ear on a television. |
| I. Design | Level | Prime Video shared last place for interface in Tom's Guide's report card of September 2026. Apple TV led with a B [12]. |
| J. Phones | Behind | New. The iPhone app has not reached one tester through TestFlight. |
| K. Trust | Ahead | No adverts, no tracking. |

One figure from outside for scale. In the American Customer Satisfaction Index of August 2026, Prime Video stands at 79 of 100, Netflix at 78, the Apple TV+ service at 75 and the Apple TV app at 72. Ease of using menus is among the industry's best marks, at 84 [13]. One household cannot produce a comparable figure. The household gets two plain questions after each app instead: did it do what you needed, was it easy.

## 8. The five stages

| Stage | What happens | Who | Ends when |
|---|---|---|---|
| 1. Prepare | Fix the version. Write the scripts: launches, frames, memory, overnight run, contrast, search list. Check each bar at its source again. Freeze this scoring rule. | Me | Every script runs on an emulator and gives the same answer twice |
| 2. Measure what needs no television | C1, C3, C4, C6, D3 (our side), F3, F5, H2, H3, H5, I2, I3, J2, K1. Rivals' features from their own help pages. | Me | Every one of these cells is filled or has a stated reason |
| 3. Fire TV, our app | Areas A, B, E, F, G. Cube first, slowest stick second. Silo's own app on the same films. | A Claude session on your computer, a phone on a stand | 20 starts, 50 launches, 30 minutes untouched, on each device |
| 4. Fire TV, rivals, and the household | Same films' length and kind, same walk, 14 tasks. Then the people: D2, D5, G5, H1, K3. | Same, plus three to five people | Every rival cell filled |
| 5. Score and write | Scores by rule. A second reviewer scores from the raw figures alone and never sees mine. Any gap over 1 point gets settled in writing. | Me and a second agent | Report, scorecards, gap list |

Time. Stages 1 and 2 are my work and the test machines', with no wait on you. For stage 3, the first Cube run took three and a half hours for one app, most of it unattended. Stage 4 is shorter per rival: 20 starts, 14 tasks and one 30 minute run. Plan one day at the television for stages 3 and 4, and 20 minutes for each person.

Two limits in the plan's design:
- The server allows a set number of streams at once per person. One Fire TV plays at a time, so the audit never trips the limit and blames the app for it.
- Netflix may draw its own screen in a way which hides frame statistics. Stage 1 finds out. If so, the camera counts its frames.

## 9. What you get at the end

1. The report, with every figure, its source and its evidence mark.
2. Three scorecards. The television one shows all four apps side by side.
3. A gap list: points lost, cause, fix, effort, and points per effort. The top ten become the next two versions.
4. The scripts, kept in the repository, so each later version is measured the same way. Speed, memory, contrast and crash checks become gates: a version which reads worse than the last does not ship unseen.
5. Raw logs and films stay private, since they show your titles.

## 10. What I need from you

Answered on 24 December: all three services are subscribed to. A Claude Code session at the Fire TV follows. The people test is open, and D2, D5 and K3 stay blank without it. The desk part is done: [benchmark-audit-desk.md](benchmark-audit-desk.md). The brief for the television: [benchmark-audit-tv-brief.md](benchmark-audit-tv-brief.md).

| Need | For | If you lack it |
|---|---|---|
| Which of Netflix, Apple TV and Prime Video you subscribe to | Stage 4 | That rival is scored on published material only, marked C, and never on speed or playback |
| The next version installed on both Fire TVs | Stage 3 | The audit measures 0.49.0 and misses this week's fixes |
| A computer on the same network as the Fire TV, with Claude Code | Stages 3 and 4 | No frame, memory or launch figures. Camera only. |
| A phone which films at 240 frames a second, on a stand | Stages 3 and 4 | 60 frames a second works for starts, not for key presses |
| The slowest Fire TV stick in the family | Area B | Area B stops at 7 |
| Three to five people, 20 minutes each | Stage 4 | D2, D5 and K3 stay blank |

## Sources

1. Krishnan and Sitaraman, Video Stream Quality Impacts Viewer Behavior. https://groups.cs.umass.edu/ramesh/wp-content/uploads/sites/3/2019/12/Video-stream-quality-impacts-viewer-behavior-inferring-causality-using-quasi-experimental-designs.pdf (data of 2012, search summary)
2. Amazon, Vega app KPIs. https://developer.amazon.com/docs/vega/0.24/measure-app-kpis.html (read 24 December 2026). Written for Vega. The only Amazon figures for keys, frames and first film picture.
3. Mux, live streaming analytics. https://www.mux.com/articles/live-streaming-analytics-the-metrics-that-actually-matter (read for the last assessment)
4. Amazon, KPIs for Fire TV apps on Fire OS, 23 July 2026. https://developer.amazon.com/docs/app-testing/measure-kpis-fire-tv-apps.html (read 24 December 2026)
5. Google, Android vitals. https://developer.android.com/google/play/vitals (search summary)
6. Netflix, new TV experience, May 2025. https://about.netflix.com/en/news/unveiling-our-innovative-new-tv-experience (search summary)
7. Google, TV app quality. https://developer.android.com/docs/quality-guidelines/tv-app-quality (read 24 December 2026)
8. ITU-R BT.1359-1. https://www.itu.int/dms_pubrec/itu-r/rec/bt/R-REC-BT.1359-1-199811-I!!PDF-E.pdf (search summary)
9. W3C, WCAG 2.2, criterion 1.4.3. https://www.w3.org/TR/WCAG22/#contrast-minimum
10. Netflix, accessibility release notes. https://help.netflix.com/en/node/119359 (search summary)
11. OWASP MASVS. https://github.com/OWASP/masvs (search summary)
12. Tom's Guide, Streaming Service Report Card 2026. https://www.tomsguide.com/entertainment/streaming/streaming-service-report-card-2026-we-graded-netflix-prime-video-apple-tv-hbo-max-and-more-heres-the-winner (search summary, the page itself did not open)
13. ACSI Entertainment Study 2026, American Customer Satisfaction Index LLC. https://theacsi.com/wp-content/uploads/2026/08/26aug-Entertainment-Study-1.pdf (read 24 December 2026)

Two published tests give a few start times for rivals on Fire TV sticks. They stand in the desk part, section 8. No source found gives buffering for the three, and none times all four apps the same way. This is why stage 4 measures them.
