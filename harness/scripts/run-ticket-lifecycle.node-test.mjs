// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { test } from "node:test";
import { REAL, TRAILER, LIGHT, FULL, HANDOFF, env, sh, g, cli, write, ticketText, fixture, begin, state, ok, fails, manualFixture, multiPassCommitted } from "./run-ticket-test-helpers.mjs";

test("run-scoped lifecycle commands preserve an existing lock and recover only after explicit removal", () => {
  const fx = fixture();
  const run = begin(fx);
  write(fx, "README.md", "# Change to check\n");
  const lockPath = path.join(fx, `${run}/.lifecycle.lock`);
  const stateBefore = fs.readFileSync(path.join(fx, `${run}/state.json`));
  const logBefore = fs.readFileSync(path.join(fx, `${run}/run.log`));
  const crashLock = JSON.stringify({
    pid: 987654321,
    host: "fixture-host",
    command: "check",
    token: "previous-owner",
    startedAt: "2026-12-03T12:00:00+01:00",
  });
  write(fx, `${run}/.lifecycle.lock`, `${crashLock}\n`);
  fails(
    cli(fx, "check", run),
    /another lifecycle command or a prior stopped command/,
  );
  assert.equal(fs.readFileSync(lockPath, "utf8"), `${crashLock}\n`);
  assert.deepEqual(fs.readFileSync(path.join(fx, `${run}/state.json`)), stateBefore);
  assert.deepEqual(fs.readFileSync(path.join(fx, `${run}/run.log`)), logBefore);

  fs.unlinkSync(lockPath);
  ok(cli(fx, "check", run));
  assert.equal(fs.existsSync(lockPath), false);
});

test("runner-four-and-five-cell-compatibility", () => {
  const fourCellPlan = `# Plan

### Development

| Ticket | Status | Specification | Done on |
| --- | --- | --- | --- |
| [Dev-T1](tickets/Dev-T1.md) | to-do | First | |
| [Dev-T2](tickets/Dev-T2.md) | to-do | Second | |
`;
  const fiveCellPlan = (token) => `# Plan

### Development

| Ticket | Status | Specification | Done on | Tokens |
| --- | --- | --- | --- | --- |
| [Dev-T1](tickets/Dev-T1.md) | to-do | First | |${token === undefined ? " " : ` ${token} `}|
| [Dev-T2](tickets/Dev-T2.md) | to-do | Second | | 7 |
`;
  const fiveCellPreflight = fs
    .readFileSync(path.join(REAL, "harness/gates/preflight.java"), "utf8")
    .replace(
      "row.cells().size() == 4",
      "(row.cells().size() == 4 || row.cells().size() == 5)",
    );

  {
    const fx = fixture({ plan: fourCellPlan });
    const run = begin(fx);
    const planPath = path.join(fx, "harness/plan.md");
    assert.match(
      fs.readFileSync(planPath, "utf8"),
      /\| \[Dev-T1\]\(tickets\/Dev-T1\.md\) \| in-progress \| First \| \|\n/,
    );
    write(fx, "README.md", "# Fixture\n\nFour-cell change.\n");
    ok(cli(fx, "check", run));
    ok(cli(fx, "commit", run, "Update fixture for four-cell plan"));
    write(fx, `${run}/handoff-1.md`, HANDOFF);
    ok(cli(fx, "closeout", run));
    const plan = fs.readFileSync(planPath, "utf8");
    assert.match(
      plan,
      /\| \[Dev-T1\]\(tickets\/done\/Dev-T1\.md\) \| done \| First \| \d{4}-\d\d-\d\d \|\n/,
    );
    assert.match(
      plan,
      /\| \[Dev-T2\]\(tickets\/Dev-T2\.md\) \| to-do \| Second \| \|\n/,
    );
    assert.equal(state(fx, run).outcome, "done");
  }

  {
    const { fx, run } = manualFixture({ plan: fourCellPlan });
    const planPath = path.join(fx, "harness/plan.md");
    ok(cli(fx, "manual-status", run, "in-progress"));
    assert.equal(
      fs.readFileSync(planPath, "utf8"),
      fourCellPlan.replace("| to-do | First |", "| in-progress | First |"),
    );
    ok(cli(fx, "manual-status", run, "failed"));
    assert.equal(
      fs.readFileSync(planPath, "utf8"),
      fourCellPlan.replace("| to-do | First |", "| failed | First |"),
    );
  }

  {
    const fx = fixture({
      plan: fiveCellPlan("4200"),
      gateOverrides: { preflight: fiveCellPreflight },
    });
    const run = begin(fx);
    const planPath = path.join(fx, "harness/plan.md");
    const started = fs.readFileSync(planPath, "utf8");
    assert.match(
      started,
      /\| \[Dev-T1\]\(tickets\/Dev-T1\.md\) \| in-progress \| First \| \| 4200 \|\n/,
    );
    assert.match(
      started,
      /\| \[Dev-T2\]\(tickets\/Dev-T2\.md\) \| to-do \| Second \| \| 7 \|\n/,
    );
    write(fx, "README.md", "# Fixture\n\nFive-cell change.\n");
    ok(cli(fx, "check", run));
    ok(cli(fx, "commit", run, "Update fixture for five-cell plan"));
    write(fx, `${run}/handoff-1.md`, HANDOFF);
    ok(cli(fx, "closeout", run));
    const plan = fs.readFileSync(planPath, "utf8");
    assert.match(
      plan,
      /\| \[Dev-T1\]\(tickets\/done\/Dev-T1\.md\) \| done \| First \| \d{4}-\d\d-\d\d \| 4200 \|\n/,
    );
    assert.match(
      plan,
      /\| \[Dev-T2\]\(tickets\/Dev-T2\.md\) \| to-do \| Second \| \| 7 \|\n/,
    );
    assert.equal(state(fx, run).outcome, "done");
  }

  {
    const { fx, run } = manualFixture({ plan: fiveCellPlan("4200") });
    const planPath = path.join(fx, "harness/plan.md");
    ok(cli(fx, "manual-status", run, "in-progress"));
    assert.equal(
      fs.readFileSync(planPath, "utf8"),
      fiveCellPlan("4200").replace(
        "| to-do | First |",
        "| in-progress | First |",
      ),
    );
    ok(cli(fx, "manual-status", run, "failed"));
    assert.equal(
      fs.readFileSync(planPath, "utf8"),
      fiveCellPlan("4200").replace("| to-do | First |", "| failed | First |"),
    );
  }

  const malformed = [
    `# Plan

### Development

| Ticket | Status | Specification | Done on |
| --- | --- | --- | --- |
| [Dev-T1](tickets/Dev-T1.md) | to-do | First |
| [Dev-T2](tickets/Dev-T2.md) | to-do | Second | |
`,
    `# Plan

### Development

| Ticket | Status | Specification | Done on | Tokens |
| --- | --- | --- | --- | --- |
| [Dev-T1](tickets/Dev-T1.md) | to-do | First | | 7 | extra |
| [Dev-T2](tickets/Dev-T2.md) | to-do | Second | | 7 |
`,
    fiveCellPlan("12x"),
  ];
  for (const plan of malformed) {
    const fx = fixture({ plan });
    fails(cli(fx, "start", "Dev-T1"), /plan row for Dev-T1/);
    assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
    assert.deepEqual(fs.readdirSync(path.join(fx, "harness", "runs")), []);
  }
  {
    const plan = malformed[1];
    const { fx, run } = manualFixture({ plan });
    fails(cli(fx, "manual-status", run, "in-progress"), /plan row for Dev-T1/);
    assert.equal(fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8"), plan);
  }
});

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

test("start mints a minute-precision run id", () => {
  const fx = fixture();
  const run = begin(fx);
  assert.equal(path.dirname(run), "harness/runs");
  assert.match(path.basename(run), /^Dev-T1-\d{8}-\d{4}$/);
});

test("start rejects profile paths that match tracked paths only by case", () => {
  const exact = fixture({
    profile: { ...FULL, paths: ["backend/src/main/java/Old.java"] },
  });
  ok(cli(exact, "start", "Dev-T1"));
  const fx = fixture({
    profile: { ...FULL, paths: ["backend/src/main/java/old.java"] },
  });
  fails(
    cli(fx, "start", "Dev-T1"),
    /profile path backend\/src\/main\/java\/old\.java differs only by case from tracked path backend\/src\/main\/java\/Old\.java/,
  );
  assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  assert.deepEqual(fs.readdirSync(path.join(fx, "harness", "runs")), []);
  write(
    fx,
    "harness/tickets/Dev-T1.md",
    ticketText("Dev-T1", "First", {
      ...FULL,
      paths: ["Backend/src/main/java/Old.java"],
    }),
  );
  g(fx, "commit", "-q", "-am", "wrong directory case");
  fails(
    cli(fx, "start", "Dev-T1"),
    /differs only by case from tracked path backend\b/,
  );
  assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  assert.deepEqual(fs.readdirSync(path.join(fx, "harness", "runs")), []);
});

test("start rejects a plan that Prettier changes outside the ticket row", () => {
  const fx = fixture();
  write(
    fx,
    "frontend/node_modules/.bin/prettier",
    `#!/usr/bin/env node
let text = "";
process.stdin.setEncoding("utf8");
process.stdin.on("data", (chunk) => {
  text += chunk;
});
process.stdin.on("end", () => {
  const lines = text.split("\\n");
  const out = [];
  let i = 0;
  while (i < lines.length) {
    if (/^\\|/.test(lines[i]) && i + 1 < lines.length && /^\\| *-/.test(lines[i + 1])) {
      const block = [lines[i], lines[i + 1]];
      let j = i + 2;
      while (j < lines.length && /^\\|/.test(lines[j])) {
        block.push(lines[j]);
        j += 1;
      }
      const rows = block.map((line) =>
        line
          .slice(1, -1)
          .split("|")
          .map((cell) => cell.trim()),
      );
      const widths = rows[0].map((_, column) =>
        Math.max(3, ...rows.map((row) => row[column].length)),
      );
      rows.forEach((row, index) => {
        out.push(
          "| " +
            row
              .map((cell, column) =>
                index === 1
                  ? "-".repeat(widths[column])
                  : cell.padEnd(widths[column]),
              )
              .join(" | ") +
            " |",
        );
      });
      i = j;
    } else {
      out.push(lines[i]);
      i += 1;
    }
  }
  process.stdout.write(out.join("\\n"));
});
`,
    0o755,
  );
  fails(
    cli(fx, "start", "Dev-T1"),
    /plan is not Prettier-stable outside the Dev-T1 row at line 5 under ### Development/,
  );
  fails(
    cli(fx, "start", "Dev-T1"),
    /make format-markdown FILES="harness\/plan.md"/,
  );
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
  const checkstyleLog = logs.find((l) => l.includes("backend-checkstyle"));
  const testLog = logs.find((l) => l.includes("backend-test"));
  assert.ok(checkstyleLog && testLog);
  assert.ok(checkstyleLog < testLog);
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
  const checkLogs = fs.readdirSync(path.join(fx, run, "check-1"));
  const profileLog = checkLogs.find((name) => name.includes("profile-1"));
  assert.ok(profileLog, checkLogs.join(", "));
  const log = fs.readFileSync(
    path.join(fx, run, "check-1", profileLog),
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

test("declared profile checks run before automatic frontend checks", () => {
  const marker = "harness/runs/profile-before-frontend";
  const profile = {
    ...FULL,
    paths: ["frontend/package.json", "frontend/src/App.vue"],
    checks: [
      {
        cwd: ".",
        argv: [
          "node",
          "-e",
          `require("node:fs").writeFileSync("${marker}","ran")`,
        ],
      },
      {
        cwd: ".",
        argv: [
          "node",
          "-e",
          `if(!require("node:fs").existsSync("${marker}"))process.exit(7)`,
        ],
      },
    ],
  };
  const fx = fixture({ profile });
  const run = begin(fx);
  write(
    fx,
    "frontend/package.json",
    JSON.stringify({
      scripts: {
        typecheck: "echo tc",
        test: `node -e "if(!require('node:fs').existsSync('../${marker}'))process.exit(5);console.log('t')"`,
        build: "echo b",
      },
    }),
  );
  write(fx, "frontend/src/App.vue", "<template />\n");
  ok(cli(fx, "check", run));
  const logs = fs.readdirSync(path.join(fx, run, "check-1")).sort();
  assert.deepEqual(logs, [
    "01-profile-1.log",
    "02-profile-2.log",
    "03-frontend-typecheck.log",
    "04-frontend-test.log",
    "05-frontend-build.log",
    "06-git-diff-check.log",
    "07-git-diff-cached-check.log",
    "08-git-diff-baseline-check.log",
  ]);
  const profileOne = fs.readFileSync(
    path.join(fx, run, "check-1", "01-profile-1.log"),
    "utf8",
  );
  assert.match(profileOne, /exit: 0/);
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

test("tool-revision-cycle-artifacts", () => {
  const { fx, run } = multiPassCommitted(1);
  const evaluation = `${run}/evaluation-1.md`;
  fs.rmSync(path.join(fx, evaluation));
  fails(
    cli(fx, "revise", run, evaluation),
    /evaluation artifact is missing|missing pass artifact/,
  );
  write(fx, evaluation, "Revise\n");

  write(fx, "harness/runs/outside-evaluation-1.md", "Revise\n");
  fails(
    cli(fx, "revise", run, "harness/runs/outside-evaluation-1.md"),
    /run folder/,
  );
  write(fx, `${run}/evaluation-2.md`, "Revise\n");
  fails(cli(fx, "revise", run, `${run}/evaluation-2.md`), /evaluation-1\.md/);
  fails(cli(fx, "revise", run, evaluation), /unexpected pass artifact/);
  fs.rmSync(path.join(fx, `${run}/evaluation-2.md`));

  write(fx, `${run}/handoff-2.md`, HANDOFF);
  fails(cli(fx, "revise", run, evaluation), /unexpected pass artifact/);
  fs.rmSync(path.join(fx, `${run}/handoff-2.md`));
  write(fx, `${run}/changed-paths-3.txt`, "README.md\n");
  fails(cli(fx, "revise", run, evaluation), /unexpected pass artifact/);
  fs.rmSync(path.join(fx, `${run}/changed-paths-3.txt`));

  write(fx, `${run}/evaluation-target.md`, "Revise\n");
  fs.rmSync(path.join(fx, evaluation));
  fs.symlinkSync("evaluation-target.md", path.join(fx, evaluation));
  fails(cli(fx, "revise", run, evaluation), /regular non-symlink/);
  fs.rmSync(path.join(fx, evaluation));
  fs.mkdirSync(path.join(fx, evaluation));
  fails(
    cli(fx, "revise", run, evaluation),
    /regular non-symlink|invalid pass artifact type/,
  );
  fs.rmdirSync(path.join(fx, evaluation));
  write(fx, evaluation, "Revise\n");
  fs.rmSync(path.join(fx, `${run}/evaluation-target.md`));
  ok(cli(fx, "revise", run, evaluation));
  assert.equal(state(fx, run).currentPass, 2);

  write(fx, "README.md", "# Pass 2\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Implement pass 2"));
  write(fx, `${run}/handoff-2.md`, HANDOFF);
  write(fx, `${run}/evaluation-2.md`, "Revise\n");
  fails(cli(fx, "revise", run, evaluation), /evaluation-2\.md/);
  assert.equal(state(fx, run).currentPass, 2);

  const skip = multiPassCommitted(2);
  const skipStatePath = path.join(skip.fx, skip.run, "state.json");
  const skipState = JSON.parse(fs.readFileSync(skipStatePath, "utf8"));
  skipState.passes[1].number = 3;
  write(skip.fx, `${skip.run}/state.json`, JSON.stringify(skipState, null, 2));
  const skipLogPath = path.join(skip.fx, skip.run, "run.log");
  const skipBefore = {
    state: fs.readFileSync(skipStatePath),
    log: fs.readFileSync(skipLogPath),
    head: g(skip.fx, "rev-parse", "HEAD"),
    artifacts: fs.readdirSync(path.join(skip.fx, skip.run)).sort(),
  };
  fails(
    cli(skip.fx, "revise", skip.run, `${skip.run}/evaluation-2.md`),
    /skipped or duplicate pass numbers/,
  );
  assert.ok(fs.readFileSync(skipStatePath).equals(skipBefore.state));
  assert.ok(fs.readFileSync(skipLogPath).equals(skipBefore.log));
  assert.equal(g(skip.fx, "rev-parse", "HEAD"), skipBefore.head);
  assert.deepEqual(
    fs.readdirSync(path.join(skip.fx, skip.run)).sort(),
    skipBefore.artifacts,
  );

  const { fx: recordFx, run: recordRun } = multiPassCommitted(1);
  ok(cli(recordFx, "tool-record-check", recordRun));
  const recordHandoff = path.join(recordFx, `${recordRun}/handoff-1.md`);
  const recordHandoffBytes = fs.readFileSync(recordHandoff);
  fs.rmSync(recordHandoff);
  fails(
    cli(recordFx, "tool-record-check", recordRun),
    /missing pass artifact: handoff-1\.md|regular handoff-1\.md/,
  );
  write(recordFx, "harness/runs/handoff-target.md", HANDOFF);
  fs.symlinkSync("../handoff-target.md", recordHandoff);
  fails(
    cli(recordFx, "tool-record-check", recordRun),
    /invalid pass artifact type|regular non-symlink|symlink/,
  );
  fs.rmSync(recordHandoff);
  fs.writeFileSync(recordHandoff, recordHandoffBytes);
  fs.rmSync(path.join(recordFx, "harness/runs/handoff-target.md"));
  ok(cli(recordFx, "tool-record-check", recordRun));

  const recordDir = path.join(recordFx, recordRun);
  const checkUnchanged = (pattern) => {
    const before = fs.readdirSync(recordDir).sort();
    fails(cli(recordFx, "tool-record-check", recordRun), pattern);
    assert.deepEqual(fs.readdirSync(recordDir).sort(), before);
  };
  fs.rmSync(path.join(recordDir, "evaluation-1.md"));
  checkUnchanged(/regular evaluation-1\.md/);
  write(recordFx, `${recordRun}/evaluation-1.md`, "Pass\n");
  fs.renameSync(
    path.join(recordDir, "evaluation-1.md"),
    path.join(recordDir, "evaluation-3.md"),
  );
  checkUnchanged(/unexpected pass artifact|missing pass artifact/);
  fs.renameSync(
    path.join(recordDir, "evaluation-3.md"),
    path.join(recordDir, "evaluation-1.md"),
  );
  fs.rmSync(path.join(recordDir, "evaluation-1.md"));
  fs.mkdirSync(path.join(recordDir, "evaluation-1.md"));
  checkUnchanged(/invalid pass artifact type|regular evaluation-1\.md/);
  fs.rmdirSync(path.join(recordDir, "evaluation-1.md"));
  write(recordFx, `${recordRun}/evaluation-1.md`, "Pass\n");
  write(recordFx, `${recordRun}/handoff-2.md`, HANDOFF);
  checkUnchanged(/unexpected pass artifact/);
  fs.rmSync(path.join(recordDir, "handoff-2.md"));
  write(recordFx, "harness/runs/evaluation-target.md", "Pass\n");
  fs.rmSync(path.join(recordDir, "evaluation-1.md"));
  fs.symlinkSync("../evaluation-target.md", path.join(recordDir, "evaluation-1.md"));
  checkUnchanged(/invalid pass artifact type|regular non-symlink|symlink/);
  fs.rmSync(path.join(recordDir, "evaluation-1.md"));
});
