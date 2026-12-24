# BetterKeyNav

<p align="center">
  <img src="docs/images/logo.svg" alt="BetterKeyNav logo" width="128" height="128">
</p>

Utility tool that provides key bindings and other helpful interceptions to make pure keypad navigation in Android apps more feasible in today's touchscreen-driven world.

> [!NOTE]
> This is a fork of [dpad-warrior/better-keynav](https://github.com/dpad-warrior/better-keynav), the original BetterKeyNav project by [dpad-warrior](https://github.com/dpad-warrior).

> **Beta:** this is a public beta. Expect some rough edges and potential instabilities, and expect settings to change between releases.

> [!IMPORTANT]
> For devices from Android 13 onwards, there's an extra step required for sideloaded apps to enable Accessibility access, which powers all the features this tool offers.
> 
> Go to Settings > Apps > BetterKeyNav > Three-dot menu on the top right and select **Allow restricted settings**. Otherwise, you would **not be able to enable it from the Accessibility menu**.
> 
> BetterKeyNav does not persist any information that is on the screen and stays **strictly local**, and only uses Accessibility service to enable the interceptions.


## Motivation
> *We are all born with the ultimate pointing device—our fingers*
> *- Steve Jobs*

With the recent anti-doom scrolling revolution and the rising amount of Android keypad phones coming out, I truly believe DPad navigation is one of the most helpful ways to break away from the habit of mindless scrolling, because as Steve Jobs implied, scrolling with our fingers is just too easy. Unfortunately, the reality is that most apps are not created with DPad users in mind. 

I hope with BetterKeyNav, we can start pushing for keypad navigation to be prioritized just as much as the touchscreen experience.

## Features
BetterKeyNav runs as an Accessibility Service to enable the following navigation features:

- 🏃 **Quick jump to elements**: press your Quick Jump key and every focusable element on screen gets a small
  hint label. Press on the corresponding hint key to jump straight to that element. Can also assign a modifier key to hold to click on the element right away.
  - **Hint style**: choose **Numbers** (0–9, 10 per page) or **Letters** (A–Z, up to 26 per page). The app
    asks you on first launch, and you can change it later in settings. Letters works best on a full QWERTY
    keyboard.
  - Use DPad left and right keys to flip through the pages of labels.
  - **Tap or hold a label**: choose whether a tap focuses or clicks (the modifier key does the
    other), and whether holding the key long-presses the item or does the opposite of a tap.
  - **Color and opacity**: pick the color of the labels and banners, and make them see-through
    so they cover less of the app.
- ✢ **D-pad remapping** *(needs Shizuku, see below)*: turn QWERTY keys into D-pad Up/Down/Left/Right/Select, for QWERTY phones like Titan series that don't have a real D-pad.
- 👆 **OK as a real touch**: in the apps you pick, the OK key touches the focused item instead of clicking it (hold for a long press), for apps that ignore the normal click.
- 🚫 **Touch lock**: long-press a key to block/unblock the touchscreen, turning your device closer to a traditional dumbphone.
- ⌨️ **Input mode**: While you're typing in a text field, BetterKeyNav gets out of the way so keys type normally. Press Select/Enter on a field to start typing in it, and press Back (or move off the field) to go back to navigating.
- **And more!**: Key shortcuts for pulling down notification panel/quick settings, forced focus highlights (some phones like Titan Pocket hide the normal focus ring :( ), with more features coming soon!

## Devices

It's meant for phones with a hardware keypad or QWERTY keyboard. I've tested it on the following devices:

- Unihertz Titan Pocket (Android 11)
- Unihertz Titan 2 (Android 16)
- Qin F21 running Dumbdroid (Android 14)

It should run on Android 8.1 and newer, but other devices are less tested, and the OEM skin can change how focus behaves.

## Install

1. Download the latest APK from [GitHub Releases](../../releases) and sideload it (or build it from source).
2. Open the app and pick a hint style when it asks.
3. Tap the banner to open Accessibility settings, and turn on the BetterKeyNav service.

## Shizuku (only needed for D-pad remapping)

To enable D-Pad remapping, BetterKeyNav uses **Shizuku**, which you can install from [Shizuku's GitHub releases](https://github.com/RikkaApps/Shizuku/releases). **You only need Shizuku for D-pad remapping.** Every other feature works without it.

## License

[MIT](LICENSE). You're free to use, modify and share it, including in closed-source projects, as long as
you keep the copyright and license notice.
