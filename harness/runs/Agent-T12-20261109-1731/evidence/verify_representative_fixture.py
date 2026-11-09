#!/usr/bin/env python3
"""Verify a synthetic ticket-run layout and run-relative evidence link."""

from hashlib import sha256
from pathlib import Path
import re
import shutil
import tempfile


FIXTURE = Path(__file__).parent / "representative-run-fixture"
CANONICAL_RECORDS = (
    "run.log",
    "heartbeat",
    "handoff-1.md",
    "evaluator-verdict-1.md",
    "implementation-changed-paths-1.txt",
    "ticket-allowances-1.txt",
)


def inventory(root: Path) -> dict[str, str]:
    return {
        path.relative_to(root).as_posix(): sha256(path.read_bytes()).hexdigest()
        for path in sorted(root.rglob("*"))
        if path.is_file()
    }


def evidence_links(root: Path) -> list[str]:
    handoff = (root / "handoff-1.md").read_text()
    return re.findall(r"\[[^\]]+\]\(([^)]+)\)", handoff)


assert FIXTURE.is_dir(), f"fixture is missing: {FIXTURE}"
assert all((FIXTURE / name).is_file() for name in CANONICAL_RECORDS)
assert (FIXTURE / "evidence" / "runtime-command.txt").is_file()
links = evidence_links(FIXTURE)
assert links, "fixture handoff contains no Markdown artifact references"
assert all(link.startswith("evidence/") for link in links), links
assert all((FIXTURE / link).is_file() for link in links), links

before = inventory(FIXTURE)
assert before, "fixture contains no files"
with tempfile.TemporaryDirectory(prefix="agent-t12-archive-") as temp_dir:
    archived = Path(temp_dir) / "runs" / FIXTURE.name
    archived.parent.mkdir(parents=True)
    shutil.copytree(FIXTURE, archived)
    after = inventory(archived)
    assert before == after, "recursive fixture inventory or file contents changed"
    assert all((archived / link).is_file() for link in links), links

print("Fixture context: synthetic ticket-run records and command evidence; no private data.")
print("Canonical records at fixture run root: " + ", ".join(CANONICAL_RECORDS))
print("Supporting runtime artifact: evidence/runtime-command.txt")
print("Fixture handoff links: " + ", ".join(links))
print("Before whole-folder archive copy: all cited evidence links resolve.")
print("After whole-folder archive copy: all cited evidence links resolve.")
print(f"Recursive fixture integrity: PASS ({len(before)} files; SHA-256 inventory unchanged).")
