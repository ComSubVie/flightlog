// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { test } from "node:test";
import { TRAILER, FULL, TOPIC_PROFILE_MARKER, TOPIC_MARKER_PROFILE, HANDOFF, sh, g, cli, write, fixture, begin, state, ok, fails, manualFixture, committedFullRun, approvalFor, readFixtureJson, amendmentTicketText, explicitAcceptanceRecord, registerAmendment, fullPassCommit, multiPassCommitted, sha256Hex, toolEventStamp } from "./run-ticket-test-helpers.mjs";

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
  fails(
    cli(fx, "closeout", run, `${run}/approval.json`),
    /approval must be exactly.*differing fields: sha/,
  );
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
  fails(
    cli(fx, "tool-record-check", run),
    /approval conflicts.*differing fields: sha/,
  );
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

test("tool declaration-only correction record validates and rejects technical gaps", () => {
  const { fx, run, implementation } = committedFullRun();
  const runAbs = path.join(fx, run);
  const recordName = "declaration-correction-1.json";
  const recordRel = `${run}/${recordName}`;
  const recordAbs = path.join(runAbs, recordName);
  const handoffRel = `${run}/handoff-1.md`;
  const evaluationRel = `${run}/evaluation-1.md`;
  const originalHandoff = HANDOFF.replace(
    "LEARNINGS: none - this fixture has no reusable harness lesson.\n",
    "",
  );
  write(fx, handoffRel, originalHandoff);
  write(fx, handoffRel, HANDOFF);
  const originalArtifactSha256 = sha256Hex(originalHandoff);
  const correctedArtifactSha256 = sha256Hex(HANDOFF);
  const stamp = toolEventStamp();
  const logPath = path.join(runAbs, "run.log");
  const correctionLines = [
    `- ${stamp} Implementor dispatched pass 1 declaration-only correction; ticket harness/tickets/Dev-T1.md; source artifact ${handoffRel}; declaration LEARNINGS:; gap missing; required form plain first-column LEARNINGS: declaration under What was done; record ${recordRel}`,
    `- ${stamp} Implementor returned pass 1 commit ${implementation}; handoff ${handoffRel}; declaration-only correction; record ${recordRel}`,
    `- ${stamp} handoff-completeness gate pass 1 rerun after declaration-only correction: java harness/gates/handoff-complete.java ${handoffRel}; exit 0; OK: handoff note complete`,
    `- ${stamp} commit-scope gate pass 1 rerun after declaration-only correction: java harness/gates/commit-scope.java ${run}/changed-paths-1.txt ${run}/allowances.txt; exit 0; OK: commit scope clean`,
  ];
  fs.appendFileSync(logPath, `${correctionLines.join("\n")}\n`);
  const validRecord = {
    version: 1,
    sequence: 1,
    ticketId: "Dev-T1",
    pass: 1,
    correctionClass: "declaration-only",
    sourceArtifact: handoffRel,
    correctedArtifact: handoffRel,
    declaration: "LEARNINGS:",
    gapKind: "missing",
    requiredForm:
      "plain first-column LEARNINGS: declaration under What was done",
    failureEvidence: `${run}/run.log`,
    technicalVerdict: "pass",
    technicalVerdictArtifact: evaluationRel,
    implementationSha: implementation,
    originalArtifactSha256,
    correctedArtifactSha256,
  };
  const writeRecord = (overrides = {}) => {
    write(
      fx,
      recordRel,
      `${JSON.stringify({ ...validRecord, ...overrides }, null, 2)}\n`,
    );
  };
  writeRecord();
  const statePath = path.join(runAbs, "state.json");
  const stateBefore = fs.readFileSync(statePath);
  const logBefore = fs.readFileSync(logPath, "utf8");
  const recordedBefore = state(fx, run);
  ok(cli(fx, "tool-record-check", run));
  const recordedAfter = state(fx, run);
  assert.ok(fs.readFileSync(statePath).equals(stateBefore));
  assert.equal(fs.readFileSync(logPath, "utf8"), logBefore);
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  assert.equal(recordedAfter.currentPass, recordedBefore.currentPass);
  assert.equal(recordedAfter.revisionTally, recordedBefore.revisionTally);
  assert.equal(recordedAfter.passes.length, recordedBefore.passes.length);
  assert.equal(
    recordedAfter.implementation.sha,
    recordedBefore.implementation.sha,
  );

  const recordPattern = (condition) =>
    new RegExp(`declaration-correction-1\\.json.*${condition}`);
  const expectReject = (pattern) => {
    fails(cli(fx, "tool-record-check", run), pattern);
  };

  writeRecord({ correctionClass: "missing-evidence" });
  expectReject(recordPattern("correctionClass must be declaration-only"));
  writeRecord({ declaration: "missing scenario evidence" });
  expectReject(recordPattern("declaration has an unsupported value"));
  writeRecord({ implementationSha: "0".repeat(40) });
  expectReject(
    recordPattern("implementationSha conflicts with the recorded pass SHA"),
  );
  writeRecord({ correctedArtifact: evaluationRel });
  expectReject(recordPattern("correctedArtifact must equal sourceArtifact"));
  writeRecord({
    sourceArtifact: `${run}/handoff-9.md`,
    correctedArtifact: `${run}/handoff-9.md`,
  });
  expectReject(
    recordPattern(
      "sourceArtifact must be the exact pass handoff or evaluation artifact path",
    ),
  );
  fs.renameSync(path.join(fx, handoffRel), path.join(fx, `${handoffRel}.bak`));
  writeRecord();
  expectReject(recordPattern("pass 1 has no exact regular handoff-1\\.md artifact"));
  fs.renameSync(path.join(fx, `${handoffRel}.bak`), path.join(fx, handoffRel));

  const record2Name = "declaration-correction-2.json";
  fs.rmSync(recordAbs);
  write(
    fx,
    `${run}/${record2Name}`,
    `${JSON.stringify({ ...validRecord, sequence: 2 }, null, 2)}\n`,
  );
  expectReject(
    new RegExp(`declaration-correction-2\\.json.*sequence gap`),
  );
  fs.rmSync(path.join(runAbs, record2Name));
  writeRecord();

  const recordContent = fs.readFileSync(recordAbs, "utf8");
  fs.rmSync(recordAbs);
  write(fx, "harness/runs/record-target.json", recordContent);
  fs.symlinkSync("../record-target.json", recordAbs);
  expectReject(recordPattern("record must be a regular non-symlink file"));
  fs.rmSync(recordAbs);
  fs.rmSync(path.join(fx, "harness/runs/record-target.json"));
  fs.mkdirSync(recordAbs);
  expectReject(recordPattern("record must be a regular non-symlink file"));
  fs.rmdirSync(recordAbs);
  writeRecord();

  writeRecord({ correctedArtifactSha256: originalArtifactSha256 });
  expectReject(
    recordPattern(
      "originalArtifactSha256 and correctedArtifactSha256 must differ",
    ),
  );
  writeRecord({
    technicalVerdict: "none",
    technicalVerdictArtifact: evaluationRel,
  });
  expectReject(
    recordPattern(
      "technicalVerdictArtifact must be none when technicalVerdict is none",
    ),
  );
  writeRecord({
    technicalVerdict: "pass",
    technicalVerdictArtifact: "none",
  });
  expectReject(
    recordPattern(
      "technicalVerdictArtifact must be the exact evaluation artifact path",
    ),
  );
  writeRecord({
    sourceArtifact: evaluationRel,
    correctedArtifact: evaluationRel,
    technicalVerdict: "none",
    technicalVerdictArtifact: "none",
  });
  expectReject(
    recordPattern(
      "technicalVerdict must retain the evaluation verdict when sourceArtifact is the evaluation artifact",
    ),
  );
  writeRecord();

  write(
    fx,
    `${run}/run.log`,
    logBefore.replaceAll(recordName, "declaration-correction-9.json"),
  );
  expectReject(
    recordPattern(
      "record filename is absent from a run-log declaration-only correction bullet",
    ),
  );
  write(fx, `${run}/run.log`, logBefore);

  writeRecord({ correctedArtifactSha256: "f".repeat(64) });
  expectReject(
    recordPattern(
      "correctedArtifactSha256 does not match the current artifact hash",
    ),
  );

  writeRecord({ correctionClass: "missing-evidence" });
  const approval = approvalFor(fx, run, implementation);
  const beforeCloseout = state(fx, run);
  fails(
    cli(fx, "closeout", run, approval),
    recordPattern("correctionClass must be declaration-only"),
  );
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  const afterCloseout = state(fx, run);
  assert.equal(afterCloseout.outcome, undefined);
  assert.equal(afterCloseout.closeout, undefined);
  assert.equal(afterCloseout.passes.length, beforeCloseout.passes.length);
  assert.equal(afterCloseout.revisionTally, beforeCloseout.revisionTally);
  assert.equal(afterCloseout.implementation.sha, implementation);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(runAbs, "closeout-manifest.json")));
});
