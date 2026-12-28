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

## Engines, clock and tournaments
Ten of the strongest open-source engines are bundled as separate programs: see [third_party/ENGINES.md](third_party/ENGINES.md) for versions, authors, licences and sources. `UciEngine.kt` runs them, `Engines.kt` lists them. An engine that is missing from a build is simply not offered, and one that fails twice forfeits its game.
Colours are drawn by lot and the board turns round for Black. Every match gives each side ten minutes (`ChessClock.kt`; it can be switched off for ordinary games). Engines are charged only for thinking, stop when the app is hidden, and against a person use at most ten seconds per move.
`Tournament.kt` holds cups and leagues, with the player or with engines only. Engine matches start from an opening drawn by lot, follow each other automatically and can run at 10 or 30 times speed.

## Build
Open **Actions → Build Android APK → Run workflow**, then download the `chess-heroz-debug-apk` artifact. The first run also compiles and checks the engines, which takes much longer; later runs reuse them until `scripts/build_engines.sh` changes. The APK is for 64-bit ARM phones.
Without `app/src/main/jniLibs` the app builds as a small version that has only LYRA and ORION.
**Emulator check** installs the app on an Android emulator and lets three engines answer a move.
Builds are signed with the public test key in `app/signing`, so a new build installs over the old one and keeps the progress. Use a private key for a store release.

## Assets and rights
Do not redistribute proprietary assets extracted from the original APK unless you have the necessary rights or permission. The extracted material is treated as private reference; the game implementation will use original/replacement assets.


## Visual design and sound
Dark gothic theme in crimson, black and gold. The eight scenes and characters in `res/drawable-nodpi` are paintings generated for this project, not taken from any other game. Pieces, board, frames and icons are drawn in code (`GothicArt.kt`), and characters breathe and sway through a bitmap mesh. Particles are in `Effects.kt`.
All sounds and music in `res/raw` were synthesised for this project, without samples or third-party material. Music and effects have separate switches in Settings, and music stops when the app is not on screen.

The soundtrack follows the match with seven separate pieces: menu, opening, gameplay, tension (check or low clock), endgame boss, victory and defeat. `MatchMusicDirector.kt` reads the match and `MusicSelector` chooses the theme, holding tension for a few seconds so that a series of checks does not make the music jump. `MusicMixer.kt` crossfades with equal power, keeps at most three players, and lets the menu and gameplay themes go on where they were left; `MusicVoices.kt` streams the files with `MediaPlayer`. `Sounds.kt` ties this to the app's lifecycle and Android's audio focus. `tools/music/compose.py` composes the opening, tension, boss, victory and defeat themes again from code. **Audio system** in Actions tests the logic and plays every theme on an Android emulator.
The display title is the `TITLE` constant in `MainActivity.kt`; the rulers are the queen LYRA and the king ORION.
Move effects: versus intro, opening-name popup, check and checkmate bands, tactic names (`ChessTactics.kt`: fork, pin, discovered and double check), recapture blades, floating points, ruler comments, a lit hint path, an animated promotion picker, and victory, grand victory and defeat scenes. The board stops redrawing when nothing moves.

## Openings and crowns
`Openings.kt` holds the named openings. Reaching one for the first time in a match unlocks it and pays crowns (10, 20 or 40 by length), which buy extra boards in Collection. The Openings tab shows each line's moves and position. The computer answers from the same list while the game is in book, favouring lines that are still locked.
