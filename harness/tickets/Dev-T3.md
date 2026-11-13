# Dev-T3. Improve user-guide screenshot context and reuse

## Intent

The Dev-T2 guide review found that some captures are too narrowly framed to orient readers. The administrator airfields register image in particular shows only three input fields. The reviewer also requested that equivalent views be illustrated once, using the role with fewer overall permissions.

## Scope and contract

- Build on [Dev-T2](done/Dev-T2.md) and its real-browser guide generator. Preserve its verified role journeys, role-specific instructions, actual application states, synthetic data, privacy checks, failure handling, and process lifecycle. No application behavior, permissions, API contracts, or dependencies change.
- For the administrator airfields register, show the register and relevant task context, not just the three input fields. Prefer the full application workspace when safe and legible. For the other narrowly framed captures, prefer the full application workspace with a clear highlight of the relevant section rather than an isolated crop. These are application-workspace captures, not browser or account chrome.
- A highlight may be a clearly distinguishable, non-obscuring annotation; it must not alter or hide application content, simulate UI state, redact private information, or bypass the pre-capture privacy guard. Continue capturing real, verified UI states. Where a wider region would expose account chrome, credentials, configured bootstrap identity, non-synthetic data, or unrelated private data, retain a safe crop and report the limitation rather than weakening privacy. In particular, retain Dev-T2's synthetic-row-only restriction for the two administrator access captures.
- Deduplicate screenshots when two role guides illustrate the same view and task state with the same relevant permissions and controls. Capture that shared image under the role with fewer overall permissions and reference it from each applicable guide. Do not reuse a read-only image to illustrate a management action, omit a role-specific control or state needed by a task, or replace a role's verified journey with another role's journey. Keep separate images when the views, task states, or relevant permissions differ.
- Replace Dev-T2's exact 21-image inventory and role-exclusive image-reference rules with an explicit, deterministic inventory and role-to-image mapping that implements the above reuse. Every required task remains illustrated, every generated image is referenced, and all guide links and useful alternative text resolve. Do not retain duplicate files merely to preserve old basenames. Generated output remains ignored under `docs/user-guide/`; do not commit generated images or Markdown.
- Reviewer feedback: “Please show more than just the 3 input fields. Better to show the full screen.” “Ok, but it would be better to show the full screen with a highlight of the relevant sections instead of the small part of the screen that is valid.” “Don't record duplicate images - if two roles have the same views / permissions just record one picture with the user with less overall permissions.”
- Dependencies: Dev-T1 browser tooling and Dev-T2 guide generation.

### Lesson provenance

- None.

### Scope-gate allowances

- `harness/plan.md`
- `harness/tickets/Dev-T3.md`
- `harness/tickets/done/Dev-T3.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend `frontend/tools/user-guide.node-test.mjs` with named cases for the new deterministic capture inventory and role-to-image mapping: an equivalent shared view has one generated file referenced by both guides from the less-privileged role; distinct management and read-only views retain separate appropriate images; missing, extra, or unreferenced images and unresolved or invalid references fail. Assert meaningful alternative text for shared and separate images.
- Add focused coverage for expanded capture regions and highlight behavior: the airfields-register capture includes register context beyond the form; highlighting is visible without obscuring task content; unsafe wider regions are rejected or safely cropped, not redacted or silently accepted. Verify both administrator access captures remain limited to their synthetic rows, and configured credentials, bootstrap identity, non-synthetic identities, and account chrome are excluded.
- Preserve and rerun generator failure and lifecycle regressions: failed journeys, capture or privacy validation, and cleanup failures report non-success and preserve the previous complete output; only owned processes are cleaned up. Preserve checks for unsupported invocation, output privacy, and ignored/untracked generated output.
- Rerun the existing real-browser role journeys independently of capture reuse. Verify all Dev-T2 tasks and role-specific controls remain exercised even when guides share an image.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`.
- From the repository root, run `make user-guide` with real Chrome and no prestarted services. Inspect the generated inventory, links, alt text, role-to-image mapping, and privacy; verify cleanup and that generated output remains ignored and untracked.
- For Markdown changes, inspect structure, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths>"` before committing, and run `git diff --check`.
- No backend source, API, or contract change is in scope.

## One-time manual verification

- Using the synthetic setup and existing role journeys in [Dev-T2](done/Dev-T2.md), generate the guides and inspect the administrator airfields register capture at `/airfields`: the register and task context must be visible and legible beyond the three inputs. Inspect each changed image with its associated guide for useful context, clear non-obscuring highlights, accurate role/state representation, and absence of private data. Report any failed UI request and visible failure rather than substituting an API action or fabricated capture.
- Human-only: a reviewer unfamiliar with the codebase judges the changed framing and highlights for clarity and confirms that shared images do not misrepresent role capabilities. Record these observations separately from automated results.

## Acceptance criteria (the Evaluator judges)

- The administrator airfields image shows the register and relevant task context beyond the form; changed captures provide wider, highlighted workspace context where safe, with explicitly reported privacy-constrained crops.
- Equivalent role/task views share one capture from the role with fewer overall permissions; differing permissions or task states remain accurately illustrated. All role journeys and guide tasks remain covered, and the deterministic inventory and references contain no duplicate, missing, extra, or unreferenced captures.
- Captures show real verified synthetic UI states, highlights do not obscure or falsify content, and Dev-T2 privacy, failure preservation, lifecycle, and generated-output protections remain intact.
- The named automated, browser, and project checks pass. Human-only framing and role-accuracy observations are recorded independently; no application or API behavior changes.

## Optional: Specification changes

None.
