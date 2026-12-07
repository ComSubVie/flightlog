import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        ".github/agents/archiver.agent.md",
        ".github/agents/auditor.agent.md",
        ".github/agents/evaluator.agent.md",
        ".github/agents/implementor.agent.md",
        ".github/agents/learner.agent.md",
        ".github/agents/lightweight.agent.md",
        ".github/agents/orchestrator.agent.md",
        ".github/agents/ticket-author.agent.md",
        "CLAUDE.md",
        "README.md",
        ".dockerignore",
        "backend/Dockerfile",
        "backend/README.md",
        "backend/gradle/wrapper/gradle-wrapper.jar",
        "backend/gradle/wrapper/gradle-wrapper.properties",
        "backend/gradlew",
        "backend/gradlew.bat",
        "compose.yaml",
        "frontend/Dockerfile",
        "frontend/package-lock.json",
        "harness/README.md",
        "harness/commit-messages.md",
        "harness/token-usage-backlog.md",
        "harness/roles/lightweight.md",
        "harness/scripts/run-ticket.mjs",
        "harness/scripts/run-ticket.node-test.mjs",
        "frontend/tools/browser-check.cli-fixture.mjs",
        "frontend/tools/browser-check.lifecycle.mjs",
        "frontend/tools/browser-check.mjs",
        "docs/architecture.md",
        "docs/SPEC.md",
        "backend/SPEC.md",
        "backend/build.gradle",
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
        "harness/gates/handoff-complete.java",
        "harness/gates/preflight.java",
        "harness/templates/ticket.md",
        "harness/templates/lesson.md",
        "learnings/README.md",
        "harness/templates/human-acceptance.md",
        "docs/user-guide-content/admin.md",
        "docs/user-guide-content/pilot.md",
        "docs/user-guide-content/viewer.md",
        "frontend/tools/user-guide.mjs",
        "frontend/tools/user-guide.node-test.mjs"
    );
    static final Pattern TICKET_PATH = Pattern.compile(
        "harness/tickets/(?:done/)?(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*\\.md"
    );
    static final Pattern LEARNING_PATH = Pattern.compile(
        "learnings/[a-z0-9]+(?:-[a-z0-9]+)*\\.md"
    );
    static final Pattern ARCHIVE_PATH = Pattern.compile("harness/archive/.+");
    static final Pattern LEARNING_SOURCE_PATH = Pattern.compile(
        "learnings/(?:learner|orchestrator)/[a-z0-9]+(?:-[a-z0-9]+)*\\.md"
    );
    static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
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
    record Fixture(String name, List<String> paths, List<String> allowances, int expected) { }
    record TopicMove(String source, String destination) { }
    record MigrationManifest(
        String baseline,
        Set<String> archivePaths,
        Map<String, String> archiveHashes,
        Map<String, String> archiveSymlinks,
        List<TopicMove> topicMoves
    ) { }
    record ArchiveSnapshot(Map<String, String> hashes, Map<String, String> symlinks) { }
    record GitResult(int status, byte[] output) { }
    record StagedChange(String status, String path) { }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--self-test")) {
            runSelfTests();
            return;
        }
        if (args.length == 3 && args[0].equals("--migration")) {
            Result result = evaluateMigration(
                Path.of("").toAbsolutePath().normalize(),
                Path.of(args[1]).toAbsolutePath().normalize(),
                args[2]
            );
            if (result.status() == 0) {
                System.out.println(result.message());
            } else {
                System.err.println(result.message());
                System.exit(result.status());
            }
            return;
        }
        if (args.length == 0) {
            System.err.println(
                "usage: commit-scope <changed-paths.txt> [ticket-declared-allowances.txt]"
                    + " | --migration <manifest.tsv> <manifest-sha256>"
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
            if (!isValidPath(path)) {
                return new Result(1, "FAIL: invalid changed path: " + path);
            }
            if (!isBuiltIn(path) && !(isDeclarable(path) && declared.contains(path))) {
                return new Result(1, "FAIL: out-of-scope path: " + path);
            }
        }
        return new Result(0, "OK: commit scope clean");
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

    static Result evaluateMigration(Path repository, Path manifestPath, String pinnedHash)
        throws IOException {
        try {
            if (!SHA256.matcher(pinnedHash).matches()) {
                return new Result(1, "FAIL: migration manifest pin must be a lowercase SHA-256");
            }
            byte[] manifestBytes = Files.readAllBytes(manifestPath);
            if (!sha256(manifestBytes).equals(pinnedHash)) {
                return new Result(1, "FAIL: migration manifest does not match its SHA-256 pin");
            }
            MigrationManifest manifest = readMigrationManifest(manifestBytes);
            String head = gitText(repository, "rev-parse", "HEAD").trim();
            if (!head.equals(manifest.baseline())) {
                return new Result(1, "FAIL: migration baseline does not match HEAD");
            }

            Set<String> baselineArchivePaths = gitPathSet(
                repository, "ls-tree", "-r", "--name-only", "-z", "HEAD", "--",
                "harness/archive/"
            );
            if (!baselineArchivePaths.equals(manifest.archivePaths())) {
                return new Result(1, "FAIL: migration archive inventory does not match its baseline");
            }
            ArchiveSnapshot archive = worktreeArchiveSnapshot(repository);
            if (!archive.hashes().equals(manifest.archiveHashes())
                || !archive.symlinks().equals(manifest.archiveSymlinks())) {
                return new Result(1, "FAIL: archive worktree inventory, bytes, or symlinks changed");
            }

            Set<String> indexedArchivePaths = gitPathSet(
                repository, "ls-files", "-z", "--", "harness/archive/"
            );
            if (!indexedArchivePaths.isEmpty()) {
                return new Result(1, "FAIL: archive paths remain in the index");
            }

            Set<String> baselinePaths = gitPathSet(
                repository, "ls-tree", "-r", "--name-only", "-z", "HEAD"
            );
            Set<String> baselineTopicSources = gitPathSet(
                repository, "ls-tree", "-r", "--name-only", "-z", "HEAD", "--",
                "learnings/learner/", "learnings/orchestrator/"
            );
            Set<String> expectedSources = new HashSet<>();
            Set<String> expectedDestinations = new HashSet<>();
            for (TopicMove move : manifest.topicMoves()) {
                if (!LEARNING_SOURCE_PATH.matcher(move.source()).matches()
                    || !LEARNING_PATH.matcher(move.destination()).matches()
                    || !move.destination().equals(
                        "learnings/" + move.source().substring(move.source().lastIndexOf('/') + 1))
                    || !expectedSources.add(move.source())
                    || !expectedDestinations.add(move.destination())
                    || !baselinePaths.contains(move.source())
                    || baselinePaths.contains(move.destination())) {
                    return new Result(1, "FAIL: invalid or conflicting topic move in manifest");
                }
            }
            if (!expectedSources.equals(baselineTopicSources)) {
                return new Result(1, "FAIL: topic moves do not cover every baseline topic source");
            }
            List<String> topicDiffArguments = new ArrayList<>(List.of("diff", "--quiet", "--"));
            topicDiffArguments.addAll(expectedDestinations);
            GitResult unstaged = runGit(repository, topicDiffArguments.toArray(String[]::new));
            if (unstaged.status() != 0) {
                return new Result(1, "FAIL: moved topic destinations have unstaged changes");
            }
            List<StagedChange> stagedChanges = stagedChanges(repository);
            Map<String, String> expectedChanges = new LinkedHashMap<>();
            manifest.archivePaths().forEach(path -> expectedChanges.put(path, "D"));
            for (TopicMove move : manifest.topicMoves()) {
                expectedChanges.put(move.source(), "D");
                expectedChanges.put(move.destination(), "A");
            }
            Map<String, String> actualChanges = new LinkedHashMap<>();
            for (StagedChange change : stagedChanges) {
                actualChanges.put(change.path(), change.status());
            }
            if (!actualChanges.equals(expectedChanges)) {
                return new Result(1, "FAIL: staged paths are not the exact migration manifest");
            }
            return new Result(0, "OK: exact one-time migration scope clean");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            return new Result(1, "FAIL: " + exception.getMessage());
        }
    }

    // UTF-8 TSV v2 keeps tracked archive-path records separate from the complete
    // worktree snapshot: archive-sha256 <path> <hash> or archive-symlink <path> <target>.
    // Other records are baseline <HEAD> and topic-move <source> <destination>.
    // Retain this run-local file and its separately pinned SHA-256 before migration.
    static MigrationManifest readMigrationManifest(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        String[] lines = text.split("\\R", -1);
        if (lines.length < 2 || !lines[0].equals("commit-scope-migration-v2")) {
            throw new IllegalArgumentException("unsupported migration manifest schema");
        }
        String baseline = null;
        Set<String> archivePaths = new HashSet<>();
        Map<String, String> archiveHashes = new LinkedHashMap<>();
        Map<String, String> archiveSymlinks = new LinkedHashMap<>();
        List<TopicMove> topicMoves = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isEmpty()) {
                continue;
            }
            String[] fields = lines[i].split("\\t", -1);
            switch (fields[0]) {
                case "baseline" -> {
                    if (fields.length != 2 || baseline != null
                        || !fields[1].matches("[0-9a-f]{40,64}")) {
                        throw new IllegalArgumentException("invalid or duplicate baseline record");
                    }
                    baseline = fields[1];
                }
                case "archive-path" -> {
                    if (fields.length != 2 || !isArchiveManifestPath(fields[1])
                        || !archivePaths.add(fields[1])) {
                        throw new IllegalArgumentException("invalid or duplicate archive path");
                    }
                }
                case "archive-sha256" -> {
                    if (fields.length != 3 || !isArchiveManifestPath(fields[1])
                        || !SHA256.matcher(fields[2]).matches()
                        || archiveSymlinks.containsKey(fields[1])
                        || archiveHashes.putIfAbsent(fields[1], fields[2]) != null) {
                        throw new IllegalArgumentException("invalid or duplicate archive hash");
                    }
                }
                case "archive-symlink" -> {
                    if (fields.length != 3 || !isArchiveManifestPath(fields[1])
                        || fields[2].isEmpty() || fields[2].indexOf('\0') >= 0
                        || archiveHashes.containsKey(fields[1])
                        || archiveSymlinks.putIfAbsent(fields[1], fields[2]) != null) {
                        throw new IllegalArgumentException("invalid or duplicate archive symlink");
                    }
                }
                case "topic-move" -> {
                    if (fields.length != 3) {
                        throw new IllegalArgumentException("invalid topic move record");
                    }
                    topicMoves.add(new TopicMove(fields[1], fields[2]));
                }
                default -> throw new IllegalArgumentException(
                    "unknown migration manifest record: " + fields[0]
                );
            }
        }
        if (baseline == null || archivePaths.isEmpty() || topicMoves.isEmpty()) {
            throw new IllegalArgumentException("migration manifest is missing required records");
        }
        Set<String> archiveWorktreePaths = new HashSet<>(archiveHashes.keySet());
        archiveWorktreePaths.addAll(archiveSymlinks.keySet());
        if (!archiveWorktreePaths.containsAll(archivePaths)) {
            throw new IllegalArgumentException("tracked archive paths need worktree snapshot records");
        }
        return new MigrationManifest(
            baseline, archivePaths, archiveHashes, archiveSymlinks, topicMoves
        );
    }

    static boolean isArchiveManifestPath(String path) {
        return ARCHIVE_PATH.matcher(path).matches()
            && path.chars().noneMatch(character -> Character.isISOControl(character))
            && List.of(path.split("/", -1)).stream()
                .noneMatch(segment -> segment.isEmpty() || segment.equals(".") || segment.equals(".."));
    }

    static List<StagedChange> stagedChanges(Path repository) throws IOException {
        byte[] output = runGit(
            repository, "diff", "--cached", "--name-status", "--no-renames", "-z", "--"
        ).output();
        String[] fields = new String(output, StandardCharsets.UTF_8).split("\u0000", -1);
        List<StagedChange> changes = new ArrayList<>();
        for (int i = 0; i < fields.length && !fields[i].isEmpty(); i += 2) {
            if (i + 1 >= fields.length || !fields[i].matches("[AD]")) {
                throw new IllegalStateException("migration contains a non-add/delete index change");
            }
            changes.add(new StagedChange(fields[i], fields[i + 1]));
        }
        return changes;
    }

    static Set<String> gitPathSet(Path repository, String... arguments) throws IOException {
        byte[] output = runGit(repository, arguments).output();
        Set<String> paths = new HashSet<>();
        for (String path : new String(output, StandardCharsets.UTF_8).split("\u0000")) {
            if (!path.isEmpty()) {
                paths.add(path);
            }
        }
        return paths;
    }

    static ArchiveSnapshot worktreeArchiveSnapshot(Path repository) throws IOException {
        Path archiveRoot = repository.resolve("harness/archive");
        Map<String, String> hashes = new LinkedHashMap<>();
        Map<String, String> symlinks = new LinkedHashMap<>();
        if (Files.isSymbolicLink(repository.resolve("harness"))
            || Files.isSymbolicLink(archiveRoot)) {
            throw new IllegalArgumentException("archive parent directories must not be symlinks");
        }
        if (!Files.exists(archiveRoot, LinkOption.NOFOLLOW_LINKS)) {
            return new ArchiveSnapshot(hashes, symlinks);
        }
        // Files.walk does not follow symlinks, including symlinks to directories.
        try (var files = Files.walk(archiveRoot)) {
            for (Path path : files.filter(file -> !Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS))
                .toList()) {
                String relative = repository.relativize(path).toString().replace('\\', '/');
                if (Files.isSymbolicLink(path)) {
                    symlinks.put(relative, Files.readSymbolicLink(path).toString());
                } else if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    hashes.put(relative, sha256(Files.readAllBytes(path)));
                } else {
                    throw new IllegalArgumentException("unsupported archive file type: " + relative);
                }
            }
        }
        return new ArchiveSnapshot(hashes, symlinks);
    }

    static String gitText(Path repository, String... arguments) throws IOException {
        return new String(runGit(repository, arguments).output(), StandardCharsets.UTF_8);
    }

    static GitResult runGit(Path repository, String... arguments) throws IOException {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.add("-C");
        command.add(repository.toString());
        command.addAll(List.of(arguments));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        byte[] output = process.getInputStream().readAllBytes();
        try {
            int status = process.waitFor();
            boolean quietDiff = List.of(arguments).contains("--quiet");
            if (status != 0 && (!quietDiff || status > 1)) {
                throw new IllegalStateException(
                    "git " + String.join(" ", arguments) + " failed: "
                        + new String(output, StandardCharsets.UTF_8).trim()
                );
            }
            return new GitResult(status, output);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while running git", exception);
        }
    }

    static String sha256(byte[] bytes) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 is unavailable", exception);
        }
    }

    static void runMigrationSelfTests(Path fixtureDir) throws IOException {
        int failures = 0;
        failures += migrationFixture(fixtureDir, "exact migration", 0,
            false, false, false, false, false);
        failures += migrationFixture(fixtureDir, "changed archive bytes", 1,
            true, false, false, false, false);
        failures += migrationFixture(fixtureDir, "archive addition", 1,
            false, true, false, false, false);
        failures += migrationFixture(fixtureDir, "unlisted baseline archive path", 1,
            false, false, true, false, false);
        failures += migrationFixture(fixtureDir, "invalid topic move", 1,
            false, false, false, true, false);
        failures += migrationFixture(fixtureDir, "unrelated staged path", 1,
            false, false, false, false, true);
        record MigrationCase(String name, int expected) { }
        List<MigrationCase> additionalCases = List.of(
            new MigrationCase("preexisting ignored and untracked archive content", 0),
            new MigrationCase("symlink preservation", 0),
            new MigrationCase("dirty unrelated worktree", 0),
            new MigrationCase("missing topic", 1),
            new MigrationCase("wrong manifest destination", 1),
            new MigrationCase("changed untracked archive bytes", 1),
            new MigrationCase("unstaged moved-topic change", 1),
            new MigrationCase("changed symlink target", 1),
            new MigrationCase("removed untracked archive file", 1),
            new MigrationCase("archive file replaced with symlink", 1),
            new MigrationCase("staged archive addition", 1)
        );
        for (MigrationCase test : additionalCases) {
            failures += migrationFixture(fixtureDir, test.name(), test.expected(),
                false, false, false, false, false, test.name());
        }
        if (failures != 0) {
            throw new IllegalStateException("FAIL: " + failures + " migration fixture(s)");
        }
        System.out.println("OK: " + (6 + additionalCases.size()) + " exact migration fixtures");
    }

    static int migrationFixture(
        Path fixtureDir,
        String name,
        int expectedStatus,
        boolean changeArchiveBytes,
        boolean addArchivePath,
        boolean omitArchiveManifestEntry,
        boolean invalidTopicMove,
        boolean addUnrelatedPath,
        String... scenarios
    ) throws IOException {
        Set<String> scenario = Set.of(scenarios);
        String safeName = name.replaceAll("[^a-z0-9]+", "-");
        Path repository = fixtureDir.resolve("migration-" + safeName);
        Files.createDirectories(repository);
        List<String> archivePaths = List.of(
            "harness/archive/README.md",
            "harness/archive/runs/run-1.md"
        );
        for (String archivePath : archivePaths) {
            Path file = repository.resolve(archivePath);
            Files.createDirectories(file.getParent());
            Files.writeString(file, "fixture archive: " + archivePath + "\n");
        }
        String source = "learnings/learner/old-topic.md";
        String destination = invalidTopicMove
            ? "learnings/incorrect-destination.md" : "learnings/old-topic.md";
        Path sourceFile = repository.resolve(source);
        Files.createDirectories(sourceFile.getParent());
        Files.writeString(sourceFile, "fixture learning\n");
        String secondSource = "learnings/orchestrator/second-topic.md";
        Path secondSourceFile = repository.resolve(secondSource);
        Files.createDirectories(secondSourceFile.getParent());
        Files.writeString(secondSourceFile, "second fixture learning\n");
        Path unrelatedFile = repository.resolve("existing-unrelated.txt");
        Files.writeString(unrelatedFile, "baseline unrelated bytes\n");
        Files.writeString(repository.resolve(".gitignore"), "harness/archive/ignored/\n");
        Path manifest = fixtureDir.resolve("migration-" + safeName + ".tsv");
        Path expectedManifest = fixtureDir.resolve("expected-" + safeName + ".tsv");

        gitFixture(repository, "init", "-q");
        gitFixture(repository, "config", "user.name", "Commit Scope Fixture");
        gitFixture(repository, "config", "user.email", "commit-scope@example.invalid");
        gitFixture(repository, "add", "--",
            "harness/archive", "learnings", "existing-unrelated.txt", ".gitignore");
        gitFixture(repository, "-c", "commit.gpgsign=false", "commit", "-m", "baseline");
        String baseline = gitText(repository, "rev-parse", "HEAD").trim();

        Path untrackedArchive = repository.resolve("harness/archive/preexisting-untracked.md");
        Path archiveSymlink = repository.resolve("harness/archive/local-link");
        if (!scenario.isEmpty()) {
            Path ignoredArchive = repository.resolve("harness/archive/ignored/local.md");
            Files.createDirectories(ignoredArchive.getParent());
            Files.writeString(ignoredArchive, "preexisting ignored bytes\n");
            Files.writeString(untrackedArchive, "preexisting untracked bytes\n");
            Path externalDirectory = fixtureDir.resolve("symlink-target-" + safeName);
            Files.createDirectories(externalDirectory);
            Files.writeString(externalDirectory.resolve("not-an-archive-file.md"), "do not follow\n");
            Files.createSymbolicLink(archiveSymlink, externalDirectory);
            Files.createSymbolicLink(
                repository.resolve("harness/archive/dangling-link"), Path.of("missing-target")
            );
        }
        StringBuilder manifestText = new StringBuilder("commit-scope-migration-v2\n")
            .append("baseline\t").append(baseline).append('\n');
        for (int i = 0; i < archivePaths.size(); i++) {
            String archivePath = archivePaths.get(i);
            if (omitArchiveManifestEntry && i == archivePaths.size() - 1) {
                continue;
            }
            manifestText.append("archive-path\t").append(archivePath).append('\n');
        }
        ArchiveSnapshot snapshot = worktreeArchiveSnapshot(repository);
        snapshot.hashes().forEach((path, hash) -> manifestText
            .append("archive-sha256\t").append(path).append('\t').append(hash).append('\n'));
        snapshot.symlinks().forEach((path, target) -> manifestText
            .append("archive-symlink\t").append(path).append('\t').append(target).append('\n'));
        String manifestDestination = scenario.contains("wrong manifest destination")
            ? "learnings/incorrect-destination.md" : "learnings/old-topic.md";
        manifestText.append("topic-move\t")
            .append(source).append('\t').append(manifestDestination).append('\n');
        if (!scenario.contains("missing topic")) {
            manifestText.append("topic-move\t").append(secondSource)
                .append("\tlearnings/second-topic.md\n");
        }
        Files.writeString(manifest, manifestText);
        Files.writeString(expectedManifest, manifestText);
        String pin = sha256(Files.readAllBytes(expectedManifest));

        for (String archivePath : archivePaths) {
            gitFixture(repository, "rm", "--cached", "--quiet", "--", archivePath);
        }
        if (scenario.contains("wrong manifest destination")) {
            destination = manifestDestination;
        }
        Path destinationFile = repository.resolve(destination);
        Files.createDirectories(destinationFile.getParent());
        Files.write(destinationFile, Files.readAllBytes(sourceFile));
        Files.delete(sourceFile);
        gitFixture(repository, "rm", "--cached", "--quiet", "--", source);
        gitFixture(repository, "add", "--", destination);
        if (!scenario.contains("missing topic")) {
            String secondDestination = "learnings/second-topic.md";
            Files.move(secondSourceFile, repository.resolve(secondDestination));
            gitFixture(repository, "rm", "--cached", "--quiet", "--", secondSource);
            gitFixture(repository, "add", "--", secondDestination);
        }

        if (changeArchiveBytes) {
            Files.writeString(repository.resolve(archivePaths.get(0)), "changed bytes\n");
        }
        if (addArchivePath) {
            Path added = repository.resolve("harness/archive/added.md");
            Files.writeString(added, "new archive file\n");
        }
        if (addUnrelatedPath) {
            Files.writeString(repository.resolve("unrelated.txt"), "unrelated\n");
            gitFixture(repository, "add", "--", "unrelated.txt");
        }
        if (scenario.contains("dirty unrelated worktree")) {
            Files.writeString(unrelatedFile, "owner-approved unrelated worktree changes\n");
        }
        if (scenario.contains("changed untracked archive bytes")) {
            Files.writeString(untrackedArchive, "changed untracked bytes\n");
        }
        if (scenario.contains("unstaged moved-topic change")) {
            Files.writeString(destinationFile, "unstaged topic content\n");
        }
        if (scenario.contains("changed symlink target")) {
            Files.delete(archiveSymlink);
            Files.createSymbolicLink(archiveSymlink, Path.of("different-target"));
        }
        if (scenario.contains("removed untracked archive file")) {
            Files.delete(untrackedArchive);
        }
        if (scenario.contains("archive file replaced with symlink")) {
            Files.delete(untrackedArchive);
            Files.createSymbolicLink(untrackedArchive, Path.of("runs/run-1.md"));
        }
        if (scenario.contains("staged archive addition")) {
            Files.writeString(repository.resolve("harness/archive/added.md"), "new archive bytes\n");
            gitFixture(repository, "add", "--", "harness/archive/added.md");
        }

        Result result = evaluateMigration(repository, manifest, pin);
        boolean passed = result.status() == expectedStatus;
        System.out.printf("%s: migration %s (expected exit %d, got %d)%n",
            passed ? "PASS" : "FAIL", name, expectedStatus, result.status());
        if (!passed) {
            System.err.println(result.message());
            return 1;
        }
        if (name.equals("exact migration")) {
            String wrongPin = (pin.startsWith("0") ? "1" : "0") + pin.substring(1);
            Result tamperedPin = evaluateMigration(repository, manifest, wrongPin);
            boolean pinRejected = tamperedPin.status() == 1;
            System.out.printf("%s: migration manifest pin mismatch%n",
                pinRejected ? "PASS" : "FAIL");
            if (!pinRejected) {
                System.err.println(tamperedPin.message());
                return 1;
            }
        }
        return 0;
    }

    static void gitFixture(Path repository, String... arguments) throws IOException {
        GitResult result = runGit(repository, arguments);
        if (result.status() != 0) {
            throw new IOException("git fixture command failed: " + String.join(" ", arguments));
        }
    }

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
            runMigrationSelfTests(fixtureDir);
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
        tests.add(new Fixture(
            "architecture-doc-exact-scope exact declaration passes",
            List.of("docs/architecture.md"), List.of("docs/architecture.md"), 0
        ));
        tests.add(new Fixture(
            "architecture-doc-exact-scope undeclared path fails",
            List.of("docs/architecture.md"), List.of(), 1
        ));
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
        tests.add(new Fixture(
            "compose-exact-path-gate declared path passes",
            List.of("compose.yaml"), List.of("compose.yaml"), 0
        ));
        tests.add(new Fixture(
            "compose-exact-path-gate undeclared path fails",
            List.of("compose.yaml"), List.of(), 1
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
            "backend/gradlew.bat", "frontend/Dockerfile", "frontend/package-lock.json"
        )) {
            tests.add(new Fixture(
                "container build exact path declared: " + path, List.of(path), List.of(path), 0
            ));
            tests.add(new Fixture(
                "container build exact path undeclared: " + path, List.of(path), List.of(), 1
            ));
            tests.add(new Fixture(
                "container build neighbor cannot be declared: " + path,
                List.of(path + ".extra"), List.of(path + ".extra"), 1
            ));
        }
        for (String neighbor : List.of("backend/Dockerfile.k8s", "backend/neighbor/Dockerfile")) {
            tests.add(new Fixture(
                "backend Dockerfile neighbor fails: " + neighbor,
                List.of(neighbor), List.of("backend/Dockerfile"), 1
            ));
            tests.add(new Fixture(
                "backend Dockerfile neighbor cannot be declared: " + neighbor,
                List.of(neighbor), List.of(neighbor), 1
            ));
        }
        for (String allowance : List.of("backend/", "backend/Dockerfile*", "backend/*")) {
            tests.add(new Fixture(
                "backend Dockerfile broad declaration fails: " + allowance,
                List.of("backend/Dockerfile"), List.of(allowance), 1
            ));
        }
        tests.add(new Fixture(
            "migration-build-exact-scope declared path passes",
            List.of("backend/build.gradle"), List.of("backend/build.gradle"), 0
        ));
        tests.add(new Fixture(
            "migration-build-exact-scope undeclared path fails",
            List.of("backend/build.gradle"), List.of(), 1
        ));
        for (String neighbor : List.of("backend/build.gradle.kts", "backend/settings.gradle")) {
            tests.add(new Fixture(
                "migration-build-exact-scope neighbor fails: " + neighbor,
                List.of(neighbor), List.of("backend/build.gradle"), 1
            ));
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
        return tests;
    }
}
