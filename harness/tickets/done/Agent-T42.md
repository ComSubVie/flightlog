# Agent-T42. Parse all ticket groups in token-cost validation

## Intent

The token-cost regression reports `missing ticket row` even though the omitted specifications have plan rows: its table reader stops at the blank line after the Agent group. Restore complete live ticket validation without reformatting the ledger or weakening independent inventory, historical preservation, and accounting checks.

Source: pre-authoring repository revision `7cd91f9c8588060881d3c7a64a5d60fbed9cb776`; `harness/lessons/lesson-Agent-T39-20261111-1854.md`, Proposal 2; prompting evidence `harness/runs/Agent-T39-20261111-1854/evidence/adjacent-suites-base-vs-impl.txt`, with disposition in that run's `run.log` and `evaluator-verdict-1.md`. Authoring inspection of `text_table_rows`, `live_fixture`, and the complete current `harness/plan.md` confirms that the reader omits Feature, Bug, and Dev continuation rows. A fresh normal invocation reproduces the failure. Existing growth/rejection scenarios mutate parsed row lists and do not test this source-layout boundary.

## Scope and contract

- Change only `harness/gates/token-cost-test.py` as the implementation deliverable. Keep its normal invocation, standard-library-only approach, importable `resolve_ticket` and `display_total` interfaces, and accounting semantics. No role, template, usage-guidance, gate, application, or product-specification change is needed.
- Parse live one-off ticket rows across all current groups in the Tickets section, including the current single-header, blank-separated continuation layout. Preserve all five canonical one-off types, including future valid Optimization rows after Dev. Accept the current standalone trailing pipe separator as layout, not a ticket row. Do not interpret prose, the legacy-mapping table, or Compliance definitions/ledger as one-off ticket rows. No new Markdown table format is required.
- Continue validating exactly one canonical row per independently discovered open/done specification, resolving exact links, matching lifecycle status and open/done location, four data cells, and valid cost displays. A later-group missing, duplicate, malformed, unexpected, or mislinked row must still fail. Adding valid tickets or moving an open specification to done with its normal row transition must not require updating a hardcoded count or whole-live-plan fingerprint.
- Keep generic archive/ledger table reading and the pinned historical snapshot semantics intact. Preserve `HISTORICAL_REVISION`, `PLAN_COSTS`, `ARCHIVE_COSTS`, `INTEGRITY_SHA256`, `METRICS_FIXTURE`, `EXPECTED_CLOSEOUTS`, incomplete Agent-T6/T7 provenance, and all existing accounting/negative controls as executable checks. Do not replace expected membership with values derived solely from the plan under test, skip preservation assertions, or convert unknown usage to zero.
- Add complete-source grouped-plan tests in this same reusable test file. Feed the entire current plan to the parser, including surrounding and trailing context, and retain its exact repository-path provenance; derive focused mutations from that complete input. Synthetic additional layouts must retain full Tickets-section and adjacent-table context rather than testing an isolated matching row.
- Do not modify the plan's text, formatting, rows, links, or costs to make parsing pass; normal lifecycle updates remain Orchestrator-owned. Do not edit historical runs, lessons, archive indexes, completed specifications, metrics, token values, or any other test file. Stop and report an additional failure requiring changes outside the declared test file.
- Proposal 2 stays `tracked, not applied` until independent evaluation passes and the current owning test file is verified. The exact lesson allowance below authorizes only this proposal's Application Status entry at accepted closeout; preserve Proposal 1 and unrelated content.
- Prerequisites: local Python 3, Java source execution, Git, and the existing pinned historical objects/inputs. Agent-T33 already separated live validation from frozen history; this distinct repair fixes grouped source parsing, not that completed ticket's historical-count work. Agent-T41 repairs different test files and is not a dependency. No inter-agent dispatch or human-only acceptance is required.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T39-20261111-1854.md`, Proposal 2.

### Scope-gate allowances

- `harness/gates/token-cost-test.py`
- `harness/lessons/lesson-Agent-T39-20261111-1854.md`

These exact paths are already declarable. Do not change the gate or add a prefix allowance. Reusable scenarios belong in the existing test file; per-run output belongs in the active run's `evidence/`, not the implementation commit.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `PYTHONDONTWRITEBYTECODE=1 python3 harness/gates/token-cost-test.py` from the repository root must pass and execute live validation, frozen historical preservation/provenance, accounting fixtures, and scope checks, including the following new named scenarios.
- `test_grouped_plan_source_fidelity`: parse the complete current plan against the independent specification inventory. Assert rows in every present group are retained, the actual blank-separated continuation layout and trailing separator are accepted, and surrounding legacy/Compliance tables are excluded. Exercise a complete contextual fixture with all five one-off types using the current layout. Prove valid growth and open-to-done transitions still pass without changing historical expectations.
- `test_grouped_plan_rejections`: mutate complete contextual source fixtures one case at a time in a group after the first. Assert rejection of a missing row, duplicate ID across groups, row without a specification, wrong/missing link, missing/extra data cell, invalid cost display, and status/location mismatch. Include a truncated source variant that loses later groups and a wrong-section variant that places a required ticket only outside Tickets; neither may satisfy membership.
- `test_grouped_plan_history_and_boundaries`: assert the pinned snapshot still satisfies unchanged fingerprints, costs, and provenance; ordinary extra live rows do not alter historical expectations. Keep existing historical missing-object/input, aggregation, duplicate-run, alias/suffix, audit-exclusion, and unknown-usage controls running. Preserve the current archive and Compliance table parsing behavior.
- `PYTHONDONTWRITEBYTECODE=1 python3 harness/gates/ticket-type-contract-test.py` must continue to pass unchanged, including synthetic Optimization resolution and aggregation through the imported helpers.
- Inspect the raw-source parser fixtures and assertions and the cumulative changed-path list. A green test that only appends already-parsed rows is not proof of grouped parsing; the implementation path list must contain only the authorized token-cost test file.

Standard project checks:

- Harness-only changes require no application builds, project tests, Checkstyle, or API generation.
- For Markdown changes, inspect structure, keep prose unwrapped, and run `git diff --check`.
- Before any commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root and rerun `git diff --check`. Do not format historical records or unrelated plan rows.

## One-time manual verification

None. Complete-source parsing and deterministic negative controls provide the bounded acceptance evidence; live agent runtime is not tested or claimed.

## Acceptance criteria (the Evaluator judges)

- Live validation consumes all supported ticket groups from source while excluding non-ticket sections, and accepts valid growth/closeout without a fixed current cardinality.
- All named grouped-source positive and isolated negative controls execute and produce their prescribed outcomes; normal token-cost and ticket-type regression invocations pass.
- Independent membership, exact links/status, cost conventions, immutable historical expectations, and accounting/provenance assertions remain enforced. The ledger, historical records, other tests, application behavior, and scope gate remain unchanged.
- Proposal 2 remains tracked until independent passing evaluation verifies the current owning file. At accepted closeout, reconcile only this exact association with resolving ticket and owner links; failed, stopped, awaiting-human, partial, ambiguous, or unverified work remains tracked or unresolved. Preserve Proposal 1; retries create no duplicate association or status entry.

## Optional: Specification changes

None.
