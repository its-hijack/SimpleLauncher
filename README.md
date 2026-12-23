<p align="center">
  <img src="app/src/main/res/drawable-nodpi/logo.png" alt="SimpleLauncher logo" width="220">
</p>

<h1 align="center">SimpleLauncher</h1>
<p align="center"><b>by Cherry Universe</b></p>

SimpleLauncher is a clean, simple home screen for Amazon Fire TV, Google TV and other Android devices,
including Android car head units.
It replaces the cluttered, advert-filled home screen with just what you need: your apps, the time,
and the shows you're part-way through.

- **Your apps, your way.** Choose which apps sit across the middle of the screen, and in what order.
- **Continue Watching (Plex).** Carry on where you left off, straight from the home screen.
- **No adverts, no tracking, no autoplay.** It's quiet, fast and lightweight.
- **Made to look good.** Smooth animations, background colours or your own picture, and any accent colour you like (Settings › Customisation).
- **Keeps itself up to date.** Software update (Settings › Information, or the Launcher Updater tile you can add to your home screen) checks here for a newer build and installs it. A small green dot on Settings tells you when one is out; switch that off on the update page if you'd rather not know.
- **Tells you what's new.** After an update, a What's new screen shows what changed in that build.
- **Works on Fire TV, Google TV, phones, tablets and car head units.** It detects which it's running on and sets itself up to suit.

## What it looks like

<p align="center">
  <img src="docs/home-screen.png" alt="The SimpleLauncher home screen: logo, clock and date, your apps across the middle, and Continue Watching from Plex underneath" width="900">
</p>
<p align="center"><sub>The home screen on a Fire TV. On your TV, each app shows its own banner.</sub></p>

## Supported devices

Every device can use SimpleLauncher. Extras that change how the device behaves are only switched on
for devices that have been tested, so nothing can go wrong on the rest.

| Device | Model code | Tested on | SimpleLauncher | HomeCatch |
|---|---|---|:---:|:---:|
| Fire TV Stick HD | AFTSS | Fire OS 7 | ✓ | ✓ |
| Fire TV Stick 4K Max (2nd Gen) | AFTKRT | Fire OS 8 | ✓ | ✓ |
| Other Fire TV devices | | | ✓ (as an app) | Not yet |
| Google TV and Android TV (including TVs with their own home screen) | | Android 11 | ✓ (as your home screen) | ✓ |
| Essgoo car head unit | | Android 9 | ✓ (Car mode, as your home screen) | Not needed |
| Other Android phones, tablets and car head units (Android 7.1+) | | | ✓ (as your home screen) | Not needed |

- **HomeCatch** makes the Home button on your remote open SimpleLauncher instead of Amazon's home
  screen on a Fire TV, or Google's on a Google TV (which ignores the home app setting). Other Android
  devices let you choose your home screen anyway, so they don't need it.

- **Car mode** is a big, touch-first version for Android car head units: larger tiles in a grid,
  on-screen page arrows, and no Continue Watching. On a touchscreen that isn't a TV, setup asks
  whether it's a phone/tablet or a head unit; you can also change it in Settings › Information › Running in.
  Hold an app on the home screen and drag it to move it, and use the Recent apps button (top right) to
  jump back to an app. Background pictures can be picked straight from a USB stick.

**Current version: V1.2** (build 201226-5.0).

### Android car head units

SimpleLauncher works on Android car head units in general: the touchscreen units sold under many
brand names that run Android 7.1 or later (many say "Android 12" or "Android 15" on the box but are
really Android 9 or 10 underneath; that's fine). It has been tested on an Essgoo unit running Android 9.

- **Installing:** copy the APK onto a USB stick, open it with the unit's file manager and allow the
  install. Then press the unit's Home button and choose SimpleLauncher, with "Always".
- **Setup** asks whether it's a phone/tablet or a head unit: choose **Car head unit** for Car mode.
- **Background pictures** can come straight from a USB stick. SimpleLauncher keeps its own copy,
  so the stick can come out afterwards.
- **Recent apps:** the button at the top right shows the apps you last opened. If you've switched on
  "SimpleLauncher – HomeCatch" in the unit's Accessibility settings, it opens Android's own Recents
  screen instead.
- Head units vary a lot. If something doesn't work on yours, [open an issue](../../issues) with the
  brand, the Android version and what happened.

Want your device supported? [Open an issue](../../issues) with its name and model code. SimpleScript
shows the model code when it connects.

## How to install

### The easy way: SimpleScript (Windows, macOS and Linux)

SimpleScript walks you through everything: it gets the tools your computer needs, helps you switch on
ADB debugging on your TV, connects to it, and then installs SimpleLauncher (with HomeCatch on
supported Fire TVs).

**Windows**

1. Download **SimpleScript.ps1** from the [latest release](../../releases/latest).
   It's a plain PowerShell script, so you can open it in Notepad and read every line first.
2. Right-click it and choose **Run with PowerShell**, then follow the steps on screen.

   If Windows won't run it, open **PowerShell** and run:
   ```
   powershell -ExecutionPolicy Bypass -File "$HOME\Downloads\SimpleScript.ps1"
   ```

**macOS and Linux**

1. Download **SimpleScript.sh** from the [latest release](../../releases/latest).
2. Open **Terminal** and run:
   ```
   bash ~/Downloads/SimpleScript.sh
   ```
3. Follow the steps on screen.

You'll need your computer and TV on the same network. If ADB isn't installed, SimpleScript offers to
install it for you (with winget on Windows, Homebrew on a Mac, or by downloading it from Google) or
tells you how to do it yourself.

### Installing the app yourself

Download the APK from the [latest release](../../releases/latest) and install it however you
normally sideload apps (for example with Downloader on a Fire TV, `adb install`, or from a USB stick
on a phone, tablet or head unit).

This gives you SimpleLauncher as an app. On a Fire TV, HomeCatch needs a permission only a computer
can grant, so run SimpleScript once if you want the Home button to open SimpleLauncher.

On a Google TV or Android TV you can switch HomeCatch on from the TV itself: press **Switch on HomeCatch**
at the end of setup (or go to Settings › Danger Zone › Switch on HomeCatch) and SimpleLauncher opens
Accessibility for you; turn on "SimpleLauncher – HomeCatch". On Android 11 the option is tucked away in
Accessibility, which is why SimpleLauncher takes you straight there. If that switch
is greyed out (newer Google TVs block it for apps installed outside the Play Store), open
SimpleLauncher's app info in the TV's settings, choose "Allow restricted settings" if it's there, and try again, or
use SimpleScript instead.

### Updating

Once installed, SimpleLauncher updates itself when you ask:
**Settings › Information › Software update**, or the **Launcher Updater** tile, which you can add to
your home screen from App Selection. Your apps and settings are kept.

Every few hours SimpleLauncher quietly checks for a newer build. When there is one, a small green dot
appears on the Settings button and on the Launcher Updater tile. Don't want that? Switch off
"Check for updates automatically" on the Software update page. After updating, a What's new screen
shows what changed (Settings › Danger Zone › Show what's new brings it back).

## SimpleLauncher for Windows (HTPC)

There's also a version for Windows PCs plugged into a TV. It has the same look, plus a few things that
suit a PC:

- **Finds your apps by itself.** Everything in your Start menu, Microsoft Store apps included. You can add
  your own programs, games and websites too.
- **Artwork from the internet.** Each app gets a picture found online by its name, or one you choose.
- **Your own photo as the background,** your Windows wallpaper, or any colour you like.
- **The same Customisation as on TV:** colour swatches, your own accent colour, 15 app sizes and an optional
  Recently used row.
- **Mouse, keyboard, remote or controller.** Tiles lift and glow as you move over them.
- **Gets you back.** It can start with Windows and come back when you close an app.
  Ctrl + Alt + Home, or holding View + Menu on a controller, brings it back from anywhere.
- **Console mode** (optional): starts SimpleLauncher instead of the Windows desktop, like a games console.
  The Desktop button still opens the normal desktop whenever you want it.

To install it, download **SimpleLauncherHTPC-…-Setup.exe** from the newest release whose name starts with
"SimpleLauncher for Windows" on the [releases page](../../releases) and run it. It needs 64-bit Windows 10 or 11.
It isn't code-signed yet, so Windows may say "Windows protected your PC" the first time: choose
**More info › Run anyway**. It looks for updates by itself and shows a small green dot on Settings when one
is out; you can also check in **Settings › Information › Software update** or with the Launcher Updater tile.

**Current Windows version: V1.2** (build 231226-2.2).

---

<sub>SimpleLauncher is an independent project and isn't affiliated with Amazon, Google, Plex or any head unit maker.</sub>
