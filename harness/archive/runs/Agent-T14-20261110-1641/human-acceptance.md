# Human acceptance — Agent-T14

This record preserves the human decisions authorizing this decision-bearing continuation. It does not imply ticket acceptance. Prior paused run records remain unchanged.

## Run identity

- Canonical ticket ID: Agent-T14
- Originating run ID: Agent-T14-20261110-1641
- Pause kind: unresolved required decision
- Relevant implementation commit (or `none`): `b4470f3e7aaf1cbbf6b06f2f49436702b7127a79`

## Prior decision: six ticket-link repairs

- Prior paused run ID: Agent-T14-20261110-1618
- Prior human-acceptance record: `harness/runs/Agent-T14-20261110-1618/human-acceptance.md` (preserved unchanged)
- Human response: The user stated: “The owner explicitly authorized the six exact target-only repairs in `archive-link-repairs-review.txt` as a T14-specific exception. Document the authorization and exact targets in the active run evidence, preserve all surrounding/historical content, and continue the migration under the ticket scope and all remaining workflow gates. Do not broaden repairs beyond those six. Keep implementation, archive-maintenance, and closeout commits within the required separation. If the role-contract conflict requires a permitted ticket-scoped update to `harness/roles/archiver.md` for durable consistency, make only the narrow documented clarification, independently gate/test it, and include it in evaluation; do not silently proceed without recording the human authorization.”
- Human disposition: Exactly the six target-only substitutions enumerated in `harness/runs/Agent-T14-20261110-1618/evidence/owner-authorization.md` are authorized for Agent-T14. Preserve surrounding and historical content; do not apply any other ticket-link repair.

## Prior decision: Compliance table Run cells

- Prior paused run ID: Agent-T14-20261110-1618
- Prior human-acceptance record: `harness/runs/Agent-T14-20261110-1618/human-acceptance.md` (preserved unchanged)
- Human response: The user stated: “The owner authorizes a bounded amendment to open Agent-T14 ticket for exactly the four `Compliance checks` table Run-cell href changes listed in `human-acceptance.md`, preserving all other cells, statuses/results, descriptions, cadence, and timestamps. Apply the precise amendment to the authoritative open ticket under its declared scope, verify the ticket change meets scope/commit gates and keep appropriate evidence; then continue the migration and all remaining tests/evaluation/closeout gates. Do not edit plan rows outside those four Run-cell targets or generalize the authorization.”
- Human disposition: This authorizes amendment of open `harness/tickets/Agent-T14.md` to identify the existing `Compliance checks` table rows Compliance-01 through Compliance-04, name each editable non-`Status` cell as `Run`, and state only the exact href target replacements below. It does not authorize editing the plan yet; that occurs only after the amendment is committed and independently verified. Preserve every other plan cell, status, result, description, cadence, timestamp, and row.
- Amendment result: Committed in `804f23c81c2ff6fa52e9112f112cd03d8ca7dd72`; independently verified to change only the authorized open ticket path, and the exact declared ticket allowance passed the commit-scope gate. Evidence: `evidence/ticket-amendment-verification.md`, `evidence/ticket-amendment-changed-paths.txt`, and `evidence/ticket-amendment-allowances.txt`.

## Exact authorized plan-cell changes

In the existing `Compliance checks` table in `harness/plan.md`, change only the `Run` cell href targets for these exact rows:

- Compliance-01: `runs/archive/audits/Compliance-01-20261109-0847/report.md` → `archive/audits/Compliance-01-20261109-0847/report.md`
- Compliance-02: `runs/archive/audits/Compliance-02-20261109-0850/report.md` → `archive/audits/Compliance-02-20261109-0850/report.md`
- Compliance-03: `runs/archive/audits/Compliance-03-20261109-0901/report.md` → `archive/audits/Compliance-03-20261109-0901/report.md`
- Compliance-04: `runs/archive/audits/Compliance-04-20261109-0911/report.md` → `archive/audits/Compliance-04-20261109-0911/report.md`

The committed-baseline and implementation-entry plan byte snapshots are [`evidence/plan-committed-baseline.md`](evidence/plan-committed-baseline.md) and [`evidence/plan-implementation-entry.md`](evidence/plan-implementation-entry.md), with identical SHA-256 values recorded in [`evidence/archive-before-inventory.json`](evidence/archive-before-inventory.json). No non-Status plan-row changes may be made beyond the four named `Run` cell href targets.

## Continuation

- Prior paused run IDs: Agent-T14-20261110-1552 and Agent-T14-20261110-1618
- Prior records: Both human-acceptance records are preserved unchanged at their original run paths.
- Prior response and disposition: The six exact ticket-link repairs remain authorized as recorded above. The four exact Compliance `Run` cell target changes are now authorized as recorded above. No authorization is inferred for any other ticket link or plan row/cell.
