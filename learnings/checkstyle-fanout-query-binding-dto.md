# Checkstyle Fan-Out Query Binding DTO

Keeping an annotated `@ParameterObject` query binding DTO in the controller and passing a flat record to the service avoids Checkstyle class fan-out growth in the service.

## What Happened

In FlightLog Feature-T42 run `Feature-T42-20261223-1428`, `ModelService` was already at the `ClassFanOutComplexity` limit of 20 in [checkstyle.xml:39](../checkstyle.xml:39). Implementor pass 1 kept the annotated `@ParameterObject ModelListQuery` binding record in [ModelQueryController.java:40](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java:40) and passed a flat nested record to `ModelService.ModelFilters` instead of adding the annotated DTO to the service. `checkstyleMain` exited 0 in `harness/runs/Feature-T42-20261223-1428/check-1/06-backend-checkstyle.log` and Evaluator pass 1 verified the practice in `harness/runs/Feature-T42-20261223-1428/evaluation-1.md` (the original pre-change failure was not retained). This differs from [checkstyle-operation-tag-layout.md](checkstyle-operation-tag-layout.md), which covers operation tags when controller annotation imports raise fan-out.

## Takeaway

When adding query binding to a service or controller that is near the Checkstyle class fan-out limit, keep the `@ParameterObject`-annotated binding record in the controller and pass a flat record of values to the service. Run `checkstyleMain` to confirm the class shape and do not add wrapper types to the service only for binding.

## History

- 2026-12-23 (FlightLog/Feature-T42, run `Feature-T42-20261223-1428`, Implementor pass 1 candidate verified by Evaluator pass 1): initial.
