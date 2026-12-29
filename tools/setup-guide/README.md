# Setup guide for the family

One small action per picture, for people who never installed an app on a TV: which button to press, what they see next and
what to do when the TV shows something else. 27 portrait pages (1080x1350), one PDF of them all, and the same words as text.

```sh
GUIDE_SERVER=your-silo-address tools/setup-guide/make.sh
```

The pages of the app are real renders from `GuideScreensTest`. The Fire TV, Downloader and phone pages are drawn, with the
words Fire OS, Downloader and Silo's own web page used in December 2026. `SKIP_SCREENS=1` keeps the renders of the last run.
A page with more on it than fits stops the build.

Needs Python with Pillow, and Node with Playwright. The result lands in `tools/setup-guide/out`, which git ignores: it shows your server
address. The square to scan is covered on purpose, since a sample code leads nowhere.

Pair with `tools/emby-to-silo/messages.py`, which writes each person's text message.
