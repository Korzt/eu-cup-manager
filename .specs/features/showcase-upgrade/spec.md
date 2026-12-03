# Showcase upgrade: spec

Status: Draft, 2026-12-02. Direction decided (Review decisions in
`job-search/resources/portfolio-eval/evals/eu-cup-manager.md`). Progress: [epics.md](epics.md).

## Context

This repo is the **DevOps showcase** of the portfolio. Source plan:
`job-search/resources/portfolio-eval/showcase-plan.md`. Definition of done: the **flagship
tier** of `showcase-standard.md` (P1–P11, F1–F10).

Role and pitch: **"Infrastructure as code, and deployments that are verified."** It carries
two core capabilities from `yardstick.md` that no other repo has, plus a depth theme:

| Capability | Yardstick evidence | Where it comes from |
|---|---|---|
| Infrastructure as code | Helm in the repo, validated (`helm lint`, schema check) and applied by the deploy | **New:** Helm chart (§5) |
| Automated deployment | Deploy to a throwaway local kind cluster and smoke-test it; same commands on a laptop | **New:** kind scripts + smoke test (§6) |
| Testing a stochastic system (depth) | Seeded engine, deterministic tests, Monte Carlo calibration | **New:** §3 |
| Full-stack system design | Domain model, SSE, Flyway, `.specs/` | Exists |

Decided 2026-12-02:
- **kind everywhere**, CI and local, **single node**. Multi-node is a follow-up.
- **No Terraform.**
- **CI later** (user, 2026-12-02): this spec makes everything run locally through scripts
  that CI will call unchanged. Adopting `github-actions` (a JVM + Node workflow) is E7,
  done after the rest.

## Current state (checked 2026-12-02, working tree only; history not checked)

| Area | State | Gap |
|---|---|---|
| Backend | Spring Boot 3.3.2, Java 21, Gradle Kotlin DSL, JPA, Flyway, Lombok | `spring-boot-devtools` is `implementation` (ships in the jar) |
| Frontend | React 18, TS, Vite, Tailwind; nginx serves it and proxies `/api/` to `http://backend:8080` | Upstream host hard-coded; runs as root |
| Live match | `GET /api/matches/{id}/live` **simulates and saves the match**, then streams over SSE from an unbounded `newCachedThreadPool` | A reconnect (browser `EventSource` retry, pod restart) re-simulates the match. GET with side effects |
| Match engine | `new Random()` (`MatchEngine.java:14`); also unseeded in `PlayerGenerator`, `TeamGenerator` | Not reproducible; statistical tests flaky by design |
| Engine bug | `MatchEngine.java:127`: 3% "straight red" announced as "second yellow"; cards not tracked per player | Wrong event text, no second-yellow rule |
| Tests (backend) | `MatchEngineTest` (statistical, unseeded), generator tests, `RepositoryTest` on H2 with Flyway off | Real migrations never tested; Testcontainers declared, unused |
| Tests (frontend) | 26 Vitest tests | Fine |
| Docker | Backend: `RUN ./gradlew test --no-daemon \|\| true` (`backend/Dockerfile:7`) | **Tests can't fail the build.** Both images run as root; no health checks |
| Gradle wrapper | `.gitignore` has `*.jar`, so `backend/gradle/wrapper/gradle-wrapper.jar` was never committed (only `gradle-wrapper.properties` is in the tree) | `./gradlew` can't run on a clean clone; `docker compose up --build` likely fails there (the `\|\| true` lines hide the first two failures, `bootJar` then fails). Not yet confirmed by a run |
| Health | `/api/health` returns a constant | Not usable for readiness (doesn't check the DB) |
| Compose | 3 services, Postgres health check, dev password `eucup_dev` inline | Fine for dev |
| Kubernetes / Helm | None | §5, §6 |
| CI | None | E7 (later) |
| Licence | README says MIT; no `LICENSE` file | P-tier |
| Misc | `commit.sh` at the root (one-off commit script) | Remove |
| README | Good feature/API/structure docs | No pitch, "What it shows", diagrams, deploy section, results |

## Changes

### 1. Checks before any work (E0)

1. **Origin:** personal project or rewritten coursework ("complete rewrite from socket-based
   transfer system")? Sets the README credits (Open question 1).
2. `gitleaks` over full history (Docker image, as in langgraph); must be clean before any push.
3. **Tool versions:** pick and record kind, kubectl, Helm and kubeconform versions
   (`deploy/TOOLS.md`); the kind node image matches the kubectl minor version.
4. Confirm kind runs on this machine (Docker Desktop, WSL2 backend): `kind create cluster`,
   `kubectl get nodes`, `kind delete cluster`.

### 2. Hygiene and test integrity (E1)

0. **Gradle wrapper:** add `!backend/gradle/wrapper/gradle-wrapper.jar` to `.gitignore`;
   regenerate the jar (`gradle wrapper --gradle-version <version in the properties file>`)
   and commit it. Check `docker compose up --build` from a fresh clone before and after.
1. `backend/Dockerfile`: remove the `test || true` line and the `|| true` on the
   `dependencies` line; the image builds with `bootJar -x test`. **Tests run in Gradle (and later CI), not in the image build**, since
   Testcontainers (§4) needs Docker, which isn't available inside `docker build`. README's
   "Backend tests run during Docker build" is replaced.
2. `devtools` → `developmentOnly`.
3. `LICENSE` (MIT, matching the README); remove `commit.sh`.
4. `.gitignore` check (Gradle, Node, IDE, `.env`); remove the stale "Legacy" comment block.
5. Both images run **non-root**: backend `USER` with a fixed UID; frontend on
   `nginxinc/nginx-unprivileged` (listens on 8080 inside the container). Docker
   `HEALTHCHECK` on each.

### 3. Stochastic testing (E2)

The engine is random on purpose. The tests should say what "correct" means for a random
system, not hope for a lucky run.

1. **Inject randomness:** `MatchEngine`, `PlayerGenerator`, `TeamGenerator` take a
   `java.util.random.RandomGenerator` (constructor). Spring provides one bean; its seed comes
   from `eucup.random.seed` (unset = random). A tournament records the seed it was created
   with (new Flyway migration `V3`), so any tournament can be replayed.
2. **Deterministic unit tests:** with a fixed seed, `simulate` returns the same events and
   score every time (golden result for one seed); every existing invariant test (always a
   winner, goals = GOAL events + scored penalties, minutes in range, kick-off and full-time
   present) runs over a fixed list of seeds instead of hoping. No test depends on luck.
3. **Fix the card bug:** track yellows per player per match; a second yellow becomes red; a
   separate small straight-red chance. Test: a second yellow always produces a red, and a
   sent-off player has no later events.
4. **Monte Carlo calibration** (`MatchEngineCalibrationTest`, JUnit `@Tag("calibration")`,
   Gradle task `calibrationTest`): 10,000 seeded matches per pairing across team tiers
   (5★ vs 1★, 4★ vs 3★, equal teams home vs away). Assert, with bands wide enough that a
   correct engine fails less than 1 in 10,000 runs (binomial bounds, written next to each
   assertion):
   - win rate rises with the strength gap; equal teams near 50% plus home advantage;
   - upsets happen (5★ vs 1★ underdog wins > 0, within a band);
   - goals per match and draw-after-90 rate within realistic bands;
   - never a draw after penalties (exact, every match).
   Targets in Open question 3. Seeded, so the test is deterministic in CI; changing the
   seed list is a deliberate act.
5. **Calibration report:** the same task writes `build/calibration/calibration.csv`
   (strength gap vs win rate, goals distribution). A small script renders a chart (SVG) into
   `docs/calibration.svg` for the README; a test fails if the committed chart's source CSV
   is stale (same idea as langgraph's README table check).

### 4. Real-database tests (E3)

1. `RepositoryTest` and a new migration test run on **Testcontainers PostgreSQL 16**, Flyway
   **on**, `ddl-auto: validate`. H2 removed from tests.
2. One Spring Boot integration test (`@SpringBootTest` + Testcontainers): create a
   tournament, advance a round with instant simulation, read the bracket.
3. Unit tests (engine, generators, calibration) don't need Docker; only `@Tag("integration")`
   tests do. `./gradlew test` runs unit + integration; `./gradlew unitTest` skips Docker.
4. JaCoCo coverage report; coverage gate at the level measured, rounded down (F6: 70%
   target, or the recorded fallback).

### 5. Ready for Kubernetes (E4)

1. **Probes:** Spring Boot Actuator, health groups `liveness` and `readiness` (readiness
   includes the DB). Only `/actuator/health/**` exposed.
2. **Graceful shutdown:** `server.shutdown=graceful`, a termination grace period that covers
   it. Open SSE streams are ended cleanly on shutdown.
3. **Fix the live stream** (blocker for rolling updates): simulation moves to
   `POST /api/matches/{id}/kickoff` (idempotent: a played match returns its stored result).
   `GET .../live` only streams the stored events, timed from the match's start time, so a
   reconnect, on any pod, resumes the same match instead of re-simulating. Frontend
   updated; test that two `GET /live` calls never change the score.
4. Bounded executor for streams (config: max concurrent streams), replacing
   `newCachedThreadPool`.
5. **Config by environment only:** datasource, random seed, stream settings. No dev password
   default in `application.yml` for non-dev profiles.
6. **Frontend upstream:** nginx config from a template (`/etc/nginx/templates/*.template`,
   `envsubst`) with `BACKEND_URL`; Compose sets `http://backend:8080`, Helm sets the
   release's Service name.

### 6. Helm chart (E5)

`deploy/helm/eucup/`, one chart for the whole app.

1. **Templates:** backend Deployment + Service, frontend Deployment + Service, Postgres
   StatefulSet + headless Service + PVC (kind's default `standard` storage class), Secret
   for the DB password (generated with `randAlphaNum` on install and kept across upgrades
   via `lookup`; overridable), ConfigMap for app settings, `NOTES.txt` with the URL.
2. **Postgres:** own small StatefulSet, not a third-party chart (Open question 4): easier to
   read, no external chart dependency. Values allow pointing at an external database
   instead (`postgresql.enabled: false` + `externalDatabase.*`).
3. **Workload hygiene:** resource requests and limits, liveness/readiness/startup probes on
   Actuator, `securityContext` (non-root, read-only root filesystem where possible, no
   privilege escalation, dropped capabilities), labels per the Helm recommended set, image
   tag from values (default `appVersion`).
4. **Migrations:** Flyway runs on backend start (as now); with one backend replica that's
   enough. Note in the decision record why a separate migration Job isn't needed yet.
5. **Values:** `values.yaml` (defaults) and `values-kind.yaml` (local images,
   `pullPolicy: Never`, NodePort for the frontend). `values.schema.json` so bad values fail
   at `helm install`.
6. **Checks:** `helm lint`, `helm template | kubeconform -strict` (with the Kubernetes
   version of the kind node), and a `helm test` hook pod that calls the backend's readiness
   endpoint and `/api/health` through the Services.

### 7. Deploy to kind and verify (E6)

Same scripts locally and (later) in CI. Bash; on Windows they run in Git Bash or WSL
(Open question 5).

1. `deploy/kind/cluster.yaml`: single node, pinned node image, `extraPortMappings` so the
   frontend NodePort is reachable at `http://localhost:3000`. No ingress controller in v1.
2. `scripts/kind-up.sh`: create the cluster (if missing), build both images with tag
   `:dev-<git sha>`, `kind load docker-image`, `helm upgrade --install --wait --timeout`,
   `helm test`.
3. `scripts/smoke.sh <base-url>`: through the frontend (so nginx proxying and SSE
   buffering are tested too):
   - `/api/health` and readiness OK;
   - create a tournament; 32 clubs; bracket has 16 R32 matches;
   - kick off the user's match; `GET /live` delivers at least one `match-event` within N
     seconds (`curl -N` with a timeout) and a `match-end` eventually (shortened match
     duration through config for the smoke run);
   - fails with a clear message and non-zero exit on any step.
4. `scripts/kind-down.sh`: delete the cluster.
5. **Rolling update check** (`scripts/rollout-check.sh`): with a stream open, roll the
   backend (`kubectl rollout restart`), confirm the stream reconnects and the score doesn't
   change (proves §5.3). Run locally; shown in the README.
6. On failure, the scripts dump `kubectl get events`, pod descriptions and logs, so a red
   run explains itself (CI will upload these).

### 8. CI (E7, later; user decision 2026-12-02)

Not started until E1–E6 work locally. Then, per the plan's rule (generic → `github-actions`,
app-specific → the repo):

1. **Template change in `github-actions`:** a `jvm-node.yml` reusable workflow (Gradle test
   with Testcontainers, JaCoCo gate, Vitest, both images to GHCR), proven on its own sample
   app and released, before this repo adopts it. Scope it in the `github-actions` repo.
2. **In this repo:** `ci.yml` calling `jvm-node.yml@v1`; a `deploy-kind` job that runs
   `scripts/kind-up.sh` + `scripts/smoke.sh` on the runner (kind via `helm/kind-action` or
   the pinned binary), with the debug dump uploaded on failure; `helm lint` + kubeconform.
   Calibration test in CI too (seeded, so deterministic).
3. Each gate shown failing once (a broken test, a coverage drop, a bad Helm value, a failing
   smoke step); runs linked.
4. Listed as a consumer in the `github-actions` README.

Whether the kind deploy job also becomes generic (`k8s-deploy.yml`) waits until a second
repo needs it.

### 9. README and records (E8)

1. Pitch, badges (CI later), a GIF of a live match and a screenshot of `kubectl get pods`
   / the smoke run (F1).
2. **What it shows**, linking to files: Helm chart, kind deploy + smoke test, rolling-update
   check, stochastic testing + calibration chart, Testcontainers, the original `.specs/`
   workflow.
3. Mermaid: deployment diagram (pods, Services, Secret, PVC, NodePort) and request flow for
   a live match (browser → nginx → backend → SSE).
4. How to run: `docker compose up` (quickest), `scripts/kind-up.sh` (Kubernetes),
   `./gradlew calibrationTest`.
5. Results: calibration chart with a paragraph on what the bands mean.
6. Decision records in `.specs/decisions/`: `0001-kind-and-helm.md` (why kind, single node,
   no Terraform, own Postgres template), `0002-stochastic-testing.md` (seeding, bands, why
   Monte Carlo).
7. What I'd do next (≥3): multi-node kind with replicas and node drain; ingress + TLS;
   GitOps (Argo CD) on the same chart; managed cluster via values only.
8. Credits per Open question 1. GitHub description and topics, **applied after review**.

## Out of scope (follow-ups)

- Terraform (decided 2026-12-02)
- Multi-node kind, anti-affinity, node drain demos
- Ingress controller, TLS, cert-manager
- Hosted or managed clusters (G1: no cloud)
- GitOps (Argo CD / Flux)
- Observability stack (Prometheus/Grafana) in the cluster
- Gameplay features

## Acceptance criteria

- [ ] Gradle wrapper jar committed; `docker compose up --build` works from a fresh clone
- [ ] gitleaks clean; LICENSE; `commit.sh` gone; devtools not in the jar
- [ ] A failing backend test fails `./gradlew test` (and no image build hides it)
- [ ] Engine, generators seeded by injection; same seed → same match; tournament stores its seed
- [ ] Card bug fixed and tested
- [ ] Calibration test: 10k matches per pairing, banded assertions with stated bounds; chart
      in the README generated from its output
- [ ] Repository and integration tests on Testcontainers Postgres with Flyway on; H2 gone
- [ ] Actuator probes; graceful shutdown; `GET /live` never simulates; reconnect resumes
- [ ] Both images non-root with health checks
- [ ] Helm chart passes `helm lint` and kubeconform; schema rejects bad values; `helm test` passes
- [ ] `scripts/kind-up.sh && scripts/smoke.sh http://localhost:3000` green on a clean
      machine with only Docker, kind, kubectl and Helm installed
- [ ] Rolling-update check passes with a stream open
- [ ] README meets P1–P4, P7, F1–F5, F10; decision records merged
- [ ] (E7, later) CI on `github-actions`; gates shown failing; consumer row

## Open questions (HUMAN)

1. ~~**Origin:** personal project, or rewritten coursework?~~ **Personal project**, answered
   2026-12-02. No credits section needed beyond tools; the README can mention it grew out
   of an earlier socket-based version.
2. ~~**Helm/Kubernetes experience:** new to you?~~ **Not new**, answered 2026-12-02. Effort
   stays M; decision records explain choices, not Kubernetes basics.
3. **Calibration targets:** proposed bands (5★ vs 1★: favourite wins 75–92%; equal teams:
   home wins 50–60%; goals per match 2.0–3.5; draws after 90: 20–30%). Accept, or set your
   own? If the engine falls outside them, tune the engine or the bands? (Recommended: tune
   the engine, record the before/after in the decision record.)
   **Accepted 2026-12-02:** proposed bands; tune the engine, not the bands.
4. **Postgres in the chart:** own StatefulSet (recommended) or Bitnami chart dependency?
   **Accepted 2026-12-02:** own StatefulSet.
5. **Scripts on Windows:** bash scripts run in Git Bash/WSL. OK, or do you want PowerShell
   equivalents too? (Recommended: bash only; CI is Linux.)
   **Accepted 2026-12-02:** bash only.

## Order of work

1. Checks (E0)
2. Hygiene and test integrity (E1)
3. Stochastic testing (E2) and real-database tests (E3), in either order
4. Ready for Kubernetes (E4)
5. Helm chart (E5), then kind deploy and smoke (E6)
6. README and records (E8), drafted from E2 onward
7. CI (E7), later

Do this on a branch (`showcase-upgrade`). Nothing is pushed or made public without review.
