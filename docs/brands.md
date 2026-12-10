# Ship the app under your own name

One codebase builds any number of brands. A brand is a name, an app id and an update source. Use one to hand your household an app with your server address built in, so people only type their login.

## Add a brand

1. Copy `brands/aurora.properties` to `brands/<key>.properties`. The key is one lower-case word, such as `harbour`.

```
name=Harbour TV
mark=Harbour
tag=TV
applicationId=com.example.harbour
updateRepo=yourname/harbour
```

- `name`: the app name on the Fire TV home screen and inside the app.
- `mark` and `tag`: the words beside the logo on the sign-in pages. `tag` is optional and drawn in the accent colour.
- `applicationId`: must differ from every other app on the Fire TV. Never change it after people install the app: Fire OS treats a new id as a new app.
- `updateRepo`: the GitHub repository, as owner/name, whose releases update the app. Leave it empty for no in-app updates.

2. Optional: put your own home-screen banner at `app/src/<key>/res/drawable-xhdpi/banner.png`, 640 x 360 pixels.

3. Optional: build in a server address. Create `brands/<key>.local.properties`. Git ignores this file.

```
server=https://silo.example.com
```

In CI, set the environment variable `DEFAULT_SERVER_<KEY>` instead, with the key in capitals. A fresh install then opens on the username and password form for that server. Anyone holding the APK is able to read the address, so keep such a build out of public downloads.

4. Build.

```
./gradlew :app:assemble<Key>Release
```

The key also names the link scheme (`<key>://item/<id>`) and prefixes everything the app stores on the Fire TV, so two brands live side by side on one device.

## Which brand a repository releases

`brands/default` holds one key. The Release workflow builds and publishes that brand. CI tests it.
