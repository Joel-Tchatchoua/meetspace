#!/usr/bin/env bash
# Deletes the kind cluster and the local registry. Keeps ~/.meetspace.
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=env.sh
. ./env.sh

info "Suppression du cluster $CLUSTER"
kind delete cluster --name "$CLUSTER"

info "Suppression du registry $REGISTRY"
"$ENGINE" rm -f "$REGISTRY" > /dev/null 2>&1 || true

echo "Terminé. ~/.meetspace est conservé."
