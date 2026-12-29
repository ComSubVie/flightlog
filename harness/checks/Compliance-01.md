# Compliance-01. Specification and guideline consistency

## Purpose

FlightLog requirements, implementation guidance, and architecture documentation can drift apart. Check for contradictions and stale claims before they mislead implementation.

## Inspect

- `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md`.
- `docs/architecture.md` and the source and runtime configuration it describes.
- `backend/DEV-GUIDELINES.md`, `frontend/DEV-GUIDELINES.md`, and relevant build manifests when verifying commands or generated-file policy.
- Frontend and backend source, container configuration, and application configuration when verifying architecture claims.
- `CLAUDE.md` only where it establishes project-wide workflow requirements.

The shared product specification owns common behavior; backend and frontend SPEC files own their respective API and UI behavior. Developer guides describe implementation workflow and must not contradict the specifications.

## Topics to check

1. Roles and authorization across shared, backend, and UI descriptions.
2. Core model, airfield, flight, battery, charging, and maintenance invariants.
3. API routes, validation, status codes, and pagination where repeated.
4. Model type/image and airfield coordinate behavior across all three SPEC files.
5. Backend and frontend verification, API generation, and generated-file tracking instructions against the actual build scripts.
6. Consistency within each document, including duplicate or outdated rules.
   - Compare feature and package layouts explicitly named in the developer guides with the matching source-tree directories. Limit this check to layouts the guides prescribe. When a guide's layout list omits a source directory that implements a user-facing page, route, or endpoint defined by an approved SPEC file, treat the omission as a stale documentation list and let the Auditor add the missing directory name to the guide list under the stale path list repair. Classify that repair as fixed and include it in the audit fix commit; do not report the omission as decision needed or open a follow-up ticket for it. Do not direct the Auditor to choose whether code or guidance should change for every other layout mismatch, such as a guide that names directories absent from the tree or an extra directory with no approved-SPEC page or endpoint. Do not direct the Auditor to move or rename application code.
7. Architecture views and their text against current source and runtime configuration, including system boundaries, roles, running parts, data stores, internal components, and external interactions. Check Mermaid diagram content as well as prose, and distinguish direct browser requests and user-initiated links from server-side integrations.

## Finding and fix rules

- A finding is a contradiction between approved documents or a statement falsified by a bounded, reproducible repository fact.
- Fix only a trivial typo or a stale command, path, script name, example, count, name, or documented dependency, tool, or format version confirmed by the owning manifest, build file, runtime configuration, or the repository tree; repair only a value with one correct form in the owning manifest or source. Direct repairs are limited to Markdown documentation; a value in application, container, or deployment configuration that conflicts with an approved specification is a ticketed finding, not a direct repair. Contradictory behavior or uncertain product policy requires a ticket or a decision-needed report; do not choose a policy.

## Commands and verification

- Read the named documents and inspect relevant frontend and backend source, container and application configuration, `backend/build.gradle`, `frontend/package.json`, and `contracts/openapi.yaml` only as needed to verify the claims under review.
- Record each exact command and result. This is a documentation audit; do not claim runtime behavior was tested from documentation alone.

## Report requirements

List every topic and mark it `consistent`, `finding <n>`, or `not covered`. For each claim, cite the files and headings or line numbers that support it.

## Cadence

Run monthly, after changes to any SPEC file or developer guide, and after changes to application or runtime configuration that affect documented architecture.
