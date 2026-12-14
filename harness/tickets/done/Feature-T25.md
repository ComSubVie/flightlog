# Feature-T25. Manage user accounts and email logins

## Intent

Let administrators edit and delete accounts. Let each account have a name, a username, and an email address that can also be used to sign in.

### Source

Source: User request, “As admin I would like to edit a user account (not only the role setting) as well as delete an account” and “Accounts should be able to use email addresses as logins (and additionally should have a name)”. The user confirmed the choices below during ticket intake.

## Scope and contract

- Keep separate username and email fields. Users can sign in with either their username or email address and their password. Preserve exact username matching. Match email addresses without regard to case. Reject an email or username change that would make one login identifier select different accounts. Preserve the existing uniqueness and length rules for usernames. Accept common email addresses including `pilot+club@example.org` and document the supported email and name validation in the API and UI.
- Require a name, username, email address, and password for new public registrations. Keep the existing registration role and password rules. An administrator can edit an account's name, username, email address, role, and password. A blank password field on edit leaves the password unchanged; a supplied password must meet the existing registration rules. Do not expose password hashes or plaintext passwords in account responses, audit records, or logs.
- Migrate existing users without changing their IDs, usernames, passwords, roles, pilot assignments, or other data. Set each existing user's initial name to its username and leave the separate email empty, even when the username looks like an email address. Existing username logins must continue to work. Bootstrap administrators and existing development seeds without an email remain valid and receive the username as their name. An administrator can later add an email address. A pre-existing email-shaped username, including one containing `@`, must issue a token that works for subsequent protected requests.
- Only `ADMIN` can edit or delete accounts. Keep the existing `GET /api/users` and `PATCH /api/users/{id}/role` behavior and role safeguards. Add `PUT /api/users/{id}` for account editing and `DELETE /api/users/{id}` for account deletion. The edit request contains name, username, nullable email, role, and an optional password. Account responses include the name and nullable email. Return `200` with the updated account for a successful edit and `204` for a successful deletion. Document request fields, requiredness, nullability, validation, and applicable error responses in backend annotations and OpenAPI. Unauthorized and invalid operations must not change data or audit history.
- Allow an administrator to delete their own account when another administrator remains. Reject deletion of the last administrator. Make the safeguard effective for concurrent deletion attempts. Deletion removes that user's pilot-manager assignments but preserves pilot profiles, flights, comments, and audit history. Preserve historical user targets so backup export and import remain valid. Deletion is atomic, invalidates the deleted account's sessions, and does not let an old token authenticate a later account with a reused identifier.
- Invalidate the affected account's existing sessions when its login identifiers, password, or role change. If an administrator changes their own login identifiers or password, or deletes their own account, clear the local session and return to sign-in. A name-only change must not require a password change. Do not record passwords in audit details.
- Extend version-1 backup export and import to preserve names and email addresses, including accounts with no email. Older version-1 backups and legacy development seeds without these fields remain accepted. On backup Merge, omitted fields preserve a matched account's current values; new accounts default name to username and email to empty. On Replace, omitted fields use those same defaults. Legacy seeds use these defaults for new accounts. Explicit values round-trip, invalid or ambiguous identifiers cause an atomic rejection, and repeated imports remain no-ops when data is unchanged. Include the new fields in preview state binding and preserve existing session invalidation rules for imports.
- Update registration, sign-in, and `/users` views. Show account names and login identifiers to administrators, retain accessible pagination, and provide keyboard-accessible edit and delete controls. Confirm deletion before sending a request. Cancel sends no mutation request and returns focus to the invoking control. On success, refresh the visible list and manager assignments. If self-deletion succeeds, return to sign-in. Show field errors and retain the edit draft on failure.
- Update all affected statements in `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, and `backend/DEV-GUIDELINES.md`. Update the administrator guide content and README where account setup or management changes. Review the documents for contradictions. Regenerate and review the ignored OpenAPI output and tracked frontend declarations.
- Prerequisites: None. Email delivery, address verification, password recovery, and account self-service editing are outside this ticket.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Feature-T25.md`
- `harness/tickets/done/Feature-T25.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `README.md`
- `backend/DEV-GUIDELINES.md`
- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

## Mechanical checks

Durable automated tests:

- `account-login-identifiers`: Register and authenticate a new account by username and mixed-case email, including a plus-addressed email. Use the resulting token on a protected route. Test an existing email-shaped bootstrap username the same way. Reject missing name or email on registration, invalid values, duplicate emails, and cross-field identifier collisions without writes. Retain valid legacy username login and existing password boundaries.
- `account-admin-operations`: Exercise edit and delete through the public API as `ADMIN`, `PILOT`, `VIEWER`, and anonymous callers. Check name, username, email, role, password, validation errors, unknown users, unchanged-password edits, old and new credentials, session invalidation, and no secret values in responses or audit entries. Check the existing role endpoint and its safeguards. Rejected requests leave records and audits unchanged.
- `account-deletion-history`: Delete an assigned manager and assert that manager links disappear while profiles, flights, comments, and audit entries remain. Export and restore a backup with the deleted user's historical targets. Test self-deletion with a second administrator, last-administrator rejection, concurrent attempts to delete the final administrators, and rejection of an old token after identifier reuse.
- `account-migration-backup`: Start from a populated pre-migration database with users, credentials, manager links, flights, comments, and audits. Assert every promised field and relationship after migration, including an email-shaped username. Round-trip names and nullable email through version-1 export, Merge, and Replace. Test old version-1 omissions for matched and new records, explicit updates, no-op imports, conflict rollback, preview staleness after each new field changes, and legacy seed and bootstrap startup.
- `account-contract-ui`: Assert the generated request and response schemas, required and nullable fields, validation, and endpoint statuses against the runtime behavior. Update conflicting assertions in `FlightLogApiIntegrationTest`, backup tests, and seed tests. Component tests cover registration errors, edit success and failure, role and password changes, self-session handling, deletion, and accounts beyond the first page. Browser tests use keyboard input to exercise confirmation and focus, and observe request starts to prove Cancel sends no mutation.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`. Review the generated contract. From `frontend/`, run `npm run api:types`, inspect the tracked declaration diff, repeat generation to confirm it is clean, then run `npm run typecheck`, `npm test`, and `npm run build`. Run the configured browser checks.
- Format changed Markdown files with the repository formatter and run `git diff --check`.

## One-time manual verification

None. The durable tests cover the requested behavior.

## Acceptance criteria

1. New accounts can sign in using either username or email, and existing accounts retain access. The reported bootstrap email-username failure is fixed. `account-login-identifiers` and `account-migration-backup` prove these outcomes.
2. Administrators can edit account details and delete accounts under the stated safeguards. Non-admin users cannot perform these actions. `account-admin-operations`, `account-deletion-history`, and `account-contract-ui` prove these outcomes.
3. Deletion preserves flight data and history, removes manager assignments, and prevents old-session reuse. Backup and migration behavior preserve existing data. `account-deletion-history` and `account-migration-backup` prove these outcomes.
4. The UI, specifications, generated contracts, and applicable checks agree with the new behavior. `account-contract-ui` and the listed project checks provide the evidence.

## Specification changes

Update the listed shared, backend, and frontend specifications for the changed account, authentication, backup, and authorization behavior.
