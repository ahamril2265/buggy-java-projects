"""Apply ALL seeded bugs to a clean checkout (this is how the exercise repo was produced).

    python scripts/seed_bugs.py <path-to-clean-checkout>
"""
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from bugs import BUGS  # noqa: E402

root = pathlib.Path(sys.argv[1]).resolve()

# C13 must be applied after C17 (it edits the code C17 introduces)
ordered = [b for b in BUGS if b["id"] != "C13"] + [b for b in BUGS if b["id"] == "C13"]
for bug in ordered:
    path = root / bug["file"]
    text = path.read_bytes().decode("utf-8")
    count = text.count(bug["old"])
    if count != 1:
        raise SystemExit(f"{bug['id']}: expected exactly one match in {bug['file']}, found {count}")
    path.write_bytes(text.replace(bug["old"], bug["new"]).encode("utf-8"))
    print(f"applied {bug['id']}")
print(f"{len(ordered)} edits applied")
