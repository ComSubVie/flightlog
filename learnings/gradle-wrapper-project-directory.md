# Gradle Wrapper Needs the Project Directory

The Gradle wrapper at `./backend/gradlew` fails from the repository root because the repository has no root Gradle build; pass `-p backend` or run `./gradlew` from `backend/`.

## What Happened

In FlightLog Compliance-05 run `Compliance-05-20261220-2045`, Auditor pass 1 found that `CLAUDE.md:22` said "use `./backend/gradlew` from the repository root". Running `./backend/gradlew --offline -q projects` from the repository root exited 1 with "Directory '/Users/markusschabel/sources/ocrs/flightlog-ai' does not contain a Gradle build.", because `backend/settings.gradle` and `backend/build.gradle` exist but the repository root has no settings or build file. Running `./backend/gradlew -p backend --offline -q projects` exited 0 with "Root project 'flightlog-backend'". The Auditor changed the command to `./backend/gradlew -p backend` in commit `b71baf5b3e4133a352ff3f50e080b682bcc62bd1` (see `harness/runs/Compliance-05-20261220-2045/report.md` Finding 1 and `commands.md`); the Orchestrator independently verified both invocations against the repository tree.

## Takeaway

Run the backend Gradle wrapper from `backend/` as `./gradlew`, or from the repository root as `./backend/gradlew -p backend`. A bare `./backend/gradlew` from the repository root fails to find a Gradle build because the Gradle project root is `backend/`.

## History

- 2026-12-20 (FlightLog/Compliance-05, run `Compliance-05-20261220-2045`, Auditor pass 1 discovery and Orchestrator verification): initial.
