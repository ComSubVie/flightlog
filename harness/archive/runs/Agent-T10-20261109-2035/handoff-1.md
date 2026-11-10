## What was done

Updated `harness/roles/implementor.md` to require review of relevant approved specifications and development guidelines before choosing an approach, with an explicit pause and conflict report before coding when applicable rules are ambiguous or conflict with the ticket. Committed as `147d751` (`Require project-guidance review before implementation`).

## What was verified

The Bug-T7 walkthrough consulted `backend/SPEC.md` §3, which requires annotations to describe generated OpenAPI requiredness completely, and `backend/DEV-GUIDELINES.md` §OpenAPI, which identifies annotations as the contract source. Thus a schema-name-based requiredness customizer is incompatible; annotation-driven requiredness is required. The updated wording scopes reading to relevant documents and requires reporting ambiguity/conflict before coding. Review confirmed the existing completion checks, independent evaluation, and role permissions were not weakened. Formatted the exact changed Markdown path with `make -o install format-markdown FILES="harness/roles/implementor.md"` and `git diff --check` passed. No application checks were applicable.

## What's uncertain

No unresolved conflict or blocker was found in the cited backend guidance. No supporting runtime artifacts were produced.
