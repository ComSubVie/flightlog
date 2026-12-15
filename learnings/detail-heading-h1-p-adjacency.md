# Detail Heading H1 and P Adjacency

Adding controls to a shared detail heading must keep existing `h1 + p` adjacency when observers or tests bind to that relationship.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-020034`, the Implementor wrapped the airfield detail title and added header controls. The subtitle `p` stopped being the next sibling of `h1`. The configured browser check reads battery detail subtitles through `.detail-heading .detail-title h1 + p` in `frontend/tools/browser-check.mjs`, and the Evaluator verified the corrected header kept `h1` and `p` adjacent in `frontend/src/features/resources/ResourceDetailView.vue`. The final revision retained that adjacency while positioning the edit control separately.

## Takeaway

Keep the existing `h1 + p` structure inside shared detail headers when adding actions or badges. If a new wrapper is needed, place it outside the title/subtitle pair or update the observer with a bounded regression; do not silently break an existing DOM relationship that browser checks or tests depend on.

## History

- 2026-12-15 (FlightLog/Feature-T26, runs `Feature-T26-20261215-020034` and `Feature-T26-20261215-0807`, Implementor pass 1 and Evaluator): initial.
