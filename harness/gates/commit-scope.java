import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

class CommitScope {

    static final String[] ALLOWED_PREFIXES = {
        "backend/src/",
        "frontend/src/",
        "frontend/scripts/"
    };
    static final String[] ALLOWED_FILES = {
        ".gitignore",
        ".env.example",
        "Makefile",
        "frontend/index.html",
        "frontend/package.json",
        "frontend/public/favicon.ico",
        "harness/gates/commit-scope.java"
    };
    static final Set<String> DECLARABLE_PATHS = Set.of(
        ".github/agents/evaluator.agent.md",
        ".github/agents/implementor.agent.md",
        ".github/agents/lightweight.agent.md",
        ".github/agents/orchestrator.agent.md",
        ".github/agents/ticket-author.agent.md",
        "README.md",
        "harness/README.md",
        "harness/token-usage-backlog.md",
        "harness/roles/lightweight.md",
        "harness/scripts/run-ticket.mjs",
        "harness/scripts/run-ticket.node-test.mjs",
        "frontend/tools/browser-check.cli-fixture.mjs",
        "frontend/tools/browser-check.lifecycle.mjs",
        "frontend/tools/browser-check.mjs",
        "docs/SPEC.md",
        "backend/SPEC.md",
        "frontend/SPEC.md",
        "backend/DEV-GUIDELINES.md",
        "frontend/DEV-GUIDELINES.md",
        "contracts/openapi.yaml",
        "harness/roles/orchestrator.md",
        "harness/roles/evaluator.md",
        "harness/plan.md",
        "harness/roles/ticket-author.md",
        "harness/roles/implementor.md",
        "harness/roles/learner.md",
        "harness/roles/auditor.md",
        "harness/roles/archiver.md",
        "harness/gates/archive-migration-test.py",
        "harness/gates/evaluator-evidence-test.py",
        "harness/gates/evaluator-invocation-contract-test.py",
        "harness/gates/evaluator-response-format-test.py",
        "harness/gates/implementor-guidance-test.py",
        "harness/gates/orchestrator-contract-test.py",
        "harness/gates/ticket-verification-contract-test.py",
        "harness/gates/token-cost-test.py",
        "harness/gates/human-acceptance-test.py",
        "harness/gates/lesson-application-test.py",
        "harness/gates/ticket-type-contract-test.py",
        "harness/gates/handoff-complete.java",
        "harness/gates/preflight.java",
        "harness/runs/archive/README.md",
        "harness/runs/archive/runs/README.md",
        "harness/runs/archive/audits/README.md",
        "harness/lessons/archive/README.md",
        "harness/archive/README.md",
        "harness/archive/audits/README.md",
        "harness/archive/lessons/README.md",
        "harness/archive/runs/README.md",
        "harness/templates/ticket.md",
        "learnings/README.md",
        "harness/templates/human-acceptance.md",
        "docs/user-guide-content/admin.md",
        "docs/user-guide-content/pilot.md",
        "docs/user-guide-content/viewer.md",
        "frontend/tools/user-guide.mjs",
        "frontend/tools/user-guide.node-test.mjs"
    );
    static final Pattern TICKET_PATH = Pattern.compile(
        "harness/tickets/(?:done/)?(?:Agent|Feature|Bug|Dev|Optimization|FL)-T[1-9][0-9]*\\.md"
    );
    static final Pattern LEARNING_PATH = Pattern.compile(
        "learnings/orchestrator/[a-z0-9]+(?:-[a-z0-9]+)*\\.md"
    );
    static final Pattern CHECK_PATH = Pattern.compile(
        "harness/checks/Compliance-[0-9]{2}\\.md"
    );
    static final Pattern LESSON_PATH = Pattern.compile(
        "harness/lessons/lesson-(?:(?:Agent|Feature|Bug|Dev|Optimization|FL)-T[1-9][0-9]*"
            + "|Compliance-[0-9]{2})-[0-9]{8}-[0-9]{4}\\.md"
    );
    static final Pattern ARCHIVED_LESSON_PATH = Pattern.compile(
        "harness/lessons/archive/lesson-(?:(?:Agent|Feature|Bug|Dev|Optimization|FL)-T[1-9][0-9]*"
            + "|Compliance-[0-9]{2})-[0-9]{8}-[0-9]{4}\\.md"
    );

    record Result(int status, String message) { }
    record Fixture(String name, List<String> paths, List<String> allowances, int expected) { }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--self-test")) {
            runSelfTests();
            return;
        }
        if (args.length == 0) {
            System.err.println(
                "usage: commit-scope <changed-paths.txt> [ticket-declared-allowances.txt]"
            );
            System.exit(2);
        }
        if (args.length > 2) {
            System.err.println("FAIL: unexpected arguments");
            System.exit(2);
        }
        Path allowances = args.length == 2 ? Path.of(args[1]) : null;
        Result result = evaluate(Path.of(args[0]), allowances);
        if (result.status() == 0) {
            System.out.println(result.message());
        } else {
            System.err.println(result.message());
            System.exit(result.status());
        }
    }

    static Result evaluate(Path changedPathsFile, Path allowanceFile) throws IOException {
        Set<String> declared = new HashSet<>();
        if (allowanceFile != null) {
            for (String entry : Files.readAllLines(allowanceFile)) {
                String candidate = entry.trim();
                if (candidate.isEmpty()) {
                    continue;
                }
                if (!isDeclarable(candidate) && !isBuiltInFile(candidate)
                    && !LEARNING_PATH.matcher(candidate).matches()) {
                    return new Result(
                        1, "FAIL: unsupported ticket-declared allowance: " + candidate
                    );
                }
                declared.add(candidate);
            }
        }

        List<String> paths = Files.readAllLines(changedPathsFile);
        for (int i = 0; i < paths.size(); i++) {
            String path = paths.get(i);
            if (i == 0 && path.startsWith("\uFEFF")) {
                path = path.substring(1);
            }
            if (path.isBlank()) {
                continue;
            }
            if (!isBuiltIn(path) && !(isDeclarable(path) && declared.contains(path))) {
                return new Result(1, "FAIL: out-of-scope path: " + path);
            }
        }
        return new Result(0, "OK: commit scope clean");
    }

    static boolean isBuiltIn(String path) {
        for (String prefix : ALLOWED_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return isBuiltInFile(path) || LEARNING_PATH.matcher(path).matches();
    }

    static boolean isBuiltInFile(String path) {
        for (String file : ALLOWED_FILES) {
            if (path.equals(file)) {
                return true;
            }
        }
        return false;
    }

    static boolean isDeclarable(String path) {
        return DECLARABLE_PATHS.contains(path)
            || TICKET_PATH.matcher(path).matches()
            || CHECK_PATH.matcher(path).matches()
            || LESSON_PATH.matcher(path).matches()
            || ARCHIVED_LESSON_PATH.matcher(path).matches();
    }

    static void runSelfTests() throws Exception {
        Path worktree = Path.of("").toAbsolutePath().normalize();
        Path tempRoot = Path.of(System.getProperty("java.io.tmpdir"))
            .toAbsolutePath().normalize();
        if (tempRoot.startsWith(worktree)) {
            tempRoot = Path.of("/tmp").toAbsolutePath().normalize();
        }
        if (tempRoot.startsWith(worktree)) {
            throw new IOException("fixture directory must be outside the worktree");
        }

        Path fixtureDir = Files.createTempDirectory(tempRoot, "commit-scope-fixtures-");
        try {
            List<Fixture> fixtures = fixtures();
            int failures = 0;
            for (int i = 0; i < fixtures.size(); i++) {
                Fixture fixture = fixtures.get(i);
                Path changedFile = fixtureDir.resolve(i + "-changed.txt");
                Path allowanceFile = fixtureDir.resolve(i + "-allowances.txt");
                Files.write(changedFile, fixture.paths());
                Files.write(allowanceFile, fixture.allowances());
                Result result = evaluate(changedFile, allowanceFile);
                boolean passed = result.status() == fixture.expected();
                System.out.printf(
                    "%s: %s (expected exit %d, got %d)%n",
                    passed ? "PASS" : "FAIL",
                    fixture.name(),
                    fixture.expected(),
                    result.status()
                );
                if (!passed) {
                    System.err.println(result.message());
                    failures++;
                }
            }
            if (failures != 0) {
                throw new IllegalStateException(
                    "FAIL: " + failures + " commit-scope fixture(s)"
                );
            }
            System.out.println("OK: " + fixtures.size() + " commit-scope fixtures");
            runTicketAuthorWrapperTests();
        } finally {
            try (var files = Files.walk(fixtureDir)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    // Static wrapper contract only: VS Code must still resolve and expose these
    // aliases in a fresh Ticket Author session before runtime acceptance.
    static void runTicketAuthorWrapperTests() throws IOException {
        String wrapper = Files.readString(Path.of(".github/agents/ticket-author.agent.md"));
        List<String> expected = List.of(
            "execute", "read", "edit", "search", "create", "apply_patch", "grep", "glob"
        );
        String toolsLine = wrapper.lines().filter(line -> line.startsWith("tools: "))
            .findFirst().orElseThrow(() -> new IllegalStateException("missing wrapper tools"));
        record WrapperFixture(String name, String content, boolean accepted) { }
        List<WrapperFixture> fixtures = new ArrayList<>();
        fixtures.add(new WrapperFixture("repository Ticket Author wrapper", wrapper, true));
        fixtures.add(new WrapperFixture("tool order does not change capabilities",
            wrapper.replace(toolsLine,
                "tools: [" + String.join(", ", expected.reversed()) + "]"), true));
        for (String tool : expected) {
            List<String> reduced = new ArrayList<>(expected);
            reduced.remove(tool);
            fixtures.add(new WrapperFixture("reject missing " + tool,
                wrapper.replace(toolsLine, "tools: [" + String.join(", ", reduced) + "]"),
                false));
        }
        for (String tool : List.of("agent", "agent/runSubagent", "web")) {
            fixtures.add(new WrapperFixture("reject additional " + tool,
                wrapper.replace(toolsLine, toolsLine.replace("]", ", " + tool + "]")),
                false));
        }
        fixtures.add(new WrapperFixture("reject duplicate tools declaration",
            wrapper.replace(toolsLine, toolsLine + "\n" + toolsLine), false));
        fixtures.add(new WrapperFixture("reject duplicate tool replacing required tool",
            wrapper.replace(toolsLine,
                "tools: [execute, read, edit, search, create, apply_patch, grep, grep]"), false));
        fixtures.add(new WrapperFixture("reject tools declared outside frontmatter",
            wrapper.replace(toolsLine + "\n", "") + "\n" + toolsLine, false));
        fixtures.add(new WrapperFixture("reject changed role-contract reference",
            wrapper.replace("`harness/roles/ticket-author.md`",
                "`harness/roles/implementor.md`"), false));
        int failures = 0;
        for (WrapperFixture fixture : fixtures) {
            boolean passed = ticketAuthorWrapperMatches(fixture.content(), expected)
                == fixture.accepted();
            System.out.printf("%s: %s%n", passed ? "PASS" : "FAIL", fixture.name());
            if (!passed) {
                failures++;
            }
        }
        if (failures != 0) {
            throw new IllegalStateException("FAIL: " + failures + " Ticket Author wrapper fixture(s)");
        }
        System.out.println("OK: " + fixtures.size()
            + " Ticket Author wrapper fixtures (static configuration, not runtime validation)");
    }

    static boolean ticketAuthorWrapperMatches(String wrapper, List<String> expected) {
        // Match the repository's inline-list convention without a YAML dependency.
        // Fail closed on missing, duplicate, or differently shaped declarations.
        var frontmatter = Pattern.compile("\\A---\\R(.*?)\\R---(?:\\R|\\z)", Pattern.DOTALL)
            .matcher(wrapper);
        if (!frontmatter.find()) {
            return false;
        }
        var tools = Pattern.compile("(?m)^tools: (.*)$").matcher(frontmatter.group(1));
        if (!tools.find()) {
            return false;
        }
        String declaration = tools.group(1).trim();
        if (tools.find() || !declaration.startsWith("[") || !declaration.endsWith("]")) {
            return false;
        }
        List<String> actual = List.of(
            declaration.substring(1, declaration.length() - 1).split("\\s*,\\s*", -1)
        );
        return actual.size() == expected.size()
            && new HashSet<>(actual).equals(new HashSet<>(expected))
            && wrapper.substring(frontmatter.end()).contains("`harness/roles/ticket-author.md`");
    }

    static List<Fixture> fixtures() {
        List<Fixture> tests = new ArrayList<>();
        for (String path : List.of(
            ".github/agents/lightweight.agent.md",
            "harness/README.md",
            "harness/token-usage-backlog.md",
            "harness/roles/lightweight.md",
            "harness/scripts/run-ticket.mjs",
            "harness/scripts/run-ticket.node-test.mjs"
        )) {
            tests.add(new Fixture(
                "shared lifecycle exact path declared: " + path,
                List.of(path), List.of(path), 0
            ));
            tests.add(new Fixture(
                "shared lifecycle exact path undeclared: " + path,
                List.of(path), List.of(), 1
            ));
        }
        tests.add(new Fixture(
            "shared lifecycle does not permit sibling scripts",
            List.of("harness/scripts/other.mjs"),
            List.of("harness/scripts/run-ticket.mjs"), 1
        ));
        for (String path : List.of(
            "learnings/orchestrator/shared-model-membership.md",
            "learnings/orchestrator/api-v2-validation.md"
        )) {
            tests.add(new Fixture(
                "Orchestrator learning closeout without extra allowance: " + path,
                List.of(path), List.of(), 0
            ));
        }
        for (String path : List.of(
            "learnings/orchestrator/../private.md",
            "learnings/orchestrator/nested/topic.md",
            "learnings/orchestrator/Uppercase.md",
            "learnings/orchestrator/topic.txt",
            "learnings/implementor/topic.md",
            "learnings/evaluator/topic.md",
            "learnings/learner/topic.md",
            "learnings/README.md"
        )) {
            tests.add(new Fixture(
                "learning closeout does not grant neighboring path: " + path,
                List.of(path), List.of(), 1
            ));
        }
        tests.add(new Fixture(
            "learning policy requires exact declaration",
            List.of("learnings/README.md"), List.of("learnings/README.md"), 0
        ));
        for (String path : List.of(
            "docs/user-guide-content/admin.md",
            "docs/user-guide-content/pilot.md",
            "docs/user-guide-content/viewer.md",
            "frontend/tools/user-guide.mjs",
            "frontend/tools/user-guide.node-test.mjs"
        )) {
            tests.add(new Fixture(
                "Dev-T2 exact guide/tool path declared: " + path,
                List.of(path), List.of(path), 0
            ));
            tests.add(new Fixture(
                "Dev-T2 exact guide/tool path undeclared: " + path,
                List.of(path), List.of(), 1
            ));
        }
        tests.add(new Fixture(
            "Dev-T2 neighboring authored guide is not covered",
            List.of("docs/user-guide-content/other.md"),
            List.of("docs/user-guide-content/admin.md"), 1
        ));
        tests.add(new Fixture(
            "Dev-T2 neighboring guide tool is not covered",
            List.of("frontend/tools/user-guide-preview.mjs"),
            List.of("frontend/tools/user-guide.mjs"), 1
        ));
        for (String allowance : List.of(
            "docs/user-guide-content/",
            "docs/",
            "docs/user-guide/",
            "frontend/tools/",
            "docs/user-guide-content/*.md",
            "frontend/tools/user-guide.*"
        )) {
            tests.add(new Fixture(
                "Dev-T2 unsupported broad allowance: " + allowance,
                List.of("docs/user-guide-content/admin.md"), List.of(allowance), 1
            ));
        }
        tests.add(new Fixture(
            "Dev-T2 unrelated guide/tool path remains rejected",
            List.of("docs/other-guide.md", "frontend/tools/other-tool.mjs"),
            List.of("docs/user-guide-content/admin.md", "frontend/tools/user-guide.mjs"), 1
        ));
        tests.add(new Fixture(
            "commit-scope gate remains built-in without a declaration",
            List.of("harness/gates/commit-scope.java"), List.of(), 0
        ));
        String preflightGate = "harness/gates/preflight.java";
        tests.add(new Fixture(
            "preflight-exact-scope declared exact preflight path",
            List.of(preflightGate), List.of(preflightGate), 0
        ));
        tests.add(new Fixture(
            "preflight-exact-scope undeclared preflight path",
            List.of(preflightGate), List.of(), 1
        ));
        tests.add(new Fixture(
            "preflight-exact-scope built-in commit-scope without declaration",
            List.of("harness/gates/commit-scope.java"), List.of(), 0
        ));
        tests.add(new Fixture(
            "preflight-exact-scope neighboring source denied",
            List.of("harness/gates/preflight-helper.java"), List.of(preflightGate), 1
        ));
        tests.add(new Fixture(
            "preflight-exact-scope directory declaration denied",
            List.of(preflightGate), List.of("harness/gates/"), 1
        ));
        tests.add(new Fixture(
            "preflight-exact-scope wildcard declaration denied",
            List.of(preflightGate), List.of("harness/gates/*.java"), 1
        ));
        tests.add(new Fixture(
            "preflight-exact-scope unrelated undeclared path denied",
            List.of("harness/gates/unrelated.java"), List.of(preflightGate), 1
        ));
        tests.add(new Fixture(
            "all built-in source prefixes", List.of(
                "backend/src/main/java/App.java",
                "frontend/src/main.ts",
                "frontend/scripts/build.mjs"
            ), List.of(), 0
        ));
        tests.add(new Fixture(
            "all built-in exact files", List.of(ALLOWED_FILES), List.of(), 0
        ));
        String handoffComplete = "harness/gates/handoff-complete.java";
        tests.add(new Fixture(
            "declared handoff-completeness gate exact path",
            List.of(handoffComplete), List.of(handoffComplete), 0
        ));
        tests.add(new Fixture(
            "undeclared handoff-completeness gate exact path",
            List.of(handoffComplete), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring handoff gate path is not covered by declaration",
            List.of("harness/gates/handoff-complete-neighbor.java"),
            List.of(handoffComplete), 1
        ));
        String orchestratorContractTest = "harness/gates/orchestrator-contract-test.py";
        tests.add(new Fixture(
            "declared Orchestrator contract regression exact path",
            List.of(orchestratorContractTest), List.of(orchestratorContractTest), 0
        ));
        tests.add(new Fixture(
            "undeclared Orchestrator contract regression exact path",
            List.of(orchestratorContractTest), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring Orchestrator contract regression path not covered by declaration",
            List.of("harness/gates/orchestrator-contract-test-neighbor.py"),
            List.of(orchestratorContractTest), 1
        ));
        tests.add(new Fixture(
            "neighboring Orchestrator contract regression path is not declarable",
            List.of("harness/gates/orchestrator-contract-test-neighbor.py"),
            List.of("harness/gates/orchestrator-contract-test-neighbor.py"), 1
        ));
        tests.add(new Fixture(
            "Orchestrator gate directory declaration is unsupported",
            List.of(orchestratorContractTest), List.of("harness/gates/"), 1
        ));
        tests.add(new Fixture(
            "declared built-in exact file remains supported",
            List.of("harness/gates/commit-scope.java"),
            List.of("harness/gates/commit-scope.java"), 0
        ));
        String implementorGuidanceTest = "harness/gates/implementor-guidance-test.py";
        tests.add(new Fixture(
            "declared Implementor guidance test exact path",
            List.of(implementorGuidanceTest), List.of(implementorGuidanceTest), 0
        ));
        tests.add(new Fixture(
            "undeclared Implementor guidance test exact path",
            List.of(implementorGuidanceTest), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring Implementor guidance test path not covered by declaration",
            List.of("harness/gates/implementor-guidance-test-neighbor.py"),
            List.of(implementorGuidanceTest), 1
        ));
        tests.add(new Fixture(
            "neighboring Implementor guidance test path is not declarable",
            List.of("harness/gates/implementor-guidance-test-neighbor.py"),
            List.of("harness/gates/implementor-guidance-test-neighbor.py"), 1
        ));
        String ticketVerificationContractTest =
            "harness/gates/ticket-verification-contract-test.py";
        tests.add(new Fixture(
            "declared Ticket Author verification-contract test exact path",
            List.of(ticketVerificationContractTest),
            List.of(ticketVerificationContractTest), 0
        ));
        tests.add(new Fixture(
            "undeclared Ticket Author verification-contract test exact path",
            List.of(ticketVerificationContractTest), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring Ticket Author verification-contract test path not covered by declaration",
            List.of("harness/gates/ticket-verification-contract-test-neighbor.py"),
            List.of(ticketVerificationContractTest), 1
        ));
        tests.add(new Fixture(
            "neighboring Ticket Author verification-contract test path is not declarable",
            List.of("harness/gates/ticket-verification-contract-test-neighbor.py"),
            List.of("harness/gates/ticket-verification-contract-test-neighbor.py"), 1
        ));
        String lessonApplicationTest = "harness/gates/lesson-application-test.py";
        tests.add(new Fixture(
            "declared lesson application regression test exact path",
            List.of(lessonApplicationTest), List.of(lessonApplicationTest), 0
        ));
        tests.add(new Fixture(
            "undeclared lesson application regression test exact path",
            List.of(lessonApplicationTest), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring lesson application test path not covered by declaration",
            List.of("harness/gates/lesson-application-test-neighbor.py"),
            List.of(lessonApplicationTest), 1
        ));
        tests.add(new Fixture(
            "neighboring lesson application test path is not declarable",
            List.of("harness/gates/lesson-application-test-neighbor.py"),
            List.of("harness/gates/lesson-application-test-neighbor.py"), 1
        ));
        String evaluatorResponseFormatTest =
            "harness/gates/evaluator-response-format-test.py";
        tests.add(new Fixture(
            "declared Evaluator response-format test exact path",
            List.of(evaluatorResponseFormatTest),
            List.of(evaluatorResponseFormatTest), 0
        ));
        tests.add(new Fixture(
            "undeclared Evaluator response-format test exact path",
            List.of(evaluatorResponseFormatTest), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring Evaluator response-format test path not covered by declaration",
            List.of("harness/gates/evaluator-response-format-test-neighbor.py"),
            List.of(evaluatorResponseFormatTest), 1
        ));
        tests.add(new Fixture(
            "neighboring Evaluator response-format test path is not declarable",
            List.of("harness/gates/evaluator-response-format-test-neighbor.py"),
            List.of("harness/gates/evaluator-response-format-test-neighbor.py"), 1
        ));
        String evaluatorInvocationContractTest =
            "harness/gates/evaluator-invocation-contract-test.py";
        tests.add(new Fixture(
            "declared Evaluator invocation-contract test exact path",
            List.of(evaluatorInvocationContractTest),
            List.of(evaluatorInvocationContractTest), 0
        ));
        tests.add(new Fixture(
            "undeclared Evaluator invocation-contract test exact path",
            List.of(evaluatorInvocationContractTest), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring Evaluator invocation-contract test path not covered by declaration",
            List.of("harness/gates/evaluator-invocation-contract-test-neighbor.py"),
            List.of(evaluatorInvocationContractTest), 1
        ));
        tests.add(new Fixture(
            "neighboring Evaluator invocation-contract test path is not declarable",
            List.of("harness/gates/evaluator-invocation-contract-test-neighbor.py"),
            List.of("harness/gates/evaluator-invocation-contract-test-neighbor.py"), 1
        ));

        List<String> exactDeclarations = new ArrayList<>(DECLARABLE_PATHS);
        exactDeclarations.addAll(List.of(
            "harness/checks/Compliance-03.md",
            "harness/checks/Compliance-05.md",
            "harness/checks/Compliance-07.md",
            "harness/lessons/lesson-Bug-T1-20261108-1808.md",
            "harness/lessons/lesson-Bug-T2-20261108-1826.md",
            "harness/lessons/lesson-Bug-T4-20261108-1933.md",
            "harness/lessons/lesson-Bug-T5-20261108-1946.md",
            "harness/lessons/lesson-FL-T1-20261001-1411.md",
            "harness/lessons/lesson-FL-T2-20261001-1513.md",
            "harness/tickets/done/FL-T1.md",
            "harness/tickets/done/FL-T2.md",
            "harness/tickets/done/Feature-T1.md",
            "harness/tickets/done/Feature-T2.md",
            "harness/tickets/FL-T3.md",
            "harness/tickets/FL-T4.md",
            "harness/tickets/FL-T5.md",
            "harness/tickets/FL-T6.md",
            "harness/tickets/FL-T7.md",
            "harness/tickets/Bug-T1.md",
            "harness/tickets/Bug-T2.md",
            "harness/tickets/Bug-T3.md",
            "harness/tickets/Bug-T4.md",
            "harness/tickets/Bug-T5.md",
            "harness/tickets/Dev-T1.md",
            "harness/tickets/Dev-T2.md",
            "harness/tickets/done/Dev-T1.md",
            "harness/tickets/done/Dev-T2.md"
        ));
        tests.add(new Fixture(
            "previously supported exact declarable paths", exactDeclarations,
            exactDeclarations, 0
        ));
        for (String path : exactDeclarations) {
        tests.add(new Fixture("undeclared exact path " + path,
            List.of(path), List.of(), 1));
        }
        for (String path : List.of(
            "docs/SPEC.md",
            "backend/SPEC.md",
            "frontend/SPEC.md",
            "backend/DEV-GUIDELINES.md",
            "frontend/DEV-GUIDELINES.md"
        )) {
            tests.add(new Fixture("declared specification/guideline " + path,
                List.of(path), List.of(path), 0));
            tests.add(new Fixture("undeclared specification/guideline " + path,
                List.of(path), List.of(), 1));
        }

        List<String> patternExamples = List.of(
            "harness/tickets/Agent-T88.md",
            "harness/tickets/Feature-T88.md",
            "harness/tickets/Bug-T88.md",
            "harness/tickets/Dev-T88.md",
            "harness/tickets/Optimization-T88.md",
            "harness/tickets/FL-T7.md",
            "harness/tickets/done/Agent-T1.md",
            "harness/tickets/done/Feature-T2.md",
            "harness/tickets/done/Bug-T8.md",
            "harness/tickets/done/Dev-T2.md",
            "harness/tickets/done/Optimization-T88.md",
            "harness/tickets/done/FL-T1.md",
            "harness/checks/Compliance-08.md",
            "harness/lessons/lesson-Agent-T88-20261109-1045.md",
            "harness/lessons/lesson-Feature-T2-20261109-1045.md",
            "harness/lessons/lesson-Bug-T8-20261109-1045.md",
            "harness/lessons/lesson-Dev-T2-20261109-1045.md",
            "harness/lessons/lesson-Optimization-T88-20261109-1045.md",
            "harness/lessons/lesson-FL-T1-20261001-1411.md",
            "harness/lessons/lesson-Compliance-08-20261109-1045.md"
        );
        tests.add(new Fixture(
            "declared ticket, check, and lesson patterns", patternExamples,
            patternExamples, 0
        ));
        String archivedLesson = "harness/lessons/archive/lesson-Agent-T88-20261109-1045.md";
        tests.add(new Fixture(
            "declared exact archived lesson filename",
            List.of(archivedLesson), List.of(archivedLesson), 0
        ));
        tests.add(new Fixture(
            "undeclared exact archived lesson filename",
            List.of(archivedLesson), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring archived lesson path not covered by declaration",
            List.of("harness/lessons/archive/lesson-Agent-T88-20261109-1046.md"),
            List.of(archivedLesson), 1
        ));
        tests.add(new Fixture(
            "archived lesson directory declaration is unsupported",
            List.of(archivedLesson), List.of("harness/lessons/archive/"), 1
        ));
        List<String> sharedArchiveIndexes = List.of(
            "harness/archive/README.md",
            "harness/archive/audits/README.md",
            "harness/archive/lessons/README.md",
            "harness/archive/runs/README.md"
        );
        for (String path : sharedArchiveIndexes) {
            tests.add(new Fixture(
                "declared shared archive index exact path " + path,
                List.of(path), List.of(path), 0
            ));
            tests.add(new Fixture(
                "undeclared shared archive index exact path " + path,
                List.of(path), List.of(), 1
            ));
            tests.add(new Fixture(
                "shared archive neighboring path is not covered by " + path,
                List.of(path.replace("README.md", "neighbor.md")), List.of(path), 1
            ));
        }
        tests.add(new Fixture(
            "shared archive directory-prefix declaration is unsupported",
            List.of("harness/archive/runs/README.md"), List.of("harness/archive/"), 1
        ));
        tests.add(new Fixture(
            "nested unrelated shared archive content is not declarable",
            List.of("harness/archive/runs/unrelated/record.md"),
            List.of("harness/archive/runs/unrelated/record.md"), 1
        ));
        String optimizationOpen = "harness/tickets/Optimization-T901.md";
        String optimizationDone = "harness/tickets/done/Optimization-T901.md";
        String optimizationLesson =
            "harness/lessons/lesson-Optimization-T901-20261109-1045.md";
        String optimizationArchivedLesson =
            "harness/lessons/archive/lesson-Optimization-T901-20261109-1045.md";
        tests.add(new Fixture(
            "declared open and done Optimization tickets and active lesson",
            List.of(optimizationOpen, optimizationDone, optimizationLesson),
            List.of(optimizationOpen, optimizationDone, optimizationLesson), 0
        ));
        tests.add(new Fixture(
            "declared Optimization archived lesson exact path",
            List.of(optimizationArchivedLesson), List.of(optimizationArchivedLesson), 0
        ));
        tests.add(new Fixture(
            "undeclared Optimization ticket and lesson paths",
            List.of(optimizationOpen, optimizationLesson), List.of(), 1
        ));
        tests.add(new Fixture(
            "neighboring Optimization filenames are not covered by declarations",
            List.of("harness/tickets/Optimization-T901-neighbor.md",
                "harness/lessons/lesson-Optimization-T901-20261109-1046.md"),
            List.of(optimizationOpen, optimizationLesson), 1
        ));
        tests.add(new Fixture(
            "malformed Optimization IDs are not declarable",
            List.of("harness/tickets/Optimization-T0.md",
                "harness/tickets/done/Optimization-T01.md"),
            List.of("harness/tickets/Optimization-T0.md",
                "harness/tickets/done/Optimization-T01.md"), 1
        ));
        tests.add(new Fixture(
            "Optimization directory-prefix declarations are not supported",
            List.of(optimizationOpen), List.of("harness/tickets/"), 1
        ));
        tests.add(new Fixture(
            "valid newly named ticket can be declared",
            List.of("harness/tickets/Agent-T901.md"),
            List.of("harness/tickets/Agent-T901.md"), 0
        ));
        tests.add(new Fixture(
            "new ticket pattern remains conditional on declaration",
            List.of("harness/tickets/Agent-T901.md"), List.of(), 1
        ));

        for (String path : List.of(
            "harness/tickets/Agent-T88.md",
            "harness/tickets/done/FL-T1.md",
            "harness/checks/Compliance-08.md",
            "harness/lessons/lesson-Bug-T8-20261109-1045.md"
        )) {
            tests.add(new Fixture("undeclared pattern path " + path,
                List.of(path), List.of(), 1));
        }
        for (String path : List.of(
            "harness/roles/archiver.md/child",
            "harness/gates/archive-migration-test.py/child",
            "harness/gates/archive-migration-test-other.py",
            "harness/gates/evaluator-evidence-test-other.py",
            "harness/runs/Agent-T7-20261109-1408/archive_tool.py",
            "harness/runs/archive/",
            "harness/runs/archive/README.md/child",
            "harness/runs/archive/runs/README.md/child",
            "harness/runs/archive/audits/README.md/child",
            "harness/runs/archive/runs/Agent-T1-20261108-1653/run-log.md",
            "harness/runs/archive/audits/Compliance-01-20261108-1625/report.md",
            "harness/lessons/archive/README.md/child",
            "harness/roles/orchestrator.md/child",
            "harness/roles/evaluator.md/child",
            "harness/tickets/Agent-T1.md/child",
            "harness/checks/Compliance-01.md/child",
            "harness/lessons/lesson-Bug-T1-20261108-1808.md/child",
            "harness/tickets/agent-T1.md",
            "harness/tickets/Agent-T0.md",
            "harness/tickets/Agent-T01.md",
            "harness/tickets/Agent-T1-extra.md",
            "harness/tickets/Compliance-T1.md",
            "harness/tickets/Feature-T2.markdown",
            "harness/checks/Compliance-1.md",
            "harness/checks/Compliance-100.md",
            "harness/lessons/lesson-Bug-T1-2026118-1045.md",
            "harness/lessons/lesson-Other-T1-20261109-1045.md",
            "harness/lessons/archive/lesson-Bug-T1-20261108-1808.md",
            "harness/tickets/random/Agent-T1.md",
            "harness/checks/unrelated.md",
            "harness/roles/SPEC.md",
            "harness/SPEC.md",
            "unrelated/SPEC.md",
            ".github/agents/unrelated.agent.md",
            "harness/templates/ticket.md/child",
            "harness/tickets/"
        )) {
            tests.add(new Fixture("reject unsupported path " + path,
                List.of(path), List.of(), 1));
        }
        for (String allowance : List.of(
            "harness/tickets/Agent-T1.md/child",
            "harness/tickets/Compliance-T1.md",
            "harness/tickets/",
            "harness/gates/archive-migration-test.py/child",
            "harness/gates/",
            "harness/runs/Agent-T7-20261109-1408/archive_tool.py",
            "harness/checks/Compliance-1.md",
            "harness/lessons/lesson-Other-T1-20261109-1045.md",
            "harness/roles/orchestrator.md/child",
            "backend/src/NotAnExactBuiltIn.java",
            "random/SPEC.md"
        )) {
            tests.add(new Fixture("reject unsupported allowance " + allowance,
                List.of("harness/roles/orchestrator.md"), List.of(allowance), 1));
        }
        String devT10Learning = "learnings/orchestrator/exclusive-browser-evidence-directories.md";
        String learningSibling = "learnings/orchestrator/scope-manifest-commit-diff-parity.md";
        tests.add(new Fixture(
            "orchestrator-learning-built-in",
            List.of(devT10Learning), List.of(), 0
        ));
        tests.add(new Fixture(
            "orchestrator-learning-exact-declaration",
            List.of(devT10Learning), List.of(devT10Learning), 0
        ));
        tests.add(new Fixture(
            "orchestrator-learning-sibling-built-in",
            List.of(learningSibling), List.of(), 0
        ));
        tests.add(new Fixture(
            "orchestrator-learning-sibling-with-exact-declaration",
            List.of(learningSibling), List.of(devT10Learning), 0
        ));
        tests.add(new Fixture(
            "learning-allowance-does-not-authorize-unrelated-path",
            List.of("random/undeclared.md"), List.of(devT10Learning), 1
        ));
        tests.add(new Fixture(
            "learning-path-shape-negative-controls",
            List.of("learnings/orchestrator/valid-topic.md"),
            List.of("learnings/orchestrator/"), 1
        ));
        for (String path : List.of(
            "learnings/orchestrator/Uppercase.md",
            "learnings/orchestrator/non_kebab.md",
            "learnings/orchestrator/non--kebab.md",
            "learnings/orchestrator/-leading.md",
            "learnings/orchestrator/topic.txt",
            "learnings/orchestrator/nested/topic.md",
            "learnings/other/topic.md",
            "learnings/orchestrator/../unsafe.md",
            "learnings/orchestrator/topic.md/child",
            "learnings/orchestrator/",
            "learnings/orchestrator/*.md"
        )) {
            tests.add(new Fixture(
                "learning-path-shape-negative-controls: changed path " + path,
                List.of(path), List.of(), 1
            ));
        }
        for (String allowance : List.of(
            "learnings/orchestrator/",
            "learnings/orchestrator/topic",
            "learnings/orchestrator/*.md",
            "learnings/orchestrator/Uppercase.md",
            "learnings/orchestrator/non_kebab.md",
            "learnings/orchestrator/nested/topic.md",
            "learnings/orchestrator/../unsafe.md",
            "learnings/other/topic.md"
        )) {
            tests.add(new Fixture(
                "learning-path-shape-negative-controls: allowance " + allowance,
                List.of("harness/roles/orchestrator.md"), List.of(allowance), 1
            ));
        }
        return tests;
    }
}
