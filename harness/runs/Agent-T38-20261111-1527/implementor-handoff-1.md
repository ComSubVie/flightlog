# Implementor handoff — Agent-T38

Commit: `6c7b9dcf93256f4b84e52eb467d4b519239f977d` on `ticket/Agent-T38`.

## What was done

Edited only the two ticket-declared deliverable files:

- `harness/roles/orchestrator.md`: inserted one new paragraph immediately before the existing "With both gates clean, dispatch the Evaluator..." sentence (the pre-Evaluator-dispatch point in the contract). The new paragraph requires the Orchestrator to map every acceptance criterion in the authoritative ticket to its exact required evidence before dispatching the Evaluator, and to grant the Evaluator bounded permission to inspect only that ticket-required evidence. It forbids prohibiting inspection of evidence a criterion requires; if required evidence is restricted or unavailable, it requires identifying the exact conflict and resolving the access boundary before dispatch rather than letting it surface as a preventable `awaiting-human` pause. It explicitly scopes the bounded permission to the mapped ticket-required evidence only, preserving the Evaluator's existing plan status/index-only boundary (including its narrow existing-row exception, defined in `harness/roles/evaluator.md`), the protected-file rule, and all other unrelated review limits, and it forbids blanket access to unrelated records or any expansion of Evaluator authority beyond ticket-required evidence.
- `harness/gates/orchestrator-contract-test.py`: added one new `CONTRACT_CASES` entry, `"criterion-to-evidence mapping before Evaluator dispatch"`, with the four exact clauses from the new paragraph (each asserted present exactly once, and covered by the existing generic positive/negative-control test methods that already run over every `CONTRACT_CASES` entry). Added a dedicated helper function, `evaluator_dispatch_evidence_access_is_bounded`, that models the mapping/bounded-permission/conflict-resolution logic (not live orchestration), and a new test method, `test_criterion_evidence_mapping_is_bounded_before_evaluator_dispatch`, with one positive case (all criteria mapped and granted, a restricted criterion whose conflict is resolved before dispatch, no boundary expansion) and seven negative-control subcases: an unmapped criterion, ungranted required evidence, an unresolved restriction, a resolved conflict that still becomes an avoidable `awaiting-human` outcome, blanket access, a broken plan boundary, and a broken protected-file-rule boundary.

No other files were edited. `harness/lessons/lesson-Agent-T37-20261111-1418.md` was inspected only as required provenance and left unchanged; its Proposal 1 Application Status already reads "tracked, not applied" with a link to this open ticket, satisfying that acceptance criterion without edits. `harness/plan.md`'s Orchestrator-owned Agent-T38 `Status` cell (`failed` -> `in-progress`) was left unstaged and is not part of this commit, per the coordinator-owned lifecycle boundary.

### Editor tool/provenance

This session's exposed function tool set was exactly: `bash`, `read_bash`, `stop_bash`, `list_bash`, `view`, `grep`, `glob`. No function named `apply_patch`, `create`, or `edit` was exposed; I did not invoke any guessed/nonexistent tool name. `.github/agents/implementor.agent.md` declares this role's tool categories as `[execute, read, edit, search]`. In this session's concrete surface, `execute` maps to `bash`/`read_bash`/`stop_bash`/`list_bash`, `read` maps to `view`, and `search` maps to `grep`/`glob`; there is no separate function distinct from `execute` for `edit`, so file edits were performed through the `bash` execute tool using precise Python-based text replacement scripts that located and modified an exact, unique anchor string per edit (not a blind overwrite and not a redirect used to fabricate a result). This discovery was recorded first, truthfully, as the required editor-availability proof at this exact path (`harness/runs/Agent-T38-20261111-1527/implementor-handoff-1.md`), before any implementation change, and is superseded by this final handoff.

## What was verified

- `python3 harness/gates/orchestrator-contract-test.py` from the repository root: `Ran 24 tests in 0.274s` / `OK` (23 pre-existing tests plus the 1 new test method), run both before commit and against the committed tree at `6c7b9dc`. See `evidence/contract-test-result.txt`.
- `ls frontend/node_modules/.bin/prettier`: present. `make -o install format-markdown FILES="harness/roles/orchestrator.md"` from the repository root: `../harness/roles/orchestrator.md 81ms (unchanged)` (no reformatting needed). `git diff --check -- harness/roles/orchestrator.md`: exit 0, no output. See `evidence/markdown-format-and-diffcheck.txt`.
- Exact staged-path and diff review before commit: `git diff --cached --name-only` showed only `harness/gates/orchestrator-contract-test.py` and `harness/roles/orchestrator.md` staged; `git diff --cached -- harness/plan.md` was empty (never staged) and `git diff -- harness/plan.md` showed only the unstaged `Status` lifecycle cell. See `evidence/staged-diff-review.txt`.
- Documentation/harness-only change per the ticket: no backend/frontend build or project test suites were run, consistent with the ticket's "Mechanical checks" section.
- `self.assertEqual(self.contract.count(clause), 1, clause)` for all four new clauses confirmed exactly-once presence in `harness/roles/orchestrator.md` via the existing generic positive-case and negative-control test methods (`test_named_positive_contract_cases_are_present`, `test_named_negative_controls_detect_removed_contract_clauses`).
- Confirmed `harness/lessons/lesson-Agent-T37-20261111-1418.md`'s `## Application Status` already states `Proposal 1: tracked, not applied; Agent-T38 (open specification)` and that both the ticket link and the lesson's own path resolve; no edit was made or required.

## What's uncertain

None. `SPEC CHANGE: none` — no project SPEC file was touched; this is a harness-contract-only change. Runtime Orchestrator/Evaluator dispatch behavior is not exercised or claimed as tested; only the static contract text and the static regression suite were changed and verified, consistent with the ticket's "static versus live assurance" requirement and the existing `test_static_contract_does_not_claim_live_orchestration` regression (left unchanged and still passing).

## Evidence

- `evidence/contract-test-result.txt`
- `evidence/markdown-format-and-diffcheck.txt`
- `evidence/staged-diff-review.txt`
