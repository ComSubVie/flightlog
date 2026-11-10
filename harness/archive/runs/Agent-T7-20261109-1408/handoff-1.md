## What was done

Committed `eaf4103e42319457fcd6139655aaee0b8bd322ef`: durable archive fixtures, exact fixture-path scope declaration, and updated Archiver runner/retry guidance. The [manifest](implementation-changed-paths-1.txt) contains only exact Git changed-path output. New [reconstruction evidence](migration-review.md) and SHA correction are run-local and uncommitted. No migration, re-indexing, prior-evidence edits, or plan edits were performed.

## What was verified

Passed 17 durable archive tests, 114 commit-scope fixtures, current three-path commit scope gate with exact ticket allowances, and both historical implementation/index path gates. The four-index gate is a subset check, not a full migration-commit scope pass. In-place `--check`, `--verify-report`, and independent reconstruction passed: 17 folders, 92 original tracked blobs/current nonignored tracked destinations, 17 unchanged lessons, exact repairs only. Verified evidence SHA `5ce609773f9796b2b348da693c362f76d65b4a06` and reviewed endpoint against Git. Navigation, Markdown formatting, `git diff --check`, and handoff gate passed.

## What's uncertain

Tracking/ignore reconstruction is post-migration, not contemporaneous; historical unmanaged ignore/config settings lack an immutable snapshot. Evaluator acceptance remains pending. Prior failed commits/evidence are preserved, not reclassified as scope-clean. Application checks are inapplicable to this harness-only change; plan and run-evidence ownership remain with Orchestrator.
