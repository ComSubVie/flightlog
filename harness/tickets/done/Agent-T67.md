# Agent-T67. Include verified learning topics in lifecycle closeout

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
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
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    }
  ]
}
```

## Intent

The shared lifecycle runner blocks required technical learning capture. After evaluation, `check` treats new or updated learning topics as undeclared implementation paths. Closeout also requires all changed paths to equal the implementation path set and commits only the plan and ticket move. The Orchestrator must instead include verified learning topics as tracked closeout output.

This is a blocking child for Dev-T26 (`harness/tickets/Dev-T26.md`): Dev-T26 depends on Agent-T67 before its closeout can resume. Its Docker implementation is independently accepted; the blocker is the shared learning-closeout requirement, not Docker behavior.

### Source

Source: Owner request for the Dev-T26 blocking child, with the demonstrated runner failure “changes outside the profile paths” for tracked learning topics; authoring revision `609e1c601da41dce451c9f68d1e289b884d467c9`, captured with `git rev-parse HEAD` immediately before authoring. Verified at that revision: `harness/roles/orchestrator.md:29-33` requires reconciliation and tracked learning closeout; `harness/scripts/run-ticket.mjs:1614-1622` applies implementation-only checks after commit; `harness/scripts/run-ticket.mjs:2111-2124` requires the original fingerprint and implementation-only path set; `harness/scripts/run-ticket.mjs:2194-2241` gates, stages, and verifies only plan/ticket closeout paths.

## Scope and contract

- Change only the runner, its existing public-CLI Node test file, and the runner usage guide listed in the execution profile. Follow the existing learning contract in `learnings/README.md` and Orchestrator ownership; do not change either contract.
- Add a narrow full-lane closeout path for new or updated regular, non-symlink topic files matching exactly `^learnings/[a-z0-9]+(?:-[a-z0-9]+)*\.md$`. Validate paths before granting the exception. Nested paths, other extensions, invalid names, traversal, symlinks, deletions, and renames are not learning-closeout outputs. `learnings/README.md` is not a topic and gains no permission from this exception.
- Keep implementation paths separate from closeout topic paths. Before implementation commit, `check` and `commit` must reject pending topic changes. Do not allow topic files to become implementation deliverables by listing them in an execution profile, in either lane. Keep ordinary declared implementation Markdown supported. No wildcard or directory allowance is added.
- For a committed full-lane run, let `check` validate pending closeout topics without treating them as implementation scope spill. Include their exact paths and bytes in fresh check evidence. Closeout still requires a substantive independent passing evaluation and the existing approval record bound to the exact implementation SHA. Passing checks alone must not grant acceptance or learning-content approval. The Orchestrator still verifies candidates, attribution, references, deduplication, and read-back.
- Preserve implementation freshness. Allow only the validated topic delta beside the existing tool-owned ledger change after implementation commit. All other fingerprint inputs and binding checks remain effective, including unchanged tracked files outside the implementation profile. Do not globally ignore `learnings/`, rebind approval to a different SHA, reuse stale checks, or weaken checks against commands changing repository inputs. A topic added or edited after a successful check requires a new successful check before closeout.
- Format and review the exact closeout Markdown files, scope-check every closeout path, and stage only the plan, both sides of the ticket move, and validated new/updated topics. Require a clean staged set on entry and an exact staged set before commit. Include topic paths in the closeout manifest and log the verified closeout SHA. Verify the closeout parent, complete changed-path set, tree, required Copilot trailer, committed topic bytes, and clean tree. Keep merge-parent, target-tip, trailer-range, merge-tree, and final clean-state checks; report `done` only after successful merge verification.
- Fail safely: invalid paths, stale evidence, implementation drift, unexpected staged files, bad approval, or failed formatting/gates must not move the ticket or create a closeout commit. If a commit or merge hook causes a later verification failure, preserve actual history and evidence, report the failure, and never report `done`.
- Update `harness/README.md` with the supported full-lane sequence: commit implementation, obtain independent acceptance, persist verified topics, rerun checks over the final inputs, and close out with revision-bound approval. Replace its unsupported-learning limitation with the bounded capability. Preserve its other unsupported-case limits.
- Exclude application changes, new dependencies, scope-gate or role changes, audit automation, lightweight learning-closeout support, general revision/continuation/blocking-child automation, and history rewriting. Keep the existing lightweight and full-lane no-topic workflows working.
- Historical prerequisites are complete: the owner authorized this blocker repair and chose to checkpoint verified parent learnings before child authoring. Dev-T26's accepted implementation is `de1347516bd4003079819818c9ab9d7fba51b325`; its two topics were checkpointed in `fa84a3be2f5d8e78344226abba520750377f54e1`; its in-progress row was checkpointed in `609e1c601da41dce451c9f68d1e289b884d467c9`. The child was authored on the clean Dev-T26 branch. Do not reimplement or amend the parent, alter those commits, or make parent recovery part of this child. Normal child branch setup and merge remain Orchestrator work.

### Lesson provenance

- None. This ticket comes from the demonstrated parent blocker and owner request, not a Learner proposal.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T67.md`
- `harness/tickets/done/Agent-T67.md`

Additional Orchestrator-closeout-only paths:

- None. Valid learning topics use the gate's existing built-in support, not implementation allowances.

Additional implementation paths:

- `harness/README.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`

No persistent gate extension is needed. Authoring-time synthetic path-list probes accepted these declared paths and a flat topic, and rejected nested, non-Markdown, invalid-name, traversal, and neighboring undeclared harness paths.

## Mechanical checks

The Implementor runs these checks; the independent Evaluator reruns them. Add focused durable scenarios to `harness/scripts/run-ticket.node-test.mjs`, using its temporary repositories and public CLI. Reuse its fixtures; do not write test learning topics or run evidence into the real checkout.

Durable automated tests:

- `full-closeout-with-learning-topics`: start a full-lane fixture, check and commit a declared implementation change, supply a passing approval for that exact SHA, then add a new valid topic and update an existing valid topic. Rerun `check` and close out. Assert that the implementation commit contains neither topic change, and the closeout commit contains exactly the plan, both ticket-move paths, and both topic changes with the checked bytes. Assert formatting and scope checks include the topics, the manifest/log records their paths and closeout SHA, the expected parent and trailer are present, and the verified no-ff merge finishes with a clean tree and `done`. Keep the existing full-lane and lightweight no-topic success tests as controls; with the fixture inputs and approvals held constant, the added/updated topics are the only new closeout output.
- `learning-path-validation`: table-test nested paths, `.txt` and `.MD` extensions, uppercase/underscore/empty/leading-hyphen/repeated-hyphen names, traversal where representable through the CLI, `learnings/README.md`, symlink topics or symlinked parents, and topic deletions/renames. Each must fail without a ticket move or closeout commit. Include a valid flat topic control. Test runner validation, not only the Java gate's lexical matching.
- `learning-topics-are-closeout-only`: for both full and lightweight lanes, reject a profile declaring a valid topic as an implementation path. With an ordinary valid profile, reject a pending new or updated topic during pre-commit `check`, and reject `commit` if a topic appears after a successful implementation check. Assert no topic is staged or committed. Retain a successful declared ordinary-Markdown implementation control. In a committed lightweight run, reject pending topic output while retaining the existing no-topic closeout success.
- `learning-closeout-requires-acceptance`: with committed implementation and checked valid topic output, reject missing approval, wrong ticket or SHA, non-pass verdict, extra approval fields, and approval outside the run folder. Reject closeout before implementation commit. Assert no closeout mutation; a valid exact-SHA approval is the allowed control. Extend the existing full-lane approval test rather than removing its assertions.
- `learning-closeout-freshness`: reject closeout when a topic is added or its bytes change after the last successful check; accept after a fresh successful check with the same accepted implementation SHA. With valid topic output held constant, reject changes to implementation bytes, another previously fingerprinted tracked file outside the profile, the ticket/profile, ledger beyond its owned transition, or target tip. Retain same-size/content-change fingerprint coverage. A failed rerun must invalidate earlier success; a check command mutating a topic must invalidate its own result.
- `learning-closeout-path-and-stage-gates`: reject an unrelated untracked or tracked changed file beside a valid topic, and reject any staged input, including a staged valid topic. Reject a formatting or scope-check failure before closeout mutation. Keep the clean, valid-topic case accepted. Assert the exact staged/committed path set, not just topic membership.
- `learning-closeout-final-verification`: use synthetic hooks to change checked topic bytes/tree or the required trailer during closeout commit, and to dirty the tree after merge. Each must fail verification without a successful final outcome; preserve any created commit. Retain the existing implementation-hook and dirty-merge tests and exact parent/tree/trailer assertions in the end-to-end controls.

Required commands and review:

- Runner syntax: `node --check harness/scripts/run-ticket.mjs`.
- Runner self-tests and existing lifecycle regressions: run the complete `node --test harness/scripts/run-ticket.node-test.mjs`, including all existing tests and the focused cases above. Do not replace the suite with a name-filtered run.
- Gate self-tests: `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`. Do not change their sources or broaden path support.
- `guide-contract-review`: compare the updated guide's commands, prerequisites, approval ownership, learning boundary, and remaining limitations against the runner and passing public-CLI scenarios. Check that the guide does not promise automated acceptance or unsupported recovery.
- Harness-only changes require no backend/frontend project builds or application tests.
- Before each commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available. For this child's implementation commit, run `make -o install format-markdown FILES="harness/README.md"`. For normal closeout, use that target with exactly the actual ticket/plan/topic Markdown paths in the closeout commit. Review the exact changed-file list and Markdown structure, and run `git diff --check` and `git diff --cached --check`. Keep per-run reports and manifests in the active ignored run folder.

## One-time manual verification

None. Temporary-repository public-CLI tests cover lifecycle behavior. The guide review is a source/text check, not a human-only acceptance step or a parent recovery exercise.

## Acceptance criteria

- An already committed, independently accepted full-lane run can close out new and updated valid learning topics in its separate tracked closeout commit and complete a verified merge. The implementation commit stays topic-free. `full-closeout-with-learning-topics` proves the complete path, byte, manifest, trailer, and final-state contract.
- Only validated flat kebab-case Markdown topics receive this exception. Invalid paths and file kinds, deletion/rename attempts, implementation-phase topic changes, profile-based bypasses, and lightweight topic closeout are rejected; ordinary implementation Markdown and no-topic runs remain supported. `learning-path-validation` and `learning-topics-are-closeout-only` prove these boundaries.
- Exact-SHA independent approval, fresh checks covering final topic bytes, implementation/input freshness, clean staged sets, scope gates, and protected lifecycle boundaries remain enforced. `learning-closeout-requires-acceptance`, `learning-closeout-freshness`, and `learning-closeout-path-and-stage-gates` prove their allowed and denied cases.
- Failed formatting, gates, or final verification cannot produce a reported successful closeout. Existing commits and evidence are preserved on late failure. `learning-closeout-path-and-stage-gates` and `learning-closeout-final-verification` prove these outcomes.
- The guide describes only the supported sequence and limits, and all required runner/gate tests, formatting, and diff checks pass. `guide-contract-review` verifies the documentation; the complete existing lifecycle suite protects behavior outside this bounded exception.
