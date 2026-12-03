# Fixture Isolation for Count-Sensitive Browser Flows

Browser journeys with shared records can interfere when one scenario asserts exact inventory counts.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, the compatibility journey reused the pilot/model fixture of a count-sensitive flight-editor scenario; adding T6 flights made that scenario's exact-count assertion fail. The runner separated the journeys' synthetic pilot/model fixtures, after which independent full-suite runs passed.

## Takeaway

In shared browser suites, use distinct synthetic fixture identities for journeys that create records and journeys that assert exact counts. Verify both scenarios in the full runner; this observation does not establish a general requirement to serialize unrelated tests.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Implementor and verified by Evaluators): initial.
