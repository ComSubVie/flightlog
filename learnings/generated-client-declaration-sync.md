# Generated Client Declaration Synchronization

After OpenAPI annotation changes, regenerate and review tracked client declarations; a successful generator exit does not guarantee a clean or synchronized diff.

## What Happened

In FlightLog Feature-T22 run `Feature-T22-20261124-1620`, Evaluator 2 found that `npm run api:types` exited successfully but changed the tracked share-delete declaration's description and 403/404 error content. Implementor pass 3 committed the regenerated declaration, and Evaluator 4 confirmed a repeat generation left it clean. This is a generator-synchronization finding, not acceptance of the whole ticket.

## Takeaway

Run the client type generator after backend OpenAPI generation, inspect its complete tracked diff for expected status, description, requiredness, nullability and error-content changes, and require a clean repeat generation after committing intended updates. Treat process success and output synchronization as separate checks.

## History

- 2026-11-24 (FlightLog/Feature-T22, run `Feature-T22-20261124-1620`, Evaluator 2 discovery, Implementor pass 3, Evaluator 4 verification): initial.
