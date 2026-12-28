// Public-CLI tests use unique temporary repositories and never touch real run data.
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { test } from "node:test";
import { REAL, BASE, FULL, HANDOFF, sh, g, cli, write, ticketText, fixture, begin, state, ok, fails, recordToolPassEvents, committedFullRun, approvalFor, assertNoCloseout, GATE, EXT_A, EXT_B, EXT_HEADING, extList, extProfile, extFixture, assertStartRejected, extendGate } from "./run-ticket-test-helpers.mjs";

test("learning path validation rejects invalid names, file kinds, deletions and renames", () => {
  const { fx, run, implementation } = committedFullRun();
  const invalid = [
    "learnings/nested/topic.md",
    "learnings/topic.txt",
    "learnings/topic.MD",
    "learnings/Upper.md",
    "learnings/under_score.md",
    "learnings/.md",
    "learnings/-leading.md",
    "learnings/repeated--hyphen.md",
    "learnings/README.md",
  ];
  for (const rel of invalid) {
    write(fx, rel, "# Invalid topic\n");
    fails(cli(fx, "check", run), /invalid learning closeout path/);
    assertNoCloseout(fx, run, implementation);
    fs.rmSync(path.join(fx, rel), { force: true });
    if (rel.includes("/nested/")) {
      fs.rmSync(path.join(fx, "learnings/nested"), { recursive: true, force: true });
    }
  }

  const linked = path.join(fx, "learnings/symlink-topic.md");
  fs.symlinkSync("../README.md", linked);
  fails(cli(fx, "check", run), /symlinks are not allowed/);
  assertNoCloseout(fx, run, implementation);
  fs.unlinkSync(linked);

  fs.unlinkSync(path.join(fx, "learnings/existing-topic.md"));
  fails(cli(fx, "check", run), /regular file/);
  assertNoCloseout(fx, run, implementation);
  g(fx, "checkout", "--", "learnings/existing-topic.md");

  fs.renameSync(
    path.join(fx, "learnings/existing-topic.md"),
    path.join(fx, "learnings/renamed-topic.md"),
  );
  fails(cli(fx, "check", run), /regular file/);
  assertNoCloseout(fx, run, implementation);
  fs.unlinkSync(path.join(fx, "learnings/renamed-topic.md"));
  g(fx, "checkout", "--", "learnings/existing-topic.md");

  const traversal = fixture({
    profile: { ...FULL, paths: ["learnings/../escape.md"] },
  });
  fails(cli(traversal, "route", "Dev-T1"), /unsafe path/);

  const { fx: parentFx, run: parentRun, implementation: parentImpl } =
    committedFullRun({ seedTopic: null });
  const outside = fs.mkdtempSync(path.join(BASE, "outside-learnings-"));
  write(outside, "topic.md", "# Linked parent\n");
  fs.symlinkSync(outside, path.join(parentFx, "learnings"));
  fails(cli(parentFx, "check", parentRun), /invalid learning closeout path|symlinks/);
  assertNoCloseout(parentFx, parentRun, parentImpl);
});

test("approval is exact, revision-bound and required after implementation commit", () => {
  const fx = fixture({ profile: FULL });
  const run = begin(fx);
  const baseline = state(fx, run).baselineSha;
  write(fx, "README.md", "# Implementation\n");
  ok(cli(fx, "check", run));
  write(fx, `${run}/handoff-1.md`, HANDOFF);
  fails(cli(fx, "closeout", run), /status committed/);
  assert.equal(g(fx, "rev-parse", "HEAD"), baseline);
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/Dev-T1.md")));

  ok(cli(fx, "commit", run, "Commit implementation"));
  const implementation = g(fx, "rev-parse", "HEAD");
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  write(fx, "learnings/topic.md", "# Checked topic\n");
  ok(cli(fx, "check", run));
  const good = {
    ticket: "Dev-T1",
    ticketHash: state(fx, run).ticketHash,
    sha: implementation,
    verdict: "pass",
    reviewer: "evaluator",
  };
  for (const [name, value, pattern] of [
    [
      "wrong-ticket.json",
      { ...good, ticket: "Dev-T2" },
      /approval must be exactly.*differing fields: ticket \(expected "Dev-T1", received "Dev-T2"\)/,
    ],
    [
      "wrong-ticket-hash.json",
      { ...good, ticketHash: "0".repeat(64) },
      /approval must be exactly.*differing fields: ticketHash \(expected "[0-9a-f]+", received "0{64}"\)/,
    ],
    [
      "wrong-sha.json",
      { ...good, sha: baseline },
      /approval must be exactly.*differing fields: sha \(expected "[0-9a-f]+", received "[0-9a-f]+"\)/,
    ],
    [
      "wrong-verdict.json",
      { ...good, verdict: "revise" },
      /approval must be exactly.*differing fields: verdict \(expected "pass", received "revise"\)/,
    ],
    [
      "extra-field.json",
      { ...good, extra: true },
      /approval must be exactly.*unexpected keys: extra/,
    ],
    [
      "missing-reviewer.json",
      { ...good, reviewer: undefined },
      /approval must be exactly.*missing keys: reviewer/,
    ],
  ]) {
    fails(
      cli(fx, "closeout", run, approvalFor(fx, run, implementation, value)),
      pattern,
    );
    assertNoCloseout(fx, run, implementation);
  }
  const outside = path.join(fx, "harness/runs/outside-approval.json");
  write(fx, "harness/runs/outside-approval.json", JSON.stringify(good));
  fails(cli(fx, "closeout", run, outside), /inside the run folder/);
  fs.symlinkSync("approval.json", path.join(fx, run, "linked-approval.json"));
  fails(
    cli(fx, "closeout", run, `${run}/linked-approval.json`),
    /regular file directly inside the run folder/,
  );
  assertNoCloseout(fx, run, implementation);
  ok(cli(fx, "closeout", run, approvalFor(fx, run, implementation)));
  assert.equal(state(fx, run).outcome, "done");
});

test("topic output does not hide implementation, repository, ticket, ledger or target drift", () => {
  const cases = [
    {
      name: "implementation",
      mutate(fx) {
        write(fx, "README.md", "# Changed implementation\n");
      },
      error: /implementation drift/,
    },
    {
      name: "tracked file outside profile",
      mutate(fx) {
        write(fx, "backend/build.gradle", "// changed outside profile\n");
      },
      error: /implementation drift/,
    },
    {
      name: "ticket and profile",
      mutate(fx) {
        write(
          fx,
          "harness/tickets/Dev-T1.md",
          ticketText("Dev-T1", "First", {
            ...FULL,
            checks: [{ cwd: ".", argv: ["node", "-e", "process.exit(0)"] }],
          }),
        );
      },
      error: /ticket specification changed/,
    },
    {
      name: "ledger",
      mutate(fx) {
        const plan = fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8");
        write(fx, "harness/plan.md", plan.replace("Second", "Other title"));
      },
      error: /plan\.md differs/,
    },
    {
      name: "target tip",
      mutate(fx, run) {
        const baseline = state(fx, run).baselineSha;
        const tree = g(fx, "rev-parse", `${baseline}^{tree}`);
        const advanced = g(
          fx,
          "commit-tree",
          tree,
          "-p",
          baseline,
          "-m",
          "advance target",
        );
        g(fx, "update-ref", "refs/heads/main", advanced);
      },
      error: /target branch main is missing or advanced/,
    },
  ];
  for (const item of cases) {
    const { fx, run, implementation } = committedFullRun({ seedTopic: null });
    write(fx, "learnings/held-topic.md", "# Held topic\n");
    item.mutate(fx, run);
    fails(
      cli(
        fx,
        "closeout",
        run,
        approvalFor(fx, run, implementation),
      ),
      /no successful check matches|implementation drift: changed paths differ|ticket specification changed|plan\.md differs|target branch main is missing or advanced/,
    );
    assertNoCloseout(fx, run, implementation);
    fails(cli(fx, "check", run), item.error);
    assertNoCloseout(fx, run, implementation);
  }
});

test("closeout formatting and scope failures do not move the ticket", () => {
  const formatting = committedFullRun({ seedTopic: null });
  write(formatting.fx, "learnings/topic.md", "# Valid topic\n");
  ok(cli(formatting.fx, "check", formatting.run));
  write(
    formatting.fx,
    "frontend/node_modules/.bin/prettier",
    "#!/bin/sh\nexit 3\n",
    0o755,
  );
  fails(
    cli(
      formatting.fx,
      "closeout",
      formatting.run,
      approvalFor(
        formatting.fx,
        formatting.run,
        formatting.implementation,
      ),
    ),
    /prettier failed/,
  );
  assertNoCloseout(formatting.fx, formatting.run, formatting.implementation);

  const source = fs.readFileSync(
    path.join(REAL, "harness/gates/commit-scope.java"),
    "utf8",
  );
  const needle =
    "if (!isBuiltIn(path) && !(isDeclarable(path) && declared.contains(path))) {";
  assert.ok(source.includes(needle));
  const rejectingGate = source.replace(
    needle,
    `if (path.startsWith("learnings/")) {
                return new Result(1, "FAIL: out-of-scope path: " + path);
            }
            ${needle}`,
  );
  const scoped = committedFullRun({
    seedTopic: null,
    gateOverrides: { "commit-scope": rejectingGate },
  });
  write(scoped.fx, "learnings/topic.md", "# Valid topic\n");
  ok(cli(scoped.fx, "check", scoped.run));
  fails(
    cli(
      scoped.fx,
      "closeout",
      scoped.run,
      approvalFor(scoped.fx, scoped.run, scoped.implementation),
    ),
    /commit-scope gate/,
  );
  assertNoCloseout(scoped.fx, scoped.run, scoped.implementation);
});

test("start records pending ticket-assigned gate extensions", () => {
  const fx = extFixture(extList([EXT_B, EXT_A]));
  const run = begin(fx);
  assert.equal(g(fx, "branch", "--show-current"), "Dev-T1");
  assert.match(
    fs.readFileSync(path.join(fx, "harness/plan.md"), "utf8"),
    /\| \[Dev-T1\]\(tickets\/Dev-T1\.md\) \| in-progress \| First \| \|/,
  );
  const s = state(fx, run);
  assert.equal(s.status, "active");
  assert.deepEqual(s.pendingGateExtensions, [EXT_B, EXT_A]);
  const lines = fs
    .readFileSync(path.join(fx, run, "run.log"), "utf8")
    .split("\n")
    .filter((line) => line.includes(EXT_A) || line.includes(EXT_B));
  assert.equal(lines.length, 1, lines.join("\n"));
  assert.match(
    lines[0],
    /pending ticket-assigned gate extensions: tools\/fixture-extension-b\.txt, tools\/fixture-extension-a\.txt$/,
  );
});

test("start still rejects unlisted unsupported paths", () => {
  const unsupported = "tools/unlisted-unsupported.txt";
  const message = new RegExp(
    `commit-scope gate: FAIL: unsupported ticket-declared allowance: ${unsupported.replace(/[./]/g, "\\$&")}`,
  );
  assertStartRejected(
    fixture({ profile: extProfile([unsupported]) }),
    message,
  );
  assertStartRejected(
    extFixture(extList([EXT_A]), extProfile([GATE, EXT_A, unsupported])),
    message,
  );
  const fx = fixture({ profile: FULL });
  const run = begin(fx);
  assert.ok(!("pendingGateExtensions" in state(fx, run)));
});

test("start rejects a gate-extension entry that is not a profile path", () => {
  assertStartRejected(
    extFixture(
      extList([EXT_A, "tools/not-in-profile.txt"]),
      extProfile([GATE, EXT_A]),
    ),
    /ticket-assigned gate extension tools\/not-in-profile\.txt: not an exact profile path/,
  );
});

test("start rejects gate extensions when commit-scope.java is not a profile path", () => {
  assertStartRejected(
    extFixture(extList([EXT_A]), extProfile([EXT_A])),
    /ticket-assigned gate extensions require harness\/gates\/commit-scope\.java as a profile path/,
  );
});

test("start rejects directory, prefix, wildcard and dot-segment gate-extension entries", () => {
  const cases = [
    {
      entry: "backend/src",
      paths: [GATE, "backend/src"],
      pattern: /gate extension backend\/src: names an existing directory/,
    },
    {
      entry: "tools/ext",
      paths: [GATE, "tools/ext", "tools/ext/a.txt"],
      pattern: /gate extension tools\/ext: is a prefix of profile path tools\/ext\/a\.txt/,
    },
    {
      entry: "tools/ext/",
      paths: [GATE, "tools/ext/a.txt"],
      pattern: /gate extension tools\/ext\/: unsafe path/,
    },
    {
      entry: "tools/*.txt",
      paths: [GATE, "tools/a.txt"],
      pattern: /gate extension tools\/\*\.txt: unsafe path/,
    },
    {
      entry: "tools/./a.txt",
      paths: [GATE, "tools/a.txt"],
      pattern: /gate extension tools\/\.\/a\.txt: unsafe path/,
    },
    {
      entry: "tools/../a.txt",
      paths: [GATE, "a.txt"],
      pattern: /gate extension tools\/\.\.\/a\.txt: unsafe path/,
    },
  ];
  for (const { entry, paths, pattern } of cases) {
    assertStartRejected(extFixture(extList([entry]), extProfile(paths)), pattern);
  }
});

test("start rejects duplicate gate-extension entries", () => {
  assertStartRejected(
    extFixture(extList([EXT_A, EXT_B, EXT_A])),
    /duplicate ticket-assigned gate-extension entry: tools\/fixture-extension-a\.txt/,
  );
});

test("start rejects malformed or ambiguous gate-extension lists", () => {
  const line = /malformed ticket-assigned gate-extension line/;
  const heading = /malformed ticket-assigned gate-extension heading/;
  const cases = [
    [`${EXT_HEADING}\n\n`, /empty ticket-assigned gate-extension list/],
    [`${EXT_HEADING}\n\n- \`${EXT_A}\`\nThese are pending.\n\n`, line],
    [`${EXT_HEADING}\n\nNone.\n\n`, line],
    [`${EXT_HEADING}\n\n* \`${EXT_A}\`\n\n`, line],
    [`${EXT_HEADING}\n\n1. \`${EXT_A}\`\n\n`, line],
    [`${EXT_HEADING}\n\n  - \`${EXT_A}\`\n\n`, line],
    [`${EXT_HEADING}\n\n- \`${EXT_A}\`\n  - \`${EXT_B}\`\n\n`, line],
    [`${EXT_HEADING}\n\n- ${EXT_A}\n\n`, line],
    [`${EXT_HEADING}\n\n- \`${EXT_A}\` (pending)\n\n`, line],
    [`${EXT_HEADING}\n\n- \`${EXT_A}\` \`${EXT_B}\`\n\n`, line],
    [`${EXT_HEADING}\n\n<!-- \`${EXT_A}\` -->\n\n`, line],
    [`${EXT_HEADING}\n\n\`\`\`text\n- \`${EXT_A}\`\n\`\`\`\n\n`, line],
    [extList([EXT_A], "## Ticket-assigned gate extensions"), heading],
    [extList([EXT_A], "#### Ticket-assigned gate extensions"), heading],
    [extList([EXT_A], "### Ticket-assigned gate extension"), heading],
    [extList([EXT_A], "### ticket-assigned gate extensions"), heading],
    [extList([EXT_A], "### Ticket-Assigned  Gate   Extensions"), heading],
    [
      `${extList([EXT_A])}${extList([EXT_B])}`,
      /ambiguous ticket-assigned gate-extension list: 2 candidate headings/,
    ],
    [
      `${extList([EXT_A])}${extList([EXT_B], "## ticket-assigned gate extensions")}`,
      /ambiguous ticket-assigned gate-extension list: 2 candidate headings/,
    ],
  ];
  for (const [extra, pattern] of cases) {
    assertStartRejected(extFixture(extra), pattern);
  }
});

test("start fails closed for gate-extension entries that are already permitted", () => {
  assertStartRejected(
    extFixture(
      extList([EXT_A, "README.md"]),
      extProfile([GATE, EXT_A, "README.md"]),
    ),
    /ticket-assigned gate extension README\.md is already declarable by the gate; refine the ticket/,
  );
  assertStartRejected(
    extFixture(
      extList(["Makefile", EXT_A]),
      extProfile([GATE, "Makefile", EXT_A]),
    ),
    /ticket-assigned gate extension Makefile is already permitted by the gate without declaration; refine the ticket/,
  );
});

test("check, commit and closeout require the gate to support pending extensions", () => {
  const fx = extFixture(extList([EXT_A, EXT_B]));
  const run = begin(fx);
  const statePath = path.join(fx, run, "state.json");
  const original = fs.readFileSync(path.join(fx, GATE), "utf8");
  const extended = extendGate(original, [EXT_A, EXT_B]);
  const withState = (edit, fn) => {
    const saved = fs.readFileSync(statePath);
    const next = JSON.parse(saved.toString("utf8"));
    edit(next);
    fs.writeFileSync(statePath, `${JSON.stringify(next, null, 2)}\n`);
    try {
      fn();
    } finally {
      fs.writeFileSync(statePath, saved);
    }
  };
  const checkDirs = () =>
    fs.readdirSync(path.join(fx, run)).filter((n) => n.startsWith("check-"));
  const mismatch =
    /recorded pendingGateExtensions .* differ from the ticket list/;
  const unsupported =
    /commit-scope gate does not support ticket-assigned gate extension tools\/fixture-extension-a\.txt as an exact declaration/;

  write(fx, EXT_A, "a\n");
  write(fx, EXT_B, "b\n");
  fails(cli(fx, "check", run), unsupported);
  assert.deepEqual(checkDirs(), []);
  assert.match(state(fx, run).failure.message, /tools\/fixture-extension-a\.txt/);

  write(fx, GATE, extended);
  withState(
    (s) => {
      s.pendingGateExtensions = [EXT_B, EXT_A];
    },
    () => fails(cli(fx, "check", run), mismatch),
  );
  withState(
    (s) => {
      delete s.pendingGateExtensions;
    },
    () => fails(cli(fx, "check", run), /not recorded in the run state/),
  );
  assert.deepEqual(checkDirs(), []);
  ok(cli(fx, "check", run));
  assert.equal(state(fx, run).status, "checked");

  const baseline = g(fx, "rev-parse", "HEAD");
  withState(
    (s) => {
      s.pendingGateExtensions = [EXT_A];
    },
    () => fails(cli(fx, "commit", run, "Too early"), mismatch),
  );
  assert.equal(g(fx, "rev-parse", "HEAD"), baseline);
  write(fx, GATE, original);
  fails(cli(fx, "commit", run, "Unsupported gate"), unsupported);
  assert.equal(g(fx, "diff", "--cached", "--name-only"), "");
  assert.equal(g(fx, "rev-parse", "HEAD"), baseline);
  write(fx, GATE, extended);
  ok(cli(fx, "commit", run, "Extend the fixture gate"));
  const implementation = g(fx, "rev-parse", "HEAD");
  assert.notEqual(implementation, baseline);
  assert.deepEqual(
    g(fx, "show", "--name-only", "--format=", implementation)
      .split("\n")
      .sort(),
    [GATE, EXT_A, EXT_B].sort(),
  );

  write(fx, `${run}/handoff-1.md`, HANDOFF);
  write(fx, `${run}/evaluation-1.md`, "Pass\n");
  recordToolPassEvents(fx, run, 1, implementation, "pass");
  const approval = approvalFor(fx, run, implementation);
  withState(
    (s) => {
      s.pendingGateExtensions = [EXT_A, EXT_B, "tools/other.txt"];
    },
    () => fails(cli(fx, "closeout", run, approval), mismatch),
  );
  assertNoCloseout(fx, run, implementation);
  write(fx, GATE, original);
  fails(cli(fx, "closeout", run, approval), unsupported);
  assertNoCloseout(fx, run, implementation);
  write(fx, GATE, extended);
  const done = cli(fx, "closeout", run, approval);
  ok(done);
  assert.match(done.stdout, /done/);
  assert.equal(state(fx, run).outcome, "done");
  assert.ok(fs.existsSync(path.join(fx, "harness/tickets/done/Dev-T1.md")));
});
