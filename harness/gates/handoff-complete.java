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
        char fenceCharacter = 0;
        int fenceLength = 0;
        for (String line : Files.readString(path).lines().toList()) {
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
            }
        }
        return headings.equals(REQUIRED)
            ? new Result(0, "OK: handoff note complete")
            : new Result(1, "FAIL: expected exactly these level-two headings in order: "
                + REQUIRED + "; found: " + headings);
    }

    static void runSelfTests() throws Exception {
        String complete = """
            # Handoff

            ## What was done
            Work is incomplete.
            ### Details
            Preserved partial changes.
            ## What was verified
            The required check failed.
            ## What's uncertain
            Blocked; no acceptance claimed.
            """;
        List<Fixture> fixtures = List.of(
            new Fixture("complete blocked handoff", complete, 0),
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