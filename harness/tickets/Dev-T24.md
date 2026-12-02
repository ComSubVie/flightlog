# Dev-T24. Generate guide screenshots with an English browser locale

Draft from Compliance-07-20261202-0338: needs Ticket Author refinement before implementation

## Intent

The guide generator starts Chrome without a language or locale setting, so browser-native controls take the host locale. On a German-locale host, the English user guides show German date placeholders, German file-picker labels, German day-month-year date values, and decimal commas inside otherwise English screenshots. English readers see controls that do not match the English instructions, and the generated images depend on the machine that runs `make user-guide`.

Source: Compliance-07-20261202-0338, report `## Findings` entry 4, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `frontend/tools/browser-check.mjs:2076-2091` launch Chrome with `--headless=new`, `--no-first-run`, `--no-default-browser-check`, `--disable-background-networking`, `--disable-extensions`, `--disable-gpu`, the remote-debugging flags, `--user-data-dir`, and `--window-size=1280,1400`, and no language or locale flag; a bounded search of `frontend/tools/browser-check.mjs`, `frontend/tools/user-guide.mjs`, and `frontend/tools/browser-check.lifecycle.mjs` found no `--lang`, `Accept-Language`, or locale override; `frontend/index.html:2` declares `<html lang="en">`; `harness/tickets/done/Dev-T2.md:42` says "Use the current English UI; application localization is not part of this ticket."; the run host's macOS locale is `de_AT` with `LANG=C.UTF-8`; the generated `admin-model-create-form.png`, `pilot-model-create-form.png`, `pilot-flights-register-desktop.png`, and `viewer-flights-register-desktop.png` show the date placeholder "tt.mm.jjjj"; `pilot-model-create-form.png` and `pilot-model-edit-form.png` show "Datei auswählen Keine ausgewählt"; `admin-flight-import-desktop.png` and `admin-json-merge-preview.png` show "Datei auswählen"; `admin-battery-charge-form.png` shows "20.11.2026, 08:00", "3,7", "3,71", "8,25"; `admin-flight-create-form.png` shows "02.01.2039, 10:05".

## Scope and contract

- Make guide generation (and the shared browser check where it uses the same launch) run Chrome with a fixed English language and locale that does not depend on the host, so that browser-native date, time, number, and file controls render in English in every generated screenshot. The Ticket Author chooses the exact English locale consistent with the application's current English date display.
- Journey inputs that rely on locale-specific typing or parsing must keep working with the fixed locale; do not change application behavior or add dependencies.
- Keep all existing privacy, synthetic-data, failure-handling, and cleanup behavior. Generated output stays ignored and is never staged or committed.
- Out of scope: application localization, `docs/user-guide/` hand edits, and `bugs-and-ideas.md`.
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

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A node test asserts that the Chrome launch configuration includes the chosen fixed English language/locale setting regardless of inherited `LANG`, `LC_ALL`, or `LANGUAGE` values.
- A browser assertion during guide generation checks that a native date input in a captured form reports the English locale's format (for example by reading `navigator.language` and the rendered placeholder) before the screenshot is written.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`.
- Guide generation and browser checks: from the repository root, run `make user-guide` with no prestarted services and synthetic data only, and from `frontend/` run `npm run browser-check`; do not stage or commit `docs/user-guide/`.

## One-time manual verification

- On a host with a non-English system locale, generate the guides and confirm by inspection that the date, number, and file controls in the screenshots listed in the `Source:` line render in English.

## Acceptance criteria (the Evaluator judges)

- Generated screenshots show English browser-native controls independent of the host locale.
- All journeys still pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
