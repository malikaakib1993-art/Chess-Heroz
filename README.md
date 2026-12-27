# Chess Heroz — Offline Recreation

An independent Android recreation inspired by the discontinued Chess Heroz experience.

## Project direction
- Offline chess practice against a local computer opponent.
- Dark fantasy / gold-accented visual direction inspired by the historical home-screen reference.
- Original/replacement character, board and visual-effect assets unless reuse rights are confirmed.
- No dependency on the original company's servers or accounts.

## Reverse-engineering findings
The supplied APK was inspected as a reference. It is a Unity 5.3.4p3 Android game with scenes for opening, gameplay, web, profile, search, settings, live play, shop and friends. Identified systems include board/piece classes, practice/player/TCP/watch controllers, TrainingBot, collection/avatar panels, Caissa effects and result animations.

This repository is an independent implementation, not a decompiled copy of the original proprietary source.

## Build
GitHub Actions builds the Android debug APK. Open **Actions → Build Android APK** and download the `chess-heroz-debug-apk` artifact after a successful run.

## Assets and rights
Do not redistribute proprietary assets extracted from the original APK unless you have the necessary rights or permission. The extracted material is treated as private reference; the game implementation will use original/replacement assets.
