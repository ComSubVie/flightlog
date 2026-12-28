// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { test } from "node:test";
import { TRAILER, FULL, HANDOFF, sh, g, cli, write, ticketText, fixture, begin, state, ok, fails, recordToolPassEvents, committedFullRun, approvalFor, sha256Hex, amendmentTicketText, approvingRecord, commitTicketAmendment, registerAmendment, captureRunEvidence, captureProtectedState, offBranchTicketCommit } from "./run-ticket-test-helpers.mjs";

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
    /approval must be exactly.*differing fields: sha \(expected "[0-9a-f]+", received "abc"\)/,
  );
  fails(
    cli(
      fx,
      "closeout",
      run,
      approve("a2.json", { ...good, verdict: "revise" }),
    ),
    /approval must be exactly.*differing fields: verdict \(expected "pass", received "revise"\)/,
  );
  fails(
    cli(fx, "closeout", run, approve("a3.json", { ...good, extra: 1 })),
    /approval must be exactly.*unexpected keys: extra/,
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
