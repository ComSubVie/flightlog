# Compliance-01. Specification and guideline consistency

## Purpose

FlightLog requirements and implementation guidance are spread across three SPEC files and two developer guides. Check for contradictions and stale workflow instructions before they mislead implementation.

## Inspect

- `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md`.
- `backend/DEV-GUIDELINES.md`, `frontend/DEV-GUIDELINES.md`, and relevant build manifests when verifying commands or generated-file policy.
- `CLAUDE.md` only where it establishes project-wide workflow requirements.

The shared product specification owns common behavior; backend and frontend SPEC files own their respective API and UI behavior. Developer guides describe implementation workflow and must not contradict the specifications.

## Topics to check

1. Roles and authorization across shared, backend, and UI descriptions.
2. Core model, airfield, flight, battery, charging, and maintenance invariants.
3. API routes, validation, status codes, and pagination where repeated.
4. Model type/image and airfield coordinate behavior across all three SPEC files.
5. Backend and frontend verification, API generation, and generated-file tracking instructions against the actual build scripts.
6. Consistency within each document, including duplicate or outdated rules.
   - Compare feature and package layouts explicitly named in the developer guides with the matching source-tree directories. Limit this check to layouts the guides prescribe, and do not direct the Auditor to choose whether code or guidance should change.

## Finding and fix rules

- A finding is a contradiction between approved documents or a statement falsified by a bounded, reproducible repository fact.
- Fix only a trivial typo or stale command/path confirmed by the owning manifest. Contradictory behavior or uncertain product policy requires a ticket or a decision-needed report; do not choose a policy.

## Commands and verification

- Read the named documents and inspect `backend/build.gradle`, `frontend/package.json`, and `contracts/openapi.yaml` only when needed to validate a stated generation or command claim.
- Record each exact command and result. This is a documentation audit; do not claim runtime behavior was tested from documentation alone.

## Report requirements

List every topic and mark it `consistent`, `finding <n>`, or `not covered`. For each claim, cite the files and headings or line numbers that support it.

## Cadence

Run monthly and after changes to any SPEC file or developer guide.
