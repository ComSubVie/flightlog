## What was done

Updated `harness/templates/ticket.md` to conditionally distinguish reusable verification code from run-specific evidence, require exact repository paths for new reusable test deliverables and scope-gate allowances when needed, and keep run outputs out of implementation commits. Committed as `1b5e3484d8653067982778ad1b98f6027f95573e`. No supporting runtime artifacts were produced.

## What was verified

Confirmed `frontend/node_modules/.bin/prettier` is available and ran `make -o install format-markdown FILES="harness/templates/ticket.md"` (unchanged). Ran `git diff --check` successfully and inspected the changed Markdown structure. Reviewed the template against both required cases: a ticket adding a reusable fixture runner must name its repository path and any needed scope-gate allowance while generated reports/manifests remain run evidence; a ticket using existing tooling does not require adding fixture paths or committing ordinary test output. Confirmed the guidance is conditional, prescribes no universal fixture location, and does not broaden gate declarations or change run-record handling. The `handoff-complete` gate passed. Harness-only change; application builds and tests are not required.

## What's uncertain

Nothing remains uncertain. The Orchestrator-owned plan change and run records were left untouched.
