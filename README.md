<p align="center">
  <img src="docs/hero.gif" alt="Illustration: a TV plays a show, a bright ad starts, Prime Ad Dimmer mutes it and darkens the screen, and the show comes back with its normal picture and sound" width="800">
</p>

# Mute Prime Video ads on Android TV and Google TV

**Prime Ad Dimmer mutes Prime Video ads by itself.** On Sony BRAVIA TVs it also darkens the screen while the ad plays. When the show comes back, your sound and your exact picture settings come back too. It runs on the TV, needs no root, and sends nothing to the internet.

[Download the APK](../../releases/latest) | [Install](#install) | [What works where](#what-works-where) | [Troubleshooting](#troubleshooting) | [Privacy](#privacy)

## Why

Prime Video's standard plan plays ads you cannot skip. They are often louder and brighter than the show around them.

On the TV this was built on, the ads arrived in Dolby Vision while the show was HDR10. The TV switched to a different picture setting for every ad break, so the ads lit up the room. Turning that setting down by hand dims every Dolby Vision movie too.

Prime Ad Dimmer fixes it per ad: it waits for an ad, mutes it, darkens it, and puts everything back when the show resumes.

![How it works: Prime Video reports an ad through Android's media session, Prime Ad Dimmer sees it and tells the TV to mute and darken; after the ad the sound comes back and your picture settings are restored](docs/how-it-works.png)

## What it does

- **Mutes ads** within about half a second of the ad starting, then unmutes when the show is back.
- **Darkens the picture during the ad** on Sony BRAVIA (brightness, contrast and peak luminance to their lowest). Afterward it restores the exact values the TV had before, for that picture mode and that video format.
- **Leaves your choices alone.** Unmute with the remote during an ad and it stays unmuted. Change the picture during an ad and your change is kept.
- **Only touches Prime Video.** It acts only while Prime Video is the app on screen, so a Prime player left open behind YouTube does not darken or mute YouTube. (This check needs the READ_LOGS permission from the install steps.)
- **Starts by itself** when the TV turns on or restarts. No computer is needed after the one-time setup.
- **Has a Test now button.** The TV mutes for 8 seconds and, on Sony BRAVIA, the screen goes dark, then everything comes back.
- **Keeps receiver volume buttons working.** With an AV receiver on HDMI ARC, the TV's volume count can get stuck at 0 or 100, so the remote's volume button stops doing anything. The app moves the count back to the middle.

## What it does not do

- It does **not skip or block ads.** Prime still plays them; you just don't hear or see them at full strength.
- It does not change the Prime Video app or your Amazon account.
- It does not support Fire TV. It watches the Prime Video app for Android TV and Google TV (`com.amazon.amazonvideo.livingroom`); Fire TV uses a different Prime Video app.
- Darkening works only on Sony BRAVIA TVs. Other TVs get muting only.

## What works where

| Setup | Status |
|---|---|
| Sony BRAVIA, Android TV 12, TV speakers | Author-tested on version 1.6: muting, darkening, Test now, starting by itself after a TV restart. Some ads were still missed; 1.8 targets those and is not yet tested on a TV. A full power cut is not tested |
| Sony BRAVIA, Android TV 12, AV receiver on HDMI ARC | Author-tested on version 1.6: muting through the receiver and the volume button fix. Some ads were darkened but not muted; see [receivers](#an-ad-was-not-muted) |
| Other Sony BRAVIA (Android TV or Google TV) | Not tested. Darkening needs the TV's IP control (Settings, Network & Internet, Home network, IP control) |
| Other Android TV and Google TV devices | Not tested. Muting should work; darkening needs Sony's API |
| Fire TV | Not supported |

If you try it on something else, please open an issue with your TV model and Android version.

## Install

You need a computer on the same network as the TV. This is a one-time setup, about 5 minutes.

1. **Get adb on the computer.** Download [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) for Windows, macOS or Linux and unzip it. On Ubuntu or Debian, `sudo apt install adb` also works.
2. **Turn on ADB debugging on the TV.** In Settings, open About (under System or Device Preferences) and press the build number 7 times. Then open Developer options (also under System or Device Preferences) and turn on **ADB debugging**. On some TVs it is called USB debugging.
3. **Find the TV's address:** Settings, Network & Internet, your network. For example `192.168.1.20`.
4. **Download `prime-ad-dimmer.apk`** from [Releases](../../releases/latest) and put it in the unzipped platform-tools folder.
5. **Open a terminal in the platform-tools folder and connect** (use your TV's address). In Windows PowerShell, type `.\adb` instead of `adb` on every line.

```
adb connect 192.168.1.20:5555
```

   The TV asks "Allow USB debugging?". Tick **Always allow** and select **Allow**, then run the same line again. It should say `connected`.

6. **Install the app and give it its permissions,** one line at a time:

```
adb install -r prime-ad-dimmer.apk
adb shell cmd notification allow_listener local.tv.addimmer/local.tv.addimmer.Dimmer
adb shell pm grant local.tv.addimmer android.permission.READ_LOGS
adb shell appops set local.tv.addimmer SYSTEM_ALERT_WINDOW allow
```

7. **On the TV, open Prime Ad Dimmer** from your apps.
8. **Sony BRAVIA only: select Pair with this TV.** The TV shows a 4-digit PIN. Enter it on the blue number strip at the bottom of the screen; it sends by itself after the 4th digit. The app should say **Paired**.
9. **Play any video for a few seconds, then select Test now.** The TV mutes for 8 seconds (watch the volume or mute icon) and, on Sony BRAVIA, the screen goes dark. If the log says "sound only", the app has not seen a video yet: play one and try again.

On Linux or macOS, `./install.sh 192.168.1.20:5555` from a clone of this repo does steps 5 and 6 and checks the result. It expects the APK next to it, so build it first or copy the release APK into the folder.

What each permission is for:

| Permission | Why |
|---|---|
| Notification access | To see Prime Video's player state (ad or show), through Android's media session API |
| READ_LOGS | To read the video format, the TV's picture group and which app is on screen. Without it, ads are muted but not darkened, and the app cannot tell whether Prime is in front, so it may mute another app while Prime is open behind it |
| Display over other apps | For the PIN number strip during pairing |

## Using it

Open **Prime Ad Dimmer** on the TV. Everything is on one screen:

![The Prime Ad Dimmer screen on a Sony BRAVIA: switches on the left, the running and pairing status on the right](docs/app-screen.png)

*Real screenshot from version 1.4 on a Sony BRAVIA, with the log hidden. Later versions add the Renew pairing switch and show how old the pairing is.*

| Control | What it does |
|---|---|
| Dimmer is ON / OFF | Turns ad muting and darkening on or off. The volume fix and the pairing renewal have their own switches |
| Mute ads | Mute during ads, yes or no |
| Darken ads | Darken during ads, yes or no (Sony only) |
| Keep receiver volume buttons working | The volume fix for HDMI ARC receivers |
| Test now | Mutes for 8 seconds, and darkens on Sony BRAVIA (needs the dimmer ON) |
| Pair with this TV | Sony pairing; repeat if it says pairing is needed |
| Renew pairing by itself every week | Keeps the Sony pairing from running out |
| Use a permanent key instead | Uses a Pre-Shared Key set on the TV, so pairing never runs out (see [pairing](#the-app-says-pairing-is-needed)) |
| Allow access (first setup only) | Opens Android's notification access screen, if the adb step for it was skipped |

The right side shows the last 12 things the app did, such as "Ad", "Muted", "Dimmed" and "Show".

## Troubleshooting

### An ad was not muted

- **With an AV receiver:** the TV sends mute to the receiver as a toggle and the receiver may never report back. After fast presses of the mute button, the TV can believe the sound is muted while the receiver plays. Then the app assumes you muted it and leaves it alone. Press mute on the remote once to put them back in step.
- **Right after Prime's menu:** Prime's menu can look exactly like an ad. If it sat there for 10 minutes, the app let go (see [limits](#known-limits)) and waits for Prime to start something new.
- **Check the app's log** on its screen, or read the full log file from a computer: `adb shell cat /sdcard/Android/data/local.tv.addimmer/files/log.txt`

### The picture stayed dark

Switch the picture mode once, for example to Standard and back. The app restores the saved values the next time that picture set is on screen. It never keeps one ad dark for more than 10 minutes.

### The app says pairing is needed

Sony's pairing lasts about 14 days. Select **Pair with this TV** again (usually no PIN), switch on **Renew pairing by itself every week**, or use a permanent key: on the TV, open Settings, Network & Internet, Home network, IP control, set Authentication to **Normal and Pre-Shared Key** and enter a key. Then select **Use a permanent key instead** in the app and type the same key.

### The TV stopped accepting adb

Android forgets an allowed computer after 7 days without a connection. Allow it again on the TV, or turn on **Disable adb authorization timeout** in Developer options. The app itself keeps working without adb.

## Known limits

- **Prime's own menu** can report the same state as an ad, so the app may mute and darken the menu until a show starts.
- **10-minute limit:** no ad stays dark or silent for more than 10 minutes. After that the app waits until Prime starts playing something new. A pause or buffering stretch under 5 seconds usually counts as the same ad. The exception: if you had unmuted or changed the picture more than 2 minutes earlier (for example in Prime's menu), the next ad after a stop is muted and darkened again.
- **Format switches inside one ad:** a rare timing case remains. If an ad switches between two video formats and the TV reports the change late, one format's saved values can be restored into the other.
- **Not every path into an ad is known.** If you catch an ad that was not muted, the log file shows the exact player states; please attach it to an issue.

## Privacy

- The app talks only to the TV itself (127.0.0.1). It sends nothing off the TV.
- Settings, the pairing and the saved picture values stay in the app's private storage.
- **The log file** is `/sdcard/Android/data/local.tv.addimmer/files/log.txt`, plus the older `log.1.txt`: at most about 512 KB in total. Each line has a time and one event: an ad, a show, a mute, a picture change, or a change in Prime's player state. It does not name other apps. It stays until you uninstall the app.
- Anyone with adb access to the TV can read that file. On Android 8 to 10, apps with storage permission can read it too.

## Uninstall

On the TV: Settings, Apps, Prime Ad Dimmer, Uninstall. Or from a computer: `adb uninstall local.tv.addimmer`. Uninstalling removes the log file and the saved values.

## Build from source

On Ubuntu or Debian:

```
sudo apt install default-jdk aapt apksigner dalvik-exchange libandroid-23-java zipalign
./build.sh
```

`build.sh` runs the logic tests first (`test.sh`) and refuses to build if one fails. On the first run it creates a local signing key (`key.jks`, `key.pass`). Keep both private and out of git. An APK signed with your key cannot update one signed with another; uninstall first.

The README images in `docs/` are drawn by `python3 tools/make_images.py` (Pillow, numpy and the DejaVu fonts), except `docs/app-screen.png`, which is a real screenshot.

How it is put together: `Core.java` holds every decision and has no Android code, so the tests run on any computer with Java. `Dimmer.java` is the background service, `Api.java` talks to Sony's local API, `Main.java` is the TV screen, `Vol.java` is the receiver volume fix.

## Not affiliated

This project is not affiliated with, endorsed by or sponsored by Amazon or Sony. Prime Video is a trademark of Amazon.com, Inc. or its affiliates. BRAVIA is a trademark of Sony Group Corporation.

## License

Copyright (C) 2026 RomBommer.

Prime Ad Dimmer is free software under the **GNU General Public License, version 3 or later** (GPL-3.0-or-later). See [LICENSE](LICENSE).

In plain words: you may use, study, change and share it, and even charge for copies. But anything you distribute that is built from this code must also be released under the GPL, with its full source code. Nobody may turn it into a closed, source-hidden app.
