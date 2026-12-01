# Project Description

Team DBGP, CS 387 Project 4

## Method used for generation

We used a grammar to build the levels (constructive generation), and then had the A* agent play each level to check it can be finished (generate-and-test).

### Grammar

A level is built from these rules, starting from Level:

```
Level     -> Intro Body Outro
Body      -> Phase Phase ... Phase
Phase     -> Challenge Challenge [Challenge] Rest
Challenge -> Gap | Pipes | Stairs | EnemyGroup | Platforms | Cannon | Hill
```
- Intro: 8 tiles of flat ground where Mario starts, with no enemies.
- Body: phases are added until the level is almost full. A 200-tile level gets about 4 to 6 phases.
- Phase: 2 or 3 challenges, then a rest.
- Rest: 5 to 8 tiles of flat ground with coins or bricks and no enemies.
- Outro: flat ground, a 4-step staircase, then the flag.

The level is built going from left to right. Each rule gets a function in our LevelGenerator file:
build() is the Level rule, then a loop adds the phases, and challenge() picks one of the challenge rules at random.
The pick is weighted (see Difficulty), and phases are added until the level is filled.

### Challenge rules

Each challenge is a Java method that writes one section of tiles, these consist of:

- Gap: a hole 2 to 4 tiles wide. The other side is sometimes 1 tile higher or lower.
- Pipes: 1 to 3 pipes, 2 to 4 tiles tall, with 3 to 5 tiles of space between them. Later in the
  level, pipes can have enemies between them, and some pipes have piranha plants.
- Stairs: a staircase up and down, 2 to 4 steps tall.
- EnemyGroup: 8 to 12 tiles of flat ground with enemies, sometimes with bricks and a power-up
  block above. Early enemies are Goombas, then Koopas, then Spikies and winged enemies.
- Platforms: 2 or 3 floating brick platforms in a row, each 3 or 4 tiles long and 3 tiles above the
  ground. Later in the level, the ground under them can be removed.
- Cannon: a bullet bill cannon, 1 or 2 tiles tall.
- Hill: the ground goes up or down 1 to 3 tiles.

These are the terminal rules of the grammar: each one writes tiles directly instead of expanding further.

### Difficulty

Difficulty d goes from 0 at the start of the level to about 1 at the end (roughly d = x position / level width).
Each challenge has a weight, and a challenge with a bigger weight is picked more frequently:

- Gap: 1 + 2d
- Pipes: 1.5
- Stairs: 1
- EnemyGroup: 1 + d
- Platforms: 1
- Cannon: 0.3 + d
- Hill: 1

So cannons are rare at the start, and gaps are the most common challenge near the end.
We also used d to decide gap width, number of enemies, enemy types, and how often pipes get piranha plants.

### Constraints for fairness

These are meant to keep the levels playable so Mario isn't instantly killed or the level is impossible.
The constraints are as follows:
- Gaps are at most 4 tiles wide.
- The ground goes up or down at most 3 tiles at a time.
- Pipes and stairs are at most 4 tiles tall.
- Every section starts and ends with flat ground, so Mario has room to run before a jump and to land after it.
- The 8-tile intro has no enemies, and the level ends on flat ground before the final staircase.

### Verification with the A* agent

After a level is built, the A* agent from the framework plays it without graphics,
for up to 60 in-game seconds, starting as small Mario. If it reaches the flag, the level is kept. If not, the
level is built again with a new seed (seed * 1000003 + attempt number), up to 20 attempts.

Note that this only shows that this one agent can finish the level; we did not test with human players.

## Randomness
All random choices come from one java.util.Random made from the seed. Retry seeds are calculated from
the first seed. So the same seed always gives the same level. (One caveat: the A* agent's search uses a
time budget, so on a much slower machine it could in principle fail a level that passed here, which would
trigger a retry with a different seed.)

## General architecture (and things to call out)

- The level is a grid of characters stored in the framework's MarioLevelModel. Row 0 is the top, row 15 is the bottom.
- While building, the generator keeps track of x (the next column to fill) and ground (how many rows tall the ground is).
- flat(n) fills the next n columns with ground. A gap is made by skipping columns without filling them.
- GenerateLevels.java makes levels with seeds 388 to 407, saves them as lvl-1.txt to lvl-20.txt in
  levels/DBGP/, has the A* agent play each saved level again, and writes the results to metrics.csv.

## Results

For 20 levels (200 x 16, seeds 388 to 407):

- The A* agent finished all 20 levels, and finished all 20 again on a second run.
- Every level worked on the first try. No level had to be rebuilt.
- Running the generator again with the same seeds gave exactly the same 20 files.
- On average, 11% of tiles are different between any two levels. Most of a level is sky, which is the
  same in every level, so the differences are in the ground, obstacles and enemies.
- Levels have 1 to 19 enemies and 0 to 8 gaps.

The numbers for each level are in levels/DBGP/metrics.csv.

## Third-party code and assets

We did not use any external libraries. Our own code is `src/levelGenerators/grammar/LevelGenerator.java` and `src/GenerateLevels.java`; everything else comes from:
- Mario AI Framework by Ahmed Khalifa (https://github.com/amidos2006/Mario-AI-Framework), including its engine, sprites, and example levels
- Robin Baumgarten's A* agent (bundled with the framework), used unchanged to check that levels can be finished
