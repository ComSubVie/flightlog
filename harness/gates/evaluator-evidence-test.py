#!/usr/bin/env python3
"""Static contract checks; these assertions do not prove live agent compliance."""

from __future__ import annotations

import hashlib
import re
import tempfile
import unittest
from collections import Counter
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
RUNS = ROOT / "harness" / "runs"
ARCHIVE_INDEX = ROOT / "harness" / "archive" / "runs" / "README.md"
ARCHIVE_EXCEPTION = RUNS / "archive" / "exception-20261109-1626.md"
ARCHIVED_RUN_EXPECTATIONS = {
    "Agent-T8-20261109-1440": {
        "ticket": "Agent-T8",
        "date": "2026-11-09 14:40",
        "outcome": "done",
    },
    "Agent-T15-20261109-1535": {
        "ticket": "Agent-T15",
        "date": "2026-11-09 15:35",
        "outcome": "awaiting-human",
    },
}
ACCEPTED_TICKET_LINK_CLAUSES = (
    "Before moving the ticket, inspect the active one-off run log's ticket-specification links.",
    "Update only links in that active run log for the ticket being closed that need to point to the completed canonical specification, and retain every other run-log link, evidence item, and historical statement unchanged.",
    "Include the corrected run log in the existing separate closeout commit.",
    "Verify from the committed state that each active run-log ticket link resolves to the completed canonical specification.",
    "Do not repair historical run records, Evaluator responses, completed ticket specifications, or unrelated links.",
)
FAILED_TICKET_LINK_CLAUSES = (
    "For failed outcomes, preserve active run-log links to the still-open canonical specification and do not move the ticket.",
)
STOPPED_TICKET_LINK_CLAUSES = (
    "For stopped outcomes, preserve active run-log links to the still-open canonical specification and do not move the ticket.",
)
AWAITING_HUMAN_TICKET_LINK_CLAUSES = (
    "For awaiting-human outcomes, preserve active run-log links to the still-open canonical specification and do not move the ticket.",
)
TICKET_LINK_CORRECTION_FAILURE_CLAUSES = (
    "If a required run-log ticket link cannot be corrected, record the failure and follow the existing failed and corrective-closeout rules; do not claim successful closeout.",
)
TICKET_LINK_VERIFICATION_FAILURE_CLAUSES = (
    "If committed-state verification of a required run-log ticket link fails, record the failure and follow the existing failed and corrective-closeout rules; do not claim successful closeout.",
)
TICKET_LINK_SCENARIOS = {
    "accepted closeout": ACCEPTED_TICKET_LINK_CLAUSES,
    "failed closeout": FAILED_TICKET_LINK_CLAUSES,
    "stopped closeout": STOPPED_TICKET_LINK_CLAUSES,
    "awaiting-human closeout": AWAITING_HUMAN_TICKET_LINK_CLAUSES,
    "ticket-link correction failure": TICKET_LINK_CORRECTION_FAILURE_CLAUSES,
    "ticket-link verification failure": TICKET_LINK_VERIFICATION_FAILURE_CLAUSES,
}


def markdown_table_cells(line: str) -> list[str]:
    if not line.startswith("|"):
        return []
    return [cell.strip() for cell in line.strip().strip("|").split("|")]


def current_archive_index_issues(index_text: str, index_path: Path) -> list[str]:
    failures: list[str] = []
    rows = [markdown_table_cells(line) for line in index_text.splitlines()]
    for basename, expected in ARCHIVED_RUN_EXPECTATIONS.items():
        original_location = f"`harness/runs/{basename}/`"
        matching = [row for row in rows if len(row) >= 7 and row[2] == original_location]
        if len(matching) != 1:
            failures.append(f"{basename}: expected exactly one original-location index row")
            continue
        row = matching[0]
        expected_link = f"[run log]({basename}/run.log)"
        if row[0] != expected["ticket"] or row[1] != expected["date"]:
            failures.append(f"{basename}: ticket ID or original timestamp is incorrect")
        if row[3] != expected_link:
            failures.append(f"{basename}: archived run-log evidence link is incorrect")
        else:
            target = index_path.parent / f"{basename}/run.log"
            if not target.is_file():
                failures.append(f"{basename}: archived run-log evidence link does not resolve")
        if row[4] != expected["outcome"]:
            failures.append(f"{basename}: indexed outcome is incorrect")
        if row[5] != "not recorded":
            failures.append(f"{basename}: missing lesson disposition is not truthful")
    return failures


def archived_incomplete_evidence_issues(
    run_logs: dict[str, str], verdict_files: dict[str, set[str]]
) -> list[str]:
    failures: list[str] = []
    t15 = "Agent-T15-20261109-1535"
    t8 = "Agent-T8-20261109-1440"
    if run_logs.get(t15, "").count("Evaluator dispatched") < 2:
        failures.append("Agent-T15: multiple Evaluator dispatches are not recorded")
    if verdict_files.get(t15, set()):
        failures.append("Agent-T15: a full Evaluator verdict was fabricated")
    if "Evaluator verdict for pass 1" not in run_logs.get(t8, ""):
        failures.append("Agent-T8: the first-verdict summary is missing")
    t8_verdicts = verdict_files.get(t8, set())
    if not {"evaluator-verdict-2.md", "evaluator-verdict-3.md"}.issubset(t8_verdicts):
        failures.append("Agent-T8: later full Evaluator verdicts are missing")
    if "evaluator-verdict-1.md" in t8_verdicts:
        failures.append("Agent-T8: the missing first Evaluator verdict was fabricated")
    return failures


def archive_exception_issues(report: str) -> list[str]:
    required = (
        "The owner requested:",
        "even if there are any blockers",
        "no lesson or verdict is fabricated",
        "outcome `awaiting-human`",
        "its continuation depends on the earlier runs and their incomplete evidence",
        "no lesson or proposal disposition is recorded",
    )
    return [
        f"exception report is missing required statement: {phrase}"
        for phrase in required
        if phrase.lower() not in report.lower()
    ]
REVIEW_CONTRACT_CASES = {
    "plan status-only boundary": (
        "Inspect `harness/plan.md` only for ticket status and indexing, except for the narrow existing-row authorization procedure in this paragraph.",
        "The Evaluator never edits the ledger.",
        "Missing or inconsistent authorization or evidence is a boundary conflict to report for coordinator disposition, not permission to infer or repair.",
    ),
    "plan row authorization exception": (
        "Inspect an existing plan row only when the authoritative ticket explicitly names its table or group and row by ticket ID, every exact editable non-`Status` cell, and the intended change.",
        "Require the supplied committed baseline and implementation-entry bytes; verify the row existed at entry, only those authorized cells changed, the status remains valid, and any Orchestrator-owned lifecycle edit is separately attributed and unstaged.",
    ),
    "protected-file boundary": (
        "Apply the repository's protected-file rule to `bugs-and-ideas.md`; do not inspect it absent explicit owner authorization naming it.",
    ),
    "module-directory invocation": (
        "Run every ticket-designated check from its specified module directory and with its prescribed configuration.",
        "A wrong-directory invocation is not evidence; rerun it correctly and report the correct invocation's result.",
    ),
    "criterion-to-test evidence": (
        "For every mechanical acceptance criterion, inspect the specific test setup and assertions, map the criterion to the evidence that supports it, and identify missing or false-positive coverage.",
        "Test names, green summaries, generated output, and handoff claims alone do not prove a criterion.",
    ),
    "API contract fields": (
        "For API-contract documentation, inventory constrained fields and verify each description against its DTO or schema and validation annotations, plus applicable conditional controller, service, and domain validation.",
    ),
    "response matrices": (
        "For response matrices, independently source route and status expectations and check every required entry.",
    ),
    "API representation preservation": (
        "For API-preservation claims, use the ticket's verified baseline and distinguish submitted, normalized, persisted, and returned representations.",
    ),
    "UI scenario evidence": (
        "For UI behavior, inspect the scenario's setup, requests, persisted and returned records, and observable assertions.",
    ),
    "asynchronous controls": (
        "For asynchronous controls, verify readiness and missing-option handling.",
    ),
    "collection search and pagination": (
        "For collection search and pagination, verify ordering, multiplicity, any-member matches where required, query and filter continuity, and later pages when relevant.",
    ),
    "edit and cancel": (
        "For edit/cancel behavior, establish original state, a real draft edit, cancellation, request behavior, and focus restoration when required.",
    ),
    "browser input and failure traces": (
        "Distinguish actual browser input from component events; before treating a browser or CDP failure as benign, require and inspect retained trace details.",
        "Keep explicitly human-only checks pending for a human; missing evidence is never a pass.",
    ),
    "fixture and producer provenance": (
        "For fixture-backed and producer-derived claims, trace setup through the records and relationships used by the criterion.",
    ),
    "mapped producer surfaces": (
        "For complete mapped surfaces, reconcile actual producers and emitted variants or resources with consumers and tests.",
    ),
    "generated artifact provenance": (
        "Verify generated artifacts from their authoritative sources; generated output and consumer-side lists alone are not source evidence.",
    ),
    "JSON assertions": (
        "For JSON assertions, verify field presence and JSON type where required, inspect the intended node, and check exact property names or array members; require complete-set equality only when specified.",
    ),
    "preservation behavior": (
        "For preservation claims, require direct evidence exercising the named existing behavior.",
    ),
    "layered untrusted formats": (
        "For layered untrusted formats and source-inspection or policy checkers, review changed invariants and relevant valid controls, prior bypasses, and context transitions at the ticket's stated boundaries using isolated inputs.",
    ),
    "relevant SPEC scope": (
        "Inspect the whole relevant SPEC document when lifecycle, authorization, or API behavior changes; record the inspected scope and retain any unresolved contradiction.",
    ),
    "handoff-only rerun exception": (
        "The handoff-only correction exception applies only when an independent prior evaluation established every technical criterion and metadata is the sole gap.",
        "Before reusing evidence, establish equivalence of implementation, inputs, generated artifacts, configuration, and toolchain.",
        "Rerun handoff and scope gates against the supplied artifacts, including an intentional empty changed-path list for a no-op, and attribute reused evidence as reused rather than fresh.",
    ),
    "missing evidence reruns": (
        "Missing ticket-required manual evidence or generated reports cannot use the handoff-only exception: rerun all ticket-designated mechanical checks and independently verify the missing evidence.",
    ),
    "shared dependency serialization": (
        "Serialize startup steps that mutate shared dependencies with checks and probes; never overlap dependency installation or removal with consumers.",
    ),
    "probe side effects": (
        "Before using an additional formatter, generator, or probe on tracked inputs, establish its write behavior and prefer safe in-memory or disposable inputs.",
        "Preserve exact probe evidence and report unexpected side effects for coordinator-directed cleanup.",
    ),
    "human decision versus actionable defect": (
        "Use `revise` for actionable implementation or test defects.",
        "Use `awaiting-human` only for an exact human-exercisable acceptance gap or unresolved policy choice, and state the observation or decision needed.",
        "Keep authorized human acceptance distinct from an Evaluator pass; do not infer acceptance or claim a pass while it is missing.",
    ),
    "verification-only continuation": (
        "For verification-only continuations, inspect the authoritative ticket, cumulative diff, prior evidence, and completed human-acceptance record, rerun applicable checks, and require the ticket's full standard suites to be actually re-executed before passing.",
    ),
    "revise cycle and cumulative review": (
        "After three revise cycles, use `awaiting-human` only for a remaining human-exercisable gap; actionable defects remain `revise`.",
        "Reassess every criterion on the cumulative diff before each revision, reconcile contradictory handoff evidence, and report all independently established findings plus any review blocked by another finding.",
    ),
    "complete artifact fallback": (
        "Return the complete verdict at the exact Orchestrator-supplied artifact path.",
        "If writing is unavailable, return the full response body; never claim an artifact was saved when it was not.",
    ),
    "static check limitation": (
        "Static contract tests and source review do not prove runtime Evaluator compliance.",
    ),
}
DISPATCH = re.compile(
    r"^Evaluator dispatch #(\d+): reviewed change (.+?); record "
    r"\[evaluator-verdict-(\d+)\.md\]\(([^)]+)\)$",
    re.M,
)
OUTCOME = re.compile(
    r"^Evaluator outcome #(\d+): "
    r"(pass|revise|failed|unusable|stopped|awaiting-human)(?: \(([^)]*)\))?; "
    r"record \[evaluator-verdict-(\d+)\.md\]\(evaluator-verdict-(\d+)\.md\)$",
    re.M,
)
SUCCESSFUL_CLOSEOUT = re.compile(
    r"^(?:Run|Ticket) closeout: (?:done|passed|successful)\b", re.M | re.I
)
ORCHESTRATOR_ARTIFACT_CASES = {
    "evaluator dispatch precedes verdict": (
        "Before each role invocation, write the timestamped dispatch entry and update the heartbeat.",
        "Do not record an Evaluator outcome before its dispatch.",
    ),
    "requested artifact identity": (
        "Give each role the exact requested run-local artifact path and confirm it is the artifact produced by that role's execution.",
    ),
    "truthful full-text fallback": (
        "Use a coordinator-preserved fallback only after the Evaluator reports that it cannot write; preserve the complete returned response verbatim at the requested path.",
        "A missing, incomplete, or coordinator-invented verdict is not a successful evaluation.",
    ),
    "run-folder artifact accounting": (
        "Reconcile logged metrics and every artifact count with the actual run-folder contents before closeout.",
    ),
}


def record(
    number: int,
    reviewed: str,
    verdict: str,
    *,
    complete: bool = True,
    partial_response: bool = True,
) -> str:
    if complete:
        return (
            f"# Evaluator invocation {number}\n"
            "Evidence status: complete\n"
            f"Reviewed change: {reviewed}\n"
            f"Verdict: {verdict}\n"
            "Check results: fixture check passed\n"
            "Actionable reasons or unresolved acceptance items: none\n"
            "## Full response (verbatim)\n"
            f"Reviewed {reviewed}; verdict {verdict}; fixture check passed.\n"
        )
    partial = (
        "## Available partial response (verbatim)\n"
        "Review began; response ended before a verdict.\n"
        if partial_response
        else "No Evaluator response was returned.\n"
    )
    return (
        f"# Evaluator invocation {number}\n"
        "Evidence status: incomplete\n"
        f"Reviewed change: {reviewed}\n"
        "Verdict: unavailable\n"
        "Failure: No usable verdict was returned or retained.\n"
        f"{partial}"
    )


def validate_run(log: str, records: dict[str, str]) -> list[str]:
    """Return all evidence-integrity issues for the documented run-log grammar."""
    issues: list[str] = []
    dispatch_matches = list(DISPATCH.finditer(log))
    outcome_matches = list(OUTCOME.finditer(log))
    dispatch_numbers = [int(match.group(1)) for match in dispatch_matches]
    outcome_numbers = [int(match.group(1)) for match in outcome_matches]
    if dispatch_numbers != list(range(1, len(dispatch_numbers) + 1)):
        issues.append("dispatch sequence is not unique and contiguous")
    if len(set(outcome_numbers)) != len(outcome_numbers):
        issues.append("duplicate outcomes")
    if outcome_numbers != dispatch_numbers:
        issues.append("each dispatch does not have exactly one ordered outcome")
    outcome_by_number = {
        int(match.group(1)): match for match in outcome_matches
    }
    for dispatch in dispatch_matches:
        number = int(dispatch.group(1))
        outcome = outcome_by_number.get(number)
        if outcome is not None and dispatch.start() > outcome.start():
            issues.append(f"invocation {number} outcome precedes its dispatch")

    dispatch_by_number = {
        int(match.group(1)): match.group(2) for match in dispatch_matches
    }
    for match in dispatch_matches:
        number = int(match.group(1))
        linked_number = int(match.group(3))
        target = match.group(4)
        filename = f"evaluator-verdict-{number}.md"
        if linked_number != number or target != filename:
            issues.append(f"invocation {number} dispatch links to a mismatched record")
            continue
        text = records.get(filename)
        if text is None:
            issues.append(f"invocation {number} dispatch has no retained record")
            continue
        if f"# Evaluator invocation {number}\n" not in text:
            issues.append(f"invocation {number} dispatch record identity does not match")
        if f"Reviewed change: {dispatch_by_number[number]}\n" not in text:
            issues.append(f"invocation {number} dispatch reviewed change does not match")

    for match in outcome_matches:
        number = int(match.group(1))
        outcome, detail = match.group(2), match.group(3) or ""
        linked_number, target_number = int(match.group(4)), int(match.group(5))
        filename = f"evaluator-verdict-{linked_number}.md"
        if linked_number != number or target_number != number:
            issues.append(f"invocation {number} links to a mismatched record")
            continue
        text = records.get(filename)
        if text is None:
            issues.append(f"invocation {number} has no retained record")
            continue
        expected_review = dispatch_by_number.get(number)
        if f"Reviewed change: {expected_review}\n" not in text:
            issues.append(f"invocation {number} reviewed change does not match")
        if f"# Evaluator invocation {number}\n" not in text:
            issues.append(f"invocation {number} record identity does not match")

        status_complete = "Evidence status: complete\n" in text
        if outcome in ("pass", "revise"):
            required = (
                "Check results:",
                "Actionable reasons or unresolved acceptance items:",
                "## Full response (verbatim)",
            )
            if not status_complete or any(item not in text for item in required):
                issues.append(f"invocation {number} is not a complete usable verdict")
            if f"Verdict: {outcome}\n" not in text:
                issues.append(f"invocation {number} verdict does not match its outcome")
        else:
            if status_complete or "Evidence status: incomplete\n" not in text:
                issues.append(f"invocation {number} failure is represented as complete")
            if "Verdict: unavailable\n" not in text or "Failure:" not in text:
                issues.append(f"invocation {number} failure evidence is not explicit")
            if not detail:
                issues.append(f"invocation {number} failure outcome has no explanation")
    if SUCCESSFUL_CLOSEOUT.search(log) and any(
        match.group(2) in ("failed", "unusable", "stopped", "awaiting-human")
        for match in outcome_matches
    ):
        issues.append("failure or paused evidence is paired with a successful closeout")
    return issues


def requested_artifact_matches(requested_path: str, actual_path: str) -> bool:
    return requested_path == actual_path


def coordinator_fallback_is_truthful(
    *, evaluator_reported_failure: bool, returned_response: bytes, retained_response: bytes
) -> bool:
    return (
        evaluator_reported_failure
        and bool(returned_response)
        and returned_response == retained_response
    )


def artifact_count_matches(logged_paths: list[str], run_folder: Path) -> bool:
    actual_paths = [
        path.relative_to(run_folder).as_posix()
        for path in run_folder.rglob("*")
        if path.is_file()
    ]
    return Counter(logged_paths) == Counter(actual_paths)


def log_for(*invocations: tuple[str, str]) -> str:
    lines: list[str] = []
    for number, (reviewed, verdict) in enumerate(invocations, 1):
        lines.append(
            f"Evaluator dispatch #{number}: reviewed change {reviewed}; record "
            f"[evaluator-verdict-{number}.md](evaluator-verdict-{number}.md)"
        )
        lines.append(
            f"Evaluator outcome #{number}: {verdict}; record "
            f"[evaluator-verdict-{number}.md](evaluator-verdict-{number}.md)"
        )
    return "\n".join(lines) + "\n"


class EvaluatorEvidenceTest(unittest.TestCase):
    def assert_review_contract_case(self, evaluator: str, clauses: tuple[str, ...]) -> None:
        for clause in clauses:
            self.assertEqual(evaluator.count(clause), 1, clause)

    def test_named_review_contract_cases_are_present(self) -> None:
        evaluator = (ROOT / "harness/roles/evaluator.md").read_text()
        for case, clauses in REVIEW_CONTRACT_CASES.items():
            with self.subTest(case=case):
                self.assert_review_contract_case(evaluator, clauses)

    def test_named_review_contract_negative_controls_detect_removed_requirements(self) -> None:
        evaluator = (ROOT / "harness/roles/evaluator.md").read_text()
        for case, clauses in REVIEW_CONTRACT_CASES.items():
            for clause in clauses:
                with self.subTest(case=case, removed_clause=clause):
                    self.assertEqual(evaluator.count(clause), 1)
                    weakened_contract = evaluator.replace(clause, "", 1)
                    with self.assertRaises(AssertionError):
                        self.assert_review_contract_case(weakened_contract, clauses)

    def test_orchestrator_dispatch_artifact_and_fallback_contract_cases(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        for case, clauses in ORCHESTRATOR_ARTIFACT_CASES.items():
            with self.subTest(case=case):
                for clause in clauses:
                    self.assertEqual(orchestrator.count(clause), 1, clause)
        for case, clauses in ORCHESTRATOR_ARTIFACT_CASES.items():
            for clause in clauses:
                with self.subTest(case=case, removed_clause=clause):
                    weakened = orchestrator.replace(clause, "", 1)
                    self.assertNotIn(clause, weakened)

    def test_dispatch_must_precede_verdict_and_match_requested_artifact(self) -> None:
        correct = log_for(("commit-a", "pass"))
        self.assertEqual(validate_run(correct, {
            "evaluator-verdict-1.md": record(1, "commit-a", "pass")
        }), [])
        reversed_order = (
            "Evaluator outcome #1: pass; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator dispatch #1: reviewed change commit-a; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
        )
        self.assertTrue(
            any("outcome precedes its dispatch" in issue
                for issue in validate_run(
                    reversed_order,
                    {"evaluator-verdict-1.md": record(1, "commit-a", "pass")},
                ))
        )
        self.assertTrue(
            requested_artifact_matches(
                "harness/runs/current/evaluator-verdict-1.md",
                "harness/runs/current/evaluator-verdict-1.md",
            )
        )
        self.assertFalse(
            requested_artifact_matches(
                "harness/runs/current/evaluator-verdict-1.md",
                "harness/runs/other/evaluator-verdict-1.md",
            )
        )

    def test_coordinator_fallback_requires_report_and_exact_full_response(self) -> None:
        full_response = b"Complete independent verdict, checks, and reasons.\n"
        self.assertTrue(
            coordinator_fallback_is_truthful(
                evaluator_reported_failure=True,
                returned_response=full_response,
                retained_response=full_response,
            )
        )
        self.assertFalse(
            coordinator_fallback_is_truthful(
                evaluator_reported_failure=False,
                returned_response=full_response,
                retained_response=full_response,
            )
        )
        self.assertFalse(
            coordinator_fallback_is_truthful(
                evaluator_reported_failure=True,
                returned_response=full_response,
                retained_response=b"Summarized verdict.\n",
            )
        )
        self.assertFalse(
            coordinator_fallback_is_truthful(
                evaluator_reported_failure=True,
                returned_response=b"",
                retained_response=b"",
            )
        )

    def test_actual_run_folder_artifact_counts_must_match_log(self) -> None:
        with tempfile.TemporaryDirectory(prefix="run-artifact-count-") as temp:
            run_folder = Path(temp)
            for name in ("run.log", "heartbeat", "evaluator-verdict-1.md"):
                (run_folder / name).write_text("fixture", encoding="utf-8")
            expected = ["run.log", "heartbeat", "evaluator-verdict-1.md"]
            self.assertTrue(artifact_count_matches(expected, run_folder))
            self.assertFalse(
                artifact_count_matches(expected[:-1], run_folder)
            )
            (run_folder / "unlogged-extra.md").write_text("fixture", encoding="utf-8")
            self.assertFalse(artifact_count_matches(expected, run_folder))

    def test_absent_or_incomplete_verdict_never_satisfies_successful_closeout(self) -> None:
        success_log = log_for(("commit-a", "pass"))
        complete = {"evaluator-verdict-1.md": record(1, "commit-a", "pass")}
        self.assertEqual(validate_run(success_log, complete), [])
        self.assertTrue(
            any("no retained record" in issue
                for issue in validate_run(success_log, {}))
        )
        incomplete = {
            "evaluator-verdict-1.md": record(1, "commit-a", "unavailable", complete=False)
        }
        issues = validate_run(success_log, incomplete)
        self.assertTrue(any("not a complete usable verdict" in issue for issue in issues))
        self.assertIn(
            "A missing, incomplete, or coordinator-invented verdict is not a successful evaluation.",
            ORCHESTRATOR_ARTIFACT_CASES["truthful full-text fallback"],
        )

    def assert_ticket_link_scenario(self, contract: str, clauses: tuple[str, ...]) -> None:
        for clause in clauses:
            self.assertIn(clause, contract)

    def test_accepted_closeout_updates_commits_and_verifies_active_run_log_links(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        self.assert_ticket_link_scenario(
            orchestrator, ACCEPTED_TICKET_LINK_CLAUSES
        )

    def test_failed_closeout_keeps_links_to_open_specification(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        self.assert_ticket_link_scenario(
            orchestrator, FAILED_TICKET_LINK_CLAUSES
        )

    def test_stopped_closeout_keeps_links_to_open_specification(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        self.assert_ticket_link_scenario(
            orchestrator, STOPPED_TICKET_LINK_CLAUSES
        )

    def test_awaiting_human_closeout_keeps_links_to_open_specification(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        self.assert_ticket_link_scenario(
            orchestrator, AWAITING_HUMAN_TICKET_LINK_CLAUSES
        )

    def test_ticket_link_correction_failure_cannot_claim_success(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        self.assert_ticket_link_scenario(
            orchestrator, TICKET_LINK_CORRECTION_FAILURE_CLAUSES
        )

    def test_ticket_link_verification_failure_cannot_claim_success(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        self.assert_ticket_link_scenario(
            orchestrator, TICKET_LINK_VERIFICATION_FAILURE_CLAUSES
        )

    def test_named_negative_controls_fail_when_each_ticket_link_requirement_is_removed(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        for scenario, clauses in TICKET_LINK_SCENARIOS.items():
            for clause in clauses:
                with self.subTest(scenario=scenario, removed_clause=clause):
                    self.assertEqual(orchestrator.count(clause), 1)
                    weakened_contract = orchestrator.replace(clause, "", 1)
                    with self.assertRaises(AssertionError):
                        self.assert_ticket_link_scenario(weakened_contract, clauses)

    def test_role_contracts_define_consistent_retention_and_failure_rules(self) -> None:
        orchestrator = (ROOT / "harness/roles/orchestrator.md").read_text()
        evaluator = (ROOT / "harness/roles/evaluator.md").read_text()
        learner = (ROOT / "harness/roles/learner.md").read_text()
        archiver = (ROOT / "harness/roles/archiver.md").read_text()

        for phrase in (
            "evaluator-verdict-<n>.md",
            "dispatch order",
            "post-pass re-evaluation",
            "continuation",
            "no usable verdict",
            "Do not claim successful evaluation",
            "both the invocation's dispatch and outcome",
        ):
            self.assertIn(phrase.lower(), orchestrator.lower())
        self.assertIn("complete, self-contained evaluation response", evaluator)
        self.assertIn("reviewed commit or exact diff", evaluator)
        self.assertIn("available partial response", evaluator.lower())
        self.assertIn("missing, duplicate, mismatched, overwritten", learner)
        self.assertIn("incomplete evaluation/closeout evidence", archiver)
        self.assertIn("Owner-requested eligibility exceptions", archiver)
        self.assertIn("entire run folder", archiver)

    def test_revise_pass_post_pass_and_continuation_keep_distinct_records(self) -> None:
        log = log_for(
            ("commit-a", "revise"),
            ("commit-b", "pass"),
            ("commit-b", "revise"),
            ("commit-c", "pass"),
        )
        files = {
            f"evaluator-verdict-{number}.md": record(number, reviewed, verdict)
            for number, (reviewed, verdict) in enumerate(
                (("commit-a", "revise"), ("commit-b", "pass"),
                 ("commit-b", "revise"), ("commit-c", "pass")), 1
            )
        }
        self.assertEqual(validate_run(log, files), [])

        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            earlier_dir = root / "Agent-T18-20261109-1631"
            continuation_dir = root / "Agent-T18-20261109-1640"
            earlier_dir.mkdir()
            continuation_dir.mkdir()
            earlier_record = record(1, "commit-a", "revise")
            earlier_path = earlier_dir / "evaluator-verdict-1.md"
            earlier_path.write_text(earlier_record)
            earlier_hash = hashlib.sha256(earlier_path.read_bytes()).hexdigest()

            continuation_record = record(1, "commit-d", "pass")
            (continuation_dir / "evaluator-verdict-1.md").write_text(
                continuation_record
            )
            earlier_link = "../Agent-T18-20261109-1631/evaluator-verdict-1.md"
            continuation_log = (
                f"Earlier run: [Agent-T18-20261109-1631]({earlier_link})\n"
                "Post-pass re-evaluation follows invocation 2.\n"
                + log_for(("commit-d", "pass"))
            )
            resolved_earlier = continuation_dir / earlier_link
            self.assertTrue(resolved_earlier.is_file())
            self.assertEqual(resolved_earlier.read_text(), earlier_record)
            self.assertEqual(
                hashlib.sha256(resolved_earlier.read_bytes()).hexdigest(),
                earlier_hash,
            )
            self.assertIn("Post-pass re-evaluation", continuation_log)
            self.assertEqual(
                validate_run(
                    continuation_log,
                    {"evaluator-verdict-1.md": continuation_record},
                ),
                [],
            )
            self.assertIn("Evaluator invocation 1", continuation_record)
            self.assertIn("Reviewed change: commit-d", continuation_record)

    def test_missing_duplicate_mismatched_and_overwritten_evidence_fails_closed(self) -> None:
        two_dispatches = log_for(("commit-a", "revise"), ("commit-b", "pass"))
        missing = {"evaluator-verdict-1.md": record(1, "commit-a", "revise")}
        self.assertTrue(any("no retained record" in issue
                            for issue in validate_run(two_dispatches, missing)))

        duplicate = (
            "Evaluator dispatch #1: reviewed change commit-a; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator outcome #1: revise; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator dispatch #2: reviewed change commit-b; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator outcome #2: pass; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
        )
        self.assertTrue(any("mismatched record" in issue
                            for issue in validate_run(duplicate, missing)))

        bad_dispatch_link = log_for(("commit-a", "revise")).replace(
            "Evaluator dispatch #1: reviewed change commit-a; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)",
            "Evaluator dispatch #1: reviewed change commit-a; record "
            "[evaluator-verdict-2.md](evaluator-verdict-2.md)",
        )
        self.assertTrue(any("dispatch links to a mismatched record" in issue
                            for issue in validate_run(bad_dispatch_link, missing)))

        mismatched = {"evaluator-verdict-1.md": record(1, "different-commit", "revise")}
        self.assertTrue(any("does not match" in issue
                            for issue in validate_run(log_for(("commit-a", "revise")), mismatched)))

        overwritten = {
            "evaluator-verdict-1.md": record(1, "commit-b", "pass")
        }
        self.assertTrue(any("does not match" in issue or "not complete" in issue
                            for issue in validate_run(
                                log_for(("commit-a", "revise")), overwritten
                            )))

        duplicate_outcome = (
            "Evaluator dispatch #1: reviewed change commit-a; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator outcome #1: revise; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator outcome #1: pass; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
        )
        self.assertTrue(any("duplicate outcomes" in issue
                            for issue in validate_run(duplicate_outcome, missing)))

    def test_unavailable_or_partial_response_is_not_a_successful_verdict(self) -> None:
        failure_log = (
            "Evaluator dispatch #1: reviewed change commit-a; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator outcome #1: failed (no usable verdict); record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
        )
        partial = {"evaluator-verdict-1.md": record(1, "commit-a", "unavailable",
                                                    complete=False)}
        self.assertEqual(validate_run(failure_log, partial), [])
        self.assertTrue(any("not a complete usable verdict" in issue
                            for issue in validate_run(
                                log_for(("commit-a", "pass")), partial
                            )))
        self.assertTrue(any("failure outcome has no explanation" in issue
                            for issue in validate_run(
                                failure_log.replace(
                                    "failed (no usable verdict);", "failed;"
                                ),
                                partial,
                            )))
        unavailable_log = (
            "Evaluator dispatch #1: reviewed change commit-a; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator outcome #1: unusable (response unavailable); record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
        )
        unavailable = {
            "evaluator-verdict-1.md": record(
                1, "commit-a", "unavailable", complete=False, partial_response=False
            )
        }
        self.assertEqual(validate_run(unavailable_log, unavailable), [])
        self.assertIn("Verdict: unavailable", unavailable["evaluator-verdict-1.md"])
        self.assertNotIn("Verdict: pass", unavailable["evaluator-verdict-1.md"])

    def test_stopped_or_awaiting_human_closeout_is_not_success(self) -> None:
        stopped_log = (
            "Evaluator dispatch #1: reviewed change commit-a; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator outcome #1: stopped (review interrupted); record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Run closeout: stopped; ticket remains in-progress; no pass claimed.\n"
        )
        partial = {
            "evaluator-verdict-1.md": record(
                1, "commit-a", "unavailable", complete=False
            )
        }
        self.assertEqual(validate_run(stopped_log, partial), [])
        self.assertNotIn("successful", stopped_log.lower())
        self.assertNotIn("Verdict: pass", partial["evaluator-verdict-1.md"])

        paused_log = (
            "Evaluator dispatch #1: reviewed change commit-b; record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Evaluator outcome #1: awaiting-human (human validation required); record "
            "[evaluator-verdict-1.md](evaluator-verdict-1.md)\n"
            "Run closeout: awaiting-human; ticket remains open; no successful evaluation.\n"
        )
        paused_record = {
            "evaluator-verdict-1.md": record(
                1, "commit-b", "unavailable", complete=False
            )
        }
        self.assertEqual(validate_run(paused_log, paused_record), [])
        self.assertTrue(
            validate_run(
                paused_log.replace(
                    "Run closeout: awaiting-human",
                    "Run closeout: done",
                ),
                paused_record,
            )
        )

    def test_current_archive_index_evidence_boundaries(self) -> None:
        with tempfile.TemporaryDirectory(prefix="archive-index-fixture-") as temp:
            fixture_root = Path(temp)
            index_path = fixture_root / "harness/archive/runs/README.md"
            index_path.parent.mkdir(parents=True)
            for basename in ARCHIVED_RUN_EXPECTATIONS:
                run_folder = index_path.parent / basename
                run_folder.mkdir()
                (run_folder / "run.log").write_text("fixture run log\n")

            index_rows = [
                "| Ticket ID | Run date/time | Original location | Archived evidence | Outcome | Learner lesson | Token cost |",
                "| --- | --- | --- | --- | --- | --- | --- |",
                *[
                    "| {ticket} | {date} | `harness/runs/{basename}/` | "
                    "[run log]({basename}/run.log) | {outcome} | not recorded | not recorded |".format(
                        basename=basename, **expected
                    )
                    for basename, expected in ARCHIVED_RUN_EXPECTATIONS.items()
                ],
            ]
            valid_index = "\n".join(index_rows)
            valid_report = (
                "The owner requested: archive all selected runs even if there are any blockers. "
                "No lesson or verdict is fabricated. The Agent-T15 outcome `awaiting-human` "
                "continues because its continuation depends on the earlier runs and their "
                "incomplete evidence. No lesson or proposal disposition is recorded."
            )
            valid_logs = {
                "Agent-T15-20261109-1535": "Evaluator dispatched once\nEvaluator dispatched twice\n",
                "Agent-T8-20261109-1440": "Evaluator verdict for pass 1 was summarized\n",
            }
            valid_verdicts = {
                "Agent-T15-20261109-1535": set(),
                "Agent-T8-20261109-1440": {
                    "evaluator-verdict-2.md",
                    "evaluator-verdict-3.md",
                },
            }

            def fixture_issues(
                index: str = valid_index,
                logs: dict[str, str] = valid_logs,
                verdicts: dict[str, set[str]] = valid_verdicts,
            ) -> list[str]:
                return (
                    current_archive_index_issues(index, index_path)
                    + archive_exception_issues(valid_report)
                    + archived_incomplete_evidence_issues(logs, verdicts)
                )

            self.assertEqual(fixture_issues(), [])

            without_t15 = "\n".join(
                line for line in valid_index.splitlines()
                if "Agent-T15-20261109-1535" not in line
            )
            self.assertTrue(
                any(
                    "Agent-T15-20261109-1535: expected exactly one original-location index row"
                    in issue
                    for issue in fixture_issues(index=without_t15)
                )
            )

            wrong_evidence = valid_index.replace(
                "[run log](Agent-T8-20261109-1440/run.log)",
                "[run log](Agent-T8-20261109-1440/missing.log)",
            )
            self.assertTrue(
                any(
                    "Agent-T8-20261109-1440: archived run-log evidence link is incorrect"
                    in issue
                    for issue in fixture_issues(index=wrong_evidence)
                )
            )

            wrong_outcome = valid_index.replace(
                "| Agent-T15 | 2026-11-09 15:35 | `harness/runs/Agent-T15-20261109-1535/` | "
                "[run log](Agent-T15-20261109-1535/run.log) | awaiting-human |",
                "| Agent-T15 | 2026-11-09 15:35 | `harness/runs/Agent-T15-20261109-1535/` | "
                "[run log](Agent-T15-20261109-1535/run.log) | done |",
            )
            self.assertTrue(
                any(
                    "Agent-T15-20261109-1535: indexed outcome is incorrect" in issue
                    for issue in fixture_issues(index=wrong_outcome)
                )
            )

            fabricated_verdicts = dict(valid_verdicts)
            fabricated_verdicts["Agent-T8-20261109-1440"] = (
                valid_verdicts["Agent-T8-20261109-1440"] | {"evaluator-verdict-1.md"}
            )
            self.assertTrue(
                any(
                    "Agent-T8: the missing first Evaluator verdict was fabricated"
                    in issue
                    for issue in fixture_issues(verdicts=fabricated_verdicts)
                )
            )

    def test_cited_archived_runs_remain_recognizable_as_incomplete(self) -> None:
        run_logs: dict[str, str] = {}
        verdict_files: dict[str, set[str]] = {}
        for basename in ARCHIVED_RUN_EXPECTATIONS:
            run_folder = ROOT / "harness/archive/runs" / basename
            run_logs[basename] = (run_folder / "run.log").read_text(encoding="utf-8")
            verdict_files[basename] = {
                path.name for path in run_folder.glob("evaluator-verdict-*.md")
            }
        self.assertEqual(archived_incomplete_evidence_issues(run_logs, verdict_files), [])
        self.assertEqual(
            current_archive_index_issues(
                ARCHIVE_INDEX.read_text(encoding="utf-8"), ARCHIVE_INDEX
            ),
            [],
        )
        self.assertEqual(
            archive_exception_issues(ARCHIVE_EXCEPTION.read_text(encoding="utf-8")),
            [],
        )


if __name__ == "__main__":
    unittest.main(verbosity=2)
