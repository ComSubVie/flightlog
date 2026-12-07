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

class Preflight {
    private static final Pattern TICKET_ID = Pattern.compile(
        "(Agent|Feature|Bug|Dev|Optimization)-T([1-9][0-9]*)"
    );
    private static final Pattern TICKET_ROW = Pattern.compile(
        "^\\[(Agent|Feature|Bug|Dev|Optimization)-T([1-9][0-9]*)\\]"
            + "\\(tickets/\\1-T\\2\\.md\\)$"
    );
    private static final String ACTIVE_LEDGER = "harness/plan.md";
    private static final String ACTIVE_OPTION = "--active-ticket";
    private static final String BRANCH_OPTION = "--expected-branch";

    record Invocation(String expectedBranch, String activeTicket) {
        boolean active() {
            return activeTicket() != null;
        }
    }

    record SourceLine(int index, int start, int end, int nextStart, String text) { }
    record PlanRow(SourceLine line, String group, List<String> cells) { }
    record GroupTable(String name, int start, int end, List<SourceLine> lines) { }
    record ProcessResult(int exitCode, String output) { }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--self-test")) {
            runSelfTests();
            return;
        }
        Invocation invocation = parseInvocation(args);
        if (invocation == null) {
            System.err.println(
                "usage: preflight <expected-branch>\n"
                    + "   or: preflight --active-ticket <ticket-id>"
                    + " --expected-branch <ticket-branch>"
            );
            System.exit(2);
        }
        runPreflight(invocation);
    }

    static Invocation parseInvocation(String[] args) {
        if (args.length == 1 && !args[0].isBlank() && !args[0].startsWith("--")) {
            return new Invocation(args[0], null);
        }
        if (args.length != 4
            || !ACTIVE_OPTION.equals(args[0])
            || !BRANCH_OPTION.equals(args[2])
            || !validTicketId(args[1])
            || !args[1].equals(args[3])) {
            return null;
        }
        return new Invocation(args[3], args[1]);
    }

    static boolean validTicketId(String ticketId) {
        return ticketId != null && TICKET_ID.matcher(ticketId).matches();
    }

    static void runPreflight(Invocation invocation) throws Exception {
        String branch = capture("git", "rev-parse", "--abbrev-ref", "HEAD").trim();
        if (!branch.equals(invocation.expectedBranch())) {
            fail("on branch " + branch + ", expected " + invocation.expectedBranch());
        }
        if (!invocation.active()) {
            if (!capture("git", "status", "--porcelain").isBlank()) {
                fail("working tree is not clean");
            }
            checkToolchain();
            System.out.println(
                "OK: preflight clean; backend and frontend toolchains available"
            );
            return;
        }
        if (!branch.equals(invocation.activeTicket())) {
            fail("active ticket and expected branch must match exactly");
        }

        checkToolchain();

        String ticketTitle = authoritativeTitle(invocation.activeTicket());
        String status = capture("git", "status", "--porcelain=v1", "-z",
            "--untracked-files=normal");
        boolean clean = status.isEmpty();
        if (!clean && !onlyUnstagedLedgerChange(status)) {
            fail("active preflight rejects staged, untracked, or unrelated dirty paths");
        }

        Path ledger = Path.of(ACTIVE_LEDGER);
        if (!Files.isRegularFile(ledger, LinkOption.NOFOLLOW_LINKS)) {
            fail("harness/plan.md is missing or is not a regular file");
        }
        String headLedger = capture("git", "show", "HEAD:" + ACTIVE_LEDGER);
        String worktreeLedger = Files.readString(ledger, StandardCharsets.UTF_8);
        List<PlanRow> baseRows = rowsForTicket(headLedger, invocation.activeTicket());
        List<PlanRow> currentRows = rowsForTicket(worktreeLedger, invocation.activeTicket());

        if (clean) {
            if (baseRows.size() != 1
                || !validIdentityRow(baseRows.getFirst(), invocation.activeTicket(), ticketTitle)
                || !"in-progress".equals(baseRows.getFirst().cells().get(1))
                || !baseRows.getFirst().cells().get(3).isEmpty()) {
                fail("clean active checkpoint requires one matching in-progress row"
                    + " with an empty Done on cell");
            }
            System.out.println(
                "OK: preflight active dispatch; clean in-progress checkpoint"
                    + " and toolchains available"
            );
            return;
        }

        if (baseRows.isEmpty()) {
            if (currentRows.size() != 1
                || !validIdentityRow(currentRows.getFirst(), invocation.activeTicket(), ticketTitle)
                || !"in-progress".equals(currentRows.getFirst().cells().get(1))
                || !currentRows.getFirst().cells().get(3).isEmpty()) {
                fail("active missing-row edit is not the exact authorized insertion");
            }
            String expected = expectedMissingRowInsertion(
                headLedger, invocation.activeTicket(), ticketTitle
            );
            if (expected == null || !expected.equals(worktreeLedger)) {
                fail("active ledger differs from the exact ordered missing-row insertion");
            }
            System.out.println(
                "OK: preflight active dispatch; exact missing-row insertion"
                    + " and toolchains available"
            );
            return;
        }

        if (baseRows.size() != 1 || currentRows.size() != 1
            || !validIdentityRow(baseRows.getFirst(), invocation.activeTicket(), ticketTitle)
            || !validIdentityRow(currentRows.getFirst(), invocation.activeTicket(), ticketTitle)) {
            fail("active ledger identity is missing, duplicated, or ambiguous");
        }
        String previousStatus = baseRows.getFirst().cells().get(1);
        String currentStatus = currentRows.getFirst().cells().get(1);
        if (!Set.of("to-do", "failed", "awaiting-human").contains(previousStatus)
            || !"in-progress".equals(currentStatus)
            || !currentRows.getFirst().cells().get(3).isEmpty()) {
            fail("active ledger transition is not an allowed lifecycle operation");
        }
        String expected = replaceLine(
            headLedger,
            baseRows.getFirst().line(),
            replaceCell(baseRows.getFirst().line().text(), 1, "in-progress")
        );
        if (!expected.equals(worktreeLedger)) {
            fail("active ledger contains changes beyond the exact lifecycle transition");
        }
        System.out.println(
            "OK: preflight active dispatch; exact active-ticket lifecycle transition"
                + " and toolchains available"
        );
    }

    static void checkToolchain() throws Exception {
        int javaVersion = Runtime.version().feature();
        if (javaVersion != 25) {
            fail("Java 25 required, found Java " + javaVersion);
        }
        if (!Files.isRegularFile(Path.of("backend", "build.gradle"))) {
            fail("backend/build.gradle not found");
        }
        if (!Files.isRegularFile(Path.of("frontend", "package.json"))) {
            fail("frontend/package.json not found");
        }
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        Path gradleWrapper = Path.of("backend", windows ? "gradlew.bat" : "gradlew");
        if (!Files.isRegularFile(gradleWrapper)
            || (!windows && !Files.isExecutable(gradleWrapper))) {
            fail("backend Gradle wrapper is missing or not executable");
        }
        if (!onPath("node")) {
            fail("node not found on PATH");
        }
        if (!onPath("npm")) {
            fail("npm not found on PATH");
        }
    }

    static boolean onlyUnstagedLedgerChange(String status) {
        String[] entries = status.split("\u0000", -1);
        boolean sawLedger = false;
        for (String entry : entries) {
            if (entry.isEmpty()) {
                continue;
            }
            if (entry.length() < 4
                || !" M".equals(entry.substring(0, 2))
                || !ACTIVE_LEDGER.equals(entry.substring(3))) {
                return false;
            }
            sawLedger = true;
        }
        return sawLedger;
    }

    static String authoritativeTitle(String ticketId) {
        Path ticket = Path.of("harness", "tickets", ticketId + ".md");
        if (!Files.isRegularFile(ticket, LinkOption.NOFOLLOW_LINKS)) {
            fail("authoritative active ticket specification is missing");
        }
        try {
            String firstLine = Files.readAllLines(ticket, StandardCharsets.UTF_8)
                .stream().findFirst().orElse("");
            Matcher heading = Pattern.compile(
                "^#\\s+" + Pattern.quote(ticketId) + "\\.\\s+(.+?)\\s*$"
            ).matcher(firstLine);
            if (!heading.matches() || heading.group(1).isBlank()) {
                fail("active ticket title cannot be resolved from its specification");
            }
            return heading.group(1);
        } catch (IOException exception) {
            fail("cannot read authoritative active ticket specification");
            return "";
        }
    }

    static List<PlanRow> rowsForTicket(String ledger, String ticketId) {
        List<PlanRow> matches = new ArrayList<>();
        String currentGroup = "";
        for (SourceLine line : sourceLines(ledger)) {
            String heading = line.text().stripTrailing();
            if (heading.startsWith("### ")) {
                currentGroup = heading.substring(4);
                continue;
            }
            if (!line.text().startsWith("|")) {
                continue;
            }
            List<String> cells = tableCells(line.text());
            if (!cells.isEmpty() && cells.getFirst().startsWith("[" + ticketId + "]")) {
                matches.add(new PlanRow(line, currentGroup, cells));
            }
        }
        return matches;
    }

    static boolean validIdentityRow(PlanRow row, String ticketId, String title) {
        return groupFor(ticketId).equals(row.group())
            && row.cells().size() == 4
            && row.cells().get(0).equals(
                "[" + ticketId + "](tickets/" + ticketId + ".md)"
            )
            && row.cells().get(2).equals(title);
    }

    static String groupFor(String ticketId) {
        String prefix = ticketId.substring(0, ticketId.indexOf("-T"));
        return switch (prefix) {
            case "Bug" -> "Bugs";
            case "Dev" -> "Development";
            case "Feature" -> "Features";
            case "Optimization" -> "Optimizations";
            case "Agent" -> "Agents";
            default -> "";
        };
    }

    static List<String> tableCells(String line) {
        String[] pieces = line.split("\\|", -1);
        if (pieces.length < 3 || !pieces[0].isBlank()
            || !pieces[pieces.length - 1].isBlank()) {
            return List.of();
        }
        List<String> cells = new ArrayList<>();
        for (int i = 1; i < pieces.length - 1; i++) {
            cells.add(pieces[i].trim());
        }
        return cells;
    }

    static String replaceCell(String line, int cellIndex, String value) {
        int left = -1;
        int right = -1;
        int currentCell = -1;
        for (int index = 0; index < line.length(); index++) {
            if (line.charAt(index) == '|') {
                if (left >= 0) {
                    currentCell++;
                    if (currentCell == cellIndex) {
                        right = index;
                        break;
                    }
                }
                left = index;
            }
        }
        if (left < 0 || right < 0) {
            throw new IllegalArgumentException("cannot locate Markdown table cell");
        }
        String field = line.substring(left + 1, right);
        int start = 0;
        while (start < field.length() && Character.isWhitespace(field.charAt(start))) {
            start++;
        }
        int end = field.length();
        while (end > start && Character.isWhitespace(field.charAt(end - 1))) {
            end--;
        }
        return line.substring(0, left + 1) + field.substring(0, start) + value
            + field.substring(end) + line.substring(right);
    }

    static String replaceLine(String text, SourceLine line, String replacement) {
        return text.substring(0, line.start()) + replacement + text.substring(line.end());
    }

    static String expectedMissingRowInsertion(String ledger, String ticketId, String title) {
        String groupName = groupFor(ticketId);
        GroupTable group = findGroup(ledger, groupName);
        if (group == null) {
            return null;
        }
        Matcher active = TICKET_ID.matcher(ticketId);
        if (!active.matches()) {
            return null;
        }
        String prefix = active.group(1);
        long activeNumber = Long.parseLong(active.group(2));
        List<PlanRow> tableRows = new ArrayList<>();
        boolean foundSeparator = false;
        for (SourceLine line : group.lines()) {
            if (!line.text().startsWith("|")) {
                continue;
            }
            List<String> cells = tableCells(line.text());
            if (!foundSeparator) {
                if (line.text().contains("---")) {
                    foundSeparator = true;
                }
                continue;
            }
            if (cells.size() < 1) {
                continue;
            }
            if (cells.getFirst().contains(prefix + "-T")) {
                Matcher rowMatcher = TICKET_ROW.matcher(cells.getFirst());
                if (!rowMatcher.matches() || !prefix.equals(rowMatcher.group(1))) {
                    return null;
                }
                tableRows.add(new PlanRow(line, groupName, cells));
            }
        }
        if (!foundSeparator) {
            return null;
        }
        long previous = 0;
        for (PlanRow row : tableRows) {
            Matcher rowId = TICKET_ROW.matcher(row.cells().getFirst());
            if (!rowId.matches()) {
                return null;
            }
            long number = Long.parseLong(rowId.group(2));
            if (number <= previous) {
                return null;
            }
            previous = number;
        }
        SourceLine insertionBefore = null;
        for (PlanRow row : tableRows) {
            Matcher rowId = TICKET_ROW.matcher(row.cells().getFirst());
            rowId.matches();
            if (Long.parseLong(rowId.group(2)) > activeNumber) {
                insertionBefore = row.line();
                break;
            }
        }

        String newline = ledger.contains("\r\n") ? "\r\n" : "\n";
        String rowText = "| [" + ticketId + "](tickets/" + ticketId + ".md)"
            + " | in-progress | " + title + " |  |";
        int insertionOffset;
        String insertion;
        if (insertionBefore != null) {
            insertionOffset = insertionBefore.start();
            insertion = rowText + newline;
        } else if (!tableRows.isEmpty()) {
            SourceLine last = tableRows.getLast().line();
            insertionOffset = last.nextStart();
            insertion = rowText + newline;
            if (insertionOffset == last.end()) {
                insertion = newline + rowText;
            }
        } else {
            SourceLine separator = group.lines().stream()
                .filter(line -> line.text().startsWith("|") && line.text().contains("---"))
                .findFirst().orElse(null);
            if (separator == null) {
                return null;
            }
            insertionOffset = separator.nextStart();
            insertion = rowText + newline;
            if (insertionOffset == separator.end()) {
                insertion = newline + rowText;
            }
        }
        return ledger.substring(0, insertionOffset) + insertion
            + ledger.substring(insertionOffset);
    }

    static GroupTable findGroup(String ledger, String target) {
        if (target.isEmpty()) {
            return null;
        }
        List<SourceLine> lines = sourceLines(ledger);
        SourceLine heading = null;
        for (SourceLine line : lines) {
            if (line.text().stripTrailing().equals("### " + target)) {
                if (heading != null) {
                    return null;
                }
                heading = line;
            }
        }
        if (heading == null) {
            return null;
        }
        int groupStart = heading.start();
        int groupEnd = ledger.length();
        for (SourceLine line : lines) {
            if (line.start() > groupStart && line.text().stripTrailing().startsWith("### ")) {
                groupEnd = line.start();
                break;
            }
        }
        List<SourceLine> groupLines = new ArrayList<>();
        for (SourceLine line : lines) {
            if (line.start() >= groupStart && line.start() < groupEnd) {
                groupLines.add(line);
            }
        }
        return new GroupTable(target, groupStart, groupEnd, groupLines);
    }

    static List<SourceLine> sourceLines(String text) {
        List<SourceLine> lines = new ArrayList<>();
        int start = 0;
        int lineNumber = 0;
        while (start < text.length()) {
            int newline = text.indexOf('\n', start);
            int end = newline < 0 ? text.length() : newline;
            int nextStart = newline < 0 ? end : newline + 1;
            lines.add(new SourceLine(lineNumber++, start, end, nextStart,
                text.substring(start, end)));
            start = nextStart;
        }
        if (text.isEmpty() || text.endsWith("\n")) {
            lines.add(new SourceLine(lineNumber, text.length(), text.length(),
                text.length(), ""));
        }
        return lines;
    }

    static void fail(String reason) {
        System.err.println("FAIL: " + reason);
        System.exit(1);
    }

    static String capture(String... command) throws Exception {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            fail("command failed: " + String.join(" ", command));
        }
        return output;
    }

    static boolean onPath(String tool) {
        String path = System.getenv("PATH");
        if (path == null || path.isBlank()) {
            return false;
        }
        String[] extensions = System.getProperty("os.name").toLowerCase().contains("win")
            ? new String[] { ".cmd", ".bat", ".exe", "" }
            : new String[] { "" };
        for (String directory : path.split(Pattern.quote(File.pathSeparator))) {
            for (String extension : extensions) {
                if (Files.isRegularFile(Path.of(directory, tool + extension))) {
                    return true;
                }
            }
        }
        return false;
    }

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
            Path baselineClasses = Files.createDirectory(fixtureRoot.resolve("baseline-classes"));
            Path baselineSource = fixtureRoot.resolve("baseline-preflight.java");
            String baseline = capture("git", "show",
                "fc175e208ee42c46f4035324b34958effbf6b1bb:harness/gates/preflight.java");
            // Keep the historical identity regression while using the current Java requirement.
            baseline = baseline.replace("javaVersion != 23", "javaVersion != 25");
            Files.writeString(baselineSource, baseline, StandardCharsets.UTF_8);
            if (ToolProvider.getSystemJavaCompiler().run(
                null, null, null, "-d", baselineClasses.toString(), baselineSource.toString()
            ) != 0) {
                throw new IllegalStateException("could not compile pre-change preflight command");
            }
            Path javaExe = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").toLowerCase().contains("win")
                    ? "java.exe" : "java");
            int failures = 0;
            failures += testComplianceMentionTransition(
                fixtureRoot, javaExe, classes, baselineClasses
            );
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

    static int testComplianceMentionTransition(
        Path root, Path java, Path classes, Path baselineClasses
    ) throws Exception {
        int failures = 0;
        try (FixtureRepo mentioned = new FixtureRepo(root, false, true)) {
            mentioned.writePlan(mentioned.transition("to-do", "in-progress", ""));
            failures += check(mentioned, java, baselineClasses,
                "compliance-05-mention-transition pre-change gate reproduces defect",
                mentioned.activeArgs(), 1, true,
                "active ledger identity is missing, duplicated, or ambiguous");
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
        failures += identityDenial(root, java, classes, "duplicate matching-group checkpoint",
            repo -> withDuplicateIdentity(repo), "checkpoint");
        failures += identityDenial(root, java, classes, "duplicate matching-group transition",
            repo -> withDuplicateIdentity(repo), "transition");
        failures += identityDenial(root, java, classes, "cross-group duplicate checkpoint",
            repo -> insertAfterBugRow(repo, repo.row("to-do", "")), "checkpoint");
        failures += identityDenial(root, java, classes, "cross-group duplicate transition",
            repo -> insertAfterBugRow(repo, repo.row("to-do", "")), "transition");
        failures += identityDenial(root, java, classes, "sole wrong-group checkpoint",
            repo -> soleWrongGroup(repo), "checkpoint");
        failures += identityDenial(root, java, classes, "sole wrong-group transition",
            repo -> soleWrongGroup(repo), "transition");
        if (failures == 0) {
            System.out.println("PASS: identity-duplicate-and-group-denials");
        }
        return failures;
    }

    interface FixturePlan {
        String apply(FixtureRepo repo);
    }

    static int identityDenial(
        Path root, Path java, Path classes, String label, FixturePlan plan, String mode
    ) throws Exception {
        int failures = 0;
        try (FixtureRepo repo = new FixtureRepo(root, false, true)) {
            String baseline = plan.apply(repo);
            if ("checkpoint".equals(mode)) {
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
            System.err.println("FAIL: identity-duplicate-and-group-denials " + label + ": "
                + exception.getMessage());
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

            repo.resetInitial();
            failures += transitionReject(repo, java, classes, "wrong target",
                repo.basePlan.replace(repo.row("to-do", ""), repo.row("failed", "")));
            failures += transitionReject(repo, java, classes, "nonempty date",
                repo.transition("to-do", "in-progress", "2026-11-23"));
            failures += transitionReject(repo, java, classes, "active title edit",
                repo.transition("to-do", "in-progress", "").replace(
                    repo.title, "Changed active title"));
            failures += transitionReject(repo, java, classes, "active link edit",
                repo.transition("to-do", "in-progress", "").replace(
                    "tickets/" + repo.ticketId + ".md", "tickets/Agent-T1.md"));
            failures += transitionReject(repo, java, classes, "another ticket edit",
                repo.transition("to-do", "in-progress", "").replace(
                    "| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |",
                    "| [Agent-T1](tickets/Agent-T1.md) | failed | Existing fixture |  |"));
            failures += transitionReject(repo, java, classes, "unrelated whitespace",
                repo.transition("to-do", "in-progress", "").replace(
                    "### Agents", "### Agents "));
            failures += transitionReject(repo, java, classes, "Compliance findings edit",
                repo.transition("to-do", "in-progress", "").replace(
                    FixtureRepo.COMPLIANCE_FINDINGS,
                    "findings: 3 ticketed (Dev-T20, Agent-T62), "
                        + "2 duplicate (Dev-T18, Dev-T19)"));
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

    static int transitionReject(
        FixtureRepo repo, Path java, Path classes, String label, String plan
    ) throws Exception {
        repo.resetInitial();
        repo.writePlan(plan);
        return check(repo, java, classes,
            "mention-lifecycle-exactness-denials " + label,
            repo.activeArgs(), 1, true, null);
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
            failures += checkPlanReject(repo, java, classes, "another ticket",
                valid.replace("| [Agent-T1](tickets/Agent-T1.md) | to-do | Existing fixture |  |",
                    "| [Agent-T1](tickets/Agent-T1.md) | failed | Existing fixture |  |")
                    .replace(repo.row("to-do", ""), repo.row("in-progress", "")));
            failures += checkPlanReject(repo, java, classes, "another active-row cell",
                valid.replace(repo.title, "Changed title"));
            failures += checkPlanReject(repo, java, classes, "Done on edit",
                valid.replace(repo.row("in-progress", ""), repo.row("in-progress", "2026-11-23")));
            failures += checkPlanReject(repo, java, classes, "nonempty Done on checkpoint",
                repo.basePlan.replace(repo.row("to-do", ""), repo.row("in-progress", "2026-11-23")));
            failures += checkPlanReject(repo, java, classes, "duplicate active rows",
                valid + repo.row("in-progress", "") + "\n");
            failures += checkPlanReject(repo, java, classes, "unrelated whitespace",
                valid.replace("### Agents", "### Agents "));
            failures += checkPlanReject(repo, java, classes, "missing active identity",
                repo.basePlan.replace(repo.row("to-do", ""), ""));
            try (FixtureRepo doneRepo = new FixtureRepo(root, false)) {
                doneRepo.writePlan(doneRepo.planWithStatus("done"));
                doneRepo.git("add", ACTIVE_LEDGER);
                doneRepo.git("commit", "-q", "-m", "completed fixture row");
                doneRepo.writePlan(doneRepo.transition("done", "in-progress", ""));
                failures += check(doneRepo, java, classes,
                    "active-ledger-denials unsupported prior status",
                    doneRepo.activeArgs(), 1, true, "not an allowed lifecycle operation");
            }
            failures += checkPlanReject(repo, java, classes, "wrong target status",
                repo.basePlan.replace(repo.row("to-do", ""), repo.row("failed", "")));
            failures += checkPlanReject(repo, java, classes, "single exact active transition control",
                valid, 0, "exact active-ticket lifecycle transition");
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

            String guidance = Files.readString(
                Path.of("harness/roles/orchestrator.md"), StandardCharsets.UTF_8
            );
            List<String> required = List.of(
                "java harness/gates/preflight.java <expected-branch>",
                "java harness/gates/preflight.java --active-ticket <ticket-id>"
                    + " --expected-branch <ticket-id>",
                "initial preflights, branch creation or switching, new runs, and continuations",
                "after the Orchestrator has independently attributed pending state",
                "does not prove authorship",
                "unattributed or ambiguous state",
                "Ticket-assigned gate extensions",
                "defer its full probe until the authorized extension",
                "normal handoff-completeness and pass-only scope checks",
                "Start the child from the resulting parent ticket-branch HEAD",
                "Resume the parent only after the child merge succeeds"
            );
            for (String phrase : required) {
                if (!guidance.contains(phrase)) {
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
