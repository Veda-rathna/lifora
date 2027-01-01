#!/bin/bash
# Why Lifora went away during a walk that failed: [result]. Says what the iPhone and Lifora wrote about it; the test itself only says "not running".
set -uo pipefail
echo "CRASH REPORTS"
find ~/Library/Logs/DiagnosticReports -name 'Lifora*' -mmin -60 2>/dev/null | while read -r f; do
  echo "== $f"
  python3 - "$f" <<'P'
import json, sys
head, body = open(sys.argv[1]).read().split('\n', 1)
r = json.loads(body)
print(r.get('captureTime'), r.get('exception'), r.get('termination'), r.get('asi'))
names = [i.get('name') for i in r.get('usedImages', [])]
def show(frames):
    for x in frames[:60]: print('   ', names[x['imageIndex']], x.get('symbol') or hex(x.get('imageOffset', 0)), x.get('sourceFile', ''), x.get('sourceLine', ''))
if r.get('lastExceptionBacktrace'): print('  last exception'); show(r['lastExceptionBacktrace'])
for t in r.get('threads', []):
    if t.get('triggered'): print('  thread', t.get('name') or t.get('queue')); show(t['frames'])
P
done
echo "WHAT THE IPHONE SAYS ABOUT ITS END"
xcrun simctl spawn "$ID" log show --last 40m --style compact --predicate 'process IN {"runningboardd", "SpringBoard", "ReportCrash"} AND eventMessage CONTAINS "com.lifora.app" AND (eventMessage CONTAINS[c] "terminat" OR eventMessage CONTAINS[c] "exited" OR eventMessage CONTAINS[c] "crash" OR eventMessage CONTAINS[c] "watchdog" OR eventMessage CONTAINS[c] "jetsam")' | cut -c1-500 | tail -60
echo "WHAT LIFORA WROTE"
out=$(mktemp -d)
xcrun xcresulttool export diagnostics --path "$1" --output-path "$out" > /dev/null 2>&1
find "$out" -type f \( -name '*com.lifora.app*' -o -name 'StandardOutput*' \) | while read -r f; do
  echo "== $(basename "$f")"; grep -nE -A60 "Uncaught|Exception|SIG|fatal|assert" "$f" | cut -c1-400 | head -150
done
xcrun simctl spawn "$ID" log show --last 40m --style compact --predicate 'process == "Lifora" AND (messageType == error OR messageType == fault)' | cut -c1-400 | tail -60
exit 0
