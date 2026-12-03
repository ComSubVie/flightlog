# Variable URL Examples

An unlabelled exact URL example can be mistaken for the only accepted value when its suffix is variable.

## What Happened

In FlightLog Feature-T20 run `Feature-T20-20261123-2154`, Evaluator 2 found that the URL examples in `docs/SPEC.md` and `frontend/SPEC.md` could read as requiring only `/airfield/4238`, although the ticket and `backend/SPEC.md` accepted a decimal ID suffix. The later revision clarified the variable suffix and Evaluator 3 verified the prose.

## Takeaway

Describe the variable portion of a constrained URL and mark a concrete URL as an example; compare the wording across all affected specifications.

## History

- 2026-11-24 (FlightLog/Feature-T20, run `Feature-T20-20261123-2154`, Evaluator 2 and Evaluator 3): initial.
