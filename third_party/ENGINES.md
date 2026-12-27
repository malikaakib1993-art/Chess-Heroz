# Bundled chess engines

The app starts these engines as separate programs and talks to them over the UCI text protocol.
Each stays under its own licence; the licence texts are in `app/src/main/assets/licences` and can be
read in the app under Settings → Engines and licences.

| Engine | Version (tag) | Authors | Licence | Source |
|---|---|---|---|---|
| Stockfish | 19 (`sf_19`) | The Stockfish developers | GPL-3.0 | https://github.com/official-stockfish/Stockfish |
| Reckless | 0.9.0 (`v0.9.0`) | Arseniy Surkov, Shahin M. Shahin, Styx | AGPL-3.0 | https://github.com/codedeliveryservice/Reckless |
| PlentyChess | 8.0.0 (`b-v8.0.0`) | Yoshie2000 | GPL-3.0 | https://github.com/Yoshie2000/PlentyChess |
| Alexandria | 9.1.0 (`v9.1.0`) | Zuppa, CJ and contributors | GPL-3.0 | https://github.com/PGG106/Alexandria |
| Stormphrax | 8.0.0 (`v8.0.0`) | Ciekce | GPL-3.0 | https://github.com/Ciekce/Stormphrax |
| Caissa | 2.0 (`2.0`) | Michal Witanowski | MIT | https://github.com/Witek902/Caissa |
| Berserk | 14 (`14`) | Jay Honnold | GPL-3.0 | https://github.com/jhonnold/berserk |
| Obsidian | 16 (`v16.0`) | Gabriele Lombardo | GPL-3.0 | https://github.com/gab8192/Obsidian |
| Halogen | 16 (`v16`) | Kieren Pearson | GPL-3.0 | https://github.com/KierenP/Halogen |
| Clover | 9.1 (`v9.1`) | Luca Metehau | GPL-3.0 | https://github.com/lucametehau/CloverEngine |

`scripts/build_engines.sh` is the complete recipe: it downloads the sources at these tags and the
matching networks (checked by SHA-256), applies the few small changes written in the script, and
compiles them. The phone build of Obsidian uses [SIMDe](https://github.com/simd-everywhere/simde) (MIT).
Endgame tablebase support is left out of Reckless.

With `CHECK=qemu-aarch64` the script runs every engine's own benchmark and compares the number of
visited positions with the number its authors published for the release. All ten phone builds pass.
Reckless visits 3,588,649 instead of 3,652,336 positions on ARM because it rounds sums in another
order there; its evaluations are the same.

Not included: Komodo and Dragon (commercial, closed source).
