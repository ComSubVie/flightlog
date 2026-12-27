# Mask Front Matter and HTML Comments in Line-Based Markdown Validators

A line-based Markdown checker must mask YAML front matter and HTML comments before matching list or paragraph markers.

## What Happened

In FlightLog Compliance-04 run `Compliance-04-20261227-2149`, Auditor pass 1 wrote bounded structure and prose-wrap validators. The first versions reported 23 false "list marker is not followed by a space" findings on `.github/agents/*.agent.md` YAML front matter delimiters, bold `**...**` paragraph starts in `docs/user-guide-content/admin.md` and `harness/roles/procedures/orchestrator/{gate-exceptions,recovery}.md`, and the HTML comment close `-->` in `harness/templates/lesson.md`, plus 46 false adjacent-prose line pairs in the same front matter and comment blocks. After masking YAML front matter and HTML comments and requiring whitespace or end of line after a list marker, the revised validators reported 0 structural findings over 541 files and 0 adjacent-prose pairs. Evidence: `harness/runs/Compliance-04-20261227-2149/scripts/check-structure.mjs`, `check-structure.v2.mjs`, `check-prose-wrap.mjs`, `check-prose-wrap.v2.mjs`, `structure-results.txt`, `structure-v2-results.txt`, `prose-wrap-results.txt`, and `prose-wrap-v2-results.txt`. The Orchestrator independently checked the retained scripts and result summaries against the Auditor candidate.

## Takeaway

A bounded line-based Markdown validator must exclude front matter and HTML comment spans before matching list or paragraph markers, and must require whitespace or end of line after a list marker. State these heuristic limits in the report so a clean result is not mistaken for full CommonMark validation.

## History

- 2026-12-27 (FlightLog/Compliance-04, run `Compliance-04-20261227-2149`, Auditor pass 1 candidate verified by Orchestrator): initial.
