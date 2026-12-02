# 0001. Deploying with Helm to a local kind cluster

Status: accepted, 2026-12-02 (chart: E5; kind scripts and preStop: E6). Spec:
[showcase-upgrade §6–7](../features/showcase-upgrade/spec.md).

## Context

The repo needs infrastructure as code that is validated and actually applied, and a
deployment that is verified, with the same commands on a laptop and (later) in CI. No cloud
account (portfolio rule G1).

## Decisions

### kind, single node

A kind cluster is a real Kubernetes API server and kubelet in a Docker container: the chart
is applied to the same objects a managed cluster would run, for free, in about 20 seconds.
One node is enough for what the deploy has to prove (install, upgrade, probes, a rolling
update with a stream open). Multi-node, anti-affinity and node drains are a follow-up.

Versions are pinned in [`deploy/TOOLS.md`](../../deploy/TOOLS.md): kind 0.33.0 with its
default node image, Kubernetes 1.37.0, pinned by digest; kubectl of the same minor version;
kubeconform validates against 1.37.0 schemas.

### No Terraform

Terraform would add a state file and a provider to create one local container. The cluster
is a pinned config file and a `kind create cluster` call; the app is the Helm chart.
Infrastructure as code here is the chart, its schema, and the checks that run on it.

### One chart, own PostgreSQL template

`deploy/helm/eucup/` deploys backend, frontend and PostgreSQL. Postgres is a small
StatefulSet of the official `postgres:16-alpine` image (the same image Compose and the
Testcontainers tests use), not a third-party chart: a reader sees every object, there is no
chart dependency to pin and update, and the image matches the tested one.
`postgresql.enabled: false` plus `externalDatabase.*` points the app at a database run
elsewhere (a managed service), with no change to the templates.

### Database password: generated once, kept

The chart creates Secret `<release>-db` with a random 32-character password on install. On
upgrade, `lookup` reads the existing Secret and keeps its value: Postgres only reads
`POSTGRES_PASSWORD` when it initialises an empty data directory, so a new random value on
upgrade would lock the app out of its own data. `postgresql.auth.password` or
`existingSecret` override it. Checked on kind: an upgrade that recreated the Postgres pod
kept the password hash and the data.

(`helm template` can't call `lookup`, so rendered manifests show a fresh password each time;
only a real install/upgrade keeps it.)

### Migrations run in the backend, not a Job

Flyway migrates on backend start, as before. With one backend replica nothing else runs
migrations concurrently, and Flyway takes a database lock anyway, so a second replica would
wait rather than corrupt anything. A separate migration Job (a Helm pre-upgrade hook) earns
its place when:
- there are several replicas and a migration is slow (every replica would block on the lock
  during start), or
- a migration must finish before *any* new pod serves traffic, for an incompatible schema
  change.

Neither applies yet. The backend's init container waits for the database, so a fresh
install doesn't crash-loop while Postgres initialises.

### Workload hardening

Every container: non-root (fixed UIDs: backend 10001, nginx 101, postgres 70), read-only
root filesystem with `emptyDir` mounts only where a process must write (`/tmp`; nginx's
rendered config; Postgres's socket directory), no privilege escalation, all capabilities
dropped, `RuntimeDefault` seccomp, no service-account token. Checked in the running pods:
`id -u`, a failed write to `/`, and `CapEff` all zero.

Requests and limits on every container. The JVM sizes its heap from the memory limit
(`-XX:MaxRAMPercentage=75`) and exits on OOM so Kubernetes restarts it.

### Probes and rollouts

- Backend: startup and liveness on `/actuator/health/liveness`, readiness on
  `/actuator/health/readiness` (includes the database). Losing the database takes the pod
  out of the Service without restarting it.
- Rolling updates with `maxUnavailable: 0`: the new backend is ready before the old one
  stops. The old one closes its match streams first (graceful shutdown); browsers reconnect
  to the new pod and resume from `Last-Event-ID` (E4). `scripts/rollout-check.sh` checks it:
  a stream open across `kubectl rollout restart` gets every event exactly once.
- A 5 s `preStop` sleep (the native `sleep` action) before shutdown. Endpoint removal is
  asynchronous: without it, a browser reconnecting in that moment can reach the closing pod
  and get a 503, and EventSource treats any non-200 as final. The 30 s grace period covers
  the sleep and the app's 20 s shutdown phase.
- A ConfigMap checksum annotation rolls the backend when its settings change.

### Values are validated

`values.schema.json` (draft-07) types every value and rejects unknown keys
(`additionalProperties: false`), so a typo fails at `helm install` instead of being silently
ignored. `scripts/chart-check.sh` runs `helm lint --strict`, `helm template | kubeconform
-strict` for three value sets, and nine bad-value cases that must be rejected by the schema.

### `helm test`

A hook pod (using the frontend image, which has `wget`, so no extra image to pull) checks the
backend's readiness through its Service and `/api/health` through the frontend's nginx,
which covers Service DNS, the `BACKEND_URL` template and the proxy.

## Consequences

- The deploy is reproducible from the repo alone with Docker, kind, kubectl and Helm.
- Postgres in the chart is deliberately minimal: no replication, backups or tuning. Fine for a
  demo cluster; production would use `externalDatabase` with a managed database.
- Moving to a managed cluster is a values change (image registry, `pullPolicy`, service type,
  storage class, external database), not a template change.
