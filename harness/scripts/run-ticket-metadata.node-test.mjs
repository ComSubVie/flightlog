// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { test } from "node:test";
import { FULL, HANDOFF, sh, g, cli, write, fixture, begin, state, ok, fails, manualFixture, recordToolPassEvents, committedFullRun, approvalFor, usageMetadataArgs, startWithMetadata, readFixtureJson, SYNTHETIC_SESSION_REL, writeSyntheticSession, recordedCommittedRun, assertNoCloseout, sha256Hex, amendmentTicketText, approvingRecord, commitTicketAmendment, assertNoCloseoutArtifacts, manualRunSnapshot, tokenUsageCli, fullPassCommit, multiPassCommitted } from "./run-ticket-test-helpers.mjs";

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
    /approval must be exactly.*differing fields: ticketHash \(expected "[0-9a-f]+", received "[0-9a-f]+"\)/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);

  const wrongHashApproval = approvalFor(fx, run, implementation, {
    ticketHash: "f".repeat(64),
  });
  fails(
    cli(fx, "closeout", run, wrongHashApproval),
    /approval must be exactly.*differing fields: ticketHash \(expected "[0-9a-f]+", received "f{64}"\)/,
  );
  assertNoCloseoutArtifacts(fx, run, amendmentCommit);

  const baseline = state(fx, run).baselineSha;
  const wrongImplementationApproval = approvalFor(fx, run, baseline, {
    ticketHash: proposedHash,
  });
  fails(
    cli(fx, "closeout", run, wrongImplementationApproval),
    /approval must be exactly.*differing fields: sha \(expected "[0-9a-f]+", received "[0-9a-f]+"\)/,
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
