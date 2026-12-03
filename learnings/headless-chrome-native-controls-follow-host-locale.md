# Headless Chrome Native Controls Follow Host Locale

A page's declared language does not by itself pin native-control presentation in headless Chrome.

## What Happened

In FlightLog Compliance-07 run `Compliance-07-20261202-0338`, the Auditor observed locale-formatted native controls in a screenshot made on a `de_AT` host, although `frontend/index.html:2` declares `lang="en"`. The Chrome launch arguments in `frontend/tools/browser-check.mjs:2076-2091` do not set a locale. Evaluator 1 reviewed the retained capture and source; Evaluator 2 re-verified the launch configuration. Dev-T24 remains unaccepted, and no locale override remedy was verified.

## Takeaway

Treat the host locale as an input to screenshot reproducibility whenever native controls are captured. Check the actual rendered control values on supported hosts; a document `lang` attribute is not proof of native-control locale. Do not prescribe a browser flag or other override until its behavior is verified in the target environment.

## History

- 2026-12-02 (FlightLog/Compliance-07, run `Compliance-07-20261202-0338`, Auditor discovery, Evaluator verification, Orchestrator persistence): initial.
