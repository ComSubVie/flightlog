# Modal Close Save Generations

Closing a still-mounted editor is a lifecycle transition that must invalidate pending work even when component unmount does not occur.

## What Happened

In FlightLog Feature-T9 run `Feature-T9-20261120-1359`, Evaluator 1 found that `ResourceListView.vue` keeps `ResourceEditor.vue` mounted while toggling its `open` prop, so an unmount-only guard allowed a pending save to affect a reopened draft. The implementation now invalidates its save generation on close; `airfieldCoordinates.test.ts` verifies deferred success and failure through the live parent path, and Evaluator 3 independently accepted those cases.

## Takeaway

Guard asynchronous mutations by the owning view's open/close generation as well as by unmount and resource identity. Test the actual parent close-and-reopen transition with a distinct new draft before resolving the old request.

## History

- 2026-11-20 (FlightLog/Feature-T9, run `Feature-T9-20261120-1359`, discovered by Evaluator 1, corrected by Implementor pass 2, independently verified by Evaluators 2 and 3): initial.
