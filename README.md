# ⚽ EU Cup: a football manager, deployed and verified

**Infrastructure as code, and deployments that are verified.** A full-stack football manager
(Spring Boot, React, PostgreSQL) packaged as one Helm chart, deployed to a local Kubernetes
cluster by script, and checked end to end: a smoke test through the real proxy, and a rolling
update with a live match stream open that must not lose or replay a single event.

![Java](https://img.shields.io/badge/Java-21-orange) ![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3-green) ![React](https://img.shields.io/badge/React-18-blue) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue) ![Helm](https://img.shields.io/badge/Helm-4-0f1689) ![Kubernetes](https://img.shields.io/badge/Kubernetes-1.37_(kind)-326ce5) ![License](https://img.shields.io/badge/license-MIT-lightgrey)

You manage one of 32 clubs through a knockout cup: pick a starting XI, buy players between
rounds, and watch each match play out live, minute by minute, over Server-Sent Events.

## What it shows

| | Where |
|---|---|
| **Helm chart for the whole app**: backend, frontend, PostgreSQL StatefulSet; non-root, read-only root filesystems, no capabilities; generated DB password kept across upgrades; values typed by a JSON schema | [`deploy/helm/eucup/`](deploy/helm/eucup/), [`values.schema.json`](deploy/helm/eucup/values.schema.json) |
| **Chart checks**: `helm lint --strict`, `kubeconform -strict` against Kubernetes 1.37, and nine bad values that the schema must reject | [`scripts/chart-check.sh`](scripts/chart-check.sh) |
| **Deploy to kind and verify**: create the cluster, build and load images, `helm upgrade --install --wait`, `helm test`; a second run is an upgrade; a debug dump on any failure | [`scripts/kind-up.sh`](scripts/kind-up.sh), [`deploy/kind/cluster.yaml`](deploy/kind/cluster.yaml) |
| **End-to-end smoke test** through nginx, including the live stream (first event early, so not buffered; final score equals the stored one) | [`scripts/smoke.sh`](scripts/smoke.sh) |
| **Rolling update with a stream open**: the backend is replaced mid-match; the browser-style client reconnects with `Last-Event-ID` and gets every event exactly once | [`scripts/rollout-check.sh`](scripts/rollout-check.sh), [`MatchStreamService`](backend/src/main/java/com/eucup/stream/MatchStreamService.java) |
| **Testing a random system**: seeded engine, invariants over fixed seeds, and a 30,000-match Monte Carlo calibration with banded assertions and stated error bounds | [`MatchEngineTest`](backend/src/test/java/com/eucup/engine/MatchEngineTest.java), [`MatchEngineCalibrationTest`](backend/src/test/java/com/eucup/engine/MatchEngineCalibrationTest.java), [chart](#results-is-the-engine-football-like) |
| **Real-database tests**: Testcontainers PostgreSQL 16 with Flyway on and Hibernate validating; migration and backfill tests; the whole tournament flow over HTTP | [`backend/src/test/`](backend/src/test/java/com/eucup/) |
| **Ready for Kubernetes**: liveness and readiness (with the DB) probes, graceful shutdown that closes streams first, config from the environment only | [`application.yml`](backend/src/main/resources/application.yml) |
| **Decisions written down**, and the spec-driven workflow the app was built with | [`.specs/decisions/`](.specs/decisions/), [`.specs/`](.specs/) |

## How it's deployed

```mermaid
flowchart TB
    browser([Browser]) -->|localhost:3000| np

    subgraph kind["kind cluster (one node, Kubernetes 1.37)"]
        np["frontend Service<br/>NodePort 30080"] --> fe["frontend Deployment<br/>nginx: SPA + /api proxy"]
        fe -->|"/api/* (BACKEND_URL)"| besvc["backend Service<br/>ClusterIP :8080"]
        besvc --> be["backend Deployment<br/>Spring Boot · Flyway on start<br/>maxUnavailable 0, preStop sleep"]
        cm[("ConfigMap<br/>datasource URL, stream settings")] -.-> be
        sec[("Secret eucup-db<br/>generated, kept on upgrade")] -.-> be
        sec -.-> pg
        be -->|JDBC| pgsvc["postgresql Service<br/>headless"]
        pgsvc --> pg["postgresql StatefulSet<br/>postgres:16-alpine"]
        pg --- pvc[("PVC 1Gi<br/>standard StorageClass")]
        test["helm test pod"] -.->|readiness| besvc
        test -.->|/api/health| np
    end
```

A live match is played once and watched any number of times. That is what makes a rolling
update safe:

```mermaid
sequenceDiagram
    participant B as Browser (EventSource)
    participant N as nginx
    participant A as backend pod A
    participant A2 as backend pod B (new)
    participant DB as PostgreSQL

    B->>N: POST /api/matches/42/kickoff
    N->>A: proxy
    A->>DB: SELECT … FOR UPDATE, simulate once, store events + kicked_off_at
    A-->>B: 200 match (idempotent: a played match returns its result)
    B->>N: GET /api/matches/42/live
    N->>A: proxy (no buffering)
    A-->>B: id: 0 … id: 7, each at kicked_off_at + minute/90 × duration
    Note over N,DB: kubectl rollout restart: pod B is ready first (maxUnavailable 0).<br/>Pod A leaves the Service (preStop sleep), then closes its streams.
    A-->>B: stream ends
    B->>N: GET /live, Last-Event-ID: 7 (after the 2 s retry)
    N->>A2: proxy
    A2->>DB: read stored events (never simulates)
    A2-->>B: id: 8 … match-end, same score
```

## Run it

**Quickest (Docker Compose):**

```bash
docker compose up --build        # then open http://localhost:3000
```

**On Kubernetes (kind).** Needs Docker, kind, kubectl and Helm (versions in
[`deploy/TOOLS.md`](deploy/TOOLS.md)). The scripts are bash: on Windows, Git Bash or WSL.

```bash
scripts/kind-up.sh                              # cluster, images, helm upgrade --install, helm test
scripts/smoke.sh http://localhost:3000          # end to end through nginx, live stream included
scripts/rollout-check.sh http://localhost:3000  # roll the backend mid-match; the stream resumes
scripts/chart-check.sh                          # helm lint, kubeconform, values schema
scripts/kind-down.sh                            # delete the cluster
```

`kind-up.sh` passes extra arguments to Helm, for example a short match for a quick smoke run:
`scripts/kind-up.sh --set backend.config.matchDuration=15s`. Compose and kind both use port
3000, so run one at a time. A failing script prints and saves a debug dump (pods, events,
descriptions, logs) under `build/kind-debug/`.

What a green run looks like (from a run on 2026-12-02):

```text
$ scripts/kind-up.sh
...
NAME                              READY   STATUS    RESTARTS   AGE
eucup-backend-79cc477566-mckkz    1/1     Running   0          56s
eucup-frontend-6c4949cf94-9xcfx   1/1     Running   0          56s
eucup-postgresql-0                1/1     Running   0          56s
    ok: revision 1
==> helm test
Phase:          Succeeded

$ scripts/smoke.sh http://localhost:3000
==> Kick-off
    ok: live before kickoff: 409
    ok: kicked off: 1-0
==> Live stream
    ok: first match-event after 1s
    ok: 27 events over 60s; match-end 1-0 matches the stored result
    ok: stream matches the 27 stored events
smoke: all green (http://localhost:3000)

$ scripts/rollout-check.sh http://localhost:3000
    ok: rolled: eucup-backend-58f98db9b5-r9k2r -> eucup-backend-5d5bcdb8f6-x5sz4 (old pod terminating)
==> Stream resumes
    connection 1: HTTP 200, resumed after 'none', 8 events
    connection 2: HTTP 200, resumed after '7', 18 events
    ok: all 26 events exactly once, in order, across 2 connections
    ok: score 2-0 unchanged; events unchanged; the old pod is gone, so the new one finished the stream
rollout-check: all green
```

**Tests:**

```bash
cd backend && ./gradlew test             # unit + integration (PostgreSQL 16 via Testcontainers; needs Docker)
cd backend && ./gradlew unitTest         # unit only, no Docker
cd backend && ./gradlew check            # tests + JaCoCo line-coverage gate (72%)
cd backend && ./gradlew calibrationTest  # 30,000-match Monte Carlo calibration; checks docs/calibration.*
cd frontend && npm test                  # Vitest
```

Tests run in Gradle, not in the Docker image build: Testcontainers needs Docker, which a
`docker build` doesn't have. The image build only packages the jar.

## Results: is the engine football-like?

![Match engine calibration: home win rate rises from 13% to 93% across the strength gap; goals per match peak at 2](docs/calibration.svg)

The match engine is random on purpose, so "correct" is a statement about distributions. The
calibration test plays 10,000 seeded matches for each of three pairings, with freshly
generated squads every match, and asserts bands agreed before measuring:

| Assertion | Band | Result |
|---|---|---|
| 5★ beats 1★ | 75–92% | 85.3% |
| 1★ beats 5★ (upsets happen) | 8–25% | 14.8% |
| Equal teams: home side wins | 50–60% | 54.1% |
| Goals per 90 minutes (5v1, 4v3, 3v3) | 2.0–3.5 | 2.87, 2.63, 2.58 |
| Draws after 90 minutes (close pairings) | 20–30% | 24.8%, 25.6% |
| Draws after penalties | exactly 0 | 0 of 30,000 |

With 10,000 matches the standard error of a rate is at most 0.5 points, so a rate at least
2 points inside its band falls outside it in fewer than 1 run in 10,000. A failure means the
engine changed, not bad luck. The first measurement missed two bands (1.5–1.7 goals per 90,
33–36% draws); per the plan, the engine was tuned, not the bands. Before and after are in
[decision record 0002](.specs/decisions/0002-stochastic-testing.md). Data:
[`docs/calibration.csv`](docs/calibration.csv); the chart is regenerated by
`./gradlew calibrationTest -PupdateCalibration`, and the test fails if the committed chart
is stale.

Everyday tests are exact: the engine takes an injected `RandomGenerator`, every invariant
(always a winner, score = goal events + scored penalties, a second yellow is always a red,
a sent-off player takes no further part) runs over a fixed list of seeds, and a golden match
pins one seed's exact result. Any tournament can be replayed from its stored seed.

## Decisions

- [0001: Helm on a local kind cluster](.specs/decisions/0001-kind-and-helm.md): why kind and
  a single node, why no Terraform, why the chart has its own PostgreSQL template, how the
  generated password survives upgrades, why migrations run in the app and not a Job.
- [0002: Testing a stochastic match engine](.specs/decisions/0002-stochastic-testing.md):
  seeds instead of a shared generator, the bands and their error bounds, the tuning.

## What I'd do next

1. **Multi-node kind with replicas**: two or more backend replicas with pod anti-affinity and
   a PodDisruptionBudget, and a node drain added to the rollout check. Migrations would then
   move to a pre-upgrade Job.
2. **Ingress and TLS**: an ingress controller in front of the frontend with cert-manager,
   instead of the NodePort.
3. **GitOps**: Argo CD syncing the same chart from the repo, with the kind cluster as the
   first environment.
4. **A managed cluster through values only**: registry images, `externalDatabase` pointing at a
   managed PostgreSQL, a cloud StorageClass. No template changes.
5. **CI**: the same scripts on every push (planned: a shared JVM + Node workflow, a kind
   deploy job with the debug dump uploaded on failure).

## The game

### Features

- 🏆 **32-team knockout cup**: Round of 32 → R16 → QF → SF → Final
- ⚽ **Live matches**: 90 match minutes over 60 real seconds, streamed over SSE; a reload or
  reconnect picks up where it left off
- 📊 **800+ generated players** with position-appropriate stats
- 💰 **Transfer market** between rounds
- 📋 **Squad management**: formation and starting XI on a visual pitch
- 🎯 **Match events**: goals, saves, fouls, yellow and red cards, injuries, extra time, penalties
- 📈 **Tournament stats**: top scorers, assists, cards
- 👀 **Spectator mode** after elimination

### Match engine

- Outcomes driven by player stats (shooting against defending); stronger teams win more often,
  upsets happen
- Home advantage: +7 team strength (tuned against the calibration bands)
- Cards: yellows tracked per player; a second yellow is a red; a small straight-red chance;
  a sent-off player leaves the pitch
- Extra time, then penalties, with sudden death; every kick is its own event

### Stack

| Layer | Technology |
|-------|-----------|
| Backend | Spring Boot 3.3, Java 21, Gradle, Spring Data JPA, Actuator |
| Database | PostgreSQL 16, Flyway migrations |
| Frontend | React 18, TypeScript, Vite, Tailwind CSS; nginx (unprivileged) in the image |
| Live match | Server-Sent Events with `Last-Event-ID` resume |
| Deployment | Helm 4 chart, kind (Kubernetes 1.37); Docker Compose for quick local runs |
| Testing | JUnit 5, Testcontainers, JaCoCo, Vitest; kubeconform, `helm test`, bash smoke and rollout checks |

### API

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/tournaments` | Start a tournament (optional `seed` replays one) |
| GET | `/api/tournaments/{id}` | Tournament state |
| GET | `/api/tournaments/{id}/bracket` | Bracket with results |
| GET | `/api/tournaments/{id}/stats` | Top scorers, assists, cards |
| POST | `/api/tournaments/{id}/advance` | Advance to the next round |
| GET | `/api/clubs?tournamentId=` | All 32 clubs |
| GET | `/api/clubs/{id}/squad` | A club's players |
| PUT | `/api/clubs/{id}/starting-xi` | Set the starting XI |
| PUT | `/api/clubs/{id}/formation` | Change formation |
| POST | `/api/matches/{id}/kickoff` | Play the match once (idempotent) |
| GET | `/api/matches/{id}/live` | **SSE**: watch a kicked-off match, timed from kick-off; resumes from `Last-Event-ID` |
| GET | `/api/matches/{id}/events` | A played match's events |
| POST | `/api/matches/{id}/simulate` | Simulate instantly (AI matches; idempotent) |
| POST | `/api/matches/simulate-remaining` | Simulate the round's AI matches |
| GET | `/api/transfers/market` | Players for sale |
| POST | `/api/transfers` | Buy a player |
| GET | `/api/players?position=&minRating=` | Search players |
| GET | `/actuator/health/liveness`, `/readiness` | Probes (readiness includes the database) |

### Local development

```bash
docker compose up db -d                          # database only
cd backend && ./gradlew bootRun                  # backend on :8080 (dev profile)
cd frontend && npm install && npm run dev        # frontend on :3000, proxies /api
```

## Project structure

```
├── backend/                  Spring Boot API (engine, services, SSE streaming, Flyway migrations)
├── frontend/                 React SPA; nginx config template in frontend/nginx/
├── deploy/
│   ├── helm/eucup/           Helm chart, values schema, kind values
│   ├── kind/cluster.yaml     Local cluster: one node, pinned image, port 3000
│   └── TOOLS.md              Pinned tool versions
├── scripts/                  kind-up, smoke, rollout-check, chart-check, kind-down
├── docs/                     Calibration CSV and chart (generated by the calibration test)
├── .specs/                   Spec-driven workflow: discovery, architecture, implementation,
│   ├── decisions/            testing; decision records;
│   └── features/             and the showcase-upgrade spec and epics
└── docker-compose.yml
```

## How it was built

A personal project. It grew out of an earlier socket-based transfer system and was rebuilt as a
web app with a spec-driven workflow: discovery, architecture, implementation and test plans
in [`.specs/`](.specs/), with reusable prompts for each phase. The Kubernetes and testing work
followed [a second spec](.specs/features/showcase-upgrade/spec.md), broken into
[epics](.specs/features/showcase-upgrade/epics.md) with acceptance checks and notes on what
each run found.

## License

[MIT](LICENSE)
