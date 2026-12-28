# DumbKeyNav guide

How to set up DumbKeyNav and use each feature. Setting names are in **bold**, as they appear in the app.

- [Setup](#setup)
- [Quick Jump](#quick-jump)
- [Pointer](#pointer)
- [Typing in text fields](#typing-in-text-fields)
- [Gesture grid](#gesture-grid)
- [Touch lock](#touch-lock)
- [Shortcuts](#shortcuts)
- [OK and arrows](#ok-and-arrows)
- [D-pad remapping](#d-pad-remapping)
- [Appearance](#appearance)
- [Phone calls](#phone-calls)
- [Choosing apps](#choosing-apps)
- [Backup](#backup)
- [Troubleshooting](#troubleshooting)

## Setup

1. Install the APK and open DumbKeyNav.
2. Pick a label style: **Numbers** for a T9 keypad, **Letters** for a QWERTY keyboard.
3. On Android 13 and newer, press **Open App info**, open the three-dot menu at the top right and choose **Allow restricted settings**. If it isn't there, try step 4 once and come back.
4. Press **Open Accessibility settings** and turn on DumbKeyNav.
5. Open **Quick Jump** and set a **Quick Jump key**. That's enough to get started.

**Finding a setting.** The main screen lists the features and shows the key that starts each one:

| | Opens |
|---|---|
| **Features** | [Quick Jump](#quick-jump), [Pointer](#pointer), [Gesture grid](#gesture-grid), [Touch lock](#touch-lock) |
| **Keys** | [Shortcuts](#shortcuts), [OK and arrows](#ok-and-arrows), [D-pad remapping](#d-pad-remapping) |
| **General** | [Appearance](#appearance), [Pause during calls](#phone-calls), [Backup and about](#backup) |

**Setting a key.** Select a key setting, press the key you want, then choose **Set**. **Clear** leaves the action without a key. Back can't be used. If the key already has another job in DumbKeyNav, the app says which one, and **Set** takes it away from there.

**Holding a key.** Hold the key instead of pressing it and the setting shows **Hold #**. A press and a hold count as two keys, so `#` can open the gesture grid when pressed and the pointer when held. This works for Quick Jump, the pointer, the gesture grid, and the shortcuts. The press then acts when you let go. If a press has no job in DumbKeyNav, it goes to the app you're using, but only with [Shizuku](#d-pad-remapping) running.

A key you assign stops doing its usual job in other apps, so choose keys you don't need. Most keys are unassigned at first, and their features do nothing until you set one.

The switch at the top of the app turns everything off and keeps your settings.

## Quick Jump

Press the **Quick Jump key** and every item you can use on screen gets a label. Press a label's key to go to its item.

| Key | What it does |
|---|---|
| A label's key | **Press a label**: focuses the item, or clicks it |
| A label's key, held | **Hold a label**: long-presses the item, or does the same as a press, or the opposite |
| **Click modifier** + label | The opposite of a press |
| D-pad left / right | Previous / next page of labels |
| Back, or the Quick Jump key | Closes Quick Jump |

At first, a press focuses and a hold long-presses.

**Real touch apps.** Some apps, such as Telegram, ignore the normal click. In the apps you pick here, Quick Jump clicks and long-presses with a real touch on the screen. The app then shows no selection until you press an arrow key.

## Pointer

An arrow you move with the D-pad, for places Quick Jump finds nothing to label: maps, games, some websites. Set a **Pointer key** first, then press it to open the pointer and again to close it.

| Key | What it does |
|---|---|
| D-pad | Moves the arrow. Hold it to go faster |
| OK | Taps at the arrow |
| OK, held | Long press |
| D-pad, at an edge | Scrolls that way. Hold it to keep scrolling |
| `2` / `8` | Scroll up / down |
| `4` / `6` | Scroll left / right |

- **Speed** sets how fast the arrow goes. **Acceleration** sets how much it speeds up while you hold a direction: **Off** keeps it steady, **High** starts slow and crosses the screen quickly. You can try them with the pointer open.
- Scrolling moves the list under the arrow. Where nothing scrolls that way, it does nothing.
- **Scroll at the edges** makes the arrow scroll when you push it against an edge of the screen. It's on by default.
- Every other key works as usual, Back included.
- While you type, the pointer hides and your keys write. It comes back afterwards.
- It closes when the screen turns off, and can't touch while touch is locked.

## Typing in text fields

Press OK on a text field to start typing. DumbKeyNav then leaves your keys alone, and a banner says so. Press Back, or move off the field, to go back to navigating.

This happens by itself when an on-screen keyboard opens.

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

Hold the **Touch lock key** to block the touchscreen, and hold it again to unblock it. **Touch lock apps** limits it to some apps.

A short press still does the key's other DumbKeyNav job, if it has one. Otherwise the press only reaches the app if [Shizuku](#d-pad-remapping) is running; without it, the short press is lost. The gesture grid key can't also be the touch lock key.

## Shortcuts

Give a key to the ones you want:

- **Open notifications** and **Open quick settings** pull down the shade from any app.
- **Jump to first item** and **Jump to last item** move to the first or last item on screen.

## OK and arrows

In some apps you can select a button, but OK does nothing. Add those apps to **OK touch apps**: OK then touches the middle of the selected item, and holding OK is a real long press.

- With nothing selected, or on a slider or a whole web page, OK works as usual.
- On a text field, OK still starts typing.
- While you hold OK, pressing another key cancels the touch.
- **OK key** is the D-pad center. Change it only if your phone uses another key.

**Scroll through tall items** makes up and down show the rest of an item taller than the screen before moving on. On at first.

## D-pad remapping

For keyboards with no D-pad: turns keys of your choice into up, down, left, right and OK.

This needs [Shizuku](https://github.com/RikkaApps/Shizuku/releases):

1. Install Shizuku and start it, with wireless debugging or root.
2. In DumbKeyNav, select **Requires Shizuku** under **D-pad remapping** and allow access.
3. Turn on **Remap keys to D-pad** and set the keys.

While you type in a text field, remapped keys type their letters. Unless your phone is rooted, start Shizuku again after each reboot.

## Appearance

- **Focus highlight** draws a border around the selected item, for phones that hide it. Off at first. **Focus highlight apps** limits it to some apps.
- **Color** and **Opacity** change the Quick Jump labels and the banners. The text stays solid at any opacity.

## Phone calls

**Pause during calls** gives your keys back to the phone while a call goes on, so `*` and `#` reach it when a voice menu asks for them. On at first.

- Everything that uses keys stops, from the moment you dial or answer until the call ends. While the phone rings, your keys still work.
- Touch lock steps aside during the call and comes back afterwards.
- Calls in apps like WhatsApp don't count.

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

## Backup

- **Save settings** writes your keys, app lists and every other setting to a file, wherever you choose.
- **Restore settings** reads that file back. It replaces all your current settings.

Use it before uninstalling the app, to move to another phone, or to share your setup. The file is plain text and lists the apps you picked, so have a look before you share it.

## Troubleshooting

**The switch in Accessibility settings is greyed out.** Allow restricted settings, step 3 of [Setup](#setup).

**A key does nothing in DumbKeyNav.** Check the switch at the top of the app, and that DumbKeyNav is still on in Accessibility settings. Some phones keep certain keys for themselves; try another key.

**A label or OK does nothing in one app.** Add the app to **Real touch apps** for labels, or to **OK touch apps** for OK.

**OK touches the wrong place.** The touch lands in the middle of the selected item. Take the app off **OK touch apps**, or use the gesture grid there.

**The selection disappeared.** Android hides it after a touch. Press an arrow key.

**Remapped keys do nothing.** Open Shizuku and check that it's running.

**Something else.** Open an issue with your phone, its Android version, the app where it happens and the keys you pressed.
