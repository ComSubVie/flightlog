# Checkstyle Operation Tag Layout

Keep OpenAPI operation tags when controller annotation imports raise Checkstyle class fan-out.

## What Happened

In FlightLog Dev-T19 run `Dev-T19-20261206-1626`, adding `@Parameter` to the `GET /api/airfields` method kept the class fan-out over the Checkstyle limit after adding imports for parameter metadata. The Implementor moved the existing `Airfields` tag from the controller class to each operation's `@Operation(tags = {"Airfields"})`. The final implementation passed Checkstyle and retained the generated airfield tags.

In FlightLog Feature-T54 run `Feature-T54-20261230-0537`, `FlightController` was already at the `ClassFanOutComplexity` limit of 20 in [checkstyle.xml:39](../checkstyle.xml). The new delete endpoint would have added another mapping annotation shortcut type. The Implementor replaced the class-level mapping and the per-method shortcut annotations (`@GetMapping`, `@PostMapping`, `@PutMapping`, `@DeleteMapping`) with per-method `@RequestMapping(value = "/api/...", method = RequestMethod.X, produces = "application/json")` and kept `@Operation(tags = {"Flights"})` on every operation. The generated OpenAPI kept the same paths, methods, media type, tags, and operation IDs; `checkstyleMain` exited 0 in `harness/runs/Feature-T54-20261230-0537/check-2/04-backend-checkstyle.log` and the generated contract was reviewed from `harness/runs/Feature-T54-20261230-0537/check-2/01-profile-1.log` (exit 0). The nested `FlightService.FlightWriteSupport` component that kept the service constructor under the `ParameterNumber` limit is covered in [checkstyle-complexity-limits-at-limit-class.md](checkstyle-complexity-limits-at-limit-class.md).

## Takeaway

When a controller annotation import adds class fan-out or when `checkstyleMain` rejects the class shape, apply stable shared tags on individual operations instead of a class-level tag. Verify the generated contract retains the intended tag grouping. When an at-limit controller needs another HTTP method mapping, replace the per-method shortcut annotation types with one `@RequestMapping(..., method = RequestMethod.X)` annotation type and keep the `@Operation(tags = ...)` on each method; confirm the generated paths, methods, and operation IDs are unchanged.

## History

- 2026-12-06 (FlightLog/Dev-T19, run `Dev-T19-20261206-1626`, Implementor pass 1 and Evaluator pass 1): initial.
- 2026-12-30 (FlightLog/Feature-T54, run `Feature-T54-20261230-0537`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): added the per-method `@RequestMapping` consolidation for at-limit controllers.
