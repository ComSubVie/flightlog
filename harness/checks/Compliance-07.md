# Compliance-07. Generated user-guide completeness and privacy

## Purpose

Generated user guides must describe the current FlightLog UI accurately, demonstrate role-appropriate tasks with genuine application captures, and avoid exposing credentials or private data. This check is prepared for the guide generator delivered by Dev-T2; do not run it before that ticket is accepted and a complete generation workflow exists.

## Inspect

- The user-guide source content, browser journeys, generator, root generation command, ignore rules, and documentation describing their use.
- Generated guide Markdown and images under `docs/user-guide/`, produced by the documented command in an isolated local test setup.
- Relevant current frontend specifications and source, role/permission behavior, test setup, and frontend verification scripts.
- Inspect only synthetic guide data and locally generated output. Do not use production services or production records, publish generated output, or stage or commit generated guides and captures.

## Topics to check

1. Coverage: generated guides exist for the supported ADMIN, PILOT, and VIEWER roles, and the documented journeys cover the user-facing tasks promised by their authored source.
2. Accuracy: instructions, navigation labels, controls, prerequisites, and expected outcomes match the current UI and role permissions; verify consequential claims against the implementation or an executed browser journey.
3. Capture evidence: screenshots come from the real running application at the claimed route, state, and role; relevant controls and outcomes are visible, readable, and not obscured by loading states, dialogs, or clipping. The Auditor either inspects every generated screenshot at a readable size or states an explicit sample rule, lists the visually inspected files in the report, and marks the rest as not visually inspected.
4. Privacy: generated text, screenshots, logs, and links contain no credentials, tokens, private user data, or non-synthetic records; documented examples use safe synthetic values.
5. Integrity: guide links, image references, headings, and alternative text resolve and correspond to the referenced content; generated output is not hand-edited or tracked.
6. Reproducibility and failure behavior: the documented generation command creates complete output from the stated clean local setup, reports failures explicitly, cleans up processes it starts, and does not leave partial output or overwrite a prior valid guide set on failure. `make user-guide` is the host command and `make user-guide-container` is the Dev-T24 English-locale command; use the container target when the Docker daemon is available, and when it is unavailable run the host command, record both the shell locale and the operating-system language setting that native controls follow (for example `AppleLocale` and `AppleLanguages` on macOS), report the Docker blocker, and mark English-locale rendering not covered. Native controls follow the operating-system locale rather than the shell locale. A missing prerequisite or failed generation is not a clean result.
7. Scope isolation: generation and verification do not change tracked application behavior or unrelated files; the output subtree remains ignored and is not included in commits.

## Finding and fix rules

- Report every topic as checked, finding, or not covered, with direct evidence from the source and generated output.
- Do not repair generated files by hand. Classify source or tooling defects by primary deliverable and create one bounded follow-up ticket per actionable theme.
- A missing prerequisite, unavailable browser, or failed generation is not a clean result; report it as not covered or a finding with the exact blocker and last successful step.
- Never waive a privacy, role-permission, or authenticity failure because the output is generated.

## Commands and verification

- First verify Dev-T2 is accepted and identify the documented generation command: `make user-guide` is the host command and `make user-guide-container` is the Dev-T24 English-locale command. Use the container target when the Docker daemon is available; when it is unavailable, run the host command, record both the shell locale and the operating-system language setting that native controls follow (for example `AppleLocale` and `AppleLanguages` on macOS), report the Docker blocker, and mark English-locale rendering not covered. Native controls follow the operating-system locale rather than the shell locale. Use the isolated local setup and real browser specified by the command; do not assume an application service is already running.
- Record the exact command, browser and app readiness evidence, generated paths, and whether tracked files changed. Restrict generated-output writes and staging to `docs/user-guide/`; read-only inspection may cover the files named in `## Inspect` and the implementation sources needed for topics 2 and 3. Do not stage or commit generated output.
- Compare each guide claim and capture with the matching role journey and current frontend behavior. Report manual presentation or language judgments separately from automated assertions.
- Do not claim a route, role, screenshot, privacy condition, or cleanup behavior passed unless it was actually checked.

## Report requirements

Record the Dev-T2 acceptance reference, start revision, exact commands, browser and application setup, all generated guide and image paths, and a topic-by-topic result. For each screenshot, identify its guide, role, route or journey checkpoint, and visible expected state. State explicitly that `docs/user-guide/` was generated and inspected for this check only and was not staged or committed. When generation failed, record that `docs/user-guide/` was not regenerated in this run, give the prior output's timestamps and hashes, state that the prior output was inspected for this check only and was not staged or committed, and mark any prior-image per-screenshot list as stale and unverified or omit it.

## Cadence

Run after Dev-T2 is accepted, after changes to guide source, journeys, generator, or role behavior, and before a release that includes guide changes.
