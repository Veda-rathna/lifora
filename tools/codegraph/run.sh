#!/usr/bin/env bash
# CodeGraph (github.com/colbymchenry/codegraph, MIT) for looking code up without reading whole files.
# The first run installs the pinned version outside the repository and indexes the code (about 15 s);
# later runs only take in what changed. Its usage statistics are turned off. See README.md.
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(cd "$here/../.." && pwd)"
export CODEGRAPH_TELEMETRY=0 DO_NOT_TRACK=1 CODEGRAPH_NO_UPDATE_CHECK=1

if [ $# -eq 0 ]; then
  sed -n '/^```/,/^```/p' "$here/README.md"
  exit 0
fi

version="$(sed -n 's/.*"@colbymchenry\/codegraph": "\([^"]*\)".*/\1/p' "$here/package.json")"
home="${XDG_CACHE_HOME:-$HOME/.cache}/lifora-codegraph/$version"
cg="$home/node_modules/.bin/codegraph"
mkdir -p "$home"

prepare() {
  if [ ! -f "$home/ready" ]; then
    cp "$here/package.json" "$here/package-lock.json" "$home/"
    # npm ci checks every download against the hashes in package-lock.json.
    (cd "$home" && npm ci --ignore-scripts --no-audit --no-fund --loglevel=error) >&2
    touch "$home/ready"
  fi
  if [ -f "$root/.codegraph/codegraph.db" ]; then
    "$cg" sync "$root"
  else
    "$cg" init --local-only "$root"
  fi
}

log="$home/last.log"
{
  # Two calls at once: the second waits for the first.
  if command -v flock >/dev/null; then flock 9; fi
  prepare >"$log" 2>&1 || { cat "$log" >&2; exit 1; }
} 9>"$home/lock"

cd "$root"
exec "$cg" "$@"
