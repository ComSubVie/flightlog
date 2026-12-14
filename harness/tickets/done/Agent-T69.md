# Agent-T69. Authorize paused-run ticket amendments

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/roles/evaluator.md",
    "harness/roles/orchestrator.md",
    "harness/scripts/run-ticket.mjs",
    "harness/scripts/run-ticket.node-test.mjs"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["node", "--check", "harness/scripts/run-ticket.mjs"]
    },
    {
      "cwd": ".",
      "argv": ["node", "--test", "harness/scripts/run-ticket.node-test.mjs"]
    }
  ]
}
```

## Intent

The lifecycle runner binds a run to the ticket bytes at start. An owner-approved ticket amendment during a pause therefore fails the normal binding check, even when the owner has authorized continuation. The run needs an auditable way to accept the exact amendment without losing its original evidence or reusing stale checks and verdicts.

### Source

Source: `Dev-T27-20261209-171349`, `harness/lessons/lesson-Dev-T27-20261209-171349.md`, Proposal 1: “records repeated `ticket specification changed since start` failures, including at closeout”; the proposal also identifies different implementation SHAs in the human-acceptance and later evaluation records. The authoring `HEAD` was `7426554885cae66c985123364feb2cb06c75f480`; the source inspection also used existing uncommitted changes in the working tree.

## Scope and contract

- Change only the five implementation paths in the profile. This is a full-lane, tool-managed paused-run amendment path, not general revision, failed-run continuation, or blocking-child automation. Do not add dependencies or change application behavior. Prerequisites: none.
- Keep the start-time `ticket.snapshot.md` bytes and original `state.ticketHash` as immutable run-start evidence. Add an append-only amendment record in the ignored run folder; do not overwrite completed human-acceptance records, prior amendments, checks, or verdicts. The active ticket hash must be derived from and validated against the original hash and the ordered amendment chain, not installed by simply replacing the original hash.
- Require the existing owner-response process to approve the exact proposed ticket bytes. The completed decision must identify the run and ticket and cite both the current prior SHA-256 ticket hash and proposed SHA-256 ticket hash. A general continuation instruction, an unanswered or conflicting decision, or approval of different bytes is not authorization. Preserve the completed response and cite it in the amendment record. The gate checks recorded authorization; it does not prove a person's identity cryptographically.
- Add a narrow runner command or path for the Orchestrator to register an amendment to a paused tool-managed full run. Before appending anything, validate the paused run and its branch, ledger and recorded state; the current chain and prior hash; the completed authorization; and the ticket commit and its actual ticket bytes. Require the committed proposed hash to match the approved hash. Verify the commit belongs to the run branch and that its change is limited to the ticket and any separately authorized ledger lifecycle change. Do not treat the ticket commit or a pause ledger commit as an implementation commit. Check the actual Git diff, not only a supplied path list.
- Record the run and ticket IDs, prior and proposed hashes, ticket commit SHA, authorization record reference, and ordering in each amendment entry. Retain the original snapshot and enough exact evidence to validate every link in the chain on later commands. Reject missing, altered, reordered, replayed, or inconsistent chain evidence. A subsequent amendment needs a new exact owner decision against the then-active hash. Repeating registration must not add a duplicate entry.
- Initially reject any amendment that changes the execution profile, scope paths, scope-gate allowances, or required checks. Compare the relevant declarations and requirements against the active ticket, including the profile, additional implementation and closeout paths, and required mechanical and manual checks. If the runner cannot establish that these boundaries are unchanged, stop for a separately scoped run or owner disposition; do not silently broaden the run. The Orchestrator also reviews the complete text for scope or check changes before seeking authorization. Ordinary requirement text may be amended within those boundaries.
- Update binding, changed-path, fingerprint, and closeout validation only as needed for the validated ticket and ledger commits. Continue to reject unrecorded ticket edits, unrelated changes, stale target or branch state, and implementation drift. Do not grant the ticket path as an implementation profile path or waive existing gates. Preserve the current one-implementation-commit limitation; an implementation revision still needs owner disposition.
- After each registered amendment, invalidate prior successful check and Evaluator approval for closeout. Rerun all required checks and obtain a fresh independent Evaluator judgment against the active ticket. Bind both successful check evidence and the full-lane approval to the active ticket hash and exact implementation SHA. The approval must reflect a substantive verdict, not merely passing commands. Earlier checks and verdicts remain historical evidence, not acceptance for the amended ticket.
- Before explicit human-acceptance closeout of a tool-managed run, compare the SHA in the completed acceptance record with the current implementation SHA. Add a narrow runner validation path used by the Orchestrator for this comparison; it must not itself grant acceptance or automate human-acceptance closeout. Reject a missing, ambiguous, or stale SHA. Any later implementation change requires renewed explicit human confirmation tied to its new SHA; never infer that acceptance carried forward. Preserve the prior completed record and use the existing numbered-record process. This does not turn human acceptance into an Evaluator pass.
- Update `harness/roles/orchestrator.md`, `harness/roles/evaluator.md`, and `harness/README.md` to describe the actual supported commands, owner decision, protected boundaries, chain, fresh evidence, SHA check, and remaining limitations. Reconcile the existing same-run amendment and tool-managed pause instructions without changing the manual workflow. Keep run-specific records in the ignored run folder.

### Lesson provenance

- `harness/lessons/lesson-Dev-T27-20261209-171349.md`, Proposal 1: pending; not applied.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T69.md`
- `harness/tickets/done/Agent-T69.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/roles/evaluator.md`
- `harness/roles/orchestrator.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`

These are exact paths already supported by the current scope gate. No gate extension is assigned.

## Mechanical checks

The Implementor runs these checks and the independent Evaluator reruns them. Add the named scenarios to `harness/scripts/run-ticket.node-test.mjs`, using its temporary repositories and public CLI. Keep synthetic records out of the real run folder.

Durable automated tests:

- `authorized-amendment-chain`: pause a committed full-lane fixture, record an exact owner decision, commit an in-boundary ticket amendment, register it, rerun checks, and supply a fresh independent approval. Assert the original snapshot, original hash, and completed human record are unchanged; the entry cites the exact hashes, ticket commit, and decision; and closeout uses the amended ticket and succeeds. Register a second approved amendment and verify the ordered chain and active hash. A duplicate registration must not append another entry.
- `amendment-authorization-and-binding`: separately reject a missing, blank, conflicting, or general continuation decision; a decision for another run or ticket; wrong or stale prior and proposed hashes; an uncommitted or different ticket; a commit outside the run branch; and a commit containing unrelated changes. Reject altered, missing, reordered, and replayed chain evidence. Assert failure leaves the snapshot, completed human record, journal, implementation commit, and closeout state unchanged. The exact approved amendment is the positive control.
- `amendment-boundaries`: independently change the execution profile, a scope path, an implementation or closeout allowance, a required mechanical check, and a required manual check. Each is rejected even with an owner decision for its exact hash. An ordinary requirement-text amendment with those boundaries held fixed is accepted. Verify unrecorded edits still fail `check`, `commit`, and `closeout`; retain the existing unamended full and lightweight success cases.
- `amendment-evidence-freshness`: after an authorized amendment, try closeout with the previous successful check and approval, then with only a fresh check and the old approval, and then with a fresh approval for the wrong hash or implementation SHA. Each fails before closeout mutation. A fresh check and substantive Evaluator approval for both active hash and current implementation SHA succeeds. Also reject a failed check rerun and subsequent ticket or implementation drift. Update the existing exact-approval and learning-closeout fixtures for any changed approval format without removing their rejection assertions.
- `human-acceptance-sha-freshness`: exercise the new validation path with a completed explicit acceptance for the current implementation SHA, then with missing, ambiguous, and different SHAs. Simulate a later implementation change and assert the earlier acceptance cannot authorize closeout. In a separate synthetic fixture representing an owner-directed recovery with a new current implementation SHA, a new numbered, explicitly completed confirmation for that SHA passes the SHA gate while leaving the earlier record unchanged. This gate alone must not produce an Evaluator pass or a done outcome; the test does not add automated revision support.

Required commands and review:

- Run `node --check harness/scripts/run-ticket.mjs` and the complete `node --test harness/scripts/run-ticket.node-test.mjs`, not a filtered subset.
- Review the three updated guides against the public CLI scenarios, including owner-response provenance, supported paused state, immutable evidence, SHA binding, and limitations. Confirm they do not claim cryptographic identity verification or automated human acceptance.
- Harness-only work requires no backend or frontend project builds or application tests.
- Before each Markdown commit, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in that commit>"`. Review the changed Markdown structure and exact path list; run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The temporary-repository CLI scenarios cover the gates; guide review is a source review, not human-only acceptance.

## Acceptance criteria

- A paused full-lane run can register an exact owner-approved, committed ticket amendment and a later separately approved amendment while preserving the original snapshot, original hash, and completed human records. The active hash follows the validated ordered chain. `authorized-amendment-chain` proves the allowed path.
- Missing or mismatched authorization, hashes, commits, run state, or chain evidence cannot register an amendment or cause closeout. Unrecorded ticket edits remain rejected. `amendment-authorization-and-binding` and `amendment-boundaries` cover the failures and allowed controls.
- Profile, scope path, allowance, and required-check changes are rejected for separate disposition; no unrelated scope or lifecycle protection is weakened. `amendment-boundaries` and the existing full and lightweight regressions cover these boundaries.
- Closeout after an amendment requires fresh successful checks and a fresh independent Evaluator approval bound to both the active ticket hash and implementation SHA. Stale or failed evidence and later drift cannot authorize it. `amendment-evidence-freshness` proves these cases.
- Explicit human-acceptance closeout requires acceptance of the current implementation SHA. A later implementation change needs renewed explicit confirmation, with completed records preserved; the SHA gate neither grants acceptance nor creates an Evaluator pass. `human-acceptance-sha-freshness` proves these cases.
- The role and README guidance matches the supported behavior and limits. The complete named runner checks, Markdown review, and whitespace checks pass; unrelated behavior remains unchanged.
- After an independent passing evaluation, the Orchestrator reconciles the exact lesson association against the current owning documents and verifies the ticket and lesson links. Failed, stopped, awaiting-human, partial, ambiguous, or unverified work remains unresolved; retries must not duplicate the association.
