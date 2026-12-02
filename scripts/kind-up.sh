#!/usr/bin/env bash
# Create the local kind cluster (if missing), build both images, load them into the node,
# install or upgrade the Helm release, and run `helm test`. Safe to run again: a second run
# is an upgrade.
#
#   scripts/kind-up.sh                                        # app at http://localhost:3000
#   scripts/kind-up.sh --set backend.config.matchDuration=15s # extra args go to helm
#
# Env: CLUSTER (eucup), RELEASE (eucup), NAMESPACE (default), KUBECTL (kubectl),
#      TIMEOUT (5m), DEBUG_DIR (build/kind-debug).
# Needs: docker, kind, kubectl, helm (versions in deploy/TOOLS.md).
set -euo pipefail
source "$(dirname "$0")/lib.sh"
on_failure_dump

TIMEOUT="${TIMEOUT:-5m}"

step "Tools"
require docker kind helm "$KUBECTL" git
check_kubectl
docker info > /dev/null 2>&1 || die "Docker isn't running"
ok "docker, kind, $KUBECTL, helm"

step "Cluster '$CLUSTER'"
if cluster_exists; then
  ok "exists"
else
  kind create cluster --name "$CLUSTER" --config "$REPO_ROOT/deploy/kind/cluster.yaml" --wait 120s
  ok "created"
fi
k get nodes --no-headers

# dev-<sha>, plus a content hash when the tree has uncommitted changes, so every different
# build gets a different tag and the Deployments roll
TAG="dev-$(git -C "$REPO_ROOT" rev-parse --short HEAD)"
if [ -n "$(git -C "$REPO_ROOT" status --porcelain -- backend frontend)" ]; then
  TAG="$TAG-dirty-$( (git -C "$REPO_ROOT" diff HEAD -- backend frontend; \
    git -C "$REPO_ROOT" ls-files --others --exclude-standard -- backend frontend | xargs -r cat) | sha256sum | cut -c1-8)"
fi

step "Images (tag $TAG)"
docker build -t "eucup-backend:$TAG" "$REPO_ROOT/backend"
docker build -t "eucup-frontend:$TAG" "$REPO_ROOT/frontend"
kind load docker-image --name "$CLUSTER" "eucup-backend:$TAG" "eucup-frontend:$TAG"
ok "built and loaded"

step "Helm release '$RELEASE'"
h upgrade --install "$RELEASE" "$CHART" \
  -f "$CHART/values-kind.yaml" \
  --set "backend.image.tag=$TAG" \
  --set "frontend.image.tag=$TAG" \
  --wait --timeout "$TIMEOUT" \
  "$@"
k get pods
ok "revision $(h history "$RELEASE" --max 1 -o json | sed -n 's/.*"revision":\([0-9]*\).*/\1/p')"

step "helm test"
h test "$RELEASE" --logs
ok "in-cluster checks passed"

echo
echo "EU Cup is running at http://localhost:3000"
echo "Smoke test: scripts/smoke.sh http://localhost:3000"
