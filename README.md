# Chess Heroz — Offline Recreation

An independent Android recreation inspired by the discontinued Chess Heroz experience.

## Project direction
- Offline chess practice against a local computer opponent.
- Original moonlit-kingdom visual direction.
- Original/replacement character, board and visual-effect assets unless reuse rights are confirmed.
- No dependency on the original company's servers or accounts.

## Reverse-engineering findings
The supplied APK was inspected as a reference. It is a Unity 5.3.4p3 Android game with scenes for opening, gameplay, web, profile, search, settings, live play, shop and friends. Identified systems include board/piece classes, practice/player/TCP/watch controllers, TrainingBot, collection/avatar panels, Caissa effects and result animations.

This repository is an independent implementation, not a decompiled copy of the original proprietary source.

## Current prototype status
The current Android prototype includes a moonlit home screen with an animated guardian emblem, and custom Canvas-rendered moonstone and obsidian chess pieces, capture-square and check warning rings, and a gameplay HOME control, plus an endgame result overlay with Victory / Game Over / Draw states, Rematch and Home actions, and 300 ms piece-movement animations for player and computer moves, animated capture bursts with sparks, and glowing promotion/castling effects and Collection / Settings placeholder pages, a playable 8×8 board, local computer opponent, opening-name display with optional offline text-to-speech, move hints, undo, castling, promotion choice, check/checkmate/stalemate messages, insufficient-material / 75-move / fivefold-repetition draw checks, and Easy / Normal / Hard search settings. Finished games lock board input. Move generation lives in `ChessEngine.kt` and is checked against published perft node counts. The computer opponent thinks on a background thread with a per-move time limit, and unfinished games are saved and can be resumed with CONTINUE. The current UI and AI are not yet a faithful recreation of the original game.

## Build
APK builds are intentionally manual while development continues. Open **Actions → Build Android APK → Run workflow** only when a test build is wanted, then download the `chess-heroz-debug-apk` artifact after a successful run.

## Assets and rights
Do not redistribute proprietary assets extracted from the original APK unless you have the necessary rights or permission. The extracted material is treated as private reference; the game implementation will use original/replacement assets.


## Visual design
The look is an original moonlit-kingdom theme drawn entirely in code (`NightArt.kt`), with a small particle system in `Effects.kt`. No artwork from any other game is included. The display title is the `TITLE` constant in `MainActivity.kt`; the guardians are the owl LYRA and the stag ORION.
Move effects: opening-name popup, check and checkmate bands, tactic names (`ChessTactics.kt`: fork, pin, discovered and double check), recapture blades, floating points, guardian comments, a lit hint path, an animated promotion picker and a grand victory. A short title sequence plays at launch and can be skipped with a tap.
Animated parts: aurora, stars and fireflies on the menus, a moon-shaped match intro, hopping pieces with trails, capture shards with board shake, castling and promotion effects, a pulsing check warning, and victory or defeat screens. The board stops redrawing when nothing moves.
