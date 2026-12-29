# Compliance-04. Markdown links and formatting

## Purpose

Broken links and inconsistent Markdown formatting make project documentation harder to maintain and navigate. This check verifies authored Markdown using the repository formatter and bounded link/structure checks.

## Inspect

- Tracked Markdown files in the repository, excluding historical run and lesson records under `harness/runs/` and `harness/lessons/`, the entire `harness/archive/` subtree, including indexes and `audits/`, `runs/`, and `lessons/`, whether tracked or not, and the generated `docs/user-guide/` subtree, which is excluded regardless of tracking state, from content inspection, link-target validation, and formatting.
- `.prettierrc.json`, `Makefile`, and `frontend/package.json` for formatter configuration and availability.
- Plan-linked ticket/check files and agent-to-role references.

Do not format generated or historical evidence as part of this check unless a specific ticket explicitly changes that evidence.

## Topics to check

1. Prettier is configured with `proseWrap: "never"`; prose paragraphs and list items are continuous source text rather than manually hard-wrapped lines.
2. The root `format-markdown` target uses the repository-local Prettier and accepts explicit file paths without requiring a dependency reinstall when invoked with `make -o install`.
3. Every in-scope Markdown file passes `prettier --check`. Report each skipped in-scope path as a finding. Do not mark this topic as passing when a path is skipped. Format changed Markdown with the root Make target before commit. Run `git diff --check -- . ':(exclude)docs/user-guide'`.
4. Relative Markdown links and images resolve to the intended targets; plan links resolve to ticket/check files and agent wrappers resolve to role files.
5. Markdown headings, lists, tables, and code fences are structurally valid, with no trailing whitespace and a final newline.
   - Check list structure separately across every in-scope path. Report the method, coverage, results, and limits; Prettier or general heading, table, and fence checks alone do not prove list validity.
   - A line-based structure or prose-wrap validator must mask YAML front matter and HTML comment spans before it matches list or paragraph markers, and must require whitespace or end of line after a list marker. A line-based prose-wrap validator starts a new paragraph group at every list item, and a line-based structure or prose-wrap validator resets list context when a non-indented prose line replaces it so an indented code block after a list is not read as prose. The report must record these heuristic limits.

## Finding and fix rules

- A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding.
- Fix mechanical formatting or a link only when its intended target is clear; never change requirement meaning while reformatting.
- A mechanical formatting or link finding in a tracked `learnings/` topic is classified `ticketed` for Orchestrator closeout and is not fixed by the Auditor.
- Do not add a Markdown linter or another formatter.

## Commands and verification

First, build and save the bounded in-scope path list in the run folder with the exact exclusion pathspecs. No discovery, grep, log, status, or content command runs before that list exists, and every later command takes its paths from that list.

- From the repository root, use bounded tracked-file discovery with the exclusion pathspecs, for example `git ls-files -- '*.md' ':(exclude)docs/user-guide' ':(exclude)harness/runs' ':(exclude)harness/lessons' ':(exclude)harness/archive'`, excluding `harness/runs/`, `harness/lessons/`, the entire `harness/archive/` subtree (including indexes and `audits/`, `runs/`, and `lessons/`, whether tracked or not), and the generated `docs/user-guide/` subtree, which is excluded regardless of tracking state, from content inspection and formatting.
- Confirm `frontend/node_modules/.bin/prettier` exists, then run `make -o install format-markdown FILES="<exact changed Markdown paths>"` for changes being committed.
- From `frontend/`, run `./node_modules/.bin/prettier --file-info ../<path>` for each exact in-scope Markdown path. Record each path that reports `ignored: true` as skipped and as a finding.
- From `frontend/`, run `./node_modules/.bin/prettier --check ../<exact in-scope Markdown paths>`. Prefix each path with `../`.
- From the repository root, run `git diff --check -- . ':(exclude)docs/user-guide'`.
- A line-based structure or prose-wrap validator for topic 5 masks YAML front matter and HTML comment spans before it matches list or paragraph markers, requires whitespace or end of line after a list marker, starts a new paragraph group at every list item in a prose-wrap validator, resets list context when a non-indented prose line replaces it in a structure or prose-wrap validator so an indented code block after a list is not read as prose, and records these heuristic limits in the report; do not prescribe a fixed script or treat a new Markdown linter or formatter as that validator.
- Record the exact paths and command results. Do not claim link or anchor resolution from Prettier; inspect those separately.

## Report requirements

List each topic and report its result. Report the exact checked and skipped path sets for Prettier. For link checks, distinguish resolved, skipped, and broken targets; do not describe an uninspected target as valid. Check links from in-scope documents to archive targets.

## Cadence

Run weekly and after Markdown file moves or renames.
