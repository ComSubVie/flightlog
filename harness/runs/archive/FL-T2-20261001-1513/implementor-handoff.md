## What was done

Implemented FL-T2 in commit `120ec0b355530f10e411a41a1e3a2b3067a11f12` on `main`.

- Backend (`backend/src/main/java/com/flightlog/backend/model/`): `ModelType` enum (`PLANE`, `HELICOPTER`, `DRONE`, `OTHER`); `type` is required on `ModelRequest`, persisted on `AircraftModel` (column default `OTHER`, null-safe getter), and returned with `imageUrl` in `ModelResponse`. Missing type returns 400 with `fieldErrors.type`; unknown type returns 400 "Request could not be parsed".
- New endpoints in `ModelImageController`: `PUT /api/models/{id}/image` (multipart `file`), `GET` and `DELETE` on the same path. `ModelImageService` uses the same `@PreAuthorize` and manager check as model update for PUT and DELETE, and `isAuthenticated()` for GET like model retrieval.
- `ModelImageProcessor` uses only JDK `ImageIO` and adds no dependency. It accepts JPEG/PNG detected by content, with at most 5 MiB, at most 4096 px per side and at most 16,000,000 px total. Dimensions are checked before decoding. Output is PNG fitted in 512x512, aspect ratio preserved, no upscaling. Normalized bytes are stored in `ModelImage` (`model_images` table, separate from the model so list queries never load bytes).
- Bundled distinct defaults are `backend/src/main/resources/model-images/{plane,helicopter,drone,other}.svg`, served when no custom image exists. The default follows the current type, a custom image survives metadata/type/status changes, and DELETE restores the current type's default.
- `ApiExceptionHandler` maps multipart size/missing-part errors to the existing error shape. `application.yml` sets multipart limits (5MB file, 6MB request).
- `FlightResponse` gains `modelImageUrl` (URL only) so the flights list can show images.
- Frontend: `http.upload` and `http.blob` in the API client (no forced JSON content-type for `FormData`), model image methods in `flightlogApi`, new `ModelImage.vue` (authenticated blob fetch with fallback icon) and `ModelImageField.vue` (preview, client-side JPEG/PNG and 5 MiB check, restore-default button). Create form: required type select plus optional image, saved first and then uploaded (upload failure keeps the form open and retries only the upload). Edit form: type, replace image, restore default. Model list shows type and thumbnail, model detail shows type and image, flights list shows the model image in the model column.
- Generated artifacts: ran `generateOpenApi` and `npm run api:types`. `frontend/src/api/schema.d.ts` is committed as generated and only adds the new schemas and operations. `contracts/openapi.yaml` was regenerated and reviewed but is git-ignored and not committed.
- Existing integration test payloads now send `type`. Spec files were not changed.

## What was verified

- Revise pass: added `persistedLegacyModelWithoutTypeIsReturnedAsOther` to `ModelTypeAndImageApiTest`; the commit was amended (previous SHA `8461e24`). No source changes.

- `./gradlew test` (from `backend/`): passed. `FlightLogApiIntegrationTest` ran 5 tests, `ModelTypeAndImageApiTest` ran 8 tests, 0 failures. They cover the following:
  - a persisted legacy model with a null type (set via JDBC after lifting the NOT NULL constraint, restored afterwards) returned as `OTHER` by public `GET /api/models/{id}` and the list;
  - all types, missing and unknown types, and type plus `imageUrl` on create/update/get/list;
  - JPEG and PNG success, plus unsupported, empty, corrupt and truncated files, over 5 MiB, over 4096 px, and over 16 MP;
  - PNG output, bounds, aspect ratio and no upscaling;
  - distinct defaults, type switching, metadata/status preservation and reset;
  - authorization for non-manager, manager, admin, unauthenticated and unknown id.
- `./gradlew checkstyleMain` (from `backend/`): passed.
- `./gradlew generateOpenApi`: succeeded. The contract was reviewed (new `/api/models/{id}/image` operations, `type` enum, `imageUrl`, `modelImageUrl`), and `git check-ignore` confirms `contracts/openapi.yaml` is ignored. `npm run api:types` succeeded, and the diff was reviewed.
- Manual run of the built jar with curl: multipart PUT works under real Tomcat (a 1000x500 PNG came back as 512x256 PNG, `Cache-Control: no-cache`). A 5 MiB+1 file and a 6 MiB file both returned 400 "Image must not exceed 5 MiB" in the standard error shape. A missing `file` part returned 400 in the standard error shape. DELETE restored the SVG default.
- `npm run typecheck`, `npm test` (5 files, 21 tests, including 13 new model type/image tests and 2 client tests) and `npm run build` (from `frontend/`): all passed. The frontend tests cover type selection, create with upload, create without upload, upload retry, client-side file rejection, edit keep/replace/reset, upload failure on edit, and image rendering in the model list, model detail and flights list, including the fallback.

## What's uncertain

- The one-time manual UI review in a browser (previews, fallback, replacement, reset, list/detail/flight rendering) was NOT performed. No browser was available, so that behavior is covered only by the component tests and the curl checks above.
- Choices the ticket leaves open:
  - Defaults are SVG (`image/svg+xml`) while custom images are `image/png`.
  - 16 megapixels is interpreted as 16,000,000 pixels, so a 4096x4096 image is rejected.
  - Size, dimension and format rejections all return HTTP 400 in the existing error shape, not 413 or 415.
  - `modelImageUrl` was added to the flight response, so the flights list does not depend on the paginated models list.
- `GET /api/models/{id}/image` needs a bearer token, so the frontend fetches images as blobs with `Authorization` and shows them via object URLs. A plain `<img src=imageUrl>` would not authenticate.
- The model response has no "has custom image" flag, so "Restore default image" is always shown in the edit form. DELETE is idempotent.
- Left alone: the pre-existing `docs/SPEC.md` text still says airfield `location` (from FL-T1), and the model-pilot `<option value="">` quirk in the editor.
- `harness/plan.md` and the run directory were not committed (orchestrator-owned). The ledger was not marked done.
