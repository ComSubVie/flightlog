# Agent-T37. Require source-faithful parser fixtures

## Intent

When Agent-T36 extended the Archiver to parse named historical run evidence, its positive fixture initially used synthetic Agent-T34 outcome wording and then a truncated version of the actual record. Both fixture versions passed the suite while the real record still failed, requiring additional implementation and evaluation rounds. Require source-faithful positive fixtures when ticket behavior depends on parsing named source records.

## Scope and contract

- Update only `harness/roles/implementor.md` and `harness/gates/implementor-guidance-test.py`, in addition to this ticket, its single plan row, and its normal closeout paths. Keep the guidance conditional on parser/validator behavior that depends on a named authoritative or historical record; do not make exact-source fixture work a requirement for unrelated tests.
- For an in-scope parser behavior, require at least one positive fixture preserving the complete relevant input record from the identified source, including any surrounding or trailing context that can affect parsing, or a test that feeds the complete source record to the parser. The fixture or test must retain source provenance so a reviewer can verify that the positive input is not synthetic, paraphrased, or truncated.
- Require focused negative controls for relevant missing, conflicting, truncated, or wrong-record evidence; include only cases applicable to the parser's contract. A passing test that checks only a matching fragment or manufactures a near-match must not be treated as proof that the named source record is accepted.
- Preserve existing Implementor boundaries, verification requirements, and project-specific evidence practices. This ticket changes workflow guidance and its static contract regression only; do not implement or alter application or archive behavior, historical run records, or other role contracts.
- The source proposal's Application Status remains `tracked, not applied` until an independent Evaluator pass and verified implementation in the current owning document.
- Prerequisites or dependencies: None.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T36-20261111-1220.md`, Proposal 1.

### Scope-gate allowances

- `harness/gates/implementor-guidance-test.py`
- `harness/lessons/lesson-Agent-T36-20261111-1220.md`
- `harness/plan.md`
- `harness/roles/implementor.md`
- `harness/tickets/Agent-T37.md`
- `harness/tickets/done/Agent-T37.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend `harness/gates/implementor-guidance-test.py` with a named positive contract case asserting the conditional trigger, complete parser-relevant source-input fidelity, source provenance, and explicit rejection of fragment-only or synthetic near-match evidence as proof. Add negative controls showing the requirement does not apply to unrelated tests and that applicable missing, conflicting, truncated, and wrong-record variants are called out where relevant.
- Run `python3 harness/gates/implementor-guidance-test.py`; the new named case and all existing Implementor contract regressions must pass. These static assertions verify written guidance only and do not establish live agent runtime compliance.

Standard project checks:

- This is a harness-only documentation and static-contract-test change; backend and frontend builds/tests and API generation do not apply.
- Before commit, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/roles/implementor.md harness/tickets/Agent-T37.md"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format the historical lesson or run evidence.

## One-time manual verification

None. The change is fully checked by the named static contract regression; live agent runtime dispatch is not required or claimed.

## Acceptance criteria (the Evaluator judges)

- The Implementor role gives conditional, actionable guidance to preserve complete parser-relevant source records in positive fixtures, retain verifiable source provenance, and avoid treating synthetic, paraphrased, truncated, or fragment-only near-matches as proof.
- The durable static regression covers the applicable positive and negative guidance and confirms unrelated tests do not inherit the requirement; all named checks pass.
- Application Status for Proposal 1 links this ticket as tracked, not applied until an independent pass and verified change to the current owning document. Both the ticket and lesson links resolve; retries do not create duplicate tickets or status entries.
- No application behavior, historical run evidence, or unrelated workflow guidance changes.

## Optional: Specification changes

None.
