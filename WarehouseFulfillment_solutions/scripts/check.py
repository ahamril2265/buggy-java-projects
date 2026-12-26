"""Mutation check: apply each seeded bug ALONE to a copy of the clean code and show what the
grader loses; then apply ALL bugs and show the exam's starting score.

    python scripts/check.py            (needs a JDK; the Maven Wrapper downloads the rest)
"""
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from bugs import BUGS  # noqa: E402

ROOT = pathlib.Path(__file__).resolve().parent.parent
IGNORE = shutil.ignore_patterns("target", "scripts", "SOLUTION.md", ".exam-start", ".exam-history", ".idea", ".vscode")


def score(ids):
    tmp = pathlib.Path(tempfile.mkdtemp())
    proj = tmp / "p"
    try:
        shutil.copytree(ROOT, proj, ignore=IGNORE)
        for bug in BUGS:
            if bug["id"] not in ids:
                continue
            f = proj / bug["file"]
            text = f.read_bytes().decode()
            assert text.count(bug["old"]) == 1, (bug["id"], bug["file"])
            f.write_bytes(text.replace(bug["old"], bug["new"]).encode())
        if os.name == "nt":
            command = ["cmd", "/c", str(proj / "mvnw.cmd"), "-q", "-B", "test"]
        else:
            command = ["sh", str(proj / "mvnw"), "-q", "-B", "test"]
        run = subprocess.run(command, cwd=proj, capture_output=True, text=True, encoding="utf-8", errors="replace")
        tsv = proj / "target" / "grader-results.tsv"
        if not tsv.exists():
            return "NO RESULTS (compile error?)\n" + run.stdout[-1500:]
        rows = [line.split("\t") for line in tsv.read_text(encoding="utf-8").splitlines() if line.count("\t") == 4]
        total = sum(int(r[2]) for r in rows if r[3] == "PASS")
        failing = sorted(r[1] for r in rows if r[3] == "FAIL")
        return f"{total}/100  failing: {failing}"
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    print("clean:", score(set()), flush=True)
    for bug_id in sorted({b["id"] for b in BUGS}):
        print(bug_id, score({bug_id}), flush=True)
    print("ALL:", score({b["id"] for b in BUGS}), flush=True)
