#!/bin/bash
# Puts Lifora from the .dmg ($1) into Applications, starts it with a newer version waiting, presses "Update" and looks whether it was replaced and came back.
# $2: the end of the file's name for this kind of Mac.
set -u
dmg=$(cd "$(dirname "$1")" && pwd)/$(basename "$1"); here=$(cd "$(dirname "$0")" && pwd); shots=$PWD/desktop/build/shots; mkdir -p "$shots"
failed=0
check() { if [ "$2" = 0 ]; then echo "ok      $1"; else echo "FAILED  $1"; failed=$((failed + 1)); fi; }
picture() { screencapture -x "$shots/mac-update-$1.png"; }
app=/Applications/Lifora.app; data="$HOME/Library/Application Support/Lifora"; name=$2
rm -rf "$app"; hdiutil attach "$dmg" -nobrowse -readonly -mountpoint /tmp/lifora-first >/dev/null && ditto /tmp/lifora-first/Lifora.app "$app"; hdiutil detach /tmp/lifora-first -force >/dev/null
# somebody whose data is on this computer, so the first pages are behind them
rm -rf "$data"; mkdir -p "$data/settings"; echo mine > "$data/keep.txt"
echo '{"v":2,"user":"{\"id\":\"test\",\"email\":\"\",\"name\":\"\"}"}' > "$data/settings/lifora.session.json"
python3 "$here/feed.py" "$dmg" "Lifora-99.0.0-$name.dmg" 8123 & feed=$!
# a click of the mouse where the button stands: 80 from the left edge, in the middle of the 28 high strip
cat > /tmp/press.swift <<'S'
import CoreGraphics
import Foundation
let all = CGWindowListCopyWindowInfo([.optionOnScreenOnly, .excludeDesktopElements], kCGNullWindowID) as! [[String: Any]]
for w in all where (w["kCGWindowOwnerName"] as? String) == "Lifora" && (w["kCGWindowLayer"] as? Int) == 0 {
  let b = w["kCGWindowBounds"] as! [String: Any]
  if (b["Height"] as! NSNumber).intValue < 400 { continue }
  let at = CGPoint(x: (b["X"] as! NSNumber).doubleValue + 112, y: (b["Y"] as! NSNumber).doubleValue + 14)
  for t in [CGEventType.mouseMoved, .leftMouseDown, .leftMouseUp] {
    CGEvent(mouseEventSource: nil, mouseType: t, mouseCursorPosition: at, mouseButton: .left)!.post(tap: .cghidEventTap); usleep(200_000)
  }
  print("pressed at \(at)"); break
}
S
swiftc /tmp/press.swift -o /tmp/press-update || exit 1
running() { pgrep -f '/Applications/Lifora.app/Contents/MacOS/Lifora' | head -1; }
# Lifora asks 4 seconds after its start and then not for 10 minutes
curl -s -o /dev/null --retry 60 --retry-delay 1 --retry-connrefused http://127.0.0.1:8123/git/matching-refs/tags/computer-; check 'the newer version is on offer' $?
LIFORA_UPDATE_FEED=http://127.0.0.1:8123 "$app/Contents/MacOS/Lifora" >/tmp/lifora-update.log 2>&1 &
sleep 30; osascript -e 'tell application "Lifora" to activate'; sleep 2; picture there "$name"
pid=$(running); was=$(stat -f %i "$app")
/tmp/press-update; sleep 4; picture going "$name"
for _ in $(seq 120); do now=$(running); [ -n "$now" ] && [ "$now" != "$pid" ] && break; sleep 1; done; sleep 12; picture after "$name"
[ "$(stat -f %i "$app")" != "$was" ]; check '"Update" puts the new Lifora in the place of the old one' $?
[ -n "$now" ] && [ "$now" != "$pid" ]; check 'and it opens by itself' $?
codesign --verify --deep --strict "$app"; check 'its signature is whole' $?
[ "$(cat "$data/keep.txt")" = mine ] && grep -q test "$data/settings/lifora.session.json"; check 'the data is still there' $?
! ls -d "$HOME/Library/Caches/Lifora/update/Lifora before.app" 2>/dev/null; check 'the old one is not left behind' $?
kill $feed 2>/dev/null; osascript -e 'tell application "Lifora" to quit'; sleep 6
[ $failed = 0 ] || { cat /tmp/lifora-update.log; exit 1; }
