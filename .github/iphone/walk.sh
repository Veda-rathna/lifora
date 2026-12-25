#!/bin/bash
# Walks through the built app on the simulator $ID: [folder of the built app] [pages | rest | motion | island] [result]. $ISLAND is how many times "island" does it.
# "rest" is everything that is not named here, so a new test can't be forgotten.
set -uo pipefail
t=LiforaUITests/WalkTest
case $2 in
  pages) which=("-only-testing:$t/testPages") ;;
  rest) which=("-skip-testing:$t/testPages" "-skip-testing:$t/testLessMotion") ;;
  motion) which=("-only-testing:$t/testLessMotion"); xcrun simctl spawn "$ID" defaults write com.apple.Accessibility ReduceMotionEnabled -bool true ;;
  island) which=("-only-testing:$t/testTimerOutside" -test-iterations "$ISLAND") ;;
  *) echo "no such walk: $2"; exit 2 ;;
esac
log=$RUNNER_TEMP/$2.log
xcodebuild test-without-building -xctestrun "$(ls "$1"/*.xctestrun)" -destination "id=$ID" -resultBundlePath "$3" \
  -test-timeouts-enabled YES -maximum-test-execution-time-allowance 900 "${which[@]}" > "$log"
code=$?
grep -E "error:|Test |failed|passed|crash" "$log"
# a name that fits no test would otherwise look like a success
if [ $code = 0 ] && ! grep -qE "^Test Case .* passed" "$log"; then echo "::error::no test ran"; code=1; fi
[ $code = 0 ] || tail -80 "$log"
exit $code
