#!/usr/bin/env python3
"""Static Orchestrator contract regressions; not proof of live workflow behavior."""

from __future__ import annotations

import hashlib
import json
import tempfile
import unittest
from collections import Counter
from datetime import datetime

from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
ORCHESTRATOR = ROOT / "harness" / "roles" / "orchestrator.md"

CONTRACT_CASES = {
    "Agent-T16 branch workflow": (
        "For a new one-off ticket, follow Agent-T16: pass `main` and verify the clean main checkout before recording its starting commit or creating the canonical ticket branch.",
        "For an authorized retry of a failed ticket, pass its retained ticket branch as Agent-T16 requires; for any other continuation, use only the branch explicitly authorized by its existing workflow.",
    ),
    "preflight and ticket resolution": (
        "Preflight, ticket identity, and scope readiness are fail-closed boundaries.",
        "If preflight fails, do not dispatch, change the ledger, install a temporary scope allowance, or create a run folder when the established preflight procedure requires none.",
        "Resolve the requested canonical ticket only through its unique plan index row and linked authoritative specification, including supported ticket groups and an explicit legacy mapping where applicable; stop for missing, conflicting, or ambiguous specifications and never infer requirements from the plan index.",
    ),
    "exact scope readiness": (
        "Before changing the lifecycle row or temporarily installing any scope allowance, compare all required deliverable paths in the authoritative ticket with the gate's built-in paths and exact paths expressly declared in that ticket.",
        "If a required path is neither built in nor exactly declared, stop for ticket refinement without changing the ledger or tracked tree.",
        "Do not infer allowances, turn a file allowance into a directory prefix, or broaden the gate's declarable set ad hoc.",
    ),
    "plan ownership and snapshots": (
        "The Orchestrator owns plan lifecycle status.",
        "A role may change plan-row content only when the authoritative ticket names the existing row by ticket ID and table/group, identifies every editable non-`Status` cell, and states each intended change; require committed-baseline and implementation-entry byte snapshots and independently compare them before authorizing that narrow change.",
        "Verify the row existed at entry, limit edits to those cells, keep any Orchestrator lifecycle update separate and attributed, and leave the status valid.",
        "Missing, inconsistent, or unverifiable authorization is a boundary conflict: stop rather than infer an exception.",
    ),
    "protected input and invocation directory": (
        "Apply the repository's protected-file rule to `bugs-and-ideas.md`; do not inspect, derive tasks from, or edit it without explicit owner authorization naming the file and operation.",
        "Read the authoritative ticket and applicable repository instructions before baseline capture or ticket-specific commands, and use each command's documented module directory or documented repository-root equivalent; a wrong-directory invocation is not evidence and must be corrected and rerun.",
    ),
    "timestamped dispatch, heartbeat, and run accounting": (
        "Use a system-clock timestamp for every dispatch and workflow record; do not estimate timestamps.",
        "Append complete run-log entries without rewriting prior invocations, and update the heartbeat at every defined workflow step, including pauses, continuation decisions, failed gates, and each closeout/recovery step.",
        "Reconcile logged metrics and every artifact count with the actual run-folder contents before closeout.",
    ),
    "pre-dispatch decision gate": (
        "Before every Implementor dispatch, inspect the latest handoff and Evaluator result, if present, for an unresolved product or policy decision or a required lifecycle change the ticket does not authorize.",
        "If a proposed fix would choose policy or make an unauthorized lifecycle change, pause for a documented human decision instead of dispatching it; retain actionable findings in the revision brief when they can be fixed independently.",
    ),
    "role and artifact provenance": (
        "Tell each role the exact authoritative ticket path and its requested run-local artifact paths.",
        "Confirm artifact provenance from that dispatched role's own execution; a coordinator-created placeholder does not prove that the role could write.",
        "If the Evaluator reports that it cannot write its requested verdict artifact, preserve its full returned response verbatim at that exact path only after the report.",
        "Do not invent, summarize, overwrite, or claim a missing verdict.",
    ),
    "temporary allowance lifetime": (
        "Install only exact ticket-declared temporary scope allowances before implementation, keep them installed through handoff and evaluation, and remove them only in closeout.",
        "If closeout changes rely on an allowance, validate the complete exact closeout changed-path list while it remains installed, then remove it and review the final commit.",
        "For a rejected path, correct only a ticket-required narrow allowance and rerun against the complete path list; otherwise fail closeout.",
    ),
    "check identity and resource attribution": (
        "Run required checks with the ticket-prescribed configuration and record effective settings that identify the check.",
        "Keep diagnostic overrides distinct: an override pass does not replace a failed prescribed check unless the ticket explicitly permits it.",
        "For suite resource failures, retain the command, failure site, effective worker heap and concurrency, and bounded equivalent-baseline or isolation evidence; if causal attribution is not established, state that it is unknown rather than calling the failure pre-existing.",
    ),
    "continuation snapshots and preservation": (
        "For verification-only continuations, first reconcile the completed human-acceptance record and preserve it unchanged.",
        "Keep an immutable entry snapshot of prior findings and evidence state, pass the cumulative diff and full prior verdict context to a fresh Evaluator, and do not dispatch an Implementor unless that Evaluator identifies an actionable defect.",
        "Require all ticket-designated standard checks to be re-executed before a pass; a prior `UP-TO-DATE` task or diagnostic-only run is not fresh required evidence.",
        "Preserve prior decisions, handoffs, verdicts, and run evidence.",
    ),
    "closeout commits and archive recovery": (
        "Inspect staged paths and the complete cached diff before each coordinator commit.",
        "Keep implementation and coordinator closeout in separate commits; never blanket-stage, discard, or rewrite owner changes, and never force-add run records from their established ignored/local paths.",
        "On accepted closeout, archive the open ticket at `harness/tickets/done/`, update its plan link/status, and repair only links made stale in the active run and known follow-ups.",
        "On failed, stopped, or awaiting-human outcomes, do not archive the specification.",
        "If post-commit archive verification fails, preserve that archive commit and evidence, record failure, and use a separate corrective commit only when the source is absent and the archived ticket is byte-identical to the pre-archive version.",
    ),
    "follow-ups, SPEC, and token closeout": (
        "Do not block acceptance for a non-blocking follow-up.",
        "Change a project SPEC only when correctness requires the minimum change to match ticket behavior, and include it in the same implementation commit.",
        "Report every such change in the handoff as `SPEC CHANGE:` with file, change, and rationale; repeat judgment-call changes under uncertainty.",
        "Closeout must reconcile lesson application, follow-up classification, token metrics, SPEC changes, links, and machine-readable outcome with committed state while preserving Compliance separation and historical records.",
        "At closeout, update the canonical one-off ticket row's `Token cost` from every associated implementation run exactly once, including failed attempts and continuations.",
    ),
    "human pause and continuation": (
        "When a required human-exercisable acceptance check or decision blocks continuation, create `harness/runs/<run-id>/human-acceptance.md` from `harness/templates/human-acceptance.md` in the current run folder.",
        "For an authorized continuation, read the prior run's human-acceptance record and preserve it, including any human response and disposition, without editing or replacing it.",
        "Keep human-authorized acceptance distinct from an Evaluator pass",
        "Human refusal or explicit stop follows the existing terminal-failure disposition",
    ),
    "static versus live assurance": (
        "Static contract tests and source review do not prove live runtime orchestration.",
    ),
}


def startup_is_safe(
    *,
    preflight_passed: bool,
    ticket_resolved: bool,
    scope_ready: bool,
    ledger_changed: bool,
    allowance_installed: bool,
    run_folder_created: bool,
) -> bool:
    """Model the startup boundary with representative state, not runtime dispatch."""
    if not preflight_passed:
        return not ledger_changed and not allowance_installed and not run_folder_created
    if not ticket_resolved or not scope_ready:
        return not ledger_changed and not allowance_installed
    return True


def plan_row_change_is_authorized(
    *,
    ticket_names_row: bool,
    entry_row_exists: bool,
    baseline: bytes | None,
    entry: bytes | None,
    actual_baseline: bytes,
    actual_entry: bytes,
    authorized_cells: set[str],
    changed_cells: set[str],
) -> bool:
    return (
        ticket_names_row
        and entry_row_exists
        and baseline is not None
        and entry is not None
        and baseline == actual_baseline
        and entry == actual_entry
        and bool(authorized_cells)
        and "Status" not in changed_cells
        and changed_cells <= authorized_cells
    )


def implementor_dispatch_allowed(
    *, unresolved_product_decision: bool, unauthorized_lifecycle_change: bool
) -> bool:
    return not unresolved_product_decision and not unauthorized_lifecycle_change


def artifact_retention_allowed(
    *, role_wrote_exact_artifact: bool, reported_write_failure: bool, response: str
) -> bool:
    if role_wrote_exact_artifact:
        return True
    return reported_write_failure and bool(response)


def override_replaces_required_check(
    *, prescribed_passed: bool, override_passed: bool, ticket_allows_override: bool
) -> bool:
    return prescribed_passed or (override_passed and ticket_allows_override)


def archive_recovery_is_safe(
    *, source_absent: bool, archived_bytes: bytes, pre_archive_bytes: bytes
) -> bool:
    return source_absent and archived_bytes == pre_archive_bytes


def required_steps_are_ordered(events: list[str], required: list[str]) -> bool:
    try:
        positions = [events.index(step) for step in required]
    except ValueError:
        return False
    return positions == sorted(positions)


def timestamps_are_ordered(entries: list[str]) -> bool:
    try:
        timestamps = [datetime.fromisoformat(entry.split(" ", 1)[0]) for entry in entries]
    except ValueError:
        return False
    return timestamps == sorted(timestamps)


def artifact_inventory_matches(logged_paths: list[str], run_folder: Path) -> bool:
    actual_paths = [
        path.relative_to(run_folder).as_posix()
        for path in run_folder.rglob("*")
        if path.is_file()
    ]
    return Counter(logged_paths) == Counter(actual_paths)


def token_total(values: list[tuple[int | None, str]]) -> tuple[int | None, str]:
    if not values or any(
        count is None or provenance not in {"actual", "estimate"}
        for count, provenance in values
    ):
        return None, "not recorded"
    count = sum(count for count, _ in values if count is not None)
    provenance = (
        "actual"
        if all(kind == "actual" for _, kind in values)
        else "estimated"
    )
    return count, provenance


def final_metrics_footer(text: str) -> dict | None:
    marker = "\n```json\n"
    if not text.endswith("}\n```\n") or text.count('"token_usage"') != 1:
        return None
    start = text.rfind(marker)
    if start < 0:
        return None
    try:
        return json.loads(text[start + len(marker) : -5])
    except json.JSONDecodeError:
        return None


def valid_metrics_footer(metrics: dict | None) -> bool:
    if metrics is None or set(metrics) != {"token_usage"}:
        return False
    usage = metrics["token_usage"]
    if set(usage) != {"count", "unit", "provenance", "source"}:
        return False
    if usage["unit"] != "tokens" or not isinstance(usage["source"], str) or not usage["source"]:
        return False
    count = usage["count"]
    provenance = usage["provenance"]
    if count is None:
        return provenance == "not recorded"
    return isinstance(count, int) and not isinstance(count, bool) and provenance in {
        "actual",
        "estimate",
    }


class OrchestratorContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.contract = ORCHESTRATOR.read_text(encoding="utf-8")

    def assert_contract_case(self, text: str, clauses: tuple[str, ...]) -> None:
        for clause in clauses:
            self.assertEqual(text.count(clause), 1, clause)

    def test_named_positive_contract_cases_are_present(self) -> None:
        for case, clauses in CONTRACT_CASES.items():
            with self.subTest(case=case):
                self.assert_contract_case(self.contract, clauses)

    def test_named_negative_controls_detect_removed_contract_clauses(self) -> None:
        for case, clauses in CONTRACT_CASES.items():
            for clause in clauses:
                with self.subTest(case=case, removed_clause=clause):
                    self.assertEqual(self.contract.count(clause), 1)
                    weakened = self.contract.replace(clause, "", 1)
                    with self.assertRaises(AssertionError):
                        self.assert_contract_case(weakened, clauses)

    def test_preflight_spec_and_allowance_stops_do_not_change_startup_state(self) -> None:
        baseline = dict(
            ledger_changed=False,
            allowance_installed=False,
            run_folder_created=False,
        )
        self.assertTrue(
            startup_is_safe(
                preflight_passed=False,
                ticket_resolved=True,
                scope_ready=True,
                **baseline,
            )
        )
        self.assertTrue(
            startup_is_safe(
                preflight_passed=True,
                ticket_resolved=False,
                scope_ready=True,
                ledger_changed=False,
                allowance_installed=False,
                run_folder_created=True,
            )
        )
        self.assertTrue(
            startup_is_safe(
                preflight_passed=True,
                ticket_resolved=True,
                scope_ready=False,
                ledger_changed=False,
                allowance_installed=False,
                run_folder_created=True,
            )
        )
        self.assertFalse(
            startup_is_safe(
                preflight_passed=False,
                ticket_resolved=True,
                scope_ready=True,
                ledger_changed=True,
                allowance_installed=False,
                run_folder_created=False,
            )
        )
        self.assertTrue(
            startup_is_safe(
                preflight_passed=True,
                ticket_resolved=True,
                scope_ready=True,
                ledger_changed=True,
                allowance_installed=True,
                run_folder_created=True,
            )
        )

    def test_plan_row_requires_exact_authorization_and_independent_snapshots(self) -> None:
        baseline = b"row@committed-baseline"
        entry = b"row@implementation-entry"
        common = dict(
            entry_row_exists=True,
            baseline=baseline,
            entry=entry,
            actual_baseline=baseline,
            actual_entry=entry,
            authorized_cells={"Ticket link", "Token cost"},
            changed_cells={"Token cost"},
        )
        self.assertTrue(plan_row_change_is_authorized(ticket_names_row=True, **common))
        self.assertFalse(plan_row_change_is_authorized(ticket_names_row=False, **common))
        self.assertFalse(
            plan_row_change_is_authorized(
                ticket_names_row=True,
                **{**common, "entry_row_exists": False},
            )
        )
        self.assertFalse(
            plan_row_change_is_authorized(
                ticket_names_row=True,
                **{**common, "actual_baseline": b"supplied mismatch"},
            )
        )
        self.assertFalse(
            plan_row_change_is_authorized(
                ticket_names_row=True,
                **{**common, "entry": b"supplied mismatch"},
            )
        )
        self.assertFalse(
            plan_row_change_is_authorized(
                ticket_names_row=True,
                **{**common, "changed_cells": {"Token cost", "Status"}},
            )
        )
        self.assertFalse(
            plan_row_change_is_authorized(
                ticket_names_row=True,
                **{**common, "changed_cells": {"Title"}},
            )
        )

    def test_unresolved_decision_blocks_implementor_but_actionable_findings_remain(self) -> None:
        self.assertFalse(
            implementor_dispatch_allowed(
                unresolved_product_decision=True,
                unauthorized_lifecycle_change=False,
            )
        )
        self.assertTrue(
            implementor_dispatch_allowed(
                unresolved_product_decision=False,
                unauthorized_lifecycle_change=False,
            )
        )
        self.assertFalse(
            implementor_dispatch_allowed(
                unresolved_product_decision=False,
                unauthorized_lifecycle_change=True,
            )
        )
        self.assertIn(
            "retain actionable findings in the revision brief",
            self.contract,
        )

    def test_role_artifact_provenance_and_full_response_fallback(self) -> None:
        self.assertTrue(
            artifact_retention_allowed(
                role_wrote_exact_artifact=True,
                reported_write_failure=False,
                response="",
            )
        )
        self.assertTrue(
            artifact_retention_allowed(
                role_wrote_exact_artifact=False,
                reported_write_failure=True,
                response="Complete response\n",
            )
        )
        self.assertTrue(
            artifact_retention_allowed(
                role_wrote_exact_artifact=False,
                reported_write_failure=True,
                response="Complete response without final newline",
            )
        )
        self.assertFalse(
            artifact_retention_allowed(
                role_wrote_exact_artifact=False,
                reported_write_failure=False,
                response="Invented summary\n",
            )
        )
        self.assertFalse(
            artifact_retention_allowed(
                role_wrote_exact_artifact=False,
                reported_write_failure=True,
                response="",
            )
        )

    def test_dispatch_and_heartbeat_fixture_order_and_artifact_counts(self) -> None:
        entries = [
            "2026-11-10T12:00:00+01:00 Preflight clean",
            "2026-11-10T12:00:01+01:00 Implementor dispatched",
            "2026-11-10T12:01:00+01:00 Handoff gate passed",
            "2026-11-10T12:01:02+01:00 Scope gate passed",
            "2026-11-10T12:01:03+01:00 Evaluator dispatched",
            "2026-11-10T12:02:00+01:00 Evaluator verdict retained",
            "2026-11-10T12:03:00+01:00 Closeout",
        ]
        heartbeat = [
            "Preflight clean",
            "Implementor dispatched",
            "Handoff gate passed",
            "Scope gate passed",
            "Evaluator dispatched",
            "Evaluator verdict retained",
            "Closeout",
        ]
        self.assertEqual(
            heartbeat,
            [entry.split(" ", 1)[1] for entry in entries],
        )
        self.assertTrue(all(entry[:25].endswith("+01:00") for entry in entries))
        self.assertTrue(timestamps_are_ordered(entries))
        self.assertFalse(timestamps_are_ordered([entries[1], entries[0], *entries[2:]]))
        required = [
            "Preflight clean",
            "Implementor dispatched",
            "Handoff gate passed",
            "Scope gate passed",
            "Evaluator dispatched",
            "Evaluator verdict retained",
            "Closeout",
        ]
        observed = [entry.split(" ", 1)[1] for entry in entries]
        self.assertTrue(required_steps_are_ordered(observed, required))
        reversed_steps = observed[:4] + ["Evaluator verdict retained"] + observed[4:6] + observed[6:]
        self.assertFalse(required_steps_are_ordered(reversed_steps, required))
        with tempfile.TemporaryDirectory(prefix="orchestrator-run-artifacts-") as temp:
            run_folder = Path(temp)
            logged_paths = [
                "run.log",
                "heartbeat",
                "handoff.md",
                "evaluator-verdict-1.md",
            ]
            for name in logged_paths:
                (run_folder / name).write_text("fixture", encoding="utf-8")
            self.assertTrue(artifact_inventory_matches(logged_paths, run_folder))
            self.assertFalse(artifact_inventory_matches(logged_paths[:-1], run_folder))
            (run_folder / "unlogged-extra.md").write_text("fixture", encoding="utf-8")
            self.assertFalse(artifact_inventory_matches(logged_paths, run_folder))

    def test_temporary_allowance_must_span_implementation_and_evaluation(self) -> None:
        workflow = [
            "allowance installed",
            "implementation",
            "handoff gate",
            "scope gate",
            "evaluation",
            "closeout",
            "allowance removed",
        ]
        required = [
            "allowance installed",
            "implementation",
            "evaluation",
            "allowance removed",
        ]
        self.assertTrue(required_steps_are_ordered(workflow, required))
        invalid = workflow[:4] + ["allowance removed"] + workflow[4:6]
        self.assertFalse(required_steps_are_ordered(invalid, required))

    def test_prescribed_check_configuration_is_not_replaced_by_override(self) -> None:
        self.assertFalse(
            override_replaces_required_check(
                prescribed_passed=False,
                override_passed=True,
                ticket_allows_override=False,
            )
        )
        self.assertTrue(
            override_replaces_required_check(
                prescribed_passed=False,
                override_passed=True,
                ticket_allows_override=True,
            )
        )
        self.assertTrue(
            override_replaces_required_check(
                prescribed_passed=True,
                override_passed=False,
                ticket_allows_override=False,
            )
        )

    def test_resource_failure_attribution_requires_causal_evidence(self) -> None:
        evidence = {
            "command": "./gradlew test",
            "failure_site": "WorkerOutOfMemory.java:42",
            "heap": "1g",
            "concurrency": "2",
            "comparison": "equivalent bounded baseline",
        }
        self.assertTrue(all(evidence.values()))
        unverified = {**evidence, "comparison": ""}
        self.assertFalse(all(unverified.values()))
        self.assertIn(
            "if causal attribution is not established, state that it is unknown",
            self.contract,
        )

    def test_continuation_snapshot_is_immutable_and_requires_fresh_checks(self) -> None:
        prior_findings = b"prior verdict and evidence state"
        original_digest = hashlib.sha256(prior_findings).digest()
        retained = bytes(prior_findings)
        self.assertEqual(original_digest, hashlib.sha256(retained).digest())
        changed = b"edited prior verdict"
        self.assertNotEqual(original_digest, hashlib.sha256(changed).digest())
        self.assertIn("full prior verdict context", self.contract)
        self.assertIn("to be re-executed", self.contract)
        self.assertIn("do not dispatch an Implementor unless that Evaluator", self.contract)

    def test_archive_recovery_is_byte_safe_and_never_overwrites_source(self) -> None:
        original = b"ticket specification bytes"
        self.assertTrue(
            archive_recovery_is_safe(
                source_absent=True,
                archived_bytes=original,
                pre_archive_bytes=original,
            )
        )
        self.assertFalse(
            archive_recovery_is_safe(
                source_absent=False,
                archived_bytes=original,
                pre_archive_bytes=original,
            )
        )
        self.assertFalse(
            archive_recovery_is_safe(
                source_absent=True,
                archived_bytes=b"changed",
                pre_archive_bytes=original,
            )
        )

    def test_followup_classification_and_token_aggregation(self) -> None:
        self.assertIn("Do not block acceptance for a non-blocking follow-up.", self.contract)
        self.assertEqual((30, "actual"), token_total([(10, "actual"), (20, "actual")]))
        self.assertEqual(
            (30, "estimated"),
            token_total([(10, "actual"), (20, "estimate")]),
        )
        self.assertEqual((None, "not recorded"), token_total([(10, "actual"), (None, "not recorded")]))
        self.assertEqual(
            (None, "not recorded"),
            token_total([(10, "actual"), (20, "not recorded")]),
        )
        self.assertEqual((None, "not recorded"), token_total([]))

    def test_metrics_footer_is_single_final_machine_readable_object(self) -> None:
        valid = (
            "Run record.\n\n```json\n"
            '{"token_usage":{"count":null,"unit":"tokens","provenance":"not recorded",'
            '"source":"usage unavailable"}}\n```\n'
        )
        parsed = final_metrics_footer(valid)
        self.assertIsNotNone(parsed)
        self.assertEqual("tokens", parsed["token_usage"]["unit"])
        self.assertTrue(valid_metrics_footer(parsed))
        estimated = {
            "token_usage": {
                "count": 12,
                "unit": "tokens",
                "provenance": "estimate",
                "source": "Orchestrator estimate",
            }
        }
        self.assertTrue(valid_metrics_footer(estimated))
        self.assertFalse(
            valid_metrics_footer(
                {"token_usage": {**estimated["token_usage"], "count": True}}
            )
        )
        self.assertTrue(
            valid_metrics_footer(
                {"token_usage": {**estimated["token_usage"], "provenance": "actual"}}
            )
        )
        self.assertIsNone(final_metrics_footer(valid + "extra\n"))
        self.assertIsNone(final_metrics_footer(valid.replace('"token_usage"', '"other"')))

    def test_static_contract_does_not_claim_live_orchestration(self) -> None:
        self.assertEqual(1, self.contract.count(CONTRACT_CASES["static versus live assurance"][0]))
        self.assertIn("Static Orchestrator contract regressions;", __doc__)
        self.assertIn("not proof of live workflow behavior", __doc__)


if __name__ == "__main__":
    unittest.main(verbosity=2)
