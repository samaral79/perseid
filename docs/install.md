# Installing Perseid on a Fire TV

This takes about ten minutes. You need the TV's remote and a computer on the same
network. No computer? See [Without a computer](#without-a-computer), but the Home button
will keep opening Amazon's home screen.

The pictures are from a Fire TV Stick 4K Max (2nd gen) with Fire OS 8. Menus may have
slightly different names on other models.

## 1. Check your Fire TV

On the TV, open **Settings > My Fire TV > About** and look at **Software Version**.

![The About screen, with Fire TV and Software Version marked](install/about.jpg)

- **Fire OS 7 or newer:** Perseid should work. Keep this screen open.
- **Vega OS:** Perseid cannot run. Some newer sticks use Vega OS, which is not Android.
  AFTVnews keeps
  [a list of those models](https://www.aftvnews.com/these-are-the-fire-tvs-that-dont-support-sideloading-or-downloader-due-to-vega-os/).

## 2. Turn on ADB debugging

ADB is the tool that lets your computer install apps on the TV.

1. Still in **About**, select the first item (**Fire TV** in the picture above, or your
   TV's name) and press OK seven times. The TV tells you that you are now a developer.
2. Press Back once. **Developer Options** is now in the list. Open it.
3. Turn on **ADB debugging**.

![Developer Options, with ADB debugging on](install/developer-options.jpg)

4. Go back to **About > Network** and write down the **IP address**. It looks like
   `192.168.1.50`.

## 3. Get the files on your computer

1. Download **SDK Platform-Tools** for Windows, Mac or Linux from
   [Google](https://developer.android.com/tools/releases/platform-tools) and unzip it.
2. Download the newest `Perseid-TV` APK from
   [Releases](https://github.com/samaral79/perseid/releases/latest) and put it in the
   `platform-tools` folder you just unzipped.
3. Open a terminal in that folder. On Windows, open the folder, click the address bar,
   type `cmd` and press Enter.

The commands below start with `adb`, which works in the Windows window you just opened.
On Mac and Linux, type `./adb` instead.

## 4. Connect to the TV

Use the IP address you wrote down:

```
adb connect 192.168.1.50
```

The first time, the TV asks whether to allow your computer. Tick **Always allow from this
computer**, then choose **Allow**.

![The TV asking whether to allow USB debugging](install/allow-debugging.jpg)

Check that it worked:

```
adb devices
```

Your TV should be in the list with the word `device` next to it.

## 5. Install Perseid

Use the name of the file you downloaded:

```
adb install -r Perseid-TV-0.7.3.apk
```

When it says `Success`, Perseid is in your list of apps on the TV. Open it, and a short
introduction shows you around.

![Perseid's home screen](home.jpg)

## 6. Make the Home button open Perseid

This step is optional. Fire OS always sends the Home button to Amazon's home screen, so
Perseid uses an accessibility service to open itself when that screen appears. You may
see Amazon's screen for a fraction of a second.
[What the service can and cannot see](../README.md#the-home-button-on-fire-tv).

First check whether another app already uses an accessibility service:

```
adb shell settings get secure enabled_accessibility_services
```

If it prints `null` or nothing, run these two commands:

```
adb shell settings put secure enabled_accessibility_services io.github.samaral79.perseid/io.github.samaral79.perseid.HomeButtonService
adb shell settings put secure accessibility_enabled 1
```

If it prints something else, keep that value and add Perseid's after a colon, or you will
turn the other service off:

```
adb shell settings put secure enabled_accessibility_services WHAT_IT_PRINTED:io.github.samaral79.perseid/io.github.samaral79.perseid.HomeButtonService
```

Press Home on the remote. Perseid should open.

## 7. Turn ADB debugging off

Do this even if you skipped step 6. While ADB debugging is on, a computer you have allowed
can install apps and change settings on your TV over the network.

Go to **Settings > My Fire TV > Developer Options** and turn **ADB debugging** off. Turn it
on again when you want to update Perseid from the computer.

## If something goes wrong

| What you see | What to do |
| --- | --- |
| `connection refused` or `timed out` | Wake the TV, check that ADB debugging is on, and look at the IP address again: it can change. Both devices must be on the same network |
| `unauthorized` | Look at the TV and choose **Allow**. If nothing is there, run `adb disconnect` and connect again |
| `more than one device` | Add the TV's address to each command: `adb -s 192.168.1.50:5555 install -r ...` |
| `adb` is not found or not recognized | The terminal is not open in the `platform-tools` folder. On Mac and Linux, use `./adb` |
| The Home button went back to Amazon's screen | Force-stopping Perseid turns its service off. Repeat step 6 |

Still stuck? [Open an issue](https://github.com/samaral79/perseid/issues) with your Fire TV
model, its software version, and the message you see. Leave out your serial number.

## Updating

Turn **ADB debugging** on again, download the new APK and repeat steps 4 and 5. Then turn it
off, as in step 7. Your settings stay as they are.

## Going back to Amazon's home screen

To keep Perseid but give the Home button back to Amazon:

```
adb shell settings delete secure enabled_accessibility_services
```

This turns off every accessibility service. If you use another one, put its value back
with the `put` command from step 6, without Perseid's part.

To remove Perseid completely, uninstall it like any other app in **Settings >
Applications > Manage Installed Applications**.

## Without a computer

You can install Perseid with the free
[Downloader](https://www.aftvnews.com/downloader/) app by AFTVnews. We have not tested
this way with Perseid yet. The Home button cannot be set up like this, so you open Perseid
from your apps.

1. Do step 1 above, and the first two parts of step 2. You do not need ADB debugging.
2. Install **Downloader** from the Amazon Appstore. Check that it is the one by AFTVnews,
   because there are copies.
3. In **Developer Options**, open **Install unknown apps** and turn on Downloader.
4. Open Downloader, enter `github.com/samaral79/perseid/releases`, and select the newest
   `Perseid-TV` APK.
5. When the download finishes, choose **Install**.
