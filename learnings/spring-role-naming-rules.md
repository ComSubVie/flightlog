# Spring Role Naming Rules

Select Spring controller and repository naming checks by type, not by package name.

## What Happened

Dev-T31 added ArchUnit suffix rules for `@RestController` classes and Spring Data `Repository` interfaces. The controller rule excludes classes annotated with `@RestControllerAdvice`. Synthetic mismatches, matching controls, advice, and plain non-Spring fixtures proved the selectors.

FlightLog run `Dev-T31-20261209-210820`, discovering role Implementor, added both rules to `backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java`. The independent Evaluator verified production pass, fixture rejection and acceptance, and fixture exclusion.

## Takeaway

Require `Controller` on selected `@RestController` classes except `@RestControllerAdvice`. Require `Repository` on interfaces assignable to Spring Data `Repository`. Do not infer these roles by package or class name.

Do not require a `Service` suffix. Support beans may use role-specific names.

## History

- 2026-12-09 (Dev-T31, run Dev-T31-20261209-210820, discovering role Implementor): added role-based controller and repository naming rules.
