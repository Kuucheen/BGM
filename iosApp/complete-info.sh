#!/bin/sh
# Runs while Xcode builds the app. Adds to its Info.plist what is configured for both apps in gradle.properties.
set -eu
plist="$TARGET_BUILD_DIR/$INFOPLIST_PATH"
property() { sed -n "s/^$1=//p" "$SRCROOT/../gradle.properties"; }

plutil -replace OAuthClientId -string "$(property bgm.oauthClientId)" "$plist"
if [ "$MARKETING_VERSION" = 0.0.0 ]; then
  plutil -replace CFBundleShortVersionString -string "$(property bgm.version)" "$plist"
fi
if [ "$CONFIGURATION" = Debug ]; then
  # The proxy in tools/ has no https.
  plutil -replace NSAppTransportSecurity -json '{"NSAllowsLocalNetworking":true}' "$plist"
fi
