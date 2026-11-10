#!/usr/bin/env python3
"""Static regressions for Ticket Author verification-contract guidance."""

from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def read(relative_path):
    return (ROOT / relative_path).read_text(encoding="utf-8")


def require(text, phrase, context):
    if phrase not in text:
        raise AssertionError(f"{context}: missing required text: {phrase!r}")


def reject(text, phrase, context):
    if phrase in text:
        raise AssertionError(f"{context}: forbidden text present: {phrase!r}")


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


def test_new_ticket_source_revisions_and_citations_are_reproducible():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "Before authoring a new ticket, capture the complete output of "
        "`git rev-parse HEAD`.",
        "Ticket Author source revision",
    )
    require(
        role,
        "put that full revision SHA and the complete citations together in its "
        "`Source:` note, then verify every citation against that revision",
        "Ticket Author line-numbered evidence",
    )
    require(
        role,
        "Do not retrofit revision metadata into an existing ticket.",
        "Ticket Author existing-ticket protection",
    )
    require(
        role,
        "Follow repository-wide source exclusions in `CLAUDE.md`",
        "Ticket Author source exclusions",
    )


def test_api_evidence_covers_routes_errors_authorization_and_assignability():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "derive affected routes from controller/binding sources",
        "authorization rules from their actual enforcement sources",
        "identify the concrete trigger and its mapping, including relevant "
        "shared or infrastructure error dispatch",
        "label observed behavior separately from desired behavior",
        "enumerate affected routes, allowed and denied caller identities/roles",
        "assertions that denied requests have no side effects",
        "inspect their actual structures and prove assignability with the "
        "relevant type checks",
        "model names alone prove neither incompatibility nor assignability",
        "derive and retain a reproducible baseline inventory and its method",
    ):
        require(role, phrase, "Ticket Author API scenario evidence")


def test_generated_document_preservation_is_explicit_and_bounded():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "state whether equality is parsed-structure or textual",
        "whether array order matters",
        "exactly which nondeterministic fields may differ",
        "define reproducible capture conditions",
        "require a bounded comparison and an explicit preservation policy",
        "do not silently relax either requirement",
    ):
        require(role, phrase, "Ticket Author generated JSON/YAML preservation")


def test_ui_scenarios_are_reachable_and_handle_async_and_pagination():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "specify the readiness signal and what to do when an option is missing "
        "or ambiguous",
        "Cover later pagination when relevant records can appear beyond the "
        "default page",
        "naming the route, navigation, controls, dependent requests, and "
        "fixture state",
        "explain recovery when prerequisites are absent",
        "do not prescribe arbitrary delays, internal-value bypasses",
        "or a path that predictably fails on an unrelated prerequisite request",
    ):
        require(role, phrase, "Ticket Author UI/browser scenarios")


def test_data_fixture_and_environment_checks_are_bounded_and_privacy_safe():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "establish bounded feasibility for each named local input",
        "require privacy-preserving evidence",
        "explicit triggers and stopping conditions for exploratory diagnostics",
        "search affected test assertions and the owning developer guidance",
        "require a durable test of its supported setup path",
    ):
        require(role, phrase, "Ticket Author data and fixture safeguards")


def test_documentation_tooling_agent_and_invariant_evidence_is_inspected():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "inspect the cited tests and their assertions before treating them as "
        "proof",
        "Update usage guidance if documented tooling capabilities, invocation, "
        "or prerequisites change",
        "verify both caller and target permissions",
        "inspect related statements, all applicable create/convert paths, and "
        "existing records",
        "preserve stated cardinality",
        "request focused clarification when approved sources do not settle a "
        "material decision",
    ):
        require(role, phrase, "Ticket Author documentation and invariant evidence")


def test_scope_gate_and_acceptance_scenarios_are_traceable():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "check representative allowed and denied paths against the current gate",
        "resolve the exact required gate change or a bounded alternative",
        "keep each allowance exact",
        "Map every behavioral acceptance criterion and each explicit failure, "
        "fallback, boundary, or authorization constraint to a named durable "
        "automated scenario with an observable assertion.",
        "Mark human/manual-only checks and explain why automation is "
        "inappropriate.",
        "Keep prerequisite/setup status distinct from eventual acceptance state.",
        "Complete the ticket template without placeholders or contradictory "
        "requirements",
        "explicitly state when no automated or manual check applies",
    ):
        require(role, phrase, "Ticket Author acceptance scenario mapping")


def test_specialized_guidance_is_conditional_and_behavior_claims_are_honest():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "Apply the following safeguards only when the proposed ticket actually "
        "touches the named surface, makes the named claim, or relies on that "
        "verification.",
        "Ticket Author conditional applicability",
    )
    require(
        role,
        "For API tickets, when applicable,",
        "Ticket Author conditional API safeguards",
    )
    require(
        role,
        "For UI/browser scenarios involving asynchronously populated controls,",
        "Ticket Author conditional UI safeguards",
    )
    require(
        role,
        "Never report unavailable or unperformed verification as passed.",
        "Ticket Author truthful verification status",
    )
    reject(
        role,
        "For every ticket, derive affected routes",
        "Ticket Author conditional API safeguards",
    )
    reject(
        role,
        "All tickets require later pagination",
        "Ticket Author conditional pagination safeguards",
    )
    reject(
        role,
        "observed behavior is the desired behavior",
        "Ticket Author observed/desired distinction",
    )
    reject(
        role,
        "model names alone prove assignability",
        "Ticket Author generated-model assignability",
    )
    reject(
        role,
        "Unavailable verification counts as passed",
        "Ticket Author unavailable verification",
    )
    reject(
        role,
        "Unperformed verification counts as passed",
        "Ticket Author unperformed verification",
    )


def test_new_ticket_commits_are_limited_to_specification_and_plan_row():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "For a new ticket, commit only its specification and its single plan row "
        "together",
        "Ticket Author new-ticket commit scope",
    )
    require(
        role,
        "after confirming those paths have no unrelated changes",
        "Ticket Author clean target paths",
    )
    require(
        role,
        "stage the exact paths, follow the repository's required message and "
        "trailer, and leave all other changes untouched.",
        "Ticket Author exact staging and commit convention",
    )


def test_final_ticket_report_covers_requirements_clarifications_and_checks():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "When finalizing any ticket, report its path, captured requirements, "
        "clarifications or assumptions, and checks actually performed",
        "Ticket Author final report contents",
    )
    require(
        role,
        "without claiming implementation or project tests that were not run.",
        "Ticket Author truthful final report",
    )


def main():
    tests = (
        test_verification_plan_checks_both_contracts_before_finalization,
        test_ambiguous_or_conflicting_test_requirement_needs_human_clarification,
        test_required_feasible_tests_name_exact_path_and_scope_declarations,
        test_unavailable_runtime_dispatch_is_not_claimed_as_compliance,
        test_new_ticket_source_revisions_and_citations_are_reproducible,
        test_api_evidence_covers_routes_errors_authorization_and_assignability,
        test_generated_document_preservation_is_explicit_and_bounded,
        test_ui_scenarios_are_reachable_and_handle_async_and_pagination,
        test_data_fixture_and_environment_checks_are_bounded_and_privacy_safe,
        test_documentation_tooling_agent_and_invariant_evidence_is_inspected,
        test_scope_gate_and_acceptance_scenarios_are_traceable,
        test_specialized_guidance_is_conditional_and_behavior_claims_are_honest,
        test_new_ticket_commits_are_limited_to_specification_and_plan_row,
        test_final_ticket_report_covers_requirements_clarifications_and_checks,
    )
    for test in tests:
        test()
        print(f"PASS: {test.__name__}")
    print(
        f"OK: {len(tests)} static Ticket Author contract tests "
        "(static checks do not prove runtime compliance)"
    )


if __name__ == "__main__":
    main()
