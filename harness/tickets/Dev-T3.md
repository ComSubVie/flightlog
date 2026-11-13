# Dev-T3. Improve user-guide screenshot context and reuse

## Intent

The Dev-T2 guide review found that some captures are too narrowly framed to orient readers. The administrator airfields register image in particular shows only three input fields. The reviewer also requested that equivalent views be illustrated once, using the role with fewer overall permissions.

## Scope and contract

- Build on [Dev-T2](done/Dev-T2.md) and its real-browser guide generator. Preserve its verified role journeys, role-specific instructions, actual application states, synthetic data, privacy checks, failure handling, and process lifecycle. No application behavior, permissions, API contracts, or dependencies change.
- For the administrator airfields register, show the register and relevant task context, not just the three input fields. Prefer the full application workspace when safe and legible. For the other narrowly framed captures, prefer the full application workspace with a clear highlight of the relevant section rather than an isolated crop. These are application-workspace captures, not browser chrome. The reviewer specifically requested full, marked, uncropped application screenshots for `admin-users-access-desktop.png`, `admin-manager-assignments-desktop.png`, `admin-airfield-record-desktop.png`, `pilot-profile-record-desktop.png`, `viewer-pilot-record-desktop.png`, and `viewer-airfield-record-desktop.png`.
- A highlight may be a clearly distinguishable, non-obscuring annotation; it must not alter or hide application content, simulate UI state, redact private information, or bypass the pre-capture privacy guard. Continue capturing real, verified UI states. For the six specifically listed captures, use the full application viewport and do not substitute a crop; if the full viewport cannot be captured safely, fail/report the capture rather than weakening privacy. Only in a completely isolated synthetic-only setup, these full application viewports may show synthetic account names (including the configured synthetic bootstrap account identity) and application navigation/account chrome. This narrowly relaxes the synthetic-row-only rule for the two administrator access captures and the prior exclusions of synthetic bootstrap identity and in-application account chrome only as needed for those full application screenshots. The application viewport excludes browser chrome (such as tabs, address bar, and browser controls). Passwords, tokens, real user/account data, non-synthetic identities, and unrelated private data remain excluded. Do not disable, bypass, or weaken privacy verification; it must continue to verify the synthetic-only setup and reject excluded content. For captures outside the six listed above, retain safe crops and report limitations when a wider view would expose excluded content.
- Deduplicate screenshots when two role guides illustrate the same view and task state with the same relevant permissions and controls. Capture that shared image under the role with fewer overall permissions and reference it from each applicable guide. Do not reuse a read-only image to illustrate a management action, omit a role-specific control or state needed by a task, or replace a role's verified journey with another role's journey. Keep separate images when the views, task states, or relevant permissions differ.
- Replace Dev-T2's exact 21-image inventory and role-exclusive image-reference rules with an explicit, deterministic inventory and role-to-image mapping that implements the above reuse. Every required task remains illustrated, every generated image is referenced, and all guide links and useful alternative text resolve. Do not retain duplicate files merely to preserve old basenames. Generated output remains ignored under `docs/user-guide/`; do not commit generated images or Markdown.
- Reviewer feedback: “Please show more than just the 3 input fields. Better to show the full screen.” “Ok, but it would be better to show the full screen with a highlight of the relevant sections instead of the small part of the screen that is valid.” “Don't record duplicate images - if two roles have the same views / permissions just record one picture with the user with less overall permissions.”
- Product-owner decision (2026-11-13): “Allow synthetic account names and navigation in full application screenshots”. The reviewer also said, for six independently observed views, “Yes, but please provide the full screenshot and mark the relevant section, don't crop the screen.” No additional details were supplied. Apply this selection only to the six specifically listed captures and only in the isolated synthetic-only setup, subject to all exclusions and privacy-verification requirements above; it is not acceptance of the current implementation.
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
- Add focused coverage for expanded capture regions and highlight behavior: the airfields-register capture includes register context beyond the form; highlighting is visible without obscuring task content; unsafe wider regions are rejected or safely cropped outside the six specifically listed captures, not redacted or silently accepted. Verify those six captures use the full application viewport and a visible, non-obscuring highlight, with no crop. Verify that only an isolated synthetic-only setup may show synthetic account names, synthetic bootstrap identity, and application navigation/account chrome; browser chrome, passwords, tokens, real user/account data, non-synthetic identities, and unrelated private data remain excluded. The two administrator access captures are no longer row-only, but every visible account/row remains synthetic. Preserve the active privacy guard and test rejection of excluded content.
- Preserve and rerun generator failure and lifecycle regressions: failed journeys, capture or privacy validation, and cleanup failures report non-success and preserve the previous complete output; only owned processes are cleaned up. Preserve checks for unsupported invocation, output privacy, and ignored/untracked generated output.
- Rerun the existing real-browser role journeys independently of capture reuse. Verify all Dev-T2 tasks and role-specific controls remain exercised even when guides share an image.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`.
- From the repository root, run `make user-guide` with real Chrome and no prestarted services. Inspect the generated inventory, links, alt text, role-to-image mapping, and privacy; verify cleanup and that generated output remains ignored and untracked.
- For Markdown changes, inspect structure, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths>"` before committing, and run `git diff --check`.
- No backend source, API, or contract change is in scope.

## One-time manual verification

- Using the isolated synthetic setup and existing role journeys in [Dev-T2](done/Dev-T2.md), generate the guides and inspect the administrator airfields register capture at `/airfields`: the register and task context must be visible and legible beyond the three inputs. Inspect each changed image with its associated guide for useful context, clear non-obscuring highlights, accurate role/state representation, and absence of excluded data. Confirm the six listed captures show the full application viewport with a marked relevant section, not a crop; application navigation and synthetic account names may be visible, but browser chrome, passwords, tokens, and real user/account data may not. Report any failed UI request and visible failure rather than substituting an API action or fabricated capture.
- Human-only: a reviewer unfamiliar with the codebase judges the changed framing and highlights for clarity and confirms that shared images do not misrepresent role capabilities. Record these observations separately from automated results.

## Acceptance criteria (the Evaluator judges)

- The administrator airfields image shows the register and relevant task context beyond the form; the six specifically listed captures show the full application viewport with a visible, non-obscuring mark of the relevant section and are not cropped. Application navigation and synthetic account names may appear only in isolated synthetic-only captures; browser chrome, credentials, tokens, and real user/account data remain excluded.
- Equivalent role/task views share one capture from the role with fewer overall permissions; differing permissions or task states remain accurately illustrated. All role journeys and guide tasks remain covered, and the deterministic inventory and references contain no duplicate, missing, extra, or unreferenced captures.
- Captures show real verified synthetic UI states, highlights do not obscure or falsify content, and Dev-T2 privacy, failure preservation, lifecycle, and generated-output protections remain intact.
- The named automated, browser, and project checks pass. Human-only framing and role-accuracy observations are recorded independently; no application or API behavior changes.

## Optional: Specification changes

None.
