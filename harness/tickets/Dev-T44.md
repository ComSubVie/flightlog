# Dev-T44. Resolve broken code links in the legacy merge learning topic

Draft from Compliance-04-20261220-2028: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

`learnings/legacy-merge-nullable-destinations.md` links two removed backend files: `LegacyMergeComparison.java` and `LegacyBackupImportApiTest.java`. The current repository tree has no file at either path, and no tracked replacement file with either name exists. The topic still describes the historical verification correctly, but its two Markdown links do not resolve. Decide whether these links should be retargeted to a tracked replacement (none was found), converted to plain-text path references, or accepted as historical pointers.

### Source

Source: Run `Compliance-04-20261220-2028`, report `## Findings` entry 2, at revision `54b5604411a5185402b59ffeec6d047824855c30`: `learnings/legacy-merge-nullable-destinations.md:7` contains `[LegacyMergeComparison.java](../backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeComparison.java)` and `[LegacyBackupImportApiTest.java](../backend/src/test/java/com/flightlog/backend/LegacyBackupImportApiTest.java)`. Neither target exists in the current tracked tree; `harness/tickets/done/Dev-T37.md` records removal of `LegacyBackupImportApiTest` and its fixtures. The check definition `harness/checks/Compliance-04.md` states "Relative Markdown links and images resolve to the intended targets" and "A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding." The fixes procedure permits direct repair of a broken relative link only when the target exists under a different name or location you can verify, so this decision is recorded for follow-up instead of silently deleting the links.

## Scope and contract

- Decision needed: state the competing statements exactly. `harness/checks/Compliance-04.md` requires relative Markdown links to resolve and treats a broken in-scope link as a finding. The Auditor fixes procedure limits a direct broken-link repair to a target that exists under a different name or location, and both targets were removed from the tracked tree by the legacy compatibility removal recorded in `harness/tickets/done/Dev-T37.md`. The history in the learning topic still needs to preserve the historical references.
- Do not choose an answer in this ticket. The owner must decide whether to retarget these two links to a tracked replacement (none was found), convert the two path references to plain text while keeping the historical names readable, or accept the historical pointers as they are. The owner decisions in `harness/tickets/done/Agent-T59.md` and `harness/tickets/done/Agent-T50.md` remove Markdown links to ignored archive evidence while keeping plain-text context, but those decisions cover ignored evidence rather than removed code files.
- Do not edit learning topics, code, tickets, role contracts, or `harness/archive/` content in this decision ticket until the owner answers and the Ticket Author refines the scope.
- Prerequisites: The owner decision on how to handle learning-topic links to removed code files.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T44.md`
- `harness/tickets/done/Dev-T44.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. The owner's decision determines whether later implementation is needed; if the decision changes the topic, the path is the built-in `learnings/legacy-merge-nullable-destinations.md`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None yet. This is a decision-needed ticket; the Ticket Author defines the exact checks after the owner's decision fixes the scope. A bounded link check over the learning topic must confirm the chosen outcome.

Standard project checks:

- None yet. This decision ticket changes no code or documentation before the owner's decision and Ticket Author refinement.

## One-time manual verification

None.

## Acceptance criteria

- The owner records a decision on the two links to removed backend files in `learnings/legacy-merge-nullable-destinations.md`.
- The decision states whether the topic keeps Markdown links, converts them to plain-text path references, or accepts them as historical pointers, and preserves the historical verification record.
- If the decision changes the topic, bounded link validation confirms that no unresolved Markdown link remains in the changed path.

## Optional: Specification changes

None.
