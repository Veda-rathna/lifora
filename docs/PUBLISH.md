# Publishing without a computer

The GitHub workflow "Publish" (`.github/workflows/publish.yml`, its steps are in `.github/publish.py`) puts Android, computer and iPhone on GitHub's release page. The owner only approves it, on the phone if they like.

**Nobody waits for the iPhone.** Android, Windows and Linux go out first. The files for Macs and the iPhone are added by the same run, each as soon as its own tests have passed. Every test still has to pass before its app goes out.

## How a release goes
1. The version numbers and `ReleaseNotes.kt` are raised in a pull request, as always, and its tests pass ([BUILD.md](BUILD.md), "Tests on GitHub").
2. The same pull request empties the folder `release/` and puts the new pages there, each named like its tag: `v3.20.0.md`, `computer-1.18.0.md`, `iphone-1.15.0.md`. Only apps with a page are published.
   - The Android page says `APK_SHA256` and the iPhone page `IPA_SHA256` where the checksum goes; the workflow fills them in.
   - The pages these replace lie there too, in the short older layout (`v3.19.0.md` ...): a page of an older release changes that release.
3. The pull request is merged as soon as its job **"Ready to merge: Android, Windows and Linux have passed"** is green. The tests for Macs and the iPhone go on after the merge; do not push to that branch any more.
   The workflow starts by itself:
   - **What is published** checks the pages, checks that every test of Android, Windows and Linux has passed for exactly the files on main, and fetches the installers those tests made.
   - **Android, not signed yet** builds the APK and the Play Store bundle.
   - **Publish Android, Windows and Linux** waits for the owner: the GitHub app or website shows "Review deployments", then `release`, then Approve. After that it signs Android, publishes Android and computer (which is "latest" and also holds the APK and the bundle), compares the
     files on GitHub with its own, and changes the older pages.
   - **Add the Mac** and **Add the iPhone** wait, each on its own, until its tests have passed. Then the two `.dmg` go onto the computer's page, and the iPhone gets its page. Nobody is asked again: the one approval is for the whole release.
   Write the pages in `release/` as they are when everything is out. Until then the workflow itself puts "still being tested, it comes here soon" where a link would lead nowhere, and the links when the files are there.
4. When the Mac and the iPhone are out too: README.md, the website and the other steps after a release: the skill `lifora-release`.

Only the owner approves. A Claude session never does it for them, and says plainly what is waiting.

## Trying it
Actions, "Publish", Run workflow, with "Only try it" ticked: everything is made, signed with the real key and checked for the versions on main, and nothing is published. It asks for the approval too, because it uses the key.
A pull request that changes the pages or the workflow tries the pages, the Android build and the signing with a key made for the moment.

## When it stops
- **"not passed for exactly these files"**: main has changed since the tests ran. Start the named workflows by hand on main; when they are green, run Publish again, without "Only try it".
- **"Add the Mac" or "Add the iPhone" is red**: Android, Windows and Linux are out and stay out.
  - A test failed by chance: "Re-run failed jobs" in the run of the tests, and after that in this run.
  - A real fault in code only that app has: mend it in a pull request with the same version numbers, and start the named workflow by hand on main. When it is green, run Publish again, without "Only try it". It asks for the approval, and adds only what is missing.
  - A real fault in code the others have too: mend it and make a new version of all.
- **It stopped halfway**: "Re-run failed jobs". A release that is there is left alone, the others follow. Nothing is ever deleted.
- A waiting run ends by itself after 30 days, or press Reject.

## The key
- The key every Lifora for Android is signed with is the secret `LIFORA_SIGNING_KEY` of the environment `release`: two lines, the password and the key file in base64. GitHub shows it to nobody, not even the owner. The original stays
  with the owner; without it no update is possible.
- The environment gives it only to a job on `main`, and only after the owner's approval. Pull requests and copies of the repository never get it. That job runs no Gradle and no action, only `publish.py` and the tools of the machine:
  so no library that Lifora uses can read the key. The jobs that add the Mac and the iPhone start only after the approved one and never get the key.
- Installers are only taken from runs of this repository, never from a copy of it.
- Whoever gets into the owner's GitHub account can approve too: two-step login must be on.
- `KEY` in `publish.py` is the fingerprint of the key; a file signed with another one is refused.

Test versions (`test-...`) are not made this way yet. "Lifora Test", the app of its own that tries out Social Link, is: workflow "Lifora Test", with the same approval ([TOGETHER.md](TOGETHER.md)).
