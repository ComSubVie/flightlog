# Springdoc Nullable Object Reference Customizer

Springdoc 3.3.0's nullable property customizer is off by default, so a nullable `$ref` response property needs its config property enabled plus a recognized `@Nullable` annotation; swagger-core 3.0.0 cannot produce that shape from annotations alone.

## What Happened

In FlightLog Feature-T46, the pilot and model statistics responses needed three required nullable object-reference properties: `PilotStatisticsActivityResponse.busiestDay`, `PilotStatisticsFootprintResponse.mostUsedModel`, and `PilotStatisticsFootprintResponse.mostUsedAirfield`. The ticket required reused Feature-T45 components to stay `$ref` references while accepting explicit `null` in JSON Schema 2020-12 and keeping `| null` in the generated TypeScript declarations.

Pass 2 of run `Feature-T46-20261225-0730` verified that swagger-core 3.0.0 cannot produce a nullable `$ref` from annotations alone: `@Schema(types = {"object", "null"})` on an object reference emits a sibling `$ref` plus `type: ["object", "null"]`, which Ajv 2020-12 rejects for `null` and which makes `npm run api:types` drop `| null`. `schemaResolution = Schema.SchemaResolution.INLINE` accepts `null` but inlines the referenced fields and breaks `$ref` reuse. A controller-local `OpenApiCustomizer` bean produced the wanted shape but violated the ticket's layering and generator-rule constraints.

The owner chose the configuration approach, and the refined ticket at commit `e68e9409b35d1f3c4cd1730edabb0b0ba6c312d8` added `backend/src/main/resources/application.yml` to its execution profile. Continuation run `Feature-T46-20261225-1129` set `springdoc.model-converters.java-nullable-property-customizer.enabled: true` in `backend/src/main/resources/application.yml` and added `org.jspecify.annotations.Nullable` beside `@Schema(types = {"object", "null"}, description = ...)` on the three record components. The generated contract then emitted `oneOf` with a `$ref` to the reused component and a `{type: "null"}` branch, accepted explicit `null`, and kept the `| null` client types.

The customizer is disabled by default: `SpringDocConfiguration.javaNullablePropertyCustomizer` is guarded by `@ConditionalOnProperty(name = "springdoc.model-converters.java-nullable-property-customizer.enabled", havingValue = "true")`, and `spring-configuration-metadata.json` declares `defaultValue: false`. The probes are retained at `harness/runs/Feature-T46-20261225-0730/evidence/pass2-openapi-nullable-ref-probes.md`. The generated shape and tests are recorded in `harness/runs/Feature-T46-20261225-1129/evaluation-1.md` and `harness/runs/Feature-T46-20261225-1129/evidence/eval1-01-openapi-nullable-shapes.txt`.

## Takeaway

When a springdoc 3.3.0 response component needs a nullable object reference that keeps `$ref` reuse, enable `springdoc.model-converters.java-nullable-property-customizer.enabled: true` in `application.yml` and annotate the record component with a recognized nullable annotation such as `org.jspecify.annotations.Nullable` alongside the prescribed `@Schema(types = {"object", "null"}, ...)`. Enable the setting only when the ticket's execution profile permits the config path. Do not expect `@Schema(types = {"object", "null"})` alone to produce a nullable `$ref`; do not use `schemaResolution = INLINE` when `$ref` reuse is required; and do not add a controller-local customizer when the ticket requires annotations and configuration to produce the shape.

## History

- 2026-12-25 (FlightLog/Feature-T46, runs `Feature-T46-20261225-0730` and `Feature-T46-20261225-1129`, Evaluator pass 1 of the prior run and Implementor pass 2 candidates, verified by Evaluator pass 1 of the continuation run, Orchestrator persistence): initial addition.
