#!/usr/bin/env python3
"""Static contract and synthetic, standard-library lesson closeout regression."""

from __future__ import annotations

import os
import re
import tempfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
CURRENT_ARCHIVE_RUN_REQUIREMENT = (
    "independently inspect `harness/runs/` and `harness/archive/runs/`"
)
CURRENT_ARCHIVE_AUDIT_REQUIREMENT = "`harness/archive/audits/`"
REQUIRED_GUIDANCE = {
    "harness/roles/ticket-author.md": (
        "exact relative lesson path",
        "proposal number",
        "multiple proposals",
        "similar wording or topic is not proof",
        "tracked, not applied",
        "accepted evaluation",
        "owning-document evidence",
        "exact lesson filename",
    ),
    "harness/templates/ticket.md": (
        "lesson provenance",
        "proposal number",
        "tracked, not applied",
        "independent evaluation",
        "owning-document verification",
        "idempotent",
    ),
    "harness/roles/learner.md": (
        "exact lesson path and proposal number",
        "duplicate proposals",
        "tracked, not applied",
        "completed ticket",
        "accepted evaluator record",
        "archive-index disposition",
        "scope-gate allowances",
        "completed ticket already declares",
        "basename to be exactly `<supplied id>-<yyyymmdd-hhmm>`",
        "valid calendar date and time",
        CURRENT_ARCHIVE_RUN_REQUIREMENT,
        "in addition to following continuation links",
        "all earlier runs of that exact ticket",
        "order them oldest first",
        "exclude longer ids, unrelated tickets, and later runs",
        "do not infer a history leg from a malformed or ambiguous folder name",
        "malformed or ambiguous names when they affect history resolution",
        "relevant logs, handoffs, verdicts, stop reasons, and human-acceptance records",
        "every earlier paused leg discovered independently or identified by continuation links",
        "each human's response and disposition",
        "each response and disposition as evidence",
        "do not treat a missing response as acceptance",
        "report a missing record, response, or disposition explicitly",
        "canonical ticket specification and relevant ticket role contracts",
        "every evaluator dispatch and outcome link",
        "check definition in `harness/checks/`",
        "auditor and orchestrator contracts",
        "compliance ledger in `harness/plan.md`",
        "audit report",
        CURRENT_ARCHIVE_AUDIT_REQUIREMENT,
        "exact `<check id>-<yyyymmdd-hhmm>` folder names and valid calendar timestamps",
        "exclude longer ids, unrelated checks, and later runs",
        "earlier orchestrated runs with a `run.log`",
        "standalone report-only folder may provide context but is not an orchestrated history leg",
        "do not apply ticket evaluator-verdict procedures or ticket specifications to an audit run unless the check explicitly requires them",
        "run archive indexes",
        "audit archive indexes",
        "missing, ambiguous, or inconsistent history must remain explicit",
        "follow `harness/templates/lesson.md` exactly",
        "# lessons proposal: <run-id>",
        "## proposal n: <imperative title>",
        "the prompting evidence is `<run-folder>/<artifact>`:",
        "the concrete edit belongs in `<harness document>`:",
        "## no proposals",
        "no actionable harness proposals.",
        "## application status",
        "remove the template comment block",
        "do not add a run summary or verdict",
        "initialize each actionable proposal as pending and not applied",
        "initialize a no-proposals lesson as no application required",
        "one status entry for every proposal",
        "its plan row has status `done` or its specification is under `harness/tickets/done/`",
        "do not edit or move the specification",
        "report the inconsistency without changing the index or ticket",
        "neither done signal alone establishes application",
        "accepted evaluation, exact provenance, current owning-document evidence, and exact scope authorization",
        "exact lesson path and proposal-section count",
        "count proposal sections, not distinct tickets",
        "each created or reconciled ticket id and specification path",
        "every unresolved proposal or authoring error",
        "do not return a run summary, verdict recap, or other narrative",
    ),
    "harness/roles/orchestrator.md": (
        "every exact lesson/proposal association",
        "passing independent evaluator verdict",
        "current owning document",
        "accepted closeout commit",
        "exact lesson filename",
        "idempotent",
        "awaits human input",
        "completed ticket specification unchanged",
    ),
    "harness/roles/archiver.md": (
        "only the exact associated proposal's application status entry",
        "archive-index disposition",
        "exact paths",
        "passing independent evaluation",
        "preserve every other byte",
    ),
}

ASSOC_RE = re.compile(r"Source: (harness/lessons/\S+\.md), Proposal ([1-9][0-9]*)")
EVALUATION_RE = re.compile(r"Accepted evaluation: (harness/runs/\S+\.md)")
STATUS_RE = re.compile(r"(?m)^- Proposal ([1-9][0-9]*): (.*)$")
PROPOSAL_RE = re.compile(r"(?m)^## Proposal ([1-9][0-9]*):")


def is_applied_status(line: str) -> bool:
    return re.search(r": applied;", line) is not None


class FixtureError(AssertionError):
    """A synthetic fixture failed its expected contract."""


def check_guidance(contents: dict[str, str]) -> list[str]:
    failures: list[str] = []
    for path, phrases in REQUIRED_GUIDANCE.items():
        text = contents.get(path, "").lower()
        for phrase in phrases:
            if phrase.lower() not in text:
                failures.append(f"{path}: missing guidance phrase {phrase!r}")
    return failures


def read_guidance() -> dict[str, str]:
    return {
        path: (ROOT / path).read_text(encoding="utf-8")
        for path in REQUIRED_GUIDANCE
    }


def relative_link(source: Path, target: Path, label: str) -> str:
    return f"[{label}]({os.path.relpath(target, source.parent)})"


def links_resolve(markdown: str, source: Path) -> bool:
    targets = re.findall(r"\[[^\]]+\]\(([^)]+)\)", markdown)
    return all((source.parent / target).resolve().is_file() for target in targets)


def closeout(
    repo: Path,
    ticket_path: str,
    associations: list[tuple[str, int]],
    declared_paths: set[str],
    *,
    outcome: str = "done",
    evaluation: str = "pass",
    verified: bool = True,
    omit_owner: bool = False,
) -> tuple[bool, list[str], list[str]]:
    """Apply synthetic closeout only when every required fact is verified."""
    ticket = repo / ticket_path
    before_ticket = ticket.read_bytes()
    spec = ticket.read_text(encoding="utf-8")
    ticket_id = Path(ticket_path).stem
    blockers: list[str] = []
    edits: list[tuple[Path, str, str]] = []
    exact_sources = ASSOC_RE.findall(spec)

    if outcome != "done":
        blockers.append(f"ticket outcome is {outcome}, not done")
    if evaluation != "pass":
        blockers.append("independent evaluation did not pass")
    if not verified:
        blockers.append("owning-document application is partial or unverified")
    evaluation_records = EVALUATION_RE.findall(spec)
    if len(evaluation_records) != 1:
        blockers.append("accepted evaluation record is missing or ambiguous in ticket")
    elif not (repo / evaluation_records[0]).is_file() or "Verdict: pass" not in (
        repo / evaluation_records[0]
    ).read_text(encoding="utf-8"):
        blockers.append("accepted evaluation record is missing or does not pass")

    for lesson_path, number in associations:
        association = (lesson_path, str(number))
        if exact_sources.count(association) != 1:
            blockers.append(
                f"association {lesson_path} Proposal {number} is missing or ambiguous in ticket"
            )
            continue

        lesson = repo / lesson_path
        if not lesson.is_file():
            blockers.append(f"lesson is missing: {lesson_path}")
            continue
        lesson_text = lesson.read_text(encoding="utf-8")
        if PROPOSAL_RE.findall(lesson_text).count(str(number)) != 1:
            blockers.append(f"proposal is missing or ambiguous: {lesson_path} Proposal {number}")
            continue
        status_lines = [
            match.group(0)
            for match in STATUS_RE.finditer(lesson_text)
            if match.group(1) == str(number)
        ]
        if len(status_lines) != 1:
            blockers.append(f"status is missing or ambiguous: {lesson_path} Proposal {number}")
            continue
        ticket_link = relative_link(lesson, ticket, ticket_id)

        owner_match = re.search(
            rf"Owner: (harness/[^,\s]+\.md) for {re.escape(lesson_path)} Proposal {number}",
            spec,
        )
        if not owner_match:
            blockers.append(f"owning-document association is missing for Proposal {number}")
            continue
        owner_path = owner_match.group(1)
        owner = repo / owner_path
        if omit_owner or not owner.is_file():
            blockers.append(f"owning-document evidence is missing: {owner_path}")
            continue

        archived = "/archive/" in lesson_path
        index_path = "harness/lessons/archive/README.md"
        changes_needed = False
        if STATUS_RE.search(status_lines[0]).group(2).startswith("tracked, not applied"):
            changes_needed = True
        elif not is_applied_status(status_lines[0]):
            blockers.append(f"status is unresolved, not applicable: {lesson_path} Proposal {number}")
            continue

        if lesson_path not in declared_paths:
            blockers.append(f"undeclared exact path: {lesson_path}")
        if archived and index_path not in declared_paths:
            blockers.append(f"undeclared exact path: {index_path}")

        owner_link = relative_link(lesson, owner, "owning document")
        applied_entry = (
            f"- Proposal {number}: applied; {ticket_link}; {owner_link}."
        )
        old_line = status_lines[0]
        if is_applied_status(old_line):
            if ticket_link not in old_line or owner_link not in old_line:
                blockers.append(f"applied status links are incorrect: {lesson_path} Proposal {number}")
            elif not links_resolve(old_line, lesson):
                blockers.append(f"applied status link does not resolve: {lesson_path} Proposal {number}")
        elif changes_needed:
            edits.append((lesson, old_line, applied_entry))

        if archived:
            index = repo / index_path
            if not index.is_file():
                blockers.append(f"archived lesson index is missing: {index_path}")
                continue
            index_text = index.read_text(encoding="utf-8")
            needle = f"| {lesson_path} Proposal {number} |"
            rows = [line for line in index_text.splitlines() if needle in line]
            if len(rows) != 1:
                blockers.append(f"archive-index association is missing or ambiguous: {needle}")
                continue
            row = rows[0]
            if "| applied;" in row:
                expected_ticket_ref = os.path.relpath(ticket, index.parent)
                if expected_ticket_ref not in row:
                    blockers.append(f"archive-index ticket link is incorrect: {needle}")
                if not links_resolve(row, index):
                    blockers.append(f"archive-index link does not resolve: {needle}")
            elif "tracked, not applied" in row:
                if changes_needed:
                    lesson_link = relative_link(index, lesson, "lesson")
                    owner_index_link = relative_link(index, owner, "owning document")
                    ticket_index_link = relative_link(index, ticket, ticket_id)
                    new_row = row.replace(
                        "tracked, not applied",
                        f"applied; {lesson_link}; {ticket_index_link}; {owner_index_link}",
                    )
                    edits.append((index, row, new_row))
            else:
                blockers.append(f"archive-index disposition is unresolved: {needle}")

    if blockers:
        return False, blockers, []

    # Apply each uniquely located line once, and preserve every other byte.
    by_file: dict[Path, list[tuple[str, str]]] = {}
    for path, old, new in edits:
        by_file.setdefault(path, []).append((old, new))
    changed: list[str] = []
    for path, replacements in by_file.items():
        text = path.read_text(encoding="utf-8")
        for old, new in replacements:
            if text.count(old) != 1:
                return False, [f"write refused: target line is not unique in {path}"], []
            text = text.replace(old, new, 1)
        path.write_text(text, encoding="utf-8")
        changed.append(path.relative_to(repo).as_posix())

    if ticket.read_bytes() != before_ticket:
        raise FixtureError("closeout modified the ticket specification")
    for lesson_path, number in associations:
        lesson = repo / lesson_path
        line = next(
            match.group(0)
            for match in STATUS_RE.finditer(lesson.read_text(encoding="utf-8"))
            if match.group(1) == str(number)
        )
        if not is_applied_status(line) or not links_resolve(line, lesson):
            raise FixtureError(f"status or ticket/owner link did not verify: {lesson_path} Proposal {number}")
    return True, [], changed


def make_repo(
    base: Path,
    *,
    archived: bool = False,
    done_ticket: bool = False,
    ticket_id: str = "Agent-T900",
    associations: list[tuple[str, int]] | None = None,
    unrelated: bool = False,
    bad_ticket_provenance: bool = False,
) -> tuple[Path, str, list[tuple[str, int]], set[str]]:
    repo = base
    associations = associations or [
        ("harness/lessons/lesson-Agent-T900-20261110-0700.md", 1)
    ]
    ticket_rel = (
        f"harness/tickets/done/{ticket_id}.md"
        if done_ticket
        else f"harness/tickets/{ticket_id}.md"
    )
    ticket = repo / ticket_rel
    ticket.parent.mkdir(parents=True, exist_ok=True)
    lesson_paths = sorted({path for path, _ in associations})
    run_root = f"harness/runs/{ticket_id}-20261110-0700"
    ticket_lines = [
        "# Synthetic ticket",
        f"Accepted evaluation: {run_root}/evaluator-verdict-1.md",
    ]
    for index, (lesson_path, number) in enumerate(associations):
        if bad_ticket_provenance and index == 0:
            ticket_lines.append(f"Source: {lesson_path}, Proposal {number + 1}")
        else:
            ticket_lines.append(f"Source: {lesson_path}, Proposal {number}")
        ticket_lines.append(
            f"Owner: harness/roles/owner-{index}.md for {lesson_path} Proposal {number}"
        )
        owner = repo / f"harness/roles/owner-{index}.md"
        owner.parent.mkdir(parents=True, exist_ok=True)
        if not (bad_ticket_provenance and index == 0):
            owner.write_text("# Verified owning guidance\n", encoding="utf-8")

    for lesson_path in lesson_paths:
        lesson = repo / lesson_path
        lesson.parent.mkdir(parents=True, exist_ok=True)
        status_numbers = [number for path, number in associations if path == lesson_path]
        proposal_numbers = list(status_numbers)
        if unrelated:
            proposal_numbers.append(max(proposal_numbers) + 1)
        lines = ["# Synthetic lesson"]
        for number in proposal_numbers:
            lines.extend(
                [
                    f"## Proposal {number}: Synthetic topic",
                    "The proposal text remains unrelated fixture content.",
                ]
            )
        lines.append("## Application Status")
        for number in proposal_numbers:
            lines.append(
                f"- Proposal {number}: tracked, not applied; [Agent-T900]({ticket_rel_link(lesson, ticket)})."
            )
        lesson.write_text("\n".join(lines) + "\n", encoding="utf-8")

    evaluation_record = repo / run_root / "evaluator-verdict-1.md"
    evaluation_record.parent.mkdir(parents=True, exist_ok=True)
    evaluation_record.write_text(
        f"Invocation: 1\nReviewed ticket: {ticket_id}\nVerdict: pass\n",
        encoding="utf-8",
    )

    declared = set(lesson_paths)
    if archived:
        index_rel = "harness/lessons/archive/README.md"
        index = repo / index_rel
        index.parent.mkdir(parents=True, exist_ok=True)
        rows = ["# Synthetic lesson archive index"]
        for lesson_path, number in associations:
            rows.append(
                f"| {lesson_path} Proposal {number} | tracked, not applied |"
            )
        if unrelated:
            rows.append("| unrelated similar lesson | preserved text |")
        index.write_text("\n".join(rows) + "\n", encoding="utf-8")
        declared.add(index_rel)

    ticket.write_text("\n".join(ticket_lines) + "\n", encoding="utf-8")
    return repo, ticket_rel, associations, declared


def ticket_rel_link(lesson: Path, ticket: Path) -> str:
    return os.path.relpath(ticket, lesson.parent)


def assert_case(name: str, expected: bool, result: tuple[bool, list[str], list[str]]) -> None:
    actual, blockers, changes = result
    if actual != expected:
        raise FixtureError(f"{name}: expected applied={expected}; blockers={blockers}")
    print(f"PASS: synthetic {name}" + (f" ({', '.join(changes)})" if changes else ""))


def run_synthetic_scenarios() -> None:
    with tempfile.TemporaryDirectory(prefix="lesson-closeout-fixtures-") as temp:
        root = Path(temp)

        # A sourced proposal closes with exact owning evidence and linked ticket.
        repo, ticket, associations, declared = make_repo(root / "sourced")
        assert_case(
            "sourced proposal",
            True,
            closeout(repo, ticket, associations, declared),
        )

        # Optimization ticket provenance retains its exact identity through closeout.
        optimization_id = "Optimization-T900"
        optimization_lesson = (
            "harness/lessons/lesson-Optimization-T900-20261110-0700.md"
        )
        repo, ticket, associations, declared = make_repo(
            root / "optimization",
            ticket_id=optimization_id,
            associations=[(optimization_lesson, 7)],
        )
        optimization_result = closeout(repo, ticket, associations, declared)
        assert_case("Optimization ticket association", True, optimization_result)
        if ticket != f"harness/tickets/{optimization_id}.md":
            raise FixtureError("Optimization ticket path lost its canonical ID")
        optimized_status = (repo / optimization_lesson).read_text(encoding="utf-8")
        if f"- Proposal 7: applied; [{optimization_id}]" not in optimized_status:
            raise FixtureError("Optimization lesson status lost its exact ticket ID")
        ticket_text = (repo / ticket).read_text(encoding="utf-8")
        if f"Source: {optimization_lesson}, Proposal 7" not in ticket_text:
            raise FixtureError("Optimization ticket provenance was not preserved")
        evaluation = (
            repo / "harness/runs/Optimization-T900-20261110-0700"
            / "evaluator-verdict-1.md"
        )
        if not evaluation.is_file() or "Reviewed ticket: Optimization-T900" not in evaluation.read_text(
            encoding="utf-8"
        ):
            raise FixtureError("Optimization run/evaluation identity was not preserved")

        # Confirmed duplicate provenance in a second active lesson is reconciled too.
        duplicate_associations = [
            ("harness/lessons/lesson-Agent-T900-20261110-0700.md", 1),
            ("harness/lessons/lesson-Agent-T901-20261110-0701.md", 3),
        ]
        repo, ticket, associations, declared = make_repo(
            root / "duplicate", associations=duplicate_associations
        )
        result = closeout(repo, ticket, associations, declared)
        assert_case("confirmed duplicate in another lesson", True, result)

        # Multiple proposals in one ticket and unrelated similar topic untouched.
        multiple = [
            ("harness/lessons/lesson-Agent-T900-20261110-0700.md", 1),
            ("harness/lessons/lesson-Agent-T900-20261110-0700.md", 2),
        ]
        repo, ticket, associations, declared = make_repo(
            root / "multiple", associations=multiple, unrelated=True
        )
        lesson = repo / associations[0][0]
        unrelated_before = "## Proposal 3: Synthetic topic\nThe proposal text remains unrelated fixture content."
        assert unrelated_before in lesson.read_text(encoding="utf-8")
        result = closeout(repo, ticket, associations, declared)
        assert_case("multiple proposals and unrelated similar topic", True, result)
        if set(result[2]) != {associations[0][0]}:
            raise FixtureError("multiple-proposal closeout changed an unexpected path")
        after = lesson.read_text(encoding="utf-8")
        if unrelated_before not in after or "- Proposal 3: tracked, not applied;" not in after:
            raise FixtureError("unassociated similar proposal was altered")

        # Archived lesson changes are limited to exact status/index entries.
        archived_associations = [
            ("harness/lessons/archive/lesson-Agent-T900-20261110-0700.md", 1),
            ("harness/lessons/archive/lesson-Agent-T901-20261110-0701.md", 2),
        ]
        repo, ticket, associations, declared = make_repo(
            root / "archived", archived=True, associations=archived_associations,
            unrelated=True,
        )
        index = repo / "harness/lessons/archive/README.md"
        index_unrelated = "| unrelated similar lesson | preserved text |"
        before_index = index.read_text(encoding="utf-8")
        archived_result = closeout(repo, ticket, associations, declared)
        assert_case(
            "archived lesson and index",
            True,
            archived_result,
        )
        if set(archived_result[2]) != {
            associations[0][0],
            associations[1][0],
            "harness/lessons/archive/README.md",
        }:
            raise FixtureError("archived closeout changed an unexpected path")
        after_index = index.read_text(encoding="utf-8")
        if index_unrelated not in after_index:
            raise FixtureError("unrelated archive-index content changed")
        changed_rows = [
            line for line in after_index.splitlines() if "| applied;" in line
        ]
        if len(changed_rows) != len(associations):
            raise FixtureError("archived index did not update each exact association")
        if before_index == after_index:
            raise FixtureError("archived index fixture did not exercise a status update")

        # Repeated closeout leaves both status entries and index rows single.
        first = closeout(repo, ticket, associations, declared)
        second = closeout(repo, ticket, associations, declared)
        assert_case("first archived closeout", True, first)
        assert_case("repeated closeout is idempotent", True, second)
        for path, number in associations:
            text = (repo / path).read_text(encoding="utf-8")
            if sum(
                1 for match in STATUS_RE.finditer(text)
                if match.group(1) == str(number) and is_applied_status(match.group(0))
            ) != 1:
                raise FixtureError("retry duplicated an archived status entry")

        # A duplicate discovered after completion changes lesson evidence only.
        done_associations = [
            ("harness/lessons/lesson-Agent-T902-20261110-0702.md", 4)
        ]
        repo, ticket, associations, declared = make_repo(
            root / "done-ticket", done_ticket=True, associations=done_associations
        )
        ticket_file = repo / ticket
        ticket_before = ticket_file.read_bytes()
        assert_case(
            "duplicate discovered after ticket completion",
            True,
            closeout(repo, ticket, associations, declared),
        )
        if ticket_file.read_bytes() != ticket_before:
            raise FixtureError("completed ticket specification was modified")

        # No unsuccessful or insufficient case can produce an applied status.
        negative_cases = [
            ("failed ticket", {"outcome": "failed"}),
            ("stopped ticket", {"outcome": "stopped"}),
            ("awaiting-human ticket", {"outcome": "awaiting-human"}),
            ("failed independent evaluation", {"evaluation": "fail"}),
            ("partial implementation", {"verified": False}),
            ("missing owning-document evidence", {"omit_owner": True}),
        ]
        for offset, (name, options) in enumerate(negative_cases):
            repo, ticket, associations, declared = make_repo(
                root / f"negative-{offset}"
            )
            result = closeout(
                repo, ticket, associations, declared, **options
            )
            assert_case(name, False, result)
            lesson = repo / associations[0][0]
            if "tracked, not applied;" not in lesson.read_text(encoding="utf-8"):
                raise FixtureError(f"{name} incorrectly marked a proposal applied")

        repo, ticket, associations, declared = make_repo(root / "missing-evaluation")
        (
            repo
            / "harness/runs/Agent-T900-20261110-0700/evaluator-verdict-1.md"
        ).unlink()
        result = closeout(repo, ticket, associations, declared)
        assert_case("missing accepted evaluation evidence", False, result)
        if "tracked, not applied;" not in (
            repo / associations[0][0]
        ).read_text(encoding="utf-8"):
            raise FixtureError("missing evaluation evidence was marked applied")

        # Missing and ambiguous exact provenance do not authorize a status edit.
        repo, ticket, associations, declared = make_repo(
            root / "missing-association", bad_ticket_provenance=True
        )
        assert_case(
            "missing exact association",
            False,
            closeout(repo, ticket, associations, declared),
        )
        repo, ticket, associations, declared = make_repo(root / "ambiguous-association")
        ticket_file = repo / ticket
        ticket_file.write_text(
            ticket_file.read_text(encoding="utf-8")
            + f"Source: {associations[0][0]}, Proposal {associations[0][1]}\n",
            encoding="utf-8",
        )
        assert_case(
            "ambiguous exact association",
            False,
            closeout(repo, ticket, associations, declared),
        )

        # Exact lesson declaration is mandatory; no prefix implicitly authorizes it.
        repo, ticket, associations, declared = make_repo(root / "undeclared")
        declared.clear()
        result = closeout(repo, ticket, associations, declared)
        assert_case("undeclared lesson path", False, result)
        if not any("undeclared exact path" in blocker for blocker in result[1]):
            raise FixtureError("undeclared path blocker was not explicit")

        archived_path = "harness/lessons/archive/lesson-Agent-T903-20261110-0703.md"
        repo, ticket, associations, declared = make_repo(
            root / "undeclared-archive-index",
            archived=True,
            associations=[(archived_path, 5)],
        )
        declared.remove("harness/lessons/archive/README.md")
        result = closeout(repo, ticket, associations, declared)
        assert_case("undeclared archive-index path", False, result)
        if not any(
            blocker == "undeclared exact path: harness/lessons/archive/README.md"
            for blocker in result[1]
        ):
            raise FixtureError("missing exact archive-index declaration was not explicit")

        # An absent status cannot be silently replaced or overwrite other content.
        repo, ticket, associations, declared = make_repo(root / "missing-status")
        lesson = repo / associations[0][0]
        before = lesson.read_text(encoding="utf-8")
        lesson.write_text(before.replace("- Proposal 1: tracked, not applied;", "- Proposal 1: unresolved:"), encoding="utf-8")
        unchanged = lesson.read_bytes()
        result = closeout(repo, ticket, associations, declared)
        assert_case("explicit unresolved status", False, result)
        if lesson.read_bytes() != unchanged:
            raise FixtureError("unresolved status evidence was overwritten")


def reconcile_specification(
    repo: Path, ticket_id: str, operation: str
) -> tuple[bool, list[str]]:
    """Attempt a synthetic reconciliation using completion signals in the fixture."""
    plan = repo / "harness/plan.md"
    rows = re.findall(
        rf"(?m)^\| {re.escape(ticket_id)} \| ([^|]+) \|$", plan.read_text(encoding="utf-8")
    )
    if len(rows) > 1:
        raise FixtureError(f"ambiguous fixture plan row for {ticket_id}")
    row = rows[0].strip() if rows else None
    open_spec = repo / f"harness/tickets/{ticket_id}.md"
    done_spec = repo / f"harness/tickets/done/{ticket_id}.md"
    if open_spec.is_file() == done_spec.is_file():
        raise FixtureError(f"missing or ambiguous fixture specification for {ticket_id}")
    done_path = done_spec.is_file()
    spec = done_spec if done_path else open_spec
    reports = []
    if row is None:
        reports.append("missing plan row")
    elif (row == "done") != done_path:
        reports.append("conflicting completion signals")
    if row == "done" or done_path:
        return False, reports

    if operation == "edit":
        spec.write_bytes(spec.read_bytes() + b"Reconciled provenance\n")
    elif operation == "move":
        done_spec.parent.mkdir(parents=True, exist_ok=True)
        spec.rename(done_spec)
    else:
        raise FixtureError(f"unknown reconciliation operation: {operation}")
    return True, reports


def run_completion_state_scenarios() -> None:
    """Attempt edits and moves against fixture-derived completion signals."""

    cases = (
        ("done row, open path", "done", False, ["conflicting completion signals"]),
        ("non-done row, done path", "in-progress", True, ["conflicting completion signals"]),
        ("absent row, done path", None, True, ["missing plan row"]),
        ("consistent done", "done", True, []),
    )
    with tempfile.TemporaryDirectory(prefix="lesson-completion-fixtures-") as temp:
        for name, row, done_path, expected_reports in cases:
            repo, ticket, associations, declared = make_repo(
                Path(temp) / name, done_ticket=done_path
            )
            plan = repo / "harness/plan.md"
            plan.write_text(
                "# Synthetic plan\n" + (f"| Agent-T900 | {row} |\n" if row else ""),
                encoding="utf-8",
            )
            spec_before = (repo / ticket).read_bytes()
            plan_before = plan.read_bytes()
            for operation in ("edit", "move"):
                changed, reports = reconcile_specification(repo, "Agent-T900", operation)
                if changed or reports != expected_reports:
                    raise FixtureError(f"{name}: {operation} protection/report failed: {reports}")
                other = repo / (
                    "harness/tickets/Agent-T900.md" if done_path
                    else "harness/tickets/done/Agent-T900.md"
                )
                if (
                    not (repo / ticket).is_file()
                    or (repo / ticket).read_bytes() != spec_before
                    or other.exists()
                    or plan.read_bytes() != plan_before
                ):
                    raise FixtureError(f"{name}: {operation} changed a completion signal")
            # A protection signal cannot replace independently accepted evaluation
            # or current owning-document evidence in the existing closeout model.
            evaluation = repo / "harness/runs/Agent-T900-20261110-0700/evaluator-verdict-1.md"
            evaluation_bytes = evaluation.read_bytes()
            evaluation.unlink()
            for label, options in (("missing evaluation", {}), ("missing owner", {"omit_owner": True})):
                if label == "missing owner":
                    evaluation.write_bytes(evaluation_bytes)
                result = closeout(repo, ticket, associations, declared, **options)
                assert_case(f"{name} without {label}", False, result)
                expected_blocker = (
                    "accepted evaluation record is missing" if label == "missing evaluation"
                    else "owning-document evidence is missing"
                )
                if not any(expected_blocker in blocker for blocker in result[1]):
                    raise FixtureError(f"{name}: {label} blocker not reported")
                if "tracked, not applied;" not in (
                    repo / associations[0][0]
                ).read_text(encoding="utf-8"):
                    raise FixtureError(f"{name}: done signal alone marked applied")
            if (repo / ticket).read_bytes() != spec_before or plan.read_bytes() != plan_before:
                raise FixtureError(f"{name}: protected specification or plan changed")
            print(f"PASS: synthetic {name}: edit and move blocked; reports={expected_reports}")

        # The same operations really can edit or move an unprotected specification.
        for operation in ("edit", "move"):
            repo, ticket, _, _ = make_repo(Path(temp) / f"non-done-{operation}")
            plan = repo / "harness/plan.md"
            plan.write_text("# Synthetic plan\n| Agent-T900 | in-progress |\n", encoding="utf-8")
            plan_before = plan.read_bytes()
            spec_before = (repo / ticket).read_bytes()
            changed, reports = reconcile_specification(repo, "Agent-T900", operation)
            moved = repo / "harness/tickets/done/Agent-T900.md"
            if not changed or reports or plan.read_bytes() != plan_before:
                raise FixtureError(f"non-done {operation}: reconciliation failed")
            if operation == "edit":
                if (repo / ticket).read_bytes() != spec_before + b"Reconciled provenance\n" or moved.exists():
                    raise FixtureError("non-done edit did not change the open specification")
            elif (repo / ticket).exists() or not moved.is_file() or moved.read_bytes() != spec_before:
                raise FixtureError("non-done move did not move the specification intact")
            print(f"PASS: synthetic non-done {operation} allowed")


def run_guidance_checks() -> None:
    contents = read_guidance()
    failures = check_guidance(contents)
    if failures:
        raise FixtureError("\n".join(failures))
    print("PASS: role/template guidance covers exact provenance, duplicate distinctions, statuses, evaluation, owning evidence, exact scope, and retries")

    run_current_archive_guidance_controls(contents)

    # Negative controls ensure a missing contract statement fails the static check.
    for path, phrase in (
        ("harness/roles/ticket-author.md", "multiple proposals"),
        ("harness/roles/orchestrator.md", "idempotent"),
        ("harness/roles/learner.md", "archive-index disposition"),
    ):
        reduced = dict(contents)
        reduced[path] = reduced[path].replace(phrase, "removed requirement", 1)
        if not check_guidance(reduced):
            raise FixtureError(f"negative control did not detect missing guidance: {path}")
    print("PASS: negative controls reject missing guidance")

    # Reversing the prohibition must not be mistaken for preserving it.
    path = "harness/roles/learner.md"
    prohibition = "do not treat a missing response as acceptance"
    reversed_guidance = dict(contents)
    if prohibition not in contents[path]:
        raise FixtureError("missing acceptance prohibition in negative-control fixture")
    reversed_guidance[path] = contents[path].replace(
        prohibition, "treat a missing response as acceptance", 1
    )
    if not any(prohibition in failure for failure in check_guidance(reversed_guidance)):
        raise FixtureError("negative control did not detect reversed acceptance prohibition")
    print("PASS: negative control rejects reversed missing-acceptance prohibition")

    # Each new Learner requirement must independently fail if removed.
    path = "harness/roles/learner.md"
    text = contents[path]
    for phrase in REQUIRED_GUIDANCE[path][8:]:
        reduced = dict(contents)
        reduced[path] = re.sub(re.escape(phrase), "removed requirement", text, flags=re.IGNORECASE)
        if not any(path in failure and phrase.lower() in failure.lower()
                   for failure in check_guidance(reduced)):
            raise FixtureError(f"negative control did not detect missing guidance: {phrase}")
    print("PASS: negative controls reject each history, audit, template, completion and response requirement")


def run_current_archive_guidance_controls(contents: dict[str, str]) -> None:
    learner = "harness/roles/learner.md"
    requirements = (
        CURRENT_ARCHIVE_RUN_REQUIREMENT,
        CURRENT_ARCHIVE_AUDIT_REQUIREMENT,
    )
    for requirement in requirements:
        if REQUIRED_GUIDANCE[learner].count(requirement) != 1:
            raise FixtureError(
                f"current archive path requirement is missing or duplicated: {requirement}"
            )
    if check_guidance(contents):
        raise FixtureError("current archive guidance does not pass")
    print("PASS: Learner archive-run and audit paths use the current harness/archive roots")

    for requirement in requirements:
        reduced = dict(contents)
        reduced[learner] = re.sub(
            re.escape(requirement), "removed archive path requirement",
            contents[learner], count=1, flags=re.IGNORECASE,
        )
        if not any(
            learner in failure and requirement.lower() in failure.lower()
            for failure in check_guidance(reduced)
        ):
            raise FixtureError(
                f"negative control did not detect removed current path requirement: {requirement}"
            )

        if requirement == CURRENT_ARCHIVE_RUN_REQUIREMENT:
            obsolete = requirement.replace(
                "harness/archive/runs/", "harness/runs/archive/runs/"
            )
        else:
            obsolete = requirement.replace(
                "harness/archive/audits/", "harness/runs/archive/audits/"
            )
        substituted = dict(contents)
        substituted[learner] = contents[learner].replace(requirement, obsolete, 1)
        if not any(
            learner in failure and requirement.lower() in failure.lower()
            for failure in check_guidance(substituted)
        ):
            raise FixtureError(
                f"negative control did not detect obsolete path substitution: {obsolete}"
            )
    print("PASS: controls reject each removed current archive path and each obsolete-root substitution")


def main() -> None:
    run_guidance_checks()
    run_synthetic_scenarios()
    run_completion_state_scenarios()
    print(
        "LIMITATION: these static role-contract checks and synthetic fixtures do not prove that agents follow instructions at runtime."
    )
    print("OK: lesson application regression")


if __name__ == "__main__":
    main()
