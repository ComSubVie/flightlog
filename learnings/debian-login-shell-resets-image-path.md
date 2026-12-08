# Debian Login Shell Resets Image PATH

On the tested Debian container image, a login Bash shell reset the image-defined `PATH`.

## What Happened

In FlightLog Dev-T24 run `Dev-T24-20261208-1717`, the browser-check image copied a Temurin JDK into a Debian-based Chromium container and added Java to the image `PATH` for Gradle. The Make recipe used `bash -lc`; Debian's `/etc/profile` then replaced that path, and Java could not be found. The recipe changed to `bash -c`. Evaluator 2 independently compared both shell modes in the same image and confirmed that Java resolved with `bash -c` but not with `bash -lc`.

## Takeaway

When a container command depends on an image-defined `PATH`, do not use a login shell unless its profile is known to preserve that path. Test the exact shell mode in the target image. This finding applies to the Debian image and shell configuration tested in Dev-T24, not every Debian-based image.

## History

- 2026-12-08 (FlightLog/Dev-T24, run `Dev-T24-20261208-1717`, Implementor 2 and Evaluator 2): initial; verified in the ticket's Debian Chromium image and paired shell probe.
