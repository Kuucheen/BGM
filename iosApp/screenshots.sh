#!/usr/bin/env bash
# Starts the debug app in a simulator with real data and takes pictures of a few pages. Needs a Mac with Xcode, and
# `node tools/api-proxy.mjs` running. Usage: iosApp/screenshots.sh <folder> [device]
set -euo pipefail
mkdir -p "$1"
folder=$(cd "$1" && pwd)
device=${2:-iPhone 17}
app=io.github.kuucheen.bettergithub.debug
cd "$(dirname "$0")"

xcrun simctl boot "$device" 2>/dev/null || true
xcodebuild -project BetterGitHub.xcodeproj -scheme BetterGitHub -configuration Debug \
  -destination "platform=iOS Simulator,name=$device" -derivedDataPath build -quiet build
xcrun simctl bootstatus "$device" >/dev/null
xcrun simctl install "$device" build/Build/Products/Debug-iphonesimulator/BetterGitHub.app

# Starts the app with the variables that are given, and fails if it doesn't stay open.
capture() {
  local name=$1; shift
  xcrun simctl terminate "$device" $app 2>/dev/null || true
  local process
  process=$(env "$@" xcrun simctl launch --stdout="$folder/$name.log" --stderr="$folder/$name.log" "$device" $app | awk '{print $2}')
  sleep 15
  xcrun simctl io "$device" screenshot "$folder/$name.png" >/dev/null
  kill -0 "$process" || { echo "The app crashed on $name"; cat "$folder/$name.log"; return 1; }
}

proxy=SIMCTL_CHILD_BGM_PROXY=http://localhost:8787
capture sign-in _=
capture home $proxy
capture readme $proxy SIMCTL_CHILD_BGM_URL=bettergithub://github.com/JetBrains/compose-multiplatform
capture file $proxy SIMCTL_CHILD_BGM_URL=https://github.com/cli/cli/blob/trunk/README.md
xcrun simctl ui "$device" appearance dark
capture issue-dark $proxy SIMCTL_CHILD_BGM_URL=https://github.com/cli/cli/issues/1
capture readme-dark $proxy SIMCTL_CHILD_BGM_URL=https://github.com/anuraghazra/github-readme-stats
