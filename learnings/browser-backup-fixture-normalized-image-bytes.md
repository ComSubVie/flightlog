# Browser Backup Assertions Use Normalized Image Bytes

A browser backup assertion must compare exported image base64 with the backend-normalized bytes, not the synthetic uploaded source bytes.

## What Happened

In FlightLog Feature-T30 run `Feature-T30-20261217-1643`, Java `ImageIO` normalization of the browser journey's synthetic 1 by 1 PNG produced canonical bytes with base64 `iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR4XmP4/x8AAwAB/4BvAs0AAAAASUVORK5CYII=`. `SYNTHETIC_PILOT_IMAGE_NORMALIZED_BASE64` in `frontend/tools/browser-check.mjs` and `assertBackupPayload` compare that canonical value. The browser backup scenario passed. This is distinct from `learnings/versioned-image-import-preserves-canonical-bytes.md`, which covers backend import preservation.

## Takeaway

When a real-browser journey uploads a synthetic image and later validates exported backup bytes, compute or retain the normalized PNG bytes the backend stores and compare against those. Do not assume uploaded source bytes survive normalization.

## History

- 2026-12-17 (FlightLog/Feature-T30, run `Feature-T30-20261217-1643`, Implementor candidate and Evaluator pass 2 verification): initial.
