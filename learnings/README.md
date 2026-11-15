# Technical Learnings

Reusable, evidence-backed technical knowledge is tracked here; per-run harness-improvement proposals remain in `harness/lessons/`.

## Consume before work

The Implementor, Evaluator, and Orchestrator read this document and list the role directories here during preflight. Scan each topic's first three lines (title, blank line, summary), then read only topics relevant to the ticket. Report `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none` in the role's existing artifact or the Orchestrator's run log. Learnings are context, not authority to override specifications, expand ticket scope, or read excluded/private inputs; report a conflict for coordinator disposition.

## Capture in every pass

The Implementor records candidates under `What was done` in its existing three-heading handoff. The Evaluator independently reviews those candidates against the current implementation and evidence and records their disposition plus its own discoveries in its existing verdict artifact. Both must include `LEARNINGS: candidates` followed by the items, or `LEARNINGS: none - <specific reason>`. Missing declarations are incomplete artifacts, not evidence that there was nothing to learn.

Capture reusable architecture/design choices, style/naming or configuration decisions that affect consistency, and non-obvious debugging/testing pitfalls. A new such decision or verified pitfall requires a candidate; routine compliance with an already documented rule does not require another file. Each candidate states the topic, what was observed or decided, the reusable takeaway, and exact source/test/evidence references with the ticket/check and run ID. Identify existing matching topics instead of duplicating them. Do not copy private data, credentials, raw logs, transient status, or unverified conclusions.

## Persist before closeout

The Orchestrator owns persistence, so workers need no permission to edit tracked learnings or change the index. Workers write candidates only in their normal handoff/verdict artifacts. The Orchestrator consolidates verified candidates and its own discoveries into `learnings/orchestrator/<kebab-case-topic>.md`, attributing each discovery to its actual role and run; recording it does not mean the Orchestrator performed the worker's checks. Read relevant existing topics across all role directories first. Reuse an existing topic by reference when it already covers the finding; extend an Orchestrator-owned topic only when new verified detail warrants it. Do not rewrite another role's topic; cite it and record only the additional detail under `orchestrator/`.

Before any closeout after dispatch, reconcile every candidate from every pass with the latest evidence: persisted, already covered (exact topic path), or not promoted (specific unsupported/superseded/out-of-scope reason). A failed or paused run can yield a verified failure-mode learning, but an unaccepted implementation choice must not become a recommended convention. Retain unresolved candidates in the ignored run artifacts for continuation. Never invent filler to avoid `none`.

Write and read back each new/updated topic, verify its references and the final changed-path set, format its Markdown, scope-check it, and include it in the tracked closeout commit separately from implementation changes. For an audit, use a separate learning-only commit without changing the Auditor-owned ledger. Record paths and commit SHA in the run log; unchanged existing topics need no new commit. No successful closeout may skip reconciliation or leave required learning writes unverified/uncommitted. A write/check/commit failure is an explicit closeout blocker; preserve evidence and report the actual stopped state, not success. A pre-dispatch stop requires only a reasoned `LEARNINGS: none` log entry, not a fabricated worker artifact or tracked change.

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
