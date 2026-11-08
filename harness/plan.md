# Plan

## Ticket status

- `to-do`: not started.
- `in-progress`: implementation or evaluation is active. A stopped run may leave this status until a continuation or explicit disposition.
- `awaiting-human`: implementation is paused for a named human decision or human-only acceptance check. It is nonterminal and must not hide an actionable defect.
- `done`: accepted by an Evaluator pass or explicitly accepted by an authorized human, with any unverified checks recorded in the run.
- `failed`: terminal ticket failure. A later authorized continuation uses a new run and preserves prior history.

Run outcomes (`done`, `failed`, `stopped`, or `awaiting-human`) are distinct from ticket status. A preflight stop leaves the ledger unchanged. See `harness/roles/orchestrator.md` for closeout and continuation rules.

## Tickets

Ticket specifications are the source of requirements. Create new specifications from [`templates/ticket.md`](templates/ticket.md), save open tickets under `tickets/`, and move a specification to `tickets/done/` only during an accepted closeout. This file is the status and navigation index; do not duplicate ticket requirements here.

| Ticket | Status | Specification |
| --- | --- | --- |
| [Agent-T1](tickets/done/Agent-T1.md) | done | Align agent wrappers with their role contracts |
| [Agent-T2](tickets/done/Agent-T2.md) | done | Archive accepted tickets during Orchestrator closeout |
| [Agent-T3](tickets/Agent-T3.md) | to-do | Define ticket types and migrate existing ticket IDs |
| [FL-T1](tickets/done/FL-T1.md) | done | Airfield location as geolocation (GPS) |
| [FL-T2](tickets/done/FL-T2.md) | done | Add model type and image |
| [FL-T3](tickets/FL-T3.md) | to-do | Correct the generated flight-list query contract |
| [FL-T4](tickets/FL-T4.md) | to-do | Represent request validation constraints in OpenAPI |
| [FL-T5](tickets/FL-T5.md) | to-do | Mark nullable API fields in the generated schema |
| [FL-T6](tickets/FL-T6.md) | to-do | Document model-image upload limits in OpenAPI |
| [FL-T7](tickets/FL-T7.md) | to-do | Scope OpenAPI error responses to applicable operations |

Use the [Ticket Author role](roles/ticket-author.md) to create or refine one bounded ticket. Use the [Orchestrator role](roles/orchestrator.md) to run implementation and evaluation.

## Compliance checks

Check definitions under `harness/checks/` own their scope and criteria. The ledger records the most recent run; a check is never marked done or failed.

| Check | Cadence | Last run | Result | Run | Description |
| --- | --- | --- | --- | --- | --- |
| [Compliance-01](checks/Compliance-01.md) | Monthly and after SPEC or developer-guide changes | 2026-11-08 16:25 +01:00 | clean | [Compliance-01-20261108-1625](runs/Compliance-01-20261108-1625/report.md) | Specification and guideline consistency |
| [Compliance-02](checks/Compliance-02.md) | After API changes and at least monthly | 2026-11-08 16:28 +01:00 | findings | [Compliance-02-20261108-1628](runs/Compliance-02-20261108-1628/report.md) | OpenAPI contract and generated-type compliance |
| [Compliance-03](checks/Compliance-03.md) | After agent-harness changes and at least monthly | 2026-11-08 16:41 +01:00 | findings | [Compliance-03-20261108-1641](runs/Compliance-03-20261108-1641/report.md) | Agent role and harness consistency |
| [Compliance-04](checks/Compliance-04.md) | Weekly and after documentation moves or renames | 2026-11-08 16:47 +01:00 | clean | [Compliance-04-20261108-1647](runs/Compliance-04-20261108-1647/report.md) | Markdown links and formatting |
