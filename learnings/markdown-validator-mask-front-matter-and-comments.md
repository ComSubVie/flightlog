# Mask Front Matter and HTML Comments in Line-Based Markdown Validators

A line-based Markdown checker must mask YAML front matter and HTML comments before matching list or paragraph markers.

## What Happened

In FlightLog Compliance-04 run `Compliance-04-20261227-2149`, Auditor pass 1 wrote bounded structure and prose-wrap validators. The first versions reported 23 false "list marker is not followed by a space" findings on `.github/agents/*.agent.md` YAML front matter delimiters, bold `**...**` paragraph starts in `docs/user-guide-content/admin.md` and `harness/roles/procedures/orchestrator/{gate-exceptions,recovery}.md`, and the HTML comment close `-->` in `harness/templates/lesson.md`, plus 46 false adjacent-prose line pairs in the same front matter and comment blocks. After masking YAML front matter and HTML comments and requiring whitespace or end of line after a list marker, the revised validators reported 0 structural findings over 541 files and 0 adjacent-prose pairs. Evidence: `harness/runs/Compliance-04-20261227-2149/scripts/check-structure.mjs`, `check-structure.v2.mjs`, `check-prose-wrap.mjs`, `check-prose-wrap.v2.mjs`, `structure-results.txt`, `structure-v2-results.txt`, `prose-wrap-results.txt`, and `prose-wrap-v2-results.txt`. The Orchestrator independently checked the retained scripts and result summaries against the Auditor candidate.

In FlightLog Compliance-04 run `Compliance-04-20261228-2258`, the first bounded structure validator grouped sibling list items into one paragraph group and reported 1,421 false prose-wrap findings (`commands.md` entry 15, `check-structure.v1.py`). The second did not reset list context on a non-indented prose line, so the 4-space-indented return-template code block at `harness/roles/orchestrator.md:133-146` was read as prose and reported 1 false finding (entry 19, `check-structure.v2.py`). Starting a new group at every list item and resetting list context on a non-indented prose line produced 0 findings across 558 files (entry 20, `check-structure.py`). The Orchestrator independently checked the script diffs and the recorded results.

In FlightLog Compliance-05 run `Compliance-05-20261228-2306`, the first bounded link checker matched inline code spans with the single-backtick pattern `` `[^`]*` ``. It mis-paired the double-backtick span at `harness/tickets/done/Agent-T91.md:72` and reported the quoted link inside it as broken (entry 9, `check-links.py`). Matching the opening backtick run length with ``(`+)(.+?)\1`` reported 0 broken links over 892 relative links (entry 12, `check-links.v2.py`; entry 11 inspected the candidate line). The Orchestrator independently checked the script diff and entries 9, 11, and 12.

## Takeaway

A bounded line-based Markdown validator must exclude front matter and HTML comment spans before matching list or paragraph markers, and must require whitespace or end of line after a list marker. Also start a new group at every list item and reset list context when a non-indented prose line replaces it, so an indented code block after a list is not joined to the item as prose. In a link checker, mask inline code spans by matching the opening backtick run length with a backreference, so a double-backtick span is not split into two single-backtick spans and its quoted link is not reported as live. State these heuristic limits in the report so a clean result is not mistaken for full CommonMark validation.

## History

- 2026-12-27 (FlightLog/Compliance-04, run `Compliance-04-20261227-2149`, Auditor pass 1 candidate verified by Orchestrator): initial.
- 2026-12-28 (FlightLog/Compliance-04, run `Compliance-04-20261228-2258`, Auditor pass 1 candidate verified by Orchestrator): added list-item grouping and list-context reset guidance.
- 2026-12-28 (FlightLog/Compliance-05, run `Compliance-05-20261228-2306`, Auditor pass 1 candidate verified by Orchestrator): added variable-length inline code span masking guidance for link checkers.
