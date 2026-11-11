# Evaluator verdict — invocation 3

**Verdict: revise.** The two previous report-path findings are fixed, but independent review found additional actionable implementation and test defects.

## Reviewed scope and evidence

Reviewed the cumulative diff `4c6f6dd46fa5d8d9b0f37aff7df0616c86fa514b..a80651cf8dd020cf264c9b241c8b54b6720576af`. It changes only `harness/gates/archive-migration-test.py` and `harness/roles/archiver.md`. The checkout matches the reviewed commit for both paths. I excluded the Orchestrator’s unstaged `harness/plan.md` lifecycle delta.

I read the ticket, complete Evaluator contract, applicable root project instructions, [pass-3 handoff](implementor-handoff-3.md), its cited [checks](evidence/implementation-checks-3.md) and [changed-path declaration](evidence/implementation-changed-paths-3.txt), the exact [allowance manifest](evidence/ticket-allowances.txt), and both prior responses: [invocation 1](evaluator-verdict-1.md) and [invocation 2](evaluator-verdict-2.md). The pass-3 declaration matches that revision’s sole changed path; the earlier [cumulative declaration](evidence/implementation-changed-paths.txt) matches the two reviewed paths.

## Checks and results

All required commands ran from the repository root.

- `python3 harness/gates/archive-migration-test.py` — passed, 51 tests in 47.026 seconds.
- `java harness/gates/commit-scope.java --self-test` — passed: 183 scope fixtures and 17 chained wrapper fixtures.
- Exact scope gates using the pass-3 and cumulative changed-path declarations with [ticket-allowances.txt](evidence/ticket-allowances.txt) — both passed, `OK: commit scope clean`.
- `java harness/gates/handoff-complete.java harness/runs/Agent-T36-20261111-1117/implementor-handoff-3.md` — passed.
- Confirmed the repository-local Prettier executable, checked the Archiver Markdown, and ran `make -o install format-markdown FILES="harness/roles/archiver.md"` — passed; the file remained unchanged.
- `git diff --check` on the exact reviewed range and paths, and `git diff --cached --check` — passed without diagnostics.
- The independent probes described below used disposable fixtures and cleaned up their temporary repositories. No live archive operation was performed and no supporting runtime artifacts were retained.

Application builds, tests, Checkstyle, and API generation are not required for this harness-only ticket. The ticket requires no one-time manual verification.

## Prior findings

- **Runtime-report traversal:** Fixed in the cumulative diff. Execution rejects traversal and non-direct-child report paths, checks the resolved active-run evidence directory, and rejects symlinks and collisions. The traversal and symlink fixtures assert rejection before changes.
- **Owner-exception report symlink ancestor:** Fixed in the cumulative diff. Preflight rejects symlinked ancestors, checks canonical destination confinement, and uses `lexists` for report collisions. Execution repeats preflight. The fixture exercises both planning and execution and checks the external directory and fixture state remain unchanged.

## Actionable reasons for revise

1. **The operation rejects the actual T34/T35 evidence formats.** `archive_exception_manifest` requires an exact `^Outcome: ...` line and a verdict matching `**Verdict:** pass`. The real T34 run log records the final done outcome in prose, not an `Outcome:` line. The T34 verdict uses `**Verdict: pass.**`, and the T35 verdict uses `**Verdict: pass**`; neither matches the parser. I copied each actual record independently into an otherwise valid disposable fixture: the T34 log and both verdicts were rejected before writes. The current positive fixture fabricates the parser’s preferred formats, so its green result does not establish that the authorized batch can be archived. Support and validate the actual recorded forms without weakening normal eligibility, and add durable positive and negative controls using representative T34/T35 evidence.

2. **A dangling lesson destination is overwritten instead of rejected.** Lesson destination preflight uses `Path.exists()`, which is false for a dangling symlink. In a disposable fixture, I placed a dangling symlink at the T14 archived lesson destination; planning accepted it and execution replaced it with the lesson file. This violates the requirement that every destination be absent before writes. Reject collisions using a check that includes dangling symlinks for all relevant destinations, and add an atomic negative fixture that verifies the symlink and all sources, indexes, reports, and Git index remain unchanged.

3. **Manifest-provided lesson disposition can contradict the lesson.** Preflight checks that the manifest’s run and lesson dispositions agree with each other, but does not establish that the T14 disposition agrees with the lesson’s Application Status. In a disposable fixture whose lesson says both proposals are applied, I supplied “Proposal 1 declined; Proposal 2 declined” consistently in the manifest. Planning accepted it and execution wrote that false disposition into the lesson index while preserving the original lesson text. Validate the indexed disposition against authoritative lesson evidence and add a mismatch rejection test before writes.

4. **Required preservation and newly-unresolved test coverage has false-positive gaps.** `test_plan_detects_newly_unresolved_reference_before_any_write` adds an already-missing link *after* planning and asserts only that the reviewed batch changed. Fresh planning classifies that same link as pre-existing unresolved; the test does not demonstrate rejection of a reference made newly unresolved by relocation. Also, the success test’s changed-hash loop uses `source.is_dir()` relative to the project working directory rather than the disposable fixture, and skips lesson files. Replace these with controls that establish the before/after link state and independently compare every selected source and destination, including lessons, allowing only the enumerated href-target changes.

## Acceptance analysis

- **T14 continuation and evidence:** The implementation represents the seven named runs with the later continuation lesson, retains expected outcomes and Evaluator states, and generates a discoverable exception report. The fixture exercises these relationships, but disposition validation is insufficient as described above.
- **T34/T35 normal eligibility:** The fixture exercises done, pass, no-proposals, and matching-lesson requirements, but the operation rejects their actual recorded evidence formats. This criterion is not met.
- **Links and preservation:** The 13 mappings and 16 counts match the ticket on inspection, and the fixture exercises ordinary rebases, intra-chain links, and pre-existing unresolved references. The required newly-unresolved and complete independent byte-preservation controls need correction.
- **Fail-closed mechanics:** The suite covers missing evidence and associations, unlisted candidates and repairs, tracking and ignore checks, ordinary collisions, and rollback. The demonstrated dangling-destination overwrite means collision safety is not met.
- **Scope and specifications:** The reviewed commit changes only the two authorized implementation paths. No application behavior, historical record, ticket/status, or SPEC file is changed by the diff.

## SPEC CHANGE

None. The ticket specifies no specification change.

## OUT OF SCOPE / FOLLOW-UP

No live archive execution or historical-record edits were performed. The unstaged plan lifecycle delta was excluded. The defects above are in scope, not follow-ups. This is the third consecutive revise verdict; the Orchestrator should apply the contract’s three-cycle escalation procedure. No human-only acceptance decision is identified.

## Nonblocking concerns and response handling

The required read-only `execute` capability was unavailable, so I could not perform the contract’s exact-response Prettier-on-stdin comparison or whitespace check and do not claim they passed.

The Evaluator role prohibits editing, so I did not write `evaluator-verdict-3.md`. The Orchestrator must preserve this complete response verbatim at `harness/runs/Agent-T36-20261111-1117/evaluator-verdict-3.md`. No closeout or acceptance outside this verdict is claimed.
