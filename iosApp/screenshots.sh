#!/usr/bin/env bash
# Uses the debug app in a simulator with real data and takes pictures, see ScreenTests.swift. Needs a Mac with Xcode, and
# `node tools/api-proxy.mjs` running. Usage: iosApp/screenshots.sh <folder> [device]
set -euo pipefail
mkdir -p "$1"
folder=$(cd "$1" && pwd)
cd "$(dirname "$0")"

# Xcode hands variables with this prefix to the tests.
TEST_RUNNER_SCREENSHOTS=$folder xcodebuild test -project BetterGitHub.xcodeproj -scheme BetterGitHub \
  -destination "platform=iOS Simulator,name=${2:-iPhone 17}" -derivedDataPath build -quiet
