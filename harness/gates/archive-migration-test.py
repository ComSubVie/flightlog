#!/usr/bin/env python3
"""Disposable archive fixtures and explicit, fail-closed archive mechanics."""
import argparse
import datetime
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

ARCHIVE = Path("harness/runs/archive")
LESSONS = Path("harness/lessons/archive")
SHARED_ARCHIVE = Path("harness/archive")
SHARED_LESSONS = SHARED_ARCHIVE / "lessons"
SHARED_SOURCES = (
    (LESSONS, SHARED_LESSONS),
    (ARCHIVE / "runs", SHARED_ARCHIVE / "runs"),
    (ARCHIVE / "audits", SHARED_ARCHIVE / "audits"),
    (ARCHIVE / "README.md", SHARED_ARCHIVE / "README.md"),
)
SHARED_INDEX_PATHS = [
    "harness/runs/archive/README.md",
    "harness/runs/archive/runs/README.md",
    "harness/runs/archive/audits/README.md",
    "harness/lessons/archive/README.md",
    "harness/archive/README.md",
    "harness/archive/runs/README.md",
    "harness/archive/audits/README.md",
    "harness/archive/lessons/README.md",
]
T14_AUTHORIZED_REPAIRS = {
    Path("harness/runs/archive/runs/Agent-T28-20261110-1045/run.md"):
        ("../../../../tickets/done/Agent-T28.md", "../../../tickets/done/Agent-T28.md"),
    Path("harness/runs/archive/runs/Agent-T29-20261110-1059/run.md"):
        ("../../../../tickets/done/Agent-T29.md", "../../../tickets/done/Agent-T29.md"),
    Path("harness/runs/archive/runs/Agent-T31-20261110-1112/run.md"):
        ("../../../../tickets/done/Agent-T31.md", "../../../tickets/done/Agent-T31.md"),
    Path("harness/runs/archive/runs/Agent-T7-20261109-1257/log.md"):
        ("../../../../tickets/done/Agent-T7.md", "../../../tickets/done/Agent-T7.md"),
    Path("harness/runs/archive/runs/Bug-T1-20261108-1808/run-log.md"):
        ("../../../../tickets/done/Bug-T1.md", "../../../tickets/done/Bug-T1.md"),
    Path("harness/runs/archive/runs/Bug-T2-20261108-1826/run-log.md"):
        ("../../../../tickets/done/Bug-T2.md", "../../../tickets/done/Bug-T2.md"),
}
LINK = re.compile(r"(?<!!)\[[^\]\n]*\]\(([^)\s]+)\)")
RUN_ID = re.compile(r"((?:(?:Agent|Feature|Bug|Dev|Optimization|FL)-T[1-9][0-9]*)|Compliance-[0-9]{2})-(\d{8})-(\d{4})")
RUN_FIELDS = ["Ticket ID", "Run date/time", "Original location", "Archived evidence",
              "Outcome", "Learner lesson", "Token cost"]
LESSON_FIELDS = ["Lesson", "Original location", "Archived lesson", "Prompting ticket/check ID",
                 "Prompting run date/time", "Prompting run", "Disposition and verified evidence"]
TOKEN_COST = re.compile(r"(?:0|[1-9][0-9]*|[1-9][0-9]{0,2}(?:,[0-9]{3})*) tokens "
                        r"\((?:actual|estimated)\)|not recorded")
# Exact, plan-verified link-only repair; no generic missing-target fallback.
LEGACY_REPAIR = {
    Path("harness/tickets/Bug-T2.md"): Path("harness/tickets/done/Bug-T2.md")
}
OWNER_EXCEPTION_RUNS = (
    "Agent-T14-20261110-1544",
    "Agent-T14-20261110-1552",
    "Agent-T14-20261110-1618",
    "Agent-T14-20261110-1641",
    "Agent-T14-20261110-1719",
    "Agent-T14-20261110-1726",
    "Agent-T14-20261110-1805",
    "Agent-T34-20261111-0921",
    "Agent-T35-20261111-0951",
)
OWNER_EXCEPTION_EXPECTATIONS = {
    OWNER_EXCEPTION_RUNS[0]: ("stopped", "not recorded", OWNER_EXCEPTION_RUNS[6]),
    OWNER_EXCEPTION_RUNS[1]: ("awaiting-human", "not recorded", OWNER_EXCEPTION_RUNS[6]),
    OWNER_EXCEPTION_RUNS[2]: ("awaiting-human", "not recorded", OWNER_EXCEPTION_RUNS[6]),
    OWNER_EXCEPTION_RUNS[3]: ("stopped", "not recorded", OWNER_EXCEPTION_RUNS[6]),
    OWNER_EXCEPTION_RUNS[4]: ("stopped", "not recorded", OWNER_EXCEPTION_RUNS[6]),
    OWNER_EXCEPTION_RUNS[5]: ("stopped", "revise", OWNER_EXCEPTION_RUNS[6]),
    OWNER_EXCEPTION_RUNS[6]: ("done", "pass", OWNER_EXCEPTION_RUNS[6]),
    OWNER_EXCEPTION_RUNS[7]: ("done", "pass", OWNER_EXCEPTION_RUNS[7]),
    OWNER_EXCEPTION_RUNS[8]: ("done", "pass", OWNER_EXCEPTION_RUNS[8]),
}
T34_FINAL_MERGED_CLOSEOUT = (
    "2026-11-11T09:42:06+0100: Fast-forwarded `ticket/Agent-T34` to the "
    "verified `main` merge commit with `git merge --ff-only main`; no "
    "additional merge commit was created. Final accepted outcome is `done`; "
    "the ticket branch and `main` contain the same accepted history. The final "
    "run-record commit will be `Record Agent-T34 main merge verification`.")
OWNER_EXCEPTION_TICKET_REPAIRS = {
    (Path("harness/runs/Agent-T14-20261110-1544/run.log"),
     "../../tickets/Agent-T14.md", "../../../tickets/done/Agent-T14.md"): 2,
    (Path("harness/runs/Agent-T14-20261110-1552/run.log"),
     "../../tickets/Agent-T14.md", "../../../tickets/done/Agent-T14.md"): 2,
    (Path("harness/runs/Agent-T14-20261110-1618/run.log"),
     "../../tickets/Agent-T14.md", "../../../tickets/done/Agent-T14.md"): 1,
    (Path("harness/runs/Agent-T14-20261110-1641/run.log"),
     "../../tickets/Agent-T14.md", "../../../tickets/done/Agent-T14.md"): 1,
    (Path("harness/runs/Agent-T14-20261110-1719/run.log"),
     "../../tickets/Agent-T14.md", "../../../tickets/done/Agent-T14.md"): 1,
    (Path("harness/runs/Agent-T14-20261110-1726/run.log"),
     "../../tickets/Agent-T14.md", "../../../tickets/done/Agent-T14.md"): 1,
    (Path("harness/runs/Agent-T14-20261110-1805/run.log"),
     "../../tickets/done/Agent-T14.md", "../../../tickets/done/Agent-T14.md"): 1,
    (Path("harness/runs/Agent-T14-20261110-1805/evidence/implementor-revision-checks.md"),
     "../../../tickets/Agent-T14.md", "../../../../tickets/done/Agent-T14.md"): 1,
    (Path("harness/runs/Agent-T14-20261110-1805/evidence/orchestrator-revision-checks.md"),
     "../../../tickets/Agent-T14.md", "../../../../tickets/done/Agent-T14.md"): 1,
    (Path("harness/runs/Agent-T34-20261111-0921/run.log"),
     "../../tickets/done/Agent-T34.md", "../../../tickets/done/Agent-T34.md"): 2,
    (Path("harness/runs/Agent-T35-20261111-0951/run.log"),
     "../../tickets/done/Agent-T35.md", "../../../tickets/done/Agent-T35.md"): 1,
    (Path("harness/lessons/lesson-Agent-T14-20261110-1805.md"),
     "../tickets/done/Agent-T34.md", "../../tickets/done/Agent-T34.md"): 1,
    (Path("harness/lessons/lesson-Agent-T14-20261110-1805.md"),
     "../tickets/done/Agent-T35.md", "../../tickets/done/Agent-T35.md"): 1,
}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def valid_token_cost(value):
    return isinstance(value, str) and TOKEN_COST.fullmatch(value) is not None


def git(root, *args):
    return subprocess.run(["git", "-C", str(root), *args], text=True,
                          capture_output=True, check=False)


def parse_id(basename):
    match = RUN_ID.fullmatch(basename)
    require(match is not None, "malformed/ambiguous ID: " + basename)
    ident, date, time = match.groups()
    stamp = datetime.datetime.strptime(date + time, "%Y%m%d%H%M")
    require(stamp.strftime("%Y%m%d%H%M") == date + time, "noncanonical timestamp")
    return ident, stamp.strftime("%Y-%m-%d %H:%M"), "audits" if ident.startswith("Compliance-") else "runs"


def table(text):
    rows = [[cell.strip() for cell in line.strip().strip("|").split("|")]
            for line in text.splitlines() if line.startswith("|")]
    require(len(rows) >= 2, "missing table")
    width = len(rows[0])
    require(all(len(row) == width for row in rows), "malformed table width")
    return rows[0], rows[2:]


def render(title, fields, rows):
    return (f"# {title}\n\n| " + " | ".join(fields) + " |\n| "
            + " | ".join("---" for _ in fields) + " |\n"
            + "".join("| " + " | ".join(row) + " |\n" for row in rows))


def inventory(root, path):
    require((root / path).is_dir(), "missing source: " + str(path))
    result = {}
    for item in sorted((root / path).rglob("*")):
        require(not item.is_symlink(), "symlink not supported: " + str(item))
        result[item.relative_to(root / path).as_posix()] = (
            "directory" if item.is_dir() else hashlib.sha256(item.read_bytes()).hexdigest())
    return result


def local_target(root, document, target):
    if re.match(r"[a-zA-Z][a-zA-Z0-9+.-]*:|^#", target):
        return None
    target = target.split("#", 1)[0]
    absolute = (root / document.parent / target).resolve()
    require(absolute.is_relative_to(root), "link escapes repository: " + target)
    return absolute.relative_to(root)


def link(root, document, target, label):
    return f"[{label}]({os.path.relpath(target, document.parent)})"


def read_indexes(root):
    root_index = root / ARCHIVE / "README.md"
    text = root_index.read_text()
    if "| Run ID |" in text:
        fields, rows = table(text)
        require(fields == ["Run ID", "Original location", "Archived evidence", "Outcome", "Learner lesson"],
                "unexpected mixed index")
        return True, rows
    rows = []
    for partition in ("runs", "audits"):
        path = ARCHIVE / partition / "README.md"
        fields, entries = table((root / path).read_text())
        expected = RUN_FIELDS.copy()
        if partition == "audits":
            expected[0] = "Check ID"
        require(fields == expected, "unexpected partition columns")
        for row in entries:
            timestamp = datetime.datetime.strptime(row[1], "%Y-%m-%d %H:%M")
            reconstructed = (row[0] + "-" + timestamp.strftime("%Y%m%d-%H%M"))
            _, parsed_timestamp, actual_partition = parse_id(reconstructed)
            require(actual_partition == partition, "record in wrong partition: " + row[0])
            require(parsed_timestamp == row[1], "noncanonical indexed timestamp: " + row[1])
            require(valid_token_cost(row[6]),
                    "invalid token cost; use <integer> tokens (actual/estimated) or not recorded")
        rows.extend(entries)
    return False, rows


def migration_candidates(root):
    mixed, rows = read_indexes(root)
    require(mixed, "migration requires original mixed index; never rerun after a stop")
    candidates = []
    for basename, original, evidence, outcome, lesson in rows:
        parse_id(basename)
        lesson_targets = LINK.findall(lesson)
        evidence_targets = LINK.findall(evidence)
        require(len(lesson_targets) == len(evidence_targets) == 1, "ambiguous index association")
        candidates.append(dict(
            basename=basename, source=str(ARCHIVE / basename), original=original,
            evidence=Path(evidence_targets[0]).name, outcome=outcome,
            lesson=str(local_target(root, ARCHIVE / "README.md", lesson_targets[0])),
            token_cost="not recorded", settled=True, chain=[basename]))
    return candidates


def prepare(root, candidates, migration=False):
    """Validate everything, calculate exact writes; no mkdir/move/write here."""
    root = root.resolve()
    require(candidates, "empty archive batch")
    names = [c["basename"] for c in candidates]
    require(len(names) == len(set(names)), "duplicate candidate")
    moves, mapping, before = [], {}, {}
    for candidate in candidates:
        name = candidate["basename"]
        _, _, partition = parse_id(name)
        require(candidate.get("settled") is True, "unresolved eligibility: " + name)
        token_cost = candidate.get("token_cost", "not recorded")
        require(valid_token_cost(token_cost),
                "invalid token cost; use <integer> tokens (actual/estimated) or not recorded")
        require(name in candidate["chain"] and set(candidate["chain"]) <= set(names),
                "incomplete continuation chain: " + name)
        source = Path(candidate["source"])
        expected_source = ARCHIVE / name if migration else Path("harness/runs") / name
        require(source == expected_source, "unexpected source")
        dest = ARCHIVE / partition / name
        require(not os.path.lexists(root / dest), "destination collision: " + str(dest))
        files = inventory(root, source)
        require((root / source / candidate["evidence"]).is_file(), "missing evidence")
        lesson = Path(candidate["lesson"])
        require(lesson == LESSONS / ("lesson-" + name + ".md"), "wrong lesson association")
        require((root / lesson).is_file(), "unresolved lesson: " + str(lesson))
        before[name] = files
        for suffix in ["", *files]:
            target = dest / suffix
            ignored = git(root, "check-ignore", "--no-index", "-q", "--", str(target))
            require(ignored.returncode == 1, "ignored destination or Git error: " + str(target))
            source_ignored = git(root, "check-ignore", "--no-index", "-q", "--", str(source / suffix))
            require(source_ignored.returncode == 1, "ignored source or Git error: " + str(source / suffix))
            if suffix and files[suffix] != "directory":
                tracked = git(root, "ls-files", "--error-unmatch", "--", str(source / suffix))
                require(tracked.returncode == 0, "untracked source: " + str(source / suffix))
                mapping[source / suffix] = dest / suffix
        mapping[source] = dest
        moves.append((source, dest))

    def relocate(path):
        return mapping.get(path, path)

    writes, repairs = {}, []
    indexes = {ARCHIVE / "README.md", ARCHIVE / "runs/README.md",
               ARCHIVE / "audits/README.md", LESSONS / "README.md"}
    # Inspect incoming links without rewriting inline paths or unrelated historical text.
    for absolute in sorted((root / "harness").rglob("*.md")):
        old_doc = absolute.relative_to(root)
        if old_doc in indexes:
            continue
        new_doc = relocate(old_doc)
        content = absolute.read_bytes()
        text = content.decode()
        replacements = []
        for match in LINK.finditer(text):
            old_target = match.group(1)
            resolved = local_target(root, old_doc, old_target)
            if resolved is None:
                continue
            new_resolved = relocate(resolved)
            relevant = new_doc != old_doc or resolved in mapping
            if not relevant:
                continue
            if not (root / resolved).exists() and resolved in LEGACY_REPAIR:
                new_resolved = LEGACY_REPAIR[resolved]
                require((root / new_resolved).is_file(), "unresolved canonical repair")
                plan = (root / "harness/plan.md").read_text()
                require("[Bug-T2](tickets/done/Bug-T2.md) | done |" in plan,
                        "canonical repair not proven by plan")
            else:
                require((root / resolved).exists(), "unresolved link: " + str(old_doc) + " -> " + old_target)
            fragment = "#" + old_target.split("#", 1)[1] if "#" in old_target else ""
            new_target = os.path.relpath(new_resolved, new_doc.parent) + fragment
            if old_target != new_target:
                replacements.append((match.start(1), match.end(1), new_target))
                repairs.append(dict(document=str(new_doc), old=old_target, new=new_target))
        for start, end, replacement in reversed(replacements):
            text = text[:start] + replacement + text[end:]
        if replacements:
            writes[new_doc] = text.encode()
        require(not replacements or len(content) > 0, "empty historical evidence")

    old_mixed, existing = read_indexes(root)
    require(old_mixed == migration, "wrong operation for current indexes")
    run_rows = {"runs": [], "audits": []}
    if not migration:
        for row in existing:
            run_rows["audits" if row[0].startswith("Compliance-") else "runs"].append(row)
    lesson_fields, lesson_rows = table((root / LESSONS / "README.md").read_text())
    if migration:
        require(lesson_fields == ["Lesson", "Original location", "Archived lesson", "Prompting run",
                                  "Disposition and verified evidence"], "unexpected lesson columns")
        require({row[0] for row in lesson_rows} == set(names), "lesson/index inventory mismatch")
        lesson_rows = [[*row[:3], *parse_id(row[0])[:2], *row[3:]] for row in lesson_rows]
    else:
        require(lesson_fields == LESSON_FIELDS, "unexpected lesson columns")
    for candidate in candidates:
        name = candidate["basename"]
        ident, stamp, partition = parse_id(name)
        dest = ARCHIVE / partition / name
        doc = ARCHIVE / partition / "README.md"
        require(not any(row[0] == ident and row[1] == stamp for row in run_rows[partition]),
                "duplicate destination index entry")
        run_rows[partition].append([
            ident, stamp, candidate.get("original", f"`harness/runs/{name}/`"),
            link(root, doc, dest / candidate["evidence"], "report" if partition == "audits" else "run log"),
            candidate["outcome"], link(root, doc, Path(candidate["lesson"]), "lesson"),
            token_cost])
        if not migration:
            matching = [row for row in lesson_rows if row[0] == name]
            require(len(matching) <= 1, "duplicate lesson index entry")
            if matching:
                require(matching[0][3:5] == [ident, stamp], "conflicting lesson fields")
                require(LINK.findall(matching[0][2]) == ["lesson-" + name + ".md"],
                        "conflicting lesson association")
            else:
                lesson_rows.append([name, f"`harness/lessons/lesson-{name}.md`",
                                    link(root, LESSONS / "README.md", Path(candidate["lesson"]), "lesson"),
                                    ident, stamp,
                                    link(root, LESSONS / "README.md", dest / candidate["evidence"], "run"),
                                    candidate["disposition"]])
    for partition, rows in run_rows.items():
        fields = RUN_FIELDS.copy()
        if partition == "audits":
            fields[0] = "Check ID"
        writes[ARCHIVE / partition / "README.md"] = render("Archived " + partition, fields, rows).encode()
    lesson_text = render("Archived lessons", LESSON_FIELDS, lesson_rows)
    for match in reversed(list(LINK.finditer(lesson_text))):
        target = local_target(root, LESSONS / "README.md", match.group(1))
        if target in mapping:
            new = os.path.relpath(mapping[target], LESSONS)
            repairs.append(dict(document=str(LESSONS / "README.md"), old=match.group(1), new=new))
            lesson_text = lesson_text[:match.start(1)] + new + lesson_text[match.end(1):]
    writes[LESSONS / "README.md"] = lesson_text.encode()
    writes[ARCHIVE / "README.md"] = (
        "# Archived runs and audits\n\n"
        "Resolve an original run-folder basename through the appropriate partition index; "
        "historical IDs, timestamps, outcomes, evidence, and exact lesson associations are retained.\n\n"
        f"- [One-off ticket runs](runs/README.md) — {len(run_rows['runs'])} runs.\n"
        f"- [Compliance audits](audits/README.md) — {len(run_rows['audits'])} audits.\n"
        f"- [Archived lessons]({os.path.relpath(LESSONS / 'README.md', ARCHIVE)}).\n").encode()
    for doc, data in writes.items():
        for target in LINK.findall(data.decode()):
            resolved = local_target(root, doc, target)
            if resolved is not None:
                require(resolved in writes or resolved in mapping.values() or (root / resolved).exists(),
                        "unresolved generated link: " + str(doc) + " -> " + target)
    lesson_hashes = {str(p.relative_to(root)): hashlib.sha256(p.read_bytes()).hexdigest()
                     for p in sorted((root / LESSONS).glob("lesson-*.md"))}
    return dict(candidates=candidates, before=before, moves=moves, writes=writes, repairs=repairs,
                lessons_before=lesson_hashes)


def execute(root, batch):
    fresh = prepare(root, batch["candidates"], migration=all(
        Path(c["source"]).parent == ARCHIVE for c in batch["candidates"]))
    require(fresh == batch, "batch changed after review")
    for source, dest in batch["moves"]:
        (root / dest.parent).mkdir(parents=True, exist_ok=True)
        (root / source).rename(root / dest)
    for path, data in batch["writes"].items():
        (root / path.parent).mkdir(parents=True, exist_ok=True)
        (root / path).write_bytes(data)
    after = {}
    for candidate, (source, dest) in zip(batch["candidates"], batch["moves"]):
        require(not (root / source).exists() and (root / dest).is_dir(), "move incomplete")
        actual = inventory(root, dest)
        expected = batch["before"][candidate["basename"]].copy()
        for suffix in expected:
            if dest / suffix in batch["writes"]:
                expected[suffix] = hashlib.sha256(batch["writes"][dest / suffix]).hexdigest()
        require(actual == expected, "inventory/hash mismatch: " + str(dest))
        after[candidate["basename"]] = actual
    check(root)
    lessons_after = {str(p.relative_to(root)): hashlib.sha256(p.read_bytes()).hexdigest()
                     for p in sorted((root / LESSONS).glob("lesson-*.md"))}
    for path, digest in batch["lessons_before"].items():
        expected = hashlib.sha256(batch["writes"][Path(path)]).hexdigest() if Path(path) in batch["writes"] else digest
        require(lessons_after[path] == expected, "lesson changed beyond exact authorized repair")
    return dict(candidates=batch["candidates"], moves=[list(map(str, pair)) for pair in batch["moves"]],
                before=batch["before"], after=after, repairs=batch["repairs"],
                lessons_before=batch["lessons_before"], lessons_after=lessons_after,
                index_paths=[str(p) for p in batch["writes"] if p.name == "README.md"])


def shared_inventory(root, path):
    absolute = root / path
    require(absolute.exists() and not absolute.is_symlink(),
            "missing or symlinked relocation source: " + str(path))
    result = {".": "directory" if absolute.is_dir()
              else hashlib.sha256(absolute.read_bytes()).hexdigest()}
    if absolute.is_dir():
        for item in sorted(absolute.rglob("*")):
            require(not item.is_symlink(), "symlink not supported: " + str(item.relative_to(root)))
            relative = item.relative_to(absolute).as_posix()
            result[relative] = ("directory" if item.is_dir()
                                else hashlib.sha256(item.read_bytes()).hexdigest())
    return result


def shared_check_ignored(root, path):
    result = git(root, "check-ignore", "--no-index", "-q", "--", str(path))
    require(result.returncode == 1, "ignored path or Git error: " + str(path))


def shared_check_tracked(root, path):
    result = git(root, "ls-files", "--error-unmatch", "--", str(path))
    require(result.returncode == 0, "untracked relocation source: " + str(path))


def repair_category(source_document, moved_document, target_document):
    if source_document == Path("harness/plan.md"):
        return "plan-cell"
    if (source_document.is_relative_to(Path("harness/tickets"))
            or target_document.is_relative_to(Path("harness/tickets"))):
        return "ticket-link"
    if ((source_document.is_relative_to(ARCHIVE)
         or source_document.is_relative_to(LESSONS)) and not moved_document):
        return "historical-record"
    if source_document == Path("harness/README.md"):
        return "relocation-only"
    if moved_document:
        return "relocation-only"
    return "other-policy-sensitive"


def repair_authorization_key(repair):
    return (repair["source_document"], repair["old"], repair["new"],
            repair["occurrence_count"])


def uncovered_repairs(repairs, owner_authorizations=()):
    """Return policy-sensitive repairs not covered by an exact prior decision."""
    explicit = {
        (authorization["source_document"], authorization["old"],
         authorization["new"], authorization["occurrence_count"])
        for authorization in owner_authorizations
    }
    unresolved = []
    for repair in repairs:
        if repair["category"] == "relocation-only":
            continue
        if repair["category"] == "ticket-link":
            source = Path(repair["source_document"])
            authorized = T14_AUTHORIZED_REPAIRS.get(source)
            if (authorized == (repair["old"], repair["new"])
                    and repair["occurrence_count"] == 1):
                continue
        if repair_authorization_key(repair) not in explicit:
            unresolved.append(repair)
    return unresolved


def repair_authorization_request(repairs):
    if not repairs:
        return None
    entries = [
        (f"- source document: `{repair['source_document']}`; "
         f"old target: `{repair['old']}`; new target: `{repair['new']}`; "
         f"occurrence count: {repair['occurrence_count']}")
        for repair in repairs
    ]
    return ("One consolidated owner decision is required for all uncovered repairs "
            "before any migration write:\n" + "\n".join(entries))


def prepare_shared_root(root):
    """Validate all exact old-to-shared-root moves and link repairs without writes."""
    root = root.resolve()
    require(not os.path.lexists(root / SHARED_ARCHIVE), "shared archive destination collision")
    for source, destination in SHARED_SOURCES:
        require((root / source).exists() and not (root / source).is_symlink(),
                "missing relocation source: " + str(source))
        require(not os.path.lexists(root / destination),
                "destination collision: " + str(destination))
    check_legacy(root, require_complete_inventory=True)
    moves, mapping, before, tracked_files = [], {}, {}, []
    for source, destination in SHARED_SOURCES:
        inventory = shared_inventory(root, source)
        before[str(source)] = inventory
        mapping[source] = destination
        shared_check_ignored(root, source)
        shared_check_ignored(root, destination)
        if inventory["."] != "directory":
            shared_check_tracked(root, source)
            tracked_files.append(str(source))
        else:
            for relative, kind in inventory.items():
                source_path = source if relative == "." else source / relative
                destination_path = destination if relative == "." else destination / relative
                shared_check_ignored(root, source_path)
                shared_check_ignored(root, destination_path)
                mapping[source_path] = destination_path
                if kind != "directory":
                    shared_check_tracked(root, source_path)
                    tracked_files.append(str(source_path))
        moves.append((source, destination))

    present_t14_documents = set(T14_AUTHORIZED_REPAIRS).intersection(mapping)
    require(not present_t14_documents or present_t14_documents == set(T14_AUTHORIZED_REPAIRS),
            "incomplete Agent-T14 authorized repair batch")
    writes, raw_repairs = {}, []
    t14_repair_counts = {}
    for absolute in sorted((root / "harness").rglob("*.md")):
        old_document = absolute.relative_to(root)
        new_document = mapping.get(old_document, old_document)
        moved_document = new_document != old_document
        original = absolute.read_bytes()
        text = original.decode("utf-8")
        replacements = []
        for match in LINK.finditer(text):
            old_target = match.group(1)
            authorized = T14_AUTHORIZED_REPAIRS.get(old_document)
            if authorized is not None:
                old_authorized_target, new_authorized_target = authorized
                if old_target == old_authorized_target:
                    require(moved_document, "Agent-T14 repair document was not relocated")
                    resolved = local_target(root, new_document, new_authorized_target)
                    require(resolved is not None and (root / resolved).is_file(),
                            "Agent-T14 authorized ticket target is missing")
                    replacements.append((match.start(1), match.end(1),
                                         new_authorized_target, old_target, "ticket-link"))
                    t14_repair_counts[old_document] = t14_repair_counts.get(old_document, 0) + 1
                    continue
            resolved = local_target(root, old_document, old_target)
            if resolved is None:
                continue
            moved_target = resolved in mapping
            if not moved_document and not moved_target:
                continue
            require((root / resolved).exists(),
                    "unresolved reference: " + str(old_document) + " -> " + old_target)
            relocated_target = mapping.get(resolved, resolved)
            after_target = (root / new_document.parent / old_target.split("#", 1)[0]).resolve()
            require(after_target.is_relative_to(root), "link escapes repository: " + old_target)
            if after_target.relative_to(root) == relocated_target:
                continue
            fragment = "#" + old_target.split("#", 1)[1] if "#" in old_target else ""
            new_target = os.path.relpath(relocated_target, new_document.parent) + fragment
            category = repair_category(old_document, moved_document, resolved)
            replacements.append((match.start(1), match.end(1), new_target, old_target,
                                 category))
        if old_document in present_t14_documents:
            require(t14_repair_counts.get(old_document, 0) == 1,
                    "Agent-T14 authorization requires exactly one matching href in "
                    + str(old_document))
        for start, end, replacement, old_target, category in reversed(replacements):
            text = text[:start] + replacement + text[end:]
            raw_repairs.append(dict(
                source_document=str(old_document),
                document=str(new_document),
                old=old_target,
                new=replacement,
                category=category,
            ))
        if replacements:
            writes[new_document] = text.encode("utf-8")

    repair_counts = {}
    for repair in raw_repairs:
        key = (repair["source_document"], repair["document"], repair["old"],
               repair["new"], repair["category"])
        repair_counts[key] = repair_counts.get(key, 0) + 1
    repairs = [
        dict(source_document=source_document, document=document, old=old, new=new,
             category=category, occurrence_count=count)
        for (source_document, document, old, new, category), count
        in sorted(repair_counts.items())
    ]

    return dict(
        moves=moves,
        mapping=mapping,
        before=before,
        writes=writes,
        repairs=repairs,
        tracked_files=tracked_files,
        index_paths=SHARED_INDEX_PATHS.copy(),
    )


def execute_shared_root(root, batch):
    fresh = prepare_shared_root(root)
    require(fresh == batch, "relocation batch changed after review")
    unresolved = uncovered_repairs(batch["repairs"])
    require(not unresolved, repair_authorization_request(unresolved))
    original_contents = {
        write_path: (root / next(
            (old_path for old_path, new_path in batch["mapping"].items()
             if new_path == write_path), write_path)).read_bytes()
        for write_path in batch["writes"]
    }
    moved = []
    try:
        for source, destination in batch["moves"]:
            (root / destination.parent).mkdir(parents=True, exist_ok=True)
            (root / source).rename(root / destination)
            moved.append((source, destination))
        for path, content in batch["writes"].items():
            (root / path).write_bytes(content)

        after = {}
        for source, destination in batch["moves"]:
            require(not (root / source).exists(), "old source remains: " + str(source))
            actual = shared_inventory(root, destination)
            expected = batch["before"][str(source)].copy()
            for old_path, new_path in batch["mapping"].items():
                if new_path == destination or new_path.is_relative_to(destination):
                    if new_path in batch["writes"]:
                        suffix = new_path.relative_to(destination).as_posix()
                        expected[suffix] = hashlib.sha256(batch["writes"][new_path]).hexdigest()
            require(actual == expected, "recursive inventory/hash mismatch: " + str(destination))
            after[str(source)] = actual
        check_shared_root(root)
        report = dict(
            moves=[list(map(str, pair)) for pair in batch["moves"]],
            before=batch["before"],
            after=after,
            repairs=batch["repairs"],
            tracked_files=batch["tracked_files"],
            index_paths=batch["index_paths"],
        )
        return report
    except Exception:
        for destination_path, content in original_contents.items():
            if (root / destination_path).is_file():
                (root / destination_path).write_bytes(content)
        for source, destination in reversed(moved):
            if (root / destination).exists() and not (root / source).exists():
                (root / source.parent).mkdir(parents=True, exist_ok=True)
                (root / destination).rename(root / source)
        for empty_directory in (
            root / SHARED_ARCHIVE / "lessons",
            root / SHARED_ARCHIVE / "runs",
            root / SHARED_ARCHIVE / "audits",
            root / SHARED_ARCHIVE,
        ):
            try:
                empty_directory.rmdir()
            except OSError:
                pass
        raise


def check_legacy(root, require_complete_inventory=False):
    mixed, rows = read_indexes(root)
    require(not mixed, "still mixed")
    seen, lesson_seen = set(), set()
    partition_names = {"runs": set(), "audits": set()}
    for row in rows:
        targets = LINK.findall(row[3])
        require(len(targets) == 1, "ambiguous evidence")
        basename = Path(targets[0]).parent.name
        ident, stamp, partition = parse_id(basename)
        require(row[:2] == [ident, stamp], "ID/timestamp not separate or mismatched")
        require(basename not in seen, "duplicate archived entry")
        seen.add(basename)
        partition_names[partition].add(basename)
        doc = ARCHIVE / partition / "README.md"
        require(local_target(root, doc, targets[0]) == ARCHIVE / partition / basename / Path(targets[0]).name,
                "wrong partition link")
        if row[5] != "not recorded":
            expected_lesson = os.path.relpath(
                LESSONS / ("lesson-" + basename + ".md"), doc.parent)
            require(LINK.findall(row[5]) == [expected_lesson]
                    and (root / LESSONS / ("lesson-" + basename + ".md")).is_file(),
                    "wrong or missing lesson association")
            lesson_seen.add(basename)
    if require_complete_inventory:
        for partition, names in partition_names.items():
            actual_names = {
                entry.name for entry in (root / ARCHIVE / partition).iterdir() if entry.is_dir()
            }
            require(actual_names == names, "partition folders/index entries differ: " + partition)
    fields, lessons = table((root / LESSONS / "README.md").read_text())
    require(fields == LESSON_FIELDS, "lesson columns")
    require({row[0] for row in lessons} == lesson_seen and len(lessons) == len(lesson_seen),
            "lesson associations")
    for row in lessons:
        require(row[3:5] == list(parse_id(row[0])[:2]), "prompting ID/timestamp mismatch")
        target = LINK.findall(row[5])
        require(len(target) == 1 and Path(target[0]).parent.name == row[0], "prompting run mismatch")
    if require_complete_inventory:
        actual_lessons = {
            entry.name for entry in (root / LESSONS).glob("lesson-*.md") if entry.is_file()
        }
        require(actual_lessons == {"lesson-" + row[0] + ".md" for row in lessons},
                "lesson files/index entries differ")
    for path in [ARCHIVE / "README.md", ARCHIVE / "runs/README.md",
                 ARCHIVE / "audits/README.md", LESSONS / "README.md"]:
        for target in LINK.findall((root / path).read_text()):
            resolved = local_target(root, path, target)
            require(resolved is None or (root / resolved).exists(), "broken index link: " + target)
    navigation = (root / ARCHIVE / "README.md").read_text()
    require("runs/README.md" in navigation and "audits/README.md" in navigation, "root navigation")
    return len(seen)


def check_shared_root(root):
    require((root / SHARED_ARCHIVE / "README.md").is_file(), "missing shared archive landing index")
    old_sources = [source for source, _ in SHARED_SOURCES]
    for source in old_sources:
        require(not (root / source).exists(), "old archive source remains: " + str(source))
    indexes = {
        "runs": SHARED_ARCHIVE / "runs/README.md",
        "audits": SHARED_ARCHIVE / "audits/README.md",
    }
    seen, lesson_seen = set(), set()
    exception_associations = read_owner_exception_associations(root)
    partition_names = {"runs": set(), "audits": set()}
    for partition, path in indexes.items():
        fields, rows = table((root / path).read_text())
        expected = RUN_FIELDS.copy()
        if partition == "audits":
            expected[0] = "Check ID"
        require(fields == expected, "unexpected " + partition + " index columns")
        for row in rows:
            require(len(row) == len(expected), "malformed " + partition + " index row")
            ident, stamp = row[:2]
            basename = ident + "-" + datetime.datetime.strptime(
                stamp, "%Y-%m-%d %H:%M").strftime("%Y%m%d-%H%M")
            parsed_id, parsed_stamp, actual_partition = parse_id(basename)
            require((parsed_id, parsed_stamp, actual_partition) == (ident, stamp, partition),
                    "record in wrong shared archive partition: " + basename)
            require(basename not in seen, "duplicate shared archive entry: " + basename)
            seen.add(basename)
            partition_names[partition].add(basename)
            evidence_targets = LINK.findall(row[3])
            require(len(evidence_targets) == 1,
                    "ambiguous shared archive evidence association: " + basename)
            evidence_path = local_target(root, path, evidence_targets[0])
            require(evidence_path is not None
                    and evidence_path.is_relative_to(SHARED_ARCHIVE / partition / basename)
                    and (root / evidence_path).is_file(),
                    "missing or misplaced archived evidence: " + basename)
            if row[5] != "not recorded":
                lesson_targets = LINK.findall(row[5])
                require(len(lesson_targets) == 1,
                        "ambiguous shared lesson association: " + basename)
                lesson_path = local_target(root, path, lesson_targets[0])
                require(lesson_path is not None
                        and lesson_path.parent == SHARED_LESSONS
                        and lesson_path.name.startswith("lesson-")
                        and (root / lesson_path).is_file(),
                        "missing or misplaced archived lesson: " + basename)
                lesson_id = lesson_path.name[len("lesson-"):-len(".md")]
                require(lesson_path.name.endswith(".md"),
                        "malformed shared lesson basename: " + basename)
                require(lesson_id == basename
                        or (basename, lesson_id) in exception_associations,
                        "unapproved continuation lesson association: " + basename)
                lesson_seen.add(lesson_id)
            require(valid_token_cost(row[6]), "invalid shared token-cost value: " + basename)
    for partition, names in partition_names.items():
        actual_names = {
            entry.name for entry in (root / SHARED_ARCHIVE / partition).iterdir()
            if entry.is_dir()
        }
        require(actual_names == names, "shared partition folders/index entries differ: " + partition)

    lesson_fields, lessons = table((root / SHARED_LESSONS / "README.md").read_text())
    require(lesson_fields == LESSON_FIELDS, "unexpected shared lesson-index columns")
    require({row[0] for row in lessons} == lesson_seen and len(lessons) == len(lesson_seen),
            "shared lesson/run associations differ")
    for row in lessons:
        basename = row[0]
        parsed_id, parsed_stamp, partition = parse_id(basename)
        require(row[3:5] == [parsed_id, parsed_stamp], "shared lesson ID/timestamp mismatch")
        archived_lesson = SHARED_LESSONS / ("lesson-" + basename + ".md")
        require(LINK.findall(row[2]) == ["lesson-" + basename + ".md"]
                and (root / archived_lesson).is_file(),
                "missing shared archived lesson: " + basename)
        run_targets = LINK.findall(row[5])
        require(len(run_targets) == 1, "ambiguous shared prompting-run link: " + basename)
        run_path = local_target(root, SHARED_LESSONS / "README.md", run_targets[0])
        require(run_path is not None and run_path.is_relative_to(
            SHARED_ARCHIVE / partition / basename) and (root / run_path).is_file(),
            "missing shared prompting run: " + basename)
    actual_lessons = {
        entry.name for entry in (root / SHARED_LESSONS).glob("lesson-*.md") if entry.is_file()
    }
    require(actual_lessons == {"lesson-" + row[0] + ".md" for row in lessons},
            "shared lesson files/index entries differ")

    landing = SHARED_ARCHIVE / "README.md"
    landing_text = (root / landing).read_text()
    for required in ("runs/README.md", "audits/README.md", "lessons/README.md"):
        require(required in landing_text, "shared landing index omits " + required)
    for path in [landing, *indexes.values(), SHARED_LESSONS / "README.md"]:
        for target in LINK.findall((root / path).read_text()):
            resolved = local_target(root, path, target)
            require(resolved is None or (root / resolved).exists(),
                    "broken shared index link: " + str(path) + " -> " + target)
    if exception_associations:
        run_index_text = (root / indexes["runs"]).read_text()
        lesson_index_text = (root / (SHARED_LESSONS / "README.md")).read_text()
        for report in set(exception_associations.values()):
            for index_path, index_text in ((indexes["runs"], run_index_text),
                                           (SHARED_LESSONS / "README.md", lesson_index_text)):
                expected_link = os.path.relpath(Path(report), index_path.parent)
                require(expected_link in LINK.findall(index_text),
                        "owner-exception report is not discoverable from "
                        + str(index_path) + ": " + report)
    return len(seen)


def check(root):
    if (root / SHARED_ARCHIVE / "README.md").is_file():
        return check_shared_root(root)
    return check_legacy(root)


def verify_shared_report(root, report):
    require(report.get("index_paths") == SHARED_INDEX_PATHS,
            "relocation report index manifest mismatch")
    for source, destination in report["moves"]:
        source_path = Path(source)
        destination_path = Path(destination)
        require(not (root / source_path).exists(), "old source remains: " + source)
        require(shared_inventory(root, destination_path) == report["after"][source],
                "after inventory/hash differs from report: " + destination)
        require(set(report["before"][source]) == set(report["after"][source]),
                "recursive inventory differs: " + source)
    check_shared_root(root)
    for repair in report["repairs"]:
        document = Path(repair["document"])
        require((root / document).is_file(), "repaired document missing: " + str(document))
        resolved = local_target(root, document, repair["new"])
        require(resolved is None or (root / resolved).exists(),
                "repaired link target missing: " + repair["new"])
    return len(report["moves"])


def exception_report_text(manifest, candidates):
    exception = manifest["owner_exception"]
    lines = [
        "# Owner-requested archive exception — Agent-T36 canonical batch",
        "",
        "This report records relocation only; it does not change run outcomes, lesson dispositions, ticket status, or unresolved eligibility blockers.",
        "",
        "## Owner authorization and normal eligibility",
        "",
        f"Owner request: {exception['authorization']}",
        "",
        "The seven named Agent-T14 runs are one continuation chain. Under normal eligibility, the chain is not archiveable because its first six outcomes are stopped or awaiting-human, several legs have no Evaluator verdict, Agent-T14-20261110-1726 has a revise verdict, and the earlier legs have no same-basename lesson. The latest T14 leg is done with a passing Evaluator verdict and its continuation lesson analyzes the earlier chain. Agent-T34 and Agent-T35 are separately normally eligible: each is done, has a passing Evaluator verdict, and has its own explicit no-proposals lesson.",
        "",
        "## Run-by-run record",
        "",
        "| Run | Source path | Outcome | Evaluator evidence | Lesson association | Eligibility decision and blockers |",
        "| --- | --- | --- | --- | --- | --- |",
    ]
    for candidate in candidates:
        name = candidate["basename"]
        _, evaluation, lesson_name = OWNER_EXCEPTION_EXPECTATIONS[name]
        if name.startswith("Agent-T14-") and name != OWNER_EXCEPTION_RUNS[6]:
            lesson_state = f"continuation lesson {lesson_name}; no same-basename lesson"
            if evaluation == "not recorded":
                evaluator_state = "not recorded; no verdict artifact"
            else:
                evaluator_state = f"evaluator-verdict-1.md: {evaluation}"
            blockers = "owner exception: unfinished outcome and/or incomplete evaluation/learning evidence; preserved unchanged"
        elif name == OWNER_EXCEPTION_RUNS[6]:
            lesson_state = f"same-basename continuation lesson {lesson_name}; analyzes earlier chain"
            evaluator_state = "evaluator-verdict-1.md: pass"
            blockers = "eligible latest leg; earlier chain blockers remain"
        else:
            lesson_state = f"same-basename explicit no-proposals lesson {lesson_name}"
            evaluator_state = "evaluator-verdict-1.md: pass"
            blockers = "normally eligible; no owner exception applied"
        lines.append(
            f"| `{name}` | `harness/runs/{name}/` | `{candidate['outcome']}` | "
            f"{evaluator_state} | `{lesson_state}` | {blockers} |")
    lines.extend([
        "",
        "## Unresolved blockers",
        "",
        "The six earlier T14 outcomes remain stopped or awaiting-human exactly as recorded; the Agent-T14-20261110-1726 Evaluator revise is not a pass; any missing Evaluator verdict, response, or same-basename lesson remains unavailable and is not reconstructed. The T14 continuation lesson is associated with each earlier run only because it explicitly analyzes the chain. Archival does not resolve any blocker or imply acceptance.",
        "",
        "The exact T14 chain covered by this exception is:",
        "",
        *[f"- `harness/runs/{name}/`" for name in OWNER_EXCEPTION_RUNS[:7]],
        "",
    ])
    return "\n".join(lines)


def read_owner_exception_associations(root):
    associations = {}
    report_root = root / Path("harness/runs/archive")
    for report_path in sorted(report_root.glob("exception-*.md")):
        text = report_path.read_text()
        if not text.startswith("# Owner-requested archive exception — Agent-T36"):
            continue
        fields, rows = table(text)
        require(fields == ["Run", "Source path", "Outcome", "Evaluator evidence",
                           "Lesson association", "Eligibility decision and blockers"],
                "unexpected Agent-T36 exception report table")
        require([row[0].strip("`") for row in rows] == list(OWNER_EXCEPTION_RUNS),
                "owner-exception report does not list the exact reviewed batch")
        for row in rows:
            run_name = row[0].strip("`")
            lesson_match = re.search(r"(Agent-T[0-9]+-[0-9]{8}-[0-9]{4})", row[4])
            require(lesson_match is not None, "malformed exception lesson association")
            lesson_name = lesson_match.group(1)
            parse_id(run_name)
            parse_id(lesson_name)
            expected_outcome, expected_evaluation, expected_lesson = \
                OWNER_EXCEPTION_EXPECTATIONS[run_name]
            require(row[1].strip("`") == f"harness/runs/{run_name}/"
                    and row[2].strip("`") == expected_outcome
                    and lesson_name == expected_lesson,
                    "owner-exception report altered a recorded run field: " + run_name)
            expected_text = {
                "not recorded": "not recorded; no verdict artifact",
                "revise": "evaluator-verdict-1.md: revise",
                "pass": "evaluator-verdict-1.md: pass",
            }[expected_evaluation]
            require(expected_text in row[3],
                    "owner-exception report altered Evaluator evidence: " + run_name)
            if run_name.startswith("Agent-T14-"):
                require(lesson_name == OWNER_EXCEPTION_RUNS[6],
                        "invalid continuation association in owner-exception report")
            else:
                require(lesson_name == run_name,
                        "non-T14 run has a mismatched lesson association")
                continue
            key = (run_name, lesson_name)
            require(key not in associations, "duplicate owner-exception association")
            associations[key] = str(report_path.relative_to(root))
    return associations


def recorded_outcome(run_log, name, expected_outcome):
    """Read the recorded closeout outcome without guessing from arbitrary prose."""
    outcome_lines = re.findall(r"^Outcome: ([^\r\n]+)$", run_log, re.MULTILINE)
    final_merged_closeouts = re.findall(
        r"^2026-11-11T09:42:06\+0100: Fast-forwarded `ticket/Agent-T34` to the "
        r"verified `main` merge commit with `git merge --ff-only main`; no "
        r"additional merge commit was created\. Final accepted outcome is "
        r"`done`; the ticket branch and `main` contain the same accepted "
        r"history\. The final run-record commit will be `Record Agent-T34 main "
        r"merge verification`\.$",
        run_log, re.MULTILINE)
    final_closeouts = re.findall(
        r"^.*Final accepted outcome is `([^`]+)`; (?:the )?ticket outcome is "
        r"`([^`]+)`.*$",
        run_log, re.MULTILINE)
    if final_merged_closeouts:
        require(name == "Agent-T34-20261111-0921"
                and len(final_merged_closeouts) == 1
                and not final_closeouts
                and expected_outcome == "done"
                and outcome_lines in ([], ["done"]),
                "conflicting or ambiguous recorded final outcome: " + name)
        return
    if final_closeouts:
        require(len(final_closeouts) == 1
                and all(outcome == expected_outcome
                        for outcome in (*final_closeouts[0], *outcome_lines)),
                "conflicting or ambiguous recorded final outcome: " + name)
        if not outcome_lines:
            require(name == "Agent-T34-20261111-0921",
                    "missing explicit recorded outcome: " + name)
            outcome_lines = [final_closeouts[0][0]]
    require(outcome_lines == [expected_outcome],
            "candidate outcome differs from the recorded run outcome: " + name)


def recorded_verdict(verdict_text):
    """Accept the recorded Verdict heading layouts used by this exact batch."""
    matches = re.findall(
        r"^\s*(?:[-*]\s*)?\*\*Verdict(?::\*\*|:\s*)\s*([A-Za-z-]+)"
        r"(?:\.)?(?:\*\*)?\s*$",
        verdict_text, re.MULTILINE)
    require(len(matches) == 1, "missing or ambiguous Evaluator Verdict line")
    return matches[0].lower()


def validate_lesson_disposition(lesson_name, lesson_text, disposition):
    """Bind the indexed disposition to the lesson's own authoritative status."""
    if lesson_name != OWNER_EXCEPTION_RUNS[6]:
        require(re.search(r"^## No proposals\s*$", lesson_text, re.MULTILINE) is not None
                and re.search(r"^## Proposal [1-9][0-9]*\b",
                              lesson_text, re.MULTILINE) is None
                and "no proposals" in disposition.lower(),
                "normal lesson disposition contradicts lesson evidence: " + lesson_name)
        return

    proposal_ids = set(re.findall(
        r"^## Proposal ([1-9][0-9]*)\b", lesson_text, re.MULTILINE))
    status_section = re.search(
        r"^## Application Status\s*$([\s\S]*?)(?=^## |\Z)",
        lesson_text, re.MULTILINE)
    require(proposal_ids and status_section is not None,
            "T14 lesson is missing proposal/Application Status evidence")
    status_entries = re.findall(
            r"^\s*[-*]\s*Proposal ([1-9][0-9]*):\s*"
            r"(applied|declined|inapplicable)\b",
            status_section.group(1), re.MULTILINE | re.IGNORECASE)
    statuses = {number: status.lower() for number, status in status_entries}
    require(len(statuses) == len(status_entries) and set(statuses) == proposal_ids,
            "T14 lesson Application Status is incomplete or ambiguous")
    claimed_entries = re.findall(
            r"\bProposal ([1-9][0-9]*)\s+"
            r"(applied|declined|inapplicable)\b",
            disposition, re.IGNORECASE)
    claimed_statuses = {number: status.lower() for number, status in claimed_entries}
    require(len(claimed_statuses) == len(claimed_entries)
            and claimed_statuses == statuses,
            "manifest lesson disposition contradicts Application Status evidence: "
            + lesson_name)


def archive_exception_manifest(root, manifest):
    """Preflight the exact Agent-T36 batch and calculate every write without mutation."""
    root = root.resolve()
    require(isinstance(manifest, dict)
            and set(manifest) == {"owner_exception", "runs", "lessons"},
            "exception manifest must contain owner_exception, runs, and lessons")
    exception = manifest["owner_exception"]
    require(isinstance(exception, dict)
            and set(exception) == {"report_path", "authorization"}
            and isinstance(exception["authorization"], str)
            and "Agent-T14" in exception["authorization"]
            and "Agent-T34" in exception["authorization"]
            and "Agent-T35" in exception["authorization"],
            "missing exact owner authorization for the named batch")
    report_path = Path(exception["report_path"])
    require(re.fullmatch(r"harness/runs/archive/exception-[0-9]{8}-[0-9]{4}\.md",
                         str(report_path)) is not None,
            "exception report must have a unique exception-YYYYMMDD-HHMM name")
    report_directory = root / report_path.parent
    require(report_directory.is_dir(), "owner-exception report directory is missing")
    require(all(not (root / ancestor).is_symlink() for ancestor in report_path.parents),
            "owner-exception report directory must not traverse symlinks")
    report_destination = root / report_path
    require(report_directory.resolve(strict=True) == report_directory
            and report_destination.resolve(strict=False) == report_directory / report_path.name,
            "owner-exception report resolves outside the intended directory")
    require(not os.path.lexists(report_destination), "owner-exception report collision")
    shared_check_ignored(root, report_path)

    check_shared_root(root)
    candidates = manifest["runs"]
    require(isinstance(candidates, list)
            and [candidate.get("basename") for candidate in candidates] == list(OWNER_EXCEPTION_RUNS),
            "exception batch must contain exactly the nine named runs in chain order")
    expected_lessons = {
        "Agent-T14-20261110-1544": "Agent-T14-20261110-1805",
        "Agent-T14-20261110-1552": "Agent-T14-20261110-1805",
        "Agent-T14-20261110-1618": "Agent-T14-20261110-1805",
        "Agent-T14-20261110-1641": "Agent-T14-20261110-1805",
        "Agent-T14-20261110-1719": "Agent-T14-20261110-1805",
        "Agent-T14-20261110-1726": "Agent-T14-20261110-1805",
        "Agent-T14-20261110-1805": "Agent-T14-20261110-1805",
        "Agent-T34-20261111-0921": "Agent-T34-20261111-0921",
        "Agent-T35-20261111-0951": "Agent-T35-20261111-0951",
    }
    plan_text = (root / "harness/plan.md").read_text()
    for ticket_id in ("Agent-T14", "Agent-T34", "Agent-T35"):
        require((root / f"harness/tickets/done/{ticket_id}.md").is_file(),
                "canonical completed ticket is missing: " + ticket_id)
        done_row = re.compile(
            rf"^\|\s*\[{ticket_id}\]\(tickets/done/{ticket_id}\.md\)\s*\|\s*done\s*\|",
            re.MULTILINE)
        require(done_row.search(plan_text) is not None,
                "canonical ticket is not indexed done: " + ticket_id)
    moves, mapping, before, tracked_files = [], {}, {}, []
    run_destinations = {}
    for candidate in candidates:
        name = candidate["basename"]
        expected_outcome, expected_evaluation, expected_lesson = OWNER_EXCEPTION_EXPECTATIONS[name]
        require(set(candidate) == {"basename", "outcome", "evaluation", "source",
                                   "evidence", "lesson", "token_cost", "disposition",
                                   "eligibility"},
                "unexpected run-candidate fields: " + name)
        require(candidate["outcome"] == expected_outcome
                and candidate["evaluation"] == expected_evaluation,
                "recorded outcome/evaluation evidence mismatch: " + name)
        require(candidate["token_cost"] == "not recorded",
                "token-cost value must remain not recorded: " + name)
        require(candidate["evidence"] == "run.log",
                "expected run.log evidence: " + name)
        require(candidate["source"] == f"harness/runs/{name}",
                "unexpected run source: " + name)
        source = Path(candidate["source"])
        run_log = root / Path(candidate["source"]) / "run.log"
        require(run_log.is_file(), "missing canonical run log: " + name)
        recorded_outcome(run_log.read_text(), name, expected_outcome)
        require(candidate["lesson"] == f"harness/lessons/lesson-{expected_lesson}.md",
                "wrong lesson association: " + name)
        same_basename_lesson = (root / "harness/lessons"
                                / f"lesson-{name}.md")
        if expected_lesson == name:
            require(same_basename_lesson.is_file(),
                    "missing same-basename lesson: " + name)
        else:
            require(not same_basename_lesson.exists(),
                    "earlier chain leg must not have a placeholder lesson: " + name)
        verdicts = sorted((root / source).glob("evaluator-verdict-*.md"))
        if expected_evaluation == "not recorded":
            require(not verdicts, "unexpected Evaluator verdict artifact: " + name)
        else:
            require([path.name for path in verdicts] == ["evaluator-verdict-1.md"],
                    "missing, duplicate, or unexpected Evaluator verdict artifact: " + name)
            verdict_text = verdicts[0].read_text()
            require(recorded_verdict(verdict_text) == expected_evaluation,
                    "Evaluator verdict artifact does not match manifest: " + name)
        require(isinstance(candidate["disposition"], str) and candidate["disposition"].strip(),
                "missing lesson disposition: " + name)
        expected_eligibility = "owner-exception" if name.startswith("Agent-T14-") else "normal"
        require(candidate["eligibility"] == expected_eligibility,
                "wrong eligibility class: " + name)
        if expected_eligibility == "normal":
            require(candidate["outcome"] == "done" and candidate["evaluation"] == "pass"
                    and "no proposals" in candidate["disposition"].lower(),
                    "Agent-T34/T35 require normal passing eligibility and no-proposals lessons")

        destination = SHARED_ARCHIVE / "runs" / name
        require((root / source).is_dir() and not (root / source).is_symlink(),
                "missing or symlinked run source: " + str(source))
        require(not os.path.lexists(root / destination),
                "run destination collision: " + str(destination))
        snapshot = shared_inventory(root, source)
        before[str(source)] = snapshot
        for relative, kind in snapshot.items():
            source_path = source if relative == "." else source / relative
            destination_path = destination if relative == "." else destination / relative
            shared_check_ignored(root, source_path)
            shared_check_ignored(root, destination_path)
            if kind != "directory":
                shared_check_tracked(root, source_path)
                tracked_files.append(str(source_path))
            mapping[source_path] = destination_path
        require((root / source / candidate["evidence"]).is_file(),
                "missing run evidence: " + name)
        run_destinations[name] = destination
        moves.append((source, destination))

    expected_lesson_names = sorted(set(expected_lessons.values()))
    require(isinstance(manifest["lessons"], list)
            and [lesson.get("basename") for lesson in manifest["lessons"]] == expected_lesson_names,
            "lesson batch must contain exactly the T14 continuation, T34, and T35 lessons")
    lesson_candidates = {lesson["basename"]: lesson for lesson in manifest["lessons"]}
    lesson_dispositions = {}
    for lesson_name in expected_lesson_names:
        lesson = lesson_candidates[lesson_name]
        require(set(lesson) == {"basename", "source", "disposition"}
                and lesson["source"] == f"harness/lessons/lesson-{lesson_name}.md",
                "unexpected lesson source: " + lesson_name)
        associated = [candidate for candidate in candidates
                      if expected_lessons[candidate["basename"]] == lesson_name]
        disposition = associated[0]["disposition"]
        require(all(candidate["disposition"] == disposition for candidate in associated),
                "mismatched disposition for shared lesson: " + lesson_name)
        require(lesson["disposition"] == disposition,
                "lesson disposition does not match run association: " + lesson_name)
        source = Path(lesson["source"])
        lesson_text = (root / source).read_text() if (root / source).is_file() else ""
        validate_lesson_disposition(lesson_name, lesson_text, disposition)
        if lesson_name == OWNER_EXCEPTION_RUNS[6]:
            require("## Application Status" in lesson_text
                    and OWNER_EXCEPTION_RUNS[5] in lesson_text
                    and OWNER_EXCEPTION_RUNS[3] in lesson_text
                    and OWNER_EXCEPTION_RUNS[4] in lesson_text,
                    "T14 continuation lesson does not evidence the earlier chain")
        else:
            require("## No proposals" in lesson_text,
                    "normal T34/T35 lesson is not explicitly no-proposals: " + lesson_name)
        destination = SHARED_LESSONS / source.name
        require((root / source).is_file() and not (root / source).is_symlink(),
                "missing or symlinked lesson source: " + str(source))
        require(not os.path.lexists(root / destination),
                "lesson destination collision: " + str(destination))
        shared_check_ignored(root, source)
        shared_check_ignored(root, destination)
        shared_check_tracked(root, source)
        tracked_files.append(str(source))
        before[str(source)] = shared_inventory(root, source)
        mapping[source] = destination
        moves.append((source, destination))
        lesson_dispositions[lesson_name] = disposition

    authorized_counts = {}
    writes, raw_repairs, link_checks, preexisting_unresolved = {}, [], [], []
    for absolute in sorted((root / "harness").rglob("*")):
        if not absolute.is_file() or absolute.suffix not in (".md", ".log"):
            continue
        old_document = absolute.relative_to(root)
        new_document = mapping.get(old_document, old_document)
        moved_document = old_document != new_document
        original = absolute.read_bytes()
        text = original.decode("utf-8")
        replacements = []
        for match in LINK.finditer(text):
            old_target = match.group(1)
            exact = (old_document, old_target)
            allowed = [key for key in OWNER_EXCEPTION_TICKET_REPAIRS
                       if key[0] == old_document and key[1] == old_target]
            if allowed:
                require(len(allowed) == 1 and moved_document,
                        "authorized ticket repair source is not in the moved batch: "
                        + str(old_document))
                repair_key = allowed[0]
                new_target = repair_key[2]
                resolved = local_target(root, new_document, new_target)
                require(resolved is not None and (root / resolved).is_file(),
                        "authorized ticket target is missing: " + new_target)
                replacements.append((match.start(1), match.end(1), new_target,
                                     old_target, "owner-authorized-ticket"))
                authorized_counts[repair_key] = authorized_counts.get(repair_key, 0) + 1
                link_checks.append((new_document, new_target, resolved))
                continue
            resolved = local_target(root, old_document, old_target)
            if resolved is None:
                continue
            if not (root / resolved).exists():
                if moved_document:
                    preexisting_unresolved.append(dict(
                        document=str(old_document), target=old_target))
                continue
            target_moved = resolved in mapping
            if not moved_document and not target_moved:
                continue
            expected_target = mapping.get(resolved, resolved)
            after_target = ((root / new_document.parent / old_target.split("#", 1)[0])
                            .resolve())
            require(after_target.is_relative_to(root),
                    "relocated link escapes repository: " + old_target)
            if after_target.relative_to(root) != expected_target:
                require(not resolved.is_relative_to(Path("harness/tickets"))
                        and not expected_target.is_relative_to(Path("harness/tickets")),
                        "unlisted ticket-link repair: " + str(old_document) + " -> " + old_target)
                fragment = "#" + old_target.split("#", 1)[1] if "#" in old_target else ""
                new_target = os.path.relpath(expected_target, new_document.parent) + fragment
                category = "relocation-only"
                replacements.append((match.start(1), match.end(1), new_target,
                                     old_target, category))
                resolved_after = expected_target
            else:
                new_target = old_target
                resolved_after = expected_target
            link_checks.append((new_document, new_target, resolved_after))
        for start, end, new_target, old_target, category in reversed(replacements):
            text = text[:start] + new_target + text[end:]
            raw_repairs.append(dict(
                source_document=str(old_document),
                document=str(new_document),
                old=old_target,
                new=new_target,
                category=category,
            ))
        if replacements:
            writes[new_document] = text.encode("utf-8")

    require(authorized_counts == OWNER_EXCEPTION_TICKET_REPAIRS,
            "owner-authorized ticket-link set or occurrence count differs: "
            + repr(authorized_counts))
    repair_counts = {}
    for repair in raw_repairs:
        key = (repair["source_document"], repair["document"], repair["old"],
               repair["new"], repair["category"])
        repair_counts[key] = repair_counts.get(key, 0) + 1
    repairs = [
        dict(source_document=source_document, document=document, old=old, new=new,
             category=category, occurrence_count=count)
        for (source_document, document, old, new, category), count
        in sorted(repair_counts.items())
    ]
    authorized_repairs = [repair for repair in repairs
                          if repair["category"] == "owner-authorized-ticket"]
    require(sum(repair["occurrence_count"] for repair in authorized_repairs) == 16
            and len(authorized_repairs) == 13,
            "expected exactly 13 authorized mappings and 16 occurrences")

    run_index = SHARED_ARCHIVE / "runs/README.md"
    lesson_index = SHARED_LESSONS / "README.md"
    run_fields, run_rows = table((root / run_index).read_text())
    lesson_fields, lesson_rows = table((root / lesson_index).read_text())
    require(run_fields == RUN_FIELDS and lesson_fields == LESSON_FIELDS,
            "unexpected shared archive index schema")
    require(not any(row[0] == candidate["basename"].rsplit("-", 2)[0]
                    and row[1] == datetime.datetime.strptime(
                        "-".join(candidate["basename"].rsplit("-", 2)[1:]),
                        "%Y%m%d-%H%M").strftime("%Y-%m-%d %H:%M")
                    for row in run_rows for candidate in candidates),
            "duplicate run index entry in exception batch")
    for candidate in candidates:
        name = candidate["basename"]
        ident, stamp, _ = parse_id(name)
        lesson_name = expected_lessons[name]
        lesson_path = SHARED_LESSONS / f"lesson-{lesson_name}.md"
        run_path = run_destinations[name]
        run_rows.append([
            ident, stamp, f"`harness/runs/{name}/`",
            link(root, run_index, run_path / "run.log", "run log"),
            candidate["outcome"],
            link(root, run_index, lesson_path, "lesson"),
            candidate["token_cost"],
        ])
    for lesson_name in expected_lesson_names:
        ident, stamp, _ = parse_id(lesson_name)
        lesson_path = SHARED_LESSONS / f"lesson-{lesson_name}.md"
        prompting_run = SHARED_ARCHIVE / "runs" / lesson_name
        lesson_rows.append([
            lesson_name, f"`harness/lessons/lesson-{lesson_name}.md`",
            link(root, lesson_index, lesson_path, "lesson"),
            ident, stamp,
            link(root, lesson_index, prompting_run / "run.log", "run"),
            lesson_dispositions[lesson_name],
        ])
    run_text = rewrite_index_table(
        (root / run_index).read_text(), run_fields, run_rows,
        f"\nOwner-requested Agent-T14 continuation exception: earlier outcomes and incomplete/revise Evaluator evidence remain unresolved; see [{report_path.name}]({os.path.relpath(report_path, run_index.parent)}). Archival is relocation only.\n")
    lesson_text = rewrite_index_table(
        (root / lesson_index).read_text(), lesson_fields, lesson_rows,
        f"\nOwner-requested Agent-T14 continuation exception: the later lesson is associated with each analyzed chain leg; no earlier lesson is fabricated and no blocker is resolved. See [{report_path.name}]({os.path.relpath(report_path, lesson_index.parent)}).\n")
    writes[run_index] = run_text.encode("utf-8")
    writes[lesson_index] = lesson_text.encode("utf-8")

    report_text = exception_report_text(manifest, candidates)
    report_bytes = report_text.encode("utf-8")
    expected_after = {}
    for source, destination in moves:
        expected = before[str(source)].copy()
        for path, data in writes.items():
            if path == destination or path.is_relative_to(destination):
                suffix = path.relative_to(destination).as_posix()
                expected[suffix] = hashlib.sha256(data).hexdigest()
        expected_after[str(source)] = expected
    for document, target, resolved in link_checks:
        if document in writes:
            document_text = writes[document].decode("utf-8")
        else:
            document_text = (root / document).read_text()
        link_targets = LINK.findall(document_text)
        require(target in link_targets,
                "planned relocated link is missing from resulting document: "
                + str(document) + " -> " + target)
        require((root / resolved).exists() or resolved in mapping.values(),
                "relocated link target will be missing: " + str(document) + " -> " + target)

    return dict(
        manifest=manifest,
        moves=moves,
        mapping=mapping,
        before=before,
        after=expected_after,
        writes=writes,
        repairs=repairs,
        tracked_files=tracked_files,
        link_checks=link_checks,
        preexisting_unresolved=preexisting_unresolved,
        report_path=report_path,
        report_bytes=report_bytes,
        index_paths=[str(run_index), str(lesson_index)],
        candidate_names=list(OWNER_EXCEPTION_RUNS),
    )


def rewrite_index_table(text, fields, rows, note):
    lines = text.splitlines(keepends=True)
    start = next(index for index, line in enumerate(lines) if line.startswith("|"))
    end = start
    while end < len(lines) and lines[end].startswith("|"):
        end += 1
    table_text = (f"| " + " | ".join(fields) + " |\n"
                  + "| " + " | ".join("---" for _ in fields) + " |\n"
                  + "".join("| " + " | ".join(row) + " |\n" for row in rows))
    return "".join(lines[:start]) + table_text + "".join(lines[end:]) + note


def execute_archive_exception(root, batch, runtime_report_path=None):
    """Write the owner report first, then move the reviewed exact batch atomically."""
    fresh = archive_exception_manifest(root, batch["manifest"])
    require(fresh == batch, "exception batch changed after review")
    runtime_report_path = Path(runtime_report_path) if runtime_report_path is not None else None
    if runtime_report_path is not None:
        parts = runtime_report_path.parts
        require(not runtime_report_path.is_absolute()
                and ".." not in parts
                and len(parts) == 5
                and parts[:2] == ("harness", "runs")
                and parts[3] == "evidence"
                and parts[4] not in ("", ".", ".."),
                "runtime report must be a direct child of the active run's evidence directory")
        parse_id(parts[2])
        resolved_root = root.resolve(strict=True)
        active_run = resolved_root / "harness" / "runs" / parts[2]
        evidence_dir = active_run / "evidence"
        require(active_run.is_dir() and evidence_dir.is_dir(),
                "active run's evidence directory is missing: " + str(runtime_report_path.parent))
        require(active_run.resolve(strict=True) == active_run
                and evidence_dir.resolve(strict=True) == evidence_dir,
                "active run's evidence directory must not traverse symlinks")
        report_destination = resolved_root / runtime_report_path
        resolved_destination = report_destination.resolve(strict=False)
        require(resolved_destination == evidence_dir / parts[4],
                "runtime report resolves outside the active run's evidence directory")
        require(not os.path.lexists(report_destination),
                "runtime report collision: " + str(runtime_report_path))
        shared_check_ignored(root, runtime_report_path)
    report = dict(
        moves=[list(map(str, pair)) for pair in batch["moves"]],
        before=batch["before"],
        after=batch["after"],
        repairs=batch["repairs"],
        tracked_files=batch["tracked_files"],
        preexisting_unresolved=batch["preexisting_unresolved"],
        report_path=str(batch["report_path"]),
        index_paths=batch["index_paths"],
        authorized_mappings=13,
        authorized_occurrences=16,
    )
    original_contents = {
        path: (root / next((source for source, destination in batch["mapping"].items()
                            if destination == path), path)).read_bytes()
        for path in batch["writes"]
    }
    moved = []
    report_path = batch["report_path"]
    try:
        (root / report_path).write_bytes(batch["report_bytes"])
        if runtime_report_path is not None:
            (root / runtime_report_path).write_text(json.dumps(report, indent=2) + "\n")
        for source, destination in batch["moves"]:
            (root / destination.parent).mkdir(parents=True, exist_ok=True)
            (root / source).rename(root / destination)
            moved.append((source, destination))
        for path, content in batch["writes"].items():
            (root / path).write_bytes(content)
        for source, destination in batch["moves"]:
            require(not (root / source).exists() and (root / destination).exists(),
                    "source/destination state mismatch: " + str(source))
            actual = shared_inventory(root, destination)
            require(actual == batch["after"][str(source)],
                    "recursive inventory/hash mismatch: " + str(destination))
        for document, target, expected in batch["link_checks"]:
            resolved = local_target(root, document, target)
            require(resolved == expected and (root / resolved).exists(),
                    "link failed after relocation: " + str(document) + " -> " + target)
        checked = check_shared_root(root)
        require(checked >= len(OWNER_EXCEPTION_RUNS),
                "not all named runs are discoverable after relocation")
        return report
    except Exception:
        for path, content in original_contents.items():
            if (root / path).is_file():
                (root / path).write_bytes(content)
        for source, destination in reversed(moved):
            if (root / destination).exists() and not (root / source).exists():
                (root / source.parent).mkdir(parents=True, exist_ok=True)
                (root / destination).rename(root / source)
        (root / report_path).unlink(missing_ok=True)
        if runtime_report_path is not None:
            (root / runtime_report_path).unlink(missing_ok=True)
        raise


def verify_report(root, report):
    check(root)
    _, rows = read_indexes(root)
    for candidate, (source, dest) in zip(report["candidates"], report["moves"]):
        name = candidate["basename"]
        ident, stamp, partition = parse_id(name)
        require(not (root / source).exists(), "original source still exists")
        require(inventory(root, Path(dest)) == report["after"][name], "reported hashes/inventory differ")
        require(set(report["before"][name]) == set(report["after"][name]), "recursive inventory changed")
        matches = [row for row in rows if row[:2] == [ident, stamp]]
        require(len(matches) == 1, "original index entry not mapped exactly once")
        row = matches[0]
        require(row[2] == candidate.get("original", f"`harness/runs/{name}/`")
                and row[4] == candidate["outcome"]
                and row[6] == candidate.get("token_cost", "not recorded"),
                "original location/outcome/token cost changed")
        resolved = local_target(root, ARCHIVE / partition / "README.md", LINK.findall(row[3])[0])
        require(resolved == Path(dest) / candidate["evidence"], "evidence association changed")
        for path, digest in report["before"][name].items():
            if digest != report["after"][name][path]:
                require(any(r["document"] == str(Path(dest) / path) for r in report["repairs"]),
                        "hash difference without exact link repair")
    for path, digest in report["lessons_after"].items():
        require(hashlib.sha256((root / path).read_bytes()).hexdigest() == digest, "lesson hash mismatch")
        if digest != report["lessons_before"][path]:
            require(any(r["document"] == path for r in report["repairs"]), "unauthorized lesson change")
    for repair in report["repairs"]:
        require((root / repair["document"]).exists(), "repair document missing")
        resolved = local_target(root, Path(repair["document"]), repair["new"])
        require(resolved is None or (root / resolved).exists(), "repair target missing")
    return len(report["candidates"])


# These small fixture oracles exercise the written contract's evidence distinctions.
# They are test-only examples and are not used by the archive command or a live agent.
def fixture_lesson_eligible(lesson):
    if lesson.get("mixed") or lesson.get("ambiguous") or lesson.get("pending"):
        return False
    proposals = lesson.get("proposals", [])
    if not proposals:
        return lesson.get("explicit_no_proposals") is True
    for proposal in proposals:
        disposition = proposal.get("authoritative_disposition")
        if proposal.get("verified_current_owner_evidence") is True:
            continue
        if disposition not in ("declined", "inapplicable"):
            return False
    return True


def fixture_evaluators_match(dispatches, verdicts):
    if not dispatches:
        return False
    dispatch_numbers = [dispatch.get("number") for dispatch in dispatches]
    verdict_numbers = [verdict.get("number") for verdict in verdicts]
    if dispatch_numbers != list(range(1, len(dispatches) + 1)):
        return False
    if len(verdict_numbers) != len(set(verdict_numbers)) or set(verdict_numbers) != set(dispatch_numbers):
        return False
    by_number = {verdict["number"]: verdict for verdict in verdicts}
    required = ("reviewed", "response", "verdict", "check_results")
    for dispatch in dispatches:
        verdict = by_number[dispatch["number"]]
        if any(not dispatch.get(field) or dispatch.get(field) != verdict.get(field)
               for field in required):
            return False
    return True


def fixture_one_off_eligible(run):
    required_artifacts = {"run-record", "all-pass-handoffs", "evaluations",
                          "reports", "metrics", "human-acceptance-and-stop-records"}
    if run.get("closeout") != "done" or not required_artifacts <= set(run.get("closeout_artifacts", [])):
        return False
    ticket = run.get("ticket", {})
    if ticket.get("status") != "done" or not ticket.get("path", "").startswith("harness/tickets/done/"):
        return False
    if not fixture_evaluators_match(run.get("dispatches", []), run.get("verdicts", [])):
        return False
    lesson_ok = run.get("eligible_lesson") is True or (
        run.get("continuation_lesson_eligible") is True
        and run.get("continuation_lesson_analyzed_run") is True)
    if not lesson_ok:
        return False
    chain = run.get("chain", [])
    return bool(chain) and chain[-1].get("status") == "done" and all(
        leg.get("status") == "done" and leg.get("identified") is True
        and leg.get("included_in_analysis") is True for leg in chain)


def fixture_compliance_eligible(audit):
    return (audit.get("complete_report") is True
            and audit.get("eligible_settled_lesson") is True)


class Fixtures(unittest.TestCase):
    def setUp(self):
        worktree = Path.cwd().resolve()
        temp_root = Path(tempfile.gettempdir()).resolve()
        if temp_root.is_relative_to(worktree):
            temp_root = Path("/tmp").resolve()
        require(not temp_root.is_relative_to(worktree), "fixtures must be outside worktree")
        self.temp = tempfile.TemporaryDirectory(prefix="agent-t7-", dir=temp_root)
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name).resolve()
        git(self.root, "init", "-q")
        self.names = ["Agent-T1-20261108-1653", "Compliance-01-20261108-1625"]
        rows, lessons = [], []
        for name in self.names:
            source = ARCHIVE / name
            self.write(source / "nested/empty/.keep", b"")
            self.write(source / "report.md", b"# Evidence\n\n[owner](../../../roles/owner.md)\n")
            self.write(LESSONS / ("lesson-" + name + ".md"),
                       b"# Lesson\n\nProposal text stays.\n\n## Application Status\n\nApplied.\n")
            rows.append([name, f"`harness/runs/{name}/`", f"[report]({name}/report.md)", "done" if name.startswith("Agent") else "clean",
                         f"[lesson](../../lessons/archive/lesson-{name}.md)"])
            lessons.append([name, f"`harness/lessons/lesson-{name}.md`", f"[lesson](lesson-{name}.md)",
                            f"[run](../../runs/archive/{name}/report.md)", "Verified owner evidence."])
        self.write(Path("harness/roles/owner.md"), b"# Owner\n")
        self.write(ARCHIVE / "README.md", render("Archived runs",
                   ["Run ID", "Original location", "Archived evidence", "Outcome", "Learner lesson"], rows).encode())
        self.write(LESSONS / "README.md", render("Archived lessons",
                   ["Lesson", "Original location", "Archived lesson", "Prompting run", "Disposition and verified evidence"], lessons).encode())
        git(self.root, "add", ".")

    def write(self, path, data):
        (self.root / path.parent).mkdir(parents=True, exist_ok=True)
        (self.root / path).write_bytes(data)

    def test_exact_partition_index_schemas_and_token_cost_values(self):
        candidates = migration_candidates(self.root)
        report = execute(self.root, prepare(self.root, candidates, True))
        self.assertEqual(verify_report(self.root, report), 2)

        run_path = ARCHIVE / "runs" / self.names[0]
        run_candidate = dict(
            source=str(Path("harness/runs") / "Bug-T3-20261109-1200"),
            basename="Bug-T3-20261109-1200", evidence="report.md", outcome="done",
            lesson=str(LESSONS / "lesson-Bug-T3-20261109-1200.md"),
            disposition="No proposals.", settled=True, chain=["Bug-T3-20261109-1200"],
            token_cost="1,234 tokens (actual)")
        for path, data in [
                (Path("harness/runs/Bug-T3-20261109-1200/report.md"), b"# Run evidence\n"),
                (LESSONS / "lesson-Bug-T3-20261109-1200.md", b"# No proposals\n"),
                (Path("harness/runs/Feature-T4-20261109-1201/report.md"), b"# Run evidence\n"),
                (LESSONS / "lesson-Feature-T4-20261109-1201.md", b"# No proposals\n"),
                (Path("harness/runs/Compliance-02-20261109-1202/report.md"), b"# Audit report\n"),
                (LESSONS / "lesson-Compliance-02-20261109-1202.md", b"# No proposals\n")]:
            self.write(path, data)
        git(self.root, "add", ".")
        prepare(self.root, [run_candidate])
        execute(self.root, prepare(self.root, [run_candidate]))
        missing_cost = dict(
            source="harness/runs/Feature-T4-20261109-1201",
            basename="Feature-T4-20261109-1201", evidence="report.md", outcome="done",
            lesson=str(LESSONS / "lesson-Feature-T4-20261109-1201.md"),
            disposition="No proposals.", settled=True, chain=["Feature-T4-20261109-1201"])
        execute(self.root, prepare(self.root, [missing_cost]))
        audit_candidate = dict(
            source="harness/runs/Compliance-02-20261109-1202",
            basename="Compliance-02-20261109-1202", evidence="report.md", outcome="clean",
            lesson=str(LESSONS / "lesson-Compliance-02-20261109-1202.md"),
            disposition="No proposals.", settled=True, chain=["Compliance-02-20261109-1202"],
            token_cost="5 tokens (estimated)")
        execute(self.root, prepare(self.root, [audit_candidate]))

        invalid_costs = [
            "1,234 tokens", "5 tokens", "", "tokens (actual)",
            "-1 tokens (actual)", "1.5 tokens (estimated)", "01 tokens (actual)",
            "1,23 tokens (actual)", "1 tokens (Estimate)", "not recorded (actual)",
        ]
        for invalid in [*invalid_costs, None, 5]:
            with self.subTest(token_cost=invalid):
                bad_candidate = dict(run_candidate, token_cost=invalid)
                with self.assertRaisesRegex(ValueError, "invalid token cost"):
                    prepare(self.root, [bad_candidate])

        runs_index = ARCHIVE / "runs/README.md"
        original_runs = (self.root / runs_index).read_text()
        fields, run_rows = table(original_runs)
        for invalid in invalid_costs:
            with self.subTest(index_token_cost=invalid):
                bad_rows = [row.copy() for row in run_rows]
                bad_rows[0][6] = invalid
                self.write(runs_index, render("Invalid token cost", fields, bad_rows).encode())
                with self.assertRaisesRegex(ValueError, "invalid token cost"):
                    check(self.root)
        self.write(runs_index, original_runs.encode())

        expected = {
            ARCHIVE / "runs/README.md": RUN_FIELDS,
            ARCHIVE / "audits/README.md": [
                "Check ID", "Run date/time", "Original location", "Archived evidence",
                "Outcome", "Learner lesson", "Token cost"],
            LESSONS / "README.md": LESSON_FIELDS,
        }
        for path, columns in expected.items():
            fields, rows = table((self.root / path).read_text())
            self.assertEqual(fields, columns, str(path))
            self.assertTrue(all(len(row) == len(columns) for row in rows), str(path))
        run_fields, run_rows = table((self.root / (ARCHIVE / "runs/README.md")).read_text())
        self.assertEqual(run_fields[-1], "Token cost")
        costs = {row[0]: row[6] for row in run_rows}
        self.assertEqual(costs["Bug-T3"], "1,234 tokens (actual)")
        self.assertEqual(costs["Feature-T4"], "not recorded")
        self.assertEqual(costs["Agent-T1"], "not recorded")
        audit_fields, audit_rows = table((self.root / (ARCHIVE / "audits/README.md")).read_text())
        self.assertEqual(audit_fields[-1], "Token cost")
        audit_costs = {row[0]: row[6] for row in audit_rows}
        self.assertEqual(audit_costs["Compliance-02"], "5 tokens (estimated)")
        self.assertEqual(audit_costs["Compliance-01"], "not recorded")
        self.assertEqual(check(self.root), 5)
        self.assertTrue((self.root / run_path).is_dir())

    def test_partition_schema_rejects_missing_reordered_extra_and_wrong_partition_fields(self):
        execute(self.root, prepare(self.root, migration_candidates(self.root), True))
        schema_cases = [
            (ARCHIVE / "runs/README.md", RUN_FIELDS, "Check ID"),
            (ARCHIVE / "audits/README.md",
             ["Check ID", *RUN_FIELDS[1:]], "Ticket ID"),
            (LESSONS / "README.md", LESSON_FIELDS, None),
        ]
        for path, fields, wrong_partition in schema_cases:
            original = (self.root / path).read_text()
            _, rows = table(original)
            invalid_headers = [fields[:-1], [fields[1], fields[0], *fields[2:]],
                               [*fields, "Extra field"]]
            if wrong_partition:
                invalid_headers.append([wrong_partition, *fields[1:]])
            for bad_fields in invalid_headers:
                with self.subTest(path=str(path), fields=bad_fields):
                    self.write(path, render("Invalid schema", bad_fields, rows).encode())
                    with self.assertRaises(ValueError):
                        check(self.root)
            self.write(path, original.encode())

        runs_path = ARCHIVE / "runs/README.md"
        original_runs = (self.root / runs_path).read_text()
        fields, run_rows = table(original_runs)
        run_rows[0][6] = ""
        self.write(runs_path, render("Missing cost", fields, run_rows).encode())
        with self.assertRaisesRegex(ValueError, "invalid token cost"):
            check(self.root)
        self.write(runs_path, original_runs.encode())
        audits_path = ARCHIVE / "audits/README.md"
        original_audits = (self.root / audits_path).read_text()
        audit_fields, audit_rows = table(original_audits)
        run_row = audit_rows.pop(0)
        run_row[0] = "Agent-T1"
        audit_rows.append(run_row)
        self.write(audits_path, render("Wrong partition", audit_fields, audit_rows).encode())
        with self.assertRaisesRegex(ValueError, "wrong partition"):
            check(self.root)

    def test_lesson_eligibility_fixtures_require_proposal_level_evidence(self):
        role = (Path(__file__).resolve().parents[1] / "roles/archiver.md").read_text()
        for required_clause in [
                "Legacy unnumbered paragraphs are proposals too",
                "neither an Application Status assertion nor a done follow-up ticket alone proves application",
                "explicit authoritative declined/inapplicable disposition",
                "mixed, incomplete, or ambiguous lessons remain active"]:
            self.assertIn(required_clause, role)

        self.assertFalse(fixture_lesson_eligible({
            "proposals": [{"application_status": "Applied"}]}),
            "Application Status text alone must not settle a proposal")
        self.assertFalse(fixture_lesson_eligible({
            "proposals": [{"done_ticket": "harness/tickets/done/Agent-T1.md"}]}),
            "a done ticket without owning-document evidence must not settle a proposal")
        self.assertFalse(fixture_lesson_eligible({
            "proposals": [{"legacy_unnumbered": True}]}),
            "legacy unnumbered proposal text is still a proposal")
        self.assertTrue(fixture_lesson_eligible({
            "proposals": [{"legacy_unnumbered": True,
                           "verified_current_owner_evidence": True}]}))
        self.assertTrue(fixture_lesson_eligible({
            "proposals": [{"authoritative_disposition": "declined"}]}))
        self.assertFalse(fixture_lesson_eligible({
            "proposals": [{"verified_current_owner_evidence": True},
                          {"authoritative_disposition": "pending"}], "mixed": True}))
        self.assertFalse(fixture_lesson_eligible({
            "proposals": [{"authoritative_disposition": "inapplicable"}], "ambiguous": True}))

    def test_one_off_run_closeout_and_evaluator_reconciliation_fixtures(self):
        role = (Path(__file__).resolve().parents[1] / "roles/archiver.md").read_text()
        for required_clause in [
                "complete closeout evidence and a matching eligible lesson",
                "reconcile every Evaluator dispatch and outcome",
                "distinct numbered `evaluator-verdict-<n>.md`",
                "canonical specification must be indexed done under `harness/tickets/done/`",
                "Failed, active, stopped, paused, awaiting-human, unresolved, or incompletely documented runs remain active"]:
            self.assertIn(required_clause, role)
        dispatch = {
            "number": 1, "reviewed": "abc123", "response": "evaluator-verdict-1.md",
            "verdict": "pass", "check_results": "all required checks passed"}
        run = {
            "closeout": "done",
            "closeout_artifacts": ["run-record", "all-pass-handoffs", "evaluations",
                                   "reports", "metrics", "human-acceptance-and-stop-records"],
            "ticket": {"status": "done", "path": "harness/tickets/done/Agent-T1.md"},
            "eligible_lesson": True, "dispatches": [dispatch], "verdicts": [dispatch.copy()],
            "chain": [{"status": "done", "identified": True, "included_in_analysis": True}],
        }
        self.assertTrue(fixture_one_off_eligible(run))

        for mutation in [
                lambda bad: bad.update(closeout_artifacts=["run-record"]),
                lambda bad: bad["ticket"].update(status="in-progress"),
                lambda bad: bad["ticket"].update(path="harness/tickets/Agent-T1.md"),
                lambda bad: bad.update(eligible_lesson=False)]:
            bad = json.loads(json.dumps(run))
            mutation(bad)
            self.assertFalse(fixture_one_off_eligible(bad))

        missing_verdict = json.loads(json.dumps(run))
        missing_verdict["verdicts"] = []
        self.assertFalse(fixture_one_off_eligible(missing_verdict))
        mismatched_verdict = json.loads(json.dumps(run))
        mismatched_verdict["verdicts"][0]["reviewed"] = "different-commit"
        self.assertFalse(fixture_one_off_eligible(mismatched_verdict))
        duplicate_verdict = json.loads(json.dumps(run))
        duplicate_verdict["verdicts"].append(duplicate_verdict["verdicts"][0].copy())
        self.assertFalse(fixture_one_off_eligible(duplicate_verdict))
        reordered_dispatch = json.loads(json.dumps(run))
        reordered_dispatch["dispatches"] = [dict(dispatch, number=2)]
        reordered_dispatch["verdicts"] = [dict(dispatch, number=2)]
        self.assertFalse(fixture_one_off_eligible(reordered_dispatch))
        for status in ("active", "failed", "stopped", "paused", "awaiting-human"):
            unresolved_chain = json.loads(json.dumps(run))
            unresolved_chain["chain"].append({
                "status": status, "identified": True, "included_in_analysis": False})
            self.assertFalse(fixture_one_off_eligible(unresolved_chain), status)

        later_lesson = json.loads(json.dumps(run))
        later_lesson["eligible_lesson"] = False
        later_lesson["continuation_lesson_eligible"] = True
        later_lesson["continuation_lesson_analyzed_run"] = True
        later_lesson["chain"].append({
            "status": "done", "identified": True, "included_in_analysis": True})
        self.assertTrue(fixture_one_off_eligible(later_lesson))

    def test_compliance_eligibility_remains_a_distinct_fixture(self):
        role = (Path(__file__).resolve().parents[1] / "roles/archiver.md").read_text()
        self.assertIn("Compliance runs require their own complete report and settled matching lesson", role)
        audit = {"complete_report": True, "eligible_settled_lesson": True}
        self.assertTrue(fixture_compliance_eligible(audit))
        self.assertFalse(fixture_one_off_eligible(audit),
                         "Compliance audit fixture must not inherit ticket Evaluator requirements")
        self.assertFalse(fixture_compliance_eligible({
            "complete_report": False, "eligible_settled_lesson": True}))

    def snapshot(self):
        files = {str(p.relative_to(self.root)): p.read_bytes()
                 for p in self.root.rglob("*") if p.is_file() and ".git" not in p.parts}
        directories = {str(p.relative_to(self.root)) for p in self.root.rglob("*")
                       if p.is_dir() and ".git" not in p.parts}
        return files, directories, (self.root / ".git/index").read_bytes()

    def stopped(self, mutate):
        candidates = migration_candidates(self.root)
        mutate(candidates)
        before = self.snapshot()
        with self.assertRaises((ValueError, KeyError)):
            prepare(self.root, candidates, True)
        self.assertEqual(before, self.snapshot(), "failed batch changed files, directories or Git index")
        for candidate in candidates:
            partition = parse_id(candidate["basename"])[2] if candidate["basename"] != "bad-id" else "runs"
            dest = ARCHIVE / partition / candidate["basename"]
            self.assertEqual((self.root / dest).exists(), str(dest) in before[1])

    def test_strict_ids(self):
        for name in ["Agent-T0-20261108-1653", "Agent-T01-20261108-1653",
                     "Compliance-1-20261108-1653", "Agent-T1-20260230-1653",
                     "Agent-T1-20261108-2460", "Agent-T1-20261108-1653-extra",
                     "Optimization-T0-20261108-1653",
                     "Optimization-T01-20261108-1653",
                     "Optimization-T1-20261108-1653-suffix",
                     "Optimization-T1-Compliance-01-20261108-1653",
                     "Feature-T1-Compliance-01-20261108-1653", "../Agent-T1-20261108-1653"]:
            with self.subTest(name=name), self.assertRaises(ValueError):
                parse_id(name)
        self.assertEqual(parse_id("FL-T1-20261001-1411")[0], "FL-T1")
        for prefix in ["Agent", "Feature", "Bug", "Dev", "Optimization", "FL"]:
            self.assertEqual(parse_id(f"{prefix}-T1-20261108-1653")[2], "runs")
        self.assertEqual(
            parse_id("Optimization-T42-20261108-1653"),
            ("Optimization-T42", "2026-11-08 16:53", "runs"),
        )
        self.stopped(lambda c: c[0].update(basename="bad-id"))

    def test_collision(self):
        self.stopped(lambda c: self.write(ARCHIVE / "runs" / self.names[0] / "sentinel", b"never overwrite"))

    def test_missing_source(self):
        self.stopped(lambda c: c[1].update(source=str(ARCHIVE / "Compliance-01-20261109-1625"),
                                          basename="Compliance-01-20261109-1625",
                                          chain=["Compliance-01-20261109-1625"]))

    def test_ignored_destination(self):
        self.stopped(lambda c: self.write(Path(".gitignore"), b"harness/runs/archive/audits/\n"))

    def test_ignored_recursive_file(self):
        self.stopped(lambda c: self.write(Path(".gitignore"), b"harness/runs/archive/runs/**/.keep\n"))

    def assert_source_stops(self, ignored, untracked):
        # Reject the second candidate, after validating the first: no partial batch move.
        candidates = migration_candidates(self.root)
        source = Path(candidates[1]["source"])
        dest = ARCHIVE / "audits" / self.names[1]
        if untracked:
            result = git(self.root, "rm", "-r", "--cached", "--", str(source))
            self.assertEqual(result.returncode, 0, result.stderr)
        if ignored:
            self.write(Path(".gitignore"), ("/" + str(source) + "/\n").encode())
        for suffix, kind in inventory(self.root, source).items():
            if kind != "directory":
                self.assertEqual(git(self.root, "ls-files", "--error-unmatch", "--",
                                     str(source / suffix)).returncode, 1 if untracked else 0)
                self.assertEqual(git(self.root, "check-ignore", "--no-index", "-q", "--",
                                     str(source / suffix)).returncode, 0 if ignored else 1)
                self.assertEqual(git(self.root, "check-ignore", "--no-index", "-q", "--",
                                     str(dest / suffix)).returncode, 1)
        before = self.snapshot()
        reason = "ignored source or Git error: " if ignored else "untracked source: "
        with self.assertRaisesRegex(ValueError, reason + str(source)):
            execute(self.root, prepare(self.root, candidates, True))
        self.assertEqual(before, self.snapshot(), "files, directories or Git index changed")
        for candidate in candidates:
            self.assertTrue((self.root / candidate["source"]).is_dir())
            partition = parse_id(candidate["basename"])[2]
            self.assertFalse((self.root / ARCHIVE / partition / candidate["basename"]).exists())

    def test_ignored_untracked_source(self):
        self.assert_source_stops(ignored=True, untracked=True)

    def test_nonignored_untracked_source(self):
        self.assert_source_stops(ignored=False, untracked=True)

    def test_ignored_tracked_source(self):
        self.assert_source_stops(ignored=True, untracked=False)

    def test_incomplete_chain(self):
        self.stopped(lambda c: c[0].update(chain=[self.names[0], "Agent-T1-20261109-1653"]))

    def test_unsettled(self):
        self.stopped(lambda c: c[0].update(settled=False))

    def test_complete_chain(self):
        candidates = migration_candidates(self.root)
        for candidate in candidates:
            candidate["chain"] = self.names
        execute(self.root, prepare(self.root, candidates, True))
        self.assertEqual(check(self.root), 2)

    def test_unresolved_lesson(self):
        self.stopped(lambda c: c[0].update(lesson=str(LESSONS / "missing.md")))

    def test_unresolved_link(self):
        self.stopped(lambda c: self.write(ARCHIVE / self.names[1] / "report.md", b"[bad](missing.md)\n"))

    def test_success_and_ordinary_invocation(self):
        original = self.snapshot()[0]
        batch = prepare(self.root, migration_candidates(self.root), True)
        self.assertEqual(original, self.snapshot()[0], "planning wrote files")
        report = execute(self.root, batch)
        self.assertEqual(verify_report(self.root, report), 2)
        self.assertEqual(check(self.root), 2)
        self.assertEqual(len(report["repairs"]), 4)
        for name in self.names:
            partition = parse_id(name)[2]
            dest = ARCHIVE / partition / name
            self.assertEqual((self.root / dest).name, name)
            self.assertFalse((self.root / ARCHIVE / name).exists())
            expected = original[str(ARCHIVE / name / "report.md")].replace(b"../../../roles/", b"../../../../roles/")
            self.assertEqual((self.root / dest / "report.md").read_bytes(), expected)
            lesson = str(LESSONS / ("lesson-" + name + ".md"))
            self.assertEqual(self.snapshot()[0][lesson], original[lesson])
            self.assertEqual(set(report["before"][name]), set(report["after"][name]))
        for name in ["Bug-T3-20261109-1200", "Compliance-02-20261109-1200"]:
            source = Path("harness/runs") / name
            self.write(source / "report.md", b"# Complete evidence\n")
            self.write(LESSONS / ("lesson-" + name + ".md"), b"# No proposals\n")
            self.write(Path("harness/runs/active/report.md"), b"Active run stays.\n")
            self.write(Path("harness/lessons/active.md"), b"Active proposal stays.\n")
            git(self.root, "add", ".")
            unchanged = self.snapshot()[0]
            candidate = dict(source=str(source), basename=name, evidence="report.md",
                             outcome="done" if name.startswith("Bug") else "clean",
                             lesson=str(LESSONS / ("lesson-" + name + ".md")),
                             disposition="No proposals.", settled=True, chain=[name])
            ordinary_batch = prepare(self.root, [candidate])
            ordinary = execute(self.root, ordinary_batch)
            self.assertEqual(ordinary["before"], ordinary["after"])
            for path, data in unchanged.items():
                if not Path(path).is_relative_to(source) and Path(path) not in ordinary_batch["writes"]:
                    self.assertEqual((self.root / path).read_bytes(), data)
        self.assertEqual(check(self.root), 4)
        allowed = {str(p) for p in batch["writes"]}
        for path, data in original.items():
            moved = next((str(dest / Path(path).relative_to(source))
                          for source, dest in batch["moves"] if Path(path).is_relative_to(source)), path)
            if moved not in allowed:
                self.assertEqual((self.root / moved).read_bytes(), data)

    def test_exact_legacy_repair(self):
        source = ARCHIVE / self.names[0] / "report.md"
        self.write(source, b"Unchanged prose.\n\n[ticket](../../../tickets/Bug-T2.md)\n")
        self.write(Path("harness/tickets/done/Bug-T2.md"), b"# Same canonical ticket\n")
        self.write(Path("harness/plan.md"), b"| [Bug-T2](tickets/done/Bug-T2.md) | done | Description |\n")
        git(self.root, "add", ".")
        batch = prepare(self.root, migration_candidates(self.root), True)
        execute(self.root, batch)
        self.assertEqual((self.root / ARCHIVE / "runs" / self.names[0] / "report.md").read_bytes(),
                         b"Unchanged prose.\n\n[ticket](../../../../tickets/done/Bug-T2.md)\n")

    def test_lesson_link_only_repair(self):
        lesson = LESSONS / ("lesson-" + self.names[0] + ".md")
        original = (b"# Proposal text\n\n[run](../../runs/archive/"
                    + self.names[0].encode() + b"/report.md)\n\n## Application Status\n\nApplied verbatim.\n")
        self.write(lesson, original)
        batch = prepare(self.root, migration_candidates(self.root), True)
        execute(self.root, batch)
        self.assertEqual((self.root / lesson).read_bytes(),
                         original.replace(b"../../runs/archive/", b"../../runs/archive/runs/"))
        repairs = [r for r in batch["repairs"] if r["document"] == str(lesson)]
        self.assertEqual(len(repairs), 1)

    def test_link_repairs_preserve_inline_paths_valid_links_evidence_and_unrelated_rows(self):
        basename = self.names[0]
        source = ARCHIVE / basename
        report_bytes = b"# Immutable report evidence\n\nNo link repair is needed here.\n"
        evidence_bytes = b"\x00raw evidence\xff\n"
        self.write(source / "report.md", report_bytes)
        self.write(source / "evidence/raw.bin", evidence_bytes)
        stale = b"../../runs/archive/" + basename.encode() + b"/report.md"
        lesson = LESSONS / ("lesson-" + basename + ".md")
        original_lesson = (
            b"# Proposal text\n\nThe historical path remains `"
            + stale
            + b"` in this explanatory sentence.\n\n[run]("
            + stale
            + b") and [valid owner](../../roles/owner.md) remain in this paragraph.\n\n"
              b"Surrounding prose and Application Status are preserved.\n\n"
              b"## Application Status\n\nApplied verbatim.\n")
        self.write(lesson, original_lesson)
        git(self.root, "add", ".")
        batch = prepare(self.root, migration_candidates(self.root), True)
        execute(self.root, batch)

        updated_stale = b"../../runs/archive/runs/" + basename.encode() + b"/report.md"
        expected_lesson = (
            b"# Proposal text\n\nThe historical path remains `"
            + stale
            + b"` in this explanatory sentence.\n\n[run]("
            + updated_stale
            + b") and [valid owner](../../roles/owner.md) remain in this paragraph.\n\n"
              b"Surrounding prose and Application Status are preserved.\n\n"
              b"## Application Status\n\nApplied verbatim.\n")
        destination = ARCHIVE / "runs" / basename
        self.assertEqual((self.root / lesson).read_bytes(), expected_lesson)
        self.assertEqual((self.root / destination / "report.md").read_bytes(), report_bytes)
        self.assertEqual((self.root / destination / "evidence/raw.bin").read_bytes(), evidence_bytes)
        repairs = [repair for repair in batch["repairs"] if repair["document"] == str(lesson)]
        self.assertEqual(repairs, [{"document": str(lesson), "old": stale.decode(),
                                    "new": updated_stale.decode()}])

        unrelated_run_row = next(line for line in
                                 (self.root / (ARCHIVE / "runs/README.md")).read_text().splitlines()
                                 if line.startswith("| Agent-T1 |"))
        unrelated_lesson_row = next(line for line in
                                    (self.root / (LESSONS / "README.md")).read_text().splitlines()
                                    if line.startswith("| " + basename + " |"))
        new_name = "Bug-T3-20261109-1200"
        candidate = dict(
            source=str(Path("harness/runs") / new_name), basename=new_name, evidence="report.md",
            outcome="done", lesson=str(LESSONS / ("lesson-" + new_name + ".md")),
            disposition="No proposals.", settled=True, chain=[new_name])
        self.write(Path("harness/runs") / new_name / "report.md", b"# New run\n")
        self.write(LESSONS / ("lesson-" + new_name + ".md"), b"# No proposals\n")
        git(self.root, "add", ".")
        execute(self.root, prepare(self.root, [candidate]))
        self.assertIn(unrelated_run_row,
                      (self.root / (ARCHIVE / "runs/README.md")).read_text().splitlines())
        self.assertIn(unrelated_lesson_row,
                      (self.root / (LESSONS / "README.md")).read_text().splitlines())
        self.assertEqual(check(self.root), 3)

    def test_index_integrity_rejects_corruption(self):
        execute(self.root, prepare(self.root, migration_candidates(self.root), True))
        path = ARCHIVE / "runs/README.md"
        original = (self.root / path).read_bytes()
        for damaged in [original.replace(b"| Agent-T1 |", b"| Agent-T1-20261108-1653 |"),
                        original.replace(b"| 2026-11-08 16:53 |", b"| 2026-11-09 16:53 |"),
                        original.replace(b"../../../lessons/archive/", b"../../../lessons/missing/")]:
            self.write(path, damaged)
            with self.assertRaises(ValueError):
                check(self.root)
        self.write(path, original)
        self.assertEqual(check(self.root), 2)


class SharedRootMigrationFixtures(unittest.TestCase):
    run_name = "Agent-T1-20261108-1653"
    no_lesson_name = "Agent-T2-20261108-1701"
    audit_name = "Compliance-01-20261108-1625"

    def setUp(self):
        worktree = Path.cwd().resolve()
        temp_root = Path(tempfile.gettempdir()).resolve()
        if temp_root.is_relative_to(worktree):
            temp_root = Path("/tmp").resolve()
        require(not temp_root.is_relative_to(worktree), "fixtures must be outside worktree")
        self.temp = tempfile.TemporaryDirectory(prefix="shared-archive-fixtures-", dir=temp_root)
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name).resolve()
        git(self.root, "init", "-q")
        self.populate()
        git(self.root, "add", ".")

    def write(self, path, data):
        absolute = self.root / path
        absolute.parent.mkdir(parents=True, exist_ok=True)
        absolute.write_bytes(data if isinstance(data, bytes) else data.encode("utf-8"))

    def populate(self):
        run_lesson = "lesson-" + self.run_name + ".md"
        audit_lesson = "lesson-" + self.audit_name + ".md"
        run_stamp = "2026-11-08 16:53"
        audit_stamp = "2026-11-08 16:25"
        run_id = "Agent-T1"
        audit_id = "Compliance-01"
        run_root = ARCHIVE / "runs" / self.run_name
        no_lesson_root = ARCHIVE / "runs" / self.no_lesson_name
        audit_root = ARCHIVE / "audits" / self.audit_name
        self.write(ARCHIVE / "README.md",
                   "# Archived runs and audits\n\n"
                   "- [One-off ticket runs](runs/README.md)\n"
                   "- [Compliance audits](audits/README.md)\n"
                   "- [Archived lessons](../../lessons/archive/README.md)\n")
        run_fields = RUN_FIELDS.copy()
        audit_fields = RUN_FIELDS.copy()
        audit_fields[0] = "Check ID"
        t14_run_rows = []
        for document, (old_target, _) in T14_AUTHORIZED_REPAIRS.items():
            basename = document.parent.name
            ident, stamp, _ = parse_id(basename)
            t14_run_rows.append([
                ident, stamp, f"`harness/runs/{basename}/`",
                f"[record]({basename}/{document.name})", "done", "not recorded", "not recorded",
            ])
            ticket = Path("harness/tickets/done") / Path(old_target).name
            self.write(document, f"Ticket: [historical ticket]({old_target})\n")
            self.write(ticket, "# Completed ticket fixture\n")
        self.write(ARCHIVE / "runs/README.md", render(
            "Archived runs", run_fields, [
                [
                    run_id, run_stamp, f"`harness/runs/{self.run_name}/`",
                    f"[run log]({self.run_name}/run-log.md)", "done",
                    f"[lesson](../../../lessons/archive/{run_lesson})",
                    "6,000 tokens (estimated)",
                ],
                [
                    "Agent-T2", "2026-11-08 17:01",
                    f"`harness/runs/{self.no_lesson_name}/`",
                    f"[run log]({self.no_lesson_name}/run-log.md)", "done",
                    "not recorded", "not recorded",
                ],
            ] + t14_run_rows))
        self.write(ARCHIVE / "audits/README.md", render(
            "Archived audits", audit_fields, [[
                audit_id, audit_stamp, f"`harness/runs/{self.audit_name}/`",
                f"[report]({self.audit_name}/report.md)", "clean",
                f"[lesson](../../../lessons/archive/{audit_lesson})",
                "not recorded",
            ]]))
        lesson_fields = [
            "Lesson", "Original location", "Archived lesson", "Prompting ticket/check ID",
            "Prompting run date/time", "Prompting run", "Disposition and verified evidence",
        ]
        self.write(LESSONS / "README.md", render("Archived lessons", lesson_fields, [
            [self.run_name, f"`harness/lessons/{run_lesson}`", f"[lesson]({run_lesson})",
             run_id, run_stamp,
             f"[run](../../runs/archive/runs/{self.run_name}/run-log.md)", "No proposals."],
            [self.audit_name, f"`harness/lessons/{audit_lesson}`", f"[lesson]({audit_lesson})",
             audit_id, audit_stamp,
             f"[report](../../runs/archive/audits/{self.audit_name}/report.md)", "No proposals."],
        ]))
        self.write(LESSONS / run_lesson,
                   "# Archived lesson\n\n"
                   f"[run](../../runs/archive/runs/{self.run_name}/run-log.md)\n\n"
                   f"Original path: `harness/runs/archive/runs/{self.run_name}/run-log.md`\n")
        self.write(LESSONS / audit_lesson,
                   "# Archived audit lesson\n\n"
                   f"[audit](../../runs/archive/audits/{self.audit_name}/report.md)\n")
        self.write(run_root / "run-log.md",
                   "# Historical run\n\n"
                   f"[lesson](../../../../lessons/archive/{run_lesson})\n\n"
                   "Unchanged historical prose.\n")
        self.write(no_lesson_root / "run-log.md", "# Run with no associated lesson\n")
        self.write(audit_root / "report.md", "# Historical audit report\n")
        self.write("harness/README.md", "[Archive landing](runs/archive/README.md)\n")

    def source_snapshot(self):
        snapshot = {}
        for source, _ in SHARED_SOURCES:
            path = self.root / source
            if path.is_dir():
                for item in sorted(path.rglob("*")):
                    relative = item.relative_to(self.root).as_posix()
                    snapshot[relative] = ("directory" if item.is_dir()
                                          else hashlib.sha256(item.read_bytes()).hexdigest())
            elif path.exists():
                snapshot[str(source)] = hashlib.sha256(path.read_bytes()).hexdigest()
            else:
                snapshot[str(source)] = "missing"
        return snapshot

    def markdown_snapshot(self):
        return {
            path.relative_to(self.root).as_posix(): hashlib.sha256(path.read_bytes()).hexdigest()
            for path in sorted((self.root / "harness").rglob("*.md"))
        }

    def assert_rejection_is_atomic(self):
        snapshot = self.source_snapshot()
        staged = git(self.root, "ls-files", "--stage").stdout
        destination_existed = (self.root / SHARED_ARCHIVE).exists()
        with self.assertRaises(ValueError):
            prepare_shared_root(self.root)
        self.assertEqual(self.source_snapshot(), snapshot)
        self.assertEqual(git(self.root, "ls-files", "--stage").stdout, staged)
        self.assertEqual((self.root / SHARED_ARCHIVE).exists(), destination_existed)
        self.assertTrue((self.root / ARCHIVE / "runs" / self.run_name).is_dir())
        self.assertTrue((self.root / ARCHIVE / "audits" / self.audit_name).is_dir())

    def test_mixed_repair_plan_reconciles_every_occurrence_before_writes(self):
        basename = self.run_name
        self.write("harness/plan.md",
                   f"| [Agent-T1](runs/archive/runs/{basename}/run-log.md) | in-progress |\n")
        self.write(Path("harness/tickets/done/Agent-T1.md"),
                   f"[run](../../runs/archive/runs/{basename}/run-log.md)\n")
        self.write(ARCHIVE / "exception-report.md",
                   f"[run](runs/{basename}/run-log.md)\n")
        self.write("harness/checks/Compliance-04.md",
                   f"[run](../runs/archive/runs/{basename}/run-log.md)\n")
        role_target = Path("harness/roles/archiver.md")
        self.write(role_target, "# Fixture role\n")
        run_log = ARCHIVE / "runs" / basename / "run-log.md"
        self.write(run_log, (self.root / run_log).read_text()
                   + "[owner one](../../../../roles/archiver.md) "
                     "[owner two](../../../../roles/archiver.md)\n")
        self.write("harness/README.md",
                   "[Archive landing](runs/archive/README.md)\n"
                   "[Archive index](runs/archive/README.md)\n")
        git(self.root, "add", ".")

        before_sources = self.source_snapshot()
        before_markdown = self.markdown_snapshot()
        before_index = (self.root / ".git/index").read_bytes()
        self.assertFalse((self.root / SHARED_ARCHIVE).exists())
        batch = prepare_shared_root(self.root)

        expected = {
            ("harness/README.md", "runs/archive/README.md", "archive/README.md", 2,
             "relocation-only"),
            ("harness/lessons/archive/README.md",
             "../../runs/archive/audits/Compliance-01-20261108-1625/report.md",
             "../audits/Compliance-01-20261108-1625/report.md", 1, "relocation-only"),
            ("harness/lessons/archive/README.md",
             "../../runs/archive/runs/Agent-T1-20261108-1653/run-log.md",
             "../runs/Agent-T1-20261108-1653/run-log.md", 1, "relocation-only"),
            ("harness/lessons/archive/lesson-Agent-T1-20261108-1653.md",
             "../../runs/archive/runs/Agent-T1-20261108-1653/run-log.md",
             "../runs/Agent-T1-20261108-1653/run-log.md", 1, "relocation-only"),
            ("harness/lessons/archive/lesson-Compliance-01-20261108-1625.md",
             "../../runs/archive/audits/Compliance-01-20261108-1625/report.md",
             "../audits/Compliance-01-20261108-1625/report.md", 1, "relocation-only"),
            ("harness/runs/archive/README.md", "../../lessons/archive/README.md",
             "lessons/README.md", 1, "relocation-only"),
            ("harness/runs/archive/audits/README.md",
             "../../../lessons/archive/lesson-Compliance-01-20261108-1625.md",
             "../lessons/lesson-Compliance-01-20261108-1625.md", 1, "relocation-only"),
            ("harness/runs/archive/runs/Agent-T1-20261108-1653/run-log.md",
             "../../../../lessons/archive/lesson-Agent-T1-20261108-1653.md",
             "../../lessons/lesson-Agent-T1-20261108-1653.md", 1, "relocation-only"),
            ("harness/runs/archive/runs/Agent-T1-20261108-1653/run-log.md",
             "../../../../roles/archiver.md", "../../../roles/archiver.md", 2,
             "relocation-only"),
            ("harness/runs/archive/runs/README.md",
             "../../../lessons/archive/lesson-Agent-T1-20261108-1653.md",
             "../lessons/lesson-Agent-T1-20261108-1653.md", 1, "relocation-only"),
            ("harness/plan.md", f"runs/archive/runs/{basename}/run-log.md",
             f"archive/runs/{basename}/run-log.md", 1, "plan-cell"),
            ("harness/tickets/done/Agent-T1.md",
             f"../../runs/archive/runs/{basename}/run-log.md",
             f"../../archive/runs/{basename}/run-log.md", 1, "ticket-link"),
            ("harness/runs/archive/exception-report.md",
             f"runs/{basename}/run-log.md",
             f"../../archive/runs/{basename}/run-log.md", 1, "historical-record"),
            ("harness/checks/Compliance-04.md",
             f"../runs/archive/runs/{basename}/run-log.md",
             f"../archive/runs/{basename}/run-log.md", 1, "other-policy-sensitive"),
        }
        expected.update(
            (str(document), old, new, 1, "ticket-link")
            for document, (old, new) in T14_AUTHORIZED_REPAIRS.items()
        )
        actual = {
            (repair["source_document"], repair["old"], repair["new"],
             repair["occurrence_count"], repair["category"])
            for repair in batch["repairs"]
        }
        self.assertEqual(actual, expected)
        self.assertEqual(len(batch["repairs"]), len(expected))
        for repair in batch["repairs"]:
            self.assertEqual(
                set(repair),
                {"source_document", "document", "old", "new", "category",
                 "occurrence_count"},
            )

        sensitive = [repair for repair in batch["repairs"]
                     if repair["category"] != "relocation-only"
                     and Path(repair["source_document"]) not in T14_AUTHORIZED_REPAIRS]
        self.assertEqual({repair["category"] for repair in sensitive},
                         {"plan-cell", "ticket-link", "historical-record",
                          "other-policy-sensitive"})
        one_authorization = [{
            "source_document": sensitive[0]["source_document"],
            "old": sensitive[0]["old"],
            "new": sensitive[0]["new"],
            "occurrence_count": sensitive[0]["occurrence_count"],
        }]
        uncovered = uncovered_repairs(sensitive, one_authorization)
        self.assertEqual(len(uncovered), len(sensitive) - 1)
        request = repair_authorization_request(uncovered)
        for repair in uncovered:
            self.assertIn(f"`{repair['source_document']}`", request)
            self.assertIn(f"`{repair['old']}`", request)
            self.assertIn(f"`{repair['new']}`", request)
            self.assertIn(f"occurrence count: {repair['occurrence_count']}", request)
        self.assertNotIn(sensitive[0]["source_document"], request)

        with self.assertRaisesRegex(ValueError, "One consolidated owner decision"):
            execute_shared_root(self.root, batch)
        self.assertEqual(self.source_snapshot(), before_sources)
        self.assertEqual(self.markdown_snapshot(), before_markdown)
        self.assertEqual((self.root / ".git/index").read_bytes(), before_index)
        self.assertFalse((self.root / SHARED_ARCHIVE).exists())

    def test_shared_root_move_preserves_hashes_and_repairs_only_exact_links(self):
        original_files = {
            path.relative_to(self.root): path.read_text(encoding="utf-8")
            for path in (self.root / "harness").rglob("*.md")
        }
        batch = prepare_shared_root(self.root)
        self.assertEqual(batch["index_paths"], SHARED_INDEX_PATHS)
        report = execute_shared_root(self.root, batch)
        self.assertEqual(verify_shared_report(self.root, report), 4)
        self.assertEqual(check(self.root), 3 + len(T14_AUTHORIZED_REPAIRS))
        t14_repairs = {
            Path(repair["source_document"]): (repair["old"], repair["new"])
            for repair in report["repairs"]
            if Path(repair["source_document"]) in T14_AUTHORIZED_REPAIRS
        }
        self.assertEqual(t14_repairs, T14_AUTHORIZED_REPAIRS)
        for source_document, (old_target, new_target) in T14_AUTHORIZED_REPAIRS.items():
            destination_document = SHARED_ARCHIVE / source_document.relative_to(ARCHIVE)
            expected = f"Ticket: [historical ticket]({new_target})\n".encode()
            self.assertEqual((self.root / destination_document).read_bytes(), expected)
            self.assertNotIn(old_target.encode(), (self.root / destination_document).read_bytes())
        for source, destination in SHARED_SOURCES:
            self.assertFalse((self.root / source).exists())
            self.assertTrue((self.root / destination).exists())
            before = report["before"][str(source)]
            after = report["after"][str(source)]
            self.assertEqual(set(before), set(after))
            changed_paths = {
                repair["document"] for repair in report["repairs"]
                if Path(repair["source_document"]).is_relative_to(source)
            }
            for relative, old_digest in before.items():
                if old_digest != after[relative]:
                    destination_path = destination if relative == "." else destination / relative
                    self.assertIn(str(destination_path), changed_paths)
        for repair in report["repairs"]:
            source = Path(repair["source_document"])
            destination = Path(repair["document"])
            expected = original_files[source].replace(
                "](" + repair["old"] + ")", "](" + repair["new"] + ")", 1)
            original_files[source] = expected
        for source_document, expected in original_files.items():
            moved = next((new for old, new in report["moves"]
                          if source_document == Path(old) or source_document.is_relative_to(Path(old))),
                         source_document)
            document = self.root / moved
            if document.is_file():
                self.assertEqual(document.read_text(encoding="utf-8"), expected)
        self.assertEqual(
            (self.root / SHARED_ARCHIVE / "README.md").read_text().count("README.md"), 3)
        self.assertTrue((self.root / SHARED_LESSONS / ("lesson-" + self.run_name + ".md")).is_file())
        self.assertTrue((self.root / SHARED_ARCHIVE / "runs" / self.no_lesson_name / "run-log.md").is_file())
        self.assertFalse((self.root / SHARED_LESSONS
                          / ("lesson-" + self.no_lesson_name + ".md")).exists())
        self.assertIn("| Agent-T2 | 2026-11-08 17:01 |", (
            self.root / SHARED_ARCHIVE / "runs/README.md").read_text())

    def test_t14_repair_exception_rejects_unlisted_document(self):
        run_root = ARCHIVE / "runs" / self.run_name
        document = run_root / "unlisted.md"
        self.write(document, "[ticket](../../../../tickets/done/Agent-T28.md)\n")
        git(self.root, "add", "--", str(document))
        before = self.source_snapshot()
        staged = git(self.root, "ls-files", "--stage").stdout
        batch = prepare_shared_root(self.root)
        with self.assertRaisesRegex(ValueError, "One consolidated owner decision"):
            execute_shared_root(self.root, batch)
        self.assertEqual(self.source_snapshot(), before)
        self.assertEqual(git(self.root, "ls-files", "--stage").stdout, staged)
        self.assertFalse((self.root / SHARED_ARCHIVE).exists())

    def test_t14_repair_exception_rejects_unlisted_target_in_authorized_document(self):
        document = next(iter(T14_AUTHORIZED_REPAIRS))
        old_target, _ = T14_AUTHORIZED_REPAIRS[document]
        self.write(document, f"Ticket: [historical ticket]({old_target}?unexpected)\n")
        git(self.root, "add", "--", str(document))
        self.assert_rejection_is_atomic()

    def test_destination_collision_stops_without_partial_move(self):
        collision = SHARED_ARCHIVE / "runs" / self.run_name / "run-log.md"
        self.write(collision, "collision")
        self.assert_rejection_is_atomic()
        self.assertEqual((self.root / collision).read_text(), "collision")

    def test_execution_failure_rolls_back_moves_and_link_repairs(self):
        before = self.source_snapshot()
        markdown_before = self.markdown_snapshot()
        staged = git(self.root, "ls-files", "--stage").stdout
        batch = prepare_shared_root(self.root)
        with mock.patch(__name__ + ".check_shared_root", side_effect=ValueError("fixture stop")):
            with self.assertRaisesRegex(ValueError, "fixture stop"):
                execute_shared_root(self.root, batch)
        self.assertEqual(self.source_snapshot(), before)
        self.assertEqual(self.markdown_snapshot(), markdown_before)
        self.assertEqual(git(self.root, "ls-files", "--stage").stdout, staged)
        self.assertFalse((self.root / SHARED_ARCHIVE).exists())
        self.assertEqual(check_legacy(self.root), 3 + len(T14_AUTHORIZED_REPAIRS))

    def test_missing_source_stops_without_partial_move(self):
        (self.root / ARCHIVE / "audits").rename(self.root / "audits-held")
        before = self.source_snapshot()
        with self.assertRaises(ValueError):
            prepare_shared_root(self.root)
        self.assertEqual(self.source_snapshot(), before)
        self.assertFalse((self.root / SHARED_ARCHIVE).exists())
        (self.root / "audits-held").rename(self.root / ARCHIVE / "audits")

    def test_ignored_descendant_stops_without_partial_move(self):
        ignored = self.run_name + "/ignored.md"
        exclude = self.root / ".git/info/exclude"
        exclude.write_text(exclude.read_text() + f"\nharness/runs/archive/runs/{ignored}\n")
        self.write(ARCHIVE / "runs" / self.run_name / "ignored.md", "ignored evidence")
        self.assert_rejection_is_atomic()

    def test_untracked_descendant_stops_without_partial_move(self):
        self.write(ARCHIVE / "runs" / self.run_name / "untracked.md", "untracked evidence")
        self.assert_rejection_is_atomic()

    def test_unindexed_record_folder_stops_without_partial_move(self):
        extra = ARCHIVE / "runs" / "Agent-T88-20261109-1045"
        self.write(extra / "run.log", "unindexed record")
        git(self.root, "add", "--", str(extra))
        self.assert_rejection_is_atomic()

    def test_malformed_archive_name_stops_without_partial_move(self):
        index = ARCHIVE / "runs/README.md"
        content = (self.root / index).read_text().replace("| Agent-T1 |", "| Agent-T01 |")
        self.write(index, content)
        self.assert_rejection_is_atomic()

    def test_unresolved_reference_stops_without_partial_move(self):
        evidence = ARCHIVE / "runs" / self.run_name / "run-log.md"
        self.write(evidence, (self.root / evidence).read_text()
                   + "\n[missing](../../../../tickets/missing.md)\n")
        self.assert_rejection_is_atomic()


class OwnerExceptionArchiveFixtures(unittest.TestCase):
    report_path = Path("harness/runs/archive/exception-20261111-1117.md")

    def setUp(self):
        worktree = Path.cwd().resolve()
        temp_root = Path(tempfile.gettempdir()).resolve()
        if temp_root.is_relative_to(worktree):
            temp_root = Path("/tmp").resolve()
        require(not temp_root.is_relative_to(worktree), "fixtures must be outside worktree")
        self.temp = tempfile.TemporaryDirectory(prefix="owner-exception-fixtures-",
                                                dir=temp_root)
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name).resolve()
        git(self.root, "init", "-q")
        self.write(Path("harness/archive/README.md"),
                   "# Archived records\n\n"
                   "- [Runs](runs/README.md)\n"
                   "- [Audits](audits/README.md)\n"
                   "- [Lessons](lessons/README.md)\n")
        self.write(SHARED_ARCHIVE / "runs/README.md", render(
            "Archived runs", RUN_FIELDS, []))
        audit_fields = RUN_FIELDS.copy()
        audit_fields[0] = "Check ID"
        self.write(SHARED_ARCHIVE / "audits/README.md", render(
            "Archived audits", audit_fields, []))
        self.write(SHARED_LESSONS / "README.md", render(
            "Archived lessons", LESSON_FIELDS, []))
        self.write(Path("harness/runs/archive/.keep"), "exception report directory")
        self.write(
            Path("harness/plan.md"),
            "# Plan\n\n"
            "| [Agent-T14](tickets/done/Agent-T14.md) | done | T14 | not recorded |\n"
            "| [Agent-T34](tickets/done/Agent-T34.md) | done | T34 | not recorded |\n"
            "| [Agent-T35](tickets/done/Agent-T35.md) | done | T35 | not recorded |\n")
        self.write(Path("harness/roles/archiver.md"), "# Archiver\n")
        self.write(Path("harness/roles/orchestrator.md"), "# Orchestrator\n")
        self.write(Path("harness/tickets/done/Agent-T14.md"), "# Done T14\n")
        self.write(Path("harness/tickets/done/Agent-T34.md"), "# Done T34\n")
        self.write(Path("harness/tickets/done/Agent-T35.md"), "# Done T35\n")
        self.dispositions = {
            OWNER_EXCEPTION_RUNS[6]:
                "Proposal 1 applied; Proposal 2 applied; original Application Status retained.",
            OWNER_EXCEPTION_RUNS[7]:
                "No proposals; no additional application required.",
            OWNER_EXCEPTION_RUNS[8]:
                "No proposals; no additional application required.",
        }
        for lesson_name in sorted(self.dispositions):
            source = Path("harness/lessons") / f"lesson-{lesson_name}.md"
            body = f"# Lesson {lesson_name}\n\n"
            if lesson_name == OWNER_EXCEPTION_RUNS[6]:
                body += ("[Archiver](../roles/archiver.md)\n\n"
                         "[Orchestrator](../roles/orchestrator.md)\n\n"
                         "[T34](../tickets/done/Agent-T34.md)\n\n"
                         "[T35](../tickets/done/Agent-T35.md)\n\n"
                         "## Proposal 1: Keep lifecycle status out of maintenance commits\n\n"
                         "Proposal evidence.\n\n"
                         "## Proposal 2: Reconcile every archive repair before authorization\n\n"
                         "Proposal evidence.\n\n"
                         "## Application Status\n\n"
                         "- Proposal 1: applied.\n"
                         "- Proposal 2: applied.\n")
            else:
                body += "## No proposals\n\nNo actionable harness proposals.\n"
            self.write(source, body)

        repair_by_document = {}
        for (document, old_target, _), count in OWNER_EXCEPTION_TICKET_REPAIRS.items():
            repair_by_document.setdefault(document, []).extend([old_target] * count)
        for name in OWNER_EXCEPTION_RUNS:
            run_root = Path("harness/runs") / name
            run_log = run_root / "run.log"
            targets = repair_by_document.get(run_log, [])
            lines = [f"# Run {name}"]
            if name == OWNER_EXCEPTION_RUNS[7]:
                lines.append(T34_FINAL_MERGED_CLOSEOUT)
            else:
                lines.append(f"Outcome: {OWNER_EXCEPTION_EXPECTATIONS[name][0]}")
            lines.extend(f"[Ticket]({target})" for target in targets)
            if name.startswith("Agent-T14-") and name != OWNER_EXCEPTION_RUNS[0]:
                prior = OWNER_EXCEPTION_RUNS[OWNER_EXCEPTION_RUNS.index(name) - 1]
                lines.append(f"[Previous leg](../{prior}/run.log)")
            if name == OWNER_EXCEPTION_RUNS[7]:
                lines.append("[Plan](../../plan.md)")
            self.write(run_log, "\n".join(lines) + "\n")
            self.write(run_root / "evidence/nested.md",
                       f"# Recursive evidence for {name}\n")
            if name == OWNER_EXCEPTION_RUNS[6]:
                self.write(run_root / "evidence/implementor-revision-checks.md",
                           "[Ticket](../../../tickets/Agent-T14.md)\n")
                self.write(run_root / "evidence/orchestrator-revision-checks.md",
                           "[Ticket](../../../tickets/Agent-T14.md)\n")
            if name == OWNER_EXCEPTION_RUNS[5]:
                self.write(run_root / "evaluator-verdict-1.md",
                           "# Evaluator\n\n- **Verdict:** revise\n")
            elif name == OWNER_EXCEPTION_RUNS[7]:
                self.write(run_root / "evaluator-verdict-1.md",
                           "# Evaluator\n\n- **Verdict: pass.**\n")
            elif name == OWNER_EXCEPTION_RUNS[8]:
                self.write(run_root / "evaluator-verdict-1.md",
                           "# Evaluator\n\n**Verdict: pass**\n")
            elif name == OWNER_EXCEPTION_RUNS[6]:
                self.write(run_root / "evaluator-verdict-1.md",
                           "# Evaluator\n\n- **Verdict:** pass\n")
        t14_lesson = (Path("harness/lessons")
                      / "lesson-Agent-T14-20261110-1805.md")
        self.write(t14_lesson, (self.root / t14_lesson).read_text()
                   + "\nThe continuation analyzes Agent-T14-20261110-1641, "
                   "Agent-T14-20261110-1719, and Agent-T14-20261110-1726.\n")
        lesson_doc = Path("harness/lessons/lesson-Agent-T14-20261110-1805.md")
        self.write(lesson_doc, (self.root / lesson_doc).read_text()
                   + "\n[Old evidence](../runs/Agent-T14-20261110-1726/run.log)\n")
        self.write(Path("harness/runs/Agent-T14-20261110-1544/evidence/historical.md"),
                   "[Old missing ticket](../../tickets/obsolete-Agent-T14.md)\n"
                   "Inline historical reference stays literal: "
                   "`../../tickets/obsolete-Agent-T14.md`.\n")
        git(self.root, "add", ".")
        self.manifest = self.make_manifest()

    def write(self, path, data):
        absolute = self.root / path
        absolute.parent.mkdir(parents=True, exist_ok=True)
        absolute.write_bytes(data if isinstance(data, bytes) else data.encode("utf-8"))

    def make_manifest(self):
        candidates = []
        for name in OWNER_EXCEPTION_RUNS:
            outcome, evaluation, lesson_name = OWNER_EXCEPTION_EXPECTATIONS[name]
            disposition = self.dispositions.get(
                lesson_name, "No proposals; no additional application required.")
            candidates.append(dict(
                basename=name,
                outcome=outcome,
                evaluation=evaluation,
                source=f"harness/runs/{name}",
                evidence="run.log",
                lesson=f"harness/lessons/lesson-{lesson_name}.md",
                token_cost="not recorded",
                disposition=disposition,
                eligibility="owner-exception" if name.startswith("Agent-T14-") else "normal",
            ))
        lessons = [
            dict(basename=name, source=f"harness/lessons/lesson-{name}.md",
                 disposition=self.dispositions[name])
            for name in sorted(self.dispositions)
        ]
        return {
            "owner_exception": {
                "report_path": str(self.report_path),
                "authorization": "Agent-T36 owner authorization for the exact Agent-T14 chain, Agent-T34, and Agent-T35 batch.",
            },
            "runs": candidates,
            "lessons": lessons,
        }

    def snapshot(self):
        files = {}
        for path in self.root.rglob("*"):
            if ".git" in path.parts:
                continue
            relative = str(path.relative_to(self.root))
            if path.is_symlink():
                files[relative] = b"SYMLINK:" + os.fsencode(os.readlink(path))
            elif path.is_file():
                files[relative] = path.read_bytes()
        directories = {str(path.relative_to(self.root))
                       for path in self.root.rglob("*")
                       if path.is_dir() and not path.is_symlink()
                       and ".git" not in path.parts}
        return files, directories, (self.root / ".git/index").read_bytes()

    def assert_rejection_is_atomic(self):
        before = self.snapshot()
        with self.assertRaises((ValueError, KeyError)):
            archive_exception_manifest(self.root, self.manifest)
        self.assertEqual(self.snapshot(), before)

    def test_exact_batch_archives_and_preserves_every_evidenced_field(self):
        before_files = self.snapshot()[0]
        before_index = self.snapshot()[2]
        batch = archive_exception_manifest(self.root, self.manifest)
        self.assertEqual(before_files, self.snapshot()[0], "planning wrote files")
        authorized = [repair for repair in batch["repairs"]
                      if repair["category"] == "owner-authorized-ticket"]
        self.assertEqual(len(authorized), 13)
        self.assertEqual(sum(repair["occurrence_count"] for repair in authorized), 16)
        ordinary_repairs = {
            (repair["source_document"], repair["old"], repair["new"])
            for repair in batch["repairs"] if repair["category"] == "relocation-only"
        }
        self.assertIn((
            "harness/lessons/lesson-Agent-T14-20261110-1805.md",
            "../roles/archiver.md", "../../roles/archiver.md"), ordinary_repairs)
        self.assertIn((
            "harness/lessons/lesson-Agent-T14-20261110-1805.md",
            "../roles/orchestrator.md", "../../roles/orchestrator.md"), ordinary_repairs)
        self.assertIn((
            "harness/runs/Agent-T34-20261111-0921/run.log",
            "../../plan.md", "../../../plan.md"), ordinary_repairs)
        self.assertEqual(batch["preexisting_unresolved"], [
            {"document": "harness/runs/Agent-T14-20261110-1544/evidence/historical.md",
             "target": "../../tickets/obsolete-Agent-T14.md"},
        ])
        report = execute_archive_exception(self.root, batch)
        self.assertEqual(report["authorized_mappings"], 13)
        self.assertEqual(report["authorized_occurrences"], 16)
        self.assertEqual(check_shared_root(self.root), len(OWNER_EXCEPTION_RUNS))

        run_fields, run_rows = table(
            (self.root / SHARED_ARCHIVE / "runs/README.md").read_text())
        self.assertEqual(run_fields, RUN_FIELDS)
        indexed = {row[0] + "-" + datetime.datetime.strptime(
            row[1], "%Y-%m-%d %H:%M").strftime("%Y%m%d-%H%M"): row
                   for row in run_rows}
        for name, (outcome, _, lesson_name) in OWNER_EXCEPTION_EXPECTATIONS.items():
            row = indexed[name]
            self.assertEqual(row[4], outcome)
            self.assertEqual(row[6], "not recorded")
            self.assertEqual(local_target(
                self.root, SHARED_ARCHIVE / "runs/README.md", LINK.findall(row[5])[0]),
                SHARED_LESSONS / f"lesson-{lesson_name}.md")
            destination = SHARED_ARCHIVE / "runs" / name
            source = Path("harness/runs") / name
            self.assertFalse((self.root / source).exists())
            self.assertTrue((self.root / destination).is_dir())
            self.assertEqual(shared_inventory(self.root, destination),
                             batch["after"][str(source)])

        lesson_fields, lesson_rows = table(
            (self.root / SHARED_LESSONS / "README.md").read_text())
        self.assertEqual(lesson_fields, LESSON_FIELDS)
        self.assertEqual({row[0] for row in lesson_rows},
                         set(self.dispositions))
        self.assertEqual({row[0]: row[6] for row in lesson_rows}, self.dispositions)
        self.assertEqual(
            {path.name for path in (self.root / SHARED_LESSONS).glob("lesson-*.md")},
            {f"lesson-{name}.md" for name in self.dispositions},
            "no placeholder lesson may be created")

        exception_text = (self.root / self.report_path).read_text()
        self.assertIn("normal eligibility", exception_text.lower())
        self.assertIn("Evaluator revise", exception_text)
        self.assertIn("does not resolve any blocker", exception_text)
        self.assertIn("evaluator-verdict-1.md: revise", exception_text)
        self.assertIn("evaluator-verdict-1.md: pass", exception_text)
        runs_index_text = (self.root / SHARED_ARCHIVE / "runs/README.md").read_text()
        lessons_index_text = (self.root / SHARED_LESSONS / "README.md").read_text()
        self.assertIn("Owner-requested Agent-T14 continuation exception", runs_index_text)
        self.assertIn("Owner-requested Agent-T14 continuation exception", lessons_index_text)
        self.assertGreater(runs_index_text.index("Owner-requested"),
                           runs_index_text.index("| Agent-T35 |"))
        self.assertGreater(lessons_index_text.index("Owner-requested"),
                           lessons_index_text.index("| Agent-T35-20261111-0951 |"))

        historical = (self.root / SHARED_ARCHIVE / "runs" /
                      OWNER_EXCEPTION_RUNS[0] / "evidence/historical.md").read_bytes()
        self.assertEqual(historical,
                         before_files["harness/runs/Agent-T14-20261110-1544/evidence/historical.md"])
        self.assertIn("obsolete-Agent-T14.md", historical.decode())
        self.assertIn("Inline historical reference stays literal", historical.decode())
        for name in OWNER_EXCEPTION_RUNS[1:7]:
            document = SHARED_ARCHIVE / "runs" / name / "run.log"
            text = (self.root / document).read_text()
            previous_target = next(target for label, target in re.findall(
                r"(?<!!)\[([^\]\n]*)\]\(([^)\s]+)\)", text)
                                   if label == "Previous leg")
            previous_name = OWNER_EXCEPTION_RUNS[OWNER_EXCEPTION_RUNS.index(name) - 1]
            self.assertEqual(local_target(self.root, document, previous_target),
                             SHARED_ARCHIVE / "runs" / previous_name / "run.log")
        t14_lesson_path = SHARED_LESSONS / "lesson-Agent-T14-20261110-1805.md"
        t14_lesson_text = (self.root / t14_lesson_path).read_text()
        old_evidence_target = next(target for label, target in re.findall(
            r"(?<!!)\[([^\]\n]*)\]\(([^)\s]+)\)", t14_lesson_text)
                                   if label == "Old evidence")
        self.assertEqual(local_target(self.root, t14_lesson_path, old_evidence_target),
                         SHARED_ARCHIVE / "runs" / OWNER_EXCEPTION_RUNS[5] / "run.log")
        repairs_by_source_document = {}
        for repair in batch["repairs"]:
            repairs_by_source_document.setdefault(
                repair["source_document"], []).append(repair)
        for source, destination in batch["moves"]:
            destination_absolute = self.root / destination
            source_inventory = batch["before"][str(source)]
            is_directory = source_inventory.get(".") == "directory"
            source_relatives = (
                [relative for relative, kind in source_inventory.items()
                 if relative != "." and kind != "directory"]
                if is_directory else [source.name])
            expected_inventory = source_inventory.copy()
            for relative_to_source in source_relatives:
                source_document = (source / relative_to_source).as_posix() if is_directory \
                    else source.as_posix()
                expected = before_files[source_document].decode("utf-8")
                for repair in repairs_by_source_document.get(source_document, []):
                    target_pattern = re.compile(
                        r"(?<!!)\[([^\]\n]*)\]\("
                        + re.escape(repair["old"]) + r"\)")
                    expected, replacements = target_pattern.subn(
                        lambda match: f"[{match.group(1)}]({repair['new']})",
                        expected)
                    self.assertEqual(replacements, repair["occurrence_count"],
                                     f"repair count differs for {source_document}")
                expected_bytes = expected.encode("utf-8")
                destination_file = (destination_absolute / relative_to_source
                                    if is_directory else destination_absolute)
                self.assertEqual(destination_file.read_bytes(), expected_bytes,
                                 f"unapproved byte change: {destination_file}")
                inventory_key = relative_to_source if is_directory else "."
                expected_inventory[inventory_key] = hashlib.sha256(expected_bytes).hexdigest()
            self.assertEqual(shared_inventory(self.root, destination), expected_inventory,
                             f"complete selected source/destination inventory differs: {source}")
            self.assertFalse((self.root / source).exists(), f"selected source remains: {source}")
        self.assertEqual(self.snapshot()[2], before_index, "Git index changed")
        after_files = self.snapshot()[0]
        moved_sources = [Path(candidate["source"]) for candidate in self.manifest["runs"]]
        moved_sources.extend(Path(lesson["source"]) for lesson in self.manifest["lessons"])
        changed_indexes = {str(SHARED_ARCHIVE / "runs/README.md"),
                           str(SHARED_LESSONS / "README.md")}
        for path, content in before_files.items():
            if path in changed_indexes or any(
                    Path(path) == source or Path(path).is_relative_to(source)
                    for source in moved_sources):
                continue
            self.assertEqual(after_files[path], content, "unrelated file changed: " + path)

    def test_t34_t35_recorded_formats_are_supported_but_mismatches_fail_closed(self):
        batch = archive_exception_manifest(self.root, self.manifest)
        self.assertEqual(len(batch["moves"]), 12)

        t34_log = self.root / "harness/runs/Agent-T34-20261111-0921/run.log"
        original_log = t34_log.read_text()
        actual_record = T34_FINAL_MERGED_CLOSEOUT
        self.assertIn(actual_record, original_log)
        self.assertEqual(
            recorded_outcome(original_log, "Agent-T34-20261111-0921", "done"),
            None)
        t34_verdict = self.root / (
            "harness/runs/Agent-T34-20261111-0921/evaluator-verdict-1.md")
        self.assertEqual(recorded_verdict(t34_verdict.read_text()), "pass")
        t35_verdict = self.root / (
            "harness/runs/Agent-T35-20261111-0951/evaluator-verdict-1.md")
        self.assertEqual(recorded_verdict(t35_verdict.read_text()), "pass")

        original_verdict = t34_verdict.read_text()
        for path, original, changed in (
                (t34_log, original_log,
                 original_log.replace(
                     actual_record,
                     actual_record.replace(
                         "outcome is `done`", "outcome is `stopped`"), 1)),
                (t34_log, original_log,
                 original_log.replace(
                     actual_record,
                     actual_record[:actual_record.index(
                         ". The final run-record commit will")], 1)),
                (t34_log, original_log,
                 original_log.replace(actual_record + "\n", "", 1)),
                (t34_log, original_log,
                 original_log.replace(
                     actual_record,
                     actual_record + "\nOutcome: stopped", 1)),
                (t34_verdict, original_verdict,
                 original_verdict.replace("Verdict: pass.", "Verdict: revise.", 1))):
            with self.subTest(path=path.name):
                path.write_text(changed)
                self.assert_rejection_is_atomic()
                path.write_text(original)

    def test_manifest_disposition_must_match_authoritative_lesson_status(self):
        declined = "Proposal 1 declined; Proposal 2 declined."
        for candidate in self.manifest["runs"]:
            if candidate["basename"].startswith("Agent-T14-"):
                candidate["disposition"] = declined
        self.manifest["lessons"][0]["disposition"] = declined
        self.assert_rejection_is_atomic()

    def test_dangling_run_and_lesson_destinations_reject_planning_and_execution(self):
        batch = archive_exception_manifest(self.root, self.manifest)
        destinations = (
            SHARED_ARCHIVE / "runs" / OWNER_EXCEPTION_RUNS[0],
            SHARED_LESSONS / "lesson-Agent-T14-20261110-1805.md",
        )
        for destination in destinations:
            dangling = self.root / destination
            dangling.parent.mkdir(parents=True, exist_ok=True)
            dangling.symlink_to(self.root / "missing-destination-target")
            before = self.snapshot()
            for operation in ("planning", "execution"):
                with self.subTest(destination=str(destination), operation=operation):
                    with self.assertRaisesRegex(ValueError, "destination collision"):
                        if operation == "planning":
                            archive_exception_manifest(self.root, self.manifest)
                        else:
                            execute_archive_exception(self.root, batch)
                    self.assertEqual(self.snapshot(), before,
                                     "collision changed sources, indexes, reports or Git index")
                    self.assertTrue(dangling.is_symlink(),
                                    "dangling destination symlink was replaced")
                    self.assertEqual(os.readlink(dangling),
                                     str(self.root / "missing-destination-target"))
            dangling.unlink()

    def test_reviewed_cli_operation_is_end_to_end_and_keeps_runtime_report(self):
        manifest_path = Path("harness/runs/archive-exception-fixture.json")
        self.write(manifest_path, json.dumps(self.manifest, indent=2) + "\n")
        runtime_report = Path(
            "harness/runs/Agent-T36-20261111-1117/evidence/archive-exception.json")
        (self.root / runtime_report.parent).mkdir(parents=True, exist_ok=True)
        before_plan = self.snapshot()
        plan = subprocess.run([
            os.fspath(Path(sys.executable)),
            os.fspath(Path(__file__).resolve()),
            "--archive-exception-plan", str(self.root / manifest_path),
            "--root", str(self.root),
        ], text=True, capture_output=True, check=False)
        self.assertEqual(plan.returncode, 0, plan.stdout + plan.stderr)
        self.assertEqual(self.snapshot(), before_plan, "CLI planning wrote files or changed the Git index")
        planned = json.loads(plan.stdout)
        self.assertEqual(len(planned["moves"]), 12)
        self.assertEqual(len([repair for repair in planned["repairs"]
                              if repair["category"] == "owner-authorized-ticket"]), 13)
        result = subprocess.run([
            os.fspath(Path(sys.executable)),
            os.fspath(Path(__file__).resolve()),
            "--archive-exception", str(self.root / manifest_path),
            "--report", str(runtime_report),
            "--root", str(self.root),
        ], text=True, capture_output=True, check=False)
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertIn("exact owner-requested archive exception moved", result.stdout)
        report = json.loads((self.root / runtime_report).read_text())
        self.assertEqual(report["authorized_mappings"], 13)
        self.assertEqual(report["authorized_occurrences"], 16)
        self.assertEqual(check_shared_root(self.root), len(OWNER_EXCEPTION_RUNS))
        self.assertTrue((self.root / self.report_path).is_file())

    def test_runtime_report_traversal_rejects_before_any_write(self):
        evidence_dir = Path(
            "harness/runs/Agent-T36-20261111-1117/evidence")
        self.write(evidence_dir / "active-run-marker.md", "active run evidence\n")
        batch = archive_exception_manifest(self.root, self.manifest)
        runtime_report = Path(
            "harness/runs/Agent-T36-20261111-1117/evidence/../../../roles/escape-report.json")
        outside_report = self.root / "harness/roles/escape-report.json"
        before = self.snapshot()

        with self.assertRaisesRegex(ValueError, "direct child of the active run"):
            execute_archive_exception(self.root, batch, runtime_report)

        self.assertEqual(self.snapshot(), before,
                         "traversal rejection changed sources, destinations, indexes, reports or Git index")
        self.assertFalse(outside_report.exists(),
                         "traversal report was written outside active-run evidence")

    def test_runtime_report_rejects_resolved_symlink_escape_before_any_write(self):
        run_dir = self.root / "harness/runs/Agent-T36-20261111-1117"
        run_dir.mkdir(parents=True)
        (run_dir / "evidence").symlink_to(
            self.root / "harness/roles", target_is_directory=True)
        batch = archive_exception_manifest(self.root, self.manifest)
        runtime_report = Path(
            "harness/runs/Agent-T36-20261111-1117/evidence/escape-report.json")
        outside_report = self.root / "harness/roles/escape-report.json"
        before = self.snapshot()

        with self.assertRaisesRegex(ValueError, "must not traverse symlinks"):
            execute_archive_exception(self.root, batch, runtime_report)

        self.assertEqual(self.snapshot(), before,
                         "symlink rejection changed sources, destinations, indexes, reports or Git index")
        self.assertFalse(outside_report.exists(),
                         "resolved report was written outside active-run evidence")

    def test_exception_report_symlink_directory_rejects_before_any_write(self):
        runtime_report = Path(
            "harness/runs/Agent-T36-20261111-1117/evidence/archive-exception.json")
        (self.root / runtime_report.parent).mkdir(parents=True)
        batch = archive_exception_manifest(self.root, self.manifest)
        with tempfile.TemporaryDirectory(
                prefix="outside-exception-report-", dir=self.root.parent) as outside:
            outside_directory = Path(outside)
            marker = outside_directory / "marker.md"
            marker.write_bytes(b"external contents must remain unchanged\n")
            report_directory = self.root / self.report_path.parent
            report_directory.rename(self.root / "held-report-directory")
            report_directory.symlink_to(outside_directory, target_is_directory=True)
            outside_report = outside_directory / self.report_path.name
            before = self.snapshot()
            outside_before = {path.name: path.read_bytes()
                              for path in outside_directory.iterdir()}

            for operation in ("plan", "execute"):
                with self.subTest(operation=operation):
                    with self.assertRaisesRegex(
                            ValueError, "owner-exception report directory must not traverse symlinks"):
                        if operation == "plan":
                            archive_exception_manifest(self.root, self.manifest)
                        else:
                            execute_archive_exception(self.root, batch, runtime_report)
                    self.assertEqual(self.snapshot(), before,
                                     "rejection changed sources, destinations, indexes, reports or Git index")
                    self.assertEqual({path.name: path.read_bytes()
                                      for path in outside_directory.iterdir()}, outside_before)
                    self.assertFalse(outside_report.exists(), "external exception report was written")
                    self.assertFalse((self.root / runtime_report).exists())
                    self.assertTrue(report_directory.is_symlink())
                    self.assertEqual(report_directory.readlink(), outside_directory)

    def test_missing_leg_lesson_association_or_exception_evidence_rejects_atomically(self):
        missing_leg = json.loads(json.dumps(self.manifest))
        missing_leg["runs"].pop(3)
        self.manifest = missing_leg
        self.assert_rejection_is_atomic()

    def test_missing_continuation_lesson_is_rejected_atomically(self):
        self.manifest["lessons"][0]["source"] = "harness/lessons/missing.md"
        self.assert_rejection_is_atomic()

    def test_mismatched_association_is_rejected_atomically(self):
        self.manifest["runs"][0]["lesson"] = "harness/lessons/lesson-Agent-T14-20261110-1544.md"
        self.assert_rejection_is_atomic()

    def test_missing_owner_exception_evidence_is_rejected_atomically(self):
        del self.manifest["owner_exception"]["authorization"]
        self.assert_rejection_is_atomic()

    def test_unlisted_run_is_rejected_atomically(self):
        self.manifest["runs"].append(self.manifest["runs"][0].copy())
        self.assert_rejection_is_atomic()

    def test_normal_eligibility_for_t34_and_t35_is_not_waived(self):
        for name in OWNER_EXCEPTION_RUNS[7:]:
            with self.subTest(run=name):
                original = self.manifest
                self.manifest = json.loads(json.dumps(original))
                candidate = next(run for run in self.manifest["runs"]
                                 if run["basename"] == name)
                candidate["outcome"] = "awaiting-human"
                self.assert_rejection_is_atomic()
                self.manifest = json.loads(json.dumps(original))
                candidate = next(run for run in self.manifest["runs"]
                                 if run["basename"] == name)
                candidate["evaluation"] = "revise"
                self.assert_rejection_is_atomic()
                self.manifest = json.loads(json.dumps(original))
                candidate = next(run for run in self.manifest["runs"]
                                 if run["basename"] == name)
                candidate["disposition"] = "Proposal pending."
                lesson = next(item for item in self.manifest["lessons"]
                              if item["basename"] == name)
                lesson["disposition"] = candidate["disposition"]
                self.assert_rejection_is_atomic()
                self.manifest = json.loads(json.dumps(original))
                plan = self.root / "harness/plan.md"
                plan_bytes = plan.read_bytes()
                ticket_id = name.split("-2026", 1)[0]
                plan.write_text(plan.read_text().replace(
                    f"[{ticket_id}](tickets/done/{ticket_id}.md) | done |",
                    f"[{ticket_id}](tickets/done/{ticket_id}.md) | in-progress |"))
                self.assert_rejection_is_atomic()
                plan.write_bytes(plan_bytes)

    def test_unlisted_ticket_repair_stops_before_writes(self):
        source = self.root / "harness/runs/Agent-T14-20261110-1805/run.log"
        source.write_text(source.read_text() + "[Other ticket](../../tickets/done/Agent-T34.md)\n")
        git(self.root, "add", "--", str(source.relative_to(self.root)))
        self.assert_rejection_is_atomic()

    def test_recursive_ignore_and_tracking_checks_stop_before_writes(self):
        ignored_file = self.root / ".git/info/exclude"
        ignored_file.write_text(ignored_file.read_text()
                                + "\nharness/archive/runs/Agent-T14-20261110-1726/evidence/nested.md\n")
        self.assert_rejection_is_atomic()
        ignored_file.write_text(ignored_file.read_text().replace(
            "\nharness/archive/runs/Agent-T14-20261110-1726/evidence/nested.md\n", ""))
        untracked = self.root / "harness/runs/Agent-T14-20261110-1726/untracked.md"
        untracked.write_text("untracked evidence\n")
        self.assert_rejection_is_atomic()

    def test_destination_collision_stops_before_writes(self):
        collision = SHARED_ARCHIVE / "runs" / OWNER_EXCEPTION_RUNS[0] / "sentinel"
        self.write(collision, "do not overwrite")
        git(self.root, "add", "--", str(collision))
        self.assert_rejection_is_atomic()

    def test_execution_failure_rolls_back_moves_indexes_reports_and_git_index(self):
        batch = archive_exception_manifest(self.root, self.manifest)
        before = self.snapshot()
        original_check = check_shared_root
        call_count = 0

        def fail_after_writes(root):
            nonlocal call_count
            call_count += 1
            if call_count > 1:
                raise ValueError("injected post-move verification failure")
            return original_check(root)

        globals()["check_shared_root"] = fail_after_writes
        try:
            with self.assertRaisesRegex(ValueError, "injected post-move"):
                execute_archive_exception(self.root, batch)
        finally:
            globals()["check_shared_root"] = original_check
        self.assertEqual(self.snapshot(), before)
        self.assertFalse((self.root / self.report_path).exists())

    def test_plan_detects_newly_unresolved_reference_before_any_write(self):
        batch = archive_exception_manifest(self.root, self.manifest)
        # This link resolves now, but would become unresolved if the planned run move
        # happened without its newly required repair.
        document = Path("harness/roles/learner.md")
        target = "../runs/Agent-T14-20261110-1805/run.log"
        self.write(document, f"[Selected run]({target})\n")
        source_target = local_target(self.root, document, target)
        destination_target = batch["mapping"][source_target]
        self.assertTrue((self.root / source_target).is_file(),
                        "link must resolve before the planned move")
        self.assertEqual(destination_target,
                         Path("harness/archive/runs/Agent-T14-20261110-1805/run.log"))
        planned_after = archive_exception_manifest(self.root, self.manifest)
        repair = next(repair for repair in planned_after["repairs"]
                      if repair["source_document"] == str(document)
                      and repair["old"] == target)
        self.assertEqual(repair["category"], "relocation-only")
        self.assertEqual(
            (self.root / document.parent / repair["new"]).resolve(),
            self.root / destination_target)
        unchanged_after_move = (self.root / document.parent / target).resolve()
        self.assertEqual(unchanged_after_move, self.root / source_target)
        self.assertIn(source_target, batch["mapping"],
                      "the unchanged target is a selected source removed by the move")
        self.assertNotEqual(batch["mapping"][source_target], source_target,
                            "the planned move relocates the target away from the unchanged href")
        git(self.root, "add", "--", str(document))
        before = self.snapshot()
        with self.assertRaisesRegex(ValueError, "batch changed after review"):
            execute_archive_exception(self.root, batch)
        self.assertEqual(self.snapshot(), before)


def main():
    global ARCHIVE, LESSONS
    parser = argparse.ArgumentParser(description=__doc__)
    operation = parser.add_mutually_exclusive_group()
    operation.add_argument("--self-test", action="store_true")
    operation.add_argument("--plan", action="store_true")
    operation.add_argument("--migrate", action="store_true")
    operation.add_argument("--relocate-plan", action="store_true")
    operation.add_argument("--relocate", action="store_true")
    operation.add_argument("--verify-relocation-report", type=Path)
    operation.add_argument("--check", action="store_true")
    operation.add_argument("--archive", type=Path)
    operation.add_argument("--archive-exception", type=Path)
    operation.add_argument("--archive-exception-plan", type=Path)
    operation.add_argument("--verify-report", type=Path)
    parser.add_argument("--root", type=Path, default=Path.cwd())
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    if args.self_test or not any((
        args.plan, args.migrate, args.relocate_plan, args.relocate,
        args.verify_relocation_report, args.check, args.archive, args.archive_exception,
        args.archive_exception_plan, args.verify_report
    )):
        unittest.main(argv=[__file__], verbosity=2)
        return
    root = args.root.resolve()
    if (args.archive or args.archive_exception or args.archive_exception_plan
            or args.verify_report) \
            and (root / SHARED_ARCHIVE / "README.md").is_file():
        ARCHIVE, LESSONS = SHARED_ARCHIVE, SHARED_LESSONS
    if args.relocate_plan:
        batch = prepare_shared_root(root)
        unresolved = uncovered_repairs(batch["repairs"])
        print(json.dumps(dict(
            moves=[list(map(str, pair)) for pair in batch["moves"]],
            before=batch["before"],
            repairs=batch["repairs"],
            authorization_reconciliation=dict(
                uncovered=unresolved,
                consolidated_request=repair_authorization_request(unresolved),
            ),
            tracked_files=batch["tracked_files"],
            index_paths=batch["index_paths"],
        ), indent=2))
        return
    if args.relocate:
        require(args.report is not None and not os.path.lexists(args.report),
                "relocation report missing or collision")
        require(args.report.parent.is_dir(), "relocation report directory is missing")
        report = execute_shared_root(root, prepare_shared_root(root))
        args.report.write_text(json.dumps(report, indent=2) + "\n")
        print("OK: shared archive roots relocated; recursive inventories, hashes and links verified; "
              + str(args.report))
        return
    if args.verify_relocation_report:
        report = json.loads(args.verify_relocation_report.read_text())
        count = verify_shared_report(root, report)
        print(f"OK: {count} shared archive roots verified; exact repairs and inventories match report")
        return
    if args.verify_report:
        count = verify_report(root, json.loads(args.verify_report.read_text()))
        print(f"OK: {count} original entries mapped exactly once; inventories, hashes, outcomes, lessons and repair links verified")
        return
    if args.archive_exception or args.archive_exception_plan:
        manifest_path = args.archive_exception or args.archive_exception_plan
        manifest = json.loads(manifest_path.read_text())
        batch = archive_exception_manifest(root, manifest)
        if args.archive_exception_plan:
            print(json.dumps(dict(
                moves=[list(map(str, pair)) for pair in batch["moves"]],
                before=batch["before"],
                after=batch["after"],
                repairs=batch["repairs"],
                tracked_files=batch["tracked_files"],
                preexisting_unresolved=batch["preexisting_unresolved"],
                report_path=str(batch["report_path"]),
                index_paths=batch["index_paths"],
            ), indent=2))
            return
        require(args.report is not None, "runtime report path is required")
        report = execute_archive_exception(root, batch, args.report)
        print("OK: exact owner-requested archive exception moved; outcomes, lessons, "
              "inventories, hashes and link repairs verified; " + str(args.report))
        return
    if args.check:
        print(f"OK: {check(root)} split archive entries, lesson fields/associations, navigation and links")
        return
    candidates = json.loads(args.archive.read_text()) if args.archive else migration_candidates(root)
    batch = prepare(root, candidates, migration=not args.archive)
    if args.plan:
        print(json.dumps(dict(candidates=candidates, before=batch["before"],
                              moves=[list(map(str, pair)) for pair in batch["moves"]],
                              repairs=batch["repairs"]), indent=2))
        return
    require(args.report is not None and not os.path.lexists(args.report),
            "report missing or collision")
    report = execute(root, batch)
    args.report.write_text(json.dumps(report, indent=2) + "\n")
    print(f"OK: {len(candidates)} complete folders archived; inventories/hashes and links verified; {args.report}")


if __name__ == "__main__":
    main()
