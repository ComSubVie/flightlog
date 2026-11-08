# <ticket-id>. <Short imperative title>

## Intent

<Describe the user-visible problem or desired outcome, who is affected, and the current behavior.>

## Scope and contract

- <State the exact behavior, constraints, compatibility requirements, exclusions, and affected roles/surfaces.>
- <For API work, name the endpoint/schema changes and required OpenAPI/type generation and review.>
- <For UI work, name affected views, states, and accessibility expectations.>
- <List prerequisites or dependencies, or say None.>

### Scope-gate allowances

<List each exact additional path needed outside the built-in commit-scope allowlist. Each path must be in the gate's declarable-path set. Say None if no additional path is needed. Generated files must follow the repository's tracking policy.>

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- <For each acceptance behavior, name the automated test and its observable assertion, including relevant failure, boundary, fallback, and authorization cases.>

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` when generated frontend types consume the change, then review the diff.
- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- <Give reproducible steps and the expected observation, or say None. Distinguish human-only checks from checks the Implementor can perform.>

## Acceptance criteria (the Evaluator judges)

- <State specific, externally observable outcomes and required regression behavior.>
- <State applicable project checks and that behavior outside the declared scope remains unchanged.>

## Optional: Specification changes

<Name which SPEC files may change and the consistency review required, or say None.>
