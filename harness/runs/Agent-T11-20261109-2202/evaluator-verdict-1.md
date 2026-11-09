Invocation: 1

Reviewed commit: `ea4ec75baaeb2f8204d7df51f300065ca7ea04bf` (`harness/templates/ticket.md` only).

Verdict: **awaiting-human**

## Assessment

The added guidance meets the substantive authorization criteria on direct review. For authentication-only access, it requires a successful authenticated non-admin caller. For role- or resource-restricted access, it requires named allowed and denied callers exercising the applicable rules. It is conditional on API authorization behavior affected by the ticket, does not prescribe unrelated tests or policy, and the commit changes no application code, authorization behavior, or permissions.

The required Bug-T8 prompting sources and the cited run artifact `evidence/authorization-template-review.md` were inspected. The artifact exists and is consistent with the ticket and the relevant `backend/SPEC.md` rules: its `GET /api/pilots` example is authentication-only, and its `GET /api/users` example tests the ADMIN restriction with an ADMIN success and non-admin denial. The ticket requires either a role-restricted or resource-authorized example, so the role example satisfies that manual check. The template wording also covers resource rules, such as the assigned-manager-or-ADMIN rule for updating a pilot.

The change has no durable automated test proving the new template guidance. The cited artifact explicitly describes its scenarios as review scenarios, not durable tests. In the ticket, the section titled “Durable automated tests” lists reviewer scenario reviews rather than named automated tests or assertions; the one-time verification is Implementor-performed manual review. This leaves an unresolved policy question: whether the Evaluator rule requiring automated proof for a behavioral change applies to a non-executable harness-template change that alters future ticket-authoring guidance. The ticket and its manual-only plan do not resolve that question.

## Checks rerun

- `frontend/node_modules/.bin/prettier --check harness/templates/ticket.md`: passed.
- `git diff ea4ec75baaeb2f8204d7df51f300065ca7ea04bf^ ea4ec75baaeb2f8204d7df51f300065ca7ea04bf --check`: passed.
- The ticket classifies this as a harness-only Markdown change, so application builds and tests are not applicable. I did not treat the cited manual review as automated test proof.
- The handoff reports the mutating `make -o install format-markdown FILES="harness/templates/ticket.md"` command passed unchanged; I did not rerun that formatter command, and independently confirmed the file with the non-mutating Prettier check above.

## Human decision required

Before acceptance, the human must decide and record whether a non-executable harness-template instruction change requires a durable automated behavior test under the Evaluator rule. If yes, specify the acceptable test and exact repository path, and update the ticket scope-gate allowances if that path is not already allowed; the current ticket lists `harness/templates/ticket.md`, `harness/plan.md`, and the Agent-T11 ticket paths. If no, confirm that the direct template review and the documented manual scenarios are sufficient for this class of change. This decision determines whether the present evidence can satisfy acceptance or whether a new test and implementation pass are required; I do not waive the automated-test rule or invent a test requirement on the human’s behalf.

The worktree also has a modified `harness/plan.md` and an untracked active run directory. Neither is part of the reviewed implementation commit, which changes only `harness/templates/ticket.md`; I made no edits.
