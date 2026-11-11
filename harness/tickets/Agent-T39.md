# Agent-T39. Preserve Human-Response Provenance During Continuation

## Intent

The Orchestrator must not attribute an answer to a user unless that answer appears in an actual user-authored message. In the Agent-T37 continuation record, a detailed response was copied forward even though the recorded continuation request was only “human-acceptance given, please continue.”

## Scope and contract

- Clarify the Orchestrator contract to distinguish the actual human-authored message from coordinator or delegated-task instructions when recording human acceptance.
- A generic continuation, authorization to proceed, or instruction to continue is not an answer to unmet observations. Leave unanswered response fields blank and retain the human pause until the user supplies the required observations.
- Preserve explicit human answers verbatim, including their disposition, without treating assistant-written or delegated content as the human's words.
- If an existing human-acceptance record conflicts with the user-authored message available to the Orchestrator, preserve the records and report the provenance discrepancy; do not silently select, rewrite, or infer an answer.
- Add focused static contract regressions for a generic continuation with unanswered fields and for a separate explicit human response. Do not weaken existing human-pause safeguards or alter unrelated lifecycle rules.
- Prerequisites: None.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T37-20261111-1418.md`, Proposal 2.

### Scope-gate allowances

- `harness/gates/orchestrator-contract-test.py`
- `harness/lessons/lesson-Agent-T37-20261111-1418.md`
- `harness/roles/orchestrator.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `python3 harness/gates/orchestrator-contract-test.py` asserts a generic continuation does not fill unmet human-response fields or resolve the pause, and that actual human-authored content is the only source for recorded response and disposition.
- A separate positive regression asserts an explicit answer to the requested observations is preserved verbatim and does not get confused with surrounding coordinator or delegated-task text.
- Documentation-only or harness-only changes require no application builds or project tests. The static contract suite does not exercise live agent runtime behavior.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before commit, format the exact changed Markdown paths with the prescribed repository command and rerun `git diff --check`.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator distinguishes actual human-authored answers from generic continuation requests and coordinator or delegated-task instructions.
- A generic continuation leaves unanswered response fields blank and preserves the pause; an explicit human answer is recorded verbatim with its disposition.
- Conflicting provenance is surfaced without rewriting historical records or inferring the user's response.
- Static regressions pass and preserve existing pause safeguards. Runtime agent behavior is not claimed as tested.
- The lesson's Proposal 2 remains `tracked, not applied` until an independent passing evaluation verifies the change in the current owning document; the ticket and owning-document links must resolve, and retries must not create duplicate tickets or status entries.
- Behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
