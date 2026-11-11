# Plan

## Ticket status

- `to-do`: not started.
- `in-progress`: implementation or evaluation is active. A stopped run may leave this status until a continuation or explicit disposition.
- `awaiting-human`: implementation is paused for a named human decision or human-only acceptance check. It is nonterminal and must not hide an actionable defect.
- `done`: accepted by an Evaluator pass or explicitly accepted by an authorized human, with any unverified checks recorded in the run.
- `failed`: terminal ticket failure. A later authorized continuation uses a new run and preserves prior history.

Run outcomes (`done`, `failed`, `stopped`, or `awaiting-human`) are distinct from ticket status. A preflight stop leaves the ledger unchanged. See `harness/roles/orchestrator.md` for closeout and continuation rules.

## Tickets

Ticket specifications are the source of requirements. Create new specifications from [`templates/ticket.md`](templates/ticket.md), save open one-off tickets under `tickets/`, and move an accepted specification to `tickets/done/` only during closeout. This file is the status and navigation index; do not duplicate ticket requirements here. One-off types are `Agent-T<n>` for agent workflow/harness changes, `Feature-T<n>` for new application functionality, `Bug-T<n>` for correcting defective existing behavior or its API contract (including inaccurate generated API documentation), `Dev-T<n>` for development infrastructure/tooling, and `Optimization-T<n>` for improving performance, resource use, or efficiency. Optimization improves performance, resource use, or efficiency; correcting defective existing behavior remains Bug. Classify by primary deliverable. An audit finding is a separate repair ticket, not a change to the recurring audit. Split independent deliverables rather than misclassifying them. `Compliance-<nn>` definitions in `checks/` are recurring audits with cadence and a most-recent-run ledger; they retain the Auditor lifecycle and are not one-off tickets. Allocate the next unused positive integer independently within each one-off type across open and done specifications; never reuse an ID or overwrite a destination. Agent and Compliance identifiers are retained.

| Ticket | Status | Specification | Token cost |
| --- | --- | --- | --- |
| [Agent-T1](tickets/done/Agent-T1.md) | done | Align agent wrappers with their role contracts | 6,000 tokens (estimated) |
| [Agent-T2](tickets/done/Agent-T2.md) | done | Archive accepted tickets during Orchestrator closeout | 10,000 tokens (estimated) |
| [Agent-T3](tickets/done/Agent-T3.md) | done | Define ticket types and migrate existing ticket IDs | 12,000 tokens (estimated) |
| [Agent-T4](tickets/done/Agent-T4.md) | done | Apply consolidated lesson proposals to harness guidance | 22,000 tokens (estimated) |
| [Agent-T5](tickets/done/Agent-T5.md) | done | Simplify commit-scope path declarations without broadening access | 18,000 tokens (estimated) |
| [Agent-T6](tickets/done/Agent-T6.md) | done | Create follow-up tickets automatically from Learner proposals | not recorded |
| [Agent-T7](tickets/done/Agent-T7.md) | done | Partition archived runs and audits with separate ID and timestamp fields | not recorded |
| [Agent-T8](tickets/done/Agent-T8.md) | done | Track token costs in ticket and archived-run indexes | not recorded |
| [Agent-T9](tickets/done/Agent-T9.md) | done | Align ticket verification criteria with available capabilities | not recorded |
| [Agent-T10](tickets/done/Agent-T10.md) | done | Check project rules before choosing an implementation | not recorded |
| [Agent-T11](tickets/done/Agent-T11.md) | done | Specify caller identities in authorization tests | not recorded |
| [Agent-T12](tickets/done/Agent-T12.md) | done | Store ticket-run runtime artifacts in run-local evidence folders | not recorded |
| [Agent-T13](tickets/done/Agent-T13.md) | done | Separate durable tests from run evidence in ticket specifications | not recorded |
| [Agent-T14](tickets/done/Agent-T14.md) | done | Move archived records under a shared archive root | not recorded |
| [Agent-T15](tickets/done/Agent-T15.md) | done | Enable required shell verification for Ticket Author | not recorded |
| [Agent-T16](tickets/Agent-T16.md) | to-do | Isolate ticket implementation on dedicated branches | not recorded |
| [Agent-T17](tickets/done/Agent-T17.md) | done | Record human decisions and acceptance in paused ticket runs | not recorded |
| [Agent-T18](tickets/done/Agent-T18.md) | done | Preserve evidence for every Evaluator invocation | not recorded |
| [Agent-T19](tickets/done/Agent-T19.md) | done | Identify the invocation in every Evaluator response | not recorded |
| [Agent-T20](tickets/done/Agent-T20.md) | done | Produce whitespace-safe Evaluator responses | not recorded |
| [Agent-T21](tickets/done/Agent-T21.md) | done | Check ticket verification against Evaluator requirements | not recorded |
| [Agent-T22](tickets/done/Agent-T22.md) | done | Check actual Evaluator response formatting before return | not recorded |
| [Agent-T23](tickets/done/Agent-T23.md) | done | Track lesson application through ticket closeout | not recorded |
| [Agent-T24](tickets/done/Agent-T24.md) | done | Add scenario-driven Ticket Author safeguards | not recorded |
| [Agent-T25](tickets/done/Agent-T25.md) | done | Keep run-log ticket links valid at closeout | not recorded |
| [Agent-T26](tickets/done/Agent-T26.md) | done | Clarify Learner history and output contract | not recorded |
| [Agent-T27](tickets/done/Agent-T27.md) | done | Add Optimization ticket type across the harness | not recorded |
| [Agent-T28](tickets/done/Agent-T28.md) | done | Strengthen Evaluator review and verification safeguards | not recorded |
| [Agent-T29](tickets/done/Agent-T29.md) | done | Strengthen Implementor boundaries and verification | not recorded |
| [Agent-T30](tickets/done/Agent-T30.md) | done | Strengthen Orchestrator run and closeout safeguards | not recorded |
| [Agent-T31](tickets/done/Agent-T31.md) | done | Strengthen Ticket Author source and evidence safeguards | not recorded |
| [Agent-T32](tickets/done/Agent-T32.md) | done | Strengthen Archiver eligibility and index verification | 36,000 tokens (estimated) |
| [Agent-T33](tickets/done/Agent-T33.md) | done | Reconcile token-cost live-index validation with the current plan | not recorded |
| [Agent-T34](tickets/done/Agent-T34.md) | done | Keep Orchestrator lifecycle changes out of maintenance commits | not recorded |
| [Agent-T35](tickets/done/Agent-T35.md) | done | Reconcile all archive repair permissions before migration | not recorded |
| [Agent-T36](tickets/done/Agent-T36.md) | done | Support authorized archive batches with continuation lessons and link repairs | not recorded |
| [Agent-T37](tickets/done/Agent-T37.md) | done | Require source-faithful parser fixtures | not recorded |
| [Agent-T38](tickets/done/Agent-T38.md) | done | Dispatch Evaluators with criterion-required evidence | not recorded |
| [Agent-T39](tickets/done/Agent-T39.md) | done | Preserve human-response provenance during continuation | not recorded |
| [Agent-T40](tickets/done/Agent-T40.md) | done | Allow exact handoff gate scope declaration | not recorded |
| [Agent-T41](tickets/done/Agent-T41.md) | done | Align archive regressions with current evidence locations | not recorded |
| [Agent-T42](tickets/done/Agent-T42.md) | done | Parse all ticket groups in token-cost validation | not recorded |
| [Agent-T43](tickets/Agent-T43.md) | to-do | Reject placeholder Implementor handoffs in the completeness gate | not recorded |

| [Feature-T1](tickets/done/Feature-T1.md) | done | Airfield location as geolocation (GPS) | 9,000 tokens (estimated) |
| [Feature-T2](tickets/done/Feature-T2.md) | done | Add model type and image | not recorded |
| [Bug-T1](tickets/done/Bug-T1.md) | done | Correct the generated flight-list query contract | 18,000 tokens (estimated) |
| [Bug-T2](tickets/done/Bug-T2.md) | done | Represent request validation constraints in OpenAPI | 11,000 tokens (estimated) |
| [Bug-T3](tickets/done/Bug-T3.md) | done | Mark nullable API fields in the generated schema | 12,000 tokens (estimated) |
| [Bug-T4](tickets/done/Bug-T4.md) | done | Document model-image upload limits in OpenAPI | 12,000 tokens (estimated) |
| [Bug-T5](tickets/done/Bug-T5.md) | done | Scope OpenAPI error responses to applicable operations | 8,000 tokens (estimated) |
| [Bug-T6](tickets/done/Bug-T6.md) | done | Reject passwords over the BCrypt byte limit | 11,000 tokens (estimated) |
| [Bug-T7](tickets/done/Bug-T7.md) | done | Mark always-present response fields as required in OpenAPI | 40,000 tokens (estimated) |
| [Bug-T8](tickets/done/Bug-T8.md) | done | Document forbidden responses only for applicable operations | 30,000 tokens (estimated) |
| [Dev-T1](tickets/Dev-T1.md) | to-do | Add automated real-browser checks for critical user flows | not recorded |
| [Dev-T2](tickets/Dev-T2.md) | to-do | Generate role-specific user guides from verified browser journeys | not recorded |

Optimization ticket rows follow Dev rows, after all other one-off ticket type groups.

Token-cost reconstruction uses only the associated run metrics and closeout evidence; retired IDs resolve solely through the legacy mapping below. Values use integer tokens and retain estimated/actual provenance. `not recorded` means no complete, reliable value is evidenced; it is not zero. Compliance audit runs are separate and excluded from one-off ticket totals.

### Legacy ticket ID mapping

These retired IDs are permanent navigation aliases only; do not allocate them to new work. Follow the exact mapping to resolve a legacy specification reference. Historical run and lesson files retain their original names and IDs, which resolve to the canonical specifications below.

| Retired ID and former path        | Canonical ID and current path            |
| --------------------------------- | ---------------------------------------- |
| `FL-T1` — `tickets/done/FL-T1.md` | [Feature-T1](tickets/done/Feature-T1.md) |
| `FL-T2` — `tickets/done/FL-T2.md` | [Feature-T2](tickets/done/Feature-T2.md) |
| `FL-T3` — `tickets/FL-T3.md`      | [Bug-T1](tickets/done/Bug-T1.md)         |
| `FL-T4` — `tickets/FL-T4.md`      | [Bug-T2](tickets/done/Bug-T2.md)         |
| `FL-T5` — `tickets/FL-T5.md`      | [Bug-T3](tickets/done/Bug-T3.md)         |
| `FL-T6` — `tickets/FL-T6.md`      | [Bug-T4](tickets/done/Bug-T4.md)         |
| `FL-T7` — `tickets/FL-T7.md`      | [Bug-T5](tickets/done/Bug-T5.md)         |

Use the [Ticket Author role](roles/ticket-author.md) to create or refine one bounded ticket. Use the [Orchestrator role](roles/orchestrator.md) to run implementation and evaluation.

Use the [Archiver role](roles/archiver.md) for explicit archive maintenance of settled lessons and fully learned completed runs, or for specifically owner-requested exceptions with unresolved blockers recorded. Archiving does not apply or resolve proposals or change ticket/check status.

## Compliance checks

Check definitions under `harness/checks/` own their scope and criteria. The ledger records the most recent run; a check is never marked done or failed.

| Check | Cadence | Last run | Result | Run | Description |
| --- | --- | --- | --- | --- | --- |
| [Compliance-01](checks/Compliance-01.md) | Monthly and after SPEC or developer-guide changes | 2026-11-09 08:47 +01:00 | clean | [Compliance-01-20261109-0847](archive/audits/Compliance-01-20261109-0847/report.md) | Specification and guideline consistency |
| [Compliance-02](checks/Compliance-02.md) | After API changes and at least monthly | 2026-11-09 08:50 +01:00 | findings | [Compliance-02-20261109-0850](archive/audits/Compliance-02-20261109-0850/report.md) | OpenAPI contract and generated-type compliance |
| [Compliance-03](checks/Compliance-03.md) | After any agent, gate, ticket-template, or plan-workflow change and at least monthly | 2026-11-09 09:01 +01:00 | findings | [Compliance-03-20261109-0901](archive/audits/Compliance-03-20261109-0901/report.md) | Agent role and harness consistency |
| [Compliance-04](checks/Compliance-04.md) | Weekly and after documentation moves or renames | 2026-11-09 09:11 +01:00 | clean | [Compliance-04-20261109-0911](archive/audits/Compliance-04-20261109-0911/report.md) | Markdown links and formatting |
| [Compliance-05](checks/Compliance-05.md) | Quarterly and before each planning session | — | not run | — | Authored documentation health and staleness |
| [Compliance-07](checks/Compliance-07.md) | After Dev-T2 is accepted, after guide-generator changes, and before releases that include guide changes | — | not run | — | Generated user-guide completeness, accuracy, and privacy |
