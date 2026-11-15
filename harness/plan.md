# Plan

## Ticket status

- `to-do`: not started.
- `in-progress`: implementation or evaluation is active. A stopped run may leave this status until a continuation or explicit disposition.
- `awaiting-human`: implementation is paused for a named human decision or human-only acceptance check. It is nonterminal and must not hide an actionable defect.
- `done`: accepted by an Evaluator pass or explicitly accepted by an authorized human, with any unverified checks recorded in the run.
- `failed`: terminal ticket failure. A later authorized continuation uses a new run and preserves prior history.

Run outcomes (`done`, `failed`, `stopped`, or `awaiting-human`) are distinct from ticket status. A preflight stop leaves the ledger unchanged. See `harness/roles/orchestrator.md` for closeout and continuation rules.

Each ticket is implemented on a branch named exactly for its ticket ID and, after accepted closeout, merged with a merge commit into its starting branch. A blocking ticket runs on its own branch from the safely checkpointed parent ticket branch and is merged back there before the parent resumes. A ticket-branch `done` closeout is not a completed run until its merge succeeds; failed, stopped, and awaiting-human work is not merged.

## Tickets

Ticket specifications are the source of requirements. Create new specifications from [`templates/ticket.md`](templates/ticket.md), save open one-off tickets under `tickets/`, and move an accepted specification to `tickets/done/` only during closeout. This file is the status and navigation index; do not duplicate ticket requirements here. One-off types are `Agent-T<n>` for agent workflow/harness changes, `Feature-T<n>` for new application functionality, `Bug-T<n>` for correcting defective existing behavior or its API contract (including inaccurate generated API documentation), `Dev-T<n>` for development infrastructure/tooling, and `Optimization-T<n>` for improving performance, resource use, or efficiency. Optimization improves performance, resource use, or efficiency; correcting defective existing behavior remains Bug. Classify by primary deliverable. An audit finding is a separate repair ticket, not a change to the recurring audit. Split independent deliverables rather than misclassifying them. `Compliance-<nn>` definitions in `checks/` are recurring audits with cadence and a most-recent-run ledger; they retain the Auditor lifecycle and are not one-off tickets. Allocate the next unused positive integer independently within each one-off type across open and done specifications; never reuse an ID or overwrite a destination. Agent and Compliance identifiers are retained.

| Ticket | Status | Specification | Token cost |
| --- | --- | --- | --- |
| [Feature-T1](tickets/done/Feature-T1.md) | done | Airfield location as geolocation (GPS) | 9,000 tokens (estimated) |
| [Feature-T2](tickets/done/Feature-T2.md) | done | Add model type and image | not recorded |
| [Feature-T3](tickets/done/Feature-T3.md) | done | Allow models to belong to multiple pilots | not recorded |
| [Feature-T4](tickets/done/Feature-T4.md) | done | Allow flights without assigned batteries | not recorded |
| [Feature-T5](tickets/done/Feature-T5.md) | done | Record optional per-cell resistance with battery charges | not recorded |
| [Bug-T1](tickets/done/Bug-T1.md) | done | Correct the generated flight-list query contract | 18,000 tokens (estimated) |
| [Bug-T2](tickets/done/Bug-T2.md) | done | Represent request validation constraints in OpenAPI | 11,000 tokens (estimated) |
| [Bug-T3](tickets/done/Bug-T3.md) | done | Mark nullable API fields in the generated schema | 12,000 tokens (estimated) |
| [Bug-T4](tickets/done/Bug-T4.md) | done | Document model-image upload limits in OpenAPI | 12,000 tokens (estimated) |
| [Bug-T5](tickets/done/Bug-T5.md) | done | Scope OpenAPI error responses to applicable operations | 8,000 tokens (estimated) |
| [Bug-T6](tickets/done/Bug-T6.md) | done | Reject passwords over the BCrypt byte limit | 11,000 tokens (estimated) |
| [Bug-T7](tickets/done/Bug-T7.md) | done | Mark always-present response fields as required in OpenAPI | 40,000 tokens (estimated) |
| [Bug-T8](tickets/done/Bug-T8.md) | done | Document forbidden responses only for applicable operations | 30,000 tokens (estimated) |
| [Bug-T9](tickets/done/Bug-T9.md) | done | Display the fetched battery cycle count in the detail view | not recorded |
| [Dev-T1](tickets/done/Dev-T1.md) | done | Add automated real-browser checks for critical user flows | not recorded |
| [Dev-T2](tickets/done/Dev-T2.md) | done | Generate role-specific user guides from verified browser journeys | not recorded |
| [Dev-T3](tickets/done/Dev-T3.md) | done | Improve user-guide screenshot context and reuse | not recorded |
| [Agent-T1](tickets/Agent-T1.md) | to-do | Record actual ticket token usage with a post-run script | not recorded |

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
