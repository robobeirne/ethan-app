# Family build notes

This folder and the family brand stay in the working repository. `tools/export-public.sh` leaves them out of the public Aurora repository.

## Two apps, one codebase

| | Family app | Aurora |
|---|---|---|
| Brand file | `brands/ethan.properties` | `brands/aurora.properties` |
| Name on the Fire TV | Ethan Aura | Aurora |
| App id | `app.ethan.tv` | `io.github.robobeirne.aurora` |
| Updates from | robobeirne/ethan-app releases | robobeirne/aurora releases |
| Release file | `ethan-aura.apk` | `aurora.apk` |
| Phone and tablet file | `ethan-aura_phone.apk` | `aurora_phone.apk` |
| Server address built in | optional, from the `DEFAULT_SERVER` secret or `brands/ethan.local.properties` | never |

Both apps install side by side on one Fire TV. Each keeps its own sign-in and settings.

The family app keeps the app id, storage names and signing key it had before 0.32.0, so it updates in place and keeps every sign-in.

## Release the family app

In this repository, `brands/default` holds `ethan`. Actions > Release > Run workflow builds `ethan-aura.apk` and `ethan-aura_phone.apk` and publishes both here.

A family member installs the phone or tablet app from https://github.com/robobeirne/ethan-app/releases/latest/download/ethan-aura_phone.apk in the phone's browser. Android asks once to allow installs from the browser.

## iPhone and iPad for the family

Actions > iOS TestFlight > Run workflow uploads the family iPhone and iPad app to TestFlight. Its App Store Connect record uses the bundle ID `app.ethan.tv.ios`. The `DEFAULT_SERVER` secret builds the family server into it, as for the APKs. Family members join through the TestFlight public link of an external group. The steps and secrets are in [docs/releasing.md](../releasing.md#iphone-and-ipad-testflight).

## Release Aurora

1. Merge the version into main here.
2. From a clean checkout of main, run `tools/publish-aurora.sh`. It exports the public tree, commits it to robobeirne/aurora as "Aurora <version>" and pushes. The export stops if the tree still names the family app, the family server or a secret file. `--dry-run` shows the change without pushing.
3. In robobeirne/aurora: Actions > Release > Run workflow, with the same version.

The public repository holds one commit per published version.

## Older documents

`docs/ASSESSMENT.md`, `docs/research*`, `docs/usability-*`, `docs/silo-assessment-*` and the release notes up to 0.31.0 were written for the family app and keep its name. They are not exported.

## Tools kept here only

- `tools/setup-guide`: builds the picture guides sent to family members.
- `tools/emby-to-silo`: moved the family's Emby accounts to Silo.
