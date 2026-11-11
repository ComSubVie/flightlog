# Agent-T41. Align archive regressions with current evidence locations

## Intent

Two adjacent harness regressions reported during Agent-T39 fail against both its starting and implementation commits: the Evaluator-evidence suite looks for relocated runs under the old archive root, and the lesson-application suite requires obsolete archive paths in the Learner contract. Restore these checks against the current layout without changing historical evidence or weakening incomplete-evaluation and lesson-application safeguards.

Source: pre-authoring repository revision `7cd91f9c8588060881d3c7a64a5d60fbed9cb776`; `harness/lessons/lesson-Agent-T39-20261111-1854.md`, Proposal 1; prompting evidence `harness/runs/Agent-T39-20261111-1854/evidence/adjacent-suites-base-vs-impl.txt`, with disposition in that run's `run.log` and `evaluator-verdict-1.md`. Authoring inspection and fresh suite runs confirm the failures. The current archive index is `harness/archive/runs/README.md`; the retained exception report is still `harness/runs/archive/exception-20261109-1626.md`.

## Scope and contract

- Change only `harness/gates/evaluator-evidence-test.py` and `harness/gates/lesson-application-test.py` as implementation deliverables. Keep their existing Python invocations and standard-library-only approach. Usage, prerequisites, and runtime agent behavior do not change; no usage-guidance edit is required.
- In the Evaluator-evidence regression, read the exact archived Agent-T15-20261109-1535 and Agent-T8-20261109-1440 records under `harness/archive/runs/`. Preserve checks that the former records multiple Evaluator dispatches without full verdict files, and the latter has verdicts 2 and 3 but no full verdict 1. Later records, an archive move, or a done ticket must not manufacture the earlier missing evaluation evidence.
- Replace obsolete archive-index prose/link expectations with structural assertions against the current index rows: exact original run basenames, resolving evidence links, Agent-T15's `awaiting-human` outcome, and truthful missing-lesson disposition. Continue checking the retained exception report for the explicit owner authorization and its incomplete-evidence/no-fabrication statements. Do not require old prose to be restored to the current index or move the exception report by inference.
- In the lesson-application regression, require the current Learner archive-run and audit paths under `harness/archive/`. Preserve the existing independent-history discovery, exact-ID/calendar ordering, paused-leg human-response, missing-response prohibition, completion-signal protection, exact proposal provenance, and independently verified application assertions. Add controls that detect removal of each current path requirement and substitution of obsolete paths.
- Use read-only repository inputs and disposable or in-memory negative fixtures. Keep existing failure, fallback, numbering, scope, and application tests executable; do not skip assertions or rewrite contracts to satisfy stale expectations. Do not edit archive indexes, exception reports, historical runs/verdicts/lessons, completed tickets, role contracts, application files, or the token-cost suite. Stop and report any additional blocker outside these two test files.
- The source lesson's Proposal 1 stays `tracked, not applied` until independent passing evaluation and verification of both current owning test files. The exact lesson allowance below authorizes only its associated Application Status entry at accepted closeout, not proposal-text changes.
- Prerequisites: local Python 3 and repository historical inputs at their indexed locations; these were available at authoring. No inter-agent dispatch or human-only acceptance is required. Agent-T14's completed relocation and Agent-T40's placeholder gate work are not dependencies or duplicate proposal associations; this work repairs current test expectations only.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T39-20261111-1854.md`, Proposal 1.

### Scope-gate allowances

- `harness/gates/evaluator-evidence-test.py`
- `harness/gates/lesson-application-test.py`
- `harness/lessons/lesson-Agent-T39-20261111-1854.md`

These exact paths are already declarable. Do not change the scope gate or add a prefix allowance. Reusable scenarios belong in the two test files; per-run output belongs in the active run's `evidence/`, not the implementation commit.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `PYTHONDONTWRITEBYTECODE=1 python3 harness/gates/evaluator-evidence-test.py` from the repository root must pass, including `test_cited_archived_runs_remain_recognizable_as_incomplete` against the real current inputs. Add named `test_current_archive_index_evidence_boundaries` controls: a valid current index/report fixture is accepted; independently remove the required run row, substitute a wrong evidence link, change the paused outcome to done, or fabricate an earlier verdict, and assert rejection. Keep the existing missing/duplicate/mismatched/overwritten response, unavailable-response, exact coordinator-fallback, and continuation tests running.
- `PYTHONDONTWRITEBYTECODE=1 python3 harness/gates/lesson-application-test.py` from the repository root must pass through guidance, synthetic closeout, and completion-state scenarios. Add named `run_current_archive_guidance_controls` assertions: current guidance passes; removing either current run/audit path requirement or replacing it with its obsolete root fails. Retain the reversed missing-human-response prohibition control and all existing provenance, independent-evaluation, owner-evidence, exact-scope, duplicate, and protected-completed-specification scenarios.
- Inspect the setup and assertions, not only test names or green summaries. Capture the starting historical-input hashes and compare after verification; inspect the cumulative changed-path list to confirm the implementation is limited to the two test files. Static tests do not establish live agent compliance.

Standard project checks:

- Harness-only changes require no application builds, project tests, Checkstyle, or API generation.
- For Markdown changes, inspect structure, keep prose unwrapped, and run `git diff --check`.
- Before any commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root and rerun `git diff --check`. Do not format historical records or unrelated plan rows.

## One-time manual verification

None. Repository-input inspection and deterministic fixtures cover this bounded test repair; live agent runtime is not tested or claimed.

## Acceptance criteria (the Evaluator judges)

- Both normal suite invocations pass against the current layout without changing the historical inputs; the archive-index and guidance controls reject the named isolated invalid variants.
- Archived runs remain recognizable as incomplete, and `awaiting-human` remains distinct from done. Existing invocation retention and lesson/human-acceptance safeguards remain executable and unchanged in meaning.
- Only the two authorized test files change in the implementation; no archive migration, historical rewrite, scope expansion, application change, or live-runtime assurance is introduced.
- Proposal 1 remains tracked until an independent pass verifies both current owning files. At accepted closeout, reconcile only this exact association with resolving ticket and owner links; failed, stopped, awaiting-human, partial, ambiguous, or unverified work remains tracked or unresolved. Retries create no duplicate association or status entry.

## Optional: Specification changes

None.
