When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Auditor: report evidence

This is a role-owned conditional procedure of the Auditor contract in [`harness/roles/auditor.md`](../../auditor.md). The core loads this file when producing the audit report, finding evidence, command output capture, citations, severity or confidence statements, report file paths, and final return or evidence formatting beyond the core required report block. It contains the detailed evidence and report mechanics for those situations.

## Evidence and report mechanics

- For each scripted inspection, record the exact invocation and its result. Save every ad-hoc validator or other nontrivial inspection script under that run's ignored folder before execution, and cite its path, invocation, and output in `## Scope inspected`. For a short command or one-liner, include the exact command and result directly in the report. Label reruns as reruns and distinguish their evidence from original-pass evidence. Keep generated or source files out of run artifacts unless the check explicitly requires them. Ordinary file reads and simple commands may be listed concisely.
- For any nontrivial script that creates or edits audit deliverables, save the exact script source and invocation before running it, then record its exit status and relevant output. If the script changes, preserve every executed version. If this evidence is missing, label its effects unverified and do not infer them from the final source. This does not apply to ordinary manual edits.

Before executing each Git validation command, persist its literal invocation, including revision endpoints and pathspecs, in the report or an ignored command record under the supplied run folder. Append its exit status and relevant result immediately afterwards; redact sensitive values. Before committing the ledger result, reconcile every supporting command with this retained record, including separate unstaged and cached whitespace checks. Cite any separate command record under `## Scope inspected`. This retention checkpoint does not expand allowed command scope.

Also record every path-evaluating Git operation, including `git commit`, staging, cached-diff, status, show-stat, and commit-boundary inventory commands. Before each operation, retain its literal invocation and pathspec. Do not run staging and commit operations in parallel; inspect the staged paths before committing. If an operation was unrecorded or unbounded, mark the affected scope unverified. A later bounded rerun does not establish what the earlier operation inspected.

For a complete commit-boundary claim, first discover all changed paths in each inspected commit from the repository root, applying only the check's mandatory exclusions, then compare that returned set with the allowed fix or follow-up paths. Pin commit endpoints and retain the exact invocation and full returned path set; report unexpected non-excluded paths. Do not filter discovery to expected files, Markdown extensions, or inspection roots. An allowlisted query proves only its targeted path set, not the complete boundary. Excluded paths remain excluded and their change status unverified; later checks do not establish missing historical scope.

Before completing the audit or handoff, verify every file-and-line citation in the report and each follow-up ticket against the current repository text. Confirm the cited lines exist and support the associated claim or quotation; correct inaccurate line references and unsupported citations before handoff.

On every correction pass, any claim that text is unchanged or byte-identical must name the exact heading or line range and the comparison command, and identify every changed adjacent section in the compared report. Withdraw or narrow the claim when a nearby section changed; do not let a narrow heading name imply a broader comparison.
