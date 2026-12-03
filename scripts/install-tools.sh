#!/usr/bin/env bash
# Installs the pinned deploy tools (deploy/TOOLS.md) on Linux x86-64: kind, kubectl, helm,
# kubeconform. Each download is checked against the checksum its project publishes.
# CI uses this; locally, install them however you like (TOOLS.md lists winget commands).
#
#   scripts/install-tools.sh [BIN_DIR]   # default /usr/local/bin (may need sudo)
set -euo pipefail

# Keep in step with deploy/TOOLS.md
KIND_VERSION=0.33.0
KUBECTL_VERSION=1.37.0
HELM_VERSION=4.3.2
KUBECONFORM_VERSION=0.8.0

BIN_DIR="${1:-/usr/local/bin}"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
cd "$WORK"

[ "$(uname -s)-$(uname -m)" = "Linux-x86_64" ] || { echo "install-tools.sh supports Linux x86-64 only" >&2; exit 1; }

fetch() { curl -fsSL --retry 3 -o "$2" "$1"; }

# verify FILE EXPECTED_SHA256
verify() {
  local actual
  actual=$(sha256sum "$1" | cut -d' ' -f1)
  [ "$actual" = "$2" ] || { echo "checksum mismatch for $1: got $actual, want $2" >&2; exit 1; }
  echo "verified $1"
}

# kind: <binary>.sha256sum holds "<sha>  kind-linux-amd64"
fetch "https://kind.sigs.k8s.io/dl/v${KIND_VERSION}/kind-linux-amd64" kind
fetch "https://kind.sigs.k8s.io/dl/v${KIND_VERSION}/kind-linux-amd64.sha256sum" kind.sha
verify kind "$(cut -d' ' -f1 kind.sha)"

# kubectl: <binary>.sha256 holds the bare checksum
fetch "https://dl.k8s.io/release/v${KUBECTL_VERSION}/bin/linux/amd64/kubectl" kubectl
fetch "https://dl.k8s.io/release/v${KUBECTL_VERSION}/bin/linux/amd64/kubectl.sha256" kubectl.sha
verify kubectl "$(tr -d '[:space:]' < kubectl.sha)"

# helm: <tarball>.sha256sum holds "<sha>  helm-...tar.gz"
helm_tgz="helm-v${HELM_VERSION}-linux-amd64.tar.gz"
fetch "https://get.helm.sh/${helm_tgz}" "$helm_tgz"
fetch "https://get.helm.sh/${helm_tgz}.sha256sum" helm.sha
verify "$helm_tgz" "$(cut -d' ' -f1 helm.sha)"
tar -xzf "$helm_tgz" linux-amd64/helm
mv linux-amd64/helm helm

# kubeconform: CHECKSUMS lists every release asset
kc_tgz="kubeconform-linux-amd64.tar.gz"
fetch "https://github.com/yannh/kubeconform/releases/download/v${KUBECONFORM_VERSION}/${kc_tgz}" "$kc_tgz"
fetch "https://github.com/yannh/kubeconform/releases/download/v${KUBECONFORM_VERSION}/CHECKSUMS" kc.sha
verify "$kc_tgz" "$(grep " ${kc_tgz}\$" kc.sha | cut -d' ' -f1)"
tar -xzf "$kc_tgz" kubeconform

install -m 0755 kind kubectl helm kubeconform "$BIN_DIR"/
echo "installed to $BIN_DIR:"
"$BIN_DIR/kind" version
"$BIN_DIR/kubectl" version --client | head -1
"$BIN_DIR/helm" version --short
echo "kubeconform $("$BIN_DIR/kubeconform" -v)"
