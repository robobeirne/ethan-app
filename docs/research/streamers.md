# 10-foot streaming UI benchmark research (for "Ethan", a Fire TV client for a personal media server)

Research date: 2026-12-08. Method: web search and fetch of official design docs, company newsrooms and help centres, tech press, one primary survey deck (CTAM/Hub, 2026), plus platform source code (androidx tv-material) for exact default values.

Conventions:
- **[V]** = verified against the cited page during this session.
- **[S]** = taken from a secondary summary or press report. Plausible, but I did not read the primary source.
- **[UNVERIFIED]** = could not confirm. Treat as a lead, not a fact.
- Unit notes: Android TV and Fire OS lay out at 960x540 dp, so 1 dp = 2 px on a 1080p panel. tvOS uses 1920x1080 pt at 1x, so 1 pt = 1 px at 1080p.

---

## 0. The most important findings for Ethan

1. **Pin Continue Watching and the watchlist at the top.** In the largest recent study of TV-app UX (CTAM + Hub Entertainment Research, April 2026, n=3,000 US, ages 13-64), these two were the top-rated fixes of the 13 tested. The most damaging design problem was "burying" common tasks, for example having to scroll too far to reach Continue Watching. 36% of viewers say they have cancelled a service *primarily* because the app was frustrating (43% of under-25s). [V, PDF deck] https://www.ctam.com/wp-content/uploads/CIM26-study-Hub-CTAM-JonGiegengack-Value-By-Design-presentation.pdf
2. **Netflix's 2025 move to a top nav with big, autoplaying tiles is not a settled "best practice".** Users complained loudly about how few titles fit on screen. On 2026-11-03 Netflix began testing a return to a left sidebar, six tiles per row, and video moved out of the tile into a larger hero area. [V] https://www.whats-on-netflix.com/news/netflix-tv-app-redesign-test-sidebar-menu/
3. **Plex, the closest analogue to Ethan (a personal media server client), had the same fight and partly reversed it.** Removing the pinned, ordered library sidebar in favour of a top menu on Fire TV (announced 2026-03-31) produced "unusable" complaints: "two clicks became six", lag, and 30 s+ to start local playback. By about August 2026 Plex was bringing the left-hand menu back in preview/beta builds. [V for the Fire TV complaints; S for the reversal] https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/ ; https://androidauthority.com/plex-brings-back-left-side-menu-3700033 (403 when fetched; summary from search)
4. **Fire TV platform split.** Amazon's Vega OS devices (Fire TV Stick 4K Select, late 2025 onward) cannot run Android APKs. A Fire OS/Android build of Ethan will not reach those devices. Jellyfin states the same limitation for its own app. [S] https://9to5google.com/2025/09/30/amazon-fire-tv-android-vega-os-switch/ ; https://www.digitaltrends.com/home/amazons-new-fire-sticks-are-turning-sideloading-into-a-thing-of-the-past/
5. **Fire TV deep integration is mostly closed to a personal-server app.** Catalog ingestion (which feeds universal search, voice and browse) is "restricted to apps that have long-form movies or episodic TV shows (such as those listed in IMDb)" and needs AWS upload plus launcher integration. Content Personalization (which feeds Continue Watching on the Fire TV home) requires the Fire TV Integration SDK and user opt-in, and is not available to child-directed apps. The legacy Android-recommendations route ("Recommended By Your Apps" row) is the most accessible option. Details in §5.2.

---

## 1. Netflix (TV app)

### 1.1 The 2025 TV homepage redesign
- **Announced 2025-05-07; global rollout from 2025-05-19.** Netflix called it the first major TV homepage overhaul in about 12 years. [V] Tudum: https://www.netflix.com/tudum/articles/netflix-new-tv-layout ; Mind the Product, 2025-05-08: https://www.mindtheproduct.com/netflix-introduces-major-tv-product-redesign/
- **What changed** [V, Tudum + user guide https://www.netflix.com/tudum/articles/netflix-new-homepage-layout-user-guide]:
  - The navigation (Search, Shows, Movies, Games, My Netflix) moved to the **top of the screen** and is "always visible". This replaced the **left sidebar Netflix introduced in July 2018** ([V] https://www.macrumors.com/2018/07/18/netflix-redesigns-tv-apps/).
  - **"My Netflix"** became a hub for Continue Watching, My List, Remind Me, trailers you've watched and rated titles. Netflix calls it a "personal oasis".
  - **Responsive recommendations.** Rows update in-session based on what you watch, browse or engage with. Netflix's example: engaging with *Set It Up* surfaces a Romantic Comedy row.
  - **Richer focus state.** A focused tile shows a short preview, runtime, maturity rating, synopsis, award wins, Top 10 history and key cast.
  - **"Call-outs"** at the bottom of the focus state, e.g. "Emmy Nominee", "Highly Rewatched", "Cult Favorite", "#1 in TV Shows", "New Season".
  - **Categories** stopped being a standalone menu and became a Search filter. The **New & Popular** tab was removed. [V, Tudum guide; whats-on-netflix]
- **Stated rationale:** "decision fatigue is real". Netflix wanted something "simpler, easier, and more intuitive" that is more responsive in the moment. CTO Elizabeth Stone said it lets Netflix "evolve and innovate more easily going forward". [V, Mind the Product]
- **Netflix's own reported results:** In the Q2 2025 letter Netflix said the new UI is "simpler, more intuitive and better represents the breadth of entertainment on Netflix today". On the Q2 2025 call management said performance was "better than what we saw in our prelaunch testing", with better discovery and session metrics. [S, Q2 2025 letter and Motley Fool transcript: https://s22.q4cdn.com/959853165/files/doc_financials/2025/q2/FINAL-Q2-25-Shareholder-Letter.pdf] One secondary source says the redesign reached 85% of TV devices by October 2025. [UNVERIFIED] https://www.documentarytube.com/blog/netflix-overhauls-its-tv-app-with-a-fresh-ui-and-responsive-recommendations/
- **Reception** [V, whats-on-netflix, 2025-06-06: https://www.whats-on-netflix.com/news/netflixs-new-ui-update-sparks-backlash-as-global-rollout-continues/]:
  - The main complaint was **too few titles on screen**. Rows used to show about 7 posters, a number now "significantly reduced". Tiles auto-expand and play previews. Some users could see more titles on their phone than on their TV.
  - Home and My Netflix show near-identical rows. My List became a vertical scroll. Users missed thumbs ratings and the New & Popular / upcoming list (so they couldn't set reminders). Previews felt oversized. Scrolling felt slower. Some reported performance problems on older hardware.
  - CPO Eunice Kim said they had been "testing the new experience since last year" and were "very excited about the feedback" from members who prefer it.
  - Press headlines framed it as "borderline unusable" and "'ugly' and 'unusable'" (TechRadar, GB News). [S] https://techradar.com/streaming/the-new-ui-is-borderline-unusable-netflix-subscribers-are-still-complaining-about-the-app-re-design-and-im-100-percent-with-them ; https://www.gbnews.com/tech/netflix-redesign-tv
  - Some reviewers defended it as less cluttered (Tom's Guide). [S]
- **The redesign reached Apple TV later, in August 2025.** [S] https://www.macrumors.com/2025/08/13/netflix-rolls-out-redesigned-interface-apple-tv/
- **Kids profiles got the same treatment on 2025-10-28.** Kids got a top nav with My Netflix ("everything kids have watched, saved, and loved in a single place") and real-time recommendation refresh. Character Themed Rows, Mystery Box and parental controls were kept. [V] https://techcrunch.com/2025/10/28/netflix-launches-redesigned-profiles-for-kids
- **Follow-up tests in 2026** [V, whats-on-netflix]:
  - **2026-07-29:** a test of a redesigned TV video player. Pausing, subtitles and joining live events become easier, and a new prompt replaces the "More Info" button on live events. A report that the on-screen play/pause button was removed is [UNVERIFIED]. https://www.whats-on-netflix.com/news/first-look-netflix-new-tv-video-player-redesign/
  - **2026-11-03:** a test that moves the **main menu back to the left**.
    - A slim icon rail expands to a panel with the profile and Switch Profile at the top, then Search, Home, Shows, Movies, Games and My Netflix.
    - Video **moves out of the tile into a larger area near the top**.
    - **Six tiles per row**, with labels such as "New Season" and "#1 in Shows".
    - Rounded tiles, adaptive background colours and My Netflix are kept.
    - The stated aim is to fit more titles on screen and make rows easier to scan.
    - The 2025 design reportedly took about 11 months from first test to global rollout.

### 1.2 Top 10 rows
- **Launched 2020-02-24/25** after about six months of testing in the UK and Mexico. It has a "special design": a dedicated row with large rank numerals. A **Top 10 badge** appears on qualifying titles wherever they show up. The list is the same for everyone in a country, but the row's *position* is personalised. No viewing numbers are shown in the UI. [V, multiple] https://techcrunch.com/2020/02/24/new-netflix-feature-reveals-the-top-10-most-popular-programs-on-its-service/ ; https://about.netflix.com/news/see-whats-popular-on-netflix
- The 2025 home has **Top 10 Movies**, **Top 10 TV Shows** and **New on Netflix** rows. Top 10 history appears in the focus state. [V, Tudum]
- A user quote from the CTAM qualitative research on repetition: "I do like the Top 10 shows, but it would always be like Rings of Power. And then I'd go down two more and it would be like, drama shows, Rings of Power. I don't need the repeats." [V, CTAM deck]

### 1.3 Ratings (thumbs, two thumbs up)
- Five stars were replaced by thumbs up/down in April 2017; Netflix said most subscribers didn't understand stars. [S] https://www.macrumors.com/2017/04/05/netflix-ditching-star-for-thumbs
- **"Two Thumbs Up" added 2022-04-11.** It separates "love" from "like". It does **not** carry double the weight of a single thumbs up. It tested better than alternatives because it "felt like a more natural extension". [V] https://techcrunch.com/2022/04/11/netflix-adds-a-two-thumbs-up-button-in-effort-to-learn-what-users-love-not-just-like/
- In the 2025 UI Netflix's guide says to "rate a title with a thumbs up", and ratings update recommendations in real time. Some users said ratings were hard to find after the redesign. [V, Tudum guide; whats-on-netflix]

### 1.4 Match percentage
- January 2024: a Netflix representative told IndieWire the service is "likely to drop those confusing percentages" from the tile pop-up and lean on **tags** (genre and mood words at the bottom of the tile). Netflix's tagging team reportedly applies 3,000+ tags. [V headline; S detail] https://www.indiewire.com/news/business/match-percentages-netflix-going-away-1234944402/
- **Status as of December 2026: [UNVERIFIED].** Netflix's 2025 TV UI guide lists the focus-state fields (preview, runtime, rating, synopsis, call-outs) and does not mention a match score. That is consistent with removal, but I found no explicit confirmation.
- Why it matters: a percentage implies precision the system doesn't have. Netflix moved toward descriptive tags and "call-outs" (social proof such as awards, #1 and "Highly Rewatched").

### 1.5 Recommendation explanations
- Row titles such as **"Because you watched X"** are the main explanation surface. The 2025 redesign adds in-session rows triggered by recent engagement. [V, Tudum]
- Netflix's help centre says signals include viewing history, time of day, device and how long a title was watched. [S] https://help.netflix.com/en/node/100639
- Demand for more explanation is moderate. In CTAM 2026, "Why is this recommended?" (specific reasons a title was recommended) had 28% "love", 36% "absolutely use", composite 32%, and landed in Tier 3 ("evaluate/test"). [V, CTAM deck]
- 48% of all viewers (59% of 13-24s) say recommendations "don't feel like they're designed for me". [V, CTAM deck]

### 1.6 Artwork personalisation
- Netflix picks one artwork per title per placement per member using **contextual bandits**. The context is member, device and page. This needs a pool of artwork per title and fast learning at launch (cold start). [S, QCon SF 2018 talk by Justin Basilico: https://qconsf.com/sf2018/system/files/presentation-slides/2018-11_-_qcon_artwork_personalization_talk.pdf]
- A January 2026 arXiv paper describes LLM post-training for artwork personalisation. [S] https://arxiv.org/abs/2601.02764
- Netflix says the selection is driven by viewing behaviour, not race, gender or location. That followed a 2018 controversy over targeted artwork. [S] https://www.axios.com/netflix-users-ask-if-promos-target-race-gender-3f4c2b2b-540d-4765-b5b4-73e8079b74de.html
- Relevance to Ethan: a personal media server usually has one poster, sometimes several backdrops. Choosing the backdrop or thumbnail with the clearest title treatment, or a stable consistent one, is a realistic subset.

### 1.7 Previews and autoplay controls
- Users have been able to turn previews off since February 2020. It is **per profile** and set from a web browser: Account > Profiles > Playback settings > "Autoplay previews while browsing on all devices". On TVs, turning it off does **not** stop autoplay on the title's details page. [V] https://help.netflix.com/en/node/2102
- Six Colors (2026-07-03) calls Netflix the worst offender on Apple TV because the toggle isn't in the TV app at all. [V] https://sixcolors.com/post/2026/07/stop-previews-from-autoplaying-on-apple-tv/
- The 2025 UI makes previews central: "Titles play a short preview when you focus on them." [V, Tudum guide]

### 1.8 Continue Watching control
- Removal on Netflix is fiddly. Hiding a title in Viewing Activity (web) removes it from Continue Watching, but this can take up to 24 hours and is not possible on Kids profiles. [V] https://help.netflix.com/en/node/22205
- A "Remove from Row" option has existed on mobile since about 2021. Whether TV clients offer a direct remove in the 2025 UI: [UNVERIFIED].

### 1.9 Profiles and kids
- "Who's watching" profile gate. **Profile Lock PIN**. Kids profiles cover ages 12 and under with a simplified UI and no access to settings. Kids maturity levels must be changed in a browser. [V] https://help.netflix.com/en/node/114275 ; https://www.netflix.com/tudum/articles/guide-to-netflix-parental-controls

### 1.10 Accessibility
- From the help centre [V] https://help.netflix.com/en/node/116022:
  - Audio description.
  - Subtitle/CC styling: font, size, shadow, background colour.
  - Works with common screen readers.
  - Assistive listening devices.
  - Voice commands.
  - Playback speed and brightness on mobile only.
- Netflix newsroom, **2026-05-21** [V] https://about.netflix.com/en/news/our-latest-steps-in-making-content-more-accessible:
  - "Nearly one-third of members worldwide use accessibility tools and features."
  - More than **13,000 hours of AD added in 2025**, in **34 languages**, up 30%+ year on year.
  - "Search by Language" now covers accessibility features such as AD and SDH, from the search bar on any device.
  - ASL is "coming".
- Per-device screen-reader specifics on TV (VoiceView on Fire TV, TalkBack, VoiceOver): [UNVERIFIED in detail].

---

## 2. Prime Video

### 2.1 July 2024 redesign (rollout from 2024-07-23)
Sources [V]: https://www.aboutamazon.com/news/entertainment/prime-video-updated-steaming-experience ; Engadget: https://www.engadget.com/prime-video-gets-a-much-needed-ui-overhaul-with-a-new-content-bar-and-ai-recommendations-120019397.html

- **Top navigation bar.** Home, Movies, TV Shows, Sports and Live TV on the left. A **"Prime"** destination (only what's included with Prime) plus the user's active add-on subscriptions (Max, Paramount+, Crunchyroll and so on) on the right. A "Subscriptions" entry lets you browse 100+ add-ons (US).
- **Hero rotator** below the bar. It mixes things you can watch with a subscription, rent or buy, plus promotions (Prime deals, bundles). You can play, buy or subscribe directly from it. **Video autoplays in the hero on living-room devices.**
- **Entitlement signalling.** Provider logos (Prime, Starz, Crunchyroll and so on) appear on hero and title cards, and a **yellow shopping bag** marks titles that cost extra. A "blue checkmark for included" is reported by secondary sources but not on Amazon's page [UNVERIFIED].
- **AI ("Made for you")** rows inside Movies and TV Shows, powered by Bedrock. LLM-simplified synopses.
- **"Top 10 in the US"** and "Trending" collections.
- New animations, page transitions and zoom effects.
- Amazon said it brings "clarity and simplicity back to streaming". Kam Keshmiri (VP Design) called it "an easy-to-navigate entertainment destination".
- Earlier redesign (July 2022): a left icon rail, a "Super Carousel" and a Top 10 list. [S] https://techcrunch.com/2022/07/18/amazon-refreshes-prime-video-design-with-icon-based-navigation-and-a-dedicated-sports-tab

### 2.2 Complaints
- The long-running core complaint is **mixing paid and included content**:
  - MoffettNathanson (via Fast Company, 2019): almost 30% of the most popular titles were not included with Prime. [S] https://www.fastcompany.com/90417202/amazon-prime-video-is-confusing-its-customers-with-bait-and-switch-tactics-survey-shows
  - After 2024, The Streamable still found the top carousel and first rows "packed with titles you must rent, buy or subscribe to separately". [S] https://thestreamable.com/prime-video-user-interface-review
  - CTAM 2026: 67% are frustrated when they find a show and then realise they don't have the subscription needed. [V, deck]
- **Ads.**
  - Ads became the default on Prime Video in January 2024. [S]
  - Interactive and shoppable **pause ads** were announced in May 2024; Amazon's launch note is dated 2025-09-30. [S] https://advertising.amazon.com/resources/whats-new/engage-viewers-with-interactive-pause-ads
  - Deloitte's Digital Media Trends (20th edition, survey October-November 2025, n=3,575) notes frustration with "the number, and quality, of ads". [S] https://www.deloitte.com/us/en/insights/industry/technology/digital-media-trends-consumption-habits-survey/2025.html
- **Conflicting report:** Six Colors (2026-07) found Prime Video does *not* autoplay previews on Apple TV, which contradicts Amazon's "living room devices" statement. Behaviour probably varies by device. [V]

### 2.3 Fire TV platform UI (relevant because Ethan lives inside it)
- **New Fire TV UI** announced at CES on 2026-01-05, rolling out from February 2026. [V] https://www.engadget.com/home/home-theater/amazon-is-redesigning-its-fire-tv-ui-for-streaming-sticks-and-tvs-150000622.html
  - Top tab bar: Home, Movies, TV Shows, Sports.
  - Rounded corners, more spacing, new typography and gradients.
  - **Up to 20 pinned apps** (up from 6).
  - Rebuilt code with "up to 20-30 percent gains in speed".
  - Alexa+ throughout.
  - A companion phone app for browsing, watchlist and starting playback on the TV.
- **Home-screen ads history.**
  - From late 2023 the default focus landed on a banner ad that expanded into **full-screen video autoplay on wake**.
  - The "Allow Video Autoplay" toggle only turns the ads into static images.
  - The ad was shrunk in June 2024.
  - [S] https://9to5google.com/2024/01/30/amazon-fire-tv-fullscreen-video-ads-autoplay/ ; https://www.androidauthority.com/amazon-fire-tv-auto-play-fullscreen-ads-startup-3388636

---

## 3. Other services

### 3.1 HBO Max (Max, renamed back to HBO Max on 2025-07-09)
- **January 2025:** the TV apps moved from a **top menu to a side panel** that expands on focus. "What's New" and "Categories" sections were added, and My Stuff moved to the top-left. [V] https://9to5google.com/2025/01/30/max-google-tv-redesign/
- **2025-07-09:** renamed back to HBO Max. The app updated in place; only the name changed. [S] https://www.macrumors.com/2025/07/09/hbo-max-name-returns-after-two-years-max/
- **Continue Watching:**
  - Titles **auto-expire after 90 days**.
  - On TV you can remove one by **press-and-hold for 1 second** on the tile.
  - My List is separate from Continue Watching.
  - [S, help centre via search] https://help.hbomax.com/Answer/Detail/000002505
- Autoplay: Settings > Playback has several autoplay toggles. [V, Six Colors]
- Note: HBO Max moved *to* a sidebar in the same year Netflix moved *away* from one (and Netflix is now testing a return).

### 3.2 Disney+
- **2025-03-24:** "Remove from Continue Watching" launched. On TV you **press and hold** the tile in the row, or use Remove on the details page. Watch progress is kept. Live events drop off automatically after they end. [V] https://thewaltdisneycompany.com/news/remove-from-continue-watching/
- **October 2025 redesign (announced 2025-10-02, tvOS-first)** [V] https://9to5mac.com/2025/10/02/disney-reveals-app-redesign-coming-soon-to-ios-and-tvos/:
  - Top nav with a **"For You"** tab (home for recommendations and Continue Watching) plus Disney+, Hulu and ESPN tabs, shown only if you subscribe to them.
  - A "Live" hub in the vertical menu.
  - **Video in the hero carousel**.
  - Cinematic poster artwork.
  - Badges such as "Season Finale", "New Series" and "New Movie".
  - **More prominent profiles** ("so you can confirm you're using the right one").
  - A dynamic brand row.
- Hulu replaced Star as the global brand on 2025-10-08. [S] https://thewaltdisneycompany.com/news/hulu-global-brand-disney-plus/
- **Unified Disney+/Hulu app launched 2026-12-01** [V, TheWrap] https://www.thewrap.com/media-platforms/streaming/disney-plus-hulu-unified-combo-app-launch-explained/:
  - "Live Now" appears on For You.
  - Live Hub with Browse and Guide.
  - DVR, with the ability to watch while recording.
  - Vertical video, AI discovery and Playlists had arrived in earlier updates.
- **Autoplay controls are per profile**, under Playback and Language Settings:
  - **Background Video** off stops both video and audio previews.
  - **Background Audio** off gives silent previews.
  - A separate Autoplay toggle controls the next episode.
  - [V, Six Colors 2026]

### 3.3 Apple TV app (tvOS 26, announced 2025-06-09, released 2025-09-15)
- Sources [V]: https://www.apple.com/newsroom/2025/06/apple-tv-brings-a-beautiful-redesign-and-enhanced-home-entertainment-experience/ ; https://9to5mac.com/2025/07/16/apples-tv-app-gets-fresh-design-in-ios-26-and-tvos-26-heres-whats-new/
- **Cinematic poster art** with Liquid Glass that "allows more shows and movies to be displayed" (Apple went *denser*, the opposite of Netflix 2025).
- **Profiles can appear on wake** for faster access to recommendations and Watchlist. Profile switching was improved.
- Video stays central while scrubbing or adjusting audio.
- Liquid Glass needs Apple TV 4K (2nd gen) or later.
- **System-level preview control:** Settings > Accessibility > Motion > "Auto-Play Video Previews" (affects the TV app only). [V, Six Colors]

### 3.4 Google TV home
- **2025 home redesign** (Google acknowledged it 2025-09-24; still rolling out on 2025-11-13). [V] https://9to5google.com/2025/11/13/google-tv-homescreen-redesign-2025/
  - Tabs reduced to Home (renamed from "For You"), Live and Apps, with icons for search, screensaver and quick settings.
  - Watchlist, Library, Services and content preferences moved under the profile menu.
- **April 2026:** Google announced a **"Short videos for you"** YouTube Shorts row for the home screen (US, summer 2026) plus more Gemini features. Critics argue it adds clutter rather than fixing it. Android Authority's April 2026 opinion piece cites sponsored rows, restaurant ads and "large sponsored sections". [S] https://www.androidauthority.com/google-tv-in-trouble-april-2026-update-makes-worse-3662027/ ; https://techcrunch.com/2026/04/29/more-gemini-features-are-coming-to-google-tv/
- Android TV has had a sponsored row since 2019 that users couldn't customise. [S] https://9to5google.com/2019/04/03/android-tv-sponsored-homescreen-row/

### 3.5 Plex (closest analogue: personal media server client)
- Roku "new experience" (mid-2025, v8.6.4) and Fire TV redesign (announced 2026-03-31). [V/S]
  - The pinned, user-ordered library sidebar was replaced by a top menu.
  - Users said it took more clicks ("two clicks to about six"), felt "designed for mouse and keyboard", scrolled with lag, took 30 s+ to start direct local playback, and sometimes dropped automatic subtitles. There was no opt-out.
  - https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/ ; https://piunikaweb.com/2025/09/17/plex-roku-update-backlash
- **Partial reversal (about August 2026):** the left-hand primary navigation returned in preview/beta on Apple TV, Roku and Android TV, attributed to customer feedback. [S, Android Authority, 403 on fetch]

---

## 4. Documented complaints about streaming TV UIs, with data

### 4.1 Time spent choosing and choice paralysis
- **Nielsen/Gracenote "State of Play":**
  - US average **10.5 minutes** deciding what to watch (mid-2023).
  - **12 minutes** in the 2025 report (released 2025-11-05; online survey n=3,000 in BR, FR, DE, MX, UK, US).
  - **Global 14 min; France 26 min.**
  - **19%** abandon a session if the search fails (29% of 18-24s).
  - **49%** would cancel over difficulty finding something to watch.
  - **66%** want a single guide across services.
  - [V] https://gracenote.com/newsroom/new-gracenote-report-highlights-impact-of-ineffective-content-discovery-on-consumer-happiness-with-streaming/
- Older baseline: Nielsen Total Audience Report 2019, **7.4 minutes**. This used a different method, so it isn't directly comparable. [S] https://nexttv.com/news/streamers-have-10-minutes-to-find-content-nielsen
- **Accenture:**
  - January 2022: **60%** of global consumers frustrated navigating streaming content.
  - December 2022: **72%** frustrated finding something to watch (+6 points), and 1 in 4 say it takes over 10 minutes.
  - 2024: the share spending 10+ minutes doubled versus 2021.
  - [V headlines] https://newsroom.accenture.com/news/2022/sixty-percent-of-global-consumers-are-frustrated-with-navigating-content-on-streaming-video-services-according-to-accenture-report ; https://newsroom.accenture.com/news/2022/six-in-seven-consumers-desire-simplicity-in-entertainment-experiences-accenture-report-finds
- **CTAM/Hub 2026** [V, deck]:
  - **61%** "so many titles it's hard to know where to begin".
  - **70%** want cross-service search.
  - **62%** can't remember which service a title is on.
  - **42%** say apps lack enough information to decide.
  - **61%** are frustrated after finding a show and not liking it.
- Netflix itself frames the 2025 redesign around "decision fatigue". [V]

### 4.2 Buried Continue Watching, hard-to-find watchlist, "where was I?"
- **CTAM/Hub 2026 is the strongest data point.** "Burying of common tasks was the most damaging design and navigation issue": "I have to scroll too far down to find my Continue Watching list" and "It's too hard to find my watchlist".
- Results for the solutions tested:

| Solution | Love | Absolutely use | More valuable | Home base | Keep subscription | Composite |
|---|---|---|---|---|---|---|
| Pinned Continue Watching | 46% | 63% | 42% | 48% | 48% | 50% (#1) |
| Pinned Watch Lists | 39% | 56% | 36% | 42% | 43% | 43% (#2) |
| Phone as a remote | — | — | — | — | — | 41% (#3) |
| More relevant recommendations (based on what you finish, not what you sampled) | — | — | — | — | — | 38% |
| Hide unwanted categories | — | — | — | — | — | 36% |

- A user quote from the deck: "there's like 4-5 rows of random content or shows recommended before I can even get the content which I'm interested in" (Andrew, 20).
- **"App doesn't remember watch position"** is listed among the performance issues: rare, but high frustration. [V, deck]
- Netflix's Continue Watching row position varies (A/B tests; usually the 2nd-3rd row, sometimes elsewhere). [S] BGR: rows and headings "change pretty much every single time you open it". https://www.bgr.com/entertainment/netflix-movies-2020-most-annoying-features-tv-app/

### 4.3 Can't remove items from Continue Watching or hide content
- Disney+ only added removal in March 2025. HBO Max uses press-and-hold plus a 90-day auto-expiry. Netflix needs a web workaround that can take 24 hours. [V/S, §1.8, §3.1-3.2]
- CTAM 2026 lists "Recommendations are skewed by unfinished content" and "No way to hide or remove content I don't want to watch from the home page" among the problems tested. "Hide unwanted categories" was a Tier-2 fix (composite 36%). [V]

### 4.4 Autoplay previews
- **Netflix:** opt-out since 2020, but buried in web settings and incomplete on TV detail pages. [V]
- **Six Colors (2026-07-03):** it's an "assault on my senses". Apple should standardise the toggles. Every major service except Prime (on Apple TV) autoplays previews. Settings are scattered: per profile, per app, sometimes web only. [V]
- **Android TV accessibility guidance:** "Automatic playback of content, such as trailer autoplay, can be disruptive for users with vision impairments". If content autoplays, users must be able to pause or stop it (citing WCAG). [V] https://developer.android.com/training/tv/accessibility/talkback
- **Amazon's Fire TV accessibility blueprint (2026-07-23):** "Avoid excessive transitions and auto-scrolling carousels, and respect system reduced-motion settings." [V]
- **Counter-evidence:** Hub research found 78% saw a trailer for their new favourite show via autoplay versus 22% who clicked deliberately. [S, via search summary; primary not read] CTAM 2026 also found an "official" trailer on the streaming service is the #2 way people vet a title (37%). **Conclusion:** trailers are valued *on request*; unsolicited autoplay is the problem.

### 4.5 Too many rows, repetition, rows reshuffling
- CTAM 2026: "Same recommendations repeat over and over" and "home page prioritizes what the company wants me to watch" are among the most frequent recommendation problems (frequent, moderate frustration). [V]
- Netflix rows reshuffle constantly (BGR). Netflix markets this as "responsive" (2025). [S/V]
- Amazon's Fire TV guidelines: "Put the most important content and options first"; keep screens simple with few elements. [V]

### 4.6 Small text and density extremes
- Guidelines set minimums (§5): Fire TV body ≥ **14sp (28 px at 1080p)**, tvOS body **29 pt**, minimum **23 pt**.
- Density complaints run both ways. Netflix 2025 drew complaints for too few titles. Apple tvOS 26 went denser on purpose. Netflix's November 2026 test lands at **6 tiles per row**. [V]

### 4.7 Ads in the UI
- Fire TV full-screen video ads on wake (2023-24), Google TV sponsored rows, restaurant and retail ads, the Shorts row (2026), Prime Video hero promotions mixing rent/buy/add-ons, and pause ads (Prime, Netflix, Disney+). Netflix claims 77% of ad-tier members keep a pause ad on screen for 15 s+. [S] Deloitte 2025: ~70-73% frustrated by price rises, and frustrated by the number and quality of ads. [S]
- For Ethan (no ads): absence of ads and promotions is a differentiator worth protecting. Don't let "featured" heroes become self-promotion.

### 4.8 Search and text input
- CTAM 2026: "Hard to type with TV remote" and "Voice search inaccurate" are listed problems. "Phone as a remote" was a Tier-1 fix (composite 41%). [V]
- Smashing (2025-09-04): "hey there" takes about 9 keystrokes on a phone versus about **38** on a TV grid keyboard. This is the author's illustration, not a study. [V] https://smashingmagazine.com/2025/09/designing-tv-principles-patterns-practical-guidance/
- Amazon blog (2026): voice search returns results 52% faster than remote navigation (Digiexe, 2025), and 34% of consumers use voice assistants on TVs (Edison 2026). Both are cited by Amazon; I did not verify the originals. [S]

### 4.9 Performance and login friction
- CTAM 2026: app glitches and crashes are rare but have the biggest impact per occurrence. **39%** of 13-24s (25% of older viewers) say difficult logins make them use a service less. [V]
- Plex users cite lag and 30 s+ playback start as primary pain points. [V]

### 4.10 Satisfaction paradox
- CTAM 2026: **90%** are very or somewhat satisfied with TV-app UX overall, yet **99%** hit at least one of the 20 problems, **72%** have one that leaves them "extremely frustrated", and **80%** have one that happens "all the time". Under-25s are more likely to rate TV apps *worse* than social apps (27% vs 16%). The bar is set by Instagram, TikTok and WhatsApp, not other TV apps. [V]

---

## 5. Published 10-foot best practice (with numbers)

### 5.1 Android TV / Google TV design guidelines (developer.android.com/design/ui/tv)
Sources [V]:
- Layouts: https://developer.android.com/design/ui/tv/guides/styles/layouts
- Typography: https://developer.android.com/design/ui/tv/guides/styles/typography
- Cards: https://developer.android.com/design/ui/tv/guides/components/cards
- Design for TV: https://developer.android.com/design/ui/tv/guides/foundations/design-for-tv
- androidx tv-material source (TypeScaleTokens.kt, Card.kt, SurfaceDefaults.kt), fetched 2026-12-08

**Canvas and grid**
- Design at **960x540 dp** (MDPI). Supply assets for 1080p.
- Viewing distance about **3 m / 10 ft**. TV is "a communal device", so consider privacy.

**Overscan and safe area**
- **5% margin: 48 dp left/right, 27 dp top/bottom.** The same page elsewhere says "58dp on the sides and 28dp on the top and bottom", an internal inconsistency in Google's doc.
- "Most modern TVs no longer have overscan issues."
- Backgrounds should bleed full-screen; don't clip them to the safe area.

**Columns**
- **12 columns, 52 dp wide, 20 dp gutters, 58 dp side margins.**

**Card widths and peeking**
- Peek the next card with **20 dp** spacing.
- Card width by cards visible: 1 card **844 dp**, 2 **412**, 3 **268**, 4 **196**, 5 **124**.
- Aspect ratios: **16:9** (most common), **2:3** (posters, emphasis), **1:1** (cast, logos).
- Text on image cards needs a scrim. Avoid long descriptions on cards.

**Focus (Compose for TV defaults, from source code)**
- Card/Surface **focusedScale = 1.1f**. pressedScale defaults to the rest scale (the doc comment mentions 0.8 as an example).
- Card **focused border 3 dp** in `colorScheme.border`.
- Optional glow.
- When laying out grids, allow for the 10% growth.

**Type scale** (tv-material TypeScaleTokens, in sp at 960x540; double these for px at 1080p)

| Style | Size / line height |
|---|---|
| Display L / M / S | 57/64, 45/52, 36/44 |
| Headline L / M / S | 32/40, 28/36, 24/32 |
| Title L / M / S | 22/28, 16/24 (medium), 14/20 (medium) |
| Body L / M / S | 16/24, 14/20, 12/16 |
| Label L / M / S | 14/20, 12/16, 11/16 (medium) |

- Default font Roboto. Avoid decorative and thin fonts.
- "Don't use large display styles for section or cluster headings."

**Layout templates**
- Browse (rows), Left overlay (nav), Right overlay, Center overlay (modal), Bottom sheet, Actions, Content Details, Compilation, Grid, Alert.

**Principles**
- Give each D-pad axis a clear purpose.
- Avoid too many panels.
- Don't make focus bounce between panels.

**Accessibility (Android TV)** [V] https://developer.android.com/training/tv/accessibility ; https://developer.android.com/training/tv/accessibility/talkback
- Respect font scale (users can change it on Android 12+). Layouts must reflow and still fit.
- Honour the system AD preference (`isAudioDescriptionRequested()`, Android 13+).
- The TalkBack checklist:
  - Every element reachable and meaningfully labelled (no "unlabeled" or "item 08328492qw").
  - Row headings announced.
  - Back returns to where the user came from.
  - Toggles announce state + action.
  - Scrubbing announces timestamps.
  - **Avoid autoplay, or make it stoppable.**
- Context Google cites: 65% of visually impaired viewers report trouble finding content (Comcast 2017), and 80% of disabled people in a UK survey reported streaming issues.

**Watch Next / Google TV integration**
- Google TV uses the "Watch Next" channel (TvProvider) for Continue Watching. How this maps onto Fire OS is [UNVERIFIED]. Amazon documents its own mechanisms (§5.2).

### 5.2 Amazon Fire TV design and UX guidelines
**Design guidelines** [V] https://developer.amazon.com/docs/fire-tv/design-and-user-experience-guidelines.html
- **Safe zone:** keep UI out of the **outer 5% of every edge**. The focused item and on-screen text must sit **fully inside the inner 90%**.
- Design for **1920x1080 px, 320 dpi (xhdpi), 960x540 dp**; it scales to 720p.
- **Minimum body text: 14 sp** (about 19 px at 720p, 28 px at 1080p). The system font is Helvetica Neue (Amazon Ember on newer UI; the latter is [UNVERIFIED] for the doc).
- Short text, generous line spacing.
- Prefer less saturated and cooler colours (blue, purple, grey) over warm ones (red, orange).
- **Focus:** always clearly visible, *including when the user looks back at the screen after looking away*. On Select the focused element briefly shows a "selected" state.
- **Navigation:**
  - Every actionable element must be reachable by D-pad.
  - Home pattern: **global nav menu on the left, horizontal content rows on the right**.
  - Select or Right opens a row's list; Left returns to the global menu.
  - 1D lists wrap from last to first and show item count, position and mini-details.
  - The mic button opens voice search. Text fields raise the on-screen keyboard.
  - Global search is system-wide; in-app search is optional and isn't included in global search.
- **Principles:** simple screens, large targets, wide spacing, most important first, minimal text input, sensible defaults, get users to content fast.

**Fire TV accessibility blueprint** (Amazon Developer blog, 2026-07-23) [V] https://developer.amazon.com/apps-and-games/blogs/2026/07/blueprint-series-pt5-accessibility
- "VoiceView support … a baseline requirement, not a stretch goal."
- Labels describe purpose ("Play episode 3"), plus role and state.
- A VoiceView user must get from launch to playback unaided.
- **Every core journey must work with the remote alone:** launch, browse, search, playback, settings, sign-in, recovery, exit. "No screen should trap the customer."
- **Focus:**
  - Visible, predictable, recoverable, and high-contrast.
  - Set initial focus to a useful element.
  - **Keep focus stable when rows lazy-load or refresh.**
  - Return focus to the origin when a modal closes.
  - Preserve playback position through interruptions.
- **Alexa and other overlays:** pause, hold focus, resume cleanly (`onPause`/`onResume`). Voice search, launch, deep links and playback control should work end to end.
- Respect system text size, caption style, high contrast and **reduced motion**. Avoid auto-scrolling carousels.
- Test on real TVs at living-room distance in bright and dim light. Treat accessibility defects with the same severity as crashes.
- Regulation: EAA and ADA, with WCAG AA as the reference.
- Stats Amazon cites (originals not verified): 80% of 18-25s use captions some or all of the time; retrofitting costs 3-5x.

**VoiceView implementation (Fire OS)** [S] https://developer.amazon.com/docs/fire-tv/implement-voiceview-accessibility-features-fire-os.html
- Work with the Android Accessibility Framework.
- "Described By" links static text to a focusable item.
- Review Mode returns focus to the cached location.

**Remote and lifecycle test criteria (Appstore)** [S] https://developer.amazon.com/docs/app-testing/test-criteria
- Back exits playback and walks back to the launcher.
- Home during playback exits cleanly, with no audio bleed, and resumes correctly on relaunch.
- Pause and resume across screensaver, Alexa interruptions, input switch and TV power-off.
- One-handed use.

**Home-screen integration options for a third-party app** [V/S]
1. **"Recommended By Your Apps" row (Fire OS)** via the Android recommendations API plus optional Amazon extras.
   - The row appears only once there are at least 5 recommendations across all apps.
   - Android caps each app at 50.
   - Fire OS 7 (Android 9) changed the engine, so Amazon recommends implementing both APIs.
   - Not supported on Fire TV Stick Basic Edition.
   - Users can't turn recommendations off, only an app's notifications.
   - https://developer.amazon.com/docs/fire-tv/recommendations-overview.html ; https://developer.amazon.com/apps-and-games/blogs/2021/07/tutorial-recommendations-on-fire-tv
2. **Content Personalization API** (Fire TV Integration SDK).
   - Shares Watch Activity and Watchlist events to feed the **Fire TV Continue Watching** row; "Next Up For You" is described as future.
   - Requires customer opt-in. **Not available to child-directed apps.**
   - The Vega docs say apps "must periodically report watch activity events during playback".
   - https://developer.amazon.com/docs/fire-tv/introduction-content-personalization.html
3. **Catalog ingestion + launcher integration** (universal search, browse, Alexa voice-initiated playback).
   - "Restricted to apps that have long-form movies or episodic TV shows (such as those listed in IMDb)".
   - Uploaded via AWS CLI/SDK.
   - **Likely unsuitable for a personal-library app** whose catalog differs per user; my inference, not Amazon's statement.
   - https://developer.amazon.com/docs/catalog/getting-started-catalog-ingestion
4. **Video Skills Kit (VSK):** a Japanese Amazon page says VSK support has ended. The English pages don't say so. [UNVERIFIED date]
5. **Vega OS:** Linux/React-Native-based. Android APKs don't run; developer sideloading only via USB with a registered device. [S]

### 5.3 Apple tvOS Human Interface Guidelines
Sources [V], HIG JSON fetched 2026-12-08:
- Layout: https://developer.apple.com/design/human-interface-guidelines/layout
- Typography: https://developer.apple.com/design/human-interface-guidelines/typography
- Focus and selection: https://developer.apple.com/design/human-interface-guidelines/focus-and-selection
- Designing for tvOS: https://developer.apple.com/design/human-interface-guidelines/designing-for-tvos

**Context and safe area**
- Viewing distance "often 8 feet or more".
- Safe area: **inset primary content 60 pt top/bottom and 80 pt left/right** (1920x1080 pt canvas).

**Grid** (unfocused content width; **40 pt horizontal spacing; at least 100 pt vertical spacing**)

| Columns | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 |
|---|---|---|---|---|---|---|---|---|
| Width (pt) | 860 | 560 | 410 | 320 | 260 | 217 | 184 | 160 |

- Add extra vertical spacing for titled rows: space from the previous row's bottom to the centre of the title, and from the title to the items.

**Typography (tvOS)**
- **Default body 29 pt, minimum 23 pt.**

| Style | Size / leading (pt) |
|---|---|
| Title 1 | 76/96 |
| Title 2 | 57/66 |
| Title 3 | 48/56 |
| Headline | 38/46 |
| Subtitle 1 | 38/46 |
| Callout | 31/38 |
| Body | 29/36 |
| Caption 1 | 25/32 |
| Caption 2 | 23/30 |

- Medium weight by default, Bold for emphasis.

**Focus**
- **Parallax** and scale-up on focus; supply assets at the focused size.
- Up to **5 states**: unfocused, focused, highlighted/selected, selected, disabled.
- "Avoid changing focus without people's interaction." The exception: if the focused item disappears during D-pad navigation, move focus to an adjacent item.
- Every element must be focusable. Use system focus effects; custom ones only "if absolutely necessary".
- In full-screen playback, gestures act on content, not focus.

**Platform integrations**
- Top Shelf, Up Next/TV app integration, profiles/multiuser. Liquid Glass in tvOS 26.

### 5.4 Other practitioner guidance
- **Smashing Magazine, "Designing for TV" Part 2** (Milan Balać, 2025-09-04) [V]:
  - A 24 px starting point for body text at 1080p.
  - A 5-6 size type scale.
  - **Avoid pure #FFFFFF** (glare in dim rooms).
  - Three focus styles: scale, colour inversion, border (combinable).
  - "A persistent side menu paired with a Back shortcut is more consistent than a top menu that hides or fades."
  - Peek the last tile.
  - Use an odd column count (e.g. 13) so the last tile stays inside the margins.
  - Long-press for fast scroll or a context menu.
  - Contextual remapping (Prime maps Up to X-Ray during playback).
  - Progressive disclosure in the player (YouTube).
- **Roku design principles:** average distance 10 ft, at least 5% margin, "the most common design mistake is making the UI too complicated". [S] https://developer.roku.com/dev/docs/key-design-principles
- **NN/g, "Smart-TV Usability: Accessing Content is Key"** (older, about 2017): "minimize button clicks", don't obscure content, make search discoverable. [S] https://www.nngroup.com/articles/smart-tv-usability/ I found no recent NN/g streaming-TV study.

### 5.5 Comparison of key numbers at 1080p

| Spec | Android TV / Google TV | Fire TV | tvOS |
|---|---|---|---|
| Canvas | 960x540 dp (x2 px) | 960x540 dp / 1920x1080 px | 1920x1080 pt |
| Side safe margin | 48 dp (96 px), or 58 dp in the grid spec | 5% (96 px) | 80 pt (80 px) |
| Top/bottom safe margin | 27 dp (54 px) | 5% (54 px) | 60 pt (60 px) |
| Body text | Body L 16 sp (32 px), Body M 14 sp (28 px) | ≥ 14 sp (28 px) | 29 pt default, 23 pt minimum |
| Smallest default style | Label S 11 sp (22 px) | — | Caption 2 23 pt |
| Focus | 1.1x scale + 3 dp border (Compose default) | "clearly visible", high contrast | parallax + scale |
| Row spacing | 20 dp gutters | — | 40 pt horizontal, ≥ 100 pt vertical |

---

## 6. Rubric: 14 dimensions for judging a 10-foot streaming UI

Each dimension lists what 10/10 looks like, then who sets the bar.

1. **Time-to-resume (return to what I was watching)**
   - **10/10:** On launch, at most 1 press from the profile gate to the last-played item. Continue Watching is pinned as the first row (or the hero), never displaced by promotions. Resume position is exact. "Next episode" appears automatically. Removable with long-press. Optional auto-expiry (90 days).
   - **Bar:** No one fully. CTAM 2026 ranks pinned Continue Watching as the #1 fix (composite 50%). HBO Max does press-and-hold plus 90-day expiry. Disney+ does press-and-hold remove and puts Continue Watching on For You.
2. **Navigation model and predictability**
   - **10/10:** A persistent, always-reachable global nav (Left from any row's first item, or Back to nav). Each D-pad axis has one meaning. Back always goes exactly one level up and restores the prior focus. No focus traps. User-pinnable and orderable sections (libraries).
   - **Bar:** Fire TV guidelines (left nav + rows) and HBO Max (2025 sidebar). Netflix's November 2026 sidebar test and Plex's reversal both show the left rail is winning on TV.
3. **Focus clarity**
   - **10/10:** Focus is visible from 10 ft in any lighting within 100 ms of a keypress. Scale about 1.05-1.1x plus a high-contrast outline or glow. Never ambiguous after looking away. Focus is stable when rows lazy-load, and restored after modals and Back.
   - **Bar:** tvOS (parallax system focus), with Compose for TV defaults (1.1x, 3 dp border) as the Android reference.
4. **Legibility and type**
   - **10/10:** Body ≥ 28-32 px at 1080p (tvOS 29 pt, Fire TV ≥ 14 sp). Nothing below about 22-23 px. Medium/regular weights, no thin fonts. Scrims behind text on art. Respects system font scale. Off-white rather than #FFF.
   - **Bar:** tvOS HIG (explicit minimum of 23 pt).
5. **Information density / browse efficiency**
   - **10/10:** 5-7 poster tiles (2:3) or 4-5 landscape tiles (16:9) visible per row, with peeking. Above the fold you see a hero (or none) plus at least 2 full rows. Density is consistent, with no auto-expanding tiles that reflow the row.
   - **Bar:** Apple TV app (tvOS 26 went denser). The Netflix 2025 backlash is the counter-example; its November 2026 test settles at 6 per row.
6. **Motion and preview restraint**
   - **10/10:** No audio autoplay. Video previews only after a deliberate dwell (or off by default), with an in-app toggle on the TV itself. Respects system reduced-motion. No auto-advancing carousels while the user is navigating.
   - **Bar:** Apple's system-level "Auto-Play Video Previews" toggle plus Disney+'s separate Background Video / Background Audio toggles. Netflix is the anti-bar (web-only toggle).
7. **Personalisation quality and honesty**
   - **10/10:** Rows reflect what you finished, not what you sampled. No repeats across rows on the same screen. Explanations are plain ("Because you watched X", "New episode", "Unwatched in your library"). User can "not interested" or hide.
   - **Bar:** Netflix, for the engine and in-session responsiveness. CTAM shows recommendations relevance remains the biggest unmet expectation.
8. **User control and customisation**
   - **10/10:** Hide or reorder home rows. Remove from Continue Watching. Mark watched/unwatched. Per-profile autoplay settings. All available on the TV, not just the web.
   - **Bar:** Plex classic (pinned, ordered libraries) and Google TV content preferences, partially. CTAM: "Hide unwanted categories" composite 36%.
9. **Decision support on the detail/focus state**
   - **10/10:** Synopsis, runtime, year, rating, genre tags, "why it's here" call-out, cast, audio/subtitle/HDR availability, and a trailer on request. All readable without opening a new page. One press to Play or Resume.
   - **Bar:** Netflix 2025 focus state (runtime, rating, awards, Top 10 history, cast, call-outs). Apple TV for metadata richness.
10. **Search and input**
    - **10/10:** Results as you type after 1-2 characters. Voice search (Alexa/mic button). Phone keyboard or companion entry. Recent searches. Filters (genre, language, accessibility features). Typo tolerance.
    - **Bar:** Netflix (Search by Language/accessibility, natural-language tests) and Apple (iPhone keyboard handoff). CTAM: "phone as remote" composite 41%.
11. **Profiles, households and kids**
    - **10/10:** Fast profile gate (optional on wake), visible current profile, PIN lock. Kids profile with a simplified UI, rating ceiling and no settings access. Per-profile history and settings.
    - **Bar:** Netflix (Profile Lock, Kids experience, kids TV redesign October 2025), Apple tvOS 26 (profiles on wake), Disney+ 2025 (more prominent profiles).
12. **Accessibility**
    - **10/10:**
      - Full screen-reader (VoiceView/TalkBack) journey from launch to playback with meaningful labels, row headings and states.
      - Caption styling (font, size, colour, background, edge).
      - AD track auto-selected when the system preference is on.
      - High-contrast focus.
      - Font scale respected.
      - Reduced motion.
      - Remote-only completion of every journey.
    - **Bar:** Netflix (content side: 13k+ hours of AD, styling, search by accessibility). Amazon's 2026 blueprint is the spec to meet on Fire TV.
13. **Performance and reliability**
    - **10/10:** Cold start to an interactive home in under about 2-3 s on a mid-tier stick. Each D-pad move renders in under 100 ms with no dropped frames while scrolling. Playback starts in under about 2 s for direct play. No "where was I" losses. Session survives Home, screensaver and Alexa interruptions.
    - **Bar:** Fire TV's 2026 rewrite claims 20-30% speed gains. Plex is the anti-bar (30 s+ local start). The numeric targets are my synthesis, not published standards.
14. **Commercial cleanliness**
    - **10/10:** No ads or self-promotion in the browse UI. The hero features the user's own content (new arrivals, unwatched). Entitlement is never ambiguous: everything shown is playable, or clearly marked.
    - **Bar:** Apple TV app and Prime's shopping-bag badge are partial. For Ethan (all content owned), this can be a 10.
15. **Platform integration (Fire TV)**
    - **10/10:** Deep links. "Recommended By Your Apps" / Content Personalization feed for Continue Watching where eligible. Correct Back/Home lifecycle. Media session integration so Alexa and remote transport keys work. Pause cleanly for Alexa overlays.
    - **Bar:** Prime Video on Fire TV (first-party). Netflix/Disney+ via catalog integration.

---

## 7. Top 15 anti-patterns to avoid, with evidence

1. **Burying Continue Watching or the watchlist below promotional rows.**
   - Evidence: the most damaging design issue in CTAM/Hub 2026 (n=3,000). Pinned Continue Watching was the #1 fix: 63% would absolutely use it, 48% more likely to keep the subscription.
   - User quote: "4-5 rows of random content … before I can even get the content which I'm interested in".
2. **Autoplaying video, and especially audio, on focus or in the hero, with no in-app off switch.**
   - Evidence: Android TV accessibility checklist says avoid, or make stoppable (WCAG). Amazon's 2026 blueprint says limit motion and avoid auto-scrolling carousels. Six Colors 2026 calls it an "assault on my senses".
   - Netflix's toggle is web-only and doesn't cover detail pages. Netflix 2025 complaints cite oversized previews.
3. **Auto-expanding tiles that cut density and reflow rows.**
   - Evidence: the main complaint about the Netflix 2025 UI (fewer titles than on a phone; rows used to show about 7). Netflix's November 2026 test moves video out of the tile and goes to 6 per row.
4. **Removing a persistent left nav / pinned library sidebar in favour of a top bar that hides on scroll.**
   - Evidence: Plex's Fire TV backlash ("two clicks to about six"; "designed for mouse and keyboard") and partial reversal (about August 2026). Netflix's sidebar re-test (November 2026). HBO Max moved to a sidebar (January 2025). The Fire TV guideline home pattern is a left nav. Smashing: a persistent side menu is more consistent.
5. **Shipping a forced redesign with no opt-out and no staged rollout.**
   - Evidence: Plex had no opt-out (complaints persisted for months). Netflix users asked to revert. Netflix itself tested for about 11 months and rolled out over weeks.
6. **No way to remove items from Continue Watching, or a web-only workaround.**
   - Evidence: Netflix's 24-hour, web-based Viewing Activity hide. Disney+ only fixed this in March 2025. HBO Max press-and-hold + 90-day expiry is the better pattern. CTAM lists "skewed by unfinished content" and "can't hide unwanted content".
7. **Rows that reshuffle every session, so users lose spatial memory.**
   - Evidence: BGR long-running complaint. Netflix Continue Watching position varies by test. CTAM: "same recommendations repeat over and over" is frequent.
   - Mitigation: keep the top 2-3 rows fixed and personalise below them.
8. **Duplicate rows and repeated titles across rows on one screen.**
   - Evidence: CTAM user quote (Rings of Power everywhere). Home vs My Netflix near-duplicates (Netflix 2025 complaint).
9. **Mixing unplayable content (rent, buy, add-on) with playable content without clear marking.**
   - Evidence: Prime Video's long-standing complaint (about 30% of popular titles not included, MoffettNathanson). CTAM: 67% frustrated on discovering they lack the subscription.
   - For Ethan: never surface items whose files are missing or offline without a clear state.
10. **Ads and self-promotion in the browse UI.**
    - Evidence: Fire TV full-screen video ads on wake (2023-24) and the toggle that only makes them static. Google TV sponsored rows and restaurant ads (2026 criticism). Deloitte 2025 ad frustration.
11. **Text below about 22-24 px at 1080p, thin weights, or text over art without a scrim.**
    - Evidence: tvOS minimum 23 pt (default 29). Fire TV minimum body 14 sp (28 px). Android requires a scrim on compact cards. Smashing: 24 px starting point.
12. **Unstable or invisible focus (focus jumps on lazy load, lost after a modal or Back, low-contrast highlight).**
    - Evidence: Amazon's 2026 blueprint (keep focus stable when rows populate; return focus after a modal). Apple HIG ("avoid changing focus without people's interaction"). TalkBack checklist ("does selection jump to the wrong element?"; "does Back bring the user to where they were?").
13. **Content inside the overscan margin or clipped by focus scale.**
    - Evidence: Fire TV puts focused items and text in the inner 90%. Android needs 48x27 dp. Apple needs 60/80 pt and warns that focus growth must not overlap neighbours (40 pt / 100 pt spacing). Compose cards scale 1.1x.
14. **Text-entry-heavy flows (search, login) with only a grid keyboard.**
    - Evidence: CTAM lists "hard to type with TV remote" and "hard to log back in" (39% of young viewers use a service less because of login friction). Phone-as-remote composite 41%. Smashing's 9 vs about 38 keystroke illustration.
    - Fix: QR or device-code login and voice search via the mic button (Fire TV guideline).
15. **Slow, janky performance and unreliable resume.**
    - Evidence: CTAM says glitches and crashes have the highest per-incident value destruction and "doesn't remember watch position" is high frustration. Plex Fire TV complaints (lag, 30 s+ playback start, crashes). Amazon test criteria require clean pause/resume across Home, Alexa, screensaver and power-off.

Honourable mentions:
- Screen-reader-hostile custom views (unlabelled items; Android TalkBack checklist; Amazon: "VoiceView baseline, not stretch").
- Kids profiles that need a web browser to change ratings (Netflix).
- Precision-implying scores such as "% match" that users find confusing (Netflix reportedly dropping them, January 2024).

---

## 8. Things I could not verify (open items)
- Whether Netflix's TV app still shows a match percentage anywhere in December 2026.
- Whether Netflix's TV app offers a direct "Remove from Continue Watching" in the 2025 UI.
- Netflix's "85% of TV devices by October 2025" rollout figure (secondary blog only).
- Prime Video's "blue checkmark = included" badge after 2024 (Amazon's page mentions only the yellow shopping bag).
- Video Skills Kit end-of-support date (only a Japanese Amazon page says it ended).
- How (or whether) Android TV's Watch Next channel surfaces on Fire OS. Amazon documents its own Recommendations and Content Personalization paths instead.
- Hub's "78% found their new favourite show via an autoplay trailer" figure (from a search summary; primary not read).
- The exact date and details of Plex's left-nav restoration (Android Authority returned 403; from search summary).
- Numeric performance targets in rubric item 13 are my synthesis, not published standards.
