# Agent-T60. Make the Compliance-04 Prettier check cover Git-ignored tracked Markdown

Draft from Compliance-04-20261202-0134: needs Ticket Author refinement before implementation

## Intent

Compliance-04 requires every in-scope Markdown file to pass `prettier --check`, but its prescribed command, run from the repository root, silently skips tracked files that match a root `.gitignore` rule. Prettier 3 reads `.gitignore` as an ignore file by default. In run Compliance-04-20261202-0134 the command reported success for 497 listed in-scope paths although it had skipped all 300 tracked Markdown files under `harness/archive/`. When the same 300 paths were checked with ignore rules disabled, 12 failed. The root `format-markdown` target runs Prettier from `frontend/` and formats these files, so the formatter and the check do not cover the same files. Auditors and Evaluators who rely on the check's success message are affected.

Source: Compliance-04-20261202-0134, report `## Findings` entry 3, at revision `27264c8f243990213da6d6ddddc0932e7103317a`: `harness/checks/Compliance-04.md:19` states "Every in-scope Markdown file passes `prettier --check`; changed Markdown is formatted with the root Make target before commit and passes `git diff --check`."; `harness/checks/Compliance-04.md:33` states "Run `frontend/node_modules/.bin/prettier --check <exact in-scope Markdown paths>` and `git diff --check`."; `harness/checks/Compliance-04.md:27` states "Do not add a Markdown linter or another formatter."; `.gitignore:54` ignores `/harness/archive/`; `Makefile:29` runs `cd $(FRONTEND) && npx prettier --write $(addprefix ../,$(FILES))`. Run evidence: Prettier 3.9.10 from the repository root printed "All matched files use Prettier code style!" for all 497 listed in-scope Markdown paths; `git ls-files -c -i --exclude-standard` listed 300 of those paths, all under `harness/archive/`, as matching an ignore rule; `prettier --file-info harness/archive/README.md` returned `{ "ignored": true, "inferredParser": null }`; with `--ignore-path .prettierignore` (a file that does not exist) the same file returned `"ignored": false`, and `prettier --check` over the 300 paths reported "Code style issues found in 12 files."

## Scope and contract

- Change the Compliance-04 Prettier verification so that, for every listed in-scope Markdown path, it either checks the file or explicitly reports that the file was not checked. A success result must not cover a listed path that Prettier skipped because of an ignore rule. This draft does not prescribe the mechanism.
- Keep the formatter (`make -o install format-markdown`) and the check consistent about which listed files they process, or document any intended difference in the check.
- Preserve the rest of Compliance-04: its cadence, topics, exclusions, and evidence requirements. Do not add a Markdown linter or another formatter (`harness/checks/Compliance-04.md:27`).
- Related: Agent-T54 decides whether tracked `harness/archive/` records are in Compliance-04 scope. Whatever it decides, the prescribed check must not report success for a listed in-scope path it skipped. Agent-T61 holds the separate decision about defects already found in archived records.
- Out of scope: reformatting any archived or historical record, the root `bugs-and-ideas.md`, and the `docs/user-guide/` subtree; do not inspect or derive work from the last two.
- Prerequisites: none. Coordinate wording with Agent-T54 if both are open at the same time.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T60.md`
- `harness/tickets/done/Agent-T60.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/checks/Compliance-04.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the changed lines and running the revised verification command.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- From the repository root, run the revised Compliance-04 Prettier verification on a path list that includes at least one tracked Markdown file matching a `.gitignore` rule, if such a file is in scope after Agent-T54. Confirm that the result either covers that file or names it as not checked. If no in-scope tracked Markdown file matches an ignore rule, confirm this from bounded Git output and read the revised wording.

## Acceptance criteria (the Evaluator judges)

- The prescribed Compliance-04 Prettier verification cannot report success for a listed in-scope Markdown path that it did not check.
- The check states how the formatter and the check relate for Git-ignored tracked files.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
