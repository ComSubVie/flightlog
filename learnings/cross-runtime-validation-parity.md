# Cross-Runtime Validation Parity

A file producer and its consumer can disagree about valid URLs and text lengths.

## What Happened

In FlightLog Feature-T23 run `Feature-T23-20261213-1137`, Evaluators 2 and 3 compared the Python CLI with Java backend validation. Python URL parsing accepted source URLs that the Java URI rule rejected. Python character counts also differed from Java UTF-16 length counts for supplementary characters. Evaluator 4 verified the differential corpus in [AeroclubCliRoundtripTest.java](../backend/src/test/java/com/flightlog/backend/AeroclubCliRoundtripTest.java).

In continuation run `Feature-T23-20261214-0820`, Evaluator 3 found that a copied Java URL check missed a port limit. Evaluator 4 used the compiled backend and found that Python rejected local IPv6 URLs with leading zeros in an embedded IPv4 address. The backend accepts these URLs, so a valid export can make the CLI refuse an entire backup.

## Takeaway

Compare producer output with the real consumer validation code, not a copied approximation. Include generated URL categories, text at each length boundary, supplementary characters, and valid controls. Exercise the public consumer as well when the consumer has additional validation beyond the directly tested method.

Repeat parity tests after the last rule change. Classify stricter mismatches by their data source. A valid record that blocks a whole export is not safe merely because the rule is stricter.

## History

- 2026-12-13 (FlightLog/Feature-T23, run `Feature-T23-20261213-1137`, Evaluators 2 through 4): initial.
- 2026-12-14 (FlightLog/Feature-T23, run `Feature-T23-20261214-0820`, Evaluators 3 and 4): added compiled-consumer and valid-export mismatch evidence.
