# Handoff: touch-gesture key binds

You're taking over the "touch-gesture key binds" feature for BetterKeyNav, an Android accessibility
app (minSdk 27, targetSdk 36, Jetpack Compose).
Repo: https://github.com/dpad-warrior/better-keynav. Branch: `feat/touch-gesture-keybinds`.
Read `AGENTS.md` and `docs/testing/accessibility-key-verification.md` first.

## Setup
- Clone or fetch the repo, check out `feat/touch-gesture-keybinds`, and check it's based on current
  `origin/main` (`git merge-base HEAD origin/main` should equal `git rev-parse origin/main`). Rebase if not.
- Needs JDK 17 and the Android SDK (set `JAVA_HOME` / `ANDROID_HOME` if they're not in the environment).
  Check: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`. Last known result: 128 tests,
  0 failures, 6 pre-existing `@Ignore` skips.

## Ground rules
- Don't push or open a PR without asking the user.
- Only one physical test device (Titan 2, Android 16, no root) exists, and other work shares it. Don't
  install or test on it until the user says it's your turn.

## Feature
Key bindings that perform touch gestures on the currently focused element. Gestures agreed on:
tap, long-press, double-tap, and swipe up/down/left/right. Swipes were built first. A visible
on-screen cue for simulated gestures (C9-style: semi-transparent white circle with a black outline,
following the gesture path, in a non-touchable `TYPE_ACCESSIBILITY_OVERLAY`) is wanted later and isn't
built yet. Reference: https://github.com/austinauyeung/C9 (`GestureVisualization.kt`, `OverlayManager.kt`).
C9 doesn't confine gestures to an element; we do.

## What's on the branch (swipe gesture key bindings, on top of 0.4.1-beta)
- Four new bindings: `KeyBindingTarget` `SWIPE_UP/DOWN/LEFT/RIGHT`, unbound by default, in a "Gestures"
  settings section after "Touch lock". Stored in `AppPreferences` as `swipe_*_key_code`. They take part
  in normal `KeyConflicts`.
- `accessibility_service_config.xml`: `android:canPerformGestures="true"`.
- `KeyPipeline.handleKeyEvent` calls `handleSwipeKey` after the System UI text-field pass-through and the
  input-mode early return, before the D-pad remap. It's skipped while the IME is visible or touch lock
  is engaged, and never runs in Quick Jump. For a bound key it consumes DOWN/repeats/UP and dispatches
  only on DOWN with `repeatCount == 0`. `KeyInput` gained `repeatCount`.
- `KeyScreen.performSwipe(root, direction)` is in `KeyPipelineInterfaces.kt`; the Android implementation
  is `ServiceKeyScreen` in `AndroidKeyAdapters.kt`. It takes `findFocus(FOCUS_INPUT)`. If the focused
  element is under 120dp along the swipe axis, it walks up to the first ancestor that's big enough. It
  then clips the bounds to the screen, insets 32dp from the screen edges (system gesture zones) and 15%
  at each end, and swipes along the centre line in one 250ms `dispatchGesture` stroke. The pure geometry
  is in `accessibility/SwipeGeometry.kt`.
- Debug logs (tag `BetterKeyNav`): `Swipe <DIR>: bounds=… path=…`, `dispatched: …`, `completed` /
  `cancelled`.
- Tests: `SwipeGeometryTest`, `SwipeKeyTest` (`accessibility/keys/`), a `KeyConflictsTest` case.

## Not done yet
1. On-device verification of swipes. The device currently has an older build from a stale 0.4.0-beta
   base. On that build D-pad remapping is broken: the old Shizuku UserService crashes with an NPE in
   `LoadedApk.makeApplicationInner`, and logcat shows `Remapped key dropped: Shizuku CONNECTING`.
   Upstream #34 fixed this; any build from the current branch includes the fix.
2. Tap, long-press and double-tap bindings.
3. Gesture visual cue overlay.
4. Squash/reword the WIP commits before any PR, and remove this handoff file.

## On-device testing
- `adb shell input keyevent` never reaches `onKeyEvent`, and the device isn't rooted (`sendevent` is
  blocked). Have the user press the physical keys while you run
  `adb logcat -v time BetterKeyNav:D AndroidRuntime:E '*:S'`.
- After installing, turn the BetterKeyNav accessibility service off and on, because it now declares
  `canPerformGestures`. In `adb shell dumpsys accessibility`, the capabilities value should include 32
  (gestures).
- If adb goes through a slow remote tunnel, large APK installs can fail partway with a bare
  "Performing Streamed Install". Install from the machine the phone is plugged into instead.
- Suggested swipe test: install, re-enable the service, and confirm D-pad remapping works (no
  `Remapped key dropped: Shizuku …` lines). Bind the four swipe keys in Settings > Gestures. On a
  vertically scrolling list (e.g. the Settings app), focus an item and press each swipe key once while
  capturing logcat. Check the logged bounds/path stay inside the focused element (or its scrollable
  parent) and that the content scrolls the expected way (Swipe Up = finger moves up = content scrolls
  down).
