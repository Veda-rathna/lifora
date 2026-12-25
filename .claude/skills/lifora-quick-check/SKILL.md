---
name: lifora-quick-check
description: Use while changing Lifora's code, each time you want to know whether the change works, before the full tests. Runs only the tests of what was changed and prints only the failures.
---

# Quick check

```
tools/quick-check/run.py                    the tests of everything changed since main
tools/quick-check/run.py money calendar     every tab, form and box of these pages, phone and computer
tools/quick-check/run.py MoneyTalkTest      one test by name
tools/quick-check/run.py --dry              only says what it would run
```

It works from any folder, and installs the Android SDK by itself in a new cloud container.

- **Use it instead of `./gradlew` with `| tail` or `| grep`.** Gradle does not print why a test failed; this does, with the line in our code. It prints one line when all is well.
- Fix, then run it again: only what failed, by name, then once more without a name.
- `DID NOT RUN` and `NOT PASSED` are never a pass. If the reason shown is not enough, search in `build/quick-check.log`; do not read all of it.
- A part that all pages share (`ui/components`, `ui/shell`, `ui/theme`) is checked on all pages, in the usual size only.

**It does not replace the full tests.** Once before committing, all of them:
`./gradlew testDebugUnitTest assembleDebug :desktop:test :ios:compileTestKotlinIosArm64 > build/full.log 2>&1; echo $?; grep -E '^e: | FAILED|tests completed|^BUILD' build/full.log`
A change in `shared/` or `phone/` can also fail on the iPhone, which only the full tests compile. What GitHub runs, and when, stays as it is.
