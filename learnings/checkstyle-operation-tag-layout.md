# Checkstyle Operation Tag Layout

Keep OpenAPI operation tags when controller annotation imports raise Checkstyle class fan-out.

## What Happened

In FlightLog Dev-T19 run `Dev-T19-20261206-1626`, adding `@Parameter` to the `GET /api/airfields` method kept the class fan-out over the Checkstyle limit after adding imports for parameter metadata. The Implementor moved the existing `Airfields` tag from the controller class to each operation's `@Operation(tags = {"Airfields"})`. The final implementation passed Checkstyle and retained the generated airfield tags.

## Takeaway

When a controller annotation import adds class fan-out or when `checkstyleMain` rejects the class shape, apply stable shared tags on individual operations instead of a class-level tag. Verify the generated contract retains the intended tag grouping.

## History

- 2026-12-06 (FlightLog/Dev-T19, run `Dev-T19-20261206-1626`, Implementor pass 1 and Evaluator pass 1): initial.
