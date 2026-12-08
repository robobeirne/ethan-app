# Setup guide for WhatsApp

Nine portrait images (1080x1350) that walk a viewer through Silo on their phone,
then Downloader and Ethan Aura on a Fire TV. The app screens are real renders
from `GuideScreensTest`; the Fire TV and phone screens are drawn.

```sh
GUIDE_SERVER=your-silo-address tools/setup-guide/make.sh
```

Needs Python with Pillow, and Node with Playwright. Images land in `tools/setup-guide/out`,
which git ignores: they show your server address.

Pair with `tools/emby-to-silo/messages.py`, which writes each person's text message.
