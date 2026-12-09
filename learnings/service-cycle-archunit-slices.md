# Service Cycle ArchUnit Slices

Assign each Spring service class to its own ArchUnit slice and ignore every other class.

## What Happened

Dev-T29 added a production and fixture regression for service call cycles. The rule assigns each `@Service` class a slice named by its Java class and ignores classes without that annotation. It checks each service graph for cycles while still allowing acyclic service-to-service dependencies.

FlightLog run `Dev-T29-20261209-200324`, discovering role Implementor, used `backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java`. The Evaluator verified an acyclic service chain, a three-service cycle, and exclusion of fixture classes from the production import.

## Takeaway

Use direct Spring annotations to select services. Add edges only between selected service classes. Test one acyclic chain and one cycle in the fixture assertions. Keep the production import separate and exclude test fixtures by exact class.

Do not replace cycle detection with a ban on service-to-service calls.

## History

- 2026-12-09 (Dev-T29, run Dev-T29-20261209-200324, discovering role Implementor): added the service-only slice rule and fixture coverage.
