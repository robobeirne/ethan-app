# Set up your Silo server for Aurora

Aurora works with a plain Silo install. Everything below is optional. Each step fills in a part of Aurora that otherwise stays empty or hidden.

You need an administrator login for your Silo server. Menu names follow Silo's admin pages and may differ a little between Silo versions.

## 1. Reach the server from the Fire TV

- At home, Aurora finds Silo on the local network by itself. If your server is not listed, choose "Enter address manually" and type the address you use in a browser, such as `192.168.1.20:8096`.
- Away from home, Aurora only connects over `https`. Put Silo behind a reverse proxy with a certificate, or use a tunnel, and enter the `https://` address.
- Each person signs in with their own Silo account: a code shown on the TV, a QR scan, or username and password.

## 2. Scores: Rotten Tomatoes, Metacritic and more (MDBList)

Aurora shows the scores Silo holds. IMDb and TMDB scores show on every server. Other sources need two things on the server.

Step 1. Add the MDBList provider.

1. Create a free account at https://mdblist.com and copy your API key from its preferences page.
2. In Silo's admin, enter the MDBList API key in the server settings and run the connection check.
3. Enable the MDBList metadata plugin, so Silo asks MDBList for ratings on every matched title.
4. Refresh metadata for your libraries. A large library takes a while.

Step 2. Allow the extra sources.

Silo shows only IMDb and TMDB until an administrator lists more sources in the server setting `catalog.extra_rating_sources`. The value is a comma-separated list of source names, for example:

```
rt_critic
```

Silo's admin lists the names your plugins offer. The API shows the same list at `GET /api/v2/admin/rating-sources`. The change applies within seconds, with no restart.

What you get in Aurora: Tomatometer and audience scores on the billboard, title pages and cards, score filters in Browse, score sorts on All Films and All Series, and score rules in "Make your own row". Aurora hides a score sort or filter while the server holds no such scores.

## 3. Award and list collections

Aurora turns Silo collections into rows and tiles: Oscar Winners, Golden Globe Winners, IMDb Top 250 and so on.

1. In Silo's admin, open the collection templates.
2. Apply the "Awards & Yearly Picks" bundle, or any single template.
3. The award lists come from MDBList, so the MDBList API key from section 2 must be in place first.

Each person is also free to follow their own MDBList lists. In Silo, connect MDBList under Watch providers for the profile. Aurora then offers "Add from MDBList" in My List > Collections.

## 4. Requests

With Silo's request service set up, Aurora's search shows titles your server does not hold, with a Request button. My List > Requests shows progress. Without the service, Aurora hides both.

## 5. Subtitles

- Set up subtitle providers on Silo, such as OpenSubtitles. Aurora's player then offers "Find subtitles online".
- Subtitle style and timing are set in Aurora and saved on Silo per device.

## 6. Skip Intro, Skip Recap and preview thumbnails

- Skip buttons show when Silo holds intro, recap and credits markers for an episode.
- Preview thumbnails while scrubbing show when Silo has generated them for the file. Generation takes hours on a large library.
- Chapter marks come from the files themselves.

## 7. Profiles and children

- Create one Silo profile per person. Aurora keeps settings, My List, history and recommendations per profile.
- A profile with a PIN in Silo asks for the PIN in Aurora.
- Kids mode is set in Aurora: Settings > Kids mode. Pick an age band. Home, Search and every list then show nothing above the band and no horror. A title with no age rating shows only when it is filed as Family or Kids. Kids mode starts on for a profile Silo marks as a kids profile.

## 8. Theme music and trailers

- Theme music on title pages plays when Silo holds a theme song for the title. It is off by default: turn on "Theme music" in Aurora's Settings.
- Trailers play inside Aurora when Silo's metadata lists a YouTube trailer for the title.

## 9. Downloads on phones and tablets

- Silo keeps downloads off until an administrator turns them on: the server setting `download.enabled`, then downloads for each user or access group.
- `download.transcode_enabled` lets Silo make smaller copies. With it, Aurora asks for 5 Mbps at 1080p, about 2.3 GB an hour. Without it, a phone receives the file as it is: often 5 to 60 GB, and some phones do not play every format. Aurora says so before it starts.
- `download.max_concurrent_per_user` and `download.user_bandwidth_mbps` limit what one person takes. Aurora fetches one file at a time.
- `download.artifact_cache_hours` is how long Silo keeps a smaller copy after making it. A phone that was away longer asks for it again by itself.
- An iPhone or iPad opens MP4 and MOV files only. Silo repackages an MKV for it, which takes the server a few minutes a film and room in its download cache.
- Take a download back in Silo's admin pages and it leaves the phone the next time the app opens.

## Troubleshooting

- "Aurora can't reach your Silo server": check the server is on, and that the Fire TV and the server share a network. Away from home, check the `https://` address opens in a phone browser.
- No Tomatometer anywhere: check both steps of section 2. The setting `catalog.extra_rating_sources` is empty on a new server.
- A score sort is missing on All Films: the server holds no scores of that kind yet. Wait for the metadata refresh to finish.
- An update will not install: Fire TV asks once to allow Aurora to install apps. Allow it, press Back, and choose Download again.
- Settings > About this Fire TV lists what Aurora reported to the server: decoders, HDR, sound and display modes. It explains why a file transcodes. Include it in bug reports.
