#!/usr/bin/env python3
"""Contract and fixture checks for durable one-off Evaluator invocation evidence."""

from __future__ import annotations

import hashlib
import re
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
RUNS = ROOT / "harness" / "runs"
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

    def test_cited_archived_runs_remain_recognizable_as_incomplete(self) -> None:
        t15 = RUNS / "archive/runs/Agent-T15-20261109-1535"
        t8 = RUNS / "archive/runs/Agent-T8-20261109-1440"
        self.assertTrue((t15 / "run.log").is_file())
        self.assertTrue((t8 / "run.log").is_file())
        t15_log = (t15 / "run.log").read_text()
        t8_log = (t8 / "run.log").read_text()
        self.assertGreaterEqual(t15_log.count("Evaluator dispatched"), 2)
        self.assertFalse(list(t15.glob("evaluator-verdict-*.md")))
        self.assertIn("Evaluator verdict for pass 1", t8_log)
        self.assertTrue((t8 / "evaluator-verdict-2.md").is_file())
        self.assertTrue((t8 / "evaluator-verdict-3.md").is_file())
        self.assertFalse((t8 / "evaluator-verdict-1.md").exists())

        exception = (RUNS / "archive/exception-20261109-1626.md").read_text()
        archive_index = (RUNS / "archive/runs/README.md").read_text()
        self.assertIn("The owner requested:", exception)
        self.assertIn("even if there are any blockers", exception)
        self.assertIn("no lesson or verdict is fabricated", exception.lower())
        self.assertIn("outcome `awaiting-human`", exception)
        self.assertIn(
            "its continuation depends on the earlier runs and their incomplete evidence",
            exception,
        )
        self.assertIn("no lesson or proposal disposition is recorded", exception.lower())
        self.assertIn("Owner-requested exception for Agent-T8", archive_index)
        self.assertIn("[exception report](../exception-20261109-1626.md)", archive_index)
        self.assertIn("matching lessons and some full Evaluator verdicts are missing",
                      archive_index)
        self.assertIn("earlier Agent-T15 legs remain `awaiting-human` outcomes",
                      archive_index)


if __name__ == "__main__":
    unittest.main(verbosity=2)
