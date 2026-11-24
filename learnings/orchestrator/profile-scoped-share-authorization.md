# Profile-Scoped Share Authorization

When a user manages multiple profiles, a share granted to one profile must authorize use only for that selected actual profile.

## What Happened

In FlightLog Feature-T22 run `Feature-T22-20261124-1620`, Evaluator 4 verified `AirfieldPrivacyApiTest#sharedActualPilotTransferFormatsBindAuthorizationAndRedactAfterRevocation`: one manager held profiles A and B, an airfield was shared only to A, and the public tests distinguished A's allowed use from B's denial. Broader route and transfer matrices remained incomplete, so this is a narrow verified behavior, not acceptance of the ticket.

## Takeaway

Authorize a profile-scoped share against the operation's requested actual profile, not against the authenticated user alone or the union of profiles that user manages. Resolve access through the current managers of the explicitly shared profile, and keep tests for another managed-but-unshared profile as a negative control. The owning ticket and current policy remain authoritative.

## History

- 2026-11-24 (FlightLog/Feature-T22, run `Feature-T22-20261124-1620`, Evaluator 4 verification): initial.
