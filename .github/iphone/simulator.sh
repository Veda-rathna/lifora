#!/bin/bash
# The newest "Pro" iPhone of this Mac's simulators; its id goes to the next steps as $ID.
set -euo pipefail
ID=$(xcrun simctl list devices available | grep -E 'iPhone [0-9]+ Pro \(' | tail -1 | grep -oE '[0-9A-F-]{36}')
echo "ID=$ID" >> "$GITHUB_ENV"
