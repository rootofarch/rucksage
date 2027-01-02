#!/usr/bin/env bash
# Gradle for GitHub Actions. Maven Central sometimes answers "too many requests" (429): then wait and try again.
# Every other failure, such as a failing test, ends at once.
set -uo pipefail
cd "$(dirname "$0")/.."
LOG=$(mktemp)
for wait in 60 120 240 0; do
  ./gradlew --no-daemon "$@" 2>&1 | tee "$LOG" && exit 0
  grep -qE "status code (429|5[0-9][0-9])|Too Many Requests|Could not (GET|HEAD) |Read timed out|Connection reset" "$LOG" || exit 1
  [ "$wait" = 0 ] && break
  echo "::warning::A download was refused. Next try in $wait seconds."
  sleep "$wait"
done
exit 1
