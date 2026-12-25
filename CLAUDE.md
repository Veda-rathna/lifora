# Lifora Android, iPhone, Windows, Linux and Mac

Native Kotlin + Compose apps: `app/` (Android), `ios/` (iPhone, docs/IPHONE.md), `desktop/` (Windows, Linux, Mac), `shared/` (code of both; never android.* or java.awt.* there), `phone/` (code of the phones only, same rule). Since 3.0.0 it is separate from the web app (repo Veda-rathna/remember-app): no shared account, server or data.
The data is on the phone and, when connected, in the person's own Google Drive (docs/GOOGLE_DRIVE.md).
Read docs/ARCHITECTURE.md before changing anything; docs/inventory.md is the feature checklist; docs/BUILD.md has the commands.

- No emojis in the UI. No WebView.
- Before changing anything a person sees, read the skill `lifora-design` (.claude/skills); to check the design, `lifora-design-audit`. A new page goes into the app's own lists, then EveryPageTest checks it.
- Persisted names on the phone and in the data keep the old name "remember" (preference keys such as remember.focus). Never rename them.
- Open pull requests as drafts: a draft uses none of GitHub's few Macs. Make it ready when it is to be merged by itself; several changes are joined first (docs/BUILD.md, "Tests on GitHub").
- Build and run tests before committing: ./gradlew testDebugUnitTest assembleDebug :desktop:test :ios:compileTestKotlinIosArm64
- While working, before that: `tools/quick-check/run.py` (skill `lifora-quick-check`) runs only the tests of what you changed and prints only the failures.
- To look code up, first use `tools/codegraph/run.sh query <part of a name>`, `node <Name>` (one function's code and callers) or `callers <Name> --limit 200`, instead of reading whole files. It misses a few uses: before renaming or removing something, check with grep.
