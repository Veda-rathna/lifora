#!/bin/bash
# Builds Lifora for real iPhones and packs it as [out].ipa. There is no paid Apple account, so it carries no signature of Apple's: the program that puts it on
# the iPhone (docs/IPHONE.md) signs it with the person's own free account. It reads from the plain signature made here which rights to ask for (the app group).
# LIFORA_LAB=1 makes "Lifora Test" instead (docs/TOGETHER.md): an app of its own beside the real one, which never gets the real app's Google client.
set -euo pipefail
id=com.lifora.app
lab=()
if [ "${LIFORA_LAB:-}" = 1 ]; then
  id=com.lifora.app.lab
  lab=(LIFORA_LAB=1 LIFORA_ID=$id "LIFORA_NAME=Lifora Test" LIFORA_SCHEME=lifora-test)
  LIFORA_GOOGLE_IOS_CLIENT_ID=${LIFORA_LAB_GOOGLE_IOS_CLIENT_ID:-}
fi
out=$(pwd)/$1
work=$(mktemp -d)
cd ios/xcode
xcodegen generate
xcodebuild build -project Lifora.xcodeproj -scheme Lifora -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' -derivedDataPath "$work/build" \
  CODE_SIGNING_ALLOWED=NO LIFORA_GOOGLE_IOS_CLIENT_ID="${LIFORA_GOOGLE_IOS_CLIENT_ID:-}" ${lab[@]+"${lab[@]}"} > "$work/log" || { grep -E "error|^e:|Undefined|ld:" "$work/log" | head -50; tail -30 "$work/log"; exit 1; }
app=$work/Payload/Lifora.app
mkdir -p "$work/Payload"
cp -R "$work/build/Build/Products/Release-iphoneos/Lifora.app" "$app"
for e in Widgets Lifora; do sed "s/group\.com\.lifora\.app/group.$id/" "$e/$e.entitlements" > "$work/$e.entitlements"; done
codesign --force --sign - --entitlements "$work/Widgets.entitlements" --generate-entitlement-der "$app/PlugIns/LiforaWidgets.appex"
codesign --force --sign - --entitlements "$work/Lifora.entitlements" --generate-entitlement-der "$app"
codesign --verify --deep --strict "$app"
codesign -d --entitlements - "$app" 2>/dev/null | grep -Eq "group\.$id([^.a-zA-Z0-9]|\$)"
ls -la "$app" "$app/PlugIns/LiforaWidgets.appex"
cd "$work" && zip -qry "$out" Payload
ls -la "$out"
