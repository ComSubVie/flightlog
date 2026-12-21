# Optimization-T1. Run runner test files in parallel

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Optimization ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/checks/Compliance-03.md",
    "harness/gates/commit-scope.java",
    "harness/scripts/run-ticket-amendments.node-test.mjs",
    "harness/scripts/run-ticket-closeout.node-test.mjs",
    "harness/scripts/run-ticket-gate-extensions.node-test.mjs",
    "harness/scripts/run-ticket-lifecycle.node-test.mjs",
    "harness/scripts/run-ticket-metadata.node-test.mjs",
    "harness/scripts/run-ticket-revision.node-test.mjs",
    "harness/scripts/run-ticket-test-helpers.mjs",
    "harness/scripts/run-ticket-topics.node-test.mjs",
    "harness/scripts/run-ticket.node-test.mjs",
    "harness/token-usage-backlog.md"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": [
        "node",
        "--test",
        "harness/scripts/run-ticket.node-test.mjs",
        "harness/scripts/run-ticket-lifecycle.node-test.mjs",
        "harness/scripts/run-ticket-closeout.node-test.mjs",
        "harness/scripts/run-ticket-topics.node-test.mjs",
        "harness/scripts/run-ticket-gate-extensions.node-test.mjs",
        "harness/scripts/run-ticket-amendments.node-test.mjs",
        "harness/scripts/run-ticket-metadata.node-test.mjs",
        "harness/scripts/run-ticket-revision.node-test.mjs"
      ]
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

`node harness/scripts/run-ticket.mjs check <run-folder>` runs the ticket's declared `profile.checks` one after another. For tickets that change the harness runner, the profile declares `node --test harness/scripts/run-ticket.node-test.mjs`. That single file has 97 top-level `test(...)` scenarios. Node's `node:test` runs top-level tests in one file strictly serially. `--test-concurrency` and per-test `{ concurrency: true }` do not parallelize top-level tests in one file; `--test-concurrency` only parallelizes across test files.

The verified runtime is Node v26.15.0. The retained baseline log `harness/runs/Agent-T95-20261221-1103/check-2/01-profile-1.log` records 97 tests with a summed test duration of 1016.8 s (about 17 minutes). The longest test is `amendment-boundaries` at 116.7 s. The two check attempts in that full-lane run took about 34 minutes total. Every test builds its own isolated temporary git fixture with `fs.mkdtempSync(path.join(BASE, "fx-"))` in `harness/scripts/run-ticket.node-test.mjs`; there is no shared mutable fixture state across tests. On the 8-core test machine, `os.availableParallelism()` is 8 and Node's default cross-file concurrency is `availableParallelism() - 1`, so it starts 7 files at once. A duration-balanced split across multiple test files will let Node run the suite files concurrently and reduce the check wall-clock time.

### Source

Source: performance investigation of run `Agent-T95-20261221-1103` with retained log `harness/runs/Agent-T95-20261221-1103/check-2/01-profile-1.log` (97 tests, summed test duration 1016.8 s, longest test `amendment-boundaries` 116.7 s, two check attempts about 34 minutes); full revision `c95932251952ca6b69f39cea986e0818a190e6ee`; citations: `harness/scripts/run-ticket.node-test.mjs:17`, `harness/scripts/run-ticket.node-test.mjs:71`, `harness/scripts/run-ticket.node-test.mjs:341`, `harness/scripts/run-ticket.node-test.mjs:7452`, `harness/gates/commit-scope.java:24`, `harness/gates/commit-scope.java:26`, `harness/gates/commit-scope.java:120`, `harness/gates/CommitScopeTest.java:130`, `harness/gates/CommitScopeTest.java:530-560`, `harness/checks/Compliance-03.md:44`, `harness/token-usage-backlog.md:64`, `harness/tickets/Agent-T96.md:36`, `harness/tickets/Agent-T96.md:158`, `harness/tickets/Agent-T96.md:185`.

## Scope and contract

- This is a full-lane, tool-managed Optimization ticket with `changeClass: standard`. Change only the twelve exact implementation paths in the execution profile during implementation. Use only Node.js built-ins and existing repository tools. Add no dependency, network service, watcher, or launcher.
- Current behavior and requirement: `node harness/scripts/run-ticket.mjs check <run-folder>` runs declared `profile.checks` sequentially. The runner test suite in `harness/scripts/run-ticket.node-test.mjs` has 97 top-level `test(...)` scenarios that can run independently because each test creates its own temporary git fixture. Split those 97 scenarios into eight test files plus one shared helper module so that one `node --test` invocation runs all files concurrently with Node's default cross-file parallelism. Reduce the wall-clock time of the harness runner test suite and therefore of `check` for harness tickets.
- Exact split layout: keep `harness/scripts/run-ticket.node-test.mjs` as an existing entry/test file; do not delete or rename that exact path, and keep at least one of the 97 scenarios in it. Create exactly these seven new test files and one shared helper module: `harness/scripts/run-ticket-lifecycle.node-test.mjs`, `harness/scripts/run-ticket-closeout.node-test.mjs`, `harness/scripts/run-ticket-topics.node-test.mjs`, `harness/scripts/run-ticket-gate-extensions.node-test.mjs`, `harness/scripts/run-ticket-amendments.node-test.mjs`, `harness/scripts/run-ticket-metadata.node-test.mjs`, `harness/scripts/run-ticket-revision.node-test.mjs`, and `harness/scripts/run-ticket-test-helpers.mjs`. Do not create any other script or test file. The file names describe the main theme; a scenario may move to a different test file when needed for duration balance.
- Shared helper: move the shared constants, environment setup, temporary base directory, cleanup, fixture builder, CLI helpers, and shared assertion helpers from `harness/scripts/run-ticket.node-test.mjs` into `harness/scripts/run-ticket-test-helpers.mjs`. Preserve the repository-root resolution, `SCRIPT` path, `fs.mkdtempSync(path.join(BASE, "fx-"))` fixture behavior, `GIT_` environment filtering, `after` cleanup, and every helper result and assertion message. Each of the eight test files imports the helpers it uses. Each test file must be runnable by itself and must clean up its own temporary directory. Do not duplicate shared fixture or lifecycle helper logic across test files, and do not add shared mutable state.
- Scenario preservation: move all 97 existing scenarios from `harness/scripts/run-ticket.node-test.mjs` into the eight test files. Every scenario must exist exactly once across the eight files with its exact existing test name, assertions, fixture setup, CLI commands, expected results, and coverage. Do not delete, skip, disable, weaken, rename, or duplicate any scenario. Do not add `.only`, `.skip`, `.todo`, conditional test execution, a shared lock, a file-order dependency, or any other serialization between test files or scenarios. Tests must remain independent and order-insensitive.
- Duration balance: use the retained baseline log's per-test durations to assign scenarios so the eight test files have balanced total test durations. The baseline total is about 1017 s, so an even split is about 127 s per file. Distribute the longest scenarios across different files. Do not split only by test count and do not put multiple longest scenarios in one file. Record the scenario-to-file assignment and each file's baseline duration sum in the handoff.
- Exact parallel test command: run one `node --test` invocation from the repository root with this explicit eight-file list: `node --test harness/scripts/run-ticket.node-test.mjs harness/scripts/run-ticket-lifecycle.node-test.mjs harness/scripts/run-ticket-closeout.node-test.mjs harness/scripts/run-ticket-topics.node-test.mjs harness/scripts/run-ticket-gate-extensions.node-test.mjs harness/scripts/run-ticket-amendments.node-test.mjs harness/scripts/run-ticket-metadata.node-test.mjs harness/scripts/run-ticket-revision.node-test.mjs`. The explicit list selects exactly the eight test files and their 97 scenarios. It must not select `harness/scripts/run-ticket-test-helpers.mjs`, `harness/scripts/token-usage.node-test.mjs`, or any unrelated test. Do not use a glob that could match other tests. Do not pass `--test-concurrency` and do not set per-test concurrency options; rely on Node's default cross-file parallelism.
- Documentation and command references: update only these exact old-command occurrences. In `harness/checks/Compliance-03.md` line 44, replace `node --test harness/scripts/run-ticket.node-test.mjs` with the exact full command above, and keep the sentence and the rest of the check unchanged. In `harness/token-usage-backlog.md` line 64, replace the run-ticket command with the exact full command, and keep the token-usage command, the rest of the paragraph, and all other content unchanged. `harness/README.md` does not contain the old command, so do not change it. `harness/tickets/Agent-T96.md` still contains the old command at lines 36, 158, and 185, but paths under `harness/tickets/` are protected and tool-managed by `harness/scripts/run-ticket.mjs` and cannot be execution-profile implementation paths. Do not edit any file under `harness/tickets/`, including historical specifications under `harness/tickets/done/` and the open `Agent-T96` specification. Those path references remain valid because `harness/scripts/run-ticket.node-test.mjs` still exists. If the Orchestrator wants the open `Agent-T96` profile check to run the full split suite, that needs separate owner-authorized specification work outside this ticket.
- Scope gate: at the recorded baseline, the eight new script paths are not in `ALLOWED_PREFIXES`, `ALLOWED_FILES`, or `DECLARABLE_PATHS` in `harness/gates/commit-scope.java`. Add all eight new script paths as exact entries to `DECLARABLE_PATHS` in `harness/gates/commit-scope.java`. Preserve every existing entry, including `harness/scripts/run-ticket.node-test.mjs` and all other declarable paths. Add no prefixes, wildcards, patterns, regex changes, built-in allowances, or evaluation-logic changes; do not weaken gate policy. `harness/gates/commit-scope.java` is built-in in `ALLOWED_FILES`; include it in the execution profile because this ticket assigns gate extensions. Do not change `harness/gates/CommitScopeTest.java` or `harness/gates/preflight.java`: the existing self-test at `harness/gates/CommitScopeTest.java:530-560` builds its exact-declaration and undeclared-path fixtures from `DECLARABLE_PATHS`, so it automatically covers each new exact entry and preserves existing allowed and denied controls.
- Gate-extension staging: the eight new script paths are pending declarations at authoring. Synthetic probes against the current gate returned `FAIL: out-of-scope path: <path>` (exit 1) when each path was undeclared and `FAIL: unsupported ticket-declared allowance: <path>` (exit 1) when each path was declared. At the same baseline, `harness/scripts/run-ticket.node-test.mjs` returned `OK: commit scope clean` when declared and `FAIL: out-of-scope path` when undeclared; `harness/gates/commit-scope.java` returned `OK: commit scope clean` as a built-in path; `harness/checks/Compliance-03.md`, `harness/tickets/Agent-T96.md`, and `harness/token-usage-backlog.md` returned `OK: commit scope clean` when declared; and `harness/scripts/other.mjs` remained rejected as an unsupported allowance. List the eight new script paths in the `### Ticket-assigned gate extensions` section below in addition to `Execution profile.paths` and `Additional implementation paths`. The Orchestrator applies its ticket-assigned gate-extension staging procedure. After implementation, the changed gate must accept each new path when exactly declared and reject it when undeclared.
- Out-of-scope boundaries: do not change `harness/scripts/run-ticket.mjs`; it must remain behaviorally and textually unchanged. Do not change runner lifecycle behavior, automatic check commands, freshness or evidence checks, gate policy outside the exact declarations, or any other tests, including `harness/scripts/token-usage.node-test.mjs`, `harness/gates/CommitScopeTest.java`, and backend or frontend tests. Do not change backend or frontend application code, API contracts, generated files, or dependencies. Do not edit `harness/README.md` or any file under `harness/tickets/`, including historical specifications under `harness/tickets/done/` and the open `Agent-T96` specification. Implementation changes no tracked file under `learnings/`; the Orchestrator may add or update verified `learnings/<kebab-case>.md` files in the closeout commit.
- Prerequisites: None. Dependent tickets: `Optimization-T2` and `Optimization-T3` touch the same runner test suite and must start only after Optimization-T1 completes, because they add tests that would otherwise change this ticket's 97-scenario baseline.

### Ticket-assigned gate extensions

- `harness/scripts/run-ticket-amendments.node-test.mjs`
- `harness/scripts/run-ticket-closeout.node-test.mjs`
- `harness/scripts/run-ticket-gate-extensions.node-test.mjs`
- `harness/scripts/run-ticket-lifecycle.node-test.mjs`
- `harness/scripts/run-ticket-metadata.node-test.mjs`
- `harness/scripts/run-ticket-revision.node-test.mjs`
- `harness/scripts/run-ticket-test-helpers.mjs`
- `harness/scripts/run-ticket-topics.node-test.mjs`

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Optimization-T1.md`
- `harness/tickets/done/Optimization-T1.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/checks/Compliance-03.md`
- `harness/scripts/run-ticket-amendments.node-test.mjs`
- `harness/scripts/run-ticket-closeout.node-test.mjs`
- `harness/scripts/run-ticket-gate-extensions.node-test.mjs`
- `harness/scripts/run-ticket-lifecycle.node-test.mjs`
- `harness/scripts/run-ticket-metadata.node-test.mjs`
- `harness/scripts/run-ticket-revision.node-test.mjs`
- `harness/scripts/run-ticket-test-helpers.mjs`
- `harness/scripts/run-ticket-topics.node-test.mjs`
- `harness/scripts/run-ticket.node-test.mjs`
- `harness/token-usage-backlog.md`

`harness/gates/commit-scope.java` is a built-in changed path and is in the execution profile because this ticket assigns gate extensions; it is not listed as an additional implementation declaration. `harness/scripts/run-ticket.node-test.mjs`, `harness/checks/Compliance-03.md`, and `harness/token-usage-backlog.md` are already supported declarations at the recorded baseline. The eight new script paths are pending ticket-assigned gate extensions at authoring and are listed above in the machine-readable section. No path under `harness/tickets/` is an implementation path.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks. The profile checks add to the runner's automatic checks. They do not replace the acceptance criteria.

Durable automated checks:

- Full split suite: run the exact command `node --test harness/scripts/run-ticket.node-test.mjs harness/scripts/run-ticket-lifecycle.node-test.mjs harness/scripts/run-ticket-closeout.node-test.mjs harness/scripts/run-ticket-topics.node-test.mjs harness/scripts/run-ticket-gate-extensions.node-test.mjs harness/scripts/run-ticket-amendments.node-test.mjs harness/scripts/run-ticket-metadata.node-test.mjs harness/scripts/run-ticket-revision.node-test.mjs` from the repository root. It must exit 0, report 97 tests, pass all 97, and report 0 failed, 0 skipped, and 0 todo tests. This runs the eight split files in one Node test invocation with default cross-file parallelism.
- Baseline scenario-name comparison: capture the test names from the full split suite, for example with `node --test --test-reporter=tap ...` or from the default reporter output, and compare the sorted name list with the 97 names in `harness/runs/Agent-T95-20261221-1103/check-2/01-profile-1.log` (which match the 97 `test(...)` declarations at the recorded baseline). The sorted sets must match exactly, and every name must appear once. There must be no missing, extra, renamed, duplicate, or skipped scenario.
- Wall-clock comparison: measure the wall-clock time of the full split command and record it with the per-file durations or the sum of test durations and the machine's available parallelism. Compare it with the retained serial baseline of about 1017 s (two check attempts about 34 minutes). On the 8-core test machine, the parallel run must be substantially faster than the serial baseline and must show cross-file overlap (wall-clock time lower than the sum of test durations). Do not impose a fixed second threshold that could fail on a slow machine. Record the exact measured values and explain any environment difference. If the result is not clearly lower on a multi-core machine, inspect the duration balance and report the measured values rather than claiming an improvement.
- Scenario and fixture preservation: inspect the eight test files and `harness/scripts/run-ticket-test-helpers.mjs` and confirm that every one of the 97 test names, assertions, fixture setups, CLI commands, expected results, and coverage is preserved exactly once; each test still builds its own isolated temporary fixture; each file imports the shared helper; each file can run alone; and no `.only`, `.skip`, `.todo`, shared lock, conditional execution, or inter-test dependency exists. This source review supports the test-name comparison and the full-suite pass.
- Scope gate: run `java harness/gates/commit-scope.java --self-test` from the repository root and confirm exit 0. The existing self-test creates declared and undeclared fixtures for every entry in `DECLARABLE_PATHS`, including all eight new paths, and keeps the existing allowed and denied controls. Also run bounded synthetic path-list probes against the changed gate for all eight new script paths (undeclared: `FAIL: out-of-scope path`, exit 1; exactly declared: `OK: commit scope clean`, exit 0), for `harness/scripts/run-ticket.node-test.mjs` (declared: OK; undeclared: reject), for `harness/scripts/other.mjs` (rejected as an allowance and as a changed path), and for the built-in `harness/gates/commit-scope.java` path (OK). Record exact probes and outputs. Run `java harness/gates/preflight.java --self-test` and confirm exit 0. Confirm the gate diff adds only the eight exact `DECLARABLE_PATHS` entries, preserves `harness/scripts/run-ticket.node-test.mjs` and every other existing entry, and changes no prefix, wildcard, pattern, built-in allowance, or evaluation logic.
- Old-command inventory: run `git grep -n "node --test harness/scripts/run-ticket.node-test.mjs"` and confirm the old command is absent from `harness/checks/Compliance-03.md`, `harness/token-usage-backlog.md`, `harness/README.md`, and all other tracked non-ticket documentation. The old command remains in protected ticket specifications under `harness/tickets/`, including `harness/tickets/Agent-T96.md` lines 36, 158, and 185 and historical specifications under `harness/tickets/done/`, because this ticket does not edit ticket files; record that protected exception. Exclude `harness/tickets/`, `harness/runs/`, and `harness/archive/` from the documentation inventory check so it can return clean. Confirm the full split command replaced each required occurrence in the two updated documentation files.
- Harness-only checks: no backend or frontend application build or test checks are required; state that explicitly. Do not run backend or frontend application build or test commands for this ticket.
- Standard project checks for the changed paths: because the change touches `harness/gates/commit-scope.java`, `harness/checks/Compliance-03.md`, and `harness/token-usage-backlog.md`, run `java harness/gates/commit-scope.java --self-test`, `java harness/gates/preflight.java --self-test`, and the full split `node --test` command from the repository root; all must exit 0.
- Markdown checks: confirm `frontend/node_modules/.bin/prettier` is available. Before committing Markdown, run `make -o install format-markdown FILES="harness/checks/Compliance-03.md harness/token-usage-backlog.md"` from the repository root, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`. Inspect the changed text for malformed structure and confirm every relative Markdown link in the changed files resolves from that file's directory. Do not format historical run or lesson artifacts.
- Changed-path review: run `git diff --name-only <recorded-baseline>..<implementation-commit>` and confirm it contains only the twelve execution-profile paths: `harness/checks/Compliance-03.md`, `harness/gates/commit-scope.java`, `harness/scripts/run-ticket-amendments.node-test.mjs`, `harness/scripts/run-ticket-closeout.node-test.mjs`, `harness/scripts/run-ticket-gate-extensions.node-test.mjs`, `harness/scripts/run-ticket-lifecycle.node-test.mjs`, `harness/scripts/run-ticket-metadata.node-test.mjs`, `harness/scripts/run-ticket-revision.node-test.mjs`, `harness/scripts/run-ticket-test-helpers.mjs`, `harness/scripts/run-ticket-topics.node-test.mjs`, `harness/scripts/run-ticket.node-test.mjs`, and `harness/token-usage-backlog.md`. Confirm `harness/scripts/run-ticket.mjs`, `harness/gates/CommitScopeTest.java`, `harness/gates/preflight.java`, `harness/README.md`, `harness/scripts/token-usage.node-test.mjs`, all files under `harness/tickets/`, and historical files remain unchanged. At closeout, only this ticket's standard lifecycle changes (`harness/plan.md`, `harness/tickets/Optimization-T1.md`, `harness/tickets/done/Optimization-T1.md`) and verified learning-topic files may add to the changed set.

Preservation and review scenarios for the Implementor handoff and Evaluator verdict:

- R1 Scenario coverage: compare the sorted 97 test names from the full split suite with the baseline log; confirm each scenario appears exactly once with the same name and assertions, and the suite reports 97 tests, 97 pass, 0 fail, 0 skipped, and 0 todo.
- R2 Parallel execution and timing: confirm one `node --test` invocation starts all eight files with the explicit list, no `--test-concurrency`, no per-test concurrency options, and no shared lock; record wall-clock, per-file durations, and a comparison with the about 1017 s serial baseline without a fixed timing threshold.
- R3 Fixture isolation and shared helper: confirm the shared helper preserves temporary fixture creation, cleanup, environment filtering, and helper behavior; each scenario still creates its own isolated temporary git fixture; no test depends on another test or file order; and each file imports the shared helper.
- R4 Scope gate: confirm the gate adds only the eight exact declarable paths, preserves all existing entries including `harness/scripts/run-ticket.node-test.mjs`, keeps neighbor rejection, and passes both self-tests and the bounded probes.
- R5 Documentation and historical preservation: confirm the old command is updated only in `harness/checks/Compliance-03.md` and `harness/token-usage-backlog.md`; `harness/README.md`, all files under `harness/tickets/` including the open `Agent-T96` specification and historical tickets under `harness/tickets/done/`, archived runs, and learnings are unchanged during implementation; and the full split command text matches the execution profile. Record the protected `Agent-T96` old-command references at lines 36, 158, and 185 as out of scope.
- R6 Out-of-scope preservation: confirm `harness/scripts/run-ticket.mjs` is unchanged, runner lifecycle and freshness and evidence behavior are unchanged, no other tests change, no dependencies are added, and the implementation commit changes only the twelve execution-profile paths.

## One-time manual verification

None. The Implementor and Evaluator perform the full split suite, test-name comparison, wall-clock measurement, gate self-tests, bounded scope probes, old-command inventory, Markdown checks, and changed-path review with the named commands and source review. No human-only check applies.

## Acceptance criteria

- The 97 existing scenarios from `harness/scripts/run-ticket.node-test.mjs` are split across the eight exact test files and the shared helper module `harness/scripts/run-ticket-test-helpers.mjs`; `harness/scripts/run-ticket.node-test.mjs` still exists as an entry/test file with at least one scenario. Every scenario appears exactly once with its exact existing test name, assertions, fixture behavior, and coverage. No scenario is deleted, skipped, renamed, weakened, duplicated, or serialized by a shared lock or dependency.
- One `node --test` invocation with the exact eight-file command from the repository root exits 0, reports 97 tests with 97 passing and no failed, skipped, or todo tests, and exercises Node's default cross-file parallelism without `--test-concurrency`, per-test concurrency options, or a shared lock. The explicit list selects only the eight intended test files and does not run `harness/scripts/run-ticket-test-helpers.mjs`, `harness/scripts/token-usage.node-test.mjs`, or unrelated tests.
- The sorted set of reported test names matches the 97 baseline test names exactly, with no missing, extra, renamed, duplicate, or skipped scenario. This confirms that scenario coverage and names are preserved.
- The scenario assignment is duration-balanced using the retained baseline durations: the largest scenarios are spread across files rather than grouped, and the handoff records the scenario-to-file mapping and each file's baseline duration sum. The handoff and verdict record the measured wall-clock time of the full split command, per-file durations or summed test durations, machine parallelism, and a comparison with the about 1017 s serial baseline. On the 8-core test machine the parallel wall-clock time is substantially lower than the serial baseline and shows cross-file overlap. No fixed timing threshold is required.
- `harness/gates/commit-scope.java` adds exactly the eight new script paths to `DECLARABLE_PATHS`, preserves `harness/scripts/run-ticket.node-test.mjs` and all other existing entries, and changes no prefix, wildcard, pattern, built-in allowance, regex, or evaluation logic. `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` exit 0, and bounded probes show each new path accepted when exactly declared and rejected when undeclared, existing allowed and denied controls preserved, and `harness/scripts/other.mjs` still rejected. `harness/gates/CommitScopeTest.java` and `harness/gates/preflight.java` are unchanged.
- The old single-file command is replaced with the exact full split command in `harness/checks/Compliance-03.md` and `harness/token-usage-backlog.md`; other content in those files is unchanged. `harness/README.md` is unchanged, all files under `harness/tickets/` (including the open `Agent-T96` specification and historical specifications under `harness/tickets/done/`) and archived runs and lessons are unchanged, and the old-command inventory is clean for non-ticket documentation. The old command in protected `harness/tickets/Agent-T96.md` lines 36, 158, and 185 is recorded as an out-of-scope protected reference.
- `harness/scripts/run-ticket.mjs` remains behaviorally and textually unchanged. Runner lifecycle behavior, automatic check commands, freshness and evidence checks, gate policy outside the exact declarations, `harness/scripts/token-usage.node-test.mjs`, other tests, backend and frontend code, API contracts, generated files, dependencies, `harness/README.md`, and historical files remain unchanged. The implementation commit changes only the twelve execution-profile paths. At closeout, only the standard lifecycle changes for this ticket and verified learning-topic files may be added.
- The full split suite, both gate self-tests, Markdown formatting, `git diff --check`, old-command inventory, wall-clock measurement, and changed-path review pass. The Implementor handoff and Evaluator verdict walk through review scenarios R1 through R6. Behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
