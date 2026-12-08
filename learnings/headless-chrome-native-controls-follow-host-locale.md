# Headless Chrome Native Controls Follow Host Locale

A page's language and Chrome language flags do not by themselves pin native-control presentation in headless Chrome.

## What Happened

In FlightLog Compliance-07 run `Compliance-07-20261202-0338`, the Auditor observed locale-formatted native controls in a screenshot made on a `de_AT` host, although `frontend/index.html:2` declares `lang="en"`. The Chrome launch arguments in `frontend/tools/browser-check.mjs:2076-2091` did not set a locale. In Dev-T24 run `Dev-T24-20261208-1717`, Evaluator 1 confirmed that `--lang`, `--accept-lang`, CDP locale override, and POSIX locale variables on the spawned Chrome process did not change native-control pixels on the tested macOS Chrome build. The flags set `navigator.language` and the Accept-Language header, but did not by themselves set JavaScript `Intl` formatting. The accepted option (c) runs the existing guide and browser journeys in a disposable Debian Chromium container with its OS locale fixed to `en_US.UTF-8`; Evaluators 2 through 4 verified that its generated controls and locale-formatted text are English under inherited German host locale values.

## Takeaway

Treat the operating-system locale as an input to screenshot reproducibility whenever native controls are captured. Check rendered pixels on the target environment; a document language or Chrome language flag is not proof of native-control locale or `Intl` formatting. For reproducible captures, pin and verify the operating-system locale of the browser environment. The Dev-T24 result applies to the tested macOS Chrome build and Debian Chromium container; it does not establish behavior for every browser or operating system.

## History

- 2026-12-02 (FlightLog/Compliance-07, run `Compliance-07-20261202-0338`, Auditor discovery, Evaluator verification, Orchestrator persistence): initial.
- 2026-12-08 (FlightLog/Dev-T24, run `Dev-T24-20261208-1717`, Evaluator 1): added evidence that Chrome flags and child-process locale variables did not change native-control rendering on the tested macOS Chrome build, and clarified the limit of `--accept-lang` for `Intl`.
- 2026-12-08 (FlightLog/Dev-T24, run `Dev-T24-20261208-1717`, Implementor 2, Evaluators 2–4): verified English native controls and `Intl` output in the disposable Debian Chromium container with its OS locale fixed to `en_US.UTF-8`, regardless of inherited German host locale variables.
