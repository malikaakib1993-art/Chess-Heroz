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

## Current prototype status
The current Android prototype includes a dark gold-accented home screen with a custom vector Caissa-inspired winged-queen emblem, and custom Canvas-rendered fantasy chess-piece silhouettes (king, queen, rook, bishop, knight, pawn) with gold/dark finishes, capture-square and check warning rings, and a gameplay HOME control, plus an endgame result overlay with Victory / Game Over / Draw states, Rematch and Home actions, and 190 ms interpolated piece-movement animations for player and Caissa moves, animated capture bursts with sparks, and golden promotion/castling effects and Collection / Settings placeholder pages, a playable 8×8 board, local Caissa opponent, opening-name display with optional offline text-to-speech, move hints, undo, castling, promotion choice, check/checkmate/stalemate messages, insufficient-material / 75-move / fivefold-repetition draw checks, and Easy / Normal / Hard search settings. Finished games lock board input. Move generation lives in `ChessEngine.kt` and is checked against published perft node counts. The computer opponent thinks on a background thread with a per-move time limit, and unfinished games are saved and can be resumed with CONTINUE. The current UI and AI are not yet a faithful recreation of the original game.

## Build
APK builds are intentionally manual while development continues. Open **Actions → Build Android APK → Run workflow** only when a test build is wanted, then download the `chess-heroz-debug-apk` artifact after a successful run.

## Assets and rights
Do not redistribute proprietary assets extracted from the original APK unless you have the necessary rights or permission. The extracted material is treated as private reference; the game implementation will use original/replacement assets.

- Gameplay identity follows the selected avatar: the board header, check/checkmate messages, and AI turn label show CAISSA or NATALIA consistently.
- Starting a match now plays a short character entrance cut-in: the selected Caissa/Natalia emblem scales in over a dark gold-ring backdrop before the board is revealed.
- The board now displays subtle algebraic coordinates (a–h and 1–8) along its edges for easier move reading.
- Terminal results now reveal with a short gold-ray burst and a gently scaling result panel for wins, checkmates, and draws.
