#!/usr/bin/env bash
# Runs one Gradle build at a time, so that several people or agents working in this checkout share one daemon and don't
# exhaust the memory of the machine. Use it exactly like ./gradlew:  tools/build.sh :feature:issues:compileKotlinJvm
set -uo pipefail
cd "$(dirname "$0")/.."
mkdir -p build
exec {lock}> build/build.lock
flock "$lock"
# The daemon must not inherit the lock, or it would keep it after the build.
./gradlew -q --console=plain "$@" {lock}>&- 2>&1 | grep -vE '^w: |^$|^WARNING|^SLF4J|Run with --|Get more help|^\* Try:'
exit "${PIPESTATUS[0]}"
