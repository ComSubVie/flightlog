# Use Native Runners for JVM-Heavy Image Builds

QEMU can make JVM build steps too slow for their test or startup deadlines.

## What Happened

In FlightLog Dev-T33, arm64 Docker builds under QEMU ran Gradle and Spring work much more slowly than native builds. The OpenAPI export timed out under QEMU, while native arm64 builds passed. The workflow now builds on native amd64 and arm64 runners and combines image digests. The evidence is in run `48511272914`, current prerelease run `48555115212`, and Dev-T33 run `Dev-T33-20261210-1052`.

## Takeaway

For multi-platform images with JVM build or test stages, prefer a runner native to each target architecture. Push each platform image by digest, then create and verify the combined manifest. Do not raise application deadlines just to hide emulation overhead.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261210-1052`, Evaluator discovery and Orchestrator persistence): initial.
