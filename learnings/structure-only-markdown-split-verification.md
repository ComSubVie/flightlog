# Structure-Only Markdown Split Verification

Verify a structure-only Markdown requirement split by normalizing both revisions to the same text and checking that the diff hunks stay inside the named blocks.

## What Happened

In FlightLog Dev-T51 (run `Dev-T51-20261228-2146`), the ticket split nine dense requirement blocks in `docs/SPEC.md`, `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and `frontend/SPEC.md` into grouped nested list items and paragraphs without changing requirement text, against baseline `a203cd763194814d2afbec6f36f1d1fcf55312d4`. The Implementor verified the split in `harness/runs/Dev-T51-20261228-2146/handoff-1.md` by comparing each new block against the matching baseline line from `git show <baseline>:<path>`, matching the block items one by one to the baseline sentence sequence, and then collapsing the blocks to confirm the file equals baseline. Independent Evaluator pass 1 reproduced a stronger check in `harness/runs/Dev-T51-20261228-2146/evaluation-1.md` at commit `aacc6c24a1480b05746cc235ea26eab29d4037b4`: stripping leading indentation, leading `- ` list markers, and blank lines, then joining lines with single spaces, produced text byte-identical to baseline for all four files, and `git diff --unified=0` showed hunks confined to the nine baseline target lines plus the blank line between the two target paragraphs in `docs/SPEC.md`.

## Takeaway

For a ticket that only adds Markdown structure (headings, paragraph breaks, list markers, indentation) to requirement text, verify it in three ways: normalize baseline and changed files to the same logical text and compare for exact equality, confirm that every diff hunk starts only at a ticket-named baseline line, and check per block that each new item is a contiguous in-order substring of the baseline line so no sentence is split. This verifies text preservation only. It does not judge whether the new navigation headings and grouping are clear, and it does not verify any requirement wording change.

## History

- 2026-12-28 (FlightLog/Dev-T51, run `Dev-T51-20261228-2146`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
