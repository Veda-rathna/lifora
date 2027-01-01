#!/bin/bash
# Runs the tests changed since $1 up to ten times, for about ten minutes at most, to find one that fails only now and then.
set -uo pipefail
files=$(git diff --name-only --diff-filter=d "$1" HEAD -- app/src/test desktop/src/test | grep -E 'Test\.kt$')
# these take minutes, and always do the same
files=$(grep -vE '/(EveryPageTest|EveryButtonTest)\.kt$' <<< "$files")
# -q hides which test it was, and why
why() { python3 - "$1" <<'E'
import glob, sys, xml.etree.ElementTree as xml
for f in glob.glob(f"{sys.argv[1]}/build/test-results/**/*.xml", recursive=True):
    for t in xml.parse(f).iter("testcase"):
        for x in t.findall("failure"):
            print(f"{t.get('classname')}: {t.get('name')}\n" + "\n".join(line[:300] for line in (x.text or "").splitlines()[:25]))
E
}
again() { # module, task, how each time differs
  local tests=() f
  for f in $(grep "^$1/" <<< "$files"); do tests+=(--tests "$(sed -n 's/^package //p' "$f" | head -1).$(basename "$f" .kt)"); done
  [ ${#tests[@]} -gt 0 ] || return 0
  echo "$1: ${tests[*]}"
  local from=$SECONDS n
  for n in $(seq 10); do
    [ $n -gt 2 ] && [ $((SECONDS - from)) -gt 300 ] && break
    ./gradlew -q "$2" "${tests[@]}" --rerun || { echo "::error::a test in $1 failed at time $n"; why "$1"; return 1; }
    echo "$1: passed $n times, $((SECONDS - from)) s"
  done
}
again app :app:testDebugUnitTest || exit 1
again desktop :desktop:test
