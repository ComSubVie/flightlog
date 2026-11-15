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
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DevCommandContractTest {
    private static final Path REPOSITORY_ROOT = Path.of("..").toAbsolutePath().normalize();

    @Test
    void rootTargetForwardsDevProfileSpacePathAndFrontendThenCleansOwnedProcesses() throws Exception {
        Path directory = Files.createTempDirectory("flightlog dev command ");
        Path dataFile = directory.resolve("external seed file.json");
        Path gradle = directory.resolve("fake gradle.sh");
        Path npm = directory.resolve("fake npm.sh");
        Path gradleLog = directory.resolve("backend-launch.txt");
        Path frontendLog = directory.resolve("frontend-launch.txt");
        writeBlockingLauncher(gradle, gradleLog, false);
        writeBlockingLauncher(npm, frontendLog, false);

        Process target = runTarget(gradle, npm, dataFile, directory.resolve("target.log"));
        try {
            awaitFile(gradleLog);
            awaitFile(frontendLog);
            List<String> backend = Files.readAllLines(gradleLog);
            assertEquals("dev", backend.get(0));
            assertEquals(dataFile.toString(), backend.get(1));
            assertEquals("bootRun", backend.get(2));
            assertEquals(List.of("run", "dev"), Files.readAllLines(frontendLog).subList(2, 4));
        } finally {
            target.destroy();
            if (!target.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) {
                target.destroyForcibly();
                target.waitFor();
            }
        }
        assertFalse(target.isAlive());
        assertOwnedProcessStopped(gradleLog);
        assertOwnedProcessStopped(frontendLog);
    }

    @Test
    void backendStartupFailureFailsRootTargetAndStopsFrontend() throws Exception {
        Path directory = Files.createTempDirectory("flightlog dev command failure ");
        Path dataFile = directory.resolve("seed.json");
        Path gradle = directory.resolve("failing gradle.sh");
        Path npm = directory.resolve("blocking npm.sh");
        Path gradleLog = directory.resolve("backend-launch.txt");
        Path frontendLog = directory.resolve("frontend-launch.txt");
        writeBlockingLauncher(gradle, gradleLog, true);
        writeBlockingLauncher(npm, frontendLog, false);

        Path targetLog = directory.resolve("target.log");
        Process target = runTarget(gradle, npm, dataFile, targetLog);
        assertTrue(target.waitFor(10, java.util.concurrent.TimeUnit.SECONDS), "target did not propagate failure");
        assertNotEquals(0, target.exitValue());
        assertTrue(Files.readString(targetLog).contains("Dev backend exited with status 23."));
        awaitFile(frontendLog);
        assertOwnedProcessStopped(frontendLog);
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

    private void writeBlockingLauncher(Path launcher, Path log, boolean fail) throws IOException {
        String script = "#!/bin/sh\n"
                + "printf '%s\\n' \"$$\" > \"" + log.resolveSibling(log.getFileName() + ".pid") + "\"\n"
                + "printf '%s\\n' \"${SPRING_PROFILES_ACTIVE:-}\" > \"" + log + "\"\n"
                + "printf '%s\\n' \"${FLIGHTLOG_DEV_DATA_FILE:-}\" >> \"" + log + "\"\n"
                + "printf '%s\\n' \"$@\" >> \"" + log + "\"\n"
                + (fail ? "exit 23\n" : "exec sleep 60\n");
        Files.writeString(launcher, script);
        assertTrue(launcher.toFile().setExecutable(true));
    }

    private void awaitFile(Path file) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(8).toNanos();
        while (!Files.exists(file) && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        assertTrue(Files.exists(file), "process did not create its launch evidence: " + file.getFileName());
    }

    private void assertOwnedProcessStopped(Path launchLog) throws Exception {
        Path pidFile = launchLog.resolveSibling(launchLog.getFileName() + ".pid");
        awaitFile(pidFile);
        long pid = Long.parseLong(Files.readString(pidFile).trim());
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false) && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false),
                "root target left its owned launch process running");
    }
}
