# Separate Live Assembly and Final Submit Status

An intermediate combination and a submitted combination can require different minimum-bound statuses.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, the shared battery evaluator distinguished assembly from final submission, but the live editor initially used only the final verdict. A one-pack selection below the guide minimum was therefore incorrectly reported as incompatible before another pack could be added. Evaluator findings F1 and F4 led to separate live/final results, an independent submit-path guard, and public component regressions.

## Takeaway

Keep the assembly result separate from the final-submit verdict, and enforce the final rule in the submit handler rather than relying only on a disabled button. Test an incomplete intermediate selection and the final submit behavior independently; explicit override warnings must describe the actual incompatibility.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Evaluator and corrected by Implementors): initial.
