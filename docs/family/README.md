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
| Server address built in | optional, from the `DEFAULT_SERVER` secret or `brands/ethan.local.properties` | never |

Both apps install side by side on one Fire TV. Each keeps its own sign-in and settings.

The family app keeps the app id, storage names and signing key it had before 0.32.0, so it updates in place and keeps every sign-in.

## Release the family app

In this repository, `brands/default` holds `ethan`. Actions > Release > Run workflow builds `ethan-aura.apk` and publishes it here.

## Release Aurora

1. Run `tools/export-public.sh <folder>` to write the public tree. The script stops if the tree still names the family app, the family server or a secret file.
2. Commit the tree to robobeirne/aurora and push.
3. In robobeirne/aurora: Actions > Release > Run workflow, with the same version.

## Older documents

`docs/ASSESSMENT.md`, `docs/research*`, `docs/usability-*`, `docs/silo-assessment-*` and the release notes up to 0.31.0 were written for the family app and keep its name. They are not exported.

## Tools kept here only

- `tools/setup-guide`: builds the picture guides sent to family members.
- `tools/emby-to-silo`: moved the family's Emby accounts to Silo.
