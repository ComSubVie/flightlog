// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import crypto from "node:crypto";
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
const FULL = {
  lane: "full",
  changeClass: "standard",
  paths: ["README.md"],
  checks: [],
};
const TOPIC_PROFILE_MARKER = "harness/runs/profile-command-ran";
const TOPIC_MARKER_PROFILE = {
  ...FULL,
  checks: [
    {
      cwd: ".",
      argv: [
        "node",
        "-e",
        'require("node:fs").writeFileSync("harness/runs/profile-command-ran","ran")',
      ],
    },
  ],
};
const HANDOFF = `# Handoff

## What was done
Edited README.
LEARNINGS: none - this fixture has no reusable harness lesson.

## What was verified
Checks passed.
Acceptance criteria reviewed: yes
LEARNINGS LOADED: none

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

function fixture({
  profile = LIGHT,
  ticket,
  other = "",
  gateOverrides = {},
  plan,
} = {}) {
  const fx = fs.mkdtempSync(path.join(BASE, "fx-"));
  g(fx, "init", "-q", "-b", "main");
  g(fx, "config", "user.email", "t@example.invalid");
  g(fx, "config", "user.name", "Test");
  g(fx, "config", "commit.gpgsign", "false");
  for (const gate of ["commit-scope", "handoff-complete", "preflight"]) {
    write(
      fx,
      `harness/gates/${gate}.java`,
      gateOverrides[gate] ??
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
    plan ??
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

function manualFixture({ plan } = {}) {
  const fx = fixture({
    ticket: ticketText("Dev-T1", "First", undefined),
    plan,
  });
  g(fx, "switch", "-q", "-c", "Dev-T1");
  const run = "harness/runs/Dev-T1-20261203-1250";
  write(fx, `${run}/run.log`, "# Manual run\n\n");
  write(fx, `${run}/allowances.txt`, "README.md\n");
  return { fx, run };
}

function assertValidRunTimestamp(timestamp) {
  const match =
    /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})([+-])(\d{2}):(\d{2})$/.exec(
      timestamp,
    );
  assert.ok(match, `invalid timestamp format: ${timestamp}`);
  const [, year, month, day, hour, minute, second, , offsetHour, offsetMinute] =
    match;
  assert.ok(Number.isFinite(Date.parse(timestamp)), timestamp);
  assert.equal(
    new Date(`${year}-${month}-${day}T00:00:00Z`).toISOString().slice(0, 10),
    `${year}-${month}-${day}`,
  );
  assert.ok(Number(hour) <= 23, timestamp);
  assert.ok(Number(minute) <= 59, timestamp);
  assert.ok(Number(second) <= 59, timestamp);
  assert.ok(Number(offsetHour) <= 23, timestamp);
  assert.ok(Number(offsetMinute) <= 59, timestamp);
}

function toolEventStamp() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, "0");
  const offset = -d.getTimezoneOffset();
  const abs = Math.abs(offset);
  return (
    `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T` +
    `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}` +
    `${offset < 0 ? "-" : "+"}${p(Math.floor(abs / 60))}:${p(abs % 60)}`
  );
}

function recordToolPassEvents(fx, run, number, sha, verdict = "pass") {
  const handoff = `${run}/handoff-${number}.md`;
  const evaluation = `${run}/evaluation-${number}.md`;
  const lines = [
    `- ${toolEventStamp()} Implementor dispatched pass ${number}; ticket harness/tickets/Dev-T1.md; handoff ${handoff}`,
    `- ${toolEventStamp()} Implementor returned pass ${number} commit ${sha}; handoff ${handoff}`,
    `- ${toolEventStamp()} handoff-completeness gate pass ${number}: java harness/gates/handoff-complete.java ${handoff}; exit 0; OK: handoff note complete`,
    `- ${toolEventStamp()} commit-scope gate pass ${number}: java harness/gates/commit-scope.java ${run}/changed-paths-${number}.txt ${run}/allowances.txt; exit 0; OK: commit scope clean`,
    `- ${toolEventStamp()} Evaluator dispatched pass ${number}; revision tally ${number - 1}/3; artifact ${evaluation}`,
    `- ${toolEventStamp()} Evaluator verdict ${verdict} pass ${number}; artifact ${evaluation}`,
  ];
  fs.appendFileSync(path.join(fx, `${run}/run.log`), `${lines.join("\n")}\n`);
}

function committedFullRun({
  profile = FULL,
  seedTopic = "learnings/existing-topic.md",
  gateOverrides = {},
  ticket,
} = {}) {
  const fx = fixture({ profile, gateOverrides, ticket });
  if (seedTopic) {
    write(fx, seedTopic, "# Existing topic\n\nOriginal bytes.\n");
    g(fx, "add", "--", seedTopic);
    g(fx, "commit", "-q", "-m", "Seed existing learning topic");
  }
  const run = begin(fx);
  const baseline = state(fx, run).baselineSha;
  write(fx, "README.md", "# Accepted implementation\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Implement the declared change"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  return { fx, run, baseline, implementation };
}

function approvalFor(fx, run, implementation, fields = {}) {
  const approval = {
    ticket: "Dev-T1",
    ticketHash: state(fx, run).ticketHash,
    sha: implementation,
    verdict: "pass",
    reviewer: "evaluator",
    ...fields,
  };
  write(fx, `${run}/approval.json`, JSON.stringify(approval));
  return `${run}/approval.json`;
}

function humanAcceptanceRecord(previous = "none") {
  return `# Human verification, decisions and acceptance — Dev-T1

## Run and implementation

- Canonical ticket ID: Dev-T1

## Part D — Human disposition

- **Decisions given, continue.**

## Continuation

- Prior human-acceptance record path (or none): ${previous}
`;
}

const usageMetadataArgs = (sessionLogPath, interactionIds) => [
  "--session",
  sessionLogPath,
  ...interactionIds.flatMap((id) => ["--interaction", id]),
];

function startWithMetadata(fx, id, sessionLogPath, interactionIds) {
  const result = cli(
    fx,
    "start",
    id,
    ...usageMetadataArgs(sessionLogPath, interactionIds),
  );
  assert.equal(result.status, 0, result.out);
  return /^run: (.+)$/m.exec(result.stdout)[1];
}

const readFixtureJson = (fx, rel) =>
  JSON.parse(fs.readFileSync(path.join(fx, rel), "utf8"));

const SYNTHETIC_SESSION_REL = "harness/runs/synthetic-session.jsonl";
const writeSyntheticSession = (fx, rel = SYNTHETIC_SESSION_REL) => {
  write(fx, rel, "this is not a JSONL session log\n");
  return `./${rel}`;
};

function recordedCommittedRun({ profile = LIGHT } = {}) {
  const fx = fixture({ profile });
  const sessionLogPath = writeSyntheticSession(fx);
  const run = startWithMetadata(fx, "Dev-T1", sessionLogPath, ["int-1"]);
  write(fx, "README.md", "# Fixture\n\nRecorded change.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README with recorded metadata"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  return { fx, run, implementation, sessionLogPath };
}

test("tool record check validates complete full-lane run artifacts", () => {
  const { fx, run, implementation } = committedFullRun();
  ok(cli(fx, "tool-record-check", run));

  fs.unlinkSync(path.join(fx, `${run}/handoff-1.md`));
  fails(cli(fx, "tool-record-check", run), /regular handoff-1\.md/);

  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(
    fx,
    `${run}/run.log`,
    fs
      .readFileSync(path.join(fx, `${run}/run.log`), "utf8")
      .replace(implementation, "0".repeat(40)),
  );
  fails(cli(fx, "tool-record-check", run), /implementation SHA/);
});

test("tool record check validates ordered Orchestrator event bullets", () => {
  const { fx, run, implementation } = committedFullRun();
  const logPath = path.join(fx, `${run}/run.log`);
  const original = fs.readFileSync(logPath, "utf8");
  const lines = original.split("\n");
  const eventLine = (pattern) => lines.find((line) => pattern.test(line));
  const without = (pattern) =>
    lines.filter((line) => !pattern.test(line)).join("\n");
  const changeExit = (gate) =>
    original.replace(
      new RegExp(`(${gate} gate pass 1:[^\\n]*?)exit 0`),
      "$1exit 1",
    );
  const textOf = (line) => line.replace(/^- \S+ /, "");
  const dispatched = eventLine(/Implementor dispatched pass 1/);
  const returned = eventLine(/Implementor returned pass 1 commit/);
  const handoffGate = eventLine(/handoff-completeness gate pass 1/);
  const scopeGate = eventLine(/commit-scope gate pass 1/);
  const verdict = eventLine(/Evaluator verdict/);
  const movedDispatch =
    `${without(/Implementor dispatched pass 1/).trimEnd()}\n` +
    `- 2099-01-01T00:00:00+00:00 ${textOf(dispatched)}\n`;
  const lateGates =
    `${without(/(?:handoff-completeness|commit-scope) gate pass 1/).trimEnd()}\n` +
    `- 2099-01-01T00:00:00+00:00 ${textOf(handoffGate)}\n` +
    `- 2099-01-01T00:00:00+00:00 ${textOf(scopeGate)}\n`;
  const lateCorrection =
    `${without(/Evaluator verdict/).trimEnd()}\n` +
    `- 2099-01-01T00:00:00+00:00 ${textOf(verdict)}; late-logged correction\n`;
  const cases = [
    [without(/Implementor dispatched pass 1/), /Implementor dispatched pass bullet/],
    [movedDispatch, /Implementor returned pass commit bullet/],
    [without(/Implementor returned pass 1 commit/), /Implementor returned pass commit bullet/],
    [
      original.replace(
        `Implementor returned pass 1 commit ${implementation}`,
        `Implementor returned pass 1 commit ${"0".repeat(40)}`,
      ),
      /Implementor returned pass commit bullet/,
    ],
    [without(/handoff-completeness gate pass 1/), /passing handoff-completeness gate pass bullet/],
    [changeExit("handoff-completeness"), /passing handoff-completeness gate pass bullet/],
    [without(/commit-scope gate pass 1/), /passing commit-scope gate pass bullet/],
    [changeExit("commit-scope"), /passing commit-scope gate pass bullet/],
    [without(/Evaluator dispatched pass 1/), /Evaluator dispatched bullet/],
    [
      original.replace(
        /(Evaluator dispatched pass 1[^\n]*?)evaluation-1\.md/,
        "$1evaluation-2.md",
      ),
      /Evaluator dispatched bullet/,
    ],
    [lateGates, /Evaluator dispatched bullet/],
    [without(/Evaluator verdict/), /Evaluator verdict bullet/],
    [
      original.replace(
        "Evaluator verdict pass pass 1",
        "Evaluator verdict maybe pass 1",
      ),
      /Evaluator verdict bullet/,
    ],
    [
      original.replace(
        /(Evaluator verdict pass pass 1[^\n]*?)evaluation-1\.md/,
        "$1evaluation-2.md",
      ),
      /Evaluator verdict bullet/,
    ],
    [lateCorrection, /Evaluator verdict bullet/],
  ];
  for (const [changed, error] of cases) {
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "tool-record-check", run), error);
  }
  write(fx, `${run}/run.log`, original);
  ok(cli(fx, "tool-record-check", run));
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
});

test("tool record check enforces ordered single-bullet timestamps without mutation", () => {
  const { fx, run } = committedFullRun();
  const logPath = path.join(fx, `${run}/run.log`);
  const statePath = path.join(fx, `${run}/state.json`);
  const originalLog = fs.readFileSync(logPath, "utf8");
  const originalState = fs.readFileSync(statePath);
  const originalHead = g(fx, "rev-parse", "HEAD");
  const originalStatus = g(fx, "status", "--porcelain");
  const assertUnchanged = (expectedLog) => {
    assert.equal(fs.readFileSync(logPath, "utf8"), expectedLog);
    assert.ok(fs.readFileSync(statePath).equals(originalState));
    assert.equal(g(fx, "rev-parse", "HEAD"), originalHead);
    assert.equal(g(fx, "status", "--porcelain"), originalStatus);
  };

  const accepted = `${originalLog}- 2099-01-01T00:00:00+00:00 equal operational timestamp\n- 2099-01-01T00:00:00+00:00 equal operational timestamp again\n- 2099-01-01T00:00:01+00:00 later operational timestamp\n`;
  write(fx, `${run}/run.log`, accepted);
  ok(cli(fx, "tool-record-check", run));
  assert.equal(fs.readFileSync(logPath, "utf8"), accepted);

  for (const [changed, error] of [
    [
      `${originalLog}- 2000-01-01T00:00:00+00:00 out of order correction\n`,
      /out of order/,
    ],
    [originalLog.replace(/^- /m, "* "), /single Markdown bullet/],
    [originalLog.replace(/^- /m, "  - "), /single Markdown bullet/],
    [originalLog.replace(/^- /m, ""), /single Markdown bullet/],
    [
      `${originalLog}- 2026-02-30T12:00:00+01:00 invalid timestamp\n`,
      /invalid run timestamp/,
    ],
  ]) {
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "tool-record-check", run), error);
    assertUnchanged(changed);
  }
  write(fx, `${run}/run.log`, originalLog);
  ok(cli(fx, "tool-record-check", run));
});

test("tool record check rejects an out-of-order bullet before closeout", () => {
  const { fx, run, implementation } = committedFullRun();
  fs.appendFileSync(
    path.join(fx, `${run}/run.log`),
    "- 2000-01-01T00:00:00+00:00 out of order operational bullet\n",
  );
  const approval = approvalFor(fx, run, implementation);
  fails(cli(fx, "closeout", run, approval), /out of order/);
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  assert.equal(state(fx, run).outcome, undefined);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
});

function assertNoCloseout(fx, run, implementation) {
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  assert.equal(state(fx, run).outcome, undefined);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
}

function finalizedManualRecord(fx, run) {
  const sha = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  return `# Manual run

- 2026-12-03T12:00:00+0100 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:01:00+01:00 Implementor returned pass 1 commit ${sha}
- 2026-12-03T12:02:00+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:03:00+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:04:00+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:00+01:00 Evaluator verdict pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:10+01:00 ticket-branch preflight passed
- 2026-12-03T12:05:11+01:00 closeout readiness passed
- 2026-12-03T12:05:12+01:00 allowance probe passed
- 2026-12-03T12:05:13+01:00 closeout commit-scope gate passed; exit 0
- 2026-12-03T12:05:14+01:00 closeout committed ${sha}
- 2026-12-03T12:05:15+01:00 merge-message check passed
- 2026-12-03T12:06:00+01:00 Outcome: done

## SPEC CHANGE

None

## Metrics

- Implementor passes: 1 (recorded before this pause)
- Revise cycles: 0 (none so far)
- Evaluator passes: 1 (recorded before this pause)
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:06:00+01:00
- Token usage: estimate 1000
`;
}

test("manual record check validates counts and ordered evidence without rewriting a finalized log", () => {
  const { fx, run } = manualFixture();
  const content = finalizedManualRecord(fx, run);
  write(fx, `${run}/run.log`, content);
  write(fx, `${run}/heartbeat`, "retained heartbeat\n");
  const head = g(fx, "rev-parse", "HEAD");
  const status = g(fx, "status", "--porcelain");
  ok(cli(fx, "manual-record-check", run));
  assert.equal(fs.readFileSync(path.join(fx, run, "run.log"), "utf8"), content);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8"),
    "retained heartbeat\n",
  );
  assert.equal(g(fx, "rev-parse", "HEAD"), head);
  assert.equal(g(fx, "status", "--porcelain"), status);
  const rechecked = content.replace(
    "- 2026-12-03T12:06:00",
    "- 2026-12-03T12:05:30+01:00 commit-scope gate pass 1; exit 0\n- 2026-12-03T12:06:00",
  );
  write(fx, `${run}/run.log`, rechecked);
  ok(cli(fx, "manual-record-check", run));
});

test("manual done records require the ordered closeout evidence", () => {
  const { fx, run } = manualFixture();
  const valid = finalizedManualRecord(fx, run);
  write(fx, `${run}/run.log`, valid);
  ok(cli(fx, "manual-record-check", run));

  for (const [changed, error] of [
    [
      valid.replace("- 2026-12-03T12:05:10+01:00 ticket-branch preflight passed\n", ""),
      /ticket-branch preflight evidence/,
    ],
    [
      valid.replace("- 2026-12-03T12:05:12+01:00 allowance probe passed\n", ""),
      /allowance probe evidence/,
    ],
    [
      valid.replace(
        "- 2026-12-03T12:05:13+01:00 closeout commit-scope gate passed; exit 0",
        "- 2026-12-03T12:05:13+01:00 closeout commit-scope gate passed; exit 1",
      ),
      /closeout commit-scope gate evidence/,
    ],
    [
      valid.replace(
        "- 2026-12-03T12:05:14+01:00 closeout committed ",
        "- 2026-12-03T12:05:14+01:00 closeout committed none # ",
      ),
      /closeout commit SHA evidence/,
    ],
    [
      valid
        .replace(
          "- 2026-12-03T12:05:10+01:00 ticket-branch preflight passed",
          "- 2026-12-03T12:05:10+01:00 closeout readiness passed",
        )
        .replace(
          "- 2026-12-03T12:05:11+01:00 closeout readiness passed",
          "- 2026-12-03T12:05:11+01:00 ticket-branch preflight passed",
        ),
      /closeout readiness evidence/,
    ],
  ]) {
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "manual-record-check", run), error);
    assert.equal(fs.readFileSync(path.join(fx, `${run}/run.log`), "utf8"), changed);
  }
});

test("manual done records accept the allowance probe before closeout readiness", () => {
  const { fx, run } = manualFixture();
  const valid = finalizedManualRecord(fx, run);
  const probeFirst = valid
    .replace(
      "- 2026-12-03T12:05:11+01:00 closeout readiness passed",
      "- 2026-12-03T12:05:11+01:00 allowance probe passed",
    )
    .replace(
      "- 2026-12-03T12:05:12+01:00 allowance probe passed",
      "- 2026-12-03T12:05:12+01:00 closeout readiness passed",
    );
  write(fx, `${run}/run.log`, probeFirst);
  ok(cli(fx, "manual-record-check", run));

  const probeAfterGate = valid
    .replace("- 2026-12-03T12:05:12+01:00 allowance probe passed\n", "")
    .replace(
      "- 2026-12-03T12:05:14+01:00 closeout committed",
      "- 2026-12-03T12:05:13+01:00 allowance probe passed\n- 2026-12-03T12:05:14+01:00 closeout committed",
    );
  write(fx, `${run}/run.log`, probeAfterGate);
  fails(cli(fx, "manual-record-check", run), /closeout commit-scope gate evidence/);
});

test("manual record check accepts a same-folder paused-footer continuation", () => {
  const { fx, run } = manualFixture();
  const sha = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  write(fx, `${run}/human-acceptance.md`, humanAcceptanceRecord());
  const pause = `# Manual run

- 2026-12-03T12:00:00+01:00 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:01:00+01:00 Implementor returned pass 1 commit ${sha}
- 2026-12-03T12:02:00+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:03:00+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:04:00+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:00+01:00 Evaluator verdict awaiting-human 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:30+01:00 Human accepted; Outcome: awaiting-human

## SPEC CHANGE

None

## Metrics (paused at 2026-12-03T12:05:30+01:00)

- Implementor passes: 1
- Revise cycles: 0
- Evaluator passes: 1
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:05:30+01:00
- Token usage: estimate 1000

- 2026-12-03T12:06:00+01:00 Human decision continued the same run
- 2026-12-03T12:06:30+01:00 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:07:00+01:00 Implementor returned pass 1 commit ${sha}
- 2026-12-03T12:08:00+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:09:00+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:10:00+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:11:00+01:00 Evaluator verdict pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:11:10+01:00 ticket-branch preflight passed
- 2026-12-03T12:11:11+01:00 closeout readiness passed
- 2026-12-03T12:11:12+01:00 allowance probe passed
- 2026-12-03T12:11:13+01:00 closeout commit-scope gate passed; exit 0
- 2026-12-03T12:11:14+01:00 closeout committed ${sha}
- 2026-12-03T12:11:15+01:00 merge-message check passed
- 2026-12-03T12:12:00+01:00 Outcome: done

## SPEC CHANGE

None

## Metrics

- Implementor passes: 1
- Revise cycles: 0
- Evaluator passes: 1
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:12:00+01:00
- Token usage: estimate 1000
`;
  write(fx, `${run}/run.log`, pause);
  ok(cli(fx, "manual-record-check", run));
  for (const [label, malformed] of [
    ["bad paused heading", pause.replace("## Metrics (paused at 2026-12-03T12:05:30+01:00)", "## Metrics (paused at bad)")],
    ["invalid final outcome", pause.replace("- 2026-12-03T12:12:00+01:00 Outcome: done", "- 2026-12-03T12:12:00+01:00 Outcome: finished")],
    ["missing human decision", pause.replace("- 2026-12-03T12:06:00+01:00 Human decision continued the same run", "- 2026-12-03T12:06:00+01:00 Continuation text omitted")],
    ["missing post-pause dispatch", pause.replace(/- [^\n]*Implementor dispatched pass 1[^\n]*\n/, "")],
    ["malformed paused end", pause.replace("- End timestamp: 2026-12-03T12:05:30+01:00", "- End timestamp: 2026-12-03T12:06:00+01:00")],
    ["wrong prior outcome", pause.replace("- 2026-12-03T12:05:30+01:00 Human accepted; Outcome: awaiting-human", "- 2026-12-03T12:05:30+01:00 Outcome: stopped")],
  ]) {
    write(fx, `${run}/run.log`, malformed);
    const result = cli(fx, "manual-record-check", run);
    assert.notEqual(result.status, 0, `malformed continuation passed: ${label}`);
  }
});

test("manual record check validates multiple numbered pauses and only post-response passes", () => {
  const { fx, run } = manualFixture();
  const sha = g(fx, "rev-parse", "HEAD");
  for (let pass = 1; pass <= 3; pass += 1) {
    write(fx, `${run}/handoff-${pass}.md`, HANDOFF);
    write(fx, `${run}/evaluation-${pass}.md`, "Pass\n");
  }
  write(fx, `${run}/human-acceptance.md`, humanAcceptanceRecord());
  write(
    fx,
    `${run}/human-acceptance-2.md`,
    humanAcceptanceRecord("human-acceptance.md"),
  );
  const log = `# Manual run

- 2026-12-03T12:00:00+01:00 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:01:00+01:00 Implementor returned pass 1 commit ${sha}
- 2026-12-03T12:02:00+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:03:00+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:04:00+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:00+01:00 Evaluator verdict awaiting-human 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:30+01:00 Human acceptance; Outcome: awaiting-human

## SPEC CHANGE

First pause.

## Metrics (paused at 2026-12-03T12:05:30+01:00)

- Implementor passes: 1 (before first pause)
- Revise cycles: 0 (before first pause)
- Evaluator passes: 1 (before first pause)
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:05:30+01:00
- Token usage: estimate 1000

- 2026-12-03T12:06:00+01:00 Human decision continued after the first pause
- 2026-12-03T12:06:30+01:00 Implementor dispatched pass 2; artifact ${run}/handoff-2.md
- 2026-12-03T12:07:00+01:00 Implementor returned pass 2 commit ${sha}
- 2026-12-03T12:07:30+01:00 handoff-completeness gate pass 2; exit 0
- 2026-12-03T12:08:00+01:00 commit-scope gate pass 2; exit 0
- 2026-12-03T12:08:30+01:00 Evaluator dispatched pass 2; artifact ${run}/evaluation-2.md
- 2026-12-03T12:09:00+01:00 Evaluator verdict awaiting-human 2; artifact ${run}/evaluation-2.md
- 2026-12-03T12:09:30+01:00 Owner response; Outcome: awaiting-human

## SPEC CHANGE

Second pause.

## Metrics (paused at 2026-12-03T12:09:30+01:00)

- Implementor passes: 2 (passes dispatched so far)
- Revise cycles: 1 (revision dispatched)
- Evaluator passes: 2 (passes dispatched so far)
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:09:30+01:00
- Token usage: estimate 2000

- 2026-12-03T12:10:00+01:00 Human decision continued after the second pause
- 2026-12-03T12:10:30+01:00 Implementor dispatched pass 3; artifact ${run}/handoff-3.md
- 2026-12-03T12:11:00+01:00 Implementor returned pass 3 commit ${sha}
- 2026-12-03T12:11:30+01:00 handoff-completeness gate pass 3; exit 0
- 2026-12-03T12:12:00+01:00 commit-scope gate pass 3; exit 0
- 2026-12-03T12:12:30+01:00 Evaluator dispatched pass 3; artifact ${run}/evaluation-3.md
- 2026-12-03T12:13:00+01:00 Evaluator verdict pass 3; artifact ${run}/evaluation-3.md
- 2026-12-03T12:13:10+01:00 ticket-branch preflight passed
- 2026-12-03T12:13:11+01:00 closeout readiness passed
- 2026-12-03T12:13:12+01:00 allowance probe passed
- 2026-12-03T12:13:13+01:00 closeout commit-scope gate passed; exit 0
- 2026-12-03T12:13:14+01:00 closeout committed ${sha}
- 2026-12-03T12:13:15+01:00 merge-message check passed
- 2026-12-03T12:14:00+01:00 Outcome: done

## SPEC CHANGE

Final change.

## Metrics

- Implementor passes: 3
- Revise cycles: 2
- Evaluator passes: 3
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:14:00+01:00
- Token usage: estimate 3000
`;
  write(fx, `${run}/run.log`, log);
  ok(cli(fx, "manual-record-check", run));

  fs.unlinkSync(path.join(fx, `${run}/human-acceptance-2.md`));
  fails(
    cli(fx, "manual-record-check", run),
    /one numbered human-acceptance record/,
  );
  write(
    fx,
    `${run}/human-acceptance-2.md`,
    humanAcceptanceRecord("not-the-prior-record.md"),
  );
  fails(cli(fx, "manual-record-check", run), /malformed pause record/);
});

test("manual record check accepts gate-label capitalization but rejects a wrong gate, pass or result", () => {
  const { fx, run } = manualFixture();
  const content = finalizedManualRecord(fx, run).replace(
    "handoff-completeness gate pass 1",
    "Handoff-completeness gate Pass 1",
  );
  write(fx, `${run}/run.log`, content);
  ok(cli(fx, "manual-record-check", run));

  for (const [changed, error] of [
    [
      content.replace(
        "Handoff-completeness gate Pass 1",
        "Handoff-complete gate Pass 1",
      ),
      /subsequent handoff-completeness gate bullet/,
    ],
    [
      content.replace("gate Pass 1; exit 0", "gate Pass 2; exit 0"),
      /subsequent handoff-completeness gate bullet/,
    ],
    [
      content.replace("gate Pass 1; exit 0", "gate Pass 1; exit 1"),
      /preceding successful handoff-completeness evidence/,
    ],
  ]) {
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "manual-record-check", run), error);
  }
});

test("manual record check rejects stale counts, missing events, malformed footers and symlinked artifacts", () => {
  const { fx, run } = manualFixture();
  const content = finalizedManualRecord(fx, run);
  for (const [before, after, error] of [
    ["Evaluator passes: 1", "Evaluator passes: 2", /count does not match/],
    ["Evaluator dispatched", "Reviewer dispatched", /ordered dispatch/],
    ["handoff-completeness", "other-gate", /handoff-completeness gate bullet/],
    [
      "commit-scope gate pass 1; exit 0",
      "commit-scope gate pass 1; exit 1",
      /preceding successful/,
    ],
    ["2026-12-03T12:04:00", "2026-12-03T12:00:00", /out of order/],
    ["- 2026-12-03T12:04:00", "2026-12-03T12:04:00", /single Markdown bullet/],
    [
      "- 2026-12-03T12:04:00",
      "  - 2026-12-03T12:04:00",
      /single Markdown bullet/,
    ],
    ["Outcome: done", "finished", /explicit Outcome/],
    ["## SPEC CHANGE", "## Other", /SPEC CHANGE/],
    ["estimate 1000", "1000", /labelled estimate/],
    ["2026-12-03T12:06:00", "2026-02-30T12:06:00", /invalid run timestamp/],
    ["## Metrics", "## Metrics (paused at timestamp)", /invalid paused Metrics|single-segment/],
  ]) {
    const changed = content.replace(before, after);
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "manual-record-check", run), error);
    assert.equal(
      fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
      changed,
    );
  }
  write(fx, `${run}/run.log`, content);
  fs.unlinkSync(path.join(fx, run, "evaluation-1.md"));
  fs.symlinkSync("handoff-1.md", path.join(fx, run, "evaluation-1.md"));
  fails(cli(fx, "manual-record-check", run), /symlinked pass artifact/);
});

test("manual record check accepts a pre-dispatch stop and rejects events after its footer", () => {
  const { fx, run } = manualFixture();
  const content = `# Stopped run

- 2026-12-03T12:00:00Z scope readiness failed; Outcome: stopped

## SPEC CHANGE

None

## Metrics

- Implementor passes: 0
- Revise cycles: 0
- Evaluator passes: 0
- Start: 2026-12-03T12:00:00Z
- End: 2026-12-03T12:00:00Z
- Token figure (estimate): not collected
`;
  write(fx, `${run}/run.log`, content);
  ok(cli(fx, "manual-record-check", run));
  write(
    fx,
    `${run}/run.log`,
    `${content}\n- 2026-12-03T12:01:00Z late event\n`,
  );
  fails(cli(fx, "manual-record-check", run), /events must precede/);
});

function mergedManualFixture({
  missingTrailer = false,
  changedMergeTree = false,
} = {}) {
  const { fx, run } = manualFixture();
  const baseline = g(fx, "rev-parse", "HEAD");
  write(fx, "README.md", "# Accepted implementation\n");
  g(fx, "add", "README.md");
  g(
    fx,
    "commit",
    "-q",
    "-m",
    missingTrailer ? "Implement" : `Implement\n\n${TRAILER}`,
  );
  const closeout = g(fx, "rev-parse", "HEAD");
  const message = `Merge Dev-T1\n\n## What's changed\n\nNo user-facing changes described.\n\n${TRAILER}\n`;
  write(fx, `${run}/merge-message.txt`, message);
  g(fx, "switch", "-q", "main");
  g(fx, "merge", "-q", "--no-ff", "--no-commit", "Dev-T1");
  if (changedMergeTree) {
    write(fx, "README.md", "# Unreviewed merge change\n");
    g(fx, "add", "README.md");
  }
  g(fx, "commit", "-q", "-m", message);
  const merge = g(fx, "rev-parse", "HEAD");
  const args = [
    "manual-merge-check",
    run,
    "main",
    baseline,
    closeout,
    merge,
    "merge-message.txt",
  ];
  return { fx, run, args, merge, baseline, message };
}

test("manual merge check verifies pinned topology, tree, message and trailers without mutation", () => {
  const { fx, run, args, merge, baseline, message } = mergedManualFixture();
  const before = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  ok(cli(fx, ...args));
  assert.equal(g(fx, "rev-parse", "HEAD"), merge);
  assert.equal(g(fx, "status", "--porcelain"), "");
  assert.equal(fs.readFileSync(path.join(fx, run, "run.log"), "utf8"), before);

  write(
    fx,
    `${run}/merge-message.txt`,
    message.replace("No user-facing", "Different"),
  );
  fails(cli(fx, ...args), /reviewed message do not match/);
  for (const invalid of [
    message.replace(
      "## What's changed",
      "## Release notes\n\n## What's changed",
    ),
    message.replace(
      "## What's changed",
      "# Release notes\n\n## What's changed",
    ),
  ]) {
    write(fx, `${run}/merge-message.txt`, invalid);
    fails(cli(fx, ...args), /first release-note heading/);
  }
  write(fx, `${run}/merge-message.txt`, message);
  const wrongBaseline = [...args];
  wrongBaseline[3] = args[4];
  fails(cli(fx, ...wrongBaseline), /parents, ancestry/);
  const abbreviated = [...args];
  abbreviated[3] = baseline.slice(0, 7);
  fails(cli(fx, ...abbreviated), /full commit SHAs/);
  write(fx, "unexpected.txt", "unexpected\n");
  fails(cli(fx, ...args), /clean checkout/);
  fs.unlinkSync(path.join(fx, "unexpected.txt"));
  g(fx, "branch", "-f", "Dev-T1", baseline);
  fails(cli(fx, ...args), /pinned branch tips/);
});

test("manual merge message check validates structure without changing Git or run records", () => {
  const { fx, run, message } = mergedManualFixture();
  const before = {
    head: g(fx, "rev-parse", "HEAD"),
    status: g(fx, "status", "--porcelain"),
    log: fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    heartbeat: fs.existsSync(path.join(fx, run, "heartbeat"))
      ? fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8")
      : null,
  };
  ok(cli(fx, "manual-merge-message-check", run, "merge-message.txt"));
  assert.equal(g(fx, "rev-parse", "HEAD"), before.head);
  assert.equal(g(fx, "status", "--porcelain"), before.status);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    before.log,
  );
  assert.equal(
    fs.existsSync(path.join(fx, run, "heartbeat"))
      ? fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8")
      : null,
    before.heartbeat,
  );

  for (const invalid of [
    message.replace("Merge Dev-T1", "Merge Dev-T2"),
    message.replace(
      "## What's changed",
      "## Release notes\n\n## What's changed",
    ),
    message.replace(
      "## What's changed",
      "# Release notes\n\n## What's changed",
    ),
    message.replace(`\n\n${TRAILER}\n`, "\n"),
  ]) {
    write(fx, `${run}/merge-message.txt`, invalid);
    fails(
      cli(fx, "manual-merge-message-check", run, "merge-message.txt"),
      /reviewed merge message requires/,
    );
  }
  write(fx, `${run}/merge-message.txt`, message);
  fails(
    cli(fx, "manual-merge-message-check", run, "../message.txt"),
    /run-local message filename/,
  );
  fs.symlinkSync("merge-message.txt", path.join(fx, run, "linked-message.txt"));
  fails(
    cli(fx, "manual-merge-message-check", run, "linked-message.txt"),
    /symlink/i,
  );
});

test("manual merge check rejects missing trailers and escaped or symlinked message files", () => {
  const { fx, run, args } = mergedManualFixture({ missingTrailer: true });
  fails(cli(fx, ...args), /without the required Co-authored-by/);
  fails(
    cli(fx, ...args.slice(0, -1), "../message.txt"),
    /run-local message filename/,
  );
  fs.symlinkSync("merge-message.txt", path.join(fx, run, "linked-message.txt"));
  fails(cli(fx, ...args.slice(0, -1), "linked-message.txt"), /symlink/i);
});

test("manual merge checks accept a valid continuation record and reject final or malformed records", () => {
  const { fx, run, args, message } = mergedManualFixture();
  const continued = `# Manual run

- 2026-12-03T12:00:00+01:00 Evaluator verdict awaiting-human 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:01:00+01:00 Outcome: awaiting-human

## SPEC CHANGE

None

## Metrics (paused at 2026-12-03T12:01:00+01:00)

- Implementor passes: 1
- Revise cycles: 0
- Evaluator passes: 1
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:01:00+01:00
- Token usage: estimate 1000

- 2026-12-03T12:02:00+01:00 Human decision continued the same run
- 2026-12-03T12:02:30+01:00 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:02:45+01:00 Implementor returned pass 1 commit ${args[4]}
- 2026-12-03T12:02:50+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:02:55+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:02:58+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:03:00+01:00 Evaluator verdict pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:03:10+01:00 ticket-branch preflight passed
- 2026-12-03T12:03:11+01:00 closeout readiness passed
- 2026-12-03T12:03:12+01:00 allowance probe passed
- 2026-12-03T12:03:13+01:00 closeout commit-scope gate passed; exit 0
- 2026-12-03T12:03:14+01:00 closeout committed ${args[4]}
- 2026-12-03T12:03:15+01:00 merge-message check passed
- 2026-12-03T12:04:00+01:00 Outcome: done

## SPEC CHANGE

None

## Metrics

- Implementor passes: 1
- Revise cycles: 0
- Evaluator passes: 1
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:04:00+01:00
- Token usage: estimate 1000
`;
  write(fx, `${run}/run.log`, continued);
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  write(fx, `${run}/human-acceptance.md`, humanAcceptanceRecord());
  ok(cli(fx, "manual-merge-message-check", run, "merge-message.txt"));
  ok(cli(fx, ...args));

  write(
    fx,
    `${run}/run.log`,
    continued.replace("- 2026-12-03T12:04:00+01:00 Outcome: done", "- 2026-12-03T12:04:00+01:00 Outcome: stopped"),
  );
  fails(cli(fx, "manual-merge-message-check", run, "merge-message.txt"), /final done outcome/);

  const footerStart = continued.lastIndexOf(
    "\n## SPEC CHANGE\n\nNone\n\n## Metrics\n",
  );
  const preFooter = continued.slice(0, footerStart + 1);
  write(fx, `${run}/run.log`, preFooter);
  ok(cli(fx, "manual-merge-message-check", run, "merge-message.txt"));
  ok(cli(fx, ...args));

  write(
    fx,
    `${run}/run.log`,
    preFooter.replace("paused at 2026-12-03T12:01:00+01:00", "paused at not-a-time"),
  );
  fails(
    cli(fx, "manual-merge-message-check", run, "merge-message.txt"),
    /invalid paused Metrics timestamp/,
  );

  write(
    fx,
    `${run}/run.log`,
    continued.replace(
      "\n## SPEC CHANGE\n\nNone\n\n## Metrics\n",
      "\n## SPEC CHANGE\n\n\n## Metrics\n",
    ),
  );
  fails(
    cli(fx, "manual-merge-message-check", run, "merge-message.txt"),
    /nonempty final SPEC CHANGE/,
  );
});

test("manual merge check rejects a clean merge whose tree differs from the accepted ticket tip", () => {
  const { fx, args } = mergedManualFixture({ changedMergeTree: true });
  assert.equal(g(fx, "status", "--porcelain"), "");
  fails(cli(fx, ...args), /parents, ancestry, tree or reviewed message/);
});

test("manual events append a timestamp and update the heartbeat without altering a finalized log", () => {
  const { fx, run } = manualFixture();
  ok(cli(fx, "manual-event", run, "Evaluator dispatched pass 1"));
  const log = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  const heartbeat = fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8");
  assert.match(log, /- \d{4}-\d\d-\d\dT.* Evaluator dispatched pass 1\n$/);
  assert.ok(log.endsWith(`- ${heartbeat}`));
  fails(cli(fx, "manual-event", run, "two\nlines"), /one non-empty line/);
  fs.appendFileSync(path.join(fx, run, "run.log"), "\n## Metrics\n");
  fails(cli(fx, "manual-event", run, "late event"), /no final footer/);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8"),
    heartbeat,
  );

  const continuation = manualFixture();
  write(
    continuation.fx,
    `${continuation.run}/run.log`,
    `# Continued run

## SPEC CHANGE

Paused section.

## Metrics (paused at 2026-12-03T12:00:00+01:00)

- Implementor passes: 1
`,
  );
  ok(cli(continuation.fx, "manual-event", continuation.run, "Owner response"));
});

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

test("manual handoff gate records pass and failure before returning", () => {
  const { fx, run } = manualFixture();
  ok(cli(fx, "manual-event", run, "Earlier event before the gate"));
  const beforePass = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  const passed = cli(fx, "manual-handoff-gate", run, "1");
  ok(passed);
  assert.match(passed.out, /handoff-completeness gate pass 1/);
  const firstLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  const passEvent =
    /^- (\S+) handoff-completeness gate pass 1: java harness\/gates\/handoff-complete\.java harness\/runs\/Dev-T1-20261203-1250\/handoff-1\.md; exit 0; output: OK: handoff note complete$/m.exec(
      firstLog,
    );
  assert.ok(passEvent, firstLog);
  assertValidRunTimestamp(passEvent[1]);
  assert.ok(firstLog.startsWith(beforePass), firstLog);
  assert.equal(firstLog, `${beforePass}${passEvent[0]}\n`);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8"),
    `${passEvent[0].replace(/^- /, "")}\n`,
  );

  const beforeFailure = firstLog;
  write(fx, `${run}/handoff-2.md`, "## What's uncertain\nIncomplete.\n");
  const failed = cli(fx, "manual-handoff-gate", run, "2");
  assert.equal(failed.status, 1, failed.out);
  assert.match(failed.out, /handoff-completeness gate failed \(exit 1\)/);
  const log = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  const failEvent =
    /^- (\S+) handoff-completeness gate pass 2: java harness\/gates\/handoff-complete\.java harness\/runs\/Dev-T1-20261203-1250\/handoff-2\.md; exit 1; output: FAIL: expected exactly these level-two headings in order: \[## What was done, ## What was verified, ## What's uncertain\]; found: \[## What's uncertain\]$/m.exec(
      log,
    );
  assert.ok(failEvent, log);
  assertValidRunTimestamp(failEvent[1]);
  assert.ok(log.startsWith(beforeFailure), log);
  assert.equal(log, `${beforeFailure}${failEvent[0]}\n`);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8"),
    `${failEvent[0].replace(/^- /, "")}\n`,
  );
  assert.ok(
    log.endsWith(
      `- ${fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8")}`,
    ),
  );
});

test("manual manifests are derived from the pass commits and run the declared scope gate", () => {
  const { fx, run } = manualFixture();
  const entry = g(fx, "rev-parse", "HEAD");
  write(fx, "README.md", "# Implementation\n");
  g(fx, "add", "README.md");
  g(fx, "commit", "-q", "-m", "implement");
  const final = g(fx, "rev-parse", "HEAD");
  ok(cli(fx, "manual-manifest", run, "1", entry, final));
  assert.equal(
    fs.readFileSync(path.join(fx, run, "changed-paths-1.txt"), "utf8"),
    "README.md\n",
  );
  assert.match(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /commit-scope gate pass 1: java harness\/gates\/commit-scope.java .*; exit 0/,
  );
  fails(cli(fx, "manual-manifest", run, "1", entry, final), /already exists/);
  ok(cli(fx, "manual-manifest", run, "2", final, final));
  assert.equal(
    fs.readFileSync(path.join(fx, run, "changed-paths-2.txt"), "utf8"),
    "",
  );

  write(fx, "harness/roles/forbidden.md", "out of scope\n");
  g(fx, "add", "harness/roles/forbidden.md");
  g(fx, "commit", "-q", "-m", "out of scope");
  fails(
    cli(fx, "manual-manifest", run, "3", final, g(fx, "rev-parse", "HEAD")),
    /commit-scope gate failed/,
  );
  assert.match(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /commit-scope gate pass 3: .*; exit 1/,
  );
  assert.equal(
    fs.readFileSync(path.join(fx, run, "changed-paths-3.txt"), "utf8"),
    "harness/roles/forbidden.md\n",
  );
});

test("manual manifests include both rename paths", () => {
  const { fx, run } = manualFixture();
  const entry = g(fx, "rev-parse", "HEAD");
  g(
    fx,
    "mv",
    "backend/src/main/java/Old.java",
    "backend/src/main/java/New.java",
  );
  g(fx, "commit", "-q", "-m", "rename");
  ok(cli(fx, "manual-manifest", run, "1", entry, g(fx, "rev-parse", "HEAD")));
  assert.deepEqual(
    fs
      .readFileSync(path.join(fx, run, "changed-paths-1.txt"), "utf8")
      .trim()
      .split("\n")
      .sort(),
    ["backend/src/main/java/New.java", "backend/src/main/java/Old.java"],
  );
});

test("manual status updates only the ticket row and refuses unrelated plan changes", () => {
  const { fx, run } = manualFixture();
  const planPath = path.join(fx, "harness/plan.md");
  const baseline = fs.readFileSync(planPath, "utf8");
  write(fx, "harness/plan.md", baseline.replace("Second", "Other title"));
  fails(cli(fx, "manual-status", run, "in-progress"), /changes beyond/);
  assert.match(fs.readFileSync(planPath, "utf8"), /Other title/);
  write(fx, "harness/plan.md", baseline);
  write(fx, "harness/plan.md", baseline.replace("Second", "Staged title"));
  g(fx, "add", "harness/plan.md");
  fails(
    cli(fx, "manual-status", run, "in-progress"),
    /plan has staged changes/,
  );
  assert.match(
    g(fx, "diff", "--cached", "--", "harness/plan.md"),
    /Staged title/,
  );
  g(fx, "reset", "-q", "HEAD", "--", "harness/plan.md");
  write(fx, "harness/plan.md", baseline);
  ok(cli(fx, "manual-status", run, "in-progress"));
  assert.equal(
    fs.readFileSync(planPath, "utf8"),
    baseline.replace("| to-do | First |", "| in-progress | First |"),
  );
  fails(cli(fx, "manual-status", run, "done"), /manual status must/);
  ok(cli(fx, "manual-status", run, "failed"));
  assert.equal(
    fs.readFileSync(planPath, "utf8"),
    baseline.replace("| to-do | First |", "| failed | First |"),
  );
  assert.match(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /in-progress -> failed/,
  );
});

test("manual status ignores mentions in other ledger rows but rejects duplicate identities", () => {
  const { fx, run } = manualFixture();
  const planPath = path.join(fx, "harness/plan.md");
  const plan = fs.readFileSync(planPath, "utf8");
  write(
    fx,
    "harness/plan.md",
    `${plan}\n### Checks\n\n| Check | Findings |\n| --- | --- |\n| Check | mentions Dev-T1 |\n`,
  );
  g(fx, "add", "harness/plan.md");
  g(fx, "commit", "-q", "-m", "add mention");
  ok(cli(fx, "manual-status", run, "in-progress"));
  write(
    fx,
    "harness/plan.md",
    `${fs.readFileSync(planPath, "utf8")}| [Dev-T1](tickets/Dev-T1.md) | to-do | First | |\n`,
  );
  fails(cli(fx, "manual-status", run, "failed"), /exactly one row/);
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

test("ordinary Markdown paths are accepted and their contents are fingerprinted", () => {
  const file = "backend/src/bugs-and-ideas.md";
  const fx = fixture({ profile: { ...LIGHT, paths: [file] } });
  write(fx, file, "first\n");
  g(fx, "add", "--", file);
  g(fx, "commit", "-q", "-m", "add fixture");
  ok(cli(fx, "route", "Dev-T1"));
  const run = begin(fx);
  const timestamp = new Date("2020-01-01T00:00:00Z");
  write(fx, file, "other\n");
  fs.utimesSync(path.join(fx, file), timestamp, timestamp);
  ok(cli(fx, "check", run));
  write(fx, file, "third\n");
  fs.utimesSync(path.join(fx, file), timestamp, timestamp);
  fails(cli(fx, "commit", run, "Edit fixture"), /repository inputs changed/);
});

test("manual commit adds the trailer to the reviewed index without staging other changes", () => {
  const fx = fixture();
  write(fx, "README.md", "# Staged\n");
  g(fx, "add", "--", "README.md");
  write(fx, "backend/build.gradle", "// unstaged\n");
  ok(cli(fx, "commit-staged", "Update the fixture\n\nExplain the change."));
  assert.equal(
    g(fx, "log", "-1", "--format=%B"),
    `Update the fixture\n\nExplain the change.\n\n${TRAILER}`,
  );
  assert.equal(g(fx, "show", "--format=", "--name-only", "HEAD"), "README.md");
  assert.equal(g(fx, "diff", "--name-only"), "backend/build.gradle");

  write(fx, "README.md", "# Another change\n");
  g(fx, "add", "--", "README.md");
  ok(cli(fx, "commit-staged", `Update again\n\n${TRAILER}`));
  assert.equal(g(fx, "log", "-1", "--format=%B"), `Update again\n\n${TRAILER}`);
  fails(cli(fx, "commit-staged", "Nothing staged"), /no staged changes/);

  write(fx, "README.md", "# Final change\n");
  g(fx, "add", "--", "README.md");
  ok(cli(fx, "commit-staged", `Update once more\n${TRAILER}`));
  assert.equal(
    g(fx, "log", "-1", "--format=%B"),
    `Update once more\n\n${TRAILER}`,
  );
});

test("manual commit rejects an active merge before changing the index", () => {
  const fx = fixture();
  write(fx, "README.md", "# Staged\n");
  g(fx, "add", "--", "README.md");
  const before = g(fx, "rev-parse", "HEAD");
  write(fx, ".git/MERGE_HEAD", `${before}\n`);
  fails(cli(fx, "commit-staged", "Update fixture"), /merge in progress/);
  assert.equal(g(fx, "rev-parse", "HEAD"), before);
  assert.equal(g(fx, "diff", "--cached", "--name-only"), "README.md");
});

test("manual commit reports a hook that changes the required message", () => {
  const fx = fixture();
  write(fx, "README.md", "# Changed\n");
  g(fx, "add", "--", "README.md");
  write(
    fx,
    ".git/hooks/commit-msg",
    '#!/bin/sh\nprintf "Changed by hook\\n" > "$1"\n',
    0o755,
  );
  fails(
    cli(fx, "commit-staged", "Update fixture"),
    /commit [a-f0-9]+ failed verification/,
  );
  assert.equal(g(fx, "log", "-1", "--format=%B"), "Changed by hook");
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

test("closeout repairs declared open and completed referring ticket links", () => {
  const extra =
    "### Scope-gate allowances\n\nAdditional Orchestrator-closeout-only paths:\n\n- `harness/tickets/Dev-T2.md`\n- `harness/tickets/done/Dev-T3.md`\n\n";
  const fx = fixture({
    ticket: ticketText("Dev-T1", "First", FULL, extra),
    other:
      "See [first link](Dev-T1.md), [plan](../plan.md), [web](https://x.test/a.md), `[code](Dev-T1.md)`.\n\n```md\n[fenced](Dev-T1.md)\n```\n\n",
  });
  write(
    fx,
    "harness/tickets/done/Dev-T3.md",
    "# Dev-T3. Completed\n\nSee [moved](../Dev-T1.md), [plan](../../plan.md), `[code](../Dev-T1.md)`.\n\n```md\n[fenced](../Dev-T1.md)\n```\n",
  );
  g(fx, "add", "--", "harness/tickets/done/Dev-T3.md");
  g(fx, "commit", "-q", "-m", "Seed completed ticket");
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nFull.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README in full lane"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  ok(cli(fx, "closeout", run, approvalFor(fx, run, implementation)));
  const openText = fs.readFileSync(
    path.join(fx, "harness/tickets/Dev-T2.md"),
    "utf8",
  );
  assert.match(
    openText,
    /See \[first link\]\(done\/Dev-T1\.md\), \[plan\]\(\.\.\/plan\.md\), \[web\]\(https:\/\/x\.test\/a\.md\), `\[code\]\(Dev-T1\.md\)`\./,
  );
  assert.match(openText, /\[fenced\]\(Dev-T1\.md\)/);
  const closedText = fs.readFileSync(
    path.join(fx, "harness/tickets/done/Dev-T3.md"),
    "utf8",
  );
  assert.match(
    closedText,
    /See \[moved\]\(Dev-T1\.md\), \[plan\]\(\.\.\/\.\.\/plan\.md\), `\[code\]\(\.\.\/Dev-T1\.md\)`\./,
  );
  assert.match(closedText, /\[fenced\]\(\.\.\/Dev-T1\.md\)/);
  const closeout = g(fx, "rev-parse", "Dev-T1");
  const closeoutPaths = g(
    fx,
    "diff",
    "--name-only",
    "--no-renames",
    implementation,
    closeout,
  )
    .split("\n")
    .filter(Boolean)
    .sort();
  assert.deepEqual(
    closeoutPaths,
    [
      "harness/plan.md",
      "harness/tickets/Dev-T1.md",
      "harness/tickets/Dev-T2.md",
      "harness/tickets/done/Dev-T1.md",
      "harness/tickets/done/Dev-T3.md",
    ].sort(),
  );
  const manifest = JSON.parse(
    fs.readFileSync(path.join(fx, run, "closeout-manifest.json"), "utf8"),
  );
  assert.deepEqual(manifest.closeoutPaths, closeoutPaths);
  assert.equal(state(fx, run).outcome, "done");
});

test("closeout refuses undeclared completed ticket links before mutation", () => {
  const fx = fixture({
    ticket: ticketText("Dev-T1", "First", FULL),
  });
  write(
    fx,
    "harness/tickets/done/Dev-T3.md",
    "# Dev-T3. Completed\n\nSee [moved](../Dev-T1.md).\n",
  );
  g(fx, "add", "--", "harness/tickets/done/Dev-T3.md");
  g(fx, "commit", "-q", "-m", "Seed completed ticket");
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nFull.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README in full lane"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  const approval = approvalFor(fx, run, implementation);
  const before = fs.readFileSync(
    path.join(fx, "harness/tickets/done/Dev-T3.md"),
    "utf8",
  );
  const result = cli(fx, "closeout", run, approval);
  fails(result, /harness\/tickets\/done\/Dev-T3\.md/);
  fails(result, /links to Dev-T1/);
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  const current = state(fx, run);
  assert.equal(current.status, "committed");
  assert.notEqual(current.outcome, "done");
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
  assert.equal(
    fs.readFileSync(path.join(fx, "harness/tickets/done/Dev-T3.md"), "utf8"),
    before,
  );
});

test("closeout refuses unrepairable declared referring links before mutation", () => {
  const extra =
    "### Scope-gate allowances\n\nAdditional Orchestrator-closeout-only paths:\n\n- `harness/tickets/Dev-T2.md`\n\n";
  const fx = fixture({
    ticket: ticketText("Dev-T1", "First", FULL, extra),
    other: 'See <a href="Dev-T1.md">first</a>.\n\n',
  });
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nFull.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README in full lane"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  const approval = approvalFor(fx, run, implementation);
  const before = fs.readFileSync(
    path.join(fx, "harness/tickets/Dev-T2.md"),
    "utf8",
  );
  const result = cli(fx, "closeout", run, approval);
  fails(result, /manual full lane/);
  fails(result, /harness\/tickets\/Dev-T2\.md/);
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  assert.equal(state(fx, run).status, "committed");
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
  assert.equal(
    fs.readFileSync(path.join(fx, "harness/tickets/Dev-T2.md"), "utf8"),
    before,
  );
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
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, impl, "pass");
  fails(cli(fx, "closeout", run), /requires an approval/);
  const approve = (name, value) => {
    write(fx, `${run}/${name}`, JSON.stringify(value));
    return path.join(run, name);
  };
  const good = {
    ticket: "Dev-T1",
    ticketHash: state(fx, run).ticketHash,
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

test("full closeout commits checked new and updated learning topics separately", () => {
  const { fx, run, baseline, implementation } = committedFullRun();
  const implementationPaths = g(
    fx,
    "diff",
    "--name-only",
    "--no-renames",
    baseline,
    implementation,
  )
    .split("\n")
    .filter(Boolean);
  assert.deepEqual(implementationPaths, ["README.md"]);
  assert.equal(
    g(fx, "show", `${implementation}:learnings/existing-topic.md`),
    "# Existing topic\n\nOriginal bytes.",
  );

  const newBytes = Buffer.from("# New topic\n\nChecked new content.\n");
  const updatedBytes = Buffer.from(
    "# Existing topic\n\nChecked updated content.\n",
  );
  write(fx, "learnings/new-topic.md", newBytes);
  write(fx, "learnings/existing-topic.md", updatedBytes);
  ok(cli(fx, "check", run));

  const checkedState = state(fx, run);
  const evidencePath = path.join(
    fx,
    run,
    checkedState.check.learningTopics.path,
  );
  const evidence = JSON.parse(fs.readFileSync(evidencePath, "utf8"));
  assert.deepEqual(
    evidence.topics.map((topic) => topic.path),
    ["learnings/existing-topic.md", "learnings/new-topic.md"],
  );
  assert.deepEqual(
    evidence.topics.map((topic) => Buffer.from(topic.bytesBase64, "base64")),
    [updatedBytes, newBytes],
  );
  const formatLog = fs.readFileSync(
    path.join(fx, run, "check-2/01-format-markdown-check.log"),
    "utf8",
  );
  assert.match(formatLog, /learnings\/existing-topic\.md/);
  assert.match(formatLog, /learnings\/new-topic\.md/);

  ok(
    cli(
      fx,
      "closeout",
      run,
      approvalFor(fx, run, implementation),
    ),
  );
  const closeout = g(fx, "rev-parse", "Dev-T1");
  const closeoutPaths = g(
    fx,
    "diff",
    "--name-only",
    "--no-renames",
    implementation,
    closeout,
  )
    .split("\n")
    .filter(Boolean)
    .sort();
  assert.deepEqual(
    closeoutPaths,
    [
      "harness/plan.md",
      "harness/tickets/Dev-T1.md",
      "harness/tickets/done/Dev-T1.md",
      "learnings/existing-topic.md",
      "learnings/new-topic.md",
    ].sort(),
  );
  assert.equal(
    g(fx, "rev-list", "--parents", "-n", "1", closeout),
    `${closeout} ${implementation}`,
  );
  assert.match(g(fx, "log", "-1", "--format=%B", closeout), /Co-authored-by: Copilot/);
  assert.equal(
    g(fx, "show", `${closeout}:learnings/new-topic.md`),
    newBytes.toString("utf8").trimEnd(),
  );
  assert.equal(
    g(fx, "show", `${closeout}:learnings/existing-topic.md`),
    updatedBytes.toString("utf8").trimEnd(),
  );

  const manifest = JSON.parse(
    fs.readFileSync(path.join(fx, run, "closeout-manifest.json"), "utf8"),
  );
  assert.equal(manifest.implementationSha, implementation);
  assert.deepEqual(manifest.closeoutPaths, closeoutPaths);
  assert.deepEqual(
    manifest.learningTopics.map((topic) => topic.path),
    ["learnings/existing-topic.md", "learnings/new-topic.md"],
  );
  const log = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.match(log, new RegExp(`closeout committed ${closeout}`));
  assert.match(log, /learnings\/existing-topic\.md/);
  assert.match(log, /learnings\/new-topic\.md/);
  assert.match(log, /closeout manifest .*closeout-manifest\.json/);
  assert.equal(g(fx, "branch", "--show-current"), "main");
  assert.equal(
    g(fx, "rev-parse", "HEAD^{tree}"),
    g(fx, "rev-parse", `${closeout}^{tree}`),
  );
  assert.equal(g(fx, "status", "--porcelain"), "");
  assert.equal(state(fx, run).outcome, "done");
});

test("check-topics records exact topic evidence without rerunning profile checks", () => {
  const { fx, run, implementation } = committedFullRun({
    profile: TOPIC_MARKER_PROFILE,
  });
  const marker = path.join(fx, TOPIC_PROFILE_MARKER);
  fs.rmSync(marker, { force: true });
  const approval = approvalFor(fx, run, implementation);
  const approvalPath = path.join(fx, approval);
  const approvalBytes = fs.readFileSync(approvalPath);
  const updatedBytes = Buffer.from(
    "# Existing topic\n\nUpdated for closeout.\n",
  );
  const newBytes = Buffer.from("# New topic\n\nAdded for closeout.\n");
  write(fx, "learnings/existing-topic.md", updatedBytes);
  write(fx, "learnings/new-topic.md", newBytes);

  ok(cli(fx, "check-topics", run));
  assert.ok(!fs.existsSync(marker), "profile command must not run");
  const checked = state(fx, run);
  assert.equal(checked.check.ok, true);
  assert.equal(checked.check.topicOnly, true);
  assert.equal(checked.check.ticketHash, checked.ticketHash);
  assert.equal(checked.check.implementationSha, implementation);
  assert.equal(checked.check.head, implementation);
  assert.equal(
    checked.check.repositoryFingerprint,
    checked.implementation.fingerprint,
  );
  const evidence = JSON.parse(
    fs.readFileSync(
      path.join(fx, run, checked.check.learningTopics.path),
      "utf8",
    ),
  );
  assert.deepEqual(
    evidence.topics.map((topic) => topic.path),
    ["learnings/existing-topic.md", "learnings/new-topic.md"],
  );
  assert.deepEqual(
    evidence.topics.map((topic) => Buffer.from(topic.bytesBase64, "base64")),
    [updatedBytes, newBytes],
  );
  assert.ok(fs.readFileSync(approvalPath).equals(approvalBytes));

  ok(cli(fx, "closeout", run, approval));
  assert.ok(!fs.existsSync(marker), "profile command must not run at closeout");
  assert.ok(fs.readFileSync(approvalPath).equals(approvalBytes));
  assert.equal(state(fx, run).outcome, "done");
  const closeout = g(fx, "rev-parse", "Dev-T1");
  assert.deepEqual(
    g(fx, "diff", "--name-only", "--no-renames", implementation, closeout)
      .split("\n")
      .filter(Boolean)
      .sort(),
    [
      "harness/plan.md",
      "harness/tickets/Dev-T1.md",
      "harness/tickets/done/Dev-T1.md",
      "learnings/existing-topic.md",
      "learnings/new-topic.md",
    ].sort(),
  );
  assert.equal(
    g(fx, "show", `${closeout}:learnings/new-topic.md`),
    newBytes.toString("utf8").trimEnd(),
  );
  assert.equal(
    g(fx, "show", `${closeout}:learnings/existing-topic.md`),
    updatedBytes.toString("utf8").trimEnd(),
  );
});

test("check-topics rejects changed inputs, invalid paths, missing approval and unformatted topics", () => {
  const fresh = () => {
    const data = committedFullRun({
      profile: TOPIC_MARKER_PROFILE,
      seedTopic: null,
    });
    const marker = path.join(data.fx, TOPIC_PROFILE_MARKER);
    fs.rmSync(marker, { force: true });
    write(data.fx, "learnings/topic.md", "# Valid topic\n");
    return { ...data, marker };
  };
  const assertRejected = (
    result,
    pattern,
    { fx, run, marker },
    { checkNull = true } = {},
  ) => {
    fails(result, pattern);
    assert.ok(!fs.existsSync(marker), "profile command must not run");
    if (checkNull) {
      assert.equal(state(fx, run).check, null);
    }
    assert.notEqual(state(fx, run).outcome, "done");
    assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
    assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
  };

  const missingApproval = fresh();
  assertRejected(
    cli(missingApproval.fx, "check-topics", missingApproval.run),
    /approval\.json/,
    missingApproval,
  );

  const wrongApproval = fresh();
  approvalFor(wrongApproval.fx, wrongApproval.run, wrongApproval.implementation, {
    sha: "0".repeat(40),
  });
  assertRejected(
    cli(wrongApproval.fx, "check-topics", wrongApproval.run),
    /approval must be exactly/,
    wrongApproval,
  );

  const changedNonTopic = fresh();
  approvalFor(changedNonTopic.fx, changedNonTopic.run, changedNonTopic.implementation);
  write(changedNonTopic.fx, "backend/build.gradle", "// changed non-topic\n");
  assertRejected(
    cli(changedNonTopic.fx, "check-topics", changedNonTopic.run),
    /changed paths differ from the committed implementation/,
    changedNonTopic,
  );

  const drifted = fresh();
  approvalFor(drifted.fx, drifted.run, drifted.implementation);
  write(drifted.fx, "README.md", "# Drifted implementation\n");
  assertRejected(
    cli(drifted.fx, "check-topics", drifted.run),
    /implementation drift/,
    drifted,
  );

  for (const rel of [
    "learnings/Bad_Topic.md",
    "learnings/nested/topic.md",
    "learnings/README.md",
  ]) {
    const invalidPath = fresh();
    approvalFor(invalidPath.fx, invalidPath.run, invalidPath.implementation);
    write(invalidPath.fx, rel, "# Invalid topic\n");
    assertRejected(
      cli(invalidPath.fx, "check-topics", invalidPath.run),
      /invalid learning closeout path/,
      invalidPath,
    );
  }

  const unformatted = fresh();
  approvalFor(unformatted.fx, unformatted.run, unformatted.implementation);
  write(
    unformatted.fx,
    "frontend/node_modules/.bin/prettier",
    "#!/bin/sh\ncat >/dev/null\nprintf '# Different\\n'\n",
    0o755,
  );
  assertRejected(
    cli(unformatted.fx, "check-topics", unformatted.run),
    /not formatted/,
    unformatted,
  );
});

test("check-topics rejects runs without a prior successful committed check", () => {
  const pre = fixture({ profile: TOPIC_MARKER_PROFILE });
  const preRun = begin(pre);
  write(pre, "README.md", "# Implementation\n");
  ok(cli(pre, "check", preRun));
  fs.rmSync(path.join(pre, TOPIC_PROFILE_MARKER), { force: true });
  write(pre, "learnings/topic.md", "# Topic\n");
  fails(cli(pre, "check-topics", preRun), /status committed/);
  assert.ok(!fs.existsSync(path.join(pre, TOPIC_PROFILE_MARKER)));
  assert.notEqual(state(pre, preRun).check?.topicOnly, true);
  assert.equal(state(pre, preRun).status, "checked");

  const { fx, run, implementation } = committedFullRun({
    profile: TOPIC_MARKER_PROFILE,
    seedTopic: null,
  });
  const marker = path.join(fx, TOPIC_PROFILE_MARKER);
  fs.rmSync(marker, { force: true });
  write(fx, "learnings/topic.md", "# Topic\n");
  write(fx, "backend/build.gradle", "// break\n");
  fails(cli(fx, "check", run), /changed paths differ/);
  g(fx, "checkout", "--", "backend/build.gradle");
  fs.rmSync(marker, { force: true });
  approvalFor(fx, run, implementation);
  fails(cli(fx, "check-topics", run), /previous successful committed check/);
  assert.ok(!fs.existsSync(marker));
  assert.equal(state(fx, run).check, null);
  assert.equal(state(fx, run).outcome, undefined);
});

test("check-topics rejects a run after a registered ticket amendment", () => {
  const baseTicket = amendmentTicketText({ profile: TOPIC_MARKER_PROFILE });
  const { fx, run, implementation } = committedFullRun({
    profile: TOPIC_MARKER_PROFILE,
    ticket: baseTicket,
    seedTopic: null,
  });
  const priorHash = state(fx, run).ticketHash;
  const newTicketText = amendmentTicketText({
    profile: TOPIC_MARKER_PROFILE,
    requirements: "Second approved requirement.",
  });
  registerAmendment(fx, run, { newTicketText, priorHash, implementation });
  fs.rmSync(path.join(fx, TOPIC_PROFILE_MARKER), { force: true });
  ok(cli(fx, "check", run));
  fs.rmSync(path.join(fx, TOPIC_PROFILE_MARKER), { force: true });
  write(fx, "learnings/topic.md", "# Topic\n");
  const beforeCheck = state(fx, run).check;
  const checkDirs = () =>
    fs
      .readdirSync(path.join(fx, run))
      .filter((name) => name.startsWith("check-"))
      .sort();
  const beforeDirs = checkDirs();
  fails(cli(fx, "check-topics", run), /registered ticket amendment/);
  assert.ok(!fs.existsSync(path.join(fx, TOPIC_PROFILE_MARKER)));
  assert.deepEqual(state(fx, run).check, beforeCheck);
  assert.deepEqual(checkDirs(), beforeDirs);
  assert.equal(state(fx, run).outcome, undefined);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
});

test("check-topics evidence goes stale when topic bytes change after recording", () => {
  const { fx, run, implementation } = committedFullRun({
    profile: TOPIC_MARKER_PROFILE,
    seedTopic: null,
  });
  const marker = path.join(fx, TOPIC_PROFILE_MARKER);
  fs.rmSync(marker, { force: true });
  write(fx, "learnings/topic.md", "# First checked topic\n");
  const approval = approvalFor(fx, run, implementation);
  ok(cli(fx, "check-topics", run));
  assert.ok(!fs.existsSync(marker));
  const recorded = state(fx, run).check;
  write(fx, "learnings/topic.md", "# Changed after the recorded check\n");
  fails(
    cli(fx, "closeout", run, approval),
    /no successful check matches the current inputs/,
  );
  assert.ok(!fs.existsSync(marker));
  assert.equal(state(fx, run).outcome, undefined);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
  const recordedEvidence = JSON.parse(
    fs.readFileSync(
      path.join(fx, run, recorded.learningTopics.path),
      "utf8",
    ),
  );
  assert.equal(
    Buffer.from(recordedEvidence.topics[0].bytesBase64, "base64").toString(
      "utf8",
    ),
    "# First checked topic\n",
  );

  ok(cli(fx, "check-topics", run));
  assert.ok(!fs.existsSync(marker));
  const refreshed = state(fx, run).check;
  assert.equal(refreshed.topicOnly, true);
  const refreshedEvidence = JSON.parse(
    fs.readFileSync(
      path.join(fx, run, refreshed.learningTopics.path),
      "utf8",
    ),
  );
  assert.equal(
    Buffer.from(refreshedEvidence.topics[0].bytesBase64, "base64").toString(
      "utf8",
    ),
    "# Changed after the recorded check\n",
  );
});

test("learning topics are closeout-only and cannot enter either profile", () => {
  for (const profile of [
    { ...FULL, paths: ["learnings/topic.md"] },
    { ...LIGHT, paths: ["learnings/topic.md"] },
  ]) {
    const fx = fixture({ profile });
    fails(cli(fx, "route", "Dev-T1"), /learning topics are closeout-only/);
    assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  }

  const updated = fixture({ profile: FULL });
  write(updated, "learnings/existing-topic.md", "# Existing topic\n\nOriginal.\n");
  g(updated, "add", "--", "learnings/existing-topic.md");
  g(updated, "commit", "-q", "-m", "Seed existing topic");
  const updatedRun = begin(updated);
  write(updated, "README.md", "# Implementation\n");
  write(updated, "learnings/existing-topic.md", "# Existing topic\n\nPending update.\n");
  fails(
    cli(updated, "check", updatedRun),
    /learning topics are closeout-only and cannot be checked before/,
  );
  assert.ok(fs.existsSync(path.join(updated, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(updated, "harness/tickets/done/Dev-T1.md")));

  const pendingNew = fixture({ profile: FULL });
  const pendingNewRun = begin(pendingNew);
  write(pendingNew, "README.md", "# Implementation\n");
  write(pendingNew, "learnings/new-topic.md", "# Pending new topic\n");
  fails(
    cli(pendingNew, "check", pendingNewRun),
    /learning topics are closeout-only and cannot be checked before/,
  );
  assert.ok(
    fs.existsSync(path.join(pendingNew, "harness/tickets/Dev-T1.md")),
  );
  assert.ok(
    !fs.existsSync(path.join(pendingNew, "harness/tickets/done/Dev-T1.md")),
  );

  const added = fixture({ profile: FULL });
  const run = begin(added);
  write(added, "README.md", "# Implementation\n");
  ok(cli(added, "check", run));
  write(added, "learnings/late-topic.md", "# Late topic\n");
  fails(
    cli(added, "commit", run, "Commit implementation only"),
    /repository inputs changed/,
  );
  assert.equal(g(added, "diff", "--cached", "--name-only"), "");
  assert.equal(g(added, "rev-parse", "HEAD"), state(added, run).baselineSha);
  assert.ok(fs.existsSync(path.join(added, "learnings/late-topic.md")));

  const light = fixture();
  const lightRun = begin(light);
  write(light, "README.md", "# Lightweight implementation\n");
  ok(cli(light, "check", lightRun));
  ok(cli(light, "commit", lightRun, "Implement lightweight change"));
  write(light, "learnings/topic.md", "# Topic\n");
  fails(
    cli(light, "check", lightRun),
    /learning closeout topics are supported only in committed full-lane runs/,
  );
  assert.ok(!fs.existsSync(path.join(light, "harness/tickets/done/Dev-T1.md")));
});

test("learning path validation rejects invalid names, file kinds, deletions and renames", () => {
  const { fx, run, implementation } = committedFullRun();
  const invalid = [
    "learnings/nested/topic.md",
    "learnings/topic.txt",
    "learnings/topic.MD",
    "learnings/Upper.md",
    "learnings/under_score.md",
    "learnings/.md",
    "learnings/-leading.md",
    "learnings/repeated--hyphen.md",
    "learnings/README.md",
  ];
  for (const rel of invalid) {
    write(fx, rel, "# Invalid topic\n");
    fails(cli(fx, "check", run), /invalid learning closeout path/);
    assertNoCloseout(fx, run, implementation);
    fs.rmSync(path.join(fx, rel), { force: true });
    if (rel.includes("/nested/")) {
      fs.rmSync(path.join(fx, "learnings/nested"), { recursive: true, force: true });
    }
  }

  const linked = path.join(fx, "learnings/symlink-topic.md");
  fs.symlinkSync("../README.md", linked);
  fails(cli(fx, "check", run), /symlinks are not allowed/);
  assertNoCloseout(fx, run, implementation);
  fs.unlinkSync(linked);

  fs.unlinkSync(path.join(fx, "learnings/existing-topic.md"));
  fails(cli(fx, "check", run), /regular file/);
  assertNoCloseout(fx, run, implementation);
  g(fx, "checkout", "--", "learnings/existing-topic.md");

  fs.renameSync(
    path.join(fx, "learnings/existing-topic.md"),
    path.join(fx, "learnings/renamed-topic.md"),
  );
  fails(cli(fx, "check", run), /regular file/);
  assertNoCloseout(fx, run, implementation);
  fs.unlinkSync(path.join(fx, "learnings/renamed-topic.md"));
  g(fx, "checkout", "--", "learnings/existing-topic.md");

  const traversal = fixture({
    profile: { ...FULL, paths: ["learnings/../escape.md"] },
  });
  fails(cli(traversal, "route", "Dev-T1"), /unsafe path/);

  const { fx: parentFx, run: parentRun, implementation: parentImpl } =
    committedFullRun({ seedTopic: null });
  const outside = fs.mkdtempSync(path.join(BASE, "outside-learnings-"));
  write(outside, "topic.md", "# Linked parent\n");
  fs.symlinkSync(outside, path.join(parentFx, "learnings"));
  fails(cli(parentFx, "check", parentRun), /invalid learning closeout path|symlinks/);
  assertNoCloseout(parentFx, parentRun, parentImpl);
});

test("approval is exact, revision-bound and required after implementation commit", () => {
  const fx = fixture({ profile: FULL });
  const run = begin(fx);
  const baseline = state(fx, run).baselineSha;
  write(fx, "README.md", "# Implementation\n");
  ok(cli(fx, "check", run));
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  fails(cli(fx, "closeout", run), /status committed/);
  assert.equal(g(fx, "rev-parse", "HEAD"), baseline);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));

  ok(cli(fx, "commit", run, "Commit implementation"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  write(fx, "learnings/topic.md", "# Checked topic\n");
  ok(cli(fx, "check", run));
  const good = {
    ticket: "Dev-T1",
    ticketHash: state(fx, run).ticketHash,
    sha: implementation,
    verdict: "pass",
    reviewer: "evaluator",
  };
  for (const [name, value] of [
    ["wrong-ticket.json", { ...good, ticket: "Dev-T2" }],
    ["wrong-ticket-hash.json", { ...good, ticketHash: "0".repeat(64) }],
    ["wrong-sha.json", { ...good, sha: baseline }],
    ["wrong-verdict.json", { ...good, verdict: "revise" }],
    ["extra-field.json", { ...good, extra: true }],
  ]) {
    fails(
      cli(fx, "closeout", run, approvalFor(fx, run, implementation, value)),
      /approval must be exactly/,
    );
    assertNoCloseout(fx, run, implementation);
  }
  const outside = path.join(fx, "harness/runs/outside-approval.json");
  write(fx, "harness/runs/outside-approval.json", JSON.stringify(good));
  fails(cli(fx, "closeout", run, outside), /inside the run folder/);
  fs.symlinkSync("approval.json", path.join(fx, run, "linked-approval.json"));
  fails(
    cli(fx, "closeout", run, `${run}/linked-approval.json`),
    /regular file directly inside the run folder/,
  );
  assertNoCloseout(fx, run, implementation);
  ok(cli(fx, "closeout", run, approvalFor(fx, run, implementation)));
  assert.equal(state(fx, run).outcome, "done");
});

test("learning closeout freshness requires a new check for exact topic bytes", () => {
  const { fx, run, implementation } = committedFullRun({ seedTopic: null });
  const topic = "learnings/fresh-topic.md";
  write(fx, topic, "# Fresh topic\n\nFirst checked bytes.\n");
  ok(cli(fx, "check", run));
  write(fx, topic, "# Fresh topic\n\nChanged after check.\n");
  fails(
    cli(fx, "closeout", run, approvalFor(fx, run, implementation)),
    /no successful check matches the current inputs/,
  );
  assertNoCloseout(fx, run, implementation);

  ok(cli(fx, "check", run));
  ok(cli(fx, "closeout", run, approvalFor(fx, run, implementation)));
  assert.equal(state(fx, run).outcome, "done");
});

test("learning check evidence rejects commands that change a checked topic", () => {
  const profile = {
    ...FULL,
    checks: [
      {
        cwd: ".",
        argv: [
          "node",
          "-e",
          'const fs=require("node:fs");if(fs.existsSync("learnings/topic.md"))fs.writeFileSync("learnings/topic.md","# Mutated by check\\n")',
        ],
      },
    ],
  };
  const { fx, run, implementation } = committedFullRun({
    profile,
    seedTopic: null,
  });
  write(fx, "learnings/topic.md", "# Checked bytes\n");
  fails(
    cli(fx, "check", run),
    /check commands modified repository inputs; evidence rejected/,
  );
  assert.equal(state(fx, run).check, null);
  assertNoCloseout(fx, run, implementation);
});

test("a failed learning-topic check rerun invalidates the earlier pass", () => {
  const profile = {
    ...FULL,
    checks: [
      {
        cwd: ".",
        argv: [
          "node",
          "-e",
          'if(require("node:fs").existsSync("harness/runs/fail-learning-check"))process.exit(4)',
        ],
      },
    ],
  };
  const { fx, run, implementation } = committedFullRun({
    profile,
    seedTopic: null,
  });
  write(fx, "learnings/topic.md", "# Checked topic\n");
  ok(cli(fx, "check", run));
  write(fx, "harness/runs/fail-learning-check", "");
  fails(cli(fx, "check", run), /profile-1 failed \(exit 4\)/);
  assert.equal(state(fx, run).check, null);
  fs.unlinkSync(path.join(fx, "harness/runs/fail-learning-check"));
  fails(
    cli(fx, "closeout", run, approvalFor(fx, run, implementation)),
    /no successful check matches/,
  );
  assertNoCloseout(fx, run, implementation);
});

test("topic output does not hide implementation, repository, ticket, ledger or target drift", () => {
  const cases = [
    {
      name: "implementation",
      mutate(fx) {
        write(fx, "README.md", "# Changed implementation\n");
      },
      error: /implementation drift/,
    },
    {
      name: "tracked file outside profile",
      mutate(fx) {
        write(fx, "backend/build.gradle", "// changed outside profile\n");
      },
      error: /implementation drift/,
    },
    {
      name: "ticket and profile",
      mutate(fx) {
        write(
          fx,
          "harness/tickets/Dev-T1.md",
          ticketText("Dev-T1", "First", {
            ...FULL,
            checks: [{ cwd: ".", argv: ["node", "-e", "process.exit(0)"] }],
          }),
        );
      },
      error: /ticket specification changed/,
    },
    {
      name: "ledger",
      mutate(fx) {
        const plan = fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8");
        write(fx, "harness/plan.md", plan.replace("Second", "Other title"));
      },
      error: /plan\.md differs/,
    },
    {
      name: "target tip",
      mutate(fx, run) {
        const baseline = state(fx, run).baselineSha;
        const tree = g(fx, "rev-parse", `${baseline}^{tree}`);
        const advanced = g(
          fx,
          "commit-tree",
          tree,
          "-p",
          baseline,
          "-m",
          "advance target",
        );
        g(fx, "update-ref", "refs/heads/main", advanced);
      },
      error: /target branch main is missing or advanced/,
    },
  ];
  for (const item of cases) {
    const { fx, run, implementation } = committedFullRun({ seedTopic: null });
    write(fx, "learnings/held-topic.md", "# Held topic\n");
    item.mutate(fx, run);
    fails(
      cli(
        fx,
        "closeout",
        run,
        approvalFor(fx, run, implementation),
      ),
      /no successful check matches|implementation drift: changed paths differ|ticket specification changed|plan\.md differs|target branch main is missing or advanced/,
    );
    assertNoCloseout(fx, run, implementation);
    fails(cli(fx, "check", run), item.error);
    assertNoCloseout(fx, run, implementation);
  }
});

test("learning topic output rejects unrelated and staged paths", () => {
  const { fx, run, implementation } = committedFullRun({ seedTopic: null });
  write(fx, "learnings/topic.md", "# Valid topic\n");
  write(fx, "unexpected.txt", "unrelated\n");
  fails(cli(fx, "check", run), /changed paths differ from the committed implementation/);
  assertNoCloseout(fx, run, implementation);
  fs.unlinkSync(path.join(fx, "unexpected.txt"));

  write(fx, "backend/build.gradle", "// unrelated tracked change\n");
  fails(
    cli(fx, "check", run),
    /changed paths differ from the committed implementation/,
  );
  assertNoCloseout(fx, run, implementation);
  g(fx, "checkout", "--", "backend/build.gradle");

  g(fx, "add", "--", "learnings/topic.md");
  fails(cli(fx, "check", run), /staged changes are present/);
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
});

test("closeout formatting and scope failures do not move the ticket", () => {
  const formatting = committedFullRun({ seedTopic: null });
  write(formatting.fx, "learnings/topic.md", "# Valid topic\n");
  ok(cli(formatting.fx, "check", formatting.run));
  write(
    formatting.fx,
    "frontend/node_modules/.bin/prettier",
    "#!/bin/sh\nexit 3\n",
    0o755,
  );
  fails(
    cli(
      formatting.fx,
      "closeout",
      formatting.run,
      approvalFor(
        formatting.fx,
        formatting.run,
        formatting.implementation,
      ),
    ),
    /prettier failed/,
  );
  assertNoCloseout(formatting.fx, formatting.run, formatting.implementation);

  const source = fs.readFileSync(
    path.join(REAL, "harness/gates/commit-scope.java"),
    "utf8",
  );
  const needle =
    "if (!isBuiltIn(path) && !(isDeclarable(path) && declared.contains(path))) {";
  assert.ok(source.includes(needle));
  const rejectingGate = source.replace(
    needle,
    `if (path.startsWith("learnings/")) {
                return new Result(1, "FAIL: out-of-scope path: " + path);
            }
            ${needle}`,
  );
  const scoped = committedFullRun({
    seedTopic: null,
    gateOverrides: { "commit-scope": rejectingGate },
  });
  write(scoped.fx, "learnings/topic.md", "# Valid topic\n");
  ok(cli(scoped.fx, "check", scoped.run));
  fails(
    cli(
      scoped.fx,
      "closeout",
      scoped.run,
      approvalFor(scoped.fx, scoped.run, scoped.implementation),
    ),
    /commit-scope gate/,
  );
  assertNoCloseout(scoped.fx, scoped.run, scoped.implementation);
});

test("closeout hooks cannot replace topic bytes or the required trailer", () => {
  const topicHook = committedFullRun({ seedTopic: null });
  write(topicHook.fx, "learnings/topic.md", "# Checked topic\n");
  ok(cli(topicHook.fx, "check", topicHook.run));
  write(
    topicHook.fx,
    ".git/hooks/pre-commit",
    '#!/bin/sh\nprintf "# Hook changed topic\\n" > learnings/topic.md\ngit add -- learnings/topic.md\n',
    0o755,
  );
  fails(
    cli(
      topicHook.fx,
      "closeout",
      topicHook.run,
      approvalFor(topicHook.fx, topicHook.run, topicHook.implementation),
    ),
    /failed verification/,
  );
  const topicCloseout = g(topicHook.fx, "rev-parse", "HEAD");
  assert.notEqual(topicCloseout, topicHook.implementation);
  assert.equal(
    g(topicHook.fx, "rev-list", "--parents", "-n", "1", topicCloseout),
    `${topicCloseout} ${topicHook.implementation}`,
  );
  assert.notEqual(state(topicHook.fx, topicHook.run).outcome, "done");
  assert.doesNotMatch(
    fs.readFileSync(path.join(topicHook.fx, topicHook.run, "run.log"), "utf8"),
    /Outcome: done/,
  );

  const trailerHook = committedFullRun({ seedTopic: null });
  write(trailerHook.fx, "learnings/topic.md", "# Checked topic\n");
  ok(cli(trailerHook.fx, "check", trailerHook.run));
  write(
    trailerHook.fx,
    ".git/hooks/commit-msg",
    '#!/bin/sh\nprintf "Hook removed trailer\\n" > "$1"\n',
    0o755,
  );
  fails(
    cli(
      trailerHook.fx,
      "closeout",
      trailerHook.run,
      approvalFor(trailerHook.fx, trailerHook.run, trailerHook.implementation),
    ),
    /failed verification/,
  );
  const trailerCloseout = g(trailerHook.fx, "rev-parse", "HEAD");
  assert.notEqual(trailerCloseout, trailerHook.implementation);
  assert.doesNotMatch(
    g(trailerHook.fx, "log", "-1", "--format=%B", trailerCloseout),
    /Co-authored-by: Copilot/,
  );
  assert.notEqual(state(trailerHook.fx, trailerHook.run).outcome, "done");
  assert.doesNotMatch(
    fs.readFileSync(path.join(trailerHook.fx, trailerHook.run, "run.log"), "utf8"),
    /Outcome: done/,
  );
});

test("a merge hook that changes a committed learning topic prevents done", () => {
  const { fx, run, implementation } = committedFullRun({ seedTopic: null });
  write(fx, "learnings/topic.md", "# Checked topic\n");
  ok(cli(fx, "check", run));
  write(
    fx,
    ".git/hooks/post-merge",
    '#!/bin/sh\nprintf "# Changed after merge\\n" > learnings/topic.md\n',
    0o755,
  );
  fails(
    cli(fx, "closeout", run, approvalFor(fx, run, implementation)),
    /failed verification/,
  );
  assert.equal(state(fx, run).status, "closeout-committed");
  assert.notEqual(state(fx, run).outcome, "done");
  assert.doesNotMatch(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /Outcome: done/,
  );
  assert.notEqual(g(fx, "rev-parse", "HEAD"), implementation);
});

// ---------- ticket-assigned gate extensions ----------

const GATE = "harness/gates/commit-scope.java";
const EXT_A = "tools/fixture-extension-a.txt";
const EXT_B = "tools/fixture-extension-b.txt";
const EXT_HEADING = "### Ticket-assigned gate extensions";
const extList = (entries, heading = EXT_HEADING) =>
  `${heading}\n\n${entries.map((e) => `- \`${e}\``).join("\n")}\n\n`;
const extProfile = (paths = [GATE, EXT_A, EXT_B]) => ({
  lane: "full",
  changeClass: "standard",
  paths,
  checks: [],
});

function extFixture(extra, profile = extProfile()) {
  return fixture({ ticket: ticketText("Dev-T1", "First", profile, extra) });
}

function assertStartRejected(fx, pattern) {
  const plan = fs.readFileSync(path.join(fx, "harness/plan.md"));
  fails(cli(fx, "start", "Dev-T1"), pattern);
  assert.equal(g(fx, "branch", "--show-current"), "main");
  assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  const runs = path.join(fx, "harness", "runs");
  assert.deepEqual(fs.existsSync(runs) ? fs.readdirSync(runs) : [], []);
  assert.ok(plan.equals(fs.readFileSync(path.join(fx, "harness/plan.md"))));
  assert.equal(g(fx, "status", "--porcelain", "--untracked-files=all"), "");
}

const extendGate = (source, entries) => {
  const anchor = "DECLARABLE_PATHS = Set.of(\n";
  assert.ok(source.includes(anchor));
  return source.replace(
    anchor,
    `${anchor}${entries.map((e) => `        "${e}",\n`).join("")}`,
  );
};

test("start records pending ticket-assigned gate extensions", () => {
  const fx = extFixture(extList([EXT_B, EXT_A]));
  const run = begin(fx);
  assert.equal(g(fx, "branch", "--show-current"), "Dev-T1");
  assert.match(
    fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8"),
    /\| \[Dev-T1\]\(tickets\/Dev-T1\.md\) \| in-progress \| First \| \|/,
  );
  const s = state(fx, run);
  assert.equal(s.status, "active");
  assert.deepEqual(s.pendingGateExtensions, [EXT_B, EXT_A]);
  const lines = fs
    .readFileSync(path.join(fx, run, "run.log"), "utf8")
    .split("\n")
    .filter((line) => line.includes(EXT_A) || line.includes(EXT_B));
  assert.equal(lines.length, 1, lines.join("\n"));
  assert.match(
    lines[0],
    /pending ticket-assigned gate extensions: tools\/fixture-extension-b\.txt, tools\/fixture-extension-a\.txt$/,
  );
});

test("start still rejects unlisted unsupported paths", () => {
  const unsupported = "tools/unlisted-unsupported.txt";
  const message = new RegExp(
    `commit-scope gate: FAIL: unsupported ticket-declared allowance: ${unsupported.replace(/[./]/g, "\\$&")}`,
  );
  assertStartRejected(
    fixture({ profile: extProfile([unsupported]) }),
    message,
  );
  assertStartRejected(
    extFixture(extList([EXT_A]), extProfile([GATE, EXT_A, unsupported])),
    message,
  );
  const fx = fixture({ profile: FULL });
  const run = begin(fx);
  assert.ok(!("pendingGateExtensions" in state(fx, run)));
});

test("start rejects a gate-extension entry that is not a profile path", () => {
  assertStartRejected(
    extFixture(
      extList([EXT_A, "tools/not-in-profile.txt"]),
      extProfile([GATE, EXT_A]),
    ),
    /ticket-assigned gate extension tools\/not-in-profile\.txt: not an exact profile path/,
  );
});

test("start rejects gate extensions when commit-scope.java is not a profile path", () => {
  assertStartRejected(
    extFixture(extList([EXT_A]), extProfile([EXT_A])),
    /ticket-assigned gate extensions require harness\/gates\/commit-scope\.java as a profile path/,
  );
});

test("start rejects directory, prefix, wildcard and dot-segment gate-extension entries", () => {
  const cases = [
    {
      entry: "backend/src",
      paths: [GATE, "backend/src"],
      pattern: /gate extension backend\/src: names an existing directory/,
    },
    {
      entry: "tools/ext",
      paths: [GATE, "tools/ext", "tools/ext/a.txt"],
      pattern: /gate extension tools\/ext: is a prefix of profile path tools\/ext\/a\.txt/,
    },
    {
      entry: "tools/ext/",
      paths: [GATE, "tools/ext/a.txt"],
      pattern: /gate extension tools\/ext\/: unsafe path/,
    },
    {
      entry: "tools/*.txt",
      paths: [GATE, "tools/a.txt"],
      pattern: /gate extension tools\/\*\.txt: unsafe path/,
    },
    {
      entry: "tools/./a.txt",
      paths: [GATE, "tools/a.txt"],
      pattern: /gate extension tools\/\.\/a\.txt: unsafe path/,
    },
    {
      entry: "tools/../a.txt",
      paths: [GATE, "a.txt"],
      pattern: /gate extension tools\/\.\.\/a\.txt: unsafe path/,
    },
  ];
  for (const { entry, paths, pattern } of cases) {
    assertStartRejected(extFixture(extList([entry]), extProfile(paths)), pattern);
  }
});

test("start rejects duplicate gate-extension entries", () => {
  assertStartRejected(
    extFixture(extList([EXT_A, EXT_B, EXT_A])),
    /duplicate ticket-assigned gate-extension entry: tools\/fixture-extension-a\.txt/,
  );
});

test("start rejects malformed or ambiguous gate-extension lists", () => {
  const line = /malformed ticket-assigned gate-extension line/;
  const heading = /malformed ticket-assigned gate-extension heading/;
  const cases = [
    [`${EXT_HEADING}\n\n`, /empty ticket-assigned gate-extension list/],
    [`${EXT_HEADING}\n\n- \`${EXT_A}\`\nThese are pending.\n\n`, line],
    [`${EXT_HEADING}\n\nNone.\n\n`, line],
    [`${EXT_HEADING}\n\n* \`${EXT_A}\`\n\n`, line],
    [`${EXT_HEADING}\n\n1. \`${EXT_A}\`\n\n`, line],
    [`${EXT_HEADING}\n\n  - \`${EXT_A}\`\n\n`, line],
    [`${EXT_HEADING}\n\n- \`${EXT_A}\`\n  - \`${EXT_B}\`\n\n`, line],
    [`${EXT_HEADING}\n\n- ${EXT_A}\n\n`, line],
    [`${EXT_HEADING}\n\n- \`${EXT_A}\` (pending)\n\n`, line],
    [`${EXT_HEADING}\n\n- \`${EXT_A}\` \`${EXT_B}\`\n\n`, line],
    [`${EXT_HEADING}\n\n<!-- \`${EXT_A}\` -->\n\n`, line],
    [`${EXT_HEADING}\n\n\`\`\`text\n- \`${EXT_A}\`\n\`\`\`\n\n`, line],
    [extList([EXT_A], "## Ticket-assigned gate extensions"), heading],
    [extList([EXT_A], "#### Ticket-assigned gate extensions"), heading],
    [extList([EXT_A], "### Ticket-assigned gate extension"), heading],
    [extList([EXT_A], "### ticket-assigned gate extensions"), heading],
    [extList([EXT_A], "### Ticket-Assigned  Gate   Extensions"), heading],
    [
      `${extList([EXT_A])}${extList([EXT_B])}`,
      /ambiguous ticket-assigned gate-extension list: 2 candidate headings/,
    ],
    [
      `${extList([EXT_A])}${extList([EXT_B], "## ticket-assigned gate extensions")}`,
      /ambiguous ticket-assigned gate-extension list: 2 candidate headings/,
    ],
  ];
  for (const [extra, pattern] of cases) {
    assertStartRejected(extFixture(extra), pattern);
  }
});

test("start fails closed for gate-extension entries that are already permitted", () => {
  assertStartRejected(
    extFixture(
      extList([EXT_A, "README.md"]),
      extProfile([GATE, EXT_A, "README.md"]),
    ),
    /ticket-assigned gate extension README\.md is already declarable by the gate; refine the ticket/,
  );
  assertStartRejected(
    extFixture(
      extList(["Makefile", EXT_A]),
      extProfile([GATE, "Makefile", EXT_A]),
    ),
    /ticket-assigned gate extension Makefile is already permitted by the gate without declaration; refine the ticket/,
  );
});

test("check, commit and closeout require the gate to support pending extensions", () => {
  const fx = extFixture(extList([EXT_A, EXT_B]));
  const run = begin(fx);
  const statePath = path.join(fx, run, "state.json");
  const original = fs.readFileSync(path.join(fx, GATE), "utf8");
  const extended = extendGate(original, [EXT_A, EXT_B]);
  const withState = (edit, fn) => {
    const saved = fs.readFileSync(statePath);
    const next = JSON.parse(saved.toString("utf8"));
    edit(next);
    fs.writeFileSync(statePath, `${JSON.stringify(next, null, 2)}\n`);
    try {
      fn();
    } finally {
      fs.writeFileSync(statePath, saved);
    }
  };
  const checkDirs = () =>
    fs.readdirSync(path.join(fx, run)).filter((n) => n.startsWith("check-"));
  const mismatch =
    /recorded pendingGateExtensions .* differ from the ticket list/;
  const unsupported =
    /commit-scope gate does not support ticket-assigned gate extension tools\/fixture-extension-a\.txt as an exact declaration/;

  write(fx, EXT_A, "a\n");
  write(fx, EXT_B, "b\n");
  fails(cli(fx, "check", run), unsupported);
  assert.deepEqual(checkDirs(), []);
  assert.match(state(fx, run).failure.message, /tools\/fixture-extension-a\.txt/);

  write(fx, GATE, extended);
  withState(
    (s) => {
      s.pendingGateExtensions = [EXT_B, EXT_A];
    },
    () => fails(cli(fx, "check", run), mismatch),
  );
  withState(
    (s) => {
      delete s.pendingGateExtensions;
    },
    () => fails(cli(fx, "check", run), /not recorded in the run state/),
  );
  assert.deepEqual(checkDirs(), []);
  ok(cli(fx, "check", run));
  assert.equal(state(fx, run).status, "checked");

  const baseline = g(fx, "rev-parse", "HEAD");
  withState(
    (s) => {
      s.pendingGateExtensions = [EXT_A];
    },
    () => fails(cli(fx, "commit", run, "Too early"), mismatch),
  );
  assert.equal(g(fx, "rev-parse", "HEAD"), baseline);
  write(fx, GATE, original);
  fails(cli(fx, "commit", run, "Unsupported gate"), unsupported);
  assert.equal(g(fx, "diff", "--cached", "--name-only"), "");
  assert.equal(g(fx, "rev-parse", "HEAD"), baseline);
  write(fx, GATE, extended);
  ok(cli(fx, "commit", run, "Extend the fixture gate"));
  const implementation = g(fx, "rev-parse", "HEAD");
  assert.notEqual(implementation, baseline);
  assert.deepEqual(
    g(fx, "show", "--name-only", "--format=", implementation)
      .split("\n")
      .sort(),
    [GATE, EXT_A, EXT_B].sort(),
  );

  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  const approval = approvalFor(fx, run, implementation);
  withState(
    (s) => {
      s.pendingGateExtensions = [EXT_A, EXT_B, "tools/other.txt"];
    },
    () => fails(cli(fx, "closeout", run, approval), mismatch),
  );
  assertNoCloseout(fx, run, implementation);
  write(fx, GATE, original);
  fails(cli(fx, "closeout", run, approval), unsupported);
  assertNoCloseout(fx, run, implementation);
  write(fx, GATE, extended);
  const done = cli(fx, "closeout", run, approval);
  ok(done);
  assert.match(done.stdout, /done/);
  assert.equal(state(fx, run).outcome, "done");
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
});

// ---------- paused-run ticket amendment and human-acceptance SHA tests ----------

function sha256Hex(value) {
  return crypto.createHash("sha256").update(value).digest("hex");
}

function amendmentTicketText({
  requirements = "Implement the original requirement.",
  profile = FULL,
  scopeAllowances = "Reserved Orchestrator-closeout-only paths:\n\n- None.\n\nAdditional Orchestrator-closeout-only paths:\n\n- None.\n\nAdditional implementation paths:\n\n- `README.md`\n",
  mechanical = "Durable automated tests:\n\n- Run the fixture check.\n",
  manual = "None.",
  gateExtensions = null,
} = {}) {
  return `# Dev-T1. First

## Intent

${requirements}

## Execution profile

\`\`\`json
${JSON.stringify(profile, null, 2)}
\`\`\`

### Scope-gate allowances

${scopeAllowances.trimEnd()}

${gateExtensions === null ? "" : `### Ticket-assigned gate extensions\n\n${gateExtensions.trimEnd()}\n\n`}## Mechanical checks

${mechanical.trimEnd()}

## One-time manual verification

${manual.trimEnd()}

## Acceptance criteria

None.
`;
}

function humanRecordText({
  ticketId = "Dev-T1",
  runId,
  implementation = null,
  partB = [],
  includePartB = true,
  partDChecked = ["Decisions given, continue"],
  partDRationale = "",
  partC = null,
  priorRecord = "none",
} = {}) {
  const labels = [
    "Decisions given, continue",
    "Request Evaluator continuation",
    "Explicitly accept this implementation",
    "Stop without acceptance",
  ];
  const dispositions = labels
    .map(
      (label) =>
        `- [${partDChecked.includes(label) ? "x" : " "}] **${label}.** Template description.`,
    )
    .join("\n");
  const decisionRows = partB
    .map(
      (row, index) =>
        `| ${row.number ?? index + 1} | Decision question? | source.md | A. One; B. Two | A | ${row.decision ?? ""} | ${row.rationale ?? ""} |`,
    )
    .join("\n");
  const partBText = includePartB
    ? `## Part B — Decisions needed

| # | Question (prefilled) | Where it came from: file and quote (prefilled) | Options (prefilled) | Recommended (prefilled) | Human decision (pick an option or write another) | Rationale |
| --- | --- | --- | --- | --- | --- | --- |
${decisionRows}

`
    : "";
  const partCText =
    partC === null
      ? ""
      : `## Part C — Feedback and requested changes (optional)

| # | Where (view, file, or behavior) | What should be different | Blocking? (yes / no) |
| --- | --- | --- | --- |
${partC
  .map(
    (row, index) =>
      `| ${index + 1} | ${row.where ?? ""} | ${row.change ?? ""} | ${row.blocking ?? ""} |`,
  )
  .join("\n")}

`;
  return `# Human verification, decisions and acceptance — ${ticketId}

## Run and implementation

- Canonical ticket ID: \`${ticketId}\`
- Originating paused run ID: \`${runId}\`
${implementation === null ? "" : `- Current implementation commit: \`${implementation}\`\n`}- Latest Evaluator verdict: revise

${partBText}${partCText}## Part D — Human disposition

Choose exactly one.

${dispositions}

Scope or rationale for my decision: ${partDRationale}

Human name or authorized role: Test Owner

Date/time and time zone: 2026-12-14T12:00:00Z

## Continuation

- Prior paused run ID (or \`none\`): ${priorRecord}
`;
}

function approvingRecord({
  runId,
  priorHash,
  proposedHash,
  ticketId = "Dev-T1",
  implementation = null,
  decision = "Approve the amendment",
  rationale = "",
  partDRationale = null,
  ...rest
}) {
  return humanRecordText({
    ticketId,
    runId,
    implementation,
    partB: [{ decision, rationale }],
    partDRationale:
      partDRationale ??
      `I explicitly approve the exact amendment for run ${runId} ticket ${ticketId} from prior hash ${priorHash} to proposed hash ${proposedHash}.`,
    ...rest,
  });
}

function explicitAcceptanceRecord({ runId, ticketId = "Dev-T1", implementation, priorRecord = "none", ...rest }) {
  return humanRecordText({
    ticketId,
    runId,
    implementation,
    includePartB: false,
    partDChecked: ["Explicitly accept this implementation"],
    partDRationale: `I explicitly accept implementation ${implementation} for ticket ${ticketId}.`,
    priorRecord,
    ...rest,
  });
}

function commitTicketAmendment(
  fx,
  run,
  newTicketText,
  { recordText = null, recordName = "human-acceptance.md", message = "Amend the ticket" } = {},
) {
  if (recordText !== null) {
    write(fx, `${run}/${recordName}`, recordText);
  }
  write(fx, "harness/tickets/Dev-T1.md", newTicketText);
  g(fx, "add", "--", "harness/tickets/Dev-T1.md");
  g(fx, "commit", "-q", "-m", message, "-m", TRAILER);
  return {
    commit: g(fx, "rev-parse", "HEAD"),
    proposedHash: sha256Hex(Buffer.from(newTicketText, "utf8")),
  };
}

function registerAmendment(
  fx,
  run,
  {
    newTicketText,
    recordName = "human-acceptance.md",
    priorHash,
    implementation,
    recordOptions = {},
  },
) {
  const runId = path.basename(run);
  const proposedHash = sha256Hex(Buffer.from(newTicketText, "utf8"));
  const recordText = approvingRecord({
    runId,
    priorHash,
    proposedHash,
    implementation,
    ...recordOptions,
  });
  const { commit } = commitTicketAmendment(fx, run, newTicketText, {
    recordText,
    recordName,
  });
  ok(cli(fx, "amend", run, commit, `${run}/${recordName}`));
  return { commit, proposedHash, recordText };
}

function captureRunEvidence(fx, run) {
  const names = [
    "state.json",
    "run.log",
    "heartbeat",
    "ticket.snapshot.md",
    "ticket-amendments.jsonl",
    "human-acceptance.md",
    "human-acceptance-2.md",
  ];
  const files = {};
  for (const name of names) {
    const target = path.join(fx, run, name);
    files[name] = fs.existsSync(target)
      ? fs.readFileSync(target).toString("base64")
      : null;
  }
  return {
    files,
    head: g(fx, "rev-parse", "HEAD"),
    branch: g(fx, "branch", "--show-current"),
    status: g(fx, "status", "--porcelain"),
    done: fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")),
  };
}

function captureProtectedState(fx, run) {
  const s = state(fx, run);
  const read = (name) => {
    const target = path.join(fx, run, name);
    return fs.existsSync(target)
      ? fs.readFileSync(target).toString("base64")
      : null;
  };
  return {
    snapshot: read("ticket.snapshot.md"),
    human1: read("human-acceptance.md"),
    human2: read("human-acceptance-2.md"),
    journal: read("ticket-amendments.jsonl"),
    head: g(fx, "rev-parse", "HEAD"),
    implementation: s.implementation?.sha,
    status: s.status,
    outcome: s.outcome,
    closeout: s.closeout,
    merge: s.merge,
    done: fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")),
  };
}

function assertNoCloseoutArtifacts(fx, run, head) {
  assert.equal(g(fx, "rev-parse", "HEAD"), head);
  assert.equal(state(fx, run).outcome, undefined);
  assert.equal(state(fx, run).closeout, undefined);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
}

function gitWithInput(fx, args, input = "", extraEnv = {}) {
  const result = spawnSync("git", args, {
    cwd: fx,
    encoding: "utf8",
    env: { ...env, ...extraEnv },
    input,
  });
  assert.equal(result.status, 0, `git ${args.join(" ")}: ${result.stderr}`);
  return result.stdout.trim();
}

function offBranchTicketCommit(fx, newTicketText, parent) {
  const blob = gitWithInput(fx, ["hash-object", "-w", "--stdin"], newTicketText);
  const indexFile = path.join(fx, ".git", `tmp-index-${crypto.randomUUID()}`);
  const extraEnv = { GIT_INDEX_FILE: indexFile };
  try {
    gitWithInput(fx, ["read-tree", "HEAD"], "", extraEnv);
    gitWithInput(
      fx,
      ["update-index", "--add", "--cacheinfo", `100644,${blob},harness/tickets/Dev-T1.md`],
      "",
      extraEnv,
    );
    const tree = gitWithInput(fx, ["write-tree"], "", extraEnv);
    return gitWithInput(
      fx,
      ["commit-tree", tree, "-p", parent, "-m", "Off branch amendment", "-m", TRAILER],
    );
  } finally {
    fs.rmSync(indexFile, { force: true });
  }
}

test("authorized-amendment-chain", () => {
  const baseTicket = amendmentTicketText();
  const firstText = amendmentTicketText({
    requirements: "First approved requirement.",
  });
  const secondText = amendmentTicketText({
    requirements: "Second approved requirement.",
  });
  const { fx, run, implementation } = committedFullRun({
    profile: FULL,
    ticket: baseTicket,
    seedTopic: null,
  });
  const runId = path.basename(run);
  const oldHash = state(fx, run).ticketHash;
  const snapshotBefore = fs.readFileSync(
    path.join(fx, run, "ticket.snapshot.md"),
  );
  const firstHash = sha256Hex(Buffer.from(firstText, "utf8"));
  const firstRecord = approvingRecord({
    runId,
    priorHash: oldHash,
    proposedHash: firstHash,
    implementation,
  });
  const { commit: firstCommit } = commitTicketAmendment(fx, run, firstText, {
    recordText: firstRecord,
    recordName: "human-acceptance.md",
  });
  const firstRecordBytes = fs.readFileSync(
    path.join(fx, run, "human-acceptance.md"),
  );
  ok(cli(fx, "amend", run, firstCommit, "human-acceptance.md"));
  assert.equal(state(fx, run).ticketHash, oldHash);
  assert.equal(state(fx, run).check, null);
  assert.ok(
    fs
      .readFileSync(path.join(fx, run, "ticket.snapshot.md"))
      .equals(snapshotBefore),
  );
  assert.ok(
    fs
      .readFileSync(path.join(fx, run, "human-acceptance.md"))
      .equals(firstRecordBytes),
  );
  const firstJournal = fs.readFileSync(
    path.join(fx, run, "ticket-amendments.jsonl"),
    "utf8",
  );
  const firstEntries = firstJournal
    .trimEnd()
    .split("\n")
    .map((line) => JSON.parse(line));
  assert.equal(firstEntries.length, 1);
  assert.deepEqual(Object.keys(firstEntries[0]), [
    "version",
    "sequence",
    "runId",
    "ticketId",
    "priorHash",
    "proposedHash",
    "ticketCommit",
    "authorizationRecord",
    "authorizationSha256",
  ]);
  assert.equal(firstEntries[0].version, 1);
  assert.equal(firstEntries[0].sequence, 1);
  assert.equal(firstEntries[0].runId, runId);
  assert.equal(firstEntries[0].ticketId, "Dev-T1");
  assert.equal(firstEntries[0].priorHash, oldHash);
  assert.equal(firstEntries[0].proposedHash, firstHash);
  assert.equal(firstEntries[0].ticketCommit, firstCommit);
  assert.equal(firstEntries[0].authorizationRecord, "human-acceptance.md");
  assert.equal(firstEntries[0].authorizationSha256, sha256Hex(firstRecordBytes));

  const logBeforeDuplicate = fs.readFileSync(path.join(fx, run, "run.log"));
  const duplicate = cli(
    fx,
    "amend",
    run,
    firstCommit,
    `${run}/human-acceptance.md`,
  );
  ok(duplicate);
  assert.match(duplicate.stdout, /already registered/);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "ticket-amendments.jsonl"), "utf8"),
    firstJournal,
  );
  assert.ok(
    fs.readFileSync(path.join(fx, run, "run.log")).equals(logBeforeDuplicate),
  );

  ok(cli(fx, "check", run));
  assert.equal(state(fx, run).check.ticketHash, firstHash);
  assert.equal(state(fx, run).check.implementationSha, implementation);

  const secondHash = sha256Hex(Buffer.from(secondText, "utf8"));
  const secondRecord = approvingRecord({
    runId,
    priorHash: firstHash,
    proposedHash: secondHash,
    implementation,
    decision: "Approve the second amendment",
    partDRationale: `I explicitly approve the second amendment for run ${runId} ticket Dev-T1 from prior hash ${firstHash} to proposed hash ${secondHash}.`,
  });
  const { commit: secondCommit } = commitTicketAmendment(fx, run, secondText, {
    recordText: secondRecord,
    recordName: "human-acceptance-2.md",
  });
  const secondRecordBytes = fs.readFileSync(
    path.join(fx, run, "human-acceptance-2.md"),
  );
  ok(cli(fx, "amend", run, secondCommit, `${run}/human-acceptance-2.md`));
  assert.equal(state(fx, run).ticketHash, oldHash);
  assert.equal(state(fx, run).check, null);
  const entries = fs
    .readFileSync(path.join(fx, run, "ticket-amendments.jsonl"), "utf8")
    .trimEnd()
    .split("\n")
    .map((line) => JSON.parse(line));
  assert.equal(entries.length, 2);
  assert.equal(entries[1].sequence, 2);
  assert.equal(entries[1].priorHash, firstHash);
  assert.equal(entries[1].proposedHash, secondHash);
  assert.equal(entries[1].ticketCommit, secondCommit);
  assert.equal(entries[1].authorizationRecord, "human-acceptance-2.md");
  assert.equal(
    entries[1].authorizationSha256,
    sha256Hex(secondRecordBytes),
  );
  ok(cli(fx, "amend", run, secondCommit, "human-acceptance-2.md"));
  assert.equal(
    fs
      .readFileSync(path.join(fx, run, "ticket-amendments.jsonl"), "utf8")
      .trimEnd()
      .split("\n").length,
    2,
  );

  ok(cli(fx, "check", run));
  assert.equal(state(fx, run).check.ticketHash, secondHash);
  ok(
    cli(
      fx,
      "closeout",
      run,
      approvalFor(fx, run, implementation, { ticketHash: secondHash }),
    ),
  );
  assert.equal(state(fx, run).outcome, "done");
  const doneText = fs.readFileSync(
    path.join(fx, "harness/tickets/done/Dev-T1.md"),
    "utf8",
  );
  assert.match(doneText, /Second approved requirement/);
  const closeout = g(fx, "rev-parse", "Dev-T1");
  assert.equal(
    g(fx, "rev-list", "--parents", "-n", "1", closeout),
    `${closeout} ${secondCommit}`,
  );
  assert.ok(
    fs
      .readFileSync(path.join(fx, run, "human-acceptance.md"))
      .equals(firstRecordBytes),
  );
  assert.ok(
    fs
      .readFileSync(path.join(fx, run, "human-acceptance-2.md"))
      .equals(secondRecordBytes),
  );
  assert.ok(
    fs
      .readFileSync(path.join(fx, run, "ticket.snapshot.md"))
      .equals(snapshotBefore),
  );
});

test("amendment-authorization-and-binding", () => {
  const baseTicket = amendmentTicketText();
  const newTicket = amendmentTicketText({
    requirements: "Exact approved amendment text.",
  });
  const { fx, run, implementation } = committedFullRun({
    profile: FULL,
    ticket: baseTicket,
    seedTopic: null,
  });
  const runId = path.basename(run);
  const oldHash = state(fx, run).ticketHash;
  const proposedHash = sha256Hex(Buffer.from(newTicket, "utf8"));
  const { commit } = commitTicketAmendment(fx, run, newTicket, {
    message: "Prepare ticket amendment",
  });
  const expectFailure = (args, pattern) => {
    const before = captureRunEvidence(fx, run);
    const result = cli(fx, "amend", run, ...args);
    fails(result, pattern);
    assert.deepEqual(captureRunEvidence(fx, run), before);
    assert.ok(
      !fs.existsSync(path.join(fx, run, "ticket-amendments.jsonl")),
    );
  };
  const writeRecord = (text) =>
    write(fx, `${run}/human-acceptance.md`, text);

  expectFailure([commit, "human-acceptance-9.md"], /missing or not a regular file/);

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      includePartB: false,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /Part B — Decisions needed/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "",
    }),
  );
  expectFailure([commit, "human-acceptance.md"], /blank Human decision/);

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      partDChecked: [
        "Decisions given, continue",
        "Stop without acceptance",
      ],
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /exactly one checked Part D disposition/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "Continue",
      rationale: "Proceed normally.",
      partDRationale: `Continue this run ${runId} for ticket Dev-T1 with prior hash ${oldHash} and proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /must explicitly approve the amendment/,
  );

  writeRecord(
    approvingRecord({
      runId: "Dev-T1-20991231-0000",
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "Approve",
      partDRationale: `I approve the amendment for run Dev-T1-20991231-0000 ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /names a different run/,
  );

  writeRecord(
    approvingRecord({
      runId,
      ticketId: "Dev-T2",
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "Approve",
      partDRationale: `I approve the amendment for run ${runId} ticket Dev-T2 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /names a different ticket/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: "1".repeat(64),
      proposedHash,
      implementation,
      decision: "Approve",
      partDRationale: `I approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${"1".repeat(64)} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /must cite the exact prior ticket SHA-256 hash/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash: "2".repeat(64),
      implementation,
      decision: "Approve",
      partDRationale: `I approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${"2".repeat(64)}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /must cite the exact proposed ticket SHA-256 hash/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "Approve",
      partDRationale: `I approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash} and also ${"3".repeat(64)}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /extra or different SHA-256/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "Approve",
      partDRationale: `I do not approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /rejection or conflicting instruction/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      partDChecked: ["Explicitly accept this implementation"],
      partDRationale: `I approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /Decisions given, continue/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "{{decision}}",
      partDRationale: `I approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure([commit, "human-acceptance.md"], /unfilled placeholder/);

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "I don't approve this amendment",
      partDRationale: `I don't approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure([commit, "human-acceptance.md"], /negation or refusal/);

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "Approve the amendment",
      partDRationale: `I don't approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /rejection or conflicting instruction/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "No",
      rationale: "I approve this amendment.",
      partDRationale: `I approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /negation or refusal|must explicitly approve/,
  );

  writeRecord(
    approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
      decision: "Approve the amendment",
      partDRationale: `I approve the amendment for run ${runId} ticket Dev-T1 from prior hash ${oldHash} to proposed hash ${proposedHash}.`,
      partC: [
        {
          where: "README.md",
          change: "Change an unrelated behavior",
          blocking: "yes",
        },
      ],
    }),
  );
  expectFailure(
    [commit, "human-acceptance.md"],
    /blocking requested change/,
  );

  const positiveRecord = approvingRecord({
    runId,
    priorHash: oldHash,
    proposedHash,
    implementation,
  });
  writeRecord(positiveRecord);
  ok(cli(fx, "amend", run, commit, `${run}/human-acceptance.md`));
  assert.equal(
    state(fx, run).ticketHash,
    oldHash,
  );
  assert.equal(
    fs
      .readFileSync(path.join(fx, run, "ticket-amendments.jsonl"), "utf8")
      .trimEnd()
      .split("\n").length,
    1,
  );

  // Uncommitted ticket changes.
  {
    const scenario = committedFullRun({
      profile: FULL,
      ticket: baseTicket,
      seedTopic: null,
    });
    const sRunId = path.basename(scenario.run);
    const changedTicket = amendmentTicketText({
      requirements: "Uncommitted ticket change.",
    });
    write(scenario.fx, "harness/tickets/Dev-T1.md", changedTicket);
    const recordText = approvingRecord({
      runId: sRunId,
      priorHash: state(scenario.fx, scenario.run).ticketHash,
      proposedHash: sha256Hex(Buffer.from(changedTicket, "utf8")),
      implementation: scenario.implementation,
    });
    write(scenario.fx, `${scenario.run}/human-acceptance.md`, recordText);
    const before = captureRunEvidence(scenario.fx, scenario.run);
    fails(
      cli(
        scenario.fx,
        "amend",
        scenario.run,
        scenario.implementation,
        "human-acceptance.md",
      ),
      /invalid proposed hash|implementation commit/,
    );
    assert.deepEqual(captureRunEvidence(scenario.fx, scenario.run), before);
  }

  // Committed ticket differs from the working tree ticket.
  {
    const scenario = committedFullRun({
      profile: FULL,
      ticket: baseTicket,
      seedTopic: null,
    });
    const sRunId = path.basename(scenario.run);
    const committedTicket = amendmentTicketText({
      requirements: "Committed ticket bytes.",
    });
    const commitHash = sha256Hex(Buffer.from(committedTicket, "utf8"));
    const recordText = approvingRecord({
      runId: sRunId,
      priorHash: state(scenario.fx, scenario.run).ticketHash,
      proposedHash: commitHash,
      implementation: scenario.implementation,
    });
    const { commit: ticketCommit } = commitTicketAmendment(
      scenario.fx,
      scenario.run,
      committedTicket,
      { recordText },
    );
    write(
      scenario.fx,
      "harness/tickets/Dev-T1.md",
      amendmentTicketText({ requirements: "Different working tree ticket." }),
    );
    const before = captureRunEvidence(scenario.fx, scenario.run);
    fails(
      cli(
        scenario.fx,
        "amend",
        scenario.run,
        ticketCommit,
        "human-acceptance.md",
      ),
      /working tree does not match/,
    );
    assert.deepEqual(captureRunEvidence(scenario.fx, scenario.run), before);
  }

  // Commit with an unrelated path.
  {
    const scenario = committedFullRun({
      profile: FULL,
      ticket: baseTicket,
      seedTopic: null,
    });
    const sRunId = path.basename(scenario.run);
    const ticket = amendmentTicketText({
      requirements: "Unrelated path amendment.",
    });
    const recordText = approvingRecord({
      runId: sRunId,
      priorHash: state(scenario.fx, scenario.run).ticketHash,
      proposedHash: sha256Hex(Buffer.from(ticket, "utf8")),
      implementation: scenario.implementation,
    });
    write(scenario.fx, `${scenario.run}/human-acceptance.md`, recordText);
    write(scenario.fx, "harness/tickets/Dev-T1.md", ticket);
    write(scenario.fx, "backend/build.gradle", "// unrelated\n");
    g(
      scenario.fx,
      "add",
      "--",
      "harness/tickets/Dev-T1.md",
      "backend/build.gradle",
    );
    g(scenario.fx, "commit", "-q", "-m", "Amend with extra", "-m", TRAILER);
    const unrelatedCommit = g(scenario.fx, "rev-parse", "HEAD");
    const before = captureRunEvidence(scenario.fx, scenario.run);
    fails(
      cli(
        scenario.fx,
        "amend",
        scenario.run,
        unrelatedCommit,
        "human-acceptance.md",
      ),
      /unrelated changes/,
    );
    assert.deepEqual(captureRunEvidence(scenario.fx, scenario.run), before);
  }

  // Commit outside the run branch.
  {
    const scenario = committedFullRun({
      profile: FULL,
      ticket: baseTicket,
      seedTopic: null,
    });
    const sRunId = path.basename(scenario.run);
    const ticket = amendmentTicketText({
      requirements: "Off-branch amendment.",
    });
    const recordText = approvingRecord({
      runId: sRunId,
      priorHash: state(scenario.fx, scenario.run).ticketHash,
      proposedHash: sha256Hex(Buffer.from(ticket, "utf8")),
      implementation: scenario.implementation,
    });
    write(scenario.fx, `${scenario.run}/human-acceptance.md`, recordText);
    const offBranch = offBranchTicketCommit(
      scenario.fx,
      ticket,
      scenario.implementation,
    );
    const before = captureRunEvidence(scenario.fx, scenario.run);
    fails(
      cli(
        scenario.fx,
        "amend",
        scenario.run,
        offBranch,
        "human-acceptance.md",
      ),
      /not on the run branch history/,
    );
    assert.deepEqual(captureRunEvidence(scenario.fx, scenario.run), before);
  }

  // Altered, missing, reordered, and replayed chain evidence.
  {
    const scenario = committedFullRun({
      profile: FULL,
      ticket: baseTicket,
      seedTopic: null,
    });
    const firstTicket = amendmentTicketText({
      requirements: "First chain amendment.",
    });
    const first = registerAmendment(scenario.fx, scenario.run, {
      newTicketText: firstTicket,
      priorHash: state(scenario.fx, scenario.run).ticketHash,
      implementation: scenario.implementation,
    });
    const secondTicket = amendmentTicketText({
      requirements: "Second chain amendment.",
    });
    const second = registerAmendment(scenario.fx, scenario.run, {
      newTicketText: secondTicket,
      recordName: "human-acceptance-2.md",
      priorHash: first.proposedHash,
      implementation: scenario.implementation,
    });
    const journalPath = path.join(
      scenario.fx,
      scenario.run,
      "ticket-amendments.jsonl",
    );
    const originalJournal = fs.readFileSync(journalPath);
    const originalHuman = fs.readFileSync(
      path.join(scenario.fx, scenario.run, "human-acceptance.md"),
    );
    const assertCheckRejected = (pattern) => {
      const before = captureProtectedState(scenario.fx, scenario.run);
      fails(cli(scenario.fx, "check", scenario.run), pattern);
      assert.deepEqual(
        captureProtectedState(scenario.fx, scenario.run),
        before,
      );
    };

    const lines = originalJournal.toString("utf8").trimEnd().split("\n");
    const altered = JSON.parse(lines[0]);
    altered.proposedHash = "a".repeat(64);
    fs.writeFileSync(
      journalPath,
      `${[JSON.stringify(altered), lines[1]].join("\n")}\n`,
    );
    assertCheckRejected(/ticket bytes do not match the proposed hash/);
    fs.writeFileSync(journalPath, originalJournal);

    fs.rmSync(journalPath);
    assertCheckRejected(/unexpected commit|ticket specification changed/);
    fs.writeFileSync(journalPath, originalJournal);

    fs.writeFileSync(
      journalPath,
      `${[lines[1], lines[0]].join("\n")}\n`,
    );
    assertCheckRejected(/invalid sequence|hash link is invalid/);
    fs.writeFileSync(journalPath, originalJournal);

    fs.writeFileSync(
      journalPath,
      `${lines.join("\n")}\n${lines[0]}\n`,
    );
    assertCheckRejected(/invalid sequence|replays/);
    fs.writeFileSync(journalPath, originalJournal);

    fs.appendFileSync(
      path.join(scenario.fx, scenario.run, "human-acceptance.md"),
      "\nAltered completed record.\n",
    );
    assertCheckRejected(/authorization record .* changed/);
    fs.writeFileSync(
      path.join(scenario.fx, scenario.run, "human-acceptance.md"),
      originalHuman,
    );

    const replayBefore = captureRunEvidence(scenario.fx, scenario.run);
    fails(
      cli(
        scenario.fx,
        "amend",
        scenario.run,
        first.commit,
        "human-acceptance.md",
      ),
      /duplicate, replayed, or conflicting/,
    );
    assert.deepEqual(
      captureRunEvidence(scenario.fx, scenario.run),
      replayBefore,
    );
    fails(
      cli(
        scenario.fx,
        "amend",
        scenario.run,
        second.commit,
        "human-acceptance.md",
      ),
      /duplicate, replayed, or conflicting/,
    );
    assert.deepEqual(
      captureRunEvidence(scenario.fx, scenario.run),
      replayBefore,
    );
  }
});

test("amendment-boundaries", () => {
  const base = amendmentTicketText();
  const baseScope = "Reserved Orchestrator-closeout-only paths:\n\n- None.\n\nAdditional Orchestrator-closeout-only paths:\n\n- None.\n\nAdditional implementation paths:\n\n- `README.md`\n";
  const boundaryMutations = [
    {
      name: "execution profile",
      text: amendmentTicketText({
        profile: { ...FULL, noBehaviorChange: true },
      }),
      pattern: /protected boundary: execution profile/,
    },
    {
      name: "scope path",
      text: amendmentTicketText({
        profile: { ...FULL, paths: ["README.md", "backend/build.gradle"] },
      }),
      pattern: /protected boundary: execution profile/,
    },
    {
      name: "implementation allowance",
      text: amendmentTicketText({
        scopeAllowances: baseScope.replace(
          "Additional implementation paths:\n\n- `README.md`",
          "Additional implementation paths:\n\n- `README.md`\n- `harness/README.md`",
        ),
      }),
      pattern: /protected boundary: Scope-gate allowances/,
    },
    {
      name: "closeout allowance",
      text: amendmentTicketText({
        scopeAllowances: baseScope.replace(
          "Additional Orchestrator-closeout-only paths:\n\n- None.",
          "Additional Orchestrator-closeout-only paths:\n\n- `harness/tickets/Dev-T1.md`",
        ),
      }),
      pattern: /protected boundary: Scope-gate allowances/,
    },
    {
      name: "mechanical check",
      text: amendmentTicketText({
        mechanical: "Durable automated tests:\n\n- Run the fixture check.\n- Added required check.\n",
      }),
      pattern: /protected boundary: Mechanical checks/,
    },
    {
      name: "manual check",
      text: amendmentTicketText({
        manual: "Manual browser check is required.",
      }),
      pattern: /protected boundary: One-time manual verification/,
    },
    {
      name: "ticket-assigned gate extensions",
      text: amendmentTicketText({
        gateExtensions: "- `README.md`",
      }),
      pattern: /protected boundary: ticket-assigned gate extensions/,
    },
    {
      name: "heading presence",
      text: base.replace(
        /## One-time manual verification\n\nNone\.\n\n/,
        "",
      ),
      pattern: /protected boundary: One-time manual verification heading presence/,
    },
    {
      name: "ambiguous boundary",
      text: `${base}\n### Scope-gate allowances\n\n- None.\n`,
      pattern: /malformed or ambiguous protected boundary: Scope-gate allowances/,
    },
  ];

  for (const mutation of boundaryMutations) {
    const { fx, run, implementation } = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const runId = path.basename(run);
    const oldHash = state(fx, run).ticketHash;
    const proposedHash = sha256Hex(Buffer.from(mutation.text, "utf8"));
    const recordText = approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
    });
    const { commit } = commitTicketAmendment(fx, run, mutation.text, {
      recordText,
    });
    const before = captureRunEvidence(fx, run);
    fails(cli(fx, "amend", run, commit, "human-acceptance.md"), mutation.pattern);
    assert.deepEqual(captureRunEvidence(fx, run), before);
    assert.ok(!fs.existsSync(path.join(fx, run, "ticket-amendments.jsonl")));
  }

  {
    const { fx, run, implementation } = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const runId = path.basename(run);
    const oldHash = state(fx, run).ticketHash;
    const ordinary = amendmentTicketText({
      requirements: "Ordinary requirement text updated with more detail.",
    });
    const proposedHash = sha256Hex(Buffer.from(ordinary, "utf8"));
    const recordText = approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
    });
    const { commit } = commitTicketAmendment(fx, run, ordinary, {
      recordText,
    });
    ok(cli(fx, "amend", run, commit, "human-acceptance.md"));
    const entries = fs
      .readFileSync(path.join(fx, run, "ticket-amendments.jsonl"), "utf8")
      .trimEnd()
      .split("\n")
      .map((line) => JSON.parse(line));
    assert.equal(entries.length, 1);
    assert.equal(entries[0].proposedHash, proposedHash);
  }

  // Unrecorded ticket edits fail check and commit before implementation.
  {
    const fx = fixture({ profile: FULL, ticket: base });
    const run = begin(fx);
    const original = fs.readFileSync(
      path.join(fx, "harness/tickets/Dev-T1.md"),
    );
    write(fx, "README.md", "# Fixture\n\nChanged.\n");
    ok(cli(fx, "check", run));
    fs.writeFileSync(
      path.join(fx, "harness/tickets/Dev-T1.md"),
      `${original.toString("utf8")}\nUnrecorded edit.\n`,
    );
    fails(
      cli(fx, "commit", run, "Commit with unrecorded ticket edit"),
      /ticket specification changed/,
    );
    fails(cli(fx, "check", run), /ticket specification changed/);
  }

  // Unrecorded ticket edits fail check and closeout after implementation.
  {
    const { fx, run, implementation } = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const original = fs.readFileSync(
      path.join(fx, "harness/tickets/Dev-T1.md"),
    );
    fs.writeFileSync(
      path.join(fx, "harness/tickets/Dev-T1.md"),
      `${original.toString("utf8")}\nUnrecorded edit.\n`,
    );
    fails(cli(fx, "check", run), /ticket specification changed/);
    fails(
      cli(fx, "closeout", run, approvalFor(fx, run, implementation)),
      /ticket specification changed/,
    );
    assertNoCloseoutArtifacts(fx, run, implementation);
  }

  // Accepted validated ledger lifecycle change inside the ticket amendment commit.
  {
    const { fx, run, implementation } = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const runId = path.basename(run);
    const oldHash = state(fx, run).ticketHash;
    const amended = amendmentTicketText({
      requirements: "Amendment with validated ledger lifecycle change.",
    });
    const proposedHash = sha256Hex(Buffer.from(amended, "utf8"));
    const recordText = approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
    });
    write(fx, `${run}/human-acceptance.md`, recordText);
    const plan = fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8");
    const pausedPlan = plan.replace(
      "| in-progress | First |",
      "| awaiting-human | First |",
    );
    assert.notEqual(pausedPlan, plan);
    write(fx, "harness/tickets/Dev-T1.md", amended);
    write(fx, "harness/plan.md", pausedPlan);
    g(fx, "add", "--", "harness/tickets/Dev-T1.md", "harness/plan.md");
    g(
      fx,
      "commit",
      "-q",
      "-m",
      "Amend ticket with ledger lifecycle change",
      "-m",
      TRAILER,
    );
    const commit = g(fx, "rev-parse", "HEAD");
    ok(cli(fx, "amend", run, commit, "human-acceptance.md"));
    assert.equal(state(fx, run).check, null);
    ok(cli(fx, "check", run));
    assert.equal(state(fx, run).check.ticketHash, proposedHash);
    ok(
      cli(
        fx,
        "closeout",
        run,
        approvalFor(fx, run, implementation, { ticketHash: proposedHash }),
      ),
    );
    assert.equal(state(fx, run).outcome, "done");
    assert.match(
      fs.readFileSync(path.join(fx, "harness/tickets/done/Dev-T1.md"), "utf8"),
      /validated ledger lifecycle change/,
    );
    assert.match(
      fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8"),
      /\| \[Dev-T1\]\(tickets\/done\/Dev-T1\.md\) \| done \| First \| \d{4}-\d\d-\d\d \|/,
    );
    const closeout = g(fx, "rev-parse", "Dev-T1");
    assert.equal(
      g(fx, "rev-list", "--parents", "-n", "1", closeout),
      `${closeout} ${commit}`,
    );
  }

  // Accepted separately committed pause ledger lifecycle before registration.
  {
    const { fx, run, implementation } = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const runId = path.basename(run);
    const oldHash = state(fx, run).ticketHash;
    const plan = fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8");
    const pausedPlan = plan.replace(
      "| in-progress | First |",
      "| awaiting-human | First |",
    );
    assert.notEqual(pausedPlan, plan);
    write(fx, "harness/plan.md", pausedPlan);
    g(fx, "add", "--", "harness/plan.md");
    g(fx, "commit", "-q", "-m", "Pause ledger lifecycle", "-m", TRAILER);
    const amended = amendmentTicketText({
      requirements: "Amendment after pause ledger commit.",
    });
    const proposedHash = sha256Hex(Buffer.from(amended, "utf8"));
    const recordText = approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
    });
    const { commit: ticketCommit } = commitTicketAmendment(fx, run, amended, {
      recordText,
    });
    ok(cli(fx, "amend", run, ticketCommit, "human-acceptance.md"));
    assert.equal(state(fx, run).check, null);
    ok(cli(fx, "check", run));
    assert.equal(state(fx, run).check.ticketHash, proposedHash);
    ok(
      cli(
        fx,
        "closeout",
        run,
        approvalFor(fx, run, implementation, { ticketHash: proposedHash }),
      ),
    );
    assert.equal(state(fx, run).outcome, "done");
    assert.match(
      fs.readFileSync(path.join(fx, "harness/tickets/done/Dev-T1.md"), "utf8"),
      /Amendment after pause ledger commit/,
    );
    const closeout = g(fx, "rev-parse", "Dev-T1");
    assert.equal(
      g(fx, "rev-list", "--parents", "-n", "1", closeout),
      `${closeout} ${ticketCommit}`,
    );
  }

  // Denied unrelated plan change in a ticket amendment commit.
  {
    const { fx, run, implementation } = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const runId = path.basename(run);
    const oldHash = state(fx, run).ticketHash;
    const amended = amendmentTicketText({
      requirements: "Amendment with unrelated ledger change.",
    });
    const proposedHash = sha256Hex(Buffer.from(amended, "utf8"));
    const recordText = approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
    });
    write(fx, `${run}/human-acceptance.md`, recordText);
    write(fx, "harness/tickets/Dev-T1.md", amended);
    const plan = fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8");
    const unrelatedPlan = plan.replace(
      "| [Dev-T2](tickets/Dev-T2.md) | to-do | Second | |",
      "| [Dev-T2](tickets/Dev-T2.md) | failed | Second | |",
    );
    assert.notEqual(unrelatedPlan, plan);
    write(fx, "harness/plan.md", unrelatedPlan);
    g(fx, "add", "--", "harness/tickets/Dev-T1.md", "harness/plan.md");
    g(fx, "commit", "-q", "-m", "Amend with unrelated plan change", "-m", TRAILER);
    const commit = g(fx, "rev-parse", "HEAD");
    const before = captureRunEvidence(fx, run);
    fails(
      cli(fx, "amend", run, commit, "human-acceptance.md"),
      /outside the ticket row/,
    );
    assert.deepEqual(captureRunEvidence(fx, run), before);
    assert.ok(!fs.existsSync(path.join(fx, run, "ticket-amendments.jsonl")));
  }

  // Denied done-status transition in the ledger.
  {
    const { fx, run, implementation } = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const runId = path.basename(run);
    const oldHash = state(fx, run).ticketHash;
    const amended = amendmentTicketText({
      requirements: "Amendment with done ledger status.",
    });
    const proposedHash = sha256Hex(Buffer.from(amended, "utf8"));
    const recordText = approvingRecord({
      runId,
      priorHash: oldHash,
      proposedHash,
      implementation,
    });
    write(fx, `${run}/human-acceptance.md`, recordText);
    write(fx, "harness/tickets/Dev-T1.md", amended);
    const plan = fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8");
    const donePlan = plan.replace(
      "| in-progress | First |",
      "| done | First |",
    );
    assert.notEqual(donePlan, plan);
    write(fx, "harness/plan.md", donePlan);
    g(fx, "add", "--", "harness/tickets/Dev-T1.md", "harness/plan.md");
    g(fx, "commit", "-q", "-m", "Amend with done ledger status", "-m", TRAILER);
    const commit = g(fx, "rev-parse", "HEAD");
    const before = captureRunEvidence(fx, run);
    fails(
      cli(fx, "amend", run, commit, "human-acceptance.md"),
      /valid ticket row status change/,
    );
    assert.deepEqual(captureRunEvidence(fx, run), before);
    assert.ok(!fs.existsSync(path.join(fx, run, "ticket-amendments.jsonl")));
  }

  // Denied unrecorded working-tree plan change.
  {
    const { fx, run, implementation } = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const plan = fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8");
    const pausedPlan = plan.replace(
      "| in-progress | First |",
      "| awaiting-human | First |",
    );
    assert.notEqual(pausedPlan, plan);
    write(fx, "harness/plan.md", pausedPlan);
    fails(cli(fx, "check", run), /harness\/plan\.md differs/);
    fails(
      cli(fx, "closeout", run, approvalFor(fx, run, implementation)),
      /harness\/plan\.md differs/,
    );
    assertNoCloseoutArtifacts(fx, run, implementation);
  }
});

test("amendment-evidence-freshness", () => {
  const profile = {
    ...FULL,
    checks: [
      {
        cwd: ".",
        argv: [
          "node",
          "-e",
          'if(require("node:fs").existsSync("harness/runs/fail-amend-check"))process.exit(4)',
        ],
      },
    ],
  };
  const base = amendmentTicketText({ profile });
  const amended = amendmentTicketText({
    profile,
    requirements: "Amended requirement with fresh evidence.",
  });
  const { fx, run, implementation } = committedFullRun({
    profile,
    ticket: base,
    seedTopic: null,
  });
  const runId = path.basename(run);
  const oldHash = state(fx, run).ticketHash;
  ok(cli(fx, "check", run));
  assert.equal(state(fx, run).check.ticketHash, oldHash);
  const oldApproval = approvalFor(fx, run, implementation, {
    ticketHash: oldHash,
  });
  const proposedHash = sha256Hex(Buffer.from(amended, "utf8"));
  const recordText = approvingRecord({
    runId,
    priorHash: oldHash,
    proposedHash,
    implementation,
  });
  const { commit: amendmentCommit } = commitTicketAmendment(fx, run, amended, {
    recordText,
  });
  ok(cli(fx, "amend", run, amendmentCommit, "human-acceptance.md"));
  assert.equal(state(fx, run).check, null);

  fails(
    cli(fx, "closeout", run, oldApproval),
    /no successful check matches/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);
  assert.equal(state(fx, run).status, "committed");

  ok(cli(fx, "check", run));
  assert.equal(state(fx, run).check.ticketHash, proposedHash);
  assert.equal(state(fx, run).check.implementationSha, implementation);
  assert.equal(state(fx, run).check.head, amendmentCommit);

  fails(
    cli(fx, "closeout", run, oldApproval),
    /approval must be exactly/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);

  const wrongHashApproval = approvalFor(fx, run, implementation, {
    ticketHash: "f".repeat(64),
  });
  fails(
    cli(fx, "closeout", run, wrongHashApproval),
    /approval must be exactly/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);

  const baseline = state(fx, run).baselineSha;
  const wrongImplementationApproval = approvalFor(fx, run, baseline, {
    ticketHash: proposedHash,
  });
  fails(
    cli(fx, "closeout", run, wrongImplementationApproval),
    /approval must be exactly/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);

  write(fx, "harness/runs/fail-amend-check", "");
  fails(cli(fx, "check", run), /profile-1 failed/);
  assert.equal(state(fx, run).check, null);
  fs.unlinkSync(path.join(fx, "harness/runs/fail-amend-check"));
  const goodApproval = approvalFor(fx, run, implementation, {
    ticketHash: proposedHash,
  });
  fails(
    cli(fx, "closeout", run, goodApproval),
    /no successful check matches/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);

  ok(cli(fx, "check", run));
  const ticketFile = path.join(fx, "harness/tickets/Dev-T1.md");
  const ticketBytes = fs.readFileSync(ticketFile);
  fs.writeFileSync(
    ticketFile,
    `${ticketBytes.toString("utf8")}\nUnrecorded amendment drift.\n`,
  );
  fails(
    cli(fx, "closeout", run, goodApproval),
    /ticket specification changed/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);
  fails(cli(fx, "check", run), /ticket specification changed/);
  fs.writeFileSync(ticketFile, ticketBytes);

  ok(cli(fx, "check", run));
  const readmeFile = path.join(fx, "README.md");
  const readmeBytes = fs.readFileSync(readmeFile);
  fs.writeFileSync(readmeFile, "# Implementation drift\n");
  fails(
    cli(fx, "closeout", run, goodApproval),
    /no successful check matches|implementation drift/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);
  fails(cli(fx, "check", run), /implementation drift/);
  fs.writeFileSync(readmeFile, readmeBytes);

  ok(cli(fx, "check", run));
  ok(cli(fx, "closeout", run, goodApproval));
  assert.equal(state(fx, run).outcome, "done");
  const doneText = fs.readFileSync(
    path.join(fx, "harness/tickets/done/Dev-T1.md"),
    "utf8",
  );
  assert.match(doneText, /Amended requirement with fresh evidence/);
  const closeout = g(fx, "rev-parse", "Dev-T1");
  assert.equal(
    g(fx, "rev-list", "--parents", "-n", "1", closeout),
    `${closeout} ${amendmentCommit}`,
  );
});

test("human-acceptance-sha-freshness", () => {
  const base = amendmentTicketText();
  const { fx, run, implementation, baseline } = committedFullRun({
    profile: FULL,
    ticket: base,
    seedTopic: null,
  });
  const runId = path.basename(run);
  const recordPath = path.join(fx, run, "human-acceptance.md");
  const goodText = explicitAcceptanceRecord({ runId, implementation });
  write(fx, `${run}/human-acceptance.md`, goodText);
  const beforeGood = captureRunEvidence(fx, run);
  const good = cli(fx, "human-acceptance-sha-check", run, "human-acceptance.md");
  ok(good);
  assert.match(good.stdout, /Dev-T1/);
  assert.match(good.stdout, new RegExp(runId));
  assert.match(good.stdout, new RegExp(implementation));
  assert.match(good.stdout, /does not grant acceptance/);
  assert.deepEqual(captureRunEvidence(fx, run), beforeGood);
  assert.ok(!fs.existsSync(path.join(fx, run, "approval.json")));
  assert.equal(state(fx, run).outcome, undefined);
  assert.equal(state(fx, run).status, "committed");
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));

  const rejectRecord = (name, text, pattern) => {
    write(fx, `${run}/${name}`, text);
    const before = captureRunEvidence(fx, run);
    fails(cli(fx, "human-acceptance-sha-check", run, name), pattern);
    assert.deepEqual(captureRunEvidence(fx, run), before);
  };

  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(/- Current implementation commit: .*\n/, ""),
    /Current implementation commit is missing/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      "- Current implementation commit:\n",
    ),
    /Current implementation commit is blank/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      "- Current implementation commit: `{{implementation-commit-sha}}`\n",
    ),
    /Current implementation commit is a placeholder/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      `- Current implementation commit: \`${implementation}\`\n- Current implementation commit: \`${implementation}\`\n`,
    ),
    /ambiguous: multiple fields/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      `- Current implementation commit: \`${implementation} ${implementation}\`\n`,
    ),
    /ambiguous: multiple SHAs/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      "- Current implementation commit: `abc123`\n",
    ),
    /not a valid full commit SHA/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    explicitAcceptanceRecord({ runId, implementation: baseline }),
    /stale or different/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    explicitAcceptanceRecord({
      runId,
      ticketId: "Dev-T2",
      implementation,
    }),
    /names a different ticket|does not match Dev-T1/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    explicitAcceptanceRecord({
      runId: "Dev-T1-20991231-0000",
      implementation,
    }),
    /does not match/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    humanRecordText({
      runId,
      implementation,
      includePartB: false,
      partDChecked: ["Decisions given, continue"],
    }),
    /must select "Explicitly accept this implementation"/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    humanRecordText({
      runId,
      implementation,
      includePartB: false,
      partDChecked: [
        "Explicitly accept this implementation",
        "Stop without acceptance",
      ],
    }),
    /exactly one checked Part D disposition/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    humanRecordText({
      runId,
      implementation,
      partB: [{ decision: "" }],
      partDChecked: ["Explicitly accept this implementation"],
    }),
    /unresolved Part B decision/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    humanRecordText({
      runId,
      implementation,
      includePartB: false,
      partC: [{ where: "view", change: "fix", blocking: "yes" }],
      partDChecked: ["Explicitly accept this implementation"],
    }),
    /blocking Part C/,
  );
  fails(
    cli(
      fx,
      "human-acceptance-sha-check",
      run,
      "human-acceptance-9.md",
    ),
    /missing or not a regular file/,
  );
  write(fx, "harness/runs/outside-run/human-acceptance.md", goodText);
  fails(
    cli(
      fx,
      "human-acceptance-sha-check",
      run,
      "harness/runs/outside-run/human-acceptance.md",
    ),
    /directly inside the run folder/,
  );

  // A later implementation change makes the earlier acceptance stale.
  {
    const later = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const laterRunId = path.basename(later.run);
    const earlierText = explicitAcceptanceRecord({
      runId: laterRunId,
      implementation: later.implementation,
    });
    write(later.fx, `${later.run}/human-acceptance.md`, earlierText);
    ok(
      cli(
        later.fx,
        "human-acceptance-sha-check",
        later.run,
        "human-acceptance.md",
      ),
    );
    write(later.fx, "README.md", "# Later implementation\n");
    g(later.fx, "add", "--", "README.md");
    g(later.fx, "commit", "-q", "-m", "Later implementation", "-m", TRAILER);
    const laterImplementation = g(later.fx, "rev-parse", "HEAD");
    const statePath = path.join(later.fx, later.run, "state.json");
    const laterState = JSON.parse(fs.readFileSync(statePath, "utf8"));
    laterState.implementation.sha = laterImplementation;
    fs.writeFileSync(statePath, `${JSON.stringify(laterState, null, 2)}\n`);
    const beforeStale = captureRunEvidence(later.fx, later.run);
    fails(
      cli(
        later.fx,
        "human-acceptance-sha-check",
        later.run,
        "human-acceptance.md",
      ),
      /stale or different/,
    );
    assert.deepEqual(captureRunEvidence(later.fx, later.run), beforeStale);
    assert.equal(state(later.fx, later.run).outcome, undefined);
    assert.ok(!fs.existsSync(path.join(later.fx, "harness/tickets/done/Dev-T1.md")));
  }

  // A separate recovery fixture with a new numbered explicit confirmation.
  {
    const recovery = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const recoveryRunId = path.basename(recovery.run);
    const earlierText = explicitAcceptanceRecord({
      runId: recoveryRunId,
      implementation: recovery.implementation,
    });
    write(recovery.fx, `${recovery.run}/human-acceptance.md`, earlierText);
    const earlierBytes = fs.readFileSync(
      path.join(recovery.fx, recovery.run, "human-acceptance.md"),
    );
    write(recovery.fx, "README.md", "# Owner-directed recovery implementation\n");
    g(recovery.fx, "add", "--", "README.md");
    g(
      recovery.fx,
      "commit",
      "-q",
      "-m",
      "Owner-directed recovery implementation",
      "-m",
      TRAILER,
    );
    const newImplementation = g(recovery.fx, "rev-parse", "HEAD");
    const recoveryStatePath = path.join(
      recovery.fx,
      recovery.run,
      "state.json",
    );
    const recoveryState = JSON.parse(
      fs.readFileSync(recoveryStatePath, "utf8"),
    );
    recoveryState.implementation.sha = newImplementation;
    fs.writeFileSync(
      recoveryStatePath,
      `${JSON.stringify(recoveryState, null, 2)}\n`,
    );
    const newRecord = explicitAcceptanceRecord({
      runId: recoveryRunId,
      implementation: newImplementation,
      priorRecord: "human-acceptance.md",
    });
    write(recovery.fx, `${recovery.run}/human-acceptance-2.md`, newRecord);
    const beforeGate = captureRunEvidence(recovery.fx, recovery.run);
    const result = cli(
      recovery.fx,
      "human-acceptance-sha-check",
      recovery.run,
      `${recovery.run}/human-acceptance-2.md`,
    );
    ok(result);
    assert.match(result.stdout, /does not grant acceptance/);
    assert.deepEqual(captureRunEvidence(recovery.fx, recovery.run), beforeGate);
    assert.ok(
      fs
        .readFileSync(
          path.join(recovery.fx, recovery.run, "human-acceptance.md"),
        )
        .equals(earlierBytes),
    );
    assert.ok(!fs.existsSync(path.join(recovery.fx, recovery.run, "approval.json")));
    assert.equal(state(recovery.fx, recovery.run).status, "committed");
    assert.equal(state(recovery.fx, recovery.run).outcome, undefined);
    assert.ok(fs.existsSync(path.join(recovery.fx, "harness/tickets/Dev-T1.md")));
    assert.ok(
      !fs.existsSync(path.join(recovery.fx, "harness/tickets/done/Dev-T1.md")),
    );
  }
});

test("run-lifecycle-metadata-record: start and closeout write consistent explicit records", () => {
  const fx = fixture();
  const sessionLogPath = writeSyntheticSession(fx);
  const sessionBytes = fs.readFileSync(
    path.join(fx, SYNTHETIC_SESSION_REL),
  );
  const run = startWithMetadata(fx, "Dev-T1", sessionLogPath, [
    "int-1",
    "int-2",
  ]);
  const startRel = `${run}/token-usage.start.json`;
  const startRecord = readFixtureJson(fx, startRel);
  assert.deepEqual(startRecord, {
    ticketId: "Dev-T1",
    sessionLogPath,
    interactionIds: ["int-1", "int-2"],
  });
  assert.deepEqual(Object.keys(startRecord).sort(), [
    "interactionIds",
    "sessionLogPath",
    "ticketId",
  ]);
  assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.json`)));
  assert.deepEqual(
    fs.readFileSync(path.join(fx, SYNTHETIC_SESSION_REL)),
    sessionBytes,
  );

  write(fx, "README.md", "# Fixture\n\nRecorded change.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README with recorded metadata"));
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  ok(
    cli(
      fx,
      "closeout",
      run,
      ...usageMetadataArgs(sessionLogPath, ["int-1", "int-2", "int-3"]),
    ),
  );
  const completionRecord = readFixtureJson(fx, `${run}/token-usage.json`);
  assert.deepEqual(completionRecord, {
    ticketId: "Dev-T1",
    sessionLogPath,
    interactionIds: ["int-1", "int-2", "int-3"],
  });
  assert.deepEqual(Object.keys(completionRecord).sort(), [
    "interactionIds",
    "sessionLogPath",
    "ticketId",
  ]);
  assert.deepEqual(readFixtureJson(fx, startRel), startRecord);
  assert.equal(state(fx, run).outcome, "done");
  assert.equal(g(fx, "branch", "--show-current"), "main");
  assert.deepEqual(
    fs.readFileSync(path.join(fx, SYNTHETIC_SESSION_REL)),
    sessionBytes,
  );
});

test("run-lifecycle-metadata-record: runs without metadata write no records", () => {
  const fx = fixture();
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nNo metadata change.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README without metadata"));
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  ok(cli(fx, "closeout", run));
  assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.start.json`)));
  assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.json`)));
  assert.equal(state(fx, run).outcome, "done");
});

test("run-lifecycle-metadata-failures: invalid start metadata fails before changes", () => {
  const fx = fixture();
  const head = g(fx, "rev-parse", "HEAD");
  const plan = fs.readFileSync(path.join(fx, "harness/plan.md"));
  const ticket = fs.readFileSync(
    path.join(fx, "harness/tickets/Dev-T1.md"),
  );
  const cases = [
    ["--session", "./synthetic-session.jsonl"],
    ["--interaction", "int-1"],
    ["--session"],
    ["--session", "", "--interaction", "int-1"],
    ["--session", "./synthetic-session.jsonl", "--interaction", ""],
    [
      "--session",
      "./synthetic-session.jsonl",
      "--interaction",
      "int-1",
      "--interaction",
      "int-1",
    ],
    ["--session", "./a.jsonl", "--session", "./b.jsonl", "--interaction", "int-1"],
    [
      "--session",
      "./synthetic-session.jsonl",
      "--interaction",
      "int-1",
      "--bogus",
      "x",
    ],
    [
      "--session",
      "./synthetic-session.jsonl",
      "--interaction",
      "int-1",
      "extra",
    ],
    ["--session", "./synthetic-session.jsonl", "--interaction", "--other"],
  ];
  for (const args of cases) {
    fails(cli(fx, "start", "Dev-T1", ...args), /FAIL: /);
    assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
    assert.equal(g(fx, "rev-parse", "HEAD"), head);
    assert.deepEqual(fs.readFileSync(path.join(fx, "harness/plan.md")), plan);
    assert.deepEqual(
      fs.readFileSync(path.join(fx, "harness/tickets/Dev-T1.md")),
      ticket,
    );
    assert.ok(
      !fs.existsSync(path.join(fx, "harness/runs")) ||
        fs.readdirSync(path.join(fx, "harness/runs")).length === 0,
    );
  }

  const sessionLogPath = writeSyntheticSession(fx);
  write(fx, "stray.txt", "x");
  fails(
    cli(
      fx,
      "start",
      "Dev-T1",
      ...usageMetadataArgs(sessionLogPath, ["int-1"]),
    ),
    /preflight failed/,
  );
  assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  assert.deepEqual(fs.readdirSync(path.join(fx, "harness/runs")), [
    "synthetic-session.jsonl",
  ]);
});

test("run-lifecycle-metadata-failures: closeout metadata validation fails before changes", () => {
  const fx = fixture();
  const sessionLogPath = writeSyntheticSession(fx);
  const run = startWithMetadata(fx, "Dev-T1", sessionLogPath, [
    "int-1",
    "int-2",
  ]);
  write(fx, "README.md", "# Fixture\n\nRecorded change.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README with recorded metadata"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  const completionPath = path.join(fx, `${run}/token-usage.json`);
  const assertUnchanged = () => {
    assertNoCloseout(fx, run, implementation);
    assert.equal(state(fx, run).status, "committed");
    assert.ok(!fs.existsSync(completionPath));
  };
  assertUnchanged();
  const startPath = path.join(fx, `${run}/token-usage.start.json`);
  const originalStart = fs.readFileSync(startPath, "utf8");

  fails(cli(fx, "closeout", run), /requires --session and --interaction/);
  assertUnchanged();
  const invalidCases = [
    ["--session", sessionLogPath],
    ["--interaction", "int-1"],
    ["--session", "", "--interaction", "int-1"],
    ["--session", sessionLogPath, "--interaction", ""],
    [
      "--session",
      sessionLogPath,
      "--interaction",
      "int-1",
      "--interaction",
      "int-1",
    ],
    [
      "--session",
      sessionLogPath,
      "--interaction",
      "int-1",
      "--bogus",
      "x",
    ],
  ];
  for (const args of invalidCases) {
    fails(cli(fx, "closeout", run, ...args), /FAIL: /);
    assertUnchanged();
  }
  fails(
    cli(
      fx,
      "closeout",
      run,
      ...usageMetadataArgs("./other-session.jsonl", ["int-1", "int-2"]),
    ),
    /session log path does not match/,
  );
  assertUnchanged();
  fails(
    cli(
      fx,
      "closeout",
      run,
      ...usageMetadataArgs(sessionLogPath, ["int-1"]),
    ),
    /must include start interaction ID: int-2/,
  );
  assertUnchanged();

  fs.writeFileSync(
    startPath,
    `${JSON.stringify(
      { ...JSON.parse(originalStart), ticketId: "Dev-T2" },
      null,
      2,
    )}\n`,
  );
  fails(
    cli(
      fx,
      "closeout",
      run,
      ...usageMetadataArgs(sessionLogPath, ["int-1", "int-2"]),
    ),
    /ticketId does not match the run ticket Dev-T1/,
  );
  assertUnchanged();
  fs.writeFileSync(startPath, originalStart);

  fs.rmSync(path.join(fx, `${run}/handoff-1.md`));
  fails(
    cli(
      fx,
      "closeout",
      run,
      ...usageMetadataArgs(sessionLogPath, ["int-1", "int-2"]),
    ),
    /handoff-1.md is required/,
  );
  assertUnchanged();
});

test("run-lifecycle-metadata-failures: closeout metadata without a start record fails", () => {
  const fx = fixture();
  const run = begin(fx);
  write(fx, "README.md", "# Fixture\n\nNo record change.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README without a start record"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  fails(
    cli(
      fx,
      "closeout",
      run,
      ...usageMetadataArgs("./synthetic-session.jsonl", ["int-1"]),
    ),
    /no token-usage start record exists/,
  );
  assertNoCloseout(fx, run, implementation);
  assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.start.json`)));
  assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.json`)));
});

test("run-lifecycle-metadata-failures: failed closeout or merge leaves no completion record", () => {
  const merge = recordedCommittedRun();
  write(
    merge.fx,
    ".git/hooks/post-merge",
    '#!/bin/sh\nprintf "# Changed after merge\\n" > README.md\n',
    0o755,
  );
  fails(
    cli(
      merge.fx,
      "closeout",
      merge.run,
      ...usageMetadataArgs(merge.sessionLogPath, ["int-1"]),
    ),
    /failed verification/,
  );
  assert.ok(
    fs.existsSync(path.join(merge.fx, `${merge.run}/token-usage.start.json`)),
  );
  assert.ok(
    !fs.existsSync(path.join(merge.fx, `${merge.run}/token-usage.json`)),
  );
  assert.notEqual(state(merge.fx, merge.run).outcome, "done");
  assert.doesNotMatch(
    fs.readFileSync(path.join(merge.fx, merge.run, "run.log"), "utf8"),
    /Outcome: done/,
  );

  const hook = recordedCommittedRun();
  write(
    hook.fx,
    ".git/hooks/commit-msg",
    '#!/bin/sh\nprintf "Hook removed trailer\\n" > "$1"\n',
    0o755,
  );
  fails(
    cli(
      hook.fx,
      "closeout",
      hook.run,
      ...usageMetadataArgs(hook.sessionLogPath, ["int-1"]),
    ),
    /failed verification/,
  );
  assert.ok(!fs.existsSync(path.join(hook.fx, `${hook.run}/token-usage.json`)));
  assert.notEqual(state(hook.fx, hook.run).outcome, "done");
  assert.doesNotMatch(
    fs.readFileSync(path.join(hook.fx, hook.run, "run.log"), "utf8"),
    /Outcome: done/,
  );
});

test("documented-run-record-workflow: full closeout accepts metadata after the approval file", () => {
  const profile = {
    lane: "full",
    changeClass: "standard",
    paths: ["README.md"],
    checks: [],
  };
  const fx = fixture({ profile });
  const sessionLogPath = writeSyntheticSession(fx);
  const run = startWithMetadata(fx, "Dev-T1", sessionLogPath, ["int-start"]);
  write(fx, "README.md", "# Fixture\n\nFull recorded change.\n");
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, "Edit README in the full lane"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  const approval = approvalFor(fx, run, implementation);
  ok(
    cli(
      fx,
      "closeout",
      run,
      approval,
      ...usageMetadataArgs(sessionLogPath, ["int-start", "int-cont"]),
    ),
  );
  assert.deepEqual(readFixtureJson(fx, `${run}/token-usage.json`), {
    ticketId: "Dev-T1",
    sessionLogPath,
    interactionIds: ["int-start", "int-cont"],
  });
  assert.equal(state(fx, run).outcome, "done");
});

function manualRunSnapshot(fx, run) {
  const dir = path.join(fx, run);
  const entries = {};
  if (!fs.existsSync(dir)) return entries;
  for (const name of fs.readdirSync(dir).sort()) {
    const target = path.join(dir, name);
    const stat = fs.lstatSync(target);
    if (stat.isSymbolicLink()) {
      entries[name] = `symlink:${fs.readlinkSync(target)}`;
    } else if (stat.isDirectory()) {
      entries[name] = "directory";
    } else if (stat.isFile()) {
      entries[name] = `file:${fs.readFileSync(target).toString("base64")}`;
    } else {
      entries[name] = "other";
    }
  }
  return entries;
}

const tokenUsageScript = path.join(
  REAL,
  "harness",
  "scripts",
  "token-usage.mjs",
);
const tokenUsageCli = (fx, ...args) => sh(fx, "node", [tokenUsageScript, ...args]);

test("manual-run-metadata-record: manual helpers record explicit start and completion metadata", () => {
  const { fx, run } = manualFixture();
  const sessionRel = "harness/runs/manual-synthetic-session.jsonl";
  const sessionLogPath = `./${sessionRel}`;
  write(fx, sessionRel, "this is not a JSONL session log\n");
  write(fx, `${run}/heartbeat`, "2026-12-03T12:50:00+01:00 existing heartbeat\n");
  const sessionBytes = fs.readFileSync(path.join(fx, sessionRel));
  const logBytes = fs.readFileSync(path.join(fx, run, "run.log"));
  const heartbeatBytes = fs.readFileSync(path.join(fx, run, "heartbeat"));
  const blockRead =
    typeof process.getuid === "function" && process.getuid() !== 0;
  if (blockRead) fs.chmodSync(path.join(fx, sessionRel), 0);
  try {
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1", "int-2"]),
      ),
    );
  } finally {
    if (blockRead) fs.chmodSync(path.join(fx, sessionRel), 0o600);
  }
  const startRel = `${run}/token-usage.start.json`;
  const startBytes = fs.readFileSync(path.join(fx, startRel));
  const startRecord = readFixtureJson(fx, startRel);
  assert.deepEqual(startRecord, {
    ticketId: "Dev-T1",
    sessionLogPath,
    interactionIds: ["int-1", "int-2"],
  });
  assert.deepEqual(Object.keys(startRecord).sort(), [
    "interactionIds",
    "sessionLogPath",
    "ticketId",
  ]);
  for (const value of [
    startRecord.ticketId,
    startRecord.sessionLogPath,
    ...startRecord.interactionIds,
  ]) {
    assert.equal(typeof value, "string");
  }
  const startStat = fs.lstatSync(path.join(fx, startRel));
  assert.ok(startStat.isFile());
  assert.ok(!startStat.isSymbolicLink());
  assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.json`)));
  assert.deepEqual(
    fs.readdirSync(path.join(fx, run)).filter((name) => name.includes(".tmp")),
    [],
  );
  assert.deepEqual(fs.readFileSync(path.join(fx, run, "run.log")), logBytes);
  assert.deepEqual(
    fs.readFileSync(path.join(fx, run, "heartbeat")),
    heartbeatBytes,
  );
  assert.deepEqual(fs.readFileSync(path.join(fx, sessionRel)), sessionBytes);

  if (blockRead) fs.chmodSync(path.join(fx, sessionRel), 0);
  try {
    ok(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1", "int-2", "int-3"]),
      ),
    );
  } finally {
    if (blockRead) fs.chmodSync(path.join(fx, sessionRel), 0o600);
  }
  const completionRel = `${run}/token-usage.json`;
  const completionRecord = readFixtureJson(fx, completionRel);
  assert.deepEqual(completionRecord, {
    ticketId: "Dev-T1",
    sessionLogPath,
    interactionIds: ["int-1", "int-2", "int-3"],
  });
  assert.deepEqual(Object.keys(completionRecord).sort(), [
    "interactionIds",
    "sessionLogPath",
    "ticketId",
  ]);
  const completionStat = fs.lstatSync(path.join(fx, completionRel));
  assert.ok(completionStat.isFile());
  assert.ok(!completionStat.isSymbolicLink());
  assert.deepEqual(fs.readFileSync(path.join(fx, startRel)), startBytes);
  assert.deepEqual(fs.readFileSync(path.join(fx, run, "run.log")), logBytes);
  assert.deepEqual(
    fs.readFileSync(path.join(fx, run, "heartbeat")),
    heartbeatBytes,
  );
  assert.deepEqual(fs.readFileSync(path.join(fx, sessionRel)), sessionBytes);
  assert.deepEqual(
    fs.readdirSync(path.join(fx, run)).filter((name) => name.includes(".tmp")),
    [],
  );

  const plain = manualFixture();
  write(plain.fx, `${plain.run}/heartbeat`, "existing heartbeat\n");
  ok(cli(plain.fx, "manual-event", plain.run, "Existing manual helper event"));
  assert.match(
    fs.readFileSync(path.join(plain.fx, plain.run, "run.log"), "utf8"),
    /Existing manual helper event\n$/,
  );
  assert.ok(
    !fs.existsSync(path.join(plain.fx, `${plain.run}/token-usage.start.json`)),
  );
  assert.ok(!fs.existsSync(path.join(plain.fx, `${plain.run}/token-usage.json`)));
});

test("manual-run-metadata-failures: manual helpers fail closed before writing", () => {
  const sessionRel = "harness/runs/manual-failure-session.jsonl";
  const sessionLogPath = `./${sessionRel}`;
  const setup = () => {
    const { fx, run } = manualFixture();
    write(fx, sessionRel, "not JSONL\n");
    write(fx, `${run}/heartbeat`, "existing heartbeat\n");
    return { fx, run };
  };
  const startOptionCases = [
    [[], /requires --session and at least one --interaction/],
    [["--session", sessionLogPath], /requires at least one --interaction/],
    [["--interaction", "int-1"], /--interaction requires --session/],
    [
      [
        "--session",
        sessionLogPath,
        "--session",
        "./other.jsonl",
        "--interaction",
        "int-1",
      ],
      /duplicate --session/,
    ],
    [
      [
        "--session",
        sessionLogPath,
        "--interaction",
        "int-1",
        "--interaction",
        "int-1",
      ],
      /duplicate --interaction value/,
    ],
    [["--session", "", "--interaction", "int-1"], /missing value for --session/],
    [
      ["--session", sessionLogPath, "--interaction", ""],
      /missing value for --interaction/,
    ],
    [
      [
        "--session",
        sessionLogPath,
        "--interaction",
        "int-1",
        "--bogus",
        "x",
      ],
      /unknown metadata option/,
    ],
    [
      ["--session", sessionLogPath, "--interaction", "int-1", "extra"],
      /unexpected argument/,
    ],
    [["--session"], /missing value for --session/],
    [
      ["--session", "--other", "--interaction", "int-1"],
      /missing value for --session/,
    ],
  ];
  {
    const { fx, run } = setup();
    const before = manualRunSnapshot(fx, run);
    for (const [args, pattern] of startOptionCases) {
      fails(
        cli(fx, "manual-token-usage-start", run, ...args),
        pattern,
      );
      assert.deepEqual(manualRunSnapshot(fx, run), before);
    }
  }
  {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
    );
    const before = manualRunSnapshot(fx, run);
    for (const [args, pattern] of startOptionCases) {
      fails(
        cli(fx, "manual-token-usage-complete", run, ...args),
        pattern,
      );
      assert.deepEqual(manualRunSnapshot(fx, run), before);
    }
  }
  {
    const { fx, run } = setup();
    fs.appendFileSync(path.join(fx, run, "run.log"), "## SPEC CHANGE\n\nNone\n");
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /no final footer/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    const lock = `${JSON.stringify({
      pid: 987654321,
      host: "fixture-host",
      command: "manual-event",
      token: "previous-owner",
      startedAt: "2026-12-03T12:00:00+01:00",
    })}\n`;
    write(fx, `${run}/.lifecycle.lock`, lock);
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /another lifecycle command or a prior stopped command/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    write(fx, `${run}/state.json`, "{}\n");
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /state\.json/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx } = setup();
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        "harness/runs/Dev-T1-20990101-0000",
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /must be a direct, non-symlinked child/,
    );
    const invalidRun = "harness/runs/Dev-T1-invalid";
    write(fx, `${invalidRun}/run.log`, "# Invalid run\n\n");
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        invalidRun,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /invalid manual run folder name/,
    );
    assert.ok(!fs.existsSync(path.join(fx, `${invalidRun}/token-usage.start.json`)));
    assert.ok(!fs.existsSync(path.join(fx, `${invalidRun}/.lifecycle.lock`)));
  }
  for (const [mutate, pattern] of [
    [
      (fx, run) => fs.rmSync(path.join(fx, run, "run.log")),
      /run\.log must be a regular file/,
    ],
    [
      (fx, run) => write(fx, `${run}/run.log`, "# Manual run"),
      /run log must end with a newline/,
    ],
    [
      (fx, run) => {
        fs.rmSync(path.join(fx, run, "heartbeat"));
        fs.mkdirSync(path.join(fx, run, "heartbeat"));
      },
      /heartbeat must be a regular file/,
    ],
    [
      (fx, run) => {
        fs.rmSync(path.join(fx, run, "heartbeat"));
        fs.symlinkSync("run.log", path.join(fx, run, "heartbeat"));
      },
      /heartbeat must be a regular file/,
    ],
    [
      (fx, run) => {
        fs.rmSync(path.join(fx, run, "run.log"));
        fs.symlinkSync("allowances.txt", path.join(fx, run, "run.log"));
      },
      /run\.log must be a regular file/,
    ],
  ]) {
    const { fx, run } = setup();
    mutate(fx, run);
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      pattern,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
    );
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-2"]),
      ),
      /already exists/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    write(fx, `${run}/start-target.json`, "target bytes\n");
    fs.symlinkSync(
      "start-target.json",
      path.join(fx, run, "token-usage.start.json"),
    );
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /symlinks are not allowed/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    fs.mkdirSync(path.join(fx, run, "token-usage.start.json"));
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /already exists/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    const before = manualRunSnapshot(fx, run);
    fs.mkdirSync(path.join(fx, run, ".token-usage.start.json.tmp"));
    fails(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /cannot write token-usage\.start\.json/,
    );
    assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.start.json`)));
    assert.ok(
      !fs.existsSync(path.join(fx, `${run}/.token-usage.start.json.tmp`)),
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /token-usage\.start\.json is required/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  for (const [writeStart, pattern] of [
    [
      (fx, run) => write(fx, `${run}/token-usage.start.json`, "{"),
      /is not valid JSON/,
    ],
    [
      (fx, run) =>
        write(
          fx,
          `${run}/token-usage.start.json`,
          `${JSON.stringify({
            ticketId: "Dev-T1",
            sessionLogPath,
          })}\n`,
        ),
      /must have exactly the keys/,
    ],
    [
      (fx, run) =>
        write(
          fx,
          `${run}/token-usage.start.json`,
          `${JSON.stringify({
            ticketId: "Dev-T2",
            sessionLogPath,
            interactionIds: ["int-1"],
          })}\n`,
        ),
      /ticketId does not match the run ticket Dev-T1/,
    ],
    [
      (fx, run) =>
        fs.mkdirSync(path.join(fx, run, "token-usage.start.json")),
      /must be a regular file/,
    ],
    [
      (fx, run) => {
        write(
          fx,
          `${run}/start-target.json`,
          `${JSON.stringify({
            ticketId: "Dev-T1",
            sessionLogPath,
            interactionIds: ["int-1"],
          })}\n`,
        );
        fs.symlinkSync(
          "start-target.json",
          path.join(fx, run, "token-usage.start.json"),
        );
      },
      /symlinks are not allowed/,
    ],
  ]) {
    const { fx, run } = setup();
    writeStart(fx, run);
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      pattern,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  if (typeof process.getuid === "function" && process.getuid() !== 0) {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
    );
    const startPath = path.join(fx, `${run}/token-usage.start.json`);
    const before = manualRunSnapshot(fx, run);
    fs.chmodSync(startPath, 0);
    try {
      fails(
        cli(
          fx,
          "manual-token-usage-complete",
          run,
          ...usageMetadataArgs(sessionLogPath, ["int-1"]),
        ),
        /cannot read token-usage\.start\.json/,
      );
      assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.json`)));
    } finally {
      fs.chmodSync(startPath, 0o600);
    }
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1", "int-2"]),
      ),
    );
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs("./other-session.jsonl", ["int-1", "int-2"]),
      ),
      /session log path does not match/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
    fails(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /must include start interaction ID: int-2/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
    );
    write(fx, `${run}/token-usage.json`, "sentinel completion\n");
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /already exists/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
    );
    write(fx, `${run}/completion-target.json`, "target bytes\n");
    fs.symlinkSync(
      "completion-target.json",
      path.join(fx, run, "token-usage.json"),
    );
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /symlinks are not allowed/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
    );
    fs.mkdirSync(path.join(fx, run, "token-usage.json"));
    const before = manualRunSnapshot(fx, run);
    fails(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /already exists/,
    );
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
    );
    const before = manualRunSnapshot(fx, run);
    fs.mkdirSync(path.join(fx, run, ".token-usage.json.tmp"));
    fails(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
      /cannot write token-usage\.json/,
    );
    assert.ok(!fs.existsSync(path.join(fx, `${run}/token-usage.json`)));
    assert.ok(!fs.existsSync(path.join(fx, `${run}/.token-usage.json.tmp`)));
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  }
  {
    const { fx, run } = setup();
    ok(
      cli(
        fx,
        "manual-token-usage-start",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1"]),
      ),
    );
    ok(
      cli(
        fx,
        "manual-token-usage-complete",
        run,
        ...usageMetadataArgs(sessionLogPath, ["int-1", "int-2"]),
      ),
    );
    assert.deepEqual(readFixtureJson(fx, `${run}/token-usage.json`), {
      ticketId: "Dev-T1",
      sessionLogPath,
      interactionIds: ["int-1", "int-2"],
    });
  }
});

test("manual-run-record-no-inference: manual helpers record only explicit values", () => {
  const { fx, run } = manualFixture();
  const sessionRel = "harness/runs/Agent-T99-misleading-session.jsonl";
  const sessionLogPath = `./${sessionRel}`;
  write(fx, sessionRel, "misleading prompt content and model names\n");
  const sessionBytes = fs.readFileSync(path.join(fx, sessionRel));
  ok(
    cli(
      fx,
      "manual-token-usage-start",
      run,
      ...usageMetadataArgs(sessionLogPath, [
        "Agent-T99",
        "Dev-T2-interaction",
      ]),
    ),
  );
  ok(
    cli(
      fx,
      "manual-token-usage-complete",
      run,
      ...usageMetadataArgs(sessionLogPath, [
        "Agent-T99",
        "Dev-T2-interaction",
        "int-continuation",
      ]),
    ),
  );
  assert.deepEqual(readFixtureJson(fx, `${run}/token-usage.start.json`), {
    ticketId: "Dev-T1",
    sessionLogPath,
    interactionIds: ["Agent-T99", "Dev-T2-interaction"],
  });
  assert.deepEqual(readFixtureJson(fx, `${run}/token-usage.json`), {
    ticketId: "Dev-T1",
    sessionLogPath,
    interactionIds: [
      "Agent-T99",
      "Dev-T2-interaction",
      "int-continuation",
    ],
  });
  assert.deepEqual(fs.readFileSync(path.join(fx, sessionRel)), sessionBytes);

  const missing = manualFixture();
  const missingSession = "./harness/runs/does-not-exist-session.jsonl";
  ok(
    cli(
      missing.fx,
      "manual-token-usage-start",
      missing.run,
      ...usageMetadataArgs(missingSession, ["int-explicit"]),
    ),
  );
  assert.deepEqual(
    readFixtureJson(missing.fx, `${missing.run}/token-usage.start.json`),
    {
      ticketId: "Dev-T1",
      sessionLogPath: missingSession,
      interactionIds: ["int-explicit"],
    },
  );
});

test("documented-manual-run-record-workflow: public CLI forms record and consume manual metadata", () => {
  const { fx, run } = manualFixture();
  const sessionRel = "harness/runs/manual-documented-session.jsonl";
  const sessionLogPath = `./${sessionRel}`;
  const events = [
    { type: "session.start", id: "s1", data: { version: 1 } },
    {
      type: "assistant.turn_start",
      id: "ts1",
      data: { turnId: 0, interactionId: "int-1" },
    },
    {
      type: "session.usage_record",
      id: "u1",
      parentId: "ts1",
      data: {
        usage: {
          inputTokens: 3,
          outputTokens: 4,
          model: "model-a",
          accounting: {
            sourceSessionId: "src-main",
            usageId: "usage-1",
            sequence: 0,
          },
        },
      },
    },
    {
      type: "assistant.message",
      id: "m1",
      data: { turnId: 0, toolRequests: [], content: "" },
    },
    { type: "assistant.turn_end", id: "te1", data: { turnId: 0 } },
    {
      type: "assistant.turn_start",
      id: "ts2",
      data: { turnId: 1, interactionId: "int-2" },
    },
    {
      type: "session.usage_record",
      id: "u2",
      parentId: "ts2",
      data: {
        usage: {
          inputTokens: 10,
          outputTokens: 5,
          model: "model-a",
          accounting: {
            sourceSessionId: "src-main",
            usageId: "usage-2",
            sequence: 1,
          },
        },
      },
    },
    {
      type: "assistant.message",
      id: "m2",
      data: { turnId: 1, toolRequests: [], content: "" },
    },
    { type: "assistant.turn_end", id: "te2", data: { turnId: 1 } },
  ];
  write(
    fx,
    sessionRel,
    `${events.map((event) => JSON.stringify(event)).join("\n")}\n`,
  );
  write(fx, `${run}/heartbeat`, "existing heartbeat\n");
  const logBytes = fs.readFileSync(path.join(fx, run, "run.log"));
  const heartbeatBytes = fs.readFileSync(path.join(fx, run, "heartbeat"));

  ok(
    cli(
      fx,
      "manual-token-usage-start",
      run,
      "--session",
      sessionLogPath,
      "--interaction",
      "int-1",
    ),
  );
  ok(
    cli(
      fx,
      "manual-token-usage-complete",
      run,
      "--session",
      sessionLogPath,
      "--interaction",
      "int-1",
      "--interaction",
      "int-2",
    ),
  );
  fails(
    cli(
      fx,
      "manual-token-usage-start",
      run,
      "--session",
      sessionLogPath,
      "--interaction",
      "int-1",
    ),
    /already exists/,
  );
  fails(
    cli(fx, "manual-token-usage-complete", run, "--session", sessionLogPath),
    /requires at least one --interaction/,
  );
  assert.deepEqual(fs.readFileSync(path.join(fx, run, "run.log")), logBytes);
  assert.deepEqual(
    fs.readFileSync(path.join(fx, run, "heartbeat")),
    heartbeatBytes,
  );

  const report = tokenUsageCli(fx, "report", "--run", run);
  assert.equal(report.status, 0, report.out);
  const reportJson = JSON.parse(report.stdout);
  assert.equal(reportJson.ticket, "Dev-T1");
  assert.deepEqual(reportJson.interactions, ["int-1", "int-2"]);
  assert.equal(reportJson.requestCount, 2);
  assert.equal(reportJson.totalTokens, 22);

  write(
    fx,
    "token-plan.md",
    `# Plan

### Bugs

| Ticket | Status | Specification | Done on |
| --- | --- | --- | --- |

### Development

| Ticket | Status | Specification | Done on |
| --- | --- | --- | --- |
| [Dev-T1](tickets/Dev-T1.md) | to-do | First |  |

### Features

| Ticket | Status | Specification | Done on |
| --- | --- | --- | --- |

### Optimizations

| Ticket | Status | Specification | Done on |
| --- | --- | --- | --- |

### Agents

| Ticket | Status | Specification | Done on |
| --- | --- | --- | --- |
`,
  );
  const update = tokenUsageCli(
    fx,
    "update-plan",
    "--plan",
    "token-plan.md",
    "--run",
    run,
  );
  assert.equal(update.status, 0, update.out);
  assert.equal(
    update.stdout,
    "OK: Dev-T1 22 tokens (2 requests)\nOK: plan updated: token-plan.md\n",
  );
  const updatedPlan = fs.readFileSync(path.join(fx, "token-plan.md"), "utf8");
  assert.ok(
    updatedPlan.includes(
      "| [Dev-T1](tickets/Dev-T1.md) | to-do | First |  | 22 |",
    ),
  );
  const repeat = tokenUsageCli(
    fx,
    "update-plan",
    "--plan",
    "token-plan.md",
    "--run",
    run,
  );
  assert.equal(repeat.status, 0, repeat.out);
  assert.equal(
    repeat.stdout,
    "OK: Dev-T1 22 tokens (2 requests)\nOK: plan unchanged: token-plan.md\n",
  );
  assert.equal(
    fs.readFileSync(path.join(fx, "token-plan.md"), "utf8"),
    updatedPlan,
  );

  const usageFailure = tokenUsageCli(
    fx,
    "report",
    "--run",
    run,
    "--ticket",
    "Dev-T1",
  );
  assert.equal(usageFailure.status, 2, usageFailure.out);
  assert.match(usageFailure.out, /FAIL: usage:/);
});

function fullPassCommit(fx, run, number, content, verdict = "pass") {
  write(fx, "README.md", content);
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, `Implement pass ${number}`));
  const sha = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-${number}.md`, HANDOFF);
  recordToolPassEvents(fx, run, number, sha, verdict);
  return sha;
}

function multiPassCommitted(passes = 2, { closeout = false } = {}) {
  const fx = fixture({ profile: FULL });
  const run = begin(fx);
  const baseline = state(fx, run).baselineSha;
  const shas = [];
  for (let number = 1; number <= passes; number += 1) {
    shas.push(
      fullPassCommit(
        fx,
        run,
        number,
        `# Pass ${number}\n`,
        number < passes ? "revise" : "pass",
      ),
    );
    write(
      fx,
      `${run}/evaluation-${number}.md`,
      number < passes ? "Revise\n" : "Pass\n",
    );
    if (number < passes) {
      ok(cli(fx, "revise", run, `${run}/evaluation-${number}.md`));
    }
  }
  if (closeout) {
    ok(cli(fx, "closeout", run, approvalFor(fx, run, shas.at(-1))));
  }
  return { fx, run, baseline, shas };
}

test("tool-revision-cycle", () => {
  const fx = fixture({ profile: FULL });
  const run = begin(fx);
  const baseline = state(fx, run).baselineSha;
  const shas = [];
  for (let number = 1; number <= 4; number += 1) {
    shas.push(
      fullPassCommit(
        fx,
        run,
        number,
        `# Pass ${number}\n`,
        number < 4 ? "revise" : "pass",
      ),
    );
    write(
      fx,
      `${run}/evaluation-${number}.md`,
      number < 4 ? "Revise\n" : "Pass\n",
    );
    if (number < 4) {
      ok(cli(fx, "revise", run, `${run}/evaluation-${number}.md`));
    }
  }
  for (let index = 0; index < shas.length; index += 1) {
    const parent = g(fx, "rev-list", "--parents", "-n", "1", shas[index])
      .split(" ")
      .slice(1);
    assert.deepEqual(parent, [index === 0 ? baseline : shas[index - 1]]);
    for (const name of [
      `handoff-${index + 1}.md`,
      `changed-paths-${index + 1}.txt`,
      `evaluation-${index + 1}.md`,
    ]) {
      assert.ok(fs.existsSync(path.join(fx, run, name)), name);
    }
    assert.equal(
      fs.readFileSync(path.join(fx, run, `changed-paths-${index + 1}.txt`), "utf8"),
      "README.md\n",
    );
  }
  const recorded = state(fx, run);
  assert.equal(recorded.currentPass, 4);
  assert.equal(recorded.revisionTally, 3);
  assert.equal(recorded.passes.length, 4);
  recorded.passes.forEach((pass, index) => {
    assert.equal(pass.number, index + 1);
    assert.equal(
      pass.entryHead,
      index === 0 ? baseline : shas[index - 1],
    );
    assert.equal(pass.implementationSha, shas[index]);
    assert.deepEqual(pass.paths, ["README.md"]);
    if (index < 3) {
      assert.equal(pass.verdict, "revise");
      assert.equal(pass.evaluation, `evaluation-${index + 1}.md`);
    }
  });
  const final = shas[3];
  ok(cli(fx, "closeout", run, approvalFor(fx, run, final)));
  const manifest = readFixtureJson(fx, `${run}/closeout-manifest.json`);
  assert.equal(manifest.implementationSha, final);
  const log = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.match(log, /^- Implementor passes: 4$/m);
  assert.match(log, /^- Revise cycles: 3$/m);
  assert.match(log, /^- Evaluator passes: 4$/m);
  ok(cli(fx, "tool-record-check", run));
});

test("tool-revision-cycle-budget", () => {
  const { fx, run, shas } = multiPassCommitted(4);
  const statePath = path.join(fx, run, "state.json");
  const logPath = path.join(fx, run, "run.log");
  const before = {
    state: fs.readFileSync(statePath),
    log: fs.readFileSync(logPath),
    head: g(fx, "rev-parse", "HEAD"),
    ledger: fs.readFileSync(path.join(fx, "harness", "plan.md")),
    artifacts: fs.readdirSync(path.join(fx, run)).sort(),
  };
  write(fx, `${run}/evaluation-4.md`, "Revise\n");
  const afterWrite = fs.readdirSync(path.join(fx, run)).sort();
  fails(
    cli(fx, "revise", run, `${run}/evaluation-4.md`),
    /revision limit reached/,
  );
  assert.ok(fs.readFileSync(statePath).equals(before.state));
  assert.ok(fs.readFileSync(logPath).equals(before.log));
  assert.equal(g(fx, "rev-parse", "HEAD"), before.head);
  assert.ok(
    fs.readFileSync(path.join(fx, "harness", "plan.md")).equals(before.ledger),
  );
  assert.deepEqual(
    fs.readdirSync(path.join(fx, run)).sort().filter((name) => name !== "evaluation-4.md"),
    before.artifacts.filter((name) => name !== "evaluation-4.md"),
  );
  assert.ok(afterWrite.includes("evaluation-4.md"));
  assert.equal(state(fx, run).passes.length, 4);
  assert.equal(state(fx, run).revisionTally, 3);

  const light = fixture();
  const lightRun = begin(light);
  write(light, "README.md", "# Light\n");
  ok(cli(light, "check", lightRun));
  ok(cli(light, "commit", lightRun, "Edit README"));
  write(light, `${lightRun}/handoff-1.md`, HANDOFF);
  write(light, `${lightRun}/evaluation-1.md`, "Revise\n");
  fails(
    cli(light, "revise", lightRun, `${lightRun}/evaluation-1.md`),
    /full-lane/,
  );
  const lightState = state(light, lightRun);
  assert.equal(lightState.currentPass, 1);
  assert.equal(lightState.revisionTally, 0);
  assert.equal(lightState.passes.length, 1);
});

test("tool-revision-cycle-path-scope", () => {
  const { fx, run, baseline } = multiPassCommitted(1);
  ok(cli(fx, "revise", run, `${run}/evaluation-1.md`));
  const passOne = state(fx, run).passes[0].implementationSha;
  write(fx, "backend/build.gradle", "// outside profile\n");
  fails(cli(fx, "check", run), /outside the profile paths: backend\/build\.gradle/);
  assert.equal(state(fx, run).passes.length, 1);
  assert.equal(g(fx, "rev-parse", "HEAD"), passOne);
  g(fx, "checkout", "--", "backend/build.gradle");

  const readmePath = path.join(fx, "README.md");
  const readmeBytes = fs.readFileSync(readmePath);
  fs.rmSync(readmePath);
  fs.symlinkSync("backend/build.gradle", readmePath);
  fails(cli(fx, "check", run), /symlink|regular/);
  fs.rmSync(readmePath);
  fs.writeFileSync(readmePath, readmeBytes);
  assert.equal(state(fx, run).passes.length, 1);

  const statePath = path.join(fx, run, "state.json");
  const goodState = fs.readFileSync(statePath);
  const tampered = JSON.parse(goodState.toString("utf8"));
  tampered.passes[0].entryHead = "0".repeat(40);
  write(fx, `${run}/state.json`, JSON.stringify(tampered, null, 2));
  fails(cli(fx, "check", run), /entry HEAD does not match|unexpected parent/);
  assert.equal(g(fx, "rev-parse", "HEAD"), passOne);
  fs.writeFileSync(statePath, goodState);

  const hideFx = fixture({ profile: FULL });
  const hideRun = begin(hideFx);
  const originalReadme = fs.readFileSync(path.join(hideFx, "README.md"), "utf8");
  fullPassCommit(hideFx, hideRun, 1, "# Pass 1\n", "revise");
  write(hideFx, `${hideRun}/evaluation-1.md`, "Revise\n");
  ok(cli(hideFx, "revise", hideRun, `${hideRun}/evaluation-1.md`));
  write(hideFx, "README.md", originalReadme);
  write(hideFx, "backend/build.gradle", "// out of profile\n");
  fails(
    cli(hideFx, "check", hideRun),
    /outside the profile paths: backend\/build\.gradle/,
  );
  assert.equal(state(hideFx, hideRun).passes.length, 1);

  const boundaryFx = fixture({
    profile: { ...FULL, paths: ["README.md", "backend/SPEC.md"] },
  });
  const boundaryRun = begin(boundaryFx);
  const boundaryBaseline = state(boundaryFx, boundaryRun).baselineSha;
  write(boundaryFx, "README.md", "# Pass 1\n");
  ok(cli(boundaryFx, "check", boundaryRun));
  ok(cli(boundaryFx, "commit", boundaryRun, "Pass 1"));
  write(boundaryFx, `${boundaryRun}/handoff-1.md`, HANDOFF);
  write(boundaryFx, `${boundaryRun}/evaluation-1.md`, "Revise\n");
  ok(cli(boundaryFx, "revise", boundaryRun, `${boundaryRun}/evaluation-1.md`));
  write(boundaryFx, "backend/SPEC.md", "# Spec\n");
  ok(cli(boundaryFx, "check", boundaryRun));
  ok(cli(boundaryFx, "commit", boundaryRun, "Pass 2"));
  const boundaryShas = state(boundaryFx, boundaryRun).passes.map(
    (pass) => pass.implementationSha,
  );
  assert.equal(
    fs.readFileSync(
      path.join(boundaryFx, `${boundaryRun}/changed-paths-2.txt`),
      "utf8",
    ),
    "backend/SPEC.md\n",
  );
  assert.deepEqual(
    g(boundaryFx, "diff", "--name-only", "--no-renames", boundaryShas[0], boundaryShas[1])
      .split("\n")
      .filter(Boolean),
    ["backend/SPEC.md"],
  );
  assert.deepEqual(
    g(
      boundaryFx,
      "diff",
      "--name-only",
      "--no-renames",
      boundaryBaseline,
      boundaryShas[1],
    )
      .split("\n")
      .filter(Boolean)
      .sort(),
    ["README.md", "backend/SPEC.md"],
  );

  const gateOverride = `class CommitScope {
    public static void main(String[] args) throws Exception {
      if (java.nio.file.Files.exists(java.nio.file.Path.of("harness/runs/gate-deny"))) {
        System.err.println(args.length > 1
            ? "FAIL: unsupported ticket-declared allowance: README.md"
            : "FAIL: out-of-scope path: README.md");
        System.exit(1);
      }
      System.out.println("OK: commit scope clean");
    }
  }
`;
  const gateFx = fixture({
    profile: FULL,
    gateOverrides: { "commit-scope": gateOverride },
  });
  const gateRun = begin(gateFx);
  write(gateFx, "README.md", "# Pass 1\n");
  ok(cli(gateFx, "check", gateRun));
  ok(cli(gateFx, "commit", gateRun, "Pass 1"));
  write(gateFx, `${gateRun}/handoff-1.md`, HANDOFF);
  write(gateFx, `${gateRun}/evaluation-1.md`, "Revise\n");
  ok(cli(gateFx, "revise", gateRun, `${gateRun}/evaluation-1.md`));
  const gatePassOne = state(gateFx, gateRun).passes[0].implementationSha;
  write(gateFx, "harness/runs/gate-deny", "");
  write(gateFx, "README.md", "# Pass 2\n");
  fails(
    cli(gateFx, "check", gateRun),
    /commit-scope gate:.*unsupported ticket-declared allowance/,
  );
  assert.equal(state(gateFx, gateRun).passes.length, 1);
  assert.equal(g(gateFx, "rev-parse", "HEAD"), gatePassOne);

  const stagedFx = fixture({
    profile: { ...FULL, paths: ["README.md", "backend/build.gradle"] },
  });
  const stagedRun = begin(stagedFx);
  const stagedOne = fullPassCommit(
    stagedFx,
    stagedRun,
    1,
    "# Pass 1\n",
    "revise",
  );
  write(stagedFx, `${stagedRun}/evaluation-1.md`, "Revise\n");
  ok(cli(stagedFx, "revise", stagedRun, `${stagedRun}/evaluation-1.md`));
  write(stagedFx, "README.md", "# Pass 2\n");
  ok(cli(stagedFx, "check", stagedRun));
  write(stagedFx, "backend/build.gradle", "// staged extra\n");
  g(stagedFx, "add", "backend/build.gradle");
  fails(
    cli(stagedFx, "commit", stagedRun, "Pass 2"),
    /changed since the last successful check|differs from the checked set|staged/,
  );
  assert.equal(g(stagedFx, "rev-parse", "HEAD"), stagedOne);
  g(stagedFx, "reset", "-q", "backend/build.gradle");
  g(stagedFx, "checkout", "--", "backend/build.gradle");

  g(fx, "commit", "--allow-empty", "-q", "-m", "Intervening commit");
  fails(cli(fx, "check", run), /entry HEAD/);
  const intervening = g(fx, "rev-parse", "HEAD");
  assert.notEqual(intervening, baseline);
  assert.equal(state(fx, run).passes.length, 1);
});

test("tool-revision-cycle-binding", () => {
  const { fx, run, shas } = multiPassCommitted(2);
  write(fx, "README.md", "# Drift\n");
  fails(cli(fx, "check", run), /implementation drift/);
  g(fx, "checkout", "--", "README.md");
  ok(cli(fx, "check", run));
  const finalSha = shas.at(-1);
  const approval = approvalFor(fx, run, finalSha);
  const statePath = path.join(fx, run, "state.json");
  const originalState = fs.readFileSync(statePath);
  const tamperCloseout = (mutate, pattern) => {
    const st = JSON.parse(originalState.toString("utf8"));
    mutate(st);
    write(fx, `${run}/state.json`, JSON.stringify(st, null, 2));
    fails(cli(fx, "closeout", run, approval), pattern);
    fs.writeFileSync(statePath, originalState);
  };
  tamperCloseout((st) => {
    st.check.ticketHash = "0".repeat(64);
  }, /active ticket hash/);
  tamperCloseout((st) => {
    st.check.implementationSha = shas[0];
  }, /implementation commit/);
  tamperCloseout((st) => {
    st.check.head = shas[0];
  }, /current HEAD/);
  write(
    fx,
    `${run}/approval.json`,
    JSON.stringify({
      ticket: "Dev-T1",
      ticketHash: state(fx, run).ticketHash,
      sha: shas[0],
      verdict: "pass",
      reviewer: "evaluator",
    }),
  );
  fails(cli(fx, "closeout", run, `${run}/approval.json`), /approval must be exactly/);
  const finalApproval = approvalFor(fx, run, finalSha);
  ok(cli(fx, "closeout", run, finalApproval));

  const { fx: freshFx, run: freshRun, baseline: freshBaseline, shas: freshShas } =
    multiPassCommitted(1);
  ok(cli(freshFx, "revise", freshRun, `${freshRun}/evaluation-1.md`));
  assert.equal(state(freshFx, freshRun).check, null);
  write(freshFx, "README.md", "# Pass 2\n");
  fails(cli(freshFx, "commit", freshRun, "Without check"), /successfully checked/);
  ok(cli(freshFx, "check", freshRun));
  const freshStatePath = path.join(freshFx, freshRun, "state.json");
  const checkedState = fs.readFileSync(freshStatePath);
  const tamperFresh = (mutate, pattern) => {
    const st = JSON.parse(checkedState.toString("utf8"));
    mutate(st);
    write(freshFx, `${freshRun}/state.json`, JSON.stringify(st, null, 2));
    fails(cli(freshFx, "commit", freshRun, "Tampered check"), pattern);
    fs.writeFileSync(freshStatePath, checkedState);
  };
  tamperFresh((st) => {
    st.check.passNumber = 1;
  }, /not bound to the current pass/);
  tamperFresh((st) => {
    st.check.entryHead = freshBaseline;
  }, /not bound to the current pass/);
  tamperFresh((st) => {
    st.check.ticketHash = "0".repeat(64);
  }, /changed since the last successful check/);
  ok(cli(freshFx, "commit", freshRun, "Pass 2"));

  const committedChain = fs.readFileSync(freshStatePath);
  const tamperChain = (mutate, pattern) => {
    const st = JSON.parse(committedChain.toString("utf8"));
    mutate(st);
    write(freshFx, `${freshRun}/state.json`, JSON.stringify(st, null, 2));
    fails(cli(freshFx, "tool-record-check", freshRun), pattern);
    fs.writeFileSync(freshStatePath, committedChain);
  };
  tamperChain((st) => {
    st.passes[1].number = 3;
  }, /skipped or duplicate pass numbers/);
  tamperChain((st) => {
    st.passes[1].entryHead = st.baselineSha;
  }, /entry HEAD does not match|unexpected parent/);

  const haRunId = path.basename(freshRun);
  const finalImplementation = state(freshFx, freshRun).implementation.sha;
  write(
    freshFx,
    `${freshRun}/human-acceptance.md`,
    explicitAcceptanceRecord({ runId: haRunId, implementation: finalImplementation }),
  );
  ok(cli(freshFx, "human-acceptance-sha-check", freshRun, "human-acceptance.md"));
  write(
    freshFx,
    `${freshRun}/human-acceptance-2.md`,
    explicitAcceptanceRecord({ runId: haRunId, implementation: freshShas[0] }),
  );
  const staleAcceptance = cli(
    freshFx,
    "human-acceptance-sha-check",
    freshRun,
    "human-acceptance-2.md",
  );
  fails(
    staleAcceptance,
    /stale or different from the current implementation/,
  );
  assert.ok(staleAcceptance.out.includes(freshShas[0]));

  const topicFx = fixture({ profile: TOPIC_MARKER_PROFILE });
  const topicRun = begin(topicFx);
  const marker = path.join(topicFx, TOPIC_PROFILE_MARKER);
  const topicShas = [];
  for (let number = 1; number <= 2; number += 1) {
    topicShas.push(
      fullPassCommit(
        topicFx,
        topicRun,
        number,
        `# Topic pass ${number}\n`,
        number === 1 ? "revise" : "pass",
      ),
    );
    if (number === 1) {
      write(topicFx, `${topicRun}/evaluation-1.md`, "Revise\n");
      ok(cli(topicFx, "revise", topicRun, `${topicRun}/evaluation-1.md`));
    }
  }
  write(topicFx, `${topicRun}/evaluation-2.md`, "Pass\n");
  const topicApproval = approvalFor(topicFx, topicRun, topicShas[1]);
  fs.rmSync(marker, { force: true });
  write(topicFx, "learnings/multi-pass-topic.md", "# Multi-pass topic\n");
  ok(cli(topicFx, "check-topics", topicRun));
  assert.ok(!fs.existsSync(marker));
  assert.equal(state(topicFx, topicRun).check.implementationSha, topicShas[1]);
  ok(cli(topicFx, "closeout", topicRun, topicApproval));

  const amendFx = fixture({ profile: FULL, ticket: amendmentTicketText() });
  const amendRun = begin(amendFx);
  const amendShas = [];
  for (let number = 1; number <= 2; number += 1) {
    amendShas.push(
      fullPassCommit(
        amendFx,
        amendRun,
        number,
        `# Amend pass ${number}\n`,
        number === 1 ? "revise" : "pass",
      ),
    );
    if (number === 1) {
      write(amendFx, `${amendRun}/evaluation-1.md`, "Revise\n");
      ok(cli(amendFx, "revise", amendRun, `${amendRun}/evaluation-1.md`));
    }
  }
  write(amendFx, `${amendRun}/evaluation-2.md`, "Pass\n");
  const amendStatePath = path.join(amendFx, amendRun, "state.json");
  const amendState = fs.readFileSync(amendStatePath);
  const broken = JSON.parse(amendState.toString("utf8"));
  broken.passes[0].entryHead = "0".repeat(40);
  write(amendFx, `${amendRun}/state.json`, JSON.stringify(broken, null, 2));
  fails(
    cli(amendFx, "amend", amendRun, amendShas[1], "human-acceptance.md"),
    /entry HEAD|parent|pass/,
  );
  fs.writeFileSync(amendStatePath, amendState);
  const priorHash = state(amendFx, amendRun).ticketHash;
  const newTicketText = amendmentTicketText({
    requirements: "Amended multi-pass requirement.",
  });
  const amendment = registerAmendment(amendFx, amendRun, {
    newTicketText,
    priorHash,
    implementation: amendShas[1],
  });
  assert.equal(state(amendFx, amendRun).check, null);
  assert.equal(state(amendFx, amendRun).passes.length, 2);
  ok(cli(amendFx, "check", amendRun));
  const amendedApproval = approvalFor(amendFx, amendRun, amendShas[1], {
    ticketHash: amendment.proposedHash,
  });
  ok(cli(amendFx, "closeout", amendRun, amendedApproval));

  const betweenFx = fixture({ profile: FULL, ticket: amendmentTicketText() });
  const betweenRun = begin(betweenFx);
  fullPassCommit(betweenFx, betweenRun, 1, "# Between pass 1\n", "revise");
  write(betweenFx, `${betweenRun}/evaluation-1.md`, "Revise\n");
  ok(cli(betweenFx, "revise", betweenRun, `${betweenRun}/evaluation-1.md`));
  const recordedPasses = JSON.parse(
    JSON.stringify(state(betweenFx, betweenRun).passes),
  );
  write(
    betweenFx,
    "harness/tickets/Dev-T1.md",
    amendmentTicketText({ requirements: "Intervening amendment." }),
  );
  g(betweenFx, "add", "--", "harness/tickets/Dev-T1.md");
  g(betweenFx, "commit", "-q", "-m", "Intervening ticket amendment", "-m", TRAILER);
  write(betweenFx, "README.md", "# Between pass 2\n");
  fails(
    cli(betweenFx, "check", betweenRun),
    /entry HEAD|ticket specification changed|unexpected/,
  );
  assert.deepEqual(state(betweenFx, betweenRun).passes, recordedPasses);
  assert.equal(state(betweenFx, betweenRun).revisionTally, 1);
  const manual = manualFixture();
  ok(
    cli(
      manual.fx,
      "manual-event",
      manual.run,
      "Owner-authorized manual recovery continues",
    ),
  );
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

test("tool-revision-cycle-record-check", () => {
  const { fx, run, shas } = multiPassCommitted(2);
  ok(cli(fx, "tool-record-check", run));
  const logPath = path.join(fx, run, "run.log");
  const statePath = path.join(fx, run, "state.json");
  const originalLog = fs.readFileSync(logPath, "utf8");
  const originalState = fs.readFileSync(statePath);
  write(
    fx,
    `${run}/run.log`,
    originalLog
      .split("\n")
      .filter((line) => !line.includes(`implementation committed ${shas[0]}`))
      .join("\n"),
  );
  fails(cli(fx, "tool-record-check", run), /implementation SHA/);
  write(fx, `${run}/run.log`, originalLog);

  const changedState = JSON.parse(originalState.toString("utf8"));
  changedState.check.implementationSha = shas[0];
  write(fx, `${run}/state.json`, JSON.stringify(changedState, null, 2));
  fails(cli(fx, "tool-record-check", run), /final implementation commit/);
  write(fx, `${run}/state.json`, originalState);

  const legacyState = JSON.parse(originalState.toString("utf8"));
  delete legacyState.passes;
  write(fx, `${run}/state.json`, JSON.stringify(legacyState, null, 2));
  fails(cli(fx, "tool-record-check", run), /missing recorded passes/);
  write(fx, `${run}/state.json`, originalState);

  const malformed = (mutate, pattern) => {
    const st = JSON.parse(originalState.toString("utf8"));
    mutate(st);
    write(fx, `${run}/state.json`, JSON.stringify(st, null, 2));
    fails(cli(fx, "tool-record-check", run), pattern);
    write(fx, `${run}/state.json`, originalState);
  };
  malformed((st) => {
    st.passes[1].number = 3;
  }, /skipped or duplicate pass numbers/);
  malformed((st) => {
    st.passes[1].entryHead = st.baselineSha;
  }, /entry HEAD does not match|unexpected parent/);
  malformed((st) => {
    st.passes[0].paths = ["backend/build.gradle"];
  }, /paths differ from the implementation commit/);
  malformed((st) => {
    st.status = "merged";
  }, /matching done outcome/);

  write(fx, `${run}/run.log`, `${originalLog}\nOutcome: done\n`);
  fails(cli(fx, "tool-record-check", run), /outcome conflicts|completed run requires/);
  write(fx, `${run}/run.log`, originalLog);

  approvalFor(fx, run, shas[1]);
  ok(cli(fx, "tool-record-check", run));
  write(fx, `${run}/approval.json`, JSON.stringify({
    ticket: "Dev-T1",
    ticketHash: state(fx, run).ticketHash,
    sha: shas[0],
    verdict: "pass",
    reviewer: "evaluator",
  }));
  fails(cli(fx, "tool-record-check", run), /approval conflicts/);
  write(fx, `${run}/approval.json`, JSON.stringify({
    ticket: "Dev-T1",
    ticketHash: state(fx, run).ticketHash,
    sha: shas[1],
    verdict: "pass",
    reviewer: "evaluator",
  }));

  write(
    fx,
    `${run}/run.log`,
    `${originalLog}\n## Metrics\n\n- Implementor passes: 1\n- Revise cycles: 0\n- Evaluator passes: 1\n`,
  );
  fails(cli(fx, "tool-record-check", run), /metrics conflict/);
  write(fx, `${run}/run.log`, originalLog);

  const failedState = JSON.parse(originalState.toString("utf8"));
  failedState.outcome = "failed";
  write(fx, `${run}/state.json`, JSON.stringify(failedState, null, 2));
  fails(cli(fx, "tool-record-check", run), /outcome conflicts/);
  write(fx, `${run}/state.json`, originalState);

  write(
    fx,
    `${run}/run.log`,
    originalLog.replace(/^- /m, "* "),
  );
  fails(cli(fx, "tool-record-check", run), /single Markdown bullet/);
});

test("tool-revision-cycle-preserves-existing-paths", () => {
  const { fx, run, implementation } = committedFullRun();
  ok(cli(fx, "closeout", run, approvalFor(fx, run, implementation)));
  const log = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.match(log, /^- Implementor passes: 1$/m);
  assert.match(log, /^- Revise cycles: 0$/m);
  assert.match(log, /^- Evaluator passes: 1$/m);
  ok(cli(fx, "tool-record-check", run));

  const legacyFx = fixture({ profile: FULL });
  const legacyRun = begin(legacyFx);
  const legacyState = state(legacyFx, legacyRun);
  delete legacyState.currentPass;
  delete legacyState.revisionTally;
  delete legacyState.passes;
  write(
    legacyFx,
    `${legacyRun}/state.json`,
    JSON.stringify(legacyState, null, 2),
  );
  fullPassCommit(legacyFx, legacyRun, 1, "# Initial pass\n");
  assert.equal(state(legacyFx, legacyRun).passes.length, 1);
  assert.equal(state(legacyFx, legacyRun).revisionTally, 0);

  const lightFx = fixture();
  const lightRun = begin(lightFx);
  write(lightFx, "README.md", "# Light\n");
  ok(cli(lightFx, "check", lightRun));
  ok(cli(lightFx, "commit", lightRun, "Edit README"));
  write(lightFx, `${lightRun}/evaluation-1.md`, "Revise\n");
  fails(
    cli(lightFx, "revise", lightRun, `${lightRun}/evaluation-1.md`),
    /only to tool-managed full-lane runs/,
  );
  assert.equal(state(lightFx, lightRun).passes.length, 1);

  const { fx: stopFx, run: stopRun } = multiPassCommitted(4);
  const stopStatePath = path.join(stopFx, stopRun, "state.json");
  const stopLogPath = path.join(stopFx, stopRun, "run.log");
  const stopState = fs.readFileSync(stopStatePath);
  const stopLog = fs.readFileSync(stopLogPath);
  const stopHead = g(stopFx, "rev-parse", "HEAD");
  write(stopFx, `${stopRun}/evaluation-4.md`, "Revise\n");
  fails(
    cli(stopFx, "revise", stopRun, `${stopRun}/evaluation-4.md`),
    /revision limit reached/,
  );
  assert.ok(fs.readFileSync(stopStatePath).equals(stopState));
  assert.ok(fs.readFileSync(stopLogPath).equals(stopLog));
  assert.equal(g(stopFx, "rev-parse", "HEAD"), stopHead);
  const manual = manualFixture();
  ok(
    cli(
      manual.fx,
      "manual-event",
      manual.run,
      "Owner-authorized manual recovery continues",
    ),
  );
});
