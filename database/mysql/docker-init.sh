#!/usr/bin/env bash
set -euo pipefail

# This runs once on an empty official-image volume. Do not pass MYSQL_USER to the
# image: its default initialization would grant the runtime account ALL privileges.
for name in ZOO_DB ZOO_APP_USER ZOO_MIGRATION_USER ZOO_TEST_DB ZOO_TEST_APP_USER ZOO_TEST_MIGRATION_USER; do
  [[ "${!name}" =~ ^[a-z][a-z0-9_]{2,63}$ ]] || { echo "Invalid database/account identifier: $name" >&2; exit 1; }
done
for name in ZOO_APP_PASSWORD ZOO_MIGRATION_PASSWORD ZOO_TEST_APP_PASSWORD ZOO_TEST_MIGRATION_PASSWORD; do
  [[ "${!name}" =~ ^[a-zA-Z0-9_-]{24,128}$ ]] || { echo "Use a random URL-safe password of at least 24 characters: $name" >&2; exit 1; }
done
export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
mysql --protocol=socket -uroot <<SQL
CREATE DATABASE IF NOT EXISTS \`${ZOO_DB}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS \`${ZOO_TEST_DB}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER '${ZOO_APP_USER}'@'%' IDENTIFIED BY '${ZOO_APP_PASSWORD}';
CREATE USER '${ZOO_MIGRATION_USER}'@'%' IDENTIFIED BY '${ZOO_MIGRATION_PASSWORD}';
CREATE USER '${ZOO_TEST_APP_USER}'@'%' IDENTIFIED BY '${ZOO_TEST_APP_PASSWORD}';
CREATE USER '${ZOO_TEST_MIGRATION_USER}'@'%' IDENTIFIED BY '${ZOO_TEST_MIGRATION_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`${ZOO_DB}\`.* TO '${ZOO_APP_USER}'@'%';
GRANT CREATE, ALTER, INDEX, REFERENCES, DROP, SELECT, INSERT, UPDATE, DELETE ON \`${ZOO_DB}\`.* TO '${ZOO_MIGRATION_USER}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`${ZOO_TEST_DB}\`.* TO '${ZOO_TEST_APP_USER}'@'%';
GRANT CREATE, ALTER, INDEX, REFERENCES, DROP, SELECT, INSERT, UPDATE, DELETE ON \`${ZOO_TEST_DB}\`.* TO '${ZOO_TEST_MIGRATION_USER}'@'%';
SQL
unset MYSQL_PWD
