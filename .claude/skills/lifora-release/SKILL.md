---
name: lifora-release
description: Use when asked to publish, release or ship Lifora (Android, computer or iPhone), or to change a version number or a GitHub release page.
---

# Releasing Lifora

Publish only when the owner has said so for this version. Merging is not publishing. Never delete or hide an old release.

## 1. Versions
| App | Where | Tag | Page name |
| --- | --- | --- | --- |
| Android | `versionCode` (always one more) and `versionName` in `app/build.gradle.kts` | `v3.9.0` | Android 3.9.0 |
| Computer | `appVersion` in `desktop/build.gradle.kts` (must grow, or Windows keeps the old one) | `computer-1.7.0` | Computer 1.7.0 |
| iPhone | `MARKETING_VERSION` and the build number in `ios/xcode/project.yml` | `iphone-1.4.0` | iPhone 1.4.0 |

Write what is new for these numbers at the top of `shared/.../data/ReleaseNotes.kt` (the apps show it after the update and in Settings > What's new): three to six things in plain words, `on` for what only some apps have. WhatsNewTest fails without it.

New things: the middle number. Only repairs: the last number. Release only the apps that changed for the person.
Several finished pull requests: keep each a draft (a draft uses no Mac), join them on one branch and make only that one ready, so the few Macs of GitHub build once.

## 2. Checks before building
1. The job "Ready to merge: Android, Windows and Linux have passed" of the workflow "Publish" is green: merge then, and do not wait for the Mac and the iPhone. "Publish" adds their files when their tests have passed (docs/PUBLISH.md).
   Without that workflow: in "Phone app", "Computer app" and "iPhone app" the job "Everything this change needs has passed" is green on the commit that will be released.
   A new version number in the pull request makes its app's workflow need everything (docs/BUILD.md, "Tests on GitHub"): look in that job's log that Windows, Linux, both Macs, both iPhone walks, the rules
   and the file to install are listed. A part may have passed in an earlier run for the same files; the log links it. An app that is released without a new number: start its workflow by hand.
   Fix a fault and push at once: only what the fix changes runs again.
2. The skill `lifora-design-audit`, for what changed since the last release.
3. If the manifest changed: the skill `android-permissions-security`.
4. Data of the version before opens in the new one, and data written by the new one does not break the old one on another device (docs/GOOGLE_DRIVE.md).

## 3. Files
- **Android**: `./gradlew assembleRelease bundlePlay` with `keystore.properties` (never in git); the workflow "Publish" builds and signs its own (step 5). Check the signature with `apksigner verify --print-certs`: the key must be that of the release before.
- **Computer**: `.exe`, `.msi`, `.deb`, `.rpm`, two `.dmg` from the workflow "Computer app". Each installer is in the run that the log of its last job names, which can be an earlier one.
- **iPhone**: the artifact `Lifora-iPhone` of "iPhone app", in the run that the log of its last job names.
- Write down the SHA-256 of each file. Check that the Google client is in the builds (the workflows say so).

## 4. Release pages
- The newest page of each app: one bold line, the download, three to five short points of what is new, one picture, everything else folded.
- The page it replaces gets the short layout: one line, a link to the latest, two folds.
- The computer's page is "latest" on GitHub (`--latest=false` for the others) and holds "All versions, by device". The newest Android and iPhone pages hold the list of their own device.
- Add the version to docs/CHANGELOG.md, and change the download links in README.md (the buttons at the top and the table). Plain words, no code names, no emojis. Say what was not tried on a real device.

## 5. Publish
- **The workflow "Publish" does it, without the owner's computer: docs/PUBLISH.md.** Put the pages in `release/`, merge, and give the owner the link of the run: they approve it on their phone, once for everything. Never approve for them. The run ends only when the Mac and the iPhone are out too; when one of these jobs is red, docs/PUBLISH.md, "When it stops". Copy the newest kit's
  `make.py` from the project's files to write the pages, with `APK_SHA256` instead of the checksum.
- If the workflow cannot be used: a script on the owner's computer does the same with `gh`, because cloud sessions cannot create releases (GitHub answers 403) or download workflow files. It checks each SHA-256, skips a release that is
  there, and deletes nothing. The newest kit in the project's files has it. Test versions still go this way.
- Order: Android, computer with Windows and Linux, the older pages; then the files for Macs and the iPhone.
- A test version is one pre-release with the tag `test-<number of Android>` and leaves the other pages, README.md and "latest" alone. Only apps whose switch "Test versions" is on are offered it, by the names of its files (docs/UPDATES.md, "When publishing").

The apps find new versions by the tag and by the ends of the file names, and install them by themselves (docs/UPDATES.md): keep both as they are, and publish a release only with all of its files (only the two for Macs may follow, and only through the workflow).

## 6. Afterwards
- **Every official release, always**: point README.md and the website to it, without asking again (the owner's standing wish, 28 December 2026). A release is not finished before that.
  - README.md: the buttons at the top and the table under them, and a row for each app in docs/CHANGELOG.md. Merge this only once the release is out, the Mac and the iPhone too, or its links lead nowhere.
  - Website: the branch `gh-pages` is the website itself, plain HTML. Change the links in the section Download of `index.html`, open each one (it must answer 200), and push to `gh-pages`; it is online about a minute later.
  - A test version changes neither.
- `gh release list`: names, tags, number of files, which one is latest. Open each page once.
- Tell the owner in a few lines: what is out, the links, what to try first.
