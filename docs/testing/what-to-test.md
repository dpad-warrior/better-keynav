# What to consider when writing tests

Read this before adding tests or changing how keys are handled. It lists what a test should
protect, not how the test setup is built.

Most of the risk is in key handling: for every event, `KeyPipeline` decides whether to consume it,
replace it or pass it on, and `BetterKeyNavAccessibilityService` only hands it the events. A wrong
answer affects every app on the device, including the lockscreen.

## Choosing a test

- Prefer driving a sequence of key events and asserting what the app would receive, and what
  appears on screen. That survives refactoring.
- Add a unit test for a pure function with many input combinations, where covering each case
  through key presses would be slow and wordy.
- For a bug fix, add the failing key sequence first.

## Behaviour to protect

These are the intended rules. A test that contradicts one has found a bug or a deliberate change
in behaviour, and the change should say which.

- **Lockscreen safety:** while a System UI text field is focused, every key passes through.
- **Off switch:** with the app disabled, or while a key binding is being captured, every key passes
  through.
- **No half presses:** the app receives both `ACTION_DOWN` and `ACTION_UP` for a key, or neither.
- **Quick Jump is modal:** while it is open it owns the keys, including Back.
- **Input Mode:** keys type normally, and there is always a way out.
- **D-pad remap:** a mapped key never types its letter outside Input Mode.
- **Touch Lock:** a short press keeps its normal job, and the lock can never get stuck on.
- **Notification keys:** the Notification shade key cycles closed, notifications, quick settings, closed; the Hide popup notification key goes to the app when no heads-up is showing; none of them leaves the app an UP without its DOWN.

## Cases to cover for any key-handling change

- The state changes between a key's DOWN and UP: Quick Jump opens or closes, Input Mode starts or
  ends, the focused window changes, the service is disabled.
- Two keys overlap: the second goes down before the first comes up.
- An UP never arrives, or arrives without a DOWN.
- A key is held. The service sees one DOWN and later the UP, because Android adds key repeats after
  the accessibility filter, so a long press needs a timer.
- There is no active window, or the focused node disappears mid-sequence.
- Shizuku is unavailable or stops while in use, so nothing can be injected.
- The on-screen keyboard opens or closes on its own.
- The current package is System UI, which gets only some of the bindings.
- Settings change while a mode is active, such as the Touch Lock key being rebound.
- The shade is opened or closed by hand between presses of the notifications key.

## Shizuku injection cases

D-pad remap and Touch Lock send keys through Shizuku.

- A mapped key is sent as a down and an up.
- With Shizuku stopped, not allowed, or the `IInputManager` lookup failing, the key is dropped, not
  typed.
- After the Shizuku server restarts or an injection throws, the next key recovers.

## Screens that are hard to navigate

- Compose elements that can be clicked but not focused.
- Elements taller than the screen.
- Search boxes that open the keyboard, and multi-line text fields.
- `WebView`s, and lists or carousels that trap focus.
- Enough targets to need several Quick Jump pages.
- Custom-drawn views that expose nothing to accessibility, and views that consume d-pad keys.

## What a passing test does not prove

- JVM tests don't show that Android delivers a key to the service, or that an overlay appears.
- `adb shell input keyevent` never reaches `onKeyEvent()`, so it proves nothing about
  interception.
- Changes to key interception still need checking on a real device. See
  [`accessibility-key-verification.md`](accessibility-key-verification.md).
