#!/usr/bin/env python3
"""Release helper for the FlightLog GitHub Actions workflow (standard library only).

Subcommands:
  classify  Decide from the Git event and ref whether to publish images and tags.
  previous  Print the previous version tag for a release tag, or nothing.
  collect   Write bounded, structured release metadata for one version tag.
  render    Write the Markdown release body from that metadata.

The optional DeepSeek API key is read only from the DEEPSEEK_API_KEY environment
variable. It is never accepted as an argument, stored in metadata, or logged.
"""

import argparse
import json
import os
import re
import subprocess
import sys
import urllib.request

STABLE_TAG = re.compile(r"^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$")
_PRERELEASE_ID = r"(?:0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*)"
PRERELEASE_TAG = re.compile(
    r"^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)"
    rf"-({_PRERELEASE_ID}(?:\.{_PRERELEASE_ID})*)$"
)
DIGEST = re.compile(r"^sha256:[0-9a-f]{64}$")
IMAGE_NAMES = ("flightlog-backend", "flightlog-frontend")

MAX_SUBJECTS = 50
MAX_SUBJECT_CHARS = 200
MAX_DIFFSTAT_BYTES = 8 * 1024
MAX_NOTES_BYTES = 16 * 1024
MAX_REQUEST_BYTES = 32 * 1024
MAX_MIGRATION_BYTES = 8 * 1024
MAX_SUMMARY_CHARS = 4000

DEEPSEEK_URL = "https://api.deepseek.com/chat/completions"
DEEPSEEK_MODEL = "deepseek-chat"
DEEPSEEK_TIMEOUT_SECONDS = 30

SYSTEM_PROMPT = (
    "You write the summary section of a software release note for FlightLog users. "
    "Use only the facts in the supplied tag, commit subjects, diffstat and GitHub notes. "
    "Do not invent features, fixes, numbers, people or links, and do not speculate. "
    "Write two to five short factual sentences or bullet points in plain Markdown, "
    "without headings, code blocks or links. If the input says little, say little."
)

VERIFICATION = (
    "Backend tests and Checkstyle passed.",
    "Frontend typecheck, tests and production build passed.",
    "Local Compose backend and frontend image builds passed.",
    "Backend and frontend images were built and published for linux/amd64 and linux/arm64.",
)


def log(message):
    """Write a fixed diagnostic line. Callers never pass keys, headers or response data."""
    print(f"release-notes: {message}", file=sys.stderr)


# ---------- ref classification ----------


def version_kind(tag):
    if STABLE_TAG.match(tag):
        return "stable"
    if PRERELEASE_TAG.match(tag):
        return "prerelease"
    return None


def classify(event, ref, default_branch, sha, owner):
    owner = owner.lower()
    short = sha[:7]
    result = {
        "publish": "false",
        "release": "false",
        "kind": "none",
        "version": "",
        "owner": owner,
        "backend_tags": "",
        "frontend_tags": "",
        "backend_ref": "",
        "frontend_ref": "",
    }
    if event != "push":
        return result
    if ref == f"refs/heads/{default_branch}":
        if not re.match(r"^[0-9a-f]{7,}$", sha):
            raise ValueError("commit SHA must be hexadecimal")
        tags = ["edge", f"sha-{short}"]
        primary = f"sha-{short}"
        result.update(kind="edge", publish="true")
    elif ref.startswith("refs/tags/") and version_kind(ref[len("refs/tags/"):]):
        version = ref[len("refs/tags/"):]
        kind = version_kind(version)
        tags = [version] + (["latest"] if kind == "stable" else [])
        primary = version
        result.update(kind=kind, publish="true", release="true", version=version)
    else:
        return result
    for name in IMAGE_NAMES:
        image = f"ghcr.io/{owner}/{name}"
        key = name.split("-")[1]
        result[f"{key}_tags"] = ",".join(f"{image}:{tag}" for tag in tags)
        result[f"{key}_ref"] = f"{image}:{primary}"
    return result


# ---------- bounds and normalization ----------


def truncate_bytes(text, limit):
    data = text.encode("utf-8")
    if len(data) <= limit:
        return text
    return data[:limit].decode("utf-8", errors="ignore")


def bound_subjects(subjects):
    bounded = []
    for subject in subjects[:MAX_SUBJECTS]:
        line = " ".join(str(subject).split())
        if line:
            bounded.append(line[:MAX_SUBJECT_CHARS])
    return bounded


def normalize(text):
    lines = [line.rstrip() for line in text.replace("\r\n", "\n").replace("\r", "\n").split("\n")]
    out = []
    for line in lines:
        if line == "" and (not out or out[-1] == ""):
            continue
        out.append(line)
    while out and out[-1] == "":
        out.pop()
    return "\n".join(out)


def demote_headings(text):
    """Keep embedded text below the fixed level-two release sections."""
    return re.sub(r"(?m)^ {0,3}#{1,6}[ \t]+(.*?)[ \t#]*$", r"#### \1", text)


# ---------- optional DeepSeek summary ----------


def build_request(metadata):
    """Return the bounded JSON request body, or None when it cannot fit the cap."""
    subjects = bound_subjects(metadata.get("commit_subjects", []))
    diffstat = truncate_bytes(metadata.get("diffstat", ""), MAX_DIFFSTAT_BYTES)
    notes = truncate_bytes(metadata.get("github_notes", ""), MAX_NOTES_BYTES)
    for _ in range(64):
        facts = {
            "tag": metadata["tag"],
            "commit_subjects": subjects,
            "diffstat": diffstat,
            "github_notes": notes,
        }
        body = {
            "model": DEEPSEEK_MODEL,
            "messages": [
                {"role": "system", "content": SYSTEM_PROMPT},
                {"role": "user", "content": json.dumps(facts, ensure_ascii=False)},
            ],
            "temperature": 0.2,
            "max_tokens": 600,
            "stream": False,
        }
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        if len(data) <= MAX_REQUEST_BYTES:
            return data
        over = len(data) - MAX_REQUEST_BYTES
        if notes:
            notes = truncate_bytes(notes, max(0, len(notes.encode("utf-8")) - over - 64))
        elif diffstat:
            diffstat = truncate_bytes(diffstat, max(0, len(diffstat.encode("utf-8")) - over - 64))
        elif subjects:
            subjects = subjects[:-1]
        else:
            return None
    return None


def urllib_transport(url, headers, body, timeout):
    request = urllib.request.Request(url, data=body, headers=headers, method="POST")
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return response.read(256 * 1024)


def usable_summary(raw):
    try:
        content = json.loads(raw)["choices"][0]["message"]["content"]
    except (ValueError, KeyError, IndexError, TypeError):
        return None
    if not isinstance(content, str):
        return None
    content = normalize(content)
    if not content or len(content) > MAX_SUMMARY_CHARS or "```" in content:
        return None
    return demote_headings(content)


def deepseek_summary(metadata, api_key, transport):
    if not api_key:
        log("DEEPSEEK_API_KEY is not set; using fallback notes")
        return None
    body = build_request(metadata)
    if body is None:
        log("release metadata does not fit the request cap; using fallback notes")
        return None
    headers = {
        "Content-Type": "application/json",
        "Authorization": "Bearer " + api_key,
    }
    try:
        raw = transport(DEEPSEEK_URL, headers, body, DEEPSEEK_TIMEOUT_SECONDS)
    except Exception:  # noqa: BLE001 - details may contain request data; never log them.
        log("DeepSeek request failed; using fallback notes")
        return None
    summary = usable_summary(raw)
    if summary is None:
        log("DeepSeek response was unusable; using fallback notes")
    return summary


def fallback_summary(metadata):
    notes = normalize(truncate_bytes(metadata.get("github_notes", ""), MAX_NOTES_BYTES))
    if notes:
        return demote_headings(notes)
    subjects = bound_subjects(metadata.get("commit_subjects", []))
    diffstat = normalize(truncate_bytes(metadata.get("diffstat", ""), MAX_DIFFSTAT_BYTES))
    count = len(subjects)
    text = f"This release contains {count} commit{'' if count == 1 else 's'}."
    if diffstat:
        text += f" Diffstat: {diffstat.splitlines()[-1].strip()}."
    return text


# ---------- release body ----------


def validate_metadata(metadata):
    tag = metadata.get("tag", "")
    if not version_kind(tag):
        raise ValueError("metadata tag is not a release version tag")
    images = metadata.get("images")
    if not isinstance(images, list) or len(images) != 2:
        raise ValueError("metadata must list the backend and frontend images")
    for image, name in zip(images, IMAGE_NAMES):
        ref = image.get("ref", "")
        if not re.match(rf"^ghcr\.io/[a-z0-9][a-z0-9-]*/{name}:{re.escape(tag)}$", ref):
            raise ValueError(f"invalid {name} image ref")
        if not DIGEST.match(image.get("digest", "")):
            raise ValueError(f"invalid {name} image digest")
    if not str(metadata.get("compare_url", "")).startswith("https://"):
        raise ValueError("metadata compare_url must be an https URL")


def render(metadata, api_key=None, transport=None):
    validate_metadata(metadata)
    transport = transport or urllib_transport
    summary = deepseek_summary(metadata, api_key, transport) or fallback_summary(metadata)
    subjects = bound_subjects(metadata.get("commit_subjects", []))
    changes = "\n".join(f"- {subject}" for subject in subjects) or "- No commit subjects were found."
    diffstat = normalize(truncate_bytes(metadata.get("diffstat", ""), MAX_DIFFSTAT_BYTES))
    if diffstat:
        changes += f"\n\nDiffstat: {diffstat.splitlines()[-1].strip()}"
    migration = normalize(truncate_bytes(metadata.get("migration_notes", ""), MAX_MIGRATION_BYTES))
    migration = demote_headings(migration) if migration else (
        "No upgrade or migration notes were supplied by the release metadata."
    )
    verification = "\n".join(f"- {line}" for line in VERIFICATION)
    labels = ("Backend", "Frontend")
    images = "\n".join(
        f"- {label}: `{image['ref']}` (digest `{image['digest']}`)"
        for label, image in zip(labels, metadata["images"])
    )
    sections = [
        f"# FlightLog {metadata['tag']}",
        f"## Summary\n\n{summary}",
        f"## What's changed\n\n{changes}",
        f"## Upgrade and migration notes\n\n{migration}",
        f"## Verification\n\n{verification}",
        f"## Images\n\n{images}",
        f"## Compare\n\n{metadata['compare_url']}",
    ]
    return normalize("\n\n".join(sections)) + "\n"


# ---------- metadata collection ----------


def git(*args):
    return subprocess.run(
        ["git", *args], check=True, capture_output=True, text=True
    ).stdout


def version_key(tag):
    match = STABLE_TAG.match(tag) or PRERELEASE_TAG.match(tag)
    core = tuple(int(part) for part in match.groups()[:3])
    if STABLE_TAG.match(tag):
        return core + (1, ())
    identifiers = tuple(
        (0, int(part), "") if part.isdigit() else (1, 0, part)
        for part in match.group(4).split(".")
    )
    return core + (0, identifiers)


def published_release_tags(releases):
    tags = []
    for release in releases:
        if not isinstance(release, dict) or release.get("draft"):
            continue
        tag = release.get("tag_name")
        if isinstance(tag, str) and version_kind(tag):
            tags.append(tag)
    return tags


def previous_tag(tag, releases):
    current = version_key(tag)
    older = [t for t in published_release_tags(releases) if t != tag and version_key(t) < current]
    return max(older, key=version_key) if older else None


def collect(tag, repository, server_url, github_notes, images, releases, migration_notes=""):
    if not version_kind(tag):
        raise ValueError("tag is not a release version tag")
    previous = previous_tag(tag, releases)
    if previous:
        base = previous
    else:
        parents = git("rev-list", "--parents", "-n", "1", f"{tag}^{{commit}}").split()
        base = parents[1] if len(parents) > 1 else None
    if base:
        compare_url = f"{server_url}/{repository}/compare/{base}...{tag}"
        span = f"{base}..{tag}"
        subjects = git("log", "--no-merges", f"--max-count={MAX_SUBJECTS}", "--format=%s", span)
        diffstat = git("diff", "--stat", f"{base}...{tag}")
    else:
        compare_url = f"{server_url}/{repository}/commits/{tag}"
        subjects = git("log", "--no-merges", f"--max-count={MAX_SUBJECTS}", "--format=%s", tag)
        diffstat = git("show", "--stat", "--format=", tag)
    return {
        "tag": tag,
        "prerelease": version_kind(tag) == "prerelease",
        "previous_tag": previous,
        "compare_url": compare_url,
        "commit_subjects": bound_subjects(subjects.splitlines()),
        "diffstat": truncate_bytes(diffstat, MAX_DIFFSTAT_BYTES),
        "github_notes": truncate_bytes(github_notes, MAX_NOTES_BYTES),
        "migration_notes": truncate_bytes(migration_notes, MAX_MIGRATION_BYTES),
        "images": images,
    }


# ---------- command line ----------


def read_optional(path):
    if not path:
        return ""
    with open(path, encoding="utf-8") as handle:
        return handle.read()


def read_releases(path):
    with open(path, encoding="utf-8") as handle:
        releases = json.load(handle)
    if not isinstance(releases, list):
        raise ValueError("GitHub release records must be a JSON list")
    return releases


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = parser.add_subparsers(dest="command", required=True)

    p = sub.add_parser("classify")
    p.add_argument("--event", required=True)
    p.add_argument("--ref", required=True)
    p.add_argument("--default-branch", required=True)
    p.add_argument("--sha", required=True)
    p.add_argument("--owner", required=True)

    p = sub.add_parser("previous")
    p.add_argument("--tag", required=True)
    p.add_argument("--releases-file", required=True)

    p = sub.add_parser("collect")
    p.add_argument("--tag", required=True)
    p.add_argument("--repository", required=True)
    p.add_argument("--server-url", required=True)
    p.add_argument("--releases-file", required=True)
    p.add_argument("--github-notes-file")
    p.add_argument("--migration-notes-file")
    for name in ("backend", "frontend"):
        p.add_argument(f"--{name}-ref", required=True)
        p.add_argument(f"--{name}-digest", required=True)
    p.add_argument("--output", required=True)

    p = sub.add_parser("render")
    p.add_argument("--metadata", required=True)
    p.add_argument("--output", required=True)

    args = parser.parse_args(argv)
    if args.command == "classify":
        for key, value in classify(
            args.event, args.ref, args.default_branch, args.sha, args.owner
        ).items():
            print(f"{key}={value}")
    elif args.command == "previous":
        if not version_kind(args.tag):
            raise ValueError("tag is not a release version tag")
        print(previous_tag(args.tag, read_releases(args.releases_file)) or "")
    elif args.command == "collect":
        metadata = collect(
            args.tag,
            args.repository,
            args.server_url,
            read_optional(args.github_notes_file),
            [
                {"ref": args.backend_ref, "digest": args.backend_digest},
                {"ref": args.frontend_ref, "digest": args.frontend_digest},
            ],
            read_releases(args.releases_file),
            read_optional(args.migration_notes_file),
        )
        with open(args.output, "w", encoding="utf-8") as handle:
            json.dump(metadata, handle, indent=2, ensure_ascii=False)
            handle.write("\n")
    else:
        with open(args.metadata, encoding="utf-8") as handle:
            metadata = json.load(handle)
        body = render(metadata, os.environ.get("DEEPSEEK_API_KEY") or None)
        with open(args.output, "w", encoding="utf-8") as handle:
            handle.write(body)
    return 0


if __name__ == "__main__":
    sys.exit(main())
