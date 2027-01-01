#!/usr/bin/env python3
"""Plays a whole release against a GitHub that is only a dictionary here: what goes out when, and what the pages say meanwhile. Run by the workflow "Publish" in a pull request."""
import hashlib, os, tempfile, unittest
import publish as p
import what

COMPUTER = "**Win** [`w`](https://github.com/%s/releases/download/computer-2.1.0/Lifora-2.1.0-Windows.exe) [`m`](https://github.com/%s/releases/download/computer-2.1.0/Lifora-2.1.0-Mac-Apple-chip.dmg) " \
    "[How](https://github.com/%s/releases/tag/iphone-4.1.0) APK_SHA256 " % (p.REPO, p.REPO, p.REPO) + " ".join(f"Lifora-2.1.0-{c[3]}" for c in p.COMPUTER)
PAGES = {"v3.1.0": f"APK_SHA256 Lifora-3.1.0.apk [iPhone](https://github.com/{p.REPO}/releases/tag/iphone-4.1.0)", "v3.0.0": "old", "computer-2.1.0": COMPUTER, "computer-2.0.0": "old",
         "iphone-4.1.0": "IPA_SHA256 Lifora-4.1.0-iPhone.ipa", "iphone-4.0.0": "old"}
SOON = "still being tested"


class Release(unittest.TestCase):
    def setUp(self):
        self.back = os.getcwd()
        self.dir = tempfile.TemporaryDirectory()
        os.chdir(self.dir.name)
        os.mkdir("release"), os.mkdir("files")
        for tag, text in PAGES.items():
            open(f"release/{tag}.md", "w").write(text)
        self.now = {"v": "3.1.0", "computer-": "2.1.0", "iphone-": "4.1.0"}
        self.out = {t: {"files": {}, "page": "new"} for t in ("v3.0.0", "computer-2.0.0", "iphone-4.0.0")}
        p.TRIAL, p.versions, p.releases, p.run, p.summary = False, lambda: self.now, lambda: list(self.out), self.gh, lambda t: None
        p.online = lambda tag: dict(self.out[tag]["files"])
        os.environ["GITHUB_SHA"] = "x"

    def tearDown(self):
        os.chdir(self.back)
        self.dir.cleanup()

    def gh(self, *a, **_):
        what, tag, rest = a[2], a[3], a[4:]
        files = {os.path.basename(f): "sha256:" + hashlib.sha256(open(f, "rb").read()).hexdigest() for f in rest if f.startswith("files/")}
        if what == "create":
            self.assertNotIn(tag, self.out)
            self.out[tag] = {"files": files, "page": None}
        elif what == "upload":
            self.assertFalse(set(files) & set(self.out[tag]["files"]))
            self.out[tag]["files"] |= files
        if "--notes-file" in rest:
            self.out[tag]["page"] = open(rest[rest.index("--notes-file") + 1]).read()
        return ""

    def make(self, *names):
        for f in os.listdir("files"):
            os.remove(f"files/{f}")
        for n in names:
            open(f"files/{n}", "w").write(n)

    def first(self):
        self.make("Lifora-3.1.0.apk", "Lifora-3.1.0.aab", *[c[3] for c in p.computer(False, "2.1.0")])
        p.release("first", "files")

    def mac(self):
        self.make(*[c[3] for c in p.computer(True, "2.1.0")])
        p.release("mac", "files")

    def iphone(self):
        self.make("Lifora-4.1.0-iPhone.ipa")
        p.release("iphone", "files")

    def whole(self):
        self.assertEqual(8, len(self.out["computer-2.1.0"]["files"]))
        for tag in ("v3.1.0", "computer-2.1.0", "iphone-4.1.0"):
            self.assertNotIn(SOON, self.out[tag]["page"])
            self.assertNotIn("SHA256", self.out[tag]["page"])
        self.assertEqual({"old"}, {self.out[t]["page"] for t in ("v3.0.0", "computer-2.0.0", "iphone-4.0.0")})
        self.assertEqual([], p.plan()[0])

    def test_first_half_says_what_is_missing(self):
        self.assertEqual(["v", "computer-", "mac", "iphone-"], p.plan()[0])
        self.first()
        self.assertNotIn("iphone-4.1.0", self.out)
        self.assertEqual(6, len(self.out["computer-2.1.0"]["files"]))
        text = self.out["computer-2.1.0"]["page"]
        self.assertIn(f"`m` ({SOON}", text)
        self.assertIn(f"How ({SOON}", text)
        self.assertIn("[`w`](", text)
        self.assertIn(f"iPhone ({SOON}", self.out["v3.1.0"]["page"])
        self.assertEqual("new", self.out["iphone-4.0.0"]["page"])
        self.assertEqual("old", self.out["computer-2.0.0"]["page"])
        self.assertEqual(["mac", "iphone-"], p.plan()[0])

    def test_mac_then_iphone(self):
        self.first(), self.mac()
        self.assertIn("[`m`](", self.out["computer-2.1.0"]["page"])
        self.assertIn(f"How ({SOON}", self.out["computer-2.1.0"]["page"])
        self.iphone(), self.whole()

    def test_iphone_then_mac(self):
        self.first(), self.iphone(), self.mac(), self.whole()

    def test_one_of_two_mac_files_was_there(self):
        self.first()
        name = "Lifora-2.1.0-Mac-Intel.dmg"
        self.out["computer-2.1.0"]["files"][name] = "sha256:before"
        self.mac()
        self.assertEqual("sha256:before", self.out["computer-2.1.0"]["files"][name])
        self.assertEqual(8, len(self.out["computer-2.1.0"]["files"]))

    def test_stopped_before_the_pages_were_changed(self):
        self.first(), self.mac(), self.iphone()
        self.out["computer-2.1.0"]["page"] = self.out["iphone-4.0.0"]["page"] = SOON
        self.iphone(), self.whole()

    def test_a_newer_version_came_out_meanwhile(self):
        self.first()
        self.out |= {"v3.2.0": {"files": {}, "page": "a"}, "computer-2.2.0": {"files": {}, "page": "b"}, "iphone-4.2.0": {"files": {}, "page": "c"}}
        self.out["computer-2.1.0"]["page"] = self.out["v3.1.0"]["page"] = "older"
        self.mac(), self.iphone()
        self.assertEqual(8, len(self.out["computer-2.1.0"]["files"]))
        self.assertNotIn("iphone-4.1.0", self.out)
        self.assertEqual(("older", "older"), (self.out["computer-2.1.0"]["page"], self.out["v3.1.0"]["page"]))

    def test_every_test_belongs_to_one_piece(self):
        self.assertEqual(sorted(what.PARTS), sorted(n for pieces in p.HALVES.values() for k in pieces for n in p.parts(k)))


class Wait(unittest.TestCase):
    """What waits, and what is given up."""
    def go(self, answers, **more):
        """[answers]: one (running, passed) for each look"""
        self.looks = 0
        def going(codes):
            self.looks += 1
            return set(answers[min(self.looks, len(answers)) - 1][0]) & set(codes)
        p.going, p.passed = going, lambda n, c: 7 if n in answers[min(self.looks, len(answers)) - 1][1] else None
        what.tree, what.code, p.time.sleep = lambda c: {}, lambda n, f: n, lambda s: None
        return p.wait(["rules", "file"], 5, **more)

    def test_waits_while_it_runs(self):
        self.assertEqual({"rules": 7, "file": 7}, self.go([(["file"], ["rules"]), (["file"], ["rules"]), ([], ["rules", "file"])]))
        self.assertEqual(3, self.looks)

    def test_a_failed_part_ends_it_at_once(self):
        with self.assertRaises(SystemExit) as e:
            self.go([(["file"], []), (["file"], [])])
        self.assertIn("rules", str(e.exception))
        self.assertEqual(1, self.looks)


if __name__ == "__main__":
    os.environ.setdefault("GITHUB_REPOSITORY", p.REPO)
    unittest.main()
