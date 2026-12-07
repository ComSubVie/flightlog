import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

class TicketAuthorWrapperTest {
    public static void main(String[] args) throws IOException {
        runTicketAuthorWrapperTests();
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

}
