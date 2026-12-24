# Brief: the benchmark audit at the Fire TV

For a Claude Code session on a computer in the same network as the Fire TV. Read [benchmark-audit-plan.md](benchmark-audit-plan.md) first: sections 3 to 6 hold the rules, the checks and the 14 tasks. [benchmark-audit-desk.md](benchmark-audit-desk.md) holds what is known already.

You measure. You change no code and you give no scores.

## Rules

1. Read only. Install nothing but the agreed Aurora version, and only when the owner says so. Never uninstall, never clear data, never sign out of an app.
2. Never type or ask for a password, a PIN or a code. If an app asks for one, stop and tell the owner.
3. Never buy, rent, subscribe or start a trial. Prime Video and Apple TV offer them on the same screens as films. Before each OK on a title, read the button: go on only for Play, Resume or Watch now.
4. One television plays at a time. The server allows few streams at once per person.
5. Marks and thumbs are left as found. Task 13 removes one title from a row: use one the owner names, and put a saved title back where the app allows it.
6. Raw logs and pictures show the household's titles and the server's address. They stay on the computer, outside the repository. The report names films by kind ("a 4K film, 2 h"), never by title.
7. A figure you did not read is written "not read". Never estimate.

## Setting up (15 minutes)

1. On the Fire TV: Settings, My Fire TV, Developer options, ADB debugging on. The owner accepts the computer on the TV screen.
2. `adb connect <the Fire TV's address>`, then `adb devices`.
3. Note model, Fire OS, memory, the network's speed, and whether the TV itself is on. Sound figures read wrong with the TV asleep.
4. Find the four apps: `adb shell pm list packages | grep -iE "netflix|avod|firebat|apple|aurora|silo"`, plus the package of the build under test if it has another name. Note each version: `adb shell dumpsys package <name> | grep versionName`.
5. A phone on a stand films the whole TV at 240 frames a second, with the remote in the picture for key presses. If the owner has none, say so in the report and leave B4 "not read".

## Order of work

Do Aurora first, then each rival, each on its own page of notes. Take a five minute pause after the Fire TV restarts, since it loads some apps ahead of time and flatters the first one opened.

| Step | Checks | How | Runs |
|---|---|---|---|
| 1 | B1, B2 | `adb shell am force-stop <name>`, wait 10 s, `adb shell am start -W -n <name>/<activity>`, read TotalTime. Warm: press Home, wait 10 s, start again. | 50 cold, 20 warm for Aurora. 10 each for rivals. |
| 2 | B3 | Camera: icon pressed to a Home which answers a key | 10 for Aurora, 5 for rivals |
| 3 | B5 | Reset with `adb shell dumpsys gfxinfo <name> reset`, walk: 10 down, 10 right, open a title, Back, five times. Then `adb shell dumpsys gfxinfo <name>`. An empty answer means the app draws its own way: use the camera. | 2 walks |
| 4 | A1, A2, A5, G2 | Camera: OK on Play to the first moving picture. Note when it turns sharp. Mix 4K and 1080p, short and long. | 20 starts for each app |
| 5 | A3, A4 | One film, 30 minutes, hands off. Camera or a person notes each stop. | 1 for each app |
| 6 | A6, F2 | Jump 10 minutes ahead, five times, and 10 back, five times | 10 |
| 7 | A8, F1 | End of one episode into the next. Then presses to subtitles, sound track, minute 45, a chapter. | 5, then once |
| 8 | B6, B7 | After 10 minutes of film: `adb shell dumpsys meminfo <name>`, TOTAL PSS. Press Home, wait 60 s, read again. | 5 for Aurora, 1 for rivals |
| 9 | D1 | The 14 tasks, presses and seconds, always from the app's Home | Once each, twice where the first went wrong |
| 10 | D3 | Ten film names both the app and the household know, three misspelt. Letters typed until the film shows. | 10 |
| 11 | E1, E4 | Stop an episode on the TV, open the phone, read the place. Then the other way. | 3 |
| 12 | G1, G3 | The TV's own info panel during a Dolby Vision film, an HDR10 film and an SDR film. `adb shell dumpsys audio` for the sound. | 3 films for each app where they have them |
| 13 | C2 | After each start: is this the film, version, sound and subtitle picked? | All starts |
| 14 | C5 | Aurora's own update: Settings, Updates. Film the screen from the press to the end. Note every window which opens and every one which does not. | Once |

Silo's own Android TV app takes steps 4 and 6 only, on the same films as Aurora.

## The 20 minute walk through the rivals

These cells of the desk report hold a question mark. For each of Netflix, Apple TV and Prime Video, note yes, no or partly, with the presses it took:

- skip intro, skip recap, a "still watching" question
- a countdown to the next episode, and a switch for it on the TV
- chapters or scenes, pictures while you scrub, an episode list in the player
- sleep timer, picture size, subtitle timing, who an actor is
- hard of hearing subtitles and audio description told apart in the list
- a Top 10, a reason under a suggestion, a voice button inside search
- a notice for a new episode

## By ear (30 minutes, with the owner)

Settings, Accessibility, VoiceView on. With eyes shut, in each app: open it, find a named film, play it, turn subtitles on, leave. Note where the voice went silent, said the wrong thing, or named a button with no meaning. Turn VoiceView off again.

## What to hand back

One Markdown file with:
1. Device, versions, network, date.
2. One table for each step: every run, the middle value, the slowest tenth.
3. The walk's answers.
4. Faults seen, each with the time, what was pressed and what happened.
5. What was not read, and why.

No titles, no server address, no names of people.
