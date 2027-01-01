#!/usr/bin/env python3
"""Tests for scripts/generate_release_notes.py. They never call a real external service."""

import contextlib
import importlib.util
import io
import json
import os
import pathlib
import re
import subprocess
import sys
import tempfile
import textwrap
import unittest
import urllib.error
from unittest import mock

HERE = pathlib.Path(__file__).resolve().parent
sys.dont_write_bytecode = True
SPEC = importlib.util.spec_from_file_location(
    "generate_release_notes", HERE / "generate_release_notes.py"
)
notes = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(notes)

TEST_KEY = "test-key-7f3c9a-not-a-real-secret"
BACKEND_DIGEST = "sha256:" + "a" * 64
FRONTEND_DIGEST = "sha256:" + "b" * 64
SECTIONS = [
    "# FlightLog v1.4.0",
    "## Summary",
    "## What's changed",
    "## Upgrade and migration notes",
    "## Verification",
    "## Images",
    "## Compare",
]


def metadata(**overrides):
    base = {
        "tag": "v1.4.0",
        "prerelease": False,
        "previous_tag": "v1.3.2",
        "compare_url": "https://github.com/example/flightlog/compare/v1.3.2...v1.4.0",
        "commit_subjects": ["Add flight export  ", "Fix battery list\r"],
        "diffstat": " a.txt | 2 +-\r\n 1 file changed, 1 insertion(+), 1 deletion(-)\r\n",
        "github_notes": "## What's Changed\r\n* Add flight export by @dev   \r\n\r\n\r\n**Full Changelog**: v1.3.2...v1.4.0\r\n",
        "migration_notes": "",
        "images": [
            {"ref": "ghcr.io/example/flightlog-backend:v1.4.0", "digest": BACKEND_DIGEST},
            {"ref": "ghcr.io/example/flightlog-frontend:v1.4.0", "digest": FRONTEND_DIGEST},
        ],
    }
    base.update(overrides)
    return base


def release(tag, draft=False, prerelease=False):
    return {"tag_name": tag, "draft": draft, "prerelease": prerelease}


class Transport:
    def __init__(self, response=None, error=None):
        self.calls = []
        self.response = response
        self.error = error

    def __call__(self, url, headers, body, timeout):
        self.calls.append({"url": url, "headers": headers, "body": body, "timeout": timeout})
        if self.error:
            raise self.error
        return self.response


def chat_response(content):
    return json.dumps({"choices": [{"message": {"role": "assistant", "content": content}}]}).encode()


def render_captured(meta, key, transport):
    stderr = io.StringIO()
    stdout = io.StringIO()
    with contextlib.redirect_stderr(stderr), contextlib.redirect_stdout(stdout):
        body = notes.render(meta, key, transport)
    return body, stdout.getvalue() + stderr.getvalue()


def section_positions(body):
    lines = body.splitlines()
    return [lines.index(heading) for heading in SECTIONS]


class RenderTests(unittest.TestCase):
    def assert_structure(self, body):
        positions = section_positions(body)
        self.assertEqual(positions, sorted(positions))
        self.assertEqual([l for l in body.splitlines() if l.startswith("## ")], SECTIONS[1:])
        self.assertTrue(body.endswith("\n") and not body.endswith("\n\n"))
        self.assertNotIn("\r", body)
        self.assertNotIn("\n\n\n", body)
        for line in body.splitlines():
            self.assertEqual(line, line.rstrip())
        self.assertIn("ghcr.io/example/flightlog-backend:v1.4.0", body)
        self.assertIn("ghcr.io/example/flightlog-frontend:v1.4.0", body)
        self.assertIn(BACKEND_DIGEST, body)
        self.assertIn(FRONTEND_DIGEST, body)
        self.assertIn(
            "## Compare\n\nhttps://github.com/example/flightlog/compare/v1.3.2...v1.4.0", body
        )
        self.assertIn("Backend tests and Checkstyle passed.", body)
        self.assertIn("linux/amd64 and linux/arm64", body)

    def test_missing_key_uses_changes_without_calling_api(self):
        transport = Transport(error=AssertionError("must not be called"))
        body, logs = render_captured(metadata(), None, transport)
        self.assertEqual(transport.calls, [])
        self.assert_structure(body)
        summary = body.split("## Summary\n\n")[1].split("\n## ")[0]
        self.assertIn("This release contains 2 user-facing changes.", summary)
        self.assertNotIn("What's Changed", summary)
        self.assertNotIn("by @dev", body)
        self.assertIn("not set", logs)

    def test_empty_key_is_treated_as_missing(self):
        transport = Transport(error=AssertionError("must not be called"))
        render_captured(metadata(), "", transport)
        self.assertEqual(transport.calls, [])

    def test_request_failure_uses_fallback_and_hides_details(self):
        for error in (
            urllib.error.URLError(f"boom {TEST_KEY}"),
            TimeoutError(f"slow {TEST_KEY}"),
            RuntimeError(f"Authorization: Bearer {TEST_KEY}"),
        ):
            transport = Transport(error=error)
            body, logs = render_captured(metadata(), TEST_KEY, transport)
            self.assertEqual(len(transport.calls), 1)
            self.assert_structure(body)
            self.assertIn("- Add flight export", body)
            self.assertNotIn("by @dev", body)
            self.assertIn("request failed", logs)
            self.assertNotIn(TEST_KEY, body + logs)
            self.assertNotIn("Bearer", logs)
            self.assertNotIn("boom", logs)

    def test_unusable_responses_use_fallback(self):
        for raw in (
            b"",
            b"not json",
            json.dumps({"choices": []}).encode(),
            json.dumps({"choices": [{"message": {"content": None}}]}).encode(),
            chat_response("   \n  "),
            chat_response("x" * (notes.MAX_SUMMARY_CHARS + 1)),
            chat_response("```\ncode\n```"),
            chat_response(f"secret response {TEST_KEY}") + b"garbage",
        ):
            transport = Transport(response=raw)
            body, logs = render_captured(metadata(), TEST_KEY, transport)
            self.assertEqual(len(transport.calls), 1)
            self.assert_structure(body)
            self.assertIn("- Add flight export", body)
            self.assertNotIn("by @dev", body)
            self.assertIn("unusable", logs)
            self.assertNotIn(TEST_KEY, body + logs)

    def test_fallback_without_github_notes_is_deterministic(self):
        meta = metadata(github_notes="")
        first, _ = render_captured(meta, None, Transport())
        second, _ = render_captured(meta, None, Transport())
        self.assertEqual(first, second)
        self.assert_structure(first)
        self.assertIn(
            "## Summary\n\nThis release contains 2 user-facing changes. "
            "Diffstat: 1 file changed, 1 insertion(+), 1 deletion(-).",
            first,
        )

    def test_successful_response_produces_fixed_normalized_body(self):
        transport = Transport(
            response=chat_response("## Highlights  \r\n\r\n\r\n- Flight export was added.   \r\n")
        )
        body, logs = render_captured(metadata(), TEST_KEY, transport)
        self.assertEqual(len(transport.calls), 1)
        call = transport.calls[0]
        self.assertEqual(call["url"], notes.DEEPSEEK_URL)
        self.assertEqual(call["headers"]["Authorization"], f"Bearer {TEST_KEY}")
        self.assert_structure(body)
        expected = (
            "# FlightLog v1.4.0\n\n"
            "## Summary\n\n#### Highlights\n\n- Flight export was added.\n\n"
            "## What's changed\n\n### Features\n\n- Add flight export\n\n"
            "### Fixes\n\n- Fix battery list\n\n"
            "Diffstat: 1 file changed, 1 insertion(+), 1 deletion(-)\n\n"
            "## Upgrade and migration notes\n\n"
            "No upgrade or migration notes were supplied by the release metadata.\n\n"
            "## Verification\n\n"
            "- Backend tests and Checkstyle passed.\n"
            "- Frontend typecheck, tests and production build passed.\n"
            "- Local Compose backend and frontend image builds passed.\n"
            "- Backend and frontend images were built and published for linux/amd64 and linux/arm64.\n\n"
            "## Images\n\n"
            f"- Backend: `ghcr.io/example/flightlog-backend:v1.4.0` (digest `{BACKEND_DIGEST}`)\n"
            f"- Frontend: `ghcr.io/example/flightlog-frontend:v1.4.0` (digest `{FRONTEND_DIGEST}`)\n\n"
            "## Compare\n\n"
            "https://github.com/example/flightlog/compare/v1.3.2...v1.4.0\n"
        )
        self.assertEqual(body, expected)
        self.assertNotIn(TEST_KEY, body + logs)
        # The key travels only in the Authorization header, never in the prompt.
        self.assertNotIn(TEST_KEY.encode(), call["body"])
        self.assertNotIn(TEST_KEY, json.dumps(json.loads(call["body"])))

    def test_migration_notes_are_included_when_supplied(self):
        body, _ = render_captured(
            metadata(migration_notes="Run the new migration.\r\n"), None, Transport()
        )
        self.assertIn("## Upgrade and migration notes\n\nRun the new migration.\n\n## Verification", body)

    def test_image_refs_and_digests_come_from_metadata_not_summary(self):
        transport = Transport(response=chat_response("Image ghcr.io/evil/x:latest sha256:" + "c" * 64))
        body, _ = render_captured(metadata(), TEST_KEY, transport)
        images = body.split("## Images\n\n")[1].split("\n## ")[0]
        self.assertNotIn("evil", images)
        self.assertIn(BACKEND_DIGEST, images)

    def test_whats_changed_filters_ticket_and_maintenance_entries(self):
        meta = metadata(
            changes={
                "features": ["Feature-T49: add sorting to flights (Bug-T28)"],
                "fixes": ["Fix duplicate statistics loads and complete test coverage"],
                "improvements": [
                    "Agent updates",
                    "Bump pinia from 3.0.4 to 4.1.0 in /frontend",
                    "Move battery detail to its own view",
                ],
            }
        )
        body, _ = render_captured(meta, None, Transport())
        self.assertIn("### Features\n\n- Add sorting to flights", body)
        self.assertIn("### Fixes\n\n- Fix duplicate statistics loads", body)
        self.assertIn("### Improvements\n\n- Move battery detail to its own view", body)
        for omitted in ("Feature-T", "Bug-T", "Agent updates", "Bump pinia", "test coverage"):
            self.assertNotIn(omitted, body)

    def test_no_user_facing_changes_has_a_deterministic_placeholder(self):
        meta = metadata(
            github_notes="",
            commit_subjects=[
                "Feature-T49: close out ticket (move to done, update ledger)",
                "Add Feature-T49 ticket",
                "Record Feature-T56 token usage",
            ],
        )
        body, _ = render_captured(meta, None, Transport())
        self.assertIn("## What's changed\n\nNo user-facing changes described.\n\nDiffstat:", body)
        self.assertIn("This release contains no user-facing changes.", body)

    def test_summary_strips_ticket_references_and_rejects_maintenance(self):
        ticket_body, _ = render_captured(
            metadata(),
            TEST_KEY,
            Transport(response=chat_response("Added sorting (Feature-T49).")),
        )
        summary = ticket_body.split("## Summary\n\n")[1].split("\n\n## ")[0]
        self.assertEqual(summary, "Added sorting.")
        self.assertNotIn("Feature-T49", ticket_body)

        maintenance_body, logs = render_captured(
            metadata(),
            TEST_KEY,
            Transport(response=chat_response("Updated the harness and token usage.")),
        )
        self.assertIn("unusable", logs)
        self.assertNotIn("harness", maintenance_body)
        self.assertNotIn("token usage", maintenance_body)

    def test_invalid_metadata_is_rejected(self):
        for meta in (
            metadata(tag="v1.4"),
            metadata(images=[]),
            metadata(images=[
                {"ref": "ghcr.io/example/flightlog-backend:v1.4.0", "digest": "sha256:bad"},
                {"ref": "ghcr.io/example/flightlog-frontend:v1.4.0", "digest": FRONTEND_DIGEST},
            ]),
            metadata(images=[
                {"ref": "ghcr.io/example/flightlog-backend:latest", "digest": BACKEND_DIGEST},
                {"ref": "ghcr.io/example/flightlog-frontend:v1.4.0", "digest": FRONTEND_DIGEST},
            ]),
            metadata(compare_url="javascript:alert(1)"),
            metadata(changes=[]),
        ):
            with self.assertRaises(ValueError):
                render_captured(meta, None, Transport())


class ChangeSelectionTests(unittest.TestCase):
    def test_merge_notes_are_grouped_filtered_and_deduplicated(self):
        log_output = (
            "abc\x1eMerge branch 'Feature-T1'\r\n\r\n## What's changed\r\n\r\n"
            "### Features\r\n\r\n"
            "- Feature-T1: add search (Bug-T2)\r\n"
            "- Add Feature-T1 ticket\r\n"
            "- Add search\r\n"
            "### Fixes\r\n\r\n"
            "- Fix duplicate loads and complete test coverage.\r\n"
            "### Improvements\r\n\r\n"
            "- Agent updates\r\n"
            "- Refine Feature-T1 execution profile\r\n"
            "- Move battery detail to its own view\r\n"
            "\r\nCo-authored-by: x\r\n\x1d"
        )
        changes = notes.changes_from_entries(notes.parse_merge_notes(log_output))
        self.assertEqual(changes["features"], ["Add search"])
        self.assertEqual(changes["fixes"], ["Fix duplicate loads"])
        self.assertEqual(changes["improvements"], ["Move battery detail to its own view"])

    def test_subject_fallback_omits_tickets_and_maintenance(self):
        changes = notes.changes_from_subjects([
            "Feature-T49: close out ticket (move to done, update ledger)",
            "Add Feature-T49 ticket",
            "Feature-T49: WIP checkpoint of pending work",
            "Feature-T49: add sorting to flights",
            "Bug-T28: Deduplicate mismatches (Feature-T44)",
            "fix: align colors",
            "Bump gradle in /backend in the minor-and-patch group",
            "Agent updates",
            "Record Feature-T56 token usage",
            "Feature-T59: strengthen saved-view overflow and JSON type test coverage",
        ])
        self.assertEqual(changes["features"], ["Add sorting to flights"])
        self.assertEqual(changes["fixes"], ["Deduplicate mismatches", "Align colors"])
        self.assertEqual(changes["improvements"], [])

    def test_github_notes_fallback_filters_by_author_and_maintenance(self):
        changes = notes.changes_from_github_notes(
            "## What's Changed\n"
            "* Add flight export by @dev in https://example.invalid/pr/1\n"
            "* Feature-T49: close out ticket (move to done, update ledger) by @dev\n"
            "**Full Changelog**: v1.0.0...v1.1.0\n"
        )
        self.assertEqual(changes["features"], ["Add flight export"])
        self.assertEqual(changes["fixes"], [])
        self.assertEqual(changes["improvements"], [])


class RequestBoundTests(unittest.TestCase):
    def test_request_contains_only_bounded_approved_metadata(self):
        meta = metadata(
            commit_subjects=[
                f"Feature-T{i}: add change {i} " + "s" * 400 for i in range(80)
            ],
            diffstat="d" * 20000,
            github_notes="n" * 40000,
            migration_notes="MIGRATION-ONLY",
            secret_field=TEST_KEY,
        )
        body = notes.build_request(meta)
        self.assertLessEqual(len(body), notes.MAX_REQUEST_BYTES)
        request = json.loads(body)
        self.assertEqual(request["model"], notes.DEEPSEEK_MODEL)
        self.assertEqual([m["role"] for m in request["messages"]], ["system", "user"])
        system = request["messages"][0]["content"]
        self.assertIn("Do not invent", system)
        self.assertIn("ticket IDs", system)
        self.assertIn("maintenance commits", system)
        facts = json.loads(request["messages"][1]["content"])
        self.assertEqual(set(facts), {"tag", "changes", "diffstat"})
        self.assertEqual(facts["tag"], "v1.4.0")
        self.assertLessEqual(len(facts["changes"]), 50)
        self.assertTrue(all(len(s) <= 400 for s in facts["changes"]))
        self.assertTrue(all("Feature-T" not in s for s in facts["changes"]))
        self.assertLessEqual(len(facts["diffstat"].encode()), 8 * 1024)
        self.assertNotIn(TEST_KEY.encode(), body)
        self.assertNotIn(b"MIGRATION-ONLY", body)
        self.assertNotIn(b"ghcr.io", body)
        self.assertNotIn(b"by @dev", body)

    def test_request_omits_ticket_and_maintenance_entries(self):
        meta = metadata(
            commit_subjects=[
                "Feature-T49: close out ticket (move to done, update ledger)",
                "Add Feature-T49 ticket",
                "Agent updates",
                "Feature-T49: add sorting to flights",
                "Bump pinia from 3.0.4 to 4.1.0 in /frontend",
            ]
        )
        facts = json.loads(json.loads(notes.build_request(meta))["messages"][1]["content"])
        self.assertEqual(facts["changes"], ["Add sorting to flights"])

    def test_multibyte_and_escaped_input_stays_within_cap(self):
        meta = metadata(
            commit_subjects=['"\\\u00e9' * 100] * 50,
            diffstat='"\u00e9\\' * 4000,
            github_notes='"\u00e9\\\n' * 8000,
        )
        body = notes.build_request(meta)
        self.assertIsNotNone(body)
        self.assertLessEqual(len(body), notes.MAX_REQUEST_BYTES)


class ClassifyTests(unittest.TestCase):
    SHA = "0123456789abcdef0123456789abcdef01234567"

    def run_classify(self, event, ref):
        return notes.classify(event, ref, "main", self.SHA, "Example-Owner")

    def test_pull_requests_never_publish_or_release(self):
        for ref in ("refs/pull/7/merge", "refs/heads/main", "refs/tags/v1.2.3"):
            result = self.run_classify("pull_request", ref)
            self.assertEqual((result["publish"], result["release"]), ("false", "false"))
            self.assertEqual(result["backend_tags"], "")

    def test_default_branch_push_publishes_edge_and_sha_only(self):
        result = self.run_classify("push", "refs/heads/main")
        self.assertEqual((result["publish"], result["release"], result["kind"]), ("true", "false", "edge"))
        self.assertEqual(
            result["backend_tags"],
            "ghcr.io/example-owner/flightlog-backend:edge,"
            "ghcr.io/example-owner/flightlog-backend:sha-0123456",
        )
        self.assertEqual(
            result["frontend_tags"],
            "ghcr.io/example-owner/flightlog-frontend:edge,"
            "ghcr.io/example-owner/flightlog-frontend:sha-0123456",
        )
        self.assertNotIn("latest", result["backend_tags"] + result["frontend_tags"])

    def test_other_branches_do_not_publish(self):
        for ref in ("refs/heads/feature", "refs/heads/v1.2.3", "refs/heads/main-old"):
            result = self.run_classify("push", ref)
            self.assertEqual((result["publish"], result["release"]), ("false", "false"), ref)

    def test_stable_tags_publish_version_and_latest(self):
        for tag in ("v1.2.3", "v0.0.0", "v10.20.30"):
            result = self.run_classify("push", f"refs/tags/{tag}")
            self.assertEqual((result["publish"], result["release"], result["kind"]), ("true", "true", "stable"))
            self.assertEqual(
                result["backend_tags"],
                f"ghcr.io/example-owner/flightlog-backend:{tag},ghcr.io/example-owner/flightlog-backend:latest",
            )
            self.assertEqual(result["backend_ref"], f"ghcr.io/example-owner/flightlog-backend:{tag}")

    def test_prerelease_tags_publish_only_the_version(self):
        for tag in ("v0.1.1-rc.1", "v1.0.0-alpha", "v1.0.0-0.3.7", "v1.0.0-x-y.1"):
            result = self.run_classify("push", f"refs/tags/{tag}")
            self.assertEqual((result["publish"], result["release"], result["kind"]), ("true", "true", "prerelease"))
            self.assertEqual(result["backend_tags"], f"ghcr.io/example-owner/flightlog-backend:{tag}")
            self.assertEqual(result["frontend_tags"], f"ghcr.io/example-owner/flightlog-frontend:{tag}")

    def test_other_tags_do_not_publish(self):
        for tag in (
            "v1.2", "1.2.3", "v1.2.3.4", "v01.2.3", "v1.02.3", "v1.2.3-", "v1.2.3-01",
            "v1.2.3+build", "v1.2.3-rc.1+build", "v1.2.3-rc..1", "latest", "edge", "vX.Y.Z",
        ):
            result = self.run_classify("push", f"refs/tags/{tag}")
            self.assertEqual((result["publish"], result["release"]), ("false", "false"), tag)


class PreviousReleaseSelectionTests(unittest.TestCase):
    def test_drafts_invalid_tags_and_current_tag_are_ignored(self):
        releases = [
            release("v0.9.0", draft=True),
            release("v1.1.0", draft=True),
            release("not-a-version"),
            release("v0.8"),
            {"draft": False},
            {"tag_name": 123, "draft": False},
            None,
            release("v0.5.0"),
            release("v1.0.0"),
        ]
        self.assertEqual(notes.previous_tag("v1.0.0", releases), "v0.5.0")
        self.assertIsNone(notes.previous_tag("v0.5.0", releases))

    def test_published_prereleases_use_existing_version_order(self):
        releases = [
            release("v1.0.0"),
            release("v1.1.0-rc.1", prerelease=True),
            release("v1.1.0-rc.2", prerelease=True),
            release("v1.1.0-rc.10", prerelease=True),
        ]
        self.assertEqual(notes.previous_tag("v1.1.0-rc.2", releases), "v1.1.0-rc.1")
        self.assertEqual(notes.previous_tag("v1.1.0-rc.10", releases), "v1.1.0-rc.2")
        self.assertEqual(notes.previous_tag("v1.1.0", releases), "v1.1.0-rc.10")


class CollectTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.repo = self.tmp.name
        env = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}
        env.update(GIT_CONFIG_NOSYSTEM="1", HOME=self.repo)
        self.env = env
        self.git("init", "-q", "-b", "main")
        self.git("config", "user.email", "t@example.invalid")
        self.git("config", "user.name", "Test")
        self.git("config", "commit.gpgsign", "false")
        self.git("config", "tag.gpgsign", "false")

    def tearDown(self):
        self.tmp.cleanup()

    def git(self, *args):
        return subprocess.run(
            ["git", *args], cwd=self.repo, env=self.env, check=True, capture_output=True, text=True
        ).stdout.strip()

    def commit(self, name, subject):
        pathlib.Path(self.repo, name).write_text(subject + "\n")
        self.git("add", name)
        self.git("commit", "-q", "-m", subject)

    def collect(self, tag, releases):
        cwd = os.getcwd()
        os.chdir(self.repo)
        try:
            with mock.patch.dict(os.environ, self.env, clear=True):
                return notes.collect(
                    tag, "example/flightlog", "https://github.com", "", [], releases
                )
        finally:
            os.chdir(cwd)

    def previous_command(self, tag, releases):
        with tempfile.TemporaryDirectory() as directory:
            path = pathlib.Path(directory, "releases.json")
            path.write_text(json.dumps(releases), encoding="utf-8")
            stdout = io.StringIO()
            with contextlib.redirect_stdout(stdout):
                self.assertEqual(
                    notes.main(["previous", "--tag", tag, "--releases-file", str(path)]), 0
                )
            return stdout.getvalue()

    def test_compare_uses_previous_version_tag(self):
        self.commit("a.txt", "First")
        self.git("tag", "v1.0.0")
        self.git("tag", "not-a-version")
        self.commit("b.txt", "Second")
        self.git("tag", "v1.1.0-rc.1")
        self.commit("c.txt", "Third")
        self.git("tag", "v2.0.0")
        self.git("tag", "v1.9.0")
        self.git("tag", "v1.1.0", "v1.1.0-rc.1")
        releases = [
            release("v1.0.0"),
            release("v1.1.0-rc.1", prerelease=True),
            release("v1.1.0"),
        ]
        meta = self.collect("v2.0.0", releases)
        self.assertEqual(meta["previous_tag"], "v1.1.0")
        self.assertEqual(meta["compare_url"], "https://github.com/example/flightlog/compare/v1.1.0...v2.0.0")
        self.assertEqual(meta["commit_subjects"], ["Third"])
        rc = self.collect("v1.1.0-rc.1", releases)
        self.assertEqual(rc["previous_tag"], "v1.0.0")
        self.assertTrue(rc["prerelease"])

    def test_merge_notes_supply_curated_changes(self):
        self.commit("a.txt", "First")
        self.git("tag", "v1.0.0")
        self.git("checkout", "-q", "-b", "feature")
        self.commit("b.txt", "Feature-T1: add search")
        self.commit("c.txt", "Feature-T1: close out ticket (move to done, update ledger)")
        self.git("checkout", "-q", "main")
        self.git(
            "merge", "--no-ff", "-q", "feature", "-m", "Merge Feature-T1",
            "-m", "## What's changed\n\n### Features\n\n"
                  "- Feature-T1: add global search\n- Add Feature-T1 ticket",
        )
        self.git("tag", "v1.1.0")
        meta = self.collect("v1.1.0", [release("v1.0.0"), release("v1.1.0")])
        self.assertEqual(meta["changes"]["features"], ["Add global search"])
        self.assertEqual(meta["changes"]["fixes"], [])
        self.assertEqual(meta["changes"]["improvements"], [])

    def test_release_after_unpublished_tag_uses_previous_published_release(self):
        self.commit("a.txt", "Base")
        self.git("tag", "v1.1.3")
        self.commit("b.txt", "For v1.2.0 one")
        self.commit("c.txt", "For v1.2.0 two")
        self.git("tag", "v1.2.0")
        self.commit("d.txt", "After v1.2.0")
        self.git("tag", "v1.2.1")
        releases = [
            release("v1.1.3"),
            release("v1.2.0", draft=True),
        ]
        meta = self.collect("v1.2.1", releases)
        self.assertEqual(meta["previous_tag"], "v1.1.3")
        self.assertEqual(meta["compare_url"], "https://github.com/example/flightlog/compare/v1.1.3...v1.2.1")
        self.assertEqual(
            meta["commit_subjects"],
            ["After v1.2.0", "For v1.2.0 two", "For v1.2.0 one"],
        )
        self.assertIn("b.txt", meta["diffstat"])
        self.assertIn("c.txt", meta["diffstat"])
        self.assertIn("d.txt", meta["diffstat"])
        self.assertEqual(self.previous_command("v1.2.1", releases), "v1.1.3\n")

    def test_compare_without_previous_tag_uses_parent_commit(self):
        self.commit("a.txt", "First")
        parent = self.git("rev-parse", "HEAD")
        self.commit("b.txt", "Second")
        self.git("tag", "-a", "v0.1.0", "-m", "First release")
        meta = self.collect("v0.1.0", [release("v0.1.0")])
        self.assertIsNone(meta["previous_tag"])
        self.assertEqual(meta["compare_url"], f"https://github.com/example/flightlog/compare/{parent}...v0.1.0")
        self.assertEqual(meta["commit_subjects"], ["Second"])
        self.assertIn("1 file changed", meta["diffstat"])

    def test_parent_fallback_ignores_drafts_and_unpublished_local_tags(self):
        self.commit("a.txt", "First")
        self.git("tag", "v0.1.0")
        parent = self.git("rev-parse", "HEAD")
        self.commit("b.txt", "Second")
        self.git("tag", "v0.2.0")
        releases = [
            release("v0.1.0", draft=True),
            release("v0.1.5", draft=True),
        ]
        meta = self.collect("v0.2.0", releases)
        self.assertIsNone(meta["previous_tag"])
        self.assertEqual(meta["compare_url"], f"https://github.com/example/flightlog/compare/{parent}...v0.2.0")
        self.assertEqual(meta["commit_subjects"], ["Second"])
        self.assertIn("b.txt", meta["diffstat"])
        self.assertNotIn("a.txt", meta["diffstat"])


class CommandLineTests(unittest.TestCase):
    def test_render_reads_key_from_environment_only(self):
        with tempfile.TemporaryDirectory() as tmp:
            meta_path = pathlib.Path(tmp, "meta.json")
            out_path = pathlib.Path(tmp, "body.md")
            meta_path.write_text(json.dumps(metadata()))
            calls = []

            def fake_transport(url, headers, body, timeout):
                calls.append(headers)
                return chat_response("Flight export was added.")

            stderr = io.StringIO()
            with mock.patch.object(notes, "urllib_transport", fake_transport), \
                    mock.patch.dict(os.environ, {"DEEPSEEK_API_KEY": TEST_KEY}), \
                    contextlib.redirect_stderr(stderr):
                self.assertEqual(
                    notes.main(["render", "--metadata", str(meta_path), "--output", str(out_path)]), 0
                )
            body = out_path.read_text()
            self.assertEqual(len(calls), 1)
            self.assertIn("## Summary\n\nFlight export was added.\n", body)
            self.assertNotIn(TEST_KEY, body + stderr.getvalue() + meta_path.read_text())

    def test_render_without_key_makes_no_network_request(self):
        with tempfile.TemporaryDirectory() as tmp:
            meta_path = pathlib.Path(tmp, "meta.json")
            out_path = pathlib.Path(tmp, "body.md")
            meta_path.write_text(json.dumps(metadata()))
            env = {k: v for k, v in os.environ.items() if k != "DEEPSEEK_API_KEY"}
            with mock.patch.dict(os.environ, env, clear=True), \
                    mock.patch.object(notes.urllib.request, "urlopen") as urlopen, \
                    contextlib.redirect_stderr(io.StringIO()):
                self.assertEqual(
                    notes.main(["render", "--metadata", str(meta_path), "--output", str(out_path)]), 0
                )
            urlopen.assert_not_called()
            self.assertIn("- Add flight export", out_path.read_text())

    def test_classify_prints_github_output_lines(self):
        stdout = io.StringIO()
        with contextlib.redirect_stdout(stdout):
            notes.main([
                "classify", "--event", "push", "--ref", "refs/tags/v0.1.1-rc.1",
                "--default-branch", "main", "--sha", "abcdef0123456", "--owner", "Owner",
            ])
        lines = dict(line.split("=", 1) for line in stdout.getvalue().splitlines())
        self.assertEqual(lines["kind"], "prerelease")
        self.assertEqual(lines["backend_tags"], "ghcr.io/owner/flightlog-backend:v0.1.1-rc.1")


WORKFLOW = HERE.parent / ".github" / "workflows" / "release.yml"
EXPRESSION = re.compile(r"\$\{\{(.*?)\}\}")
CONTEXT_PATH = re.compile(r"[A-Za-z_][A-Za-z0-9_.-]*")
RUN_KEY = re.compile(r"^(\s*(?:-\s+)?)run:(.*)$")


def run_script_lines(lines):
    """Yield (line number, text) for each line of every run: value in a workflow."""
    index = 0
    while index < len(lines):
        match = RUN_KEY.match(lines[index])
        index += 1
        if not match:
            continue
        rest = match.group(2).strip()
        if rest and rest[0] not in "|>":
            yield index, rest
            continue
        indent = len(match.group(1))
        while index < len(lines) and (
            not lines[index].strip() or len(lines[index]) - len(lines[index].lstrip()) > indent
        ):
            yield index + 1, lines[index]
            index += 1


def invalid_expressions(lines):
    """Return the lines with a GitHub expression that is not a simple context path."""
    problems = []
    for number, line in enumerate(lines, 1):
        spans = EXPRESSION.findall(line)
        if line.count("${{") != len(spans) or any(not CONTEXT_PATH.fullmatch(s.strip()) for s in spans):
            problems.append((number, line.strip()))
    return problems


class WorkflowExpressionTests(unittest.TestCase):
    """GitHub evaluates every ${{ }} in the workflow, including run: scripts, before any job starts."""

    def setUp(self):
        self.lines = WORKFLOW.read_text(encoding="utf-8").splitlines()

    def test_every_expression_is_a_simple_context_path(self):
        self.assertGreater(sum(line.count("${{") for line in self.lines), 0)
        self.assertEqual(invalid_expressions(self.lines), [])

    def test_no_run_script_contains_an_expression(self):
        script = list(run_script_lines(self.lines))
        text = "\n".join(line for _, line in script)
        self.assertIn("ruby - <<", text)
        self.assertIn("gh release create", text)
        self.assertEqual([(n, line.strip()) for n, line in script if "${{" in line], [])

    def test_checks_detect_invalid_and_embedded_expressions(self):
        bad = [
            "      - run: |",
            "          check(tags == \"${{ needs.plan.outputs.#{app}_tags }}\")",
            "        env:",
            "          TAGS: ${{ needs.plan.outputs.backend_tags }}",
        ]
        self.assertEqual([n for n, _ in invalid_expressions(bad)], [2])
        self.assertEqual([n for n, line in run_script_lines(bad) if "${{" in line], [2])


class WorkflowPolicyTests(unittest.TestCase):
    """Run the workflow's policy check against valid and deliberately broken files."""

    def setUp(self):
        self.workflow = WORKFLOW.read_text(encoding="utf-8")
        lines = self.workflow.splitlines()
        start = next(i for i, line in enumerate(lines) if line.strip() == "ruby - <<'RUBY'")
        end = next(i for i in range(start + 1, len(lines)) if lines[i].strip() == "RUBY")
        self.policy = textwrap.dedent("\n".join(lines[start + 1 : end]))

    def run_policy(self, workflow):
        with tempfile.TemporaryDirectory() as directory:
            path = pathlib.Path(directory) / "release.yml"
            path.write_text(workflow, encoding="utf-8")
            env = os.environ.copy()
            env["WORKFLOW_PATH"] = str(path)
            return subprocess.run(
                ["ruby", "-"],
                input=self.policy,
                cwd=HERE.parent,
                env=env,
                capture_output=True,
                text=True,
                check=False,
            )

    def assert_mutation_fails(self, old, new, message):
        self.assertIn(old, self.workflow)
        mutated = self.workflow.replace(old, new, 1)
        result = self.run_policy(mutated)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn(f"FAIL: {message}", result.stderr)

    def test_policy_accepts_native_digest_builds_and_manifest_merges(self):
        self.assertIn("/git/ref/tags/", self.workflow)
        self.assertIn("/git/tags/", self.workflow)
        result = self.run_policy(self.workflow)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("OK: workflow and Dependabot policy", result.stdout)

    def test_policy_rejects_arm64_on_an_amd64_runner(self):
        self.assert_mutation_fails(
            "runner: ubuntu-24.04-arm",
            "runner: ubuntu-24.04",
            "build-backend must build each platform on its native runner",
        )

    def test_policy_rejects_a_missing_platform(self):
        self.assert_mutation_fails(
            "platform: linux/arm64",
            "platform: linux/s390x",
            "build-backend must build each platform on its native runner",
        )

    def test_policy_rejects_tags_on_a_platform_build(self):
        output = (
            "          outputs: type=image,name=${{ needs.plan.outputs.backend_image }},"
            "push-by-digest=true,name-canonical=true,push=true"
        )
        self.assert_mutation_fails(
            output,
            output + "\n          tags: ghcr.io/example/flightlog-backend:unexpected",
            "build-backend must not apply tags",
        )

    def test_policy_rejects_release_without_both_merge_jobs(self):
        self.assert_mutation_fails(
            "needs: [plan, publish-backend, publish-frontend]",
            "needs: [plan, publish-frontend]",
            "release must wait for both image jobs",
        )

    def test_compose_image_selection_script_runs(self):
        lines = self.workflow.splitlines()
        start = next(
            i for i, line in enumerate(lines)
            if 'python3 - "$workdir/defaults.json"' in line
        )
        end = next(i for i in range(start + 1, len(lines)) if lines[i].strip() == "PY")
        script = textwrap.dedent("\n".join(lines[start + 1 : end]))
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            paths = [root / "defaults.json", root / "overrides.json"]
            for path, prefix, tag in [
                (paths[0], "", "local"),
                (paths[1], "ghcr.io/example-owner/", "v0.0.0-check"),
            ]:
                services = {"database": {"image": "postgres:19-alpine"}}
                for app in ("backend", "frontend"):
                    services[app] = {
                        "image": f"{prefix}flightlog-{app}:{tag}",
                        "build": {"context": str(root), "dockerfile": f"{app}/Dockerfile"},
                    }
                path.write_text(json.dumps({"services": services}), encoding="utf-8")
            result = subprocess.run(
                [sys.executable, "-", *(str(path) for path in paths), str(root)],
                input=script,
                capture_output=True,
                text=True,
                check=False,
            )
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertIn("OK: Compose defaults", result.stdout)

    def test_policy_rejects_existing_release_without_both_suppressions(self):
        self.assert_mutation_fails(
            "            PUBLISH=false\n            RELEASE=false",
            "            PUBLISH=true\n            RELEASE=true",
            "an existing release must suppress both publishing and release creation",
        )

    def test_policy_rejects_changing_an_existing_release(self):
        self.assert_mutation_fails(
            '          gh release create "$TAG" "${args[@]}"',
            '          gh release edit "$TAG" --notes-file "$RUNNER_TEMP/release-body.md"',
            "an existing release must never be changed",
        )

    def test_policy_rejects_release_records_without_pagination(self):
        self.assert_mutation_fails(
            'if ! gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/releases?per_page=100"',
            'if ! gh api --slurp "repos/$GITHUB_REPOSITORY/releases?per_page=100"',
            "release must fetch every page of GitHub Release records",
        )

    def test_policy_rejects_release_records_without_slurp(self):
        self.assert_mutation_fails(
            'if ! gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/releases?per_page=100"',
            'if ! gh api --paginate "repos/$GITHUB_REPOSITORY/releases?per_page=100"',
            "release must fetch every page of GitHub Release records",
        )

    def test_policy_rejects_release_records_with_reordered_options(self):
        self.assert_mutation_fails(
            'if ! gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/releases?per_page=100"',
            'if ! gh api --slurp --paginate "repos/$GITHUB_REPOSITORY/releases?per_page=100"',
            "release must fetch every page of GitHub Release records",
        )

    def test_policy_rejects_release_records_filtering_drafts_or_using_jq(self):
        self.assert_mutation_fails(
            'if ! gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/releases?per_page=100"',
            'if ! gh api --paginate --slurp --jq "map(select(.draft == false))" '
            '"repos/$GITHUB_REPOSITORY/releases?per_page=100"',
            "release must fetch every page of GitHub Release records",
        )

    def test_policy_rejects_release_records_piped_through_jq(self):
        self.assert_mutation_fails(
            'if ! gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/releases?per_page=100" \\\n',
            'if ! gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/releases?per_page=100" | jq \'.\' \\\n',
            "release must fetch every page of GitHub Release records",
        )

    def test_policy_rejects_release_records_outside_a_run_local_file(self):
        self.assert_mutation_fails(
            'python3 - "$pages" "$RUNNER_TEMP/github-releases.json" <<\'PY\'',
            'python3 - "$pages" "/tmp/github-releases.json" <<\'PY\'',
            "release must write GitHub Release records to a run-local file",
        )

    def test_policy_rejects_release_records_without_a_clear_failure(self):
        self.assert_mutation_fails(
            "            echo \"::error::Could not list GitHub Releases; "
            "refusing to select a previous release from local tags.\"\n"
            "            exit 1",
            "            echo \"::warning::Could not list GitHub Releases.\"\n"
            "            :",
            "release must fail clearly without a tag fallback when listing releases fails",
        )

    def test_policy_rejects_previous_selection_without_release_records(self):
        self.assert_mutation_fails(
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")',
            '          previous=$(python3 scripts/generate_release_notes.py previous --tag "$TAG")',
            "release previous selection must use the GitHub Release records file",
        )

    def test_policy_rejects_collection_without_release_records(self):
        self.assert_mutation_fails(
            '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n',
            "",
            "release collection must use the GitHub Release records file",
        )

    def test_policy_rejects_previous_selection_from_local_tags(self):
        self.assert_mutation_fails(
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")',
            "          previous=$(git tag --list 'v*' | tail -n 1)",
            "release must not select the previous release from local tags",
        )

    def test_policy_rejects_local_tag_fallbacks_with_git_options(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        for command in [
            "git -C . tag --list 'v*' | tail -n 1",
            "git --no-pager tag --list 'v*' | tail -n 1",
            "git for-each-ref --format='%(refname:short)' refs/tags | tail -n 1",
            "/usr/bin/git tag --list 'v*' | tail -n 1",
        ]:
            with self.subTest(command=command):
                self.assert_mutation_fails(
                    previous_line,
                    previous_line
                    + f'\n          if [ -z "$previous" ]; then previous=({command}); fi',
                    "release must not select the previous release from local tags",
                )

    def test_policy_rejects_local_tag_fallbacks_with_quoted_or_indirect_git(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        mutations = [
            'if [ -z "$previous" ]; then previous=$("git" tag --list \'v*\' | tail -n 1); fi',
            "if [ -z \"$previous\" ]; then previous=$('git' tag --list 'v*' | tail -n 1); fi",
            "if [ -z \"$previous\" ]; then previous=$(git\\\n"
            "            tag --list 'v*' | tail -n 1); fi",
            'if [ -z "$previous" ]; then command=git; '
            "previous=$($command tag --list 'v*' | tail -n 1); fi",
        ]
        for mutation in mutations:
            with self.subTest(mutation=mutation):
                self.assert_mutation_fails(
                    previous_line,
                    previous_line + "\n          " + mutation,
                    "release must not select the previous release from local tags",
                )

    def test_policy_rejects_local_tag_fallbacks_with_split_git_command_names(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        for command in [
            'g"i"t tag --list \'v*\' | tail -n 1',
            "g\\it tag --list 'v*' | tail -n 1",
            "g''it tag --list 'v*' | tail -n 1",
            "$'g'it tag --list 'v*' | tail -n 1",
        ]:
            with self.subTest(command=command):
                self.assert_mutation_fails(
                    previous_line,
                    previous_line
                    + f'\n          if [ -z "$previous" ]; then previous=({command}); fi',
                    "release must not select the previous release from local tags",
                )

    def test_policy_rejects_release_records_written_outside_a_run_local_file(self):
        self.assert_mutation_fails(
            'with open(sys.argv[2], "w", encoding="utf-8") as handle:',
            'with open("/tmp/github-releases.json", "w", encoding="utf-8") as handle:',
            "release must write GitHub Release records to a run-local file",
        )

    def test_policy_rejects_duplicate_release_records_for_previous_selection(self):
        self.assert_mutation_fails(
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")',
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json" '
            '--releases-file "$RUNNER_TEMP/other.json")',
            "release previous selection must use the GitHub Release records file",
        )

    def test_policy_rejects_overridden_release_records_for_previous_selection(self):
        self.assert_mutation_fails(
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")',
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/other.json")',
            "release previous selection must use the GitHub Release records file",
        )

    def test_policy_rejects_duplicate_release_records_for_collection(self):
        self.assert_mutation_fails(
            '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n',
            '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n'
            '            --releases-file "$RUNNER_TEMP/other.json" \\\n',
            "release collection must use the GitHub Release records file",
        )

    def test_policy_rejects_overridden_release_records_for_collection(self):
        self.assert_mutation_fails(
            '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n',
            '            --releases-file "$RUNNER_TEMP/other.json" \\\n',
            "release collection must use the GitHub Release records file",
        )

    def test_policy_rejects_additional_release_records_options_for_previous_selection(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        for extra in [
            ' --releases-f "$RUNNER_TEMP/other.json"',
            ' --releases-f="$RUNNER_TEMP/other.json"',
            ' --releases-file="$RUNNER_TEMP/other.json"',
            ' --r "$RUNNER_TEMP/other.json"',
        ]:
            with self.subTest(extra=extra):
                self.assert_mutation_fails(
                    previous_line,
                    previous_line[:-1] + extra + ")",
                    "release previous selection must use the GitHub Release records file",
                )

    def test_policy_rejects_abbreviated_or_equals_release_records_option_for_previous_selection(self):
        for replacement in [
            '--releases-f "$RUNNER_TEMP/github-releases.json"',
            '--releases-file="$RUNNER_TEMP/github-releases.json"',
            '--releases-f="$RUNNER_TEMP/github-releases.json"',
        ]:
            with self.subTest(replacement=replacement):
                self.assert_mutation_fails(
                    '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")',
                    f'--tag "$TAG" {replacement})',
                    "release previous selection must use the GitHub Release records file",
                )

    def test_policy_rejects_second_previous_selection_invocation(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        for second in [
            'previous --tag "$TAG" --releases-file "$RUNNER_TEMP/other.json"',
            'previous --tag "$TAG" --releases-f "$RUNNER_TEMP/other.json"',
        ]:
            with self.subTest(second=second):
                self.assert_mutation_fails(
                    previous_line,
                    previous_line
                    + '\n          if [ -z "$previous" ]; then previous=$(python3 '
                    "scripts/generate_release_notes.py "
                    f"{second}); fi",
                    "release previous selection must use the GitHub Release records file",
                )

    def test_policy_rejects_second_previous_selection_invocations_with_shell_spellings(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        mutations = [
            'previous=$(python3 scripts/generate_release_notes.py "previous" '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/other.json")',
            'previous=$(python3 "scripts/generate_release_notes.py" previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/other.json")',
            'previous=$(python3 scripts//generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/other.json")',
            'previous=$(python3 scripts/generate_release_notes.py \\\n'
            '            previous --tag "$TAG" --releases-file "$RUNNER_TEMP/other.json")',
        ]
        for mutation in mutations:
            with self.subTest(mutation=mutation):
                self.assert_mutation_fails(
                    previous_line,
                    previous_line + "\n          " + mutation,
                    "release previous selection must use the GitHub Release records file",
                )

    def test_policy_rejects_second_previous_selection_invocation_with_glob_path(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        second = (
            'previous=$(python3 scripts/generate_release_notes.p? previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/other.json")'
        )
        self.assert_mutation_fails(
            previous_line,
            previous_line + "\n          " + second,
            "release helper invocations must use the expected script path",
        )

    def test_policy_rejects_second_previous_selection_invocation_with_module_path(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        second = (
            'previous=$(python3 -m scripts.generate_release_notes previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/other.json")'
        )
        self.assert_mutation_fails(
            previous_line,
            previous_line + "\n          " + second,
            "release helper invocations must use the expected script path",
        )

    def test_policy_rejects_second_collection_invocation_with_quoted_subcommand(self):
        collect_echo = '          args=(-f "tag_name=$TAG")'
        mutation = (
            '          python3 scripts/generate_release_notes.py "collect" '
            '--tag "$TAG" --repository "$GITHUB_REPOSITORY" '
            '--server-url "$GITHUB_SERVER_URL" '
            '--releases-file "$RUNNER_TEMP/other.json" '
            '--github-notes-file "$RUNNER_TEMP/github-notes.md" '
            '--migration-notes-file "$RUNNER_TEMP/migration-notes.md" '
            '--backend-ref "$BACKEND_REF" --backend-digest "$BACKEND_DIGEST" '
            '--frontend-ref "$FRONTEND_REF" --frontend-digest "$FRONTEND_DIGEST" '
            '--output "$RUNNER_TEMP/release-metadata.json"\n'
            + collect_echo
        )
        self.assert_mutation_fails(
            collect_echo,
            mutation,
            "release collection must use the GitHub Release records file",
        )

    def test_policy_rejects_second_collection_invocations_with_shell_spellings(self):
        collect_echo = '          args=(-f "tag_name=$TAG")'
        options = (
            '--tag "$TAG" --repository "$GITHUB_REPOSITORY" '
            '--server-url "$GITHUB_SERVER_URL" '
            '--releases-file "$RUNNER_TEMP/other.json" '
            '--github-notes-file "$RUNNER_TEMP/github-notes.md" '
            '--migration-notes-file "$RUNNER_TEMP/migration-notes.md" '
            '--backend-ref "$BACKEND_REF" --backend-digest "$BACKEND_DIGEST" '
            '--frontend-ref "$FRONTEND_REF" --frontend-digest "$FRONTEND_DIGEST" '
            '--output "$RUNNER_TEMP/release-metadata.json"\n'
        )
        for prefix in [
            'python3 "scripts/generate_release_notes.py" collect ',
            'python3 scripts//generate_release_notes.py collect ',
            'python3 scripts/generate_release_notes.py \\\n            collect ',
        ]:
            with self.subTest(prefix=prefix):
                self.assert_mutation_fails(
                    collect_echo,
                    '          ' + prefix + options + collect_echo,
                    "release collection must use the GitHub Release records file",
                )

    def test_policy_rejects_second_collection_invocation_with_glob_path(self):
        collect_echo = '          args=(-f "tag_name=$TAG")'
        mutation = (
            '          python3 scripts/generate_release_notes.p? collect '
            '--tag "$TAG" --repository "$GITHUB_REPOSITORY" '
            '--server-url "$GITHUB_SERVER_URL" '
            '--releases-file "$RUNNER_TEMP/other.json" '
            '--github-notes-file "$RUNNER_TEMP/github-notes.md" '
            '--migration-notes-file "$RUNNER_TEMP/migration-notes.md" '
            '--backend-ref "$BACKEND_REF" --backend-digest "$BACKEND_DIGEST" '
            '--frontend-ref "$FRONTEND_REF" --frontend-digest "$FRONTEND_DIGEST" '
            '--output "$RUNNER_TEMP/release-metadata.json"\n'
            + collect_echo
        )
        self.assert_mutation_fails(
            collect_echo,
            mutation,
            "release helper invocations must use the expected script path",
        )

    def test_policy_rejects_second_collection_invocation_with_module_path(self):
        collect_echo = '          args=(-f "tag_name=$TAG")'
        mutation = (
            '          python3 -m scripts.generate_release_notes collect '
            '--tag "$TAG" --repository "$GITHUB_REPOSITORY" '
            '--server-url "$GITHUB_SERVER_URL" '
            '--releases-file "$RUNNER_TEMP/other.json" '
            '--github-notes-file "$RUNNER_TEMP/github-notes.md" '
            '--migration-notes-file "$RUNNER_TEMP/migration-notes.md" '
            '--backend-ref "$BACKEND_REF" --backend-digest "$BACKEND_DIGEST" '
            '--frontend-ref "$FRONTEND_REF" --frontend-digest "$FRONTEND_DIGEST" '
            '--output "$RUNNER_TEMP/release-metadata.json"\n'
            + collect_echo
        )
        self.assert_mutation_fails(
            collect_echo,
            mutation,
            "release helper invocations must use the expected script path",
        )

    def test_policy_rejects_previous_arguments_hidden_behind_redirects_substitutions_or_quotes(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        for variant in [
            ' </dev/null --releases-f "$RUNNER_TEMP/other.json"',
            ' 2>/dev/null --releases-f "$RUNNER_TEMP/other.json"',
            ' `true` --releases-f "$RUNNER_TEMP/other.json"',
            ' "a;b" --releases-f "$RUNNER_TEMP/other.json"',
        ]:
            with self.subTest(variant=variant):
                self.assert_mutation_fails(
                    previous_line,
                    previous_line[:-1] + variant + ")",
                    "release previous selection must use the GitHub Release records file",
                )

    def test_policy_rejects_collection_arguments_hidden_behind_redirects_substitutions_or_quotes(self):
        releases_line = '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n'
        for variant in [
            '            </dev/null --releases-f "$RUNNER_TEMP/other.json" \\\n',
            '            2>/dev/null --releases-f "$RUNNER_TEMP/other.json" \\\n',
            '            `true` --releases-f "$RUNNER_TEMP/other.json" \\\n',
            '            "a;b" --releases-f "$RUNNER_TEMP/other.json" \\\n',
        ]:
            with self.subTest(variant=variant):
                self.assert_mutation_fails(
                    releases_line,
                    releases_line + variant,
                    "release collection must use the GitHub Release records file",
                )

    def test_policy_rejects_variable_expanded_release_records_for_previous_selection(self):
        previous_line = (
            '          previous=$(python3 scripts/generate_release_notes.py previous '
            '--tag "$TAG" --releases-file "$RUNNER_TEMP/github-releases.json")'
        )
        self.assert_mutation_fails(
            previous_line,
            '          opt=--releases-f\n'
            + previous_line[:-1]
            + ' $opt "$RUNNER_TEMP/other.json")',
            "release previous selection must use the GitHub Release records file",
        )

    def test_policy_rejects_variable_expanded_release_records_for_collection(self):
        old = (
            '          python3 scripts/generate_release_notes.py collect \\\n'
            '            --tag "$TAG" --repository "$GITHUB_REPOSITORY" '
            '--server-url "$GITHUB_SERVER_URL" \\\n'
            '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n'
        )
        new = (
            '          opt=--releases-f\n'
            '          python3 scripts/generate_release_notes.py collect \\\n'
            '            --tag "$TAG" --repository "$GITHUB_REPOSITORY" '
            '--server-url "$GITHUB_SERVER_URL" \\\n'
            '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n'
            '            $opt "$RUNNER_TEMP/other.json" \\\n'
        )
        self.assert_mutation_fails(
            old,
            new,
            "release collection must use the GitHub Release records file",
        )

    def test_policy_rejects_additional_release_records_options_for_collection(self):
        releases_line = '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n'
        for extra in [
            '            --releases-f "$RUNNER_TEMP/other.json" \\\n',
            '            --releases-f="$RUNNER_TEMP/other.json" \\\n',
            '            --releases-file="$RUNNER_TEMP/other.json" \\\n',
            '            --r "$RUNNER_TEMP/other.json" \\\n',
        ]:
            with self.subTest(extra=extra):
                self.assert_mutation_fails(
                    releases_line,
                    releases_line + extra,
                    "release collection must use the GitHub Release records file",
                )

    def test_policy_rejects_abbreviated_or_equals_release_records_option_for_collection(self):
        releases_line = '            --releases-file "$RUNNER_TEMP/github-releases.json" \\\n'
        for replacement in [
            '            --releases-f "$RUNNER_TEMP/github-releases.json" \\\n',
            '            --releases-file="$RUNNER_TEMP/github-releases.json" \\\n',
            '            --releases-f="$RUNNER_TEMP/github-releases.json" \\\n',
        ]:
            with self.subTest(replacement=replacement):
                self.assert_mutation_fails(
                    releases_line,
                    replacement,
                    "release collection must use the GitHub Release records file",
                )

    def test_policy_rejects_generated_notes_without_previous_tag_name(self):
        self.assert_mutation_fails(
            '            args+=(-f "previous_tag_name=$previous")',
            "            :",
            "release must pass the selected previous tag to the generated-notes request",
        )

    def test_policy_rejects_generated_notes_without_non_empty_previous_tag_guard(self):
        self.assert_mutation_fails(
            '          if [ -n "$previous" ]; then\n'
            '            args+=(-f "previous_tag_name=$previous")\n'
            '          fi',
            '          args+=(-f "previous_tag_name=$previous")',
            "release must pass the selected previous tag to the generated-notes request",
        )


if __name__ == "__main__":
    unittest.main(verbosity=1)
