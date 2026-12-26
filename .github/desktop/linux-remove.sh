#!/bin/bash
# Installs the .deb ($1) as a person does, and removes it with "Remove Lifora" from the menu of its icon. The .rpm ($2) must hold the same entry.
set -u
failed=0
check() { if [ "$2" = "$3" ]; then echo "ok      $1"; else echo "FAILED  $1 ($2, not $3)"; failed=$((failed + 1)); fi; }
root=$([ "$(id -u)" = 0 ] || echo sudo)
# every desktop has these folders, a machine without one may not
$root mkdir -p /usr/share/desktop-directories /usr/share/applications
# the package puts the icon in the first of these two that a machine has; desktops read both
icons() { ls /usr/local/share/applications/*ifora*.desktop /usr/share/applications/*ifora*.desktop 2>/dev/null; }
DEBIAN_FRONTEND=noninteractive $root apt-get install -yq "$(realpath "$1")" >/dev/null
entry=$(dpkg -L lifora | grep '/lib/[^/]*\.desktop$'); cat "$entry"
desktop-file-validate "$entry"; check 'the entry of the icon is right' $? 0
do=$(sed -n '/^\[Desktop Action remove\]/,$ s/^Exec=//p' "$entry")
[ -x "$do" ]; check 'its menu has Remove Lifora' $? 0
check 'and the installed icon too' "$(icons | xargs -r grep -l '^Name=Remove Lifora' | wc -l)" 1
rpm -qpl "$2" | grep -qx "$do"; check 'the .rpm has it as well' $? 0
export DISPLAY=:79 XDG_CONFIG_HOME=/tmp/lifora-config; Xvfb :79 -screen 0 1400x900x24 >/dev/null 2>&1 & sleep 2
mkdir -p $XDG_CONFIG_HOME/autostart /tmp/shim; touch $XDG_CONFIG_HOME/autostart/lifora.desktop
_JAVA_OPTIONS=-Xlog:class+load:file=/tmp/classes.log /opt/lifora/bin/Lifora >/dev/null 2>&1 &
sleep 12; check 'Lifora runs' "$(pgrep -cx Lifora)" 1
[ "$(grep -c 'com.lifora.*shared objects file' /tmp/classes.log)" -gt 20 ]; check 'it opens quickly, with the ready-made classes' $? 0
dates() { sort -u | tr '\n' ' '; }
check 'and the .rpm has the same dates' "$(rpm -qp --qf '[%{FILEMTIMES} %{FILENAMES}\n]' "$2" | sed -n 's/ .*\.jar$//p' | dates)" "$(stat -c %Y /opt/lifora/lib/app/*.jar | dates)"
# nobody types a password here, so another program answers for the system: first no, then yes
printf '#!/bin/sh\nexit 126\n' > /tmp/shim/pkexec; chmod +x /tmp/shim/pkexec
PATH=/tmp/shim:$PATH "$do"; sleep 10
check 'without the password it stays and runs on' "$(dpkg -s lifora 2>/dev/null | grep -c '^Status: install ok') $(pgrep -cx Lifora)" '1 1'
printf '#!/bin/sh\nexec %s "$@"\n' "$root" > /tmp/shim/pkexec
PATH=/tmp/shim:$PATH "$do"; check 'with it, it is removed' $? 0
check 'and gone' "$( (icons; ls -d /opt/lifora $XDG_CONFIG_HOME/autostart/lifora.desktop 2>/dev/null) | wc -l) $(pgrep -cx Lifora)" '0 0'
[ -n "$(ls -A ~/.local/share/lifora 2>/dev/null)" ]; check 'the data is still there' $? 0
[ $failed = 0 ]
