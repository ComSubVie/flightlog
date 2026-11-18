# Legacy Preview Token State Binding

A merge preview token should bind the authenticated identity, exact input bytes, operation mode, and affected state.

## What Happened

In FlightLog Feature-T12 run `Feature-T12-20261118-1311`, the Implementor bound preview tokens to user identity, merge mode, the complete file digest, and a fingerprint of all six collections and their relationships; the Evaluator verified the token checks and public regressions for file, identity, and state mismatches.

## Takeaway

For a preview-then-commit merge, bind the token to the authenticated user, exact uploaded bytes, selected mode, and complete affected-state fingerprint, then revalidate those values before applying writes. Test changed files, users, and state through the public operation.

## History

- 2026-11-18 (FlightLog/Feature-T12, run `Feature-T12-20261118-1311`, Implementor discovery and Evaluator verification): initial.
