#!/bin/bash
# Says what a workflow has to run for this change, so that the few Macs of GitHub only do what is needed (docs/BUILD.md, "Tests on GitHub").
#   what.sh iphone|desktop [base]     prints name=value lines for $GITHUB_OUTPUT; [base] is the commit the change is compared with
# EVENT is the event's name, DRAFT says whether the pull request is a draft, ISLAND how often only the Dynamic Island is pressed.
# A new version number means a release: then everything runs, also in a draft. The same when somebody starts the workflow by hand.
set -euo pipefail
app=$1 base=${2:-HEAD^1} event=${EVENT:-pull_request} draft=${DRAFT:-false} island=${ISLAND:-0}
changed=''
[ "$event" != pull_request ] || changed=$(git diff --name-only "$base" HEAD)
touches() { grep -qE "$1" <<< "$changed"; }
# [file] [what its version lines look like]
new_version() { git diff "$base" HEAD -- "$1" | grep -qE "^\+.*($2)"; }
case $app in
  iphone)
    mac=true file=true walks='["pages","rest"]'
    if [ "$event" = push ]; then
      # on main nothing is tested, only the libraries are made ready
      mac=false file=false walks='[]'
    elif [ "${island:-0}" != 0 ]; then
      mac=false file=false walks='["island"]'
    elif [ "$event" = pull_request ] && ! new_version ios/xcode/project.yml 'MARKETING_VERSION|CURRENT_PROJECT_VERSION'; then
      if [ "$draft" = true ]; then
        mac=false file=false walks='[]'
      # the file to install is made of the same code: without a release only what can break the making of it needs it
      elif ! touches '^ios/(xcode/([^U]|U[^I])|.*\.kts$)|^gradle/|^[^/]*\.gradle\.kts$|^gradle\.properties$|^\.github/(iphone/ipa\.sh|workflows/iphone\.yml)'; then
        file=false
      fi
    fi
    echo "rules=$mac"; echo "file=$file"; echo "walks=$walks" ;;
  desktop)
    linux='{"os":"ubuntu-22.04","name":"linux","tasks":"packageDeb packageRpm"}'
    all='[{"os":"windows-latest","name":"windows","tasks":"packageMsi packageSetup"},'$linux',{"os":"macos-latest","name":"mac-apple","tasks":"packageDmg","arch":"arm64"},{"os":"macos-26-intel","name":"mac-intel","tasks":"packageDmg","arch":"x86_64"}]'
    systems=$all
    if [ "$event" = pull_request ] && ! new_version desktop/build.gradle.kts 'appVersion *='; then
      # pages and rules are the same on every system: Linux tests them. Windows and the Macs are for the computer app's own code and its installers
      if [ "$draft" = true ] || ! touches '^desktop/|^gradle/|^[^/]*\.gradle\.kts$|^gradle\.properties$|^\.github/(desktop/|workflows/desktop\.yml)'; then systems="[$linux]"; fi
    fi
    echo "systems=$systems" ;;
  *) echo "iphone or desktop?" >&2; exit 2 ;;
esac
