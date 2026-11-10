#!/usr/bin/env python3
"""Read-only post-migration checks; writes only a new active-run evidence report."""
import datetime
import hashlib
import json
import os
from pathlib import Path
import subprocess

START = "4df8cbd3c7e0630640119da27ba535ec6ad5ba5e"
RUN = Path("harness/runs/Agent-T7-20261109-1312")


def main():
    root = Path(subprocess.check_output(
        ["git", "rev-parse", "--show-toplevel"], text=True).strip())
    os.chdir(root)
    output = RUN / "migration-tracking-reconstructed.json"
    if output.exists():
        raise SystemExit("refusing to overwrite reconstructed evidence")
    commands = []

    def command(*args, expected=0):
        result = subprocess.run(args, capture_output=True, text=True, check=False)
        record = dict(argv=list(args), exit_status=result.returncode,
                      stdout=result.stdout, stderr=result.stderr)
        commands.append(record)
        assert result.returncode == expected, record
        return result.stdout

    def metadata(path):
        path = Path(path).expanduser()
        if not path.exists():
            return dict(path=str(path), exists=False)
        data = path.read_bytes()
        return dict(path=str(path), exists=True, sha256=hashlib.sha256(data).hexdigest(),
                    mtime=datetime.datetime.fromtimestamp(
                        path.stat().st_mtime).astimezone().isoformat(),
                    content=data.decode())

    report_bytes = (RUN / "migration.json").read_bytes()
    migration = json.loads(report_bytes)
    head = command("git", "rev-parse", "HEAD").strip()
    command("git", "merge-base", "--is-ancestor", START, head)
    starting_paths = command("git", "ls-tree", "-r", "--name-only", START).splitlines()
    starting_ignores = [p for p in starting_paths if Path(p).name == ".gitignore"]
    # All versioned ignore policy must match both HEAD and the working tree.
    command("git", "diff", "--exit-code", START, "HEAD", "--", ".gitignore", ":(glob)**/.gitignore")
    command("git", "diff", "--exit-code", START, "--", ".gitignore", ":(glob)**/.gitignore")
    ignore_policy = []
    for path in starting_ignores:
        original = subprocess.check_output(["git", "show", START + ":" + path])
        assert Path(path).read_bytes() == original
        ignore_policy.append(dict(path=path, starting_and_current_sha256=hashlib.sha256(original).hexdigest()))
    history = command("git", "log", "--format=%H", START + "..HEAD",
                      "--", ".gitignore", ":(glob)**/.gitignore")
    assert history == "", "ignore policy changed and reverted in intervening history"

    # Git's unmanaged ignore inputs cannot be recovered from a historical commit.
    excludes = command("git", "config", "--show-origin", "--get-all", "core.excludesfile", expected=1)
    assert not excludes
    config = command("git", "config", "--show-origin", "--get-regexp",
                     r"^(core\.(ignorecase|excludesfile))$")
    local_exclude = command("git", "rev-parse", "--git-path", "info/exclude").strip()
    default_exclude = Path(os.environ.get("XDG_CONFIG_HOME", str(Path.home() / ".config"))) / "git/ignore"
    unmanaged = [metadata(local_exclude), metadata(default_exclude), metadata(".git/config")]
    assert not unmanaged[1]["exists"], "unexpected default global ignore file"
    assert all(not line.strip() or line.lstrip().startswith("#")
               for line in unmanaged[0]["content"].splitlines()), "active info/exclude pattern"

    files, folders = [], []
    all_sources = set()
    for candidate, (source, destination) in zip(migration["candidates"], migration["moves"], strict=True):
        name = candidate["basename"]
        assert candidate["source"] == source
        before = migration["before"][name]
        expected_sources = {str(Path(source) / suffix) for suffix, digest in before.items()
                            if digest != "directory"}
        tree = command("git", "ls-tree", "-r", "--name-only", START, "--", source).splitlines()
        assert set(tree) == expected_sources, "starting tracked inventory differs from report"
        count = 0
        for suffix, digest in before.items():
            if digest == "directory":
                continue
            src, dst = str(Path(source) / suffix), str(Path(destination) / suffix)
            # ls-tree proves tracking at START; cat-file proves the exact source blob exists.
            entry = command("git", "ls-tree", START, "--", src).strip()
            mode, kind, oid_and_path = entry.split(" ", 2)
            oid, exact = oid_and_path.split("\t", 1)
            assert exact == src and kind == "blob" and mode in ("100644", "100755")
            command("git", "cat-file", "-e", START + ":" + src)
            blob = subprocess.check_output(["git", "cat-file", "blob", START + ":" + src])
            blob_digest = hashlib.sha256(blob).hexdigest()
            assert blob_digest == digest, "original blob differs from preserved inventory"
            # Check every applicable ancestor for newly introduced, untracked ignore rules.
            for path in (Path(src), Path(dst)):
                for parent in path.parents:
                    policy = parent / ".gitignore"
                    if policy.exists():
                        assert str(policy) in starting_ignores, "new applicable ignore policy"
            command("git", "ls-files", "--error-unmatch", "--", dst)
            command("git", "check-ignore", "--no-index", "-q", "--", dst, expected=1)
            files.append(dict(source=src, destination=dst, starting_blob=oid,
                              starting_sha256=blob_digest, source_present_and_tracked_at_start=True,
                              destination_tracked_now=True, destination_no_index_ignore_exit=1))
            count += 1
            all_sources.add(src)
        folders.append(dict(source=source, destination=destination, files=count,
                            partition=Path(destination).parts[3]))
    original_archive = {p for p in starting_paths
                        if p.startswith("harness/runs/archive/") and p != "harness/runs/archive/README.md"}
    assert original_archive == all_sources
    assert len(files) == 92 and len(folders) == 17
    assert sum(f["partition"] == "runs" for f in folders) == 13
    assert sum(f["partition"] == "audits" for f in folders) == 4
    assert (RUN / "migration.json").read_bytes() == report_bytes
    evidence = dict(
        timing="RECONSTRUCTED POST-MIGRATION, not contemporaneously recorded before the moves",
        starting_commit=START, checked_head=head,
        recorded_at=datetime.datetime.now().astimezone().isoformat(),
        migration_report_sha256=hashlib.sha256(report_bytes).hexdigest(),
        summary=dict(folders=17, runs=13, audits=4, files=92,
                     sources_present_tracked_and_matching_starting_hash=92,
                     exact_destinations_tracked_and_nonignored_now=92),
        ignore_policy=dict(
            versioned_policies_unchanged_from_start=True,
            no_intervening_versioned_policy_changes=True, policies=ignore_policy,
            core_excludesfile="unset in current effective config", current_config=config,
            unmanaged_inputs=unmanaged,
            limitation="No pre-migration snapshot of unmanaged Git config/info/exclude or global "
                       "ignore settings exists. Current config/info/exclude mtimes predate the run, "
                       "info/exclude has no active patterns, and the default global ignore file is "
                       "absent. This supports unchanged applicable settings but is not immutable "
                       "proof of their historical contents. Versioned ignore policy equality is "
                       "proven from START; all exact destination checks use current real settings."),
        folders=folders, files=files, commands=commands)
    output.write_text(json.dumps(evidence, indent=2) + "\n")
    print(f"PASS: 17 folders (13 runs, 4 audits), 92 starting tracked blobs and exact nonignored destinations; {output}")


if __name__ == "__main__":
    main()
