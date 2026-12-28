#!/bin/bash
# The tests in this log of xcodebuild that failed only because the Mac did not answer Xcode, one name a line. Nothing when any other test failed too.
errors=$(grep -E "error: -\[" "$1" | sort -u)
mac='^<unknown>:0: error: .* : (Failed to get screenshot: Timed out while requesting screenshot|Failed to launch .*Timed out while launching application via Xcode|Failed to get list of active applications: .*(kAXErrorIPCTimeout|Timed out while fetching attributes .*FocusedApplications))'
[ -n "$errors" ] && ! grep -qvE "$mac" <<< "$errors" || exit 0
lost=$(sed -E 's/.*error: -\[[^ ]+ ([^]]+)\].*/\1/' <<< "$errors" | sort -u)
failed=$(sed -nE "s/^Test Case '-\[[^ ]+ ([^]]+)\]' failed.*/\1/p" "$1" | sort -u)
[ "$lost" = "$failed" ] && echo "$lost"
exit 0
