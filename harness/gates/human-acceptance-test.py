#!/usr/bin/env python3
"""Standard-library regression checks for human-dependent ticket pauses."""

from pathlib import Path
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[2]
TEMPLATE = ROOT / "harness/templates/human-acceptance.md"
ORCHESTRATOR = ROOT / "harness/roles/orchestrator.md"
IMPLEMENTOR = ROOT / "harness/roles/implementor.md"
EVALUATOR = ROOT / "harness/roles/evaluator.md"
LEARNER = ROOT / "harness/roles/learner.md"


def read(path):
    return path.read_text(encoding="utf-8")


def require_phrases(test, text, phrases, source):
    for phrase in phrases:
        with test.subTest(source=source, phrase=phrase):
            test.assertIn(phrase, text)


def validate_continuation(prior_path, prior_before, prior_after, next_record):
    """Validate a continuation fixture without changing its prior human record."""
    return (
        prior_path.is_file()
        and prior_before == prior_after == prior_path.read_bytes()
        and prior_before in next_record
        and str(prior_path) in next_record.decode("utf-8")
    )


def expected_pause_outcome(kind):
    """Fixture model of the contract's pause/revision boundary."""
    outcomes = {
        "preflight stop": ("no-record", "unchanged", "no-dispatch"),
        "ordinary revision": ("no-record", "in-progress", "implementor-revision"),
        "actionable implementation defect": (
            "no-record",
            "in-progress",
            "implementor-revision",
        ),
        "non-blocking follow-up": ("no-record", "unchanged", "continue"),
        "human-exercisable acceptance check": (
            "record",
            "awaiting-human",
            "stop-dispatch",
        ),
        "unresolved required decision": ("record", "awaiting-human", "stop-dispatch"),
    }
    return outcomes[kind]


def continuation_authorized(
    kind, prior_before, prior_after, human_response, record_authorizes, decision_mapped
):
    """Model the distinction between decision and verification continuations."""
    if kind not in {"decision-bearing", "verification-only"}:
        return False
    if prior_before != prior_after or not human_response or not record_authorizes:
        return False
    if kind == "decision-bearing":
        return decision_mapped
    return kind == "verification-only" and not decision_mapped


def implementor_dispatch_allowed(unresolved_decision, authorized_response):
    return not unresolved_decision or authorized_response


def terminal_disposition(human_refusal):
    return ("failed", "ticket-open", "no-successful-evaluation") if human_refusal else None


class HumanAcceptanceContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.template = read(TEMPLATE)
        cls.orchestrator = read(ORCHESTRATOR)
        cls.implementor = read(IMPLEMENTOR)
        cls.evaluator = read(EVALUATOR)
        cls.learner = read(LEARNER)

    def test_template_has_required_identity_pause_and_unresolved_item_fields(self):
        require_phrases(
            self,
            self.template,
            (
                "Canonical ticket ID:",
                "Originating run ID:",
                "Pause kind:",
                "Relevant implementation commit (or `none`):",
                "Criterion or decision:",
                "Evidence/context:",
                "Exact human observation or answer needed:",
                "Human response:",
                "Human disposition:",
                "Prior paused run ID (or `none`):",
                "Prior human-acceptance record path (or `none`):",
                "Prior human response and disposition (copy verbatim when continuing; otherwise blank):",
            ),
            "human-acceptance template",
        )
        self.assertRegex(self.template, r"(?m)^- Human response:\s*$")
        self.assertRegex(self.template, r"(?m)^- Human disposition:\s*$")
        self.assertRegex(
            self.template,
            r"(?m)^- Prior human response and disposition \(copy verbatim when continuing; otherwise blank\):\s*$",
        )
        self.assertIn("does not imply acceptance or choose an answer", self.template)

    def test_orchestrator_creates_and_stops_on_exact_current_run_pause(self):
        require_phrases(
            self,
            self.orchestrator,
            (
                "harness/runs/<run-id>/human-acceptance.md",
                "harness/templates/human-acceptance.md",
                "canonical ticket ID and originating run ID",
                "evidence/context and the exact human observation or answer needed",
                "Leave the human response and disposition fields blank",
                "Record the artifact path and precise pause reason in the run log",
                "set the ticket row to `awaiting-human`",
                "stop Implementor/Evaluator dispatch until an authorized human response",
                "Do not create a human-acceptance record for a preflight stop, ordinary revision, actionable implementation defect, or non-blocking follow-up.",
                "must not supply or infer the human's response",
            ),
            "Orchestrator contract",
        )

    def test_implementor_and_evaluator_separate_human_gaps_from_code_defects(self):
        require_phrases(
            self,
            self.implementor,
            (
                "identify the exact criterion or decision, evidence/context, and exact human observation or answer needed",
                "Do not choose an option, infer an answer, imply acceptance",
                "Distinguish such a human-only blocker from an actionable code defect",
            ),
            "Implementor contract",
        )
        require_phrases(
            self,
            self.evaluator,
            (
                "Distinguish an actionable implementation defect",
                "human-only acceptance check or required decision",
                "recommend `awaiting-human`",
                "Return a verdict: pass, revise, or `awaiting-human`.",
                "precise human observation or answer needed",
                "You do not accept on a human's behalf",
                "rather than inventing an answer",
            ),
            "Evaluator contract",
        )

    def test_learner_reads_earlier_pause_and_does_not_resolve_human_input(self):
        require_phrases(
            self,
            self.learner,
            (
                "For a continuation, inspect and read the human-acceptance record from every earlier paused leg",
                "including each human's response and disposition",
                "do not resolve, edit, or substitute for the human decision",
                "do not treat a missing response as acceptance",
            ),
            "Learner contract",
        )

    def test_pause_fixtures_keep_preflight_revision_defect_and_followup_distinct(self):
        policy = self.orchestrator
        require_phrases(
            self,
            policy,
            (
                "preflight stop, ordinary revision, actionable implementation defect, or non-blocking follow-up",
                "Send actionable defects through the ordinary revision loop",
                "required human-exercisable acceptance check or decision blocks continuation",
            ),
            "pause/revision policy",
        )
        fixtures = {
            "preflight stop": ("no-record", "unchanged", "no-dispatch"),
            "ordinary revision": (
                "no-record",
                "in-progress",
                "implementor-revision",
            ),
            "actionable implementation defect": (
                "no-record",
                "in-progress",
                "implementor-revision",
            ),
            "non-blocking follow-up": ("no-record", "unchanged", "continue"),
            "human-exercisable acceptance check": (
                "record",
                "awaiting-human",
                "stop-dispatch",
            ),
            "unresolved required decision": (
                "record",
                "awaiting-human",
                "stop-dispatch",
            ),
        }
        for kind, expected in fixtures.items():
            with self.subTest(pause_kind=kind):
                self.assertEqual(expected, expected_pause_outcome(kind))

    def test_unresolved_decision_pauses_before_every_implementor_dispatch(self):
        require_phrases(
            self,
            self.orchestrator,
            (
                "Before every Implementor dispatch, inspect the latest handoff and Evaluator result, if present, for an unresolved product or policy decision or a required lifecycle change the ticket does not authorize.",
                "If a proposed fix would choose policy or make an unauthorized lifecycle change, pause for a documented human decision instead of dispatching it",
                "stop Implementor/Evaluator dispatch until an authorized human response permits continuation",
            ),
            "pre-dispatch decision gate",
        )
        self.assertFalse(
            continuation_authorized(
                "decision-bearing",
                b"record",
                b"record",
                human_response=False,
                record_authorizes=False,
                decision_mapped=False,
            )
        )
        self.assertFalse(
            continuation_authorized(
                "verification-only",
                b"record",
                b"record",
                human_response=False,
                record_authorizes=False,
                decision_mapped=False,
            )
        )
        self.assertFalse(implementor_dispatch_allowed(True, False))
        self.assertTrue(implementor_dispatch_allowed(True, True))
        self.assertTrue(implementor_dispatch_allowed(False, False))

    def test_continuation_links_prior_run_and_preserves_prior_response(self):
        prior_response = (
            b"Human response: observed condition A.\n"
            b"Human disposition: accepted for continuation.\n"
        )
        with tempfile.TemporaryDirectory(prefix="human-acceptance-fixture-") as temp:
            prior_path = Path(temp) / "paused-run" / "human-acceptance.md"
            prior_path.parent.mkdir()
            prior_path.write_bytes(prior_response)
            before = prior_path.read_bytes()
            next_record = (
                b"Prior paused run ID: paused-run\n"
                + f"Prior human-acceptance record path: {prior_path}\n".encode()
                + b"Prior human response and disposition (copy verbatim when continuing; otherwise blank):\n"
                + prior_response
            )
            after = prior_path.read_bytes()
            self.assertTrue(
                validate_continuation(prior_path, before, after, next_record)
            )

            lost_response = next_record.replace(prior_response, b"")
            self.assertFalse(
                validate_continuation(prior_path, before, after, lost_response)
            )
            self.assertFalse(
                validate_continuation(
                    prior_path,
                    before,
                    prior_response.replace(b"condition A", b"condition B"),
                    next_record,
                )
            )
            self.assertFalse(
                validate_continuation(
                    prior_path,
                    before,
                    after,
                    next_record.replace(str(prior_path).encode(), b"missing-record"),
                )
            )

        require_phrases(
            self,
            self.orchestrator,
            (
                "read the prior run's human-acceptance record and preserve it",
                "Link the prior paused run from the new run's human-acceptance record",
                "Do not silently drop, overwrite, reinterpret",
            ),
            "Orchestrator continuation contract",
        )

    def test_completed_human_record_is_reconciled_and_never_rewritten(self):
        prior_response = b"Human response: choose option B.\nHuman disposition: authorized.\n"
        with tempfile.TemporaryDirectory(prefix="human-record-reconcile-") as temp:
            prior_path = Path(temp) / "paused-run" / "human-acceptance.md"
            prior_path.parent.mkdir()
            prior_path.write_bytes(prior_response)
            before = prior_path.read_bytes()
            continuation = (
                b"prior record reconciled\n"
                + prior_response
                + b"prior record link: "
                + str(prior_path).encode()
            )
            after = prior_path.read_bytes()
            self.assertTrue(
                validate_continuation(prior_path, before, after, continuation)
            )
            prior_path.write_bytes(prior_response.replace(b"option B", b"option A"))
            self.assertFalse(
                validate_continuation(
                    prior_path, before, prior_path.read_bytes(), continuation
                )
            )

        require_phrases(
            self,
            self.orchestrator,
            (
                "On any continuation request, first reconcile the existing human-acceptance record and preserve it unchanged.",
                "A bare request is not an answer.",
                "Apply an authorized decision to the ticket only through the defined amendment workflow",
                "record the decision's mapping to affected requirements",
            ),
            "human record reconciliation",
        )

    def test_decision_bearing_and_verification_only_continuations_are_distinct(self):
        before = b"completed human record"
        self.assertTrue(
            continuation_authorized(
                "decision-bearing",
                before,
                before,
                human_response=True,
                record_authorizes=True,
                decision_mapped=True,
            )
        )
        self.assertTrue(
            continuation_authorized(
                "verification-only",
                before,
                before,
                human_response=True,
                record_authorizes=True,
                decision_mapped=False,
            )
        )
        self.assertFalse(
            continuation_authorized(
                "decision-bearing",
                before,
                before,
                human_response=True,
                record_authorizes=False,
                decision_mapped=True,
            )
        )
        self.assertFalse(
            continuation_authorized(
                "verification-only",
                before,
                b"changed record",
                human_response=True,
                record_authorizes=True,
                decision_mapped=False,
            )
        )
        require_phrases(
            self,
            self.orchestrator,
            (
                "Distinguish decision-bearing continuations from verification-only continuations.",
                "For verification-only continuations, first reconcile the completed human-acceptance record and preserve it unchanged.",
                "do not dispatch an Implementor unless that Evaluator identifies an actionable defect",
                "Require all ticket-designated standard checks to be re-executed before a pass",
            ),
            "continuation type handling",
        )

    def test_actionable_defects_human_gaps_and_terminal_refusal_remain_distinct(self):
        self.assertEqual(
            ("no-record", "in-progress", "implementor-revision"),
            expected_pause_outcome("actionable implementation defect"),
        )
        self.assertEqual(
            ("record", "awaiting-human", "stop-dispatch"),
            expected_pause_outcome("unresolved required decision"),
        )
        self.assertEqual(
            ("no-record", "unchanged", "continue"),
            expected_pause_outcome("non-blocking follow-up"),
        )
        self.assertEqual(
            ("failed", "ticket-open", "no-successful-evaluation"),
            terminal_disposition(human_refusal=True),
        )
        self.assertIsNone(terminal_disposition(human_refusal=False))
        for clause in (
            "This limit does not turn an unresolved human verification pause into terminal failure.",
            "Human pauses and non-terminal stops retain their distinct awaiting-human/in-progress dispositions; they are not automatically terminal failures.",
        ):
            self.assertEqual(self.orchestrator.count(clause), 1)
            with self.assertRaises(AssertionError):
                self.assertIn(clause, self.orchestrator.replace(clause, "", 1))
        require_phrases(
            self,
            self.orchestrator,
            (
                "Human refusal or explicit stop follows the existing terminal-failure disposition",
                "an unresolved verification pause is not failed only because revise cycles were exhausted.",
                "Send actionable defects through the ordinary revision loop",
                "Do not block acceptance for a non-blocking follow-up.",
            ),
            "human, defect, and terminal outcome separation",
        )


if __name__ == "__main__":
    unittest.main(verbosity=2)
