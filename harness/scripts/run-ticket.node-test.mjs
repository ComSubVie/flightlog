// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";

const REAL = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  "..",
  "..",
);
const SCRIPT = path.join(REAL, "harness", "scripts", "run-ticket.mjs");
const BASE = fs.mkdtempSync(
  path.join(os.tmpdir(), "flightlog-run-ticket-test-"),
);
const TRAILER =
  "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>";
const LIGHT = {
  lane: "lightweight",
  changeClass: "documentation",
  paths: ["README.md"],
  checks: [],
  noBehaviorChange: true,
  noSecurityChange: true,
  noApiChange: true,
  noDependencyChange: true,
  noPolicyChange: true,
};
const HANDOFF = `# Handoff

## What was done
Edited README.

## What was verified
Checks passed.
Acceptance criteria reviewed: yes

## What's uncertain
None.
`;

const env = Object.fromEntries(
  Object.entries(process.env).filter(([k]) => !k.startsWith("GIT_")),
);
after(() => fs.rmSync(BASE, { recursive: true, force: true }));

function sh(cwd, command, args) {
  const result = spawnSync(command, args, { cwd, encoding: "utf8", env });
  return {
    status: result.status,
    out: (result.stdout ?? "") + (result.stderr ?? ""),
    stdout: result.stdout ?? "",
  };
}

function g(fx, ...args) {
  const result = sh(fx, "git", args);
  assert.equal(result.status, 0, `git ${args.join(" ")}: ${result.out}`);
  return result.stdout.trim();
}

const cli = (fx, ...args) => sh(fx, "node", [SCRIPT, ...args]);
const write = (fx, rel, content, mode) => {
  fs.mkdirSync(path.dirname(path.join(fx, rel)), { recursive: true });
  fs.writeFileSync(path.join(fx, rel), content, { mode });
};
const ticketText = (id, title, profile, extra = "") =>
  `# ${id}. ${title}\n\n${extra}${
    profile === undefined
      ? ""
      : `## Execution profile\n\n\`\`\`json\n${typeof profile === "string" ? profile : JSON.stringify(profile, null, 2)}\n\`\`\`\n\n`
  }## Notes\n\nNone.\n`;

function fixture({ profile = LIGHT, ticket, other = "" } = {}) {
  const fx = fs.mkdtempSync(path.join(BASE, "fx-"));
  g(fx, "init", "-q", "-b", "main");
  g(fx, "config", "user.email", "t@example.invalid");
  g(fx, "config", "user.name", "Test");
  g(fx, "config", "commit.gpgsign", "false");
  for (const gate of ["commit-scope", "handoff-complete", "preflight"]) {
    write(
      fx,
      `harness/gates/${gate}.java`,
      fs.readFileSync(path.join(REAL, `harness/gates/${gate}.java`)),
    );
  }
  write(fx, ".gitignore", "/harness/runs/\nfrontend/node_modules/\n.env\n");
  write(fx, "README.md", "# Fixture\n");
  write(fx, "backend/build.gradle", "// fixture\n");
  write(
    fx,
    "backend/gradlew",
    '#!/bin/sh\n[ -f FAIL ] && { echo "gradle failure"; exit 1; }\necho "gradle $@"\n',
    0o755,
  );
  write(fx, "backend/src/main/java/Old.java", "class Old {}\n");
  write(fx, "backend/src/main/java/Other.java", "class Other {}\n");
  write(
    fx,
    "frontend/package.json",
    JSON.stringify({
      scripts: { typecheck: "echo tc", test: "echo t", build: "echo b" },
    }),
  );
  write(
    fx,
    "frontend/node_modules/.bin/prettier",
    "#!/usr/bin/env node\nif (process.argv[2] === '--stdin-filepath') process.stdin.pipe(process.stdout);\n",
    0o755,
  );
  write(fx, "docs-link.md", "");
  fs.rmSync(path.join(fx, "docs-link.md"));
  fs.symlinkSync("README.md", path.join(fx, "docs-link.md"));
  write(
    fx,
    "harness/plan.md",
    `# Plan

### Development

| Ticket | Status | Specification | Done on |
| --- | --- | --- | --- |
| [Dev-T1](tickets/Dev-T1.md) | to-do | First | |
| [Dev-T2](tickets/Dev-T2.md) | to-do | Second | |
`,
  );
  write(
    fx,
    "harness/tickets/Dev-T1.md",
    ticket ?? ticketText("Dev-T1", "First", profile),
  );
  write(
    fx,
    "harness/tickets/Dev-T2.md",
    ticketText("Dev-T2", "Second", undefined, other),
  );
  write(fx, "harness/tickets/done/.gitkeep", "");
  g(fx, "add", "-A");
  g(fx, "commit", "-q", "-m", "fixture");
  return fx;
}

function begin(fx, id = "Dev-T1") {
  const result = cli(fx, "start", id);
  assert.equal(result.status, 0, result.out);
  return /^run: (.+)$/m.exec(result.stdout)[1];
}

const state = (fx, run) =>
  JSON.parse(fs.readFileSync(path.join(fx, run, "state.json"), "utf8"));
const ok = (result) => assert.equal(result.status, 0, result.out);
const fails = (result, pattern) => {
  assert.notEqual(result.status, 0, result.out);
  assert.match(result.out, pattern);
};

test("route: absent profile is manual full; valid profiles report lane", () => {
  const fx = fixture({ ticket: ticketText("Dev-T1", "First", undefined) });
  const absent = cli(fx, "route", "Dev-T1");
  ok(absent);
  assert.match(absent.stdout, /lane: full\nmode: manual/);
  const second = cli(fx, "start", "Dev-T1");
  fails(second, /no execution profile/);
  assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  write(
    fx,
    "harness/tickets/Dev-T1.md",
    ticketText("Dev-T1", "First", {
      ...LIGHT,
      lane: "full",
      changeClass: "standard",
    }),
  );
  assert.match(
    cli(fx, "route", "Dev-T1").stdout,
    /lane: full\nmode: automated/,
  );
  write(fx, "harness/tickets/Dev-T1.md", ticketText("Dev-T1", "First", LIGHT));
  assert.match(cli(fx, "route", "Dev-T1").stdout, /lane: lightweight/);
  fails(cli(fx, "route", "../x"), /invalid ticket id/);
  ok(cli(fx, "--help"));
});

test("route rejects malformed, ambiguous and unsafe profiles", () => {
  const fx = fixture();
  const cases = {
    "unknown key": { ...LIGHT, typo: 1 },
    "missing flag": { ...LIGHT, noApiChange: false },
    "bad json": "{nope",
    "bad lane": { ...LIGHT, lane: "fast" },
    "standard lightweight": { ...LIGHT, changeClass: "standard" },
    traversal: { ...LIGHT, paths: ["../escape.md"] },
    absolute: { ...LIGHT, paths: ["/etc/hosts.md"] },
    glob: {
      ...LIGHT,
      paths: ["backend/src/main/java/*.java"],
      changeClass: "mechanical",
    },
    harness: { ...LIGHT, paths: ["harness/roles/x.md"] },
    spec: { ...LIGHT, paths: ["docs/SPEC.md"] },
    manifest: { ...LIGHT, paths: ["frontend/package.json"] },
    makefile: { ...LIGHT, paths: ["Makefile"] },
    env: { ...LIGHT, paths: [".env"] },
    contracts: { ...LIGHT, paths: ["contracts/openapi.yaml"] },
    "code as documentation": {
      ...LIGHT,
      paths: ["backend/src/main/java/A.java"],
    },
    "other root": {
      ...LIGHT,
      changeClass: "mechanical",
      paths: ["scripts/x.js"],
    },
    "resource as mechanical": {
      ...LIGHT,
      changeClass: "mechanical",
      paths: ["backend/src/main/resources/application.properties"],
    },
    "bad check": { ...LIGHT, checks: [{ cwd: ".", argv: "echo hi" }] },
  };
  for (const [name, profile] of Object.entries(cases)) {
    write(
      fx,
      "harness/tickets/Dev-T1.md",
      ticketText("Dev-T1", "First", profile),
    );
    assert.notEqual(cli(fx, "route", "Dev-T1").status, 0, name);
  }
  const twice =
    ticketText("Dev-T1", "First", LIGHT) +
    `## Execution profile\n\n\`\`\`json\n{}\n\`\`\`\n`;
  write(fx, "harness/tickets/Dev-T1.md", twice);
  fails(cli(fx, "route", "Dev-T1"), /ambiguous/);
  const twoBlocks = ticketText("Dev-T1", "First", LIGHT).replace(
    "## Notes",
    "```json\n{}\n```\n\n## Notes",
  );
  write(fx, "harness/tickets/Dev-T1.md", twoBlocks);
  fails(cli(fx, "route", "Dev-T1"), /exactly one/);
});

test("start refuses a dirty tree and a symlinked path without creating a branch or run", () => {
  const fx = fixture();
  write(fx, "stray.txt", "x");
  fails(cli(fx, "start", "Dev-T1"), /preflight failed/);
  fs.rmSync(path.join(fx, "stray.txt"));
  write(
    fx,
    "harness/tickets/Dev-T1.md",
    ticketText("Dev-T1", "First", { ...LIGHT, paths: ["docs-link.md"] }),
  );
  g(fx, "commit", "-q", "-am", "symlink profile");
  fails(cli(fx, "start", "Dev-T1"), /symlink/);
  assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  assert.deepEqual(fs.readdirSync(path.join(fx, "harness", "runs")), []);
});

test("lightweight lane runs end to end with a verified no-ff merge", () => {
  const fx = fixture();
  const baseline = g(fx, "rev-parse", "HEAD");
  const run = begin(fx);
  assert.equal(g(fx, "branch", "--show-current"), "Dev-T1");
  assert.match(
    g(fx, "diff", "--", "harness/plan.md"),
    /-\| \[Dev-T1\].*to-do[\s\S]*\+\| \[Dev-T1\].*in-progress/,
  );
  assert.equal(g(fx, "diff", "--cached", "--name-only"), "");
  assert.equal(state(fx, run).status, "active");

  fails(cli(fx, "commit", run, "too early"), /successfully checked/);
  write(fx, "README.md", "# Fixture\n\nMore.\n");
  ok(cli(fx, "check", run));
  assert.equal(state(fx, run).status, "checked");
  ok(cli(fx, "commit", run, "Document the fixture"));
  const impl = g(fx, "rev-parse", "HEAD");
  assert.match(
    g(fx, "log", "-1", "--format=%B"),
    new RegExp(TRAILER.replace(/[+]/g, "\\+")),
  );
  assert.match(g(fx, "status", "--porcelain"), /^M harness\/plan.md$/);
  assert.equal(state(fx, run).implementation.sha, impl);

  fails(cli(fx, "closeout", run), /handoff-1.md is required/);
  write(
    fx,
    `${run}/handoff-1.md`,
    HANDOFF.replace("Acceptance criteria reviewed: yes\n", ""),
  );
  fails(cli(fx, "closeout", run), /Acceptance criteria reviewed/);
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  ok(cli(fx, "closeout", run));

  assert.equal(g(fx, "branch", "--show-current"), "main");
  assert.equal(
    g(fx, "rev-list", "--parents", "-n", "1", "HEAD")
      .split(" ")
      .slice(1)
      .join(),
    `${baseline},${g(fx, "rev-parse", "Dev-T1")}`,
  );
  assert.match(
    g(fx, "log", "-1", "--format=%B"),
    /## What's changed\n\n- Document the fixture\n\nCo-authored-by/,
  );
  for (const sha of g(fx, "rev-list", `${baseline}..HEAD`).split("\n")) {
    assert.ok(g(fx, "log", "-1", "--format=%B", sha).includes(TRAILER), sha);
  }
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  const plan = fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8");
  assert.match(
    plan,
    /\| \[Dev-T1\]\(tickets\/done\/Dev-T1\.md\) \| done \| First \| \d{4}-\d\d-\d\d \|/,
  );
  assert.match(
    plan,
    /\| \[Dev-T2\]\(tickets\/Dev-T2\.md\) \| to-do \| Second \| \|/,
  );
  assert.equal(g(fx, "status", "--porcelain"), "");
  const final = state(fx, run);
  assert.equal(final.status, "merged");
  assert.equal(final.outcome, "done");
  const runLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.match(runLog, /Lane: lightweight/);
  assert.match(runLog, /no independent evaluation required/);
  assert.match(
    runLog,
    /Outcome: done[\s\S]*## SPEC CHANGE\n\nNone[\s\S]*## Metrics[\s\S]*Check passes: 1[\s\S]*Token figure \(estimate\): not collected/,
  );
});

test("scope spill, untracked files and staged changes fail check; deletions are supported", () => {
  const profile = {
    ...LIGHT,
    changeClass: "mechanical",
    paths: ["backend/src/main/java/Old.java", "README.md"],
  };
  const fx = fixture({ profile });
  const run = begin(fx);
  fails(cli(fx, "check", run), /no implementation changes/);
  fs.rmSync(path.join(fx, "backend/src/main/java/Other.java"));
  fails(
    cli(fx, "check", run),
    /outside the profile paths: backend\/src\/main\/java\/Other.java/,
  );
  g(fx, "checkout", "--", "backend/src/main/java/Other.java");
  write(fx, "docs/new.md", "x\n");
  fails(cli(fx, "check", run), /outside the profile paths: docs\/new.md/);
  fs.rmSync(path.join(fx, "docs"), { recursive: true });
  fs.rmSync(path.join(fx, "backend/src/main/java/Old.java"));
  g(fx, "add", "README.md");
  write(fx, "README.md", "# Fixture\n\nChanged.\n");
  g(fx, "add", "README.md");
  fails(cli(fx, "check", run), /staged changes/);
  g(fx, "reset", "-q", "README.md");
  ok(cli(fx, "check", run));
  const logs = fs
    .readdirSync(path.join(fx, run, `check-${state(fx, run).check.attempt}`))
    .sort();
  assert.ok(
    logs.some((l) => l.includes("backend-test")) &&
      logs.some((l) => l.includes("backend-checkstyle")),
  );
  assert.ok(logs.some((l) => l.includes("format-markdown")));
  ok(cli(fx, "commit", run, "Remove Old and edit README"));
  assert.notEqual(
    sh(fx, "git", ["cat-file", "-e", "HEAD:backend/src/main/java/Old.java"])
      .status,
    0,
  );
  fails(cli(fx, "commit", run, "again"), /already committed/);
});

test("failed checks keep logs, invalidate state, and cannot use missing commands", () => {
  const profile = {
    ...LIGHT,
    checks: [
      {
        cwd: ".",
        argv: ["node", "-e", 'console.error("boom");process.exit(3)'],
      },
    ],
  };
  const fx = fixture({ profile });
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nMore.\n");
  const first = cli(fx, "check", run);
  fails(first, /profile-1 failed \(exit 3\)/);
  const log = fs.readFileSync(
    path.join(fx, run, "check-1", "04-profile-1.log").replace(
      "04-",
      fs
        .readdirSync(path.join(fx, run, "check-1"))
        .find((n) => n.includes("profile-1"))
        .slice(0, 3),
    ),
    "utf8",
  );
  assert.match(log, /exit: 3[\s\S]*boom/);
  assert.equal(state(fx, run).check, null);
  fails(cli(fx, "check", run), /profile-1 failed/);
  assert.ok(
    fs.existsSync(path.join(fx, run, "check-2")) &&
      fs.existsSync(path.join(fx, run, "check-1")),
  );
  fails(cli(fx, "commit", run, "nope"), /successfully checked/);

  const missing = fixture({
    profile: {
      ...LIGHT,
      checks: [{ cwd: ".", argv: ["definitely-missing-command"] }],
    },
  });
  const run2 = begin(missing);
  write(missing, "README.md", "# Fixture\n\nMore.\n");
  fails(
    cli(missing, "check", run2),
    /definitely-missing-command|profile-1 failed/,
  );

  const gradle = fixture({
    profile: {
      ...LIGHT,
      changeClass: "mechanical",
      paths: ["backend/src/main/java/Old.java"],
    },
  });
  const run3 = begin(gradle);
  write(gradle, "backend/src/main/java/Old.java", "class Old { }\n");
  write(gradle, "backend/FAIL", "");
  fails(cli(gradle, "check", run3), /outside the profile paths: backend\/FAIL/);
});

test("a failed rerun invalidates a prior successful check", () => {
  const profile = {
    ...LIGHT,
    checks: [
      {
        cwd: ".",
        argv: [
          "node",
          "-e",
          'if(require("node:fs").existsSync("harness/runs/fail-check"))process.exit(4)',
        ],
      },
    ],
  };
  const fx = fixture({ profile });
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nChanged.\n");
  ok(cli(fx, "check", run));
  write(fx, "harness/runs/fail-check", "");
  fails(cli(fx, "check", run), /profile-1 failed \(exit 4\)/);
  assert.equal(state(fx, run).check, null);
  fails(
    cli(fx, "commit", run, "Do not reuse stale success"),
    /successfully checked/,
  );
});

test("stale inputs and target advance block check, commit and closeout", () => {
  const fx = fixture();
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nMore.\n");
  ok(cli(fx, "check", run));
  write(fx, "README.md", "# Fixture\n\nMore, edited.\n");
  fails(
    cli(fx, "commit", run, "stale"),
    /changed since the last successful check/,
  );
  ok(cli(fx, "check", run));
  const checked = g(fx, "rev-parse", "main");
  ok(cli(fx, "commit", run, "Edit README"));
  write(fx, `${run}/handoff-1.md`, HANDOFF);

  write(fx, "README.md", "# Fixture\n\nDrift.\n");
  fails(cli(fx, "check", run), /implementation drift/);
  fails(cli(fx, "closeout", run), /no successful check/);
  g(fx, "checkout", "--", "README.md");
  ok(cli(fx, "check", run));
  assert.equal(state(fx, run).status, "committed");

  const tree = g(fx, "rev-parse", "HEAD^{tree}");
  const advanced = g(fx, "commit-tree", tree, "-p", checked, "-m", "advance");
  g(fx, "update-ref", "refs/heads/main", advanced);
  fails(cli(fx, "check", run), /advanced/);
  fails(cli(fx, "closeout", run), /advanced|no successful check/);
  assert.equal(g(fx, "branch", "--show-current"), "Dev-T1");
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
});

test("closeout refuses before mutation when another open ticket links to this one", () => {
  const fx = fixture({ other: "See [first](Dev-T1.md).\n\n" });
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nMore.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README"));
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  const head = g(fx, "rev-parse", "HEAD");
  fails(cli(fx, "closeout", run), /links to Dev-T1/);
  assert.equal(g(fx, "rev-parse", "HEAD"), head);
  assert.equal(state(fx, run).status, "committed");
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
});

test("commit hooks cannot substitute unchecked implementation bytes", () => {
  const fx = fixture();
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nChecked content.\n");
  ok(cli(fx, "check", run));
  write(
    fx,
    ".git/hooks/pre-commit",
    '#!/bin/sh\nprintf "# Unchecked content\\n" > README.md\ngit add -- README.md\n',
    0o755,
  );
  fails(cli(fx, "commit", run, "Checked README"), /changed the checked tree/);
  assert.equal(state(fx, run).implementation, null);
  assert.notEqual(state(fx, run).outcome, "done");
  fails(cli(fx, "closeout", run), /status committed/);
});

test("a merge hook that dirties the checkout prevents a done outcome", () => {
  const fx = fixture();
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nChecked content.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Document checked content"));
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(
    fx,
    ".git/hooks/post-merge",
    '#!/bin/sh\nprintf "# Changed after merge\\n" > README.md\n',
    0o755,
  );
  fails(cli(fx, "closeout", run), /failed verification/);
  assert.equal(state(fx, run).status, "closeout-committed");
  assert.notEqual(state(fx, run).outcome, "done");
  assert.doesNotMatch(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /Outcome: done/,
  );
});

test("full lane requires an exact evaluator approval and repairs relative links", () => {
  const profile = {
    lane: "full",
    changeClass: "standard",
    paths: ["README.md"],
    checks: [],
  };
  const ticket = ticketText(
    "Dev-T1",
    "First",
    profile,
    "See [plan](../plan.md), [web](https://x.test/a.md), [anchor](#n), `[code](../code.md)`.\n\n```md\n[fenced](../fenced.md)\n```\n\n",
  );
  const fx = fixture({ ticket });
  const run = begin(fx);
  assert.equal(state(fx, run).lane, "full");
  write(fx, "README.md", "# Fixture\n\nFull.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README in full lane"));
  const impl = g(fx, "rev-parse", "HEAD");
  write(
    fx,
    `${run}/handoff-1.md`,
    HANDOFF.replace("Acceptance criteria reviewed: yes\n", ""),
  );
  fails(cli(fx, "closeout", run), /requires an approval/);
  const approve = (name, value) => {
    write(fx, `${run}/${name}`, JSON.stringify(value));
    return path.join(run, name);
  };
  const good = {
    ticket: "Dev-T1",
    sha: impl,
    verdict: "pass",
    reviewer: "evaluator",
  };
  fails(
    cli(fx, "closeout", run, approve("a1.json", { ...good, sha: "abc" })),
    /approval must be exactly/,
  );
  fails(
    cli(
      fx,
      "closeout",
      run,
      approve("a2.json", { ...good, verdict: "revise" }),
    ),
    /approval must be exactly/,
  );
  fails(
    cli(fx, "closeout", run, approve("a3.json", { ...good, extra: 1 })),
    /approval must be exactly/,
  );
  write(fx, "harness/runs/outside.json", JSON.stringify(good));
  fails(
    cli(fx, "closeout", run, "harness/runs/outside.json"),
    /inside the run folder/,
  );
  assert.equal(state(fx, run).status, "committed");
  ok(cli(fx, "closeout", run, approve("a4.json", good)));
  const done = fs.readFileSync(
    path.join(fx, "harness/tickets/done/Dev-T1.md"),
    "utf8",
  );
  assert.match(
    done,
    /\[plan\]\(\.\.\/\.\.\/plan\.md\), \[web\]\(https:\/\/x\.test\/a\.md\), \[anchor\]\(#n\), `\[code\]\(\.\.\/code\.md\)`/,
  );
  assert.match(done, /\[fenced\]\(\.\.\/fenced\.md\)/);
  assert.match(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /Evaluator passes: 1/,
  );
  assert.equal(state(fx, run).outcome, "done");
});
