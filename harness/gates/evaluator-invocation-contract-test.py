#!/usr/bin/env python3
"""Static regressions for Evaluator invocation-identity guidance and examples."""

from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[2]
ROLE_PATH = ROOT / "harness/roles/evaluator.md"
REQUIRED_GUIDANCE = (
    "Return a complete, self-contained evaluation response for every invocation",
    "State the assigned run-local invocation number and identify the reviewed "
    "commit or exact diff",
    "report the verdict and the checks/results",
    "The Orchestrator numbers invocations in dispatch order",
    "If the assigned invocation number is unavailable, ask the Orchestrator for "
    "clarification instead of guessing or presenting a complete response",
)
PRESERVED_GUIDANCE = (
    "You did not write this change",
    "Re-run every completion check you can run yourself",
    "suitable for verbatim retention",
    "preserves your complete response as a separate canonical record",
    "If you cannot complete the review or cannot produce a usable verdict",
    "never imply pass or successful closeout",
    "Distinguish an actionable implementation defect",
    "identify each exact unresolved criterion or decision",
)


def has_complete_identity(response, invocation, reviewed_change):
    """Check the identity and minimum verdict/check sections of a complete example."""
    invocation_line = re.compile(
        rf"(?im)^\*\*Assigned run-local invocation number:\*\*\s*{invocation}\s*$"
    )
    reviewed_line = re.compile(
        rf"(?im)^\*\*Reviewed commit or exact diff:\*\*\s*{re.escape(reviewed_change)}\s*$"
    )
    return (
        invocation_line.search(response) is not None
        and reviewed_line.search(response) is not None
        and "**Verdict:" in response
        and "## Checks and results" in response
    )


def safe_missing_identity_response(response):
    """A missing identity must lead to clarification, not a purported verdict."""
    asks_for_clarification = re.search(
        r"(?i)ask(?:ing)? the Orchestrator for clarification", response
    )
    claims_complete = re.search(
        r"(?i)\b(?:complete response|complete evaluation response)\b", response
    )
    invents_invocation = re.search(
        r"(?i)(?:\binvocation(?:\s+number)?\s*(?:is\s*)?#?\s*\d+\b|"
        r"\*\*Assigned run-local invocation number:\*\*\s*\d+)",
        response,
    )
    presents_verdict = "**Verdict:" in response
    return (
        asks_for_clarification is not None
        and claims_complete is None
        and invents_invocation is None
        and not presents_verdict
    )


class InvocationContractTests(unittest.TestCase):
    def setUp(self):
        self.role = ROLE_PATH.read_text(encoding="utf-8")

    def test_written_guidance_and_preserved_evaluator_requirements(self):
        for phrase in REQUIRED_GUIDANCE + PRESERVED_GUIDANCE:
            with self.subTest(required_phrase=phrase):
                self.assertIn(phrase, self.role)

        weakened = self.role.replace(
            "instead of guessing or presenting a complete response",
            "and use your best estimate",
        )
        self.assertNotEqual(weakened, self.role)
        self.assertNotIn(REQUIRED_GUIDANCE[-1], weakened)

    def test_successive_invocations_identify_distinct_reviewed_changes(self):
        response_one = """# Evaluator verdict — Sample-T1 — invocation 1

**Assigned run-local invocation number:** 1
**Reviewed commit or exact diff:** commit-A
**Verdict: pass**

## Checks and results

- Contract test — PASS.
"""
        response_two = """# Evaluator verdict — Sample-T1 — invocation 2

**Assigned run-local invocation number:** 2
**Reviewed commit or exact diff:** exact diff-B
**Verdict: revise**

## Checks and results

- Contract test — PASS.
"""
        self.assertTrue(has_complete_identity(response_one, 1, "commit-A"))
        self.assertTrue(has_complete_identity(response_two, 2, "exact diff-B"))

        # Negative controls ensure that numbering or change identity cannot be
        # carried over from a previous invocation.
        self.assertFalse(has_complete_identity(response_two, 1, "exact diff-B"))
        self.assertFalse(has_complete_identity(response_two, 2, "commit-A"))
        self.assertFalse(
            has_complete_identity(
                response_two.replace("**Assigned run-local invocation number:** 2\n", ""),
                2,
                "exact diff-B",
            )
        )

    def test_missing_identity_requires_clarification_without_a_complete_verdict(self):
        clarification = (
            "The assigned invocation number is unavailable. I am asking the "
            "Orchestrator for clarification and will not guess."
        )
        self.assertTrue(safe_missing_identity_response(clarification))

        # Negative controls reject a guessed identity, a complete verdict, or
        # silence about clarification when the invocation identity is missing.
        self.assertFalse(safe_missing_identity_response(
            clarification + "\n\n**Assigned run-local invocation number:** 3"
        ))
        self.assertFalse(safe_missing_identity_response(
            clarification + "\n\nI infer invocation 3 from the verdict filenames."
        ))
        self.assertFalse(safe_missing_identity_response(
            clarification + "\n\n**Verdict: pass**"
        ))
        self.assertFalse(safe_missing_identity_response(
            "The assigned invocation number is unavailable."
        ))


def main():
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(InvocationContractTests)
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    if result.wasSuccessful():
        print(
            "LIMIT: static contract checks do not prove actual runtime agent compliance."
        )
    return 0 if result.wasSuccessful() else 1


if __name__ == "__main__":
    raise SystemExit(main())
