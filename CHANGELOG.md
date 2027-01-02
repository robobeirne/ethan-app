# Changelog

Aurora grew out of a private family build. Versions up to 0.31.0 were released under that build's name. 0.32.0 is the first public release.

## Unreleased

## 0.58.0

Twenty additions in one release. It also carries the lighter remote presses of 0.57.1, which was never released by itself.

Series pages
- Episode scores. A series page has a new tab, "Episode scores": every episode's score in a grid, a row a season, tinted from dark to pale gold as the score rises, with each season's average and the series' own. The five best episodes stand with it. OK or a tap on an episode shows its card, with Play. Season tabs say their average, and the pause card says the episode's score. The scores are the ones your Silo server holds.
- Time left. A series page says how much is still to watch: "3 seasons, 21 episodes, 17 hours left. At your pace, done by 24 January." Continue Watching cards on the television say "44 min left". The pace comes from a small book the device keeps for each profile. It says nothing in its first week.
- Previously on. Come back to a series after three weeks or more and the last three episodes you watched are shown first, with their plots. "Skip this next time" turns it off. It never comes up when an episode starts by itself.
- Is the season all there? A season with a hole in its numbering says so: "Episode 6 is missing". Turn on "Check seasons against TVmaze" and each season says how many of its aired episodes you have, such as "11 of 13". Off until you turn it on. It sends the series' IMDb number to TVmaze and nothing else.
- Four new settings under Title pages (television) and Cards and title pages (phone and tablet): Episode scores, Time left, Previously on, all on, and Check seasons against TVmaze, off.

Title pages (television, phone and tablet)
- Cast ages. Each person in the cast says how old they were in the film and how old they are now: "34 here, 61 now". For someone who has died, the year and the age.
- You saw them in. Pause, open the people on screen, and the app names other titles you have watched them in.
- Verdict. A title page carries one earned word such as Acclaimed, Crowd-pleaser or Cult classic. The rules are fixed and written down, and the chip tells you why. "Hidden gem" needs the vote counts of your own MDBList key.
- Ribbons. Series posters say "New episode", "Returns 12 Jan", "Ended" or "Cancelled". Silo has no field for a final season, so there is no ribbon for one.
- Academy Awards. A film's page says what it won and was nominated for, with a laurel on the people who won for it. Films has two new shelves: Oscar winners on your shelf, and Nominated for Best Picture. The table comes with the app, counted up to the 2026 ceremony. No outside service is asked.
- Film barcode. The pause card and a film's page show the film's colours from first scene to last as one strip. The device makes it from the seek pictures the first time the film plays. Not on iPhone or iPad yet.
- Content warnings. Enter your own free Does the Dog Die key in Settings, Content warnings, tick the topics you care about, and a title's page says "Warnings: 2". Open the line to read them, once more for the votes. Off until you enter a key. Powered by DoesTheDogDie.com.
- Four new settings, all on: Ages in the cast, Verdict on title pages, Awards on title pages, Ribbons on posters.

Player
- Moments. Save the place you are at, and find it again as a tick on the time bar, on the title's page and under Moments in the Lounge. Moments stay on the device they were saved on.
- A way back after a jump. After a jump of more than 30 seconds, "Back to 41:07" stays for 8 seconds and takes you back with one press.
- Find a line. Type a few letters of something said and jump to two seconds before it. Lines still to come stay hidden until you ask for them. Needs text subtitles. On Fire TV and Android.
- Skip buttons for more episodes. Where your server marks no intro or credits, the app asks TheIntroDB, a free community list. Off until you turn it on: the title's TMDB number, season, episode and length go to theintrodb.org. Your server's own marks always win.
- House lights. Lamps dim when a film starts, come up halfway on pause and return at the credits, through your own Home Assistant (a webhook) or a Philips Hue bridge on your home network. Off until you set it up. The title of what you watch is sent only if you switch that on, and never for Incognito viewing.
- Listen. On Android phones and tablets, "Listen" in the player darkens the picture and keeps the sound playing with the screen locked, with play, pause and 15-second buttons on the lock screen and in the notification.

The Lounge
- Cinema Passport. A map of the world. Finish a film and its country lights up. Three episodes of a series do it too. See how many of 195 countries you have been to, open the films from any of them, and find films from countries you have not visited yet.
- Seen it? A deck of the best known films in your library which you have not marked. Right for seen, left for not for me, up for My List, down to skip. Thirty cards a sitting, and the last card comes back with one press. A film marked here gets a History line dated today, and a linked watch service hears of it like any other mark.
- Poster Duels. Two films you have watched: which was better? After twenty duels your answers become "Your top 50", which keeps growing. Series join in with "Series in Poster Duels" in Settings, off at first. The ranking stays on the device, for each profile.
- Weekly quests. Three small challenges each week, drawn from what your server holds, the same for everyone at home. Finish all three for the week's stamp. No reminders. Kids profiles get quests of their own.
- On this day. A Home row, and a Lounge page with more: the films and series which came out on today's date in earlier years, and what you watched a year ago today. Switch it off or move it like any other Home row. Its place is kept on the device.
- Six Degrees. Pick two actors and the app finds the shortest chain of titles on your server which links them. A new puzzle every day on the Lounge door. A search asks the server 120 questions at most and keeps the answers on the device.

Changed
- The Year review, the badges and the count on the Lounge door no longer count titles marked as watched by hand. They count what was played.
- Television: the Lounge's row of doors is long now. The door in focus stands whole inside the page's margins, and the doors gone by fade out before the side rail.
- Television: the Home rows page says that On this day keeps its place on the TV, since the server does not store this row.

Fixed
- Phones and tablets: scrolling back up in Settings no longer makes the list jump. The quick choices at the top asked the server anew each time they came back, and Autoplay and Subtitles arrived late and pushed every line below them down.
- The next episode's index, read during the credits: on a file with its index at the far end the reading now stops once the index is in. Before, it went on into the episode until it was closed, and fetched up to some hundred kilobytes for nothing.

Not in this release
- iPhone and iPad: no Listen, no Find a line, no ticks for moments on the time bar, no way-back chip, no film barcode.
- Moments and the duel ranking do not travel between devices: Silo's roaming settings take no keys of an app's own.

Tests
- The demo library's history lies in December 2026. Tests which follow the calendar now pin the day, so a new year does not empty their pages.
- A phone test asks the listen mode callback what a connecting headset may do, the way the media library asks.
- A phone test scrolls Settings away and back in small steps and measures each step.
- The test of that reading counts the questions put to the server: two, and the same bytes on every run. It used to allow a quarter of the film, and a slow machine read more.
- The accessibility checks on the emulator first fault a button made to be faulted. Their old proof of having run was four remarks on pale text at the edge of one screen, and a run without those read as a run without checks.

## 0.57.1

Television
- A press of the remote costs the app less. Each press on Home made the app build the whole side menu again on every frame while the colours changed. Buttons and rows had a smaller version of the same fault. A step along a row now builds about a quarter of what it did, opening the side menu a small part of it. Nothing looks different.
- A test counts what one press builds, so this cannot come back unseen.
- Signing in with a code: when a code led nowhere, the reason stands on the page while the next code is on its way. Before, it showed only once that code had come.

## 0.57.0

Television, phone and tablet
- The next episode starts sooner. While its card counts down, the app opens its stream and reads its index beside the end of the episode on screen. It does so only for an episode which starts by itself, from its beginning, with enough of the running one in hand and no other screen of the account playing. It takes the second of the account's streams for those seconds and gives it back when you leave, dismiss the card or choose something else.
- Posters and preview pictures wait while a film has run dry, six seconds at most, so the film has the whole line. Pictures also have their own places in the queue: before, a page of posters shared five requests with the film.
- Wi-Fi stays awake while a film plays.

Television
- The player's page was one method too large for Fire OS 7 to compile. It is in parts now, and each compiles. CI checks the size of every method.

Phone and tablet
- Settings has a Speed page: app start, movement, Play to picture, the time between episodes, your connection and memory, each with a verdict. The numbers stay on the device. The iPhone and iPad app does not measure yet, and opens the next episode the usual way.

## 0.56.0

Television, phone and tablet
- Home has a "Providers" row: the streaming services and channels your server holds titles from, as logo tiles.
- A tile turns the app into that provider. The page opens under a curtain in the provider's colour with its logo, then wears its colours. Films and series share the rows: what you are watching, new on your server, the ten best by IMDb score, new episodes, then genres. Series and Films at the top open all of either kind.
- A title opened from there keeps the provider's colours. Back returns to Home and to your own look.
- Films stand with the service of the studio which made them: Disney, Pixar, Marvel, Lucasfilm and 20th Century on Disney+, Warner Bros. and DC on HBO, Universal, DreamWorks and Illumination on Peacock, Paramount on Paramount+.
- Every channel and service now shows its official logo, on its tile and on its page. BBC, ITV, RTÉ, Virgin Media, TLC, CBC, ZDF, RTL and fifteen more had their name in type until now. Where a group has no logo of its own on TMDB, the tile carries the mark of its streaming service or main channel.
- Apple TV carries its present logo, without the plus.
- With foreign titles kept apart, a provider's page has them in one row at its foot.
- Settings, Home screen, "Providers on Home" takes the row away. Kids mode does not show it.

## 0.55.0

Television, phone and tablet
- Scores from MDBList on title pages, with the viewer's own free key: IMDb, Rotten Tomatoes critics and audience, Metacritic critics and users, Letterboxd, Roger Ebert, Trakt, TMDB, MyAnimeList and AniList. Settings, "More scores", holds the key and says which of them show. Where MDBList has no score of AniList's for a Japanese title, the app asks AniList itself.
- A key is tried before it is kept. A title is asked for when its page opens, and its scores are kept for a week. After the day's last request the app waits until MDBList allows more.
- Fire TV takes the key from a phone, encrypted on the home network, or from the remote.
- "Combine scores" in the filters of Films, Series and every other list: a range from and to for any score, such as Rotten Tomatoes critics from 70% to 85%, joined with "and" and "or". The page says the rules in words, and each poster shows the score which let it in.
- Lists sort by any of the eleven scores, highest or lowest first. Titles without that score come last.
- Without a key the ranges, "and" and "or" work with the scores your server keeps: IMDb, TMDB and both of Rotten Tomatoes. The others ask for the key.
- A list judged by MDBList's scores asks for up to 100 titles in one request. A first sort of a whole library reads all of it and shows how far it is.
- Without a key nothing is asked of MDBList. A child's profile never asks.

Television
- Home rows of your own take the same score rules, and "Top rated on" any of the scores.
- A long list of choices opens at the chosen one, with the ones above it in view.

## 0.54.0

Television
- A film's index, the list of where each second stands in the file, stays on the Fire TV once it has been read: up to 3 MB a film and 100 MB in all, and the films not opened for longest go first. A return to a film then asks the server for the film itself and nothing else. A film played without saving to history leaves no index.
- Many files list every subtitle line in that index. The app takes those entries out before the player reads it, on a first start too.
- The sound track is chosen as soon as the player knows the tracks. Before, the player opened the first track of the file, then changed to the right one.
- When your connection is too slow for the best file and a lighter one of the same film is there, the app asks once which one plays, and keeps to the answer. "When the line is too slow" in Settings, under Playback, changes it. A version picked by hand always wins. The Version list says which files need a faster connection.
- A Fire TV with memory to spare holds up to 200 MB of film in place of 137 MB. A light film is held up to two minutes ahead in place of 50 seconds.

Phone and tablet
- The Android app keeps the index of a film, takes the subtitle entries out and chooses the sound track in the same way. With memory to spare it holds more film too.
- iPhone and iPad: a stream which stops for twelve seconds is opened again at the same second by the app. If the new one stops as well, the app asks, as before.

## 0.53.0

Television
- A page opens in one order: the picture travels, its words follow, and the rows under them are built once the picture is in place. Before, the whole page was built while the picture moved. Press a key and the rows are there at once.
- Answers from the server wait until a page is in place, at most as long as the picture travels.
- Less is drawn while a page changes: the sky stands still, layers over the whole screen are gone or are drawn once, and shades change without building the page again.
- An update hands the system the list of code to compile ahead, on Android 9 to 11 (Fire OS 7 and 8). Until now only an installation through a store did that. The version you have now does the next update, so this starts with the update after this one.
- New under "Speed on this Fire TV": whether the app is compiled, and "Compile now", which installs the app over itself with that list. Sign-in and settings stay.
- Fixed: Back to Home went to another row when that row held the same film. Silo's own rows were missing from Home for a moment after Back.
- Fixed: on a TV just switched on, the install window opened late and a Cancel stayed unheard. The system's answers about an update now go ahead of its background messages.
- The update page has a button at every moment: "Stop the download" while it downloads, "Close" while the system installs.
- Fixed: Back from a film in "More like this", or from an episode, put focus on Play. It is on the card you left again.

Phone and tablet
- The Android app carries a list of code to compile ahead too. The system reads it when it installs the app through a store, or later by itself.

## 0.52.0

Television
- A film's index is read in larger pieces, so the app's own counting no longer happens at every few bytes. In a test on a computer the index took a fifth to a tenth of the time. How much a Fire TV gains is not measured yet.
- Fifteen seconds behind the picture stay in memory, so a jump back of ten seconds needs nothing from the server. Films over about 40 Mbps keep that memory for what comes next.
- After a stop on a line with less than 30% to spare, the film plays on with five seconds in hand in place of two. The same after a second stop within two minutes.
- A connection which goes silent under a film sent as it is gets replaced after six seconds, from the same place. Before, that took longer.
- The title page reads what the player asks for first, so Play skips that wait.
- "Test connection speed" also tries two connections at once, and says whether one connection or the line itself is the limit.
- "Speed on this Fire TV" names the slowest page and the part of the work which makes frames late.
- The playback log says how each stream was opened: the kind of connection, how long it took, and what each request brought.

Phone and tablet
- The player fits its buffer to the memory of the device and to the film, and has the same rules after a stop and for a silent connection as the television.
- Devices with memory to spare keep eleven seconds behind the picture.
- The title page reads ahead for Play. This one is on iPhone and iPad too.

## 0.51.1

- Fixed: on a Fire TV with Fire OS 7, an update inside the app ended with "The download isn't signed with the app's key", although the file was right. Android 9 and 10 name the key of a file only when they are asked in the old way too. These Fire TVs need the Downloader app one last time, for this version.
- Fixed: long release notes pushed the message and the buttons off the update page. The notes now take only the room that is left, one sentence for each point, without the part on phones.
- The emulator test of an update now goes through the whole of it: the download, its size, its checksum and its key. It started after those checks before, which is why the first fault went unseen.

## 0.51.0

Television
- Another profile opens on its own Home, with something in focus. From the profile's page the app stayed on the page of the profile before, with nothing to press until Back.
- A page that loads slowly takes the focus as soon as it is there.
- The profile's row in the side menu is the name, with the unread count beside it. Coming Up and the Lounge stay behind it.
- Search keeps the first result at the top, beside the keys, after every letter.

Phone and tablet
- The player has fewer buttons and one clear order. Beside the film: sound and subtitles, episodes, next, and a More button for the rest. Every line behind More says what it is set to. A film shows its chapters in place of Next.
- Play and the two jumps stand on the film without dark discs. Held upright, play is the one filled button, and four marks stand in one even row under it on every phone and tablet.
- The small window and the lock are plain marks at the top. A sleep timer or a changed speed comes out from behind More and shows itself.
- Web subtitles stay clear of the buttons, and the height you choose for subtitles now moves them. Before, they lay at the foot of the picture whatever you chose.
- The marks under Play on a title page stand centred over their words.
- Search: the best answer stays right under the field when box sets or people come in later.

## 0.50.0

A redesign of the television, phone and tablet apps, judged screen by screen against Netflix, Apple TV and Prime Video and then against a perfect ten. The rounds and their scores are in [docs/design-scores.md](docs/design-scores.md).

Looks
- Six looks for grown-ups: Aurora, Daylight, Picture House, Noir, Neon and Classic. Settings, Look shows each as a door with a film in it.
- Five places for children: Bedtime, Deep Sea, Outer Space, Jungle and Sweet Shop. A child picks one, and every kids page lives in it.
- Four looks for children of eight to twelve: On Stage, Match Day, Level Up and Hero City. Older kids sees these in place of the five for small children, with sharper cards, grown-up letters and its own words. Its Home adds rows for anime, superheroes, music, football and sport.
- Every look except Classic stands before a painted picture made for it, wide for a television or a tablet and upright for a phone. A child's Home opens on it. Rows of films lie over a darker one.
- Daylight is built anew: warm paper, light through a window, one ember for the main button. Classic is black, red and square.
- Twelve drawn faces for a profile, from a singer to a dragon. Settings, Your picture, or a tap on the face in kids mode. The choice stays on the device.
- One family of letters, one set of icons, six sizes, three corners and one ruler for space on every device. Tests hold every page to them.

Television
- Home, the title page and the player show one line of facts and one main button. Scores, cast and sound stand one step further down.
- The Next episode button is one press away in the player. The sleep timer, larger subtitles and their timing stand beside the film, with the film in view.
- Menu always opens a menu. After a mark, a removal or a cleared list, Undo is its first line. Once its words have left the screen, another title's menu opens on Play again, with that Undo under it and the title's name on it. Taking back a watched mark brings back each episode's own mark and the place you reached.
- While a film plays, OK pauses it. Only Skip intro takes OK. Skip recap, Skip credits and "Back to" wait one press Up away and carry a small Up key.
- Menu on a film's page, then OK, marks it as watched. Menu in the side menu switches the profile.
- Search opens empty on a fresh visit. Back from a result keeps your word and your place.
- Continue watching stands as one row when films or series would fill only a corner of theirs.
- My List stands in the side menu right after Series.
- A paused film shows where it stands and when it would end.
- Back lands on the card you left, on every page.
- Search forgives a slip: a misspelled name offers "Did you mean". It says a name is not there only after films, people and box sets have all answered.
- Settings has its own search, and the first page holds what people change.
- After a jump of a minute or more, "Back to" the place you left waits one press Up for eight seconds. Start over offers the same.
- A film opens over the page you were on, also from Daylight, and Back brings the page up under the same picture. On a slower Fire TV the film fades out over the page.
- Cards at rest carry a small dot in place of a badge. The words come with the focus.
- A row which leaves the top of the screen fades before it meets the words of the hero.
- "Ask who's watching" at the door: at every start, after a break, or never. A profile's PIN is asked again after each cold start.
- A child no longer leaves Kids mode by any way we know of: Switch profile, Sign out, a failed page, an ended sign-in, the choice of servers, update prompts and links all wait behind the grown-ups' PIN or sum. The television offers a PIN once, when a child's profile first opens.
- Shuffle no longer picks for a child. The app checks every title that starts in Kids mode, whatever button started it, and every title shown from a collection.
- Simple mode keeps its PIN on every way out. An ended sign-in asks for a grown-up, a film shows no cast there, and no page besides Home and the film opens.
- The light round a card in focus stays outside its edge, on every page. A network's or studio's tile shows its whole name and its count, also with the largest letters.

Phone and tablet
- Kids mode, with the same places as on the television. A PIN or the device's own screen lock keeps the ways out: Switch profile, Settings and Exit. Wrong guesses wait longer each time, also after a restart. Downloads keep to the child's age too. With neither PIN nor screen lock, your Silo password opens the door. The app says so before Kids mode begins. A child sees why a download is not ready yet, and may call off one of its own.
- A menu on every card, Undo after every removal, pages that follow your finger, and Back to where you were.
- Play stands after three lines on a title page, and Continue Watching shows on the first screen of Home.
- The player holds the episode list, chapters, a sleep timer, subtitle size and timing, and quality. Held upright, a phone shows a second row of tools where it has the height, and keeps them behind More where it has not. A quality you pick holds for that film or series, or for all of them if you say so.
- The picture, the facts and Play travel from Home's big picture to the title page. In Movie Night a quick second tap brings the next pair at once.
- On Android a film which lost its connection waits and goes on by itself once the network is back.
- Ready to watch: downloads which play on the spot stand in a row on Home, in Kids mode and Simple mode too.
- Mark or download a season or a whole series in one step. The series page has a Download button with the word on it. "All before this" marks the earlier seasons too.
- Forgot the grown-ups' PIN? The screen lock or your Silo password leads straight to a new one. Nobody is signed out and no download is lost.
- After a jump, a countdown or the next episode, a pill leads back to where you were.
- On Android, "Are you still watching?" after three episodes nobody touched. Settings changes the count or turns it off. The iPhone app does not ask yet.
- In Kids mode and Simple mode no error page, ended sign-in, link or notice leads to another server, to Sign out or to Settings. All of them wait behind the grown-ups' door. Downloading a whole season asks there too.
- "Set a PIN before you hand it over": Cancel now changes nothing. Kids mode starts with a PIN, or once you pick "Go on without a PIN".
- The grown-ups' door takes a password only from your fingers. A password kept on the device no longer fills itself in there.
- In Kids mode the big Play starts the film or the next episode.
- Kids mode keeps its own recent searches, and its search offers only genres with something to show.
- The subtitle switch starts with your own language and with full subtitles.
- On a phone on its side a card's menu opens with its actions in view.
- A tablet held upright shows the film's name clear of the tabs, and each episode on a line of its own.
- My List has a fixed place at the head of Home. Three dots beside a card's words open its menu. On a tablet, Settings stands at the foot of the side rail.
- Films and series in other languages stand in International. Settings, Home screen puts them among all titles if you prefer. The app no longer calls a title foreign when nothing is known about its language or country, on the television too.
- Sound and subtitle languages: more than 70, the ones in use first, with a search field.
- Every row on Home has a button that takes it to the top.
- With large text, results are rows, titles take a second line and every tab stays in reach.
- Tablets have a side rail, two panes and rows made for their width.
- You add, change and remove servers in Settings.

All apps
- Fixed: the app could close by itself when you left a page at the moment its answer arrived. 0.49.0 has this fault, on Fire TV and on Android phones and tablets.
- Fire TV: an update no longer stops without a word after the download. The app now gets an answer from the system's installer and shows it: closed, blocked, no space, or no window at all. A Fire TV on which the window does not open gets a second way in by itself. The download is kept, so trying again goes straight to the install.
- Fire TV: press Up while a film or an episode plays to see its chapters along the foot of the picture. The film plays on above them. Left and Right move along, OK jumps, Down or Back gives the whole picture back, and so does 15 seconds without a key. A file without chapters gets even steps, each with the picture at that time where your server makes preview pictures.
- Continue on Films and Series lists what you watched last first, on every device. Films stood in the order of how much of them was behind you. A series counts from the first episode you started, also one you have not finished yet. Continue Watching on the Films page follows the same order.
- Continue Watching on Home keeps the next episode of a show you watched yesterday near the front. The app moved every next episode behind the titles you had stopped part way.

## 0.49.0

A calmer answer to a lost connection, on every device, and a better title page on phones. Downloads on the iPhone and iPad app, which is in testing and not part of a release.

- Keep a film, an episode or a whole season on an iPhone or iPad and watch with no connection. The Downloads page, the quality choice, Wi-Fi only and the storage settings are those of the Android app. iOS itself moves the files, so a download goes on with the app out of sight or closed by the system. A film comes over in pieces, and a pause or a lost connection costs the piece under way, not the film.
- Two rules of iOS: swiping the app away stops its downloads until you open it again, and a file your server has to make first needs the app opened once it is ready. iOS takes a look by itself now and then, at a time of its choosing.
- The iPhone and iPad player shows the subtitle files kept with a download, SRT, WebVTT and ASS. Tap the picture, then Subtitles. Skips, the next episode and your place work offline, as on Android.
- A download in a kind of file the device does not open, such as MKV on an iPhone, is refused before it starts.
- On a phone, a title's page sets the name over the foot of the picture. The posters below show without a scroll, and with large text the Play button does. A score with no room on a small phone is left out, where it left a green line.
- One lost connection no longer brings up "Can't reach your server". The app asks a second time before it says so.

## 0.48.0

Downloads and a new player on the Android phone and tablet app. On the Fire TV, Intermission starts Off.

- The Android phone and tablet player has its own controls in the app's look, in place of Media3's stock bar. Title, episode and end time at the top. Play and the two jumps in the middle, where both thumbs reach, larger on a tablet. The time bar below, then Sound and subtitles, Speed and Next episode, with the picture's size in the corner. The jumps stay while the stream loads, so quick taps add up. The controls hide after four seconds of play and stay while a screen reader runs.
- Picture size on phone, tablet, iPhone and iPad: Fit shows the whole picture, Fill covers the screen and trims the edges. On Android, tap Fill screen or pinch while you watch, and your choice stays. Settings, Playback, Picture size sets it on every device. A double tap on the left or right third of the picture jumps back or forward.
- Subtitles on the Android phone and tablet player keep clear of the controls, and Fill no longer cuts them off.
- On an Android phone in light mode, the clock and battery icons are light on the app's dark sky. They were dark, and hard to read.
- Downloads on the Android phone and tablet app: keep a film, an episode or a whole season on the device and watch with no connection. A film asks for the quality first and shows each size. Downloads go on with the app out of sight, with progress and a Pause button in a notification, and pick up from the last byte after a lost connection. Each one that waits says why: Wi-Fi, space, your server. Where your server makes smaller copies, 5 Mbps at 1080p is the first choice; else the file comes as it is, and the app says so before it starts when this device has no way to play it.
- A Downloads page, on the tablet's side rail and under You on a phone: films, and series with their episodes, with sizes and the free space, and Edit to delete several. Opened with no connection, the app starts there. Subtitles, skips, chapters and the next episode work offline, and the place you reached goes to your server once you are connected. A download plays from the device at home too, so it takes none of your account's streams.
- Settings, Playback, Downloads: quality, Wi-Fi only (on at first), delete after watching (off at first), storage, and Delete all. Downloads belong to one profile. Signing out deletes them, after a question. The person who runs your server switches downloads on; without that, no button shows.
- Chapters in the Android phone and tablet player: a list, opened at the chapter you are in.
- French, German, Dutch and 17 other languages are known by both of their three-letter codes. A film whose French track is marked "fre" now counts as French.
- Intermission on the Fire TV starts Off. Turn it on in Settings, Playback, Intermission.
- The Fire TV app opened on a phone or tablet says it is the TV version and offers the phone app: one tap downloads it, and once it is installed the same button opens it. "Keep the TV version" closes the message for good. A television never shows it.

## 0.47.1

The Android phone and tablet app, the iPhone and iPad app in testing, and the Silo client shared by all of them. The Fire TV app works as before.

- Each release now carries the Android phone and tablet app too, as a file ending in `_phone.apk`, with its checksum, signed with the same key as the Fire TV app. It takes the Fire TV app's version number, so a new release installs over an old one. The Fire TV updater takes only the Fire TV file.
- The Silo client in `silo/` is Kotlin Multiplatform: one code base for the Fire TV, phones, tablets, iPhone and iPad. The Fire TV app works as before.
- A first phone and tablet app for Android, in early testing: sign-in, profiles, Home, Films, Series, Search, title pages with seasons and episodes, and a player with the FFmpeg sound decoder. Phones get a bottom bar, tablets a side rail.
- A first iPhone and iPad app, version 0.1.0, in early testing: the same screens, with Apple's own player. Files in MP4, MOV and HLS play as they are; the server repackages MKV and converts TrueHD and DTS. CI builds it on a Mac and starts it on an iPhone and an iPad simulator.
- Phone, tablet, iPhone and iPad now look like the Fire TV app: its aurora sky, Inter and the marquee face, its cards (Top 10 numerals and marks, callouts, unwatched counts, scores), the demo library's drawn artwork, and its Home rules: the title in progress on the billboard, Continue Watching split into films and series, one Trending and one Recently Added row, Silo's For You rows, foreign titles kept apart. The iPhone app has the TV's mark as its icon. The fifth tab is now You.
- Films and Series on phone, tablet, iPhone and iPad now match the Fire TV pages: the tab strip (Home, All, Continue, For you, Best of, Sagas or Networks), a billboard, Genres and Decades strips, Networks, Studios, Directors and Sagas as tiles, sort and filter chips on every grid, and each saga as a winding road. Tablets gain International and My List on the side rail. Phones reach both from You.
- Kids and Categories on phone, tablet, iPhone and iPad, as on the Fire TV. Kids has Films and Series, Animated and Live action, studio and channel tiles, Genres, Decades, Characters and Worlds, Ages and Languages. Categories holds libraries, studios or networks, awards, the best of each year, Netflix-style categories and every list, each with its own sorts. Tablets gain Kids on the side rail. Tapping Films or Series again returns the page to its Home tab.
- The You page on phone, tablet, iPhone and iPad follows the Fire TV's: a greeting, then doors to switch profile, Notifications with the unread count, Coming Up with the next date, and History. Coming Up shows the next 30 days a row per day. Notifications mark read, mark all as read and stop a series' alerts. My List gains Watched and Hidden: hold a poster to remove it from your history or bring it back to your recommendations. The tablet rail marks unread notifications with a dot.
- The title page on phone, tablet, iPhone and iPad follows the Fire TV's: title art, scores, tagline, the plot behind More, the cast's faces, then Play, Play from the start, Trailer, My List, Rate with three thumbs, and More for incognito, version and Not interested. Sections: Episodes with season marks, More Like This, Box Set, Cast & Crew, Collections, Trailers & More and Details. Tap a face for the person's page with their titles on your server. On a landscape tablet the words sit over the picture, so Play shows without a scroll.
- The Lounge on phone, tablet, iPhone and iPad, as on the Fire TV: Sagas, Directors, Actors, Channels, Movie Night, Quiz Night, Blind Ticket, Time Machine, the Advent Calendar in December, Your Year, Badges and Can't Decide?. Tablets gain the Lounge on the side rail. Phones reach it from You. Quiz bests and Advent doors stay on the device.
- Search and requests on phone, tablet, iPhone and iPad, as on the Fire TV. With nothing typed, Search shows recent searches, top picks, genres and titles the server can fetch. Typed, it groups titles, box sets, people, genres and titles not on the server. Tap one of those to request it, pick a series' seasons, cancel a request, follow someone else's, or save it to My List. My List gains Collections, Requests and Not on server. A series with seasons missing offers Get missing seasons under More.
- Settings on phone, tablet, iPhone and iPad, as on the Fire TV. You opens Settings, with the TV's sections: Playback, Language & Subtitles, Your Devices, Navigation & Cards, Title Pages, Home Screen, Libraries, Personalize, Notifications, Account, Signed-in sessions and About. A tablet shows the list and the page side by side. Choices Silo keeps follow the profile to every device. The look, the score on cards, hidden film plots, the next episode countdown and the resume rewind stay on this device. Title pages blur stills and hide plots of episodes ahead of you when the profile asks. The Back arrow on every page now draws in white.
- The phone, tablet, iPhone and iPad players skip like the Fire TV. A Skip Intro, Skip Recap or Skip Credits button shows over each marked range. A range the profile skips by itself shows a pill with a way back. Next Up opens at the end credits or at the profile's Next Up time, and counts down to the next episode as this device asks. A resume starts a few seconds early. On Android, the back and forward buttons use the profile's intervals.
- Profile names on the profile picker draw in white on phone, tablet, iPhone and iPad. Text on the sky no longer falls back to black. CI now walks the demo library on an iPhone and an iPad simulator and saves a screenshot at each step.
- Phone, tablet, iPhone and iPad hold up at large text and in split screen. The You doors drop to fewer per row so their names fit. Bar and rail labels grow with the system text size up to 1.3 times, and the rail widens with them. Settings shows two panes from 840dp, so a tablet split in half gets the list. A request's status reads clear of the title printed on its poster.
- The Android phone and tablet player no longer stops the app when you leave a playing episode. Leaving read the play position off the main thread, which Media3 refuses.
- New tests: the phone app plays two episodes against a stand-in Silo server on an Android emulator and an iPhone simulator, with recap, intro and next-episode checks and the server's own record of each stream. A random-tap run hits the Android app 2,500 times. Five screen sizes and text sizes walk the main screens on every build.
- The Android phone and tablet player keeps the version you picked, incognito, shuffle and channel. It used to pass on only the title and start time, so a picked version and incognito were lost.
- Try again on the phone, tablet, iPhone and iPad player reopens the episode on screen where you were. After Next Up it used to reopen the first episode.
- A stream that stops loading for 12 seconds brings up a prompt on phone, tablet, iPhone and iPad: Try again reopens it where you are.
- The iPhone and iPad player keeps working after a failed stream. Before, a failure ended its clock, so Try again played without marks, reports or Next Up.
- The iPhone and iPad player pauses and tells Silo where you stopped when you leave the app.
- The Skip button and the skipped-recap pill on the Android phone and tablet player stay at one height, above the time bar. They used to drop as the controls hid, so a tap meant for them could land on the bar and jump the film.
- A wrong password on phone, tablet, iPhone and iPad now says "That username and password don't match." It used to say your sign-in had ended.
- New tests against the stand-in Silo server on an Android emulator and an iPhone simulator: resume, a picked version, incognito, sound and subtitle tracks, a stalled stream, the stream limit, an expired login, a wrong password, an unreachable server, a profile PIN, a flaky server, HLS, HEVC, rotation, and leaving and coming back mid-episode. The player test also runs on a tablet screen and an iPad. Accessibility checks walk the main screens on Android and iOS, and every tappable item must have a label and a 48dp target.
- The Films and Series tab strip on phone, tablet, iPhone and iPad wraps onto a second line when the tabs do not fit, and each tab is 44pt tall. On a phone the last tab used to sit half off the screen, too small to tap.
- Mark all of a season on the title page is now a 44pt tall target. It was the height of its caption.
- Leaving the app mid-episode on phone, tablet, iPhone and iPad gives the stream back to Silo at once, so it no longer counts against your stream limit while you are away. Coming back reopens the episode paused at the same second, with the same sound and subtitle languages. On Android this holds even after the system ends the app in the background, and Back from the player then returns to the page you came from, not to Home.
- New tests: the iPhone player offers the file's sound and subtitle tracks and switches between them, and an Android test ends the app's process mid-episode and checks the app comes back paused at the same place.

## 0.47.0

Home, Films and Series put the good stuff first. A new International page on the side menu. An update prompt with the Downloader code, and typing on your phone on Search. See docs/release-notes/v0.47.0.md.

- Home: Continue Watching Films and Continue Watching Series as two rows, then one Trending row and one Recently Added row. All films and All series buttons sit under the big picture, which shows the title you watched last.
- Films and Series open on Continue Watching, Recently Added and Newest Releases (New Episodes and Just Aired on Series), then Networks, Decades, Studios, Directors and Sagas as strips of tiles. Rows of single makers are gone from the page.
- An "All films" or "All series" button sits next to the Genres strip.
- The tab strip is Home, All, Continue, For you, Best of, then Sagas on Films and Networks on Series.
- Best of works with IMDb scores alone, and falls back to TMDB scores when the server holds no IMDb ones.
- A studio or network tile opens its own page: Recently added, Newest releases or New episodes, Best rated, and a button to all its titles.
- International on the side menu: Films and Series, every title not in English, newest added first.
- A new version brings up a prompt with the Downloader code, checked every 4 hours.
- Search: Type on your phone shows a QR code. Your phone opens a page on the same Wi-Fi and its typing fills the search box.
- The subtitle list says when the server has no subtitle search, and who switches it on.

## 0.46.2

Fixes from the 0.46.1 retest of the release-candidate check, Part B. See docs/release-notes/v0.46.2.md.

- Night mode stays off a surround bitstream to the receiver. On a Cube it broke the sound to 2 channels.
- Picture subtitles show as they stream in, a second at a time, not after the whole stretch.
- Back on Home: the "Press Back again" ask stands for 8 s, and any other key ends it.
- The film stays paused when the Fire TV wakes after a long time away. A play from outside the app is held back for 10 s.
- Every row of the version list carries a size, worked out from the bitrate when the server sends none.
- A text subtitle which comes back empty is asked for once more.

## 0.46.1

Fixes from the release-candidate check, Part B, on two Fire TV Cubes. See docs/release-notes/v0.46.1.md.

- Play after a long pause opens the connection again at once. A 70 s pause took 25 s to a picture before.
- Picture subtitles on 4K films: shorter stretches after a slow answer, pictures kept from a request cut off by the clock, and about 16 minutes of asking while the server copies the track.
- "Who's watching?" holds focus as it opens, so Back works at once.
- Back from the profile's page returns to the title or list page it was opened from.
- The title page facts row follows the version Play starts.
- A new season starts at its first episodes, not at the last season's scroll place.
- Plain words for "Client dv8 base layer" in the stream panel. "Decode lossless sound" says Off gives stereo from the server.

## 0.46.0

Films and Series get a strip of tabs at the top, series posters show how many episodes you have not watched, and a series page marks the whole series in one press. See docs/release-notes/v0.46.0.md.

Tabs across Films and Series
- One strip at the top of each page: Home, Continue, Upcoming, For you, Best of, Unwatched, My List, All, then Genres and the other ways in (Networks on Series, Studios, Directors, Actors and Best Picture on Films, Categories on both).
- Home is the rows as before. The next seven open under the strip, so one press moves between them. Back returns to Home.
- Continue: series you have watched an episode of and not finished, last watched first. Films you stopped part way.
- Upcoming: the next 30 days of new episodes, or of film releases, for that page only.
- For you: your taste's top picks. Best of: the best-of-all-time score floors. Unwatched: newest first.
- Kids mode keeps its short strip: no Categories, Studios or people.

Unwatched episodes on series posters
- A green disc in the top corner with the number of episodes not yet watched, on every series not finished, started or not.

Mark a whole series
- A Mark watched button on every series page, beside My List. It asks first, then marks every episode. Single episodes keep their own marks in the episode list.

Foreign-language titles stay out
- A title with no language on record now counts as English only when it comes from the US, the UK, Ireland, Canada, Australia or New Zealand. Before, any title with the language missing stayed in the English lists, foreign series included.
- A title with neither a language nor a country on record now leaves the English lists.

Dolby: the cause found
- The 0.45.4 run on a Cube: with the TV asleep, Android routes no sound to HDMI, and Dolby Digital decodes to two channels. With the TV on, the same track goes to the receiver as 6 channels. Dolby Digital+ too. The stereo runs of 0.45.2 and 0.45.3 were taken with the TV asleep. No app fault.
- The 0.45.4 report line never printed: it read the player's sound settings one line before the player existed. Fixed, and a report which fails now says so.
- The stream panel's Audio row said "decoded by the app" for Dolby sent to the receiver. It now says "sent to the receiver".

## 0.45.4

The 0.45.3 run on two Fire TV Cubes: Dolby Digital still came out decoded to two channels. See docs/release-notes/v0.45.4.md.

The log says what the set reports
- 0.45.3 did not bring Dolby back as a bitstream. The repair in it was real, and it was not the cause.
- On Android 9 the player sends Dolby as a bitstream only when the Fire TV's own report of the HDMI socket allows it. A new log line at each start prints that report: plugged or not, channels at most, formats, the surround setting, and the verdict for Dolby Digital 5.1 and Dolby Digital+ 5.1.
- No change to how sound is played. The cause is not known yet. The new line names it on the next run.

Smaller
- A start which fails before a stream opens writes an `error` line to the log.
- On the "Can't play" screen one Back leaves, wherever focus sits.

## 0.45.3

0.45.2 cured the freeze after a jump and broke Dolby as a bitstream. See docs/release-notes/v0.45.3.md.

Dolby Digital goes to the receiver again
- In 0.45.2 the piece which makes a new sound output wait for the old one stood between the sound output and the player, and passed on only three of its twelve kinds of message. The player never heard which formats the set takes. A Dolby Digital 5.1 track was decoded on the device to two channels.
- All twelve are passed on now, and a test calls each one.
- The freeze fix itself held on the device: twelve jumps, the old output closed before the new one opened every time, no freeze.

## 0.45.2

The 0.45.1 run on two Fire TV Cubes named the cause of the freeze after a jump. See docs/release-notes/v0.45.2.md.

One sound output at a time
- After a jump inside the buffer, the new sound output opened 2 to 30 ms before the old one had closed. On one Cube this overlap left the new output dead, one jump in three, with 8 channels of decoded sound. Every jump where the old output closed first ran.
- The new output now waits until the old one has closed, and 100 ms more. The log says how long it waited.
- The recovery of 0.45.1 stays as a net. On the device it caught the freeze after 3.0 s and had the picture back 2.7 s later, on the file, with no error.

## 0.45.1

From the 0.45.0 run on a second Fire TV Cube. The 4K fix holds: three 4K HDR versions of one film played as files, and nine timed starts took 2.3 to 6.5 seconds. One fault. See docs/release-notes/v0.45.1.md.

A picture which freezes after a jump
- A jump forward in a 1080p film with DTS sound, decoded by the app, froze the picture, twice of twice. Film kept arriving, 9 and then 22 seconds of it in hand, and neither picture nor sound took any. Media3 gave up after ten seconds, and the app then went to the server for a stream it makes.
- The app now sees this after 3 seconds and starts the player again in place. The server is not asked. Two tries, then the old route.
- After a freeze which followed a jump, each further jump in that stream opens the decoders and the sound output anew.
- The cause is not known. The FFmpeg DTS decoder keeps its channel count across a jump, so the evidence points at the device's sound output after the flush. The log now says when the sound output opens, starts to move, runs dry, closes or reports an error.

## 0.45.0

A side-by-side run against Silo's own Android TV app, same Fire TV Cube, same account, same films. Their app played a 4K Dolby Vision file which ours was refused. The cause was one word in what the app tells the server. See docs/release-notes/v0.45.0.md.

4K HDR files play as files
- The app names HEVC's 10-bit profile the way Silo stores it, "main 10". It wrote "main10", and Silo compares the names letter for letter. No 10-bit HEVC file matched, so no 4K HDR file ever arrived as a file: Silo swapped in a lower version, or refused a pick with a reason which named the HDR format.

Sound
- On a receiver or sound bar which takes Dolby Digital, Silo converts lossless surround in a stream it makes. Where the file holds a Dolby surround track in the same language, the app now asks for that track and the file arrives as a file.

Sound, smaller
- The stream panel's Audio row no longer says "decoded by the app" for a Dolby Digital track played after a lossless one.

Starts
- The log names each request for the stream and how long the server took to answer. A retest of 0.44.1 showed sound ready after 7 seconds and the first picture after 29, with no data arriving in between.
- The log times each step of a start: the wait for the stream before, the title's details, the server check, the plan. The run measured 10 to 20 seconds before the first log line of a start, against 2 in Silo's app, and nothing said where the time went.

## 0.44.1

The retest of 0.44.0 on a Fire TV Cube. The files with lossless sound arrived as files, as 0.44.0 set out to do. The sound track which played was the wrong one. See docs/release-notes/v0.44.1.md.

The right sound track
- The track picked is the track played. With the app's decoder beside the Fire TV's own, the player lists a file's sound tracks decoder by decoder: the Dolby tracks first, the lossless ones last. The app counted in that list as if it were the file's order. "Track 2" was a commentary, and a pick of TrueHD in the panel played Dolby Digital. The app now puts the list back in the file's order before it counts.
- The log says what plays: `sound: decoder …` and `sound: playing audio/true-hd 8 ch, track 1 of 4 in the file`.

Smaller things from the same report
- A version picked by hand on a title page is kept while the app runs. Before, the pick was gone on the next visit to the page.
- When playback keeps stopping and Preferred quality is fixed, the app says once why and what to change. Before, it said nothing and lowered nothing.
- A subtitle kept for a jump back which the new stream does not show is logged as not shown.

## 0.44.0

Lossless sound is decoded by the app. A Fire TV has no decoder for Dolby TrueHD or DTS-HD, so a film with only such sound was remade by the server for every television without a receiver. See docs/release-notes/v0.44.0.md.

Lossless sound
- The app carries a sound decoder of its own: FFmpeg, sound only, in the build the Jellyfin project publishes. It plays Dolby TrueHD, DTS and DTS-HD, and ALAC. The device's own decoders and a receiver's bitstream come first, as before.
- The app tells Silo so, on a file sent as it is and on a copy of it. A film with lossless sound only now arrives as the file: it starts faster, jumps at once and holds one stream slot.
- A film with a Dolby Digital track beside the lossless one plays as it did. On a television or a sound bar the Dolby track plays. A receiver which takes 5.1 or 7.1 PCM hears the lossless track.
- A new setting, "Decode lossless sound", in Settings, Playback. On by default. Off hands such sound back to the server.
- When the app's decoder fails on a film, the app asks Silo for another route and leaves the decoder out of what it declares until you leave the player.
- The stream panel's Audio row says "decoded by the app" when it is. The diagnostics page lists what the decoder adds and how many PCM channels the output takes.
- A sound track picked in the panel on a file sent as it is now stays picked when the stream is opened again.

## 0.43.0

The retest of 0.42.0 on a Fire TV Cube. Its main claim, films play as the files they are, failed on the films it was written for. The causes were read in the server's code and in the player. Two were wrong declarations by the app, one a fault 0.42.0 brought in. See docs/release-notes/v0.43.0.md.

Films play as they are
- A file with 5.1 sound is sent as it is. The app told Silo "2 channels at most" whenever no receiver showed, and Silo converted every 5.1 film to stereo. The player mixes 5.1 down itself, so a file has no ceiling.
- A Dolby Vision file of profile 8 plays on a television without Dolby Vision, as HDR10 through the HEVC decoder. Before, the app declared no way to play it, and Silo swapped in a lower version without a word.
- The television and the receiver are read again at each start. Before, they were read once a run of the app: a television woken later stayed unknown.

The version you pick
- A file picked by hand is asked for as that file and no other. When Silo refuses, the app asks again with the choice left open, plays what Silo gives, and says why the pick did not play.
- When another file plays than the one asked for, the stream panel has a "Version" row which says so, and the log's `start:` line names both.
- Two files which read alike in the Version list are told apart by size.
- A new setting, "Default version", per Fire TV: Best this television plays (the default), 1080p at most, or Smallest file. A bedroom set on weak Wi-Fi and a living room set on cable no longer share one choice.

The player
- The Audio & Subtitles panel lists the tracks of the file which plays, and a row always takes the focus. In 0.42.0 the panel of a swapped file took none and no key did anything.
- A player which stops answering is named as such, with "Restart the app" as the first button. Before, the screen blamed the server.
- The player's own thread is asked for a sign of life. When none comes, its place in the code goes into the log.
- The styled-subtitle engine gives its memory back when a film closes.
- The stream panel's Audio row and its stereo line fill in once the decoder knows the sound.
- A jump back through the server with subtitles off shows the line just missed, as on a file.

## 0.42.0

A walk through the server's own web app, and a reading of the server's code beside it, named the cause behind most playback faults of the last two retests: films the television could have played as they are were remade by the server. See docs/release-notes/v0.42.0.md.

Films play as they are more often
- A film whose first sound track is TrueHD or DTS-HD, with a Dolby track beside it, now plays as the file it is. The app tells Silo it selects the sound track itself, and selects the track Silo names. Before, Silo remade the whole film as a stream, for every start and every jump.
- The app chooses the file the way Silo's own apps do: the cut last watched, else the standard one, and of this cut the best picture under your quality limit. Before, the file last watched played for good, also the smaller one.
- Of two files the same size, the one whose main sound this device plays goes first. A commentary does not count as a film's sound.
- The Version list names the sound on a second line: "4K HDR", and under it "Dolby Digital+ 5.1 · 2h 1m".
- The stream panel says when the server turned surround into stereo.

The stream limit
- A film paused for five minutes with no key pressed gives its stream back. The page stays, with "Play on from 1:02:03". Before, a paused television held a stream of the account for as long as it stayed on.
- A refusal at the limit says what is playing and where, when the account is allowed to see it.
- This television signs in under the name you gave it, with the app's name beside it. Two televisions of one model no longer look alike on the server's Sessions page.

## 0.41.0

The retest of 0.40.0 on two Fire TV Cubes. Text subtitles, Back, focus, My List and the time bar passed. Playback trust fell from 7 to 6: quick jumps on a film the server makes ended in an error on four films of five. This version fixes that fault, which 0.40.0 brought in, and works down the rest of the list. See docs/release-notes/v0.41.0.md.

Jumps
- One stream from the app at a time. A jump through the server waits for the stream before it to be closed. Before, quick jumps stacked streams up until Silo refused the next: "already playing as many videos at once as it's allowed to".
- A steady run of presses a second apart is one jump. The wait after the last press is 1.2 s, the time bar's own.
- A start Silo refuses and marks as worth a second try gets one, after 1.5 s, before anything is shown.
- "Failed to resolve remux seek position." is worded for a viewer.

Picture subtitles
- A stretch is 4 minutes, not 15. Where Silo's index does not serve, it reads the film itself for the whole stretch: 118 s and an empty answer on a 4K film.
- A request ends after 40 s. A stretch which does not come is asked for again after 20, 40, 80 and three times 120 s. Then the screen says the subtitles did not load. Before, the app asked every 10 s without end.
- An empty answer in good time is a quiet part of the film, and the screen says so.
- A jump back with subtitles off no longer starts picture subtitle work, and its peek puts no line on screen when late.

Stalls
- A stalled stream which delivers again is not opened anew. No reopen while a place is being picked on the time bar.
- Each jump inside a stream is written to the log.

On screen
- Picture subtitles, and lines a file places low, are drawn clear of the control bar.
- The subtitle line sits below the header and no longer says "film" on an episode.
- The failure screens name an episode with its series. The card after an episode says "episode".
- A link nobody measured is no longer quoted as "1048 Mbps".
- A title page puts focus back on its first button if something takes it as the page opens.

Not changed here
- The retest's "freeze after a forward jump": the log shows the stall began 30 s before the jump landed, with the server silent for about two minutes. The first reopen was at the right place.
- Frames on walks and page turns read lower on one run each. No change in 0.40.0 that draws pages was found. Needs a second measurement on a quiet device.
- Slow subtitle files (189 s for a text file) are the server's.

## 0.40.0

The re-test of 0.39.0 on two Fire TV Cubes, with a television on: 8 of 19 findings fixed, 8 improved, 11 of 12 titles clean for five minutes, score 7.6. This version works down the list it left. See docs/release-notes/v0.40.0.md.

Subtitles
- Text subtitles are drawn. Silo serves an SRT track as WebVTT, and the app chose its reader by the codec name and dropped every line.
- Subtitle files are fetched and drawn by the app, outside the film stream. A subtitle file loaded as part of the film held the film's loader at its first megabyte. This is the read cause of the five minute freeze, the freeze after a rewind and the stop with picture subtitles on a 4K film. Read from Media3's code and the device's log, not reproduced on a device.
- Blu-ray picture subtitles are drawn by the app from Silo's file, 15 minutes at a time. The film stays in direct play.
- A subtitle file which is empty or does not load is said on screen. The film plays on.
- Picture subtitles the server has to paint onto a 4K film carry a warning.

Playback
- A film which stays stuck after three reopen tries ends in a choice: Try again, Lower quality, Back.
- The wait line says what arrives from the server. "Your connection carries 4.0 Mbps" stood on a 702 Mbps link.
- Quick jump presses on a stream the server makes add up while the stream opens. Twenty presses moved 142 to 443 s of 600.

Back and focus
- Back on the side menu returns to the card you left, not the hero.
- Back from a title page opened from a card's menu keeps asking for the card for 2.5 s. Not reproduced on the bench: needs a device re-test.
- An error in a title page's Episodes section no longer takes focus from Resume.

My List
- The hero's "+" turns to a tick after an add. A change is known to every page at once.

For a screen reader
- The player's time bar says the position, the length and the keys which move it.
- The open page's row in the side menu says "selected".

Open
- Frames on page turns (71.3% on time). Subtitle size from the player.

## 0.39.0

Actors, prizes, the best of all time, the best of each year, and Kids split by animation. See docs/release-notes/v0.39.0.md.

Actors
- 81 actors each have a road of their films, oldest first, built like a director's road. De Niro, Pacino, Bale, Streep, Blanchett and the rest a viewer would name.
- A road starts from a written table of an actor's known films, checked against TMDB. Your server's cast credits add every other film of theirs it holds.
- An actor shows once your server holds two of their films. The page is in the Lounge and behind an Actors chip on Films.
- An actor's page offers "their films in order".

Prizes
- Best Picture Winners: all 98, from Wings to One Battle After Another, a decade to a chapter. The road shows which you hold, which you have seen and which are missing.
- Emmy Winners: Best Drama and Best Comedy, each winning series once, from 1970.
- Categories has an Awards row. Films has a Best Picture chip.

The best of all time
- 21 lists for films and 14 for series lead the Categories page: the best of all time, then comedies, action, drama, thrillers, crime, sci-fi, horror and on.
- A list ranks what your server holds by the scores Silo keeps. Films need a Tomatometer of 85 and an IMDb score of 7.2 and are ordered by the critics. Series need an IMDb score of 8.0. The all-time lists ask for more.
- No published ranking is copied. A list from elsewhere still comes in through the MDBList import.

The best of each year
- Best Films and Best Series for each year from 2026 back to 2020: 14 lists of 25, each a road on the Categories page under "The best of each year".
- Each list is a tally made for this app. A title's place is the number of critics' year-end lists and score tables it stood on, read on 14 December 2026. Between 11 and 44 pages for each list.
- Every title and year was confirmed against TMDB. docs/best-of-the-year.md names every page read and what could not be read.
- A road shows what you hold, what you have seen and what is missing. 2026 was tallied while its lists were still coming out.

Kids
- Two chips on the Kids page, Animated and Live action, for films and for series. One press cuts the whole page: rows, makers, genre tiles and the full grid. A second press shows both again.
- A maker with nothing of the chosen kind loses its tile.

Under the hood
- A long road is asked of the server in parts of 60 titles.

## 0.38.0

The full product assessment on a Fire TV Cube (0.37.4) ranked 19 findings. This version answers 14 of them, three in part. See docs/release-notes/v0.38.0.md.

Playback
- A stream that had begun and then stood still is opened again at the same second, after 15 s, then 25 s, then 45 s without movement. A stream with an index is read again on a fresh connection. One without goes back through the server. The 0.37.3 rule waited for a full buffer, which a stalled stream never has, and never fired on the device.
- Fixed: turning subtitles on stopped a stream Silo was still making. The player read it again from its first byte. Once such a stream runs, the subtitle is asked of the server, which opens a new stream with it.
- Fixed: Resume started at 0:00 on a title seen before, again. 0.37.4 left the start to Silo. Silo keeps "completed" on a progress row for good and its own resume skips such rows. The app now names the saved place for a played title that has one.
- The "Playback keeps buffering" offer takes focus when it shows. OK pressed its button before only with the controls hidden. With them up, OK paused the film.
- One Back closes the Audio and Subtitles panel. The first press left it drawn with no focus.
- A jump lands 10 s before the end at most. A jump to the last second ended in a source error.

Finding and following
- Fixed: Coming Up answered "Silo refused this request (422)" on every chip. The app sent artwork sizes the calendar does not take. The box set search made the same mistake.
- The series page names the episode Home's card names. Silo picks a series' episode two ways, and three series of ten disagreed.
- Search asks for titles that start with what was typed beside the text search, and lists those first. "shr" found people and no title.
- A director's or a saga's road no longer marks a film "Not on your server" when the server spells its name with other marks ("Time… in Hollywood").
- Search says why no request is offered when the server has requests off or the profile may not request.
- A search link opens Search while the app sits on Home, and wakes the app's screensaver.

Back and focus
- Back on the open side menu returns to the card left, as Right does. The 0.37.3 fix moved focus by geometry and landed on the hero.
- A series page leaves on the first Back. The page had settled a few pixels down and the first press only scrolled it back.
- Back from a title page opened through a Continue Watching card's menu returns to that card.
- The Lounge returns to the door left. Categories returns to the tile left.

Small
- The Settings list wraps: Up on the first name lands on the last. The update check was 27 presses from Home.
- An audio track named only for its format ("ATSC A/52A (AC-3)") shows its language. The line under it already says Dolby Digital.
- A 422 says an update is the fix and trying again is not.

## 0.37.4

Two more faults from the Fire TV Cube run, traced in the code. See docs/release-notes/v0.37.4.md.

- Fixed: Resume started at 0:00 on a title seen before. Silo marks a title played once it has ever been finished, so an episode being watched again is both played and part of the way through. The app read "played" as "start over" and named 0 as the start. The resume point is now Silo's to apply, as it is for every other title.
- Fixed: Home showed the old episode after a film or episode was left. Home was read again as the player closed, before Silo held the last position. Home is now read again once the stop report has gone through.

## 0.37.3

Fixes from the first test run on a Fire TV Cube. See docs/release-notes/v0.37.3.md.

- Fixed: a high-bitrate film froze about a minute in and never recovered. Media3 stops reading once its byte budget is in, even while one track has nothing left to play. The player now reads until it holds a window of every track, counted in seconds of this stream (12 to 50 s), under a memory cap of just over half the app's heap.
- A film standing still counts as a wait whatever the player's state says. A starved stream flipped between buffering and ready 14 times a second, so no spinner and no wait line showed, and the buffering watch never fired.
- A stream starved with a full buffer is opened again from the same point, up to three times a title.
- Fixed: a jump in a stream Silo is still making (video copied, sound converted) went back to the start of the film. Such a stream has no index. Every jump now opens a new session at the target, as Silo's plan asks.
- A wait no longer looks like a pause. The button shows Pause while the film waits to run, the spinner shows with the controls up, and the "Paused" card shows only for a pause somebody pressed. This is the "loads, then needs Play" report: the film was waiting on the server, drawn as paused.
- A wait before the first byte says so: "Waiting for your server to start the stream."
- Silo hears "playing", not "paused", while a film waits for data.
- Back pressed twice in a row as a film is left lands on the title's page. The second press went on to Home.
- Back on the open side menu returns to the card the viewer came from, as Right does.
- The device log gains lines: a stuck picture with buffer, memory and decoder counts, a starved restart, a jump sent through the server, and the start line names offset and seek mode.

## 0.37.2

A film that loads plays, and Back lands on the page. See docs/release-notes/v0.37.2.md.

- Fixed: a film or episode loaded and sat paused until Play was pressed. A TV that changes mode as a film starts (frame rate or HDR) drops its HDMI sound output for a moment, and the player took that for headphones pulled out and paused for good. The app now decides itself: headphones going pauses at once, the TV going waits five seconds and pauses only when the TV is still gone.
- A pause nobody pressed says why on screen, and the controls show with Play in focus.
- Leaving the app for under four seconds while a film plays (a system dialog, the TV changing mode) no longer leaves the film paused on the way back.
- A stream reopened while it was buffering plays on. It came back paused before.
- Back no longer opens the side menu. Left does. Back on Films, Series or any other main page goes Home. Back at the top of Home says "Press Back again to leave" and leaves on the second press. Back on the open side menu closes it.
- Fixed: focus fell into the side menu when a page had lost it, most often on Back from a film. The side menu takes focus only when Left, with nothing further left to reach, asks for it.
- Back pressed twice as a film is left does nothing the second time. For a moment after Back returns to a page, a second Back is ignored there.
- A wait of three seconds or more during a film says where it comes from, under the spinner: "Nothing has arrived from your server for 7 s.", "Your connection carries 9.2 Mbps. This stream needs 22.1 Mbps." or "This device is catching up."
- The film buffer fits the device's memory. The player held up to 144 MB of film in an app given about 192 MB in all. The app now asks for the large heap and holds at most a third of what it is given.
- Live stats gain a line, Needs: the bitrate of the stream, next to Network, what the connection carried.
- Play asks Silo for the title's watch page once. It asked twice when the title had no resume point.
- The player writes its own lines to the device log under the tag AuroraPlayer: starts, pauses with their cause, sound outputs coming and going, waits with their numbers. States and numbers only, no address, title or token. Read them with `adb logcat -s AuroraPlayer`.

## 0.37.1

Three faults found on a Fire TV. See docs/release-notes/v0.37.1.md.

- Fixed: Play failed on every title with an intro, recap, preview or credits marker. Silo's watch page names a marker's ends `start_seconds` and `end_seconds`. The app read `start` and `end`, could not read the page, and stopped before asking for a stream. Both spellings are read now.
- Fixed: the failure said "can't reach your Silo server. Check your network." The server had answered. An answer the app cannot read now says so, names the answer and the place in it, and never blames the network.
- Fixed: in Kids mode, Films, Series and long lists failed with "Silo refused this request (400). The cursor is malformed, tampered with, or belongs to a different query." Silo signs each cursor over the page size. Kids mode drops titles from a page, and the last page then asked for a smaller size. Every page of one list asks for the same size now.
- Fixed: the next page of a Kids list asks the same question as the page before it, when the age band changes or the server's certificate list arrives late.
- Fixed: Incognito play of a title you had not started was refused by Silo (422). The start position is sent now.
- Fixed: a speed reading under 100 kbps or over 1 Gbps made Silo refuse the start (422). The reading is kept inside Silo's range.
- Page turns cost less. One page blends at a time, for a tenth of a second. Before, the page leaving and the page arriving both faded for the whole move, and each was drawn into a buffer of its own on every frame.
- The screen is filled four times before a page's content is drawn. Before: six.
- A change of focus colour redraws the card in focus and the sky. Before, every card on screen was composed again.
- Fixed: Page turns on the speed page left out every move back to the first page. Each one counts now.
- A device that keeps under 90% of its page-turn frames on time over twelve moves gets a short fade until the app closes. Speed on this Fire TV says when this happened.

## 0.37.0

Fewer places, one motion. See docs/release-notes/v0.37.0.md.

- The side menu lists seven rows where eleven stood: Search, Home, Films, Series, Kids, My List and Settings. Your profile's row stays above them.
- Your profile's row opens a page of your own: Switch profile, Notifications, Coming Up and the Lounge. The row shows the count of unread notifications.
- Categories opens from a chip on Films and on Series, on the half you came from. Back returns focus to the chip. Networks, Studios and Directors chips do the same now.
- Tonight on Home gains two tiles: the next date on your calendar, and the Lounge.
- A page opens out of the card you pressed and folds back into the card on Back. Settings, Appearance, Navigation & Cards, Pages open from the card switches to a fade. Reduce motion does too.
- Speed on this Fire TV gains a line, Page turns: the share of frames drawn on time while one page opens from another.
- Title page: the film's tagline leads in a stronger voice. The first sentence of the synopsis is set bright, the rest dimmer.
- Type: six sizes for the reading face (14, 15, 18, 22, 28, 40) and six for the display face (24, 30, 36, 50, 84, 150). A test fails when a screen uses any other size. Text set at 12 or 13 before is 14 now.
- Player: the Playback panel lists its parts on the left, each with what it stands at, and shows the open part's choices on the right. Nothing scrolls. The panel comes back on the part you last used.
- Fixed: a Playback or subtitles panel opened with the remote's Info or subtitles key over a clean screen now owns the arrows and OK. Before, Left and Right scrubbed the film behind the panel.
- Home shows New on Your Server as a shelf of posters. Settings, Home screen, New arrivals as posters brings the wide cards back.
- Advent, Movie Night, Channels, Blind Ticket, Your Year and Can't Decide stand under the sky.

## 0.36.0

Proof. See docs/release-notes/v0.36.0.md.

- Settings, Speed on this Fire TV: the app times its own start, its answer to a key press, its frames, its memory and the start of playback, and sets each beside Amazon's published bar. Nothing leaves the device.
- Every page tells a screen reader its name as the page opens.
- A film's page shows its cast and director as small portraits above the buttons.
- The app opens on its mark, not on a black screen.
- `-Pstore=true` builds an APK for an app store: no in-app updater, no permission to install packages.
- docs/store/listing.md: texts, icons and a screenshot list for an Amazon Appstore submission.

## 0.35.0

The app gets a face. See docs/release-notes/v0.35.0.md.

- A sky of northern light behind every page, drawn by the app. Green and violet at rest. The colour of the artwork in focus on Home, Films, Series, Categories and the saga pages.
- Green replaces red as the accent. New brand mark, new launcher banner.
- Settings, Interface, Look: Aurora or Classic. Classic is the look of 0.34.0 and stays for good.
- Home opens on the title you are part-way through, with Resume in focus, the time left and the end time. Settings, Home screen, Home opens on brings back the server's pick.
- Tonight: a strip on Home under Continue Watching with what is on air on your first Channel, tonight's film and its end time, the advent door, your saga road, Blind ticket, Movie Night, Quiz night and the year in review. Settings, Home screen, Tonight on Home turns the strip off.
- "Ends 23:10" on the billboard for a film or an episode not begun.
- First-run screens and the profile picker stand under the sky. The picker greets you by the hour, and one curtain of its sky takes the colour of the profile in focus.
- Categories: a list known to be empty leaves its strip.
- Fixed: closing a card's menu or a panel could leave focus in the side rail. The hand-back of focus ran on a timer of its own, apart from the page. The page's root now hands focus back on the clock the page is drawn by.

## 0.34.0

More ways in, and a logo on most tiles.

- Films and Series open with two strips of tiles under the buttons. Genres: up to sixteen of your server's own genre names, the familiar ones first. Decades: the 2020s back to the 1930s. A tile shows when the page holds three titles for it, wears the backdrop of its best title, and opens a grid sorted by IMDb score. Kids mode keeps both strips inside the age band you set.
- Kids gets three more strips, set between the rows so the top of the page stays as it was. Characters and Worlds after the second row: a saga with two or more titles on the Kids shelf, opening its road. Ages after the fourth: Little Ones, Ages 7 and Up, Ages 12 and Up, read from your server's own certificates. Languages after the sixth: every language the shelf holds beside English, up to ten.
- 236 networks, studios and kids' makers now show their logo, up from 33. Each came from a TMDB lookup and was checked by eye. A group of channels with no mark of its own (BBC, ITV, RTÉ and eleven more) keeps its name in type. So does a mark too faint to read in white.
- Fixed: on a strip longer than the screen, the first tile slid part of the way under the side rail when focus reached it. This showed on the Kids makers strip in 0.33.0 on a well-stocked server.
- Fixed: Back from a title sometimes landed on an empty, loading Films, Series or Kids page with focus in the side rail. Two causes. A refresh in the background (after playback, a rating, a changed setting) threw the page away while the title was open. A page left on screen for more than five minutes had expired. A page now opens on its last copy at once and the fresh copy replaces it behind the poster in focus.

## 0.33.0

A Kids section.

- Kids sits under Series in the side rail. It holds every animated, family and children's film and series on your server.
- Two halves, Films and Series, on chips at the top. All Kids Films and All Kids Series open the whole shelf as one grid with sorts and filters.
- A strip of makers: Disney, Pixar, DreamWorks, Illumination, Nickelodeon, Cartoon Network, Warner Bros. Animation, Studio Ghibli, Sony Pictures Animation, Aardman, Blue Sky, Laika, Cartoon Saloon, LEGO, The Muppets, Sesame Workshop, CBeebies, CBBC, RTÉjr, PBS Kids, Hasbro, Mattel and more. Only makers with titles on your server get a tile. A tile opens everything the maker made.
- Studios and channels outside the table get a tile too, once your library holds three of their children's titles.
- Two more strips under the makers. Genres: Animation, Adventure, Comedy, Fantasy, Music, Science Fiction and the rest of your server's own genre names, up to twelve. Decades: the 2020s back to the 1950s. A tile shows when the shelf holds three titles for it, wears the backdrop of its best title, and opens a grid sorted by IMDb score.
- Rows: Just Added, Newest Releases, Animated Favourites, a row for each of the biggest makers, Live-Action Family Films, For Little Ones, Adventures, Funny Films, Magic and Make-Believe, Sing Along, Classics from Before 2000. Series get Just Aired on TV and New Episodes.
- What belongs: a title filed as Animation, Family or Kids, rated 12 or PG-13 at most. No horror. Nothing from Adult Swim. A title with no rating stays in unless it is a thriller, a crime story or a war story.
- The section shows in Kids mode too, inside the age band you set.
- The side rail holds one more entry. Its rows are 3 dp shorter so Settings stays on screen.

Logos and faces.

- A network, a studio or a kids' maker shows its official logo on its tile, in white on the tile's colour. 33 of the biggest names carry one in this release. Any other brand keeps its name in type, and so does a tile whose logo does not load.
- The brand's name sits under its logo in small type. On Networks and Studios the count sits beside the name as a bare number. On the Kids strip the tile no longer says Films or Series.
- Logos load from TMDB's image server. The app stores no artwork.
- A director shows a portrait from your Silo server, on the Directors page and on their road, in black and white under the road's colour.
- Settings, Interface, Logos and faces turns both off.

## 0.32.0

Open source, and a second name. No screen changes. See docs/release-notes/v0.32.0.md.

## 0.31.0

One chip for the order, and a film page that says a thing once.

- One Sort chip on All Films, All Series and My List. It names the order and opens the list of orders in a side panel. A chip beside it turns the order round.
- My List leads with its lists: Saved, Collections, Watched, Hidden, Requests, Not on server. The Sort chip shows only for Saved and keeps your order.
- The chip rows fit the screen. Before, the sorts ran off the right edge.
- A film's page says More Like This once: the row at its foot. The tab of the same name is gone from film pages. Past fourteen films the row ends on See all.
- Tests run two classes at a time. A full run on GitHub takes 28 minutes, down from 40.

## 0.30.0

A calmer screen: a design pass over Home, Films, Series, the title page and the player. Nothing was removed.

- Title page. Six buttons at most: Play, From the start, Trailer, My List, a thumb and More. More lists the rest by name. A tick and "Watched" beside the year.
- A film's page ends on a More Like This row. A series shows its Episodes heading on the first screen.
- Hero. Match, two scores and the kind of story on one line. Two full lines of synopsis.
- Films and Series name themselves. A top bar holds All Films, Genres, Studios and Directors, or All Series, Genres and Networks. Up from Play reaches it.
- A focused row keeps its heading, with "3 of 12" on long rows.
- One mark per card. What is new beats Top 10. The watched tick is white on a dark disc.
- Focus and choice look different. White fill or ring means focus. A tick and a brighter fill mean chosen.
- Filter and Shuffle lead the chip row on All Films and All Series. A rule separates sorts from other lists in My List.
- Player. Time gone on the left of the line, time left on the right. "Dolby Vision" and "Dolby Digital+" spelled out. Night mode says On or Off.
- Right from the last button of a line stays there.
- Solid rail edge, fainter Off values in Settings, no text under 12 sp, one 8 dp radius for cards and buttons.
- Not in this release: a shorter side rail, and a single Sort chip for the long chip rows.

## 0.29.0

The player, after a side-by-side read of Silo's own. The comparison is in `docs/silo-assessment-0.28.md`.

- Picture. Fit, Fill or Stretch, from the Playback panel. Fill trims the edges so a wide film covers a 16:9 TV. The choice holds for every title on the profile.
- Version. A film with two cuts or two files lists them in the Playback panel. Playback carries on from the same minute.
- Subtitle delay. Steps of 0.1 s and 1 s, up to ten seconds each way, shown as a draft. Apply saves once. Before, each half-second press saved and reopened the stream.
- Subtitle search in every language. Your TV's language, English and the film's own first, then More languages: 41 in all, with up to 30 releases each.
- Tracks say what they are. "Dolby Digital+ · 5.1 · Default" under an audio track. SRT, ASS or PGS (picture) under a subtitle.
- A way back after an automatic skip. "Intro skipped", with "Watch the intro", for seven seconds.
- Skip intervals from Silo on the on-screen buttons, as on the rewind and fast-forward keys. Each button draws its own number.
- Next Up opens when Silo says. Settings, Playback, Next Up opens: at the end, or 10 seconds to 2 minutes before. A credits marker still wins.
- Pick another, on the Next Up card during a shuffle.
- Previous means previous. Once for the start. Again within five seconds for the episode before.
- All caught up. The last episode on the server ends on a page with up to four titles from Continue Watching and Next Up. It shows only when Silo confirms nothing follows.
- Live stream figures in a corner, on request: delivery, video, audio, network speed, buffer, dropped frames.
- Speeds to 3×.
- The chosen pill of a set keeps an outline when focus is elsewhere: speed, picture, sleep timer, sorts.
- Not in this release: an instant subtitle delay with no reopen, track changes through Silo's replan call, the admin control socket and AI subtitles. Fill and Stretch are untested on a real Fire TV in this build.

## 0.28.0

Directors, studios, a Kids mode and a taste picker.

- Directors. A road for each of 58 film-makers, from Scorsese and Tarantino to Miyazaki and Bong Joon-ho: their films oldest first, drawn like a saga, with what you own, what you watched and what the server lacks. A director's own road also asks Silo for every film it credits to them, so films outside the table join at their year. Open it from Films, from the Lounge, or from the pill on a director's page.
- Studios. Films by studio, the way Series has networks. About 90 studios, each under one tile whatever spellings the server holds: Warner Bros. and Warner Bros. Pictures are one tile. Shelves for the majors, independent and arthouse, animation, labels such as Marvel Studios and Lucasfilm, Britain and Ireland, and the rest of the world. Open it from Films or from Categories. No logos.
- Kids mode. A Home made for a child: bright, large posters, rows a child would name. Every list in the app goes through one check: Home, search, Films, Series, My List, a person's films, collections, suggestions, a title opened from a link. Three age bands: Little ones (U), Kids (to PG), Older kids (to 12). Horror never shows. Thrillers, crime and war show only for older kids. A title with no rating shows only when filed as Family or Kids. Scores, reports and requests are off. The side bar is short, and Settings sit behind a times-table sum. On by default for a profile Silo marks as a child. Settings, Interface, Kids mode.
- Kids mode is a filter in the app, not a lock. For a hard limit, set a rating ceiling on the profile in Silo. The server then holds titles back itself.
- Taste picker. A new profile is shown a wall of well-known posters once. OK ticks the ones you love. Three ticks start rows of your own on Home, ten put them first. Favourites you already have arrive ticked, and a tick you remove is a favourite removed. More posters load as you move down. Done shows what Silo learned: "You lean towards Drama, Mystery and Crime." Home then refreshes three times over the next minute as the server works the picks in. "Not now" is remembered. Settings, Personalize holds the picker and Your taste.
- The demo library gains a family shelf, shown in Kids mode only.

## 0.27.0

Scores: filters which follow what your server holds, and one score on every card.

- Score filters by what the server holds. The filter page counts how many films or series carry each score, once per visit to the app. A score chip shows only where the server has that score. Where IMDb scores cover fewer than nine titles in ten, a TMDB score filter joins the row, since TMDB's score comes with every title Silo matches.
- The page says what a filter leaves out. A score filter drops every title without that score. On a server with thin scores the page now says so in figures: "IMDb scores: 312 of 4,100 films. The rest have no IMDb score and are left out. TMDB scores cover them all." The filter's panel carries the same count.
- Results show the score. With a score filter or a score sort on, each poster carries its score underneath: "IMDb 8.1", "TMDB 7.3", "Tomatometer 91%". Before, an "IMDb 8 and up" grid gave no way to check a single title.
- Score on cards. Settings, Interface, Score on cards: Off, IMDb, Rotten Tomatoes or Best available. Best available takes IMDb, then the Tomatometer, then TMDB. Posters carry the score top left, wide cards bottom right. With Titles under posters on, the score follows the name instead: "Heat · 8.3". Off by default. Children's profiles never show scores.
- More score rules for your own Home rows. The row maker's Score rule offers IMDb floors, TMDB floors where IMDb is thin, and Tomatometer floors where the server holds them. One floor per row. A "Top rated on TMDB" order joins where IMDb is thin.
- Limits. Silo filters and sorts on four scores: IMDb, TMDB, Tomatometer and Rotten Tomatoes audience. Metacritic, Letterboxd and Trakt scores reach title pages only. Silo has no rule for vote counts, so a "minimum votes" rule is not offered. The coverage count is for the whole kind, before the foreign-language split.
- More scores on the server. Scores come from Silo, not from this app. An MDBList metadata provider on the server fills IMDb and Rotten Tomatoes scores for every matched title. Rotten Tomatoes scores then show only after an administrator lists them in the server setting `catalog.extra_rating_sources`.

## 0.26.0

Ten changes drawn from what Emby and Kodi users ask for most. None needs a server change.

- Your next film. A Home row under Continue Watching offers the next film of each saga you started. Watch only the second film and the third is offered, not the first. Hold OK on a card to open the saga's road, or to drop the saga from the row until you watch another of its films. The row draws on the saga roads. Collections and box sets on your server are not read for it yet. An on/off switch sits in Settings, Home screen.
- See all. A row longer than 20 cards stops at a tile with a dashed outline and an arrow, no artwork, so no one takes the tile for one more title. The tile opens the whole row as a grid. The row heading shows the full count.
- Hold OK for 2×. Hold OK during a film and playback runs at double speed until you let go. A short press still pauses.
- Speed kept per series. Choose 1.25× for a talk show and every episode of the series plays at 1.25×. The speed list gains 1.15×.
- A plain reason when speed is fixed. When your Fire TV passes surround sound to a receiver untouched, the sound cannot be sped up. The player says so and names the fix: choose a stereo audio track. The check reads the audio track's format. A test on real receivers is still owed.
- Confirm before a big mark. Marking a whole series watched or unwatched asks first, and Cancel has focus. Hold OK on a season in All episodes to mark the season in one go.
- Still watching, your way. Ask after 2, 3, 4 or 5 episodes in a row, and once a night after a bedtime you choose. The hours rule stays.
- Subtitles when you need them. A jump back with forced subtitles on shows the full track for the stretch you missed. A film or series whose sound is in another language than yours starts with subtitles on, when the stream carries a track in your language and you chose none. Turn subtitles off by hand and the title keeps them off.
- Play incognito. A button on every title page and an entry in every card menu. No resume point, no watched mark, nothing in your history. The film's end page stays away too.
- The full synopsis. A plot too long for the page opens in a side panel on OK. A new setting hides the plot of a film you have not watched, on title pages, the billboard, channels and Movie Night. OK on the hidden plot shows it.
- Simple mode. For a young child or for someone who finds the full app too much. One page: large cards three across, a thick white border on the card in focus, OK plays at once. No side bar, no search, no menus, no settings. Back never leaves the app. When playback ends the screen comes back to Home. A four-digit PIN leaves the mode. Set it up in Settings, Interface, Simple mode. The mode applies to one profile on one Fire TV.
- Make your own Home row. Settings, Home screen, Home rows, Make your own row. Pick films or series, a library, a genre, watched or not, a decade, an IMDb floor, an order and a card shape. The preview counts matches as you choose. Up to eight rows sit under Continue Watching, each named after its rules: "Top rated unwatched comedy films from the 1990s". Rows live on the Fire TV with the profile's settings. No tag rule yet: Silo's query has no tag field the app knows of.

## 0.25.0

Networks: a section for every channel and streaming service your server holds series from.

- A Networks page with five shelves: streaming services, British and Irish channels, American channels, channels around the world, and the rest. Each tile shows how many series the network has on your server and opens them all.
- One tile per broadcaster. BBC One, BBC Two and BBC iPlayer are the BBC. HBO, HBO Max and Max are HBO. ITV1 and ITVX are ITV. The table knows 155 channels and services and every name TMDB files them under. A channel the table does not know still gets a tile, on the last shelf.
- Whole server, not a sample. Silo names every network it holds and counts the series under each, so a library too big to load in full still shows them all.
- A channel's grid keeps its series in any language, so a Danish drama sits under DR whatever the foreign-language setting says.
- Where to find them: a Networks button on the Series tab, and a Channels and streaming services row at the top of Categories for series. The row ends with a tile that opens the full page.
- Tiles carry a colour and the network's name in the display face. No logos: those belong to their owners.

## 0.24.0

Built from a survey of what users of other TV clients ask for and what companion projects do well. Sources and what was left out: [docs/research-0.24.md](docs/research-0.24.md).

In the Lounge:

- Channels. Television from your film library: up to 12 channels by genre, score, age and length. The clock decides what is on, so every Fire TV in the house shows the same film at the same second. OK joins the film where it has got to. Channel up and down, or Next channel in the controls, surf. Watching a channel leaves your resume points and watched marks alone.
- Quiz Night. Ten questions written from your own films: which film is this picture from, whose tagline, which came first, who directed, which runs longest. 20 seconds each, more points for speed. The first round of the day is the same for the whole house.
- Blind Ticket. One unwatched film in your taste, its name kept back. The ticket gives the rating, length, decade, genres and up to three theme words. Start the film, draw another, or Reveal.
- Time Machine. Turn a dial to any year. See that year's films, the five years before, and the series then on air.
- The Lounge page now holds nine tiles, ten in December, four to a row.

In the player:

- Film end page. When a film ends, or on Back during its credits: three thumbs to rate it, and a second feature picked to follow by director, genre and themes, with the time that one would end.
- Intermission. Films of two and a half hours or more offer a 10 minute break near the middle, at a chapter where there is one. A curtain counts down. OK ends the break early.
- Credit scene note. A film with a scene during or after its credits says so when the credits start, and its credits are never skipped for you.
- Sleep timer. In Playback: 15, 30, 45, 60 or 90 minutes, or the end of this film or episode. The picture dims over the last 45 seconds. Any button gives 15 more minutes. Your place is saved.
- Subtitles after a jump back. With subtitles off, a jump back of up to 90 seconds shows them until you reach the point you left.
- Clock, end time and stream badges. The controls show the time, when this ends at the current speed, and what the stream carries: 4K, DV, DD+, Direct play.
- Recap, intro and credits ranges show in amber on the timeline.
- Cinema name. The screen before a film reads "ALEX'S CINEMA presents" with the title and its certificate. Seven choices, or Off.
- Remote keys. Captions opens Audio & Subtitles. Info opens the stream details. Next, Previous and Stop work.
- Intermission, the credit scene note, the film end page, subtitles after a jump back and the cinema name each have a switch in Settings, Playback.

## 0.23.0

- The Lounge. A new page in the side bar, under Coming Up. Six things to do with your library beyond browsing.
- Sagas. A road map for every film and TV franchise on your server: 36 of them, from Middle-earth to Mission: Impossible. Each road shows what you watched, what comes next and what your server lacks. Play picks up where you stopped. Release order or story order, your choice per saga. A missing title opens Search with its name filled in. Sagas with a new film on the way count the days to its release.
- Advent Calendar. In December, 24 doors with a festive film or series from your server behind each. One door opens per day. Doors you opened stay open for the year. With few festive titles, well-scored family picks fill the rest.
- Movie Night. Eight films from your recommendations, drawn across genres. Pick between two, three rounds, one winner. Undo a pick or draw again. The draw stays the same all evening, so two people play the same bracket.
- Your Year. Your watch history as eight cards: titles, films and series, hours of film, your genre of the year, busiest month and weekday, favourite era, three titles to remember, your habits and a poster wall. Left and Right turn the cards, Up and Down change the year.
- Badges. 17 to earn from your history, ratings, sagas, movie nights and advent doors. Each shows how far you are.
- Colour from artwork. The focus ring and the side bar marker take a glow from the poster you are on. Turn it off in Settings, Navigation & Cards.
- Seasonal touches. In December the Lounge and the calendar get snow, and the side bar shows a gift. Turn them off in Settings, Navigation & Cards.
- A display typeface for page headings and the new pages.
- Bracket, year and badges read your own profile's history. Other profiles in your household are not counted, since Silo keeps history per profile.

## 0.22.1

- Left opens the side bar everywhere. On a list, a category, a collection, a person or a title page, Left with nothing further left to reach opens the side bar over the page. Right or Back returns to the page. OK on a tab goes there. On the main pages, Left at the edge always opens the side bar, also in corners where the TV found nothing to its left.

## 0.22.0

- Settings in two panes. The left lists Silo's sections and their pages, one short line each. The right shows the page you are on, and follows as you move down the list. Right or OK moves into the page, Left or Back returns to its name. Help text shows only on the setting you are on, so pages read as a clean list.
- Updates, Switch profile and About this Fire TV sit together under Aurora, Updates & Profile.
- Trailers play inside Aurora. YouTube trailers open in a full-screen player in the app: OK pauses, Left and Right jump ten seconds, Back returns to the title. A trailer whose owner blocks other players opens in the YouTube app instead.
- TMDB score sort. Films, Series, Categories lists, the All grids, Browse and My List sort by TMDB score. Silo holds a TMDB score for every title it matches, so this sort works on servers without an IMDb ratings source. IMDb score shows when the server holds IMDb scores for most titles.

## 0.21.0

- Settings in Silo's sections. Settings now lists Playback, Appearance, Home & Discovery, Connections and Account, with the same pages as Silo's web Settings: Playback, Language & Subtitles, Your Devices, Navigation & Cards, Title Pages, Accessibility, Home Screen, Libraries, Personalize, Connect Apps, Watch Providers, Webhook Sync, History Import, Notifications, Your Data, Profiles, Account and Signed-in sessions. Every setting the TV had is still there, on the page where Silo keeps it.
- Silo's own settings, changed from the sofa and shared with the web app: preferred quality, maximum bitrate, skip intros, recaps and credits, rewind and fast-forward intervals, play the next episode, audio, subtitle and description languages, forced subtitles, title art, new episodes first, hidden libraries and request on save. A change clears this Fire TV's own copy, so it applies here at once.
- The player follows them. A title starts at the preferred quality, Auto stays under the maximum bitrate, the rewind and fast-forward keys move by Silo's intervals, and Play the next episode off waits for OK. Title art off sets names in type. Hidden libraries leave Films, Series, Categories and Home.
- Your Devices lists where the profile plays. Put a device back on the profile's settings, or forget one.
- Signed-in sessions lists every sign-in. Sign out a lost phone without leaving the sofa.
- Watch Providers connects Trakt and other services with a code: type it at the service's site and the page shows connected. Sync now and Disconnect sit on the same line.
- Email alerts: off, each new episode, a daily digest or both.
- The link to your server: when buffering taught Silo a lower limit, Playback shows it, and OK forgets it so Auto aims for full quality again.
- Pages for things that need typing or a file (passwords, imports, webhooks, data downloads) show what is set and name the web page that does the rest.

## 0.20.0

- Foreign-language titles in their own category. Films, Series, every genre and list, the All Films and All Series grids, filters and Home's discovery rows now hold English titles only. Foreign-language films and series wait in a Foreign language section in Categories (every foreign-language title, then Korean, Japanese, French, Nordic, anime and every other language with three titles or more) and in a row of their own on Films and Series. Titles with no language on record count as English. Continue Watching, Next Up, My List and Search are unchanged. Settings, Foreign-language titles, mixes them back in.
- Back from a title always lands on the page. When the poster you opened has left its row (finished, hidden as watched, or the row refreshed while you were away), focus goes to the same title in another row, or to the poster now in its place, or to Play. It used to land nowhere, so the next key press went into the side menu.
- Subtitle names show the language. A track Silo labels only with its format ("subrip") now reads English, French and so on. Labels that add something, such as SDH or Commentary, stay.

## 0.19.0

- Not on your server yet. Search, with nothing typed, ends with Silo's request rows: trending films, popular series, what's coming soon, and any rows your server owner added. Titles the server already has are left out. Press one to request it, with season picks for a series.
- Get missing seasons. A series page shows this button when your server lacks some of its seasons and Silo can fetch them. It opens the season picks with the missing ones chosen.

## 0.18.0

- Your reports. Settings, Your reports lists every problem you reported, with its status and what your server owner said. Press OK on one to say it's fixed now, reopen it if it's still wrong, go to the title, or withdraw the report. A notification about a report opens this list.
- Season picks. Requesting a series lists its seasons, all the missing ones picked. Press OK on a season to leave it out, then Request 2 seasons asks Silo for just those. A series partly on the server offers its missing seasons under Open.
- Tell me when it's here. When someone else in the house already asked for a title, its panel offers to tell you too when it arrives.
- Fixed: request search on a live Silo server. Silo answers each result with its request state, which the app read as a full request and refused. Results and their Requested or Getting 40% labels now show.

## 0.17.0

- Hidden titles. My List, Hidden lists every title you marked Not interested. Hold OK on one and choose Show in recommendations again to let it back into your rows.
- Who can watch. On the household's main profile, a lock button on a title page lists the other profiles. A child profile above its age or rating limit can be allowed one film or series with a press, and the allowance taken back the same way. Profiles that can watch already, or can't see that library, say so.

## 0.16.0

- Less buffering. When a film keeps stopping to load on Auto, the app asks Silo for a smaller stream, about half the size, and carries on from the same second. A note offers Restore quality for 15 seconds. Silo remembers the slow link for this Fire TV for a day, so the next film starts at a size that plays. It follows Silo's own buffering rules: waits after a seek or a pause, the first 10 seconds, a slow decoder and a dropped connection never count.
- Settings, Lower quality when buffering: Automatically, Ask first or Never. Saved on Silo for this profile. A quality you pick yourself is never lowered.
- A quality menu. The player's Playback panel lists Auto and every size Silo offers for the title, such as 4K, 1080p or 720p. A pick lasts for that film or episode.

## 0.15.0

- Playback that heals itself. When a file fails on this Fire TV, the app tells Silo what broke and asks for another route, such as a converted stream, and carries on from the same second. A note says what changed. Silo also learns how long each start took and which decoder played it, so the server owner can see slow or failing titles.
- Ended streams. When Silo ends a stream, because it sat paused too long or the server owner stopped it, the player says so and closes instead of starting again.
- Audio and subtitle picks stay with a series. Choose Japanese audio and English subtitles in one episode, and every episode of that series starts with them, on every screen the profile uses.
- Report a problem. A flag on a title page, and Report a problem in the player's Playback panel. Two presses: what's wrong (picture, sound, subtitles, title or artwork, wrong file), then a one-line description. From the player the report carries the moment and how this Fire TV played it.
- Alerts. Settings, Alerts chooses between new episodes and requests, requests only, or off. Saved on Silo for this profile.
- Requests reach Silo. Silo refused a request that left out the title; the app now sends it.

## 0.14.0

- Connection speed. Settings, Test connection speed measures the link to your Silo server on the path films take, and says what it is enough for: "96 Mbps. Enough for 4K remuxes as they are." Home runs a quick 3-second test when it opens. Auto quality sends the reading with each start, so Silo sends a 4K file as it is when the link can carry it, and converts it when not.
- Add a row to Home. Settings, Home rows, Add a row lists the rows your server offers: Hidden Gems, Short and Sweet, Best in 4K, a genre spotlight and more. A row you add can be moved, hidden or removed like any other, and shows on every screen the profile uses.
- My List for titles you don't have yet. A film or series from Search's Not on your server row has Add to My List next to Request. My List's Not on server chip shows them. When one arrives on the server, Silo moves it into My List with the date you saved it.

## 0.13.0

- Coming Up. A calendar on the rail: the next 30 days of new episodes for shows you're watching, a row per day, with premieres and finales marked. My List shows dates for titles you saved. Everything adds the whole library, and films on the day they reach digital or disc release.
- Box sets in search. Type "meridian" and the Meridian Box Set sits ahead of its films. Its page lists the films in release order, says how many you've seen, and plays the next one.
- People from Silo. Search asks Silo for people too, so an actor shows up even when none of the matching titles stars them.
- Collections on a title page. A Collections tab lists the collections that hold the title, Silo's and the family's. With one, a few of its other titles follow. Add to a collection ticks the title into any of your own collections and out again.
- Stop alerts. In Notifications, Stop alerts ends new-episode notifications for one series.
- Subtitle timing. When subtitles run early or late, Audio & Subtitles offers Match to the audio: Silo listens and lines them up. Half-second nudges and Back to original timing are there too. Silo keeps the fix for everyone who plays the file.
- A taste picker for new profiles. When Silo knows nothing of a profile's taste yet, Home offers Tell us what you like. Pick a few titles; they become favourites and the picks follow them.
- Daily shows by date. Series Silo labels by air date show "8 Dec 2026" in place of S2026:E41.

## 0.12.0

- Watched. My List has a Watched view: everything this profile played, newest first, with the day under each poster. The card menu takes a film, or a whole series, out of history.
- Notifications. When Silo's in-app notifications are on, a bell on the rail shows how many are unread. The inbox says in plain words what happened: a new episode, a request ready to watch. OK opens it. Mark all as read leaves anything that arrives meanwhile unread.
- Live updates. The app listens to Silo while it's on screen. Stop a film on the phone and Continue Watching on the TV catches up within seconds. A new notification shows at once. Settings changed in Silo's web app apply without a restart.
- Versions. A film with two cuts or two files shows a version button: Extended Edition, Theatrical Cut, 4K HDR or 1080p, with its length. Play uses the one you pick.
- Age advice. A Settings switch shows Common Sense Media's or MDBList's age next to the rating, with the source named. It's advice, not a certificate. The switch is saved on Silo for this profile.

## 0.11.0

Features from a full read of Silo's API docs, wired to the server's own endpoints.

- Can't decide? A button on Home opens Silo's Watch Tonight picks, one big title at a time, with why it's here. For you mixes taste picks; Pick up again shows what you started. Next pick moves on, and a passed title doesn't come back.
- Shuffle. Series pages, collections and All Films or All Series offer Shuffle. Silo picks each item and nothing repeats until the whole series, collection or library has played. Each pick starts from the beginning.
- Rows of collections on Home. Rows an admin builds from collections in Silo, such as Pixar or Christmas, now show. Before, the app dropped them.
- For You rows from Silo. Silo's per-profile rows, such as "Because You Enjoy Crime", sit under the first row on Home when recommendations on Home are on.
- Clear progress. The card menu on a part-watched film or episode clears the resume point without marking it unwatched.
- Episodes left. A series you started shows "3 left" in the corner.
- Smarter skipping. The player reads every marked range in a file: a cold-open recap, two intros, a mid-credits scene. Intro skip follows the profile's Silo setting: never, ask or always. Auto-skip recap and credits from Silo apply too.
- Spoiler hiding follows the profile's Silo setting for unwatched episode images and synopses, as well as the app's own.

## 0.10.0

- Collections in My List. Your own Silo collections show as tiles, lists synced from MDBList included. Open one for its titles in the list's order.
- Add from MDBList. With MDBList connected in Silo's Watch Providers, pick any list on your account, private or liked, and Silo adds it as a collection and keeps it in sync. Lists already added are not offered again.

## 0.9.0

The rest of the 0.8 roadmap. Scores and the path to 10 are in [docs/usability-0.9.md](docs/usability-0.9.md).

- A to Z rail. Sort any grid A to Z and press Right to jump by letter. Back returns to the start of the list.
- Titles under posters, in Settings.
- Tomatometer and audience score ranges in Filter: 90% and up, 75% and up, Fresh, Rotten. They show when your server holds those scores.
- Your audio and subtitle choice carries to the next episode when the language matches. Subtitles Off stays off.
- A film paused under the Fire TV screensaver picks up where you left it.
- Home keeps focus when a row refreshes. Back on a row scrolled right returns to its first card.
- Title pages open at once on Back. Mark watched, Not interested and My List confirm or say when Silo failed.
- Episodes panel in the player with season chips. Voice search fills the search box.
- Faster on a Fire TV Stick: lighter hero art, fewer art queries on Categories, cheaper fades, a Baseline Profile.

## 0.8.0

A usability pass from a full D-pad audit and research across Plex, Jellyfin, Wholphin, Moonfin, Emby, Infuse and Kodi. The report, with sources, scores and the roadmap, is in [docs/usability-0.8.md](docs/usability-0.8.md).

- Back returns to the poster you opened, in grids, lists and search. Panels keep focus inside and hand it back to what opened them when they close.
- Series pages show season chips and an episode shelf under the buttons, opening on the next episode.
- The audio and subtitle panel scrolls, so long track lists no longer run off screen. Long season lists and collections scroll too.
- The Play key plays from any card. "OK on a title: Play at once" works in grids and search.
- Player: one Back leaves the loading and error screens, FF can't jump a resumed film to 0:00, "countdown Off" is honoured, OK on the bar pauses, captions rise above the controls.
- Score sorts show only when most titles carry the score. Search starts on "a" and has a Clear key.
- The update offer waits in Settings instead of taking focus.

## 0.7.0

- Sorts turn round. Press the chosen sort chip again to flip it: newest first or oldest first, highest score or lowest, A to Z or Z to A. This works on All Films, All Series, every filter grid and every list.
- IMDb score ranges in Filter: 8 and up, 7 and up, 7 to 8, 6 to 7, under 6, or Choose a range with your own from and to. Combine a range with genre, year, language and watched state.
- Score sorts only show when Silo holds the scores. Tomatometer and Metacritic need the Silo admin setting for extra rating sources and a ratings plugin. Without them the chip stays hidden instead of sorting A to Z.
- Trailer button on every title page. A trailer file on the server plays in the app. A YouTube trailer opens in the YouTube app. With neither, Aurora asks Silo to look for one.
- Down from the buttons on a series page opens its episodes.
- Clearer names. Films: Added to server, Release date. Series: Episode aired, Episode added to server, Series added to server, Premiere date. Rows: Just Aired on TV, New Episodes on Your Server, New Series on Your Server.
- Settings and every page take focus when you pick them from the side menu, so Right and OK work at once.
- Polish from a full screen walk: "1 title", shorter request labels on posters, clearer library tiles, rows fade under the Categories chips, title-page buttons no longer run off screen, episode dates read "Aired 14 May 2024".

## 0.6.6

- Right on the side menu always returns to the page, to the card you left. On Categories the open menu covers the first column of tiles, and Right did nothing.

## 0.6.5

- Emby-style loading: the TV no longer downloads your library. It keeps your newest 400 films and newest 400 series, plus the 200 best-rated titles in each of your three favourite film and series genres, read in pages of 200. The first load takes seconds on any server size, and recommendations reach back years.
- Films and Series open with rows straight from Silo: Recently Added and New Releases for films, Latest Episodes, New Episodes on Your Server and Recently Added for series. These cover the whole server.
- Every grid (All Films, All Series, categories, filters) shows Silo's first 100 titles at once, fetches the next 100 straight away and stays a page ahead as you scroll.
- Lists on Categories marked Whole server (genres, countries, decades, languages, studios and channels, 4K, HDR, your library) sort across everything Silo holds. Lists built on story keywords or critics' scores sort the titles on the TV.
- Search still covers everything.

## 0.6.4

- Servers of any size: the TV keeps at most 12,000 titles for lists and recommendations, sampled evenly across every library. A 59,000 title server no longer stalls Categories, Films or Series. Lists build off the main thread, and the saved copy writes in the background.
- 138 Netflix-style categories on Categories, from Action comedies and Anime dramas to Film noir, Korean TV and Christmas family films. Each is a live Silo query, so it covers the whole server. Categories whose genre Silo never uses stay hidden; empty ones say so.
- Genres, Decades and Languages rows on Categories, also straight from Silo.
- "Jump to" reaches every row on Categories.

## 0.6.3

- When Silo refuses to play a title, the screen shows Silo's own reason and code instead of "can't reach your server".
- Turning subtitles off during a film no longer breaks playback. Aurora sent Silo a track number of -1, which Silo refuses.

## 0.6.2

- Films, Series and Categories open on libraries of 5,000 titles and more. The first load shows a running count, later launches open at once from a copy saved on the TV and refresh in the background.
- Keyword lists build about four times faster. Titles shared by several libraries (Movies, Movies - 4K, Remux) download once.
- Categories starts with a Libraries row: every Silo library, all films, all series, kids and family, and animation. Each opens a server-paged grid straight away.
- Release builds can carry a built-in server address (never committed), so a new TV asks only for a username and password.
- Settings > Change server signs out and lets you type a new address. No reinstall needed.
- The app checks GitHub once a day and offers new versions. Nothing installs without OK.

## 0.6.1

- New name: Aurora. Updates install over 0.6.0, sign-in and settings stay.
- A temporary password from Silo no longer leaves the TV stuck. Aurora explains how to set a new one on a phone first.
- Releases publish aurora.apk under a fixed name, so the download link above never changes.
- tools/emby-to-silo copies Emby users to Silo accounts. See its README.

## 0.6.0

Security
- Releases are signed with a private key. The old public debug key is gone. Uninstall 0.5.x once before installing 0.6.0: Fire OS refuses an update signed with a different key. Sign in again afterwards.
- The updater installs only an APK whose SHA-256 matches the checksum published with the release, whose package and signer match the installed app, and whose version is newer.
- User-installed certificates are no longer trusted. Stream addresses no longer carry your account token.

Playback
- Styled ASS and SSA subtitles drawn by libass on the Fire TV.
- Dolby Vision profile 7, and Dolby Vision files that also carry HDR10+ on the Stick 4K, 4K Max and 4K Plus, play as HDR10 instead of freezing or turning purple.
- Frame-rate matching switches the TV before the picture starts, and tells 23.976 from 24.
- Subtitles and audio pick the exact track. On a direct stream, audio changes without restarting.
- A paused film keeps its session. If Silo drops it, playback reopens where you were.
- Alexa can play, pause and seek. Night mode softens loud scenes. Playback > Stream shows direct play or transcode, and why.

Everywhere
- Larger text, Reduce motion, screen reader labels, My List confirmations, row positions, genre and category jumps, recent searches, calibrated match scores, and Settings > About this Fire TV.
- Films, Series and Browse page through any size of library.
- Fixed a crash on Fire OS 6 (Fire TV Stick 4K, 2018).
