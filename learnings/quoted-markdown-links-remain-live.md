# Quoted Markdown Links Are Still Live Links

A Markdown link inside quoted prose is still a live link, so wrap the quoted sentence in inline code when a historical quote must keep its original link destination text without adding a broken link.

## What Happened

In FlightLog ticket Dev-T43, run `Dev-T43-20261220-2332`, Implementor pass 1 changed `harness/tickets/done/Agent-T51.md:7` so the quoted historical sentence `"Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run"` became inline code while keeping its wording and destination text unchanged. The quote works in its source document [orchestrator.md](../harness/roles/orchestrator.md), but the relative destination is broken from `harness/tickets/done/`. Evaluator pass 1 independently verified that only two backticks were added inside the existing double quotes and that the line contains no live Markdown link. The accepted ticket is [Dev-T43](../harness/tickets/done/Dev-T43.md), and the implementation commit is `ccb8fea54bc870c3674efec5dda114e51efc68ca`.

## Takeaway

Markdown parsers treat link syntax inside quotation marks as a live link. When a completed document must quote historical sentence text that contains its original destination, keep the text unchanged and wrap only the quoted sentence in inline code. That keeps the quote readable without creating a live link. Retargeting the destination or removing the quote changes the historical text. This applies to quoted historical text; ordinary prose links should use a destination that resolves from the current file's directory. See [relative-links-in-copied-templates.md](relative-links-in-copied-templates.md) and [referring-ticket-closeout-link-repair.md](referring-ticket-closeout-link-repair.md) for related link-repair contexts.

## History

- 2026-12-20 (FlightLog/Dev-T43, run `Dev-T43-20261220-2332`, Implementor pass 1 candidate, Evaluator pass 1 verification, Orchestrator persistence): initial.
