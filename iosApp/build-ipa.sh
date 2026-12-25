#!/usr/bin/env bash
# Builds an .ipa without a signature, which tools such as AltStore, SideStore and Sideloadly sign for whoever installs it.
# Needs a Mac with Xcode. Usage: iosApp/build-ipa.sh <target.ipa> [version] [build number]
set -euo pipefail
target=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
cd "$(dirname "$0")"
version=${2:-$(sed -n 's/^bgm.version=//p' ../gradle.properties)}

xcodebuild -project BetterGitHub.xcodeproj -scheme BetterGitHub -configuration Release -sdk iphoneos \
  -destination 'generic/platform=iOS' -derivedDataPath build \
  MARKETING_VERSION="$version" CURRENT_PROJECT_VERSION="${3:-1}" CODE_SIGNING_ALLOWED=NO build

package=$(mktemp -d)
trap 'rm -rf "$package"' EXIT
mkdir "$package/Payload"
cp -R build/Build/Products/Release-iphoneos/BetterGitHub.app "$package/Payload/"
rm -f "$target"
(cd "$package" && zip -qry "$target" Payload)
echo "Built $target"
