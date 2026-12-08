# Dev-T24. Generate guide screenshots with an English browser locale

Draft from Compliance-07-20261202-0338: refined for implementation

## Intent

The guide generator starts Chrome without a language or locale setting, so browser-native controls take the host locale. On a German-locale host, English guide screenshots show German date placeholders, file-control labels, date values, and decimal commas. English readers see controls that do not match the instructions, and the generated images depend on the machine that runs `make user-guide`.

Source: Compliance-07-20261202-0338, report `## Findings` entry 4, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `frontend/tools/browser-check.mjs:2076-2091` launch Chrome with `--headless=new`, `--no-first-run`, `--no-default-browser-check`, `--disable-background-networking`, `--disable-extensions`, `--disable-gpu`, the remote-debugging flags, `--user-data-dir`, and `--window-size=1280,1400`, and no language or locale flag; a bounded search of `frontend/tools/browser-check.mjs`, `frontend/tools/user-guide.mjs`, and `frontend/tools/browser-check.lifecycle.mjs` found no `--lang`, `Accept-Language`, or locale override; `frontend/index.html:2` declares `<html lang="en">`; `harness/tickets/done/Dev-T2.md:42` says "Use the current English UI; application localization is not part of this ticket."; the run host's macOS locale is `de_AT` with `LANG=C.UTF-8`; the generated `admin-model-create-form.png`, `pilot-model-create-form.png`, `pilot-flights-register-desktop.png`, and `viewer-flights-register-desktop.png` show the date placeholder "tt.mm.jjjj"; `pilot-model-create-form.png` and `pilot-model-edit-form.png` show "Datei auswählen Keine ausgewählt"; `admin-flight-import-desktop.png` and `admin-json-merge-preview.png` show "Datei auswählen"; `admin-battery-charge-form.png` shows "20.11.2026, 08:00", "3,7", "3,71", "8,25"; `admin-flight-create-form.png` shows "02.01.2039, 10:05".

## Scope and contract

- Make guide generation and the shared browser check run Chrome with the fixed `en-US` language and locale (`--lang=en-US`), regardless of the host locale. This matches the application's current English date display. Browser-native date, time, number, and file controls must render in English in generated screenshots.
- Journey inputs that rely on locale-specific typing or parsing must keep working with the fixed locale; do not change application behavior or add dependencies.
- Do not change application localization or date-formatting code. Keep Chrome's language setting in the shared launch path so both guide generation and browser checks use the same locale.
- Keep all existing privacy, synthetic-data, failure-handling, and cleanup behavior. Generated output stays ignored and is never staged or committed.
- Out of scope: application localization and `docs/user-guide/` hand edits.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T24.md`
- `harness/tickets/done/Dev-T24.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `frontend/Dockerfile.browser-check`
- `Makefile`

### Human decision continuation

Option (c) is selected: use a disposable, English-locale-pinned execution environment for guide and browser-check runs. Do not mutate the host operating-system locale. The implementation must provide repository-owned container commands that run the existing browser checks and guide generation with an English `en_US.UTF-8` locale and English Chrome locale.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A node test runs the Chrome-argument builder or launch configuration with synthetic non-English `LANG`, `LC_ALL`, and `LANGUAGE` values and asserts that Chrome still receives `--lang=en-US`.
- Before a guide screenshot containing native controls is written, a browser assertion confirms `navigator.language` is `en-US` and the page's native date input is present with the expected ISO value. The generated screenshot is the visual evidence for the native control's rendered format; do not treat the input's JavaScript `placeholder` property as proof of the browser-rendered native placeholder.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`, `npm run typecheck`, `npm test`, and `npm run build`.
- Guide generation and browser checks: from the repository root, run `make user-guide` with no prestarted services and synthetic data only, and from `frontend/` run `npm run browser-check`; do not stage or commit `docs/user-guide/`.
- Repeat both commands with inherited non-English locale values, for example `env LANG=de_AT.UTF-8 LC_ALL=de_AT.UTF-8 LANGUAGE=de_AT make user-guide` and `env LANG=de_AT.UTF-8 LC_ALL=de_AT.UTF-8 LANGUAGE=de_AT npm run browser-check`; do not claim host independence from an English-locale-only run.

## One-time manual verification

- Generate the guides and run the browser check with non-English inherited locale values. Inspect the screenshots listed in the `Source:` line and confirm that native date, time, number, and file controls render in English.

## Acceptance criteria (the Evaluator judges)

- Generated screenshots show English browser-native controls independent of the host locale.
- All journeys still pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
