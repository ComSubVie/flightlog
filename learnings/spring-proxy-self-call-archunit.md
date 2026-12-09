# Spring Proxy Self-Call ArchUnit

Use ArchUnit's `ProxyRules` predicate to reject direct calls from a class to its own methods with Spring advice.

## What Happened

Dev-T30 added ArchUnit coverage for `@Transactional` and `@PreAuthorize` advice on target methods or their declaring classes. The rule predicate receives a `MethodCallTarget`, so the implementation checked both resolved method annotations and owner-class annotations.

FlightLog run `Dev-T30-20261209-203125`, discovering role Implementor, added fixtures for method-level and class-level advice, plus allowed controls for unadvised self-calls and calls to advised methods on another class. The independent Evaluator verified the rule and full backend regressions.

## Takeaway

Use `com.tngtech.archunit.library.ProxyRules` with its predicate overload when rules need method-level and class-level Spring advice. Test all advice combinations and allowed controls. Keep production analysis in the existing production import and exclude test fixtures explicitly.

Do not use the rule to infer authorization policy or remove valid public behavior.

## History

- 2026-12-09 (Dev-T30, run Dev-T30-20261209-203125, discovering role Implementor): added method-target and owner-class advice coverage for Spring proxy self-calls.
