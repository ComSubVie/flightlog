#!/usr/bin/env python3
"""Static Orchestrator contract regressions; disposable Git staging coverage is
not proof of live workflow behavior."""

from __future__ import annotations

import hashlib
import json
import subprocess
import tempfile
import unittest
from collections import Counter
from copy import deepcopy
from datetime import datetime

from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
ORCHESTRATOR = ROOT / "harness" / "roles" / "orchestrator.md"

CONTRACT_CASES = {
    "Agent-T16 branch workflow": (
        "For a new one-off ticket, follow Agent-T16: pass `main` and verify the clean main checkout before recording its starting commit or creating the canonical ticket branch.",
        "For an authorized retry of a failed ticket, pass its retained ticket branch as Agent-T16 requires; for any other continuation, use only the branch explicitly authorized by its existing workflow.",
        "Agent-T16's dedicated-branch lifecycle is mandatory for every one-off ticket, even while that ticket's own specification remains open.",
        "After clean-`main` preflight, ticket/instruction review, and scope readiness, record the exact starting `main` commit with `git rev-parse main` and capture any ticket-required baseline before implementation.",
        "Create and switch to `ticket/<canonical-ticket-id>` from that exact recorded commit with `git switch -c ticket/<canonical-ticket-id> <starting-main-commit>` before changing the plan row/status, installing temporary allowances, or dispatching any role.",
        "Verify the new branch name and HEAD equal the canonical branch and recorded starting commit.",
        "Do not substitute the current HEAD of another branch or a later `main` commit.",
    ),
    "Agent-T16 collision and owner-state safe stops": (
        "Check for an existing local or remote canonical ticket branch before creation.",
        "On a collision, failed preflight, or failed branch creation, stop without overwriting, deleting, or silently reusing the branch; preserve repository state and request explicit continuation/disposition.",
        "Record the branch, starting commit if established, and repository state in the existing run log or return them without a run folder when preflight stopped.",
        "Unexpected dirty worktrees or wrong branches stop before switches, commits, or merges; never stage, stash, discard, or rewrite owner changes to make the workflow proceed.",
        "Intended ticket edits are committed only on their ticket branch after exact staged-path and diff review; branch creation/reuse and merge boundaries require a clean worktree.",
    ),
    "Agent-T16 retained original branch and authorized retry": (
        "Keep all implementation, evaluation-related, and coordinator closeout commits on the canonical ticket branch.",
        "Failed, stopped, awaiting-human, or dependency-blocked work stays on its retained original branch and must not be merged to `main`.",
        "For an explicitly authorized retry of a failed ticket, verify clean preflight on that original branch and `git merge-base --is-ancestor <recorded-starting-main-commit> HEAD` before reuse; do not create a second branch, reset, rebase, or discard prior commits or evidence.",
        "Start a fresh run ID, log the branch reuse and prior-run link, transition only the canonical row from `failed` to `in-progress` on that branch, and rerun required gates, checks, and independent evaluation.",
        "Other authorized continuations likewise retain the original branch and evidence and use their existing pause/continuation rules; authorization to continue does not authorize destructive recovery.",
    ),
    "Agent-T16 blocking and non-blocking follow-ups": (
        "When acceptance requires a separate blocking follow-up, preserve the original branch and evidence, record the dependency and linked follow-up specification, and do not merge incomplete work.",
        "Run the follow-up through its own lifecycle on its own canonical branch from current clean `main`.",
        "Only after the follow-up is accepted, closed out, and merged to `main`, resume the original retained branch and merge updated `main` into it with `git merge --no-ff --no-edit main`, preserving both histories.",
        "Restore the original ticket's active status on its branch and rerun its required checks, gates, and independent evaluation before its own accepted closeout and merge.",
        "Non-blocking follow-ups do not delay an otherwise accepted ticket's closeout or merge.",
    ),
    "Agent-T16 accepted closeout then non-destructive verified merge": (
        "Merge an accepted ticket to `main` only after its separate accepted closeout commit on the ticket branch has recorded the archived specification, final plan row, and run evidence according to tracking policy.",
        "Verify that branch's committed archive, links, status, scope, and clean worktree first; then use `git switch main` and `git merge --no-ff --no-edit ticket/<canonical-ticket-id>`.",
        "Verify the accepted closeout commit is an ancestor of merged `main`, the committed destination exists and source is absent, the final plan row and required links match accepted closeout, and the worktree is clean before reporting success.",
        "Preserve the ticket branch.",
        "If a switch, merge, or verification fails, stop and retain commits, branches, conflict state, and evidence without claiming successful closeout; resolve conflicts explicitly and rerun affected checks and evaluation before proceeding, never reset, rebase, force-update, or delete work to hide failure.",
    ),
    "Agent-T16 branch audit and accounting": (
        "Log the canonical ticket ID, branch name, exact starting `main` commit and baseline, every branch create/switch/reuse, implementation/evaluation/closeout commit, merge commit(s), retry and dependency links, and truthful outcome with system-clock timestamps.",
        "Record merges for both the follow-up and original ticket and link their run evidence.",
        "Keep exactly-once token accounting across retries and continuations; Compliance remains outside this one-off branch lifecycle.",
        "Retain ignored/local run records without force-adding them; committing run evidence means only records permitted by the existing tracking policy, with local evidence retained and linked.",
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
    "lifecycle status stays outside maintenance commits": (
        "Keep the current ticket's Orchestrator-owned lifecycle `Status` delta out of implementation and archive-maintenance commits and unstaged while the Evaluator reviews those changes.",
        "When an authorized non-`Status` cell in `harness/plan.md` must be committed in the same operation, stage only that authorized content using an index-only patch or blob that preserves the committed `Status`; do not whole-file stage the plan with its lifecycle delta.",
        "Before committing, independently inspect `git diff --cached -- harness/plan.md` and `git diff -- harness/plan.md`: verify the staged diff contains only authorized non-`Status` changes and excludes the lifecycle transition, and the unstaged diff retains that transition.",
        "If the status delta cannot be kept separate, stop rather than commit it with the implementation or maintenance change.",
        "Leave final lifecycle updates to the existing separate closeout procedure.",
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
    "criterion-to-evidence mapping before Evaluator dispatch": (
        "Before dispatching the Evaluator, map every acceptance criterion in the authoritative ticket to the exact evidence required to verify it, and grant the Evaluator bounded permission to inspect only that ticket-required evidence.",
        "Do not prohibit inspection of evidence a criterion requires.",
        "If the required evidence is restricted or unavailable, identify the exact conflict and resolve the access boundary before dispatch rather than letting it surface as a preventable `awaiting-human` pause.",
        "This bounded permission is scoped to the mapped ticket-required evidence only: it does not broaden the Evaluator's existing plan status/index-only boundary, including its narrow existing-row exception, the protected-file rule, or any other unrelated review limit, and it never grants blanket access to unrelated records or expands Evaluator authority beyond what the ticket's criteria require.",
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
        "Use exactly `harness/runs/<run-id>/run.log` for the FlightLog run log.",
        "Record `OUT OF SCOPE:` findings verbatim with their evidence classification and disposition under `FOLLOW-UP:`; never promote an uncertain observation or incidental fixture into a confirmed defect or automatic ticket.",
        "Final logs must include `SPEC CHANGE:` (or `none`), `FOLLOW-UP:` (or `none`), and `Run metrics:` with Implementor passes, evaluator invocations, completed revise cycles, evaluator passes, and evaluator revise outcomes counted from actual dispatches and outcomes.",
        "Include a final timestamped closeout entry identifying the committed ledger, commit, links, and truthful outcome, plus the exact machine-readable return fields below and the final token-usage footer.",
        "Reconcile these fields with repository state and the run's actual artifacts before returning; do not infer acceptance from a green static check.",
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
    "human-response provenance": (
        "When recording human acceptance, distinguish the actual human-authored (user-authored) message from coordinator or delegated-task instructions: only user-authored text is a source for a recorded human response or disposition.",
        "Coordinator instructions, delegated-task text, dispatch briefs, and other assistant-written or delegated content are never the human's words, even when they describe, summarize, or claim a human answer.",
        "A generic continuation, authorization to proceed, or instruction to continue is not an answer to unmet observations: leave each unanswered human response and disposition field blank and retain the human pause until the user supplies the required observations.",
        "Record an explicit human answer to the requested observations verbatim, including its disposition, copying only the user-authored text without correcting, paraphrasing, or merging surrounding coordinator or delegated-task text; leave a disposition the human did not give blank.",
        "If an existing human-acceptance record conflicts with the user-authored message available to you, preserve the records unchanged and report the provenance discrepancy; do not silently select, rewrite, or infer an answer.",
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


def evaluator_dispatch_evidence_access_is_bounded(
    *,
    criteria: set[str],
    mapped_evidence: dict[str, set[str]],
    granted_evidence: dict[str, set[str]],
    restricted_or_unavailable: dict[str, set[str]],
    conflicts_resolved_before_dispatch: set[str],
    converted_to_awaiting_human: set[str],
    blanket_access_granted: bool,
    plan_boundary_preserved: bool,
    protected_file_rule_preserved: bool,
) -> bool:
    """Model the pre-dispatch criterion-to-evidence mapping boundary, NOT live dispatch."""
    if blanket_access_granted or not plan_boundary_preserved or not protected_file_rule_preserved:
        return False
    for criterion in criteria:
        required = mapped_evidence.get(criterion)
        if not required:
            return False
        granted = granted_evidence.get(criterion, set())
        restricted = restricted_or_unavailable.get(criterion, set())
        if restricted and criterion not in conflicts_resolved_before_dispatch:
            return False
        if criterion in converted_to_awaiting_human and criterion in conflicts_resolved_before_dispatch:
            return False
        if not (required - restricted) <= granted:
            return False
    return True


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


def human_response_record_is_valid(
    *,
    messages: list[tuple[str, str]],
    user_answers_requested_observations: bool,
    recorded_response: str,
    recorded_disposition: str,
    pause_retained: bool,
) -> bool:
    """Model human-response provenance with representative records, NOT live continuation."""
    user_messages = [text for author, text in messages if author == "user"]
    if not user_answers_requested_observations:
        return recorded_response == "" and recorded_disposition == "" and pause_retained
    if not recorded_response or recorded_response not in user_messages:
        return False
    return recorded_disposition == "" or any(recorded_disposition in text for text in user_messages)


def provenance_conflict_handling_is_safe(
    *,
    records_preserved: bool,
    discrepancy_reported: bool,
    answer_selected_rewritten_or_inferred: bool,
) -> bool:
    return records_preserved and discrepancy_reported and not answer_selected_rewritten_or_inferred


def required_steps_are_ordered(events: list[str], required: list[str]) -> bool:
    try:
        positions = [events.index(step) for step in required]
    except ValueError:
        return False
    return positions == sorted(positions)


def branch_record_is_consistent(record: dict) -> bool:
    """Validate bounded synthetic run records, NOT Git or live orchestration."""
    branch = "ticket/" + record["ticket"]
    events = record["events"]
    if (
        record["branch"] != branch
        or not record["clean_preflight"]
        or record["destructive_actions"]
        or not record["evidence_preserved"]
        or not record["branch_retained"]
        or any(commit["branch"] != branch for commit in record["commits"])
    ):
        return False
    if record["retry"]:
        retry = record["retry"]
        if (
            record["entry_branch"] != branch
            or not retry["authorized"]
            or not retry["descends_from_start"]
            or retry["branch"] != branch
            or retry["run"] == record["run"]
            or not retry["prior_run_link"]
            or not set(retry["prior_commits"]) <= set(record["retained_commits"])
        ):
            return False
        startup = ["preflight", "review", "scope", "reuse", "row", "dispatch"]
    else:
        if (
            record["entry_branch"] != "main"
            or record["created_from"] != record["starting_main"]
            or record["local_collision"]
            or record["remote_collision"]
        ):
            return False
        startup = ["preflight", "review", "scope", "baseline", "create", "row", "dispatch"]
    if not required_steps_are_ordered(events, startup):
        return False
    dependency = record["blocking_dependency"]
    if dependency:
        if (
            dependency["branch"] != "ticket/" + dependency["ticket"]
            or dependency["branch"] == branch
            or not dependency["spec_link"]
            or not dependency["run_link"]
            or dependency["created_from"] != dependency["clean_main"]
        ):
            return False
        resumed = "resume" in events
        dependency_order = [
            "dependency recorded", "follow-up create", "follow-up implementation",
            "follow-up evaluation", "follow-up closeout", "follow-up merge",
            "resume", "merge updated main", "restore active status",
            "checks rerun", "gates rerun", "evaluation rerun",
        ]
        if resumed and not required_steps_are_ordered(events, dependency_order):
            return False
        if record["outcome"] == "done" and not resumed:
            return False
    if record["outcome"] != "done":
        return (
            not record["merged"]
            and not record["archived"]
            and not record["main_contains_incomplete_work"]
            and "merge" not in events
        )
    return (
        record["merged"]
        and record["archived"]
        and not record["main_contains_incomplete_work"]
        and all(record["verification"].values())
        and {commit["kind"] for commit in record["commits"]}
        >= {"implementation", "evaluation", "closeout"}
        and required_steps_are_ordered(
            events,
            ["dispatch", "implementation", "evaluation", "closeout",
             "verify branch", "switch main", "merge", "verify main"],
        )
    )


def accepted_branch_record() -> dict:
    """Representative fixture only; no role dispatch or repository mutation."""
    return {
        "ticket": "Agent-T30", "run": "Agent-T30-fixture-2",
        "branch": "ticket/Agent-T30", "entry_branch": "main",
        "starting_main": "a" * 40, "created_from": "a" * 40,
        "clean_preflight": True, "local_collision": False, "remote_collision": False,
        "destructive_actions": [], "evidence_preserved": True,
        "branch_retained": True, "retained_commits": ["implementation-1"],
        "retry": None, "blocking_dependency": None, "non_blocking_followup": None,
        "events": [
            "preflight", "review", "scope", "baseline", "create", "row", "dispatch",
            "implementation", "evaluation", "closeout", "verify branch",
            "switch main", "merge", "verify main",
        ],
        "commits": [
            {"kind": kind, "branch": "ticket/Agent-T30", "commit": kind + "-1"}
            for kind in ("implementation", "evaluation", "closeout")
        ],
        "outcome": "done", "merged": True, "archived": True,
        "main_contains_incomplete_work": False,
        "verification": {
            "closeout_ancestor": True, "destination_exists": True,
            "source_absent": True, "plan_done": True, "links_resolve": True,
            "scope_passed": True, "clean_tree": True,
        },
    }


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


def closeout_counts_match(events: list[str], reported: dict[str, int]) -> bool:
    """Representative record-count reconciliation, not runtime instrumentation."""
    counts = Counter(events)
    return reported == {
        "Implementor passes": counts["Implementor dispatched"],
        "evaluator invocations": counts["Evaluator dispatched"],
        "completed revise cycles": counts["Revise cycle completed"],
        "evaluator passes": counts["Evaluator pass"],
        "evaluator revise outcomes": counts["Evaluator revise"],
    }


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

    def test_branch_new_ticket_closeout_merge_and_non_blocking_followup_records(self) -> None:
        record = accepted_branch_record()
        self.assertTrue(branch_record_is_consistent(record))
        record["non_blocking_followup"] = "harness/tickets/Bug-T99.md"
        self.assertTrue(branch_record_is_consistent(record))
        for field, value in (
            ("created_from", "b" * 40), ("branch", "ticket/FL-T30"),
            ("entry_branch", "other"), ("clean_preflight", False),
            ("local_collision", True), ("remote_collision", True),
            ("branch_retained", False), ("evidence_preserved", False),
            ("destructive_actions", ["reset"]),
        ):
            with self.subTest(field=field):
                self.assertFalse(branch_record_is_consistent({**record, field: value}))
        for step in ("create", "row", "dispatch", "closeout", "verify branch", "merge"):
            invalid = deepcopy(record)
            invalid["events"].remove(step)
            invalid["events"].append(step)
            with self.subTest(out_of_order=step):
                self.assertFalse(branch_record_is_consistent(invalid))
        for commit in record["commits"]:
            invalid = deepcopy(record)
            invalid["commits"][record["commits"].index(commit)]["branch"] = "main"
            self.assertFalse(branch_record_is_consistent(invalid))
        for check in record["verification"]:
            invalid = deepcopy(record)
            invalid["verification"][check] = False
            with self.subTest(verification=check):
                self.assertFalse(branch_record_is_consistent(invalid))

    def test_branch_failed_stopped_awaiting_and_blocked_records_retain_work_off_main(self) -> None:
        for outcome in ("failed", "stopped", "awaiting-human", "dependency-blocked"):
            record = accepted_branch_record()
            record.update(outcome=outcome, merged=False, archived=False)
            record["events"] = record["events"][:9] + ["retain branch", outcome]
            with self.subTest(outcome=outcome):
                self.assertTrue(branch_record_is_consistent(record))
                for field in ("merged", "archived", "main_contains_incomplete_work"):
                    self.assertFalse(branch_record_is_consistent({**record, field: True}))
                self.assertFalse(
                    branch_record_is_consistent({**record, "evidence_preserved": False})
                )

    def test_branch_authorized_retry_uses_original_branch_new_run_and_ancestry(self) -> None:
        record = accepted_branch_record()
        record["entry_branch"] = record["branch"]
        record["events"][3:5] = ["reuse"]
        record["retry"] = {
            "authorized": True, "descends_from_start": True,
            "branch": record["branch"], "run": "Agent-T30-fixture-1",
            "prior_run_link": "../Agent-T30-fixture-1/run.log",
            "prior_commits": ["implementation-1"],
        }
        self.assertTrue(branch_record_is_consistent(record))
        for field, value in (
            ("authorized", False), ("descends_from_start", False),
            ("branch", "ticket/Agent-T30-retry"), ("run", record["run"]),
            ("prior_run_link", ""), ("prior_commits", ["discarded-commit"]),
        ):
            invalid = deepcopy(record)
            invalid["retry"][field] = value
            with self.subTest(field=field):
                self.assertFalse(branch_record_is_consistent(invalid))

    def test_branch_blocking_followup_has_own_lifecycle_before_original_resumes(self) -> None:
        record = accepted_branch_record()
        record["blocking_dependency"] = {
            "ticket": "Bug-T99", "branch": "ticket/Bug-T99",
            "spec_link": "harness/tickets/Bug-T99.md",
            "run_link": "../Bug-T99-fixture/run.log",
            "created_from": "b" * 40, "clean_main": "b" * 40,
        }
        dependency_steps = [
            "dependency recorded", "follow-up create", "follow-up implementation",
            "follow-up evaluation", "follow-up closeout", "follow-up merge",
            "resume", "merge updated main", "restore active status",
            "checks rerun", "gates rerun", "evaluation rerun",
        ]
        record["events"][8:8] = dependency_steps
        self.assertTrue(branch_record_is_consistent(record))
        for step in dependency_steps:
            invalid = deepcopy(record)
            invalid["events"].remove(step)
            with self.subTest(missing_step=step):
                self.assertFalse(branch_record_is_consistent(invalid))
        invalid = deepcopy(record)
        invalid["events"].remove("follow-up merge")
        invalid["events"].append("follow-up merge")
        self.assertFalse(branch_record_is_consistent(invalid))
        for field, value in (
            ("branch", record["branch"]), ("created_from", "c" * 40),
            ("spec_link", ""), ("run_link", ""),
        ):
            invalid = deepcopy(record)
            invalid["blocking_dependency"][field] = value
            self.assertFalse(branch_record_is_consistent(invalid))

    def test_branch_merge_conflict_stops_without_destructive_recovery_or_success(self) -> None:
        record = accepted_branch_record()
        record.update(outcome="stopped", merged=False, archived=False)
        record["events"] = record["events"][:9] + ["merge conflict", "retain branch"]
        self.assertTrue(branch_record_is_consistent(record))
        self.assertFalse(branch_record_is_consistent({**record, "outcome": "done"}))
        for action in ("reset", "rebase", "force-update", "delete branch", "discard evidence"):
            self.assertFalse(
                branch_record_is_consistent({**record, "destructive_actions": [action]})
            )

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

    def test_criterion_evidence_mapping_is_bounded_before_evaluator_dispatch(self) -> None:
        criteria = {"criterion-1", "criterion-2"}
        common = dict(
            criteria=criteria,
            mapped_evidence={
                "criterion-1": {"harness/tickets/Agent-T38.md"},
                "criterion-2": {"harness/lessons/lesson-Agent-T37-20261111-1418.md"},
            },
            granted_evidence={
                "criterion-1": {"harness/tickets/Agent-T38.md"},
                "criterion-2": {"harness/lessons/lesson-Agent-T37-20261111-1418.md"},
            },
            restricted_or_unavailable={"criterion-2": {"harness/lessons/lesson-Agent-T37-20261111-1418.md"}},
            conflicts_resolved_before_dispatch={"criterion-2"},
            converted_to_awaiting_human=set(),
            blanket_access_granted=False,
            plan_boundary_preserved=True,
            protected_file_rule_preserved=True,
        )
        self.assertTrue(evaluator_dispatch_evidence_access_is_bounded(**common))
        self.assertFalse(
            evaluator_dispatch_evidence_access_is_bounded(
                **{**common, "mapped_evidence": {"criterion-1": {"harness/tickets/Agent-T38.md"}}}
            )
        )
        self.assertFalse(
            evaluator_dispatch_evidence_access_is_bounded(
                **{
                    **common,
                    "granted_evidence": {
                        "criterion-1": set(),
                        "criterion-2": {"harness/lessons/lesson-Agent-T37-20261111-1418.md"},
                    },
                }
            )
        )
        self.assertFalse(
            evaluator_dispatch_evidence_access_is_bounded(
                **{**common, "conflicts_resolved_before_dispatch": set()}
            )
        )
        self.assertFalse(
            evaluator_dispatch_evidence_access_is_bounded(
                **{**common, "converted_to_awaiting_human": {"criterion-2"}}
            )
        )
        self.assertFalse(
            evaluator_dispatch_evidence_access_is_bounded(
                **{**common, "blanket_access_granted": True}
            )
        )
        self.assertFalse(
            evaluator_dispatch_evidence_access_is_bounded(
                **{**common, "plan_boundary_preserved": False}
            )
        )
        self.assertFalse(
            evaluator_dispatch_evidence_access_is_bounded(
                **{**common, "protected_file_rule_preserved": False}
            )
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

    def test_closeout_metrics_match_actual_recorded_passes_and_invocations(self) -> None:
        events = [
            "Implementor dispatched", "Evaluator dispatched", "Evaluator revise",
            "Implementor dispatched", "Evaluator dispatched", "Evaluator pass",
            "Revise cycle completed",
        ]
        reported = {
            "Implementor passes": 2, "evaluator invocations": 2,
            "completed revise cycles": 1, "evaluator passes": 1,
            "evaluator revise outcomes": 1,
        }
        self.assertTrue(closeout_counts_match(events, reported))
        for field in reported:
            with self.subTest(field=field):
                self.assertFalse(closeout_counts_match(
                    events, {**reported, field: reported[field] + 1}
                ))
        self.assertFalse(closeout_counts_match(events[:-1], reported))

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

    def test_generic_continuation_leaves_unmet_human_response_blank_and_keeps_pause(self) -> None:
        clauses = CONTRACT_CASES["human-response provenance"]
        self.assert_contract_case(self.contract, clauses)
        # Existing pause safeguards stay in force alongside the provenance rule.
        self.assertIn("A bare request is not an answer.", self.contract)
        self.assertIn("must not supply or infer the human's response", self.contract)
        self.assertIn("Leave the human response and disposition fields blank", self.contract)
        generic_clause = clauses[2]
        with self.assertRaises(AssertionError):
            self.assert_contract_case(self.contract.replace(generic_clause, "", 1), clauses)
        # Agent-T37 lesson Proposal 2 shape: delegated text claims a detailed answer the user never wrote.
        delegated_claim = (
            'Application status is "tracked, not applied". The link resolves to the open ticket. '
            "The owning document linkts to implementor.md. All correct."
        )
        messages = [
            ("coordinator", f"Continue Agent-T37. Prior human response: {delegated_claim} Disposition: Correct"),
            ("user", "human-acceptance given, please continue."),
        ]
        common = dict(messages=messages, user_answers_requested_observations=False)
        self.assertTrue(
            human_response_record_is_valid(
                **common, recorded_response="", recorded_disposition="", pause_retained=True
            )
        )
        rejected = {
            "delegated text copied as response": dict(
                recorded_response=delegated_claim, recorded_disposition="Correct", pause_retained=False
            ),
            "delegated disposition only": dict(
                recorded_response="", recorded_disposition="Correct", pause_retained=True
            ),
            "generic continuation recorded as answer": dict(
                recorded_response="human-acceptance given, please continue.",
                recorded_disposition="",
                pause_retained=True,
            ),
            "pause resolved without observations": dict(
                recorded_response="", recorded_disposition="", pause_retained=False
            ),
        }
        for name, record in rejected.items():
            with self.subTest(rejected=name):
                self.assertFalse(human_response_record_is_valid(**common, **record))

    def test_explicit_human_answer_is_recorded_verbatim_apart_from_delegated_text(self) -> None:
        clause = CONTRACT_CASES["human-response provenance"][3]
        self.assertEqual(1, self.contract.count(clause))
        self.assertIn("verbatim, including its disposition", clause)
        self.assertIn("without correcting, paraphrasing, or merging surrounding coordinator or delegated-task text", clause)
        weakened = self.contract.replace(clause, clause.replace("verbatim, ", "", 1), 1)
        with self.assertRaises(AssertionError):
            self.assert_contract_case(weakened, (clause,))
        human_answer = (
            'Application status is "tracked, not applied". The link resolves to the open ticket. '
            "The owning document linkts to implementor.md. All correct."
        )
        coordinator_text = "Delegated task: record the human response for Proposal 2. Disposition: Correct"
        messages = [("coordinator", coordinator_text), ("user", human_answer)]
        common = dict(messages=messages, user_answers_requested_observations=True)
        self.assertTrue(
            human_response_record_is_valid(
                **common, recorded_response=human_answer, recorded_disposition="All correct.", pause_retained=False
            )
        )
        self.assertTrue(
            human_response_record_is_valid(
                **common, recorded_response=human_answer, recorded_disposition="", pause_retained=False
            )
        )
        rejected = {
            "typo corrected": dict(recorded_response=human_answer.replace("linkts", "links"), recorded_disposition="All correct."),
            "paraphrased": dict(recorded_response="Status, link, and owner are correct.", recorded_disposition="All correct."),
            "merged with delegated text": dict(recorded_response=f"{coordinator_text} {human_answer}", recorded_disposition="All correct."),
            "delegated disposition": dict(recorded_response=human_answer, recorded_disposition="Correct"),
            "response taken from coordinator": dict(recorded_response=coordinator_text, recorded_disposition=""),
        }
        for name, record in rejected.items():
            with self.subTest(rejected=name):
                self.assertFalse(human_response_record_is_valid(**common, **record, pause_retained=False))

    def test_conflicting_human_acceptance_provenance_is_reported_not_rewritten(self) -> None:
        clause = CONTRACT_CASES["human-response provenance"][4]
        self.assertEqual(1, self.contract.count(clause))
        self.assertIn("Do not silently drop, overwrite, reinterpret, or claim a response that was not given.", self.contract)
        self.assertTrue(
            provenance_conflict_handling_is_safe(
                records_preserved=True, discrepancy_reported=True, answer_selected_rewritten_or_inferred=False
            )
        )
        for field in ("records_preserved", "discrepancy_reported"):
            with self.subTest(missing=field):
                state = dict(records_preserved=True, discrepancy_reported=True, answer_selected_rewritten_or_inferred=False)
                state[field] = False
                self.assertFalse(provenance_conflict_handling_is_safe(**state))
        self.assertFalse(
            provenance_conflict_handling_is_safe(
                records_preserved=True, discrepancy_reported=True, answer_selected_rewritten_or_inferred=True
            )
        )

    def test_static_contract_does_not_claim_live_orchestration(self) -> None:
        self.assertEqual(1, self.contract.count(CONTRACT_CASES["static versus live assurance"][0]))
        self.assertIn("Static Orchestrator contract regressions;", __doc__)
        self.assertIn("not proof of live workflow behavior", __doc__)


class LifecycleMaintenanceGitTest(unittest.TestCase):
    """Exercise the real index/worktree boundary in an isolated disposable repo."""

    PLAN = "harness/plan.md"
    BASELINE = (
        "| Ticket | Status | Specification | Token cost |\n"
        "| --- | --- | --- | --- |\n"
        "| [Agent-T34](tickets/Agent-T34.md) | to-do | Maintenance | not recorded |\n"
    )
    # This fixture authorizes only the Ticket cell's archive-link replacement.
    LINK_ONLY = BASELINE.replace("](tickets/", "](tickets/done/")
    ENTRY = BASELINE.replace("| to-do |", "| in-progress |")
    WORKTREE = LINK_ONLY.replace("| to-do |", "| in-progress |")

    def git(self, *args: str, input: str | None = None) -> str:
        return subprocess.run(
            [
                "git", "-c", "user.name=Orchestrator regression",
                "-c", "user.email=orchestrator-test@example.invalid",
                "-c", "commit.gpgsign=false", "-c", "core.hooksPath=/dev/null",
                *args,
            ],
            cwd=self.repo, input=input, text=True, capture_output=True, check=True,
        ).stdout

    def setUp(self) -> None:
        temp = tempfile.TemporaryDirectory(prefix="orchestrator-maintenance-git-")
        self.addCleanup(temp.cleanup)
        self.repo = Path(temp.name)
        self.git("init", "--quiet", "--template=")
        self.plan = self.repo / self.PLAN
        self.plan.parent.mkdir(parents=True)
        self.plan.write_text(self.BASELINE, encoding="utf-8")
        self.git("add", "--", self.PLAN)
        self.git("commit", "--quiet", "-m", "Baseline plan row")
        # Orchestrator transition precedes the authorized maintenance edit.
        self.plan.write_text(self.ENTRY, encoding="utf-8")
        self.assertEqual(self.git("show", ":" + self.PLAN), self.BASELINE)
        self.plan.write_text(self.WORKTREE, encoding="utf-8")

    def assert_status_separate(self) -> None:
        staged = self.git("diff", "--cached", "--", self.PLAN)
        unstaged = self.git("diff", "--", self.PLAN)
        indexed = self.git("show", ":" + self.PLAN)
        self.assertIn("| to-do |", indexed, "staged lifecycle Status delta")
        self.assertEqual(indexed, self.LINK_ONLY)
        self.assertEqual(self.plan.read_text(encoding="utf-8"), self.WORKTREE)
        self.assertEqual(self.git("diff", "--cached", "--name-only"), self.PLAN + "\n")
        self.assertIn("-" + self.BASELINE.splitlines()[-1], staged)
        self.assertIn("+" + self.LINK_ONLY.splitlines()[-1], staged)
        self.assertNotIn("| in-progress |", staged)
        self.assertIn("-" + self.LINK_ONLY.splitlines()[-1], unstaged)
        self.assertIn("+" + self.WORKTREE.splitlines()[-1], unstaged)

    def test_authorized_link_staged_with_lifecycle_status_left_unstaged(self) -> None:
        # Stage an index-only blob; never rewrite or whole-file stage owner state.
        blob = self.git("hash-object", "-w", "--stdin", input=self.LINK_ONLY).strip()
        self.git("update-index", "--cacheinfo", "100644", blob, self.PLAN)
        self.assert_status_separate()

    def test_rejects_maintenance_fixture_with_staged_status_delta(self) -> None:
        self.git("add", "--", self.PLAN)
        # All other content is identical; rejection isolates the staged Status.
        self.assertEqual(self.git("show", ":" + self.PLAN), self.WORKTREE)
        self.assertEqual(self.git("diff", "--", self.PLAN), "")
        with self.assertRaisesRegex(AssertionError, "staged lifecycle Status delta"):
            self.assert_status_separate()


if __name__ == "__main__":
    unittest.main(verbosity=2)
