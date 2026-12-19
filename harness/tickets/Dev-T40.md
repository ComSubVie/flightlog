# Dev-T40. Base release notes on the previous published release

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    ".github/workflows/release.yml",
    "scripts/generate_release_notes.py",
    "scripts/test_generate_release_notes.py"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["python3", "scripts/test_generate_release_notes.py"]
    },
    {
      "cwd": ".",
      "argv": [
        "ruby",
        "-e",
        "require 'yaml'; YAML.parse_file('.github/workflows/release.yml')"
      ]
    }
  ]
}
```

## Intent

When a version-tag workflow run fails before it creates a GitHub Release, the maintainer fixes the problem and pushes a new version tag. For example, the `v0.5.0` tag exists, but its release failed, and the maintainer created `v0.5.1`. The release notes for `v0.5.1` compare against the local `v0.5.0` Git tag, so they omit all changes that were made for `v0.5.0`. Release notes must include the changes since the last published GitHub Release instead of since the previous version tag.

## Scope and contract

- Define a published release as an existing GitHub Release for the repository that is not a draft and has a valid release version tag. Ignore draft releases, tags without a release, and releases whose tag is not a valid version tag. Include published prereleases, using the existing version ordering.
- Select the published release with the highest valid version lower than the current release tag, excluding the current tag. Keep the existing version ordering for stable and prerelease tags.
- When a previous published release exists, use its tag as the base for release notes. The compare link must use that base and the current tag. The commit subjects and diffstat must cover every change after that published release, including changes introduced by intermediate version tags that have no published release. The GitHub generated-notes request must pass that tag as `previous_tag_name`, and the release metadata must record it as `previous_tag`.
- When no published release exists below the current tag, keep the existing fallback: compare the current tag with its parent commit, set `previous_tag` to `null`, and omit `previous_tag_name` from the GitHub generated-notes request. Existing unpublished version tags must not become the base.
- In the release job of `.github/workflows/release.yml`, fetch all GitHub Release records for the repository from the GitHub Releases API, including draft state and every page, and write them to a run-local file before release metadata collection. Pass the release records to the release helper so both the `previous` selection and `collect` use the same records. Do not select the previous release from the local `git tag` list. If the release-list request fails, fail the release job with a clear error and do not fall back to tag-based selection.
- Update `scripts/generate_release_notes.py` so the `previous` and `collect` paths derive the previous release tag from the supplied GitHub release records and ignore draft entries and invalid tag names. Keep the script standard-library only and do not add dependencies.
- Preserve existing release suppression, immutable existing releases, event classification, image publishing and tagging, release body section order and wording, migration notes, byte caps, DeepSeek request bounds and fallback behavior, verification text, image references and digests, and failure handling when GitHub generated notes are unavailable.
- Keep application code, API contracts, generated files, dependencies, frontend and backend behavior, specifications, README files, and developer guides unchanged. Do not change harness gates.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T40.md`
- `harness/tickets/done/Dev-T40.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/workflows/release.yml`
- `scripts/generate_release_notes.py`
- `scripts/test_generate_release_notes.py`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- In `scripts/test_generate_release_notes.py`, add a regression test that creates published release data for `v0.4.3`, tags `v0.5.0` with no published release, adds more commits after `v0.5.0`, and tags `v0.5.1`. Call `collect` for `v0.5.1` with synthetic GitHub release records and assert that `previous_tag` is `v0.4.3`, the compare link is `v0.4.3...v0.5.1`, the commit subjects include commits from both sides of the unpublished `v0.5.0` tag, and the diffstat includes changes that were introduced for `v0.5.0`. Also assert that the `previous` command with the same release records prints `v0.4.3`.
- In `scripts/test_generate_release_notes.py`, prove that draft releases are ignored, published prereleases are considered with the existing version order, non-version tags are ignored, and the current tag is not selected as its own previous release.
- In `scripts/test_generate_release_notes.py`, prove that when only drafts or unpublished local tags exist below the current tag, the parent-commit fallback applies: `previous_tag` is `null`, the compare link uses the parent commit, and commit subjects and diffstat start from the parent commit.
- Update `scripts/test_generate_release_notes.py` tests that assume local Git tags select the previous release so they supply release records instead. Keep all other helper tests passing.
- Update the workflow policy check in the `validate` job of `.github/workflows/release.yml` to verify that the release job fetches every page of release records from the GitHub Releases API, writes them to a run-local file, passes that file to the helper for previous-release selection and collection, does not use local `git tag` output to choose the previous release, passes the selected previous tag to the generated-notes request, and has no tag-based fallback if fetching release records fails. Keep the existing checks that an existing release is never changed and that the plan suppresses publishing and release creation.
- Keep the validation job's release helper test run and workflow YAML checks passing.

Standard project checks:

- From the repository root, run `python3 scripts/test_generate_release_notes.py`.
- From the repository root, run `ruby -e "require 'yaml'; YAML.parse_file('.github/workflows/release.yml')"`.
- The workflow validation job runs the embedded Ruby workflow policy check and must report `OK: workflow and Dependabot policy`.
- No backend, frontend, OpenAPI, dependency, or Markdown implementation checks apply because no application, API annotation, manifest, or implementation documentation file changes.

## One-time manual verification

None. The helper tests use synthetic release records, and the workflow policy check inspects the workflow source. No live GitHub API or DeepSeek request is required.

## Acceptance criteria

- A release tag after an unpublished version tag uses the last published GitHub Release as its base. For example, with published `v0.4.3` and unpublished `v0.5.0`, releasing `v0.5.1` includes all changes since `v0.4.3`, uses the `v0.4.3...v0.5.1` compare link, and passes `previous_tag_name=v0.4.3` to GitHub generated notes.
- Draft releases and invalid tag names are ignored. Published prereleases are included in previous-release selection according to the existing version order, and the current tag is excluded.
- When no published release exists below the current tag, the parent-commit fallback remains in effect: `previous_tag` is `null`, no `previous_tag_name` is sent, and unpublished local tags do not become the base.
- The release job fetches all pages of GitHub Release records, passes the same records to previous-release selection and collection, and fails clearly without a tag-based fallback if the release-list request fails.
- Existing release suppression, immutable existing releases, image publishing, classification, release body structure, migration notes, size caps, DeepSeek behavior, verification text, image metadata, and failure fallback remain unchanged.
- The helper tests and workflow policy check pass. No application source, API contract, generated contract, dependency manifest, specification, or unrelated documentation changes.

## Optional: Specification changes

None.
