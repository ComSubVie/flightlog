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
const FLAGS = [
  "noBehaviorChange",
  "noSecurityChange",
  "noApiChange",
  "noDependencyChange",
  "noPolicyChange",
];
const PRETTIER = "frontend/node_modules/.bin/prettier";
const USAGE = `usage (run from the repository root):
  node harness/scripts/run-ticket.mjs route <ticket-id>
  node harness/scripts/run-ticket.mjs start <ticket-id>
  node harness/scripts/run-ticket.mjs check <run-folder>
  node harness/scripts/run-ticket.mjs commit <run-folder> <message>
  node harness/scripts/run-ticket.mjs commit-staged <message>
  node harness/scripts/run-ticket.mjs manual-event <run-folder> <message>
  node harness/scripts/run-ticket.mjs manual-handoff-gate <run-folder> <pass>
  node harness/scripts/run-ticket.mjs manual-manifest <run-folder> <pass> <entry-sha> <final-sha>
  node harness/scripts/run-ticket.mjs manual-status <run-folder> <in-progress|failed|awaiting-human>
  node harness/scripts/run-ticket.mjs manual-record-check <run-folder>
  node harness/scripts/run-ticket.mjs tool-record-check <run-folder>
  node harness/scripts/run-ticket.mjs manual-merge-message-check <run-folder> <message-filename>
  node harness/scripts/run-ticket.mjs manual-merge-check <run-folder> <target-branch> <baseline-sha> <closeout-sha> <merge-sha> <message-filename>
  node harness/scripts/run-ticket.mjs closeout <run-folder> [<approval-json>]`;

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

// ---------- gates ----------

function javaGate(script, args) {
  const result = run("java", [`harness/gates/${script}`, ...args]);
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
// out of scope, so the gate alone decides what is built in and what is declarable.
function gateScope(paths) {
  const runs = path.join(ROOT, "harness", "runs");
  fs.mkdirSync(runs, { recursive: true });
  const dir = fs.mkdtempSync(path.join(runs, ".scope-"));
  try {
    const changed = path.join(dir, "changed.txt");
    const allowances = path.join(dir, "allowances.txt");
    fs.writeFileSync(changed, `${paths.join("\n")}\n`);
    const allowed = [];
    for (;;) {
      fs.writeFileSync(allowances, allowed.map((p) => `${p}\n`).join(""));
      const result = run("java", [
        "harness/gates/commit-scope.java",
        changed,
        allowances,
      ]);
      if (result.status === 0) {
        return;
      }
      const match = /out-of-scope path: (.+)/.exec(result.stderr);
      if (match && !allowed.includes(match[1].trim())) {
        allowed.push(match[1].trim());
        continue;
      }
      die(
        `commit-scope gate: ${(result.stderr || result.stdout || String(result.error)).trim()}`,
      );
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
      const result = run("java", [GATE, changed, allowances]);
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

function requireRow(plan, id, title, status) {
  const row = ownRow(plan, id);
  const cells = cellsOf(row.text);
  if (
    !cells ||
    cells.length !== 4 ||
    cells[0] !== `[${id}](tickets/${id}.md)` ||
    cells[1] !== status ||
    cells[2] !== title ||
    cells[3] !== ""
  ) {
    die(
      `plan row for ${id} must be [${id}](tickets/${id}.md) | ${status} | ${title} | (empty Done on)`,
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

function manualRecordCheck(arg) {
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
  if (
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
  if (lines.slice(specs.at(-1).i).some((line) => eventPattern.test(line))) {
    die("operational events must precede SPEC CHANGE and Metrics");
  }
  for (let i = 0; i < specs.at(-1).i; i++) {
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
  const outcome = /\bOutcome: (done|failed|stopped|awaiting-human)\b/.exec(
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
    const requiredDoneEvidence = [
      [
        "ticket-branch preflight",
        (text) =>
          /ticket[- ]branch.*preflight/i.test(text) &&
          successfulEvidence(text),
      ],
      [
        "closeout readiness",
        (text) =>
          /closeout readiness/i.test(text) &&
          successfulEvidence(text),
      ],
      [
        "allowance probe",
        (text) =>
          /allowance probe/i.test(text) &&
          successfulEvidence(text),
      ],
      [
        "closeout commit-scope gate",
        (text) =>
          /closeout commit-scope gate/i.test(text) &&
          successfulEvidence(text),
      ],
      [
        "closeout commit SHA",
        (text) =>
          /\bcloseout committed? [a-f0-9]{40,64}\b/i.test(text),
      ],
      [
        "merge-message check",
        (text) =>
          /merge[- ]message check/i.test(text) &&
          successfulEvidence(text),
      ],
    ];
    let after = -1;
    for (const [label, matches] of requiredDoneEvidence) {
      const found = events.findIndex(
        (event, index) => index > after && matches(event.text),
      );
      if (found < 0) {
        die(`done record requires ordered ${label} evidence`);
      }
      after = found;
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

    for (let i = 0; i < pausedMetrics.length; i += 1) {
      const pause = pausedMetrics[i];
      const pauseIndex = pause.i;
      const spec = h2[h2.indexOf(pause) - 1];
      const nextSpec = i + 1 < pausedMetrics.length
        ? h2[h2.indexOf(pausedMetrics[i + 1]) - 1]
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
      const pauseFooter = lines
        .slice(pauseIndex + 1, nextHeading?.i ?? lines.length)
        .join("\n");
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
          event.index > pauseIndex && event.index < nextSpec.i,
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

  if (s.implementation?.sha) {
    if (!/^[a-f0-9]{40,64}$/.test(s.implementation.sha)) {
      die("tool-managed state has an invalid implementation SHA");
    }
    if (
      !new RegExp(
        `- \\d{4}-\\d\\d-\\d\\dT\\S+ implementation committed ${s.implementation.sha}\\b`,
      ).test(log)
    ) {
      die("tool-managed run log conflicts with the implementation SHA");
    }
  }

  if (s.check?.ok) {
    const attempt = s.check.attempt;
    if (
      !/^[1-9][0-9]*$/.test(String(attempt)) ||
      !new RegExp(
        `- \\d{4}-\\d\\d-\\d\\dT\\S+ check attempt ${attempt} passed \\(`,
      ).test(log)
    ) {
      die("tool-managed run log conflicts with the successful check state");
    }
  }

  if (s.status === "committed" || s.status === "closeout-committed" || s.status === "merged") {
    const handoff = fs.lstatSync(path.join(ctx.dir, "handoff-1.md"), {
      throwIfNoEntry: false,
    });
    if (!handoff?.isFile()) {
      die("tool-managed run requires a regular handoff-1.md");
    }
  }

  for (const name of fs.readdirSync(ctx.dir)) {
    if (/^(?:evaluation|handoff)-[1-9][0-9]*\.md$/.test(name)) {
      const artifact = fs.lstatSync(path.join(ctx.dir, name), {
        throwIfNoEntry: false,
      });
      if (!artifact?.isFile()) {
        die(`tool-managed run has an invalid artifact: ${name}`);
      }
    }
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
    if (
      approval.ticket !== s.ticketId ||
      approval.sha !== s.implementation?.sha ||
      approval.verdict !== "pass"
    ) {
      die("tool-managed approval conflicts with run state");
    }
  }

  if (s.status === "merged" || s.outcome === "done") {
    if (
      s.outcome !== "done" ||
      !/\bOutcome: done\b/.test(log)
    ) {
      die("tool-managed completed run requires a matching done outcome");
    }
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
  const result = run("java", gateArgs);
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
  const result = run("java", [
    "harness/gates/commit-scope.java",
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
function changedPaths(baseline) {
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
    .filter((p) => p !== PLAN)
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
  const otherPaths = changed.filter((rel) => !isLearningPath(rel));
  if (!sameSet(otherPaths, state.implementation.paths)) {
    die("implementation drift: changed paths differ from the committed implementation");
  }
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

function verifyBinding(state) {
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
  const ticket = readRegular(ticketPath(id));
  if (sha256(ticket) !== state.ticketHash) {
    die("ticket specification changed since start");
  }
  const loaded = loadProfile(ticket.toString("utf8"));
  if (!loaded || sha256(loaded.raw) !== state.profileHash) {
    die("execution profile changed since start");
  }
  if (sha256(readRegular(PLAN)) !== state.planExpectedHash) {
    die("harness/plan.md differs from the tool lifecycle change");
  }
  const expectedHead = state.implementation
    ? state.implementation.sha
    : state.baselineSha;
  if (headSha() !== expectedHead) {
    die(`HEAD is ${headSha()}, expected ${expectedHead}`);
  }
  if (gitList(["diff", "--cached", "--name-only", "-z"]).length > 0) {
    die("staged changes are present");
  }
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

function start(id) {
  validId(id);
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

  gitOk(["switch", "-c", id]);
  const second = preflight(id);
  if (!second.ok) {
    die(
      `second preflight failed on new branch ${id} (branch left in place): ${second.text}`,
    );
  }

  const stamp = now().replace(/[-:]/g, "").replace("T", "-").slice(0, 15);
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
    verifyBinding(s);
    verifyGateExtensions(s);
    const changed = changedPaths(s.baselineSha);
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
    if (nonMarkdown.some((p) => p.startsWith("backend/"))) {
      commands.push(
        { name: "backend-test", cwd: "backend", argv: ["./gradlew", "test"] },
        {
          name: "backend-checkstyle",
          cwd: "backend",
          argv: ["./gradlew", "checkstyleMain"],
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
    s.profile.checks.forEach((c, i) =>
      commands.push({ name: `profile-${i + 1}`, cwd: c.cwd, argv: c.argv }),
    );
    for (const item of commands) {
      index += 1;
      execLogged(ctx, dir, index, item);
    }

    const after = changedPaths(s.baselineSha);
    const afterTopics = committed ? verifyCommittedChanges(s, after) : [];
    if (
      !sameSet(after, changed) ||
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
      learningTopics,
      head: headSha(),
      at: now(),
      logDir: path.relative(ROOT, dir),
      changed,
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
    verifyBinding(s);
    verifyGateExtensions(s);
    if (!s.check?.ok || fingerprint() !== s.check.fingerprint) {
      die(
        "repository inputs changed since the last successful check; run check again",
      );
    }
    const changed = changedPaths(s.baselineSha);
    const pendingTopics = changed.filter(
      (rel) => LEARNING_TOPIC_RE.test(rel),
    );
    if (pendingTopics.length > 0) {
      die(
        `learning topics are closeout-only and cannot be committed as implementation: ${pendingTopics.join(", ")}`,
      );
    }
    if (!sameSet(changed, s.check.changed)) {
      die("changed paths differ from the checked set");
    }
    verifyChanged(s, changed);
    s.stage = "commit";
    save(ctx);
    const messageFile = path.join(ctx.dir, "commit-message.txt");
    fs.writeFileSync(messageFile, withTrailer(message));
    log(ctx, `staging ${changed.length} implementation paths`);
    gitOk(["add", "-A", "--", ...changed]);
    const staged = gitList([
      "diff",
      "--cached",
      "--name-only",
      "--no-renames",
      "-z",
    ]);
    if (!sameSet(staged, changed)) {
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
      s.baselineSha,
      sha,
    ]);
    if (
      parents.length !== 2 ||
      parents[1] !== s.baselineSha ||
      !sameSet(committedPaths, changed)
    ) {
      die(`commit ${sha} has an unexpected parent or path set`);
    }
    for (const rel of changed) {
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
    const fp = fingerprint();
    s.implementation = {
      sha,
      paths: changed,
      subject: gitOk(["log", "-1", "--format=%s", sha]).trim(),
      fingerprint: fp,
    };
    s.check = {
      ...s.check,
      fingerprint: fp,
      repositoryFingerprint: fp,
      learningTopics: null,
      head: sha,
      carriedFromCommit: true,
    };
    s.status = "committed";
    s.stage = "committed";
    s.failure = null;
    save(ctx);
    log(ctx, `implementation committed ${sha}`);
    console.log(
      `OK: committed ${sha} (${changed.length} paths); plan left in-progress and unstaged`,
    );
  });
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

function readApproval(ctx, arg) {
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
  if (
    !approval ||
    typeof approval !== "object" ||
    !sameSet(Object.keys(approval), ["ticket", "sha", "verdict", "reviewer"]) ||
    approval.ticket !== s.ticketId ||
    approval.sha !== s.implementation.sha ||
    approval.verdict !== "pass" ||
    approval.reviewer !== "evaluator"
  ) {
    die(
      `approval must be exactly {ticket: "${s.ticketId}", sha: "${s.implementation.sha}", verdict: "pass", reviewer: "evaluator"}`,
    );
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
      "- Implementor passes: 1 (single implementation commit)",
      `- Evaluator passes: ${s.lane === "full" ? "1 (approval supplied)" : "0 (lightweight lane: no independent evaluation required)"}`,
      `- Check passes: ${s.counts.checkPasses}`,
      `- Check failures: ${failures}`,
      "- Token figure (estimate): not collected",
      "",
    ].join("\n"),
  );
}

function closeout(runArg, approvalArg) {
  const ctx = loadRun(runArg);
  const s = ctx.state;
  const id = s.ticketId;
  guard(ctx, "closeout", () => {
    if (s.status !== "committed") {
      die(
        `closeout requires status committed; status is ${s.status}. Recover manually (see harness/commit-messages.md); no automatic recovery.`,
      );
    }
    s.stage = "closeout-verify";
    verifyBinding(s);
    verifyGateExtensions(s);
    const changed = changedPaths(s.baselineSha);
    const topics = verifyCommittedChanges(s, changed);
    const checked = checkedTopics(ctx, s);
    if (!s.check?.ok || s.check.fingerprint !== fingerprint()) {
      die("no successful check matches the current inputs; run check again");
    }
    if (s.check.head !== s.implementation.sha) {
      die("successful check is not bound to the implementation commit");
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
    const handoff = path.join(ctx.dir, "handoff-1.md");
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
          'handoff-1.md must state "Acceptance criteria reviewed: yes"; the agent owns that judgment',
        );
      }
    } else {
      if (!approvalArg) {
        die(
          "the full lane requires an approval JSON from an independent evaluator pass",
        );
      }
      readApproval(ctx, approvalArg);
      toolRecordCheck(runArg);
    }

    const open = ticketPath(id);
    const done = ticketPath(id, true);
    for (const entry of fs.readdirSync(path.join(ROOT, "harness", "tickets"), {
      withFileTypes: true,
    })) {
      if (
        entry.isFile() &&
        entry.name !== `${id}.md` &&
        entry.name.endsWith(".md") &&
        fs
          .readFileSync(
            path.join(ROOT, "harness", "tickets", entry.name),
            "utf8",
          )
          .includes(`${id}.md`)
      ) {
        die(
          `open ticket ${entry.name} links to ${id}; its link repair is not automated. Use the manual full lane.`,
        );
      }
    }
    const ticketText = readRegular(open).toString("utf8");
    const title = ticketTitle(ticketText, id);
    const plan = readRegular(PLAN).toString("utf8");
    requireRow(plan, id, title, "in-progress");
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
        "closeout would change plan bytes beyond the ticket row; use the manual full lane",
      );
    }
    const closeoutPaths = [PLAN, open, done, ...topics.map((topic) => topic.path)].sort();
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
    gitOk(["add", "-A", "--", PLAN, done, ...topics.map((t) => t.path)]);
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
      s.implementation.sha,
      closeoutSha,
    ]);
    const commitMessage = gitOk(["log", "-1", "--format=%B", closeoutSha]);
    if (
      parent.length !== 2 ||
      parent[1] !== s.implementation.sha ||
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

// ---------- entry ----------

function main(argv) {
  const [command, ...args] = argv;
  if (!command || command === "--help" || command === "-h") {
    console.log(USAGE);
    return;
  }
  const expected = {
    route: [1, 1],
    start: [1, 1],
    check: [1, 1],
    commit: [2, 2],
    "commit-staged": [1, 1],
    "manual-event": [2, 2],
    "manual-handoff-gate": [2, 2],
    "manual-manifest": [4, 4],
    "manual-status": [2, 2],
    "manual-record-check": [1, 1],
    "tool-record-check": [1, 1],
    "manual-merge-message-check": [2, 2],
    "manual-merge-check": [6, 6],
    closeout: [1, 2],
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
    commit,
    "commit-staged": commitStaged,
    "manual-event": manualEvent,
    "manual-handoff-gate": manualHandoffGate,
    "manual-manifest": manualManifest,
    "manual-status": manualStatus,
    "manual-record-check": manualRecordCheck,
    "tool-record-check": toolRecordCheck,
    "manual-merge-message-check": manualMergeMessageCheck,
    "manual-merge-check": manualMergeCheck,
    closeout,
  });
  const runScopedChanges = new Set([
    "check",
    "commit",
    "manual-event",
    "manual-handoff-gate",
    "manual-manifest",
    "manual-status",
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
