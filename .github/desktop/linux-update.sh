#!/bin/bash
# Installs the .deb ($1), starts Lifora with a newer version waiting, presses "Update" and looks whether the new package is there and Lifora came back.
set -u
deb=$(realpath "$1"); here=$(realpath "$(dirname "$0")"); shots=$PWD/desktop/build/shots; mkdir -p "$shots"
failed=0
check() { if [ "$2" = "$3" ]; then echo "ok      $1"; else echo "FAILED  $1 ($2, not $3)"; failed=$((failed + 1)); fi; }
root=$([ "$(id -u)" = 0 ] || echo sudo)
$root mkdir -p /usr/share/desktop-directories /usr/share/applications
DEBIAN_FRONTEND=noninteractive $root apt-get install -yq "$deb" >/dev/null
export DISPLAY=:77 XDG_DATA_HOME=/tmp/lifora-update/data XDG_CACHE_HOME=/tmp/lifora-update/cache LIFORA_UPDATE_FEED=http://127.0.0.1:8123
data=$XDG_DATA_HOME/lifora; mkdir -p "$data/settings" /tmp/update-shim
# somebody whose data is on this computer, so the first pages are behind them
echo '{"v":2,"user":"{\"id\":\"test\",\"email\":\"\",\"name\":\"\"}"}' > "$data/settings/lifora.session.json"
echo mine > "$data/keep.txt"
# the same program with a higher number: a package tool leaves an equal one alone
rm -rf /tmp/lifora-newer; dpkg-deb -R "$deb" /tmp/lifora-newer; sed -i 's/^Version:.*/Version: 99.0.0/' /tmp/lifora-newer/DEBIAN/control
dpkg-deb --root-owner-group -Zgzip -z1 -b /tmp/lifora-newer /tmp/lifora-newer.deb >/dev/null
python3 "$here/feed.py" /tmp/lifora-newer.deb Lifora-99.0.0-Linux.deb 8123 & feed=$!
Xvfb :77 -screen 0 1400x900x24 >/dev/null 2>&1 & screen=$!; sleep 2; openbox >/dev/null 2>&1 & sleep 1
picture() { import -window root "$shots/linux-update-$1.png"; }
window() { for _ in $(seq 150); do W=$(xdotool search --onlyvisible --name '^Lifora$' 2>/dev/null | head -1); [ -n "$W" ] && return; sleep .2; done; picture no-window; echo 'No Lifora window'; exit 1; }
press() { eval "$(xdotool getwindowgeometry --shell "$W")"; xdotool mousemove $((X + WIDTH - 130)) $((Y + 17)); sleep .5; xdotool click 1; }
version() { dpkg-query -W -f '${Version}' lifora; }
# nobody types a password here, so another program answers for the system: first no, then yes
printf '#!/bin/sh\nexit 126\n' > /tmp/update-shim/pkexec; chmod +x /tmp/update-shim/pkexec
export PATH=/tmp/update-shim:$PATH
/opt/lifora/bin/Lifora >/tmp/lifora-update.log 2>&1 &
window; sleep 14; xdotool key Escape; sleep 1; picture there
was=$(version); pid=$(pgrep -x Lifora | tail -1)
press; sleep 8; picture no
check 'without the password nothing changes' "$(version) $(pgrep -x Lifora | tail -1)" "$was $pid"
printf '#!/bin/sh\nexec %s "$@"\n' "$root" > /tmp/update-shim/pkexec
press; sleep 1; picture going
for _ in $(seq 120); do now=$(pgrep -x Lifora | tail -1); [ -n "$now" ] && [ "$now" != "$pid" ] && break; sleep .5; done
check '"Update" installs the new package' "$(version)" 99.0.0
[ -n "$now" ] && [ "$now" != "$pid" ]; check 'and Lifora opened by itself' $? 0
window; sleep 6; picture after
check 'one Lifora runs' "$(xdotool search --onlyvisible --name '^Lifora$' 2>/dev/null | wc -l)" 1
check 'the data is still there' "$(cat "$data/keep.txt") $(grep -c test "$data/settings/lifora.session.json")" 'mine 1'
/opt/lifora/bin/Lifora --quit; kill $feed $screen 2>/dev/null
$root dpkg --remove lifora >/dev/null
[ $failed = 0 ] || { cat /tmp/lifora-update.log; exit 1; }
