# Dev-T57. Document the English-locale user-guide command and host-locale rendering

Draft from Compliance-07-20261228-2315: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "lightweight",
  "changeClass": "documentation",
  "paths": ["README.md"],
  "checks": [],
  "noBehaviorChange": true,
  "noSecurityChange": true,
  "noApiChange": true,
  "noDependencyChange": true,
  "noPolicyChange": true
}
```

## Intent

`README.md` documents only the host `make user-guide` command for guide generation. The Makefile also defines `make user-guide-container`, the Dev-T24 English-locale command that runs the same generation in a disposable container with its operating-system locale fixed to `en_US.UTF-8`. Native browser controls, such as the file-input button and native date inputs, follow the host operating-system locale. On the `de_AT` host used for the Compliance-07 run, a host `make user-guide` run produced English guides with German native controls (`Datei auswählen` and `DD.MM.YYYY` dates). A reader who follows the README on a non-English host cannot know that the container target produces English-locale captures. Update the guide-generation documentation in `README.md` to name both commands and explain the locale difference.

### Source

Source: Run `Compliance-07-20261228-2315`, report `## Findings` entry 2, at revision `a097ef1e5de7460e5d699ed4d44c6c0e6fb34c9d`: `README.md:87` documents guide generation with `make user-guide` and never names `make user-guide-container`; `Makefile:145` defines `user-guide-container` as "Run `make user-guide` inside the disposable English-locale container"; the host operating system reports `AppleLocale` `de_AT`; the generated `docs/user-guide/admin-json-merge-preview.png`, `docs/user-guide/admin-flight-import-desktop.png`, and `docs/user-guide/pilot-flight-import-desktop.png` show the native file-input label `Datei auswählen` and native date inputs in `DD.MM.YYYY` format.

## Scope and contract

- Update the guide-generation instructions in `README.md` so they name `make user-guide` as the host command and `make user-guide-container` as the English-locale container command.
- State that native browser controls, such as file-input buttons and native date inputs, follow the host operating-system locale, so host generation on a non-English host can render non-English native controls in the English guides.
- State that the container target fixes its operating-system locale to `en_US.UTF-8` and needs a Docker daemon.
- Keep the existing evidence-directory, isolated-setup, port, cleanup, and `CHROME_BIN` guidance unchanged.
- Do not change `Makefile`, the guide generator, the browser runner, any guide source, or the guide checks.
- Do not add new commands, options, or behavior claims.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T57.md`
- `harness/tickets/done/Dev-T57.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `README.md`

## Mechanical checks

Durable automated tests:

- No new test. The existing `README documents the canonical runner and guide evidence configuration` test in `frontend/tools/user-guide.node-test.mjs` must still pass: `cd frontend && node --test --test-name-pattern="README documents the canonical runner" tools/user-guide.node-test.mjs`.

Standard project checks:

- Documentation-only change: no application build or test checks are required beyond the focused README test. Run `git diff --check`.
- Before the commit, run `make -o install format-markdown FILES="README.md"` from the repository root and review the changed text.

## One-time manual verification

- Read the updated `README.md` guide-generation section and confirm that a reader can see which command produces English-locale captures and why the host command depends on the host locale.

## Acceptance criteria

- `README.md` names `make user-guide` and `make user-guide-container`, states which one fixes the locale for English captures, and warns that native controls follow the host operating-system locale for the host command.
- The existing README test passes and no tracked file other than `README.md` changes during implementation.
