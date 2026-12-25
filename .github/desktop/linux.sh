#!/bin/bash
# Starts the built program on a Linux desktop (a screen in memory with the openbox window manager) and tries its window from outside.
set -u
app=$1; shots=$PWD/desktop/build/shots; mkdir -p "$shots"
export DISPLAY=:78
Xvfb :78 -screen 0 1600x1000x24 >/dev/null 2>&1 & sleep 2
openbox >/dev/null 2>&1 &
# Java asks once, at its start, what the window manager can do: when openbox is not ready by then, the app can never be maximised
for _ in $(seq 150); do xprop -root _NET_SUPPORTING_WM_CHECK 2>/dev/null | grep -q 0x && break; sleep .2; done
failed=0
check() { if [ "$2" = "$3" ]; then echo "ok      $1"; else echo "FAILED  $1 ($2, not $3)"; failed=$((failed + 1)); fi; }
picture() { import -window root "$shots/linux-$1.png"; }
size() { eval "$(xdotool getwindowgeometry --shell "$W")"; }
click() { xdotool mousemove "$1" "$2"; sleep .4; for _ in $(seq "${3:-1}"); do xdotool click 1; sleep .1; done; sleep 1.5; }
start=$(date +%s%N)
"$app" >/tmp/lifora.log 2>&1 & pid=$!
W=
for _ in $(seq 300); do W=$(xdotool search --onlyvisible --name '^Lifora$' 2>/dev/null | head -1); [ -n "$W" ] && break; sleep .2; done
[ -n "$W" ] || { picture no-window; cat /tmp/lifora.log; echo "No Lifora window"; exit 1; }
echo "window after $(( ($(date +%s%N) - start) / 1000000 )) ms"
sleep 8; picture start
echo "memory $(( $(ps -o rss= -p "$(pgrep -x Lifora | tail -1)") / 1024 )) MB"
wmctrl -i -r "$W" -b remove,maximized_vert,maximized_horz; sleep 1
xdotool windowsize "$W" 1000 700 windowmove "$W" 200 100; sleep 1
size; was="$WIDTH"; x=$X; mid=$((X + 500)); bar=$((Y + 16))
check 'no title bar of the system' "$(xprop -id "$W" _NET_FRAME_EXTENTS | tr -dc '0,' )" '0,0,0,0'
xdotool mousemove $mid $bar; sleep .3; xdotool mousedown 1; for _ in 1 2 3 4 5 6; do xdotool mousemove_relative -- 10 8; sleep .08; done; xdotool mouseup 1; sleep 1
size; check 'dragging the top moves the window' $((X != x)) 1; picture moved
click $((X + 500)) $((Y + 16)) 2; size; check 'a double click on the top maximises' $((WIDTH > was)) 1; picture maximised
click $((X + 500)) $((Y + 16)) 2; size; check 'and a second one restores' "$WIDTH" "$was"
click $((X + WIDTH - 49)) $((Y + 16)); size; check 'the maximise button works' $((WIDTH > was)) 1
click $((X + WIDTH - 49)) $((Y + 16)); size
click $((X + WIDTH - 79)) $((Y + 16)); check 'the minimise button works' "$(xprop -id "$W" WM_STATE | grep -c Iconic)" 1
xdotool windowmap "$W" windowactivate "$W"; sleep 1; size
click $((X + WIDTH - 19)) $((Y + 16)); sleep 6
check 'the close button works' "$(xdotool search --onlyvisible --name '^Lifora$' 2>/dev/null | wc -l)" 0
kill $pid 2>/dev/null
sleep 2; node "$(dirname "$0")/assistant.mjs" "$(realpath "$app")"; check 'an AI assistant can connect' $? 0
[ $failed = 0 ] || { cat /tmp/lifora.log; exit 1; }
