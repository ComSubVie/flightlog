# Ancestor Path Enumeration Can Break Exclusion Boundaries

Excluding a target does not bound earlier directory enumeration used to resolve that target; once an unbounded operation runs, a later bounded check cannot establish its historical scope.

## What Happened

In FlightLog Compliance-04 run `Compliance-04-20261202-0134`, Evaluator 1 identified that the Auditor's one-run validator called `os.listdir` on `.` and each path ancestor in `tools/md_validate.py:43-53` before deciding whether a relative target was missing or untracked (`:359-369`). C13's 681 and C32's 673 missing/untracked classifications show that this fallback ran; C56 contained only resolved links and does not establish that it ran. The validator and several other audit commands lacked the required path exclusions, so the report correctly left historical interaction with excluded paths unverified; it did not establish that excluded content was read. Evaluators 2 and 3 independently verified the candidate and its attribution. Evidence: `harness/runs/Compliance-04-20261202-0134/report.md`, `evaluation-1.md` through `evaluation-3.md`, and `commands.md` C13, C32, and C56.

## Takeaway

Apply exclusions before filesystem traversal or path resolution, including ancestor-directory listings; a target-level skip does not constrain work already done on its parents. Bound every discovery and validation input to the declared scope. If an unbounded operation has already run, record the affected historical scope as unverified. Later bounded reruns establish only their own inputs and cannot retroactively repair that evidence gap. This does not decide which paths belong in scope or prove that excluded content was accessed.

## History

- 2026-12-02 (FlightLog/Compliance-04, run `Compliance-04-20261202-0134`, Evaluator 1 discovery, Evaluators 2 and 3 verification, Orchestrator persistence): initial.
