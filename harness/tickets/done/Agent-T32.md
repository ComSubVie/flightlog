# Agent-T32. Strengthen Archiver eligibility and index verification

## Intent

The Archiver already has strict preservation, eligibility, and archive-index rules, but its run eligibility, continuation-chain evidence, and return report can be made more explicit. Extend the contract and regression coverage so the Archiver verifies complete closeout/learning evidence, reports dispositions consistently, and validates FlightLog's exact archive-index schemas without weakening its safeguards.

## Scope and contract

- Update only `harness/roles/archiver.md` and the existing durable regression `harness/gates/archive-migration-test.py`, in addition to this ticket and its plan row. Preserve FlightLog's partitioned run/audit indexes, `evidence/` preservation, token-cost reporting, actual Git tracking/ignore checks, and specific owner-requested eligibility exception. Do not copy incompatible da-db paths, ignore assumptions, or index schemas.
- Prerequisites: Agent-T28, Agent-T29, and Agent-T30 must be accepted before implementation, so the Archiver guidance can align with the completed Evaluator, Implementor, and Orchestrator evidence/run-record contracts.
- Apply the shared repository rule for `bugs-and-ideas.md`; do not inspect, derive archive work from, edit, move, or delete it without explicit owner authorization naming it. Do not alter unrelated or historical records.
- Strengthen lesson eligibility guidance: treat legacy unnumbered paragraphs as proposals; require every proposal to have verified application in its named current owning document or an explicit authoritative declined/inapplicable disposition. Cite the evidence inspected. An Application Status assertion, completed ticket, age, or similar lesson is not proof of application or disposition. Missing status does not establish that a proposal is absent; mixed, pending, incomplete, or ambiguous lessons remain active. Preserve FlightLog's existing owner-authorized exception, recording normal eligibility blockers and unresolved proposal state without claiming application or disposition.
- Strengthen one-off run eligibility by requiring complete closeout evidence and an eligible associated lesson, or an eligible later continuation lesson that explicitly analyzed the run. Inspect the applicable FlightLog log variants, all pass handoffs and evaluations, reports, metrics, and any human-acceptance or stop records; an old heartbeat or Evaluator pass alone is insufficient. Require a one-off run to close `done` and its canonical ticket to be indexed `done` under `harness/tickets/done/`. Failed, active, stopped, paused, awaiting-human, unresolved, or incompletely documented runs remain active unless the existing narrowly authorized owner exception applies.
- For each one-off run, reconcile every Evaluator dispatch/outcome in its run record with distinct numbered verdict evidence where the run format requires it. Verify dispatch order, reviewed commit/diff, response, verdict, and check results. Missing, duplicate, mismatched, overwritten, or incomplete verdict records are incomplete closeout evidence, not successful evaluation. Preserve linked complete and partial/failure records intact; never repair or reconstruct historical verdicts. If the owner exception applies, retain the evidence as-is and report each gap as unresolved, without converting it into a pass.
- Archive a continuation chain only together when the latest leg is done, every earlier leg is identified and included in the Learner analysis, and no active, failed, stopped, paused, or awaiting-human continuation remains. Never move an earlier leg needed to understand a retained run. Keep Compliance report and ledger eligibility separate; an audit requires its own complete report and settled lesson and does not change check definitions or cadence.
- Specify the exact FlightLog archive-index columns and test them as schemas:
  - `harness/runs/archive/runs/README.md`: `Ticket ID`, `Run date/time`, `Original location`, `Archived evidence`, `Outcome`, `Learner lesson`, `Token cost`.
  - `harness/runs/archive/audits/README.md`: `Check ID`, `Run date/time`, `Original location`, `Archived evidence`, `Outcome`, `Learner lesson`, `Token cost`.
  - `harness/lessons/archive/README.md`: `Lesson`, `Original location`, `Archived lesson`, `Prompting ticket/check ID`, `Prompting run date/time`, `Prompting run`, `Disposition and verified evidence`.
  - Preserve the one-off/audit partition distinction, one row per archived record, verbatim outcomes and dispositions, evidence and lesson associations, and evidenced token cost or `not recorded`. Do not split or rewrite lesson content or edit Application Status during archiving.
- Require link maintenance to change only explicitly identified relative Markdown link targets made stale by a move; preserve inline historical paths, surrounding prose, valid links, and historical content. Keep FlightLog's archive-navigation index behavior and source/destination verification intact.
- Define a concise structured Archiver return containing lessons archived and exact paths, runs archived and complete chains, retained candidates with reasons, verified owning-document evidence, changed tracked files/untracked moves, link/hash/inventory and Learner-discoverability results, archive commit SHA or `none`, and final tree state. Do not claim a move unless the destination exists and the source is absent; report partial failures and completed moves explicitly.
- Extend the existing archive migration regression with named positive and negative checks for lesson disposition evidence, complete one-off run artifacts and matching done ticket/eligible lesson, evaluator-record reconciliation, continuation-chain completion and unresolved later legs, Compliance separation, exact index headers/field order for all three indexes including token-cost values, and link-only repair preservation. Preserve existing parsing, collision, tracking/ignore, owner-exception, recursive hash, and fail-closed checks. Use disposable fixtures; do not modify historical records. Static checks do not prove live agent compliance.
- Do not change application behavior, ticket statuses, proposal text/disposition, archive partition layout, token accounting rules, `.gitignore`, ticket requirements, or general repository ignore/tracking policy. No runtime Archiver invocation is required for this role-and-contract-test ticket; source/fixture review must not be presented as proof of live behavior. Prerequisites: accepted Agent-T28, Agent-T29, and Agent-T30.

### Lesson provenance

- None. This ticket is based on the user's explicit request to extend the Archiver with da-db's additional eligibility, evidence, and index guidance.

### Scope-gate allowances

- `harness/gates/archive-migration-test.py`
- `harness/plan.md`
- `harness/roles/archiver.md`
- `harness/tickets/Agent-T32.md`
- `harness/tickets/done/Agent-T32.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/archive-migration-test.py`. Add named fixtures that assert the exact column order and width of runs, audits, and lesson archive indexes; verify token cost is retained as a field and missing values use the existing `not recorded` convention. Add negative controls for missing, reordered, extra, or wrong-partition fields.
- Add eligibility fixtures showing that application-status text, a done ticket without owning-document evidence, or similar lesson wording alone does not settle a proposal; a legacy unnumbered proposal is still considered; explicit authoritative disposition is accepted; and mixed or ambiguous lessons are retained.
- Add run fixtures that fail closed on missing closeout/lesson evidence, missing or mismatched numbered Evaluator records, non-done ticket status/location, and unresolved continuation legs; add positive complete-chain and eligible Compliance fixtures that preserve distinct audit behavior.
- Extend link/preservation fixtures to verify only listed stale relative-link targets change while inline paths, surrounding text, valid links, evidence content, and unrelated index rows remain byte-identical.
- Preserve and rerun the existing archive migration scenarios for strict basename/timestamp parsing, source/destination collisions, tracking/ignore checks, complete recursive folder/evidence hashes, and no-mutation-on-stop. Do not introduce the live owner-exception process into automated tests beyond the existing bounded fixture checks.
- Manually review the role and each named fixture against the criteria above. Static tests and source review do not establish that an agent follows the contract at runtime; runtime dispatch is unavailable and is not required.

Standard project checks:

- This role-and-harness-test change requires no application build, project test suite, Checkstyle, or API generation.
- Inspect changed Markdown structure and run `git diff --check`. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is executable; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Compare the final Archiver contract and fixture expectations against the current Orchestrator, Learner, and Evaluator artifact conventions. Verify the FlightLog partition/index schemas remain exact and token cost is preserved; confirm owner exceptions remain narrow and do not imply successful evaluation or lesson application.

## Acceptance criteria (the Evaluator judges)

- Archiver eligibility requires settled proposal dispositions and complete run closeout/learning evidence, including distinct Evaluator records and complete continuation-chain status; Compliance remains a separate lifecycle.
- Existing owner-requested eligibility exceptions remain explicitly limited, accurately reported, and unable to fabricate or upgrade evidence.
- The exact FlightLog run, audit, and lesson index column schemas are specified and covered by positive and negative durable tests, retaining FlightLog-specific token-cost fields and `not recorded` handling.
- Link repairs are limited to enumerated stale relative links and preserve all other record content; structured return reporting includes exact paths, retained reasons, evidence, verification, commit, and tree status.
- The archive-migration regression passes and preserves all existing strict parsing, path, tracking/ignore, recursive evidence, collision, and fail-closed behavior. Static or fixture checks are not represented as proof of runtime Archiver behavior.

## Optional: Specification changes

None.
