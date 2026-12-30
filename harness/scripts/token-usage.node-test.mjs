// Public-CLI tests use synthetic session records and temporary plan fixtures only.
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
const SCRIPT = path.join(REAL, "harness", "scripts", "token-usage.mjs");
const BASE = fs.mkdtempSync(
  path.join(os.tmpdir(), "flightlog-token-usage-test-"),
);
after(() => fs.rmSync(BASE, { recursive: true, force: true }));

let caseCounter = 0;
let autoCounter = 0;
const autoId = (prefix) => `${prefix}-${++autoCounter}`;

function tmpDir() {
  caseCounter += 1;
  const dir = path.join(BASE, `case-${caseCounter}`);
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

function run(args, options = {}) {
  const result = spawnSync(process.execPath, [SCRIPT, ...args], {
    encoding: "utf8",
    cwd: options.cwd,
  });
  return {
    status: result.status,
    stdout: result.stdout ?? "",
    stderr: result.stderr ?? "",
  };
}

function writeRaw(dir, name, text) {
  const file = path.join(dir, name);
  fs.writeFileSync(file, text);
  return file;
}

function writeEvents(dir, name, events) {
  const text = `${events
    .map((event) => (typeof event === "string" ? event : JSON.stringify(event)))
    .join("\n")}\n`;
  return writeRaw(dir, name, text);
}

function sessionStart(data = { version: 1 }) {
  return { type: "session.start", id: autoId("start"), data };
}

function usageEvent({
  id = autoId("u"),
  parentId,
  agentId,
  source = "src-main",
  usageId = autoId("usage"),
  sequence = 0,
  model = "model-a",
  input = 0,
  output = 0,
  cacheRead,
  cacheWrite,
  reasoning,
  responseModel,
  extraUsage,
}) {
  const usage = {
    inputTokens: input,
    outputTokens: output,
    accounting: { sourceSessionId: source, usageId, sequence },
  };
  if (model !== null && model !== undefined) usage.model = model;
  if (responseModel !== undefined) usage.responseModel = responseModel;
  if (cacheRead !== undefined) usage.cacheReadTokens = cacheRead;
  if (cacheWrite !== undefined) usage.cacheWriteTokens = cacheWrite;
  if (reasoning !== undefined) usage.reasoningTokens = reasoning;
  if (extraUsage) Object.assign(usage, extraUsage);
  const event = { type: "session.usage_record", id, parentId, data: { usage } };
  if (agentId !== undefined) event.agentId = agentId;
  return event;
}

function turnStart({
  id = autoId("ts"),
  turnId = 0,
  interactionId,
  agentId,
  parentToolCallId,
}) {
  const data = { turnId, interactionId };
  if (parentToolCallId !== undefined) data.parentToolCallId = parentToolCallId;
  const event = { type: "assistant.turn_start", id, data };
  if (agentId !== undefined) event.agentId = agentId;
  return event;
}

function turnEnd({ id = autoId("te"), turnId = 0, agentId } = {}) {
  const event = { type: "assistant.turn_end", id, data: { turnId } };
  if (agentId !== undefined) event.agentId = agentId;
  return event;
}

function assistantMessage({
  id = autoId("msg"),
  turnId = 0,
  agentId,
  toolRequests = [],
  content = "",
  extraData = {},
}) {
  const data = { turnId, ...extraData };
  if (toolRequests !== undefined) data.toolRequests = toolRequests;
  if (content !== "") data.content = content;
  const event = { type: "assistant.message", id, data };
  if (agentId !== undefined) event.agentId = agentId;
  return event;
}

function subagentStarted({ id = autoId("ss"), agentId, toolCallId }) {
  return {
    type: "subagent.started",
    id,
    agentId,
    data: { toolCallId },
  };
}

function subagentCompleted({
  id = autoId("sc"),
  agentId,
  toolCallId,
  totalTokens,
}) {
  const data = { toolCallId };
  if (totalTokens !== undefined) data.totalTokens = totalTokens;
  return { type: "subagent.completed", id, agentId, data };
}

function subagentFailed({
  id = autoId("sf"),
  agentId,
  toolCallId,
  totalTokens,
  error = "Failed to get response from the AI model",
}) {
  const data = { toolCallId, error };
  if (totalTokens !== undefined) data.totalTokens = totalTokens;
  return { type: "subagent.failed", id, agentId, data };
}

function toolExecutionStart({ id = autoId("tx"), agentId, toolCallId, parentId }) {
  const event = { type: "tool.execution_start", id, data: { toolCallId } };
  if (agentId !== undefined) event.agentId = agentId;
  if (parentId !== undefined) event.parentId = parentId;
  return event;
}

function userMessage({ id = autoId("um"), interactionId, content = "", agentId }) {
  const event = { type: "user.message", id, data: { interactionId, content } };
  if (agentId !== undefined) event.agentId = agentId;
  return event;
}

function mainInteractionEvents({
  interactionId,
  source = "src-main",
  model = "model-a",
  turns = [{ input: 10, output: 5 }],
}) {
  const events = [];
  turns.forEach((turn, turnIndex) => {
    const start = turnStart({ turnId: turnIndex, interactionId });
    events.push(start);
    const usages = turn.usages ?? [
      {
        input: turn.input ?? 0,
        output: turn.output ?? 0,
        model: turn.model,
        sequence: turn.sequence,
        usageId: turn.usageId,
        cacheRead: turn.cacheRead,
        cacheWrite: turn.cacheWrite,
        reasoning: turn.reasoning,
      },
    ];
    for (const spec of usages) {
      events.push(
        usageEvent({
          parentId: spec.parentId ?? start.id,
          source: spec.source ?? source,
          usageId: spec.usageId,
          sequence: spec.sequence,
          model: spec.model ?? model,
          input: spec.input ?? 0,
          output: spec.output ?? 0,
          cacheRead: spec.cacheRead,
          cacheWrite: spec.cacheWrite,
          reasoning: spec.reasoning,
        }),
      );
    }
    if (turn.messages) {
      events.push(...turn.messages);
    } else if (turn.finalMessage !== false) {
      events.push(
        assistantMessage({
          turnId: turnIndex,
          toolRequests: turn.toolRequests ?? [],
          content: turn.content ?? "",
        }),
      );
    }
    events.push(turnEnd({ turnId: turnIndex }));
  });
  return events;
}

function assertFailure(result, { usage = false } = {}) {
  if (usage) {
    assert.equal(result.status, 2, `stderr=${result.stderr}`);
    assert.ok(
      result.stderr.startsWith("FAIL: usage: "),
      `stderr=${result.stderr}`,
    );
  } else {
    assert.equal(result.status, 1, `stderr=${result.stderr}`);
    assert.ok(result.stderr.startsWith("FAIL: "), `stderr=${result.stderr}`);
    assert.ok(
      !result.stderr.startsWith("FAIL: usage: "),
      `stderr=${result.stderr}`,
    );
  }
  assert.equal(result.stdout, "");
}

function assertSuccess(result) {
  assert.equal(result.status, 0, `stderr=${result.stderr}`);
  assert.equal(result.stderr, "");
  return JSON.parse(result.stdout);
}

function simplePlan4() {
  return [
    "# Plan",
    "",
    "### Bugs",
    "",
    "| Ticket | Status | Specification | Done on |",
    "| --- | --- | --- | --- |",
    "| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug one |  |",
    "",
    "### Development",
    "",
    "| Ticket | Status | Specification | Done on |",
    "| --- | --- | --- | --- |",
    "| [Dev-T1](tickets/Dev-T1.md) | to-do | Dev one |  |",
    "",
    "### Features",
    "",
    "| Ticket | Status | Specification | Done on |",
    "| --- | --- | --- | --- |",
    "",
    "### Optimizations",
    "",
    "| Ticket | Status | Specification | Done on |",
    "| ------ | ------ | ------------- | ------- |",
    "",
    "### Agents",
    "",
    "| Ticket | Status | Specification | Done on |",
    "| --- | --- | --- | --- |",
    "",
  ].join("\n");
}

const SKIP_RECORD = Symbol("skip-record");

function writeRecordFile(target, value) {
  if (Buffer.isBuffer(value) || typeof value === "string") {
    fs.writeFileSync(target, value);
  } else {
    fs.writeFileSync(target, `${JSON.stringify(value, null, 2)}\n`);
  }
}

function writeUsageRun(dir, name, { start = SKIP_RECORD, completion = SKIP_RECORD }) {
  const runDir = path.join(dir, name);
  fs.mkdirSync(runDir, { recursive: true });
  if (start !== SKIP_RECORD) {
    writeRecordFile(path.join(runDir, "token-usage.start.json"), start);
  }
  if (completion !== SKIP_RECORD) {
    writeRecordFile(path.join(runDir, "token-usage.json"), completion);
  }
  return runDir;
}

function makeUsageRunRecords(sessionLog, ticketId, startIds, completionIds) {
  return {
    start: {
      ticketId,
      sessionLogPath: sessionLog,
      interactionIds: startIds,
    },
    completion: {
      ticketId,
      sessionLogPath: sessionLog,
      interactionIds: completionIds,
    },
  };
}

function snapshotDirFiles(dir) {
  return Object.fromEntries(
    fs
      .readdirSync(dir)
      .sort()
      .map((name) => [name, fs.readFileSync(path.join(dir, name))]),
  );
}

test("reported-request-totals", () => {
  const dir = tmpDir();
  const start = turnStart({ turnId: 0, interactionId: "int-1" });
  const events = [
    sessionStart(),
    start,
    usageEvent({
      parentId: start.id,
      source: "src-1",
      usageId: "req-b",
      sequence: 1,
      model: "model-b",
      input: 100,
      output: 20,
      cacheRead: 1000,
      cacheWrite: 50,
      reasoning: 300,
      extraUsage: { cost: 99, premiumRequestMultiplier: 3, aiu: 5000 },
    }),
    {
      type: "session.usage_checkpoint",
      id: autoId("cp"),
      data: { inputTokens: 999999, outputTokens: 999999, totalTokens: 1999998 },
    },
    {
      type: "session.shutdown",
      id: autoId("sd"),
      data: { inputTokens: 888888, outputTokens: 888888, contextSize: 777777 },
    },
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
    turnStart({ turnId: 1, interactionId: "int-1" }),
  ];
  const secondStart = events[events.length - 1];
  events.push(
    usageEvent({
      parentId: secondStart.id,
      source: "src-1",
      usageId: "req-a",
      sequence: 0,
      model: "model-a",
      input: 10,
      output: 5,
    }),
    assistantMessage({ turnId: 1, toolRequests: [] }),
    turnEnd({ turnId: 1 }),
    ...mainInteractionEvents({
      interactionId: "int-2",
      turns: [{ input: 9999, output: 9999 }],
    }),
  );
  const log = writeEvents(dir, "session.jsonl", events);
  const result = run([
    "report",
    "--session",
    log,
    "--interaction",
    "int-1",
    "--ticket",
    "Agent-T99",
  ]);
  assert.ok(result.stdout.endsWith("\n"));
  const report = assertSuccess(result);

  assert.equal(report.version, 1);
  assert.equal(report.ticket, "Agent-T99");
  assert.deepEqual(report.interactions, ["int-1"]);
  assert.equal(report.requestCount, 2);
  assert.equal(report.totalTokens, 135);
  assert.deepEqual(report.models, [
    {
      model: "model-a",
      requests: 1,
      inputTokens: 10,
      outputTokens: 5,
      cacheReadTokens: 0,
      cacheWriteTokens: 0,
      reasoningTokens: 0,
      totalTokens: 15,
    },
    {
      model: "model-b",
      requests: 1,
      inputTokens: 100,
      outputTokens: 20,
      cacheReadTokens: 1000,
      cacheWriteTokens: 50,
      reasoningTokens: 300,
      totalTokens: 120,
    },
  ]);
  assert.equal(report.requests.length, 2);
  assert.deepEqual(report.requests[0], {
    sourceSessionId: "src-1",
    usageId: "req-a",
    sequence: 0,
    model: "model-a",
    interactionId: "int-1",
    agentId: "main",
    turnId: "1",
    inputTokens: 10,
    outputTokens: 5,
    cacheReadTokens: 0,
    cacheWriteTokens: 0,
    reasoningTokens: 0,
    totalTokens: 15,
  });
  assert.deepEqual(report.requests[1], {
    sourceSessionId: "src-1",
    usageId: "req-b",
    sequence: 1,
    model: "model-b",
    interactionId: "int-1",
    agentId: "main",
    turnId: "0",
    inputTokens: 100,
    outputTokens: 20,
    cacheReadTokens: 1000,
    cacheWriteTokens: 50,
    reasoningTokens: 300,
    totalTokens: 120,
  });
});

test("omitted-usage-counters", () => {
  const dir = tmpDir();
  const start = turnStart({ turnId: 0, interactionId: "int-interrupted" });
  const interrupted = usageEvent({
    parentId: start.id,
    source: "src-main",
    usageId: "interrupted-1",
    sequence: 0,
    model: "model-a",
  });
  delete interrupted.data.usage.inputTokens;
  interrupted.data.usage.cacheWriteTokens = 0;
  const log = writeEvents(dir, "omitted.jsonl", [
    sessionStart(),
    start,
    interrupted,
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  const report = assertSuccess(
    run(["report", "--session", log, "--interaction", "int-interrupted"]),
  );
  assert.equal(report.requestCount, 1);
  assert.equal(report.totalTokens, 0);
  assert.equal(report.requests[0].inputTokens, 0);
  assert.equal(report.requests[0].outputTokens, 0);

  const emptyStart = turnStart({ turnId: 0, interactionId: "int-empty" });
  const emptyLog = writeEvents(dir, "empty.jsonl", [
    sessionStart(),
    emptyStart,
    {
      type: "session.usage_record",
      id: autoId("u"),
      parentId: emptyStart.id,
      data: {
        usage: {
          model: "model-a",
          accounting: {
            sourceSessionId: "src-main",
            usageId: "empty-1",
            sequence: 0,
          },
        },
      },
    },
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  assertFailure(
    run(["report", "--session", emptyLog, "--interaction", "int-empty"]),
  );
});

test("usage-record-parent-types", () => {
  const dir = tmpDir();
  const start = turnStart({ turnId: 0, interactionId: "int-1" });
  const toolComplete = {
    type: "tool.execution_complete",
    id: autoId("tc"),
    data: { toolCallId: "call-1", success: true },
  };
  const checkpoint = {
    type: "session.usage_checkpoint",
    id: autoId("cp"),
    data: { totalNanoAiu: 0 },
  };
  const permissionsChanged = {
    type: "session.permissions_changed",
    id: autoId("pc"),
    data: { previousAllowAllPermissions: false, allowAllPermissions: true },
  };
  const hookStart = {
    type: "hook.start",
    id: autoId("hs"),
    data: { hookInvocationId: "hi-1" },
  };
  const hookEnd = {
    type: "hook.end",
    id: autoId("he"),
    data: { hookInvocationId: "hi-1" },
  };
  const message = assistantMessage({
    turnId: 0,
    toolRequests: [{ toolCallId: "call-2", name: "bash" }],
  });
  const subStarted = subagentStarted({ agentId: "sub-9", toolCallId: "tc-9" });
  const subStart = turnStart({
    turnId: 0,
    interactionId: "sub-local-9",
    agentId: "sub-9",
    parentToolCallId: "tc-9",
  });
  const subUsage = usageEvent({
    parentId: subStart.id,
    agentId: "sub-9",
    source: "src-sub9",
    usageId: "s9-1",
    sequence: 0,
    input: 1,
    output: 1,
  });
  const subMessage = assistantMessage({
    turnId: 0,
    agentId: "sub-9",
    toolRequests: [],
    content: "sub final sentinel",
  });
  const subEnd = turnEnd({ turnId: 0, agentId: "sub-9" });
  const subCompleted = subagentCompleted({
    agentId: "sub-9",
    toolCallId: "tc-9",
    totalTokens: 2,
  });
  const log = writeEvents(dir, "parents.jsonl", [
    sessionStart(),
    start,
    toolComplete,
    usageEvent({ parentId: toolComplete.id, input: 1, output: 2 }),
    checkpoint,
    usageEvent({ parentId: checkpoint.id, input: 3, output: 4 }),
    permissionsChanged,
    usageEvent({ parentId: permissionsChanged.id, input: 5, output: 6 }),
    hookStart,
    usageEvent({ parentId: hookStart.id, input: 7, output: 8 }),
    hookEnd,
    message,
    usageEvent({ parentId: message.id, input: 9, output: 10 }),
    subStarted,
    subStart,
    subUsage,
    subMessage,
    subEnd,
    subCompleted,
    usageEvent({ parentId: subCompleted.id, input: 11, output: 12 }),
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  const report = assertSuccess(
    run(["report", "--session", log, "--interaction", "int-1"]),
  );
  assert.equal(report.requestCount, 7);
  assert.equal(report.totalTokens, 80);
});

test("interaction-subagent-attribution", () => {
  const dir = tmpDir();
  const events = [sessionStart()];
  const mainStart = turnStart({ turnId: 0, interactionId: "main-A" });
  events.push(mainStart);
  events.push(
    usageEvent({
      parentId: mainStart.id,
      source: "src-main",
      usageId: "a1",
      sequence: 0,
      model: "model-main",
      input: 10,
      output: 2,
    }),
  );
  const toolMessage = assistantMessage({
    turnId: 0,
    toolRequests: [{ name: "run" }],
    content: "SENTINEL prompt mentions main-B and other",
  });
  events.push(toolMessage);
  events.push(
    toolExecutionStart({
      agentId: undefined,
      toolCallId: "tc-1",
      parentId: toolMessage.id,
    }),
  );
  events.push(subagentStarted({ agentId: "sub-1", toolCallId: "tc-1" }));
  const sub1Start = turnStart({
    turnId: 0,
    interactionId: "sub-local-1",
    agentId: "sub-1",
    parentToolCallId: "tc-1",
  });
  events.push(sub1Start);
  events.push(
    usageEvent({
      parentId: sub1Start.id,
      agentId: "sub-1",
      source: "src-sub1",
      usageId: "s1-1",
      sequence: 0,
      model: "model-sub",
      input: 50,
      output: 10,
    }),
  );
  events.push(
    toolExecutionStart({
      agentId: "sub-1",
      toolCallId: "tc-2",
    }),
  );
  events.push(subagentStarted({ agentId: "sub-2", toolCallId: "tc-2" }));
  const sub2Start = turnStart({
    turnId: 0,
    interactionId: "sub-local-2",
    agentId: "sub-2",
    parentToolCallId: "tc-2",
  });
  events.push(sub2Start);
  events.push(
    usageEvent({
      parentId: sub2Start.id,
      agentId: "sub-2",
      source: "src-sub2",
      usageId: "s2-1",
      sequence: 0,
      model: "model-sub2",
      input: 20,
      output: 5,
    }),
  );
  events.push(
    assistantMessage({
      turnId: 0,
      agentId: "sub-2",
      toolRequests: [],
      content: "sub2 final sentinel",
    }),
  );
  events.push(turnEnd({ turnId: 0, agentId: "sub-2" }));
  events.push(
    subagentCompleted({
      agentId: "sub-2",
      toolCallId: "tc-2",
      totalTokens: 25,
    }),
  );
  events.push(
    usageEvent({
      parentId: sub1Start.id,
      agentId: "sub-1",
      source: "src-sub1",
      usageId: "s1-2",
      sequence: 1,
      model: "model-sub",
      input: 40,
      output: 10,
    }),
  );
  events.push(
    assistantMessage({
      turnId: 0,
      agentId: "sub-1",
      toolRequests: [],
      content: "sub1 final sentinel",
    }),
  );
  events.push(turnEnd({ turnId: 0, agentId: "sub-1" }));
  events.push(
    subagentCompleted({
      agentId: "sub-1",
      toolCallId: "tc-1",
      totalTokens: 110,
    }),
  );
  events.push(assistantMessage({ turnId: 0, toolRequests: [] }));
  events.push(turnEnd({ turnId: 0 }));

  const secondStart = turnStart({ turnId: 1, interactionId: "main-A" });
  events.push(secondStart);
  events.push(
    usageEvent({
      parentId: secondStart.id,
      source: "src-main",
      usageId: "a2",
      sequence: 1,
      model: "model-main",
      input: 30,
      output: 5,
    }),
  );
  const compactionStart = {
    type: "session.compaction_start",
    id: autoId("cp"),
    data: { compactionAttemptId: "att-1" },
  };
  events.push(compactionStart);
  events.push(
    usageEvent({
      parentId: compactionStart.id,
      source: "src-main",
      usageId: "a3",
      sequence: 2,
      model: "model-main",
      input: 5,
      output: 1,
    }),
  );
  const compactionComplete = {
    type: "session.compaction_complete",
    id: autoId("cp"),
    data: { compactionAttemptId: "att-1" },
  };
  events.push(compactionComplete);
  events.push(
    usageEvent({
      parentId: compactionComplete.id,
      source: "src-main",
      usageId: "a4",
      sequence: 3,
      model: "model-main",
      input: 6,
      output: 2,
    }),
  );
  const instructionUpdate = { type: "instruction.update", id: autoId("iu") };
  events.push(instructionUpdate);
  events.push(
    usageEvent({
      parentId: instructionUpdate.id,
      source: "src-main",
      usageId: "a5",
      sequence: 4,
      model: "model-main",
      input: 7,
      output: 3,
    }),
  );
  events.push({
    type: "hook.start",
    id: autoId("hs"),
    data: { hookInvocationId: "hi-1" },
  });
  const hookEnd = {
    type: "hook.end",
    id: autoId("he"),
    data: { hookInvocationId: "hi-1" },
  };
  events.push(hookEnd);
  events.push(
    usageEvent({
      parentId: hookEnd.id,
      source: "src-main",
      usageId: "a6",
      sequence: 5,
      model: "model-main",
      input: 8,
      output: 4,
    }),
  );
  events.push(assistantMessage({ turnId: 1, toolRequests: [] }));
  events.push(turnEnd({ turnId: 1 }));
  events.push(
    ...mainInteractionEvents({
      interactionId: "other",
      turns: [{ input: 9999, output: 9999 }],
    }),
  );

  const log = writeEvents(dir, "session.jsonl", events);
  const report = assertSuccess(
    run(["report", "--session", log, "--interaction", "main-A"]),
  );
  assert.deepEqual(report.interactions, ["main-A"]);
  assert.equal(report.ticket, null);
  assert.equal(report.requestCount, 9);
  assert.equal(report.totalTokens, 218);
  assert.deepEqual(
    report.models.map((model) => model.model),
    ["model-main", "model-sub", "model-sub2"],
  );
  assert.ok(report.requests.every((request) => request.interactionId === "main-A"));
  assert.ok(
    report.requests.every(
      (request) =>
        request.interactionId !== "sub-local-1" &&
        request.interactionId !== "sub-local-2",
    ),
  );
  const sub1 = report.requests.filter((request) => request.agentId === "sub-1");
  const sub2 = report.requests.filter((request) => request.agentId === "sub-2");
  assert.equal(sub1.length, 2);
  assert.equal(sub2.length, 1);
  assert.equal(sub1.reduce((sum, request) => sum + request.totalTokens, 0), 110);
  assert.equal(sub2[0].totalTokens, 25);
  assert.equal(sub2[0].turnId, "0");
  const mainRequests = report.requests.filter(
    (request) => request.agentId === "main",
  );
  assert.equal(mainRequests.length, 6);
  assert.deepEqual(
    mainRequests.map((request) => request.usageId),
    ["a1", "a2", "a3", "a4", "a5", "a6"],
  );
  assert.equal(
    mainRequests.reduce((sum, request) => sum + request.totalTokens, 0),
    83,
  );
});

test("subagent-boundary-attribution", () => {
  const dir = tmpDir();
  const events = [sessionStart()];
  const mainStart = turnStart({ turnId: 0, interactionId: "i1" });
  events.push(mainStart);
  events.push(
    usageEvent({
      parentId: mainStart.id,
      source: "src-main",
      usageId: "m1",
      sequence: 0,
      model: "model-main",
      input: 10,
      output: 5,
    }),
  );

  events.push(toolExecutionStart({ toolCallId: "tc-a" }));
  events.push(subagentStarted({ agentId: "sub-a", toolCallId: "tc-a" }));
  const aStart = turnStart({
    turnId: 0,
    interactionId: "sub-local-a",
    agentId: "sub-a",
    parentToolCallId: "tc-a",
  });
  events.push(aStart);
  events.push(
    usageEvent({
      parentId: aStart.id,
      agentId: "sub-a",
      source: "src-a",
      usageId: "a1",
      sequence: 0,
      model: "model-a",
      input: 30,
      output: 10,
    }),
  );
  events.push(
    toolExecutionStart({ agentId: "sub-a", toolCallId: "tc-a1" }),
  );
  events.push(subagentStarted({ agentId: "sub-a1", toolCallId: "tc-a1" }));
  const a1Start = turnStart({
    turnId: 0,
    interactionId: "sub-local-a1",
    agentId: "sub-a1",
    parentToolCallId: "tc-a1",
  });
  events.push(a1Start);
  events.push(
    usageEvent({
      parentId: a1Start.id,
      agentId: "sub-a1",
      source: "src-a1",
      usageId: "a11",
      sequence: 0,
      model: "model-a1",
      input: 8,
      output: 2,
    }),
  );
  events.push(
    assistantMessage({ turnId: 0, agentId: "sub-a1", toolRequests: [] }),
  );
  events.push(turnEnd({ turnId: 0, agentId: "sub-a1" }));
  events.push(
    subagentCompleted({
      agentId: "sub-a1",
      toolCallId: "tc-a1",
      totalTokens: 10,
    }),
  );
  events.push(
    assistantMessage({ turnId: 0, agentId: "sub-a", toolRequests: [] }),
  );
  events.push(turnEnd({ turnId: 0, agentId: "sub-a" }));
  events.push(
    subagentCompleted({
      agentId: "sub-a",
      toolCallId: "tc-a",
      totalTokens: 40,
    }),
  );

  events.push(toolExecutionStart({ toolCallId: "tc-b" }));
  events.push(subagentStarted({ agentId: "sub-b", toolCallId: "tc-b" }));
  const bStart = turnStart({
    turnId: 0,
    interactionId: "sub-local-b",
    agentId: "sub-b",
    parentToolCallId: "tc-b",
  });
  events.push(bStart);
  events.push(
    usageEvent({
      parentId: bStart.id,
      agentId: "sub-b",
      source: "src-b",
      usageId: "b1",
      sequence: 0,
      model: "model-b",
      input: 20,
      output: 10,
    }),
  );
  events.push(
    assistantMessage({ turnId: 0, agentId: "sub-b", toolRequests: [] }),
  );
  events.push(turnEnd({ turnId: 0, agentId: "sub-b" }));
  events.push(
    subagentCompleted({
      agentId: "sub-b",
      toolCallId: "tc-b",
      totalTokens: 30,
    }),
  );

  events.push(assistantMessage({ turnId: 0, toolRequests: [] }));
  events.push(turnEnd({ turnId: 0 }));
  const log = writeEvents(dir, "session.jsonl", events);

  const reportA = assertSuccess(
    run(["report", "--session", log, "--agent", "sub-a"]),
  );
  assert.deepEqual(reportA.interactions, []);
  assert.deepEqual(reportA.agents, ["sub-a"]);
  assert.equal(reportA.requestCount, 2);
  assert.equal(reportA.totalTokens, 50);
  assert.ok(
    reportA.requests.every(
      (request) =>
        request.interactionId === "i1" &&
        (request.agentId === "sub-a" || request.agentId === "sub-a1"),
    ),
  );

  const reportBoth = assertSuccess(
    run([
      "report",
      "--session",
      log,
      "--agent",
      "sub-a",
      "--agent",
      "sub-b",
    ]),
  );
  assert.equal(reportBoth.requestCount, 3);
  assert.equal(reportBoth.totalTokens, 80);

  const planPath = writeRaw(dir, "plan.md", simplePlan4());
  const update = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    log,
    "--map",
    "Bug-T1=agent:sub-a",
    "--map",
    "Dev-T1=agent:sub-b",
  ]);
  assert.equal(update.status, 0, update.stderr);
  assert.equal(
    update.stdout,
    `OK: Bug-T1 50 tokens (2 requests)\nOK: Dev-T1 30 tokens (1 requests)\nOK: plan updated: ${planPath}\n`,
  );
  const updatedPlan = fs.readFileSync(planPath, "utf8");
  assert.ok(
    updatedPlan.includes(
      "| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug one |  | 50 |",
    ),
  );
  assert.ok(
    updatedPlan.includes(
      "| [Dev-T1](tickets/Dev-T1.md) | to-do | Dev one |  | 30 |",
    ),
  );

  const beforeFailure = fs.readFileSync(planPath);
  assertFailure(run(["report", "--session", log, "--agent", "sub-missing"]));

  const shared = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    log,
    "--map",
    "Bug-T1=agent:sub-a",
    "--map",
    "Dev-T1=agent:sub-a",
  ]);
  assertFailure(shared);
  assert.match(
    shared.stderr,
    /shared agent boundary mapped to multiple tickets: sub-a/,
  );

  const overlap = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    log,
    "--map",
    "Bug-T1=agent:sub-a",
    "--map",
    "Dev-T1=agent:sub-a1",
  ]);
  assertFailure(overlap);
  assert.match(overlap.stderr, /conflicting attribution for usage/);

  const mixed = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    log,
    "--map",
    "Bug-T1=i1",
    "--map",
    "Dev-T1=agent:sub-b",
  ]);
  assertFailure(mixed);
  assert.match(mixed.stderr, /conflicting attribution for usage/);

  const emptyAgent = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    log,
    "--map",
    "Bug-T1=agent:",
  ]);
  assertFailure(emptyAgent, { usage: true });
  assert.deepEqual(fs.readFileSync(planPath), beforeFailure);
});

test("continuation-boundaries-deduplication", () => {
  const dir = tmpDir();
  const fileAEvents = [sessionStart()];
  const implStart = turnStart({ turnId: 0, interactionId: "impl" });
  fileAEvents.push(implStart);
  fileAEvents.push(
    usageEvent({
      parentId: implStart.id,
      source: "src-main",
      usageId: "uA",
      sequence: 0,
      model: "model-main",
      input: 10,
      output: 5,
    }),
  );
  fileAEvents.push(
    toolExecutionStart({ toolCallId: "tc-1", agentId: undefined }),
  );
  fileAEvents.push(subagentStarted({ agentId: "sub-1", toolCallId: "tc-1" }));
  const subStart = turnStart({
    turnId: 0,
    interactionId: "sub-local-1",
    agentId: "sub-1",
    parentToolCallId: "tc-1",
  });
  fileAEvents.push(subStart);
  fileAEvents.push(
    usageEvent({
      parentId: subStart.id,
      agentId: "sub-1",
      source: "src-sub",
      usageId: "usub1",
      sequence: 0,
      model: "model-sub",
      input: 30,
      output: 10,
    }),
  );
  fileAEvents.push(
    assistantMessage({ turnId: 0, agentId: "sub-1", toolRequests: [] }),
  );
  fileAEvents.push(turnEnd({ turnId: 0, agentId: "sub-1" }));
  fileAEvents.push(
    subagentCompleted({
      agentId: "sub-1",
      toolCallId: "tc-1",
      totalTokens: 40,
    }),
  );
  fileAEvents.push(
    usageEvent({
      parentId: implStart.id,
      source: "src-main",
      usageId: "uB",
      sequence: 1,
      model: "model-main",
      input: 20,
      output: 10,
    }),
  );
  fileAEvents.push(assistantMessage({ turnId: 0, toolRequests: [] }));
  fileAEvents.push(turnEnd({ turnId: 0 }));
  fileAEvents.push(
    ...mainInteractionEvents({
      interactionId: "authoring",
      turns: [
        {
          input: 100,
          output: 100,
          usageId: "uAuth",
          sequence: 2,
          model: "model-main",
        },
      ],
    }),
  );

  const fileBEvents = [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "impl",
      turns: [
        {
          usages: [
            {
              source: "src-main",
              usageId: "uA",
              sequence: 0,
              model: "model-main",
              input: 10,
              output: 5,
            },
            {
              source: "src-main",
              usageId: "uB",
              sequence: 1,
              model: "model-main",
              input: 20,
              output: 10,
            },
          ],
        },
      ],
    }),
  ];
  const contStart1 = turnStart({ turnId: 0, interactionId: "cont" });
  fileBEvents.push(contStart1);
  fileBEvents.push(
    usageEvent({
      parentId: contStart1.id,
      source: "src-main",
      usageId: "uC1",
      sequence: 3,
      model: "model-main",
      input: 7,
      output: 3,
    }),
  );
  fileBEvents.push(assistantMessage({ turnId: 0, toolRequests: [] }));
  fileBEvents.push(turnEnd({ turnId: 0 }));
  fileBEvents.push(userMessage({ interactionId: "cont" }));
  const contStart2 = turnStart({ turnId: 0, interactionId: "cont" });
  fileBEvents.push(contStart2);
  fileBEvents.push(
    usageEvent({
      parentId: contStart2.id,
      source: "src-main",
      usageId: "uC2",
      sequence: 4,
      model: "model-main",
      input: 4,
      output: 1,
    }),
  );
  fileBEvents.push(assistantMessage({ turnId: 0, toolRequests: [] }));
  fileBEvents.push(turnEnd({ turnId: 0 }));

  const fileC = writeEvents(dir, "subagent.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "sub-local-1",
      source: "src-sub",
      model: "model-sub",
      turns: [
        {
          input: 30,
          output: 10,
          usageId: "usub1",
          sequence: 0,
        },
      ],
    }),
  ]);

  const fileA = writeEvents(dir, "a.jsonl", fileAEvents);
  const fileB = writeEvents(dir, "b.jsonl", fileBEvents);

  const report = assertSuccess(
    run([
      "report",
      "--session",
      fileA,
      "--session",
      fileA,
      "--session",
      fileB,
      "--session",
      fileC,
      "--interaction",
      "impl",
      "--interaction",
      "cont",
    ]),
  );
  assert.deepEqual(report.interactions, ["cont", "impl"]);
  assert.equal(report.requestCount, 5);
  assert.equal(report.totalTokens, 100);
  assert.deepEqual(
    report.requests.map((request) => request.usageId),
    ["uA", "uB", "uC1", "uC2", "usub1"],
  );
  const subRequest = report.requests.find(
    (request) => request.usageId === "usub1",
  );
  assert.equal(subRequest.agentId, "sub-1");
  assert.equal(subRequest.interactionId, "impl");
  assert.equal(subRequest.turnId, "0");
  assert.ok(
    report.requests.every((request) => request.interactionId !== "authoring"),
  );

  const includingAuthoring = assertSuccess(
    run([
      "report",
      "--session",
      fileA,
      "--session",
      fileB,
      "--session",
      fileC,
      "--interaction",
      "impl",
      "--interaction",
      "cont",
      "--interaction",
      "authoring",
    ]),
  );
  assert.equal(includingAuthoring.requestCount, 6);
  assert.equal(includingAuthoring.totalTokens, 300);
  assert.ok(
    includingAuthoring.requests.some(
      (request) => request.interactionId === "authoring",
    ),
  );

  const conflictStart = turnStart({ turnId: 0, interactionId: "impl" });
  const conflictLog = writeEvents(dir, "conflict.jsonl", [
    sessionStart(),
    conflictStart,
    usageEvent({
      parentId: conflictStart.id,
      source: "src-conflict",
      usageId: "ident",
      sequence: 0,
      model: "model-a",
      input: 10,
      output: 5,
    }),
    usageEvent({
      parentId: conflictStart.id,
      source: "src-conflict",
      usageId: "ident",
      sequence: 0,
      model: "model-a",
      input: 10,
      output: 6,
    }),
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  assertFailure(
    run(["report", "--session", conflictLog, "--interaction", "impl"]),
  );

  assertFailure(
    run([
      "report",
      "--session",
      fileA,
      "--interaction",
      "does-not-exist",
    ]),
  );
  assertFailure(
    run(["report", "--session", fileA, "--interaction", "sub-local-1"]),
  );

  const planPath = writeRaw(dir, "plan.md", simplePlan4());
  const beforePlan = fs.readFileSync(planPath);
  assertFailure(
    run([
      "update-plan",
      "--plan",
      planPath,
      "--session",
      fileA,
      "--map",
      "Bug-T1=impl",
      "--map",
      "Dev-T1=impl",
    ]),
  );
  assert.deepEqual(fs.readFileSync(planPath), beforePlan);
});

test("final-response-and-completeness", () => {
  const dir = tmpDir();

  const okLog = writeEvents(dir, "ok.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "ok",
      turns: [{ input: 1, output: 1 }],
    }),
  ]);
  const okReport = assertSuccess(
    run(["report", "--session", okLog, "--interaction", "ok"]),
  );
  assert.equal(okReport.requestCount, 1);
  assert.equal(okReport.totalTokens, 2);

  const missingFinalStart = turnStart({ turnId: 0, interactionId: "x" });
  const missingFinal = writeEvents(dir, "missing-final.jsonl", [
    sessionStart(),
    missingFinalStart,
    usageEvent({ parentId: missingFinalStart.id, input: 1, output: 1 }),
    turnEnd({ turnId: 0 }),
  ]);
  assertFailure(
    run(["report", "--session", missingFinal, "--interaction", "x"]),
  );

  const toolFinalStart = turnStart({ turnId: 0, interactionId: "x" });
  const toolFinal = writeEvents(dir, "tool-final.jsonl", [
    sessionStart(),
    toolFinalStart,
    usageEvent({ parentId: toolFinalStart.id, input: 1, output: 1 }),
    assistantMessage({ turnId: 0, toolRequests: [{ name: "tool" }] }),
    turnEnd({ turnId: 0 }),
  ]);
  assertFailure(run(["report", "--session", toolFinal, "--interaction", "x"]));

  const openStart = turnStart({ turnId: 0, interactionId: "x" });
  const openLog = writeEvents(dir, "open.jsonl", [
    sessionStart(),
    openStart,
    usageEvent({ parentId: openStart.id, input: 1, output: 1 }),
  ]);
  assertFailure(run(["report", "--session", openLog, "--interaction", "x"]));

  const noSubCompleteEvents = [sessionStart()];
  const noSubStart = turnStart({ turnId: 0, interactionId: "x" });
  noSubCompleteEvents.push(noSubStart);
  noSubCompleteEvents.push(
    usageEvent({ parentId: noSubStart.id, input: 1, output: 1 }),
  );
  noSubCompleteEvents.push(
    toolExecutionStart({ toolCallId: "tc-1", agentId: undefined }),
  );
  noSubCompleteEvents.push(
    subagentStarted({ agentId: "sub-1", toolCallId: "tc-1" }),
  );
  const noSubSubStart = turnStart({
    turnId: 0,
    interactionId: "sub-local",
    agentId: "sub-1",
    parentToolCallId: "tc-1",
  });
  noSubCompleteEvents.push(noSubSubStart);
  noSubCompleteEvents.push(
    usageEvent({
      parentId: noSubSubStart.id,
      agentId: "sub-1",
      source: "src-sub",
      input: 10,
      output: 5,
    }),
  );
  noSubCompleteEvents.push(
    assistantMessage({ turnId: 0, agentId: "sub-1", toolRequests: [] }),
  );
  noSubCompleteEvents.push(turnEnd({ turnId: 0, agentId: "sub-1" }));
  noSubCompleteEvents.push(assistantMessage({ turnId: 0, toolRequests: [] }));
  noSubCompleteEvents.push(turnEnd({ turnId: 0 }));
  const noSubLog = writeEvents(dir, "no-sub-complete.jsonl", noSubCompleteEvents);
  assertFailure(run(["report", "--session", noSubLog, "--interaction", "x"]));

  const shutdownStart = turnStart({ turnId: 0, interactionId: "x" });
  const shutdownLog = writeEvents(dir, "shutdown-open.jsonl", [
    sessionStart(),
    shutdownStart,
    usageEvent({ parentId: shutdownStart.id, input: 1, output: 1 }),
    {
      type: "session.shutdown",
      id: autoId("sd"),
      data: { inputTokens: 99999, outputTokens: 99999 },
    },
  ]);
  assertFailure(
    run(["report", "--session", shutdownLog, "--interaction", "x"]),
  );

  const resumeStart = turnStart({ turnId: 0, interactionId: "resume" });
  const resumeLog = writeEvents(dir, "resume.jsonl", [
    sessionStart(),
    resumeStart,
    usageEvent({ parentId: resumeStart.id, input: 3, output: 1 }),
    {
      type: "session.shutdown",
      id: autoId("sd"),
      data: { inputTokens: 99999, outputTokens: 99999 },
    },
    usageEvent({ parentId: resumeStart.id, input: 4, output: 2 }),
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  const resumeReport = assertSuccess(
    run(["report", "--session", resumeLog, "--interaction", "resume"]),
  );
  assert.equal(resumeReport.requestCount, 2);
  assert.equal(resumeReport.totalTokens, 10);

  const mismatchEvents = [sessionStart()];
  const mismatchStart = turnStart({ turnId: 0, interactionId: "x" });
  mismatchEvents.push(mismatchStart);
  mismatchEvents.push(
    usageEvent({ parentId: mismatchStart.id, input: 1, output: 1 }),
  );
  mismatchEvents.push(
    toolExecutionStart({ toolCallId: "tc-1", agentId: undefined }),
  );
  mismatchEvents.push(
    subagentStarted({ agentId: "sub-1", toolCallId: "tc-1" }),
  );
  const mismatchSubStart = turnStart({
    turnId: 0,
    interactionId: "sub-local",
    agentId: "sub-1",
    parentToolCallId: "tc-1",
  });
  mismatchEvents.push(mismatchSubStart);
  mismatchEvents.push(
    usageEvent({
      parentId: mismatchSubStart.id,
      agentId: "sub-1",
      source: "src-sub",
      input: 50,
      output: 10,
    }),
  );
  mismatchEvents.push(
    assistantMessage({ turnId: 0, agentId: "sub-1", toolRequests: [] }),
  );
  mismatchEvents.push(turnEnd({ turnId: 0, agentId: "sub-1" }));
  mismatchEvents.push(
    subagentCompleted({
      agentId: "sub-1",
      toolCallId: "tc-1",
      totalTokens: 61,
    }),
  );
  mismatchEvents.push(assistantMessage({ turnId: 0, toolRequests: [] }));
  mismatchEvents.push(turnEnd({ turnId: 0 }));
  const mismatchLog = writeEvents(dir, "mismatch.jsonl", mismatchEvents);
  assertFailure(run(["report", "--session", mismatchLog, "--interaction", "x"]));

  const noFinalSubEvents = [sessionStart()];
  const noFinalSubMainStart = turnStart({ turnId: 0, interactionId: "x" });
  noFinalSubEvents.push(noFinalSubMainStart);
  noFinalSubEvents.push(
    usageEvent({ parentId: noFinalSubMainStart.id, input: 1, output: 1 }),
  );
  noFinalSubEvents.push(
    toolExecutionStart({ toolCallId: "tc-1", agentId: undefined }),
  );
  noFinalSubEvents.push(
    subagentStarted({ agentId: "sub-1", toolCallId: "tc-1" }),
  );
  const noFinalSubStart = turnStart({
    turnId: 0,
    interactionId: "sub-local",
    agentId: "sub-1",
    parentToolCallId: "tc-1",
  });
  noFinalSubEvents.push(noFinalSubStart);
  noFinalSubEvents.push(
    usageEvent({
      parentId: noFinalSubStart.id,
      agentId: "sub-1",
      source: "src-sub",
      input: 50,
      output: 10,
    }),
  );
  noFinalSubEvents.push(
    assistantMessage({
      turnId: 0,
      agentId: "sub-1",
      toolRequests: [{ name: "tool" }],
    }),
  );
  noFinalSubEvents.push(turnEnd({ turnId: 0, agentId: "sub-1" }));
  noFinalSubEvents.push(
    subagentCompleted({
      agentId: "sub-1",
      toolCallId: "tc-1",
      totalTokens: 60,
    }),
  );
  noFinalSubEvents.push(assistantMessage({ turnId: 0, toolRequests: [] }));
  noFinalSubEvents.push(turnEnd({ turnId: 0 }));
  const noFinalSubLog = writeEvents(
    dir,
    "no-sub-final.jsonl",
    noFinalSubEvents,
  );
  assertFailure(
    run(["report", "--session", noFinalSubLog, "--interaction", "x"]),
  );
});

test("subagent-failed-terminal-event", () => {
  const dir = tmpDir();
  const failedEvents = () => {
    const events = [sessionStart()];
    const mainStart = turnStart({ turnId: 0, interactionId: "main-F" });
    events.push(mainStart);
    events.push(
      usageEvent({
        parentId: mainStart.id,
        source: "src-main",
        usageId: "f-main-1",
        model: "model-main",
        input: 1,
        output: 1,
      }),
    );
    const toolMessage = assistantMessage({
      turnId: 0,
      toolRequests: [{ name: "task" }],
    });
    events.push(toolMessage);
    events.push(
      toolExecutionStart({
        toolCallId: "tc-f",
        parentId: toolMessage.id,
      }),
    );
    events.push(subagentStarted({ agentId: "sub-f", toolCallId: "tc-f" }));
    const subStart = turnStart({
      turnId: 0,
      interactionId: "sub-local-f",
      agentId: "sub-f",
      parentToolCallId: "tc-f",
    });
    events.push(subStart);
    events.push(
      usageEvent({
        parentId: subStart.id,
        agentId: "sub-f",
        source: "src-sub-f",
        usageId: "f-sub-1",
        model: "model-sub",
        input: 50,
        output: 10,
      }),
    );
    events.push(
      assistantMessage({
        turnId: 0,
        agentId: "sub-f",
        toolRequests: [{ name: "bash" }],
      }),
    );
    events.push(turnEnd({ turnId: 0, agentId: "sub-f" }));
    events.push(
      subagentFailed({
        agentId: "sub-f",
        toolCallId: "tc-f",
        totalTokens: 60,
      }),
    );
    events.push(assistantMessage({ turnId: 0, toolRequests: [] }));
    events.push(turnEnd({ turnId: 0 }));
    return events;
  };

  const failedLog = writeEvents(dir, "failed.jsonl", failedEvents());
  const report = assertSuccess(
    run(["report", "--session", failedLog, "--interaction", "main-F"]),
  );
  assert.equal(report.requestCount, 2);
  assert.equal(report.totalTokens, 62);

  const mismatchEvents = failedEvents();
  mismatchEvents.splice(
    mismatchEvents.findIndex((event) => event.type === "subagent.failed"),
    1,
    subagentFailed({ agentId: "sub-f", toolCallId: "tc-f", totalTokens: 61 }),
  );
  const mismatchLog = writeEvents(dir, "failed-mismatch.jsonl", mismatchEvents);
  assertFailure(
    run(["report", "--session", mismatchLog, "--interaction", "main-F"]),
  );

  const openTurnEvents = failedEvents().filter(
    (event) =>
      !(
        event.type === "assistant.turn_end" &&
        event.agentId === "sub-f"
      ),
  );
  const openTurnLog = writeEvents(
    dir,
    "failed-open-turn.jsonl",
    openTurnEvents,
  );
  assertFailure(
    run(["report", "--session", openTurnLog, "--interaction", "main-F"]),
  );

  const duplicateEvents = failedEvents();
  duplicateEvents.push(
    subagentCompleted({
      agentId: "sub-f",
      toolCallId: "tc-f",
      totalTokens: 60,
    }),
  );
  const duplicateLog = writeEvents(
    dir,
    "failed-duplicate.jsonl",
    duplicateEvents,
  );
  assertFailure(
    run(["report", "--session", duplicateLog, "--interaction", "main-F"]),
  );
});

test("subagent-continuation-after-completion", () => {
  const dir = tmpDir();

  const buildLog = ({
    name,
    continuation = [],
    completionTotal = 60,
    closeMain = true,
  }) => {
    const events = [sessionStart()];
    const mainStart = turnStart({ turnId: 0, interactionId: "cont" });
    events.push(mainStart);
    events.push(
      usageEvent({
        parentId: mainStart.id,
        source: "src-main",
        usageId: `${name}-m1`,
        sequence: 0,
        input: 10,
        output: 2,
      }),
    );
    const toolMessage = assistantMessage({
      turnId: 0,
      toolRequests: [{ name: "task" }],
      content: "dispatch subagent",
    });
    events.push(toolMessage);
    events.push(
      toolExecutionStart({ toolCallId: "tc-1", parentId: toolMessage.id }),
    );
    events.push(subagentStarted({ agentId: "sub-1", toolCallId: "tc-1" }));
    const subStart = turnStart({
      turnId: 0,
      interactionId: "cont",
      agentId: "sub-1",
      parentToolCallId: "tc-1",
    });
    events.push(subStart);
    events.push(
      usageEvent({
        parentId: subStart.id,
        agentId: "sub-1",
        source: "src-sub",
        usageId: `${name}-s1`,
        sequence: 0,
        input: 50,
        output: 10,
      }),
    );
    events.push(
      assistantMessage({ turnId: 0, agentId: "sub-1", toolRequests: [] }),
    );
    events.push(turnEnd({ turnId: 0, agentId: "sub-1" }));
    events.push(
      subagentCompleted({
        agentId: "sub-1",
        toolCallId: "tc-1",
        totalTokens: completionTotal,
      }),
    );
    events.push(...continuation);
    if (closeMain) {
      events.push(assistantMessage({ turnId: 0, toolRequests: [] }));
      events.push(turnEnd({ turnId: 0 }));
    }
    return writeEvents(dir, `${name}.jsonl`, events);
  };

  const continuationEvents = ({ includeFinal = true, pendingMessage = false } = {}) => {
    const events = [];
    events.push(
      userMessage({
        interactionId: "cont",
        content: "correction follow-up",
        agentId: "sub-1",
      }),
    );
    const start = turnStart({
      turnId: 0,
      interactionId: "cont",
      agentId: "sub-1",
      parentToolCallId: "tc-1",
    });
    events.push(start);
    events.push(
      usageEvent({
        parentId: start.id,
        agentId: "sub-1",
        source: "src-sub",
        usageId: "cont-s2",
        sequence: 1,
        input: 20,
        output: 5,
      }),
    );
    if (includeFinal) {
      events.push(
        assistantMessage({ turnId: 0, agentId: "sub-1", toolRequests: [] }),
      );
    }
    events.push(turnEnd({ turnId: 0, agentId: "sub-1" }));
    if (pendingMessage) {
      events.push(
        userMessage({
          interactionId: "cont",
          content: "unanswered follow-up",
          agentId: "sub-1",
        }),
      );
    }
    return events;
  };

  const okLog = buildLog({
    name: "ok-continuation",
    continuation: continuationEvents(),
  });
  const interactionReport = assertSuccess(
    run(["report", "--session", okLog, "--interaction", "cont"]),
  );
  assert.equal(interactionReport.requestCount, 3);
  assert.equal(interactionReport.totalTokens, 12 + 60 + 25);
  const continuationRequest = interactionReport.requests.find(
    (request) => request.usageId === "cont-s2",
  );
  assert.equal(continuationRequest.agentId, "sub-1");

  const agentReport = assertSuccess(
    run(["report", "--session", okLog, "--agent", "sub-1"]),
  );
  assert.equal(agentReport.requestCount, 2);
  assert.equal(agentReport.totalTokens, 60 + 25);

  const openLog = buildLog({
    name: "open-continuation",
    continuation: continuationEvents().filter(
      (event) => event.type !== "assistant.turn_end",
    ),
  });
  assertFailure(run(["report", "--session", openLog, "--interaction", "cont"]));

  const noFinalLog = buildLog({
    name: "no-final-continuation",
    continuation: continuationEvents({ includeFinal: false }),
  });
  assertFailure(
    run(["report", "--session", noFinalLog, "--interaction", "cont"]),
  );

  const pendingLog = buildLog({
    name: "pending-message-continuation",
    continuation: continuationEvents({ pendingMessage: true }),
  });
  assertFailure(
    run(["report", "--session", pendingLog, "--interaction", "cont"]),
  );

  const totalMismatchLog = buildLog({
    name: "total-mismatch-continuation",
    continuation: continuationEvents(),
    completionTotal: 85,
  });
  assertFailure(
    run(["report", "--session", totalMismatchLog, "--interaction", "cont"]),
  );

  const messageOnlyLog = buildLog({
    name: "message-only-continuation",
    continuation: [
      userMessage({
        interactionId: "cont",
        content: "no turn yet",
        agentId: "sub-1",
      }),
    ],
  });
  assertFailure(
    run(["report", "--session", messageOnlyLog, "--interaction", "cont"]),
  );
});

test("source-failure-preservation", () => {
  const dir = tmpDir();

  const validEvents = [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "valid",
      turns: [{ input: 10, output: 5 }],
    }),
  ];
  const validLog = writeEvents(dir, "valid.jsonl", validEvents);
  const validReport = assertSuccess(
    run(["report", "--session", validLog, "--interaction", "valid"]),
  );
  assert.equal(validReport.totalTokens, 15);

  assertFailure(
    run([
      "report",
      "--session",
      path.join(dir, "missing.jsonl"),
      "--interaction",
      "valid",
    ]),
  );
  const directory = path.join(dir, "directory");
  fs.mkdirSync(directory);
  assertFailure(
    run(["report", "--session", directory, "--interaction", "valid"]),
  );
  const unreadable = writeEvents(dir, "unreadable.jsonl", validEvents);
  fs.chmodSync(unreadable, 0o000);
  try {
    assertFailure(
      run(["report", "--session", unreadable, "--interaction", "valid"]),
    );
  } finally {
    fs.chmodSync(unreadable, 0o600);
  }

  const validText = fs.readFileSync(validLog, "utf8");
  const malformedText = validText.replace(
    "\n",
    '\n{"type":"assistant.turn_start",\n',
  );
  const malformedLog = writeRaw(dir, "malformed.jsonl", malformedText);
  const malformedResult = run([
    "report",
    "--session",
    malformedLog,
    "--interaction",
    "valid",
  ]);
  assertFailure(malformedResult);
  assert.ok(malformedResult.stderr.includes(":2:"), malformedResult.stderr);

  const blankLog = writeRaw(
    dir,
    "blank.jsonl",
    `${JSON.stringify(sessionStart())}\n\n${JSON.stringify(turnEnd())}\n`,
  );
  assertFailure(
    run(["report", "--session", blankLog, "--interaction", "valid"]),
  );

  const truncatedLog = writeRaw(
    dir,
    "truncated.jsonl",
    validText.slice(0, -1),
  );
  assertFailure(
    run(["report", "--session", truncatedLog, "--interaction", "valid"]),
  );

  const unsupported = writeEvents(dir, "unsupported.jsonl", [
    sessionStart({ version: 2 }),
    ...validEvents.slice(1),
  ]);
  assertFailure(
    run(["report", "--session", unsupported, "--interaction", "valid"]),
  );
  const stringVersion = writeEvents(dir, "string-version.jsonl", [
    sessionStart({ version: "1" }),
    ...validEvents.slice(1),
  ]);
  assertFailure(
    run(["report", "--session", stringVersion, "--interaction", "valid"]),
  );

  const invalidUsageCases = [
    ["input negative", (usage) => { usage.inputTokens = -1; }],
    ["output non-integer", (usage) => { usage.outputTokens = 1.5; }],
    ["input string", (usage) => { usage.inputTokens = "5"; }],
    ["cache read negative", (usage) => { usage.cacheReadTokens = -2; }],
    ["cache write string", (usage) => { usage.cacheWriteTokens = "x"; }],
    ["reasoning non-integer", (usage) => { usage.reasoningTokens = 1.5; }],
    ["model null", (usage) => { usage.model = null; }],
    ["sequence negative", (usage) => { usage.accounting.sequence = -1; }],
    ["source session empty", (usage) => { usage.accounting.sourceSessionId = ""; }],
    ["usage id empty", (usage) => { usage.accounting.usageId = ""; }],
  ];
  invalidUsageCases.forEach(([, patch], index) => {
    const start = turnStart({ turnId: 0, interactionId: "x" });
    const usage = {
      model: "model-a",
      inputTokens: 5,
      outputTokens: 2,
      accounting: {
        sourceSessionId: "src-bad",
        usageId: autoId("bad"),
        sequence: 0,
      },
    };
    patch(usage);
    const events = [
      sessionStart(),
      start,
      {
        type: "session.usage_record",
        id: autoId("u"),
        parentId: start.id,
        data: { usage },
      },
      assistantMessage({ turnId: 0, toolRequests: [] }),
      turnEnd({ turnId: 0 }),
    ];
    const log = writeEvents(dir, `bad-usage-${index}.jsonl`, events);
    assertFailure(run(["report", "--session", log, "--interaction", "x"]));
  });

  const compactionStart = turnStart({ turnId: 0, interactionId: "x" });
  const compactionLog = writeEvents(dir, "open-compaction.jsonl", [
    sessionStart(),
    compactionStart,
    usageEvent({ parentId: compactionStart.id, input: 1, output: 1 }),
    {
      type: "session.compaction_start",
      id: autoId("cp"),
      data: { compactionAttemptId: "att" },
    },
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  assertFailure(
    run(["report", "--session", compactionLog, "--interaction", "x"]),
  );

  const hookStart = turnStart({ turnId: 0, interactionId: "x" });
  const hookLog = writeEvents(dir, "open-hook.jsonl", [
    sessionStart(),
    hookStart,
    usageEvent({ parentId: hookStart.id, input: 1, output: 1 }),
    {
      type: "hook.start",
      id: autoId("hs"),
      data: { hookInvocationId: "hook-1" },
    },
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  assertFailure(run(["report", "--session", hookLog, "--interaction", "x"]));

  const continuationLog = writeEvents(dir, "continuation.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "x",
      turns: [{ input: 1, output: 1 }],
    }),
    userMessage({ interactionId: "x" }),
  ]);
  assertFailure(
    run(["report", "--session", continuationLog, "--interaction", "x"]),
  );

  const outsideStart = turnStart({ turnId: 0, interactionId: "x" });
  const outsideLog = writeEvents(dir, "outside-turn.jsonl", [
    sessionStart(),
    outsideStart,
    turnEnd({ turnId: 0 }),
    usageEvent({ parentId: outsideStart.id, input: 1, output: 1 }),
  ]);
  assertFailure(
    run(["report", "--session", outsideLog, "--interaction", "x"]),
  );

  const unknownParentStart = turnStart({ turnId: 0, interactionId: "x" });
  const unknownParentLog = writeEvents(dir, "unknown-parent.jsonl", [
    sessionStart(),
    unknownParentStart,
    usageEvent({
      parentId: "does-not-exist",
      input: 1,
      output: 1,
    }),
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  assertFailure(
    run(["report", "--session", unknownParentLog, "--interaction", "x"]),
  );

  const startParent = sessionStart();
  const startParentTurn = turnStart({ turnId: 0, interactionId: "x" });
  const startParentLog = writeEvents(dir, "session-start-parent.jsonl", [
    startParent,
    startParentTurn,
    usageEvent({ parentId: startParent.id, input: 1, output: 1 }),
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  assertFailure(
    run(["report", "--session", startParentLog, "--interaction", "x"]),
  );

  const nestedStart = turnStart({ turnId: 0, interactionId: "x" });
  const nestedLog = writeEvents(dir, "nested.jsonl", [
    sessionStart(),
    nestedStart,
    turnStart({ turnId: 1, interactionId: "x" }),
  ]);
  assertFailure(run(["report", "--session", nestedLog, "--interaction", "x"]));

  const responseModelStart = turnStart({ turnId: 0, interactionId: "fallback" });
  const responseModelLog = writeEvents(dir, "response-model.jsonl", [
    sessionStart(),
    responseModelStart,
    usageEvent({
      parentId: responseModelStart.id,
      model: null,
      responseModel: "fallback-model",
      input: 3,
      output: 2,
    }),
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  const responseModelReport = assertSuccess(
    run([
      "report",
      "--session",
      responseModelLog,
      "--interaction",
      "fallback",
    ]),
  );
  assert.equal(responseModelReport.totalTokens, 5);
  assert.equal(responseModelReport.models[0].model, "fallback-model");

  const planPath = writeRaw(dir, "plan.md", simplePlan4());
  const beforePlan = fs.readFileSync(planPath);
  assertFailure(
    run([
      "update-plan",
      "--plan",
      planPath,
      "--session",
      truncatedLog,
      "--map",
      "Bug-T1=valid",
    ]),
  );
  assert.deepEqual(fs.readFileSync(planPath), beforePlan);
});

test("sanitized-evidence", () => {
  const dir = tmpDir();
  const sentinels = {
    prompt: "SENTINEL_PROMPT_7f3a",
    response: "SENTINEL_RESPONSE_8b2c",
    reasoning: "SENTINEL_REASONING_9d1e",
    toolOutput: "SENTINEL_TOOL_OUTPUT_4c5f",
    credential: "SENTINEL_CREDENTIAL_6a7b",
  };
  const start = turnStart({ turnId: 0, interactionId: "int-san" });
  const log = writeEvents(dir, "sanitized.jsonl", [
    sessionStart(),
    start,
    usageEvent({
      parentId: start.id,
      source: "src-san",
      usageId: "usg-san",
      sequence: 4,
      model: "model-san",
      input: 12,
      output: 3,
      extraUsage: {
        prompt: sentinels.prompt,
        response: sentinels.response,
        reasoning: sentinels.reasoning,
        toolOutput: sentinels.toolOutput,
        credential: sentinels.credential,
        apiKey: sentinels.credential,
      },
    }),
    {
      type: "unknown.event",
      id: autoId("unk"),
      data: {
        prompt: sentinels.prompt,
        response: sentinels.response,
        reasoning: sentinels.reasoning,
        toolOutput: sentinels.toolOutput,
        credential: sentinels.credential,
      },
    },
    assistantMessage({
      turnId: 0,
      toolRequests: [],
      extraData: {
        prompt: sentinels.prompt,
        response: sentinels.response,
        reasoning: sentinels.reasoning,
        toolOutput: sentinels.toolOutput,
        credential: sentinels.credential,
      },
    }),
    turnEnd({ turnId: 0 }),
  ]);

  const result = run([
    "report",
    "--session",
    log,
    "--interaction",
    "int-san",
    "--ticket",
    "Agent-T1",
  ]);
  const report = assertSuccess(result);
  for (const sentinel of Object.values(sentinels)) {
    assert.ok(!result.stdout.includes(sentinel));
    assert.ok(!result.stderr.includes(sentinel));
  }
  assert.equal(report.version, 1);
  assert.deepEqual(report.interactions, ["int-san"]);
  assert.equal(report.requestCount, 1);
  assert.equal(report.totalTokens, 15);
  assert.deepEqual(report.requests[0], {
    sourceSessionId: "src-san",
    usageId: "usg-san",
    sequence: 4,
    model: "model-san",
    interactionId: "int-san",
    agentId: "main",
    turnId: "0",
    inputTokens: 12,
    outputTokens: 3,
    cacheReadTokens: 0,
    cacheWriteTokens: 0,
    reasoningTokens: 0,
    totalTokens: 15,
  });

  const badUsageStart = turnStart({ turnId: 0, interactionId: "int-san" });
  const badUsageLog = writeEvents(dir, "bad-usage.jsonl", [
    sessionStart(),
    badUsageStart,
    {
      type: "session.usage_record",
      id: autoId("u"),
      parentId: badUsageStart.id,
      data: {
        usage: {
          model: "model-san",
          inputTokens: sentinels.credential,
          outputTokens: 1,
          accounting: {
            sourceSessionId: "src-san",
            usageId: "bad",
            sequence: 0,
          },
        },
      },
    },
    assistantMessage({ turnId: 0, toolRequests: [] }),
    turnEnd({ turnId: 0 }),
  ]);
  const badUsageResult = run([
    "report",
    "--session",
    badUsageLog,
    "--interaction",
    "int-san",
  ]);
  assertFailure(badUsageResult);
  for (const sentinel of Object.values(sentinels)) {
    assert.ok(!badUsageResult.stdout.includes(sentinel));
    assert.ok(!badUsageResult.stderr.includes(sentinel));
  }

  const malformedLog = writeRaw(
    dir,
    "malformed-sentinel.jsonl",
    `{"type":"session.usage_record","data":{"prompt":"${sentinels.prompt}"\n`,
  );
  const malformedResult = run([
    "report",
    "--session",
    malformedLog,
    "--interaction",
    "int-san",
  ]);
  assertFailure(malformedResult);
  for (const sentinel of Object.values(sentinels)) {
    assert.ok(!malformedResult.stdout.includes(sentinel));
    assert.ok(!malformedResult.stderr.includes(sentinel));
  }
});

const PLAN_WITH_ALL_TABLES = [
  "# Fixture Plan",
  "",
  "Intro text stays.",
  "",
  "## Tickets",
  "",
  "### Bugs",
  "",
  "| Ticket | Status | Specification | Done on |",
  "| --- | --- | --- | --- |",
  "| [Bug-T1](tickets/done/Bug-T1.md) | done | Bug one | 2026-12-01 |",
  "| [Bug-T2](tickets/Bug-T2.md) | to-do | Bug two |  |",
  "",
  "### Development",
  "",
  "| Ticket | Status | Specification | Done on |",
  "| :--- | :---: | --- | ---: |",
  "| [Dev-T1](tickets/done/Dev-T1.md) | done | Dev one | 2026-12-02 |",
  "",
  "### Features",
  "",
  "| Ticket | Status | Specification | Done on |",
  "| ------ | ------ | ------------- | ------- |",
  "| [Feature-T1](tickets/done/Feature-T1.md) | done | Feature one | 2026-12-03 |",
  "",
  "### Optimizations",
  "",
  "| Ticket | Status | Specification | Done on |",
  "| ------ | ------ | ------------- | ------- |",
  "",
  "### Agents",
  "",
  "| Ticket | Status | Specification | Done on |",
  "| --- | --- | --- | --- |",
  "| [Agent-T1](tickets/done/Agent-T1.md) | awaiting-human | Agent one |  |",
  "",
  "Trailing note stays.",
  "",
].join("\n");

const EXPECTED_MIGRATED_PLAN = [
  "# Fixture Plan",
  "",
  "Intro text stays.",
  "",
  "## Tickets",
  "",
  "### Bugs",
  "",
  "| Ticket | Status | Specification | Done on | Tokens |",
  "| --- | --- | --- | --- | --- |",
  "| [Bug-T1](tickets/done/Bug-T1.md) | done | Bug one | 2026-12-01 | 123 |",
  "| [Bug-T2](tickets/Bug-T2.md) | to-do | Bug two |  |  |",
  "",
  "### Development",
  "",
  "| Ticket | Status | Specification | Done on | Tokens |",
  "| :--- | :---: | --- | ---: | ---: |",
  "| [Dev-T1](tickets/done/Dev-T1.md) | done | Dev one | 2026-12-02 |  |",
  "",
  "### Features",
  "",
  "| Ticket | Status | Specification | Done on | Tokens |",
  "| ------ | ------ | ------------- | ------- | ------- |",
  "| [Feature-T1](tickets/done/Feature-T1.md) | done | Feature one | 2026-12-03 |  |",
  "",
  "### Optimizations",
  "",
  "| Ticket | Status | Specification | Done on | Tokens |",
  "| ------ | ------ | ------------- | ------- | ------- |",
  "",
  "### Agents",
  "",
  "| Ticket | Status | Specification | Done on | Tokens |",
  "| --- | --- | --- | --- | --- |",
  "| [Agent-T1](tickets/done/Agent-T1.md) | awaiting-human | Agent one |  |  |",
  "",
  "Trailing note stays.",
  "",
  "## Ticket token usage",
  "",
  "| Group         | Recorded tickets | Tokens |",
  "| ------------- | ---------------- | ------ |",
  "| Bugs          | 1                | 123    |",
  "| Development   | 0                | 0      |",
  "| Features      | 0                | 0      |",
  "| Optimizations | 0                | 0      |",
  "| Agents        | 0                | 0      |",
  "| Total         | 1                | 123    |",
  "",
].join("\n");

function existingSummaryPlan() {
  return [
    "# Plan",
    "",
    "### Bugs",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "| [Bug-T1](tickets/done/Bug-T1.md) | done | Bug one | 2026-12-01 |  |",
    "",
    "### Development",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "### Features",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "| [Feature-T1](tickets/Feature-T1.md) | to-do | Feature one |  |  |",
    "",
    "### Optimizations",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "### Agents",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "## Ticket token usage",
    "",
    "| Group | Recorded tickets | Tokens |",
    "| --- | --- | --- |",
    "| Bugs | 9 | 999 |",
    "| Development | 0 | 0 |",
    "| Features | 0 | 0 |",
    "| Optimizations | 0 | 0 |",
    "| Agents | 0 | 0 |",
    "| Total | 9 | 999 |",
    "",
    "## Compliance checks",
    "",
    "Keep this section.",
    "",
  ].join("\n");
}

function plan5WithInvalidToken() {
  return [
    "# Plan",
    "",
    "### Bugs",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "| [Bug-T1](tickets/Bug-T1.md) | done | Bug one | 2026-12-01 | abc |",
    "",
    "### Development",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "### Features",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "### Optimizations",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "### Agents",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
  ].join("\n");
}

test("plan-schema-migration-and-summary", () => {
  const dir = tmpDir();
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "bug-1",
      turns: [
        {
          usages: [
            { input: 100, output: 20, sequence: 0, usageId: "b1" },
            { input: 1, output: 2, sequence: 1, usageId: "b2" },
          ],
        },
      ],
    }),
  ]);

  const planPath = writeRaw(dir, "plan.md", PLAN_WITH_ALL_TABLES);
  const result = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    sessionLog,
    "--map",
    "Bug-T1=bug-1",
  ]);
  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, "");
  assert.equal(
    result.stdout,
    `OK: Bug-T1 123 tokens (2 requests)\nOK: plan updated: ${planPath}\n`,
  );
  assert.equal(fs.readFileSync(planPath, "utf8"), EXPECTED_MIGRATED_PLAN);

  const summaryPlanPath = writeRaw(dir, "summary-plan.md", existingSummaryPlan());
  const featureSession = writeEvents(dir, "feature-session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "feature-1",
      turns: [{ input: 50, output: 5 }],
    }),
  ]);
  const summaryResult = run([
    "update-plan",
    "--plan",
    summaryPlanPath,
    "--session",
    featureSession,
    "--map",
    "Feature-T1=feature-1",
  ]);
  assert.equal(summaryResult.status, 0, summaryResult.stderr);
  const summaryPlan = fs.readFileSync(summaryPlanPath, "utf8");
  assert.ok(
    summaryPlan.includes(
      "| Group         | Recorded tickets | Tokens |\n| ------------- | ---------------- | ------ |\n| Bugs          | 0                | 0      |\n| Development   | 0                | 0      |\n| Features      | 1                | 55     |\n| Optimizations | 0                | 0      |\n| Agents        | 0                | 0      |\n| Total         | 1                | 55     |",
    ),
  );
  assert.ok(summaryPlan.endsWith("| Total         | 1                | 55     |\n\n## Compliance checks\n\nKeep this section.\n"));
  assert.ok(
    summaryPlan.startsWith(
      "# Plan\n\n### Bugs\n",
    ),
  );

  const failureCases = [
    PLAN_WITH_ALL_TABLES.replace("### Agents\n", ""),
    `${PLAN_WITH_ALL_TABLES}\n### Bugs\n`,
    PLAN_WITH_ALL_TABLES.replace(
      "| [Bug-T2](tickets/Bug-T2.md) | to-do | Bug two |  |\n",
      "| [Bug-T2](tickets/Bug-T2.md) | to-do | Bug two |  |\n\n| Ticket | Status | Specification | Done on |\n| --- | --- | --- | --- |\n",
    ),
    PLAN_WITH_ALL_TABLES.replace(
      "| Ticket | Status | Specification | Done on |",
      "| Ticket | Status | Specification | Tokens |",
    ),
    PLAN_WITH_ALL_TABLES.replace(
      "| Ticket | Status | Specification | Done on |",
      "| Ticket | Status | Specification | Tokens | Done on |",
    ),
    PLAN_WITH_ALL_TABLES.replace(
      "| --- | --- | --- | --- |",
      "| -- | --- | --- | --- |",
    ),
    PLAN_WITH_ALL_TABLES.replace(
      "| [Bug-T1](tickets/done/Bug-T1.md) | done | Bug one | 2026-12-01 |",
      "| [Bug-T1](tickets/done/Bug-T1.md) | done | Bug one |",
    ),
    PLAN_WITH_ALL_TABLES.replace(
      "| done | Bug one |",
      "| finished | Bug one |",
    ),
    PLAN_WITH_ALL_TABLES.replace("2026-12-01", "2026/12/01"),
    PLAN_WITH_ALL_TABLES.replace(
      "[Dev-T1](tickets/done/Dev-T1.md)",
      "[Bug-T1](tickets/done/Bug-T1.md)",
    ),
    plan5WithInvalidToken(),
    `${existingSummaryPlan()}\n## Ticket token usage\n`,
    existingSummaryPlan().replace(
      "\n\n## Compliance checks",
      "\nUnexpected prose\n\n## Compliance checks",
    ),
    existingSummaryPlan().replace("| Features | 0 | 0 |", "| Feature | 0 | 0 |"),
    existingSummaryPlan().replace("| Bugs | 9 | 999 |", "| Bugs | 9 |"),
  ];

  for (const fixture of failureCases) {
    const failPlanPath = writeRaw(dir, "bad-plan.md", fixture);
    const before = fs.readFileSync(failPlanPath);
    assertFailure(
      run([
        "update-plan",
        "--plan",
        failPlanPath,
        "--session",
        sessionLog,
        "--map",
        "Bug-T1=bug-1",
      ]),
    );
    assert.deepEqual(fs.readFileSync(failPlanPath), before);
  }
});

test("plan-explicit-backfill-and-idempotence", () => {
  const dir = tmpDir();
  const planText = [
    "# Plan",
    "",
    "### Bugs",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "| [Bug-T1](tickets/done/Bug-T1.md) | done | Bug one | 2026-12-01 |  12  |",
    "| [Bug-T2](tickets/Bug-T2.md) | done | Bug two | 2026-12-02 |  |",
    "| [Bug-T3](tickets/Bug-T3.md) | in-progress | Bug three |  |  |",
    "| [Bug-T4](tickets/done/Bug-T4.md) | done | Bug four | 2026-12-04 |  77  |",
    "",
    "### Development",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "### Features",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "### Optimizations",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
    "### Agents",
    "",
    "| Ticket | Status | Specification | Done on | Tokens |",
    "| --- | --- | --- | --- | --- |",
    "",
  ].join("\n");
  const planPath = writeRaw(dir, "plan.md", planText);
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "i1",
      turns: [{ input: 20, output: 5 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i2",
      turns: [{ input: 15, output: 5 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i3",
      turns: [{ input: 25, output: 5 }],
    }),
  ]);

  const args = [
    "update-plan",
    "--plan",
    planPath,
    "--session",
    sessionLog,
    "--map",
    "Bug-T1=i1,i2",
    "--map",
    "Bug-T3=i3",
  ];
  const first = run(args);
  assert.equal(first.status, 0, first.stderr);
  assert.equal(
    first.stdout,
    `OK: Bug-T1 45 tokens (2 requests)\nOK: Bug-T3 30 tokens (1 requests)\nOK: plan updated: ${planPath}\n`,
  );
  const afterFirst = fs.readFileSync(planPath, "utf8");
  assert.ok(
    afterFirst.includes(
      "| [Bug-T1](tickets/done/Bug-T1.md) | done | Bug one | 2026-12-01 |  45  |",
    ),
  );
  assert.ok(
    afterFirst.includes(
      "| [Bug-T2](tickets/Bug-T2.md) | done | Bug two | 2026-12-02 |  |",
    ),
  );
  assert.ok(
    afterFirst.includes(
      "| [Bug-T3](tickets/Bug-T3.md) | in-progress | Bug three |  | 30 |",
    ),
  );
  assert.ok(
    afterFirst.includes(
      "| [Bug-T4](tickets/done/Bug-T4.md) | done | Bug four | 2026-12-04 |  77  |",
    ),
  );
  assert.ok(
    afterFirst.includes(
      "| Bugs          | 3                | 152    |\n| Development   | 0                | 0      |\n| Features      | 0                | 0      |\n| Optimizations | 0                | 0      |\n| Agents        | 0                | 0      |\n| Total         | 3                | 152    |",
    ),
  );

  const second = run(args);
  assert.equal(second.status, 0, second.stderr);
  assert.equal(
    second.stdout,
    `OK: Bug-T1 45 tokens (2 requests)\nOK: Bug-T3 30 tokens (1 requests)\nOK: plan unchanged: ${planPath}\n`,
  );
  assert.equal(fs.readFileSync(planPath, "utf8"), afterFirst);

  const invalidPlanPath = writeRaw(
    dir,
    "invalid-plan.md",
    planText.replace(
      "| [Bug-T4](tickets/done/Bug-T4.md) | done | Bug four | 2026-12-04 |  77  |",
      "| [Bug-T4](tickets/done/Bug-T4.md) | done | Bug four | 2026-12-04 |  abc  |",
    ),
  );
  const invalidBefore = fs.readFileSync(invalidPlanPath);
  assertFailure(
    run([
      "update-plan",
      "--plan",
      invalidPlanPath,
      "--session",
      sessionLog,
      "--map",
      "Bug-T1=i1,i2",
    ]),
  );
  assert.deepEqual(fs.readFileSync(invalidPlanPath), invalidBefore);

  const missingPlanPath = writeRaw(dir, "missing-ticket-plan.md", planText);
  const missingBefore = fs.readFileSync(missingPlanPath);
  assertFailure(
    run([
      "update-plan",
      "--plan",
      missingPlanPath,
      "--session",
      sessionLog,
      "--map",
      "Dev-T9=i1",
    ]),
  );
  assert.deepEqual(fs.readFileSync(missingPlanPath), missingBefore);

  const noRequestsPlanPath = writeRaw(dir, "no-requests-plan.md", planText);
  const noRequestsBefore = fs.readFileSync(noRequestsPlanPath);
  assertFailure(
    run([
      "update-plan",
      "--plan",
      noRequestsPlanPath,
      "--session",
      sessionLog,
      "--map",
      "Bug-T1=does-not-exist",
    ]),
  );
  assert.deepEqual(fs.readFileSync(noRequestsPlanPath), noRequestsBefore);
});

test("documented-cli-workflow", () => {
  const dir = tmpDir();
  const planPath = writeRaw(dir, "plan.md", simplePlan4());
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "i1",
      turns: [{ input: 10, output: 1 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i2",
      turns: [{ input: 20, output: 2 }],
    }),
  ]);
  const beforePlan = fs.readFileSync(planPath);
  const beforeEntries = fs.readdirSync(dir).sort();

  const reportResult = run([
    "report",
    "--session",
    sessionLog,
    "--session",
    sessionLog,
    "--interaction",
    "i1",
    "--interaction",
    "i2",
    "--ticket",
    "Bug-T1",
  ]);
  const report = assertSuccess(reportResult);
  assert.equal(report.ticket, "Bug-T1");
  assert.deepEqual(report.interactions, ["i1", "i2"]);
  assert.equal(report.requestCount, 2);
  assert.equal(report.totalTokens, 33);
  assert.deepEqual(fs.readFileSync(planPath), beforePlan);
  assert.deepEqual(fs.readdirSync(dir).sort(), beforeEntries);

  const usageErrorCases = [
    [],
    ["bogus"],
    ["report", "--session", sessionLog],
    ["report", "--session", sessionLog, "--interaction", "i1", "--plan", planPath],
    ["report", "--session", sessionLog, "--interaction", "i1", "--ticket", "Agent-T1", "--ticket", "Agent-T2"],
    ["update-plan", "--plan", planPath, "--session", sessionLog],
    ["update-plan", "--plan", planPath, "--plan", planPath, "--session", sessionLog, "--map", "Bug-T1=i1"],
    ["update-plan", "--plan", planPath, "--session", sessionLog, "--map", "Bad=i1"],
    ["update-plan", "--plan", planPath, "--session", sessionLog, "--map", "Bug-T1="],
    ["report", "--session"],
  ];
  for (const args of usageErrorCases) {
    assertFailure(run(args), { usage: true });
  }

  assertFailure(
    run([
      "report",
      "--session",
      path.join(dir, "missing.jsonl"),
      "--interaction",
      "i1",
    ]),
  );

  const updateResult = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    sessionLog,
    "--map",
    "Bug-T1=i1",
    "--map",
    "Dev-T1=i2",
  ]);
  assert.equal(updateResult.status, 0, updateResult.stderr);
  assert.equal(updateResult.stderr, "");
  assert.equal(
    updateResult.stdout,
    `OK: Bug-T1 11 tokens (1 requests)\nOK: Dev-T1 22 tokens (1 requests)\nOK: plan updated: ${planPath}\n`,
  );
  const afterUpdate = fs.readFileSync(planPath, "utf8");
  assert.ok(
    afterUpdate.includes(
      "| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug one |  | 11 |",
    ),
  );
  assert.ok(
    afterUpdate.includes(
      "| [Dev-T1](tickets/Dev-T1.md) | to-do | Dev one |  | 22 |",
    ),
  );
  assert.ok(
    afterUpdate.includes(
      "| Bugs          | 1                | 11     |\n| Development   | 1                | 22     |\n| Features      | 0                | 0      |\n| Optimizations | 0                | 0      |\n| Agents        | 0                | 0      |\n| Total         | 2                | 33     |",
    ),
  );
  assert.ok(
    afterUpdate.includes(
      "| Ticket | Status | Specification | Done on | Tokens |\n| --- | --- | --- | --- | --- |",
    ),
  );

  const repeatResult = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    sessionLog,
    "--map",
    "Bug-T1=i1",
    "--map",
    "Dev-T1=i2",
  ]);
  assert.equal(repeatResult.status, 0, repeatResult.stderr);
  assert.equal(
    repeatResult.stdout,
    `OK: Bug-T1 11 tokens (1 requests)\nOK: Dev-T1 22 tokens (1 requests)\nOK: plan unchanged: ${planPath}\n`,
  );
  assert.equal(fs.readFileSync(planPath, "utf8"), afterUpdate);
});

test("token-usage-record-mode: report and update-plan consume lifecycle records", () => {
  const dir = tmpDir();
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "i1",
      turns: [{ input: 10, output: 5 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i2",
      turns: [{ input: 20, output: 2 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i3",
      turns: [{ input: 7, output: 3 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i-other",
      turns: [{ input: 9000, output: 9000 }],
    }),
  ]);
  const runA = writeUsageRun(
    dir,
    "run-a",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["i1"], ["i1", "i2"]),
  );
  const runB = writeUsageRun(
    dir,
    "run-b",
    makeUsageRunRecords(sessionLog, "Dev-T1", ["i3"], ["i3"]),
  );
  const planText = simplePlan4();
  const planExplicit = writeRaw(dir, "plan-explicit.md", planText);
  const planRecord = writeRaw(dir, "plan-record.md", planText);
  const planMultiExplicit = writeRaw(dir, "plan-multi-explicit.md", planText);
  const planMultiRecord = writeRaw(dir, "plan-multi-record.md", planText);
  const beforeRunA = snapshotDirFiles(runA);
  const beforeRunB = snapshotDirFiles(runB);
  const beforePlanRecord = fs.readFileSync(planRecord);

  const explicitReport = assertSuccess(
    run([
      "report",
      "--session",
      sessionLog,
      "--interaction",
      "i1",
      "--interaction",
      "i2",
      "--ticket",
      "Bug-T1",
    ]),
  );
  const recordReport = assertSuccess(run(["report", "--run", runA]));
  assert.deepEqual(recordReport, explicitReport);
  assert.equal(recordReport.ticket, "Bug-T1");
  assert.deepEqual(recordReport.interactions, ["i1", "i2"]);
  assert.equal(recordReport.requestCount, 2);
  assert.equal(recordReport.totalTokens, 37);
  assert.deepEqual(snapshotDirFiles(runA), beforeRunA);
  assert.deepEqual(snapshotDirFiles(runB), beforeRunB);
  assert.deepEqual(fs.readFileSync(planRecord), beforePlanRecord);

  const explicitUpdate = run([
    "update-plan",
    "--plan",
    planExplicit,
    "--session",
    sessionLog,
    "--map",
    "Bug-T1=i1,i2",
  ]);
  const recordUpdate = run([
    "update-plan",
    "--plan",
    planRecord,
    "--run",
    runA,
  ]);
  assert.equal(explicitUpdate.status, 0, explicitUpdate.stderr);
  assert.equal(recordUpdate.status, 0, recordUpdate.stderr);
  assert.equal(explicitUpdate.stderr, "");
  assert.equal(recordUpdate.stderr, "");
  assert.equal(
    explicitUpdate.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: plan updated: ${planExplicit}\n`,
  );
  assert.equal(
    recordUpdate.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: plan updated: ${planRecord}\n`,
  );
  const afterPlanRecord = fs.readFileSync(planRecord);
  assert.deepEqual(afterPlanRecord, fs.readFileSync(planExplicit));

  const repeat = run(["update-plan", "--plan", planRecord, "--run", runA]);
  assert.equal(repeat.status, 0, repeat.stderr);
  assert.equal(
    repeat.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: plan unchanged: ${planRecord}\n`,
  );
  assert.deepEqual(fs.readFileSync(planRecord), afterPlanRecord);

  const explicitMulti = run([
    "update-plan",
    "--plan",
    planMultiExplicit,
    "--session",
    sessionLog,
    "--map",
    "Bug-T1=i1,i2",
    "--map",
    "Dev-T1=i3",
  ]);
  const recordMulti = run([
    "update-plan",
    "--plan",
    planMultiRecord,
    "--run",
    runA,
    "--run",
    runB,
  ]);
  assert.equal(explicitMulti.status, 0, explicitMulti.stderr);
  assert.equal(recordMulti.status, 0, recordMulti.stderr);
  assert.equal(
    recordMulti.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: Dev-T1 10 tokens (1 requests)\nOK: plan updated: ${planMultiRecord}\n`,
  );
  assert.equal(
    explicitMulti.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: Dev-T1 10 tokens (1 requests)\nOK: plan updated: ${planMultiExplicit}\n`,
  );
  assert.deepEqual(
    fs.readFileSync(planMultiRecord),
    fs.readFileSync(planMultiExplicit),
  );
  const multiText = fs.readFileSync(planMultiRecord, "utf8");
  assert.ok(
    multiText.includes(
      "| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug one |  | 37 |",
    ),
  );
  assert.ok(
    multiText.includes(
      "| [Dev-T1](tickets/Dev-T1.md) | to-do | Dev one |  | 10 |",
    ),
  );
});

test("token-usage-record-fail-closed: invalid records fail without plan writes", () => {
  const fixture = () => {
    const dir = tmpDir();
    const sessionLog = writeEvents(dir, "session.jsonl", [
      sessionStart(),
      ...mainInteractionEvents({
        interactionId: "i1",
        turns: [{ input: 10, output: 5 }],
      }),
      ...mainInteractionEvents({
        interactionId: "i2",
        turns: [{ input: 20, output: 2 }],
      }),
    ]);
    const planPath = writeRaw(dir, "plan.md", simplePlan4());
    return { dir, sessionLog, planPath };
  };
  const checkCase = (label, makeRecords, pattern) => {
    const { dir, sessionLog, planPath } = fixture();
    const runDir = writeUsageRun(
      dir,
      label,
      makeRecords(sessionLog, dir),
    );
    const before = fs.readFileSync(planPath);
    const reportResult = run(["report", "--run", runDir]);
    assertFailure(reportResult);
    assert.match(reportResult.stderr, pattern);
    const updateResult = run([
      "update-plan",
      "--plan",
      planPath,
      "--run",
      runDir,
    ]);
    assertFailure(updateResult);
    assert.match(updateResult.stderr, pattern);
    assert.deepEqual(fs.readFileSync(planPath), before);
  };
  const validStart = (sessionLog, overrides = {}) => ({
    ticketId: "Bug-T1",
    sessionLogPath: sessionLog,
    interactionIds: ["i1"],
    ...overrides,
  });
  const validCompletion = (sessionLog, overrides = {}) => ({
    ticketId: "Bug-T1",
    sessionLogPath: sessionLog,
    interactionIds: ["i1", "i2"],
    ...overrides,
  });

  checkCase(
    "missing-start",
    (sessionLog) => ({ completion: validCompletion(sessionLog) }),
    /missing start run record/,
  );
  checkCase(
    "missing-completion",
    (sessionLog) => ({ start: validStart(sessionLog) }),
    /missing completion run record/,
  );
  checkCase(
    "malformed-json",
    (sessionLog) => ({ start: "{", completion: validCompletion(sessionLog) }),
    /malformed JSON/,
  );
  checkCase(
    "missing-key",
    (sessionLog) => ({
      start: { ticketId: "Bug-T1", sessionLogPath: sessionLog },
      completion: validCompletion(sessionLog),
    }),
    /must have exactly the keys/,
  );
  checkCase(
    "extra-key",
    (sessionLog) => ({
      start: { ...validStart(sessionLog), extra: true },
      completion: validCompletion(sessionLog),
    }),
    /must have exactly the keys/,
  );
  checkCase(
    "invalid-utf8",
    (sessionLog) => ({
      start: Buffer.concat([
        Buffer.from('{"ticketId":"Bug-T1","sessionLogPath":"'),
        Buffer.from([0xff]),
        Buffer.from('","interactionIds":["i1"]}\n'),
      ]),
      completion: validCompletion(sessionLog),
    }),
    /not valid UTF-8/,
  );
  for (const [label, overrides] of [
    ["ticket-number", { ticketId: 7 }],
    ["ticket-invalid", { ticketId: "Bad" }],
    ["ticket-zero", { ticketId: "Agent-T0" }],
    ["session-number", { sessionLogPath: 7 }],
    ["session-empty", { sessionLogPath: "" }],
    ["interactions-type", { interactionIds: "i1" }],
    ["interactions-empty-array", { interactionIds: [] }],
    ["interactions-nonstring", { interactionIds: ["i1", 2] }],
    ["interactions-empty-value", { interactionIds: [""] }],
    ["interactions-duplicate", { interactionIds: ["i1", "i1"] }],
  ]) {
    checkCase(
      label,
      (sessionLog) => ({
        start: validStart(sessionLog, overrides),
        completion: validCompletion(sessionLog),
      }),
      /FAIL: /,
    );
  }
  checkCase(
    "ticket-mismatch",
    (sessionLog) => ({
      start: validStart(sessionLog),
      completion: validCompletion(sessionLog, { ticketId: "Dev-T1" }),
    }),
    /disagree on ticketId/,
  );
  checkCase(
    "session-mismatch",
    (sessionLog) => ({
      start: validStart(sessionLog),
      completion: validCompletion(sessionLog, {
        sessionLogPath: `${sessionLog}.other`,
      }),
    }),
    /disagree on sessionLogPath/,
  );
  checkCase(
    "drops-start-interaction",
    (sessionLog) => ({
      start: validStart(sessionLog, { interactionIds: ["i1", "i2"] }),
      completion: validCompletion(sessionLog, { interactionIds: ["i1"] }),
    }),
    /drops start interaction i2/,
  );

  {
    const { dir, sessionLog, planPath } = fixture();
    const runDir = path.join(dir, "non-regular");
    fs.mkdirSync(runDir);
    fs.mkdirSync(path.join(runDir, "token-usage.start.json"));
    writeRecordFile(
      path.join(runDir, "token-usage.json"),
      validCompletion(sessionLog),
    );
    const before = fs.readFileSync(planPath);
    const reportResult = run(["report", "--run", runDir]);
    assertFailure(reportResult);
    assert.match(reportResult.stderr, /not a regular file/);
    const updateResult = run([
      "update-plan",
      "--plan",
      planPath,
      "--run",
      runDir,
    ]);
    assertFailure(updateResult);
    assert.match(updateResult.stderr, /not a regular file/);
    assert.deepEqual(fs.readFileSync(planPath), before);
  }

  if (typeof process.getuid === "function" && process.getuid() !== 0) {
    const { dir, sessionLog, planPath } = fixture();
    const runDir = writeUsageRun(dir, "unreadable", {
      start: validStart(sessionLog),
      completion: validCompletion(sessionLog),
    });
    const record = path.join(runDir, "token-usage.start.json");
    fs.chmodSync(record, 0);
    const before = fs.readFileSync(planPath);
    const reportResult = run(["report", "--run", runDir]);
    assertFailure(reportResult);
    assert.match(reportResult.stderr, /cannot read start run record/);
    const updateResult = run([
      "update-plan",
      "--plan",
      planPath,
      "--run",
      runDir,
    ]);
    assertFailure(updateResult);
    assert.match(updateResult.stderr, /cannot read start run record/);
    assert.deepEqual(fs.readFileSync(planPath), before);
    fs.chmodSync(record, 0o600);
  }

  {
    const { dir, planPath } = fixture();
    const missingSession = path.join(dir, "missing.jsonl");
    const missingRun = writeUsageRun(dir, "missing-session", {
      start: validStart(missingSession),
      completion: validCompletion(missingSession),
    });
    const directoryRun = writeUsageRun(dir, "directory-session", {
      start: validStart(dir),
      completion: validCompletion(dir),
    });
    const badSession = writeRaw(dir, "bad-session.jsonl", "{\n");
    const malformedRun = writeUsageRun(dir, "malformed-session", {
      start: validStart(badSession),
      completion: validCompletion(badSession),
    });
    const before = fs.readFileSync(planPath);
    for (const [runDir, pattern] of [
      [missingRun, /cannot read session file/],
      [directoryRun, /session path is a directory/],
      [malformedRun, /malformed JSONL record/],
    ]) {
      const reportResult = run(["report", "--run", runDir]);
      assertFailure(reportResult);
      assert.match(reportResult.stderr, pattern);
      const updateResult = run([
        "update-plan",
        "--plan",
        planPath,
        "--run",
        runDir,
      ]);
      assertFailure(updateResult);
      assert.match(updateResult.stderr, pattern);
      assert.deepEqual(fs.readFileSync(planPath), before);
    }
  }
});

test("token-usage-record-fail-closed: multi-record conflicts and mixed modes fail", () => {
  const dir = tmpDir();
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "i1",
      turns: [{ input: 10, output: 5 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i2",
      turns: [{ input: 20, output: 2 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i3",
      turns: [{ input: 7, output: 3 }],
    }),
  ]);
  const planPath = writeRaw(dir, "plan.md", simplePlan4());
  const runA = writeUsageRun(
    dir,
    "run-a",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["i1"], ["i1", "i2"]),
  );
  const runB = writeUsageRun(
    dir,
    "run-b",
    makeUsageRunRecords(sessionLog, "Dev-T1", ["i2"], ["i2", "i3"]),
  );
  const duplicateTicket = writeUsageRun(
    dir,
    "run-dup",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["i3"], ["i3"]),
  );
  const missingTicket = writeUsageRun(
    dir,
    "run-missing-ticket",
    makeUsageRunRecords(sessionLog, "Agent-T99", ["i1"], ["i1"]),
  );
  const assertUpdateFails = (args, pattern) => {
    const before = fs.readFileSync(planPath);
    const result = run(args);
    assertFailure(result);
    assert.match(result.stderr, pattern);
    assert.deepEqual(fs.readFileSync(planPath), before);
  };
  assertUpdateFails(
    ["update-plan", "--plan", planPath, "--run", runA, "--run", duplicateTicket],
    /duplicate ticketId in run records: Bug-T1/,
  );
  assertUpdateFails(
    ["update-plan", "--plan", planPath, "--run", runA, "--run", runA],
    /duplicate ticketId in run records: Bug-T1/,
  );
  assertUpdateFails(
    ["update-plan", "--plan", planPath, "--run", runA, "--run", runB],
    /shared interaction mapped to multiple tickets: i2/,
  );
  assertUpdateFails(
    ["update-plan", "--plan", planPath, "--run", missingTicket],
    /mapped ticket is not in the plan ticket tables: Agent-T99/,
  );
  const reportMissing = run(["report", "--run", missingTicket]);
  assert.equal(reportMissing.status, 0, reportMissing.stderr);
  assert.equal(JSON.parse(reportMissing.stdout).ticket, "Agent-T99");

  const usageCases = [
    ["report", "--run", runA, "--session", sessionLog],
    ["report", "--run", runA, "--interaction", "i1"],
    ["report", "--run", runA, "--ticket", "Bug-T1"],
    ["report", "--run", runA, "--run", runA],
    ["report", "--run"],
    ["update-plan", "--plan", planPath, "--run", runA, "--session", sessionLog],
    ["update-plan", "--plan", planPath, "--run", runA, "--map", "Bug-T1=i1"],
    ["update-plan", "--plan", planPath, "--run"],
    ["update-plan", "--run", runA],
  ];
  const before = fs.readFileSync(planPath);
  for (const args of usageCases) {
    assertFailure(run(args), { usage: true });
    assert.deepEqual(fs.readFileSync(planPath), before);
  }

  const validReport = assertSuccess(run(["report", "--run", runA]));
  assert.equal(validReport.ticket, "Bug-T1");
  const validUpdate = run(["update-plan", "--plan", planPath, "--run", runA]);
  assert.equal(validUpdate.status, 0, validUpdate.stderr);
  assert.match(
    validUpdate.stdout,
    /^OK: Bug-T1 37 tokens \(2 requests\)\nOK: plan updated:/,
  );
  const explicitValid = assertSuccess(
    run([
      "report",
      "--session",
      sessionLog,
      "--interaction",
      "i1",
      "--interaction",
      "i2",
      "--ticket",
      "Bug-T1",
    ]),
  );
  assert.deepEqual(validReport, explicitValid);
});

test("no-inference-record-attribution: record fields alone attribute usage", () => {
  const dir = tmpDir();
  const sessionEvents = [
    {
      type: "session.start",
      id: autoId("start"),
      data: { version: 1, ticketId: "Agent-T99", cwd: "/work/Dev-T99" },
      timestamp: "2026-12-16T00:00:00Z",
      cwd: "/work/Dev-T99",
    },
    userMessage({
      interactionId: "int-record",
      content: "Agent-T99 Bug-T2 Dev-T1 int-other",
    }),
    ...mainInteractionEvents({
      interactionId: "int-record",
      source: "src-record",
      model: "Agent-T99-model",
      turns: [
        {
          input: 11,
          output: 2,
          content: "Agent-T99 Bug-T2 int-other",
        },
      ],
    }),
    ...mainInteractionEvents({
      interactionId: "int-other",
      source: "src-other",
      model: "Bug-T1-model",
      turns: [{ input: 1000, output: 1000, content: "Bug-T1 int-record" }],
    }),
    ...mainInteractionEvents({
      interactionId: "Agent-T99",
      source: "src-agent",
      model: "Dev-T1-model",
      turns: [{ input: 500, output: 500 }],
    }),
  ].map((event) => ({
    ...event,
    timestamp: "2026-12-16T01:02:03Z",
    cwd: "/work/Agent-T99",
  }));
  const sessionLog = writeEvents(dir, "session.jsonl", sessionEvents);
  const runDir = writeUsageRun(
    dir,
    "Agent-T99-20261216-1200",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["int-record"], ["int-record"]),
  );
  const workDir = path.join(dir, "Agent-T99-work");
  fs.mkdirSync(workDir);

  const report = assertSuccess(run(["report", "--run", runDir], { cwd: workDir }));
  assert.equal(report.ticket, "Bug-T1");
  assert.deepEqual(report.interactions, ["int-record"]);
  assert.equal(report.requestCount, 1);
  assert.equal(report.totalTokens, 13);
  assert.equal(report.requests.length, 1);
  assert.equal(report.requests[0].interactionId, "int-record");
  assert.equal(report.requests[0].agentId, "main");
  assert.equal(report.requests[0].model, "Agent-T99-model");
  assert.deepEqual(
    report.models.map((model) => model.model),
    ["Agent-T99-model"],
  );
  assert.equal(report.models[0].totalTokens, 13);

  const planPath = writeRaw(
    dir,
    "plan.md",
    simplePlan4()
      .replace("Bug one", "Agent-T99 int-other")
      .replace("Dev one", "Bug-T1 int-record"),
  );
  const update = run(["update-plan", "--plan", planPath, "--run", runDir], {
    cwd: workDir,
  });
  assert.equal(update.status, 0, update.stderr);
  assert.equal(
    update.stdout,
    `OK: Bug-T1 13 tokens (1 requests)\nOK: plan updated: ${planPath}\n`,
  );
  const planText = fs.readFileSync(planPath, "utf8");
  assert.ok(
    planText.includes(
      "| [Bug-T1](tickets/Bug-T1.md) | to-do | Agent-T99 int-other |  | 13 |",
    ),
  );
  assert.ok(
    planText.includes(
      "| [Dev-T1](tickets/Dev-T1.md) | to-do | Bug-T1 int-record |  |  |",
    ),
  );

  const startOnly = makeUsageRunRecords(
    sessionLog,
    "Bug-T1",
    ["int-record"],
    ["int-record"],
  ).start;
  const badRun = writeUsageRun(dir, "Agent-T99-bad", { start: startOnly });
  const badReport = run(["report", "--run", badRun], { cwd: workDir });
  assertFailure(badReport);
  assert.match(badReport.stderr, /missing completion run record/);
  const before = fs.readFileSync(planPath);
  const badUpdate = run(["update-plan", "--plan", planPath, "--run", badRun], {
    cwd: workDir,
  });
  assertFailure(badUpdate);
  assert.match(badUpdate.stderr, /missing completion run record/);
  assert.deepEqual(fs.readFileSync(planPath), before);
});

test("documented-run-record-workflow: report and update-plan accept documented --run forms", () => {
  const dir = tmpDir();
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "int-1",
      turns: [{ input: 3, output: 4 }],
    }),
  ]);
  const runDir = writeUsageRun(
    dir,
    "Agent-T84-20261216-151235",
    makeUsageRunRecords(sessionLog, "Agent-T84", ["int-1"], ["int-1"]),
  );
  const planPath = writeRaw(
    dir,
    "plan.md",
    simplePlan4().replace(
      "[Bug-T1](tickets/Bug-T1.md) | to-do | Bug one",
      "[Agent-T84](tickets/Agent-T84.md) | to-do | Agent one",
    ),
  );
  const report = assertSuccess(run(["report", "--run", runDir]));
  assert.equal(report.ticket, "Agent-T84");
  assert.deepEqual(report.interactions, ["int-1"]);
  assert.equal(report.totalTokens, 7);
  const update = run(["update-plan", "--plan", planPath, "--run", runDir]);
  assert.equal(update.status, 0, update.stderr);
  assert.equal(
    update.stdout,
    `OK: Agent-T84 7 tokens (1 requests)\nOK: plan updated: ${planPath}\n`,
  );
  assertFailure(run(["report", "--run", runDir, "--ticket", "Agent-T84"]), {
    usage: true,
  });
});

test("manual-run-record-consumption: manual records match explicit inputs and stay read-only", () => {
  const dir = tmpDir();
  const sessionLog = writeEvents(dir, "manual-session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "i1",
      turns: [{ input: 10, output: 5 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i2",
      turns: [{ input: 20, output: 2 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i3",
      turns: [{ input: 7, output: 3 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i-other",
      turns: [{ input: 9000, output: 9000 }],
    }),
  ]);
  const runA = writeUsageRun(
    dir,
    "Bug-T1-20261216-1200",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["i1"], ["i1", "i2"]),
  );
  const runB = writeUsageRun(
    dir,
    "Dev-T1-20261216-1201",
    makeUsageRunRecords(sessionLog, "Dev-T1", ["i3"], ["i3"]),
  );
  const planText = simplePlan4();
  const planExplicit = writeRaw(dir, "manual-plan-explicit.md", planText);
  const planRecord = writeRaw(dir, "manual-plan-record.md", planText);
  const planMultiExplicit = writeRaw(
    dir,
    "manual-plan-multi-explicit.md",
    planText,
  );
  const planMultiRecord = writeRaw(dir, "manual-plan-multi-record.md", planText);
  const beforeA = snapshotDirFiles(runA);
  const beforeB = snapshotDirFiles(runB);
  const beforePlanRecord = fs.readFileSync(planRecord);

  const explicitReport = assertSuccess(
    run([
      "report",
      "--session",
      sessionLog,
      "--interaction",
      "i1",
      "--interaction",
      "i2",
      "--ticket",
      "Bug-T1",
    ]),
  );
  const recordReport = assertSuccess(run(["report", "--run", runA]));
  assert.deepEqual(recordReport, explicitReport);
  assert.equal(recordReport.ticket, "Bug-T1");
  assert.deepEqual(recordReport.interactions, ["i1", "i2"]);
  assert.equal(recordReport.requestCount, 2);
  assert.equal(recordReport.totalTokens, 37);
  assert.deepEqual(snapshotDirFiles(runA), beforeA);
  assert.deepEqual(snapshotDirFiles(runB), beforeB);
  assert.deepEqual(fs.readFileSync(planRecord), beforePlanRecord);

  const explicitUpdate = run([
    "update-plan",
    "--plan",
    planExplicit,
    "--session",
    sessionLog,
    "--map",
    "Bug-T1=i1,i2",
  ]);
  const recordUpdate = run([
    "update-plan",
    "--plan",
    planRecord,
    "--run",
    runA,
  ]);
  assert.equal(explicitUpdate.status, 0, explicitUpdate.stderr);
  assert.equal(recordUpdate.status, 0, recordUpdate.stderr);
  assert.equal(explicitUpdate.stderr, "");
  assert.equal(recordUpdate.stderr, "");
  assert.equal(
    explicitUpdate.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: plan updated: ${planExplicit}\n`,
  );
  assert.equal(
    recordUpdate.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: plan updated: ${planRecord}\n`,
  );
  const afterPlanRecord = fs.readFileSync(planRecord);
  assert.deepEqual(afterPlanRecord, fs.readFileSync(planExplicit));
  assert.deepEqual(snapshotDirFiles(runA), beforeA);

  const repeat = run(["update-plan", "--plan", planRecord, "--run", runA]);
  assert.equal(repeat.status, 0, repeat.stderr);
  assert.equal(
    repeat.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: plan unchanged: ${planRecord}\n`,
  );
  assert.deepEqual(fs.readFileSync(planRecord), afterPlanRecord);

  const explicitMulti = run([
    "update-plan",
    "--plan",
    planMultiExplicit,
    "--session",
    sessionLog,
    "--map",
    "Bug-T1=i1,i2",
    "--map",
    "Dev-T1=i3",
  ]);
  const recordMulti = run([
    "update-plan",
    "--plan",
    planMultiRecord,
    "--run",
    runA,
    "--run",
    runB,
  ]);
  assert.equal(explicitMulti.status, 0, explicitMulti.stderr);
  assert.equal(recordMulti.status, 0, recordMulti.stderr);
  assert.equal(
    explicitMulti.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: Dev-T1 10 tokens (1 requests)\nOK: plan updated: ${planMultiExplicit}\n`,
  );
  assert.equal(
    recordMulti.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: Dev-T1 10 tokens (1 requests)\nOK: plan updated: ${planMultiRecord}\n`,
  );
  assert.deepEqual(
    fs.readFileSync(planMultiRecord),
    fs.readFileSync(planMultiExplicit),
  );
  assert.deepEqual(snapshotDirFiles(runA), beforeA);
  assert.deepEqual(snapshotDirFiles(runB), beforeB);

  const incomplete = writeUsageRun(dir, "Agent-T85-20261216-1202", {
    start: makeUsageRunRecords(sessionLog, "Agent-T85", ["i1"], ["i1"]).start,
  });
  const beforePlan = fs.readFileSync(planMultiRecord);
  const badReport = run(["report", "--run", incomplete]);
  assertFailure(badReport);
  assert.match(badReport.stderr, /missing completion run record/);
  const badUpdate = run([
    "update-plan",
    "--plan",
    planMultiRecord,
    "--run",
    incomplete,
  ]);
  assertFailure(badUpdate);
  assert.match(badUpdate.stderr, /missing completion run record/);
  assert.deepEqual(fs.readFileSync(planMultiRecord), beforePlan);
});

test("manual-run-record-no-inference: manual records attribute only explicit fields", () => {
  const dir = tmpDir();
  const sessionEvents = [
    {
      type: "session.start",
      id: autoId("start"),
      data: { version: 1, ticketId: "Agent-T99" },
    },
    userMessage({
      interactionId: "int-manual",
      content: "Agent-T85 Bug-T2 Dev-T1 int-other",
    }),
    ...mainInteractionEvents({
      interactionId: "int-manual",
      source: "src-manual",
      model: "Agent-T85-model",
      turns: [
        {
          input: 11,
          output: 2,
          content: "Agent-T99 Bug-T2 int-other",
        },
      ],
    }),
    ...mainInteractionEvents({
      interactionId: "int-other",
      source: "src-other",
      model: "Bug-T1-model",
      turns: [{ input: 1000, output: 1000, content: "Bug-T1 int-manual" }],
    }),
    ...mainInteractionEvents({
      interactionId: "Agent-T85",
      source: "src-agent",
      model: "Dev-T1-model",
      turns: [{ input: 500, output: 500 }],
    }),
  ].map((event) => ({
    ...event,
    timestamp: "2026-12-16T01:02:03Z",
    cwd: "/work/Agent-T85",
  }));
  const sessionLog = writeEvents(dir, "session.jsonl", sessionEvents);
  const runDir = writeUsageRun(
    dir,
    "Agent-T85-20261216-1200",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["int-manual"], ["int-manual"]),
  );
  const workDir = path.join(dir, "Agent-T99-work");
  fs.mkdirSync(workDir);

  const report = assertSuccess(
    run(["report", "--run", runDir], { cwd: workDir }),
  );
  assert.equal(report.ticket, "Bug-T1");
  assert.deepEqual(report.interactions, ["int-manual"]);
  assert.equal(report.requestCount, 1);
  assert.equal(report.totalTokens, 13);
  assert.equal(report.requests[0].interactionId, "int-manual");
  assert.equal(report.requests[0].model, "Agent-T85-model");

  const planPath = writeRaw(
    dir,
    "manual-plan.md",
    simplePlan4()
      .replace("Bug one", "Agent-T85 int-other")
      .replace("Dev one", "Bug-T1 int-manual"),
  );
  const update = run(["update-plan", "--plan", planPath, "--run", runDir], {
    cwd: workDir,
  });
  assert.equal(update.status, 0, update.stderr);
  assert.equal(
    update.stdout,
    `OK: Bug-T1 13 tokens (1 requests)\nOK: plan updated: ${planPath}\n`,
  );
  const planText = fs.readFileSync(planPath, "utf8");
  assert.ok(
    planText.includes(
      "| [Bug-T1](tickets/Bug-T1.md) | to-do | Agent-T85 int-other |  | 13 |",
    ),
  );
  assert.ok(
    planText.includes(
      "| [Dev-T1](tickets/Dev-T1.md) | to-do | Bug-T1 int-manual |  |  |",
    ),
  );

  const invalidRun = writeUsageRun(dir, "Agent-T85-20261216-1201", {
    start: makeUsageRunRecords(sessionLog, "Agent-T85", ["int-manual"], [
      "int-manual",
    ]).start,
  });
  const before = fs.readFileSync(planPath);
  const badReport = run(["report", "--run", invalidRun], { cwd: workDir });
  assertFailure(badReport);
  assert.match(badReport.stderr, /missing completion run record/);
  assert.equal(badReport.stdout, "");
  const badUpdate = run(
    ["update-plan", "--plan", planPath, "--run", invalidRun],
    { cwd: workDir },
  );
  assertFailure(badUpdate);
  assert.match(badUpdate.stderr, /missing completion run record/);
  assert.deepEqual(fs.readFileSync(planPath), before);
});

test("token-usage-ticket-mode: report and update-plan discover ticket run folders", () => {
  const dir = tmpDir();
  const workDir = path.join(dir, "work");
  const runsDir = path.join(workDir, "harness", "runs");
  fs.mkdirSync(runsDir, { recursive: true });
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "i1",
      turns: [{ input: 10, output: 5 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i2",
      turns: [{ input: 20, output: 2 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i3",
      turns: [{ input: 7, output: 3 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i-other",
      turns: [{ input: 9000, output: 9000 }],
    }),
  ]);
  writeUsageRun(
    runsDir,
    "Bug-T1-20261217-0001",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["i1"], ["i1", "i2"]),
  );
  writeUsageRun(runsDir, "Bug-T1-20261217-0002", {
    start: {
      ticketId: "Bug-T1",
      sessionLogPath: sessionLog,
      interactionIds: ["i3"],
    },
  });
  fs.mkdirSync(path.join(runsDir, "Bug-T1-legacy"));
  writeUsageRun(
    runsDir,
    "Dev-T1-20261217-0001",
    makeUsageRunRecords(sessionLog, "Dev-T1", ["i-other"], ["i-other"]),
  );

  const explicit = assertSuccess(
    run([
      "report",
      "--session",
      sessionLog,
      "--interaction",
      "i1",
      "--interaction",
      "i2",
      "--interaction",
      "i3",
      "--ticket",
      "Bug-T1",
    ]),
  );
  const discovered = assertSuccess(
    run(["report", "--ticket", "Bug-T1"], { cwd: workDir }),
  );
  assert.deepEqual(discovered, explicit);
  assert.equal(discovered.ticket, "Bug-T1");
  assert.deepEqual(discovered.interactions, ["i1", "i2", "i3"]);
  assert.equal(discovered.requestCount, 3);
  assert.equal(discovered.totalTokens, 47);

  const planPath = writeRaw(dir, "plan.md", simplePlan4());
  const update = run(
    ["update-plan", "--plan", planPath, "--ticket", "Bug-T1"],
    { cwd: workDir },
  );
  assert.equal(update.status, 0, update.stderr);
  assert.equal(update.stderr, "");
  assert.equal(
    update.stdout,
    `OK: Bug-T1 47 tokens (3 requests)\nOK: plan updated: ${planPath}\n`,
  );
  assert.ok(
    fs
      .readFileSync(planPath, "utf8")
      .includes("| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug one |  | 47 |"),
  );

  const defaultPlan = path.join(workDir, "harness", "plan.md");
  fs.writeFileSync(defaultPlan, simplePlan4());
  const defaultUpdate = run(["update-plan", "--ticket", "Bug-T1"], {
    cwd: workDir,
  });
  assert.equal(defaultUpdate.status, 0, defaultUpdate.stderr);
  assert.equal(defaultUpdate.stderr, "");
  assert.equal(
    defaultUpdate.stdout,
    `OK: Bug-T1 47 tokens (3 requests)\nOK: plan updated: ${fs.realpathSync(defaultPlan)}\n`,
  );
});

test("token-usage-ticket-mode: invalid or ambiguous ticket lookups fail closed", () => {
  const dir = tmpDir();
  const workDir = path.join(dir, "work");
  const runsDir = path.join(workDir, "harness", "runs");
  fs.mkdirSync(runsDir, { recursive: true });
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "i1",
      turns: [{ input: 10, output: 5 }],
    }),
  ]);
  const planPath = writeRaw(dir, "plan.md", simplePlan4());
  const before = fs.readFileSync(planPath);

  assertFailure(run(["report", "--ticket", "Bug-T1"], { cwd: workDir }));
  assertFailure(
    run(["update-plan", "--plan", planPath, "--ticket", "Bug-T1"], {
      cwd: workDir,
    }),
  );
  assert.deepEqual(fs.readFileSync(planPath), before);

  const completionOnly = writeUsageRun(runsDir, "Bug-T1-20261217-0001", {
    completion: {
      ticketId: "Bug-T1",
      sessionLogPath: sessionLog,
      interactionIds: ["i1"],
    },
  });
  const missingStart = run(["report", "--ticket", "Bug-T1"], { cwd: workDir });
  assertFailure(missingStart);
  assert.match(missingStart.stderr, /missing start run record/);
  fs.rmSync(completionOnly, { recursive: true, force: true });

  const wrongTicket = writeUsageRun(runsDir, "Bug-T1-20261217-0002", {
    start: {
      ticketId: "Dev-T1",
      sessionLogPath: sessionLog,
      interactionIds: ["i1"],
    },
    completion: {
      ticketId: "Dev-T1",
      sessionLogPath: sessionLog,
      interactionIds: ["i1"],
    },
  });
  const mismatch = run(["report", "--ticket", "Bug-T1"], { cwd: workDir });
  assertFailure(mismatch);
  assert.match(mismatch.stderr, /does not match requested ticket Bug-T1/);
  fs.rmSync(wrongTicket, { recursive: true, force: true });

  const malformed = writeUsageRun(runsDir, "Bug-T1-20261217-0003", {
    start: "{",
  });
  const badJson = run(["report", "--ticket", "Bug-T1"], { cwd: workDir });
  assertFailure(badJson);
  assert.match(badJson.stderr, /malformed JSON/);
  fs.rmSync(malformed, { recursive: true, force: true });

  const validTicket = writeUsageRun(
    runsDir,
    "Bug-T1-20261217-0004",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["i1"], ["i1"]),
  );
  const sharedTicket = writeUsageRun(
    runsDir,
    "Dev-T1-20261217-0004",
    makeUsageRunRecords(sessionLog, "Dev-T1", ["i1"], ["i1"]),
  );
  const sharedReport = run(["report", "--ticket", "Bug-T1"], { cwd: workDir });
  assertFailure(sharedReport);
  assert.match(
    sharedReport.stderr,
    /shared interaction mapped to multiple tickets: i1/,
  );
  const sharedUpdate = run(
    ["update-plan", "--plan", planPath, "--ticket", "Bug-T1"],
    { cwd: workDir },
  );
  assertFailure(sharedUpdate);
  assert.match(
    sharedUpdate.stderr,
    /shared interaction mapped to multiple tickets: i1/,
  );
  assert.deepEqual(fs.readFileSync(planPath), before);
  fs.rmSync(validTicket, { recursive: true, force: true });
  fs.rmSync(sharedTicket, { recursive: true, force: true });

  for (const args of [
    ["report", "--ticket", "Bug-T1", "--interaction", "i1"],
    ["report", "--ticket"],
    ["report", "--ticket", "not-a-ticket"],
    ["update-plan", "--plan", planPath, "--ticket", "Bug-T1", "--session", sessionLog],
    ["update-plan", "--plan", planPath, "--ticket", "Bug-T1", "--map", "Bug-T1=i1"],
    ["update-plan", "--plan", planPath, "--ticket", "Bug-T1", "--ticket", "Bug-T1"],
  ]) {
    assertFailure(run(args, { cwd: workDir }), { usage: true });
  }
  assert.deepEqual(fs.readFileSync(planPath), before);
});

test("token-usage-ticket-mode: archived run folders are discovered", () => {
  const dir = tmpDir();
  const workDir = path.join(dir, "work");
  const runsDir = path.join(workDir, "harness", "runs");
  const archiveDir = path.join(workDir, "harness", "archive", "runs");
  fs.mkdirSync(runsDir, { recursive: true });
  fs.mkdirSync(archiveDir, { recursive: true });
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "i1",
      turns: [{ input: 10, output: 5 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i2",
      turns: [{ input: 20, output: 2 }],
    }),
    ...mainInteractionEvents({
      interactionId: "i-other",
      turns: [{ input: 9000, output: 9000 }],
    }),
  ]);
  writeUsageRun(
    archiveDir,
    "Bug-T1-20261217-0001",
    makeUsageRunRecords(sessionLog, "Bug-T1", ["i1"], ["i1"]),
  );
  fs.mkdirSync(path.join(archiveDir, "Bug-T1-legacy"));
  writeUsageRun(runsDir, "Bug-T1-20261217-0002", {
    start: {
      ticketId: "Bug-T1",
      sessionLogPath: sessionLog,
      interactionIds: ["i2"],
    },
  });
  writeUsageRun(
    archiveDir,
    "Dev-T1-20261217-0001",
    makeUsageRunRecords(sessionLog, "Dev-T1", ["i-other"], ["i-other"]),
  );

  const explicit = assertSuccess(
    run([
      "report",
      "--session",
      sessionLog,
      "--interaction",
      "i1",
      "--interaction",
      "i2",
      "--ticket",
      "Bug-T1",
    ]),
  );
  const discovered = assertSuccess(
    run(["report", "--ticket", "Bug-T1"], { cwd: workDir }),
  );
  assert.deepEqual(discovered, explicit);
  assert.deepEqual(discovered.interactions, ["i1", "i2"]);
  assert.equal(discovered.requestCount, 2);
  assert.equal(discovered.totalTokens, 37);

  const planPath = writeRaw(dir, "plan.md", simplePlan4());
  const update = run(
    ["update-plan", "--plan", planPath, "--ticket", "Bug-T1"],
    { cwd: workDir },
  );
  assert.equal(update.status, 0, update.stderr);
  assert.equal(update.stderr, "");
  assert.equal(
    update.stdout,
    `OK: Bug-T1 37 tokens (2 requests)\nOK: plan updated: ${planPath}\n`,
  );
  assert.ok(
    fs
      .readFileSync(planPath, "utf8")
      .includes("| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug one |  | 37 |"),
  );

  assertSuccess(run(["report", "--ticket", "Dev-T1"], { cwd: workDir }));
  writeUsageRun(
    archiveDir,
    "Dev-T1-20261217-0002",
    makeUsageRunRecords(sessionLog, "Dev-T1", ["i2"], ["i2"]),
  );
  const sharedReport = run(["report", "--ticket", "Bug-T1"], {
    cwd: workDir,
  });
  assertFailure(sharedReport);
  assert.match(
    sharedReport.stderr,
    /shared interaction mapped to multiple tickets: i2/,
  );

  const archiveOnly = path.join(dir, "archive-only");
  fs.mkdirSync(path.join(archiveOnly, "harness", "archive", "runs"), {
    recursive: true,
  });
  writeUsageRun(
    path.join(archiveOnly, "harness", "archive", "runs"),
    "Dev-T1-20261217-0001",
    makeUsageRunRecords(sessionLog, "Dev-T1", ["i-other"], ["i-other"]),
  );
  const archiveOnlyReport = assertSuccess(
    run(["report", "--ticket", "Dev-T1"], { cwd: archiveOnly }),
  );
  assert.equal(archiveOnlyReport.requestCount, 1);
  assert.equal(archiveOnlyReport.totalTokens, 18000);
});

test("updated summary table is Prettier-stable", () => {
  const dir = tmpDir();
  const prettier = path.join(REAL, "frontend", "node_modules", ".bin", "prettier");
  const format = (text) => {
    const result = spawnSync(prettier, ["--stdin-filepath", "harness/plan.md"], {
      cwd: REAL,
      encoding: "utf8",
      input: text,
    });
    assert.equal(result.status, 0, result.stderr);
    return result.stdout;
  };
  const sessionLog = writeEvents(dir, "session.jsonl", [
    sessionStart(),
    ...mainInteractionEvents({
      interactionId: "feature-1",
      turns: [{ input: 50, output: 5 }],
    }),
  ]);
  const planPath = writeRaw(dir, "plan.md", format(existingSummaryPlan()));
  const result = run([
    "update-plan",
    "--plan",
    planPath,
    "--session",
    sessionLog,
    "--map",
    "Feature-T1=feature-1",
  ]);
  assert.equal(result.status, 0, result.stderr);
  const updated = fs.readFileSync(planPath, "utf8");
  assert.equal(format(updated), updated);
  assert.ok(updated.includes("| Features      | 1                | 55     |"));
});
