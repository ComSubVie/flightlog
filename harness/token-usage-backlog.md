# Token-usage improvements and remaining work

The owner requested the lightweight lane and shared lifecycle automation on 2026-12-03. This review records the current working tree on that date. Several additions remain uncommitted. A ticket's location or ledger status alone does not prove that its implementation works.

The remaining work below is not authorization to implement it. Preserve protected-input rules, explicit failures, required tests, and truthful acceptance evidence.

## Implemented capabilities

| Capability | Current evidence | Remaining boundary |
| --- | --- | --- |
| Single-agent low-risk lane, original item 1 | [Lightweight contract](roles/lightweight.md), its agent wrapper, routing, and the lightweight end-to-end CLI test. | Explicit profiles remain required. Policy, security, API, dependency, and behavior changes remain excluded. |
| Shared ordinary lifecycle, original item 2 | [Runner](scripts/run-ticket.mjs) provides `start`, `check`, `commit`, and `closeout`. [The command reference](README.md) defines both lanes and their acceptance owners. | Automation covers one implementation commit. Revisions, blocking children, continuations, and protected-input exceptions remain unsupported. |
| Current-time events for established manual runs | `manual-event` appends a timestamped event and updates the heartbeat. Its CLI test passed in this review. [The Orchestrator contract](roles/orchestrator.md) directs applicable manual runs to the shared helpers. | It does not initialize, resume, or finalize a run. It refuses logs with final footers. |
| Pass manifests for established manual runs | `manual-manifest` derives paths from pinned commits, includes both rename endpoints, and runs the existing scope gate. Its CLI tests passed in this review. | Existing allowance files remain inputs. It does not infer authorization or prepare closeout amendments. |
| Bounded non-done ledger transitions | `manual-status` changes an existing ticket row while preserving unrelated plan content. Its tests cover unrelated changes, duplicate identities, and incidental ticket mentions. | Missing-row insertion, `done` closeout, and general lifecycle authorization remain outside this helper. |
| Verified commits for manual runs | `commit-staged` adds the required trailer and verifies the parent, tree, and message. Its CLI tests passed. [The shared commit contract](commit-messages.md) directs complete-index manual commits to it. | It does not stage files or replace scope and formatting checks. Path-limited commits retain their existing procedure. |
| Read-only manual record checks | `manual-record-check` checks supported log structure, timestamps, dispatch and return records, gate records, artifact counts, and final sections. | It supports single-segment logs without code fences. It does not establish evidence truth, revision-budget correctness, heartbeat history, or acceptance. |
| Read-only completed merge checks | `manual-merge-check` compares pinned refs, parents, ancestry, trees, reviewed message, trailers, and clean target state. | The caller supplies authoritative SHAs and the previously reviewed message. The command does not perform closeout, merge branches, or prove ledger correctness. |

Do not recreate these operations as inline Python or Node scripts when the shared command supports the required boundary. Extend the existing command and its tests for a justified missing case.

## Remaining original recommendations

| Original item | Status | Remaining work and acceptance evidence |
| --- | --- | --- |
| 3. Short core and conditional role procedures | Partial | [Agent-T62](tickets/done/Agent-T62.md) added navigation headings to two role contracts. Routing avoids loading full contracts for eligible lightweight work. Full-lane rules are not yet split into conditional procedures. Compare loaded context on equivalent tickets without dropping applicable rules. |
| 4. Separate technical rejection from administrative correction | Partial | [Implementor](roles/implementor.md) and [Evaluator](roles/evaluator.md) contracts already permit narrowly defined handoff-only corrections without rerunning every completion check. Missing learning declarations still require correction. Reduce administrative cycles without accepting missing or misleading technical evidence. |
| 5. Reuse unchanged verification evidence | Partial | The runner rejects stale repository fingerprints. The role contracts permit narrow same-run metadata-only reuse. Neither provides general reuse across revisions or runs. Any future reuse must account for source, configuration, toolchain, generated artifacts, relevant inputs, and explicit per-pass requirements. |
| 6. Target checks and reduce broad audits | Partial, narrow scope only | [Agent-T54](tickets/done/Agent-T54.md) excludes archive content from Compliance-04. [Agent-T60](tickets/done/Agent-T60.md) specifies reporting skipped in-scope formatter paths. [Agent-T61](tickets/done/Agent-T61.md) preserves the archive non-repair decision. The corresponding procedure exists in [Compliance-04](checks/Compliance-04.md). These changes do not implement general risk-based audit selection or change cadence. Preserve explicit ticket-required audits until authorized otherwise. |
| 7. Selective learning capture and less evidence duplication | Partial | Lightweight runs omit mandatory learning declarations. Runner command logs retain reusable evidence. Full-lane learning declarations and reconciliation remain mandatory under [the learning contract](../learnings/README.md). Reduce duplicated full-lane evidence without losing discoveries or unresolved findings. |
| 8. Model capability matched to risk and uncertainty | Partial | Existing roles already distinguish mid-tier implementation from higher-tier judgment. This is not a measured risk-based routing policy. Compare tokens, elapsed time, cost, and defects on equivalent tickets before claiming savings. |

## Concrete gaps and safety conditions

The following changes remain outside the current mechanical extension. They affect how agents load rules, judge evidence, select checks, or capture knowledge. Implement them as separate bounded changes with explicit acceptance evidence.

| Item | What is missing | Safe implementation boundary |
| --- | --- | --- |
| 3. Conditional procedures | A procedure inventory, a short mandatory core per role, and deterministic selection of applicable procedures. Headings alone do not reduce loaded context. | Keep common safety and ownership rules mandatory. Test routing for ordinary work, audits, revisions, continuations, blocking children, human acceptance, and recovery. Stop on unknown cases. Compare applicable rules before and after the split, not just file sizes. |
| 4. Administrative corrections | One correction path that identifies the exact missing declaration, retains the technical verdict, and references the corrected artifact without another implementation cycle. | Preserve the existing narrow equivalence requirements and revision counting. Missing scenario evidence, changed implementation, or failed checks remain technical work. Test both a declaration-only correction and a missing-evidence rejection. Changes to required declarations or revision budgets need a separate policy decision. |
| 5. Evidence reuse | A reusable evidence record with command arguments, working directory, inputs, toolchain identity, result, and provenance. General reuse across revisions or runs remains unsupported. | First support only explicitly permitted same-run metadata corrections. Refuse reuse for changed or unknown inputs, failed checks, external state, and explicit per-pass reruns. Test each invalidation boundary before broadening reuse. Unchanged HEAD alone never establishes equivalence. |
| 6. Targeted checks | A mapping from changed paths and affected contracts to required checks, plus evidence that it catches affected violations. Archive exclusions do not provide this mapping. | Add a recommendation/report step first. Do not remove ticket-required checks, application checks, or scheduled audits. Changing those obligations requires an explicit policy decision and regression evidence. |
| 7. Selective capture and canonical evidence | Full-lane artifacts still repeat command evidence and require learning declarations on every pass. A shared convention must identify one retained result and its exact consumers. | Start with references to existing command logs instead of copied output. Preserve provenance, candidate disposition, unresolved findings, and all required declarations. Making declarations optional requires an explicit policy decision. |
| 8. Risk-based model selection | A risk classification, an allowed role/model mapping, escalation rules, and measured comparisons across similar tickets. The lifecycle runner does not launch models. | Keep current role assignments until a routing policy is approved. Never infer a model from command success or bypass an explicitly requested model. Measure defects and total tokens as well as model cost. |

## Follow-ups from Agent-T62 and Agent-T54

| Priority | Status | Remaining scope |
| --- | --- | --- |
| Clarify lifecycle permissions before execution | Open | Distinguish content inspection, metadata queries, staging, and deliverable edits. Detect conflicts before dispatch. Shared commands must accept explicit read boundaries rather than assume that broad repository fingerprinting is always permitted. |
| Prevent missing commit trailers | Implemented for complete-index commits | Use `commit-staged` rather than rebuilding the commit procedure. Continue to verify path-limited commits. Do not add a second equivalent helper. |
| Reuse mechanics in legacy runs | Partial | Events, pass manifests, and non-done status transitions now have shared commands. Initialization, safe continuation, scope-input preparation, and closeout amendments still need reusable operations. Do not describe the entire legacy workflow as automated. |
| Generate and validate operational records | Partial | Event timestamps and heartbeat updates are shared. `manual-record-check` now checks supported counts, footers, and event order. Record generation, finalization, heartbeat-history evidence, and paused-continuation linkage remain manual. The command must never fabricate missing events. |
| Move tickets and maintain links in manual closeout | Partial | Profile-managed closeout repairs supported links inside the moved ticket and verifies its merge. `manual-merge-check` now provides read-only merge verification for manual runs. General dependent-ticket repairs and closeout execution remain unsupported. Keep Markdown code spans and fenced examples out of link validation. |
| Handle exceptional recovery | Deferred | Prevent routine defects first. Existing trailer-only replay remains an explicitly authorized recovery procedure, not a routine lifecycle command. Any future helper must preserve refs, trees, parent topology, and exact authorized message changes. |

[Agent-T53](tickets/done/Agent-T53.md) adds six exact declarable paths to [the scope gate](gates/commit-scope.java). The entries and positive, negative, and neighboring-path fixtures are present in the working tree. The gate's self-tests passed in this review. This removes a scope-readiness obstacle for dependent tickets. It does not authorize undeclared paths or implement lifecycle recovery.

## Verification and measurement

After the read-only extension on 2026-12-03, `node --test harness/scripts/run-ticket.node-test.mjs` passed all 26 tests. Six focused tests cover the new commands. They include malformed records, gate failures, symlink rejection, missing trailers, moved refs, message mismatches, and merge-tree changes. Successful checks leave the run log, heartbeat, HEAD, and checkout state unchanged.

`java harness/gates/commit-scope.java --self-test` also passed: 313 commit-scope fixtures, 17 exact migration fixtures, and 17 Ticket Author wrapper fixtures. These wrapper fixtures test static configuration, not runtime behavior. The migration fixtures include concurrent work outside this extension.

Backend `./gradlew test checkstyleMain` passed. Gradle reused the current test results as up to date and ran Checkstyle. Frontend typechecking, 230 component tests, 63 Node tests, and the production build passed. The edited documentation passes formatting. The working-tree diff passes whitespace checks. This extension changes the runner, its tests, the command reference, the Orchestrator integration, and this backlog. It does not change acceptance policy or concurrent implementations.

Measure uncached input, cached input, output and reasoning tokens separately. Also record agent launches, elapsed time, and defects found. Do not treat cached tokens as unique context or token counts as money.

[Agent-T63](tickets/Agent-T63.md) already tracks deferred usage collection. [Agent-T48](tickets/Agent-T48.md) merges its collection requirements there. Do not duplicate or dispatch that work from this note. Its existing readiness conditions remain authoritative.
