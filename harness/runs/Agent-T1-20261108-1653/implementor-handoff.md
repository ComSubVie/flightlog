## What was done

Updated `.github/agents/evaluator.agent.md`, `.github/agents/implementor.agent.md`, and `.github/agents/orchestrator.agent.md` to point to their complete role contracts without duplicating workflow. Added only those three exact wrapper paths to `harness/gates/commit-scope.java`. Implementation commit: `c6d744c`.

## What was verified

- Confirmed `frontend/node_modules/.bin/prettier` is available and ran `make -o install format-markdown FILES=".github/agents/evaluator.agent.md .github/agents/implementor.agent.md .github/agents/orchestrator.agent.md"` successfully.
- `git diff --check` passed.
- Commit-scope checks passed: each exact wrapper path was accepted when individually declared; an undeclared wrapper path, unsupported allowance, and unrelated changed path were rejected.
- Manual wrapper check passed for all three: frontmatter name matches the role filename, the role file exists, and the body is only a pointer to the authoritative workflow.
- Project build/test checks were not required for documentation-only and harness-only changes.

## What's uncertain

None. The pre-existing plan change and run log were left untouched and excluded from the implementation commit.
