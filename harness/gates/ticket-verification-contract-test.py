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


def test_existing_ticket_resolution_covers_grouped_tables_and_both_folders():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "search all supported grouped plan tables for its unique row",
        "resolve the linked specification in either the open or completed "
        "ticket folder",
        "If no plan row exists, check both folders for a unique matching "
        "specification",
        "stop if it is missing or ambiguous",
        "Treat the plan as an index, not as a source of requirements.",
        "never guess from a title or numeric suffix",
    ):
        require(role, phrase, "Ticket Author grouped/open/done resolution")
    reject(
        role,
        "Use the plan row as the ticket's source of requirements",
        "Ticket Author plan-index boundary",
    )


def test_source_inspection_is_relevant_and_respects_protected_files():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "Limit source reading to relevant specifications, guidelines, nearby "
        "tickets, and source needed to establish current behavior or affected "
        "surfaces",
        "do not conduct a broad code review or alter application code",
        "Follow repository-wide exclusions in `CLAUDE.md`",
        "protected-file rule for `bugs-and-ideas.md`",
        "do not inspect it, derive tasks from it, or edit it unless an explicit "
        "owner instruction names and authorizes that operation",
    ):
        require(role, phrase, "Ticket Author relevant-source/protected-file rule")
    reject(
        role,
        "Inspect `bugs-and-ideas.md` for additional ticket ideas",
        "Ticket Author protected-file counterexample",
    )


def test_full_sha_is_immediate_complete_and_bound_to_citations_and_report():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "capture the complete output of `git rev-parse HEAD`",
        "immediately before drafting the ticket",
        "put that full revision SHA and the complete citations together in its "
        "`Source:` note",
        "Keep the SHA and every line citation together in that same "
        "`Source:` note",
        "Do not abbreviate the SHA or use a later or run-start SHA.",
        "Do not retrofit revision metadata into an existing ticket.",
        "and the full captured pre-authoring SHA",
    ):
        require(role, phrase, "Ticket Author full-SHA provenance")
    reject(
        role,
        "A short SHA is sufficient for a new ticket",
        "Ticket Author SHA counterexample",
    )


def test_generated_validation_guidance_separates_runtime_and_declarations():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "Separate preservation of runtime validation behavior from preservation "
        "of annotation declarations.",
        "Inspect the affected annotations and current generated schema",
        "Specify bounded generated outcomes and runtime-preservation tests",
        "permitting behavior-equivalent annotation adjustments unless the owner "
        "explicitly requires declaration identity",
        "request clarification",
        "do not prescribe global generator changes or broaden validation policy",
    ):
        require(role, phrase, "Ticket Author generated-validation constraint")
    reject(
        role,
        "require declaration identity for every generated validation ticket",
        "Ticket Author generated-validation overreach control",
    )
    reject(
        role,
        "prescribe a global generator change",
        "Ticket Author generator-scope control",
    )


def test_framework_error_guidance_requires_dispatch_evidence_only_when_relevant():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "originates before controller handling",
        "inspect configured error dispatch and the security flow",
        "Distinguish nominal framework status, observed response, and desired "
        "behavior.",
        "only when unresolved dispatch behavior determines the ticket's scope",
        "do not require live probes for unrelated API tickets",
    ):
        require(role, phrase, "Ticket Author framework/container API errors")
    reject(
        role,
        "Require live probes for all API tickets.",
        "Ticket Author unrelated API probe control",
    )
    reject(
        role,
        "Freeze runtime scope based only on nominal framework status.",
        "Ticket Author nominal-status control",
    )


def test_ticket_owned_index_guidance_preserves_lifecycle_transitions():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "Distinguish authoring-time setup facts from implementation and "
        "evaluation requirements.",
        "initial `to-do` status as a historical prerequisite, not a required "
        "final status",
        "preserve other rows independently while allowing normal lifecycle "
        "transitions",
        "must not depend on a source ticket's transient status unless that "
        "status is a genuine prerequisite",
    ):
        require(role, phrase, "Ticket Author ticket-owned index/workflow changes")
    reject(
        role,
        "Every ticket-owned row must end in `to-do`.",
        "Ticket Author lifecycle-status control",
    )
    reject(
        role,
        "A follow-up always depends on its source ticket's current status.",
        "Ticket Author transient-status control",
    )


def test_protected_bytes_and_formatter_conflicts_have_bounded_resolution():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "bounded, read-only formatter comparison against the inspected baseline",
        "which protected bytes must remain unchanged",
        "require formatting of editable content",
        "remaining differences are confined to protected baseline regions",
        "obtain authorization to change that constraint instead of adding a "
        "broad formatter exemption",
    ):
        require(role, phrase, "Ticket Author protected-byte formatting")
    reject(
        role,
        "Add a broad formatter exemption for protected content.",
        "Ticket Author formatter-exemption control",
    )
    reject(
        role,
        "Allow formatting to change protected baseline bytes.",
        "Ticket Author protected-byte control",
    )


def test_api_matrices_and_documentation_test_proof_are_source_grounded():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "Ground each route/status condition in controller binding, "
        "authorization, service/domain failure, and exception mapping",
        "include configured downstream dispatch for infrastructure errors",
        "A shared exception handler alone does not establish that a route can "
        "trigger an error.",
        "Inspect test setup and assertions, and distinguish source facts from "
        "facts those tests establish.",
        "reconcile the conflict through an authorized bounded test scope or an "
        "explicit source-inspection policy and separate follow-up",
        "do not silently waive the proof",
    ):
        require(role, phrase, "Ticket Author API/docs evidence grounding")
    reject(
        role,
        "A shared exception handler proves a route can trigger an error.",
        "Ticket Author API error-source control",
    )
    reject(
        role,
        "A cited test name alone establishes the required behavior.",
        "Ticket Author documentation test-proof control",
    )


def test_rejected_boundaries_have_named_counterexamples_and_separate_configs():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "Name a durable regression scenario for each rejected case and a "
        "representative allowed or out-of-scope case",
        "exercise configurations separately when behavior can differ",
        "Do not infer proof from test names.",
    ):
        require(role, phrase, "Ticket Author explicit boundary regression")
    reject(
        role,
        "A rejected case alone proves the allowed case.",
        "Ticket Author allowed-counterexample control",
    )


def test_environment_bug_guidance_separates_recovery_diagnostics_and_exploration():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "observable recovery required by the ticket",
        "diagnostic evidence needed to select and validate a fix",
        "optional exploration with explicit triggers and stopping conditions",
        "a verified defect, durable regression, and recovery suffice when "
        "historical origin remains unknown",
        "require exhaustive origin reconstruction only when requested",
        "Preserve baseline data and privacy protections.",
    ):
        require(role, phrase, "Ticket Author environment-specific bugs")
    reject(
        role,
        "Always reconstruct the historical origin before verifying recovery.",
        "Ticket Author environment-origin overreach control",
    )


def test_ui_automation_covers_reachable_setup_and_async_selector_states():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "specify reachable route and setup sequences, dependent requests, "
        "fixture prerequisites, and recovery",
        "avoid circular setup and unrelated expected failures",
        "a completed and enabled control with exactly one option matching "
        "expected identity/context",
        "cover not-ready, missing, and ambiguous options",
        "diagnosis against actual responses rather than internal-value "
        "bypasses or arbitrary delays",
    ):
        require(role, phrase, "Ticket Author UI route/async states")
    reject(
        role,
        "Use arbitrary delays to handle asynchronous selector options.",
        "Ticket Author asynchronous-delay control",
    )
    reject(
        role,
        "Set internal control values to bypass the visible option list.",
        "Ticket Author internal-value bypass control",
    )


def test_scope_gate_and_tooling_fixture_guidance_are_exact_and_proven():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "Verify representative allowed and denied synthetic paths against the "
        "current gate",
        "specify an exact, authorized gate correction or bounded alternative",
        "require a minimal update only when documented capability, invocation, "
        "prerequisites, or setup changes",
        "inspect affected test assertions and guides",
        "require a durable test of the supported opt-in setup and persisted "
        "state",
    ):
        require(role, phrase, "Ticket Author gate/tooling/fixture guidance")
    reject(
        role,
        "Broaden scope-gate allowances to admit prohibited paths.",
        "Ticket Author scope-gate overreach control",
    )
    reject(
        role,
        "Always update developer tooling guidance for every tooling ticket.",
        "Ticket Author unnecessary tooling-doc control",
    )


def test_dispatch_guidance_does_not_expand_permissions():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "Inspect caller and target frontmatter, permissions, and tool "
        "restrictions.",
        "Surface permission conflicts or prohibited metadata changes for "
        "clarification",
        "never silently expand permissions",
    ):
        require(role, phrase, "Ticket Author inter-agent permission boundary")
    reject(
        role,
        "Expand target agent permissions to make dispatch work.",
        "Ticket Author dispatch-permission control",
    )


def test_acceptance_mapping_and_final_completeness_are_not_waived():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "Do not waive a check that is applicable and required",
        "rather than silently dropping the check",
        "check for leftover placeholders, contradictions, ungrounded "
        "assumptions, and whitespace errors",
        "Verify every required deliverable against the exact-path scope gate",
        "declare each needed exact allowance",
        "Review the complete acceptance list against Mechanical checks",
        "no criterion, failure, fallback, boundary, or authorization constraint "
        "is unmapped",
        "describe fallback behavior for each manual check",
        "Static contract tests and direct role review are not evidence of live "
        "agent compliance",
    ):
        require(role, phrase, "Ticket Author final completeness and non-waiver")
    reject(
        role,
        "If a check is difficult, omit it from acceptance",
        "Ticket Author required-check counterexample",
    )


def test_unrelated_tickets_do_not_inherit_specialized_api_or_ui_checks():
    role = read("harness/roles/ticket-author.md")
    require(
        role,
        "A ticket that neither touches API behavior nor relies on a response "
        "matrix does not require API route/status analysis",
        "Ticket Author unrelated API counterexample",
    )
    require(
        role,
        "a ticket with no affected UI workflow does not require browser "
        "automation",
        "Ticket Author unrelated UI counterexample",
    )
    reject(
        role,
        "Every ticket must include API route matrices and browser automation",
        "Ticket Author non-conditional specialized checks",
    )


def test_agent_t23_t24_lesson_scenario_policy_and_runtime_contracts_remain():
    role = read("harness/roles/ticket-author.md")
    for phrase in (
        "use the exact lesson and proposal as the source request",
        "Never imply that ticket creation or a done plan row proves application.",
        "Map every behavioral acceptance criterion and each explicit failure, "
        "fallback, boundary, or authorization constraint to a named durable "
        "automated scenario with an observable assertion.",
        "If a test requirement is ambiguous or conflicts with the ticket's "
        "planned verification, surface the specific requirement and conflict "
        "for human clarification",
        "Do not use this rule to waive behavior-facing automated or runtime "
        "tests",
        "Static contract assertions do not establish runtime agent behavior.",
    ):
        require(role, phrase, "Agent-T23/T24 contract preservation")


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
        test_existing_ticket_resolution_covers_grouped_tables_and_both_folders,
        test_source_inspection_is_relevant_and_respects_protected_files,
        test_full_sha_is_immediate_complete_and_bound_to_citations_and_report,
        test_generated_validation_guidance_separates_runtime_and_declarations,
        test_framework_error_guidance_requires_dispatch_evidence_only_when_relevant,
        test_ticket_owned_index_guidance_preserves_lifecycle_transitions,
        test_protected_bytes_and_formatter_conflicts_have_bounded_resolution,
        test_api_matrices_and_documentation_test_proof_are_source_grounded,
        test_rejected_boundaries_have_named_counterexamples_and_separate_configs,
        test_environment_bug_guidance_separates_recovery_diagnostics_and_exploration,
        test_ui_automation_covers_reachable_setup_and_async_selector_states,
        test_scope_gate_and_tooling_fixture_guidance_are_exact_and_proven,
        test_dispatch_guidance_does_not_expand_permissions,
        test_acceptance_mapping_and_final_completeness_are_not_waived,
        test_unrelated_tickets_do_not_inherit_specialized_api_or_ui_checks,
        test_agent_t23_t24_lesson_scenario_policy_and_runtime_contracts_remain,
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
