# 0002. Testing a stochastic match engine

Status: accepted, 2026-12-02. Spec: [showcase-upgrade §3](../features/showcase-upgrade/spec.md).

## Context

The match engine is random on purpose. Before this change it used `new Random()`, as did the
player and team generators, so no test could be exact: the engine tests ran a few dozen
unseeded matches and asserted loose rates, which made them weak and, in principle, flaky.
No tournament could be reproduced.

## Decision

### 1. Seeds, not shared generators

All randomness comes from seeds, handed out by one Spring bean, `SeedSource`:

- `SeedSource` draws **tournament seeds**. `eucup.random.seed` fixes that sequence (tests,
  smoke runs); unset means random. Seeds are 53-bit so they survive JSON in a browser.
- Creating a tournament builds a `TeamGenerator`/`PlayerGenerator` from the tournament's
  seed; the bracket draw uses the same generator. The seed is stored (`tournaments.seed`,
  migration V3). `POST /api/tournaments {"seed": n}` replays a tournament: same squads,
  same bracket.
- Each match gets a `MatchEngine` built from `derive(tournamentSeed, matchId)`.
- Engine and generators take a `java.util.random.RandomGenerator` in the constructor
  (`SplittableRandom`, whose algorithm is fixed by its specification).

Why not one injected generator, as the spec first suggested: a shared generator is
consumed by concurrent requests in arbitrary order, so a stored seed would not replay
anything. Per-tournament and per-match generators make each result a function of its seed.

Limits: tournaments created before V3 got a random seed in the migration, so their squads
can't be reproduced. A match's seed includes its database id, so a replayed tournament in a
different database plays different matches; squads and bracket are identical.

### 2. Two kinds of test

**Deterministic unit tests** (`MatchEngineTest`, part of `./gradlew test`): every invariant
runs over a fixed list of 200 seeds; nothing depends on luck.
- same seed → identical events and score; different seeds → different matches;
- a golden match (seed 42) pins the exact result, so any behaviour change is noticed;
- always a winner; score = GOAL events + scored shootout kicks; extra time exactly when
  level after 90, penalties exactly when level after 120; minutes in range and ordered;
  kick-off first, full-time last;
- cards over 5,000 seeded matches: a second yellow is always followed by a red for the same
  player, never a third yellow, and a sent-off player appears in no later event (the test
  also asserts both kinds of red occurred, so the rule was exercised).

**Monte Carlo calibration** (`MatchEngineCalibrationTest`, `@Tag("calibration")`,
`./gradlew calibrationTest`): 10,000 seeded matches per pairing, fresh squads each match.

| Assertion | Band | Applies to |
|---|---|---|
| Favourite win rate rises with the gap | 5v1 > 4v3 + 4 pts > 3v3 home + 4 pts | all |
| 5★ beats 1★ | 75–92% | 5v1 |
| Upsets happen | 1★ wins 8–25% (and > 0) | 5v1 |
| Home advantage | home wins 50–60% | 3v3 |
| Goals per 90 minutes | 2.0–3.5 | every pairing |
| Draws after 90 | 20–30% | 4v3, 3v3 (mismatches draw less by nature) |
| No draw after penalties | exactly 0 | all 30,000 matches |

**Band width.** With n = 10,000 the standard error of a rate is at most 0.005. At
z = 3.89 (one-sided 5·10⁻⁵ per bound, 1 in 10,000 for the pair), a rate whose true value is
at least ≈ 2 points inside its band falls outside it in fewer than 1 in 10,000 runs. For goals
per match the margin is 3.89·SD/√n ≈ 0.06 goals. The test prints each value with its margin.
Because the run is seeded it is also deterministic; the bound says the bands are wide
enough that a seed change won't flip the result unless the engine itself moved.

**Report.** The calibration test writes `build/calibration/calibration.csv` and fails if
`docs/calibration.csv` differs or `docs/calibration.svg` wasn't rendered from it (the SVG
carries the CSV's SHA-256). `./gradlew calibrationTest -PupdateCalibration` rewrites both.
The chart is rendered by a small Java class in the test sources rather than a script, so
the build needs nothing beyond the JDK.

### 3. Tuning: the engine moved, not the bands

Bands were accepted before measuring (spec, Open question 3: "tune the engine, not the
bands"). First measurement of the unchanged engine (after the card fix):

| Metric | Band | Before | After |
|---|---|---|---|
| 5v1 favourite wins | 75–92% | 77.8% | 85.3% |
| 4v3 favourite wins | (ordering) | 61.5% | 63.5% |
| 3v3 home wins | 50–60% | 51.0% (1 pt inside) | 54.1% |
| Goals per 90: 5v1 / 4v3 / 3v3 | 2.0–3.5 | 2.22 / **1.66 / 1.54** | 2.87 / 2.63 / 2.58 |
| Draws after 90: 4v3 / 3v3 | 20–30% | **33.1% / 36.0%** | 24.8% / 25.6% |

Cause: the goal chance compares the whole XI's average shooting with the whole XI's average
defending. A 4-3-3 has five low-shooting players at the back, so for even sides the
difference is about −16 points and the goal chance sat on its 0.05 floor. Too few goals
also meant too many draws.

Changes (named constants in `MatchEngine`):
- `BASE_GOAL_CHANCE` 0.12 → **0.16** (swept 0.15, 0.16, 0.17; 0.16 puts even sides at
  ≈ 2.6 goals per 90, close to top-flight football);
- `HOME_ADVANTAGE` 3 → **7** strength points (swept 3, 5, 7). Strength only shifts the share
  of attacking events, so it takes a large number to move the win rate: +3 gave 52%,
  +7 gives 54%, which is clear of the band edge by more than the noise margin.

### 4. Bugs found on the way

- **Cards.** A "3% straight red" was announced as "second yellow", and yellows weren't
  tracked. Now: per-player yellows per match; a second yellow is a yellow then a red; a
  separate 0.5% straight red per foul; a sent-off player leaves the pitch (no later events,
  no shootout kick).
- **Sudden death.** Shootout rounds after the fifth were logged as one summary event per
  round, so the frontend's live score (which counts `✅` penalty events) and the
  score-equals-events invariant were both wrong for any shootout that went to sudden death.
  Every kick is now its own event.

## Consequences

- `./gradlew test` is exact and repeatable. Statistical claims live in one place, with
  their bounds written down.
- Any change to the engine shows up three ways: the golden match, the calibration bands,
  and the stale report. Updating them is a deliberate step.
- Yellow cards are rare (about 0.25 per match; real football is about 4). The bands don't
  cover cards; a later change could add a band and tune the foul and booking rates.
