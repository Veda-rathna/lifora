#!/usr/bin/env python3
"""Runs only the tests of what is being changed and prints only what went wrong. For use while working:
all tests still run before every commit and merge (CLAUDE.md).

  tools/quick-check/run.py                      the tests of everything changed since main
  tools/quick-check/run.py money calendar       every form, tab and box of these pages, on the phone and the computer
  tools/quick-check/run.py MoneyTalkTest        tests by name, with or without a page beside them
  tools/quick-check/run.py --dry                only says what it would run

It answers with one "PASSED" line, or with each failure and its reason. The whole output of Gradle is in build/quick-check.log.
"""
import hashlib, os, re, shutil, subprocess, sys, time, urllib.request, zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LOG = ROOT / "build/quick-check.log"
# module -> its tests, the task that runs them, where the results land
MODULES = {
    "phone": (ROOT / "app/src/test/java", ":app:testDebugUnitTest", ROOT / "app/build/test-results/testDebugUnitTest"),
    "computer": (ROOT / "desktop/src/test/java", ":desktop:test", ROOT / "desktop/build/test-results/test"),
}
# page -> words that find it among the names in both EveryPageTests (LIFORA_PAGES)
PAGES = {
    "home": "home", "calendar": "calendar", "tasks": "tasks", "money": "money,account,group", "assets": "asset,vehicles", "renewals": "renewals",
    "habits": "habits", "goals": "goals", "focus": "focus", "progress": "progress", "settings": "settings", "notifications": "notifications",
    "add": "add", "search": "search", "voice": "voice", "locked": "locked",
}
# folder under ui/ -> its pages; a folder that is not here is shared by all pages
FOLDERS = {
    "home": ["home"], "calendar": ["calendar"], "tasks": ["tasks"], "money": ["money"], "assets": ["assets", "renewals"],
    "track": ["habits", "goals", "focus", "progress"], "settings": ["settings"], "notifications": ["notifications"], "add": ["add"], "voice": ["voice"],
}
EVERY = "EveryPageTest"
# one usual size of each, for a part that all pages share
USUAL = {"phone": "a usual phone", "computer": "usualWindow"}
CODE = re.compile(r"^(app|desktop|shared|phone)/src/main/.*?/com/lifora/app/(.+)\.kt$")
NAMES = re.compile(r"^(?:internal |private |data |sealed |enum |abstract |open |inline |suspend |const )*(?:fun|class|object|interface|val|var) (?:<[^>]+> )?(?:[A-Za-z.]+\.)?([A-Za-z]\w{4,})", re.M)


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True, check=True).stdout


def changed():
    """Files changed since the branch left main, committed or not."""
    base = "HEAD"
    for main in ("origin/main", "main"):
        try: base = git("merge-base", "HEAD", main).strip(); break
        except subprocess.CalledProcessError: pass
    names = git("diff", "--name-only", "--no-renames", base).splitlines() + git("ls-files", "--others", "--exclude-standard").splitlines()
    return sorted(set(names))


class Plan:
    def __init__(self):
        self.tests = {m: {} for m in MODULES}   # module -> class name -> path of its file
        self.pages, self.shared, self.iphone, self.full = set(), [], False, []
        self.all = {m: {f.stem: f for f in sorted(src.rglob("*Test.kt"))} for m, (src, _, _) in MODULES.items()}
        self.text = {f: f.read_text() for tests in self.all.values() for f in tests.values()}

    def add(self, name, modules=MODULES):
        found = False
        for m in modules:
            if name in self.all[m]: self.tests[m][name] = self.all[m][name]; found = True
        return found

    def folder(self, name, modules):
        for m in modules:
            for stem, f in self.all[m].items():
                if name in f.relative_to(MODULES[m][0]).parts[:-1]: self.tests[m][stem] = f

    def page(self, name, modules=MODULES):
        self.pages.add(name); self.add(EVERY, modules)

    def file(self, path):
        if path.startswith("ios/") and path.endswith((".kt", ".kts")): self.iphone = True
        elif path.endswith((".gradle.kts", ".toml", "gradle.properties")) or path.startswith("gradle/"): self.full.append(path)
        for m, (src, _, _) in MODULES.items():
            if path.startswith(str(src.relative_to(ROOT))) and path.endswith(".kt"):
                stem = Path(path).stem
                # a helper of the tests: those that use it
                if not self.add(stem, [m]) and (ROOT / path).exists(): self.users(ROOT / path, [m])
        hit = CODE.match(path)
        if not hit: return
        modules = {"app": ["phone"], "phone": ["phone"], "desktop": ["computer"], "shared": list(MODULES)}[hit[1]]
        top, *rest = hit[2].split("/")
        if top == "ui" and len(rest) > 1:
            for p in FOLDERS.get(rest[0], []): self.page(p, modules)
            if rest[0] not in FOLDERS: self.shared.append(path); self.add(EVERY, modules)
            self.folder(rest[0], modules)
        elif top in ("domain", "core", "model"):
            # the rules lean on each other, and all of their tests together take seconds
            self.folder("domain", modules); self.folder("core", modules)
        else: self.folder(top, modules)
        if (ROOT / path).exists() and top not in ("domain", "core", "model"): self.users(ROOT / path, modules)

    def users(self, file, modules):
        """Tests that name something this file declares."""
        names = set(NAMES.findall(file.read_text())) | {file.stem}
        for m in modules:
            for stem, f in self.all[m].items():
                if stem != EVERY and names & set(re.findall(r"\w+", self.text[f])): self.tests[m][stem] = f

    def filters(self, module):
        out = []
        for stem, f in sorted(self.tests[module].items()):
            name = ".".join(f.relative_to(MODULES[module][0]).with_suffix("").parts)
            # the slow one: all sizes of the changed pages, or all pages in the usual size
            out.append(name + "." + USUAL[module] if stem == EVERY and self.shared else name)
        return out


def sdk():
    """A new cloud container has no Android SDK. Installs it once, outside the repository."""
    props = ROOT / "local.properties"
    if props.exists() or os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT"): return
    home = Path.home() / "android-sdk"
    if not (home / "ready").exists():
        if not sys.platform.startswith("linux"): sys.exit("No Android SDK: see docs/BUILD.md, \"Needs\"")
        print("Installing the Android SDK (once)", flush=True)
        shutil.rmtree(home / "cmdline-tools", ignore_errors=True); home.mkdir(exist_ok=True)
        pack = home / "tools.zip"
        urllib.request.urlretrieve("https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip", pack)
        if hashlib.sha256(pack.read_bytes()).hexdigest() != "c71a5ad028f8cd0ed744b0876beb0007f93d082a7ba3e215685bb2b6420da9d3": sys.exit("The Android SDK download is not the expected file")
        with zipfile.ZipFile(pack) as z: z.extractall(home / "cmdline-tools")
        (home / "cmdline-tools/cmdline-tools").rename(home / "cmdline-tools/latest"); pack.unlink()
        for f in (home / "cmdline-tools/latest/bin").iterdir(): f.chmod(0o755)   # a zip opened by Python loses this
        run = [str(home / "cmdline-tools/latest/bin/sdkmanager")]
        done = subprocess.run(run + ["--licenses"], input="y\n" * 50, capture_output=True, text=True)
        done = subprocess.run(run + ["platforms;android-36", "build-tools;35.0.0", "platform-tools"], input="y\n" * 50, capture_output=True, text=True)
        if done.returncode: sys.exit("The Android SDK could not be installed:\n" + (done.stdout + done.stderr)[-1500:])
        (home / "ready").touch()
    props.write_text(f"sdk.dir={home}\n")


def short(text, lines=20, chars=2400):
    rows = text.strip().splitlines()
    out = "\n".join(r[:300] for r in rows[:lines])[:chars]
    return out + (f"\n... {len(rows) - lines} more lines in the log or the test's result file" if len(rows) > lines else "")


def results(folder, wanted):
    """How many tests ran, what failed (class and reason: names), and which of the wanted classes left no result."""
    ran, bad, seen = 0, {}, set()
    for f in sorted(folder.glob("*.xml")):
        for case in ET.parse(f).getroot().iter("testcase"):
            cls = case.get("classname"); seen.add(cls)
            if case.find("skipped") is not None: continue
            ran += 1
            for wrong in [*case.findall("failure"), *case.findall("error")]:
                stack = wrong.text or ""
                where = next((l.strip() for l in stack.splitlines() if l.strip().startswith("at com.lifora")), "")
                # the same fault in several sizes is told once
                bad.setdefault((cls.rsplit(".", 1)[-1], f"{short(wrong.get('message') or stack)}\n  {where}"), []).append(case.get("name"))
    return ran, bad, [w for w in wanted if w not in seen]


def main():
    args = sys.argv[1:]
    dry = "--dry" in args
    words = [a for a in args if a != "--dry"]
    if any(w.startswith("-") for w in words): print(__doc__); return 0 if set(words) <= {"-h", "--help"} else 2
    plan = Plan()
    for w in words:
        if w.lower() in PAGES:
            plan.page(w.lower())
            for folder, pages in FOLDERS.items():
                if w.lower() in pages: plan.folder(folder, MODULES)
        elif not plan.add(w): sys.exit(f"No page or test is called {w}. Pages: {', '.join(PAGES)}")
    if not words:
        for path in changed(): plan.file(path)
    if plan.full: print("The build itself changed (" + ", ".join(plan.full) + "): run all tests, see CLAUDE.md")
    tasks, wanted = [], {}
    for m, (_, task, _) in MODULES.items():
        names = plan.filters(m)
        if not names: continue
        wanted[m] = names
        tasks += [task] + [x for n in names for x in ("--tests", n)]
        rules = [n for n in names if ".domain." in n or ".core." in n]
        few = [n for n in names if len(rules) < 8 or n not in rules]
        print(f"{m}: " + ", ".join(([f"the rules ({len(rules)} test files)"] if few != names else []) + [f"{EVERY} ({USUAL[m]})" if "." + EVERY + "." in n else n.rsplit(".", 1)[-1] for n in few]))
    if plan.iphone: tasks.append(":ios:compileTestKotlinIosArm64"); print("iPhone: its Kotlin is compiled")
    if not tasks: print("Nothing changed that has a test."); return 0
    env = dict(os.environ)
    env.pop("LIFORA_PAGES", None)
    if any(EVERY in n for names in wanted.values() for n in names):
        if plan.pages and not plan.shared:
            env["LIFORA_PAGES"] = ",".join(PAGES[p] for p in sorted(plan.pages)); print(f"{EVERY} opens: " + ", ".join(sorted(plan.pages)))
        elif plan.shared: print(f"{EVERY} opens all pages in the usual size, because all share " + ", ".join(Path(p).name for p in plan.shared[:4]))
    if dry: return 0
    sys.stdout.flush()
    sdk()
    # old results must not be taken for new ones; Gradle puts back what is still right
    for m in wanted: shutil.rmtree(MODULES[m][2], ignore_errors=True)
    LOG.parent.mkdir(exist_ok=True)
    start = time.time()
    gradle = "gradlew.bat" if os.name == "nt" else "gradlew"
    with LOG.open("w") as log:
        code = subprocess.run([str(ROOT / gradle), *tasks, "--continue", "--console=plain"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT).returncode
    took = f"{int(time.time() - start)} s"
    out = LOG.read_text(errors="replace")
    ran, bad, missing = 0, {}, []
    for m, names in wanted.items():
        classes = [n.rsplit(".", 1)[0] if "." + EVERY + "." in n else n for n in names]
        n, b, gone = results(MODULES[m][2], classes)
        ran += n; bad.update({(m, *k): v for k, v in b.items()}); missing += gone
    if code == 0 and not bad and not missing:
        print(f"PASSED {ran} tests in {took}" if wanted else f"PASSED in {took}"); return 0
    errors = [l.replace(f"file://{ROOT}/", "") for l in out.splitlines() if l.startswith("e: ")]
    if errors: print(f"DOES NOT COMPILE\n" + short("\n".join(dict.fromkeys(errors)), 15))
    for (m, cls, reason), names in list(bad.items())[:12]: print(f"FAILED {cls} ({m}) > {', '.join(names)}\n{reason}")
    if len(bad) > 12: print(f"... and {len(bad) - 12} more kinds of failure")
    if missing and not errors: print("DID NOT RUN: " + ", ".join(x.rsplit(".", 1)[-1] for x in missing))
    if code and not errors and (not bad or missing):
        # something else: Gradle's own reason, or the end of its output
        reason = re.findall(r"\* What went wrong:\n(.*?)\n\n", out, re.S)
        print(short("\n".join(reason) or "\n".join(l for l in out.splitlines() if l and not l.startswith(("> Task", "Picked up", "w: ")))[-2400:], 30))
    print("NOT PASSED" + (f": {sum(map(len, bad.values()))} of {ran} tests failed" if ran else "") + f", {took}. Everything Gradle said: {LOG.relative_to(ROOT)}")
    return code or 1


sys.exit(main())
