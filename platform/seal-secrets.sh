#!/usr/bin/env bash
# Generates the platform and service credentials once, seals them with the cluster's
# Sealed Secrets key and writes the SealedSecrets under deploy/platform/secrets, ready to commit.
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=env.sh
. ./env.sh

KUBESEAL_IMAGE=docker.io/bitnami/sealed-secrets-kubeseal:0.41.2
SECRETS_DIR=../deploy/platform/secrets
STATE_DIR=$HOME/.meetspace
CERT=$STATE_DIR/sealed-secrets-cert.pem
KEY_BACKUP=$STATE_DIR/sealed-secrets-key.yaml

kubectl() { command kubectl --context "$CONTEXT" "$@"; }
password() { LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 32 || true; }
base64_value() { printf '%s' "$1" | base64 | tr -d '\n'; }
host_path() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else printf '%s' "$1"; fi; }

refuse_to_overwrite() {
    if compgen -G "$SECRETS_DIR/*.sealed.yaml" > /dev/null; then
        fail "des secrets scellés existent déjà dans deploy/platform/secrets. Les régénérer changerait les mots de passe alors que MySQL et RabbitMQ gardent les anciens dans leurs volumes : supprime d'abord les fichiers *.sealed.yaml et le cluster (platform/down.sh)."
    fi
}

fetch_certificate_and_back_up_key() {
    info "Clé Sealed Secrets"
    kubectl -n kube-system rollout status deployment/sealed-secrets-controller --timeout=300s > /dev/null
    mkdir -p "$STATE_DIR"
    kubectl -n kube-system get secret -l sealedsecrets.bitnami.com/sealed-secrets-key=active \
        -o jsonpath='{.items[0].data.tls\.crt}' | base64 -d > "$CERT"
    [ -s "$CERT" ] || fail "aucune clé active trouvée dans kube-system."
    (umask 077 && kubectl -n kube-system get secret -l sealedsecrets.bitnami.com/sealed-secrets-key -o yaml \
        | grep -vE '^\s+(resourceVersion|uid|creationTimestamp):' > "$KEY_BACKUP")
    echo "Clé sauvegardée dans $KEY_BACKUP : up.sh la restaure si le cluster est recréé."
}

# seal <file> <namespace> <name> KEY=value...
seal() {
    local file=$1 namespace=$2 name=$3 entry
    shift 3
    {
        printf 'apiVersion: v1\nkind: Secret\nmetadata:\n  name: %s\n  namespace: %s\ntype: Opaque\ndata:\n' "$name" "$namespace"
        for entry in "$@"; do
            printf '  %s: %s\n' "${entry%%=*}" "$(base64_value "${entry#*=}")"
        done
    } | "$ENGINE" run --rm -i -v "$(host_path "$STATE_DIR"):/keys:ro" "$KUBESEAL_IMAGE" \
        --cert /keys/sealed-secrets-cert.pem --format yaml > "$SECRETS_DIR/$file.sealed.yaml"
    echo "  $namespace/$name"
}

seal_all() {
    info "Génération et scellement"
    local root room reservation user keycloak_db client_secret rabbitmq_password
    root=$(password) room=$(password) reservation=$(password) user=$(password)
    keycloak_db=$(password) client_secret=$(password) rabbitmq_password=$(password)

    seal mysql meetspace-infra mysql-credentials \
        "MYSQL_ROOT_PASSWORD=$root" "ROOM_DB_PASSWORD=$room" "RESERVATION_DB_PASSWORD=$reservation" \
        "USER_DB_PASSWORD=$user" "KEYCLOAK_DB_PASSWORD=$keycloak_db"
    seal keycloak meetspace-infra keycloak-credentials \
        "KC_BOOTSTRAP_ADMIN_USERNAME=admin" "KC_BOOTSTRAP_ADMIN_PASSWORD=$(password)" \
        "KC_DB_PASSWORD=$keycloak_db" "KEYCLOAK_CLIENT_SECRET=$client_secret" \
        "MEETSPACE_ADMIN_PASSWORD=$(password)"
    seal rabbitmq meetspace-infra rabbitmq-default-user \
        "username=meetspace" "password=$rabbitmq_password" \
        "default_user.conf=$(printf 'default_user = meetspace\ndefault_pass = %s\n' "$rabbitmq_password")"

    local service database_password
    for service in room reservation user; do
        database_password=${!service}
        seal "$service-service" meetspace "$service-service-credentials" \
            "MYSQL_PASSWORD=$database_password" "RABBITMQ_USERNAME=meetspace" \
            "RABBITMQ_PASSWORD=$rabbitmq_password" "KEYCLOAK_CLIENT_SECRET=$client_secret"
    done
}

write_kustomization() {
    {
        printf 'apiVersion: kustomize.config.k8s.io/v1beta1\nkind: Kustomization\nresources:\n  - namespaces.yaml\n'
        for file in "$SECRETS_DIR"/*.sealed.yaml; do printf '  - %s\n' "$(basename "$file")"; done
    } > "$SECRETS_DIR/kustomization.yaml"
}

refuse_to_overwrite
fetch_certificate_and_back_up_key
seal_all
write_kustomization

info "À commiter"
cat <<TEXT
Les fichiers ne contiennent que des valeurs chiffrées : seul ce cluster peut les déchiffrer.
  git add deploy/platform/secrets
  git commit -m "Seal platform secrets"
  git push
Argo CD les applique ensuite, et la vague 1 (MySQL, RabbitMQ, Keycloak) démarre.
Mots de passe admin, une fois déchiffrés dans le cluster :
  kubectl -n meetspace-infra get secret keycloak-credentials -o jsonpath='{.data.KC_BOOTSTRAP_ADMIN_PASSWORD}' | base64 -d
  kubectl -n meetspace-infra get secret keycloak-credentials -o jsonpath='{.data.MEETSPACE_ADMIN_PASSWORD}' | base64 -d
TEXT
