# Human verification, decisions and acceptance — {{ticket-id}}

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

This record documents a human-dependent pause; it does not itself imply acceptance or choose an answer. The Orchestrator creates it in the originating run folder, replaces every `{{...}}` placeholder, and leaves human response, observation, evidence, decision, and disposition fields blank. Preserve completed records unchanged. Use only sanitized, non-sensitive descriptions and evidence; never include credentials, private payloads, or unnecessary personal or account identifiers.

## Run and implementation

- Canonical ticket ID: `{{ticket-id}}`
- Originating paused run ID: `{{original-run-id}}`
- Pause kind: human-exercisable acceptance check | unresolved required decision | both
- Current implementation commit: `{{implementation-commit-sha}}`
- Latest Evaluator verdict: `{{latest-evaluator-verdict}}`
- Human verifier (name or authorized role; avoid other personal details):
- Date/time and time zone:
- Verification environment (OS, browser/device, role/account type, and non-sensitive profile description only):

## Part A — Acceptance checks

The Orchestrator prepopulates one row per independently testable unresolved behavior and viewport where outcomes can differ. Several rows may map to one acceptance criterion. Keep shared setup separate from observations; do not bundle multiple key sequences, viewport checks, or save/reopen outcomes under one verified status. Carry forward already supported observations with their provenance rather than asking for them again.

For each row, identify the criterion, the owner-only action or choice that makes human involvement necessary, the specific observation, and suitable evidence. Keep owner actions separate from observations an agent can collect with read-only tools. When such a read-only observation is possible after the owner action, give the exact command and filter. The human may write `left for agent verification` in "What I observed" and leave the outcome `not run`; the next Evaluator may then collect it under the verification-only continuation rules. State the exact trigger for any conditional diagnostic; use `not applicable` with a reason only when that trigger did not occur. A still screenshot can establish a visible state, not a key sequence; request the actual interaction/focus observation for keyboard checks. The human fills in the observed outcome and evidence fields. Outcome describes whether the criterion passed, failed, errored, was skipped, or remains inconclusive; it does not describe whether evidence was collected. A broad passing outcome does not establish unrecorded subchecks. Do not put literal or escaped pipe characters in prefilled table cells; place piped commands in Shared setup and refer to them from the row.

For automated test checks, include the exact full command and configuration, identify the known test-report location or how to find the result, and explain how to match the named test and distinguish passed, failed, errored, or skipped outcomes. Request the command exit status as well as sanitized test-name and outcome metadata. Request only the metadata needed; do not ask for raw XML, logs, credentials, private data, or unrelated diagnostics. If the report location or format is unknown, state that limitation instead of implying a specific artifact is available.

Shared setup (prefilled; include route, role/account type, non-sensitive profile description, and prerequisites):

{{shared-setup}}

| # | Acceptance criterion and observation (prefilled) | Why human verification is needed (prefilled) | View/state, observation steps and conditional trigger (prefilled) | Requested evidence (prefilled) | What I observed | Outcome: passed / failed / errored / skipped / inconclusive / not run / not applicable | Evidence path or why none | Evidence status: retained / unavailable / not collected / not applicable |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | {{unmet-criterion-and-observation-1}} | {{human-only-reason-1}} | {{specific-observation-steps-and-trigger-1}} | {{evidence-request-1}}; retain sanitized requested files under `harness/runs/{{original-run-id}}/evidence/`; screenshots identify the view and account type, not a personal account identifier |  |  |  |  |

Add or remove rows to cover all unresolved observations supplied by the Evaluator. Record every unavailable or unperformed item; do not omit it. For a conditional item marked `not applicable`, record why its trigger did not occur. Keep evidence limited to the required observation and sanitize it before retention. Use the outcome field for the criterion result even when the observation was captured; use the evidence-status field only to describe whether requested evidence was retained or unavailable.

## Part B — Decisions needed

The Orchestrator prepopulates one row per open product or policy decision that a handoff (`DECISION NEEDED:`) or an Evaluator finding says the ticket does not settle. Each row has one question; options are short and mutually exclusive, so the human can answer with an option or write another choice. Leave "Human decision" and "Rationale" blank until the human responds. Remove this part if there are no open decisions.

| # | Question (prefilled) | Where it came from: file and quote (prefilled) | Options (prefilled) | Recommended (prefilled) | Human decision (pick an option or write another) | Rationale |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | {{decision-question-1}} | {{source-file-and-quote-1}} | A. {{option-a}}; B. {{option-b}} | {{recommended-option}} |  |  |

## Part C — Feedback and requested changes (optional)

Use this for anything the human wants changed that is not an acceptance check or a decision above. Mark whether it must be fixed before the ticket can close.

| # | Where (view, file, or behavior) | What should be different | Blocking? (yes / no) |
| --- | --- | --- | --- |
| 1 |  |  |  |

## Part D — Human disposition

Choose exactly one. Do not leave this section preselected or complete it on the human's behalf.

- [ ] **Decisions given, continue.** Part B contains an actual decision and/or Part C contains a requested change marked blocking. The Orchestrator will reconcile it with the ticket and arrange any required revision. Nothing in Part A is treated as verified by this choice.
- [ ] **Request Evaluator continuation.** Request independent review of the Part A observations and evidence only. This is not acceptance and is not valid while a Part B decision or blocking Part C change remains unresolved.
- [ ] **Explicitly accept this implementation.** I am authorized to accept the implementation at the commit SHA above despite items marked unavailable, not checked, or passed without retained evidence. Those items remain unverified and must be listed; this is a human-acceptance outcome, not an Evaluator pass.
- [ ] **Close as superseded or resolved without implementation acceptance.** I decide that this no-op or superseded ticket is closed without an implementation change. Name the superseding ticket or the reason in the rationale below; this is not an Evaluator pass and does not accept an implementation.
- [ ] **Stop without acceptance.** Do not accept the implementation; close the ticket as failed.

Scope or rationale for my decision:

Human name or authorized role:

Date/time and time zone:

## Continuation

- Prior paused run ID (or `none`):
- Prior human-acceptance record path (or `none`):
- Prior human response and disposition (copy verbatim when continuing; otherwise blank):
