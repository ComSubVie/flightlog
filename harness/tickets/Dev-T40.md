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

When a version-tag workflow run fails before it creates a GitHub Release, the maintainer fixes the problem and pushes a new version tag. For example, a `v1.2.0` tag has no published GitHub Release, and the maintainer creates `v1.2.1`. The release notes for `v1.2.1` compare against the local `v1.2.0` Git tag, so they omit all changes that were made for `v1.2.0`. Release notes must include the changes since the last published GitHub Release instead of since the previous version tag. The version tags in this ticket are synthetic examples; tests use temporary Git repositories and synthetic release records, not repository release history.

## Scope and contract

- Define a published release as an existing GitHub Release for the repository that is not a draft and has a valid release version tag. Ignore draft releases, tags without a release, and releases whose tag is not a valid version tag. Include published prereleases, using the existing version ordering.
- Select the published release with the highest valid version lower than the current release tag, excluding the current tag. Keep the existing version ordering for stable and prerelease tags.
- When a previous published release exists, use its tag as the base for release notes. The compare link must use that base and the current tag. The commit subjects and diffstat must cover every change after that published release, including changes introduced by intermediate version tags that have no published release. The GitHub generated-notes request must pass that tag as `previous_tag_name`, and the release metadata must record it as `previous_tag`.
- When no published release exists below the current tag, keep the existing fallback: compare the current tag with its parent commit, set `previous_tag` to `null`, and omit `previous_tag_name` from the GitHub generated-notes request. Existing unpublished version tags must not become the base.
- In the release job of `.github/workflows/release.yml`, fetch all GitHub Release records for the repository from the GitHub Releases API, including draft state and every page, and write them to a run-local file before release metadata collection. Pass the release records to the release helper so both the `previous` selection and `collect` use the same records. Do not select the previous release from the local `git tag` list. If the release-list request fails, fail the release job with a clear error and do not fall back to tag-based selection.
- Update the workflow policy check in the `validate` job of `.github/workflows/release.yml` so it has this finite job. The actual release job text is the single valid control and must pass with `OK: workflow and Dependabot policy`. Keep the existing checks that an existing release is never changed and that the plan suppresses publishing and release creation. The check must reject these exact cases with a clear policy failure:
  - Release-list fetch: a call that omits `--paginate` or `--slurp`, changes their order, filters drafts or pipes through `jq`, writes the flattened records anywhere other than `$RUNNER_TEMP/github-releases.json` (including an embedded Python `open` write target of `/tmp/...`), or lacks the clear failure with no local-tag fallback.
  - Local tag selection: local Git tag listing in the release job, including literal `git tag`, git global-option forms such as `git -C . tag` and `git --no-pager tag`, `git for-each-ref refs/tags`, quoted or escape-split command names such as `"git"`, `'git'`, `g"i"t`, and `g\it`, a backslash-newline continuation between `git` and `tag`, and variable-assignment forms such as `command=git` followed by `$command tag`. Keep accepting the GitHub API URL path segments `/git/ref/tags/` and `/git/tags/` in the release job.
  - Helper invocation: a missing, duplicate, abbreviated (`--releases-f`), `=` form, variable-expanded (`opt=--releases-f` followed by `$opt ...`), or differently valued `--releases-file` option; any second `previous` or `collect` invocation, including quoted subcommand or path, doubled-slash path, backslash-newline continued subcommand, glob path such as `scripts/generate_release_notes.p?`, and module path such as `python3 -m scripts.generate_release_notes`; and a helper invocation that hides an extra argument behind a redirect such as `</dev/null` or `2>/dev/null`, an empty command substitution such as `` `true` ``, or a quoted metacharacter such as `"a;b"`. Require exactly one `previous` invocation and one `collect` invocation, each with exactly one `--releases-file "$RUNNER_TEMP/github-releases.json"` argument.
  - Generated notes: a `releases/generate-notes` request that omits `previous_tag_name=$previous` or sends it without the non-empty guard.
- Accepted static-analysis limit: this policy check is a text scan of the release job. It does not need to detect a command assembled entirely from shell variables or Python string parts that never spells a literal command, subcommand, or option token, such as `g=g; t=it; $g$t tag` or `"g" + "it"`, and it does not need to reject an extra write through another Python API alongside the required `open(sys.argv[2], "w")` write.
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

- In `scripts/test_generate_release_notes.py`, add a regression test that creates synthetic published release data for `v1.1.3`, tags `v1.2.0` with no published release, adds more commits after `v1.2.0`, and tags `v1.2.1`. Call `collect` for `v1.2.1` with synthetic GitHub release records and assert that `previous_tag` is `v1.1.3`, the compare link is `v1.1.3...v1.2.1`, the commit subjects include commits from both sides of the unpublished `v1.2.0` tag, and the diffstat includes changes that were introduced for `v1.2.0`. Also assert that the `previous` command with the same release records prints `v1.1.3`. Use synthetic fixture tags unrelated to repository release history.
- In `scripts/test_generate_release_notes.py`, prove that draft releases are ignored, published prereleases are considered with the existing version order, non-version tags are ignored, and the current tag is not selected as its own previous release.
- In `scripts/test_generate_release_notes.py`, prove that when only drafts or unpublished local tags exist below the current tag, the parent-commit fallback applies: `previous_tag` is `null`, the compare link uses the parent commit, and commit subjects and diffstat start from the parent commit.
- Update `scripts/test_generate_release_notes.py` tests that assume local Git tags select the previous release so they supply release records instead. Keep all other helper tests passing.
- Update the workflow policy check in the `validate` job of `.github/workflows/release.yml` to implement the finite rejection list in `Scope and contract`. Keep one valid control: the actual release job text must pass with `OK: workflow and Dependabot policy`. Add one durable mutation regression in `scripts/test_generate_release_notes.py` for each exact rejected case named in that list, assert the specific policy failure message for that case, and keep the acceptance of the GitHub API URL path segments `/git/ref/tags/` and `/git/tags/`. Keep the existing checks that an existing release is never changed and that the plan suppresses publishing and release creation. Do not add regressions for the accepted static-analysis limit.
- Keep the validation job's release helper test run and workflow YAML checks passing.

Standard project checks:

- From the repository root, run `python3 scripts/test_generate_release_notes.py`.
- From the repository root, run `ruby -e "require 'yaml'; YAML.parse_file('.github/workflows/release.yml')"`.
- The workflow validation job runs the embedded Ruby workflow policy check and must report `OK: workflow and Dependabot policy`.
- No backend, frontend, OpenAPI, dependency, or Markdown implementation checks apply because no application, API annotation, manifest, or implementation documentation file changes.

## One-time manual verification

None. The helper tests use synthetic release records, and the workflow policy check inspects the workflow source. No live GitHub API or DeepSeek request is required.

## Acceptance criteria

- A release tag after an unpublished version tag uses the last published GitHub Release as its base. For example, with synthetic published `v1.1.3` and unpublished `v1.2.0`, releasing `v1.2.1` includes all changes since `v1.1.3`, uses the `v1.1.3...v1.2.1` compare link, and passes `previous_tag_name=v1.1.3` to GitHub generated notes.
- Draft releases and invalid tag names are ignored. Published prereleases are included in previous-release selection according to the existing version order, and the current tag is excluded.
- When no published release exists below the current tag, the parent-commit fallback remains in effect: `previous_tag` is `null`, no `previous_tag_name` is sent, and unpublished local tags do not become the base.
- The release job fetches all pages of GitHub Release records, passes the same records to previous-release selection and collection, and fails clearly without a tag-based fallback if the release-list request fails.
- The workflow policy check accepts the actual release job as its single valid control, rejects each exact case named in `Scope and contract` for release-list fetch, local tag selection, helper invocation, and generated notes, and does not require rejections beyond the stated accepted static-analysis limit.
- Existing release suppression, immutable existing releases, image publishing, classification, release body structure, migration notes, size caps, DeepSeek behavior, verification text, image metadata, and failure fallback remain unchanged.
- The helper tests and workflow policy check pass. No application source, API contract, generated contract, dependency manifest, specification, or unrelated documentation changes.

## Optional: Specification changes

None.
