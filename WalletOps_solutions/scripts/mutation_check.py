"""Apply each seeded bug ALONE to a clean checkout and prove the scenarios catch it.

    python scripts/mutation_check.py <path-to-clean-checkout-with-node_modules>

For every bug: patch -> typecheck -> run tests/clean-scenarios.test.ts -> restore.
A bug "passes" the check when at least one scenario test fails.
"""
import pathlib
import json
import subprocess
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from bugs import BUGS, groups  # noqa: E402

root = pathlib.Path(sys.argv[1]).resolve()

C16_ALONE = {
    "file": "src/lib/wallet/accounts.ts",
    "old": next(b for b in BUGS if b["id"] == "C15")["old"],
    "new": "  const found = new Map<string, Account>();\n  for (const id of new Set(ids)) {\n    const [row] = await tx.select().from(accounts).where(eq(accounts.id, id)).for(\"update\");\n    if (!row) throw new NotFoundError(\"Account\", id);\n    found.set(id, row);\n  }\n  return found;\n",
}


def run(cmd):
    return subprocess.run(cmd, cwd=root, capture_output=True, text=True, shell=True, encoding="utf-8", errors="replace")


def check(name, edits):
    originals = {}
    try:
        for edit in edits:
            path = root / edit["file"]
            current = path.read_bytes().decode("utf-8")
            originals.setdefault(path, current)
            text = current
            old = edit.get("alone_old", edit["old"])
            new = edit.get("alone_new", edit["new"])
            if text.count(old) != 1:
                return f"{name}: PATCH FAILED ({edit['file']})"
            path.write_bytes(text.replace(old, new).encode("utf-8"))
        tsc = run("npx tsc --noEmit -p .")
        if tsc.returncode:
            return f"{name}: TYPECHECK FAILED\n{tsc.stdout[-800:]}"
        report = root / ".mutation-report.json"
        run(f"npx vitest run tests/clean-scenarios.test.ts --reporter=json --outputFile={report.name}")
        data = json.loads(report.read_text(encoding="utf-8"))
        report.unlink()
        failed = sorted(t["title"] for f in data["testResults"] for t in f["assertionResults"] if t["status"] == "failed")
        verdict = "caught" if failed else "NOT CAUGHT"
        return f"{name}: {verdict} by {', '.join(failed) or '-'}"
    finally:
        for path, text in originals.items():
            path.write_bytes(text.encode("utf-8"))


only = sys.argv[2:]
for bug_id, edits in groups().items():
    if only and bug_id not in only:
        continue
    print(check(bug_id, edits), flush=True)
if not only or "C16" in only:
    print(check("C16 (alone)", [C16_ALONE]), flush=True)
