When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Implementor: documentation and harness

This is a role-owned conditional procedure of the Implementor contract in [`harness/roles/implementor.md`](../../implementor.md). The core loads this file when the ticket edits developer guides, reusable templates with relative links, or shared harness templates with conditional inclusion or omission instructions. It contains the developer-guide, template-link, and conditional-template rules for those situations.

When a ticket changes a reusable template with relative Markdown links, verify each link at the template source and at every documented output path where it is copied. Report any destination where the link does not resolve.

When a change edits a developer guide, check each new statement about profile scope, fixtures, or setup against the source that creates it (for example, whether data is created in every profile or only under `testing`), and name the files inspected in "What was verified".

When changing conditional inclusion or omission instructions in a shared harness template, inspect each documented consuming workflow and check both the condition-present and condition-absent cases against that workflow's independently required fields. Scope omission language to the optional metadata rather than its containing section when other required context can remain, and record the bounded case comparison under "What was verified". Keep this proportional to the template and consumers named by the ticket; do not introduce a new framework, generated examples, or an unrelated workflow audit.
