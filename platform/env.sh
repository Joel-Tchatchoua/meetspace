# shellcheck shell=bash disable=SC2034
# Shared by the platform scripts. Sourced, not run.
export MSYS_NO_PATHCONV=1
export KIND_EXPERIMENTAL_PROVIDER=${KIND_EXPERIMENTAL_PROVIDER:-podman}

ENGINE=$KIND_EXPERIMENTAL_PROVIDER
CLUSTER=meetspace
CONTEXT=kind-$CLUSTER
REGISTRY=meetspace-registry
REGISTRY_PORT=5001

info() { printf '\n== %s\n' "$*"; }
fail() { printf '\nÉCHEC : %s\n' "$*" >&2; exit 1; }
