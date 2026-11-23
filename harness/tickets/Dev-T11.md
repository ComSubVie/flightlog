# Dev-T11. Fix exact Orchestrator learning closeout allowances

## Intent

The commit-scope gate already accepts a valid flat `learnings/orchestrator/*.md` path as a built-in changed path, but rejects that same path when it appears as an exact ticket-declared allowance. This blocks the closeout requirement in Dev-T10: its required learning update is present in the changed-path list and exact closeout allowances, but the mandatory closeout invocation fails with `unsupported ticket-declared allowance`.

## Scope and contract

- Correct only the semantic inconsistency between built-in changed-path recognition and exact ticket-declared allowance validation for flat, kebab-case Markdown topics under `learnings/orchestrator/`. Exact declarations matching the existing `LEARNING_PATH` pattern must be supported; keep the path pattern and changed-path behavior unchanged.
- Preserve exact validation. Malformed, nested, non-Orchestrator, traversal/unsafe, prefix, and wildcard paths remain rejected as changed paths or declarations, as applicable. A valid flat Orchestrator learning topic remains accepted as a built-in changed path whether no topic or a different exact learning topic is declared; declaring a learning topic does not authorize an unrelated non-built-in path such as `random/undeclared.md`.
- Preserve every unrelated built-in and declarable path, existing gate behavior, and the Orchestrator's separate implementation and closeout allowance inputs. This gate correction does not authorize Implementors to edit Orchestrator-owned learning files or change how the Orchestrator constructs either allowance list.
- Comparison baseline is the gate and fixture inventory at checkpoint `cba87978786e7b416685da398da1d8301dfc7c2a`. For regression comparisons, hold changed-path and allowance contents fixed; the only newly supported condition is an exact declaration matching the existing `LEARNING_PATH` pattern.
- Keep the durable regression fixtures in `harness/gates/commit-scope.java`'s existing `--self-test`; do not add a separate test tool, modify other gate policy, or edit the retained Dev-T10 run inputs.
- Blocking relationship: Dev-T10. This is the child repair for its demonstrated closeout blocker; do not edit the parent ticket or its plan row/status.
- Prerequisite: the retained Dev-T10 run `Dev-T10-20261123-1450` closeout path and allowance files remain available for the required real-input gate invocation.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T11.md`
- `harness/tickets/done/Dev-T11.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `harness/gates/commit-scope.java` is already a built-in exact path; the regression fixtures belong in that file.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `java harness/gates/commit-scope.java --self-test` and add these named fixtures:
  - `orchestrator-learning-built-in`: the exact Dev-T10 learning path passes as a changed path without a declaration.
  - `orchestrator-learning-exact-declaration`: that same path passes when both changed and exactly declared.
  - `orchestrator-learning-sibling-built-in`: a different valid flat topic passes as a built-in changed path without a declaration.
  - `orchestrator-learning-sibling-with-exact-declaration`: that same sibling topic still passes when only the exact Dev-T10 topic is declared.
  - `learning-allowance-does-not-authorize-unrelated-path`: `random/undeclared.md` remains rejected as a changed path when the exact Dev-T10 learning topic is declared.
  - `learning-path-shape-negative-controls`: malformed and uppercase/non-kebab names, nested topics, non-Orchestrator learning paths, traversal/unsafe paths, directory/prefix declarations, and wildcard declarations remain rejected in the relevant changed-path and allowance cases. Assert the expected pass/fail status.
- `existing-scope-fixtures-preserved`: keep every pre-existing allowed and denied fixture from baseline `cba87978786e7b416685da398da1d8301dfc7c2a`, including its name, inputs, and expected result; add the regression cases without weakening or replacing existing coverage. Review the fixture diff against that baseline as part of this check.
- `Dev-T10-closeout-replay`: run the public gate with the retained Dev-T10 closeout inputs: `java harness/gates/commit-scope.java harness/runs/Dev-T10-20261123-1450/closeout-paths.txt harness/runs/Dev-T10-20261123-1450/allowances-closeout.txt`. It must exit 0 and print `OK: commit scope clean`. This verifies the actual closeout allowance and changed-path files together, not a reconstructed equivalent.
- `implementation-diff-boundary`: verify the implementation commit changes only `harness/gates/commit-scope.java`; separately inspect that the Dev-T10 specification and plan row/status and the Orchestrator's allowance-list construction are unchanged. The inspection is manual because the child ticket's own plan row has its normal lifecycle transitions.

Standard project checks:

- Harness-only change: no frontend/backend build, application tests, API generation, or project test suite is required.
- Before the implementation commit, run `java harness/gates/commit-scope.java --self-test`, the retained Dev-T10 closeout invocation above, and `git diff --check`.

## One-time manual verification

Implementor- and Evaluator-performed: run the exact retained Dev-T10 closeout command listed under Mechanical checks after the self-test. Do not modify or regenerate either run input. If either retained file is unavailable, report the missing prerequisite and stop rather than substituting synthetic inputs for this check.

## Acceptance criteria (the Evaluator judges)

1. A flat valid Orchestrator learning topic remains accepted as a built-in changed path and is also accepted when the exact same path is a ticket-declared allowance and changed path; a valid sibling remains accepted whether or not a different exact learning topic is declared. `orchestrator-learning-built-in`, `orchestrator-learning-exact-declaration`, `orchestrator-learning-sibling-built-in`, and `orchestrator-learning-sibling-with-exact-declaration` pass.
2. Malformed, nested, non-Orchestrator, unsafe, prefix, and wildcard paths remain rejected where applicable; no prefix or wildcard declaration gains support, and a declared learning allowance does not admit an unrelated non-built-in undeclared path. `learning-path-shape-negative-controls` and `learning-allowance-does-not-authorize-unrelated-path` pass.
3. The actual retained Dev-T10 closeout invocation exits 0 with `OK: commit scope clean` under `Dev-T10-closeout-replay`.
4. Relative to baseline `cba87978786e7b416685da398da1d8301dfc7c2a`, no allowance-list construction, Orchestrator implementation-versus-closeout policy, Dev-T10 specification or plan row/status, or unrelated permission changes. `implementation-diff-boundary` passes.
5. Every pre-existing fixture at that baseline retains the same name, inputs, and expected result and passes alongside the new cases; `existing-scope-fixtures-preserved` passes.
6. The self-test, real-input closeout invocation, and whitespace check pass. No application build or unrelated project test is required.

## Optional: Specification changes

None.
