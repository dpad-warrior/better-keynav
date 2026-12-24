# DumbKeyNav

<p align="center">
  <img src="docs/images/logo.svg" alt="DumbKeyNav logo" width="128" height="128">
</p>

Utility tool that provides key bindings and other helpful interceptions to make pure keypad navigation in Android apps more feasible in today's touchscreen-driven world.

> [!NOTE]
> This is a fork of [dpad-warrior/better-keynav](https://github.com/dpad-warrior/better-keynav), the original BetterKeyNav project by [dpad-warrior](https://github.com/dpad-warrior).

> [!IMPORTANT]
> For devices from Android 13 onwards, there's an extra step required for sideloaded apps to enable Accessibility access, which powers all the features this tool offers.
> 
> Go to Settings > Apps > DumbKeyNav > Three-dot menu on the top right and select **Allow restricted settings**. Otherwise, you would **not be able to enable it from the Accessibility menu**.
> 
> DumbKeyNav does not persist any information that is on the screen and stays **strictly local**, and only uses Accessibility service to enable the interceptions.


## Motivation

*From the author of the original project:*

> *We are all born with the ultimate pointing device—our fingers*
> *- Steve Jobs*

With the recent anti-doom scrolling revolution and the rising amount of Android keypad phones coming out, I truly believe DPad navigation is one of the most helpful ways to break away from the habit of mindless scrolling, because as Steve Jobs implied, scrolling with our fingers is just too easy. Unfortunately, the reality is that most apps are not created with DPad users in mind. 

I hope with BetterKeyNav, we can start pushing for keypad navigation to be prioritized just as much as the touchscreen experience.

## Features

The [guide](docs/guide.md) explains how to set up and use each one.

- 🏃 **Quick Jump**: press a key and everything on screen gets a small label. Press a label's key to go straight to that item.
  - Labels are **numbers** (up to 10 per page) or **letters** (up to 26), with D-pad left and right to change page.
  - Choose whether a tap on a label focuses or clicks, and whether holding it long-presses. A modifier key does the opposite of a tap.
  - **Real touch** clicks for apps that ignore normal ones, such as Telegram.
  - Pick the **color and opacity** of labels and banners.
- 👉 **Gesture grid**: tap, long-press, swipe, drag, zoom and twirl from the keypad, on a 3×4 grid laid out like its keys. It can stay open, so OK repeats the same gesture.
- 👆 **OK as a real touch**: in the apps you pick, OK touches the selected item instead of clicking it. Hold it for a long press.
- 🔲 **Focus highlight**: a border around the selected item, for phones that hide it.
- ↕️ **Easier scrolling and jumping**: up and down scroll through items taller than the screen, and two keys jump to the first and last item.
- 🚫 **Touch lock**: hold a key to block or unblock the touchscreen, turning your device closer to a traditional dumbphone.
- ⌨️ **Input mode**: DumbKeyNav gets out of the way while you type. Press OK on a text field to start and Back to stop.
- ✢ **D-pad remapping** *(needs Shizuku)*: turn keyboard keys into D-pad up, down, left, right and select, for QWERTY phones without a real D-pad, like the Titan series.
- 🔔 **System shortcuts**: keys for the notification shade and quick settings.
- 📱 **Per-app lists** for the focus highlight, touch lock and both kinds of real touch.

## Devices

It's meant for phones with a hardware keypad or QWERTY keyboard. The original project was tested on:

- Unihertz Titan Pocket (Android 11)
- Unihertz Titan 2 (Android 16)
- Qin F21 running Dumbdroid (Android 14)

The gesture grid, OK as a real touch and the new focus highlight have been tested on a Qin F21 (Android 14) only.

It should run on Android 8.1 and newer, but other devices are less tested, and the OEM skin can change how focus behaves.

## Install

1. Download [DumbKeyNav-1.0.0.apk](releases/DumbKeyNav-1.0.0.apk) and sideload it (or build it from source). If you have BetterKeyNav from the original project, uninstall it first: the two are signed with different keys.
2. Open the app and pick a hint style when it asks.
3. Follow the steps at the top of the app to turn on the DumbKeyNav service in Accessibility settings.
4. Set a Quick Jump key, then see the [guide](docs/guide.md) for the rest.

## Shizuku

D-pad remapping needs **Shizuku**, which you can install from [Shizuku's GitHub releases](https://github.com/RikkaApps/Shizuku/releases). Everything else works without it, with one exception: a short press of the touch lock key only reaches other apps through Shizuku.

## License

[MIT](LICENSE). You're free to use, modify and share it, including in closed-source projects, as long as
you keep the copyright and license notice.
