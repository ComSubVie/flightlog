#!/usr/bin/env node
// Manual, local ticket token-usage accounting from explicitly supplied session logs.
// Reads only explicit JSONL paths and updates a plan only after full validation.
import fs from "node:fs";
import path from "node:path";
import { StringDecoder } from "node:string_decoder";

class Failure extends Error {}
class UsageError extends Error {}

const USAGE = `usage (run from the repository root):
  node harness/scripts/token-usage.mjs report --session <path> [--session <path> ...] (--interaction <id> [--interaction <id> ...] | --agent <agent-id> [--agent <agent-id> ...]) [--ticket <ticket-id>]
  node harness/scripts/token-usage.mjs report --run <run-folder>
  node harness/scripts/token-usage.mjs report --ticket <ticket-id>
  node harness/scripts/token-usage.mjs update-plan --plan <plan-file> --session <path> [--session <path> ...] --map <ticket-id>=<boundary>[,<boundary>...] [--map ...]
  node harness/scripts/token-usage.mjs update-plan --plan <plan-file> --run <run-folder> [--run <run-folder> ...]
  node harness/scripts/token-usage.mjs update-plan [--plan <plan-file>] --ticket <ticket-id> [--ticket <ticket-id> ...]
  A boundary is an interaction id or agent:<agent-id>. An agent boundary selects that subagent and its descendants.
report prints deterministic sanitized JSON: inputTokens + outputTokens per unique attributed request.
update-plan prints one line per mapped ticket sorted by ticket id:
  OK: <ticket-id> <totalTokens> tokens (<requestCount> requests)
and then:
  OK: plan updated: <plan-path>
  OK: plan unchanged: <plan-path>
exit codes: 0 success; 1 input/schema/attribution/completeness/conflict/write failure; 2 usage error.`;

const CORE_FIELDS = [
  "sequence",
  "model",
  "inputTokens",
  "outputTokens",
  "cacheReadTokens",
  "cacheWriteTokens",
  "reasoningTokens",
];
const ALLOWED_USAGE_PARENT_TYPES = new Set([
  "assistant.turn_start",
  "assistant.message",
  "session.compaction_start",
  "session.compaction_complete",
  "session.permissions_changed",
  "session.usage_checkpoint",
  "instruction.update",
  "hook.start",
  "hook.end",
  "subagent.completed",
  "tool.execution_complete",
]);
const TICKET_ID_RE = /^(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*$/;
const ZERO_RE = /^(0|[1-9][0-9]*)$/;
const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;
const SEP_RE = /^:?-{3,}:?$/;
const GROUPS = ["Bugs", "Development", "Features", "Optimizations", "Agents"];
const STATUSES = new Set(["to-do", "in-progress", "awaiting-human", "done", "failed"]);
const SUMMARY_HEADING = "## Ticket token usage";
const RUN_START_RECORD = "token-usage.start.json";
const RUN_COMPLETION_RECORD = "token-usage.json";
const RUN_RECORD_KEYS = ["ticketId", "sessionLogPath", "interactionIds"];

const cmpStr = (a, b) => (a < b ? -1 : a > b ? 1 : 0);
const isObject = (value) =>
  value !== null && typeof value === "object" && !Array.isArray(value);
const isNonEmptyString = (value) => typeof value === "string" && value.length > 0;
const isNonNegativeInt = (value) =>
  typeof value === "number" && Number.isInteger(value) && value >= 0;

function fail(message) {
  throw new Failure(message);
}

function usageDie(detail) {
  throw new UsageError(`usage: ${detail}\n${USAGE}`);
}

function agentKeyOf(event, ctx) {
  const agentId = event.agentId;
  if (agentId === undefined || agentId === null) return "main";
  if (!isNonEmptyString(agentId)) {
    throw new Failure(
      `${ctx.file}:${ctx.line}: event field agentId must be a nonempty string when present`,
    );
  }
  return `sub:${agentId}`;
}

const agentDisplay = (key) => (key === "main" ? "main" : key.slice(4));

const AGENT_BOUNDARY_PREFIX = "agent:";
const INTERACTION_BOUNDARY_PREFIX = "interaction:";

function interactionBoundary(interactionId) {
  return `${INTERACTION_BOUNDARY_PREFIX}${interactionId}`;
}

function agentBoundary(agentId) {
  return `${AGENT_BOUNDARY_PREFIX}${agentId}`;
}

function parseBoundary(value) {
  if (!isNonEmptyString(value)) {
    usageDie("invalid boundary id");
  }
  if (value.startsWith(AGENT_BOUNDARY_PREFIX)) {
    const agentId = value.slice(AGENT_BOUNDARY_PREFIX.length);
    if (agentId === "") usageDie("invalid agent boundary id");
    return agentBoundary(agentId);
  }
  return interactionBoundary(value);
}

function boundaryDisplay(boundary) {
  if (boundary.startsWith(AGENT_BOUNDARY_PREFIX)) {
    return boundary.slice(AGENT_BOUNDARY_PREFIX.length);
  }
  return boundary.slice(INTERACTION_BOUNDARY_PREFIX.length);
}

function requireNonNegativeInt(value, ctx, field) {
  if (!isNonNegativeInt(value)) {
    throw new Failure(
      `${ctx.file}:${ctx.line}: ${field} must be a nonnegative integer`,
    );
  }
  return value;
}

function optionalNonNegativeInt(object, key, ctx, field) {
  if (object[key] === undefined) return 0;
  return requireNonNegativeInt(object[key], ctx, field);
}

function processSessionFile(filePath, fileIndex) {
  let stat;
  try {
    stat = fs.statSync(filePath);
  } catch {
    fail(`cannot read session file: ${filePath}`);
  }
  if (stat.isDirectory()) fail(`session path is a directory: ${filePath}`);
  if (!stat.isFile()) fail(`session path is not a regular file: ${filePath}`);

  let fd;
  try {
    fd = fs.openSync(filePath, "r");
  } catch {
    fail(`cannot read session file: ${filePath}`);
  }

  const eventIds = new Map();
  const activeTurns = new Map();
  const turnsByAgent = new Map();
  const mainTurnsByInteraction = new Map();
  const userMessageOrders = new Map();
  const userMessageOrdersByAgent = new Map();
  const subagents = new Map();
  const subagentByToolCall = new Map();
  const toolExecs = new Map();
  const openCompactions = new Map();
  const openHooks = new Map();
  const hookKeyByEventId = new Map();
  const agentUsageSum = new Map();
  const usageOccurrences = [];
  const orderBase = fileIndex * 1_000_000_000;

  const addTurn = (agentKey, turn) => {
    if (!turnsByAgent.has(agentKey)) turnsByAgent.set(agentKey, []);
    turnsByAgent.get(agentKey).push(turn);
  };

  function processLine(line, lineNo) {
    const ctx = { file: filePath, line: lineNo };
    const order = orderBase + lineNo;
    const at = (message) => fail(`${filePath}:${lineNo}: ${message}`);

    if (line.trim() === "") at("blank JSONL line");
    let event;
    try {
      event = JSON.parse(line);
    } catch {
      at("malformed JSONL record");
    }
    if (!isObject(event)) at("JSONL record must be an object");
    if (!isNonEmptyString(event.type)) {
      at("event field type must be a nonempty string");
    }

    let eventId = null;
    if ("id" in event && event.id !== undefined) {
      if (!isNonEmptyString(event.id)) at("event field id must be a nonempty string");
      if (eventIds.has(event.id)) at("duplicate event id");
      eventId = event.id;
    }
    if (
      "parentId" in event &&
      event.parentId !== undefined &&
      event.parentId !== null &&
      typeof event.parentId !== "string"
    ) {
      at("event field parentId must be a string");
    }

    const data = event.data;
    const requireDataObject = (prefix) => {
      if (data !== undefined && data !== null && !isObject(data)) {
        at(`${prefix} data must be an object`);
      }
    };

    switch (event.type) {
      case "session.start": {
        if (isObject(data) && "version" in data && data.version !== undefined) {
          if (!(typeof data.version === "number" && Number.isInteger(data.version) && data.version === 1)) {
            at("unsupported session schema version");
          }
        }
        break;
      }
      case "session.usage_record": {
        if (!eventId) at("session.usage_record requires an event id");
        if (!isNonEmptyString(event.parentId)) {
          at("session.usage_record requires a nonempty parentId string");
        }
        const parentType = eventIds.get(event.parentId);
        if (parentType === undefined) {
          at("session.usage_record parentId does not reference an earlier event");
        }
        if (!ALLOWED_USAGE_PARENT_TYPES.has(parentType)) {
          at("session.usage_record parentId references an unsupported earlier event type");
        }
        if (!isObject(data)) at("session.usage_record data must be an object");
        const usage = data.usage;
        if (!isObject(usage)) at("session.usage_record data.usage must be an object");
        const counterKeys = [
          "inputTokens",
          "outputTokens",
          "cacheReadTokens",
          "cacheWriteTokens",
          "reasoningTokens",
        ];
        if (!counterKeys.some((key) => usage[key] !== undefined)) {
          at("session.usage_record data.usage requires at least one token counter");
        }
        const inputTokens = optionalNonNegativeInt(
          usage,
          "inputTokens",
          ctx,
          "data.usage.inputTokens",
        );
        const outputTokens = optionalNonNegativeInt(
          usage,
          "outputTokens",
          ctx,
          "data.usage.outputTokens",
        );
        const cacheReadTokens = optionalNonNegativeInt(
          usage,
          "cacheReadTokens",
          ctx,
          "data.usage.cacheReadTokens",
        );
        const cacheWriteTokens = optionalNonNegativeInt(
          usage,
          "cacheWriteTokens",
          ctx,
          "data.usage.cacheWriteTokens",
        );
        const reasoningTokens = optionalNonNegativeInt(
          usage,
          "reasoningTokens",
          ctx,
          "data.usage.reasoningTokens",
        );
        let model;
        if (usage.model !== undefined) {
          if (!isNonEmptyString(usage.model)) {
            at("session.usage_record data.usage.model must be a nonempty string");
          }
          model = usage.model;
        } else if (usage.responseModel !== undefined) {
          if (!isNonEmptyString(usage.responseModel)) {
            at("session.usage_record data.usage.responseModel must be a nonempty string");
          }
          model = usage.responseModel;
        } else {
          at("session.usage_record requires data.usage.model or data.usage.responseModel");
        }
        const accounting = usage.accounting;
        if (!isObject(accounting)) {
          at("session.usage_record requires data.usage.accounting object");
        }
        if (!isNonEmptyString(accounting.sourceSessionId)) {
          at("session.usage_record data.usage.accounting.sourceSessionId must be a nonempty string");
        }
        if (!isNonEmptyString(accounting.usageId)) {
          at("session.usage_record data.usage.accounting.usageId must be a nonempty string");
        }
        const sequence = requireNonNegativeInt(
          accounting.sequence,
          ctx,
          "data.usage.accounting.sequence",
        );
        const agentKey = agentKeyOf(event, ctx);
        const activeTurn = activeTurns.get(agentKey);
        if (!activeTurn) {
          at(
            `session.usage_record ${accounting.sourceSessionId}/${accounting.usageId} is outside an active turn for agent ${agentDisplay(agentKey)}`,
          );
        }
        if (agentKey !== "main") {
          if (!subagents.has(agentKey)) {
            at(`session.usage_record for unknown subagent ${agentDisplay(agentKey)}`);
          }
        }
        agentUsageSum.set(
          agentKey,
          (agentUsageSum.get(agentKey) || 0) + inputTokens + outputTokens,
        );
        usageOccurrences.push({
          sourceSessionId: accounting.sourceSessionId,
          usageId: accounting.usageId,
          sequence,
          model,
          inputTokens,
          outputTokens,
          cacheReadTokens,
          cacheWriteTokens,
          reasoningTokens,
          agentKey,
          turnId: activeTurn.turnId,
          turnInteractionId: activeTurn.interactionId,
          order,
        });
        break;
      }
      case "assistant.turn_start": {
        if (!eventId) at("assistant.turn_start requires an event id");
        if (!isObject(data)) at("assistant.turn_start data must be an object");
        if (
          data.turnId === undefined ||
          data.turnId === null ||
          String(data.turnId) === ""
        ) {
          at("assistant.turn_start data.turnId must be present and nonempty");
        }
        const turnId = String(data.turnId);
        if (!isNonEmptyString(data.interactionId)) {
          at("assistant.turn_start data.interactionId must be a nonempty string");
        }
        const agentKey = agentKeyOf(event, ctx);
        if (activeTurns.has(agentKey)) {
          at(`nested assistant.turn_start for agent ${agentDisplay(agentKey)}`);
        }
        let parentToolCallId = null;
        if (agentKey === "main") {
          if (data.parentToolCallId !== undefined && data.parentToolCallId !== null) {
            at("assistant.turn_start for main agent must not have parentToolCallId");
          }
        } else {
          if (!isNonEmptyString(data.parentToolCallId)) {
            at("assistant.turn_start for subagent requires parentToolCallId");
          }
          const sub = subagents.get(agentKey);
          if (!sub) {
            at(`assistant.turn_start for unknown subagent ${agentDisplay(agentKey)}`);
          }
          if (data.parentToolCallId !== sub.toolCallId) {
            at(
              `assistant.turn_start parentToolCallId does not match started toolCallId for subagent ${agentDisplay(agentKey)}`,
            );
          }
          parentToolCallId = data.parentToolCallId;
        }
        const turn = {
          agentKey,
          turnId,
          interactionId: data.interactionId,
          parentToolCallId,
          startOrder: order,
          endOrder: null,
          closed: false,
          finalResponsePersisted: false,
        };
        addTurn(agentKey, turn);
        if (agentKey === "main") {
          if (!mainTurnsByInteraction.has(data.interactionId)) {
            mainTurnsByInteraction.set(data.interactionId, []);
          }
          mainTurnsByInteraction.get(data.interactionId).push(turn);
        }
        activeTurns.set(agentKey, turn);
        break;
      }
      case "assistant.turn_end": {
        if (!isObject(data)) at("assistant.turn_end data must be an object");
        const agentKey = agentKeyOf(event, ctx);
        const activeTurn = activeTurns.get(agentKey);
        if (!activeTurn) {
          at(`assistant.turn_end without active turn for agent ${agentDisplay(agentKey)}`);
        }
        if (
          data.turnId === undefined ||
          data.turnId === null ||
          String(data.turnId) !== activeTurn.turnId
        ) {
          at("assistant.turn_end data.turnId does not match the active turn");
        }
        activeTurn.closed = true;
        activeTurn.endOrder = order;
        activeTurns.delete(agentKey);
        break;
      }
      case "assistant.message": {
        const agentKey = agentKeyOf(event, ctx);
        const activeTurn = activeTurns.get(agentKey);
        if (
          activeTurn &&
          isObject(data) &&
          data.turnId !== undefined &&
          data.turnId !== null &&
          String(data.turnId) === activeTurn.turnId
        ) {
          const toolRequests = data.toolRequests;
          const zeroToolRequests =
            toolRequests === undefined ||
            (Array.isArray(toolRequests) && toolRequests.length === 0);
          activeTurn.finalResponsePersisted = zeroToolRequests;
        }
        break;
      }
      case "subagent.started": {
        if (!isNonEmptyString(event.agentId)) {
          at("subagent.started requires a nonempty event.agentId string");
        }
        if (!isObject(data) || !isNonEmptyString(data.toolCallId)) {
          at("subagent.started requires nonempty data.toolCallId string");
        }
        const agentKey = `sub:${event.agentId}`;
        if (subagents.has(agentKey)) {
          at(`duplicate subagent.started for agent ${event.agentId}`);
        }
        if (subagentByToolCall.has(data.toolCallId)) {
          at("duplicate subagent.started toolCallId");
        }
        const mainTurn = activeTurns.get("main");
        const activeSubagentKeys = [...activeTurns.keys()].filter(
          (key) => key !== "main",
        );
        subagents.set(agentKey, {
          agentId: event.agentId,
          agentKey,
          toolCallId: data.toolCallId,
          startedOrder: order,
          contextMainInteractionId: mainTurn ? mainTurn.interactionId : null,
          contextActiveSubagentKeys: activeSubagentKeys,
          completed: false,
          failed: false,
          completedOrder: null,
          expectedTotal: null,
        });
        subagentByToolCall.set(data.toolCallId, agentKey);
        break;
      }
      case "subagent.completed": {
        if (!isNonEmptyString(event.agentId)) {
          at("subagent.completed requires a nonempty event.agentId string");
        }
        if (!isObject(data) || !isNonEmptyString(data.toolCallId)) {
          at("subagent.completed requires nonempty data.toolCallId string");
        }
        const agentKey = `sub:${event.agentId}`;
        const sub = subagents.get(agentKey);
        if (!sub) {
          at(`subagent.completed without subagent.started for agent ${event.agentId}`);
        }
        if (sub.toolCallId !== data.toolCallId) {
          at(`subagent.completed toolCallId does not match started toolCallId for agent ${event.agentId}`);
        }
        if (sub.completed) {
          at(`duplicate subagent.completed for agent ${event.agentId}`);
        }
        let reportedTotal;
        if (data.totalTokens !== undefined) {
          reportedTotal = requireNonNegativeInt(
            data.totalTokens,
            ctx,
            "subagent.completed data.totalTokens",
          );
        }
        const agentTurns = turnsByAgent.get(agentKey) || [];
        if (agentTurns.length === 0) {
          at(`subagent.completed for agent ${event.agentId} has no completed turn`);
        }
        for (const turn of agentTurns) {
          if (!turn.closed) {
            at(`subagent.completed for agent ${event.agentId} has an open turn`);
          }
        }
        const lastTurn = agentTurns[agentTurns.length - 1];
        if (!lastTurn.finalResponsePersisted) {
          at(`subagent.completed for agent ${event.agentId} has no persisted final response`);
        }
        const expected = agentUsageSum.get(agentKey) || 0;
        for (const child of subagents.values()) {
          if (child === sub) continue;
          const toolExec = toolExecs.get(child.toolCallId);
          if (toolExec && toolExec.ownerAgentKey === agentKey && !child.completed) {
            at(
              `subagent.completed for agent ${event.agentId} has an incomplete direct child subagent ${child.agentId}`,
            );
          }
        }
        if (reportedTotal !== undefined && reportedTotal !== expected) {
          at(
            `subagent.completed totalTokens mismatch for agent ${event.agentId}: reported ${reportedTotal}, expected ${expected}`,
          );
        }
        sub.expectedTotal = expected;
        sub.completed = true;
        sub.completedOrder = order;
        break;
      }
      case "subagent.failed": {
        if (!isNonEmptyString(event.agentId)) {
          at("subagent.failed requires a nonempty event.agentId string");
        }
        if (!isObject(data) || !isNonEmptyString(data.toolCallId)) {
          at("subagent.failed requires nonempty data.toolCallId string");
        }
        const agentKey = `sub:${event.agentId}`;
        const sub = subagents.get(agentKey);
        if (!sub) {
          at(`subagent.failed without subagent.started for agent ${event.agentId}`);
        }
        if (sub.toolCallId !== data.toolCallId) {
          at(`subagent.failed toolCallId does not match started toolCallId for agent ${event.agentId}`);
        }
        if (sub.completed) {
          at(`duplicate subagent.failed for agent ${event.agentId}`);
        }
        let reportedTotal;
        if (data.totalTokens !== undefined) {
          reportedTotal = requireNonNegativeInt(
            data.totalTokens,
            ctx,
            "subagent.failed data.totalTokens",
          );
        }
        const agentTurns = turnsByAgent.get(agentKey) || [];
        for (const turn of agentTurns) {
          if (!turn.closed) {
            at(`subagent.failed for agent ${event.agentId} has an open turn`);
          }
        }
        const expected = agentUsageSum.get(agentKey) || 0;
        for (const child of subagents.values()) {
          if (child === sub) continue;
          const toolExec = toolExecs.get(child.toolCallId);
          if (toolExec && toolExec.ownerAgentKey === agentKey && !child.completed) {
            at(
              `subagent.failed for agent ${event.agentId} has an incomplete direct child subagent ${child.agentId}`,
            );
          }
        }
        if (reportedTotal !== undefined && reportedTotal !== expected) {
          at(
            `subagent.failed totalTokens mismatch for agent ${event.agentId}: reported ${reportedTotal}, expected ${expected}`,
          );
        }
        sub.expectedTotal = expected;
        sub.completed = true;
        sub.failed = true;
        sub.completedOrder = order;
        break;
      }
      case "session.compaction_start": {
        requireDataObject("session.compaction_start");
        const agentKey = agentKeyOf(event, ctx);
        let attemptId = null;
        if (isObject(data) && data.compactionAttemptId !== undefined) {
          if (!isNonEmptyString(data.compactionAttemptId)) {
            at("session.compaction_start data.compactionAttemptId must be a nonempty string");
          }
          attemptId = data.compactionAttemptId;
        }
        if (openCompactions.has(agentKey)) {
          at(`duplicate open compaction for agent ${agentDisplay(agentKey)}`);
        }
        openCompactions.set(agentKey, { attemptId });
        break;
      }
      case "session.compaction_complete": {
        requireDataObject("session.compaction_complete");
        const agentKey = agentKeyOf(event, ctx);
        let attemptId = null;
        if (isObject(data) && data.compactionAttemptId !== undefined) {
          if (!isNonEmptyString(data.compactionAttemptId)) {
            at("session.compaction_complete data.compactionAttemptId must be a nonempty string");
          }
          attemptId = data.compactionAttemptId;
        }
        const open = openCompactions.get(agentKey);
        if (open) {
          if (
            attemptId === null ||
            open.attemptId === null ||
            open.attemptId === attemptId
          ) {
            openCompactions.delete(agentKey);
          }
        }
        break;
      }
      case "hook.start": {
        requireDataObject("hook.start");
        let key;
        if (isObject(data) && data.hookInvocationId !== undefined) {
          if (!isNonEmptyString(data.hookInvocationId)) {
            at("hook.start data.hookInvocationId must be a nonempty string");
          }
          key = `inv\0${data.hookInvocationId}`;
        } else {
          if (!eventId) at("hook.start requires an event id or data.hookInvocationId");
          key = `ev\0${eventId}`;
        }
        if (openHooks.has(key)) at("duplicate open hook.start");
        openHooks.set(key, { startEventId: eventId });
        if (eventId) hookKeyByEventId.set(eventId, key);
        break;
      }
      case "hook.end": {
        requireDataObject("hook.end");
        let key = null;
        if (isObject(data) && data.hookInvocationId !== undefined) {
          if (!isNonEmptyString(data.hookInvocationId)) {
            at("hook.end data.hookInvocationId must be a nonempty string");
          }
          key = `inv\0${data.hookInvocationId}`;
        }
        if (
          (key === null || !openHooks.has(key)) &&
          typeof event.parentId === "string" &&
          hookKeyByEventId.has(event.parentId)
        ) {
          const parentKey = hookKeyByEventId.get(event.parentId);
          if (openHooks.has(parentKey)) key = parentKey;
        }
        if (key !== null && openHooks.has(key)) openHooks.delete(key);
        break;
      }
      case "tool.execution_start": {
        if (!isObject(data) || !isNonEmptyString(data.toolCallId)) {
          at("tool.execution_start requires nonempty data.toolCallId string");
        }
        if (toolExecs.has(data.toolCallId)) {
          at("duplicate tool.execution_start toolCallId");
        }
        const ownerAgentKey = agentKeyOf(event, ctx);
        let mainInteractionIdAtEvent = null;
        if (ownerAgentKey === "main") {
          const mainTurn = activeTurns.get("main");
          if (mainTurn) mainInteractionIdAtEvent = mainTurn.interactionId;
        }
        toolExecs.set(data.toolCallId, {
          ownerAgentKey,
          mainInteractionIdAtEvent,
        });
        break;
      }
      case "user.message": {
        const agentKey = agentKeyOf(event, ctx);
        if (agentKey === "main" && isObject(data) && isNonEmptyString(data.interactionId)) {
          if (!userMessageOrders.has(data.interactionId)) {
            userMessageOrders.set(data.interactionId, []);
          }
          userMessageOrders.get(data.interactionId).push(order);
        } else if (agentKey !== "main") {
          if (!userMessageOrdersByAgent.has(agentKey)) {
            userMessageOrdersByAgent.set(agentKey, []);
          }
          userMessageOrdersByAgent.get(agentKey).push(order);
        }
        break;
      }
      default:
        break;
    }

    if (eventId !== null) eventIds.set(eventId, event.type);
  }

  const decoder = new StringDecoder("utf8");
  const buffer = Buffer.allocUnsafe(64 * 1024);
  let pending = "";
  let lineNo = 0;
  let totalBytes = 0;
  let lastByte = -1;
  try {
    for (;;) {
      let read;
      try {
        read = fs.readSync(fd, buffer, 0, buffer.length, null);
      } catch {
        fail(`cannot read session file: ${filePath}`);
      }
      if (read === 0) break;
      totalBytes += read;
      lastByte = buffer[read - 1];
      pending += decoder.write(buffer.subarray(0, read));
      let newline = pending.indexOf("\n");
      while (newline !== -1) {
        const line = pending.slice(0, newline);
        pending = pending.slice(newline + 1);
        lineNo += 1;
        processLine(line, lineNo);
        newline = pending.indexOf("\n");
      }
    }
    pending += decoder.end();
  } finally {
    fs.closeSync(fd);
  }
  if (totalBytes > 0 && lastByte !== 0x0a) {
    fail(`${filePath}:${lineNo + 1}: incomplete final JSONL record`);
  }
  if (pending.length > 0) {
    fail(`${filePath}:${lineNo + 1}: incomplete final JSONL record`);
  }

  for (const sub of subagents.values()) {
    if (!sub.completed) {
      fail(
        `${filePath}: subagent ${sub.agentId} has no subagent.completed or subagent.failed`,
      );
    }
    const continuationTurns = (turnsByAgent.get(sub.agentKey) || []).filter(
      (turn) => turn.startOrder > sub.completedOrder,
    );
    const pendingMessages = (
      userMessageOrdersByAgent.get(sub.agentKey) || []
    ).filter((order) => order > sub.completedOrder);
    if (continuationTurns.length === 0 && pendingMessages.length === 0) {
      continue;
    }
    if (continuationTurns.some((turn) => !turn.closed)) {
      fail(
        `${filePath}: subagent continuation for agent ${sub.agentId} has an open turn`,
      );
    }
    if (continuationTurns.length === 0) {
      fail(
        `${filePath}: subagent continuation for agent ${sub.agentId} has no completed turn`,
      );
    }
    const lastTurn = continuationTurns[continuationTurns.length - 1];
    if (!lastTurn.finalResponsePersisted) {
      fail(
        `${filePath}: subagent continuation for agent ${sub.agentId} has no persisted final response`,
      );
    }
    if (pendingMessages.some((order) => order > lastTurn.endOrder)) {
      fail(
        `${filePath}: subagent continuation for agent ${sub.agentId} has an incomplete continuation`,
      );
    }
  }
  if (openCompactions.size > 0) {
    const key = [...openCompactions.keys()].sort(cmpStr)[0];
    fail(`${filePath}: open compaction at end of file for agent ${agentDisplay(key)}`);
  }
  if (openHooks.size > 0) {
    fail(`${filePath}: open hook.start at end of file`);
  }

  const resolvedSubagent = new Map();
  const resolving = new Set();
  function resolveSubagent(agentKey) {
    if (resolvedSubagent.has(agentKey)) return resolvedSubagent.get(agentKey);
    const sub = subagents.get(agentKey);
    if (!sub) fail(`${filePath}: unresolved subagent ${agentDisplay(agentKey)}`);
    if (resolving.has(agentKey)) {
      fail(`${filePath}: cyclic subagent dispatch for agent ${sub.agentId}`);
    }
    resolving.add(agentKey);
    let result = null;
    const toolExec = toolExecs.get(sub.toolCallId);
    if (toolExec) {
      if (toolExec.ownerAgentKey === "main") {
        if (toolExec.mainInteractionIdAtEvent !== null) {
          result = toolExec.mainInteractionIdAtEvent;
        }
      } else {
        if (!subagents.has(toolExec.ownerAgentKey)) {
          fail(
            `${filePath}: tool.execution_start owner for subagent ${sub.agentId} is not a started subagent`,
          );
        }
        result = resolveSubagent(toolExec.ownerAgentKey);
      }
    }
    if (result === null) {
      if (sub.contextMainInteractionId !== null) {
        result = sub.contextMainInteractionId;
      } else {
        const candidates = new Set();
        for (const key of sub.contextActiveSubagentKeys) {
          if (!subagents.has(key)) continue;
          candidates.add(resolveSubagent(key));
        }
        if (candidates.size !== 1) {
          fail(
            `${filePath}: ambiguous or missing attribution context for subagent ${sub.agentId}`,
          );
        }
        result = [...candidates][0];
      }
    }
    resolving.delete(agentKey);
    resolvedSubagent.set(agentKey, result);
    return result;
  }

  const subagentParentByKey = new Map();
  const parentResolving = new Set();
  function resolveSubagentParent(agentKey) {
    if (subagentParentByKey.has(agentKey)) return subagentParentByKey.get(agentKey);
    const sub = subagents.get(agentKey);
    if (!sub) fail(`${filePath}: unresolved subagent ${agentDisplay(agentKey)}`);
    if (parentResolving.has(agentKey)) {
      fail(`${filePath}: cyclic subagent dispatch for agent ${sub.agentId}`);
    }
    parentResolving.add(agentKey);
    let parent = null;
    const toolExec = toolExecs.get(sub.toolCallId);
    if (toolExec) {
      if (toolExec.ownerAgentKey !== "main") {
        if (!subagents.has(toolExec.ownerAgentKey)) {
          fail(
            `${filePath}: tool.execution_start owner for subagent ${sub.agentId} is not a started subagent`,
          );
        }
        parent = toolExec.ownerAgentKey;
      }
    } else if (sub.contextMainInteractionId === null) {
      const candidates = [];
      for (const key of sub.contextActiveSubagentKeys) {
        if (subagents.has(key)) candidates.push(key);
      }
      if (candidates.length !== 1) {
        fail(
          `${filePath}: ambiguous or missing attribution context for subagent ${sub.agentId}`,
        );
      }
      parent = candidates[0];
    }
    parentResolving.delete(agentKey);
    subagentParentByKey.set(agentKey, parent);
    return parent;
  }

  const resolvedAncestors = new Map();
  const ancestorResolving = new Set();
  function ancestorsOf(agentKey) {
    if (resolvedAncestors.has(agentKey)) return resolvedAncestors.get(agentKey);
    const sub = subagents.get(agentKey);
    if (!sub) fail(`${filePath}: unresolved subagent ${agentDisplay(agentKey)}`);
    if (ancestorResolving.has(agentKey)) {
      fail(`${filePath}: cyclic subagent dispatch for agent ${sub.agentId}`);
    }
    ancestorResolving.add(agentKey);
    const chain = [agentKey];
    const parent = resolveSubagentParent(agentKey);
    if (parent !== null) chain.push(...ancestorsOf(parent));
    ancestorResolving.delete(agentKey);
    resolvedAncestors.set(agentKey, chain);
    return chain;
  }
  for (const agentKey of subagents.keys()) ancestorsOf(agentKey);

  for (const occurrence of usageOccurrences) {
    if (occurrence.agentKey === "main") {
      occurrence.candidateInteraction = occurrence.turnInteractionId;
      occurrence.agentAncestors = [];
    } else {
      occurrence.candidateInteraction = resolveSubagent(occurrence.agentKey);
      occurrence.agentAncestors = ancestorsOf(occurrence.agentKey);
    }
  }

  return {
    usageOccurrences,
    mainTurnsByInteraction,
    userMessageOrders,
    subagentKeys: [...subagents.keys()],
  };
}

function analyzeSessions(sessionPaths, selectedInteractions, selectedAgents = []) {
  const selectedInteractionSet = new Set(
    selectedInteractions.map((interactionId) => interactionBoundary(interactionId)),
  );
  const selectedAgentSet = new Set(
    selectedAgents.map((agentId) => agentBoundary(agentId)),
  );
  const selectedBoundaries = new Set([
    ...selectedInteractionSet,
    ...selectedAgentSet,
  ]);
  const allMainTurns = new Map();
  const allUserMessages = new Map();
  const allSubagentKeys = new Set();
  const identities = new Map();

  sessionPaths.forEach((sessionPath, index) => {
    const result = processSessionFile(sessionPath, index + 1);
    for (const agentKey of result.subagentKeys) allSubagentKeys.add(agentKey);
    for (const [interactionId, turns] of result.mainTurnsByInteraction) {
      if (!allMainTurns.has(interactionId)) allMainTurns.set(interactionId, []);
      for (const turn of turns) allMainTurns.get(interactionId).push(turn);
    }
    for (const [interactionId, orders] of result.userMessageOrders) {
      if (!allUserMessages.has(interactionId)) allUserMessages.set(interactionId, []);
      for (const order of orders) allUserMessages.get(interactionId).push(order);
    }
    for (const occurrence of result.usageOccurrences) {
      const identityKey = `${occurrence.sourceSessionId}\0${occurrence.usageId}`;
      const core = {
        sequence: occurrence.sequence,
        model: occurrence.model,
        inputTokens: occurrence.inputTokens,
        outputTokens: occurrence.outputTokens,
        cacheReadTokens: occurrence.cacheReadTokens,
        cacheWriteTokens: occurrence.cacheWriteTokens,
        reasoningTokens: occurrence.reasoningTokens,
      };
      let entry = identities.get(identityKey);
      if (!entry) {
        entry = {
          sourceSessionId: occurrence.sourceSessionId,
          usageId: occurrence.usageId,
          core,
          occurrences: [],
        };
        identities.set(identityKey, entry);
      } else {
        for (const field of CORE_FIELDS) {
          if (entry.core[field] !== core[field]) {
            fail(
              `conflicting usage record for ${occurrence.sourceSessionId}/${occurrence.usageId}: field ${field} differs`,
            );
          }
        }
      }
      entry.occurrences.push(occurrence);
    }
  });

  for (const interactionId of selectedInteractions) {
    const turns = allMainTurns.get(interactionId);
    if (!turns || turns.length === 0) {
      fail(`selected interaction is not a top-level main-agent interaction: ${interactionId}`);
    }
    for (const turn of turns) {
      if (!turn.closed) {
        fail(`selected interaction has an incomplete turn: ${interactionId}`);
      }
    }
    let lastTurn = turns[0];
    let maxEndOrder = -1;
    for (const turn of turns) {
      if (turn.startOrder > lastTurn.startOrder) lastTurn = turn;
      if (turn.endOrder > maxEndOrder) maxEndOrder = turn.endOrder;
    }
    if (!lastTurn.finalResponsePersisted) {
      fail(`selected interaction has no persisted final assistant response: ${interactionId}`);
    }
    for (const order of allUserMessages.get(interactionId) || []) {
      if (order > maxEndOrder) {
        fail(`selected interaction has an incomplete continuation after its last turn: ${interactionId}`);
      }
    }
  }

  for (const agentId of selectedAgents) {
    if (!allSubagentKeys.has(`sub:${agentId}`)) {
      fail(`selected agent is not a completed subagent: ${agentId}`);
    }
  }

  const boundariesForOccurrence = (occurrence) => {
    const boundaries = [];
    const interactionKey = interactionBoundary(occurrence.candidateInteraction);
    if (selectedInteractionSet.has(interactionKey)) boundaries.push(interactionKey);
    if (occurrence.agentKey !== "main") {
      for (const agentKey of occurrence.agentAncestors) {
        const agentKeyBoundary = agentBoundary(agentKey.slice(4));
        if (selectedAgentSet.has(agentKeyBoundary)) {
          boundaries.push(agentKeyBoundary);
        }
      }
    }
    return boundaries;
  };

  const requests = [];
  const boundaryRequests = new Map();
  for (const boundary of selectedBoundaries) boundaryRequests.set(boundary, []);
  for (const entry of identities.values()) {
    const selectedCandidates = new Set();
    for (const occurrence of entry.occurrences) {
      for (const boundary of boundariesForOccurrence(occurrence)) {
        selectedCandidates.add(boundary);
      }
    }
    if (selectedCandidates.size > 1) {
      fail(
        `conflicting attribution for usage ${entry.sourceSessionId}/${entry.usageId}`,
      );
    }
    if (selectedCandidates.size === 0) continue;
    const boundary = [...selectedCandidates][0];
    const matching = entry.occurrences.filter((occurrence) =>
      boundariesForOccurrence(occurrence).includes(boundary),
    );
    matching.sort(
      (a, b) =>
        cmpStr(agentDisplay(a.agentKey), agentDisplay(b.agentKey)) ||
        cmpStr(a.turnId, b.turnId) ||
        a.order - b.order,
    );
    const occurrence = matching[0];
    const core = entry.core;
    const request = {
      sourceSessionId: entry.sourceSessionId,
      usageId: entry.usageId,
      sequence: core.sequence,
      model: core.model,
      interactionId: occurrence.candidateInteraction,
      agentId: occurrence.agentKey === "main" ? "main" : occurrence.agentKey.slice(4),
      turnId: occurrence.turnId,
      inputTokens: core.inputTokens,
      outputTokens: core.outputTokens,
      cacheReadTokens: core.cacheReadTokens,
      cacheWriteTokens: core.cacheWriteTokens,
      reasoningTokens: core.reasoningTokens,
      totalTokens: core.inputTokens + core.outputTokens,
    };
    requests.push(request);
    boundaryRequests.get(boundary).push(request);
  }

  for (const [boundary, matched] of boundaryRequests) {
    if (matched.length === 0) {
      if (boundary.startsWith(INTERACTION_BOUNDARY_PREFIX)) {
        fail(
          `selected interaction has no attributed requests: ${boundaryDisplay(boundary)}`,
        );
      }
      fail(`selected agent has no attributed requests: ${boundaryDisplay(boundary)}`);
    }
  }

  return { requests, boundaryRequests };
}

function summarizeRequests(requests) {
  const modelMap = new Map();
  for (const request of requests) {
    let model = modelMap.get(request.model);
    if (!model) {
      model = {
        model: request.model,
        requests: 0,
        inputTokens: 0,
        outputTokens: 0,
        cacheReadTokens: 0,
        cacheWriteTokens: 0,
        reasoningTokens: 0,
        totalTokens: 0,
      };
      modelMap.set(request.model, model);
    }
    model.requests += 1;
    model.inputTokens += request.inputTokens;
    model.outputTokens += request.outputTokens;
    model.cacheReadTokens += request.cacheReadTokens;
    model.cacheWriteTokens += request.cacheWriteTokens;
    model.reasoningTokens += request.reasoningTokens;
    model.totalTokens += request.totalTokens;
  }
  const models = [...modelMap.values()].sort((a, b) => cmpStr(a.model, b.model));
  const sortedRequests = [...requests].sort(
    (a, b) =>
      cmpStr(a.sourceSessionId, b.sourceSessionId) ||
      a.sequence - b.sequence ||
      cmpStr(a.usageId, b.usageId),
  );
  return {
    models,
    requests: sortedRequests,
    requestCount: requests.length,
    totalTokens: requests.reduce((sum, request) => sum + request.totalTokens, 0),
  };
}

function validateRunRecord(value, label, filePath) {
  if (!isObject(value)) {
    fail(`${label} must be a JSON object: ${filePath}`);
  }
  const keys = Object.keys(value);
  if (
    keys.length !== RUN_RECORD_KEYS.length ||
    !RUN_RECORD_KEYS.every((key) =>
      Object.prototype.hasOwnProperty.call(value, key),
    )
  ) {
    fail(
      `${label} must have exactly the keys ticketId, sessionLogPath, and interactionIds: ${filePath}`,
    );
  }
  if (typeof value.ticketId !== "string" || !TICKET_ID_RE.test(value.ticketId)) {
    fail(`${label} has an invalid ticketId: ${filePath}`);
  }
  if (!isNonEmptyString(value.sessionLogPath)) {
    fail(`${label} requires a nonempty sessionLogPath: ${filePath}`);
  }
  if (!Array.isArray(value.interactionIds) || value.interactionIds.length === 0) {
    fail(`${label} requires a nonempty interactionIds array: ${filePath}`);
  }
  const seen = new Set();
  for (const interactionId of value.interactionIds) {
    if (!isNonEmptyString(interactionId)) {
      fail(`${label} interaction IDs must be nonempty strings: ${filePath}`);
    }
    if (seen.has(interactionId)) {
      fail(`${label} has duplicate interaction ID ${interactionId}: ${filePath}`);
    }
    seen.add(interactionId);
  }
  return value;
}

function readRunRecordFile(runFolder, name, label) {
  const filePath = path.join(runFolder, name);
  let stat;
  try {
    stat = fs.lstatSync(filePath);
  } catch (error) {
    if (error.code === "ENOENT") {
      fail(`missing ${label}: ${filePath}`);
    }
    fail(`cannot read ${label}: ${filePath}`);
  }
  if (!stat.isFile()) {
    fail(`${label} is not a regular file: ${filePath}`);
  }
  let buffer;
  try {
    buffer = fs.readFileSync(filePath);
  } catch {
    fail(`cannot read ${label}: ${filePath}`);
  }
  let text;
  try {
    text = new TextDecoder("utf-8", { fatal: true }).decode(buffer);
  } catch {
    fail(`${label} is not valid UTF-8: ${filePath}`);
  }
  let value;
  try {
    value = JSON.parse(text);
  } catch {
    fail(`malformed JSON in ${label}: ${filePath}`);
  }
  validateRunRecord(value, label, filePath);
  return value;
}

function readRunUsageRecord(runFolder) {
  let stat;
  try {
    stat = fs.lstatSync(runFolder);
  } catch (error) {
    if (error.code === "ENOENT") {
      fail(`missing run folder: ${runFolder}`);
    }
    fail(`cannot read run folder: ${runFolder}`);
  }
  if (!stat.isDirectory()) {
    fail(`run folder is not a directory: ${runFolder}`);
  }
  const start = readRunRecordFile(runFolder, RUN_START_RECORD, "start run record");
  const completion = readRunRecordFile(
    runFolder,
    RUN_COMPLETION_RECORD,
    "completion run record",
  );
  if (start.ticketId !== completion.ticketId) {
    fail(`start and completion run records disagree on ticketId: ${runFolder}`);
  }
  if (start.sessionLogPath !== completion.sessionLogPath) {
    fail(
      `start and completion run records disagree on sessionLogPath: ${runFolder}`,
    );
  }
  const completionIds = new Set(completion.interactionIds);
  for (const interactionId of start.interactionIds) {
    if (!completionIds.has(interactionId)) {
      fail(
        `completion run record drops start interaction ${interactionId}: ${runFolder}`,
      );
    }
  }
  return {
    ticketId: completion.ticketId,
    sessionLogPath: completion.sessionLogPath,
    interactionIds: completion.interactionIds,
  };
}

function runRecordPathExists(filePath) {
  try {
    fs.lstatSync(filePath);
    return true;
  } catch (error) {
    if (error.code === "ENOENT") return false;
    fail(`cannot read run record: ${filePath}`);
  }
}

const RUN_FOLDER_ROOTS = [
  ["harness", "runs"],
  ["harness", "archive", "runs"],
];

function runRecordFolders(ticketId, failOnReadError) {
  const prefix = ticketId === null ? "" : `${ticketId}-`;
  const folders = [];
  for (const parts of RUN_FOLDER_ROOTS) {
    const dir = path.join(process.cwd(), ...parts);
    let entries;
    try {
      entries = fs.readdirSync(dir, { withFileTypes: true });
    } catch (error) {
      if (error.code === "ENOENT") continue;
      if (failOnReadError) fail(`cannot read run folders: ${dir}`);
      continue;
    }
    for (const entry of entries) {
      if (entry.isDirectory() && entry.name.startsWith(prefix)) {
        folders.push(path.join(dir, entry.name));
      }
    }
  }
  return folders.sort(
    (a, b) => cmpStr(path.basename(a), path.basename(b)) || cmpStr(a, b),
  );
}

function ticketUsageRecords(ticketId) {
  const folders = runRecordFolders(ticketId, true);
  const records = [];
  for (const folder of folders) {
    const hasStart = runRecordPathExists(path.join(folder, RUN_START_RECORD));
    const hasCompletion = runRecordPathExists(
      path.join(folder, RUN_COMPLETION_RECORD),
    );
    if (!hasStart && !hasCompletion) continue;
    let record;
    if (hasStart && hasCompletion) {
      record = readRunUsageRecord(folder);
    } else if (hasStart) {
      record = readRunRecordFile(
        folder,
        RUN_START_RECORD,
        "start run record",
      );
    } else {
      record = readRunUsageRecord(folder);
    }
    if (record.ticketId !== ticketId) {
      fail(
        `run record ticketId ${record.ticketId} does not match requested ticket ${ticketId}: ${folder}`,
      );
    }
    records.push(record);
  }
  if (records.length === 0) {
    fail(`no token-usage run records found for ticket: ${ticketId}`);
  }
  return records;
}

function allUsageRunRecords() {
  const folders = runRecordFolders(null, false);
  const records = [];
  for (const folder of folders) {
    const hasStart = runRecordPathExists(path.join(folder, RUN_START_RECORD));
    const hasCompletion = runRecordPathExists(
      path.join(folder, RUN_COMPLETION_RECORD),
    );
    if (!hasStart && !hasCompletion) continue;
    try {
      let record;
      if (hasStart && hasCompletion) {
        record = readRunUsageRecord(folder);
      } else if (hasStart) {
        record = readRunRecordFile(folder, RUN_START_RECORD, "start run record");
      } else {
        record = readRunUsageRecord(folder);
      }
      records.push(record);
    } catch {
      continue;
    }
  }
  return records;
}

function assertTicketInteractionsUnshared(selectedRecords, ticketIds) {
  const selectedTickets = new Set(ticketIds);
  const selectedInteractions = new Set();
  for (const record of selectedRecords) {
    for (const interactionId of record.interactionIds) {
      selectedInteractions.add(interactionId);
    }
  }
  if (selectedInteractions.size === 0) return;
  for (const record of allUsageRunRecords()) {
    if (selectedTickets.has(record.ticketId)) continue;
    for (const interactionId of record.interactionIds) {
      if (selectedInteractions.has(interactionId)) {
        fail(`shared interaction mapped to multiple tickets: ${interactionId}`);
      }
    }
  }
}

function parseArgs(argv) {
  if (argv.length === 0) usageDie("missing command");
  const command = argv[0];
  if (command !== "report" && command !== "update-plan") {
    usageDie("unknown command");
  }
  const opts = {
    command,
    sessions: [],
    interactions: [],
    agents: [],
    maps: [],
    runs: [],
    tickets: [],
    plan: undefined,
    ticket: undefined,
  };
  const allowed =
    command === "report"
      ? new Set(["--session", "--interaction", "--agent", "--ticket", "--run"])
      : new Set(["--plan", "--session", "--map", "--run", "--ticket"]);
  const singles = new Set();

  for (let index = 1; index < argv.length; index += 1) {
    const flag = argv[index];
    if (!flag.startsWith("--")) usageDie("unexpected positional argument");
    if (!allowed.has(flag)) usageDie(`unknown flag ${flag}`);
    if (index + 1 >= argv.length) usageDie(`missing value for ${flag}`);
    const value = argv[index + 1];
    if (value === "" || value.startsWith("--")) {
      usageDie(`missing value for ${flag}`);
    }
    index += 1;
    if (flag === "--session") opts.sessions.push(value);
    else if (flag === "--interaction") opts.interactions.push(value);
    else if (flag === "--agent") opts.agents.push(value);
    else if (flag === "--map") opts.maps.push(value);
    else if (flag === "--run") {
      if (command === "report") {
        if (singles.has(flag)) usageDie("duplicate flag --run");
        singles.add(flag);
      }
      opts.runs.push(value);
    } else if (flag === "--ticket") {
      if (command === "report") {
        if (singles.has(flag)) usageDie(`duplicate flag ${flag}`);
        singles.add(flag);
        opts.ticket = value;
      } else {
        opts.tickets.push(value);
      }
    } else {
      if (singles.has(flag)) usageDie(`duplicate flag ${flag}`);
      singles.add(flag);
      opts.plan = value;
    }
  }

  const hasRun = opts.runs.length > 0;
  if (command === "report") {
    const hasExplicitInputs =
      opts.sessions.length > 0 ||
      opts.interactions.length > 0 ||
      opts.agents.length > 0;
    if (hasRun) {
      if (
        opts.sessions.length > 0 ||
        opts.interactions.length > 0 ||
        opts.agents.length > 0 ||
        opts.ticket !== undefined
      ) {
        usageDie(
          "--run cannot be combined with --session, --interaction, --agent, or --ticket",
        );
      }
      return opts;
    }
    if (opts.ticket !== undefined && !hasExplicitInputs) {
      if (!TICKET_ID_RE.test(opts.ticket)) usageDie("invalid --ticket id");
      return opts;
    }
    if (opts.sessions.length === 0) usageDie("missing --session");
    if (opts.interactions.length === 0 && opts.agents.length === 0) {
      usageDie("missing --interaction or --agent");
    }
    return opts;
  }

  if (opts.tickets.length > 0) {
    if (opts.sessions.length > 0 || opts.maps.length > 0 || hasRun) {
      usageDie("--ticket cannot be combined with --session, --map, or --run");
    }
    const seenTickets = new Set();
    for (const ticketId of opts.tickets) {
      if (!TICKET_ID_RE.test(ticketId)) usageDie("invalid --ticket id");
      if (seenTickets.has(ticketId)) {
        usageDie(`duplicate --ticket value: ${ticketId}`);
      }
      seenTickets.add(ticketId);
    }
    if (opts.plan === undefined) {
      opts.plan = path.join(process.cwd(), "harness", "plan.md");
    }
    return opts;
  }

  if (opts.plan === undefined) usageDie("missing --plan");
  if (hasRun) {
    if (opts.sessions.length > 0 || opts.maps.length > 0) {
      usageDie("--run cannot be combined with --session or --map");
    }
    return opts;
  }
  if (opts.sessions.length === 0) usageDie("missing --session");
  if (opts.maps.length === 0) usageDie("missing --map");
  return opts;
}

function parseMaps(values) {
  const maps = new Map();
  for (const value of values) {
    const separator = value.indexOf("=");
    if (separator <= 0 || separator === value.length - 1) {
      usageDie(
        "invalid --map value; expected <ticket-id>=<boundary-id>[,<boundary-id>...]",
      );
    }
    const ticketId = value.slice(0, separator);
    if (!TICKET_ID_RE.test(ticketId)) usageDie("invalid --map ticket id");
    const boundaries = value.slice(separator + 1).split(",");
    for (const boundaryValue of boundaries) {
      if (boundaryValue.length === 0) usageDie("invalid --map boundary id");
      if (boundaryValue === AGENT_BOUNDARY_PREFIX) {
        usageDie("invalid --map agent boundary id");
      }
    }
    if (!maps.has(ticketId)) maps.set(ticketId, new Set());
    for (const boundaryValue of boundaries) {
      maps.get(ticketId).add(parseBoundary(boundaryValue));
    }
  }
  return maps;
}

function splitLines(text) {
  const lines = [];
  let index = 0;
  while (index < text.length) {
    const newline = text.indexOf("\n", index);
    if (newline === -1) {
      lines.push({ text: text.slice(index), eol: "" });
      break;
    }
    if (newline > index && text[newline - 1] === "\r") {
      lines.push({ text: text.slice(index, newline - 1), eol: "\r\n" });
    } else {
      lines.push({ text: text.slice(index, newline), eol: "\n" });
    }
    index = newline + 1;
  }
  return lines;
}

const splitCells = (rawLine) => rawLine.slice(1, -1).split("|");
const isTableish = (text) =>
  text.length > 0 && (text.startsWith("|") || text.endsWith("|"));

function parsePlan(text) {
  const lines = splitLines(text);

  const headingIndices = new Map();
  for (const group of GROUPS) {
    const heading = `### ${group}`;
    const indices = [];
    lines.forEach((line, index) => {
      if (line.text === heading) indices.push(index);
    });
    if (indices.length !== 1) {
      fail(`plan must contain exactly one "${heading}" heading`);
    }
    headingIndices.set(group, indices[0]);
  }

  const tables = [];
  const ticketIndex = new Map();
  for (const group of GROUPS) {
    const headingIdx = headingIndices.get(group);
    let sectionEnd = lines.length;
    for (let index = headingIdx + 1; index < lines.length; index += 1) {
      if (/^#{1,6} /.test(lines[index].text)) {
        sectionEnd = index;
        break;
      }
    }
    const runs = [];
    let current = null;
    for (let index = headingIdx + 1; index < sectionEnd; index += 1) {
      if (isTableish(lines[index].text)) {
        if (!current) {
          current = { start: index, end: index + 1 };
          runs.push(current);
        } else {
          current.end = index + 1;
        }
      } else {
        current = null;
      }
    }
    if (runs.length === 0) fail(`missing ticket table in "${group}" section`);
    if (runs.length > 1) fail(`multiple ticket tables in "${group}" section`);
    const run = runs[0];

    for (let index = run.start; index < run.end; index += 1) {
      const raw = lines[index].text;
      if (raw.length < 2 || !raw.startsWith("|") || !raw.endsWith("|")) {
        fail(`malformed ticket table line in "${group}" section`);
      }
    }
    if (run.end - run.start < 2) {
      fail(`missing separator row in "${group}" table`);
    }

    const headerCells = splitCells(lines[run.start].text).map((cell) => cell.trim());
    let cols;
    if (headerCells.length === 4) {
      if (headerCells.includes("Tokens")) {
        fail(`Tokens column must be trailing after Done on in "${group}" table`);
      }
      if (
        headerCells[0] !== "Ticket" ||
        headerCells[1] !== "Status" ||
        headerCells[2] !== "Specification" ||
        headerCells[3] !== "Done on"
      ) {
        fail(`malformed ticket table header in "${group}" section`);
      }
      cols = 4;
    } else if (headerCells.length === 5) {
      if (
        headerCells[0] !== "Ticket" ||
        headerCells[1] !== "Status" ||
        headerCells[2] !== "Specification" ||
        headerCells[3] !== "Done on" ||
        headerCells[4] !== "Tokens"
      ) {
        fail(`malformed ticket table header in "${group}" section`);
      }
      cols = 5;
    } else {
      fail(`malformed ticket table header in "${group}" section`);
    }

    const separatorCells = splitCells(lines[run.start + 1].text);
    if (
      separatorCells.length !== cols ||
      separatorCells.some((cell) => !SEP_RE.test(cell.trim()))
    ) {
      fail(`malformed ticket table separator in "${group}" section`);
    }

    const rows = [];
    for (let index = run.start + 2; index < run.end; index += 1) {
      const cells = splitCells(lines[index].text);
      if (cells.length !== cols) {
        fail(`malformed ticket table row in "${group}" section`);
      }
      const linkMatch = /^\[([^\]]+)\]\(([^)]+)\)$/.exec(cells[0].trim());
      if (
        !linkMatch ||
        linkMatch[1].trim() === "" ||
        linkMatch[2].trim() === ""
      ) {
        fail(`malformed ticket link in "${group}" table`);
      }
      const ticketId = linkMatch[1];
      if (!STATUSES.has(cells[1].trim())) {
        fail(`invalid ticket status in "${group}" table`);
      }
      const doneOn = cells[3].trim();
      if (doneOn !== "" && !DATE_RE.test(doneOn)) {
        fail(`invalid Done on value in "${group}" table`);
      }
      if (cols === 5) {
        const tokenCell = cells[4].trim();
        if (tokenCell !== "" && !ZERO_RE.test(tokenCell)) {
          fail(`invalid Tokens value for ticket ${ticketId} in "${group}" table`);
        }
      }
      if (ticketIndex.has(ticketId)) {
        fail(`duplicate ticket id in plan tables: ${ticketId}`);
      }
      const row = { group, lineIndex: index, ticketId };
      rows.push(row);
      ticketIndex.set(ticketId, row);
    }
    tables.push({ group, cols, run, rows });
  }

  const summaryHeadingIndices = [];
  lines.forEach((line, index) => {
    if (line.text === SUMMARY_HEADING) summaryHeadingIndices.push(index);
  });
  if (summaryHeadingIndices.length > 1) {
    fail(`duplicate "${SUMMARY_HEADING}" heading`);
  }
  let summary = null;
  if (summaryHeadingIndices.length === 1) {
    const headingIdx = summaryHeadingIndices[0];
    let sectionEnd = lines.length;
    for (let index = headingIdx + 1; index < lines.length; index += 1) {
      if (/^##(?!#)(\s|$)/.test(lines[index].text)) {
        sectionEnd = index;
        break;
      }
    }
    const nonblank = [];
    for (let index = headingIdx + 1; index < sectionEnd; index += 1) {
      if (lines[index].text.trim() !== "") nonblank.push(index);
    }
    if (nonblank.length !== 8) {
      fail(`malformed "${SUMMARY_HEADING}" section`);
    }
    for (let offset = 0; offset < 8; offset += 1) {
      if (nonblank[offset] !== nonblank[0] + offset) {
        fail(`malformed "${SUMMARY_HEADING}" table`);
      }
    }
    for (let offset = 0; offset < 8; offset += 1) {
      const raw = lines[nonblank[0] + offset].text;
      if (raw.length < 2 || !raw.startsWith("|") || !raw.endsWith("|")) {
        fail(`malformed "${SUMMARY_HEADING}" table`);
      }
    }
    const headerCells = splitCells(lines[nonblank[0]].text).map((cell) => cell.trim());
    if (
      headerCells.length !== 3 ||
      headerCells[0] !== "Group" ||
      headerCells[1] !== "Recorded tickets" ||
      headerCells[2] !== "Tokens"
    ) {
      fail(`malformed "${SUMMARY_HEADING}" table header`);
    }
    const separatorCells = splitCells(lines[nonblank[1]].text);
    if (
      separatorCells.length !== 3 ||
      separatorCells.some((cell) => !SEP_RE.test(cell.trim()))
    ) {
      fail(`malformed "${SUMMARY_HEADING}" table separator`);
    }
    const expectedGroups = [...GROUPS, "Total"];
    for (let offset = 0; offset < 6; offset += 1) {
      const cells = splitCells(lines[nonblank[2 + offset]].text).map((cell) => cell.trim());
      if (
        cells.length !== 3 ||
        cells[0] !== expectedGroups[offset] ||
        !ZERO_RE.test(cells[1]) ||
        !ZERO_RE.test(cells[2])
      ) {
        fail(`malformed "${SUMMARY_HEADING}" table row`);
      }
    }
    summary = { tableStart: nonblank[0] };
  }

  return { lines, tables, ticketIndex, summary };
}

function readPlanFile(planPath) {
  let stat;
  try {
    stat = fs.statSync(planPath);
  } catch {
    fail(`cannot read plan file: ${planPath}`);
  }
  if (stat.isDirectory()) fail(`plan path is a directory: ${planPath}`);
  if (!stat.isFile()) fail(`plan path is not a regular file: ${planPath}`);
  let buffer;
  try {
    buffer = fs.readFileSync(planPath);
  } catch {
    fail(`cannot read plan file: ${planPath}`);
  }
  let text;
  try {
    text = new TextDecoder("utf-8", { fatal: true }).decode(buffer);
  } catch {
    fail(`plan file is not valid UTF-8: ${planPath}`);
  }
  return { buffer, text };
}

const trailingCellRaw = (lineText) => {
  const lastPipe = lineText.length - 1;
  const previousPipe = lineText.lastIndexOf("|", lastPipe - 1);
  return lineText.slice(previousPipe + 1, lastPipe);
};

function fillTrailingCell(line, value) {
  const rawCell = trailingCellRaw(line.text);
  if (rawCell.trim() === "") {
    const lastPipe = line.text.length - 1;
    const previousPipe = line.text.lastIndexOf("|", lastPipe - 1);
    line.text =
      line.text.slice(0, previousPipe + 1) +
      " " +
      value +
      " " +
      line.text.slice(lastPipe);
    return;
  }
  const leading = rawCell.match(/^\s*/)[0];
  const trailing = rawCell.match(/\s*$/)[0];
  const lastPipe = line.text.length - 1;
  const previousPipe = line.text.lastIndexOf("|", lastPipe - 1);
  line.text =
    line.text.slice(0, previousPipe + 1) +
    leading +
    value +
    trailing +
    line.text.slice(lastPipe);
}

function runReport(opts) {
  let sessions = opts.sessions;
  let interactions = opts.interactions;
  let agents = opts.agents;
  let ticket = opts.ticket === undefined ? null : opts.ticket;
  if (opts.runs.length > 0) {
    const record = readRunUsageRecord(opts.runs[0]);
    sessions = [record.sessionLogPath];
    interactions = record.interactionIds;
    agents = [];
    ticket = record.ticketId;
  } else if (
    opts.ticket !== undefined &&
    opts.sessions.length === 0 &&
    opts.interactions.length === 0 &&
    opts.agents.length === 0
  ) {
    const records = ticketUsageRecords(opts.ticket);
    assertTicketInteractionsUnshared(records, [opts.ticket]);
    sessions = [...new Set(records.map((record) => record.sessionLogPath))];
    interactions = records.flatMap((record) => record.interactionIds);
    agents = [];
  }
  const selected = [...new Set(interactions)].sort(cmpStr);
  const selectedAgents = [...new Set(agents)].sort(cmpStr);
  const { requests } = analyzeSessions(sessions, selected, selectedAgents);
  const summary = summarizeRequests(requests);
  const report = {
    version: 1,
    ticket,
    interactions: selected,
    agents: selectedAgents,
    requestCount: summary.requestCount,
    totalTokens: summary.totalTokens,
    models: summary.models,
    requests: summary.requests,
  };
  process.stdout.write(`${JSON.stringify(report, null, 2)}\n`);
}

function mapsFromRuns(runFolders) {
  const maps = new Map();
  const sessions = [];
  for (const runFolder of runFolders) {
    const record = readRunUsageRecord(runFolder);
    if (maps.has(record.ticketId)) {
      fail(`duplicate ticketId in run records: ${record.ticketId}`);
    }
    maps.set(
      record.ticketId,
      new Set(record.interactionIds.map((id) => interactionBoundary(id))),
    );
    if (!sessions.includes(record.sessionLogPath)) {
      sessions.push(record.sessionLogPath);
    }
  }
  return { maps, sessions };
}

function mapsFromTickets(ticketIds) {
  const maps = new Map();
  const sessions = [];
  const selectedRecords = [];
  for (const ticketId of ticketIds) {
    const records = ticketUsageRecords(ticketId);
    selectedRecords.push(...records);
    const boundaries = new Set();
    for (const record of records) {
      for (const interactionId of record.interactionIds) {
        boundaries.add(interactionBoundary(interactionId));
      }
      if (!sessions.includes(record.sessionLogPath)) {
        sessions.push(record.sessionLogPath);
      }
    }
    maps.set(ticketId, boundaries);
  }
  assertTicketInteractionsUnshared(selectedRecords, ticketIds);
  return { maps, sessions };
}

function formatSummaryTable(lines) {
  const rows = lines.map((line) =>
    line
      .slice(1, -1)
      .split("|")
      .map((cell) => cell.trim()),
  );
  const widths = rows[0].map((_, column) =>
    Math.max(3, ...rows.map((row) => row[column].length)),
  );
  return rows.map((row, index) =>
    `| ${row
      .map((cell, column) =>
        index === 1
          ? "-".repeat(widths[column])
          : cell.padEnd(widths[column]),
      )
      .join(" | ")} |`,
  );
}

function runUpdatePlan(opts) {
  let maps;
  let sessions;
  if (opts.tickets.length > 0) {
    ({ maps, sessions } = mapsFromTickets(opts.tickets));
  } else if (opts.runs.length > 0) {
    ({ maps, sessions } = mapsFromRuns(opts.runs));
  } else {
    maps = parseMaps(opts.maps);
    sessions = opts.sessions;
  }

  const boundaryOwner = new Map();
  for (const [ticketId, boundaries] of maps) {
    for (const boundary of boundaries) {
      const owner = boundaryOwner.get(boundary);
      if (owner !== undefined && owner !== ticketId) {
        if (boundary.startsWith(INTERACTION_BOUNDARY_PREFIX)) {
          fail(
            `shared interaction mapped to multiple tickets: ${boundaryDisplay(boundary)}`,
          );
        }
        fail(
          `shared agent boundary mapped to multiple tickets: ${boundaryDisplay(boundary)}`,
        );
      }
      boundaryOwner.set(boundary, ticketId);
    }
  }

  const { buffer: inputBuffer, text } = readPlanFile(opts.plan);
  const plan = parsePlan(text);
  for (const ticketId of maps.keys()) {
    if (!plan.ticketIndex.has(ticketId)) {
      fail(`mapped ticket is not in the plan ticket tables: ${ticketId}`);
    }
  }

  const selectedInteractions = [];
  const selectedAgents = [];
  for (const boundary of [...boundaryOwner.keys()].sort(cmpStr)) {
    if (boundary.startsWith(INTERACTION_BOUNDARY_PREFIX)) {
      selectedInteractions.push(boundaryDisplay(boundary));
    } else {
      selectedAgents.push(boundaryDisplay(boundary));
    }
  }
  const { boundaryRequests } = analyzeSessions(
    sessions,
    selectedInteractions,
    selectedAgents,
  );

  const ticketStats = new Map();
  for (const [ticketId, boundaries] of maps) {
    const matched = [];
    for (const boundary of boundaries) {
      matched.push(...(boundaryRequests.get(boundary) || []));
    }
    if (matched.length === 0) {
      fail(`mapped ticket has no attributed requests: ${ticketId}`);
    }
    ticketStats.set(ticketId, {
      tokens: matched.reduce((sum, request) => sum + request.totalTokens, 0),
      requests: matched.length,
    });
  }

  for (const table of plan.tables) {
    if (table.cols === 4) {
      const headerLine = plan.lines[table.run.start];
      headerLine.text = `${headerLine.text} Tokens |`;
      const separatorLine = plan.lines[table.run.start + 1];
      const lastCellRaw = trailingCellRaw(separatorLine.text);
      separatorLine.text = `${separatorLine.text}${lastCellRaw}|`;
      for (const row of table.rows) {
        plan.lines[row.lineIndex].text = `${plan.lines[row.lineIndex].text}  |`;
      }
      table.cols = 5;
    }
  }

  for (const [ticketId, stats] of ticketStats) {
    const row = plan.ticketIndex.get(ticketId);
    fillTrailingCell(plan.lines[row.lineIndex], String(stats.tokens));
  }

  const groupStats = new Map();
  for (const table of plan.tables) {
    let recorded = 0;
    let tokens = 0;
    for (const row of table.rows) {
      const trimmed = trailingCellRaw(plan.lines[row.lineIndex].text).trim();
      if (trimmed !== "") {
        recorded += 1;
        tokens += Number(trimmed);
      }
    }
    groupStats.set(table.group, { recorded, tokens });
  }
  let totalRecorded = 0;
  let totalTokens = 0;
  for (const group of GROUPS) {
    totalRecorded += groupStats.get(group).recorded;
    totalTokens += groupStats.get(group).tokens;
  }
  const summaryLines = formatSummaryTable([
    "| Group | Recorded tickets | Tokens |",
    "| --- | --- | --- |",
    ...GROUPS.map(
      (group) =>
        `| ${group} | ${groupStats.get(group).recorded} | ${groupStats.get(group).tokens} |`,
    ),
    `| Total | ${totalRecorded} | ${totalTokens} |`,
  ]);

  if (plan.summary) {
    for (let offset = 0; offset < 8; offset += 1) {
      plan.lines[plan.summary.tableStart + offset].text = summaryLines[offset];
    }
  }

  let outputText = plan.lines.map((line) => `${line.text}${line.eol}`).join("");
  if (!plan.summary) {
    if (!outputText.endsWith("\n")) outputText += "\n";
    outputText += `\n${SUMMARY_HEADING}\n\n${summaryLines.join("\n")}\n`;
  }

  const outputBuffer = Buffer.from(outputText, "utf8");
  const unchanged = outputBuffer.equals(inputBuffer);
  if (!unchanged) {
    try {
      fs.writeFileSync(opts.plan, outputBuffer);
    } catch {
      fail(`cannot write plan file: ${opts.plan}`);
    }
  }

  const ticketLines = [...ticketStats.keys()].sort(cmpStr).map((ticketId) => {
    const stats = ticketStats.get(ticketId);
    return `OK: ${ticketId} ${stats.tokens} tokens (${stats.requests} requests)`;
  });
  process.stdout.write(`${ticketLines.join("\n")}\n`);
  process.stdout.write(
    `OK: plan ${unchanged ? "unchanged" : "updated"}: ${opts.plan}\n`,
  );
}

function main() {
  try {
    const opts = parseArgs(process.argv.slice(2));
    if (opts.command === "report") runReport(opts);
    else runUpdatePlan(opts);
  } catch (error) {
    if (error instanceof UsageError) {
      process.stderr.write(`FAIL: ${error.message}\n`);
      process.exit(2);
    }
    if (error instanceof Failure) {
      process.stderr.write(`FAIL: ${error.message}\n`);
      process.exit(1);
    }
    process.stderr.write(`FAIL: internal error: ${error?.name ?? "Error"}\n`);
    process.exit(1);
  }
}

main();
