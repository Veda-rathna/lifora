#!/bin/bash
# Builds Lifora for real iPhones and packs it as [out].ipa. There is no paid Apple account, so it carries no signature of Apple's: the program that puts it on
# the iPhone (docs/IPHONE.md) signs it with the person's own free account. It reads from the plain signature made here which rights to ask for (the app group).
set -euo pipefail
out=$(pwd)/$1
work=$(mktemp -d)
cd ios/xcode
xcodegen generate
xcodebuild build -project Lifora.xcodeproj -scheme Lifora -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' -derivedDataPath "$work/build" \
  CODE_SIGNING_ALLOWED=NO LIFORA_GOOGLE_IOS_CLIENT_ID="${LIFORA_GOOGLE_IOS_CLIENT_ID:-}" > "$work/log" || { grep -E "error|^e:|Undefined|ld:" "$work/log" | head -50; tail -30 "$work/log"; exit 1; }
app=$work/Payload/Lifora.app
mkdir -p "$work/Payload"
cp -R "$work/build/Build/Products/Release-iphoneos/Lifora.app" "$app"
codesign --force --sign - --entitlements Widgets/Widgets.entitlements --generate-entitlement-der "$app/PlugIns/LiforaWidgets.appex"
codesign --force --sign - --entitlements Lifora/Lifora.entitlements --generate-entitlement-der "$app"
codesign --verify --deep --strict "$app"
codesign -d --entitlements - "$app" 2>/dev/null | grep -q group.com.lifora.app
ls -la "$app" "$app/PlugIns/LiforaWidgets.appex"
cd "$work" && zip -qry "$out" Payload
ls -la "$out"
