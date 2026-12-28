# Technical Learnings

Reusable, evidence-backed technical knowledge is tracked here; per-run harness-improvement proposals remain in `harness/lessons/`.

## Consume before work

The Implementor, Evaluator, and Orchestrator read this document and list the flat topic files in `learnings/` during preflight. Scan each topic's first three lines (title, blank line, summary), then read only topics relevant to the ticket. A bounded scan method writes the first-three-line scan to an ignored file under the run folder and reads it in bounded sections or in chunks. When the scan output is truncated, repeat it with a bounded method or record the truncation as a limitation; selecting topics by file name alone does not replace the summary scan. Report `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none` in the role's existing artifact or the Orchestrator's run log. Learnings are context, not authority to override specifications, expand ticket scope, or read excluded/private inputs; report a conflict for coordinator disposition.

The Ticket Author follows the same summary scan and reads topics relevant to the proposed requirements before finalizing a ticket. If a proposed requirement conflicts with a verified limitation, report the conflict and ask the owner to reconcile or narrow the requirement; do not silently make the requirement or learning override the other.

For each pass of an orchestrated Compliance run, the Auditor reads this document after resolving the check definition and before substantive repository inspection. The Auditor scans the flat topic summaries using the bounded scan method and reads relevant topics in full. Record every path read, including summary scans, under `## Scope inspected` in the report, with the pass identified. Under `## What was verified` in the pass handoff, record `LEARNINGS LOADED: <exact topic paths>` for topics read in full, or `LEARNINGS LOADED: none`. Learnings do not change audit scope, finding classification, source-of-truth decisions, or the check definition. Standalone Auditor runs have no new learning-consumption or declaration requirement.

## Capture in every pass

The Implementor records candidates under `What was done` in its existing three-heading handoff. The Evaluator independently reviews those candidates against the current implementation and evidence and records their disposition plus its own discoveries in its existing verdict artifact. Both must include `LEARNINGS: candidates` followed by one or more list items (`- `, `* `, or `1. `), or `LEARNINGS: none - <specific reason>`. One entry may instead follow `LEARNINGS: candidates` on the same line after a dash. The plain-line and no-bullet rule applies only to the declaration line itself. Missing declarations are incomplete artifacts, not evidence that there was nothing to learn.

For each orchestrated Compliance pass, the Auditor uses the same candidate criteria and exclusions below. Under `## What was done` in its handoff, the Auditor records `LEARNINGS: candidates` with each candidate and its source references, or `LEARNINGS: none - <specific reason>`. Routine compliance findings are not automatically learning candidates. If a declaration is missing or malformed, the Orchestrator requests a metadata-only correction before evaluation, without repeating completed inspection or changing findings. An unavailable Auditor artifact is a limitation, not an implicit `none`.

Capture reusable architecture/design choices, style/naming or configuration decisions that affect consistency, and non-obvious debugging/testing pitfalls. A new such decision or verified pitfall requires a candidate; routine compliance with an already documented rule does not require another file. Each candidate states the topic, what was observed or decided, the reusable takeaway, and exact source/test/evidence references with the ticket/check and run ID. Identify existing matching topics instead of duplicating them. Do not copy private data, credentials, raw logs, transient status, or unverified conclusions.

A candidate that describes an observed failure, stale state, timing anomaly, or other unexpected run behavior must cite retained run evidence that shows that observation, or state only the verified practice and note that the observation was not retained. A candidate based only on reading test code must not claim an observed run failure. This rule applies only to candidates that claim an observation; design decisions and verified behavior need no extra log.

## Persist before closeout

The Orchestrator owns persistence. As part of learning capture, workers do not edit or commit tracked learning topics. Workers write candidates only in their normal handoff/verdict artifacts. The Orchestrator consolidates verified candidates and its own discoveries into `learnings/<kebab-case-topic>.md`. Attribute each discovery to its actual role and run. Recording it does not mean the Orchestrator performed the worker's checks. Read relevant existing topics first. Reuse an existing topic by reference when it already covers the finding. Extend it only when new verified detail warrants it.

Before any closeout after dispatch, reconcile every candidate from every pass with the latest evidence: persisted, already covered (exact topic path), or not promoted (specific unsupported/superseded/out-of-scope reason). For orchestrated audits, include all Auditor passes and independently verify each Auditor candidate against audited sources and retained run evidence. Log each disposition. A failed or paused run can yield a verified failure-mode learning, but an unaccepted implementation choice must not become a recommended convention. Retain unresolved candidates in the ignored run artifacts for continuation. Never invent filler to avoid `none`.

Write and read back each new/updated topic, verify its references and the final changed-path set, format its Markdown, scope-check it, and include it in the tracked closeout commit separately from implementation changes. For an orchestrated audit, after the audit run completes with its recorded outcome, use a separate learning-only commit without changing the Auditor-owned Compliance ledger. Record paths and commit SHA in the run log; unchanged existing topics need no new commit. No successful closeout may skip reconciliation or leave required learning writes unverified/uncommitted. A write/check/commit failure is an explicit closeout blocker; preserve evidence and report the actual stopped state, not success. A pre-dispatch stop requires only a reasoned `LEARNINGS: none` log entry, not a fabricated worker artifact or tracked change.

## Topic format

Use one concise topic per file, with these headings:

```markdown
# Topic Title

One-sentence summary for relevance scanning.

## What Happened

Verified observation/decision with originating project, ticket/check, run ID, discovering role, and exact source/test references. Ignored run evidence may supplement, but must not be the only reference future readers need.

## Takeaway

Concrete guidance and its limits, without replacing the owning specification or role contract.

## History

- YYYY-MM-DD (project/ticket, run ID, discovering role): initial or specific addition.
```

Use a date from the system clock. Preserve existing history and append only new evidence; retries must not duplicate entries. The directory tree and topic summaries are the index; no per-run index or copy of each lesson is needed. Learnings are Git-tracked and are not moved by run/lesson archival.
