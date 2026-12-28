#!/usr/bin/env node
// Shared ticket-run automation for the lightweight and full lanes.
// Run from the repository root; --help lists lifecycle and manual commands.
// The tool owns mechanics (branch, ledger lifecycle, checks, commits, merge); it cannot
// judge semantics. Eligibility and acceptance-criteria review stay with the agents.
import { spawnSync } from "node:child_process";
import crypto from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

class Failure extends Error {}
const die = (message) => {
  throw new Failure(message);
};

const TRAILER =
  "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>";
const PLAN = "harness/plan.md";
const LEARNING_TOPIC_RE =
  /^learnings\/[a-z0-9]+(?:-[a-z0-9]+)*\.md$/;
const ID_RE = /^(Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*$/;
const MAX_REVISIONS = 3;
const MAX_PASSES = 1 + MAX_REVISIONS;
const PASS_ARTIFACT_RE =
  /^(handoff|changed-paths|evaluation)-([1-9][0-9]*)(\.md|\.txt)$/;
const FLAGS = [
  "noBehaviorChange",
  "noSecurityChange",
  "noApiChange",
  "noDependencyChange",
  "noPolicyChange",
];
const PRETTIER = "frontend/node_modules/.bin/prettier";
const TOKEN_USAGE_START_RECORD = "token-usage.start.json";
const TOKEN_USAGE_COMPLETION_RECORD = "token-usage.json";
const TOKEN_USAGE_RECORD_KEYS = ["ticketId", "sessionLogPath", "interactionIds"];
const DECLARATION_CORRECTION_PREFIX = "declaration-correction-";
const DECLARATION_CORRECTION_NAME_RE =
  /^declaration-correction-([1-9][0-9]*)\.json$/;
const DECLARATION_CORRECTION_KEYS = [
  "version",
  "sequence",
  "ticketId",
  "pass",
  "correctionClass",
  "sourceArtifact",
  "correctedArtifact",
  "declaration",
  "gapKind",
  "requiredForm",
  "failureEvidence",
  "technicalVerdict",
  "technicalVerdictArtifact",
  "implementationSha",
  "originalArtifactSha256",
  "correctedArtifactSha256",
];
const DECLARATION_CORRECTION_DECLARATIONS = new Set([
  "LEARNINGS:",
  "LEARNINGS LOADED:",
  "SPEC CHANGE:",
  "handoff-metadata",
]);
const DECLARATION_CORRECTION_VERDICTS = new Set([
  "none",
  "pass",
  "revise",
  "awaiting-human",
]);
const USAGE = `usage (run from the repository root):
  node harness/scripts/run-ticket.mjs route <ticket-id>
  node harness/scripts/run-ticket.mjs start <ticket-id> [--session <path> --interaction <id> ...]
  node harness/scripts/run-ticket.mjs check <run-folder>
  node harness/scripts/run-ticket.mjs check-topics <run-folder>
  node harness/scripts/run-ticket.mjs commit <run-folder> <message>
  node harness/scripts/run-ticket.mjs revise <run-folder> <evaluation-N.md>
  node harness/scripts/run-ticket.mjs amend <run-folder> <ticket-commit-sha> <authorization-record>
  node harness/scripts/run-ticket.mjs human-acceptance-sha-check <run-folder> <record-file>
  node harness/scripts/run-ticket.mjs commit-staged <message>
  node harness/scripts/run-ticket.mjs manual-event <run-folder> <message>
  node harness/scripts/run-ticket.mjs manual-handoff-gate <run-folder> <pass>
  node harness/scripts/run-ticket.mjs manual-manifest <run-folder> <pass> <entry-sha> <final-sha>
  node harness/scripts/run-ticket.mjs manual-status <run-folder> <in-progress|failed|awaiting-human>
  node harness/scripts/run-ticket.mjs manual-token-usage-start <run-folder> --session <path> --interaction <id> ...
  node harness/scripts/run-ticket.mjs manual-token-usage-complete <run-folder> --session <path> --interaction <id> ...
  node harness/scripts/run-ticket.mjs manual-record-check <run-folder>
  node harness/scripts/run-ticket.mjs tool-record-check <run-folder>
  node harness/scripts/run-ticket.mjs manual-merge-message-check <run-folder> <message-filename>
  node harness/scripts/run-ticket.mjs manual-merge-check <run-folder> <target-branch> <baseline-sha> <closeout-sha> <merge-sha> <message-filename>
  node harness/scripts/run-ticket.mjs closeout <run-folder> [<approval-json>] [--session <path> --interaction <id> ...]`;

let ROOT = process.cwd();

// ---------- process and git helpers ----------

const sha256 = (data) => crypto.createHash("sha256").update(data).digest("hex");

function run(command, args, options = {}) {
  const result = spawnSync(command, args, {
    cwd: options.cwd ?? ROOT,
    encoding: options.encoding === undefined ? "utf8" : options.encoding,
    input: options.input,
    maxBuffer: 1 << 30,
  });
  return {
    status: result.status,
    signal: result.signal,
    error: result.error,
    stdout: result.stdout ?? "",
    stderr: result.stderr ?? "",
  };
}

const git = (args, options) =>
  run("git", ["--literal-pathspecs", ...args], options);

function gitOk(args) {
  const result = git(args);
  if (result.error || result.status !== 0) {
    die(
      `git ${args.join(" ")} failed: ${(result.stderr || String(result.error)).trim()}`,
    );
  }
  return result.stdout;
}

const gitList = (args) => gitOk(args).split("\0").filter(Boolean);
const branchName = () => gitOk(["rev-parse", "--abbrev-ref", "HEAD"]).trim();
const headSha = () => gitOk(["rev-parse", "HEAD"]).trim();
const sameSet = (a, b) =>
  a.length === b.length &&
  [...a].sort().join("\0") === [...b].sort().join("\0");

function now() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, "0");
  const offset = -d.getTimezoneOffset();
  const abs = Math.abs(offset);
  return (
    `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}` +
    `${offset < 0 ? "-" : "+"}${p(Math.floor(abs / 60))}:${p(abs % 60)}`
  );
}

function readRegular(rel) {
  assertNoSymlinks([rel]);
  const stat = fs.lstatSync(path.join(ROOT, rel), { throwIfNoEntry: false });
  if (!stat || !stat.isFile()) {
    die(`${rel} is missing or not a regular file`);
  }
  return fs.readFileSync(path.join(ROOT, rel));
}

const ticketPath = (id, done = false) =>
  `harness/tickets/${done ? "done/" : ""}${id}.md`;

function validId(id) {
  if (!id || !ID_RE.test(id)) {
    die(`invalid ticket id: ${id ?? "(missing)"}`);
  }
  return id;
}

function validateTokenUsageRecord(value, label) {
  if (!value || typeof value !== "object" || Array.isArray(value)) {
    die(`${label} must be a JSON object`);
  }
  const keys = Object.keys(value);
  if (
    keys.length !== TOKEN_USAGE_RECORD_KEYS.length ||
    !TOKEN_USAGE_RECORD_KEYS.every((key) =>
      Object.prototype.hasOwnProperty.call(value, key),
    )
  ) {
    die(
      `${label} must have exactly the keys ticketId, sessionLogPath, and interactionIds`,
    );
  }
  if (typeof value.ticketId !== "string" || !ID_RE.test(value.ticketId)) {
    die(`${label} has an invalid ticketId`);
  }
  if (
    typeof value.sessionLogPath !== "string" ||
    value.sessionLogPath.length === 0
  ) {
    die(`${label} requires a nonempty sessionLogPath`);
  }
  if (!Array.isArray(value.interactionIds) || value.interactionIds.length === 0) {
    die(`${label} requires a nonempty interactionIds array`);
  }
  const seen = new Set();
  for (const interactionId of value.interactionIds) {
    if (typeof interactionId !== "string" || interactionId.length === 0) {
      die(`${label} interaction IDs must be nonempty strings`);
    }
    if (seen.has(interactionId)) {
      die(`${label} has duplicate interaction ID: ${interactionId}`);
    }
    seen.add(interactionId);
  }
  return value;
}

function parseMetadataOptions(args, startIndex) {
  let sessionLogPath;
  let sawSession = false;
  const interactionIds = [];
  for (let index = startIndex; index < args.length; index += 1) {
    const flag = args[index];
    if (flag !== "--session" && flag !== "--interaction") {
      if (flag.startsWith("--")) {
        die(`unknown metadata option: ${flag}`);
      }
      die(`unexpected argument: ${flag}`);
    }
    if (index + 1 >= args.length) {
      die(`missing value for ${flag}`);
    }
    const value = args[index + 1];
    if (value === "" || value.startsWith("--")) {
      die(`missing value for ${flag}`);
    }
    index += 1;
    if (flag === "--session") {
      if (sawSession) {
        die("duplicate --session option");
      }
      sawSession = true;
      sessionLogPath = value;
    } else {
      if (interactionIds.includes(value)) {
        die(`duplicate --interaction value: ${value}`);
      }
      interactionIds.push(value);
    }
  }
  if (sawSession && interactionIds.length === 0) {
    die("--session requires at least one --interaction");
  }
  if (!sawSession && interactionIds.length > 0) {
    die("--interaction requires --session");
  }
  if (!sawSession) {
    return null;
  }
  return { sessionLogPath, interactionIds };
}

function tokenUsageRecordFor(ticketId, metadata) {
  return validateTokenUsageRecord(
    {
      ticketId,
      sessionLogPath: metadata.sessionLogPath,
      interactionIds: [...metadata.interactionIds],
    },
    "token-usage metadata",
  );
}

function writeRunJsonRecord(dir, name, record, { overwrite = true } = {}) {
  const target = path.join(dir, name);
  const temporary = path.join(dir, `.${name}.tmp`);
  try {
    fs.writeFileSync(temporary, `${JSON.stringify(record, null, 2)}\n`);
    if (overwrite) {
      fs.renameSync(temporary, target);
    } else {
      fs.linkSync(temporary, target);
      fs.unlinkSync(temporary);
    }
  } catch (error) {
    try {
      fs.rmSync(temporary, { force: true, recursive: true });
    } catch {
      // Keep the original write failure.
    }
    if (!overwrite && error.code === "EEXIST") {
      die(`${name} already exists: ${path.relative(ROOT, target)}`);
    }
    die(`cannot write ${name}: ${error.message}`);
  }
}

function readStartTokenUsageRecord(ctx) {
  const rel = `${ctx.rel}/${TOKEN_USAGE_START_RECORD}`;
  assertNoSymlinks([rel]);
  const abs = path.join(ctx.dir, TOKEN_USAGE_START_RECORD);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (!stat) {
    return null;
  }
  if (!stat.isFile()) {
    die(`${TOKEN_USAGE_START_RECORD} must be a regular file`);
  }
  let text;
  try {
    text = new TextDecoder("utf-8", { fatal: true }).decode(
      fs.readFileSync(abs),
    );
  } catch {
    die(`cannot read ${TOKEN_USAGE_START_RECORD} as UTF-8`);
  }
  let value;
  try {
    value = JSON.parse(text);
  } catch {
    die(`${TOKEN_USAGE_START_RECORD} is not valid JSON`);
  }
  validateTokenUsageRecord(value, TOKEN_USAGE_START_RECORD);
  const ticketId = ctx.state?.ticketId ?? ctx.ticketId;
  if (value.ticketId !== ticketId) {
    die(
      `${TOKEN_USAGE_START_RECORD} ticketId does not match the run ticket ${ticketId}`,
    );
  }
  return value;
}

function requireCompletionMatchesStart(startRecord, completionRecord, label) {
  if (completionRecord.sessionLogPath !== startRecord.sessionLogPath) {
    die(`${label} session log path does not match the start record`);
  }
  const completionIds = new Set(completionRecord.interactionIds);
  for (const interactionId of startRecord.interactionIds) {
    if (!completionIds.has(interactionId)) {
      die(
        `${label} interaction IDs must include start interaction ID: ${interactionId}`,
      );
    }
  }
}

function resolveCloseoutTokenUsageRecord(ctx, metadata) {
  const startRecord = readStartTokenUsageRecord(ctx);
  if (!startRecord) {
    if (metadata) {
      die("closeout metadata was supplied but no token-usage start record exists");
    }
    return null;
  }
  if (!metadata) {
    die(
      "closeout requires --session and --interaction metadata because a token-usage start record exists",
    );
  }
  const record = tokenUsageRecordFor(ctx.state.ticketId, metadata);
  requireCompletionMatchesStart(startRecord, record, "closeout");
  return record;
}

// ---------- Markdown scanning ----------

function scanMarkdown(lines) {
  const headings = [];
  const h2 = [];
  const fences = [];
  let current = null;
  lines.forEach((line, i) => {
    const fence = /^ {0,3}(`{3,}|~{3,})(.*)$/.exec(line);
    if (current) {
      if (
        fence &&
        fence[1][0] === current.ch &&
        fence[1].length >= current.len &&
        fence[2].trim() === ""
      ) {
        current.end = i;
        current = null;
      }
      return;
    }
    if (fence && !(fence[1][0] === "`" && fence[2].includes("`"))) {
      current = {
        start: i,
        ch: fence[1][0],
        len: fence[1].length,
        info: fence[2].trim(),
        end: null,
      };
      fences.push(current);
      return;
    }
    if (/^ {0,3}#{1,6}(?:[ \t]|$)/.test(line)) {
      headings.push({ i, text: line });
    }
    if (/^ {0,3}##(?:[ \t]|$)/.test(line)) {
      h2.push({ i, text: line });
    }
  });
  return { headings, h2, fences };
}

// Returns null when the ticket has no profile section; throws on malformed or ambiguous ones.
function extractProfile(text) {
  const lines = text.split(/\r?\n/);
  const { h2, fences } = scanMarkdown(lines);
  const sections = h2.filter((h) =>
    /^ {0,3}##\s+execution\s+profile\b/i.test(h.text),
  );
  if (sections.length === 0) {
    return null;
  }
  if (sections.length > 1 || sections[0].text !== "## Execution profile") {
    die('ambiguous or malformed "## Execution profile" heading');
  }
  const start = sections[0].i;
  const next = h2.find((h) => h.i > start);
  const end = next ? next.i : lines.length;
  const blocks = fences.filter(
    (f) =>
      f.start > start && f.start < end && f.ch === "`" && f.info === "json",
  );
  if (blocks.length !== 1) {
    die("execution profile must contain exactly one ```json block");
  }
  const [block] = blocks;
  if (block.end === null || block.end >= end) {
    die("execution profile json block is not terminated");
  }
  return lines.slice(block.start + 1, block.end).join("\n");
}

function ticketTitle(text, id) {
  const match = new RegExp(`^# ${id}\\. (.+?)\\s*$`).exec(
    text.split(/\r?\n/)[0],
  );
  if (!match) {
    die(`${id} specification heading must be "# ${id}. <title>"`);
  }
  return match[1];
}

// ---------- profile ----------

const PROFILE_KEYS = new Set([
  "lane",
  "changeClass",
  "paths",
  "checks",
  ...FLAGS,
]);
const BUILD_NAMES = new Set([
  "build.gradle",
  "build.gradle.kts",
  "settings.gradle",
  "settings.gradle.kts",
  "gradle.properties",
  "gradlew",
  "gradlew.bat",
  "pom.xml",
  "package.json",
  "package-lock.json",
  "npm-shrinkwrap.json",
  "pnpm-lock.yaml",
  "yarn.lock",
  "bun.lockb",
  "Makefile",
  "makefile",
  "checkstyle.xml",
  "Dockerfile",
  ".gitignore",
  ".gitattributes",
  ".npmrc",
  ".nvmrc",
  ".prettierrc.json",
  "tsconfig.json",
]);
const CODE_EXTENSIONS = [".java", ".ts", ".vue", ".css", ".js"];

function checkPath(rel, changeClass, lane) {
  if (typeof rel !== "string") {
    die(`unsafe path: ${JSON.stringify(rel)}`);
  }
  const segments = rel.split("/");
  const base = segments.at(-1);
  if (
    rel === "" ||
    rel.startsWith("/") ||
    rel.includes("\\") ||
    /[\u0000-\u001f*?[\]{}]/.test(rel) ||
    path.posix.normalize(rel) !== rel ||
    rel.endsWith("/") ||
    segments.some((s) => s === ".." || s === "." || s === "" || s === ".git")
  ) {
    die(`unsafe path: ${JSON.stringify(rel)}`);
  }
  if (
    rel.startsWith("harness/runs/") ||
    segments.some((s) => s.startsWith(".env")) ||
    rel === PLAN ||
    rel.startsWith("harness/tickets/")
  ) {
    die(`path is protected or tool-managed: ${rel}`);
  }
  if (LEARNING_TOPIC_RE.test(rel)) {
    die(`learning topics are closeout-only, not implementation paths: ${rel}`);
  }
  if (lane !== "lightweight") {
    return;
  }
  if (
    rel.startsWith("harness/") ||
    rel.startsWith(".github/") ||
    rel.startsWith("contracts/") ||
    base === "CLAUDE.md" ||
    base === "SPEC.md" ||
    base === "DEV-GUIDELINES.md" ||
    BUILD_NAMES.has(base) ||
    /^(tsconfig.*\.json|vite\.config\..*|vitest\.config\..*|tailwind\.config\..*)$/.test(
      base,
    ) ||
    base.endsWith(".lock") ||
    segments.includes("gradle") ||
    segments.includes(".mvn")
  ) {
    die(`path is not allowed in the lightweight lane: ${rel}`);
  }
  if (rel.endsWith(".md")) {
    return;
  }
  const code =
    (rel.startsWith("backend/src/") || rel.startsWith("frontend/src/")) &&
    CODE_EXTENSIONS.some((e) => rel.endsWith(e));
  if (!(code && changeClass === "mechanical")) {
    die(`path is not allowed for lightweight ${changeClass} changes: ${rel}`);
  }
}

function validateProfile(profile) {
  if (!profile || typeof profile !== "object" || Array.isArray(profile)) {
    die("execution profile must be a JSON object");
  }
  for (const key of Object.keys(profile)) {
    if (!PROFILE_KEYS.has(key)) {
      die(`unknown execution profile key: ${key}`);
    }
  }
  if (!["lightweight", "full"].includes(profile.lane)) {
    die('profile lane must be "lightweight" or "full"');
  }
  if (
    !["documentation", "mechanical", "standard"].includes(profile.changeClass)
  ) {
    die("profile changeClass must be documentation, mechanical, or standard");
  }
  if (profile.lane === "lightweight" && profile.changeClass === "standard") {
    die("lightweight lane requires changeClass documentation or mechanical");
  }
  for (const flag of FLAGS) {
    const bad =
      profile.lane === "lightweight"
        ? profile[flag] !== true
        : flag in profile && typeof profile[flag] !== "boolean";
    if (bad) {
      die(
        `profile ${flag} must be ${profile.lane === "lightweight" ? "true" : "a boolean"}`,
      );
    }
  }
  if (
    !Array.isArray(profile.paths) ||
    profile.paths.length === 0 ||
    new Set(profile.paths).size !== profile.paths.length
  ) {
    die("profile paths must be a non-empty array of unique paths");
  }
  profile.paths.forEach((p) => checkPath(p, profile.changeClass, profile.lane));
  if (!Array.isArray(profile.checks)) {
    die("profile checks must be an array");
  }
  for (const check of profile.checks) {
    const valid =
      check &&
      typeof check === "object" &&
      !Array.isArray(check) &&
      sameSet(Object.keys(check), ["cwd", "argv"]) &&
      typeof check.cwd === "string" &&
      check.cwd !== "" &&
      !/[\\\u0000-\u001f]/.test(check.cwd) &&
      Array.isArray(check.argv) &&
      check.argv.length > 0 &&
      check.argv.every((a) => typeof a === "string" && !a.includes("\0")) &&
      check.argv[0] !== "";
    if (
      !valid ||
      (check.cwd !== "." &&
        (path.posix.normalize(check.cwd) !== check.cwd ||
          check.cwd.startsWith("/") ||
          check.cwd.split("/").includes("..")))
    ) {
      die(
        'each profile check must be exactly {"cwd": <relative directory>, "argv": [<command>, ...]}',
      );
    }
  }
}

// Returns null (legacy manual full workflow) or { profile, raw }.
function loadProfile(text) {
  const raw = extractProfile(text);
  if (raw === null) {
    return null;
  }
  let profile;
  try {
    profile = JSON.parse(raw);
  } catch (error) {
    die(`execution profile is not valid JSON: ${error.message}`);
  }
  validateProfile(profile);
  return { profile, raw };
}

function assertNoSymlinks(paths) {
  for (const rel of paths) {
    let current = ROOT;
    for (const segment of rel.split("/")) {
      current = path.join(current, segment);
      const stat = fs.lstatSync(current, { throwIfNoEntry: false });
      if (!stat) {
        break;
      }
      if (stat.isSymbolicLink()) {
        die(`symlinks are not allowed: ${rel}`);
      }
    }
  }
}

function assertExactProfileCase(paths) {
  const trackedExact = new Set();
  const trackedByLower = new Map();
  for (const file of gitList(["ls-files", "-z"])) {
    const parts = file.split("/");
    for (let i = 1; i <= parts.length; i++) {
      const entry = parts.slice(0, i).join("/");
      trackedExact.add(entry);
      const lower = entry.toLowerCase();
      if (!trackedByLower.has(lower)) {
        trackedByLower.set(lower, entry);
      }
    }
  }
  for (const rel of paths) {
    const parts = rel.split("/");
    for (let i = 1; i <= parts.length; i++) {
      const entry = parts.slice(0, i).join("/");
      if (trackedExact.has(entry)) {
        continue;
      }
      const tracked = trackedByLower.get(entry.toLowerCase());
      if (tracked !== undefined) {
        die(
          `profile path ${rel} differs only by case from tracked path ${tracked}`,
        );
      }
    }
  }
}

// ---------- gates ----------

const GATE_SOURCES = new Map([
  ["harness/gates/commit-scope.java", "CommitScope"],
  ["harness/gates/preflight.java", "Preflight"],
  ["harness/gates/handoff-complete.java", "HandoffComplete"],
]);
const GATE_CACHE_ROOT = path.join(os.tmpdir(), "flightlog-gate-cache");

function findExecutableOnPath(name) {
  const entries = (process.env.PATH ?? "").split(path.delimiter);
  for (const entry of entries) {
    if (!entry) {
      continue;
    }
    const candidate = path.join(entry, name);
    try {
      if (!fs.statSync(candidate).isFile()) {
        continue;
      }
      fs.accessSync(candidate, fs.constants.X_OK);
      return candidate;
    } catch {
      // Try the next PATH entry.
    }
  }
  return null;
}

let gateRuntimeCache = { pathValue: null, value: null };

function gateRuntimeIdentity() {
  const pathValue = process.env.PATH ?? "";
  if (gateRuntimeCache.pathValue === pathValue) {
    return gateRuntimeCache.value;
  }
  const javaPath = findExecutableOnPath("java");
  const javacPath = findExecutableOnPath("javac");
  const javaProbe = run("java", ["-version"]);
  let value;
  if (javaProbe.error) {
    value = { error: javaProbe };
  } else {
    const javacProbe = javacPath
      ? run("javac", ["-version"])
      : { status: null, signal: null, error: null, stdout: "", stderr: "" };
    value = {
      identity: sha256(
        [
          `java-path:${javaPath ?? ""}`,
          `java-status:${javaProbe.status}`,
          `java-stdout:${javaProbe.stdout}`,
          `java-stderr:${javaProbe.stderr}`,
          `javac-path:${javacPath ?? ""}`,
          `javac-status:${javacProbe.status}`,
          `javac-stdout:${javacProbe.stdout}`,
          `javac-stderr:${javacProbe.stderr}`,
          `javac-error:${javacProbe.error ? (javacProbe.error.code ?? javacProbe.error.message) : ""}`,
        ].join("\0"),
      ),
    };
  }
  gateRuntimeCache = { pathValue, value };
  return value;
}

function gateEntryComplete(dir, mainClass) {
  try {
    if (!fs.statSync(dir).isDirectory()) {
      return false;
    }
    const marker = fs.statSync(path.join(dir, ".complete"));
    const main = fs.statSync(path.join(dir, `${mainClass}.class`));
    return marker.isFile() && main.isFile() && main.size > 0;
  } catch {
    return false;
  }
}

function failedGateResult(message, error) {
  return {
    status: 1,
    signal: null,
    error,
    stdout: "",
    stderr: message,
  };
}

function publishGateEntry(tmpDir, entryDir, mainClass) {
  for (let attempt = 0; attempt < 50; attempt += 1) {
    try {
      fs.renameSync(tmpDir, entryDir);
      return;
    } catch (error) {
      if (!["EEXIST", "ENOTEMPTY", "EPERM", "EACCES"].includes(error.code)) {
        throw error;
      }
    }
    if (gateEntryComplete(entryDir, mainClass)) {
      return;
    }
    const stale = `${entryDir}.stale-${process.pid}-${crypto.randomBytes(6).toString("hex")}`;
    try {
      fs.renameSync(entryDir, stale);
    } catch (error) {
      if (error.code === "ENOENT") {
        continue;
      }
      throw error;
    }
    if (gateEntryComplete(stale, mainClass)) {
      try {
        fs.renameSync(stale, entryDir);
      } catch (error) {
        if (!["EEXIST", "ENOTEMPTY"].includes(error.code)) {
          fs.rmSync(stale, { recursive: true, force: true });
          throw error;
        }
      }
    }
    fs.rmSync(stale, { recursive: true, force: true });
  }
  throw new Error(`could not publish gate cache entry: ${entryDir}`);
}

function compileGate(gateRel, key, mainClass, entryDir) {
  fs.mkdirSync(GATE_CACHE_ROOT, { recursive: true });
  const tmpDir = fs.mkdtempSync(
    path.join(GATE_CACHE_ROOT, `.tmp-${key.slice(0, 12)}-${process.pid}-`),
  );
  try {
    const result = run("javac", ["-d", tmpDir, gateRel]);
    if (result.error || result.status !== 0) {
      return {
        ok: false,
        result: {
          status: result.status,
          signal: result.signal,
          error: result.error,
          stdout: result.stdout,
          stderr:
            result.stderr ||
            result.stdout ||
            (result.error ? result.error.message : ""),
        },
      };
    }
    const mainClassFile = path.join(tmpDir, `${mainClass}.class`);
    const stat = fs.lstatSync(mainClassFile, { throwIfNoEntry: false });
    if (!stat?.isFile() || stat.size === 0) {
      return {
        ok: false,
        result: failedGateResult(
          `FAIL: javac did not compile ${mainClass}.class from ${gateRel}`,
        ),
      };
    }
    fs.writeFileSync(
      path.join(tmpDir, ".complete"),
      `${key} ${mainClass}\n`,
    );
    publishGateEntry(tmpDir, entryDir, mainClass);
    return { ok: true };
  } catch (error) {
    return {
      ok: false,
      result: failedGateResult(
        `FAIL: gate compile cache failed: ${error.message}`,
        error,
      ),
    };
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
}

// Runs a gate from its current source bytes through a content-addressed compiled-class cache.
// Gate results, outputs and exit codes are never cached; every call starts the gate JVM.
function cachedGate(gateRel, args) {
  const mainClass = GATE_SOURCES.get(gateRel);
  if (!mainClass) {
    return failedGateResult(`FAIL: unknown gate source: ${gateRel}`);
  }
  let source;
  try {
    const gatePath = path.join(ROOT, gateRel);
    if (!fs.statSync(gatePath).isFile()) {
      return failedGateResult(
        `FAIL: gate source is missing or unreadable: ${gateRel}`,
      );
    }
    source = fs.readFileSync(gatePath);
  } catch (error) {
    return failedGateResult(
      `FAIL: gate source is missing or unreadable: ${gateRel}: ${error.message}`,
    );
  }
  const runtime = gateRuntimeIdentity();
  if (runtime.error) {
    return {
      status: runtime.error.status,
      signal: runtime.error.signal,
      error: runtime.error.error,
      stdout: runtime.error.stdout,
      stderr: runtime.error.stderr,
    };
  }
  const key = sha256(
    Buffer.concat([
      source,
      Buffer.from(
        `\0gate:${gateRel}\0class:${mainClass}\0runtime:${runtime.identity}`,
      ),
    ]),
  );
  const entryDir = path.join(GATE_CACHE_ROOT, key);
  if (!gateEntryComplete(entryDir, mainClass)) {
    const compiled = compileGate(gateRel, key, mainClass, entryDir);
    if (!compiled.ok) {
      return compiled.result;
    }
  }
  return run("java", ["-cp", entryDir, mainClass, ...args]);
}

function javaGate(script, args) {
  const result = cachedGate(`harness/gates/${script}`, args);
  return {
    ok: result.status === 0,
    text: (result.stdout + result.stderr).trim(),
  };
}

function preflight(branch) {
  const startedAt = now();
  const result = javaGate("preflight.java", [branch]);
  return {
    command: `java harness/gates/preflight.java ${branch}`,
    startedAt,
    endedAt: now(),
    ...result,
  };
}

// Runs the commit-scope gate. A path is declared as an allowance only after the gate reports it
// out of scope, so the gate alone decides what is built in and what is declarable. One report
// pass collects every out-of-scope path; a clean result or one confirmation pass finishes.
function gateScope(paths) {
  const CLEAN = "OK: commit scope clean\n";
  const OUT_OF_SCOPE = "FAIL: out-of-scope path: ";
  const runs = path.join(ROOT, "harness", "runs");
  fs.mkdirSync(runs, { recursive: true });
  const dir = fs.mkdtempSync(path.join(runs, ".scope-"));
  const gateText = (result) =>
    (result.stderr || result.stdout || String(result.error ?? "")).trim();
  const fail = (reason, result) => {
    const text = gateText(result);
    die(`commit-scope gate: ${reason}${text ? `: ${text}` : ""}`);
  };
  const unexpected = (reason, result) => {
    const exit = result.status === null ? "unavailable" : result.status;
    fail(`${reason} (exit ${exit})`, result);
  };
  const malformed = (reason, result) =>
    fail(`malformed out-of-scope report: ${reason}`, result);
  try {
    const changed = path.join(dir, "changed.txt");
    const allowances = path.join(dir, "allowances.txt");
    fs.writeFileSync(changed, `${paths.join("\n")}\n`);
    fs.writeFileSync(allowances, "");
    const discovery = cachedGate("harness/gates/commit-scope.java", [
      "--report-out-of-scope",
      changed,
      allowances,
    ]);
    if (!discovery.error && discovery.status === 0) {
      if (discovery.stdout === CLEAN && discovery.stderr === "") {
        return;
      }
      unexpected("unexpected gate result from out-of-scope report", discovery);
    }
    if (discovery.error || discovery.status !== 1) {
      unexpected("unexpected gate result from out-of-scope report", discovery);
    }
    if (discovery.stdout !== "") {
      unexpected("unexpected gate result from out-of-scope report", discovery);
    }
    if (!discovery.stderr.endsWith("\n")) {
      malformed("report is not line-terminated", discovery);
    }
    const lines = discovery.stderr.split("\n");
    lines.pop();
    if (lines.length === 0 || lines.some((line) => line === "")) {
      malformed("empty or blank report line", discovery);
    }
    const reported = [];
    for (const line of lines) {
      if (!line.startsWith(OUT_OF_SCOPE)) {
        malformed("line without the out-of-scope prefix", discovery);
      }
      const reportedPath = line.slice(OUT_OF_SCOPE.length);
      if (reportedPath === "") {
        malformed("empty out-of-scope path", discovery);
      }
      if (reported.includes(reportedPath)) {
        malformed(`duplicate out-of-scope path ${reportedPath}`, discovery);
      }
      if (!paths.includes(reportedPath)) {
        malformed(`unrequested out-of-scope path ${reportedPath}`, discovery);
      }
      reported.push(reportedPath);
    }
    const expected = paths
      .filter((p, i) => paths.indexOf(p) === i)
      .filter((p) => reported.includes(p));
    if (
      reported.length !== expected.length ||
      reported.some((p, i) => p !== expected[i])
    ) {
      malformed("out-of-scope paths are not in changed-path order", discovery);
    }
    fs.writeFileSync(allowances, reported.map((p) => `${p}\n`).join(""));
    const confirmation = cachedGate("harness/gates/commit-scope.java", [
      changed,
      allowances,
    ]);
    if (confirmation.error || confirmation.status !== 0) {
      die(
        `commit-scope gate: ${(confirmation.stderr || confirmation.stdout || String(confirmation.error)).trim()}`,
      );
    }
    if (confirmation.stdout !== CLEAN || confirmation.stderr !== "") {
      unexpected("unexpected gate result from scope confirmation", confirmation);
    }
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
}

// ---------- ticket-assigned gate extensions ----------

const GATE = "harness/gates/commit-scope.java";
const GATE_EXTENSION_HEADING = "### Ticket-assigned gate extensions";
const GATE_EXTENSION_ENTRY = /^- `([^`\s]+)`$/;

// Returns null when the ticket has no gate-extension list; throws on a malformed, empty,
// ambiguous or duplicate list. The list does not make a path declarable; only the gate does.
function extractGateExtensions(text) {
  const lines = text.split(/\r?\n/);
  const { headings } = scanMarkdown(lines);
  const candidates = headings.filter((h) =>
    /^ticket-assigned\s+gate\s+extension/i.test(
      h.text.replace(/^ {0,3}#{1,6}/, "").trim(),
    ),
  );
  if (candidates.length === 0) {
    return null;
  }
  if (candidates.length > 1) {
    die(
      `ambiguous ticket-assigned gate-extension list: ${candidates.length} candidate headings`,
    );
  }
  const [heading] = candidates;
  if (heading.text !== GATE_EXTENSION_HEADING) {
    die(
      `malformed ticket-assigned gate-extension heading: ${JSON.stringify(heading.text)}; expected "${GATE_EXTENSION_HEADING}"`,
    );
  }
  const next = headings.find((h) => h.i > heading.i);
  const end = next ? next.i : lines.length;
  const entries = [];
  for (const line of lines.slice(heading.i + 1, end)) {
    if (line.trim() === "") {
      continue;
    }
    const match = GATE_EXTENSION_ENTRY.exec(line);
    if (!match) {
      die(
        `malformed ticket-assigned gate-extension line: ${JSON.stringify(line)}; expected "- \`<path>\`"`,
      );
    }
    if (entries.includes(match[1])) {
      die(`duplicate ticket-assigned gate-extension entry: ${match[1]}`);
    }
    entries.push(match[1]);
  }
  if (entries.length === 0) {
    die("empty ticket-assigned gate-extension list");
  }
  return entries;
}

function validateGateExtensions(entries, profile) {
  if (!profile.paths.includes(GATE)) {
    die(
      `ticket-assigned gate extensions require ${GATE} as a profile path`,
    );
  }
  for (const entry of entries) {
    const reject = (reason) =>
      die(`ticket-assigned gate extension ${entry}: ${reason}`);
    try {
      checkPath(entry, profile.changeClass, profile.lane);
    } catch (error) {
      if (error instanceof Failure) {
        reject(error.message);
      }
      throw error;
    }
    if (!profile.paths.includes(entry)) {
      reject("not an exact profile path");
    }
    try {
      assertNoSymlinks([entry]);
    } catch (error) {
      if (error instanceof Failure) {
        reject("has a symlink component");
      }
      throw error;
    }
    if (
      fs
        .lstatSync(path.join(ROOT, entry), { throwIfNoEntry: false })
        ?.isDirectory()
    ) {
      reject("names an existing directory");
    }
    const covered = profile.paths.filter((p) => p.startsWith(`${entry}/`));
    if (covered.length > 0) {
      reject(`is a prefix of profile path ${covered[0]}`);
    }
  }
}

// Probe A: the entry as the only changed path with no allowance.
// Probe B: the same changed path declared as its only allowance.
function probeGateExtension(entry) {
  const runs = path.join(ROOT, "harness", "runs");
  fs.mkdirSync(runs, { recursive: true });
  const dir = fs.mkdtempSync(path.join(runs, ".gate-extension-"));
  try {
    const changed = path.join(dir, "changed.txt");
    const empty = path.join(dir, "empty-allowances.txt");
    const declared = path.join(dir, "declared-allowances.txt");
    fs.writeFileSync(changed, `${entry}\n`);
    fs.writeFileSync(empty, "");
    fs.writeFileSync(declared, `${entry}\n`);
    const probe = (allowances) => {
      const result = cachedGate(GATE, [changed, allowances]);
      return {
        ok: !result.error && result.status === 0,
        text: (result.stdout + result.stderr || String(result.error ?? "")).trim(),
      };
    };
    return { a: probe(empty), b: probe(declared) };
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
}

// At start, every entry must still be unsupported by the gate: undeclared it is out of scope,
// and declared it is an unsupported allowance. Already permitted entries fail closed.
function requirePendingGateExtensions(entries) {
  for (const entry of entries) {
    const { a, b } = probeGateExtension(entry);
    if (a.ok) {
      die(
        `ticket-assigned gate extension ${entry} is already permitted by the gate without declaration; refine the ticket`,
      );
    }
    if (b.ok) {
      die(
        `ticket-assigned gate extension ${entry} is already declarable by the gate; refine the ticket`,
      );
    }
    if (
      a.text !== `FAIL: out-of-scope path: ${entry}` ||
      b.text !== `FAIL: unsupported ticket-declared allowance: ${entry}`
    ) {
      die(
        `ticket-assigned gate extension ${entry} is not pending; unexpected commit-scope gate result: ${a.text} / ${b.text}`,
      );
    }
  }
}

// For a run with recorded pending entries, the bound ticket list must still match and the
// worktree gate must support each entry as an exact declaration.
function verifyGateExtensions(state) {
  const text = readRegular(ticketPath(state.ticketId)).toString("utf8");
  if (!("pendingGateExtensions" in state)) {
    let listed = null;
    try {
      listed = extractGateExtensions(text);
    } catch (error) {
      if (!(error instanceof Failure)) {
        throw error;
      }
    }
    if (listed !== null) {
      die(
        `ticket-assigned gate extensions ${listed.join(", ")} are not recorded in the run state`,
      );
    }
    return;
  }
  const recorded = state.pendingGateExtensions;
  const listed = extractGateExtensions(text) ?? [];
  if (
    !Array.isArray(recorded) ||
    recorded.length !== listed.length ||
    recorded.some((entry, i) => entry !== listed[i])
  ) {
    die(
      `recorded pendingGateExtensions ${JSON.stringify(recorded)} differ from the ticket list ${JSON.stringify(listed)}`,
    );
  }
  for (const entry of recorded) {
    const { a, b } = probeGateExtension(entry);
    if (
      a.ok ||
      a.text !== `FAIL: out-of-scope path: ${entry}` ||
      !b.ok ||
      b.text !== "OK: commit scope clean"
    ) {
      die(
        `commit-scope gate does not support ticket-assigned gate extension ${entry} as an exact declaration: ${a.text} / ${b.text}`,
      );
    }
  }
}

// ---------- plan ledger ----------

function planLines(plan) {
  return [...plan.matchAll(/[^\n]*\n|[^\n]+$/g)].map((m) => ({
    start: m.index,
    text: m[0],
  }));
}

function cellsOf(line) {
  const parts = line.replace(/\r?\n$/, "").split("|");
  if (
    parts.length < 3 ||
    parts[0].trim() !== "" ||
    parts.at(-1).trim() !== ""
  ) {
    return null;
  }
  return parts.slice(1, -1).map((s) => s.trim());
}

function ownRow(plan, id) {
  const matcher = new RegExp(`(^|[^A-Za-z0-9-])${id}(?![0-9])`);
  const rows = planLines(plan).filter(
    (l) => l.text.startsWith("|") && matcher.test(l.text.split("|")[1] ?? ""),
  );
  if (rows.length !== 1) {
    die(`plan must contain exactly one row for ${id}; found ${rows.length}`);
  }
  return rows[0];
}

const TOKEN_CELL_RE = /^(0|[1-9][0-9]*)$/;

function validTokenCell(cell) {
  return cell === "" || TOKEN_CELL_RE.test(cell);
}

function validTicketRowShape(cells) {
  return (
    cells !== null &&
    (cells.length === 4 || (cells.length === 5 && validTokenCell(cells[4])))
  );
}

function requireRow(plan, id, title, status) {
  const row = ownRow(plan, id);
  const cells = cellsOf(row.text);
  if (
    !validTicketRowShape(cells) ||
    cells[0] !== `[${id}](tickets/${id}.md)` ||
    cells[1] !== status ||
    cells[2] !== title ||
    cells[3] !== ""
  ) {
    die(
      `plan row for ${id} must be [${id}](tickets/${id}.md) | ${status} | ${title} | (empty Done on) with an optional trailing Tokens cell (empty or a nonnegative integer)`,
    );
  }
}

function replaceCell(line, index, value) {
  const parts = line.split("|");
  const cell = parts[index + 1];
  parts[index + 1] =
    cell.trim() === ""
      ? ` ${value} `
      : cell.replace(/^(\s*)[\s\S]*?(\s*)$/, `$1${value}$2`);
  return parts.join("|");
}

function rewriteRow(plan, id, edits) {
  const row = ownRow(plan, id);
  let line = row.text;
  for (const [index, value] of edits) {
    line = replaceCell(line, index, value);
  }
  return (
    plan.slice(0, row.start) + line + plan.slice(row.start + row.text.length)
  );
}

function onlyRowDiffers(base, candidate, id) {
  const a = planLines(base);
  const b = planLines(candidate);
  const own = ownRow(base, id).start;
  return (
    a.length === b.length &&
    a.every((l, i) => l.text === b[i].text || l.start === own)
  );
}

function changedPlanLocations(base, candidate, id) {
  const a = planLines(base);
  const b = planLines(candidate);
  const own = ownRow(base, id).start;
  const locations = [];
  for (let i = 0; i < Math.max(a.length, b.length); i += 1) {
    if (i === own) continue;
    if ((a[i]?.text ?? "") === (b[i]?.text ?? "")) continue;
    let heading = "";
    for (let j = Math.min(i, a.length - 1); j >= 0; j -= 1) {
      if (/^#{1,6}\s/.test(a[j].text)) {
        heading = a[j].text.trim();
        break;
      }
    }
    locations.push(`line ${i + 1}${heading ? ` under ${heading}` : ""}`);
  }
  return locations;
}

// ---------- run folder ----------

function loadRun(arg) {
  if (!arg) {
    die("missing <run-folder>");
  }
  const runs = path.join(ROOT, "harness", "runs");
  const abs = path.resolve(arg);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (!stat || !stat.isDirectory()) {
    die(`run folder not found: ${arg}`);
  }
  const real = fs.realpathSync(abs);
  if (fs.realpathSync(runs) !== runs || path.dirname(real) !== runs) {
    die("run folder must be a direct, non-symlinked child of harness/runs");
  }
  const statePath = path.join(real, "state.json");
  if (!fs.lstatSync(statePath, { throwIfNoEntry: false })?.isFile()) {
    die("run folder has no state.json");
  }
  const state = JSON.parse(fs.readFileSync(statePath, "utf8"));
  if (
    !ID_RE.test(state.ticketId) ||
    !path.basename(real).startsWith(`${state.ticketId}-`)
  ) {
    die("run state does not match the run folder name");
  }
  const initialLegacyState =
    state.passes === undefined &&
    state.currentPass === undefined &&
    state.revisionTally === undefined &&
    (state.implementation === null || state.implementation === undefined) &&
    state.closeout === undefined &&
    state.merge === undefined &&
    state.outcome === undefined;
  if (initialLegacyState) {
    state.currentPass = 1;
    state.revisionTally = 0;
    state.passes = [];
  }
  return { dir: real, rel: path.relative(ROOT, real), state };
}

function withRunLock(arg, command, fn) {
  if (!arg) {
    die("missing <run-folder>");
  }
  const runs = path.join(ROOT, "harness", "runs");
  const dir = path.resolve(arg);
  const stat = fs.lstatSync(dir, { throwIfNoEntry: false });
  if (
    !stat?.isDirectory() ||
    fs.realpathSync(runs) !== runs ||
    path.dirname(fs.realpathSync(dir)) !== runs
  ) {
    die("run folder must be a direct, non-symlinked child of harness/runs");
  }
  const lock = path.join(dir, ".lifecycle.lock");
  const token = crypto.randomUUID();
  const record = JSON.stringify({
    pid: process.pid,
    host: os.hostname(),
    command,
    token,
    startedAt: now(),
  });
  let descriptor;
  try {
    descriptor = fs.openSync(lock, "wx", 0o600);
    fs.writeFileSync(descriptor, `${record}\n`);
    fs.fsyncSync(descriptor);
  } catch (error) {
    if (descriptor !== undefined) {
      fs.closeSync(descriptor);
      fs.unlinkSync(lock);
    }
    if (error.code === "EEXIST") {
      die(
        `run is locked by another lifecycle command or a prior stopped command; lock preserved at ${path.relative(ROOT, lock)}; verify its owner and run state before manual recovery`,
      );
    }
    throw error;
  }
  fs.closeSync(descriptor);
  try {
    return fn();
  } finally {
    try {
      const current = JSON.parse(fs.readFileSync(lock, "utf8"));
      if (current.token === token) {
        fs.unlinkSync(lock);
      }
    } catch (error) {
      if (error.code !== "ENOENT") {
        throw error;
      }
    }
  }
}

function save(ctx) {
  const target = path.join(ctx.dir, "state.json");
  fs.writeFileSync(`${target}.tmp`, `${JSON.stringify(ctx.state, null, 2)}\n`);
  fs.renameSync(`${target}.tmp`, target);
}

function logAt(dir, timestamp, message) {
  fs.appendFileSync(path.join(dir, "run.log"), `- ${timestamp} ${message}\n`);
  fs.writeFileSync(path.join(dir, "heartbeat"), `${timestamp} ${message}\n`);
}

const log = (ctx, message) => logAt(ctx.dir, now(), message);

function manualRun(arg, { allowFinalized = false } = {}) {
  const runs = path.join(ROOT, "harness", "runs");
  const abs = path.resolve(arg);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (
    !stat?.isDirectory() ||
    fs.realpathSync(runs) !== runs ||
    path.dirname(fs.realpathSync(abs)) !== runs
  ) {
    die(
      "manual run folder must be a direct, non-symlinked child of harness/runs",
    );
  }
  const match =
    /^((?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*)-[0-9]{8}-[0-9]{4}(?:-[1-9][0-9]*)?$/.exec(
      path.basename(abs),
    );
  if (!match) {
    die("invalid manual run folder name");
  }
  if (fs.existsSync(path.join(abs, "state.json"))) {
    die("manual helpers require a manual run without state.json");
  }
  for (const name of ["run.log", "heartbeat"]) {
    const file = fs.lstatSync(path.join(abs, name), { throwIfNoEntry: false });
    if ((name === "run.log" && !file?.isFile()) || (file && !file.isFile())) {
      die(`${name} must be a regular file`);
    }
  }
  const content = fs.readFileSync(path.join(abs, "run.log"), "utf8");
  if (!content.endsWith("\n")) {
    die("run log must end with a newline");
  }
  const headings = scanMarkdown(content.split("\n")).h2;
  if (
    !allowFinalized &&
    /^(?:## SPEC CHANGE|## Metrics)$/.test(headings.at(-1)?.text ?? "")
  ) {
    die("run log must have no final footer");
  }
  return { dir: abs, rel: path.relative(ROOT, abs), ticketId: match[1] };
}

function fullCommit(sha) {
  if (
    !/^[a-f0-9]{40,64}$/.test(sha) ||
    gitOk(["rev-parse", "--verify", `${sha}^{commit}`]).trim() !== sha
  ) {
    die("revisions must be full commit SHAs");
  }
}

function recordTime(value) {
  if (
    !/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d{1,3})?(?:Z|[+-]\d\d:?\d\d)$/.test(
      value,
    ) ||
    !Number.isFinite(Date.parse(value)) ||
    new Date(`${value.slice(0, 10)}T00:00:00Z`).toISOString().slice(0, 10) !==
      value.slice(0, 10)
  ) {
    die(`invalid run timestamp: ${value}`);
  }
  return Date.parse(value);
}

function manualRecordCheck(arg, { allowUnfinalizedPaused = false } = {}) {
  const ctx = manualRun(arg, { allowFinalized: true });
  const content = readRegular(`${ctx.rel}/run.log`).toString("utf8");
  const lines = content.split("\n");
  const { h2, fences } = scanMarkdown(lines);
  if (fences.length > 0) {
    die("record check supports manual logs without code fences");
  }
  const specs = h2.filter((h) => h.text === "## SPEC CHANGE");
  const pausedMetrics = h2.filter((h) =>
    h.text.startsWith("## Metrics (paused at "),
  );
  const metrics = h2.filter((h) => h.text === "## Metrics");
  const pausedWithoutFooter =
    allowUnfinalizedPaused && pausedMetrics.length > 0 && metrics.length === 0;
  const expectedSections = pausedMetrics.flatMap(() => [
    "## SPEC CHANGE",
    null,
  ]);
  for (let i = 0; i < pausedMetrics.length; i += 1) {
    expectedSections[i * 2 + 1] = pausedMetrics[i].text;
  }
  expectedSections.push("## SPEC CHANGE", "## Metrics");
  if (
    pausedMetrics.length > 0 &&
    pausedMetrics.some((h) => {
      const match = /^## Metrics \(paused at (.+)\)$/.exec(h.text);
      if (!match) {
        return true;
      }
      try {
        recordTime(match[1]);
        return false;
      } catch {
        return true;
      }
    })
  ) {
    die("invalid paused Metrics timestamp");
  }
  if (pausedWithoutFooter) {
    if (
      h2.map((heading) => heading.text).join("\n") !==
      expectedSections.slice(0, -2).join("\n")
    ) {
      die(
        "paused continuation requires its SPEC CHANGE sections before paused Metrics",
      );
    }
  } else if (
    specs.length < 1 ||
    metrics.length !== 1 ||
    h2.map((heading) => heading.text).join("\n") !==
      expectedSections.join("\n") ||
    h2.at(-1) !== metrics[0] ||
    lines
      .slice(specs.at(-1).i + 1, metrics[0].i)
      .join("\n")
      .trim() === ""
  ) {
    die(
      "record requires a nonempty final SPEC CHANGE section immediately before final Metrics",
    );
  }
  const events = [];
  const eventPattern = /^(\s*(?:[-*+]\s+)?)(\d{4}-\d\d-\d\dT\S+)\s+(.+)$/;
  if (
    !pausedWithoutFooter &&
    lines.slice(specs.at(-1).i).some((line) => eventPattern.test(line))
  ) {
    die("operational events must precede SPEC CHANGE and Metrics");
  }
  const eventEnd = pausedWithoutFooter ? lines.length : specs.at(-1).i;
  for (let i = 0; i < eventEnd; i++) {
    const line = lines[i];
    const match = eventPattern.exec(line);
    if (!match) {
      continue;
    }
    if (match[1] !== "- ") {
      die("operational timestamps must start a single Markdown bullet");
    }
    const time = recordTime(match[2]);
    if (events.length > 0 && time < events.at(-1).time) {
      die("operational timestamps are out of order");
    }
    events.push({ time, text: match[3], index: i });
  }
  validateDeclarationCorrectionRecords(ctx, { events, manual: true });
  let outcome = null;
  if (!pausedWithoutFooter) {
    outcome = /\bOutcome: (done|failed|stopped|awaiting-human)\b/.exec(
      events.at(-1)?.text ?? "",
    )?.[1];
    if (!outcome) {
      die("last operational bullet requires an explicit Outcome marker");
    }
    const successfulEvidence = (text) => {
      const exit = /\bexit(?: code)?[: ]+([0-9]+)\b/i.exec(text);
      if (exit) {
        return exit[1] === "0";
      }
      return (
        /\b(?:passed|pass|success(?:ful)?|ready|OK)\b/i.test(text) &&
        !/\b(?:failed|failure)\b/i.test(text)
      );
    };
    if (outcome === "done") {
      const doneEvidence = {
        "ticket-branch preflight": (text) =>
          /ticket[- ]branch.*preflight/i.test(text) && successfulEvidence(text),
        "closeout readiness": (text) =>
          /closeout readiness/i.test(text) && successfulEvidence(text),
        "allowance probe": (text) =>
          /allowance probe/i.test(text) && successfulEvidence(text),
        "closeout commit-scope gate": (text) =>
          /closeout commit-scope gate/i.test(text) &&
          successfulEvidence(text),
        "closeout commit SHA": (text) =>
          /\bcloseout committed? [a-f0-9]{40,64}\b/i.test(text),
        "merge-message check": (text) =>
          /merge[- ]message check/i.test(text) && successfulEvidence(text),
      };
      const requireEvidenceAfter = (label, after) => {
        const found = events.findIndex(
          (event, index) =>
            index > after && doneEvidence[label](event.text),
        );
        if (found < 0) {
          die(`done record requires ordered ${label} evidence`);
        }
        return found;
      };
      const preflight = requireEvidenceAfter("ticket-branch preflight", -1);
      const readiness = requireEvidenceAfter("closeout readiness", preflight);
      const probe = requireEvidenceAfter("allowance probe", preflight);
      const gate = requireEvidenceAfter(
        "closeout commit-scope gate",
        Math.max(readiness, probe),
      );
      const commit = requireEvidenceAfter("closeout commit SHA", gate);
      requireEvidenceAfter("merge-message check", commit);
    }
  }
  const acceptanceFiles = fs
    .readdirSync(ctx.dir)
    .filter((name) => /^human-acceptance(?:-[1-9][0-9]*)?\.md$/.test(name))
    .sort((a, b) => a.localeCompare(b, undefined, { numeric: true }));
  if (acceptanceFiles.length !== pausedMetrics.length) {
    die("each paused Metrics segment requires one numbered human-acceptance record");
  }
  for (let i = 0; i < pausedMetrics.length; i += 1) {
    const name = i === 0 ? "human-acceptance.md" : `human-acceptance-${i + 1}.md`;
    const file = path.join(ctx.dir, name);
    const stat = fs.lstatSync(file, { throwIfNoEntry: false });
    if (!stat?.isFile() || stat.isSymbolicLink() || stat.size === 0) {
      die(`pause ${i + 1} requires a regular, nonempty ${name}`);
    }
    const record = fs.readFileSync(file, "utf8");
    if (
      !/^# Human verification, decisions and acceptance\b/m.test(record) ||
      !/^## Run and implementation$/m.test(record) ||
      !/^## Part D — Human disposition$/m.test(record) ||
      !/^## Continuation$/m.test(record) ||
      (i > 0 &&
        !record
          .split(/^## Continuation\s*$/m)
          .at(-1)
          .includes(i === 1 ? "human-acceptance.md" : `human-acceptance-${i}.md`))
    ) {
      die(`malformed pause record: ${name}`);
    }
  }
  if (pausedMetrics.length > 0) {
    if (!pausedWithoutFooter) {
      const finalFooter = lines.slice(metrics[0].i + 1).join("\n");
      function finalCount(label) {
        const match = new RegExp(
          `^- ${label}: (0|[1-9][0-9]*)(?: [^\\n]*)?$`,
          "m",
        ).exec(finalFooter);
        if (!match) {
          die(`final Metrics requires exactly one ${label} count`);
        }
        return Number(match[1]);
      }
      finalCount("Implementor passes");
      finalCount("Evaluator passes");
    }

    for (let i = 0; i < pausedMetrics.length; i += 1) {
      const pause = pausedMetrics[i];
      const pauseIndex = pause.i;
      const spec = h2[h2.indexOf(pause) - 1];
      if (spec?.text !== "## SPEC CHANGE") {
        die(`pause ${i + 1} requires its own SPEC CHANGE section`);
      }
      const nextSpec = i + 1 < pausedMetrics.length
        ? h2[h2.indexOf(pausedMetrics[i + 1]) - 1]
        : pausedWithoutFooter
          ? null
          : specs.at(-1);
      const pausedHeading = /^## Metrics \(paused at (.+)\)$/.exec(pause.text);
      if (!pausedHeading) {
        die("invalid paused Metrics heading");
      }
      const pausedTime = recordTime(pausedHeading[1]);
      if (
        lines.slice(spec.i + 1, pauseIndex).join("\n").trim() === ""
      ) {
        die(`pause ${i + 1} requires its own nonempty SPEC CHANGE section`);
      }
      const prior = events.filter((event) => event.index < spec.i);
      if (!/\bOutcome: awaiting-human\b/.test(prior.at(-1)?.text ?? "")) {
        die(`pause ${i + 1} requires a preceding awaiting-human outcome`);
      }
      const nextHeading = h2.find((h) => h.i > pauseIndex);
      const nextEvent = events.find((event) => event.index > pauseIndex);
      const pauseFooterEnd = Math.min(
        nextHeading?.i ?? lines.length,
        nextEvent?.index ?? lines.length,
      );
      const pauseFooter = lines.slice(pauseIndex + 1, pauseFooterEnd).join("\n");
      function pausedCount(label) {
        const matches = [
          ...pauseFooter.matchAll(
            new RegExp(`^- ${label}: (0|[1-9][0-9]*)(?: [^\\n]*)?$`, "gm"),
          ),
        ];
        if (
          matches.length !== 1 ||
          !Number.isSafeInteger(Number(matches[0][1]))
        ) {
          die(`paused Metrics requires exactly one ${label} count`);
        }
      }
      for (const label of [
        "Implementor passes",
        "Revise cycles",
        "Evaluator passes",
      ]) {
        pausedCount(label);
      }
      const pauseStart = pauseFooter.match(/^- Start timestamp: (.+)$/m)?.[1];
      const pauseEnd = pauseFooter.match(/^- End timestamp: (.+)$/m)?.[1];
      if (!pauseStart || !pauseEnd) {
        die("paused Metrics requires start and end timestamps");
      }
      const pauseStartTime = recordTime(pauseStart);
      const pauseEndTime = recordTime(pauseEnd);
      if (
        pauseEndTime !== pausedTime ||
        pauseStartTime > pauseEndTime ||
        pauseEndTime < prior.at(-1).time
      ) {
        die("paused Metrics timestamps do not cover the prior outcome");
      }
      if (
        !/^- Token (?:usage|figure \(estimate\)): .*estimate\b/m.test(
          pauseFooter,
        )
      ) {
        die("paused Metrics token figure must be labelled estimate");
      }

      const continued = events.filter(
        (event) =>
          event.index > pauseIndex &&
          (nextSpec === null || event.index < nextSpec.i),
      );
      const humanIndex = continued.findIndex((event) =>
        /\b(human|owner) (?:decision|acceptance|response|continuation)\b/i.test(
          event.text,
        ),
      );
      if (humanIndex < 0) {
        die(
          `pause ${i + 1} continuation requires an explicit append-only human-decision bullet`,
        );
      }
      if (
        continued.some(
          (event, index) =>
            index < humanIndex &&
            /(?:Implementor dispatched|Implementor returned|handoff-completeness gate|commit-scope gate|Evaluator dispatched|Evaluator verdict)/.test(
              event.text,
            ),
        )
      ) {
        die("human decision must precede continuation dispatch and verdict bullets");
      }

      const afterHuman = continued.slice(humanIndex + 1);
      const dispatchedPasses = (role) =>
        afterHuman.flatMap((event) => {
          const match = new RegExp(
            `\\b${role} dispatched pass ([1-9][0-9]*)\\b`,
          ).exec(event.text);
          return match ? [{ number: Number(match[1]), event }] : [];
        });
      for (const { number, event: dispatch } of dispatchedPasses("Implementor")) {
        const passEvents = afterHuman.filter(
          (candidate) =>
            candidate.index > dispatch.index &&
            new RegExp(`\\bpass ${number}\\b`).test(candidate.text),
        );
        for (const required of [
          /\bImplementor returned pass /,
          /\bhandoff-completeness gate pass /i,
          /\bcommit-scope gate pass /i,
        ]) {
          if (
            !passEvents.some(
              (candidate) =>
                required.test(candidate.text) &&
                (required.source.includes("gate") ||
                  new RegExp(`\\bpass ${number}\\b`).test(candidate.text)),
            )
          ) {
            die(
              `paused continuation requires post-response pass ${number} return and gate evidence`,
            );
          }
        }
        for (const gate of ["handoff-completeness", "commit-scope"]) {
          if (
            !passEvents.some(
              (candidate) =>
                candidate.text.toLowerCase().includes(gate) &&
                /\bexit(?: code)?[: ]+0\b/.test(candidate.text),
            )
          ) {
            die(`paused continuation requires successful ${gate} pass ${number}`);
          }
        }
      }
      for (const { number, event: dispatch } of dispatchedPasses("Evaluator")) {
        if (
          !afterHuman.some(
            (candidate) =>
              candidate.index > dispatch.index &&
              /\bEvaluator (?:verdict|returned)\b/.test(candidate.text) &&
              new RegExp(
                `\\b(?:pass ${number}|awaiting-human ${number})\\b`,
              ).test(candidate.text),
          )
        ) {
          die(`paused continuation requires post-response Evaluator pass ${number}`);
        }
      }
    }
  }
  if (pausedWithoutFooter) {
    console.log(
      "OK: paused continuation structure checked; final outcome and footer require manual-record-check after finalization",
    );
    return;
  }
  const footer = lines.slice(metrics[0].i + 1).join("\n");
  function metric(label) {
    const matches = [
      ...footer.matchAll(new RegExp(`^- ${label}: (.+)$`, "gm")),
    ];
    if (matches.length !== 1) {
      die(`Metrics requires exactly one ${label} field`);
    }
    return matches[0][1];
  }
  function count(label) {
    const value = metric(label);
    const match = /^(0|[1-9][0-9]*)(?:[ \t].*)?$/.exec(value);
    if (!match || !Number.isSafeInteger(Number(match[1]))) {
      die(`invalid ${label} count`);
    }
    return Number(match[1]);
  }
  const start = recordTime(metric("Start(?: timestamp)?"));
  const end = recordTime(metric("End(?: timestamp)?"));
  if (end < start || end < events.at(-1).time) {
    die("Metrics timestamps do not cover the final operational event");
  }
  if (
    !/\bestimate\b/i.test(
      metric("Token (?:usage|figure(?: \\(estimate\\))?)"),
    ) &&
    !/^- Token figure \(estimate\): /m.test(footer)
  ) {
    die("token figure must be labelled estimate");
  }
  const counts = {
    implementor: count("Implementor passes"),
    evaluator: count("Evaluator passes"),
    revisions: count("Revise cycles"),
  };
  for (const [prefix, label] of [
    ["handoff", "implementor"],
    ["evaluation", "evaluator"],
  ]) {
    const artifacts = fs
      .readdirSync(ctx.dir)
      .filter((name) => new RegExp(`^${prefix}-[0-9]+\\.md$`).test(name));
    if (artifacts.length !== counts[label]) {
      die(`${label} count does not match ${prefix} artifacts`);
    }
    for (const name of artifacts) {
      const pass = new RegExp(`^${prefix}-([1-9][0-9]*)\\.md$`).exec(name)?.[1];
      if (!pass || !fs.lstatSync(path.join(ctx.dir, name)).isFile()) {
        die(`invalid or symlinked pass artifact: ${name}`);
      }
      const role = prefix === "handoff" ? "Implementor" : "Evaluator";
      const dispatch = events.findIndex(
        (e) =>
          new RegExp(`\\b${role} dispatched\\b.*\\bpass ${pass}\\b`).test(
            e.text,
          ) && e.text.includes(name),
      );
      const returned = events.findIndex(
        (e, i) =>
          i > dispatch &&
          (prefix === "handoff"
            ? new RegExp(
                `\\bImplementor returned pass ${pass} commit [a-f0-9]{40,64}\\b`,
              ).test(e.text)
            : /\bEvaluator (?:verdict|returned)\b/.test(e.text) &&
              e.text.includes(name)),
      );
      if (dispatch < 0 || returned < 0) {
        die(`${name} requires ordered dispatch and return/verdict bullets`);
      }
      if (prefix === "handoff") {
        const evaluation = events.findIndex(
          (e) =>
            /\bEvaluator dispatched\b/.test(e.text) &&
            new RegExp(`\\bpass ${pass}\\b`).test(e.text),
        );
        for (const gate of ["handoff-completeness", "commit-scope"]) {
          const gateIndex = events.findLastIndex(
            (e, i) =>
              i > returned &&
              (evaluation < 0 || i < evaluation) &&
              e.text.toLowerCase().includes(gate) &&
              new RegExp(`\\bpass ${pass}\\b`, "i").test(e.text) &&
              /\bexit(?: code)?[: ]+[0-9]+\b/.test(e.text),
          );
          if (gateIndex < 0) {
            die(
              `${name} requires a subsequent ${gate} gate bullet with pass and exit code`,
            );
          }
          if (
            evaluation >= 0 &&
            !/\bexit(?: code)?[: ]+0\b/.test(events[gateIndex].text)
          ) {
            die(
              `${name} evaluation requires preceding successful ${gate} evidence`,
            );
          }
        }
      }
    }
  }
  console.log(
    `OK: manual record structure checked; recorded outcome: ${outcome}; ${JSON.stringify(counts)}; evidence truth and acceptance require separate review`,
  );
}

function toolRecordCheck(arg) {
  const ctx = loadRun(arg);
  const s = ctx.state;
  if (s.lane !== "full") {
    die("tool record check applies only to full-lane runs");
  }
  const entries = readAmendmentEntries(ctx);
  const activeHash = validateChain(ctx, entries, { requireHistory: false }).activeHash;
  const logRel = `${ctx.rel}/run.log`;
  const logFile = fs.lstatSync(path.join(ctx.dir, "run.log"), {
    throwIfNoEntry: false,
  });
  if (!logFile?.isFile()) {
    die("tool-managed run requires a regular run.log");
  }
  const log = fs.readFileSync(path.join(ctx.dir, "run.log"), "utf8");
  if (!log.endsWith("\n")) {
    die("tool-managed run log must end with a newline");
  }

  const events = [];
  const eventPattern = /^(\s*(?:[-*+]\s+)?)(\d{4}-\d\d-\d\dT\S+)\s+(.+)$/;
  for (const line of log.split("\n")) {
    const match = eventPattern.exec(line);
    if (!match) {
      continue;
    }
    if (match[1] !== "- ") {
      die("tool-managed operational timestamps must start a single Markdown bullet");
    }
    const time = recordTime(match[2]);
    if (events.length > 0 && time < events.at(-1).time) {
      die("tool-managed operational timestamps are out of order");
    }
    events.push({ time, text: match[3] });
  }
  validateDeclarationCorrectionRecords(ctx, { events, state: s });

  for (const pass of s.passes) {
    if (
      !new RegExp(
        `- \\d{4}-\\d\\d-\\d\\dT\\S+ implementation committed ${pass.implementationSha}\\b`,
      ).test(log)
    ) {
      die(
        `tool-managed run log conflicts with the implementation SHA for pass ${pass.number}`,
      );
    }
  }

  if (s.check?.ok) {
    const attempt = s.check.attempt;
    const checkPattern =
      s.check.topicOnly === true
        ? `- \\d{4}-\\d\\d-\\d\\dT\\S+ check-topics attempt ${attempt} passed \\(`
        : `- \\d{4}-\\d\\d-\\d\\dT\\S+ check attempt ${attempt} passed \\(`;
    if (
      !/^[1-9][0-9]*$/.test(String(attempt)) ||
      !new RegExp(checkPattern).test(log)
    ) {
      die("tool-managed run log conflicts with the successful check state");
    }
    if (
      s.implementation &&
      s.check.implementationSha !== s.implementation.sha
    ) {
      die(
        "successful check is not bound to the final implementation commit",
      );
    }
  } else if (
    s.status === "committed" ||
    s.status === "closeout-committed" ||
    s.status === "merged"
  ) {
    die(
      "tool-managed run requires a successful check bound to the final implementation commit",
    );
  }

  const passVerdicts = new Map();
  if (s.passes.length > 0) {
    scanPassArtifacts(ctx, s.passes.length);
    for (const pass of s.passes) {
      const changedBytes = validatePassArtifactFile(
        ctx,
        passArtifactName("changed-paths", pass.number),
      );
      const expected = pass.paths.map((rel) => `${rel}\n`).join("");
      if (changedBytes.toString("utf8") !== expected) {
        die(
          `tool-managed pass ${pass.number} changed-paths artifact conflicts with recorded paths`,
        );
      }
      if (pass.verdict === "revise") {
        const evaluationBytes = validatePassArtifactFile(
          ctx,
          passArtifactName("evaluation", pass.number),
        );
        if (sha256(evaluationBytes) !== pass.evaluationSha256) {
          die(
            `tool-managed pass ${pass.number} evaluation artifact changed`,
          );
        }
      }
    }
    const eligibleEvents = events.filter(
      (event) => !/\bcorrection\b/i.test(event.text),
    );
    const verdictOf = (text) => {
      const match = /\bEvaluator verdict\b/i.exec(text);
      if (!match) {
        return null;
      }
      const rest = text.slice(match.index + match[0].length);
      const explicit =
        /^\s*(?:for\s+)?pass\s+[1-9][0-9]*\s*:\s*(pass|revise|awaiting-human)\b/i.exec(
          rest,
        );
      if (explicit) {
        return explicit[1].toLowerCase();
      }
      const direct = /^\s*:?\s*(pass|revise|awaiting-human)\b/i.exec(rest);
      return direct ? direct[1].toLowerCase() : null;
    };
    for (const pass of s.passes) {
      const evaluationName = passArtifactName("evaluation", pass.number);
      let cursor = -1;
      const requireAfter = (description, predicate) => {
        for (let index = cursor + 1; index < eligibleEvents.length; index++) {
          if (predicate(eligibleEvents[index].text)) {
            cursor = index;
            return eligibleEvents[index];
          }
        }
        die(
          `tool-managed run log requires ${description} for pass ${pass.number}`,
        );
      };
      requireAfter(
        "an Implementor dispatched pass bullet",
        (text) =>
          new RegExp(`\\bImplementor dispatched pass ${pass.number}\\b`).test(
            text,
          ),
      );
      const dispatchIndex = cursor;
      requireAfter(
        "an Implementor returned pass commit bullet matching the implementation SHA",
        (text) =>
          new RegExp(
            `\\bImplementor returned pass ${pass.number} commit ${pass.implementationSha}\\b`,
          ).test(text),
      );
      for (const gate of ["handoff-completeness", "commit-scope"]) {
        const gatePattern = new RegExp(
          `\\b${gate} gate pass ${pass.number}\\b`,
          "i",
        );
        requireAfter(
          `a passing ${gate} gate pass bullet with exit code 0`,
          (text) =>
            gatePattern.test(text) && /\bexit(?: code)?[: ]+0\b/i.test(text),
        );
      }
      requireAfter(
        "an Evaluator dispatched bullet naming the pass and evaluation artifact",
        (text) =>
          /\bEvaluator dispatched\b/.test(text) &&
          new RegExp(`\\bpass ${pass.number}\\b`).test(text) &&
          text.includes(evaluationName),
      );
      const verdictEvent = requireAfter(
        "an Evaluator verdict bullet naming the verdict and evaluation artifact",
        (text) =>
          verdictOf(text) !== null && text.includes(evaluationName),
      );
      const verdict = verdictOf(verdictEvent.text);
      if (pass.verdict && pass.verdict !== verdict) {
        die(
          `tool-managed pass ${pass.number} Evaluator verdict bullet conflicts with the recorded verdict`,
        );
      }
      const commitIndex = eligibleEvents.findIndex((event) =>
        new RegExp(
          `\\bimplementation committed ${pass.implementationSha}\\b`,
        ).test(event.text),
      );
      if (
        commitIndex === -1 ||
        commitIndex < dispatchIndex ||
        eligibleEvents[dispatchIndex].time > eligibleEvents[commitIndex].time
      ) {
        die(
          `tool-managed run log requires the Implementor dispatched pass ${pass.number} bullet before implementation committed ${pass.implementationSha}`,
        );
      }
      passVerdicts.set(pass.number, verdict);
    }
  } else if (
    s.status === "committed" ||
    s.status === "closeout-committed" ||
    s.status === "merged"
  ) {
    die("tool-managed run requires recorded pass artifacts");
  }

  for (const name of fs.readdirSync(ctx.dir)) {
    if (/^human-acceptance(?:-[1-9][0-9]*)?\.md$/.test(name)) {
      const artifact = fs.lstatSync(path.join(ctx.dir, name), {
        throwIfNoEntry: false,
      });
      if (!artifact?.isFile()) {
        die(`tool-managed run has an invalid artifact: ${name}`);
      }
    }
  }

  for (const name of ["approval.json"]) {
    const artifact = fs.lstatSync(path.join(ctx.dir, name), {
      throwIfNoEntry: false,
    });
    if (artifact && !artifact.isFile()) {
      die(`tool-managed run has an invalid artifact: ${name}`);
    }
  }

  if (fs.existsSync(path.join(ctx.dir, "approval.json"))) {
    let approval;
    try {
      approval = JSON.parse(
        fs.readFileSync(path.join(ctx.dir, "approval.json"), "utf8"),
      );
    } catch {
      die("tool-managed approval.json is not valid JSON");
    }
    if (!validateApprovalObject(s, approval, activeHash)) {
      die(
        `tool-managed approval conflicts with run state; ${approvalExpectation(s, activeHash, approval)}`,
      );
    }
    const finalVerdict = passVerdicts.get(s.passes.at(-1)?.number);
    if (finalVerdict && approval.verdict !== finalVerdict) {
      die("tool-managed approval conflicts with the recorded Evaluator verdict");
    }
  }

  if (s.status === "merged" || s.outcome === "done") {
    if (
      s.outcome !== "done" ||
      s.status !== "merged" ||
      !/\bOutcome: done\b/.test(log)
    ) {
      die("tool-managed completed run requires a matching done outcome");
    }
  }
  if (s.outcome !== undefined && s.outcome !== "done") {
    die("tool-managed outcome conflicts with run state");
  }
  if (
    /\bOutcome: done\b/.test(log) &&
    (s.status !== "merged" || s.outcome !== "done")
  ) {
    die("tool-managed outcome conflicts with run state");
  }
  const metricsIndex = log.lastIndexOf("\n## Metrics\n");
  if (metricsIndex >= 0) {
    const metrics = log.slice(metricsIndex + 1);
    const metricCount = (label) => {
      const match = new RegExp(
        `^- ${label}:\\s*([0-9]+)\\b`,
        "m",
      ).exec(metrics);
      return match ? Number(match[1]) : null;
    };
    const recorded = metricCount("Implementor passes");
    const revisions = metricCount("Revise cycles");
    const evaluators = metricCount("Evaluator passes");
    const final =
      s.status === "merged" || s.outcome === "done" || /\bOutcome: done\b/.test(log);
    if (final && (recorded === null || revisions === null || evaluators === null)) {
      die("tool-managed final metrics are incomplete");
    }
    const passCount = s.passes.length;
    if (recorded !== null && recorded !== passCount) {
      die(
        `tool-managed metrics conflict with recorded pass state: Implementor passes ${recorded} != ${passCount}`,
      );
    }
    if (revisions !== null && revisions !== s.revisionTally) {
      die(
        `tool-managed metrics conflict with recorded pass state: Revise cycles ${revisions} != ${s.revisionTally}`,
      );
    }
    if (evaluators !== null && evaluators !== passCount) {
      die(
        `tool-managed metrics conflict with recorded pass state: Evaluator passes ${evaluators} != ${passCount}`,
      );
    }
  } else if (s.status === "merged" || s.outcome === "done") {
    die("tool-managed completed run requires final metrics");
  }
  console.log(
    `OK: tool-managed run record checked; ${logRel}; status ${s.status}; implementation ${
      s.implementation?.sha ?? "none"
    }`,
  );
}

function reviewedManualMergeMessage(ctx, messageName) {
  if (
    !messageName ||
    messageName === "." ||
    messageName === ".." ||
    path.basename(messageName) !== messageName
  ) {
    die("expected a run-local message filename");
  }
  const expected = readRegular(`${ctx.rel}/${messageName}`).toString("utf8");
  const headings = scanMarkdown(expected.split("\n")).headings;
  if (
    expected.split("\n")[0] !== `Merge ${ctx.ticketId}` ||
    headings[0]?.text !== "## What's changed" ||
    withTrailer(expected).trimEnd() !== expected.trimEnd()
  ) {
    die(
      "reviewed merge message requires the ticket subject, first release-note heading and final trailer",
    );
  }
  const logLines = readRegular(`${ctx.rel}/run.log`).toString("utf8").split("\n");
  const { h2 } = scanMarkdown(logLines);
  const paused = h2.filter((h) => h.text.startsWith("## Metrics (paused at "));
  if (paused.length > 0) {
    const specs = h2.filter((h) => h.text === "## SPEC CHANGE");
    const metrics = h2.filter((h) => h.text === "## Metrics");
    if (metrics.length === 0) {
      manualRecordCheck(ctx.rel, { allowUnfinalizedPaused: true });
      return expected;
    }
    if (
      metrics.length !== 1 ||
      h2.indexOf(metrics[0]) !== h2.length - 1 ||
      specs.length < 1 ||
      h2.at(-2) !== specs.at(-1) ||
      paused.some((h) => h2.indexOf(h) >= h2.indexOf(metrics[0]))
    ) {
      die("continued merge requires a final reviewed run record");
    }
    manualRecordCheck(ctx.rel);
    const eventPattern = /^-\s+\d{4}-\d\d-\d\dT\S+\s+(.+)$/gm;
    const events = [...logLines.join("\n").matchAll(eventPattern)].map(
      (match) => match[1],
    );
    if (!/\bOutcome: done\b/.test(events.at(-1) ?? "")) {
      die("continued merge requires a final done outcome");
    }
  }
  return expected;
}

function manualMergeMessageCheck(arg, messageName) {
  const ctx = manualRun(arg, { allowFinalized: true });
  reviewedManualMergeMessage(ctx, messageName);
  console.log(
    `OK: reviewed merge message structure checked for ${ctx.ticketId}; Git state and run records unchanged`,
  );
}

function manualMergeCheck(arg, target, baseline, closeout, merge, messageName) {
  const ctx = manualRun(arg, { allowFinalized: true });
  if (
    target === ctx.ticketId ||
    git(["check-ref-format", `refs/heads/${target}`]).status !== 0
  ) {
    die("expected a distinct local target branch");
  }
  for (const sha of [baseline, closeout, merge]) {
    fullCommit(sha);
  }
  const expected = reviewedManualMergeMessage(ctx, messageName);
  function checkPosition() {
    if (
      branchName() !== target ||
      headSha() !== merge ||
      gitOk(["rev-parse", "--verify", `refs/heads/${target}`]).trim() !==
        merge ||
      gitOk(["rev-parse", "--verify", `refs/heads/${ctx.ticketId}`]).trim() !==
        closeout ||
      gitOk([
        "--no-optional-locks",
        "status",
        "--porcelain",
        "--untracked-files=all",
        "--ignore-submodules=none",
      ]).trim() !== ""
    ) {
      die(
        "merge check requires pinned branch tips and a clean checkout on the target",
      );
    }
  }
  checkPosition();
  const parents = gitOk(["rev-list", "--parents", "-n", "1", merge])
    .trim()
    .split(" ");
  if (
    parents.join(" ") !== [merge, baseline, closeout].join(" ") ||
    baseline === closeout ||
    git(["merge-base", "--is-ancestor", baseline, closeout]).status !== 0 ||
    gitOk(["rev-parse", `${merge}^{tree}`]) !==
      gitOk(["rev-parse", `${closeout}^{tree}`]) ||
    gitOk(["log", "-1", "--format=%B", merge]).trimEnd() !== expected.trimEnd()
  ) {
    die("merge parents, ancestry, tree or reviewed message do not match");
  }
  requireTrailers(`${baseline}..${merge}`);
  checkPosition();
  console.log(
    `OK: merge mechanics checked: ${merge}; acceptance, scope and ledger require separate review`,
  );
}

function manualEvent(arg, message) {
  const ctx = manualRun(arg);
  if (!message || !message.trim() || /[\r\n]/.test(message)) {
    die("event message must be one non-empty line");
  }
  log(ctx, message.trim());
  console.log("OK: event and heartbeat recorded");
}

function manualHandoffGate(arg, pass) {
  const ctx = manualRun(arg);
  if (!/^[1-9][0-9]*$/.test(pass)) {
    die("pass must be a positive integer");
  }
  const handoff = `${ctx.rel}/handoff-${pass}.md`;
  readRegular(handoff);
  const gateArgs = ["harness/gates/handoff-complete.java", handoff];
  const result = cachedGate(gateArgs[0], [handoff]);
  const output = (result.stdout + result.stderr || String(result.error)).trim();
  const exit = result.status ?? "unavailable";
  const message =
    `handoff-completeness gate pass ${pass}: java ${gateArgs.join(" ")}; ` +
    `exit ${exit}; output: ${output || "(no output)"}`;
  logAt(ctx.dir, now(), message);
  if (result.error || result.status !== 0) {
    die(`handoff-completeness gate failed (exit ${exit}); ${output}`);
  }
  console.log(`OK: ${message}`);
}

function manualManifest(arg, pass, entry, final) {
  const ctx = manualRun(arg);
  if (!/^[1-9][0-9]*$/.test(pass)) {
    die("pass must be a positive integer");
  }
  if (branchName() !== ctx.ticketId) {
    die(`expected ticket branch ${ctx.ticketId}`);
  }
  for (const sha of [entry, final]) {
    fullCommit(sha);
  }
  if (
    headSha() !== final ||
    git(["merge-base", "--is-ancestor", entry, final]).status !== 0
  ) {
    die("final revision must be HEAD and descend from the pass entry");
  }
  const allowances = path.join(ctx.dir, "allowances.txt");
  if (!fs.lstatSync(allowances, { throwIfNoEntry: false })?.isFile()) {
    die("manual run requires a regular allowances.txt");
  }
  const changed = gitList([
    "diff",
    "--name-only",
    "--no-renames",
    "-z",
    entry,
    final,
  ]);
  if (changed.some((p) => /[\u0000-\u001f\ufffd]/.test(p))) {
    die("changed paths contain unsupported characters");
  }
  const manifest = path.join(ctx.dir, `changed-paths-${pass}.txt`);
  const contents = changed.map((p) => `${p}\n`).join("");
  try {
    fs.writeFileSync(manifest, contents, { flag: "wx" });
  } catch (error) {
    if (error.code === "EEXIST") {
      die(`manifest already exists: ${path.relative(ROOT, manifest)}`);
    }
    throw error;
  }
  if (fs.readFileSync(manifest, "utf8") !== contents || headSha() !== final) {
    die(
      "manifest read-back or final HEAD verification failed; preserve the manifest",
    );
  }
  log(
    ctx,
    `pass ${pass} changed-path manifest matches ${entry}..${final}: ${path.relative(ROOT, manifest)}`,
  );
  const manifestRel = path.relative(ROOT, manifest);
  const allowancesRel = path.relative(ROOT, allowances);
  const result = cachedGate("harness/gates/commit-scope.java", [
    manifestRel,
    allowancesRel,
  ]);
  const detail = (result.stdout + result.stderr || String(result.error)).trim();
  log(
    ctx,
    `implementation commit-scope gate pass ${pass}: java harness/gates/commit-scope.java ${manifestRel} ${allowancesRel}; exit ${result.status ?? "unavailable"}; ${detail}`,
  );
  if (result.error || result.status !== 0) {
    die(`commit-scope gate failed; manifest retained: ${detail}`);
  }
  console.log(
    `OK: manifest and scope gate passed: ${path.relative(ROOT, manifest)}`,
  );
}

function manualStatus(arg, next) {
  const ctx = manualRun(arg);
  if (!["in-progress", "failed", "awaiting-human"].includes(next)) {
    die("manual status must be in-progress, failed, or awaiting-human");
  }
  if (branchName() !== ctx.ticketId) {
    die(`expected ticket branch ${ctx.ticketId}`);
  }
  const ticket = readRegular(ticketPath(ctx.ticketId)).toString("utf8");
  const title = ticketTitle(ticket, ctx.ticketId);
  const base = gitOk(["show", `HEAD:${PLAN}`]);
  const current = readRegular(PLAN).toString("utf8");
  if (
    gitList(["diff", "--cached", "--name-only", "-z", "--", PLAN]).length > 0
  ) {
    die("plan has staged changes");
  }
  const row = ownRow(current, ctx.ticketId);
  const cells = cellsOf(row.text);
  const previous = cells?.[1];
  if (
    !cells ||
    !(
      (next === "in-progress" &&
        ["to-do", "failed", "awaiting-human"].includes(previous)) ||
      (next !== "in-progress" && previous === "in-progress")
    )
  ) {
    die(`invalid status transition: ${previous ?? "(invalid)"} -> ${next}`);
  }
  requireRow(current, ctx.ticketId, title, previous);
  const group = {
    Agent: "Agents",
    Feature: "Features",
    Bug: "Bugs",
    Dev: "Development",
    Optimization: "Optimizations",
  }[ctx.ticketId.split("-")[0]];
  const headings = [...current.slice(0, row.start).matchAll(/^### (.+)\s*$/gm)];
  if (headings.at(-1)?.[1].trim() !== group) {
    die(`ticket row is not in the ${group} table`);
  }
  const baseRow = ownRow(base, ctx.ticketId);
  const baseCells = cellsOf(baseRow.text);
  if (
    !baseCells ||
    !["to-do", "failed", "awaiting-human", "in-progress"].includes(baseCells[1])
  ) {
    die("committed plan has an invalid ticket status");
  }
  requireRow(base, ctx.ticketId, title, baseCells[1]);
  if (
    current !== base &&
    current !== rewriteRow(base, ctx.ticketId, [[1, "in-progress"]])
  ) {
    die("plan contains changes beyond the ticket's in-progress transition");
  }
  fs.writeFileSync(
    path.join(ROOT, PLAN),
    rewriteRow(current, ctx.ticketId, [[1, next]]),
  );
  log(
    ctx,
    `ledger ${ctx.ticketId}: ${previous} -> ${next}; Done on remains empty`,
  );
  console.log(`OK: ${ctx.ticketId} status ${next}`);
}

function requireNewManualRecord(ctx, name) {
  const rel = `${ctx.rel}/${name}`;
  assertNoSymlinks([rel]);
  if (fs.lstatSync(path.join(ctx.dir, name), { throwIfNoEntry: false })) {
    die(`${name} already exists: ${rel}`);
  }
  return rel;
}

function manualTokenUsageStart(arg, ...rest) {
  const metadata = parseMetadataOptions(rest, 0);
  if (!metadata) {
    die(
      "manual-token-usage-start requires --session and at least one --interaction",
    );
  }
  const ctx = manualRun(arg);
  const record = tokenUsageRecordFor(ctx.ticketId, metadata);
  const rel = requireNewManualRecord(ctx, TOKEN_USAGE_START_RECORD);
  writeRunJsonRecord(ctx.dir, TOKEN_USAGE_START_RECORD, record, {
    overwrite: false,
  });
  console.log(`OK: token-usage start recorded: ${rel}`);
}

function manualTokenUsageComplete(arg, ...rest) {
  const metadata = parseMetadataOptions(rest, 0);
  if (!metadata) {
    die(
      "manual-token-usage-complete requires --session and at least one --interaction",
    );
  }
  const ctx = manualRun(arg);
  const record = tokenUsageRecordFor(ctx.ticketId, metadata);
  const rel = requireNewManualRecord(ctx, TOKEN_USAGE_COMPLETION_RECORD);
  const startRecord = readStartTokenUsageRecord(ctx);
  if (!startRecord) {
    die(
      `${TOKEN_USAGE_START_RECORD} is required before recording completion metadata`,
    );
  }
  requireCompletionMatchesStart(startRecord, record, "completion");
  writeRunJsonRecord(ctx.dir, TOKEN_USAGE_COMPLETION_RECORD, record, {
    overwrite: false,
  });
  console.log(`OK: token-usage completion recorded: ${rel}`);
}

function guard(ctx, step, fn) {
  try {
    return fn();
  } catch (error) {
    if (error instanceof Failure) {
      ctx.state.failure = {
        step: ctx.state.stage ?? step,
        message: error.message,
        at: now(),
      };
      save(ctx);
      log(ctx, `FAILED ${ctx.state.failure.step}: ${error.message}`);
    }
    throw error;
  }
}

// ---------- ticket amendments and human-acceptance records ----------

const HUMAN_RECORD_RE = /^human-acceptance(?:-[1-9][0-9]*)?\.md$/;
const AMENDMENT_KEYS = [
  "version",
  "sequence",
  "runId",
  "ticketId",
  "priorHash",
  "proposedHash",
  "ticketCommit",
  "authorizationRecord",
  "authorizationSha256",
];
const APPROVAL_KEYS = ["ticket", "ticketHash", "sha", "verdict", "reviewer"];

function exactKeys(value, keys) {
  if (!value || typeof value !== "object" || Array.isArray(value)) {
    return false;
  }
  const actual = Object.keys(value);
  return (
    actual.length === keys.length &&
    keys.every((key) => Object.prototype.hasOwnProperty.call(value, key))
  );
}

function canonicalJson(value) {
  if (Array.isArray(value)) {
    return `[${value.map((item) => canonicalJson(item)).join(",")}]`;
  }
  if (value && typeof value === "object") {
    return `{${Object.keys(value)
      .sort()
      .map((key) => `${JSON.stringify(key)}:${canonicalJson(value[key])}`)
      .join(",")}}`;
  }
  return JSON.stringify(value);
}

function readRunFolderFile(ctx, name, label) {
  const rel = `${ctx.rel}/${name}`;
  assertNoSymlinks([rel]);
  const abs = path.join(ctx.dir, name);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (!stat || !stat.isFile() || stat.isSymbolicLink()) {
    die(`${label} is missing or not a regular file: ${name}`);
  }
  if (fs.realpathSync(abs) !== abs || path.dirname(fs.realpathSync(abs)) !== ctx.dir) {
    die(`${label} must be a regular file directly inside the run folder: ${name}`);
  }
  return { name, bytes: fs.readFileSync(abs), path: abs };
}

function declarationCorrectionExistingFile(ctx, value) {
  if (
    typeof value !== "string" ||
    value === "" ||
    value.includes("\\") ||
    path.posix.isAbsolute(value)
  ) {
    return null;
  }
  const prefix = `${ctx.rel}/`;
  if (!value.startsWith(prefix)) {
    return null;
  }
  const rest = value.slice(prefix.length);
  if (rest === "") {
    return null;
  }
  const parts = rest.split("/");
  if (parts.some((part) => part === "" || part === "." || part === "..")) {
    return null;
  }
  const abs = path.join(ctx.dir, ...parts);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (!stat || stat.isSymbolicLink() || !stat.isFile()) {
    return null;
  }
  let real;
  try {
    real = fs.realpathSync(abs);
  } catch {
    return null;
  }
  if (real !== abs) {
    return null;
  }
  return { abs, bytes: fs.readFileSync(abs) };
}

function validateDeclarationCorrectionRecords(
  ctx,
  { events, state = null, manual = false },
) {
  const names = fs
    .readdirSync(ctx.dir)
    .filter((name) => name.startsWith(DECLARATION_CORRECTION_PREFIX));
  if (names.length === 0) {
    return;
  }
  const fail = (name, condition) => {
    die(`declaration-correction record ${name}: ${condition}`);
  };
  const ticketId = state?.ticketId ?? ctx.ticketId;
  const records = [];
  for (const name of names) {
    const match = DECLARATION_CORRECTION_NAME_RE.exec(name);
    if (!match) {
      fail(
        name,
        "filename must match declaration-correction-<positive-integer>.json",
      );
    }
    const abs = path.join(ctx.dir, name);
    const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
    if (!stat) {
      fail(name, "record is missing");
    }
    if (stat.isSymbolicLink() || !stat.isFile()) {
      fail(name, "record must be a regular non-symlink file");
    }
    const resolved = fs.realpathSync(abs);
    if (resolved !== abs || path.dirname(resolved) !== ctx.dir) {
      fail(name, "record must be directly inside the run folder");
    }
    let value;
    try {
      value = JSON.parse(fs.readFileSync(abs, "utf8"));
    } catch {
      fail(name, "record is not valid JSON");
    }
    if (!exactKeys(value, DECLARATION_CORRECTION_KEYS)) {
      fail(name, "record must have exactly the required keys");
    }
    const fileSequence = Number(match[1]);
    if (!Number.isSafeInteger(value.version) || value.version !== 1) {
      fail(name, "version must be 1");
    }
    if (!Number.isSafeInteger(value.sequence) || value.sequence < 1) {
      fail(name, "sequence must be a positive integer");
    }
    if (value.sequence !== fileSequence) {
      fail(name, `sequence must match the filename sequence ${fileSequence}`);
    }
    if (typeof value.ticketId !== "string" || value.ticketId !== ticketId) {
      fail(name, `ticketId must match the run ticket ${ticketId}`);
    }
    if (!Number.isSafeInteger(value.pass) || value.pass < 1) {
      fail(name, "pass must be a positive integer");
    }
    const pass = value.pass;
    if (value.correctionClass !== "declaration-only") {
      fail(name, "correctionClass must be declaration-only");
    }
    if (
      typeof value.declaration !== "string" ||
      !DECLARATION_CORRECTION_DECLARATIONS.has(value.declaration)
    ) {
      fail(name, "declaration has an unsupported value");
    }
    if (value.gapKind !== "missing" && value.gapKind !== "malformed") {
      fail(name, "gapKind must be missing or malformed");
    }
    if (
      typeof value.requiredForm !== "string" ||
      value.requiredForm.trim() === ""
    ) {
      fail(name, "requiredForm must be a nonempty string");
    }
    const expectedHandoff = `${ctx.rel}/handoff-${pass}.md`;
    const expectedEvaluation = `${ctx.rel}/evaluation-${pass}.md`;
    if (
      typeof value.sourceArtifact !== "string" ||
      (value.sourceArtifact !== expectedHandoff &&
        value.sourceArtifact !== expectedEvaluation)
    ) {
      fail(
        name,
        "sourceArtifact must be the exact pass handoff or evaluation artifact path inside the run folder",
      );
    }
    if (
      typeof value.correctedArtifact !== "string" ||
      value.correctedArtifact !== value.sourceArtifact
    ) {
      fail(name, "correctedArtifact must equal sourceArtifact");
    }
    if (
      typeof value.implementationSha !== "string" ||
      !/^[a-f0-9]{40,64}$/.test(value.implementationSha)
    ) {
      fail(name, "implementationSha must be a full lowercase commit SHA");
    }
    if (
      typeof value.originalArtifactSha256 !== "string" ||
      !/^[a-f0-9]{64}$/.test(value.originalArtifactSha256)
    ) {
      fail(
        name,
        "originalArtifactSha256 must be 64 lowercase hexadecimal characters",
      );
    }
    if (
      typeof value.correctedArtifactSha256 !== "string" ||
      !/^[a-f0-9]{64}$/.test(value.correctedArtifactSha256)
    ) {
      fail(
        name,
        "correctedArtifactSha256 must be 64 lowercase hexadecimal characters",
      );
    }
    if (value.originalArtifactSha256 === value.correctedArtifactSha256) {
      fail(
        name,
        "originalArtifactSha256 and correctedArtifactSha256 must differ",
      );
    }
    if (
      typeof value.technicalVerdict !== "string" ||
      !DECLARATION_CORRECTION_VERDICTS.has(value.technicalVerdict)
    ) {
      fail(
        name,
        "technicalVerdict must be none, pass, revise, or awaiting-human",
      );
    }
    if (value.technicalVerdict === "none") {
      if (value.technicalVerdictArtifact !== "none") {
        fail(
          name,
          "technicalVerdictArtifact must be none when technicalVerdict is none",
        );
      }
    } else {
      if (value.technicalVerdictArtifact !== expectedEvaluation) {
        fail(
          name,
          "technicalVerdictArtifact must be the exact evaluation artifact path for the pass",
        );
      }
      if (
        !declarationCorrectionExistingFile(
          ctx,
          value.technicalVerdictArtifact,
        )
      ) {
        fail(
          name,
          "technicalVerdictArtifact is missing or outside the run folder",
        );
      }
    }
    if (value.sourceArtifact === expectedEvaluation) {
      if (value.technicalVerdict === "none") {
        fail(
          name,
          "technicalVerdict must retain the evaluation verdict when sourceArtifact is the evaluation artifact",
        );
      }
      if (value.technicalVerdictArtifact !== value.sourceArtifact) {
        fail(
          name,
          "technicalVerdictArtifact must equal sourceArtifact for an evaluation correction",
        );
      }
    }
    const handoffAbs = path.join(ctx.dir, `handoff-${pass}.md`);
    const handoffStat = fs.lstatSync(handoffAbs, { throwIfNoEntry: false });
    if (
      !handoffStat ||
      handoffStat.isSymbolicLink() ||
      !handoffStat.isFile() ||
      fs.realpathSync(handoffAbs) !== handoffAbs ||
      path.dirname(fs.realpathSync(handoffAbs)) !== ctx.dir
    ) {
      fail(
        name,
        `pass ${pass} has no exact regular handoff-${pass}.md artifact`,
      );
    }
    if (!declarationCorrectionExistingFile(ctx, value.sourceArtifact)) {
      fail(name, "sourceArtifact is missing or outside the run folder");
    }
    if (!declarationCorrectionExistingFile(ctx, value.failureEvidence)) {
      fail(name, "failureEvidence is missing or outside the run folder");
    }
    if (manual) {
      const pattern = new RegExp(
        `\\bImplementor returned pass ${pass} commit ([a-f0-9]{40,64})\\b`,
      );
      const shas = events
        .map((event) => pattern.exec(event.text)?.[1])
        .filter(Boolean);
      if (shas.length === 0) {
        fail(
          name,
          `no Implementor returned pass ${pass} commit bullet records an implementation SHA`,
        );
      }
      if (shas.some((sha) => sha !== value.implementationSha)) {
        fail(
          name,
          "implementationSha conflicts with the recorded Implementor returned pass commit bullet",
        );
      }
    } else {
      const recordedPass = Array.isArray(state?.passes)
        ? state.passes.find((entry) => entry.number === pass)
        : null;
      if (!recordedPass || typeof recordedPass.implementationSha !== "string") {
        fail(name, `pass ${pass} has no recorded pass SHA`);
      }
      if (recordedPass.implementationSha !== value.implementationSha) {
        fail(name, "implementationSha conflicts with the recorded pass SHA");
      }
      if (
        value.sourceArtifact === expectedEvaluation &&
        recordedPass.verdict === "revise" &&
        /^[a-f0-9]{64}$/.test(recordedPass.evaluationSha256 ?? "")
      ) {
        fail(
          name,
          "evaluation artifact is already tool-bound for a recorded revise verdict; stop for owner disposition",
        );
      }
    }
    records.push({ name, fileSequence, value });
  }
  records.sort((a, b) => a.fileSequence - b.fileSequence);
  const counts = new Map();
  for (const record of records) {
    counts.set(record.fileSequence, (counts.get(record.fileSequence) ?? 0) + 1);
  }
  for (const record of records) {
    if (counts.get(record.fileSequence) > 1) {
      fail(record.name, `duplicate sequence ${record.fileSequence}`);
    }
  }
  for (let index = 0; index < records.length; index += 1) {
    if (records[index].fileSequence !== index + 1) {
      fail(
        records[index].name,
        `sequence gap at ${index + 1}; found sequence ${records[index].fileSequence}`,
      );
    }
  }
  const latestByArtifact = new Map();
  for (const record of records) {
    const artifact = record.value.sourceArtifact;
    const previous = latestByArtifact.get(artifact);
    if (
      previous &&
      record.value.originalArtifactSha256 !==
        previous.value.correctedArtifactSha256
    ) {
      fail(
        record.name,
        `originalArtifactSha256 does not match the previous corrected hash for ${artifact}`,
      );
    }
    latestByArtifact.set(artifact, record);
  }
  for (const [artifact, record] of latestByArtifact) {
    const file = declarationCorrectionExistingFile(ctx, artifact);
    if (!file) {
      fail(record.name, "sourceArtifact is missing or outside the run folder");
    }
    if (sha256(file.bytes) !== record.value.correctedArtifactSha256) {
      fail(
        record.name,
        `correctedArtifactSha256 does not match the current artifact hash for ${artifact}`,
      );
    }
  }
  const correctionBullets = events.filter((event) =>
    event.text.includes("declaration-only correction"),
  );
  for (const record of records) {
    if (!correctionBullets.some((event) => event.text.includes(record.name))) {
      fail(
        record.name,
        "record filename is absent from a run-log declaration-only correction bullet",
      );
    }
  }
}

function resolveRunLocalFile(ctx, arg, pattern, label) {
  if (typeof arg !== "string" || arg === "" || arg.includes("\\")) {
    die(`${label} must name a run-local file`);
  }
  const base = path.basename(arg);
  if (!pattern.test(base)) {
    die(`${label} must name a supported run-local record: ${arg}`);
  }
  const absGiven = path.isAbsolute(arg) ? path.resolve(arg) : path.resolve(ROOT, arg);
  if (base !== arg && absGiven !== path.join(ctx.dir, base)) {
    die(`${label} must be directly inside the run folder: ${arg}`);
  }
  return readRunFolderFile(ctx, base, label);
}

function readAmendmentEntries(ctx) {
  const name = "ticket-amendments.jsonl";
  const rel = `${ctx.rel}/${name}`;
  const abs = path.join(ctx.dir, name);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (!stat) {
    return [];
  }
  if (!stat.isFile() || stat.isSymbolicLink()) {
    die("ticket amendment journal is not a regular file");
  }
  assertNoSymlinks([rel]);
  if (fs.realpathSync(abs) !== abs || path.dirname(fs.realpathSync(abs)) !== ctx.dir) {
    die("ticket amendment journal is not a regular run-local file");
  }
  const content = fs.readFileSync(abs, "utf8");
  if (!content.endsWith("\n")) {
    die("ticket amendment journal is malformed: missing final newline");
  }
  const lines = content.slice(0, -1).split("\n");
  return lines.map((line, index) => {
    if (line.trim() === "") {
      die(`ticket amendment journal has a blank line at ${index + 1}`);
    }
    let entry;
    try {
      entry = JSON.parse(line);
    } catch {
      die(`ticket amendment journal entry ${index + 1} is not valid JSON`);
    }
    if (!exactKeys(entry, AMENDMENT_KEYS)) {
      die(`ticket amendment journal entry ${index + 1} has unexpected keys`);
    }
    return entry;
  });
}

function readTicketSnapshot(ctx) {
  const snapshot = readRegular(`${ctx.rel}/ticket.snapshot.md`);
  if (
    !/^[a-f0-9]{64}$/.test(ctx.state.ticketHash ?? "") ||
    sha256(snapshot) !== ctx.state.ticketHash
  ) {
    die("original ticket snapshot evidence is missing or changed");
  }
  return snapshot;
}

function gitTreeEntry(commit, rel, label) {
  const out = gitOk(["ls-tree", "-z", commit, "--", rel]);
  const entries = out.split("\0").filter(Boolean);
  if (entries.length === 0) {
    return null;
  }
  if (entries.length !== 1) {
    die(`${label}: unexpected tree entries for ${rel}`);
  }
  const match = /^([0-7]{6}) (blob|tree|commit) ([0-9a-f]+)\t(.+)$/.exec(entries[0]);
  if (!match || match[4] !== rel) {
    die(`${label}: cannot parse tree entry for ${rel}`);
  }
  return { mode: match[1], type: match[2], oid: match[3] };
}

function readCommitRegularFile(commit, rel, label) {
  const entry = gitTreeEntry(commit, rel, label);
  if (!entry) {
    die(`${label}: ${rel} is missing at ${commit}`);
  }
  if (entry.type !== "blob" || !/^100[0-7]{3}$/.test(entry.mode)) {
    die(`${label}: ${rel} at ${commit} is not a regular file`);
  }
  const blob = git(["cat-file", "blob", entry.oid], { encoding: null });
  if (blob.status !== 0 || !Buffer.isBuffer(blob.stdout)) {
    die(`${label}: cannot read ${rel} at ${commit}`);
  }
  return { bytes: blob.stdout, mode: entry.mode, oid: entry.oid };
}

function requireCommitObject(sha, label) {
  if (typeof sha !== "string" || !/^[a-f0-9]{40,64}$/.test(sha)) {
    die(`${label} must be a full commit SHA`);
  }
  const result = git(["rev-parse", "--verify", "-q", `${sha}^{commit}`]);
  if (result.status !== 0 || result.stdout.trim() !== sha) {
    die(`${label} is not a commit: ${sha}`);
  }
  const row = gitOk(["rev-list", "--parents", "-n", "1", sha]).trim().split(" ");
  return { sha, parents: row.slice(1) };
}

function validateLedgerLifecycleChange(oldPlan, newPlan, id) {
  if (!onlyRowDiffers(oldPlan, newPlan, id)) {
    die("ledger lifecycle commit changes harness/plan.md outside the ticket row");
  }
  const before = cellsOf(ownRow(oldPlan, id).text);
  const after = cellsOf(ownRow(newPlan, id).text);
  if (
    !validTicketRowShape(before) ||
    !validTicketRowShape(after) ||
    before.length !== after.length
  ) {
    die("ledger lifecycle commit has a malformed ticket row");
  }
  if (
    before[0] !== after[0] ||
    before[2] !== after[2] ||
    before[3] !== "" ||
    after[3] !== "" ||
    (before.length === 5 && before[4] !== after[4])
  ) {
    die("ledger lifecycle commit may change only the ticket row status");
  }
  const statuses = new Set([
    "to-do",
    "in-progress",
    "failed",
    "awaiting-human",
  ]);
  if (
    !statuses.has(before[1]) ||
    !statuses.has(after[1]) ||
    before[1] === after[1]
  ) {
    die("ledger lifecycle commit must make a valid ticket row status change");
  }
}

function extractProtectedSection(text, matcher, label, headingCheck) {
  const lines = text.split(/\r?\n/);
  const { headings } = scanMarkdown(lines);
  const candidates = headings.filter((heading) =>
    matcher.test(heading.text.replace(/^ {0,3}#{1,6}/, "").trim()),
  );
  if (candidates.length === 0) {
    return null;
  }
  if (candidates.length > 1) {
    die(`malformed or ambiguous protected boundary: ${label}`);
  }
  const [heading] = candidates;
  const headingText = heading.text.replace(/^ {0,3}#{1,6}/, "").trim();
  if (headingCheck && !headingCheck(headingText)) {
    die(`malformed protected boundary: ${label}`);
  }
  const level = (/^ {0,3}(#{1,6})/.exec(heading.text)?.[1] ?? "").length;
  const next = headings.find((candidate) => {
    if (candidate.i <= heading.i) {
      return false;
    }
    const nextLevel = (/^ {0,3}(#{1,6})/.exec(candidate.text)?.[1] ?? "").length;
    return nextLevel <= level;
  });
  const end = next ? next.i : lines.length;
  const bodyLines = lines.slice(heading.i + 1, end);
  while (bodyLines.length > 0 && bodyLines.at(-1).trim() === "") {
    bodyLines.pop();
  }
  return { heading: heading.text.trim(), body: bodyLines.join("\n") };
}

function compareProtectedSection(
  oldText,
  newText,
  matcher,
  label,
  headingCheck,
) {
  const before = extractProtectedSection(oldText, matcher, label, headingCheck);
  const after = extractProtectedSection(newText, matcher, label, headingCheck);
  if ((before === null) !== (after === null)) {
    die(`ticket amendment changes a protected boundary: ${label} heading presence`);
  }
  if (before === null) {
    return;
  }
  if (before.heading !== after.heading || before.body !== after.body) {
    die(`ticket amendment changes a protected boundary: ${label}`);
  }
}

function assertProtectedBoundaries(oldText, newText) {
  let oldLoaded;
  let newLoaded;
  try {
    oldLoaded = loadProfile(oldText);
  } catch (error) {
    if (error instanceof Failure) {
      die(`active ticket has a malformed protected execution profile: ${error.message}`);
    }
    throw error;
  }
  try {
    newLoaded = loadProfile(newText);
  } catch (error) {
    if (error instanceof Failure) {
      die(`ticket amendment has a malformed protected execution profile: ${error.message}`);
    }
    throw error;
  }
  if ((oldLoaded === null) !== (newLoaded === null)) {
    die("ticket amendment changes a protected boundary: execution profile presence");
  }
  if (oldLoaded === null) {
    die("ticket amendment requires an execution profile in the active ticket");
  }
  if (canonicalJson(oldLoaded.profile) !== canonicalJson(newLoaded.profile)) {
    die("ticket amendment changes a protected boundary: execution profile");
  }
  compareProtectedSection(
    oldText,
    newText,
    /^Scope-gate allowances\b/i,
    "Scope-gate allowances",
    (heading) => heading === "Scope-gate allowances",
  );
  compareProtectedSection(
    oldText,
    newText,
    /^Mechanical checks\b/i,
    "Mechanical checks",
    (heading) =>
      /^Mechanical checks(?: \(the Evaluator re-runs\)| and closeout verification)?$/.test(
        heading,
      ),
  );
  compareProtectedSection(
    oldText,
    newText,
    /^One-time manual verification\b/i,
    "One-time manual verification",
    (heading) => heading === "One-time manual verification",
  );
  let oldExtensions;
  let newExtensions;
  try {
    oldExtensions = extractGateExtensions(oldText);
  } catch (error) {
    if (error instanceof Failure) {
      die(
        `active ticket has a malformed protected boundary: ticket-assigned gate extensions (${error.message})`,
      );
    }
    throw error;
  }
  try {
    newExtensions = extractGateExtensions(newText);
  } catch (error) {
    if (error instanceof Failure) {
      die(
        `ticket amendment changes a protected boundary: ticket-assigned gate extensions (${error.message})`,
      );
    }
    throw error;
  }
  if ((oldExtensions === null) !== (newExtensions === null)) {
    die(
      "ticket amendment changes a protected boundary: ticket-assigned gate extensions heading presence",
    );
  }
  if (
    oldExtensions !== null &&
    (oldExtensions.length !== newExtensions.length ||
      oldExtensions.some((entry, index) => entry !== newExtensions[index]))
  ) {
    die(
      "ticket amendment changes a protected boundary: ticket-assigned gate extensions",
    );
  }
}

function splitTableLine(line) {
  const trimmed = line.trim();
  if (!trimmed.startsWith("|") || !trimmed.endsWith("|")) {
    return null;
  }
  const inner = trimmed.slice(1, -1);
  const cells = [];
  let current = "";
  for (let i = 0; i < inner.length; i += 1) {
    const char = inner[i];
    if (char === "\\" && inner[i + 1] === "|") {
      current += "|";
      i += 1;
      continue;
    }
    if (char === "|") {
      cells.push(current.trim());
      current = "";
      continue;
    }
    current += char;
  }
  cells.push(current.trim());
  return cells;
}

function parseDecisionTable(sectionLines, label, { requireRows }) {
  const groups = [];
  let current = null;
  for (const line of sectionLines) {
    if (line.trim().startsWith("|")) {
      if (!current) {
        current = [];
        groups.push(current);
      }
      current.push(line);
    } else {
      current = null;
    }
  }
  if (groups.length === 0) {
    if (requireRows) {
      die(`${label} requires a completed decision table`);
    }
    return null;
  }
  if (groups.length > 1) {
    die(`${label} has multiple decision tables`);
  }
  const rows = groups[0].map((line) => splitTableLine(line));
  if (rows.some((row) => row === null)) {
    die(`${label} has a malformed decision table row`);
  }
  if (rows.length < 2) {
    die(`${label} has a malformed decision table`);
  }
  const header = rows[0];
  const separator = rows[1];
  if (
    separator.length !== header.length ||
    separator.some((cell) => !/^:?-{3,}:?$/.test(cell.trim()))
  ) {
    die(`${label} has a malformed decision table separator`);
  }
  const humanIndexes = header
    .map((cell, index) => (/^human decision\b/i.test(cell) ? index : -1))
    .filter((index) => index >= 0);
  const rationaleIndexes = header
    .map((cell, index) => (/^rationale$/i.test(cell) ? index : -1))
    .filter((index) => index >= 0);
  if (humanIndexes.length !== 1 || rationaleIndexes.length !== 1) {
    die(`${label} table must have one Human decision and one Rationale column`);
  }
  const humanIndex = humanIndexes[0];
  const rationaleIndex = rationaleIndexes[0];
  const dataRows = rows.slice(2);
  if (requireRows && dataRows.length === 0) {
    die(`${label} requires at least one decision row`);
  }
  const numbers = new Set();
  const parsed = dataRows.map((cells) => {
    if (cells.length !== header.length) {
      die(`${label} has a decision row with the wrong number of cells`);
    }
    const number = cells[0].trim();
    if (!/^[1-9][0-9]*$/.test(number) || numbers.has(number)) {
      die(`${label} has an invalid or duplicate decision row number: ${number || "(blank)"}`);
    }
    numbers.add(number);
    return {
      number,
      cells,
      decision: cells[humanIndex].trim(),
      rationale: cells[rationaleIndex].trim(),
    };
  });
  return { header, rows: parsed };
}

function requireCompletedDecisionTable(sectionLines, label) {
  const table = parseDecisionTable(sectionLines, label, { requireRows: true });
  for (const row of table.rows) {
    if (row.decision === "") {
      die(`${label} row ${row.number} has a blank Human decision`);
    }
    if (
      /\{\{[^}]*\}\}/.test(row.decision) ||
      /\{\{[^}]*\}\}/.test(row.rationale)
    ) {
      die(`${label} row ${row.number} contains an unfilled placeholder`);
    }
    if (/^(?:unanswered|undecided|tbd|todo|pending|blank|none)$/i.test(row.decision)) {
      die(`${label} row ${row.number} has an unanswered Human decision`);
    }
  }
  return table;
}

function exactH2Section(lines, h2, heading, label, { optional = false } = {}) {
  const matches = h2.filter((item) => item.text.trim() === heading);
  if (matches.length === 0) {
    if (optional) {
      return null;
    }
    die(`${label} is missing heading: ${heading}`);
  }
  if (matches.length > 1) {
    die(`${label} has an ambiguous heading: ${heading}`);
  }
  const [match] = matches;
  const next = h2.find((item) => item.i > match.i);
  return {
    lines: lines.slice(match.i + 1, next ? next.i : lines.length),
    start: match.i,
  };
}

function parsePartDDisposition(section, label) {
  const dispositions = [];
  for (const line of section.lines) {
    const box = /^\s*-\s+\[([^\]]*)\]\s*(.*)$/.exec(line);
    if (!box) {
      continue;
    }
    if (![" ", "x", "X"].includes(box[1])) {
      die(`${label} has a malformed Part D checkbox`);
    }
    const content = box[2].trim();
    const bold = /^\*\*(.+?)\*\*/.exec(content);
    if (!bold) {
      die(`${label} has a malformed Part D disposition checkbox`);
    }
    const name = bold[1].trim().replace(/\.\s*$/, "");
    dispositions.push({ checked: box[1].toLowerCase() === "x", label: name });
  }
  if (dispositions.length === 0) {
    die(`${label} has no Part D dispositions`);
  }
  const checked = dispositions.filter((item) => item.checked);
  if (checked.length !== 1) {
    die(
      `${label} must have exactly one checked Part D disposition; found ${checked.length}`,
    );
  }
  return checked[0].label;
}

function extractPartDScopeRationale(section, label) {
  const values = [];
  for (let i = 0; i < section.lines.length; i += 1) {
    const match = /^\s*Scope or rationale for my decision:\s*(.*)$/.exec(
      section.lines[i],
    );
    if (!match) {
      continue;
    }
    let value = match[1].trim();
    if (value === "") {
      const extra = [];
      for (let j = i + 1; j < section.lines.length; j += 1) {
        const line = section.lines[j].trim();
        if (
          line === "" ||
          /^(?:Human name or authorized role|Date\/time and time zone):/.test(line) ||
          /^#{1,6}\s/.test(line)
        ) {
          break;
        }
        extra.push(line);
      }
      value = extra.join(" ").trim();
    }
    values.push(value);
  }
  if (values.length > 1) {
    die(`${label} has multiple Scope or rationale fields`);
  }
  return values.length === 0 ? "" : values[0];
}

function hasIdToken(text, id) {
  const escaped = id.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  return new RegExp(`(^|[^A-Za-z0-9])${escaped}(?![A-Za-z0-9])`).test(text);
}

const CONTRACTED_NEGATION_RE =
  /\b(?:don|doesn|didn|won|wouldn|couldn|shouldn|isn|aren|wasn|weren|haven|hasn|hadn|mustn|needn|shan)['’]t\b|\bcan['’]t\b|\bcannot\b/;
const APPROVAL_WORD_RE =
  /\b(?:approv(?:e|es|ed|ing|al)|authoriz(?:e|es|ed|ing)|accept(?:s|ed|ing|ance)?|consent(?:s|ed|ing)?|endors(?:e|es|ed|ing)|ratif(?:y|ies|ied))\b/;
const REFUSAL_WORD_RE =
  /\b(?:reject(?:s|ed|ing)?|declin(?:e|es|ed|ing)|den(?:y|ies|ied|ying)|refus(?:e|es|ed|ing)|disapprov(?:e|es|ed|ing)|oppos(?:e|es|ed|ing)|veto(?:es|ed|ing)?|object(?:s|ed|ing)?|nope|nay|unapproved|unacceptable)\b/;
const NEGATED_APPROVAL_RE =
  /\b(?:not|never|no|without|none|nothing)\b(?:\s+\w+){0,4}\s+(?:approv\w*|authoriz\w*|accept\w*|consent\w*|endors\w*|ratif\w*)\b|\b(?:approv\w*|authoriz\w*|accept\w*|consent\w*)\s+(?:is|are|was|were|has been|have been|will be|would be|should be)?\s*(?:not|never)\b/;
const BARE_NEGATIVE_RE =
  /^(?:no|nope|nay|never|none|nothing|false|decline|declined|reject|rejected|deny|denied|refuse|refused|disapprove|disapproved|not approved|not authorized|not accepted|unapproved|no approval|do not approve|don't approve)$/;

function isBareNegativeAnswer(normalized) {
  const stripped = normalized.replace(/[\s.!?,;:-]+$/g, "").trim();
  if (BARE_NEGATIVE_RE.test(stripped)) {
    return true;
  }
  return /^no(?:\s*[!,.;:]|\s*$)/.test(normalized);
}

function decisionTextPolarity(text) {
  const blocks = text
    .replace(/[\u2018\u2019]/g, "'")
    .toLowerCase()
    .split(/\r?\n+/)
    .map((block) => block.replace(/\s+/g, " ").trim())
    .filter(Boolean);
  if (blocks.length === 0) {
    return { empty: true, negative: false, approval: false };
  }
  let negative = false;
  let approval = false;
  for (const block of blocks) {
    if (isBareNegativeAnswer(block)) {
      negative = true;
      continue;
    }
    const clauses = block
      .split(
        /[.!?;:]+|,\s*(?:but|however|although|though)\b|\b(?:but|however|although|though)\b/,
      )
      .map((clause) => clause.trim())
      .filter(Boolean);
    for (const clause of clauses) {
      if (isBareNegativeAnswer(clause)) {
        negative = true;
        continue;
      }
      if (
        CONTRACTED_NEGATION_RE.test(clause) ||
        REFUSAL_WORD_RE.test(clause) ||
        NEGATED_APPROVAL_RE.test(clause) ||
        /\bnot\s+(?:this|the|that|it|an?|any)\b/.test(clause)
      ) {
        negative = true;
        continue;
      }
      if (APPROVAL_WORD_RE.test(clause)) {
        approval = true;
      }
    }
  }
  return { empty: false, negative, approval };
}

function assertPositiveApproval(text, label) {
  const polarity = decisionTextPolarity(text);
  if (polarity.empty) {
    die(`${label} is empty`);
  }
  if (polarity.negative) {
    die(`${label} contains a negation or refusal`);
  }
  if (!polarity.approval) {
    die(`${label} must explicitly approve the amendment`);
  }
}

function assertNoContradiction(text, label) {
  if (text.trim() === "") {
    return;
  }
  if (decisionTextPolarity(text).negative) {
    die(`${label} contains a rejection or conflicting instruction`);
  }
}

function rejectBlockingPartC(section, label) {
  const tableLines = section.lines.filter((line) =>
    line.trim().startsWith("|"),
  );
  if (tableLines.length === 0) {
    return;
  }
  const rows = tableLines.map((line) => splitTableLine(line));
  if (rows.some((row) => row === null) || rows.length < 2) {
    die(`${label} table is malformed`);
  }
  const header = rows[0];
  const separator = rows[1];
  if (
    separator.length !== header.length ||
    separator.some((cell) => !/^:?-{3,}:?$/.test(cell.trim()))
  ) {
    die(`${label} table separator is malformed`);
  }
  const blockingIndexes = header
    .map((cell, index) => (/^blocking\?/i.test(cell) ? index : -1))
    .filter((index) => index >= 0);
  if (blockingIndexes.length !== 1) {
    die(`${label} table must have one Blocking? column`);
  }
  const blockingIndex = blockingIndexes[0];
  for (const cells of rows.slice(2)) {
    if (cells.length !== header.length) {
      die(`${label} table row is malformed`);
    }
    if (/^(?:yes|true|blocking)\b/i.test(cells[blockingIndex].trim())) {
      die(`${label} contains a blocking requested change`);
    }
  }
}

function validateOwnerDecision(text, { runId, ticketId, priorHash, proposedHash }) {
  if (text.trim() === "") {
    die("owner decision text is empty");
  }
  if (/\{\{[^}]*\}\}/.test(text)) {
    die("owner decision contains an unfilled placeholder");
  }
  const ticketTokens =
    text.match(/(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*/g) ?? [];
  for (const token of ticketTokens) {
    if (token !== ticketId) {
      die(`owner decision names a different ticket: ${token}`);
    }
  }
  const runTokens =
    text.match(
      /(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*-[0-9]{8}-[0-9]{4,6}(?:-[1-9][0-9]*)?/g,
    ) ?? [];
  for (const token of runTokens) {
    if (token !== runId) {
      die(`owner decision names a different run: ${token} (expected ${runId})`);
    }
  }
  if (!hasIdToken(text, runId)) {
    die(`owner decision must identify the exact run ID: ${runId}`);
  }
  if (!hasIdToken(text, ticketId)) {
    die(`owner decision must identify the exact ticket ID: ${ticketId}`);
  }
  const hashes = new Set(
    [
      ...text.matchAll(
        /(?<![0-9a-fA-F])([0-9a-fA-F]{64})(?![0-9a-fA-F])/g,
      ),
    ].map((match) => match[1].toLowerCase()),
  );
  if (!hashes.has(priorHash)) {
    die(`owner decision must cite the exact prior ticket SHA-256 hash: ${priorHash}`);
  }
  if (!hashes.has(proposedHash)) {
    die(
      `owner decision must cite the exact proposed ticket SHA-256 hash: ${proposedHash}`,
    );
  }
  for (const hash of hashes) {
    if (hash !== priorHash && hash !== proposedHash) {
      die(`owner decision cites an extra or different SHA-256 value: ${hash}`);
    }
  }
  const polarity = decisionTextPolarity(text);
  if (polarity.negative) {
    die("owner decision contains a rejection or conflicting instruction");
  }
  if (!polarity.approval) {
    die("owner decision must explicitly approve the amendment");
  }
}

function validateAmendmentAuthorization(text, expected) {
  const lines = text.split(/\r?\n/);
  if (!/^# Human verification, decisions and acceptance\b/.test(lines[0] ?? "")) {
    die("amendment authorization must use the human-acceptance template title");
  }
  const { h2 } = scanMarkdown(lines);
  const partB = exactH2Section(
    lines,
    h2,
    "## Part B — Decisions needed",
    "amendment authorization Part B",
  );
  const partC = exactH2Section(
    lines,
    h2,
    "## Part C — Feedback and requested changes (optional)",
    "amendment authorization Part C",
    { optional: true },
  );
  const partD = exactH2Section(
    lines,
    h2,
    "## Part D — Human disposition",
    "amendment authorization Part D",
  );
  const selected = parsePartDDisposition(partD, "amendment authorization");
  if (selected !== "Decisions given, continue") {
    die(
      `amendment authorization requires exactly one checked Part D disposition "Decisions given, continue"; found ${JSON.stringify(selected)}`,
    );
  }
  const table = requireCompletedDecisionTable(
    partB.lines,
    "amendment authorization Part B",
  );
  if (partC) {
    rejectBlockingPartC(partC, "amendment authorization Part C");
  }
  const scopeRationale = extractPartDScopeRationale(
    partD,
    "amendment authorization",
  );
  const parts = [];
  for (const row of table.rows) {
    assertPositiveApproval(
      row.decision,
      `amendment authorization Part B row ${row.number} Human decision`,
    );
    if (row.rationale !== "") {
      assertNoContradiction(
        row.rationale,
        `amendment authorization Part B row ${row.number} Rationale`,
      );
      parts.push(row.rationale);
    }
    parts.push(row.decision);
  }
  if (scopeRationale !== "") {
    assertNoContradiction(
      scopeRationale,
      "amendment authorization Part D Scope or rationale",
    );
    parts.push(scopeRationale);
  }
  validateOwnerDecision(parts.join("\n"), expected);
}

function passArtifactName(kind, number) {
  return `${kind}-${number}.${kind === "changed-paths" ? "txt" : "md"}`;
}

function validatePassArtifactFile(ctx, name) {
  const abs = path.join(ctx.dir, name);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (!stat) {
    die(`missing pass artifact: ${name}; a regular ${name} is required`);
  }
  if (stat.isSymbolicLink() || !stat.isFile()) {
    die(`invalid pass artifact type: ${name}; a regular ${name} is required`);
  }
  return fs.readFileSync(abs);
}

function scanPassArtifacts(ctx, maxNumber) {
  const artifacts = new Map();
  for (const name of fs.readdirSync(ctx.dir)) {
    if (!/^(?:handoff|changed-paths|evaluation)-/.test(name)) {
      continue;
    }
    const supplement = /^evaluation-([1-9][0-9]*)-supplement\.md$/.exec(name);
    if (supplement) {
      const number = Number(supplement[1]);
      if (!Number.isInteger(number) || number < 1 || number > maxNumber) {
        die(`unexpected pass artifact: ${name}`);
      }
      validatePassArtifactFile(ctx, name);
      continue;
    }
    const match = PASS_ARTIFACT_RE.exec(name);
    if (
      !match ||
      (match[1] === "changed-paths" ? match[3] !== ".txt" : match[3] !== ".md")
    ) {
      die(`unexpected pass artifact: ${name}`);
    }
    const number = Number(match[2]);
    if (!Number.isInteger(number) || number < 1 || number > maxNumber) {
      die(`unexpected pass artifact: ${name}`);
    }
    if (artifacts.has(name)) {
      die(`duplicate pass artifact: ${name}`);
    }
    validatePassArtifactFile(ctx, name);
    artifacts.set(name, number);
  }
  for (let number = 1; number <= maxNumber; number += 1) {
    for (const kind of ["handoff", "changed-paths", "evaluation"]) {
      const name = passArtifactName(kind, number);
      if (!artifacts.has(name)) {
        die(`missing pass artifact: ${name}; a regular ${name} is required`);
      }
    }
  }
  return artifacts;
}

function currentPassEntryHead(state) {
  return state.passes.at(-1)?.implementationSha ?? state.baselineSha;
}

function validatePassChainState(ctx) {
  const s = ctx.state;
  if (!Array.isArray(s.passes)) {
    die("tool-managed state is missing recorded passes");
  }
  if (!Number.isInteger(s.currentPass) || s.currentPass < 1) {
    die("tool-managed state has an invalid current pass");
  }
  if (s.currentPass > MAX_PASSES) {
    die(`revision limit reached: at most ${MAX_REVISIONS} revision passes are allowed`);
  }
  if (!Number.isInteger(s.revisionTally) || s.revisionTally < 0) {
    die("tool-managed state has an invalid revision tally");
  }
  if (s.revisionTally > MAX_REVISIONS) {
    die(`revision limit reached: at most ${MAX_REVISIONS} revision passes are allowed`);
  }
  if (s.lane === "lightweight") {
    if (
      s.currentPass !== 1 ||
      s.revisionTally !== 0 ||
      s.passes.length > 1
    ) {
      die("the lightweight lane supports only one pass and no revisions");
    }
  }
  const completed = s.passes.length;
  if (completed !== s.currentPass && completed !== s.currentPass - 1) {
    die("pass state has skipped or duplicate pass numbers");
  }
  if (s.revisionTally !== s.currentPass - 1) {
    die("pass state revision tally is inconsistent with recorded passes");
  }
  const declared = new Set(s.profile.paths);
  for (let index = 0; index < completed; index += 1) {
    const pass = s.passes[index];
    if (!pass || typeof pass !== "object" || Array.isArray(pass)) {
      die(`pass state entry ${index + 1} is malformed`);
    }
    if (!Number.isInteger(pass.number) || pass.number !== index + 1) {
      die("pass state has skipped or duplicate pass numbers");
    }
    if (!/^[a-f0-9]{40,64}$/.test(pass.entryHead ?? "")) {
      die(`pass ${pass.number} has an invalid entry HEAD`);
    }
    if (!/^[a-f0-9]{40,64}$/.test(pass.implementationSha ?? "")) {
      die(`pass ${pass.number} has an invalid implementation SHA`);
    }
    if (pass.sha !== undefined && pass.sha !== pass.implementationSha) {
      die(`pass ${pass.number} has a conflicting implementation SHA`);
    }
    const expectedEntry =
      index === 0 ? s.baselineSha : s.passes[index - 1].implementationSha;
    if (pass.entryHead !== expectedEntry) {
      die(`pass ${pass.number} entry HEAD does not match the preceding implementation commit`);
    }
    if (pass.implementationSha === pass.entryHead) {
      die(`pass ${pass.number} implementation commit must change paths`);
    }
    const commit = requireCommitObject(
      pass.implementationSha,
      `pass ${pass.number} implementation commit`,
    );
    if (commit.parents.length !== 1 || commit.parents[0] !== pass.entryHead) {
      die(`pass ${pass.number} implementation commit has an unexpected parent`);
    }
    if (
      !Array.isArray(pass.paths) ||
      pass.paths.length === 0 ||
      new Set(pass.paths).size !== pass.paths.length ||
      pass.paths.some((rel) => typeof rel !== "string")
    ) {
      die(`pass ${pass.number} has an invalid path set`);
    }
    const diffPaths = gitList([
      "diff",
      "--name-only",
      "--no-renames",
      "-z",
      pass.entryHead,
      pass.implementationSha,
    ]);
    if (!sameSet(diffPaths, pass.paths)) {
      die(`pass ${pass.number} paths differ from the implementation commit`);
    }
    for (const rel of pass.paths) {
      if (!declared.has(rel)) {
        die(`pass ${pass.number} has a path outside the profile paths: ${rel}`);
      }
      checkPath(rel, s.profile.changeClass, s.profile.lane);
      assertNoSymlinks([rel]);
      const entry = gitTreeEntry(
        pass.implementationSha,
        rel,
        `pass ${pass.number} implementation commit`,
      );
      if (entry && (entry.type !== "blob" || !/^100[0-7]{3}$/.test(entry.mode))) {
        die(`pass ${pass.number} has a non-regular path: ${rel}`);
      }
    }
    const revised = pass.number < s.currentPass;
    if (revised) {
      if (pass.verdict !== "revise") {
        die(`pass ${pass.number} is missing a recorded revise verdict`);
      }
      if (pass.evaluation !== passArtifactName("evaluation", pass.number)) {
        die(`pass ${pass.number} has an invalid evaluation artifact`);
      }
      if (!/^[a-f0-9]{64}$/.test(pass.evaluationSha256 ?? "")) {
        die(`pass ${pass.number} has an invalid evaluation artifact hash`);
      }
    } else if (pass.verdict !== undefined || pass.evaluation !== undefined) {
      die(`pass ${pass.number} has an unexpected recorded verdict`);
    }
  }
  const reviseCount = s.passes.filter((pass) => pass.verdict === "revise").length;
  if (reviseCount !== s.revisionTally) {
    die("pass state revision tally does not match recorded revisions");
  }
  const last = s.passes.at(-1);
  if (completed === s.currentPass) {
    if (!s.implementation || typeof s.implementation !== "object") {
      die("pass state is missing the committed implementation");
    }
    if (!/^[a-f0-9]{40,64}$/.test(s.implementation.sha ?? "")) {
      die("state has an invalid implementation SHA");
    }
    if (s.implementation.sha !== last.implementationSha) {
      die("state implementation SHA differs from the final recorded pass");
    }
    if (
      !Array.isArray(s.implementation.paths) ||
      new Set(s.implementation.paths).size !== s.implementation.paths.length
    ) {
      die("state has an invalid implementation path set");
    }
    const excluded = new Set([PLAN, ticketPath(s.ticketId)]);
    const cumulative = gitList([
      "diff",
      "--name-only",
      "--no-renames",
      "-z",
      s.baselineSha,
      last.implementationSha,
    ]).filter((rel) => !excluded.has(rel));
    if (!sameSet(cumulative, s.implementation.paths)) {
      die("implementation commit paths differ from the recorded implementation");
    }
    for (const rel of s.implementation.paths) {
      if (!declared.has(rel)) {
        die(`implementation has a path outside the profile paths: ${rel}`);
      }
      checkPath(rel, s.profile.changeClass, s.profile.lane);
    }
    const currentHead = headSha();
    if (
      git(["merge-base", "--is-ancestor", last.implementationSha, currentHead])
        .status !== 0
    ) {
      die("HEAD does not descend from the implementation commit");
    }
  } else {
    if (s.implementation !== null && s.implementation !== undefined) {
      die("open pass has stale implementation state");
    }
    const entryHead = last?.implementationSha ?? s.baselineSha;
    if (headSha() !== entryHead) {
      die("HEAD is not the current pass entry HEAD");
    }
  }
}

function validateChain(ctx, entries, { requireHistory = true } = {}) {
  const s = ctx.state;
  const id = s.ticketId;
  validatePassChainState(ctx);
  const snapshotBytes = readTicketSnapshot(ctx);
  const snapshotText = snapshotBytes.toString("utf8");
  const seenCommits = new Set();
  const seenHashes = new Set([s.ticketHash]);
  let previousHash = s.ticketHash;
  let previousTicketText = snapshotText;
  let previousTicketCommit = null;
  for (let index = 0; index < entries.length; index += 1) {
    const entry = entries[index];
    if (!exactKeys(entry, AMENDMENT_KEYS)) {
      die(`ticket amendment entry ${index + 1} has unexpected keys`);
    }
    if (entry.version !== 1) {
      die(`ticket amendment entry ${index + 1} has an unsupported version`);
    }
    if (!Number.isInteger(entry.sequence) || entry.sequence !== index + 1) {
      die(`ticket amendment entry ${index + 1} has an invalid sequence`);
    }
    if (entry.runId !== path.basename(ctx.dir) || entry.ticketId !== id) {
      die(`ticket amendment entry ${index + 1} does not match this run`);
    }
    if (entry.priorHash !== previousHash) {
      die(`ticket amendment chain hash link is invalid at sequence ${index + 1}`);
    }
    if (
      !/^[a-f0-9]{64}$/.test(entry.proposedHash ?? "") ||
      entry.proposedHash === entry.priorHash
    ) {
      die(`ticket amendment entry ${index + 1} has an invalid proposed hash`);
    }
    if (seenHashes.has(entry.proposedHash)) {
      die(`ticket amendment entry ${index + 1} replays a ticket hash`);
    }
    seenHashes.add(entry.proposedHash);
    if (!/^[a-f0-9]{40,64}$/.test(entry.ticketCommit ?? "")) {
      die(`ticket amendment entry ${index + 1} has an invalid ticket commit`);
    }
    if (seenCommits.has(entry.ticketCommit)) {
      die(`ticket amendment entry ${index + 1} replays a ticket commit`);
    }
    seenCommits.add(entry.ticketCommit);
    if (
      !HUMAN_RECORD_RE.test(entry.authorizationRecord ?? "") ||
      !/^[a-f0-9]{64}$/.test(entry.authorizationSha256 ?? "")
    ) {
      die(`ticket amendment entry ${index + 1} has an invalid authorization record reference`);
    }
    const implementation = s.implementation?.sha;
    if (!implementation) {
      die("ticket amendments require a committed implementation");
    }
    const implementationCommit = requireCommitObject(
      implementation,
      "implementation commit",
    );
    const ticketCommit = requireCommitObject(
      entry.ticketCommit,
      `ticket amendment commit ${entry.ticketCommit}`,
    );
    if (ticketCommit.sha === implementation) {
      die("a ticket amendment commit cannot be the implementation commit");
    }
    if (ticketCommit.parents.length !== 1) {
      die(`ticket amendment commit ${ticketCommit.sha} must have exactly one parent`);
    }
    if (git(["merge-base", "--is-ancestor", implementationCommit.sha, ticketCommit.sha]).status !== 0) {
      die(`ticket amendment commit ${ticketCommit.sha} is not a descendant of the implementation commit`);
    }
    if (git(["merge-base", "--is-ancestor", ticketCommit.sha, headSha()]).status !== 0) {
      die(`ticket amendment commit ${ticketCommit.sha} is not on the run branch history`);
    }
    if (
      previousTicketCommit &&
      git(["merge-base", "--is-ancestor", previousTicketCommit, ticketCommit.sha]).status !== 0
    ) {
      die(`ticket amendment commit ${ticketCommit.sha} is out of order; previous commit ${previousTicketCommit} is not its ancestor`);
    }
    const parent = ticketCommit.parents[0];
    const diffNames = gitList([
      "diff",
      "--name-only",
      "--no-renames",
      "-z",
      parent,
      ticketCommit.sha,
    ]);
    const ticketRel = ticketPath(id);
    if (!diffNames.includes(ticketRel)) {
      die(`ticket amendment commit ${ticketCommit.sha} does not change ${ticketRel}`);
    }
    const unrelated = diffNames.filter((rel) => rel !== ticketRel && rel !== PLAN);
    if (unrelated.length > 0) {
      die(`ticket amendment commit ${ticketCommit.sha} contains unrelated changes: ${unrelated.join(", ")}`);
    }
    if (diffNames.includes(PLAN)) {
      const oldPlan = readCommitRegularFile(parent, PLAN, "ledger lifecycle change").bytes.toString("utf8");
      const newPlan = readCommitRegularFile(ticketCommit.sha, PLAN, "ledger lifecycle change").bytes.toString("utf8");
      validateLedgerLifecycleChange(oldPlan, newPlan, id);
    }
    const newTicket = readCommitRegularFile(
      ticketCommit.sha,
      ticketRel,
      "ticket amendment",
    );
    if (sha256(newTicket.bytes) !== entry.proposedHash) {
      die(`ticket amendment commit ${ticketCommit.sha} ticket bytes do not match the proposed hash`);
    }
    const oldTicket = readCommitRegularFile(
      parent,
      ticketRel,
      "ticket amendment parent",
    );
    if (sha256(oldTicket.bytes) !== entry.priorHash) {
      die(`ticket amendment commit ${ticketCommit.sha} parent ticket bytes do not match the prior hash`);
    }
    const authorization = readRunFolderFile(
      ctx,
      entry.authorizationRecord,
      "amendment authorization record",
    );
    if (sha256(authorization.bytes) !== entry.authorizationSha256) {
      die(`amendment authorization record ${entry.authorizationRecord} changed`);
    }
    validateAmendmentAuthorization(authorization.bytes.toString("utf8"), {
      runId: path.basename(ctx.dir),
      ticketId: id,
      priorHash: entry.priorHash,
      proposedHash: entry.proposedHash,
    });
    const newTicketText = newTicket.bytes.toString("utf8");
    assertProtectedBoundaries(previousTicketText, newTicketText);
    previousHash = entry.proposedHash;
    previousTicketText = newTicketText;
    previousTicketCommit = ticketCommit.sha;
  }

  if (s.implementation?.sha) {
    const implementation = requireCommitObject(
      s.implementation.sha,
      "implementation commit",
    );
    const currentHead = headSha();
    if (requireHistory) {
      const history = gitOk([
        "rev-list",
        "--reverse",
        `${implementation.sha}..${currentHead}`,
      ])
        .trim()
        .split("\n")
        .filter(Boolean);
      const byCommit = new Map(
        entries.map((entry, index) => [entry.ticketCommit, { entry, index }]),
      );
      const seenChain = new Set();
      let lastChainIndex = -1;
      for (const commitSha of history) {
        if (byCommit.has(commitSha)) {
          const item = byCommit.get(commitSha);
          if (item.index <= lastChainIndex || item.index !== lastChainIndex + 1) {
            die("ticket amendment commits are out of order on the run branch");
          }
          lastChainIndex = item.index;
          seenChain.add(commitSha);
          continue;
        }
        const commit = requireCommitObject(commitSha, "run branch lifecycle commit");
        if (commit.parents.length !== 1) {
          die(`unexpected lifecycle commit on the run branch: ${commitSha}`);
        }
        const names = gitList([
          "diff",
          "--name-only",
          "--no-renames",
          "-z",
          commit.parents[0],
          commitSha,
        ]);
        if (names.length !== 1 || names[0] !== PLAN) {
          die(`unexpected commit on the run branch: ${commitSha}`);
        }
        const oldPlan = readCommitRegularFile(
          commit.parents[0],
          PLAN,
          "ledger lifecycle commit",
        ).bytes.toString("utf8");
        const newPlan = readCommitRegularFile(
          commitSha,
          PLAN,
          "ledger lifecycle commit",
        ).bytes.toString("utf8");
        validateLedgerLifecycleChange(oldPlan, newPlan, id);
      }
      if (seenChain.size !== entries.length) {
        die("ticket amendment chain commits are not all on the run branch history");
      }
    }
  } else if (entries.length > 0) {
    die("ticket amendments require a committed implementation");
  }
  return {
    entries,
    activeHash: previousHash,
    activeText: previousTicketText,
  };
}

function verifyImplementationPathsMatch(state) {
  const head = headSha();
  for (const rel of state.implementation.paths) {
    const implementationEntry = gitTreeEntry(
      state.implementation.sha,
      rel,
      "implementation commit",
    );
    if (
      !implementationEntry ||
      implementationEntry.type !== "blob" ||
      !/^100[0-7]{3}$/.test(implementationEntry.mode)
    ) {
      die(`implementation drift: ${rel} is not a regular file in the implementation commit`);
    }
    const headEntry = gitTreeEntry(head, rel, "current HEAD");
    if (
      !headEntry ||
      headEntry.type !== "blob" ||
      headEntry.mode !== implementationEntry.mode ||
      headEntry.oid !== implementationEntry.oid
    ) {
      die(`implementation drift: ${rel} differs from the implementation commit`);
    }
    assertNoSymlinks([rel]);
    const abs = path.join(ROOT, rel);
    const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
    if (!stat || !stat.isFile() || stat.isSymbolicLink()) {
      die(`implementation drift: ${rel} is missing or not a regular file`);
    }
    const blob = git(["cat-file", "blob", implementationEntry.oid], {
      encoding: null,
    });
    if (blob.status !== 0 || !Buffer.isBuffer(blob.stdout)) {
      die(`implementation drift: cannot read ${rel} from the implementation commit`);
    }
    if (!fs.readFileSync(abs).equals(blob.stdout)) {
      die(`implementation drift: ${rel} bytes differ from the implementation commit`);
    }
    const expectedExecutable =
      (Number.parseInt(implementationEntry.mode, 8) & 0o111) !== 0;
    if (((stat.mode & 0o111) !== 0) !== expectedExecutable) {
      die(`implementation drift: ${rel} mode differs from the implementation commit`);
    }
  }
}

// ---------- repository state ----------

const isProtectedContent = (rel) =>
  rel.split("/").some((s) => s.startsWith(".env"));

// Hashes HEAD, branch, index state and all non-ignored repository content. Protected files
// contribute metadata only and are never read.
function fingerprint({ omitPaths = [], fileOverrides = new Map() } = {}) {
  const hash = crypto.createHash("sha256");
  const add = (...parts) => hash.update(`${parts.join("\0")}\n`);
  const omitted = new Set([...omitPaths, ...fileOverrides.keys()]);
  add("head", headSha());
  add("branch", branchName());
  add("staged", gitOk(["diff", "--cached", "--raw", "--no-renames", "-z"]));
  const status = gitOk([
    "status",
    "--porcelain=v1",
    "-z",
    "--untracked-files=all",
  ])
    .split("\0")
    .filter(Boolean)
    .filter((entry) => !omitted.has(entry.slice(3)))
    .join("\0");
  add("status", status);
  const files = [
    ...new Set(
      gitList(["ls-files", "-z", "--cached", "--others", "--exclude-standard"]),
    ),
  ].sort();
  for (const rel of files) {
    if (rel.startsWith("harness/runs/")) {
      continue;
    }
    if (fileOverrides.has(rel)) {
      const file = fileOverrides.get(rel);
      add("file", rel, file.executable ? "x" : "-", sha256(file.bytes));
      continue;
    }
    if (omitted.has(rel)) {
      continue;
    }
    const abs = path.join(ROOT, rel);
    const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
    if (!stat) {
      add("missing", rel);
    } else if (isProtectedContent(rel)) {
      add("protected", rel, stat.size, stat.mtimeMs);
    } else if (stat.isSymbolicLink()) {
      add("link", rel, fs.readlinkSync(abs));
    } else if (stat.isFile()) {
      add(
        "file",
        rel,
        stat.mode & 0o111 ? "x" : "-",
        sha256(fs.readFileSync(abs)),
      );
    } else {
      add("other", rel);
    }
  }
  return hash.digest("hex");
}

// Cumulative baseline-to-working-tree deliverables (both rename sides, deletions, untracked),
// excluding the tool-managed plan.
function changedPaths(baseline, ticketId = null) {
  const excluded = new Set([PLAN]);
  if (ticketId) {
    excluded.add(ticketPath(ticketId));
  }
  const tracked = gitList([
    "diff",
    "--name-only",
    "--no-renames",
    "-z",
    baseline,
  ]);
  const untracked = gitList([
    "ls-files",
    "-z",
    "--others",
    "--exclude-standard",
  ]);
  const all = [...new Set([...tracked, ...untracked])]
    .filter((p) => !excluded.has(p))
    .sort();
  for (const rel of all) {
    if (/[\u0000-\u001f]/.test(rel)) {
      die(
        `unsupported control characters in changed path: ${JSON.stringify(rel)}`,
      );
    }
  }
  return all;
}

function verifyChanged(state, changed) {
  if (changed.length === 0) {
    die("no implementation changes found; nothing to check or commit");
  }
  const declared = new Set(state.profile.paths);
  const spill = changed.filter((p) => !declared.has(p));
  if (spill.length > 0) {
    die(`changes outside the profile paths: ${spill.join(", ")}`);
  }
  changed.forEach((p) =>
    checkPath(p, state.profile.changeClass, state.profile.lane),
  );
  assertNoSymlinks(changed);
  const modes = gitOk(["ls-files", "-s", "-z", "--", ...changed])
    .split("\0")
    .filter(Boolean);
  if (modes.some((m) => m.startsWith("120000"))) {
    die("symlink deliverables are not allowed");
  }
  gateScope([...changed, PLAN]);
}

function isLearningPath(rel) {
  return rel === "learnings" || rel.startsWith("learnings/");
}

function readLearningTopics(paths) {
  const topics = [];
  for (const rel of paths) {
    if (!LEARNING_TOPIC_RE.test(rel)) {
      die(`invalid learning closeout path: ${rel}`);
    }
    assertNoSymlinks([rel]);
    const abs = path.join(ROOT, rel);
    const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
    if (!stat?.isFile() || stat.isSymbolicLink()) {
      die(`learning closeout topic must be a regular file: ${rel}`);
    }
    topics.push({ path: rel, bytes: fs.readFileSync(abs) });
  }
  return topics.sort((a, b) => a.path.localeCompare(b.path));
}

function verifyCommittedChanges(state, changed) {
  const learningPaths = changed.filter(isLearningPath);
  const ticketRel = ticketPath(state.ticketId);
  const otherPaths = changed.filter(
    (rel) => !isLearningPath(rel) && rel !== ticketRel,
  );
  if (!sameSet(otherPaths, state.implementation.paths)) {
    die("implementation drift: changed paths differ from the committed implementation");
  }
  verifyImplementationPathsMatch(state);
  if (learningPaths.length > 0 && state.lane !== "full") {
    die("learning closeout topics are supported only in committed full-lane runs");
  }
  const topics = readLearningTopics(learningPaths);
  if (topics.length !== learningPaths.length) {
    die("invalid learning closeout path set");
  }
  return topics;
}

function topicEvidence(topics) {
  return topics.map(({ path: rel, bytes }) => ({
    path: rel,
    sha256: sha256(bytes),
    bytesBase64: bytes.toString("base64"),
  }));
}

function sameTopicBytes(left, right) {
  return (
    left.length === right.length &&
    left.every(
      (topic, index) =>
        topic.path === right[index].path &&
        topic.bytes.equals(right[index].bytes),
    )
  );
}

function implementationFingerprintForTopics(state, topics) {
  const omitPaths = [];
  const fileOverrides = new Map();
  for (const topic of topics) {
    const tree = git(["ls-tree", "-z", state.implementation.sha, "--", topic.path]);
    if (tree.status !== 0) {
      die(`cannot inspect implementation topic baseline: ${topic.path}`);
    }
    if (tree.stdout === "") {
      omitPaths.push(topic.path);
      continue;
    }
    const entry = tree.stdout.replace(/\0$/, "");
    const match = /^([0-7]{6}) blob ([a-f0-9]+)\t(.+)$/.exec(entry);
    if (!match || match[3] !== topic.path || match[1] === "120000") {
      die(`implementation baseline topic is not a regular file: ${topic.path}`);
    }
    const blob = git(["cat-file", "blob", match[2]], { encoding: null });
    if (blob.status !== 0 || !Buffer.isBuffer(blob.stdout)) {
      die(`cannot read implementation topic baseline: ${topic.path}`);
    }
    fileOverrides.set(topic.path, {
      bytes: blob.stdout,
      executable: (Number.parseInt(match[1], 8) & 0o111) !== 0,
    });
  }
  return fingerprint({ omitPaths, fileOverrides });
}

function persistTopicEvidence(ctx, dir, s, topics) {
  if (s.status !== "committed" || s.lane !== "full") {
    return null;
  }
  const evidence = {
    version: 1,
    ticket: s.ticketId,
    implementationSha: s.implementation.sha,
    topics: topicEvidence(topics),
  };
  const bytes = Buffer.from(`${JSON.stringify(evidence, null, 2)}\n`);
  const rel = `${path.relative(ctx.dir, dir)}/learning-topics.json`;
  fs.writeFileSync(path.join(ctx.dir, rel), bytes);
  return { path: rel, sha256: sha256(bytes), topics: evidence.topics };
}

function checkedTopics(ctx, s) {
  const record = s.check?.learningTopics;
  if (!record) {
    return [];
  }
  if (
    typeof record.path !== "string" ||
    !/^check-[1-9][0-9]*\/learning-topics\.json$/.test(record.path) ||
    !/^[a-f0-9]{64}$/.test(record.sha256)
  ) {
    die("checked learning topic evidence record is invalid");
  }
  const abs = path.join(ctx.dir, record.path);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (
    !stat?.isFile() ||
    stat.isSymbolicLink() ||
    fs.realpathSync(abs) !== abs ||
    path.dirname(fs.realpathSync(abs)) !==
      path.join(ctx.dir, path.dirname(record.path))
  ) {
    die("checked learning topic evidence is missing or unsafe");
  }
  const bytes = fs.readFileSync(abs);
  if (sha256(bytes) !== record.sha256) {
    die("checked learning topic evidence changed");
  }
  let evidence;
  try {
    evidence = JSON.parse(bytes.toString("utf8"));
  } catch {
    die("checked learning topic evidence is invalid JSON");
  }
  if (
    evidence.version !== 1 ||
    evidence.ticket !== s.ticketId ||
    evidence.implementationSha !== s.implementation.sha ||
    !Array.isArray(evidence.topics) ||
    !Array.isArray(record.topics) ||
    JSON.stringify(evidence.topics) !== JSON.stringify(record.topics)
  ) {
    die("checked learning topic evidence does not match the implementation");
  }
  const topics = evidence.topics.map((topic) => {
    if (
      typeof topic.path !== "string" ||
      !LEARNING_TOPIC_RE.test(topic.path) ||
      typeof topic.bytesBase64 !== "string" ||
      !/^[a-f0-9]{64}$/.test(topic.sha256)
    ) {
      die("checked learning topic evidence has an invalid topic record");
    }
    const content = Buffer.from(topic.bytesBase64, "base64");
    if (
      content.toString("base64") !== topic.bytesBase64 ||
      sha256(content) !== topic.sha256
    ) {
      die(`checked learning topic bytes are invalid: ${topic.path}`);
    }
    return { path: topic.path, bytes: content };
  });
  return topics.sort((a, b) => a.path.localeCompare(b.path));
}

function verifyLedgerBinding(ctx) {
  const s = ctx.state;
  const worktreePlan = readRegular(PLAN);
  const head = headSha();
  const planCommits = gitOk([
    "log",
    "--format=%H",
    `${s.baselineSha}..${head}`,
    "--",
    PLAN,
  ]).trim();
  if (planCommits === "") {
    if (sha256(worktreePlan) !== s.planExpectedHash) {
      die("harness/plan.md differs from the tool lifecycle change");
    }
    return;
  }
  const headPlan = readCommitRegularFile(head, PLAN, "current HEAD ledger").bytes;
  if (sha256(worktreePlan) !== sha256(headPlan)) {
    die("harness/plan.md differs from the tool lifecycle change");
  }
}

function verifyBinding(ctx) {
  const state = ctx.state;
  const id = state.ticketId;
  if (branchName() !== id) {
    die(`on branch ${branchName()}, expected ${id}`);
  }
  const target = git([
    "rev-parse",
    "--verify",
    "-q",
    `refs/heads/${state.targetBranch}`,
  ]);
  if (target.status !== 0 || target.stdout.trim() !== state.baselineSha) {
    die(
      `target branch ${state.targetBranch} is missing or advanced since the recorded baseline`,
    );
  }
  if (fs.existsSync(path.join(ROOT, ticketPath(id, true)))) {
    die("the done ticket path already exists");
  }
  const entries = readAmendmentEntries(ctx);
  const chain = validateChain(ctx, entries, { requireHistory: true });
  const ticket = readRegular(ticketPath(id));
  if (sha256(ticket) !== chain.activeHash) {
    die("ticket specification changed since start or recorded amendment");
  }
  const loaded = loadProfile(ticket.toString("utf8"));
  if (!loaded || canonicalJson(loaded.profile) !== canonicalJson(state.profile)) {
    die("execution profile changed since start");
  }
  verifyLedgerBinding(ctx);
  if (gitList(["diff", "--cached", "--name-only", "-z"]).length > 0) {
    die("staged changes are present");
  }
  return chain;
}

// ---------- route ----------

function route(id) {
  validId(id);
  const loaded = loadProfile(readRegular(ticketPath(id)).toString("utf8"));
  if (!loaded) {
    console.log(
      "lane: full\nmode: manual\nprofile: absent (legacy full workflow)",
    );
    return;
  }
  console.log(`lane: ${loaded.profile.lane}\nmode: automated\nprofile: valid`);
}

// ---------- start ----------

function start(id, ...rest) {
  validId(id);
  const metadata = parseMetadataOptions(rest, 0);
  const startRecord = metadata ? tokenUsageRecordFor(id, metadata) : null;
  assertNoSymlinks(["harness/runs", PLAN, ticketPath(id)]);
  const openTicket = readRegular(ticketPath(id)).toString("utf8");
  if (!loadProfile(openTicket)) {
    die(`${id} has no execution profile; use the manual full workflow`);
  }
  const target = branchName();
  if (target === "HEAD" || target === id) {
    die(`cannot start from branch ${target}`);
  }
  if (git(["rev-parse", "--verify", "-q", `refs/heads/${id}`]).status === 0) {
    die(
      `branch ${id} already exists; ticket branches and runs are never reused`,
    );
  }
  if (fs.existsSync(path.join(ROOT, ticketPath(id, true)))) {
    die(`${ticketPath(id, true)} already exists`);
  }
  fs.mkdirSync(path.join(ROOT, "harness", "runs"), { recursive: true });
  if (run("git", ["check-ignore", "-q", "harness/runs/probe"]).status !== 0) {
    die("harness/runs must be git-ignored");
  }

  const first = preflight(target);
  if (!first.ok) {
    die(`preflight failed on ${target}: ${first.text}`);
  }
  const ticketBytes = readRegular(ticketPath(id));
  const text = ticketBytes.toString("utf8");
  const { profile, raw } = loadProfile(text);
  const title = ticketTitle(text, id);
  const planBase = readRegular(PLAN).toString("utf8");
  requireRow(planBase, id, title, "to-do");
  assertNoSymlinks(profile.paths);
  assertExactProfileCase(profile.paths);
  const pendingGateExtensions = extractGateExtensions(text);
  if (pendingGateExtensions !== null) {
    validateGateExtensions(pendingGateExtensions, profile);
    requirePendingGateExtensions(pendingGateExtensions);
  }
  gateScope([
    ...profile.paths.filter((p) => !pendingGateExtensions?.includes(p)),
    PLAN,
    ticketPath(id),
    ticketPath(id, true),
  ]);
  const baselineSha = headSha();
  const formattedPlanBase = formatViaPrettier(PLAN, planBase);
  if (!onlyRowDiffers(planBase, formattedPlanBase, id)) {
    die(
      `plan is not Prettier-stable outside the ${id} row at ${changedPlanLocations(planBase, formattedPlanBase, id).join(", ")}; run make format-markdown FILES="${PLAN}" and retry, or use the manual full lane`,
    );
  }

  gitOk(["switch", "-c", id]);
  const second = preflight(id);
  if (!second.ok) {
    die(
      `second preflight failed on new branch ${id} (branch left in place): ${second.text}`,
    );
  }

  const stamp = now().replace(/[-:]/g, "").replace("T", "-").slice(0, 13);
  let dir;
  for (let n = 1; !dir; n += 1) {
    const candidate = path.join(
      ROOT,
      "harness",
      "runs",
      `${id}-${stamp}${n > 1 ? `-${n}` : ""}`,
    );
    try {
      fs.mkdirSync(candidate);
      dir = candidate;
    } catch (error) {
      if (error.code !== "EEXIST") {
        throw error;
      }
    }
  }
  const planExpected = rewriteRow(planBase, id, [[1, "in-progress"]]);
  const ctx = {
    dir,
    rel: path.relative(ROOT, dir),
    state: {
      version: 1,
      ticketId: id,
      lane: profile.lane,
      status: "starting",
      stage: "start",
      startedAt: first.startedAt,
      targetBranch: target,
      baselineSha,
      ticketHash: sha256(ticketBytes),
      profileHash: sha256(raw),
      planBaseHash: sha256(planBase),
      planExpectedHash: sha256(planExpected),
      profile,
      ...(pendingGateExtensions === null ? {} : { pendingGateExtensions }),
      counts: { checkAttempts: 0, checkPasses: 0 },
      check: null,
      currentPass: 1,
      revisionTally: 0,
      passes: [],
      implementation: null,
      failure: null,
    },
  };
  fs.writeFileSync(path.join(dir, "ticket.snapshot.md"), ticketBytes);
  fs.writeFileSync(path.join(dir, "profile.json"), raw);
  fs.writeFileSync(path.join(dir, "plan.base.md"), planBase);
  fs.writeFileSync(path.join(dir, "plan.expected.md"), planExpected);
  fs.writeFileSync(
    path.join(dir, "run.log"),
    `# Run log ${id}\n\nLane: ${profile.lane}\n\n`,
  );
  for (const [n, p] of [first, second].entries()) {
    logAt(dir, p.startedAt, `preflight ${n + 1} started: ${p.command}`);
    logAt(
      dir,
      p.endedAt,
      `preflight ${n + 1} completed: ${p.ok ? "OK" : "FAILED"}`,
    );
  }
  save(ctx);
  guard(ctx, "start", () => {
    log(
      ctx,
      `lane ${profile.lane}; branch ${id} created from ${target} at ${baselineSha}`,
    );
    if (profile.lane === "lightweight") {
      log(
        ctx,
        "lightweight lane: no independent evaluation required; agent-asserted eligibility and acceptance review",
      );
    }
    if (pendingGateExtensions !== null) {
      log(
        ctx,
        `pending ticket-assigned gate extensions: ${pendingGateExtensions.join(", ")}`,
      );
    }
    fs.writeFileSync(path.join(ROOT, PLAN), planExpected);
    const active = javaGate("preflight.java", [
      "--active-ticket",
      id,
      "--expected-branch",
      id,
    ]);
    if (!active.ok) {
      die(
        `active-ticket preflight rejected the lifecycle change: ${active.text}`,
      );
    }
    ctx.state.status = "active";
    ctx.state.stage = "started";
    save(ctx);
    log(ctx, "ticket status set to in-progress; run active");
    if (startRecord) {
      writeRunJsonRecord(ctx.dir, TOKEN_USAGE_START_RECORD, startRecord);
    }
  });
  console.log(
    `OK: started ${id} (lane ${profile.lane}) on branch ${id}\nrun: ${ctx.rel}`,
  );
}

// ---------- check ----------

function resolveCommand(cwd, argv) {
  const command = argv[0].includes("/")
    ? path.resolve(ROOT, cwd, argv[0])
    : argv[0];
  return [command, ...argv.slice(1)];
}

function execLogged(ctx, dir, index, item) {
  assertNoSymlinks([item.cwd]);
  const workingDirectory = path.resolve(ROOT, item.cwd);
  if (
    (workingDirectory !== ROOT &&
      !workingDirectory.startsWith(`${ROOT}${path.sep}`)) ||
    !fs.lstatSync(workingDirectory, { throwIfNoEntry: false })?.isDirectory()
  ) {
    die(
      `check working directory is missing or outside the repository: ${item.cwd}`,
    );
  }
  const [command, ...args] = resolveCommand(item.cwd, item.argv);
  const result = run(command, args, { cwd: path.join(ROOT, item.cwd) });
  const file = path.join(
    dir,
    `${String(index).padStart(2, "0")}-${item.name}.log`,
  );
  fs.writeFileSync(
    file,
    [
      `cwd: ${item.cwd}`,
      `command: ${JSON.stringify(item.argv)}`,
      `exit: ${result.status}`,
      `signal: ${result.signal ?? ""}`,
      `error: ${result.error ? result.error.message : ""}`,
      "--- stdout ---",
      result.stdout,
      "--- stderr ---",
      result.stderr,
      "",
    ].join("\n"),
  );
  const ok = !result.error && result.status === 0;
  log(
    ctx,
    `check command ${item.name}: ${ok ? "exit 0" : `FAILED (exit ${result.status ?? result.error?.code})`}`,
  );
  if (!ok) {
    die(
      `${item.name} failed (exit ${result.status ?? result.error?.code}); log: ${path.relative(ROOT, file)}`,
    );
  }
}

function check(runArg) {
  const ctx = loadRun(runArg);
  const s = ctx.state;
  guard(ctx, "check", () => {
    if (!["active", "checked", "committed"].includes(s.status)) {
      die(`cannot check a run in status ${s.status}`);
    }
    const committed = s.status === "committed";
    s.check = null;
    if (s.status === "checked") {
      s.status = "active";
    }
    s.stage = "check";
    s.counts.checkAttempts += 1;
    save(ctx);
    const binding = verifyBinding(ctx);
    verifyGateExtensions(s);
    const changed = changedPaths(s.baselineSha, s.ticketId);
    const entryHead = committed
      ? s.passes.at(-1).entryHead
      : currentPassEntryHead(s);
    const passChanged = committed
      ? s.passes.at(-1).paths
      : changedPaths(entryHead, s.ticketId);
    let topics = [];
    if (committed) {
      topics = verifyCommittedChanges(s, changed);
      const currentImplementationFingerprint =
        implementationFingerprintForTopics(s, topics);
      if (currentImplementationFingerprint !== s.implementation.fingerprint) {
        die("implementation drift: repository inputs differ from the committed implementation");
      }
    } else {
      const pendingTopics = changed.filter(
        (rel) => LEARNING_TOPIC_RE.test(rel),
      );
      if (pendingTopics.length > 0) {
        die(
          `learning topics are closeout-only and cannot be checked before the implementation commit: ${pendingTopics.join(", ")}`,
        );
      }
      verifyChanged(s, changed);
      if (!sameSet(passChanged, changed)) {
        verifyChanged(s, passChanged);
      }
    }
    let attempt = 1;
    let dir;
    while (!dir) {
      const candidate = path.join(ctx.dir, `check-${attempt}`);
      try {
        fs.mkdirSync(candidate);
        dir = candidate;
      } catch (error) {
        if (error.code !== "EEXIST") {
          throw error;
        }
        attempt += 1;
      }
    }
    log(ctx, `check attempt ${attempt} started`);

    const markdown = changed.filter(
      (p) => p.endsWith(".md") && fs.existsSync(path.join(ROOT, p)),
    );
    let index = 0;
    if (markdown.length > 0 && !committed) {
      index += 1;
      execLogged(ctx, dir, index, {
        name: "format-markdown",
        cwd: ".",
        argv: [PRETTIER, "--write", ...markdown],
      });
    }
    const before = fingerprint();

    const nonMarkdown = changed.filter((p) => !p.endsWith(".md"));
    const commands = [];
    s.profile.checks.forEach((c, i) =>
      commands.push({ name: `profile-${i + 1}`, cwd: c.cwd, argv: c.argv }),
    );
    if (nonMarkdown.some((p) => p.startsWith("backend/"))) {
      commands.push(
        {
          name: "backend-checkstyle",
          cwd: "backend",
          argv: ["./gradlew", "checkstyleMain"],
        },
        {
          name: "backend-test",
          cwd: "backend",
          argv: ["./gradlew", "cleanTest", "test"],
        },
      );
    }
    if (nonMarkdown.some((p) => p.startsWith("frontend/"))) {
      commands.push(
        {
          name: "frontend-typecheck",
          cwd: "frontend",
          argv: ["npm", "run", "typecheck"],
        },
        { name: "frontend-test", cwd: "frontend", argv: ["npm", "test"] },
        {
          name: "frontend-build",
          cwd: "frontend",
          argv: ["npm", "run", "build"],
        },
      );
    }
    if (markdown.length > 0 && committed) {
      commands.push({
        name: "format-markdown-check",
        cwd: ".",
        argv: [PRETTIER, "--check", ...markdown],
      });
    }
    commands.push(
      { name: "git-diff-check", cwd: ".", argv: ["git", "diff", "--check"] },
      {
        name: "git-diff-cached-check",
        cwd: ".",
        argv: ["git", "diff", "--cached", "--check"],
      },
      {
        name: "git-diff-baseline-check",
        cwd: ".",
        argv: ["git", "diff", "--check", s.baselineSha],
      },
    );
    for (const item of commands) {
      index += 1;
      execLogged(ctx, dir, index, item);
    }

    const after = changedPaths(s.baselineSha, s.ticketId);
    const afterPass = committed
      ? passChanged
      : changedPaths(entryHead, s.ticketId);
    const afterTopics = committed ? verifyCommittedChanges(s, after) : [];
    if (
      !sameSet(after, changed) ||
      !sameSet(afterPass, passChanged) ||
      !sameTopicBytes(topics, afterTopics) ||
      fingerprint() !== before ||
      (committed &&
        implementationFingerprintForTopics(s, topics) !==
          s.implementation.fingerprint)
    ) {
      die("check commands modified repository inputs; evidence rejected");
    }
    const learningTopics = persistTopicEvidence(ctx, dir, s, topics);
    s.check = {
      ok: true,
      attempt,
      fingerprint: before,
      repositoryFingerprint: committed
        ? implementationFingerprintForTopics(s, topics)
        : before,
      ticketHash: binding.activeHash,
      implementationSha: committed ? s.implementation.sha : null,
      learningTopics,
      head: headSha(),
      at: now(),
      logDir: path.relative(ROOT, dir),
      changed,
      passChanged,
      passNumber: s.currentPass,
      entryHead,
    };
    if (!committed) {
      s.status = "checked";
    }
    s.stage = committed ? "committed" : "checked";
    s.counts.checkPasses += 1;
    s.failure = null;
    save(ctx);
    log(ctx, `check attempt ${attempt} passed (${index} commands)`);
    console.log(
      `PASS: check ${attempt}: ${index} commands; evidence: ${s.check.logDir}`,
    );
  });
}

// ---------- check-topics ----------

function checkTopics(runArg) {
  const ctx = loadRun(runArg);
  const s = ctx.state;
  guard(ctx, "check-topics", () => {
    if (s.lane !== "full") {
      die("check-topics applies only to tool-managed full-lane runs");
    }
    if (s.status !== "committed") {
      die(`check-topics requires status committed; status is ${s.status}`);
    }
    if (!s.implementation?.sha) {
      die("check-topics requires a committed implementation");
    }
    const amendmentEntries = readAmendmentEntries(ctx);
    if (amendmentEntries.length > 0) {
      die(
        "check-topics does not apply after a registered ticket amendment; run check",
      );
    }
    const priorCheck = s.check;
    if (!priorCheck?.ok) {
      die(
        "check-topics requires a previous successful committed check; run check",
      );
    }
    checkedTopics(ctx, { ...s, check: priorCheck });
    s.stage = "check-topics";
    const binding = verifyBinding(ctx);
    const activeHash = binding.activeHash;
    const approvalPath = path.join(ctx.dir, "approval.json");
    const approvalStat = fs.lstatSync(approvalPath, {
      throwIfNoEntry: false,
    });
    if (!approvalStat?.isFile() || approvalStat.isSymbolicLink()) {
      die("check-topics requires a regular approval.json in the run folder");
    }
    let approval;
    try {
      approval = JSON.parse(fs.readFileSync(approvalPath, "utf8"));
    } catch {
      die("approval.json is not valid JSON");
    }
    if (!validateApprovalObject(s, approval, activeHash)) {
      die(approvalExpectation(s, activeHash, approval));
    }
    s.check = null;
    s.counts.checkAttempts += 1;
    save(ctx);
    verifyGateExtensions(s);
    if (priorCheck.ticketHash !== activeHash) {
      die(
        "previous successful check is not bound to the active ticket hash; run check",
      );
    }
    if (priorCheck.implementationSha !== s.implementation.sha) {
      die(
        "previous successful check is not bound to the implementation commit; run check",
      );
    }
    if (priorCheck.head !== headSha()) {
      die(
        "previous successful check is not bound to the current HEAD; run check",
      );
    }
    if (priorCheck.repositoryFingerprint !== s.implementation.fingerprint) {
      die(
        "previous successful check is not bound to the implementation inputs; run check",
      );
    }
    const changed = changedPaths(s.baselineSha, s.ticketId);
    const topics = verifyCommittedChanges(s, changed);
    if (topics.length === 0) {
      die("check-topics requires learning closeout topics; run check");
    }
    const repositoryFingerprint = implementationFingerprintForTopics(s, topics);
    if (repositoryFingerprint !== s.implementation.fingerprint) {
      die(
        "implementation drift: repository inputs differ from the committed implementation",
      );
    }
    const before = fingerprint();
    for (const topic of topics) {
      const formatted = Buffer.from(
        formatViaPrettier(topic.path, topic.bytes.toString("utf8")),
      );
      if (!formatted.equals(topic.bytes)) {
        die(`learning closeout topic is not formatted: ${topic.path}`);
      }
    }
    if (fingerprint() !== before) {
      die("check-topics formatting changed repository inputs");
    }
    let attempt = 1;
    let dir;
    while (!dir) {
      const candidate = path.join(ctx.dir, `check-${attempt}`);
      try {
        fs.mkdirSync(candidate);
        dir = candidate;
      } catch (error) {
        if (error.code !== "EEXIST") {
          throw error;
        }
        attempt += 1;
      }
    }
    const learningTopics = persistTopicEvidence(ctx, dir, s, topics);
    if (!learningTopics) {
      die("cannot record learning topic check evidence");
    }
    s.check = {
      ok: true,
      attempt,
      fingerprint: before,
      repositoryFingerprint,
      ticketHash: activeHash,
      implementationSha: s.implementation.sha,
      learningTopics,
      head: headSha(),
      at: now(),
      logDir: path.relative(ROOT, dir),
      changed,
      topicOnly: true,
    };
    s.stage = "committed";
    s.counts.checkPasses += 1;
    s.failure = null;
    save(ctx);
    log(
      ctx,
      `check-topics attempt ${attempt} passed (${topics.length} topics; no commands): ${topics
        .map((topic) => topic.path)
        .join(", ")}`,
    );
    console.log(
      `PASS: check-topics: ${topics.length} topics; evidence: ${path.relative(
        ROOT,
        dir,
      )}`,
    );
  });
}

// ---------- commit ----------

function withTrailer(message) {
  const body = message.replace(/\s+$/, "");
  if (body.endsWith(`\n${TRAILER}`)) {
    const paragraphs = body.split(/\n[ \t]*\n/);
    if (
      paragraphs.length > 1 &&
      paragraphs
        .at(-1)
        .split("\n")
        .every((line) => /^[\w-]+:[ \t]/.test(line))
    ) {
      return `${body}\n`;
    }
    return `${body.slice(0, -TRAILER.length).trimEnd()}\n\n${TRAILER}\n`;
  }
  return `${body}\n\n${TRAILER}\n`;
}

function requireMessage(message) {
  if (!message || message.trim() === "" || message.includes("\0")) {
    die("commit message is required");
  }
}

function commitStaged(message) {
  requireMessage(message);
  if (git(["rev-parse", "-q", "--verify", "MERGE_HEAD"]).status === 0) {
    die("merge in progress; use the merge procedure");
  }
  if (
    gitList(["diff", "--cached", "--name-only", "--no-renames", "-z"])
      .length === 0
  ) {
    die("no staged changes to commit");
  }
  const parent = headSha();
  const tree = gitOk(["write-tree"]).trim();
  const expectedMessage = withTrailer(message);
  const result = git(["commit", "-F", "-", "--cleanup=verbatim"], {
    input: expectedMessage,
  });
  if (result.error || result.status !== 0) {
    die(
      `git commit failed: ${(result.stderr || result.stdout || String(result.error)).trim()}`,
    );
  }
  const sha = headSha();
  const parents = gitOk(["rev-list", "--parents", "-n", "1", sha])
    .trim()
    .split(" ");
  if (
    parents.length !== 2 ||
    parents[1] !== parent ||
    gitOk(["rev-parse", `${sha}^{tree}`]).trim() !== tree ||
    gitOk(["log", "-1", "--format=%B", sha]).trimEnd() !==
      expectedMessage.trimEnd()
  ) {
    die(
      `commit ${sha} failed verification; preserve it and obtain disposition`,
    );
  }
  console.log(`OK: committed ${sha}`);
}

function commit(runArg, message) {
  requireMessage(message);
  const ctx = loadRun(runArg);
  const s = ctx.state;
  guard(ctx, "commit", () => {
    if (s.status !== "checked") {
      die(
        s.status === "committed"
          ? "implementation is already committed (nothing to commit)"
          : `commit requires a successfully checked run; status is ${s.status}`,
      );
    }
    s.stage = "commit-verify";
    const binding = verifyBinding(ctx);
    verifyGateExtensions(s);
    if (
      !s.check?.ok ||
      s.check.ticketHash !== binding.activeHash ||
      fingerprint() !== s.check.fingerprint
    ) {
      die(
        "repository inputs changed since the last successful check; run check again",
      );
    }
    const passNumber = s.currentPass;
    const entryHead = currentPassEntryHead(s);
    const changed = changedPaths(s.baselineSha, s.ticketId);
    const passChanged = changedPaths(entryHead, s.ticketId);
    if (
      s.check.passNumber !== passNumber ||
      s.check.entryHead !== entryHead
    ) {
      die("successful check is not bound to the current pass; run check again");
    }
    const pendingTopics = [
      ...new Set([...changed, ...passChanged]),
    ].filter((rel) => LEARNING_TOPIC_RE.test(rel));
    if (pendingTopics.length > 0) {
      die(
        `learning topics are closeout-only and cannot be committed as implementation: ${pendingTopics.join(", ")}`,
      );
    }
    if (
      !sameSet(changed, s.check.changed) ||
      !sameSet(passChanged, s.check.passChanged)
    ) {
      die("changed paths differ from the checked set");
    }
    verifyChanged(s, changed);
    if (!sameSet(passChanged, changed)) {
      verifyChanged(s, passChanged);
    }
    const manifestName = passArtifactName("changed-paths", passNumber);
    const manifestPath = path.join(ctx.dir, manifestName);
    if (fs.lstatSync(manifestPath, { throwIfNoEntry: false })) {
      die(`${manifestName} already exists`);
    }
    s.stage = "commit";
    save(ctx);
    const messageFile = path.join(ctx.dir, "commit-message.txt");
    fs.writeFileSync(messageFile, withTrailer(message));
    log(ctx, `staging ${passChanged.length} implementation paths`);
    gitOk(["add", "-A", "--", ...passChanged]);
    const staged = gitList([
      "diff",
      "--cached",
      "--name-only",
      "--no-renames",
      "-z",
    ]);
    if (!sameSet(staged, passChanged)) {
      die(
        `staged set differs from the implementation set (left as-is): ${staged.join(", ")}`,
      );
    }
    const checkedTree = gitOk(["write-tree"]).trim();
    gitOk(["commit", "-F", messageFile, "--cleanup=verbatim"]);
    const sha = headSha();
    if (gitOk(["rev-parse", `${sha}^{tree}`]).trim() !== checkedTree) {
      die(
        `commit ${sha} changed the checked tree; preserve the commit and obtain manual disposition`,
      );
    }
    const parents = gitOk(["rev-list", "--parents", "-n", "1", sha])
      .trim()
      .split(" ");
    const committedPaths = gitList([
      "diff",
      "--name-only",
      "--no-renames",
      "-z",
      entryHead,
      sha,
    ]);
    const committedCumulative = gitList([
      "diff",
      "--name-only",
      "--no-renames",
      "-z",
      s.baselineSha,
      sha,
    ]).filter((rel) => rel !== PLAN && rel !== ticketPath(s.ticketId));
    if (
      parents.length !== 2 ||
      parents[1] !== entryHead ||
      !sameSet(committedPaths, passChanged) ||
      !sameSet(committedCumulative, changed)
    ) {
      die(`commit ${sha} has an unexpected parent or path set`);
    }
    for (const rel of passChanged) {
      const present = fs.existsSync(path.join(ROOT, rel));
      const blob = git(["rev-parse", `${sha}:${rel}`]);
      const matches = present
        ? blob.status === 0 &&
          blob.stdout.trim() === gitOk(["hash-object", "--", rel]).trim()
        : blob.status !== 0;
      if (!matches) {
        die(`committed content for ${rel} does not match the checked bytes`);
      }
    }
    if (!gitOk(["log", "-1", "--format=%B", sha]).includes(TRAILER)) {
      die(`commit ${sha} lacks the required Co-authored-by trailer`);
    }
    const remaining = gitOk(["status", "--porcelain=v1", "-z"])
      .split("\0")
      .filter(Boolean);
    if (remaining.length !== 1 || remaining[0] !== ` M ${PLAN}`) {
      die(
        `unexpected working tree state after commit: ${remaining.join(", ")}`,
      );
    }
    const manifestContents = passChanged.map((rel) => `${rel}\n`).join("");
    try {
      fs.writeFileSync(manifestPath, manifestContents, { flag: "wx" });
    } catch (error) {
      if (error.code === "EEXIST") {
        die(`${manifestName} already exists`);
      }
      throw error;
    }
    if (fs.readFileSync(manifestPath, "utf8") !== manifestContents) {
      die(`${manifestName} read-back verification failed`);
    }
    const fp = fingerprint();
    const subject = gitOk(["log", "-1", "--format=%s", sha]).trim();
    s.passes.push({
      number: passNumber,
      entryHead,
      implementationSha: sha,
      sha,
      paths: passChanged,
      subject,
      fingerprint: fp,
    });
    s.implementation = {
      sha,
      paths: changed,
      subject,
      fingerprint: fp,
    };
    s.check = {
      ...s.check,
      fingerprint: fp,
      repositoryFingerprint: fp,
      ticketHash: binding.activeHash,
      implementationSha: sha,
      learningTopics: null,
      head: sha,
      carriedFromCommit: true,
      changed,
      passChanged,
      passNumber,
      entryHead,
    };
    s.status = "committed";
    s.stage = "committed";
    s.failure = null;
    save(ctx);
    log(ctx, `implementation committed ${sha}`);
    console.log(
      `OK: committed ${sha} (${passChanged.length} paths); plan left in-progress and unstaged`,
    );
  });
}

// ---------- revision ----------

function revise(runArg, evaluationArg) {
  const ctx = loadRun(runArg);
  const s = ctx.state;
  {
    if (s.lane !== "full") {
      die("revise applies only to tool-managed full-lane runs");
    }
    if (s.status !== "committed") {
      die(`revise requires status committed; status is ${s.status}`);
    }
    if (s.closeout || s.merge || s.outcome !== undefined) {
      die("revise is not allowed after closeout, merge, or an outcome");
    }
    if (s.passes.length !== s.currentPass) {
      die("revise requires the current pass to be recorded as committed");
    }
    if (s.revisionTally >= MAX_REVISIONS || s.currentPass >= MAX_PASSES) {
      die(
        `revision limit reached: at most ${MAX_REVISIONS} revision passes are allowed`,
      );
    }
    verifyBinding(ctx);
    const statusEntries = gitOk(["status", "--porcelain=v1", "-z"])
      .split("\0")
      .filter(Boolean);
    if (
      !(
        statusEntries.length === 0 ||
        (statusEntries.length === 1 && statusEntries[0] === ` M ${PLAN}`)
      )
    ) {
      die(
        `worktree or index has unexpected implementation changes: ${statusEntries.join(", ")}`,
      );
    }
    const pass = s.passes.at(-1);
    if (headSha() !== pass.implementationSha) {
      die(
        "previous pass implementation commit is not the current HEAD",
      );
    }
    if (s.implementation?.sha !== pass.implementationSha) {
      die("state implementation does not match the final recorded pass");
    }
    if (pass.verdict !== undefined || pass.evaluation !== undefined) {
      die("current pass already has a recorded verdict");
    }
    const expectedName = passArtifactName("evaluation", s.currentPass);
    if (!evaluationArg) {
      die("missing <evaluation-N.md>");
    }
    const abs = path.resolve(evaluationArg);
    const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
    if (!stat) {
      die(`evaluation artifact is missing: ${evaluationArg}`);
    }
    if (stat.isSymbolicLink() || !stat.isFile()) {
      die(`evaluation artifact must be a regular non-symlink file: ${evaluationArg}`);
    }
    if (path.dirname(fs.realpathSync(abs)) !== ctx.dir) {
      die("evaluation artifact must be directly inside the run folder");
    }
    if (path.basename(abs) !== expectedName) {
      die(
        `evaluation artifact must be ${expectedName} for pass ${s.currentPass}`,
      );
    }
    if (s.passes.some((record) => record.evaluation === expectedName)) {
      die(`evaluation artifact is already used: ${expectedName}`);
    }
    scanPassArtifacts(ctx, s.currentPass);
    const changedBytes = validatePassArtifactFile(
      ctx,
      passArtifactName("changed-paths", s.currentPass),
    );
    const expectedChanged = pass.paths.map((rel) => `${rel}\n`).join("");
    if (changedBytes.toString("utf8") !== expectedChanged) {
      die("changed-paths artifact does not match the recorded pass paths");
    }
    const bytes = fs.readFileSync(abs);
    pass.verdict = "revise";
    pass.evaluation = expectedName;
    pass.evaluationSha256 = sha256(bytes);
    s.revisionTally += 1;
    s.currentPass += 1;
    s.implementation = null;
    s.check = null;
    s.failure = null;
    s.status = "active";
    s.stage = "revise";
    save(ctx);
    log(
      ctx,
      `revision ${pass.number} recorded: pass ${pass.number} verdict revise; evaluation ${expectedName}; pass ${s.currentPass} opened from ${pass.implementationSha} (revision tally ${s.revisionTally}/${MAX_REVISIONS})`,
    );
    console.log(
      `OK: revision ${pass.number} recorded; pass ${s.currentPass} opened from ${pass.implementationSha}; revision tally ${s.revisionTally}/${MAX_REVISIONS}`,
    );
  }
}

// ---------- closeout ----------

function mapOutsideCode(line, fn) {
  let out = "";
  let i = 0;
  while (i < line.length) {
    const re = /`+/g;
    re.lastIndex = i;
    const open = re.exec(line);
    if (!open) {
      out += fn(line.slice(i));
      break;
    }
    const length = open[0].length;
    const bodyStart = open.index + length;
    let close = -1;
    for (const m of line.slice(bodyStart).matchAll(/`+/g)) {
      if (m[0].length === length) {
        close = bodyStart + m.index + length;
        break;
      }
    }
    if (close < 0) {
      out += fn(line.slice(i, bodyStart));
      i = bodyStart;
      continue;
    }
    out += fn(line.slice(i, open.index)) + line.slice(open.index, close);
    i = close;
  }
  return out;
}

const isRelativeTarget = (t) =>
  t !== "" && !/^([a-zA-Z][a-zA-Z0-9+.-]*:|\/|#)/.test(t);
const deeper = (t) => (t.startsWith("./") ? `../${t.slice(2)}` : `../${t}`);

const linkTargetParts = (raw) => {
  const hash = raw.indexOf("#");
  return hash < 0
    ? { pathPart: raw, suffix: "" }
    : { pathPart: raw.slice(0, hash), suffix: raw.slice(hash) };
};

function relativeLinkMatches(referrerRel, raw, targetRel) {
  if (!isRelativeTarget(raw)) {
    return false;
  }
  const { pathPart } = linkTargetParts(raw);
  if (pathPart === "") {
    return false;
  }
  const resolved = path.posix.normalize(
    path.posix.join(path.posix.dirname(referrerRel), pathPart),
  );
  return resolved === targetRel;
}

const HTML_LINK_RE =
  /\b(?:href|src)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'<>]+))/gi;
const MD_LINK_RE = /(\]\(\s*<?)([^)\s>]*)/g;

// Finds relative links in one referring ticket specification that resolve to oldTargetRel.
function referringLinkState(text, referrerRel, oldTargetRel) {
  const lines = text.split(/\r?\n/);
  const { fences } = scanMarkdown(lines);
  const inFence = new Set();
  fences.forEach((f) => {
    for (let i = f.start; i <= (f.end ?? lines.length - 1); i += 1) {
      inFence.add(i);
    }
  });
  let found = false;
  let unrepairable = false;
  lines.forEach((line, i) => {
    if (inFence.has(i)) {
      return;
    }
    const definition = /^( {0,3}\[[^\]]+\]:\s*<?)([^\s>]+)/.exec(line);
    if (definition) {
      if (relativeLinkMatches(referrerRel, definition[2], oldTargetRel)) {
        found = true;
        if (/^( {4,}|\t)/.test(line)) {
          unrepairable = true;
        }
      }
      return;
    }
    let lineFound = false;
    mapOutsideCode(line, (segment) => {
      for (const match of segment.matchAll(HTML_LINK_RE)) {
        const raw = match[1] ?? match[2] ?? match[3] ?? "";
        if (relativeLinkMatches(referrerRel, raw, oldTargetRel)) {
          found = true;
          unrepairable = true;
        }
      }
      for (const match of segment.matchAll(MD_LINK_RE)) {
        if (relativeLinkMatches(referrerRel, match[2], oldTargetRel)) {
          lineFound = true;
        }
      }
      return segment;
    });
    if (lineFound) {
      found = true;
      if (/^( {4,}|\t)/.test(line)) {
        unrepairable = true;
      }
    }
  });
  return { found, unrepairable };
}

// Rewrites only relative Markdown destinations that resolve to oldTargetRel. Fenced blocks,
// code spans, other links and unrelated content stay unchanged; unsafe constructs are refused.
function repairReferringLinks(
  text,
  label,
  referrerRel,
  oldTargetRel,
  newTargetRel,
) {
  const lines = text.split("\n");
  const { fences } = scanMarkdown(lines.map((l) => l.replace(/\r$/, "")));
  const inFence = new Set();
  fences.forEach((f) => {
    for (let i = f.start; i <= (f.end ?? lines.length - 1); i += 1) {
      inFence.add(i);
    }
  });
  const destination = path.posix.relative(
    path.posix.dirname(referrerRel),
    newTargetRel,
  );
  const rewrite = (raw) => {
    if (!relativeLinkMatches(referrerRel, raw, oldTargetRel)) {
      return raw;
    }
    return destination + linkTargetParts(raw).suffix;
  };
  const repaired = lines.map((line, i) => {
    if (inFence.has(i)) {
      return line;
    }
    const definition = /^( {0,3}\[[^\]]+\]:\s*<?)([^\s>]+)/.exec(line);
    let next;
    let htmlRelative = false;
    if (definition) {
      const updated = rewrite(definition[2]);
      next =
        updated === definition[2]
          ? line
          : line.replace(definition[0], definition[1] + updated);
    } else {
      next = mapOutsideCode(line, (segment) => {
        for (const match of segment.matchAll(HTML_LINK_RE)) {
          const raw = match[1] ?? match[2] ?? match[3] ?? "";
          if (relativeLinkMatches(referrerRel, raw, oldTargetRel)) {
            htmlRelative = true;
          }
        }
        return segment.replace(MD_LINK_RE, (m, pre, raw) => {
          const updated = rewrite(raw);
          return updated === raw ? m : pre + updated;
        });
      });
    }
    if (htmlRelative) {
      die(
        `${label} contains a relative HTML href/src that cannot be repaired automatically; use the manual full lane`,
      );
    }
    if (next !== line && /^( {4,}|\t)/.test(line)) {
      die(
        `${label} has a relative link in an indented block that cannot be repaired reliably; use the manual full lane`,
      );
    }
    return next;
  });
  return repaired.join("\n");
}

// Reads exact paths from the ticket's Additional Orchestrator-closeout-only paths list.
function closeoutOnlyDeclarations(text) {
  const lines = text.split(/\r?\n/);
  const { fences } = scanMarkdown(lines);
  const inFence = new Set();
  fences.forEach((f) => {
    for (let i = f.start; i <= (f.end ?? lines.length - 1); i += 1) {
      inFence.add(i);
    }
  });
  const matches = [];
  lines.forEach((line, i) => {
    if (inFence.has(i)) {
      return;
    }
    const match =
      /^Additional Orchestrator-closeout-only paths:[ \t]*(.*)$/.exec(line);
    if (match) {
      matches.push({ i, rest: match[1].trim() });
    }
  });
  if (matches.length > 1) {
    die("ambiguous Additional Orchestrator-closeout-only paths declaration");
  }
  const entries = new Set();
  if (matches.length === 0) {
    return entries;
  }
  const [{ i, rest }] = matches;
  if (rest !== "") {
    if (/^None\.?$/i.test(rest)) {
      return entries;
    }
    for (const match of rest.matchAll(/`([^`]+)`/g)) {
      entries.add(match[1]);
    }
    return entries;
  }
  for (let j = i + 1; j < lines.length; j += 1) {
    if (inFence.has(j)) {
      continue;
    }
    const trimmed = lines[j].trim();
    if (trimmed === "") {
      continue;
    }
    if (trimmed.startsWith("- ")) {
      if (/^- None\.?$/.test(trimmed)) {
        continue;
      }
      const match = /^- `([^`]+)`/.exec(trimmed);
      if (match) {
        entries.add(match[1]);
      }
      continue;
    }
    break;
  }
  return entries;
}

// Scans open and completed ticket specifications for relative links to the moving ticket.
function scanReferringTickets(id, oldTicketRel) {
  const referrers = [];
  const directories = [
    ["harness/tickets", "harness/tickets/"],
    ["harness/tickets/done", "harness/tickets/done/"],
  ];
  for (const [dirRel, prefix] of directories) {
    const abs = path.join(ROOT, dirRel);
    const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
    if (!stat) {
      continue;
    }
    if (!stat.isDirectory() || stat.isSymbolicLink()) {
      die(`${dirRel} must be a directory`);
    }
    for (const entry of fs.readdirSync(abs, { withFileTypes: true })) {
      if (!entry.isFile() || !entry.name.endsWith(".md")) {
        continue;
      }
      if (entry.name === `${id}.md`) {
        continue;
      }
      const rel = `${prefix}${entry.name}`;
      const text = readRegular(rel).toString("utf8");
      const state = referringLinkState(text, rel, oldTicketRel);
      if (state.found) {
        referrers.push({ path: rel, unrepairable: state.unrepairable });
      }
    }
  }
  return referrers.sort((a, b) => a.path.localeCompare(b.path));
}

// Rewrites relative Markdown links for a file moved one directory deeper. Fenced blocks and
// code spans are untouched; constructs it cannot rewrite reliably are refused.
function repairLinks(text, id) {
  const lines = text.split("\n");
  const { fences } = scanMarkdown(lines.map((l) => l.replace(/\r$/, "")));
  const inFence = new Set();
  fences.forEach((f) => {
    for (let i = f.start; i <= (f.end ?? lines.length - 1); i += 1) {
      inFence.add(i);
    }
  });
  const repaired = lines.map((line, i) => {
    if (inFence.has(i)) {
      return line;
    }
    const definition = /^( {0,3}\[[^\]]+\]:\s*<?)(\S+)/.exec(line);
    let next;
    let htmlRelative = false;
    if (definition) {
      next = isRelativeTarget(definition[2].replace(/>$/, ""))
        ? line.replace(definition[0], definition[1] + deeper(definition[2]))
        : line;
    } else {
      next = mapOutsideCode(line, (segment) => {
        if (
          /\b(?:href|src)\s*=\s*["']?(?!#|\/|[a-zA-Z][a-zA-Z0-9+.-]*:)/i.test(
            segment,
          )
        ) {
          htmlRelative = true;
        }
        return segment.replace(/(\]\(\s*<?)([^)\s>]*)/g, (m, pre, target) =>
          isRelativeTarget(target) ? pre + deeper(target) : m,
        );
      });
    }
    if (htmlRelative) {
      die(
        `${id} contains a relative HTML href/src that cannot be repaired automatically; use the manual full lane`,
      );
    }
    if (next !== line && /^( {4,}|\t)/.test(line)) {
      die(
        `${id} has a relative link in an indented block that cannot be repaired reliably; use the manual full lane`,
      );
    }
    return next;
  });
  return repaired.join("\n");
}

function formatViaPrettier(rel, content) {
  const result = run(path.join(ROOT, PRETTIER), ["--stdin-filepath", rel], {
    input: content,
  });
  if (result.error || result.status !== 0) {
    die(
      `prettier failed for ${rel}: ${(result.stderr || String(result.error)).trim()}`,
    );
  }
  return result.stdout;
}

function validateApprovalObject(s, approval, activeHash) {
  return (
    exactKeys(approval, APPROVAL_KEYS) &&
    approval.ticket === s.ticketId &&
    approval.ticketHash === activeHash &&
    approval.sha === s.implementation?.sha &&
    approval.verdict === "pass" &&
    approval.reviewer === "evaluator"
  );
}

function approvalExpectation(s, activeHash, approval) {
  const expected = {
    ticket: s.ticketId,
    ticketHash: activeHash,
    sha: s.implementation?.sha,
    verdict: "pass",
    reviewer: "evaluator",
  };
  const prefix = `approval must be exactly {ticket: "${expected.ticket}", ticketHash: "${expected.ticketHash}", sha: "${expected.sha}", verdict: "pass", reviewer: "evaluator"}`;
  if (approval === undefined) {
    return prefix;
  }
  if (!approval || typeof approval !== "object" || Array.isArray(approval)) {
    return `${prefix}; received value is not an approval object`;
  }
  const receivedKeys = Object.keys(approval);
  const missing = APPROVAL_KEYS.filter(
    (key) => !Object.prototype.hasOwnProperty.call(approval, key),
  );
  const unexpected = receivedKeys.filter(
    (key) => !APPROVAL_KEYS.includes(key),
  );
  const receivedValue = (value) =>
    value === undefined ? "undefined" : JSON.stringify(value);
  const differing = APPROVAL_KEYS.filter(
    (key) =>
      Object.prototype.hasOwnProperty.call(approval, key) &&
      approval[key] !== expected[key],
  );
  const details = [
    `received keys: ${
      receivedKeys.length > 0 ? receivedKeys.join(", ") : "none"
    }`,
  ];
  if (missing.length > 0) {
    details.push(`missing keys: ${missing.join(", ")}`);
  }
  if (unexpected.length > 0) {
    details.push(`unexpected keys: ${unexpected.join(", ")}`);
  }
  if (differing.length > 0) {
    details.push(
      `differing fields: ${differing
        .map(
          (key) =>
            `${key} (expected ${receivedValue(expected[key])}, received ${receivedValue(approval[key])})`,
        )
        .join(", ")}`,
    );
  }
  return `${prefix}; ${details.join("; ")}`;
}

function readApproval(ctx, arg, activeHash) {
  const abs = path.resolve(arg);
  const stat = fs.lstatSync(abs, { throwIfNoEntry: false });
  if (
    !stat ||
    !stat.isFile() ||
    path.dirname(fs.realpathSync(abs)) !== ctx.dir
  ) {
    die("approval JSON must be a regular file directly inside the run folder");
  }
  let approval;
  try {
    approval = JSON.parse(fs.readFileSync(abs, "utf8"));
  } catch (error) {
    die(`approval JSON is invalid: ${error.message}`);
  }
  const s = ctx.state;
  if (!validateApprovalObject(s, approval, activeHash)) {
    die(approvalExpectation(s, activeHash, approval));
  }
}

function requireTrailers(range) {
  const out = gitOk(["log", "--reverse", "--format=%H%x1f%s%x1f%B%x1e", range]);
  const commits = out
    .split("\x1e")
    .map((c) => c.trim())
    .filter(Boolean)
    .map((c) => {
      const [sha, subject, body] = c.split("\x1f");
      return { sha, subject, body };
    });
  const missing = commits.filter(
    (c) => !c.body.split("\n").some((l) => l.trim() === TRAILER),
  );
  if (missing.length > 0) {
    die(
      `commits without the required Co-authored-by trailer: ${missing.map((c) => c.sha).join(", ")}`,
    );
  }
  return commits;
}

function assertTopicCommitBytes(sha, topics) {
  for (const topic of topics) {
    const blob = git(["rev-parse", `${sha}:${topic.path}`]);
    const expected = git(["hash-object", "--stdin"], { input: topic.bytes });
    if (
      blob.status !== 0 ||
      expected.status !== 0 ||
      blob.stdout.trim() !== expected.stdout.trim()
    ) {
      die(`committed learning topic bytes differ from checked bytes: ${topic.path}`);
    }
  }
}

function finalizeLog(ctx, specFiles) {
  const s = ctx.state;
  const failures = s.counts.checkAttempts - s.counts.checkPasses;
  const passCount = s.lane === "full" ? s.passes.length : 1;
  const metrics =
    s.lane === "full"
      ? [
          `- Implementor passes: ${passCount}`,
          `- Revise cycles: ${s.revisionTally}`,
          `- Evaluator passes: ${passCount}`,
        ]
      : [
          "- Implementor passes: 1 (single implementation commit)",
          "- Evaluator passes: 0 (lightweight lane: no independent evaluation required)",
        ];
  fs.appendFileSync(
    path.join(ctx.dir, "run.log"),
    [
      "",
      "Outcome: done",
      "",
      "## SPEC CHANGE",
      "",
      specFiles.length > 0 ? specFiles.map((f) => `- ${f}`).join("\n") : "None",
      "",
      "## Metrics",
      "",
      `- Lane: ${s.lane}`,
      `- Start: ${s.startedAt}`,
      `- End: ${s.finishedAt}`,
      ...metrics,
      `- Check passes: ${s.counts.checkPasses}`,
      `- Check failures: ${failures}`,
      "- Token figure (estimate): not collected",
      "",
    ].join("\n"),
  );
}

function closeout(runArg, ...rest) {
  let approvalArg;
  let metadataStart = 0;
  if (rest.length > 0 && !rest[0].startsWith("--")) {
    approvalArg = rest[0];
    metadataStart = 1;
  }
  const metadata = parseMetadataOptions(rest, metadataStart);
  const ctx = loadRun(runArg);
  const s = ctx.state;
  const id = s.ticketId;
  const completionRecord = resolveCloseoutTokenUsageRecord(ctx, metadata);
  guard(ctx, "closeout", () => {
    if (s.status !== "committed") {
      die(
        `closeout requires status committed; status is ${s.status}. Recover manually (see harness/commit-messages.md); no automatic recovery.`,
      );
    }
    s.stage = "closeout-verify";
    const binding = verifyBinding(ctx);
    const activeHash = binding.activeHash;
    const validatedHead = headSha();
    verifyGateExtensions(s);
    if (!s.check?.ok || s.check.fingerprint !== fingerprint()) {
      die("no successful check matches the current inputs; run check again");
    }
    const changed = changedPaths(s.baselineSha, s.ticketId);
    const topics = verifyCommittedChanges(s, changed);
    const checked = checkedTopics(ctx, s);
    if (s.check.ticketHash !== activeHash) {
      die("successful check is not bound to the active ticket hash");
    }
    if (s.check.implementationSha !== s.implementation.sha) {
      die("successful check is not bound to the implementation commit");
    }
    if (s.check.head !== validatedHead) {
      die("successful check is not bound to the current HEAD");
    }
    if (!sameTopicBytes(topics, checked)) {
      die("learning topics differ from the checked bytes; run check again");
    }
    const repositoryFingerprint = implementationFingerprintForTopics(s, topics);
    if (
      s.check.repositoryFingerprint !== repositoryFingerprint ||
      s.check.repositoryFingerprint !== s.implementation.fingerprint
    ) {
      die("implementation drift since the committed SHA");
    }
    const handoffName = `handoff-${s.currentPass}.md`;
    const handoff = path.join(ctx.dir, handoffName);
    if (!fs.lstatSync(handoff, { throwIfNoEntry: false })?.isFile()) {
      die(`${path.relative(ROOT, handoff)} is required`);
    }
    const gate = javaGate("handoff-complete.java", [handoff]);
    if (!gate.ok) {
      die(`handoff gate: ${gate.text}`);
    }
    if (s.lane === "lightweight") {
      if (approvalArg) {
        die("the lightweight lane takes no approval JSON");
      }
      if (
        !/^\s*Acceptance criteria reviewed:\s*yes\b/im.test(
          fs.readFileSync(handoff, "utf8"),
        )
      ) {
        die(
          `${handoffName} must state "Acceptance criteria reviewed: yes"; the agent owns that judgment`,
        );
      }
    } else {
      if (!approvalArg) {
        die(
          "the full lane requires an approval JSON from an independent evaluator pass",
        );
      }
      readApproval(ctx, approvalArg, activeHash);
      toolRecordCheck(runArg);
    }

    const open = ticketPath(id);
    const done = ticketPath(id, true);
    const ticketText = readRegular(open).toString("utf8");
    const declaredCloseoutOnly = closeoutOnlyDeclarations(ticketText);
    const referring = scanReferringTickets(id, open);
    for (const entry of referring) {
      if (!declaredCloseoutOnly.has(entry.path)) {
        const kind = entry.path.startsWith("harness/tickets/done/")
          ? "completed ticket"
          : "open ticket";
        die(
          `${kind} ${entry.path} links to ${id}; declare ${entry.path} under Additional Orchestrator-closeout-only paths to repair its relative link at closeout. Use the manual full lane.`,
        );
      }
    }
    const repairedReferrers = referring.map((entry) => {
      const content = readRegular(entry.path).toString("utf8");
      const updated = formatViaPrettier(
        entry.path,
        repairReferringLinks(content, entry.path, entry.path, open, done),
      );
      if (updated === content) {
        die(
          `${entry.path} links to ${id} but the repaired content is unchanged; use the manual full lane`,
        );
      }
      return { path: entry.path, content: updated };
    });
    const title = ticketTitle(ticketText, id);
    const plan = readRegular(PLAN).toString("utf8");
    const planCells = cellsOf(ownRow(plan, id).text);
    if (
      !validTicketRowShape(planCells) ||
      planCells[0] !== `[${id}](tickets/${id}.md)` ||
      !["in-progress", "awaiting-human", "failed"].includes(planCells[1]) ||
      planCells[2] !== title ||
      planCells[3] !== ""
    ) {
      die(
        `plan row for ${id} must be an active validated lifecycle row for ${title} with empty Done on and an optional trailing Tokens cell`,
      );
    }
    const date = now().slice(0, 10);
    const newTicket = formatViaPrettier(done, repairLinks(ticketText, id));
    const newPlan = formatViaPrettier(
      PLAN,
      rewriteRow(plan, id, [
        [0, `[${id}](tickets/done/${id}.md)`],
        [1, "done"],
        [3, date],
      ]),
    );
    for (const topic of topics) {
      const formatted = Buffer.from(
        formatViaPrettier(topic.path, topic.bytes.toString("utf8")),
      );
      if (!formatted.equals(topic.bytes)) {
        die(`learning closeout topic is not formatted: ${topic.path}`);
      }
    }
    if (!onlyRowDiffers(plan, newPlan, id) || !newPlan.includes(`| ${date}`)) {
      die(
        `closeout would change plan bytes outside the ${id} row; run make format-markdown FILES="${PLAN}" and retry, or recover the stopped run through owner-authorized manual recovery (see harness/roles/procedures/orchestrator/recovery.md)`,
      );
    }
    const repairedPaths = repairedReferrers.map((entry) => entry.path);
    const closeoutPaths = [
      PLAN,
      open,
      done,
      ...topics.map((topic) => topic.path),
      ...repairedPaths,
    ].sort();
    gateScope(closeoutPaths);
    requireTrailers(`${s.baselineSha}..HEAD`);
    if (gitList(["diff", "--cached", "--name-only", "-z"]).length > 0) {
      die("staged changes are present before closeout");
    }
    const manifest = {
      version: 1,
      ticket: id,
      implementationSha: s.implementation.sha,
      closeoutPaths,
      learningTopics: topicEvidence(topics),
    };
    const manifestBytes = Buffer.from(`${JSON.stringify(manifest, null, 2)}\n`);
    const manifestPath = path.join(ctx.dir, "closeout-manifest.json");
    fs.writeFileSync(manifestPath, manifestBytes);
    const manifestSha = sha256(manifestBytes);
    log(
      ctx,
      `closeout manifest ${path.relative(ROOT, manifestPath)}; scope paths: ${closeoutPaths.join(", ")}`,
    );

    s.stage = "closeout-mutate";
    save(ctx);
    log(ctx, "closeout: moving ticket and updating ledger");
    fs.mkdirSync(path.join(ROOT, "harness", "tickets", "done"), {
      recursive: true,
    });
    gitOk(["mv", open, done]);
    fs.writeFileSync(path.join(ROOT, done), newTicket);
    fs.writeFileSync(path.join(ROOT, PLAN), newPlan);
    for (const entry of repairedReferrers) {
      fs.writeFileSync(path.join(ROOT, entry.path), entry.content);
    }
    gitOk([
      "add",
      "-A",
      "--",
      PLAN,
      done,
      ...topics.map((t) => t.path),
      ...repairedPaths,
    ]);
    if (
      !sameSet(
        gitList(["diff", "--cached", "--name-only", "--no-renames", "-z"]),
        closeoutPaths,
      )
    ) {
      die("closeout staged set is unexpected (left as-is)");
    }
    const closeoutTree = gitOk(["write-tree"]).trim();
    const messageFile = path.join(ctx.dir, "closeout-message.txt");
    fs.writeFileSync(
      messageFile,
      withTrailer(`${id}: close out ticket (move to done, update ledger)`),
    );
    gitOk(["commit", "-F", messageFile, "--cleanup=verbatim"]);
    const closeoutSha = headSha();
    const parent = gitOk(["rev-list", "--parents", "-n", "1", closeoutSha])
      .trim()
      .split(" ");
    const paths = gitList([
      "diff",
      "--name-only",
      "--no-renames",
      "-z",
      validatedHead,
      closeoutSha,
    ]);
    const commitMessage = gitOk(["log", "-1", "--format=%B", closeoutSha]);
    if (
      parent.length !== 2 ||
      parent[1] !== validatedHead ||
      !sameSet(paths, closeoutPaths) ||
      gitOk(["rev-parse", `${closeoutSha}^{tree}`]).trim() !== closeoutTree ||
      !commitMessage.split("\n").some((line) => line.trim() === TRAILER) ||
      gitOk(["status", "--porcelain"]).trim() !== ""
    ) {
      die(`closeout commit ${closeoutSha} failed verification`);
    }
    assertTopicCommitBytes(closeoutSha, topics);
    s.closeout = { sha: closeoutSha, manifestSha, paths: closeoutPaths };
    s.status = "closeout-committed";
    s.stage = "closeout-committed";
    save(ctx);
    log(
      ctx,
      `closeout committed ${closeoutSha}; verified manifest ${manifestSha}; paths: ${closeoutPaths.join(", ")}`,
    );

    s.stage = "merge";
    save(ctx);
    const target = git([
      "rev-parse",
      "--verify",
      "-q",
      `refs/heads/${s.targetBranch}`,
    ]);
    if (target.status !== 0 || target.stdout.trim() !== s.baselineSha) {
      die(
        `target ${s.targetBranch} advanced; merge refused. Merge manually per harness/commit-messages.md.`,
      );
    }
    const commits = requireTrailers(`${s.baselineSha}..${closeoutSha}`).filter(
      (c) => c.sha !== closeoutSha,
    );
    const bullets =
      commits.length > 0
        ? commits
            .map((c) => `- ${c.subject.replace(/\s+/g, " ").trim()}`)
            .join("\n")
        : "No user-facing changes described.";
    const mergeMessage = withTrailer(
      `Merge branch '${id}' into ${s.targetBranch}\n\n## What's changed\n\n${bullets}`,
    );
    const mergeFile = path.join(ctx.dir, "merge-message.txt");
    fs.writeFileSync(mergeFile, mergeMessage);
    gitOk(["switch", s.targetBranch]);
    const merged = git([
      "merge",
      "--no-ff",
      "-F",
      mergeFile,
      "--cleanup=verbatim",
      id,
    ]);
    if (merged.status !== 0) {
      die(
        `merge failed; repository left as-is for manual resolution: ${(merged.stderr || merged.stdout).trim()}`,
      );
    }
    const mergeSha = headSha();
    const parents = gitOk(["rev-list", "--parents", "-n", "1", mergeSha])
      .trim()
      .split(" ")
      .slice(1);
    const message = gitOk(["log", "-1", "--format=%B", mergeSha]);
    if (
      branchName() !== s.targetBranch ||
      parents.join() !== [s.baselineSha, closeoutSha].join() ||
      message.trimEnd() !== mergeMessage.trimEnd() ||
      gitOk(["rev-parse", `${mergeSha}^{tree}`]) !==
        gitOk(["rev-parse", `${closeoutSha}^{tree}`]) ||
      gitOk(["status", "--porcelain"]).trim() !== ""
    ) {
      die(`merge ${mergeSha} failed verification`);
    }
    assertTopicCommitBytes(mergeSha, topics);
    if (completionRecord) {
      writeRunJsonRecord(
        ctx.dir,
        TOKEN_USAGE_COMPLETION_RECORD,
        completionRecord,
      );
    }
    const specFiles = gitList([
      "diff",
      "--name-only",
      "--no-renames",
      "-z",
      s.baselineSha,
      closeoutSha,
    ]).filter((p) => path.posix.basename(p) === "SPEC.md");
    s.merge = { sha: mergeSha };
    s.status = "merged";
    s.stage = "merged";
    s.outcome = "done";
    s.finishedAt = now();
    s.failure = null;
    save(ctx);
    log(ctx, `merge verified ${mergeSha}; Outcome: done`);
    finalizeLog(ctx, specFiles);
    console.log(
      `OK: ${id} done; merged ${mergeSha} into ${s.targetBranch} (branch ${id} preserved)`,
    );
    if (s.lane === "lightweight") {
      console.log(
        "note: closeout verified mechanics only; eligibility and acceptance review are the agent's asserted judgment.",
      );
    }
  });
}

// ---------- amendments and human-acceptance SHA gate ----------

function amend(runArg, commitArg, recordArg) {
  const ctx = loadRun(runArg);
  const s = ctx.state;
  const id = s.ticketId;
  if (s.lane !== "full") {
    die("amend applies only to tool-managed full-lane runs");
  }
  if (s.status !== "committed") {
    die(`amend requires a paused committed run; status is ${s.status}`);
  }
  if (!s.implementation?.sha) {
    die("amend requires a committed implementation");
  }
  if (s.closeout || s.merge || s.outcome !== undefined) {
    die("amend is not allowed after closeout, merge, or an outcome");
  }
  if (branchName() !== id) {
    die(`on branch ${branchName()}, expected ${id}`);
  }
  const target = git([
    "rev-parse",
    "--verify",
    "-q",
    `refs/heads/${s.targetBranch}`,
  ]);
  if (target.status !== 0 || target.stdout.trim() !== s.baselineSha) {
    die(
      `target branch ${s.targetBranch} is missing or advanced since the recorded baseline`,
    );
  }
  if (fs.existsSync(path.join(ROOT, ticketPath(id, true)))) {
    die("the done ticket path already exists");
  }
  readRegular(ticketPath(id));
  if (gitList(["diff", "--cached", "--name-only", "-z"]).length > 0) {
    die("staged changes are present");
  }

  const entries = readAmendmentEntries(ctx);
  const existing = validateChain(ctx, entries, { requireHistory: false });
  fullCommit(commitArg);
  requireCommitObject(commitArg, "ticket amendment commit");
  const ticketRel = ticketPath(id);
  const proposedTicket = readCommitRegularFile(
    commitArg,
    ticketRel,
    "ticket amendment commit",
  );
  const proposedHash = sha256(proposedTicket.bytes);
  const authorization = resolveRunLocalFile(
    ctx,
    recordArg,
    HUMAN_RECORD_RE,
    "amendment authorization record",
  );
  const authorizationSha256 = sha256(authorization.bytes);

  const latest = entries.at(-1);
  if (
    entries.some(
      (entry) =>
        entry.ticketCommit === commitArg ||
        entry.proposedHash === proposedHash,
    )
  ) {
    const latestPriorHash =
      entries.length === 1
        ? s.ticketHash
        : entries[entries.length - 2].proposedHash;
    const duplicateLatest =
      latest &&
      exactKeys(latest, AMENDMENT_KEYS) &&
      latest.version === 1 &&
      latest.sequence === entries.length &&
      latest.runId === path.basename(ctx.dir) &&
      latest.ticketId === id &&
      latest.priorHash === latestPriorHash &&
      latest.proposedHash === proposedHash &&
      latest.ticketCommit === commitArg &&
      latest.authorizationRecord === authorization.name &&
      latest.authorizationSha256 === authorizationSha256;
    if (duplicateLatest) {
      verifyBinding(ctx);
      console.log(
        `OK: ticket amendment ${latest.sequence} already registered; no new entry`,
      );
      return;
    }
    die("duplicate, replayed, or conflicting ticket amendment");
  }

  const candidate = {
    version: 1,
    sequence: entries.length + 1,
    runId: path.basename(ctx.dir),
    ticketId: id,
    priorHash: existing.activeHash,
    proposedHash,
    ticketCommit: commitArg,
    authorizationRecord: authorization.name,
    authorizationSha256,
  };
  validateChain(ctx, [...entries, candidate], { requireHistory: true });
  verifyLedgerBinding(ctx);
  if (sha256(readRegular(ticketRel)) !== proposedHash) {
    die("ticket working tree does not match the committed ticket amendment");
  }

  const journal = path.join(ctx.dir, "ticket-amendments.jsonl");
  const journalRel = `${ctx.rel}/ticket-amendments.jsonl`;
  assertNoSymlinks([journalRel]);
  const line = `${JSON.stringify(candidate)}\n`;
  if (fs.existsSync(journal)) {
    const stat = fs.lstatSync(journal);
    if (!stat.isFile() || stat.isSymbolicLink()) {
      die("ticket amendment journal is not a regular file");
    }
    fs.appendFileSync(journal, line);
  } else {
    fs.writeFileSync(journal, line, { flag: "wx" });
  }
  s.check = null;
  s.implementation.fingerprint = fingerprint();
  save(ctx);
  log(
    ctx,
    `ticket amendment ${candidate.sequence} registered: prior ${candidate.priorHash} proposed ${candidate.proposedHash} commit ${candidate.ticketCommit} authorization ${candidate.authorizationRecord} ${candidate.authorizationSha256}`,
  );
  console.log(
    `OK: ticket amendment ${candidate.sequence} registered; active ticket hash ${candidate.proposedHash}`,
  );
}

function humanAcceptanceShaCheck(runArg, recordArg) {
  const ctx = loadRun(runArg);
  const s = ctx.state;
  if (
    !s.implementation?.sha ||
    !/^[a-f0-9]{40,64}$/.test(s.implementation.sha)
  ) {
    die("human-acceptance SHA check requires a committed implementation SHA");
  }
  requireCommitObject(s.implementation.sha, "implementation commit");
  const record = resolveRunLocalFile(
    ctx,
    recordArg,
    HUMAN_RECORD_RE,
    "human-acceptance record",
  );
  const text = record.bytes.toString("utf8");
  const lines = text.split(/\r?\n/);
  if (!/^# Human verification, decisions and acceptance\b/.test(lines[0] ?? "")) {
    die("human-acceptance record must use the human-acceptance template title");
  }
  for (const token of lines[0].match(/(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*/g) ?? []) {
    if (token !== s.ticketId) {
      die(`human-acceptance title names a different ticket: ${token}`);
    }
  }
  const { h2 } = scanMarkdown(lines);
  const runSection = exactH2Section(
    lines,
    h2,
    "## Run and implementation",
    "human-acceptance record",
  );
  const partD = exactH2Section(
    lines,
    h2,
    "## Part D — Human disposition",
    "human-acceptance record",
  );
  const selected = parsePartDDisposition(partD, "human-acceptance record");
  if (selected !== "Explicitly accept this implementation") {
    die(
      `human-acceptance record must select "Explicitly accept this implementation"; found ${JSON.stringify(selected)}`,
    );
  }
  const singleField = (sectionLines, pattern, label) => {
    const values = [];
    for (const line of sectionLines) {
      const match = pattern.exec(line);
      if (match) {
        values.push(match[1].trim());
      }
    }
    if (values.length === 0) {
      die(`${label} is missing`);
    }
    if (values.length > 1) {
      die(`${label} is ambiguous: multiple fields`);
    }
    return values[0];
  };
  const unwrap = (value) => {
    let result = value.trim();
    if (/^`[^`]*`$/.test(result)) {
      result = result.slice(1, -1).trim();
    }
    return result;
  };
  const ticketValue = unwrap(
    singleField(
      runSection.lines,
      /^\s*-\s*Canonical ticket ID:\s*(.*)$/,
      "human-acceptance Canonical ticket ID",
    ),
  );
  if (ticketValue === "" || /\{\{/.test(ticketValue)) {
    die("human-acceptance Canonical ticket ID is blank or a placeholder");
  }
  if (ticketValue !== s.ticketId) {
    die(
      `human-acceptance record ticket ID ${ticketValue} does not match ${s.ticketId}`,
    );
  }
  const runValue = unwrap(
    singleField(
      runSection.lines,
      /^\s*-\s*Originating paused run ID:\s*(.*)$/,
      "human-acceptance Originating paused run ID",
    ),
  );
  if (runValue === "" || /\{\{/.test(runValue)) {
    die("human-acceptance Originating paused run ID is blank or a placeholder");
  }
  if (runValue !== path.basename(ctx.dir)) {
    die(
      `human-acceptance record run ID ${runValue} does not match ${path.basename(ctx.dir)}`,
    );
  }
  const partB = exactH2Section(
    lines,
    h2,
    "## Part B — Decisions needed",
    "human-acceptance record",
    { optional: true },
  );
  if (partB) {
    const table = parseDecisionTable(partB.lines, "human-acceptance Part B", {
      requireRows: true,
    });
    for (const row of table.rows) {
      if (
        row.decision === "" ||
        /\{\{[^}]*\}\}/.test(row.decision) ||
        /\{\{[^}]*\}\}/.test(row.rationale) ||
        /^(?:unanswered|undecided|tbd|todo|pending|blank|none)$/i.test(
          row.decision,
        )
      ) {
        die(
          `human-acceptance record has an unresolved Part B decision at row ${row.number}`,
        );
      }
    }
  }
  const partC = exactH2Section(
    lines,
    h2,
    "## Part C — Feedback and requested changes (optional)",
    "human-acceptance record",
    { optional: true },
  );
  if (partC) {
    const tableLines = partC.lines.filter((line) => line.trim().startsWith("|"));
    if (tableLines.length > 0) {
      const rows = tableLines.map((line) => splitTableLine(line));
      if (rows.some((row) => row === null) || rows.length < 2) {
        die("human-acceptance Part C table is malformed");
      }
      const header = rows[0];
      const blockingIndex = header.findIndex((cell) =>
        /^blocking\?/i.test(cell),
      );
      if (blockingIndex >= 0) {
        for (const row of rows.slice(2)) {
          if (row.length !== header.length) {
            die("human-acceptance Part C table is malformed");
          }
          if (/^yes\b/i.test(row[blockingIndex].trim())) {
            die("human-acceptance record contains a blocking Part C requested change");
          }
        }
      }
    }
  }
  const rawImplementation = singleField(
    runSection.lines,
    /^\s*-\s*Current implementation commit:\s*(.*)$/,
    "human-acceptance Current implementation commit",
  );
  if (rawImplementation === "") {
    die("human-acceptance Current implementation commit is blank");
  }
  if (/\{\{[^}]*\}\}/.test(rawImplementation)) {
    die("human-acceptance Current implementation commit is a placeholder");
  }
  let implementationValue = rawImplementation;
  if (/^`[^`]*`$/.test(implementationValue)) {
    implementationValue = implementationValue.slice(1, -1).trim();
  }
  const shaLike = rawImplementation.match(/[0-9a-fA-F]{40,64}/g) ?? [];
  if (shaLike.length > 1) {
    die(
      "human-acceptance Current implementation commit is ambiguous: multiple SHAs",
    );
  }
  if (!/^[a-f0-9A-F]{40,64}$/.test(implementationValue)) {
    die(
      "human-acceptance Current implementation commit is not a valid full commit SHA",
    );
  }
  const recordSha = implementationValue.toLowerCase();
  if (recordSha !== s.implementation.sha) {
    die(
      `human-acceptance record implementation SHA ${recordSha} is stale or different from the current implementation ${s.implementation.sha}`,
    );
  }
  console.log(
    `OK: human-acceptance SHA verified: ticket ${s.ticketId}; run ${path.basename(ctx.dir)}; implementation ${s.implementation.sha}; this gate does not grant acceptance, create an Evaluator pass, or automate human-acceptance closeout`,
  );
}

// ---------- entry ----------

function main(argv) {
  const [command, ...args] = argv;
  if (!command || command === "--help" || command === "-h") {
    console.log(USAGE);
    return;
  }
  const expected = {
    route: [1, 1],
    start: [1, Infinity],
    check: [1, 1],
    "check-topics": [1, 1],
    commit: [2, 2],
    revise: [2, 2],
    amend: [3, 3],
    "human-acceptance-sha-check": [2, 2],
    "commit-staged": [1, 1],
    "manual-event": [2, 2],
    "manual-handoff-gate": [2, 2],
    "manual-manifest": [4, 4],
    "manual-status": [2, 2],
    "manual-token-usage-start": [1, Infinity],
    "manual-token-usage-complete": [1, Infinity],
    "manual-record-check": [1, 1],
    "tool-record-check": [1, 1],
    "manual-merge-message-check": [2, 2],
    "manual-merge-check": [6, 6],
    closeout: [1, Infinity],
  }[command];
  if (!expected || args.length < expected[0] || args.length > expected[1]) {
    console.error(USAGE);
    process.exit(2);
  }
  const top = run("git", ["rev-parse", "--show-toplevel"]);
  if (
    top.status !== 0 ||
    fs.realpathSync(top.stdout.trim()) !== fs.realpathSync(process.cwd())
  ) {
    die("run from the repository root");
  }
  ROOT = fs.realpathSync(process.cwd());
  const handlers = ({
    route,
    start,
    check,
    "check-topics": checkTopics,
    commit,
    revise,
    amend,
    "human-acceptance-sha-check": humanAcceptanceShaCheck,
    "commit-staged": commitStaged,
    "manual-event": manualEvent,
    "manual-handoff-gate": manualHandoffGate,
    "manual-manifest": manualManifest,
    "manual-status": manualStatus,
    "manual-token-usage-start": manualTokenUsageStart,
    "manual-token-usage-complete": manualTokenUsageComplete,
    "manual-record-check": manualRecordCheck,
    "tool-record-check": toolRecordCheck,
    "manual-merge-message-check": manualMergeMessageCheck,
    "manual-merge-check": manualMergeCheck,
    closeout,
  });
  const runScopedChanges = new Set([
    "check",
    "check-topics",
    "commit",
    "revise",
    "amend",
    "manual-event",
    "manual-handoff-gate",
    "manual-manifest",
    "manual-status",
    "manual-token-usage-start",
    "manual-token-usage-complete",
    "closeout",
  ]);
  if (runScopedChanges.has(command)) {
    withRunLock(args[0], command, () => handlers[command](...args));
    return;
  }
  handlers[command](...args);
}

try {
  main(process.argv.slice(2));
} catch (error) {
  if (error instanceof Failure) {
    console.error(`FAIL: ${error.message}`);
    process.exit(1);
  }
  throw error;
}
