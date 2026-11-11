# Pre-implementation baseline

- Command: `java harness/gates/commit-scope.java --self-test`
- Context: clean `main` at `8829ede990debe5b5145fe195a32df62081dc5a6`, before implementation.
- Result: exit 0.
- This baseline is context only; the Evaluator must independently rerun the ticket-required post-change check.
