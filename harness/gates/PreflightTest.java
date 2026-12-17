import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.tools.ToolProvider;

class PreflightTest extends Preflight {
    public static void main(String[] args) throws Exception {
        runSelfTests();
    }

    record ProcessResult(int exitCode, String output) { }

    static void runSelfTests() throws Exception {
        Path worktree = Path.of("").toRealPath();
        Path tempRoot = Path.of(System.getProperty("java.io.tmpdir")).toRealPath();
        if (tempRoot.startsWith(worktree)) {
            tempRoot = Path.of("/tmp").toRealPath();
        }
        if (tempRoot.startsWith(worktree)) {
            throw new IOException("fixture directory must be outside the worktree");
        }
        Path fixtureRoot = Files.createTempDirectory(tempRoot, "preflight-self-test-");
        try {
            Path classes = Files.createDirectory(fixtureRoot.resolve("classes"));
            Path source = Path.of("harness/gates/preflight.java").toRealPath();
            if (ToolProvider.getSystemJavaCompiler().run(
                null, null, null, "-d", classes.toString(), source.toString()
            ) != 0) {
                throw new IllegalStateException("could not compile public preflight command");
            }
            Path javaExe = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").toLowerCase().contains("win")
                    ? "java.exe" : "java");
            int failures = 0;
            failures += testComplianceMentionTransition(fixtureRoot, javaExe, classes);
            failures += testMentionCleanCheckpoint(fixtureRoot, javaExe, classes);
            failures += testMentionMissingRow(fixtureRoot, javaExe, classes);
            failures += testNonidentityMentionControls(fixtureRoot, javaExe, classes);
            failures += testIdentityDuplicateAndGroupDenials(fixtureRoot, javaExe, classes);
            failures += testMalformedIdentityDenials(fixtureRoot, javaExe, classes);
            failures += testMentionLifecycleExactnessDenials(fixtureRoot, javaExe, classes);
            failures += testStrictInitial(fixtureRoot, javaExe, classes);
            failures += testActiveLedgerTransition(fixtureRoot, javaExe, classes);
            failures += testActiveMissingRow(fixtureRoot, javaExe, classes);
            failures += testActiveLedgerDenials(fixtureRoot, javaExe, classes);
            failures += testActiveTreeDenials(fixtureRoot, javaExe, classes);
            failures += testActiveContextAndToolchain(fixtureRoot, javaExe, classes);
            failures += testDispatchGuidance(fixtureRoot, javaExe, classes);
            if (failures != 0) {
                throw new IllegalStateException("FAIL: " + failures + " preflight assertion(s)");
            }
            System.out.println("OK: 14 named preflight scenario groups");
        } finally {
            deleteTree(fixtureRoot);
        }
    }

    static int testComplianceMentionTransition(Path root, Path java, Path classes)
        throws Exception {
        int failures = 0;
        try (FixtureRepo mentioned = new FixtureRepo(root, false, true)) {
            mentioned.writePlan(mentioned.transition("to-do", "in-progress", ""));
            failures += check(mentioned, java, classes,
                "compliance-05-mention-transition",
                mentioned.activeArgs(), 0, true,
                "exact active-ticket lifecycle transition");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: compliance-05-mention-transition: "
                + exception.getMessage());
            failures++;
        }
        try (FixtureRepo noMention = new FixtureRepo(root, false)) {
            noMention.writePlan(noMention.transition("to-do", "in-progress", ""));
            failures += check(noMention, java, classes,
                "compliance-05-mention-transition no-mention positive control",
                noMention.activeArgs(), 0, true,
                "exact active-ticket lifecycle transition");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: compliance-05-mention-transition control: "
                + exception.getMessage());
            failures++;
        }
        if (failures == 0) {
            System.out.println("PASS: compliance-05-mention-transition");
        }
        return failures;
    }

    static int testMentionCleanCheckpoint(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false, true)) {
            repo.writePlan(repo.planWithStatus("in-progress"));
            commitPlan(repo, Files.readString(repo.path.resolve(ACTIVE_LEDGER)),
                "mentioned in-progress checkpoint");
            failures += check(repo, java, classes, "mention-clean-checkpoint",
                repo.activeArgs(), 0, true, "clean in-progress checkpoint");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: mention-clean-checkpoint: " + exception.getMessage());
            failures++;
        }
        try (FixtureRepo noIdentity = new FixtureRepo(root, true, true)) {
            failures += check(noIdentity, java, classes,
                "mention-clean-checkpoint mention without active identity",
                noIdentity.activeArgs(), 1, true,
                "clean active checkpoint requires one matching in-progress row");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: mention-clean-checkpoint negative control: "
                + exception.getMessage());
            failures++;
        }
        if (failures == 0) {
            System.out.println("PASS: mention-clean-checkpoint");
        }
        return failures;
    }

    static int testMentionMissingRow(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, true, true)) {
            failures += checkPlan(repo, java, classes, "mention-missing-row exact insertion",
                repo.withInsertedRow(repo.basePlan), 0, "exact missing-row insertion");
            failures += missingRowReject(repo, java, classes, "wrong group with mention",
                insertInGroup(repo, "Features"));
            failures += missingRowReject(repo, java, classes, "wrong order with mention",
                insertInWrongOrder(repo));
            failures += missingRowReject(repo, java, classes, "wrong title with mention",
                repo.withInsertedRow(repo.basePlan).replace(repo.title, "Wrong title"));
            failures += missingRowReject(repo, java, classes, "wrong link with mention",
                repo.withInsertedRow(repo.basePlan).replace(
                    "tickets/" + repo.ticketId + ".md", "tickets/Agent-T1.md"
                ));
            failures += missingRowReject(repo, java, classes, "nonempty date with mention",
                repo.withInsertedRow(repo.basePlan).replace(
                    "| in-progress | " + repo.title + " |  |",
                    "| in-progress | " + repo.title + " | 2026-11-23 |"
                ));
            String extraRow = repo.withInsertedRow(repo.basePlan).replace(
                repo.row("in-progress", "") + "\n",
                repo.row("in-progress", "") + "\n"
                    + "| [Agent-T45](tickets/Agent-T45.md) | to-do | Extra row |  |\n"
            );
            failures += missingRowReject(repo, java, classes, "extra inserted row with mention",
                extraRow);
        } catch (RuntimeException exception) {
            System.err.println("FAIL: mention-missing-row: " + exception.getMessage());
            failures++;
        }
        if (failures == 0) {
            System.out.println("PASS: mention-missing-row");
        }
        return failures;
    }

    static int checkPlan(
        FixtureRepo repo, Path java, Path classes, String label, String plan,
        int expectedExit, String expectedMessage
    ) throws Exception {
        repo.resetInitial();
        repo.writePlan(plan);
        return check(repo, java, classes, label, repo.activeArgs(), expectedExit,
            true, expectedMessage);
    }

    static int testNonidentityMentionControls(
        Path root, Path java, Path classes
    ) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false)) {
            String baseline = repo.basePlan.replace(
                "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |",
                "| [Agent-T1](tickets/Agent-T1.md) | to-do | Mentions "
                    + repo.ticketId + " |  |"
            );
            commitPlan(repo, baseline, "other ticket title mentions active id");
            repo.writePlan(baseline.replace(repo.row("to-do", ""),
                repo.row("in-progress", "")));
            failures += check(repo, java, classes,
                "nonidentity-mention-controls other ticket title",
                repo.activeArgs(), 0, true, "exact active-ticket lifecycle transition");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: nonidentity-mention-controls title: "
                + exception.getMessage());
            failures++;
        }
        try (FixtureRepo repo = new FixtureRepo(root, false, true)) {
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            failures += check(repo, java, classes,
                "nonidentity-mention-controls reference/findings table",
                repo.activeArgs(), 0, true, "exact active-ticket lifecycle transition");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: nonidentity-mention-controls reference: "
                + exception.getMessage());
            failures++;
        }
        try (FixtureRepo repo = new FixtureRepo(root, false)) {
            String longerTicketId = repo.ticketId + "0";
            String longerId = "| [" + longerTicketId + "](tickets/" + longerTicketId
                + ".md) | to-do"
                + " | Longer ticket ID |  |";
            String baseline = repo.basePlan.replace(
                repo.row("to-do", "") + "\n",
                repo.row("to-do", "") + "\n" + longerId + "\n");
            commitPlan(repo, baseline, "longer ticket identity");
            repo.writePlan(baseline.replace(repo.row("to-do", ""),
                repo.row("in-progress", "")));
            failures += check(repo, java, classes,
                "nonidentity-mention-controls longer ticket identity",
                repo.activeArgs(), 0, true, "exact active-ticket lifecycle transition");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: nonidentity-mention-controls longer id: "
                + exception.getMessage());
            failures++;
        }
        if (failures == 0) {
            System.out.println("PASS: nonidentity-mention-controls");
        }
        return failures;
    }

    static int testIdentityDuplicateAndGroupDenials(
        Path root, Path java, Path classes
    ) throws Exception {
        int failures = 0;
        for (IdentityDenial testCase : List.of(
            new IdentityDenial("duplicate matching-group", PreflightTest::withDuplicateIdentity),
            new IdentityDenial("cross-group duplicate",
                repo -> insertAfterBugRow(repo, repo.row("to-do", ""))),
            new IdentityDenial("sole wrong-group", PreflightTest::soleWrongGroup)
        )) {
            for (boolean transition : List.of(false, true)) {
                failures += identityDenial(root, java, classes, testCase, transition);
            }
        }
        if (failures == 0) {
            System.out.println("PASS: identity-duplicate-and-group-denials");
        }
        return failures;
    }

    record IdentityDenial(String label, FixturePlan plan) { }

    interface FixturePlan {
        String apply(FixtureRepo repo);
    }

    static int identityDenial(
        Path root, Path java, Path classes, IdentityDenial testCase, boolean transition
    ) throws Exception {
        int failures = 0;
        String label = testCase.label() + (transition ? " transition" : " checkpoint");
        try (FixtureRepo repo = new FixtureRepo(root, false, true)) {
            String baseline = testCase.plan().apply(repo);
            if (!transition) {
                baseline = baseline.replace(repo.row("to-do", ""),
                    repo.row("in-progress", ""));
                commitPlan(repo, baseline, label);
                failures += check(repo, java, classes,
                    "identity-duplicate-and-group-denials " + label,
                    repo.activeArgs(), 1, true, null);
            } else {
                commitPlan(repo, baseline, label);
                String edited = replaceFirstLiteral(baseline, repo.row("to-do", ""),
                    repo.row("in-progress", ""));
                repo.writePlan(edited);
                failures += check(repo, java, classes,
                    "identity-duplicate-and-group-denials " + label,
                    repo.activeArgs(), 1, true, null);
            }
        } catch (RuntimeException exception) {
            System.err.println("FAIL: identity-duplicate-and-group-denials "
                + label + ": " + exception.getMessage());
            failures++;
        }
        return failures;
    }

    static String insertAfterBugRow(FixtureRepo repo, String row) {
        String anchor = "| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug fixture |  |\n";
        return repo.basePlan.replace(anchor, anchor + row + "\n");
    }

    static String soleWrongGroup(FixtureRepo repo) {
        String agentsWithoutIdentity = repo.basePlan.replace(repo.row("to-do", "") + "\n", "");
        String anchor = "| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug fixture |  |\n";
        return agentsWithoutIdentity.replace(anchor, anchor + repo.row("to-do", "") + "\n");
    }

    static String replaceFirstLiteral(String text, String target, String replacement) {
        int index = text.indexOf(target);
        if (index < 0) {
            throw new IllegalArgumentException("fixture text to replace was not found");
        }
        return text.substring(0, index) + replacement
            + text.substring(index + target.length());
    }

    static String withDuplicateIdentity(FixtureRepo repo) {
        return repo.basePlan.replace(
            repo.row("to-do", "") + "\n",
            repo.row("to-do", "") + "\n" + repo.row("to-do", "") + "\n"
        );
    }

    static void commitPlan(FixtureRepo repo, String plan, String message) throws Exception {
        repo.writePlan(plan);
        repo.git("add", ACTIVE_LEDGER);
        repo.git("commit", "-q", "-m", message);
    }

    static int testMalformedIdentityDenials(
        Path root, Path java, Path classes
    ) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false, true)) {
            String canonical = repo.row("in-progress", "");
            String wrongLink = canonical.replace(
                "tickets/" + repo.ticketId + ".md", "tickets/Agent-T1.md");
            failures += committedIdentityReject(repo, java, classes, "wrong link",
                repo.basePlan.replace(repo.row("to-do", ""), wrongLink));
            String wrongTitle = canonical.replace(repo.title, "Wrong title");
            failures += committedIdentityReject(repo, java, classes, "wrong title",
                repo.basePlan.replace(repo.row("to-do", ""), wrongTitle));
            String wrongCellCount = "| [" + repo.ticketId + "](tickets/" + repo.ticketId
                + ".md) | in-progress | " + repo.title + " |";
            failures += committedIdentityReject(repo, java, classes, "wrong cell count",
                repo.basePlan.replace(repo.row("to-do", ""), wrongCellCount));
            String malformedAndValid = repo.basePlan.replace(repo.row("to-do", ""),
                canonical + "\n" + wrongLink);
            failures += committedIdentityReject(repo, java, classes,
                "malformed candidate alongside valid identity", malformedAndValid);
            String canonicalCheckpoint = repo.basePlan.replace(repo.row("to-do", ""), canonical);
            commitPlan(repo, canonicalCheckpoint, "canonical in-progress identity");
            failures += check(repo, java, classes, "malformed identity canonical control",
                repo.activeArgs(), 0, true, "clean in-progress checkpoint");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: malformed-identity-denials: " + exception.getMessage());
            failures++;
        }
        try (FixtureRepo repo = new FixtureRepo(root, true, true)) {
            String malformed = "| [" + repo.ticketId + "](tickets/Agent-T1.md) | to-do"
                + " | " + repo.title + " |  |";
            String baseline = repo.basePlan.replace(
                "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |\n",
                "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |\n"
                    + malformed + "\n"
            );
            commitPlan(repo, baseline, "committed malformed candidate");
            String attemptedInsertion = baseline.replace(
                "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |\n",
                "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |\n"
                    + repo.row("in-progress", "") + "\n"
            );
            repo.writePlan(attemptedInsertion);
            failures += check(repo, java, classes,
                "malformed-identity-denials malformed candidate cannot be bypassed by insertion",
                repo.activeArgs(), 1, true, null);
        } catch (RuntimeException exception) {
            System.err.println("FAIL: malformed-identity-denials insertion bypass: "
                + exception.getMessage());
            failures++;
        }
        if (failures == 0) {
            System.out.println("PASS: malformed-identity-denials");
        }
        return failures;
    }

    static int committedIdentityReject(
        FixtureRepo repo, Path java, Path classes, String label, String plan
    ) throws Exception {
        commitPlan(repo, plan, "malformed identity " + label);
        return check(repo, java, classes, "malformed-identity-denials " + label,
            repo.activeArgs(), 1, true, null);
    }

    static int testMentionLifecycleExactnessDenials(
        Path root, Path java, Path classes
    ) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false, true)) {
            for (String prior : List.of("to-do", "failed", "awaiting-human")) {
                repo.resetInitial();
                if (!"to-do".equals(prior)) {
                    commitPlan(repo, repo.planWithStatus(prior), "prior " + prior);
                }
                repo.writePlan(repo.transition(prior, "in-progress", ""));
                failures += check(repo, java, classes,
                    "mention-lifecycle-exactness-denials allowed " + prior,
                    repo.activeArgs(), 0, true,
                    "exact active-ticket lifecycle transition");
            }
            repo.resetInitial();
            commitPlan(repo, repo.planWithStatus("done"), "unsupported prior");
            repo.writePlan(repo.transition("done", "in-progress", ""));
            failures += check(repo, java, classes,
                "mention-lifecycle-exactness-denials unsupported prior status",
                repo.activeArgs(), 1, true, "not an allowed lifecycle operation");

            PlanDenial[] denials = {
                new PlanDenial("wrong target",
                    repo.basePlan.replace(repo.row("to-do", ""), repo.row("failed", ""))),
                new PlanDenial("nonempty date",
                    repo.transition("to-do", "in-progress", "2026-11-23")),
                new PlanDenial("active title edit",
                    repo.transition("to-do", "in-progress", "").replace(
                        repo.title, "Changed active title")),
                new PlanDenial("active link edit",
                    repo.transition("to-do", "in-progress", "").replace(
                        "tickets/" + repo.ticketId + ".md", "tickets/Agent-T1.md")),
                new PlanDenial("another ticket edit",
                    repo.transition("to-do", "in-progress", "").replace(
                        "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |",
                        "| [Agent-T1](tickets/Agent-T1.md) | failed | Existing fixture |  |")),
                new PlanDenial("unrelated whitespace",
                    repo.transition("to-do", "in-progress", "").replace(
                        "### Agents", "### Agents ")),
                new PlanDenial("Compliance findings edit",
                    repo.transition("to-do", "in-progress", "").replace(
                        FixtureRepo.COMPLIANCE_FINDINGS,
                        "findings: 3 ticketed (Dev-T20, Agent-T62), "
                            + "2 duplicate (Dev-T18, Dev-T19)"))
            };
            failures += checkPlanDenials(repo, java, classes,
                "mention-lifecycle-exactness-denials", denials);
            failures += checkPlan(repo, java, classes,
                "mention-lifecycle-exactness-denials exact status-only control",
                repo.transition("to-do", "in-progress", ""), 0,
                "exact active-ticket lifecycle transition");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: mention-lifecycle-exactness-denials: "
                + exception.getMessage());
            failures++;
        }
        if (failures == 0) {
            System.out.println("PASS: mention-lifecycle-exactness-denials");
        }
        return failures;
    }

    record PlanDenial(String label, String plan) { }

    static int checkPlanDenials(
        FixtureRepo repo, Path java, Path classes, String group, PlanDenial... denials
    ) throws Exception {
        int failures = 0;
        for (PlanDenial denial : denials) {
            failures += checkPlan(repo, java, classes, group + " " + denial.label(),
                denial.plan(), 1, null);
        }
        return failures;
    }

    static int testStrictInitial(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false)) {
            failures += check(repo, java, classes, "strict-initial clean tree",
                new String[] { repo.ticketId }, 0, true, null);
            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            failures += check(repo, java, classes, "strict-initial rejects valid active ledger edit",
                new String[] { repo.ticketId }, 1, false, "working tree is not clean");
            repo.reset();
            repo.write("harness/other.md", "changed\n");
            failures += check(repo, java, classes, "strict-initial rejects another tracked edit",
                new String[] { repo.ticketId }, 1, false, "working tree is not clean");
            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            repo.git("add", "harness/plan.md");
            failures += check(repo, java, classes, "strict-initial rejects staged ledger edit",
                new String[] { repo.ticketId }, 1, false, "working tree is not clean");
            repo.reset();
            repo.write("untracked.txt", "untracked\n");
            failures += check(repo, java, classes, "strict-initial rejects untracked file",
                new String[] { repo.ticketId }, 1, false, "working tree is not clean");
            repo.reset();
            failures += check(repo, java, classes, "strict-initial rejects wrong branch",
                new String[] { "wrong-branch" }, 1, false, "expected wrong-branch");
            repo.reset();
            repo.removeTool("npm");
            failures += check(repo, java, classes, "strict-initial rejects unavailable toolchain",
                new String[] { repo.ticketId }, 1, false, "npm not found on PATH");
            System.out.println("PASS: strict-initial");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: strict-initial: " + exception.getMessage());
            failures++;
        }
        return failures;
    }

    static int testActiveLedgerTransition(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false)) {
            for (String prior : List.of("to-do", "failed", "awaiting-human")) {
                repo.reset();
                if (!"to-do".equals(prior)) {
                    repo.writePlan(repo.planWithStatus(prior));
                    repo.git("add", ACTIVE_LEDGER);
                    repo.git("commit", "-q", "-m", "previous lifecycle state");
                }
                repo.writePlan(repo.transition(prior, "in-progress", ""));
                String label = "active-ledger-transition " + prior + " -> in-progress";
                failures += check(repo, java, classes, label + " strict comparison",
                    new String[] { repo.ticketId }, 1, false, "working tree is not clean");
                failures += check(repo, java, classes, label + " active mode",
                    repo.activeArgs(), 0, true, "exact active-ticket lifecycle transition");
            }
            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            repo.git("add", "harness/plan.md");
            repo.git("commit", "-m", "in-progress checkpoint");
            failures += check(repo, java, classes, "active-ledger-transition clean checkpoint",
                repo.activeArgs(), 0, true, "clean in-progress checkpoint");

            repo.resetInitial();
            repo.writePlan(addTokensColumn(repo.basePlan));
            repo.git("add", "harness/plan.md");
            repo.git("commit", "-q", "-m", "five-cell baseline");
            repo.writePlan(addTokensColumn(repo.transition("to-do", "in-progress", "")));
            failures += check(repo, java, classes,
                "active-ledger-transition five-cell transition",
                repo.activeArgs(), 0, true, "exact active-ticket lifecycle transition");

            repo.resetInitial();
            String tokenBase = addTokensColumn(repo.basePlan).replace(
                "| to-do | " + repo.title + " |  |  |",
                "| to-do | " + repo.title + " |  | 123 |");
            repo.writePlan(tokenBase);
            repo.git("add", "harness/plan.md");
            repo.git("commit", "-q", "-m", "five-cell filled-token baseline");
            repo.writePlan(tokenBase.replace(
                "| to-do | " + repo.title + " |  | 123 |",
                "| in-progress | " + repo.title + " |  | 123 |"));
            failures += check(repo, java, classes,
                "active-ledger-transition five-cell filled token",
                repo.activeArgs(), 0, true, "exact active-ticket lifecycle transition");

            repo.resetInitial();
            repo.writePlan(addTokensColumn(repo.basePlan));
            repo.git("add", "harness/plan.md");
            repo.git("commit", "-q", "-m", "five-cell invalid-token baseline");
            String invalidToken = addTokensColumn(repo.transition("to-do", "in-progress", ""))
                .replace("| in-progress | " + repo.title + " |  |  |",
                    "| in-progress | " + repo.title + " |  | 12x |");
            repo.writePlan(invalidToken);
            failures += check(repo, java, classes,
                "active-ledger-transition five-cell invalid token",
                repo.activeArgs(), 1, true, null);

            repo.resetInitial();
            repo.writePlan(addTokensColumn(repo.planWithStatus("in-progress")));
            repo.git("add", "harness/plan.md");
            repo.git("commit", "-q", "-m", "five-cell in-progress checkpoint");
            failures += check(repo, java, classes,
                "active-ledger-transition five-cell clean checkpoint",
                repo.activeArgs(), 0, true, "clean in-progress checkpoint");
            System.out.println("PASS: active-ledger-transition");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: active-ledger-transition: " + exception.getMessage());
            failures++;
        }
        return failures;
    }

    static int testActiveMissingRow(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, true)) {
            String exact = repo.withInsertedRow(repo.basePlan);
            repo.writePlan(exact);
            failures += check(repo, java, classes, "active-missing-row exact insertion",
                repo.activeArgs(), 0, true, "exact missing-row insertion");
            repo.reset();
            String wrongTitle = repo.withInsertedRow(repo.basePlan)
                .replace(repo.title, "Wrong title");
            failures += missingRowReject(repo, java, classes, "wrong title", wrongTitle);
            failures += missingRowReject(repo, java, classes, "wrong link",
                repo.withInsertedRow(repo.basePlan).replace(
                    "tickets/" + repo.ticketId + ".md", "tickets/Agent-T1.md"
                ));
            failures += missingRowReject(repo, java, classes, "wrong group",
                insertInGroup(repo, "Features"));
            failures += missingRowReject(repo, java, classes, "wrong order",
                insertInWrongOrder(repo));
            failures += missingRowReject(repo, java, classes, "wrong date",
                repo.withInsertedRow(repo.basePlan).replace(
                    "| in-progress | " + repo.title + " |  |",
                    "| in-progress | " + repo.title + " | 2026-11-23 |"
                ));
            failures += missingRowReject(repo, java, classes, "multiple inserted rows",
                repo.withInsertedRow(repo.basePlan).replace(
                    repo.row("in-progress", ""),
                    repo.row("in-progress", "") + "\n"
                        + "| [Agent-T45](tickets/Agent-T45.md) | to-do | Another |  |"
                ));
            repo.resetInitial();
            repo.writePlan(addTokensColumn(repo.basePlan));
            repo.git("add", "harness/plan.md");
            repo.git("commit", "-q", "-m", "five-cell missing-row baseline");
            repo.writePlan(addTokensColumn(repo.withInsertedRow(repo.basePlan)));
            failures += check(repo, java, classes,
                "active-missing-row five-cell exact insertion",
                repo.activeArgs(), 0, true, "exact missing-row insertion");
            System.out.println("PASS: active-missing-row");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: active-missing-row: " + exception.getMessage());
            failures++;
        }
        return failures;
    }

    static int missingRowReject(
        FixtureRepo repo, Path java, Path classes, String label, String plan
    ) throws Exception {
        repo.reset();
        repo.writePlan(plan);
        return check(repo, java, classes, "active-missing-row rejects " + label,
            repo.activeArgs(), 1, false, null);
    }

    static String addTokensColumn(String plan) {
        String[] lines = plan.split("\n", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.equals("| Ticket | Status | Specification | Done on |")) {
                line = line + " Tokens |";
            } else if (line.equals("| --- | --- | --- | --- |")) {
                line = line + " --- |";
            } else if (line.startsWith("| [") && line.endsWith("|")) {
                line = line + "  |";
            }
            out.append(line);
            if (i < lines.length - 1) {
                out.append("\n");
            }
        }
        return out.toString();
    }

    static String insertInGroup(FixtureRepo repo, String group) {
        String groupText = "### " + group + "\n| Ticket | Status | Specification | Done on |\n"
            + "| --- | --- | --- | --- |\n"
            + "| [" + repo.ticketId + "](tickets/" + repo.ticketId + ".md) | in-progress | "
            + repo.title + " |  |\n\n";
        return repo.basePlan.replace("### Agents\n", groupText + "### Agents\n");
    }

    static String insertInWrongOrder(FixtureRepo repo) {
        String firstAgent = "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |\n";
        String activeRow = "| [" + repo.ticketId + "](tickets/" + repo.ticketId + ".md)"
            + " | in-progress | " + repo.title + " |  |\n";
        return repo.basePlan.replace(firstAgent, activeRow + firstAgent);
    }

    static int testActiveLedgerDenials(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false)) {
            String valid = repo.transition("to-do", "in-progress", "");
            failures += checkPlanDenials(repo, java, classes, "active-ledger-denials",
                new PlanDenial("another ticket",
                    valid.replace(
                        "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |",
                        "| [Agent-T1](tickets/Agent-T1.md) | failed | Existing fixture |  |")
                        .replace(repo.row("to-do", ""), repo.row("in-progress", ""))),
                new PlanDenial("another active-row cell",
                    valid.replace(repo.title, "Changed title")),
                new PlanDenial("Done on edit",
                    valid.replace(repo.row("in-progress", ""),
                        repo.row("in-progress", "2026-11-23"))),
                new PlanDenial("nonempty Done on checkpoint",
                    repo.basePlan.replace(repo.row("to-do", ""),
                        repo.row("in-progress", "2026-11-23"))),
                new PlanDenial("duplicate active rows",
                    valid + repo.row("in-progress", "") + "\n"),
                new PlanDenial("unrelated whitespace",
                    valid.replace("### Agents", "### Agents ")),
                new PlanDenial("missing active identity",
                    repo.basePlan.replace(repo.row("to-do", ""), "")),
                new PlanDenial("wrong target status",
                    repo.basePlan.replace(repo.row("to-do", ""), repo.row("failed", "")))
            );
            failures += checkPlan(repo, java, classes,
                "active-ledger-denials single exact active transition control",
                valid, 0, "exact active-ticket lifecycle transition");
            try (FixtureRepo doneRepo = new FixtureRepo(root, false)) {
                doneRepo.writePlan(doneRepo.planWithStatus("done"));
                doneRepo.git("add", ACTIVE_LEDGER);
                doneRepo.git("commit", "-q", "-m", "completed fixture row");
                doneRepo.writePlan(doneRepo.transition("done", "in-progress", ""));
                failures += check(doneRepo, java, classes,
                    "active-ledger-denials unsupported prior status",
                    doneRepo.activeArgs(), 1, true, "not an allowed lifecycle operation");
            }
            System.out.println("PASS: active-ledger-denials");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: active-ledger-denials: " + exception.getMessage());
            failures++;
        }
        return failures;
    }

    static int checkPlanReject(
        FixtureRepo repo, Path java, Path classes, String label, String plan
    ) throws Exception {
        return checkPlanReject(repo, java, classes, label, plan, 1, null);
    }

    static int checkPlanReject(
        FixtureRepo repo, Path java, Path classes, String label, String plan,
        int expectedExit, String expectedMessage
    ) throws Exception {
        repo.reset();
        repo.writePlan(plan);
        return check(repo, java, classes, "active-ledger-denials " + label,
            repo.activeArgs(), expectedExit, true, expectedMessage);
    }

    static int testActiveTreeDenials(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false)) {
            failures += checkPlanReject(repo, java, classes, "valid edit positive control",
                repo.transition("to-do", "in-progress", ""), 0,
                "exact active-ticket lifecycle transition");

            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            repo.git("add", ACTIVE_LEDGER);
            failures += check(repo, java, classes, "active-tree-denials staged ledger",
                repo.activeArgs(), 1, false, "rejects staged");

            repo.reset();
            String staged = repo.transition("to-do", "in-progress", "");
            repo.writePlan(staged);
            repo.git("add", ACTIVE_LEDGER);
            repo.writePlan(staged.replace("### Agents", "### Agents "));
            failures += check(repo, java, classes, "active-tree-denials partially staged ledger",
                repo.activeArgs(), 1, false, "rejects staged");

            repo.reset();
            repo.write("other-staged.txt", "staged\n");
            repo.git("add", "other-staged.txt");
            failures += check(repo, java, classes, "active-tree-denials other staged path",
                repo.activeArgs(), 1, false, "rejects staged");

            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            repo.write("other-staged.txt", "staged with active edit\n");
            repo.git("add", "other-staged.txt");
            failures += check(repo, java, classes,
                "active-tree-denials other staged path alongside active edit",
                repo.activeArgs(), 1, false, "rejects staged");

            repo.reset();
            repo.write("harness/other.md", "tracked dirty\n");
            failures += check(repo, java, classes, "active-tree-denials another tracked path",
                repo.activeArgs(), 1, false, "unrelated dirty paths");

            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            repo.write("harness/other.md", "tracked dirty alongside active edit\n");
            failures += check(repo, java, classes,
                "active-tree-denials tracked path alongside active edit",
                repo.activeArgs(), 1, false, "unrelated dirty paths");

            repo.reset();
            repo.write("untracked.txt", "untracked\n");
            failures += check(repo, java, classes, "active-tree-denials untracked path",
                repo.activeArgs(), 1, false, "unrelated dirty paths");

            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            repo.write("untracked.txt", "untracked\n");
            failures += check(repo, java, classes,
                "active-tree-denials untracked alongside valid ledger edit",
                repo.activeArgs(), 1, false, "unrelated dirty paths");

            repo.reset();
            repo.write("harness/roles/orchestrator.md", "protected-shaped dirty\n");
            failures += check(repo, java, classes,
                "active-tree-denials protected-path-shaped dirty file",
                repo.activeArgs(), 1, false, "unrelated dirty paths");

            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            repo.write("ignored.local", "ignored\n");
            failures += check(repo, java, classes, "active-tree-denials retains ignored-file behavior",
                repo.activeArgs(), 0, true, "exact active-ticket lifecycle transition");
            System.out.println("PASS: active-tree-denials");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: active-tree-denials: " + exception.getMessage());
            failures++;
        }
        return failures;
    }

    static int testActiveContextAndToolchain(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false)) {
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            failures += check(repo, java, classes, "active-context correctly supplied",
                repo.activeArgs(), 0, true, "exact active-ticket lifecycle transition");
            failures += check(repo, java, classes, "active-context missing ticket",
                new String[] { ACTIVE_OPTION, BRANCH_OPTION, repo.ticketId }, 2, false, "usage:");
            failures += check(repo, java, classes, "active-context missing branch",
                new String[] { ACTIVE_OPTION, repo.ticketId, BRANCH_OPTION }, 2, false, "usage:");
            failures += check(repo, java, classes, "active-context malformed ticket",
                new String[] { ACTIVE_OPTION, "../Agent-T44", BRANCH_OPTION, repo.ticketId },
                2, false, "usage:");
            failures += check(repo, java, classes, "active-context mismatched branch",
                new String[] { ACTIVE_OPTION, repo.ticketId, BRANCH_OPTION, "Agent-T45" },
                2, false, "usage:");
            failures += check(repo, java, classes, "active-context ambiguous duplicate input",
                new String[] { ACTIVE_OPTION, repo.ticketId, BRANCH_OPTION, repo.ticketId,
                    ACTIVE_OPTION, repo.ticketId },
                2, false, "usage:");
            failures += check(repo, java, classes, "active-context wrong branch",
                new String[] { ACTIVE_OPTION, repo.ticketId, BRANCH_OPTION, repo.ticketId },
                1, false, "expected " + repo.ticketId, "other-branch");

            repo.restoreBranch(repo.ticketId);
            repo.reset();
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            repo.removeTool("node");
            failures += check(repo, java, classes, "active-context unavailable node",
                repo.activeArgs(), 1, false, "node not found on PATH");
            repo.reset();
            repo.restoreTools();
            repo.removeTool("npm");
            failures += check(repo, java, classes, "active-context unavailable npm",
                repo.activeArgs(), 1, false, "npm not found on PATH");
            repo.reset();
            repo.restoreTools();
            repo.removeGradleWrapper();
            failures += check(repo, java, classes, "active-context unavailable Gradle wrapper",
                repo.activeArgs(), 1, false, "Gradle wrapper is missing");
            repo.reset();
            repo.restoreTools();
            System.out.println("PASS: active-context-and-toolchain");
        } catch (RuntimeException exception) {
            System.err.println("FAIL: active-context-and-toolchain: " + exception.getMessage());
            failures++;
        }
        return failures;
    }

    static int testDispatchGuidance(Path root, Path java, Path classes) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false)) {
            repo.writePlan(repo.transition("to-do", "in-progress", ""));
            String[] documentedInvocation = {
                "--active-ticket", repo.ticketId, "--expected-branch", repo.ticketId
            };
            failures += check(repo, java, classes,
                "dispatch-guidance documented active invocation",
                documentedInvocation, 0, true,
                "exact active-ticket lifecycle transition");

            String coreGuidance = Files.readString(
                Path.of("harness/roles/orchestrator.md"), StandardCharsets.UTF_8
            );
            List<String> coreRequired = List.of(
                "java harness/gates/preflight.java <expected-branch>",
                "java harness/gates/preflight.java --active-ticket <ticket-id>"
                    + " --expected-branch <ticket-id>",
                "initial preflights, branch creation or switching, new runs, and continuations",
                "after the Orchestrator has independently attributed pending state",
                "does not prove authorship",
                "unattributed or ambiguous state",
                "Ticket-assigned gate extensions"
            );
            for (String phrase : coreRequired) {
                if (!coreGuidance.contains(phrase)) {
                    System.err.println("FAIL: dispatch-guidance missing: " + phrase);
                    failures++;
                }
            }
            String gateExceptionsGuidance = Files.readString(
                Path.of("harness/roles/procedures/orchestrator/gate-exceptions.md"),
                StandardCharsets.UTF_8
            );
            List<String> gateExceptionsRequired = List.of(
                "defer its full probe until the authorized extension",
                "normal handoff-completeness and pass-only scope checks"
            );
            for (String phrase : gateExceptionsRequired) {
                if (!gateExceptionsGuidance.contains(phrase)) {
                    System.err.println("FAIL: dispatch-guidance missing: " + phrase);
                    failures++;
                }
            }
            String blockingChildGuidance = Files.readString(
                Path.of("harness/roles/procedures/orchestrator/blocking-child.md"),
                StandardCharsets.UTF_8
            );
            List<String> blockingChildRequired = List.of(
                "Start the child from the resulting parent ticket-branch HEAD",
                "Resume the parent only after the child merge succeeds"
            );
            for (String phrase : blockingChildRequired) {
                if (!blockingChildGuidance.contains(phrase)) {
                    System.err.println("FAIL: dispatch-guidance missing: " + phrase);
                    failures++;
                }
            }
            if (failures == 0) {
                System.out.println("PASS: dispatch-guidance");
            }
        } catch (IOException | RuntimeException exception) {
            System.err.println("FAIL: dispatch-guidance: " + exception.getMessage());
            failures++;
        }
        return failures;
    }

    static int check(
        FixtureRepo repo, Path java, Path classes, String label, String[] arguments,
        int expectedExit, boolean verifyLedgerAndIndex, String expectedMessage
    ) throws Exception {
        return check(repo, java, classes, label, arguments, expectedExit,
            verifyLedgerAndIndex, expectedMessage, null);
    }

    static int check(
        FixtureRepo repo, Path java, Path classes, String label, String[] arguments,
        int expectedExit, boolean verifyLedgerAndIndex, String expectedMessage,
        String branchToUse
    ) throws Exception {
        byte[] ledgerBefore = Files.readAllBytes(repo.path.resolve(ACTIVE_LEDGER));
        byte[] indexBefore = Files.readAllBytes(repo.path.resolve(".git/index"));
        String[] command = new String[arguments.length + 4];
        command[0] = java.toString();
        command[1] = "-cp";
        command[2] = classes.toString();
        command[3] = "Preflight";
        for (int i = 0; i < arguments.length; i++) {
            command[i + 4] = arguments[i];
        }
        ProcessResult result = repo.runGate(command, branchToUse);
        boolean passed = result.exitCode() == expectedExit
            && (expectedMessage == null || result.output().contains(expectedMessage));
        if (verifyLedgerAndIndex) {
            passed &= Arrays.equals(
                    ledgerBefore, Files.readAllBytes(repo.path.resolve(ACTIVE_LEDGER)))
                && Arrays.equals(indexBefore,
                    Files.readAllBytes(repo.path.resolve(".git/index")));
        }
        if (!passed) {
            System.err.printf("FAIL: %s (expected exit %d, got %d)%n%s%n",
                label, expectedExit, result.exitCode(), result.output());
            return 1;
        }
        return 0;
    }

    static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (var files = Files.walk(path)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        }
    }

    static final class FixtureRepo implements AutoCloseable {
        static final String COMPLIANCE_FINDINGS =
            "findings: 2 ticketed (Dev-T20, Agent-T62), "
                + "2 duplicate (Dev-T18, Dev-T19)";
        final Path path;
        final Path bin;
        final String ticketId = "Agent-T62";
        final String title = "Active ledger regression fixture";
        final String basePlan;
        final Path gitExecutable;
        final String initialCommit;

        FixtureRepo(Path root, boolean missingRow) throws Exception {
            this(root, missingRow, false);
        }

        FixtureRepo(Path root, boolean missingRow, boolean complianceMention) throws Exception {
            path = Files.createDirectory(root.resolve("repo-" + System.nanoTime()));
            bin = Files.createDirectory(path.resolve("fixture-bin"));
            gitExecutable = Path.of("/usr/bin/git");
            installTool("git");
            restoreTools();
            String activeRow = row("to-do", "");
            String fixturePlan = plan(missingRow ? "" : activeRow);
            if (complianceMention) {
                fixturePlan = fixturePlan.replace("\n### Bugs\n",
                    "\n### Compliance findings\n"
                        + "| Check | Cadence | Last run | Result | Run | Description |\n"
                        + "| --- | --- | --- | --- | --- | --- |\n"
                        + "| [Compliance-05](checks/Compliance-05.md) | Quarterly | "
                        + "2026-12-02T02:55:41+0100 | " + COMPLIANCE_FINDINGS
                        + " | Compliance-05-20261202-0255 | Documentation health |\n"
                        + "\n### Bugs\n");
            }
            basePlan = fixturePlan;
            write(ACTIVE_LEDGER, basePlan);
            write("harness/tickets/" + ticketId + ".md",
                "# " + ticketId + ". " + title + "\n\nFixture authority.\n");
            write("harness/other.md", "baseline\n");
            write("harness/roles/orchestrator.md", "baseline protected-shaped path\n");
            write(".gitignore", "ignored.local\nfixture-bin/\n");
            write("backend/build.gradle", "plugins {}\n");
            write("backend/gradlew", "fixture wrapper\n");
            executable(path.resolve("backend/gradlew"));
            write("frontend/package.json", "{}\n");
            git("init", "-q");
            git("config", "user.name", "Preflight Fixture");
            git("config", "user.email", "preflight-fixture@example.invalid");
            git("branch", "-M", ticketId);
            git("add", ".");
            git("commit", "-q", "-m", "fixture baseline");
            initialCommit = capture("git", "-C", path.toString(), "rev-parse", "HEAD").trim();
        }

        String[] activeArgs() {
            return new String[] {
                ACTIVE_OPTION, ticketId, BRANCH_OPTION, ticketId
            };
        }

        String row(String status, String doneOn) {
            return "| [" + ticketId + "](tickets/" + ticketId + ".md) | " + status
                + " | " + title + " | " + doneOn + " |";
        }

        String transition(String prior, String target, String doneOn) {
            return planWithStatus(prior).replace(row(prior, ""), row(target, doneOn));
        }

        String planWithStatus(String status) {
            return basePlan.replace(row("to-do", ""), row(status, ""));
        }

        String plan(String activeRow) {
            return "# Plan fixture\n\n### Agents\n"
                + "| Ticket | Status | Specification | Done on |\n"
                + "| --- | --- | --- | --- |\n"
                + "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |\n"
                + (activeRow.isEmpty() ? "" : activeRow + "\n")
                + "\n### Bugs\n"
                + "| Ticket | Status | Specification | Done on |\n"
                + "| --- | --- | --- | --- |\n"
                + "| [Bug-T1](tickets/Bug-T1.md) | to-do | Bug fixture |  |\n";
        }

        String withInsertedRow(String original) {
            String insert = row("in-progress", "") + "\n";
            return original.replace(
                "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |\n",
                "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |\n" + insert
            );
        }

        void writePlan(String content) throws IOException {
            write(ACTIVE_LEDGER, content);
        }

        void write(String relative, String content) throws IOException {
            Path target = path.resolve(relative);
            Files.createDirectories(target.getParent());
            Files.writeString(target, content, StandardCharsets.UTF_8);
        }

        void reset() throws Exception {
            git("reset", "--hard", "HEAD");
            git("clean", "-fd");
            restoreTools();
        }

        void resetInitial() throws Exception {
            git("reset", "--hard", initialCommit);
            git("clean", "-fd");
            restoreTools();
        }

        ProcessResult runGate(String[] command, String branchToUse) throws Exception {
            ProcessBuilder builder = new ProcessBuilder(command)
                .directory(path.toFile())
                .redirectErrorStream(true);
            builder.environment().put("PATH", bin.toString());
            if (branchToUse != null) {
                git("branch", "-M", branchToUse);
            }
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
            return new ProcessResult(process.waitFor(), output);
        }

        void git(String... args) throws Exception {
            List<String> command = new ArrayList<>();
            command.add(gitExecutable.toString());
            command.addAll(List.of(args));
            ProcessBuilder builder = new ProcessBuilder(command)
                .directory(path.toFile())
                .redirectErrorStream(true);
            builder.environment().put("PATH", bin.toString());
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
            int status = process.waitFor();
            if (status != 0) {
                throw new IllegalStateException(
                    "git " + String.join(" ", args) + " failed: " + output
                );
            }
        }

        void installTool(String tool) throws IOException {
            Path target = bin.resolve(tool);
            Files.deleteIfExists(target);
            try {
                Files.createSymbolicLink(target, gitExecutable);
            } catch (UnsupportedOperationException | IOException exception) {
                Files.copy(gitExecutable, target);
            }
        }

        void restoreTools() throws IOException {
            installTool("git");
            for (String tool : List.of("node", "npm")) {
                Path target = bin.resolve(tool);
                Files.deleteIfExists(target);
                Files.writeString(target, "fixture tool\n");
            }
        }

        void removeTool(String tool) throws IOException {
            Files.deleteIfExists(bin.resolve(tool));
        }

        void removeGradleWrapper() throws IOException {
            Files.deleteIfExists(path.resolve("backend/gradlew"));
        }

        void restoreBranch(String branch) throws Exception {
            git("branch", "-M", branch);
        }

        void executable(Path file) throws IOException {
            try {
                Files.setPosixFilePermissions(file, Set.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE
                ));
            } catch (UnsupportedOperationException ignored) {
                file.toFile().setExecutable(true);
            }
        }

        @Override
        public void close() throws IOException {
            deleteTree(path);
        }
    }
}
