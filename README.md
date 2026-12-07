# Perseid

A small, quiet home screen for Android TV and Fire TV. Your apps, a clock and a
night sky. No ads, no recommendations, no account, and no internet permission.

![A tour of Perseid](docs/demo.webp)

![The dock over a night sky](docs/home.jpg)

![The app grid](docs/apps.jpg)

![The settings panel](docs/settings.jpg)

## Using it

A short introduction shows you around the first time you open Perseid.

| Button | What it does |
| --- | --- |
| ◀ ▶ | Move along the dock |
| ▼ | Open the grid with all apps and Settings |
| ▲ on the top row, or Back | Return to the dock |
| Hold OK, or ☰ | Move an app, add it to or remove it from the dock, or hide it from the grid |

A dock holds up to six apps, and you can have up to three docks side by side: go past
the last app to reach the next one.

## Games

Four small games are in the grid. Hide them if you do not want them.

- **Snake:** catch stars without biting your tail
- **2048:** slide and merge tiles
- **Bricks:** ◀ ▶ move, OK launches the ball
- **Flyby:** hold OK or ▲ to rise, and dodge the asteroids

Play/Pause pauses any game.

## Settings

The Settings card, last in the grid, opens a panel where you can change:

- **Wallpaper and sky:** the picture, how dark it is, and shooting stars, snow, rain or
  fireflies on top of it
- **Cards:** size, corners, glow colour, and when to show names
- **Docks:** how many, and glass or no background
- **Clock:** time or date and time, where it is, and how large
- **Animations:** calm, full or off. Calm only moves when you do; full adds bounce, depth
  and shine
- **Apps in the grid:** which ones to show

Changes apply right away. Everything else, such as Wi-Fi, sound and accounts, is in
the device's own settings, which the last item in the panel opens.

## Installing

Perseid needs Android 9 or newer (Fire OS 7 or newer). It has been tested on one
device so far: a Fire TV Stick 4K Max (2nd gen) with Fire OS 8.

Download the APK from [Releases](https://github.com/samaral79/perseid/releases), turn on
ADB debugging on the TV, and install it from a computer:

```bash
adb connect TV_IP_ADDRESS
adb install -r Perseid-TV-VERSION.apk
```

To build it yourself instead, run `./gradlew :app:assembleRelease`. The APK ends up in
`app/build/outputs/apk/release/`.

Perseid then shows up in your list of apps. On Android TV you may be able to pick
it as the default home app.

### The Home button on Fire TV

Fire OS always gives the Home button to its own launcher, and other apps never see the
key. Perseid includes an optional accessibility service that opens Perseid as soon as
that home screen appears, including after a restart. You may see Amazon's home screen
for a fraction of a second.

The service is told when a window of Amazon's launcher opens, and which remote buttons
are pressed. It uses the buttons only to open Perseid's grid with the Apps button, and to
let Fire TV settings through after the Settings or voice button. It cannot read the
screen, and Perseid has no internet permission. Holding Home still opens Amazon's quick
settings. Amazon's launcher stays installed and keeps running in the background.

If another app opens Fire TV settings, Perseid may appear instead. Open them from the
Settings panel in Perseid.

First check whether another accessibility service is already on:

```bash
adb shell settings get secure enabled_accessibility_services
```

If that prints `null` or nothing, turn Perseid's on. Otherwise add it to the
existing value, separated by a colon, or you will turn the other service off.

```bash
adb shell settings put secure enabled_accessibility_services io.github.samaral79.perseid/io.github.samaral79.perseid.HomeButtonService
adb shell settings put secure accessibility_enabled 1
```

Force-stopping Perseid also turns the service off; run the commands again to turn it
back on. To go back to Amazon's home screen, turn it off, or uninstall Perseid:

```bash
adb shell settings delete secure enabled_accessibility_services
```

## Your own wallpaper

Copy a JPEG, PNG or WebP image to the `Pictures` folder on the TV:

```bash
adb push my-wallpaper.jpg /sdcard/Pictures/
```

Then choose it under Settings > Wallpaper. The first time, Perseid asks for access to
your pictures. It uses this only to list and show wallpapers.

## On a phone

`phone/` holds a touch version with the same look: a clock, a glass dock, and an app
list with search that you pull up from the bottom. Hold an app for its menu, or hold
the wallpaper for settings. It needs Android 13 or newer.

It is new and **has not been tested on a device yet**. Your current home app stays
installed, and you choose the default one in Android's settings.

```bash
./gradlew :phone:assembleRelease
adb install -r phone/build/outputs/apk/release/phone-release.apk
```

## Building

You need JDK 17 or newer and the Android SDK (platform 36, build tools 37.0.0).
Perseid is plain Kotlin and Android views, with no runtime libraries.

Run the tests with `./gradlew testDebugUnitTest`. Code used by both apps is in `shared/`.

Without a `keystore.properties` file, release builds are signed with your debug
key. That is fine for your own TV, but not for sharing APKs.

The bundled wallpapers, banner and icon are drawn by `tools/make_art.py`. The small
arrows and the check mark come from [Lucide](https://lucide.dev) (ISC license).

## License

[GPL-3.0](LICENSE). App names and logos in the screenshots belong to their owners.
Perseid is not affiliated with Amazon, Apple or Google.
