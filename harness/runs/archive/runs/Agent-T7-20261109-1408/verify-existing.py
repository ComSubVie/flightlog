#!/usr/bin/env python3
"""Read-only archive verification; create new current-run reconstruction evidence."""
import datetime
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import subprocess
import sys

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
RUN = Path(__file__).resolve().parent
START = "4df8cbd3c7e0630640119da27ba535ec6ad5ba5e"
END = "5ce609773f9796b2b348da693c362f76d65b4a06"
PRIOR = ROOT / "harness/runs/Agent-T7-20261109-1312"


def main():
    output = RUN / "migration-reconstructed.json"
    assert not output.exists(), "preserve existing evidence"
    os.chdir(ROOT)
    spec = importlib.util.spec_from_file_location("archive", ROOT / "harness/gates/archive-migration-test.py")
    archive = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(archive)
    commands = []

    def command(*args, expected=0):
        result = subprocess.run(args, capture_output=True, check=False)
        commands.append(dict(argv=list(args), exit_status=result.returncode,
                             stdout=result.stdout.decode(), stderr=result.stderr.decode()))
        assert result.returncode == expected, commands[-1]
        return result.stdout

    def git(*args, expected=0):
        return command("git", *args, expected=expected)

    def blob(path):
        return git("cat-file", "blob", START + ":" + str(path))

    def sha(data):
        return hashlib.sha256(data).hexdigest()

    head = git("rev-parse", "HEAD").decode().strip()
    assert git("branch", "--show-current").decode().strip() == "main"
    assert git("rev-parse", "--verify", END + "^{commit}").decode().strip() == END
    git("merge-base", "--is-ancestor", START, END)
    git("merge-base", "--is-ancestor", END, head)
    reviewed_paths = git("diff", "--name-only", START, END).decode().splitlines()
    evidence_paths = git("diff", "--name-only", END + "^", END).decode().splitlines()
    report_bytes = (PRIOR / "migration.json").read_bytes()
    report = json.loads(report_bytes)
    assert archive.check(ROOT) == archive.verify_report(ROOT, report) == 17
    git("diff", "--exit-code", START, "--", ".gitignore", ":(glob)**/.gitignore")
    assert not git("log", "--format=%H", START + "..HEAD", "--",
                   ".gitignore", ":(glob)**/.gitignore")
    tree = git("ls-tree", "-r", "--name-only", START).decode().splitlines()
    ignores = [p for p in tree if Path(p).name == ".gitignore"]
    policies = []
    for path in ignores:
        original = blob(path)
        assert (ROOT / path).read_bytes() == original
        policies.append(dict(path=path, starting_and_current_sha256=sha(original)))
    excludes = git("config", "--show-origin", "--get-all", "core.excludesfile", expected=1)
    assert not excludes
    exclude_path = Path(git("rev-parse", "--git-path", "info/exclude").decode().strip())
    exclude_bytes = exclude_path.read_bytes()
    assert all(not line.strip() or line.lstrip().startswith("#")
               for line in exclude_bytes.decode().splitlines())
    global_path = Path(os.environ.get("XDG_CONFIG_HOME", str(Path.home() / ".config"))) / "git/ignore"
    assert not global_path.exists(), "unexpected default global ignore input"
    old_fields, old_rows = archive.table(blob(archive.ARCHIVE / "README.md").decode())
    assert old_fields[0] == "Run ID"
    old_by_name = {row[0]: row for row in old_rows}
    assert len(old_rows) == len(old_by_name) == len(report["candidates"]) == 17
    files, folders, selected = [], [], set()
    for candidate, (source, dest) in zip(report["candidates"], report["moves"], strict=True):
        name = candidate["basename"]
        row = old_by_name[name]
        assert row[1:] == [candidate["original"],
                          f"[{'report' if name.startswith('Compliance-') else 'run log'}]({name}/{candidate['evidence']})",
                          candidate["outcome"],
                          f"[lesson](../../lessons/archive/lesson-{name}.md)"]
        assert candidate["source"] == source
        ident, stamp, partition = archive.parse_id(name)
        assert dest == str(archive.ARCHIVE / partition / name)
        assert not (ROOT / source).exists()
        before = report["before"][name]
        expected_paths = {str(Path(source) / suffix) for suffix, digest in before.items()
                          if digest != "directory"}
        tracked = git("ls-tree", "-r", "--name-only", START, "--", source).decode().splitlines()
        assert set(tracked) == expected_paths
        git("check-ignore", "--no-index", "-q", "--", source, expected=1)
        git("check-ignore", "--no-index", "-q", "--", dest, expected=1)
        actual_inventory = archive.inventory(ROOT, Path(dest))
        assert actual_inventory == report["after"][name]
        for suffix, digest in before.items():
            src, dst = Path(source) / suffix, Path(dest) / suffix
            for path in (src, dst):
                for parent in path.parents:
                    policy = parent / ".gitignore"
                    if policy.exists():
                        assert str(policy) in ignores, "new applicable untracked policy"
            git("check-ignore", "--no-index", "-q", "--", str(src), expected=1)
            git("check-ignore", "--no-index", "-q", "--", str(dst), expected=1)
            if digest == "directory":
                continue
            original = blob(src)
            assert sha(original) == digest
            repaired = original
            repairs = [r for r in report["repairs"] if r["document"] == str(dst)]
            for repair in repairs:
                old, new = ("(" + repair["old"] + ")").encode(), ("(" + repair["new"] + ")").encode()
                assert repaired.count(old) == 1
                repaired = repaired.replace(old, new)
            assert (ROOT / dst).read_bytes() == repaired, "change beyond exact target repairs"
            assert sha(repaired) == actual_inventory[suffix]
            git("ls-files", "--error-unmatch", "--", str(dst))
            selected.add(str(src))
            files.append(dict(source=str(src), destination=str(dst),
                              source_tracked_at_start=True, starting_sha256=digest,
                              current_destination_sha256=sha(repaired),
                              exact_link_repairs=repairs, destination_tracked_now=True,
                              source_and_destination_current_no_index_ignore_exit=1))
        folders.append(dict(source=source, destination=dest, partition=partition,
                            identifier=ident, timestamp=stamp, files=len(expected_paths),
                            inventory_preserved=True))
    assert {p for p in tree if p.startswith(str(archive.ARCHIVE) + "/")
            and p != str(archive.ARCHIVE / "README.md")} == selected
    assert len(files) == 92
    lessons = []
    for path, digest in report["lessons_before"].items():
        original = blob(path)
        assert sha(original) == digest == report["lessons_after"][path]
        assert (ROOT / path).read_bytes() == original
        lessons.append(dict(path=path, starting_and_current_sha256=digest, unchanged=True))
    assert len(lessons) == 17
    # Preservation since this fresh run started, including all prior attempts and records.
    git("diff", "--exit-code", "15f94d809e001fbf812bef8a6a6032de40c2e4b7", "--",
        "harness/runs/archive", "harness/lessons", "harness/tickets", "harness/checks",
        "harness/runs/Agent-T7-20261109-1312")
    assert (PRIOR / "migration.json").read_bytes() == report_bytes
    result = dict(
        timing="RECONSTRUCTED POST-MIGRATION, not contemporaneous pre-migration observations",
        recorded_at=datetime.datetime.now().astimezone().isoformat(),
        starting_commit=START, evidence_commit=END, checked_head=head,
        reviewed_diff=START + ".." + END, reviewed_diff_paths=reviewed_paths,
        evidence_commit_paths=evidence_paths, migration_report_sha256=sha(report_bytes),
        summary=dict(folders=17, runs=13, audits=4, starting_tracked_files=92,
                     exact_current_nonignored_tracked_destinations=92, unchanged_lessons=17,
                     exact_record_target_repairs=2, lesson_index_target_repairs=19),
        ignore_policy=dict(
            unchanged_versioned_policies=policies, no_intervening_policy_edits=True,
            current_core_excludesfile="unset", current_info_exclude="comments only",
            current_info_exclude_sha256=sha(exclude_bytes), default_global_ignore_exists=False,
            limitation="Versioned policy equality and source tracking are immutable Git evidence. "
                       "No pre-migration unmanaged config/exclude snapshot exists; current no-index "
                       "checks reconstruct the result under unchanged versioned rules but cannot "
                       "prove historical unmanaged settings. No contemporaneous observation claimed."),
        folders=folders, files=files, lessons=lessons, commands=commands)
    output.write_text(json.dumps(result, indent=2) + "\n")
    print(f"PASS: in-place reconstruction: 17 folders, 92 tracked source blobs/destinations, "
          f"17 unchanged lessons, exact repairs only; {output.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
