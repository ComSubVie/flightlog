# ArchUnit Allowed Fixture Selection

Allowed-fixture tests need at least one non-violating class that matches the rule's class selection.

## What Happened

Dev-T32 tested a `@Repository` persistence adapter that depends on `EntityManager`. The acceptance rule selected only `@Service` and `@RestController` classes, so the repository-only fixture produced an empty selected class set. The first focused check failed during the acceptance assertion.

FlightLog run `Dev-T32-20261209-204529`, discovering role Implementor, added a non-violating `@Service` control beside the repository fixture. The independent Evaluator verified the corrected fixture and the later passing architecture and full-suite checks.

## Takeaway

For a rule selected by annotation, make an allowed fixture test include a non-violating fixture that matches the selection. This prevents the acceptance assertion from passing or failing on an empty selected class set.

Keep the repository-only fixture for the permitted dependency. Keep both the rejection fixtures and the permitted control in test-only imports.

## History

- 2026-12-09 (Dev-T32, run Dev-T32-20261209-204529, discovering role Implementor): added the empty-selection fixture pitfall after the first architecture check failed.
