// Shared helpers for the split runner test files.
import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import crypto from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { after } from "node:test";
import { fileURLToPath } from "node:url";

export const REAL = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  "..",
  "..",
);

export const SCRIPT = path.join(REAL, "harness", "scripts", "run-ticket.mjs");

export const BASE = fs.mkdtempSync(
  path.join(os.tmpdir(), "flightlog-run-ticket-test-"),
);

export const TRAILER =
  "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>";

export const LIGHT = {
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

export const FULL = {
  lane: "full",
  changeClass: "standard",
  paths: ["README.md"],
  checks: [],
};

export const TOPIC_PROFILE_MARKER = "harness/runs/profile-command-ran";

export const TOPIC_MARKER_PROFILE = {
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

export const HANDOFF = `# Handoff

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

export const env = Object.fromEntries(
  Object.entries(process.env).filter(([k]) => !k.startsWith("GIT_")),
);

after(() => fs.rmSync(BASE, { recursive: true, force: true }));

export function sh(cwd, command, args) {
  const result = spawnSync(command, args, { cwd, encoding: "utf8", env });
  return {
    status: result.status,
    out: (result.stdout ?? "") + (result.stderr ?? ""),
    stdout: result.stdout ?? "",
  };
}

export function g(fx, ...args) {
  const result = sh(fx, "git", args);
  assert.equal(result.status, 0, `git ${args.join(" ")}: ${result.out}`);
  return result.stdout.trim();
}

export const cli = (fx, ...args) => sh(fx, "node", [SCRIPT, ...args]);

export const write = (fx, rel, content, mode) => {
  fs.mkdirSync(path.dirname(path.join(fx, rel)), { recursive: true });
  fs.writeFileSync(path.join(fx, rel), content, { mode });
};

export const ticketText = (id, title, profile, extra = "") =>
  `# ${id}. ${title}\n\n${extra}${
    profile === undefined
      ? ""
      : `## Execution profile\n\n\`\`\`json\n${typeof profile === "string" ? profile : JSON.stringify(profile, null, 2)}\n\`\`\`\n\n`
  }## Notes\n\nNone.\n`;

export function fixture({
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

export function begin(fx, id = "Dev-T1") {
  const result = cli(fx, "start", id);
  assert.equal(result.status, 0, result.out);
  return /^run: (.+)$/m.exec(result.stdout)[1];
}

export const state = (fx, run) =>
  JSON.parse(fs.readFileSync(path.join(fx, run, "state.json"), "utf8"));

export const ok = (result) => assert.equal(result.status, 0, result.out);

export const fails = (result, pattern) => {
  assert.notEqual(result.status, 0, result.out);
  assert.match(result.out, pattern);
};

export function manualFixture({ plan } = {}) {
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

export function assertValidRunTimestamp(timestamp) {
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

export function toolEventStamp() {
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

export function recordToolPassEvents(fx, run, number, sha, verdict = "pass") {
  const handoff = `${run}/handoff-${number}.md`;
  const evaluation = `${run}/evaluation-${number}.md`;
  const logPath = path.join(fx, `${run}/run.log`);
  const current = fs.readFileSync(logPath, "utf8");
  const commitPattern = new RegExp(
    `^- (\\S+) implementation committed ${sha}\\b[^\\n]*$`,
    "m",
  );
  const commitMatch = commitPattern.exec(current);
  assert.ok(commitMatch, `run log lacks the implementation commit for ${sha}`);
  const dispatchLine = `- ${commitMatch[1]} Implementor dispatched pass ${number}; ticket harness/tickets/Dev-T1.md; handoff ${handoff}`;
  const withDispatch = current.replace(commitPattern, `${dispatchLine}\n$&`);
  const lines = [
    `- ${toolEventStamp()} Implementor returned pass ${number} commit ${sha}; handoff ${handoff}`,
    `- ${toolEventStamp()} handoff-completeness gate pass ${number}: java harness/gates/handoff-complete.java ${handoff}; exit 0; OK: handoff note complete`,
    `- ${toolEventStamp()} commit-scope gate pass ${number}: java harness/gates/commit-scope.java ${run}/changed-paths-${number}.txt ${run}/allowances.txt; exit 0; OK: commit scope clean`,
    `- ${toolEventStamp()} Evaluator dispatched pass ${number}; revision tally ${number - 1}/3; artifact ${evaluation}`,
    `- ${toolEventStamp()} Evaluator verdict ${verdict} pass ${number}; artifact ${evaluation}`,
  ];
  fs.writeFileSync(logPath, `${withDispatch}${lines.join("\n")}\n`);
}

export function committedFullRun({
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

export function approvalFor(fx, run, implementation, fields = {}) {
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

export function humanAcceptanceRecord(previous = "none") {
  return `# Human verification, decisions and acceptance — Dev-T1

## Run and implementation

- Canonical ticket ID: Dev-T1

## Part D — Human disposition

- **Decisions given, continue.**

## Continuation

- Prior human-acceptance record path (or none): ${previous}
`;
}

export const usageMetadataArgs = (sessionLogPath, interactionIds) => [
  "--session",
  sessionLogPath,
  ...interactionIds.flatMap((id) => ["--interaction", id]),
];

export function startWithMetadata(fx, id, sessionLogPath, interactionIds) {
  const result = cli(
    fx,
    "start",
    id,
    ...usageMetadataArgs(sessionLogPath, interactionIds),
  );
  assert.equal(result.status, 0, result.out);
  return /^run: (.+)$/m.exec(result.stdout)[1];
}

export const readFixtureJson = (fx, rel) =>
  JSON.parse(fs.readFileSync(path.join(fx, rel), "utf8"));

export const SYNTHETIC_SESSION_REL = "harness/runs/synthetic-session.jsonl";

export const writeSyntheticSession = (fx, rel = SYNTHETIC_SESSION_REL) => {
  write(fx, rel, "this is not a JSONL session log\n");
  return `./${rel}`;
};

export function recordedCommittedRun({ profile = LIGHT } = {}) {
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

export function assertNoCloseout(fx, run, implementation) {
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  assert.equal(state(fx, run).outcome, undefined);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
}

export function finalizedManualRecord(fx, run) {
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

export function mergedManualFixture({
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

export const GATE = "harness/gates/commit-scope.java";

export const EXT_A = "tools/fixture-extension-a.txt";

export const EXT_B = "tools/fixture-extension-b.txt";

export const EXT_HEADING = "### Ticket-assigned gate extensions";

export const extList = (entries, heading = EXT_HEADING) =>
  `${heading}\n\n${entries.map((e) => `- \`${e}\``).join("\n")}\n\n`;

export const extProfile = (paths = [GATE, EXT_A, EXT_B]) => ({
  lane: "full",
  changeClass: "standard",
  paths,
  checks: [],
});

export function extFixture(extra, profile = extProfile()) {
  return fixture({ ticket: ticketText("Dev-T1", "First", profile, extra) });
}

export function assertStartRejected(fx, pattern) {
  const plan = fs.readFileSync(path.join(fx, "harness/plan.md"));
  fails(cli(fx, "start", "Dev-T1"), pattern);
  assert.equal(g(fx, "branch", "--show-current"), "main");
  assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  const runs = path.join(fx, "harness", "runs");
  assert.deepEqual(fs.existsSync(runs) ? fs.readdirSync(runs) : [], []);
  assert.ok(plan.equals(fs.readFileSync(path.join(fx, "harness/plan.md"))));
  assert.equal(g(fx, "status", "--porcelain", "--untracked-files=all"), "");
}

export const extendGate = (source, entries) => {
  const anchor = "DECLARABLE_PATHS = Set.of(\n";
  assert.ok(source.includes(anchor));
  return source.replace(
    anchor,
    `${anchor}${entries.map((e) => `        "${e}",\n`).join("")}`,
  );
};

export function sha256Hex(value) {
  return crypto.createHash("sha256").update(value).digest("hex");
}

export function amendmentTicketText({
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

export function humanRecordText({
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

export function approvingRecord({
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

export function explicitAcceptanceRecord({ runId, ticketId = "Dev-T1", implementation, priorRecord = "none", ...rest }) {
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

export function commitTicketAmendment(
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

export function registerAmendment(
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

export function captureRunEvidence(fx, run) {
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

export function captureProtectedState(fx, run) {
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

export function assertNoCloseoutArtifacts(fx, run, head) {
  assert.equal(g(fx, "rev-parse", "HEAD"), head);
  assert.equal(state(fx, run).outcome, undefined);
  assert.equal(state(fx, run).closeout, undefined);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
}

export function gitWithInput(fx, args, input = "", extraEnv = {}) {
  const result = spawnSync("git", args, {
    cwd: fx,
    encoding: "utf8",
    env: { ...env, ...extraEnv },
    input,
  });
  assert.equal(result.status, 0, `git ${args.join(" ")}: ${result.stderr}`);
  return result.stdout.trim();
}

export function offBranchTicketCommit(fx, newTicketText, parent) {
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

export function manualRunSnapshot(fx, run) {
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

export const tokenUsageScript = path.join(
  REAL,
  "harness",
  "scripts",
  "token-usage.mjs",
);

export const tokenUsageCli = (fx, ...args) => sh(fx, "node", [tokenUsageScript, ...args]);

export function fullPassCommit(fx, run, number, content, verdict = "pass") {
  write(fx, "README.md", content);
  ok(cli(fx, "check", run));
  ok(cli(fx, "commit", run, `Implement pass ${number}`));
  const sha = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-${number}.md`, HANDOFF);
  recordToolPassEvents(fx, run, number, sha, verdict);
  return sha;
}

export function multiPassCommitted(passes = 2, { closeout = false } = {}) {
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
