#!/bin/sh
# "Remove Lifora" in the menu of its icon (Lifora.desktop). The system asks for the password, and that is also the way to say no. The data stays.
# In a function, so the whole script is read before the package takes it away.
remove() {
  program=$(dirname "$0")/../../bin/Lifora
  if dpkg -s lifora >/dev/null 2>&1; then set -- dpkg --remove lifora; else set -- rpm -e lifora; fi
  running=$(pgrep -u "$(id -u)" -x Lifora)
  "$program" --quit
  # everything is saved now; it needs a moment more to end
  for _ in 1 2 3 4 5; do pgrep -u "$(id -u)" -x Lifora >/dev/null || break; sleep 1; done
  if pkexec "$@"; then
    rm -f "${XDG_CONFIG_HOME:-$HOME/.config}/autostart/lifora.desktop"
    notify-send -i user-trash 'Lifora was removed' 'Your data is still on this computer. Lifora finds it when you install it again.' 2>/dev/null
    exit 0
  fi
  # not now: Lifora comes back as it was
  [ -z "$running" ] || "$program" --quiet >/dev/null 2>&1 &
  exit 1
}
remove
