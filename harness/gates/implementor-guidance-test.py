#!/usr/bin/env python3
"""Static contract regressions for Implementor guidance-review instructions."""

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


def negative_control_rejects(text, forbidden, context):
    reject(text, forbidden, context)
    try:
        reject(text + "\n" + forbidden, forbidden, context)
    except AssertionError:
        return
    raise AssertionError(f"{context}: negative control accepted forbidden guidance")


def test_guidance_review_precedes_approach_selection():
    role = read("harness/roles/implementor.md")
    require(
        role,
        "Before choosing an implementation approach",
        "Implementor role",
    )
    require(
        role,
        "approved project specifications and development guidelines relevant "
        "to the ticket's changed surfaces",
        "Implementor role",
    )
    require(
        role,
        "check the proposed approach against their applicable requirements",
        "Implementor role",
    )
    require(
        role,
        "Use project guidance that points to the relevant documents to scope "
        "this review",
        "Implementor role",
    )
    require(
        role,
        "do not read unrelated specifications or guidelines just for completeness",
        "Implementor role",
    )


def test_ticket_resolution_classification_and_plan_row_ownership():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "Resolve the requested ID through its unique plan index row and matching supplied specification.",
        "`Agent-T<n>` is for agent roles, dispatch, gates, and other harness work; `Dev-T<n>` is for general developer documentation and tooling.",
        "Inspect the plan only as the status/index ledger",
        "The Orchestrator owns plan lifecycle status.",
        "every editable non-`Status` cell, and intended changes",
        "Require supplied committed-baseline and implementation-entry bytes",
        "If authorization or evidence is missing or inconsistent, stop and report a boundary conflict",
    ):
        require(role, phrase, "Implementor ticket/plan ownership contract")
    negative_control_rejects(
        role,
        "you may read the rest of the plan for context",
        "Implementor plan-index-only boundary",
    )
    negative_control_rejects(
        role,
        "edit `harness/plan.md` without ticket authorization",
        "Implementor plan-row authorization",
    )


def test_protected_file_and_unread_input_boundaries():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "Apply the repository's protected-file rule to `bugs-and-ideas.md`: do not inspect, derive tasks from, or edit it unless an explicit owner instruction names the file and authorizes the operation.",
        "When the ticket or owner requires a local file to remain unread, first inspect non-protected command definitions and input-selection rules.",
        "Establish and verify an isolated input context that excludes the protected file while retaining required check inputs and behavior.",
        "redaction alone does not establish non-reading",
    ):
        require(role, phrase, "Implementor protected-input contract")
    negative_control_rejects(
        role,
        "inspect `bugs-and-ideas.md` without explicit owner authorization",
        "Implementor protected-file boundary",
    )


def test_preimplementation_api_tool_and_specification_rules():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "check applicable API requirements for supported, non-deprecated APIs",
        "run its enforced deprecation diagnostics",
        "for frontend changes, run the declaration-resolved typecheck with its prescribed configuration",
        "Before long browser exploration or implementation, verify through supported discovery that an editing tool is actually available",
        "create the exact handoff artifact path supplied by the Orchestrator with a truthful in-progress note",
        "Do not assume tool availability or bypass restrictions with shell writes.",
        "Change `docs/SPEC.md`, `backend/SPEC.md`, or `frontend/SPEC.md` only when correctness requires the minimum change needed to match the ticket behavior",
        "Declare each such change in the handoff as `SPEC CHANGE:` with its file, change, and rationale",
    ):
        require(role, phrase, "Implementor preimplementation boundary")
    negative_control_rejects(
        role,
        "suppress diagnostic findings to obtain a pass",
        "Implementor diagnostic integrity",
    )


def test_out_of_scope_defects_and_uncertain_observations_are_distinguished():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "Distinguish a demonstrated out-of-scope defect from suspicion or an incidental fixture observation",
        "report the exact violated requirement and fixture/record context, leave it unchanged",
        "do not use `OUT OF SCOPE:` for unverified suspicion",
        "Retain uncertain observations with their limitation.",
    ):
        require(role, phrase, "Implementor out-of-scope reporting")


def test_scenario_specific_evidence_families_are_bounded():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "For API changes, regenerate and inspect required generated contracts or types from their authoritative sources without manual edits",
        "For UI message requirements, inspect relevant rendered text, shared components, visibility conditions, and resolved locale strings",
        "For keyboard checks, distinguish component events, actual browser input, and human/device-only observations",
        "For complete source-derived inventories or producer-to-consumer mappings, trace each producer, emitted variants, persisted resource/relationships where applicable, consumer mapping, and proving test.",
        "For required workflow prerequisites, record each distinct setup branch's provenance",
        "For ticket-required negative boundaries, identify the rejection predicate and isolate it from other sufficient rejection causes.",
        "For state-must-not-change claims, trace relevant direct and indirect writers",
        "For JSON response fields and membership assertions, validate node, presence, type, and exact property/member values",
        "For suite resource failures, record the exact command, failure site, effective worker heap, and concurrency",
        "For developer-guide changes, verify profile, fixture, and setup claims against their creating source",
        "do not infer new browser requirements, investigate unrelated fixtures, or turn a scenario-specific procedure into an audit",
    ):
        require(role, phrase, "Implementor bounded evidence guidance")
    negative_control_rejects(
        role,
        "apply every browser procedure to unrelated tickets",
        "Implementor scenario-proportional evidence",
    )


def test_named_source_parser_positive_fixture_contract():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "For parser or validator behavior whose acceptance depends on a named "
        "authoritative or historical source record",
        "at least one positive fixture preserving the complete relevant input "
        "record from that source",
        "including surrounding or trailing context that can affect parsing",
        "or a test that feeds the complete source record to the parser",
        "Retain source provenance in the fixture or test so a reviewer can "
        "verify the input against the named record.",
        "Synthetic, paraphrased, truncated, or fragment-only/near-match "
        "positives do not prove that the named source record is accepted.",
    ):
        require(role, phrase, "Named-source parser positive fixture contract")
    negative_control_rejects(
        role,
        "a matching fragment proves that the named source record is accepted",
        "Named-source parser positive-evidence standard",
    )
    negative_control_rejects(
        role,
        "a synthetic near-match proves that the named source record is accepted",
        "Named-source parser provenance standard",
    )


def test_named_source_parser_negative_controls_are_conditional():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "Require focused negative controls for relevant missing, conflicting, "
        "truncated, and wrong-record evidence",
        "only where each case applies to the parser's contract.",
        "Do not impose this source-fidelity requirement on unrelated tests "
        "whose behavior does not depend on a named source record.",
    ):
        require(role, phrase, "Named-source parser negative-control contract")
    negative_control_rejects(
        role,
        "all parser tests must use complete source records",
        "Named-source parser unrelated-test exclusion",
    )


def test_check_directories_and_dependency_preparation_are_safe():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "Run each ticket-required check from its specified module directory with its prescribed configuration",
        "an invocation from the wrong directory is not evidence, so rerun it correctly",
        "Inspect dependency-mutating startup targets before parallelizing checks",
        "serialize dependency preparation with consuming checks and probes",
        "Restore dependencies only after a missing-tool or missing-dependency failure.",
    ):
        require(role, phrase, "Implementor check invocation contract")
    negative_control_rejects(
        role,
        "parallelize dependency installation with consuming checks",
        "Implementor dependency serialization",
    )


def test_handoff_evidence_and_orchestrator_artifact_ownership():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "place supporting runtime artifacts produced during implementation",
        "`harness/runs/<run-id>/evidence/` directory",
        "Do not put canonical run records (run log, heartbeat, handoffs, evaluations, or changed-path manifests), implementation deliverables, or durable reusable tests there",
        "report back in the exact handoff path supplied by the Orchestrator",
        "Cite each supporting runtime artifact with an exact run-folder-relative link",
        "Before returning the handoff, run `java harness/gates/handoff-complete.java <handoff-note>`",
    ):
        require(role, phrase, "Implementor handoff/evidence ownership")
    for heading in (
        "## What was done",
        "## What was verified",
        "## What's uncertain",
    ):
        require(role, heading, "Implementor exact handoff headings")
    negative_control_rejects(
        role,
        "edit or commit Orchestrator-owned run records",
        "Implementor run-record ownership",
    )


def test_noop_requires_complete_verified_acceptance():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "a no-op/resolved handoff is allowed only if every criterion is verified",
        "all required checks pass",
        "the exact inspected HEAD SHA and criterion-by-criterion evidence are reported",
        "Do not create a redundant diff or commit",
        "missing tests or failed checks block a no-op.",
    ):
        require(role, phrase, "Implementor no-op conditions")
    negative_control_rejects(
        role,
        "report a no-op with missing tests or failed checks",
        "Implementor no-op evidence",
    )


def test_ambiguity_or_conflict_pauses_before_coding():
    role = read("harness/roles/implementor.md")
    for phrase in (
        "If an applicable rule is ambiguous or conflicts with the ticket",
        "pause before coding",
        "report the specific document and requirement",
        "how it is ambiguous or conflicts, and the decision or clarification needed",
        "Do not silently choose an approach",
    ):
        require(role, phrase, "Implementor ambiguity/conflict contract")


def test_bug_t7_is_grounded_in_backend_contract_guidance():
    project_guidance = read("CLAUDE.md")
    backend_spec = read("backend/SPEC.md")
    backend_guidelines = read("backend/DEV-GUIDELINES.md")
    bug_t7_lesson = read(
        "harness/archive/lessons/lesson-Bug-T7-20261109-0931.md"
    )

    require(
        project_guidance,
        "`backend/SPEC.md`",
        "project guidance backend specification pointer",
    )
    require(
        project_guidance,
        "`backend/DEV-GUIDELINES.md`",
        "project guidance backend development-guidelines pointer",
    )
    require(
        backend_spec,
        "Request, response, validation, and security annotations must describe "
        "the generated OpenAPI contract completely, including requiredness",
        "backend API specification contract rule",
    )
    require(
        backend_guidelines,
        "Controller, request, response, validation, and security annotations "
        "are the source for `contracts/openapi.yaml`",
        "backend OpenAPI development guideline",
    )
    bug_t7_approach = {
        "name": "schema-name-based OpenAPI customizer",
        "requiredness_source": "schema names",
    }
    require(
        bug_t7_lesson,
        bug_t7_approach["name"],
        "Bug-T7 rejected-approach fixture",
    )

    # Bug-T7's rejected schema-name customizer makes requiredness outside
    # annotations. The actual project rules above require annotation-driven
    # requiredness, so this candidate cannot satisfy the contract.
    requiredness_source = "backend annotations"
    if bug_t7_approach["requiredness_source"] == requiredness_source:
        raise AssertionError(
            "Bug-T7 schema-name customizer unexpectedly matches the required "
            "annotation-driven source"
        )


def main():
    tests = (
        test_guidance_review_precedes_approach_selection,
        test_ticket_resolution_classification_and_plan_row_ownership,
        test_protected_file_and_unread_input_boundaries,
        test_preimplementation_api_tool_and_specification_rules,
        test_out_of_scope_defects_and_uncertain_observations_are_distinguished,
        test_scenario_specific_evidence_families_are_bounded,
        test_named_source_parser_positive_fixture_contract,
        test_named_source_parser_negative_controls_are_conditional,
        test_check_directories_and_dependency_preparation_are_safe,
        test_handoff_evidence_and_orchestrator_artifact_ownership,
        test_noop_requires_complete_verified_acceptance,
        test_ambiguity_or_conflict_pauses_before_coding,
        test_bug_t7_is_grounded_in_backend_contract_guidance,
    )
    for test in tests:
        test()
        print(f"PASS: {test.__name__}")
    print(
        f"OK: {len(tests)} static Implementor contract tests "
        "(does not prove agent runtime compliance)"
    )


if __name__ == "__main__":
    main()
