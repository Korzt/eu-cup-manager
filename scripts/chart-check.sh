#!/usr/bin/env bash
# Static checks for the Helm chart: lint, Kubernetes schema validation of the rendered
# manifests, and the chart's own values schema (bad values must be rejected).
# Needs: helm, kubeconform (versions in deploy/TOOLS.md). Network: kubeconform downloads the
# Kubernetes JSON schemas on first use.
set -euo pipefail

cd "$(dirname "$0")/.."
CHART=deploy/helm/eucup
K8S_VERSION="${K8S_VERSION:-1.37.0}" # the kind node's version (deploy/TOOLS.md)

fail() { echo "FAIL: $*" >&2; exit 1; }

echo "== helm lint"
helm lint "$CHART" --strict
helm lint "$CHART" --strict -f "$CHART/values-kind.yaml"

echo "== kubeconform (Kubernetes $K8S_VERSION, strict)"
validate() {
  local label="$1"; shift
  echo "-- $label"
  helm template eucup "$CHART" "$@" \
    | kubeconform -strict -summary -kubernetes-version "$K8S_VERSION" -output text
}
validate "defaults"
validate "kind" -f "$CHART/values-kind.yaml"
validate "external database" \
  --set postgresql.enabled=false \
  --set externalDatabase.host=db.example.internal \
  --set externalDatabase.existingSecret=eucup-db-credentials

echo "== values schema rejects bad values"
reject() {
  local label="$1"; shift
  local out
  if out=$(helm template eucup "$CHART" "$@" 2>&1); then
    fail "accepted: $label"
  fi
  if ! grep -qi "schema" <<<"$out"; then
    fail "rejected for the wrong reason: $label: $out"
  fi
  echo "ok: rejects $label"
}
reject "replicaCount as a string"         --set-string backend.replicaCount=two
reject "negative replicas"                --set frontend.replicaCount=-1
reject "unknown key"                      --set backend.replicas=2
reject "bad pullPolicy"                   --set backend.image.pullPolicy=Sometimes
reject "bad service type"                 --set frontend.service.type=Ingress
reject "nodePort out of range"            --set frontend.service.nodePort=80
reject "bad match duration"               --set backend.config.matchDuration=sixty
reject "bad resource quantity"            --set backend.resources.limits.memory=lots
reject "external DB without a host"       --set postgresql.enabled=false

echo "chart-check: all green"
