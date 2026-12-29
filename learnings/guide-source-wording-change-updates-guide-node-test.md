# Guide-Source Wording Changes Must Update the Guide Node Test

A guide-source wording change must update the paired guide node-test assertions, because the test pins exact guide wording.

## What Happened

In FlightLog Compliance-05 run `Compliance-05-20261228-2306`, fix commit `766f6e4877ab997c44614e76ac00cb5002531f8c` removed the stale `Per-battery pilot overrides` label from `docs/user-guide-content/admin.md` and `docs/user-guide-content/pilot.md`. In FlightLog Compliance-07 run `Compliance-07-20261228-2315` (report Finding 1), `cd frontend && node --test tools/user-guide.node-test.mjs` reported 93 tests, 92 pass, 1 fail: the test at `frontend/tools/user-guide.node-test.mjs:3036` still asserts `/Per-battery pilot overrides/u` for the admin and pilot guide sources (commands.md entries 46 and 47). The Auditor opened follow-up ticket `harness/tickets/Bug-T32.md`. The Orchestrator independently checked the test line, the guide sources, and the recorded command results.

In FlightLog Bug-T32 run `Bug-T32-20261229-1509`, Evaluator pass 1 verified the updated assertions at `frontend/tools/user-guide.node-test.mjs:3036-3037` without editing the guide sources, because the ticket's mechanical checks forbid that proof method. It checked the literal regexes in the `["admin", "pilot"]` loop and evaluated the same regexes against in-memory copies with each phrase removed; no match remained. The probe output is recorded inline in `harness/runs/Bug-T32-20261229-1509/evaluation-1.md` and was not retained as a file.

## Takeaway

After changing a UI label or section name in `docs/user-guide-content/*.md`, run `cd frontend && node --test tools/user-guide.node-test.mjs` and update the paired guide wording assertions. A spec-level wording fix that leaves the test stale fails the guide test even when the guide sources are corrected. When a ticket forbids editing guide sources to prove that a wording assertion fails, check that the test uses literal regexes for every relevant role, then evaluate those regexes against in-memory copies of the guide sources with the phrase removed instead of editing the files. The heading inventory rule is in [user-guide-heading-inventory-assertions.md](user-guide-heading-inventory-assertions.md); this topic covers prose wording assertions.

## History

- 2026-12-28 (FlightLog/Compliance-07, run `Compliance-07-20261228-2315`, Auditor pass 1 candidate verified by Orchestrator): initial.
- 2026-12-29 (FlightLog/Bug-T32, run `Bug-T32-20261229-1509`, Evaluator pass 1 candidate verified by Orchestrator): added the in-memory negative-path proof practice when editing guide sources is forbidden.
