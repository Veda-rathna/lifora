#!/bin/sh
# The steps of "Remove Lifora" on a Mac (remove.applescript). $1 the step, $2 where Lifora is.
set -e
data="$HOME/Library/Application Support/Lifora"
case $1 in
  find) for a in /Applications/Lifora.app "$HOME/Applications/Lifora.app"; do [ ! -d "$a" ] || { printf %s "$a"; break; }; done ;;
  # versions without quits.txt cannot be asked to end; they save every change at once
  quit)
    [ ! -f "$2/Contents/app/quits.txt" ] || "$2/Contents/MacOS/Lifora" --quit >/dev/null 2>&1 || true
    pkill -x Lifora || true ;;
  bin)
    to="$HOME/.Trash/Lifora.app"
    [ ! -e "$to" ] || to="$HOME/.Trash/Lifora $(date +%Y-%m-%d\ %H.%M.%S).app"
    mv "$2" "$to" ;;
  # says where the data is, when there is any; the start with the Mac (Startup.kt) goes
  left)
    rm -f "$HOME/Library/LaunchAgents/com.lifora.app.plist"
    [ ! -d "$data" ] || printf %s "$data" ;;
  forget) rm -rf "$data" ;;
esac
