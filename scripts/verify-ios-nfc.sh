#!/bin/sh
# Check the actual signed build on macOS. No device or Firebase access required.
set -eu
mode=verify
if [ "${1:-}" = --print-ids ]; then
    mode=print
    shift
fi
[ "$#" -eq 1 ] && [ -d "$1" ] || { echo 'Usage: sh scripts/verify-ios-nfc.sh [--print-ids] path/to/you2.app' >&2; exit 2; }
if [ "$mode" = verify ]; then
    : "${YOU2_APPLE_APP_ID:?Set YOU2_APPLE_APP_ID to the application identifier used for Hosting}"
fi
app=$1
plist=/usr/libexec/PlistBuddy
entitlements=$(mktemp)
trap 'rm -f "$entitlements"' EXIT
codesign --verify --strict "$app"
codesign -d --entitlements :- "$app" > "$entitlements"
require_value() {
    value=$("$plist" -c "Print :$2" "$1")
    [ "$value" = "$3" ] || { echo "Unexpected $2 in $1" >&2; exit 1; }
}
app_id=$("$plist" -c 'Print :application-identifier' "$entitlements")
team=$("$plist" -c 'Print :com.apple.developer.team-identifier' "$entitlements")
# The App ID prefix can differ from the team that signed the build.
printf '%s\n' "$app_id" | grep -Eq '^[A-Z0-9]{10}\.com\.alad1nks\.you2$' ||
    { echo 'Unexpected signed application identifier.' >&2; exit 1; }
printf '%s\n' "$team" | grep -Eq '^[A-Z0-9]{10}$' ||
    { echo 'Unexpected signing team.' >&2; exit 1; }
if [ "$mode" = verify ]; then
    [ "$app_id" = "$YOU2_APPLE_APP_ID" ] || { echo 'Signed application identifier differs from Hosting.' >&2; exit 1; }
fi
require_value "$entitlements" com.apple.developer.devicecheck.appattest-environment production
"$plist" -c 'Print :com.apple.developer.associated-domains' "$entitlements" |
    grep -Eq '^[[:space:]]*applinks:you2-ae09a\.web\.app[[:space:]]*$' ||
    { echo 'Missing Associated Domains entitlement for you2.' >&2; exit 1; }
require_value "$app/Info.plist" CFBundleIdentifier com.alad1nks.you2
require_value "$app/GoogleService-Info.plist" PROJECT_ID you2-ae09a
require_value "$app/GoogleService-Info.plist" BUNDLE_ID com.alad1nks.you2
scheme=$("$plist" -c 'Print :REVERSED_CLIENT_ID' "$app/GoogleService-Info.plist")
require_value "$app/Info.plist" CFBundleURLTypes:0:CFBundleURLSchemes:0 "$scheme"
if [ "$mode" = print ]; then
    printf 'TEAM_ID=%s\nYOU2_APPLE_APP_ID=%s\n' "$team" "$app_id"
else
    echo 'Signed iOS application, associated domain, App Attest entitlement and Firebase project verified.'
fi
