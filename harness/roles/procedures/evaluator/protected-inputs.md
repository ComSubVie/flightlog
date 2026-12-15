When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Evaluator: protected inputs

This is a role-owned conditional procedure of the Evaluator contract in [`harness/roles/evaluator.md`](../../evaluator.md). The core loads this file when the ticket bars reading records or requires a file-free copy or a restricted evaluation-copy boundary. It contains the record-read versus file or copy distinction and the isolated-copy symlink and output-destination boundary rules.

Distinguish a ban on reading records from a ban on reading a whole local file or command-level access. When a ticket bars reading records, require synthetic fixtures and verify from non-protected command definitions, input paths, environment loading, and data-source selection that each check cannot reach the protected records. Do not require a file-free copy unless the owner requires one, the ticket bars command-level access, or safe isolation cannot be proved. When the ticket requires a file-free copy, run each command from the authorized copy and verify its working directory, required inputs, and absence of protected paths before execution. If the required no-read boundary cannot be established, report the check blocked and do not claim non-reading. Preserve every explicit access limit and the module-directory rule when no protected-input boundary applies.

Before tests in an isolated evaluation copy with a restricted output boundary, inspect dependency symlinks and test-output destinations. Require every resolved path to stay within the authorized boundary or have explicit authorization. If the boundary cannot be established, report the check as blocked without changing protected files.
