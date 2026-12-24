#!/usr/bin/env bash
# Runs Gradle with at most three builds at a time, so that several people or agents working in this checkout don't
# exhaust the machine. Use it exactly like ./gradlew:  tools/build.sh :feature:issues:compileKotlinJvm
set -uo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/slots
while true; do
  for slot in 1 2 3; do
    exec {lock}> "build/slots/$slot"
    if flock -n "$lock"; then
      ./gradlew -q --console=plain "$@" 2>&1 | grep -vE '^w: |^$|^WARNING|^SLF4J|Run with --|Get more help|^\* Try:'
      exit "${PIPESTATUS[0]}"
    fi
    exec {lock}>&-
  done
  sleep 1
done
