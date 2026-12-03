# Process Patterns Can Select Shell Wrappers

A `pgrep -f` pattern can match a launcher shell whose command line contains the target command.

## What Happened

In FlightLog Compliance-07 run `Compliance-07-20261202-0338`, the Auditor's F3 interruption probe selected the Make recipe wrapper rather than the Node runner. `Makefile:4` sets `SHELL := /bin/bash`, and `Makefile:107-108` defines the recipe. The retained `harness/runs/Compliance-07-20261202-0338/scripts/interrupt-test.sh` uses `pgrep -f "node tools/user-guide.mjs" | head -1`; the report's F3 record says SIGTERM stopped the `/bin/bash -c` wrapper while the runner continued. Evaluator 2 verified the wrapper attribution. F3b's exact signal and PID-selection commands were not retained, so this topic does not claim a verified cleanup command.

## Takeaway

Do not assume a command-line substring identifies the intended process: shell wrappers can contain that text too. Before signaling a process, establish that the selected PID is the intended process and distinguish it from its launcher. The exact F3b selection method is unavailable; this is a pitfall, not a prescription for a particular PID-discovery mechanism.

## History

- 2026-12-02 (FlightLog/Compliance-07, run `Compliance-07-20261202-0338`, Auditor discovery, Evaluator verification, Orchestrator persistence): initial.
