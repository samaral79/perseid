# Perseid

A small, quiet home screen for Android TV and Fire TV. Your apps, a clock and a
night sky. No ads, no recommendations, no account, and no internet permission.

![The dock over a night sky](docs/home.jpg)

![The app grid](docs/apps.jpg)

## Using it

| Button | What it does |
| --- | --- |
| ◀ ▶ | Move along the dock |
| ▼ | Open the grid with all apps and Settings |
| ▲ on the top row, or Back | Return to the dock |
| Hold OK, or ☰ | Move an app, or add it to or remove it from the dock |

The dock holds up to six apps.

## Installing

Perseid needs Android 9 or newer (Fire OS 7 or newer). It has been tested on one
device so far: a Fire TV Stick 4K Max (2nd gen) with Fire OS 8.

Turn on ADB debugging on the TV, then build and install:

```bash
./gradlew assembleRelease
adb connect TV_IP_ADDRESS
adb install -r app/build/outputs/apk/release/app-release.apk
```

Perseid then shows up in your list of apps. On Android TV you may be able to pick
it as the default home app. Fire OS keeps its own home screen on the Home button,
so there you open Perseid like any other app.

## Your own wallpaper

Copy a JPEG to `Pictures/perseid.jpg`, let Perseid read it, and restart the app:

```bash
adb push my-wallpaper.jpg /sdcard/Pictures/perseid.jpg
adb shell pm grant io.github.samaral79.perseid android.permission.READ_EXTERNAL_STORAGE
adb shell am force-stop io.github.samaral79.perseid
```

On Android 13 or newer, grant `android.permission.READ_MEDIA_IMAGES` instead.

## Building

You need JDK 17 or newer and the Android SDK (platform 36, build tools 37.0.0).
Perseid is plain Kotlin and Android views, with no runtime libraries.

Run the tests with `./gradlew testDebugUnitTest`.

Without a `keystore.properties` file, release builds are signed with your debug
key. That is fine for your own TV, but not for sharing APKs.

The bundled wallpaper, banner and icon are drawn by `tools/make_art.py`.

## License

[GPL-3.0](LICENSE). App names and logos in the screenshots belong to their owners.
Perseid is not affiliated with Amazon, Apple or Google.
