# Agent-T38. Dispatch Evaluators with Criterion-Required Evidence

## Intent

An Evaluator must be able to verify every acceptance criterion against its required evidence. In Agent-T37, the Evaluator was prohibited from inspecting the lesson and plan needed to check an acceptance criterion, resulting in an avoidable `awaiting-human` outcome even though a verification-only continuation later passed.

## Scope and contract

- Update the Orchestrator contract to map each acceptance criterion to the exact evidence needed before Evaluator dispatch and grant bounded permission to inspect ticket-relevant artifacts required by those criteria.
- Do not prohibit inspection of evidence required by an acceptance criterion. If the necessary evidence is restricted or unavailable, identify the conflict and resolve the boundary before dispatch rather than causing a preventable human pause.
- Preserve unrelated review limits, including the Evaluator's plan status/index-only boundary and all current lifecycle protections. Do not grant blanket access to unrelated records or expand Evaluator authority beyond ticket-required evidence.
- Add static contract regressions for criterion-to-evidence mapping, bounded permission for required evidence, and preservation of the existing plan boundary.
- Prerequisites: None.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T37-20261111-1418.md`, Proposal 1.

### Scope-gate allowances

- `harness/roles/orchestrator.md`
- `harness/gates/orchestrator-contract-test.py`
- `harness/lessons/lesson-Agent-T37-20261111-1418.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `python3 harness/gates/orchestrator-contract-test.py` asserts the Orchestrator contract requires an acceptance-criterion-to-evidence map and bounded access to each criterion's required ticket evidence before Evaluator dispatch.
- The same test asserts required evidence is not excluded from Evaluator inspection and verifies the existing plan status/index-only boundary and unrelated review restrictions remain in force.
- Documentation-only or harness-only changes require no application builds or project tests. Runtime agent dispatch is not verified by this static contract suite.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before commit, format the exact changed Markdown paths with the prescribed repository command and rerun `git diff --check`.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator contract maps every acceptance criterion to its required evidence and provides bounded permission for the Evaluator to inspect that evidence.
- A conflict over necessary evidence is identified and resolved before Evaluator dispatch; it is not converted into an avoidable `awaiting-human` outcome.
- Static regressions pass and prove the required evidence access without weakening the Evaluator's plan status/index-only boundary or other review limits.
- The lesson's Proposal 1 remains `tracked, not applied` until an independent passing evaluation verifies the change in the current owning document; the ticket and owning-document links must resolve, and retries must not create duplicate tickets or status entries.
- Runtime agent behavior is not claimed as tested. Behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
