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
walk() { # [result] [which tests...]
  local to=$1; shift
  xcodebuild test-without-building -xctestrun "$(ls "$app"/*.xctestrun)" -destination "id=$ID" -resultBundlePath "$to" \
    -test-timeouts-enabled YES -maximum-test-execution-time-allowance 900 "$@" > "$log"
  code=$?
  grep -E "error:|Test |failed|passed|crash|^WALK |^Test note" "$log"
  # a name that fits no test would otherwise look like a success
  if [ $code = 0 ] && ! grep -qE "^Test Case .* passed" "$log"; then echo "::error::no test ran"; code=1; fi
  [ $code = 0 ] || tail -80 "$log"
}
app=$1
walk "$3" "${which[@]}"
# GitHub's Mac sometimes stops answering Xcode itself. Only tests that failed with nothing but such a message run once more; what Lifora does wrong, a crash too, stays a failure.
if [ $code != 0 ] && [ "$2" != island ]; then
  again=$("$(dirname "$0")/lost.sh" "$log")
  if [ -n "$again" ]; then
    echo "::warning::the Mac did not answer Xcode, so these run once more: $(echo $again)"
    which=(); for n in $again; do which+=("-only-testing:$t/$n"); done
    # as on a new phone: Lifora would go on in the middle of its first start, where the walk before was cut off
    xcrun simctl uninstall "$ID" com.lifora.app
    walk "${3%.xcresult}-again.xcresult" "${which[@]}"
  fi
fi
# the test only says that Lifora is not running: this says why
[ $code = 0 ] || "$(dirname "$0")/crash.sh" "$3"
exit $code
