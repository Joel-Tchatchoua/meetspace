#!/bin/bash
set -eo pipefail

create_service_database() {
    local database=$1 user=$2 password=$3
    MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
CREATE DATABASE IF NOT EXISTS \`$database\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '$user'@'%' IDENTIFIED BY '$password';
ALTER USER '$user'@'%' IDENTIFIED BY '$password';
GRANT ALL PRIVILEGES ON \`$database\`.* TO '$user'@'%';
SQL
}

create_service_database meetspace_room room_service "${ROOM_DB_PASSWORD:?ROOM_DB_PASSWORD is required}"
create_service_database meetspace_reservation reservation_service "${RESERVATION_DB_PASSWORD:?RESERVATION_DB_PASSWORD is required}"
create_service_database meetspace_user user_service "${USER_DB_PASSWORD:?USER_DB_PASSWORD is required}"

if [ -n "${KEYCLOAK_DB_PASSWORD:-}" ]; then
    create_service_database keycloak keycloak "$KEYCLOAK_DB_PASSWORD"
fi
