# Agent-T20. Produce whitespace-safe Evaluator responses

## Intent

Evaluator responses are retained verbatim as Markdown run evidence, but Markdown hard breaks and other formatting can conflict with the repository's formatter and whitespace checks. Make future responses compatible with those checks before they are returned, without altering retained evidence.

## Scope and contract

- Source: `harness/lessons/lesson-Agent-T17-20261109-1721.md`, Proposal 1. The prompting evidence is `harness/runs/Agent-T17-20261109-1721/run.log` and `harness/runs/Agent-T17-20261109-1721/evaluator-verdict-1.md`: the run records an owner-authorized removal of two trailing-space pairs after the original response blocked closeout.
- Update `harness/roles/evaluator.md` to require complete responses to use repository-format-compatible Markdown before return: no trailing whitespace, no Markdown hard breaks, and no hard-wrapped prose. Require formatting compatible with the repository Prettier configuration so the response can be retained unchanged and pass the normal Markdown and whitespace checks.
- Add a durable standard-library regression test at `harness/gates/evaluator-response-format-test.py` for the written formatting and evidence-retention guidance and representative complete response checks. Add the exact test path to `harness/gates/commit-scope.java` with self-tests for declared, undeclared, and neighboring paths. Static checks do not prove an agent follows the guidance at runtime.
- Preserve existing independent evaluation, complete response content, invocation evidence, verbatim retention, and failure handling. Do not edit or reconstruct historical evidence, authorize formatting an already returned response, change application behavior, or add dependencies.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/evaluator.md`
- `harness/plan.md`
- `harness/tickets/Agent-T20.md`
- `harness/tickets/done/Agent-T20.md`
- `harness/gates/evaluator-response-format-test.py`
- `harness/gates/commit-scope.java`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/evaluator-response-format-test.py`. Verify the written contract requires repository-compatible formatting before return, no trailing whitespace, Markdown hard breaks or hard-wrapped prose, and does not permit modifying previously returned responses or historical evidence. Exercise representative complete response content and formatting checks, including negative cases; report honestly that static checks do not establish agent compliance at runtime.
- Run `java harness/gates/commit-scope.java --self-test`. The exact new test path must be accepted when declared and rejected when undeclared; a neighboring path must remain rejected, with no prefix allowance.
- Inspect the revised contract and a representative complete response containing a verdict, reviewed change, check results, and findings. Confirm the response can use separate paragraphs instead of hard breaks, has no trailing whitespace or hard-wrapped prose, and retains all required content.
- Check the representative response with the repository-local Prettier configuration and `git diff --check` without changing the returned response. Verify that neither check requires editing its contents and that the unchanged response remains suitable for verbatim retention.
- Confirm the contract retains independence and existing incomplete-response and failure handling; it does not permit rewriting previously returned or historical evidence.

Standard project checks:

- Harness-only role-contract and gate changes: no application builds, tests, Checkstyle, or API generation are required.
- Inspect changed Markdown structure. Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Evaluator-performed: inspect the revised role contract and representative response against the checks above. No human-only verification is required.

## Acceptance criteria (the Evaluator judges)

- The Evaluator contract requires complete responses to be repository-format-compatible Markdown before return, without trailing whitespace, Markdown hard breaks, or hard-wrapped prose.
- A representative complete response passes the repository's formatting and whitespace checks unchanged and retains the required verdict, reviewed change, checks, and findings.
- The durable regression test and exact-path scope-gate self-tests pass; their limitations regarding runtime agent compliance are explicit.
- Verbatim retention, independent evaluation, failure handling, historical evidence, and application behavior remain unchanged.

## Optional: Specification changes

None.
