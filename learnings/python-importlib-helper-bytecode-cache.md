# Python Importlib Helper Bytecode Cache

Loading a sibling Python helper through `importlib` can create an untracked `__pycache__` path unless bytecode writing is disabled.

## What Happened

In FlightLog Dev-T40 run `Dev-T40-20261219-173003` (pass 1, check `check-1/04-profile-1.log`), `scripts/test_generate_release_notes.py` loads `scripts/generate_release_notes.py` with `importlib.util.spec_from_file_location`. Evaluator pass 1 confirmed in an isolated probe that Python created `__pycache__/helper.cpython-314.pyc` without disabling bytecode writing and created no cache file when `sys.dont_write_bytecode = True` was set before `exec_module`. The test script now sets `sys.dont_write_bytecode = True` at line 20, before loading the helper, and the tool-managed check passed with a clean worktree of untracked paths.

## Takeaway

When a Python test loads a sibling helper through `importlib` in a scope-checked worktree, set `sys.dont_write_bytecode = True` before loading it so the test run creates no untracked `__pycache__` path.

## History

- 2026-12-19 (FlightLog/Dev-T40, run `Dev-T40-20261219-173003`, Implementor pass 1 candidate, Evaluator pass 1 probe verification, Orchestrator persistence on failed closeout): initial.
