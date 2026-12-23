// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import { spawn, spawnSync } from "node:child_process";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { test } from "node:test";
import { REAL, BASE, SCRIPT, TRAILER, LIGHT, FULL, HANDOFF, env, sh, g, cli, write, fixture, ticketText, begin, state, ok, fails, manualFixture, assertValidRunTimestamp, committedFullRun, approvalFor, humanAcceptanceRecord, finalizedManualRecord, mergedManualFixture, amendmentTicketText, humanRecordText, explicitAcceptanceRecord, captureRunEvidence, fullPassCommit, multiPassCommitted, EXT_A, EXT_B, extList, extProfile, extendGate, sha256Hex, manualRunSnapshot } from "./run-ticket-test-helpers.mjs";

function shellQuote(value) {
  return `'${String(value).replace(/'/g, "'\\''")}'`;
}

function writeExecutable(file, content) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content, { mode: 0o755 });
  fs.chmodSync(file, 0o755);
}

function findRealExecutable(name) {
  for (const dir of (process.env.PATH ?? "").split(path.delimiter)) {
    if (!dir) {
      continue;
    }
    const candidate = path.join(dir, name);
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
  throw new Error(`cannot find ${name} on PATH`);
}

function createGateToolWrappers({
  dir,
  javacLog,
  javaLog,
  failFirstCompile = null,
  failMessage = "",
}) {
  const realJava = findRealExecutable("java");
  const realJavac = findRealExecutable("javac");
  fs.mkdirSync(dir, { recursive: true });
  const javacLines = [
    "#!/bin/sh",
    `printf '%s\\n' "$*" >> ${shellQuote(javacLog)}`,
  ];
  if (failFirstCompile) {
    javacLines.push(
      `case "$*" in`,
      `  *"harness/gates/handoff-complete.java"*)`,
      `    if [ ! -e ${shellQuote(failFirstCompile)} ]; then`,
      `      : > ${shellQuote(failFirstCompile)}`,
      `      printf '%s\\n' ${shellQuote(failMessage)} >&2`,
      `      exit 1`,
      `    fi`,
      `    ;;`,
      `esac`,
    );
  }
  javacLines.push(
    `if [ "$1" = "-version" ] && [ -n "$FAKE_JAVAC_VERSION" ]; then`,
    `  printf '%s\\n' "$FAKE_JAVAC_VERSION"`,
    `  exit 0`,
    `fi`,
    `exec ${shellQuote(realJavac)} "$@"`,
  );
  writeExecutable(path.join(dir, "javac"), `${javacLines.join("\n")}\n`);
  const javaLines = [
    "#!/bin/sh",
    `printf '%s\\n' "$*" >> ${shellQuote(javaLog)}`,
    `case " $* " in`,
    `  *" -version "*)`,
    `    if [ -n "$FAKE_JAVA_VERSION" ]; then`,
    `      printf '%s\\n' "$FAKE_JAVA_VERSION" >&2`,
    `      exit 0`,
    `    fi`,
    `    ;;`,
    `esac`,
    `exec ${shellQuote(realJava)} "$@"`,
  ];
  writeExecutable(path.join(dir, "java"), `${javaLines.join("\n")}\n`);
  return { realJava, realJavac };
}

function runCli(fx, envOverride, args) {
  const result = spawnSync(process.execPath, [SCRIPT, ...args], {
    cwd: fx,
    encoding: "utf8",
    env: { ...env, ...envOverride },
  });
  return {
    status: result.status,
    out: (result.stdout ?? "") + (result.stderr ?? ""),
    stdout: result.stdout ?? "",
  };
}

function startWithEnv(fx, envOverride, id = "Dev-T1") {
  const result = runCli(fx, envOverride, ["start", id]);
  ok(result);
  const match = /^run: (.+)$/m.exec(result.stdout);
  assert.ok(match, result.out);
  return match[1];
}

function runCliAsync(fx, envOverride, args) {
  return new Promise((resolve) => {
    const child = spawn(process.execPath, [SCRIPT, ...args], {
      cwd: fx,
      env: { ...env, ...envOverride },
      stdio: ["ignore", "pipe", "pipe"],
    });
    let out = "";
    child.stdout.setEncoding("utf8");
    child.stderr.setEncoding("utf8");
    child.stdout.on("data", (data) => {
      out += data;
    });
    child.stderr.on("data", (data) => {
      out += data;
    });
    child.on("error", (error) => {
      resolve({ status: null, out: `${out}${error.message}`, stdout: "" });
    });
    child.on("close", (status) => {
      resolve({ status, out, stdout: out });
    });
  });
}

function gateTempRoot() {
  return fs.mkdtempSync(path.join(BASE, "gate-cache-"));
}

function gateCacheRoot(tmp) {
  return path.join(tmp, "flightlog-gate-cache");
}

function cacheEntries(tmp) {
  const root = gateCacheRoot(tmp);
  return fs.existsSync(root) ? fs.readdirSync(root) : [];
}

function logLines(logPath, needle) {
  if (!fs.existsSync(logPath)) {
    return [];
  }
  return fs
    .readFileSync(logPath, "utf8")
    .split("\n")
    .filter((line) => line.includes(needle));
}

const COMMIT_SCOPE_LOG = "harness/runs/commit-scope-calls.log";

function javaStringLiteral(value) {
  return JSON.stringify(value);
}

function gateCallRecorderSource(logRel) {
  return `
    private static void recordGateCall(String[] args) throws IOException {
        Path log = Path.of(${javaStringLiteral(logRel)});
        Files.createDirectories(log.getParent());
        StringBuilder record = new StringBuilder("CALL ").append(args.length).append('\\n');
        for (String arg : args) {
            record.append("ARG ").append(arg).append('\\n');
        }
        for (int i = 0; i < args.length; i++) {
            if (args[i].startsWith("--")) {
                continue;
            }
            Path file = Path.of(args[i]);
            String data = Files.isRegularFile(file)
                ? java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(file))
                : "-";
            record.append("DATA ").append(i).append(' ').append(data).append('\\n');
        }
        Files.writeString(
            log,
            record.toString(),
            StandardOpenOption.CREATE,
            StandardOpenOption.APPEND
        );
    }
`;
}

// Derives the fixture gate from the real gate source with one logging statement in main.
function loggingCommitScopeSource(logRel = COMMIT_SCOPE_LOG) {
  const source = fs.readFileSync(
    path.join(REAL, "harness", "gates", "commit-scope.java"),
    "utf8",
  );
  const anchor = "    public static void main(String[] args) throws Exception {\n";
  assert.ok(source.includes(anchor), "commit-scope main anchor");
  const logged = source.replace(
    anchor,
    `${anchor}        recordGateCall(args);\n`,
  );
  const end = logged.lastIndexOf("}");
  return `${logged.slice(0, end)}${gateCallRecorderSource(logRel)}}\n`;
}

function scriptedCommitScopeSource({
  report = { status: 0, stdout: "OK: commit scope clean\n", stderr: "" },
  confirm = { status: 0, stdout: "OK: commit scope clean\n", stderr: "" },
  logRel = COMMIT_SCOPE_LOG,
} = {}) {
  return `import java.io.IOException;
import java.nio.file.*;

class CommitScope {
    public static void main(String[] args) throws Exception {
        recordGateCall(args);
        boolean reportMode = args.length > 0 && args[0].equals("--report-out-of-scope");
        int status = reportMode ? ${report.status} : ${confirm.status};
        System.out.print(
            reportMode ? ${javaStringLiteral(report.stdout)} : ${javaStringLiteral(confirm.stdout)}
        );
        System.err.print(
            reportMode ? ${javaStringLiteral(report.stderr)} : ${javaStringLiteral(confirm.stderr)}
        );
        if (status != 0) {
            System.exit(status);
        }
    }
${gateCallRecorderSource(logRel)}}
`;
}

function readGateCalls(fx, logRel = COMMIT_SCOPE_LOG) {
  const logPath = path.join(fx, logRel);
  if (!fs.existsSync(logPath)) {
    return [];
  }
  const calls = [];
  let current = null;
  for (const line of fs.readFileSync(logPath, "utf8").split("\n")) {
    if (line === "") {
      continue;
    }
    if (line.startsWith("CALL ")) {
      current = { args: [], data: {} };
      calls.push(current);
    } else if (line.startsWith("ARG ")) {
      current.args.push(line.slice(4));
    } else if (line.startsWith("DATA ")) {
      const rest = line.slice(5);
      const space = rest.indexOf(" ");
      const index = Number(rest.slice(0, space));
      const data = rest.slice(space + 1);
      current.data[current.args[index]] =
        data === "-" ? null : Buffer.from(data, "base64").toString("utf8");
    }
  }
  return calls;
}

function assertStartRejectedCleanly(fx, envOverride, pattern) {
  const result = runCli(fx, envOverride, ["start", "Dev-T1"]);
  fails(result, pattern);
  assert.equal(g(fx, "branch", "--show-current"), "main");
  assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  const runs = path.join(fx, "harness", "runs");
  const entries = fs.existsSync(runs)
    ? fs
        .readdirSync(runs)
        .filter((name) => name !== path.basename(COMMIT_SCOPE_LOG))
    : [];
  assert.deepEqual(entries, []);
  assert.equal(g(fx, "status", "--porcelain", "--untracked-files=all"), "");
  return result;
}

function manualFixtureWithGates(gateOverrides) {
  const fx = fixture({
    ticket: ticketText("Dev-T1", "First", undefined),
    gateOverrides,
  });
  g(fx, "switch", "-q", "-c", "Dev-T1");
  const run = "harness/runs/Dev-T1-20261203-1250";
  write(fx, `${run}/run.log`, "# Manual run\n\n");
  write(fx, `${run}/allowances.txt`, "README.md\n");
  return { fx, run };
}

function fixtureFiles(dir) {
  const files = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === ".git") {
      continue;
    }
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      files.push(...fixtureFiles(full));
    } else {
      files.push(full);
    }
  }
  return files;
}

function customHandoffGate(token, label) {
  return `class HandoffComplete {
  public static void main(String[] args) {
    System.out.println("OK: ${label} ${token}");
  }
}
`;
}

test("tool record check validates complete full-lane run artifacts", () => {
  const { fx, run, implementation } = committedFullRun();
  ok(cli(fx, "tool-record-check", run));

  fs.unlinkSync(path.join(fx, `${run}/handoff-1.md`));
  fails(cli(fx, "tool-record-check", run), /regular handoff-1\.md/);

  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(
    fx,
    `${run}/run.log`,
    fs
      .readFileSync(path.join(fx, `${run}/run.log`), "utf8")
      .replace(implementation, "0".repeat(40)),
  );
  fails(cli(fx, "tool-record-check", run), /implementation SHA/);
});

test("tool record check validates ordered Orchestrator event bullets", () => {
  const { fx, run, implementation } = committedFullRun();
  const logPath = path.join(fx, `${run}/run.log`);
  const original = fs.readFileSync(logPath, "utf8");
  const lines = original.split("\n");
  const eventLine = (pattern) => lines.find((line) => pattern.test(line));
  const without = (pattern) =>
    lines.filter((line) => !pattern.test(line)).join("\n");
  const changeExit = (gate) =>
    original.replace(
      new RegExp(`(${gate} gate pass 1:[^\\n]*?)exit 0`),
      "$1exit 1",
    );
  const textOf = (line) => line.replace(/^- \S+ /, "");
  const dispatched = eventLine(/Implementor dispatched pass 1/);
  const returned = eventLine(/Implementor returned pass 1 commit/);
  const handoffGate = eventLine(/handoff-completeness gate pass 1/);
  const scopeGate = eventLine(/commit-scope gate pass 1/);
  const verdict = eventLine(/Evaluator verdict/);
  const movedDispatch =
    `${without(/Implementor dispatched pass 1/).trimEnd()}\n` +
    `- 2099-01-01T00:00:00+00:00 ${textOf(dispatched)}\n`;
  const commit = eventLine(/implementation committed/);
  const commitStamp = commit.split(" ")[1];
  const dispatchAfterCommit = lines
    .filter((line) => !/Implementor dispatched pass 1/.test(line))
    .flatMap((line) =>
      line === commit
        ? [line, `- ${commitStamp} ${textOf(dispatched)}`]
        : [line],
    )
    .join("\n");
  const lateGates =
    `${without(/(?:handoff-completeness|commit-scope) gate pass 1/).trimEnd()}\n` +
    `- 2099-01-01T00:00:00+00:00 ${textOf(handoffGate)}\n` +
    `- 2099-01-01T00:00:00+00:00 ${textOf(scopeGate)}\n`;
  const lateCorrection =
    `${without(/Evaluator verdict/).trimEnd()}\n` +
    `- 2099-01-01T00:00:00+00:00 ${textOf(verdict)}; late-logged correction\n`;
  const cases = [
    [without(/Implementor dispatched pass 1/), /Implementor dispatched pass bullet/],
    [movedDispatch, /Implementor returned pass commit bullet/],
    [
      dispatchAfterCommit,
      /Implementor dispatched pass 1 bullet before implementation committed/,
    ],
    [without(/Implementor returned pass 1 commit/), /Implementor returned pass commit bullet/],
    [
      original.replace(
        `Implementor returned pass 1 commit ${implementation}`,
        `Implementor returned pass 1 commit ${"0".repeat(40)}`,
      ),
      /Implementor returned pass commit bullet/,
    ],
    [without(/handoff-completeness gate pass 1/), /passing handoff-completeness gate pass bullet/],
    [changeExit("handoff-completeness"), /passing handoff-completeness gate pass bullet/],
    [without(/commit-scope gate pass 1/), /passing commit-scope gate pass bullet/],
    [changeExit("commit-scope"), /passing commit-scope gate pass bullet/],
    [without(/Evaluator dispatched pass 1/), /Evaluator dispatched bullet/],
    [
      original.replace(
        /(Evaluator dispatched pass 1[^\n]*?)evaluation-1\.md/,
        "$1evaluation-2.md",
      ),
      /Evaluator dispatched bullet/,
    ],
    [lateGates, /Evaluator dispatched bullet/],
    [without(/Evaluator verdict/), /Evaluator verdict bullet/],
    [
      original.replace(
        "Evaluator verdict pass pass 1",
        "Evaluator verdict maybe pass 1",
      ),
      /Evaluator verdict bullet/,
    ],
    [
      original.replace(
        /(Evaluator verdict pass pass 1[^\n]*?)evaluation-1\.md/,
        "$1evaluation-2.md",
      ),
      /Evaluator verdict bullet/,
    ],
    [lateCorrection, /Evaluator verdict bullet/],
  ];
  for (const [changed, error] of cases) {
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "tool-record-check", run), error);
  }
  write(fx, `${run}/run.log`, original);
  ok(cli(fx, "tool-record-check", run));
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
});

test("tool record check enforces ordered single-bullet timestamps without mutation", () => {
  const { fx, run } = committedFullRun();
  const logPath = path.join(fx, `${run}/run.log`);
  const statePath = path.join(fx, `${run}/state.json`);
  const originalLog = fs.readFileSync(logPath, "utf8");
  const originalState = fs.readFileSync(statePath);
  const originalHead = g(fx, "rev-parse", "HEAD");
  const originalStatus = g(fx, "status", "--porcelain");
  const assertUnchanged = (expectedLog) => {
    assert.equal(fs.readFileSync(logPath, "utf8"), expectedLog);
    assert.ok(fs.readFileSync(statePath).equals(originalState));
    assert.equal(g(fx, "rev-parse", "HEAD"), originalHead);
    assert.equal(g(fx, "status", "--porcelain"), originalStatus);
  };

  const accepted = `${originalLog}- 2099-01-01T00:00:00+00:00 equal operational timestamp\n- 2099-01-01T00:00:00+00:00 equal operational timestamp again\n- 2099-01-01T00:00:01+00:00 later operational timestamp\n`;
  write(fx, `${run}/run.log`, accepted);
  ok(cli(fx, "tool-record-check", run));
  assert.equal(fs.readFileSync(logPath, "utf8"), accepted);

  for (const [changed, error] of [
    [
      `${originalLog}- 2000-01-01T00:00:00+00:00 out of order correction\n`,
      /out of order/,
    ],
    [originalLog.replace(/^- /m, "* "), /single Markdown bullet/],
    [originalLog.replace(/^- /m, "  - "), /single Markdown bullet/],
    [originalLog.replace(/^- /m, ""), /single Markdown bullet/],
    [
      `${originalLog}- 2026-02-30T12:00:00+01:00 invalid timestamp\n`,
      /invalid run timestamp/,
    ],
  ]) {
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "tool-record-check", run), error);
    assertUnchanged(changed);
  }
  write(fx, `${run}/run.log`, originalLog);
  ok(cli(fx, "tool-record-check", run));
});

test("tool record check rejects an out-of-order bullet before closeout", () => {
  const { fx, run, implementation } = committedFullRun();
  fs.appendFileSync(
    path.join(fx, `${run}/run.log`),
    "- 2000-01-01T00:00:00+00:00 out of order operational bullet\n",
  );
  const approval = approvalFor(fx, run, implementation);
  fails(cli(fx, "closeout", run, approval), /out of order/);
  assert.equal(g(fx, "rev-parse", "HEAD"), implementation);
  assert.equal(state(fx, run).outcome, undefined);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
});

test("manual record check validates counts and ordered evidence without rewriting a finalized log", () => {
  const { fx, run } = manualFixture();
  const content = finalizedManualRecord(fx, run);
  write(fx, `${run}/run.log`, content);
  write(fx, `${run}/heartbeat`, "retained heartbeat\n");
  const head = g(fx, "rev-parse", "HEAD");
  const status = g(fx, "status", "--porcelain");
  ok(cli(fx, "manual-record-check", run));
  assert.equal(fs.readFileSync(path.join(fx, run, "run.log"), "utf8"), content);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8"),
    "retained heartbeat\n",
  );
  assert.equal(g(fx, "rev-parse", "HEAD"), head);
  assert.equal(g(fx, "status", "--porcelain"), status);
  const rechecked = content.replace(
    "- 2026-12-03T12:06:00",
    "- 2026-12-03T12:05:30+01:00 commit-scope gate pass 1; exit 0\n- 2026-12-03T12:06:00",
  );
  write(fx, `${run}/run.log`, rechecked);
  ok(cli(fx, "manual-record-check", run));
});

test("manual done records require the ordered closeout evidence", () => {
  const { fx, run } = manualFixture();
  const valid = finalizedManualRecord(fx, run);
  write(fx, `${run}/run.log`, valid);
  ok(cli(fx, "manual-record-check", run));

  for (const [changed, error] of [
    [
      valid.replace("- 2026-12-03T12:05:10+01:00 ticket-branch preflight passed\n", ""),
      /ticket-branch preflight evidence/,
    ],
    [
      valid.replace("- 2026-12-03T12:05:12+01:00 allowance probe passed\n", ""),
      /allowance probe evidence/,
    ],
    [
      valid.replace(
        "- 2026-12-03T12:05:13+01:00 closeout commit-scope gate passed; exit 0",
        "- 2026-12-03T12:05:13+01:00 closeout commit-scope gate passed; exit 1",
      ),
      /closeout commit-scope gate evidence/,
    ],
    [
      valid.replace(
        "- 2026-12-03T12:05:14+01:00 closeout committed ",
        "- 2026-12-03T12:05:14+01:00 closeout committed none # ",
      ),
      /closeout commit SHA evidence/,
    ],
    [
      valid
        .replace(
          "- 2026-12-03T12:05:10+01:00 ticket-branch preflight passed",
          "- 2026-12-03T12:05:10+01:00 closeout readiness passed",
        )
        .replace(
          "- 2026-12-03T12:05:11+01:00 closeout readiness passed",
          "- 2026-12-03T12:05:11+01:00 ticket-branch preflight passed",
        ),
      /closeout readiness evidence/,
    ],
  ]) {
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "manual-record-check", run), error);
    assert.equal(fs.readFileSync(path.join(fx, `${run}/run.log`), "utf8"), changed);
  }
});

test("manual done records accept the allowance probe before closeout readiness", () => {
  const { fx, run } = manualFixture();
  const valid = finalizedManualRecord(fx, run);
  const probeFirst = valid
    .replace(
      "- 2026-12-03T12:05:11+01:00 closeout readiness passed",
      "- 2026-12-03T12:05:11+01:00 allowance probe passed",
    )
    .replace(
      "- 2026-12-03T12:05:12+01:00 allowance probe passed",
      "- 2026-12-03T12:05:12+01:00 closeout readiness passed",
    );
  write(fx, `${run}/run.log`, probeFirst);
  ok(cli(fx, "manual-record-check", run));

  const probeAfterGate = valid
    .replace("- 2026-12-03T12:05:12+01:00 allowance probe passed\n", "")
    .replace(
      "- 2026-12-03T12:05:14+01:00 closeout committed",
      "- 2026-12-03T12:05:13+01:00 allowance probe passed\n- 2026-12-03T12:05:14+01:00 closeout committed",
    );
  write(fx, `${run}/run.log`, probeAfterGate);
  fails(cli(fx, "manual-record-check", run), /closeout commit-scope gate evidence/);
});

test("manual record check accepts a same-folder paused-footer continuation", () => {
  const { fx, run } = manualFixture();
  const sha = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  write(fx, `${run}/human-acceptance.md`, humanAcceptanceRecord());
  const pause = `# Manual run

- 2026-12-03T12:00:00+01:00 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:01:00+01:00 Implementor returned pass 1 commit ${sha}
- 2026-12-03T12:02:00+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:03:00+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:04:00+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:00+01:00 Evaluator verdict awaiting-human 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:30+01:00 Human accepted; Outcome: awaiting-human

## SPEC CHANGE

None

## Metrics (paused at 2026-12-03T12:05:30+01:00)

- Implementor passes: 1
- Revise cycles: 0
- Evaluator passes: 1
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:05:30+01:00
- Token usage: estimate 1000

- 2026-12-03T12:06:00+01:00 Human decision continued the same run
- 2026-12-03T12:06:30+01:00 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:07:00+01:00 Implementor returned pass 1 commit ${sha}
- 2026-12-03T12:08:00+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:09:00+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:10:00+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:11:00+01:00 Evaluator verdict pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:11:10+01:00 ticket-branch preflight passed
- 2026-12-03T12:11:11+01:00 closeout readiness passed
- 2026-12-03T12:11:12+01:00 allowance probe passed
- 2026-12-03T12:11:13+01:00 closeout commit-scope gate passed; exit 0
- 2026-12-03T12:11:14+01:00 closeout committed ${sha}
- 2026-12-03T12:11:15+01:00 merge-message check passed
- 2026-12-03T12:12:00+01:00 Outcome: done

## SPEC CHANGE

None

## Metrics

- Implementor passes: 1
- Revise cycles: 0
- Evaluator passes: 1
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:12:00+01:00
- Token usage: estimate 1000
`;
  write(fx, `${run}/run.log`, pause);
  ok(cli(fx, "manual-record-check", run));
  for (const [label, malformed] of [
    ["bad paused heading", pause.replace("## Metrics (paused at 2026-12-03T12:05:30+01:00)", "## Metrics (paused at bad)")],
    ["invalid final outcome", pause.replace("- 2026-12-03T12:12:00+01:00 Outcome: done", "- 2026-12-03T12:12:00+01:00 Outcome: finished")],
    ["missing human decision", pause.replace("- 2026-12-03T12:06:00+01:00 Human decision continued the same run", "- 2026-12-03T12:06:00+01:00 Continuation text omitted")],
    ["missing post-pause dispatch", pause.replace(/- [^\n]*Implementor dispatched pass 1[^\n]*\n/, "")],
    ["malformed paused end", pause.replace("- End timestamp: 2026-12-03T12:05:30+01:00", "- End timestamp: 2026-12-03T12:06:00+01:00")],
    ["wrong prior outcome", pause.replace("- 2026-12-03T12:05:30+01:00 Human accepted; Outcome: awaiting-human", "- 2026-12-03T12:05:30+01:00 Outcome: stopped")],
  ]) {
    write(fx, `${run}/run.log`, malformed);
    const result = cli(fx, "manual-record-check", run);
    assert.notEqual(result.status, 0, `malformed continuation passed: ${label}`);
  }
});

test("manual record check validates multiple numbered pauses and only post-response passes", () => {
  const { fx, run } = manualFixture();
  const sha = g(fx, "rev-parse", "HEAD");
  for (let pass = 1; pass <= 3; pass += 1) {
    write(fx, `${run}/handoff-${pass}.md`, HANDOFF);
    write(fx, `${run}/evaluation-${pass}.md`, "Pass\n");
  }
  write(fx, `${run}/human-acceptance.md`, humanAcceptanceRecord());
  write(
    fx,
    `${run}/human-acceptance-2.md`,
    humanAcceptanceRecord("human-acceptance.md"),
  );
  const log = `# Manual run

- 2026-12-03T12:00:00+01:00 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:01:00+01:00 Implementor returned pass 1 commit ${sha}
- 2026-12-03T12:02:00+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:03:00+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:04:00+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:00+01:00 Evaluator verdict awaiting-human 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:05:30+01:00 Human acceptance; Outcome: awaiting-human

## SPEC CHANGE

First pause.

## Metrics (paused at 2026-12-03T12:05:30+01:00)

- Implementor passes: 1 (before first pause)
- Revise cycles: 0 (before first pause)
- Evaluator passes: 1 (before first pause)
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:05:30+01:00
- Token usage: estimate 1000

- 2026-12-03T12:06:00+01:00 Human decision continued after the first pause
- 2026-12-03T12:06:30+01:00 Implementor dispatched pass 2; artifact ${run}/handoff-2.md
- 2026-12-03T12:07:00+01:00 Implementor returned pass 2 commit ${sha}
- 2026-12-03T12:07:30+01:00 handoff-completeness gate pass 2; exit 0
- 2026-12-03T12:08:00+01:00 commit-scope gate pass 2; exit 0
- 2026-12-03T12:08:30+01:00 Evaluator dispatched pass 2; artifact ${run}/evaluation-2.md
- 2026-12-03T12:09:00+01:00 Evaluator verdict awaiting-human 2; artifact ${run}/evaluation-2.md
- 2026-12-03T12:09:30+01:00 Owner response; Outcome: awaiting-human

## SPEC CHANGE

Second pause.

## Metrics (paused at 2026-12-03T12:09:30+01:00)

- Implementor passes: 2 (passes dispatched so far)
- Revise cycles: 1 (revision dispatched)
- Evaluator passes: 2 (passes dispatched so far)
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:09:30+01:00
- Token usage: estimate 2000

- 2026-12-03T12:10:00+01:00 Human decision continued after the second pause
- 2026-12-03T12:10:30+01:00 Implementor dispatched pass 3; artifact ${run}/handoff-3.md
- 2026-12-03T12:11:00+01:00 Implementor returned pass 3 commit ${sha}
- 2026-12-03T12:11:30+01:00 handoff-completeness gate pass 3; exit 0
- 2026-12-03T12:12:00+01:00 commit-scope gate pass 3; exit 0
- 2026-12-03T12:12:30+01:00 Evaluator dispatched pass 3; artifact ${run}/evaluation-3.md
- 2026-12-03T12:13:00+01:00 Evaluator verdict pass 3; artifact ${run}/evaluation-3.md
- 2026-12-03T12:13:10+01:00 ticket-branch preflight passed
- 2026-12-03T12:13:11+01:00 closeout readiness passed
- 2026-12-03T12:13:12+01:00 allowance probe passed
- 2026-12-03T12:13:13+01:00 closeout commit-scope gate passed; exit 0
- 2026-12-03T12:13:14+01:00 closeout committed ${sha}
- 2026-12-03T12:13:15+01:00 merge-message check passed
- 2026-12-03T12:14:00+01:00 Outcome: done

## SPEC CHANGE

Final change.

## Metrics

- Implementor passes: 3
- Revise cycles: 2
- Evaluator passes: 3
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:14:00+01:00
- Token usage: estimate 3000
`;
  write(fx, `${run}/run.log`, log);
  ok(cli(fx, "manual-record-check", run));

  fs.unlinkSync(path.join(fx, `${run}/human-acceptance-2.md`));
  fails(
    cli(fx, "manual-record-check", run),
    /one numbered human-acceptance record/,
  );
  write(
    fx,
    `${run}/human-acceptance-2.md`,
    humanAcceptanceRecord("not-the-prior-record.md"),
  );
  fails(cli(fx, "manual-record-check", run), /malformed pause record/);
});

test("manual record check accepts gate-label capitalization but rejects a wrong gate, pass or result", () => {
  const { fx, run } = manualFixture();
  const content = finalizedManualRecord(fx, run).replace(
    "handoff-completeness gate pass 1",
    "Handoff-completeness gate Pass 1",
  );
  write(fx, `${run}/run.log`, content);
  ok(cli(fx, "manual-record-check", run));

  for (const [changed, error] of [
    [
      content.replace(
        "Handoff-completeness gate Pass 1",
        "Handoff-complete gate Pass 1",
      ),
      /subsequent handoff-completeness gate bullet/,
    ],
    [
      content.replace("gate Pass 1; exit 0", "gate Pass 2; exit 0"),
      /subsequent handoff-completeness gate bullet/,
    ],
    [
      content.replace("gate Pass 1; exit 0", "gate Pass 1; exit 1"),
      /preceding successful handoff-completeness evidence/,
    ],
  ]) {
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "manual-record-check", run), error);
  }
});

test("manual record check rejects stale counts, missing events, malformed footers and symlinked artifacts", () => {
  const { fx, run } = manualFixture();
  const content = finalizedManualRecord(fx, run);
  for (const [before, after, error] of [
    ["Evaluator passes: 1", "Evaluator passes: 2", /count does not match/],
    ["Evaluator dispatched", "Reviewer dispatched", /ordered dispatch/],
    ["handoff-completeness", "other-gate", /handoff-completeness gate bullet/],
    [
      "commit-scope gate pass 1; exit 0",
      "commit-scope gate pass 1; exit 1",
      /preceding successful/,
    ],
    ["2026-12-03T12:04:00", "2026-12-03T12:00:00", /out of order/],
    ["- 2026-12-03T12:04:00", "2026-12-03T12:04:00", /single Markdown bullet/],
    [
      "- 2026-12-03T12:04:00",
      "  - 2026-12-03T12:04:00",
      /single Markdown bullet/,
    ],
    ["Outcome: done", "finished", /explicit Outcome/],
    ["## SPEC CHANGE", "## Other", /SPEC CHANGE/],
    ["estimate 1000", "1000", /labelled estimate/],
    ["2026-12-03T12:06:00", "2026-02-30T12:06:00", /invalid run timestamp/],
    ["## Metrics", "## Metrics (paused at timestamp)", /invalid paused Metrics|single-segment/],
  ]) {
    const changed = content.replace(before, after);
    write(fx, `${run}/run.log`, changed);
    fails(cli(fx, "manual-record-check", run), error);
    assert.equal(
      fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
      changed,
    );
  }
  write(fx, `${run}/run.log`, content);
  fs.unlinkSync(path.join(fx, run, "evaluation-1.md"));
  fs.symlinkSync("handoff-1.md", path.join(fx, run, "evaluation-1.md"));
  fails(cli(fx, "manual-record-check", run), /symlinked pass artifact/);
});

test("manual record check accepts a pre-dispatch stop and rejects events after its footer", () => {
  const { fx, run } = manualFixture();
  const content = `# Stopped run

- 2026-12-03T12:00:00Z scope readiness failed; Outcome: stopped

## SPEC CHANGE

None

## Metrics

- Implementor passes: 0
- Revise cycles: 0
- Evaluator passes: 0
- Start: 2026-12-03T12:00:00Z
- End: 2026-12-03T12:00:00Z
- Token figure (estimate): not collected
`;
  write(fx, `${run}/run.log`, content);
  ok(cli(fx, "manual-record-check", run));
  write(
    fx,
    `${run}/run.log`,
    `${content}\n- 2026-12-03T12:01:00Z late event\n`,
  );
  fails(cli(fx, "manual-record-check", run), /events must precede/);
});

test("manual merge check verifies pinned topology, tree, message and trailers without mutation", () => {
  const { fx, run, args, merge, baseline, message } = mergedManualFixture();
  const before = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  ok(cli(fx, ...args));
  assert.equal(g(fx, "rev-parse", "HEAD"), merge);
  assert.equal(g(fx, "status", "--porcelain"), "");
  assert.equal(fs.readFileSync(path.join(fx, run, "run.log"), "utf8"), before);

  write(
    fx,
    `${run}/merge-message.txt`,
    message.replace("No user-facing", "Different"),
  );
  fails(cli(fx, ...args), /reviewed message do not match/);
  for (const invalid of [
    message.replace(
      "## What's changed",
      "## Release notes\n\n## What's changed",
    ),
    message.replace(
      "## What's changed",
      "# Release notes\n\n## What's changed",
    ),
  ]) {
    write(fx, `${run}/merge-message.txt`, invalid);
    fails(cli(fx, ...args), /first release-note heading/);
  }
  write(fx, `${run}/merge-message.txt`, message);
  const wrongBaseline = [...args];
  wrongBaseline[3] = args[4];
  fails(cli(fx, ...wrongBaseline), /parents, ancestry/);
  const abbreviated = [...args];
  abbreviated[3] = baseline.slice(0, 7);
  fails(cli(fx, ...abbreviated), /full commit SHAs/);
  write(fx, "unexpected.txt", "unexpected\n");
  fails(cli(fx, ...args), /clean checkout/);
  fs.unlinkSync(path.join(fx, "unexpected.txt"));
  g(fx, "branch", "-f", "Dev-T1", baseline);
  fails(cli(fx, ...args), /pinned branch tips/);
});

test("manual merge message check validates structure without changing Git or run records", () => {
  const { fx, run, message } = mergedManualFixture();
  const before = {
    head: g(fx, "rev-parse", "HEAD"),
    status: g(fx, "status", "--porcelain"),
    log: fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    heartbeat: fs.existsSync(path.join(fx, run, "heartbeat"))
      ? fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8")
      : null,
  };
  ok(cli(fx, "manual-merge-message-check", run, "merge-message.txt"));
  assert.equal(g(fx, "rev-parse", "HEAD"), before.head);
  assert.equal(g(fx, "status", "--porcelain"), before.status);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    before.log,
  );
  assert.equal(
    fs.existsSync(path.join(fx, run, "heartbeat"))
      ? fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8")
      : null,
    before.heartbeat,
  );

  for (const invalid of [
    message.replace("Merge Dev-T1", "Merge Dev-T2"),
    message.replace(
      "## What's changed",
      "## Release notes\n\n## What's changed",
    ),
    message.replace(
      "## What's changed",
      "# Release notes\n\n## What's changed",
    ),
    message.replace(`\n\n${TRAILER}\n`, "\n"),
  ]) {
    write(fx, `${run}/merge-message.txt`, invalid);
    fails(
      cli(fx, "manual-merge-message-check", run, "merge-message.txt"),
      /reviewed merge message requires/,
    );
  }
  write(fx, `${run}/merge-message.txt`, message);
  fails(
    cli(fx, "manual-merge-message-check", run, "../message.txt"),
    /run-local message filename/,
  );
  fs.symlinkSync("merge-message.txt", path.join(fx, run, "linked-message.txt"));
  fails(
    cli(fx, "manual-merge-message-check", run, "linked-message.txt"),
    /symlink/i,
  );
});

test("manual merge check rejects missing trailers and escaped or symlinked message files", () => {
  const { fx, run, args } = mergedManualFixture({ missingTrailer: true });
  fails(cli(fx, ...args), /without the required Co-authored-by/);
  fails(
    cli(fx, ...args.slice(0, -1), "../message.txt"),
    /run-local message filename/,
  );
  fs.symlinkSync("merge-message.txt", path.join(fx, run, "linked-message.txt"));
  fails(cli(fx, ...args.slice(0, -1), "linked-message.txt"), /symlink/i);
});

test("manual merge checks accept a valid continuation record and reject final or malformed records", () => {
  const { fx, run, args, message } = mergedManualFixture();
  const continued = `# Manual run

- 2026-12-03T12:00:00+01:00 Evaluator verdict awaiting-human 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:01:00+01:00 Outcome: awaiting-human

## SPEC CHANGE

None

## Metrics (paused at 2026-12-03T12:01:00+01:00)

- Implementor passes: 1
- Revise cycles: 0
- Evaluator passes: 1
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:01:00+01:00
- Token usage: estimate 1000

- 2026-12-03T12:02:00+01:00 Human decision continued the same run
- 2026-12-03T12:02:30+01:00 Implementor dispatched pass 1; artifact ${run}/handoff-1.md
- 2026-12-03T12:02:45+01:00 Implementor returned pass 1 commit ${args[4]}
- 2026-12-03T12:02:50+01:00 handoff-completeness gate pass 1; exit 0
- 2026-12-03T12:02:55+01:00 commit-scope gate pass 1; exit 0
- 2026-12-03T12:02:58+01:00 Evaluator dispatched pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:03:00+01:00 Evaluator verdict pass 1; artifact ${run}/evaluation-1.md
- 2026-12-03T12:03:10+01:00 ticket-branch preflight passed
- 2026-12-03T12:03:11+01:00 closeout readiness passed
- 2026-12-03T12:03:12+01:00 allowance probe passed
- 2026-12-03T12:03:13+01:00 closeout commit-scope gate passed; exit 0
- 2026-12-03T12:03:14+01:00 closeout committed ${args[4]}
- 2026-12-03T12:03:15+01:00 merge-message check passed
- 2026-12-03T12:04:00+01:00 Outcome: done

## SPEC CHANGE

None

## Metrics

- Implementor passes: 1
- Revise cycles: 0
- Evaluator passes: 1
- Start timestamp: 2026-12-03T12:00:00+01:00
- End timestamp: 2026-12-03T12:04:00+01:00
- Token usage: estimate 1000
`;
  write(fx, `${run}/run.log`, continued);
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  write(fx, `${run}/human-acceptance.md`, humanAcceptanceRecord());
  ok(cli(fx, "manual-merge-message-check", run, "merge-message.txt"));
  ok(cli(fx, ...args));

  write(
    fx,
    `${run}/run.log`,
    continued.replace("- 2026-12-03T12:04:00+01:00 Outcome: done", "- 2026-12-03T12:04:00+01:00 Outcome: stopped"),
  );
  fails(cli(fx, "manual-merge-message-check", run, "merge-message.txt"), /final done outcome/);

  const footerStart = continued.lastIndexOf(
    "\n## SPEC CHANGE\n\nNone\n\n## Metrics\n",
  );
  const preFooter = continued.slice(0, footerStart + 1);
  write(fx, `${run}/run.log`, preFooter);
  ok(cli(fx, "manual-merge-message-check", run, "merge-message.txt"));
  ok(cli(fx, ...args));

  write(
    fx,
    `${run}/run.log`,
    preFooter.replace("paused at 2026-12-03T12:01:00+01:00", "paused at not-a-time"),
  );
  fails(
    cli(fx, "manual-merge-message-check", run, "merge-message.txt"),
    /invalid paused Metrics timestamp/,
  );

  write(
    fx,
    `${run}/run.log`,
    continued.replace(
      "\n## SPEC CHANGE\n\nNone\n\n## Metrics\n",
      "\n## SPEC CHANGE\n\n\n## Metrics\n",
    ),
  );
  fails(
    cli(fx, "manual-merge-message-check", run, "merge-message.txt"),
    /nonempty final SPEC CHANGE/,
  );
});

test("manual merge check rejects a clean merge whose tree differs from the accepted ticket tip", () => {
  const { fx, args } = mergedManualFixture({ changedMergeTree: true });
  assert.equal(g(fx, "status", "--porcelain"), "");
  fails(cli(fx, ...args), /parents, ancestry, tree or reviewed message/);
});

test("manual events append a timestamp and update the heartbeat without altering a finalized log", () => {
  const { fx, run } = manualFixture();
  ok(cli(fx, "manual-event", run, "Evaluator dispatched pass 1"));
  const log = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  const heartbeat = fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8");
  assert.match(log, /- \d{4}-\d\d-\d\dT.* Evaluator dispatched pass 1\n$/);
  assert.ok(log.endsWith(`- ${heartbeat}`));
  fails(cli(fx, "manual-event", run, "two\nlines"), /one non-empty line/);
  fs.appendFileSync(path.join(fx, run, "run.log"), "\n## Metrics\n");
  fails(cli(fx, "manual-event", run, "late event"), /no final footer/);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8"),
    heartbeat,
  );

  const continuation = manualFixture();
  write(
    continuation.fx,
    `${continuation.run}/run.log`,
    `# Continued run

## SPEC CHANGE

Paused section.

## Metrics (paused at 2026-12-03T12:00:00+01:00)

- Implementor passes: 1
`,
  );
  ok(cli(continuation.fx, "manual-event", continuation.run, "Owner response"));
});

test("manual handoff gate records pass and failure before returning", () => {
  const { fx, run } = manualFixture();
  ok(cli(fx, "manual-event", run, "Earlier event before the gate"));
  const beforePass = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  const passed = cli(fx, "manual-handoff-gate", run, "1");
  ok(passed);
  assert.match(passed.out, /handoff-completeness gate pass 1/);
  const firstLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  const passEvent =
    /^- (\S+) handoff-completeness gate pass 1: java harness\/gates\/handoff-complete\.java harness\/runs\/Dev-T1-20261203-1250\/handoff-1\.md; exit 0; output: OK: handoff note complete$/m.exec(
      firstLog,
    );
  assert.ok(passEvent, firstLog);
  assertValidRunTimestamp(passEvent[1]);
  assert.ok(firstLog.startsWith(beforePass), firstLog);
  assert.equal(firstLog, `${beforePass}${passEvent[0]}\n`);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8"),
    `${passEvent[0].replace(/^- /, "")}\n`,
  );

  const beforeFailure = firstLog;
  write(fx, `${run}/handoff-2.md`, "## What's uncertain\nIncomplete.\n");
  const failed = cli(fx, "manual-handoff-gate", run, "2");
  assert.equal(failed.status, 1, failed.out);
  assert.match(failed.out, /handoff-completeness gate failed \(exit 1\)/);
  const log = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  const failEvent =
    /^- (\S+) handoff-completeness gate pass 2: java harness\/gates\/handoff-complete\.java harness\/runs\/Dev-T1-20261203-1250\/handoff-2\.md; exit 1; output: FAIL: expected exactly these level-two headings in order: \[## What was done, ## What was verified, ## What's uncertain\]; found: \[## What's uncertain\]$/m.exec(
      log,
    );
  assert.ok(failEvent, log);
  assertValidRunTimestamp(failEvent[1]);
  assert.ok(log.startsWith(beforeFailure), log);
  assert.equal(log, `${beforeFailure}${failEvent[0]}\n`);
  assert.equal(
    fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8"),
    `${failEvent[0].replace(/^- /, "")}\n`,
  );
  assert.ok(
    log.endsWith(
      `- ${fs.readFileSync(path.join(fx, run, "heartbeat"), "utf8")}`,
    ),
  );
});

test("manual manifests are derived from the pass commits and run the declared scope gate", () => {
  const { fx, run } = manualFixture();
  const entry = g(fx, "rev-parse", "HEAD");
  write(fx, "README.md", "# Implementation\n");
  g(fx, "add", "README.md");
  g(fx, "commit", "-q", "-m", "implement");
  const final = g(fx, "rev-parse", "HEAD");
  ok(cli(fx, "manual-manifest", run, "1", entry, final));
  assert.equal(
    fs.readFileSync(path.join(fx, run, "changed-paths-1.txt"), "utf8"),
    "README.md\n",
  );
  assert.match(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /commit-scope gate pass 1: java harness\/gates\/commit-scope.java .*; exit 0/,
  );
  fails(cli(fx, "manual-manifest", run, "1", entry, final), /already exists/);
  ok(cli(fx, "manual-manifest", run, "2", final, final));
  assert.equal(
    fs.readFileSync(path.join(fx, run, "changed-paths-2.txt"), "utf8"),
    "",
  );

  write(fx, "harness/roles/forbidden.md", "out of scope\n");
  g(fx, "add", "harness/roles/forbidden.md");
  g(fx, "commit", "-q", "-m", "out of scope");
  fails(
    cli(fx, "manual-manifest", run, "3", final, g(fx, "rev-parse", "HEAD")),
    /commit-scope gate failed/,
  );
  assert.match(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /commit-scope gate pass 3: .*; exit 1/,
  );
  assert.equal(
    fs.readFileSync(path.join(fx, run, "changed-paths-3.txt"), "utf8"),
    "harness/roles/forbidden.md\n",
  );
});

test("manual manifests include both rename paths", () => {
  const { fx, run } = manualFixture();
  const entry = g(fx, "rev-parse", "HEAD");
  g(
    fx,
    "mv",
    "backend/src/main/java/Old.java",
    "backend/src/main/java/New.java",
  );
  g(fx, "commit", "-q", "-m", "rename");
  ok(cli(fx, "manual-manifest", run, "1", entry, g(fx, "rev-parse", "HEAD")));
  assert.deepEqual(
    fs
      .readFileSync(path.join(fx, run, "changed-paths-1.txt"), "utf8")
      .trim()
      .split("\n")
      .sort(),
    ["backend/src/main/java/New.java", "backend/src/main/java/Old.java"],
  );
});

test("manual status updates only the ticket row and refuses unrelated plan changes", () => {
  const { fx, run } = manualFixture();
  const planPath = path.join(fx, "harness/plan.md");
  const baseline = fs.readFileSync(planPath, "utf8");
  write(fx, "harness/plan.md", baseline.replace("Second", "Other title"));
  fails(cli(fx, "manual-status", run, "in-progress"), /changes beyond/);
  assert.match(fs.readFileSync(planPath, "utf8"), /Other title/);
  write(fx, "harness/plan.md", baseline);
  write(fx, "harness/plan.md", baseline.replace("Second", "Staged title"));
  g(fx, "add", "harness/plan.md");
  fails(
    cli(fx, "manual-status", run, "in-progress"),
    /plan has staged changes/,
  );
  assert.match(
    g(fx, "diff", "--cached", "--", "harness/plan.md"),
    /Staged title/,
  );
  g(fx, "reset", "-q", "HEAD", "--", "harness/plan.md");
  write(fx, "harness/plan.md", baseline);
  ok(cli(fx, "manual-status", run, "in-progress"));
  assert.equal(
    fs.readFileSync(planPath, "utf8"),
    baseline.replace("| to-do | First |", "| in-progress | First |"),
  );
  fails(cli(fx, "manual-status", run, "done"), /manual status must/);
  ok(cli(fx, "manual-status", run, "failed"));
  assert.equal(
    fs.readFileSync(planPath, "utf8"),
    baseline.replace("| to-do | First |", "| failed | First |"),
  );
  assert.match(
    fs.readFileSync(path.join(fx, run, "run.log"), "utf8"),
    /in-progress -> failed/,
  );
});

test("manual status ignores mentions in other ledger rows but rejects duplicate identities", () => {
  const { fx, run } = manualFixture();
  const planPath = path.join(fx, "harness/plan.md");
  const plan = fs.readFileSync(planPath, "utf8");
  write(
    fx,
    "harness/plan.md",
    `${plan}\n### Checks\n\n| Check | Findings |\n| --- | --- |\n| Check | mentions Dev-T1 |\n`,
  );
  g(fx, "add", "harness/plan.md");
  g(fx, "commit", "-q", "-m", "add mention");
  ok(cli(fx, "manual-status", run, "in-progress"));
  write(
    fx,
    "harness/plan.md",
    `${fs.readFileSync(planPath, "utf8")}| [Dev-T1](tickets/Dev-T1.md) | to-do | First | |\n`,
  );
  fails(cli(fx, "manual-status", run, "failed"), /exactly one row/);
});

test("ordinary Markdown paths are accepted and their contents are fingerprinted", () => {
  const file = "backend/src/bugs-and-ideas.md";
  const fx = fixture({ profile: { ...LIGHT, paths: [file] } });
  write(fx, file, "first\n");
  g(fx, "add", "--", file);
  g(fx, "commit", "-q", "-m", "add fixture");
  ok(cli(fx, "route", "Dev-T1"));
  const run = begin(fx);
  const timestamp = new Date("2020-01-01T00:00:00Z");
  write(fx, file, "other\n");
  fs.utimesSync(path.join(fx, file), timestamp, timestamp);
  ok(cli(fx, "check", run));
  write(fx, file, "third\n");
  fs.utimesSync(path.join(fx, file), timestamp, timestamp);
  fails(cli(fx, "commit", run, "Edit fixture"), /repository inputs changed/);
});

test("manual commit adds the trailer to the reviewed index without staging other changes", () => {
  const fx = fixture();
  write(fx, "README.md", "# Staged\n");
  g(fx, "add", "--", "README.md");
  write(fx, "backend/build.gradle", "// unstaged\n");
  ok(cli(fx, "commit-staged", "Update the fixture\n\nExplain the change."));
  assert.equal(
    g(fx, "log", "-1", "--format=%B"),
    `Update the fixture\n\nExplain the change.\n\n${TRAILER}`,
  );
  assert.equal(g(fx, "show", "--format=", "--name-only", "HEAD"), "README.md");
  assert.equal(g(fx, "diff", "--name-only"), "backend/build.gradle");

  write(fx, "README.md", "# Another change\n");
  g(fx, "add", "--", "README.md");
  ok(cli(fx, "commit-staged", `Update again\n\n${TRAILER}`));
  assert.equal(g(fx, "log", "-1", "--format=%B"), `Update again\n\n${TRAILER}`);
  fails(cli(fx, "commit-staged", "Nothing staged"), /no staged changes/);

  write(fx, "README.md", "# Final change\n");
  g(fx, "add", "--", "README.md");
  ok(cli(fx, "commit-staged", `Update once more\n${TRAILER}`));
  assert.equal(
    g(fx, "log", "-1", "--format=%B"),
    `Update once more\n\n${TRAILER}`,
  );
});

test("manual commit rejects an active merge before changing the index", () => {
  const fx = fixture();
  write(fx, "README.md", "# Staged\n");
  g(fx, "add", "--", "README.md");
  const before = g(fx, "rev-parse", "HEAD");
  write(fx, ".git/MERGE_HEAD", `${before}\n`);
  fails(cli(fx, "commit-staged", "Update fixture"), /merge in progress/);
  assert.equal(g(fx, "rev-parse", "HEAD"), before);
  assert.equal(g(fx, "diff", "--cached", "--name-only"), "README.md");
});

test("manual commit reports a hook that changes the required message", () => {
  const fx = fixture();
  write(fx, "README.md", "# Changed\n");
  g(fx, "add", "--", "README.md");
  write(
    fx,
    ".git/hooks/commit-msg",
    '#!/bin/sh\nprintf "Changed by hook\\n" > "$1"\n',
    0o755,
  );
  fails(
    cli(fx, "commit-staged", "Update fixture"),
    /commit [a-f0-9]+ failed verification/,
  );
  assert.equal(g(fx, "log", "-1", "--format=%B"), "Changed by hook");
});

test("learning topics are closeout-only and cannot enter either profile", () => {
  for (const profile of [
    { ...FULL, paths: ["learnings/topic.md"] },
    { ...LIGHT, paths: ["learnings/topic.md"] },
  ]) {
    const fx = fixture({ profile });
    fails(cli(fx, "route", "Dev-T1"), /learning topics are closeout-only/);
    assert.equal(g(fx, "branch", "--list", "Dev-T1"), "");
  }

  const updated = fixture({ profile: FULL });
  write(updated, "learnings/existing-topic.md", "# Existing topic\n\nOriginal.\n");
  g(updated, "add", "--", "learnings/existing-topic.md");
  g(updated, "commit", "-q", "-m", "Seed existing topic");
  const updatedRun = begin(updated);
  write(updated, "README.md", "# Implementation\n");
  write(updated, "learnings/existing-topic.md", "# Existing topic\n\nPending update.\n");
  fails(
    cli(updated, "check", updatedRun),
    /learning topics are closeout-only and cannot be checked before/,
  );
  assert.ok(fs.existsSync(path.join(updated, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(updated, "harness/tickets/done/Dev-T1.md")));

  const pendingNew = fixture({ profile: FULL });
  const pendingNewRun = begin(pendingNew);
  write(pendingNew, "README.md", "# Implementation\n");
  write(pendingNew, "learnings/new-topic.md", "# Pending new topic\n");
  fails(
    cli(pendingNew, "check", pendingNewRun),
    /learning topics are closeout-only and cannot be checked before/,
  );
  assert.ok(
    fs.existsSync(path.join(pendingNew, "harness/tickets/Dev-T1.md")),
  );
  assert.ok(
    !fs.existsSync(path.join(pendingNew, "harness/tickets/done/Dev-T1.md")),
  );

  const added = fixture({ profile: FULL });
  const run = begin(added);
  write(added, "README.md", "# Implementation\n");
  ok(cli(added, "check", run));
  write(added, "learnings/late-topic.md", "# Late topic\n");
  fails(
    cli(added, "commit", run, "Commit implementation only"),
    /repository inputs changed/,
  );
  assert.equal(g(added, "diff", "--cached", "--name-only"), "");
  assert.equal(g(added, "rev-parse", "HEAD"), state(added, run).baselineSha);
  assert.ok(fs.existsSync(path.join(added, "learnings/late-topic.md")));

  const light = fixture();
  const lightRun = begin(light);
  write(light, "README.md", "# Lightweight implementation\n");
  ok(cli(light, "check", lightRun));
  ok(cli(light, "commit", lightRun, "Implement lightweight change"));
  write(light, "learnings/topic.md", "# Topic\n");
  fails(
    cli(light, "check", lightRun),
    /learning closeout topics are supported only in committed full-lane runs/,
  );
  assert.ok(!fs.existsSync(path.join(light, "harness/tickets/done/Dev-T1.md")));
});

test("human-acceptance-sha-freshness", () => {
  const base = amendmentTicketText();
  const { fx, run, implementation, baseline } = committedFullRun({
    profile: FULL,
    ticket: base,
    seedTopic: null,
  });
  const runId = path.basename(run);
  const recordPath = path.join(fx, run, "human-acceptance.md");
  const goodText = explicitAcceptanceRecord({ runId, implementation });
  write(fx, `${run}/human-acceptance.md`, goodText);
  const beforeGood = captureRunEvidence(fx, run);
  const good = cli(fx, "human-acceptance-sha-check", run, "human-acceptance.md");
  ok(good);
  assert.match(good.stdout, /Dev-T1/);
  assert.match(good.stdout, new RegExp(runId));
  assert.match(good.stdout, new RegExp(implementation));
  assert.match(good.stdout, /does not grant acceptance/);
  assert.deepEqual(captureRunEvidence(fx, run), beforeGood);
  assert.ok(!fs.existsSync(path.join(fx, run, "approval.json")));
  assert.equal(state(fx, run).outcome, undefined);
  assert.equal(state(fx, run).status, "committed");
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));
  assert.ok(!fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));

  const rejectRecord = (name, text, pattern) => {
    write(fx, `${run}/${name}`, text);
    const before = captureRunEvidence(fx, run);
    fails(cli(fx, "human-acceptance-sha-check", run, name), pattern);
    assert.deepEqual(captureRunEvidence(fx, run), before);
  };

  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(/- Current implementation commit: .*\n/, ""),
    /Current implementation commit is missing/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      "- Current implementation commit:\n",
    ),
    /Current implementation commit is blank/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      "- Current implementation commit: `{{implementation-commit-sha}}`\n",
    ),
    /Current implementation commit is a placeholder/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      `- Current implementation commit: \`${implementation}\`\n- Current implementation commit: \`${implementation}\`\n`,
    ),
    /ambiguous: multiple fields/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      `- Current implementation commit: \`${implementation} ${implementation}\`\n`,
    ),
    /ambiguous: multiple SHAs/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    goodText.replace(
      /- Current implementation commit: .*\n/,
      "- Current implementation commit: `abc123`\n",
    ),
    /not a valid full commit SHA/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    explicitAcceptanceRecord({ runId, implementation: baseline }),
    /stale or different/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    explicitAcceptanceRecord({
      runId,
      ticketId: "Dev-T2",
      implementation,
    }),
    /names a different ticket|does not match Dev-T1/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    explicitAcceptanceRecord({
      runId: "Dev-T1-20991231-0000",
      implementation,
    }),
    /does not match/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    humanRecordText({
      runId,
      implementation,
      includePartB: false,
      partDChecked: ["Decisions given, continue"],
    }),
    /must select "Explicitly accept this implementation"/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    humanRecordText({
      runId,
      implementation,
      includePartB: false,
      partDChecked: [
        "Explicitly accept this implementation",
        "Stop without acceptance",
      ],
    }),
    /exactly one checked Part D disposition/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    humanRecordText({
      runId,
      implementation,
      partB: [{ decision: "" }],
      partDChecked: ["Explicitly accept this implementation"],
    }),
    /unresolved Part B decision/,
  );
  rejectRecord(
    "human-acceptance-2.md",
    humanRecordText({
      runId,
      implementation,
      includePartB: false,
      partC: [{ where: "view", change: "fix", blocking: "yes" }],
      partDChecked: ["Explicitly accept this implementation"],
    }),
    /blocking Part C/,
  );
  fails(
    cli(
      fx,
      "human-acceptance-sha-check",
      run,
      "human-acceptance-9.md",
    ),
    /missing or not a regular file/,
  );
  write(fx, "harness/runs/outside-run/human-acceptance.md", goodText);
  fails(
    cli(
      fx,
      "human-acceptance-sha-check",
      run,
      "harness/runs/outside-run/human-acceptance.md",
    ),
    /directly inside the run folder/,
  );

  // A later implementation change makes the earlier acceptance stale.
  {
    const later = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const laterRunId = path.basename(later.run);
    const earlierText = explicitAcceptanceRecord({
      runId: laterRunId,
      implementation: later.implementation,
    });
    write(later.fx, `${later.run}/human-acceptance.md`, earlierText);
    ok(
      cli(
        later.fx,
        "human-acceptance-sha-check",
        later.run,
        "human-acceptance.md",
      ),
    );
    write(later.fx, "README.md", "# Later implementation\n");
    g(later.fx, "add", "--", "README.md");
    g(later.fx, "commit", "-q", "-m", "Later implementation", "-m", TRAILER);
    const laterImplementation = g(later.fx, "rev-parse", "HEAD");
    const statePath = path.join(later.fx, later.run, "state.json");
    const laterState = JSON.parse(fs.readFileSync(statePath, "utf8"));
    laterState.implementation.sha = laterImplementation;
    fs.writeFileSync(statePath, `${JSON.stringify(laterState, null, 2)}\n`);
    const beforeStale = captureRunEvidence(later.fx, later.run);
    fails(
      cli(
        later.fx,
        "human-acceptance-sha-check",
        later.run,
        "human-acceptance.md",
      ),
      /stale or different/,
    );
    assert.deepEqual(captureRunEvidence(later.fx, later.run), beforeStale);
    assert.equal(state(later.fx, later.run).outcome, undefined);
    assert.ok(!fs.existsSync(path.join(later.fx, "harness/tickets/done/Dev-T1.md")));
  }

  // A separate recovery fixture with a new numbered explicit confirmation.
  {
    const recovery = committedFullRun({
      profile: FULL,
      ticket: base,
      seedTopic: null,
    });
    const recoveryRunId = path.basename(recovery.run);
    const earlierText = explicitAcceptanceRecord({
      runId: recoveryRunId,
      implementation: recovery.implementation,
    });
    write(recovery.fx, `${recovery.run}/human-acceptance.md`, earlierText);
    const earlierBytes = fs.readFileSync(
      path.join(recovery.fx, recovery.run, "human-acceptance.md"),
    );
    write(recovery.fx, "README.md", "# Owner-directed recovery implementation\n");
    g(recovery.fx, "add", "--", "README.md");
    g(
      recovery.fx,
      "commit",
      "-q",
      "-m",
      "Owner-directed recovery implementation",
      "-m",
      TRAILER,
    );
    const newImplementation = g(recovery.fx, "rev-parse", "HEAD");
    const recoveryStatePath = path.join(
      recovery.fx,
      recovery.run,
      "state.json",
    );
    const recoveryState = JSON.parse(
      fs.readFileSync(recoveryStatePath, "utf8"),
    );
    recoveryState.implementation.sha = newImplementation;
    fs.writeFileSync(
      recoveryStatePath,
      `${JSON.stringify(recoveryState, null, 2)}\n`,
    );
    const newRecord = explicitAcceptanceRecord({
      runId: recoveryRunId,
      implementation: newImplementation,
      priorRecord: "human-acceptance.md",
    });
    write(recovery.fx, `${recovery.run}/human-acceptance-2.md`, newRecord);
    const beforeGate = captureRunEvidence(recovery.fx, recovery.run);
    const result = cli(
      recovery.fx,
      "human-acceptance-sha-check",
      recovery.run,
      `${recovery.run}/human-acceptance-2.md`,
    );
    ok(result);
    assert.match(result.stdout, /does not grant acceptance/);
    assert.deepEqual(captureRunEvidence(recovery.fx, recovery.run), beforeGate);
    assert.ok(
      fs
        .readFileSync(
          path.join(recovery.fx, recovery.run, "human-acceptance.md"),
        )
        .equals(earlierBytes),
    );
    assert.ok(!fs.existsSync(path.join(recovery.fx, recovery.run, "approval.json")));
    assert.equal(state(recovery.fx, recovery.run).status, "committed");
    assert.equal(state(recovery.fx, recovery.run).outcome, undefined);
    assert.ok(fs.existsSync(path.join(recovery.fx, "harness/tickets/Dev-T1.md")));
    assert.ok(
      !fs.existsSync(path.join(recovery.fx, "harness/tickets/done/Dev-T1.md")),
    );
  }
});

test("tool-revision-cycle-path-scope", () => {
  const { fx, run, baseline } = multiPassCommitted(1);
  ok(cli(fx, "revise", run, `${run}/evaluation-1.md`));
  const passOne = state(fx, run).passes[0].implementationSha;
  write(fx, "backend/build.gradle", "// outside profile\n");
  fails(cli(fx, "check", run), /outside the profile paths: backend\/build\.gradle/);
  assert.equal(state(fx, run).passes.length, 1);
  assert.equal(g(fx, "rev-parse", "HEAD"), passOne);
  g(fx, "checkout", "--", "backend/build.gradle");

  const readmePath = path.join(fx, "README.md");
  const readmeBytes = fs.readFileSync(readmePath);
  fs.rmSync(readmePath);
  fs.symlinkSync("backend/build.gradle", readmePath);
  fails(cli(fx, "check", run), /symlink|regular/);
  fs.rmSync(readmePath);
  fs.writeFileSync(readmePath, readmeBytes);
  assert.equal(state(fx, run).passes.length, 1);

  const statePath = path.join(fx, run, "state.json");
  const goodState = fs.readFileSync(statePath);
  const tampered = JSON.parse(goodState.toString("utf8"));
  tampered.passes[0].entryHead = "0".repeat(40);
  write(fx, `${run}/state.json`, JSON.stringify(tampered, null, 2));
  fails(cli(fx, "check", run), /entry HEAD does not match|unexpected parent/);
  assert.equal(g(fx, "rev-parse", "HEAD"), passOne);
  fs.writeFileSync(statePath, goodState);

  const hideFx = fixture({ profile: FULL });
  const hideRun = begin(hideFx);
  const originalReadme = fs.readFileSync(path.join(hideFx, "README.md"), "utf8");
  fullPassCommit(hideFx, hideRun, 1, "# Pass 1\n", "revise");
  write(hideFx, `${hideRun}/evaluation-1.md`, "Revise\n");
  ok(cli(hideFx, "revise", hideRun, `${hideRun}/evaluation-1.md`));
  write(hideFx, "README.md", originalReadme);
  write(hideFx, "backend/build.gradle", "// out of profile\n");
  fails(
    cli(hideFx, "check", hideRun),
    /outside the profile paths: backend\/build\.gradle/,
  );
  assert.equal(state(hideFx, hideRun).passes.length, 1);

  const boundaryFx = fixture({
    profile: { ...FULL, paths: ["README.md", "backend/SPEC.md"] },
  });
  const boundaryRun = begin(boundaryFx);
  const boundaryBaseline = state(boundaryFx, boundaryRun).baselineSha;
  write(boundaryFx, "README.md", "# Pass 1\n");
  ok(cli(boundaryFx, "check", boundaryRun));
  ok(cli(boundaryFx, "commit", boundaryRun, "Pass 1"));
  write(boundaryFx, `${boundaryRun}/handoff-1.md`, HANDOFF);
  write(boundaryFx, `${boundaryRun}/evaluation-1.md`, "Revise\n");
  ok(cli(boundaryFx, "revise", boundaryRun, `${boundaryRun}/evaluation-1.md`));
  write(boundaryFx, "backend/SPEC.md", "# Spec\n");
  ok(cli(boundaryFx, "check", boundaryRun));
  ok(cli(boundaryFx, "commit", boundaryRun, "Pass 2"));
  const boundaryShas = state(boundaryFx, boundaryRun).passes.map(
    (pass) => pass.implementationSha,
  );
  assert.equal(
    fs.readFileSync(
      path.join(boundaryFx, `${boundaryRun}/changed-paths-2.txt`),
      "utf8",
    ),
    "backend/SPEC.md\n",
  );
  assert.deepEqual(
    g(boundaryFx, "diff", "--name-only", "--no-renames", boundaryShas[0], boundaryShas[1])
      .split("\n")
      .filter(Boolean),
    ["backend/SPEC.md"],
  );
  assert.deepEqual(
    g(
      boundaryFx,
      "diff",
      "--name-only",
      "--no-renames",
      boundaryBaseline,
      boundaryShas[1],
    )
      .split("\n")
      .filter(Boolean)
      .sort(),
    ["README.md", "backend/SPEC.md"],
  );

  const gateOverride = `class CommitScope {
    public static void main(String[] args) throws Exception {
      if (java.nio.file.Files.exists(java.nio.file.Path.of("harness/runs/gate-deny"))) {
        System.err.println(args.length > 1
            ? "FAIL: unsupported ticket-declared allowance: README.md"
            : "FAIL: out-of-scope path: README.md");
        System.exit(1);
      }
      System.out.println("OK: commit scope clean");
    }
  }
`;
  const gateFx = fixture({
    profile: FULL,
    gateOverrides: { "commit-scope": gateOverride },
  });
  const gateRun = begin(gateFx);
  write(gateFx, "README.md", "# Pass 1\n");
  ok(cli(gateFx, "check", gateRun));
  ok(cli(gateFx, "commit", gateRun, "Pass 1"));
  write(gateFx, `${gateRun}/handoff-1.md`, HANDOFF);
  write(gateFx, `${gateRun}/evaluation-1.md`, "Revise\n");
  ok(cli(gateFx, "revise", gateRun, `${gateRun}/evaluation-1.md`));
  const gatePassOne = state(gateFx, gateRun).passes[0].implementationSha;
  write(gateFx, "harness/runs/gate-deny", "");
  write(gateFx, "README.md", "# Pass 2\n");
  fails(
    cli(gateFx, "check", gateRun),
    /commit-scope gate:.*unsupported ticket-declared allowance/,
  );
  assert.equal(state(gateFx, gateRun).passes.length, 1);
  assert.equal(g(gateFx, "rev-parse", "HEAD"), gatePassOne);

  const stagedFx = fixture({
    profile: { ...FULL, paths: ["README.md", "backend/build.gradle"] },
  });
  const stagedRun = begin(stagedFx);
  const stagedOne = fullPassCommit(
    stagedFx,
    stagedRun,
    1,
    "# Pass 1\n",
    "revise",
  );
  write(stagedFx, `${stagedRun}/evaluation-1.md`, "Revise\n");
  ok(cli(stagedFx, "revise", stagedRun, `${stagedRun}/evaluation-1.md`));
  write(stagedFx, "README.md", "# Pass 2\n");
  ok(cli(stagedFx, "check", stagedRun));
  write(stagedFx, "backend/build.gradle", "// staged extra\n");
  g(stagedFx, "add", "backend/build.gradle");
  fails(
    cli(stagedFx, "commit", stagedRun, "Pass 2"),
    /changed since the last successful check|differs from the checked set|staged/,
  );
  assert.equal(g(stagedFx, "rev-parse", "HEAD"), stagedOne);
  g(stagedFx, "reset", "-q", "backend/build.gradle");
  g(stagedFx, "checkout", "--", "backend/build.gradle");

  g(fx, "commit", "--allow-empty", "-q", "-m", "Intervening commit");
  fails(cli(fx, "check", run), /entry HEAD/);
  const intervening = g(fx, "rev-parse", "HEAD");
  assert.notEqual(intervening, baseline);
  assert.equal(state(fx, run).passes.length, 1);
});

test("gate compile cache compiles unchanged gate source once across CLI invocations", () => {
  const token = crypto.randomBytes(8).toString("hex");
  const { fx, run } = manualFixtureWithGates({
    "handoff-complete": customHandoffGate(token, "cached handoff"),
  });
  const tmp = gateTempRoot();
  const bin = path.join(tmp, "bin");
  const javacLog = path.join(tmp, "javac.log");
  createGateToolWrappers({
    dir: bin,
    javacLog,
    javaLog: path.join(tmp, "java.log"),
  });
  const envOpts = { TMPDIR: tmp, PATH: `${bin}${path.delimiter}${env.PATH}` };
  const expected = (pass) =>
    `handoff-completeness gate pass ${pass}: java harness/gates/handoff-complete.java ${run}/handoff-${pass}.md; exit 0; output: OK: cached handoff ${token}`;
  for (const pass of [1, 2]) {
    write(fx, `${run}/handoff-${pass}.md`, HANDOFF);
    const result = runCli(fx, envOpts, [
      "manual-handoff-gate",
      run,
      String(pass),
    ]);
    ok(result);
    assert.equal(result.stdout, `OK: ${expected(pass)}\n`);
  }
  const runLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  for (const pass of [1, 2]) {
    assert.ok(
      runLog
        .split("\n")
        .some((line) => /^- \S+ /.test(line) && line.endsWith(` ${expected(pass)}`)),
      runLog,
    );
  }
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    1,
  );
  assert.equal(logLines(javacLog, "-version").length, 2);
});

test("gate compile cache recompiles after a gate source change", () => {
  const token = crypto.randomBytes(8).toString("hex");
  const { fx, run } = manualFixtureWithGates({
    "handoff-complete": customHandoffGate(token, "variant one"),
  });
  const tmp = gateTempRoot();
  const bin = path.join(tmp, "bin");
  const javacLog = path.join(tmp, "javac.log");
  createGateToolWrappers({
    dir: bin,
    javacLog,
    javaLog: path.join(tmp, "java.log"),
  });
  const envOpts = { TMPDIR: tmp, PATH: `${bin}${path.delimiter}${env.PATH}` };
  const expected = (pass, label) =>
    `handoff-completeness gate pass ${pass}: java harness/gates/handoff-complete.java ${run}/handoff-${pass}.md; exit 0; output: OK: ${label} ${token}`;
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  const first = runCli(fx, envOpts, ["manual-handoff-gate", run, "1"]);
  ok(first);
  assert.equal(first.stdout, `OK: ${expected(1, "variant one")}\n`);

  write(
    fx,
    "harness/gates/handoff-complete.java",
    customHandoffGate(token, "variant two"),
  );
  write(fx, `${run}/handoff-2.md`, HANDOFF);
  const second = runCli(fx, envOpts, ["manual-handoff-gate", run, "2"]);
  ok(second);
  assert.equal(second.stdout, `OK: ${expected(2, "variant two")}\n`);
  const runLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.ok(runLog.includes(expected(1, "variant one")));
  assert.ok(runLog.includes(expected(2, "variant two")));
  assert.ok(!runLog.includes(expected(2, "variant one")));
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    2,
  );

  const entry = g(fx, "rev-parse", "HEAD");
  write(fx, "README.md", "# Implementation\n");
  g(fx, "add", "README.md");
  g(fx, "commit", "-q", "-m", "implement");
  const final = g(fx, "rev-parse", "HEAD");
  ok(runCli(fx, envOpts, ["manual-manifest", run, "1", entry, final]));
  let manifestLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.ok(
    manifestLog.includes(
      `implementation commit-scope gate pass 1: java harness/gates/commit-scope.java ${run}/changed-paths-1.txt ${run}/allowances.txt; exit 0; OK: commit scope clean`,
    ),
    manifestLog,
  );

  write(fx, "harness/roles/forbidden.md", "out of scope\n");
  g(fx, "add", "harness/roles/forbidden.md");
  g(fx, "commit", "-q", "-m", "out of scope");
  const forbiddenFinal = g(fx, "rev-parse", "HEAD");
  fails(
    runCli(fx, envOpts, [
      "manual-manifest",
      run,
      "2",
      final,
      forbiddenFinal,
    ]),
    /commit-scope gate failed; manifest retained: FAIL: out-of-scope path: harness\/roles\/forbidden\.md/,
  );
  manifestLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.ok(
    manifestLog.includes(
      `implementation commit-scope gate pass 2: java harness/gates/commit-scope.java ${run}/changed-paths-2.txt ${run}/allowances.txt; exit 1; FAIL: out-of-scope path: harness/roles/forbidden.md`,
    ),
    manifestLog,
  );

  write(fx, "backend/src/main/java/Old.java", "class Old { int changed; }\n");
  g(fx, "add", "backend/src/main/java/Old.java");
  g(fx, "commit", "-q", "-m", "built-in path");
  const builtInFinal = g(fx, "rev-parse", "HEAD");
  ok(
    runCli(fx, envOpts, [
      "manual-manifest",
      run,
      "3",
      forbiddenFinal,
      builtInFinal,
    ]),
  );
  manifestLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.ok(
    manifestLog.includes(
      `implementation commit-scope gate pass 3: java harness/gates/commit-scope.java ${run}/changed-paths-3.txt ${run}/allowances.txt; exit 0; OK: commit scope clean`,
    ),
    manifestLog,
  );
});

test("gate compile cache recompiles after a Java runtime identity change", () => {
  const token = crypto.randomBytes(8).toString("hex");
  const { fx, run } = manualFixtureWithGates({
    "handoff-complete": customHandoffGate(token, "identity"),
  });
  const tmp = gateTempRoot();
  const bin = path.join(tmp, "bin");
  const javacLog = path.join(tmp, "javac.log");
  createGateToolWrappers({
    dir: bin,
    javacLog,
    javaLog: path.join(tmp, "java.log"),
  });
  const baseEnv = { TMPDIR: tmp, PATH: `${bin}${path.delimiter}${env.PATH}` };
  const changedEnv = {
    ...baseEnv,
    FAKE_JAVA_VERSION: `openjdk version "99.0.0-${token}"`,
    FAKE_JAVAC_VERSION: `javac 99.0.0-${token}`,
  };
  const expected = (pass, envName) =>
    `handoff-completeness gate pass ${pass}: java harness/gates/handoff-complete.java ${run}/handoff-${pass}.md; exit 0; output: OK: identity ${token}`;
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  const first = runCli(fx, baseEnv, ["manual-handoff-gate", run, "1"]);
  ok(first);
  assert.equal(first.stdout, `OK: ${expected(1)}\n`);
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    1,
  );

  write(fx, `${run}/handoff-2.md`, HANDOFF);
  const second = runCli(fx, changedEnv, ["manual-handoff-gate", run, "2"]);
  ok(second);
  assert.equal(second.stdout, `OK: ${expected(2)}\n`);
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    2,
  );

  write(fx, `${run}/handoff-3.md`, HANDOFF);
  const third = runCli(fx, changedEnv, ["manual-handoff-gate", run, "3"]);
  ok(third);
  assert.equal(third.stdout, `OK: ${expected(3)}\n`);
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    2,
  );
});

test("gate compile cache fails closed on compile failure or missing javac", () => {
  const token = crypto.randomBytes(8).toString("hex");
  const failMessage = `error: simulated compile failure ${token}`;
  const first = manualFixtureWithGates({
    "handoff-complete": customHandoffGate(token, "recovered"),
  });
  const tmp = gateTempRoot();
  const bin = path.join(tmp, "bin");
  const javacLog = path.join(tmp, "javac.log");
  const failMarker = path.join(tmp, "fail-first-compile");
  createGateToolWrappers({
    dir: bin,
    javacLog,
    javaLog: path.join(tmp, "java.log"),
    failFirstCompile: failMarker,
    failMessage,
  });
  const envOpts = { TMPDIR: tmp, PATH: `${bin}${path.delimiter}${env.PATH}` };
  write(first.fx, `${first.run}/handoff-1.md`, HANDOFF);
  const failed = runCli(first.fx, envOpts, [
    "manual-handoff-gate",
    first.run,
    "1",
  ]);
  assert.notEqual(failed.status, 0, failed.out);
  assert.match(
    failed.out,
    new RegExp(
      `handoff-completeness gate failed \\(exit 1\\); ${failMessage.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}`,
    ),
  );
  const failedLog = fs.readFileSync(
    path.join(first.fx, first.run, "run.log"),
    "utf8",
  );
  assert.ok(
    failedLog.includes(
      `handoff-completeness gate pass 1: java harness/gates/handoff-complete.java ${first.run}/handoff-1.md; exit 1; output: ${failMessage}`,
    ),
    failedLog,
  );
  assert.deepEqual(cacheEntries(tmp), []);
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    1,
  );

  write(first.fx, `${first.run}/handoff-2.md`, HANDOFF);
  const retried = runCli(first.fx, envOpts, [
    "manual-handoff-gate",
    first.run,
    "2",
  ]);
  ok(retried);
  assert.match(retried.out, /exit 0; output: OK: recovered /);
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    2,
  );
  const recoveredEntries = cacheEntries(tmp);
  assert.equal(recoveredEntries.length, 1, recoveredEntries.join(","));
  assert.ok(
    fs.statSync(
      path.join(
        gateCacheRoot(tmp),
        recoveredEntries[0],
        "HandoffComplete.class",
      ),
    ).size > 0,
  );

  const second = manualFixtureWithGates({
    "handoff-complete": customHandoffGate(
      crypto.randomBytes(8).toString("hex"),
      "missing javac",
    ),
  });
  const missingTmp = gateTempRoot();
  const isolatedBin = path.join(missingTmp, "bin");
  const realJava = findRealExecutable("java");
  const realGit = findRealExecutable("git");
  writeExecutable(
    path.join(isolatedBin, "java"),
    `#!/bin/sh\nexec ${shellQuote(realJava)} "$@"\n`,
  );
  writeExecutable(
    path.join(isolatedBin, "git"),
    `#!/bin/sh\nexec ${shellQuote(realGit)} "$@"\n`,
  );
  write(second.fx, `${second.run}/handoff-1.md`, HANDOFF);
  const missing = runCli(second.fx, { TMPDIR: missingTmp, PATH: isolatedBin }, [
    "manual-handoff-gate",
    second.run,
    "1",
  ]);
  assert.notEqual(missing.status, 0, missing.out);
  assert.match(
    missing.out,
    /handoff-completeness gate failed \(exit unavailable\); .*ENOENT/,
  );
  const missingLog = fs.readFileSync(
    path.join(second.fx, second.run, "run.log"),
    "utf8",
  );
  assert.match(
    missingLog,
    /handoff-completeness gate pass 1: java harness\/gates\/handoff-complete\.java .*; exit unavailable; output: .*ENOENT/,
  );
  assert.deepEqual(cacheEntries(missingTmp), []);
});

test("gate compile cache publishes safely under concurrent invocations", async () => {
  const token = crypto.randomBytes(8).toString("hex");
  const gate = customHandoffGate(token, "parallel");
  const tmp = gateTempRoot();
  const bin = path.join(tmp, "bin");
  const javacLog = path.join(tmp, "javac.log");
  createGateToolWrappers({
    dir: bin,
    javacLog,
    javaLog: path.join(tmp, "java.log"),
  });
  const envOpts = { TMPDIR: tmp, PATH: `${bin}${path.delimiter}${env.PATH}` };
  const fixtures = Array.from({ length: 4 }, () =>
    manualFixtureWithGates({ "handoff-complete": gate }),
  );
  for (const { fx, run } of fixtures) {
    write(fx, `${run}/handoff-1.md`, HANDOFF);
  }
  const results = await Promise.all(
    fixtures.map(({ fx, run }) =>
      runCliAsync(fx, envOpts, ["manual-handoff-gate", run, "1"]),
    ),
  );
  for (const result of results) {
    ok(result);
    assert.equal(
      result.stdout,
      `OK: handoff-completeness gate pass 1: java harness/gates/handoff-complete.java harness/runs/Dev-T1-20261203-1250/handoff-1.md; exit 0; output: OK: parallel ${token}\n`,
    );
  }
  const entries = cacheEntries(tmp);
  assert.equal(entries.length, 1, entries.join(","));
  assert.ok(!entries[0].startsWith(".tmp-"));
  assert.ok(!entries[0].includes(".stale-"));
  const entry = path.join(gateCacheRoot(tmp), entries[0]);
  assert.ok(fs.statSync(path.join(entry, "HandoffComplete.class")).size > 0);
  assert.ok(fs.statSync(path.join(entry, ".complete")).isFile());
  const compileCount = logLines(
    javacLog,
    "harness/gates/handoff-complete.java",
  ).length;
  assert.ok(compileCount >= 1);

  const { fx, run } = fixtures[0];
  write(fx, `${run}/handoff-2.md`, HANDOFF);
  const later = await runCliAsync(fx, envOpts, [
    "manual-handoff-gate",
    run,
    "2",
  ]);
  ok(later);
  assert.match(later.stdout, /exit 0; output: OK: parallel /);
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    compileCount,
  );
});

test("gate compile cache never caches results and runs the gate on every hit", () => {
  const { fx, run } = manualFixture();
  const tmp = gateTempRoot();
  const bin = path.join(tmp, "bin");
  const javacLog = path.join(tmp, "javac.log");
  const javaLog = path.join(tmp, "java.log");
  createGateToolWrappers({ dir: bin, javacLog, javaLog });
  const envOpts = { TMPDIR: tmp, PATH: `${bin}${path.delimiter}${env.PATH}` };
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  const first = runCli(fx, envOpts, ["manual-handoff-gate", run, "1"]);
  ok(first);
  assert.match(first.out, /exit 0; output: OK: handoff note complete/);
  const firstLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.ok(
    firstLog.includes(
      `handoff-completeness gate pass 1: java harness/gates/handoff-complete.java ${run}/handoff-1.md; exit 0; output: OK: handoff note complete`,
    ),
    firstLog,
  );

  write(fx, `${run}/handoff-2.md`, "## What's uncertain\nIncomplete.\n");
  const second = runCli(fx, envOpts, ["manual-handoff-gate", run, "2"]);
  assert.equal(second.status, 1, second.out);
  assert.match(
    second.out,
    /handoff-completeness gate failed \(exit 1\); FAIL: expected exactly these level-two headings in order: \[## What was done, ## What was verified, ## What's uncertain\]; found: \[## What's uncertain\]/,
  );
  const secondLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.ok(
    secondLog.includes(
      `handoff-completeness gate pass 2: java harness/gates/handoff-complete.java ${run}/handoff-2.md; exit 1; output: FAIL: expected exactly these level-two headings in order: [## What was done, ## What was verified, ## What's uncertain]; found: [## What's uncertain]`,
    ),
    secondLog,
  );
  assert.equal(
    logLines(javacLog, "harness/gates/handoff-complete.java").length,
    1,
  );
  assert.equal(logLines(javaLog, "HandoffComplete").length, 2);
});

test("cached gate invocations preserve output, logs, scope decisions and repository fingerprint", () => {
  const tmp = gateTempRoot();
  const envOpts = { TMPDIR: tmp };
  const profile = {
    ...FULL,
    checks: [
      { cwd: ".", argv: ["node", "-e", "console.log('profile-check-ok')"] },
    ],
  };
  const fx = fixture({ profile });
  const run = startWithEnv(fx, envOpts);
  const runLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.match(
    runLog,
    /^- \S+ preflight 1 started: java harness\/gates\/preflight\.java main$/m,
  );
  assert.match(runLog, /^- \S+ preflight 1 completed: OK$/m);
  assert.match(
    runLog,
    /^- \S+ preflight 2 started: java harness\/gates\/preflight\.java Dev-T1$/m,
  );
  assert.match(runLog, /^- \S+ preflight 2 completed: OK$/m);

  write(fx, "README.md", "# Accepted implementation\n");
  ok(runCli(fx, envOpts, ["check", run]));
  assert.equal(state(fx, run).check.ok, true);
  const checkDir = path.join(fx, run, "check-1");
  const profileLog = fs.readFileSync(
    path.join(checkDir, "02-profile-1.log"),
    "utf8",
  );
  assert.ok(
    profileLog.startsWith(
      `cwd: .\ncommand: ["node","-e","console.log('profile-check-ok')"]\nexit: 0\nsignal: \nerror: \n`,
    ),
    profileLog,
  );
  const diffLog = fs.readFileSync(
    path.join(checkDir, "03-git-diff-check.log"),
    "utf8",
  );
  assert.ok(
    diffLog.startsWith(
      `cwd: .\ncommand: ["git","diff","--check"]\nexit: 0\n`,
    ),
    diffLog,
  );
  const statusBefore = g(fx, "status", "--porcelain");
  ok(runCli(fx, envOpts, ["check", run]));
  assert.equal(g(fx, "status", "--porcelain"), statusBefore);
  assert.equal(
    fixtureFiles(fx).filter(
      (file) =>
        file.endsWith(".class") || path.basename(file) === ".complete",
    ).length,
    0,
  );
  assert.ok(fs.existsSync(gateCacheRoot(tmp)));
  assert.ok(!fs.existsSync(path.join(fx, "flightlog-gate-cache")));

  const dirty = fixture({ profile: FULL });
  write(dirty, "README.md", "# Dirty\n");
  const dirtyStart = runCli(dirty, envOpts, ["start", "Dev-T1"]);
  assert.notEqual(dirtyStart.status, 0, dirtyStart.out);
  assert.match(
    dirtyStart.out,
    /preflight failed on main: FAIL: working tree is not clean/,
  );

  const { fx: manualFx, run: manualRun } = manualFixture();
  write(manualFx, `${manualRun}/handoff-1.md`, HANDOFF);
  ok(runCli(manualFx, envOpts, ["manual-handoff-gate", manualRun, "1"]));
  let manualLog = fs.readFileSync(
    path.join(manualFx, manualRun, "run.log"),
    "utf8",
  );
  assert.ok(
    manualLog.includes(
      `handoff-completeness gate pass 1: java harness/gates/handoff-complete.java ${manualRun}/handoff-1.md; exit 0; output: OK: handoff note complete`,
    ),
    manualLog,
  );
  const manualStatus = g(manualFx, "status", "--porcelain");
  write(
    manualFx,
    `${manualRun}/handoff-2.md`,
    "## What's uncertain\nIncomplete.\n",
  );
  fails(
    runCli(manualFx, envOpts, ["manual-handoff-gate", manualRun, "2"]),
    /handoff-completeness gate failed \(exit 1\); FAIL: expected exactly these level-two headings in order: \[## What was done, ## What was verified, ## What's uncertain\]; found: \[## What's uncertain\]/,
  );
  assert.equal(g(manualFx, "status", "--porcelain"), manualStatus);
  manualLog = fs.readFileSync(
    path.join(manualFx, manualRun, "run.log"),
    "utf8",
  );
  assert.ok(
    manualLog.includes(
      `handoff-completeness gate pass 2: java harness/gates/handoff-complete.java ${manualRun}/handoff-2.md; exit 1; output: FAIL: expected exactly these level-two headings in order: [## What was done, ## What was verified, ## What's uncertain]; found: [## What's uncertain]`,
    ),
    manualLog,
  );

  const entry = g(manualFx, "rev-parse", "HEAD");
  write(manualFx, "README.md", "# Implementation\n");
  g(manualFx, "add", "README.md");
  g(manualFx, "commit", "-q", "-m", "implement");
  const final = g(manualFx, "rev-parse", "HEAD");
  ok(
    runCli(manualFx, envOpts, [
      "manual-manifest",
      manualRun,
      "1",
      entry,
      final,
    ]),
  );
  manualLog = fs.readFileSync(
    path.join(manualFx, manualRun, "run.log"),
    "utf8",
  );
  assert.ok(
    manualLog.includes(
      `implementation commit-scope gate pass 1: java harness/gates/commit-scope.java ${manualRun}/changed-paths-1.txt ${manualRun}/allowances.txt; exit 0; OK: commit scope clean`,
    ),
    manualLog,
  );
  write(manualFx, "harness/roles/forbidden.md", "out of scope\n");
  g(manualFx, "add", "harness/roles/forbidden.md");
  g(manualFx, "commit", "-q", "-m", "out of scope");
  const forbidden = g(manualFx, "rev-parse", "HEAD");
  fails(
    runCli(manualFx, envOpts, [
      "manual-manifest",
      manualRun,
      "2",
      final,
      forbidden,
    ]),
    /commit-scope gate failed; manifest retained: FAIL: out-of-scope path: harness\/roles\/forbidden\.md/,
  );
  manualLog = fs.readFileSync(
    path.join(manualFx, manualRun, "run.log"),
    "utf8",
  );
  assert.ok(
    manualLog.includes(
      `implementation commit-scope gate pass 2: java harness/gates/commit-scope.java ${manualRun}/changed-paths-2.txt ${manualRun}/allowances.txt; exit 1; FAIL: out-of-scope path: harness/roles/forbidden.md`,
    ),
    manualLog,
  );
  assert.equal(
    fixtureFiles(manualFx).filter(
      (file) =>
        file.endsWith(".class") || path.basename(file) === ".complete",
    ).length,
    0,
  );
});

test("scope check discovers all out-of-scope paths in at most two gate calls", () => {
  const envOpts = { TMPDIR: gateTempRoot() };
  const fx = fixture({
    gateOverrides: { "commit-scope": loggingCommitScopeSource() },
  });
  const started = runCli(fx, envOpts, ["start", "Dev-T1"]);
  ok(started);
  const run = /^run: (.+)$/m.exec(started.stdout)[1];
  assert.equal(g(fx, "branch", "--show-current"), "Dev-T1");
  assert.equal(state(fx, run).status, "active");
  const calls = readGateCalls(fx);
  assert.equal(calls.length, 2);
  const expectedPaths = [
    "README.md",
    "harness/plan.md",
    "harness/tickets/Dev-T1.md",
    "harness/tickets/done/Dev-T1.md",
  ];
  const changedLines = `${expectedPaths.join("\n")}\n`;
  const [discovery, confirmation] = calls;
  assert.equal(discovery.args.length, 3);
  assert.equal(discovery.args[0], "--report-out-of-scope");
  assert.match(
    discovery.args[1],
    /\/harness\/runs\/\.scope-[^/]+\/changed\.txt$/,
  );
  assert.match(discovery.args[2], /\/harness\/runs\/\.scope-[^/]+\/allowances\.txt$/);
  assert.equal(discovery.data[discovery.args[1]], changedLines);
  assert.equal(discovery.data[discovery.args[2]], "");
  assert.equal(confirmation.args.length, 2);
  assert.equal(confirmation.args[0], discovery.args[1]);
  assert.equal(confirmation.args[1], discovery.args[2]);
  assert.equal(confirmation.data[confirmation.args[0]], changedLines);
  assert.equal(confirmation.data[confirmation.args[1]], changedLines);
  assert.deepEqual(
    fs
      .readdirSync(path.join(fx, "harness", "runs"))
      .filter((name) => name.startsWith(".scope-")),
    [],
  );

  const cleanFx = fixture({
    gateOverrides: {
      "commit-scope": scriptedCommitScopeSource({
        report: { status: 0, stdout: "OK: commit scope clean\n", stderr: "" },
        confirm: {
          status: 1,
          stdout: "",
          stderr: "FAIL: confirmation must not run\n",
        },
      }),
    },
  });
  const cleanStarted = runCli(cleanFx, { TMPDIR: gateTempRoot() }, [
    "start",
    "Dev-T1",
  ]);
  ok(cleanStarted);
  const cleanRun = /^run: (.+)$/m.exec(cleanStarted.stdout)[1];
  assert.equal(state(cleanFx, cleanRun).status, "active");
  const cleanCalls = readGateCalls(cleanFx);
  assert.equal(cleanCalls.length, 1);
  assert.equal(cleanCalls[0].args.length, 3);
  assert.equal(cleanCalls[0].args[0], "--report-out-of-scope");
  assert.equal(cleanCalls[0].data[cleanCalls[0].args[2]], "");
});

test("scope report declares only gate-reported paths and fails closed on confirmation failure", () => {
  const omittedFx = fixture({
    gateOverrides: {
      "commit-scope": scriptedCommitScopeSource({
        report: {
          status: 1,
          stdout: "",
          stderr: "FAIL: out-of-scope path: README.md\n",
        },
        confirm: {
          status: 1,
          stdout: "",
          stderr: "FAIL: out-of-scope path: harness/plan.md\n",
        },
      }),
    },
  });
  const omitted = assertStartRejectedCleanly(
    omittedFx,
    { TMPDIR: gateTempRoot() },
    /commit-scope gate: FAIL: out-of-scope path: harness\/plan\.md/,
  );
  assert.equal(
    omitted.out.trim(),
    "FAIL: commit-scope gate: FAIL: out-of-scope path: harness/plan.md",
  );
  const omissionCalls = readGateCalls(omittedFx);
  assert.equal(omissionCalls.length, 2);
  assert.equal(omissionCalls[0].args[0], "--report-out-of-scope");
  assert.equal(omissionCalls[1].args.length, 2);
  assert.equal(omissionCalls[1].args[0], omissionCalls[0].args[1]);
  assert.equal(omissionCalls[1].args[1], omissionCalls[0].args[2]);
  assert.equal(
    omissionCalls[1].data[omissionCalls[1].args[1]],
    "README.md\n",
  );

  const unsupportedPath = "tools/fixture-scripted-unsupported.txt";
  const unsupportedFx = fixture({
    profile: { ...FULL, paths: [unsupportedPath] },
    gateOverrides: {
      "commit-scope": scriptedCommitScopeSource({
        report: {
          status: 1,
          stdout: "",
          stderr: `FAIL: out-of-scope path: ${unsupportedPath}\n`,
        },
        confirm: {
          status: 1,
          stdout: "",
          stderr: `FAIL: unsupported ticket-declared allowance: ${unsupportedPath}\n`,
        },
      }),
    },
  });
  const unsupported = assertStartRejectedCleanly(
    unsupportedFx,
    { TMPDIR: gateTempRoot() },
    new RegExp(
      `commit-scope gate: FAIL: unsupported ticket-declared allowance: ${unsupportedPath.replace(/[./]/g, "\\$&")}`,
    ),
  );
  assert.equal(
    unsupported.out.trim(),
    `FAIL: commit-scope gate: FAIL: unsupported ticket-declared allowance: ${unsupportedPath}`,
  );
  const unsupportedCalls = readGateCalls(unsupportedFx);
  assert.equal(unsupportedCalls.length, 2);
  assert.equal(unsupportedCalls[0].args[0], "--report-out-of-scope");
  assert.equal(unsupportedCalls[1].args.length, 2);
  assert.equal(
    unsupportedCalls[1].data[unsupportedCalls[1].args[1]],
    `${unsupportedPath}\n`,
  );
});

test("scope report rejects malformed, duplicate, unrequested and out-of-order reports", () => {
  const unexpectedPattern =
    /commit-scope gate: unexpected gate result from out-of-scope report/;
  const malformedPattern =
    /commit-scope gate: malformed out-of-scope report/;
  const cases = [
    [
      "unexpected clean output",
      { status: 0, stdout: "OK: commit scope clean\nExtra output\n", stderr: "" },
      unexpectedPattern,
    ],
    [
      "exit 2",
      {
        status: 2,
        stdout: "",
        stderr:
          "usage: commit-scope <changed-paths.txt> [ticket-declared-allowances.txt]\n",
      },
      unexpectedPattern,
    ],
    ["empty stderr", { status: 1, stdout: "", stderr: "" }, malformedPattern],
    [
      "non-prefix line",
      { status: 1, stdout: "", stderr: "FAIL: something else: README.md\n" },
      malformedPattern,
    ],
    [
      "empty path suffix",
      { status: 1, stdout: "", stderr: "FAIL: out-of-scope path: \n" },
      malformedPattern,
    ],
    [
      "duplicate path",
      {
        status: 1,
        stdout: "",
        stderr:
          "FAIL: out-of-scope path: README.md\nFAIL: out-of-scope path: README.md\n",
      },
      malformedPattern,
    ],
    [
      "unrequested path",
      {
        status: 1,
        stdout: "",
        stderr: "FAIL: out-of-scope path: harness/roles/unrequested.md\n",
      },
      malformedPattern,
    ],
    [
      "out-of-order paths",
      {
        status: 1,
        stdout: "",
        stderr:
          "FAIL: out-of-scope path: harness/plan.md\nFAIL: out-of-scope path: README.md\n",
      },
      malformedPattern,
    ],
    [
      "unterminated report line",
      { status: 1, stdout: "", stderr: "FAIL: out-of-scope path: README.md" },
      malformedPattern,
    ],
  ];
  for (const [name, report, pattern] of cases) {
    const fx = fixture({
      gateOverrides: {
        "commit-scope": scriptedCommitScopeSource({
          report,
          confirm: {
            status: 1,
            stdout: "",
            stderr: "FAIL: confirmation must not run\n",
          },
        }),
      },
    });
    const result = assertStartRejectedCleanly(
      fx,
      { TMPDIR: gateTempRoot() },
      pattern,
    );
    assert.match(result.out, /^FAIL: commit-scope gate: /m, name);
    const calls = readGateCalls(fx);
    assert.equal(calls.length, 1, name);
    assert.equal(calls[0].args.length, 3, name);
    assert.equal(calls[0].args[0], "--report-out-of-scope", name);
  }
});

test("scope rejections keep exact messages for undeclared, unsupported, neighboring, invalid and symlink paths", () => {
  const { fx: manualFx, run: manualRun } = manualFixtureWithGates({
    "commit-scope": loggingCommitScopeSource(),
  });
  const manualEnv = { TMPDIR: gateTempRoot() };
  const entry = g(manualFx, "rev-parse", "HEAD");
  write(manualFx, "harness/roles/forbidden.md", "out of scope\n");
  g(manualFx, "add", "harness/roles/forbidden.md");
  g(manualFx, "commit", "-q", "-m", "out of scope");
  const final = g(manualFx, "rev-parse", "HEAD");
  fails(
    runCli(manualFx, manualEnv, [
      "manual-manifest",
      manualRun,
      "1",
      entry,
      final,
    ]),
    /commit-scope gate failed; manifest retained: FAIL: out-of-scope path: harness\/roles\/forbidden\.md/,
  );
  const manualLog = fs.readFileSync(
    path.join(manualFx, manualRun, "run.log"),
    "utf8",
  );
  assert.ok(
    manualLog.includes(
      `implementation commit-scope gate pass 1: java harness/gates/commit-scope.java ${manualRun}/changed-paths-1.txt ${manualRun}/allowances.txt; exit 1; FAIL: out-of-scope path: harness/roles/forbidden.md`,
    ),
    manualLog,
  );
  const manualCalls = readGateCalls(manualFx);
  assert.equal(manualCalls.length, 1);
  assert.deepEqual(manualCalls[0].args, [
    `${manualRun}/changed-paths-1.txt`,
    `${manualRun}/allowances.txt`,
  ]);
  assert.ok(!manualCalls[0].args.includes("--report-out-of-scope"));

  for (const unsupportedPath of [
    "tools/unlisted-unsupported.txt",
    "harness/gates/CommitScopeTest.java.bak",
  ]) {
    const fx = fixture({
      profile: { ...FULL, paths: [unsupportedPath] },
      gateOverrides: { "commit-scope": loggingCommitScopeSource() },
    });
    const result = assertStartRejectedCleanly(
      fx,
      { TMPDIR: gateTempRoot() },
      new RegExp(
        `commit-scope gate: FAIL: unsupported ticket-declared allowance: ${unsupportedPath.replace(/[./]/g, "\\$&")}`,
      ),
    );
    assert.equal(
      result.out.trim(),
      `FAIL: commit-scope gate: FAIL: unsupported ticket-declared allowance: ${unsupportedPath}`,
    );
    const calls = readGateCalls(fx);
    assert.equal(calls.length, 2);
    assert.equal(calls[0].args[0], "--report-out-of-scope");
    assert.equal(calls[1].args.length, 2);
    assert.equal(calls[1].args[0], calls[0].args[1]);
    assert.equal(calls[1].args[1], calls[0].args[2]);
    const changedLines = `${[
      unsupportedPath,
      "harness/plan.md",
      "harness/tickets/Dev-T1.md",
      "harness/tickets/done/Dev-T1.md",
    ].join("\n")}\n`;
    assert.equal(calls[0].data[calls[0].args[1]], changedLines);
    assert.equal(calls[1].data[calls[1].args[1]], changedLines);
  }

  const invalidFx = fixture({
    profile: { ...FULL, paths: ["learnings/../escape.md"] },
    gateOverrides: { "commit-scope": loggingCommitScopeSource() },
  });
  const invalid = assertStartRejectedCleanly(
    invalidFx,
    { TMPDIR: gateTempRoot() },
    /FAIL: unsafe path: "learnings\/\.\.\/escape\.md"/,
  );
  assert.match(invalid.out, /unsafe path/);
  assert.equal(readGateCalls(invalidFx).length, 0);

  const symlinkFx = fixture({
    profile: { ...FULL, paths: ["docs-link.md"] },
    gateOverrides: { "commit-scope": loggingCommitScopeSource() },
  });
  assertStartRejectedCleanly(
    symlinkFx,
    { TMPDIR: gateTempRoot() },
    /FAIL: symlinks are not allowed: docs-link\.md/,
  );
  assert.equal(readGateCalls(symlinkFx).length, 0);
});

test("ticket-assigned gate extension probes keep the default two-argument protocol", () => {
  const envOpts = { TMPDIR: gateTempRoot() };
  const loaded = loggingCommitScopeSource();
  const fx = fixture({
    ticket: ticketText(
      "Dev-T1",
      "First",
      extProfile(),
      extList([EXT_A, EXT_B]),
    ),
    gateOverrides: { "commit-scope": loaded },
  });
  const started = runCli(fx, envOpts, ["start", "Dev-T1"]);
  ok(started);
  const run = /^run: (.+)$/m.exec(started.stdout)[1];
  const s = state(fx, run);
  assert.equal(s.status, "active");
  assert.deepEqual(s.pendingGateExtensions, [EXT_A, EXT_B]);
  const runLog = fs.readFileSync(path.join(fx, run, "run.log"), "utf8");
  assert.match(
    runLog,
    /pending ticket-assigned gate extensions: tools\/fixture-extension-a\.txt, tools\/fixture-extension-b\.txt/,
  );
  const startCalls = readGateCalls(fx);
  assert.equal(startCalls.length, 6);
  const probes = startCalls.slice(0, 4);
  for (const [index, entry] of [EXT_A, EXT_B].entries()) {
    const emptyProbe = probes[index * 2];
    const declaredProbe = probes[index * 2 + 1];
    for (const probe of [emptyProbe, declaredProbe]) {
      assert.equal(probe.args.length, 2);
      assert.ok(!probe.args.includes("--report-out-of-scope"));
    }
    assert.equal(emptyProbe.args[0], declaredProbe.args[0]);
    assert.equal(emptyProbe.data[emptyProbe.args[0]], `${entry}\n`);
    assert.equal(emptyProbe.data[emptyProbe.args[1]], "");
    assert.equal(declaredProbe.data[declaredProbe.args[0]], `${entry}\n`);
    assert.equal(declaredProbe.data[declaredProbe.args[1]], `${entry}\n`);
  }
  assert.equal(startCalls[4].args[0], "--report-out-of-scope");
  assert.equal(startCalls[5].args.length, 2);

  write(
    fx,
    "harness/gates/commit-scope.java",
    extendGate(loaded, [EXT_A, EXT_B]),
  );
  write(fx, EXT_A, "a\n");
  write(fx, EXT_B, "b\n");
  ok(runCli(fx, envOpts, ["check", run]));
  assert.equal(state(fx, run).check.ok, true);
  const later = readGateCalls(fx).slice(startCalls.length);
  assert.equal(later.length, 6);
  const checkProbes = later.slice(0, 4);
  for (const [index, entry] of [EXT_A, EXT_B].entries()) {
    const undeclaredProbe = checkProbes[index * 2];
    const declaredProbe = checkProbes[index * 2 + 1];
    for (const probe of [undeclaredProbe, declaredProbe]) {
      assert.equal(probe.args.length, 2);
      assert.ok(!probe.args.includes("--report-out-of-scope"));
    }
    assert.equal(undeclaredProbe.args[0], declaredProbe.args[0]);
    assert.equal(undeclaredProbe.data[undeclaredProbe.args[0]], `${entry}\n`);
    assert.equal(undeclaredProbe.data[undeclaredProbe.args[1]], "");
    assert.equal(declaredProbe.data[declaredProbe.args[0]], `${entry}\n`);
    assert.equal(declaredProbe.data[declaredProbe.args[1]], `${entry}\n`);
  }
  assert.equal(later[4].args[0], "--report-out-of-scope");
  assert.equal(later[5].args.length, 2);
});

test("manual declaration-only correction record validates and rejects technical gaps", () => {
  const { fx, run } = manualFixture();
  const sha = g(fx, "rev-parse", "HEAD");
  const baseLog = finalizedManualRecord(fx, run);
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
  const correctionLines = [
    `- 2026-12-03T12:01:10+01:00 Implementor dispatched pass 1 declaration-only correction; ticket harness/tickets/Dev-T1.md; source artifact ${handoffRel}; declaration LEARNINGS:; gap missing; required form plain first-column LEARNINGS: declaration under What was done; record ${recordRel}`,
    `- 2026-12-03T12:01:20+01:00 Implementor returned pass 1 commit ${sha}; handoff ${handoffRel}; declaration-only correction; record ${recordRel}`,
    `- 2026-12-03T12:01:30+01:00 handoff-completeness gate pass 1 rerun after declaration-only correction: java harness/gates/handoff-complete.java ${handoffRel}; exit 0; OK: handoff note complete`,
    `- 2026-12-03T12:01:40+01:00 commit-scope gate pass 1 rerun after declaration-only correction: java harness/gates/commit-scope.java ${run}/changed-paths-1.txt ${run}/allowances.txt; exit 0; OK: commit scope clean`,
  ];
  const anchor = `- 2026-12-03T12:01:00+01:00 Implementor returned pass 1 commit ${sha}`;
  const logPath = path.join(runAbs, "run.log");
  const logWithCorrection = baseLog.replace(
    anchor,
    `${anchor}\n${correctionLines.join("\n")}`,
  );
  write(fx, `${run}/run.log`, logWithCorrection);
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
    implementationSha: sha,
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
  const beforeSnapshot = manualRunSnapshot(fx, run);
  const headBefore = g(fx, "rev-parse", "HEAD");
  const statusBefore = g(fx, "status", "--porcelain");
  ok(cli(fx, "manual-record-check", run));
  assert.deepEqual(manualRunSnapshot(fx, run), beforeSnapshot);
  assert.equal(g(fx, "rev-parse", "HEAD"), headBefore);
  assert.equal(g(fx, "status", "--porcelain"), statusBefore);
  const checkedLog = fs.readFileSync(logPath, "utf8");
  assert.match(checkedLog, /^- Implementor passes: 1(?:\s|$)/m);
  assert.match(checkedLog, /^- Revise cycles: 0(?:\s|$)/m);
  assert.match(checkedLog, /^- Evaluator passes: 1(?:\s|$)/m);

  const recordPattern = (condition) =>
    new RegExp(`declaration-correction-1\\.json.*${condition}`);
  const expectReject = (pattern) => {
    const before = manualRunSnapshot(fx, run);
    fails(cli(fx, "manual-record-check", run), pattern);
    assert.deepEqual(manualRunSnapshot(fx, run), before);
  };

  writeRecord({ correctionClass: "missing-evidence" });
  expectReject(recordPattern("correctionClass must be declaration-only"));
  writeRecord({ declaration: "missing scenario evidence" });
  expectReject(recordPattern("declaration has an unsupported value"));
  writeRecord({ implementationSha: "0".repeat(40) });
  expectReject(
    recordPattern(
      "implementationSha conflicts with the recorded Implementor returned pass commit bullet",
    ),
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
    logWithCorrection.replaceAll(recordName, "declaration-correction-9.json"),
  );
  expectReject(
    recordPattern(
      "record filename is absent from a run-log declaration-only correction bullet",
    ),
  );
  write(fx, `${run}/run.log`, logWithCorrection);

  writeRecord({ correctedArtifactSha256: "f".repeat(64) });
  expectReject(
    recordPattern(
      "correctedArtifactSha256 does not match the current artifact hash",
    ),
  );
});
