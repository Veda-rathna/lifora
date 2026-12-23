#!/bin/bash
# Takes the pictures out of a test result: [result] [folder]. Small copies also go into the log, for those who can read only that.
set -euo pipefail
[ -d "$1" ] || { echo "no result"; exit 0; }
mkdir -p "$2" all
xcrun xcresulttool export attachments --path "$1" --output-path all
python3 - "$2" <<'P'
import json, os, shutil, sys
for t in json.load(open('all/manifest.json')):
    for a in t.get('attachments', []):
        name = a.get('suggestedHumanReadableName', a['exportedFileName']).split('_')[0]
        if a['exportedFileName'].endswith(('.png', '.jpeg', '.heic')): shutil.copy('all/' + a['exportedFileName'], os.path.join(sys.argv[1], name + os.path.splitext(a['exportedFileName'])[1]))
P
ls "$2"
for f in "$2"/*; do
  [ -f "$f" ] || continue
  sips -s format jpeg -s formatOptions 55 -Z 900 "$f" --out small.jpg > /dev/null
  echo "PICTURE $(basename "$f")"; base64 -i small.jpg; echo "END"
done
