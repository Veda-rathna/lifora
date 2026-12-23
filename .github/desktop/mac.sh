#!/bin/bash
# Checks the installer for a Mac and starts what is in it: $1 the .dmg, $2 the kind of processor it is for (arm64 or x86_64).
set -u
dmg=$1; arch=$2; shots=$PWD/desktop/build/shots; mkdir -p "$shots"
failed=0
check() { if [ "$2" = 0 ]; then echo "ok      $1"; else echo "FAILED  $1"; failed=$((failed + 1)); fi; }
hdiutil attach "$dmg" -nobrowse -mountpoint /tmp/lifora-dmg || exit 1
ls -la /tmp/lifora-dmg
mkdir -p /tmp/lifora-app && ditto /tmp/lifora-dmg/Lifora.app /tmp/lifora-app/Lifora.app; app=/tmp/lifora-app/Lifora.app
hdiutil detach /tmp/lifora-dmg
codesign --verify --deep --strict --verbose=2 "$app"; check 'the signature is whole' $?
plutil -lint "$app/Contents/Info.plist"; check 'Info.plist is right' $?
lipo -archs "$app/Contents/MacOS/Lifora" | grep -q "$arch"; check "made for $arch" $?
spctl --assess --type execute --verbose "$app"; echo "(refused without a paid Apple account, which is expected)"
cat > /tmp/windows.swift <<'S'
import CoreGraphics
import Foundation
let all = CGWindowListCopyWindowInfo([.optionOnScreenOnly, .excludeDesktopElements], kCGNullWindowID) as! [[String: Any]]
for w in all where (w["kCGWindowOwnerName"] as? String) == "Lifora" && (w["kCGWindowLayer"] as? Int) == 0 {
  let b = w["kCGWindowBounds"] as! [String: Any]
  let wide = (b["Width"] as! NSNumber).intValue, high = (b["Height"] as! NSNumber).intValue
  if wide >= 600 && high >= 400 { print("\(wide)x\(high) at \(b["X"]!),\(b["Y"]!)") }
}
S
swiftc /tmp/windows.swift -o /tmp/windows || exit 1
start=$(date +%s)
open "$app"
seen=
for _ in $(seq 90); do seen=$(/tmp/windows); [ -n "$seen" ] && break; sleep 1; done
echo "window after $(( $(date +%s) - start )) s: $seen"
[ -n "$seen" ]; check 'the window opens' $?
sleep 10; screencapture -x "$shots/mac-$arch.png"
pid=$(pgrep -f 'Lifora.app/Contents/MacOS/Lifora' | head -1)
[ -n "$pid" ]; check 'and Lifora keeps running' $?
[ -n "$pid" ] && echo "memory $(( $(ps -o rss= -p "$pid") / 1024 )) MB"
ls -la "$HOME/Library/Application Support/" | grep -i lifora
osascript -e 'tell application "Lifora" to quit'; sleep 8
! pgrep -f 'Lifora.app/Contents/MacOS/Lifora' >/dev/null; check 'Quit ends it' $?
[ $failed = 0 ]
