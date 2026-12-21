import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

class HandoffComplete {
    static final List<String> REQUIRED = List.of(
        "## What was done", "## What was verified", "## What's uncertain"
    );
    static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})(.*)$");
    static final Pattern HEADING = Pattern.compile("^ {0,3}##(?:[ \\t]+(.*))?$");
    static final Pattern LEARNING_NONE =
        Pattern.compile("^LEARNINGS: none\\s+-\\s+\\S.*$");
    static final Pattern LEARNING_CANDIDATES =
        Pattern.compile("^LEARNINGS: candidates(?:\\s+[-—:]\\s*\\S.*)?$");
    static final Pattern LEARNINGS_LOADED_PREFIX =
        Pattern.compile("^LEARNINGS LOADED:\\s*(.*)$");
    static final Pattern LEARNINGS_LOADED_ENTRY =
        Pattern.compile("^learnings/[A-Za-z0-9._-]+\\.md$");

    record Result(int status, String message) { }
    record Fixture(String name, String note, int expected) { }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--self-test")) {
            runSelfTests();
            return;
        }
        if (args.length == 0) {
            System.err.println("usage: handoff-complete <handoff-note.md>");
            System.exit(2);
        }
        Result result = evaluate(Path.of(args[0]));
        if (result.status() != 0) {
            System.err.println(result.message());
            System.exit(result.status());
        }
        System.out.println(result.message());
    }

    static Result evaluate(Path path) throws Exception {
        var headings = new ArrayList<String>();
        var headingLines = new ArrayList<Integer>();
        char fenceCharacter = 0;
        int fenceLength = 0;
        var lines = Files.readString(path).lines().toList();
        for (int lineNumber = 0; lineNumber < lines.size(); lineNumber++) {
            String line = lines.get(lineNumber);
            var fence = FENCE.matcher(line);
            if (fenceCharacter != 0) {
                if (fence.matches() && fence.group(1).charAt(0) == fenceCharacter
                        && fence.group(1).length() >= fenceLength && fence.group(2).isBlank()) {
                    fenceCharacter = 0;
                }
                continue;
            }
            if (fence.matches()
                    && (fence.group(1).charAt(0) != '`' || !fence.group(2).contains("`"))) {
                fenceCharacter = fence.group(1).charAt(0);
                fenceLength = fence.group(1).length();
                continue;
            }
            var heading = HEADING.matcher(line);
            if (heading.matches()) {
                String text = heading.group(1);
                headings.add(text == null ? "##"
                    : "## " + text.replaceFirst("[ \\t]+#+[ \\t]*$", "").strip());
                headingLines.add(lineNumber);
            }
        }
        if (!headings.equals(REQUIRED)) {
            return new Result(1, "FAIL: expected exactly these level-two headings in order: "
                + REQUIRED + "; found: " + headings);
        }
        String whatWasDone = section(lines, headingLines.get(0) + 1,
            headingLines.get(1));
        String whatWasVerified = section(lines, headingLines.get(1) + 1,
            headingLines.get(2));
        if (!hasLearningDeclaration(whatWasDone)) {
            return new Result(1, "FAIL: ## What was done requires LEARNINGS: candidates "
                + "with a candidate entry, or LEARNINGS: none - <specific reason>; "
                + "the declaration must be a plain line starting at the first column "
                + "with the literal token; a bare LEARNINGS: candidates line must be "
                + "followed by one or more list items ('- ', '* ', or '1. '), or one "
                + "entry may follow on the same line after a dash");
        }
        if (countLearningsLoaded(whatWasVerified) != 1) {
            return new Result(1, "FAIL: ## What was verified requires exactly one "
                + "non-empty LEARNINGS LOADED: declaration; "
                + "the declaration must be a plain line starting at the first column "
                + "with the literal token and must not use backticks, a bullet, or a code fence; "
                + "the value must be none or a comma-separated list of bare "
                + "learnings/<topic>.md paths, with no trailing punctuation");
        }
        return new Result(0, "OK: handoff note complete");
    }

    static String section(List<String> lines, int start, int end) {
        return String.join("\n", lines.subList(start, end));
    }

    static int countLearningsLoaded(String text) {
        return (int) visibleLines(text).stream()
            .filter(line -> validLearningsLoaded(line.strip())).count();
    }

    static boolean validLearningsLoaded(String line) {
        var matcher = LEARNINGS_LOADED_PREFIX.matcher(line);
        if (!matcher.matches()) {
            return false;
        }
        String value = matcher.group(1).strip();
        if (value.equals("none")) {
            return true;
        }
        if (value.isEmpty()) {
            return false;
        }
        for (String entry : value.split(",", -1)) {
            if (!LEARNINGS_LOADED_ENTRY.matcher(entry.strip()).matches()) {
                return false;
            }
        }
        return true;
    }

    static boolean hasLearningDeclaration(String text) {
        List<String> lines = visibleLines(text);
        int declarations = 0;
        boolean valid = false;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index).strip();
            if (line.startsWith("LEARNINGS:")) {
                declarations++;
                if (LEARNING_NONE.matcher(line).matches()) {
                    valid = true;
                } else if (line.equals("LEARNINGS: candidates")) {
                    for (int next = index + 1; next < lines.size(); next++) {
                        String entry = lines.get(next).strip();
                        if (!entry.isEmpty()) {
                            valid = entry.startsWith("- ") || entry.startsWith("* ")
                                || entry.startsWith("1. ");
                            break;
                        }
                    }
                } else if (LEARNING_CANDIDATES.matcher(line).matches()) {
                    valid = true;
                }
            }
        }
        return declarations == 1 && valid;
    }

    static List<String> visibleLines(String text) {
        var visible = new ArrayList<String>();
        char fenceCharacter = 0;
        int fenceLength = 0;
        for (String line : text.lines().toList()) {
            var fence = FENCE.matcher(line);
            if (fence.matches()) {
                String marker = fence.group(1);
                if (fenceCharacter == 0) {
                    fenceCharacter = marker.charAt(0);
                    fenceLength = marker.length();
                } else if (marker.charAt(0) == fenceCharacter
                    && marker.length() >= fenceLength && fence.group(2).isBlank()) {
                    fenceCharacter = 0;
                    fenceLength = 0;
                }
            } else if (fenceCharacter == 0) {
                visible.add(line);
            }
        }
        return visible;
    }

    static void runSelfTests() throws Exception {
        String complete = """
            # Handoff

            ## What was done
            Work is incomplete.
            LEARNINGS: none - this blocked run found no reusable harness lesson.
            ### Details
            Preserved partial changes.
            ## What was verified
            The required check failed.
            LEARNINGS LOADED: none
            ## What's uncertain
            Blocked; no acceptance claimed.
            """;
        List<Fixture> fixtures = List.of(
            new Fixture("complete blocked handoff", complete, 0),
            new Fixture("candidate declaration with an entry", complete
                .replace("LEARNINGS: none - this blocked run found no reusable harness lesson.",
                    "LEARNINGS: candidates\n- A retained fixture exposed a reusable boundary."),
                0),
            new Fixture("missing learning declarations", complete
                .replace("LEARNINGS: none - this blocked run found no reusable harness lesson.\n", "")
                .replace("LEARNINGS LOADED: none\n", ""), 1),
            new Fixture("malformed reasoned-none declaration", complete
                .replace("LEARNINGS: none - this blocked run found no reusable harness lesson.",
                    "LEARNINGS: none -"), 1),
            new Fixture("candidate declaration without an entry", complete
                .replace("LEARNINGS: none - this blocked run found no reusable harness lesson.",
                    "LEARNINGS: candidates"), 1),
            new Fixture("inline-code learning declaration", complete
                .replace("LEARNINGS: none - this blocked run found no reusable harness lesson.",
                    "`LEARNINGS: none - this blocked run found no reusable harness lesson.`"),
                1),
            new Fixture("bulleted learning declaration", complete
                .replace("LEARNINGS LOADED: none", "- LEARNINGS LOADED: none"), 1),
            new Fixture("fenced learning declarations", complete
                .replace("LEARNINGS: none - this blocked run found no reusable harness lesson.",
                    "```text\nLEARNINGS: none - a fenced reason\n```")
                .replace("LEARNINGS LOADED: none",
                    "```text\nLEARNINGS LOADED: none\n```"), 1),
            new Fixture("empty loaded declaration", complete
                .replace("LEARNINGS LOADED: none", "LEARNINGS LOADED:"), 1),
            new Fixture("invalid loaded declaration", complete
                .replace("LEARNINGS LOADED: none", "LEARNINGS LOADED: unverified"), 1),
            new Fixture("accepted loaded path list", complete
                .replace("LEARNINGS LOADED: none",
                    "LEARNINGS LOADED: learnings/gate-fixture-per-rejection-message.md, "
                        + "learnings/conditional-contract-split-applicability.md"), 0),
            new Fixture("trailing-period loaded path list", complete
                .replace("LEARNINGS LOADED: none",
                    "LEARNINGS LOADED: learnings/gate-fixture-per-rejection-message.md, "
                        + "learnings/conditional-contract-split-applicability.md."), 1),
            new Fixture("duplicate trailing sections", complete
                + "\n## What was verified\nPending.\n## What's uncertain\nPending.\n", 1),
            new Fixture("missing section", complete.replace("## What was verified", "Verified"), 1),
            new Fixture("reordered sections", """
                ## What was verified
                Checks passed.
                ## What was done
                Implemented the change.
                ## What's uncertain
                None.
                """, 1),
            new Fixture("extra level-two section", complete + "\n## Follow-ups\nNone.\n", 1),
            new Fixture("headings only in prose", String.join("\n",
                REQUIRED.stream().map(heading -> "Example " + heading).toList()), 1),
            new Fixture("headings only in backtick example", "```markdown\n"
                + complete + "```\n", 1),
            new Fixture("headings only in tilde example", "~~~markdown\n"
                + complete + "~~~\n", 1),
            new Fixture("fenced duplicate headings ignored", complete
                + "\n````markdown\n" + complete + "```\n" + complete + "````\n", 0),
            new Fixture("tilde fence ignores mismatched backticks", complete
                + "\n~~~\n```\n" + complete + "~~~\n", 0),
            new Fixture("Markdown heading whitespace and closing hashes", complete
                .replace("## What", "  ## What").replace("was done\n", "was done ###  \n"), 0),
            new Fixture("deeper headings cannot replace sections", complete
                .replace("## What was verified", "### What was verified"), 1),
            new Fixture("indented example cannot replace section", complete
                .replace("## What was verified", "    ## What was verified"), 1)
        );
        Path directory = Files.createTempDirectory("handoff-complete-test-");
        Path note = directory.resolve("handoff.md");
        try {
            for (Fixture fixture : fixtures) {
                Files.writeString(note, fixture.note());
                Result result = evaluate(note);
                if (result.status() != fixture.expected()) {
                    throw new IllegalStateException("FAIL: " + fixture.name() + ": "
                        + result.message());
                }
                System.out.println("PASS: " + fixture.name());
            }
            System.out.println("OK: " + fixtures.size() + " handoff-completeness fixtures");
        } finally {
            Files.deleteIfExists(note);
            Files.delete(directory);
        }
    }
}