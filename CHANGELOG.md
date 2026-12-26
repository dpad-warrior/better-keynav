# Changelog

## [0.5.0-beta](https://github.com/dpad-warrior/better-keynav/compare/v0.4.1-beta...v0.5.0-beta) (2026-12-26)


### Features

* notification shade cycle and heads-up hide/clear keys ([#49](https://github.com/dpad-warrior/better-keynav/issues/49)) ([c8f24ba](https://github.com/dpad-warrior/better-keynav/commit/c8f24ba788a8d5248520df0b200ff7e823b6ec27))
* touch gesture key bindings ([#47](https://github.com/dpad-warrior/better-keynav/issues/47)) ([16845fa](https://github.com/dpad-warrior/better-keynav/commit/16845faa1094ef317fe41d58b6d6d20b0fe0e9b0))

## [0.4.1-beta](https://github.com/dpad-warrior/better-keynav/compare/v0.4.0-beta...v0.4.1-beta) (2026-12-11)


### Bug Fixes

* close Quick Jump on screen off and over System UI text fields ([#38](https://github.com/dpad-warrior/better-keynav/issues/38)) ([64c82c4](https://github.com/dpad-warrior/better-keynav/commit/64c82c4e073b52bf3fa4fa9bfc5d4f5047601e70))
* inject D-pad keys through Shizuku's binder instead of a UserService ([#34](https://github.com/dpad-warrior/better-keynav/issues/34)) ([52ead1b](https://github.com/dpad-warrior/better-keynav/commit/52ead1bbea723ba73917d3e9e7ade2f9ca31c7b4))

## [0.4.0-beta](https://github.com/dpad-warrior/better-keynav/compare/v0.3.0-beta...v0.4.0-beta) (2026-12-09)


### Features

* guide Android 13+ users through Allow restricted settings ([#25](https://github.com/dpad-warrior/better-keynav/issues/25)) ([9817f7d](https://github.com/dpad-warrior/better-keynav/commit/9817f7d544e92ebd56985d4928d251be93da9c74))
* **settings:** D-pad-first settings redesign ([#27](https://github.com/dpad-warrior/better-keynav/issues/27)) ([3eb2463](https://github.com/dpad-warrior/better-keynav/commit/3eb24631c575981b9f48167dab1379d032ce496f))

## [0.3.0-beta](https://github.com/dpad-warrior/better-keynav/compare/v0.2.0-alpha...v0.3.0-beta) (2026-12-07)


### ⚠ BREAKING CHANGES

* rename the app to BetterKeyNav ([#19](https://github.com/dpad-warrior/better-keynav/issues/19))
* debug mode and the Jump to FAB / close-shade bindings are gone.
* the app is now BetterKeyNav (com.dpadwarrior.betterkeynav) and installs as a separate app. Releases are now signed with a release key; 0.1.0 and 0.2.0-alpha were debug-signed, so uninstall the old BetterDpad app and set up the new one.

### Features

* added dpad mode for keyboard devices without dpad ([#16](https://github.com/dpad-warrior/better-keynav/issues/16)) ([943a61d](https://github.com/dpad-warrior/better-keynav/commit/943a61dfa473afcd37cadb3a6b971359dafc632f))
* allow list for focus indicator feature ([e393f1c](https://github.com/dpad-warrior/better-keynav/commit/e393f1cb42f96aa5e1e5296b699869206883f605))
* click mode ([3b9fdf6](https://github.com/dpad-warrior/better-keynav/commit/3b9fdf6e0cffefce44d7833ee662cdab8cf46770))
* describe the accessibility service in Android settings ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* first iteration of hint mode ([#17](https://github.com/dpad-warrior/better-keynav/issues/17)) ([c696a16](https://github.com/dpad-warrior/better-keynav/commit/c696a1609245d52e5b741b50d42cf52fa1cbc490))
* first-run dialog to pick the Quick Jump hint style (numbers or letters) ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* fold Click Mode into Quick Jump as a held, configurable modifier key ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* improving input detections ([#18](https://github.com/dpad-warrior/better-keynav/issues/18)) ([e7447dd](https://github.com/dpad-warrior/better-keynav/commit/e7447dd029e58bb148b201f4f48bb6e2a4a91126))
* key bindings to open the notification shade and quick settings ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* new D-pad app icon ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* Quick Jump, Click mode and D-pad remap in the notification shade and quick settings ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* rename the app to BetterKeyNav ([#19](https://github.com/dpad-warrior/better-keynav/issues/19)) ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* scroll a cut-off focused item into view before moving focus on up/down, with a settings toggle ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* skip letters remapped to the D-pad when labelling Quick Jump hints ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* touch lock with a per-app filter ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* two-state input mode with floating indicator ([c7e534c](https://github.com/dpad-warrior/better-keynav/commit/c7e534c7b37b70a3bf40196ac12d070b8c1b85bd))


### Bug Fixes

* async D-pad key injection; stronger toggle focus UX ([5a30f36](https://github.com/dpad-warrior/better-keynav/commit/5a30f361844c22fd8139056bc158c895257a1a05))
* connect to Shizuku when the service starts, so remapped keys aren't lost after an update ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* darken hint and banner label backgrounds so white text stays readable ([#24](https://github.com/dpad-warrior/better-keynav/issues/24)) ([f4f9573](https://github.com/dpad-warrior/better-keynav/commit/f4f95733f4168e77fc10de420b15a146e3678fe3))
* hint/click mode badge position and Back leaking to foreground app ([4849fdc](https://github.com/dpad-warrior/better-keynav/commit/4849fdca856dc706cf3f26bfc7e6bed7dcd89374))
* keep per-key and on-screen-content logs out of release builds ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))
* prioritize hint match over toggle key in Quick Jump ([460f3e8](https://github.com/dpad-warrior/better-keynav/commit/460f3e88731fc38326c44704dba181467b52664a))
* stop leaking Shizuku key-service processes across reinstalls and updates ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))


### Code Refactoring

* remove debug mode and the Jump to FAB and close-shade bindings ([342bd39](https://github.com/dpad-warrior/better-keynav/commit/342bd3970edfdefd4526303acf9e4b52d3d5be3f))

## [0.2.0-alpha](https://github.com/dpad-warrior/better-dpad/compare/v0.1.0-alpha...v0.2.0-alpha) (2026-02-25)


### Features

* added ability to override behaviors for specific apps ([#14](https://github.com/dpad-warrior/better-dpad/issues/14)) ([af4d7e3](https://github.com/dpad-warrior/better-dpad/commit/af4d7e35990329ca70a4fc490f31df424b04cae7))
* converted UI from XML to JetPack ([#7](https://github.com/dpad-warrior/better-dpad/issues/7)) ([be41233](https://github.com/dpad-warrior/better-dpad/commit/be41233237464907e5a12e7074daf5575b955cb2))
* first iteration of settings UI ([574118a](https://github.com/dpad-warrior/better-dpad/commit/574118a42e2107064aebf9a818bdd2de470d4b26))
* global toggle to turn on or off the app ([#13](https://github.com/dpad-warrior/better-dpad/issues/13)) ([1e7ace4](https://github.com/dpad-warrior/better-dpad/commit/1e7ace4f133aaa9ab08cdcf24cda20fb5c1f2495))


### Bug Fixes

* should not intercept for when keyboard is active ([#12](https://github.com/dpad-warrior/better-dpad/issues/12)) ([53d272f](https://github.com/dpad-warrior/better-dpad/commit/53d272ff838351c879e4fc7cec36715ba9f2675c))

## [0.1.0-alpha](https://github.com/dpad-warrior/better-dpad/compare/v0.0.0-alpha...v0.1.0-alpha) (2026-02-07)


### Features

* MVP features ([#1](https://github.com/dpad-warrior/better-dpad/issues/1)) ([26a022d](https://github.com/dpad-warrior/better-dpad/commit/26a022d7e5b48090ec6e3e8ae522e57c536612c3))


### Bug Fixes

* token location ([#3](https://github.com/dpad-warrior/better-dpad/issues/3)) ([90cd9a2](https://github.com/dpad-warrior/better-dpad/commit/90cd9a2d9f77f69c9a4a5aa131dec89eb44be814))
