# Benchmark audit, part one: the desk

24 December 2026. Aurora 0.49.0 plus the changes waiting to ship, against Netflix, Apple TV and Prime Video. This part uses published sources, Mobbin's screens and our own code. Nobody touched a television for it. Part two measures all four on one Fire TV. The plan and the scoring rule stand in [benchmark-audit-plan.md](benchmark-audit-plan.md).

## 1. Result so far

Half of the 100 points score tonight, provisionally.

| Area | Points | Aurora | Netflix | Apple TV | Prime Video | Why |
|---|---|---|---|---|---|---|
| D. Finding | 12 | 7 | 7 | 6 | 4 | Strong browsing, weak search. Prime Video mixes in films to buy. |
| E. Household | 8 | 7 | 7 | 8 | 6 | Ours loses a point for child profiles on phones, section 6. Netflix sends you to a phone or the web for locks and blocks. |
| F. Player on the TV | 8 | 9 | 6 | 6 | 7 | Section 3 |
| H. Accessibility | 7 | 4 | 6 | 6 | 4 | Ours capped until someone walks it by ear. Apple by its own word. |
| I. Design | 6 | 7 | 7 | 8 | 3 | Rivals from Tom's Guide's grades. Ours by my own eye. |
| J. Phones and downloads | 5 | 3 | 7 | 9 | 7 | Section 5 |
| K. Trust | 4 | 7 | 6 | 8 | 4 | No adverts and no tracking. Marked down for crashes nobody sees and plain tokens. |
| Sum | 50 | **32.5** | **33.1** | **35.1** | **24.9** | |

- Aurora and Netflix are level. A gap of under two points here is noise, and I score my own work. Part two brings a second judge.
- Apple TV leads on phones and polish. Prime Video trails on clutter and adverts.
- The television app is strong where people touch it most: the player, resume, browsing.
- The phone apps are the weak half. They score 3 of 10 and lack things all three rivals have.
- The gravest gap is no missing feature. No version of the app keeps a record of a crash, so a fault in someone's home stays unknown.

The other 50 points (playback, speed, reliability, picture and sound) need the television.

## 2. How to read the marks

Y yes. P partly. N no, or none found in the sources read. ? not verified. A question mark is no accusation: you know Netflix skips intros on a television, and no page I read says so. A count is given as a range. The low end treats every ? as missing, the high end as present.

Sources: R read in full, S seen in a search summary, M seen on a Mobbin screen, code read in our repository.

## 3. The player on a television

| Feature | Aurora | Netflix | Apple TV | Prime Video |
|---|---|---|---|---|
| Skip intro | Y | ? | ? | ? |
| Skip recap | Y | Y | ? | Y |
| Next episode plays by itself, with a switch on the TV | Y | P | Y | P |
| Chapters or scenes | Y | ? | ? | P |
| Pictures while you scrub | Y | ? | ? | ? |
| Speed | Y | N | N | N |
| Sleep timer | Y | ? | ? | ? |
| Fit, fill, stretch | Y | ? | ? | ? |
| Subtitle timing | Y | N | N | N |
| Subtitle size, colour, background | Y | P | Y | P |
| Hard of hearing subtitles told apart | Y | Y | P | ? |
| Audio description marked | Y | Y | P | Y |
| Louder voices | P | N | N | Y |
| Still watching? | Y | Y | ? | ? |
| Who is this actor | P | N | ? | Y |
| Quality choice in the app | Y | N | Y | N |
| Episode list in the player | Y | ? | ? | Y |
| Find more subtitles | Y | N | N | N |

Count of 18, a P worth half: Aurora 17, Netflix 5 to 11, Apple TV 4 to 13, Prime Video 6.5 to 12.5.

Rivals: Netflix sets autoplay on a phone or the web, not on the TV (R [1]). Neither Netflix nor Prime Video offers speed or a quality choice on a TV (R [2]). Apple documents scenes, InSight and louder dialogue for its own box, and leaves them out of the list for other makes (R [3]). Prime Video's X-Ray names the actor and the song on screen (R [4]).

What to take from them:
- Apple switches subtitles on for 10 to 30 seconds after you skip back, and while the sound is muted (R [5]). When Netflix lost the first of these on Apple's box in April 2026, reviewers complained (R [6]). We hold every part needed for this.
- Prime Video lists "English Dialogue Boost: Medium" beside the sound tracks ([M](https://mobbin.com/screens/738c2b6d-91ec-45fd-bc2c-d11e3b4e46f2)). Our night mode does related work under a name nobody looks for.

## 4. Finding and the household, on a television

| Feature | Aurora | Netflix | Apple TV | Prime Video |
|---|---|---|---|---|
| Search by name | Y | Y | Y | Y |
| Search by meaning | N | P | N | P |
| Voice search inside the app | P | Y | ? | N |
| Top 10 | Y | Y | ? | ? |
| Thumbs | Y | Y | N | Y |
| Says why it suggests a title | Y | P | ? | ? |
| Remove from Continue Watching | Y | Y | Y | P |
| Hide a title | Y | P | N | Y |
| Watchlist | Y | Y | Y | Y |
| Notice of a new episode | Y | P | ? | P |
| Profiles | Y | Y | Y | Y |
| Lock on a profile | Y | Y | Y | Y |
| Kids mode | Y | Y | Y | Y |
| Watch together from two homes | N | N | N | N |

Count of 14, a P worth half: Aurora 11.5, Netflix 11, Apple TV 6 to 10, Prime Video 8.5 to 10.5.

- Search is our weak spot. A film by name took 27 to 29 presses in December. The search box offers "moods" and the app has no such search.
- Netflix tests an AI finder with a small group in the United States (R [7]). On a Fire TV, Alexa+ jumps to a scene you describe in Prime Video (R [8]). Nobody has won this yet.
- Hub's survey of July 2026: 36% have cancelled a service over a bad app. Of 13 remedies shown to them, the two best liked were Continue Watching and the watchlist pinned in place (R [9]). This week's change, last watched first, answers the first half.
- Netflix blocks titles and sets the profile lock on a phone or the web only (R [10]). We do everything on the TV.

## 5. The phone and tablet apps

| Feature | Aurora | Netflix | Apple TV | Prime Video |
|---|---|---|---|---|
| Picture in picture | N | P | Y | ? |
| Downloads | Y | Y | Y | Y |
| Next episodes download by themselves | N | Y | Y | Y |
| Download quality | Y | ? | Y | Y |
| Rule for streaming on mobile data | P | Y | Y | Y |
| Send to a television | N | P | Y | Y |
| Speed | Y | Y | Y | P |
| Skip intro | Y | Y | ? | ? |
| Episode list in the player | N | Y | ? | ? |
| Pictures while you scrub | N | ? | ? | Y |
| Audio description marked | N | Y | Y | Y |
| Hard of hearing subtitles marked | Y | Y | Y | Y |
| Louder voices | N | N | Y | Y |
| Who is this actor | N | N | Y | Y |
| Thumbs | Y | Y | N | Y |
| Remove from Continue Watching | N | Y | Y | ? |

Count of 16, a P worth half: Aurora 6.5, Netflix 11 to 13, Apple TV 12 to 15, Prime Video 11.5 to 15.5.

Seen on Mobbin:
- Netflix's phone player holds thumbs, a screen lock, brightness, clip, speed, episodes, sound and subtitles, next ([M](https://mobbin.com/screens/f413f7a3-6534-414e-b62e-f25ba79e4f53)). Ours is calmer, with fewer controls. The missing one is Episodes.
- Apple's player opens three tabs under the picture: Info, InSight and Continue Watching ([M](https://mobbin.com/screens/e6bc47d3-1449-41d7-9645-fb6be489b8e0)). You switch shows without leaving the film. I saw it in neither rival.
- Apple's title page lists 4K, Dolby Vision, Dolby Atmos, CC, SDH and AD as badges, then every language ([M](https://mobbin.com/screens/ea879e3f-c6a9-470e-85b3-087359417682)). Netflix shows AD and subtitle marks beside the year ([M](https://mobbin.com/screens/f4389d75-f635-4745-96d8-210f5211aee5)). Ours stops at 4K and Dolby Vision.
- Prime Video puts stream on Wi-Fi only, a notice for mobile data, and automatic downloads on one page ([M](https://mobbin.com/screens/9cc6251a-3a3b-4850-ad70-b3c25ed1f9ad)).
- On search, Netflix opens with games and new titles above the results ([M](https://mobbin.com/screens/986566b1-2a25-4ba0-9099-6fc38da40536)), and Prime Video mixes in films to rent ([M](https://mobbin.com/screens/ba0a9923-6ef5-44fe-bb6f-61e3f9479232)). Ours shows what you own and nothing else. Keep it.

On an iPhone, chapters, sleep timer, subtitle style and still watching are missing too. On Android, chapters exist as a list with no pictures.

## 6. Faults found on the way

Read in our code tonight. None was tried on a device yet.

| # | Fault | Who meets it |
|---|---|---|
| 1 | "Skip credits" does nothing for the end credits of an ordinary film or episode. The rule leaves out the last credits range, and most files have one. | Anyone who switched it on, on every device |
| 2 | The phone apps ignore the child mark on a profile. A limit set at the server holds. A child profile with no limit there sees the full library, while the TV app opens Kids mode by itself. | Families |
| 3 | No crash record on any device. | You |
| 4 | The sign-in tokens lie unencrypted in the app's private storage. Other apps cannot read them and Android backup is off. On an iPhone they belong in the Keychain. | Someone with your unlocked or copied device |
| 5 | The phone's download log writes whole error texts, which may name the server. | Someone who reads the phone's log |
| 6 | The Reduce motion text promises quiet previews. The app has no previews. The search box promises moods. | Anyone who reads it |
| 7 | "High contrast" exists as a stored setting and no screen obeys it. | People with low vision |
| 8 | In the Classic look the red text on raised panels reads 3.7 to 4.4 to 1. The bar is 4.5. In both looks, error text on the lightest panel would read 3.9 to 1. All body text passes, from 5.6 up. | Classic look, and error text |

## 7. Accessibility

The one independent test of rivals on Fire TV is by Neil Squire, a Canadian disability organisation (R [2]). Over four devices, 19% of Netflix's features and 40% of Prime Video's had major problems. Netflix replaces the television's screen reader with its own, which lags and at times goes silent after standby. Both ignore the subtitle style you set on the Fire TV. Apple TV was not tested.

I forecast Aurora behind Netflix here. The bar is lower than I thought. Aurora uses the television's own reader and names its buttons, 223 of 224 at the last count. Nobody has yet walked it by ear. The score of 4 is a cap, and one evening with VoiceView moves it.

## 8. Speed: what is published

| Source | What was timed | Netflix | Apple TV | Prime Video |
|---|---|---|---|---|
| PCWorld, 8 October 2026 (R [11]) | Fire TV home screen to a playing film, Stick 4K, 30 s after start | 15 s | 25 s | not tested |
| Dan Rayburn, 16 October 2025 (R [12]) | "Load time", end point not stated, Stick 4K Max, mean of ten | 14.1 s | not tested | 11.3 s |

Our own nearest figures come from a Fire TV Cube, a faster device: 2.6 s to a usable Home, one press, then 2.3 to 6.5 s to the picture. Together 5 to 9 s. A Cube flatters us, and those figures come from two different versions. Still, my forecast of "behind all three" on playback looks too dark. Part two settles it with one device and one camera.

Published 4K bitrates: Netflix 16 Mbps, Prime Video 19, Apple TV 26 (one tester, undated, R [13]). A 4K film file on a home server often carries more. This is where Aurora has room to win on picture, and where slow servers cost it time.

## 9. Design

Tom's Guide graded the interfaces in August and September 2026, without naming the device: Apple TV B, "clean, polished". Netflix B-, easy, yet harder to find things since the redesign. Prime Video D-, "still awful", for mixing rentals with what you pay for (R [14]).

Beside them, from our own screens:
- Ahead: one look on every device, four scores from critics and viewers, "ends 17:25" on the title page, no adverts, no shop.
- Behind: the phone's title page carries about nine lines before Play. Apple's shows two. The phone's Home fills the whole first screen with one title, and Continue Watching starts under the fold.
- Behind: messages at the foot of the phone's screen cover the row under them.

## 10. The gap list

Points are what I expect a fix to add to the 100. Effort is small (hours), medium (a day of checks) or large (days).

| # | Gap | Points | Effort | Why now |
|---|---|---|---|---|
| 1 | Child profiles on phones open Kids mode, as on the TV | 0.8 | Medium | Safety. All three rivals do it. |
| 2 | Keep a crash record, shown in Settings, sent only by your own press | 1.0 | Small | Every other fault gets easier to find |
| 3 | Skip credits works for end credits | 0.3 | Small | A promise in Settings, broken |
| 4 | AD and SDH badges on the title page, AD named on phones | 0.6 | Small | All three do it |
| 5 | Remove from Continue Watching on phones | 0.3 | Small | The TV has it |
| 6 | Subtitles for a moment after a skip back, and while muted | 0.5 | Small | Loved on Apple's box, absent on Fire TV elsewhere |
| 7 | Episode list and scrub pictures in the phone player | 0.5 | Medium | The parts exist on the TV |
| 8 | Picture in picture on Android and iPhone | 0.4 | Medium | Expected on every phone |
| 9 | Search by meaning: "funny, under two hours, from the nineties" | 1.0 | Medium | Filters exist. A sentence maps to them with no AI service. I found no rival with it on every Fire TV. |
| 10 | A walk with VoiceView, then its fixes | 1.5 | Medium | Highest score per evening |
| 11 | Tokens in the Keystore and Keychain, log texts trimmed | 0.4 | Medium | Good practice |
| 12 | Stream on Wi-Fi only, and a notice on mobile data | 0.2 | Small | All three do it |
| 13 | High contrast, and the Classic red | 0.4 | Small | The setting exists |
| 14 | Louder voices under its own name, beside the sound tracks | 0.2 | Small | Prime Video's idea |
| 15 | Send to a television from the phone | 0.3 | Large | Netflix cut its own in November 2025. Your Fire TV has the app already. Leave it last. |
| 16 | Next episodes download by themselves | 0.3 | Medium | You wanted two weeks of use first. Stands. |

First version to build from this: 1 to 6. One serious gap, one blind spot, four small promises. Second: 7 to 10.

## 11. What stays open for the television

- Areas A, B, C and G for all four apps.
- Every ? in sections 3 and 4. A 20 minute walk through the three rivals settles most.
- VoiceView on all four.
- Search by name, counted in presses on all four.

The brief for the session: [benchmark-audit-tv-brief.md](benchmark-audit-tv-brief.md).

## 12. Limits

- I judged our app and I wrote it. The plan asks for a second judge, and nobody has done this yet.
- Mobbin holds phone and web screens, no television screens, and some are over a year old.
- Scores for rivals rest on help pages, one accessibility test and one magazine. Where a page was silent I wrote ?. The rivals' area scores are my reading of incomplete tables, so take them as plus or minus one.
- Two of the review studies come from firms which sell review tools. I left their figures out.

## Sources

1. Netflix, autoplay. https://help.netflix.com/en/node/121518
2. Neil Squire, Streaming Media Device Accessibility Audit, revised June 2026. https://neilsquire.ca/wp-content/uploads/2026/07/Streaming-Media-Device-Accessibility-Audit-rev-06262026.docx
3. Apple, playback on other devices and on Apple's box. https://support.apple.com/guide/tvapp/atvb5e386e66/web and https://support.apple.com/guide/tv/atvb7944597f/tvos
4. Amazon, X-Ray. https://www.aboutamazon.com/news/entertainment/what-is-x-ray-on-prime-video
5. Apple, subtitles on skip back and on mute. https://support.apple.com/guide/tvapp/atvb4a139b9c/web and https://support.apple.com/guide/tvapp/atvb0e31b417/web
6. TechRadar, 2 April 2026, and Tom's Guide, 14 June 2026, on Netflix's new player on Apple's box. https://www.techradar.com/streaming/netflix/time-to-unsubscribe-netflix-made-a-big-change-to-its-apple-tv-app-removing-a-ton-of-useful-functions and https://www.tomsguide.com/tvs/your-streaming-stick-isnt-broken-these-apps-are-just-slowing-it-down-to-a-crawl
7. Variety, 2026. https://variety.com/2026/tv/news/netflix-launches-ai-discover-content-recommendations-1236937769
8. Amazon, Alexa+ on Fire TV. https://www.aboutamazon.com/news/devices/fire-tv-alexa-plus-jump-to-the-scene
9. Hub Entertainment Research with CTAM, 6 July 2026, in TheWrap. 3,000 people in the United States. https://www.thewrap.com/industry-news/business/frustrating-app-experience-subscription-canceled-hub-ctam-survey/
10. Netflix, profile lock and blocked titles. https://help.netflix.com/en/node/114277 and https://help.netflix.com/en/node/114276
11. PCWorld, 8 October 2026. https://www.pcworld.com/article/3255305/is-the-new-fire-tv-stick-4k-really-faster-it-depends.html
12. Dan Rayburn, 16 October 2025. https://www.streamingmediablog.com/2025/10/vega-firetv.html
13. 4kfilmdb.com, measured bitrates, undated. https://4kfilmdb.com/streaming-reference/
14. Tom's Guide report cards: Prime Video 30 August, Apple TV 2 September, Netflix 3 September 2026. https://www.tomsguide.com/entertainment/prime-video/prime-video-report-card-2026-the-price-is-right-but-what-about-the-shows-and-movies , https://www.tomsguide.com/entertainment/apple-tv/apple-tv-report-card-2026-do-prestige-tv-shows-make-up-for-a-tiny-library , https://www.tomsguide.com/entertainment/netflix/netflix-report-card-2026-is-the-worlds-biggest-streaming-service-still-worth-it
