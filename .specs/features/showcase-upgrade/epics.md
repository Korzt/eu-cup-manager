# Showcase upgrade: epics

Source: [spec.md](spec.md). Status 2026-12-02: **E0–E6 done; E8 drafted; E7.1–E7.2 done locally, release needs pushes** (see E7).
Branch `showcase-upgrade`, 9 commits on `master`, nothing pushed. Open questions 1–5 answered (personal project; Helm/K8s not
new; recommendations accepted for 3–5).

Work on a branch (`showcase-upgrade`). Nothing is pushed, tagged or made public without
review.

## Review notes on the spec

0. **The quick start is probably broken on a clean clone** (missing `gradle-wrapper.jar`,
   ignored by `*.jar`). E1.0 fixes it before anything else; confirm with a fresh clone.
1. **Test integrity first.** Today a failing backend test can't fail anything
   (`|| true` in the Dockerfile). Every later "shown failing" claim depends on E1.
2. **The live-stream fix is a Kubernetes blocker, not a refactor.** While `GET /live`
   simulates, any reconnect (rolling update, pod restart, `EventSource` retry) replays a
   different match. E4.3 before E6.5.
3. **Seeding before calibration.** The calibration test is only deterministic once the
   engine takes an injected `RandomGenerator` (E2.1).
4. **Testcontainers moves tests out of `docker build`.** No Docker inside the build, so the
   image build skips tests and Gradle/CI owns them. This is a deliberate change of where
   the gate lives; say so in the README.
5. **CI is later by decision**, so every check is a script first. E7 then only wires
   scripts to runners; nothing is designed twice.

## Test strategy

| Layer | Tool | What it covers | Epic |
|---|---|---|---|
| Unit | JUnit 5, seeded `RandomGenerator` | Engine invariants over fixed seeds, golden match, card rules, generators | E2 |
| Statistical | JUnit `@Tag("calibration")` | 10k-match bands per pairing | E2 |
| Integration | Testcontainers Postgres | Repositories, Flyway migrations, tournament flow | E3 |
| Web | `@SpringBootTest` / MockMvc | Kickoff idempotent, `/live` never re-simulates, probes | E4 |
| Frontend | Vitest | Existing 26, plus kickoff/stream change | E4 |
| Chart | `helm lint`, kubeconform, schema, `helm test` | Templates valid; bad values rejected; in-cluster health | E5 |
| Deploy | `kind-up.sh` + `smoke.sh` | Running app end to end through nginx, SSE included | E6 |
| Resilience | `rollout-check.sh` | Stream survives a backend rollout; score unchanged | E6 |

---

## E0. Checks (spec §1)

**Stories**
- E0.1 Answer Open question 1 (origin).
- E0.2 gitleaks over full history (Docker image); record the result.
- E0.3 Pick tool versions (kind, node image, kubectl, Helm, kubeconform); `deploy/TOOLS.md`.
- E0.4 `kind create cluster` / `kubectl get nodes` / `kind delete cluster` on this machine.
- E0.5 Decide Open questions 2–5 or accept the recommendations.

**Acceptance**
- [x] Open questions answered in the spec
- [x] gitleaks clean (2026-12-02, `zricethezav/gitleaks:latest`, 7 commits, no leaks)
- [x] kind cluster starts and stops locally (2026-12-02; versions in `deploy/TOOLS.md`)

**Notes (2026-12-02)**
- kind 0.33.0 defaults to Kubernetes v1.37.0, so kubectl is pinned to 1.37.0. Docker
  Desktop's kubectl (1.36.1) comes first on the Windows PATH; the E6 scripts take
  `KUBECTL` and check the version.

---

## E1. Hygiene and test integrity (spec §2)

**Stories**
- E1.0 Gradle wrapper (spec §2.0): un-ignore and regenerate `gradle-wrapper.jar`; confirm
  `docker compose up --build` from a fresh clone failed before and works after.
- E1.1 Backend Dockerfile: remove both `|| true`; `bootJar -x test`; non-root user;
  `HEALTHCHECK`.
- E1.2 Frontend Dockerfile: `nginx-unprivileged`; `HEALTHCHECK`.
- E1.3 `devtools` → `developmentOnly`; `LICENSE` (MIT); delete `commit.sh`; `.gitignore`.
- E1.4 README: correct the testing section (tests run in Gradle, not the image build).

**Acceptance**
- [x] Breaking an engine assertion makes `./gradlew test` fail (checked by hand, reverted)
- [x] `docker compose up --build` still works; both containers non-root and healthy
- [x] `devtools` absent from the boot jar

**Notes (2026-12-02)**
- Fresh clone confirmed broken before the fix, for **two** reasons: the missing wrapper jar,
  and `gradlew` checked out with CRLF on Windows (`core.autocrlf=true`, no
  `.gitattributes`), so `./gradlew: not found`. Fixed with the regenerated wrapper (Gradle
  8.9, via the `gradle:8.9-jdk21` image) and a `.gitattributes` pinning `gradlew`/`*.sh`
  to LF.
- Health checks use `127.0.0.1`, not `localhost`: busybox `wget` tries `::1` first and
  nginx listens on IPv4 only.
- Frontend listens on 8080 in the container; Compose maps `3000:8080`.
- Backend health check still uses `/api/health`; switches to Actuator in E4.1.

---

## E2. Stochastic testing (spec §3)

**Stories**
- E2.1 `RandomGenerator` injected into `MatchEngine`, `PlayerGenerator`, `TeamGenerator`;
  Spring bean from `eucup.random.seed`.
- E2.2 Flyway `V3`: `tournament.seed`; tournament creation stores it; replay from seed.
- E2.3 Rewrite `MatchEngineTest`: invariants over a fixed seed list; one golden match.
- E2.4 Card rules: per-player yellows, second yellow → red, straight red; tests.
- E2.5 `MatchEngineCalibrationTest` (`@Tag("calibration")`, `calibrationTest` task) with
  banded assertions and the bound written next to each band.
- E2.6 Calibration CSV → `docs/calibration.svg` script; staleness test.
- E2.7 If the engine misses the bands: tune it (Open question 3), record before/after.

**Acceptance**
- [x] Same seed → identical events and score
- [x] No unit test can fail by chance (all seeded)
- [x] `./gradlew calibrationTest` green; bands and bounds documented
- [x] Chart in `docs/` matches the CSV

**Notes (2026-12-02)** Details and before/after numbers in
[0002-stochastic-testing.md](../../decisions/0002-stochastic-testing.md).
- Seeds, not a shared generator: `SeedSource` (from `eucup.random.seed`) hands out
  tournament seeds; generators are built per tournament, the engine per match
  (`derive(tournamentSeed, matchId)`). A shared generator can't replay under concurrency.
  `POST /api/tournaments` takes an optional `seed`; checked live: same seed → identical
  squads and bracket.
- Engine tuned (E2.7): `BASE_GOAL_CHANCE` 0.12 → 0.16, `HOME_ADVANTAGE` 3 → 7. Before, goals
  per 90 were 1.5–1.7 and draws after 90 33–36% for close pairings.
- Also fixed: sudden-death kicks were one summary event per round, so the frontend's live
  score was wrong after sudden death.
- Chart rendered by a Java class in the test sources (no Python/Node dependency);
  `./gradlew calibrationTest -PupdateCalibration` regenerates CSV + SVG. Stale CSV checked
  to fail.
- V3 checked on an empty DB (Compose) and on a DB with existing tournaments (backfill).
  E3's migration test should cover both.

---

## E3. Real-database tests (spec §4)

**Stories**
- E3.1 Testcontainers Postgres 16 base class; Flyway on; `ddl-auto: validate`; remove H2.
- E3.2 Port `RepositoryTest`; add a migration test (all migrations apply to an empty DB).
- E3.3 Integration test: create tournament → advance with instant sims → bracket.
- E3.4 Gradle: `unitTest` (no Docker) and `test` (all); JaCoCo report; gate at the measured
  level, rounded down.

**Acceptance**
- [x] `./gradlew test` green with Docker running; `./gradlew unitTest` green without
- [x] A broken migration fails the migration test (checked by hand, reverted)
- [x] Coverage recorded; gate set

**Notes (2026-12-02)**
- Testcontainers pinned to 1.21.4: Boot 3.3's 1.19.8 speaks Docker API 1.32 and Docker
  Engine 29 rejects anything below 1.40 ("client version 1.32 is too old").
- One shared `postgres:16-alpine` container (`PostgresIntegrationTest`, `@Tag("integration")`).
  Tests: `RepositoryTest` (ported), `MigrationTest` (all migrations on an empty schema; V3
  backfill on existing rows), `TournamentFlowTest` (create → simulate R32 → advance → R16
  bracket, over HTTP with MockMvc).
- Shared container means committed data persists across test classes: repository search
  assertions are scoped to the test's own clubs.
- "Without Docker": `unitTest` never initialises Testcontainers (no Testcontainers/Docker
  in its results). Not checked by stopping Docker Desktop. Note `DOCKER_HOST` doesn't
  simulate "no Docker" on this machine: Testcontainers cached the named-pipe strategy in
  `~/.testcontainers.properties`.
- Coverage (JaCoCo, line): **66.2%** total; engine/seed/random 99–100%, service 46.8%,
  controller 19.6% (transfer, player and stats endpoints untested). Gate: LINE ≥ 0.66
  (`./gradlew check`), shown failing at 0.67. **Below the 70% F6 target**: E4's web tests
  add some; closing the rest needs transfer/stats tests.

---

## E4. Ready for Kubernetes (spec §5)

**Stories**
- E4.1 Actuator; `liveness` / `readiness` groups (readiness checks the DB); expose only health.
- E4.2 Graceful shutdown; SSE streams closed cleanly.
- E4.3 `POST /api/matches/{id}/kickoff` (idempotent); `GET /live` streams stored events timed
  from the match start; frontend calls kickoff then opens the stream. Tests: kickoff twice
  → same result; two `GET /live` → score unchanged; reconnect mid-match resumes.
- E4.4 Bounded stream executor (configurable).
- E4.5 Config by environment; no dev password default outside the `dev` profile (Compose
  sets the profile).
- E4.6 nginx template with `BACKEND_URL`; Compose updated.

**Acceptance**
- [x] No GET endpoint writes to the database
- [x] Readiness goes down when Postgres is stopped (Compose, by hand)
- [x] `docker compose up` works end to end after the changes; frontend tests pass

**Notes (2026-12-02)**
- Live match: `POST /kickoff` locks the row (`SELECT … FOR UPDATE`), simulates once, stores
  `kicked_off_at` (V4). `GET /live` (`MatchStreamService`) streams stored events timed from
  kick-off; SSE ids + `Last-Event-ID` resume without duplicates; 409 before kickoff. One
  small scheduler pool, one chained task per stream (no thread per stream); cap
  `eucup.stream.max-concurrent` → 503. `simulateInstant` made idempotent too.
- `LiveMatchTest` (real port, 2 s matches): kickoff idempotent, watching twice identical and
  writes nothing, reconnect resumes every event exactly once, timing, 503 cap, probes,
  only health exposed. Found and fixed: `kickedOffAt` returned with nanoseconds but stored
  as microseconds.
- Frontend: `watchMatch` (`src/lib/matchStream.ts`) kicks off then watches; no longer closes
  on error, so EventSource reconnects with `Last-Event-ID`; status `reconnecting`. 6 Vitest
  tests with a fake EventSource. Events now ordered by id (minute order put full-time
  before a shootout).
- Graceful shutdown (Compose, stream open): stream service closes streams first
  (`SmartLifecycle`, phase above the web server's), then "Graceful shutdown complete";
  stop took < 1 s; client stream ended cleanly.
- Readiness (Compose): db stopped → readiness 503 DOWN, liveness 200; db back → UP.
- Config: no datasource defaults outside the `dev` profile (Compose and `bootRun` set it).
  Without config the image fails at startup: "Failed to configure a DataSource: 'url'
  attribute is not specified".
- nginx: `nginx/default.conf.template`, `BACKEND_URL` (image default
  `http://backend:8080`), `proxy_read_timeout 300s` for SSE. Backend Docker health check on
  `/actuator/health/liveness`; Compose frontend waits for a healthy backend.
- Coverage 66.2% → **73.8%** line; gate raised to 0.73 (F6 70% met). Lowered to 0.72 in E7.2:
  the first CI run measured 73.0% (643/881 lines vs 650 locally; a few stream/shutdown lines
  depend on timing), so the gate failed at 72.98%.

---

## E5. Helm chart (spec §6)

**Stories**
- E5.1 Chart skeleton `deploy/helm/eucup/` (Chart.yaml, helpers, labels, NOTES.txt).
- E5.2 Backend and frontend Deployments + Services; probes; resources; securityContext.
- E5.3 Postgres StatefulSet + headless Service + PVC; generated Secret kept across upgrades;
  `externalDatabase` option.
- E5.4 ConfigMap; `values.yaml`, `values-kind.yaml`, `values.schema.json`.
- E5.5 `helm test` hook pod.
- E5.6 `scripts/chart-check.sh`: `helm lint` + `helm template | kubeconform -strict`.

**Acceptance**
- [x] `scripts/chart-check.sh` green
- [x] A wrong-type value (e.g. `replicaCount: "two"`) fails at install via the schema
- [x] `helm upgrade` keeps the DB password and data

**Notes (2026-12-02)** Decisions in [0001-kind-and-helm.md](../../decisions/0001-kind-and-helm.md).
- Chart `deploy/helm/eucup/`: backend (Deployment, Service, ConfigMap), frontend (Deployment,
  Service), Postgres (StatefulSet, headless Service, PVC), DB Secret (generated, kept via
  `lookup`), NOTES.txt, `helm test` pod. `externalDatabase` option.
- `chart-check.sh`: lint (defaults, kind), kubeconform 1.37.0 strict on three value sets
  (9/9/6 resources valid), 9 bad values rejected by the schema (and for the schema reason).
- Installed by hand on a throwaway kind cluster (E6 scripts automate it):
  - **Bug found:** backend stuck in `wait-for-db`. `pg_isready` without `-U` looks up the
    local user; UID 10001 has no passwd entry → "no attempt", forever. Fixed with `-U`.
  - `helm test` passed (backend readiness via Service; `/api/health` via nginx).
  - In each running container: non-root UID (10001/101/70), root filesystem read-only,
    `CapEff` 0.
  - Upgrade changing backend config and Postgres limits: password hash unchanged, Postgres
    pod recreated, data still there, backend rolled to the new config.
  - `helm install --set-string backend.replicaCount=two` → "at '/backend/replicaCount': got
    string, want integer"; nothing created.
- The old backend pod shows `Error` while terminating: the JVM exits 143 on SIGTERM, which
  Kubernetes labels Error. Normal; not a crash.

---

## E6. Deploy to kind and verify (spec §7)

**Stories**
- E6.1 `deploy/kind/cluster.yaml` (single node, pinned image, port mapping to 3000).
- E6.2 `scripts/kind-up.sh` (create, build, load, `helm upgrade --install --wait`, `helm test`).
- E6.3 `scripts/smoke.sh` through the frontend, including SSE; shortened match duration for
  the smoke values.
- E6.4 `scripts/kind-down.sh`; debug dump on failure (events, describe, logs).
- E6.5 `scripts/rollout-check.sh`: stream open, `rollout restart`, stream resumes, score
  unchanged.

**Acceptance**
- [x] From a clean clone: `kind-up.sh && smoke.sh http://localhost:3000` green
- [x] Smoke fails clearly when a step breaks (e.g. stop the backend), with the debug dump
- [x] Rolling-update check green
- [x] Second `kind-up.sh` run is an upgrade, not an error

**Notes (2026-12-02)**
- Clean clone (scratch clone + uncommitted E6 files, committed there only):
  `kind-up.sh --set backend.config.matchDuration=15s && smoke.sh` green in 218 s, image
  builds included. In the working repo, smoke at the default 60 s match: first event after
  1 s, 27 events over 60 s, match-end score = stored, stream = stored events.
- Second `kind-up.sh`: revision 2 in 14 s, `helm test` green.
- Backend scaled to 0: smoke fails at health with "HTTP 502 (want 200)" and the nginx page;
  dump (helm status, pods, events; descriptions and logs in `build/kind-debug/`).
- `rollout-check.sh`: stream dropped after event 7 when the old pod shut down, reconnected
  with `Last-Event-ID: 7`, events 8–25 from the new pod; 26 events exactly once, score
  unchanged. Refuses a match shorter than 45 s (it would end before the rollout).
- Added to the chart: backend `preStop` sleep (5 s, native `sleep` action). Without it, a
  browser reconnecting while the old pod is still in the Service's endpoints can get a 503,
  which EventSource treats as final.
- Windows (Git Bash) fixes in the scripts: `MSYS_NO_PATHCONV=1` (so `/actuator/...` args
  aren't rewritten) means Windows binaries need `D:/...` paths, so `pwd -W` for the repo
  root and temp directories. Also fixed a smoke-script bug: an HTTP helper run in `$(...)`
  lost the status it set.
- No ingress in v1: the frontend NodePort 30080 is mapped to `127.0.0.1:3000`
  (`deploy/kind/cluster.yaml`). Readiness is checked by `helm test` (through the backend
  Service); `smoke.sh` checks `/api/health` through nginx, since only `/api/` is proxied.

---

## E7. CI (spec §8) — later (user decision 2026-12-02)

**Stories**
- E7.1 In `github-actions`: scope, build and release `jvm-node.yml` (own sample app first).
- E7.2 Here: `ci.yml` calling `jvm-node.yml@v1`; `chart-check` and `deploy-kind` jobs using
  the E5/E6 scripts; debug dump uploaded on failure; calibration test included.
- E7.3 Gates shown failing once each (test, coverage, chart value, smoke); runs linked.
- E7.4 Consumer row in the `github-actions` README.

**Acceptance**
- [ ] CI green on `main`; images on GHCR; kind deploy green on the runner
- [ ] Each gate shown failing once

**Status (2026-12-02, later)**

E7.1 and E7.2 done locally; E7.3–E7.4 need pushes (review first).

- **E7.1** in `korzt/github-actions` (clone in `tmp/github-actions`, ignored here), branch
  `jvm-node`, commit `4b6cec1`, not pushed: `jvm-node.yml` (Gradle with Docker for
  Testcontainers, JaCoCo line-coverage gate with outputs, npm ci + tests, both images to
  GHCR with `python.yml`'s push rule), `examples/jvm-node-app` with `check.sh`, self-test
  jobs (sample passes and publishes; same sample at threshold 100 must fail the gate),
  `check-readme.sh` for every reusable workflow, README section, release-smoke job, spec
  and epics. Checked locally: actionlint + shellcheck clean; `check.sh` green (80.0% line
  coverage, Testcontainers test, Vitest, both images); the workflow's coverage step passes
  at 70 and fails at 100; `check-readme.sh` caught 9 undocumented inputs before the README.
- **E7.2** here: `.github/workflows/ci.yml`: `build-test` (`jvm-node.yml@v1`, threshold
  72, images on), `calibration`, `chart-check`, `deploy-kind` (kind-up, smoke at the 60 s
  default, rollout-check; debug dump uploaded on failure). `scripts/install-tools.sh`
  installs the pinned tools with checksum checks (tested in `ubuntu:24.04`). actionlint
  clean; inputs validated against a local copy of `jvm-node.yml` (a misspelt input is
  caught). Fixed on the way: `backend/gradlew` was committed without the executable bit.
- **Order to release (all need pushes):**
  1. Push `jvm-node` in github-actions, PR; self-test green on the PR.
  2. Merge; tag `v1.1.0`, move `v1`; run `release-smoke` (both workflows) against `@v1`.
  3. Push `showcase-upgrade` here; CI must go green (`jvm-node.yml@v1` resolves only after
     step 2).
  4. E7.3: show each gate failing once (a broken test, coverage below 72, a bad Helm value,
     a failing smoke step), link the runs.
  5. E7.4: consumers row in the github-actions README; CI badge in this README.

Other open items, outside E7:
- E8: live-match GIF and screenshots; README review against `showcase-standard.md` (outside
  this repo); apply the proposed GitHub description and topics after review.
- On Windows, Docker Desktop's kubectl 1.36 comes before the pinned 1.37 on PATH
  (`deploy/TOOLS.md`).

---

## E8. README and records (spec §9)

Draft from E2 onward; finalise after E6.

**Stories**
- E8.1 Pitch, badges, GIF of a live match, smoke-run screenshot.
- E8.2 "What it shows" with links.
- E8.3 Mermaid: deployment diagram; live-match request flow.
- E8.4 How to run (Compose, kind, calibration); calibration chart + paragraph.
- E8.5 Decision records `0001-kind-and-helm.md`, `0002-stochastic-testing.md`.
- E8.6 What I'd do next; credits; description and topics (**apply after review**).

**Acceptance**
- [ ] README meets P1–P4, P7, F1–F5, F10 (not checked: `showcase-standard.md` is outside
      this repo and wasn't readable from here; written to spec §9)
- [x] Decision records merged (0001, 0002)

**Notes (2026-12-02)**
- README rewritten around the pitch: "What it shows" table with links; Mermaid deployment
  diagram and live-match sequence (both rendered with Mermaid 11 to check syntax and layout);
  how to run (Compose, kind scripts, tests); real output from this session's kind-up, smoke
  and rollout-check runs; calibration chart with bands, results and the error bound; decision
  links; five "what I'd do next"; game, stack, API (checked against the controllers), project
  structure; how it was built (personal project, grew out of the socket-based version).
- **Not done (E8.1):** GIF of a live match and a screenshot of the smoke run / `kubectl get
  pods`. The README shows the real terminal output as text instead; a GIF needs the UI driven
  in a browser.
- **Proposed GitHub metadata (apply after review, E8.6):**
  - Description: "Football manager (Spring Boot, React, PostgreSQL) deployed with Helm to
    kind and verified: smoke test through nginx, rolling update with a live SSE stream,
    Monte Carlo-calibrated match engine."
  - Topics: `helm`, `kubernetes`, `kind`, `spring-boot`, `react`, `postgresql`,
    `testcontainers`, `server-sent-events`, `monte-carlo`, `infrastructure-as-code`

---

## Order and dependencies

```
E0 ──► E1 ──┬──► E2 ──┐
            ├──► E3 ──┼──► E4 ──► E5 ──► E6 ──► E8 (finalise) ──► E7 (later)
            └─────────┘
E8 (draft) can start after E2.
```
