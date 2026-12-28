// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { test } from "node:test";
import { FULL, TOPIC_PROFILE_MARKER, TOPIC_MARKER_PROFILE, sh, g, cli, write, fixture, begin, state, ok, fails, committedFullRun, approvalFor, assertNoCloseout, amendmentTicketText, registerAmendment } from "./run-ticket-test-helpers.mjs";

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
    const before = state(data.fx, data.run);
    return {
      ...data,
      marker,
      beforeCheck: before.check,
      beforeAttempts: before.counts.checkAttempts,
    };
  };
  const assertRejected = (
    result,
    pattern,
    { fx, run, marker, beforeCheck, beforeAttempts },
    { checkNull = true } = {},
  ) => {
    fails(result, pattern);
    assert.ok(!fs.existsSync(marker), "profile command must not run");
    if (checkNull) {
      assert.equal(state(fx, run).check, null);
    } else {
      const after = state(fx, run);
      assert.deepEqual(after.check, beforeCheck);
      assert.equal(after.counts.checkAttempts, beforeAttempts);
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
    { checkNull: false },
  );
  approvalFor(
    missingApproval.fx,
    missingApproval.run,
    missingApproval.implementation,
  );
  ok(cli(missingApproval.fx, "check-topics", missingApproval.run));
  assert.equal(state(missingApproval.fx, missingApproval.run).check.ok, true);
  assert.ok(!fs.existsSync(missingApproval.marker));

  const wrongApproval = fresh();
  approvalFor(wrongApproval.fx, wrongApproval.run, wrongApproval.implementation, {
    sha: "0".repeat(40),
  });
  assertRejected(
    cli(wrongApproval.fx, "check-topics", wrongApproval.run),
    /approval must be exactly.*received keys: ticket, ticketHash, sha, verdict, reviewer.*differing fields: sha \(expected "[0-9a-f]+", received "0{40}"\)/,
    wrongApproval,
    { checkNull: false },
  );
  approvalFor(wrongApproval.fx, wrongApproval.run, wrongApproval.implementation);
  ok(cli(wrongApproval.fx, "check-topics", wrongApproval.run));
  assert.equal(state(wrongApproval.fx, wrongApproval.run).check.ok, true);
  assert.ok(!fs.existsSync(wrongApproval.marker));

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
