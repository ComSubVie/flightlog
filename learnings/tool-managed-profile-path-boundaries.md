# Tool-managed profile path boundaries

The lifecycle runner restricts implementation changes to exact profile paths even when the scope gate permits a broader directory.

## What Happened

During Feature-T24 run `Feature-T24-20261212-193244`, the Implementor changed `frontend/src/style.css`, which is covered by the scope gate's `frontend/src/` allowance. The runner's `check` rejected that path because the ticket's execution profile did not list it. The implementation then kept its styling within the declared component path. The Evaluator verified the runner's profile check and the recorded failure.

## Takeaway

For tool-managed work, check the exact execution profile as well as the scope gate before editing. A gate allowance does not expand the runner's profile paths.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Implementor and Evaluator pass 1): initial addition.
