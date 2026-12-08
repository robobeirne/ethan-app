import html
import os
SERVER=os.environ.get("GUIDE_SERVER","silo.example.com")
CODE=os.environ.get("GUIDE_DOWNLOADER_CODE","8022827")
URL="github.com/robobeirne/ethan-app/releases/latest/download/ethan-aura.apk"
A="#FF5A3C"

def tv(inner, label=None):
    return f'''<div class="tvwrap"><div class="tv"><div class="scr">{inner}</div></div><div class="stand"></div>{f'<div class="cap">{label}</div>' if label else ''}</div>'''

def shot(src, crop=None):
    style = f'object-position:{crop}' if crop else ''
    return f'<img class="shot" src="{src}" style="{style}">'

def phone(inner):
    return f'<div class="phone"><div class="notch"></div><div class="pscr">{inner}</div></div>'

def menu(title, items, sel, crumbs=""):
    rows="".join(f'<div class="mi {"sel" if i==sel else ""}"><span>{html.escape(t)}</span>{f"<b>{html.escape(v)}</b>" if v else ""}</div>' for i,(t,v) in enumerate(items))
    return f'<div class="ftv"><div class="crumb">{crumbs}</div><div class="mt">{title}</div><div class="ml">{rows}</div></div>'

def card(n, total, kind, title, lines, visual, tip=None):
    ls="".join(f"<li>{l}</li>" for l in lines)
    badge = f'<div class="step"><span>{n}</span> of {total}</div>' if n else ''
    return f'''<section class="card">
<div class="top">{badge}<div class="kind k-{kind}">{ {"tv":"On the Fire TV","phone":"On your phone","both":"Fire TV + phone","start":"Before you start"}[kind] }</div></div>
<h1>{title}</h1><ol>{ls}</ol>
<div class="vis">{visual}</div>
{f'<div class="tip">{tip}</div>' if tip else ''}
<div class="foot"><img src="logo.png"></div>
</section>'''

T=8
cards=[]
cards.append(f'''<section class="card cover">
<img class="logo" src="logo.png">
<h1 class="big">Moving from Emby<br>to Silo</h1>
<p class="lead">Watch everything on your Fire TV with our new app, <b>Ethan Aura</b>. Eight short steps, about 15 minutes.</p>
<div class="need"><div class="nh">You need</div>
<div class="ni"><span class="dot"></span>Your Fire TV and its remote</div>
<div class="ni"><span class="dot"></span>Your phone</div>
<div class="ni"><span class="dot"></span>The username and temporary password I sent you</div></div>
<p class="small">Your old Emby app stops working once we switch off Emby. Your watch history comes with you.</p>
</section>''')

# 1 phone sign in
p1 = phone(f'''<div class="url">🔒 {SERVER}</div><div class="papp"><div class="pl">Silo</div>
<div class="fld"><span>Username</span><div>your username</div></div>
<div class="fld"><span>Password</span><div>••••••••••••</div></div>
<div class="btn">Sign in</div>
<div class="arrow">then</div>
<div class="fld hl"><span>New password</span><div>choose your own</div></div>
<div class="btn">Save</div></div>''')
cards.append(card(1,T,"phone","Sign in to Silo on your phone",[
 f"Open the web browser and go to <b class='mono'>{SERVER}</b>",
 "Sign in with your username and the temporary password",
 "Choose your own password. Keep it safe, you need it again in step 7"],p1,
 "Tip: tap Share, then <b>Add to Home Screen</b>. Silo then works like an app on your phone too."))

# 2 downloader
dl = tv(f'''<div class="ftv"><div class="search"><span>🔍</span> downloader</div>
<div class="tiles"><div class="tile dl"><div class="dli">↓</div><div>Downloader</div></div><div class="tile ghost"></div><div class="tile ghost"></div><div class="tile ghost"></div></div>
<div class="getrow"><div class="get">Get</div><div class="muted">Free · AFTVnews</div></div></div>''')
cards.append(card(2,T,"tv","Install the Downloader app",[
 "Press <b>Home</b> on the remote, go to <b>Find</b>, then <b>Search</b>",
 "Type <b>downloader</b> and pick the orange <b>Downloader</b> app",
 "Press <b>Get</b> or <b>Download</b>. Wait for it to finish"],dl,
 "Downloader is a free, well-known app. It only fetches our app for you."))

# 3 developer options
m3 = menu("Developer options",[("ADB debugging","OFF"),("Install unknown apps","")],1,"Settings › My Fire TV")
m3b = menu("Install unknown apps",[("Downloader","ON"),("Silk Browser","OFF")],0,"Settings › My Fire TV › Developer options")
cards.append(card(3,T,"tv","Let Downloader install apps",[
 "Press <b>Home</b>, open <b>Settings</b> (the cog), then <b>My Fire TV</b>",
 "Open <b>Developer options</b>, then <b>Install unknown apps</b>",
 "Select <b>Downloader</b> so it says <b>ON</b>"],
 f'<div class="two">{tv(m3)}{tv(m3b)}</div>',
 "No Developer options? In <b>My Fire TV</b> open <b>About</b>, then press Select on your Fire TV's name 7 times. Press Back and it appears."))

# 4 type code
dl4 = tv(f'''<div class="ftv"><div class="dlbar"><span class="dli s">↓</span> Downloader</div>
<div class="muted sm">Enter a URL or Search Term:</div>
<div class="urlbox code">{CODE}</div><div class="go">Go</div></div>''')
cards.append(card(4,T,"tv","Download Ethan Aura",[
 "Open <b>Downloader</b>. Press <b>Allow</b> if it asks",
 f"Select the address box and type the code:<br><b class='mono addr big'>{CODE}</b>",
 "Press <b>Go</b>. The download starts by itself"],dl4,
 f"Code not working? Type <b class='mono'>aftv.news/{CODE}</b> in the same box instead."))

# 5 install
inst = tv('''<div class="ftv center"><div class="appic"><img src="logo.png"></div>
<div class="q">Do you want to install this application?</div>
<div class="row2"><div class="b2">Cancel</div><div class="b2 on">Install</div></div></div>''')
cards.append(card(5,T,"tv","Install it",[
 "Press <b>Install</b> when the Fire TV asks",
 "Press <b>Done</b> when it finishes",
 "Downloader offers to delete the file. Press <b>Delete</b> twice, it is no longer needed"],inst))

# 6 open and enter address
cards.append(card(6,T,"tv","Open Ethan Aura and enter the address",[
 "Press <b>Home</b>, then the <b>Apps</b> button (three squares)",
 "Open <b>Ethan Aura</b>. It sits at the end of your apps",
 f"Choose <b>Enter address manually</b>, type <b class='mono'>{SERVER}</b>, then <b>Connect</b>"],
 tv(shot("guide-1-address.png")),
 "Tip: on Ethan Aura in Apps, press the Menu button (three lines) and choose <b>Move to front</b>."))

# 7 code
cards.append(card(7,T,"both","Approve the TV with your phone",[
 "Ethan Aura shows a code and a square QR code",
 "Point your phone camera at the QR code and tap the link",
 "Sign in if asked, check the code matches, then tap <b>Approve</b>"],
 tv(shot("guide-2-code.png"), "Your code will be different"),
 f"No camera? Go to <b class='mono'>{SERVER}/activate</b> on your phone and type the code from the TV."))

# 8 watch
cards.append(card(8,T,"tv","Pick your profile and watch",[
 "The TV moves on by itself once you approve",
 "Choose your name. That's it",
 "Your history and favourites from Emby show up once I've moved them over"],
 f'<div class="two">{tv(shot("guide-3-profiles.png","50% 42%"),None)}{tv(shot("guide-4-home.png"))}</div>',
 "Stuck? Send me a photo of the TV screen on WhatsApp."))

css=open('style.css').read()
open('guide.html','w').write(f'<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>{"".join(cards)}</body></html>')
print(len(cards))
