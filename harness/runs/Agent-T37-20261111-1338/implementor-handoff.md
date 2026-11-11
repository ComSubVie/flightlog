## What was done

Added conditional source-faithful parser/validator fixture guidance to `harness/roles/implementor.md` and named positive/negative contract tests to `harness/gates/implementor-guidance-test.py`. Corrected the existing Bug-T7 fixture path in that gate after its first run showed the referenced path did not exist. Commit: `9590aaea0c1b4e13ad28e8880ea716fa10848eab`.

## What was verified

`frontend/node_modules/.bin/prettier` is available. `python3 harness/gates/implementor-guidance-test.py` passed all 13 static contract tests. `make -o install format-markdown FILES="harness/roles/implementor.md harness/tickets/Agent-T37.md"` passed; both Markdown files were unchanged by formatting. `git diff --check` passed. The commit contains only the two authorized implementation files.

## What's uncertain

This harness-only change does not alter application behavior; backend/frontend builds and API generation were not applicable. No supporting runtime artifacts were created.
