# Chess Heroz — Offline Recreation

An independent Android recreation inspired by the discontinued Chess Heroz experience.

## Project direction
- Offline chess practice against a local computer opponent.
- Original dark gothic visual direction: crimson, black and gold.
- Original/replacement character, board and visual-effect assets unless reuse rights are confirmed.
- No dependency on the original company's servers or accounts.

## Reverse-engineering findings
The supplied APK was inspected as a reference. It is a Unity 5.3.4p3 Android game with scenes for opening, gameplay, web, profile, search, settings, live play, shop and friends. Identified systems include board/piece classes, practice/player/TCP/watch controllers, TrainingBot, collection/avatar panels, Caissa effects and result animations.

This repository is an independent implementation, not a decompiled copy of the original proprietary source.

## Current prototype status
The current Android prototype includes a dark gothic home screen with two animated crowned rulers, and custom Canvas-rendered ivory and black-gold chess pieces, capture-square and check warning rings, and a gameplay HOME control, plus an endgame result overlay with Victory / Game Over / Draw states, Rematch and Home actions, and 300 ms piece-movement animations for player and computer moves, animated capture bursts with sparks, and glowing promotion/castling effects and Collection / Settings placeholder pages, a playable 8×8 board, local computer opponent, opening-name display with optional offline text-to-speech, move hints, undo, castling, promotion choice, check/checkmate/stalemate messages, insufficient-material / 75-move / fivefold-repetition draw checks, and Easy / Normal / Hard search settings. Finished games lock board input. Move generation lives in `ChessEngine.kt` and is checked against published perft node counts. The computer opponent thinks on a background thread with a per-move time limit, and unfinished games are saved and can be resumed with CONTINUE. The current UI and AI are not yet a faithful recreation of the original game.

## Build
APK builds are intentionally manual while development continues. Open **Actions → Build Android APK → Run workflow** only when a test build is wanted, then download the `chess-heroz-debug-apk` artifact after a successful run.

## Assets and rights
Do not redistribute proprietary assets extracted from the original APK unless you have the necessary rights or permission. The extracted material is treated as private reference; the game implementation will use original/replacement assets.


## Visual design and sound
Dark gothic theme in crimson, black and gold. The eight scenes and characters in `res/drawable-nodpi` are paintings generated for this project, not taken from any other game. Pieces, board, frames and icons are drawn in code (`GothicArt.kt`), and characters breathe and sway through a bitmap mesh. Particles are in `Effects.kt`.
All sounds and both music loops in `res/raw` were synthesised for this project and are played by `Sounds.kt`; music and effects have separate switches in Settings, and music stops when the app is not on screen.
The display title is the `TITLE` constant in `MainActivity.kt`; the rulers are the queen LYRA and the king ORION.
Move effects: versus intro, opening-name popup, check and checkmate bands, tactic names (`ChessTactics.kt`: fork, pin, discovered and double check), recapture blades, floating points, ruler comments, a lit hint path, an animated promotion picker, and victory, grand victory and defeat scenes. The board stops redrawing when nothing moves.

## Openings and crowns
`Openings.kt` holds the named openings. Reaching one for the first time in a match unlocks it and pays crowns (10, 20 or 40 by length), which buy extra boards in Collection. The Openings tab shows each line's moves and position. The computer answers from the same list while the game is in book, favouring lines that are still locked.
