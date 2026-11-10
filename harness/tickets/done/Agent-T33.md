# Agent-T33. Reconcile token-cost live-index validation with the current plan

## Intent

The accepted Agent-T27 evaluation identified a non-blocking, pre-existing failure in `python3 harness/gates/token-cost-test.py`: its first live-index assertion expects 25 ticket rows, but the plan already contained 44 before Agent-T27. Restore useful live-index validation without replacing one stale row count with another, rewriting historical token-cost evidence, or changing the passing synthetic Optimization aggregation behavior. This is a separate Agent harness-test follow-up, not a correction to Agent-T27's accepted work.

Source: repository revision `676a295bce81176272cef1581bf4a9892e8e7e35`; accepted review `harness/runs/Agent-T27-20261110-0950/evaluator-verdict-1.md`; exact failure evidence `harness/runs/Agent-T27-20261110-0950/evidence/token-cost-test.txt`; accepted scope `harness/tickets/done/Agent-T27.md`; current assertions `harness/gates/token-cost-test.py`; synthetic coverage `harness/gates/ticket-type-contract-test.py`. Agent-T27 implementation `45f7b806dc2572cf57332bec55bb26a302b599eb` and its parent `c61bca15f88b69e23e6374307d939d3876fb5b00` each have 44 ticket rows and identical token-cost test contents.

## Scope and contract

- Change only `harness/gates/token-cost-test.py`. Keep its existing invocation and importable `resolve_ticket` and `display_total` interfaces and accounting semantics. No role, template, scope-gate, application, product/API specification, or usage-guidance change is needed.
- Separate mutable live-index validation from the original historical snapshot assertions. Derive live plan membership from all current open and done one-off specifications, independently of the plan rows being validated; exclude Compliance definitions and retired aliases from that inventory. Require exactly one row per canonical specification, unique IDs, the four-column table shape, resolving specification links, and the existing `DISPLAY` cost convention. Do not hardcode 25, 44, 45, a maximum ticket ID, or an exact whole-live-table fingerprint. This ticket's creation adds a row, and ordinary later ticket additions and accepted closeouts must not require refreshing a baseline.
- Preserve `PLAN_COSTS`, `ARCHIVE_COSTS`, all four `INTEGRITY_SHA256` values, `METRICS_FIXTURE`, `EXPECTED_CLOSEOUTS`, and the incomplete Agent-T6/T7 usage counts and provenance expectations without changing their data. Keep their assertions executable, not skipped or replaced with values calculated from the data under test. Validate frozen plan, Compliance ledger, and archive snapshots against immutable revision `7e0402f6fff8f4d81ef7bfcad927c7f2902afbc0`, whose 25 plan rows, 13 run rows, four audit rows, cost maps, and four preservation fingerprints match these fixtures. Read historical files through Git without checkout, reset, or worktree mutation; interpret historical links in that same revision. Missing snapshot objects or required historical inputs must fail with an actionable diagnostic, never silently skip coverage or substitute HEAD.
- Apply historical cardinality, cost reconstruction, Agent-T8 closeout normalization, and non-cost preservation fingerprints to that frozen snapshot rather than to today's mutable indexes. Keep live run/audit indexes structurally checked with resolving evidence links and valid cost displays, without asserting their old total row counts or the old Compliance ledger fingerprint against today's ledger. Authoring inspection found 17 live archived runs, eight audits, and changed live fingerprints; these are the same frozen-versus-live coupling, not authorization to reconstruct new costs or edit index records.
- Keep the incomplete Agent-T6/T7 provenance check executable by reading its eight existing records at their current exact locations under `harness/runs/archive/runs/` with the existing run basenames and filenames. Their expected counts and estimate text were verified readable there. Do not infer complete totals from partial Orchestrator estimates or fabricate missing historical inputs. This bounded read-location adjustment is not an archive migration.
- Retain actual/estimated aggregation, missing/ambiguous usage as `not recorded`, failed-attempt plus continuation accounting exactly once, duplicate-run rejection, explicit legacy alias resolution, similar-suffix isolation, audit exclusion, and exact scope-gate coverage. Preserve synthetic Optimization behavior in the unchanged `harness/gates/ticket-type-contract-test.py`: known open/done IDs resolve, an unknown ID does not, and distinct tickets produce `375 tokens (estimated)` and `900 tokens (actual)`.
- Do not edit historical specifications, runs, lessons, costs, metrics, provenance, closeout records, archive indexes/layout, or the Compliance ledger. In particular, leave Agent-T27's accepted specification, plan row, run log, evidence, and verdict unchanged. Normal run records and this ticket's lifecycle status remain Orchestrator-owned; the Implementor must not edit the plan to make the test pass. Stop and report any failure requiring changes beyond the declared test file.
- Prerequisites: local Python 3, Java source execution, Git, and the pinned historical objects must be available. They were available at authoring. No inter-agent dispatch or human-only acceptance is required. Agent-T14 is not a dependency or duplicate: its actual token-cost scope is reading relocated archive indexes, not repairing this baseline mismatch. Do not perform or preempt that relocation.

### Lesson provenance

- None. This ticket comes from the user's explicit request to track the accepted Agent-T27 evaluator's non-blocking finding. All 44 existing open/done specifications and the plan were inspected; no exact matching follow-up was found, including Agent-T14 and the completed original token-cost ticket Agent-T8.

### Scope-gate allowances

- `harness/gates/token-cost-test.py`

No additional implementation paths are authorized. The current gate already supports this exact declaration; do not broaden it. New durable scenarios belong in this same reusable test file. Per-run command output and diagnostics belong only in the active run's `evidence/`, not the implementation commit.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/token-cost-test.py` from the repository root; require exit 0 and execution of live validation, frozen historical preservation/provenance, accounting fixtures, and scope checks. Retain the following named durable scenarios in that file and execute them from its normal entry point.
- `test_live_plan_growth`: validate the actual live plan against the independent specification inventory; also validate disposable/in-memory plan-and-inventory fixtures after adding a valid one-off ticket, including an Optimization ticket, and after moving an open specification to done with its matching plan link/status. Assert valid growth and closeout are accepted without changing any historical fixture, while historical and live validation remain distinct.
- `test_live_plan_rejections`: mutate those fixtures one case at a time; assert rejection of a missing ticket row, duplicate canonical ID, unexpected row without a specification, missing or wrong specification link, missing cost cell, and invalid cost display. Assert `not recorded` is accepted as unknown usage, not converted to zero. Do not let expected membership come solely from the plan being tested.
- `test_historical_snapshot_integrity`: assert the pinned tables still match the unchanged historical counts, cost maps, and fingerprints, including the existing valid/invalid Agent-T8 lifecycle matrix. Use isolated negative controls to prove a changed historical cost or non-cost field is rejected, and an unavailable pinned revision or historical evidence file fails explicitly rather than skipping or using the live tree. Assert extra valid live archive rows and ordinary live ledger updates do not alter the frozen expectations. The existing incomplete Agent-T6/T7 provenance scenario must read all eight current archived inputs and continue to classify their partial usage as `not recorded`.
- Keep `test_contract_and_fixtures`, `test_plan_closeout_preservation`, `test_incomplete_t6_t7_provenance`, and `test_exact_scope_gate` running with their applicable frozen/live inputs. Their existing observable accounting, lifecycle, provenance, and gate assertions listed in Scope and contract must remain effective; no catch-and-ignore, unconditional success, or weakened expected values.
- Run `python3 harness/gates/ticket-type-contract-test.py`; require its existing synthetic Optimization resolution and `375 tokens (estimated)` / `900 tokens (actual)` assertions to pass unchanged. Its static/synthetic checks do not establish live agent behavior.
- Run `java harness/gates/commit-scope.java --self-test`. Also retain the token-cost test's exact-path gate scenarios: the declared test path succeeds, the same path without its declaration fails, and a declared neighboring test filename fails. Authoring probes confirmed these outcomes; a directory-prefix declaration also fails.
- Verify preservation against the implementation base with `git diff --name-only <implementation-base>...HEAD` and `git diff --check <implementation-base>...HEAD`: the implementation commit changes only `harness/gates/token-cost-test.py`. Review the diff and compare the preserved fixture objects with that base; no historical artifact, live index, Agent-T27 record, or synthetic Optimization test is changed. Keep these reports in the active run evidence.

Standard project checks:

- Harness-only test changes require no application builds, backend/frontend test suites, Checkstyle, or API generation.
- Run `git diff --check` and inspect the exact changed-file list before commit.
- No Markdown implementation change is authorized. If a separate authorized refinement adds changed Markdown, keep prose paragraphs/list items unwrapped per `.prettierrc.json`, confirm `frontend/node_modules/.bin/prettier` is executable, run `make -o install format-markdown FILES="<exact repo-relative changed Markdown paths>"`, inspect structure, and run `git diff --check` before its commit. Do not format historical evidence.

## One-time manual verification

None. Repository fixtures, read-only Git snapshot checks, and exact changed-path/fixture comparisons are executable by both Implementor and Evaluator with their documented tools. No live agent behavior is being claimed.

## Acceptance criteria (the Evaluator judges)

- The normal token-cost command passes against the current live plan, including this follow-up row, and durable growth/closeout scenarios prove the test no longer freezes the number or historical lifecycle state of live tickets.
- Live membership, links, uniqueness, table shape, and cost-format failures are still detected by the named negative scenarios; the fix is not deletion or bypass of validation.
- The original historical costs, fingerprints, accounting fixtures, partial-usage provenance, and Agent-T8 preservation cases remain unchanged and checked against explicitly identified inputs. Missing historical data fails visibly. No fixture is rebased to today's mutable contents.
- Synthetic Optimization aggregation and all retained accounting, audit-separation, legacy-resolution, duplicate-run, and exact-scope scenarios pass. Static/synthetic results are not presented as runtime agent compliance.
- Only the authorized test file changes in the implementation commit. All existing plan rows, historical artifacts, Agent-T27 acceptance/closeout records, archive layout, and accounting rules remain unchanged. The authoring of this ticket alone is not a claim that the finding is fixed.

## Optional: Specification changes

None.
