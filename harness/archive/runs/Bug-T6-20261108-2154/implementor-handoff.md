## What was done

Enforced the 72 UTF-8-byte password limit for registration, login, and bootstrap-admin seeding; updated accessible auth-form validation, approved specifications, and generated API types. Commit: `4d75ad93f428a4e2ac0a47f7df9a4bbace59cac5`.

## What was verified

`backend/./gradlew test`, `checkstyleMain`, and `generateOpenApi` passed; generated ignored OpenAPI was inspected. `frontend/npm run api:types`, `typecheck`, `test` (26 tests), and `build` passed. Markdown formatting and `git diff --check` passed.

## What's uncertain

None identified. Generated `contracts/openapi.yaml` remains ignored and uncommitted as required.
