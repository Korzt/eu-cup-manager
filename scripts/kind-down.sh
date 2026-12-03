#!/usr/bin/env bash
# Delete the local kind cluster (and with it the release and its data).
set -euo pipefail
source "$(dirname "$0")/lib.sh"

require kind
if cluster_exists; then
  kind delete cluster --name "$CLUSTER"
else
  echo "No kind cluster '$CLUSTER'"
fi
