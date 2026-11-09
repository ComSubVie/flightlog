import java.nio.file.*;
import java.util.List;
import java.util.Set;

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
        "frontend/DEV-GUIDELINES.md",
        "backend/DEV-GUIDELINES.md",
        "frontend/public/favicon.ico",
        "harness/gates/commit-scope.java"
    };
    static final Set<String> DECLARABLE_PATHS = Set.of(
        ".github/agents/evaluator.agent.md",
        ".github/agents/implementor.agent.md",
        ".github/agents/orchestrator.agent.md",
        "docs/SPEC.md",
        "backend/SPEC.md",
        "frontend/SPEC.md",
        "contracts/openapi.yaml",
        "harness/roles/orchestrator.md",
        "harness/plan.md",
        "harness/roles/ticket-author.md",
        "harness/roles/implementor.md",
        "harness/roles/learner.md",
        "harness/roles/auditor.md",
        "harness/templates/ticket.md",
        "harness/checks/Compliance-05.md",
        "harness/checks/Compliance-07.md",
        "harness/lessons/lesson-Bug-T1-20261108-1808.md",
        "harness/lessons/lesson-Bug-T2-20261108-1826.md",
        "harness/lessons/lesson-Bug-T4-20261108-1933.md",
        "harness/lessons/lesson-Bug-T5-20261108-1946.md",
        "harness/lessons/lesson-FL-T1-20261001-1411.md",
        "harness/lessons/lesson-FL-T2-20261001-1513.md",
        "harness/checks/Compliance-03.md",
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
    );

    public static void main(String[] args) throws Exception {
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
        Set<String> declared = args.length >= 2
            ? readAllowances(Path.of(args[1]))
            : Set.of();
        List<String> paths = Files.readAllLines(Path.of(args[0]));
        for (int i = 0; i < paths.size(); i++) {
            String path = paths.get(i);
            if (i == 0 && path.startsWith("\uFEFF")) {
                path = path.substring(1);
            }
            if (path.isBlank()) {
                continue;
            }
            boolean allowed = false;
            for (String prefix : ALLOWED_PREFIXES) {
                if (path.startsWith(prefix)) {
                    allowed = true;
                    break;
                }
            }
            for (String file : ALLOWED_FILES) {
                if (path.equals(file)) {
                    allowed = true;
                    break;
                }
            }
            if (DECLARABLE_PATHS.contains(path) && declared.contains(path)) {
                allowed = true;
            }
            if (!allowed) {
                System.err.println("FAIL: out-of-scope path: " + path);
                System.exit(1);
            }
        }
        System.out.println("OK: commit scope clean");
    }

    static Set<String> readAllowances(Path path) throws Exception {
        Set<String> declared = new java.util.HashSet<>();
        for (String entry : Files.readAllLines(path)) {
            String candidate = entry.trim();
            if (candidate.isEmpty()) {
                continue;
            }
            if (!DECLARABLE_PATHS.contains(candidate)) {
                System.err.println("FAIL: unsupported ticket-declared allowance: " + candidate);
                System.exit(1);
            }
            declared.add(candidate);
        }
        return declared;
    }
}