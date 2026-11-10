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
                "including the human's response and disposition",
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


if __name__ == "__main__":
    unittest.main(verbosity=2)
