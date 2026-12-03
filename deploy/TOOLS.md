# Tool versions

Pinned 2026-12-02. The kind scripts and (later) CI use these versions. Change them here
and in the files listed below, together.

| Tool | Version | Notes |
|---|---|---|
| Docker | 29.x (Docker Desktop, WSL2 backend) | Any recent Docker Engine works |
| kind | 0.33.0 | |
| Kubernetes node image | `kindest/node:v1.37.0@sha256:a1ed56cfb0e7b93589bdf97c8cd566405a265939e3620fc4f5de89adff580ae5` | Default image for kind 0.33.0; pinned by digest in `deploy/kind/cluster.yaml` |
| kubectl | 1.37.0 | Same minor version as the node |
| Helm | 4.3.2 | |
| kubeconform | 0.8.0 | Validates against Kubernetes 1.37.0 schemas |

Checked on this machine: `kind create cluster` → node `Ready` in about 17 s on
v1.37.0; `kind delete cluster` clean.

## Installing on Windows

```powershell
winget install --id Kubernetes.kind --version 0.33.0 --exact
winget install --id Kubernetes.kubectl --version 1.37.0 --exact
winget install --id Helm.Helm --version 4.3.2 --exact
winget install --id YannHamon.kubeconform --version 0.8.0 --exact
```

Docker Desktop ships its own `kubectl` in `C:\Program Files\Docker\Docker\resources\bin`,
which is on the system PATH and so comes before winget's (user PATH). Check with
`kubectl version --client`. If it isn't 1.37, either move the winget links directory
ahead of Docker's in PATH or set `KUBECTL` to the 1.37 binary; the scripts use
`${KUBECTL:-kubectl}`.

## Installing on Linux (and CI)

```bash
sudo scripts/install-tools.sh            # kind, kubectl, helm, kubeconform into /usr/local/bin
scripts/install-tools.sh "$HOME/bin"     # or anywhere on PATH
```

It downloads the versions above and checks each against its project's published checksum.
The versions are set at the top of the script: change them there and here together.

The scripts are bash: run them in Git Bash or WSL (spec, Open question 5).
