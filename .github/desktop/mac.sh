#!/bin/bash
# Checks the installer for a Mac and starts what is in it: $1 the .dmg, $2 the kind of processor it is for (arm64 or x86_64).
set -u
dmg=$1; arch=$2; shots=$PWD/desktop/build/shots; mkdir -p "$shots"
failed=0
check() { if [ "$2" = 0 ]; then echo "ok      $1"; else echo "FAILED  $1"; failed=$((failed + 1)); fi; }
hdiutil attach "$dmg" -nobrowse -mountpoint /tmp/lifora-dmg || exit 1
ls -la /tmp/lifora-dmg
mkdir -p /tmp/lifora-app && ditto /tmp/lifora-dmg/Lifora.app /tmp/lifora-app/Lifora.app; app=/tmp/lifora-app/Lifora.app
[ -d '/tmp/lifora-dmg/Remove Lifora.app' ]; check 'Remove Lifora lies beside it' $?
osascript -e 'tell application "Finder" to open (POSIX file "/tmp/lifora-dmg" as alias)'; sleep 4; screencapture -x "$shots/mac-$arch-dmg.png"
ditto '/tmp/lifora-dmg/Remove Lifora.app' '/tmp/lifora-app/Remove Lifora.app'; remover='/tmp/lifora-app/Remove Lifora.app'
codesign --verify --strict "$remover"; check 'and its signature is whole' $?
hdiutil detach /tmp/lifora-dmg -force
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
node "$(dirname "$0")/assistant.mjs" "$app/Contents/MacOS/Lifora"; check 'an AI assistant can connect' $?
# removes it as a person does: from the Applications folder, while it runs
press() {
  for _ in $(seq 40); do
    if osascript -e "tell application \"System Events\" to exists button \"$1\" of window 1 of (first process whose bundle identifier is \"com.lifora.remove\")" 2>/tmp/press | grep -q true; then
      screencapture -x "$shots/mac-$arch-$2.png"
      osascript -e "tell application \"System Events\" to click button \"$1\" of window 1 of (first process whose bundle identifier is \"com.lifora.remove\")" >/dev/null; sleep 1; return
    fi
    sleep 1
  done
  cat /tmp/press; screencapture -x "$shots/mac-$arch-$2-missing.png"; false; check "the button $1" $?
}
data="$HOME/Library/Application Support/Lifora"; agent="$HOME/Library/LaunchAgents/com.lifora.app.plist"
ditto "$app" /Applications/Lifora.app; mkdir -p "$(dirname "$agent")"; touch "$agent"
open --env _JAVA_OPTIONS=-Xlog:class+load:file=/tmp/classes.log /Applications/Lifora.app; sleep 15
[ "$(grep -c 'com.lifora.*shared objects file' /tmp/classes.log)" -gt 20 ]; check 'it opens quickly from there, with the ready-made classes' $?
if [ "$arch" = arm64 ]; then
  open "$remover"
  press Remove remove-1
  press 'Keep my data' remove-2; sleep 3
else
  # GitHub's Intel Mac never answers a program that asks for an icon, and every AppleScript program asks for one before its script starts.
  # So its windows are tried on the other Mac only; here the same steps run without them.
  step() { /bin/sh "$remover/Contents/Resources/remove.sh" "$@"; }
  [ "$(step find)" = /Applications/Lifora.app ]; check 'it finds Lifora' $?
  step quit /Applications/Lifora.app && step bin /Applications/Lifora.app; check 'it ends Lifora and moves it to the Bin' $?
  [ "$(step left)" = "$data" ]; check 'and knows where the data is' $?; sleep 3
fi
[ ! -e /Applications/Lifora.app ] && [ ! -e "$agent" ]; check 'Remove Lifora takes it away' $?
! pgrep -x Lifora >/dev/null; check 'also while it runs' $?
[ -n "$(ls -A "$data")" ]; check 'the data is still there' $?
! pgrep -f 'Remove Lifora.app/Contents/MacOS' >/dev/null; check 'and it ends itself' $?
[ $failed = 0 ]
