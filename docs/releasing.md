# Releases

A release is a signed APK plus its checksum, published as a GitHub release. The in-app updater accepts nothing else: it checks the download against the `.sha256` file, the package name, the version and the signing key before the Fire TV installer opens.

## Publish one

Either press a button or push a tag.

The button: on GitHub open Actions > Release > Run workflow. Type the version, such as 0.32.0, and press Run. The run takes the newest commit on main with that version, creates the tag and publishes the release. The GitHub phone app has the same button.

The tag:

```
git tag v0.32.0 && git push origin v0.32.0
```

From a terminal with the GitHub CLI:

```
gh workflow run release.yml -f version=0.32.0
```

Either way the Release workflow runs the tests, builds and signs two APKs of the brand named in `brands/default`, and publishes each with its `.sha256`: the Fire TV app (`aurora.apk`) and the phone and tablet app (`aurora_phone.apk`). Both carry the version in `app/build.gradle.kts`. The phone file goes up second and its name sorts after the TV file's: Fire TV updaters up to 0.47 take the first `.apk` of a release. The release text comes from `docs/release-notes/<tag>.md` when that file exists. Without the file, GitHub writes the notes from the merged pull requests.

The tests run in five parts on five machines. The release stays a draft until all four files are up, then it goes public.

A run that failed: open it and press Re-run failed jobs. Only the parts that failed run again.

A run that passed the tests and stopped later, for a reason a second try would meet again: start a new one with its number, and the tests are not repeated. The number stands in the run's address. The run must be on the same commit, so name that too:

```
gh workflow run release.yml -f version=0.32.0 -f commit=<commit> -f tested=<run number>
```

A release that lacks files gets the ones it lacks. Files that are up already stay as they are.

## Secrets the workflow needs

Set these under Settings > Secrets and variables > Actions. Without them the run stops at the signing step and publishes nothing.

| Secret | Value |
|---|---|
| RELEASE_KEYSTORE_BASE64 | the keystore file, base64 encoded on one line |
| RELEASE_KEYSTORE_PASSWORD | keystore password |
| RELEASE_KEY_ALIAS | key alias |
| RELEASE_KEY_PASSWORD | key password |
| DEFAULT_SERVER | optional: a server address built into the APK. Leave unset for a public build. |

With the GitHub CLI, from the folder holding the keystore and a `keystore.properties` file:

```
base64 < release.jks | tr -d '\n' | gh secret set RELEASE_KEYSTORE_BASE64
grep '^storePassword=' keystore.properties | cut -d= -f2- | tr -d '\r\n' | gh secret set RELEASE_KEYSTORE_PASSWORD
grep '^keyAlias=' keystore.properties | cut -d= -f2- | tr -d '\r\n' | gh secret set RELEASE_KEY_ALIAS
grep '^keyPassword=' keystore.properties | cut -d= -f2- | tr -d '\r\n' | gh secret set RELEASE_KEY_PASSWORD
```

## Sign a build on your own computer

Put `keystore.properties` in the project root. Git ignores it.

```
storeFile=/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Then:

```
./gradlew :app:assembleAuroraRelease
```

Without a key, release builds come out unsigned.

## Make a key

```
keytool -genkeypair -v -keystore release.jks -alias release -keyalg RSA -keysize 4096 -validity 10000
```

Keep the keystore and its passwords private and backed up. Lose them and no later version installs over the app people already have. Publish them and anyone is able to ship an update the app accepts.

## The official Aurora key

Official Aurora releases are signed with this certificate, SHA-256:

```
7B:57:90:B8:5A:7C:BF:84:51:E1:41:49:EF:E6:45:6C:B7:67:47:30:6E:39:EF:1B:3C:A1:11:66:32:77:F0:41
```

Check a download with `apksigner verify --print-certs aurora.apk`.

## iPhone and iPad: TestFlight

The iPhone and iPad app goes out through TestFlight, Apple's beta channel, not through GitHub releases. Actions > iOS TestFlight > Run workflow builds the app for devices, signs it through App Store Connect and uploads it. The version is `versionName` in `app/build.gradle.kts`; the build number is the workflow's run number. Apple processes a build for 15 to 30 minutes before it shows in TestFlight, and a TestFlight build expires after 90 days. Apple takes only builds made with Xcode 26 or later; the workflow checks this before it uploads.

Once, in App Store Connect:

1. Apps > + > New App: platform iOS, a name not taken on the App Store, and the bundle ID. The bundle ID is the brand's `applicationId` with `.ios` added: `io.github.robobeirne.aurora.ios` for Aurora. If the list does not offer it, add it first on developer.apple.com under Certificates, Identifiers and Profiles > Identifiers > App IDs.
2. Users and Access > Integrations > App Store Connect API: generate a key with the Admin role. Xcode's cloud signing makes the distribution certificate with it. Download the `.p8` file; Apple offers it once.
3. Set four repository secrets: `ASC_KEY_ID` (the key ID), `ASC_ISSUER_ID` (the issuer ID above the list of keys), `ASC_KEY_P8` (the whole text of the `.p8` file) and `APPLE_TEAM_ID` (developer.apple.com > Account > Membership details). `DEFAULT_SERVER` builds a server address into the app, as for the APKs.

```
gh secret set ASC_KEY_P8 < AuthKey_XXXXXXXXXX.p8
```

Testers: in the app's TestFlight tab, an external group with a public link reaches anyone, after Apple reviews the first build of a version (usually within a day). Internal testers get each build at once but must be users of the App Store Connect team. Each tester installs the TestFlight app from the App Store, then opens the link.

A pull request that changes the workflow, `ios/app/project.yml` or the privacy manifest builds the device archive unsigned and uploads nothing.
