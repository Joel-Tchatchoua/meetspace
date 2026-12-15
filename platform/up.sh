#!/usr/bin/env bash
# Creates the local platform: kind cluster, local registry and Argo CD. Safe to run again.
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=env.sh
. ./env.sh

MIN_KIND=0.30.0
MIN_PODMAN=5.0.0
MIN_MEMORY_GB=8
GIT_URL=${MEETSPACE_GIT_URL:-https://github.com/joel-tchatchoua/meetspace.git}

version_at_least() { [ "$(printf '%s\n%s\n' "$2" "$1" | sort -V | head -n 1)" = "$2" ]; }
require() { command -v "$1" > /dev/null || fail "$1 est introuvable. $2"; }

check_prerequisites() {
    info "Prérequis"
    require "$ENGINE" "Installe Podman 5 (winget install RedHat.Podman)."
    require kind "Dans Podman Desktop : Settings > CLI Tools > kind > Install (version $MIN_KIND ou plus)."
    require kubectl "Dans Podman Desktop : Settings > CLI Tools > kubectl > Install."
    [ -n "${MEETSPACE_GIT_TOKEN:-}" ] \
        || fail "MEETSPACE_GIT_TOKEN est vide : exporte un token GitHub à granularité fine, en lecture seule sur le dépôt."

    local kind_version
    kind_version=$(kind version | sed -E 's/^kind v([0-9.]+).*/\1/')
    version_at_least "$kind_version" "$MIN_KIND" || fail "kind $kind_version est trop ancien : $MIN_KIND minimum."

    local memory cgroups
    if [ "$ENGINE" = podman ]; then
        local podman_version
        podman_version=$(podman version --format '{{.Client.Version}}')
        version_at_least "$podman_version" "$MIN_PODMAN" || fail "Podman $podman_version est trop ancien : $MIN_PODMAN minimum."
        podman info > /dev/null 2>&1 || fail "La machine Podman ne répond pas : podman machine start."
        [ "$(podman info --format '{{.Host.Security.Rootless}}')" = false ] \
            || fail "La machine Podman est rootless : podman machine stop; podman machine set --rootful; podman machine start."
        memory=$(podman info --format '{{.Host.MemTotal}}')
        cgroups=$(podman info --format '{{.Host.CgroupsVersion}}')
    else
        docker info > /dev/null 2>&1 || fail "Le démon Docker ne répond pas."
        memory=$(docker info --format '{{.MemTotal}}')
        cgroups=v$(docker info --format '{{.CgroupVersion}}')
    fi
    [ "$cgroups" = v2 ] || fail "Kubernetes exige cgroups v2 (trouvé : $cgroups). Ajoute kernelCommandLine = cgroup_no_v1=all
sous [wsl2] dans %UserProfile%\\.wslconfig, puis wsl --shutdown."
    [ "$memory" -ge $((MIN_MEMORY_GB * 1000 * 1000 * 1000)) ] \
        || fail "La machine n'a que $((memory / 1024 / 1024)) Mo : $MIN_MEMORY_GB Go minimum (podman machine set --memory 10240)."
    echo "OK : $ENGINE, kind $kind_version, cgroups $cgroups, $((memory / 1024 / 1024 / 1024)) Go"
}

start_registry() {
    info "Registry local localhost:$REGISTRY_PORT"
    if ! "$ENGINE" container inspect "$REGISTRY" > /dev/null 2>&1; then
        "$ENGINE" run -d --restart=always --name "$REGISTRY" -p "127.0.0.1:$REGISTRY_PORT:5000" docker.io/library/registry:2
    fi
    "$ENGINE" start "$REGISTRY" > /dev/null
}

create_cluster() {
    info "Cluster kind $CLUSTER"
    if kind get clusters 2> /dev/null | grep -qx "$CLUSTER"; then
        echo "déjà créé"
    else
        kind create cluster --config kind.yaml
    fi
    kubectl config use-context "$CONTEXT" > /dev/null
}

link_registry_to_cluster() {
    info "Registry visible depuis les nœuds"
    "$ENGINE" network connect kind "$REGISTRY" 2> /dev/null || true
    local node
    for node in $(kind get nodes --name "$CLUSTER"); do
        "$ENGINE" exec "$node" mkdir -p "/etc/containerd/certs.d/localhost:$REGISTRY_PORT"
        printf '[host."http://%s:5000"]\n' "$REGISTRY" \
            | "$ENGINE" exec -i "$node" cp /dev/stdin "/etc/containerd/certs.d/localhost:$REGISTRY_PORT/hosts.toml"
    done
    kubectl apply -f - <<YAML
apiVersion: v1
kind: ConfigMap
metadata:
  name: local-registry-hosting
  namespace: kube-public
data:
  localRegistryHosting.v1: |
    host: "localhost:$REGISTRY_PORT"
    help: "https://kind.sigs.k8s.io/docs/user/local-registry/"
YAML
}

# Podman's DNS forwarder (10.89.0.1) never answers two kinds of queries, so resolvers wait until they time out:
# - AAAA queries for external names. Go and musl ask for A and AAAA together and fail although the A record exists.
#   The cluster is IPv4 only: CoreDNS answers AAAA itself with an empty response.
# - names under the host's search domains (corporate or dns.podman), which pods try first because of ndots:5.
#   CoreDNS answers NXDOMAIN for those zones, read from the node's resolv.conf rather than written in the repository.
configure_cluster_dns() {
    info "DNS du cluster"
    local current corefile domains
    current=$(kubectl -n kube-system get configmap coredns -o jsonpath='{.data.Corefile}')
    corefile=${current%%$'\n}'*}$'\n}'
    if ! grep -q 'template IN AAAA' <<< "$corefile"; then
        corefile=${corefile/$'\n    ready\n'/$'\n    ready\n    template IN AAAA {\n        rcode NOERROR\n    }\n'}
        grep -q 'template IN AAAA' <<< "$corefile" || fail "Corefile de CoreDNS inattendu : ligne « ready » introuvable."
    fi
    domains=$("$ENGINE" exec "$CLUSTER-control-plane" cat /etc/resolv.conf | sed -n 's/^search[[:space:]]*//p' | tr -d '\r')
    if [ -n "$domains" ]; then
        corefile+=$'\n'"$domains {"$'\n    template ANY ANY {\n        rcode NXDOMAIN\n    }\n}'
    fi
    if [ "$corefile" = "$current" ]; then
        echo "déjà configuré"
        return
    fi
    echo "Domaines de recherche de l'hôte résolus localement : ${domains:-aucun}"
    kubectl -n kube-system create configmap coredns --from-literal=Corefile="$corefile" --dry-run=client -o yaml \
        | kubectl replace -f - > /dev/null
    kubectl -n kube-system rollout restart deployment/coredns > /dev/null
    kubectl -n kube-system rollout status deployment/coredns --timeout=120s
}

install_argocd() {
    info "Argo CD"
    kubectl create namespace argocd --dry-run=client -o yaml | kubectl apply -f -
    kubectl apply --server-side --force-conflicts -k argocd > /dev/null
    kubectl apply -f - <<YAML
apiVersion: v1
kind: Secret
metadata:
  name: meetspace-repository
  namespace: argocd
  labels:
    argocd.argoproj.io/secret-type: repository
type: Opaque
stringData:
  type: git
  url: $GIT_URL
  username: git
  password: $MEETSPACE_GIT_TOKEN
YAML
    kubectl -n argocd wait --for=condition=Available deployment --all --timeout=300s
    kubectl -n argocd rollout status statefulset/argocd-application-controller --timeout=300s
}

restore_sealed_secrets_key() {
    local backup=$HOME/.meetspace/sealed-secrets-key.yaml
    [ -f "$backup" ] || return 0
    info "Clé Sealed Secrets restaurée depuis $backup"
    kubectl apply -f - < "$backup" > /dev/null
}

sync_platform() {
    info "Application racine (deploy/root.yaml)"
    kubectl apply -f ../deploy/root.yaml
}

summary() {
    info "Plateforme prête"
    cat <<TEXT
Argo CD : http://argocd.meetspace.localhost:8080 une fois la vague 3 synchronisée,
          sinon kubectl -n argocd port-forward svc/argocd-server 8090:80 puis http://localhost:8090
          utilisateur admin, mot de passe :
          kubectl -n argocd get secret argocd-initial-admin-secret -o jsonpath='{.data.password}' | base64 -d
Keycloak : http://auth.meetspace.localhost:8080   Grafana : http://grafana.meetspace.localhost:8080
Registry : localhost:$REGISTRY_PORT (push avec --tls-verify=false)
Contexte kubectl : $CONTEXT
TEXT
    if ! compgen -G "../deploy/platform/secrets/*.sealed.yaml" > /dev/null; then
        cat <<TEXT

Premier lancement : les secrets ne sont pas encore scellés. La vague 1 attend.
  platform/seal-secrets.sh, puis commit et push de deploy/platform/secrets
TEXT
    fi
}

check_prerequisites
start_registry
create_cluster
link_registry_to_cluster
configure_cluster_dns
install_argocd
restore_sealed_secrets_key
sync_platform
summary
