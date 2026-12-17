import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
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
    private static final Pattern TOKEN_CELL = Pattern.compile("^(0|[1-9][0-9]*)$");
    static final String ACTIVE_LEDGER = "harness/plan.md";
    static final String ACTIVE_OPTION = "--active-ticket";
    static final String BRANCH_OPTION = "--expected-branch";

    record Invocation(String expectedBranch, String activeTicket) {
        boolean active() {
            return activeTicket() != null;
        }
    }

    record SourceLine(int index, int start, int end, int nextStart, String text) { }
    record PlanRow(SourceLine line, String group, List<String> cells) { }
    record GroupTable(String name, int start, int end, List<SourceLine> lines) { }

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
            && validTicketRowShape(row.cells())
            && row.cells().get(0).equals(
                "[" + ticketId + "](tickets/" + ticketId + ".md)"
            )
            && row.cells().get(2).equals(title);
    }

    static boolean validTicketRowShape(List<String> cells) {
        return cells.size() == 4
            || (cells.size() == 5 && validTokenCell(cells.get(4)));
    }

    static boolean validTokenCell(String cell) {
        return cell.isEmpty() || TOKEN_CELL.matcher(cell).matches();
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
        boolean hasTokensColumn = group.lines().stream()
            .filter(line -> line.text().startsWith("|"))
            .map(line -> tableCells(line.text()))
            .anyMatch(cells -> cells.size() == 5);
        String rowText = "| [" + ticketId + "](tickets/" + ticketId + ".md)"
            + " | in-progress | " + title + " |  |"
            + (hasTokensColumn ? "  |" : "");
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
        Path classes = Files.createTempDirectory("preflight-tests-");
        try {
            int compilation = ToolProvider.getSystemJavaCompiler().run(
                null, null, null, "-d", classes.toString(),
                "harness/gates/preflight.java", "harness/gates/PreflightTest.java"
            );
            if (compilation != 0) {
                throw new IllegalStateException("could not compile preflight.java self-tests");
            }
            Path java = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").toLowerCase().contains("win")
                    ? "java.exe" : "java");
            int status = new ProcessBuilder(java.toString(), "-cp", classes.toString(),
                "PreflightTest").inheritIO().start().waitFor();
            if (status != 0) {
                throw new IllegalStateException("preflight.java self-tests failed with exit " + status);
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
