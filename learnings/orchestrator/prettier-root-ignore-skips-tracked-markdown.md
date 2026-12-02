# Prettier Can Silently Skip Git-Ignored Markdown

An explicit tracked Markdown path can be skipped by Prettier due to `.gitignore` while the command still reports success.

## What Happened

In FlightLog Compliance-04 run `Compliance-04-20261202-0134`, Auditor pass 1 supplied 497 tracked Markdown paths to Prettier 3.9.10 from the repository root. C05 identified 300 in-scope tracked paths matched by `.gitignore:54`; C06 still reported success. C07 showed `harness/archive/README.md` was ignored. With the Git ignore rule disabled for the probe, C08 showed that file was no longer ignored and C09 reported 12 failing archive files. The root formatter target runs Prettier from `frontend/` (`Makefile:29`), where the same archive file was not ignored (C53). Evaluators 1 and 3 independently verified this candidate. Evidence: `harness/runs/Compliance-04-20261202-0134/report.md`, `commands.md` C05–C09 and C53, and `harness/tickets/Agent-T60.md`.

## Takeaway

Treat Prettier's success message as applying only to the files it actually matched. For explicit tracked-path checks, compare the input against Git-ignored tracked paths (for example, `git ls-files -c -i --exclude-standard`) and probe representative paths with `prettier --file-info`. Alternatively, configure the working directory or ignore inputs so the checked set matches the intended audit scope. This does not decide which files are in scope; the check definition does.

## History

- 2026-12-02 (FlightLog/Compliance-04, run `Compliance-04-20261202-0134`, Auditor pass 1 discovery, Evaluators 1 and 3 verification, Orchestrator persistence): initial.
