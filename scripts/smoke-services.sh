#!/usr/bin/env bash
# Runs the booking scenario across room-service, user-service and reservation-service.
# Usage: scripts/smoke-services.sh   (URLs overridable: ROOM_URL, USER_URL, RESERVATION_URL)
#        API_URL=http://api.meetspace.localhost:8080 MEETSPACE_ADMIN_PASSWORD=… scripts/smoke-services.sh
#        runs it through the cluster's Gateway; the admin password then comes from the environment, not .env.
set -euo pipefail

cd "$(dirname "$0")/.."
ADMIN_PASSWORD_FROM_ENVIRONMENT=${MEETSPACE_ADMIN_PASSWORD:-}
ADMIN_USERNAME_FROM_ENVIRONMENT=${MEETSPACE_ADMIN_USERNAME:-}
if [ -f .env ]; then
    set -a
    . ./.env
    set +a
fi
MEETSPACE_ADMIN_PASSWORD=${ADMIN_PASSWORD_FROM_ENVIRONMENT:-${MEETSPACE_ADMIN_PASSWORD:?MEETSPACE_ADMIN_PASSWORD is required}}
MEETSPACE_ADMIN_USERNAME=${ADMIN_USERNAME_FROM_ENVIRONMENT:-${MEETSPACE_ADMIN_USERNAME:-meetspace-admin}}

# jq from a container when it is not installed (Git Bash ships without it).
if ! command -v jq > /dev/null; then
    JQ_IMAGE=ghcr.io/jqlang/jq:1.7.1
    jq() { "${CONTAINER_ENGINE:-podman}" run --rm -i "$JQ_IMAGE" "$@"; }
    "${CONTAINER_ENGINE:-podman}" pull -q "$JQ_IMAGE" > /dev/null
fi

API_URL=${API_URL:-}
[ -z "$API_URL" ] || [ -n "$ADMIN_USERNAME_FROM_ENVIRONMENT" ] || MEETSPACE_ADMIN_USERNAME=meetspace-admin
ROOM_URL=${ROOM_URL:-${API_URL:-http://localhost:${ROOM_SERVICE_PORT:-8082}}}
USER_URL=${USER_URL:-${API_URL:-http://localhost:${USER_SERVICE_PORT:-8083}}}
RESERVATION_URL=${RESERVATION_URL:-${API_URL:-http://localhost:${RESERVATION_SERVICE_PORT:-8084}}}
RUN=$(date +%s)
RESPONSE=$(mktemp)
trap 'rm -f "$RESPONSE"' EXIT

step() { printf '\n== %s\n' "$*"; }
fail() { printf 'ÉCHEC : %s\n' "$*" >&2; [ -s "$RESPONSE" ] && cat "$RESPONSE" >&2; exit 1; }

# call EXPECTED_STATUS METHOD URL [TOKEN] [JSON_BODY] -> prints the response body
call() {
    local expected=$1 method=$2 url=$3 token=${4:-} body=${5:-} status
    local args=(-sS -o "$RESPONSE" -w '%{http_code}' -X "$method" "$url")
    [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
    [ -n "$body" ] && args+=(-H 'Content-Type: application/json' -d "$body")
    status=$(curl "${args[@]}") || fail "$method $url injoignable"
    [ "$status" = "$expected" ] || fail "$method $url : $status au lieu de $expected"
    cat "$RESPONSE"
}

# field JQ_PATH: reads one value of the last response, or fails
field() {
    jq -er "$1" || fail "pas de $1 dans la réponse"
}

login() {
    call 200 POST "$USER_URL/api/v1/auth/login" "" \
        "$(jq -n --arg u "$1" --arg p "$2" '{username: $u, password: $p}')" | field .accessToken
}

next_working_day() {
    local offset=1
    while [ "$(date -d "+$offset day" +%u)" -gt 5 ]; do offset=$((offset + 1)); done
    date -d "+$offset day" +%F
}

step "Les trois services sont prêts"
if [ -n "$API_URL" ]; then
    echo "derrière la Gateway, l'actuator n'est pas exposé : la disponibilité est celle des sondes Kubernetes"
else
    for url in "$ROOM_URL" "$USER_URL" "$RESERVATION_URL"; do
        call 200 GET "$url/actuator/health/readiness" | jq -e '.status == "UP"' > /dev/null
        echo "$url UP"
    done
fi

step "L'admin se connecte sur user-service"
ADMIN_TOKEN=$(login "$MEETSPACE_ADMIN_USERNAME" "$MEETSPACE_ADMIN_PASSWORD")
echo "jeton obtenu"

step "L'admin crée un site et une salle sur room-service"
SITE_ID=$(call 201 POST "$ROOM_URL/api/v1/sites" "$ADMIN_TOKEN" \
    "{\"code\":\"SMOKE-$RUN\",\"name\":\"Smoke $RUN\",\"address\":\"1 rue du test\",\"timeZone\":\"Europe/Paris\"}" \
    | field .siteId)
ROOM_ID=$(call 201 POST "$ROOM_URL/api/v1/sites/$SITE_ID/rooms" "$ADMIN_TOKEN" \
    '{"code":"R1","name":"Salle smoke","floor":1,"capacity":6,"amenities":[]}' | field .roomId)
echo "site $SITE_ID, salle $ROOM_ID"

step "Un employé s'inscrit sur user-service"
EMPLOYEE="smoke$RUN"
PASSWORD="Smoke-$RUN-Pa55!"
call 201 POST "$USER_URL/api/v1/auth/register" "" "$(jq -n --arg u "$EMPLOYEE" --arg p "$PASSWORD" \
    '{username: $u, email: ($u + "@meetspace.local"), password: $p, passwordConfirmation: $p,
      firstName: "Smoke", lastName: "Test"}')" > /dev/null
EMPLOYEE_TOKEN=$(login "$EMPLOYEE" "$PASSWORD")
echo "$EMPLOYEE inscrit et connecté"

step "reservation-service apprend l'existence de l'employé par user.registered"
for attempt in $(seq 1 30); do
    status=$(curl -sS -o "$RESPONSE" -w '%{http_code}' -H "Authorization: Bearer $EMPLOYEE_TOKEN" \
        "$RESERVATION_URL/api/v1/reservations")
    [ "$status" = 200 ] && break
    [ "$attempt" = 30 ] && fail "l'employé reste inconnu de reservation-service ($status)"
    sleep 1
done
echo "connu après $attempt s"

step "L'employé réserve sur reservation-service (appels HTTP vers room et user)"
DAY=$(next_working_day)
RESERVATION_ID=$(call 201 POST "$RESERVATION_URL/api/v1/reservations" "$EMPLOYEE_TOKEN" \
    "$(jq -n --arg room "$ROOM_ID" --arg day "$DAY" --arg admin "$MEETSPACE_ADMIN_USERNAME" \
    '{roomId: $room, title: "Smoke test", date: $day, startTime: "10:00", endTime: "11:00",
      inviteeUsernames: [$admin], externalGuests: 0}')" | field .id)
call 200 GET "$RESERVATION_URL/api/v1/reservations/$RESERVATION_ID" "$EMPLOYEE_TOKEN" \
    | jq -e --arg admin "$MEETSPACE_ADMIN_USERNAME" '[.. | strings] | index($admin)' > /dev/null \
    || fail "la réservation ne montre pas l'invité $MEETSPACE_ADMIN_USERNAME"
echo "réservation $RESERVATION_ID le $DAY, invité $MEETSPACE_ADMIN_USERNAME affiché"

step "room-service reçoit le créneau par événement"
for attempt in $(seq 1 30); do
    busy=$(call 200 GET "$ROOM_URL/api/v1/rooms/$ROOM_ID/schedule?date=$DAY" "$EMPLOYEE_TOKEN" | jq '.busy | length')
    [ "$busy" -ge 1 ] && break
    [ "$attempt" = 30 ] && fail "le créneau n'apparaît pas dans le planning de la salle"
    sleep 1
done
echo "créneau occupé après $attempt s"

printf '\nOK : le scénario de réservation traverse les trois services.\n'
