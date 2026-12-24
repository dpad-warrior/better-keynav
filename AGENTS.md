# Agent instructions for DumbKeyNav

DumbKeyNav is the app's name since 1.0.0. The code, the application id and the log tag keep the
original name, BetterKeyNav.

Guidance for any coding agent (Claude Code, Codex, Cursor, Gemini, etc.) working in this repo.

## Project

Android app (minSdk=27, targetSdk=36). Jetpack Compose UI. Core logic lives in an
`AccessibilityService` (`app/src/main/java/com/dpadwarrior/betterkeynav/accessibility/AccessibilityService.kt`)
that intercepts hardware key events for d-pad navigation, Quick Jump/hint mode, and click
injection, plus overlay windows (`QuickJumpOverlay.kt`, `FocusHighlightOverlay.kt`) drawn via
`TYPE_ACCESSIBILITY_OVERLAY`.

## Testing key-interception changes

Whenever you change `AccessibilityService.onKeyEvent`, `KeyPipeline`, its Android adapters
(`AndroidKeyAdapters.kt`), `QuickJumpOverlay`, `FocusHighlightOverlay`, or anything else that
intercepts hardware key events, verify it
end-to-end on the real device plugged in over adb before calling it done (don't use an emulator for
this; automated smoke tests may run on one, but don't replace this check) — these bugs don't show up in
unit tests and `adb shell input keyevent` gives false negatives (it never reaches
`onKeyEvent()`'s accessibility filter pipeline).

On the Titan 2 (no root; SELinux blocks `adb shell sendevent`), that means asking the user to press
the physical keys while you capture `adb logcat`. See
[`docs/testing/accessibility-key-verification.md`](docs/testing/accessibility-key-verification.md)
for that workflow, the `sendevent` technique for rooted devices, and the pitfalls.

## Smoke test

`scripts/smoke_test.py` drives the `:testbed` app on an emulator (never on a phone: it replaces the
app's settings). CI runs it on the release-please PR and by manual trigger
(`.github/workflows/smoke.yml`). Each testbed screen has a known answer in the script, so change both
together. It adds no test code to the app; don't use `uiautomator` in it, which suspends
accessibility services.

## Shizuku key injection: do not go back to a UserService alone

`ShizukuKeyInjector` calls the hidden `IInputManager.injectInputEvent` through
`ShizukuBinderWrapper`, from our own process. It deliberately starts no Shizuku UserService
([issue #28](https://github.com/dpad-warrior/better-keynav/issues/28)): on some firmware, Shizuku's
UserService starter crashes before any of our code runs.

| Starter step | Shizuku 13.5.4 | Shizuku 13.6.0 | Firmware that crashes there |
|---|---|---|---|
| `systemMain()` creates an `Application` for package `android` | yes | yes | Sidephone |
| `makeApplication()` creates one for our package | no | yes | MediaTek (Titan phones) |

Confirmed:

- The Shizuku-API source pinned by each version makes the calls in the table.
- Titan 2 (Android 16), 13.6.0: the UserService hit an NPE in `LoadedApk.makeApplicationInner`.
- Titan Pocket (Android 11), 13.5.4: the UserService worked.
- Sidephone, 13.5.4 (reporter's log): NPE in a `GmsCompat` hook under `systemMain()`.
- The current injection works on the Titan 2 (13.6.0) and Titan Pocket (13.5.4).

Reported or inferred, not confirmed:

- MediaTek's added code skips package `android` (from reporters decompiling their firmware, in
  [RikkaApps/Shizuku#1198](https://github.com/RikkaApps/Shizuku/issues/1198)).
- The Titan Pocket's UserService crashes on 13.6.0 for the same reason (reported; no log seen).
- The Sidephone's null string is the process name and its firmware derives from GrapheneOS. The
  crashing hook's source wasn't found.
- The current injection works on the Sidephone (reported by the author of the change).

The risk in this approach is Android's hidden API restrictions: Android 16 logs both reflective
calls as `unsupported` but allowed. Retest key injection on a real device when raising `targetSdk`
or supporting a new Android version.
