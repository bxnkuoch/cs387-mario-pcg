# Mario Level Generator (CS 387 Project 4, Team DBGP)

A procedural level generator for the Mario framework. It uses a grammar to build levels and the framework's A* agent to check that each level can be finished.

- Generator: `src/levelGenerators/grammar/LevelGenerator.java`
- Driver: `src/GenerateLevels.java`
- 20 generated levels: `levels/DBGP/`
- Full write-up (method, design choices, results): [`DESCRIPTION.MD`](DESCRIPTION.MD)

## Approach

The generator combines a level grammar with an agent-based playability check:

1. **Grammar.** A level is built left to right from these rules, picking each `Challenge` at random:
   ```
   Level     -> Intro Body Outro
   Body      -> Phase Phase ... Phase   (until the level is full)
   Phase     -> Challenge Challenge [Challenge] Rest
   Challenge -> Gap | Pipes | Stairs | EnemyGroup | Platforms | Cannon | Hill
   ```
   Each rule is a Java method that writes one section of tiles. A `Rest` is just a short stretch of flat ground with coins or bonus blocks and no enemies, giving the player a break between challenges. 
2. **Difficulty.** Difficulty goes from 0 at the start to 1 at the end. Later sections get more gaps,
   wider gaps, more enemies (and harder enemy types), more cannons, etc.
3. **Fairness.** Constraints are added so gaps are at most 4 tiles, steps at most 3, pipes and stairs at most 4 tall,
   and every obstacle has room to run up and land.
4. **Validation.** The A* agent plays each level. If it doesn't reach the flag, the level is rebuilt
   from a derived seed (retries up to 20 times but this hasn't been an issue)

All randomness comes from one seeded `java.util.Random`, so the same seed always gives the same level.

## Requirements

Java 11 or newer. No other libraries.

## How to run

Run all commands from the repository root (the folder with `src/`, `img/` and `levels/`),
otherwise the game can't find its images.

Compile (macOS/Linux, on Windows use IntelliJ, see below, or list the source files manually):

```bash
javac -d bin $(find src -name "*.java")
```

Generate 20 levels into `levels/DBGP/`:

```bash
java -cp bin GenerateLevels
```

Optional arguments: `count baseSeed outDir width` (defaults: `20 387 levels/DBGP 200`).

Play a level: set the level path in `src/PlayLevel.java` (it currently points to ./levels/DBGP/lvl-10.txt), recompile, then run:

```bash
java -cp bin PlayLevel
```

By default, `PlayLevel` has the A* agent play the level with graphics on, so you can watch it finish.
To play the level yourself (arrow keys to move, `S` to jump, hold `A` to run or shoot fireballs as Fire Mario), comment out the `runGame(...)` line
in `src/PlayLevel.java`, uncomment the `playGame(...)` line above it, recompile, and run again.

In IntelliJ: it's easiest to open the repository root, mark `src` as Sources, set the run configuration's
working directory to the repository root, and simply run `GenerateLevels` or `PlayLevel`.

## Reproducing the results

Level `i` uses seed `387 + i`, so running `GenerateLevels` with the defaults gives the same 20 levels.
Expected output: every level shows `A*=WIN (rerun WIN)`, and the variety score is `11.0%`.
Per-level results are saved in `levels/DBGP/metrics.csv`.

## Third-party code and assets

We did not use any external libraries. Our own code is `src/levelGenerators/grammar/LevelGenerator.java` and `src/GenerateLevels.java`; everything else comes from:
- Mario AI Framework by Ahmed Khalifa (https://github.com/amidos2006/Mario-AI-Framework), including its engine, sprites, and example levels
- Robin Baumgarten's A* agent (bundled with the framework), used unchanged to check that levels can be finished