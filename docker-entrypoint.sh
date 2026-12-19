#!/bin/sh
# Starts the backend, or runs one of its commands as the same unprivileged user, e.g.:
#   /app/entrypoint.sh seed-dev-content /app/dev-seed
#   /app/entrypoint.sh create-admin --email=... --name="..."
set -eu
mkdir -p "$MEDIA_DIR"
if [ "$(id -u)" = "0" ]; then
  chown -R app:app "$MEDIA_DIR"
  # shellcheck disable=SC2086
  exec setpriv --reuid=app --regid=app --init-groups java $JAVA_OPTS -jar /app/app.jar "$@"
fi
# shellcheck disable=SC2086
exec java $JAVA_OPTS -jar /app/app.jar "$@"
