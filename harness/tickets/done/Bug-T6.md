# Bug-T6. Reject passwords over the BCrypt byte limit

## Intent

The registration request currently permits passwords up to 100 characters, but the configured BCrypt encoder accepts at most 72 UTF-8 input bytes. Longer inputs can fail during hashing or be treated as the same truncated secret. The approved policy is to reject passwords over 72 UTF-8 bytes before hashing or matching and clearly communicate this limit.

## Scope and contract

- Enforce a maximum of 72 UTF-8 bytes for passwords sent to `POST /api/auth/register` and `POST /api/auth/login`. Keep registration's existing minimum of 8 characters, nonblank rule, and 100-character maximum; the byte limit is an additional constraint, not a character-count substitute.
- Reject a request exceeding the byte limit before BCrypt encode/match with HTTP 400 and the existing `ApiErrorResponse.fieldErrors.password` shape. Do not truncate, normalize, pre-hash, or otherwise transform passwords.
- Apply the same 72 UTF-8 byte maximum to the configured bootstrap-admin password before `AdminSeeder` calls the password encoder. Invalid configured credentials must fail explicitly with a clear startup/configuration error; do not silently skip seeding or truncate the password.
- Update the registration and login UI to measure UTF-8 bytes, prevent submission above the limit, and show an accessible password-field error. Keep login's existing minimum/blank behavior and registration's current minimum/character limit. Ensure a multibyte password is accepted when its UTF-8 encoding is at most 72 bytes.
- Update `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` consistently to document the approved password rule and validation response. Update backend validation/OpenAPI annotations or supported schema descriptions to document the byte constraint without misrepresenting it as a 72-character maximum; regenerate the ignored OpenAPI and tracked frontend API types where applicable. Do not hand-edit `contracts/openapi.yaml`.
- Preserve username behavior, BCrypt algorithm/configuration, existing password hashes, JWT behavior, authorization, registration role behavior, and unrelated auth behavior. Do not add password pre-hashing or a new encoder/dependency.
- Prerequisites: None. The policy decision is resolved: reject input exceeding 72 UTF-8 bytes.

### Scope-gate allowances

- `docs/SPEC.md`
- `backend/SPEC.md`
- `frontend/SPEC.md`

No other non-source paths are required; application source and tests are within existing source prefixes.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Backend public HTTP tests cover registration acceptance at exactly 72 UTF-8 bytes and rejection at 73 bytes, asserting HTTP 400 and `fieldErrors.password`. Include ASCII and multibyte UTF-8 examples, including a code point that crosses the byte boundary; confirm valid multibyte input at the limit is accepted.
- Backend public HTTP tests verify login rejects an over-limit password with the validation error before credential lookup/matching, while a valid-length wrong password retains the existing 401 response and accepted login behavior is unchanged.
- Test the shared byte-count rule directly or through public requests for mixed-width UTF-8 strings; character count alone must not determine acceptance.
- Test bootstrap-admin startup/seeding with a password at 72 UTF-8 bytes and one at 73 bytes; the valid value seeds successfully and the invalid value fails explicitly before encoding or persistence.
- Add generated-contract assertions that password fields document the existing character/nonblank constraints and the 72-byte limit without claiming `maxLength: 72`; assert applicable 400 response shape remains `ApiErrorResponse`.
- Frontend tests cover ASCII and multibyte byte-boundary validation, accessible field-level error display, and preventing register/login submission for over-limit input.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run api:types`; review tracked generated type changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"`, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Confirm register and login forms communicate the 72-byte maximum and reject a 73-byte UTF-8 password with an accessible password error before submitting.
- Confirm 72-byte multibyte input is accepted by client validation and that backend validation remains authoritative.

## Acceptance criteria (the Evaluator judges)

- Registration, login, and bootstrap-admin password inputs exceeding 72 UTF-8 bytes are rejected before reaching BCrypt; no truncation or preprocessing occurs.
- Exactly 72-byte passwords are accepted, including multibyte values, subject to the existing registration requirements.
- API errors preserve the existing 400 error shape; a valid-length invalid login retains the existing 401 behavior.
- Frontend guidance and validation measure encoded UTF-8 bytes, and generated API documentation does not confuse byte limits with character-count limits.
- All three approved specifications agree with implementation, and required backend/frontend checks pass.

## Optional: Specification changes

The exact shared, backend, and frontend SPEC files above may change to record the approved policy. Review all related authentication/password statements for consistency; do not alter any unrelated policy.
