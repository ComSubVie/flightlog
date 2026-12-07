package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class DevCommandContractTest {
    private static final Path REPOSITORY_ROOT = Path.of("..").toAbsolutePath().normalize();

    @Test
    void rootTargetStopsOwnedProcessGroupsAndPreservesUnrelatedGroupOnNormalStop() throws Exception {
        Path directory = Files.createTempDirectory("flightlog dev command ");
        Path dataFile = directory.resolve("external seed file.json");
        Path gradle = directory.resolve("fake gradle.sh");
        Path npm = directory.resolve("fake npm.sh");
        Path gradleLog = directory.resolve("backend-launch.txt");
        Path frontendLog = directory.resolve("frontend-launch.txt");
        writeBlockingLauncher(gradle, gradleLog, false);
        writeBlockingLauncher(npm, frontendLog, false);
        Process unrelated = startUnrelatedProcess();
        Process target = null;
        try {
            long unrelatedPid = unrelated.pid();
            long unrelatedGroup = awaitIsolatedProcessGroup(unrelatedPid);
            assertEquals(unrelatedPid, unrelatedGroup, "unrelated control must own its isolated process group");

            target = runTarget(gradle, npm, dataFile, directory.resolve("target.log"));
            awaitLauncher(gradleLog);
            awaitLauncher(frontendLog);
            assertLaunchArguments(gradleLog, dataFile);
            assertEquals(List.of("run", "dev"), Files.readAllLines(frontendLog).subList(2, 4));
            OwnedProcesses backend = readOwnedProcesses(gradleLog);
            OwnedProcesses frontend = readOwnedProcesses(frontendLog);
            assertDistinctOwnedGroups(backend, frontend, unrelatedGroup);

            stopTarget(target);
            assertFalse(target.isAlive());
            assertOwnedGroupStopped(backend);
            assertOwnedGroupStopped(frontend);
            assertTrue(unrelated.isAlive(), "normal target stop terminated the unrelated control");
            assertEquals(unrelatedGroup, processGroupId(unrelatedPid));
        } finally {
            if (target != null) {
                stopTarget(target);
            }
            cleanupOwnedProcesses(gradleLog, frontendLog);
            stopUnrelated(unrelated);
        }
    }

    @Test
    void backendStartupFailureStopsOwnedGroupsPreservesUnrelatedGroupAndFailsTarget() throws Exception {
        Path directory = Files.createTempDirectory("flightlog dev command failure ");
        Path dataFile = directory.resolve("seed.json");
        Path gradle = directory.resolve("failing gradle.sh");
        Path npm = directory.resolve("blocking npm.sh");
        Path gradleLog = directory.resolve("backend-launch.txt");
        Path frontendLog = directory.resolve("frontend-launch.txt");
        writeBlockingLauncher(gradle, gradleLog, true);
        writeBlockingLauncher(npm, frontendLog, false);
        Process unrelated = startUnrelatedProcess();
        Process target = null;
        try {
            long unrelatedPid = unrelated.pid();
            long unrelatedGroup = awaitIsolatedProcessGroup(unrelatedPid);
            assertEquals(unrelatedPid, unrelatedGroup, "unrelated control must own its isolated process group");

            Path targetLog = directory.resolve("target.log");
            target = runTarget(gradle, npm, dataFile, targetLog);
            assertTrue(target.waitFor(10, TimeUnit.SECONDS), "target did not propagate backend failure");
            assertNotEquals(0, target.exitValue(), "backend startup failure was reported as success");
            assertTrue(Files.readString(targetLog).contains("Dev backend exited with status 23."));
            awaitLauncher(gradleLog);
            awaitLauncher(frontendLog);
            assertLaunchArguments(gradleLog, dataFile);
            OwnedProcesses backend = readOwnedProcesses(gradleLog);
            OwnedProcesses frontend = readOwnedProcesses(frontendLog);
            assertDistinctOwnedGroups(backend, frontend, unrelatedGroup);
            assertOwnedGroupStopped(backend);
            assertOwnedGroupStopped(frontend);
            assertTrue(unrelated.isAlive(), "backend failure cleanup terminated the unrelated control");
            assertEquals(unrelatedGroup, processGroupId(unrelatedPid));
        } finally {
            if (target != null) {
                stopTarget(target);
            }
            cleanupOwnedProcesses(gradleLog, frontendLog);
            stopUnrelated(unrelated);
        }
    }

    @Test
    void terminalInterruptStopsOwnedGroupsAndPreservesUnrelatedGroup() throws Exception {
        Path directory = Files.createTempDirectory("flightlog dev terminal ");
        Path gradle = directory.resolve("fake gradle.sh");
        Path npm = directory.resolve("fake npm.sh");
        Path gradleLog = directory.resolve("backend-launch.txt");
        Path frontendLog = directory.resolve("frontend-launch.txt");
        writeBlockingLauncher(gradle, gradleLog, false);
        writeBlockingLauncher(npm, frontendLog, false);
        Process unrelated = startUnrelatedProcess();
        Process target = null;
        try {
            long unrelatedGroup = awaitIsolatedProcessGroup(unrelated.pid());
            List<String> command = System.getProperty("os.name").startsWith("Mac")
                    ? List.of("script", "-q", "/dev/null", "make", "-o", "install", "run-dev")
                    : List.of("script", "-q", "-c", "exec make -o install run-dev", "/dev/null");
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.directory(REPOSITORY_ROOT.toFile());
            builder.environment().put("DEV_GRADLE", gradle.toString());
            builder.environment().put("DEV_NPM", npm.toString());
            builder.redirectErrorStream(true);
            builder.redirectOutput(directory.resolve("terminal.log").toFile());
            target = builder.start();
            awaitLauncher(gradleLog);
            awaitLauncher(frontendLog);
            OwnedProcesses backend = readOwnedProcesses(gradleLog);
            OwnedProcesses frontend = readOwnedProcesses(frontendLog);
            assertDistinctOwnedGroups(backend, frontend, unrelatedGroup);

            Thread.sleep(1200);
            target.getOutputStream().write(3);
            target.getOutputStream().flush();
            assertTrue(target.waitFor(8, TimeUnit.SECONDS), "terminal interrupt did not stop the target");
            assertOwnedGroupStopped(backend);
            assertOwnedGroupStopped(frontend);
            assertTrue(unrelated.isAlive(), "terminal interrupt terminated the unrelated control");
        } finally {
            if (target != null) {
                target.descendants().forEach(ProcessHandle::destroy);
                stopTarget(target);
            }
            cleanupOwnedProcesses(gradleLog, frontendLog);
            stopUnrelated(unrelated);
        }
    }

    private Process runTarget(Path gradle, Path npm, Path dataFile, Path targetLog) throws IOException {
        List<String> command = new ArrayList<>(List.of("make", "-o", "install", "run-dev",
                "DEV_GRADLE=" + gradle, "DEV_NPM=" + npm, "DEV_DATA_FILE=" + dataFile,
                "DEV_TEST_LOG=" + targetLog.getParent()));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(REPOSITORY_ROOT.toFile());
        builder.redirectErrorStream(true);
        builder.redirectOutput(targetLog.toFile());
        return builder.start();
    }

    private Process startUnrelatedProcess() throws IOException {
        return new ProcessBuilder("perl", "-MPOSIX", "-e",
                "POSIX::setsid() or die $!; exec '/bin/sleep', '60' or die $!")
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    private void writeBlockingLauncher(Path launcher, Path log, boolean fail) throws IOException {
        Path pidFile = processFile(log, "pid");
        Path childPidFile = processFile(log, "child.pid");
        Path groupFile = processFile(log, "pgid");
        Path childGroupFile = processFile(log, "child.pgid");
        String script = "#!/bin/sh\n"
                + "printf '%s\\n' \"$$\" > \"" + pidFile + "\"\n"
                + "ps -o pgid= -p \"$$\" | tr -d '[:space:]' > \"" + groupFile + "\"\n"
                + "printf '%s\\n' \"${SPRING_PROFILES_ACTIVE:-}\" > \"" + log + "\"\n"
                + "printf '%s\\n' \"${FLIGHTLOG_DEV_DATA_FILE:-}\" >> \"" + log + "\"\n"
                + "printf '%s\\n' \"$@\" >> \"" + log + "\"\n"
                + "trap 'kill -TERM \"$child\" 2>/dev/null || true; wait \"$child\" 2>/dev/null || true; exit 0' TERM INT\n"
                + "sleep 60 &\n"
                + "child=$!\n"
                + "printf '%s\\n' \"$child\" > \"" + childPidFile + "\"\n"
                + "ps -o pgid= -p \"$child\" | tr -d '[:space:]' > \"" + childGroupFile + "\"\n"
                + "printf 'ready\\n' > \"" + processFile(log, "ready") + "\"\n"
                + (fail ? "exit 23\n" : "wait \"$child\"\n");
        Files.writeString(launcher, script);
        assertTrue(launcher.toFile().setExecutable(true));
    }

    private void awaitLauncher(Path launchLog) throws Exception {
        awaitFile(processFile(launchLog, "ready"));
        awaitFile(launchLog);
        awaitFile(processFile(launchLog, "pid"));
        awaitFile(processFile(launchLog, "child.pid"));
        awaitFile(processFile(launchLog, "pgid"));
        awaitFile(processFile(launchLog, "child.pgid"));
    }

    private void awaitFile(Path file) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(8).toNanos();
        while (!Files.exists(file) && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        assertTrue(Files.exists(file), "process did not create its launch evidence: " + file.getFileName());
    }

    private void assertLaunchArguments(Path launchLog, Path dataFile) throws IOException {
        List<String> backend = Files.readAllLines(launchLog);
        assertEquals("dev", backend.get(0));
        assertEquals(dataFile.toString(), backend.get(1));
        assertEquals("bootRun", backend.get(2));
    }

    private OwnedProcesses readOwnedProcesses(Path launchLog) throws IOException {
        return new OwnedProcesses(
                Long.parseLong(Files.readString(processFile(launchLog, "pid")).trim()),
                Long.parseLong(Files.readString(processFile(launchLog, "child.pid")).trim()),
                Long.parseLong(Files.readString(processFile(launchLog, "pgid")).trim()),
                Long.parseLong(Files.readString(processFile(launchLog, "child.pgid")).trim()));
    }

    private void assertDistinctOwnedGroups(OwnedProcesses backend, OwnedProcesses frontend, long unrelatedGroup)
            throws Exception {
        assertEquals(backend.processGroup(), backend.descendantGroup());
        assertEquals(frontend.processGroup(), frontend.descendantGroup());
        assertNotEquals(backend.processGroup(), frontend.processGroup());
        assertNotEquals(backend.processGroup(), unrelatedGroup);
        assertNotEquals(frontend.processGroup(), unrelatedGroup);
    }

    private void assertOwnedGroupStopped(OwnedProcesses owned) throws Exception {
        awaitStopped(owned.launcherPid());
        awaitStopped(owned.descendantPid());
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        List<Long> remaining = liveProcessesInGroup(owned.processGroup());
        while (!remaining.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(50);
            remaining = liveProcessesInGroup(owned.processGroup());
        }
        assertTrue(remaining.isEmpty(), "owned process group still has live members: " + remaining);
    }

    private void awaitStopped(long pid) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (isRunning(pid) && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        assertFalse(isRunning(pid), "owned process remains running: " + pid);
    }

    private long processGroupId(long pid) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("ps", "-o", "pgid=", "-p", Long.toString(pid)).start();
        String result = new String(process.getInputStream().readAllBytes()).trim();
        assertTrue(process.waitFor(3, TimeUnit.SECONDS), "ps did not finish reading process group");
        if (result.isBlank()) {
            return -1;
        }
        assertEquals(0, process.exitValue(), "could not read process group for PID " + pid);
        return Long.parseLong(result);
    }

    private long awaitIsolatedProcessGroup(long pid) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (System.nanoTime() < deadline) {
            if (!isRunning(pid)) {
                throw new AssertionError("unrelated synthetic process exited before isolation");
            }
            long group = processGroupId(pid);
            if (group == pid) {
                return group;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("unrelated synthetic process did not establish its own group");
    }

    private boolean isRunning(long pid) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("ps", "-o", "stat=", "-p", Long.toString(pid)).start();
        String result = new String(process.getInputStream().readAllBytes()).trim();
        assertTrue(process.waitFor(3, TimeUnit.SECONDS), "ps did not finish reading process state");
        if (result.isBlank()) {
            return false;
        }
        return !result.startsWith("Z");
    }

    private List<Long> liveProcessesInGroup(long processGroup) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("ps", "-axo", "pid=,pgid=,stat=").start();
        String output = new String(process.getInputStream().readAllBytes());
        assertTrue(process.waitFor(3, TimeUnit.SECONDS), "ps did not finish listing process groups");
        assertEquals(0, process.exitValue(), "could not inspect process-group membership");
        List<Long> result = new ArrayList<>();
        for (String line : output.lines().toList()) {
            String[] fields = line.trim().split("\\s+");
            if (fields.length == 3 && Long.parseLong(fields[1]) == processGroup && !fields[2].startsWith("Z")) {
                result.add(Long.parseLong(fields[0]));
            }
        }
        return result;
    }

    private void stopTarget(Process target) throws InterruptedException {
        if (target.isAlive()) {
            target.destroy();
            if (!target.waitFor(8, TimeUnit.SECONDS)) {
                target.destroyForcibly();
                target.waitFor();
            }
        }
    }

    private void cleanupOwnedProcesses(Path... launchLogs) throws Exception {
        for (Path launchLog : launchLogs) {
            Path pidFile = processFile(launchLog, "pid");
            Path childPidFile = processFile(launchLog, "child.pid");
            Path groupFile = processFile(launchLog, "pgid");
            if (Files.exists(groupFile)) {
                long group = Long.parseLong(Files.readString(groupFile).trim());
                if (Files.exists(pidFile)) {
                    stopExactProcess(Long.parseLong(Files.readString(pidFile).trim()), group);
                }
                if (Files.exists(childPidFile)) {
                    stopExactProcess(Long.parseLong(Files.readString(childPidFile).trim()), group);
                }
            }
        }
    }

    private void stopExactProcess(long pid, long expectedGroup) throws Exception {
        if (!isRunning(pid) || processGroupId(pid) != expectedGroup) {
            return;
        }
        ProcessHandle.of(pid).ifPresent(ProcessHandle::destroy);
        long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        while (isRunning(pid) && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        if (isRunning(pid) && processGroupId(pid) == expectedGroup) {
            ProcessHandle.of(pid).ifPresent(ProcessHandle::destroyForcibly);
            awaitStopped(pid);
        }
    }

    private void stopUnrelated(Process unrelated) throws InterruptedException {
        if (unrelated.isAlive()) {
            unrelated.destroy();
            if (!unrelated.waitFor(3, TimeUnit.SECONDS)) {
                unrelated.destroyForcibly();
                unrelated.waitFor();
            }
        }
    }

    private Path processFile(Path launchLog, String suffix) {
        return launchLog.resolveSibling(launchLog.getFileName() + "." + suffix);
    }

    private record OwnedProcesses(long launcherPid, long descendantPid, long processGroup, long descendantGroup) {
    }
}
