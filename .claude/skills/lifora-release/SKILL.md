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

New things: the middle number. Only repairs: the last number. Release only the apps that changed for the person.
Several finished pull requests: keep each a draft (a draft uses no Mac), join them on one branch and make only that one ready, so the few Macs of GitHub build once.

## 2. Checks before building
1. All three workflows are green on the commit that will be released: "Phone app", "Computer app", "iPhone app".
   Smaller changes were tested on fewer systems (docs/BUILD.md, "Tests on GitHub"). A new version number in the pull request makes its app's workflow run everything: look that Windows, Linux, both Macs,
   both iPhone walks, the rules and "File to install" really ran, and were not skipped. An app that is released without a new number: start its workflow by hand.
2. The skill `lifora-design-audit`, for what changed since the last release.
3. If the manifest changed: the skill `android-permissions-security`.
4. Data of the version before opens in the new one, and data written by the new one does not break the old one on another device (docs/GOOGLE_DRIVE.md).

## 3. Files
- **Android**: `./gradlew assembleRelease bundlePlay` with `keystore.properties` (never in git). Check the signature with `apksigner verify --print-certs`: the key must be that of the release before.
- **Computer**: from the workflow "Computer app" of the commit on main: `.exe`, `.msi`, `.deb`, `.rpm`, two `.dmg`.
- **iPhone**: the artifact `Lifora-iPhone` of "iPhone app".
- Write down the SHA-256 of each file. Check that the Google client is in the builds (the workflows say so).

## 4. Release pages
- The newest page of each app: one bold line, the download, three to five short points of what is new, one picture, everything else folded.
- The page it replaces gets the short layout: one line, a link to the latest, two folds.
- The computer's page is "latest" on GitHub (`--latest=false` for the others) and holds "All versions, by device". The newest Android and iPhone pages hold the list of their own device.
- Add the version to docs/CHANGELOG.md, and change the download links in README.md (the buttons at the top and the table). Plain words, no code names, no emojis. Say what was not tried on a real device.

## 5. Publish
- Cloud sessions cannot create releases (GitHub answers 403) or download workflow files. A script on the owner's computer does it with `gh`: it checks each SHA-256, skips a release that is there, and deletes nothing. Copy the newest kit from the project's files and change the numbers in it.
- Order: Android, iPhone, computer last, then the older pages.

The apps find new versions by the tag and by the ends of the file names, and install them by themselves (docs/UPDATES.md): keep both as they are, and publish a release only with all of its files.

## 6. Afterwards
- `gh release list`: names, tags, number of files, which one is latest. Open each page once.
- Tell the owner in a few lines: what is out, the links, what to try first.
