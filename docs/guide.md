# DumbKeyNav guide

How to set up DumbKeyNav and use each feature. Setting names are in **bold**, as they appear in the app.

- [Setup](#setup)
- [Quick Jump](#quick-jump)
- [Typing in text fields](#typing-in-text-fields)
- [Focus highlight and moving around](#focus-highlight-and-moving-around)
- [OK as a real touch](#ok-as-a-real-touch)
- [Gesture grid](#gesture-grid)
- [Touch lock](#touch-lock)
- [D-pad remapping](#d-pad-remapping)
- [System shortcuts](#system-shortcuts)
- [Choosing apps](#choosing-apps)
- [Troubleshooting](#troubleshooting)

## Setup

1. Install the APK and open DumbKeyNav.
2. Pick a hint style: **Numbers** for a T9 keypad, **Letters** for a QWERTY keyboard.
3. On Android 13 and newer, press **Open App info**, open the three-dot menu at the top right and choose **Allow restricted settings**. If it isn't there, try step 4 once and come back.
4. Press **Open Accessibility settings** and turn on DumbKeyNav.
5. Set a **Trigger key** for Quick Jump. That's enough to get started.

**Setting a key.** Select a key setting, press the key you want, then choose **Set**. **Clear** leaves the action without a key. Back can't be used. If the key already has another job in DumbKeyNav, the app says which one, and **Set** takes it away from there.

A key you assign stops doing its usual job in other apps, so choose keys you don't need. Most keys are unassigned at first, and their features do nothing until you set one.

The switch at the top of the app turns everything off and keeps your settings.

## Quick Jump

Press the **Trigger key** and every item you can use on screen gets a label. Press a label's key to go to its item.

| Key | What it does |
|---|---|
| A label's key | **Tap a label**: focuses the item, or clicks it |
| A label's key, held | **Hold a label**: long-presses the item, does the opposite of a tap, or nothing special (**Off**) |
| **Click modifier** + label | The opposite of a tap |
| D-pad left / right | Previous / next page of labels |
| Back, or the trigger key | Closes Quick Jump |

At first, a tap focuses and a hold long-presses.

**Real touch apps.** Some apps, such as Telegram, ignore the normal click. In the apps you pick here, Quick Jump clicks and long-presses with a real touch on the screen. The app then shows no selection until you press an arrow key.

**Labels and banners.** **Color** and **Opacity** change the labels and the banners. The text stays solid at any opacity.

## Typing in text fields

Press OK on a text field to start typing. DumbKeyNav then leaves your keys alone, and a banner says so. Press Back, or move off the field, to go back to navigating.

This happens by itself when an on-screen keyboard opens.

## Focus highlight and moving around

- **Focus highlight** draws a border around the selected item, for phones that hide it. Off at first. **Focus highlight apps** limits it to some apps.
- **Scroll through tall items** makes up and down show the rest of an item taller than the screen before moving on. On at first.
- **Jump to first** and **Jump to last** move to the first or last item on screen.

## OK as a real touch

In some apps you can select a button, but OK does nothing. Add those apps to **OK touch apps**: OK then touches the middle of the selected item, and holding OK is a real long press.

- With nothing selected, or on a slider or a whole web page, OK works as usual.
- On a text field, OK still starts typing.
- While you hold OK, pressing another key cancels the touch.
- **OK key** is the D-pad center. Change it only if your phone uses another key.

## Gesture grid

Swipe, tap, zoom and twirl from the keypad. The grid splits the screen like a phone keypad:

```
1 | 2 | 3
4 | 5 | 6
7 | 8 | 9
* | 0 | #
```

Set a **Gesture grid key** first. Then use it either way:

- **Quick:** hold the grid key, type the gesture, let go to run it.
- **Relaxed:** tap the grid key, type the gesture, press OK.

| Type | Gesture |
|---|---|
| `5` | Tap in the middle |
| `5`, held | Long press in the middle |
| `5` `5` | Double tap |
| `8` `5` `2` | Swipe up |
| `8` `5` `2`, last key held | Slow drag up |
| `5`, then D-pad up / down | Zoom in / out around 5 |
| `5`, then D-pad right / left | Twirl right / left around 5 |

Press an arrow again for a bigger zoom (up to 3 times) or twirl (up to 4 times). You can combine the two. With no number first, zoom and twirl happen in the middle of the screen. Back cancels.

**Keep grid open** leaves the grid open after a gesture, to repeat it:

- OK runs the same gesture again, as many times as you like.
- Typing starts a new gesture.
- Back clears the gesture, and only the grid key closes the grid.
- Volume and call keys keep working.

Gestures don't run over the notification shade or the lockscreen, or while touch is locked. The grid closes when the screen turns off.

## Touch lock

Hold the **Long-press key** to block the touchscreen, and hold it again to unblock it. **Touch lock apps** limits it to some apps.

A short press still does the key's other DumbKeyNav job, if it has one. Otherwise the press only reaches the app if [Shizuku](#d-pad-remapping) is running; without it, the short press is lost. The gesture grid key can't also be the touch lock key.

## D-pad remapping

For keyboards with no D-pad: turns keys of your choice into up, down, left, right and select.

This needs [Shizuku](https://github.com/RikkaApps/Shizuku/releases):

1. Install Shizuku and start it, with wireless debugging or root.
2. In DumbKeyNav, select **Requires Shizuku** under **D-pad remapping** and allow access.
3. Turn on **Remap keys to D-pad** and set the keys.

While you type in a text field, remapped keys type their letters. Unless your phone is rooted, start Shizuku again after each reboot.

## System shortcuts

**Open notifications** and **Open quick settings** pull down the shade from any app.

## Choosing apps

Four features have an app list. **Applies to** sets how it works:

- **All except selected**: on everywhere but in the apps you pick.
- **Only selected**: on only in the apps you pick.

| List | At first |
|---|---|
| **Focus highlight apps** | All apps |
| **Touch lock apps** | All apps |
| **Real touch apps** | No apps |
| **OK touch apps** | No apps |

## Troubleshooting

**The switch in Accessibility settings is greyed out.** Allow restricted settings, step 3 of [Setup](#setup).

**A key does nothing in DumbKeyNav.** Check the switch at the top of the app, and that DumbKeyNav is still on in Accessibility settings. Some phones keep certain keys for themselves; try another key.

**A label or OK does nothing in one app.** Add the app to **Real touch apps** for labels, or to **OK touch apps** for OK.

**OK touches the wrong place.** The touch lands in the middle of the selected item. Take the app off **OK touch apps**, or use the gesture grid there.

**The selection disappeared.** Android hides it after a touch. Press an arrow key.

**Remapped keys do nothing.** Open Shizuku and check that it's running.

**Something else.** Open an issue with your phone, its Android version, the app where it happens and the keys you pressed.
