"""Writes guide.html and guide.txt: one small action per card, for people who never installed an app on a TV."""
import html
import os

SERVER = os.environ.get("GUIDE_SERVER", "silo.example.com")
CODE = os.environ.get("GUIDE_DOWNLOADER_CODE", "8022827")
FIRST, _, REST = SERVER.partition("-")
e = html.escape

LOGO = '<div class="mark"><svg viewBox="0 0 60 60"><rect x="4" y="14" width="13" height="42" rx="6.5" fill="#4fd8a4"/><rect x="23" y="4" width="13" height="52" rx="6.5" fill="#fff"/><rect x="42" y="22" width="13" height="34" rx="6.5" fill="#a07cf0"/></svg>Ethan Aura</div>'


# ------------------------------------------------------------------ the remote

def remote(lit=(), note="", whole=False):
    """A Fire TV remote with the buttons in [lit] glowing, its upper part unless [whole]. Names: mic, up, down, left, right, ok, back, home."""
    lit = (lit,) if isinstance(lit, str) else lit
    on = lambda n: "on" if n in lit else ""
    arrow = lambda n, d: f'<path class="ar {on(n)}" d="{d}"/>'
    return f'''<div class="rem"><svg viewBox="0 0 200 {560 if whole else 336}">
<rect class="body" x="20" y="4" width="160" height="552" rx="44"/>
<circle class="b" cx="62" cy="48" r="13"/><path class="ic" d="M62 41v8M57 44a7 7 0 1 0 10 0"/>
<circle class="b {on('mic')}" cx="100" cy="92" r="27"/><g class="ic {on('mic')}"><rect x="94" y="77" width="12" height="18" rx="6"/><path d="M89 91a11 11 0 0 0 22 0M100 102v6"/></g>
<circle class="ring {'on' if set(lit) & {'ring'} else ''}" cx="100" cy="200" r="62"/>
{arrow('up', 'M100 146l9 10h-18z')}{arrow('down', 'M100 254l9-10h-18z')}{arrow('left', 'M46 200l10-9v18z')}{arrow('right', 'M154 200l-10-9v18z')}
<circle class="ok {on('ok')}" cx="100" cy="200" r="33"/>
<circle class="b {on('back')}" cx="55" cy="300" r="19"/><path class="ic {on('back')}" d="M62 306v-3a6 6 0 0 0-6-6h-9m5-5l-5 5 5 5"/>
<circle class="b {on('home')}" cx="100" cy="300" r="19"/><path class="ic {on('home')}" d="M91 301l9-8 9 8M94 299v9h12v-9"/>
<circle class="b" cx="145" cy="300" r="19"/><path class="ic" d="M138 295h14M138 300h14M138 305h14"/>
<circle class="b" cx="55" cy="352" r="19"/><circle class="b" cx="100" cy="352" r="19"/><circle class="b" cx="145" cy="352" r="19"/>
<path class="ic f" d="M57 346l-8 6 8 6zM64 346l-8 6 8 6zM95 345l11 7-11 7zM143 346l8 6-8 6zM136 346l8 6-8 6z"/>
<rect class="b" x="82" y="386" width="36" height="78" rx="18"/><path class="ic" d="M94 404h12M100 398v12M94 446h12"/>
<text x="100" y="520">fire tv</text></svg>{f'<div class="rn">{note}</div>' if note else ''}</div>'''


# ----------------------------------------------------------------- the screens

def tv(inner):
    return f'<div class="tvw"><div class="tv"><div class="scr">{inner}</div></div><div class="stand"></div></div>'


def shot(name, zoom=1, x=0, y=0):
    """The app's own page, or the part which matters: [zoom] times as large, from [x], [y] in hundredths of the page."""
    return tv(f'<img src="guide-{name}.png" style="width:{zoom * 100}%;height:{zoom * 100}%;margin:{-y * zoom * 0.5625:.1f}% 0 0 {-x * zoom:.1f}%">')


def keys(name):
    """The app's letters, all of them, as large as the card allows: the page from 42 to 93 across and 14 to 86 down."""
    w = 1290
    return (f'<div class="tvw"><div class="tv" style="width:{w * 0.51 + 20:.0f}px;height:{w * 0.5625 * 0.72 + 20:.0f}px"><div class="scr">'
            f'<img src="guide-{name}.png" style="width:{w}px;height:auto;margin:{-w * 0.5625 * 0.14:.0f}px 0 0 {-w * 0.42:.0f}px"></div></div><div class="stand"></div></div>')


def menu(title, rows, sel, side=""):
    """A Fire TV settings page: [rows] are texts or (text, value) pairs, [sel] the one that is lit."""
    out = ""
    for r in rows:
        t, v = r if isinstance(r, tuple) else (r, "")
        out += f'<div class="mi {"sel" if t == sel else ""}"><span>{e(t)}</span>{f"<b>{e(v)}</b>" if v else ""}</div>'
    return tv(f'<div class="ftv"><div class="mt">{e(title)}</div><div class="mb"><div class="ml">{out}</div><div class="ms">{side}</div></div></div>')


def say(words, screen):
    return f'<div class="talk"><div class="say">“{e(words)}”</div>{screen}</div>'


def phone(inner, url=SERVER):
    bar = f'<div class="url">{e(url)}</div>' if url else ""
    return f'<div class="phone"><div class="pscr">{bar}{inner}</div></div>'


def field(name, text, new=False):
    return f'<div class="fld {"new" if new else ""}"><span>{e(name)}</span><div>{e(text)}</div></div>'


def with_remote(lit, screen, note=""):
    return f'<div class="pair">{remote(lit, note)}{screen}</div>'


# ------------------------------------------------------------------- the steps
# (part, place, title, how, picture, now you see, not the same?)

P, T, B = "phone", "tv", "both"
ARROW = '<svg class="dl" viewBox="0 0 48 48"><path d="M24 8v24M13 23l11 11 11-11"/></svg>'
orange = f'<div class="app sel">{ARROW}<i>Downloader</i></div>'

steps = [
    ("On your phone", P, "Open this page on your phone",
     ["Open the app you use for the internet, such as Safari or Chrome.", f"Tap the bar for the address. Type <b class='key'>{e(SERVER)}</b>"],
     phone('<div class="ph">Sign in</div>' + field("Username", "") + field("Password", "") + '<div class="btn off">Sign in</div>'),
     "A page with two boxes: Username and Password.",
     "Another page opens? Check each letter and the dots."),
    ("On your phone", P, "Sign in",
     ["Type the username and the password from my message.", "Tap <b>Sign in</b>."],
     phone('<div class="ph">Sign in</div>' + field("Username", "from my message", True) + field("Password", "from my message", True) + '<div class="btn">Sign in</div>'),
     "A page called “Choose a new password”.",
     "Films appear straight away? Good. Go to step 4."),
    ("On your phone", P, "Choose your own password",
     ["First box: the password from my message.", "Second and third box: your new password, 8 letters or more. <b>Write it on paper.</b>", "Tap <b>Save password</b>."],
     phone('<div class="ph">Choose a new password</div>' + field("Temporary password", "from my message") + field("New password", "your own", True) + field("Confirm new password", "your own again", True) + '<div class="btn">Save password</div>', ""),
     "Films on your phone, or a page with names.",
     "“Passwords do not match”? Type your new one again."),

    ("Get the TV ready", T, "Say “Go to Settings”",
     ["Hold down the <b>microphone button</b>. Say the words. Let go."],
     with_remote("mic", say("Go to Settings", tv('<div class="ftv"><div class="mt">Settings</div><div class="grid"><div>Network</div><div>Display &amp; Sounds</div><div>Applications</div><div>Preferences</div><div class="sel">My Fire TV</div><div>Accounts</div></div></div>')), "Hold down"),
     "The Settings page of your Fire TV.",
     "No voice? Press Home. Choose the cog at the top. On a newer Fire TV choose the three lines, then Settings."),
    ("Get the TV ready", T, "Open “My Fire TV”",
     ["Press the arrows until <b>My Fire TV</b> lights up.", "Press the <b>middle button</b> once."],
     with_remote(("ring", "ok"), tv('<div class="ftv"><div class="mt">Settings</div><div class="grid"><div>Network</div><div>Display &amp; Sounds</div><div>Applications</div><div>Preferences</div><div class="sel">My Fire TV</div><div>Accounts</div></div></div>'), "Arrows, then middle"),
     "A list with About at or near the top.",
     "On some televisions the name is “Device &amp; Software”."),
    ("Get the TV ready", T, "Open “About”",
     ["Press the arrows until <b>About</b> lights up.", "Press the <b>middle button</b> once."],
     with_remote(("ring", "ok"), menu("My Fire TV", ["About", "Legal &amp; Compliance".replace("&amp;", "&"), "Sleep", "Restart"], "About"), "Arrows, then middle"),
     "The name of your Fire TV on the top line.", ""),
    ("Get the TV ready", T, "Check for the words “Fire OS”",
     ["Press nothing. Read the text on the right of your TV."],
     '<div class="stack">' + menu("About", ["Fire TV Stick 4K", "Storage", "Network", "Check for Updates"], "Fire TV Stick 4K", '<div class="big">Software Version</div><mark>Fire OS 7.7.1.1</mark>')
     + '<div class="yn"><div class="y"><b>Fire OS 6, 7, 8 or 14</b>Good. Go to the next step.</div><div class="n"><b>OS 1, or Fire OS 5</b>Stop here. Send me a photo. Our app does not run on this one.</div></div></div>',
     "", "The words are missing? Move down the list to “Check for Updates” and look again."),
    ("Get the TV ready", T, "Press the middle button 7 times",
     ["Move up to the <b>top line</b>, the name of your Fire TV.", "Press the <b>middle button</b> 7 times, fast."],
     with_remote("ok", menu("About", ["Fire TV Stick 4K", "Storage", "Network", "Check for Updates"], "Fire TV Stick 4K", '<div class="toast">You are now a developer</div>'), "7 times"),
     "A short message about “developer”. This opens a hidden menu. Nothing else changes.",
     "No message? Check the top line is lit. Press 7 times again."),
    ("Get the TV ready", T, "Say “Downloader”",
     ["Hold down the <b>microphone button</b>. Say the word. Let go.", "Move to the <b>orange</b> picture with a white arrow. Press the <b>middle button</b>."],
     with_remote(("mic", "ok"), say("Downloader", tv(f'<div class="ftv"><div class="mt">Apps</div><div class="apps">{orange}<div class="app"></div><div class="app"></div></div></div>')), "Hold down. Then middle"),
     "A page about Downloader, by AFTVnews.",
     "No voice? Press Home, choose the magnifying glass and type “downloader”. Others look alike: only the orange one is right."),
    ("Get the TV ready", T, "Press “Get”. Then wait",
     ["Press the <b>middle button</b> on <b>Get</b>. On some Fire TVs the button says Download.", "Wait until the button says <b>Open</b>. <b>Do not press Open yet.</b>"],
     with_remote("ok", tv(f'<div class="ftv"><div class="pg">{orange}<div><div class="mt">Downloader</div><div class="mu">Free, by AFTVnews</div><div class="seq"><span class="bt">Get</span><i>→</i><span class="bt gh">Open</span></div></div></div></div>'), "Once"),
     "The button changes to Open.",
     "The button says Open from the start? Good. Go to the next step."),
    ("Get the TV ready", T, "Open “Developer options”",
     ["Say “<b>Go to Settings</b>” again. Open <b>My Fire TV</b> again.", "There is a new line now: <b>Developer options</b>. Move to it. Press the <b>middle button</b>."],
     with_remote(("mic", "ring", "ok"), menu("My Fire TV", ["About", ("Developer options", "NEW"), "Legal & Compliance", "Sleep"], "Developer options"), "As in steps 4 and 5"),
     "A short list.",
     "No new line? Do step 8 again."),
    ("Get the TV ready", T, "Open “Install unknown apps”",
     ["Press the arrows until <b>Install unknown apps</b> lights up.", "Press the <b>middle button</b> once."],
     with_remote(("ring", "ok"), menu("Developer options", [("ADB debugging", "OFF"), "Install unknown apps"], "Install unknown apps"), "Arrows, then middle"),
     "A list of apps with Downloader in it.",
     "The line says “Apps from Unknown Sources”? Switch it to ON, say yes, and go to step 14."),
    ("Get the TV ready", T, "Switch Downloader to ON",
     ["Move to <b>Downloader</b>. Press the <b>middle button</b> once."],
     with_remote(("ring", "ok"), menu("Install unknown apps", [("Downloader", "ON"), ("Silk Browser", "OFF")], "Downloader"), "Once"),
     "The word ON beside Downloader.",
     "The list is empty? Go back to About, press “Check for Updates”, then look again."),

    ("Get Ethan Aura", T, "Say “Open Downloader”",
     ["Hold down the <b>microphone button</b>. Say the words. Let go.", "A question appears? Choose <b>Allow</b>. A message appears? Choose <b>OK</b>."],
     with_remote(("mic", "ok"), say("Open Downloader", tv(f'<div class="ftv dlp"><div class="mt">{ARROW}Downloader</div><div class="mu">Enter a URL or Search Term</div><div class="box"></div><span class="bt or">Go</span></div>')), "Hold down"),
     "A page with one long white box.", ""),
    ("Get Ethan Aura", T, "Type this number",
     [f"Press the <b>middle button</b> on the white box. Type <b class='key'>{e(CODE)}</b>", "Press <b>Go</b>. Wait."],
     with_remote(("ring", "ok"), tv(f'<div class="ftv dlp"><div class="mt">{ARROW}Downloader</div><div class="mu">Enter a URL or Search Term</div><div class="box">{e(CODE)}</div><span class="bt or">Go</span></div>'), "Arrows, then middle"),
     "A bar fills up. Then a question about installing.",
     f"Another page opens? Press Back and check the number: {e(' '.join([CODE[:3], CODE[3:5], CODE[5:]]))}."),
    ("Get Ethan Aura", T, "Press “Install”",
     ["Move to <b>Install</b>. Press the <b>middle button</b>. Wait, up to a minute."],
     with_remote(("ring", "ok"), tv('<div class="ftv mid">' + LOGO + '<div class="q">Do you want to install this app?</div><div class="seq"><span class="bt gh">Cancel</span><span class="bt">Install</span></div></div>'), "Once"),
     "The words “App installed”.",
     "Your TV says no? Do steps 11, 12 and 13 again, then 14."),
    ("Get Ethan Aura", T, "Press “Open”",
     ["Move to <b>Open</b>. Press the <b>middle button</b>."],
     with_remote(("ring", "ok"), tv('<div class="ftv mid">' + LOGO + '<div class="q">App installed</div><div class="seq"><span class="bt gh">Done</span><span class="bt">Open</span></div></div>'), "Once"),
     "Ethan Aura, with mountains and a night sky.",
     "You pressed Done? Hold the microphone button and say “Open Ethan Aura”."),

    ("Sign in on the TV", T, "Choose “Enter address manually”",
     ["The line is lit already. Press the <b>middle button</b> once."],
     with_remote("ok", shot("1-connect", 1.9, 41, 25), "Once"),
     "A page with letters.", "Another line is lit? Use the arrows first."),
]

if REST:
    crop = lambda n, t, i: f'<div class="crop"><b>{i}</b><div class="cw"><img src="guide-{n}.png"></div><span>{t}</span></div>'
    steps += [
        ("Sign in on the TV", T, f"Type {FIRST}",
         ["Move to a letter. Press the <b>middle button</b>. Then the next letter.", "The dot is in the bottom row."],
         with_remote(("ring", "ok"), keys("1-first"), "Arrows, then middle"),
         f"The words {e(FIRST)} in the top box.",
         "A wrong letter? Move to the key with the small cross, right above the letters, and press once."),
        ("Sign in on the TV", T, "Now the little line: -",
         ["The line hides behind another key. Press these three keys, in this order."],
         '<div class="crops">' + crop("1-symbols", "Bottom row", 1) + crop("1-hyphen", "Top row, the fourth", 2) + crop("1-letters", "Bottom row", 3) + "</div>",
         f"The words {e(FIRST)}- in the top box, and your letters are back.", ""),
        ("Sign in on the TV", T, f"Type {REST}",
         [f"Check the top box. Every letter counts: <b class='key'>{e(SERVER)}</b>", "Move right to <b>Connect</b>. Press the <b>middle button</b>."],
         with_remote(("ring", "ok"), keys("1-address"), "Arrows, then middle"),
         "A page with a number and a black and white square.",
         "Red words appear? One letter is wrong. Check the top box again."),
    ]
else:
    steps.append(("Sign in on the TV", T, f"Type {SERVER}",
                  ["Move to a letter. Press the <b>middle button</b>. Then the next letter.", "Move right to <b>Connect</b>. Press the <b>middle button</b>."],
                  with_remote(("ring", "ok"), keys("1-address"), "Arrows, then middle"),
                  "A page with a number and a black and white square.", "Red words appear? One letter is wrong."))

steps += [
    ("Sign in on the TV", B, "Point your phone at the TV",
     ["Open the <b>camera</b> on your phone. Point at the square on <b>your TV</b>.", "Tap the link on your phone."],
     '<div class="aim">' + tv('<img src="guide-2-code.png"><div class="hide">Use the square on your TV</div>') + '<div class="cam"><div><span></span></div><i>Tap the link</i></div></div>',
     "A page on your phone: “Allow Fire TV to sign in?”",
     f"No link? Open {e(SERVER)}/activate on your phone and type the number from your TV. Asked to sign in? Use your username and your new password."),
    ("Sign in on the TV", P, "Tap “Approve sign-in”",
     ["Look at the number on your phone and on your TV. They are the same.", "Tap <b>Approve sign-in</b>."],
     phone('<div class="ph">Allow Fire TV to sign in?</div><div class="mu2">Make sure this code matches</div><div class="num">4821 7730</div><div class="btn">Approve sign-in</div><div class="btn gh">Decline</div><div class="mu2">Your own number is different.</div>', ""),
     "“Done” on your phone. Your TV moves on by itself.",
     "“This code expired”? Take the new number on your TV and do step {prev} again."),
    ("Sign in on the TV", T, "Choose your name",
     ["Move to your name. Press the <b>middle button</b>."],
     with_remote(("ring", "ok"), shot("3-profiles", 1.22, 9, 3), "Arrows, then middle"),
     "Films and series. You are done.",
     "No names, only films? Also good. You are done."),
]

# ------------------------------------------------------------------- the pages

N = len(steps)
parts = list(dict.fromkeys(s[0] for s in steps))
WHERE = {P: "On your phone", T: "On the TV", B: "Phone and TV"}
strip = lambda s: html.unescape(__import__("re").sub(r"<[^>]+>", "", s))

cards = [f'''<section class="card cover">{LOGO}
<h1>Ethan Aura on your Fire TV</h1>
<p>{N} small steps. About half an hour. You do this once.</p>
<div class="two"><div><h2>You need</h2><ul><li>Your TV, switched on</li><li>The Fire TV remote</li><li>Your phone</li><li>My message with your username and password</li></ul></div>
<div><h2>How to use this</h2><ol><li>Do one step.</li><li>Look at your TV. Same as the picture?</li><li>Go to the next step.</li></ol></div></div>
<div class="help">Stuck? Stop there. Take a photo of your TV and send me the photo with the step number.</div></section>''',
f'''<section class="card know"><h1>The five buttons you need</h1>
<div class="legend">{remote(("mic", "ring", "ok", "back", "home"), whole=True)}
<div><div class="l" style="top:40px"><b>Microphone</b>Hold down, speak, let go.</div>
<div class="l" style="top:190px"><b>Arrows</b>The big ring. Press its edge to move up, down, left or right.</div>
<div class="l" style="top:330px"><b>Middle button</b>Means “yes, this one”.</div>
<div class="l" style="top:486px"><b>Back</b>The bent arrow. One page back.</div>
<div class="l" style="top:620px"><b>Home</b>The little house. Back to the start.</div></div></div>
<div class="note">On your TV, one thing is always brighter than the rest. The middle button opens the bright one.</div></section>''']
# What only the picture says, for the words on their own.
SPOKEN = {
    "Check for the words “Fire OS”": ["Fire OS 6, 7, 8 or 14: good. Go to the next step.", "OS 1, or Fire OS 5: stop here and send me a photo. Our app does not run on this one."],
    "Now the little line: -": ["First key: #+= in the bottom row.", "Second key: - in the top row, the fourth.", "Third key: abc in the bottom row."],
}
text = [f"ETHAN AURA ON YOUR FIRE TV", "", f"{N} small steps. About half an hour. Do one step, look at your TV, then do the next.",
        "Stuck? Stop there. Send me a photo of your TV and the step number.", ""]
last = None
for i, (part, place, title, how, pic, see, other) in enumerate(steps, 1):
    other = other.replace("{prev}", str(i - 1))
    bars = "".join(f'<i class="{"done" if parts.index(p) < parts.index(part) else "now" if p == part else ""}">{e(p)}</i>' for p in parts)
    lis = "".join(f"<li>{h}</li>" for h in how)
    foot = (f'<div class="see"><b>Now you see</b>{see}</div>' if see else "") + (f'<div class="oth"><b>Not the same?</b>{other}</div>' if other else "")
    cards.append(f'''<section class="card"><div class="bars">{bars}</div>
<div class="top"><span class="no">{i}</span><span class="of">of {N}</span><span class="at at-{place}">{WHERE[place]}</span></div>
<h1>{e(title)}</h1><ul class="how">{lis}</ul><div class="vis">{pic}</div>{foot}</section>''')
    if part != last:
        text += [part.upper(), ""]; last = part
    text += [f"{i}. {title}"] + [strip(h) for h in how] + SPOKEN.get(title, []) + ([f"Now you see: {strip(see)}"] if see else []) + ([f"Not the same? {strip(other)}"] if other else []) + [""]
cards.append(f'''<section class="card cover end">{LOGO}<h1>Done. Enjoy.</h1>
<div class="tvc"><div class="tvw"><div class="tv"><div class="scr"><img src="guide-4-home.png"></div></div><div class="stand"></div></div></div>
<div class="two"><div><h2>Next time</h2><ul><li>Hold the microphone button.</li><li>Say “Open Ethan Aura”.</li></ul></div>
<div><h2>An update?</h2><ul><li>The app asks now and then.</li><li>Choose the update, then Install.</li></ul></div></div>
<div class="help">Something wrong? Send me a photo of your TV.</div></section>''')
text += ["DONE", "Next time: hold the microphone button and say “Open Ethan Aura”."]

open("guide.html", "w").write(f'<!doctype html><meta charset="utf-8"><link rel="stylesheet" href="style.css"><body>{"".join(cards)}')
open("guide.txt", "w").write("\n".join(text) + "\n")
