#!/usr/bin/env python3
"""Static regressions for Ticket Author verification-contract guidance."""

from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def read(relative_path):
    return (ROOT / relative_path).read_text(encoding="utf-8")


def require(text, phrase, context):
    if phrase not in text:
        raise AssertionError(f"{context}: missing required text: {phrase!r}")


def test_verification_plan_checks_both_contracts_before_finalization():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "Before finalizing a ticket, check each proposed verification plan "
        "against the current Evaluator contract as well as the assigned "
        "Implementor's documented role and workflow tool context.",
        "Ticket Author verification contract",
    )
    require(
        role,
        "Check that every required verification action is feasible for the "
        "assigned Implementor",
        "Ticket Author capability review",
    )


def test_ambiguous_or_conflicting_test_requirement_needs_human_clarification():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "If a test requirement is ambiguous or conflicts with the ticket's "
        "planned verification, surface the specific requirement and conflict "
        "for human clarification instead of silently waiving it or claiming a "
        "check passed.",
        "Ticket Author conflict handling",
    )


def test_required_feasible_tests_name_exact_path_and_scope_declarations():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "When a durable test is required and feasible, specify its exact "
        "repository path and any necessary exact scope-gate declarations",
        "Ticket Author durable-test path guidance",
    )
    require(
        role,
        "this path guidance does not require inventing a test deliverable when "
        "none is required",
        "Ticket Author no-test scope protection",
    )
    require(
        role,
        "Do not use this rule to waive behavior-facing automated or runtime "
        "tests for executable behavior changes when those tests can be run by "
        "the assigned role.",
        "Ticket Author preservation of behavior-facing tests",
    )


def test_unavailable_runtime_dispatch_is_not_claimed_as_compliance():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "when runtime dispatch is unavailable, make direct source/contract "
        "review the acceptance evidence and explicitly state that runtime "
        "behavior was not tested",
        "Ticket Author honest runtime-evidence guidance",
    )


def main():
    tests = (
        test_verification_plan_checks_both_contracts_before_finalization,
        test_ambiguous_or_conflicting_test_requirement_needs_human_clarification,
        test_required_feasible_tests_name_exact_path_and_scope_declarations,
        test_unavailable_runtime_dispatch_is_not_claimed_as_compliance,
    )
    for test in tests:
        test()
        print(f"PASS: {test.__name__}")
    print(
        f"OK: {len(tests)} static Ticket Author contract tests "
        "(does not prove agent runtime compliance)"
    )


if __name__ == "__main__":
    main()
