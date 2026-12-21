// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { test } from "node:test";
import { TRAILER, FULL, g, cli, write, fixture, begin, state, ok, fails, committedFullRun, approvalFor, sha256Hex, amendmentTicketText, approvingRecord, commitTicketAmendment, captureRunEvidence, assertNoCloseoutArtifacts } from "./run-ticket-test-helpers.mjs";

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
