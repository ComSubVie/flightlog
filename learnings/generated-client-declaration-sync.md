# Generated Client Declaration Synchronization

After OpenAPI annotation changes, regenerate and review tracked client declarations; a successful generator exit does not guarantee a clean or synchronized diff.

## What Happened

In FlightLog Feature-T22 run `Feature-T22-20261124-1620`, Evaluator 2 found that `npm run api:types` exited successfully but changed the tracked share-delete declaration's description and 403/404 error content. Implementor pass 3 committed the regenerated declaration, and Evaluator 4 confirmed a repeat generation left it clean. This is a generator-synchronization finding, not acceptance of the whole ticket.

In FlightLog Feature-T64 continuation run `Feature-T64-20270102-0909`, `contracts/openapi.yaml` is Git-ignored (`.gitignore:11`), so `git diff` could not show its change. The Evaluator paired a direct read of the regenerated contract with the tracked `frontend/src/api/schema.d.ts` diff (`git diff 0ad6c36348482adb45d54ebb490939c71f105efd..HEAD -- frontend/src/api/schema.d.ts`), which showed the added `AirfieldResponse` properties and the changed `sort` description and enum union; the repeat generation left the declaration unchanged (`harness/runs/Feature-T64-20270102-0909/evidence/evaluator-frontend-api-types-repeat.log`, exit 0) and Evaluator pass 1 accepted the review in `harness/runs/Feature-T64-20270102-0909/evaluation-1.md`.

## Takeaway

Run the client type generator after backend OpenAPI generation, inspect its complete tracked diff for expected status, description, requiredness, nullability and error-content changes, and require a clean repeat generation after committing intended updates. Treat process success and output synchronization as separate checks. When the generated contract is Git-ignored, pair a direct read of the regenerated ignored contract with the tracked generated client declaration diff as the reviewable contract evidence.

## History

- 2026-11-24 (FlightLog/Feature-T22, run `Feature-T22-20261124-1620`, Evaluator 2 discovery, Implementor pass 3, Evaluator 4 verification): initial.
- 2027-01-02 (FlightLog/Feature-T64, run `Feature-T64-20270102-0909`, Evaluator pass 1 candidate verified and persisted by Orchestrator closeout): added the ignored-contract review pairing with the tracked client declaration diff.
