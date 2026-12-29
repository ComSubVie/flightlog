import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import javax.tools.ToolProvider;

class CommitScope {

    static final String[] ALLOWED_PREFIXES = {
        "backend/src/",
        "frontend/src/",
        "frontend/scripts/"
    };
    static final String[] ALLOWED_FILES = {
        ".env.example",
        ".gitignore",
        "Makefile",
        "frontend/index.html",
        "frontend/package.json",
        "frontend/public/favicon.ico",
        "harness/gates/commit-scope.java"
    };
    static final Set<String> DECLARABLE_PATHS = Set.of(
        ".dockerignore",
        ".github/agents/archiver.agent.md",
        ".github/agents/auditor.agent.md",
        ".github/agents/evaluator.agent.md",
        ".github/agents/implementor.agent.md",
        ".github/agents/learner.agent.md",
        ".github/agents/lightweight.agent.md",
        ".github/agents/orchestrator.agent.md",
        ".github/agents/ticket-author.agent.md",
        ".github/dependabot.yml",
        ".github/workflows/release.yml",
        "CLAUDE.md",
        "README.md",
        "backend/DEV-GUIDELINES.md",
        "backend/Dockerfile",
        "backend/README.md",
        "backend/SPEC.md",
        "backend/build.gradle",
        "backend/gradle/wrapper/gradle-wrapper.jar",
        "backend/gradle/wrapper/gradle-wrapper.properties",
        "backend/gradlew",
        "backend/gradlew.bat",
        "compose.yaml",
        "contracts/openapi.yaml",
        "docs/SPEC.md",
        "docs/architecture.md",
        "docs/user-guide-content/admin.md",
        "docs/user-guide-content/pilot.md",
        "docs/user-guide-content/viewer.md",
        "frontend/DEV-GUIDELINES.md",
        "frontend/Dockerfile",
        "frontend/Dockerfile.browser-check",
        "frontend/README.md",
        "frontend/SPEC.md",
        "frontend/nginx.conf",
        "frontend/package-lock.json",
        "frontend/tools/browser-check.cli-fixture.mjs",
        "frontend/tools/browser-check.lifecycle.mjs",
        "frontend/tools/browser-check.mjs",
        "frontend/tools/user-guide.mjs",
        "frontend/tools/user-guide.node-test.mjs",
        "frontend/vite.config.ts",
        "harness/README.md",
        "harness/commit-messages.md",
        "harness/gates/CommitScopeTest.java",
        "harness/gates/PreflightTest.java",
        "harness/gates/TicketAuthorWrapperTest.java",
        "harness/gates/handoff-complete.java",
        "harness/gates/preflight.java",
        "harness/plan.md",
        "harness/roles/archiver.md",
        "harness/roles/auditor.md",
        "harness/roles/evaluator.md",
        "harness/roles/implementor.md",
        "harness/roles/learner.md",
        "harness/roles/lightweight.md",
        "harness/roles/orchestrator.md",
        "harness/roles/procedures/auditor/exclusions-and-scope.md",
        "harness/roles/procedures/auditor/fixes-and-followups.md",
        "harness/roles/procedures/auditor/orchestrated-run.md",
        "harness/roles/procedures/auditor/report-evidence.md",
        "harness/roles/procedures/auditor/standalone-run.md",
        "harness/roles/procedures/evaluator/api-and-contract-review.md",
        "harness/roles/procedures/evaluator/browser-and-ui-evidence.md",
        "harness/roles/procedures/evaluator/continuations-and-amendments.md",
        "harness/roles/procedures/evaluator/plan-content-exceptions.md",
        "harness/roles/procedures/evaluator/protected-inputs.md",
        "harness/roles/procedures/evaluator/ticket-review-patterns.md",
        "harness/roles/procedures/evaluator/tool-run.md",
        "harness/roles/procedures/evaluator/verification-environment.md",
        "harness/roles/procedures/implementor/api-and-contract.md",
        "harness/roles/procedures/implementor/browser-and-ui.md",
        "harness/roles/procedures/implementor/data-and-validation.md",
        "harness/roles/procedures/implementor/documentation-and-harness.md",
        "harness/roles/procedures/implementor/environment-and-boundaries.md",
        "harness/roles/procedures/implementor/plan-content-exception.md",
        "harness/roles/procedures/implementor/tool-run.md",
        "harness/roles/procedures/implementor/verification-patterns.md",
        "harness/roles/procedures/orchestrator/audit.md",
        "harness/roles/procedures/orchestrator/blocking-child.md",
        "harness/roles/procedures/orchestrator/gate-exceptions.md",
        "harness/roles/procedures/orchestrator/human-acceptance.md",
        "harness/roles/procedures/orchestrator/manual-run.md",
        "harness/roles/procedures/orchestrator/recovery.md",
        "harness/roles/procedures/orchestrator/tool-run.md",
        "harness/roles/procedures/ticket-author/acceptance-and-verification.md",
        "harness/roles/procedures/ticket-author/execution-profile-and-paths.md",
        "harness/roles/procedures/ticket-author/refinement-and-delivery.md",
        "harness/roles/procedures/ticket-author/source-evidence-and-design.md",
        "harness/roles/procedures/ticket-author/specialized-api-and-generated.md",
        "harness/roles/procedures/ticket-author/specialized-harness-and-process.md",
        "harness/roles/procedures/ticket-author/specialized-ui-and-import.md",
        "harness/roles/ticket-author.md",
        "harness/scripts/run-ticket-amendments.node-test.mjs",
        "harness/scripts/run-ticket-closeout.node-test.mjs",
        "harness/scripts/run-ticket-gate-extensions.node-test.mjs",
        "harness/scripts/run-ticket-lifecycle.node-test.mjs",
        "harness/scripts/run-ticket-metadata.node-test.mjs",
        "harness/scripts/run-ticket-revision.node-test.mjs",
        "harness/scripts/run-ticket-test-helpers.mjs",
        "harness/scripts/run-ticket-topics.node-test.mjs",
        "harness/scripts/run-ticket.mjs",
        "harness/scripts/run-ticket.node-test.mjs",
        "harness/scripts/token-usage.mjs",
        "harness/scripts/token-usage.node-test.mjs",
        "harness/templates/human-acceptance.md",
        "harness/templates/lesson.md",
        "harness/templates/ticket.md",
        "harness/token-usage-backlog.md",
        "learnings/README.md",
        "scripts/generate_release_notes.py",
        "scripts/test_generate_release_notes.py",
        "tools/README.md",
        "tools/aeroclub_sync.py",
        "tools/backup_to_mapping.py",
        "tools/battery_log_convert.py",
        "tools/flight_log_md_convert.py",
        "tools/test_aeroclub_sync.py",
        "tools/test_backup_to_mapping.py",
        "tools/test_battery_log_convert.py",
        "tools/test_flight_log_md_convert.py"
    );
    static final Pattern TICKET_PATH = Pattern.compile(
        "harness/tickets/(?:done/)?(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*\\.md"
    );
    static final Pattern LEARNING_PATH = Pattern.compile(
        "learnings/[a-z0-9]+(?:-[a-z0-9]+)*\\.md"
    );
    static final Pattern CHECK_PATH = Pattern.compile(
        "harness/checks/Compliance-[0-9]{2}\\.md"
    );
    static final Pattern LESSON_PATH = Pattern.compile(
        "harness/lessons/lesson-(?:(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*"
            + "|FL-T[1-7]|Compliance-[0-9]{2})-[0-9]{8}-[0-9]{4}\\.md"
    );
    static final Pattern ARCHIVED_LESSON_PATH = Pattern.compile(
        "harness/lessons/archive/lesson-(?:(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*"
            + "|FL-T[1-7]|Compliance-[0-9]{2})-[0-9]{8}-[0-9]{4}\\.md"
    );

    record Result(int status, String message) { }
    static final String OUT_OF_SCOPE_PREFIX = "FAIL: out-of-scope path: ";
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--self-test")) {
            runSelfTests();
            return;
        }
        if (args.length > 0 && args[0].equals("--report-out-of-scope")) {
            if (args.length < 2 || args.length > 3) {
                System.err.println(
                    "usage: commit-scope --report-out-of-scope <changed-paths.txt>"
                        + " [ticket-declared-allowances.txt]"
                );
                System.exit(2);
            }
            Path allowances = args.length == 3 ? Path.of(args[2]) : null;
            emit(reportOutOfScope(Path.of(args[1]), allowances));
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
        emit(evaluate(Path.of(args[0]), allowances));
    }

    static void emit(Result result) {
        if (result.status() == 0) {
            System.out.println(result.message());
        } else {
            System.err.println(result.message());
            System.exit(result.status());
        }
    }

    static Result validateAllowances(Path allowanceFile, Set<String> declared)
        throws IOException {
        if (allowanceFile == null) {
            return null;
        }
        for (String entry : Files.readAllLines(allowanceFile)) {
            String candidate = entry.trim();
            if (candidate.isEmpty()) {
                continue;
            }
            if (!isValidPath(candidate)) {
                return new Result(1, "FAIL: invalid ticket-declared allowance: " + candidate);
            }
            if (!isDeclarable(candidate) && !isBuiltInFile(candidate)
                && !LEARNING_PATH.matcher(candidate).matches()) {
                return new Result(
                    1, "FAIL: unsupported ticket-declared allowance: " + candidate
                );
            }
            declared.add(candidate);
        }
        return null;
    }

    static List<String> readChangedPaths(Path changedPathsFile) throws IOException {
        List<String> paths = new ArrayList<>(Files.readAllLines(changedPathsFile));
        if (!paths.isEmpty() && paths.get(0).startsWith("\uFEFF")) {
            paths.set(0, paths.get(0).substring(1));
        }
        return paths;
    }

    static Result checkPathScope(String path, Set<String> declared) {
        if (!isBuiltIn(path) && !(isDeclarable(path) && declared.contains(path))) {
            return new Result(1, OUT_OF_SCOPE_PREFIX + path);
        }
        return null;
    }

    static Result evaluate(Path changedPathsFile, Path allowanceFile) throws IOException {
        Set<String> declared = new HashSet<>();
        Result allowanceResult = validateAllowances(allowanceFile, declared);
        if (allowanceResult != null) {
            return allowanceResult;
        }
        for (String path : readChangedPaths(changedPathsFile)) {
            if (path.isBlank()) {
                continue;
            }
            if (!isValidPath(path)) {
                return new Result(1, "FAIL: invalid changed path: " + path);
            }
            Result scope = checkPathScope(path, declared);
            if (scope != null) {
                return scope;
            }
        }
        return new Result(0, "OK: commit scope clean");
    }

    static Result reportOutOfScope(Path changedPathsFile, Path allowanceFile) throws IOException {
        Set<String> declared = new HashSet<>();
        Result allowanceResult = validateAllowances(allowanceFile, declared);
        if (allowanceResult != null) {
            return allowanceResult;
        }
        List<String> paths = readChangedPaths(changedPathsFile);
        for (String path : paths) {
            if (!path.isBlank() && !isValidPath(path)) {
                return new Result(1, "FAIL: invalid changed path: " + path);
            }
        }
        List<String> outOfScope = new ArrayList<>();
        for (String path : paths) {
            if (path.isBlank() || outOfScope.contains(path)) {
                continue;
            }
            if (checkPathScope(path, declared) != null) {
                outOfScope.add(path);
            }
        }
        if (outOfScope.isEmpty()) {
            return new Result(0, "OK: commit scope clean");
        }
        List<String> lines = new ArrayList<>();
        for (String path : outOfScope) {
            lines.add(OUT_OF_SCOPE_PREFIX + path);
        }
        return new Result(1, String.join("\n", lines));
    }

    static boolean isValidPath(String path) {
        return !path.startsWith("/")
            && !path.matches("^[A-Za-z]:/.*")
            && path.indexOf('\\') < 0
            && List.of(path.split("/", -1)).stream()
                .noneMatch(segment -> segment.equals(".") || segment.equals(".."));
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
        Path classes = Files.createTempDirectory("commit-scope-tests-");
        try {
            int compilation = ToolProvider.getSystemJavaCompiler().run(
                null, null, null, "-d", classes.toString(),
                "harness/gates/commit-scope.java", "harness/gates/CommitScopeTest.java"
            );
            if (compilation != 0) {
                throw new IllegalStateException("could not compile commit-scope.java self-tests");
            }
            Path java = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").toLowerCase().contains("win")
                    ? "java.exe" : "java");
            int status = new ProcessBuilder(java.toString(), "-cp", classes.toString(),
                "CommitScopeTest").inheritIO().start().waitFor();
            if (status != 0) {
                throw new IllegalStateException("commit-scope.java self-tests failed with exit " + status);
            }
        } finally {
            try (var files = Files.walk(classes)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }
}
