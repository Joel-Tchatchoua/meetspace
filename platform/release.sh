#!/usr/bin/env bash
# Builds the three service images from the current commit, pushes them to the local registry,
# and commits their tag in deploy/services/overlays/local: Argo CD deploys that commit.
# Rolling back is a git revert of the release commit.
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=env.sh
. ./env.sh

OVERLAY=deploy/services/overlays/local/kustomization.yaml
SERVICES=(room user reservation)
TRACKED_BRANCH=claude/services-split

cd ..
[ -z "$(git status --porcelain)" ] || fail "des modifications ne sont pas commitées : l'image ne correspondrait à aucun commit."
BRANCH=$(git rev-parse --abbrev-ref HEAD)
[ "$BRANCH" = "$TRACKED_BRANCH" ] || fail "Argo CD suit $TRACKED_BRANCH, pas $BRANCH."
TAG=$(git rev-parse --short=12 HEAD)

for service in "${SERVICES[@]}"; do
    image=localhost:$REGISTRY_PORT/meetspace/$service-service:$TAG
    info "Image $image"
    "$ENGINE" build --build-arg SERVICE="$service-app" -f Containerfile -t "$image" .
    "$ENGINE" push --tls-verify=false "$image"
done

info "Release $TAG"
sed -i "s/^\(    newTag: \).*/\1$TAG/" "$OVERLAY"
git add "$OVERLAY"
git commit -m "Release $TAG" > /dev/null
git push origin "$BRANCH"

cat <<TEXT

Argo CD déploie $TAG au prochain rafraîchissement (3 minutes au plus). Pour ne pas attendre :
  kubectl -n argocd annotate application services argocd.argoproj.io/refresh=hard --overwrite
Revenir en arrière : git revert $(git rev-parse --short HEAD) && git push
TEXT
