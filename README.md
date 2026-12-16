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

Five small games are in the grid. Hide them if you do not want them.

- **Snake:** catch stars without biting your tail
- **2048:** slide and merge tiles
- **Bricks:** ◀ ▶ move, OK launches the ball
- **Flyby:** hold OK or ▲ to rise, and dodge the asteroids
- **Swarm:** ◀ ▶ move, OK fires. Clear the aliens before they land, and catch the comet
  for a bonus

Play/Pause pauses any game.

## Terminal

![The terminal](docs/terminal.jpg)

A Linux shell for the curious, made to be used with a remote. Run one of the commands at
the bottom, or type your own with the on-screen keyboard or a Bluetooth one.

| Button | What it does |
| --- | --- |
| OK | Type a command |
| Play/Pause | Run it |
| ▲ ▼ | Earlier commands, and the ready-made ones below |
| Rewind, Forward | Scroll |
| Back | Stop the running command, or leave |

It is the shell that comes with your TV, so there is no package manager. It runs with
Perseid's own permissions: no root, no internet, and no access to the data of other apps.
It can delete Perseid's own files and, if you let Perseid see your pictures, may reach
those too. Programs that take over the screen or ask questions do not work. Hide the card
if you do not want it.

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

**[Step-by-step guide for Fire TV, with pictures](docs/install.md)**

If you already use ADB, download the APK from
[Releases](https://github.com/samaral79/perseid/releases/latest) and run:

```bash
adb connect TV_IP_ADDRESS
adb install -r Perseid-TV-VERSION.apk
```

Perseid then shows up in your list of apps. On Android TV you may be able to pick
it as the default home app. Fire TV sticks with Vega OS cannot run Perseid, because Vega
OS is not Android.

### The Home button on Fire TV

Fire OS always gives the Home button to its own launcher, and other apps never see the
key. Perseid includes an optional accessibility service that opens Perseid as soon as
that home screen appears, including after a restart. You may see Amazon's home screen
for a fraction of a second.

The service is told when a window of Amazon's launcher opens, and which remote buttons
are pressed. It uses the buttons only to open Perseid's grid with the Apps button, and to
stay out of the way after the Settings, voice and app buttons. It cannot read the screen,
and Perseid has no internet permission. Holding Home still opens Amazon's quick settings.
Amazon's launcher stays installed and keeps running in the background.

If another app opens Fire TV settings, Perseid may appear instead. Open them from the
Settings panel in Perseid.

The guide shows how to [turn the service on](docs/install.md#6-make-the-home-button-open-perseid)
and [off again](docs/install.md#going-back-to-amazons-home-screen). Force-stopping Perseid
also turns it off.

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

Build the TV app with `./gradlew :app:assembleRelease`; the APK ends up in
`app/build/outputs/apk/release/`. Run the tests with `./gradlew testDebugUnitTest`. Code
used by both apps is in `shared/`.

Without a `keystore.properties` file, release builds are signed with your debug
key. That is fine for your own TV, but not for sharing APKs.

The bundled wallpapers, banner and icon are drawn by `tools/make_art.py`. The small
arrows and the check mark come from [Lucide](https://lucide.dev), under the ISC and MIT
licenses in [docs/licenses/lucide.txt](docs/licenses/lucide.txt).

Perseid is developed with the help of AI (Claude). Commits made with it list Claude as
co-author.

## License

Perseid is free software under the [GNU General Public License, version 3](LICENSE).

**No warranty.** Perseid is provided as is, without warranty of any kind, and you use it
at your own risk. To the extent permitted by applicable law, the authors are not liable for
damage such as lost data or a device that needs to be reset. Sections 15 and 16 of the
license say this in full. The code is all here and has no dependencies, so read it before you install
Perseid if you have any doubts about what it does.

**Trademarks.** Amazon, Fire TV, Fire OS, Apple, Google, Android TV, Netflix, Disney+,
Prime Video, YouTube and the other names mentioned here are trademarks of their owners.
They only say which devices Perseid runs on and which apps it can open. App names and
logos in the screenshots belong to their owners. Perseid is not affiliated with, endorsed
by or sponsored by any of them.
