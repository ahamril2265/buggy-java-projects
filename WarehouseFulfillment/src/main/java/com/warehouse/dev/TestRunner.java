package com.warehouse.dev;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Runs the grader (`mvnw test`) for the UI's "Run tests" button. It builds into target/grader, so
 * it never touches the classes of the running app, and reads the results the grader writes to
 * target/grader/grader-results.tsv.
 *
 * Dev profile only. Part of the dev tooling - DO NOT EDIT.
 */
@Component
@Profile("dev")
public class TestRunner {

    private static final Logger log = LoggerFactory.getLogger(TestRunner.class);

    private final ReentrantLock lock = new ReentrantLock();
    private final Path root = Path.of("").toAbsolutePath();

    public boolean isRunning() {
        return lock.isLocked();
    }

    public Map<String, Object> run() {
        if (!lock.tryLock()) return Map.of("busy", true);
        try {
            return runLocked();
        } finally {
            lock.unlock();
        }
    }

    private Map<String, Object> runLocked() {
        long started = System.nanoTime();
        Path tsv = root.resolve("target/grader/grader-results.tsv");
        try {
            Files.deleteIfExists(tsv);
        } catch (IOException ignored) {
            // overwritten anyway
        }
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        List<String> command = windows
                ? new ArrayList<>(List.of("cmd", "/c", root.resolve("mvnw.cmd").toString()))
                : new ArrayList<>(List.of("sh", root.resolve("mvnw").toString()));
        command.addAll(List.of("-q", "-B", "test", "-Dbuild.dir=target/grader", "-Dstyle.color=never"));
        log.info("[tests] running the grader (mvnw test)...");

        String output;
        int exit;
        try {
            ProcessBuilder builder = new ProcessBuilder(command).directory(root.toFile()).redirectErrorStream(true);
            builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
            Process process = builder.start();
            byte[] bytes = process.getInputStream().readAllBytes();
            if (!process.waitFor(300, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return Map.of("compiled", true, "crashed", true, "output", "The tests did not finish within 300 s - an infinite loop?");
            }
            output = new String(bytes, StandardCharsets.UTF_8);
            exit = process.exitValue();
        } catch (IOException | InterruptedException e) {
            return Map.of("compiled", true, "crashed", true, "output", "Could not run mvnw: " + e.getMessage());
        }

        if (!Files.exists(tsv)) {
            boolean compileError = output.contains("COMPILATION ERROR") || output.contains("Compilation failure");
            log.warn("[tests] {}", compileError ? "your code does not compile" : "the test run did not finish");
            if (compileError) return Map.of("compiled", false, "compileError", output);
            return Map.of("compiled", true, "crashed", true, "output", "The test run did not finish (exit code " + exit + ").\n\n" + output);
        }

        List<Object> results = new ArrayList<>();
        int score = 0;
        int total = 0;
        int passed = 0;
        try {
            for (String line : Files.readAllLines(tsv, StandardCharsets.UTF_8)) {
                String[] p = line.split("\t", -1);
                if (p.length != 5) continue;
                int points = Integer.parseInt(p[2]);
                boolean ok = p[3].equals("PASS");
                total += points;
                if (ok) {
                    score += points;
                    passed++;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("feature", p[0]);
                row.put("name", p[1]);
                row.put("points", points);
                row.put("passed", ok);
                row.put("detail", p[4]);
                results.add(row);
            }
        } catch (IOException e) {
            return Map.of("compiled", true, "crashed", true, "output", "Could not read the results: " + e.getMessage());
        }
        long ms = (System.nanoTime() - started) / 1_000_000;
        log.info("[tests] score {}/{} ({} of {} tests passed) in {} s", score, total, passed, results.size(), ms / 1000);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("compiled", true);
        response.put("crashed", false);
        response.put("score", score);
        response.put("total", total);
        response.put("passed", passed);
        response.put("tests", results.size());
        response.put("results", results);
        response.put("output", output);
        response.put("durationMs", ms);
        return response;
    }
}
