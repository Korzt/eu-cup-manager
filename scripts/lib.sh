# Shared by the scripts in this directory. Source it; don't run it.

# Git Bash on Windows rewrites arguments that look like paths (/actuator/...); don't.
export MSYS_NO_PATHCONV=1

# pwd -W (Git Bash): a D:/... path that Windows binaries (kind.exe, helm.exe) can open too
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && { pwd -W 2>/dev/null || pwd; })"
CLUSTER="${CLUSTER:-eucup}"
CONTEXT="kind-${CLUSTER}"
RELEASE="${RELEASE:-eucup}"
NAMESPACE="${NAMESPACE:-default}"
CHART="$REPO_ROOT/deploy/helm/eucup"
DEBUG_DIR="${DEBUG_DIR:-$REPO_ROOT/build/kind-debug}"
KUBECTL="${KUBECTL:-kubectl}"
KUBE_MINOR=37 # the kind node's Kubernetes minor version (deploy/TOOLS.md)

# A temp directory whose path native Windows tools (Git Bash's curl, kind.exe) can use too
make_workdir() { (cd "$(mktemp -d)" && { pwd -W 2>/dev/null || pwd; }); }

step() { printf '\n==> %s\n' "$*"; }
ok()   { printf '    ok: %s\n' "$*"; }
die()  { printf '\nFAIL: %s\n' "$*" >&2; exit 1; }

k()    { "$KUBECTL" --context "$CONTEXT" --namespace "$NAMESPACE" "$@"; }
h()    { helm --kube-context "$CONTEXT" --namespace "$NAMESPACE" "$@"; }

require() {
  local missing=()
  for tool in "$@"; do command -v "$tool" > /dev/null 2>&1 || missing+=("$tool"); done
  [ ${#missing[@]} -eq 0 ] || die "missing tools: ${missing[*]} (versions: deploy/TOOLS.md)"
}

cluster_exists() { kind get clusters 2>/dev/null | grep -qx "$CLUSTER"; }

# kubectl must be within one minor version of the node; the pinned version matches it.
check_kubectl() {
  local minor
  minor=$("$KUBECTL" version --client -o json 2>/dev/null | sed -n 's/.*"minor": *"\([0-9]*\).*/\1/p' | head -1)
  [ -n "$minor" ] || die "can't run '$KUBECTL'"
  if [ "$minor" != "$KUBE_MINOR" ]; then
    local skew=$(( minor > KUBE_MINOR ? minor - KUBE_MINOR : KUBE_MINOR - minor ))
    [ "$skew" -le 1 ] || die "kubectl 1.$minor is too far from the node's 1.$KUBE_MINOR; set KUBECTL to a 1.$KUBE_MINOR binary"
    echo "    note: kubectl 1.$minor, node 1.$KUBE_MINOR (supported skew; pinned is 1.$KUBE_MINOR, see deploy/TOOLS.md)"
  fi
}

# On failure: everything needed to see why, printed and saved under $DEBUG_DIR.
debug_dump() {
  cluster_exists || return 0
  mkdir -p "$DEBUG_DIR"
  echo
  echo "---- debug dump (also in $DEBUG_DIR) ----"
  {
    echo "## helm status";        h status "$RELEASE" 2>&1 || true
    echo; echo "## pods";         k get pods -o wide 2>&1 || true
    echo; echo "## events";       k get events --sort-by=.lastTimestamp 2>&1 | tail -40 || true
  } | tee "$DEBUG_DIR/summary.txt"
  k describe pods > "$DEBUG_DIR/describe-pods.txt" 2>&1 || true
  local pod container
  for pod in $(k get pods -o name 2>/dev/null); do
    for container in $(k get "$pod" -o jsonpath='{.spec.initContainers[*].name} {.spec.containers[*].name}' 2>/dev/null); do
      local file="$DEBUG_DIR/logs-${pod#pod/}-$container.txt"
      k logs "$pod" -c "$container" > "$file" 2>&1 || true
      k logs "$pod" -c "$container" --previous >> "$file" 2>/dev/null || true
    done
  done
  echo "---- pod descriptions and container logs: $DEBUG_DIR ----"
}

# Call once: dump on any failing command, then exit non-zero.
on_failure_dump() {
  trap 'status=$?; [ $status -eq 0 ] || debug_dump; exit $status' EXIT
}
