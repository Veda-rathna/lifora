#!/usr/bin/env python3
"""Publishes Android, computer and iPhone from GitHub, without anybody's computer (docs/PUBLISH.md). The workflow "Publish" runs its steps:

  publish.py plan              what would be published, from the version numbers and the pages in release/; stops at a mistake
  publish.py collect <folder>  the tests have passed for exactly these files; fetches the installers they made
  publish.py sign <in> <out>   signs the APK and the bundle with Lifora's key, and checks them. The only step that sees the key
  publish.py release <folder>  puts the releases on GitHub (not in a trial), then changes the older pages

It never deletes anything and never changes the files of a release that is there.
"""
import base64, glob, hashlib, json, os, plistlib, re, shutil, subprocess, sys, tempfile, zipfile
import what

# every update must be signed with this key, or Android refuses it
KEY = "bfbfb36cda15b5fea99eee9ef61fc45fb98ae7949b652fcb545eab90d9313885"
TITLE = {"v": "Android", "iphone-": "iPhone", "computer-": "Computer"}
WORKFLOW = {"v": "phone", "iphone-": "iphone", "computer-": "desktop"}
# where each file of the computer comes from: the part of what.py, what the workflow calls it, its end there, its end on the release page (docs/UPDATES.md: the apps look for these)
COMPUTER = [
    ("installer-windows", "lifora-windows", ".exe", "Windows.exe"), ("installer-windows", "lifora-windows", ".msi", "Windows.msi"),
    ("installer-linux", "lifora-linux", ".deb", "Linux.deb"), ("installer-linux", "lifora-linux", ".rpm", "Linux.rpm"),
    ("installer-mac-apple", "lifora-mac-apple", ".dmg", "Mac-Apple-chip.dmg"), ("installer-mac-intel", "lifora-mac-intel", ".dmg", "Mac-Intel.dmg"),
]
TRIAL = os.environ.get("TRIAL") == "true"
REPO = os.environ.get("GITHUB_REPOSITORY", "Veda-rathna/lifora")


def stop(why):
    sys.exit(f"::error::{why}")


def run(*a, **more):
    r = subprocess.run(a, capture_output=True, text=True, **more)
    if r.returncode:
        stop(f"{a[0]} {a[1]}: {(r.stderr or r.stdout).strip()}")
    return r.stdout


def find(pattern, file):
    m = re.search(pattern, open(file, encoding="utf-8").read(), re.M)
    return m[1] if m else stop(f"no version in {file}")


def versions():
    return {
        "v": find(r'^\s*versionName = "(\d+\.\d+\.\d+)"', "app/build.gradle.kts"),
        "iphone-": find(r'^\s*MARKETING_VERSION: "(\d+\.\d+\.\d+)"', "ios/xcode/project.yml"),
        "computer-": find(r'^val appVersion = "(\d+\.\d+\.\d+)"', "desktop/build.gradle.kts"),
    }


def number(v):
    return tuple(int(n) for n in v.split("."))


def split(tag):
    m = re.fullmatch(r"(v|iphone-|computer-)(\d+\.\d+\.\d+)", tag)
    return (m[1], m[2]) if m else stop(f"release/{tag}.md: a page is named like its tag, such as v3.20.0.md, computer-1.18.0.md or iphone-1.15.0.md")


def releases():
    out = []
    for page in range(1, 20):
        part = json.loads(run("gh", "api", f"repos/{REPO}/releases?per_page=100&page={page}", "--jq", "[.[] | select(.draft | not) | .tag_name]"))
        out += part
        if not part:
            return out
    return out


def plan():
    """(kinds to publish, tags whose page changes)"""
    now, there = versions(), releases()
    new, older = [], []
    for file in sorted(glob.glob("release/*.md")):
        tag = os.path.basename(file)[:-3]
        kind, v = split(tag)
        text = open(file, encoding="utf-8").read()
        if now[kind] == v:
            if tag in there:
                print(f"{tag} is published already and stays as it is", file=sys.stderr)
                continue
            newest = max((number(split(t)[1]) for t in there if re.fullmatch(re.escape(kind) + r"\d+\.\d+\.\d+", t)), default=(0,))
            if number(v) <= newest:
                stop(f"{tag}: a newer version is published already")
            for word in {"v": ["APK_SHA256", f"Lifora-{v}.apk"], "iphone-": ["IPA_SHA256", f"Lifora-{v}-iPhone.ipa"], "computer-": [f"Lifora-{v}-{c[3]}" for c in COMPUTER]}[kind]:
                if word not in text:
                    stop(f"{file} does not say {word}")
            for picture in re.findall(rf"raw\.githubusercontent\.com/{REPO}/main/([^)\s\"]+)", text):
                if not os.path.exists(picture):
                    stop(f"{file} shows {picture}, which is not in the repository")
            new.append(kind)
        elif tag in there:
            older.append(tag)
        else:
            stop(f"{file}: there is no release {tag}, and the app's version is {now[kind]}")
    # the computer comes last: its page is the "latest" and links to the others
    return [k for k in TITLE if k in new], older


def say_plan():
    new, older = plan()
    now = versions()
    kinds = list(TITLE) if TRIAL else new
    print(f"go={'true' if kinds else 'false'}")
    print(f"android={'true' if 'v' in kinds else 'false'}")
    summary(f"## {'Trial: nothing is published' if TRIAL else 'To publish' if new else 'Nothing new to publish'}\n"
            + "".join(f"- {TITLE[k]} {now[k]}\n" for k in kinds) + "".join(f"- shorter page for {t}\n" for t in older if new and not TRIAL))


def summary(text):
    print(text, file=sys.stderr)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write(text + "\n")


def sha(file):
    with open(file, "rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def passed(name, code):
    """The run of this repository in which the part passed for the same files. A copy of the repository (a fork) could also leave a file with that name: never taken."""
    a = what.api(f"actions/artifacts?name=passed-{name}-{code}&per_page=100",
                 ".artifacts[] | select((.expired | not) and .workflow_run.head_repository_id == .workflow_run.repository_id) | {run: .workflow_run.id}")
    return a[0]["run"] if a else None


def collect(folder):
    kinds = list(TITLE) if TRIAL else plan()[0]
    now, files = versions(), what.tree("HEAD")
    names = [n for n, p in what.PARTS.items() if p["workflow"] in [WORKFLOW[k] for k in kinds]]
    runs = {n: passed(n, what.code(n, files)) for n in names}
    for n in names:
        print(f"{n:22} {what.link(runs[n]) if runs[n] else 'NOT PASSED'}")
    missing = [n for n in names if not runs[n]]
    if missing:
        flows = sorted({what.PARTS[n]["workflow"] for n in missing})
        stop(f"not passed for exactly these files: {', '.join(missing)}. Start by hand on main: {', '.join(f + '.yml' for f in flows)}; when green, run Publish again")
    os.makedirs(folder, exist_ok=True)
    got = {}

    def fetch(part, artifact, end, name, v):
        if artifact not in got:
            got[artifact] = tempfile.mkdtemp()
            run("gh", "run", "download", str(runs[part]), "--repo", REPO, "--name", artifact, "--dir", got[artifact])
        found = [f for f in glob.glob(got[artifact] + "/**", recursive=True) if f.endswith(end)]
        if len(found) != 1:
            stop(f"expected one {end} in {artifact}, found {len(found)}")
        inside = re.search(r"\d+\.\d+\.\d+", os.path.basename(found[0]))
        if (inside[0] if inside else ipa_version(found[0]) if end == ".ipa" else None) != v:
            stop(f"{os.path.basename(found[0])} is not version {v}")
        shutil.copyfile(found[0], os.path.join(folder, name))

    if "computer-" in kinds:
        for part, artifact, end, name in COMPUTER:
            fetch(part, artifact, end, f"Lifora-{now['computer-']}-{name}", now["computer-"])
    if "iphone-" in kinds:
        fetch("file", "Lifora-iPhone", ".ipa", f"Lifora-{now['iphone-']}-iPhone.ipa", now["iphone-"])
    summary("All tests have passed for exactly these files.\n\n| File | SHA-256 |\n| :-- | :-- |\n"
            + "".join(f"| {f} | `{sha(os.path.join(folder, f))}` |\n" for f in sorted(os.listdir(folder))))


def ipa_version(file):
    with zipfile.ZipFile(file) as z:
        return plistlib.loads(z.read("Payload/Lifora.app/Info.plist"))["CFBundleShortVersionString"]


def tool(name):
    folders = glob.glob(os.path.join(os.environ["ANDROID_HOME"], "build-tools", "*", ""))
    stable = [f for f in folders if re.fullmatch(r"\d+\.\d+\.\d+", f.split(os.sep)[-2])]
    return max(stable, key=lambda f: number(f.split(os.sep)[-2])) + name


def sign(src, out):
    """SIGNING_KEY holds two lines: the password, and the key file in base64. The programs read the password from the environment, so it stands in no command."""
    lines = os.environ.pop("SIGNING_KEY", "").split()
    if len(lines) != 2:
        stop("the secret LIFORA_SIGNING_KEY is missing, or is not the two lines it should be (docs/PUBLISH.md)")
    os.environ["SIGNING_PASSWORD"] = lines[0]
    want = os.environ.get("EXPECT_KEY") or KEY
    v, code = versions()["v"], find(r"^\s*versionCode = (\d+)", "app/build.gradle.kts")
    os.makedirs(out, exist_ok=True)
    apk, aab = os.path.join(out, f"Lifora-{v}.apk"), os.path.join(out, f"Lifora-{v}.aab")
    with tempfile.TemporaryDirectory() as t:
        store = os.path.join(t, "key")
        with open(os.open(store, os.O_WRONLY | os.O_CREAT, 0o600), "wb") as f:
            f.write(base64.b64decode(lines[1], validate=True))
        # signed the same way as every version before: with scheme 2 only
        run(tool("apksigner"), "sign", "--ks", store, "--ks-key-alias", "lifora", "--ks-pass", "env:SIGNING_PASSWORD",
            "--v1-signing-enabled", "false", "--v3-signing-enabled", "false", "--out", apk, os.path.join(src, "app-release-unsigned.apk"))
        # keytool and jarsigner say their warnings on the ordinary output, never the password
        run("jarsigner", "-keystore", store, "-storepass:env", "SIGNING_PASSWORD", "-sigalg", "SHA256withRSA", "-digestalg", "SHA-256", "-signedjar", aab, os.path.join(src, "app-play.aab"), "lifora")
    seen = re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", run(tool("apksigner"), "verify", "--print-certs", apk))
    if seen != [want]:
        stop(f"the APK is not signed with Lifora's key: {seen}")
    if "jar verified" not in run("jarsigner", "-verify", aab):
        stop("the bundle is not signed")
    if want.upper() not in run("keytool", "-printcert", "-jarfile", aab).replace(":", ""):
        stop("the bundle is not signed with Lifora's key")
    run(tool("zipalign"), "-c", "-P", "16", "4", apk)
    about = run(tool("aapt2"), "dump", "badging", apk)
    if f"package: name='com.lifora.app' versionCode='{code}' versionName='{v}'" not in about or "application-debuggable" in about:
        stop(f"the APK is not Lifora {v} ({code}): {about.splitlines()[0]}")
    for f in (apk, aab):
        print(sha(f), os.path.basename(f))


def release(folder):
    # asked again: another run may have published while this one waited for its approval
    new, older = plan()
    now = versions()
    kinds = list(TITLE) if TRIAL else new
    at = lambda name: os.path.join(folder, name)
    files = {"v": [f"Lifora-{now['v']}.apk", f"Lifora-{now['v']}.aab"], "iphone-": [f"Lifora-{now['iphone-']}-iPhone.ipa"], "computer-": [f"Lifora-{now['computer-']}-{c[3]}" for c in COMPUTER]}
    # the computer's page is the "latest" one and also holds the newest Android; when Android is not published now, the files of its release
    files["computer-"] += files["v"]
    if "computer-" in kinds and "v" not in kinds:
        for f in files["v"]:
            run("gh", "release", "download", f"v{now['v']}", "--repo", REPO, "--pattern", f, "--dir", folder)
    missing = [f for k in kinds for f in files[k] if not os.path.isfile(at(f))]
    if missing:
        stop(f"missing: {', '.join(missing)}. Nothing was published")
    if TRIAL:
        return summary("Trial done: every file is here, signed and checked. Nothing was published.\n\n" + "".join(f"- `{sha(at(f))}` {f}\n" for k in kinds for f in files[k]))
    for k in kinds:
        tag = k + now[k]
        text = open(f"release/{tag}.md", encoding="utf-8").read()
        for word, k2 in (("APK_SHA256", "v"), ("IPA_SHA256", "iphone-")):
            if word in text:
                if not os.path.isfile(at(files[k2][0])):
                    stop(f"release/{tag}.md wants the checksum of a file that is not published now")
                text = text.replace(word, sha(at(files[k2][0])))
        with open("page.md", "w", encoding="utf-8", newline="\n") as f:
            f.write(text)
        # gh keeps it a draft until all files are there
        run("gh", "release", "create", tag, *[at(f) for f in files[k]], "--repo", REPO, "--target", os.environ["GITHUB_SHA"], "--title", f"{TITLE[k]} {now[k]}",
            "--notes-file", "page.md", f"--latest={'true' if k == 'computer-' else 'false'}")
        online = {a["name"]: a["digest"] for a in json.loads(run("gh", "api", f"repos/{REPO}/releases/tags/{tag}", "--jq", "[.assets[] | {name, digest}]"))}
        if online != {f: "sha256:" + sha(at(f)) for f in files[k]}:
            stop(f"{tag}: the files on GitHub are not the ones made here: {online}")
        summary(f"- Published: [{TITLE[k]} {now[k]}](https://github.com/{REPO}/releases/tag/{tag})")
    for tag in older:
        run("gh", "release", "edit", tag, "--repo", REPO, "--notes-file", f"release/{tag}.md")
        summary(f"- Older page changed: {tag}")


if __name__ == "__main__":
    a = sys.argv[1:]
    {"plan": say_plan, "collect": collect, "sign": sign, "release": release}[a[0]](*a[1:])
