#!/usr/bin/env python3
"""Publishes Android, computer and iPhone from GitHub, without anybody's computer (docs/PUBLISH.md). It goes in two halves, so that nobody waits for GitHub's few Macs:
first Android, Windows and Linux, then the files for Macs and the iPhone, each as soon as its own tests have passed. The workflow "Publish" runs its steps:

  publish.py plan                    what would be published, from the version numbers and the pages in release/; stops at a mistake
  publish.py ready                   in a pull request: waits until the tests of the first half have passed
  publish.py collect <what> <folder> the tests have passed for exactly these files (waits for those still running); fetches the installers they made
  publish.py sign <in> <out>         signs the APK and the bundle with Lifora's key, and checks them. The only step that sees the key
  publish.py release <what> <folder> puts the releases on GitHub (not in a trial), then changes the older pages

<what> is first, mac or iphone. It never deletes anything and never changes a file of a release that is there; it only adds the Mac's files to the computer's release.
"""
import base64, glob, hashlib, json, os, plistlib, re, shutil, subprocess, sys, tempfile, time, zipfile
import what

# every update must be signed with this key, or Android refuses it
KEY = "bfbfb36cda15b5fea99eee9ef61fc45fb98ae7949b652fcb545eab90d9313885"
TITLE = {"v": "Android", "computer-": "Computer", "iphone-": "iPhone"}
# where each file of the computer comes from: the part of what.py, what the workflow calls it, its end there, its end on the release page (docs/UPDATES.md: the apps look for these)
COMPUTER = [
    ("installer-windows", "lifora-windows", ".exe", "Windows.exe"), ("installer-windows", "lifora-windows", ".msi", "Windows.msi"),
    ("installer-linux", "lifora-linux", ".deb", "Linux.deb"), ("installer-linux", "lifora-linux", ".rpm", "Linux.rpm"),
    ("installer-mac-apple", "lifora-mac-apple", ".dmg", "Mac-Apple-chip.dmg"), ("installer-mac-intel", "lifora-mac-intel", ".dmg", "Mac-Intel.dmg"),
]
# what is published one after the other. The computer comes after Android: its page is the "latest" and also holds the newest Android
HALVES = {"first": ["v", "computer-"], "mac": ["mac"], "iphone": ["iphone-"]}
NAMES = {"v": "Android", "computer-": "Computer", "mac": "Computer, the files for Macs", "iphone-": "iPhone"}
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


def parts(piece):
    """The parts of the tests (what.py) that must have passed for it. Every part belongs to one piece."""
    workflow = {"v": "phone", "iphone-": "iphone"}.get(piece, "desktop")
    return [n for n, p in what.PARTS.items() if p["workflow"] == workflow and (workflow != "desktop" or ("-mac-" in n) == (piece == "mac"))]


def computer(mac, v):
    return [(part, artifact, end, f"Lifora-{v}-{name}") for part, artifact, end, name in COMPUTER if ("-mac-" in part) == mac]


def releases():
    out = []
    for page in range(1, 20):
        part = json.loads(run("gh", "api", f"repos/{REPO}/releases?per_page=100&page={page}", "--jq", "[.[] | select(.draft | not) | .tag_name]"))
        out += part
        if not part:
            return out
    return out


def online(tag):
    """name -> fingerprint of the files of a release"""
    return {a["name"]: a["digest"] for a in json.loads(run("gh", "api", f"repos/{REPO}/releases/tags/{tag}", "--jq", "[.assets[] | {name, digest}]"))}


def newest(kind, there):
    return max((number(split(t)[1]) for t in there if re.fullmatch(re.escape(kind) + r"\d+\.\d+\.\d+", t)), default=(0,))


def plan():
    """(what to publish, in the order of NAMES; tags of older releases whose page changes)"""
    now, there = versions(), releases()
    new, older = [], []
    for file in sorted(glob.glob("release/*.md")):
        tag = os.path.basename(file)[:-3]
        kind, v = split(tag)
        text = open(file, encoding="utf-8").read()
        if now[kind] == v:
            if tag in there:
                if kind == "computer-" and {c[3] for c in computer(True, v)} - set(online(tag)):
                    new.append("mac")
                else:
                    print(f"{tag} is published already and stays as it is", file=sys.stderr)
                continue
            if number(v) <= newest(kind, there):
                if kind == "iphone-":
                    print(f"{tag} was overtaken by a newer version while it waited", file=sys.stderr)
                    continue
                stop(f"{tag}: a newer version is published already")
            for word in {"v": ["APK_SHA256", f"Lifora-{v}.apk"], "iphone-": ["IPA_SHA256", f"Lifora-{v}-iPhone.ipa"], "computer-": [f"Lifora-{v}-{c[3]}" for c in COMPUTER]}[kind]:
                if word not in text:
                    stop(f"{file} does not say {word}")
            if kind != "iphone-" and "IPA_SHA256" in text:
                stop(f"{file} wants the checksum of the iPhone's file, which comes later: only the iPhone's page can say it")
            for picture in re.findall(rf"raw\.githubusercontent\.com/{REPO}/main/([^)\s\"]+)", text):
                if not os.path.exists(picture):
                    stop(f"{file} shows {picture}, which is not in the repository")
            new += [kind, "mac"] if kind == "computer-" else [kind]
        elif tag in there:
            older.append(tag)
        elif kind == "iphone-" and number(v) < number(now[kind]):
            print(f"{tag} is not out, its tests have not passed yet: its page stays as it is", file=sys.stderr)
        else:
            stop(f"{file}: there is no release {tag}, and the app's version is {now[kind]}")
    return [k for k in NAMES if k in new], older


def say_plan():
    new, older = plan()
    now = versions()
    kinds = list(NAMES) if TRIAL else new
    halves = [h for h, pieces in HALVES.items() if set(pieces) & set(kinds)]
    print(f"go={'true' if kinds else 'false'}")
    print(f"first={'true' if 'first' in halves else 'false'}")
    print(f"later={json.dumps([h for h in halves if h != 'first'])}")
    print(f"android={'true' if 'v' in kinds else 'false'}")
    # for a pull request, where the rest is only a trial
    print(f"release={'true' if set(new) & set(HALVES['first']) else 'false'}")
    line = lambda k: f"- {NAMES[k]} {now['computer-' if k == 'mac' else k]}\n"
    first, later = [[k for k in kinds if (k in HALVES["first"]) == yes] for yes in (True, False)]
    summary(f"## {'Trial: nothing is published' if TRIAL else 'To publish' if new else 'Nothing new to publish'}\n" + "".join(map(line, first))
            + ("\nAdded by this run, without asking again, as soon as its own tests have passed:\n" + "".join(map(line, later)) if later else "")
            + "".join(f"- shorter page for {t}\n" for t in older if new and not TRIAL))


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


def going(codes):
    """The parts that a run is at now, or will be, for the same files. A run that has not said its plan yet may be at all of them."""
    out = set()
    for w in sorted({what.PARTS[n]["workflow"] for n in codes}):
        for r in what.api(f"actions/workflows/{w}.yml/runs?per_page=50", '.workflow_runs[] | select(.status != "completed") | .id'):
            mine = {n for n in codes if what.PARTS[n]["workflow"] == w} - out
            if r not in PLANS or PLANS[r] is None:
                PLANS[r] = what.planned(r)
            if PLANS[r] is not None:
                mine = {n for n in mine if PLANS[r].get(n) == codes[n]}
                if mine:
                    over = {j["name"] for j in what.api(f"actions/runs/{r}/jobs?per_page=100", '.jobs[] | select(.status == "completed") | {name}')}
                    mine = {n for n in mine if what.PARTS[n]["job"] not in over}
            out |= mine
    return out


PLANS = {}


def wait(names, hours, grace=0):
    """part -> the run in which it passed for exactly these files. Waits for tests that still run, and [grace] minutes for runs that are only starting."""
    files, start, silent = what.tree("HEAD"), time.time(), 0
    codes, runs = {n: what.code(n, files) for n in names}, {}
    while True:
        left = {n: c for n, c in codes.items() if n not in runs}
        try:
            # asked before what has passed: a part that ends between the two questions is then seen as passed
            busy = going(left)
            runs |= {n: r for n, c in left.items() if (r := passed(n, c))}
            silent = 0
        except RuntimeError as e:
            # in hours of waiting GitHub does not answer now and then
            silent += 1
            if silent > 10:
                raise
            print("GitHub did not answer:", e, flush=True)
            time.sleep(120)
            continue
        missing = [n for n in names if n not in runs]
        dead = [n for n in missing if n not in busy]
        if not missing or dead and time.time() > start + grace * 60 or time.time() > start + hours * 3600:
            break
        print("waiting for:", ", ".join(missing), flush=True)
        # GitHub answers a workflow a thousand times an hour, for all runs together
        time.sleep(120)
    for n in names:
        print(f"{n:22} {what.link(runs[n]) if n in runs else 'NOT PASSED'}")
    if missing:
        flows = sorted({what.PARTS[n]["workflow"] for n in missing})
        stop(f"not passed for exactly these files: {', '.join(missing)}. " + ("Mend it and push" if os.environ.get("GITHUB_EVENT_NAME") == "pull_request" else
             f"Start by hand on main: {', '.join(f + '.yml' for f in flows)}; when green, run Publish again (docs/PUBLISH.md, \"When it stops\")"))
    return runs


def ready():
    pieces = [k for k in plan()[0] if k in HALVES["first"]]
    wait([n for k in pieces for n in parts(k)], 1.4, grace=5)
    summary("Android, Windows and Linux have passed every test. This can be merged: the tests for the Mac and the iPhone go on, and Publish adds their files when they have passed.")


def collect(half, folder):
    kinds = [k for k in (NAMES if TRIAL else plan()[0]) if k in HALVES[half]]
    now = versions()
    runs = wait([n for k in kinds for n in parts(k)], 5 if half != "first" else 0.5)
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

    for piece in ("computer-", "mac"):
        for part, artifact, end, name in computer(piece == "mac", now["computer-"]) if piece in kinds else []:
            fetch(part, artifact, end, name, now["computer-"])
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


def page(tag):
    """The text of a page as it can be now: with the checksums, and with a word instead of a link where a file is not out yet."""
    now, there = versions(), releases()
    text = open(f"release/{tag}.md", encoding="utf-8").read()
    at, files = f"https://github.com/{REPO}/releases", online(f"computer-{now['computer-']}") if f"computer-{now['computer-']}" in there else {}
    late = [f"{at}/download/computer-{now['computer-']}/{c[3]}" for c in computer(True, now["computer-"]) if c[3] not in files]
    if f"iphone-{now['iphone-']}" not in there and tag != f"iphone-{now['iphone-']}":
        late += [f"{at}/tag/iphone-{now['iphone-']}", f"{at}/download/iphone-{now['iphone-']}/Lifora-{now['iphone-']}-iPhone.ipa"]
    for url in late:
        text = re.sub(rf"\[([^\[\]]*)\]\({re.escape(url)}\)", r"\1 (still being tested, it comes here soon)", text)
    return text


def write_page(tag, sums):
    """Changes the page of a release that is out. The Mac and the iPhone can be added at the same moment: looked at again until nothing has changed."""
    before = None
    while (text := page(tag)) != before:
        before = text
        with open("page.md", "w", encoding="utf-8", newline="\n") as f:
            f.write(fill(tag, text, sums))
        run("gh", "release", "edit", tag, "--repo", REPO, "--notes-file", "page.md")


def fill(tag, text, sums):
    for word in ("APK_SHA256", "IPA_SHA256"):
        if word in text:
            text = text.replace(word, sums.get(word) or stop(f"release/{tag}.md wants the checksum of a file that is not published now"))
    return text


def release(half, folder):
    # asked again: another run may have published while this one waited
    new, older = plan()
    now = versions()
    kinds = [k for k in (NAMES if TRIAL else new) if k in HALVES[half]]
    at = lambda name: os.path.join(folder, name)
    files = {"v": [f"Lifora-{now['v']}.apk", f"Lifora-{now['v']}.aab"], "iphone-": [f"Lifora-{now['iphone-']}-iPhone.ipa"],
             "computer-": [c[3] for c in computer(False, now["computer-"])], "mac": [c[3] for c in computer(True, now["computer-"])]}
    # the computer's page is the "latest" one and also holds the newest Android; when Android is not published now, the files of its release
    files["computer-"] += files["v"]
    if "computer-" in kinds and "v" not in kinds:
        for f in files["v"]:
            run("gh", "release", "download", f"v{now['v']}", "--repo", REPO, "--pattern", f, "--dir", folder)
    sums = {word: sha(at(files[k][0])) for word, k in (("APK_SHA256", "v"), ("IPA_SHA256", "iphone-")) if os.path.isfile(at(files[k][0]))}
    missing = [f for k in kinds for f in files[k] if not os.path.isfile(at(f))]
    if missing:
        stop(f"missing: {', '.join(missing)}. Nothing was published")
    if TRIAL:
        return summary("Trial done: every file is here, signed and checked. Nothing was published.\n\n" + "".join(f"- `{sha(at(f))}` {f}\n" for k in kinds for f in files[k]))
    for k in kinds:
        tag = ("computer-" if k == "mac" else k) + now["computer-" if k == "mac" else k]
        if k == "mac":
            # one of the two can be there from a try that stopped halfway
            add = [f for f in files[k] if f not in online(tag)]
            run("gh", "release", "upload", tag, *map(at, add), "--repo", REPO)
        else:
            add = files[k]
            with open("page.md", "w", encoding="utf-8", newline="\n") as f:
                f.write(fill(tag, page(tag), sums))
            # gh keeps it a draft until all files are there
            run("gh", "release", "create", tag, *map(at, add), "--repo", REPO, "--target", os.environ["GITHUB_SHA"], "--title", f"{TITLE[k]} {now[k]}",
                "--notes-file", "page.md", f"--latest={'true' if k == 'computer-' else 'false'}")
        there = online(tag)
        if {f: there.get(f) for f in add} != {f: "sha256:" + sha(at(f)) for f in add} or k != "mac" and len(there) != len(add):
            stop(f"{tag}: the files on GitHub are not the ones made here: {there}")
        summary(f"- Published: [{NAMES[k]} {tag.split('-')[-1].lstrip('v')}](https://github.com/{REPO}/releases/tag/{tag})")
    there = releases()
    if half != "first":
        # the pages that said "still being tested", unless a newer version has replaced them by now; also when a try before this one stopped here
        for kind in ("v", "computer-"):
            tag = kind + now[kind]
            if tag in there and os.path.exists(f"release/{tag}.md") and newest(kind, there) == number(now[kind]):
                write_page(tag, {"APK_SHA256": online(f"v{now['v']}")[files["v"][0]].removeprefix("sha256:")})
    iphone = f"iphone-{now['iphone-']}"
    for tag in older:
        # the iPhone's older page changes only when the new one is out
        if half == ("iphone" if tag.startswith("iphone-") and os.path.exists(f"release/{iphone}.md") else "first") and (half == "first" or iphone in there):
            run("gh", "release", "edit", tag, "--repo", REPO, "--notes-file", f"release/{tag}.md")
            summary(f"- Older page changed: {tag}")


if __name__ == "__main__":
    a = sys.argv[1:]
    {"plan": say_plan, "ready": ready, "collect": collect, "sign": sign, "release": release}[a[0]](*a[1:])
