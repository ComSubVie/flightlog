#!/usr/bin/env python3
"""Static regressions for Evaluator response formatting and retention guidance."""

from pathlib import Path
import re


ROOT = Path(__file__).resolve().parents[2]
RESPONSE = """# Evaluator verdict — Sample-T1 — invocation 1

**Reviewed implementation:** `0123456789abcdef0123456789abcdef01234567`

**Verdict: PASS**

## Reviewed change

The change requires complete responses to use repository-compatible Markdown before return.

## Checks and results

- `python3 harness/gates/example-test.py` — PASS; positive and negative fixtures behaved as expected.
- `git diff --check` — PASS; no whitespace errors.

## Findings

No actionable defects or unresolved acceptance items.
"""
REQUIRED_GUIDANCE = (
    "Before returning the complete response, check the exact response draft "
    "against the repository's Markdown formatter (`.prettierrc.json`) and "
    "whitespace requirements",
    "pass the draft through the repository-local Prettier on stdin and compare "
    "the formatter output byte-for-byte with the draft",
    "pass the same draft to "
    "`git diff --no-index --check /dev/null /dev/stdin`",
    "Do not write, edit, or reformat the draft during these checks",
    "return the same checked response unchanged",
    "If the required `execute` capability or either check is unavailable, "
    "report that limitation instead of claiming success",
    "Use no trailing whitespace, Markdown hard breaks, or hard-wrapped prose",
    "Never rewrite or reformat a response that has already been returned or any "
    "historical evidence",
)
REQUIRED_PRESERVED_GUIDANCE = (
    "You did not write this change",
    "Return a complete, self-contained evaluation response",
    "The Orchestrator numbers invocations in dispatch order",
    "If you cannot complete the review or cannot produce a usable verdict",
    "You never edit. You judge the work; you do not fix it.",
)


def read(relative_path):
    return (ROOT / relative_path).read_text(encoding="utf-8")


def require_phrases(text, phrases, context):
    missing = [phrase for phrase in phrases if phrase not in text]
    if missing:
        raise AssertionError(f"{context}: missing required text: {missing!r}")


def response_problems(response):
    problems = []
    for number, line in enumerate(response.splitlines(), start=1):
        if line.rstrip(" \t") != line:
            problems.append(f"line {number} has trailing whitespace")
        if re.search(r"(?: {2,}|\\)$", line):
            problems.append(f"line {number} uses a Markdown hard break")

    # Paragraphs must be one source line; headings and individual list items
    # may each occupy their own line.
    block = []
    for line in response.splitlines() + [""]:
        if not line.strip():
            list_or_heading = all(
                item.startswith("#")
                or re.match(r"^\s*[-*+] ", item)
                or re.match(r"^\s*\d+[.)] ", item)
                for item in block
            )
            if len(block) > 1 and not list_or_heading:
                problems.append("paragraph contains hard-wrapped prose")
            block = []
        else:
            block.append(line)
    return problems


def require_complete_response(response):
    required = (
        "# Evaluator verdict",
        "**Reviewed implementation:**",
        "**Verdict:",
        "## Reviewed change",
        "## Checks and results",
        "## Findings",
    )
    require_phrases(response, required, "representative complete response")


def expect_rejected(callback, context):
    try:
        callback()
    except AssertionError:
        return
    raise AssertionError(f"{context}: negative control was not rejected")


def test_written_contract_requires_formatting_and_retention():
    role = read("harness/roles/evaluator.md")
    require_phrases(role, REQUIRED_GUIDANCE, "Evaluator formatting contract")
    require_phrases(
        role,
        REQUIRED_PRESERVED_GUIDANCE,
        "preserved Evaluator contract",
    )
    require_phrases(
        role,
        (
            "Return a verdict: pass, revise, or `awaiting-human`.",
            "never imply pass or successful closeout",
            "Distinguish an actionable implementation defect",
            "identify each exact unresolved criterion or decision",
        ),
        "incomplete-response and failure handling",
    )

    expect_rejected(
        lambda: require_phrases(
            role.replace("no trailing whitespace", "trailing whitespace allowed"),
            REQUIRED_GUIDANCE,
            "mutated formatting contract",
        ),
        "missing whitespace requirement",
    )
    expect_rejected(
        lambda: require_phrases(
            role.replace(
                "check the exact response draft",
                "check a representative fixture",
            ),
            REQUIRED_GUIDANCE,
            "mutated actual-response contract",
        ),
        "missing actual-response check",
    )
    expect_rejected(
        lambda: require_phrases(
            role.replace(
                "report that limitation instead of claiming success",
                "assume the check passed",
            ),
            REQUIRED_GUIDANCE,
            "mutated unavailable-capability contract",
        ),
        "missing unavailable-capability disclosure",
    )
    expect_rejected(
        lambda: require_phrases(
            role.replace("Never rewrite or reformat", "Rewrite or reformat"),
            REQUIRED_GUIDANCE,
            "mutated retention contract",
        ),
        "missing historical-evidence protection",
    )


def test_representative_complete_response_format_and_content():
    require_complete_response(RESPONSE)
    problems = response_problems(RESPONSE)
    if problems:
        raise AssertionError(f"representative response formatting: {problems}")

    expect_rejected(
        lambda: require_complete_response(
            RESPONSE.replace("## Findings\n", "")
        ),
        "missing required response section",
    )
    expect_rejected(
        lambda: assert_clean_response(RESPONSE.replace(
            "The change requires complete responses to use repository-compatible Markdown before return.",
            "The change requires complete responses to use repository-compatible Markdown before return.  ",
        )),
        "trailing whitespace / hard break",
    )
    expect_rejected(
        lambda: assert_clean_response(RESPONSE.replace(
            "The change requires complete responses to use repository-compatible Markdown before return.",
            "The change requires complete responses to use repository-compatible Markdown\n"
            "before return.",
        )),
        "hard-wrapped prose",
    )
    expect_rejected(
        lambda: assert_clean_response(RESPONSE.replace(
            "before return.",
            "before return.\\",
        )),
        "backslash hard break",
    )


def assert_clean_response(response):
    problems = response_problems(response)
    if problems:
        raise AssertionError(f"response formatting errors: {problems}")


def main():
    tests = (
        test_written_contract_requires_formatting_and_retention,
        test_representative_complete_response_format_and_content,
    )
    for test in tests:
        test()
        print(f"PASS: {test.__name__}")
    print(
        f"OK: {len(tests)} static Evaluator response contract tests "
        "(does not prove agent runtime compliance)"
    )


if __name__ == "__main__":
    main()
