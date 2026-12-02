# Agent-T60. Make the Compliance-04 Prettier check cover Git-ignored tracked Markdown

## Intent

Compliance-04's repository-root `prettier --check` invocation can silently skip tracked Markdown paths matched by `.gitignore`. In run Compliance-04-20261202-0134, the check reported success while skipping 300 tracked Markdown files under `harness/archive/`. The owner has since decided through [Agent-T54](./Agent-T54.md) that archived content is outside Compliance-04's content-inspection and formatting scope, so those 300 files must no longer be included in the check. Links from other in-scope documents to archive targets remain subject to link checks. The remaining requirement is to ensure that every listed in-scope path is actually checked, and that any skipped path is reported rather than hidden by a success message. Auditors and Evaluators who rely on Compliance-04's result are affected.

Source: Compliance-04-20261202-0134, report `## Findings` entry 3, at revision `27264c8f243990213da6d6ddddc0932e7103317a`: `harness/checks/Compliance-04.md:19` states "Every in-scope Markdown file passes `prettier --check`; changed Markdown is formatted with the root Make target before commit and passes `git diff --check`."; `harness/checks/Compliance-04.md:33` states "Run `frontend/node_modules/.bin/prettier --check <exact in-scope Markdown paths>` and `git diff --check`."; `harness/checks/Compliance-04.md:27` states "Do not add a Markdown linter or another formatter."; `.gitignore:54` ignores `/harness/archive/`; `Makefile:29` runs `cd $(FRONTEND) && npx prettier --write $(addprefix ../,$(FILES))`. Run evidence: Prettier 3.9.10 from the repository root printed "All matched files use Prettier code style!" for all 497 listed in-scope Markdown paths; `git ls-files -c -i --exclude-standard` listed 300 of those paths, all under `harness/archive/`, as matching an ignore rule; `prettier --file-info harness/archive/README.md` returned `{ "ignored": true, "inferredParser": null }`; with `--ignore-path .prettierignore` (a file that does not exist) the same file returned `"ignored": false`, and `prettier --check` over the 300 paths reported "Code style issues found in 12 files."

## Scope and contract

- After [Agent-T54](./Agent-T54.md) has updated Compliance-04's scope, update only `harness/checks/Compliance-04.md` to run the Prettier check from `frontend/`, using the repository-local binary and the exact in-scope path list prefixed with `../`. This matches the working directory and file-path form used by the root `format-markdown` target in `Makefile:29`.
- For every listed path, use Prettier's `--file-info` from the same `frontend/` working directory to determine whether it is ignored. Report any `ignored: true` path explicitly as not checked and as a finding; do not report the Prettier topic as passing while any listed path is skipped. Report the exact checked and skipped path sets so the result is auditable.
- The in-scope path list must follow the accepted Compliance-04 exclusions, including all of `harness/archive/`, `harness/runs/`, and `harness/lessons/`. Do not add archived paths to the check or format them. The 300 archived Markdown files in the original finding are outside scope under Agent-T54; the scope decision does not permit silently skipping any other listed path.
- These content-inspection and formatting exclusions do not exempt links from in-scope documents whose targets are under `harness/archive/`; preserve the link-check scope established by Agent-T54.
- Preserve the rest of Compliance-04: its cadence, topics, exclusions, and evidence requirements. Do not add a Markdown linter or another formatter (`harness/checks/Compliance-04.md:27`), and do not change `Makefile`, Prettier configuration, dependencies, or the formatter target.
- Agent-T61 handles the separate decision about defects already found in archived records. Do not inspect, format, or edit archived content as part of this ticket.
- Out of scope: reformatting any archived or historical record, the root `bugs-and-ideas.md`, and the `docs/user-guide/` subtree; do not inspect or derive work from the last two.
- Prerequisite: Agent-T54's Compliance-04 scope update must be accepted and present before this ticket changes the same check file.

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

- None: this is a documentation-only change to the Compliance-04 procedure, with no executable behavior or test harness. The Evaluator verifies the exact command and report requirements by reading the changed lines and performing the manual checks below.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- From the repository root, compare the accepted in-scope tracked Markdown path list with `git ls-files -c -i --exclude-standard -- '*.md'` and record whether any in-scope tracked Markdown path matches an ignore rule. The 300 archive paths from the original finding are excluded and must not be used as formatting inputs.
- From `frontend/`, run `./node_modules/.bin/prettier --file-info ../<path>` for each exact in-scope path and record its `ignored` result. Run `./node_modules/.bin/prettier --check ../<exact in-scope paths>` from the same directory. Confirm all listed paths are actually checked; any `ignored: true` path is reported as skipped and prevents a passing Prettier result. If no in-scope tracked Markdown path matches an ignore rule, record that bounded inventory result and confirm the revised instructions preserve this explicit skipped-path reporting rule.
- Confirm that the check uses the same working directory and repository-local Prettier behavior as `make -o install format-markdown`, while retaining the accepted archive, run, and lesson exclusions. Do not format or inspect archived content.

## Acceptance criteria (the Evaluator judges)

- The prescribed Compliance-04 Prettier verification runs from `frontend/` over the exact in-scope path list, matching the formatter target's working directory and path handling.
- Every listed in-scope path is actually checked or explicitly reported as skipped. A skipped in-scope path is reported as a finding and cannot be hidden by an overall success message.
- The archive, run, and lesson exclusions remain in effect; archived records are neither checked nor formatted under this ticket.
- Links from in-scope documents to archive targets remain subject to the existing Compliance-04 link checks.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
