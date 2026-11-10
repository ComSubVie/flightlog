# Agent-T27. Add Optimization ticket type across the harness

## Intent

Auditor findings that primarily call for optimization work have no matching one-off ticket type in FlightLog. Add `Optimization-T<n>` as a supported type and propagate it through ticket authoring, implementation, evaluation, indexing, lessons, archiving, and scope validation so those tickets follow the same safe lifecycle as the existing one-off types.

## Scope and contract

- Update the shared ticket-type contract in `harness/plan.md`, `harness/templates/ticket.md`, `harness/roles/ticket-author.md`, and `harness/roles/auditor.md`. Define `Optimization-T<n>` for optimization work whose primary deliverable is improving performance, resource use, or efficiency; retain `Bug-T<n>` for correcting defective existing behavior and classify by primary deliverable. Allocate positive IDs independently within the Optimization type across open and completed specifications, never reuse or overwrite an ID, and keep Optimization rows in the existing plan ticket table after the other one-off type groups.
- Update `harness/roles/orchestrator.md`, `harness/roles/implementor.md`, and `harness/roles/learner.md` anywhere their one-off ticket type lists or accepted identifiers are explicit. Ensure an Optimization ticket uses the ordinary one-off implementation/evaluation/closeout lifecycle and that its run and lesson IDs preserve the exact `Optimization-T<n>` identifier. Review `harness/roles/evaluator.md` and other ticket consumers; change no generic workflow that does not restrict ticket types.
- Update `harness/roles/archiver.md` to accept Optimization ticket run basenames while retaining strict positive-integer, valid timestamp, exact parsing, partition, and no-overwrite rules. Optimization runs are one-off runs, not Compliance audits.
- Update `harness/gates/commit-scope.java` so only valid open/done Optimization ticket filenames and Optimization lesson filenames can be declared under the existing exact-path rules. Add the new durable `harness/gates/ticket-type-contract-test.py` path to the gate's declarable set exactly; do not broaden path prefixes or authorize neighboring files.
- Extend `harness/gates/archive-migration-test.py` and `harness/gates/lesson-application-test.py` to cover Optimization IDs in run parsing and lesson proposal/ticket reconciliation. In the new ticket-type regression, exercise the existing token-cost resolution and aggregation helpers with synthetic Optimization IDs; preserve historical cost fixtures and do not add a completed or historical Optimization ticket/run to live indexes.
- Add `harness/gates/ticket-type-contract-test.py` with deterministic contract checks that compare the ticket types, classification rules, and ID forms across the plan, template, Auditor, Ticket Author, Orchestrator, Implementor, Learner, and Archiver. Require it to fail when Optimization support is missing or inconsistent and to identify static-test limitations; it must not claim to prove live agent behavior.
- Do not add a new ticket group table or a special implementation/closeout lifecycle. Keep Compliance IDs and the recurring Auditor lifecycle separate. Do not edit historical tickets, runs, lessons, application code, or unrelated specifications. Prerequisites or dependencies: None.

### Lesson provenance

- None. This ticket is based on the user's explicit request to extend the Auditor's Optimization ticket type across its consuming workflows.

### Scope-gate allowances

- `harness/gates/archive-migration-test.py`
- `harness/gates/commit-scope.java`
- `harness/gates/lesson-application-test.py`
- `harness/gates/ticket-type-contract-test.py`
- `harness/gates/token-cost-test.py`
- `harness/plan.md`
- `harness/roles/archiver.md`
- `harness/roles/auditor.md`
- `harness/roles/implementor.md`
- `harness/roles/learner.md`
- `harness/roles/orchestrator.md`
- `harness/roles/ticket-author.md`
- `harness/templates/ticket.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/ticket-type-contract-test.py`. Assert all explicit one-off type enumerations include Optimization consistently; assert the Optimization classification and independent positive ID allocation are stated; include negative controls for a missing or conflicting Optimization declaration; and exercise canonical-ID resolution and token-cost aggregation for synthetic Optimization records. State that static checks do not prove runtime compliance.
- Run `java harness/gates/commit-scope.java --self-test`. Add cases showing exact declarations accept open and done `Optimization-T<n>` tickets and Optimization lesson filenames, while undeclared paths, neighboring filenames, malformed IDs, zero/leading-zero numbers, and directory-prefix declarations remain rejected.
- Run `python3 harness/gates/archive-migration-test.py`. Assert valid Optimization run basenames parse to the one-off `runs` partition and malformed or suffixed Optimization IDs are rejected; verify archive index behavior and existing protections remain unchanged.
- Run `python3 harness/gates/lesson-application-test.py` with a synthetic Optimization ticket association. Assert the exact Optimization ticket ID and link reconcile correctly through the existing proposal status and accepted closeout rules; failures, ambiguous provenance, and missing evidence must not produce an applied status.
- At ticket authoring, the existing `python3 harness/gates/token-cost-test.py` fails at its first live plan-row-count assertion (`expected ticket header, divider, and 25 ticket rows`). Do not expand this ticket to rewrite unrelated historical cost snapshots or the live-index baseline unless Optimization support itself makes the specific fixture incorrect. Keep synthetic Optimization aggregation coverage in `ticket-type-contract-test.py`; if the baseline failure remains, report it as pre-existing rather than claiming the script passed.

Standard project checks:

- This harness-only change requires no application build, test suite, Checkstyle, or API generation.
- Run the four executable durable checks above, inspect Markdown structure, and run `git diff --check`. Report the known token-cost baseline failure separately; do not claim that script passed.
- Before each Markdown commit, confirm `frontend/node_modules/.bin/prettier` is executable and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in that commit>"` from the repository root.

## One-time manual verification

- Review every explicit ticket-type consumer in the Auditor, Ticket Author, Orchestrator, Implementor, Learner, Archiver, plan, template, and scope gate. Trace a synthetic `Optimization-T<n>` from authoring and plan indexing through run naming, lesson naming, archive parsing, and scope-gate validation. Confirm the Evaluator's generic one-off workflow needs no type-specific change, or document any directly evidenced exception for correction within the exact authorized scope. This is source/contract review, not live agent execution.

## Acceptance criteria (the Evaluator judges)

- `Optimization-T<n>` is consistently documented as a one-off ticket type for optimization deliverables, classified separately from Bug fixes, indexed in the existing ticket table, and allocated without reusing IDs.
- Optimization ticket, run, lesson, and archive identities are accepted by every relevant contract and parser; their lifecycle remains the ordinary one-off workflow and Compliance behavior is unchanged.
- Scope-gate declarations accept only the exact Optimization ticket and lesson paths allowed by the gate; undeclared, neighboring, malformed, and directory-prefix paths remain rejected.
- The new contract regression and the scope-gate, archive-migration, and lesson-application checks pass; the token-cost helper's synthetic Optimization aggregation assertion passes. Any remaining failure in the token-cost script's live-index baseline is reported accurately and is not represented as a passing check.
- Manual source/contract review confirms every explicit type consumer is aligned and no claim of runtime agent compliance is based solely on static or synthetic tests.

## Optional: Specification changes

None.
