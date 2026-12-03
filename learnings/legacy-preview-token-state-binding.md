# Legacy Preview Token State Binding

A merge preview token should bind the authenticated identity, exact input bytes, operation mode, and affected state.

## What Happened

In FlightLog Feature-T12 run `Feature-T12-20261118-1311`, the Implementor bound preview tokens to user identity, merge mode, the complete file digest, and a fingerprint of all six collections and their relationships; the Evaluator verified the token checks and public regressions for file, identity, and state mismatches.

In FlightLog Feature-T17 run `Feature-T17-20261119-2139`, public replacement regressions independently changed mode, date scope, and format and verified stale rejection without writes. A selected pilot removed after preview is a stale-state conflict, but authorization for every still-present selected pilot must be checked first so a foreign pilot remains a `403` rather than being hidden by stale handling. Implementor revision 2 and Evaluator 2 and 3 verified this precedence through public preview/commit tests.

In FlightLog Feature-T19 run `Feature-T19-20261120-2237`, Evaluator 1 found that count-only preview tests changed both the count and JPA `@Version`, so they did not prove the count was fingerprinted. Implementor pass 2 added public flight-transfer, versioned-backup, and legacy-backup cases that update only the count directly, verify the version stays unchanged, and prove stale rejection without writes or audits; Evaluator 2 verified the cases.

## Takeaway

For a preview-then-commit merge, bind the token to the authenticated user, exact uploaded bytes, selected mode, and complete affected-state fingerprint, then revalidate those values before applying writes. Test changed files, users, and state through the public operation.

For scoped imports, bind every explicit operation dimension that changes the plan, including file format, selected stable keys, and date bounds, and test each mismatch independently with valid equivalent inputs and complete no-write state comparisons. If a selected target disappears after preview, return the documented stale-state result only after checking authorization for all selected targets that still exist; keep that case separate from foreign-target denial tests.

When a newly fingerprinted field also coexists with a version field, test that field independently: change only it while holding the version and operation inputs constant, then verify the public stale rejection and no-write state. Otherwise the version change can make the token stale even if the new field is omitted from the fingerprint.

## History

- 2026-11-18 (FlightLog/Feature-T12, run `Feature-T12-20261118-1311`, Implementor discovery and Evaluator verification): initial.
- 2026-11-19 (FlightLog/Feature-T17, run `Feature-T17-20261119-2139`, Implementor revision 2 and Evaluator 2 and 3 verification): added scoped token dimensions and removed-target authorization/status precedence.
- 2026-11-21 (FlightLog/Feature-T19, run `Feature-T19-20261120-2237`, Evaluator pass 1 discovery, Implementor pass 2, Evaluator pass 2 verification): added isolation of co-versioned fingerprint fields.
