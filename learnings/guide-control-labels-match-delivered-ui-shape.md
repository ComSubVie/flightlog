# Guide Control Labels Must Match the Delivered UI Shape

A guide sentence that bolds a control name reads as a literal UI label, so it must name the control or preview that the delivered component actually renders when a ticket allows alternate UI shapes.

## What Happened

In FlightLog Feature-T55 run `Feature-T55-20261230-0738`, the ticket allowed attachment previews as "a `Show <filename>` control or thumbnail preview for `PHOTO` attachments". The delivered [AttachmentSection.vue](../frontend/src/features/attachments/AttachmentSection.vue) renders a `Download <filename>` button and a photo thumbnail image with no `Show` control. Implementation commit `ae7d14fba7863db2be2e08842157ffc7ee3fd0a7` added guide sentences at `docs/user-guide-content/admin.md:91,113`, `docs/user-guide-content/pilot.md:61,89`, and `docs/user-guide-content/viewer.md:13` that told users to use "**Download** or **Show**". Evaluator pass 1 finding F2 reported the mismatch, the Implementor reworded the five sentences in commit `2055603193962146082bfb9301a4201e63cb473c` to name **Download** and a photo thumbnail preview, and Evaluator pass 2 verified the guides match the component markup in `harness/runs/Feature-T55-20261230-0738/evaluation-2.md`.

## Takeaway

When a ticket permits more than one UI shape and the guide text names a control, name the shape the component actually renders and keep bold labels identical to visible control text. Leave other guide text and capture definitions unchanged. The related topic [guide-source-wording-change-updates-guide-node-test.md](guide-source-wording-change-updates-guide-node-test.md) covers keeping paired guide wording tests in sync, not matching guide labels to the delivered UI.

## History

- 2026-12-30 (FlightLog/Feature-T55, run `Feature-T55-20261230-0738`, Evaluator pass 1 candidate verified by Evaluator pass 2 and persisted by Orchestrator): initial.
