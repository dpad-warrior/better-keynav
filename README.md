# DumbKeyNav

<p align="center">
  <img src="docs/images/logo.svg" alt="DumbKeyNav logo" width="128" height="128">
</p>

<p align="center"><b>DumbKeyNav, not so dumb tho.</b></p>

Use Android apps from a keypad, even the ones made only for fingers. DumbKeyNav is an accessibility service that lets you get around touchscreen apps with physical keys: jump to anything on screen, tap, swipe and zoom without touching the display.

## Why it exists

I wanted my Qin F21 Pro to be a phone I could really use. It has a keypad, but most apps are made for fingers: buttons that ignore OK, screens that only move with a swipe, maps that need a pinch.

Then I found [BetterKeyNav](https://github.com/dpad-warrior/better-keynav), and it showed me how far a keypad can go. I started adding what I was missing: gestures from the number keys, and simulated touches for the apps that ignore everything else. The ideas kept coming, too many for someone else's project, so they got a home of their own. That's how DumbKeyNav was born.

## Credit where it's due

DumbKeyNav is a fork of **[BetterKeyNav](https://github.com/dpad-warrior/better-keynav)** by **[dpad-warrior](https://github.com/dpad-warrior)**, and it wouldn't exist without it. It was a huge inspiration, and it's still the foundation here: Quick Jump, the focus highlight, touch lock, D-pad remapping and the engine that reads the keys all started there.

On top of that, DumbKeyNav adds:

- the gesture grid, with swipes, drags, zoom and twirl
- a pointer you move with the D-pad
- two jobs for the same key, one when pressed and one when held
- real touches, for Quick Jump and for the OK button
- a choice of what tapping and holding a label does
- colors and opacity for labels and banners
- a faster, subtler focus highlight
- a pause during phone calls, and a backup of the settings
- a new look for the settings, and a new logo

If you like this app, go and leave a star on the original too.

## Features

The [guide](docs/guide.md) explains how to set up and use each one.

- 🏃 **Quick Jump**: press a key and everything on screen gets a small label. Press a label's key to go straight to that item.
  - Labels are **numbers** (up to 10 per page) or **letters** (up to 26), with D-pad left and right to change page.
  - Choose whether a tap on a label focuses or clicks, and whether holding it long-presses. A modifier key does the opposite of a tap.
  - **Real touch** clicks for apps that ignore normal ones, such as Telegram.
  - Pick the **color and opacity** of labels and banners.
- 👉 **Gesture grid**: tap, long-press, swipe, drag, zoom and twirl from the keypad, on a 3×4 grid laid out like its keys. It can stay open, so OK repeats the same gesture.
- 🖱️ **Pointer**: an arrow you move with the D-pad and tap with OK, for maps, games and anything without labels.
- ✌️ **One key, two jobs**: press it for one feature, hold it for another.
- 👆 **OK as a real touch**: in the apps you pick, OK touches the selected item instead of clicking it. Hold it for a long press.
- 🔲 **Focus highlight**: a border around the selected item, for phones that hide it.
- ↕️ **Easier scrolling and jumping**: up and down scroll through items taller than the screen, and two keys jump to the first and last item.
- 🚫 **Touch lock**: hold a key to block or unblock the touchscreen, turning your device closer to a traditional dumbphone.
- ⌨️ **Input mode**: DumbKeyNav gets out of the way while you type. Press OK on a text field to start and Back to stop.
- ✢ **D-pad remapping** *(needs Shizuku)*: turn keyboard keys into D-pad up, down, left, right and OK, for QWERTY phones without a real D-pad, like the Titan series.
- 🔔 **Shortcuts**: keys for the notification shade and quick settings.
- 📞 **Pause during calls**: your keys go to the call, so you can press `*` and `#` when a voice menu asks.
- 💾 **Backup**: save your settings to a file and restore them.
- 📱 **Per-app lists** for the focus highlight, touch lock and both kinds of real touch.

## Devices

I build and test it on my **Qin F21 Pro** (Android 14), and that's the only phone where I've tried the gesture grid, OK as a real touch and the new focus highlight.

It's meant for any phone with a hardware keypad or QWERTY keyboard. The original project was tested on:

- Unihertz Titan Pocket (Android 11)
- Unihertz Titan 2 (Android 16)
- Qin F21 running Dumbdroid (Android 14)

It should run on Android 8.1 and newer, but other devices are less tested, and the OEM skin can change how focus behaves.

## Install

> [!IMPORTANT]
> From Android 13, sideloaded apps need one extra step before you can turn on their accessibility service: go to **Settings > Apps > DumbKeyNav**, open the three-dot menu at the top right and choose **Allow restricted settings**.

1. Download the APK from the [latest release](https://github.com/gabgab37/dumbkeynav/releases/latest) and sideload it (or build it from source). If you have BetterKeyNav from the original project, uninstall it first: the two are signed with different keys.
2. Open the app and pick a label style when it asks.
3. Follow the steps at the top of the app to turn on the DumbKeyNav service in Accessibility settings.
4. Set a Quick Jump key, then see the [guide](docs/guide.md) for the rest.

## Privacy

DumbKeyNav needs the accessibility permission to read your key presses and find the items on screen. Everything stays **on your phone**: it doesn't save what's on the screen, and it doesn't even ask for internet access.

## Shizuku

D-pad remapping needs **Shizuku**, which you can install from [Shizuku's GitHub releases](https://github.com/RikkaApps/Shizuku/releases). Everything else works without it, with one exception: a short press of the touch lock key only reaches other apps through Shizuku.

## License

[MIT](LICENSE). You're free to use, modify and share it, including in closed-source projects, as long as
you keep the copyright and license notice. The original copyright belongs to dpad-warrior.
