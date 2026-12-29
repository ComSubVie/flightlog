# Dev-T57. Document the English-locale user-guide command and host-locale rendering

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "lightweight",
  "changeClass": "documentation",
  "paths": ["README.md"],
  "checks": [
    {
      "cwd": "frontend",
      "argv": [
        "node",
        "--test",
        "--test-name-pattern=README documents the canonical runner",
        "tools/user-guide.node-test.mjs"
      ]
    }
  ],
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

- In `README.md`, update the `## Real-browser checks` paragraph beginning ``With frontend dependencies installed and a local bootstrap administrator configured in the root `.env`, run`` to name both guide-generation commands: `make user-guide` as the host command and `make user-guide-container` as the English-locale container command.
- State that native browser controls, such as file-input buttons and native date inputs, follow the host operating-system locale, so host `make user-guide` generation on a non-English host can render non-English native controls in the English guides.
- State that `make user-guide-container` fixes its operating-system locale to `en_US.UTF-8` for English captures and needs a Docker daemon.
- Keep the existing evidence-directory, isolated-setup, port, cleanup, `CHROME_BIN`, and no-added-package guidance unchanged. Keep the exact `README.md` substrings asserted by the existing README test in `frontend/tools/user-guide.node-test.mjs` verbatim.
- Keep the existing host command instructions and prerequisites, and add the container command and the locale difference.
- Do not change `Makefile`, the guide generator, the browser runner, any guide source, or the guide checks.
- Do not add new commands, options, or behavior claims. Do not claim that the container target forwards host locale environment variables or `FLIGHTLOG_BROWSER_EVIDENCE_DIR` into the container.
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

- No new test. The existing `README documents the canonical runner and guide evidence configuration` test in `frontend/tools/user-guide.node-test.mjs` must still pass: `cd frontend && node --test --test-name-pattern="README documents the canonical runner" tools/user-guide.node-test.mjs`. This command is listed in the execution profile so the tool-managed runner retains its output. The test asserts exact `README.md` substrings for the preserved evidence-directory guidance; it does not assert the new `make user-guide-container` or locale statements.

Standard project checks:

- Documentation-only change: no application build or test checks are required beyond the focused README test. Run `git diff --check` and inspect the changed text for malformed structure.
- Before the commit, the Implementor confirms `frontend/node_modules/.bin/prettier` is available, runs `make -o install format-markdown FILES="README.md"` from the repository root as the pre-commit step, and reviews the changed text. In this tool-managed lightweight run, the runner's automatic Markdown formatting log from the check attempt (`format-markdown` in write mode for the uncommitted change before the implementation commit, or `format-markdown-check` in read-only mode on a committed tree) must exit 0. The lightweight lane has no Evaluator; the committed-tree `format-markdown-check` log provides the read-only check-mode evidence.
- The tool-managed runner's execution-profile check and the commit-scope gate restrict tracked implementation changes to `README.md`. `README.md` is supplied as an exact ticket allowance under `Scope-gate allowances`.

## One-time manual verification

- Implementor-performable (no human-only check): read the updated `## Real-browser checks` section in `README.md` and confirm that a reader can see which command fixes the locale for English captures, why the host command depends on the host locale, and that the container command needs a Docker daemon. Confirm the preserved evidence-directory, isolated-setup, port, cleanup, and `CHROME_BIN` guidance is unchanged. This is a prose-clarity review with no automated assertion; check the stated facts against the `user-guide` and `user-guide-container` targets in `Makefile` and the `en_US.UTF-8` locale settings in `frontend/Dockerfile.browser-check`.

## Acceptance criteria

- `README.md` in the `## Real-browser checks` section names `make user-guide` and `make user-guide-container`, states that `make user-guide-container` fixes its operating-system locale to `en_US.UTF-8` for English captures and needs a Docker daemon, and warns that native controls follow the host operating-system locale for the host command.
- The existing evidence-directory, isolated-setup, port, cleanup, `CHROME_BIN`, and no-added-package guidance in `README.md` is unchanged.
- The existing `README documents the canonical runner and guide evidence configuration` test passes.
- The implementation commit contains no tracked path other than `README.md`, and `Makefile`, the guide generator, the browser runner, guide sources, and guide checks stay unchanged.
- The change adds no commands, options, or behavior claims beyond the two guide-generation commands and locale behavior above.
