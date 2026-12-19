# Contributing

Thanks for helping.

## Report a problem

Open an issue with:

- the Fire TV model and Fire OS version,
- the Aurora version (Settings > About this Fire TV),
- the Silo server version,
- what you did, what you expected and what happened.

For playback problems, add the lines from Settings > About this Fire TV and say whether the file played direct or transcoded.

Never post your server address, login or tokens.

## Change the code

- Build and test commands are in the README.
- `silo/` is the shared core, in Kotlin Multiplatform, and holds everything that talks to the server. Code goes in `commonMain` with no Java or Android calls; the few platform pieces sit in `jvmMain` and `iosMain`. `app/` is the Fire TV interface. `touch/` holds the phone and tablet screens in Compose Multiplatform, again with no Android calls in `commonMain`; `phone/` is the Android app around them, with the player. `ios/` is the iPhone and iPad app around them: Kotlin in `ios/src/iosMain`, and a SwiftUI shell in `ios/app/` that only starts it. The Kotlin compiles on Linux; the Xcode build needs a Mac, and CI runs it on one.
- Every screen has a screenshot test against the demo library. Add or update one with your change.
- Keep the app free of third-party logos and of code copied from other media clients.
- By sending a change you agree to license it under GPL-3.0, the licence of this project.

This repository is published from a separate working repository. A pull request here is reviewed, applied there, and then shows up inside the next release commit.
