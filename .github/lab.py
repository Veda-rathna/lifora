#!/usr/bin/env python3
"""The last steps of the workflow "Lifora Test" (lab.yml), with the parts of publish.py:

  lab.py sign <apk> <out>         signs the APK of the test version and checks that it is not the real app. The only step that sees the key
  lab.py release <made> <files>   puts the page on GitHub, marked as a test

The tag must begin with none of those Lifora looks for when it asks for a new version (v, computer-, iphone-, test-): this version is never offered as an update, also not to people who
switched on "Test versions" (shared/src/main/java/com/lifora/app/data/Releases.kt).
"""
import base64, glob, json, os, re, shutil, sys, tempfile
from publish import KEY, REPO, run, sha, stop, summary, tool, versions

TAG = "social-link-test-"
COMPUTER = ["Windows.zip", "Mac-Apple-chip.zip", "Mac-Intel.zip", "Linux.tar.gz"]


def sign(src, out):
    lines = os.environ.pop("SIGNING_KEY", "").split()
    if len(lines) != 2:
        stop("the secret LIFORA_SIGNING_KEY is missing, or is not the two lines it should be (docs/PUBLISH.md)")
    os.environ["SIGNING_PASSWORD"] = lines[0]
    want = os.environ.get("EXPECT_KEY") or KEY
    os.makedirs(out, exist_ok=True)
    apk = os.path.join(out, f"Lifora-Test-{versions()['v']}.apk")
    with tempfile.TemporaryDirectory() as t:
        store = os.path.join(t, "key")
        with open(os.open(store, os.O_WRONLY | os.O_CREAT, 0o600), "wb") as f:
            f.write(base64.b64decode(lines[1], validate=True))
        run(tool("apksigner"), "sign", "--ks", store, "--ks-key-alias", "lifora", "--ks-pass", "env:SIGNING_PASSWORD",
            "--v1-signing-enabled", "false", "--v3-signing-enabled", "false", "--out", apk, src)
    if re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", run(tool("apksigner"), "verify", "--print-certs", apk)) != [want]:
        stop("the APK is not signed with the right key")
    about = run(tool("aapt2"), "dump", "badging", apk)
    if "package: name='com.lifora.app.lab'" not in about or "application-debuggable" in about:
        stop(f"this is not the test version: {about.splitlines()[0]}")
    print(sha(apk), os.path.basename(apk))


def release(made, files):
    now = versions()
    for end in COMPUTER:
        shutil.copyfile(f"{made}/lab-computer-{end.split('.')[0]}/computer-{end}", f"{files}/Lifora-Test-{now['computer-']}-{end}")
    shutil.copyfile(f"{made}/lab-iphone/iphone.ipa", f"{files}/Lifora-Test-{now['iphone-']}-iPhone.ipa")
    names = sorted(os.listdir(files))
    if len(names) != 6:
        stop(f"expected six files: {names}")
    with open(os.path.join(os.path.dirname(__file__), "lab.md"), encoding="utf-8") as f:
        text = f.read().replace("ANDROID", now["v"]).replace("COMPUTER", now["computer-"]).replace("IPHONE", now["iphone-"])
    text += "".join(f"| `{n}` | `{sha(os.path.join(files, n))}` |\n" for n in names)
    with open("page.md", "w", encoding="utf-8", newline="\n") as f:
        f.write(text)
    there = []
    for page in range(1, 20):
        part = json.loads(run("gh", "api", f"repos/{REPO}/releases?per_page=100&page={page}", "--jq", "[.[].tag_name]"))
        there += part
        if not part:
            break
    tag = TAG + str(max([int(t[len(TAG):]) for t in there if re.fullmatch(re.escape(TAG) + r"\d+", t)], default=0) + 1)
    run("gh", "release", "create", tag, *[os.path.join(files, n) for n in names], "--repo", REPO, "--target", os.environ["GITHUB_SHA"],
        "--title", f"Lifora Test {tag[len(TAG):]}: together with Social Link (test)", "--notes-file", "page.md", "--prerelease", "--latest=false")
    summary(f"Published: https://github.com/{REPO}/releases/tag/{tag}")


if __name__ == "__main__":
    a = sys.argv[1:]
    {"sign": sign, "release": release}[a[0]](*a[1:])
