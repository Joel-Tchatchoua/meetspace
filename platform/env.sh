# shellcheck shell=bash disable=SC2034
# Shared by the platform scripts. Sourced, not run.
export MSYS_NO_PATHCONV=1
export KIND_EXPERIMENTAL_PROVIDER=${KIND_EXPERIMENTAL_PROVIDER:-podman}

ENGINE=$KIND_EXPERIMENTAL_PROVIDER
CLUSTER=meetspace
CONTEXT=kind-$CLUSTER
REGISTRY=meetspace-registry
REGISTRY_PORT=5001

# kind and kubectl installed by Podman Desktop (CLI Tools, kind extension) are not on the PATH:
# their folders are added so that nothing has to be installed outside Podman Desktop.
PODMAN_DESKTOP_HOME=${PODMAN_DESKTOP_HOME:-$HOME/.local/share/containers/podman-desktop}
use_podman_desktop_tool() {
    command -v "$1" > /dev/null 2>&1 && return
    [ -d "$PODMAN_DESKTOP_HOME" ] || return 0
    local binary
    binary=$(find "$PODMAN_DESKTOP_HOME" -type f \( -iname "$1" -o -iname "$1.exe" \) 2> /dev/null | head -n 1)
    [ -n "$binary" ] && PATH="$(dirname "$binary"):$PATH"
    return 0
}
use_podman_desktop_tool kind
use_podman_desktop_tool kubectl

info() { printf '\n== %s\n' "$*"; }
fail() { printf '\nÉCHEC : %s\n' "$*" >&2; exit 1; }
