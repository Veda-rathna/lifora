#!/usr/bin/env python3
"""Says which parts of the tests a change needs, so that nothing is tested twice and GitHub's few Macs only do what is needed (docs/BUILD.md, "Tests on GitHub").

  what.py plan iphone|desktop|phone     at the start of a workflow: the parts to run, for $GITHUB_OUTPUT
  what.py result iphone|desktop|phone   at its end: every part the change needs has passed, here or in an earlier run of the same files
  what.py show [base]                   on your own computer: what a pull request with these changes would run, as a draft and when ready

A part that passed leaves an empty artifact "passed-<part>-<code>". <code> stands for the files the part is made of, so after a fix only the parts with changed files
run again. A part that is still running for the same files in the run before is left to it.
"""
import fnmatch, hashlib, io, json, os, subprocess, sys, time, zipfile

ALL = ["gradle/", "build.gradle.kts", "settings.gradle.kts", "gradle.properties", "shared/"]
IPHONE = ALL + ["!shared/src/jvm/", "phone/", "ios/"]
COMPUTER = ALL + ["desktop/"]
# the code only the iPhone has
IPHONE_CODE = ["ios/", "!ios/src/test/", ".github/iphone/"]
SYSTEMS = {
    "linux": {"os": "ubuntu-22.04", "tasks": "packageDeb packageRpm"},
    "windows": {"os": "windows-latest", "tasks": "packageMsi packageSetup"},
    "mac-apple": {"os": "macos-latest", "tasks": "packageDmg", "arch": "arm64"},
    "mac-intel": {"os": "macos-26-intel", "tasks": "packageDmg", "arch": "x86_64"},
}
SCRIPTS = {"linux": "linux", "windows": "windows", "mac-apple": "mac", "mac-intel": "mac"}


def part(workflow, job, files, when, **more):
    return dict(workflow=workflow, job=job, files=files + [f".github/workflows/{workflow}.yml"], when=when, **more)


# when: "always", also for a draft | "ready", once the pull request is ready | "own", ready and the app's own code or build changed (the part's "own", or OWN below). A new
# version number means a release: then all parts of that app run. Files: a folder ends with /, ! leaves out. The names of the jobs are the names in the workflows.
PARTS = {
    "phone-tests": part("phone", "Android", ALL + ["phone/", "app/"], "always"),
    "iphone-code": part("phone", "The iPhone's code", IPHONE + ["!ios/xcode/", "app/src/test/"], "always"),
    "rules": part("iphone", "Rules on an iPhone", IPHONE + ["!ios/xcode/", "app/src/test/"], "ready"),
    # the walks are the slowest: for common code the iPhone's compiler and its rules are enough until a release
    "walk-pages": part("iphone", "Pages on an iPhone (pages)", IPHONE + ["!ios/src/test/", "app/src/main/res/font/", ".github/iphone/", "!.github/iphone/ipa.sh"], "own", own=IPHONE_CODE),
    "walk-rest": part("iphone", "Pages on an iPhone (rest)", IPHONE + ["!ios/src/test/", "app/src/main/res/font/", ".github/iphone/", "!.github/iphone/ipa.sh"], "own", own=IPHONE_CODE),
    "file": part("iphone", "File to install", IPHONE + ["!ios/src/test/", "!ios/xcode/UITests/", "app/src/main/res/font/", ".github/iphone/ipa.sh"], "own"),
}
for s in SYSTEMS:
    when = "always" if s == "linux" else "own"
    # the Intel Mac needs more than half an hour for the tests; the other Mac runs the same ones. Macs are few, so the tests are not split there
    # ShapesTest and LooksTest read the code of all apps
    for half in {"linux": ("pages", "rest"), "windows": ("pages", "rest"), "mac-apple": ("all",)}.get(s, ()):
        PARTS[f"tests-{s}-{half}"] = part("desktop", f"Tests ({s}, {half})", COMPUTER + ["!desktop/installer/", "app/src/main/java/", "phone/src/main/java/", "ios/src/main/kotlin/"], when,
                                          row={"os": SYSTEMS[s]["os"], "name": s, "half": half})
    others = [f"!.github/desktop/{o}*" for o in sorted(set(SCRIPTS.values()) - {SCRIPTS[s]})]
    PARTS[f"installer-{s}"] = part("desktop", f"Installer ({s})", COMPUTER + ["!desktop/src/test/", ".github/desktop/"] + others, when, row={"name": s, **SYSTEMS[s]})

# what "own" means, and where the version stands
OWN = {"iphone": ["ios/xcode/", "!ios/xcode/UITests/", "ios/build.gradle.kts", "ios/kit/", ".github/iphone/ipa.sh"], "desktop": ["desktop/", ".github/desktop/"], "phone": []}
OWN_ALWAYS = ["gradle/", "build.gradle.kts", "settings.gradle.kts", "gradle.properties"]
VERSION = {"phone": ("app/build.gradle.kts", ("versionName",)), "iphone": ("ios/xcode/project.yml", ("MARKETING_VERSION", "CURRENT_PROJECT_VERSION")), "desktop": ("desktop/build.gradle.kts", ("val appVersion",))}


def git(*a):
    return subprocess.run(["git", *a], check=True, capture_output=True, text=True).stdout


def of(files, path):
    """Whether [path] is one of [files]; the last line that fits decides."""
    yes = False
    for f in files:
        no = f.startswith("!")
        f = f.lstrip("!")
        if path.startswith(f) if f.endswith("/") else fnmatch.fnmatchcase(path, f):
            yes = not no
    return yes


def tree(commit):
    """path -> what is in it"""
    out = {}
    for line in git("ls-tree", "-r", "-z", commit).split("\0"):
        if line:
            what, path = line.split("\t", 1)
            out[path] = what
    return out


def code(name, files):
    lines = "\n".join(f"{w} {p}" for p, w in sorted(files.items()) if of(PARTS[name]["files"], p))
    return hashlib.sha256(lines.encode()).hexdigest()[:20]


def needed(workflow, event, draft, base, head):
    """The parts this change needs, whether or not they have passed."""
    names = [n for n, p in PARTS.items() if p["workflow"] == workflow]
    if event != "pull_request":
        return names
    changed = [p for p in git("diff", "--name-only", "--no-renames", "-z", base, head).split("\0") if p]
    release = False
    if workflow in VERSION:
        file, words = VERSION[workflow]
        release = any(l.startswith("+") and any(w in l for w in words) for l in git("diff", base, head, "--", file).splitlines())
    own = lambda n: any(of(PARTS[n].get("own", OWN[workflow]) + OWN_ALWAYS + [f".github/workflows/{workflow}.yml"], p) for p in changed)
    out = []
    for n in names:
        when = PARTS[n]["when"]
        allowed = when == "always" or (not draft and (when == "ready" or own(n)))
        # a release needs every part, also one whose files an earlier change touched; what has passed for them is not run again
        if release or allowed and any(of(PARTS[n]["files"], p) for p in changed):
            out.append(n)
    return out


def api(path, jq):
    r = subprocess.run(["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/{path}", "--jq", jq], capture_output=True, text=True)
    if r.returncode:
        raise RuntimeError(r.stderr.strip() or r.stdout.strip())
    return [json.loads(l) for l in r.stdout.splitlines() if l.strip()]


def passed(name, c, only=None):
    """The run in which this part passed with the same files, or None. With [only]: that run or None, also when another one passed after it."""
    a = api(f"actions/artifacts?name=passed-{name}-{c}&per_page=10", ".artifacts[] | select(.expired | not) | {run: .workflow_run.id}")
    runs = [x["run"] for x in a if only in (None, x["run"])]
    return runs[0] if runs else None


def planned(run):
    """part -> code, as the plan of that run said; it keeps it in the artifact "plan". None when there is none yet."""
    for a in api(f"actions/runs/{run}/artifacts?name=plan", ".artifacts[].id"):
        r = subprocess.run(["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/actions/artifacts/{a}/zip"], capture_output=True)
        if r.returncode == 0:
            return json.loads(zipfile.ZipFile(io.BytesIO(r.stdout)).read("plan.json"))
    return None


def running(workflow, names, codes):
    """part -> the earlier run of this pull request that is at it now, with the same files."""
    out = {}
    me = int(os.environ["GITHUB_RUN_ID"])
    branch = os.environ["GITHUB_HEAD_REF"]
    runs = api(f"actions/workflows/{workflow}.yml/runs?event=pull_request&branch={branch}&per_page=10", '.workflow_runs[] | select(.status != "completed") | .id')
    for r in runs:
        if r >= me:
            continue
        theirs = planned(r)
        if not theirs:
            continue
        jobs = {j["name"]: j for j in api(f"actions/runs/{r}/jobs?per_page=50", ".jobs[] | {name, status}")}
        for n in names:
            # the walks only appear when the app is built
            j = jobs.get(PARTS[n]["job"]) or (jobs.get("Build for the walks") if n.startswith("walk-") else None)
            if n not in out and j and j["status"] != "completed" and theirs.get(n) == codes[n]:
                out[n] = r
    return out


def newer(workflow):
    if os.environ["GITHUB_EVENT_NAME"] != "pull_request":
        return False
    runs = api(f"actions/workflows/{workflow}.yml/runs?event=pull_request&branch={os.environ['GITHUB_HEAD_REF']}&per_page=10", ".workflow_runs[].id")
    return any(r > int(os.environ["GITHUB_RUN_ID"]) for r in runs)


def look(workflow):
    event = os.environ["GITHUB_EVENT_NAME"]
    draft = os.environ.get("DRAFT") == "true"
    files = tree("HEAD")
    names = needed(workflow, event, draft, "HEAD^1", "HEAD")
    return event, names, {n: code(n, files) for n in names}


def link(run):
    return f"https://github.com/{os.environ['GITHUB_REPOSITORY']}/actions/runs/{run}"


def plan(workflow):
    if workflow == "iphone" and os.environ.get("ISLAND", "") not in ("", "0"):
        print('parts={}\nwalks=[{"walk": "island"}]')
        return
    event, names, codes = look(workflow)
    done, busy = {}, {}
    # started by hand: everything, also what has passed
    if event == "pull_request":
        done = {n: r for n in names if (r := passed(n, codes[n]))}
        busy = running(workflow, [n for n in names if n not in done], codes)
    run = [n for n in names if n not in done and n not in busy]
    for n in PARTS:
        if PARTS[n]["workflow"] == workflow:
            say = "runs" if n in run else f"passed with the same files: {link(done[n])}" if n in done else f"still running with the same files: {link(busy[n])}" if n in busy else "not needed"
            print(f"{n:22} {say}", file=sys.stderr)
    rows = lambda start: json.dumps([{"part": n, "code": codes[n], **PARTS[n].get("row", {"walk": n.removeprefix("walk-")})} for n in run if n.startswith(start)])
    with open("plan.json", "w") as f:
        json.dump({n: codes[n] for n in run}, f)
    print(f"parts={json.dumps({n: codes[n] for n in run})}")
    if workflow == "iphone":
        print(f"walks={rows('walk-')}")
    if workflow == "desktop":
        print(f"tests={rows('tests-')}")
        print(f"installers={rows('installer-')}")


def result(workflow):
    _, names, codes = look(workflow)
    me = int(os.environ["GITHUB_RUN_ID"])
    until = time.time() + 75 * 60
    while True:
        done = {n: passed(n, codes[n], None if os.environ["GITHUB_EVENT_NAME"] == "pull_request" else me) for n in names}
        missing = [n for n in names if not done[n]]
        busy = running(workflow, missing, codes) if missing and os.environ["GITHUB_EVENT_NAME"] == "pull_request" else {}
        if not busy or time.time() > until:
            break
        print("waiting for the run before:", ", ".join(busy), flush=True)
        time.sleep(60)
    if missing and newer(workflow):
        # its parts were stopped for the new files; the newer run has the answer
        return print("replaced by a newer run of this pull request")
    lines = [f"{'FAILED ' if n in missing else 'passed '} {n:22} {'' if n in missing else 'in this run' if done[n] == me else link(done[n])}" for n in names]
    print("\n".join(lines) or "this change needs none of these tests")
    if missing:
        sys.exit(f"::error::not passed: {', '.join(missing)}")


def show(base):
    base = git("merge-base", base, "HEAD").strip()
    for w in ("phone", "desktop", "iphone"):
        for draft in (True, False):
            print(f"{w:8} {'draft' if draft else 'ready':6}", ", ".join(needed(w, "pull_request", draft, base, "HEAD")) or "nothing")


if __name__ == "__main__":
    what, arg = sys.argv[1], (sys.argv[2:] or ["origin/main"])[0]
    {"plan": plan, "result": result, "show": show}[what](arg)
