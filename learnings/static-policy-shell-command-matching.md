# Static Policy Shell Command Matching

A text policy checker for shell commands must normalize shell spelling and inspect the consumer's real argument handling before it can reject semantic equivalents.

## What Happened

In FlightLog Dev-T40 run `Dev-T40-20261219-173003`, the release workflow policy check in `.github/workflows/release.yml` tried to reject local `git tag` selection, a non-run-local release records file, and extra `--releases-file` values. Evaluator passes 1-4 found bypasses in the same class across successive revisions: `git -C . tag`, `git --no-pager tag`, and `git for-each-ref refs/tags`; quoted or escaped command names such as `"git"`, `g"i"t`, and `g\it`; no-space line continuations; `command=git` variables; a Python heredoc writing `/tmp/github-releases.json` instead of `sys.argv[2]`; duplicate or overridden `--releases-file` values; the `argparse` abbreviation `--releases-f`; a second `previous` invocation; quoted subcommands and paths, double-slash paths, and continued subcommands; variable-expanded options such as `opt=--releases-f` with `$opt other.json`; a quoted `;` argument; redirects and empty command substitutions that the extractor treated as command boundaries; and glob or module spellings `scripts/generate_release_notes.p?` and `python3 -m scripts.generate_release_notes`. The probes and results are retained in `harness/runs/Dev-T40-20261219-173003/evidence/policy-checker-probes.md` through `policy-checker-probes-4.md` and their `.py` scripts. The ticket failed closeout after three revisions because these gaps remained in the required policy verification.

## Takeaway

Normalize shell quotes, escapes, and line continuations before scanning for commands; track quote and token context so quoted metacharacters never end an argument list; treat redirects and empty substitutions as transparent to the simple command's argument list; and match helper invocations by their stem, including glob and dotted module forms, so unknown spellings fail closed. Verify shell helper options against the consumer parser, including abbreviations, repeated invocations, duplicate options, `=` forms, and variable-expanded arguments; allow only the known workflow variables. Test a workflow policy checker with mutation probes for each demonstrated spelling and keep each probe as a durable regression. A static check cannot evaluate arbitrary construction such as `$g$t` or `"g" + "it"`; keep the checker proportional and record that accepted boundary.

## History

- 2026-12-19 (FlightLog/Dev-T40, run `Dev-T40-20261219-173003`, Evaluator passes 1-4 discovery and probes, Orchestrator persistence on failed closeout): initial.
