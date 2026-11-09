#!/usr/bin/env python3
"""Static contract regressions for Implementor guidance-review instructions."""

from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def read(relative_path):
    return (ROOT / relative_path).read_text(encoding="utf-8")


def require(text, phrase, context):
    if phrase not in text:
        raise AssertionError(f"{context}: missing required text: {phrase!r}")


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
    bug_t7_lesson = read("harness/lessons/lesson-Bug-T7-20261109-0931.md")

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
