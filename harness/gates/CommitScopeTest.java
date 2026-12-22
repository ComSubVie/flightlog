import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

class CommitScopeTest extends CommitScope {
    public static void main(String[] args) throws Exception {
        runSelfTests();
    }

    record Fixture(String name, List<String> paths, List<String> allowances, int expected) { }

    static void runSelfTests() throws Exception {
        Path worktree = Path.of("").toAbsolutePath().normalize();
        Path fixtureDir = Files.createTempDirectory(worktree, ".commit-scope-fixtures-");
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
            testRemovedMigrationMode();
            testReportProtocol();
        } finally {
            try (var files = Files.walk(fixtureDir)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    record CliResult(int status, String stdout, String stderr) { }

    static String quote(String value) {
        return "\"" + value.replace("\n", "\\n") + "\"";
    }

    static CliResult runGateCli(Path java, String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add("CommitScope");
        for (String arg : args) {
            command.add(arg);
        }
        Process process = new ProcessBuilder(command).start();
        String stdout = new String(
            process.getInputStream().readAllBytes(), StandardCharsets.UTF_8
        );
        String stderr = new String(
            process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8
        );
        return new CliResult(process.waitFor(), stdout, stderr);
    }

    static final class CliChecks {
        final Path java;
        int total;
        int failures;

        CliChecks(Path java) {
            this.java = java;
        }

        void expect(
            String name,
            int status,
            String stdout,
            String stderr,
            String... args
        ) throws Exception {
            CliResult result = runGateCli(java, args);
            total++;
            boolean passed = result.status() == status
                && result.stdout().equals(stdout)
                && result.stderr().equals(stderr);
            System.out.printf("%s: %s%n", passed ? "PASS" : "FAIL", name);
            if (!passed) {
                failures++;
                System.err.println(
                    "  expected exit " + status + " stdout " + quote(stdout)
                        + " stderr " + quote(stderr)
                );
                System.err.println(
                    "  got      exit " + result.status() + " stdout "
                        + quote(result.stdout()) + " stderr " + quote(result.stderr())
                );
            }
        }
    }

    static void testReportProtocol() throws Exception {
        Path java = Path.of(System.getProperty("java.home"), "bin",
            System.getProperty("os.name").toLowerCase().contains("win")
                ? "java.exe" : "java");
        Path dir = Files.createTempDirectory("commit-scope-report-");
        CliChecks checks = new CliChecks(java);
        try {
            String clean = "OK: commit scope clean\n";
            String empty = "";
            String readme = "harness/README.md";
            String claude = "CLAUDE.md";
            String plan = "harness/plan.md";
            String builtIn = "backend/src/main/java/Example.java";
            String neighbor = "harness/gates/CommitScopeTest.java.bak";
            String spaced = "tools/fixture path: colon.txt";
            String usageDefault =
                "usage: commit-scope <changed-paths.txt> [ticket-declared-allowances.txt]\n";
            String usageReport =
                "usage: commit-scope --report-out-of-scope <changed-paths.txt>"
                    + " [ticket-declared-allowances.txt]\n";

            Path one = Files.writeString(dir.resolve("default-one.txt"), readme + "\n");
            Path two = Files.writeString(
                dir.resolve("default-two.txt"), readme + "\n" + claude + "\n"
            );
            Path declared = Files.writeString(
                dir.resolve("declared.txt"), readme + "\n"
            );
            Path exactAllowance = Files.writeString(
                dir.resolve("exact-allowance.txt"), readme + "\n"
            );
            Path unsupportedAllowance = Files.writeString(
                dir.resolve("unsupported-allowance.txt"), neighbor + "\n"
            );
            Path invalidAllowance = Files.writeString(
                dir.resolve("invalid-allowance.txt"), "../escape.md\n"
            );
            Path neighborChanged = Files.writeString(
                dir.resolve("neighbor-changed.txt"), neighbor + "\n"
            );
            Path invalidChanged = Files.writeString(
                dir.resolve("invalid-changed.txt"), "harness/../escape.md\n"
            );
            Path outOfScopeThenInvalid = Files.writeString(
                dir.resolve("out-of-scope-then-invalid.txt"),
                readme + "\n" + "/absolute.txt\n"
            );
            Path invalidThenOutOfScope = Files.writeString(
                dir.resolve("invalid-then-out-of-scope.txt"),
                "/absolute.txt\n" + readme + "\n"
            );
            Path twoInvalid = Files.writeString(
                dir.resolve("two-invalid.txt"), "/first.txt\n/first.txt\n../second.txt\n"
            );
            Path ordered = Files.writeString(
                dir.resolve("report-ordered.txt"), readme + "\n" + claude + "\n" + plan + "\n"
            );
            Path duplicated = Files.writeString(
                dir.resolve("report-duplicated.txt"),
                readme + "\n" + claude + "\n" + readme + "\n"
            );
            Path spacedFile = Files.writeString(
                dir.resolve("report-spaced.txt"), spaced + "\n" + readme + "\n"
            );
            Path builtInOnly = Files.writeString(
                dir.resolve("report-built-in.txt"), builtIn + "\n"
            );
            Path declaredOnly = Files.writeString(
                dir.resolve("report-declared.txt"), readme + "\n" + claude + "\n"
            );
            Path bothDeclaredAllowance = Files.writeString(
                dir.resolve("both-declared.txt"), readme + "\n" + claude + "\n"
            );
            Path blankOnly = Files.writeString(
                dir.resolve("report-blank.txt"), "\n \n\n"
            );
            Path emptyFile = Files.writeString(dir.resolve("report-empty.txt"), "");
            Path bomChanged = Files.writeString(
                dir.resolve("report-bom.txt"), "\uFEFF" + readme + "\n"
            );
            Path bomBuiltIn = Files.writeString(
                dir.resolve("report-bom-built-in.txt"), "\uFEFF" + builtIn + "\n"
            );
            Path mixedAllowance = Files.writeString(
                dir.resolve("mixed-allowance.txt"),
                neighbor + "\n../escape.md\n"
            );
            Path declaredNeighborAllowance = Files.writeString(
                dir.resolve("declared-base-allowance.txt"),
                "harness/gates/CommitScopeTest.java\n"
            );
            Path neighborUndeclared = Files.writeString(
                dir.resolve("neighbor-undeclared.txt"), neighbor + "\n"
            );
            Path readmeOnly = Files.writeString(
                dir.resolve("readme-only.txt"), readme + "\n"
            );
            Path readmeAndClaude = Files.writeString(
                dir.resolve("readme-and-claude.txt"), readme + "\n" + claude + "\n"
            );

            checks.expect(
                "default mode single undeclared path reports only the exact line",
                1, empty, "FAIL: out-of-scope path: " + readme + "\n",
                one.toString()
            );
            checks.expect(
                "default mode two undeclared paths reports only the first",
                1, empty, "FAIL: out-of-scope path: " + readme + "\n",
                two.toString()
            );
            checks.expect(
                "default mode exact declaration prints only the clean line",
                0, clean, empty, declared.toString(), exactAllowance.toString()
            );
            checks.expect(
                "default mode unsupported allowance keeps its exact message",
                1, empty,
                "FAIL: unsupported ticket-declared allowance: " + neighbor + "\n",
                one.toString(), unsupportedAllowance.toString()
            );
            checks.expect(
                "default mode neighboring path rejected without declaration",
                1, empty, "FAIL: out-of-scope path: " + neighbor + "\n",
                neighborChanged.toString()
            );
            checks.expect(
                "default mode neighboring path rejected with base path declared",
                1, empty, "FAIL: out-of-scope path: " + neighbor + "\n",
                neighborChanged.toString(), declaredNeighborAllowance.toString()
            );
            checks.expect(
                "default mode invalid allowance keeps its exact message",
                1, empty,
                "FAIL: invalid ticket-declared allowance: ../escape.md\n",
                one.toString(), invalidAllowance.toString()
            );
            checks.expect(
                "default mode invalid changed path keeps its exact message",
                1, empty, "FAIL: invalid changed path: harness/../escape.md\n",
                invalidChanged.toString()
            );
            checks.expect(
                "default mode keeps out-of-scope before a later invalid path",
                1, empty, "FAIL: out-of-scope path: " + readme + "\n",
                outOfScopeThenInvalid.toString()
            );
            checks.expect(
                "default mode reports an earlier invalid path before out-of-scope",
                1, empty, "FAIL: invalid changed path: /absolute.txt\n",
                invalidThenOutOfScope.toString()
            );
            checks.expect(
                "default mode reports the first invalid changed path",
                1, empty, "FAIL: invalid changed path: /first.txt\n",
                twoInvalid.toString()
            );
            checks.expect(
                "default mode no arguments keeps the usage message",
                2, empty, usageDefault
            );
            checks.expect(
                "default mode unexpected arguments keeps its message",
                2, empty, "FAIL: unexpected arguments\n",
                one.toString(), exactAllowance.toString(), "extra"
            );
            checks.expect(
                "report mode prints distinct undeclared paths in changed-path order",
                1, empty,
                "FAIL: out-of-scope path: " + readme + "\n"
                    + "FAIL: out-of-scope path: " + claude + "\n"
                    + "FAIL: out-of-scope path: " + plan + "\n",
                "--report-out-of-scope", ordered.toString()
            );
            checks.expect(
                "report mode duplicate changed paths print one line",
                1, empty,
                "FAIL: out-of-scope path: " + readme + "\n"
                    + "FAIL: out-of-scope path: " + claude + "\n",
                "--report-out-of-scope", duplicated.toString()
            );
            checks.expect(
                "report mode preserves a path with a space and a colon",
                1, empty,
                "FAIL: out-of-scope path: " + spaced + "\n"
                    + "FAIL: out-of-scope path: " + readme + "\n",
                "--report-out-of-scope", spacedFile.toString()
            );
            checks.expect(
                "report mode with one undeclared path prints the exact single line",
                1, empty, "FAIL: out-of-scope path: " + readme + "\n",
                "--report-out-of-scope", readmeOnly.toString()
            );
            checks.expect(
                "report mode with only built-in paths prints the clean line",
                0, clean, empty,
                "--report-out-of-scope", builtInOnly.toString()
            );
            checks.expect(
                "report mode with exact declarations prints the clean line",
                0, clean, empty,
                "--report-out-of-scope", declaredOnly.toString(),
                bothDeclaredAllowance.toString()
            );
            checks.expect(
                "report mode with blank-only changed paths prints the clean line",
                0, clean, empty,
                "--report-out-of-scope", blankOnly.toString()
            );
            checks.expect(
                "report mode with empty changed paths prints the clean line",
                0, clean, empty,
                "--report-out-of-scope", emptyFile.toString()
            );
            checks.expect(
                "report mode strips a leading BOM before reporting",
                1, empty, "FAIL: out-of-scope path: " + readme + "\n",
                "--report-out-of-scope", bomChanged.toString()
            );
            checks.expect(
                "report mode accepts a BOM before a built-in path",
                0, clean, empty,
                "--report-out-of-scope", bomBuiltIn.toString()
            );
            checks.expect(
                "report mode invalid path wins over an earlier out-of-scope path",
                1, empty, "FAIL: invalid changed path: /absolute.txt\n",
                "--report-out-of-scope", outOfScopeThenInvalid.toString()
            );
            checks.expect(
                "report mode reports the earlier invalid path first",
                1, empty, "FAIL: invalid changed path: /absolute.txt\n",
                "--report-out-of-scope", invalidThenOutOfScope.toString()
            );
            checks.expect(
                "report mode reports the first invalid changed path",
                1, empty, "FAIL: invalid changed path: /first.txt\n",
                "--report-out-of-scope", twoInvalid.toString()
            );
            checks.expect(
                "report mode invalid allowance keeps its exact message",
                1, empty,
                "FAIL: invalid ticket-declared allowance: ../escape.md\n",
                "--report-out-of-scope", readmeAndClaude.toString(),
                invalidAllowance.toString()
            );
            checks.expect(
                "report mode unsupported allowance keeps its exact message",
                1, empty,
                "FAIL: unsupported ticket-declared allowance: " + neighbor + "\n",
                "--report-out-of-scope", readmeAndClaude.toString(),
                unsupportedAllowance.toString()
            );
            checks.expect(
                "report mode validates allowances in file order",
                1, empty,
                "FAIL: unsupported ticket-declared allowance: " + neighbor + "\n",
                "--report-out-of-scope", readmeAndClaude.toString(),
                mixedAllowance.toString()
            );
            checks.expect(
                "report mode rejects a declared neighboring path as unsupported",
                1, empty,
                "FAIL: unsupported ticket-declared allowance: " + neighbor + "\n",
                "--report-out-of-scope", neighborUndeclared.toString(),
                unsupportedAllowance.toString()
            );
            checks.expect(
                "report mode reports a neighboring path under a declared base path",
                1, empty, "FAIL: out-of-scope path: " + neighbor + "\n",
                "--report-out-of-scope", neighborChanged.toString(),
                declaredNeighborAllowance.toString()
            );
            checks.expect(
                "report mode rejects a wrong arity without file arguments",
                2, empty, usageReport, "--report-out-of-scope"
            );
            checks.expect(
                "report mode rejects a wrong arity with three file arguments",
                2, empty, usageReport,
                "--report-out-of-scope", one.toString(),
                exactAllowance.toString(), "extra"
            );
        } finally {
            try (var files = Files.walk(dir)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
        if (checks.failures != 0) {
            throw new IllegalStateException(
                "FAIL: " + checks.failures + " commit-scope report protocol check(s)"
            );
        }
        System.out.println("OK: " + checks.total + " commit-scope report protocol checks");
    }

    static void testRemovedMigrationMode() throws Exception {
        Path java = Path.of(System.getProperty("java.home"), "bin",
            System.getProperty("os.name").toLowerCase().contains("win")
                ? "java.exe" : "java");
        Process process = new ProcessBuilder(java.toString(), "-cp",
            System.getProperty("java.class.path"), "CommitScope",
            "--migration", "unused-manifest", "unused-pin")
            .redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 2 || !output.contains("FAIL: unexpected arguments")) {
            throw new IllegalStateException("FAIL: removed migration mode was not rejected: " + output);
        }
        System.out.println("PASS: removed migration mode is rejected");
    }

    static void addExactPathFixtures(
        List<Fixture> tests,
        String path,
        String declaredName,
        String undeclaredName
    ) {
        tests.add(new Fixture(declaredName, List.of(path), List.of(path), 0));
        tests.add(new Fixture(undeclaredName, List.of(path), List.of(), 1));
    }

    static void addNeighborRejectedFixture(
        List<Fixture> tests,
        String name,
        String changedPath,
        String allowance
    ) {
        tests.add(new Fixture(name, List.of(changedPath), List.of(allowance), 1));
    }

    static List<Fixture> fixtures() {
        List<Fixture> tests = new ArrayList<>();
        record ExactPath(String path, String neighbor) { }
        for (ExactPath entry : List.of(
            new ExactPath(".github/agents/auditor.agent.md", ".github/agents/auditor-extra.agent.md"),
            new ExactPath(".github/agents/learner.agent.md", ".github/agents/learner-extra.agent.md"),
            new ExactPath(".github/agents/archiver.agent.md", ".github/agents/archiver-extra.agent.md"),
            new ExactPath("harness/templates/lesson.md", "harness/templates/lesson-extra.md"),
            new ExactPath("harness/commit-messages.md", "harness/commit-messages-extra.md"),
            new ExactPath("CLAUDE.md", "CLAUDE-extra.md")
        )) {
            tests.add(new Fixture(
                "Agent-T53 exact path declared: " + entry.path(),
                List.of(entry.path()), List.of(entry.path()), 0
            ));
            tests.add(new Fixture(
                "Agent-T53 exact path undeclared: " + entry.path(),
                List.of(entry.path()), List.of(), 1
            ));
            tests.add(new Fixture(
                "Agent-T53 neighboring path rejected: " + entry.neighbor(),
                List.of(entry.neighbor()), List.of(entry.path()), 1
            ));
        }
        for (String directory : List.of(".github/agents/", "harness/templates/", "harness/")) {
            tests.add(new Fixture(
                "Agent-T53 directory allowance rejected: " + directory,
                List.of("harness/templates/lesson.md"), List.of(directory), 1
            ));
        }
        tests.add(new Fixture(
            "existing ticket template exact declaration",
            List.of("harness/templates/ticket.md"), List.of("harness/templates/ticket.md"), 0
        ));
        for (String path : List.of(
            ".github/agents/lightweight.agent.md",
            "harness/README.md",
            "harness/token-usage-backlog.md",
            "harness/roles/lightweight.md",
            "harness/scripts/run-ticket.mjs",
            "harness/scripts/run-ticket.node-test.mjs"
        )) {
            addExactPathFixtures(
                tests, path,
                "shared lifecycle exact path declared: " + path,
                "shared lifecycle exact path undeclared: " + path
            );
        }
        addNeighborRejectedFixture(tests,
            "shared lifecycle does not permit sibling scripts",
            "harness/scripts/other.mjs", "harness/scripts/run-ticket.mjs");
        for (String path : List.of(
            "learnings/shared-model-membership.md",
            "learnings/api-v2-validation.md"
        )) {
            tests.add(new Fixture(
                "flat learning closeout without extra allowance: " + path,
                List.of(path), List.of(), 0
            ));
        }
        for (String path : List.of(
            "learnings/orchestrator/../private.md",
            "learnings/orchestrator/nested/topic.md",
            "learnings/orchestrator/Uppercase.md",
            "learnings/orchestrator/topic.txt",
            "learnings/Uppercase.md",
            "learnings/non_kebab.md",
            "learnings/non--kebab.md",
            "learnings/-leading.md",
            "learnings/topic.txt",
            "learnings/nested/topic.md",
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
            addExactPathFixtures(
                tests, path,
                "Dev-T2 exact guide/tool path declared: " + path,
                "Dev-T2 exact guide/tool path undeclared: " + path
            );
        }
        addNeighborRejectedFixture(tests, "Dev-T2 neighboring authored guide is not covered",
            "docs/user-guide-content/other.md", "docs/user-guide-content/admin.md");
        addNeighborRejectedFixture(tests, "Dev-T2 neighboring guide tool is not covered",
            "frontend/tools/user-guide-preview.mjs", "frontend/tools/user-guide.mjs");
        addExactPathFixtures(tests, "docs/architecture.md",
            "architecture-doc-exact-scope exact declaration passes",
            "architecture-doc-exact-scope undeclared path fails");
        tests.add(new Fixture(
            "architecture-doc-exact-scope neighboring path fails",
            List.of("docs/architecture-extra.md"), List.of("docs/architecture.md"), 1
        ));
        tests.add(new Fixture(
            "architecture-doc-exact-scope directory declaration fails",
            List.of("docs/architecture.md"), List.of("docs/"), 1
        ));
        tests.add(new Fixture(
            "architecture-doc-exact-scope wildcard declaration fails",
            List.of("docs/architecture.md"), List.of("docs/*.md"), 1
        ));
        addExactPathFixtures(tests, "compose.yaml",
            "compose-exact-path-gate declared path passes",
            "compose-exact-path-gate undeclared path fails");
        addExactPathFixtures(tests, "frontend/README.md",
            "frontend-readme-exact-scope declared path passes",
            "frontend-readme-exact-scope undeclared path fails");
        tests.add(new Fixture(
            "frontend-readme-exact-scope neighboring path fails",
            List.of("frontend/README-setup.md"), List.of("frontend/README.md"), 1
        ));
        tests.add(new Fixture(
            "frontend-readme-exact-scope directory declaration fails",
            List.of("frontend/README.md"), List.of("frontend/"), 1
        ));
        tests.add(new Fixture(
            "frontend-readme-exact-scope wildcard declaration fails",
            List.of("frontend/README.md"), List.of("frontend/*.md"), 1
        ));
        for (String neighbor : List.of("compose.override.yaml", "compose.prod.yaml")) {
            tests.add(new Fixture(
                "compose-exact-path-gate neighbor fails: " + neighbor,
                List.of(neighbor), List.of("compose.yaml"), 1
            ));
            tests.add(new Fixture(
                "compose-exact-path-gate neighbor cannot be declared: " + neighbor,
                List.of(neighbor), List.of(neighbor), 1
            ));
        }
        for (String allowance : List.of(
            "docs/", "compose/", "compose/*.md", "compose*.yaml", "*.yaml"
        )) {
            tests.add(new Fixture(
                "compose-exact-path-gate broad declaration fails: " + allowance,
                List.of("compose.yaml"), List.of(allowance), 1
            ));
        }
        for (String path : List.of(
            ".dockerignore", "backend/Dockerfile", "backend/README.md",
            "backend/gradle/wrapper/gradle-wrapper.jar",
            "backend/gradle/wrapper/gradle-wrapper.properties", "backend/gradlew",
            "backend/gradlew.bat", "frontend/Dockerfile", "frontend/Dockerfile.browser-check",
            "frontend/package-lock.json"
        )) {
            addExactPathFixtures(tests, path,
                "container build exact path declared: " + path,
                "container build exact path undeclared: " + path);
            tests.add(new Fixture("container build neighbor cannot be declared: " + path,
                List.of(path + ".extra"), List.of(path + ".extra"), 1));
        }
        for (String neighbor : List.of("backend/Dockerfile.k8s", "backend/neighbor/Dockerfile")) {
            addNeighborRejectedFixture(tests, "backend Dockerfile neighbor fails: " + neighbor,
                neighbor, "backend/Dockerfile");
            tests.add(new Fixture("backend Dockerfile neighbor cannot be declared: " + neighbor,
                List.of(neighbor), List.of(neighbor), 1));
        }
        for (String allowance : List.of("backend/", "backend/Dockerfile*", "backend/*")) {
            tests.add(new Fixture(
                "backend Dockerfile broad declaration fails: " + allowance,
                List.of("backend/Dockerfile"), List.of(allowance), 1
            ));
        }
        addExactPathFixtures(tests, "backend/build.gradle",
            "migration-build-exact-scope declared path passes",
            "migration-build-exact-scope undeclared path fails");
        for (String neighbor : List.of("backend/build.gradle.kts", "backend/settings.gradle")) {
            addNeighborRejectedFixture(tests,
                "migration-build-exact-scope neighbor fails: " + neighbor,
                neighbor, "backend/build.gradle");
            tests.add(new Fixture(
                "migration-build-exact-scope neighbor cannot be declared: " + neighbor,
                List.of(neighbor), List.of(neighbor), 1
            ));
        }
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
        addExactPathFixtures(tests, preflightGate,
            "preflight-exact-scope declared exact preflight path",
            "preflight-exact-scope undeclared preflight path");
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
        for (String path : List.of(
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
            "harness/runs/archive/README.md",
            "harness/runs/archive/runs/README.md",
            "harness/runs/archive/audits/README.md",
            "harness/lessons/archive/README.md"
        )) {
            tests.add(new Fixture(
                "removed path rejected as undeclared change: " + path,
                List.of(path), List.of(), 1
            ));
            tests.add(new Fixture(
                "removed path rejected as allowance: " + path,
                List.of("backend/src/Valid.java"), List.of(path), 1
            ));
        }
        for (String path : List.of(
            "backend/src/../../README.md",
            "backend/src/./Valid.java",
            "harness/tickets/../README.md",
            "/backend/src/Valid.java",
            "C:/backend/src/Valid.java",
            "backend\\src\\Valid.java"
        )) {
            tests.add(new Fixture(
                "invalid changed path rejected: " + path, List.of(path), List.of(), 1
            ));
            tests.add(new Fixture(
                "invalid allowance rejected: " + path,
                List.of("backend/src/Valid.java"), List.of(path), 1
            ));
        }
        for (String path : List.of(
            "backend/src/Valid.java", "frontend/src/Valid.ts", "frontend/scripts/valid.mjs"
        )) {
            tests.add(new Fixture(
                "valid built-in path accepted: " + path, List.of(path), List.of(), 0
            ));
        }
        for (String path : List.of(
            "harness/tickets/FL-T1.md",
            "harness/tickets/FL-T8.md",
            "harness/tickets/done/FL-T1.md",
            "harness/tickets/done/FL-T8.md"
        )) {
            tests.add(new Fixture(
                "FL ticket rejected as undeclared change: " + path, List.of(path), List.of(), 1
            ));
            tests.add(new Fixture(
                "FL ticket rejected as allowance: " + path,
                List.of("backend/src/Valid.java"), List.of(path), 1
            ));
        }
        for (String directory : List.of("harness/lessons/", "harness/lessons/archive/")) {
            for (int id = 1; id <= 7; id++) {
                String path = directory + "lesson-FL-T" + id + "-20261001-1411.md";
                tests.add(new Fixture(
                    "retired FL lesson accepted: " + path, List.of(path), List.of(path), 0
                ));
            }
            for (String id : List.of("0", "01", "8")) {
                String path = directory + "lesson-FL-T" + id + "-20261001-1411.md";
                tests.add(new Fixture(
                    "unsupported FL lesson rejected: " + path,
                    List.of("backend/src/Valid.java"), List.of(path), 1
                ));
                tests.add(new Fixture(
                    "unsupported FL lesson rejected as change: " + path,
                    List.of(path), List.of(), 1
                ));
            }
        }
        String handoffComplete = "harness/gates/handoff-complete.java";
        addExactPathFixtures(tests, handoffComplete,
            "declared handoff-completeness gate exact path",
            "undeclared handoff-completeness gate exact path");
        tests.add(new Fixture(
            "neighboring handoff gate path is not covered by declaration",
            List.of("harness/gates/handoff-complete-neighbor.java"),
            List.of(handoffComplete), 1
        ));
        String orchestratorContractTest = "harness/gates/orchestrator-contract-test.py";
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
            "harness/tickets/done/Feature-T1.md",
            "harness/tickets/done/Feature-T2.md",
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
            addExactPathFixtures(tests, path,
                "declared specification/guideline " + path,
                "undeclared specification/guideline " + path);
        }

        List<String> patternExamples = List.of(
            "harness/tickets/Agent-T88.md",
            "harness/tickets/Feature-T88.md",
            "harness/tickets/Bug-T88.md",
            "harness/tickets/Dev-T88.md",
            "harness/tickets/Optimization-T88.md",
            "harness/tickets/done/Agent-T1.md",
            "harness/tickets/done/Feature-T2.md",
            "harness/tickets/done/Bug-T8.md",
            "harness/tickets/done/Dev-T2.md",
            "harness/tickets/done/Optimization-T88.md",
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
                "normal mode rejects declared shared archive index " + path,
                List.of(path), List.of(path), 1
            ));
            tests.add(new Fixture(
                "normal mode rejects undeclared shared archive index " + path,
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
        String devT10Learning = "learnings/exclusive-browser-evidence-directories.md";
        String learningSibling = "learnings/scope-manifest-commit-diff-parity.md";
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
            "flat learning path is built in",
            List.of("learnings/valid-topic.md"),
            List.of(), 0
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
            "learnings/orchestrator/*.md",
            "learnings/learner/topic.md",
            "learnings/implementor/topic.md",
            "learnings/evaluator/topic.md"
        )) {
            tests.add(new Fixture(
                "learning-path-shape-negative-controls: changed path " + path,
                List.of(path), List.of(), 1
            ));
        }
        for (String allowance : List.of(
            "learnings/",
            "learnings/topic",
            "learnings/*.md",
            "learnings/Uppercase.md",
            "learnings/non_kebab.md",
            "learnings/nested/topic.md",
            "learnings/../unsafe.md",
            "learnings/learner/topic.md"
        )) {
            tests.add(new Fixture(
                "learning-path-shape-negative-controls: allowance " + allowance,
                List.of("harness/roles/orchestrator.md"), List.of(allowance), 1
            ));
        }
        List<String> devT33Paths = List.of(
            ".github/dependabot.yml",
            ".github/workflows/release.yml",
            "scripts/generate_release_notes.py",
            "scripts/test_generate_release_notes.py"
        );
        for (String path : devT33Paths) {
            addExactPathFixtures(tests, path,
                "Dev-T33 exact path declared: " + path,
                "Dev-T33 exact path undeclared: " + path);
        }
        tests.add(new Fixture(
            "Dev-T33 all exact paths declared together", devT33Paths, devT33Paths, 0
        ));
        for (String path : List.of(
            ".github/dependabot.yaml",
            ".github/dependabot.yml/child",
            ".github/workflows/other.yml",
            ".github/workflows/release.yaml",
            ".github/workflows/release.yml.bak",
            ".github/workflows/release.yml/child",
            ".github/release.yml",
            ".github/CODEOWNERS",
            "scripts/other.py",
            "scripts/generate_release_notes.sh",
            "scripts/generate_release_notes.py/child",
            "scripts/nested/generate_release_notes.py",
            "frontend/scripts/../../scripts/other.py",
            "backend/scripts/generate_release_notes.py"
        )) {
            tests.add(new Fixture(
                "Dev-T33 unrelated .github/scripts path rejected when declared: " + path,
                List.of(path), List.of(path), 1
            ));
            tests.add(new Fixture(
                "Dev-T33 unrelated .github/scripts path rejected when undeclared: " + path,
                List.of(path), List.of(), 1
            ));
        }
        for (String path : devT33Paths) {
            for (String broad : List.of(
                ".github/",
                ".github",
                ".github/workflows/",
                ".github/workflows",
                ".github/*",
                ".github/workflows/*.yml",
                ".github/**",
                "scripts/",
                "scripts",
                "scripts/*",
                "scripts/*.py",
                "scripts/**",
                "*",
                "**"
            )) {
                tests.add(new Fixture(
                    "Dev-T33 broad declaration rejected: " + broad + " for " + path,
                    List.of(path), List.of(broad), 1
                ));
            }
        }
        for (String neighbor : List.of(
            ".github/workflows/other.yml",
            "scripts/other.py"
        )) {
            for (String path : devT33Paths) {
                addNeighborRejectedFixture(tests,
                    "Dev-T33 declaration " + path + " does not cover " + neighbor,
                    neighbor, path);
            }
        }

        String viteConfig = "frontend/vite.config.ts";
        addExactPathFixtures(tests, viteConfig,
            "Feature-T24 vite-config-exact-scope declared path passes",
            "Feature-T24 vite-config-exact-scope undeclared path fails");
        tests.add(new Fixture(
            "Feature-T24 vite-config-exact-scope neighboring extra file fails",
            List.of("frontend/vite.config.extra.ts"), List.of(viteConfig), 1
        ));
        tests.add(new Fixture(
            "Feature-T24 vite-config-exact-scope neighboring extra file cannot be declared",
            List.of("frontend/vite.config.extra.ts"), List.of("frontend/vite.config.extra.ts"), 1
        ));
        tests.add(new Fixture(
            "Feature-T24 vite-config-exact-scope directory declaration fails",
            List.of(viteConfig), List.of("frontend/"), 1
        ));
        tests.add(new Fixture(
            "Feature-T24 vite-config-exact-scope wildcard declaration fails",
            List.of(viteConfig), List.of("frontend/*.ts"), 1
        ));
        for (String broad : List.of(
            "frontend/",
            "frontend",
            "frontend/*",
            "frontend/vite.config.*",
            "frontend/vite.*",
            "*.ts",
            "**"
        )) {
            tests.add(new Fixture(
                "Feature-T24 vite-config-exact-scope broad declaration rejected: " + broad,
                List.of(viteConfig), List.of(broad), 1
            ));
        }

        List<String> featureT23Paths = List.of(
            "tools/aeroclub_sync.py",
            "tools/test_aeroclub_sync.py",
            "tools/README.md"
        );
        for (String path : featureT23Paths) {
            addExactPathFixtures(tests, path,
                "Feature-T23 tools path declared: " + path,
                "Feature-T23 tools path undeclared: " + path);
            for (String broad : List.of("tools/", "tools", "tools/*", "tools/**", "tools/*.py")) {
                tests.add(new Fixture(
                    "Feature-T23 broad declaration rejected: " + broad + " for " + path,
                    List.of(path), List.of(broad), 1
                ));
            }
        }
        tests.add(new Fixture(
            "Feature-T23 all exact tools paths declared together",
            featureT23Paths, featureT23Paths, 0
        ));
        for (String sibling : List.of(
            "tools/other.py",
            "tools/aeroclub_sync.py.bak",
            "tools/nested/aeroclub_sync.py",
            "tools/README.md/child",
            "tools/readme.md",
            "frontend/tools/aeroclub_sync.py"
        )) {
            tests.add(new Fixture(
                "Feature-T23 undeclared sibling rejected: " + sibling,
                List.of(sibling), List.of(), 1
            ));
            tests.add(new Fixture(
                "Feature-T23 sibling not covered by exact declarations: " + sibling,
                List.of(sibling), featureT23Paths, 1
            ));
            tests.add(new Fixture(
                "Feature-T23 sibling cannot be declared: " + sibling,
                List.of(sibling), List.of(sibling), 1
            ));
        }
        tests.add(new Fixture(
            "Feature-T23 existing control: built-in backend path allowed",
            List.of("backend/src/main/java/Example.java"), List.of(), 0
        ));
        tests.add(new Fixture(
            "Feature-T23 existing control: unrelated path denied",
            List.of("unrelated/file.txt"), List.of(), 1
        ));
        List<String> agentT70Paths = List.of(
            "harness/roles/procedures/orchestrator/audit.md",
            "harness/roles/procedures/orchestrator/blocking-child.md",
            "harness/roles/procedures/orchestrator/gate-exceptions.md",
            "harness/roles/procedures/orchestrator/human-acceptance.md",
            "harness/roles/procedures/orchestrator/manual-run.md",
            "harness/roles/procedures/orchestrator/recovery.md",
            "harness/roles/procedures/orchestrator/tool-run.md"
        );
        for (String path : agentT70Paths) {
            addExactPathFixtures(tests, path,
                "Agent-T70 exact path declared: " + path,
                "Agent-T70 exact path undeclared: " + path);
        }
        tests.add(new Fixture(
            "Agent-T70 all procedure paths declared together", agentT70Paths, agentT70Paths, 0
        ));
        for (int i = 0; i < agentT70Paths.size(); i++) {
            String path = agentT70Paths.get(i);
            String other = agentT70Paths.get((i + 1) % agentT70Paths.size());
            tests.add(new Fixture(
                "Agent-T70 other procedure path not covered: " + path,
                List.of(path), List.of(other), 1
            ));
        }
        for (String path : List.of(
            "harness/roles/procedures/orchestrator",
            "harness/roles/procedures/orchestrator/",
            "harness/roles/procedures/orchestrator/other.md",
            "harness/roles/procedures/auditor/other.md"
        )) {
            tests.add(new Fixture(
                "Agent-T70 non-entry rejected: " + path,
                List.of(path), agentT70Paths, 1
            ));
            tests.add(new Fixture(
                "Agent-T70 non-entry rejected as allowance: " + path,
                List.of("harness/roles/orchestrator.md"),
                List.of("harness/roles/orchestrator.md", path), 1
            ));
        }
        List<String> agentT74Paths = List.of(
            "harness/roles/procedures/evaluator/api-and-contract-review.md",
            "harness/roles/procedures/evaluator/browser-and-ui-evidence.md",
            "harness/roles/procedures/evaluator/continuations-and-amendments.md",
            "harness/roles/procedures/evaluator/plan-content-exceptions.md",
            "harness/roles/procedures/evaluator/protected-inputs.md",
            "harness/roles/procedures/evaluator/ticket-review-patterns.md",
            "harness/roles/procedures/evaluator/tool-run.md",
            "harness/roles/procedures/evaluator/verification-environment.md"
        );
        for (String path : agentT74Paths) {
            addExactPathFixtures(tests, path,
                "Agent-T74 exact path declared: " + path,
                "Agent-T74 exact path undeclared: " + path);
        }
        tests.add(new Fixture(
            "Agent-T74 all procedure paths declared together", agentT74Paths, agentT74Paths, 0
        ));
        for (int i = 0; i < agentT74Paths.size(); i++) {
            String path = agentT74Paths.get(i);
            String other = agentT74Paths.get((i + 1) % agentT74Paths.size());
            tests.add(new Fixture(
                "Agent-T74 other procedure path not covered: " + path,
                List.of(path), List.of(other), 1
            ));
        }
        for (String path : List.of(
            "harness/roles/procedures/evaluator",
            "harness/roles/procedures/evaluator/",
            "harness/roles/procedures/evaluator/other.md",
            "harness/roles/procedures/auditor/other.md"
        )) {
            tests.add(new Fixture(
                "Agent-T74 non-entry rejected: " + path,
                List.of(path), agentT74Paths, 1
            ));
            tests.add(new Fixture(
                "Agent-T74 non-entry rejected as allowance: " + path,
                List.of("harness/roles/evaluator.md"),
                List.of("harness/roles/evaluator.md", path), 1
            ));
        }
        List<String> agentT75Paths = List.of(
            "harness/roles/procedures/implementor/api-and-contract.md",
            "harness/roles/procedures/implementor/browser-and-ui.md",
            "harness/roles/procedures/implementor/data-and-validation.md",
            "harness/roles/procedures/implementor/documentation-and-harness.md",
            "harness/roles/procedures/implementor/environment-and-boundaries.md",
            "harness/roles/procedures/implementor/plan-content-exception.md",
            "harness/roles/procedures/implementor/tool-run.md",
            "harness/roles/procedures/implementor/verification-patterns.md"
        );
        for (String path : agentT75Paths) {
            addExactPathFixtures(tests, path,
                "Agent-T75 exact path declared: " + path,
                "Agent-T75 exact path undeclared: " + path);
        }
        tests.add(new Fixture(
            "Agent-T75 all procedure paths declared together", agentT75Paths, agentT75Paths, 0
        ));
        for (int i = 0; i < agentT75Paths.size(); i++) {
            String path = agentT75Paths.get(i);
            String other = agentT75Paths.get((i + 1) % agentT75Paths.size());
            tests.add(new Fixture(
                "Agent-T75 other procedure path not covered: " + path,
                List.of(path), List.of(other), 1
            ));
        }
        for (String path : List.of(
            "harness/roles/procedures/implementor",
            "harness/roles/procedures/implementor/",
            "harness/roles/procedures/implementor/other.md",
            "harness/roles/procedures/auditor/other.md"
        )) {
            tests.add(new Fixture(
                "Agent-T75 non-entry rejected: " + path,
                List.of(path), agentT75Paths, 1
            ));
            tests.add(new Fixture(
                "Agent-T75 non-entry rejected as allowance: " + path,
                List.of("harness/roles/implementor.md"),
                List.of("harness/roles/implementor.md", path), 1
            ));
        }
        List<String> agentT81Paths = List.of(
            "harness/roles/procedures/ticket-author/acceptance-and-verification.md",
            "harness/roles/procedures/ticket-author/execution-profile-and-paths.md",
            "harness/roles/procedures/ticket-author/refinement-and-delivery.md",
            "harness/roles/procedures/ticket-author/source-evidence-and-design.md",
            "harness/roles/procedures/ticket-author/specialized-api-and-generated.md",
            "harness/roles/procedures/ticket-author/specialized-harness-and-process.md",
            "harness/roles/procedures/ticket-author/specialized-ui-and-import.md"
        );
        for (String path : agentT81Paths) {
            addExactPathFixtures(tests, path,
                "Agent-T81 exact path declared: " + path,
                "Agent-T81 exact path undeclared: " + path);
        }
        tests.add(new Fixture(
            "Agent-T81 all procedure paths declared together", agentT81Paths, agentT81Paths, 0
        ));
        for (int i = 0; i < agentT81Paths.size(); i++) {
            String path = agentT81Paths.get(i);
            String other = agentT81Paths.get((i + 1) % agentT81Paths.size());
            tests.add(new Fixture(
                "Agent-T81 other procedure path not covered: " + path,
                List.of(path), List.of(other), 1
            ));
        }
        for (String path : List.of(
            "harness/roles/procedures/ticket-author",
            "harness/roles/procedures/ticket-author/",
            "harness/roles/procedures/ticket-author/other.md",
            "harness/roles/procedures/auditor/other.md"
        )) {
            tests.add(new Fixture(
                "Agent-T81 non-entry rejected: " + path,
                List.of(path), agentT81Paths, 1
            ));
            tests.add(new Fixture(
                "Agent-T81 non-entry rejected as allowance: " + path,
                List.of("harness/roles/ticket-author.md"),
                List.of("harness/roles/ticket-author.md", path), 1
            ));
        }
        List<String> agentT82Paths = List.of(
            "harness/roles/procedures/auditor/exclusions-and-scope.md",
            "harness/roles/procedures/auditor/fixes-and-followups.md",
            "harness/roles/procedures/auditor/orchestrated-run.md",
            "harness/roles/procedures/auditor/report-evidence.md",
            "harness/roles/procedures/auditor/standalone-run.md"
        );
        for (String path : agentT82Paths) {
            addExactPathFixtures(tests, path,
                "Agent-T82 exact path declared: " + path,
                "Agent-T82 exact path undeclared: " + path);
        }
        tests.add(new Fixture(
            "Agent-T82 all procedure paths declared together", agentT82Paths, agentT82Paths, 0
        ));
        for (int i = 0; i < agentT82Paths.size(); i++) {
            String path = agentT82Paths.get(i);
            String other = agentT82Paths.get((i + 1) % agentT82Paths.size());
            tests.add(new Fixture(
                "Agent-T82 other procedure path not covered: " + path,
                List.of(path), List.of(other), 1
            ));
        }
        for (String path : List.of(
            "harness/roles/procedures/auditor",
            "harness/roles/procedures/auditor/",
            "harness/roles/procedures/auditor/other.md",
            "harness/roles/procedures/ticket-author/other.md"
        )) {
            tests.add(new Fixture(
                "Agent-T82 non-entry rejected: " + path,
                List.of(path), agentT82Paths, 1
            ));
            tests.add(new Fixture(
                "Agent-T82 non-entry rejected as allowance: " + path,
                List.of("harness/roles/auditor.md"),
                List.of("harness/roles/auditor.md", path), 1
            ));
        }
        List<String> agentT63Paths = List.of(
            "harness/scripts/token-usage.mjs",
            "harness/scripts/token-usage.node-test.mjs"
        );
        for (String path : agentT63Paths) {
            addExactPathFixtures(tests, path,
                "Agent-T63 exact path declared: " + path,
                "Agent-T63 exact path undeclared: " + path);
        }
        tests.add(new Fixture(
            "Agent-T63 both script paths declared together", agentT63Paths, agentT63Paths, 0
        ));
        for (String path : List.of(
            "harness/scripts/token-usage-extra.mjs",
            "harness/scripts/token-usage.mjs.bak",
            "harness/scripts/token-usage.node-test.mjs.bak",
            "harness/scripts/token-usage"
        )) {
            tests.add(new Fixture(
                "Agent-T63 neighboring path rejected: " + path,
                List.of(path), agentT63Paths, 1
            ));
            tests.add(new Fixture(
                "Agent-T63 neighboring path cannot be declared: " + path,
                List.of("harness/scripts/token-usage.mjs"),
                List.of("harness/scripts/token-usage.mjs", path), 1
            ));
        }
        List<String> featureT33Paths = List.of(
            "tools/battery_log_convert.py",
            "tools/test_battery_log_convert.py"
        );
        for (String path : featureT33Paths) {
            addExactPathFixtures(tests, path,
                "Feature-T33 battery converter exact path declared: " + path,
                "Feature-T33 battery converter exact path undeclared: " + path);
            for (String broad : List.of("tools/", "tools", "tools/*", "tools/**", "tools/*.py")) {
                tests.add(new Fixture(
                    "Feature-T33 broad declaration rejected: " + broad + " for " + path,
                    List.of(path), List.of(broad), 1
                ));
            }
        }
        tests.add(new Fixture(
            "Feature-T33 all exact converter paths declared together",
            featureT33Paths, featureT33Paths, 0
        ));
        for (String neighbor : List.of(
            "tools/battery_log_convert_extra.py",
            "tools/battery_log_convert.py.bak",
            "tools/nested/battery_log_convert.py",
            "tools/test_battery_log_convert.py.bak",
            "frontend/tools/battery_log_convert.py"
        )) {
            tests.add(new Fixture(
                "Feature-T33 neighboring converter path rejected: " + neighbor,
                List.of(neighbor), featureT33Paths, 1
            ));
            tests.add(new Fixture(
                "Feature-T33 neighboring converter path cannot be declared: " + neighbor,
                List.of(neighbor), List.of(neighbor), 1
            ));
        }
        tests.add(new Fixture(
            "Feature-T33 existing control: built-in backend path allowed",
            List.of("backend/src/main/java/Example.java"), List.of(), 0
        ));
        tests.add(new Fixture(
            "Feature-T33 existing control: unrelated path denied",
            List.of("unrelated/file.txt"), List.of(), 1
        ));
        List<String> devT47Paths = List.of(
            "tools/flight_log_md_convert.py",
            "tools/test_flight_log_md_convert.py"
        );
        for (String path : devT47Paths) {
            addExactPathFixtures(tests, path,
                "Dev-T47 converter exact path declared: " + path,
                "Dev-T47 converter exact path undeclared: " + path);
            for (String broad : List.of("tools/", "tools/*", "tools/**")) {
                tests.add(new Fixture(
                    "Dev-T47 broad declaration rejected: " + broad + " for " + path,
                    List.of(path), List.of(broad), 1
                ));
            }
        }
        tests.add(new Fixture(
            "Dev-T47 all exact converter paths declared together",
            devT47Paths, devT47Paths, 0
        ));
        for (String neighbor : List.of(
            "tools/flight_log_md_convert_extra.py",
            "tools/flight_log_md_convert.py.bak",
            "tools/test_flight_log_md_convert_extra.py"
        )) {
            tests.add(new Fixture(
                "Dev-T47 neighboring path rejected: " + neighbor,
                List.of(neighbor), devT47Paths, 1
            ));
            tests.add(new Fixture(
                "Dev-T47 neighboring path rejected even when declared: " + neighbor,
                List.of(neighbor), List.of(neighbor), 1
            ));
        }
        tests.add(new Fixture(
            "Dev-T47 tools directory allowance rejected",
            devT47Paths, List.of("tools/"), 1
        ));
        List<String> backupMappingPaths = List.of(
            "tools/backup_to_mapping.py",
            "tools/test_backup_to_mapping.py"
        );
        for (String path : backupMappingPaths) {
            addExactPathFixtures(tests, path,
                "Backup mapping helper exact path declared: " + path,
                "Backup mapping helper exact path undeclared: " + path);
        }
        tests.add(new Fixture(
            "Backup mapping helper both exact paths declared together",
            backupMappingPaths, backupMappingPaths, 0
        ));
        for (String neighbor : List.of(
            "tools/backup_to_mapping_extra.py",
            "tools/backup_to_mapping.py.bak",
            "tools/test_backup_to_mapping_extra.py"
        )) {
            tests.add(new Fixture(
                "Backup mapping helper neighboring path rejected: " + neighbor,
                List.of(neighbor), backupMappingPaths, 1
            ));
            tests.add(new Fixture(
                "Backup mapping helper neighboring path rejected even when declared: " + neighbor,
                List.of(neighbor), List.of(neighbor), 1
            ));
        }
        tests.add(new Fixture(
            "Backup mapping helper tools directory allowance rejected",
            backupMappingPaths, List.of("tools/"), 1
        ));
        return tests;
    }
}
