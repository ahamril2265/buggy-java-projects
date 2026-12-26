package com.warehouse.grader;

import com.warehouse.dev.ExamClock;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.opentest4j.AssertionFailedError;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the JUnit run into the exam score: points per test (@Points), a report per feature, the
 * exam clock, and a results file (grader-results.tsv) for the web UI.
 * Registered through META-INF/services. DO NOT EDIT.
 */
public class ScoreReport implements TestExecutionListener {

    private static final List<String> FEATURE_ORDER = List.of("Inventory", "Allocation", "Order lifecycle", "Backorders",
            "Picking", "Packing", "Shipping cost", "Ship date", "Fulfillment queue");

    private record Result(String feature, String name, int points, boolean passed, String detail) {}

    private final List<Result> results = new ArrayList<>();
    private TestPlan plan;

    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        this.plan = testPlan;
        results.clear();
    }

    @Override
    public void executionFinished(TestIdentifier id, TestExecutionResult result) {
        if (!id.isTest() || !(id.getSource().orElse(null) instanceof MethodSource source)) return;
        Points points = pointsOf(source);
        if (points == null) return;
        String feature = plan.getParent(id).map(TestIdentifier::getDisplayName).orElse("?");
        boolean passed = result.getStatus() == TestExecutionResult.Status.SUCCESSFUL;
        String detail = passed ? "" : result.getThrowable().map(ScoreReport::describe).orElse(result.getStatus().toString());
        results.add(new Result(feature, id.getDisplayName(), points.value(), passed, detail));
    }

    private static Points pointsOf(MethodSource source) {
        try {
            return source.getJavaMethod().getAnnotation(Points.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String describe(Throwable t) {
        String message = t.getMessage() == null ? "" : t.getMessage();
        String text = t instanceof AssertionFailedError || t instanceof AssertionError
                ? message
                : "unexpected " + t.getClass().getSimpleName() + (message.isEmpty() ? "" : ": " + message);
        return text.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }

    @Override
    public void testPlanExecutionFinished(TestPlan testPlan) {
        if (results.isEmpty()) return;
        results.sort(Comparator.comparingInt(r -> featureRank(r.feature())));
        int total = results.stream().mapToInt(Result::points).sum();
        int score = results.stream().filter(Result::passed).mapToInt(Result::points).sum();
        long passed = results.stream().filter(Result::passed).count();

        writeTsv();
        Instant started = ExamClock.startIfNeeded();
        ExamClock.recordRun(score);

        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.println();
        out.println("  WAREHOUSE ORDER FULFILLMENT - SYSTEM TEST");
        out.println("  " + "=".repeat(82));
        Map<String, List<Result>> byFeature = new LinkedHashMap<>();
        for (Result r : results) byFeature.computeIfAbsent(r.feature(), k -> new ArrayList<>()).add(r);
        byFeature.forEach((feature, list) -> {
            int got = list.stream().filter(Result::passed).mapToInt(Result::points).sum();
            int max = list.stream().mapToInt(Result::points).sum();
            out.printf("%n  %-70s %3d / %d%n", feature, got, max);
            for (Result r : list) {
                out.printf("    [%s] %-66s %2d%n", r.passed() ? "PASS" : "FAIL", r.name(), r.passed() ? r.points() : 0);
                if (!r.passed()) out.println("           -> " + r.detail());
            }
        });
        out.println();
        out.println("  " + "=".repeat(82));
        out.printf("  SCORE: %d / %d   (%d of %d tests passed)%n", score, total, passed, results.size());
        out.println("  TIME:  " + ExamClock.status(started, Instant.now()) + "   (reset: Tests tab > Reset exam clock)");
        ExamClock.finish().ifPresent(f -> out.println("  FINISHED in " + ExamClock.mmss(Duration.between(started, f.at()))
                + (Duration.between(started, f.at()).compareTo(ExamClock.LIMIT) <= 0 ? " - inside the time limit" : " - over the time limit")));
        if (score == total) out.println("  All tests pass. Now write down each root cause before you look at the answer key.");
        out.println();
    }

    private static int featureRank(String feature) {
        int index = FEATURE_ORDER.indexOf(feature);
        return index < 0 ? FEATURE_ORDER.size() : index;
    }

    private void writeTsv() {
        String target = System.getProperty("grader.tsv", "target/grader-results.tsv");
        StringBuilder tsv = new StringBuilder();
        for (Result r : results) {
            tsv.append(r.feature()).append('\t').append(r.name()).append('\t').append(r.points()).append('\t')
                    .append(r.passed() ? "PASS" : "FAIL").append('\t').append(r.detail()).append('\n');
        }
        try {
            Path path = Path.of(target);
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Files.writeString(path, tsv.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Could not write " + target + ": " + e.getMessage());
        }
    }
}
